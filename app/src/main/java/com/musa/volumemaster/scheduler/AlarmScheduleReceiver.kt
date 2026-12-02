package com.musa.volumemaster.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        when (intent?.action) {
            AlarmScheduleManager.ACTION_ALARM_BOOST_START -> {
                AlarmScheduleManager.handleStartTrigger(appContext)
            }
            AlarmScheduleManager.ACTION_ALARM_BOOST_END -> {
                AlarmScheduleManager.handleEndTrigger(appContext)
            }
        }
    }
}
