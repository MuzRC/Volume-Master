package com.musa.volumemaster.updater

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

object ApkInstaller {

    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private val mainHandler = Handler(Looper.getMainLooper())

    enum class LaunchResult {
        LAUNCHED,
        THROTTLED,
        PERMISSION_REQUIRED,
        INVALID_APK,
        FAILED
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun isValidApkForApp(context: Context, apkFile: File): Boolean {
        if (!apkFile.exists() || !apkFile.isFile || apkFile.length() <= 0L) {
            return false
        }
        return try {
            val pm = context.packageManager
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
            }
            packageInfo != null && packageInfo.packageName == context.packageName
        } catch (_: Exception) {
            false
        }
    }

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, APK_MIME_TYPE)
            clipData = ClipData.newRawUri("VolumeMasterApk", contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun launchInstallerDetailed(
        context: Context,
        apkFile: File,
        bypassCooldown: Boolean = false
    ): LaunchResult {
        if (!canRequestPackageInstalls(context)) {
            return LaunchResult.PERMISSION_REQUIRED
        }
        if (!isValidApkForApp(context, apkFile)) {
            return LaunchResult.INVALID_APK
        }
        if (!bypassCooldown && !UpdateStateHolder.tryAcquireInstallLaunchSlot()) {
            return LaunchResult.THROTTLED
        }

        return try {
            val intent = buildInstallIntent(context, apkFile)
            context.startActivity(intent)
            LaunchResult.LAUNCHED
        } catch (_: Exception) {
            UpdateStateHolder.resetInstallLaunchSlot()
            LaunchResult.FAILED
        }
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        val result = launchInstallerDetailed(context, apkFile, bypassCooldown = false)
        return result == LaunchResult.LAUNCHED || result == LaunchResult.THROTTLED
    }

    fun launchInstallerOnMainThread(
        context: Context,
        apkFile: File,
        delayMs: Long = 0L,
        onResult: ((LaunchResult) -> Unit)? = null
    ) {
        val appContext = context.applicationContext
        val action = Runnable {
            val result = launchInstallerDetailed(appContext, apkFile, bypassCooldown = false)
            onResult?.invoke(result)
        }
        if (delayMs <= 0L && Looper.myLooper() == Looper.getMainLooper()) {
            action.run()
        } else {
            mainHandler.postDelayed(action, delayMs.coerceAtLeast(0L))
        }
    }
}
