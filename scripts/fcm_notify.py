"""
Govinto — FCM order alerts via GitHub Actions (FREE, no billing, no server).

Why this exists: the apps have the FCM CLIENT side (vendor channel
"govinto_vendor_new_order" + fcmToken on the shop doc, rider channel
"govinto_rider_new_order" + fcmToken on the rider doc, customer channel
"govinto_customer_orders" + fcmToken on the user doc), but nothing on
the server ever sends a push. A closed app cannot wake itself. Cloud
Functions would be the normal sender, but deploying ANY function needs
a billing account (Cloud Build + Artifact Registry require billing) and
the project is on Spark. Hugging Face Spaces was the first free
workaround, but its free CPU Basic quota is stuck at 403, so this is
the second one: a scheduled GitHub Actions workflow that polls
Firestore every 5 minutes and sends the same FCM pushes. The repo is
PUBLIC, so scheduled runs are free (unlimited minutes for public repos).

Behaviour:
  - Order created in the last 15 min with status != "CANCELLED"
      -> "Naya order — ₹X" to the shop's fcmToken
      (channel "govinto_vendor_new_order", dedup key "<id>|new").
      Keying on createdAt rather than status == "PLACED" means an
      order the vendor accepts/packs before the first poll after it
      was placed still notifies (round-3 X-9).
  - Order cancelled, found either way:
      * created in the last 6 hours with status "CANCELLED", OR
      * updated in the last 15 min with status "CANCELLED"
      -> "Order cancel — ₹X" to the shop's fcmToken
      (dedup key "<id>|cancel"). The 6-hour createdAt scan exists
      because a CUSTOMER cancel writes only status — no updatedAt
      (round-3 X-5) — so an updatedAt-only window never sees it.
      The body is neutral ("order cancel ho gaya hai"): the poller
      cannot tell whether the customer or the vendor cancelled, and
      must not claim the customer did. Dedup entries live 24 h, far
      longer than the 6 h scan, so each cancel notifies once; on the
      first run after this change (or after a cache loss) cancels up
      to 6 h old may notify once, late.
  - Order updated in the last 15 min with status "PACKED" and NO
    rider yet (riderId missing/empty/null)
      -> "Naya delivery — ₹X" to every ELIGIBLE rider's fcmToken
      (riders/{uid}.fcmToken, channel "govinto_rider_new_order",
      dedup key "<id>|rider"). Eligible = approved is exactly true
      AND isOnline is not false: a missing approved means NOT
      approved (new riders wait for approval), while a missing
      isOnline means online (legacy profiles predate the switch).
      The dedup key is cleared when a poll sees the order leave the
      pool (accepted / out for delivery / delivered / cancelled), so
      a release-back into the pool notifies again — unless accept and
      release both happen between two polls, in which case no poll
      ever saw the intermediate state and the key stays set.
      Rider accepts in the app; first accept wins (Firestore
      transaction in the app).
  - Order updated in the last 15 min with status ACCEPTED, PACKED,
    OUT_FOR_DELIVERY or DELIVERED
      -> Hindi status push to users/{customerUid}.fcmToken
      (channel "govinto_customer_orders",
      data {type: "order_status", orderId, status},
      dedup key "<id>|cust|<status>"). A customer with no token
      (missing user doc / missing fcmToken) is skipped quietly: not
      marked notified, not counted as failed, retried on later polls
      while the order is still in the window. If the status moves
      twice between polls only the latest status notifies.

How it runs:
  - .github/workflows/fcm-notify.yml runs this script every 5 min
    (cron "*/5 * * * *") plus on manual dispatch.
  - The Firebase service-account key goes in as a GitHub repo SECRET
    named FIREBASE_KEY_JSON (the whole JSON text). NEVER in code.
    Use the RESTRICTED service account govinto-fcm-sender@... (roles:
    Firebase Cloud Messaging Admin + Cloud Datastore Viewer). It is
    Firestore READ-ONLY: this script can never write Firestore — no
    restock-on-cancel, no "notified" markers on order docs. Dedup
    lives only in the cache file below.
  - Duplicates are avoided with a notified.json file, restored and
    saved between runs by actions/cache (key fcm-notified-<run_id>).
    A fresh runner has no memory, so the cache is the dedup store.

Robustness:
  - One bad doc or bad token never crashes the run: every doc, every
    token send and every section is isolated, the failure is logged,
    and notified.json is still saved so already-sent pushes do not
    repeat next run.
  - Queries use a single range filter only (createdAt / updatedAt),
    with all other filtering in Python — so no Firestore composite
    index is needed. Two queries per run: orders created in the last
    6 h (new-order + cancel scans) and orders updated in the last
    15 min (cancel union + rider pool + customer status).

Caveats (same jugaad class as HF, not a production SLA):
  - A notification can arrive up to ~5 min late (poll interval), and
    GitHub can delay or drop a scheduled run at busy times.
  - Orders older than the windows above are skipped — if runs are
    dropped for longer than the window, those pushes never send (the
    apps still show the orders). The 15-min window is wider than the
    5-min interval for tolerance.
  - Scheduled workflows run only on the DEFAULT branch (main) and are
    auto-disabled after 60 days with no repository activity.
"""

import json
import os
import sys
import time

import firebase_admin
from firebase_admin import credentials, firestore, messaging

WINDOW_MINUTES = 15
CANCEL_SCAN_HOURS = 6
NOTIFIED_FILE = os.environ.get("NOTIFIED_FILE", "notified.json")
NOTIFIED_TTL_MS = 24 * 60 * 60 * 1000

VENDOR_CHANNEL = "govinto_vendor_new_order"
RIDER_CHANNEL = "govinto_rider_new_order"
CUSTOMER_CHANNEL = "govinto_customer_orders"

CUSTOMER_STATUSES = ("ACCEPTED", "PACKED", "OUT_FOR_DELIVERY", "DELIVERED")


def format_rupees(total_paise):
    """totalPaise (Long, paise) -> '₹350' with Indian digit grouping."""
    try:
        rupees = int((total_paise or 0) // 100)
    except (TypeError, ValueError, OverflowError):
        rupees = 0
    s = str(abs(rupees))
    if len(s) <= 3:
        grouped = s
    else:
        last3 = s[-3:]
        rest = s[:-3]
        parts = []
        while len(rest) > 2:
            parts.insert(0, rest[-2:])
            rest = rest[:-2]
        if rest:
            parts.insert(0, rest)
        grouped = ",".join(parts) + "," + last3
    return f"₹{grouped}"


def load_notified():
    try:
        with open(NOTIFIED_FILE) as f:
            data = json.load(f)
    except (OSError, ValueError):
        return {}
    if not isinstance(data, dict):
        return {}
    notified = {}
    for key, value in data.items():
        try:
            notified[str(key)] = int(value)
        except (TypeError, ValueError):
            continue  # one corrupt entry must not lose the rest
    return notified


def save_notified(data):
    now_ms = int(time.time() * 1000)
    fresh = {}
    for key, value in data.items():
        try:
            stamp = int(value)
        except (TypeError, ValueError):
            continue
        if now_ms - stamp <= NOTIFIED_TTL_MS:
            fresh[key] = stamp
    try:
        with open(NOTIFIED_FILE, "w") as f:
            json.dump(fresh, f)
    except OSError as err:
        # Losing the dedup file means possible repeats next run, but
        # crashing here would also lose the run summary. Log loudly.
        print(f"WARNING: could not save {NOTIFIED_FILE}: {err}", flush=True)


def to_epoch_ms(value):
    """createdAt/updatedAt are int64 epoch-ms; tolerate Firestore
    Timestamps too, just in case. Anything else -> 0 (never recent)."""
    if isinstance(value, bool):
        return 0
    if isinstance(value, (int, float)):
        return int(value)
    to_dt = getattr(value, "to_datetime", None)
    if callable(to_dt):
        try:
            return int(to_dt().timestamp() * 1000)
        except Exception:
            return 0
    return 0


def status_of(order):
    """Canonical order status: uppercase string, '' when absent/bad."""
    status = order.get("status")
    if not isinstance(status, str):
        return ""
    return status.strip().upper()


def is_recent(value, cutoff_ms):
    """True when an epoch-ms/Timestamp field is after the cutoff.
    Verified in Python even though the query already filtered, so a
    wrong-typed field (which Firestore orders above numbers and would
    pass the range query) never counts as recent."""
    return to_epoch_ms(value) > cutoff_ms


def is_new_order_candidate(order, cutoff_ms):
    """Created in the window and not cancelled. Deliberately NOT
    status == 'PLACED': accept/pack before the first poll must still
    notify the vendor."""
    return is_recent(order.get("createdAt"), cutoff_ms) and status_of(order) != "CANCELLED"


def is_cancel_candidate(order, now_ms, cutoff_ms):
    """Cancelled and either created within the 6 h scan (catches
    customer cancels, which write no updatedAt) or updated within the
    normal window (catches vendor cancels of older orders)."""
    if status_of(order) != "CANCELLED":
        return False
    cancel_cutoff_ms = now_ms - CANCEL_SCAN_HOURS * 60 * 60 * 1000
    return is_recent(order.get("createdAt"), cancel_cutoff_ms) or is_recent(
        order.get("updatedAt"), cutoff_ms
    )


def rider_eligible(rider):
    """Approved riders only, and not switched offline. Missing
    approved = not approved; missing isOnline = online (legacy)."""
    return rider.get("approved") is True and rider.get("isOnline") is not False


def has_no_rider(order):
    """True when no rider has taken the order yet (riderId missing,
    empty or null)."""
    rider_id = order.get("riderId")
    return rider_id is None or rider_id == ""


def item_count(order):
    items = order.get("items")
    if not isinstance(items, list):
        return 0
    total = 0
    for it in items:
        if not isinstance(it, dict):
            continue
        try:
            qty = int(it.get("quantity") or it.get("qty") or 1)
        except (TypeError, ValueError):
            qty = 1
        total += max(qty, 0)
    return total


def _first_text(order, keys, default):
    for key in keys:
        value = order.get(key)
        if isinstance(value, str) and value.strip():
            return value
    return default


def shop_display_name(order):
    return _first_text(
        order, ("shopNameEn", "shopNameHi", "shopName"), "aapki dukaan"
    )


def customer_status_text(status, order):
    """(title, body) Hindi push for a customer status, or None when
    the status gets no customer push."""
    total = format_rupees(order.get("totalPaise"))
    shop = shop_display_name(order)
    texts = {
        "ACCEPTED": (
            f"Order accept ho gaya — {total}",
            f"{shop}: dukaan ne aapka order accept kar liya hai. Packing jald shuru hogi.",
        ),
        "PACKED": (
            f"Order pack ho gaya — {total}",
            f"{shop}: aapka order pack ho gaya hai, rider ka intezaar hai.",
        ),
        "OUT_FOR_DELIVERY": (
            f"Order nikal gaya — {total}",
            f"{shop}: rider aapka order lekar nikal gaya hai. Delivery OTP taiyaar rakho.",
        ),
        "DELIVERED": (
            f"Order deliver ho gaya — {total}",
            f"{shop}: aapka order deliver ho gaya hai. Dhanyavaad!",
        ),
    }
    return texts.get(status)


def init_firebase():
    key_json = os.environ.get("FIREBASE_KEY_JSON")
    if not key_json:
        print("ERROR: FIREBASE_KEY_JSON secret is not set.", file=sys.stderr)
        sys.exit(1)
    try:
        cred = credentials.Certificate(json.loads(key_json))
    except Exception as err:
        print(f"ERROR: FIREBASE_KEY_JSON is not valid JSON: {err}", file=sys.stderr)
        sys.exit(1)
    firebase_admin.initialize_app(cred)
    return firestore.client()


def _valid_token(token):
    return isinstance(token, str) and bool(token.strip())


def _send_push(order_id, token, title, body, data, channel_id, label):
    """One FCM send. Returns True on success, False on any failure —
    a bad token must never crash the run."""
    try:
        message_id = messaging.send(
            messaging.Message(
                token=token,
                notification=messaging.Notification(title=title, body=body),
                data={**data, "orderId": str(order_id)},
                android=messaging.AndroidConfig(
                    priority="high",
                    notification=messaging.AndroidNotification(
                        channel_id=channel_id,
                        sound="default",
                    ),
                ),
            )
        )
        print(f"[{order_id}] {label} push sent: {message_id}", flush=True)
        return True
    except Exception as err:
        code = getattr(err, "code", "unknown")
        if code in (
            "messaging/registration-token-not-registered",
            "messaging/invalid-registration-token",
        ):
            print(
                f"[{order_id}] stale {label} fcmToken, app refreshes it on next launch",
                flush=True,
            )
        else:
            print(f"[{order_id}] {label} FCM send failed ({code}): {err}", flush=True)
        return False


def send_to_shop(db, order_id, order, title, body, data):
    """Send one FCM push to the order's shop. Returns True on success."""
    shop_id = order.get("shopId")
    if not isinstance(shop_id, str) or not shop_id:
        print(f"[{order_id}] no shopId, skipping push", flush=True)
        return False
    try:
        snap = db.collection("shops").document(shop_id).get()
        if not snap.exists:
            print(f"[{order_id}] shop doc not found, skipping push", flush=True)
            return False
        shop = snap.to_dict() or {}
    except Exception as err:
        print(f"[{order_id}] could not read shop doc: {err}", flush=True)
        return False
    token = shop.get("fcmToken") if isinstance(shop, dict) else None
    if not _valid_token(token):
        print(f"[{order_id}] shop has no fcmToken, skipping push", flush=True)
        return False
    return _send_push(order_id, token, title, body, data, VENDOR_CHANNEL, "vendor")


def send_to_riders(db, order_id, order, title, body, data):
    """Send one FCM push to every eligible rider (approved and not
    offline). Returns True when at least one rider got the push."""
    tokens = []
    try:
        rider_snaps = list(db.collection("riders").stream())
    except Exception as err:
        print(f"[{order_id}] could not list riders: {err}", flush=True)
        return False
    for snap in rider_snaps:
        try:
            rider = snap.to_dict() or {}
        except Exception as err:
            print(f"[{order_id}] skipping unreadable rider doc: {err}", flush=True)
            continue
        if not isinstance(rider, dict) or not rider_eligible(rider):
            continue
        token = rider.get("fcmToken")
        if _valid_token(token) and token not in tokens:
            tokens.append(token)
    if not tokens:
        print(
            f"[{order_id}] no approved online riders with fcmToken, skipping push",
            flush=True,
        )
        return False
    sent = 0
    for token in tokens:
        if _send_push(order_id, token, title, body, data, RIDER_CHANNEL, "rider"):
            sent += 1
    return sent > 0


def send_to_customer(db, order_id, order, title, body, data):
    """Send one FCM push to the order's customer.
    Returns 'sent', 'missing' (no customerUid / user doc / token —
    skip quietly, caller must not mark notified or count failed) or
    'failed' (token exists but the send failed)."""
    customer_uid = order.get("customerUid")
    if not isinstance(customer_uid, str) or not customer_uid:
        print(f"[{order_id}] no customerUid, skipping customer push", flush=True)
        return "missing"
    try:
        snap = db.collection("users").document(customer_uid).get()
        if not snap.exists:
            print(f"[{order_id}] customer doc not found, skipping push", flush=True)
            return "missing"
        user = snap.to_dict() or {}
    except Exception as err:
        print(f"[{order_id}] could not read customer doc: {err}", flush=True)
        return "failed"
    token = user.get("fcmToken") if isinstance(user, dict) else None
    if not _valid_token(token):
        print(f"[{order_id}] customer has no fcmToken, skipping push", flush=True)
        return "missing"
    ok = _send_push(order_id, token, title, body, data, CUSTOMER_CHANNEL, "customer")
    return "sent" if ok else "failed"


def collect_orders(db, field, cutoff_ms):
    """[(doc_id, order_dict)] for orders where field > cutoff.
    Single-range query only. A failed query or one unreadable doc
    yields what it can instead of crashing the run."""
    docs = []
    try:
        snaps = db.collection("orders").where(field, ">", cutoff_ms).stream()
        for snap in snaps:
            try:
                order = snap.to_dict() or {}
                if not isinstance(order, dict):
                    order = {}
                docs.append((snap.id, order))
            except Exception as err:
                print(f"skipping unreadable order doc ({field} scan): {err}", flush=True)
    except Exception as err:
        print(f"orders {field} scan failed: {err}", flush=True)
    return docs


def main():
    db = init_firebase()
    notified = load_notified()
    now_ms = int(time.time() * 1000)
    cutoff = now_ms - WINDOW_MINUTES * 60 * 1000
    cancel_cutoff = now_ms - CANCEL_SCAN_HOURS * 60 * 60 * 1000
    sent = skipped = failed = 0

    # Two single-range queries feed every section below.
    created_docs = collect_orders(db, "createdAt", cancel_cutoff)
    updated_docs = collect_orders(db, "updatedAt", cutoff)

    # 1. New orders created in the window, whatever status they have
    #    reached by now (except cancelled) — accept-before-first-poll
    #    must still notify.
    try:
        for doc_id, order in created_docs:
            try:
                if not is_new_order_candidate(order, cutoff):
                    continue
                key = f"{doc_id}|new"
                if key in notified:
                    skipped += 1
                    continue
                total = format_rupees(order.get("totalPaise"))
                count = item_count(order)
                customer = _first_text(
                    order, ("customerName", "customerPhone"), "customer"
                )
                ok = send_to_shop(
                    db,
                    doc_id,
                    order,
                    title=f"Naya order — {total}",
                    body=f"{shop_display_name(order)}: {count} item{'s' if count != 1 else ''}, {customer} se. Turant dekho!",
                    data={"type": "new_order"},
                )
                if ok:
                    notified[key] = now_ms
                    sent += 1
                else:
                    failed += 1
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] new-order push error: {err}", flush=True)
    except Exception as err:
        print(f"new-order section failed: {err}", flush=True)

    # 2. Cancelled orders: 6 h createdAt scan (customer cancels write
    #    no updatedAt) UNION updated-in-window cancels (vendor cancels
    #    of older orders). Neutral body — actor is unknown.
    try:
        cancelled = {}
        for doc_id, order in created_docs + updated_docs:
            if doc_id not in cancelled and is_cancel_candidate(order, now_ms, cutoff):
                cancelled[doc_id] = order
        for doc_id, order in cancelled.items():
            try:
                key = f"{doc_id}|cancel"
                if key in notified:
                    skipped += 1
                    continue
                total = format_rupees(order.get("totalPaise"))
                ok = send_to_shop(
                    db,
                    doc_id,
                    order,
                    title=f"Order cancel — {total}",
                    body=f"{shop_display_name(order)}: order cancel ho gaya hai. Packing roko, app me check karo.",
                    data={"type": "order_cancelled"},
                )
                if ok:
                    notified[key] = now_ms
                    sent += 1
                else:
                    failed += 1
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] cancel push error: {err}", flush=True)
    except Exception as err:
        print(f"cancel section failed: {err}", flush=True)

    # 3. Orders packed in the window with no rider yet — notify every
    #    approved, not-offline rider. The dedup key is cleared when
    #    the order leaves the pool so a release-back notifies again.
    try:
        for doc_id, order in updated_docs:
            try:
                key = f"{doc_id}|rider"
                if status_of(order) == "PACKED" and has_no_rider(order):
                    if key in notified:
                        skipped += 1
                        continue
                    total = format_rupees(order.get("totalPaise"))
                    count = item_count(order)
                    ok = send_to_riders(
                        db,
                        doc_id,
                        order,
                        title=f"Naya delivery — {total}",
                        body=f"{shop_display_name(order)}: {count} item{'s' if count != 1 else ''}, pickup ke liye ready hai. Accept karo!",
                        data={"type": "rider_available_order"},
                    )
                    if ok:
                        notified[key] = now_ms
                        sent += 1
                    else:
                        failed += 1
                elif key in notified:
                    # Order taken, delivered or cancelled — out of pool.
                    del notified[key]
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] rider push error: {err}", flush=True)
    except Exception as err:
        print(f"rider section failed: {err}", flush=True)

    # 4. Customer status pushes for orders updated in the window.
    #    Missing token = skip quietly (not marked, not failed).
    try:
        for doc_id, order in updated_docs:
            try:
                status = status_of(order)
                if status not in CUSTOMER_STATUSES:
                    continue
                key = f"{doc_id}|cust|{status}"
                if key in notified:
                    skipped += 1
                    continue
                text = customer_status_text(status, order)
                if text is None:
                    continue
                title, body = text
                result = send_to_customer(
                    db,
                    doc_id,
                    order,
                    title=title,
                    body=body,
                    data={"type": "order_status", "status": status},
                )
                if result == "sent":
                    notified[key] = now_ms
                    sent += 1
                elif result == "failed":
                    failed += 1
                # "missing": leave unmarked so a later poll can retry
                # once the customer app saves a token.
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] customer push error: {err}", flush=True)
    except Exception as err:
        print(f"customer section failed: {err}", flush=True)

    save_notified(notified)
    print(f"done: sent={sent} skipped={skipped} failed={failed}", flush=True)


if __name__ == "__main__":
    main()
