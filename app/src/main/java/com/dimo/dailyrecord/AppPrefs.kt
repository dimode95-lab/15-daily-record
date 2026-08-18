package com.dimo.dailyrecord

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import org.json.JSONArray

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("daily_record", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit { putBoolean("enabled", value) }

    var startHour: Int
        get() = prefs.getInt("start_hour", 9)
        set(value) = prefs.edit { putInt("start_hour", value) }

    var endHour: Int
        get() = prefs.getInt("end_hour", 22)
        set(value) = prefs.edit { putInt("end_hour", value) }

    /** 토·일에는 알림을 보내지 않는다. */
    var skipWeekend: Boolean
        get() = prefs.getBoolean("skip_weekend", false)
        set(value) = prefs.edit { putBoolean("skip_weekend", value) }

    /** 타임라인에 기록 없는 시간대도 점선으로 표시. */
    var showEmptyHours: Boolean
        get() = prefs.getBoolean("show_empty_hours", true)
        set(value) = prefs.edit { putBoolean("show_empty_hours", value) }

    /** 날짜 아래 손글씨 한마디 표시. */
    var showHandwriting: Boolean
        get() = prefs.getBoolean("show_handwriting", true)
        set(value) = prefs.edit { putBoolean("show_handwriting", value) }

    /** 할 일 알림을 이미 띄운 날(예: "2026-08-16"). 같은 날 매시 재알림하지 않기 위함. */
    var todoNotifiedDay: String?
        get() = prefs.getString("todo_notified_day", null)
        set(value) = prefs.edit { putString("todo_notified_day", value) }

    /** 사용자가 할 일 알림을 스와이프로 지운 날. 그날은 되살리지 않는다. */
    var todoDismissedDay: String?
        get() = prefs.getString("todo_dismissed_day", null)
        set(value) = prefs.edit { putString("todo_dismissed_day", value) }

    /** 입력창 칩에 띄울 키워드. 최근에 쓴 것이 앞으로 온다. */
    var keywords: List<String>
        get() = prefs.getString("keywords", null)?.let { raw ->
            runCatching {
                val array = JSONArray(raw)
                List(array.length()) { array.getString(it) }
            }.getOrNull()
        } ?: listOf("뉴스", "업무", "학습", "앱", "AI", "아티클", "생각", "일상")
        set(value) = prefs.edit { putString("keywords", JSONArray(value).toString()) }

    var treeUri: Uri?
        get() = prefs.getString("tree_uri", null)?.let(Uri::parse)
        set(value) = prefs.edit { putString("tree_uri", value?.toString()) }

    /**
     * 파일 저장에 실패한 기록. 볼트가 클라우드에 있으면 오프라인·동기화 지연으로 쓰기가 실패할 수 있는데,
     * 그때 사용자가 입력한 내용을 버리지 않고 여기 보관했다가 나중에 다시 시도한다.
     * 각 항목 형식: "yyyy-MM-dd'T'HH:mm|내용"
     */
    var pending: List<String>
        get() = prefs.getString("pending", null)?.let { raw ->
            runCatching {
                val array = JSONArray(raw)
                List(array.length()) { array.getString(it) }
            }.getOrDefault(emptyList())
        } ?: emptyList()
        set(value) = prefs.edit { putString("pending", JSONArray(value).toString()) }
}
