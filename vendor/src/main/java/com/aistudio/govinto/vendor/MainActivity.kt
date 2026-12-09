package com.aistudio.govinto.vendor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.aistudio.govinto.vendor.ui.VendorApp
import com.aistudio.govinto.vendor.ui.theme.GoVintoVendorTheme

class MainActivity : ComponentActivity() {
    // Android 13+ needs a runtime permission for notifications; without it
    // FCM pushes are silently dropped. Ask once when the app opens — the
    // app still works without it, just without closed-app notifications.
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not, nothing else to do here */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            GoVintoVendorTheme {
                VendorApp()
            }
        }
    }
}
