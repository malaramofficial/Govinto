"""Unit tests for scripts/fcm_notify.py.

Run:  python3 -m unittest scripts.test_fcm_notify -v
  or: python3 -m unittest discover -s scripts -p 'test_*.py' -v
  or: python3 scripts/test_fcm_notify.py

firebase_admin is stubbed before import, so no credentials / network.
"""

import contextlib
import datetime
import importlib.util
import io
import os
import sys
import types
import unittest

# --- Stub firebase_admin before importing the script under test. ---
_sent_messages = []
_send_behaviour = {"error": None}  # set to an Exception to make send() raise


class _Record:
    def __init__(self, **kwargs):
        self.kwargs = kwargs
        for key, value in kwargs.items():
            setattr(self, key, value)


def _fake_send(message):
    if _send_behaviour["error"] is not None:
        raise _send_behaviour["error"]
    _sent_messages.append(message)
    return "projects/x/messages/1"


_messaging = types.ModuleType("firebase_admin.messaging")
_messaging.Message = _Record
_messaging.Notification = _Record
_messaging.AndroidConfig = _Record
_messaging.AndroidNotification = _Record
_messaging.send = _fake_send

_firebase_admin = types.ModuleType("firebase_admin")
_firebase_admin.credentials = types.SimpleNamespace(Certificate=lambda *a, **k: None)
_firebase_admin.firestore = types.SimpleNamespace(client=lambda: None)
_firebase_admin.messaging = _messaging
_firebase_admin.initialize_app = lambda *a, **k: None
sys.modules["firebase_admin"] = _firebase_admin
sys.modules["firebase_admin.messaging"] = _messaging

_spec = importlib.util.spec_from_file_location(
    "fcm_notify", os.path.join(os.path.dirname(os.path.abspath(__file__)), "fcm_notify.py")
)
fcm = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(fcm)

NOW = 1_800_000_000_000
HOUR = 60 * 60 * 1000
CUTOFF = NOW - fcm.WINDOW_MS


def order(**kw):
    base = {"status": "PLACED", "createdAt": NOW - HOUR, "updatedAt": NOW - HOUR,
            "totalPaise": 35000, "shopId": "shop1", "customerUid": "cust1"}
    base.update(kw)
    return base


class FakeSnap:
    def __init__(self, doc_id, data):
        self.id = doc_id
        self._data = data
        self.exists = data is not None

    def to_dict(self):
        return self._data


class FakeDoc:
    def __init__(self, db, collection, doc_id):
        self.db, self.collection, self.id = db, collection, doc_id

    def get(self):
        return FakeSnap(self.id, self.db.data.get(self.collection, {}).get(self.id))

    def update(self, fields):
        if self.db.update_error is not None:
            raise self.db.update_error
        self.db.updates.append((self.collection, self.id, fields))
        self.db.data.setdefault(self.collection, {}).setdefault(self.id, {}).update(fields)


class FakeQuery:
    def __init__(self, db, field, cutoff):
        self.db, self.field, self.cutoff = db, field, cutoff

    def stream(self):
        if self.db.query_error is not None:
            raise self.db.query_error
        return [
            FakeSnap(doc_id, data)
            for doc_id, data in self.db.data.get("orders", {}).items()
            if isinstance(data.get(self.field), (int, float)) and data[self.field] > self.cutoff
        ]


class FakeCollection:
    def __init__(self, db, name):
        self.db, self.name = db, name

    def document(self, doc_id):
        return FakeDoc(self.db, self.name, doc_id)

    def where(self, field, op, value):
        assert op == ">"
        return FakeQuery(self.db, field, value)

    def stream(self):
        if self.db.query_error is not None:
            raise self.db.query_error
        return [FakeSnap(i, d) for i, d in self.db.data.get(self.name, {}).items()]


class FakeDb:
    def __init__(self, data=None):
        self.data = data or {}
        self.updates = []
        self.update_error = None
        self.query_error = None

    def collection(self, name):
        return FakeCollection(self, name)


class FcmError(Exception):
    def __init__(self, code):
        super().__init__(code)
        self.code = code


class WindowTests(unittest.TestCase):
    def test_window_is_24h(self):
        self.assertEqual(fcm.WINDOW_HOURS, 24)
        self.assertEqual(fcm.WINDOW_MS, 24 * HOUR)

    def test_vendor_new_23h_old_still_candidate(self):
        # The cron-gap case: created 23 h ago, no run since.
        self.assertTrue(fcm.is_new_order_candidate(order(createdAt=NOW - 23 * HOUR), CUTOFF))

    def test_vendor_new_25h_old_not_candidate(self):
        self.assertFalse(fcm.is_new_order_candidate(order(createdAt=NOW - 25 * HOUR), CUTOFF))

    def test_vendor_new_statuses(self):
        for status in ("PLACED", "ACCEPTED", "PACKED"):
            self.assertTrue(fcm.is_new_order_candidate(order(status=status), CUTOFF), status)
        for status in ("DELIVERED", "OUT_FOR_DELIVERY", "CANCELLED", "BOGUS", "", None):
            self.assertFalse(fcm.is_new_order_candidate(order(status=status), CUTOFF), status)

    def test_cancel_created_23h_no_updated_at(self):
        o = order(status="CANCELLED", createdAt=NOW - 23 * HOUR, updatedAt=0)
        self.assertTrue(fcm.is_cancel_candidate(o, CUTOFF))

    def test_cancel_old_order_updated_recently(self):
        o = order(status="CANCELLED", createdAt=NOW - 72 * HOUR, updatedAt=NOW - 2 * HOUR)
        self.assertTrue(fcm.is_cancel_candidate(o, CUTOFF))

    def test_cancel_both_old(self):
        o = order(status="CANCELLED", createdAt=NOW - 25 * HOUR, updatedAt=NOW - 25 * HOUR)
        self.assertFalse(fcm.is_cancel_candidate(o, CUTOFF))

    def test_rider_pool_ignores_updated_at_age(self):
        o = order(status="PACKED", riderId="", createdAt=NOW - 20 * HOUR, updatedAt=NOW - 20 * HOUR)
        self.assertTrue(fcm.is_rider_pool_candidate(o, CUTOFF))

    def test_rider_pool_requires_packed_no_rider_recent_creation(self):
        self.assertFalse(fcm.is_rider_pool_candidate(order(status="ACCEPTED", riderId=""), CUTOFF))
        self.assertFalse(fcm.is_rider_pool_candidate(order(status="PACKED", riderId="r1"), CUTOFF))
        self.assertFalse(fcm.is_rider_pool_candidate(
            order(status="PACKED", riderId=None, createdAt=NOW - 25 * HOUR), CUTOFF))
        self.assertTrue(fcm.is_rider_pool_candidate(order(status="PACKED", riderId=None), CUTOFF))

    def test_customer_candidate_includes_cancelled(self):
        self.assertTrue(fcm.is_customer_candidate(order(status="CANCELLED", updatedAt=0), CUTOFF))
        self.assertTrue(fcm.is_customer_candidate(
            order(status="DELIVERED", createdAt=NOW - 72 * HOUR, updatedAt=NOW - HOUR), CUTOFF))
        self.assertFalse(fcm.is_customer_candidate(order(status="PLACED"), CUTOFF))
        self.assertFalse(fcm.is_customer_candidate(
            order(status="ACCEPTED", createdAt=NOW - 25 * HOUR, updatedAt=NOW - 25 * HOUR), CUTOFF))


class CustomerTextTests(unittest.TestCase):
    def test_cancelled_text_neutral(self):
        title, body = fcm.customer_status_text("CANCELLED", order(shopName="Sharma Store"))
        self.assertIn("cancel", title.lower())
        self.assertIn("Sharma Store", body)
        # Must not claim who cancelled.
        self.assertNotIn("dukaan ne", body.lower())
        self.assertNotIn("aapne", body.lower())

    def test_all_customer_statuses_have_text(self):
        for status in fcm.CUSTOMER_STATUSES:
            self.assertIsNotNone(fcm.customer_status_text(status, order()), status)
        self.assertIsNone(fcm.customer_status_text("PLACED", order()))


class RiderDedupTests(unittest.TestCase):
    def setUp(self):
        _sent_messages.clear()
        _send_behaviour["error"] = None
        self.db = FakeDb({"riders": {
            "r1": {"approved": True, "isOnline": True, "fcmToken": "tok1"},
            "r2": {"approved": True, "isOnline": True, "fcmToken": "tok2"},
            "r3": {"approved": False, "isOnline": True, "fcmToken": "tok3"},
            "r4": {"approved": True, "isOnline": False, "fcmToken": "tok4"},
            "r5": {"approved": True, "isOnline": True},  # no token
        }})

    def _send(self, notified):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            result = fcm.send_to_riders(
                self.db, "ord1", order(status="PACKED", riderId=""),
                "t", "b", {"type": "rider_available_order"}, notified, NOW)
        return result, out.getvalue()

    def test_per_rider_keys_marked_and_counts_logged(self):
        notified = {}
        (sent, skipped, failed), log = self._send(notified)
        self.assertEqual((sent, failed), (2, 0))
        self.assertEqual(set(notified), {"ord1|rider|r1", "ord1|rider|r2"})
        self.assertIn("not_approved=1", log)
        self.assertIn("offline=1", log)
        self.assertIn("no_token=1", log)
        self.assertEqual([m.token for m in _sent_messages], ["tok1", "tok2"])

    def test_newly_approved_rider_still_gets_push(self):
        notified = {"ord1|rider|r1": NOW - HOUR}  # r1 got it last poll
        (sent, skipped, failed), log = self._send(notified)
        self.assertEqual(sent, 1)  # only r2 this time
        self.assertEqual([m.token for m in _sent_messages], ["tok2"])
        self.assertIn("already_notified=1", log)

    def test_legacy_key_skips_everyone(self):
        notified = {"ord1|rider": NOW - HOUR}
        (sent, skipped, failed), log = self._send(notified)
        self.assertEqual((sent, failed), (0, 0))
        self.assertEqual(_sent_messages, [])
        self.assertIn("legacy", log)

    def test_clear_rider_keys_prefix_only(self):
        notified = {"ord1|rider": 1, "ord1|rider|r1": 1, "ord1|rider|r2": 1,
                    "ord12|rider|r1": 1, "ord1|new": 1, "ord1|cust|PACKED": 1}
        removed = fcm.clear_rider_keys(notified, "ord1")
        self.assertEqual(removed, 3)
        self.assertEqual(set(notified), {"ord12|rider|r1", "ord1|new", "ord1|cust|PACKED"})

    def test_sweep_unseen_only_rider_keys(self):
        notified = {"gone|rider|r1": 1, "gone|rider": 1, "gone|new": 1, "here|rider|r1": 1}
        removed = fcm.sweep_rider_keys_for_unseen(notified, {"here"})
        self.assertEqual(removed, 2)
        self.assertEqual(set(notified), {"gone|new", "here|rider|r1"})


class PushConfigTests(unittest.TestCase):
    def setUp(self):
        _sent_messages.clear()
        _send_behaviour["error"] = None

    def test_android_config_ttl_collapse_tag_priority(self):
        cfg = fcm._android_config("ord9", "vendor", fcm.VENDOR_CHANNEL)
        self.assertEqual(cfg.priority, "high")
        self.assertEqual(cfg.ttl, datetime.timedelta(seconds=3600))
        self.assertEqual(cfg.collapse_key, "ord9-vendor")
        self.assertEqual(cfg.notification.tag, "ord9-vendor")
        self.assertEqual(cfg.notification.channel_id, "govinto_vendor_new_order")

    def test_channels_unchanged(self):
        self.assertEqual(fcm.VENDOR_CHANNEL, "govinto_vendor_new_order")
        self.assertEqual(fcm.RIDER_CHANNEL, "govinto_rider_new_order")
        self.assertEqual(fcm.CUSTOMER_CHANNEL, "govinto_customer_orders")


class StaleTokenTests(unittest.TestCase):
    def setUp(self):
        _sent_messages.clear()
        _send_behaviour["error"] = None
        self.db = FakeDb({"shops": {"shop1": {"fcmToken": "dead"}}})

    def test_unregistered_clears_token(self):
        _send_behaviour["error"] = FcmError("messaging/registration-token-not-registered")
        with contextlib.redirect_stdout(io.StringIO()) as out:
            result = fcm.send_to_shop(self.db, "ord1", order(), "t", "b", {"type": "new_order"})
        self.assertEqual(result, "failed")
        self.assertEqual(self.db.updates, [("shops", "shop1", {"fcmToken": ""})])
        self.assertIn("cleared stale vendor fcmToken", out.getvalue())

    def test_permission_denied_logs_role_hint_no_crash(self):
        _send_behaviour["error"] = FcmError("messaging/invalid-registration-token")
        self.db.update_error = Exception("403 Permission denied on resource project")
        with contextlib.redirect_stdout(io.StringIO()) as out:
            result = fcm.send_to_shop(self.db, "ord1", order(), "t", "b", {"type": "new_order"})
        self.assertEqual(result, "failed")
        self.assertIn("cannot clear token: SA needs Datastore User role", out.getvalue())

    def test_other_fcm_error_does_not_clear(self):
        _send_behaviour["error"] = FcmError("messaging/internal-error")
        with contextlib.redirect_stdout(io.StringIO()) as out:
            result = fcm.send_to_shop(self.db, "ord1", order(), "t", "b", {"type": "new_order"})
        self.assertEqual(result, "failed")
        self.assertEqual(self.db.updates, [])
        self.assertIn("messaging/internal-error", out.getvalue())


class SkipReasonTests(unittest.TestCase):
    def setUp(self):
        _sent_messages.clear()
        _send_behaviour["error"] = None

    def test_shop_no_token_is_missing_with_reason(self):
        db = FakeDb({"shops": {"shop1": {}}})
        with contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual(
                fcm.send_to_shop(db, "ord1", order(), "t", "b", {}), "missing")
        self.assertIn("has no fcmToken", out.getvalue())

    def test_customer_no_token_is_missing_with_reason(self):
        db = FakeDb({"users": {"cust1": {}}})
        with contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual(
                fcm.send_to_customer(db, "ord1", order(), "t", "b", {}), "missing")
        self.assertIn("has no fcmToken", out.getvalue())

    def test_query_failure_is_loud_and_not_ok(self):
        db = FakeDb({"orders": {"o1": order()}})
        db.query_error = Exception("boom")
        with contextlib.redirect_stdout(io.StringIO()) as out:
            docs, ok = fcm.collect_orders(db, "createdAt", CUTOFF)
        self.assertEqual((docs, ok), ([], False))
        self.assertIn("ERROR: orders createdAt scan FAILED", out.getvalue())

    def test_query_success_returns_docs(self):
        db = FakeDb({"orders": {"o1": order(), "o2": order(createdAt=NOW - 72 * HOUR)}})
        docs, ok = fcm.collect_orders(db, "createdAt", CUTOFF)
        self.assertTrue(ok)
        self.assertEqual([d[0] for d in docs], ["o1"])


class LoopConfigTests(unittest.TestCase):
    def test_defaults(self):
        self.assertEqual(fcm.parse_loop_config({}), (330, 60))

    def test_overrides(self):
        cfg = fcm.parse_loop_config(
            {"FCM_LOOP_MINUTES": "120", "FCM_POLL_SECONDS": "30"})
        self.assertEqual(cfg, (120, 30))

    def test_zero_loop_means_single_poll(self):
        self.assertEqual(
            fcm.parse_loop_config({"FCM_LOOP_MINUTES": "0"}), (0, 60))

    def test_invalid_and_negative_fall_back_to_defaults(self):
        cfg = fcm.parse_loop_config(
            {"FCM_LOOP_MINUTES": "abc", "FCM_POLL_SECONDS": "-5"})
        self.assertEqual(cfg, (330, 60))
        cfg = fcm.parse_loop_config({"FCM_LOOP_MINUTES": "-1"})
        self.assertEqual(cfg, (330, 60))

    def test_poll_seconds_clamped(self):
        cfg = fcm.parse_loop_config({"FCM_POLL_SECONDS": "0"})
        self.assertEqual(cfg, (330, 60))  # < 1 -> default, never spin hot
        cfg = fcm.parse_loop_config({"FCM_POLL_SECONDS": "5"})
        self.assertEqual(cfg, (330, 5))


class FetchWindowTests(unittest.TestCase):
    def test_first_poll_full_24h(self):
        self.assertEqual(fcm.fetch_cutoff_ms(NOW, None), NOW - fcm.WINDOW_MS)

    def test_incremental_since_last_poll_minus_overlap(self):
        last = NOW - 60 * 1000
        self.assertEqual(
            fcm.fetch_cutoff_ms(NOW, last), last - fcm.OVERLAP_MS)
        self.assertEqual(fcm.OVERLAP_MS, 5 * 60 * 1000)

    def test_next_sleep_keeps_period_and_deadline(self):
        # Poll took 10 s of a 60 s period, deadline far away.
        self.assertEqual(fcm.next_sleep_seconds(100, 110, 60, 100000), 50)
        # Deadline sooner than next period: sleep only to deadline.
        self.assertEqual(fcm.next_sleep_seconds(100, 110, 60, 130), 20)
        # Past deadline: loop over.
        self.assertLessEqual(fcm.next_sleep_seconds(100, 200, 60, 160), 0)


class WatchedTests(unittest.TestCase):
    def test_active_order_watched_terminal_not_added(self):
        watched = fcm.update_watched({}, {
            "a": order(status="PLACED"),
            "b": order(status="DELIVERED"),
            "c": order(status="PACKED", riderId=""),
        }, NOW)
        self.assertEqual(watched, {"a": None, "c": None})

    def test_terminal_kept_briefly_then_dropped(self):
        watched = {"a": None}
        watched = fcm.update_watched(
            watched, {"a": order(status="CANCELLED")}, NOW)
        self.assertEqual(watched, {"a": NOW})
        watched = fcm.update_watched(
            watched, {"a": order(status="CANCELLED")},
            NOW + fcm.TERMINAL_WATCH_MS + 1)
        self.assertEqual(watched, {})

    def test_aged_out_dropped_unseen_kept(self):
        watched = {"old": None, "unseen": None}
        result = fcm.update_watched(watched, {
            "old": order(status="PLACED", createdAt=NOW - 25 * HOUR,
                         updatedAt=NOW - 25 * HOUR),
        }, NOW)
        self.assertEqual(result, {"unseen": None})

    def test_cap_keeps_newest(self):
        orders = {
            f"o{i}": order(status="PLACED", createdAt=NOW - i * 1000,
                           updatedAt=NOW - i * 1000)
            for i in range(fcm.MAX_WATCHED_ORDERS + 10)
        }
        watched = fcm.update_watched({}, orders, NOW)
        self.assertEqual(len(watched), fcm.MAX_WATCHED_ORDERS)
        self.assertIn("o0", watched)       # newest kept
        self.assertNotIn(f"o{fcm.MAX_WATCHED_ORDERS + 9}", watched)


class PollOnceLoopTests(unittest.TestCase):
    """Full -> incremental polls against FakeDb: dedup across polls,
    customer cancel (no updatedAt) caught via watched re-read."""

    def setUp(self):
        _sent_messages.clear()
        _send_behaviour["error"] = None
        self.db = FakeDb({
            "orders": {"ord1": order(status="PLACED",
                                    createdAt=NOW - HOUR,
                                    updatedAt=NOW - HOUR)},
            "shops": {"shop1": {"fcmToken": "shop-tok"}},
            "users": {"cust1": {"fcmToken": "cust-tok"}},
            "riders": {},
        })
        self.notified = {}
        self.state = fcm.new_poll_state()
        self._old_file = fcm.NOTIFIED_FILE
        fcm.NOTIFIED_FILE = os.path.join(
            os.path.dirname(os.path.abspath(__file__)), ".test-notified.json")

    def tearDown(self):
        for path in (fcm.NOTIFIED_FILE, fcm.NOTIFIED_FILE + ".tmp"):
            if os.path.exists(path):
                os.remove(path)
        fcm.NOTIFIED_FILE = self._old_file

    def _poll(self, now_ms, verbose=True):
        with contextlib.redirect_stdout(io.StringIO()) as out:
            result = fcm.poll_once(
                self.db, self.notified, self.state,
                now_ms=now_ms, verbose=verbose)
        return result, out.getvalue()

    def test_incremental_poll_dedup_and_customer_cancel(self):
        # Poll 1 (full 24 h): vendor-new push sent, order watched.
        (sent, skipped, failed), log = self._poll(NOW)
        self.assertEqual((sent, failed), (1, 0))
        self.assertIn("full 24h", log)
        self.assertEqual(self.state["watched"], {"ord1": None})
        self.assertEqual([m.token for m in _sent_messages], ["shop-tok"])
        # Dedup persisted atomically after the poll, no tmp left.
        self.assertTrue(os.path.exists(fcm.NOTIFIED_FILE))
        self.assertFalse(os.path.exists(fcm.NOTIFIED_FILE + ".tmp"))
        self.assertEqual(fcm.load_notified(), self.notified)

        # Customer cancels: status only, updatedAt UNCHANGED, so the
        # incremental queries cannot see it — watched re-read must.
        self.db.data["orders"]["ord1"]["status"] = "CANCELLED"
        (sent, skipped, failed), log = self._poll(NOW + 60 * 1000,
                                                  verbose=False)
        self.assertIn("incremental", log)
        self.assertEqual(failed, 0)
        # Vendor-cancel + customer-cancel pushes, no vendor-new repeat.
        self.assertEqual(sent, 2)
        self.assertEqual([m.token for m in _sent_messages],
                         ["shop-tok", "shop-tok", "cust-tok"])

        # Poll 3: nothing new, dedup holds, no re-blast.
        (sent, skipped, failed), log = self._poll(NOW + 120 * 1000,
                                                  verbose=False)
        self.assertEqual((sent, failed), (0, 0))
        self.assertEqual(len(_sent_messages), 3)

    def test_failed_query_does_not_advance_window(self):
        self.db.query_error = Exception("boom")
        (sent, skipped, failed), log = self._poll(NOW)
        self.assertIn("PARTIAL", log)
        # Window not advanced: next poll is a full scan again.
        self.assertIsNone(self.state["last_poll_start_ms"])
        self.db.query_error = None
        (sent, skipped, failed), log = self._poll(NOW + 60 * 1000)
        self.assertIn("full 24h", log)
        self.assertEqual(sent, 1)

    def test_riders_cache_ttl(self):
        db = FakeDb({"riders": {
            "r1": {"approved": True, "isOnline": True, "fcmToken": "t1"}}})
        state = fcm.new_poll_state()
        first = fcm.get_riders_cached(db, state, NOW)
        self.assertEqual(first, [("r1", db.data["riders"]["r1"])])
        # New rider appears but cache is fresh: not seen yet.
        db.data["riders"]["r2"] = {"approved": True, "fcmToken": "t2"}
        self.assertEqual(len(fcm.get_riders_cached(db, state, NOW + 1000)), 1)
        # After TTL: refreshed.
        later = NOW + fcm.RIDERS_CACHE_TTL_MS + 1
        self.assertEqual(len(fcm.get_riders_cached(db, state, later)), 2)


if __name__ == "__main__":
    unittest.main()
