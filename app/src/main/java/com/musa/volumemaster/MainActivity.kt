package com.musa.volumemaster

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import com.musa.volumemaster.ui.VolumeMainScreen
import com.musa.volumemaster.ui.VolumeViewModel
import com.musa.volumemaster.ui.theme.VolumeMasterTheme
import com.musa.volumemaster.updater.ApkUpdateService
import com.musa.volumemaster.updater.UpdateStateHolder

class MainActivity : ComponentActivity() {

    private val viewModel: VolumeViewModel by viewModels()

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (action == ACTION_VOLUME_CHANGED ||
                action == AudioManager.RINGER_MODE_CHANGED_ACTION
            ) {
                viewModel.onSystemVolumeChanged()
            }
        }
    }

    private var isReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        handleNavigationIntent(intent)

        setContent {
            VolumeMasterTheme {
                VolumeMainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNavigationIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        UpdateStateHolder.setAppInForeground(true)
        if (!isReceiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(
                this,
                volumeReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isReceiverRegistered = true
        }
        viewModel.loadInitialData()
    }

    override fun onResume() {
        super.onResume()
        UpdateStateHolder.setAppInForeground(true)
        viewModel.refreshPermissionStatus()
        viewModel.tryPendingAutoInstall()
    }

    override fun onStop() {
        UpdateStateHolder.setAppInForeground(false)
        super.onStop()
        if (isReceiverRegistered) {
            try {
                unregisterReceiver(volumeReceiver)
            } catch (_: IllegalArgumentException) {
                // Abaikan jika receiver sudah dinyahdaftar
            }
            isReceiverRegistered = false
        }
    }

    private fun handleNavigationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS_TAB, false)) {
            viewModel.selectTab(2)
            intent.removeExtra(EXTRA_OPEN_SETTINGS_TAB)
        }
        if (intent.getBooleanExtra(EXTRA_AUTO_INSTALL_APK, false)) {
            val readyApkPath = intent.getStringExtra(ApkUpdateService.EXTRA_READY_APK_PATH)
            viewModel.requestAutoInstallFromNotification(readyApkPath)
            intent.removeExtra(EXTRA_AUTO_INSTALL_APK)
            intent.removeExtra(ApkUpdateService.EXTRA_READY_APK_PATH)
        }
    }

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_OPEN_SETTINGS_TAB = "extra_open_settings_tab"
        const val EXTRA_AUTO_INSTALL_APK = "extra_auto_install_apk"
    }
}
