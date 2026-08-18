package com.dimo.dailyrecord.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.dimo.dailyrecord.R

/** 종이빛 크림 배경 + 잉크 브라운 강조. 디자인 시안의 색 토큰. */
object Paper {
    val bg = Color(0xFFFBF7EF)
    val ink = Color(0xFF1E1A15)
    val inkSoft = Color(0xFF7A7264)
    val inkFaint = Color(0xFF8C8271)
    val muted = Color(0xFFA9A091)
    val faint = Color(0xFFB3A992)
    val ghost = Color(0xFFC6BDAC)
    val ghostLight = Color(0xFFDCD3C1)
    val line = Color(0xFFE3DACA)
    val lineSoft = Color(0xFFEDE5D6)
    val accent = Color(0xFFA65A3C)
    val card = Color(0xFFFFFDF8)
    val surface = Color(0xFFFFFFFF)
    val highlight = Color(0xFFF5EEE1)
    val cell = Color(0xFFF2EADC)
    val ok = Color(0xFF5E8C61)
    val warnBg = Color(0xFFF7EDE7)
    val warnLine = Color(0xFFE8D3C7)
    val warnInk = Color(0xFF7A3A22)

    /** 달력 셀의 기록 밀도 막대 */
    private val density = listOf(
        Color(0xFFE7DFCC),
        Color(0xFFD9BCAB),
        Color(0xFFC98A6C),
        Color(0xFFA65A3C)
    )
    val todayBar = Color(0xFFD98A63)

    fun densityColor(count: Int): Color = when {
        count <= 2 -> density[0]
        count <= 4 -> density[1]
        count <= 7 -> density[2]
        else -> density[3]
    }
}

/** 시간·숫자는 모노스페이스, 하루를 여는 한마디는 손글씨체. */
val MonoFont = FontFamily.Monospace
val HandFont = FontFamily(Font(R.font.nanum_pen_script))
