package com.dimo.dailyrecord.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dimo.dailyrecord.JournalRepository
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(
    month: YearMonth,
    counts: Map<LocalDate, Int>,
    loading: Boolean,
    selectedDate: LocalDate,
    selectedEntries: List<JournalRepository.Entry>,
    onMonthChange: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDate: (LocalDate) -> Unit,
    onBack: () -> Unit
) {
    val today = LocalDate.now()

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹",
                fontSize = 18.sp,
                color = Paper.inkSoft,
                modifier = Modifier.combinedClickable { onBack() }
            )
            Spacer(Modifier.width(14.dp))
            Text(
                "${month.year}년 ${month.monthValue}월",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Paper.ink
            )
            Spacer(Modifier.width(10.dp))
            MonthStep("‹") { onMonthChange(month.minusMonths(1)) }
            MonthStep("›") { onMonthChange(month.plusMonths(1)) }
            Spacer(Modifier.weight(1f))
            Text(
                if (loading) "세는 중…" else "기록 ${counts.values.sum()}개",
                fontFamily = MonoFont,
                fontSize = 11.sp,
                color = Paper.inkFaint
            )
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                listOf("일", "월", "화", "수", "목", "금", "토").forEach { label ->
                    Text(
                        label,
                        fontFamily = MonoFont,
                        fontSize = 10.sp,
                        color = Paper.faint,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 일요일 시작 그리드
            val firstDay = month.atDay(1)
            val leading = firstDay.dayOfWeek.value % 7 // MONDAY=1 … SUNDAY=7 → 일요일 0
            val cells = buildList<LocalDate?> {
                repeat(leading) { add(null) }
                (1..month.lengthOfMonth()).forEach { add(month.atDay(it)) }
                while (size % 7 != 0) add(null)
            }
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { date ->
                        Box(Modifier.weight(1f)) {
                            if (date == null) {
                                Spacer(Modifier.aspectRatio(1f))
                            } else {
                                DayCell(
                                    date = date,
                                    count = counts[date] ?: 0,
                                    isToday = date == today,
                                    isSelected = date == selectedDate,
                                    isTomorrow = date == today.plusDays(1),
                                    isFuture = date.isAfter(today),
                                    onClick = { onSelectDate(date) }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        // ── 선택한 날의 기록
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    "${selectedDate.monthValue}월 ${selectedDate.dayOfMonth}일 ${weekdayKo(selectedDate.dayOfWeek)}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Paper.ink
                )
                Text(
                    "전체 보기 ›",
                    fontFamily = MonoFont,
                    fontSize = 11.sp,
                    color = Paper.accent,
                    modifier = Modifier.combinedClickable { onOpenDate(selectedDate) }
                )
            }
            if (selectedEntries.isEmpty()) {
                Text("이 날은 비어 있어요", fontSize = 14.sp, color = Paper.ghost)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    items(selectedEntries) { entry ->
                        Row(verticalAlignment = Alignment.Top) {
                            Text(
                                "%02d:%02d".format(entry.time.hour, entry.time.minute),
                                fontFamily = MonoFont,
                                fontSize = 12.sp,
                                color = Paper.accent,
                                modifier = Modifier.width(46.dp)
                            )
                            Column(Modifier.padding(start = 8.dp)) {
                                Text(
                                    (entry.keywords.filter { it.isNotBlank() }.map { "[$it]" } +
                                        entry.text).joinToString(" "),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    color = Paper.ink
                                )
                                entry.thought?.takeIf { it.isNotBlank() }?.let {
                                    Text("→ $it", fontSize = 12.sp, lineHeight = 18.sp, color = Paper.inkSoft)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthStep(label: String, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 16.sp,
        color = Paper.inkSoft,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayCell(
    date: LocalDate,
    count: Int,
    isToday: Boolean,
    isSelected: Boolean,
    isTomorrow: Boolean,
    isFuture: Boolean,
    onClick: () -> Unit
) {
    val hasEntries = count > 0
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .then(
                when {
                    isToday -> Modifier.background(Paper.ink)
                    hasEntries -> Modifier.background(Paper.cell)
                    isTomorrow -> Modifier.border(1.dp, Paper.line, shape)
                    else -> Modifier
                }
            )
            .then(
                if (isSelected && !isToday) Modifier.border(1.dp, Paper.accent, shape) else Modifier
            )
            .combinedClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                fontFamily = MonoFont,
                fontSize = 12.sp,
                color = when {
                    isToday -> Paper.bg
                    hasEntries -> Paper.ink
                    isFuture -> Paper.ghostLight
                    else -> Paper.ghost
                }
            )
            if (hasEntries) {
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .width(14.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (isToday) Paper.todayBar else Paper.densityColor(count))
                )
            }
        }
    }
}

private fun weekdayKo(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "월요일"
    DayOfWeek.TUESDAY -> "화요일"
    DayOfWeek.WEDNESDAY -> "수요일"
    DayOfWeek.THURSDAY -> "목요일"
    DayOfWeek.FRIDAY -> "금요일"
    DayOfWeek.SATURDAY -> "토요일"
    DayOfWeek.SUNDAY -> "일요일"
}
