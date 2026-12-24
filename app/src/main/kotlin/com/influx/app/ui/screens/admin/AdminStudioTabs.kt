package com.influx.app.ui.screens.admin

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.*
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.AnimatedBrandWaveHeader
import com.influx.app.ui.components.BrandGlassCard
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.AppFonts
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

private data class BrandPreset(
    val label: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String
)

private val brandPresets = listOf(
    BrandPreset("أزرق وأبيض وأحمر", "#1565C0", "#0D47A1", "#D32F2F"),
    BrandPreset("ملكي عميق", "#0D47A1", "#082C6C", "#EF4444"),
    BrandPreset("أزرق سماوي وزمردي", "#0284C7", "#0369A1", "#059669"),
    BrandPreset("أحمر قرمزي وأزرق", "#B91C1C", "#1E3A8A", "#2563EB")
)

/**
 * Tab 1: Branding, Colors, Animated Effects & Fonts (incl. custom .ttf/.otf upload)
 */
@Composable
internal fun AdminIdentityTab(
    viewModel: InfluxViewModel,
    brandConfigInitial: BrandConfig,
    appControl: AppControlModel?,
    features: FeatureFlags,
    tickerEnabledInitial: Boolean,
    tickerTextInitial: String,
    currencyInitial: String,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var appName by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.appName) }
    var tagline by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.tagline) }
    var logoUrl by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.logoUrl) }
    var primaryHex by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.primaryHex) }
    var secondaryHex by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.secondaryHex) }
    var accentHex by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.accentHex) }
    var fontKey by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.fontFamilyKey) }
    var customFontUrl by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.customFontUrl) }
    var enableGradients by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.enableGradients) }
    var enableWaves by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.enableWaves) }
    var enableGlass by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.enableGlass) }

    var isUploadingLogo by remember { mutableStateOf(false) }
    var isUploadingFont by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingLogo = true
                when (val r = viewModel.repo.adminUploadAsset(context, uri, "branding/logo")) {
                    is RepoResult.Success -> {
                        logoUrl = r.data
                        snackbar.showSnackbar("تم رفع الشعار بنجاح")
                    }
                    is RepoResult.Error -> snackbar.showSnackbar(r.message)
                }
                isUploadingLogo = false
            }
        }
    }

    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isUploadingFont = true
                when (val r = viewModel.repo.adminUploadAsset(context, uri, "branding/fonts")) {
                    is RepoResult.Success -> {
                        customFontUrl = r.data
                        fontKey = "custom"
                        val previewConfig = brandConfigInitial.copy(
                            appName = appName.trim().ifBlank { "ABOTALAL" },
                            fontFamilyKey = "custom",
                            customFontUrl = r.data
                        )
                        viewModel.applyBrandConfig(previewConfig)
                        snackbar.showSnackbar("تم رفع وتطبيق الخط المخصص بنجاح!")
                    }
                    is RepoResult.Error -> snackbar.showSnackbar(r.message)
                }
                isUploadingFont = false
            }
        }
    }

    val previewPrimary = AppColors.parseHex(primaryHex, ext.primary)
    val previewSecondary = AppColors.parseHex(secondaryHex, ext.brandBlue)
    val previewAccent = AppColors.parseHex(accentHex, ext.accentRed)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live Brand Preview Card
        BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (enableGradients) {
                            Brush.linearGradient(listOf(previewSecondary, previewPrimary, previewAccent))
                        } else {
                            Brush.linearGradient(listOf(previewPrimary, previewPrimary))
                        }
                    )
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (logoUrl.isNotBlank()) {
                        AsyncImage(
                            model = logoUrl,
                            contentDescription = "App logo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = appName.take(2).uppercase().ifBlank { "AB" },
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 18.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = appName.ifBlank { "ABOTALAL" },
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 22.sp
                        )
                        Text(
                            text = tagline.ifBlank { "منصة التواصل والمبدعين" },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 12.sp
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("معاينة فورية للهوية والألوان والخط", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    text = "مرحباً بكم في ${appName.ifBlank { "ABOTALAL" }} — هذا نص تجريبي لمعاينة الخط المختار.",
                    color = ext.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = AppFonts.resolve(fontKey, null)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(previewPrimary).border(1.dp, Color.White, CircleShape))
                    Box(Modifier.size(26.dp).clip(CircleShape).background(previewSecondary).border(1.dp, Color.White, CircleShape))
                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White).border(1.dp, ext.divider, CircleShape))
                    Box(Modifier.size(26.dp).clip(CircleShape).background(previewAccent).border(1.dp, Color.White, CircleShape))
                }
            }
        }

        // Identity text fields & logo
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("بيانات الهوية والشعار", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                OutlinedTextField(
                    value = appName,
                    onValueChange = { appName = it },
                    label = { Text("اسم التطبيق") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_brand_name_input")
                )
                OutlinedTextField(
                    value = tagline,
                    onValueChange = { tagline = it },
                    label = { Text("الوصف المختصر / الشعار النصي") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = logoUrl,
                    onValueChange = { logoUrl = it },
                    label = { Text("رابط الشعار (Logo URL)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    enabled = !isUploadingLogo,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isUploadingLogo) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.primary)
                    } else {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("رفع شعار جديد من الجهاز")
                    }
                }
            }
        }

        // Color Presets & Hex Inputs
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الألوان والأنماط الجاهزة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    brandPresets.forEach { preset ->
                        FilterChip(
                            selected = primaryHex.equals(preset.primaryHex, true) && accentHex.equals(preset.accentHex, true),
                            onClick = {
                                primaryHex = preset.primaryHex
                                secondaryHex = preset.secondaryHex
                                accentHex = preset.accentHex
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(AppColors.parseHex(preset.primaryHex, ext.primary)))
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(AppColors.parseHex(preset.accentHex, ext.accentRed)))
                                    Text(preset.label, fontSize = 12.sp)
                                }
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = primaryHex,
                    onValueChange = { primaryHex = it },
                    label = { Text("اللون الأساسي (Primary Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secondaryHex,
                    onValueChange = { secondaryHex = it },
                    label = { Text("اللون الثانوي / العميق (Secondary Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = accentHex,
                    onValueChange = { accentHex = it },
                    label = { Text("لون التمييز / الأحمر (Accent Hex)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Font Picker & Custom Font Upload
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("خطوط التطبيق والخط المخصص", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                AppFonts.options.forEach { opt ->
                    val selected = fontKey == opt.key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) ext.primary.copy(alpha = 0.12f) else Color.Transparent)
                            .border(
                                width = 1.dp,
                                color = if (selected) ext.primary else ext.divider,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .minimumInteractiveComponentSize()
                            .clickable { fontKey = opt.key }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { fontKey = opt.key },
                            colors = RadioButtonDefaults.colors(selectedColor = ext.primary)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opt.labelAr, fontFamily = opt.family, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("أبجد هوز — ABOTALAL 2026", fontFamily = opt.family, color = ext.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
                HorizontalDivider(color = ext.divider)
                OutlinedTextField(
                    value = customFontUrl,
                    onValueChange = {
                        customFontUrl = it
                        if (it.isNotBlank()) fontKey = "custom"
                    },
                    label = { Text("رابط خط مخصص (.ttf / .otf)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { fontPicker.launch(arrayOf("font/*", "application/octet-stream", "*/*")) },
                    enabled = !isUploadingFont,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isUploadingFont) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.primary)
                    } else {
                        Icon(Icons.Filled.FontDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("رفع ملف خط مخصص (.ttf / .otf)")
                    }
                }
            }
        }

        // Visual Effects Toggles
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("المؤثرات البصرية الفاخرة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                SwitchRow("تفعيل التدرجات اللونية (Gradients)", enableGradients) { enableGradients = it }
                SwitchRow("تفعيل التموجات المتحركة (Waves)", enableWaves) { enableWaves = it }
                SwitchRow("تفعيل التأثير الزجاجي (Glass Cards)", enableGlass) { enableGlass = it }
            }
        }

        GradientPrimaryButton(
            text = "حفظ وتطبيق الهوية فوراً",
            isLoading = isSaving,
            onClick = {
                scope.launch {
                    isSaving = true
                    val updatedBrand = brandConfigInitial.copy(
                        appName = appName.trim().ifBlank { "ABOTALAL" },
                        tagline = tagline.trim().ifBlank { "منصة التواصل والمبدعين" },
                        logoUrl = logoUrl.trim(),
                        primaryHex = primaryHex.trim().ifBlank { "#1565C0" },
                        secondaryHex = secondaryHex.trim().ifBlank { "#0D47A1" },
                        accentHex = accentHex.trim().ifBlank { "#D32F2F" },
                        fontFamilyKey = fontKey,
                        customFontUrl = customFontUrl.trim(),
                        enableGradients = enableGradients,
                        enableWaves = enableWaves,
                        enableGlass = enableGlass
                    )
                    when (
                        val res = viewModel.repo.adminSaveAppNameAndBrand(
                            appName = updatedBrand.appName,
                            maintenanceMode = appControl?.maintenanceMode ?: false,
                            maintenanceMessage = appControl?.maintenanceMessage ?: "",
                            agoraAppId = appControl?.agoraAppId ?: "",
                            tickerEnabled = tickerEnabledInitial,
                            tickerText = tickerTextInitial,
                            currencySymbol = currencyInitial,
                            featureFlags = features,
                            brandConfig = updatedBrand
                        )
                    ) {
                        is RepoResult.Success -> {
                            viewModel.applyBrandConfig(updatedBrand)
                            viewModel.refreshAppSettings()
                            snackbar.showSnackbar("تم حفظ وتطبيق الهوية والألوان والخط مباشرة!")
                        }
                        is RepoResult.Error -> snackbar.showSnackbar(res.message)
                    }
                    isSaving = false
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("admin_save_brand_button")
        )
    }
}

/**
 * Tab 2: Full Wallet Control (Overview, Deposit Requests, Manual Credit/Debit, Logs, Limits)
 */
@Composable
internal fun AdminWalletTab(
    viewModel: InfluxViewModel,
    brandConfigInitial: BrandConfig,
    appControl: AppControlModel?,
    features: FeatureFlags,
    tickerEnabledInitial: Boolean,
    tickerTextInitial: String,
    currencyInitial: String,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var overview by remember { mutableStateOf<AdminWalletOverview?>(null) }
    var deposits by remember { mutableStateOf<List<DepositRequestItem>>(emptyList()) }
    var logs by remember { mutableStateOf<List<AdminWalletLogRow>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    var currency by remember(currencyInitial) { mutableStateOf(currencyInitial) }
    var minDeposit by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.minDeposit.toString()) }
    var maxWithdrawal by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.maxWithdrawal.toString()) }

    var adjustUserId by remember { mutableStateOf("") }
    var adjustAmount by remember { mutableStateOf("") }
    var adjustNote by remember { mutableStateOf("تعديل إداري للرصيد") }
    var isSavingSettings by remember { mutableStateOf(false) }

    fun loadAll() {
        scope.launch {
            isLoading = true
            overview = viewModel.repo.adminGetWalletOverview(currency.ifBlank { "$" })
            deposits = viewModel.repo.adminListDepositRequests()
            logs = viewModel.repo.adminListAllWalletLogs()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    val sym = currency.ifBlank { "$" }
    val ov = overview ?: AdminWalletOverview(currencySymbol = sym)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (isLoading && overview == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ext.primary)
            }
        }

        // KPI Row
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WalletKpiCard("إجمالي الأرصدة", "$sym${String.format("%.2f", ov.totalBalance)}", ext.primary, Modifier.weight(1f))
            WalletKpiCard("إجمالي الإيداعات", "$sym${String.format("%.2f", ov.totalCredits)}", AppColors.Success, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            WalletKpiCard("إجمالي المسحوبات", "$sym${String.format("%.2f", ov.totalDebits)}", ext.accentRed, Modifier.weight(1f))
            WalletKpiCard("طلبات معلقة (${ov.pendingDepositsCount})", "$sym${String.format("%.2f", ov.pendingDepositsAmount)}", AppColors.Warning, Modifier.weight(1f))
        }

        // Wallet Rules & Limits
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إعدادات وحدود المحفظة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currency,
                        onValueChange = { currency = it },
                        label = { Text("العملة") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minDeposit,
                        onValueChange = { minDeposit = it },
                        label = { Text("أدنى إيداع") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = maxWithdrawal,
                        onValueChange = { maxWithdrawal = it },
                        label = { Text("أعلى سحب") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    enabled = !isSavingSettings,
                    onClick = {
                        scope.launch {
                            isSavingSettings = true
                            val updatedBrand = brandConfigInitial.copy(
                                minDeposit = minDeposit.toDoubleOrNull() ?: 5.0,
                                maxWithdrawal = maxWithdrawal.toDoubleOrNull() ?: 5000.0
                            )
                            when (
                                val r = viewModel.repo.adminSaveAppNameAndBrand(
                                    appName = updatedBrand.appName,
                                    maintenanceMode = appControl?.maintenanceMode ?: false,
                                    maintenanceMessage = appControl?.maintenanceMessage ?: "",
                                    agoraAppId = appControl?.agoraAppId ?: "",
                                    tickerEnabled = tickerEnabledInitial,
                                    tickerText = tickerTextInitial,
                                    currencySymbol = currency.trim().ifBlank { "$" },
                                    featureFlags = features,
                                    brandConfig = updatedBrand
                                )
                            ) {
                                is RepoResult.Success -> {
                                    viewModel.applyBrandConfig(updatedBrand)
                                    viewModel.refreshAppSettings()
                                    snackbar.showSnackbar("تم حفظ إعدادات المحفظة")
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                            isSavingSettings = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("حفظ حدود المحفظة والعملة") }
            }
        }

        // Manual Adjustment
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إضافة أو خصم رصيد يدوي لمستخدم", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = adjustUserId,
                        onValueChange = { adjustUserId = it },
                        label = { Text("معرف المستخدم (ID)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = adjustAmount,
                        onValueChange = { adjustAmount = it },
                        label = { Text("المبلغ (+/-)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = adjustNote,
                    onValueChange = { adjustNote = it },
                    label = { Text("السبب / الملاحظة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                GradientPrimaryButton(
                    text = "تنفيذ العملية",
                    enabled = adjustUserId.toIntOrNull() != null && (adjustAmount.toDoubleOrNull() ?: 0.0) != 0.0,
                    onClick = {
                        val uid = adjustUserId.toIntOrNull() ?: return@GradientPrimaryButton
                        val amt = adjustAmount.toDoubleOrNull() ?: return@GradientPrimaryButton
                        scope.launch {
                            when (val r = viewModel.repo.adminAdjustWallet(uid, amt, adjustNote.trim())) {
                                is RepoResult.Success -> {
                                    adjustAmount = ""
                                    snackbar.showSnackbar("تم تعديل الرصيد بنجاح")
                                    loadAll()
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Pending Deposit Requests
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("طلبات الشحن والإيداع", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { loadAll() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "تحديث", tint = ext.primary)
                    }
                }
                if (deposits.isEmpty()) {
                    Text(
                        "لا توجد طلبات شحن حالياً (تأكد من تشغيل supabase_schema_v2_upgrade.sql لتفعيل جدول طلبات الشحن).",
                        color = ext.textSecondary,
                        fontSize = 12.sp
                    )
                } else {
                    deposits.forEach { dep ->
                        Surface(
                            color = ext.divider.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CustomAvatar(imageUrl = dep.userAvatar, name = dep.userName, size = 36.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dep.userName, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${dep.gateway} • ${dep.referenceNote.orEmpty()}", color = ext.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text("$sym${String.format("%.2f", dep.amount)}", color = AppColors.Success, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                }
                                if (dep.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    when (val r = viewModel.repo.adminReviewDeposit(dep, true)) {
                                                        is RepoResult.Success -> {
                                                            snackbar.showSnackbar("تمت الموافقة وشحن الرصيد")
                                                            loadAll()
                                                        }
                                                        is RepoResult.Error -> snackbar.showSnackbar(r.message)
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AppColors.Success),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) { Text("موافقة", color = Color.White, fontSize = 12.sp) }
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    when (val r = viewModel.repo.adminReviewDeposit(dep, false)) {
                                                        is RepoResult.Success -> {
                                                            snackbar.showSnackbar("تم رفض الطلب")
                                                            loadAll()
                                                        }
                                                        is RepoResult.Error -> snackbar.showSnackbar(r.message)
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentRed),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) { Text("رفض", fontSize = 12.sp) }
                                    }
                                } else {
                                    Text("الحالة: ${dep.status}", color = if (dep.status == "completed") AppColors.Success else ext.accentRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Wallet Logs
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("سجل حركات المحفظة (${logs.size})", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (logs.isEmpty()) {
                    Text("لا توجد حركات مالية مسجلة بعد.", color = ext.textSecondary, fontSize = 12.sp)
                } else {
                    logs.take(30).forEach { row ->
                        val isCredit = row.type == "credit"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isCredit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = if (isCredit) AppColors.Success else ext.accentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(row.userName, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(row.description ?: row.action, color = ext.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                text = "${if (isCredit) "+" else "-"}$sym${String.format("%.2f", row.amount)}",
                                color = if (isCredit) AppColors.Success else ext.accentRed,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        HorizontalDivider(color = ext.divider)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletKpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, color.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, color = ext.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Tab 4: Screens, Feature Modules, Maintenance, News Ticker & Custom Pages CRUD
 */
@Composable
internal fun AdminModulesAndPagesTab(
    viewModel: InfluxViewModel,
    brandConfigInitial: BrandConfig,
    appControl: AppControlModel?,
    features: FeatureFlags,
    tickerEnabledInitial: Boolean,
    tickerTextInitial: String,
    currencyInitial: String,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val customPages by viewModel.customPages.collectAsState()

    var maintenance by remember(appControl) { mutableStateOf(appControl?.maintenanceMode ?: false) }
    var maintenanceMsg by remember(appControl) { mutableStateOf(appControl?.maintenanceMessage ?: "") }
    var tickerEnabled by remember(tickerEnabledInitial) { mutableStateOf(tickerEnabledInitial) }
    var tickerText by remember(tickerTextInitial) { mutableStateOf(tickerTextInitial) }

    var liveStreaming by remember(features) { mutableStateOf(features.liveStreaming) }
    var reelsSystem by remember(features) { mutableStateOf(features.reelsSystem) }
    var groupsSystem by remember(features) { mutableStateOf(features.groupsSystem) }
    var marketplaceSystem by remember(features) { mutableStateOf(features.marketplaceSystem) }
    var pagesSystem by remember(features) { mutableStateOf(features.pagesSystem) }
    var creatorCampaigns by remember(features) { mutableStateOf(features.creatorCampaigns) }
    var watchSystem by remember(features) { mutableStateOf(features.watchSystem) }
    var chatSystem by remember(features) { mutableStateOf(features.chatSystem) }
    var walletSystem by remember(features) { mutableStateOf(features.walletSystem) }
    var badgeSystem by remember(features) { mutableStateOf(features.badgeSystem) }
    var blogsSystem by remember(features) { mutableStateOf(features.blogsSystem) }
    var eventsSystem by remember(features) { mutableStateOf(features.eventsSystem) }
    var forumSystem by remember(features) { mutableStateOf(features.forumSystem) }
    var threadsSystem by remember(features) { mutableStateOf(features.threadsSystem) }
    var countryFilter by remember(features) { mutableStateOf(features.countryFilter) }
    var memoriesSystem by remember(features) { mutableStateOf(features.memoriesSystem) }
    var isSaving by remember { mutableStateOf(false) }

    var pageTitle by remember { mutableStateOf("") }
    var pageSlug by remember { mutableStateOf("") }
    var pageBody by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الصيانة والشريط الإخباري", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                SwitchRow("وضع الصيانة", maintenance) { maintenance = it }
                OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("رسالة الصيانة") }, modifier = Modifier.fillMaxWidth())
                HorizontalDivider(color = ext.divider)
                SwitchRow("تفعيل الشريط الإخباري", tickerEnabled) { tickerEnabled = it }
                OutlinedTextField(value = tickerText, onValueChange = { tickerText = it }, label = { Text("نص الشريط الإخباري") }, modifier = Modifier.fillMaxWidth())
            }
        }

        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("تفعيل وتعطيل الشاشات والأقسام", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                SwitchRow("فيديوهات الريلز (Reels)", reelsSystem) { reelsSystem = it }
                SwitchRow("البث المباشر", liveStreaming) { liveStreaming = it }
                SwitchRow("المجموعات", groupsSystem) { groupsSystem = it }
                SwitchRow("المتجر", marketplaceSystem) { marketplaceSystem = it }
                SwitchRow("الصفحات والأعمال", pagesSystem) { pagesSystem = it }
                SwitchRow("الحملات والإعلانات", creatorCampaigns) { creatorCampaigns = it }
                SwitchRow("فيديوهات Watch", watchSystem) { watchSystem = it }
                SwitchRow("الدردشة والمكالمات", chatSystem) { chatSystem = it }
                SwitchRow("المحفظة", walletSystem) { walletSystem = it }
                SwitchRow("متجر الشارات", badgeSystem) { badgeSystem = it }
                SwitchRow("المدونة والأخبار", blogsSystem) { blogsSystem = it }
                SwitchRow("الفعاليات", eventsSystem) { eventsSystem = it }
                SwitchRow("المنتدى", forumSystem) { forumSystem = it }
                SwitchRow("المواضيع القصيرة", threadsSystem) { threadsSystem = it }
                SwitchRow("تصفية حسب الدولة", countryFilter) { countryFilter = it }
                SwitchRow("الذكريات", memoriesSystem) { memoriesSystem = it }
            }
        }

        GradientPrimaryButton(
            text = "حفظ إعدادات الشاشات والأقسام",
            isLoading = isSaving,
            onClick = {
                scope.launch {
                    isSaving = true
                    val newFlags = features.copy(
                        liveStreaming = liveStreaming,
                        reelsSystem = reelsSystem,
                        groupsSystem = groupsSystem,
                        marketplaceSystem = marketplaceSystem,
                        pagesSystem = pagesSystem,
                        creatorCampaigns = creatorCampaigns,
                        watchSystem = watchSystem,
                        chatSystem = chatSystem,
                        newsTicker = tickerEnabled,
                        countryFilter = countryFilter,
                        walletSystem = walletSystem,
                        badgeSystem = badgeSystem,
                        blogsSystem = blogsSystem,
                        eventsSystem = eventsSystem,
                        memoriesSystem = memoriesSystem,
                        forumSystem = forumSystem,
                        threadsSystem = threadsSystem
                    )
                    when (
                        val res = viewModel.repo.adminSaveAppNameAndBrand(
                            appName = brandConfigInitial.appName,
                            maintenanceMode = maintenance,
                            maintenanceMessage = maintenanceMsg.trim(),
                            agoraAppId = appControl?.agoraAppId ?: "",
                            tickerEnabled = tickerEnabled,
                            tickerText = tickerText.trim(),
                            currencySymbol = currencyInitial,
                            featureFlags = newFlags,
                            brandConfig = brandConfigInitial
                        )
                    ) {
                        is RepoResult.Success -> {
                            viewModel.refreshAppSettings()
                            viewModel.loadNewsTicker()
                            snackbar.showSnackbar("تم حفظ إعدادات الشاشات بنجاح!")
                        }
                        is RepoResult.Error -> snackbar.showSnackbar(res.message)
                    }
                    isSaving = false
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("admin_save_controls_button")
        )

        // Custom Pages Management
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إدارة الصفحات المخصصة (${customPages.size})", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                customPages.forEach { pg ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ext.divider.copy(alpha = 0.25f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pg.title, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("/${pg.slug}", color = ext.textSecondary, fontSize = 11.sp)
                        }
                        IconButton(onClick = {
                            pageTitle = pg.title
                            pageSlug = pg.slug
                            pageBody = pg.content ?: ""
                        }) {
                            Icon(Icons.Filled.Edit, contentDescription = "تعديل", tint = ext.primary)
                        }
                        IconButton(onClick = {
                            scope.launch {
                                when (val r = viewModel.repo.adminDeleteCustomPage(pg.id)) {
                                    is RepoResult.Success -> {
                                        viewModel.loadCustomPages()
                                        snackbar.showSnackbar("تم حذف الصفحة")
                                    }
                                    is RepoResult.Error -> snackbar.showSnackbar(r.message)
                                }
                            }
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "حذف", tint = ext.accentRed)
                        }
                    }
                }
                HorizontalDivider(color = ext.divider)
                OutlinedTextField(value = pageTitle, onValueChange = { pageTitle = it }, label = { Text("عنوان الصفحة") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pageSlug, onValueChange = { pageSlug = it }, label = { Text("المعرف بالإنجليزية (مثال: about-us)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = pageBody, onValueChange = { pageBody = it }, label = { Text("محتوى الصفحة") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedButton(
                    enabled = pageTitle.isNotBlank() && pageSlug.isNotBlank() && pageBody.isNotBlank(),
                    onClick = {
                        scope.launch {
                            when (val res = viewModel.repo.adminSaveCustomPage(pageTitle.trim(), pageSlug.trim(), pageBody.trim())) {
                                is RepoResult.Success -> {
                                    pageTitle = ""
                                    pageSlug = ""
                                    pageBody = ""
                                    viewModel.loadCustomPages()
                                    snackbar.showSnackbar("تم حفظ الصفحة بنجاح")
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(res.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("حفظ / إضافة الصفحة") }
            }
        }
    }
}

/**
 * Tab 5: Reports, Blog Publisher & Campaigns Moderation
 */
@Composable
internal fun AdminContentAndReportsTab(
    viewModel: InfluxViewModel,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currency by viewModel.currencySymbol.collectAsState()

    var reports by remember { mutableStateOf<List<ReportItem>>(emptyList()) }
    var campaigns by remember { mutableStateOf<List<CampaignModel>>(emptyList()) }
    var blogTitle by remember { mutableStateOf("") }
    var blogCat by remember { mutableStateOf("أخبار") }
    var blogBody by remember { mutableStateOf("") }

    fun loadAll() {
        scope.launch {
            reports = viewModel.repo.adminListReports()
            campaigns = viewModel.repo.adminListAllCampaigns()
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Blog Publisher
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("نشر خبر / مقال جديد", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                OutlinedTextField(value = blogTitle, onValueChange = { blogTitle = it }, label = { Text("عنوان المقال") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = blogCat, onValueChange = { blogCat = it }, label = { Text("التصنيف") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = blogBody, onValueChange = { blogBody = it }, label = { Text("المحتوى") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                GradientPrimaryButton(
                    text = "نشر المقال",
                    enabled = blogTitle.isNotBlank() && blogBody.isNotBlank(),
                    onClick = {
                        scope.launch {
                            when (val res = viewModel.repo.adminPublishBlog(blogTitle.trim(), blogCat.trim(), blogBody.trim())) {
                                is RepoResult.Success -> {
                                    blogTitle = ""
                                    blogBody = ""
                                    viewModel.loadNewsTicker()
                                    snackbar.showSnackbar("تم نشر المقال بنجاح")
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(res.message)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Campaigns Moderation
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("إدارة ومراجعة الحملات (${campaigns.size})", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    IconButton(onClick = { loadAll() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "تحديث", tint = ext.primary)
                    }
                }
                if (campaigns.isEmpty()) {
                    Text("لا توجد حملات إعلانية حالياً.", color = ext.textSecondary, fontSize = 12.sp)
                } else {
                    campaigns.forEach { camp ->
                        Surface(
                            color = ext.divider.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(camp.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${camp.brandName ?: camp.user?.name.orEmpty()} • ${camp.placement} • $currency${(camp.budgetTo ?: camp.budgetFrom ?: 0.0).toInt()}", color = ext.textSecondary, fontSize = 11.sp)
                                    }
                                    val stColor = when (camp.status) {
                                        "active" -> AppColors.Success
                                        "paused" -> AppColors.Warning
                                        else -> ext.textSecondary
                                    }
                                    Surface(color = stColor.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                        Text(camp.status, color = stColor, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val next = if (camp.status == "active") "paused" else "active"
                                            scope.launch {
                                                viewModel.repo.adminUpdateCampaignStatus(camp.id, next)
                                                loadAll()
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) { Text(if (camp.status == "active") "إيقاف مؤقت" else "تفعيل", fontSize = 12.sp) }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                viewModel.repo.adminDeleteCampaign(camp.id)
                                                snackbar.showSnackbar("تم حذف الحملة")
                                                loadAll()
                                            }
                                        },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentRed),
                                        modifier = Modifier.height(44.dp)
                                    ) { Text("حذف", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reports Moderation
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("البلاغات المرسلة (${reports.size})", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (reports.isEmpty()) {
                    Text("لا توجد بلاغات حالياً.", color = ext.textSecondary, fontSize = 12.sp)
                } else {
                    reports.forEach { rep ->
                        Surface(
                            color = ext.divider.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("بلاغ من: ${rep.reporterName}", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    val stCol = if (rep.status == "pending") AppColors.Warning else AppColors.Success
                                    Text(rep.status, color = stCol, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Text("السبب: ${rep.reason}", color = ext.accentRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                if (!rep.postContent.isNullOrBlank()) {
                                    Text(rep.postContent, color = ext.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                if (rep.status == "pending") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                scope.launch {
                                                    viewModel.repo.adminResolveReport(rep.id, "dismissed", null)
                                                    snackbar.showSnackbar("تم تجاهل البلاغ")
                                                    loadAll()
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(44.dp)
                                        ) { Text("تجاهل", fontSize = 12.sp) }
                                        if (rep.postId != null) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        viewModel.repo.adminResolveReport(rep.id, "resolved", rep.postId)
                                                        snackbar.showSnackbar("تم حذف المنشور")
                                                        viewModel.refreshFeed(isPullToRefresh = true)
                                                        loadAll()
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentRed),
                                                modifier = Modifier.weight(1f).height(44.dp)
                                            ) { Text("حذف المنشور", color = Color.White, fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tab 6: Agora & LiveKit Cloud Configuration + Live Connectivity Test + Secure Admin Secret Storage
 */
@Composable
internal fun AdminLiveEnginesTab(
    viewModel: InfluxViewModel,
    brandConfigInitial: BrandConfig,
    appControl: AppControlModel?,
    features: FeatureFlags,
    tickerEnabledInitial: Boolean,
    tickerTextInitial: String,
    currencyInitial: String,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var activeEngine by remember(brandConfigInitial) {
        mutableStateOf(if (brandConfigInitial.activeCallEngine == "agora") "agora" else "livekit")
    }
    var livekitEnabled by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.livekitEnabled) }
    var livekitUrl by remember(brandConfigInitial) {
        mutableStateOf(brandConfigInitial.livekitUrl.ifBlank { "wss://abotalal-jiwvr8he.livekit.cloud" })
    }
    var livekitApiKey by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.livekitApiKey) }
    var livekitApiSecret by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }

    var agoraEnabled by remember(brandConfigInitial) { mutableStateOf(brandConfigInitial.agoraEnabled) }
    var agoraAppId by remember(appControl) { mutableStateOf(appControl?.agoraAppId ?: "") }

    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<LiveKitTestResult?>(null) }
    var isSavingActive by remember { mutableStateOf(false) }
    var isSavingLivekit by remember { mutableStateOf(false) }
    var isSavingAgora by remember { mutableStateOf(false) }
    var isSavingSecret by remember { mutableStateOf(false) }

    val resolvedEngine = when {
        activeEngine == "livekit" && livekitEnabled -> "LiveKit Cloud"
        activeEngine == "agora" && agoraEnabled -> "Agora RTC"
        livekitEnabled -> "LiveKit Cloud (احتياطي)"
        agoraEnabled -> "Agora RTC (احتياطي)"
        else -> "معطّل (لا يوجد محرك نشط)"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1) Active Server Selector (completely independent — never requires the other provider)
        BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("السيرفر المعتمد للمكالمات والبث المباشر", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "المحرك الفعلي المستخدم الآن: $resolvedEngine\nكل خدمة منفصلة تماماً ولا تطلب بيانات الخدمة الأخرى.",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activeEngine == "livekit",
                        onClick = { activeEngine = "livekit" },
                        label = { Text("LiveKit Cloud ${if (livekitEnabled) "✓" else "(معطّل)"}", fontSize = 12.sp) },
                        modifier = Modifier.testTag("admin_select_livekit")
                    )
                    FilterChip(
                        selected = activeEngine == "agora",
                        onClick = { activeEngine = "agora" },
                        label = { Text("Agora RTC ${if (agoraEnabled) "✓" else "(معطّل)"}", fontSize = 12.sp) },
                        modifier = Modifier.testTag("admin_select_agora")
                    )
                }
                Button(
                    enabled = !isSavingActive,
                    onClick = {
                        scope.launch {
                            if (activeEngine == "livekit" && !livekitEnabled) {
                                snackbar.showSnackbar("يرجى تفعيل LiveKit أولاً من بطاقته أدناه ثم اعتماده.")
                                return@launch
                            }
                            if (activeEngine == "agora" && !agoraEnabled) {
                                snackbar.showSnackbar("يرجى تفعيل Agora أولاً من بطاقته أدناه ثم اعتماده.")
                                return@launch
                            }
                            isSavingActive = true
                            val baseBrand = brandConfigInitial.copy(
                                livekitEnabled = livekitEnabled,
                                livekitUrl = livekitUrl.trim(),
                                livekitApiKey = livekitApiKey.trim(),
                                agoraEnabled = agoraEnabled
                            )
                            when (val r = viewModel.repo.adminSaveActiveRtcEngine(activeEngine, features, baseBrand)) {
                                is RepoResult.Success -> {
                                    viewModel.applyBrandConfig(r.data)
                                    viewModel.refreshAppSettings()
                                    snackbar.showSnackbar("تم اعتماد ${if (activeEngine == "livekit") "LiveKit Cloud" else "Agora RTC"} مباشرة!")
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                            isSavingActive = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_activate_engine_button")
                ) {
                    if (isSavingActive) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text("اعتماد السيرفر المختار الآن", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2) LiveKit Cloud (Independent Card)
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Cloud, contentDescription = null, tint = ext.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("LiveKit Cloud (مستقل)", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (activeEngine == "livekit" && livekitEnabled) {
                        Surface(color = AppColors.Success.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text("معتمد", color = AppColors.Success, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
                SwitchRow(
                    label = if (livekitEnabled) "LiveKit مفعّل" else "LiveKit معطّل",
                    checked = livekitEnabled,
                    onCheckedChange = { livekitEnabled = it }
                )
                OutlinedTextField(
                    value = livekitUrl,
                    onValueChange = { livekitUrl = it },
                    label = { Text("LiveKit WebSocket URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_livekit_url_input")
                )
                OutlinedTextField(
                    value = livekitApiKey,
                    onValueChange = { livekitApiKey = it },
                    label = { Text("LiveKit API Key") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_livekit_key_input")
                )
                OutlinedButton(
                    enabled = !isTesting,
                    onClick = {
                        scope.launch {
                            isTesting = true
                            testResult = viewModel.repo.testLiveKitConnection(livekitUrl)
                            isTesting = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_test_livekit_button")
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ext.primary)
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("اختبار الاتصال بخادم LiveKit")
                    }
                }
                testResult?.let { res ->
                    Surface(
                        color = (if (res.reachable) AppColors.Success else ext.accentRed).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = res.message,
                            color = if (res.reachable) AppColors.Success else ext.accentRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // LiveKit Secret (admin-only RLS table)
                HorizontalDivider(color = ext.divider)
                Text("المفتاح السري لـ LiveKit (محمي RLS)", color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "يُحفظ في جدول app_admin_secrets للمسؤول فقط؛ ولتشغيل التوكن في المكالمات انشر دالة livekit-token من تبويب Supabase.",
                    color = ext.textSecondary,
                    fontSize = 11.sp
                )
                OutlinedTextField(
                    value = livekitApiSecret,
                    onValueChange = { livekitApiSecret = it },
                    label = { Text("LiveKit API Secret") },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = "إظهار/إخفاء"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = livekitApiSecret.isNotBlank() && !isSavingSecret,
                    onClick = {
                        scope.launch {
                            isSavingSecret = true
                            when (val r = viewModel.repo.adminSaveLiveKitSecret(livekitApiSecret)) {
                                is RepoResult.Success -> {
                                    livekitApiSecret = ""
                                    snackbar.showSnackbar("تم حفظ المفتاح السري بأمان في app_admin_secrets")
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                            isSavingSecret = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (isSavingSecret) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text("حفظ المفتاح السري بأمان")
                }

                Button(
                    enabled = !isSavingLivekit,
                    onClick = {
                        scope.launch {
                            isSavingLivekit = true
                            val baseBrand = brandConfigInitial.copy(agoraEnabled = agoraEnabled)
                            when (
                                val r = viewModel.repo.adminSaveLiveKitSettings(
                                    livekitEnabled = livekitEnabled,
                                    livekitUrl = livekitUrl,
                                    livekitApiKey = livekitApiKey,
                                    setAsActive = livekitEnabled,
                                    featureFlags = features,
                                    brandConfig = baseBrand
                                )
                            ) {
                                is RepoResult.Success -> {
                                    if (livekitEnabled) activeEngine = "livekit"
                                    viewModel.applyBrandConfig(r.data)
                                    viewModel.refreshAppSettings()
                                    snackbar.showSnackbar(
                                        if (livekitEnabled) "تم حفظ إعدادات LiveKit واعتماده مباشرة!"
                                        else "تم تعطيل LiveKit وحفظ الإعدادات."
                                    )
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                            isSavingLivekit = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_livekit_button")
                ) {
                    if (isSavingLivekit) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text(if (livekitEnabled) "حفظ واعتماد LiveKit" else "حفظ حالة LiveKit (معطّل)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 3) Agora RTC (Independent Card)
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.VideoCall, contentDescription = null, tint = ext.brandBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Agora RTC (مستقل)", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                    if (activeEngine == "agora" && agoraEnabled) {
                        Surface(color = AppColors.Success.copy(alpha = 0.16f), shape = RoundedCornerShape(8.dp)) {
                            Text("معتمد", color = AppColors.Success, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
                SwitchRow(
                    label = if (agoraEnabled) "Agora مفعّل" else "Agora معطّل",
                    checked = agoraEnabled,
                    onCheckedChange = { agoraEnabled = it }
                )
                OutlinedTextField(
                    value = agoraAppId,
                    onValueChange = { agoraAppId = it },
                    label = { Text("Agora App ID (32 حرفاً hex)") },
                    singleLine = true,
                    isError = agoraAppId.isNotBlank() && !com.influx.app.utils.AgoraRtcController.isValidAppId(agoraAppId),
                    modifier = Modifier.fillMaxWidth().testTag("admin_agora_input")
                )
                val trimmedAgora = agoraAppId.trim()
                when {
                    trimmedAgora.isBlank() -> Text(
                        "أدخل Agora App ID المكوّن من 32 حرفاً hex من لوحة Agora Console فقط (عند استخدام Agora).",
                        color = ext.textSecondary,
                        fontSize = 11.sp
                    )
                    com.influx.app.utils.AgoraRtcController.isValidAppId(trimmedAgora) -> Text(
                        "✓ صيغة Agora App ID صحيحة (32 حرفاً hex).",
                        color = AppColors.Success,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    else -> Text(
                        "⚠ قيمة غير صالحة: الطول الحالي ${trimmedAgora.length} حرفاً بدلاً من 32 حرفاً hex (لا تضع LiveKit API Key هنا).",
                        color = AppColors.Error,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    enabled = !isSavingAgora,
                    onClick = {
                        scope.launch {
                            if (agoraEnabled && !com.influx.app.utils.AgoraRtcController.isValidAppId(agoraAppId)) {
                                snackbar.showSnackbar("يرجى إدخال Agora App ID صحيح (32 حرفاً hex) قبل تفعيل واعتماد Agora.")
                                return@launch
                            }
                            isSavingAgora = true
                            val baseBrand = brandConfigInitial.copy(
                                livekitEnabled = livekitEnabled,
                                livekitUrl = livekitUrl.trim(),
                                livekitApiKey = livekitApiKey.trim()
                            )
                            when (
                                val r = viewModel.repo.adminSaveAgoraSettings(
                                    agoraEnabled = agoraEnabled,
                                    agoraAppId = agoraAppId,
                                    setAsActive = agoraEnabled,
                                    featureFlags = features,
                                    brandConfig = baseBrand
                                )
                            ) {
                                is RepoResult.Success -> {
                                    if (agoraEnabled) activeEngine = "agora"
                                    viewModel.applyBrandConfig(r.data)
                                    viewModel.refreshAppSettings()
                                    snackbar.showSnackbar(
                                        if (agoraEnabled) "تم حفظ إعدادات Agora واعتماده مباشرة!"
                                        else "تم تعطيل Agora وحفظ الإعدادات."
                                    )
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                            isSavingAgora = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.brandBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_agora_button")
                ) {
                    if (isSavingAgora) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    else Text(if (agoraEnabled) "حفظ واعتماد Agora" else "حفظ حالة Agora (معطّل)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val ext = LocalInfluxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = ext.textMain, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ext.primary
            )
        )
    }
}
