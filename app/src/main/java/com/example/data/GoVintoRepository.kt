package com.example.data

import android.content.Context
import androidx.room.withTransaction
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach

class GoVintoRepository(
    private val dao: GoVintoDao,
    private val database: AppDatabase? = null,
    private val firebase: FirebaseListingService = FirebaseListingService(),
    private val chat: ChatService = ChatService(),
    private val shops: ShopService = ShopService(),
    context: Context? = null
) {
    /**
     * Last-successful-sync timestamps (survive process death, unlike an
     * in-memory flag) so reopening the app inside a TTL window costs zero
     * Firestore reads — Room already renders the cached data instantly.
     * Null context (tests) = no TTL, always sync, as before.
     */
    private val syncPrefs = context?.applicationContext
        ?.getSharedPreferences("govinto_sync_cache", Context.MODE_PRIVATE)

    private fun lastSyncAt(key: String): Long = syncPrefs?.getLong(key, 0L) ?: 0L

    private fun markSynced(key: String) {
        syncPrefs?.edit()?.putLong(key, System.currentTimeMillis())?.apply()
    }
    /** Runs [block] in one Room transaction when the database handle is available. */
    private suspend fun <T> inTransaction(block: suspend () -> T): T =
        if (database != null) database.withTransaction { block() } else block()

    /**
     * Clears every per-account Room row (orders incl. OTPs/PII, cached chat).
     * Public catalogue (shops/products) stays. Called on sign-out and when a
     * different account signs in on this phone (M-3 privacy).
     */
    suspend fun clearAccountData() {
        inTransaction {
            dao.deleteAllOrders()
            dao.deleteAllChatMessages()
        }
        // The orders cache is gone, so its TTL timestamps must go too —
        // otherwise the same account signing back in within the TTL would
        // skip the sync and see an empty order list.
        syncPrefs?.let { prefs ->
            val editor = prefs.edit()
            prefs.all.keys
                .filter { it.startsWith(KEY_ORDERS_SYNCED_AT_PREFIX) }
                .forEach { editor.remove(it) }
            editor.apply()
        }
    }
    val userSession: Flow<UserSession?> = dao.getUserSession()
    val allListings: Flow<List<Listing>> = dao.getAllListings()

    suspend fun saveUserSession(session: UserSession) = dao.insertUserSession(session)

    suspend fun insertListing(listing: Listing) = dao.insertListing(listing)

    suspend fun getListingByCloudId(cloudId: String): Listing? = dao.getListingByCloudId(cloudId)

    suspend fun publishListing(listing: Listing): Listing {
        val cloudListing = firebase.publishListing(listing)
        dao.insertListing(cloudListing)
        return cloudListing
    }

    suspend fun deleteListing(listing: Listing) {
        if (listing.cloudId.isNotBlank()) firebase.deleteListing(listing.cloudId)
        dao.deleteListing(listing.id)
    }

    suspend fun toggleSold(listing: Listing): Listing {
        val newSold = !listing.isSold
        if (listing.cloudId.isNotBlank()) firebase.updateSold(listing.cloudId, newSold)
        val updated = listing.copy(isSold = newSold)
        dao.insertListing(updated)
        return updated
    }

    fun getListingById(id: Int): Flow<Listing?> = dao.getListingById(id)
    fun getChatMessages(listingId: Int): Flow<List<ChatMessage>> = dao.getChatMessages(listingId)

    /**
     * Syncs one page (latest 50) from Firestore into Room. The Firestore document
     * id is the stable identity: a re-sync keeps the local row id, so an open
     * detail/chat screen keeps working. Returns how many listings the page held.
     *
     * NOTE: old listings are no longer shown in the app (Home is shops now),
     * but this sync and the Firestore `listings` data are kept untouched so
     * existing chat conversations keep working and no data is deleted.
     */
    suspend fun syncListingsFromCloud(afterCreatedAt: Long? = null): Int {
        if (FirebaseAuth.getInstance().currentUser == null) return 0
        val cloudListings = firebase.fetchListings(afterCreatedAt = afterCreatedAt)
        for (cloud in cloudListings) {
            val existing = dao.getListingByCloudId(cloud.cloudId)
            dao.insertListing(if (existing != null) cloud.copy(id = existing.id) else cloud)
        }
        if (afterCreatedAt == null && cloudListings.isNotEmpty()) {
            dao.deleteStaleCloudListings(cloudListings.map { it.cloudId })
        }
        return cloudListings.size
    }

    // ---- Real Firestore chat ----

    suspend fun openChatRoom(listing: Listing): String = chat.ensureRoom(listing)

    /** Live Firestore messages for a room; every batch is also cached in Room. */
    fun chatMessagesFlow(roomId: String, listing: Listing): Flow<List<ChatMessage>> =
        chat.messagesFlow(roomId, listing.id).onEach { messages ->
            messages.forEach { dao.insertChatMessage(it) }
        }

    /** Sends via Firestore first; only then caches locally, so a failed send is never shown as sent. */
    suspend fun sendChatMessage(roomId: String, listing: Listing, text: String): ChatMessage {
        val sent = chat.sendMessage(roomId, listing, text)
        dao.insertChatMessage(sent)
        return sent
    }

    suspend fun listChatRooms(): List<ChatRoom> = chat.listRoomsForUser()

    // ---- Shop ordering ----

    val allShops: Flow<List<Shop>> = dao.getAllShops()

    /** Orders of one account only; blank uid (signed out) = no orders, never another account's. */
    fun ordersForUser(uid: String): Flow<List<CustomerOrder>> =
        if (uid.isBlank()) flowOf(emptyList()) else dao.getOrdersForUser(uid)

    fun getProductsForShop(shopId: String): Flow<List<ShopProduct>> = dao.getProductsForShop(shopId)

    /** One-shot Room catalogue read (reorder checks fresh stock/price after a sync). */
    suspend fun productsForShopOnce(shopId: String): List<ShopProduct> =
        dao.getProductsForShop(shopId).first()

    /** All Room-cached products for cross-shop item search. */
    val allProducts: Flow<List<ShopProduct>> = dao.getAllProducts()

    /**
     * Makes sure the catalogues of [shopIds] are in Room so item search can
     * run locally. Each shop goes through the normal TTL-aware sync, so a
     * shop synced in the last [SyncCache.PRODUCTS_TTL_MS] costs zero reads;
     * only never-synced (or stale) catalogues are fetched, once. Failures
     * are per-shop: one bad catalogue must not block search over the rest.
     */
    suspend fun syncProductsForSearch(shopIds: List<String>) {
        for (shopId in shopIds) {
            runCatching { syncProductsFromCloud(shopId) }
        }
    }

    /**
     * Syncs the shop list from Firestore into Room, replace-all in one
     * transaction: a shop deleted/renamed on the server disappears locally
     * too (R3-08). On fetch failure nothing is touched — last-good data
     * stays and the caller shows the error.
     *
     * Read-saving: when the cached list is younger than
     * [SyncCache.SHOPS_TTL_MS] (and Room actually holds shops) the server
     * read is skipped entirely — returns -1 for "served from cache".
     * [force] (manual refresh) always reads the server.
     */
    suspend fun syncShopsFromCloud(force: Boolean = false): Int {
        if (!force &&
            isSyncCacheFresh(lastSyncAt(KEY_SHOPS_SYNCED_AT), System.currentTimeMillis(), SyncCache.SHOPS_TTL_MS) &&
            dao.getShopsCount() > 0
        ) return -1
        val cloudShops = shops.fetchShops()
        inTransaction {
            dao.deleteAllShops()
            if (cloudShops.isEmpty()) dao.deleteAllProducts()
            else dao.deleteProductsOfMissingShops(cloudShops.map { it.shopId })
            dao.insertAllShops(cloudShops)
        }
        markSynced(KEY_SHOPS_SYNCED_AT)
        return cloudShops.size
    }

    /**
     * Syncs one shop's catalogue, delete+insert atomically. Returns how many
     * products were found, or -1 when the Room cache is still within
     * [SyncCache.PRODUCTS_TTL_MS] and the server read was skipped (reopening
     * the same shop repeatedly used to re-read its whole catalogue).
     * An empty cache always syncs, so a shop whose products were never
     * fetched — or a genuinely empty shop — is never stuck on the TTL.
     * Order placement is unaffected: its transaction re-reads fresh.
     */
    suspend fun syncProductsFromCloud(shopId: String, force: Boolean = false): Int {
        val key = KEY_PRODUCTS_SYNCED_AT_PREFIX + shopId
        if (!force &&
            isSyncCacheFresh(lastSyncAt(key), System.currentTimeMillis(), SyncCache.PRODUCTS_TTL_MS) &&
            dao.getProductsCountForShop(shopId) > 0
        ) return -1
        val products = shops.fetchProducts(shopId)
        inTransaction {
            dao.deleteProductsForShop(shopId)
            dao.insertAllProducts(products)
        }
        markSynced(key)
        return products.size
    }

    /** Places an order via Firestore first, then caches it locally. */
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
        val order = shops.placeOrder(cart, shop, customerName, customerPhone, customerAddress, paymentMethod, customerLat, customerLng, customerLocationAccuracyMeters, customerLocationCapturedAt, clientOrderId)
        dao.insertOrder(order)
        return order
    }

    /**
     * Syncs the signed-in customer's orders into Room, replace-all for THIS
     * uid in one transaction (stale/other-account rows cannot linger). On
     * fetch failure last-good orders stay and the caller shows the error.
     *
     * Read-saving: this query reads EVERY order the customer ever placed, so
     * inside [SyncCache.ORDERS_TTL_MS] it is skipped (returns -1) — live
     * status/OTP/rider changes still arrive via the per-order listeners.
     * [force] (manual refresh button, just-placed order) always reads.
     */
    suspend fun syncMyOrdersFromCloud(force: Boolean = false): Int {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return 0
        val key = KEY_ORDERS_SYNCED_AT_PREFIX + uid
        if (!force &&
            isSyncCacheFresh(lastSyncAt(key), System.currentTimeMillis(), SyncCache.ORDERS_TTL_MS)
        ) return -1
        val orders = shops.fetchMyOrders()
        inTransaction {
            dao.deleteOrdersForUser(uid)
            dao.insertAllOrders(orders)
        }
        markSynced(key)
        return orders.size
    }

    /** Cancels my own order. The customer may cancel only PLACED/ACCEPTED
     * orders (CR-1/CR-2: the rules enforce the same — a packed order, or one
     * already out for delivery, can no longer be cancelled by the customer). */
    suspend fun cancelOrder(order: CustomerOrder) {
        require(order.statusEnum == OrderStatus.PLACED || order.statusEnum == OrderStatus.ACCEPTED) {
            "यह ऑर्डर अब रद्द नहीं हो सकता (पैक होने के बाद रद्द नहीं होता)।"
        }
        // Status-only write: valid under both deployed and round-3 rules.
        shops.cancelOrder(order.orderId)
        dao.insertOrder(order.copy(status = OrderStatus.CANCELLED.name))
    }

    /**
     * Live Firestore updates for one order; every emission is cached in Room
     * (only when it still belongs to the signed-in account).
     */
    fun orderUpdatesFlow(orderId: String): Flow<CustomerOrder?> =
        shops.orderFlow(orderId).onEach { order ->
            val uid = FirebaseAuth.getInstance().currentUser?.uid
            if (order != null && uid != null && order.customerUid == uid) {
                dao.insertOrder(order)
            }
        }

    private companion object {
        const val KEY_SHOPS_SYNCED_AT = "shops_synced_at"
        const val KEY_PRODUCTS_SYNCED_AT_PREFIX = "products_synced_at_"
        const val KEY_ORDERS_SYNCED_AT_PREFIX = "orders_synced_at_"
    }
}
