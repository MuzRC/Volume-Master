package com.musa.volumemaster.updater

data class UpdateReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val fileName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val releaseNotes: String,
    val updatedAt: String
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(
        val currentVersion: String,
        val currentCode: Int
    ) : UpdateState
    data class UpdateAvailable(
        val release: UpdateReleaseInfo
    ) : UpdateState
    data class Downloading(
        val release: UpdateReleaseInfo,
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : UpdateState
    data class Verifying(
        val release: UpdateReleaseInfo
    ) : UpdateState
    data class ReadyToInstall(
        val release: UpdateReleaseInfo,
        val apkFilePath: String
    ) : UpdateState
    data class Error(
        val message: String,
        val release: UpdateReleaseInfo? = null
    ) : UpdateState
}

data class AppPermissionStatus(
    val isDndGranted: Boolean = false,
    val isNotificationGranted: Boolean = true,
    val isInstallPermissionGranted: Boolean = false,
    val isBatteryOptimizationIgnored: Boolean = false,
    val isAccessibilityEnabled: Boolean = false,
    val requiresNotificationPermission: Boolean = false
) {
    val requiredGrantedCount: Int
        get() = listOf(
            isDndGranted,
            isNotificationGranted,
            isInstallPermissionGranted
        ).count { it }

    val requiredTotalCount: Int
        get() = 3

    val allRequiredGranted: Boolean
        get() = requiredGrantedCount == requiredTotalCount
}
