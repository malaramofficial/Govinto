package com.aistudio.govinto.rider.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.aistudio.govinto.rider.MainActivity
import com.aistudio.govinto.rider.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Firebase Cloud Messaging — client side.
 *
 * The SERVER sender is the GitHub Actions poller on main
 * (scripts/fcm_notify.py): it pushes "Naya delivery" to approved, online
 * riders' fcmToken when an order becomes PACKED with no rider yet. The
 * token is saved on riders/{uid}.fcmToken both here (onNewToken) and by
 * RiderViewModel right after login/profile load (fetchAndSaveFcmToken) —
 * onNewToken alone usually fires before any profile exists.
 *
 * The notification channel is pre-created at app startup
 * (MainActivity -> ensureChannel) and named as the manifest default
 * channel, so a background push on a fresh install is not dropped for a
 * missing channel. Each order gets its own notification id, and tapping
 * opens the app with the orderId so the detail can be shown.
 */
class RiderMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Only when the rider document already exists — a token saved
        // before registration must not create a half-empty rider
        // document (see RiderService.saveFcmToken).
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { RiderService().saveFcmToken(token) }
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
            ?: "Aas-paas ek naya order aaya hai — kholkar dekhein."
        // Busy rider (ek order chal raha hai) ko naye order ka
        // notification nahi dikhega — pehle ye order pura karo.
        CoroutineScope(Dispatchers.IO).launch {
            val busy = runCatching { RiderService().isBusy() }.getOrDefault(false)
            if (!busy) showNotification(title, body, data["orderId"].orEmpty())
        }
    }

    private fun showNotification(title: String, body: String, orderId: String) {
        ensureChannel(this)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (orderId.isNotBlank()) putExtra(MainActivity.EXTRA_ORDER_ID, orderId)
        }
        // Per-order id + request code: a second order's alert must not
        // overwrite the first one's.
        val notificationId = if (orderId.isBlank()) BASE_NOTIFICATION_ID
            else BASE_NOTIFICATION_ID + (orderId.hashCode() and 0xFFFF)
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        manager.notify(notificationId, notification)
    }

    companion object {
        const val CHANNEL_ID = "govinto_rider_new_order"
        private const val BASE_NOTIFICATION_ID = 2001

        /** Create the channel early (app startup) — idempotent. */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID, "New orders", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Shows a notification when a new order is available" }
            manager.createNotificationChannel(channel)
        }
    }
}
