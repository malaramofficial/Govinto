package com.aistudio.govinto.vendor.data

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
 * Naya order accept/reject na ho to har ~1 minute voice tune phir
 * bajata hai.
 *
 * Kaam: AlarmManager se 60 second baad jagta hai, Firestore me order
 * ka status dekhta hai — abhi bhi PLACED hai to notification phir
 * dikhata hai (tune + vibration + full-screen jahan allowed) aur
 * agla alarm lagata hai. Status badal gaya (ACCEPTED / PACKED /
 * CANCELLED / DELIVERED) to repeat band aur notification hata deta
 * hai. Battery bachane ke liye zyada se zyada [MAX_REPEATS] baar
 * (lagbhag 30 minute), uske baad band.
 *
 * Seemaayein (Android ke niyam):
 * - Exact alarm ki anumati nahi maangi gayi hai, isliye
 *   setAndAllowWhileIdle use hota hai: aam taur par 60 second ke
 *   aas-paas, par phone gehri neend (Doze) me ho to kuch der late
 *   ho sakta hai.
 * - Phone silent/DND par awaaz nahi aayegi.
 * - App force-stop kar diya ho to alarm/notification nahi chalega.
 */
class OrderAlertReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val orderId = intent.getStringExtra(EXTRA_ORDER_ID) ?: return
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "नया ऑर्डर!"
        val body = intent.getStringExtra(EXTRA_BODY)
            ?: "एक नया ऑर्डर आया है — खोलकर देखें।"
        val repeatCount = intent.getIntExtra(EXTRA_REPEAT_COUNT, 1)
        val pending = goAsync()
        FirebaseFirestore.getInstance()
            .collection("orders").document(orderId).get()
            .addOnSuccessListener { snap ->
                val status = snap.getString("status")
                if (snap.exists() && status == "PLACED" &&
                    repeatCount <= MAX_REPEATS
                ) {
                    VendorMessagingService.showRepeatNotification(
                        context, orderId, title, body
                    )
                    schedule(context, orderId, title, body, repeatCount + 1)
                } else {
                    // Accept/reject/cancel ho gaya (ya order gaya) —
                    // repeat band, purana alert hata do.
                    val manager = context.getSystemService(
                        Context.NOTIFICATION_SERVICE
                    ) as NotificationManager
                    manager.cancel(
                        VendorMessagingService.notificationIdFor(orderId)
                    )
                }
                pending.finish()
            }
            .addOnFailureListener {
                // Network na ho to ek baar aur koshish, phir band —
                // bina jaankari ke baar-baar bajana sahi nahi.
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
                VendorMessagingService.notificationIdFor(orderId),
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
