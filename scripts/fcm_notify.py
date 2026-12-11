"""
Govinto — FCM order alerts via GitHub Actions (FREE, no billing, no server).

Why this exists: the vendor app has the FCM CLIENT side
(VendorMessagingService, channel "govinto_vendor_new_order", fcmToken on
the shop doc), but nothing on the server ever sends a push. A closed
vendor app cannot wake itself. Cloud Functions would be the normal
sender, but deploying ANY function needs a billing account (Cloud Build
+ Artifact Registry require billing) and the project is on Spark.
Hugging Face Spaces was the first free workaround, but its free
CPU Basic quota is stuck at 403, so this is the second one: a scheduled
GitHub Actions workflow that polls Firestore every 5 minutes and sends
the same FCM pushes. The repo is PUBLIC, so scheduled runs are free
(unlimited minutes for public repos).

Behaviour — identical to the Cloud Function / HF versions:
  - Order created in the last 15 min with status "PLACED"
      -> "Naya order — ₹X" to the shop's fcmToken.
  - Order updated in the last 15 min with status "CANCELLED"
      -> "Order cancel — ₹X" to the shop's fcmToken.
  - Order updated in the last 15 min with status "PACKED" and NO rider
      yet (riderId missing/empty/null)
      -> "Naya delivery — ₹X" to EVERY rider's fcmToken
      (riders/{uid}.fcmToken, channel "govinto_rider_new_order").
      Rider accepts in the app; first accept wins (Firestore
      transaction in the app). v1 does NOT filter by the rider's
      Online/Offline switch — the app's own available-orders list
      doesn't either.

How it runs:
  - .github/workflows/fcm-notify.yml runs this script every 5 min
    (cron "*/5 * * * *") plus on manual dispatch.
  - The Firebase service-account key goes in as a GitHub repo SECRET
    named FIREBASE_KEY_JSON (the whole JSON text). NEVER in code.
    Use the RESTRICTED service account govinto-fcm-sender@... (roles:
    Firebase Cloud Messaging Admin + Cloud Datastore Viewer).
  - Duplicates are avoided with a notified.json file, restored and
    saved between runs by actions/cache (key fcm-notified-<run_id>).
    A fresh runner has no memory, so the cache is the dedup store.

Caveats (same jugaad class as HF, not a production SLA):
  - A notification can arrive up to ~5 min late (poll interval), and
    GitHub can delay or drop a scheduled run at busy times.
  - Orders older than the 15-min window are skipped — if a run is
    dropped, those orders never notify (the vendor still sees them
    in the app). The window is wider than the interval for tolerance.
  - Scheduled workflows run only on the DEFAULT branch (main) and are
    auto-disabled after 60 days with no repository activity.
  - Queries use a single range filter only (createdAt / updatedAt),
    with the status filter in Python — so no Firestore composite
    index is needed.
"""

import json
import os
import sys
import time

import firebase_admin
from firebase_admin import credentials, firestore, messaging

WINDOW_MINUTES = 15
NOTIFIED_FILE = os.environ.get("NOTIFIED_FILE", "notified.json")
NOTIFIED_TTL_MS = 24 * 60 * 60 * 1000


def format_rupees(total_paise):
    """totalPaise (Long, paise) -> '₹350' with Indian digit grouping."""
    try:
        rupees = int((total_paise or 0) // 100)
    except (TypeError, ValueError):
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
        if isinstance(data, dict):
            return {str(k): int(v) for k, v in data.items()}
    except (OSError, ValueError):
        pass
    return {}


def save_notified(data):
    now_ms = int(time.time() * 1000)
    fresh = {k: v for k, v in data.items() if now_ms - int(v) <= NOTIFIED_TTL_MS}
    with open(NOTIFIED_FILE, "w") as f:
        json.dump(fresh, f)


def to_epoch_ms(value):
    """createdAt/updatedAt are int64 epoch-ms; tolerate Firestore
    Timestamps too, just in case."""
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


def item_count(order):
    items = order.get("items") or []
    total = 0
    for it in items:
        if isinstance(it, dict):
            total += int(it.get("quantity") or it.get("qty") or 1)
    return total


def shop_display_name(order):
    return (
        order.get("shopNameEn")
        or order.get("shopNameHi")
        or order.get("shopName")
        or "aapki dukaan"
    )


def has_no_rider(order):
    """True when no rider has taken the order yet (riderId missing,
    empty or null). Guarded with 'in' — reading a missing field errors
    in rules, and .get() returning None is the same here."""
    rider_id = order.get("riderId")
    return rider_id is None or rider_id == ""


def send_to_riders(db, order_id, order, title, body, data):
    """Send one FCM push to EVERY rider (all riders/{uid}.fcmToken).
    Returns True when at least one rider got the push. A rider with a
    stale token is skipped with a warning, like the shop sender."""
    tokens = []
    try:
        for snap in db.collection("riders").stream():
            rider = snap.to_dict() or {}
            token = rider.get("fcmToken")
            if token:
                tokens.append(token)
    except Exception as err:
        print(f"[{order_id}] could not list riders: {err}", flush=True)
        return False
    if not tokens:
        print(f"[{order_id}] no riders with fcmToken yet, skipping push", flush=True)
        return False
    sent = 0
    for token in tokens:
        try:
            message_id = messaging.send(
                messaging.Message(
                    token=token,
                    notification=messaging.Notification(title=title, body=body),
                    data={**data, "orderId": str(order_id)},
                    android=messaging.AndroidConfig(
                        priority="high",
                        notification=messaging.AndroidNotification(
                            channel_id="govinto_rider_new_order",
                            sound="default",
                        ),
                    ),
                )
            )
            print(f"[{order_id}] rider push sent: {message_id}", flush=True)
            sent += 1
        except Exception as err:  # never crash the run on a bad token
            code = getattr(err, "code", "unknown")
            if code in (
                "messaging/registration-token-not-registered",
                "messaging/invalid-registration-token",
            ):
                print(
                    f"[{order_id}] stale rider fcmToken, rider app refreshes it on next launch",
                    flush=True,
                )
            else:
                print(f"[{order_id}] rider FCM send failed ({code}): {err}", flush=True)
    return sent > 0


def send_to_shop(db, order_id, order, title, body, data):
    """Send one FCM push to the order's shop. Returns True on success."""
    shop_id = order.get("shopId")
    if not shop_id:
        print(f"[{order_id}] no shopId, skipping push", flush=True)
        return False
    snap = db.collection("shops").document(shop_id).get()
    if not snap.exists:
        print(f"[{order_id}] shop doc not found, skipping push", flush=True)
        return False
    shop = snap.to_dict() or {}
    token = shop.get("fcmToken")
    if not token:
        print(f"[{order_id}] shop has no fcmToken, skipping push", flush=True)
        return False
    try:
        message_id = messaging.send(
            messaging.Message(
                token=token,
                notification=messaging.Notification(title=title, body=body),
                data={**data, "orderId": str(order_id)},
                android=messaging.AndroidConfig(
                    priority="high",
                    notification=messaging.AndroidNotification(
                        channel_id="govinto_vendor_new_order",
                        sound="default",
                    ),
                ),
            )
        )
        print(f"[{order_id}] push sent: {message_id}", flush=True)
        return True
    except Exception as err:  # never crash the run on a bad token
        code = getattr(err, "code", "unknown")
        if code in (
            "messaging/registration-token-not-registered",
            "messaging/invalid-registration-token",
        ):
            print(
                f"[{order_id}] stale fcmToken, vendor app refreshes it on next launch",
                flush=True,
            )
        else:
            print(f"[{order_id}] FCM send failed ({code}): {err}", flush=True)
        return False


def main():
    db = init_firebase()
    notified = load_notified()
    now_ms = int(time.time() * 1000)
    cutoff = now_ms - WINDOW_MINUTES * 60 * 1000
    sent = skipped = failed = 0

    # New orders placed in the window.
    for doc in db.collection("orders").where("createdAt", ">", cutoff).stream():
        order = doc.to_dict() or {}
        if order.get("status") != "PLACED":
            continue
        key = f"{doc.id}|new"
        if key in notified:
            skipped += 1
            continue
        total = format_rupees(order.get("totalPaise"))
        count = item_count(order)
        customer = order.get("customerName") or order.get("customerPhone") or "customer"
        ok = send_to_shop(
            db,
            doc.id,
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

    # Orders cancelled in the window.
    for doc in db.collection("orders").where("updatedAt", ">", cutoff).stream():
        order = doc.to_dict() or {}
        if order.get("status") != "CANCELLED":
            continue
        key = f"{doc.id}|cancel"
        if key in notified:
            skipped += 1
            continue
        total = format_rupees(order.get("totalPaise"))
        ok = send_to_shop(
            db,
            doc.id,
            order,
            title=f"Order cancel — {total}",
            body=f"{shop_display_name(order)}: customer ne order cancel kar diya hai. Packing roko.",
            data={"type": "order_cancelled"},
        )
        if ok:
            notified[key] = now_ms
            sent += 1
        else:
            failed += 1

    # Orders packed in the window with no rider yet — notify all riders.
    # The rider dedup key is cleared when the order leaves the pool
    # (accepted, delivered, out for delivery, cancelled) so that a
    # release-back into the pool notifies again.
    for doc in db.collection("orders").where("updatedAt", ">", cutoff).stream():
        order = doc.to_dict() or {}
        key = f"{doc.id}|rider"
        if order.get("status") == "PACKED" and has_no_rider(order):
            if key in notified:
                skipped += 1
                continue
            total = format_rupees(order.get("totalPaise"))
            count = item_count(order)
            ok = send_to_riders(
                db,
                doc.id,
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
            # Order taken, delivered or cancelled — out of the pool.
            del notified[key]

    save_notified(notified)
    print(f"done: sent={sent} skipped={skipped} failed={failed}", flush=True)


if __name__ == "__main__":
    main()
