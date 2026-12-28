"""
Govinto — Firestore backup (FREE, Spark plan par bhi chalta hai).

Firebase ka apna scheduled backup Blaze (paid) plan maangta hai, isliye
ye script wahi kaam muft me karti hai: GitHub Actions hafte me ek baar
saari collections (sub-collections ke saath) JSON me nikaalti hai,
phir workflow use passphrase se encrypt karke artifact rakhta hai.

SURAKSHA: repo PUBLIC hai aur backup me customer ke naam/mobile/pata
hote hain. Isliye bina encryption ke backup KABHI upload nahi hota —
workflow me BACKUP_PASSPHRASE secret na ho to run wahi ruk jata hai.
Ye script sirf JSON file banati hai; encrypt + upload workflow karta hai.

Chahiye: repo secret FIREBASE_KEY_JSON (wahi jo FCM Notify use karta
hai). Restore ka tareeka docs/BACKUP-HINDI.md me hai.
"""

import json
import os
import sys
from datetime import datetime, timezone

COLLECTIONS = [
    "shops", "orders", "users", "riders", "admins",
    "blockedPhones", "listings", "chats",
]


def json_safe(value):
    """Firestore ki khaas values (Timestamp, GeoPoint, bytes) ko JSON banao."""
    if isinstance(value, dict):
        return {k: json_safe(v) for k, v in value.items()}
    if isinstance(value, (list, tuple)):
        return [json_safe(v) for v in value]
    if hasattr(value, "isoformat"):  # datetime / Timestamp
        return {"__type": "timestamp", "value": value.isoformat()}
    if hasattr(value, "latitude") and hasattr(value, "longitude"):  # GeoPoint
        return {"__type": "geopoint", "latitude": value.latitude,
                "longitude": value.longitude}
    if isinstance(value, (bytes, bytearray)):
        import base64
        return {"__type": "bytes", "value": base64.b64encode(bytes(value)).decode()}
    return value


def dump_collection(col_ref):
    docs = {}
    for snap in col_ref.stream():
        entry = {"data": json_safe(snap.to_dict() or {})}
        subs = {}
        for sub in snap.reference.collections():
            subs[sub.id] = dump_collection(sub)
        if subs:
            entry["subcollections"] = subs
        docs[snap.id] = entry
    return docs


def main():
    key_json = os.environ.get("FIREBASE_KEY_JSON")
    if not key_json:
        print("FIREBASE_KEY_JSON secret nahi mila — backup ruk gaya.", file=sys.stderr)
        return 1
    out_path = os.environ.get("BACKUP_OUT", "govinto-backup.json")

    import firebase_admin
    from firebase_admin import credentials, firestore

    cred = credentials.Certificate(json.loads(key_json))
    firebase_admin.initialize_app(cred)
    db = firestore.client()

    backup = {
        "project": "govinto-3b4ca",
        "exportedAt": datetime.now(timezone.utc).isoformat(),
        "collections": {},
    }
    total = 0
    for name in COLLECTIONS:
        docs = dump_collection(db.collection(name))
        backup["collections"][name] = docs
        total += len(docs)
        print(f"{name}: {len(docs)} document")
    with open(out_path, "w", encoding="utf-8") as fh:
        json.dump(backup, fh, ensure_ascii=False)
    print(f"Backup taiyaar: {out_path} (kul {total} upar-wale document)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
