package com.aistudio.govinto.vendor.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VendorDao {
    @Query("SELECT * FROM user_session WHERE id = 0")
    fun getUserSession(): Flow<UserSession?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserSession(session: UserSession)

    @Query("SELECT * FROM shops WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getShopByCloudId(cloudId: String): Shop?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShop(shop: Shop)

    @Query("SELECT * FROM shop_products WHERE shopId = :shopId ORDER BY createdAt DESC")
    fun getProducts(shopId: String): Flow<List<ShopProduct>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: ShopProduct)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProducts(products: List<ShopProduct>)

    @Query("SELECT * FROM shop_products WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getProductByCloudId(cloudId: String): ShopProduct?

    @Query("DELETE FROM shop_products WHERE cloudId = :cloudId")
    suspend fun deleteProductByCloudId(cloudId: String)

    @Query("SELECT * FROM vendor_orders WHERE shopId = :shopId ORDER BY createdAt DESC")
    fun getOrders(shopId: String): Flow<List<VendorOrder>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: VendorOrder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllOrders(orders: List<VendorOrder>)

    @Query("SELECT * FROM vendor_orders WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getOrderByCloudId(cloudId: String): VendorOrder?

    // ---- Restock markers (see RestockMarker) ----

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRestockMarker(marker: RestockMarker)

    @Query("SELECT orderId FROM restock_markers")
    suspend fun getRestockMarkerIds(): List<String>

    @Query("DELETE FROM restock_markers WHERE orderId = :orderId")
    suspend fun deleteRestockMarker(orderId: String)

    // ---- Sign-out cleanup: cached shop data must not leak to the next
    // account on this device. Restock markers and the user session
    // (language) deliberately survive. ----

    @Query("DELETE FROM shops")
    suspend fun clearShops()

    @Query("DELETE FROM shop_products")
    suspend fun clearProducts()

    @Query("DELETE FROM vendor_orders")
    suspend fun clearOrders()
}
