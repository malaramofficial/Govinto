package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_session")
data class UserSession(
    @PrimaryKey val id: Int = 0,
    val selectedLanguage: String = "", // "en" or "hi"
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String = "",
    val isLoggedIn: Boolean = false,
    /** Firebase uid this session belongs to — reconciled with FirebaseAuth on launch. */
    val uid: String = ""
)

@Entity(
    tableName = "listings",
    indices = [Index(value = ["cloudId"], unique = true)]
)
data class Listing(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val category: String,
    val titleEn: String,
    val titleHi: String,
    /** Price in paise (minor units): Rs 750 = 75000, Rs 99.50 = 9950. See PriceFormat. */
    val pricePaise: Long = 0,
    val descEn: String,
    val descHi: String,
    val sellerNameEn: String,
    val sellerNameHi: String,
    /** 0 means "no rating yet". A new seller shows "New seller", never a fake 5.0. */
    val sellerRating: Float = 0f,
    val isSold: Boolean = false,
    val isUploadedByUser: Boolean = false,
    val imageResName: String = "",
    val customImageUri: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Firestore document id — the stable identity of a listing. */
    val cloudId: String = "",
    val ownerUid: String = ""
)

@Entity(
    tableName = "chat_messages",
    indices = [Index(value = ["cloudId"], unique = true)]
)
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val listingId: Int,
    /** Firestore listing document id this chat belongs to. */
    val listingCloudId: String = "",
    /** "user" = me, "seller" = the other party (local display role). */
    val sender: String,
    val senderUid: String = "",
    val messageText: String,
    val timestamp: Long = System.currentTimeMillis(),
    /** Firestore message document id ("legacy_<id>" for rows migrated from v3). */
    val cloudId: String = ""
)
