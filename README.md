# GoVinto

**GoVinto** — भरोसेमंद marketplace, जहाँ आप इस्तेमाल किया हुआ सामान (pre-loved items) हिंदी और English में खरीद-बेच सकते हैं।

A trusted marketplace to buy and sell pre-loved items in Hindi and English.

## Features

- **भाषा चुनें** — हिंदी / English
- **Google Sign-In** — बेचने और चैट करने के लिए Google login ज़रूरी है (इससे पहचान सत्यापित होती है)
- **Home** — search + categories (Clothes, Electronics, Furniture, Books), नवीनतम 50 listings, "और देखें" से अगले पेज
- **Sell** — गैलरी या कैमरे से फोटो, नाम + विवरण (हिंदी में भी लिख सकते हैं), कीमत (जैसे 750 या 99.50)
- **Chat** — असली Firestore chat: खरीदार और विक्रेता ही पढ़/लिख सकते हैं
- **Profile** — मेरी listings, sold toggle, delete, sign out (भाषा sign out पर reset नहीं होती)

## Tech

- Kotlin + Jetpack Compose (Material 3)
- Firebase Auth (Google Sign-In via Credential Manager) + Firestore (listings + chat)
- Room (local cache, v4 — price paise में, destructive migration नहीं)
- Cloudinary (unsigned preset से फोटो upload)
- GitHub Actions CI — हर push/PR पर unit tests + release APK

## Setup

**Prerequisites:** [Android Studio](https://developer.android.com/studio) (JDK 17)

1. Android Studio में project खोलें।
2. Firebase project: **`govinto-3b4ca`** ही असली project है (`app/google-services.json`)। दूसरा project (`govinto-2fc09`) repo से हटा दिया गया है — Firebase console में उसे बंद/हटा दें।
3. Firebase console में Google provider **enabled** रखें, और Firestore rules deploy करें:
   ```
   firebase deploy --only firestore:rules
   ```
   Rules `firestore.rules` में हैं: listings सब पढ़ सकते हैं, पर बनाना/बदलना सिर्फ मालिक कर सकता है; chat सिर्फ buyer + seller पढ़/लिख सकते हैं।
4. Cloudinary: upload preset **`govinto_upload`** unsigned है — Cloudinary dashboard में उस पर restrictions लगाएँ (folder `govinto/listings`, सिर्फ image, max size)। Cloud name/preset code में hardcoded नहीं हैं; `gradle.properties` या `local.properties` में override कर सकते हैं:
   ```
   CLOUDINARY_CLOUD_NAME=dsnetrfzy
   CLOUDINARY_UPLOAD_PRESET=govinto_upload
   ```
5. Emulator या असली phone पर Run करें।

## Build

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # debug APK
./gradlew assembleRelease     # release APK
```

Release signing: keystore `my-upload-key.jks` repo में **नहीं** है (और कभी commit नहीं करना)। CI उसे `KEYSTORE_FILE` secret से बनाता है; local release build में keystore न हो तो debug key से sign होकर build हो जाती है, fail नहीं होती।

## Tests

- `PriceFormatTest` — कीमत paise में format/parse (₹750, ₹99.50, गलत input reject)
- `ExampleRobolectricTest` — app name check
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
    PriceFormat.kt           # paise <-> ₹ format/parse
    AppDatabase.kt           # Room v4 + MIGRATION_3_4 (data delete नहीं होता)
    FirebaseListingService.kt# Firestore listings, limit(50) + pagination
    ChatService.kt           # Firestore chat rooms/messages
    CloudinaryImageService.kt# photo upload (BuildConfig values)
    GoVintoRepository.kt     # Room + cloud sync, chat
  ui/
    ReadyMarketplace.kt      # सारी screens (Home/Sell/Chat/Profile)
    ReadyMarketplaceViewModel.kt
    GoogleAuthHelper.kt      # Credential Manager Google Sign-In
    Localization.kt          # Hindi/English strings
```

## Limitations (जानबूझकर)

- Seller rating system अभी नहीं है — नई listing पर "New seller" दिखता है, fake 5.0 नहीं।
- Chat सिर्फ तभी काम करता है जब दोनों users Google से signed in हों।
- Release build में minify (R8) बंद है — पहले एक real release build verify करके ही on करना है।
- Source package अभी भी `com.example` है (applicationId `com.aistudio.govinto.ufwzqd` सही है)। Package move Android Studio में Refactor → Rename से करना है, जहाँ build तुरंत verify हो सके — इस PR में blind move नहीं किया गया।

## Vendor app (दुकानदार) — `vendor/` module

Govinto customer-only रहता है; दुकानदारों के लिए अलग ऐप **`vendor/` module** में है (applicationId `com.aistudio.govinto.vendor`, वही Firebase project `govinto-3b4ca`)। अलग repo (`Govinto-Vendor`) GitHub App से बनाया नहीं जा सका (403), इसलिए vendor app इसी repo में second module के रूप में है — बाद में अलग repo में ले जाया जा सकता है।

- दुकान रजिस्टर करें, सामान जोड़ें (Hindi + English नाम, कीमत paise में, फोटो Cloudinary से)
- लाइव ऑर्डर: ऐप खुला हो तो नया ऑर्डर तुरंत दिखता है, badge + banner के साथ
- ऑर्डर flow: नया → स्वीकार करें (पिकअप OTP) → पैक कर दिया (डिलीवरी OTP) → राइडर को दें (पिकअप OTP) → डिलीवर हो गया (डिलीवरी OTP); WhatsApp पर ऑर्डर सारांश भेजा जा सकता है
- **ऐप बंद हो तो कोई push notification नहीं आता** — उसके लिए FCM चाहिए, जो अभी नहीं बना है

पूरा README: [`vendor/README.md`](vendor/README.md) — setup में पहले Firebase console में vendor app (`com.aistudio.govinto.vendor`) रजिस्टर करके `vendor/google-services.json` replace करना ज़रूरी है।

```bash
./gradlew :vendor:testDebugUnitTest   # vendor unit tests
./gradlew :vendor:assembleDebug       # vendor debug APK
```
