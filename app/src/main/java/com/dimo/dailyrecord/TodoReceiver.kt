package com.dimo.dailyrecord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 할 일 체크를 받는 곳. 알림 줄과 위젯 줄이 같은 경로를 쓴다.
 * - 줄 탭: 그 항목의 체크를 목표 상태로 맞추고 알림과 위젯을 다시 그린다.
 *   잠금화면에서 눌렀다면 시스템이 잠금해제를 요구한 뒤 여기로 들어온다.
 * - 알림 스와이프: 그날은 다시 띄우지 않도록 기록해 둔다.
 */
class TodoReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_TOGGLE = "com.dimo.dailyrecord.TOGGLE_TODO"
        const val ACTION_DISMISS = "com.dimo.dailyrecord.DISMISS_TODO"
        const val EXTRA_DAY = "extra_day"
        const val EXTRA_TEXT = "extra_text"
        const val EXTRA_DONE = "extra_done"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_DISMISS -> {
                AppPrefs(context).todoDismissedDay =
                    intent.getStringExtra(EXTRA_DAY) ?: JournalRepository.todayListId()
            }

            ACTION_TOGGLE -> {
                val text = intent.getStringExtra(EXTRA_TEXT) ?: return
                val done = intent.getBooleanExtra(EXTRA_DONE, true)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        JournalRepository.setTodoDone(context, text, done)
                        // 성공이든 실패든 파일의 현재 상태를 알림과 위젯에 다시 반영한다
                        val todos = JournalRepository.readTodos(context)
                        NotificationHelper.showTodoNotification(context, todos)
                        TodoWidgetProvider.refresh(context)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
