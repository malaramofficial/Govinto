package com.aistudio.govinto.vendor.data

import android.net.Uri
import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.Date

/**
 * Firestore access for the shopkeeper app. Same Firebase project as the
 * customer app (govinto-3b4ca), same collections: "shops",
 * "shops/{shopId}/products" and top-level "orders". Firestore is the source
 * of truth; Room only mirrors what the listener delivers.
 *
 * Closed-app notifications: the GitHub Actions FCM poller on the main
 * branch sends the push; VendorMessagingService shows it and this service
 * saves the device token on the shop document ("fcmToken").
 *
 * Round-3 rules note: the canonical round-3 firestore.rules in this repo
 * still need a console redeploy (with Rohit) before the stockRestoredAt
 * marker write is allowed. Until then that one write is denied — the code
 * catches it, logs it and retries on the next launch; everything else
 * (including the vendor-cancel restock transaction) already passes the
 * deployed rules. Nothing here may crash on that denial.
 */
class FirebaseVendorService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val shopsCollection = firestore.collection("shops")
    private val ordersCollection = firestore.collection("orders")
    private val cloudinary = CloudinaryImageService()

    private fun requireUid(): String = auth.currentUser?.uid ?: error("Google login required")

    // ---- Defensive document readers -------------------------------------
    // Firestore's typed getters (getString/getLong/...) throw on a type
    // mismatch, so one legacy/malformed document used to crash the whole
    // listener. These safe casts accept Number/Timestamp/Date/String
    // variants and fall back instead of throwing.

    private fun DocumentSnapshot.safeString(key: String): String =
        (get(key) as? String).orEmpty()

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
        is Number -> v.toInt() != 0
        else -> null
    }

    /** Epoch-ms from a Number, a Firestore Timestamp, a Date or a numeric String. */
    private fun DocumentSnapshot.safeEpochMillis(key: String): Long? = when (val v = get(key)) {
        is Number -> v.toLong()
        is Timestamp -> v.toDate().time
        is Date -> v.time
        is String -> v.toLongOrNull()
        else -> null
    }

    // ---- Shop (document id == owner uid; one shop per shopkeeper) ----

    suspend fun saveShop(shop: Shop): Shop {
        val uid = requireUid()
        // Service-layer validation (the UI checks too, but never trust it).
        require(shop.nameEn.isNotBlank() || shop.nameHi.isNotBlank()) {
            "Dukaan ka naam zaroori hai"
        }
        require(shop.ownerName.isNotBlank()) { "Malik ka naam zaroori hai" }
        val phone = ShopLogic.normalizeIndianMobile(shop.phone)
            ?: throw IllegalArgumentException("Sahi 10-digit mobile number daalein")
        val category = ShopLogic.canonicalCategory(shop.category)
        val now = System.currentTimeMillis()
        val ref = shopsCollection.document(uid)
        val existing = ref.get().await()
        // Customer Home orders by nameEn — never leave it blank.
        val nameEn = shop.nameEn.trim().ifBlank { shop.nameHi.trim() }
        val data = hashMapOf<String, Any>(
            "ownerUid" to uid,
            "nameEn" to nameEn,
            "ownerName" to shop.ownerName.trim(),
            "phone" to phone,
            "category" to category,
            "isOpen" to shop.isOpen,
            "updatedAt" to now,
            // Rules cap the radius at 10 km; the decided model is 8 km.
            "deliveryRadiusKm" to (shop.deliveryRadiusKm.coerceIn(0.0, 10.0)
                .takeIf { it > 0 } ?: 8.0)
        )
        // Optional text: a blank form field must not wipe a stored value
        // (stale form on a second device). Only write when non-blank, or
        // when there is nothing stored yet.
        fun putOptional(key: String, value: String) {
            val trimmed = value.trim()
            if (trimmed.isNotBlank() || !existing.exists() ||
                existing.safeString(key).isBlank()
            ) {
                data[key] = trimmed
            }
        }
        putOptional("nameHi", shop.nameHi)
        // Area GPS se aata hai, address haath se likha nahi jata
        // (Rohit, 2026-12-17) — dono hamesha likho taaki purana
        // haath-likha pata saaf ho jaye, blank bhi.
        data["area"] = shop.area.trim()
        data["address"] = shop.address.trim()
        // createdAt is written once, at registration — never rewritten.
        if (!existing.exists()) data["createdAt"] = now
        // Service-area gate: only write the GPS point when we have one —
        // a null here would delete the field under merge().
        if (shop.shopLat != null) data["shopLat"] = shop.shopLat
        if (shop.shopLng != null) data["shopLng"] = shop.shopLng
        // Merge, don't replace — a plain set() would wipe the shop's
        // fcmToken (and any other field another writer stored).
        ref.set(data, SetOptions.merge()).await()
        return shop.copy(
            cloudId = uid,
            ownerUid = uid,
            nameEn = nameEn,
            phone = phone,
            category = category,
            updatedAt = now
        )
    }

    /**
     * Opens/closes the shop immediately (the daily toggle). Partial
     * update of isOpen + updatedAt ONLY — never routed through the
     * full profile form/saveShop, whose validation (e.g. a legacy
     * shop's still-empty phone) must not block toggling. Throws on
     * failure (offline, rules denial, missing doc) so the caller can
     * show the error instead of failing silently.
     */
    suspend fun setShopOpen(isOpen: Boolean) {
        val uid = requireUid()
        shopsCollection.document(uid)
            .update(ShopLogic.shopOpenUpdate(isOpen, System.currentTimeMillis()))
            .await()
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
     * registration must not create a half-empty shop document.
     * Returns true only when the token was actually saved, so the
     * caller can retry later instead of assuming success.
     */
    suspend fun saveFcmToken(token: String): Boolean {
        val uid = auth.currentUser?.uid ?: return false
        val ref = shopsCollection.document(uid)
        if (!ref.get().await().exists()) return false
        ref.update(
            mapOf(
                "fcmToken" to token,
                "updatedAt" to System.currentTimeMillis()
            )
        ).await()
        return true
    }

    /**
     * Removes this device's FCM token from the shop document on sign-out,
     * so the previous shop's pushes stop arriving on this device. Only
     * clears when the stored token is this device's (another device may
     * have registered since). Best-effort: never blocks sign-out.
     */
    suspend fun clearFcmToken(deviceToken: String?) {
        val uid = auth.currentUser?.uid ?: return
        val ref = shopsCollection.document(uid)
        val doc = ref.get().await()
        if (!doc.exists()) return
        val stored = doc.safeString("fcmToken")
        if (stored.isBlank()) return
        if (deviceToken != null && stored != deviceToken) return
        ref.update(
            mapOf(
                "fcmToken" to "",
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
                val shop = snapshot?.takeIf { it.exists() }?.let { doc ->
                    runCatching { documentToShop(doc) }
                        .onFailure { Log.w(TAG, "Bad shop document ${doc.id}", it) }
                        .getOrNull()
                }
                trySend(shop)
            }
        awaitClose { registration.remove() }
    }

    private fun documentToShop(doc: DocumentSnapshot): Shop {
        return Shop(
            cloudId = doc.id,
            ownerUid = doc.safeString("ownerUid"),
            nameEn = doc.safeString("nameEn"),
            nameHi = doc.safeString("nameHi"),
            ownerName = doc.safeString("ownerName"),
            // Legacy shops may carry only ownerPhone.
            phone = doc.safeString("phone").ifBlank { doc.safeString("ownerPhone") },
            area = doc.safeString("area"),
            address = doc.safeString("address"),
            category = ShopLogic.canonicalCategory(doc.safeString("category")),
            isOpen = doc.safeBoolean("isOpen") ?: true,
            createdAt = doc.safeEpochMillis("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.safeEpochMillis("updatedAt") ?: System.currentTimeMillis(),
            // Service-area gate: registered GPS point + radius.
            shopLat = doc.safeDouble("shopLat"),
            shopLng = doc.safeDouble("shopLng"),
            deliveryRadiusKm = doc.safeDouble("deliveryRadiusKm") ?: 8.0
        )
    }

    // ---- Products (subcollection shops/{shopId}/products) ----

    /**
     * Saves a product. On edit this is a merge inside a transaction that
     * re-reads the current document: fields this app does not know are
     * kept, createdAt is never rewritten, and stockQty is written ONLY
     * when the shopkeeper explicitly changed it in the form
     * ([stockExplicitlySet]) — otherwise the live stock (which orders
     * may have decremented since the form opened) is kept, never
     * resurrected from the stale form value.
     */
    suspend fun saveProduct(
        shopId: String,
        product: ShopProduct,
        imageUri: String,
        stockExplicitlySet: Boolean
    ): ShopProduct {
        requireUid()
        require(shopId.isNotBlank()) { "Shop must be registered before adding products" }
        require(product.nameEn.isNotBlank() || product.nameHi.isNotBlank()) {
            "Samaan ka naam zaroori hai"
        }
        require(product.pricePaise > 0) { "Keemat 0 se zyada honi chahiye" }
        require(product.stockQty >= 0) { "Stock 0 ya usse zyada hona chahiye" }
        val collection = shopsCollection.document(shopId).collection("products")
        val isNew = product.cloudId.isBlank()
        val doc = if (isNew) collection.document() else collection.document(product.cloudId)
        var imageUrl = product.imageUrl
        if (imageUri.isNotBlank()) {
            imageUrl = cloudinary.uploadImage(Uri.parse(imageUri), doc.id)
        }
        val now = System.currentTimeMillis()
        if (isNew) {
            val data = hashMapOf<String, Any>(
                "shopId" to shopId,
                "nameEn" to product.nameEn.trim(),
                "nameHi" to product.nameHi.trim(),
                "pricePaise" to product.pricePaise,
                "unit" to product.unit.trim(),
                "stockQty" to product.stockQty,
                "imageUrl" to imageUrl,
                "isAvailable" to product.isAvailable,
                "createdAt" to now,
                "updatedAt" to now
            )
            doc.set(data).await()
            return product.copy(
                cloudId = doc.id, shopId = shopId, imageUrl = imageUrl,
                createdAt = now, updatedAt = now
            )
        }
        var effectiveStock = product.stockQty
        firestore.runTransaction { tx ->
            val snap = tx.get(doc)
            require(snap.exists()) {
                "Ye samaan delete ho chuka hai — list refresh karke phir try karein"
            }
            val currentStock = (snap.safeLong("stockQty") ?: snap.safeLong("stock") ?: 0L).toInt()
            effectiveStock = if (stockExplicitlySet) product.stockQty else currentStock
            val data = hashMapOf<String, Any>(
                "shopId" to shopId,
                "nameEn" to product.nameEn.trim(),
                "nameHi" to product.nameHi.trim(),
                "pricePaise" to product.pricePaise,
                "unit" to product.unit.trim(),
                "imageUrl" to imageUrl,
                "isAvailable" to product.isAvailable,
                "updatedAt" to now
            )
            // Write stockQty only on an explicit change — or when the
            // stored document has no stockQty at all (legacy "stock"
            // only), because the rules require the field to exist.
            if (stockExplicitlySet || snap.get("stockQty") == null) {
                data["stockQty"] = effectiveStock
            }
            tx.set(doc, data, SetOptions.merge())
            null
        }.await()
        return product.copy(
            cloudId = doc.id, shopId = shopId, imageUrl = imageUrl,
            stockQty = effectiveStock, updatedAt = now
        )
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

    /**
     * Live products for a shop, newest first. No orderBy in the query:
     * Firestore silently excludes documents missing the orderBy field,
     * which made legacy products invisible/uneditable here while
     * customers could still see them. Sorted client-side instead.
     * One malformed document is skipped, never crashes the list.
     */
    fun productsFlow(shopId: String): Flow<List<ShopProduct>> = callbackFlow {
        val registration = shopsCollection.document(shopId).collection("products")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val products = snapshot?.documents?.mapNotNull { doc ->
                    runCatching { documentToProduct(doc, shopId) }
                        .onFailure { Log.w(TAG, "Bad product document ${doc.id}", it) }
                        .getOrNull()
                }.orEmpty().sortedByDescending { it.createdAt }
                trySend(products)
            }
        awaitClose { registration.remove() }
    }

    private fun documentToProduct(doc: DocumentSnapshot, shopId: String): ShopProduct {
        val pricePaise = doc.safeLong("pricePaise")
            ?: PriceFormat.legacyToPaise(doc.get("price"))
        return ShopProduct(
            cloudId = doc.id,
            shopId = doc.safeString("shopId").ifBlank { shopId },
            nameEn = doc.safeString("nameEn"),
            nameHi = doc.safeString("nameHi"),
            pricePaise = pricePaise,
            unit = doc.safeString("unit"),
            stockQty = (doc.safeLong("stockQty") ?: doc.safeLong("stock") ?: 0L).toInt(),
            imageUrl = doc.safeString("imageUrl"),
            isAvailable = doc.safeBoolean("isAvailable") ?: true,
            createdAt = doc.safeEpochMillis("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.safeEpochMillis("updatedAt") ?: System.currentTimeMillis()
        )
    }

    // ---- Orders (top-level "orders", shared with the customer app) ----

    /**
     * Live orders for a shop, newest first. Sorted client-side: an equality
     * filter plus orderBy on another field would need a composite Firestore
     * index, and a missing index fails the listener at runtime. One
     * malformed document is skipped, never crashes the list.
     */
    fun ordersFlow(shopId: String): Flow<List<VendorOrder>> = callbackFlow {
        val registration = ordersCollection.whereEqualTo("shopId", shopId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val orders = snapshot?.documents?.mapNotNull { doc ->
                    runCatching { documentToOrder(doc) }
                        .onFailure { Log.w(TAG, "Bad order document ${doc.id}", it) }
                        .getOrNull()
                }.orEmpty().sortedByDescending { it.createdAt }
                trySend(orders)
            }
        awaitClose { registration.remove() }
    }

    /**
     * Transactional status transition: re-reads the order and checks the
     * transition is still legal from the CURRENT status before writing,
     * so a customer-cancel vs vendor-accept race (or a double tap)
     * cannot last-write-win into an illegal state. [validate] runs
     * inside the transaction against the fresh order.
     */
    private suspend fun transitionOrder(
        orderId: String,
        to: OrderStatus,
        validate: (VendorOrder) -> Unit = {},
        // Extra fields merged into the same update (e.g. pickedUpAt on
        // handover). Receives the fresh doc so it can stay idempotent.
        // status/updatedAt always win over anything returned here.
        extraFields: (current: VendorOrder, doc: DocumentSnapshot, now: Long) -> Map<String, Any> =
            { _, _, _ -> emptyMap() }
    ): VendorOrder {
        requireUid()
        val ref = ordersCollection.document(orderId)
        val now = System.currentTimeMillis()
        return firestore.runTransaction { tx ->
            val doc = tx.get(ref)
            require(doc.exists()) { "Order nahi mila" }
            val current = documentToOrder(doc)
            require(OrderLogic.canTransition(current.orderStatus, to)) {
                "Order ${current.status} se ${to.name} nahi ho sakta — list refresh karein"
            }
            validate(current)
            val update = LinkedHashMap<String, Any>()
            update.putAll(extraFields(current, doc, now))
            update["status"] = to.name
            update["updatedAt"] = now
            tx.update(ref, update)
            current.copy(status = to.name, updatedAt = now)
        }.await()
    }

    /** Accept a new order. The pickup OTP stays the customer's — never regenerated. */
    suspend fun acceptOrder(orderId: String): VendorOrder =
        transitionOrder(orderId, OrderStatus.ACCEPTED)

    /** Mark the order packed. The delivery OTP stays the customer's — never regenerated. */
    suspend fun packOrder(orderId: String): VendorOrder =
        transitionOrder(orderId, OrderStatus.PACKED)

    /**
     * Hand over to the rider who self-accepted the order in the rider
     * app. Requires a non-blank riderId (a rider must actually have
     * accepted) and the pickup OTP the rider states. The rider's name
     * on the order is theirs — the vendor never overwrites it.
     */
    suspend fun handoverToRider(orderId: String, otpEntered: String): VendorOrder =
        transitionOrder(
            orderId,
            OrderStatus.OUT_FOR_DELIVERY,
            validate = { current ->
                require(current.riderId.isNotBlank()) {
                    "Abhi koi rider assign nahi hua — rider ke accept karne ke baad handover karein"
                }
                // Wrong OTP throws BEFORE any write — status and
                // pickedUpAt both stay untouched.
                require(current.pickupOtp.isNotBlank() && otpEntered.trim() == current.pickupOtp) {
                    "Pickup OTP galat hai — rider se sahi OTP lekar phir try karein"
                }
            },
            // pickedUpAt (epoch-ms) in the same update: starts the
            // customer's 30-minute countdown. Idempotent — an existing
            // positive value is never overwritten (see OrderLogic).
            // NOTE: firestore.rules must allow pickedUpAt on this
            // transition or the whole handover update is denied.
            extraFields = { _, doc, now ->
                OrderLogic.handoverExtraFields(doc.safeEpochMillis("pickedUpAt"), now)
            }
        )

    // There is deliberately no vendor mark-delivered: the rider delivers
    // and marks DELIVERED after verifying the customer's delivery OTP.

    /**
     * Cancel a PLACED/ACCEPTED order and put its stock back, in ONE
     * transaction: re-read the order, require it is still cancellable
     * (PACKED can never be cancelled), aggregate quantities per
     * product, re-read each product, stockQty += qty (skipping deleted
     * products), then set CANCELLED. Double-tap / double-cancel cannot
     * restock twice because the second run sees CANCELLED.
     *
     * The stockRestoredAt marker is a separate write afterwards: the
     * round-3 rules only allow it on a CANCELLED -> CANCELLED update,
     * and until those rules are redeployed it is denied. That denial is
     * caught and logged; the caller records a local RestockMarker so
     * the reconciliation retries the marker (only the marker) later
     * instead of restocking again.
     */
    suspend fun cancelOrder(orderId: String): VendorOrder {
        requireUid()
        val ref = ordersCollection.document(orderId)
        val now = System.currentTimeMillis()
        val cancelled = firestore.runTransaction { tx ->
            val doc = tx.get(ref)
            require(doc.exists()) { "Order nahi mila" }
            val current = documentToOrder(doc)
            require(OrderLogic.canTransition(current.orderStatus, OrderStatus.CANCELLED)) {
                if (current.orderStatus == OrderStatus.PACKED) {
                    "Packed order cancel nahi hoga"
                } else {
                    "Order ${current.status} se cancel nahi ho sakta — list refresh karein"
                }
            }
            val restock = OrderLogic.restockQuantities(current.items)
            // All reads before any write (Firestore transaction rule).
            val productRefs = restock.keys.map { productId ->
                shopsCollection.document(current.shopId)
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
            tx.update(ref, mapOf<String, Any>("status" to OrderStatus.CANCELLED.name, "updatedAt" to now))
            current.copy(status = OrderStatus.CANCELLED.name, updatedAt = now)
        }.await()
        val markerAt = runCatching { writeStockRestoredMarker(orderId) }
            .onFailure {
                Log.w(TAG, "stockRestoredAt marker denied for $orderId " +
                    "(expected until round-3 rules redeploy); will retry", it)
            }
            .getOrNull()
        return if (markerAt != null) cancelled.copy(stockRestoredAt = markerAt) else cancelled
    }

    /** Writes the CR-2 restock marker; returns its epoch-ms. Throws on denial. */
    private suspend fun writeStockRestoredMarker(orderId: String): Long {
        val now = System.currentTimeMillis()
        ordersCollection.document(orderId).update(
            mapOf("stockRestoredAt" to now, "updatedAt" to now)
        ).await()
        return now
    }

    /**
     * Reconciles a CANCELLED order whose stock has not been put back
     * yet (typically a customer cancel — the customer client cannot
     * increase stock). One transaction: re-read, require still
     * CANCELLED with no marker, restock per product (skipping deleted
     * products) and set stockRestoredAt — atomic, so it can never
     * restock twice. Until the round-3 rules are redeployed the marker
     * write is denied and the WHOLE transaction fails, so no partial
     * restock happens; the caller logs and retries next launch.
     *
     * When [alreadyRestocked] is true this device already restocked the
     * order at vendor-cancel time and only the marker is retried.
     * Returns true when the marker is in place afterwards.
     */
    suspend fun reconcileCancelledOrder(orderId: String, alreadyRestocked: Boolean): Boolean {
        requireUid()
        val ref = ordersCollection.document(orderId)
        val now = System.currentTimeMillis()
        return firestore.runTransaction { tx ->
            val doc = tx.get(ref)
            if (!doc.exists()) return@runTransaction false
            val current = documentToOrder(doc)
            if (current.orderStatus != OrderStatus.CANCELLED) return@runTransaction false
            if (current.stockRestoredAt > 0) return@runTransaction true
            if (!alreadyRestocked) {
                val restock = OrderLogic.restockQuantities(current.items)
                val productRefs = restock.keys.map { productId ->
                    shopsCollection.document(current.shopId)
                        .collection("products").document(productId)
                }
                val productSnaps = productRefs.map { tx.get(it) }
                for ((index, entry) in restock.entries.withIndex()) {
                    val snap = productSnaps[index]
                    if (!snap.exists()) {
                        Log.w(TAG, "Reconcile restock skip: product ${entry.key} deleted (order $orderId)")
                        continue
                    }
                    val stock = snap.safeLong("stockQty") ?: snap.safeLong("stock") ?: 0L
                    tx.update(
                        productRefs[index],
                        mapOf<String, Any>("stockQty" to stock + entry.value, "updatedAt" to now)
                    )
                }
            }
            tx.update(ref, mapOf<String, Any>("stockRestoredAt" to now, "updatedAt" to now))
            true
        }.await()
    }

    @Suppress("UNCHECKED_CAST")
    fun documentToOrder(doc: DocumentSnapshot): VendorOrder {
        val items = (doc.get("items") as? List<*>)?.mapNotNull { raw ->
            (raw as? Map<String, Any>)?.let { map ->
                OrderItem(
                    productId = map["productId"] as? String ?: "",
                    // Canonical keys (CR-3): nameEn/nameHi/quantity/unit.
                    // Legacy fallback: orders written before the fix used name/qty.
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
        val totalPaise = doc.safeLong("totalPaise")
            ?: OrderLogic.orderTotal(items)
        // Legacy "NEW" status (pre-CR-1 vendor builds) maps to PLACED;
        // anything else unrecognised stays raw and reads as UNKNOWN.
        val rawStatus = doc.safeString("status").ifBlank { OrderStatus.PLACED.name }
        val status = if (rawStatus == "NEW") OrderStatus.PLACED.name else rawStatus
        return VendorOrder(
            cloudId = doc.id,
            shopId = doc.safeString("shopId"),
            // Canonical header keys; fall back to the legacy single fields.
            shopNameEn = doc.safeString("shopNameEn").ifBlank { doc.safeString("shopName") },
            shopNameHi = doc.safeString("shopNameHi"),
            customerUid = doc.safeString("customerUid"),
            customerName = doc.safeString("customerName"),
            customerPhone = doc.safeString("customerPhone"),
            deliveryAddress = doc.safeString("deliveryAddress")
                .ifBlank { doc.safeString("customerAddress") },
            itemsJson = OrderItemsJson.encode(items),
            subtotalPaise = doc.safeLong("subtotalPaise") ?: 0L,
            deliveryFeePaise = doc.safeLong("deliveryFeePaise") ?: 0L,
            totalPaise = totalPaise,
            paymentMethod = doc.safeString("paymentMethod"),
            deliveryDistanceKm = doc.safeDouble("deliveryDistanceKm"),
            status = status,
            pickupOtp = doc.safeString("pickupOtp"),
            // The vendor never needs the delivery OTP (the rider verifies
            // it) — do not even keep it in memory/cache.
            deliveryOtp = "",
            riderId = doc.safeString("riderId"),
            riderName = doc.safeString("riderName"),
            stockRestoredAt = doc.safeEpochMillis("stockRestoredAt") ?: 0L,
            createdAt = doc.safeEpochMillis("createdAt") ?: System.currentTimeMillis(),
            updatedAt = doc.safeEpochMillis("updatedAt") ?: System.currentTimeMillis()
        )
    }

    private companion object {
        const val TAG = "FirebaseVendorService"
    }
}
