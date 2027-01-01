package com.aistudio.govinto.rider.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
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
 * riders' fcmToken when an order becomes PACKED with no rider yet.
 * Payload data-only hai, taaki background me bhi ye service chale aur
 * khud Hindi voice tune wale channel par notification dikhaye
 * ("गोविंटो पर डिलीवरी का नया ऑर्डर आया है"), Vendor app jaisa.
 * Accept na ho to OrderAlertReceiver har ~1 minute tune phir bajata
 * hai, zyada se zyada 30 minute.
 *
 * Token riders/{uid}.fcmToken par save hota hai (onNewToken + login ke
 * baad RiderViewModel). Channel app startup par pre-create hota hai
 * (MainActivity -> ensureChannel) aur manifest default channel bhi
 * wahi hai. Har order ka apna notification id hai.
 */
class RiderMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { RiderService().saveFcmToken(token) }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val title = message.notification?.title
            ?: data["title"]
            ?: "नया डिलीवरी ऑर्डर!"
        val body = message.notification?.body
            ?: data["body"]
            ?: "एक नया packed ऑर्डर आया है — खोलकर देखें।"
        // Busy rider ko naye order ka notification nahi dikhega.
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
        val notificationId = notificationIdFor(orderId)
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(longArrayOf(0, 500, 200, 500, 200, 800))
            .setAutoCancel(true)
            .setFullScreenIntent(pendingIntent, true)
            .setContentIntent(pendingIntent)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            notification.setSound(soundUri(this))
        }
        manager.notify(notificationId, notification.build())
        if (orderId.isNotBlank()) {
            OrderAlertReceiver.schedule(this, orderId, title, body, 1)
        }
    }

    companion object {
        const val CHANNEL_ID = "govinto_rider_new_order_voice_v1"
        const val LEGACY_CHANNEL_ID = "govinto_rider_new_order"
        private const val BASE_NOTIFICATION_ID = 2001

        fun notificationIdFor(orderId: String?): Int =
            if (orderId.isNullOrBlank()) BASE_NOTIFICATION_ID
            else BASE_NOTIFICATION_ID + (orderId.hashCode() and 0xFFFF)

        fun soundUri(context: Context): Uri =
            OrderSound.ensureSoundUri(context)
                ?: RingtoneManager.getDefaultUri(
                    RingtoneManager.TYPE_NOTIFICATION
                )

        fun showRepeatNotification(
            context: Context, orderId: String, title: String, body: String
        ) {
            ensureChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_ORDER_ID, orderId)
            }
            val notificationId = notificationIdFor(orderId)
            val pendingIntent = PendingIntent.getActivity(
                context, notificationId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setVibrate(longArrayOf(0, 500, 200, 500, 200, 800))
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
                .setFullScreenIntent(pendingIntent, true)
                .setContentIntent(pendingIntent)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                notification.setSound(soundUri(context))
            }
            manager.notify(notificationId, notification.build())
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID, "New delivery orders (voice tune)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description =
                    "Naya packed order: Hindi voice tune, accept na ho to har minute phir"
                setSound(soundUri(context), audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 800)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
            val legacyChannel = NotificationChannel(
                LEGACY_CHANNEL_ID, "New orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows a notification when a new order is available"
            }
            manager.createNotificationChannel(legacyChannel)
        }
    }
}
