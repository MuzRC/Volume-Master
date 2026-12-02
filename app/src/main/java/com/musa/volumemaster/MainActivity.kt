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

        setContent {
            VolumeMasterTheme {
                VolumeMainScreen(viewModel = viewModel)
            }
        }
    }

    override fun onStart() {
        super.onStart()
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

    override fun onStop() {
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

    companion object {
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    }
}
