package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlin.math.roundToLong

/**
 * Firestore access for shop ordering: `shops` (with a `products`
 * sub-collection per shop) and `orders`. Firestore is the source of truth,
 * Room is the offline cache. Shops/products are created by the vendor app;
 * this customer app only reads them and creates orders.
 *
 * Round-3 integrity rules enforced here (honest-client side; firestore.rules
 * is the other half): every numeric field is read via Number coercion
 * (Double/Long both work — a Double pricePaise used to read as Rs 0, M-10),
 * price must be > 0, qty per product is 1..[MAX_QTY_PER_PRODUCT], the
 * delivery radius is clamped to 8 km, a missing isOpen means CLOSED, and a
 * shop without a GPS point (or a customer without a delivery location) is
 * not orderable — no more legacy gate bypass (R3-05/R3-06).
 */
class ShopService {

    private companion object {
        /** Products probed per shop before falling back to a full read. */
        const val PRODUCT_PROBE_LIMIT: Long = 5L

        /** Ek baar me itne hi document padho (pagination ka page size). */
        const val PAGE_SIZE: Long = 50L
    }

    /**
     * List ko page-page karke padho (50-50 document ek baar me), poori
     * list ek hi bade jawab me nahi. Vyavhaar pehle jaisa hi hai — saare
     * document aate hain, koi dukaan/saaman/order chhootta nahi, aur
     * koi naya Firestore index bhi nahi chahiye (orderBy nahi lagaya,
     * warna index banne tak query fail hoti). Fayda: hazaaron document
     * hon tab bhi ek request bhaari nahi padti aur memory surakshit
     * rehti hai. Reads ki asal bachat (sirf naye 50 order) ke liye
     * orderBy + composite index + "aur dikhao" button agle version me
     * lagega — abhi aadha kaam karke purane order chhupana sahi nahi.
     */
    private suspend fun Query.fetchAllPaged(): List<DocumentSnapshot> {
        val all = mutableListOf<DocumentSnapshot>()
        var query = limit(PAGE_SIZE)
        while (true) {
            val page = query.get().await()
            all += page.documents
            if (page.size() < PAGE_SIZE) break
            query = startAfter(page.documents.last()).limit(PAGE_SIZE)
        }
        return all
    }

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val shopsCollection = firestore.collection("shops")
    private val ordersCollection = firestore.collection("orders")

    suspend fun fetchShops(): List<Shop> {
        // No orderBy(nameEn): a shop with a blank/missing nameEn would silently
        // vanish from the list (M-11). Sort client-side instead.
        val shopDocs = shopsCollection.fetchAllPaged()
        // Home hides empty/test shops (store-review fix: a 0-product shop is
        // a dead end), but it only needs to know WHETHER a shop has at least
        // one orderable product — not the exact count. Reading every product
        // of every shop on each sync was the app's biggest read cost (N+1),
        // so probe cheaply (see hasOrderableProduct) and only for shops that
        // could be shown at all: closed/unapproved shops are hidden anyway.
        // A failed probe keeps the shop visible (productCount = -1) instead
        // of hiding a real shop on a transient network error.
        val shops = coroutineScope {
            shopDocs.map { doc ->
                async {
                    val shop = documentToShop(doc)
                    // Demo shop hamesha Home par dikhti hai (reviewer fix),
                    // isliye band/unapproved ho tab bhi uska product probe
                    // chalao — productCount sach bataye, 0 farzi na ho.
                    val count = if (!shop.isDemoShop && (!shop.isOpen || !shop.isApproved)) {
                        0
                    } else {
                        runCatching { if (hasOrderableProduct(doc.id)) 1 else 0 }
                            .getOrElse { -1 }
                    }
                    shop.copy(productCount = count)
                }
            }.awaitAll()
        }
        // Demo shop first (reviewers see an orderable shop immediately),
        // then alphabetical as before.
        return shops.sortedWith(compareByDescending<Shop> { it.isDemoShop }.thenBy { it.name.lowercase() })
    }

    /**
     * True when the shop has at least one orderable product (available,
     * stock > 0, price > 0 — same rule as before, aliases included).
     *
     * Read-saving probe: fetch at most [PRODUCT_PROBE_LIMIT] products first;
     * a normal shop shows an orderable one within those, costing only that
     * many reads instead of its whole catalogue. Only when none of the
     * probed products is orderable AND more may exist do we fall back to a
     * full read, so a shop is never wrongly hidden (e.g. its first products
     * are out of stock but later ones are not).
     */
    private suspend fun hasOrderableProduct(shopId: String): Boolean {
        val products = shopsCollection.document(shopId).collection("products")
        fun DocumentSnapshot.isOrderable(): Boolean {
            val available = getBoolean("isAvailable") ?: getBoolean("available") ?: true
            val stock = (numberField("stockQty") ?: numberField("stock"))?.toLong() ?: 0L
            val price = numberField("pricePaise")?.toDouble() ?: 0.0
            return available && stock > 0 && price > 0
        }
        val probe = products.limit(PRODUCT_PROBE_LIMIT).get().await()
        if (probe.documents.any { it.isOrderable() }) return true
        if (probe.size() < PRODUCT_PROBE_LIMIT) return false
        // None orderable among the first few, but the catalogue is bigger:
        // one full read decides, exactly as the old count did.
        return products.get().await().documents.any { it.isOrderable() }
    }

    suspend fun fetchProducts(shopId: String): List<ShopProduct> {
        val productDocs = shopsCollection.document(shopId)
            .collection("products")
            .fetchAllPaged()
        return productDocs.map { documentToProduct(it, shopId) }
            .sortedBy { it.nameEn.ifBlank { it.nameHi }.lowercase() }
    }

    /**
     * Places an order from the cart in ONE Firestore transaction that re-reads
     * the shop and every product from the server: closed shop, missing shop
     * GPS, out-of-range, unavailable/out-of-stock item, price <= 0, qty
     * outside 1..20 are all refused; stock is
     * checked AND decremented; the price charged is the server price.
     * Payment is COD only. The customer app is the single OTP generator.
     */
    suspend fun placeOrder(
        cart: Cart,
        shop: Shop,
        customerName: String,
        customerPhone: String,
        customerAddress: String,
        paymentMethod: String,
        customerLat: Double? = null,
        customerLng: Double? = null,
        customerLocationAccuracyMeters: Float? = null,
        customerLocationCapturedAt: Long = 0L,
        clientOrderId: String = ""
    ): CustomerOrder {
        // Anonymous guest sirf dukaanen dekhne ke liye hai — order ke
        // liye asal login lagega (Google ya email/password reviewer).
        val user = auth.currentUser?.takeIf { !it.isAnonymous }
            ?: error("पहले लॉगिन करें।")
        require(cart.items.isNotEmpty()) { "कार्ट खाली है। पहले सामान चुनें।" }
        require(cart.shopId == shop.shopId) { "कार्ट किसी दूसरी दुकान का है।" }
        require(paymentMethod == "COD") { "अभी सिर्फ़ नकद (COD) उपलब्ध है।" }
        require(customerName.trim().length >= 2) { "कृपया सही नाम लिखें।" }
        // Reviewer flag (users/{uid}.isReviewer, sirf console se set):
        // sirf isi account ko location/8km gate aur mobile ke 6-9 niyam
        // se chhoot hai. Padha na jaye to false — chhoot galti se kabhi
        // na mile, asli customer ke niyam waise hi rehte hain.
        val userDoc = runCatching {
            firestore.collection("users").document(user.uid).get().await()
        }.getOrNull()
        val isReviewer = userDoc?.getBoolean("isReviewer") == true
        // Sahi mobile har order ke liye anivarya hai — majak wale order
        // rokne ke liye. Sirf reviewer/demo par 6-9 wala niyam hata hai;
        // 10 ank phir bhi lazmi hain (firestore.rules bhi yahi maangta hai).
        val phone = if (isReviewer || shop.isDemoShop) {
            PhoneValidation.normalizeRelaxed(customerPhone)
        } else {
            PhoneValidation.normalize(customerPhone)
        } ?: throw IllegalArgumentException("ऑर्डर के लिए सही मोबाइल नंबर ज़रूरी है (6-9 से शुरू, 10 अंक)।")
        // Block check (Rohit ka niyam): nakli/mazaak order par ID band.
        // Do jagah dekho — users/{uid}.blocked (ye ID) aur
        // blockedPhones/{phone}.blocked (ye mobile, nayi ID par bhi).
        // Sandesh jaan-bujhkar aam hai, wajah nahi batayi jati.
        // Network/rules fail ho to order aage badhta hai — asal rok
        // firestore.rules ke order-create check me hai, ye sirf pehle
        // saaf sandesh dene ke liye hai.
        val blocked = runCatching {
            val phoneDoc = firestore.collection("blockedPhones").document(phone).get().await()
            userDoc?.getBoolean("blocked") == true || phoneDoc.getBoolean("blocked") == true
        }.getOrDefault(false)
        require(!blocked) {
            "आपका account बंद है। कृपया GoVinto team से संपर्क करें।"
        }
        require(customerAddress.trim().length >= 10) { "कृपया पूरा पता लिखें (कम से कम 10 अक्षर)।" }
        // Current location is MANDATORY for every real-shop order: without
        // it the rider cannot reach the customer on Maps and the fee/
        // service-area gate cannot be priced. Demo shop orders and the
        // reviewer account (store review) are the only exceptions, so
        // review never gets stuck.
        require(shop.isDemoShop || isReviewer || (customerLat != null && customerLng != null)) {
            "Delivery के लिए अपनी current location share करें — location के बिना ऑर्डर नहीं होगा।"
        }
        if (customerLat != null && customerLng != null) {
            require(customerLat in -90.0..90.0 && customerLng in -180.0..180.0) {
                "Location सही नहीं मिली — 'मेरी location' फिर से दबाएँ।"
            }
        }
        val deliveryLat: Double? = customerLat
        val deliveryLng: Double? = customerLng
        cart.items.forEach { item ->
            require(item.qty in 1..MAX_QTY_PER_PRODUCT) {
                "एक सामान ज़्यादा से ज़्यादा $MAX_QTY_PER_PRODUCT ही ऑर्डर हो सकता है।"
            }
        }

        // Duplicate-order rok (idempotency): client ki di hui fixed ID
        // hi order ki document ID hai. Net atakne par wahi checkout
        // dobara aaye to wahi ID aayegi aur transaction me pehle se
        // maujood order mil jayega — dusra order bane hi nahi, stock
        // dobara ghate hi nahi. ID na mile (purana rasta) to Firestore
        // ki apni ID, pehle jaisa.
        val doc = if (clientOrderId.isNotBlank()) {
            ordersCollection.document(clientOrderId)
        } else {
            ordersCollection.document()
        }
        val createdAt = System.currentTimeMillis()
        val shopRef = shopsCollection.document(shop.shopId)

        // NOTE (2027-01-01 order-fail fix): transaction ke andar
        // tx.get(doc) se pehle maujood order check NAHI kar sakte.
        // Naya order document abhi bana hi nahi hota, aur
        // firestore.rules ka orders read niyam
        // resource.data.customerUid maangta hai — na-maujood document
        // par resource null hota hai, read DENY ho jata hai, aur poori
        // transaction fail ho jati thi (har naya order ruk gaya tha).
        // Android Transaction me create() bhi nahi hai. Isliye wahi
        // checkout dobara aaya hai kya, ye QUERY se check hota hai
        // (customerUid filter rules me provable hai; order na ho to
        // khaali list, koi deny nahi). Mile to wahi order wapas —
        // dusra order nahi, stock dobara nahi katega.
        if (clientOrderId.isNotBlank()) {
            val existingSnap = ordersCollection
                .whereEqualTo("customerUid", user.uid)
                .whereEqualTo("clientOrderId", clientOrderId)
                .limit(1)
                .get().await()
                .documents.firstOrNull()
            if (existingSnap != null) return documentToOrder(existingSnap)
        }
        val placed = firestore.runTransaction { tx ->
            val shopSnap = tx.get(shopRef)
            require(shopSnap.exists()) { "दुकान नहीं मिली।" }
            val isDemoShop = shopSnap.getBoolean("isDemoShop") == true ||
                shopSnap.getBoolean("isDemo") == true
            // Missing isOpen = closed (never assume open). Demo shop is
            // the one exception: reviewer kabhi Firestore flag drift se
            // na ruke, isliye demo band ho tab bhi test order chale.
            require(isDemoShop || shopSnap.getBoolean("isOpen") == true) { "दुकान अभी बंद है — ऑर्डर नहीं होगा।" }

            // Service-area gate (server-side, inside the transaction).
            // The demo shop (console-set isDemoShop) bypasses GPS/distance so
            // a store reviewer anywhere can complete a test order; distance
            // is treated as 0 km for fee. The reviewer account bypasses
            // GPS/distance on real shops too, at 1.0 km for the fee slab.
            // Real customers on real shops unchanged.
            val distanceKm: Double = if (isDemoShop) {
                0.0
            } else if (isReviewer) {
                1.0
            } else {
                val shopLat = shopSnap.numberField("shopLat")?.toDouble()
                    ?: throw IllegalArgumentException("इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता। दुकानदार से location set करवाएँ।")
                val shopLng = shopSnap.numberField("shopLng")?.toDouble()
                    ?: throw IllegalArgumentException("इस दुकान की location अभी set नहीं है, इसलिए अभी ऑर्डर नहीं हो सकता। दुकानदार से location set करवाएँ।")
                val customerLatValue = deliveryLat
                    ?: throw IllegalArgumentException("Delivery के लिए अपनी location share करें — 'मेरी location' button दबाएँ।")
                val customerLngValue = deliveryLng
                    ?: throw IllegalArgumentException("Delivery के लिए अपनी location share करें — 'मेरी location' button दबाएँ।")
                val radiusKm = DeliveryPolicy.effectiveRadiusKm(
                    shopSnap.numberField("deliveryRadiusKm")?.toDouble()
                )
                val distance = DeliveryPolicy.haversineKm(shopLat, shopLng, customerLatValue, customerLngValue)
                require(distance <= radiusKm) {
                    "Govinto अभी आपके area में नहीं है — दुकान से ${"%.1f".format(distance)} km दूर है (limit ${radiusKm.toInt()} km)।"
                }
                distance
            }

            // Firestore transaction: SAARI reads pehle, SAARI writes
            // baad me. Purana code har product par read -> stock
            // update -> agla read karta tha; do ya zyada samaan par
            // dusri read write ke baad padti thi aur transaction
            // INVALID_ARGUMENT se fail ho jati thi (2027-01-01,
            // Rs 180 = 100+80 wala cart). Ek samaan par chal jata
            // tha, isliye pehle pakda nahi gaya. Sequencer ye
            // kram pakka karta hai — pehle har product read, phir
            // stock updates + order write.
            val productRefs = cart.items.map {
                shopRef.collection("products").document(it.product.productId)
            }
            OrderTransactionSequencer.readsThenWrites(
                reads = productRefs.map { ref -> { tx.get(ref) } }
            ) { productSnaps ->
            var subtotal = 0L
            // Ek hi product cart me do baar ho to stock ek hi baar,
            // kul qty se ghatega (dusra update pehle ko overwrite
            // karke stock kam ghata deta).
            // productId -> (ref, kul qty, stock)
            val stockDecrements =
                linkedMapOf<String, Triple<com.google.firebase.firestore.DocumentReference, Long, Long>>()
            val items = cart.items.mapIndexed { index, cartItem ->
                val productRef = productRefs[index]
                val snap = productSnaps[index]
                val displayName = snap.getString("nameHi")?.takeIf { it.isNotBlank() }
                    ?: snap.getString("nameEn").orEmpty()
                require(snap.exists()) { "एक सामान अब उपलब्ध नहीं है। कार्ट फिर से देखें।" }
                require(snap.getBoolean("isAvailable") ?: snap.getBoolean("available") ?: true) {
                    "$displayName अभी उपलब्ध नहीं है।"
                }
                val stock = (snap.numberField("stockQty") ?: snap.numberField("stock"))?.toLong() ?: 0L
                // Kilo-bhaav: server ka priceType hi sach hai. Stock
                // 250g ki ikai me hai, daam 1 kilo ka — chune wazan
                // ka daam yahin banta hai, cart par bharosa nahi.
                val serverPerKg = snap.getString("priceType") == "per_kg"
                val grams = if (serverPerKg) {
                    if (cartItem.weightGrams in listOf(250, 500, 1000, 2000)) cartItem.weightGrams else 500
                } else 0
                val stockUnits = cartItem.qty.toLong() * (if (grams > 0) grams / 250 else 1)
                require(stock >= stockUnits) {
                    "$displayName का सिर्फ़ $stock स्टॉक बचा है।"
                }
                // Server price wins — never trust the cached cart price.
                // Number-coerced: a Double pricePaise must not become Rs 0.
                val serverPricePaise = snap.numberField("pricePaise")?.toDouble()?.roundToLong() ?: 0L
                require(serverPricePaise > 0) { "$displayName की कीमत set नहीं है — ऑर्डर नहीं हो सकता।" }
                val pricePaise = if (grams > 0) (serverPricePaise * grams + 500) / 1000 else serverPricePaise
                // Stock ghataana sirf tab jab product doc me stockQty
                // field asal me ho. Demo dukaan ke products console se
                // bane hain (sirf "stock" field, stockQty nahi) aur
                // firestore.rules ka stock-decrement niyam stockQty
                // maangta hai — bina field ke tx.update poori
                // transaction ko PERMISSION_DENIED kar deta tha, isliye
                // demo order lag hi nahi raha tha (wasmdroid test
                // 2026-12-19). Demo stock ghataana bhi nahi hai, warna
                // reviewer ke test order se demo saaman khatm ho jayega.
                // Legacy product (sirf "stock") par bhi order rukna
                // nahi chahiye — stock check upar ho chuka hai.
                if (!isDemoShop && snap.get("stockQty") is Number) {
                    val prev = stockDecrements[cartItem.product.productId]
                    val totalQty = (prev?.second ?: 0L) + stockUnits
                    require(stock >= totalQty) {
                        "$displayName का सिर्फ़ $stock स्टॉक बचा है।"
                    }
                    stockDecrements[cartItem.product.productId] =
                        Triple(productRef, totalQty, stock)
                }
                subtotal += pricePaise * cartItem.qty
                OrderItem(
                    productId = cartItem.product.productId,
                    nameEn = snap.getString("nameEn").orEmpty(),
                    nameHi = snap.getString("nameHi").orEmpty(),
                    quantity = cartItem.qty,
                    unit = if (grams > 0) weightLabel(grams) else snap.getString("unit").orEmpty(),
                    pricePaise = pricePaise,
                    weightGrams = grams
                )
            }
            // Ab writes: pehle stock ghatao, phir neeche order set.
            stockDecrements.values.forEach { (ref, totalQty, stock) ->
                tx.update(
                    ref, mapOf(
                        "stockQty" to stock - totalQty,
                        "updatedAt" to createdAt
                    )
                )
            }
            // Minimum order nahi hai (Rohit 2026-12-18) — chhota order
            // bhi hoga, Rs 99 se neeche Rs 10 chhota-order charge lagega.
            val deliveryFee = DeliveryPolicy.deliveryFeePaise(subtotal, distanceKm)
            val smallOrderFee = DeliveryPolicy.smallOrderFeePaise(subtotal)
            val pickupOtp = generateOtp()
            val deliveryOtp = generateOtp()
            val shopNameEn = shopSnap.getString("nameEn")?.takeIf { it.isNotBlank() } ?: shop.name
            val shopNameHi = shopSnap.getString("nameHi")?.takeIf { it.isNotBlank() }
                ?: shop.nameHi.takeIf { it.isNotBlank() } ?: shopNameEn
            val data = hashMapOf<String, Any>(
                "shopId" to shop.shopId,
                "shopName" to shopNameEn,
                "shopNameEn" to shopNameEn,
                "shopNameHi" to shopNameHi,
                "customerUid" to user.uid,
                "customerName" to customerName.trim(),
                "customerPhone" to phone,
                "customerAddress" to customerAddress.trim(),
                "deliveryAddress" to customerAddress.trim(),
                "items" to items.map {
                    mapOf(
                        "productId" to it.productId,
                        "nameEn" to it.nameEn,
                        "nameHi" to it.nameHi,
                        "quantity" to it.quantity,
                        "unit" to it.unit,
                        "pricePaise" to it.pricePaise,
                        "weightGrams" to it.weightGrams
                    )
                },
                "subtotalPaise" to subtotal,
                "deliveryFeePaise" to deliveryFee,
                "smallOrderFeePaise" to smallOrderFee,
                "totalPaise" to (subtotal + deliveryFee),
                "paymentMethod" to "COD",
                "status" to OrderStatus.PLACED.name,
                "pickupOtp" to pickupOtp,
                "deliveryOtp" to deliveryOtp,
                // Round-3 talmel: rider pool query + poller freshness + rider map pin.
                "riderId" to "",
                "riderName" to "",
                "riderPhone" to "",
                "createdAt" to createdAt,
                "updatedAt" to createdAt
            )
            // Only record a genuinely computed positive distance. A
            // fake 0.0 (customer exactly at the shop) would be read
            // downstream as "unknown" anyway — omit the field instead
            // so admin/rider distance resolution stays unambiguous.
            if (deliveryLat != null && deliveryLng != null) {
                // Customer current location, saved with the order so the
                // rider app can open Google Maps in one tap:
                //   https://www.google.com/maps/dir/?api=1&destination=<deliveryLat>,<deliveryLng>
                // deliveryLat/deliveryLng are the canonical fields;
                // customerLat/customerLng are aliases for readability.
                data["deliveryLat"] = deliveryLat
                data["deliveryLng"] = deliveryLng
                data["customerLat"] = deliveryLat
                data["customerLng"] = deliveryLng
                if (customerLocationAccuracyMeters != null) {
                    data["customerLocationAccuracyMeters"] = customerLocationAccuracyMeters.toDouble()
                }
                if (customerLocationCapturedAt > 0L) {
                    data["customerLocationCapturedAt"] = customerLocationCapturedAt
                }
            }
            if (distanceKm > 0) data["deliveryDistanceKm"] = distanceKm
            if (clientOrderId.isNotBlank()) data["clientOrderId"] = clientOrderId
            tx.set(doc, data)
            PlacedOrder(items, subtotal, deliveryFee, smallOrderFee, pickupOtp, deliveryOtp, shopNameEn, createdAt)
            }
        }.await()

        return CustomerOrder(
            orderId = doc.id,
            shopId = shop.shopId,
            shopName = placed.shopName,
            customerUid = user.uid,
            customerName = customerName.trim(),
            customerPhone = phone,
            customerAddress = customerAddress.trim(),
            itemsJson = placed.items.toItemsJson(),
            subtotalPaise = placed.subtotal,
            deliveryFeePaise = placed.deliveryFee,
            smallOrderFeePaise = placed.smallOrderFee,
            totalPaise = placed.subtotal + placed.deliveryFee,
            paymentMethod = "COD",
            status = OrderStatus.PLACED.name,
            pickupOtp = placed.pickupOtp,
            deliveryOtp = placed.deliveryOtp,
            riderName = "",
            riderPhone = "",
            createdAt = placed.createdAt
        )
    }

    /** What a successful transactional placeOrder returns (incl. the OTPs). */
    private data class PlacedOrder(
        val items: List<OrderItem>,
        val subtotal: Long,
        val deliveryFee: Long,
        val smallOrderFee: Long,
        val pickupOtp: String,
        val deliveryOtp: String,
        val shopName: String,
        val createdAt: Long,
        /** True = wahi checkout dobara aaya tha, purana order hi wapas hua. */
        val alreadyExisted: Boolean = false
    )

    /**
     * All orders of the signed-in customer, newest first. The query keeps ONLY
     * the customerUid equality (provable under the rules) and sorts client-side,
     * so no composite index is needed (X-6).
     */
    suspend fun fetchMyOrders(): List<CustomerOrder> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        val orderDocs = ordersCollection.whereEqualTo("customerUid", uid).fetchAllPaged()
        return orderDocs.map { documentToOrder(it) }
            .sortedByDescending { it.createdAt }
    }

    /**
     * Cancels an order: status field ONLY. The currently deployed rules allow
     * exactly ["status"] for a customer cancel; the round-3 rules also allow
     * updatedAt, but writing status-only keeps working under BOTH, so do not
     * add updatedAt here until the round-3 rules are redeployed (and even
     * then status-only stays valid).
     */
    suspend fun cancelOrder(orderId: String) {
        if (orderId.isBlank()) return
        ordersCollection.document(orderId).update("status", OrderStatus.CANCELLED.name).await()
    }

    /** Live updates for one order, so the customer sees status/OTP/rider changes. */
    fun orderFlow(orderId: String): Flow<CustomerOrder?> = callbackFlow {
        val registration = ordersCollection.document(orderId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                trySend(snapshot?.takeIf { it.exists() }?.let { documentToOrder(it) })
            }
        awaitClose { registration.remove() }
    }

    /** Number coercion: Firestore numbers may arrive as Long or Double. */
    private fun DocumentSnapshot.numberField(name: String): Number? = get(name) as? Number

    private fun documentToShop(doc: DocumentSnapshot): Shop {
        val nameEn = doc.getString("nameEn")?.takeIf { it.isNotBlank() }
        val nameHi = doc.getString("nameHi")?.takeIf { it.isNotBlank() }
        return Shop(
            shopId = doc.id,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            name = nameEn ?: doc.getString("name")?.takeIf { it.isNotBlank() } ?: nameHi.orEmpty(),
            nameHi = nameHi.orEmpty(),
            ownerName = doc.getString("ownerName").orEmpty(),
            ownerPhone = doc.getString("ownerPhone")?.takeIf { it.isNotBlank() }
                ?: doc.getString("phone").orEmpty(),
            area = doc.getString("area").orEmpty(),
            address = doc.getString("address").orEmpty(),
            category = doc.getString("category")?.takeIf { it.isNotBlank() } ?: "General Store",
            // Missing isOpen = closed.
            isOpen = doc.getBoolean("isOpen") ?: false,
            shopLat = doc.numberField("shopLat")?.toDouble(),
            shopLng = doc.numberField("shopLng")?.toDouble(),
            deliveryRadiusKm = DeliveryPolicy.effectiveRadiusKm(
                doc.numberField("deliveryRadiusKm")?.toDouble()
            ),
            isDemoShop = doc.getBoolean("isDemoShop") == true ||
                doc.getBoolean("isDemo") == true,
            // Only an explicit false hides a shop; legacy vendor shops have
            // no approval field and must stay visible.
            isApproved = doc.getBoolean("isApproved") ?: doc.getBoolean("approved") ?: true,
            photoUrl = doc.getString("photoUrl").orEmpty(),
            createdAt = doc.numberField("createdAt")?.toLong() ?: System.currentTimeMillis()
        )
    }

    private fun documentToProduct(doc: DocumentSnapshot, shopId: String): ShopProduct = ShopProduct(
        productId = doc.id,
        shopId = shopId,
        nameEn = doc.getString("nameEn").orEmpty(),
        nameHi = doc.getString("nameHi").orEmpty(),
        pricePaise = doc.numberField("pricePaise")?.toDouble()?.roundToLong() ?: 0L,
        // MRP/rating sirf jab vendor ne asal me set kiya ho — na ho to
        // 0 rehta hai aur UI discount/rating dikhata hi nahi.
        mrpPaise = doc.numberField("mrpPaise")?.toDouble()?.roundToLong() ?: 0L,
        rating = (doc.numberField("rating")?.toFloat() ?: 0f).coerceIn(0f, 5f),
        ratingCount = ((doc.numberField("ratingCount")?.toLong() ?: 0L))
            .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        unit = doc.getString("unit").orEmpty(),
        stock = ((doc.numberField("stockQty") ?: doc.numberField("stock"))?.toLong() ?: 0L)
            .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
        imageUrl = doc.getString("imageUrl").orEmpty(),
        priceType = doc.getString("priceType")?.takeIf { it == "per_kg" } ?: "packet",
        available = doc.getBoolean("isAvailable") ?: doc.getBoolean("available") ?: true,
        createdAt = doc.numberField("createdAt")?.toLong() ?: System.currentTimeMillis()
    )

    @Suppress("UNCHECKED_CAST")
    private fun documentToOrder(doc: DocumentSnapshot): CustomerOrder {
        val rawItems = (doc.get("items") as? List<*>).orEmpty()
        val items = rawItems.mapNotNull { raw ->
            val map = raw as? Map<String, Any> ?: return@mapNotNull null
            // Canonical keys (CR-3): nameEn/nameHi/quantity/unit.
            // Legacy fallback: orders written before the fix used name/qty.
            OrderItem(
                productId = map["productId"] as? String ?: "",
                nameEn = (map["nameEn"] as? String).orEmpty()
                    .ifBlank { map["name"] as? String ?: "" },
                nameHi = map["nameHi"] as? String ?: "",
                quantity = (map["quantity"] as? Number)?.toInt()
                    ?: (map["qty"] as? Number)?.toInt() ?: 0,
                unit = map["unit"] as? String ?: "",
                pricePaise = (map["pricePaise"] as? Number)?.toDouble()?.roundToLong() ?: 0L
            )
        }
        return CustomerOrder(
            orderId = doc.id,
            shopId = doc.getString("shopId").orEmpty(),
            shopName = doc.getString("shopNameEn")?.takeIf { it.isNotBlank() }
                ?: doc.getString("shopName")?.takeIf { it.isNotBlank() }
                ?: doc.getString("shopNameHi").orEmpty(),
            customerUid = doc.getString("customerUid").orEmpty(),
            customerName = doc.getString("customerName").orEmpty(),
            customerPhone = doc.getString("customerPhone").orEmpty(),
            customerAddress = doc.getString("deliveryAddress")?.takeIf { it.isNotBlank() }
                ?: doc.getString("customerAddress").orEmpty(),
            itemsJson = items.toItemsJson(),
            subtotalPaise = doc.numberField("subtotalPaise")?.toDouble()?.roundToLong() ?: 0L,
            deliveryFeePaise = doc.numberField("deliveryFeePaise")?.toDouble()?.roundToLong() ?: 0L,
            smallOrderFeePaise = doc.numberField("smallOrderFeePaise")?.toDouble()?.roundToLong() ?: 0L,
            totalPaise = doc.numberField("totalPaise")?.toDouble()?.roundToLong() ?: 0L,
            paymentMethod = doc.getString("paymentMethod") ?: "COD",
            status = doc.getString("status") ?: OrderStatus.PLACED.name,
            pickupOtp = doc.getString("pickupOtp").orEmpty(),
            deliveryOtp = doc.getString("deliveryOtp").orEmpty(),
            riderName = doc.getString("riderName").orEmpty(),
            riderPhone = doc.getString("riderPhone")?.takeIf { it.isNotBlank() }
                ?: doc.getString("riderMobile").orEmpty(),
            // Pickup moment for the customer 30-minute countdown. Accept the
            // epoch-ms number the rider app should write, a Firestore
            // Timestamp, or the older alias names — 0 when absent, and the
            // UI then shows no time at all (never a guessed ETA).
            pickedUpAt = doc.numberField("pickedUpAt")?.toLong()
                ?: doc.getTimestamp("pickedUpAt")?.toDate()?.time
                ?: doc.numberField("pickupAt")?.toLong()
                ?: doc.numberField("outForDeliveryAt")?.toLong()
                ?: 0L,
            // createdAt number (ms ya seconds) ya Firestore Timestamp —
            // teeno samjho. Pehle sirf number padha jata tha, isliye
            // Timestamp wala purana order har sync par "abhi ka"
            // bankar naye order se upar aa jata tha.
            createdAt = doc.numberField("createdAt")?.toLong()?.let {
                if (it in 1 until 100_000_000_000L) it * 1_000L else it
            } ?: doc.getTimestamp("createdAt")?.toDate()?.time
                ?: doc.numberField("updatedAt")?.toLong()
                ?: System.currentTimeMillis()
        )
    }
}

