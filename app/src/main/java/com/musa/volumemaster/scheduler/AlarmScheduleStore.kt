package com.musa.volumemaster.scheduler

import android.content.Context

class AlarmScheduleStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): AlarmScheduleConfig {
        val rawDays = prefs.getStringSet(KEY_DAYS, null)
        val parsedDays = rawDays
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in AlarmScheduleConfig.ALL_DAYS }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: AlarmScheduleConfig.ALL_DAYS

        return AlarmScheduleConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            startHour = prefs.getInt(KEY_START_HOUR, 17).coerceIn(0, 23),
            startMinute = prefs.getInt(KEY_START_MIN, 0).coerceIn(0, 59),
            endHour = prefs.getInt(KEY_END_HOUR, 7).coerceIn(0, 23),
            endMinute = prefs.getInt(KEY_END_MIN, 0).coerceIn(0, 59),
            selectedDays = parsedDays
        )
    }

    fun saveConfig(config: AlarmScheduleConfig) {
        val dayStrings = config.selectedDays.map { it.toString() }.toSet()
        prefs.edit().apply {
            putBoolean(KEY_ENABLED, config.enabled)
            putInt(KEY_START_HOUR, config.startHour.coerceIn(0, 23))
            putInt(KEY_START_MIN, config.startMinute.coerceIn(0, 59))
            putInt(KEY_END_HOUR, config.endHour.coerceIn(0, 23))
            putInt(KEY_END_MIN, config.endMinute.coerceIn(0, 59))
            putStringSet(KEY_DAYS, dayStrings)
            apply()
        }
    }

    fun isBoostActive(): Boolean = prefs.getBoolean(KEY_BOOST_ACTIVE, false)

    fun getPreviousAlarmVolume(): Int = prefs.getInt(KEY_PREV_VOLUME, -1)

    fun getLastTriggeredWindowStartMs(): Long = prefs.getLong(KEY_LAST_WINDOW_START_MS, 0L)

    fun markBoostStarted(previousVolume: Int, windowStartMs: Long, windowEndMs: Long) {
        prefs.edit().apply {
            putBoolean(KEY_BOOST_ACTIVE, true)
            if (previousVolume >= 0) {
                putInt(KEY_PREV_VOLUME, previousVolume)
            }
            putLong(KEY_LAST_WINDOW_START_MS, windowStartMs)
            putLong(KEY_ACTIVE_END_MS, windowEndMs)
            apply()
        }
    }

    fun clearBoostState() {
        prefs.edit().apply {
            putBoolean(KEY_BOOST_ACTIVE, false)
            putInt(KEY_PREV_VOLUME, -1)
            putLong(KEY_ACTIVE_END_MS, 0L)
            apply()
        }
    }

    companion object {
        private const val PREFS_NAME = "volume_master_prefs"
        private const val KEY_ENABLED = "alarm_sched_enabled"
        private const val KEY_START_HOUR = "alarm_sched_start_hour"
        private const val KEY_START_MIN = "alarm_sched_start_min"
        private const val KEY_END_HOUR = "alarm_sched_end_hour"
        private const val KEY_END_MIN = "alarm_sched_end_min"
        private const val KEY_DAYS = "alarm_sched_days"
        private const val KEY_BOOST_ACTIVE = "alarm_sched_boost_active"
        private const val KEY_PREV_VOLUME = "alarm_sched_prev_volume"
        private const val KEY_LAST_WINDOW_START_MS = "alarm_sched_last_window_start_ms"
        private const val KEY_ACTIVE_END_MS = "alarm_sched_active_end_ms"
    }
}
