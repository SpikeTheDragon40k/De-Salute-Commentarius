package dev.spike.desalute

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import dev.spike.desalute.security.LockState
import dev.spike.desalute.ui.AppNavHost
import dev.spike.desalute.ui.components.NoPersonalizedLearning
import dev.spike.desalute.ui.lock.LockGate
import dev.spike.desalute.ui.theme.DeSaluteTheme

class MainActivity : ComponentActivity() {
    private lateinit var container: AppContainer
    private val handler = Handler(Looper.getMainLooper())
    private val lockNow = Runnable { container.lockManager.lock() }

    override fun onCreate(savedInstanceState: Bundle?) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setRecentsScreenshotEnabled(false)
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        container = (application as DeSaluteApp).container
        setContent {
            val themeOption by container.themeOption.collectAsStateWithLifecycle()
            val lockState by container.lockManager.state.collectAsStateWithLifecycle()
            DeSaluteTheme(palette = themeOption.resolve(isSystemInDarkTheme())) {
                NoPersonalizedLearning {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val state = lockState) {
                        is LockState.Unlocked -> key(state.session) {
                            CompositionLocalProvider(LocalViewModelStoreOwner provides state.session) {
                                AppNavHost(container = container, session = state.session)
                            }
                        }
                        else -> LockGate(state = state, container = container)
                    }
                }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(lockNow)
        if (container.autoLock.onForeground(SystemClock.elapsedRealtime())) container.lockManager.lock()
        container.lockManager.refresh()
    }

    override fun onStop() {
        super.onStop()
        // Only an open diary starts the timer; leaving for the PIN screen while locked must not.
        if (!isChangingConfigurations && container.lockManager.state.value is LockState.Unlocked) {
            container.autoLock.onBackground(SystemClock.elapsedRealtime())
            handler.postDelayed(lockNow, container.autoLock.delayMs)
        }
    }
}
