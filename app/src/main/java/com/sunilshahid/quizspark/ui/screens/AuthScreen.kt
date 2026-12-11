package com.sunilshahid.quizspark.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sunilshahid.quizspark.data.AdminUser
import com.sunilshahid.quizspark.data.Learner
import com.sunilshahid.quizspark.data.QuizSparkApi
import kotlinx.coroutines.launch

private enum class AuthStep {
    SIGN_UP,
    SIGN_IN,
    FORGOT,
    ADMIN_LOGIN
}

@Composable
fun AuthScreen(
    api: QuizSparkApi,
    onLearnerAuthenticated: (Learner) -> Unit,
    onAdminAuthenticated: (AdminUser) -> Unit
) {
    var step by remember { mutableStateOf(AuthStep.SIGN_UP) }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf("Male") }
    var showPass by remember { mutableStateOf(false) }

    var reqType by remember { mutableStateOf("password_reset") }
    var reqMessage by remember { mutableStateOf("") }
    var adminEmail by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }

    val scope = rememberCoroutineScope()
    val genders = listOf("Male", "Female", "Other", "Prefer not to say")

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = when (step) {
                    AuthStep.SIGN_UP -> "Create Your Account"
                    AuthStep.SIGN_IN -> "Welcome Back"
                    AuthStep.FORGOT -> "Reset Password / Help"
                    AuthStep.ADMIN_LOGIN -> "Admin Sign In"
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = when (step) {
                    AuthStep.SIGN_UP -> "Set a unique username & password to keep your progress across devices."
                    AuthStep.SIGN_IN -> "Sign in with your username and password."
                    AuthStep.FORGOT -> "Send a password reset or help request to the admin."
                    AuthStep.ADMIN_LOGIN -> "Sign in with your QuizSpark Admin credentials."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(24.dp))

            ElevatedCard(
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(targetState = step, label = "auth_step") { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (currentStep) {
                            AuthStep.SIGN_UP -> {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Full Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' }
                                    },
                                    label = { Text("Unique Username") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password / PIN (4+ chars)") },
                                    singleLine = true,
                                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPass = !showPass }) {
                                            Icon(
                                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedTextField(
                                        value = age,
                                        onValueChange = { age = it.filter(Char::isDigit) },
                                        label = { Text("Age") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                        shape = MaterialTheme.shapes.medium
                                    )
                                    var genderMenu by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.weight(1.3f)) {
                                        OutlinedTextField(
                                            value = gender,
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Gender") },
                                            trailingIcon = {
                                                IconButton(onClick = { genderMenu = true }) {
                                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = MaterialTheme.shapes.medium
                                        )
                                        DropdownMenu(
                                            expanded = genderMenu,
                                            onDismissRequest = { genderMenu = false }
                                        ) {
                                            genders.forEach { g ->
                                                DropdownMenuItem(
                                                    text = { Text(g) },
                                                    onClick = {
                                                        gender = g
                                                        genderMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        error = ""
                                        loading = true
                                        scope.launch {
                                            try {
                                                val l = api.createLearner(
                                                    name = name.trim(),
                                                    username = username.trim().lowercase(),
                                                    password = password,
                                                    age = age.toIntOrNull() ?: 18,
                                                    gender = gender
                                                )
                                                onLearnerAuthenticated(l)
                                            } catch (e: Exception) {
                                                error = e.message ?: "Failed to create account"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && name.isNotBlank() && username.length >= 3 && password.length >= 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Text(if (loading) "Creating Account..." else "Start Practicing", fontWeight = FontWeight.Bold)
                                }

                                HorizontalDivider()

                                TextButton(
                                    onClick = {
                                        error = ""
                                        info = ""
                                        step = AuthStep.SIGN_IN
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Already have an account? Sign in", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            AuthStep.SIGN_IN -> {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.trim() },
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password / PIN") },
                                    singleLine = true,
                                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPass = !showPass }) {
                                            Icon(
                                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )

                                Button(
                                    onClick = {
                                        error = ""
                                        loading = true
                                        scope.launch {
                                            try {
                                                val l = api.loginLearner(username.trim().lowercase(), password)
                                                onLearnerAuthenticated(l)
                                            } catch (e: Exception) {
                                                error = e.message ?: "Sign in failed"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && username.isNotBlank() && password.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Text(if (loading) "Signing In..." else "Sign In", fontWeight = FontWeight.Bold)
                                }

                                HorizontalDivider()

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    TextButton(onClick = {
                                        error = ""
                                        info = ""
                                        step = AuthStep.FORGOT
                                    }) {
                                        Text("Forgot password? Request reset", fontWeight = FontWeight.SemiBold)
                                    }
                                    TextButton(onClick = {
                                        error = ""
                                        info = ""
                                        step = AuthStep.SIGN_UP
                                    }) {
                                        Text("Don't have an account? Create one")
                                    }
                                }
                            }

                            AuthStep.FORGOT -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = reqType == "password_reset",
                                        onClick = { reqType = "password_reset" },
                                        label = { Text("Reset Password") }
                                    )
                                    FilterChip(
                                        selected = reqType == "other",
                                        onClick = { reqType = "other" },
                                        label = { Text("Other Help") }
                                    )
                                }
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.trim() },
                                    label = { Text(if (reqType == "other") "Username (Optional)" else "Your Username") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                OutlinedTextField(
                                    value = reqMessage,
                                    onValueChange = { reqMessage = it },
                                    label = { Text("Message") },
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )

                                Button(
                                    onClick = {
                                        error = ""
                                        info = ""
                                        loading = true
                                        scope.launch {
                                            try {
                                                info = api.submitSupportRequest(
                                                    username.trim().lowercase(),
                                                    reqType,
                                                    reqMessage.trim()
                                                )
                                                reqMessage = ""
                                            } catch (e: Exception) {
                                                error = e.message ?: "Failed to send request"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Text(if (loading) "Sending..." else "Send Request to Admin", fontWeight = FontWeight.Bold)
                                }

                                TextButton(
                                    onClick = {
                                        error = ""
                                        info = ""
                                        step = AuthStep.SIGN_IN
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Back to Sign In", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            AuthStep.ADMIN_LOGIN -> {
                                OutlinedTextField(
                                    value = adminEmail,
                                    onValueChange = { adminEmail = it.trim() },
                                    label = { Text("Admin Email") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Admin Password") },
                                    singleLine = true,
                                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPass = !showPass }) {
                                            Icon(
                                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium
                                )

                                Button(
                                    onClick = {
                                        error = ""
                                        loading = true
                                        scope.launch {
                                            try {
                                                val adm = api.adminLogin(adminEmail.trim(), password)
                                                onAdminAuthenticated(adm)
                                            } catch (e: Exception) {
                                                error = e.message ?: "Admin login failed"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && adminEmail.isNotBlank() && password.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = MaterialTheme.shapes.large
                                ) {
                                    Text(if (loading) "Signing In..." else "Sign In as Admin", fontWeight = FontWeight.Bold)
                                }

                                TextButton(
                                    onClick = {
                                        error = ""
                                        step = AuthStep.SIGN_UP
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Back to Student Sign Up")
                                }
                            }
                        }

                        if (error.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = error,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        if (info.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = info,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (step != AuthStep.ADMIN_LOGIN) {
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = {
                    error = ""
                    info = ""
                    step = AuthStep.ADMIN_LOGIN
                }) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Admin Sign In")
                }
            }
        }
    }
}
