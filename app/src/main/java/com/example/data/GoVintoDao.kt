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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShop(shop: Shop)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllShops(shops: List<Shop>)

    @Query("SELECT * FROM shop_products WHERE shopId = :shopId ORDER BY nameEn ASC")
    fun getProductsForShop(shopId: String): Flow<List<ShopProduct>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProducts(products: List<ShopProduct>)

    @Query("DELETE FROM shop_products WHERE shopId = :shopId")
    suspend fun deleteProductsForShop(shopId: String)

    @Query("SELECT * FROM customer_orders ORDER BY createdAt DESC")
    fun getAllOrders(): Flow<List<CustomerOrder>>

    @Query("SELECT * FROM customer_orders WHERE orderId = :orderId LIMIT 1")
    fun getOrderById(orderId: String): Flow<CustomerOrder?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrder(order: CustomerOrder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllOrders(orders: List<CustomerOrder>)
}
