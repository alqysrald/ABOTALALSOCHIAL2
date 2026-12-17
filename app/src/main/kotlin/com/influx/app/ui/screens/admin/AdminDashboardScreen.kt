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
import com.influx.app.data.models.ReportItem
import com.influx.app.data.models.UserModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val currentUser by viewModel.currentUser.collectAsState()
    val appControl by viewModel.appControl.collectAsState()
    val features by viewModel.features.collectAsState()
    val newsTicker by viewModel.newsTicker.collectAsState()
    val currencySymbol by viewModel.currencySymbol.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = AppColors.Primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("لوحة تحكم المسؤول", fontWeight = FontWeight.Bold)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.border(1.dp, ext.divider, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = AppColors.Error, modifier = Modifier.size(48.dp))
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
                edgePadding = 12.dp
            ) {
                listOf(
                    "نظرة عامة",
                    "المستخدمون",
                    "البلاغات",
                    "المحتوى والمدونة",
                    "التحكم بالتطبيق"
                ).forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium) },
                        modifier = Modifier.testTag("admin_tab_$idx")
                    )
                }
            }

            when (selectedTab) {
                0 -> AdminOverviewTab(viewModel = viewModel, onJumpToTab = { selectedTab = it })
                1 -> AdminUsersTab(viewModel = viewModel, snackbar = snackbarHostState)
                2 -> AdminReportsTab(viewModel = viewModel, snackbar = snackbarHostState)
                3 -> AdminContentTab(viewModel = viewModel, snackbar = snackbarHostState)
                4 -> AdminControlsTab(
                    viewModel = viewModel,
                    appControl = appControl,
                    features = features,
                    tickerEnabledInitial = newsTicker.enabled,
                    tickerTextInitial = newsTicker.text,
                    currencyInitial = currencySymbol,
                    snackbar = snackbarHostState
                )
            }
        }
    }
}

@Composable
private fun AdminOverviewTab(
    viewModel: InfluxViewModel,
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

    if (isLoading && stats == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.Primary)
        }
        return
    }

    val s = stats ?: AdminOverviewStats()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminStatCard("المستخدمون", s.usersCount, Icons.Filled.People, AppColors.Primary, Modifier.weight(1f))
            AdminStatCard("المبدعون", s.creatorsCount, Icons.Filled.Verified, AppColors.LivePurple, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminStatCard("المنشورات", s.postsCount, Icons.Filled.Article, AppColors.Success, Modifier.weight(1f))
            AdminStatCard("البث المباشر", s.liveStreamsCount, Icons.Filled.LiveTv, AppColors.Error, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AdminStatCard("بلاغات معلقة", s.pendingReportsCount, Icons.Filled.Report, AppColors.Warning, Modifier.weight(1f))
            AdminStatCard("طلبات توثيق", s.pendingKycCount, Icons.Filled.Badge, AppColors.BrandBlue, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(6.dp))
        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إجراءات سريعة للمسؤول", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Button(
                    onClick = { onJumpToTab(1) },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("إدارة المستخدمين والأرصدة والتوثيق", color = Color.White)
                }
                OutlinedButton(onClick = { onJumpToTab(2) }, modifier = Modifier.fillMaxWidth()) {
                    Text("مراجعة البلاغات (${s.pendingReportsCount})")
                }
                OutlinedButton(onClick = { onJumpToTab(4) }, modifier = Modifier.fillMaxWidth()) {
                    Text("إعدادات Agora والصيانة والميزات")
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
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Filled.Search, contentDescription = "Search", tint = Color.White)
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(users, key = { it.id }) { u ->
                    Surface(
                        color = ext.cardBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
                    ) {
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
                                        color = AppColors.Primary,
                                        fontSize = 11.sp
                                    )
                                }
                                if (u.isBanned) {
                                    Surface(color = AppColors.Error.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            "محظور",
                                            color = AppColors.Error,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { roleTarget = u }, modifier = Modifier.weight(1f)) {
                                    Text("الدور / التوثيق", fontSize = 12.sp, maxLines = 1)
                                }
                                OutlinedButton(onClick = { walletTarget = u }, modifier = Modifier.weight(1f)) {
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
                                        contentColor = if (u.isBanned) AppColors.Success else AppColors.Error
                                    )
                                ) {
                                    Text(if (u.isBanned) "إلغاء الحظر" else "حظر", fontSize = 12.sp)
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
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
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
                    Text("الرصيد الحالي: $currency${String.format("%.2f", target.walletBalance)}", color = AppColors.Primary)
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
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) { Text("تطبيق", color = Color.White) }
            },
            dismissButton = { TextButton(onClick = { walletTarget = null }) { Text("إلغاء") } }
        )
    }
}

@Composable
private fun AdminReportsTab(
    viewModel: InfluxViewModel,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    var reports by remember { mutableStateOf<List<ReportItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun load() {
        scope.launch {
            isLoading = true
            reports = viewModel.repo.adminListReports()
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { load() }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.Primary)
        }
    } else if (reports.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("لا توجد بلاغات حالياً", color = ext.textSecondary)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(reports, key = { it.id }) { rep ->
                Surface(
                    color = ext.cardBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("بلاغ من: ${rep.reporterName}", color = ext.textMain, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            val stCol = if (rep.status == "pending") AppColors.Warning else AppColors.Success
                            Surface(color = stCol.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                Text(rep.status, color = stCol, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                            }
                        }
                        Text("السبب: ${rep.reason}", color = AppColors.Error, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (!rep.postContent.isNullOrBlank()) {
                            Surface(color = ext.divider.copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.postContent, color = ext.textMain, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                            }
                        }
                        if (rep.status == "pending") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            viewModel.repo.adminResolveReport(rep.id, "dismissed", null)
                                            snackbar.showSnackbar("تم تجاهل البلاغ")
                                            load()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text("تجاهل", fontSize = 12.sp) }

                                if (rep.postId != null) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                viewModel.repo.adminResolveReport(rep.id, "resolved", rep.postId)
                                                snackbar.showSnackbar("تم حذف المنشور وإغلاق البلاغ")
                                                viewModel.refreshFeed(isPullToRefresh = true)
                                                load()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Error),
                                        modifier = Modifier.weight(1f)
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

@Composable
private fun AdminContentTab(
    viewModel: InfluxViewModel,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var blogTitle by remember { mutableStateOf("") }
    var blogCat by remember { mutableStateOf("أخبار") }
    var blogBody by remember { mutableStateOf("") }

    var pageTitle by remember { mutableStateOf("") }
    var pageSlug by remember { mutableStateOf("") }
    var pageBody by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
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

        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("إضافة / تعديل صفحة مخصصة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                ) {
                    Text("حفظ الصفحة")
                }
            }
        }
    }
}

@Composable
private fun AdminControlsTab(
    viewModel: InfluxViewModel,
    appControl: com.influx.app.data.models.AppControlModel?,
    features: com.influx.app.data.models.FeatureFlags,
    tickerEnabledInitial: Boolean,
    tickerTextInitial: String,
    currencyInitial: String,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var maintenance by remember(appControl) { mutableStateOf(appControl?.maintenanceMode ?: false) }
    var maintenanceMsg by remember(appControl) { mutableStateOf(appControl?.maintenanceMessage ?: "") }
    var agoraAppId by remember(appControl) { mutableStateOf(appControl?.agoraAppId ?: "") }
    var tickerEnabled by remember(tickerEnabledInitial) { mutableStateOf(tickerEnabledInitial) }
    var tickerText by remember(tickerTextInitial) { mutableStateOf(tickerTextInitial) }
    var currency by remember(currencyInitial) { mutableStateOf(currencyInitial) }

    var liveStreaming by remember(features) { mutableStateOf(features.liveStreaming) }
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
    var isSaving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("البث المباشر والمكالمات (Agora RTC)", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "أدخل Agora App ID لتفعيل مكالمات الصوت والفيديو والبث المباشر الحقيقي لجميع المستخدمين.",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = agoraAppId,
                    onValueChange = { agoraAppId = it },
                    label = { Text("Agora App ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("admin_agora_input")
                )
            }
        }

        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الصيانة والشريط الإخباري والعملة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                SwitchRow("وضع الصيانة", maintenance) { maintenance = it }
                OutlinedTextField(
                    value = maintenanceMsg,
                    onValueChange = { maintenanceMsg = it },
                    label = { Text("رسالة الصيانة") },
                    modifier = Modifier.fillMaxWidth()
                )
                HorizontalDivider(color = ext.divider)
                SwitchRow("تفعيل الشريط الإخباري", tickerEnabled) { tickerEnabled = it }
                OutlinedTextField(
                    value = tickerText,
                    onValueChange = { tickerText = it },
                    label = { Text("نص الشريط الإخباري") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = currency,
                    onValueChange = { currency = it },
                    label = { Text("رمز العملة") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Surface(
            color = ext.cardBg,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("تفعيل وتعطيل أقسام التطبيق", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                SwitchRow("البث المباشر", liveStreaming) { liveStreaming = it }
                SwitchRow("المجموعات", groupsSystem) { groupsSystem = it }
                SwitchRow("المتجر", marketplaceSystem) { marketplaceSystem = it }
                SwitchRow("الصفحات والأعمال", pagesSystem) { pagesSystem = it }
                SwitchRow("حملات المبدعين", creatorCampaigns) { creatorCampaigns = it }
                SwitchRow("فيديوهات Watch", watchSystem) { watchSystem = it }
                SwitchRow("الدردشة والمكالمات", chatSystem) { chatSystem = it }
                SwitchRow("المحفظة", walletSystem) { walletSystem = it }
                SwitchRow("متجر الشارات", badgeSystem) { badgeSystem = it }
                SwitchRow("المدونة والأخبار", blogsSystem) { blogsSystem = it }
                SwitchRow("الفعاليات", eventsSystem) { eventsSystem = it }
                SwitchRow("المنتدى", forumSystem) { forumSystem = it }
                SwitchRow("المواضيع القصيرة", threadsSystem) { threadsSystem = it }
            }
        }

        GradientPrimaryButton(
            text = "حفظ كافة الإعدادات",
            isLoading = isSaving,
            onClick = {
                scope.launch {
                    isSaving = true
                    val flags = JSONObject().apply {
                        put("live_streaming", liveStreaming)
                        put("groups_system", groupsSystem)
                        put("marketplace_system", marketplaceSystem)
                        put("pages_system", pagesSystem)
                        put("creator_campaigns", creatorCampaigns)
                        put("watch_system", watchSystem)
                        put("chat_system", chatSystem)
                        put("news_ticker", tickerEnabled)
                        put("country_filter", features.countryFilter)
                        put("wallet_system", walletSystem)
                        put("badge_system", badgeSystem)
                        put("blogs_system", blogsSystem)
                        put("events_system", eventsSystem)
                        put("memories_system", features.memoriesSystem)
                        put("common_things_system", features.commonThingsSystem)
                        put("saved_posts_system", features.savedPostsSystem)
                        put("forum_system", forumSystem)
                        put("threads_system", threadsSystem)
                        put("fan_page_jobs_system", features.fanPageJobsSystem)
                    }
                    when (
                        val res = viewModel.repo.adminUpdateAppSettings(
                            maintenanceMode = maintenance,
                            maintenanceMessage = maintenanceMsg.trim(),
                            agoraAppId = agoraAppId.trim(),
                            tickerEnabled = tickerEnabled,
                            tickerText = tickerText.trim(),
                            currencySymbol = currency.trim().ifBlank { "$" },
                            featureFlagsJson = flags
                        )
                    ) {
                        is RepoResult.Success -> {
                            viewModel.refreshAppSettings()
                            viewModel.loadNewsTicker()
                            snackbar.showSnackbar("تم حفظ وتطبيق الإعدادات بنجاح!")
                        }
                        is RepoResult.Error -> snackbar.showSnackbar(res.message)
                    }
                    isSaving = false
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_save_controls_button")
        )
    }
}

@Composable
private fun SwitchRow(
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
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AppColors.Primary)
        )
    }
}
