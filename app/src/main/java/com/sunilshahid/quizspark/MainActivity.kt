package com.sunilshahid.quizspark

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.sunilshahid.quizspark.data.AdminUser
import com.sunilshahid.quizspark.data.Learner
import com.sunilshahid.quizspark.data.QuizSparkApi
import com.sunilshahid.quizspark.ui.screens.AdminShell
import com.sunilshahid.quizspark.ui.screens.AuthScreen
import com.sunilshahid.quizspark.ui.screens.StudentShell
import com.sunilshahid.quizspark.ui.theme.QuizSparkTheme

class MainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Permission result handled gracefully */ }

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

            LaunchedEffect(Unit) {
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
                                } else {
                                    api.setLearnerToken("")
                                    learner = null
                                }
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
            }
        }
    }
}
