package com.aistudio.govinto.rider.data

import android.app.Activity
import com.google.firebase.FirebaseException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

/**
 * Firestore + Phone Auth access for the rider app. Same Firebase project as
 * the customer and vendor apps (govinto-3b4ca), same collections: "orders"
 * (top-level) and "riders" (one document per rider, id == Firebase uid).
 * Firestore is the source of truth.
 *
 * Self-accept model (user decision): the rider sees PACKED orders with no
 * rider yet and taps Accept — first come, first served (a transaction
 * refuses the accept if another rider took the order a moment earlier).
 * Pickup is PACKED -> OUT_FOR_DELIVERY, driven by the VENDOR's handover in
 * the vendor app (the vendor verifies the pickup OTP the rider states).
 * Delivery is OUT_FOR_DELIVERY -> DELIVERED, driven here by verifying the
 * delivery OTP the customer states. The delivery OTP is NEVER displayed by
 * this app — it is only ever verified.
 */
class RiderService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val ordersCollection = firestore.collection("orders")
    private val ridersCollection = firestore.collection("riders")

    val currentUid: String? get() = auth.currentUser?.uid
    val currentPhone: String? get() = auth.currentUser?.phoneNumber

    private fun requireUid(): String = auth.currentUser?.uid ?: error("Login required")

    // ---- Phone + OTP login ----

    /**
     * Sends the OTP. The callbacks report code-sent (verificationId),
     * auto-verification (instant verification / auto-retrieval) and failure.
     * The Activity is needed by Play Services for the reCAPTCHA fallback.
     */
    fun sendOtp(
        activity: Activity,
        phone10: String,
        resendToken: PhoneAuthProvider.ForceResendingToken?,
        callbacks: PhoneAuthProvider.OnVerificationStateChangedCallbacks
    ) {
        val options = PhoneAuthOptions.newBuilder()
            .setPhoneNumber("+91$phone10")
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
            .apply { if (resendToken != null) setForceResendingToken(resendToken) }
            .build()
        PhoneAuthProvider.verifyPhoneNumber(options)
    }

    suspend fun signInWithCredential(credential: PhoneAuthCredential) {
        auth.signInWithCredential(credential).await()
    }

    fun signOut() = auth.signOut()

    // ---- Rider profile (collection "riders", id == uid) ----

    suspend fun getMyProfile(): RiderProfile? {
        val uid = auth.currentUser?.uid ?: return null
        val doc = ridersCollection.document(uid).get().await()
        return if (doc.exists()) documentToProfile(doc) else null
    }

    suspend fun saveProfile(name: String): RiderProfile {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "name" to name.trim(),
            "phone" to (currentPhone ?: ""),
            "isOnline" to true,
            "createdAt" to now,
            "updatedAt" to now
        )
        ridersCollection.document(uid).set(data, SetOptions.merge()).await()
        return RiderProfile(uid = uid, name = name.trim(), phone = currentPhone ?: "", isOnline = true, createdAt = now, updatedAt = now)
    }

    suspend fun setOnline(isOnline: Boolean) {
        val uid = requireUid()
        ridersCollection.document(uid).update(
            mapOf("isOnline" to isOnline, "updatedAt" to System.currentTimeMillis())
        ).await()
    }

    /**
     * Saves this device's FCM token on the rider's own document so a future
     * sender can target this device. Only when the rider document already
     * exists — a token saved before registration must not create a
     * half-empty rider document.
     */
    suspend fun saveFcmToken(token: String) {
        val uid = auth.currentUser?.uid ?: return
        val ref = ridersCollection.document(uid)
        if (!ref.get().await().exists()) return
        ref.update(
            mapOf("fcmToken" to token, "updatedAt" to System.currentTimeMillis())
        ).await()
    }

    private fun documentToProfile(doc: DocumentSnapshot): RiderProfile {
        return RiderProfile(
            uid = doc.id,
            name = doc.getString("name").orEmpty(),
            phone = doc.getString("phone").orEmpty(),
            isOnline = doc.getBoolean("isOnline") ?: true,
            fcmToken = doc.getString("fcmToken").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
        )
    }

    // ---- Orders ----

    /**
     * Live PACKED orders, newest first. Sorted client-side: an equality
     * filter plus orderBy on another field would need a composite Firestore
     * index, and a missing index fails the listener at runtime. Orders that
     * already have a rider are filtered out client-side (the rules also
     * hide them from this rider).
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
    fun myOrdersFlow(): Flow<List<RiderOrder>> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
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

    suspend fun getOrder(orderId: String): RiderOrder? {
        val doc = ordersCollection.document(orderId).get().await()
        return if (doc.exists()) documentToOrder(doc) else null
    }

    /**
     * Accept an order (self-accept, first come first served). A transaction
     * refuses the accept if another rider took the order a moment earlier or
     * the order is no longer PACKED. Status stays PACKED — the vendor's
     * handover moves it to OUT_FOR_DELIVERY after verifying the pickup OTP.
     */
    suspend fun acceptOrder(orderId: String, riderName: String): RiderOrder {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        return firestore.runTransaction { transaction ->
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
            val ref = ordersCollection.document(orderId)
            val doc = transaction.get(ref)
            require(doc.exists()) { "Order not found" }
            val current = documentToOrder(doc)
            require(current.orderStatus == OrderStatus.PACKED) { "Order ab PACKED nahi hai" }
            require(current.riderId == uid) { "Ye order aapka nahi hai" }
            transaction.update(
                ref,
                mapOf(
                    "riderId" to "",
                    "riderName" to "",
                    "riderAcceptedAt" to 0L,
                    "updatedAt" to now
                )
            )
            current.copy(riderId = "", riderName = "", riderAcceptedAt = 0L, updatedAt = now)
        }.await()
    }

    /**
     * Mark delivered. The customer must state the delivery OTP — the rider
     * types what the customer says, and it is verified here against the
     * order's deliveryOtp. The OTP is NEVER shown by this app.
     */
    suspend fun markDelivered(orderId: String, otpEntered: String): RiderOrder {
        val uid = requireUid()
        val ref = ordersCollection.document(orderId)
        val doc = ref.get().await()
        val current = documentToOrder(doc)
        require(current.riderId == uid) { "Ye order aapka nahi hai" }
        require(current.orderStatus == OrderStatus.OUT_FOR_DELIVERY) { "Order abhi OUT_FOR_DELIVERY nahi hai" }
        val deliveryOtp = doc.getString("deliveryOtp").orEmpty()
        require(deliveryOtp.isNotBlank() && otpEntered.trim() == deliveryOtp) {
            "Delivery OTP galat hai — customer se sahi OTP lekar phir try karein"
        }
        val now = System.currentTimeMillis()
        ref.update(mapOf("status" to OrderStatus.DELIVERED.name, "updatedAt" to now)).await()
        return current.copy(status = OrderStatus.DELIVERED.name, updatedAt = now)
    }

    @Suppress("UNCHECKED_CAST")
    fun documentToOrder(doc: DocumentSnapshot): RiderOrder {
        val items = (doc.get("items") as? List<*>)?.mapNotNull { raw ->
            (raw as? Map<String, Any>)?.let { map ->
                OrderItem(
                    nameEn = (map["nameEn"] as? String).orEmpty()
                        .ifBlank { map["name"] as? String ?: "" },
                    nameHi = map["nameHi"] as? String ?: "",
                    pricePaise = when (val p = map["pricePaise"]) {
                        is Long -> p
                        is Number -> p.toLong()
                        else -> 0L
                    },
                    quantity = when (val q = map["quantity"] ?: map["qty"]) {
                        is Long -> q.toInt()
                        is Number -> q.toInt()
                        else -> 1
                    },
                    unit = map["unit"] as? String ?: ""
                )
            }
        }.orEmpty()
        val totalPaise = doc.getLong("totalPaise")
            ?: items.sumOf { it.totalPaise }
        val rawStatus = doc.getString("status") ?: OrderStatus.PLACED.name
        val status = if (rawStatus == "NEW") OrderStatus.PLACED.name else rawStatus
        return RiderOrder(
            cloudId = doc.id,
            shopId = doc.getString("shopId").orEmpty(),
            shopNameEn = (doc.getString("shopNameEn") ?: doc.getString("shopName")).orEmpty(),
            shopNameHi = doc.getString("shopNameHi").orEmpty(),
            customerUid = doc.getString("customerUid").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            deliveryAddress = (doc.getString("deliveryAddress") ?: doc.getString("customerAddress")).orEmpty(),
            items = items,
            totalPaise = totalPaise,
            status = status,
            pickupOtp = doc.getString("pickupOtp").orEmpty(),
            riderId = doc.getString("riderId").orEmpty(),
            riderName = doc.getString("riderName").orEmpty(),
            riderAcceptedAt = doc.getLong("riderAcceptedAt") ?: 0L,
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
        )
    }
}
