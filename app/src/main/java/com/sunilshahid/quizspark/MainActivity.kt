package com.sunilshahid.quizspark

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sunilshahid.quizspark.data.AdminUser
import com.sunilshahid.quizspark.data.AppUpdateInfo
import com.sunilshahid.quizspark.data.AppUpdater
import com.sunilshahid.quizspark.data.Learner
import com.sunilshahid.quizspark.data.QuizSparkApi
import com.sunilshahid.quizspark.ui.screens.AdminShell
import com.sunilshahid.quizspark.ui.screens.AuthScreen
import com.sunilshahid.quizspark.ui.screens.StudentShell
import com.sunilshahid.quizspark.ui.theme.QuizSparkTheme
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully */ }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val api = QuizSparkApi(applicationContext)

        setContent {
            var darkMode by remember { mutableStateOf(api.isDarkMode()) }
            var loading by remember { mutableStateOf(true) }
            var learner by remember { mutableStateOf<Learner?>(null) }
            var admin by remember { mutableStateOf<AdminUser?>(null) }
            var inAdminMode by remember { mutableStateOf(false) }

            // In-app updater state
            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
            var downloadingUpdate by remember { mutableStateOf(false) }
            var downloadProgress by remember { mutableFloatStateOf(0f) }
            var downloadedApk by remember { mutableStateOf<File?>(null) }
            var updateError by remember { mutableStateOf<String?>(null) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                launch {
                    runCatching { AppUpdater.checkForUpdate() }
                        .onSuccess { if (it != null) availableUpdate = it }
                }
                if (api.getAdminToken().isNotBlank()) {
                    runCatching { api.getAdminMe() }
                        .onSuccess {
                            admin = it
                            inAdminMode = true
                            api.syncCurrentFcmTokens()
                        }
                        .onFailure { api.setAdminToken("") }
                }
                if (api.getLearnerToken().isNotBlank()) {
                    runCatching { api.getCurrentLearner() }
                        .onSuccess {
                            learner = it
                            api.syncCurrentFcmTokens()
                        }
                        .onFailure { api.setLearnerToken("") }
                }
                loading = false
            }

            QuizSparkTheme(darkTheme = darkMode) {
                when {
                    loading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                    inAdminMode && admin != null -> {
                        AdminShell(
                            api = api,
                            admin = admin!!,
                            darkMode = darkMode,
                            onToggleDark = {
                                darkMode = !darkMode
                                api.setDarkMode(darkMode)
                            },
                            onSwitchToStudent = { inAdminMode = false },
                            onAdminLogout = {
                                admin = null
                                inAdminMode = false
                            }
                        )
                    }
                    learner != null -> {
                        StudentShell(
                            api = api,
                            learner = learner!!,
                            admin = admin,
                            darkMode = darkMode,
                            onToggleDark = {
                                darkMode = !darkMode
                                api.setDarkMode(darkMode)
                            },
                            onSwitchAccount = {
                                api.setLearnerToken("")
                                learner = null
                            },
                            onOpenAdmin = {
                                if (admin != null) {
                                    inAdminMode = true
                                }
                            },
                            onAdminAuthenticated = { adm ->
                                admin = adm
                                inAdminMode = true
                            }
                        )
                    }
                    else -> {
                        AuthScreen(
                            api = api,
                            onLearnerAuthenticated = { l ->
                                learner = l
                                inAdminMode = false
                            },
                            onAdminAuthenticated = { adm ->
                                admin = adm
                                inAdminMode = true
                            }
                        )
                    }
                }

                availableUpdate?.let { info ->
                    AlertDialog(
                        onDismissRequest = { if (!downloadingUpdate) availableUpdate = null },
                        title = {
                            Text(
                                text = "Update Available (${info.versionName})",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Installed: v${BuildConfig.VERSION_NAME} → New: ${info.versionName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = info.notes,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (downloadingUpdate) {
                                    LinearWavyProgressIndicator(
                                        progress = { downloadProgress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = "Downloading… ${(downloadProgress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                updateError?.let { err ->
                                    Text(
                                        text = err,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = !downloadingUpdate,
                                onClick = {
                                    updateError = null
                                    val readyFile = downloadedApk
                                    if (readyFile != null && readyFile.exists()) {
                                        val launched = AppUpdater.installApk(this@MainActivity, readyFile)
                                        if (!launched) {
                                            updateError = "Enable 'Allow from this source', then tap Install again."
                                        }
                                        return@Button
                                    }
                                    downloadingUpdate = true
                                    downloadProgress = 0f
                                    scope.launch {
                                        runCatching {
                                            AppUpdater.downloadApk(
                                                context = applicationContext,
                                                apkUrl = info.apkUrl,
                                                onProgress = { p -> downloadProgress = p }
                                            )
                                        }.onSuccess { file ->
                                            downloadingUpdate = false
                                            downloadedApk = file
                                            val launched = AppUpdater.installApk(this@MainActivity, file)
                                            if (!launched) {
                                                updateError = "Enable 'Allow from this source', then tap Install again."
                                            }
                                        }.onFailure { ex ->
                                            downloadingUpdate = false
                                            updateError = ex.message ?: "Download failed"
                                        }
                                    }
                                }
                            ) {
                                Text(if (downloadedApk != null) "Install" else "Update Now")
                            }
                        },
                        dismissButton = {
                            if (!downloadingUpdate) {
                                TextButton(onClick = { availableUpdate = null }) {
                                    Text("Later")
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
