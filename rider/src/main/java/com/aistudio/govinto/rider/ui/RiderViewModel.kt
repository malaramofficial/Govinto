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
import com.google.firebase.FirebaseException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

enum class AuthStep { PHONE, OTP_SENT, REGISTER_NAME, SIGNED_IN }

class RiderViewModel(
    private val service: RiderService = RiderService()
) : ViewModel() {

    private val _authStep = MutableStateFlow(
        if (service.currentUid != null) AuthStep.SIGNED_IN else AuthStep.PHONE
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

    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var pendingPhone: String = ""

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

    // ---- Phone + OTP ----

    fun sendOtp(activity: Activity, phone10: String) {
        val phone = phone10.filter { it.isDigit() }
        if (phone.length != 10) {
            _message.value = "10 digit ka mobile number daalein"
            return
        }
        pendingPhone = phone
        _isLoading.value = true
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                viewModelScope.launch {
                    runCatching { service.signInWithCredential(credential) }
                        .onSuccess { onSignedIn() }
                        .onFailure { _message.value = "Login nahi hua: ${it.message}" }
                    _isLoading.value = false
                }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                _isLoading.value = false
                _message.value = "OTP bhejne me dikkat: ${e.message}"
            }

            override fun onCodeSent(id: String, token: PhoneAuthProvider.ForceResendingToken) {
                verificationId = id
                resendToken = token
                _isLoading.value = false
                _authStep.value = AuthStep.OTP_SENT
            }
        }
        service.sendOtp(activity, phone, resendToken, callbacks)
    }

    fun verifyOtp(code: String) {
        val id = verificationId
        val clean = code.filter { it.isDigit() }
        if (id == null || clean.length != 6) {
            _message.value = "6 digit ka OTP daalein"
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            runCatching {
                service.signInWithCredential(PhoneAuthProvider.getCredential(id, clean))
            }.onSuccess {
                _isLoading.value = false
                onSignedIn()
            }.onFailure {
                _isLoading.value = false
                _message.value = "OTP galat hai ya expire ho gaya"
            }
        }
    }

    private fun onSignedIn() {
        // refreshProfile sets SIGNED_IN (profile exists) or REGISTER_NAME.
        refreshProfile()
        startFlows()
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
        _authStep.value = AuthStep.PHONE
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
}
