package com.hemant.myfeed

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.hemant.myfeed.ui.NewsApp

internal const val READING_PREFERENCES = "reading_preferences"
internal const val REDUCE_MOTION = "reduce_motion"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { NewsApp() }
    }
}
