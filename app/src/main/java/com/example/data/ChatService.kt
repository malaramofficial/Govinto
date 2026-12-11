package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class ChatRoom(
    val roomId: String,
    val listingCloudId: String,
    val buyerUid: String,
    val sellerUid: String,
    val listingTitleEn: String,
    val listingTitleHi: String
)

/**
 * Real Firestore chat. One room per (listing, buyer); only the buyer and the
 * seller can read or write it (see firestore.rules). Messages are also cached
 * in Room so the chat screen works offline; Firestore is the source of truth.
 * A message is never shown as "sent" unless Firestore accepted it.
 */
class ChatService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val chatsCollection = firestore.collection("chats")

    fun roomId(listingCloudId: String, buyerUid: String): String = "${listingCloudId}__${buyerUid}"

    /**
     * Creates the room document (merge-set, so re-opening never wipes other
     * fields or resets createdAt — M-9) and returns its id. The caller must
     * be the buyer, never the owner of the listing. No read-then-write: a
     * get() on a not-yet-existing room would be denied by the security
     * rules, so the room is written directly. createdAt is deliberately not
     * in the merge payload (it would be overwritten on every open); new
     * rooms carry lastOpenedAt instead and nothing reads chat createdAt.
     */
    suspend fun ensureRoom(listing: Listing): String {
        val user = auth.currentUser ?: error("Google login required")
        require(listing.cloudId.isNotBlank()) { "This listing has no chat yet" }
        require(listing.ownerUid.isNotBlank()) { "Listing has no seller yet" }
        require(listing.ownerUid != user.uid) { "You cannot chat with yourself on your own listing" }
        val id = roomId(listing.cloudId, user.uid)
        chatsCollection.document(id).set(
            hashMapOf(
                "buyerUid" to user.uid,
                "sellerUid" to listing.ownerUid,
                "listingCloudId" to listing.cloudId,
                "listingTitleEn" to listing.titleEn,
                "listingTitleHi" to listing.titleHi,
                "lastOpenedAt" to System.currentTimeMillis()
            ),
            SetOptions.merge()
        ).await()
        return id
    }

    /** Live messages for a room, oldest first. Failures close the flow with the error. */
    fun messagesFlow(roomId: String, localListingId: Int): Flow<List<ChatMessage>> = callbackFlow {
        val registration = chatsCollection.document(roomId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents?.map { doc ->
                    val senderUid = doc.getString("senderUid").orEmpty()
                    ChatMessage(
                        listingId = localListingId,
                        listingCloudId = doc.getString("listingCloudId").orEmpty(),
                        sender = if (senderUid == auth.currentUser?.uid) "user" else "seller",
                        senderUid = senderUid,
                        messageText = doc.getString("messageText").orEmpty(),
                        timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis(),
                        cloudId = doc.id
                    )
                }.orEmpty()
                trySend(messages)
            }
        awaitClose { registration.remove() }
    }

    suspend fun sendMessage(roomId: String, listing: Listing, text: String): ChatMessage {
        val user = auth.currentUser ?: error("Google login required")
        val trimmed = text.trim()
        require(trimmed.isNotBlank()) { "Message is empty" }
        val timestamp = System.currentTimeMillis()
        val data = hashMapOf<String, Any>(
            "senderUid" to user.uid,
            "listingCloudId" to listing.cloudId,
            "messageText" to trimmed,
            "timestamp" to timestamp
        )
        val ref = chatsCollection.document(roomId).collection("messages").document()
        ref.set(data).await()
        return ChatMessage(
            listingId = listing.id,
            listingCloudId = listing.cloudId,
            sender = "user",
            senderUid = user.uid,
            messageText = trimmed,
            timestamp = timestamp,
            cloudId = ref.id
        )
    }

    /** All chat rooms the current user takes part in, as buyer or as seller. */
    suspend fun listRoomsForUser(): List<ChatRoom> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        val rooms = linkedMapOf<String, ChatRoom>()
        for (field in listOf("buyerUid", "sellerUid")) {
            val snapshot = chatsCollection.whereEqualTo(field, uid).get().await()
            for (doc in snapshot.documents) {
                rooms[doc.id] = ChatRoom(
                    roomId = doc.id,
                    listingCloudId = doc.getString("listingCloudId").orEmpty(),
                    buyerUid = doc.getString("buyerUid").orEmpty(),
                    sellerUid = doc.getString("sellerUid").orEmpty(),
                    listingTitleEn = doc.getString("listingTitleEn").orEmpty(),
                    listingTitleHi = doc.getString("listingTitleHi").orEmpty()
                )
            }
        }
        return rooms.values.toList()
    }
}
