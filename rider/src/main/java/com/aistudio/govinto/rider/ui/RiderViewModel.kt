package com.aistudio.govinto.rider.ui

import android.app.Activity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aistudio.govinto.rider.data.OrderStatus
import com.aistudio.govinto.rider.data.OtpAttemptLimiter
import com.aistudio.govinto.rider.data.PriceFormat
import com.aistudio.govinto.rider.data.RiderOrder
import com.aistudio.govinto.rider.data.RiderOrderLogic
import com.aistudio.govinto.rider.data.RiderProfile
import com.aistudio.govinto.rider.data.RiderService
import com.aistudio.govinto.rider.data.WrongDeliveryOtpException
import com.aistudio.govinto.rider.data.WrongPickupOtpException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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

    /** True while an accept/release/deliver call is in flight. */
    private val _actionInFlight = MutableStateFlow(false)
    val actionInFlight: StateFlow<Boolean> = _actionInFlight.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    // Listener errors, shown with a "phir try karein" button. The
    // collectors also auto-retry with backoff — an error is never a
    // terminal dead list (round-3 R-M2).
    private val _poolError = MutableStateFlow<String?>(null)
    val poolError: StateFlow<String?> = _poolError.asStateFlow()

    private val _myOrdersError = MutableStateFlow<String?>(null)
    val myOrdersError: StateFlow<String?> = _myOrdersError.asStateFlow()

    private val _profileError = MutableStateFlow<String?>(null)
    val profileError: StateFlow<String?> = _profileError.asStateFlow()

    /** Bumped whenever OTP attempt counts change, so the UI re-reads them. */
    private val _otpAttemptsVersion = MutableStateFlow(0)
    val otpAttemptsVersion: StateFlow<Int> = _otpAttemptsVersion.asStateFlow()

    private val otpLimiter = OtpAttemptLimiter()

    // Upar se slide hone wala order popup (sirf teen mauke: naya pool
    // order, accept confirm, cancel). Dedupe + pehla-load baseline
    // yahin hai taaki app khulte purane orders par popup na aaye aur
    // ek hi order par dobara popup na baje.
    private val _popup = MutableStateFlow<OrderPopup?>(null)
    val popup: StateFlow<OrderPopup?> = _popup.asStateFlow()
    private var popupSeq = 0L
    private var sessionStartMs = 0L
    private var poolBaselineDone = false
    private val seenPoolOrderIds = mutableSetOf<String>()
    private var myOrdersBaselineDone = false
    private val myOrderStatuses = mutableMapOf<String, OrderStatus>()

    // Collector lifecycle (round-3 R-M3): one Job per flow, cancelled on
    // sign-out / session change, and every write is uid-scoped so a
    // previous rider's collector can never overwrite the next rider's
    // state after logout + login-as-other.
    private var sessionUid: String? = null
    private var profileJob: Job? = null
    private var poolJob: Job? = null
    private var myOrdersJob: Job? = null

    val isApproved: Boolean get() = _profile.value?.approved == true

    fun otpAttemptsLeft(orderId: String): Int = otpLimiter.attemptsLeft(orderId)
    fun otpLocked(orderId: String): Boolean = otpLimiter.isLocked(orderId)

    // Earnings estimates (base + distance bonus; see RiderOrderLogic).
    val todayDeliveredCount: Int
        get() = RiderOrderLogic.deliveredCountIn(
            _myOrders.value, RiderOrderLogic.startOfDayMs(System.currentTimeMillis())
        )
    val todayEarningsPaise: Long
        get() = RiderOrderLogic.earningsEstimatePaise(
            _myOrders.value, RiderOrderLogic.startOfDayMs(System.currentTimeMillis())
        )
    val totalDeliveredCount: Int get() = RiderOrderLogic.deliveredCountIn(_myOrders.value)
    val totalEarningsPaise: Long
        get() = RiderOrderLogic.earningsEstimatePaise(_myOrders.value)

    init {
        // Already-logged-in restart: restore the session AND refresh the FCM
        // token, so a rotated/previously-unsaved token is re-saved without
        // needing a fresh login.
        service.currentUid?.let { uid ->
            startSession(uid)
            saveFcmTokenSoon()
        }
    }

    fun clearMessage() {
        _message.value = null
    }

    // ---- Session / collectors ----

    /**
     * Starts (or restarts) all collectors for [uid]. Safe to call again:
     * previous jobs are cancelled first, so collectors never accumulate.
     * The pool collector runs only for an approved rider — before the
     * round-3 rules are redeployed the pool would be readable anyway,
     * but the pending-approval state is shown either way; after redeploy
     * an unapproved rider would only get PERMISSION_DENIED.
     */
    private fun startSession(uid: String) {
        sessionUid = uid
        resetPopupTracking()
        profileJob?.cancel()
        myOrdersJob?.cancel()
        poolJob?.cancel()
        poolJob = null

        profileJob = collectWithRetry(
            flow = { service.myProfileFlow(uid) },
            onError = { _profileError.value = it },
            onValue = { found ->
                _profileError.value = null
                if (found != null) {
                    _profile.value = found
                    if (_authStep.value == AuthStep.REGISTER_NAME) {
                        _authStep.value = AuthStep.SIGNED_IN
                    }
                    syncPoolCollector(uid, found.approved)
                } else if (_authStep.value == AuthStep.SIGNED_IN) {
                    // Signed in but no profile document yet (e.g. app was
                    // closed before the name was saved) — ask for the name.
                    _authStep.value = AuthStep.REGISTER_NAME
                }
            }
        )
        myOrdersJob = collectWithRetry(
            flow = { service.myOrdersFlow(uid) },
            onError = { _myOrdersError.value = it },
            onValue = { orders -> onMyOrders(uid, orders) }
        )
        // If we already know this rider is approved, start the pool now;
        // otherwise the profile collector starts it when approval lands.
        if (_profile.value?.uid == uid && _profile.value?.approved == true) {
            syncPoolCollector(uid, approved = true)
        }
    }

    private fun syncPoolCollector(uid: String, approved: Boolean) {
        if (sessionUid != uid) return
        if (approved && RiderOrderLogic.canAcceptMore(_myOrders.value)) {
            if (poolJob?.isActive == true) return
            poolJob = collectWithRetry(
                flow = { service.availableOrdersFlow() },
                onError = { _poolError.value = it },
                onValue = { orders -> onPoolOrders(orders) }
            )
        } else {
            poolJob?.cancel()
            poolJob = null
            _availableOrders.value = emptyList()
            _poolError.value = null
        }
    }

    /**
     * Collects [flow] forever (until cancelled), retrying with backoff
     * after any error. Writes are dropped if the session uid changed.
     */
    private fun <T> collectWithRetry(
        flow: () -> Flow<T>,
        onError: (String) -> Unit,
        onValue: (T) -> Unit
    ): Job {
        val uid = sessionUid
        return viewModelScope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                try {
                    flow().collect { value ->
                        if (sessionUid == uid) {
                            backoffMs = 2_000L
                            onValue(value)
                        }
                    }
                    // Flow completed without error (should not happen for
                    // snapshot listeners) — treat like a retryable end.
                    if (sessionUid == uid) onError("Connection band ho gaya — phir try karein.")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (sessionUid == uid) onError(listenerErrorText(e))
                }
                delay(backoffMs)
                backoffMs = minOf(backoffMs * 2, 30_000L)
            }
        }
    }

    private fun listenerErrorText(e: Exception): String {
        val code = (e as? FirebaseFirestoreException)?.code
        return if (code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
            "Permission nahi mili. Agar approval abhi pending hai to pehle approval ka " +
                "intezaar karein, phir 'Phir try karein' dabayein."
        } else {
            "Load nahi hua — internet check karke 'Phir try karein' dabayein."
        }
    }

    /** Manual retry buttons: restart the collector right away. */
    fun retryPool() {
        val uid = sessionUid ?: return
        _poolError.value = null
        poolJob?.cancel()
        poolJob = null
        syncPoolCollector(uid, approved = isApproved)
    }

    fun retryMyOrders() {
        val uid = sessionUid ?: return
        _myOrdersError.value = null
        // Restart only the my-orders collector.
        myOrdersJob?.cancel()
        myOrdersJob = collectWithRetry(
            flow = { service.myOrdersFlow(uid) },
            onError = { _myOrdersError.value = it },
            onValue = { orders -> onMyOrders(uid, orders) }
        )
    }

    fun retryProfile() {
        val uid = sessionUid ?: return
        _profileError.value = null
        profileJob?.cancel()
        profileJob = collectWithRetry(
            flow = { service.myProfileFlow(uid) },
            onError = { _profileError.value = it },
            onValue = { found ->
                _profileError.value = null
                if (found != null) {
                    _profile.value = found
                    syncPoolCollector(uid, found.approved)
                }
            }
        )
    }

    private fun stopSession() {
        sessionUid = null
        _popup.value = null
        resetPopupTracking()
        profileJob?.cancel(); profileJob = null
        poolJob?.cancel(); poolJob = null
        myOrdersJob?.cancel(); myOrdersJob = null
    }

    private fun saveFcmTokenSoon() {
        // Best-effort: a token failure must never block login.
        viewModelScope.launch { runCatching { service.fetchAndSaveFcmToken() } }
    }

    // ---- Google Sign-In (like the vendor app) ----

    /**
     * Google Sign-In via Credential Manager. On success: if the rider
     * already has a profile, go straight in; otherwise create the profile
     * from the Google account's display name when it has one, or ask for
     * a name (REGISTER_NAME). A profile LOAD failure is not "no profile"
     * (round-3 R-M6) — it shows an error and creates nothing.
     */
    fun signInWithGoogle(activity: Activity) {
        if (_isLoading.value) return
        _isLoading.value = true
        viewModelScope.launch {
            val result = GoogleAuthHelper(activity).signIn()
            result.onFailure {
                _isLoading.value = false
                _message.value = "Google login nahi hua: ${it.message}"
                return@launch
            }
            val uid = service.currentUid
            if (uid == null) {
                _isLoading.value = false
                _message.value = "Google login nahi hua — phir try karein."
                return@launch
            }
            val googleName = result.getOrNull()?.displayName?.trim().orEmpty()
            finishSignIn(uid, googleName)
        }
    }

    /**
     * Email/password sign-in for the permanent reviewer/test rider
     * account (PhonePe review). Sign-in ONLY: the account is created
     * by the team in the Firebase console — the app never registers a
     * new account. After sign-in this runs the exact same
     * profile-load/approval flow as Google login, so a first email
     * login creates riders/{uid} with approved=false and a
     * pre-approved test rider (approved=true set in console/Admin)
     * goes straight to the PACKED order pool.
     */
    fun signInWithEmail(email: String, password: String) {
        if (_isLoading.value) return
        val cleanEmail = email.trim()
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
            _message.value = "Sahi email daalein — jaise naam@example.com"
            return
        }
        if (password.isEmpty()) {
            _message.value = "Password daalein"
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            val result = runCatching { service.signInWithEmail(cleanEmail, password) }
            result.onFailure {
                _isLoading.value = false
                _message.value = emailLoginErrorText(it)
                return@launch
            }
            val uid = service.currentUid
            if (uid == null) {
                _isLoading.value = false
                _message.value = "Email login nahi hua — phir try karein."
                return@launch
            }
            // Console-created accounts usually have no display name, so
            // derive one from the email: first login must still create
            // the approved=false profile, exactly like Google flow,
            // instead of stopping at the name screen.
            val suggestedName = service.currentDisplayName?.trim()
                ?.takeIf { it.length >= 2 }
                ?: nameFromEmail(cleanEmail)
            finishSignIn(uid, suggestedName)
        }
    }

    /** "test.rider@example.com" -> "Test Rider"; never shorter than 2. */
    private fun nameFromEmail(email: String): String {
        val derived = email.substringBefore("@")
            .replace(Regex("[._\\-+]+"), " ")
            .trim()
            .split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
        return if (derived.length >= 2) derived else "GoVinto Rider"
    }

    /** Hindi message for a failed email login; never reveals whether
     *  the email or the password was the wrong one. */
    private fun emailLoginErrorText(error: Throwable): String {
        val code = (error as? FirebaseAuthException)?.errorCode
        return when (code) {
            "ERROR_INVALID_EMAIL" ->
                "Email sahi nahi lag raha — check karke phir daalein."
            "ERROR_USER_NOT_FOUND", "ERROR_WRONG_PASSWORD",
            "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS" ->
                "Email ya password galat hai — check karke phir try karein."
            "ERROR_USER_DISABLED" ->
                "Ye account band hai — GoVinto team se sampark karein."
            "ERROR_TOO_MANY_REQUESTS" ->
                "Bahut baar galat try hua — thodi der ruk kar phir try karein."
            "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email login abhi chalu nahi hai — GoVinto team se sampark karein."
            else ->
                "Email login nahi hua — internet check karke phir try karein."
        }
    }

    /**
     * Shared post-login flow for Google AND email sign-in: load the
     * riders/{uid} profile; if it exists go straight in (an approved
     * rider's pool collector starts in startSession); if not, create
     * it with approved=false from [suggestedName], or ask for a name
     * when there is no usable one. A profile LOAD failure is not "no
     * profile" — it shows an error and creates nothing.
     */
    private suspend fun finishSignIn(uid: String, suggestedName: String) {
        val found = runCatching { service.getMyProfile() }
        found.onFailure {
            _isLoading.value = false
            _message.value =
                "Profile load nahi hui — internet check karke phir login try karein."
            return
        }
        val existing = found.getOrNull()
        if (existing != null) {
            _profile.value = existing
            _authStep.value = AuthStep.SIGNED_IN
            _isLoading.value = false
            startSession(uid)
            saveFcmTokenSoon()
            return
        }
        if (suggestedName.length >= 2) {
            runCatching { service.saveProfile(suggestedName) }
                .onSuccess {
                    _profile.value = it
                    _authStep.value = AuthStep.SIGNED_IN
                    _message.value =
                        "Namaste, ${it.name}! Profile ban gayi — ab approval ka intezaar karein."
                    startSession(uid)
                    saveFcmTokenSoon()
                }
                .onFailure { _message.value = "Profile save nahi hui: ${it.message}" }
            _isLoading.value = false
        } else {
            // Account has no usable display name — ask for one.
            _authStep.value = AuthStep.REGISTER_NAME
            _isLoading.value = false
        }
    }

    fun registerName(name: String) {
        if (name.trim().length < 2) {
            _message.value = "Apna naam daalein"
            return
        }
        val uid = service.currentUid
        if (uid == null) {
            _authStep.value = AuthStep.LOGIN
            return
        }
        _isLoading.value = true
        viewModelScope.launch {
            runCatching { service.saveProfile(name) }
                .onSuccess {
                    _profile.value = it
                    _authStep.value = AuthStep.SIGNED_IN
                    _message.value =
                        "Namaste, ${it.name}! Profile ban gayi — ab approval ka intezaar karein."
                    startSession(uid)
                    saveFcmTokenSoon()
                }
                .onFailure { _message.value = "Profile save nahi hui: ${it.message}" }
            _isLoading.value = false
        }
    }

    fun signOut() {
        // Clear token + go offline BEFORE sign-out (still authenticated),
        // stop every collector, then sign out. Best-effort cleanup.
        stopSession()
        viewModelScope.launch {
            runCatching { service.clearSessionData() }
            service.signOut()
            _profile.value = null
            _availableOrders.value = emptyList()
            _myOrders.value = emptyList()
            _poolError.value = null
            _myOrdersError.value = null
            _profileError.value = null
            otpLimiter.resetAll()
            _otpAttemptsVersion.value++
            _authStep.value = AuthStep.LOGIN
        }
    }

    // ---- Order popup (naya order / accept / cancel) ----

    fun dismissPopup(id: Long) {
        if (_popup.value?.id == id) _popup.value = null
    }

    private fun resetPopupTracking() {
        sessionStartMs = System.currentTimeMillis()
        poolBaselineDone = false
        seenPoolOrderIds.clear()
        myOrdersBaselineDone = false
        myOrderStatuses.clear()
    }

    private fun showPopup(kind: PopupKind, title: String, body: String) {
        _popup.value = OrderPopup(id = ++popupSeq, kind = kind, title = title, body = body)
    }

    /** "Dukaan ka naam • ₹250 • 2.3 km door" — jo jaankari hai wahi. */
    private fun orderSummary(order: RiderOrder): String {
        val parts = mutableListOf(order.shopName.ifBlank { "Dukaan" })
        if (order.totalPaise > 0) parts += PriceFormat.formatPaise(order.totalPaise)
        RiderOrderLogic.formatDistanceKm(RiderOrderLogic.effectiveDistanceKm(order))
            ?.let { parts += "$it door" }
        return parts.joinToString(" • ")
    }

    /**
     * Pool ki har update: pehli load sirf baseline (purane orders par
     * popup nahi); uske baad jo order pehli baar dikhe wahi "naya".
     * Pool sirf approved + busy-na-ho par chalta hai, phir bhi online
     * aur canAcceptMore dobara check — busy/offline rider ko popup
     * bilkul nahi. Session se pehle bane order (createdAt purana) par
     * bhi popup nahi, chahe pehli snapshot khaali aayi ho.
     */
    private fun onPoolOrders(orders: List<RiderOrder>) {
        _poolError.value = null
        if (!poolBaselineDone) {
            orders.forEach { if (it.cloudId.isNotBlank()) seenPoolOrderIds.add(it.cloudId) }
            poolBaselineDone = true
        } else {
            val fresh = orders.filter {
                it.cloudId.isNotBlank() && seenPoolOrderIds.add(it.cloudId) &&
                    it.createdAt >= sessionStartMs - 60_000L
            }
            if (fresh.isNotEmpty() && _profile.value?.isOnline == true &&
                RiderOrderLogic.canAcceptMore(_myOrders.value)
            ) {
                val extra = if (fresh.size > 1) " • +${fresh.size - 1} aur order" else ""
                showPopup(
                    PopupKind.NEW_ORDER,
                    "Naya order aaya!",
                    orderSummary(fresh.first()) + extra
                )
            }
        }
        _availableOrders.value = orders
    }

    /**
     * Mere orders ki har update: pehli load baseline; uske baad kisi
     * jaane-pehchane order ka status CANCELLED ho jaye to popup.
     * Busy rider ko naye order dikhte hi nahi — pool band.
     */
    private fun onMyOrders(uid: String, orders: List<RiderOrder>) {
        _myOrdersError.value = null
        if (!myOrdersBaselineDone) {
            orders.forEach {
                if (it.cloudId.isNotBlank()) myOrderStatuses[it.cloudId] = it.orderStatus
            }
            myOrdersBaselineDone = true
        } else {
            var cancelled: RiderOrder? = null
            orders.forEach { order ->
                if (order.cloudId.isBlank()) return@forEach
                val previous = myOrderStatuses[order.cloudId]
                if (previous != null && previous != OrderStatus.CANCELLED &&
                    order.orderStatus == OrderStatus.CANCELLED
                ) {
                    cancelled = order
                }
                myOrderStatuses[order.cloudId] = order.orderStatus
            }
            cancelled?.let {
                showPopup(PopupKind.CANCELLED, "Order cancel ho gaya", orderSummary(it))
            }
        }
        _myOrders.value = orders
        syncPoolCollector(uid, approved = isApproved)
    }

    // ---- Orders ----

    fun acceptOrder(order: RiderOrder) {
        val profile = _profile.value
        if (profile == null || profile.name.isBlank()) {
            _message.value = "Pehle profile me naam daalein"
            return
        }
        if (!profile.approved) {
            _message.value = "Approval pending hai — approval ke baad hi order le sakte hain."
            return
        }
        if (!RiderOrderLogic.canAcceptMore(_myOrders.value)) {
            _message.value = "Pehle ye order pura karo — chal raha order deliver " +
                "kiye bina dusra order accept nahi hoga."
            return
        }
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.acceptOrder(order.cloudId, profile.name) }
                .onSuccess { accepted ->
                    showPopup(
                        PopupKind.ACCEPTED,
                        "Order accept ho gaya",
                        orderSummary(accepted) +
                            "\nDukaan-daar se pickup OTP lekar app me daalein."
                    )
                }
                .onFailure { _message.value = "Accept nahi hua: ${it.message}" }
            _actionInFlight.value = false
        }
    }

    fun releaseOrder(order: RiderOrder) {
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.releaseOrder(order.cloudId) }
                .onSuccess { _message.value = "Order wapas pool me chhod diya." }
                .onFailure { _message.value = "Chhod nahi paye: ${it.message}" }
            _actionInFlight.value = false
        }
    }

    fun pickupOrder(order: RiderOrder, otp: String) {
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.pickupOrder(order.cloudId, otp) }
                .onSuccess {
                    _message.value = "Samaan mil gaya — ab customer ko deliver karein. " +
                        "Customer ka 30 minute ka samay shuru ho gaya hai."
                }
                .onFailure { e ->
                    _message.value = if (e is WrongPickupOtpException) {
                        "Pickup OTP galat hai — dukaan-daar se sahi OTP lekar phir try karein."
                    } else {
                        "Pickup nahi hua: ${e.message}"
                    }
                }
            _actionInFlight.value = false
        }
    }

    fun markDelivered(order: RiderOrder, otp: String) {
        if (otpLimiter.isLocked(order.cloudId)) {
            _message.value = "Bahut baar galat OTP dala — ye order ab app se deliver nahi hoga. " +
                "Customer aur dukaan ko call karke madad lein."
            return
        }
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.markDelivered(order.cloudId, otp) }
                .onSuccess {
                    otpLimiter.reset(order.cloudId)
                    _otpAttemptsVersion.value++
                    _message.value = "Delivered! Andaaz kamayi " +
                        "${PriceFormat.formatPaise(RiderOrderLogic.feeEstimatePaise(order))} judi."
                }
                .onFailure { e ->
                    if (e is WrongDeliveryOtpException) {
                        val left = otpLimiter.recordWrong(order.cloudId)
                        _otpAttemptsVersion.value++
                        _message.value = if (left > 0) {
                            "Delivery OTP galat hai — $left try aur bache hain. " +
                                "Customer se sahi OTP lekar phir try karein."
                        } else {
                            "Bahut baar galat OTP dala — ye order ab app se deliver nahi hoga. " +
                                "Customer aur dukaan ko call karke madad lein."
                        }
                    } else {
                        _message.value = "Deliver nahi hua: ${e.message}"
                    }
                }
            _actionInFlight.value = false
        }
    }

    /** Shop phone for the call-shop button; "" when unknown. */
    suspend fun shopPhone(order: RiderOrder): String {
        if (order.shopPhone.isNotBlank()) return order.shopPhone
        return runCatching { service.getShopPhone(order.shopId) }.getOrDefault("")
    }

    /** Shop GPS for distance/directions; null when unknown. */
    suspend fun shopLocation(order: RiderOrder): Pair<Double, Double>? {
        if (order.shopLat != null && order.shopLng != null) {
            return order.shopLat to order.shopLng
        }
        return runCatching { service.getShopLocation(order.shopId) }.getOrNull()
    }

    fun setOnline(isOnline: Boolean) {
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.setOnline(isOnline) }
                .onSuccess {
                    _profile.value = _profile.value?.copy(isOnline = isOnline)
                    _message.value = if (isOnline) "Aap Online hain — naye order ke notification aayenge."
                    else "Aap Offline hain — naye order ke notification nahi aayenge."
                }
                .onFailure { _message.value = "Online status badal nahi paya: ${it.message}" }
            _actionInFlight.value = false
        }
    }

    /** Adds/changes the mobile number — Google Sign-In carries no phone. */
    fun updatePhone(phone10: String) {
        val phone = phone10.filter { it.isDigit() }
        if (phone.length != 10) {
            _message.value = "10 digit ka mobile number daalein"
            return
        }
        if (_actionInFlight.value) return
        _actionInFlight.value = true
        viewModelScope.launch {
            runCatching { service.updatePhone(phone) }
                .onSuccess {
                    _profile.value = it
                    _message.value = "Mobile number jud gaya."
                }
                .onFailure { _message.value = "Mobile jud nahi paya: ${it.message}" }
            _actionInFlight.value = false
        }
    }
}
