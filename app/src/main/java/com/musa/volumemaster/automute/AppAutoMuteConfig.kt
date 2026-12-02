package com.musa.volumemaster.automute

data class AppAutoMuteConfig(
    val enabled: Boolean = false,
    val exitMediaPercent: Int = MIN_EXIT_MEDIA_PERCENT,
    val selectedPackages: Set<String> = emptySet()
) {
    val safeExitMediaPercent: Int
        get() = exitMediaPercent.coerceIn(MIN_EXIT_MEDIA_PERCENT, MAX_EXIT_MEDIA_PERCENT)

    companion object {
        const val MIN_EXIT_MEDIA_PERCENT = 80
        const val MAX_EXIT_MEDIA_PERCENT = 100
    }
}
