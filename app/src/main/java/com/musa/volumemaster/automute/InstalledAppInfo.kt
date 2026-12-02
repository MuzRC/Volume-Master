package com.musa.volumemaster.automute

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val icon: ImageBitmap?
)

object InstalledAppLoader {

    fun loadLaunchableApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val selfPackage = context.packageName
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val result = ArrayList<InstalledAppInfo>()

        for (info in resolveInfos) {
            val activityInfo = info.activityInfo ?: continue
            val pkg = activityInfo.packageName ?: continue
            if (pkg == selfPackage || !seenPackages.add(pkg)) continue

            val appName = info.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
            val appFlags = activityInfo.applicationInfo?.flags ?: 0
            val isSystem = (appFlags and ApplicationInfo.FLAG_SYSTEM) != 0

            val iconBitmap = try {
                info.loadIcon(pm)?.toBitmap(width = 96, height = 96)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }

            result.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appName = appName,
                    isSystemApp = isSystem,
                    icon = iconBitmap
                )
            )
        }

        return result.sortedBy { it.appName.lowercase() }
    }
}
