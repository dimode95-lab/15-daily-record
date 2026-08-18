package com.dimo.dailyrecord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 등록된 알람이 사라지거나 예정 시각이 틀어지는 상황에서 다시 등록한다.
 * - 재부팅: 알람이 모두 초기화됨
 * - 앱 업데이트: 패키지가 교체되면 시스템이 해당 앱 알람을 취소함
 * - 시간/시간대 변경: 절대 시각으로 잡아둔 다음 정각이 어긋남
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> AlarmScheduler.scheduleNext(context)
        }
    }
}
