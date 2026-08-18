package com.dimo.dailyrecord

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * setRepeating은 부정확하므로 1회성 정확 알람을 체인으로 등록한다.
 * (알람이 울릴 때마다 AlarmReceiver가 다음 알람을 다시 등록)
 */
object AlarmScheduler {
    private const val REQUEST_CODE = 100

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    /** 다음 알림 시각: [startHour, endHour] 범위 내에서 now 이후의 가장 가까운 정각. */
    fun nextTriggerTime(
        now: LocalDateTime,
        startHour: Int,
        endHour: Int,
        skipWeekend: Boolean = false
    ): LocalDateTime {
        val nextHour = now.withMinute(0).withSecond(0).withNano(0).plusHours(1)
        var trigger = when {
            nextHour.hour < startHour -> nextHour.withHour(startHour)
            nextHour.hour > endHour -> nextHour.plusDays(1).withHour(startHour)
            else -> nextHour
        }
        if (skipWeekend) {
            while (trigger.dayOfWeek == DayOfWeek.SATURDAY || trigger.dayOfWeek == DayOfWeek.SUNDAY) {
                trigger = trigger.plusDays(1).withHour(startHour)
            }
        }
        return trigger
    }

    fun scheduleNext(context: Context) {
        val prefs = AppPrefs(context)
        if (!prefs.enabled) return

        val trigger = nextTriggerTime(LocalDateTime.now(), prefs.startHour, prefs.endHour, prefs.skipWeekend)
        val triggerMillis = trigger.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pendingIntent = alarmPendingIntent(context)

        if (canScheduleExact(context)) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pendingIntent)
        } else {
            // 정확한 알람 권한이 없으면 10분 윈도우로 근사
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerMillis, 10 * 60 * 1000L, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarmPendingIntent(context))
    }

    private fun alarmPendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, REQUEST_CODE,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}
