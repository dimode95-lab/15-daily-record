package com.dimo.dailyrecord.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    enabled: Boolean,
    startHour: Int,
    endHour: Int,
    skipWeekend: Boolean,
    showEmptyHours: Boolean,
    showHandwriting: Boolean,
    folderName: String?,
    folderConnected: Boolean,
    canScheduleExact: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onHoursChange: (Int, Int) -> Unit,
    onSkipWeekendChange: (Boolean) -> Unit,
    onShowEmptyHoursChange: (Boolean) -> Unit,
    onShowHandwritingChange: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onTestNotification: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "‹",
                fontSize = 18.sp,
                color = Paper.inkSoft,
                modifier = Modifier.combinedClickable { onBack() }
            )
            Spacer(Modifier.width(14.dp))
            Text("설정", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Paper.ink)
        }

        Column(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            // ── 알림
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("알림")
                ToggleRow(
                    title = "매시 정각에 물어보기",
                    subtitle = "알림에서 바로 답장하면 저장돼요",
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
                Card {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text("알림 받는 시간", fontSize = 14.sp, color = Paper.inkSoft)
                        Text(
                            "%02d:00 — %02d:00".format(startHour, endHour),
                            fontFamily = MonoFont,
                            fontSize = 14.sp,
                            color = Paper.ink
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    RangeSlider(
                        value = startHour.toFloat()..endHour.toFloat(),
                        onValueChange = { range ->
                            val s = range.start.roundToInt().coerceIn(0, 23)
                            val e = range.endInclusive.roundToInt().coerceIn(0, 23)
                            if (s <= e) onHoursChange(s, e)
                        },
                        valueRange = 0f..23f,
                        steps = 22,
                        colors = SliderDefaults.colors(
                            thumbColor = Paper.accent,
                            activeTrackColor = Paper.accent,
                            inactiveTrackColor = Paper.lineSoft,
                            activeTickColor = Color.Transparent,
                            inactiveTickColor = Color.Transparent
                        )
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("00", "06", "12", "18", "24").forEach {
                            Text(it, fontFamily = MonoFont, fontSize = 10.sp, color = Paper.faint)
                        }
                    }
                }
                ToggleRow(
                    title = "주말에는 쉬기",
                    subtitle = "토·일에는 알림을 보내지 않아요",
                    checked = skipWeekend,
                    onCheckedChange = onSkipWeekendChange
                )
            }

            // ── 저장 위치
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("저장 위치")
                Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (folderConnected) Paper.ok else Paper.warnInk)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (folderConnected) "연결됨" else "폴더를 선택해주세요",
                            fontSize = 14.sp,
                            color = if (folderConnected) Paper.ok else Paper.warnInk
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    val today = LocalDate.now()
                    Text(
                        "${folderName ?: "(폴더 없음)"}/\n%04d-%02d/%04d-%02d-%02d.md".format(
                            today.year, today.monthValue,
                            today.year, today.monthValue, today.dayOfMonth
                        ),
                        fontFamily = MonoFont,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = Paper.ink
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedPill("폴더 재선택", onPickFolder)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "테스트 알림 보내기",
                            fontSize = 13.sp,
                            color = Paper.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable { onTestNotification() }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            // ── 화면
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel("화면")
                ToggleRow(
                    title = "빈 시간대도 보여주기",
                    subtitle = "기록이 없는 시간을 점선으로 남겨둬요",
                    checked = showEmptyHours,
                    onCheckedChange = onShowEmptyHoursChange
                )
                ToggleRow(
                    title = "손글씨 한마디",
                    subtitle = "날짜 아래에 하루를 여는 문구를 띄워요",
                    checked = showHandwriting,
                    onCheckedChange = onShowHandwritingChange
                )
            }

            // ── 권한
            if (!canScheduleExact) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionLabel("권한")
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Paper.warnBg)
                            .border(1.dp, Paper.warnLine, RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        Text(
                            "정각에 정확히 알림을 받으려면 '알람 및 리마인더' 권한이 필요해요.",
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            color = Paper.warnInk
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "권한 설정 열기 ›",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Paper.accent,
                            modifier = Modifier.combinedClickable { onOpenExactAlarmSettings() }
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        fontFamily = MonoFont,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
        color = Paper.muted
    )
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Paper.card)
            .border(1.dp, Paper.line, RoundedCornerShape(14.dp))
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content
    )
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Paper.ink)
            Text(subtitle, fontSize = 13.sp, color = Paper.inkFaint)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Paper.bg,
                checkedTrackColor = Paper.accent,
                checkedBorderColor = Paper.accent,
                uncheckedThumbColor = Paper.card,
                uncheckedTrackColor = Paper.line,
                uncheckedBorderColor = Paper.line
            )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun OutlinedPill(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, Paper.line, RoundedCornerShape(18.dp))
            .combinedClickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, color = Paper.ink)
    }
}
