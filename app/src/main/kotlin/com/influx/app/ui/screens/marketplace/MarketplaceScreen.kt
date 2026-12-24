package com.influx.app.ui.screens.marketplace

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import com.influx.app.data.models.CategoryModel
import com.influx.app.data.models.ProductModel
import com.influx.app.data.repository.RepoResult
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.navigation.InfluxRoutes
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val selectedCountry by viewModel.selectedCountry.collectAsState()
    val currentUser by viewModel.currentUser.collectAsState()

    var categories by remember { mutableStateOf<List<CategoryModel>>(emptyList()) }
    var selectedCategoryId by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showMyListings by remember { mutableStateOf(false) }
    var products by remember { mutableStateOf<List<ProductModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedProduct by remember { mutableStateOf<ProductModel?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    fun loadProducts() {
        scope.launch {
            isLoading = true
            if (showMyListings) {
                products = viewModel.modulesRepo.getMyListings()
            } else {
                when (val res = viewModel.modulesRepo.getProducts(
                    categoryId = selectedCategoryId,
                    query = searchQuery.trim().ifBlank { null },
                    country = selectedCountry
                )) {
                    is RepoResult.Success -> products = res.data.first
                    is RepoResult.Error -> Unit
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(Unit) {
        categories = viewModel.modulesRepo.getMarketplaceCategories()
    }
    LaunchedEffect(selectedCategoryId, showMyListings, selectedCountry) {
        loadProducts()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(AppStrings.tr("marketplace"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(onClick = { showMyListings = !showMyListings }) {
                        Text(if (showMyListings) AppStrings.tr("marketplace") else AppStrings.tr("my_listings"))
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = AppColors.Primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("marketplace_create_button")
            ) {
                Icon(Icons.Filled.Add, contentDescription = AppStrings.tr("create_listing"))
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!showMyListings) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(AppStrings.tr("search_products")) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { loadProducts() },
                        colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                    ) {
                        Text(AppStrings.tr("search"), color = Color.White)
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategoryId == null,
                            onClick = { selectedCategoryId = null },
                            label = { Text(AppStrings.tr("all_categories")) }
                        )
                    }
                    items(categories, key = { it.id }) { cat ->
                        FilterChip(
                            selected = selectedCategoryId == cat.id,
                            onClick = { selectedCategoryId = cat.id },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AppColors.Primary)
                }
            } else if (products.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(AppStrings.tr("no_products_found"), color = ext.textSecondary)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(products.chunked(2)) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { product ->
                                ProductGridCard(
                                    product = product,
                                    modifier = Modifier.weight(1f),
                                    onClick = { selectedProduct = product }
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    selectedProduct?.let { prod ->
        val isOwnListing = currentUser?.id != null && currentUser?.id == prod.sellerId
        ProductDetailDialog(
            product = prod,
            canMessageSeller = !isOwnListing && prod.sellerId > 0,
            onDismiss = { selectedProduct = null },
            onToggleSave = {
                scope.launch {
                    val saved = viewModel.modulesRepo.toggleSaveProduct(prod.id)
                    selectedProduct = prod.copy(isSaved = saved)
                    loadProducts()
                }
            },
            onMessageSeller = {
                selectedProduct = null
                if (!isOwnListing && prod.sellerId > 0) {
                    onNavigate(
                        InfluxRoutes.chat(
                            conversationId = 0,
                            title = prod.sellerName ?: "Seller",
                            isRoom = false,
                            otherUserId = prod.sellerId
                        )
                    )
                }
            }
        )
    }

    if (showCreateDialog) {
        CreateListingDialog(
            categories = categories,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, desc, price, catId, cond, loc, uris ->
                scope.launch {
                    val res = viewModel.modulesRepo.createProduct(context, title, desc, price, catId, cond, loc, uris)
                    if (res is RepoResult.Success) {
                        showCreateDialog = false
                        loadProducts()
                    }
                }
            }
        )
    }
}

@Composable
private fun ProductGridCard(
    product: ProductModel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = ext.cardBg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .border(1.dp, ext.divider, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column {
            AsyncImage(
                model = product.fullPrimaryImage,
                contentDescription = product.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(135.dp)
                    .background(ext.divider.copy(alpha = 0.4f))
            )
            Column(modifier = Modifier.padding(10.dp)) {
                Text(product.formattedPrice, color = AppColors.Primary, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = product.title,
                    color = ext.textMain,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!product.location.isNullOrBlank()) {
                    Text(
                        text = product.location,
                        color = ext.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ProductDetailDialog(
    product: ProductModel,
    canMessageSeller: Boolean,
    onDismiss: () -> Unit,
    onToggleSave: () -> Unit,
    onMessageSeller: () -> Unit
) {
    val ext = LocalInfluxColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(product.title, color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!product.fullPrimaryImage.isNullOrBlank()) {
                    AsyncImage(
                        model = product.fullPrimaryImage,
                        contentDescription = product.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(product.formattedPrice, color = AppColors.Primary, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                Text("${product.conditionLabel} • ${product.location.orEmpty()}", color = ext.textSecondary, fontSize = 12.sp)
                if (!product.description.isNullOrBlank()) {
                    Text(product.description, color = ext.textMain, fontSize = 14.sp)
                }
                if (!product.sellerName.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CustomAvatar(imageUrl = product.sellerAvatar, name = product.sellerName, size = 32.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(product.sellerName, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (canMessageSeller) {
                Button(
                    onClick = onMessageSeller,
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(AppStrings.tr("messages"), color = Color.White)
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onToggleSave) {
                    Text(if (product.isSaved) AppStrings.tr("unsave_post") else AppStrings.tr("save_post"))
                }
                TextButton(onClick = onDismiss) { Text(AppStrings.tr("close")) }
            }
        }
    )
}

@Composable
private fun CreateListingDialog(
    categories: List<CategoryModel>,
    onDismiss: () -> Unit,
    onCreate: (String, String, Double, Int, String, String?, List<Uri>) -> Unit
) {
    val ext = LocalInfluxColors.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var selectedCatId by remember { mutableIntStateOf(categories.firstOrNull()?.id ?: 1) }
    var selectedUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(4)) { uris ->
        if (uris.isNotEmpty()) selectedUris = uris
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ext.cardBg,
        title = { Text(AppStrings.tr("create_listing"), color = ext.textMain, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = it },
                    label = { Text("Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Location") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                if (categories.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categories, key = { it.id }) { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = { selectedCatId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (selectedUris.isEmpty()) "Add Photos" else "${selectedUris.size} photo(s) selected")
                }
            }
        },
        confirmButton = {
            val p = price.toDoubleOrNull()
            Button(
                enabled = title.isNotBlank() && p != null && p > 0,
                onClick = {
                    if (p != null) onCreate(title.trim(), description.trim(), p, selectedCatId, "new", location.trim().ifBlank { null }, selectedUris)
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
