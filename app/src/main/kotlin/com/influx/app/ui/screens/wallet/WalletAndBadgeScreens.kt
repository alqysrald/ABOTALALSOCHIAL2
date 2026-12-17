package com.influx.app.ui.screens.wallet

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.models.BadgeModel
import com.influx.app.data.models.TransactionModel
import com.influx.app.data.models.UserBadgeModel
import com.influx.app.data.models.WalletLogModel
import com.influx.app.data.models.WalletStats
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()

    var stats by remember { mutableStateOf(WalletStats()) }
    var logs by remember { mutableStateOf<List<WalletLogModel>>(emptyList()) }
    var txns by remember { mutableStateOf<List<TransactionModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Logs, 1 = Transactions
    var showDepositDialog by remember { mutableStateOf(false) }

    fun loadWallet() {
        scope.launch {
            isLoading = true
            when (val res = viewModel.modulesRepo.getWalletOverview()) {
                is RepoResult.Success -> {
                    stats = res.data.first
                    logs = res.data.second
                    txns = res.data.third
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadWallet() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("wallet"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    // Balance Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                Brush.linearGradient(listOf(AppColors.Primary, AppColors.BrandBlue))
                            )
                            .padding(20.dp)
                    ) {
                        Column {
                            Text(
                                text = AppStrings.tr("available_balance"),
                                color = Color.White.copy(alpha = 0.8f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${stats.currencySymbol}${stats.formattedBalance}",
                                color = Color.White,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column {
                                    Text(AppStrings.tr("this_month_income"), color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp)
                                    Text("${stats.currencySymbol}${stats.monthCredits}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(AppStrings.tr("this_month_spent"), color = Color.White.copy(alpha = 0.75f), fontSize = 10.sp)
                                    Text("${stats.currencySymbol}${stats.monthDebits}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { showDepositDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = AppColors.Primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wallet_add_money_button")
                            ) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(AppStrings.tr("add_money"), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item {
                    TabRow(selectedTabIndex = selectedTab, containerColor = Color.Transparent) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text(AppStrings.tr("transaction_history")) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Deposits") }
                        )
                    }
                }

                if (selectedTab == 0) {
                    if (logs.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                            }
                        }
                    } else {
                        items(logs, key = { it.id }) { log ->
                            val isCredit = log.type == "credit"
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isCredit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                        contentDescription = null,
                                        tint = if (isCredit) AppColors.Success else AppColors.Error
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(log.action.ifBlank { log.type }, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        if (!log.description.isNullOrBlank()) {
                                            Text(log.description, color = ext.textSecondary, fontSize = 12.sp)
                                        }
                                        Text("${log.date} ${log.time}", color = ext.textSecondary, fontSize = 11.sp)
                                    }
                                    Text(
                                        text = "${if (isCredit) "+" else "-"}${log.formattedAmount}",
                                        color = if (isCredit) AppColors.Success else AppColors.Error,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (txns.isEmpty()) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                            }
                        }
                    } else {
                        items(txns, key = { it.id }) { txn ->
                            Surface(
                                color = ext.cardBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(txn.gateway.uppercase(), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("${txn.date} • ${txn.status}", color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                    Text(txn.formattedAmount, color = AppColors.Primary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDepositDialog) {
        OfflineDepositDialog(
            onDismiss = { showDepositDialog = false },
            onSubmit = { amount, ref, uri, note ->
                val ctx = viewModel.getApplication<android.app.Application>()
                scope.launch {
                    if (viewModel.modulesRepo.submitOfflineDeposit(ctx, amount, ref, uri, note) is RepoResult.Success) {
                        showDepositDialog = false
                        loadWallet()
                    }
                }
            }
        )
    }
}

@Composable
private fun OfflineDepositDialog(
    onDismiss: () -> Unit,
    onSubmit: (Double, String, Uri, String?) -> Unit
) {
    val ext = LocalInfluxColors.current
    var amount by remember { mutableStateOf("") }
    var refId by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<Uri?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receiptUri = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(AppStrings.tr("add_money"), color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = refId,
                    onValueChange = { refId = it },
                    label = { Text("Reference ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (receiptUri == null) "Select Receipt Image" else "Receipt Selected ✓")
                }
            }
        },
        confirmButton = {
            val amt = amount.toDoubleOrNull()
            Button(
                enabled = amt != null && amt > 0 && refId.isNotBlank() && receiptUri != null,
                onClick = {
                    val u = receiptUri ?: return@Button
                    if (amt != null) onSubmit(amt, refId.trim(), u, note.trim().ifBlank { null })
                },
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
            ) {
                Text(AppStrings.tr("submit"), color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(AppStrings.tr("cancel")) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BadgeShopScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var balanceStr by remember { mutableStateOf("$0.00") }
    var available by remember { mutableStateOf<List<BadgeModel>>(emptyList()) }
    var owned by remember { mutableStateOf<List<UserBadgeModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    fun loadBadges() {
        scope.launch {
            isLoading = true
            when (val res = viewModel.modulesRepo.getBadges()) {
                is RepoResult.Success -> {
                    balanceStr = res.data.first
                    available = res.data.second
                    owned = res.data.third
                }
                is RepoResult.Error -> Unit
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { loadBadges() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("badge_shop"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Surface(
                        color = AppColors.Primary.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = balanceStr,
                            color = AppColors.Primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AppColors.Primary)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (owned.isNotEmpty()) {
                    item {
                        Text("My Badges", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    items(owned, key = { "owned_${it.id}" }) { ub ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = ub.badge.fullIconUrl,
                                    contentDescription = ub.badge.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ub.badge.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                    if (!ub.badge.description.isNullOrBlank()) {
                                        Text(ub.badge.description, color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                }
                                Button(
                                    enabled = !ub.isEquipped,
                                    onClick = {
                                        scope.launch {
                                            val r = viewModel.modulesRepo.equipBadge(ub.badgeId)
                                            val msg = when (r) {
                                                is RepoResult.Success -> r.data
                                                is RepoResult.Error -> r.message
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                            loadBadges()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                                ) {
                                    Text(if (ub.isEquipped) "Equipped" else "Equip", color = Color.White)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(AppStrings.tr("badge_shop"), color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                if (available.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(AppStrings.tr("empty_data"), color = ext.textSecondary)
                        }
                    }
                } else {
                    items(available, key = { "avail_${it.id}" }) { badge ->
                        Surface(
                            color = ext.cardBg,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                AsyncImage(
                                    model = badge.fullIconUrl,
                                    contentDescription = badge.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(badge.name, color = ext.textMain, fontWeight = FontWeight.Bold)
                                    Text(badge.formattedPrice, color = AppColors.Primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    if (!badge.description.isNullOrBlank()) {
                                        Text(badge.description, color = ext.textSecondary, fontSize = 12.sp)
                                    }
                                }
                                Button(
                                    enabled = !badge.isOwned,
                                    onClick = {
                                        scope.launch {
                                            val r = viewModel.modulesRepo.buyBadge(badge.id)
                                            val msg = when (r) {
                                                is RepoResult.Success -> r.data
                                                is RepoResult.Error -> r.message
                                            }
                                            snackbarHostState.showSnackbar(msg)
                                            loadBadges()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                                ) {
                                    Text(if (badge.isOwned) "Owned" else "Buy", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
