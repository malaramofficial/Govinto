package com.example.data

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onEach

class GoVintoRepository(
    private val dao: GoVintoDao,
    private val firebase: FirebaseListingService = FirebaseListingService(),
    private val chat: ChatService = ChatService()
) {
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
}
