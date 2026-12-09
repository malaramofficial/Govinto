package com.aistudio.govinto.vendor.data

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

/**
 * Room + Firestore, same pattern as the customer app's GoVintoRepository:
 * Firestore is the source of truth; every listener batch is cached in Room
 * so the shop/orders screens work offline. A write goes to Firestore first
 * and is only cached locally after Firestore accepts it.
 */
class VendorRepository(
    private val dao: VendorDao,
    private val firebase: FirebaseVendorService = FirebaseVendorService()
) {
    val userSession: Flow<UserSession?> = dao.getUserSession()

    suspend fun saveUserSession(session: UserSession) = dao.insertUserSession(session)

    fun cachedProducts(shopId: String): Flow<List<ShopProduct>> = dao.getProducts(shopId)

    fun cachedOrders(shopId: String): Flow<List<VendorOrder>> = dao.getOrders(shopId)

    // ---- Shop ----

    suspend fun loadMyShop(): Shop? {
        val shop = firebase.getMyShop() ?: return dao.getShopByCloudId(
            FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
        )
        dao.insertShop(shop)
        return shop
    }

    suspend fun saveShop(shop: Shop): Shop {
        val saved = firebase.saveShop(shop)
        dao.insertShop(saved)
        return saved
    }

    /** Saves this device's FCM token on the shop document (see FirebaseVendorService). */
    suspend fun saveFcmToken(token: String) = firebase.saveFcmToken(token)

    /** Live shop document; every update is cached in Room. */
    fun myShopFlow(): Flow<Shop?> = firebase.myShopFlow().onEach { shop ->
        if (shop != null) dao.insertShop(shop)
    }

    // ---- Products ----

    /** Live products; every batch is cached in Room. */
    fun productsFlow(shopId: String): Flow<List<ShopProduct>> =
        firebase.productsFlow(shopId).onEach { products ->
            for (product in products) {
                val existing = dao.getProductByCloudId(product.cloudId)
                dao.insertProduct(if (existing != null) product.copy(id = existing.id) else product)
            }
        }

    suspend fun saveProduct(shopId: String, product: ShopProduct, imageUri: String): ShopProduct {
        val saved = firebase.saveProduct(shopId, product, imageUri)
        val existing = dao.getProductByCloudId(saved.cloudId)
        dao.insertProduct(if (existing != null) saved.copy(id = existing.id) else saved)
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

    /** Live orders for the shop; every batch is cached in Room. */
    fun ordersFlow(shopId: String): Flow<List<VendorOrder>> =
        firebase.ordersFlow(shopId).onEach { orders ->
            for (order in orders) {
                val existing = dao.getOrderByCloudId(order.cloudId)
                dao.insertOrder(if (existing != null) order.copy(id = existing.id) else order)
            }
        }

    suspend fun acceptOrder(order: VendorOrder): VendorOrder {
        val updated = firebase.acceptOrder(order.cloudId)
        dao.insertOrder(updated.copy(id = order.id))
        return updated
    }

    suspend fun packOrder(order: VendorOrder): VendorOrder {
        val updated = firebase.packOrder(order.cloudId)
        dao.insertOrder(updated.copy(id = order.id))
        return updated
    }

    suspend fun handoverToRider(order: VendorOrder, riderName: String, otpEntered: String): VendorOrder {
        val updated = firebase.handoverToRider(order.cloudId, riderName, otpEntered)
        dao.insertOrder(updated.copy(id = order.id))
        return updated
    }

    suspend fun markDelivered(order: VendorOrder, otpEntered: String): VendorOrder {
        val updated = firebase.markDelivered(order.cloudId, otpEntered)
        dao.insertOrder(updated.copy(id = order.id))
        return updated
    }

    suspend fun cancelOrder(order: VendorOrder): VendorOrder {
        val updated = firebase.cancelOrder(order.cloudId)
        dao.insertOrder(updated.copy(id = order.id))
        return updated
    }
}
