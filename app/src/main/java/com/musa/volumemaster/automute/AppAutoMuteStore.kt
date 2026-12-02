package com.musa.volumemaster.automute

import android.content.Context

class AppAutoMuteStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): AppAutoMuteConfig {
        val rawPackages = prefs.getStringSet(KEY_PACKAGES, emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            ?: emptySet()

        val exitPercent = prefs.getInt(
            KEY_EXIT_MEDIA_PERCENT,
            AppAutoMuteConfig.DEFAULT_EXIT_MEDIA_PERCENT
        ).coerceIn(
            AppAutoMuteConfig.MIN_EXIT_MEDIA_PERCENT,
            AppAutoMuteConfig.MAX_EXIT_MEDIA_PERCENT
        )

        return AppAutoMuteConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            foregroundKeepAlive = prefs.getBoolean(KEY_FOREGROUND_KEEP_ALIVE, false),
            exitMediaPercent = exitPercent,
            selectedPackages = rawPackages
        )
    }

    fun saveConfig(config: AppAutoMuteConfig) {
        prefs.edit().apply {
            putBoolean(KEY_ENABLED, config.enabled)
            putBoolean(KEY_FOREGROUND_KEEP_ALIVE, config.foregroundKeepAlive)
            putInt(KEY_EXIT_MEDIA_PERCENT, config.safeExitMediaPercent)
            putStringSet(KEY_PACKAGES, config.selectedPackages.toSet())
            apply()
        }
    }

    companion object {
        const val PREFS_NAME = "volume_master_prefs"
        const val KEY_ENABLED = "app_auto_mute_enabled"
        const val KEY_FOREGROUND_KEEP_ALIVE = "app_auto_mute_fg_keep_alive"
        const val KEY_EXIT_MEDIA_PERCENT = "app_auto_mute_exit_media_percent"
        const val KEY_PACKAGES = "app_auto_mute_packages"
    }
}
