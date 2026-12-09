package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Firestore access for shop ordering: `shops` (with a `products`
 * sub-collection per shop) and `orders`. Mirrors the style of
 * FirebaseListingService — Firestore is the source of truth, Room is the
 * offline cache. Shops/products are created by shop owners (vendor app or
 * the Firebase console for now); this customer app only reads them and
 * creates orders. See firestore.rules for who may read/write what.
 */
class ShopService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val shopsCollection = firestore.collection("shops")
    private val ordersCollection = firestore.collection("orders")

    suspend fun fetchShops(): List<Shop> {
        val snapshot = shopsCollection.orderBy("nameEn", Query.Direction.ASCENDING).get().await()
        return snapshot.documents.map { documentToShop(it) }
    }

    suspend fun fetchProducts(shopId: String): List<ShopProduct> {
        val snapshot = shopsCollection.document(shopId)
            .collection("products")
            .orderBy("nameEn", Query.Direction.ASCENDING)
            .get().await()
        return snapshot.documents.map { documentToProduct(it, shopId) }
    }

    /**
     * Places an order from the cart. The customer must be signed in (Google).
     * Pickup/delivery OTPs are generated here so the customer can show them
     * to the shop/rider; the shop advances the status (vendor app).
     */
    suspend fun placeOrder(
        cart: Cart,
        shop: Shop,
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        paymentMethod: String
    ): CustomerOrder {
        val user = auth.currentUser ?: error("Google login required")
        require(cart.items.isNotEmpty()) { "Cart is empty" }
        require(cart.shopId == shop.shopId) { "Cart belongs to a different shop" }
        require(paymentMethod == "COD" || paymentMethod == "UPI") { "Payment must be COD or UPI" }

        val doc = ordersCollection.document()
        val items = cart.toOrderItems()
        val subtotal = cart.subtotalPaise()
        val deliveryFee = cart.deliveryFeePaise()
        val createdAt = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "shopId" to shop.shopId,
            "shopName" to shop.name,
            "customerUid" to user.uid,
            "customerName" to customerName,
            "customerPhone" to customerPhone,
            "customerAddress" to customerAddress,
            "items" to items.map {
                mapOf(
                    "productId" to it.productId,
                    "name" to it.name,
                    "qty" to it.qty,
                    "pricePaise" to it.pricePaise
                )
            },
            "subtotalPaise" to subtotal,
            "deliveryFeePaise" to deliveryFee,
            "totalPaise" to (subtotal + deliveryFee),
            "paymentMethod" to paymentMethod,
            "status" to OrderStatus.PLACED.name,
            "pickupOtp" to generateOtp(),
            "deliveryOtp" to generateOtp(),
            "createdAt" to createdAt
        )
        doc.set(data).await()
        return CustomerOrder(
            orderId = doc.id,
            shopId = shop.shopId,
            shopName = shop.name,
            customerUid = user.uid,
            customerName = customerName,
            customerPhone = customerPhone,
            customerAddress = customerAddress,
            itemsJson = items.toItemsJson(),
            subtotalPaise = subtotal,
            deliveryFeePaise = deliveryFee,
            totalPaise = subtotal + deliveryFee,
            paymentMethod = paymentMethod,
            status = OrderStatus.PLACED.name,
            pickupOtp = data["pickupOtp"] as String,
            deliveryOtp = data["deliveryOtp"] as String,
            createdAt = createdAt
        )
    }

    /** All orders of the signed-in customer, newest first. */
    suspend fun fetchMyOrders(): List<CustomerOrder> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        val snapshot = ordersCollection.whereEqualTo("customerUid", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .get().await()
        return snapshot.documents.map { documentToOrder(it) }
    }

    /**
     * Changes an order's status. Firestore rules enforce who may do what:
     * the shop owner may advance it; the customer may only cancel their own
     * order (PLACED/ACCEPTED -> CANCELLED, status field only).
     */
    suspend fun updateOrderStatus(orderId: String, status: OrderStatus) {
        if (orderId.isBlank()) return
        ordersCollection.document(orderId).update("status", status.name).await()
    }

    /** Live updates for one order, so the customer sees status changes. */
    fun orderFlow(orderId: String): Flow<CustomerOrder?> = callbackFlow {
        val registration = ordersCollection.document(orderId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.let { documentToOrder(it) })
            }
        awaitClose { registration.remove() }
    }

    private fun documentToShop(doc: DocumentSnapshot): Shop = Shop(
        shopId = doc.id,
        ownerUid = doc.getString("ownerUid").orEmpty(),
name = doc.getString("nameEn") ?: doc.getString("name") ?: doc.getString("nameHi").orEmpty(),
        ownerName = doc.getString("ownerName").orEmpty(),
        ownerPhone = doc.getString("ownerPhone") ?: doc.getString("phone").orEmpty(),
        area = doc.getString("area").orEmpty(),
        address = doc.getString("address").orEmpty(),
        category = doc.getString("category") ?: "General Store",
        isOpen = doc.getBoolean("isOpen") ?: true,
        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
    )

    private fun documentToProduct(doc: DocumentSnapshot, shopId: String): ShopProduct = ShopProduct(
        productId = doc.id,
        shopId = shopId,
        nameEn = doc.getString("nameEn").orEmpty(),
        nameHi = doc.getString("nameHi").orEmpty(),
        pricePaise = doc.getLong("pricePaise") ?: 0L,
        unit = doc.getString("unit").orEmpty(),
        stock = (doc.getLong("stockQty") ?: doc.getLong("stock") ?: 0L).toInt(),
        imageUrl = doc.getString("imageUrl").orEmpty(),
        available = doc.getBoolean("isAvailable") ?: doc.getBoolean("available") ?: true,
        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
    )

    @Suppress("UNCHECKED_CAST")
    private fun documentToOrder(doc: DocumentSnapshot): CustomerOrder {
        val rawItems = (doc.get("items") as? List<Map<String, Any>>).orEmpty()
        val items = rawItems.map {
            OrderItem(
                productId = it["productId"] as? String ?: "",
                name = it["name"] as? String ?: "",
                qty = (it["qty"] as? Long)?.toInt() ?: 0,
                pricePaise = (it["pricePaise"] as? Long) ?: 0L
            )
        }
        return CustomerOrder(
            orderId = doc.id,
            shopId = doc.getString("shopId").orEmpty(),
            shopName = doc.getString("shopName").orEmpty(),
            customerUid = doc.getString("customerUid").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            customerAddress = doc.getString("customerAddress").orEmpty(),
            itemsJson = items.toItemsJson(),
            subtotalPaise = doc.getLong("subtotalPaise") ?: 0L,
            deliveryFeePaise = doc.getLong("deliveryFeePaise") ?: 0L,
            totalPaise = doc.getLong("totalPaise") ?: 0L,
            paymentMethod = doc.getString("paymentMethod") ?: "COD",
            status = doc.getString("status") ?: OrderStatus.PLACED.name,
            pickupOtp = doc.getString("pickupOtp").orEmpty(),
            deliveryOtp = doc.getString("deliveryOtp").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        )
    }
}
