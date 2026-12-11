package com.aistudio.govinto.vendor.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach

/**
 * Room + Firestore: Firestore is the source of truth; every listener
 * batch is mirrored into Room. The mirror is a fallback only — if a
 * live listener fails, the ViewModel shows the last cached
 * products/orders with an error + retry instead of a blank screen.
 * It is NOT a full offline mode: writes always go to Firestore first
 * and are cached locally only after Firestore accepts them. Cache
 * write failures are logged and swallowed so they can never kill a
 * live listener.
 */
class VendorRepository(
    private val dao: VendorDao,
    private val firebase: FirebaseVendorService = FirebaseVendorService()
) {
    val userSession: Flow<UserSession?> = dao.getUserSession()

    suspend fun saveUserSession(session: UserSession) = dao.insertUserSession(session)

    suspend fun cachedProductsSnapshot(shopId: String): List<ShopProduct> =
        dao.getProducts(shopId).firstOrNull().orEmpty()

    suspend fun cachedOrdersSnapshot(shopId: String): List<VendorOrder> =
        dao.getOrders(shopId).firstOrNull().orEmpty()

    /** Sign-out: cached shop data must not leak to the next account. */
    suspend fun clearCachedShopData() {
        runCatching {
            dao.clearOrders()
            dao.clearProducts()
            dao.clearShops()
        }.onFailure { Log.w(TAG, "Cache clear failed", it) }
    }

    // ---- Shop ----

    suspend fun loadMyShop(): Shop? {
        val shop = firebase.getMyShop() ?: return dao.getShopByCloudId(
            FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        )
        runCatching { dao.insertShop(shop) }
            .onFailure { Log.w(TAG, "Shop cache write failed", it) }
        return shop
    }

    suspend fun saveShop(shop: Shop): Shop {
        val saved = firebase.saveShop(shop)
        runCatching { dao.insertShop(saved) }
            .onFailure { Log.w(TAG, "Shop cache write failed", it) }
        return saved
    }

    /** Immediate open/closed toggle; throws on failure (see service). */
    suspend fun setShopOpen(isOpen: Boolean) = firebase.setShopOpen(isOpen)

    /** True only when the token actually landed on the shop document. */
    suspend fun saveFcmToken(token: String): Boolean = firebase.saveFcmToken(token)

    suspend fun clearFcmToken(deviceToken: String?) = firebase.clearFcmToken(deviceToken)

    /** Live shop document; every update is mirrored in Room. */
    fun myShopFlow(): Flow<Shop?> = firebase.myShopFlow().onEach { shop ->
        if (shop != null) {
            runCatching { dao.insertShop(shop) }
                .onFailure { Log.w(TAG, "Shop cache write failed", it) }
        }
    }

    // ---- Products ----

    /** Live products; every batch is mirrored in Room. */
    fun productsFlow(shopId: String): Flow<List<ShopProduct>> =
        firebase.productsFlow(shopId).onEach { products ->
            runCatching {
                for (product in products) {
                    val existing = dao.getProductByCloudId(product.cloudId)
                    dao.insertProduct(if (existing != null) product.copy(id = existing.id) else product)
                }
            }.onFailure { Log.w(TAG, "Products cache write failed", it) }
        }

    suspend fun saveProduct(
        shopId: String,
        product: ShopProduct,
        imageUri: String,
        stockExplicitlySet: Boolean
    ): ShopProduct {
        val saved = firebase.saveProduct(shopId, product, imageUri, stockExplicitlySet)
        runCatching {
            val existing = dao.getProductByCloudId(saved.cloudId)
            dao.insertProduct(if (existing != null) saved.copy(id = existing.id) else saved)
        }.onFailure { Log.w(TAG, "Product cache write failed", it) }
        return saved
    }

    suspend fun deleteProduct(shopId: String, product: ShopProduct) {
        if (product.cloudId.isNotBlank()) firebase.deleteProduct(shopId, product.cloudId)
        if (product.cloudId.isNotBlank()) dao.deleteProductByCloudId(product.cloudId)
    }

    suspend fun setProductAvailable(shopId: String, product: ShopProduct, isAvailable: Boolean) {
        if (product.cloudId.isNotBlank()) {
            firebase.updateProductAvailability(shopId, product.cloudId, isAvailable)
        }
        dao.insertProduct(product.copy(isAvailable = isAvailable))
    }

    // ---- Orders ----

    /** Live orders for the shop; every batch is mirrored in Room. */
    fun ordersFlow(shopId: String): Flow<List<VendorOrder>> =
        firebase.ordersFlow(shopId).onEach { orders ->
            runCatching {
                for (order in orders) {
                    val existing = dao.getOrderByCloudId(order.cloudId)
                    dao.insertOrder(if (existing != null) order.copy(id = existing.id) else order)
                }
            }.onFailure { Log.w(TAG, "Orders cache write failed", it) }
        }

    private suspend fun cacheOrder(updated: VendorOrder, localId: Int): VendorOrder {
        runCatching { dao.insertOrder(updated.copy(id = localId)) }
            .onFailure { Log.w(TAG, "Order cache write failed", it) }
        return updated
    }

    suspend fun acceptOrder(order: VendorOrder): VendorOrder =
        cacheOrder(firebase.acceptOrder(order.cloudId), order.id)

    suspend fun packOrder(order: VendorOrder): VendorOrder =
        cacheOrder(firebase.packOrder(order.cloudId), order.id)

    suspend fun handoverToRider(order: VendorOrder, otpEntered: String): VendorOrder =
        cacheOrder(firebase.handoverToRider(order.cloudId, otpEntered), order.id)

    // No vendor mark-delivered: the rider delivers (see service).

    suspend fun cancelOrder(order: VendorOrder): VendorOrder {
        val updated = firebase.cancelOrder(order.cloudId)
        if (updated.stockRestoredAt == 0L) {
            // Stock is already back; only the Firestore marker is pending
            // (denied until the round-3 rules redeploy). Remember locally
            // so reconciliation retries the marker, never the restock.
            runCatching { dao.insertRestockMarker(RestockMarker(order.cloudId)) }
                .onFailure { Log.w(TAG, "Restock marker save failed", it) }
        }
        return cacheOrder(updated, order.id)
    }

    /**
     * CR-2 reconciliation for one cancelled order without a restock
     * marker (customer cancel, or a vendor cancel whose marker write
     * was denied). Throws on denial — the caller logs and retries on
     * the next launch; never surfaces as a user error.
     */
    suspend fun reconcileCancelledOrder(order: VendorOrder) {
        val alreadyRestocked = dao.getRestockMarkerIds().contains(order.cloudId)
        val done = firebase.reconcileCancelledOrder(order.cloudId, alreadyRestocked)
        if (done) {
            runCatching { dao.deleteRestockMarker(order.cloudId) }
                .onFailure { Log.w(TAG, "Restock marker delete failed", it) }
        }
    }

    private companion object {
        const val TAG = "VendorRepository"
    }
}
