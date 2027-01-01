package com.aistudio.govinto.vendor.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.govinto.vendor.data.OrderLogic
import com.aistudio.govinto.vendor.data.OrderStatus
import com.aistudio.govinto.vendor.data.Shop
import com.aistudio.govinto.vendor.data.ShopLocationHelper
import com.aistudio.govinto.vendor.data.ShopProduct
import com.aistudio.govinto.vendor.data.UserSession
import com.aistudio.govinto.vendor.data.VendorAppDatabase
import com.aistudio.govinto.vendor.data.VendorOrder
import com.aistudio.govinto.vendor.data.VendorRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

enum class VendorScreen { LOGIN, SHOP, ORDERS, ORDER_DETAIL, PRODUCTS, PRODUCT_EDIT }

class VendorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = VendorRepository(VendorAppDatabase.getDatabase(application).vendorDao())
    private val auth = FirebaseAuth.getInstance()
    private val authHelper = GoogleAuthHelper(application)

    private val _lang = MutableStateFlow("hi")
    val lang: StateFlow<String> = _lang.asStateFlow()

    private val _user = MutableStateFlow<FirebaseUser?>(auth.currentUser)
    val user: StateFlow<FirebaseUser?> = _user.asStateFlow()

    private val _screen = MutableStateFlow(VendorScreen.LOGIN)
    val screen: StateFlow<VendorScreen> = _screen.asStateFlow()

    private val _shop = MutableStateFlow<Shop?>(null)
    val shop: StateFlow<Shop?> = _shop.asStateFlow()

    private val _products = MutableStateFlow<List<ShopProduct>>(emptyList())
    val products: StateFlow<List<ShopProduct>> = _products.asStateFlow()

    private val _orders = MutableStateFlow<List<VendorOrder>>(emptyList())
    val orders: StateFlow<List<VendorOrder>> = _orders.asStateFlow()

    /** Count of NEW orders — shown as a badge on the Orders tab. */
    val newOrderCount: StateFlow<Int> = orders.map { list ->
        list.count { it.orderStatus == OrderStatus.PLACED }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    /** True briefly when a NEW order arrives while the app is already open. */
    private val _newOrderArrived = MutableStateFlow(false)
    val newOrderArrived: StateFlow<Boolean> = _newOrderArrived.asStateFlow()

    /** Upar se slide hone wala popup (naya order / cancel). Null = koi popup nahi. */
    private val _orderPopup = MutableStateFlow<OrderPopupEvent?>(null)
    val orderPopup: StateFlow<OrderPopupEvent?> = _orderPopup.asStateFlow()

    private val _selectedOrder = MutableStateFlow<VendorOrder?>(null)
    val selectedOrder: StateFlow<VendorOrder?> = _selectedOrder.asStateFlow()

    private val _editingProduct = MutableStateFlow<ShopProduct?>(null)
    val editingProduct: StateFlow<ShopProduct?> = _editingProduct.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** User-facing sync failure (listener error) with a Retry action. */
    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** True while an open/closed toggle write is in flight. */
    private val _shopToggleBusy = MutableStateFlow(false)
    val shopToggleBusy: StateFlow<Boolean> = _shopToggleBusy.asStateFlow()

    /**
     * Popup detection ka baseline: orderId -> last dekha status.
     * Null = pehla load abhi baki hai; pehli list sirf baseline banti hai,
     * us par koi popup nahi (app khulte hi purane orders par popup na aaye).
     */
    private var knownOrderStatuses: Map<String, OrderStatus>? = null
    /** Jin orders par popup ho chuka (kind:id) — ek order par dobara nahi. */
    private val popupShownKeys = mutableSetOf<String>()
    /** Dukaan-daar ne khud cancel kiye orders — un par cancel popup nahi. */
    private val selfCancelledIds = mutableSetOf<String>()
    /** Ek popup dikh raha ho to baaki line me (zyada se zyada 5). */
    private val orderPopupQueue = ArrayDeque<OrderPopupEvent>()
    private var orderPopupSeq = 0L
    private var syncStarted = false
    private var currentUid: String? = null
    /** The exact token last confirmed saved; a rotated token differs and re-saves. */
    private var fcmTokenSavedFor: String? = null
    private var fcmTokenInFlight = false
    private var ordersJob: Job? = null
    private var productsJob: Job? = null
    private var shopJob: Job? = null
    private var pendingNotificationOrderId: String? = null
    /** Cancelled orders already reconciled (or attempted) this session. */
    private val restockAttemptedIds = mutableSetOf<String>()
    /** Shops jinka area is session me GPS se refresh try ho chuka. */
    private val areaRefreshAttempted = mutableSetOf<String>()
    private val restockMutex = Mutex()

    init {
        viewModelScope.launch {
            repository.userSession.firstOrNull()?.let { session ->
                if (session.selectedLanguage.isNotBlank()) _lang.value = session.selectedLanguage
            }
        }
        auth.addAuthStateListener { firebaseAuth ->
            val newUser = firebaseAuth.currentUser
            _user.value = newUser
            when {
                newUser == null -> {
                    currentUid = null
                    resetSessionState()
                    _screen.value = VendorScreen.LOGIN
                }
                newUser.uid != currentUid -> {
                    // Fresh login or account switch in the same process:
                    // drop every trace of the previous session first, so
                    // listeners/FCM/state restart cleanly for this user.
                    resetSessionState()
                    currentUid = newUser.uid
                    viewModelScope.launch { startShopSync() }
                }
            }
        }
        auth.currentUser?.let {
            currentUid = it.uid
            viewModelScope.launch { startShopSync() }
        }
    }

    /**
     * Cancels AND nulls every listener job and clears per-session state.
     * (Nulling matters: a cancelled-but-non-null job used to pass the
     * start guard, so re-login in the same process never restarted the
     * products/orders listeners.)
     */
    private fun resetSessionState() {
        ordersJob?.cancel(); ordersJob = null
        productsJob?.cancel(); productsJob = null
        shopJob?.cancel(); shopJob = null
        syncStarted = false
        fcmTokenSavedFor = null
        fcmTokenInFlight = false
        knownOrderStatuses = null
        popupShownKeys.clear()
        selfCancelledIds.clear()
        orderPopupQueue.clear()
        _orderPopup.value = null
        restockAttemptedIds.clear()
        areaRefreshAttempted.clear()
        pendingNotificationOrderId = null
        _shop.value = null
        _orders.value = emptyList()
        _products.value = emptyList()
        _selectedOrder.value = null
        _editingProduct.value = null
        _newOrderArrived.value = false
        _syncError.value = null
        _busy.value = false
    }

    /** Loads the shop, then starts the live listeners for shop/products/orders. */
    private suspend fun startShopSync() {
        if (syncStarted) return
        syncStarted = true
        val loaded = runCatching { repository.loadMyShop() }
            .onFailure {
                Log.w(TAG, "Shop load failed", it)
                _syncError.value = VendorStrings.s("syncError", _lang.value)
            }
            .getOrNull()
        // A failed first load must not look like "no shop yet" (the
        // vendor could re-register and split their identity) — the
        // sync-error banner with Retry covers that case.
        if (_shop.value == null) _shop.value = loaded
        if (_screen.value == VendorScreen.LOGIN) {
            _screen.value = if (loaded == null) VendorScreen.SHOP else VendorScreen.ORDERS
        }
        if (shopJob == null) {
            shopJob = viewModelScope.launch {
                repository.myShopFlow()
                    .catch { error ->
                        Log.w(TAG, "Shop listener failed", error)
                        _syncError.value = VendorStrings.s("syncError", _lang.value)
                    }
                    .collect { shop ->
                        runCatching {
                            if (shop != null) {
                                _shop.value = shop
                                refreshAreaFromGps(shop)
                                _syncError.value = null
                                startProductsAndOrders(shop.cloudId)
                                refreshFcmToken()
                            }
                        }.onFailure { Log.w(TAG, "Shop update handling failed", it) }
                    }
            }
        }
        loaded?.let { startProductsAndOrders(it.cloudId); refreshFcmToken() }
    }

    /** Retry after a listener failure: restart every listener cleanly. */
    fun retrySync() {
        if (auth.currentUser == null) return
        _syncError.value = null
        ordersJob?.cancel(); ordersJob = null
        productsJob?.cancel(); productsJob = null
        shopJob?.cancel(); shopJob = null
        syncStarted = false
        // Dobara connect par pehli list phir baseline banegi (purane par popup nahi);
        // popupShownKeys rehta hai taaki dikh chuka popup dobara na aaye.
        knownOrderStatuses = null
        viewModelScope.launch { startShopSync() }
    }

    /**
     * Sends this device's FCM token to the shop document so the poller
     * can target this device when a new order arrives. Remembered ONLY
     * on a confirmed save, and by exact token value — a failure (or a
     * not-yet-registered shop) retries on the next shop update, and a
     * rotated token (onNewToken) differs from the remembered one, so it
     * is re-saved here even if onNewToken's own save failed.
     */
    private fun refreshFcmToken() {
        if (fcmTokenInFlight) return
        fcmTokenInFlight = true
        viewModelScope.launch {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token != fcmTokenSavedFor && repository.saveFcmToken(token)) {
                    fcmTokenSavedFor = token
                }
            }.onFailure { Log.w(TAG, "FCM token save failed; will retry", it) }
            fcmTokenInFlight = false
        }
    }

    private fun startProductsAndOrders(shopId: String) {
        if (productsJob == null) {
            productsJob = viewModelScope.launch {
                repository.productsFlow(shopId)
                    .catch { error ->
                        Log.w(TAG, "Products listener failed", error)
                        _syncError.value = VendorStrings.s("syncError", _lang.value)
                        // Fall back to the Room mirror instead of a blank list.
                        if (_products.value.isEmpty()) {
                            _products.value = repository.cachedProductsSnapshot(shopId)
                        }
                    }
                    .collect { list ->
                        runCatching { _products.value = list }
                            .onFailure { Log.w(TAG, "Products update handling failed", it) }
                    }
            }
        }
        if (ordersJob == null) {
            ordersJob = viewModelScope.launch {
                repository.ordersFlow(shopId)
                    .catch { error ->
                        Log.w(TAG, "Orders listener failed", error)
                        _syncError.value = VendorStrings.s("syncError", _lang.value)
                        if (_orders.value.isEmpty()) {
                            _orders.value = repository.cachedOrdersSnapshot(shopId)
                        }
                    }
                    .collect { list ->
                        runCatching {
                            detectOrderPopups(list)
                            _orders.value = list
                            // Keep the open detail screen in sync with live updates.
                            _selectedOrder.value?.let { selected ->
                                _selectedOrder.value = list.firstOrNull { it.cloudId == selected.cloudId }
                            }
                            // Notification tap: open that order once it loads.
                            pendingNotificationOrderId?.let { pendingId ->
                                list.firstOrNull { it.cloudId == pendingId }?.let { order ->
                                    pendingNotificationOrderId = null
                                    openOrderDetail(order)
                                }
                            }
                            reconcileCancelledOrders(list)
                        }.onFailure { Log.w(TAG, "Orders update handling failed", it) }
                    }
            }
        }
    }

    /**
     * CR-2: a CANCELLED order without a stockRestoredAt marker gets its
     * stock put back (customer cancels cannot restock themselves).
     * Attempted once per order per session; a denial (expected until
     * the round-3 rules are redeployed) is logged, never shown, and
     * retried on the next launch.
     */
    private fun reconcileCancelledOrders(list: List<VendorOrder>) {
        val candidates = list.filter {
            it.orderStatus == OrderStatus.CANCELLED &&
                it.stockRestoredAt == 0L &&
                it.cloudId !in restockAttemptedIds
        }
        if (candidates.isEmpty()) return
        candidates.forEach { restockAttemptedIds.add(it.cloudId) }
        viewModelScope.launch {
            restockMutex.withLock {
                for (order in candidates) {
                    runCatching { repository.reconcileCancelledOrder(order) }
                        .onFailure {
                            Log.w(
                                TAG,
                                "Restock reconcile failed for ${order.cloudId} " +
                                    "(expected until round-3 rules redeploy); " +
                                    "retry next launch",
                                it
                            )
                        }
                }
            }
        }
    }

    fun setLanguage(language: String) {
        _lang.value = language
        viewModelScope.launch {
            val current = repository.userSession.firstOrNull()
            repository.saveUserSession(
                (current ?: UserSession()).copy(selectedLanguage = language)
            )
        }
    }

    fun signIn() {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            val result = authHelper.signIn()
            _busy.value = false
            result.onFailure { _message.value = friendlyError(it) }
            result.onSuccess { firebaseUser ->
                viewModelScope.launch {
                    val current = repository.userSession.firstOrNull()
                    repository.saveUserSession(
                        (current ?: UserSession()).copy(
                            email = firebaseUser.email.orEmpty(),
                            displayName = firebaseUser.displayName.orEmpty(),
                            photoUrl = firebaseUser.photoUrl?.toString().orEmpty(),
                            isLoggedIn = true,
                            selectedLanguage = _lang.value
                        )
                    )
                }
                // The auth-state listener starts the sync for the new uid.
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            // While still signed in (rules require the owner): remove
            // this device's FCM token from the shop so its pushes stop
            // arriving here, and clear the cached shop data.
            runCatching {
                val token = runCatching {
                    FirebaseMessaging.getInstance().token.await()
                }.getOrNull()
                repository.clearFcmToken(token)
            }.onFailure { Log.w(TAG, "FCM token clear failed", it) }
            repository.clearCachedShopData()
            val current = repository.userSession.firstOrNull()
            if (current != null) repository.saveUserSession(current.copy(isLoggedIn = false))
            authHelper.clearCredentialState()
            auth.signOut() // auth listener resets all session state
        }
    }

    /**
     * Purani dukaan (jiska area haath se Roman me likha tha) ka area
     * app khulne par GPS se dobara nikal kar update kar do, aur purana
     * likha address saaf kar do. Session me ek baar hi try; Geocoder
     * fail ho to kuch mat badlo.
     */
    private fun refreshAreaFromGps(shop: Shop) {
        val lat = shop.shopLat ?: return
        val lng = shop.shopLng ?: return
        if (shop.cloudId.isBlank()) return
        if (!areaRefreshAttempted.add("${shop.cloudId}|$lat|$lng")) return
        viewModelScope.launch {
            val derived = ShopLocationHelper.areaNameFromGps(getApplication(), lat, lng)
            if (derived.isBlank()) return@launch
            if (derived == shop.area && shop.address.isBlank()) return@launch
            runCatching { repository.saveShop(shop.copy(area = derived, address = "")) }
                .onSuccess { _shop.value = it }
                .onFailure { Log.w(TAG, "Area refresh failed", it) }
        }
    }

    /**
     * Saves the shop profile. On success the vendor lands back on the
     * profile view (SHOP screen, read-only) — not Orders. [onResult]
     * tells the form whether to leave edit mode: a failed save keeps
     * the form open with the typed edits intact.
     */
    fun saveShop(shop: Shop, imageUri: String = "", onResult: (Boolean) -> Unit = {}) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            try {
                // Poora save 25s me khatm hona chahiye — Geocoder ya
                // Firestore (offline par server ack ka intezaar) atke to
                // Loading hamesha ke liye nahi ghumega, saaf error aayega.
                val saved = withTimeoutOrNull(25_000) {
                    // Area haath se nahi likha jata: GPS point se naam
                    // nikalo, address khaali. Geocoder fail ho to area
                    // khaali rahega, galat naam nahi jayega (Rohit,
                    // 2026-12-17).
                    val lat = shop.shopLat
                    val lng = shop.shopLng
                    val derivedArea = if (lat != null && lng != null) {
                        ShopLocationHelper.areaNameFromGps(getApplication(), lat, lng)
                    } else ""
                    repository.saveShop(shop.copy(area = derivedArea, address = ""), imageUri)
                } ?: throw IllegalStateException(
                    if (_lang.value == "hi")
                        "Dukaan save nahi ho payi — internet check karke phir Save dabayein"
                    else
                        "Shop could not be saved — check your internet and tap Save again"
                )
                _shop.value = saved
                _message.value = VendorStrings.s("shopSaved", _lang.value)
                _screen.value = VendorScreen.SHOP
                startProductsAndOrders(saved.cloudId)
                refreshFcmToken()
                onResult(true)
            } catch (e: Exception) {
                Log.w(TAG, "Save shop failed", e)
                _message.value = friendlyError(e)
                onResult(false)
            } finally {
                _busy.value = false
            }
        }
    }

    /**
     * Daily open/closed toggle from the profile screen. Persists
     * immediately as a partial Firestore update; the switch stays
     * bound to the persisted shop state, so on failure it simply does
     * not flip and the error is shown — never a silent no-op.
     */
    fun setShopOpen(open: Boolean) {
        val current = _shop.value ?: return
        if (_shopToggleBusy.value || current.isOpen == open) return
        viewModelScope.launch {
            _shopToggleBusy.value = true
            runCatching { repository.setShopOpen(open) }
                .onSuccess {
                    _shop.value = _shop.value?.copy(isOpen = open)
                    _message.value = VendorStrings.s(
                        if (open) "shopOpened" else "shopClosed", _lang.value
                    )
                }
                .onFailure {
                    Log.w(TAG, "Shop open/close toggle failed", it)
                    _message.value = VendorStrings.s("shopToggleFailed", _lang.value)
                }
            _shopToggleBusy.value = false
        }
    }

    fun saveProduct(product: ShopProduct, imageUri: String, stockExplicitlySet: Boolean) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            _busy.value = true
            runCatching { repository.saveProduct(shopId, product, imageUri, stockExplicitlySet) }
                .onSuccess {
                    _message.value = VendorStrings.s("productSaved", _lang.value)
                    _screen.value = VendorScreen.PRODUCTS
                }
                .onFailure { _message.value = friendlyError(it) }
            _busy.value = false
        }
    }

    fun deleteProduct(product: ShopProduct) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            runCatching { repository.deleteProduct(shopId, product) }
                .onSuccess { _message.value = VendorStrings.s("productDeleted", _lang.value) }
                .onFailure { _message.value = friendlyError(it) }
        }
    }

    fun setProductAvailable(product: ShopProduct, isAvailable: Boolean) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            runCatching { repository.setProductAvailable(shopId, product, isAvailable) }
                .onFailure { _message.value = friendlyError(it) }
        }
    }

    private fun updateOrder(action: suspend (VendorOrder) -> VendorOrder, order: VendorOrder) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { action(order) }
                .onFailure { _message.value = friendlyError(it) }
            _busy.value = false
        }
    }

    fun acceptOrder(order: VendorOrder) = updateOrder({ repository.acceptOrder(it) }, order)
    fun packOrder(order: VendorOrder) = updateOrder({ repository.packOrder(it) }, order)
    fun cancelOrder(order: VendorOrder) {
        // Khud cancel kiya hai — dukaan-daar ko pata hai, cancel popup nahi chahiye.
        if (order.cloudId.isNotBlank()) selfCancelledIds.add(order.cloudId)
        updateOrder({ repository.cancelOrder(it) }, order)
    }

    // No vendor mark-delivered: the rider delivers and marks DELIVERED.

    /** wa.me link for the shopkeeper to share this order on WhatsApp. Null when there is no customer phone. */
    fun whatsAppLinkFor(order: VendorOrder): String? {
        if (order.customerPhone.isBlank()) return null
        val text = OrderLogic.orderSummaryMessage(order, _shop.value, _lang.value)
        return OrderLogic.whatsAppLink(order.customerPhone, text)
    }

    fun openOrderDetail(order: VendorOrder) {
        _selectedOrder.value = order
        _screen.value = VendorScreen.ORDER_DETAIL
    }

    /** Notification tap: go to Orders, and open the order when it loads. */
    fun handleNotificationTap(orderId: String?) {
        if (!orderId.isNullOrBlank()) {
            val loaded = _orders.value.firstOrNull { it.cloudId == orderId }
            if (loaded != null) {
                openOrderDetail(loaded)
                return
            }
            pendingNotificationOrderId = orderId
        }
        if (_user.value != null && _shop.value != null) {
            _screen.value = VendorScreen.ORDERS
        }
    }

    fun openProductEdit(product: ShopProduct?) {
        _editingProduct.value = product
        _screen.value = VendorScreen.PRODUCT_EDIT
    }

    fun goTo(screen: VendorScreen) {
        _screen.value = screen
    }

    /**
     * Naya order aur cancel detect karke popup line me lagata hai.
     * Pehli list (app khulna / dobara connect) sirf baseline hai — popup nahi.
     * Uske baad: pehli baar dikha PLACED order = naya order popup;
     * pehle se maujood order ka status CANCELLED ho jaye = cancel popup
     * (khud cancel kiya ho to nahi). Ek order par ek hi baar popup.
     */
    private fun detectOrderPopups(list: List<VendorOrder>) {
        val current = list.filter { it.cloudId.isNotBlank() }
            .associate { it.cloudId to it.orderStatus }
        val known = knownOrderStatuses
        knownOrderStatuses = current
        if (known == null) return // baseline — purane orders par popup nahi
        for (order in list) {
            if (order.cloudId.isBlank()) continue
            val previous = known[order.cloudId]
            val kind = when {
                previous == null && order.orderStatus == OrderStatus.PLACED ->
                    OrderPopupKind.NEW_ORDER
                previous != null && previous != OrderStatus.CANCELLED &&
                    order.orderStatus == OrderStatus.CANCELLED &&
                    order.cloudId !in selfCancelledIds ->
                    OrderPopupKind.ORDER_CANCELLED
                else -> null
            } ?: continue
            if (!popupShownKeys.add("${kind.name}:${order.cloudId}")) continue
            if (kind == OrderPopupKind.NEW_ORDER) _newOrderArrived.value = true
            val event = OrderPopupEvent(
                seq = ++orderPopupSeq,
                kind = kind,
                orderId = order.cloudId,
                totalPaise = order.totalPaise,
                itemCount = order.items.sumOf { it.quantity }
            )
            if (_orderPopup.value == null) {
                _orderPopup.value = event
            } else if (orderPopupQueue.size < 5) {
                orderPopupQueue.addLast(event)
            }
        }
    }

    /** Popup band (auto/tap/X) — line me agla ho to wo dikhao. Purana seq ignore. */
    fun dismissOrderPopup(seq: Long) {
        if (_orderPopup.value?.seq != seq) return
        _orderPopup.value = orderPopupQueue.removeFirstOrNull()
    }

    /** Popup tap: wo order kholo, phir popup band karke agla dikhao. */
    fun openPopupOrder(event: OrderPopupEvent) {
        _orders.value.firstOrNull { it.cloudId == event.orderId }?.let { openOrderDetail(it) }
        dismissOrderPopup(event.seq)
    }

    fun dismissNewOrderBanner() {
        _newOrderArrived.value = false
    }

    fun dismissMessage() {
        _message.value = null
    }

    /** Raw Firebase/English exception text is useless to the shopkeeper. */
    private fun friendlyError(error: Throwable): String {
        val hi = _lang.value == "hi"
        return when {
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                if (hi) "Permission nahi mili — dobara login karke try karein"
                else "Permission denied — please sign in again and retry"
            error is FirebaseFirestoreException ->
                if (hi) "Server se connect nahi ho paya — internet check karke phir try karein"
                else "Could not reach the server — check your internet and retry"
            error is IllegalArgumentException || error is IllegalStateException ->
                error.message ?: VendorStrings.s("syncError", _lang.value)
            else -> error.message ?: VendorStrings.s("syncError", _lang.value)
        }
    }

    private companion object {
        const val TAG = "VendorViewModel"
    }
}
