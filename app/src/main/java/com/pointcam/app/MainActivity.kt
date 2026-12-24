package com.pointcam.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pointcam.core.common.AppThemeMode
import com.pointcam.core.update.UpdateCheckWorker
import com.pointcam.ui.theme.PointCamTheme

class MainActivity : ComponentActivity() {

    var onVolumeShutterPressed: (() -> Boolean)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as PointCamApplication
        val openUpdates = intent?.getBooleanExtra(UpdateCheckWorker.EXTRA_OPEN_UPDATES, false) == true

        setContent {
            val settings by app.container.settingsDataStore.settingsFlow
                .collectAsStateWithLifecycle(initialValue = null)
            PointCamTheme(themeMode = settings?.themeMode ?: AppThemeMode.SYSTEM) {
                PointCamNavHost(openSettingsOnStart = openUpdates)
            }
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
