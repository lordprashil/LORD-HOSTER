package com.lord.hoster

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.lord.hoster.data.HosterPrefs
import com.lord.hoster.data.HosterStore
import com.lord.hoster.service.HostService
import com.lord.hoster.ui.HosterApp
import com.lord.hoster.ui.theme.HosterTheme

class MainActivity : ComponentActivity() {

    private val store by lazy { HosterStore(applicationContext) }
    private val prefs by lazy { HosterPrefs(this) }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional; the server runs without it */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        // Android 13+ requires this permission before the service notification can be shown.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            HosterTheme {
                HosterApp(store)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Permissions may have been revoked or the folder moved while the app was in the background.
        store.refreshFolderState()
    }

    override fun onDestroy() {
        // Hosting continues in the background by default. Stop only if the user asked for that.
        if (!isChangingConfigurations && prefs.stopWhenAppClosed) {
            HostService.stop(this)
        }
        super.onDestroy()
    }
}
