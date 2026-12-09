package com.aistudio.govinto.vendor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aistudio.govinto.vendor.ui.VendorApp
import com.aistudio.govinto.vendor.ui.theme.GoVintoVendorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GoVintoVendorTheme {
                VendorApp()
            }
        }
    }
}
