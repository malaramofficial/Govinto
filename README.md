# GoVinto

**GoVinto** — पास की दुकानों से ऑर्डर करने वाला ऐप, हिंदी और English में।

A customer app to order from local shops in Hindi and English: browse shops by area/category, tick items into a cart, and place a COD/UPI order with live status tracking.

> Based on PR #1 (`fix/govinto-audit-fixes`): this branch keeps all of PR #1's commits (Google-only sign-in, price as Long paise, real Firestore chat, Room v4 migration, build fixes) and converts the app on top of them. PR #1 must be merged first (or this PR merged after it) — do not merge this branch into `main` before PR #1.

## What changed from the marketplace

- **Home is now Shops** — search by shop name, area or category (Grocery, Vegetables, General Store, Pharmacy, Bakery, Other), open/closed badge. Tap a shop → its product catalogue.
- **Cart + checkout** — tick items with +/− quantity, cart total in paise (₹30 delivery, free at ₹499+), place an order with name, 10-digit mobile, full address, COD or UPI.
- **My orders** — status shown as placed → accepted → packed → picked_up → delivered, with pickup OTP and delivery OTP shown to the customer (share pickup OTP with the shop, delivery OTP with the rider). Cancel is possible while placed/accepted.
- **Sell flow removed from the UI** — there is no "Sell a used item" tab any more. The old Firestore `listings` data is **not deleted**: it stays in Firestore and in the local Room cache, hidden from Home, so old chat conversations keep working. `GoVintoRepository` still has the listing sync/chat functions for that reason; nothing writes new listings from this app.

## Features

- **भाषा चुनें** — हिंदी / English
- **Google Sign-In** — ऑर्डर करने और चैट करने के लिए Google login ज़रूरी है (इससे पहचान सत्यापित होती है)
- **Shops** — search + categories, open/closed status
- **Catalogue + cart** — quantity steppers, single-shop cart, totals in paise
- **Orders** — live status steps, OTPs, cancel before packing
- **Chat** — old Firestore chat rooms still work from the Messages tab
- **Profile** — my orders count, sign out (भाषा sign out पर reset नहीं होती)

## Tech

- Kotlin + Jetpack Compose (Material 3)
- Firebase Auth (Google Sign-In via Credential Manager) + Firestore (shops + products + orders, plus legacy listings + chat)
- Room (local cache, v5 — new shops / shop_products / customer_orders tables, no destructive migration)
- Cloudinary (unsigned preset से फोटो upload — legacy listings only)
- GitHub Actions CI — हर push/PR पर unit tests + release APK

## Setup

**Prerequisites:** [Android Studio](https://developer.android.com/studio) (JDK 17)

1. Android Studio में project खोलें।
2. Firebase project: **`govinto-3b4ca`** ही असली project है (`app/google-services.json`)। दूसरा project (`govinto-2fc09`) repo से हटा दिया गया है — Firebase console में उसे बंद/हटा दें।
3. Firebase console में Google provider **enabled** रखें, और Firestore rules deploy करें:
   ```
   firebase deploy --only firestore:rules
   ```
   Rules `firestore.rules` में हैं: shops/products सब पढ़ सकते हैं, पर बनाना/बदलना सिर्फ दुकान का मालिक कर सकता है; orders ग्राहक और दुकान का मालिक ही पढ़ सकते हैं; ग्राहक सिर्फ अपना ऑर्डर बना सकता है (status "placed" से शुरू) और placed/accepted से ही रद्द कर सकता है; दुकान का मालिक स्टेटस आगे बढ़ाता है; listings के पुराने rules वैसे ही हैं (data delete नहीं हुआ)।
4. **Shop onboarding (अभी manual):** दुकानें और उनके products अभी Firebase console से Firestore में बनाने हैं — `shops/{shopId}` (ownerUid, name, ownerName, ownerPhone, area, address, category, isOpen) और `shops/{shopId}/products/{productId}` (nameEn, nameHi, pricePaise, unit, stock, imageUrl, available)। Vendor app (दुकानदार वाला अलग ऐप) अभी बाकी है।
5. Cloudinary: upload preset **`govinto_upload`** unsigned है — Cloudinary dashboard में उस पर restrictions लगाएँ (folder `govinto/listings`, सिर्फ image, max size)। Cloud name/preset code में hardcoded नहीं हैं; `gradle.properties` या `local.properties` में override कर सकते हैं:
   ```
   CLOUDINARY_CLOUD_NAME=dsnetrfzy
   CLOUDINARY_UPLOAD_PRESET=govinto_upload
   ```
6. Emulator या असली phone पर Run करें।

## Build

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # debug APK
./gradlew assembleRelease     # release APK
```

Release signing: keystore `my-upload-key.jks` repo में **नहीं** है (और कभी commit नहीं करना)। CI उसे `KEYSTORE_FILE` secret से बनाता है; local release build में keystore न हो तो debug key से sign होकर build हो जाती है, fail नहीं होती।

## Tests

- `PriceFormatTest` — कीमत paise में format/parse (₹750, ₹99.50, गलत input reject)
- `ShopOrderingTest` — cart total paise में (₹99.50 × 2 + ₹250, delivery fee, ₹499+ पर free delivery), quantity बदलना/हटाना, दूसरी दुकान पर cart बदलना, order status forward-only transitions, placed/accepted से ही cancel, 4-digit OTP
- `ExampleInstrumentedTest` — package name `com.aistudio.govinto.ufwzqd` check

## Security notes

- Keystore (`.jks`, `*.keystore.base64`) और API keys कभी commit नहीं करें — `.gitignore` में हैं।
- एक पुरानी `debug.keystore.base64` file git history में रह गई है: file हटाने से history नहीं मिटती — keystore rotate करना ज़रूरी है (Firebase console / keystore rotation देखें)।
- Firebase API key restrictions और Cloudinary preset restrictions console से check करें (README के Setup steps देखें)।

## Project structure

```
app/src/main/java/com/example/
  MainActivity.kt            # entry point
  data/
    Entities.kt              # Room entities (Listing price paise में, ChatMessage)
    ShopModels.kt            # Shop, ShopProduct, CustomerOrder, Cart, OrderStatus, OTP
    ShopService.kt           # Firestore shops/products/orders
    PriceFormat.kt           # paise <-> ₹ format/parse
    AppDatabase.kt           # Room v5 + MIGRATION_3_4 + MIGRATION_4_5 (data delete नहीं होता)
    FirebaseListingService.kt# Firestore listings (legacy — data untouched, chat के लिए)
    ChatService.kt           # Firestore chat rooms/messages
    CloudinaryImageService.kt# photo upload (BuildConfig values)
    GoVintoRepository.kt     # Room + cloud sync, chat, shops/orders
  ui/
    ReadyMarketplace.kt      # सारी screens (Shops/Catalogue/Cart/Checkout/Orders/Chat/Profile)
    ReadyMarketplaceViewModel.kt
    GoogleAuthHelper.kt      # Credential Manager Google Sign-In
    Localization.kt          # Hindi/English strings (legacy; screens use inline hi/en)
```

## Limitations (जानबूझकर)

- Vendor (दुकानदार) app अभी अलग से बनना बाकी है — दुकानदार अभी console से ही दुकान/products बनाता है और स्टेटस आगे बढ़ाने के लिए भी vendor app या console चाहिए; इस customer app से स्टेटस नहीं बदला जा सकता (सिर्फ cancel)।
- Order status के लिए push notification (FCM) अभी नहीं है — Orders tab खोलने/refresh करने पर नया स्टेटस दिखता है (एक order पर live listener भी है)।
- Chat सिर्फ पुरानी listings की conversations के लिए है; shop से chat अभी नहीं है।
- Release build में minify (R8) बंद है — पहले एक real release build verify करके ही on करना है।
- Source package अभी भी `com.example` है (applicationId `com.aistudio.govinto.ufwzqd` सही है)। Package move Android Studio में Refactor → Rename से करना है, जहाँ build तुरंत verify हो सके — इस PR में blind move नहीं किया गया।
