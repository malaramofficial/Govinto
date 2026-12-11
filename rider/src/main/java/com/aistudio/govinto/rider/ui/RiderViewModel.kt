package com.aistudio.govinto.rider.ui

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.govinto.rider.data.OrderStatus
import com.aistudio.govinto.rider.data.PriceFormat
import com.aistudio.govinto.rider.data.RiderOrder
import com.aistudio.govinto.rider.data.RiderOrderLogic
import com.aistudio.govinto.rider.data.RiderProfile
import com.aistudio.govinto.rider.data.RiderService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class AuthStep { LOGIN, REGISTER_NAME, SIGNED_IN }

class RiderViewModel(
    private val service: RiderService = RiderService()
) : ViewModel() {

    private val _authStep = MutableStateFlow(
        if (service.currentUid != null) AuthStep.SIGNED_IN else AuthStep.LOGIN
    )
    val authStep: StateFlow<AuthStep> = _authStep.asStateFlow()

    private val _profile = MutableStateFlow<RiderProfile?>(null)
    val profile: StateFlow<RiderProfile?> = _profile.asStateFlow()

    private val _availableOrders = MutableStateFlow<List<RiderOrder>>(emptyList())
    val availableOrders: StateFlow<List<RiderOrder>> = _availableOrders.asStateFlow()

    private val _myOrders = MutableStateFlow<List<RiderOrder>>(emptyList())
    val myOrders: StateFlow<List<RiderOrder>> = _myOrders.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val deliveredCount: Int get() = _myOrders.value.count { it.orderStatus == OrderStatus.DELIVERED }
    val deliveredEarningsPaise: Long get() = RiderOrderLogic.earningsPaise(deliveredCount)

    init {
        if (service.currentUid != null) {
            refreshProfile()
            startFlows()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    private fun refreshProfile() {
        viewModelScope.launch {
            runCatching { service.getMyProfile() }.onSuccess { found ->
                _profile.value = found
                _authStep.value = if (found == null) AuthStep.REGISTER_NAME else AuthStep.SIGNED_IN
            }.onFailure {
                _message.value = "Profile load nahi hui: ${it.message}"
            }
        }
    }

    private fun startFlows() {
        viewModelScope.launch {
            service.availableOrdersFlow()
                .catch { _message.value = "Orders load nahi hue: ${it.message}" }
                .collect { _availableOrders.value = it }
        }
        viewModelScope.launch {
            service.myOrdersFlow()
                .catch { _message.value = "Mere orders load nahi hue: ${it.message}" }
                .collect { _myOrders.value = it }
        }
    }

    // ---- Google Sign-In (like the vendor app) ----

    /**
     * Google Sign-In via Credential Manager. On success: if the rider
     * already has a profile, go straight in; otherwise create the profile
     * from the Google account's display name when it has one, or ask for
     * a name (REGISTER_NAME). The Activity context is needed for the
     * account-picker UI.
     */
    fun signInWithGoogle(activity: Activity) {
        _isLoading.value = true
        viewModelScope.launch {
            val result = GoogleAuthHelper(activity).signIn()
            result.onFailure {
                _isLoading.value = false
                _message.value = "Google login nahi hua: ${it.message}"
                return@launch
            }
            val googleName = result.getOrNull()?.displayName?.trim().orEmpty()
            val found = runCatching { service.getMyProfile() }.getOrNull()
            if (found != null) {
                _profile.value = found
                _authStep.value = AuthStep.SIGNED_IN
                _isLoading.value = false
                startFlows()
                return@launch
            }
            if (googleName.length >= 2) {
                runCatching { service.saveProfile(googleName) }
                    .onSuccess {
                        _profile.value = it
                        _authStep.value = AuthStep.SIGNED_IN
                        _message.value = "Namaste, ${it.name}! Ab aap orders le sakte hain."
                        startFlows()
                    }
                    .onFailure { _message.value = "Profile save nahi hui: ${it.message}" }
                _isLoading.value = false
            } else {
                // Google account has no usable display name — ask for one.
                _authStep.value = AuthStep.REGISTER_NAME
                _isLoading.value = false
                startFlows()
            }
        }
    }

    fun registerName(name: String) {
        if (name.trim().length < 2) {
            _message.value = "Apna naam daalein"
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            runCatching { service.saveProfile(name) }
                .onSuccess {
                    _profile.value = it
                    _authStep.value = AuthStep.SIGNED_IN
                    _message.value = "Namaste, ${it.name}! Ab aap orders le sakte hain."
                }
                .onFailure { _message.value = "Profile save nahi hui: ${it.message}" }
            _isLoading.value = false
        }
    }

    fun signOut() {
        service.signOut()
        _profile.value = null
        _availableOrders.value = emptyList()
        _myOrders.value = emptyList()
        _authStep.value = AuthStep.LOGIN
    }

    // ---- Orders ----

    fun acceptOrder(order: RiderOrder) {
        val name = _profile.value?.name.orEmpty()
        if (name.isBlank()) {
            _message.value = "Pehle profile me naam daalein"
            return
        }
        viewModelScope.launch {
            runCatching { service.acceptOrder(order.cloudId, name) }
                .onSuccess { _message.value = "Order accept ho gaya — dukaan par pickup OTP batayen." }
                .onFailure { _message.value = "Accept nahi hua: ${it.message}" }
        }
    }

    fun releaseOrder(order: RiderOrder) {
        viewModelScope.launch {
            runCatching { service.releaseOrder(order.cloudId) }
                .onSuccess { _message.value = "Order wapas pool me chhod diya." }
                .onFailure { _message.value = "Chhod nahi paye: ${it.message}" }
        }
    }

    fun markDelivered(order: RiderOrder, otp: String) {
        viewModelScope.launch {
            runCatching { service.markDelivered(order.cloudId, otp) }
                .onSuccess {
                    _message.value = "Delivered! ${PriceFormat.formatPaise(RiderOrderLogic.BASE_FEE_PAISE)} kamaye."
                }
                .onFailure { _message.value = "Deliver nahi hua: ${it.message}" }
        }
    }

    fun setOnline(isOnline: Boolean) {
        viewModelScope.launch {
            runCatching { service.setOnline(isOnline) }
                .onSuccess { _profile.value = _profile.value?.copy(isOnline = isOnline) }
                .onFailure { _message.value = "Online status badal nahi paya: ${it.message}" }
        }
    }

    /** Adds the mobile number later — Google Sign-In carries no phone. */
    fun updatePhone(phone10: String) {
        val phone = phone10.filter { it.isDigit() }
        if (phone.length != 10) {
            _message.value = "10 digit ka mobile number daalein"
            return
        }
        viewModelScope.launch {
            runCatching { service.updatePhone(phone) }
                .onSuccess {
                    _profile.value = it
                    _message.value = "Mobile number jud gaya."
                }
                .onFailure { _message.value = "Mobile jud nahi paya: ${it.message}" }
        }
    }
}
