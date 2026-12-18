package com.musa.volumemaster.scheduler

import com.musa.volumemaster.data.LocalizedStrings
import java.util.Calendar
import java.util.Locale

data class ScheduleDayOption(
    val dayOfWeek: Int,
    val shortLabel: String
) {
    fun localizedShortLabel(strings: LocalizedStrings): String {
        return strings.dayShortLabel(dayOfWeek).ifBlank { shortLabel }
    }
}

data class AlarmScheduleConfig(
    val enabled: Boolean = false,
    val startHour: Int = 17,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 0,
    val selectedDays: Set<Int> = ALL_DAYS
) {
    val startTotalMinutes: Int
        get() = startHour * 60 + startMinute

    val endTotalMinutes: Int
        get() = endHour * 60 + endMinute

    val isOvernight: Boolean
        get() = endTotalMinutes < startTotalMinutes

    val isValidRange: Boolean
        get() = startTotalMinutes != endTotalMinutes && selectedDays.isNotEmpty()

    val startTimeFormatted: String
        get() = formatTime(startHour, startMinute)

    val endTimeFormatted: String
        get() = formatTime(endHour, endMinute)

    val daysSummary: String
        get() = when {
            selectedDays.size == ALL_DAYS.size -> "Setiap hari"
            selectedDays == WEEKDAYS -> "Isn – Jum"
            selectedDays == WEEKENDS -> "Sab – Aha"
            else -> ORDERED_DAYS
                .filter { it.dayOfWeek in selectedDays }
                .joinToString(", ") { it.shortLabel }
        }

    fun localizedDaysSummary(strings: LocalizedStrings): String = when {
        selectedDays.size == ALL_DAYS.size -> strings.daysEveryDay
        selectedDays == WEEKDAYS -> strings.daysWeekdays
        selectedDays == WEEKENDS -> strings.daysWeekends
        else -> ORDERED_DAYS
            .filter { it.dayOfWeek in selectedDays }
            .joinToString(", ") { it.localizedShortLabel(strings) }
    }

    companion object {
        val ORDERED_DAYS: List<ScheduleDayOption> = listOf(
            ScheduleDayOption(Calendar.MONDAY, "Isn"),
            ScheduleDayOption(Calendar.TUESDAY, "Sel"),
            ScheduleDayOption(Calendar.WEDNESDAY, "Rab"),
            ScheduleDayOption(Calendar.THURSDAY, "Kha"),
            ScheduleDayOption(Calendar.FRIDAY, "Jum"),
            ScheduleDayOption(Calendar.SATURDAY, "Sab"),
            ScheduleDayOption(Calendar.SUNDAY, "Aha")
        )

        val ALL_DAYS: Set<Int> = ORDERED_DAYS.map { it.dayOfWeek }.toSet()

        val WEEKDAYS: Set<Int> = setOf(
            Calendar.MONDAY,
            Calendar.TUESDAY,
            Calendar.WEDNESDAY,
            Calendar.THURSDAY,
            Calendar.FRIDAY
        )

        val WEEKENDS: Set<Int> = setOf(
            Calendar.SATURDAY,
            Calendar.SUNDAY
        )

        fun formatTime(hour: Int, minute: Int): String {
            return String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        }
    }
}
