package com.musa.volumemaster.automute

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.musa.volumemaster.MainActivity
import com.musa.volumemaster.R

/**
 * Servis latar depan ringan untuk mengelakkan sistem telefon membekukan proses Volume Master.
 * Tidak menggunakan WakeLock, tidak membuat imbasan berkala (polling), dan tiada akses rangkaian
 * supaya penggunaan bateri kekal minimum.
 */
class AutoMuteKeepAliveService : Service() {

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == ACTION_STOP_FROM_NOTIFICATION) {
            val store = AppAutoMuteStore(applicationContext)
            val current = store.loadConfig()
            if (current.foregroundKeepAlive) {
                store.saveConfig(current.copy(foregroundKeepAlive = false))
            }
            stopKeepAlive()
            return START_NOT_STICKY
        }

        val store = AppAutoMuteStore(applicationContext)
        val config = store.loadConfig()

        // Sentiasa panggil startForeground terlebih dahulu untuk elak ForegroundServiceDidNotStartInTimeException
        startForegroundCompat(buildSilentNotification(config.selectedPackages.size))

        if (!config.enabled || !config.foregroundKeepAlive) {
            stopKeepAlive()
            return START_NOT_STICKY
        }

        AppAutoMuteRuntimeState.setKeepAliveRunning(true)
        return START_STICKY
    }

    override fun onDestroy() {
        AppAutoMuteRuntimeState.setKeepAliveRunning(false)
        super.onDestroy()
    }

    private fun stopKeepAlive() {
        AppAutoMuteRuntimeState.setKeepAliveRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundCompat(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Mod Kekal Aktif Auto App",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Notifikasi senyap ringan bagi mengelakkan sistem membekukan fungsi Auto Senyap App."
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildSilentNotification(selectedCount: Int): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_AUTO_MUTE_TAB, true)
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_TAB,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AutoMuteKeepAliveService::class.java).apply {
            action = ACTION_STOP_FROM_NOTIFICATION
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP_SERVICE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detailText = if (selectedCount > 0) {
            "Memantau $selectedCount aplikasi secara pasif (jimat bateri)."
        } else {
            "Sedia memantau aplikasi terpilih secara pasif."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Auto Senyap Media Aktif")
            .setContentText(detailText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPendingIntent)
            .addAction(0, "Matikan", stopPendingIntent)
            .build()
    }

    companion object {
        private const val TAG = "AutoMuteKeepAliveSvc"
        private const val CHANNEL_ID = "volumemaster_automute_keepalive"
        private const val NOTIFICATION_ID = 4301
        private const val REQ_OPEN_TAB = 5301
        private const val REQ_STOP_SERVICE = 5302

        const val ACTION_SYNC = "com.musa.volumemaster.action.AUTOMUTE_KEEPALIVE_SYNC"
        const val ACTION_STOP_FROM_NOTIFICATION = "com.musa.volumemaster.action.AUTOMUTE_KEEPALIVE_STOP"

        fun sync(context: Context): Boolean {
            val appContext = context.applicationContext
            val config = AppAutoMuteStore(appContext).loadConfig()
            val shouldRun = config.enabled && config.foregroundKeepAlive

            return if (shouldRun) {
                try {
                    val intent = Intent(appContext, AutoMuteKeepAliveService::class.java).apply {
                        action = ACTION_SYNC
                    }
                    ContextCompat.startForegroundService(appContext, intent)
                    true
                } catch (e: Exception) {
                    Log.w(TAG, "Tidak dapat memulakan servis kekal aktif dari latar belakang", e)
                    AppAutoMuteRuntimeState.setKeepAliveRunning(false)
                    false
                }
            } else {
                try {
                    appContext.stopService(Intent(appContext, AutoMuteKeepAliveService::class.java))
                } catch (_: Exception) {
                    // Abaikan jika servis belum berjalan
                }
                AppAutoMuteRuntimeState.setKeepAliveRunning(false)
                true
            }
        }
    }
}
