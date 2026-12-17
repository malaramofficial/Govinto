package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface GoVintoDao {
    @Query("SELECT * FROM user_session WHERE id = 0")
    fun getUserSession(): Flow<UserSession?>

    @Query("SELECT COUNT(*) FROM listings")
    suspend fun getListingsCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserSession(session: UserSession)

    @Query("SELECT * FROM listings ORDER BY createdAt DESC")
    fun getAllListings(): Flow<List<Listing>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertListing(listing: Listing)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllListings(listings: List<Listing>)

    @Query("SELECT * FROM listings WHERE id = :id")
    fun getListingById(id: Int): Flow<Listing?>

    @Query("DELETE FROM listings WHERE id = :id")
    suspend fun deleteListing(id: Int)

    @Query("SELECT * FROM listings WHERE cloudId = :cloudId LIMIT 1")
    suspend fun getListingByCloudId(cloudId: String): Listing?

    @Query("DELETE FROM listings WHERE cloudId = :cloudId")
    suspend fun deleteListingByCloudId(cloudId: String)

    @Query("SELECT cloudId FROM listings WHERE cloudId != ''")
    suspend fun getAllCloudIds(): List<String>

    @Query("DELETE FROM listings WHERE cloudId != '' AND cloudId NOT IN (:cloudIds)")
    suspend fun deleteStaleCloudListings(cloudIds: List<String>)

    @Query("SELECT * FROM chat_messages WHERE listingId = :listingId ORDER BY timestamp ASC")
    fun getChatMessages(listingId: Int): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessage)

    // ---- Shop ordering (Room v5) ----

    @Query("SELECT * FROM shops ORDER BY name ASC")
    fun getAllShops(): Flow<List<Shop>>

    /** Cache-presence checks for the sync TTL: an empty cache always syncs. */
    @Query("SELECT COUNT(*) FROM shops")
    suspend fun getShopsCount(): Int

    @Query("SELECT COUNT(*) FROM shop_products WHERE shopId = :shopId")
    suspend fun getProductsCountForShop(shopId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShop(shop: Shop)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllShops(shops: List<Shop>)

    @Query("SELECT * FROM shop_products WHERE shopId = :shopId ORDER BY nameEn ASC")
    fun getProductsForShop(shopId: String): Flow<List<ShopProduct>>

    /** Every cached product, for cross-shop item search (local only, no reads). */
    @Query("SELECT * FROM shop_products ORDER BY nameEn ASC")
    fun getAllProducts(): Flow<List<ShopProduct>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProducts(products: List<ShopProduct>)

    @Query("DELETE FROM shop_products WHERE shopId = :shopId")
    suspend fun deleteProductsForShop(shopId: String)

    /** Orders are uid-scoped: a second account on this phone must never see the first account's orders/OTPs. */
    @Query("SELECT * FROM customer_orders WHERE customerUid = :uid ORDER BY createdAt DESC")
    fun getOrdersForUser(uid: String): Flow<List<CustomerOrder>>

    @Query("DELETE FROM customer_orders")
    suspend fun deleteAllOrders()

    @Query("DELETE FROM customer_orders WHERE customerUid = :uid")
    suspend fun deleteOrdersForUser(uid: String)

    @Query("DELETE FROM shops")
    suspend fun deleteAllShops()

    @Query("DELETE FROM shop_products WHERE shopId NOT IN (:shopIds)")
    suspend fun deleteProductsOfMissingShops(shopIds: List<String>)

    @Query("DELETE FROM shop_products")
    suspend fun deleteAllProducts()

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAllChatMessages()

    @Query("SELECT * FROM customer_orders WHERE orderId = :orderId LIMIT 1")
    fun getOrderById(orderId: String): Flow<CustomerOrder?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: CustomerOrder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllOrders(orders: List<CustomerOrder>)
}
