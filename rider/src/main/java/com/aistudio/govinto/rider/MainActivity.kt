package com.aistudio.govinto.rider

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.ContextCompat
import com.aistudio.govinto.rider.data.RiderMessagingService
import com.aistudio.govinto.rider.ui.RiderApp
import com.aistudio.govinto.rider.ui.theme.GoVintoRiderTheme

class MainActivity : ComponentActivity() {
    // Android 13+ needs a runtime permission for notifications; without it
    // FCM pushes are silently dropped. Ask once when the app opens — the
    // app still works without it, just without closed-app notifications.
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not, nothing else to do here */ }

    /** Order id from a tapped FCM notification, if any. */
    private val deepLinkOrderId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Pre-create the FCM channel so a background push on a fresh
        // install is not dropped for a missing channel.
        RiderMessagingService.ensureChannel(this)
        deepLinkOrderId.value = intent?.getStringExtra(EXTRA_ORDER_ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Edge-to-edge with FIXED bar styles (the app is always light):
        // white status-bar icons over the blue header, dark navigation-bar
        // icons over the white bottom nav — in both phone themes. The
        // Compose layout applies statusBarsPadding/navigationBarsPadding
        // so nothing draws under the bars.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            GoVintoRiderTheme {
                RiderApp(
                    deepLinkOrderId = deepLinkOrderId.value,
                    onDeepLinkConsumed = { deepLinkOrderId.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkOrderId.value = intent.getStringExtra(EXTRA_ORDER_ID)
    }

    companion object {
        const val EXTRA_ORDER_ID = "orderId"
    }
}
