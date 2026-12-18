package com.musa.volumemaster.updater

import android.content.Context
import android.os.SystemClock
import com.musa.volumemaster.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object UpdateStateHolder {

    private const val PREFS_NAME = "volumemaster_update_state_prefs"
    private const val KEY_APK_PATH = "ready_apk_path"
    private const val KEY_PENDING_AUTO_INSTALL = "pending_auto_install"
    private const val KEY_VERSION_CODE = "ready_version_code"
    private const val KEY_VERSION_NAME = "ready_version_name"
    private const val KEY_FILE_NAME = "ready_file_name"
    private const val KEY_APK_URL = "ready_apk_url"
    private const val KEY_SIZE_BYTES = "ready_size_bytes"
    private const val KEY_SHA256 = "ready_sha256"
    private const val KEY_RELEASE_NOTES = "ready_release_notes"
    private const val KEY_UPDATED_AT = "ready_updated_at"

    private const val UPDATES_DIR_NAME = "updates"
    private const val INSTALLER_LAUNCH_COOLDOWN_MS = 2_500L

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val pendingAutoInstall = AtomicBoolean(false)
    private val appInForeground = AtomicBoolean(false)
    private val lastInstallerLaunchAtMs = AtomicLong(0L)

    fun setState(newState: UpdateState) {
        if (newState !is UpdateState.ReadyToInstall) {
            pendingAutoInstall.set(false)
        }
        _state.value = newState
    }

    fun setReadyToInstall(
        release: UpdateReleaseInfo,
        apkFilePath: String,
        shouldAutoInstall: Boolean
    ) {
        pendingAutoInstall.set(shouldAutoInstall)
        _state.value = UpdateState.ReadyToInstall(
            release = release,
            apkFilePath = apkFilePath
        )
    }

    fun persistReadyToInstall(
        context: Context,
        release: UpdateReleaseInfo,
        apkFilePath: String,
        shouldAutoInstall: Boolean
    ) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_APK_PATH, apkFilePath)
            .putBoolean(KEY_PENDING_AUTO_INSTALL, shouldAutoInstall)
            .putInt(KEY_VERSION_CODE, release.versionCode)
            .putString(KEY_VERSION_NAME, release.versionName)
            .putString(KEY_FILE_NAME, release.fileName)
            .putString(KEY_APK_URL, release.apkUrl)
            .putLong(KEY_SIZE_BYTES, release.sizeBytes)
            .putString(KEY_SHA256, release.sha256)
            .putString(KEY_RELEASE_NOTES, release.releaseNotes)
            .putString(KEY_UPDATED_AT, release.updatedAt)
            .apply()

        setReadyToInstall(
            release = release,
            apkFilePath = apkFilePath,
            shouldAutoInstall = shouldAutoInstall
        )
    }

    fun updatePersistedPendingAutoInstall(context: Context, pending: Boolean) {
        pendingAutoInstall.set(pending)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_APK_PATH)) {
            prefs.edit().putBoolean(KEY_PENDING_AUTO_INSTALL, pending).apply()
        }
    }

    fun clearPersistedReady(context: Context) {
        pendingAutoInstall.set(false)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().clear().apply()
    }

    fun restoreReadyStateIfValid(
        context: Context,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        overrideApkPath: String? = null,
        forceAutoInstall: Boolean = false
    ): UpdateState.ReadyToInstall? {
        val appContext = context.applicationContext
        val currentState = _state.value

        // Jangan ganggu proses muat turun/semakan yang sedang berjalan
        if (currentState is UpdateState.Checking ||
            currentState is UpdateState.Downloading ||
            currentState is UpdateState.Verifying
        ) {
            return null
        }

        // Semak jika keadaan semasa sudah ReadyToInstall
        if (currentState is UpdateState.ReadyToInstall) {
            val file = File(currentState.apkFilePath)
            val alreadyInstalled = currentState.release.versionCode > 0 &&
                currentState.release.versionCode <= currentVersionCode
            if (alreadyInstalled || !file.exists() || file.length() <= 0L) {
                runCatching { if (file.exists()) file.delete() }
                clearPersistedReady(appContext)
                _state.value = UpdateState.Idle
                return null
            }
            if (forceAutoInstall) {
                updatePersistedPendingAutoInstall(appContext, true)
            }
            return currentState
        }

        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedPath = prefs.getString(KEY_APK_PATH, null).orEmpty().ifBlank {
            overrideApkPath.orEmpty()
        }
        if (savedPath.isBlank()) {
            cleanupLegacyCacheUpdates(appContext)
            return null
        }

        val apkFile = File(savedPath)
        val savedCode = prefs.getInt(KEY_VERSION_CODE, 0)
        val alreadyInstalled = savedCode > 0 && savedCode <= currentVersionCode

        if (alreadyInstalled) {
            runCatching { if (apkFile.exists()) apkFile.delete() }
            clearPersistedReady(appContext)
            cleanupLegacyCacheUpdates(appContext)
            return null
        }

        if (!apkFile.exists() || apkFile.length() <= 0L || !ApkInstaller.isValidApkForApp(appContext, apkFile)) {
            runCatching { if (apkFile.exists()) apkFile.delete() }
            clearPersistedReady(appContext)
            return null
        }

        val savedVersionName = prefs.getString(KEY_VERSION_NAME, null).orEmpty()
            .ifBlank { if (savedCode > 0) "1.0.$savedCode" else apkFile.nameWithoutExtension }
        val release = UpdateReleaseInfo(
            versionCode = savedCode,
            versionName = savedVersionName,
            fileName = prefs.getString(KEY_FILE_NAME, null).orEmpty().ifBlank { apkFile.name },
            apkUrl = prefs.getString(KEY_APK_URL, null).orEmpty(),
            sizeBytes = prefs.getLong(KEY_SIZE_BYTES, apkFile.length()),
            sha256 = prefs.getString(KEY_SHA256, null).orEmpty(),
            releaseNotes = prefs.getString(KEY_RELEASE_NOTES, null).orEmpty(),
            updatedAt = prefs.getString(KEY_UPDATED_AT, null).orEmpty()
        )

        val shouldAuto = forceAutoInstall || prefs.getBoolean(KEY_PENDING_AUTO_INSTALL, false)
        setReadyToInstall(
            release = release,
            apkFilePath = apkFile.absolutePath,
            shouldAutoInstall = shouldAuto
        )
        if (forceAutoInstall) {
            updatePersistedPendingAutoInstall(appContext, true)
        }
        return _state.value as? UpdateState.ReadyToInstall
    }

    fun cleanupLegacyCacheUpdates(context: Context) {
        val legacyDir = File(context.applicationContext.cacheDir, UPDATES_DIR_NAME)
        if (legacyDir.exists() && legacyDir.isDirectory) {
            legacyDir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    fun markPendingAutoInstall(pending: Boolean) {
        pendingAutoInstall.set(pending)
    }

    fun hasPendingAutoInstall(): Boolean = pendingAutoInstall.get()

    fun consumePendingAutoInstall(): Boolean = pendingAutoInstall.getAndSet(false)

    fun consumePendingAutoInstall(context: Context): Boolean {
        val wasPending = pendingAutoInstall.getAndSet(false)
        if (wasPending) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (prefs.contains(KEY_APK_PATH)) {
                prefs.edit().putBoolean(KEY_PENDING_AUTO_INSTALL, false).apply()
            }
        }
        return wasPending
    }

    fun setAppInForeground(inForeground: Boolean) {
        appInForeground.set(inForeground)
    }

    fun isAppInForeground(): Boolean = appInForeground.get()

    fun tryAcquireInstallLaunchSlot(): Boolean {
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val prev = lastInstallerLaunchAtMs.get()
            if (prev > 0L && now - prev < INSTALLER_LAUNCH_COOLDOWN_MS) {
                return false
            }
            if (lastInstallerLaunchAtMs.compareAndSet(prev, now)) {
                return true
            }
        }
    }

    fun resetInstallLaunchSlot() {
        lastInstallerLaunchAtMs.set(0L)
    }
}
