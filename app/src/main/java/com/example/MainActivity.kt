package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.CustomerFcm
import com.example.ui.ReadyAppContent
import com.example.ui.theme.GoVintoTheme

class MainActivity : ComponentActivity() {
    /** True when launched/tapped from an order-status notification. */
    private var openOrdersSignal by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CustomerFcm.ensureChannel(this)
        if (intent?.getBooleanExtra(CustomerFcm.EXTRA_OPEN_ORDERS, false) == true) openOrdersSignal++
        enableEdgeToEdge()
        setContent {
            GoVintoTheme {
                ReadyAppContent(application, openOrdersSignal = openOrdersSignal)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CustomerFcm.EXTRA_OPEN_ORDERS, false)) {
            openOrdersSignal++
        }
    }
}
