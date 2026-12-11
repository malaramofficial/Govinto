# GoVinto Admin

Company-owner app for GoVinto (Rohit). The smartest of the four apps:
one real-time dashboard screen with everything on it, हिसाब-किताब
(live profit), rider approvals, and all company management.

- Package: `com.aistudio.govinto.admin`
- Branch: `feature/govinto-admin-app`, module `admin/`
- Firebase project: `govinto-3b4ca` (shared with customer/vendor/rider)

## Dashboard (one screen, no scrolling)

Everything live via Firestore snapshot listeners, tap anything for detail:

- Header: brand, date, LIVE indicator, logout
- KPI row: आज के ऑर्डर, आज की बिक्री, खुली दुकानें (open/total),
  राइडर (online / on-ride)
- हिसाब strip: आज का फायदा + कुल फायदा + ग्राहक count → हिसाब-किताब
- Pending approvals strip (when > 0): "X राइडर approval बाकी"
- Status chips: today's counts per order status
- दुकानें / राइडर / चल रहे ऑर्डर sections: mini rows that fit the
  screen height + "+X और"; tap a row or the section header for detail

Detail screens: shops list → shop detail (force open/close toggle,
today's orders/revenue, product count); riders list → rider detail
(approve/reject toggle, active order, delivered count, earnings);
approvals screen; orders list (status filter chips) → order detail
(items, totals, customer, shop, rider, status timeline, both OTPs,
cancel for PLACED/ACCEPTED only with transactional stock restock —
PACKED can never be cancelled).

## हिसाब-किताब (accounts)

Live profit, period toggle आज / इस महीने / कुल. Only DELIVERED
orders count; cancelled excluded; active orders shown as संभावित फायदा.

Profit model (decided 2026-12-10, constants in `data/Hisaab.kt`
`ProfitModel` — change them there):

- Vendor commission: 10% of subtotal
- Customer delivery fee: `deliveryFeePaise` on the order
- Rider pay: ₹25 base (first 3 km) + ₹8/km beyond; distance from the
  order's `deliveryDistanceKm`, else Haversine shop → delivery point,
  else flat ₹25
- शुद्ध फायदा = commission + delivery fee − rider pay

Per-shop हिसाब (बिक्री, कमीशन, दुकान को देना = subtotal − commission)
and per-rider हिसाब (deliveries, कमाई, कैश जमा करना है = cash collected
− rider pay; COD: rider collects the full amount, keeps his pay).

## Admin gate

Google Sign-In, then the app checks `admins/{uid}` in Firestore.
Exists → dashboard. Missing → access-denied screen showing the
signed-in uid + email (create the doc in the console, then "फिर जाँचें").
Rules make client create/update/delete of `admins` impossible, so
admin can never be self-granted. Permission errors are shown, never
crash — the app degrades gracefully until the round-4 rules redeploy.

## Setup still needed (one-time)

1. **Firebase console — register the admin app**: Project settings →
   Your apps → Add app → Android, package `com.aistudio.govinto.admin`,
   nickname "GoVinto Admin". Add the release fingerprints:
   - SHA-1: `18:DE:CC:38:15:50:0C:44:D1:17:F4:35:BE:0E:6A:29:E8:9A:E5:1E`
   - SHA-256: `8F:DC:4E:19:74:0F:3E:EB:F7:43:50:9F:9E:BD:BC:71:4A:E5:15:E0:F7:85:FB:BC:FD:7B:E5:B4:18:00:A7:E2`
   Download the real `google-services.json` and replace
   `admin/google-services.json` (the committed one is a placeholder —
   device login will NOT work until this is done).
2. **Firebase console — create your admin doc**: Firestore →
   collection `admins` → document id = your Firebase uid (shown on
   the app's access-denied screen after Google login; any fields,
   e.g. `name: "Rohit"`).
3. **Firebase console — redeploy rules**: paste the repo-root
   `firestore.rules` (round-4, byte-identical on all four branches)
   in Firestore Database → Rules → Publish, with Rohit. Until then
   orders/riders/users reads and all admin writes are denied (the app
   shows error states, shops still load).
4. **GitHub — upload the workflow**: `.github/workflows/admin.yml`
   (prepared locally in the worktree; the gh token has no workflow
   scope, so it must be uploaded via the GitHub web UI). It runs unit
   tests + debug APK + signed release APK (`admin-release-apk`
   artifact) on push to this branch. The three secrets
   `ADMIN_RELEASE_KEYSTORE_BASE64/_PASSWORD/_KEY_PASSWORD` are already
   set. There is no CI until the workflow is uploaded.

Google Sign-In works only in the signed **release** APK (registered
SHA-1); the CI debug APK uses Gradle's default debug keystore whose
SHA-1 is not registered.

## Release keystore

`admin-upload-key.jks` (PKCS12, alias `upload`, RSA 2048, valid to
2054-04-28) lives in `~/workspace/govinto-audit/keystore/` with its
passwords — NEVER commit it. PKCS12 quirk: the key password IS the
store password, so `ADMIN_RELEASE_KEY_PASSWORD` holds the store
password value. Back up that folder; losing the keystore blocks
future Play updates for this app identity.
