package com.dimo.dailyrecord

import android.content.Context

/**
 * 할 일 알림을 언제 띄울지 정하는 한 곳.
 * 매시 알람과 앱 실행 두 경로에서 모두 부르므로, 시간별 기록 알림을 꺼둬도 할 일은 챙겨진다.
 */
object TodoNotifier {

    /**
     * 오늘 할 일 알림을 아직 안 띄웠다면 띄운다.
     * 목록은 매일 밤 새로 만들어지므로 아침에 처음 부를 때 그날치가 한 번 뜬다.
     * 사용자가 스와이프로 지운 날은 되살리지 않는다.
     * 파일을 읽는 작업이므로 IO 스레드에서 부를 것.
     */
    fun postIfNewDay(context: Context) {
        val prefs = AppPrefs(context)
        val day = JournalRepository.todayListId()
        if (prefs.todoNotifiedDay == day || prefs.todoDismissedDay == day) return

        val todos = JournalRepository.readTodos(context)
        if (todos.none { !it.done }) return // 없거나 이미 다 끝냄

        NotificationHelper.showTodoNotification(context, todos)
        prefs.todoNotifiedDay = day
        TodoWidgetProvider.refresh(context)
    }

    /** 알림이 이미 떠 있는 날일 때만 내용을 갱신한다(지운 알림을 되살리지 않는다). */
    fun refreshIfShowing(context: Context) {
        val prefs = AppPrefs(context)
        val day = JournalRepository.todayListId()
        TodoWidgetProvider.refresh(context)
        if (prefs.todoNotifiedDay != day || prefs.todoDismissedDay == day) return
        NotificationHelper.showTodoNotification(context, JournalRepository.readTodos(context))
    }
}
