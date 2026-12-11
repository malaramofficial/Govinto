package com.aistudio.govinto.admin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aistudio.govinto.admin.ui.AdminApp
import com.aistudio.govinto.admin.ui.theme.GoVintoAdminTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GoVintoAdminTheme {
                AdminApp()
            }
        }
    }
}
