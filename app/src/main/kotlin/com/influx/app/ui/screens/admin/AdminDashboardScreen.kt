package com.influx.app.ui.screens.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.data.models.AdminOverviewStats
import com.influx.app.data.models.UserModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.AnimatedBrandWaveHeader
import com.influx.app.ui.components.BrandGlassCard
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val currentUser by viewModel.currentUser.collectAsState()
    val appControl by viewModel.appControl.collectAsState()
    val brandConfig by viewModel.brandConfig.collectAsState()
    val features by viewModel.features.collectAsState()
    val newsTicker by viewModel.newsTicker.collectAsState()
    val currencySymbol by viewModel.currencySymbol.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }

    val tabs = listOf(
        "نظرة عامة",
        "الهوية والألوان والخطوط",
        "المحفظة الكاملة",
        "المستخدمون والتوثيق",
        "الشاشات والصفحات",
        "البلاغات والمحتوى",
        "Agora و LiveKit",
        "Supabase"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = ext.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("إدارة ${brandConfig.appName}", fontWeight = FontWeight.ExtraBold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
                        }
                    }
                )
                BrandTricolorStrip()
            }
        }
    ) { padding ->
        if (currentUser?.isAdmin != true) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                BrandGlassCard(highlightAccent = true) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = ext.accentRed, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("الوصول مقيد للمسؤول فقط", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("لا يملك حسابك الحالي صلاحية الإدارة.", color = ext.textSecondary, fontSize = 13.sp)
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = ext.cardBg,
                contentColor = ext.primary,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = label,
                                color = if (selectedTab == idx) ext.primary else ext.textSecondary,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        },
                        modifier = Modifier.testTag("admin_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> AdminOverviewTab(
                    viewModel = viewModel,
                    appName = brandConfig.appName,
                    tagline = brandConfig.tagline,
                    onJumpToTab = { selectedTab = it }
                )
                1 -> AdminIdentityTab(
                    viewModel = viewModel,
                    brandConfigInitial = brandConfig,
                    appControl = appControl,
                    features = features,
                    tickerEnabledInitial = newsTicker.enabled,
                    tickerTextInitial = newsTicker.text,
                    currencyInitial = currencySymbol,
                    snackbar = snackbarHostState
                )
                2 -> AdminWalletTab(
                    viewModel = viewModel,
                    brandConfigInitial = brandConfig,
                    appControl = appControl,
                    features = features,
                    tickerEnabledInitial = newsTicker.enabled,
                    tickerTextInitial = newsTicker.text,
                    currencyInitial = currencySymbol,
                    snackbar = snackbarHostState
                )
                3 -> AdminUsersTab(viewModel = viewModel, snackbar = snackbarHostState)
                4 -> AdminModulesAndPagesTab(
                    viewModel = viewModel,
                    brandConfigInitial = brandConfig,
                    appControl = appControl,
                    features = features,
                    tickerEnabledInitial = newsTicker.enabled,
                    tickerTextInitial = newsTicker.text,
                    currencyInitial = currencySymbol,
                    snackbar = snackbarHostState
                )
                5 -> AdminContentAndReportsTab(viewModel = viewModel, snackbar = snackbarHostState)
                6 -> AdminLiveEnginesTab(
                    viewModel = viewModel,
                    brandConfigInitial = brandConfig,
                    appControl = appControl,
                    features = features,
                    tickerEnabledInitial = newsTicker.enabled,
                    tickerTextInitial = newsTicker.text,
                    currencyInitial = currencySymbol,
                    snackbar = snackbarHostState
                )
                7 -> AdminSupabaseTab(
                    viewModel = viewModel,
                    snackbar = snackbarHostState
                )
            }
        }
    }
}

@Composable
private fun AdminOverviewTab(
    viewModel: InfluxViewModel,
    appName: String,
    tagline: String,
    onJumpToTab: (Int) -> Unit
) {
    val ext = LocalInfluxColors.current
    var stats by remember { mutableStateOf<AdminOverviewStats?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        isLoading = true
        when (val res = viewModel.repo.getAdminOverview()) {
            is RepoResult.Success -> stats = res.data
            is RepoResult.Error -> Unit
        }
        isLoading = false
    }

    val s = stats ?: AdminOverviewStats()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AnimatedBrandWaveHeader(height = 148.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp)
            ) {
                Text("لوحة تحكم $appName", color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(tagline, color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = Color.White.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = "تحكم مباشر بالهوية • المحفظة • الحملات • LiveKit",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }
        }

        if (isLoading && stats == null) {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ext.primary)
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard("المستخدمون", s.usersCount, Icons.Filled.People, ext.primary, Modifier.weight(1f))
                AdminStatCard("المبدعون", s.creatorsCount, Icons.Filled.Verified, ext.brandBlue, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard("المنشورات", s.postsCount, Icons.Filled.Article, AppColors.Success, Modifier.weight(1f))
                AdminStatCard("البث المباشر", s.liveStreamsCount, Icons.Filled.LiveTv, ext.accentRed, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AdminStatCard("بلاغات معلقة", s.pendingReportsCount, Icons.Filled.Report, AppColors.Warning, Modifier.weight(1f))
                AdminStatCard("طلبات توثيق", s.pendingKycCount, Icons.Filled.Badge, ext.primary, Modifier.weight(1f))
            }

            BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("انتقال سريع للأقسام", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Button(
                        onClick = { onJumpToTab(1) },
                        colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("الهوية والألوان والخطوط", color = Color.White)
                    }
                    OutlinedButton(onClick = { onJumpToTab(2) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("إدارة المحفظة الكاملة وطلبات الشحن")
                    }
                    OutlinedButton(onClick = { onJumpToTab(6) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("اختبار وإعدادات LiveKit و Agora")
                    }
                    OutlinedButton(onClick = { onJumpToTab(7) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("قاعدة بيانات Supabase وأكواد SQL")
                    }
                    OutlinedButton(onClick = { onJumpToTab(5) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("البلاغات والحملات والمحتوى (${s.pendingReportsCount})")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminStatCard(
    label: String,
    value: Int,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.border(1.dp, ext.divider, RoundedCornerShape(16.dp))
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(value.toString(), color = ext.textMain, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text(label, color = ext.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AdminUsersTab(
    viewModel: InfluxViewModel,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val currency by viewModel.currencySymbol.collectAsState()

    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf<List<UserModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var roleTarget by remember { mutableStateOf<UserModel?>(null) }
    var walletTarget by remember { mutableStateOf<UserModel?>(null) }

    fun load() {
        scope.launch {
            isLoading = true
            users = viewModel.repo.adminListUsers(query)
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث بالاسم أو البريد...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("admin_users_search")
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { load() },
                colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Filled.Search, contentDescription = "بحث", tint = Color.White)
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ext.primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(users, key = { it.id }) { u ->
                    BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CustomAvatar(imageUrl = u.avatarFullUrl, name = u.name, size = 48.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(u.name, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        text = "@${u.username.orEmpty()} • ${u.email.orEmpty()}",
                                        color = ext.textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "الدور: ${u.role} • التوثيق: ${u.kycStatus} • المحفظة: $currency${String.format("%.2f", u.walletBalance)}",
                                        color = ext.primary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (u.isBanned) {
                                    Surface(color = ext.accentRed.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            "محظور",
                                            color = ext.accentRed,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { roleTarget = u }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("الدور / التوثيق", fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(onClick = { walletTarget = u }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                    Text("الرصيد", fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            when (val r = viewModel.repo.adminToggleBan(u.id, !u.isBanned)) {
                                                is RepoResult.Success -> {
                                                    snackbar.showSnackbar(if (!u.isBanned) "تم حظر الحساب" else "تم رفع الحظر")
                                                    load()
                                                }
                                                is RepoResult.Error -> snackbar.showSnackbar(r.message)
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = if (u.isBanned) AppColors.Success else ext.accentRed
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(if (u.isBanned) "إلغاء" else "حظر", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    roleTarget?.let { target ->
        var selectedRole by remember(target.id) { mutableStateOf(target.role) }
        var selectedKyc by remember(target.id) { mutableStateOf(target.kycStatus) }
        AlertDialog(
            onDismissRequest = { roleTarget = null },
            containerColor = ext.cardBg,
            title = { Text("تعديل صلاحيات ${target.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("الدور:", color = ext.textSecondary, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("user" to "مستخدم", "creator" to "مبدع", "admin" to "مسؤول").forEach { (r, lbl) ->
                            FilterChip(selected = selectedRole == r, onClick = { selectedRole = r }, label = { Text(lbl) })
                        }
                    }
                    Text("حالة توثيق المبدع (KYC):", color = ext.textSecondary, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("none" to "بدون", "pending" to "معلق", "approved" to "مقبول").forEach { (k, lbl) ->
                            FilterChip(selected = selectedKyc == k, onClick = { selectedKyc = k }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            when (val res = viewModel.repo.adminUpdateUserRole(target.id, selectedRole, selectedKyc)) {
                                is RepoResult.Success -> {
                                    snackbar.showSnackbar("تم تحديث المستخدم بنجاح")
                                    roleTarget = null
                                    load()
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(res.message)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary)
                ) { Text("حفظ", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { roleTarget = null }) { Text("إلغاء") } }
        )
    }

    walletTarget?.let { target ->
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("تعديل إداري للرصيد") }
        AlertDialog(
            onDismissRequest = { walletTarget = null },
            containerColor = ext.cardBg,
            title = { Text("تعديل محفظة ${target.name}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("الرصيد الحالي: $currency${String.format("%.2f", target.walletBalance)}", color = ext.primary)
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("المبلغ (+ للإضافة أو - للخصم)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("ملاحظة") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = amountStr.toDoubleOrNull() != null && amountStr.toDoubleOrNull() != 0.0,
                    onClick = {
                        val delta = amountStr.toDoubleOrNull() ?: 0.0
                        scope.launch {
                            when (val res = viewModel.repo.adminAdjustWallet(target.id, delta, note)) {
                                is RepoResult.Success -> {
                                    snackbar.showSnackbar("تم تحديث المحفظة")
                                    walletTarget = null
                                    load()
                                }
                                is RepoResult.Error -> snackbar.showSnackbar(res.message)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary)
                ) { Text("تطبيق", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { walletTarget = null }) { Text("إلغاء") } }
        )
    }
}
