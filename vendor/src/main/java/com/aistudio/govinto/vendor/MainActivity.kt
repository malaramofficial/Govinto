package com.aistudio.govinto.vendor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.aistudio.govinto.vendor.data.VendorMessagingService
import com.aistudio.govinto.vendor.ui.VendorApp
import com.aistudio.govinto.vendor.ui.theme.GoVintoVendorTheme

class MainActivity : ComponentActivity() {
    // Android 13+ needs a runtime permission for notifications; without it
    // FCM pushes are silently dropped. Ask once when the app opens — the
    // app still works without it, just without closed-app notifications.
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not, nothing else to do here */ }

    /** Order to open from a notification tap; consumed by VendorApp. */
    private val notificationOrderId = mutableStateOf<String?>(null)
    private val openOrders = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pre-create the FCM channel so a background push naming it is
        // never dropped before VendorMessagingService has ever run.
        VendorMessagingService.createChannel(this)
        handleNotificationIntent(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            GoVintoVendorTheme {
                VendorApp(
                    notificationOrderId = notificationOrderId.value,
                    openOrders = openOrders.value,
                    onNotificationHandled = {
                        notificationOrderId.value = null
                        openOrders.value = false
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_ORDERS, false)) openOrders.value = true
        intent.getStringExtra(EXTRA_ORDER_ID)?.takeIf { it.isNotBlank() }?.let {
            notificationOrderId.value = it
            openOrders.value = true
        }
    }

    companion object {
        const val EXTRA_OPEN_ORDERS = "open_orders"
        const val EXTRA_ORDER_ID = "orderId"
    }
}
