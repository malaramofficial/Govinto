package com.aistudio.govinto.rider.data

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import com.google.firebase.firestore.FirebaseFirestore

/**
 * Naya packed order koi rider accept na kare to har ~1 minute voice
 * tune phir bajata hai (Vendor app jaisa system).
 *
 * AlarmManager se 60 second baad jagta hai, Firestore me order dekhta
 * hai — abhi bhi PACKED hai aur riderId khaali hai to notification
 * phir dikhata hai aur agla alarm lagata hai. Kisi rider ne accept
 * kar liya (riderId bhar gaya) ya status badal gaya to repeat band
 * aur notification hat jata hai. Zyada se zyada [MAX_REPEATS] baar
 * (lagbhag 30 minute).
 *
 * Seemaayein: exact alarm anumati nahi maangi — Doze me kuch der late
 * ho sakta hai. Phone silent/DND par awaaz nahi. App force-stop ho
 * to alarm nahi chalega.
 */
class OrderAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val orderId = intent.getStringExtra(EXTRA_ORDER_ID) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "नया डिलीवरी ऑर्डर!"
        val body = intent.getStringExtra(EXTRA_BODY)
            ?: "एक नया packed ऑर्डर आया है — खोलकर देखें।"
        val repeatCount = intent.getIntExtra(EXTRA_REPEAT_COUNT, 1)
        val pending = goAsync()
        FirebaseFirestore.getInstance()
            .collection("orders").document(orderId).get()
            .addOnSuccessListener { snap ->
                val status = snap.getString("status")
                val riderId = snap.getString("riderId")
                if (snap.exists() && status == "PACKED" &&
                    riderId.isNullOrBlank() && repeatCount <= MAX_REPEATS
                ) {
                    RiderMessagingService.showRepeatNotification(
                        context, orderId, title, body
                    )
                    schedule(context, orderId, title, body, repeatCount + 1)
                } else {
                    val manager = context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                    ) as NotificationManager
                    manager.cancel(
                        RiderMessagingService.notificationIdFor(orderId)
                    )
                }
                pending.finish()
            }
            .addOnFailureListener {
                if (repeatCount <= MAX_REPEATS) {
                    schedule(context, orderId, title, body, repeatCount + 1)
                }
                pending.finish()
            }
    }

    companion object {
        const val MAX_REPEATS = 30
        private const val EXTRA_ORDER_ID = "orderId"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_BODY = "body"
        private const val EXTRA_REPEAT_COUNT = "repeatCount"

        fun schedule(
            context: Context, orderId: String,
            title: String, body: String, repeatCount: Int
        ) {
            val intent = Intent(context, OrderAlertReceiver::class.java).apply {
                putExtra(EXTRA_ORDER_ID, orderId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_BODY, body)
                putExtra(EXTRA_REPEAT_COUNT, repeatCount)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                RiderMessagingService.notificationIdFor(orderId),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )
            val alarmManager = context.getSystemService(
                Context.ALARM_SERVICE
            ) as AlarmManager
            val triggerAt = SystemClock.elapsedRealtime() + 60_000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAt, pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAt, pendingIntent
                )
            }
        }
    }
}
