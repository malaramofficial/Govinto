package com.example.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

/**
 * Customer FCM token (round-3, R3-04). The token lives at users/{uid}.fcmToken
 * (self-only in the round-3 rules; the GitHub Actions poller reads it with
 * the Admin SDK). Saving must NEVER crash or block login: under the
 * currently deployed rules there is no /users match yet, so the write is
 * denied until Rohit redeploys the round-3 rules — every failure is caught.
 */
object CustomerFcm {
    const val CHANNEL_ID: String = "govinto_customer_orders"
    const val EXTRA_OPEN_ORDERS: String = "open_orders"
    const val EXTRA_ORDER_ID: String = "order_id"

    /** Fetches the current token and saves it for the signed-in user. Safe to call any time. */
    suspend fun refreshAndSaveToken() {
        runCatching {
            val token = FirebaseMessaging.getInstance().token.await()
            saveToken(token)
        }
    }

    /** Saves [token] to users/{uid}.fcmToken (merge). No-op when signed out; failures swallowed. */
    fun saveToken(token: String) {
        if (token.isBlank()) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        runCatching {
            FirebaseFirestore.getInstance().collection("users").document(uid).set(
                hashMapOf<String, Any>(
                    "fcmToken" to token,
                    "platform" to "android",
                    "updatedAt" to System.currentTimeMillis()
                ),
                SetOptions.merge()
            )
        }
    }
}
