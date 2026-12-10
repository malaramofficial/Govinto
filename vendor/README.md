# GoVinto Vendor — दुकानदार ऐप

**GoVinto Vendor** — दुकानदारों के लिए अलग ऐप। ग्राहक वाला GoVinto ऐप (`app/` module) सिर्फ खरीदारी के लिए है; यह `vendor/` module सिर्फ दुकानदार के लिए है: अपनी दुकान रजिस्टर करें, सामान जोड़ें, ऑर्डर स्वीकार करें, पैक करें, राइडर को दें और डिलीवर करें।

> यह module `malaramofficial/Govinto` repo के अंदर है क्योंकि नया अलग repo (`Govinto-Vendor`) GitHub App से बनाया नहीं जा सका (403 — integration को repo create करने की permission नहीं है)। जब कभी अलग repo बनाना हो, तो यही `vendor/` module वहाँ ले जाया जा सकता है।

## Features

- **Google Sign-In ही** — कोई manual login नहीं (customer app जैसा ही Credential Manager flow)
- **मेरी दुकान** — नाम (Hindi + English), मालिक, मोबाइल, इलाका, पता, कैटेगरी, खुली/बंद
- **सामान** — Hindi + English नाम, कीमत (paise में, ₹99.50 सही रहता है), इकाई, स्टॉक, फोटो (Cloudinary), उपलब्ध on/off
- **सामान की फोटो — गैलरी या कैमरा** — product editor में Gallery से चुनें या Camera से सीधे फोटो लें (FileProvider + TakePicture, customer app के sell screen जैसा ही flow); फोटो save पर Cloudinary पर upload होती है
- **लाइव ऑर्डर** — ऐप खुला हो तो नया ऑर्डर तुरंत दिखता है (Firestore listener), नए ऑर्डर पर badge + banner
- **बंद ऐप पर notification (FCM client)** — नया ऑर्डर आने पर Firebase Cloud Messaging से notification आता है (देखें नीचे "FCM")
- **ऑर्डर flow** — नया → स्वीकार करें (पिकअप OTP बनता है) → पैक कर दिया (डिलीवरी OTP बनता है) → राइडर को दें (पिकअप OTP डालकर) → डिलीवर हो गया (डिलीवरी OTP डालकर)
- **WhatsApp** — ऑर्डर का सारांश `wa.me` लिंक से ग्राहक को भेजा जा सकता है (OTP मैसेज में नहीं जाते — OTP राइडर/ग्राहक से आमने-सामने verify होते हैं)
- **Room cache** — दुकान, सामान और ऑर्डर offline भी दिखते हैं; Firestore ही source of truth है
- **Launcher icon** — navy + gold दुकान (storefront) adaptive icon; Android 8+ पर launcher में सही दिखता है

## Tech

- Kotlin + Jetpack Compose (Material 3), AGP 9.1.1, Kotlin 2.2.10, Compose BOM 2025.12.01, KSP 2.3.6 — customer app (`app/`) जैसा ही stack
- Package **`com.aistudio.govinto.vendor`** (applicationId भी वही); पहले `com.example.vendor` था, 2026-12-09 को rename किया गया
- Firebase Auth (Google Sign-In) + Firestore (`shops`, `shops/{shopId}/products`, `orders`) + **Firebase Cloud Messaging (client)** — project **`govinto-3b4ca`**
- Room v1 (UserSession, Shop, ShopProduct, VendorOrder)
- Cloudinary (unsigned preset से फोटो upload — वही cloud/preset, `govinto/vendor/products` folder)
- Release build में **R8 minify + shrinkResources ON** हैं (rules: `vendor/proguard-rules.pro` — Room, Firebase, org.json, BuildConfig keeps)। ध्यान दें: Vendor CI सिर्फ debug APK बनाती है, इसलिए release build CI से verify नहीं हुआ है — ship करने से पहले `./gradlew :vendor:assembleRelease` चलाकर device पर test करें।
- GitHub Actions CI (`.github/workflows/vendor.yml`) — हर push/PR पर unit tests + debug APK

## Setup

**Prerequisites:** [Android Studio](https://developer.android.com/studio) (JDK 17)

1. Android Studio में project खोलें।
2. **Firebase — पहले से हो गया है (2026-12-09):** vendor app Firebase console में रजिस्टर है (project `govinto-3b4ca`, package `com.aistudio.govinto.vendor`, nickname "Govinto Vendor"), और `vendor/google-services.json` console से download की हुई असली file है। अगर फिर कभी replace करना हो, तो Firebase console (project `govinto-3b4ca`) से download करके replace करें।
   - **SHA-1 जोड़ना बाकी है:** Google Sign-In के लिए Firebase console → Project settings → "Govinto Vendor" app में अपने debug keystore और upload keystore के SHA-1 डालें (नहीं तो कुछ device पर Google Sign-In fail हो सकता है)।
3. Firebase console में Google provider **enabled** रखें, और Firestore rules deploy करें:
   ```bash
   firebase deploy --only firestore:rules
   ```
   Rules repo के `firestore.rules` में हैं: दुकान सब पढ़ सकते हैं, पर बनाना/बदलना सिर्फ मालिक कर सकता है; products सिर्फ उसी दुकान का मालिक बदल सकता है; orders सिर्फ उस ऑर्डर का ग्राहक या दुकानदार पढ़/बदल सकता है। FCM token (`fcmToken`) दुकान के document का ही एक field है — उसके लिए rules में कोई बदलाव नहीं चाहिए था, मालिक अपनी दुकान update कर ही सकता है।
4. Cloudinary: upload preset **`govinto_upload`** unsigned है — Cloudinary dashboard में उस पर restrictions लगाएँ (folder `govinto/vendor/products`, सिर्फ image, max size)। Cloud name/preset code में hardcoded नहीं हैं; `gradle.properties` या `local.properties` में override कर सकते हैं:
   ```properties
   CLOUDINARY_CLOUD_NAME=dsnetrfzy
   CLOUDINARY_UPLOAD_PRESET=govinto_upload
   ```

## Build

```bash
./gradlew :vendor:testDebugUnitTest   # unit tests
./gradlew :vendor:assembleDebug       # debug APK
./gradlew :vendor:assembleRelease     # release APK (अपना keystore चाहिए; CI से verify नहीं हुआ — device पर test करें)
```

Release signing: keystore `my-upload-key.jks` repo में **नहीं** है (और कभी commit नहीं करना)। Vendor app के लिए customer app वाला keystore reuse न करें — इस applicationId के लिए अलग upload key बनाएँ। Local release build में keystore न हो तो debug key से sign होकर build हो जाती है, fail नहीं होती।

## दुकानदार कैसे शुरू करें

1. Vendor app install करके Google से लॉगिन करें (पहली बार Android 13+ पर notification की permission माँगी जाएगी — नए ऑर्डर की notification के लिए Allow करें)।
2. **मेरी दुकान** में दुकान का नाम, मोबाइल, इलाका, पता, कैटेगरी भरें और सेव करें। दुकान खुली रखें (बंद दुकान के नए ऑर्डर ग्राहकों को नहीं दिखेंगे)।
3. **सामान** में products जोड़ें — नाम (हिंदी में भी), कीमत, इकाई, स्टॉक, फोटो (गैलरी या कैमरा)।
4. ग्राहक GoVinto customer app से ऑर्डर करेगा — ऑर्डर **ऐप खुला हो तो तुरंत** Orders tab में दिखेगा, नए ऑर्डर पर badge लगेगा; **ऐप बंद हो तो FCM notification** आएगा (नीचे देखें — server follow-up बाकी है)।

## ऑर्डर flow

```
नया (NEW)
  → स्वीकार करें (ACCEPTED) — पिकअप OTP बनता है, दुकानदार को दिखता है
  → पैक कर दिया (PACKED) — डिलीवरी OTP बनता है, दुकानदार को दिखता है
  → राइडर को दें (OUT_FOR_DELIVERY) — राइडर का नाम + पिकअप OTP डालकर
  → डिलीवर हो गया (DELIVERED) — ग्राहक से डिलीवरी OTP पूछकर डालें
किसी भी step से पहले रद्द (CANCELLED) किया जा सकता है — डिलीवरी के बाद नहीं।
```

गलत OTP डालने पर step आगे नहीं बढ़ता — सही OTP पूछकर ही आगे बढ़ें।

## FCM — बंद ऐप पर notification

**Client side (इस ऐप में बना हुआ है):**
- `VendorMessagingService` (`FirebaseMessagingService`) — push आते ही notification दिखाता है (channel `govinto_vendor_new_order`, high importance, white storefront small icon, tap करने पर app खुलता है)।
- Shopkeeper के device का FCM token उसकी दुकान के Firestore document में `fcmToken` field के तौर पर save होता है — login/shop load पर एक बार (`VendorViewModel.refreshFcmToken`) और token बदलने पर (`onNewToken`)।
- Android 13+ पर पहली बार app खुलने पर notification permission माँगी जाती है (`MainActivity`)।
- Push का title/body `RemoteMessage` के notification या data (`title`/`body`) से लिया जाता है; data में `orderId` भी भेजा जा सकता है।

**Server side (अभी बाकी है — इसके बिना कोई push नहीं आएगा):**
FCM को एक trusted sender चाहिए। इनमें से एक बनाना होगा:
1. **Cloud Function (सबसे सीधा):** Firestore trigger `orders/{orderId}` onCreate — जब `status == "NEW"` हो, तो उस order की `shopId` से दुकान का document पढ़कर `fcmToken` लें, और Firebase Admin SDK (`admin.messaging().send()`) से उस token पर message भेजें: title "नया ऑर्डर!", body ग्राहक का नाम + कुल राशि, data `{orderId}`। Cloud Functions के लिए Firebase Blaze plan चाहिए (free tier में 2M invocations/month शामिल हैं)।
2. **या Admin SDK sender:** कोई server/script जो Firestore orders को watch करे और Admin SDK से उसी तरह push भेजे — इसके लिए project के service-account credentials चाहिए।

जब तक sender नहीं बनता, तब तक बंद ऐप पर कोई notification नहीं आएगा; ऐप खुला हो तो नया ऑर्डर live listener से तुरंत दिखता ही है।

## Tests

- `OrderLogicTest` — ऑर्डर total (paise सही), status transitions (skip/backwards reject, cancel सिर्फ delivery से पहले), OTP 4-digit, WhatsApp लिंक, summary में OTP नहीं
- `PriceFormatTest` — कीमत paise में format/parse (₹750, ₹99.50, गलत input reject)
- FCM service का unit test नहीं है — `FirebaseMessagingService`/`NotificationManager` Android framework classes हैं, plain JVM test में stub हैं; notification flow device पर test करें।

## Limitations (जानबूझकर / बाकी काम)

- **FCM server sender बन गया है** — GitHub Actions workflow (`.github/workflows/fcm-notify.yml`, main branch) हर 5 मिनट में Firestore check करके नए/cancel ऑर्डर पर push भेजता है (secret: `FIREBASE_KEY_JSON`)। बंद ऐप पर notification लगभग 5 मिनट में आता है।
- **Release build CI से verify नहीं हुआ है** — minify ON है, पर Vendor CI सिर्फ debug APK बनाती है। Ship करने से पहले release APK device पर test करें।
- **Launcher icon — legacy PNGs बाकी हैं:** adaptive icon (vector + XML) repo में है, Android 8+ पर सही दिखेगा। API 24/25 (Android 7) के लिए legacy `mipmap-*/ic_launcher.png` चाहिए, जो GitHub API connector से push नहीं हो सके (binary file) — उसी storefront design के PNGs (`mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` + `ic_launcher_round.png`) तैयार करके GitHub web UI से upload करने हैं।
- Rider app अभी नहीं है — राइडर का नाम दुकानदार हाथ से डालता है, और OTP दुकानदार ही verify करता है।
