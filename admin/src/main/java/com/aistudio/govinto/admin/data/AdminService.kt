package com.aistudio.govinto.admin.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** One live collection stream: latest items + last listener error (if any).
 *  Errors are surfaced, never thrown — before the admin rules redeploy,
 *  orders/riders/users reads are permission-denied and the dashboard must
 *  show that state instead of crashing. */
data class StreamState<T>(
    val items: List<T> = emptyList(),
    val error: String? = null,
    val loaded: Boolean = false
)

/**
 * Firestore access for the admin app. Reads are snapshot listeners
 * (real-time dashboard); writes are the three management actions:
 * shop force open/close, rider approve/reject, order cancel + restock.
 * All of them need the round-4 admin rules deployed; until then the
 * writes fail with PERMISSION_DENIED and the UI shows the error.
 */
class AdminService(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    val currentUid: String? get() = auth.currentUser?.uid
    val currentEmail: String? get() = auth.currentUser?.email
    val currentName: String? get() = auth.currentUser?.displayName

    fun signOut() = auth.signOut()

    /**
     * Admin gate: true only when admins/{uid} exists. The doc is created
     * by Rohit in the Firebase console — rules make client create/update
     * impossible, so this can never be self-granted.
     */
    suspend fun isAdmin(uid: String): Boolean =
        firestore.collection("admins").document(uid).get().await().exists()

    fun shopsStream(): Flow<StreamState<AdminShop>> =
        collectionStream("shops") { documentToShop(it) }

    fun ridersStream(): Flow<StreamState<AdminRider>> =
        collectionStream("riders") { documentToRider(it) }

    fun ordersStream(): Flow<StreamState<AdminOrder>> =
        collectionStream("orders") { documentToOrder(it) }

    /** Blocked mobile numbers (doc id == phone, blocked == true). */
    fun blockedPhonesStream(): Flow<StreamState<String>> = callbackFlow {
        val registration = firestore.collection("blockedPhones")
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null ->
                        trySend(StreamState(error = error.message, loaded = true))
                    snapshot != null ->
                        trySend(
                            StreamState(
                                items = snapshot.documents
                                    .filter { it.getBoolean("blocked") == true }
                                    .map { it.id },
                                loaded = true
                            )
                        )
                }
            }
        awaitClose { registration.remove() }
    }

    /** Customer count (users collection size) — dashboard card only. */
    fun usersCountStream(): Flow<StreamState<Int>> = callbackFlow {
        val registration = firestore.collection("users")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    trySend(StreamState(items = listOf(-1), error = error.message, loaded = true))
                } else if (snapshot != null) {
                    trySend(StreamState(items = listOf(snapshot.size()), loaded = true))
                }
            }
        awaitClose { registration.remove() }
    }

    /** Product count for one shop (shop detail screen). */
    suspend fun productCount(shopId: String): Int =
        firestore.collection("shops").document(shopId)
            .collection("products").get().await().size()

    private fun <T> collectionStream(
        collection: String,
        map: (DocumentSnapshot) -> T
    ): Flow<StreamState<T>> = callbackFlow {
        val registration = firestore.collection(collection)
            .addSnapshotListener { snapshot, error ->
                when {
                    error != null ->
                        trySend(StreamState(error = error.message, loaded = true))
                    snapshot != null ->
                        trySend(
                            StreamState(
                                items = snapshot.documents.mapNotNull {
                                    runCatching { map(it) }.getOrNull()
                                },
                                loaded = true
                            )
                        )
                }
            }
        awaitClose { registration.remove() }
    }

    // ---- Management writes -------------------------------------------------

    /** Admin force open/close a shop (writes only isOpen + updatedAt). */
    suspend fun setShopOpen(shopId: String, open: Boolean) {
        firestore.collection("shops").document(shopId).update(
            mapOf<String, Any>(
                "isOpen" to open,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    /**
     * Block/unblock a customer (nakli/mazaak order — Rohit ka niyam).
     * Both flags are written in ONE batch: users/{uid}.blocked (this
     * ID) and blockedPhones/{phone}.blocked (this mobile, so a new
     * account with the same number still cannot order). The order doc
     * is the saboot: it carries customerUid + customerPhone + location.
     * Needs the round-5 rules deployed; until then PERMISSION_DENIED.
     */
    suspend fun setCustomerBlocked(order: AdminOrder, blocked: Boolean) {
        val now = System.currentTimeMillis()
        val batch = firestore.batch()
        if (order.customerUid.isNotBlank()) {
            batch.set(
                firestore.collection("users").document(order.customerUid),
                mapOf<String, Any>(
                    "blocked" to blocked,
                    "blockedAt" to now,
                    "blockedBy" to (currentUid ?: ""),
                    "updatedAt" to now
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
        }
        val phone = order.customerPhone.filter { it.isDigit() }.takeLast(10)
        if (phone.length == 10) {
            batch.set(
                firestore.collection("blockedPhones").document(phone),
                mapOf<String, Any>(
                    "blocked" to blocked,
                    "phone" to phone,
                    "customerUid" to order.customerUid,
                    "customerName" to order.customerName,
                    "blockedAt" to now,
                    "blockedBy" to (currentUid ?: ""),
                    "updatedAt" to now
                ),
                com.google.firebase.firestore.SetOptions.merge()
            )
        }
        require(order.customerUid.isNotBlank() || phone.length == 10) {
            "Customer ki ID/mobile order me nahi hai — block nahi ho sakta"
        }
        batch.commit().await()
    }

    /** Approve/reject a rider (writes only approved + updatedAt). */
    suspend fun setRiderApproved(riderId: String, approved: Boolean) {
        firestore.collection("riders").document(riderId).update(
            mapOf<String, Any>(
                "approved" to approved,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    /**
     * Cancel a PLACED/ACCEPTED order and put its stock back, in ONE
     * transaction — mirrors the vendor app's cancelOrder. PACKED can
     * never be cancelled (Rohit, 2026-12-11). The stockRestoredAt marker
     * is a separate write afterwards (rules allow it only on a
     * CANCELLED -> CANCELLED update); a marker denial is logged, not
     * fatal — the vendor reconciliation will set it later.
     */
    suspend fun cancelOrder(orderId: String) {
        val ref = firestore.collection("orders").document(orderId)
        val now = System.currentTimeMillis()
        firestore.runTransaction { tx ->
            val doc = tx.get(ref)
            require(doc.exists()) { "Order nahi mila" }
            val current = documentToOrder(doc)
            require(AdminLogic.canAdminCancel(current)) {
                if (current.orderStatus == OrderStatus.PACKED) {
                    "Packed order cancel nahi hoga"
                } else {
                    "Order ${current.status} se cancel nahi ho sakta — list refresh karein"
                }
            }
            val restock = AdminLogic.restockQuantities(current.items)
            // All reads before any write (Firestore transaction rule).
            val productRefs = restock.keys.map { productId ->
                firestore.collection("shops").document(current.shopId)
                    .collection("products").document(productId)
            }
            val productSnaps = productRefs.map { tx.get(it) }
            for ((index, entry) in restock.entries.withIndex()) {
                val snap = productSnaps[index]
                if (!snap.exists()) {
                    Log.w(TAG, "Restock skip: product ${entry.key} deleted (order $orderId)")
                    continue
                }
                val stock = snap.safeLong("stockQty") ?: snap.safeLong("stock") ?: 0L
                tx.update(
                    productRefs[index],
                    mapOf<String, Any>("stockQty" to stock + entry.value, "updatedAt" to now)
                )
            }
            tx.update(
                ref,
                mapOf<String, Any>("status" to OrderStatus.CANCELLED.name, "updatedAt" to now)
            )
            true
        }.await()
        runCatching {
            ref.update(mapOf("stockRestoredAt" to now, "updatedAt" to now)).await()
        }.onFailure {
            Log.w(TAG, "stockRestoredAt marker denied for $orderId; vendor reconciliation will retry", it)
        }
    }

    // ---- Defensive document parsing ---------------------------------------
    // Firestore data is written by three apps over time; never trust a
    // field's type. Same safe* helpers as the vendor service.

    private fun DocumentSnapshot.safeString(key: String): String =
        (get(key) as? String) ?: ""

    private fun DocumentSnapshot.safeLong(key: String): Long? = when (val v = get(key)) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }

    private fun DocumentSnapshot.safeDouble(key: String): Double? = when (val v = get(key)) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }

    private fun DocumentSnapshot.safeBoolean(key: String): Boolean? = when (val v = get(key)) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull()
        else -> null
    }

    private fun DocumentSnapshot.safeEpochMillis(key: String): Long? =
        safeLong(key) ?: (get(key) as? com.google.firebase.Timestamp)?.toDate()?.time

    @Suppress("UNCHECKED_CAST")
    fun documentToOrder(doc: DocumentSnapshot): AdminOrder {
        val items = (doc.get("items") as? List<*>)?.mapNotNull { raw ->
            (raw as? Map<String, Any>)?.let { map ->
                OrderItem(
                    productId = map["productId"] as? String ?: "",
                    // Canonical keys; legacy fallback name/qty (pre-CR-3).
                    nameEn = (map["nameEn"] as? String).orEmpty()
                        .ifBlank { map["name"] as? String ?: "" },
                    nameHi = map["nameHi"] as? String ?: "",
                    pricePaise = when (val p = map["pricePaise"]) {
                        is Number -> p.toLong()
                        is String -> p.toLongOrNull() ?: 0L
                        else -> 0L
                    },
                    quantity = when (val q = map["quantity"] ?: map["qty"]) {
                        is Number -> q.toInt()
                        is String -> q.toIntOrNull() ?: 1
                        else -> 1
                    },
                    unit = map["unit"] as? String ?: ""
                )
            }
        }.orEmpty()
        return AdminOrder(
            cloudId = doc.id,
            shopId = doc.safeString("shopId"),
            shopNameEn = doc.safeString("shopNameEn").ifBlank { doc.safeString("shopName") },
            shopNameHi = doc.safeString("shopNameHi"),
            customerUid = doc.safeString("customerUid"),
            customerName = doc.safeString("customerName"),
            customerPhone = doc.safeString("customerPhone"),
            deliveryAddress = doc.safeString("deliveryAddress")
                .ifBlank { doc.safeString("customerAddress") },
            items = items,
            subtotalPaise = doc.safeLong("subtotalPaise") ?: 0L,
            deliveryFeePaise = doc.safeLong("deliveryFeePaise") ?: 0L,
            totalPaise = doc.safeLong("totalPaise") ?: items.sumOf { it.totalPaise },
            paymentMethod = doc.safeString("paymentMethod"),
            deliveryDistanceKm = doc.safeDouble("deliveryDistanceKm"),
            deliveryLat = doc.safeDouble("deliveryLat"),
            deliveryLng = doc.safeDouble("deliveryLng"),
            status = doc.safeString("status").ifBlank { OrderStatus.PLACED.name },
            pickupOtp = doc.safeString("pickupOtp"),
            deliveryOtp = doc.safeString("deliveryOtp"),
            riderId = doc.safeString("riderId"),
            riderName = doc.safeString("riderName"),
            riderAcceptedAt = doc.safeEpochMillis("riderAcceptedAt") ?: 0L,
            stockRestoredAt = doc.safeEpochMillis("stockRestoredAt") ?: 0L,
            createdAt = doc.safeEpochMillis("createdAt") ?: 0L,
            updatedAt = doc.safeEpochMillis("updatedAt") ?: 0L
        )
    }

    fun documentToShop(doc: DocumentSnapshot): AdminShop = AdminShop(
        cloudId = doc.id,
        ownerUid = doc.safeString("ownerUid"),
        nameEn = doc.safeString("nameEn"),
        nameHi = doc.safeString("nameHi"),
        ownerName = doc.safeString("ownerName"),
        phone = doc.safeString("phone"),
        area = doc.safeString("area"),
        address = doc.safeString("address"),
        category = doc.safeString("category"),
        isOpen = doc.safeBoolean("isOpen") ?: false,
        shopLat = doc.safeDouble("shopLat"),
        shopLng = doc.safeDouble("shopLng"),
        deliveryRadiusKm = doc.safeDouble("deliveryRadiusKm") ?: 8.0,
        createdAt = doc.safeEpochMillis("createdAt") ?: 0L,
        updatedAt = doc.safeEpochMillis("updatedAt") ?: 0L
    )

    fun documentToRider(doc: DocumentSnapshot): AdminRider = AdminRider(
        uid = doc.id,
        name = doc.safeString("name"),
        phone = doc.safeString("phone"),
        email = doc.safeString("email"),
        approved = doc.safeBoolean("approved") ?: false,
        isOnline = doc.safeBoolean("isOnline") ?: false,
        createdAt = doc.safeEpochMillis("createdAt") ?: 0L,
        updatedAt = doc.safeEpochMillis("updatedAt") ?: 0L
    )

    private companion object {
        const val TAG = "AdminService"
    }
}
