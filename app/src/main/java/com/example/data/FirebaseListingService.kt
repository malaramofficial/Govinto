package com.example.data

import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

class FirebaseListingService {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val listingsCollection = firestore.collection("listings")
    private val cloudinary = CloudinaryImageService()

    suspend fun publishListing(listing: Listing): Listing {
        val user = auth.currentUser ?: error("Google login required")
        val doc = listingsCollection.document()
        var imageUrl = ""

        if (listing.customImageUri.isNotBlank()) {
            imageUrl = cloudinary.uploadImage(Uri.parse(listing.customImageUri), doc.id)
        }

        val data = hashMapOf<String, Any>(
            "ownerUid" to user.uid,
            "category" to listing.category,
            "titleEn" to listing.titleEn,
            "titleHi" to listing.titleHi,
            "pricePaise" to listing.pricePaise,
            "descEn" to listing.descEn,
            "descHi" to listing.descHi,
            "sellerNameEn" to listing.sellerNameEn,
            "sellerNameHi" to listing.sellerNameHi,
            "sellerRating" to listing.sellerRating.toDouble(),
            "isSold" to listing.isSold,
            "imageUrl" to imageUrl,
            "createdAt" to listing.createdAt
        )
        doc.set(data).await()

        return listing.copy(
            id = 0,
            cloudId = doc.id,
            ownerUid = user.uid,
            customImageUri = imageUrl,
            isUploadedByUser = true
        )
    }

    /**
     * Latest listings first, at most [pageSize] at a time. Pass the smallest
     * createdAt from the previous page as [afterCreatedAt] for the next page.
     * (Two listings sharing the exact same createdAt millisecond can be skipped
     * at a page boundary; createdAt is millisecond-precision so this is rare.)
     */
    suspend fun fetchListings(afterCreatedAt: Long? = null, pageSize: Long = 50): List<Listing> {
        val currentUid = auth.currentUser?.uid.orEmpty()
        var query = listingsCollection.orderBy("createdAt", Query.Direction.DESCENDING).limit(pageSize)
        if (afterCreatedAt != null) {
            query = query.startAfter(afterCreatedAt)
        }
        val snapshot = query.get().await()
        return snapshot.documents.map { documentToListing(it, currentUid) }
    }

    suspend fun deleteListing(cloudId: String) {
        if (cloudId.isBlank()) return
        listingsCollection.document(cloudId).delete().await()
    }

    suspend fun updateSold(cloudId: String, sold: Boolean) {
        if (cloudId.isBlank()) return
        listingsCollection.document(cloudId).update("isSold", sold).await()
    }

    private fun documentToListing(doc: DocumentSnapshot, currentUid: String): Listing {
        val ownerUid = doc.getString("ownerUid").orEmpty()
        // New docs store pricePaise (Long). Old docs stored price as a String ("750").
        val pricePaise = if (doc.contains("pricePaise")) {
            doc.getLong("pricePaise") ?: 0L
        } else {
            PriceFormat.legacyToPaise(doc.get("price"))
        }
        return Listing(
            id = 0,
            cloudId = doc.id,
            ownerUid = ownerUid,
            category = doc.getString("category").orEmpty(),
            titleEn = doc.getString("titleEn").orEmpty(),
            titleHi = doc.getString("titleHi").orEmpty(),
            pricePaise = pricePaise,
            descEn = doc.getString("descEn").orEmpty(),
            descHi = doc.getString("descHi").orEmpty(),
            sellerNameEn = doc.getString("sellerNameEn").orEmpty(),
            sellerNameHi = doc.getString("sellerNameHi").orEmpty(),
            // 0.0 means "no rating yet" — never invent a 5.0 for a new seller.
            sellerRating = (doc.getDouble("sellerRating") ?: 0.0).toFloat(),
            isSold = doc.getBoolean("isSold") ?: false,
            isUploadedByUser = ownerUid == currentUid,
            customImageUri = doc.getString("imageUrl").orEmpty(),
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
        )
    }
}
