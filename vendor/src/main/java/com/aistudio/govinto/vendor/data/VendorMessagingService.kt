package com.aistudio.govinto.vendor.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.aistudio.govinto.vendor.MainActivity
import com.aistudio.govinto.vendor.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Firebase Cloud Messaging — client side only.
 *
 * When a new order arrives while the app is closed, FCM wakes the app and
 * this service shows a notification. The shopkeeper's FCM token is saved
 * on their shop document ("fcmToken") so a sender can target this device.
 *
 * What is NOT here: the SERVER side that actually sends the push. FCM
 * needs a trusted sender — a Cloud Function that fires when an order is
 * created, or an admin sender using the Firebase Admin SDK with the
 * project's service-account credentials. Until that sender exists, no
 * push is delivered; the app still shows new orders instantly while it
 * is open (live Firestore listener). See vendor/README.md
 * "FCM server follow-up" for the exact requirements.
 */
class VendorMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Save the token on the shopkeeper's own shop document so the
        // server can target this device. Only when a shop already exists —
        // a token saved before shop registration must not create a
        // half-empty shop document (see FirebaseVendorService.saveFcmToken).
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { FirebaseVendorService().saveFcmToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val title = message.notification?.title
            ?: data["title"]
            ?: "नया ऑर्डर!"
        val body = message.notification?.body
            ?: data["body"]
            ?: "एक नया ऑर्डर आया है — खोलकर देखें।"
        showNotification(title, body)
    }

    private fun showNotification(title: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "New orders", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Shows a notification when a new order arrives" }
            manager.createNotificationChannel(channel)
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val CHANNEL_ID = "govinto_vendor_new_order"
        private const val NOTIFICATION_ID = 1001
    }
}
