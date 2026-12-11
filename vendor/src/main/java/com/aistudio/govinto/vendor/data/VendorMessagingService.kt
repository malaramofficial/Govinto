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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Firebase Cloud Messaging — client side.
 *
 * The sender is the GitHub Actions FCM poller on the main branch
 * (scripts/fcm_notify.py, every ~5 minutes): it reads the shop's
 * "fcmToken" and pushes new-order / cancel notifications on channel
 * [CHANNEL_ID] with data {type, orderId}. This service shows the
 * notification; tapping it opens the Orders tab (and the order itself
 * when an orderId is present). Each order gets its own notification
 * id so multiple orders don't collapse into one.
 */
class VendorMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Save the token on the shopkeeper's own shop document so the
        // poller can target this device. Only when a shop already exists —
        // a token saved before shop registration must not create a
        // half-empty shop document (see FirebaseVendorService.saveFcmToken).
        // If that save is skipped/fails, VendorViewModel.refreshFcmToken
        // retries on the next shop load — it only marks success on a
        // confirmed save.
        CoroutineScope(Dispatchers.IO).launch {
            val saved = runCatching { FirebaseVendorService().saveFcmToken(token) }
                .getOrDefault(false)
            if (!saved) {
                // One retry for a transient failure. If this also fails (or
                // no shop exists yet), VendorViewModel.refreshFcmToken saves
                // the current token on the next shop load/update.
                delay(5_000)
                runCatching { FirebaseVendorService().saveFcmToken(token) }
            }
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
        showNotification(title, body, data["orderId"])
    }

    private fun showNotification(title: String, body: String, orderId: String?) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel(this)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_ORDERS, true)
            if (!orderId.isNullOrBlank()) putExtra(MainActivity.EXTRA_ORDER_ID, orderId)
        }
        // Per-order id + request code: two orders = two notifications,
        // each opening its own order.
        val notificationId = notificationIdFor(orderId)
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, intent,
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
        manager.notify(notificationId, notification)
    }

    companion object {
        const val CHANNEL_ID = "govinto_vendor_new_order"
        private const val BASE_NOTIFICATION_ID = 1001

        fun notificationIdFor(orderId: String?): Int =
            if (orderId.isNullOrBlank()) BASE_NOTIFICATION_ID
            else BASE_NOTIFICATION_ID + (orderId.hashCode() and 0xFFFF)

        /**
         * Creates the notification channel. Called from MainActivity at
         * startup (and defensively before showing) so a background push
         * naming this channel is never dropped on a fresh install where
         * this service has not run yet.
         */
        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID, "New orders", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Shows a notification when a new order arrives" }
            manager.createNotificationChannel(channel)
        }
    }
}
