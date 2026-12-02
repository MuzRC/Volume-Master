package com.musa.volumemaster.automute

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import com.musa.volumemaster.data.StreamCategory
import com.musa.volumemaster.data.VolumeRepository

class AppAutoMuteService : AccessibilityService() {

    private lateinit var store: AppAutoMuteStore
    private lateinit var repository: VolumeRepository
    private lateinit var audioManager: AudioManager

    private var activeMutedPackage: String? = null
    private var cachedImePackages: Set<String> = emptySet()
    private var lastImeRefreshMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        val appContext = applicationContext
        store = AppAutoMuteStore(appContext)
        repository = VolumeRepository(appContext)
        audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        refreshImePackages(force = true)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return
        }

        val packageName = event.packageName?.toString()?.trim()
        if (packageName.isNullOrBlank()) return

        if (isIgnoredOverlayOrIme(packageName)) {
            return
        }

        val config = store.loadConfig()
        if (!config.enabled || config.selectedPackages.isEmpty()) {
            activeMutedPackage = null
            return
        }

        if (packageName in config.selectedPackages) {
            if (activeMutedPackage != packageName) {
                activeMutedPackage = packageName
                muteMediaVolume()
            }
        } else if (activeMutedPackage != null) {
            activeMutedPackage = null
            restoreMediaVolumeToMinimum(config.safeExitMediaPercent)
        }
    }

    override fun onInterrupt() {
        activeMutedPackage = null
    }

    override fun onDestroy() {
        activeMutedPackage = null
        super.onDestroy()
    }

    private fun muteMediaVolume() {
        try {
            repository.setStreamPercentage(StreamCategory.MEDIA, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyenyapkan saluran Media", e)
        }
    }

    private fun restoreMediaVolumeToMinimum(targetPercent: Int) {
        try {
            val currentState = repository.getStreamVolumeState(StreamCategory.MEDIA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && currentState.isMuted) {
                try {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                } catch (_: Exception) {
                    // Teruskan pelarasan terus melalui setStreamPercentage
                }
            }

            // Pastikan paras Media sekurang-kurangnya pada paras minimum yang ditetapkan (lalai 80%)
            val refreshedState = repository.getStreamVolumeState(StreamCategory.MEDIA)
            if (refreshedState.percentage < targetPercent) {
                repository.setStreamPercentage(StreamCategory.MEDIA, targetPercent)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memulihkan saluran Media ke $targetPercent%", e)
        }
    }

    private fun isIgnoredOverlayOrIme(packageName: String): Boolean {
        if (packageName in IGNORED_SYSTEM_PACKAGES) {
            return true
        }
        refreshImePackages(force = false)
        return packageName in cachedImePackages
    }

    private fun refreshImePackages(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastImeRefreshMs < IME_CACHE_TTL_MS) {
            return
        }
        lastImeRefreshMs = now
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            cachedImePackages = imm?.enabledInputMethodList
                ?.mapNotNull { it.packageName }
                ?.toSet()
                ?: emptySet()
        } catch (_: Exception) {
            // Kekalkan cache sedia ada jika gagal membaca senarai papan kekunci
        }
    }

    companion object {
        private const val TAG = "AppAutoMuteService"
        private const val IME_CACHE_TTL_MS = 60_000L

        private val IGNORED_SYSTEM_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.coloros.floatassistant",
            "com.oplus.exsystemservice",
            "com.oplus.uxdesign"
        )
    }
}
