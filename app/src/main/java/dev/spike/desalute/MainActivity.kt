package dev.spike.desalute

import android.content.Intent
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
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.spike.desalute.reminder.DoseNotifications
import dev.spike.desalute.reminder.ReminderNotifications
import dev.spike.desalute.security.LockState
import dev.spike.desalute.ui.AppNavHost
import dev.spike.desalute.ui.components.NoPersonalizedLearning
import dev.spike.desalute.ui.lock.KeyUpgrade
import dev.spike.desalute.ui.lock.LockGate
import dev.spike.desalute.ui.onboarding.ReminderSetupScreen
import dev.spike.desalute.ui.settings.SettingsViewModel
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
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val settings by container.currentSettings.collectAsStateWithLifecycle()
            val lockState by container.lockManager.state.collectAsStateWithLifecycle()
            val current = settings ?: return@setContent
            DeSaluteTheme(palette = current.theme.resolve(isSystemInDarkTheme())) {
                NoPersonalizedLearning {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        when (val state = lockState) {
                            is LockState.Unlocked -> key(state.session) {
                                KeyUpgrade(container.lockManager, container.authenticator)
                                CompositionLocalProvider(LocalViewModelStoreOwner provides state.session) {
                                    if (current.reminderOnboardingDone) {
                                        AppNavHost(container = container, session = state.session)
                                    } else {
                                        val vm: SettingsViewModel =
                                            viewModel(factory = SettingsViewModel.factory(container))
                                        ReminderSetupScreen(current, vm)
                                    }
                                }
                            }
                            else -> LockGate(state = state, container = container)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ReminderNotifications.ACTION_ADD_ENTRY -> {
                ReminderNotifications.dismiss(this)
                container.pendingAddEntry.value = true
            }
            ReminderNotifications.ACTION_OPEN_DIARY -> ReminderNotifications.dismiss(this)
            DoseNotifications.ACTION_OPEN_MEDICATIONS -> container.pendingOpenMedications.value = true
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
