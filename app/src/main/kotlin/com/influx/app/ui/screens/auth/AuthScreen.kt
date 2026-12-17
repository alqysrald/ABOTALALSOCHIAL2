package com.influx.app.ui.screens.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.R
import com.influx.app.config.AppConfig
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.components.LanguagePickerSheet
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors

@Composable
fun AuthScreen(
    isLoading: Boolean,
    authMessage: String?,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onClearMessage: () -> Unit,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String, String, String) -> Unit,
    onForgotPassword: (String, (String) -> Unit) -> Unit
) {
    val ext = LocalInfluxColors.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Login, 1 = Register
    var passwordVisible by remember { mutableStateOf(false) }

    // Login state
    var loginInput by remember { mutableStateOf("") }
    var loginPassword by remember { mutableStateOf("") }

    // Register state
    var regName by remember { mutableStateOf("") }
    var regUsername by remember { mutableStateOf("") }
    var regEmail by remember { mutableStateOf("") }
    var regPassword by remember { mutableStateOf("") }
    var regConfirmPassword by remember { mutableStateOf("") }

    var showForgotDialog by remember { mutableStateOf(false) }
    var showLangSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
    ) {
        // Curved #3EAFFF Header matching Flutter AuthPage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 40.dp, bottomEnd = 40.dp))
                .background(AppColors.Primary)
                .statusBarsPadding()
                .padding(bottom = 32.dp)
        ) {
            TextButton(
                onClick = { showLangSheet = true },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .testTag("auth_language_button")
            ) {
                Text(
                    text = "${currentLanguage.flag} ${currentLanguage.code.uppercase()}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.abutalal_launcher_icon_1797518673086),
                    contentDescription = AppConfig.APP_NAME,
                    modifier = Modifier
                        .size(80.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = AppConfig.APP_NAME,
                    color = Color.White,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = AppStrings.tr("welcome_social_world"),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 14.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 24.dp)
        ) {
            if (!authMessage.isNullOrBlank()) {
                Surface(
                    color = AppColors.Error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = AppColors.Error)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = authMessage,
                            color = ext.textMain,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearMessage) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", tint = ext.textSecondary)
                        }
                    }
                }
            }

            // Tab Switcher
            Surface(
                color = ext.cardBg,
                shape = RoundedCornerShape(15.dp),
                border = ButtonDefaults.outlinedButtonBorder(enabled = true),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                ) {
                    listOf(AppStrings.tr("login"), AppStrings.tr("register")).forEachIndexed { idx, label ->
                        val active = selectedTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) AppColors.Primary else Color.Transparent)
                                .testTag("auth_tab_$idx")
                                .clickable {
                                    selectedTab = idx
                                    onClearMessage()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else ext.textSecondary,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (selectedTab == 0) {
                AuthField(
                    value = loginInput,
                    onValueChange = { loginInput = it },
                    hint = AppStrings.tr("email_or_username"),
                    icon = Icons.Filled.Person,
                    testTag = "login_email_input"
                )
                Spacer(modifier = Modifier.height(14.dp))
                AuthField(
                    value = loginPassword,
                    onValueChange = { loginPassword = it },
                    hint = AppStrings.tr("password"),
                    icon = Icons.Filled.Lock,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    testTag = "login_password_input"
                )
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    TextButton(
                        onClick = { showForgotDialog = true },
                        modifier = Modifier.testTag("forgot_password_button")
                    ) {
                        Text(
                            text = AppStrings.tr("forgot_password"),
                            color = AppColors.Primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                GradientPrimaryButton(
                    text = AppStrings.tr("login"),
                    isLoading = isLoading,
                    onClick = { onLogin(loginInput, loginPassword) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login_submit_button")
                )
            } else {
                AuthField(
                    value = regName,
                    onValueChange = { regName = it },
                    hint = AppStrings.tr("full_name"),
                    icon = Icons.Filled.Person,
                    testTag = "register_name_input"
                )
                Spacer(modifier = Modifier.height(12.dp))
                AuthField(
                    value = regUsername,
                    onValueChange = { regUsername = it },
                    hint = AppStrings.tr("username"),
                    icon = Icons.Filled.AlternateEmail,
                    testTag = "register_username_input"
                )
                Spacer(modifier = Modifier.height(12.dp))
                AuthField(
                    value = regEmail,
                    onValueChange = { regEmail = it },
                    hint = AppStrings.tr("email"),
                    icon = Icons.Filled.Email,
                    keyboardType = KeyboardType.Email,
                    testTag = "register_email_input"
                )
                Spacer(modifier = Modifier.height(12.dp))
                AuthField(
                    value = regPassword,
                    onValueChange = { regPassword = it },
                    hint = AppStrings.tr("password"),
                    icon = Icons.Filled.Lock,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    testTag = "register_password_input"
                )
                Spacer(modifier = Modifier.height(12.dp))
                AuthField(
                    value = regConfirmPassword,
                    onValueChange = { regConfirmPassword = it },
                    hint = AppStrings.tr("confirm_password"),
                    icon = Icons.Filled.Lock,
                    isPassword = true,
                    passwordVisible = passwordVisible,
                    onTogglePassword = { passwordVisible = !passwordVisible },
                    testTag = "register_confirm_password_input"
                )
                Spacer(modifier = Modifier.height(20.dp))
                GradientPrimaryButton(
                    text = AppStrings.tr("register"),
                    isLoading = isLoading,
                    onClick = { onRegister(regName, regUsername, regEmail, regPassword, regConfirmPassword) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("register_submit_button")
                )
            }
        }
    }

    if (showForgotDialog) {
        var resetEmail by remember { mutableStateOf("") }
        var resetStatus by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("forgot_password"), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(AppStrings.tr("forgot_password_desc"), color = ext.textSecondary, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = { resetEmail = it },
                        label = { Text(AppStrings.tr("email")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!resetStatus.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(resetStatus!!, color = AppColors.Primary, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (resetEmail.isNotBlank()) {
                            onForgotPassword(resetEmail) { msg -> resetStatus = msg }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(AppStrings.tr("send_reset_link"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDialog = false }) {
                    Text(AppStrings.tr("close"))
                }
            }
        )
    }

    if (showLangSheet) {
        LanguagePickerSheet(
            currentLanguage = currentLanguage,
            onSelect = onLanguageChange,
            onDismiss = { showLangSheet = false }
        )
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    icon: ImageVector,
    isPassword: Boolean = false,
    passwordVisible: Boolean = false,
    onTogglePassword: (() -> Unit)? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    testTag: String
) {
    val ext = LocalInfluxColors.current
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = ext.textSecondary) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = AppColors.Primary) },
        trailingIcon = if (isPassword && onTogglePassword != null) {
            {
                IconButton(onClick = onTogglePassword) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = "Toggle password",
                        tint = ext.textSecondary
                    )
                }
            }
        } else null,
        visualTransformation = if (isPassword && !passwordVisible) PasswordVisualTransformation() else VisualTransformation.None,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = ext.cardBg,
            unfocusedContainerColor = ext.cardBg,
            focusedBorderColor = AppColors.Primary,
            unfocusedBorderColor = ext.divider
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    )
}
