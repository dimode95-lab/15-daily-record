package com.dimo.dailyrecord

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StrikethroughSpan
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput

object NotificationHelper {
    const val CHANNEL_ID = "hourly_record"
    const val TODO_CHANNEL_ID = "weekly_todo"
    const val KEY_TEXT_REPLY = "key_text_reply"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val TODO_NOTIFICATION_ID = 3000

    /** 알림에 한 번에 보여줄 최대 항목 수 — 알림 확장 높이 한계. */
    private const val TODO_MAX_ROWS = 8

    fun notificationIdFor(hour: Int) = 1000 + hour

    fun createChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "시간별 기록 알림",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "매시 정각 기록 입력 알림" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                TODO_CHANNEL_ID,
                "주간 할 일",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "금요일마다 한 주 기록에서 뽑은 할 일 체크리스트"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    /**
     * 주간 할 일 체크리스트 알림. 각 줄을 누르면 체크가 토글되고 삭선으로 바뀐다.
     * 재발행 시 소리·진동 없이 내용만 갱신된다(setOnlyAlertOnce).
     */
    fun showTodoNotification(context: Context, todos: List<JournalRepository.Todo>) {
        val day = JournalRepository.todayListId()
        createChannel(context)
        // 빈 목록이면 아무것도 하지 않는다. 일시적인 읽기 실패와 "정말 비어 있음"을 구분할 수 없어서
        // 여기서 알림을 지우면 네트워크가 잠깐 끊긴 것만으로 그 주 체크리스트가 사라져버린다.
        if (todos.isEmpty()) return
        val doneCount = todos.count { it.done }

        val expanded = RemoteViews(context.packageName, R.layout.notification_todo)
        expanded.removeAllViews(R.id.todo_container)
        todos.take(TODO_MAX_ROWS).forEachIndexed { index, todo ->
            val row = RemoteViews(context.packageName, R.layout.notification_todo_row)
            row.setTextViewText(R.id.todo_box, if (todo.done) "☑" else "☐")
            row.setTextViewText(
                R.id.todo_text,
                if (todo.done) SpannableString(todo.text).apply {
                    setSpan(StrikethroughSpan(), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                } else todo.text
            )
            // 위치가 아니라 문구와 목표 상태를 실어 보낸다 —
            // 알림이 떠 있는 동안 옵시디언에서 항목이 바뀌어도 엉뚱한 줄이 체크되지 않는다
            val toggleIntent = Intent(context, TodoReceiver::class.java).apply {
                action = TodoReceiver.ACTION_TOGGLE
                putExtra(TodoReceiver.EXTRA_TEXT, todo.text)
                putExtra(TodoReceiver.EXTRA_DONE, !todo.done)
            }
            row.setOnClickPendingIntent(
                R.id.todo_row,
                PendingIntent.getBroadcast(
                    context, 3100 + index, toggleIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            expanded.addView(R.id.todo_container, row)
        }
        if (todos.size > TODO_MAX_ROWS) {
            val more = RemoteViews(context.packageName, R.layout.notification_todo_row)
            more.setTextViewText(R.id.todo_box, "…")
            more.setTextViewText(R.id.todo_text, "외 ${todos.size - TODO_MAX_ROWS}개 — 앱에서 보기")
            expanded.addView(R.id.todo_container, more)
        }

        val openApp = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextUp = todos.firstOrNull { !it.done }

        val notification = NotificationCompat.Builder(context, TODO_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle("오늘 할 일 $doneCount/${todos.size}")
            .setContentText(nextUp?.text ?: "다 했어요 🎉")
            .setCustomBigContentView(expanded)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(openApp)
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    context, 3099,
                    Intent(context, TodoReceiver::class.java).apply {
                        action = TodoReceiver.ACTION_DISMISS
                        putExtra(TodoReceiver.EXTRA_DAY, day)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setAutoCancel(false)
            .build()

        notifySafe(context, TODO_NOTIFICATION_ID, notification)
    }

    /** RemoteInput(직접 답장) + 스킵 버튼이 달린 시간별 알림 표시. */
    fun showHourlyNotification(context: Context, hour: Int) {
        createChannel(context)
        val notificationId = notificationIdFor(hour)

        val mutableFlag = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0

        val remoteInput = RemoteInput.Builder(KEY_TEXT_REPLY)
            .setLabel("한 줄 적기…")
            .build()

        val replyIntent = Intent(context, ReplyReceiver::class.java).apply {
            action = ReplyReceiver.ACTION_REPLY
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val replyPendingIntent = PendingIntent.getBroadcast(
            context, notificationId,
            replyIntent, PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag
        )
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_edit, "기록", replyPendingIntent
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
            .build()

        val skipIntent = Intent(context, ReplyReceiver::class.java).apply {
            action = ReplyReceiver.ACTION_SKIP
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val skipPendingIntent = PendingIntent.getBroadcast(
            context, notificationId + 100,
            skipIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openAppIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("%02d:00, 어떤 한 시간이었나요?".format(hour))
            .setContentText("여기서 바로 답장하면 그대로 저장돼요")
            .setContentIntent(openAppIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(false)
            .addAction(replyAction)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "스킵", skipPendingIntent)
            .build()

        notifySafe(context, notificationId, notification)
    }

    /** 답장 처리 결과 알림(같은 ID로 재발행해 답장 스피너를 종료). 3초 후 자동 소멸. */
    fun showResult(context: Context, notificationId: Int, message: String) {
        createChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentText(message)
            .setTimeoutAfter(3000)
            .build()
        notifySafe(context, notificationId, notification)
    }

    private fun notifySafe(context: Context, id: Int, notification: Notification) {
        val manager = NotificationManagerCompat.from(context)
        if (manager.areNotificationsEnabled()) {
            try {
                manager.notify(id, notification)
            } catch (e: SecurityException) {
                // POST_NOTIFICATIONS 권한 미허용
            }
        }
    }
}
