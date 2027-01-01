package app.superbook.notes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.ui.LaunchRequest
import app.superbook.notes.ui.SuperbookRoot
import app.superbook.notes.ui.splash.SplashGate
import app.superbook.notes.ui.theme.SuperbookTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val notifyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val launches = MutableStateFlow(LaunchRequest(0L, null))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (savedInstanceState == null) {
            launches.value = LaunchRequest(System.nanoTime(), intent)
        }
        val app = application as SuperbookApp
        setContent {
            val settings by app.container.settings.settings.collectAsState(initial = AppSettings())
            val launch by launches.collectAsState()
            androidx.compose.runtime.LaunchedEffect(settings.lockEnabled) {
                if (settings.lockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            SuperbookTheme(settings.darkMode) {
                SplashGate {
                    SuperbookRoot(
                        container = app.container,
                        launchRequest = launch,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launches.value = LaunchRequest(System.nanoTime(), intent)
    }

    override fun onStart() {
        super.onStart()
        val app = application as SuperbookApp
        val leftAt = app.lastBackgroundAt
        if (leftAt <= 0L) return
        if (app.lockEnabledCached) {
            val timeoutMs = app.lockTimeoutMinutesCached * 60_000L
            if (System.currentTimeMillis() - leftAt >= timeoutMs) {
                app.container.session.lockApp()
                app.container.files.clearSensitiveCache()
                app.container.refreshWidgets()
            }
        }
        lifecycleScope.launch {
            if (!app.container.settings.lockEnabled()) return@launch
            val timeoutMs = app.container.settings.current().lockTimeoutMinutes * 60_000L
            if (System.currentTimeMillis() - leftAt >= timeoutMs && app.container.session.appUnlocked) {
                app.container.session.lockApp()
                app.container.files.clearSensitiveCache()
                app.container.refreshWidgets()
            }
        }
    }

    override fun onStop() {
        val app = application as SuperbookApp
        app.lastBackgroundAt = System.currentTimeMillis()
        if (app.lockEnabledCached && app.lockTimeoutMinutesCached <= 0) {
            app.container.session.lockApp()
            app.container.files.clearSensitiveCache()
            app.container.refreshWidgets()
        }
        super.onStop()
    }
}
