package com.sunilshahid.quizspark.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import kotlinx.coroutines.launch

private enum class StudentTab { PRACTICE, TESTS, PROGRESS }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StudentShell(
    api: QuizSparkApi,
    learner: Learner,
    darkMode: Boolean,
    onToggleDark: () -> Unit,
    onSwitchAccount: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    var tab by remember { mutableStateOf(StudentTab.PRACTICE) }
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
                            AssistChip(
                                onClick = {},
                                label = { Text("${activeIndex + 1} / $total", fontWeight = FontWeight.Bold) }
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                    )
                    // Material 3 Expressive Curly Wavy Progress Bar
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
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Test Submitted!", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Score: $score / $outOf (${if (outOf > 0) (score * 100) / outOf else 0}%)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = {
                            activeMcqs = emptyList()
                            testResult = null
                        },
                        shape = MaterialTheme.shapes.large
                    ) {
                        Text("Done")
                    }
                }
            } else {
                val chosen = selectedAnswers[currentQ.id]
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentQ.chapter.isNotBlank() || currentQ.unitTopic.isNotBlank()) {
                        Text(
                            text = listOf(currentQ.book, currentQ.chapter, currentQ.unitTopic)
                                .filter { it.isNotBlank() }
                                .joinToString(" • "),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = currentQ.questionText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(18.dp)
                        )
                    }

                    val options = listOf(
                        "A" to currentQ.optionA,
                        "B" to currentQ.optionB,
                        "C" to currentQ.optionC,
                        "D" to currentQ.optionD
                    )

                    options.forEach { (letter, optText) ->
                        val isSelected = chosen == letter
                        val isCorrect = currentQ.correctOption == letter
                        val containerColor = when {
                            !isTestMode && practiceRevealed && isCorrect -> MaterialTheme.colorScheme.tertiaryContainer
                            !isTestMode && practiceRevealed && isSelected && !isCorrect -> MaterialTheme.colorScheme.errorContainer
                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }

                        Surface(
                            onClick = {
                                if (!isTestMode && practiceRevealed) return@Surface
                                selectedAnswers = selectedAnswers + (currentQ.id to letter)
                                if (!isTestMode) {
                                    practiceRevealed = true
                                    scope.launch {
                                        runCatching {
                                            val (_, newStreak) = api.submitPracticeAnswer(currentQ.id, letter)
                                            streak = newStreak
                                        }
                                    }
                                }
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = containerColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$letter.",
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.width(28.dp)
                                )
                                Text(text = optText, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }

                    if (!isTestMode && practiceRevealed && currentQ.explanation.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Explanation: ${currentQ.explanation}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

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
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Text("Previous")
                            }
                        }
                        if (activeIndex < total - 1) {
                            Button(
                                onClick = {
                                    activeIndex++
                                    practiceRevealed = selectedAnswers.containsKey(activeMcqs[activeIndex].id)
                                },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Text("Next")
                            }
                        } else if (isTestMode) {
                            Button(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            testResult = api.submitTest(activeSessionId, selectedAnswers)
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Text("Submit Test")
                            }
                        } else {
                            Button(
                                onClick = { activeMcqs = emptyList() },
                                modifier = Modifier.weight(1f),
                                shape = MaterialTheme.shapes.large
                            ) {
                                Text("Finish")
                            }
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
                    Column {
                        Text("QuizSpark", fontWeight = FontWeight.ExtraBold)
                        Text(
                            text = "@${learner.username.ifBlank { learner.name }} • 🔥 $streak",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAdmin) {
                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Admin Mode")
                    }
                    IconButton(onClick = onToggleDark) {
                        Icon(
                            if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Theme"
                        )
                    }
                    IconButton(onClick = onSwitchAccount) {
                        Icon(Icons.Rounded.Logout, contentDescription = "Switch Account")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == StudentTab.PRACTICE,
                    onClick = { tab = StudentTab.PRACTICE },
                    icon = { Icon(Icons.Rounded.School, contentDescription = null) },
                    label = { Text("Practice") }
                )
                NavigationBarItem(
                    selected = tab == StudentTab.TESTS,
                    onClick = { tab = StudentTab.TESTS },
                    icon = { Icon(Icons.Rounded.Assignment, contentDescription = null) },
                    label = { Text("Tests") }
                )
                NavigationBarItem(
                    selected = tab == StudentTab.PROGRESS,
                    onClick = { tab = StudentTab.PROGRESS },
                    icon = { Icon(Icons.Rounded.Insights, contentDescription = null) },
                    label = { Text("Progress") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (tab) {
                StudentTab.PRACTICE -> PracticeSetupPane(
                    api = api,
                    meta = meta,
                    onStartPractice = { mcqs ->
                        isTestMode = false
                        selectedAnswers = emptyMap()
                        practiceRevealed = false
                        activeIndex = 0
                        activeMcqs = mcqs
                    }
                )
                StudentTab.TESTS -> TestsPane(
                    api = api,
                    meta = meta,
                    onStartTest = { sessionId, mcqs ->
                        isTestMode = true
                        activeSessionId = sessionId
                        selectedAnswers = emptyMap()
                        testResult = null
                        activeIndex = 0
                        activeMcqs = mcqs
                    }
                )
                StudentTab.PROGRESS -> ProgressPane(api = api)
            }
        }
    }
}

@Composable
private fun PracticeSetupPane(
    api: QuizSparkApi,
    meta: MetaData,
    onStartPractice: (List<McqItem>) -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Practice Session", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)

        FilterSelector("Book", book, listOf("ALL") + meta.books) { book = it }
        FilterSelector("Unit (Optional)", unit, listOf("ALL") + meta.units) { unit = it }
        FilterSelector("Chapter (Optional)", chapter, listOf("ALL") + meta.chapters) { chapter = it }
        FilterSelector("Topic (Optional)", topic, listOf("ALL") + meta.topics) { topic = it }
        FilterSelector("Tag", tag, listOf("ALL") + meta.tags) { tag = it }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(10, 15, 25, 50).forEach { count ->
                FilterChip(
                    selected = limit == count,
                    onClick = { limit = count },
                    label = { Text("$count MCQs") }
                )
            }
        }

        if (error.isNotBlank()) {
            Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                error = ""
                loading = true
                scope.launch {
                    try {
                        val mcqs = api.getPracticeMcqs(book, unit, chapter, topic, tag, limit)
                        if (mcqs.isEmpty()) error = "No MCQs matched those filters."
                        else onStartPractice(mcqs)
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
            shape = MaterialTheme.shapes.large
        ) {
            Text(if (loading) "Loading..." else "Start Practice", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TestsPane(
    api: QuizSparkApi,
    meta: MetaData,
    onStartTest: (Int, List<McqItem>) -> Unit
) {
    var publishedTests by remember { mutableStateOf<List<PublishedTest>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        runCatching { publishedTests = api.getPublishedTests() }
            .onFailure { error = it.message ?: "Failed to load tests" }
        loading = false
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Assigned Tests", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }

        if (loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        } else if (publishedTests.isEmpty()) {
            item {
                Text("No assigned tests published right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(publishedTests) { t ->
                ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${t.questionCount} MCQs • ${if (t.timeLimitMin > 0) "${t.timeLimitMin} min" else "Untimed"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (t.attempted) {
                            AssistChip(
                                onClick = {},
                                label = { Text("Completed: ${t.score}/${t.total}") }
                            )
                        } else {
                            Button(
                                onClick = {
                                    scope.launch {
                                        try {
                                            val (sid, _, mcqs) = api.startPublishedTest(t.id)
                                            onStartTest(sid, mcqs)
                                        } catch (e: Exception) {
                                            error = e.message ?: "Cannot start test"
                                        }
                                    }
                                },
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Text("Start Assigned Test")
                            }
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    scope.launch {
                        runCatching {
                            val (sid, mcqs) = api.startSelfTest("ALL", "ALL", "ALL", "ALL", "ALL", 20)
                            if (mcqs.isNotEmpty()) onStartTest(sid, mcqs)
                        }.onFailure { error = it.message ?: "Failed to start self-test" }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large
            ) {
                Text("Quick 20-MCQ Self Test")
            }
        }

        if (error.isNotBlank()) {
            item { Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun ProgressPane(api: QuizSparkApi) {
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
            Text("Could not load progress.")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Your Progress", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Accuracy", "${p.accuracy}%", Modifier.weight(1f))
                StatCard("Answered", "${p.totalAnswered}", Modifier.weight(1f))
                StatCard("Wrong", "${p.wrongCount}", Modifier.weight(1f))
            }
        }
        items(p.chapters) { ch ->
            ElevatedCard(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(ch.chapter, fontWeight = FontWeight.Bold)
                        Text("${ch.correct}/${ch.total} correct", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("${ch.accuracy}%", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    ElevatedCard(shape = MaterialTheme.shapes.medium, modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FilterSelector(label: String, value: String, options: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        ) {
            Text("$label: ${if (value == "ALL") "All / Skip" else value}", modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(if (opt == "ALL") "All / Skip" else opt) },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}
