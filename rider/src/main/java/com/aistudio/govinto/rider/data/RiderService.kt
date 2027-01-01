package com.aistudio.govinto.rider.data

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Thrown when the customer-stated delivery OTP does not match. The
 *  ViewModel counts these per order and locks after a few tries. The OTP
 *  itself is never put in the message, model, UI or any log. */
class WrongDeliveryOtpException :
    IllegalArgumentException("Delivery OTP galat hai — customer se sahi OTP lekar phir try karein")

/** Thrown when the shopkeeper-stated pickup OTP does not match. */
class WrongPickupOtpException :
    IllegalArgumentException("Pickup OTP galat hai — dukaan-daar se sahi OTP lekar phir try karein")

/**
 * Firestore + email/password sign-in access for the rider app. Same Firebase
 * project as the customer and vendor apps (govinto-3b4ca), same
 * collections: "orders" (top-level) and "riders" (one document per rider,
 * id == Firebase uid). Firestore is the source of truth.
 *
 * Login is email/password only. Phone+OTP login was removed
 * 2026-12-11 (Firebase Phone Auth needs a billing account since
 * Sept 2024 and this project is on Spark), and Google Sign-In was
 * removed in v1.6 after PhonePe review found it not functional.
 * The rider document's "phone" is empty until the rider adds it
 * from Profile.
 *
 * Accounts are created by the team in the Firebase console — there
 * is deliberately NO in-app registration. An email login lands on
 * the uid -> riders/{uid} profile and approval flow: first login
 * creates the
 * profile with approved=false, and only an approved rider (console /
 * Admin) sees the PACKED order pool.
 *
 * Approval gate (round-3): the profile is created with approved=false
 * and the app can never change it — Rohit sets approved=true in the
 * Firebase console. The round-3 firestore.rules only let an approved
 * rider read/accept the PACKED pool. Before those rules are redeployed
 * the pool is technically readable, but the app still shows the
 * pending-approval state, so behaviour is the same either way and a
 * PERMISSION_DENIED never crashes or dead-ends the list.
 *
 * Self-accept model (user decision): the rider sees PACKED orders with no
 * rider yet and taps Accept — first come, first served (a transaction
 * refuses the accept if another rider took the order a moment earlier).
 * Pickup is PACKED -> OUT_FOR_DELIVERY, driven here: the shopkeeper
 * states the pickup OTP (shown only in the vendor app), the rider enters
 * it, and the same write stamps pickedUpAt (customer 30-min countdown).
 * Delivery is OUT_FOR_DELIVERY -> DELIVERED, driven here by verifying the
 * delivery OTP the customer states. Neither OTP is ever displayed by
 * this app — both are only verified.
 */
class RiderService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val ordersCollection = firestore.collection("orders")
    private val ridersCollection = firestore.collection("riders")

    val currentUid: String? get() = auth.currentUser?.uid
    /** Display name on the Firebase account, if it has one. */
    val currentDisplayName: String? get() = auth.currentUser?.displayName
    /** Email of the signed-in account (email/password login), if any. */
    val currentEmail: String? get() = auth.currentUser?.email

    /**
     * Email/password sign-in for the permanent reviewer/test rider
     * account. Sign-in ONLY — accounts are created by the team in the
     * Firebase console, never from the app, so this can never become
     * open registration. Throws FirebaseAuthException on bad
     * credentials; the ViewModel maps it to a Hindi message.
     */
    suspend fun signInWithEmail(email: String, password: String) {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    private fun requireUid(): String = auth.currentUser?.uid ?: error("Login required")

    fun signOut() = auth.signOut()

    // ---- Rider profile (collection "riders", id == uid) ----

    /** Batch plan: chal raha order ho tab bhi naye order ka
     *  notification dikhega — isliye ye hamesha false hai. Marker
     *  (activeOrderId/activeOrderIds) sirf jaankari ke liye hai. */
    suspend fun isBusy(): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        ridersCollection.document(uid).get().await()
        return false
    }

    suspend fun getMyProfile(): RiderProfile? {
        val uid = auth.currentUser?.uid ?: return null
        val doc = ridersCollection.document(uid).get().await()
        return if (doc.exists()) documentToProfile(doc) else null
    }

    /**
     * Live own-profile. Emits null when the document does not exist yet.
     * This is how an approval flip in the console reaches the app without
     * a restart. Errors close the flow; the ViewModel retries with
     * backoff and shows a retry action — never a terminal dead screen.
     */
    fun myProfileFlow(uid: String): Flow<RiderProfile?> = callbackFlow {
        val registration = ridersCollection.document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(
                    if (snapshot != null && snapshot.exists()) documentToProfile(snapshot)
                    else null
                )
            }
        awaitClose { registration.remove() }
    }

    /**
     * Create-or-rename the profile in one transaction. Create writes
     * approved=false (see RiderProfileLogic); re-save writes only
     * uid/name/updatedAt and can never overwrite approved, phone,
     * createdAt, isOnline or fcmToken.
     */
    suspend fun saveProfile(name: String): RiderProfile {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
            val ref = ridersCollection.document(uid)
            val doc = transaction.get(ref)
            if (doc.exists()) {
                transaction.update(ref, RiderProfileLogic.updateFields(uid, name, now))
                documentToProfile(doc).copy(name = name.trim(), updatedAt = now)
            } else {
                transaction.set(ref, RiderProfileLogic.createFields(uid, name, now))
                RiderProfile(
                    uid = uid, name = name.trim(), phone = "", approved = false,
                    isOnline = true, createdAt = now, updatedAt = now
                )
            }
        }.await()
    }

    suspend fun setOnline(isOnline: Boolean) {
        val uid = requireUid()
        ridersCollection.document(uid).update(
            mapOf("isOnline" to isOnline, "updatedAt" to System.currentTimeMillis())
        ).await()
    }

    /**
     * Adds/changes the rider's mobile number — a new rider's profile
     * starts with an empty phone.
     * 10 digits, stored as-is (no +91 prefix).
     */
    suspend fun updatePhone(phone10: String): RiderProfile {
        val uid = requireUid()
        val phone = phone10.filter { it.isDigit() }
        require(phone.length == 10) { "10 digit ka mobile number daalein" }
        ridersCollection.document(uid).update(
            mapOf("phone" to phone, "updatedAt" to System.currentTimeMillis())
        ).await()
        return getMyProfile() ?: error("Profile load nahi hui")
    }

    /**
     * Saves this device's FCM token on the rider's own document so the
     * poller can target this device. Only when the rider document already
     * exists — a token saved before registration must not create a
     * half-empty rider document.
     */
    suspend fun saveFcmToken(token: String) {
        val uid = auth.currentUser?.uid ?: return
        if (token.isBlank()) return
        val ref = ridersCollection.document(uid)
        if (!ref.get().await().exists()) return
        ref.update(
            mapOf("fcmToken" to token, "updatedAt" to System.currentTimeMillis())
        ).await()
    }

    /**
     * Fetches the CURRENT FCM token and saves it. Must be called after
     * login/profile load: FCM usually generates the token at install,
     * before any profile exists, and onNewToken may not fire again for
     * months (round-3 R-C4 — tokens were silently never saved).
     */
    suspend fun fetchAndSaveFcmToken() {
        val token = FirebaseMessaging.getInstance().token.await()
        saveFcmToken(token)
    }

    /**
     * Logout cleanup, called BEFORE sign-out while still authenticated:
     * stop pushes to this (possibly shared) device and mark offline.
     * Best-effort — the caller proceeds with sign-out either way.
     */
    suspend fun clearSessionData() {
        val uid = auth.currentUser?.uid ?: return
        val ref = ridersCollection.document(uid)
        if (!ref.get().await().exists()) return
        ref.update(
            mapOf(
                "fcmToken" to "",
                "isOnline" to false,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    private fun documentToProfile(doc: DocumentSnapshot): RiderProfile {
        return RiderProfile(
            uid = doc.id,
            name = strField(doc, "name"),
            phone = strField(doc, "phone"),
            // Missing approved (legacy profile) = not approved yet.
            approved = doc.get("approved") as? Boolean ?: false,
            isOnline = doc.get("isOnline") as? Boolean ?: true,
            fcmToken = strField(doc, "fcmToken"),
            createdAt = epochMillisField(doc, "createdAt") ?: System.currentTimeMillis(),
            updatedAt = epochMillisField(doc, "updatedAt") ?: System.currentTimeMillis()
        )
    }

    // ---- Orders ----

    /**
     * Live PACKED orders, newest first. The query constrains only
     * status==PACKED: under the round-3 rules that is provable for an
     * APPROVED rider (pool read = PACKED && approved), and assigned
     * orders are filtered out client-side. Sorted client-side — an
     * equality filter plus orderBy on another field would need a
     * composite Firestore index. Errors close the flow; the ViewModel
     * retries with backoff + a manual retry button.
     */
    fun availableOrdersFlow(): Flow<List<RiderOrder>> = callbackFlow {
        val registration = ordersCollection.whereEqualTo("status", OrderStatus.PACKED.name)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val orders = snapshot?.documents?.map { documentToOrder(it) }.orEmpty()
                    .filter { it.riderId.isBlank() }
                    .sortedByDescending { it.createdAt }
                trySend(orders)
            }
        awaitClose { registration.remove() }
    }

    /** Live orders accepted by (or delivered by) this rider, newest first. */
    fun myOrdersFlow(uid: String): Flow<List<RiderOrder>> = callbackFlow {
        val registration = ordersCollection.whereEqualTo("riderId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val orders = snapshot?.documents?.map { documentToOrder(it) }.orEmpty()
                    .sortedByDescending { it.createdAt }
                trySend(orders)
            }
        awaitClose { registration.remove() }
    }

    /** Shop phone for the stuck-order call button (shops are readable). */
    suspend fun getShopPhone(shopId: String): String {
        if (shopId.isBlank()) return ""
        val doc = firestore.collection("shops").document(shopId).get().await()
        if (!doc.exists()) return ""
        return strField(doc, "phone").ifBlank { strField(doc, "ownerPhone") }
    }

    /**
     * Shop GPS (shopLat/shopLng on shops/{shopId}) for the distance
     * display and the directions button; null when the shop has no GPS.
     */
    suspend fun getShopLocation(shopId: String): Pair<Double, Double>? {
        if (shopId.isBlank()) return null
        val doc = firestore.collection("shops").document(shopId).get().await()
        if (!doc.exists()) return null
        val lat = doubleField(doc, "shopLat") ?: doubleField(doc, "latitude")
        val lng = doubleField(doc, "shopLng") ?: doubleField(doc, "longitude")
        return if (lat != null && lng != null && lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
        ) lat to lng else null
    }

    /**
     * Accept an order (self-accept, first come first served). A transaction
     * refuses the accept if another rider took the order a moment earlier or
     * the order is no longer PACKED. Status stays PACKED — pickupOrder
     * moves it to OUT_FOR_DELIVERY after verifying the pickup OTP.
     * Batch delivery (Mala 2027-01-01): ek rider kai order accept kar
     * sakta hai. riders/{uid}.activeOrderIds me saare chal rahe order,
     * activeOrderId me sabse naya (purane app/sender ke liye).
     */
    suspend fun acceptOrder(orderId: String, riderName: String): RiderOrder {
        // Live rules abhi purane ho sakte hain (activeOrderIds list nahi
        // jaante) — pehle naye tareeke se, PERMISSION_DENIED par purane
        // single-marker tareeke se, taaki rules deploy se pehle bhi
        // pehla order accept ho jaye.
        return try {
            acceptOrderInternal(orderId, riderName, legacyMarker = false)
        } catch (e: Exception) {
            if (e.message?.contains("PERMISSION_DENIED") == true ||
                e.javaClass.simpleName.contains("FirebaseFirestoreException")
            ) acceptOrderInternal(orderId, riderName, legacyMarker = true)
            else throw e
        }
    }

    private suspend fun acceptOrderInternal(
        orderId: String, riderName: String, legacyMarker: Boolean
    ): RiderOrder {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
            val riderRef = ridersCollection.document(uid)
            val riderDoc = transaction.get(riderRef)
            val activeIds = (riderDoc.get("activeOrderIds") as? List<*>)
                ?.filterIsInstance<String>() ?: emptyList()
            require(activeIds.size < RiderOrderLogic.MAX_ACTIVE_ORDERS ||
                orderId in activeIds) {
                "Bahut zyada order chal rahe hain — pehle kuch deliver karo."
            }
            val ref = ordersCollection.document(orderId)
            val doc = transaction.get(ref)
            require(doc.exists()) { "Order not found" }
            val current = documentToOrder(doc)
            require(current.orderStatus == OrderStatus.PACKED) { "Order ab PACKED nahi hai" }
            require(current.riderId.isBlank()) { "Ye order kisi aur rider ne le liya" }
            transaction.update(
                ref,
                mapOf(
                    "riderId" to uid,
                    "riderName" to riderName.trim(),
                    "riderAcceptedAt" to now,
                    "updatedAt" to now
                )
            )
            transaction.update(
                riderRef,
                if (legacyMarker) mapOf(
                    "activeOrderId" to orderId,
                    "updatedAt" to now
                ) else mapOf(
                    "activeOrderId" to orderId,
                    "activeOrderIds" to (activeIds + orderId).distinct(),
                    "updatedAt" to now
                )
            )
            current.copy(riderId = uid, riderName = riderName.trim(), riderAcceptedAt = now, updatedAt = now)
        }.await()
    }

    /**
     * Release an accepted order back to the pool (still PACKED, still mine).
     * The rider can do this when they cannot reach the shop after all.
     */
    suspend fun releaseOrder(orderId: String): RiderOrder {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
            val riderRef = ridersCollection.document(uid)
            val riderDoc = transaction.get(riderRef)
            val ref = ordersCollection.document(orderId)
            val doc = transaction.get(ref)
            require(doc.exists()) { "Order not found" }
            val current = documentToOrder(doc)
            require(current.orderStatus == OrderStatus.PACKED) { "Order ab PACKED nahi hai" }
            require(current.riderId == uid) { "Ye order aapka nahi hai" }
            val remaining = ((riderDoc.get("activeOrderIds") as? List<*>)
                ?.filterIsInstance<String>() ?: emptyList()) - orderId
            transaction.update(
                ref,
                mapOf(
                    "riderId" to "",
                    "riderName" to "",
                    "riderAcceptedAt" to 0L,
                    "updatedAt" to now
                )
            )
            transaction.update(
                riderRef,
                if (riderDoc.get("activeOrderIds") == null) mapOf(
                    "activeOrderId" to (remaining.lastOrNull() ?: ""),
                    "updatedAt" to now
                ) else mapOf(
                    "activeOrderId" to (remaining.lastOrNull() ?: ""),
                    "activeOrderIds" to remaining,
                    "updatedAt" to now
                )
            )
            current.copy(riderId = "", riderName = "", riderAcceptedAt = 0L, updatedAt = now)
        }.await()
    }

    /**
     * Pickup, in ONE transaction: re-read the order, confirm it is still
     * mine and PACKED, verify the shopkeeper-stated pickup OTP, then write
     * status=OUT_FOR_DELIVERY + pickedUpAt + updatedAt. pickedUpAt starts
     * the customer's 30-minute countdown; an existing positive pickedUpAt
     * is never overwritten. Galat OTP par kuch nahi likhta.
     */
    suspend fun pickupOrder(orderId: String, otpEntered: String): RiderOrder {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
            val ref = ordersCollection.document(orderId)
            val doc = transaction.get(ref)
            require(doc.exists()) { "Order not found" }
            val current = documentToOrder(doc)
            require(current.riderId == uid) { "Ye order aapka nahi hai" }
            require(current.orderStatus == OrderStatus.PACKED) {
                "Order abhi PACKED nahi hai"
            }
            val pickupOtp = strField(doc, "pickupOtp")
            if (pickupOtp.isBlank() || otpEntered.trim() != pickupOtp) {
                throw WrongPickupOtpException()
            }
            val existingPickedUpAt = epochMillisField(doc, "pickedUpAt") ?: 0L
            val update = mutableMapOf<String, Any>(
                "status" to OrderStatus.OUT_FOR_DELIVERY.name,
                "updatedAt" to now
            )
            if (existingPickedUpAt <= 0L) update["pickedUpAt"] = now
            transaction.update(ref, update)
            current.copy(status = OrderStatus.OUT_FOR_DELIVERY.name, updatedAt = now)
        }.await()
    }

    /**
     * Mark delivered, in ONE transaction: re-read the order, confirm it is
     * still mine and OUT_FOR_DELIVERY, verify the customer-stated delivery
     * OTP, then write status+updatedAt (the only fields the rules allow
     * here — updatedAt doubles as the delivery time for earnings).
     * The OTP is compared inside the transaction and never leaves it.
     */
    suspend fun markDelivered(orderId: String, otpEntered: String): RiderOrder {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
            val riderRef = ridersCollection.document(uid)
            val riderDoc = transaction.get(riderRef)
            val ref = ordersCollection.document(orderId)
            val doc = transaction.get(ref)
            require(doc.exists()) { "Order not found" }
            val current = documentToOrder(doc)
            require(current.riderId == uid) { "Ye order aapka nahi hai" }
            require(current.orderStatus == OrderStatus.OUT_FOR_DELIVERY) {
                "Order abhi OUT_FOR_DELIVERY nahi hai"
            }
            val deliveryOtp = strField(doc, "deliveryOtp")
            if (deliveryOtp.isBlank() || otpEntered.trim() != deliveryOtp) {
                throw WrongDeliveryOtpException()
            }
            transaction.update(
                ref,
                mapOf("status" to OrderStatus.DELIVERED.name, "updatedAt" to now)
            )
            val remaining = ((riderDoc.get("activeOrderIds") as? List<*>)
                ?.filterIsInstance<String>() ?: emptyList()) - orderId
            transaction.update(
                riderRef,
                if (riderDoc.get("activeOrderIds") == null) mapOf(
                    "activeOrderId" to (remaining.lastOrNull() ?: ""),
                    "updatedAt" to now
                ) else mapOf(
                    "activeOrderId" to (remaining.lastOrNull() ?: ""),
                    "activeOrderIds" to remaining,
                    "updatedAt" to now
                )
            )
            current.copy(status = OrderStatus.DELIVERED.name, updatedAt = now)
        }.await()
    }

    // Tolerant field readers: getString/getLong THROW on a type mismatch
    // (e.g. a Double totalPaise), which inside a snapshot listener would
    // kill the flow. These return null/"" instead.
    private fun strField(doc: DocumentSnapshot, field: String): String =
        doc.get(field) as? String ?: ""

    private fun longField(doc: DocumentSnapshot, field: String): Long? =
        (doc.get(field) as? Number)?.toLong()

    private fun doubleField(doc: DocumentSnapshot, field: String): Double? =
        (doc.get(field) as? Number)?.toDouble()

    /** Epoch-ms fields kabhi Number, kabhi Firestore Timestamp/Date, kabhi
     *  seconds me aate hain — teeno padho, warna purana order "abhi ka"
     *  bankar list me sabse upar aa jata hai aur kamayi ka din bigadta hai. */
    private fun epochMillisField(doc: DocumentSnapshot, field: String): Long? =
        when (val raw = doc.get(field)) {
            is Timestamp -> raw.toDate().time
            is java.util.Date -> raw.time
            is Number -> {
                val value = raw.toLong()
                // 10-digit seconds ko ms banao; ms wale waise hi rakho.
                if (value in 1_000_000_000L..9_999_999_999L) value * 1000L else value
            }
            else -> null
        }

    @Suppress("UNCHECKED_CAST")
    fun documentToOrder(doc: DocumentSnapshot): RiderOrder {
        val items = (doc.get("items") as? List<*>)?.mapNotNull { raw ->
            (raw as? Map<String, Any>)?.let { map ->
                OrderItem(
                    nameEn = (map["nameEn"] as? String).orEmpty()
                        .ifBlank { map["name"] as? String ?: "" },
                    nameHi = map["nameHi"] as? String ?: "",
                    pricePaise = (map["pricePaise"] as? Number)?.toLong() ?: 0L,
                    quantity = ((map["quantity"] ?: map["qty"]) as? Number)?.toInt() ?: 1,
                    unit = map["unit"] as? String ?: ""
                )
            }
        }.orEmpty()
        val totalPaise = longField(doc, "totalPaise") ?: items.sumOf { it.totalPaise }
        val rawStatus = strField(doc, "status").ifBlank { OrderStatus.PLACED.name }
        val status = if (rawStatus == "NEW") OrderStatus.PLACED.name else rawStatus
        return RiderOrder(
            cloudId = doc.id,
            shopId = strField(doc, "shopId"),
            shopNameEn = strField(doc, "shopNameEn").ifBlank { strField(doc, "shopName") },
            shopNameHi = strField(doc, "shopNameHi"),
            shopPhone = strField(doc, "shopPhone").ifBlank { strField(doc, "ownerPhone") },
            customerUid = strField(doc, "customerUid"),
            customerName = strField(doc, "customerName"),
            customerPhone = strField(doc, "customerPhone"),
            deliveryAddress = strField(doc, "deliveryAddress")
                .ifBlank { strField(doc, "customerAddress") },
            items = items,
            subtotalPaise = longField(doc, "subtotalPaise") ?: 0L,
            deliveryFeePaise = longField(doc, "deliveryFeePaise") ?: 0L,
            smallOrderFeePaise = longField(doc, "smallOrderFeePaise") ?: 0L,
            totalPaise = totalPaise,
            paymentMethod = strField(doc, "paymentMethod"),
            deliveryDistanceKm = doubleField(doc, "deliveryDistanceKm"),
            deliveryLat = doubleField(doc, "deliveryLat"),
            deliveryLng = doubleField(doc, "deliveryLng"),
            customerLat = doubleField(doc, "customerLat"),
            customerLng = doubleField(doc, "customerLng"),
            shopLat = doubleField(doc, "shopLat"),
            shopLng = doubleField(doc, "shopLng"),
            status = status,
            riderId = strField(doc, "riderId"),
            riderName = strField(doc, "riderName"),
            riderAcceptedAt = longField(doc, "riderAcceptedAt") ?: 0L,
            createdAt = epochMillisField(doc, "createdAt") ?: System.currentTimeMillis(),
            updatedAt = epochMillisField(doc, "updatedAt") ?: System.currentTimeMillis()
        )
    }
}
