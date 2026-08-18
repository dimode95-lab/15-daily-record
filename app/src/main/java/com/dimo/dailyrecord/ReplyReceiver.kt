package com.dimo.dailyrecord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalTime

class ReplyReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_REPLY = "com.dimo.dailyrecord.ACTION_REPLY"
        const val ACTION_SKIP = "com.dimo.dailyrecord.ACTION_SKIP"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(NotificationHelper.EXTRA_NOTIFICATION_ID, 0)

        when (intent.action) {
            ACTION_SKIP -> NotificationManagerCompat.from(context).cancel(notificationId)

            ACTION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(NotificationHelper.KEY_TEXT_REPLY)?.toString()?.trim()
                if (text.isNullOrEmpty()) {
                    NotificationManagerCompat.from(context).cancel(notificationId)
                    return
                }
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        // 알림에 "[뉴스] 원문 -> 생각" 처럼 적어도 칸이 갈라져 들어간다
                        val entry = JournalRepository.parseQuickInput(text, LocalTime.now())
                        val ok = JournalRepository.saveEntry(context, entry)
                        NotificationHelper.showResult(
                            context, notificationId,
                            if (ok) "기록됨 ✓" else "저장 보류 — 볼트에 연결되면 자동 저장됩니다"
                        )
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
