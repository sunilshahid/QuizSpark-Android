package com.sunilshahid.quizspark.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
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
    var step by remember { mutableStateOf(AuthStep.SIGN_IN) }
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
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF4F46E5),
                                Color(0xFF7C3AED),
                                Color(0xFF0EA5E9)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = when (step) {
                    AuthStep.SIGN_UP -> "Create Account"
                    AuthStep.SIGN_IN -> "Sign in to QuizSpark"
                    AuthStep.FORGOT -> "Account Help"
                    AuthStep.ADMIN_LOGIN -> "Admin Sign In"
                },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = when (step) {
                    AuthStep.SIGN_UP -> "Sync your practice progress, streaks, and assigned tests."
                    AuthStep.SIGN_IN -> "Enter your username and password to continue."
                    AuthStep.FORGOT -> "Send a password reset or support request to an admin."
                    AuthStep.ADMIN_LOGIN -> "Sign in with your QuizSpark admin credentials."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )

            Spacer(Modifier.height(20.dp))

            // Quick mode switcher pill for Sign In / Create Account
            if (step == AuthStep.SIGN_IN || step == AuthStep.SIGN_UP) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = step == AuthStep.SIGN_IN,
                        onClick = {
                            error = ""; info = ""; step = AuthStep.SIGN_IN
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Sign In", fontWeight = FontWeight.SemiBold)
                    }
                    SegmentedButton(
                        selected = step == AuthStep.SIGN_UP,
                        onClick = {
                            error = ""; info = ""; step = AuthStep.SIGN_UP
                        },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Create Account", fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            ElevatedCard(
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AnimatedContent(targetState = step, label = "auth_step") { currentStep ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (currentStep) {
                            AuthStep.SIGN_IN -> {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.trim() },
                                    label = { Text("Username") },
                                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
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
                                            Icon(
                                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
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
                                                error = e.message ?: "Invalid username or password"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && username.isNotBlank() && password.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(if (loading) "Signing In..." else "Sign In", fontWeight = FontWeight.Bold)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    TextButton(onClick = { error = ""; info = ""; step = AuthStep.FORGOT }) {
                                        Text("Forgot password?")
                                    }
                                }
                            }

                            AuthStep.SIGN_UP -> {
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    label = { Text("Full Name") },
                                    leadingIcon = { Icon(Icons.Rounded.Person, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = {
                                        username = it.filter { ch -> ch.isLetterOrDigit() || ch == '_' || ch == '.' }
                                    },
                                    label = { Text("Username") },
                                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                OutlinedTextField(
                                    value = password,
                                    onValueChange = { password = it },
                                    label = { Text("Password") },
                                    supportingText = { Text("At least 4 characters") },
                                    leadingIcon = { Icon(Icons.Rounded.Lock, null) },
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
                                    shape = RoundedCornerShape(16.dp)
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
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    var genderMenu by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.weight(1.4f)) {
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
                                            shape = RoundedCornerShape(16.dp)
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
                                        .height(54.dp),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(if (loading) "Creating Account..." else "Create Account", fontWeight = FontWeight.Bold)
                                }
                            }

                            AuthStep.FORGOT -> {
                                OutlinedTextField(
                                    value = username,
                                    onValueChange = { username = it.trim() },
                                    label = { Text("Your Username") },
                                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = reqType == "password_reset",
                                        onClick = { reqType = "password_reset" },
                                        label = { Text("Password Reset") }
                                    )
                                    FilterChip(
                                        selected = reqType == "support",
                                        onClick = { reqType = "support" },
                                        label = { Text("General Help") }
                                    )
                                }
                                OutlinedTextField(
                                    value = reqMessage,
                                    onValueChange = { reqMessage = it },
                                    label = { Text("Message for Admin") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
                                )

                                Button(
                                    onClick = {
                                        error = ""
                                        info = ""
                                        loading = true
                                        scope.launch {
                                            try {
                                                api.submitSupportRequest(
                                                    username.trim().lowercase(),
                                                    reqType,
                                                    reqMessage.ifBlank { "Please reset my password." }
                                                )
                                                info = "Request sent! An admin will assist you shortly."
                                                reqMessage = ""
                                            } catch (e: Exception) {
                                                error = e.message ?: "Could not submit request"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && username.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(if (loading) "Sending..." else "Send Request", fontWeight = FontWeight.Bold)
                                }

                                TextButton(
                                    onClick = { error = ""; info = ""; step = AuthStep.SIGN_IN },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Back to Sign In")
                                }
                            }

                            AuthStep.ADMIN_LOGIN -> {
                                OutlinedTextField(
                                    value = adminEmail,
                                    onValueChange = { adminEmail = it.trim() },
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
                                            Icon(
                                                if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = null
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp)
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
                                                error = e.message ?: "Admin sign in failed"
                                            } finally {
                                                loading = false
                                            }
                                        }
                                    },
                                    enabled = !loading && adminEmail.isNotBlank() && password.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp),
                                    shape = RoundedCornerShape(18.dp)
                                ) {
                                    Text(if (loading) "Signing In..." else "Sign In as Admin", fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { error = ""; info = ""; step = AuthStep.SIGN_IN },
                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                ) {
                                    Text("Back to Student Sign In")
                                }
                            }
                        }

                        if (error.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(14.dp),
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
                                shape = RoundedCornerShape(14.dp),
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
                Spacer(Modifier.height(14.dp))
                TextButton(
                    onClick = {
                        error = ""
                        info = ""
                        password = ""
                        step = AuthStep.ADMIN_LOGIN
                    }
                ) {
                    Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Admin Sign In")
                }
            }
        }
    }
}
