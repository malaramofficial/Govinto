# GoVinto Rider — delivery partner app

Third app in the Govinto repo (same repo, same Firebase project
`govinto-3b4ca`): the customer app (`app/`) takes orders, the vendor app
(`vendor/`) packs them, and this app delivers them.

- App name: **GoVinto Rider**
- Package / applicationId: `com.aistudio.govinto.rider`
- Branch: `feature/govinto-rider-app`
- Brand: same as the other apps — royal blue `#2563EB`, blue shopping-bag
  logo, tagline "स्मार्ट खरीदारी, स्मार्ट जीवन"

## How it works (self-accept — user decision)

No vendor assignment. The rider opens the app and takes orders himself:

1. **Login** — Google Sign-In (Firebase Auth, same as the vendor app).
   First login takes the rider's name from the Google account when it
   has one, otherwise it asks for a name; the name is saved on
   `riders/{uid}`. Google gives no phone number, so a new rider's phone
   is empty until they add it from Profile.
2. **Naye Orders** — live list of PACKED orders with no rider yet, newest
   first. Tap one to see shop, customer, items, total and address.
3. **Accept** — first come, first served (a Firestore transaction refuses
   the accept if another rider took the order a moment earlier). The order
   keeps status PACKED; the rider's uid/name are written on it.
4. **Pickup** — after accepting, the app shows the pickup OTP. The rider
   states it to the shopkeeper, who verifies it in the vendor app
   (handover) — that moves the order to OUT_FOR_DELIVERY. This app does
   NOT drive the pickup transition.
5. **Deliver** — the customer states the delivery OTP; the rider types it
   in the app. If it matches, the order becomes DELIVERED. The delivery
   OTP is NEVER displayed by this app — it is only ever verified.
6. **Release** — a rider who accepted but cannot reach the shop can give
   the order back to the pool while it is still PACKED.
7. **Kamayi** — delivered orders × ₹25 base per order. **Distance bonus
   (₹8/extra km) is NOT added in v1** — orders carry no distance data.
8. **Profile** — name, phone, Online/Offline switch, logout. The switch is
   saved on the rider document; in v1 it does NOT filter which orders are
   shown (matching ignores it).

## Firestore

- `orders` (top-level, shared): the rider reads PACKED orders with no
  rider, plus their own orders (`riderId == uid`). New additive fields:
  `riderId`, `riderName`, `riderAcceptedAt`. No new order status was
  invented — the canonical contract stays
  PLACED → ACCEPTED → PACKED → OUT_FOR_DELIVERY → DELIVERED.
- `riders/{uid}`: `name`, `phone`, `isOnline`, `fcmToken`, timestamps.
- `firestore.rules` on this branch adds the rider role (read PACKED
  unassigned + own orders; update only the rider fields / the delivery
  transition). **Rules are NOT deployed by CI — deploy from the Firebase
  console with the user.** This branch's rules file is a SUPERSET of the
  customer/vendor copies: deploy THIS copy when the rider ships, so the
  rider role goes live with everything else.

## Setup before first real use (console steps)

1. **Firebase console → Project settings → Add app → Android**,
   package `com.aistudio.govinto.rider`. Download the real
   `google-services.json` and replace `rider/google-services.json` —
   the file in the repo is a PLACEHOLDER (fake api key / app id) that only
   lets CI compile. Firebase Auth/Firestore/FCM will NOT work on a device
   until the real file is in place.
2. **Authentication → Sign-in method → Google → Enable** (Phone Auth is
   NOT used — it needs a billing account / Blaze plan since Sept 2024 and
   this project is on Spark, so phone+OTP login was removed 2026-12-11).
3. **Add the release SHA-1** (and the debug SHA-1 for local builds) for
   the rider app in the Firebase console, otherwise Google Sign-In fails
   with a "developer error" — the signed release SHA-1 is already
   registered, so the release APK is the one to test sign-in on.
4. Deploy `firestore.rules` from this branch (see above).
5. **Release signing**: Rider CI builds the debug APK only. A release
   needs its OWN upload keystore for this applicationId — do not reuse
   the vendor or customer keystore. Create `rider-upload-key.jks` and the
   matching GitHub secrets when Play publishing is planned.

## FCM (live since 2026-12-11)

`RiderMessagingService` (channel `govinto_rider_new_order`) and the
`fcmToken` save on `riders/{uid}` are ready, and the SERVER sender is
live too: the GitHub Actions poller on main (`scripts/fcm_notify.py`,
commit `ce2b832`) sends "Naya delivery — ₹X" to every rider's
`fcmToken` when an order becomes PACKED with no rider yet (polls every
5 min, dedup key `<orderId>|rider`). v1 does NOT filter by the rider's
Online/Offline switch — the app's available-orders list doesn't
either. The app still shows available orders live while it is open.

## CI

`.github/workflows/rider.yml` — runs rider unit tests and builds the
debug APK (`rider-debug-apk` artifact) on push to this branch and on
manual dispatch.
