package com.musa.volumemaster.automute

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.musa.volumemaster.data.StreamCategory
import com.musa.volumemaster.data.VolumeRepository

class AppAutoMuteService : AccessibilityService() {

    private lateinit var store: AppAutoMuteStore
    private lateinit var repository: VolumeRepository
    private lateinit var audioManager: AudioManager
    private lateinit var prefs: SharedPreferences

    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingExitRunnable: Runnable? = null

    private var activeMutedPackage: String? = null
        set(value) {
            field = value
            AppAutoMuteRuntimeState.setActiveMutedPackage(value)
        }

    private var isReceiversRegistered: Boolean = false

    private var cachedImePackages: Set<String> = emptySet()
    private var cachedLauncherPackages: Set<String> = emptySet()
    private var cachedLaunchableAppPackages: Set<String> = emptySet()
    private var lastPackageCacheRefreshMs: Long = 0L

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_VOLUME_CHANGED -> {
                    val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                    if (streamType != AudioManager.STREAM_MUSIC) return
                    if (activeMutedPackage == null) return

                    val config = store.loadConfig()
                    if (!config.enabled || activeMutedPackage !in config.selectedPackages) {
                        return
                    }

                    // Paksa kekalkan Media pada 0% walaupun butang volume fizikal ditekan
                    enforceZeroMediaIfNeeded()
                }

                Intent.ACTION_SCREEN_ON -> {
                    // Semak sekali sahaja apabila skrin dihidupkan (tiada aktiviti masa skrin padam)
                    evaluateCurrentScreen(fallbackEventPkg = null)
                }
            }
        }
    }

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key != AppAutoMuteStore.KEY_ENABLED &&
            key != AppAutoMuteStore.KEY_PACKAGES &&
            key != AppAutoMuteStore.KEY_EXIT_MEDIA_PERCENT &&
            key != AppAutoMuteStore.KEY_FOREGROUND_KEEP_ALIVE
        ) {
            return@OnSharedPreferenceChangeListener
        }

        val config = store.loadConfig()
        val currentlyMutedPkg = activeMutedPackage

        if (key == AppAutoMuteStore.KEY_ENABLED ||
            key == AppAutoMuteStore.KEY_FOREGROUND_KEEP_ALIVE ||
            key == AppAutoMuteStore.KEY_PACKAGES
        ) {
            AutoMuteKeepAliveService.sync(applicationContext)
        }

        if (!config.enabled || (currentlyMutedPkg != null && currentlyMutedPkg !in config.selectedPackages)) {
            cancelPendingExit()
            if (currentlyMutedPkg != null) {
                activeMutedPackage = null
                restoreMediaVolumeToMinimum(config.safeExitMediaPercent)
            }
        } else if (config.enabled && currentlyMutedPkg == null) {
            val visibleSelected = findVisibleSelectedPackage(config.selectedPackages)
            if (visibleSelected != null) {
                activeMutedPackage = visibleSelected
                enforceZeroMediaIfNeeded()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val appContext = applicationContext
        store = AppAutoMuteStore(appContext)
        repository = VolumeRepository(appContext)
        audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = appContext.getSharedPreferences(AppAutoMuteStore.PREFS_NAME, Context.MODE_PRIVATE)

        refreshPackageCaches(force = true)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        registerSystemReceivers()

        AppAutoMuteRuntimeState.setAccessibilityConnected(true)
        AutoMuteKeepAliveService.sync(appContext)
        evaluateCurrentScreen(fallbackEventPkg = null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val eventType = event.eventType
        if (eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        val eventPkg = if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            event.packageName?.toString()?.trim()
        } else {
            null
        }

        evaluateCurrentScreen(fallbackEventPkg = eventPkg)
    }

    private fun evaluateCurrentScreen(fallbackEventPkg: String?) {
        if (!::store.isInitialized) return

        val config = store.loadConfig()
        if (!config.enabled || config.selectedPackages.isEmpty()) {
            cancelPendingExit()
            activeMutedPackage = null
            return
        }

        // 1. Semak tetingkap aplikasi sebenar + rootInActiveWindow (elak terlepas buka dari Recents)
        val visibleSelected = findVisibleSelectedPackage(config.selectedPackages)
        if (visibleSelected != null) {
            cancelPendingExit()
            if (activeMutedPackage != visibleSelected) {
                activeMutedPackage = visibleSelected
            }
            enforceZeroMediaIfNeeded()
            return
        }

        // 2. Semak nama pakej terus daripada event TYPE_WINDOW_STATE_CHANGED
        if (!fallbackEventPkg.isNullOrBlank() && fallbackEventPkg in config.selectedPackages) {
            cancelPendingExit()
            if (activeMutedPackage != fallbackEventPkg) {
                activeMutedPackage = fallbackEventPkg
            }
            enforceZeroMediaIfNeeded()
            return
        }

        // Jika belum berada dalam mana-mana app bertanda, tidak perlu pulihkan
        if (activeMutedPackage == null) return

        // 3. Tentukan pakej aplikasi aktif sebenar (abaikan overlay / papan kekunci / panel volume)
        val activeAppPkg = resolveActiveApplicationPackage(
            fallbackEventPkg = fallbackEventPkg,
            config = config
        ) ?: return

        if (activeAppPkg in config.selectedPackages) {
            cancelPendingExit()
            activeMutedPackage = activeAppPkg
            enforceZeroMediaIfNeeded()
            return
        }

        // 4. Sahkan keluar dengan lengah (debounce) untuk elak lompatan palsu semasa peralihan skrin
        scheduleExitRestore(config.safeExitMediaPercent)
    }

    override fun onInterrupt() {
        cancelPendingExit()
        activeMutedPackage = null
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanupRuntime()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanupRuntime()
        super.onDestroy()
    }

    private fun cleanupRuntime() {
        cancelPendingExit()
        unregisterSystemReceivers()
        if (::prefs.isInitialized) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        }
        activeMutedPackage = null
        AppAutoMuteRuntimeState.setAccessibilityConnected(false)
    }

    private fun scheduleExitRestore(targetPercent: Int) {
        cancelPendingExit()
        val runnable = Runnable {
            pendingExitRunnable = null
            val latestConfig = store.loadConfig()
            if (!latestConfig.enabled || latestConfig.selectedPackages.isEmpty()) {
                activeMutedPackage = null
                return@Runnable
            }

            // Sahkan semula tetingkap aplikasi di skrin sebelum pulihkan volume
            val stillVisibleSelected = findVisibleSelectedPackage(latestConfig.selectedPackages)
            if (stillVisibleSelected != null) {
                activeMutedPackage = stillVisibleSelected
                enforceZeroMediaIfNeeded()
                return@Runnable
            }

            if (activeMutedPackage != null) {
                activeMutedPackage = null
                restoreMediaVolumeToMinimum(latestConfig.safeExitMediaPercent.coerceAtLeast(targetPercent))
            }
        }
        pendingExitRunnable = runnable
        mainHandler.postDelayed(runnable, EXIT_CONFIRM_DELAY_MS)
    }

    private fun cancelPendingExit() {
        pendingExitRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingExitRunnable = null
    }

    private fun findVisibleSelectedPackage(selectedPackages: Set<String>): String? {
        // Semak rootInActiveWindow dahulu (sangat pantas & tepat apabila balik daripada Recents)
        val rootPkg = try {
            rootInActiveWindow?.packageName?.toString()?.trim()
        } catch (_: Exception) {
            null
        }
        if (!rootPkg.isNullOrBlank() && rootPkg in selectedPackages) {
            return rootPkg
        }

        val currentWindows = try {
            windows
        } catch (_: Exception) {
            return null
        } ?: return null

        var matchedFocused: String? = null
        var matchedAny: String? = null

        for (window in currentWindows) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val pkg = try {
                window.root?.packageName?.toString()?.trim()
            } catch (_: Exception) {
                null
            }
            if (pkg.isNullOrBlank() || pkg !in selectedPackages) continue

            if (window.isFocused || window.isActive) {
                matchedFocused = pkg
                break
            }
            if (matchedAny == null) {
                matchedAny = pkg
            }
        }
        return matchedFocused ?: matchedAny
    }

    private fun resolveActiveApplicationPackage(
        fallbackEventPkg: String?,
        config: AppAutoMuteConfig
    ): String? {
        val rootPkg = try {
            rootInActiveWindow?.packageName?.toString()?.trim()
        } catch (_: Exception) {
            null
        }
        if (!rootPkg.isNullOrBlank() && !isIgnoredOverlayOrIme(rootPkg, config.selectedPackages)) {
            return rootPkg
        }

        val currentWindows = try {
            windows
        } catch (_: Exception) {
            null
        }

        if (!currentWindows.isNullOrEmpty()) {
            val topAppWindow = currentWindows
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .sortedWith(
                    compareByDescending<AccessibilityWindowInfo> { it.isFocused }
                        .thenByDescending { it.isActive }
                        .thenByDescending { it.layer }
                )

            for (window in topAppWindow) {
                val pkg = try {
                    window.root?.packageName?.toString()?.trim()
                } catch (_: Exception) {
                    null
                }
                if (pkg.isNullOrBlank()) continue
                if (!isIgnoredOverlayOrIme(pkg, config.selectedPackages)) {
                    return pkg
                }
            }
        }

        if (!fallbackEventPkg.isNullOrBlank() &&
            !isIgnoredOverlayOrIme(fallbackEventPkg, config.selectedPackages)
        ) {
            return fallbackEventPkg
        }

        return null
    }

    private fun enforceZeroMediaIfNeeded() {
        val currentMedia = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (currentMedia > 0) {
            muteMediaVolume()
        }
    }

    private fun muteMediaVolume() {
        try {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyenyapkan saluran Media", e)
        }
    }

    private fun restoreMediaVolumeToMinimum(targetPercent: Int) {
        try {
            val clampedTarget = targetPercent.coerceIn(0, 100)
            if (clampedTarget <= 0) return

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

            val refreshedState = repository.getStreamVolumeState(StreamCategory.MEDIA)
            if (refreshedState.percentage < clampedTarget) {
                repository.setStreamPercentage(StreamCategory.MEDIA, clampedTarget)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memulihkan saluran Media ke $targetPercent%", e)
        }
    }

    private fun isIgnoredOverlayOrIme(packageName: String, selectedPackages: Set<String>): Boolean {
        if (packageName in selectedPackages) return false
        if (packageName == applicationContext.packageName) return false

        refreshPackageCaches(force = false)

        // Skrin utama (Launcher) menandakan pengguna benar-benar keluar app
        if (packageName in cachedLauncherPackages) return false

        if (packageName in ALWAYS_IGNORED_OVERLAY_PACKAGES) return true
        if (packageName in cachedImePackages) return true

        // Abaikan pakej servis/overlay OEM (Realme UI / ColorOS / Oplus / HeyTap) yang bukan app pelancar biasa
        if (IGNORED_OVERLAY_PREFIXES.any { packageName.startsWith(it) } &&
            packageName !in cachedLaunchableAppPackages
        ) {
            return true
        }

        return false
    }

    private fun refreshPackageCaches(force: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastPackageCacheRefreshMs < CACHE_TTL_MS) {
            return
        }
        lastPackageCacheRefreshMs = now

        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            cachedImePackages = imm?.enabledInputMethodList
                ?.mapNotNull { it.packageName }
                ?.toSet()
                ?: emptySet()
        } catch (_: Exception) {
            // Kekalkan cache sedia ada jika gagal membaca papan kekunci
        }

        try {
            val pm = packageManager
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val homeInfos = queryActivitiesCompat(pm, homeIntent)
            cachedLauncherPackages = homeInfos
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()

            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val appInfos = queryActivitiesCompat(pm, launcherIntent)
            cachedLaunchableAppPackages = appInfos
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        } catch (_: Exception) {
            // Kekalkan cache sedia ada jika gagal membaca senarai pakej
        }
    }

    private fun queryActivitiesCompat(pm: PackageManager, intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

    private fun registerSystemReceivers() {
        if (isReceiversRegistered) return
        try {
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(
                this,
                systemEventReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            isReceiversRegistered = true
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mendaftar pemantau sistem", e)
        }
    }

    private fun unregisterSystemReceivers() {
        if (!isReceiversRegistered) return
        try {
            unregisterReceiver(systemEventReceiver)
        } catch (_: IllegalArgumentException) {
            // Abaikan jika sudah dinyahdaftar
        }
        isReceiversRegistered = false
    }

    companion object {
        private const val TAG = "AppAutoMuteService"
        private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXIT_CONFIRM_DELAY_MS = 650L
        private const val CACHE_TTL_MS = 60_000L

        private val ALWAYS_IGNORED_OVERLAY_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.google.android.as",
            "com.coloros.floatassistant",
            "com.coloros.smartsidebar",
            "com.coloros.gamespace",
            "com.oplus.smartsidebar",
            "com.oplus.games",
            "com.oplus.exsystemservice",
            "com.oplus.uxdesign",
            "com.oplus.uiengine",
            "com.oplus.screenshot",
            "com.oplus.gesture"
        )

        private val IGNORED_OVERLAY_PREFIXES = listOf(
            "com.oplus.",
            "com.coloros.",
            "com.heytap.",
            "com.realme.",
            "com.android.systemui."
        )
    }
}
