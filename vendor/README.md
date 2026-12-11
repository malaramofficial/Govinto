# GoVinto Vendor — दुकानदार ऐप

**GoVinto Vendor** — दुकानदारों के लिए अलग ऐप। ग्राहक वाला GoVinto ऐप (`app/` module) सिर्फ खरीदारी के लिए है; यह `vendor/` module सिर्फ दुकानदार के लिए है: अपनी दुकान रजिस्टर करें, सामान जोड़ें, ऑर्डर स्वीकार करें, पैक करें और राइडर को दें। डिलीवरी राइडर ऐप (`rider/` module) से होती है — दुकानदार खुद "डिलीवर हो गया" नहीं करता।

> यह module `malaramofficial/Govinto` repo के अंदर है क्योंकि नया अलग repo (`Govinto-Vendor`) GitHub App से बनाया नहीं जा सका (403 — integration को repo create करने की permission नहीं है)। जब कभी अलग repo बनाना हो, तो यही `vendor/` module वहाँ ले जाया जा सकता है।

## Features

- **Google Sign-In ही** — कोई manual login नहीं (customer app जैसा ही Credential Manager flow)
- **मेरी दुकान** — नाम (Hindi + English), मालिक (ज़रूरी), 10-digit मोबाइल (ज़रूरी, validate होता है), इलाका, पता, कैटेगरी (customer app के chips वाली canonical list से dropdown — Grocery, Vegetables, General Store, Pharmacy, Bakery, Electronics, Other), खुली/बंद। Save के बाद profile view पर वापस आते हैं; save fail हो तो form भरी हुई जानकारी के साथ खुला रहता है।
- **सामान** — Hindi + English नाम, कीमत (paise में, ₹99.50 सही रहता है, 0 से ज़्यादा ज़रूरी), इकाई, स्टॉक (खाली नहीं छोड़ सकते; edit में स्टॉक न बदलो तो live स्टॉक ही रहता है — पुरानी form value से स्टॉक वापस नहीं बढ़ता), फोटो (Cloudinary), उपलब्ध on/off
- **सामान की फोटो — गैलरी या कैमरा** — product editor में Gallery से चुनें या Camera से सीधे फोटो लें (FileProvider + TakePicture); फोटो save पर Cloudinary पर upload होती है
- **लाइव ऑर्डर** — ऐप खुला हो तो नया ऑर्डर तुरंत दिखता है (Firestore listener), नए ऑर्डर पर badge + banner। Listener fail हो तो error + Retry दिखता है और आख़िरी cached list दिखती है — ऐप crash नहीं होता।
- **बंद ऐप पर notification (FCM)** — GitHub Actions poller (main branch) हर ~5 मिनट में नया/cancel ऑर्डर check करके push भेजता है (नीचे "FCM" देखें)
- **ऑर्डर flow** — नया → स्वीकार करें → पैक कर दिया → राइडर accept करे तो उसे दें (पिकअप OTP डालकर) → राइडर डिलीवर करता है। OTP ग्राहक ऐप ऑर्डर के समय बनाता है; दुकानदार ऐप OTP कभी दोबारा नहीं बनाता और डिलीवरी OTP दुकानदार को दिखता भी नहीं।
- **रद्द (cancel) सिर्फ़ पैक से पहले** — PLACED/ACCEPTED ऑर्डर रद्द हो सकता है और उसका स्टॉक अपने-आप वापस जुड़ जाता है। **Packed order cancel नहीं होगा** (Rohit का फैसला, 2026-12-11)।
- **पैसे का हिसाब साफ़** — ऑर्डर detail में सामान का कुल + डिलीवरी फीस + कुल + COD में ग्राहक से लेने वाली रकम अलग-अलग दिखती है
- **WhatsApp** — ऑर्डर का सारांश (fee split के साथ) `wa.me` लिंक से ग्राहक को भेजा जा सकता है (OTP मैसेज में नहीं जाते)
- **Room cache (mirror)** — दुकान/सामान/ऑर्डर Room में mirror होते हैं ताकि listener fail होने पर आख़िरी cached जानकारी दिख सके। यह पूरा offline mode नहीं है: लिखना (save/order action) हमेशा Firestore से ही होता है।
- **Launcher icon** — नीला shopping-bag "G" logo + orange swoosh (brand blue `#2563EB`), customer app जैसा ही

## Tech

- Kotlin + Jetpack Compose (Material 3), AGP 9.1.1, Kotlin 2.2.10, Compose BOM 2025.12.01, KSP 2.3.6 — customer app (`app/`) जैसा ही stack
- Package **`com.aistudio.govinto.vendor`** (applicationId भी वही); पहले `com.example.vendor` था, 2026-12-09 को rename किया गया
- Firebase Auth (Google Sign-In) + Firestore (`shops`, `shops/{shopId}/products`, `orders`) + **Firebase Cloud Messaging** — project **`govinto-3b4ca`**
- Room v3 (UserSession, Shop, ShopProduct, VendorOrder, RestockMarker) — v1→v2 (shop GPS) और v2→v3 (fee split/rider/restock marker) migrations हैं; Room DB backup/device-transfer से excluded है (ग्राहक के नाम/फोन/पते हैं)
- Cloudinary (unsigned preset से फोटो upload — वही cloud/preset, `govinto/vendor/products` folder)
- Release build में **R8 minify + shrinkResources ON** हैं (rules: `vendor/proguard-rules.pro`)। Vendor CI हर vendor push पर unit tests + debug APK + **signed release APK** बनाती है।
- GitHub Actions CI (`.github/workflows/vendor.yml`) — `vendor/**` push/PR पर

## Setup

**Prerequisites:** [Android Studio](https://developer.android.com/studio) (JDK 17)

1. Android Studio में project खोलें।
2. **Firebase — पहले से हो गया है:** vendor app Firebase console में रजिस्टर है (project `govinto-3b4ca`, package `com.aistudio.govinto.vendor`, nickname "Govinto Vendor"), `vendor/google-services.json` असली file है, और debug + release keystore के SHA-1 console में registered हैं (Google Sign-In release build में काम करता है)। नया keystore बनाओ तो उसका SHA-1 भी console में जोड़ना होगा।
3. Firebase console में Google provider **enabled** रखें। Firestore rules repo के root `firestore.rules` में हैं — **एक ही canonical copy हर branch पर byte-identical** रहनी चाहिए (customer/vendor/rider)। Deploy:
   ```bash
   firebase deploy --only firestore:rules
   ```
   या console (Firestore Database → Rules) में paste करके Publish करें। **ध्यान दें:** round-3 rules का functional redeploy अभी बाकी है — जब तक redeploy नहीं होता, console में पहले से लगी rules ही लागू हैं। ऐप दोनों के साथ चलता है; सिर्फ़ cancelled-order का `stockRestoredAt` marker redeploy के बाद ही लगेगा (तब तक ऐप उसे log करके अगले launch पर फिर कोशिश करता है, crash नहीं होता)।
4. Cloudinary: upload preset **`govinto_upload`** unsigned है — Cloudinary dashboard में उस पर restrictions लगाएँ (folder `govinto/vendor/products`, सिर्फ image, max size)। Cloud name/preset code में hardcoded नहीं हैं; `gradle.properties` या `local.properties` में override कर सकते हैं:
   ```properties
   CLOUDINARY_CLOUD_NAME=dsnetrfzy
   CLOUDINARY_UPLOAD_PRESET=govinto_upload
   ```

## Build

```bash
./gradlew :vendor:testDebugUnitTest   # unit tests
./gradlew :vendor:assembleDebug       # debug APK
./gradlew :vendor:assembleRelease     # release APK (upload keystore ज़रूरी — नीचे देखें)
```

Release signing: keystore `my-upload-key.jks` repo में **नहीं** है (और कभी commit नहीं करना)। Vendor app के लिए customer app वाला keystore reuse न करें — इस applicationId के लिए अलग upload key है (CI में `VENDOR_RELEASE_KEYSTORE_*` secrets से decode होती है)। **Keystore न हो तो release build fail हो जाती है** — चुपचाप debug key से sign नहीं होती। Local debug build बिना keystore के चलती है।

## दुकानदार कैसे शुरू करें

1. Vendor app install करके Google से लॉगिन करें (पहली बार Android 13+ पर notification की permission माँगी जाएगी — नए ऑर्डर की notification के लिए Allow करें)।
2. **मेरी दुकान** में दुकान का नाम, मालिक, मोबाइल, कैटेगरी (dropdown से), इलाका, पता भरें और सेव करें। दुकान खुली रखें (बंद दुकान के नए ऑर्डर ग्राहकों को नहीं दिखेंगे)। Location set करना न भूलें — 8 km का gate उसी से चलता है।
3. **सामान** में products जोड़ें — नाम (हिंदी में भी), कीमत, इकाई, स्टॉक, फोटो (गैलरी या कैमरा)।
4. ग्राहक GoVinto customer app से ऑर्डर करेगा — ऑर्डर **ऐप खुला हो तो तुरंत** Orders tab में दिखेगा, नए ऑर्डर पर badge लगेगा; **ऐप बंद हो तो ~5 मिनट में FCM notification** आएगा।

## ऑर्डर flow

```
नया (PLACED)
  → स्वीकार करें (ACCEPTED)
  → पैक कर दिया (PACKED) — अब राइडर ऐप में ऑर्डर दिखता है
  → राइडर accept करे (उसका नाम दुकानदार को दिखता है) → राइडर को दें (OUT_FOR_DELIVERY)
       — राइडर से पिकअप OTP पूछकर डालें; राइडर assign हुए बिना handover नहीं होगा
  → राइडर डिलीवर करता है (DELIVERED) — ग्राहक डिलीवरी OTP राइडर को देता है
रद्द (CANCELLED) सिर्फ़ PLACED / ACCEPTED से — स्टॉक अपने-आप वापस जुड़ जाता है।
Packed order cancel नहीं होगा।
```

OTP ग्राहक ऐप ऑर्डर रखते समय बनाता है (pickup + delivery दोनों)। दुकानदार ऐप accept/pack पर OTP **नहीं** बदलता। गलत पिकअप OTP डालने पर handover आगे नहीं बढ़ता।

## FCM — बंद ऐप पर notification

**Sender बन गया है:** GitHub Actions workflow (`.github/workflows/fcm-notify.yml`, main branch) हर ~5 मिनट में Firestore check करके नए/cancel ऑर्डर पर push भेजता है (secret: `FIREBASE_KEY_JSON`)। बंद ऐप पर notification लगभग 5 मिनट में आता है।

**Client side (इस ऐप में):**
- `VendorMessagingService` — push आते ही notification दिखाता है (channel `govinto_vendor_new_order`, high importance; channel app खुलते ही pre-create होता है और manifest में default channel भी यही है, ताकि fresh install पर background push drop न हो)।
- हर ऑर्डर की notification अलग होती है (per-order id); tap करने पर Orders tab खुलता है और वह ऑर्डर खुल जाता है।
- Shopkeeper के device का FCM token उसकी दुकान के Firestore document में `fcmToken` field के तौर पर save होता है — login/shop load पर (fail हो तो फिर कोशिश होती है) और token बदलने पर (`onNewToken`)। Sign-out पर token दुकान से हट जाता है ताकि पुरानी दुकान के push इस device पर न आएँ।
- Android 13+ पर पहली बार app खुलने पर notification permission माँगी जाती है (`MainActivity`)।

## Tests

- `OrderLogicTest` — ऑर्डर total (paise सही), status transitions (skip/backwards reject, **cancel सिर्फ़ PACKED से पहले**, unknown status non-actionable), restock quantity aggregation, category canonicalisation (`eloctronic` → Electronics), 10-digit mobile validation, WhatsApp summary (OTP नहीं, fee split है), items JSON productId round-trip
- `PriceFormatTest` — कीमत paise में format/parse (₹750, ₹99.50, गलत input reject)
- FCM service का unit test नहीं है — `FirebaseMessagingService`/`NotificationManager` Android framework classes हैं, plain JVM test में stub हैं; notification flow device पर test करें।

## Limitations (जानबूझकर / बाकी काम)

- **Round-3 Firestore rules का console redeploy बाकी है** (Rohit के साथ)। तब तक cancelled-order stock marker (`stockRestoredAt`) नहीं लगेगा — ऐप log करके हर launch पर फिर कोशिश करता है; vendor-cancel का restock पहले से काम करता है, customer-cancel का restock भी redeploy के बाद ही पूरा होगा (marker के साथ atomic है, इसलिए आधा restock कभी नहीं होता)।
- **Room cache offline mode नहीं है** — listener fail होने पर आख़िरी cached list दिखती है, पर कोई भी save/action internet के बिना नहीं होगा।
- **एक दुकान = एक FCM token** — दूसरे device पर login करने से notification उसी device पर जाने लगेंगे।
- Launcher icon के legacy PNGs (API 24/25) repo में हैं; adaptive icon Android 8+ पर सही दिखता है।
