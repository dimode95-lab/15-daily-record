package com.dimo.dailyrecord

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.IsoFields
import org.json.JSONArray
import org.json.JSONObject

/**
 * 선택된 SAF 폴더(옵시디언 볼트의 Journal 폴더) 아래
 * YYYY-MM/YYYY-MM-DD.md 파일에 기록을 읽고 쓴다.
 */
object JournalRepository {

    private val monthFormat = DateTimeFormatter.ofPattern("yyyy-MM")
    private val dayFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /**
     * 기록을 저장하고, 실패하면 내용을 보관함에 넣어 나중에 다시 시도한다.
     * 저장에 실패해도 사용자가 입력한 내용은 절대 버리지 않는다.
     * 반환값은 파일에 바로 반영됐는지 여부.
     */
    @Synchronized
    fun saveEntry(context: Context, entry: Entry, date: LocalDate = LocalDate.now()): Boolean {
        rememberKeywords(context, entry.keywords)
        if (appendEntry(context, entry, date)) {
            flushPending(context)
            return true
        }
        val prefs = AppPrefs(context)
        prefs.pending = prefs.pending + encodePending(date, entry)
        return false
    }

    /** 알림 답장처럼 한 줄로 들어온 글에서 키워드와 "-> 생각"을 갈라낸다. */
    fun parseQuickInput(raw: String, time: LocalTime): Entry {
        val stub = "- **%02d:%02d** %s".format(time.hour, time.minute, raw.singleLine())
        return parseEntries(stub).firstOrNull()
            ?: Entry(time, raw.singleLine())
    }

    /** 보관 중인 기록을 다시 저장 시도. 남아 있는 개수를 반환. */
    @Synchronized
    fun flushPending(context: Context): Int {
        val prefs = AppPrefs(context)
        val queued = prefs.pending
        if (queued.isEmpty()) return 0
        val failed = queued.filter { item ->
            val (date, entry) = decodePending(item)
            // 형식이 깨진 항목은 영원히 재시도하지 않도록 버린다
            if (date == null || entry == null) false
            // 앞선 시도가 실제로는 저장됐는데 되읽기가 늦어 실패로 보였을 수 있다 —
            // 이미 같은 기록이 있으면 다시 쓰지 않고 대기열에서만 뺀다
            else if (readEntries(context, date).any { it.time == entry.time && it.text == entry.text }) false
            else !appendEntry(context, entry, date)
        }
        prefs.pending = failed
        return failed.size
    }

    private fun encodePending(date: LocalDate, entry: Entry): String = JSONObject().apply {
        put("date", date.toString())
        put("time", "%02d:%02d".format(entry.time.hour, entry.time.minute))
        put("text", entry.text)
        if (entry.keywords.isNotEmpty()) put("keywords", JSONArray(entry.keywords))
        entry.source?.let { put("source", it) }
        entry.thought?.let { put("thought", it) }
    }.toString()

    private fun decodePending(item: String): Pair<LocalDate?, Entry?> = runCatching {
        val o = JSONObject(item)
        val date = LocalDate.parse(o.getString("date"))
        val time = LocalTime.parse(o.getString("time"))
        val text = o.getString("text")
        if (text.isBlank()) return null to null
        val keywords = o.optJSONArray("keywords")
            ?.let { array -> List(array.length()) { array.getString(it) } }
            // 예전 형식(키워드 하나)으로 보관된 항목도 그대로 살려 읽는다
            ?: listOfNotNull(o.optString("keyword").takeIf { it.isNotBlank() })
        date to Entry(
            time = time,
            text = text,
            keywords = keywords,
            source = o.optString("source").takeIf { it.isNotBlank() },
            thought = o.optString("thought").takeIf { it.isNotBlank() }
        )
    }.getOrDefault(null to null)

    fun pendingCount(context: Context): Int = AppPrefs(context).pending.size

    /** 기록 한 건을 해당 날짜 파일 끝에 덧붙인다. 성공 여부 반환. */
    private fun appendEntry(context: Context, entry: Entry, date: LocalDate): Boolean {
        return try {
            val file = getOrCreateDayFile(context, date) ?: return false
            val existing = readText(context, file) ?: ""
            val needsLeadingNewline = existing.isNotEmpty() && !existing.endsWith("\n")
            val line = buildString {
                if (needsLeadingNewline) append('\n')
                append(entry.toMarkdown()).append('\n')
            }

            // 1차: append 모드("wa"). 로컬 저장소 제공자에서 가장 안전하고 빠르다.
            val appended = runCatching {
                context.contentResolver.openOutputStream(file.uri, "wa")?.use {
                    it.write(line.toByteArray(Charsets.UTF_8))
                } != null
            }.getOrDefault(false)

            // Google Drive 등 일부 제공자는 append를 무시하고 파일을 통째로 덮어쓰므로,
            // 쓴 내용을 반드시 되읽어 검증한다.
            if (appended && readText(context, file) == existing + line) return true

            // 2차: 전체 재작성("rwt" = 자르고 쓰기). 1차에서 잘려나갔더라도 원본까지 복구된다.
            val full = existing + line
            context.contentResolver.openOutputStream(file.uri, "rwt")?.use {
                it.write(full.toByteArray(Charsets.UTF_8))
            } ?: return false
            readText(context, file) == full
        } catch (e: Exception) {
            false
        }
    }

    private fun readText(context: Context, file: DocumentFile): String? = runCatching {
        context.contentResolver.openInputStream(file.uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        }
    }.getOrNull()

    private val entryPattern = Regex("""-\s+\*\*(\d{2}):(\d{2})\*\*\s*(.*)""")

    /**
     * 본문 맨 앞의 키워드 하나. 새 양식은 `뉴스`, 예전에 직접 쓰던 [뉴스] / [뉴스]_ 도 인식한다.
     * 여러 개면 `뉴스` `업무` 처럼 이어 붙고, [기록, 앱] 같은 쉼표 묶음도 갈라 읽는다.
     */
    private val leadingKeyword = Regex("""^(?:`([^`]+)`|\[([^\]]+)])\s*_?\s*""")

    /** 키워드로 볼 수 있는 최대 길이 — 기사 제목이 통째로 키워드가 되는 것을 막는다. */
    private const val KEYWORD_MAX_LENGTH = 12
    private const val KEYWORD_MAX_COUNT = 5

    /** 들여쓴 하위 줄 — "- 출처: …", "- 생각: …" */
    private val fieldPattern = Regex("""^\s+-\s*(출처|생각)\s*:\s*(.*)$""")

    /** 직접 쓰던 "본문 -> 생각" 표기도 생각 칸으로 갈라 읽는다. */
    private val thoughtArrow = Regex("""\s*->\s*""")

    /**
     * 기록 한 건. 본문(상황/원문)은 필수, 키워드·출처·생각은 있을 때만 쓴다.
     */
    data class Entry(
        val time: LocalTime,
        val text: String,
        val keywords: List<String> = emptyList(),
        val source: String? = null,
        val thought: String? = null
    ) {
        /** 옵시디언에 쓰는 마크다운. 비어 있는 칸은 줄 자체를 만들지 않는다. */
        fun toMarkdown(): String = buildString {
            append("- **%02d:%02d**".format(time.hour, time.minute))
            keywords.filter { it.isNotBlank() }.forEach {
                append(" `").append(it.trim()).append('`')
            }
            append(' ').append(text.singleLine())
            source?.takeIf { it.isNotBlank() }?.let { append("\n    - 출처: ").append(it.singleLine()) }
            thought?.takeIf { it.isNotBlank() }?.let { append("\n    - 생각: ").append(it.singleLine()) }
        }
    }

    /**
     * 본문 맨 앞에 붙은 키워드들을 떼어내 (키워드 목록, 남은 본문)으로 돌려준다.
     * `뉴스` `업무` 처럼 이어 쓴 것도, [기록, 앱] 처럼 쉼표로 묶은 것도 각각 갈라 읽는다.
     * 대괄호로 시작하는 기사 제목이 통째로 키워드가 되지 않도록 길이와 개수를 제한한다.
     */
    internal fun extractKeywords(body: String): Pair<List<String>, String> {
        val found = mutableListOf<String>()
        var rest = body
        while (found.size < KEYWORD_MAX_COUNT) {
            val match = leadingKeyword.find(rest)?.takeIf { it.range.first == 0 } ?: break
            val raw = match.groupValues[1].takeIf { it.isNotBlank() } ?: match.groupValues[2]
            val parts = raw.split(',', '，')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            // 하나라도 키워드로 보기엔 너무 길면 키워드가 아니라 본문으로 둔다
            if (parts.isEmpty() || parts.any { it.length > KEYWORD_MAX_LENGTH }) break
            found += parts
            rest = rest.substring(match.range.last + 1)
        }
        return found.distinct() to rest.trim()
    }

    /** 알림 답장에 줄바꿈이 섞여도 목록 항목이 깨지지 않도록 한 줄로 눌러준다. */
    private fun String.singleLine(): String =
        trim().replace(Regex("""\s*\R\s*"""), " ")

    /**
     * 해당 날짜의 "- **HH:mm** 내용" 라인을 파싱해 시간순으로 반환.
     * 같은 날짜 파일이 갈라져 있으면 모두 합쳐서 읽는다.
     */
    fun readEntries(context: Context, date: LocalDate = LocalDate.now()): List<Entry> =
        dayFiles(context, date)
            .mapNotNull { readText(context, it) }
            .flatMap(::parseEntries)
            .distinct()
            .sortedBy { it.time }

    /**
     * 기록 줄과 그 아래 들여쓴 출처·생각 줄을 하나로 묶어 읽는다.
     * 기록 줄이 아닌 내용(옵시디언에서 직접 쓴 글)은 그냥 지나친다.
     */
    internal fun parseEntries(content: String): List<Entry> {
        val result = mutableListOf<Entry>()
        var current: Entry? = null

        fun flush() {
            current?.let(result::add)
            current = null
        }

        content.lines().forEach { raw ->
            val field = fieldPattern.matchEntire(raw)
            if (field != null && current != null) {
                val (name, value) = field.destructured
                current = if (name == "출처") current!!.copy(source = value.trim())
                else current!!.copy(thought = value.trim())
                return@forEach
            }

            val m = entryPattern.matchEntire(raw.trim())
            if (m == null) {
                // 예전에 쓰던 "-> 생각" 만 있는 줄은 바로 위 기록의 생각으로 붙인다
                val loose = raw.trim()
                if (current != null && loose.startsWith("->")) {
                    val extra = loose.removePrefix("->").trim()
                    val merged = listOfNotNull(current!!.thought?.takeIf { it.isNotBlank() }, extra)
                        .joinToString(" ")
                    current = current!!.copy(thought = merged)
                } else if (loose.isNotEmpty()) {
                    flush()
                }
                return@forEach
            }

            flush()
            val (h, min, rest) = m.destructured
            val hour = h.toIntOrNull() ?: return@forEach
            val minute = min.toIntOrNull() ?: return@forEach
            if (hour !in 0..23 || minute !in 0..59) return@forEach

            val (keywords, withoutKeywords) = extractKeywords(rest.trim())
            var body = withoutKeywords
            // "본문 -> 생각" 표기 분리
            var thought: String? = null
            val split = thoughtArrow.split(body, limit = 2)
            if (split.size == 2) {
                body = split[0].trim()
                thought = split[1].trim().takeIf { it.isNotEmpty() }
            }
            current = Entry(LocalTime.of(hour, minute), body, keywords, null, thought)
        }
        flush()
        return result
    }

    /**
     * 입력창 칩에 쓸 키워드. 파일을 뒤지면 클라우드 왕복이 커지므로
     * 저장할 때마다 기기에 최근 순으로 쌓아둔 목록을 쓴다.
     */
    fun keywords(context: Context): List<String> = AppPrefs(context).keywords

    /** 칩 목록에 없는 키워드를 직접 추가한다. 이미 있으면 맨 앞으로 올린다. */
    fun addKeyword(context: Context, word: String) = rememberKeywords(context, listOf(word))

    /** 더 이상 안 쓰는 키워드를 칩 목록에서 뺀다. 이미 쓴 기록은 건드리지 않는다. */
    fun removeKeyword(context: Context, word: String) {
        val clean = word.trim()
        val prefs = AppPrefs(context)
        prefs.keywords = prefs.keywords.filterNot { it.equals(clean, true) }
    }

    private fun rememberKeywords(context: Context, words: List<String>) {
        val clean = words.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        val prefs = AppPrefs(context)
        val existing = prefs.keywords
        // 이미 있는 키워드는 자리를 옮기지 않는다. 칩 위치가 매번 바뀌면
        // 엄지로 익힌 자리가 무너져서 누를 때마다 다시 찾아야 한다.
        val fresh = clean.filterNot { word -> existing.any { it.equals(word, true) } }
        if (fresh.isEmpty()) return
        prefs.keywords = (fresh + existing).take(30)
    }

    // ── 할 일 (TODO/YYYY-MM-DD.md) ─────────────────────────────
    // 매일 밤 루틴이 그날 기록에서 새 할 일을 뽑고, 못 끝낸 것을 다음 날로 넘겨 만든다.
    // 앱은 읽고 체크만 한다. "- [ ]" ↔ "- [x]"가 옵시디언 체크박스와 그대로 호환된다.

    data class Todo(val text: String, val done: Boolean)

    private val todoPattern = Regex("""^-\s*\[([ xX])]\s*(.*)$""")

    /** 오늘 할 일 파일 이름. 예: "2026-08-16" */
    fun todayListId(date: LocalDate = LocalDate.now()): String = date.format(dayFormat)

    /** 예전에 쓰던 주간 파일 이름. 매일 목록으로 넘어오기 전 기록을 계속 읽기 위해 남겨둔다. */
    fun weekId(date: LocalDate = LocalDate.now()): String = "%04d-W%02d".format(
        date.get(IsoFields.WEEK_BASED_YEAR),
        date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
    )

    /**
     * 지금 쓸 할 일 파일. 오늘 것이 있으면 그것, 없으면 예전 주간 파일로 넘어간다.
     * 읽기와 체크가 반드시 같은 파일을 보도록 한 곳에서 정한다.
     */
    private fun activeTodoFiles(context: Context): List<DocumentFile> =
        todoFiles(context, todayListId()).ifEmpty { todoFiles(context, weekId()) }

    internal fun parseTodos(content: String): List<Todo> = content.lines().mapNotNull { line ->
        val m = todoPattern.matchEntire(line.trim()) ?: return@mapNotNull null
        val text = m.groupValues[2].trim()
        if (text.isEmpty()) return@mapNotNull null
        Todo(text, m.groupValues[1].equals("x", true))
    }

    /** 갈라진 형제 파일이 있어도 모두 합쳐 읽는다. 같은 문구는 한 번만. */
    fun readTodos(context: Context): List<Todo> =
        activeTodoFiles(context)
            .mapNotNull { readText(context, it) }
            .flatMap(::parseTodos)
            .distinctBy { it.text }

    /**
     * 할 일의 체크 상태를 **원하는 값으로 맞춘다**(뒤집기가 아님).
     *
     * 뒤집기 대신 목표 상태를 받는 이유: Google Drive는 쓰기 직후 되읽기가 밀릴 수 있어
     * 성공한 쓰기가 실패로 보일 때가 있는데, 그때 사용자가 다시 누르면 뒤집기 방식은
     * 방금 한 체크를 되돌려버린다. 목표 상태 방식은 몇 번을 눌러도 결과가 같다.
     *
     * 대상은 위치가 아니라 **문구로** 찾는다. 알림이 며칠 떠 있는 동안 옵시디언에서
     * 항목이 추가·삭제되면 위치가 밀려 엉뚱한 항목이 체크되기 때문이다.
     */
    @Synchronized
    fun setTodoDone(context: Context, text: String, done: Boolean): Boolean {
        val target = text.trim()
        if (target.isEmpty()) return false

        for (file in activeTodoFiles(context)) {
            val original = readText(context, file) ?: continue
            val lines = original.split("\n").toMutableList()
            val index = lines.indexOfFirst { line ->
                todoPattern.matchEntire(line.trim())?.groupValues?.get(2)?.trim() == target
            }
            if (index < 0) continue

            val alreadyDone = todoPattern.matchEntire(lines[index].trim())
                ?.groupValues?.get(1)?.equals("x", true) == true
            if (alreadyDone == done) return true // 이미 원하는 상태

            // 들여쓰기와 나머지 서식은 건드리지 않고 체크 문자만 바꾼다
            // (옵시디언에서 중첩 체크박스를 만들어 뒀을 수 있다)
            lines[index] = lines[index].replaceFirst(
                Regex("""\[[ xX]]"""),
                if (done) "[x]" else "[ ]"
            )
            return writeWholeFile(context, file, original, lines.joinToString("\n"))
        }
        return false
    }

    /**
     * 파일 전체를 다시 쓴다. 파괴적인 작업이라 세 겹으로 막는다.
     * 1) 쓰기 직전 다시 읽어, 그 사이 옵시디언·Drive 동기화로 바뀌었으면 덮어쓰지 않는다
     * 2) 쓴 뒤 되읽어 확인한다
     * 3) 예외가 나거나 내용이 잘린 흔적이 보이면 원본을 되써서 복구한다
     */
    private fun writeWholeFile(
        context: Context,
        file: DocumentFile,
        original: String,
        updated: String
    ): Boolean {
        if (readText(context, file) != original) return false // 남이 먼저 고쳤다

        return try {
            context.contentResolver.openOutputStream(file.uri, "rwt")?.use {
                it.write(updated.toByteArray(Charsets.UTF_8))
            } ?: return false

            when (val after = readText(context, file)) {
                updated -> true
                // 되읽기가 아직 안 따라왔거나 쓰기가 반영되지 않았다 — 파일은 온전하므로 그대로 둔다
                original -> false
                else -> {
                    restore(context, file, original, after)
                    false
                }
            }
        } catch (e: Exception) {
            // truncate 뒤 중단됐을 수 있다
            restore(context, file, original, readText(context, file))
            false
        }
    }

    /** 파일이 잘린 것으로 보이면 원본을 되써서 되살린다. */
    private fun restore(context: Context, file: DocumentFile, original: String, after: String?) {
        val looksTruncated = after == null || after.length < original.length
        if (!looksTruncated) return
        runCatching {
            context.contentResolver.openOutputStream(file.uri, "rwt")?.use {
                it.write(original.toByteArray(Charsets.UTF_8))
            }
        }
    }

    private fun todoFiles(context: Context, listId: String): List<DocumentFile> {
        val root = rootDir(context) ?: return emptyList()
        val dirPattern = siblingPattern("TODO", "")
        val filePattern = siblingPattern(listId, ".md")
        return root.listFiles()
            .filter { it.isDirectory && it.name?.let(dirPattern::matches) == true }
            .sortedBy { it.name != "TODO" }
            .flatMap { dir ->
                dir.listFiles().filter { it.isFile && it.name?.let(filePattern::matches) == true }
            }
            .sortedBy { it.name != "$listId.md" }
    }

    fun hasValidFolder(context: Context): Boolean = rootDir(context) != null

    /** 설정 화면에 보여줄 저장 폴더 이름. */
    fun folderName(context: Context): String? = rootDir(context)?.name

    /**
     * 기록 한 줄의 내용을 바꾼다. 파일의 나머지 내용(옵시디언에서 직접 쓴 글 등)은 그대로 둔다.
     */
    @Synchronized
    fun updateEntry(context: Context, date: LocalDate, target: Entry, updated: Entry): Boolean {
        rememberKeywords(context, updated.keywords)
        return rewriteBlock(context, date, target) { updated.toMarkdown().split("\n") }
    }

    /** 기록 한 건을 지운다. 딸린 출처·생각 줄도 함께 지운다. */
    @Synchronized
    fun deleteEntry(context: Context, date: LocalDate, target: Entry): Boolean =
        rewriteBlock(context, date, target) { emptyList() }

    /**
     * target 기록이 차지한 줄 범위(기록 줄 + 딸린 출처·생각 줄)를 통째로 갈아끼운다.
     * 파일의 나머지 내용(옵시디언에서 직접 쓴 글 등)은 건드리지 않는다.
     */
    private fun rewriteBlock(
        context: Context,
        date: LocalDate,
        target: Entry,
        replacement: () -> List<String>
    ): Boolean {
        for (file in dayFiles(context, date)) {
            val content = readText(context, file) ?: continue
            val lines = content.split("\n")
            val start = lines.indexOfFirst { line ->
                val m = entryPattern.matchEntire(line.trim()) ?: return@indexOfFirst false
                parseEntries(line.trim()).firstOrNull()?.let {
                    it.time == target.time && it.text == target.text
                } == true && m.groupValues.isNotEmpty()
            }
            if (start < 0) continue

            // 딸린 하위 줄과 예전 "-> 생각" 줄까지 한 덩어리로 본다
            var end = start + 1
            while (end < lines.size) {
                val line = lines[end]
                if (fieldPattern.matchEntire(line) != null || line.trim().startsWith("->")) end++ else break
            }

            val rebuilt = lines.subList(0, start) + replacement() + lines.subList(end, lines.size)
            return runCatching {
                val text = rebuilt.joinToString("\n")
                context.contentResolver.openOutputStream(file.uri, "rwt")?.use {
                    it.write(text.toByteArray(Charsets.UTF_8))
                } ?: return false
                readText(context, file) == text
            }.getOrDefault(false)
        }
        return false
    }

    /**
     * 달력용 — 해당 월의 날짜별 기록 개수.
     * 파일 하나하나를 열어야 하므로 호출한 쪽에서 IO 스레드로 돌리고 결과를 캐시할 것.
     */
    fun monthCounts(context: Context, month: YearMonth): Map<LocalDate, Int> {
        // 갈라진 파일이 있어도 날짜별로 하나로 합쳐서 센다
        val perDate = mutableMapOf<LocalDate, MutableSet<Entry>>()
        monthDirs(context, month.format(monthFormat)).forEach { dir ->
            dir.listFiles().forEach { doc ->
                val name = doc.name ?: return@forEach
                if (!doc.isFile || !name.endsWith(".md")) return@forEach
                val base = name.removeSuffix(".md").replace(Regex(""" \(\d+\)$"""), "")
                val date = runCatching { LocalDate.parse(base, dayFormat) }.getOrNull() ?: return@forEach
                if (YearMonth.from(date) != month) return@forEach
                val content = readText(context, doc) ?: return@forEach
                perDate.getOrPut(date) { mutableSetOf() }.addAll(parseEntries(content))
            }
        }
        return perDate.filterValues { it.isNotEmpty() }.mapValues { it.value.size }
    }

    private fun rootDir(context: Context): DocumentFile? {
        val uri = AppPrefs(context).treeUri ?: return null
        return DocumentFile.fromTreeUri(context, uri)?.takeIf { it.canWrite() }
    }

    /**
     * 같은 이름의 폴더/파일이 여러 개 생길 수 있다.
     * Google Drive 제공자는 목록이 즉시 반영되지 않아서, 이미 있는 파일을 못 찾고 새로 만들면
     * "2026-08-10 (1).md" 같은 형제 파일이 생긴다. 한번 갈라지면 한쪽 기록이 앱에서 사라져 보이므로
     * 읽을 때는 형제를 모두 합치고, 쓸 때는 항상 같은 한 곳을 고른다.
     */
    private fun siblingPattern(base: String, suffix: String) =
        Regex("""^${Regex.escape(base)}(?: \(\d+\))?${Regex.escape(suffix)}$""")

    private fun monthDirs(context: Context, month: String): List<DocumentFile> {
        val root = rootDir(context) ?: return emptyList()
        val pattern = siblingPattern(month, "")
        return root.listFiles()
            .filter { it.isDirectory && it.name?.let(pattern::matches) == true }
            .sortedBy { it.name != month } // 정확한 이름을 먼저
    }

    private fun dayFiles(context: Context, date: LocalDate): List<DocumentFile> {
        val base = date.format(dayFormat)
        val exact = "$base.md"
        val pattern = siblingPattern(base, ".md")
        return monthDirs(context, date.format(monthFormat)).flatMap { dir ->
            dir.listFiles().filter { it.isFile && it.name?.let(pattern::matches) == true }
        }.sortedBy { it.name != exact }
    }

    /** 그날 기록을 쓸 파일 하나. 이미 있으면 절대 새로 만들지 않는다. */
    private fun getOrCreateDayFile(context: Context, date: LocalDate): DocumentFile? {
        dayFiles(context, date).firstOrNull()?.let { return it }
        val root = rootDir(context) ?: return null
        val monthName = date.format(monthFormat)
        val monthDir = monthDirs(context, monthName).firstOrNull()
            ?: root.createDirectory(monthName)
            ?: return null
        return monthDir.createFile("text/markdown", "${date.format(dayFormat)}.md")
    }
}
