package dev.spike.desalute

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.spike.desalute.ui.AppNavHost
import dev.spike.desalute.ui.theme.DeSaluteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val container = (application as DeSaluteApp).container
        setContent {
            val themeOption by container.themeOption.collectAsStateWithLifecycle()
            DeSaluteTheme(palette = themeOption.resolve(isSystemInDarkTheme())) {
                AppNavHost(container = container)
            }
        }
    }
}
