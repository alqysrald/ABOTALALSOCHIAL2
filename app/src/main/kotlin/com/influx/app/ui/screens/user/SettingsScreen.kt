package com.influx.app.ui.screens.user

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.LanguagePickerSheet
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onOpenEditProfile: () -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val user by viewModel.currentUser.collectAsState()
    val hasAnyAdmin by viewModel.hasAnyAdmin.collectAsState()
    val language by viewModel.language.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()

    var name by remember(user?.id) { mutableStateOf(user?.name.orEmpty()) }
    var bio by remember(user?.id) { mutableStateOf(user?.bio.orEmpty()) }
    var phone by remember(user?.id) { mutableStateOf(user?.phone.orEmpty()) }
    var website by remember(user?.id) { mutableStateOf(user?.website.orEmpty()) }
    var work by remember(user?.id) { mutableStateOf(user?.work.orEmpty()) }
    var location by remember(user?.id) { mutableStateOf(user?.location.orEmpty()) }

    var privacyProfile by remember(user?.id) { mutableStateOf(user?.privacyProfile ?: "public") }
    var privacyPosts by remember(user?.id) { mutableStateOf(user?.privacyPosts ?: "public") }
    var onlineStatus by remember(user?.id) { mutableStateOf(user?.privacyOnlineStatus ?: true) }

    var showLanguageSheet by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("settings"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Language & Theme Card
            Surface(
                color = ext.cardBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(AppStrings.tr("language"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("settings_language_picker")
                            .clickable { showLanguageSheet = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Language, contentDescription = null, tint = AppColors.Primary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("${language.flag} ${language.displayName}", color = ext.textMain, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = ext.textSecondary)
                    }

                    HorizontalDivider(color = ext.divider)
                    Text("Theme", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("light" to AppStrings.tr("light_mode"), "dark" to AppStrings.tr("dark_mode"), "system" to "System").forEach { (mode, label) ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            // General Profile Edit Card
            Surface(
                color = ext.cardBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(AppStrings.tr("edit_profile"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedButton(
                        onClick = onOpenEditProfile,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_open_full_edit_profile")
                    ) {
                        Icon(Icons.Filled.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("تغيير الصورة والغلاف والاهتمامات")
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(AppStrings.tr("full_name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("النبذة التعريفية") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("رقم الهاتف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = website, onValueChange = { website = it }, label = { Text("موقع الويب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = work, onValueChange = { work = it }, label = { Text("العمل") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("الموقع") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = !isSaving,
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val res = viewModel.modulesRepo.updateGeneralSettings(
                                    mapOf(
                                        "name" to name.trim(),
                                        "bio" to bio.trim(),
                                        "phone" to phone.trim(),
                                        "website" to website.trim(),
                                        "work" to work.trim(),
                                        "location" to location.trim()
                                    )
                                )
                                when (res) {
                                    is RepoResult.Success -> {
                                        res.data?.let { viewModel.updateCurrentUserLocally(it) } ?: viewModel.refreshCurrentUser()
                                        snackbarHostState.showSnackbar("تم حفظ البيانات")
                                    }
                                    is RepoResult.Error -> snackbarHostState.showSnackbar(res.message)
                                }
                                isSaving = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_save_profile_button")
                    ) {
                        Text(AppStrings.tr("save"), color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Privacy Card
            Surface(
                color = ext.cardBg,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Privacy", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Online Status", color = ext.textMain, modifier = Modifier.weight(1f))
                        Switch(checked = onlineStatus, onCheckedChange = { onlineStatus = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("public" to AppStrings.tr("public"), "friends" to AppStrings.tr("friends"), "only_me" to AppStrings.tr("only_me")).forEach { (k, lbl) ->
                            FilterChip(selected = privacyPosts == k, onClick = { privacyPosts = k }, label = { Text(lbl) })
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val res = viewModel.modulesRepo.updatePrivacySettings(privacyProfile, privacyPosts, onlineStatus)
                                val msg = if (res is RepoResult.Success) "Privacy updated" else (res as RepoResult.Error).message
                                snackbarHostState.showSnackbar(msg)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(AppStrings.tr("save"))
                    }
                }
            }

            if (user?.isAdmin != true && !hasAnyAdmin) {
                Surface(
                    color = AppColors.LivePurple.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, AppColors.LivePurple.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = AppColors.LivePurple)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("تفعيل صلاحية المسؤول الأول", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Text(
                            "لم يتم تعيين مسؤول للتطبيق بعد. اضغط أدناه لترقية حسابك ليصبح المسؤول العام.",
                            color = ext.textSecondary,
                            fontSize = 12.sp
                        )
                        Button(
                            onClick = {
                                viewModel.claimInitialAdmin { _, msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.LivePurple),
                            modifier = Modifier.fillMaxWidth().testTag("claim_initial_admin_button")
                        ) {
                            Text("ترقية حسابي إلى مسؤول", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (user != null && user?.kycStatus == "none") {
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("توثيق حساب المبدع", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("احصل على شارة التوثيق ومميزات المبدعين.", color = ext.textSecondary, fontSize = 12.sp)
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val r = viewModel.repo.requestCreatorVerification()
                                    val msg = if (r is RepoResult.Success) "تم إرسال طلب التوثيق" else (r as RepoResult.Error).message
                                    snackbarHostState.showSnackbar(msg)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Verified, contentDescription = null, modifier = Modifier.size(18.dp), tint = AppColors.Primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("طلب توثيق حساب مبدع")
                        }
                    }
                }
            }

            // Security & Logout
            OutlinedButton(
                onClick = { showPasswordDialog = true },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.tr("password"))
            }

            Button(
                onClick = { viewModel.logout() },
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_logout_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(AppStrings.tr("logout"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(
            currentLanguage = language,
            onSelect = { lang -> viewModel.setLanguage(lang) },
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showPasswordDialog) {
        var cur by remember { mutableStateOf("") }
        var newP by remember { mutableStateOf("") }
        var conf by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("password"), color = ext.textMain, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = cur, onValueChange = { cur = it }, label = { Text("Current") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newP, onValueChange = { newP = it }, label = { Text("New") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = conf, onValueChange = { conf = it }, label = { Text(AppStrings.tr("confirm_password")) }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = cur.isNotBlank() && newP.isNotBlank() && newP == conf,
                    onClick = {
                        scope.launch {
                            val r = viewModel.modulesRepo.changePassword(cur, newP, conf)
                            val msg = when (r) {
                                is RepoResult.Success -> r.data
                                is RepoResult.Error -> r.message
                            }
                            showPasswordDialog = false
                            snackbarHostState.showSnackbar(msg)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text(AppStrings.tr("save"), color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { showPasswordDialog = false }) { Text(AppStrings.tr("cancel")) } }
        )
    }
}
