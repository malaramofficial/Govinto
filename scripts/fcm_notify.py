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
      exactly true AND isOnline is not false AND the rider is not
      busy on another order (riders/{uid}.activeOrderId missing or
      empty): a missing approved means NOT approved (new riders wait
      for approval), while a missing isOnline means online (legacy
      profiles predate the switch). A busy rider is skipped WITHOUT
      marking his per-rider dedup key, so once he completes that
      order he still gets the push on a later poll if this order is
      still in the pool — Rohit's rule (2026-12-17): one order at a
      time, and a busy rider is not shown new orders. All rider keys for an order are cleared when a poll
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
  - .github/workflows/fcm-notify.yml starts this script on an
    off-peak cron plus manual dispatch, with a concurrency group so
    only one copy runs at a time and a 360 min job timeout. Because
    the cron itself is unreliable (see above), ONE run now LOOPS
    internally: poll, sleep ~60 s, repeat for ~330 minutes (5.5 h,
    safely under the job timeout), then exit cleanly so the next
    cron tick starts a fresh loop. While a loop is alive a push
    lands within ~1 minute of the event; the 24 h windows below
    remain the safety net for gaps between loops. Env overrides:
    FCM_LOOP_MINUTES (default 330; 0 = single poll, the old
    behaviour) and FCM_POLL_SECONDS (default 60).
  - Read economy inside the loop: the FIRST poll of a run uses the
    full 24 h catch-up windows; later polls query incrementally
    (created/updated since the previous poll, minus a 5 min
    overlap) and directly re-read only the small in-memory set of
    still-active "watched" orders. The watched re-read matters: a
    CUSTOMER cancel writes no updatedAt, so an incremental query
    alone would miss it until the next run. Eligibility windows
    stay 24 h on every poll; dedup prevents repeats. The riders
    list is cached for 5 min. Dedup state is saved atomically after
    EVERY poll, so a killed job loses at most one poll of state.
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
    index is needed. Two queries per poll: orders created and orders
    updated in the fetch window (24 h on a run's first poll,
    incremental after that), merged by doc id, plus direct re-reads
    of watched active orders.

Caveats (same jugaad class as HF, not a production SLA):
  - While a loop run is alive, a notification arrives within ~1
    minute. Between loops (cron gap after a run ends, or GitHub
    dropping ticks) it can still arrive late — the 24 h window
    means it still arrives; it does not make GitHub's cron punctual.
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

# Voice tune wala naya channel (purane channel ki sound Android me
# badli nahi ja sakti). Cancel par "naya order" awaaz galat hogi,
# isliye cancel purane default-sound channel par jata hai.
VENDOR_CHANNEL = "govinto_vendor_new_order_voice_v4"
VENDOR_CANCEL_CHANNEL = "govinto_vendor_new_order"
# Tune channel ki sound hai (app MediaStore me dalta hai); payload
# me sound naam nahi bhejte, varna default se takra sakta hai.
VENDOR_SOUND = None
# Rider voice tune channel (Vendor jaisa): data-only payload, app
# khud "गोविंटो पर डिलीवरी का नया ऑर्डर आया है" tune bajata hai.
# Purana live rider app bhi data title/body se apna notification
# dikhayega (purane channel par) — toote ga nahi.
RIDER_CHANNEL = "govinto_rider_new_order_voice_v1"
RIDER_SOUND = None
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

# Internal loop (see header): one run polls for ~5.5 h so delivery
# does not wait on GitHub's unreliable cron. 330 min stays safely
# under the workflow's 360 min job timeout.
DEFAULT_LOOP_MINUTES = 330
DEFAULT_POLL_SECONDS = 60
# Incremental fetch window reaches this far behind the previous poll,
# so a slow poll / clock skew / brief Firestore outage loses nothing.
OVERLAP_MS = 5 * 60 * 1000
# Riders list cache inside the loop (approval/online/token changes
# are picked up within this long; pool pushes are not delayed more).
RIDERS_CACHE_TTL_MS = 5 * 60 * 1000
# A watched order that turns terminal stays watched this long so a
# missing-token push can still retry; then it is dropped.
TERMINAL_WATCH_MS = 30 * 60 * 1000
# Hard cap on watched re-reads per poll (read-quota guard). Far above
# any realistic active-order count for this shop network.
MAX_WATCHED_ORDERS = 100
ACTIVE_STATUSES = ("PLACED", "ACCEPTED", "PACKED", "OUT_FOR_DELIVERY")
TERMINAL_STATUSES = ("DELIVERED", "CANCELLED")


def parse_loop_config(env):
    """(loop_minutes, poll_seconds) from FCM_LOOP_MINUTES /
    FCM_POLL_SECONDS. Defaults 330 / 60. loop_minutes == 0 means a
    single poll (old behaviour). Invalid or negative values fall
    back to the defaults — a typo in the workflow env must not turn
    the loop off or spin it hot. poll_seconds is clamped to >= 1."""
    try:
        loop_minutes = float(env.get("FCM_LOOP_MINUTES", DEFAULT_LOOP_MINUTES))
    except (TypeError, ValueError):
        loop_minutes = float(DEFAULT_LOOP_MINUTES)
    if loop_minutes < 0:
        loop_minutes = float(DEFAULT_LOOP_MINUTES)
    try:
        poll_seconds = float(env.get("FCM_POLL_SECONDS", DEFAULT_POLL_SECONDS))
    except (TypeError, ValueError):
        poll_seconds = float(DEFAULT_POLL_SECONDS)
    if poll_seconds < 1:
        poll_seconds = float(DEFAULT_POLL_SECONDS)
    return loop_minutes, poll_seconds


def fetch_cutoff_ms(now_ms, last_poll_start_ms):
    """Lower bound for the createdAt/updatedAt fetch queries. First
    poll of a run (last_poll_start_ms is None): full 24 h catch-up.
    Later polls: since the previous poll started, minus the overlap.
    Eligibility windows stay 24 h regardless — this only bounds what
    is FETCHED, dedup decides what is sent."""
    if last_poll_start_ms is None:
        return now_ms - WINDOW_MS
    return last_poll_start_ms - OVERLAP_MS


def next_sleep_seconds(poll_started_mono, now_mono, poll_seconds,
                       loop_deadline_mono):
    """Seconds to sleep before the next poll: keep a steady
    poll_seconds period from poll start, never sleep past the loop
    deadline. <= 0 means the loop is over. Pure (monotonic times
    are injected) so it is unit-testable."""
    wake_at = min(poll_started_mono + poll_seconds, loop_deadline_mono)
    return wake_at - now_mono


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
    """Persist dedup state atomically (tmp file + os.replace) and
    prune expired entries in place, so the in-memory dict always
    matches the file. Called after EVERY poll in the loop: a killed
    job loses at most one poll of state, and the workflow cache step
    still saves the file at job end."""
    now_ms = int(time.time() * 1000)
    fresh = {}
    for key, value in data.items():
        try:
            stamp = int(value)
        except (TypeError, ValueError):
            continue
        if now_ms - stamp <= NOTIFIED_TTL_MS:
            fresh[key] = stamp
    data.clear()
    data.update(fresh)
    tmp_file = NOTIFIED_FILE + ".tmp"
    try:
        with open(tmp_file, "w") as f:
            json.dump(fresh, f)
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp_file, NOTIFIED_FILE)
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


def rider_busy(rider):
    """True when the rider already holds an order: the rider app and
    Firestore rules set riders/{uid}.activeOrderId on accept and
    clear it on deliver/release. Missing/empty = free (legacy
    profiles predate the marker)."""
    active = rider.get("activeOrderId")
    return isinstance(active, str) and active.strip() != ""


def rider_eligible(rider):
    """Approved riders only, not switched offline, and not busy on
    another order. Missing approved = not approved; missing
    isOnline = online (legacy); missing/empty activeOrderId = free."""
    return (
        rider.get("approved") is True
        and rider.get("isOnline") is not False
        and not rider_busy(rider)
    )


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


def update_watched(watched, orders, now_ms):
    """Next watched set: {order_id: terminal_since_ms or None}.

    Watched orders are directly re-read every poll. That is what
    catches a CUSTOMER cancel inside the loop (it writes no
    updatedAt, so incremental queries miss it) and keeps PACKED pool
    orders visible for newly eligible riders. Rules:
      - active (or unknown-status) order created/updated within 24 h
        -> watched, terminal_since None;
      - terminal order that was already watched -> kept for
        TERMINAL_WATCH_MS (missing-token retry), then dropped;
      - terminal order never watched -> not added (its pushes were
        handled when first seen; the next run's 24 h scan retries);
      - aged out of the 24 h window -> dropped;
      - watched ids not seen this poll are kept as-is (a failed
        query/re-read must not silently unwatch an order);
      - capped at MAX_WATCHED_ORDERS, newest createdAt first.
    Pure function — orders is {doc_id: order_dict} seen this poll."""
    cutoff = now_ms - WINDOW_MS
    result = dict(watched)
    for doc_id, order in orders.items():
        recent = is_recent(order.get("createdAt"), cutoff) or is_recent(
            order.get("updatedAt"), cutoff
        )
        if not recent:
            result.pop(doc_id, None)
        elif status_of(order) in TERMINAL_STATUSES:
            if doc_id in watched:
                since = watched[doc_id]
                if since is None:
                    since = now_ms
                if now_ms - since <= TERMINAL_WATCH_MS:
                    result[doc_id] = since
                else:
                    result.pop(doc_id, None)
            # never watched + terminal: do not add
        else:
            result[doc_id] = None
    if len(result) > MAX_WATCHED_ORDERS:
        def created_of(doc_id):
            return to_epoch_ms((orders.get(doc_id) or {}).get("createdAt"))

        keep = sorted(result, key=created_of, reverse=True)[:MAX_WATCHED_ORDERS]
        result = {doc_id: result[doc_id] for doc_id in keep}
    return result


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


def _android_config(order_id, audience, channel_id, sound="default"):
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
            sound=sound,
            tag=tag,
        ),
    )


def _send_push(order_id, token, title, body, data, channel_id, label, db=None, token_ref=None, sound="default", data_only=False):
    """One FCM send. Returns True on success, False on any failure —
    a bad token must never crash the run. token_ref=(collection,
    doc_id) enables stale-token cleanup on UNREGISTERED errors."""
    try:
        if data_only:
            # DATA-ONLY: notification payload hota to background me
            # Android khud system tray me dikhata hai — app ka code
            # (custom voice channel + har-minute repeat) chalta hi
            # nahi, aur channel na mile to default tune bajti hai.
            # Data-only par onMessageReceived hamesha chalta hai aur
            # app khud voice channel par notification dikhata hai.
            message = messaging.Message(
                token=token,
                data={**data, "orderId": str(order_id),
                      "title": title, "body": body},
                android=messaging.AndroidConfig(
                    priority="high",
                    ttl=datetime.timedelta(seconds=PUSH_TTL_SECONDS),
                    collapse_key=f"{order_id}-{label}",
                ),
            )
        else:
            message = messaging.Message(
                token=token,
                notification=messaging.Notification(title=title, body=body),
                data={**data, "orderId": str(order_id)},
                android=_android_config(order_id, label, channel_id, sound),
            )
        message_id = messaging.send(message)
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
    is_cancel = data.get("type") == "order_cancelled"
    ok = _send_push(
        order_id, token, title, body, data,
        VENDOR_CANCEL_CHANNEL if is_cancel else VENDOR_CHANNEL, "vendor",
        db=db, token_ref=("shops", shop_id),
        sound="default" if is_cancel else VENDOR_SOUND,
        data_only=not is_cancel,
    )
    return "sent" if ok else "failed"


def send_to_riders(db, order_id, order, title, body, data, notified, now_ms,
                   riders=None):
    """Send one FCM push to every eligible rider who has not already
    been notified for this order (per-rider dedup keys, marked here
    on success). Returns (sent, skipped, failed) counts. Every skip
    is logged with its reason, including not-approved / offline /
    no-token totals. riders may be a pre-fetched [(uid, dict)] list
    (the loop caches it for RIDERS_CACHE_TTL_MS); None streams the
    riders collection fresh, as before."""
    if legacy_rider_key(order_id) in notified:
        print(
            f"[{order_id}] skip rider push: legacy dedup key "
            f"{legacy_rider_key(order_id)} present (already notified pre-upgrade)",
            flush=True,
        )
        return (0, 1, 0)
    if riders is None:
        try:
            riders = [(snap.id, snap.to_dict() or {})
                      for snap in db.collection("riders").stream()]
        except Exception as err:
            print(f"[{order_id}] rider push failed: could not list riders: {err}", flush=True)
            return (0, 0, 1)

    sent = skipped = failed = 0
    not_approved = offline = busy = no_token = already = 0
    seen_tokens = set()
    for rider_uid, rider in riders:
        if not isinstance(rider, dict) or rider.get("approved") is not True:
            not_approved += 1
            continue
        if rider.get("isOnline") is False:
            offline += 1
            continue
        if rider_busy(rider):
            # Busy on another order: no push now, and do NOT mark the
            # dedup key — he must still get this push on a later poll
            # once that order is completed, if it is still in the pool.
            busy += 1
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
            sound=RIDER_SOUND, data_only=True,
        ):
            notified[key] = now_ms
            sent += 1
        else:
            failed += 1
    print(
        f"[{order_id}] rider pool: sent={sent} already_notified={already} "
        f"not_approved={not_approved} offline={offline} busy={busy} "
        f"no_token={no_token} failed={failed}",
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


def new_poll_state():
    """In-memory state carried across polls of one run (never
    persisted — a fresh run rebuilds it from the 24 h catch-up)."""
    return {
        "last_poll_start_ms": None,  # None => next poll is a full scan
        "watched": {},               # order_id -> terminal_since_ms|None
        "riders_cache": None,        # [(uid, dict)] or None
        "riders_fetched_ms": 0,
        "riders_error_ms": 0,
        "iteration": 0,
    }


def get_riders_cached(db, state, now_ms):
    """[(uid, dict)] riders list, cached RIDERS_CACHE_TTL_MS inside
    the loop so a PACKED pool order does not re-read every rider doc
    every minute. On a fetch error, serve the stale cache if there
    is one; with no cache, raise (caller counts the pool push as
    failed) but remember the error time so repeated pool orders in
    the same minute do not hammer a failing query."""
    cache = state["riders_cache"]
    if cache is not None and now_ms - state["riders_fetched_ms"] < RIDERS_CACHE_TTL_MS:
        return cache
    if cache is None and now_ms - state["riders_error_ms"] < RIDERS_CACHE_TTL_MS \
            and state["riders_error_ms"]:
        raise RuntimeError("riders list unavailable (recent fetch failed)")
    try:
        riders = [(snap.id, snap.to_dict() or {})
                  for snap in db.collection("riders").stream()]
    except Exception as err:
        state["riders_error_ms"] = now_ms
        if cache is not None:
            print(
                f"WARNING: riders refresh failed ({err}); using cached list",
                flush=True,
            )
            return cache
        raise
    state["riders_cache"] = riders
    state["riders_fetched_ms"] = now_ms
    return riders


def poll_once(db, notified, state, now_ms=None, verbose=True):
    """One poll: fetch (full 24 h on a run's first poll, incremental
    + watched re-reads after that), run every notification section,
    persist dedup, return (sent, skipped, failed). Eligibility
    windows are always 24 h; verbose=False (loop polls after the
    first) suppresses routine already-notified skip logs so a 5.5 h
    run's log stays readable — sends, failures and new skip reasons
    are always logged."""
    if now_ms is None:
        now_ms = int(time.time() * 1000)
    state["iteration"] += 1
    iteration = state["iteration"]
    full_scan = state["last_poll_start_ms"] is None
    fetch_cutoff = fetch_cutoff_ms(now_ms, state["last_poll_start_ms"])
    cutoff = now_ms - WINDOW_MS  # eligibility window: always 24 h
    sent = skipped = failed = 0

    # Two single-range queries feed every section below.
    created_docs, created_ok = collect_orders(db, "createdAt", fetch_cutoff)
    updated_docs, updated_ok = collect_orders(db, "updatedAt", fetch_cutoff)
    if not (created_ok and updated_ok):
        # Loud, but never fatal: whatever did send must have its dedup
        # saved, and the loop retries next poll. last_poll_start_ms is
        # NOT advanced (below), so the next fetch window widens to
        # cover the outage instead of skipping it.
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

    # Watched re-reads: active orders from earlier polls that the
    # incremental queries did not return. This is what catches a
    # customer cancel (no updatedAt written) and keeps PACKED pool
    # orders in view for newly eligible riders.
    watched_reread = 0
    for doc_id in list(state["watched"]):
        if doc_id in orders:
            continue
        try:
            snap = db.collection("orders").document(doc_id).get()
        except Exception as err:
            print(f"[{doc_id}] watched re-read failed: {err}", flush=True)
            continue
        watched_reread += 1
        if not snap.exists:
            print(f"[{doc_id}] watched order no longer exists, unwatching", flush=True)
            state["watched"].pop(doc_id, None)
            removed = clear_rider_keys(notified, doc_id)
            if removed:
                print(
                    f"[{doc_id}] cleared {removed} rider dedup key(s) (order gone)",
                    flush=True,
                )
            continue
        order = snap.to_dict() or {}
        orders[doc_id] = order if isinstance(order, dict) else {}
    print(
        f"poll {iteration} ({'full 24h' if full_scan else 'incremental'}): "
        f"created={len(created_docs)} updated={len(updated_docs)} "
        f"watched_reread={watched_reread} unique_orders={len(orders)}",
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
                    if verbose:
                        print(
                            f"[{doc_id}] skip vendor-new push: status "
                            f"{status_of(order) or '(missing)'} not in {VENDOR_NEW_STATUSES}",
                            flush=True,
                        )
                    skipped += 1
                    continue
                key = f"{doc_id}|new"
                if key in notified:
                    if verbose:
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
                    if verbose:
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
    #    notifies again. The unseen-order sweep runs ONLY on a full
    #    scan — on incremental polls most orders are legitimately
    #    unseen, and sweeping would wipe dedup and cause a re-blast.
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
                        riders=get_riders_cached(db, state, now_ms),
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
        if full_scan and created_ok and updated_ok:
            removed = sweep_rider_keys_for_unseen(notified, set(orders))
            if removed:
                print(
                    f"cleared {removed} rider dedup key(s) for orders outside the 24h window",
                    flush=True,
                )
        elif full_scan:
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
                    if verbose:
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

    # Advance the incremental window only after a clean fetch; on a
    # partial failure the next poll re-covers from the same point.
    if created_ok and updated_ok:
        state["last_poll_start_ms"] = now_ms
    state["watched"] = update_watched(state["watched"], orders, now_ms)
    # Persist after EVERY poll (atomic): a killed job loses at most
    # this poll's dedup marks.
    save_notified(notified)
    return sent, skipped, failed


def main():
    loop_minutes, poll_seconds = parse_loop_config(os.environ)
    db = init_firebase()  # once; reused by every poll in the loop
    notified = load_notified()
    state = new_poll_state()
    started_mono = time.monotonic()
    deadline_mono = started_mono + loop_minutes * 60
    total_sent = total_skipped = total_failed = 0
    print(
        f"fcm poller starting: loop_minutes={loop_minutes:g} "
        f"poll_seconds={poll_seconds:g} "
        f"({'single poll' if loop_minutes == 0 else 'internal loop'})",
        flush=True,
    )
    while True:
        poll_started_mono = time.monotonic()
        stamp = datetime.datetime.now(datetime.timezone.utc).isoformat()
        try:
            sent, skipped, failed = poll_once(
                db, notified, state, verbose=(state["iteration"] == 0)
            )
        except Exception as err:
            # One bad poll must never kill the loop.
            sent = skipped = failed = 0
            failed = 1
            print(f"ERROR: poll iteration failed: {err}", flush=True)
            save_notified(notified)
        total_sent += sent
        total_skipped += skipped
        total_failed += failed
        print(
            f"[{stamp}] iteration {state['iteration']} done: "
            f"sent={sent} skipped={skipped} failed={failed} "
            f"watched={len(state['watched'])}",
            flush=True,
        )
        if loop_minutes == 0:
            break
        sleep_for = next_sleep_seconds(
            poll_started_mono, time.monotonic(), poll_seconds, deadline_mono
        )
        if sleep_for <= 0:
            break
        time.sleep(sleep_for)
    print(
        f"done: iterations={state['iteration']} sent={total_sent} "
        f"skipped={total_skipped} failed={total_failed}",
        flush=True,
    )
    # Exit 0 even after partial failures (see poll_once): the
    # workflow cache step must save dedup for whatever did send.


if __name__ == "__main__":
    main()
