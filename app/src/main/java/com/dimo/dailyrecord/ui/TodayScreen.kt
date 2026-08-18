package com.dimo.dailyrecord.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.dimo.dailyrecord.JournalRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val koreanDay = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN)
private val koreanWeekday = DateTimeFormatter.ofPattern("EEEE", Locale.KOREAN)

/** 타임라인에 세워지는 한 줄. 기록·빈 시간대·지금 위치 표시선. */
private sealed interface Track {
    val at: LocalTime

    data class Written(val entry: JournalRepository.Entry) : Track {
        override val at get() = entry.time
    }

    data class Empty(val hour: Int) : Track {
        override val at: LocalTime get() = LocalTime.of(hour, 0)
    }

    data class Now(override val at: LocalTime) : Track
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    date: LocalDate,
    entries: List<JournalRepository.Entry>,
    startHour: Int,
    endHour: Int,
    showEmptyHours: Boolean,
    showHandwriting: Boolean,
    pendingCount: Int,
    inputText: String,
    selectedKeywords: List<String>,
    source: String,
    thought: String,
    keywords: List<String>,
    detailOpen: Boolean,
    saving: Boolean,
    listening: Boolean,
    onMicToggle: () -> Unit,
    onInputChange: (String) -> Unit,
    onKeywordToggle: (String) -> Unit,
    onAddKeyword: (String) -> Unit,
    onRemoveKeyword: (String) -> Unit,
    onSourceChange: (String) -> Unit,
    onThoughtChange: (String) -> Unit,
    onDetailToggle: () -> Unit,
    onSubmit: () -> Unit,
    onDateChange: (LocalDate) -> Unit,
    onEdit: (JournalRepository.Entry, JournalRepository.Entry) -> Unit,
    onDelete: (JournalRepository.Entry) -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenTodo: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val today = LocalDate.now()
    val isToday = date == today
    var selected by remember(date) { mutableStateOf<JournalRepository.Entry?>(null) }
    var editing by remember { mutableStateOf<JournalRepository.Entry?>(null) }
    var confirmDelete by remember { mutableStateOf<JournalRepository.Entry?>(null) }
    var addingKeyword by remember { mutableStateOf(false) }
    var removingKeyword by remember { mutableStateOf<String?>(null) }

    val tracks = remember(entries, showEmptyHours, isToday, startHour, endHour) {
        buildTracks(entries, startHour, endHour, showEmptyHours, isToday)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
    ) {
        // ── 날짜 + 달력·설정
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        date.format(koreanDay),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = Paper.ink
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        date.format(koreanWeekday),
                        fontSize = 22.sp,
                        color = Paper.inkSoft
                    )
                }
                if (showHandwriting) {
                    Text(
                        handwrittenLine(entries.size, isToday),
                        fontFamily = HandFont,
                        fontSize = 19.sp,
                        color = Paper.accent
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleButton("할일", onOpenTodo)
                Spacer(Modifier.width(6.dp))
                CircleButton("달력", onOpenCalendar)
                Spacer(Modifier.width(6.dp))
                CircleButton("설정", onOpenSettings)
            }
        }

        // ── 어제 / 오늘 + 기록 수
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Pill("‹ 어제", filled = false) { onDateChange(date.minusDays(1)) }
            Spacer(Modifier.width(8.dp))
            Pill(if (isToday) "오늘" else "다음 날 ›", filled = isToday) {
                onDateChange(if (isToday) today else date.plusDays(1))
            }
            Spacer(Modifier.weight(1f))
            Text(
                "${entries.size}개",
                fontFamily = MonoFont,
                fontSize = 11.sp,
                color = Paper.muted
            )
        }

        // ── 잉크 타임라인
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            // 시각 축
            Box(
                Modifier
                    .padding(start = 84.dp)
                    .width(1.dp)
                    .fillMaxSize()
                    .background(Paper.line)
            )
            if (tracks.isEmpty()) {
                Text(
                    "아직 아무것도 없어요",
                    fontSize = 14.sp,
                    color = Paper.ghost,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 20.dp, top = 24.dp)
                )
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp, end = 20.dp, bottom = 12.dp
                ),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                items(tracks, key = { "${it.at}-${it::class.simpleName}-${(it as? Track.Written)?.entry?.text ?: ""}" }) { track ->
                    when (track) {
                        is Track.Written -> WrittenRow(
                            entry = track.entry,
                            expanded = selected == track.entry,
                            // 한 번 누르면 펼쳐지고, 같은 기록을 한 번 더 누르면 바로 수정 화면
                            onTap = {
                                if (selected == track.entry) editing = track.entry
                                else selected = track.entry
                            },
                            onLongPress = { selected = if (selected == track.entry) null else track.entry },
                            onEdit = { editing = track.entry },
                            onDelete = { confirmDelete = track.entry; selected = null }
                        )

                        is Track.Empty -> EmptyHourRow(track.hour)
                        is Track.Now -> NowRow(track.at)
                    }
                }
            }
        }

        if (pendingCount > 0) {
            Text(
                "저장 대기 ${pendingCount}건 — 볼트에 연결되면 자동 저장돼요",
                fontSize = 12.sp,
                color = Paper.accent,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }

        // ── 하단 고정 입력 (오늘만)
        if (isToday) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                // 키워드 칩 — 여러 개 골라 붙일 수 있고, 길게 누르면 목록에서 뺀다.
                // 누른 칩은 자리를 옮기지 않는다. 눌린 자리에서 바로 확인할 수 있어야 하니까.
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(keywords, key = { it }) { word ->
                        val on = word in selectedKeywords
                        Text(
                            word,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = if (on) Paper.bg else Paper.inkSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .then(
                                    if (on) Modifier.background(Paper.accent)
                                    else Modifier.border(1.dp, Paper.line, RoundedCornerShape(13.dp))
                                )
                                .combinedClickable(
                                    onLongClick = { removingKeyword = word },
                                    onClick = { onKeywordToggle(word) }
                                )
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                    item {
                        Text(
                            "+ 키워드",
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = Paper.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .border(1.dp, Paper.warnLine, RoundedCornerShape(13.dp))
                                .combinedClickable { addingKeyword = true }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }

                if (detailOpen) {
                    Spacer(Modifier.height(8.dp))
                    FieldBox("출처", source, onSourceChange)
                    Spacer(Modifier.height(6.dp))
                    FieldBox("생각", thought, onThoughtChange)
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(Paper.surface)
                        .border(1.dp, Paper.line, RoundedCornerShape(26.dp))
                        .padding(start = 16.dp, end = 7.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (detailOpen) "▾" else "▸",
                        fontSize = 13.sp,
                        color = Paper.muted,
                        modifier = Modifier
                            .clip(CircleShape)
                            .combinedClickable { onDetailToggle() }
                            .padding(6.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                if (listening) "듣고 있어요…" else "지금 뭐 하고 있어요?",
                                fontSize = 15.sp,
                                color = if (listening) Paper.accent else Paper.muted
                            )
                        },
                        enabled = !saving,
                        singleLine = false,
                        maxLines = 4,
                        textStyle = TextStyle(fontSize = 15.sp, color = Paper.ink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            cursorColor = Paper.accent
                        )
                    )
                    // 말로 적기 — 듣는 동안에는 칠해져서 켜진 게 보인다
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .then(
                                if (listening) Modifier.background(Paper.accent)
                                else Modifier.border(1.dp, Paper.line, CircleShape)
                            )
                            .combinedClickable(enabled = !saving) { onMicToggle() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "🎤",
                            fontSize = 15.sp,
                            color = if (listening) Paper.bg else Paper.inkSoft
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (inputText.isBlank() || saving) Paper.line else Paper.accent)
                            .combinedClickable(enabled = inputText.isNotBlank() && !saving) { onSubmit() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("↑", fontSize = 16.sp, color = Paper.bg)
                    }
                }
            }
        } else {
            Text(
                "지난 날에는 새로 적을 수 없어요. 기록을 눌러 고치거나 지울 수 있어요.",
                fontSize = 12.sp,
                color = Paper.muted,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp)
            )
        }
    }

    editing?.let { target ->
        EntryEditor(
            target = target,
            keywords = keywords,
            onCancel = { editing = null },
            onSave = { updated ->
                onEdit(target, updated)
                editing = null
                selected = null
            }
        )
    }

    if (addingKeyword) {
        var draft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { addingKeyword = false },
            containerColor = Paper.card,
            title = { Text("키워드 추가", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Paper.ink) },
            text = {
                Column {
                    Text(
                        "쓰다 보니 마땅한 게 없을 때 새로 만들어 두세요. 다음부터 칩으로 바로 나옵니다.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = Paper.inkFaint
                    )
                    Spacer(Modifier.height(10.dp))
                    FieldBox("키워드", draft) { draft = it }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { onAddKeyword(draft.trim()); addingKeyword = false },
                    enabled = draft.isNotBlank()
                ) { Text("추가", color = Paper.accent) }
            },
            dismissButton = {
                TextButton(onClick = { addingKeyword = false }) { Text("취소", color = Paper.inkSoft) }
            }
        )
    }

    removingKeyword?.let { word ->
        AlertDialog(
            onDismissRequest = { removingKeyword = null },
            containerColor = Paper.card,
            title = { Text("'$word' 칩을 뺄까요?", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Paper.ink) },
            text = {
                Text(
                    "칩 목록에서만 사라집니다. 이 키워드로 이미 적어둔 기록은 그대로예요.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Paper.inkSoft
                )
            },
            confirmButton = {
                TextButton(onClick = { onRemoveKeyword(word); removingKeyword = null }) {
                    Text("빼기", color = Paper.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { removingKeyword = null }) { Text("그대로 두기", color = Paper.inkSoft) }
            }
        )
    }

    confirmDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = Paper.card,
            title = { Text("이 기록을 지울까요?", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Paper.ink) },
            text = {
                Text(
                    "%02d:%02d  %s".format(target.time.hour, target.time.minute, target.text),
                    fontSize = 14.sp,
                    color = Paper.inkSoft
                )
            },
            confirmButton = {
                TextButton(onClick = { onDelete(target); confirmDelete = null }) {
                    Text("지우기", color = Paper.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("그대로 두기", color = Paper.inkSoft) }
            }
        )
    }
}

private fun buildTracks(
    entries: List<JournalRepository.Entry>,
    startHour: Int,
    endHour: Int,
    showEmptyHours: Boolean,
    isToday: Boolean
): List<Track> {
    val written = entries.map { Track.Written(it) }
    // 기록은 몇 개든 자유롭게 쌓인다. 빈 시간대 점선은 "알림 받는 시간" 범위를 안내할 뿐,
    // 기록 개수를 제한하지 않는다 — 이미 기록이 있는 시간대는 점선을 넣지 않는다.
    val takenHours = entries.map { it.time.hour }.toSet()
    val empties = if (showEmptyHours) {
        (startHour..endHour).filter { it !in takenHours }.map { Track.Empty(it) }
    } else emptyList()
    val now = if (isToday) listOf(Track.Now(LocalTime.now())) else emptyList()
    return (written + empties + now).sortedBy { it.at }
}

private fun handwrittenLine(count: Int, isToday: Boolean): String = when {
    count == 0 && isToday -> "아직 하얀 하루예요"
    count == 0 -> "이 날은 비어 있어요"
    isToday -> "오늘 ${countWord(count)} 남겼어요"
    else -> "${countWord(count)}이 남아 있어요"
}

private fun countWord(count: Int): String {
    val native = listOf(
        "한", "두", "세", "네", "다섯", "여섯", "일곱", "여덟", "아홉", "열"
    )
    return if (count in 1..native.size) "${native[count - 1]} 조각" else "$count 조각"
}

/**
 * 기록 고치기 — 전체 화면.
 * 기록이 길 때가 많아서 좁은 팝업 대신 화면을 다 쓰고, 글이 줄바꿈돼 그대로 보이게 한다.
 * 그래야 고칠 자리를 바로 눌러서 커서를 놓을 수 있다.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun EntryEditor(
    target: JournalRepository.Entry,
    keywords: List<String>,
    onCancel: () -> Unit,
    onSave: (JournalRepository.Entry) -> Unit
) {
    var draftKeywords by remember(target) { mutableStateOf(target.keywords) }
    var draftText by remember(target) { mutableStateOf(target.text) }
    var draftSource by remember(target) { mutableStateOf(target.source.orEmpty()) }
    var draftThought by remember(target) { mutableStateOf(target.thought.orEmpty()) }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(Paper.bg)
                .imePadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "취소",
                    fontSize = 15.sp,
                    color = Paper.inkSoft,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable { onCancel() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "%02d:%02d 기록".format(target.time.hour, target.time.minute),
                    fontFamily = MonoFont,
                    fontSize = 13.sp,
                    color = Paper.muted
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "저장",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (draftText.isBlank()) Paper.ghost else Paper.accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(enabled = draftText.isNotBlank()) {
                            onSave(
                                target.copy(
                                    text = draftText.trim(),
                                    keywords = draftKeywords,
                                    source = draftSource.trim().takeIf { it.isNotEmpty() },
                                    thought = draftThought.trim().takeIf { it.isNotEmpty() }
                                )
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
            ) {
                EditLabel("키워드 (여러 개 고를 수 있어요)")
                // 목록에 없는 키워드(예전에 직접 쓴 것)도 함께 보여줘야 해제할 수 있다
                val editable = remember(keywords, draftKeywords) {
                    (draftKeywords + keywords).distinct()
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    editable.forEach { word ->
                        val on = draftKeywords.any { it.equals(word, ignoreCase = true) }
                        Text(
                            word,
                            fontFamily = MonoFont,
                            fontSize = 11.sp,
                            color = if (on) Paper.bg else Paper.inkSoft,
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .then(
                                    if (on) Modifier.background(Paper.accent)
                                    else Modifier.border(1.dp, Paper.line, RoundedCornerShape(13.dp))
                                )
                                .combinedClickable {
                                    draftKeywords =
                                        if (on) draftKeywords.filterNot { it.equals(word, true) }
                                        else draftKeywords + word
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                EditLabel("상황 / 원문")
                EditField(draftText, minHeight = 160.dp, placeholder = "무슨 일이 있었는지") { draftText = it }

                Spacer(Modifier.height(18.dp))
                EditLabel("출처")
                EditField(draftSource, minHeight = 60.dp, placeholder = "기사, 책, 사람 등") { draftSource = it }

                Spacer(Modifier.height(18.dp))
                EditLabel("생각")
                EditField(draftThought, minHeight = 120.dp, placeholder = "그래서 든 생각") { draftThought = it }

                Spacer(Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun EditLabel(text: String) {
    Text(
        text,
        fontFamily = MonoFont,
        fontSize = 11.sp,
        letterSpacing = 1.4.sp,
        color = Paper.muted,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}

/** 여러 줄로 접히는 입력 칸 — 긴 글도 한눈에 보이고, 고칠 자리를 바로 누를 수 있다. */
@Composable
private fun EditField(
    value: String,
    minHeight: Dp,
    placeholder: String,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight),
        placeholder = { Text(placeholder, fontSize = 14.sp, color = Paper.ghost) },
        singleLine = false,
        textStyle = TextStyle(fontSize = 15.sp, lineHeight = 23.sp, color = Paper.ink),
        shape = RoundedCornerShape(14.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Paper.surface,
            unfocusedContainerColor = Paper.surface,
            focusedIndicatorColor = Paper.accent,
            unfocusedIndicatorColor = Paper.line,
            cursorColor = Paper.accent
        )
    )
}

/** 라벨이 앞에 붙은 한 줄 입력 칸. */
@Composable
private fun FieldBox(label: String, value: String, onChange: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Paper.surface)
            .border(1.dp, Paper.line, RoundedCornerShape(14.dp))
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            fontFamily = MonoFont,
            fontSize = 11.sp,
            color = Paper.muted,
            modifier = Modifier.width(52.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.weight(1f),
            singleLine = false,
            maxLines = 4,
            textStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = Paper.ink),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = Paper.accent
            )
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CircleButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .border(1.dp, Paper.line, CircleShape)
            .combinedClickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontFamily = MonoFont, fontSize = 11.sp, color = Paper.inkSoft)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(label: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(15.dp))
            .then(
                if (filled) Modifier.background(Paper.ink)
                else Modifier.border(1.dp, Paper.line, RoundedCornerShape(15.dp))
            )
            .combinedClickable { onClick() }
            .padding(horizontal = if (filled) 14.dp else 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontFamily = MonoFont,
            fontSize = 12.sp,
            color = if (filled) Paper.bg else Paper.inkSoft
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun WrittenRow(
    entry: JournalRepository.Entry,
    expanded: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (expanded) Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Paper.highlight)
                    .padding(6.dp)
                else Modifier
            )
            .combinedClickable(onLongClick = onLongPress, onClick = onTap),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            "%02d:%02d".format(entry.time.hour, entry.time.minute),
            fontFamily = MonoFont,
            fontSize = 12.sp,
            color = Paper.ink,
            modifier = Modifier
                .width(44.dp)
                .padding(top = 2.dp)
        )
        Box(
            Modifier
                .width(20.dp)
                .padding(top = 6.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(Paper.accent)
            )
        }
        Column(Modifier.padding(start = 14.dp)) {
            if (entry.keywords.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    entry.keywords.filter { it.isNotBlank() }.forEach { keyword ->
                        Text(
                            keyword,
                            fontFamily = MonoFont,
                            fontSize = 10.sp,
                            color = Paper.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Paper.highlight)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            Text(entry.text, fontSize = 15.sp, lineHeight = 22.sp, color = Paper.ink)
            entry.source?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(3.dp))
                Text("출처 $it", fontSize = 12.sp, lineHeight = 18.sp, color = Paper.inkFaint)
            }
            entry.thought?.takeIf { it.isNotBlank() }?.let {
                Spacer(Modifier.height(3.dp))
                Text("→ $it", fontSize = 13.sp, lineHeight = 19.sp, color = Paper.inkSoft)
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(
                        "수정",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = Paper.accent,
                        modifier = Modifier.combinedClickable { onEdit() }
                    )
                    Spacer(Modifier.width(14.dp))
                    Text(
                        "삭제",
                        fontFamily = MonoFont,
                        fontSize = 11.sp,
                        color = Paper.faint,
                        modifier = Modifier.combinedClickable { onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHourRow(hour: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "%02d:00".format(hour),
            fontFamily = MonoFont,
            fontSize = 12.sp,
            color = Paper.ghost,
            modifier = Modifier.width(44.dp)
        )
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Paper.line)
            )
        }
        Box(
            Modifier
                .padding(start = 14.dp)
                .weight(1f)
                .height(1.dp)
                .drawBehind {
                    drawLine(
                        color = Paper.lineSoft,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = size.height,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 7f))
                    )
                }
        )
    }
}

@Composable
private fun NowRow(time: LocalTime) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "%02d:%02d".format(time.hour, time.minute),
            fontFamily = MonoFont,
            fontSize = 11.sp,
            color = Paper.accent,
            textAlign = TextAlign.Start,
            modifier = Modifier.width(44.dp)
        )
        Box(Modifier.width(20.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(Paper.bg)
                    .border(2.dp, Paper.accent, CircleShape)
            )
        }
        Box(
            Modifier
                .padding(start = 14.dp)
                .weight(1f)
                .height(1.dp)
                .background(Paper.accent.copy(alpha = 0.35f))
        )
    }
}
