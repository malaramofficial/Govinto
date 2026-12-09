package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.Cart
import com.example.data.ChatMessage
import com.example.data.CustomerOrder
import com.example.data.DeliveryLocation
import com.example.data.DeliveryPolicy
import com.example.data.DeliveryQuote
import com.example.data.GoVintoRepository
import com.example.data.Listing
import com.example.data.SHOP_CATEGORIES
import com.example.data.canonicalCategory
import com.example.data.Shop
import com.example.data.ShopProduct
import com.example.data.UserSession
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
    val filteredShops: StateFlow<List<Shop>> = combine(shops, shopSearch, shopCategory) { all, q, cat ->
        all.filter { shop ->
            // MJ-3: compare canonical categories so the typo'd "eloctronic"
            // shop is found under the Electronics chip.
            (cat == "All" || canonicalCategory(shop.category) == cat) &&
                (q.isBlank() || listOf(shop.name, shop.area, shop.address, shop.category)
                    .any { it.contains(q, true) })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val shopCategories: List<String> = SHOP_CATEGORIES

    private val _selectedShop = MutableStateFlow<Shop?>(null)
    val selectedShop: StateFlow<Shop?> = _selectedShop.asStateFlow()
    val shopProducts: StateFlow<List<ShopProduct>> = _selectedShop.flatMapLatest { shop ->
        if (shop == null) flowOf(emptyList()) else repository.getProductsForShop(shop.shopId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- Cart + checkout ----
    val cart = MutableStateFlow(Cart())
    /** MJ-4: set when the user adds from a second shop while the cart holds
     * another shop's items — the UI asks before wiping the old cart. */
    val pendingCartProduct = MutableStateFlow<ShopProduct?>(null)
    val checkoutOpen = MutableStateFlow(false)
    val checkoutName = MutableStateFlow("")
    val checkoutPhone = MutableStateFlow("")
    val checkoutAddress = MutableStateFlow("")
    val paymentMethod = MutableStateFlow("COD") // COD only — UPI removed (MJ-1)
    val orderError = MutableStateFlow("")
    val orderSuccess = MutableStateFlow("")
    val placingOrder = MutableStateFlow(false)

    // ---- Service-area gate (per-shop radius from the shop's registered GPS point) ----
    /** Customer's delivery GPS point, set from Home or Checkout ("Meri location"). */
    val deliveryLocation = MutableStateFlow<DeliveryLocation?>(null)
    /** True when the selected shop is provably out of range — checkout shows the Notify-me panel. */
    val serviceUnavailable = MutableStateFlow(false)
    /** Customer tapped "Notify me" for an out-of-range shop (local for now — see GATE.md). */
    val notifyMeRequested = MutableStateFlow(false)

    // ---- My orders ----
    val myOrders: StateFlow<List<CustomerOrder>> = repository.allOrders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val authError = MutableStateFlow("")
    val authLoading = MutableStateFlow(false)
    /** Last cloud-sync problem, shown on Home / Orders. Never swallowed silently. */
    val syncError = MutableStateFlow("")
    /** Chat problems (room could not be opened, message could not be sent). */
    val chatError = MutableStateFlow("")
    val conversations = MutableStateFlow<List<ChatConversation>>(emptyList())
    private val _chatRoomId = MutableStateFlow<String?>(null)
    val chatRoomId: StateFlow<String?> = _chatRoomId.asStateFlow()
    private var chatListenerJob: Job? = null
    private var orderListenerJob: Job? = null

    init {
        viewModelScope.launch { refreshShops() }
    }

    /** Loads the shop list from Firestore into Room. Errors are surfaced, not swallowed. */
    suspend fun refreshShops() {
        try {
            repository.syncShopsFromCloud()
            syncError.value = ""
        } catch (e: Exception) {
            syncError.value = "दुकानें अपडेट नहीं हो सकीं: ${e.message ?: "Network/Firebase error"}"
        }
    }

    fun retrySync() = viewModelScope.launch { refreshShops() }
    fun clearSyncError() { syncError.value = "" }
    fun clearChatError() { chatError.value = "" }
    fun clearOrderMessages() { orderError.value = ""; orderSuccess.value = "" }

    // ---- Service-area gate helpers ----

    fun setDeliveryLocation(location: DeliveryLocation?) {
        deliveryLocation.value = location
        serviceUnavailable.value = false
        notifyMeRequested.value = false
    }

    /** Straight-line km from the customer's point to a shop, or null when either side has no GPS point yet. */
    fun distanceToShop(shop: Shop): Double? {
        val loc = deliveryLocation.value ?: return null
        val lat = shop.shopLat ?: return null
        val lng = shop.shopLng ?: return null
        return DeliveryPolicy.haversineKm(lat, lng, loc.lat, loc.lng)
    }

    /** Fee / minimum / free-delivery quote for the current cart + selected shop. Null when no shop is open. */
    fun deliveryQuote(): DeliveryQuote? {
        val shop = selectedShop.value ?: return null
        return DeliveryPolicy.quote(cart.value.subtotalPaise(), distanceToShop(shop), shop.deliveryRadiusKm)
    }

    /** True only when the distance is known AND beyond the shop's radius. Unknown distance never blocks (legacy path). */
    fun isShopOutOfRange(shop: Shop): Boolean {
        val distance = distanceToShop(shop) ?: return false
        return distance > shop.deliveryRadiusKm
    }

    /** Customer tapped "Notify me" for an out-of-range shop. */
    fun requestNotifyMe() {
        notifyMeRequested.value = true
    }

    fun chooseLanguage(lang: String) = viewModelScope.launch { repository.saveUserSession(userSession.value.copy(selectedLanguage = lang)) }

    // NOTE: there is deliberately no manual name/email sign-in. Only Google Sign-In
    // creates a Firebase user, and placing an order requires that user — a manual
    // login used to let people in and then fail with "Google login required".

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
                        repository.saveUserSession(userSession.value.copy(displayName = name, email = email, photoUrl = photo, isLoggedIn = true))
                        refreshShops()
                    }
                }.onFailure { e -> authError.value = e.message ?: "Google sign-in failed" }
            } finally {
                authLoading.value = false
            }
        }
    }

    fun signOut() = viewModelScope.launch {
        stopChatListener()
        stopOrderListener()
        try { com.google.firebase.auth.FirebaseAuth.getInstance().signOut() } catch (_: Exception) {}
        // Keep the chosen language: signing out must not force language selection again.
        repository.saveUserSession(UserSession(selectedLanguage = userSession.value.selectedLanguage))
        _screen.value = "home"
        _selectedShop.value = null
        checkoutOpen.value = false
        cart.value = Cart()
        _chatId.value = null
        _chatRoomId.value = null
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
        if (value != "orders") stopOrderListener()
    }

    // ---- Shops / catalogue ----

    fun openShop(shop: Shop) {
        _selectedShop.value = shop
        clearOrderMessages()
        viewModelScope.launch {
            try {
                repository.syncProductsFromCloud(shop.shopId)
            } catch (e: Exception) {
                syncError.value = "दुकान का सामान लोड नहीं हो सका: ${e.message ?: "Network/Firebase error"}"
            }
        }
    }

    fun closeShop() {
        _selectedShop.value = null
        checkoutOpen.value = false
    }

    // ---- Cart ----

    fun addToCart(product: ShopProduct, qty: Int = 1) {
        // A closed shop can be browsed but not ordered from (CR-5);
        // placeOrder also refuses it server-side.
        if (_selectedShop.value?.isOpen == false) return
        // Service-area gate: an out-of-range shop can be browsed but not ordered from.
        val shop = _selectedShop.value
        if (shop != null && isShopOutOfRange(shop)) return
        val current = cart.value
        if (current.items.isNotEmpty() && current.shopId.isNotBlank() && current.shopId != product.shopId) {
            // MJ-4: never silently wipe the other shop's cart — ask first.
            pendingCartProduct.value = product
            return
        }
        cart.value = current.add(product, qty)
    }

    /** User confirmed: drop the old shop's cart and add the pending product. */
    fun confirmCartSwitch() {
        val product = pendingCartProduct.value ?: return
        pendingCartProduct.value = null
        cart.value = Cart().add(product, 1)
    }

    fun dismissCartSwitch() {
        pendingCartProduct.value = null
    }

    fun setCartQty(productId: String, qty: Int) {
        // Cap the stepper at the product's stock (CR-5).
        val product = shopProducts.value.find { it.productId == productId }
        val capped = if (product != null && product.stock > 0) minOf(qty, product.stock) else qty
        cart.value = cart.value.setQty(productId, capped)
    }

    fun removeFromCart(productId: String) {
        cart.value = cart.value.remove(productId)
    }

    fun clearCart() {
        cart.value = Cart()
    }

    fun openCheckout() {
        if (cart.value.isEmpty) return
        if (checkoutName.value.isBlank()) checkoutName.value = userSession.value.displayName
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
        val shop = selectedShop.value
        val currentCart = cart.value
        if (shop == null || currentCart.isEmpty) {
            orderError.value = "कार्ट खाली है। पहले सामान चुनें।"
            return
        }
        val name = checkoutName.value.trim()
        val phone = checkoutPhone.value.trim()
        val address = checkoutAddress.value.trim()
        if (name.length < 2) { orderError.value = "कृपया सही नाम लिखें।"; return }
        if (!phone.matches(Regex("\\d{10}"))) { orderError.value = "कृपया सही 10 अंकों का मोबाइल नंबर लिखें।"; return }
        if (address.length < 10) { orderError.value = "कृपया पूरा पता लिखें (कम से कम 10 अक्षर)।"; return }
        // Service-area gate (client-side; placeOrder re-checks it server-side).
        val location = deliveryLocation.value
        if (location == null) {
            orderError.value = "Delivery के लिए अपनी location share करें — ऊपर 'मेरी location' button दबाएँ।"
            return
        }
        val distance = distanceToShop(shop)
        if (distance != null && distance > shop.deliveryRadiusKm) {
            serviceUnavailable.value = true
            orderError.value = "Govinto अभी आपके area में नहीं है — दुकान से ${"%.1f".format(distance)} km दूर है (limit ${shop.deliveryRadiusKm.toInt()} km)।"
            return
        }
        if (distance != null) {
            val minimum = DeliveryPolicy.minimumOrderPaise(distance)
            if (currentCart.subtotalPaise() < minimum) {
                orderError.value = "इस दूरी पर कम से कम ${com.example.data.PriceFormat.formatPaise(minimum)} का ऑर्डर चाहिए।"
                return
            }
        }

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
                    customerLat = location.lat,
                    customerLng = location.lng
                )
                cart.value = Cart()
                checkoutOpen.value = false
                _selectedShop.value = null
                orderSuccess.value = "ऑर्डर मिल गया! ऑर्डर #${order.orderId.take(6)} — दुकान के स्वीकार करते ही स्टेटस यहाँ दिखेगा।"
                _screen.value = "orders"
                refreshMyOrders()
            } catch (e: Exception) {
                orderError.value = "ऑर्डर नहीं हो सका: ${e.message ?: "Network/Firebase error"}"
            } finally {
                placingOrder.value = false
            }
        }
    }

    // ---- My orders ----

    fun refreshMyOrders() = viewModelScope.launch {
        try {
            repository.syncMyOrdersFromCloud()
            syncError.value = ""
        } catch (e: Exception) {
            syncError.value = "ऑर्डर अपडेट नहीं हो सके: ${e.message ?: "Network/Firebase error"}"
        }
    }

    /** Listens live to one order so the customer sees status changes without refreshing. */
    fun watchOrder(order: CustomerOrder) {
        stopOrderListener()
        orderListenerJob = viewModelScope.launch {
            try {
                repository.orderUpdatesFlow(order.orderId).collect { }
            } catch (_: Exception) {
                // Live updates are a bonus; the list still refreshes on open.
            }
        }
    }

    private fun stopOrderListener() {
        orderListenerJob?.cancel()
        orderListenerJob = null
    }

    fun cancelOrder(order: CustomerOrder) = viewModelScope.launch {
        try {
            repository.cancelOrder(order)
            orderSuccess.value = "ऑर्डर रद्द कर दिया गया।"
        } catch (e: Exception) {
            orderError.value = "ऑर्डर रद्द नहीं हो सका: ${e.message ?: "Network/Firebase error"}"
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
                chatError.value = e.message ?: "Chat could not be opened"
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
                chatError.value = "चैट नहीं खुल सकी: ${e.message ?: "Network/Firebase error"}"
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
                chatError.value = "संदेश अपडेट नहीं हो सके: ${e.message ?: "Network/Firebase error"}"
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
            chatError.value = "चैट सूची लोड नहीं हो सकी: ${e.message ?: "Network/Firebase error"}"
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
                chatError.value = "संदेश नहीं भेजा जा सका: ${e.message ?: "Network/Firebase error"}"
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
