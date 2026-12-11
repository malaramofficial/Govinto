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

IMPORTANT — GitHub cron is unreliable: observed 2026-12-11, the
"*/5 * * * *" schedule fired only ONE scheduled run in ~22 hours
(~264 expected). GitHub delays/drops scheduled runs, especially on
public repos at busy times. Therefore every window below is 24 HOURS,
not 15 minutes: a cron gap of many hours must not permanently lose a
push. Duplicates are prevented by the dedup cache (notified.json,
24 h TTL), not by a narrow window. The trade-off is that after a long
gap (or on the first run after this change / a cache loss) a push can
arrive late, once — far better than never. Android ttl + collapse_key
+ notification tag (see _send_push) make a late/stale push replace,
not stack on top of, any earlier one for the same order + audience.

Behaviour (all windows 24 h; dedup key in brackets):
  - Order created in the last 24 h with status PLACED, ACCEPTED or
    PACKED -> "Naya order — ₹X" to the shop's fcmToken
    (channel "govinto_vendor_new_order") ["<id>|new"]. Keying on
    createdAt rather than status == "PLACED" means an order the
    vendor accepts/packs before the first poll after it was placed
    still notifies (round-3 X-9). DELIVERED / OUT_FOR_DELIVERY /
    CANCELLED / unknown statuses get NO vendor-new push: by then a
    "naya order" alert is stale noise (cancel has its own push).
  - Order CANCELLED and (created in the last 24 h OR updated in the
    last 24 h) -> "Order cancel — ₹X" to the shop's fcmToken
    ["<id>|cancel"]. The createdAt scan exists because a CUSTOMER
    cancel writes only status — no updatedAt (round-3 X-5) — so an
    updatedAt-only window never sees it. The body is neutral
    ("order cancel ho gaya hai"): the poller cannot tell whether the
    customer or the vendor cancelled, and must not claim the
    customer did.
  - Order PACKED with NO rider yet (riderId missing/empty/null) and
    created in the last 24 h, REGARDLESS of updatedAt age (still in
    the pool = still relevant, even if packed hours ago)
      -> "Naya delivery — ₹X" to every ELIGIBLE rider's fcmToken
      (riders/{uid}.fcmToken, channel "govinto_rider_new_order")
      ["<id>|rider|<riderUid>" — PER RIDER, so a rider who is
      approved / comes online / registers a token after the first
      blast still gets the push on a later poll, while riders who
      already got it are not re-pushed]. Eligible = approved is
      exactly true AND isOnline is not false: a missing approved
      means NOT approved (new riders wait for approval), while a
      missing isOnline means online (legacy profiles predate the
      switch). All rider keys for an order are cleared when a poll
      sees the order leave the pool (accepted / out for delivery /
      delivered / cancelled / aged out), so a release-back into the
      pool notifies again — unless accept and release both happen
      between two polls, in which case no poll ever saw the
      intermediate state and the keys stay set. Migration: the old
      single key "<id>|rider" is honoured as already-notified for
      everyone (no duplicate blast on upgrade) and cleared with the
      rest when the order leaves the pool.
  - Order created or updated in the last 24 h with status ACCEPTED,
    PACKED, OUT_FOR_DELIVERY, DELIVERED or CANCELLED
      -> Hindi status push to users/{customerUid}.fcmToken
      (channel "govinto_customer_orders",
      data {type: "order_status", orderId, status})
      ["<id>|cust|<status>"]. The CANCELLED body is neutral about
      who cancelled. A customer with no token (missing user doc /
      missing fcmToken) is skipped with a logged reason: not marked
      notified, not counted as failed, retried on later polls while
      the order is still in the window. If the status moves twice
      between polls only the latest status notifies.

How it runs:
  - .github/workflows/fcm-notify.yml runs this script every 5 min
    (cron "*/5 * * * *") plus on manual dispatch. Treat the cron as
    best-effort only (see above); the 24 h windows are the safety net.
  - The Firebase service-account key goes in as a GitHub repo SECRET
    named FIREBASE_KEY_JSON (the whole JSON text). NEVER in code.
    Use the RESTRICTED service account govinto-fcm-sender@... (roles:
    Firebase Cloud Messaging Admin + Cloud Datastore Viewer). It is
    Firestore READ-ONLY except for one best-effort write: clearing a
    stale fcmToken (set to "") after FCM says UNREGISTERED /
    invalid-registration-token. With a read-only SA that write is
    denied; the script logs "cannot clear token: SA needs Datastore
    User role" and carries on (the app refreshes its token on next
    launch anyway). Granting Cloud Datastore User would make the
    cleanup work; nothing else here writes Firestore — no
    restock-on-cancel, no "notified" markers on order docs. Dedup
    lives only in the cache file below.
  - Duplicates are avoided with a notified.json file, restored and
    saved between runs by actions/cache (key fcm-notified-<run_id>).
    A fresh runner has no memory, so the cache is the dedup store.
    Entries live 24 h (NOTIFIED_TTL_MS), which always outlives the
    24 h scan window for an event notified after it happened, so an
    event cannot re-notify at the window boundary.

Robustness:
  - One bad doc or bad token never crashes the run: every doc, every
    token send and every section is isolated, the failure is logged
    with a clear reason (no token / already notified / not approved
    or offline counts / FCM error code), and notified.json is still
    saved so already-sent pushes do not repeat next run.
  - A failed Firestore query logs "ERROR: ..." loudly (it must never
    look like "no orders"), the other query/section still runs, and
    the process still exits 0 so the workflow's cache step saves the
    dedup file for whatever did send. Rider keys for orders not seen
    in either scan are only swept when BOTH queries succeeded — a
    failed query must not wipe dedup and cause a re-blast.
  - Queries use a single range filter only (createdAt / updatedAt),
    with all other filtering in Python — so no Firestore composite
    index is needed. Two queries per run: orders created in the last
    24 h and orders updated in the last 24 h, merged by doc id.

Caveats (same jugaad class as HF, not a production SLA):
  - A notification can arrive late — minutes normally, hours if
    GitHub drops scheduled runs. The 24 h window means it still
    arrives; it does not make GitHub's cron punctual.
  - Orders older than 24 h are skipped — if NO run happens for over
    24 h, those pushes never send (the apps still show the orders).
  - Scheduled workflows run only on the DEFAULT branch (main) and are
    auto-disabled after 60 days with no repository activity.
"""

import datetime
import json
import os
import sys
import time

import firebase_admin
from firebase_admin import credentials, firestore, messaging

# 24 h, not 15 min: GitHub cron gaps must not lose pushes (see header).
WINDOW_HOURS = 24
WINDOW_MS = WINDOW_HOURS * 60 * 60 * 1000
NOTIFIED_FILE = os.environ.get("NOTIFIED_FILE", "notified.json")
NOTIFIED_TTL_MS = 24 * 60 * 60 * 1000
# A push that cannot be delivered within an hour is stale; let FCM
# drop it instead of delivering an ancient alert when a phone returns.
PUSH_TTL_SECONDS = 3600

VENDOR_CHANNEL = "govinto_vendor_new_order"
RIDER_CHANNEL = "govinto_rider_new_order"
CUSTOMER_CHANNEL = "govinto_customer_orders"

# Vendor-new only while the order is still actionable for the shop.
VENDOR_NEW_STATUSES = ("PLACED", "ACCEPTED", "PACKED")
CUSTOMER_STATUSES = ("ACCEPTED", "PACKED", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED")

# FCM error codes meaning "this token is dead, stop using it".
STALE_TOKEN_CODES = (
    "messaging/registration-token-not-registered",
    "messaging/invalid-registration-token",
    "UNREGISTERED",
)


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
    """Created in the 24 h window and still actionable for the shop
    (PLACED/ACCEPTED/PACKED). Deliberately NOT status == 'PLACED':
    accept/pack before the first poll must still notify the vendor.
    DELIVERED/OUT_FOR_DELIVERY/CANCELLED/unknown: no stale alert."""
    return is_recent(order.get("createdAt"), cutoff_ms) and status_of(order) in VENDOR_NEW_STATUSES


def is_cancel_candidate(order, cutoff_ms):
    """Cancelled and either created within 24 h (catches customer
    cancels, which write no updatedAt) or updated within 24 h
    (catches vendor cancels of older orders)."""
    if status_of(order) != "CANCELLED":
        return False
    return is_recent(order.get("createdAt"), cutoff_ms) or is_recent(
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


def is_rider_pool_candidate(order, cutoff_ms):
    """PACKED, no rider yet, created within 24 h — regardless of
    updatedAt age. Still in the pool = still relevant."""
    return (
        status_of(order) == "PACKED"
        and has_no_rider(order)
        and is_recent(order.get("createdAt"), cutoff_ms)
    )


def is_customer_candidate(order, cutoff_ms):
    """Customer-notifiable status and created or updated within 24 h
    (createdAt catches customer cancels, which write no updatedAt)."""
    if status_of(order) not in CUSTOMER_STATUSES:
        return False
    return is_recent(order.get("createdAt"), cutoff_ms) or is_recent(
        order.get("updatedAt"), cutoff_ms
    )


def legacy_rider_key(order_id):
    """Pre-per-rider dedup key. Honoured as already-notified for all
    riders so upgrading never causes one duplicate blast."""
    return f"{order_id}|rider"


def rider_key(order_id, rider_uid):
    return f"{order_id}|rider|{rider_uid}"


def clear_rider_keys(notified, order_id):
    """Delete every rider dedup key for one order (legacy + per-rider).
    Returns how many were removed. Other orders' keys are untouched —
    the prefix includes the trailing '|' so order 'abc' never matches
    order 'abcd'."""
    prefix = f"{order_id}|rider|"
    doomed = [
        key
        for key in notified
        if key == legacy_rider_key(order_id) or key.startswith(prefix)
    ]
    for key in doomed:
        del notified[key]
    return len(doomed)


def sweep_rider_keys_for_unseen(notified, seen_order_ids):
    """Clear rider keys whose order appeared in NEITHER scan (aged out
    of the 24 h window / deleted). Caller must only invoke this when
    both queries succeeded. Returns how many keys were removed."""
    doomed = []
    for key in notified:
        parts = key.split("|")
        if len(parts) >= 2 and parts[1] == "rider" and parts[0] not in seen_order_ids:
            doomed.append(key)
    for key in doomed:
        del notified[key]
    return len(doomed)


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
    the status gets no customer push. CANCELLED is neutral about who
    cancelled — the poller cannot know."""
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
        "CANCELLED": (
            f"Order cancel ho gaya — {total}",
            f"{shop}: aapka order cancel ho gaya hai. Koi dikkat ho to dukaan se sampark karo.",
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


def is_stale_token_error(err):
    return getattr(err, "code", None) in STALE_TOKEN_CODES


def clear_stale_token(db, collection, doc_id, order_id, label):
    """Best-effort: blank a dead fcmToken so later polls skip fast
    instead of failing on it every run. The SA is normally read-only
    (Cloud Datastore Viewer), so a permission error is expected —
    log exactly what role would fix it, never crash."""
    try:
        db.collection(collection).document(doc_id).update({"fcmToken": ""})
        print(
            f"[{order_id}] cleared stale {label} fcmToken on {collection}/{doc_id}",
            flush=True,
        )
        return True
    except Exception as err:
        code = str(getattr(err, "code", "") or "")
        text = f"{code} {err}".lower()
        if "permission" in text or "datastore" in text and "denied" in text:
            print(
                f"[{order_id}] cannot clear token: SA needs Datastore User role "
                f"({collection}/{doc_id}: {err})",
                flush=True,
            )
        else:
            print(
                f"[{order_id}] cannot clear token on {collection}/{doc_id}: {err}",
                flush=True,
            )
        return False


def _android_config(order_id, audience, channel_id):
    """High priority (wake a closed app), 1 h TTL (drop stale pushes),
    collapse_key + notification tag per order+audience so a newer
    push for the same order replaces the old one instead of stacking."""
    tag = f"{order_id}-{audience}"
    return messaging.AndroidConfig(
        priority="high",
        ttl=datetime.timedelta(seconds=PUSH_TTL_SECONDS),
        collapse_key=tag,
        notification=messaging.AndroidNotification(
            channel_id=channel_id,
            sound="default",
            tag=tag,
        ),
    )


def _send_push(order_id, token, title, body, data, channel_id, label, db=None, token_ref=None):
    """One FCM send. Returns True on success, False on any failure —
    a bad token must never crash the run. token_ref=(collection,
    doc_id) enables stale-token cleanup on UNREGISTERED errors."""
    try:
        message_id = messaging.send(
            messaging.Message(
                token=token,
                notification=messaging.Notification(title=title, body=body),
                data={**data, "orderId": str(order_id)},
                android=_android_config(order_id, label, channel_id),
            )
        )
        print(f"[{order_id}] {label} push sent: {message_id}", flush=True)
        return True
    except Exception as err:
        code = getattr(err, "code", "unknown")
        if is_stale_token_error(err):
            print(
                f"[{order_id}] {label} FCM send failed ({code}): stale fcmToken, "
                f"app refreshes it on next launch",
                flush=True,
            )
            if db is not None and token_ref is not None:
                clear_stale_token(db, token_ref[0], token_ref[1], order_id, label)
        else:
            print(f"[{order_id}] {label} FCM send failed ({code}): {err}", flush=True)
        return False


def send_to_shop(db, order_id, order, title, body, data):
    """Send one FCM push to the order's shop.
    Returns 'sent', 'missing' (no shopId / shop doc / token — skip,
    caller must not mark notified) or 'failed'."""
    shop_id = order.get("shopId")
    if not isinstance(shop_id, str) or not shop_id:
        print(f"[{order_id}] skip vendor push: no shopId on order", flush=True)
        return "missing"
    try:
        snap = db.collection("shops").document(shop_id).get()
        if not snap.exists:
            print(f"[{order_id}] skip vendor push: shop doc {shop_id} not found", flush=True)
            return "missing"
        shop = snap.to_dict() or {}
    except Exception as err:
        print(f"[{order_id}] vendor push failed: could not read shop doc {shop_id}: {err}", flush=True)
        return "failed"
    token = shop.get("fcmToken") if isinstance(shop, dict) else None
    if not _valid_token(token):
        print(f"[{order_id}] skip vendor push: shop {shop_id} has no fcmToken", flush=True)
        return "missing"
    ok = _send_push(
        order_id, token, title, body, data, VENDOR_CHANNEL, "vendor",
        db=db, token_ref=("shops", shop_id),
    )
    return "sent" if ok else "failed"


def send_to_riders(db, order_id, order, title, body, data, notified, now_ms):
    """Send one FCM push to every eligible rider who has not already
    been notified for this order (per-rider dedup keys, marked here
    on success). Returns (sent, skipped, failed) counts. Every skip
    is logged with its reason, including not-approved / offline /
    no-token totals."""
    if legacy_rider_key(order_id) in notified:
        print(
            f"[{order_id}] skip rider push: legacy dedup key "
            f"{legacy_rider_key(order_id)} present (already notified pre-upgrade)",
            flush=True,
        )
        return (0, 1, 0)
    try:
        rider_snaps = list(db.collection("riders").stream())
    except Exception as err:
        print(f"[{order_id}] rider push failed: could not list riders: {err}", flush=True)
        return (0, 0, 1)

    sent = skipped = failed = 0
    not_approved = offline = no_token = already = 0
    seen_tokens = set()
    for snap in rider_snaps:
        rider_uid = snap.id
        try:
            rider = snap.to_dict() or {}
        except Exception as err:
            failed += 1
            print(f"[{order_id}] rider {rider_uid}: unreadable rider doc: {err}", flush=True)
            continue
        if not isinstance(rider, dict) or rider.get("approved") is not True:
            not_approved += 1
            continue
        if rider.get("isOnline") is False:
            offline += 1
            continue
        key = rider_key(order_id, rider_uid)
        if key in notified:
            already += 1
            skipped += 1
            continue
        token = rider.get("fcmToken")
        if not _valid_token(token):
            no_token += 1
            skipped += 1
            print(f"[{order_id}] skip rider {rider_uid}: no fcmToken", flush=True)
            continue
        if token in seen_tokens:
            # Same device under two rider docs: one push is enough,
            # mark this uid notified so it is not retried every poll.
            notified[key] = now_ms
            skipped += 1
            print(
                f"[{order_id}] skip rider {rider_uid}: same fcmToken as another rider, already pushed",
                flush=True,
            )
            continue
        seen_tokens.add(token)
        if _send_push(
            order_id, token, title, body, data, RIDER_CHANNEL, "rider",
            db=db, token_ref=("riders", rider_uid),
        ):
            notified[key] = now_ms
            sent += 1
        else:
            failed += 1
    print(
        f"[{order_id}] rider pool: sent={sent} already_notified={already} "
        f"not_approved={not_approved} offline={offline} no_token={no_token} failed={failed}",
        flush=True,
    )
    if sent == 0 and failed == 0 and already == 0:
        # Nobody could be pushed at all (no eligible rider / no token):
        # count one skip so the summary shows the order was seen.
        skipped += 1
        print(
            f"[{order_id}] skip rider push: no approved online rider with fcmToken yet",
            flush=True,
        )
    return (sent, skipped, failed)


def send_to_customer(db, order_id, order, title, body, data):
    """Send one FCM push to the order's customer.
    Returns 'sent', 'missing' (no customerUid / user doc / token —
    skip, caller must not mark notified or count failed) or
    'failed' (token exists but the send failed)."""
    customer_uid = order.get("customerUid")
    if not isinstance(customer_uid, str) or not customer_uid:
        print(f"[{order_id}] skip customer push: no customerUid on order", flush=True)
        return "missing"
    try:
        snap = db.collection("users").document(customer_uid).get()
        if not snap.exists:
            print(f"[{order_id}] skip customer push: user doc {customer_uid} not found", flush=True)
            return "missing"
        user = snap.to_dict() or {}
    except Exception as err:
        print(f"[{order_id}] customer push failed: could not read user doc {customer_uid}: {err}", flush=True)
        return "failed"
    token = user.get("fcmToken") if isinstance(user, dict) else None
    if not _valid_token(token):
        print(f"[{order_id}] skip customer push: customer {customer_uid} has no fcmToken", flush=True)
        return "missing"
    ok = _send_push(
        order_id, token, title, body, data, CUSTOMER_CHANNEL, "customer",
        db=db, token_ref=("users", customer_uid),
    )
    return "sent" if ok else "failed"


def collect_orders(db, field, cutoff_ms):
    """([(doc_id, order_dict)], ok) for orders where field > cutoff.
    Single-range query only. A failed query logs ERROR loudly and
    returns ok=False (never silently looks like "no orders"); one
    unreadable doc is skipped, the rest are still returned."""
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
        print(f"ERROR: orders {field} scan FAILED: {err}", flush=True)
        return docs, False
    return docs, True


def main():
    db = init_firebase()
    notified = load_notified()
    now_ms = int(time.time() * 1000)
    cutoff = now_ms - WINDOW_MS
    sent = skipped = failed = 0

    # Two single-range queries (24 h each) feed every section below.
    created_docs, created_ok = collect_orders(db, "createdAt", cutoff)
    updated_docs, updated_ok = collect_orders(db, "updatedAt", cutoff)
    if not (created_ok and updated_ok):
        # Loud, but exit 0 at the end (no sys.exit): whatever did send
        # must have its dedup saved by the workflow cache step, and a
        # red run would not retry sooner than the next cron tick.
        print(
            "ERROR: at least one orders query failed above — results are "
            "PARTIAL, this does not mean there are no orders",
            flush=True,
        )
    # Merge by doc id; the updatedAt copy overlays the createdAt copy.
    orders = {}
    for doc_id, order in created_docs:
        orders[doc_id] = order
    for doc_id, order in updated_docs:
        orders[doc_id] = order
    print(
        f"scan: created_24h={len(created_docs)} updated_24h={len(updated_docs)} "
        f"unique_orders={len(orders)}",
        flush=True,
    )

    # 1. New orders created in the 24 h window, status still actionable
    #    (PLACED/ACCEPTED/PACKED) — accept-before-first-poll must still
    #    notify; DELIVERED/CANCELLED/etc. must not get a stale alert.
    try:
        for doc_id, order in orders.items():
            try:
                if not is_recent(order.get("createdAt"), cutoff):
                    continue
                if status_of(order) not in VENDOR_NEW_STATUSES:
                    print(
                        f"[{doc_id}] skip vendor-new push: status "
                        f"{status_of(order) or '(missing)'} not in {VENDOR_NEW_STATUSES}",
                        flush=True,
                    )
                    skipped += 1
                    continue
                key = f"{doc_id}|new"
                if key in notified:
                    print(f"[{doc_id}] skip vendor-new push: already notified", flush=True)
                    skipped += 1
                    continue
                total = format_rupees(order.get("totalPaise"))
                count = item_count(order)
                customer = _first_text(
                    order, ("customerName", "customerPhone"), "customer"
                )
                result = send_to_shop(
                    db,
                    doc_id,
                    order,
                    title=f"Naya order — {total}",
                    body=f"{shop_display_name(order)}: {count} item{'s' if count != 1 else ''}, {customer} se. Turant dekho!",
                    data={"type": "new_order"},
                )
                if result == "sent":
                    notified[key] = now_ms
                    sent += 1
                elif result == "failed":
                    failed += 1
                else:  # missing shop/token: retry on a later poll
                    skipped += 1
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] vendor-new push error: {err}", flush=True)
    except Exception as err:
        print(f"ERROR: vendor-new section failed: {err}", flush=True)

    # 2. Cancelled orders (created OR updated within 24 h) -> shop.
    #    Neutral body — actor is unknown.
    try:
        for doc_id, order in orders.items():
            try:
                if not is_cancel_candidate(order, cutoff):
                    continue
                key = f"{doc_id}|cancel"
                if key in notified:
                    print(f"[{doc_id}] skip vendor-cancel push: already notified", flush=True)
                    skipped += 1
                    continue
                total = format_rupees(order.get("totalPaise"))
                result = send_to_shop(
                    db,
                    doc_id,
                    order,
                    title=f"Order cancel — {total}",
                    body=f"{shop_display_name(order)}: order cancel ho gaya hai. Packing roko, app me check karo.",
                    data={"type": "order_cancelled"},
                )
                if result == "sent":
                    notified[key] = now_ms
                    sent += 1
                elif result == "failed":
                    failed += 1
                else:
                    skipped += 1
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] vendor-cancel push error: {err}", flush=True)
    except Exception as err:
        print(f"ERROR: vendor-cancel section failed: {err}", flush=True)

    # 3. Rider pool: PACKED + no rider + created within 24 h, whatever
    #    updatedAt says. Per-rider dedup inside send_to_riders. Keys
    #    are cleared when the order leaves the pool so a release-back
    #    notifies again.
    try:
        for doc_id, order in orders.items():
            try:
                if is_rider_pool_candidate(order, cutoff):
                    total = format_rupees(order.get("totalPaise"))
                    count = item_count(order)
                    r_sent, r_skipped, r_failed = send_to_riders(
                        db,
                        doc_id,
                        order,
                        title=f"Naya delivery — {total}",
                        body=f"{shop_display_name(order)}: {count} item{'s' if count != 1 else ''}, pickup ke liye ready hai. Accept karo!",
                        data={"type": "rider_available_order"},
                        notified=notified,
                        now_ms=now_ms,
                    )
                    sent += r_sent
                    skipped += r_skipped
                    failed += r_failed
                else:
                    removed = clear_rider_keys(notified, doc_id)
                    if removed:
                        print(
                            f"[{doc_id}] order left rider pool (status "
                            f"{status_of(order) or '(missing)'}), cleared {removed} rider dedup key(s)",
                            flush=True,
                        )
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] rider push error: {err}", flush=True)
        if created_ok and updated_ok:
            removed = sweep_rider_keys_for_unseen(notified, set(orders))
            if removed:
                print(
                    f"cleared {removed} rider dedup key(s) for orders outside the 24h window",
                    flush=True,
                )
        else:
            print(
                "skip rider dedup sweep: a query failed, unseen orders may still be in the pool",
                flush=True,
            )
    except Exception as err:
        print(f"ERROR: rider section failed: {err}", flush=True)

    # 4. Customer status pushes (incl. CANCELLED), created or updated
    #    within 24 h. Missing token = skip (not marked, not failed).
    try:
        for doc_id, order in orders.items():
            try:
                if not is_customer_candidate(order, cutoff):
                    continue
                status = status_of(order)
                key = f"{doc_id}|cust|{status}"
                if key in notified:
                    print(
                        f"[{doc_id}] skip customer push ({status}): already notified",
                        flush=True,
                    )
                    skipped += 1
                    continue
                text = customer_status_text(status, order)
                if text is None:
                    print(
                        f"[{doc_id}] skip customer push: no text for status {status}",
                        flush=True,
                    )
                    skipped += 1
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
                else:  # missing: retry once the app saves a token
                    skipped += 1
            except Exception as err:
                failed += 1
                print(f"[{doc_id}] customer push error: {err}", flush=True)
    except Exception as err:
        print(f"ERROR: customer section failed: {err}", flush=True)

    save_notified(notified)
    print(f"done: sent={sent} skipped={skipped} failed={failed}", flush=True)
    # Exit 0 even after a partial query failure (see above): the
    # workflow cache step must save dedup for whatever did send.


if __name__ == "__main__":
    main()
