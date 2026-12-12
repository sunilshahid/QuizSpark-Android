package com.sunilshahid.quizspark.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.McqItem
import com.sunilshahid.quizspark.data.PracticeAnswerResult
import com.sunilshahid.quizspark.data.SessionResult
import kotlinx.coroutines.delay

fun formatDuration(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "$mins:${secs.toString().padStart(2, '0')}"
}

fun isStreakMilestone(streak: Int): Boolean {
    if (streak < 3) return false
    if (streak in setOf(3, 5, 10, 15, 20, 25, 30)) return true
    return streak > 30 && streak % 10 == 0
}

@Composable
fun StreakCelebrationBanner(
    streak: Int?,
    learnerName: String,
    totalRight: Int,
    onDismiss: () -> Unit
) {
    if (streak == null || !isStreakMilestone(streak)) return

    val burstProgress = remember(streak) { Animatable(0f) }
    LaunchedEffect(streak) {
        burstProgress.snapTo(0f)
        burstProgress.animateTo(1f, animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing))
        delay(3000)
        onDismiss()
    }

    val firstName = learnerName.substringBefore(" ").ifBlank { "Champion" }
    val (title, subtitle, colors) = when (streak) {
        3 -> Triple("3 in a row, $firstName!", "Great start — nice momentum.", listOf(Color(0xFF0EA5E9), Color(0xFF6366F1), Color(0xFFA855F7)))
        5 -> Triple("5 straight, $firstName!", "Sharp focus — keep it rolling.", listOf(Color(0xFF6366F1), Color(0xFFA855F7), Color(0xFFD946EF)))
        10 -> Triple("10 in a row, $firstName!", "Unstoppable double-digit streak.", listOf(Color(0xFFF59E0B), Color(0xFFF97316), Color(0xFFF43F5E)))
        15 -> Triple("15 straight correct!", "Impressive precision, $firstName.", listOf(Color(0xFF10B981), Color(0xFF14B8A6), Color(0xFF06B6D4)))
        else -> Triple("$streak in a row, $firstName!", "Legendary consistency!", listOf(Color(0xFF7C3AED), Color(0xFFD946EF), Color(0xFFF59E0B)))
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        if (burstProgress.value < 1f) {
            val confettiColors = listOf(
                Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFF6366F1),
                Color(0xFFEC4899), Color(0xFF06B6D4), Color(0xFFF43F5E)
            )
            Canvas(
                modifier = Modifier
                    .matchParentSize()
            ) {
                val p = burstProgress.value
                val alpha = (1f - p).coerceIn(0f, 1f)
                val cx = size.width / 2f
                val cy = size.height / 2f
                val count = if (streak >= 10) 24 else 14
                for (i in 0 until count) {
                    val angle = (i.toFloat() / count) * 2f * Math.PI.toFloat()
                    val dist = (size.width * 0.45f) * p
                    val x = cx + cos(angle) * dist
                    val y = cy + sin(angle) * (size.height * 0.9f * p) + (18f * p * p)
                    drawCircle(
                        color = confettiColors[i % confettiColors.size].copy(alpha = alpha),
                        radius = (6f * (1f - p * 0.5f)).coerceAtLeast(2f),
                        center = Offset(x, y)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Brush.horizontalGradient(colors))
                .padding(1.5.dp)
        ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(colors)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when {
                            streak >= 10 -> Icons.Rounded.EmojiEvents
                            streak >= 5 -> Icons.Rounded.LocalFireDepartment
                            else -> Icons.Rounded.AutoAwesome
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                        Surface(
                            color = Color(0xFFDCFCE7),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "$totalRight ✓",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF166534),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                }
            }
        }
        }
    }
}

@Composable
fun McqCardView(
    mcq: McqItem,
    questionNumber: Int,
    totalQuestions: Int,
    selectedOption: String?,
    result: PracticeAnswerResult?,
    onSelect: ((String) -> Unit)? = null,
    disabled: Boolean = false
) {
    val metaParts = listOfNotNull(
        mcq.unit.takeIf { it.isNotBlank() && it != "General Unit" },
        mcq.chapter.takeIf { it.isNotBlank() },
        mcq.unitTopic.takeIf { it.isNotBlank() && it != "General" }
    )

    ElevatedCard(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header metadata row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "Q$questionNumber / $totalQuestions",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (mcq.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    mcq.tags.take(3).forEach { tag ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = tag,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            // Question stem
            Text(
                text = mcq.questionText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            // 4 Options
            val options = listOf(
                "A" to mcq.optionA,
                "B" to mcq.optionB,
                "C" to mcq.optionC,
                "D" to mcq.optionD
            ).filter { it.second.isNotBlank() }

            val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            options.forEach { (letter, optText) ->
                val isSelected = selectedOption.equals(letter, ignoreCase = true)
                val isCorrectChoice = result != null && result.correctOption.equals(letter, ignoreCase = true)
                val isWrongSelection = result != null && isSelected && !result.isCorrect

                val containerColor = when {
                    isCorrectChoice -> if (isDark) Color(0xFF064E3B).copy(alpha = 0.55f) else Color(0xFFDCFCE7)
                    isWrongSelection -> if (isDark) Color(0xFF881337).copy(alpha = 0.55f) else Color(0xFFFFE4E6)
                    result != null -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    isSelected -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                }
                val borderColor = when {
                    isCorrectChoice -> if (isDark) Color(0xFF34D399) else Color(0xFF10B981)
                    isWrongSelection -> if (isDark) Color(0xFFFB7185) else Color(0xFFF43F5E)
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> Color.Transparent
                }
                val contentColor = when {
                    isCorrectChoice -> if (isDark) Color(0xFFECFDF5) else Color(0xFF064E3B)
                    isWrongSelection -> if (isDark) Color(0xFFFFE4E6) else Color(0xFF881337)
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val badgeBg = when {
                    isCorrectChoice -> Color(0xFF059669)
                    isWrongSelection -> Color(0xFFE11D48)
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surface
                }
                val badgeFg = when {
                    isCorrectChoice || isWrongSelection || isSelected -> Color.White
                    else -> MaterialTheme.colorScheme.onSurface
                }

                Surface(
                    onClick = {
                        if (!disabled && result == null) onSelect?.invoke(letter)
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = containerColor,
                    border = if (borderColor != Color.Transparent) BorderStroke(1.5.dp, borderColor) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = badgeFg
                            )
                        }
                        Text(
                            text = optText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCorrectChoice) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF059669))
                        } else if (isWrongSelection) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, tint = Color(0xFFE11D48))
                        }
                    }
                }
            }

            // Explanation Panel (exact web McqCard feedback!)
            if (result != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (result.isCorrect) "Correct!" else "Correct Answer: Option ${result.correctOption}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = result.explanation.ifBlank { "No explanation provided for this question yet." },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScorecardScreen(
    results: SessionResult,
    flaggedIds: Set<Int>,
    isPublishedTest: Boolean,
    onRetryMissed: () -> Unit,
    onBackHome: () -> Unit
) {
    var reviewFilter by remember { mutableStateOf("all") } // all | wrong | flagged
    val acc = results.accuracy.coerceIn(0, 100)
    val ringColor = when {
        acc >= 75 -> Color(0xFF34D399)
        acc >= 50 -> Color(0xFFFBBF24)
        else -> Color(0xFFFB7185)
    }
    val (tierLabel, tierMsg) = when {
        acc >= 85 -> "Mastered" to "Outstanding command of the material!"
        acc >= 65 -> "Strong Run" to "Great work — review the missed questions to hit 100%."
        else -> "Keep Building" to "Every missed explanation makes you sharper next round."
    }

    val filteredReview = remember(results, reviewFilter, flaggedIds) {
        results.review.filter { item ->
            when (reviewFilter) {
                "wrong" -> !item.isCorrect
                "flagged" -> flaggedIds.contains(item.mcq.id)
                else -> true
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = results.title.ifBlank { if (results.mode == "test") "Test Results" else "Practice Results" },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackHome) {
                        Icon(Icons.Rounded.Home, contentDescription = "Back to Home")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Dark Gradient Scorecard (matches web StudyPage Step 5)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF0F172A), Color(0xFF1E1B4B), Color(0xFF3B0764))
                            )
                        )
                        .padding(22.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Box(
                                modifier = Modifier.size(104.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = Stroke(width = 10.dp.toPx(), cap = StrokeCap.Round)
                                    drawArc(
                                        color = Color.White.copy(alpha = 0.16f),
                                        startAngle = 0f,
                                        sweepAngle = 360f,
                                        useCenter = false,
                                        style = stroke
                                    )
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = (acc / 100f) * 360f,
                                        useCenter = false,
                                        style = stroke
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$acc%",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "SCORE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFC7D2FE)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.EmojiEvents, null, tint = ringColor, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "$tierLabel · ${if (results.mode == "test") "Test" else "Practice"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                }
                                Text(
                                    text = "${results.correctCount} of ${results.totalQuestions} Right",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                Text(
                                    text = tierMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFC7D2FE)
                                )
                            }
                        }

                        // 4-Stat Grid
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ScoreMiniStat("Right", "${results.correctCount}", Color(0xFF6EE7B7), Modifier.weight(1f))
                            ScoreMiniStat("Wrong", "${results.wrongCount}", Color(0xFFFDA4AF), Modifier.weight(1f))
                            ScoreMiniStat("Streak", "${results.bestStreakInSession}", Color(0xFFFCD34D), Modifier.weight(1f))
                            ScoreMiniStat("Time", formatDuration(results.timeTakenSec), Color.White, Modifier.weight(1f))
                        }
                    }
                }
            }

            // Action Buttons (Retry Missed + Back to Home)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (results.wrongCount > 0) {
                        val qWord = if (results.wrongCount == 1) "Question" else "Questions"
                        Button(
                            onClick = onRetryMissed,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE11D48)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(Icons.Rounded.Replay, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isPublishedTest)
                                    "Practice ${results.wrongCount} Missed $qWord"
                                else
                                    "Retry ${results.wrongCount} Missed $qWord",
                                fontWeight = FontWeight.Bold,
                                maxLines = 2
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onBackHome,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Rounded.Home, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Back to Home", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Chapter Strength Breakdown
            if (results.chapterBreakdown.isNotEmpty()) {
                item {
                    ElevatedCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Strength Breakdown", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            results.chapterBreakdown.forEach { ch ->
                                val barColor = when {
                                    ch.accuracy >= 75 -> Color(0xFF10B981)
                                    ch.accuracy >= 50 -> Color(0xFFF59E0B)
                                    else -> Color(0xFFF43F5E)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(ch.chapter, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text("${ch.right}/${ch.total} (${ch.accuracy}%)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                }
            }

            // Answer Review Header + Filter Chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Answer Review", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = reviewFilter == "all",
                            onClick = { reviewFilter = "all" },
                            label = { Text("All (${results.review.size})") }
                        )
                        FilterChip(
                            selected = reviewFilter == "wrong",
                            onClick = { reviewFilter = "wrong" },
                            label = { Text("Wrong (${results.wrongCount})") }
                        )
                        if (results.mode == "test") {
                            FilterChip(
                                selected = reviewFilter == "flagged",
                                onClick = { reviewFilter = "flagged" },
                                label = { Text("Flagged (${flaggedIds.size})") }
                            )
                        }
                    }
                }
            }

            if (filteredReview.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No questions in this filter!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(filteredReview) { idx, item ->
                    McqCardView(
                        mcq = item.mcq,
                        questionNumber = idx + 1,
                        totalQuestions = filteredReview.size,
                        selectedOption = item.selectedOption,
                        result = PracticeAnswerResult(
                            isCorrect = item.isCorrect,
                            correctOption = item.correctOption,
                            explanation = item.explanation,
                            currentStreak = 0,
                            bestStreak = 0
                        ),
                        disabled = true
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreMiniStat(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.11f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFC7D2FE))
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = valueColor)
        }
    }
}
