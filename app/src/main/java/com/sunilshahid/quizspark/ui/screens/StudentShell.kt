package com.sunilshahid.quizspark.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import com.sunilshahid.quizspark.ui.components.McqCardView
import com.sunilshahid.quizspark.ui.components.ScorecardScreen
import com.sunilshahid.quizspark.ui.components.StreakCelebrationBanner
import com.sunilshahid.quizspark.ui.components.formatDuration
import com.sunilshahid.quizspark.ui.components.isStreakMilestone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MainTab { STUDY, SPARKLY, PROGRESS, ADMIN }
private enum class StudyStage { MODE, ASSIGNED, FILTERS, COUNT, SESSION, RESULTS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StudentShell(
    api: QuizSparkApi,
    learner: Learner,
    admin: AdminUser?,
    darkMode: Boolean,
    onToggleDark: () -> Unit,
    onSwitchAccount: () -> Unit,
    onOpenAdmin: () -> Unit,
    onAdminAuthenticated: (AdminUser) -> Unit
) {
    var tab by remember { mutableStateOf(MainTab.STUDY) }
    var stage by remember { mutableStateOf(StudyStage.MODE) }
    var studyMode by remember { mutableStateOf("practice") } // "practice" | "test"

    var meta by remember { mutableStateOf(MetaData()) }
    var publishedInfo by remember { mutableStateOf(PublishedTestsResponse()) }
    var streak by remember { mutableIntStateOf(learner.currentStreak) }

    // Filter + Count + Timer state (shared across Practice & Self-Test just like web StudyPage)
    var book by remember { mutableStateOf("ALL") }
    var unit by remember { mutableStateOf("ALL") }
    var chapter by remember { mutableStateOf("ALL") }
    var topic by remember { mutableStateOf("ALL") }
    var selectedTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var matchingCount by remember { mutableIntStateOf(0) }
    var loadingCount by remember { mutableStateOf(false) }

    var countMode by remember { mutableStateOf("20") } // "10"|"20"|"30"|"50"|"ALL"|"CUSTOM"
    var customCount by remember { mutableStateOf("") }
    var timerType by remember { mutableStateOf("none") } // "none"|"per_q"|"total"
    var secPerQ by remember { mutableIntStateOf(60) }
    var totalMin by remember { mutableStateOf("30") }
    var starting by remember { mutableStateOf(false) }
    var setupError by remember { mutableStateOf("") }

    // Active Focus Session state
    var activeSessionId by remember { mutableIntStateOf(0) }
    var activePublishedTitle by remember { mutableStateOf("") }
    var questions by remember { mutableStateOf<List<McqItem>>(emptyList()) }
    var currentIdx by remember { mutableIntStateOf(0) }
    var answers by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var practiceResults by remember { mutableStateOf<Map<Int, PracticeAnswerResult>>(emptyMap()) }
    var flaggedIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var showCancelDialog by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }

    var elapsedSec by remember { mutableIntStateOf(0) }
    var remainingSec by remember { mutableStateOf<Int?>(null) }
    var sessionRunStreak by remember { mutableIntStateOf(0) }
    var maxSessionStreak by remember { mutableIntStateOf(0) }
    var celebrationStreak by remember { mutableStateOf<Int?>(null) }

    // End-of-session scorecard
    var sessionResult by remember { mutableStateOf<SessionResult?>(null) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { api.getMeta() }.onSuccess {
            meta = it
            matchingCount = it.totalMcqs
        }
    }

    LaunchedEffect(stage, tab) {
        if (tab == MainTab.STUDY && (stage == StudyStage.MODE || stage == StudyStage.ASSIGNED)) {
            runCatching { api.getPublishedTestsInfo() }.onSuccess { publishedInfo = it }
        }
    }

    // Live matching MCQ count whenever filters change
    LaunchedEffect(book, unit, chapter, topic, selectedTags) {
        loadingCount = true
        runCatching { api.countMcqs(book, unit, chapter, topic, selectedTags) }
            .onSuccess { matchingCount = it }
        loadingCount = false
    }

    fun computeInitialSeconds(qCount: Int): Int? = when (timerType) {
        "per_q" -> qCount * secPerQ
        "total" -> (totalMin.toIntOrNull()?.coerceAtLeast(1) ?: 30) * 60
        else -> null
    }

    fun launchSession(
        qList: List<McqItem>,
        targetMode: String,
        newSessionId: Int = 0,
        customDurationSec: Int? = null,
        useCustomDuration: Boolean = false,
        titleLabel: String = ""
    ) {
        studyMode = targetMode
        questions = qList
        activeSessionId = newSessionId
        activePublishedTitle = titleLabel
        currentIdx = 0
        answers = emptyMap()
        practiceResults = emptyMap()
        flaggedIds = emptySet()
        showCancelDialog = false
        elapsedSec = 0
        sessionRunStreak = 0
        maxSessionStreak = 0
        celebrationStreak = null
        sessionResult = null
        remainingSec = if (useCustomDuration) customDurationSec else computeInitialSeconds(qList.size)
        stage = StudyStage.SESSION
    }

    fun finishPractice() {
        showCancelDialog = false
        val review = questions.mapNotNull { q ->
            val res = practiceResults[q.id] ?: return@mapNotNull null
            SessionReviewItem(
                mcq = q.copy(correctOption = res.correctOption, explanation = res.explanation),
                selectedOption = answers[q.id] ?: "",
                isCorrect = res.isCorrect,
                correctOption = res.correctOption,
                explanation = res.explanation
            )
        }
        if (review.isEmpty()) {
            stage = StudyStage.MODE
            return
        }
        val correctCount = review.count { it.isCorrect }
        val total = review.size
        val acc = if (total > 0) (correctCount * 100) / total else 0
        val chapBreakdown = review.groupBy { it.mcq.chapter.ifBlank { "General" } }.map { (ch, list) ->
            val right = list.count { it.isCorrect }
            ChapterBreakdownItem(ch, list.size, right, if (list.isNotEmpty()) (right * 100) / list.size else 0)
        }
        sessionResult = SessionResult(
            mode = "practice",
            title = "",
            totalQuestions = total,
            correctCount = correctCount,
            wrongCount = total - correctCount,
            accuracy = acc,
            bestStreakInSession = maxSessionStreak,
            timeTakenSec = elapsedSec,
            chapterBreakdown = chapBreakdown,
            review = review
        )
        stage = StudyStage.RESULTS
    }

    fun finishTest() {
        showCancelDialog = false
        if (answers.isEmpty()) {
            stage = StudyStage.MODE
            return
        }
        submitting = true
        scope.launch {
            runCatching {
                api.submitTest(activeSessionId, answers, elapsedSec, activePublishedTitle)
            }.onSuccess { res ->
                sessionResult = res
                stage = StudyStage.RESULTS
            }.onFailure {
                setupError = it.message ?: "Failed to submit test"
            }
            submitting = false
        }
    }

    // Live session clock + countdown timer (auto-finishes at 0!)
    LaunchedEffect(stage) {
        if (stage != StudyStage.SESSION) return@LaunchedEffect
        while (stage == StudyStage.SESSION) {
            delay(1000)
            elapsedSec += 1
            val rem = remainingSec
            if (rem != null) {
                if (rem <= 1) {
                    remainingSec = 0
                    if (!submitting) {
                        if (studyMode == "test") finishTest() else finishPractice()
                    }
                    break
                } else {
                    remainingSec = rem - 1
                }
            }
        }
    }

    // Full-screen Focus Mode for Active Session
    if (tab == MainTab.STUDY && stage == StudyStage.SESSION && questions.isNotEmpty()) {
        val currentQ = questions[currentIdx]
        val answeredCount = answers.size
        val practiceRightCount = practiceResults.values.count { it.isCorrect }
        val rawProgress = if (questions.isNotEmpty()) answeredCount.toFloat() / questions.size.toFloat() else 0f
        val animatedProgress by animateFloatAsState(
            targetValue = rawProgress.coerceIn(0f, 1f),
            animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
            label = "session_wavy_progress"
        )

        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            TextButton(onClick = {
                                if (answeredCount == 0) stage = StudyStage.MODE
                                else showCancelDialog = true
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Cancel", fontWeight = FontWeight.SemiBold)
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = if (studyMode == "test") Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            activePublishedTitle.isNotBlank() -> "ASSIGNED"
                                            studyMode == "test" -> "TEST"
                                            else -> "PRACTICE"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                remainingSec?.let { rem ->
                                    Surface(
                                        color = if (rem <= 60) Color(0xFFE11D48) else Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "⏱ ${formatDuration(rem)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (rem <= 60) Color.White else Color(0xFFB45309),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        },
                        actions = {
                            if (studyMode == "practice") {
                                Surface(
                                    color = Color(0xFFDCFCE7),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "✓ $practiceRightCount",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF166534),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    color = Color(0xFFFFEDD5),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "🔥 $sessionRunStreak",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFC2410C),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                            } else {
                                val isFlagged = flaggedIds.contains(currentQ.id)
                                FilterChip(
                                    selected = isFlagged,
                                    onClick = {
                                        flaggedIds = if (isFlagged) flaggedIds - currentQ.id else flaggedIds + currentQ.id
                                    },
                                    label = { Text(if (isFlagged) "Flagged" else "Flag") },
                                    leadingIcon = { Icon(Icons.Rounded.Flag, null, Modifier.size(16.dp)) }
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                        }
                    )
                    LinearWavyProgressIndicator(
                        progress = { animatedProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (studyMode == "practice") {
                    StreakCelebrationBanner(
                        streak = celebrationStreak,
                        learnerName = learner.name,
                        totalRight = practiceRightCount,
                        onDismiss = { celebrationStreak = null }
                    )
                }

                McqCardView(
                    mcq = currentQ,
                    questionNumber = currentIdx + 1,
                    totalQuestions = questions.size,
                    selectedOption = answers[currentQ.id],
                    result = if (studyMode == "practice") practiceResults[currentQ.id] else null,
                    disabled = submitting,
                    onSelect = { opt ->
                        if (studyMode == "test") {
                            answers = answers + (currentQ.id to opt)
                        } else {
                            if (practiceResults.containsKey(currentQ.id) || submitting) return@McqCardView
                            answers = answers + (currentQ.id to opt)
                            submitting = true
                            scope.launch {
                                runCatching { api.submitPracticeAnswer(currentQ.id, opt) }
                                    .onSuccess { res ->
                                        practiceResults = practiceResults + (currentQ.id to res)
                                        streak = res.currentStreak
                                        if (res.isCorrect) {
                                            sessionRunStreak += 1
                                            if (sessionRunStreak > maxSessionStreak) maxSessionStreak = sessionRunStreak
                                            if (isStreakMilestone(sessionRunStreak)) {
                                                celebrationStreak = sessionRunStreak
                                            }
                                        } else {
                                            sessionRunStreak = 0
                                            celebrationStreak = null
                                        }
                                    }
                                submitting = false
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (currentIdx > 0) currentIdx -= 1 },
                        enabled = currentIdx > 0,
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.ArrowBack, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Previous")
                    }

                    if (currentIdx < questions.size - 1) {
                        Button(
                            onClick = { currentIdx += 1 },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text("Next", fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.ArrowForward, null, Modifier.size(18.dp))
                        }
                    } else {
                        Button(
                            onClick = { if (studyMode == "test") finishTest() else finishPractice() },
                            enabled = !submitting,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(52.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Send, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (studyMode == "test") "Submit Test" else "Finish & Score",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (showCancelDialog) {
                AlertDialog(
                    onDismissRequest = { showCancelDialog = false },
                    title = {
                        Text(
                            text = "Leave this ${if (studyMode == "test") "test" else "session"}?",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    text = {
                        Text("You've answered $answeredCount of ${questions.size} questions so far.")
                    },
                    confirmButton = {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                            onClick = { if (studyMode == "test") finishTest() else finishPractice() }
                        ) {
                            Text(if (studyMode == "test") "Submit & View Score" else "Finish & View Score")
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = {
                                    showCancelDialog = false
                                    stage = StudyStage.MODE
                                }
                            ) {
                                Text("Cancel & Go Home", color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { showCancelDialog = false }) {
                                Text("Keep Studying")
                            }
                        }
                    }
                )
            }
        }
        return
    }

    // Full-screen End-of-Session Scorecard (matches web StudyPage Step 5)
    if (tab == MainTab.STUDY && stage == StudyStage.RESULTS && sessionResult != null) {
        val res = sessionResult!!
        ScorecardScreen(
            results = res,
            flaggedIds = flaggedIds,
            isPublishedTest = activePublishedTitle.isNotBlank(),
            onRetryMissed = {
                val missed = res.review.filter { !it.isCorrect }.map { it.mcq }
                if (missed.isNotEmpty()) {
                    launchSession(missed, "practice", newSessionId = 0, customDurationSec = null, useCustomDuration = true)
                }
            },
            onBackHome = {
                sessionResult = null
                stage = StudyStage.MODE
            }
        )
        return
    }

    // Main App Chrome (TopAppBar + 3-Tab Bottom Navigation: Study | Progress | Admin)
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF0EA5E9))
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("QuizSpark", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "@${learner.username}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onToggleDark) {
                        Icon(if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = "Theme")
                    }
                    IconButton(onClick = onSwitchAccount) {
                        Icon(Icons.Rounded.Logout, contentDescription = "Sign Out")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == MainTab.STUDY,
                    onClick = { tab = MainTab.STUDY },
                    icon = { Icon(Icons.Rounded.AutoAwesome, null) },
                    label = { Text("Study") }
                )
                NavigationBarItem(
                    selected = tab == MainTab.SPARKLY,
                    onClick = { tab = MainTab.SPARKLY },
                    icon = { Icon(Icons.Rounded.SmartToy, null) },
                    label = { Text("Sparkly") }
                )
                NavigationBarItem(
                    selected = tab == MainTab.PROGRESS,
                    onClick = { tab = MainTab.PROGRESS },
                    icon = { Icon(Icons.Rounded.BarChart, null) },
                    label = { Text("Progress") }
                )
                NavigationBarItem(
                    selected = tab == MainTab.ADMIN,
                    onClick = {
                        if (admin != null) onOpenAdmin() else tab = MainTab.ADMIN
                    },
                    icon = { Icon(Icons.Rounded.Shield, null) },
                    label = { Text("Admin") }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (tab) {
                MainTab.STUDY -> when (stage) {
                    StudyStage.MODE -> StudyModeHome(
                        learner = learner,
                        meta = meta,
                        publishedInfo = publishedInfo,
                        starting = starting,
                        onChoosePractice = {
                            studyMode = "practice"
                            stage = StudyStage.FILTERS
                        },
                        onChooseSelfTest = {
                            studyMode = "test"
                            stage = StudyStage.FILTERS
                        },
                        onOpenAssigned = { stage = StudyStage.ASSIGNED },
                        onStartPublishedTest = { pt ->
                            starting = true
                            scope.launch {
                                runCatching { api.startPublishedTest(pt.id) }
                                    .onSuccess { (sid, mins, mcqs) ->
                                        if (mcqs.isNotEmpty()) {
                                            launchSession(
                                                qList = mcqs,
                                                targetMode = "test",
                                                newSessionId = sid,
                                                customDurationSec = if (mins > 0) mins * 60 else null,
                                                useCustomDuration = true,
                                                titleLabel = pt.title
                                            )
                                        }
                                    }
                                starting = false
                            }
                        }
                    )

                    StudyStage.ASSIGNED -> AssignedTestsScreen(
                        publishedInfo = publishedInfo,
                        starting = starting,
                        onBack = { stage = StudyStage.MODE },
                        onStartTest = { pt ->
                            starting = true
                            scope.launch {
                                runCatching { api.startPublishedTest(pt.id) }
                                    .onSuccess { (sid, mins, mcqs) ->
                                        if (mcqs.isNotEmpty()) {
                                            launchSession(
                                                qList = mcqs,
                                                targetMode = "test",
                                                newSessionId = sid,
                                                customDurationSec = if (mins > 0) mins * 60 else null,
                                                useCustomDuration = true,
                                                titleLabel = pt.title
                                            )
                                        }
                                    }
                                starting = false
                            }
                        },
                        onPracticeSimilar = { pt ->
                            studyMode = "practice"
                            book = pt.book.ifBlank { "ALL" }
                            unit = pt.unit.ifBlank { "ALL" }
                            chapter = pt.chapter.ifBlank { "ALL" }
                            topic = pt.unitTopic.ifBlank { "ALL" }
                            selectedTags = pt.tags
                            stage = StudyStage.COUNT
                        }
                    )

                    StudyStage.FILTERS -> FiltersStepScreen(
                        mode = studyMode,
                        meta = meta,
                        book = book, onBook = { book = it; unit = "ALL"; chapter = "ALL"; topic = "ALL" },
                        unit = unit, onUnit = { unit = it; chapter = "ALL"; topic = "ALL" },
                        chapter = chapter, onChapter = { chapter = it; topic = "ALL" },
                        topic = topic, onTopic = { topic = it },
                        selectedTags = selectedTags,
                        onToggleTag = { t ->
                            selectedTags = if (selectedTags.contains(t)) selectedTags - t else selectedTags + t
                        },
                        onClearTags = { selectedTags = emptyList() },
                        matchingCount = matchingCount,
                        loadingCount = loadingCount,
                        onBack = { stage = StudyStage.MODE },
                        onContinue = { stage = StudyStage.COUNT }
                    )

                    StudyStage.COUNT -> CountAndTimerStepScreen(
                        mode = studyMode,
                        matchingCount = matchingCount,
                        countMode = countMode,
                        customCount = customCount,
                        timerType = timerType,
                        secPerQ = secPerQ,
                        totalMin = totalMin,
                        starting = starting,
                        error = setupError,
                        onSelectCountMode = { m ->
                            countMode = m
                            if (m != "CUSTOM") customCount = ""
                        },
                        onCustomCountChange = { v ->
                            customCount = v.filter(Char::isDigit)
                            countMode = if (customCount.isNotBlank()) "CUSTOM" else "20"
                        },
                        onSelectTimerType = { timerType = it },
                        onSelectSecPerQ = { secPerQ = it },
                        onTotalMinChange = { totalMin = it.filter(Char::isDigit) },
                        onBack = { stage = StudyStage.FILTERS },
                        onStart = {
                            setupError = ""
                            val countStr = when (countMode) {
                                "ALL" -> "ALL"
                                "CUSTOM" -> customCount
                                else -> countMode
                            }
                            val numVal = countStr.toIntOrNull()
                            if (countStr != "ALL" && (numVal == null || numVal < 1 || numVal > 500)) {
                                setupError = "Choose between 1 and 500 MCQs, or select All."
                                return@CountAndTimerStepScreen
                            }
                            starting = true
                            scope.launch {
                                runCatching {
                                    if (studyMode == "practice") {
                                        val mcqs = api.getPracticeMcqs(book, unit, chapter, topic, selectedTags, countStr)
                                        if (mcqs.isEmpty()) error("No MCQs match those filters yet.")
                                        launchSession(mcqs, "practice")
                                    } else {
                                        val countArg: Any = if (countStr == "ALL") "ALL" else numVal!!
                                        val (sid, mcqs) = api.startSelfTest(book, unit, chapter, topic, selectedTags, countArg)
                                        if (mcqs.isEmpty()) error("No MCQs match those filters yet.")
                                        launchSession(mcqs, "test", newSessionId = sid)
                                    }
                                }.onFailure {
                                    setupError = it.message ?: "Failed to start session"
                                }
                                starting = false
                            }
                        }
                    )

                    else -> Unit
                }

                MainTab.SPARKLY -> SparklyScreen(
                    api = api,
                    learner = learner
                )

                MainTab.PROGRESS -> ProgressTab(
                    api = api,
                    onPracticeTopic = { ch, tp ->
                        studyMode = "practice"
                        book = "ALL"
                        unit = "ALL"
                        chapter = ch.ifBlank { "ALL" }
                        topic = tp.ifBlank { "ALL" }
                        selectedTags = emptyList()
                        tab = MainTab.STUDY
                        stage = StudyStage.COUNT
                    }
                )

                MainTab.ADMIN -> InlineAdminLoginTab(
                    api = api,
                    onAdminAuthenticated = onAdminAuthenticated
                )
            }
        }
    }
}

@Composable
private fun StudyModeHome(
    learner: Learner,
    meta: MetaData,
    publishedInfo: PublishedTestsResponse,
    starting: Boolean,
    onChoosePractice: () -> Unit,
    onChooseSelfTest: () -> Unit,
    onOpenAssigned: () -> Unit,
    onStartPublishedTest: (PublishedTest) -> Unit
) {
    val firstName = learner.name.substringBefore(" ")
    val nextPending = publishedInfo.tests.firstOrNull { !it.attempted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Pending Assigned Test Banner (exact web StudyPage banner!)
        if (nextPending != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFF59E0B), Color(0xFFF97316))))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = Color.White.copy(alpha = 0.22f), shape = RoundedCornerShape(12.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, null, tint = Color.White, modifier = Modifier.padding(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NEW TEST ASSIGNED" + if (publishedInfo.pendingCount > 1) " (${publishedInfo.pendingCount} pending)" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFEF3C7)
                            )
                            Text(nextPending.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(
                                text = "${nextPending.questionCount} MCQs · ${if (nextPending.timeLimitMin > 0) "${nextPending.timeLimitMin} min" else "Untimed"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                    Button(
                        onClick = { onStartPublishedTest(nextPending) },
                        enabled = !starting,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFFB45309)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(4.dp))
                        Text("Start Assigned Test", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "Welcome, $firstName!",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Choose how you want to study today (${meta.totalMcqs} MCQs in bank).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        ModeOptionCard(
            title = "Practice",
            subtitle = "Instant answer reveal, explanations, streak cheers, and optional timer.",
            cta = "Choose Topics",
            icon = Icons.Rounded.MenuBook,
            accent = Color(0xFF4F46E5),
            onClick = onChoosePractice
        )

        ModeOptionCard(
            title = "Self-Test",
            subtitle = "Build your own timed exam with question flagging and final grading.",
            cta = "Configure Test",
            icon = Icons.Rounded.AssignmentTurnedIn,
            accent = Color(0xFFD97706),
            onClick = onChooseSelfTest
        )

        ModeOptionCard(
            title = "Assigned Tests",
            subtitle = "Official tests published by your instructor (${publishedInfo.tests.size} active).",
            cta = "View Tests",
            icon = Icons.Rounded.Notifications,
            accent = Color(0xFF059669),
            badge = if (publishedInfo.pendingCount > 0) "${publishedInfo.pendingCount} New" else null,
            onClick = onOpenAssigned
        )
    }
}

@Composable
private fun ModeOptionCard(
    title: String,
    subtitle: String,
    cta: String,
    icon: ImageVector,
    accent: Color,
    badge: String? = null,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                    }
                }
                if (badge != null) {
                    Surface(color = Color(0xFFE11D48), shape = RoundedCornerShape(50)) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(cta, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Rounded.ArrowForward, null, tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun AssignedTestsScreen(
    publishedInfo: PublishedTestsResponse,
    starting: Boolean,
    onBack: () -> Unit,
    onStartTest: (PublishedTest) -> Unit,
    onPracticeSimilar: (PublishedTest) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Back to Home")
            }
            Text(
                text = "${publishedInfo.tests.size} Active",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF059669)
            )
        }

        Text("Assigned Tests", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)

        if (publishedInfo.tests.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No assigned tests published right now. Try Practice or Self-Test!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        } else {
            publishedInfo.tests.forEach { pt ->
                ElevatedCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(pt.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Surface(
                                color = if (pt.attempted) Color(0xFFDCFCE7) else Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = if (pt.attempted) "${pt.score}/${pt.total} (${pt.accuracy}%)" else "Pending",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (pt.attempted) Color(0xFF166534) else Color(0xFFB45309),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (pt.description.isNotBlank()) {
                            Text(pt.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = "${pt.questionCount} MCQs · ${if (pt.timeLimitMin > 0) "${pt.timeLimitMin} min limit" else "Untimed"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (pt.attempted) {
                            OutlinedButton(
                                onClick = { onPracticeSimilar(pt) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.MenuBook, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Practice Similar Topics", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Button(
                                onClick = { onStartTest(pt) },
                                enabled = !starting,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Start Test", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersStepScreen(
    mode: String,
    meta: MetaData,
    book: String, onBook: (String) -> Unit,
    unit: String, onUnit: (String) -> Unit,
    chapter: String, onChapter: (String) -> Unit,
    topic: String, onTopic: (String) -> Unit,
    selectedTags: List<String>,
    onToggleTag: (String) -> Unit,
    onClearTags: () -> Unit,
    matchingCount: Int,
    loadingCount: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Back")
            }
            Surface(
                color = if (mode == "test") Color(0xFFFEF3C7) else MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = if (mode == "test") "Self-Test · Step 2 of 3" else "Practice · Step 2 of 3",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (mode == "test") Color(0xFFB45309) else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        Text("Select Categories & Tags", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)

        // Live Matching Bank Counter
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Matching MCQs in Bank", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                }
                Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(10.dp)) {
                    Text(
                        text = if (loadingCount) "..." else "$matchingCount MCQs",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        val cascading = remember(meta, book, unit, chapter) {
            if (meta.combinations.isEmpty()) {
                QuadrupleFilters(meta.books, meta.units, meta.chapters, meta.topics)
            } else {
                val combos = meta.combinations.filter { it.count > 0 }
                val byBook = if (book == "ALL") combos else combos.filter { it.book == book }
                val byUnit = if (unit == "ALL") byBook else byBook.filter { it.unit == unit }
                val byChapter = if (chapter == "ALL") byUnit else byUnit.filter { it.chapter == chapter }
                QuadrupleFilters(
                    books = combos.map { it.book.trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
                    units = byBook.map { it.unit.trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
                    chapters = byUnit.map { it.chapter.trim() }.filter { it.isNotEmpty() }.distinct().sorted(),
                    topics = byChapter.map { it.unitTopic.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
                )
            }
        }

        ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (cascading.books.isNotEmpty()) {
                    FullWidthFilterDropdown("BOOK", "All Books", book, listOf("ALL") + cascading.books, onBook)
                }
                if (cascading.units.isNotEmpty()) {
                    FullWidthFilterDropdown("UNIT", "All Units", unit, listOf("ALL") + cascading.units, onUnit)
                }
                if (cascading.chapters.isNotEmpty()) {
                    FullWidthFilterDropdown("CHAPTER", "All Chapters", chapter, listOf("ALL") + cascading.chapters, onChapter)
                }
                if (cascading.topics.isNotEmpty()) {
                    FullWidthFilterDropdown("TOPIC", "All Topics", topic, listOf("ALL") + cascading.topics, onTopic)
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.LocalOffer, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "TAGS (SELECT ONE OR MULTIPLE)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FilterChip(
                            selected = selectedTags.isEmpty(),
                            onClick = onClearTags,
                            shape = RoundedCornerShape(50),
                            label = { Text("All Tags", maxLines = 1, fontWeight = FontWeight.SemiBold) }
                        )
                        meta.tags.forEach { t ->
                            FilterChip(
                                selected = selectedTags.contains(t),
                                onClick = { onToggleTag(t) },
                                shape = RoundedCornerShape(50),
                                label = { Text(t, maxLines = 1, fontWeight = FontWeight.SemiBold) }
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onContinue,
            enabled = matchingCount > 0,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Text(
                text = if (matchingCount == 0) "No MCQs Match These Filters" else "Continue to Count & Timer",
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ArrowForward, null, Modifier.size(18.dp))
        }
    }
}

@Composable
private fun CountAndTimerStepScreen(
    mode: String,
    matchingCount: Int,
    countMode: String,
    customCount: String,
    timerType: String,
    secPerQ: Int,
    totalMin: String,
    starting: Boolean,
    error: String,
    onSelectCountMode: (String) -> Unit,
    onCustomCountChange: (String) -> Unit,
    onSelectTimerType: (String) -> Unit,
    onSelectSecPerQ: (Int) -> Unit,
    onTotalMinChange: (String) -> Unit,
    onBack: () -> Unit,
    onStart: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Back to Categories")
            }
            Surface(
                color = if (mode == "test") Color(0xFFFEF3C7) else MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(50)
            ) {
                Text(
                    text = "Step 3 of 3",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (mode == "test") Color(0xFFB45309) else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        Text("How many MCQs?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Text(
            text = "$matchingCount MCQs available for your selection.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        ElevatedCard(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val presets = listOf("10", "20", "30", "50", "ALL")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    presets.forEachIndexed { idx, p ->
                        SegmentedButton(
                            selected = countMode == p,
                            onClick = { onSelectCountMode(p) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = presets.size)
                        ) {
                            Text(if (p == "ALL") "All" else p, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = customCount,
                    onValueChange = onCustomCountChange,
                    label = { Text("Or custom count (1–500)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Text("Timer (Optional)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                val timers = listOf("none" to "Untimed", "per_q" to "Per MCQ", "total" to "Total Min")
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    timers.forEachIndexed { idx, (id, label) ->
                        SegmentedButton(
                            selected = timerType == id,
                            onClick = { onSelectTimerType(id) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = timers.size)
                        ) {
                            Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                if (timerType == "per_q") {
                    val secs = listOf(30, 60, 90)
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        secs.forEachIndexed { idx, s ->
                            SegmentedButton(
                                selected = secPerQ == s,
                                onClick = { onSelectSecPerQ(s) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = secs.size)
                            ) {
                                Text("${s}s / Q", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (timerType == "total") {
                    val mins = listOf("15", "30", "45", "60")
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        mins.forEachIndexed { idx, m ->
                            SegmentedButton(
                                selected = totalMin == m,
                                onClick = { onTotalMinChange(m) },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = mins.size)
                            ) {
                                Text("${m}m", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = totalMin,
                        onValueChange = onTotalMinChange,
                        label = { Text("Custom minutes") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }

                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Button(
            onClick = onStart,
            enabled = !starting && matchingCount > 0,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (mode == "test") Color(0xFFD97706) else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Rounded.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(
                text = when {
                    starting -> "Starting..."
                    mode == "test" -> "Start Self-Test"
                    else -> "Start Practice"
                },
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CompactFilterField(
    label: String,
    value: String,
    options: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (value == "ALL") "All" else value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(20.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(if (opt == "ALL") "All" else opt) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProgressTab(
    api: QuizSparkApi,
    onPracticeTopic: (String, String) -> Unit
) {
    var progress by remember { mutableStateOf<ProgressData?>(null) }
    var loading by remember { mutableStateOf(true) }
    var attemptFilter by remember { mutableStateOf("all") } // all | right | wrong

    LaunchedEffect(Unit) {
        runCatching { progress = api.getLearnerProgress() }
        loading = false
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val p = progress
    if (p == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Could not load progress yet.") }
        return
    }

    val filteredAttempts = remember(p.attempts, attemptFilter) {
        p.attempts.filter { a ->
            when (attemptFilter) {
                "right" -> a.isCorrect
                "wrong" -> !a.isCorrect
                else -> true
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text("Overall Accuracy", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f))
                            Text("${p.accuracy}%", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), shape = RoundedCornerShape(14.dp)) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Best: 🔥 ${p.bestStreak}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Current: ${p.currentStreak}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    LinearWavyProgressIndicator(
                        progress = { (p.accuracy / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Clickable KPI Cards (tap Right or Wrong to filter history!)
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Answered", "${p.totalAnswered}", Modifier.weight(1f)) { attemptFilter = "all" }
                StatCard("Correct", "${p.totalCorrect}", Modifier.weight(1f)) { attemptFilter = "right" }
                StatCard("Wrong", "${p.wrongCount}", Modifier.weight(1f)) { attemptFilter = "wrong" }
                StatCard("Tests", "${p.testsCompleted}", Modifier.weight(1f)) {}
            }
        }

        // Needs Improvement (Weak Topics)
        if (p.weakTopics.isNotEmpty()) {
            item {
                Text("Needs Improvement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            items(p.weakTopics) { w ->
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isDark) Color(0xFF78350F).copy(alpha = 0.35f) else Color(0xFFFEF3C7),
                    border = BorderStroke(1.dp, if (isDark) Color(0xFFF59E0B).copy(alpha = 0.45f) else Color(0xFFFDE68A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${w.accuracy}% accuracy · ${w.wrongCount} missed",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color(0xFFFDA4AF) else Color(0xFFE11D48)
                            )
                            Text(
                                text = w.topic.takeIf { it.isNotBlank() && it != "General" } ?: w.chapter,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(w.chapter, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = { onPracticeTopic(w.chapter, w.topic) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Practice")
                        }
                    }
                }
            }
        }

        // Chapter-Wise Mastery
        item {
            Text("Unit / Chapter Mastery", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
        if (p.chapters.isEmpty()) {
            item {
                Text("Complete a few MCQs to see chapter mastery here.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(p.chapters) { ch ->
                val barColor = when {
                    ch.accuracy >= 75 -> Color(0xFF10B981)
                    ch.accuracy >= 50 -> Color(0xFFF59E0B)
                    else -> Color(0xFFF43F5E)
                }
                ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.chapter, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text("${ch.correct} / ${ch.total} correct", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("${ch.accuracy}%", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium, color = barColor)
                        }
                        LinearProgressIndicator(
                            progress = { (ch.accuracy / 100f).coerceIn(0f, 1f) },
                            color = barColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }

        // Recent Test History
        if (p.recentTests.isNotEmpty()) {
            item {
                Text("Recent Test History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
            items(p.recentTests) { rt ->
                ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rt.title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = listOf(rt.tagFilter, rt.completedAt).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("${rt.correctCount}/${rt.totalQuestions}", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text("${rt.accuracy}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Attempted Questions Review (Filterable: All / Right / Wrong)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Attempted Questions Review", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = attemptFilter == "all", onClick = { attemptFilter = "all" }, label = { Text("All (${p.attempts.size})") })
                    FilterChip(selected = attemptFilter == "right", onClick = { attemptFilter = "right" }, label = { Text("Right (${p.attempts.count { it.isCorrect }})") })
                    FilterChip(selected = attemptFilter == "wrong", onClick = { attemptFilter = "wrong" }, label = { Text("Wrong (${p.attempts.count { !it.isCorrect }})") })
                }
            }
        }

        if (filteredAttempts.isEmpty()) {
            item {
                Text("No questions in this filter yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(filteredAttempts.take(40)) { a ->
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                val cardBg = when {
                    a.isCorrect && isDark -> Color(0xFF064E3B).copy(alpha = 0.35f)
                    a.isCorrect -> Color(0xFFECFDF5)
                    isDark -> Color(0xFF881337).copy(alpha = 0.35f)
                    else -> Color(0xFFFFF1F2)
                }
                val cardBorder = when {
                    a.isCorrect && isDark -> Color(0xFF10B981).copy(alpha = 0.45f)
                    a.isCorrect -> Color(0xFFA7F3D0)
                    isDark -> Color(0xFFF43F5E).copy(alpha = 0.45f)
                    else -> Color(0xFFFECDD3)
                }
                val badgeColor = when {
                    a.isCorrect && isDark -> Color(0xFF34D399)
                    a.isCorrect -> Color(0xFF047857)
                    isDark -> Color(0xFFFB7185)
                    else -> Color(0xFFBE123C)
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = listOf(a.chapter, a.unitTopic.takeIf { it != "General" } ?: "").filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = if (a.isCorrect) "✓ Right (${a.selectedOption})" else "✗ Picked ${a.selectedOption} · Ans ${a.correctOption}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                        Text(
                            text = a.questionText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!a.isCorrect && a.explanation.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.55f else 0.75f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = a.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, shape = RoundedCornerShape(18.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InlineAdminLoginTab(
    api: QuizSparkApi,
    onAdminAuthenticated: (AdminUser) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.AdminPanelSettings, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Admin Workspace", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Sign in to access AI Assistant, User Requests, and Published Tests without leaving your student session.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))

        ElevatedCard(shape = RoundedCornerShape(26.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it.trim() },
                    label = { Text("Admin Email") },
                    leadingIcon = { Icon(Icons.Rounded.Email, null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                    singleLine = true,
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                if (error.isNotBlank()) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        error = ""
                        loading = true
                        scope.launch {
                            try {
                                val adm = api.adminLogin(email, password)
                                onAdminAuthenticated(adm)
                            } catch (e: Exception) {
                                error = e.message ?: "Admin sign in failed"
                            } finally {
                                loading = false
                            }
                        }
                    },
                    enabled = !loading && email.isNotBlank() && password.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text(if (loading) "Signing In..." else "Open Admin Dashboard", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class FilterSpec(
    val label: String,
    val selected: String,
    val options: List<String>,
    val onSelect: (String) -> Unit
)

private data class QuadrupleFilters(
    val books: List<String>,
    val units: List<String>,
    val chapters: List<String>,
    val topics: List<String>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FullWidthFilterDropdown(
    uppercaseLabel: String,
    allLabel: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val displayText = if (selected == "ALL") allLabel else selected

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            text = uppercaseLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value = displayText,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(if (opt == "ALL") allLabel else opt) },
                        onClick = {
                            onSelect(opt)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
