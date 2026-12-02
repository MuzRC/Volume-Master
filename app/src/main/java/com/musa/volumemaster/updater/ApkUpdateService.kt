package com.musa.volumemaster.updater

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.musa.volumemaster.MainActivity
import com.musa.volumemaster.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class ApkUpdateService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                downloadJob?.cancel()
                downloadJob = null
                releaseWakeLock()
                UpdateStateHolder.setState(UpdateState.Idle)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_DOWNLOAD -> {
                val release = extractRelease(intent)
                if (release == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }

                startForegroundWithNotification(
                    buildProgressNotification(
                        versionName = release.versionName,
                        progressPercent = 0,
                        indeterminate = true,
                        statusText = "Menyediakan muat turun..."
                    )
                )

                if (downloadJob?.isActive == true) {
                    return START_NOT_STICKY
                }

                acquireWakeLock()
                downloadJob = serviceScope.launch {
                    executeDownload(release)
                }
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        downloadJob?.cancel()
        releaseWakeLock()
        UpdateStateHolder.setState(
            UpdateState.Error("Had masa servis latar depan tamat. Sila cuba muat turun semula.")
        )
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun executeDownload(release: UpdateReleaseInfo) {
        val updatesDir = File(cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }
        val safeName = release.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "VolumeMaster-v${release.versionName}.apk" }
        val tempFile = File(updatesDir, "$safeName.part")
        val finalFile = File(updatesDir, safeName)

        var connection: HttpURLConnection? = null
        try {
            UpdateStateHolder.setState(
                UpdateState.Downloading(
                    release = release,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = release.sizeBytes.coerceAtLeast(0L)
                )
            )

            connection = openConnectionWithRedirects(release.apkUrl)
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IOException("Gagal memuat turun APK (HTTP $responseCode).")
            }

            val contentLength = connection.contentLengthLong
            val totalBytes = when {
                contentLength > 0L -> contentLength
                release.sizeBytes > 0L -> release.sizeBytes
                else -> -1L
            }

            if (tempFile.exists()) tempFile.delete()

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastUiUpdateMs = 0L
            var lastPercent = -1

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break

                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read

                        val percent = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }

                        val now = SystemClock.elapsedRealtime()
                        if (percent != lastPercent || now - lastUiUpdateMs >= 450L) {
                            lastPercent = percent
                            lastUiUpdateMs = now

                            UpdateStateHolder.setState(
                                UpdateState.Downloading(
                                    release = release,
                                    progressPercent = percent,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes.coerceAtLeast(0L)
                                )
                            )

                            val progressLabel = if (totalBytes > 0L) {
                                "$percent% • ${formatMb(downloaded)} / ${formatMb(totalBytes)}"
                            } else {
                                "Dimuat turun ${formatMb(downloaded)}"
                            }
                            notifySafely(
                                NOTIFICATION_ID_PROGRESS,
                                buildProgressNotification(
                                    versionName = release.versionName,
                                    progressPercent = percent,
                                    indeterminate = totalBytes <= 0L,
                                    statusText = progressLabel
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()

            // Sahkan integriti SHA-256 jika tersedia dalam version.json
            UpdateStateHolder.setState(UpdateState.Verifying(release))
            notifySafely(
                NOTIFICATION_ID_PROGRESS,
                buildProgressNotification(
                    versionName = release.versionName,
                    progressPercent = 100,
                    indeterminate = true,
                    statusText = "Mengesahkan integriti fail..."
                )
            )

            if (release.sha256.isNotBlank()) {
                val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha256.equals(release.sha256, ignoreCase = true)) {
                    tempFile.delete()
                    throw IOException("Pengesahan SHA-256 gagal. Fail muat turun mungkin rosak.")
                }
            }

            // Bersihkan APK lama sebelum tukar nama fail baharu
            updatesDir.listFiles()?.forEach { old ->
                if (old.name != tempFile.name) {
                    old.delete()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val isScreenOn = powerManager?.isInteractive ?: true
            val canInstall = ApkInstaller.canRequestPackageInstalls(this)

            // Jika skrin sedang hidup & izin pasang sudah aktif, terus buka pemasang sekarang
            val launchedImmediately = if (isScreenOn && canInstall) {
                ApkInstaller.launchInstaller(this, finalFile)
            } else {
                false
            }

            // Jika skrin padam atau izin belum aktif, tanda untuk auto-pasang bila pengguna buka app
            UpdateStateHolder.setReadyToInstall(
                release = release,
                apkFilePath = finalFile.absolutePath,
                shouldAutoInstall = !launchedImmediately
            )

            postReadyNotification(release, canInstall)
        } catch (ce: CancellationException) {
            tempFile.delete()
            UpdateStateHolder.setState(UpdateState.Idle)
            throw ce
        } catch (e: Exception) {
            tempFile.delete()
            val errMsg = e.localizedMessage ?: "Ralat semasa memuat turun kemaskini."
            UpdateStateHolder.setState(UpdateState.Error(errMsg, release))
            postErrorNotification(errMsg)
        } finally {
            connection?.disconnect()
            releaseWakeLock()
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun openConnectionWithRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/octet-stream")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Pautan alihan muat turun tidak sah.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Terlalu banyak alihan pautan muat turun.")
    }

    private fun startForegroundWithNotification(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID_PROGRESS, notification, fgsType)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifySafely(id: Int, notification: Notification) {
        if (canPostNotifications()) {
            notificationManager.notify(id, notification)
        }
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                "Progres Kemaskini",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Memaparkan progres muat turun kemaskini Volume Master."
                setShowBadge(false)
            }

            val doneChannel = NotificationChannel(
                CHANNEL_RESULT,
                "Status Kemaskini",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Memaklumkan apabila fail kemaskini sedia untuk dipasang."
            }

            notificationManager.createNotificationChannel(progressChannel)
            notificationManager.createNotificationChannel(doneChannel)
        }
    }

    private fun buildProgressNotification(
        versionName: String,
        progressPercent: Int,
        indeterminate: Boolean,
        statusText: String
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = Intent(this, ApkUpdateService::class.java).apply {
            action = ACTION_CANCEL_DOWNLOAD
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            REQ_CANCEL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Memuat turun Volume Master v$versionName")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progressPercent, indeterminate)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Batal", cancelPendingIntent)
            .build()
    }

    private fun postReadyNotification(release: UpdateReleaseInfo, canInstall: Boolean) {
        val openAndInstallIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
            putExtra(MainActivity.EXTRA_AUTO_INSTALL_APK, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQ_INSTALL_READY,
            openAndInstallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = if (canInstall) {
            "Ketuk untuk memasang Volume Master v${release.versionName} sekarang."
        } else {
            "Muat turun selesai. Ketuk untuk benarkan pemasangan dan terus pasang."
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Kemaskini v${release.versionName} Siap Dimuat Turun")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        notifySafely(NOTIFICATION_ID_RESULT, notification)
    }

    private fun postErrorNotification(message: String) {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQ_OPEN_APP,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Muat Turun Kemaskini Gagal")
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notifySafely(NOTIFICATION_ID_RESULT, notification)
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "VolumeMaster::ApkUpdateWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MS)
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
            // Abaikan jika sudah dilepaskan
        } finally {
            wakeLock = null
        }
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun extractRelease(intent: Intent): UpdateReleaseInfo? {
        val apkUrl = intent.getStringExtra(EXTRA_APK_URL) ?: return null
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME) ?: return null
        return UpdateReleaseInfo(
            versionCode = intent.getIntExtra(EXTRA_VERSION_CODE, 0),
            versionName = versionName,
            fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: "VolumeMaster-v$versionName.apk",
            apkUrl = apkUrl,
            sizeBytes = intent.getLongExtra(EXTRA_SIZE_BYTES, -1L),
            sha256 = intent.getStringExtra(EXTRA_SHA256) ?: "",
            releaseNotes = intent.getStringExtra(EXTRA_RELEASE_NOTES) ?: "",
            updatedAt = intent.getStringExtra(EXTRA_UPDATED_AT) ?: ""
        )
    }

    companion object {
        const val ACTION_START_DOWNLOAD = "com.musa.volumemaster.action.START_UPDATE_DOWNLOAD"
        const val ACTION_CANCEL_DOWNLOAD = "com.musa.volumemaster.action.CANCEL_UPDATE_DOWNLOAD"

        private const val EXTRA_VERSION_CODE = "extra_version_code"
        private const val EXTRA_VERSION_NAME = "extra_version_name"
        private const val EXTRA_FILE_NAME = "extra_file_name"
        private const val EXTRA_APK_URL = "extra_apk_url"
        private const val EXTRA_SIZE_BYTES = "extra_size_bytes"
        private const val EXTRA_SHA256 = "extra_sha256"
        private const val EXTRA_RELEASE_NOTES = "extra_release_notes"
        private const val EXTRA_UPDATED_AT = "extra_updated_at"

        private const val CHANNEL_PROGRESS = "volumemaster_update_progress"
        private const val CHANNEL_RESULT = "volumemaster_update_result"
        private const val NOTIFICATION_ID_PROGRESS = 4101
        private const val NOTIFICATION_ID_RESULT = 4102
        private const val REQ_OPEN_APP = 5101
        private const val REQ_CANCEL = 5102
        private const val REQ_INSTALL_READY = 5103

        private const val UPDATES_DIR_NAME = "updates"
        private const val CONNECT_TIMEOUT_MS = 20_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
        private const val WAKE_LOCK_TIMEOUT_MS = 15 * 60 * 1000L

        fun createStartIntent(context: Context, release: UpdateReleaseInfo): Intent {
            return Intent(context, ApkUpdateService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_VERSION_CODE, release.versionCode)
                putExtra(EXTRA_VERSION_NAME, release.versionName)
                putExtra(EXTRA_FILE_NAME, release.fileName)
                putExtra(EXTRA_APK_URL, release.apkUrl)
                putExtra(EXTRA_SIZE_BYTES, release.sizeBytes)
                putExtra(EXTRA_SHA256, release.sha256)
                putExtra(EXTRA_RELEASE_NOTES, release.releaseNotes)
                putExtra(EXTRA_UPDATED_AT, release.updatedAt)
            }
        }

        fun createCancelIntent(context: Context): Intent {
            return Intent(context, ApkUpdateService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
        }
    }
}
