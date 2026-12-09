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
     *
     * CR-5 fix: the whole placement runs in ONE Firestore transaction that
     * re-reads the shop and every product from the server — a closed shop
     * cannot be ordered from, stock is checked AND decremented, and the
     * price charged is the server price, never the cached cart price.
     * Payment is COD only (MJ-1): the UPI option collected no payment.
     *
     * Service-area gate: when the shop has a registered GPS point AND the
     * customer shared a delivery location, the transaction also requires
     * the distance to be within the shop's delivery radius (default 8 km),
     * the subtotal to meet the distance minimum, and charges the
     * distance-based fee (see [DeliveryPolicy]). When either side has no
     * location yet (legacy shops/customers), the gate cannot judge and the
     * order proceeds on the old flat-fee path — the vendor app prompts the
     * shopkeeper to save a location, and checkout asks the customer for one.
     */
    suspend fun placeOrder(
        cart: Cart,
        shop: Shop,
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        paymentMethod: String,
        customerLat: Double? = null,
        customerLng: Double? = null
    ): CustomerOrder {
        val user = auth.currentUser ?: error("Google login required")
        require(cart.items.isNotEmpty()) { "Cart is empty" }
        require(cart.shopId == shop.shopId) { "Cart belongs to a different shop" }
        require(paymentMethod == "COD") { "Only Cash on Delivery is available right now" }

        val doc = ordersCollection.document()
        val createdAt = System.currentTimeMillis()
        val shopRef = shopsCollection.document(shop.shopId)

        val placed = firestore.runTransaction { tx ->
            val shopSnap = tx.get(shopRef)
            require(shopSnap.exists()) { "Shop not found" }
            require(shopSnap.getBoolean("isOpen") ?: true) { "Shop is closed right now" }

            // Service-area gate (server-side, inside the transaction).
            val shopLat = shopSnap.getDouble("shopLat")
            val shopLng = shopSnap.getDouble("shopLng")
            val radiusKm = shopSnap.getDouble("deliveryRadiusKm") ?: DeliveryPolicy.SERVICE_RADIUS_KM
            val distanceKm = if (shopLat != null && shopLng != null && customerLat != null && customerLng != null) {
                DeliveryPolicy.haversineKm(shopLat, shopLng, customerLat, customerLng)
            } else null
            if (distanceKm != null) {
                require(distanceKm <= radiusKm) {
                    "Govinto abhi aapke area mein nahi hai — dukaan se ${"%.1f".format(distanceKm)} km door hai (limit ${radiusKm.toInt()} km)"
                }
            }

            var subtotal = 0L
            val items = cart.items.map { cartItem ->
                val productRef = shopRef.collection("products").document(cartItem.product.productId)
                val snap = tx.get(productRef)
                require(snap.exists()) { "Product no longer available" }
                require(snap.getBoolean("isAvailable") ?: true) { "Product is not available" }
                val stock = snap.getLong("stockQty") ?: snap.getLong("stock") ?: 0L
                require(stock >= cartItem.qty) {
                    "Only $stock left in stock for ${snap.getString("nameEn").orEmpty()}"
                }
                // Server price wins — never trust the cached cart price.
                val pricePaise = snap.getLong("pricePaise") ?: 0L
                tx.update(
                    productRef, mapOf(
                        "stockQty" to stock - cartItem.qty,
                        "updatedAt" to createdAt
                    )
                )
                subtotal += pricePaise * cartItem.qty
                OrderItem(
                    productId = cartItem.product.productId,
                    nameEn = snap.getString("nameEn").orEmpty(),
                    nameHi = snap.getString("nameHi").orEmpty(),
                    quantity = cartItem.qty,
                    unit = snap.getString("unit").orEmpty(),
                    pricePaise = pricePaise
                )
            }
            // Distance-based fee + distance minimum (no-loss model).
            if (distanceKm != null) {
                val minimum = DeliveryPolicy.minimumOrderPaise(distanceKm)
                require(subtotal >= minimum) {
                    "Is doori par kam se kam ${PriceFormat.formatPaise(minimum)} ka order chahiye"
                }
            }
            val deliveryFee = DeliveryPolicy.deliveryFeePaise(subtotal, distanceKm)
            val pickupOtp = generateOtp()
            val deliveryOtp = generateOtp()
            val data = hashMapOf<String, Any>(
                "shopId" to shop.shopId,
                "shopName" to shop.name,
                "shopNameEn" to shop.name,
                "shopNameHi" to "",
                "customerUid" to user.uid,
                "customerName" to customerName,
                "customerPhone" to customerPhone,
                "customerAddress" to customerAddress,
                "deliveryAddress" to customerAddress,
                "items" to items.map {
                    mapOf(
                        "productId" to it.productId,
                        "nameEn" to it.nameEn,
                        "nameHi" to it.nameHi,
                        "quantity" to it.quantity,
                        "unit" to it.unit,
                        "pricePaise" to it.pricePaise
                    )
                },
                "subtotalPaise" to subtotal,
                "deliveryFeePaise" to deliveryFee,
                "totalPaise" to (subtotal + deliveryFee),
                "paymentMethod" to "COD",
                "status" to OrderStatus.PLACED.name,
                "pickupOtp" to pickupOtp,
                "deliveryOtp" to deliveryOtp,
                "createdAt" to createdAt
            )
            // Service-area audit trail: how far the delivery point was.
            if (distanceKm != null) data["deliveryDistanceKm"] = distanceKm
            tx.set(doc, data)
            PlacedOrder(items, subtotal, deliveryFee, pickupOtp, deliveryOtp)
        }.await()

        return CustomerOrder(
            orderId = doc.id,
            shopId = shop.shopId,
            shopName = shop.name,
            customerUid = user.uid,
            customerName = customerName,
            customerPhone = customerPhone,
            customerAddress = customerAddress,
            itemsJson = placed.items.toItemsJson(),
            subtotalPaise = placed.subtotal,
            deliveryFeePaise = placed.deliveryFee,
            totalPaise = placed.subtotal + placed.deliveryFee,
            paymentMethod = "COD",
            status = OrderStatus.PLACED.name,
            pickupOtp = placed.pickupOtp,
            deliveryOtp = placed.deliveryOtp,
            createdAt = createdAt
        )
    }

    /** What a successful transactional placeOrder returns (incl. the OTPs). */
    private data class PlacedOrder(
        val items: List<OrderItem>,
        val subtotal: Long,
        val deliveryFee: Long,
        val pickupOtp: String,
        val deliveryOtp: String
    )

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
        // Service-area gate: registered GPS point + radius (vendor app).
        shopLat = doc.getDouble("shopLat"),
        shopLng = doc.getDouble("shopLng"),
        deliveryRadiusKm = doc.getDouble("deliveryRadiusKm") ?: DeliveryPolicy.SERVICE_RADIUS_KM,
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
            // Canonical keys (CR-3): nameEn/nameHi/quantity/unit.
            // Legacy fallback: orders written before the fix used name/qty.
            OrderItem(
                productId = it["productId"] as? String ?: "",
                nameEn = (it["nameEn"] as? String).orEmpty()
                    .ifBlank { it["name"] as? String ?: "" },
                nameHi = it["nameHi"] as? String ?: "",
                quantity = (it["quantity"] as? Number)?.toInt()
                    ?: (it["qty"] as? Number)?.toInt() ?: 0,
                unit = it["unit"] as? String ?: "",
                pricePaise = (it["pricePaise"] as? Number)?.toLong() ?: 0L
            )
        }
        return CustomerOrder(
            orderId = doc.id,
            shopId = doc.getString("shopId").orEmpty(),
            // Canonical header keys; fall back to the legacy single fields.
            shopName = doc.getString("shopNameEn") ?: doc.getString("shopName").orEmpty(),
            customerUid = doc.getString("customerUid").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            customerAddress = doc.getString("deliveryAddress") ?: doc.getString("customerAddress").orEmpty(),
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
