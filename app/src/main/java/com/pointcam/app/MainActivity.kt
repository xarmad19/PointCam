package com.pointcam.app

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pointcam.core.common.AppThemeMode
import com.pointcam.core.update.UpdateCheckWorker
import com.pointcam.ui.theme.PointCamTheme

class MainActivity : ComponentActivity() {

    var onVolumeShutterPressed: (() -> Boolean)? = null
    private val openUpdatesSignal = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PointCamApplication
        if (intent?.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false) == true) {
            openUpdatesSignal.intValue += 1
        }

        setContent {
            val settings by app.container.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = null)
            val updatesTrigger by openUpdatesSignal
            PointCamTheme(themeMode = settings?.themeMode ?: AppThemeMode.SYSTEM) {
                PointCamNavHost(openUpdatesTrigger = updatesTrigger)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false)) {
            openUpdatesSignal.intValue += 1
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            if (onVolumeShutterPressed?.invoke() == true) {
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
