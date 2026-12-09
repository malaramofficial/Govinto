package com.aistudio.govinto.vendor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.govinto.vendor.data.OrderLogic
import com.aistudio.govinto.vendor.data.OrderStatus
import com.aistudio.govinto.vendor.data.Shop
import com.aistudio.govinto.vendor.data.ShopProduct
import com.aistudio.govinto.vendor.data.UserSession
import com.aistudio.govinto.vendor.data.VendorAppDatabase
import com.aistudio.govinto.vendor.data.VendorOrder
import com.aistudio.govinto.vendor.data.VendorRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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

    private val _selectedOrder = MutableStateFlow<VendorOrder?>(null)
    val selectedOrder: StateFlow<VendorOrder?> = _selectedOrder.asStateFlow()

    private val _editingProduct = MutableStateFlow<ShopProduct?>(null)
    val editingProduct: StateFlow<ShopProduct?> = _editingProduct.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private var previousNewIds: Set<String> = emptySet()
    private var syncStarted = false
    private var fcmTokenSaved = false
    private var ordersJob: Job? = null
    private var productsJob: Job? = null
    private var shopJob: Job? = null

    init {
        viewModelScope.launch {
            repository.userSession.firstOrNull()?.let { session ->
                if (session.selectedLanguage.isNotBlank()) _lang.value = session.selectedLanguage
            }
        }
        auth.addAuthStateListener { firebaseAuth ->
            _user.value = firebaseAuth.currentUser
            if (firebaseAuth.currentUser == null) {
                _screen.value = VendorScreen.LOGIN
                _shop.value = null
                _orders.value = emptyList()
                _products.value = emptyList()
                syncStarted = false
                ordersJob?.cancel()
                productsJob?.cancel()
                shopJob?.cancel()
            } else {
                viewModelScope.launch { startShopSync() }
            }
        }
        if (auth.currentUser != null) {
            viewModelScope.launch { startShopSync() }
        }
    }

    /** Loads the shop, then starts the live listeners for shop/products/orders. */
    private suspend fun startShopSync() {
        if (syncStarted) return
        syncStarted = true
        val loaded = runCatching { repository.loadMyShop() }.getOrNull()
        _shop.value = loaded
        _screen.value = if (loaded == null) VendorScreen.SHOP else VendorScreen.ORDERS
        shopJob = viewModelScope.launch {
            repository.myShopFlow().collect { shop ->
                if (shop != null) {
                    _shop.value = shop
                    startProductsAndOrders(shop.cloudId)
                    refreshFcmToken()
                }
            }
        }
        loaded?.let { startProductsAndOrders(it.cloudId); refreshFcmToken() }
    }

    /**
     * Sends this device's FCM token to the shop document once per session,
     * so the push sender can target this device when a new order arrives.
     * Token refreshes are handled by VendorMessagingService.onNewToken.
     */
    private fun refreshFcmToken() {
        if (fcmTokenSaved) return
        fcmTokenSaved = true
        viewModelScope.launch {
            runCatching {
                val token = FirebaseMessaging.getInstance().token.await()
                repository.saveFcmToken(token)
            }
        }
    }

    private fun startProductsAndOrders(shopId: String) {
        if (productsJob == null) {
            productsJob = viewModelScope.launch {
                repository.productsFlow(shopId).collect { _products.value = it }
            }
        }
        if (ordersJob == null) {
            ordersJob = viewModelScope.launch {
                repository.ordersFlow(shopId).collect { list ->
                    val newIds = list.filter { it.orderStatus == OrderStatus.PLACED }
                        .map { it.cloudId }.toSet()
                    // A NEW order that was not there before, while the app was
                    // already open, is a fresh arrival — flash the banner.
                    if (previousNewIds.isNotEmpty() && (newIds - previousNewIds).isNotEmpty()) {
                        _newOrderArrived.value = true
                    }
                    previousNewIds = newIds
                    _orders.value = list
                    // Keep the open detail screen in sync with live updates.
                    _selectedOrder.value?.let { selected ->
                        _selectedOrder.value = list.firstOrNull { it.cloudId == selected.cloudId }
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
        viewModelScope.launch {
            _busy.value = true
            val result = authHelper.signIn()
            _busy.value = false
            result.onFailure { _message.value = it.message }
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
                startShopSync()
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            val current = repository.userSession.firstOrNull()
            if (current != null) repository.saveUserSession(current.copy(isLoggedIn = false))
        }
        auth.signOut()
    }

    fun saveShop(shop: Shop) {
        viewModelScope.launch {
            _busy.value = true
            runCatching { repository.saveShop(shop) }
                .onSuccess {
                    _shop.value = it
                    _message.value = VendorStrings.s("shopSaved", _lang.value)
                    _screen.value = VendorScreen.ORDERS
                    startProductsAndOrders(it.cloudId)
                    refreshFcmToken()
                }
                .onFailure { _message.value = it.message }
            _busy.value = false
        }
    }

    fun saveProduct(product: ShopProduct, imageUri: String) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            _busy.value = true
            runCatching { repository.saveProduct(shopId, product, imageUri) }
                .onSuccess {
                    _message.value = VendorStrings.s("productSaved", _lang.value)
                    _screen.value = VendorScreen.PRODUCTS
                }
                .onFailure { _message.value = it.message }
            _busy.value = false
        }
    }

    fun deleteProduct(product: ShopProduct) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            runCatching { repository.deleteProduct(shopId, product) }
                .onSuccess { _message.value = VendorStrings.s("productDeleted", _lang.value) }
                .onFailure { _message.value = it.message }
        }
    }

    fun setProductAvailable(product: ShopProduct, isAvailable: Boolean) {
        val shopId = _shop.value?.cloudId ?: return
        viewModelScope.launch {
            runCatching { repository.setProductAvailable(shopId, product, isAvailable) }
                .onFailure { _message.value = it.message }
        }
    }

    private fun updateOrder(action: suspend (VendorOrder) -> VendorOrder, order: VendorOrder) {
        viewModelScope.launch {
            _busy.value = true
            runCatching { action(order) }
                .onFailure { _message.value = it.message }
            _busy.value = false
        }
    }

    fun acceptOrder(order: VendorOrder) = updateOrder({ repository.acceptOrder(it) }, order)
    fun packOrder(order: VendorOrder) = updateOrder({ repository.packOrder(it) }, order)
    fun cancelOrder(order: VendorOrder) = updateOrder({ repository.cancelOrder(it) }, order)

    fun handoverToRider(order: VendorOrder, riderName: String, otpEntered: String) {
        updateOrder({ repository.handoverToRider(it, riderName, otpEntered) }, order)
    }

    fun markDelivered(order: VendorOrder, otpEntered: String) {
        updateOrder({ repository.markDelivered(it, otpEntered) }, order)
    }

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

    fun openProductEdit(product: ShopProduct?) {
        _editingProduct.value = product
        _screen.value = VendorScreen.PRODUCT_EDIT
    }

    fun goTo(screen: VendorScreen) {
        _screen.value = screen
    }

    fun dismissNewOrderBanner() {
        _newOrderArrived.value = false
    }

    fun dismissMessage() {
        _message.value = null
    }
}
