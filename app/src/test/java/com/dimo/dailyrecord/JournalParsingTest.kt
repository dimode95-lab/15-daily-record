package com.dimo.dailyrecord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

/**
 * 실제 볼트에 쌓인 기록으로 파서를 검증한다.
 * 예전에 직접 쓰던 "[키워드] 원문 -> 생각" 표기와 새 양식이 모두 읽혀야 한다.
 */
class JournalParsingTest {

    @Test
    fun `새 양식의 키워드와 출처, 생각을 읽는다`() {
        val md = """
            - **08:07** `뉴스` 휴머노이드 배터리 용량은 2.3kWh로 전기차의 1/28 수준
                - 출처: 적자 탈출 배터리 3사 — 경향신문
                - 생각: EV 회사 다니면서 용량도 몰랐다니
        """.trimIndent()

        val entry = JournalRepository.parseEntries(md).single()
        assertEquals(LocalTime.of(8, 7), entry.time)
        assertEquals(listOf("뉴스"), entry.keywords)
        assertEquals("휴머노이드 배터리 용량은 2.3kWh로 전기차의 1/28 수준", entry.text)
        assertEquals("적자 탈출 배터리 3사 — 경향신문", entry.source)
        assertEquals("EV 회사 다니면서 용량도 몰랐다니", entry.thought)
    }

    @Test
    fun `예전에 쓰던 대괄호 키워드와 화살표 생각을 읽는다`() {
        val md = "- **08:19** [뉴스]특히 AI 데이터센터 한곳의 전력수요는 100MW를 웃돈다 -> 한번 알아볼 필요가 있을듯함."

        val entry = JournalRepository.parseEntries(md).single()
        assertEquals(listOf("뉴스"), entry.keywords)
        assertEquals("특히 AI 데이터센터 한곳의 전력수요는 100MW를 웃돈다", entry.text)
        assertEquals("한번 알아볼 필요가 있을듯함.", entry.thought)
    }

    @Test
    fun `대괄호 뒤 밑줄 표기도 키워드로 읽는다`() {
        val entry = JournalRepository.parseEntries("- **10:07** [업무]_AI idea 리그용 초안 작성").single()
        assertEquals(listOf("업무"), entry.keywords)
        assertEquals("AI idea 리그용 초안 작성", entry.text)
    }

    @Test
    fun `키워드를 여러 개 이어 쓰면 각각 읽는다`() {
        val entry = JournalRepository.parseEntries("- **09:00** `뉴스` `업무` 본문 내용").single()
        assertEquals(listOf("뉴스", "업무"), entry.keywords)
        assertEquals("본문 내용", entry.text)
    }

    @Test
    fun `예전에 쉼표로 묶어 쓴 키워드도 갈라 읽는다`() {
        val entry = JournalRepository.parseEntries("- **07:57** [기록, 앱]알람을 못듣고 일어남").single()
        assertEquals(listOf("기록", "앱"), entry.keywords)
        assertEquals("알람을 못듣고 일어남", entry.text)
    }

    @Test
    fun `대괄호로 시작하는 긴 제목은 키워드로 오인하지 않는다`() {
        val entry = JournalRepository.parseEntries(
            "- **08:07** [적자 탈출 배터리 3사, 전고체로 로봇 심장 노린다] 기사를 봤다"
        ).single()
        assertEquals(emptyList<String>(), entry.keywords)
        assertEquals("[적자 탈출 배터리 3사, 전고체로 로봇 심장 노린다] 기사를 봤다", entry.text)
    }

    @Test
    fun `키워드 여러 개도 쓰고 다시 읽으면 같다`() {
        val original = JournalRepository.Entry(
            time = LocalTime.of(9, 5),
            text = "본문",
            keywords = listOf("뉴스", "업무", "학습"),
            source = "어딘가",
            thought = "생각"
        )
        assertEquals(original, JournalRepository.parseEntries(original.toMarkdown()).single())
    }

    @Test
    fun `줄바꿈으로 떨어져 나간 화살표 줄은 위 기록의 생각으로 붙인다`() {
        val md = """
            - **08:13** [뉴스] 지난 7일 최대 전력 수요는 95.3GW로 급증
            -> 하루에 나라에서 얼마만큼 쓰는지 참고할만하네
        """.trimIndent()

        val entry = JournalRepository.parseEntries(md).single()
        assertEquals("지난 7일 최대 전력 수요는 95.3GW로 급증", entry.text)
        assertEquals("하루에 나라에서 얼마만큼 쓰는지 참고할만하네", entry.thought)
    }

    @Test
    fun `키워드 없는 기록도 그대로 읽는다`() {
        val entry = JournalRepository.parseEntries("- **12:06** 코드잇 마저 하다가 이제 밥먹으러간다").single()
        assertEquals(emptyList<String>(), entry.keywords)
        assertNull(entry.thought)
        assertEquals("코드잇 마저 하다가 이제 밥먹으러간다", entry.text)
    }

    @Test
    fun `기록이 아닌 줄은 무시한다`() {
        val md = """
            # 2026-08-10
            옵시디언에서 직접 쓴 문단.

            - **09:09** `아티클` 교육 현장에서 AI 사용
            - 그냥 목록 항목
        """.trimIndent()

        val entries = JournalRepository.parseEntries(md)
        assertEquals(1, entries.size)
        assertEquals("교육 현장에서 AI 사용", entries.single().text)
    }

    @Test
    fun `쓰고 다시 읽으면 같은 내용이 나온다`() {
        val original = JournalRepository.Entry(
            time = LocalTime.of(21, 5),
            text = "상황 원문",
            keywords = listOf("학습"),
            source = "어떤 책 12쪽",
            thought = "이건 기억해두자"
        )

        val roundTripped = JournalRepository.parseEntries(original.toMarkdown()).single()
        assertEquals(original, roundTripped)
    }

    @Test
    fun `여러 줄로 들어온 답장도 한 줄 기록으로 눌러 담는다`() {
        val entry = JournalRepository.parseQuickInput("첫 줄\n둘째 줄", LocalTime.of(9, 0))
        assertEquals("첫 줄 둘째 줄", entry.text)
        assertEquals(1, entry.toMarkdown().lines().size)
    }

    @Test
    fun `할 일 파일의 체크박스를 읽는다`() {
        val md = """
            # 2026-W33 할 일 (8/10–8/14 기록에서)
            - [ ] 무한매수법 시뮬레이션 돌려보기
            - [x] my-agent 오류 Q&A 답변 확인
            - [X] 대문자 체크도 완료로 읽기
            - [ ]
            그냥 문단은 무시
        """.trimIndent()

        val todos = JournalRepository.parseTodos(md)
        assertEquals(3, todos.size)
        assertEquals(JournalRepository.Todo("무한매수법 시뮬레이션 돌려보기", false), todos[0])
        assertEquals(true, todos[1].done)
        assertEquals(true, todos[2].done)
    }

    @Test
    fun `들여쓴 중첩 체크박스도 항목으로 읽는다`() {
        val todos = JournalRepository.parseTodos("    - [ ] 하위 항목")
        assertEquals(1, todos.size)
        assertEquals("하위 항목", todos.single().text)
    }

    @Test
    fun `ISO 주차 식별자를 만든다`() {
        assertEquals("2026-W33", JournalRepository.weekId(java.time.LocalDate.of(2026, 8, 12)))
        // 연말·연초 경계: 2026-01-01(목)은 W01, 2027-01-01(금)은 2026년 W53
        assertEquals("2026-W01", JournalRepository.weekId(java.time.LocalDate.of(2026, 1, 1)))
        assertEquals("2026-W53", JournalRepository.weekId(java.time.LocalDate.of(2027, 1, 1)))
    }

    @Test
    fun `기록이 여러 건이면 각각 자기 하위 줄만 가져간다`() {
        val md = """
            - **08:07** `뉴스` 첫 기록
                - 생각: 첫 생각
            - **09:00** `업무` 둘째 기록
                - 출처: 사내 메일
        """.trimIndent()

        val entries = JournalRepository.parseEntries(md)
        assertEquals(2, entries.size)
        assertEquals("첫 생각", entries[0].thought)
        assertNull(entries[0].source)
        assertEquals("사내 메일", entries[1].source)
        assertNull(entries[1].thought)
    }
}
