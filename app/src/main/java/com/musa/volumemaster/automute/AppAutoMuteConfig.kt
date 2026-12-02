package com.musa.volumemaster.automute

data class AppAutoMuteConfig(
    val enabled: Boolean = false,
    val foregroundKeepAlive: Boolean = false,
    val exitMediaPercent: Int = DEFAULT_EXIT_MEDIA_PERCENT,
    val selectedPackages: Set<String> = emptySet()
) {
    val safeExitMediaPercent: Int
        get() = exitMediaPercent.coerceIn(MIN_EXIT_MEDIA_PERCENT, MAX_EXIT_MEDIA_PERCENT)

    companion object {
        const val MIN_EXIT_MEDIA_PERCENT = 0
        const val MAX_EXIT_MEDIA_PERCENT = 100
        const val DEFAULT_EXIT_MEDIA_PERCENT = 80
    }
}
