package com.influx.app.ui.screens.creator

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.data.models.CreatorDashboardData
import com.influx.app.data.models.PostModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorDashboardScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val user by viewModel.currentUser.collectAsState()
    val currency by viewModel.currencySymbol.collectAsState()

    var data by remember { mutableStateOf<CreatorDashboardData?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isSubmittingKyc by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun load(pull: Boolean = false) {
        val uid = user?.id ?: 0
        if (uid <= 0) {
            isLoading = false
            return
        }
        scope.launch {
            if (pull) isRefreshing = true else isLoading = true
            errorText = null
            when (val res = viewModel.repo.getCreatorDashboard(uid)) {
                is RepoResult.Success -> data = res.data
                is RepoResult.Error -> errorText = res.message
            }
            isLoading = false
            isRefreshing = false
        }
    }

    LaunchedEffect(user?.id) { load() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("creator_dashboard"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("creator_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { load(pull = true) }, modifier = Modifier.testTag("creator_refresh_button")) {
                        Icon(Icons.Filled.Refresh, contentDescription = AppStrings.tr("retry"))
                    }
                }
            )
        }
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { load(pull = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                isLoading && data == null -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.Primary)
                    }
                }
                errorText != null && data == null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(errorText ?: "", color = AppColors.Error)
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { load() }) { Text(AppStrings.tr("retry")) }
                        }
                    }
                }
                else -> {
                    val d = data ?: CreatorDashboardData()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Creator Summary & KYC Banner
                        item(key = "creator_hero") {
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ext.divider, RoundedCornerShape(20.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        CustomAvatar(
                                            imageUrl = user?.avatarFullUrl,
                                            name = user?.name ?: "Creator",
                                            size = 56.dp
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = user?.name ?: "",
                                                    color = ext.textMain,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 18.sp
                                                )
                                                if (d.kycStatus == "approved" || d.role == "admin") {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Icon(
                                                        Icons.Filled.Verified,
                                                        contentDescription = "Verified",
                                                        tint = AppColors.Primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "${d.followersCount} متابع • المحفظة: $currency${String.format("%.2f", d.walletBalance)}",
                                                color = ext.textSecondary,
                                                fontSize = 13.sp
                                            )
                                        }
                                        val statusColor = when (d.kycStatus) {
                                            "approved" -> AppColors.Success
                                            "pending" -> AppColors.Warning
                                            else -> ext.textSecondary
                                        }
                                        val statusText = when (d.kycStatus) {
                                            "approved" -> "مبدع موثق"
                                            "pending" -> "قيد المراجعة"
                                            else -> "غير موثق"
                                        }
                                        Surface(
                                            color = statusColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = statusText,
                                                color = statusColor,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }

                                    if (d.kycStatus == "none") {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        GradientPrimaryButton(
                                            text = "طلب توثيق حساب مبدع",
                                            isLoading = isSubmittingKyc,
                                            onClick = {
                                                scope.launch {
                                                    isSubmittingKyc = true
                                                    when (val r = viewModel.repo.requestCreatorVerification()) {
                                                        is RepoResult.Success -> {
                                                            snackbarHostState.showSnackbar("تم إرسال طلب التوثيق للمسؤول بنجاح")
                                                            load(pull = true)
                                                        }
                                                        is RepoResult.Error -> snackbarHostState.showSnackbar(r.message)
                                                    }
                                                    isSubmittingKyc = false
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("creator_request_kyc_button")
                                        )
                                    }
                                }
                            }
                        }

                        // 2x2 KPI Grid
                        item(key = "kpi_grid") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiCard(
                                        title = "إجمالي المشاهدات",
                                        value = d.totalViews.toString(),
                                        icon = Icons.Filled.Visibility,
                                        accent = AppColors.Primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "الوصول التقديري",
                                        value = d.totalReach.toString(),
                                        icon = Icons.Filled.TrendingUp,
                                        accent = AppColors.LivePurple,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    KpiCard(
                                        title = "إجمالي التفاعلات",
                                        value = d.totalInteractions.toString(),
                                        icon = Icons.Filled.Favorite,
                                        accent = AppColors.Error,
                                        modifier = Modifier.weight(1f)
                                    )
                                    KpiCard(
                                        title = "عدد المنشورات",
                                        value = d.totalPosts.toString(),
                                        icon = Icons.Filled.Article,
                                        accent = AppColors.Success,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        // 7-Day Bezier Chart Card
                        item(key = "performance_chart") {
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ext.divider, RoundedCornerShape(18.dp))
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "أداء آخر 7 أيام",
                                            color = ext.textMain,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            LegendDot("المشاهدات", AppColors.Primary)
                                            LegendDot("الوصول", AppColors.LivePurple)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    CreatorBezierChart(
                                        views = d.chartViews,
                                        reach = d.chartReach,
                                        labels = d.chartLabels,
                                        gridColor = ext.divider,
                                        labelColor = ext.textSecondary
                                    )
                                }
                            }
                        }

                        // Quick Creator Shortcuts
                        item(key = "creator_shortcuts") {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onNavigate(InfluxRoutes.WALLET) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(AppStrings.tr("wallet"))
                                }
                                OutlinedButton(
                                    onClick = { onNavigate(InfluxRoutes.LIVE_STREAMS) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp), tint = AppColors.Error)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(AppStrings.tr("go_live"))
                                }
                            }
                        }

                        // Top Performing Posts
                        item(key = "top_posts_header") {
                            Text(
                                text = "أفضل المنشورات أداءً",
                                color = ext.textMain,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }

                        if (d.topPosts.isEmpty()) {
                            item(key = "top_posts_empty") {
                                Surface(
                                    color = ext.cardBg,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                                ) {
                                    Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
                                        Text("انشر أول منشور لك لتتبع إحصائياتك هنا", color = ext.textSecondary)
                                    }
                                }
                            }
                        } else {
                            items(d.topPosts, key = { it.id }) { post ->
                                TopPostRow(
                                    post = post,
                                    onClick = { onNavigate(InfluxRoutes.singlePost(post.id)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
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
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(value, color = ext.textMain, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
            Text(title, color = ext.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    val ext = LocalInfluxColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
        Spacer(modifier = Modifier.width(5.dp))
        Text(label, color = ext.textSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun CreatorBezierChart(
    views: List<Int>,
    reach: List<Int>,
    labels: List<String>,
    gridColor: Color,
    labelColor: Color
) {
    val safeViews = if (views.size >= 2) views else listOf(0, 0)
    val safeReach = if (reach.size >= 2) reach else listOf(0, 0)
    val maxVal = maxOf(safeViews.maxOrNull() ?: 1, safeReach.maxOrNull() ?: 1, 5).toFloat()

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 14f
            val padBottom = 14f
            val usableH = (h - padTop - padBottom).coerceAtLeast(1f)

            // Horizontal dashed guide lines
            for (i in 0..3) {
                val y = padTop + usableH * (i / 3f)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
            }

            fun buildCurve(data: List<Int>, strokeColor: Color, fillBrush: Brush?) {
                val count = data.size
                val stepX = w / (count - 1).coerceAtLeast(1)
                val pts = data.mapIndexed { idx, v ->
                    val x = idx * stepX
                    val y = padTop + usableH * (1f - (v / maxVal).coerceIn(0f, 1f))
                    Offset(x, y)
                }

                val path = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val p0 = pts[i]
                        val p1 = pts[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }

                if (fillBrush != null) {
                    val fillPath = Path().apply {
                        addPath(path)
                        lineTo(pts.last().x, h)
                        lineTo(pts.first().x, h)
                        close()
                    }
                    drawPath(fillPath, brush = fillBrush)
                }

                drawPath(path, color = strokeColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
                pts.forEach { pt ->
                    drawCircle(color = Color.White, radius = 7f, center = pt)
                    drawCircle(color = strokeColor, radius = 4.5f, center = pt)
                }
            }

            buildCurve(
                safeReach,
                AppColors.LivePurple,
                Brush.verticalGradient(listOf(AppColors.LivePurple.copy(alpha = 0.22f), Color.Transparent))
            )
            buildCurve(
                safeViews,
                AppColors.Primary,
                Brush.verticalGradient(listOf(AppColors.Primary.copy(alpha = 0.25f), Color.Transparent))
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { lbl ->
                Text(lbl, color = labelColor, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun TopPostRow(post: PostModel, onClick: () -> Unit) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = post.content?.takeIf { it.isNotBlank() } ?: "[منشور وسائط #${post.id}]",
                color = ext.textMain,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("👁 ${post.viewsCount}", color = ext.textSecondary, fontSize = 12.sp)
                Text("👍 ${post.likesCount}", color = ext.textSecondary, fontSize = 12.sp)
                Text("💬 ${post.commentsCount}", color = ext.textSecondary, fontSize = 12.sp)
                Text("↗ ${post.sharesCount}", color = ext.textSecondary, fontSize = 12.sp)
            }
        }
    }
}
