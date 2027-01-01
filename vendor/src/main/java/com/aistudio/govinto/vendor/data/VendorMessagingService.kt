package com.aistudio.govinto.vendor.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri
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
        showNotification(title, body, data["orderId"], data["type"])
    }

    private fun showNotification(title: String, body: String, orderId: String?, type: String?) {
        val isNewOrder = type != "order_cancelled"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannel(this)
        val channelId = if (isNewOrder) CHANNEL_ID else CANCEL_CHANNEL_ID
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
        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setVibrate(longArrayOf(0, 500, 200, 500, 200, 800))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
        if (isNewOrder) {
            // Bada order screen: jahan Android anumati de (lock screen /
            // full-screen permission granted), notification poori screen
            // par khulega; varna sirf upar wala tez banner (heads-up).
            notification.setFullScreenIntent(pendingIntent, true)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                notification.setSound(soundUri(this))
            }
        }
        manager.notify(notificationId, notification.build())
        if (isNewOrder && !orderId.isNullOrBlank()) {
            // Accept/reject na ho to har 1 minute tune phir bajegi
            // (OrderAlertReceiver status check karke band kar deta hai).
            OrderAlertReceiver.schedule(this, orderId, title, body, 1)
        }
    }

    companion object {
        // Naya channel: purane channel ki sound Android me badli nahi ja
        // sakti, isliye voice tune ke liye naya channel id.
        const val CHANNEL_ID = "govinto_vendor_new_order_voice_v4"
        // Cancel par "naya order" wali awaaz galat hogi — purana
        // default-sound channel cancel ke liye rehta hai.
        const val CANCEL_CHANNEL_ID = "govinto_vendor_new_order"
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
        fun soundUri(context: Context): Uri {
            // Tune app ke andar res/raw me hai (build par b64 se decode).
            // MediaStore wala rasta phone par fail ho to channel default
            // sound par lock ho jata tha — isliye resource uri.
            // R.raw reference ki jagah naam se dhoondho: generated res
            // wiring kabhi compile-time R me na aaye to bhi build nahi
            // rukega, aur tune packaged ho to yahi uri milegi.
            val resId = context.resources.getIdentifier(
                "govinto_order_voice", "raw", context.packageName
            )
            return if (resId != 0) {
                Uri.parse(
                    "android.resource://" + context.packageName + "/" + resId
                )
            } else {
                android.media.RingtoneManager.getDefaultUri(
                    android.media.RingtoneManager.TYPE_NOTIFICATION
                )
            }
        }

        /** Repeat alert ke liye wahi notification phir dikhao. */
        fun showRepeatNotification(
            context: Context, orderId: String, title: String, body: String
        ) {
            createChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as NotificationManager
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_OPEN_ORDERS, true)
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

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                CHANNEL_ID, "New orders (voice tune)",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Naya order: Hindi voice tune, accept na ho to har minute phir"
                setSound(soundUri(context), audioAttributes)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 800)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
            val cancelChannel = NotificationChannel(
                CANCEL_CHANNEL_ID, "New orders",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Order cancel jaise baaki alerts (default tune)" }
            manager.createNotificationChannel(cancelChannel)
        }
    }
}
