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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AdminTab { AI, BOOKLY, SPARKLY, REQUESTS, TESTS }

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
    val canUseAi = admin.isSuperAdmin || admin.canUseAi || admin.canUpload
    val canUseBookly = admin.isSuperAdmin || admin.canUseBooklyLm
    val canViewData = admin.isSuperAdmin || admin.canViewData
    val canManageTests = admin.isSuperAdmin || admin.canCreateTests || admin.canViewTestResults

    var tab by remember {
        mutableStateOf(
            when {
                canUseAi -> AdminTab.AI
                canUseBookly -> AdminTab.BOOKLY
                canViewData -> AdminTab.REQUESTS
                else -> AdminTab.TESTS
            }
        )
    }
    var badges by remember { mutableStateOf(AdminBadgeCounts()) }
    val scope = rememberCoroutineScope()

    fun refreshBadges() {
        if (!canViewData) return
        scope.launch {
            runCatching { api.getAdminBadgeCounts() }.onSuccess { badges = it }
        }
    }

    LaunchedEffect(canViewData) {
        if (!canViewData) return@LaunchedEffect
        while (true) {
            runCatching { api.getAdminBadgeCounts() }.onSuccess { badges = it }
            delay(30_000)
        }
    }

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
                if (canUseAi) {
                    NavigationBarItem(
                        selected = tab == AdminTab.AI,
                        onClick = { tab = AdminTab.AI },
                        icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                        label = { Text("AI", maxLines = 1) }
                    )
                }
                if (canUseBookly) {
                    NavigationBarItem(
                        selected = tab == AdminTab.BOOKLY,
                        onClick = { tab = AdminTab.BOOKLY },
                        icon = { Icon(Icons.Rounded.MenuBook, contentDescription = null) },
                        label = { Text("Bookly", maxLines = 1) }
                    )
                }
                if (canViewData) {
                    NavigationBarItem(
                        selected = tab == AdminTab.SPARKLY,
                        onClick = { tab = AdminTab.SPARKLY },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (badges.pendingSparklyRequests > 0) {
                                        Badge(containerColor = Color(0xFFE11D48), contentColor = Color.White) {
                                            Text(if (badges.pendingSparklyRequests > 99) "99+" else "${badges.pendingSparklyRequests}")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.SmartToy, contentDescription = null)
                            }
                        },
                        label = { Text("Sparkly", maxLines = 1) }
                    )
                    NavigationBarItem(
                        selected = tab == AdminTab.REQUESTS,
                        onClick = { tab = AdminTab.REQUESTS },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (badges.pendingSupportRequests > 0) {
                                        Badge(containerColor = Color(0xFFE11D48), contentColor = Color.White) {
                                            Text(if (badges.pendingSupportRequests > 99) "99+" else "${badges.pendingSupportRequests}")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null)
                            }
                        },
                        label = { Text("Requests", maxLines = 1) }
                    )
                }
                if (canManageTests) {
                    NavigationBarItem(
                        selected = tab == AdminTab.TESTS,
                        onClick = { tab = AdminTab.TESTS },
                        icon = { Icon(Icons.Rounded.Assignment, contentDescription = null) },
                        label = { Text("Tests", maxLines = 1) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (tab) {
                AdminTab.AI -> AdminAiPane(api = api)
                AdminTab.BOOKLY -> AdminBooklyPane(api = api)
                AdminTab.SPARKLY -> AdminSparklyPortalPane(api = api, onChanged = { refreshBadges() })
                AdminTab.REQUESTS -> AdminRequestsPane(api = api, onChanged = { refreshBadges() })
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
private fun AdminRequestsPane(api: QuizSparkApi, onChanged: () -> Unit = {}) {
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
                                                onChanged()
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


@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminBooklyPane(api: QuizSparkApi) {
    val scope = rememberCoroutineScope()
    var notebooks by remember { mutableStateOf<List<BooklyNotebook>>(emptyList()) }
    var models by remember { mutableStateOf<List<AiModelItem>>(emptyList()) }
    var selectedModel by remember { mutableStateOf("gemini-2.5-flash") }
    var activeNotebook by remember { mutableStateOf<BooklyNotebook?>(null) }
    var sources by remember { mutableStateOf<List<BooklySource>>(emptyList()) }
    var messages by remember { mutableStateOf<List<BooklyMessage>>(emptyList()) }
    var selectedSourceIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedPartIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var subTab by remember { mutableStateOf("chat") } // "chat" | "sources"
    var loading by remember { mutableStateOf(true) }
    var uploading by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }

    suspend fun loadNotebooks() {
        loading = true
        runCatching {
            val (_, list) = api.getBooklyStatus()
            if (list.isNotEmpty()) {
                models = list
                selectedModel = list.firstOrNull { it.isDefault }?.modelId ?: list.first().modelId
            }
        }
        runCatching { api.getBooklyNotebooks() }
            .onSuccess { notebooks = it }
            .onFailure { statusMsg = it.message ?: "Failed to load Bookly notebooks." }
        loading = false
    }

    suspend fun loadNotebookDetail(nbId: Int) {
        runCatching { api.getBooklyNotebookDetail(nbId) }
            .onSuccess { (srcs, msgs) ->
                sources = srcs
                messages = msgs
                if (selectedSourceIds.isEmpty() && selectedPartIds.isEmpty()) {
                    selectedSourceIds = srcs.filter { it.status == "ready" || it.status == "partial" }.map { it.id }.toSet()
                }
            }
            .onFailure { statusMsg = it.message ?: "Failed to load notebook." }
    }

    LaunchedEffect(Unit) { loadNotebooks() }

    // Poll every 4 seconds while any source or part is still indexing
    LaunchedEffect(activeNotebook?.id, sources) {
        val nb = activeNotebook ?: return@LaunchedEffect
        val isIndexing = sources.any { s ->
            s.status == "indexing" || s.status == "processing" || s.parts.any { it.status == "indexing" || it.status == "processing" }
        }
        if (isIndexing) {
            delay(4000)
            loadNotebookDetail(nb.id)
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val nb = activeNotebook ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            uploading = true
            statusMsg = "Uploading & compressing if needed..."
            scope.launch {
                runCatching { api.uploadBooklySource(nb.id, uri) }
                    .onSuccess {
                        statusMsg = "Source uploaded! Indexing in background..."
                        loadNotebookDetail(nb.id)
                    }
                    .onFailure { statusMsg = it.message ?: "Upload failed." }
                uploading = false
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Bookly Notebook") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("Notebook Title") },
                    placeholder = { Text("e.g., Biochemistry Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newTitle.trim().isNotEmpty(),
                    onClick = {
                        val title = newTitle.trim()
                        showCreateDialog = false
                        newTitle = ""
                        scope.launch {
                            runCatching { api.createBooklyNotebook(title) }.onSuccess { nb ->
                                notebooks = listOf(nb) + notebooks
                                activeNotebook = nb
                                sources = emptyList()
                                messages = emptyList()
                                subTab = "sources"
                            }.onFailure { statusMsg = it.message ?: "Could not create notebook." }
                        }
                    }
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Notebook List View
    val currentNb = activeNotebook
    if (currentNb == null) {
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
                    Column {
                        Text("Bookly LM", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                        Text("Shared notebooks across all Bookly admins", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = { showCreateDialog = true }, shape = RoundedCornerShape(14.dp)) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }
            if (statusMsg.isNotBlank()) {
                item { Text(statusMsg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
            }
            if (loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (notebooks.isEmpty()) {
                item {
                    Text("No notebooks yet. Tap + New to create a shared Bookly LM notebook.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                items(notebooks, key = { it.id }) { nb ->
                    ElevatedCard(
                        onClick = {
                            activeNotebook = nb
                            selectedSourceIds = emptySet()
                            selectedPartIds = emptySet()
                            subTab = "chat"
                            scope.launch { loadNotebookDetail(nb.id) }
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(nb.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${nb.sourceCount} source(s) • ${nb.messageCount} messages", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    runCatching { api.deleteBooklyNotebook(nb.id) }.onSuccess {
                                        notebooks = notebooks.filterNot { it.id == nb.id }
                                    }
                                }
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    // Active Notebook Workspace (Chat | Sources)
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = { activeNotebook = null; scope.launch { loadNotebooks() } }) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                        }
                        Text(currentNb.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { scope.launch { loadNotebookDetail(currentNb.id) } }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                }
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = subTab == "chat",
                        onClick = { subTab = "chat" },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Chat") }
                    SegmentedButton(
                        selected = subTab == "sources",
                        onClick = { subTab = "sources" },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Sources (${sources.size})") }
                }
            }
        }

        if (statusMsg.isNotBlank()) {
            Text(
                text = statusMsg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )
        }

        if (subTab == "sources") {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Button(
                        onClick = { filePicker.launch(arrayOf("application/pdf", "image/*", "text/*", "*/*")) },
                        enabled = !uploading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (uploading) "Uploading..." else "Add Source (PDF, Doc, Image)")
                    }
                }
                items(sources, key = { it.id }) { src ->
                    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = selectedSourceIds.contains(src.id),
                                        onCheckedChange = { checked ->
                                            selectedSourceIds = if (checked) selectedSourceIds + src.id else selectedSourceIds - src.id
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(src.displayName, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${String.format("%.1f", src.fileSize / 1048576.0)} MB • ${src.status.replaceFirstChar { it.uppercase() }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (src.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                IconButton(onClick = {
                                    scope.launch {
                                        runCatching { api.deleteBooklySource(currentNb.id, src.id) }.onSuccess {
                                            loadNotebookDetail(currentNb.id)
                                        }
                                    }
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error)
                                }
                            }
                            if (src.errorMessage.isNotBlank()) {
                                Text(src.errorMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            if (src.parts.isNotEmpty()) {
                                HorizontalDivider()
                                src.parts.forEach { part ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${part.partLabel} (pp. ${part.startPage}-${part.endPage})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = part.status.replaceFirstChar { it.uppercase() } +
                                                    if (part.errorMessage.isNotBlank()) " — ${part.errorMessage}" else "",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (part.status == "failed") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (part.status == "failed" && part.canSplit) {
                                            FilledTonalButton(
                                                onClick = {
                                                    scope.launch {
                                                        statusMsg = "Splitting ${part.partLabel}..."
                                                        runCatching { api.splitBooklyPart(currentNb.id, src.id, part.id) }
                                                            .onSuccess {
                                                                statusMsg = "Split started!"
                                                                loadNotebookDetail(currentNb.id)
                                                            }
                                                            .onFailure { statusMsg = it.message ?: "Split failed." }
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                            ) { Text("Split", style = MaterialTheme.typography.labelSmall) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (messages.isEmpty()) {
                    item {
                        Text(
                            text = "Ask Bookly LM anything grounded in your selected sources, or generate MCQs directly from them.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                items(messages) { msg ->
                    val isUser = msg.role == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.widthIn(max = 310.dp)
                        ) {
                            Text(
                                text = msg.text.ifBlank { "Searching sources..." },
                                color = if (isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        placeholder = { Text("Ask Bookly LM...") },
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        enabled = !sending
                    )
                    FilledIconButton(
                        enabled = !sending && input.isNotBlank(),
                        onClick = {
                            val prompt = input.trim()
                            input = ""
                            sending = true
                            statusMsg = ""
                            messages = messages + BooklyMessage(role = "user", text = prompt) + BooklyMessage(role = "assistant", text = "")
                            val idx = messages.lastIndex
                            scope.launch {
                                var acc = ""
                                runCatching {
                                    api.sendBooklyChatStream(
                                        notebookId = currentNb.id,
                                        prompt = prompt,
                                        model = selectedModel,
                                        selectedSourceIds = selectedSourceIds.toList(),
                                        selectedPartIds = selectedPartIds.toList(),
                                        onChunk = { chunk ->
                                            acc += chunk
                                            val snap = acc
                                            messages = messages.mapIndexed { i, m -> if (i == idx) m.copy(text = snap) else m }
                                        }
                                    )
                                }.onFailure { err ->
                                    statusMsg = err.message ?: "Bookly chat failed."
                                }
                                sending = false
                            }
                        }
                    ) {
                        if (sending) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AdminSparklyPortalPane(
    api: QuizSparkApi,
    onChanged: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var overview by remember { mutableStateOf(SparklyAdminOverview()) }
    var dailyLimitText by remember { mutableStateOf("20") }
    var selectedModel by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("all") } // "all"|"pending"|"approved"|"revoked"
    var saving by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }

    fun reload() {
        scope.launch {
            loading = true
            runCatching { api.getSparklyAdminOverview() }
                .onSuccess { ov ->
                    overview = ov
                    dailyLimitText = ov.settings.dailyLimit.toString()
                    selectedModel = ov.settings.modelId.ifBlank { ov.models.firstOrNull()?.modelId ?: "" }
                }
                .onFailure { msg = it.message ?: "Could not load Sparkly Portal." }
            loading = false
        }
    }

    LaunchedEffect(Unit) { reload() }

    val filtered = remember(overview.learners, filter) {
        if (filter == "all") overview.learners
        else overview.learners.filter { it.sparklyStatus == filter }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sparkly Portal", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { reload(); onChanged() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                }
            }
        }

        if (msg.isNotBlank()) {
            item { Text(msg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        }

        if (loading) {
            item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        } else {
            item {
                ElevatedCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Sparkly AI Global Status", fontWeight = FontWeight.Bold)
                                Text(
                                    if (overview.settings.enabled) "Enabled for approved students" else "Paused globally",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = overview.settings.enabled,
                                enabled = !saving,
                                onCheckedChange = { enabled ->
                                    saving = true
                                    scope.launch {
                                        runCatching {
                                            api.updateSparklyAdminSettings(enabled, dailyLimitText.toIntOrNull() ?: 20, selectedModel)
                                        }.onSuccess { s ->
                                            overview = overview.copy(settings = s)
                                            msg = if (enabled) "Sparkly enabled globally." else "Sparkly paused globally."
                                        }.onFailure { msg = it.message ?: "Update failed." }
                                        saving = false
                                    }
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = dailyLimitText,
                                onValueChange = { dailyLimitText = it.filter(Char::isDigit) },
                                label = { Text("Daily Limit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !saving,
                                onClick = {
                                    saving = true
                                    scope.launch {
                                        runCatching {
                                            api.updateSparklyAdminSettings(
                                                overview.settings.enabled,
                                                dailyLimitText.toIntOrNull() ?: 20,
                                                selectedModel
                                            )
                                        }.onSuccess { s ->
                                            overview = overview.copy(settings = s)
                                            msg = "Sparkly settings saved."
                                        }.onFailure { msg = it.message ?: "Save failed." }
                                        saving = false
                                    }
                                }
                            ) { Text("Save") }
                        }
                    }
                }
            }

            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "All", "pending" to "Pending", "approved" to "Approved", "revoked" to "Revoked").forEach { (id, label) ->
                        FilterChip(
                            selected = filter == id,
                            onClick = { filter = id },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item { Text("No students in this filter.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(filtered, key = { it.id }) { learner ->
                    ElevatedCard(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(learner.name, fontWeight = FontWeight.Bold)
                                    Text("@${learner.username} • ${learner.messagesToday} today / ${learner.totalMessages} total", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                AssistChip(onClick = {}, label = { Text(learner.sparklyStatus) })
                            }
                            if (learner.requestNote.isNotBlank()) {
                                Text("Note: ${learner.requestNote}", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (learner.sparklyStatus != "approved") {
                                    Button(onClick = {
                                        scope.launch {
                                            runCatching { api.updateSparklyLearnerAccess(learner.id, "approved") }
                                                .onSuccess { reload(); onChanged() }
                                                .onFailure { msg = it.message ?: "Failed to approve." }
                                        }
                                    }) { Text("Approve") }
                                }
                                if (learner.sparklyStatus == "pending" || learner.sparklyStatus == "approved") {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            runCatching { api.updateSparklyLearnerAccess(learner.id, "revoked") }
                                                .onSuccess { reload(); onChanged() }
                                                .onFailure { msg = it.message ?: "Failed to revoke." }
                                        }
                                    }) { Text(if (learner.sparklyStatus == "pending") "Reject" else "Revoke") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
