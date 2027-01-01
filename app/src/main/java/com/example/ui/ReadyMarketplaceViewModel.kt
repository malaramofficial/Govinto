package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.Cart
import com.example.data.ClientOrderIdHolder
import com.example.data.ChatMessage
import com.example.data.CustomerProfile
import com.example.data.CustomerProfileStore
import com.example.data.CustomerFcm
import com.example.data.CustomerOrder
import com.example.data.DeliveryLocation
import com.example.data.DeliveryPolicy
import com.example.data.DeliveryQuote
import com.example.data.GoVintoRepository
import com.example.data.Listing
import com.example.data.MAX_QTY_PER_PRODUCT
import com.example.data.OrderStatus
import com.example.data.PhoneValidation
import com.example.data.PriceFormat
import com.example.data.ProductSearchHit
import com.example.data.SHOP_CATEGORIES
import com.example.data.Shop
import com.example.data.ShopProduct
import com.example.data.UserSession
import com.example.data.canonicalCategory
import com.example.data.isShopVisibleOnHome
import com.example.data.searchProducts
import com.example.data.searchSuggestions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Ek service area jo customer haath se chun sakta hai (manual location
 * picker): GPS band/permission na mile to bhi area chun kar order ho
 * sake. Coordinates us area ke aas-paas ka approx point hai — asal
 * delivery pata checkout par likha jata hai, ye sirf service-area /
 * delivery-fee gate ke liye hai.
 */
data class ManualServiceArea(
    val nameHi: String,
    val nameEn: String,
    val pincode: String,
    val lat: Double,
    val lng: Double
)

/** Govinto ke service area (approx point Gudamalani, Rajasthan ke paas). */
val MANUAL_SERVICE_AREAS: List<ManualServiceArea> = listOf(
    ManualServiceArea("गुड़ामालानी", "Gudamalani", "344031", 25.15, 71.72),
    ManualServiceArea("बालोतरा area", "Balotra area", "344033", 25.16, 71.73)
)

/** One row in the Messages tab: a Firestore chat room plus its listing (when known). */
data class ChatConversation(
    val roomId: String,
    val listingCloudId: String,
    val listing: Listing?,
    val titleEn: String,
    val titleHi: String
)

class ReadyMarketplaceViewModel(application: Application, private val repository: GoVintoRepository) : AndroidViewModel(application) {
    val userSession: StateFlow<UserSession> = repository.userSession.map { it ?: UserSession() }.stateIn(viewModelScope, SharingStarted.Eagerly, UserSession())
    val listings: StateFlow<List<Listing>> = repository.allListings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _screen = MutableStateFlow("home")
    val screen: StateFlow<String> = _screen.asStateFlow()
    private val _chatId = MutableStateFlow<Int?>(null)
    val chatId: StateFlow<Int?> = _chatId.asStateFlow()
    val chatListing: StateFlow<Listing?> = _chatId.flatMapLatest { id -> if (id == null) flowOf(null) else repository.getListingById(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val messages: StateFlow<List<ChatMessage>> = _chatId.flatMapLatest { id -> if (id == null) flowOf<List<ChatMessage>>(emptyList()) else repository.getChatMessages(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- Shops (Home) ----
    val shopSearch = MutableStateFlow("")
    val shopCategory = MutableStateFlow("All")
    val shops: StateFlow<List<Shop>> = repository.allShops.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** True while the shop list syncs — Home shows a spinner, not "no shops". */
    val shopsLoading = MutableStateFlow(true)
    /**
     * Customer's delivery GPS point. Ek baar set ho jaye to phone par yaad
     * rehti hai (profile store) — app dobara khulne par wahi location
     * pehle se set milti hai, har order par dobara nahi mangi jati. Purani
     * ho to startup par chup-chaap refresh ki koshish hoti hai, aur
     * checkout par fresh-location wala niyam waisa hi rehta hai.
     */
    val deliveryLocation = MutableStateFlow<DeliveryLocation?>(
        CustomerProfileStore.loadLocation(application.applicationContext)
    )

    /**
     * Saved customer profile (naam/mobile/pata). Checkout khulte hi ye
     * bhara hua milta hai; mobile bina profile adhuri hai.
     */
    val customerProfile = MutableStateFlow(
        CustomerProfileStore.load(application.applicationContext, "")
    )
    /** Profile save ka sandesh (safal ya galti), profile screen par dikhta hai. */
    val profileMessage = MutableStateFlow("")
    val filteredShops: StateFlow<List<Shop>> = combine(shops, shopSearch, shopCategory, deliveryLocation) { all, q, cat, loc ->
        all.filter { shop ->
            // Store-review fix: Home lists only shops a customer can actually
            // order from — open, not explicitly unapproved, and with at least
            // one orderable product. Closed/empty/test shops were dead ends
            // with disabled buttons. productCount -1 = count fetch failed,
            // keep visible. The demo shop always passes the product check
            // only when it really has products, same as any shop.
            isShopVisibleOnHome(shop) &&
                // MJ-3: compare canonical categories so the typo'd "eloctronic"
                // shop is found under the Electronics chip.
                (cat == "All" || canonicalCategory(shop.category) == cat) &&
                (q.isBlank() || listOf(shop.name, shop.area, shop.address, shop.category)
                    .any { it.contains(q, true) })
        }.sortedWith(
            // Demo shop first (store review), then nearest shop first when
            // the customer location is known, then name. Shops without GPS
            // sort after located ones, never vanish.
            compareByDescending<Shop> { it.isDemoShop }
                .thenBy { shop ->
                    val lat = shop.shopLat; val lng = shop.shopLng
                    if (loc == null || lat == null || lng == null) Double.MAX_VALUE
                    else DeliveryPolicy.haversineKm(lat, lng, loc.lat, loc.lng)
                }
                .thenBy { it.name.lowercase() }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shopCategories: List<String> = SHOP_CATEGORIES

    // ---- Item search across shops (polish) ----
    /** All Room-cached products; search itself is local, zero reads per keystroke. */
    val allProducts: StateFlow<List<ShopProduct>> = repository.allProducts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** True while shop catalogues are being synced for the first search. */
    val searchLoading = MutableStateFlow(false)
    /** Shops whose catalogue sync was already attempted this session. */
    private val searchSyncedShopIds = mutableSetOf<String>()
    private var searchSyncJob: Job? = null

    /** Item results for the current query: item + shop, best match first. */
    val searchResults: StateFlow<List<ProductSearchHit>> =
        combine(shopSearch, allProducts, shops) { q, products, allShops ->
            searchProducts(q, products, allShops.associateBy { it.shopId })
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Type-ahead suggestions for the current query, in the chosen language. */
    val searchSuggestionsFlow: StateFlow<List<String>> =
        combine(shopSearch, allProducts, shops, userSession) { q, products, allShops, session ->
            searchSuggestions(q, products, allShops.associateBy { it.shopId }, session.selectedLanguage == "hi")
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val searchPrefs = application.applicationContext
        .getSharedPreferences("govinto_search", Context.MODE_PRIVATE)
    /** Last searches, newest first — one tap to search again. */
    val recentSearches = MutableStateFlow(
        searchPrefs.getString("recent", "").orEmpty().split("\n").filter { it.isNotBlank() }
    )

    fun rememberSearch(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val updated = (listOf(q) + recentSearches.value.filter { !it.equals(q, true) }).take(6)
        recentSearches.value = updated
        searchPrefs.edit().putString("recent", updated.joinToString("\n")).apply()
    }

    fun clearRecentSearches() {
        recentSearches.value = emptyList()
        searchPrefs.edit().remove("recent").apply()
    }

    /**
     * First time the customer searches, pull every visible shop's catalogue
     * into Room (TTL-aware: recently synced shops cost zero reads). After
     * that, search runs fully locally. Shops that appear later (new sync)
     * are picked up on the next query change.
     */
    fun ensureSearchCatalogue() {
        if (searchSyncJob?.isActive == true) return
        val pending = shops.value
            .filter { isShopVisibleOnHome(it) && it.shopId !in searchSyncedShopIds }
            .map { it.shopId }
        if (pending.isEmpty()) return
        searchSyncedShopIds.addAll(pending)
        searchLoading.value = true
        searchSyncJob = viewModelScope.launch {
            try {
                repository.syncProductsForSearch(pending)
            } finally {
                searchLoading.value = false
            }
        }
    }

    private val _selectedShop = MutableStateFlow<Shop?>(null)
    val selectedShop: StateFlow<Shop?> = _selectedShop.asStateFlow()
    val shopProducts: StateFlow<List<ShopProduct>> = _selectedShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList()) else repository.getProductsForShop(shop.shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** True while the open shop's catalogue is syncing — shop page
     *  loading dikhata hai, "saaman nahi hai" galat sandesh nahi. */
    val shopProductsLoading = MutableStateFlow(false)

    /** Kis dukaan ka catalogue sync pura ho chuka hai. Null = abhi load
     *  ho raha hai — UI tab tak skeleton dikhata hai, "saaman nahi hai"
     *  galat sandesh kabhi nahi, chahe loading flag race kar jaye. */
    val shopProductsLoadedFor = MutableStateFlow<String?>(null)

    // ---- Cart + checkout ----
    val cart = MutableStateFlow(Cart())
    /** MJ-4: set when the user adds from a second shop while the cart holds
     * another shop's items — the UI asks before wiping the old cart. */
    val pendingCartProduct = MutableStateFlow<ShopProduct?>(null)
    /** Shop of the pending product when it came from search (selected on confirm). */
    private var pendingCartShop: Shop? = null
    private var pendingCartGrams: Int = 0
    val checkoutOpen = MutableStateFlow(false)
    val checkoutName = MutableStateFlow("")
    val checkoutPhone = MutableStateFlow("")
    val checkoutAddress = MutableStateFlow("")
    val paymentMethod = MutableStateFlow("COD") // COD only — UPI removed (MJ-1)
    val orderError = MutableStateFlow("")
    val orderSuccess = MutableStateFlow("")
    /**
     * Upar se slide hone wala green popup: order place aur har status
     * badlav par ek baar. Null = koi popup nahi. Band karna UI ka
     * kaam hai (timer / tap / ×), yahan sirf naya popup banta hai.
     */
    val orderPopup = MutableStateFlow<OrderPopupEvent?>(null)
    private var orderPopupSeq = 0L
    /** Pehle load ke purane status par popup rokne wala dedupe niyam. */
    private val orderStatusDetector = OrderStatusChangeDetector()
    val placingOrder = MutableStateFlow(false)
    /**
     * Duplicate-order rok: ek checkout ki ek fixed client order ID.
     * Net atakne par dobara koshish me wahi ID jayegi, dusra order
     * nahi banega. Safal order par clear ho jati hai.
     */
    private val clientOrderId = ClientOrderIdHolder()
    /** Order id whose “dobara mangao” cart is being prepared; "" = none. */
    val reorderLoadingOrderId = MutableStateFlow("")
    /** Reorder result shown on the shop page (items added / skipped / price changed). */
    val reorderMessage = MutableStateFlow("")

    // ---- Service-area gate (per-shop radius from the shop's registered GPS point) ----
    /** True when the selected shop is provably out of range — checkout explains and blocks. */
    val serviceUnavailable = MutableStateFlow(false)
    /**
     * Guest browsing (store-review fix): shops/products/cart need no login.
     * Login is asked only at checkout / orders / profile. True = show the
     * login screen over browsing; dismissing returns to the shops.
     */
    val loginRequested = MutableStateFlow(false)

    // ---- My orders (uid-scoped: never another account's orders) ----
    val myOrders: StateFlow<List<CustomerOrder>> = userSession
        .map { it.uid }
        .distinctUntilChanged()
        .flatMapLatest { uid -> repository.ordersForUser(uid) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** Why an Add/stepper tap did nothing (closed / out of stock / cap / range) — shown in shop detail. */
    val cartMessage = MutableStateFlow("")

    val authError = MutableStateFlow("")
    val authLoading = MutableStateFlow(false)
    /**
     * Store-reviewer account (Firestore users/{uid}.isReviewer=true, sirf
     * Firebase console se set hota hai — rules me self-change band hai).
     * Sirf isi account ko location/8km/GPS/fresh-location gate se chhoot
     * hai taaki reviewer kisi bhi sheher se order flow test kar sake.
     * Asli customers ke liye saare niyam waise hi rehte hain.
     */
    private val _isReviewer = MutableStateFlow(false)
    val isReviewer: StateFlow<Boolean> = _isReviewer.asStateFlow()
    /** Last cloud-sync problem, shown on Home / Orders. Never swallowed silently. */
    val syncError = MutableStateFlow("")
    /** Chat problems (room could not be opened, message could not be sent). */
    val chatError = MutableStateFlow("")
    val conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    private val _chatRoomId = MutableStateFlow<String?>(null)
    val chatRoomId: StateFlow<String?> = _chatRoomId.asStateFlow()
    private var chatListenerJob: Job? = null
    private val orderWatcherJobs = mutableMapOf<String, Job>()

    init {
        viewModelScope.launch {
            reconcileAuthSession()
            // Saved profile is account ki hai to checkout pehle se bhara
            // mile; local adhuri ho to cloud (users/{uid}) se lane ki
            // koshish — naye phone par bhi profile wapas mil jaye.
            loadSavedProfile(userSession.value.uid)
            ensureGuestAuth()
            refreshShops()
        }
        // Live order updates (M-4): watch every non-terminal order of this
        // account so status / OTP / riderName update in-app without refresh.
        viewModelScope.launch {
            myOrders.collect { orders ->
                syncOrderWatchers(orders)
                // Status badlav par green popup + dhun. Detector pehle
                // load ke purane status aur dohraaye status par chup
                // rehta hai — popup sirf asli badlav par aata hai.
                orderStatusDetector.onOrders(orders)?.let { changed ->
                    showOrderPopup(changed)
                }
            }
        }
        // Reviewer flag account ke saath bandha hai: login/logout/account
        // badalne par dobara padho, guest par hamesha false.
        viewModelScope.launch {
            userSession.map { it.uid }.distinctUntilChanged().collect { uid ->
                refreshReviewerFlag(uid)
            }
        }
        // Item search: first keystroke syncs shop catalogues into Room
        // (TTL-aware); matching itself is local, no reads per keystroke.
        viewModelScope.launch {
            shopSearch.collect { q -> if (q.isNotBlank()) ensureSearchCatalogue() }
        }
        // Shops may finish loading after the customer started typing.
        viewModelScope.launch {
            shops.collect { if (shopSearch.value.isNotBlank()) ensureSearchCatalogue() }
        }
    }

    /**
     * Room session vs FirebaseAuth reconciliation on launch (R3-10): if Room
     * says logged-in but Firebase has no user (revoked/expired) or a
     * DIFFERENT uid, force re-login and clear per-account data. If they
     * match, refresh the FCM token.
     */
    private suspend fun reconcileAuthSession() {
        val session = runCatching { repository.userSession.first() }.getOrNull() ?: UserSession()
        val firebaseUser = FirebaseAuth.getInstance().currentUser
        when {
            session.isLoggedIn && firebaseUser == null -> {
                repository.clearAccountData()
                repository.saveUserSession(UserSession(selectedLanguage = session.selectedLanguage))
            }
            session.isLoggedIn && session.uid.isNotBlank() && session.uid != firebaseUser?.uid -> {
                repository.clearAccountData()
                repository.saveUserSession(UserSession(selectedLanguage = session.selectedLanguage))
            }
            session.isLoggedIn && firebaseUser != null -> {
                if (session.uid.isBlank()) {
                    // Pre-round-3 session without uid: cached rows may belong
                    // to another account — clear them, adopt the Firebase uid,
                    // orders re-sync from the cloud for this account.
                    repository.clearAccountData()
                    repository.saveUserSession(session.copy(uid = firebaseUser.uid))
                }
                CustomerFcm.refreshAndSaveToken()
            }
        }
    }

    /**
     * Guest browsing fix (wasmdroid test, 2026-12-18): bina login ke
     * dukaanen khaali dikhti thi, login karte hi demo dukaan aa gayi.
     * Shops/products rules me public-read hain, lekin asal deployed
     * rules ya network par guest read ruk sakta hai — isliye guest ko
     * chup-chaap anonymous sign-in kar do, taaki dukaanen/saaman bina
     * Google login ke dikhen. Login sirf order/checkout par lagega
     * (placeOrder asal login user maangta hai — Google ya email/password;
     * anonymous user se order nahi hoga, dekho ShopService). Anonymous fail ho
     * jaye to bhi aage badho: public-read rules par dukaanen phir bhi
     * aa sakti hain, aur sync error banner sach bata dega.
     */
    private suspend fun ensureGuestAuth() {
        val auth = FirebaseAuth.getInstance()
        if (auth.currentUser != null) return
        runCatching { auth.signInAnonymously().await() }
    }

    /** Localised, user-safe error text — never raw Firebase English (R3-13). */
    private fun friendlyError(e: Throwable, fallbackHi: String, fallbackEn: String): String {
        val hi = userSession.value.selectedLanguage == "hi"
        // Transaction ke andar phenka gaya exception kabhi cause me
        // lapeta hua aata hai — asal code wahi se nikalo, warna har
        // wajah ek hi aam sandesh me chhup jati hai (2027-01-01).
        val root = generateSequence(e) { it.cause }.last()
        val firestoreCode = (e as? FirebaseFirestoreException)?.code
            ?: (root as? FirebaseFirestoreException)?.code
        return when {
            firestoreCode == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                if (hi) "अनुमति नहीं मिली — लॉगिन फिर से करके कोशिश करें।" else "Permission denied — please sign in again and retry."
            firestoreCode == FirebaseFirestoreException.Code.UNAVAILABLE ||
                firestoreCode == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                if (hi) "इंटरनेट/सर्वर से संपर्क नहीं हो सका — फिर कोशिश करें।" else "Could not reach the server — please retry."
            // Our own validation messages are already in Hindi.
            root is IllegalArgumentException || root is IllegalStateException ->
                root.message?.takeIf { it.isNotBlank() } ?: if (hi) fallbackHi else fallbackEn
            // Aam sandesh ke saath code bhi, taaki wajah pakdi ja sake.
            firestoreCode != null ->
                (if (hi) fallbackHi else fallbackEn) + " ($firestoreCode)"
            else -> if (hi) fallbackHi else fallbackEn
        }
    }

    private fun hi(): Boolean = userSession.value.selectedLanguage == "hi"

    /**
     * Loads the shop list from Firestore into Room. Errors are surfaced, not
     * swallowed. Non-forced calls may be served from the Room cache inside
     * the sync TTL (zero Firestore reads on a quick reopen); the cached list
     * is already on screen, so only show the spinner when nothing is cached.
     */
    suspend fun refreshShops(force: Boolean = false) {
        shopsLoading.value = shops.value.isEmpty()
        try {
            repository.syncShopsFromCloud(force)
            syncError.value = ""
        } catch (e: Exception) {
            // Last-good shops stay visible; this banner says they may be stale.
            syncError.value = friendlyError(e, "दुकानें अपडेट नहीं हो सकीं — पुरानी सूची दिख रही है, फिर कोशिश करें।", "Shops could not update — showing the last list, please retry.")
        } finally {
            shopsLoading.value = false
        }
    }

    /** Manual retry/refresh: always reads the server, ignoring the TTL. */
    fun retrySync() = viewModelScope.launch { refreshShops(force = true) }
    fun clearSyncError() { syncError.value = "" }
    fun clearChatError() { chatError.value = "" }
    fun clearOrderMessages() { orderError.value = ""; orderSuccess.value = "" }

    /** Popup band karo — sirf wahi popup jo abhi dikh raha hai (purana
     *  timer naye popup ko band na kar de). */
    fun dismissOrderPopup(id: Long) {
        if (orderPopup.value?.id == id) orderPopup.value = null
    }

    /**
     * Green popup ka sandesh maujooda bhasha (Hindi/English) me banao.
     * Chhota rakho: shirshak + order number, rakam aur dukaan.
     */
    private fun showOrderPopup(order: CustomerOrder) {
        val hi = hi()
        val status = order.statusEnum
        val title = when (status) {
            OrderStatus.PLACED -> if (hi) "ऑर्डर मिल गया!" else "Order placed!"
            OrderStatus.ACCEPTED -> if (hi) "दुकान ने ऑर्डर स्वीकार कर लिया" else "Shop accepted your order"
            OrderStatus.PACKED -> if (hi) "ऑर्डर पैक हो गया" else "Order packed"
            OrderStatus.OUT_FOR_DELIVERY -> if (hi) "ऑर्डर रास्ते में है" else "Order is on the way"
            OrderStatus.DELIVERED -> if (hi) "ऑर्डर डिलीवर हो गया" else "Order delivered"
            OrderStatus.CANCELLED -> if (hi) "ऑर्डर रद्द हो गया" else "Order cancelled"
        }
        val message = buildList {
            add("#${order.orderId.take(8)}")
            if (order.totalPaise > 0) add(PriceFormat.formatPaise(order.totalPaise))
            if (order.shopName.isNotBlank()) add(order.shopName)
        }.joinToString(" • ")
        orderPopupSeq += 1
        orderPopup.value = OrderPopupEvent(orderPopupSeq, status, title, message)
    }

    // ---- Service-area gate helpers ----

    fun setDeliveryLocation(location: DeliveryLocation?) {
        deliveryLocation.value = location
        serviceUnavailable.value = false
        // Location yaad rakho: agli baar app/order par dobara na mangi jaye.
        if (location != null) {
            CustomerProfileStore.saveLocation(getApplication<Application>().applicationContext, location)
        }
    }

    /**
     * Manual area picker: chune hue area ka approx point delivery
     * location bana do, fresh timestamp ke saath (taaki checkout ka
     * fresh-location niyam mane). GPS na mile/permission na ho tab bhi
     * customer apna area chun kar order kar sakta hai.
     */
    fun setManualLocation(area: ManualServiceArea) {
        setDeliveryLocation(
            DeliveryLocation(
                lat = area.lat,
                lng = area.lng,
                accuracyMeters = null,
                fixTimeMs = System.currentTimeMillis(),
                isApproximate = true
            )
        )
    }

    /**
     * users/{uid}.isReviewer padho. Guest/blank uid, doc na ho, ya
     * network/rules fail — sab par false (chhoot kabhi galti se na mile).
     * Beech me account badal gaya ho to purana jawab na lagao.
     */
    private suspend fun refreshReviewerFlag(uid: String) {
        if (uid.isBlank()) {
            _isReviewer.value = false
            return
        }
        val flag = runCatching {
            FirebaseFirestore.getInstance()
                .collection("users").document(uid).get().await()
                .getBoolean("isReviewer") == true
        }.getOrDefault(false)
        // Session flow thoda peeche ho sakta hai (login ke turant baad),
        // isliye FirebaseAuth ka current uid bhi pakka saboot hai.
        if (userSession.value.uid == uid ||
            FirebaseAuth.getInstance().currentUser?.uid == uid
        ) {
            _isReviewer.value = flag
        }
    }

    // ---- Saved customer profile (naam/mobile/pata) ----

    /** Checkout ke khaali khane saved profile se bhar do (likha hua na mitao). */
    private fun prefillCheckoutFromProfile() {
        val profile = customerProfile.value
        if (checkoutName.value.isBlank()) {
            checkoutName.value = profile.name.ifBlank { userSession.value.displayName }
        }
        if (checkoutPhone.value.isBlank()) checkoutPhone.value = profile.phone
        if (checkoutAddress.value.isBlank()) checkoutAddress.value = profile.address
    }

    /** Local profile load karo; adhuri ho to cloud se poori lane ki koshish. */
    private suspend fun loadSavedProfile(uid: String) {
        val context = getApplication<Application>().applicationContext
        customerProfile.value = CustomerProfileStore.load(context, uid)
        prefillCheckoutFromProfile()
        if (uid.isNotBlank() && !customerProfile.value.isComplete) {
            CustomerProfileStore.loadFromCloud(context, uid)?.let { cloud ->
                // Account beech me badal gaya ho to purani profile na lagao.
                if (userSession.value.uid == uid) {
                    customerProfile.value = cloud
                    prefillCheckoutFromProfile()
                }
            }
        }
    }

    /**
     * Profile screen se save. Mobile number zaroori hai — bina sahi
     * 10-ank mobile ke profile save nahi hoti, saaf sandesh milta hai.
     */
    /** @return true jab profile save ho gayi (form minimize kar sakte hain). */
    fun saveProfile(name: String, phone: String, address: String): Boolean {
        val cleanName = name.trim()
        val cleanAddress = address.trim()
        val normalizedPhone = PhoneValidation.normalize(phone)
        profileMessage.value = when {
            cleanName.length < 2 ->
                if (hi()) "कृपया सही नाम लिखें।" else "Please enter your correct name."
            normalizedPhone == null ->
                if (hi()) "मोबाइल नंबर ज़रूरी है — 6-9 से शुरू होने वाला सही 10 अंकों का नंबर लिखें, तभी profile save होगी।"
                else "Mobile number is required — enter a valid 10-digit number starting with 6-9 to save your profile."
            cleanAddress.length < 10 ->
                if (hi()) "कृपया पूरा पता लिखें (कम से कम 10 अक्षर)।" else "Please enter your full address (at least 10 characters)."
            else -> ""
        }
        if (profileMessage.value.isNotBlank()) return false
        val profile = CustomerProfile(
            name = cleanName,
            phone = normalizedPhone!!,
            address = cleanAddress,
            uid = userSession.value.uid
        )
        CustomerProfileStore.save(getApplication<Application>().applicationContext, profile)
        customerProfile.value = profile
        // Checkout bhi turant isi profile se bhara mile.
        checkoutName.value = profile.name
        checkoutPhone.value = profile.phone
        checkoutAddress.value = profile.address
        profileMessage.value =
            if (hi()) "Profile save हो गई — अब ऑर्डर करते समय नाम, मोबाइल और पता भरा हुआ मिलेगा।"
            else "Profile saved — name, mobile and address will be filled in at checkout."
        return true
    }

    fun clearProfileMessage() { profileMessage.value = "" }

    /** Straight-line km from the customer's point to a shop, or null when either side has no GPS point yet. */
    fun distanceToShop(shop: Shop): Double? {
        val loc = deliveryLocation.value ?: return null
        val lat = shop.shopLat ?: return null
        val lng = shop.shopLng ?: return null
        return DeliveryPolicy.haversineKm(lat, lng, loc.lat, loc.lng)
    }

    /**
     * Distance used for ordering gates/fee: 0 km for the demo shop and
     * 1.0 km for the reviewer account (orderable from anywhere, for store
     * review; 1 km se delivery fee ki pehli slab sahi dikhti hai), the
     * real distance otherwise.
     */
    fun orderDistanceKm(shop: Shop): Double? = when {
        shop.isDemoShop -> 0.0
        _isReviewer.value -> 1.0
        else -> distanceToShop(shop)
    }

    /** Fee / free-delivery quote for the current cart + selected shop. Null when no shop is open. */
    fun deliveryQuote(): DeliveryQuote? {
        val shop = selectedShop.value ?: return null
        return DeliveryPolicy.quote(cart.value.subtotalPaise(), orderDistanceKm(shop), shop.deliveryRadiusKm)
    }

    /** Effective (8 km-capped) radius for a shop, even for stale Room rows. */
    fun effectiveRadiusKm(shop: Shop): Double = DeliveryPolicy.effectiveRadiusKm(shop.deliveryRadiusKm)

    /** True only when the distance is known AND beyond the shop's effective radius. */
    fun isShopOutOfRange(shop: Shop): Boolean {
        if (shop.isDemoShop || _isReviewer.value) return false
        val distance = distanceToShop(shop) ?: return false
        return distance > effectiveRadiusKm(shop)
    }

    fun shopHasGps(shop: Shop): Boolean = shop.shopLat != null && shop.shopLng != null

    /**
     * Why this shop cannot be ordered from right now, or null when it can.
     * Round-3: closed, no shop GPS, no customer location and out-of-range
     * all block ordering with a clear reason (no silent legacy bypass).
     */
    fun shopOrderBlockReason(shop: Shop): String? = when {
        // Demo shop: orderable from any location (store review), no GPS or
        // customer-location requirement — isOpen false ho tab bhi, taaki
        // Firestore flag drift se reviewer kabhi na ruke.
        shop.isDemoShop -> null
        !shop.isOpen -> if (hi()) "दुकान अभी बंद है — सामान देख सकते हैं, ऑर्डर नहीं होगा।" else "This shop is closed — you can browse, but cannot order."
        // Reviewer account: khuli asli dukaan se bhi kisi bhi jagah se
        // order — GPS/customer-location/8km gate is account par nahi.
        _isReviewer.value -> null
        !shopHasGps(shop) -> if (hi()) "इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता।" else "This shop has not set its location yet, so ordering is not possible right now."
        deliveryLocation.value == null -> if (hi()) "ऑर्डर के लिए अपनी location set करें — 'मेरी location' button दबाएँ।" else "Set your location to order — tap 'My location'."
        isShopOutOfRange(shop) -> {
            val distance = distanceToShop(shop) ?: 0.0
            if (hi()) "Govinto अभी आपके area में नहीं है — दुकान से ${"%.1f".format(distance)} km दूर है (limit ${effectiveRadiusKm(shop).toInt()} km)।"
            else "Govinto does not serve your area yet — ${"%.1f".format(distance)} km from this shop (limit ${effectiveRadiusKm(shop).toInt()} km)."
        }
        else -> null
    }

    /** Ask for login (checkout/orders/profile) without losing browsing/cart state. */
    fun requestLogin() { loginRequested.value = true }

    /** Back to browsing without logging in. */
    fun dismissLogin() { loginRequested.value = false }

    fun chooseLanguage(lang: String) = viewModelScope.launch { repository.saveUserSession(userSession.value.copy(selectedLanguage = lang)) }

    // Login ke do raaste: Google Sign-In (asli customers) aur
    // email/password (store reviewer ka permanent test account, jo
    // Firebase console se banta hai — app me open registration nahi hai).
    // Dono hi asal (non-anonymous) Firebase user dete hain, isliye order
    // dono se chalta hai.

    fun signInWithGoogle(context: Context) {
        if (authLoading.value) return
        authError.value = ""
        authLoading.value = true
        viewModelScope.launch {
            try {
                val result = GoogleAuthHelper(context).signIn()
                result.onSuccess { user ->
                    val name = user.displayName?.trim().orEmpty().ifBlank { "GoVinto User" }
                    val email = user.email.orEmpty()
                    val photo = user.photoUrl?.toString().orEmpty()
                    viewModelScope.launch {
                        // Different account on this phone: wipe the previous
                        // account's orders/chat before showing anything.
                        val previousUid = userSession.value.uid
                        if (previousUid.isNotBlank() && previousUid != user.uid) {
                            repository.clearAccountData()
                            clearAccountUiState()
                        }
                        repository.saveUserSession(
                            userSession.value.copy(
                                displayName = name, email = email, photoUrl = photo,
                                isLoggedIn = true, uid = user.uid
                            )
                        )
                        // Token save is caught inside (denied until round-3 rules redeploy).
                        CustomerFcm.refreshAndSaveToken()
                        refreshReviewerFlag(user.uid)
                        // Is account ki saved profile (local, warna cloud se)
                        // checkout me bhari mile — dobara na mangi jaye.
                        loadSavedProfile(user.uid)
                        // Guest who tapped checkout: login done, land back on
                        // checkout with the cart intact.
                        loginRequested.value = false
                        if (!cart.value.isEmpty && selectedShop.value != null) { _screen.value = "home"; checkoutOpen.value = true }
                        refreshShops()
                    }
                }.onFailure { e ->
                    authError.value = friendlyError(e, "Google लॉगिन नहीं हो सका — फिर कोशिश करें।", "Google sign-in failed — please retry.")
                }
            } finally {
                authLoading.value = false
            }
        }
    }

    /**
     * Email/password login — sirf sign-in, registration nahi. Reviewer
     * account Firebase console se banta hai (PHONEPE-REVIEWER-SETUP.md);
     * asli customers Google se hi aate hain. Login ke baad ka flow
     * (session, profile, checkout par wapas) Google wala hi hai.
     */
    fun signInWithEmail(email: String, password: String) {
        if (authLoading.value) return
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            authError.value = if (hi()) "Email और password दोनों लिखें।" else "Enter both email and password."
            return
        }
        authError.value = ""
        authLoading.value = true
        viewModelScope.launch {
            try {
                val result = FirebaseAuth.getInstance()
                    .signInWithEmailAndPassword(cleanEmail, password).await()
                val user = result.user
                    ?: throw IllegalStateException(
                        if (hi()) "लॉगिन नहीं हो सका — फिर कोशिश करें।" else "Sign-in failed — please retry."
                    )
                val previousUid = userSession.value.uid
                if (previousUid.isNotBlank() && previousUid != user.uid) {
                    repository.clearAccountData()
                    clearAccountUiState()
                }
                repository.saveUserSession(
                    userSession.value.copy(
                        displayName = user.displayName?.trim().orEmpty()
                            .ifBlank { cleanEmail.substringBefore('@').ifBlank { "GoVinto User" } },
                        email = user.email.orEmpty().ifBlank { cleanEmail },
                        photoUrl = user.photoUrl?.toString().orEmpty(),
                        isLoggedIn = true, uid = user.uid
                    )
                )
                CustomerFcm.refreshAndSaveToken()
                // Reviewer flag checkout khulne se pehle pakka padh lo,
                // warna pehla tap location gate par ruk sakta hai.
                refreshReviewerFlag(user.uid)
                loadSavedProfile(user.uid)
                loginRequested.value = false
                if (!cart.value.isEmpty && selectedShop.value != null) { _screen.value = "home"; checkoutOpen.value = true }
                refreshShops()
            } catch (e: Exception) {
                authError.value = when ((e as? FirebaseAuthException)?.errorCode) {
                    "ERROR_INVALID_EMAIL" ->
                        if (hi()) "Email सही नहीं लग रहा — फिर से लिखकर कोशिश करें।" else "That email looks invalid — check it and retry."
                    "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL" ->
                        if (hi()) "Email या password गलत है — फिर कोशिश करें।" else "Email or password is incorrect — please retry."
                    "ERROR_USER_DISABLED" ->
                        if (hi()) "यह account बंद है — GoVinto team से संपर्क करें।" else "This account is disabled — please contact the GoVinto team."
                    "ERROR_TOO_MANY_REQUESTS" ->
                        if (hi()) "बहुत बार कोशिश हो गई — थोड़ी देर बाद फिर कोशिश करें।" else "Too many attempts — please wait a while and retry."
                    "ERROR_NETWORK_REQUEST_FAILED" ->
                        if (hi()) "इंटरनेट से संपर्क नहीं हो सका — फिर कोशिश करें।" else "Could not reach the server — please retry."
                    else -> friendlyError(e, "Email लॉगिन नहीं हो सका — फिर कोशिश करें।", "Email sign-in failed — please retry.")
                }
            } finally {
                authLoading.value = false
            }
        }
    }

    /** Clears every per-account UI state (cart, checkout PII, chats, errors, location). */
    private fun clearAccountUiState() {
        stopChatListener()
        stopAllOrderWatchers()
        _screen.value = "home"
        _selectedShop.value = null
        checkoutOpen.value = false
        cart.value = Cart()
        pendingCartProduct.value = null
        checkoutName.value = ""
        checkoutPhone.value = ""
        checkoutAddress.value = ""
        orderError.value = ""
        orderSuccess.value = ""
        reorderLoadingOrderId.value = ""
        reorderMessage.value = ""
        cartMessage.value = ""
        syncError.value = ""
        chatError.value = ""
        conversations.value = emptyList()
        deliveryLocation.value = null
        serviceUnavailable.value = false
        _isReviewer.value = false
        // Saved profile/location is account ki thi — dusre account ko na dikhe.
        CustomerProfileStore.clear(getApplication<Application>().applicationContext)
        customerProfile.value = CustomerProfile()
        profileMessage.value = ""
        loginRequested.value = false
        _chatId.value = null
        _chatRoomId.value = null
    }

    fun signOut() = viewModelScope.launch {
        clearAccountUiState()
        // Clear this device's FCM token while still authenticated, so order
        // pushes for this account stop arriving here. Best-effort (timeout
        // inside); never blocks sign-out.
        CustomerFcm.clearToken()
        try { FirebaseAuth.getInstance().signOut() } catch (_: Exception) {}
        // Per-account Room data (orders/OTPs/chat) must not survive sign-out.
        runCatching { repository.clearAccountData() }
        // Keep the chosen language: signing out must not force language selection again.
        repository.saveUserSession(UserSession(selectedLanguage = userSession.value.selectedLanguage))
        // Logout ke baad bhi guest browsing chalti rahe.
        ensureGuestAuth()
        refreshShops()
    }

    fun setScreen(value: String) {
        _screen.value = value
        if (value != "home") {
            _selectedShop.value = null
            checkoutOpen.value = false
        }
        if (value != "messages") {
            _chatId.value = null
            _chatRoomId.value = null
            stopChatListener()
        }
        if (value == "messages") loadConversations()
        if (value == "orders") refreshMyOrders()
        // Order watchers keep running on other tabs: status/OTP/rider stay live.
    }

    // ---- Shops / catalogue ----

    fun openShop(shop: Shop) {
        // Loading pehle, dukaan baad me — pehle frame se hi skeleton
        // dikhe, khaali list ka galat sandesh ek pal bhi na aaye.
        shopProductsLoading.value = true
        shopProductsLoadedFor.value = null
        _selectedShop.value = shop
        reorderMessage.value = ""
        clearOrderMessages()
        viewModelScope.launch {
            try {
                repository.syncProductsFromCloud(shop.shopId)
            } catch (e: Exception) {
                syncError.value = friendlyError(e, "दुकान का सामान लोड नहीं हो सका — फिर कोशिश करें।", "Could not load this shop's items — please retry.")
            } finally {
                shopProductsLoading.value = false
                shopProductsLoadedFor.value = shop.shopId
            }
        }
    }

    fun closeShop() {
        _selectedShop.value = null
        checkoutOpen.value = false
    }

    // ---- Cart ----

    /** Why this product cannot be added/increased right now, or null when it can. */
    fun productBlockReason(product: ShopProduct, includeShopReason: Boolean = true): String? {
        val shop = _selectedShop.value
        if (includeShopReason && shop != null) shopOrderBlockReason(shop)?.let { return it }
        val inCart = cart.value.items.find { it.product.productId == product.productId }?.qty ?: 0
        return when {
            !product.available || product.stock <= 0 ->
                if (hi()) "यह सामान स्टॉक में नहीं है।" else "This item is out of stock."
            product.pricePaise <= 0 ->
                if (hi()) "इस सामान की कीमत set नहीं है।" else "This item's price is not set."
            inCart >= minOf(product.stock, MAX_QTY_PER_PRODUCT) ->
                if (product.stock <= MAX_QTY_PER_PRODUCT) {
                    if (hi()) "स्टॉक में सिर्फ़ ${product.stock} है।" else "Only ${product.stock} in stock."
                } else {
                    if (hi()) "एक सामान ज़्यादा से ज़्यादा $MAX_QTY_PER_PRODUCT ही ऑर्डर हो सकता है।"
                    else "At most $MAX_QTY_PER_PRODUCT of one item per order."
                }
            else -> null
        }
    }

    fun addToCart(product: ShopProduct, qty: Int = 1, weightGrams: Int = 0) {
        productBlockReason(product)?.let { cartMessage.value = it; return }
        cartMessage.value = ""
        val current = cart.value
        if (current.items.isNotEmpty() && current.shopId.isNotBlank() && current.shopId != product.shopId) {
            // MJ-4: never silently wipe the other shop's cart — ask first.
            pendingCartProduct.value = product
            pendingCartGrams = weightGrams
            return
        }
        cart.value = current.add(product, qty, weightGrams)
    }

    /** User confirmed: drop the old shop's cart and add the pending product. */
    fun confirmCartSwitch() {
        val product = pendingCartProduct.value ?: return
        pendingCartProduct.value = null
        if (!product.available || product.stock <= 0 || product.pricePaise <= 0) {
            pendingCartShop = null
            cartMessage.value = if (hi()) "यह सामान अभी उपलब्ध नहीं है।" else "This item is not available right now."
            return
        }
        // Search add: checkout needs the product's shop selected.
        pendingCartShop?.let { _selectedShop.value = it }
        pendingCartShop = null
        cart.value = Cart().add(product, 1, pendingCartGrams)
    }

    fun dismissCartSwitch() {
        pendingCartProduct.value = null
        pendingCartShop = null
    }

    /**
     * Add straight from item-search results. The product's shop becomes the
     * selected shop (checkout/fee all key off it) — but only once
     * the add actually happens: if the cart holds another shop's items, the
     * usual confirm dialog decides first.
     */
    fun addFromSearch(hit: ProductSearchHit, weightGrams: Int = 0) {
        val product = hit.product
        val shop = hit.shop
        shopOrderBlockReason(shop)?.let { cartMessage.value = it; return }
        if (!product.available || product.stock <= 0 || product.pricePaise <= 0) {
            cartMessage.value = if (hi()) "यह सामान अभी उपलब्ध नहीं है।" else "This item is not available right now."
            return
        }
        cartMessage.value = ""
        val current = cart.value
        if (current.items.isNotEmpty() && current.shopId.isNotBlank() && current.shopId != product.shopId) {
            pendingCartProduct.value = product
            pendingCartGrams = weightGrams
            pendingCartShop = shop
            return
        }
        _selectedShop.value = shop
        cart.value = current.add(product, 1, weightGrams)
        rememberSearch(shopSearch.value)
    }

    /** Why a search result cannot be added right now, or null when it can. */
    fun searchBlockReason(hit: ProductSearchHit): String? {
        shopOrderBlockReason(hit.shop)?.let { return it }
        val product = hit.product
        val inCart = cart.value.items.find { it.product.productId == product.productId }?.qty ?: 0
        return when {
            !product.available || product.stock <= 0 ->
                if (hi()) "स्टॉक में नहीं" else "Out of stock"
            product.pricePaise <= 0 ->
                if (hi()) "कीमत set नहीं" else "Price not set"
            inCart >= minOf(product.stock, MAX_QTY_PER_PRODUCT) ->
                if (hi()) "और नहीं जोड़ सकते" else "Cannot add more"
            else -> null
        }
    }

    fun setCartQty(productId: String, qty: Int, weightGrams: Int = 0) {
        val currentQty = cart.value.items.find { it.product.productId == productId && it.weightGrams == weightGrams }?.qty ?: 0
        // Increasing is blocked with a reason when the shop/product became
        // unorderable; decreasing/removing always works.
        if (qty > currentQty) {
            val product = shopProducts.value.find { it.productId == productId }
                ?: cart.value.items.find { it.product.productId == productId }?.product
            if (product != null) {
                productBlockReason(product)?.let { cartMessage.value = it; return }
            }
        }
        cartMessage.value = ""
        val product = shopProducts.value.find { it.productId == productId }
        val unitsPerPack = if (weightGrams > 0) weightGrams / 250 else 1
        val cap = if (product != null && product.stock > 0) {
            minOf(product.stock / unitsPerPack, MAX_QTY_PER_PRODUCT)
        } else MAX_QTY_PER_PRODUCT
        if (qty > cap) {
            cartMessage.value = if (hi()) {
                "एक सामान ज़्यादा से ज़्यादा $cap ही ऑर्डर हो सकता है।"
            } else "At most $cap of one item per order."
        }
        cart.value = cart.value.setQty(productId, minOf(qty, cap), weightGrams)
    }

    fun removeFromCart(productId: String) {
        cart.value = cart.value.remove(productId)
    }

    fun clearCart() {
        cart.value = Cart()
    }

    /**
     * “Dobara mangao”: purane order ka saaman aaj ke fresh catalogue se
     * cart me bharta hai. Stock/price dobara check hota hai; jo saaman ab
     * nahi milta wo chhod diya jata hai aur saaf bataya jata hai. Dusri
     * dukaan ka cart bina [replaceCart] confirmation ke kabhi nahi hatta.
     */
    fun reorder(order: CustomerOrder, replaceCart: Boolean = false) {
        if (reorderLoadingOrderId.value.isNotBlank()) return
        clearOrderMessages()
        reorderMessage.value = ""
        reorderLoadingOrderId.value = order.orderId
        viewModelScope.launch {
            try {
                if (shops.value.none { it.shopId == order.shopId }) {
                    runCatching { repository.syncShopsFromCloud() }
                }
                val shop = shops.value.find { it.shopId == order.shopId }
                if (shop == null) {
                    orderError.value = if (hi()) "यह दुकान अब सूची में नहीं है, इसलिए दोबारा ऑर्डर नहीं हो सकता।"
                    else "This shop is no longer listed, so this order cannot be repeated."
                    return@launch
                }
                val blockReason = when {
                    !shop.isDemoShop && !shop.isApproved ->
                        if (hi()) "यह दुकान अभी ऑर्डर के लिए उपलब्ध नहीं है।" else "This shop is not available for ordering right now."
                    !shop.isDemoShop && !shop.isOpen ->
                        if (hi()) "दुकान अभी बंद है — खुलने पर दोबारा मँगाएँ।" else "This shop is closed — reorder when it opens."
                    !shop.isDemoShop && !_isReviewer.value && !shopHasGps(shop) ->
                        if (hi()) "इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता।"
                        else "This shop has not set its location yet, so ordering is not possible right now."
                    isShopOutOfRange(shop) -> shopOrderBlockReason(shop)
                    else -> null
                }
                if (blockReason != null) {
                    orderError.value = blockReason
                    return@launch
                }
                if (!cart.value.isEmpty && cart.value.shopId.isNotBlank() &&
                    cart.value.shopId != order.shopId && !replaceCart
                ) {
                    orderError.value = if (hi()) "कार्ट में दूसरी दुकान का सामान है — पहले उसे हटाएँ या बदलने की पुष्टि करें।"
                    else "Your cart has items from another shop — clear it or confirm replacing it first."
                    return@launch
                }
                // Fresh catalogue first; offline par Room cache se kaam chalega.
                runCatching { repository.syncProductsFromCloud(shop.shopId, force = true) }
                val catalogue = repository.productsForShopOnce(shop.shopId)
                if (catalogue.isEmpty()) {
                    orderError.value = if (hi()) "दुकान का सामान अभी लोड नहीं हो सका — फिर कोशिश करें।"
                    else "This shop's items could not be loaded — please retry."
                    return@launch
                }
                val byId = catalogue.associateBy { it.productId }
                val wanted = linkedMapOf<String, Int>()
                order.items.forEach { item ->
                    val key = item.productId.ifBlank { "name:${item.nameEn}|${item.nameHi}" }
                    wanted[key] = (wanted[key] ?: 0) + item.qty.coerceAtLeast(0)
                }

                var nextCart = if (cart.value.shopId == order.shopId) cart.value else Cart()
                var addedKinds = 0
                var skippedKinds = 0
                var reducedKinds = 0
                var priceChanged = false
                order.items.distinctBy {
                    it.productId.ifBlank { "name:${it.nameEn}|${it.nameHi}" }
                }.forEach { oldItem ->
                    val key = oldItem.productId.ifBlank { "name:${oldItem.nameEn}|${oldItem.nameHi}" }
                    val qtyWanted = wanted[key] ?: 0
                    val product = byId[oldItem.productId] ?: catalogue.find {
                        (oldItem.nameEn.isNotBlank() && it.nameEn.equals(oldItem.nameEn, true)) ||
                            (oldItem.nameHi.isNotBlank() && it.nameHi.equals(oldItem.nameHi, true))
                    }
                    if (qtyWanted <= 0 || product == null || !product.available ||
                        product.stock <= 0 || product.pricePaise <= 0
                    ) {
                        skippedKinds++
                        return@forEach
                    }
                    val alreadyInCart = nextCart.items.find { it.product.productId == product.productId }?.qty ?: 0
                    val cap = minOf(product.stock, MAX_QTY_PER_PRODUCT)
                    val qtyToAdd = minOf(qtyWanted, (cap - alreadyInCart).coerceAtLeast(0))
                    if (qtyToAdd <= 0) {
                        skippedKinds++
                        return@forEach
                    }
                    if (qtyToAdd < qtyWanted) reducedKinds++
                    if (product.pricePaise != oldItem.pricePaise) priceChanged = true
                    nextCart = nextCart.add(product, qtyToAdd)
                    addedKinds++
                }

                if (addedKinds == 0) {
                    orderError.value = if (hi()) "इस ऑर्डर का कोई सामान अभी उपलब्ध नहीं है।"
                    else "None of the items from this order are available right now."
                    return@launch
                }

                cart.value = nextCart
                cartMessage.value = ""
                _selectedShop.value = shop
                checkoutOpen.value = false
                _screen.value = "home"
                reorderMessage.value = buildString {
                    append(
                        if (hi()) "✓ पुराने ऑर्डर का सामान कार्ट में डाल दिया है।"
                        else "✓ Items from your old order are in the cart."
                    )
                    if (skippedKinds > 0) append(
                        if (hi()) " $skippedKinds सामान अब उपलब्ध नहीं है, इसलिए नहीं जोड़ा।"
                        else " $skippedKinds item(s) are no longer available and were skipped."
                    )
                    if (reducedKinds > 0) append(
                        if (hi()) " कुछ सामान की quantity stock के हिसाब से कम रखी है।"
                        else " Some quantities were reduced to match stock."
                    )
                    if (priceChanged) append(
                        if (hi()) " कुछ कीमतें बदल गई हैं — कार्ट में नई कीमत दिखेगी।"
                        else " Some prices have changed — the cart shows the new prices."
                    )
                }
            } catch (e: Exception) {
                orderError.value = friendlyError(
                    e,
                    "दोबारा ऑर्डर का सामान नहीं जुड़ सका — फिर कोशिश करें।",
                    "Could not add this order's items again — please retry."
                )
            } finally {
                reorderLoadingOrderId.value = ""
            }
        }
    }

    /** Cart jis dukaan ka hai wahi dukaan — selectedShop se alag ho sakti hai. */
    fun cartShop(): Shop? = shops.value.find { it.shopId == cart.value.shopId }

    fun openCheckout() {
        if (cart.value.isEmpty) return
        // Guest browsing ends here: ordering needs a logged-in account (Google or email).
        if (!userSession.value.isLoggedIn) { requestLogin(); return }
        // Checkout hamesha CART wali dukaan ka khulega. Pehle selectedShop
        // use hota tha: Electro ka cart lekar Demo dukaan kholne par
        // checkout "GoVinto Demo Store" ke naam se Electro ke saaman ke
        // saath khul gaya tha (wasmdroid test 2026-12-19).
        val shop = cartShop() ?: _selectedShop.value?.takeIf { it.shopId == cart.value.shopId }
        if (shop == null) {
            cartMessage.value = if (hi()) "कार्ट वाली दुकान अब नहीं मिली — कार्ट खाली करके फिर सामान चुनें।"
                else "The cart's shop is no longer available — clear the cart and pick items again."
            return
        }
        _selectedShop.value = shop
        shopOrderBlockReason(shop)?.let { cartMessage.value = it; return }
        // Re-validate the cart against the freshest catalogue: stock/price/
        // availability may have changed since items were added. Search adds
        // may not have the shop catalogue in shopProducts yet, so fall back
        // to the all-products cache for this shop.
        val freshById = (shopProducts.value.ifEmpty {
            allProducts.value.filter { it.shopId == cart.value.shopId }
        }).associateBy { it.productId }
        var changed = false
        val revalidated = cart.value.items.mapNotNull { item ->
            val fresh = freshById[item.product.productId] ?: return@mapNotNull item
            if (!fresh.available || fresh.stock <= 0 || fresh.pricePaise <= 0) {
                changed = true
                null
            } else {
                val cappedQty = minOf(item.qty, fresh.stock, MAX_QTY_PER_PRODUCT)
                if (cappedQty != item.qty || fresh.pricePaise != item.product.pricePaise) changed = true
                item.copy(product = fresh, qty = cappedQty)
            }
        }
        cart.value = cart.value.copy(items = revalidated)
        if (revalidated.isEmpty()) {
            cartMessage.value = if (hi()) "कार्ट का सामान अब उपलब्ध नहीं है।" else "The items in your cart are no longer available."
            return
        }
        if (changed) {
            cartMessage.value = if (hi()) "कुछ सामान की कीमत/स्टॉक बदल गया है — कार्ट अपडेट कर दिया गया है।"
            else "Some prices/stock changed — your cart has been updated."
        } else {
            cartMessage.value = ""
        }
        // Naam/mobile/pata saved profile se bhara mile — baar-baar na
        // manga jaye. Customer badal sakta hai; badla hua order ke baad
        // profile me update ho jata hai.
        prefillCheckoutFromProfile()
        orderError.value = ""
        checkoutOpen.value = true
    }

    fun closeCheckout() {
        checkoutOpen.value = false
    }

    fun placeOrder() {
        if (placingOrder.value) return
        orderError.value = ""
        orderSuccess.value = ""
        if (!userSession.value.isLoggedIn) { requestLogin(); return }
        val shop = selectedShop.value
        val currentCart = cart.value
        if (shop == null || currentCart.isEmpty) {
            orderError.value = if (hi()) "कार्ट खाली है। पहले सामान चुनें।" else "Cart is empty. Pick items first."
            return
        }
        if (shop.shopId != currentCart.shopId) {
            // Checkout galat dukaan ke naam se kabhi na khule.
            orderError.value = if (hi()) "कार्ट किसी दूसरी दुकान का है — कार्ट वाली दुकान से ही ऑर्डर होगा।"
                else "This cart belongs to another shop — order from that shop instead."
            return
        }
        val name = checkoutName.value.trim()
        val address = checkoutAddress.value.trim()
        if (name.length < 2) { orderError.value = if (hi()) "कृपया सही नाम लिखें।" else "Please enter your correct name."; return }
        // Rohit ka niyam: sahi mobile bina order nahi. Button band hona
        // hi kaafi nahi — yahan dobara pakka check hai. Sirf reviewer
        // account / demo dukaan par 6-9 wala niyam hata hai (reviewer ke
        // paas Indian mobile na ho sakta hai); 10 ank phir bhi lazmi
        // hain kyunki firestore.rules order me 10-digit phone maangta hai.
        val relaxedPhone = _isReviewer.value || shop.isDemoShop
        val phone = if (relaxedPhone) {
            PhoneValidation.normalizeRelaxed(checkoutPhone.value)
        } else {
            PhoneValidation.normalize(checkoutPhone.value)
        }
        if (phone == null) {
            orderError.value = if (relaxedPhone) {
                if (hi()) "ऑर्डर के लिए 10 अंकों का मोबाइल नंबर लिखें।" else "Enter a 10-digit mobile number to order."
            } else {
                if (hi()) "ऑर्डर के लिए सही मोबाइल नंबर ज़रूरी है (6-9 से शुरू होने वाला 10 अंकों का नंबर लिखें)।" else "A valid mobile number is required to order (10 digits starting with 6-9)."
            }
            return
        }
        checkoutPhone.value = phone
        if (address.length < 10) { orderError.value = if (hi()) "कृपया पूरा पता लिखें (कम से कम 10 अक्षर)।" else "Please write your full address (at least 10 characters)."; return }
        // Re-validate cart impossibility at checkout (shop may have closed,
        // stock/price may have changed since the cart was built).
        shopOrderBlockReason(shop)?.let { orderError.value = it; return }
        val freshById = shopProducts.value.associateBy { it.productId }
        for (item in currentCart.items) {
            if (item.qty !in 1..MAX_QTY_PER_PRODUCT) {
                orderError.value = if (hi()) "एक सामान ज़्यादा से ज़्यादा $MAX_QTY_PER_PRODUCT ही ऑर्डर हो सकता है।" else "At most $MAX_QTY_PER_PRODUCT of one item per order."
                return
            }
            val fresh = freshById[item.product.productId]
            if (fresh != null && (!fresh.available || fresh.stock < item.qty || fresh.pricePaise <= 0)) {
                orderError.value = if (hi()) "कुछ सामान का स्टॉक/कीमत बदल गया है — कार्ट फिर से देखें।"
                else "Stock/price of some items changed — please review your cart."
                return
            }
        }
        val location = deliveryLocation.value
        if (location == null && !shop.isDemoShop && !_isReviewer.value) {
            orderError.value = if (hi()) "Delivery के लिए अपनी current location share करें — location के बिना ऑर्डर नहीं होगा। ऊपर 'मेरी location' button दबाएँ।" else "Share your current location for delivery — ordering needs it. Tap 'My location' above."
            return
        }
        // Current/live location only: a stale fix would send the rider to
        // the wrong place on Maps. Demo shop and the reviewer account are
        // exempt (store review).
        if (!shop.isDemoShop && !_isReviewer.value && location != null && !location.isFresh()) {
            orderError.value = if (hi()) "आपकी location पुरानी है — 'बदलें / Refresh' दबाकर current location फिर से share करें, तभी ऑर्डर होगा।" else "Your location is old — tap 'Change / Refresh' to share your current location, then order."
            return
        }
        val distance = orderDistanceKm(shop)
        if (distance == null) {
            orderError.value = if (hi()) "इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता।" else "This shop has not set its location yet, so ordering is not possible right now."
            return
        }
        if (!shop.isDemoShop && !_isReviewer.value && distance > effectiveRadiusKm(shop)) {
            serviceUnavailable.value = true
            orderError.value = if (hi()) "Govinto अभी आपके area में नहीं है — दुकान से ${"%.1f".format(distance)} km दूर है (limit ${effectiveRadiusKm(shop).toInt()} km)।"
                else "GoVinto is not in your area yet — the shop is ${"%.1f".format(distance)} km away (limit ${effectiveRadiusKm(shop).toInt()} km)."
            return
        }
        // Minimum order nahi hai — chhota order bhi chalega.

        placingOrder.value = true
        viewModelScope.launch {
            try {
                val order = repository.placeOrder(
                    cart = currentCart,
                    shop = shop,
                    customerName = name,
                    customerPhone = phone,
                    customerAddress = address,
                    paymentMethod = paymentMethod.value,
                    customerLat = location?.lat,
                    customerLng = location?.lng,
                    customerLocationAccuracyMeters = location?.accuracyMeters,
                    customerLocationCapturedAt = location?.fixTimeMs ?: 0L,
                    clientOrderId = clientOrderId.idFor(
                        ClientOrderIdHolder.fingerprint(currentCart, phone)
                    )
                )
                clientOrderId.clear()
                // Checkout me badla hua naam/mobile/pata profile me update
                // kar do, taaki agle order par wahi bhara mile.
                val updatedProfile = CustomerProfile(
                    name = name, phone = phone, address = address,
                    uid = userSession.value.uid
                )
                CustomerProfileStore.save(
                    getApplication<Application>().applicationContext, updatedProfile
                )
                customerProfile.value = updatedProfile
                cart.value = Cart()
                checkoutOpen.value = false
                _selectedShop.value = null
                // Order ID banner aur order card dono me ek jaisi (8 akshar).
                orderSuccess.value = if (hi()) "ऑर्डर मिल गया! ऑर्डर #${order.orderId.take(8)} — दुकान के स्वीकार करते ही स्टेटस यहाँ दिखेगा।" else "Order placed! Order #${order.orderId.take(8)} — status will show here once the shop accepts."
                // Upar green popup + halki dhun; status detector me seed
                // kar do taaki accept wala badlav pakda jaye aur PLACED
                // ka dohra popup na aaye.
                orderStatusDetector.seed(order.orderId, order.statusEnum)
                showOrderPopup(order)
                _screen.value = "orders"
                refreshMyOrders(force = true)
            } catch (e: Exception) {
                orderError.value = friendlyError(e, "ऑर्डर नहीं हो सका — फिर कोशिश करें।", "Order could not be placed — please retry.")
            } finally {
                placingOrder.value = false
            }
        }
    }

    // ---- My orders ----

    /** [force] = manual refresh / just-placed order: ignore the orders TTL. */
    fun refreshMyOrders(force: Boolean = false) = viewModelScope.launch {
        try {
            repository.syncMyOrdersFromCloud(force)
            syncError.value = ""
        } catch (e: Exception) {
            syncError.value = friendlyError(e, "ऑर्डर अपडेट नहीं हो सके — पुरानी सूची दिख रही है, फिर कोशिश करें।", "Orders could not update — showing the last list, please retry.")
        }
    }

    /**
     * Live listeners for every non-terminal order (M-4): status, OTPs and
     * riderName land in Room as the vendor/rider write them, so the Orders
     * card is never stale. Terminal/removed orders stop being watched.
     */
    private fun syncOrderWatchers(orders: List<CustomerOrder>) {
        val activeIds = orders.filter { !it.statusEnum.isTerminal }.map { it.orderId }.toSet()
        (orderWatcherJobs.keys - activeIds).forEach { orderId ->
            orderWatcherJobs.remove(orderId)?.cancel()
        }
        activeIds.forEach { orderId ->
            if (orderId !in orderWatcherJobs) {
                orderWatcherJobs[orderId] = viewModelScope.launch {
                    try {
                        repository.orderUpdatesFlow(orderId).collect { }
                    } catch (_: Exception) {
                        // Live updates are a bonus; the list still refreshes on open.
                    }
                }
            }
        }
    }

    /** Listens live to one order (kept for explicit callers; syncOrderWatchers is the main path). */
    fun watchOrder(order: CustomerOrder) {
        if (order.orderId in orderWatcherJobs) return
        orderWatcherJobs[order.orderId] = viewModelScope.launch {
            try {
                repository.orderUpdatesFlow(order.orderId).collect { }
            } catch (_: Exception) {
            }
        }
    }

    private fun stopAllOrderWatchers() {
        orderWatcherJobs.values.forEach { it.cancel() }
        orderWatcherJobs.clear()
    }

    fun cancelOrder(order: CustomerOrder) = viewModelScope.launch {
        try {
            repository.cancelOrder(order)
            orderSuccess.value = if (hi()) "ऑर्डर रद्द कर दिया गया।" else "Order cancelled."
        } catch (e: Exception) {
            orderError.value = friendlyError(e, "ऑर्डर रद्द नहीं हो सका — फिर कोशिश करें।", "Order could not be cancelled — please retry.")
        }
    }

    // ---- Chat (kept for existing conversations; old listings data is untouched) ----

    fun openChat(listing: Listing) {
        clearChatError()
        if (listing.cloudId.isBlank()) {
            chatError.value = "इस लिस्टिंग के लिए चैट उपलब्ध नहीं है।"
            return
        }
        viewModelScope.launch {
            try {
                val roomId = repository.openChatRoom(listing)
                startChat(listing, roomId)
            } catch (e: Exception) {
                chatError.value = friendlyError(e, "चैट नहीं खुल सकी — फिर कोशिश करें।", "Chat could not be opened — please retry.")
            }
        }
    }

    /** Opens a conversation from the Messages tab (the listing may need a sync first). */
    fun openConversation(conversation: ChatConversation) {
        clearChatError()
        viewModelScope.launch {
            try {
                repository.syncListingsFromCloud()
                val listing = repository.getListingByCloudId(conversation.listingCloudId)
                if (listing == null) {
                    chatError.value = "यह लिस्टिंग अब उपलब्ध नहीं है।"
                } else {
                    startChat(listing, conversation.roomId)
                }
            } catch (e: Exception) {
                chatError.value = friendlyError(e, "चैट नहीं खुल सकी — फिर कोशिश करें।", "Chat could not be opened — please retry.")
            }
        }
    }

    private fun startChat(listing: Listing, roomId: String) {
        stopChatListener()
        _chatId.value = listing.id
        _chatRoomId.value = roomId
        _screen.value = "messages"
        chatListenerJob = viewModelScope.launch {
            try {
                // Activate the flow: its onEach in the repository caches
                // each batch in Room, and the UI reads messages from Room.
                repository.chatMessagesFlow(roomId, listing).collect { }
            } catch (e: Exception) {
                chatError.value = friendlyError(e, "संदेश अपडेट नहीं हो सके — फिर कोशिश करें।", "Messages could not update — please retry.")
            }
        }
    }

    private fun stopChatListener() {
        chatListenerJob?.cancel()
        chatListenerJob = null
    }

    fun closeChat() {
        stopChatListener()
        _chatId.value = null
        _chatRoomId.value = null
    }

    fun loadConversations() = viewModelScope.launch {
        try {
            val rooms = repository.listChatRooms()
            conversations.value = rooms.map { room ->
                val listing = repository.getListingByCloudId(room.listingCloudId)
                ChatConversation(
                    roomId = room.roomId,
                    listingCloudId = room.listingCloudId,
                    listing = listing,
                    titleEn = listing?.titleEn ?: room.listingTitleEn,
                    titleHi = listing?.titleHi ?: room.listingTitleHi
                )
            }
        } catch (e: Exception) {
            chatError.value = friendlyError(e, "चैट सूची लोड नहीं हो सकी — फिर कोशिश करें।", "Chat list could not load — please retry.")
        }
    }

    fun sendMessage(text: String) {
        val listing = chatListing.value ?: return
        val roomId = _chatRoomId.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            try {
                repository.sendChatMessage(roomId, listing, text)
            } catch (e: Exception) {
                chatError.value = friendlyError(e, "संदेश नहीं भेजा जा सका — फिर कोशिश करें।", "Message could not be sent — please retry.")
            }
        }
    }
}

class ReadyMarketplaceViewModelFactory(private val application: Application, private val repository: GoVintoRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ReadyMarketplaceViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST") return ReadyMarketplaceViewModel(application, repository) as T
        }
        error("Unknown ViewModel class")
    }
}
