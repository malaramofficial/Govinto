package com.example.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Customer order-status pushes (round-3, R3-04): ACCEPTED / PACKED /
 * OUT_FOR_DELIVERY / DELIVERED from the poller. Tap opens the app on the
 * Orders tab. Channel id must match the sender (govinto_customer_orders).
 */
class CustomerMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Caught inside: denied under pre-round-3 deployed rules, never crash.
        CustomerFcm.saveToken(token)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "GoVinto"
        val body = message.notification?.body ?: message.data["body"] ?: return
        val orderId = message.data["orderId"].orEmpty()
        showNotification(title, body, orderId)
    }

    private fun showNotification(title: String, body: String, orderId: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CustomerFcm.CHANNEL_ID,
                    "ऑर्डर अपडेट (Order updates)",
                    NotificationManager.IMPORTANCE_HIGH
                )
            )
        }
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(CustomerFcm.EXTRA_OPEN_ORDERS, true)
            if (orderId.isNotBlank()) putExtra(CustomerFcm.EXTRA_ORDER_ID, orderId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CustomerFcm.CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        // Per-order id so updates for different orders don't collapse into one.
        val notificationId = if (orderId.isNotBlank()) orderId.hashCode() else 3001
        runCatching { manager.notify(notificationId, notification) }
    }
}
