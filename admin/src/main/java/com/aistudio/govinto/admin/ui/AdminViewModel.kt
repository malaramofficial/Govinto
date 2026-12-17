package com.aistudio.govinto.admin.ui

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.govinto.admin.data.AdminOrder
import com.aistudio.govinto.admin.data.AdminRider
import com.aistudio.govinto.admin.data.AdminService
import com.aistudio.govinto.admin.data.AdminShop
import com.aistudio.govinto.admin.data.StreamState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the admin gate stands. */
sealed interface AuthState {
    data object Checking : AuthState
    data object SignedOut : AuthState

    /**
     * Signed in with Google but admins/{uid} does not exist (or the
     * round-4 rules are not deployed yet, so the read is denied).
     * The uid/email are shown so Rohit can create the admins doc in
     * the Firebase console.
     */
    data class Denied(val uid: String, val email: String, val error: String?) : AuthState

    data class Admin(val uid: String, val email: String, val name: String) : AuthState
}

data class AdminUiState(
    val auth: AuthState = AuthState.Checking,
    val signingIn: Boolean = false,
    val shops: StreamState<AdminShop> = StreamState(),
    val riders: StreamState<AdminRider> = StreamState(),
    val orders: StreamState<AdminOrder> = StreamState(),
    /** Blocked mobile numbers (blockedPhones, blocked == true). */
    val blockedPhones: StreamState<String> = StreamState(),
    /** -1 = unknown (not loaded / permission denied). */
    val customerCount: Int = -1,
    val customersError: String? = null,
    /** Transient action feedback (success or error), shown as a snackbar. */
    val message: String? = null,
    /** Id of the entity an action is running on (spinner/disable). */
    val busyId: String? = null,
    /** Product counts fetched on demand for shop detail, by shopId. */
    val productCounts: Map<String, Int> = emptyMap()
)

class AdminViewModel(
    private val service: AdminService = AdminService()
) : ViewModel() {

    private val _state = MutableStateFlow(AdminUiState())
    val state: StateFlow<AdminUiState> = _state.asStateFlow()

    private var streamsStarted = false

    init {
        val uid = service.currentUid
        if (uid == null) {
            _state.update { it.copy(auth = AuthState.SignedOut) }
        } else {
            checkGate(uid)
        }
    }

    fun signIn(activity: Activity) {
        if (_state.value.signingIn) return
        _state.update { it.copy(signingIn = true, message = null) }
        viewModelScope.launch {
            val result = GoogleAuthHelper(activity).signIn()
            result.onSuccess { user ->
                _state.update { it.copy(signingIn = false) }
                checkGate(user.uid)
            }.onFailure { error ->
                _state.update {
                    it.copy(
                        signingIn = false,
                        message = "Login nahi hua: ${error.message ?: "dobara try karein"}"
                    )
                }
            }
        }
    }

    /** Re-run the admins/{uid} check (after Rohit creates the doc). */
    fun retryGate() {
        val uid = service.currentUid
        if (uid == null) {
            _state.update { it.copy(auth = AuthState.SignedOut) }
        } else {
            _state.update { it.copy(auth = AuthState.Checking) }
            checkGate(uid)
        }
    }

    fun signOut() {
        service.signOut()
        streamsStarted = false
        _state.value = AdminUiState(auth = AuthState.SignedOut)
    }

    private fun checkGate(uid: String) {
        viewModelScope.launch {
            val email = service.currentEmail ?: ""
            val name = service.currentName ?: ""
            runCatching { service.isAdmin(uid) }
                .onSuccess { isAdmin ->
                    if (isAdmin) {
                        _state.update { it.copy(auth = AuthState.Admin(uid, email, name)) }
                        startStreams()
                    } else {
                        _state.update {
                            it.copy(auth = AuthState.Denied(uid, email, error = null))
                        }
                    }
                }
                .onFailure { error ->
                    // Before the round-4 rules redeploy there is no admins
                    // match at all, so this read is PERMISSION_DENIED.
                    // Show it — never crash, never silently deny.
                    _state.update {
                        it.copy(auth = AuthState.Denied(uid, email, error = error.message))
                    }
                }
        }
    }

    private fun startStreams() {
        if (streamsStarted) return
        streamsStarted = true
        viewModelScope.launch {
            service.shopsStream().collect { s -> _state.update { it.copy(shops = s) } }
        }
        viewModelScope.launch {
            service.ridersStream().collect { s -> _state.update { it.copy(riders = s) } }
        }
        viewModelScope.launch {
            service.ordersStream().collect { s -> _state.update { it.copy(orders = s) } }
        }
        viewModelScope.launch {
            service.blockedPhonesStream().collect { s ->
                _state.update { it.copy(blockedPhones = s) }
            }
        }
        viewModelScope.launch {
            service.usersCountStream().collect { s ->
                _state.update {
                    it.copy(
                        customerCount = s.items.firstOrNull() ?: -1,
                        customersError = s.error
                    )
                }
            }
        }
    }

    // ---- Management actions ------------------------------------------------

    fun setShopOpen(shop: AdminShop, open: Boolean) {
        runAction(shop.cloudId) {
            service.setShopOpen(shop.cloudId, open)
            if (open) "${shop.displayName} khul gayi" else "${shop.displayName} band ho gayi"
        }
    }

    fun setRiderApproved(rider: AdminRider, approved: Boolean) {
        runAction(rider.uid) {
            service.setRiderApproved(rider.uid, approved)
            if (approved) "${rider.displayName} approve ho gaya"
            else "${rider.displayName} ka approval hata diya"
        }
    }

    /** Ek tap block/unblock — ID + mobile dono band/khulte hain. */
    fun setCustomerBlocked(order: AdminOrder, blocked: Boolean) {
        runAction(order.cloudId) {
            service.setCustomerBlocked(order, blocked)
            if (blocked) "Customer block ho gaya — ab order nahi kar payega"
            else "Customer unblock ho gaya"
        }
    }

    fun cancelOrder(order: AdminOrder) {
        runAction(order.cloudId) {
            service.cancelOrder(order.cloudId)
            "Order cancel ho gaya, stock wapas badh gaya"
        }
    }

    fun loadProductCount(shopId: String) {
        if (_state.value.productCounts.containsKey(shopId)) return
        viewModelScope.launch {
            runCatching { service.productCount(shopId) }
                .onSuccess { count ->
                    _state.update { it.copy(productCounts = it.productCounts + (shopId to count)) }
                }
            // On failure leave it absent; the detail screen shows "—".
        }
    }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun runAction(busyId: String, block: suspend () -> String) {
        if (_state.value.busyId != null) return
        _state.update { it.copy(busyId = busyId, message = null) }
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess { msg -> _state.update { it.copy(busyId = null, message = msg) } }
                .onFailure { error ->
                    _state.update {
                        it.copy(
                            busyId = null,
                            message = "Nahi hua: ${error.message ?: "dobara try karein"}"
                        )
                    }
                }
        }
    }
}
