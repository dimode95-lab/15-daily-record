package com.dimo.dailyrecord

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 오늘 할 일 위젯. 홈 화면에 놓을 수 있고, 잠금화면 위젯을 지원하는 런처/모듈
 * (Good Lock LockStar 등)에서도 같은 위젯을 쓸 수 있다.
 * 줄을 누르면 알림과 똑같이 체크가 토글된다.
 */
class TodoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        render(context, manager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context)
    }

    private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        // 파일이 클라우드에 있어 느릴 수 있으므로 IO 스레드에서 읽는다
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val todos = JournalRepository.readTodos(context)
                val views = build(context, todos)
                ids.forEach { manager.updateAppWidget(it, views) }
            } finally {
                pending.finish()
            }
        }
    }

    private fun build(context: Context, todos: List<JournalRepository.Todo>): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_todo)
        val done = todos.count { it.done }

        views.setTextViewText(R.id.widget_title, "오늘 할 일")
        views.setTextViewText(R.id.widget_count, if (todos.isEmpty()) "" else "$done/${todos.size}")
        views.setOnClickPendingIntent(
            R.id.widget_title,
            PendingIntent.getActivity(
                context, 4000,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )

        views.removeAllViews(R.id.widget_rows)
        if (todos.isEmpty()) {
            views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
            views.setTextViewText(R.id.widget_empty, "오늘 챙길 일이 없어요")
            return views
        }
        views.setViewVisibility(R.id.widget_empty, View.GONE)

        // 안 끝낸 것부터 보여준다 — 위젯은 자리가 좁으니 지금 할 일이 위로 와야 한다
        todos.sortedBy { it.done }.take(MAX_ROWS).forEachIndexed { index, todo ->
            val row = RemoteViews(context.packageName, R.layout.widget_todo_row)
            row.setTextViewText(R.id.widget_row_box, if (todo.done) "☑" else "☐")
            row.setTextViewText(
                R.id.widget_row_text,
                if (todo.done) SpannableString(todo.text).apply {
                    setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else todo.text
            )
            row.setInt(R.id.widget_row_text, "setTextColor", if (todo.done) 0x80FFFFFF.toInt() else 0xFFFFFFFF.toInt())
            row.setOnClickPendingIntent(
                R.id.widget_row,
                PendingIntent.getBroadcast(
                    context, 4100 + index,
                    Intent(context, TodoReceiver::class.java).apply {
                        action = TodoReceiver.ACTION_TOGGLE
                        putExtra(TodoReceiver.EXTRA_TEXT, todo.text)
                        putExtra(TodoReceiver.EXTRA_DONE, !todo.done)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            views.addView(R.id.widget_rows, row)
        }
        return views
    }

    companion object {
        const val ACTION_REFRESH = "com.dimo.dailyrecord.REFRESH_WIDGET"
        private const val MAX_ROWS = 6

        /** 목록이 바뀐 뒤 위젯을 다시 그린다. 어느 스레드에서 불러도 된다. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, TodoWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                val todos = JournalRepository.readTodos(context)
                val views = TodoWidgetProvider().build(context, todos)
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}
