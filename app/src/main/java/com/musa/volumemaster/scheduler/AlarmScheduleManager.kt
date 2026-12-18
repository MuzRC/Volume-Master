package com.musa.volumemaster.scheduler

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.musa.volumemaster.MainActivity
import com.musa.volumemaster.R
import com.musa.volumemaster.data.AppStrings
import com.musa.volumemaster.data.StreamCategory
import com.musa.volumemaster.data.VolumeRepository
import java.util.Calendar

object AlarmScheduleManager {

    const val ACTION_ALARM_BOOST_START = "com.musa.volumemaster.action.ALARM_BOOST_START"
    const val ACTION_ALARM_BOOST_END = "com.musa.volumemaster.action.ALARM_BOOST_END"

    private const val TAG = "AlarmScheduleManager"
    private const val REQ_CODE_START = 6101
    private const val REQ_CODE_END = 6102
    private const val CHANNEL_SCHEDULE = "volumemaster_alarm_schedule"
    private const val NOTIFICATION_ID_SCHEDULE = 4201

    private data class ActiveWindow(
        val startMillis: Long,
        val endMillis: Long
    )

    fun saveAndReschedule(
        context: Context,
        config: AlarmScheduleConfig,
        applyImmediatelyIfInsideWindow: Boolean
    ) {
        val store = AlarmScheduleStore(context)
        store.saveConfig(config)
        syncSchedule(context, applyImmediatelyIfInsideWindow = applyImmediatelyIfInsideWindow)
    }

    fun disableAndRestoreIfActive(context: Context): Boolean {
        val store = AlarmScheduleStore(context)
        val updated = store.loadConfig().copy(enabled = false)
        store.saveConfig(updated)
        cancelPendingAlarms(context)

        if (store.isBoostActive()) {
            restoreAlarmVolume(context, store, postNotification = false)
            return true
        }
        return false
    }

    fun syncSchedule(
        context: Context,
        applyImmediatelyIfInsideWindow: Boolean
    ) {
        val store = AlarmScheduleStore(context)
        val config = store.loadConfig()

        cancelPendingAlarms(context)

        if (!config.enabled || !config.isValidRange) {
            return
        }

        val now = System.currentTimeMillis()
        val activeWindow = findCurrentActiveWindow(config, now)

        if (activeWindow != null) {
            val alreadyTriggeredThisWindow =
                store.isBoostActive() && store.getLastTriggeredWindowStartMs() == activeWindow.startMillis

            if (!alreadyTriggeredThisWindow &&
                (applyImmediatelyIfInsideWindow || store.getLastTriggeredWindowStartMs() != activeWindow.startMillis)
            ) {
                applyFullAlarmVolume(
                    context = context,
                    store = store,
                    config = config,
                    window = activeWindow,
                    postNotification = true
                )
            }

            // Jadualkan masa tamat untuk tetingkap aktif ini
            scheduleTrigger(context, ACTION_ALARM_BOOST_END, REQ_CODE_END, activeWindow.endMillis)
        } else {
            // Jika sebelum ini sedang aktif tetapi kini sudah di luar tetingkap (cth. selepas telefon mati), pulihkan sekarang
            if (store.isBoostActive()) {
                restoreAlarmVolume(context, store, postNotification = true)
            }
        }

        // Sentiasa jadualkan masa mula seterusnya
        val nextStart = findNextStartMillis(config, now)
        if (nextStart != null) {
            scheduleTrigger(context, ACTION_ALARM_BOOST_START, REQ_CODE_START, nextStart)
        }
    }

    fun handleStartTrigger(context: Context) {
        val store = AlarmScheduleStore(context)
        val config = store.loadConfig()
        if (!config.enabled || !config.isValidRange) {
            cancelPendingAlarms(context)
            return
        }

        val now = System.currentTimeMillis()
        val activeWindow = findCurrentActiveWindow(config, now)

        if (activeWindow != null) {
            applyFullAlarmVolume(
                context = context,
                store = store,
                config = config,
                window = activeWindow,
                postNotification = true
            )
            scheduleTrigger(context, ACTION_ALARM_BOOST_END, REQ_CODE_END, activeWindow.endMillis)
        }

        // Jadualkan masa mula untuk hari aktif seterusnya
        val nextStart = findNextStartMillis(config, now + 60_000L)
        if (nextStart != null) {
            scheduleTrigger(context, ACTION_ALARM_BOOST_START, REQ_CODE_START, nextStart)
        }
    }

    fun handleEndTrigger(context: Context) {
        val store = AlarmScheduleStore(context)
        val config = store.loadConfig()

        if (store.isBoostActive()) {
            restoreAlarmVolume(context, store, postNotification = true)
        }

        if (config.enabled && config.isValidRange) {
            val nextStart = findNextStartMillis(config, System.currentTimeMillis())
            if (nextStart != null) {
                scheduleTrigger(context, ACTION_ALARM_BOOST_START, REQ_CODE_START, nextStart)
            }
        }
    }

    fun refreshNotificationChannelLanguage(context: Context) {
        ensureNotificationChannel(context)
    }

    private fun applyFullAlarmVolume(
        context: Context,
        store: AlarmScheduleStore,
        config: AlarmScheduleConfig,
        window: ActiveWindow,
        postNotification: Boolean
    ) {
        val repo = VolumeRepository(context)
        val beforeState = repo.getStreamVolumeState(StreamCategory.ALARM)
        val volumeToRemember = if (store.isBoostActive() && store.getPreviousAlarmVolume() >= 0) {
            store.getPreviousAlarmVolume()
        } else {
            beforeState.currentVolume
        }

        val success = repo.setStreamPercentage(StreamCategory.ALARM, 100)
        if (success) {
            store.markBoostStarted(
                previousVolume = volumeToRemember,
                windowStartMs = window.startMillis,
                windowEndMs = window.endMillis
            )
            if (postNotification) {
                val strings = AppStrings.fromContext(context)
                val origPercent = computePercent(volumeToRemember, beforeState.minVolume, beforeState.maxVolume)
                postScheduleNotification(
                    context = context,
                    title = strings.notifAlarmBoostTitle,
                    message = strings.notifAlarmBoostBody(origPercent, config.endTimeFormatted)
                )
            }
        } else {
            Log.w(TAG, "Gagal menetapkan kelantangan penggera ke 100%.")
        }
    }

    private fun restoreAlarmVolume(
        context: Context,
        store: AlarmScheduleStore,
        postNotification: Boolean
    ) {
        val repo = VolumeRepository(context)
        val currentState = repo.getStreamVolumeState(StreamCategory.ALARM)
        val savedVolume = store.getPreviousAlarmVolume()

        val restoredPercent = if (savedVolume >= 0) {
            repo.setStreamVolume(StreamCategory.ALARM.streamType, savedVolume)
            computePercent(savedVolume, currentState.minVolume, currentState.maxVolume)
        } else {
            currentState.percentage
        }

        store.clearBoostState()

        if (postNotification && savedVolume >= 0) {
            val strings = AppStrings.fromContext(context)
            postScheduleNotification(
                context = context,
                title = strings.notifAlarmRestoredTitle(restoredPercent),
                message = strings.notifAlarmRestoredBody(restoredPercent)
            )
        }
    }

    private fun computePercent(volume: Int, minVolume: Int, maxVolume: Int): Int {
        if (maxVolume <= minVolume) return 0
        val clamped = volume.coerceIn(minVolume, maxVolume)
        return (((clamped - minVolume).toFloat() / (maxVolume - minVolume).toFloat()) * 100f).toInt()
    }

    private fun scheduleTrigger(
        context: Context,
        action: String,
        requestCode: Int,
        triggerAtMillis: Long
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, action, requestCode)
        try {
            // setAndAllowWhileIdle: kekal aktif walau mod Doze tanpa memerlukan izin Exact Alarm
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menjadualkan $action", e)
        }
    }

    private fun cancelPendingAlarms(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        alarmManager.cancel(buildPendingIntent(context, ACTION_ALARM_BOOST_START, REQ_CODE_START))
        alarmManager.cancel(buildPendingIntent(context, ACTION_ALARM_BOOST_END, REQ_CODE_END))
    }

    private fun buildPendingIntent(
        context: Context,
        action: String,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AlarmScheduleReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun findCurrentActiveWindow(
        config: AlarmScheduleConfig,
        nowMillis: Long
    ): ActiveWindow? {
        if (!config.isValidRange) return null

        val todayStart = calendarAt(nowMillis, 0, config.startHour, config.startMinute)
        val todayDow = todayStart.get(Calendar.DAY_OF_WEEK)

        return if (!config.isOvernight) {
            val todayEnd = calendarAt(nowMillis, 0, config.endHour, config.endMinute)
            if (todayDow in config.selectedDays &&
                nowMillis >= todayStart.timeInMillis &&
                nowMillis < todayEnd.timeInMillis
            ) {
                ActiveWindow(todayStart.timeInMillis, todayEnd.timeInMillis)
            } else {
                null
            }
        } else {
            if (todayDow in config.selectedDays && nowMillis >= todayStart.timeInMillis) {
                val tomorrowEnd = calendarAt(nowMillis, 1, config.endHour, config.endMinute)
                ActiveWindow(todayStart.timeInMillis, tomorrowEnd.timeInMillis)
            } else {
                val yesterdayStart = calendarAt(nowMillis, -1, config.startHour, config.startMinute)
                val yesterdayDow = yesterdayStart.get(Calendar.DAY_OF_WEEK)
                val todayEnd = calendarAt(nowMillis, 0, config.endHour, config.endMinute)
                if (yesterdayDow in config.selectedDays && nowMillis < todayEnd.timeInMillis) {
                    ActiveWindow(yesterdayStart.timeInMillis, todayEnd.timeInMillis)
                } else {
                    null
                }
            }
        }
    }

    private fun findNextStartMillis(
        config: AlarmScheduleConfig,
        afterMillis: Long
    ): Long? {
        if (!config.isValidRange) return null

        for (dayOffset in 0..7) {
            val candidate = calendarAt(afterMillis, dayOffset, config.startHour, config.startMinute)
            val dow = candidate.get(Calendar.DAY_OF_WEEK)
            if (dow in config.selectedDays && candidate.timeInMillis > afterMillis) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    private fun calendarAt(
        baseMillis: Long,
        dayOffset: Int,
        hour: Int,
        minute: Int
    ): Calendar {
        return Calendar.getInstance().apply {
            timeInMillis = baseMillis
            if (dayOffset != 0) {
                add(Calendar.DAY_OF_YEAR, dayOffset)
            }
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val strings = AppStrings.fromContext(context)
            val channel = NotificationChannel(
                CHANNEL_SCHEDULE,
                strings.notifScheduleChannelName,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = strings.notifScheduleChannelDesc
            }
            manager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    private fun postScheduleNotification(
        context: Context,
        title: String,
        message: String
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureNotificationChannel(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_SETTINGS_TAB, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_SCHEDULE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SCHEDULE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        manager.notify(NOTIFICATION_ID_SCHEDULE, notification)
    }
}
