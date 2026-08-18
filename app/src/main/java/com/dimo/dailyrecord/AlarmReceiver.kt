package com.dimo.dailyrecord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = AppPrefs(context)
        if (!prefs.enabled) return

        val today = LocalDate.now().dayOfWeek
        val restingWeekend = prefs.skipWeekend &&
            (today == DayOfWeek.SATURDAY || today == DayOfWeek.SUNDAY)
        val hour = LocalTime.now().hour
        if (!restingWeekend && hour in prefs.startHour..prefs.endHour) {
            NotificationHelper.showHourlyNotification(context, hour)
        }
        AlarmScheduler.scheduleNext(context)

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 저장이 밀려 있던 기록을 매시 다시 시도
                if (JournalRepository.pendingCount(context) > 0) {
                    JournalRepository.flushPending(context)
                }
                TodoNotifier.postIfNewDay(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
