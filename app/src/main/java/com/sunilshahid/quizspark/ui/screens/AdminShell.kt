package com.sunilshahid.quizspark.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import kotlinx.coroutines.launch

private enum class AdminTab { AI, REQUESTS, TESTS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminShell(
    api: QuizSparkApi,
    admin: AdminUser,
    darkMode: Boolean,
    onToggleDark: () -> Unit,
    onSwitchToStudent: () -> Unit,
    onAdminLogout: () -> Unit
) {
    var tab by remember {
        mutableStateOf(
            when {
                admin.isSuperAdmin || admin.canUpload -> AdminTab.AI
                admin.canViewData -> AdminTab.REQUESTS
                else -> AdminTab.TESTS
            }
        )
    }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("QuizSpark Admin", fontWeight = FontWeight.ExtraBold)
                        Text(admin.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(onClick = onSwitchToStudent) {
                        Icon(Icons.Rounded.School, contentDescription = "Student Mode")
                    }
                    IconButton(onClick = onToggleDark) {
                        Icon(if (darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = "Theme")
                    }
                    IconButton(onClick = {
                        scope.launch {
                            api.adminLogout()
                            onAdminLogout()
                        }
                    }) {
                        Icon(Icons.Rounded.Logout, contentDescription = "Admin Sign Out")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                if (admin.isSuperAdmin || admin.canUpload) {
                    NavigationBarItem(
                        selected = tab == AdminTab.AI,
                        onClick = { tab = AdminTab.AI },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        label = { Text("AI") }
                    )
                }
                if (admin.isSuperAdmin || admin.canViewData) {
                    NavigationBarItem(
                        selected = tab == AdminTab.REQUESTS,
                        onClick = { tab = AdminTab.REQUESTS },
                        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
                        label = { Text("Requests") }
                    )
                }
                if (admin.isSuperAdmin || admin.canCreateTests || admin.canViewTestResults) {
                    NavigationBarItem(
                        selected = tab == AdminTab.TESTS,
                        onClick = { tab = AdminTab.TESTS },
                        icon = { Icon(Icons.Rounded.Assignment, contentDescription = null) },
                        label = { Text("Tests") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (tab) {
                AdminTab.AI -> AdminAiPane(api = api)
                AdminTab.REQUESTS -> AdminRequestsPane(api = api)
                AdminTab.TESTS -> AdminTestsPane(api = api)
            }
        }
    }
}

@Composable
private fun AdminAiPane(api: QuizSparkApi) {
    var models by remember {
        mutableStateOf(
            listOf(
                AiModelItem(1, "gemini-4-hydrogen", "Gemini 4 Hydrogen", true),
                AiModelItem(2, "gemini-3.8-flash", "Gemini 3.8 Flash", false)
            )
        )
    }
    var selectedModel by remember { mutableStateOf("gemini-4-hydrogen") }
    var configured by remember { mutableStateOf(true) }
    var showModelDialog by remember { mutableStateOf(false) }
    var mode by remember { mutableStateOf("chat") }
    var messages by remember { mutableStateOf<List<AiChatMessage>>(emptyList()) }
    var extractedMcqs by remember { mutableStateOf<List<McqItem>>(emptyList()) }
    var input by remember { mutableStateOf("") }
    var attachedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var meta by remember { mutableStateOf(MetaData()) }
    val scope = rememberCoroutineScope()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            attachedUris = (attachedUris + uris).take(5)
        }
    }

    LaunchedEffect(Unit) {
        runCatching {
            val (ok, list) = api.getAiStatus()
            configured = ok
            if (list.isNotEmpty()) {
                models = list
                selectedModel = list.firstOrNull { it.isDefault }?.modelId ?: list.first().modelId
            }
        }
        runCatching { meta = api.getMeta() }
    }

    if (showModelDialog) {
        var newId by remember { mutableStateOf("") }
        var newName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showModelDialog = false },
            title = { Text("Manage AI Models") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    models.forEach { m ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.displayName, fontWeight = FontWeight.SemiBold)
                                Text(m.modelId, style = MaterialTheme.typography.labelSmall)
                            }
                            if (models.size > 1) {
                                IconButton(onClick = {
                                    scope.launch {
                                        runCatching {
                                            api.deleteAiModel(m.id)
                                            val (_, list) = api.getAiStatus()
                                            models = list
                                            if (list.none { it.modelId == selectedModel } && list.isNotEmpty()) {
                                                selectedModel = list.first().modelId
                                            }
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                    OutlinedTextField(
                        value = newId,
                        onValueChange = { newId = it.trim() },
                        label = { Text("Model ID (e.g. gemini-3.5-flash-lite)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Display Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newId.isNotBlank()) {
                            scope.launch {
                                runCatching {
                                    val added = api.addAiModel(newId, newName.ifBlank { newId })
                                    val (_, list) = api.getAiStatus()
                                    models = list
                                    selectedModel = added.modelId
                                    newId = ""
                                    newName = ""
                                }
                            }
                        }
                    }
                ) { Text("Add Model") }
            },
            dismissButton = {
                TextButton(onClick = { showModelDialog = false }) { Text("Close") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Model selector + Add Model button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            var modelMenu by remember { mutableStateOf(false) }
            Box(modifier = Modifier.weight(1f)) {
                OutlinedButton(
                    onClick = { modelMenu = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = models.firstOrNull { it.modelId == selectedModel }?.displayName ?: selectedModel,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                }
                DropdownMenu(expanded = modelMenu, onDismissRequest = { modelMenu = false }) {
                    models.forEach { m ->
                        DropdownMenuItem(
                            text = { Text("${m.displayName} (${m.modelId})") },
                            onClick = {
                                selectedModel = m.modelId
                                modelMenu = false
                            }
                        )
                    }
                }
            }
            FilledTonalButton(onClick = { showModelDialog = true }, shape = MaterialTheme.shapes.medium) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Models")
            }
        }

        // Mode switcher
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == "chat",
                onClick = { mode = "chat" },
                label = { Text("Chat & Study") }
            )
            FilterChip(
                selected = mode == "extract_mcqs",
                onClick = { mode = "extract_mcqs" },
                label = { Text("Extract MCQs") }
            )
        }

        if (!configured) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
                Text(
                    "GEMINI_API_KEY is not set in server .env.",
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                val isUser = msg.role == "user"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.widthIn(max = 310.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            if (extractedMcqs.isNotEmpty()) {
                item {
                    ElevatedCard(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Extracted ${extractedMcqs.size} MCQs", fontWeight = FontWeight.Bold)
                            Button(
                                onClick = {
                                    scope.launch {
                                        runCatching {
                                            val count = api.bulkSaveMcqs(
                                                items = extractedMcqs,
                                                book = meta.books.firstOrNull() ?: "General Book",
                                                unit = "",
                                                chapter = "",
                                                topic = "",
                                                status = "draft"
                                            )
                                            statusText = "Saved $count MCQs to Drafts."
                                            extractedMcqs = emptyList()
                                        }.onFailure { statusText = it.message ?: "Save failed" }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save All to Drafts")
                            }
                        }
                    }
                }
            }
        }

        if (statusText.isNotBlank()) {
            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }

        if (attachedUris.isNotEmpty()) {
            Text(
                "${attachedUris.size} file(s) attached",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = { filePicker.launch(arrayOf("application/pdf", "image/*")) }) {
                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach PDF or Image")
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask AI or attach PDF / image...") },
                modifier = Modifier.weight(1f),
                maxLines = 3,
                shape = MaterialTheme.shapes.large
            )
            FilledIconButton(
                onClick = {
                    val text = input.trim()
                    if (text.isBlank() && attachedUris.isEmpty()) return@FilledIconButton
                    val filesSnapshot = attachedUris.toList()
                    val promptText = text.ifBlank { "Analyze ${filesSnapshot.size} attached file(s)." }
                    messages = messages + AiChatMessage("user", promptText)
                    input = ""
                    attachedUris = emptyList()
                    sending = true
                    statusText = ""
                    scope.launch {
                        try {
                            val (reply, mcqs) = api.sendAiChat(selectedModel, mode, text, messages, filesSnapshot)
                            messages = messages + AiChatMessage("model", reply, selectedModel)
                            if (mcqs.isNotEmpty()) extractedMcqs = mcqs
                        } catch (e: Exception) {
                            statusText = e.message ?: "AI request failed"
                        } finally {
                            sending = false
                        }
                    }
                },
                enabled = !sending && (input.isNotBlank() || attachedUris.isNotEmpty())
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
            }
        }
    }
}

@Composable
private fun AdminRequestsPane(api: QuizSparkApi) {
    var requests by remember { mutableStateOf<List<SupportRequestItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var resetTarget by remember { mutableStateOf<SupportRequestItem?>(null) }
    var newPass by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            runCatching { requests = api.getAdminRequests() }
                .onFailure { feedback = it.message ?: "Failed to load requests" }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    if (resetTarget != null) {
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text("Reset Password for @${resetTarget!!.username}") },
            text = {
                OutlinedTextField(
                    value = newPass,
                    onValueChange = { newPass = it },
                    label = { Text("New Password / PIN (4+ chars)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = resetTarget!!
                        scope.launch {
                            runCatching {
                                api.resetPasswordFromRequest(target.id, newPass)
                                newPass = ""
                                resetTarget = null
                                feedback = "Password updated and student notified."
                                reload()
                            }.onFailure { feedback = it.message ?: "Reset failed" }
                        }
                    },
                    enabled = newPass.length >= 4
                ) { Text("Save & Notify") }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("User Requests", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { reload() }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
            }
        }
        if (feedback.isNotBlank()) {
            item { Text(feedback, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
        if (loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        } else if (requests.isEmpty()) {
            item { Text("No student requests yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(requests) { r ->
                ElevatedCard(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "@${r.username.ifBlank { "guest" }} • ${r.requestType}",
                                fontWeight = FontWeight.Bold
                            )
                            AssistChip(onClick = {}, label = { Text(r.status) })
                        }
                        if (r.message.isNotBlank()) Text(r.message, style = MaterialTheme.typography.bodySmall)
                        if (r.status == "pending") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (r.requestType == "password_reset") {
                                    Button(onClick = { resetTarget = r }) { Text("Reset Password") }
                                } else {
                                    Button(onClick = {
                                        scope.launch {
                                            runCatching {
                                                api.resolveAdminRequest(r.id)
                                                reload()
                                            }
                                        }
                                    }) { Text("Mark Resolved") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminTestsPane(api: QuizSparkApi) {
    var tests by remember { mutableStateOf<List<PublishedTest>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    fun reload() {
        scope.launch {
            loading = true
            runCatching { tests = api.getAdminPublishedTests() }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Published Tests", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { reload() }) { Icon(Icons.Rounded.Refresh, contentDescription = "Refresh") }
            }
        }
        if (loading) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        } else if (tests.isEmpty()) {
            item { Text("No published tests yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(tests) { t ->
                ElevatedCard(shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(t.title, fontWeight = FontWeight.Bold)
                            Text("${t.questionCount} MCQs • ${if (t.isActive) "Active" else "Paused"}", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = t.isActive,
                            onCheckedChange = { checked ->
                                scope.launch {
                                    runCatching {
                                        api.togglePublishedTest(t.id, checked)
                                        reload()
                                    }
                                }
                            }
                        )
                        IconButton(onClick = {
                            scope.launch {
                                runCatching {
                                    api.deletePublishedTest(t.id)
                                    reload()
                                }
                            }
                        }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }
    }
}
