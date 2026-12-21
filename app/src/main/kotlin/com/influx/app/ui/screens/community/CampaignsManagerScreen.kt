package com.influx.app.ui.screens.community

import android.content.Intent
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.CampaignModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.AnimatedBrandWaveHeader
import com.influx.app.ui.components.BrandGlassCard
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampaignsManagerScreen(
    myCampaignsOnly: Boolean,
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val currency by viewModel.currencySymbol.collectAsState()

    var selectedTab by remember { mutableIntStateOf(if (myCampaignsOnly) 1 else 0) }
    var allCampaigns by remember { mutableStateOf<List<CampaignModel>>(emptyList()) }
    var myCampaigns by remember { mutableStateOf<List<CampaignModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun load() {
        scope.launch {
            isLoading = true
            allCampaigns = viewModel.modulesRepo.getCampaigns()
            myCampaigns = viewModel.modulesRepo.getMyCampaigns()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Campaign, contentDescription = null, tint = ext.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("مدير الحملات والإعلانات", fontWeight = FontWeight.ExtraBold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("campaigns_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    },
                    actions = {
                        IconButton(onClick = { selectedTab = 2 }, modifier = Modifier.testTag("campaign_create_button")) {
                            Icon(Icons.Filled.AddCircle, contentDescription = "إنشاء إعلان", tint = ext.accentRed)
                        }
                    }
                )
                BrandTricolorStrip()
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = ext.cardBg,
                contentColor = ext.primary
            ) {
                listOf("تصفح الحملات", "حملاتي وتحليلاتي", "إنشاء إعلان").forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                color = if (selectedTab == idx) ext.primary else ext.textSecondary,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier.testTag("campaigns_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> BrowseCampaignsTab(
                    campaigns = allCampaigns,
                    isLoading = isLoading,
                    currency = currency,
                    onCreateClick = { selectedTab = 2 },
                    onNavigate = onNavigate
                )
                1 -> MyCampaignsAnalyticsTab(
                    campaigns = myCampaigns,
                    isLoading = isLoading,
                    currency = currency,
                    onToggleStatus = { c ->
                        val next = if (c.status == "active") "paused" else "active"
                        scope.launch {
                            when (val r = viewModel.modulesRepo.updateCampaignStatus(c.id, next)) {
                                is RepoResult.Success -> {
                                    snackbar.showSnackbar(if (next == "active") "تم تفعيل الحملة" else "تم إيقاف الحملة مؤقتاً")
                                    load()
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                        }
                    },
                    onDelete = { c ->
                        scope.launch {
                            when (val r = viewModel.modulesRepo.deleteCampaign(c.id)) {
                                is RepoResult.Success -> {
                                    snackbar.showSnackbar("تم حذف الحملة")
                                    load()
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                            }
                        }
                    },
                    onCreateClick = { selectedTab = 2 }
                )
                2 -> CreateAdWizardTab(
                    viewModel = viewModel,
                    currency = currency,
                    snackbar = snackbar,
                    onCreated = {
                        load()
                        selectedTab = 1
                    }
                )
            }
        }
    }
}

@Composable
private fun BrowseCampaignsTab(
    campaigns: List<CampaignModel>,
    isLoading: Boolean,
    currency: String,
    onCreateClick: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current

    if (isLoading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ext.primary)
        }
        return
    }

    if (campaigns.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Campaign, contentDescription = null, tint = ext.primary, modifier = Modifier.size(56.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text("لا توجد حملات نشطة حالياً", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(12.dp))
                GradientPrimaryButton(text = "أطلق أول حملة إعلانية", onClick = onCreateClick)
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(campaigns, key = { it.id }) { c ->
            BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = c.status == "active") {
                Column {
                    if (c.mediaUrls.isNotEmpty()) {
                        AsyncImage(
                            model = c.mediaUrls.first(),
                            contentDescription = c.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(175.dp)
                        )
                    }
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            c.user?.let { u ->
                                CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 38.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f).clickable { onNavigate(InfluxRoutes.profile(u.id)) }) {
                                    Text(c.brandName ?: u.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("ممول • ${placementLabelAr(c.placement)}", color = ext.textSecondary, fontSize = 11.sp)
                                }
                            } ?: Column(modifier = Modifier.weight(1f)) {
                                Text(c.brandName ?: "إعلان ممول", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("ممول • ${placementLabelAr(c.placement)}", color = ext.textSecondary, fontSize = 11.sp)
                            }
                            Surface(color = ext.primary.copy(alpha = 0.12f), shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = objectiveLabelAr(c.objective),
                                    color = ext.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(c.title, color = ext.textMain, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                        if (!c.description.isNullOrBlank()) {
                            Text(c.description, color = ext.textSecondary, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            val budget = c.budgetTo ?: c.budgetFrom
                            Text(
                                text = if (budget != null) "الميزانية: $currency${budget.toInt()}" else "حملة ترويجية",
                                color = AppColors.Success,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Button(
                                onClick = {
                                    val url = c.targetUrl?.takeIf { it.startsWith("http") }
                                    if (url != null) {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.accentRed),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(c.ctaText.ifBlank { "اعرف المزيد" }, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyCampaignsAnalyticsTab(
    campaigns: List<CampaignModel>,
    isLoading: Boolean,
    currency: String,
    onToggleStatus: (CampaignModel) -> Unit,
    onDelete: (CampaignModel) -> Unit,
    onCreateClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val totalImpressions = campaigns.sumOf { it.impressionsCount }
    val totalClicks = campaigns.sumOf { it.clicksCount }
    val totalSpend = campaigns.sumOf { it.spendAmount }
    val avgCtr = if (totalImpressions > 0) (totalClicks.toDouble() / totalImpressions.toDouble()) * 100.0 else 0.0

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            AnimatedBrandWaveHeader(height = 130.dp) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("ملخص أداء حملاتك", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniMetricPill("الظهور", "$totalImpressions", Modifier.weight(1f))
                        MiniMetricPill("النقرات", "$totalClicks", Modifier.weight(1f))
                        MiniMetricPill("CTR", String.format("%.1f%%", avgCtr), Modifier.weight(1f))
                        MiniMetricPill("الإنفاق", "$currency${String.format("%.0f", totalSpend)}", Modifier.weight(1f))
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ext.primary)
                }
            }
        } else if (campaigns.isEmpty()) {
            item {
                BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("لم تنشئ أي حملات إعلانية بعد", color = ext.textMain, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(10.dp))
                        GradientPrimaryButton(text = "إنشاء حملة الآن", onClick = onCreateClick)
                    }
                }
            }
        } else {
            items(campaigns, key = { it.id }) { c ->
                val isActive = c.status == "active"
                BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text("${placementLabelAr(c.placement)} • ${objectiveLabelAr(c.objective)} • ${c.durationDays} يوم", color = ext.textSecondary, fontSize = 11.sp)
                            }
                            Surface(
                                color = (if (isActive) AppColors.Success else AppColors.Warning).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (isActive) "نشطة" else "متوقفة",
                                    color = if (isActive) AppColors.Success else AppColors.Warning,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Mini KPI Row
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AnalyticsBox("الظهور", c.impressionsCount.toString(), ext.primary, Modifier.weight(1f))
                            AnalyticsBox("النقرات", c.clicksCount.toString(), ext.brandBlue, Modifier.weight(1f))
                            AnalyticsBox("CTR", String.format("%.1f%%", c.ctrPercent), AppColors.Success, Modifier.weight(1f))
                            AnalyticsBox("الإنفاق", "$currency${String.format("%.1f", c.spendAmount)}", ext.accentRed, Modifier.weight(1f))
                        }

                        val progress = ((c.budgetTo ?: c.budgetFrom)?.takeIf { it > 0 }?.let { (c.spendAmount / it).toFloat() } ?: 0f).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { progress },
                            color = ext.primary,
                            trackColor = ext.divider,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onToggleStatus(c) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(if (isActive) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isActive) "إيقاف مؤقت" else "استئناف", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onDelete(c) },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.accentRed),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "حذف", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateAdWizardTab(
    viewModel: InfluxViewModel,
    currency: String,
    snackbar: SnackbarHostState,
    onCreated: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var brandName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var niche by remember { mutableStateOf("أعمال وتقنية") }
    var objective by remember { mutableStateOf("awareness") }
    var placement by remember { mutableStateOf("feed") }
    var totalBudget by remember { mutableStateOf("100") }
    var dailyBudget by remember { mutableStateOf("15") }
    var durationDays by remember { mutableStateOf("7") }
    var targetCountry by remember { mutableStateOf("all") }
    var ctaText by remember { mutableStateOf("اطلب الآن") }
    var targetUrl by remember { mutableStateOf("") }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) mediaUri = uri
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // LIVE AD PREVIEW
        Text("معاينة شكل الإعلان مباشرة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(ext.primary, ext.accentRed))),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = brandName.take(2).ifBlank { "AD" }.uppercase(),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(brandName.ifBlank { "اسم علامتك التجارية" }, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("إعلان ممول • ${placementLabelAr(placement)}", color = ext.textSecondary, fontSize = 11.sp)
                    }
                    Surface(color = ext.accentRed.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                        Text("Sponsored", color = ext.accentRed, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                }
                if (description.isNotBlank()) {
                    Text(description, color = ext.textMain, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
                if (mediaUri != null) {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = "معاينة التصميم",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(180.dp)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .background(Brush.linearGradient(listOf(ext.brandBlue, ext.primary, ext.accentRed.copy(alpha = 0.85f)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
                            Text("أضف صورة أو فيديو لتصميم الإعلان", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.divider.copy(alpha = 0.18f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title.ifBlank { "عنوان إعلانك الجذاب يظهر هنا" }, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(targetUrl.ifBlank { "abotalal.app" }, color = ext.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(color = ext.primary, shape = RoundedCornerShape(10.dp)) {
                        Text(ctaText.ifBlank { "اعرف المزيد" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
            }
        }

        // Form Fields
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("تفاصيل ومحتوى الإعلان", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("عنوان الحملة الإعلانية") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("campaign_title_input"))
                OutlinedTextField(value = brandName, onValueChange = { brandName = it }, label = { Text("اسم العلامة التجارية / المعلن") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("نص الإعلان (Ad Copy)") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = niche, onValueChange = { niche = it }, label = { Text("المجال / التصنيف") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                OutlinedButton(
                    onClick = { mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (mediaUri != null) "تغيير صورة / فيديو الإعلان" else "اختيار صورة أو فيديو للإعلان")
                }
            }
        }

        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الهدف ومكان الظهور", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("الهدف التسويقي:", color = ext.textSecondary, fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("awareness" to "وعي بالعلامة", "traffic" to "زيارات", "engagement" to "تفاعل", "conversion" to "مبيعات").forEach { (k, lbl) ->
                        FilterChip(selected = objective == k, onClick = { objective = k }, label = { Text(lbl, fontSize = 12.sp) })
                    }
                }
                Text("مكان ظهور الإعلان:", color = ext.textSecondary, fontSize = 12.sp)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("feed" to "الرئيسية", "stories" to "القصص", "reels" to "الريلز", "banner" to "بانر علوي").forEach { (k, lbl) ->
                        FilterChip(selected = placement == k, onClick = { placement = k }, label = { Text(lbl, fontSize = 12.sp) })
                    }
                }
            }
        }

        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الميزانية والاستهداف والرابط", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalBudget,
                        onValueChange = { totalBudget = it },
                        label = { Text("الإجمالي ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dailyBudget,
                        onValueChange = { dailyBudget = it },
                        label = { Text("اليومي ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = durationDays,
                        onValueChange = { durationDays = it },
                        label = { Text("الأيام") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedTextField(value = targetCountry, onValueChange = { targetCountry = it }, label = { Text("الدولة المستهدفة (all للكل أو SA / EG / YE)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ctaText, onValueChange = { ctaText = it }, label = { Text("نص زر الإجراء (CTA)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetUrl, onValueChange = { targetUrl = it }, label = { Text("رابط الوجهة (https://...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        }

        GradientPrimaryButton(
            text = "نشر وإطلاق الحملة الإعلانية",
            enabled = title.isNotBlank() && !isSubmitting,
            isLoading = isSubmitting,
            onClick = {
                scope.launch {
                    isSubmitting = true
                    when (
                        val r = viewModel.modulesRepo.createRichCampaign(
                            context = context,
                            title = title.trim(),
                            brandName = brandName.trim(),
                            description = description.trim(),
                            niche = niche.trim(),
                            type = "campaign",
                            objective = objective,
                            placement = placement,
                            budgetTotal = totalBudget.toDoubleOrNull(),
                            dailyBudget = dailyBudget.toDoubleOrNull(),
                            durationDays = durationDays.toIntOrNull() ?: 7,
                            targetCountry = targetCountry.trim().ifBlank { "all" },
                            ctaText = ctaText.trim().ifBlank { "اعرف المزيد" },
                            targetUrl = targetUrl.trim(),
                            mediaUri = mediaUri
                        )
                    ) {
                        is RepoResult.Success -> {
                            snackbar.showSnackbar("تم إطلاق الحملة الإعلانية بنجاح!")
                            onCreated()
                        }
                        is RepoResult.Error -> snackbar.showSnackbar(r.message)
                    }
                    isSubmitting = false
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("campaign_submit_button")
        )
    }
}

@Composable
private fun MiniMetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.2f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, maxLines = 1)
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun AnalyticsBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = color.copy(alpha = 0.09f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
            Text(label, color = color.copy(alpha = 0.85f), fontSize = 10.sp, maxLines = 1)
        }
    }
}

private fun objectiveLabelAr(key: String): String = when (key) {
    "traffic" -> "زيارات"
    "engagement" -> "تفاعل"
    "conversion" -> "مبيعات"
    else -> "وعي بالعلامة"
}

private fun placementLabelAr(key: String): String = when (key) {
    "stories" -> "القصص"
    "reels" -> "الريلز"
    "banner" -> "بانر علوي"
    else -> "الرئيسية"
}
