package com.sunilshahid.quizspark.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SparklyScreen(
    api: QuizSparkApi,
    learner: Learner
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf(SparklyStatus()) }
    var requestNote by remember { mutableStateOf("") }
    var requesting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }

    // Approved chat state
    var chats by remember { mutableStateOf<List<SparklyChatSummary>>(emptyList()) }
    var activeChatId by remember { mutableStateOf<Int?>(null) }
    var messages by remember { mutableStateOf<List<SparklyMessage>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var attachedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            attachedUris = (attachedUris + uris).distinct().take(5)
        }
    }

    suspend fun refreshStatusAndChats() {
        loading = true
        errorMsg = ""
        runCatching { api.getSparklyStatus() }
            .onSuccess { st ->
                status = st
                if (st.status == "approved") {
                    runCatching { api.getSparklyChats() }.onSuccess { list ->
                        chats = list
                    }
                }
            }
            .onFailure { errorMsg = it.message ?: "Could not load Sparkly status." }
        loading = false
    }

    LaunchedEffect(learner.id) {
        refreshStatusAndChats()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    fun openChat(chatId: Int) {
        showHistorySheet = false
        scope.launch {
            runCatching { api.getSparklyChat(chatId) }
                .onSuccess { (_, msgs) ->
                    activeChatId = chatId
                    messages = msgs
                }
                .onFailure { errorMsg = it.message ?: "Could not load chat." }
        }
    }

    fun sendMessage(promptText: String) {
        val clean = promptText.trim()
        if ((clean.isEmpty() && attachedUris.isEmpty()) || sending) return
        val filesToSend = attachedUris.toList()
        val displayFiles = filesToSend.mapIndexed { idx, _ -> "Image ${idx + 1}" }
        input = ""
        attachedUris = emptyList()
        errorMsg = ""
        sending = true

        messages = messages + SparklyMessage(
            role = "user",
            text = clean.ifEmpty { "Please analyze the attached image(s)." },
            localFileNames = displayFiles
        ) + SparklyMessage(
            role = "assistant",
            text = ""
        )
        val assistantIdx = messages.lastIndex

        scope.launch {
            var streamed = ""
            runCatching {
                api.sendSparklyStream(
                    chatId = activeChatId,
                    prompt = clean,
                    imageUris = filesToSend,
                    onChunk = { chunk ->
                        streamed += chunk
                        val snapshot = streamed
                        messages = messages.mapIndexed { i, m ->
                            if (i == assistantIdx) m.copy(text = snapshot) else m
                        }
                    }
                )
            }.onSuccess { (returnedChatId, fullText) ->
                if (returnedChatId > 0) activeChatId = returnedChatId
                messages = messages.mapIndexed { i, m ->
                    if (i == assistantIdx) m.copy(text = fullText.ifBlank { streamed }) else m
                }
                runCatching { api.getSparklyStatus() }.onSuccess { status = it }
                runCatching { api.getSparklyChats() }.onSuccess { chats = it }
            }.onFailure { err ->
                errorMsg = err.message ?: "Sparkly failed to reply."
                messages = messages.mapIndexed { i, m ->
                    if (i == assistantIdx && m.text.isBlank()) m.copy(text = "Error: ${err.message ?: "Failed to respond"}") else m
                }
            }
            sending = false
        }
    }

    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    // Access Gate (Not Configured / Globally Paused / None / Pending / Revoked)
    if (!status.configured || !status.globalEnabled || status.status != "approved") {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ElevatedCard(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFFC026D3), Color(0xFF4F46E5), Color(0xFF0EA5E9))
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(34.dp))
                    }

                    Text(
                        text = "Meet Sparkly",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Your personal QuizSpark AI study tutor — tracks your weak topics, explains questions from screenshots, and suggests what to practice next.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    when {
                        !status.configured || !status.globalEnabled -> {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (!status.configured) "Sparkly AI is not configured on the server yet."
                                    else "Sparkly AI is currently paused by your admin.",
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }

                        status.status == "pending" -> {
                            Surface(
                                color = Color(0xFFFEF3C7),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Access Request Pending",
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFB45309)
                                    )
                                    Text(
                                        text = "Your admin has been notified and will approve your Sparkly access soon.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF92400E),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { scope.launch { refreshStatusAndChats() } },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check Approval Status")
                            }
                        }

                        else -> {
                            if (status.status == "revoked") {
                                Text(
                                    text = "Your Sparkly access was revoked by an admin. You can submit a new request below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    textAlign = TextAlign.Center
                                )
                            }
                            OutlinedTextField(
                                value = requestNote,
                                onValueChange = { requestNote = it },
                                label = { Text("Short note for your admin (optional)") },
                                placeholder = { Text("e.g., Preparing for upcoming exams...") },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 2,
                                maxLines = 3,
                                shape = RoundedCornerShape(16.dp)
                            )
                            if (errorMsg.isNotBlank()) {
                                Text(errorMsg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(
                                onClick = {
                                    requesting = true
                                    errorMsg = ""
                                    scope.launch {
                                        runCatching { api.requestSparklyAccess(requestNote.trim()) }
                                            .onSuccess { status = it }
                                            .onFailure { errorMsg = it.message ?: "Request failed." }
                                        requesting = false
                                    }
                                },
                                enabled = !requesting,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Send, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (requesting) "Sending..." else "Request Sparkly Access", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // Approved Sparkly Chat Experience
    Column(modifier = Modifier.fillMaxSize()) {
        // Top Utility Bar (History + New Chat + Daily Quota)
        Surface(
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalIconButton(onClick = { showHistorySheet = true }) {
                        Icon(Icons.Rounded.History, contentDescription = "Chat History")
                    }
                    FilledTonalButton(
                        onClick = {
                            activeChatId = null
                            messages = emptyList()
                            errorMsg = ""
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Chat", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "${status.remainingToday}/${status.dailyLimit} left today",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (errorMsg.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = errorMsg,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Message List OR Empty State with 3 Progress-Based Suggestions
        if (messages.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFC026D3), Color(0xFF4F46E5), Color(0xFF0EA5E9))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Hi ${learner.name.substringBefore(" ")}, I'm Sparkly!",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Ask me anything, or upload up to 5 question screenshots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))

                val prompts = status.suggestions.ifEmpty {
                    listOf(
                        "Review my weak topics and build a quick study plan",
                        "Quiz me with 5 practice questions and explain each answer",
                        "Explain a tough concept in simple steps"
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    prompts.take(3).forEach { suggestion ->
                        Surface(
                            onClick = { sendMessage(suggestion) },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { msg ->
                    val isUser = msg.role == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(
                                topStart = 18.dp,
                                topEnd = 18.dp,
                                bottomStart = if (isUser) 18.dp else 4.dp,
                                bottomEnd = if (isUser) 4.dp else 18.dp
                            ),
                            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val attachNames = msg.attachments.map { it.fileName } + msg.localFileNames
                                if (attachNames.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        attachNames.forEach { fn ->
                                            Surface(
                                                color = if (isUser) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "📷 $fn",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isUser) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = msg.text.ifBlank { "Thinking..." },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        // Attached Images Preview Bar (Max 5)
        if (attachedUris.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                attachedUris.forEachIndexed { idx, uri ->
                    InputChip(
                        selected = true,
                        onClick = { attachedUris = attachedUris.filterNot { it == uri } },
                        label = { Text("Image ${idx + 1}", maxLines = 1) },
                        trailingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(14.dp)) }
                    )
                }
            }
        }

        // Bottom Composer
        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { imagePicker.launch(arrayOf("image/*")) },
                    enabled = !sending && attachedUris.size < 5
                ) {
                    Icon(Icons.Rounded.Image, contentDescription = "Attach up to 5 images")
                }
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Ask Sparkly...") },
                    modifier = Modifier.weight(1f),
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    enabled = !sending
                )
                FilledIconButton(
                    onClick = { sendMessage(input) },
                    enabled = !sending && (input.isNotBlank() || attachedUris.isNotEmpty())
                ) {
                    if (sending) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }

    // Chat History Modal Sheet
    if (showHistorySheet) {
        ModalBottomSheet(onDismissRequest = { showHistorySheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Sparkly Chat History", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                if (chats.isEmpty()) {
                    Text(
                        "No saved chats yet. Start a conversation with Sparkly!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(chats, key = { it.id }) { c ->
                            Surface(
                                onClick = { openChat(c.id) },
                                color = if (activeChatId == c.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = c.title.ifBlank { "Sparkly Chat" },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                runCatching { api.deleteSparklyChat(c.id) }.onSuccess {
                                                    chats = chats.filterNot { it.id == c.id }
                                                    if (activeChatId == c.id) {
                                                        activeChatId = null
                                                        messages = emptyList()
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
