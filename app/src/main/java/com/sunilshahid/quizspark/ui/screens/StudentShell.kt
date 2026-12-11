package com.sunilshahid.quizspark.ui.screens

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import kotlinx.coroutines.launch

private enum class MainTab { STUDY, PROGRESS, ADMIN }
private enum class StudyMode { PRACTICE, TESTS }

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
    var studyMode by remember { mutableStateOf(StudyMode.PRACTICE) }
    var meta by remember { mutableStateOf(MetaData()) }
    var streak by remember { mutableIntStateOf(learner.currentStreak) }

    // Quiz Runner state (shared by Practice and Tests)
    var activeMcqs by remember { mutableStateOf<List<McqItem>>(emptyList()) }
    var activeIndex by remember { mutableIntStateOf(0) }
    var isTestMode by remember { mutableStateOf(false) }
    var activeSessionId by remember { mutableIntStateOf(0) }
    var selectedAnswers by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var practiceRevealed by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { meta = api.getMeta() }
    }

    if (activeMcqs.isNotEmpty()) {
        val total = activeMcqs.size
        val currentQ = activeMcqs[activeIndex]
        val rawProgress = (activeIndex + 1).toFloat() / total.toFloat()
        val animatedProgress by animateFloatAsState(
            targetValue = rawProgress,
            animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
            label = "wavy_progress"
        )

        Scaffold(
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Text(
                                text = if (isTestMode) "Exam Mode" else "Practice",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = {
                                activeMcqs = emptyList()
                                testResult = null
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Exit")
                            }
                        },
                        actions = {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(50)
                            ) {
                                Text(
                                    text = "${activeIndex + 1} / $total",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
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
            if (testResult != null) {
                val (score, outOf) = testResult!!
                val pct = if (outOf > 0) (score * 100) / outOf else 0
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Text("Test Completed!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "$score / $outOf correct ($pct%)",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(28.dp))
                    Button(
                        onClick = {
                            activeMcqs = emptyList()
                            testResult = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Text("Back to Study", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentQ.chapter.isNotBlank() || currentQ.book.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = listOf(currentQ.book, currentQ.chapter)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    ElevatedCard(
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = currentQ.questionText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(20.dp)
                        )
                    }

                    val chosen = selectedAnswers[currentQ.id]
                    val options = listOf(
                        "A" to currentQ.optionA,
                        "B" to currentQ.optionB,
                        "C" to currentQ.optionC,
                        "D" to currentQ.optionD
                    ).filter { it.second.isNotBlank() }

                    options.forEach { (letter, optText) ->
                        val isSelected = chosen == letter
                        val showFeedback = !isTestMode && practiceRevealed
                        val isRight = letter.equals(currentQ.correctOption, ignoreCase = true)

                        val containerColor = when {
                            showFeedback && isRight -> Color(0xFFDCFCE7)
                            showFeedback && isSelected && !isRight -> Color(0xFFFFE4E6)
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        }

                        val contentColor = when {
                            showFeedback && isRight -> Color(0xFF14532D)
                            showFeedback && isSelected && !isRight -> Color(0xFF881337)
                            isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        }

                        Surface(
                            onClick = {
                                if (!isTestMode && practiceRevealed) return@Surface
                                selectedAnswers = selectedAnswers + (currentQ.id to letter)
                                if (!isTestMode) {
                                    practiceRevealed = true
                                    scope.launch {
                                        runCatching { api.submitPracticeAnswer(currentQ.id, letter) }
                                            .onSuccess { (_, newStreak) ->
                                                if (newStreak > 0) streak = newStreak
                                            }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(20.dp),
                            color = containerColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = contentColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = letter,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = contentColor,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = optText,
                                    color = contentColor,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }

                    if (!isTestMode && practiceRevealed && currentQ.explanation.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = "Explanation",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = currentQ.explanation,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (activeIndex > 0) {
                            OutlinedButton(
                                onClick = {
                                    activeIndex--
                                    practiceRevealed = selectedAnswers.containsKey(activeMcqs[activeIndex].id)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp),
                                shape = RoundedCornerShape(18.dp)
                            ) {
                                Text("Previous")
                            }
                        }

                        Button(
                            onClick = {
                                if (activeIndex < total - 1) {
                                    activeIndex++
                                    practiceRevealed = selectedAnswers.containsKey(activeMcqs[activeIndex].id)
                                } else if (isTestMode) {
                                    scope.launch {
                                        runCatching { api.submitTest(activeSessionId, selectedAnswers) }
                                            .onSuccess { testResult = it }
                                    }
                                } else {
                                    activeMcqs = emptyList()
                                }
                            },
                            modifier = Modifier
                                .weight(1.4f)
                                .height(52.dp),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text(
                                text = when {
                                    activeIndex < total - 1 -> "Next"
                                    isTestMode -> "Submit Test"
                                    else -> "Finish"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
        return
    }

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
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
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
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "🔥 $streak",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(onClick = onToggleDark) {
                        Icon(
                            if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Theme"
                        )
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
                    icon = { Icon(Icons.Rounded.MenuBook, null) },
                    label = { Text("Study") }
                )
                NavigationBarItem(
                    selected = tab == MainTab.PROGRESS,
                    onClick = { tab = MainTab.PROGRESS },
                    icon = { Icon(Icons.Rounded.Insights, null) },
                    label = { Text("Progress") }
                )
                NavigationBarItem(
                    selected = tab == MainTab.ADMIN,
                    onClick = {
                        if (admin != null) {
                            onOpenAdmin()
                        } else {
                            tab = MainTab.ADMIN
                        }
                    },
                    icon = { Icon(Icons.Rounded.AdminPanelSettings, null) },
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
                MainTab.STUDY -> StudyHubTab(
                    api = api,
                    learner = learner,
                    meta = meta,
                    mode = studyMode,
                    onModeChange = { studyMode = it },
                    onStartPractice = { mcqs ->
                        isTestMode = false
                        activeMcqs = mcqs
                        activeIndex = 0
                        selectedAnswers = emptyMap()
                        practiceRevealed = false
                        testResult = null
                    },
                    onStartTest = { sessionId, mcqs ->
                        isTestMode = true
                        activeSessionId = sessionId
                        activeMcqs = mcqs
                        activeIndex = 0
                        selectedAnswers = emptyMap()
                        practiceRevealed = false
                        testResult = null
                    }
                )

                MainTab.PROGRESS -> ProgressTab(
                    api = api,
                    onPracticeChapter = { chapterName ->
                        scope.launch {
                            runCatching {
                                api.getPracticeMcqs("ALL", "ALL", chapterName, "ALL", "ALL", 15)
                            }.onSuccess { mcqs ->
                                if (mcqs.isNotEmpty()) {
                                    isTestMode = false
                                    activeMcqs = mcqs
                                    activeIndex = 0
                                    selectedAnswers = emptyMap()
                                    practiceRevealed = false
                                    testResult = null
                                }
                            }
                        }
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
private fun StudyHubTab(
    api: QuizSparkApi,
    learner: Learner,
    meta: MetaData,
    mode: StudyMode,
    onModeChange: (StudyMode) -> Unit,
    onStartPractice: (List<McqItem>) -> Unit,
    onStartTest: (Int, List<McqItem>) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Segmented switcher inside Study tab: Practice | Tests
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = mode == StudyMode.PRACTICE,
                onClick = { onModeChange(StudyMode.PRACTICE) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                icon = {
                    if (mode == StudyMode.PRACTICE) {
                        Icon(Icons.Rounded.School, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            ) {
                Text("Practice", fontWeight = FontWeight.SemiBold)
            }
            SegmentedButton(
                selected = mode == StudyMode.TESTS,
                onClick = { onModeChange(StudyMode.TESTS) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = {
                    if (mode == StudyMode.TESTS) {
                        Icon(Icons.Rounded.Assignment, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            ) {
                Text("Tests", fontWeight = FontWeight.SemiBold)
            }
        }

        if (mode == StudyMode.PRACTICE) {
            PracticeBuilderCard(api = api, learner = learner, meta = meta, onStart = onStartPractice)
        } else {
            TestsSection(api = api, onStartTest = onStartTest)
        }
    }
}

@Composable
private fun PracticeBuilderCard(
    api: QuizSparkApi,
    learner: Learner,
    meta: MetaData,
    onStart: (List<McqItem>) -> Unit
) {
    var book by remember { mutableStateOf("ALL") }
    var unit by remember { mutableStateOf("ALL") }
    var chapter by remember { mutableStateOf("ALL") }
    var topic by remember { mutableStateOf("ALL") }
    var tag by remember { mutableStateOf("ALL") }
    var limit by remember { mutableIntStateOf(15) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    // Hero welcome card
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ready to practice, ${learner.name.substringBefore(" ")}?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Filter by book, chapter, or jump straight into a mixed set.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.Rounded.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
        }
    }

    // Compact 2-column filter card
    ElevatedCard(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Filters", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                CompactFilterField("Book", book, listOf("ALL") + meta.books, { book = it }, Modifier.weight(1f))
                CompactFilterField("Unit", unit, listOf("ALL") + meta.units, { unit = it }, Modifier.weight(1f))
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                CompactFilterField("Chapter", chapter, listOf("ALL") + meta.chapters, { chapter = it }, Modifier.weight(1f))
                CompactFilterField("Topic", topic, listOf("ALL") + meta.topics, { topic = it }, Modifier.weight(1f))
            }

            CompactFilterField("Tag", tag, listOf("ALL") + meta.tags, { tag = it }, Modifier.fillMaxWidth())

            Text(
                text = "Questions",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val counts = listOf(10, 15, 25, 50)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                counts.forEachIndexed { idx, count ->
                    SegmentedButton(
                        selected = limit == count,
                        onClick = { limit = count },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = counts.size)
                    ) {
                        Text("$count", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (error.isNotBlank()) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    loading = true
                    error = ""
                    scope.launch {
                        try {
                            val mcqs = api.getPracticeMcqs(book, unit, chapter, topic, tag, limit)
                            if (mcqs.isEmpty()) error = "No MCQs found for these filters."
                            else onStart(mcqs)
                        } catch (e: Exception) {
                            error = e.message ?: "Could not load MCQs"
                        } finally {
                            loading = false
                        }
                    }
                },
                enabled = !loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(18.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(if (loading) "Loading MCQs..." else "Start Practice ($limit MCQs)", fontWeight = FontWeight.Bold)
            }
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
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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

@Composable
private fun TestsSection(
    api: QuizSparkApi,
    onStartTest: (Int, List<McqItem>) -> Unit
) {
    var tests by remember { mutableStateOf<List<PublishedTest>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var starting by remember { mutableStateOf(false) }
    var selfCount by remember { mutableIntStateOf(20) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { api.getPublishedTests() }
            .onSuccess { tests = it }
            .onFailure { error = it.message ?: "Failed to load tests" }
        loading = false
    }

    // Quick Self-Test card
    ElevatedCard(
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Quick Self-Test", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "Generate a timed exam from the full question bank and get graded at the end.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val counts = listOf(10, 20, 30)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                counts.forEachIndexed { idx, c ->
                    SegmentedButton(
                        selected = selfCount == c,
                        onClick = { selfCount = c },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = counts.size)
                    ) {
                        Text("$c MCQs", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            FilledTonalButton(
                onClick = {
                    starting = true
                    error = ""
                    scope.launch {
                        runCatching { api.startSelfTest("ALL", "ALL", "ALL", "ALL", "ALL", selfCount) }
                            .onSuccess { (sid, mcqs) ->
                                if (mcqs.isNotEmpty()) onStartTest(sid, mcqs)
                                else error = "No MCQs available for self-test."
                            }
                            .onFailure { error = it.message ?: "Could not start self-test" }
                        starting = false
                    }
                },
                enabled = !starting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(if (starting) "Starting..." else "Start $selfCount-MCQ Self-Test", fontWeight = FontWeight.Bold)
            }
        }
    }

    Text(
        text = "Assigned Tests",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.ExtraBold
    )

    if (error.isNotBlank()) {
        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }

    if (loading) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (tests.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "No assigned tests published right now.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(18.dp)
            )
        }
    } else {
        tests.forEach { t ->
            ElevatedCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = t.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = if (t.attempted) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = if (t.attempted) "${t.score}/${t.total}" else "New",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (t.attempted) MaterialTheme.colorScheme.onTertiaryContainer
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (t.description.isNotBlank()) {
                        Text(
                            text = t.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(
                            onClick = {},
                            label = { Text("${t.questionCount} MCQs") },
                            leadingIcon = { Icon(Icons.Rounded.Quiz, null, Modifier.size(16.dp)) }
                        )
                        AssistChip(
                            onClick = {},
                            label = { Text(if (t.timeLimitMin > 0) "${t.timeLimitMin} min" else "Untimed") },
                            leadingIcon = { Icon(Icons.Rounded.Schedule, null, Modifier.size(16.dp)) }
                        )
                    }

                    Button(
                        onClick = {
                            starting = true
                            error = ""
                            scope.launch {
                                runCatching { api.startPublishedTest(t.id) }
                                    .onSuccess { (sid, _, mcqs) ->
                                        if (mcqs.isNotEmpty()) onStartTest(sid, mcqs)
                                        else error = "This test has no MCQs yet."
                                    }
                                    .onFailure { error = it.message ?: "Failed to start test" }
                                starting = false
                            }
                        },
                        enabled = !starting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(if (t.attempted) "Retake Test" else "Start Assigned Test", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ProgressTab(
    api: QuizSparkApi,
    onPracticeChapter: (String) -> Unit
) {
    var progress by remember { mutableStateOf<ProgressData?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        runCatching { progress = api.getLearnerProgress() }
        loading = false
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val p = progress
    if (p == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Could not load progress yet.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Column {
                            Text(
                                text = "Overall Accuracy",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "${p.accuracy}%",
                                style = MaterialTheme.typography.displaySmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = "Best Streak: 🔥 ${p.bestStreak}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    LinearWavyProgressIndicator(
                        progress = { (p.accuracy / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard("Answered", "${p.totalAnswered}", Modifier.weight(1f))
                StatCard("Correct", "${p.totalCorrect}", Modifier.weight(1f))
                StatCard("Wrong", "${p.wrongCount}", Modifier.weight(1f))
                StatCard("Tests", "${p.testsCompleted}", Modifier.weight(1f))
            }
        }

        if (p.weakTopics.isNotEmpty()) {
            item {
                Text(
                    text = "Needs Improvement",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            items(p.weakTopics) { w ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = w.topic.ifBlank { w.chapter },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${w.chapter} • ${w.accuracy}% (${w.wrongCount} wrong)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { onPracticeChapter(w.chapter) },
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("Practice")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Chapter Mastery",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold
            )
        }

        if (p.chapters.isEmpty()) {
            item {
                Text(
                    text = "Complete a few practice MCQs to see chapter mastery here.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(p.chapters) { ch ->
                ElevatedCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.chapter, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${ch.correct} / ${ch.total} correct",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${ch.accuracy}%",
                                fontWeight = FontWeight.ExtraBold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (ch.accuracy / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    ElevatedCard(shape = RoundedCornerShape(20.dp), modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 8.dp),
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
                Icon(
                    Icons.Rounded.AdminPanelSettings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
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
