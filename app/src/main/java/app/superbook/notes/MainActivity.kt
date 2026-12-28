package app.superbook.notes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.superbook.notes.data.prefs.AppSettings
import app.superbook.notes.ui.SuperbookRoot
import app.superbook.notes.ui.splash.SplashGate
import app.superbook.notes.ui.theme.SuperbookTheme

class MainActivity : ComponentActivity() {
    private val notifyPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 33) {
            notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val app = application as SuperbookApp
        setContent {
            val settings by app.container.settings.settings.collectAsState(initial = AppSettings())
            SuperbookTheme(settings.darkMode) {
                SplashGate {
                    SuperbookRoot(
                        container = app.container,
                        startIntent = intent,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
