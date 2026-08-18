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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dimo.dailyrecord.JournalRepository

/** 이번 주 할 일 — 금요일 저녁 루틴이 한 주 기록에서 뽑아준 체크리스트. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TodoScreen(
    day: String,
    todos: List<JournalRepository.Todo>,
    onToggle: (JournalRepository.Todo) -> Unit,
    onBack: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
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
            Text("오늘 할 일", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Paper.ink)
            Spacer(Modifier.weight(1f))
            Text(
                if (todos.isEmpty()) day
                else "$day · ${todos.count { it.done }}/${todos.size}",
                fontFamily = MonoFont,
                fontSize = 11.sp,
                color = Paper.inkFaint
            )
        }

        if (todos.isEmpty()) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("오늘 챙길 일이 없어요.", fontSize = 15.sp, color = Paper.inkSoft)
                Spacer(Modifier.padding(top = 6.dp))
                Text(
                    "매일 밤 23시 49분에 그날 기록을 읽고 다음 날 목록을 만들어요.\n못 끝낸 일은 다음 날로 넘어갑니다.\n옵시디언 TODO 폴더에 직접 만들어도 여기 나타나요.",
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = Paper.muted
                )
            }
        } else {
            LazyColumn(
                Modifier.padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(todos, key = { it.text }) { todo ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .combinedClickable { onToggle(todo) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .then(
                                    if (todo.done) Modifier.background(Paper.accent)
                                    else Modifier.border(1.5.dp, Paper.line, CircleShape)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (todo.done) Text("✓", fontSize = 12.sp, color = Paper.bg)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(
                            todo.text,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = if (todo.done) Paper.muted else Paper.ink,
                            textDecoration = if (todo.done) TextDecoration.LineThrough else null
                        )
                    }
                }
            }
        }
    }
}
