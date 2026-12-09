package com.example.vendor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.vendor.ui.VendorApp
import com.example.vendor.ui.theme.GoVintoVendorTheme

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
