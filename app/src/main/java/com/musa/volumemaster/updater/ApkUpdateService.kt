package com.musa.volumemaster.updater

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.musa.volumemaster.MainActivity
import com.musa.volumemaster.R
import com.musa.volumemaster.data.AppStrings
import com.musa.volumemaster.data.LocalizedStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class ApkUpdateService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private val userCancelled = AtomicBoolean(false)

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance.set(this)
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val strings = AppStrings.fromContext(this)
        ensureNotificationChannels(this)

        when (intent?.action) {
            ACTION_CANCEL_DOWNLOAD -> {
                cancelCurrentDownloadInternal()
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
                        strings = strings,
                        versionName = release.versionName,
                        progressPercent = 0,
                        indeterminate = true,
                        statusText = strings.svcPreparingDownload
                    )
                )

                if (downloadJob?.isActive == true) {
                    return START_NOT_STICKY
                }

                userCancelled.set(false)
                UpdateStateHolder.clearPersistedReady(this)
                acquirePowerAndWifiLocks()
                downloadJob = serviceScope.launch {
                    executeDownloadWithRetry(release)
                }
            }

            else -> {
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        val strings = AppStrings.fromContext(this)
        downloadJob?.cancel()
        releasePowerAndWifiLocks()
        UpdateStateHolder.setState(UpdateState.Error(strings.svcTimeoutError))
        stopForegroundCompat()
        stopSelf()
    }

    override fun onDestroy() {
        activeInstance.compareAndSet(this, null)
        downloadJob?.cancel()
        releasePowerAndWifiLocks()
        serviceScope.cancel()
        super.onDestroy()
    }

    internal fun cancelCurrentDownloadInternal() {
        userCancelled.set(true)
        downloadJob?.cancel()
        downloadJob = null
        releasePowerAndWifiLocks()
        UpdateStateHolder.clearPersistedReady(this)
        UpdateStateHolder.setState(UpdateState.Idle)
        stopForegroundCompat()
        stopSelf()
    }

    private suspend fun executeDownloadWithRetry(release: UpdateReleaseInfo) {
        val strings = AppStrings.fromContext(this)
        val updatesDir = File(filesDir, UPDATES_DIR_NAME).apply { mkdirs() }
        val safeName = release.fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "VolumeMaster-v${release.versionName}.apk" }
        val partFileName = "$safeName.v${release.versionCode}.part"
        val tempFile = File(updatesDir, partFileName)
        val finalFile = File(updatesDir, safeName)

        // Bersihkan fail .part versi lain supaya resume sentiasa tepat
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".part") && file.name != partFileName) {
                runCatching { file.delete() }
            }
        }

        var pendingPostStopAutoInstallFile: File? = null

        try {
            var downloadCompleted = false
            var lastError: Exception? = null

            for (attempt in 1..MAX_RETRY_ATTEMPTS) {
                currentCoroutineContext().ensureActive()
                try {
                    downloadAttempt(
                        strings = strings,
                        release = release,
                        tempFile = tempFile,
                        attempt = attempt
                    )
                    downloadCompleted = true
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (ioe: IOException) {
                    lastError = ioe
                    if (attempt < MAX_RETRY_ATTEMPTS) {
                        val existingBytes = if (tempFile.exists()) tempFile.length() else 0L
                        val retryLabel = strings.svcRetryingLabel(attempt + 1, MAX_RETRY_ATTEMPTS)
                        notifySafely(
                            NOTIFICATION_ID_PROGRESS,
                            buildProgressNotification(
                                strings = strings,
                                versionName = release.versionName,
                                progressPercent = calculatePercent(existingBytes, release.sizeBytes),
                                indeterminate = release.sizeBytes <= 0L,
                                statusText = retryLabel
                            )
                        )
                        delay(RETRY_BASE_DELAY_MS * attempt)
                    }
                }
            }

            if (!downloadCompleted) {
                throw lastError ?: IOException(strings.svcRetryFailedError(MAX_RETRY_ATTEMPTS))
            }

            currentCoroutineContext().ensureActive()

            // Sahkan integriti SHA-256 pada fail lengkap (tepat walaupun selepas HTTP Range resume)
            UpdateStateHolder.setState(UpdateState.Verifying(release))
            notifySafely(
                NOTIFICATION_ID_PROGRESS,
                buildProgressNotification(
                    strings = strings,
                    versionName = release.versionName,
                    progressPercent = 100,
                    indeterminate = true,
                    statusText = strings.svcVerifyingIntegrity
                )
            )

            if (release.sha256.isNotBlank()) {
                val actualSha256 = computeFileSha256(tempFile)
                if (!actualSha256.equals(release.sha256, ignoreCase = true)) {
                    runCatching { tempFile.delete() }
                    throw IOException(strings.svcSha256Failed)
                }
            }

            // Bersihkan APK lama sebelum tukar nama fail baharu
            updatesDir.listFiles()?.forEach { old ->
                if (old.name != tempFile.name) {
                    runCatching { old.delete() }
                }
            }

            if (finalFile.exists()) {
                runCatching { finalFile.delete() }
            }
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                runCatching { tempFile.delete() }
            }

            // Sahkan struktur APK dan padanan packageName sebelum buka pemasang sistem
            if (!ApkInstaller.isValidApkForApp(this, finalFile)) {
                runCatching { finalFile.delete() }
                throw IOException(strings.svcInvalidApkFile)
            }

            UpdateStateHolder.cleanupLegacyCacheUpdates(this)

            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val isScreenOn = powerManager?.isInteractive ?: true
            val isForeground = UpdateStateHolder.isAppInForeground() || isProcessInForeground()
            val canInstall = ApkInstaller.canRequestPackageInstalls(this)
            val canAutoLaunchAfterStop = isScreenOn && isForeground && canInstall

            // Simpan status siap pasang secara kekal supaya tidak hilang walau OS tutup proses
            UpdateStateHolder.persistReadyToInstall(
                context = this,
                release = release,
                apkFilePath = finalFile.absolutePath,
                shouldAutoInstall = !canAutoLaunchAfterStop
            )

            postReadyNotification(
                strings = strings,
                release = release,
                apkFilePath = finalFile.absolutePath,
                canInstall = canInstall
            )

            if (canAutoLaunchAfterStop) {
                pendingPostStopAutoInstallFile = finalFile
            }
        } catch (ce: CancellationException) {
            if (userCancelled.get()) {
                runCatching { tempFile.delete() }
                UpdateStateHolder.clearPersistedReady(this)
                UpdateStateHolder.setState(UpdateState.Idle)
            }
            throw ce
        } catch (e: Exception) {
            val errMsg = e.localizedMessage ?: strings.svcGenericDownloadError
            UpdateStateHolder.setState(UpdateState.Error(errMsg, release))
            postErrorNotification(strings, errMsg)
        } finally {
            // Lepaskan semua kunci & hentikan ForegroundService SEBELUM lancarkan PackageInstaller
            releasePowerAndWifiLocks()
            stopForegroundCompat()
            stopSelf()

            // Lancarkan pemasang di Main Thread selepas servis berhenti bagi elak install freeze
            pendingPostStopAutoInstallFile?.let { readyApk ->
                val appCtx = applicationContext
                ApkInstaller.launchInstallerOnMainThread(
                    context = appCtx,
                    apkFile = readyApk,
                    delayMs = POST_STOP_INSTALL_DELAY_MS
                ) { result ->
                    if (result != ApkInstaller.LaunchResult.LAUNCHED &&
                        result != ApkInstaller.LaunchResult.THROTTLED
                    ) {
                        UpdateStateHolder.updatePersistedPendingAutoInstall(appCtx, true)
                    }
                }
            }
        }
    }

    private suspend fun downloadAttempt(
        strings: LocalizedStrings,
        release: UpdateReleaseInfo,
        tempFile: File,
        attempt: Int
    ) {
        val existingBytes = if (tempFile.exists() && tempFile.isFile) tempFile.length() else 0L
        val resumeOffset = when {
            existingBytes <= 0L -> 0L
            release.sizeBytes > 0L && existingBytes >= release.sizeBytes -> {
                UpdateStateHolder.setState(
                    UpdateState.Downloading(
                        release = release,
                        progressPercent = 100,
                        downloadedBytes = existingBytes,
                        totalBytes = release.sizeBytes
                    )
                )
                return
            }
            else -> existingBytes
        }

        var connection: HttpURLConnection? = null
        try {
            val initialTotal = release.sizeBytes.coerceAtLeast(0L)
            UpdateStateHolder.setState(
                UpdateState.Downloading(
                    release = release,
                    progressPercent = calculatePercent(resumeOffset, initialTotal),
                    downloadedBytes = resumeOffset,
                    totalBytes = initialTotal
                )
            )

            connection = openConnectionWithRedirects(
                strings = strings,
                initialUrl = release.apkUrl,
                rangeStartByte = resumeOffset
            )
            val responseCode = connection.responseCode

            if (responseCode == HTTP_RANGE_NOT_SATISFIABLE) {
                if (release.sizeBytes > 0L && existingBytes == release.sizeBytes) {
                    return
                }
                runCatching { tempFile.delete() }
                throw IOException(strings.svcRangeMismatch)
            }

            if (responseCode !in 200..299) {
                throw IOException(strings.svcHttpDownloadError(responseCode))
            }

            val isPartialResume = responseCode == HttpURLConnection.HTTP_PARTIAL && resumeOffset > 0L
            val contentLength = connection.contentLengthLong
            val totalBytes = resolveTotalBytes(
                connection = connection,
                isPartialResume = isPartialResume,
                resumeOffset = resumeOffset,
                contentLength = contentLength,
                declaredSizeBytes = release.sizeBytes
            )

            var downloaded = if (isPartialResume) resumeOffset else 0L
            if (!isPartialResume && tempFile.exists()) {
                runCatching { tempFile.delete() }
            }

            var lastUiUpdateMs = 0L
            var lastNotificationUpdateMs = 0L
            var lastUiPercent = -1

            connection.inputStream.use { input ->
                FileOutputStream(tempFile, isPartialResume).use { output ->
                    val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break

                        output.write(buffer, 0, read)
                        downloaded += read

                        val percent = calculatePercent(downloaded, totalBytes)
                        val now = SystemClock.elapsedRealtime()

                        // Kemas kini state UI dengan lancar tanpa membebankan komposisi
                        if (percent != lastUiPercent || now - lastUiUpdateMs >= UI_UPDATE_INTERVAL_MS) {
                            lastUiPercent = percent
                            lastUiUpdateMs = now
                            UpdateStateHolder.setState(
                                UpdateState.Downloading(
                                    release = release,
                                    progressPercent = percent,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes.coerceAtLeast(0L)
                                )
                            )
                        }

                        // Hadkan kadar notifikasi (>= 800ms) untuk elak SystemUI throttle & install freeze
                        if (now - lastNotificationUpdateMs >= NOTIFICATION_MIN_INTERVAL_MS ||
                            (totalBytes > 0L && downloaded >= totalBytes)
                        ) {
                            lastNotificationUpdateMs = now
                            val progressLabel = strings.svcProgressLabel(
                                percent = percent,
                                downloadedMb = formatMb(downloaded),
                                totalMb = if (totalBytes > 0L) formatMb(totalBytes) else null,
                                attempt = attempt
                            )
                            notifySafely(
                                NOTIFICATION_ID_PROGRESS,
                                buildProgressNotification(
                                    strings = strings,
                                    versionName = release.versionName,
                                    progressPercent = percent,
                                    indeterminate = totalBytes <= 0L,
                                    statusText = progressLabel
                                )
                            )
                        }
                    }
                    output.flush()
                    runCatching { output.fd.sync() }
                }
            }
        } finally {
            connection?.disconnect()
        }
    }

    private suspend fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        BufferedInputStream(FileInputStream(file), HASH_BUFFER_SIZE).use { input ->
            val buffer = ByteArray(HASH_BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun resolveTotalBytes(
        connection: HttpURLConnection,
        isPartialResume: Boolean,
        resumeOffset: Long,
        contentLength: Long,
        declaredSizeBytes: Long
    ): Long {
        if (isPartialResume) {
            val contentRange = connection.getHeaderField("Content-Range")
            val parsedTotal = contentRange
                ?.substringAfter('/', "")
                ?.trim()
                ?.toLongOrNull()
            if (parsedTotal != null && parsedTotal > 0L) {
                return parsedTotal
            }
            if (contentLength > 0L) {
                return resumeOffset + contentLength
            }
        }
        return when {
            contentLength > 0L -> contentLength
            declaredSizeBytes > 0L -> declaredSizeBytes
            else -> -1L
        }
    }

    private fun openConnectionWithRedirects(
        strings: LocalizedStrings,
        initialUrl: String,
        rangeStartByte: Long
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("Connection", "keep-alive")
                if (rangeStartByte > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartByte-")
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException(strings.svcInvalidRedirect)
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException(strings.svcTooManyRedirects)
    }

    private fun isProcessInForeground(): Boolean {
        return try {
            val processInfo = ActivityManager.RunningAppProcessInfo()
            ActivityManager.getMyMemoryState(processInfo)
            processInfo.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        } catch (_: Exception) {
            false
        }
    }

    private fun calculatePercent(downloaded: Long, totalBytes: Long): Int {
        return if (totalBytes > 0L) {
            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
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

    private fun buildProgressNotification(
        strings: LocalizedStrings,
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
            .setContentTitle(strings.svcNotifProgressTitle(versionName))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progressPercent, indeterminate)
            .setContentIntent(contentPendingIntent)
            .addAction(0, strings.svcNotifCancelAction, cancelPendingIntent)
            .build()
    }

    private fun postReadyNotification(
        strings: LocalizedStrings,
        release: UpdateReleaseInfo,
        apkFilePath: String,
        canInstall: Boolean
    ) {
        val openAndInstallIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
            putExtra(MainActivity.EXTRA_AUTO_INSTALL_APK, true)
            putExtra(EXTRA_READY_APK_PATH, apkFilePath)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            REQ_INSTALL_READY,
            openAndInstallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = strings.svcNotifReadyBody(release.versionName, canInstall)

        val notification = NotificationCompat.Builder(this, CHANNEL_RESULT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(strings.svcNotifReadyTitle(release.versionName))
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        notifySafely(NOTIFICATION_ID_RESULT, notification)
    }

    private fun postErrorNotification(strings: LocalizedStrings, message: String) {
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
            .setContentTitle(strings.svcNotifErrorTitle)
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notifySafely(NOTIFICATION_ID_RESULT, notification)
    }

    private fun acquirePowerAndWifiLocks() {
        acquireWakeLock()
        acquireWifiLock()
    }

    private fun releasePowerAndWifiLocks() {
        releaseWifiLock()
        releaseWakeLock()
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

    private fun acquireWifiLock() {
        if (wifiLock?.isHeld == true) return
        try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                ?: return
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager.createWifiLock(lockMode, "VolumeMaster::ApkUpdateWifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            wifiLock = null
        }
    }

    private fun releaseWifiLock() {
        try {
            if (wifiLock?.isHeld == true) {
                wifiLock?.release()
            }
        } catch (_: Exception) {
            // Abaikan jika sudah dilepaskan
        } finally {
            wifiLock = null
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
        const val EXTRA_READY_APK_PATH = "extra_ready_apk_path"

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
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val RETRY_BASE_DELAY_MS = 2_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 20 * 60 * 1000L
        private const val UI_UPDATE_INTERVAL_MS = 350L
        private const val NOTIFICATION_MIN_INTERVAL_MS = 800L
        private const val POST_STOP_INSTALL_DELAY_MS = 350L
        private const val DOWNLOAD_BUFFER_SIZE = 16 * 1024
        private const val HASH_BUFFER_SIZE = 32 * 1024
        private const val HTTP_RANGE_NOT_SATISFIABLE = 416

        private val activeInstance = AtomicReference<ApkUpdateService?>(null)

        fun ensureNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.applicationContext
                    .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val strings = AppStrings.fromContext(context)

                val progressChannel = NotificationChannel(
                    CHANNEL_PROGRESS,
                    strings.svcChannelProgressName,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = strings.svcChannelProgressDesc
                    setShowBadge(false)
                }

                val doneChannel = NotificationChannel(
                    CHANNEL_RESULT,
                    strings.svcChannelResultName,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = strings.svcChannelResultDesc
                }

                manager.createNotificationChannel(progressChannel)
                manager.createNotificationChannel(doneChannel)
            }
        }

        fun requestCancel(context: Context) {
            val running = activeInstance.get()
            if (running != null) {
                running.cancelCurrentDownloadInternal()
                return
            }
            try {
                context.applicationContext.stopService(Intent(context.applicationContext, ApkUpdateService::class.java))
            } catch (_: Exception) {
                // Abaikan jika servis tidak aktif
            }
            UpdateStateHolder.clearPersistedReady(context)
            UpdateStateHolder.setState(UpdateState.Idle)
        }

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
