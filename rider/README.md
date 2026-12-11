# GoVinto Rider — delivery partner app

Third app in the Govinto repo (same repo, same Firebase project
`govinto-3b4ca`): the customer app (`app/`) takes orders, the vendor app
(`vendor/`) packs them, and this app delivers them.

- App name: **GoVinto Rider**
- Package / applicationId: `com.aistudio.govinto.rider`
- Branch: `feature/govinto-rider-app`
- Brand: same as the other apps — royal blue `#2563EB`, blue shopping-bag
  logo, tagline "स्मार्ट खरीदारी, स्मार्ट जीवन"
- Version: 1.1 (versionCode 2)

## How it works (self-accept — user decision)

No vendor assignment. The rider opens the app and takes orders himself:

1. **Login** — Google Sign-In (Firebase Auth, same as the vendor app;
   phone+OTP login was removed 2026-12-11 because Firebase Phone Auth
   needs a billing account/Blaze and this project is on Spark). First
   login takes the rider's name from the Google account when it has one,
   otherwise it asks for a name; the profile is created on
   `riders/{uid}` with **`approved=false`**. Google gives no phone
   number, so a new rider's phone is empty until they add it from
   Profile.
2. **Approval (required)** — a new rider sees an "Approval pending"
   screen and **cannot see or accept orders** until Rohit sets
   `approved=true` on `riders/{uid}` in the Firebase console
   (Firestore Database → `riders` → the rider's document → edit
   `approved` to boolean `true`). The app can never approve itself —
   the round-3 rules forbid it. Approval reaches the open app live
   (profile listener), no restart needed. Profile/logout stay
   accessible while pending.
3. **Naye Orders** — live list of PACKED orders with no rider yet,
   newest first (approved riders only). Listener errors show a Hindi
   message with a "Phir try karein" button and auto-retry with
   backoff — the list is never terminally dead. Tap an order to see
   shop, customer, items, address, distance (when present), the
   subtotal/delivery-fee/total split, and — for COD — the exact cash
   to collect from the customer.
4. **Accept** — first come, first served (a Firestore transaction
   refuses the accept if another rider took the order a moment
   earlier). The order keeps status PACKED; the rider's uid/name are
   written on it. A rider may hold **at most 3 active orders** at once
   (PACKED-mine + OUT_FOR_DELIVERY).
5. **Pickup** — after accepting, the app shows the pickup OTP right in
   the order detail. The rider states it to the shopkeeper, who
   verifies it in the vendor app (handover) — that moves the order to
   OUT_FOR_DELIVERY. This app does NOT drive the pickup transition.
   A PACKED order can never be cancelled (Rohit, 2026-12-11); the
   rider may instead **release** it back to the pool while it is
   still PACKED.
6. **Deliver** — the customer states the delivery OTP; the rider types
   it in the app. Verification happens inside one Firestore
   transaction that re-reads the order (still mine, still
   OUT_FOR_DELIVERY, OTP matches). The delivery OTP is NEVER displayed
   by this app and is not in the UI model. **5 wrong tries** lock the
   deliver button for that order in that session — the rider then
   calls the customer/shop (both call buttons are in the detail).
7. **Kamayi** — today + total delivered counts and an earnings
   **estimate**: ₹25 base per delivered order, plus ₹8 per extra km
   beyond the first km when the order carries `deliveryDistanceKm`.
   Delivery time is the order's `updatedAt` (the rules allow only
   `status+updatedAt` on the deliver write, so no `deliveredAt`/fee
   snapshot can be stored yet — the figure is labelled "andaaz").
8. **Profile** — name, approval status, phone (add/change),
   Online/Offline switch, logout. Logout clears the FCM token and
   sets `isOnline=false` before signing out.

## Online / Offline semantics

The switch is saved on `riders/{uid}.isOnline` and **the FCM poller
filters on it: Offline = no new-order push notifications.** The pool
list itself stays viewable in the app while Offline (with an on-screen
note), and accepting from the list still works — going Offline stops
the alerts, it does not lock the rider out. New profiles start Online.

## Firestore

- `orders` (top-level, shared): an approved rider reads the PACKED
  pool (`status==PACKED` query, unassigned filtered client-side) plus
  their own orders (`riderId == uid`). Rider-written fields:
  `riderId`, `riderName`, `riderAcceptedAt`, and the
  OUT_FOR_DELIVERY → DELIVERED transition. No new order status was
  invented — the canonical contract stays
  PLACED → ACCEPTED → PACKED → OUT_FOR_DELIVERY → DELIVERED, with
  PLACED/ACCEPTED → CANCELLED only (PACKED cancel: never).
- `riders/{uid}`: `uid`, `name`, `phone`, `approved`, `isOnline`,
  `fcmToken`, `createdAt`, `updatedAt`. Re-saving the profile writes
  only `uid/name/updatedAt` — it never overwrites `approved`, `phone`,
  `createdAt`, `isOnline` or `fcmToken`.
- `firestore.rules` (repo root) is the single canonical round-3 copy,
  byte-identical on every branch. It gates rider pool read/accept on
  `riders/{uid}.approved == true`. **Rules are NOT deployed by CI.**
  The previous copy went live 2026-12-11 11:07 IST; the round-3 copy
  still needs a **console redeploy with Rohit** (Firebase console →
  Firestore Database → Rules → paste → Publish, or
  `firebase deploy --only firestore:rules`). Until redeploy, the app
  behaves the same from the rider's side: unapproved riders see the
  pending screen, approved riders see the pool (readable under both
  rule sets), and any PERMISSION_DENIED shows a retryable error
  instead of crashing. Approving a rider in the console works before
  or after the redeploy — do it either way before first real use.

## Setup status (done — not placeholders)

- `rider/google-services.json` is the **real** file for project
  `govinto-3b4ca` (rider Android OAuth client included).
- Google sign-in provider is enabled; the **release SHA-1 is
  registered**, so Google Sign-In works in the **release APK**.
  ⚠️ It does **not** work in the CI debug APK (the default debug
  keystore's SHA-1 is not registered) — always test login with the
  release APK.
- Release signing: CI decodes the rider's own upload keystore from
  GitHub secrets (`RIDER_RELEASE_KEYSTORE_BASE64/_PASSWORD/
  _KEY_PASSWORD`) and builds a signed release APK. A CI release build
  now **fails** if the keystore/passwords are missing instead of
  silently falling back to debug signing (a local release build
  without the keystore still compiles with debug signing, for local
  testing only).
- Remaining manual steps: (1) redeploy the round-3 `firestore.rules`
  with Rohit, (2) set `approved=true` for each real rider in the
  console, (3) device-test login + order flow + push with the
  release APK.

## FCM (live since 2026-12-11)

`RiderMessagingService` (channel `govinto_rider_new_order`, pre-created
at app startup and set as the manifest default channel; per-order
notification ids; tap opens the order detail) and the SERVER sender —
the GitHub Actions poller on main (`scripts/fcm_notify.py`) — pushes
"Naya delivery — ₹X" when an order becomes PACKED with no rider yet
(polls every 5 min, dedup key `<orderId>|rider`). The poller is being updated to target only
**approved + online** riders' `fcmToken` (until that lands it pushes
to every rider token it finds). The app saves the token both
on `onNewToken` and by fetching the current token right after
login/profile load (the install-time token usually predates the
profile). The app also shows available orders live while it is open.

## CI

`.github/workflows/rider.yml` — on push to this branch (rider paths)
and manual dispatch: rider unit tests, debug APK
(`rider-debug-apk`), then signed release APK (`rider-release-apk`).
`firestore.rules` changes alone trigger no CI.
