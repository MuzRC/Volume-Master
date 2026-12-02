package com.musa.volumemaster.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.musa.volumemaster.automute.AutoMuteKeepAliveService

class AlarmScheduleBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val appContext = context.applicationContext

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            AlarmScheduleManager.syncSchedule(
                context = appContext,
                applyImmediatelyIfInsideWindow = false
            )
        }

        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            AutoMuteKeepAliveService.sync(appContext)
        }
    }
}
