package com.dimo.dailyrecord

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dimo.dailyrecord.ui.CalendarScreen
import com.dimo.dailyrecord.ui.Paper
import com.dimo.dailyrecord.ui.SettingsScreen
import com.dimo.dailyrecord.ui.TodayScreen
import com.dimo.dailyrecord.ui.TodoScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.createChannel(this)
        setContent {
            MaterialTheme {
                DailyRecordApp()
            }
        }
    }
}

private enum class Screen { Today, Settings, Calendar, Todo }

/** 이미 적힌 글 뒤에 말한 내용을 이어 붙인다. */
private fun joinSpoken(base: String, spoken: String): String =
    listOf(base.trim(), spoken.trim()).filter { it.isNotEmpty() }.joinToString(" ")

@Composable
fun DailyRecordApp() {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val keyboard = LocalSoftwareKeyboardController.current

    var screen by remember { mutableStateOf(Screen.Today) }
    var folderPicked by remember { mutableStateOf(prefs.treeUri != null) }
    var date by remember { mutableStateOf(LocalDate.now()) }

    var enabled by remember { mutableStateOf(prefs.enabled) }
    var startHour by remember { mutableIntStateOf(prefs.startHour) }
    var endHour by remember { mutableIntStateOf(prefs.endHour) }
    var skipWeekend by remember { mutableStateOf(prefs.skipWeekend) }
    var showEmptyHours by remember { mutableStateOf(prefs.showEmptyHours) }
    var showHandwriting by remember { mutableStateOf(prefs.showHandwriting) }

    var entries by remember { mutableStateOf(listOf<JournalRepository.Entry>()) }
    var pendingCount by remember { mutableIntStateOf(0) }
    var inputText by remember { mutableStateOf("") }
    var inputKeywords by remember { mutableStateOf(listOf<String>()) }
    var inputSource by remember { mutableStateOf("") }
    var inputThought by remember { mutableStateOf("") }
    var detailOpen by remember { mutableStateOf(false) }
    var keywords by remember { mutableStateOf(JournalRepository.keywords(context)) }
    var saving by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    // 말하기 시작한 시점의 글. 인식 중인 문장을 여기에 이어 붙여 보여준다.
    var dictationBase by remember { mutableStateOf("") }
    val voice = remember { VoiceDictation(context) }
    var canExact by remember { mutableStateOf(AlarmScheduler.canScheduleExact(context)) }
    var folderName by remember { mutableStateOf<String?>(null) }

    var todos by remember { mutableStateOf(listOf<JournalRepository.Todo>()) }

    var month by remember { mutableStateOf(YearMonth.now()) }
    var monthCounts by remember { mutableStateOf(mapOf<LocalDate, Int>()) }
    var monthLoading by remember { mutableStateOf(false) }
    var calendarDate by remember { mutableStateOf(LocalDate.now()) }
    var calendarEntries by remember { mutableStateOf(listOf<JournalRepository.Entry>()) }

    fun reloadDay() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val remaining = JournalRepository.flushPending(context)
                Triple(remaining, JournalRepository.readEntries(context, date), JournalRepository.folderName(context))
            }
            pendingCount = loaded.first
            entries = loaded.second
            folderName = loaded.third
            canExact = AlarmScheduler.canScheduleExact(context)
        }
    }

    fun reloadTodos() {
        scope.launch {
            todos = withContext(Dispatchers.IO) { JournalRepository.readTodos(context) }
        }
    }

    fun reloadMonth() {
        monthLoading = true
        scope.launch {
            monthCounts = withContext(Dispatchers.IO) { JournalRepository.monthCounts(context, month) }
            monthLoading = false
        }
    }

    fun reloadCalendarDay() {
        scope.launch {
            calendarEntries = withContext(Dispatchers.IO) {
                JournalRepository.readEntries(context, calendarDate)
            }
        }
    }

    fun rescheduleAlarms() {
        if (prefs.enabled) AlarmScheduler.scheduleNext(context) else AlarmScheduler.cancel(context)
    }

    // 앱으로 돌아올 때마다 오늘 기록을 다시 읽고, 사라졌을지 모를 알람을 다시 건다
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reloadDay()
                if (prefs.enabled && prefs.treeUri != null) AlarmScheduler.scheduleNext(context)
                // 시간별 알림을 꺼두면 매시 알람이 없으므로, 앱을 열 때도 이번 주 할 일을 확인한다
                if (prefs.treeUri != null) {
                    scope.launch {
                        withContext(Dispatchers.IO) { TodoNotifier.postIfNewDay(context) }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(date) { reloadDay() }
    LaunchedEffect(screen) { if (screen == Screen.Todo) reloadTodos() }
    LaunchedEffect(month, screen) { if (screen == Screen.Calendar) reloadMonth() }
    LaunchedEffect(calendarDate, screen) { if (screen == Screen.Calendar) reloadCalendarDay() }

    // ── 말로 적기
    DisposableEffect(voice) {
        voice.onListeningChange = { listening = it }
        voice.onPartial = { partial ->
            inputText = joinSpoken(dictationBase, partial)
        }
        voice.onFinal = { final ->
            dictationBase = joinSpoken(dictationBase, final)
            inputText = dictationBase
        }
        voice.onError = { message ->
            scope.launch { snackbar.showSnackbar(message) }
        }
        onDispose { voice.destroy() }
    }

    fun startDictation() {
        dictationBase = inputText.trim()
        voice.start()
    }

    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startDictation()
        else scope.launch { snackbar.showSnackbar("마이크 권한을 허용하면 말로 적을 수 있어요") }
    }

    fun toggleDictation() {
        // 켜져 있는지는 인식기에게 직접 묻는다
        if (voice.isListening) {
            voice.stop()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) startDictation() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
            prefs.treeUri = uri
            folderPicked = true
            rescheduleAlarms()
            reloadDay()
        }
    }

    fun submit() {
        val text = inputText.trim()
        if (text.isEmpty() || saving) return
        saving = true
        if (listening) voice.stop() // 저장했는데 계속 듣고 있으면 다음 말이 엉뚱하게 붙는다
        dictationBase = ""
        keyboard?.hide()
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                // 칩으로 키워드를 고르지 않았어도 "[뉴스] …" 나 "… -> 생각" 처럼 적으면 알아서 갈라진다
                val parsed = JournalRepository.parseQuickInput(text, LocalTime.now())
                JournalRepository.saveEntry(
                    context,
                    parsed.copy(
                        // 칩으로 고른 것과 본문에 직접 쓴 것을 합친다
                        keywords = (inputKeywords + parsed.keywords).distinct(),
                        source = inputSource.trim().takeIf { it.isNotEmpty() },
                        thought = inputThought.trim().takeIf { it.isNotEmpty() } ?: parsed.thought
                    ),
                    LocalDate.now()
                )
            }
            saving = false
            inputText = ""
            inputSource = ""
            inputThought = ""
            inputKeywords = emptyList()
            detailOpen = false
            keywords = JournalRepository.keywords(context)
            reloadDay()
            if (!ok) snackbar.showSnackbar("볼트에 저장하지 못해 보관했어요. 연결되면 자동 저장됩니다")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = Paper.bg
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Paper.bg)
        ) {
            if (!folderPicked) {
                FolderIntro { folderPicker.launch(null) }
            } else when (screen) {
                Screen.Today -> TodayScreen(
                    date = date,
                    entries = entries,
                    startHour = startHour,
                    endHour = endHour,
                    showEmptyHours = showEmptyHours,
                    showHandwriting = showHandwriting,
                    pendingCount = pendingCount,
                    inputText = inputText,
                    selectedKeywords = inputKeywords,
                    source = inputSource,
                    thought = inputThought,
                    keywords = keywords,
                    detailOpen = detailOpen,
                    saving = saving,
                    listening = listening,
                    onMicToggle = { toggleDictation() },
                    onInputChange = { inputText = it },
                    onKeywordToggle = { word ->
                        inputKeywords =
                            if (inputKeywords.any { it.equals(word, true) })
                                inputKeywords.filterNot { it.equals(word, true) }
                            else inputKeywords + word
                    },
                    onAddKeyword = { word ->
                        JournalRepository.addKeyword(context, word)
                        keywords = JournalRepository.keywords(context)
                        // 방금 만든 키워드를 바로 골라둔다
                        val clean = word.trim()
                        if (inputKeywords.none { it.equals(clean, true) }) {
                            inputKeywords = inputKeywords + clean
                        }
                    },
                    onRemoveKeyword = { word ->
                        JournalRepository.removeKeyword(context, word)
                        keywords = JournalRepository.keywords(context)
                        inputKeywords = inputKeywords.filterNot { it.equals(word, true) }
                    },
                    onSourceChange = { inputSource = it },
                    onThoughtChange = { inputThought = it },
                    onDetailToggle = { detailOpen = !detailOpen },
                    onSubmit = { submit() },
                    onDateChange = { date = it },
                    onEdit = { entry, updated ->
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                JournalRepository.updateEntry(context, date, entry, updated)
                            }
                            keywords = JournalRepository.keywords(context)
                            reloadDay()
                            if (!ok) snackbar.showSnackbar("고치지 못했어요. 파일이 바뀌었을 수 있어요")
                        }
                    },
                    onDelete = { entry ->
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                JournalRepository.deleteEntry(context, date, entry)
                            }
                            reloadDay()
                            if (!ok) snackbar.showSnackbar("지우지 못했어요. 파일이 바뀌었을 수 있어요")
                        }
                    },
                    onOpenCalendar = {
                        month = YearMonth.from(date)
                        calendarDate = date
                        screen = Screen.Calendar
                    },
                    onOpenTodo = { screen = Screen.Todo },
                    onOpenSettings = { screen = Screen.Settings }
                )

                Screen.Todo -> TodoScreen(
                    day = JournalRepository.todayListId(),
                    todos = todos,
                    onToggle = { todo ->
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                val changed =
                                    JournalRepository.setTodoDone(context, todo.text, !todo.done)
                                // 알림·위젯의 체크 상태도 함께 맞춘다
                                if (changed) TodoNotifier.refreshIfShowing(context)
                                changed
                            }
                            reloadTodos()
                            if (!ok) snackbar.showSnackbar("체크하지 못했어요. 파일이 바뀌었을 수 있어요")
                        }
                    },
                    onBack = { screen = Screen.Today }
                )

                Screen.Settings -> SettingsScreen(
                    enabled = enabled,
                    startHour = startHour,
                    endHour = endHour,
                    skipWeekend = skipWeekend,
                    showEmptyHours = showEmptyHours,
                    showHandwriting = showHandwriting,
                    folderName = folderName,
                    folderConnected = folderName != null,
                    canScheduleExact = canExact,
                    onEnabledChange = {
                        enabled = it; prefs.enabled = it; rescheduleAlarms()
                    },
                    onHoursChange = { s, e ->
                        startHour = s; endHour = e
                        prefs.startHour = s; prefs.endHour = e
                        rescheduleAlarms()
                    },
                    onSkipWeekendChange = {
                        skipWeekend = it; prefs.skipWeekend = it; rescheduleAlarms()
                    },
                    onShowEmptyHoursChange = { showEmptyHours = it; prefs.showEmptyHours = it },
                    onShowHandwritingChange = { showHandwriting = it; prefs.showHandwriting = it },
                    onPickFolder = { folderPicker.launch(null) },
                    onTestNotification = {
                        NotificationHelper.showHourlyNotification(context, LocalTime.now().hour)
                    },
                    onOpenExactAlarmSettings = {
                        if (Build.VERSION.SDK_INT >= 31) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        }
                    },
                    onBack = { screen = Screen.Today }
                )

                Screen.Calendar -> CalendarScreen(
                    month = month,
                    counts = monthCounts,
                    loading = monthLoading,
                    selectedDate = calendarDate,
                    selectedEntries = calendarEntries,
                    onMonthChange = { month = it },
                    onSelectDate = { calendarDate = it },
                    onOpenDate = {
                        date = it
                        screen = Screen.Today
                    },
                    onBack = { screen = Screen.Today }
                )
            }
        }
    }
}

@Composable
private fun FolderIntro(onPick: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "하루를 한 시간씩 남겨요",
            fontSize = 24.sp,
            color = Paper.ink
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "옵시디언 볼트에서 기록을 모아둘 폴더를 골라주세요.\n그 안에 YYYY-MM 폴더와 날짜별 파일이 만들어져요.",
            fontSize = 15.sp,
            lineHeight = 23.sp,
            color = Paper.inkSoft
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onPick,
            colors = ButtonDefaults.buttonColors(
                containerColor = Paper.accent,
                contentColor = Paper.bg
            )
        ) {
            Text("폴더 선택")
        }
    }
}
