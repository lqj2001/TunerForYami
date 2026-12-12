package com.yindiaoyi.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.yindiaoyi.app.data.SettingsStore
import com.yindiaoyi.app.ui.AppNav
import com.yindiaoyi.app.ui.theme.YinDiaoYiTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = SettingsStore(this)
        setContent {
            YinDiaoYiTheme(themeMode = settings.theme) {
                AppNav(settings)
            }
        }
    }
}
