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
 * Firebase Cloud Messaging — client side only.
 *
 * When a new PACKED order appears while the app is closed, FCM wakes the
 * app and this service shows a notification. The rider's FCM token is saved
 * on their rider document ("fcmToken") so a sender can target this device.
 *
 * The SERVER sender is the GitHub Actions poller on main
 * (scripts/fcm_notify.py, commit ce2b832): it pushes "Naya delivery" to
 * every rider's fcmToken when an order becomes PACKED with no rider yet.
 * The app also shows available orders live while it is open (Firestore
 * listener).
 */
class RiderMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Save the token on the rider's own document so the server can
        // target this device. Only when the rider document already exists —
        // a token saved before registration must not create a half-empty
        // rider document (see RiderService.saveFcmToken).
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
        showNotification(title, body)
    }

    private fun showNotification(title: String, body: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "New orders", NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Shows a notification when a new order is available" }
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
        const val CHANNEL_ID = "govinto_rider_new_order"
        private const val NOTIFICATION_ID = 2001
    }
}
