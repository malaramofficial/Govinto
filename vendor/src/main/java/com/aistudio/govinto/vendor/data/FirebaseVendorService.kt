package com.aistudio.govinto.vendor.data

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore access for the shopkeeper app. Same Firebase project as the
 * customer app (govinto-3b4ca), same collections: "shops",
 * "shops/{shopId}/products" and top-level "orders". Firestore is the source
 * of truth; Room only caches what the listener delivers.
 *
 * Closed-app notifications: VendorMessagingService (FCM client) shows a
 * notification when a push arrives and saves the device token on the shop
 * document ("fcmToken"). The SERVER side that sends the push is still
 * missing — see vendor/README.md "FCM server follow-up".
 */
class FirebaseVendorService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val shopsCollection = firestore.collection("shops")
    private val ordersCollection = firestore.collection("orders")
    private val cloudinary = CloudinaryImageService()

    private fun requireUid(): String = auth.currentUser?.uid ?: error("Google login required")

    // ---- Shop (document id == owner uid; one shop per shopkeeper) ----

    suspend fun saveShop(shop: Shop): Shop {
        val uid = requireUid()
        val now = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "ownerUid" to uid,
            "nameEn" to shop.nameEn,
            "nameHi" to shop.nameHi,
            "ownerName" to shop.ownerName,
            "phone" to shop.phone,
            "area" to shop.area,
            "address" to shop.address,
            "category" to shop.category,
            "isOpen" to shop.isOpen,
            "createdAt" to shop.createdAt,
            "updatedAt" to now,
            "deliveryRadiusKm" to shop.deliveryRadiusKm
        )
        // Service-area gate: only write the GPS point when we have one —
        // a null here would delete the field under merge().
        if (shop.shopLat != null) data["shopLat"] = shop.shopLat
        if (shop.shopLng != null) data["shopLng"] = shop.shopLng
        // MJ-16 fix: merge, don't replace — a plain set() wiped the shop's
        // fcmToken (and any other field another writer stored) on every save.
        shopsCollection.document(uid).set(data, SetOptions.merge()).await()
        return shop.copy(cloudId = uid, ownerUid = uid, updatedAt = now)
    }

    suspend fun getMyShop(): Shop? {
        val uid = auth.currentUser?.uid ?: return null
        val doc = shopsCollection.document(uid).get().await()
        return if (doc.exists()) documentToShop(doc) else null
    }

    /**
     * Saves this device's FCM token on the shopkeeper's shop document
     * ("fcmToken") so the push sender can target this device. Only when
     * the shop document already exists — a token saved before shop
     * registration must not create a half-empty shop document. No rules
     * change was needed: the owner may already update their own shop doc.
     */
    suspend fun saveFcmToken(token: String) {
        val uid = auth.currentUser?.uid ?: return
        val ref = shopsCollection.document(uid)
        if (!ref.get().await().exists()) return
        ref.update(
            mapOf(
                "fcmToken" to token,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
    }

    /** Live shop document (open/closed flips from another device show up). */
    fun myShopFlow(): Flow<Shop?> = callbackFlow {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val registration = shopsCollection.document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.takeIf { it.exists() }?.let { documentToShop(it) })
            }
        awaitClose { registration.remove() }
    }

    private fun documentToShop(doc: DocumentSnapshot): Shop {
        return Shop(
            cloudId = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            nameEn = doc.getString("nameEn").orEmpty(),
            nameHi = doc.getString("nameHi").orEmpty(),
            ownerName = doc.getString("ownerName").orEmpty(),
            phone = doc.getString("phone").orEmpty(),
            area = doc.getString("area").orEmpty(),
            address = doc.getString("address").orEmpty(),
            category = doc.getString("category").orEmpty(),
            isOpen = doc.getBoolean("isOpen") ?: true,
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
            // Service-area gate: registered GPS point + radius.
            shopLat = doc.getDouble("shopLat"),
            shopLng = doc.getDouble("shopLng"),
            deliveryRadiusKm = doc.getDouble("deliveryRadiusKm") ?: 8.0
        )
    }

    // ---- Products (subcollection shops/{shopId}/products) ----

    suspend fun saveProduct(shopId: String, product: ShopProduct, imageUri: String): ShopProduct {
        requireUid()
        require(shopId.isNotBlank()) { "Shop must be registered before adding products" }
        val collection = shopsCollection.document(shopId).collection("products")
        val doc = if (product.cloudId.isBlank()) collection.document() else collection.document(product.cloudId)
        var imageUrl = product.imageUrl
        if (imageUri.isNotBlank()) {
            imageUrl = cloudinary.uploadImage(Uri.parse(imageUri), doc.id)
        }
        val now = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "shopId" to shopId,
            "nameEn" to product.nameEn,
            "nameHi" to product.nameHi,
            "pricePaise" to product.pricePaise,
            "unit" to product.unit,
            "stockQty" to product.stockQty,
            "imageUrl" to imageUrl,
            "isAvailable" to product.isAvailable,
            "createdAt" to product.createdAt,
            "updatedAt" to now
        )
        doc.set(data).await()
        return product.copy(cloudId = doc.id, shopId = shopId, imageUrl = imageUrl, updatedAt = now)
    }

    suspend fun deleteProduct(shopId: String, productCloudId: String) {
        requireUid()
        if (productCloudId.isBlank()) return
        shopsCollection.document(shopId).collection("products").document(productCloudId).delete().await()
    }

    suspend fun updateProductAvailability(shopId: String, productCloudId: String, isAvailable: Boolean) {
        requireUid()
        if (productCloudId.isBlank()) return
        shopsCollection.document(shopId).collection("products").document(productCloudId)
            .update(mapOf("isAvailable" to isAvailable, "updatedAt" to System.currentTimeMillis())).await()
    }

    /** Live products for a shop, newest first. */
    fun productsFlow(shopId: String): Flow<List<ShopProduct>> = callbackFlow {
        val registration = shopsCollection.document(shopId).collection("products")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.documents?.map { documentToProduct(it, shopId) }.orEmpty())
            }
        awaitClose { registration.remove() }
    }

    private fun documentToProduct(doc: DocumentSnapshot, shopId: String): ShopProduct {
        val pricePaise = if (doc.contains("pricePaise")) {
            doc.getLong("pricePaise") ?: 0L
        } else {
            PriceFormat.legacyToPaise(doc.get("price"))
        }
        return ShopProduct(
            cloudId = doc.id,
            shopId = doc.getString("shopId")?.takeIf { it.isNotBlank() } ?: shopId,
            nameEn = doc.getString("nameEn").orEmpty(),
            nameHi = doc.getString("nameHi").orEmpty(),
            pricePaise = pricePaise,
            unit = doc.getString("unit").orEmpty(),
            stockQty = (doc.getLong("stockQty") ?: doc.getLong("stock") ?: 0L).toInt(),
            imageUrl = doc.getString("imageUrl").orEmpty(),
            isAvailable = doc.getBoolean("isAvailable") ?: true,
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
        )
    }

    // ---- Orders (top-level "orders", shared with the customer app) ----

    /**
     * Live orders for a shop, newest first. Sorted client-side: an equality
     * filter plus orderBy on another field would need a composite Firestore
     * index, and a missing index fails the listener at runtime.
     */
    fun ordersFlow(shopId: String): Flow<List<VendorOrder>> = callbackFlow {
        val registration = ordersCollection.whereEqualTo("shopId", shopId)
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

    /** Reads the order, checks the transition is legal, then writes it. */
    private suspend fun transitionOrder(
        orderId: String,
        to: OrderStatus,
        extra: Map<String, Any> = emptyMap()
    ): VendorOrder {
        requireUid()
        val ref = ordersCollection.document(orderId)
        val doc = ref.get().await()
        require(doc.exists()) { "Order not found" }
        val current = documentToOrder(doc)
        require(OrderLogic.canTransition(current.orderStatus, to)) {
            "Cannot move order from ${current.status} to ${to.name}"
        }
        val data = hashMapOf<String, Any>(
            "status" to to.name,
            "updatedAt" to System.currentTimeMillis()
        )
        data.putAll(extra)
        ref.update(data).await()
        return current.copy(status = to.name, updatedAt = System.currentTimeMillis())
            .let { updated ->
                var result = updated
                if (extra.containsKey("pickupOtp")) result = result.copy(pickupOtp = extra["pickupOtp"] as String)
                if (extra.containsKey("deliveryOtp")) result = result.copy(deliveryOtp = extra["deliveryOtp"] as String)
                if (extra.containsKey("riderName")) result = result.copy(riderName = extra["riderName"] as String)
                result
            }
    }

    /** Accept a new order. Generates the pickup OTP the rider must state. */
    suspend fun acceptOrder(orderId: String): VendorOrder =
        transitionOrder(orderId, OrderStatus.ACCEPTED, mapOf("pickupOtp" to OrderLogic.generateOtp()))

    /** Mark the order packed. Generates the delivery OTP the customer states. */
    suspend fun packOrder(orderId: String): VendorOrder =
        transitionOrder(orderId, OrderStatus.PACKED, mapOf("deliveryOtp" to OrderLogic.generateOtp()))

    /**
     * Hand over to the rider. The rider must state the pickup OTP shown on
     * the Accept step — a wrong OTP refuses the handover.
     */
    suspend fun handoverToRider(orderId: String, riderName: String, otpEntered: String): VendorOrder {
        val ref = ordersCollection.document(orderId)
        val current = documentToOrder(ref.get().await())
        require(current.pickupOtp.isNotBlank() && otpEntered.trim() == current.pickupOtp) {
            "Pickup OTP galat hai — rider se sahi OTP lekar phir try karein"
        }
        return transitionOrder(
            orderId,
            OrderStatus.OUT_FOR_DELIVERY,
            mapOf("riderName" to riderName.trim())
        )
    }

    /** Mark delivered. The customer must state the delivery OTP. */
    suspend fun markDelivered(orderId: String, otpEntered: String): VendorOrder {
        val ref = ordersCollection.document(orderId)
        val current = documentToOrder(ref.get().await())
        require(current.deliveryOtp.isNotBlank() && otpEntered.trim() == current.deliveryOtp) {
            "Delivery OTP galat hai — customer se sahi OTP lekar phir try karein"
        }
        return transitionOrder(orderId, OrderStatus.DELIVERED)
    }

    suspend fun cancelOrder(orderId: String): VendorOrder =
        transitionOrder(orderId, OrderStatus.CANCELLED)

    @Suppress("UNCHECKED_CAST")
    fun documentToOrder(doc: DocumentSnapshot): VendorOrder {
        val items = (doc.get("items") as? List<*>)?.mapNotNull { raw ->
            (raw as? Map<String, Any>)?.let { map ->
                OrderItem(
                    // Canonical keys (CR-3): nameEn/nameHi/quantity/unit.
                    // Legacy fallback: orders written before the fix used name/qty.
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
            ?: OrderLogic.orderTotal(items)
        // Legacy "NEW" status (pre-CR-1 vendor builds) maps to PLACED.
        val rawStatus = doc.getString("status") ?: OrderStatus.PLACED.name
        val status = if (rawStatus == "NEW") OrderStatus.PLACED.name else rawStatus
        return VendorOrder(
            cloudId = doc.id,
            shopId = doc.getString("shopId").orEmpty(),
            // Canonical header keys; fall back to the legacy single fields.
            shopNameEn = (doc.getString("shopNameEn") ?: doc.getString("shopName")).orEmpty(),
            shopNameHi = doc.getString("shopNameHi").orEmpty(),
            customerUid = doc.getString("customerUid").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            deliveryAddress = (doc.getString("deliveryAddress") ?: doc.getString("customerAddress")).orEmpty(),
            itemsJson = OrderItemsJson.encode(items),
            totalPaise = totalPaise,
            status = status,
            pickupOtp = doc.getString("pickupOtp").orEmpty(),
            deliveryOtp = doc.getString("deliveryOtp").orEmpty(),
            riderName = doc.getString("riderName").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis()
        )
    }
}
