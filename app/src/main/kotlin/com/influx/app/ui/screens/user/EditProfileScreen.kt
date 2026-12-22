package com.influx.app.ui.screens.user

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.influx.app.data.repository.RepoResult
import com.influx.app.ui.components.BrandGlassCard
import com.influx.app.ui.components.BrandTricolorStrip
import com.influx.app.ui.components.CustomAvatar
import com.influx.app.ui.components.GradientPrimaryButton
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SuggestedInterests = listOf(
    "التقنية", "البرمجة", "الذكاء الاصطناعي", "التصميم",
    "التصوير", "صناعة المحتوى", "السفر", "الأعمال",
    "التسويق", "الرياضة", "كرة القدم", "الصحة واللياقة",
    "القراءة", "الموسيقى", "السينما", "الألعاب",
    "الطبخ", "السيارات"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditProfileScreen(
    viewModel: InfluxViewModel,
    onBack: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val user by viewModel.currentUser.collectAsState()

    var name by remember(user?.id) { mutableStateOf(user?.name.orEmpty()) }
    var bio by remember(user?.id) { mutableStateOf(user?.bio.orEmpty()) }
    var phone by remember(user?.id) { mutableStateOf(user?.phone.orEmpty()) }
    var website by remember(user?.id) { mutableStateOf(user?.website.orEmpty()) }
    var work by remember(user?.id) { mutableStateOf(user?.work.orEmpty()) }
    var education by remember(user?.id) { mutableStateOf(user?.education.orEmpty()) }
    var location by remember(user?.id) { mutableStateOf(user?.location.orEmpty()) }
    var selectedInterests by remember(user?.id) { mutableStateOf(user?.interests ?: emptyList()) }
    var customInterest by remember { mutableStateOf("") }

    var pendingAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCoverUri by remember { mutableStateOf<Uri?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingAvatarUri = uri
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pendingCoverUri = uri
    }

    fun addCustomInterest() {
        val clean = customInterest.trim().removePrefix("#").trim()
        if (clean.isNotBlank() && selectedInterests.none { it.equals(clean, ignoreCase = true) }) {
            if (selectedInterests.size < 20) {
                selectedInterests = selectedInterests + clean
                customInterest = ""
            } else {
                scope.launch { snackbarHostState.showSnackbar("الحد الأقصى 20 اهتماماً") }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.ManageAccounts, contentDescription = null, tint = ext.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("تعديل الملف الشخصي", fontWeight = FontWeight.ExtraBold)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("edit_profile_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع")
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
                .verticalScroll(rememberScrollState())
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cover & Avatar Visual Editor
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ext.cardBg)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(215.dp)
                ) {
                    val coverModel: Any? = pendingCoverUri ?: user?.coverFullUrl
                    if (coverModel != null) {
                        AsyncImage(
                            model = coverModel,
                            contentDescription = "صورة الغلاف",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .clickable {
                                    coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .background(Brush.linearGradient(listOf(ext.brandBlue, ext.primary, ext.accentRed.copy(alpha = 0.85f))))
                                .clickable {
                                    coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                        )
                    }

                    // Cover Change Pill Button (48dp touch target)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                            .testTag("edit_cover_photo_button")
                            .clickable {
                                coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = "تغيير صورة الغلاف", tint = Color.White, modifier = Modifier.size(16.dp))
                            Text(
                                text = if (pendingCoverUri != null) "تم اختيار غلاف جديد" else "تغيير الغلاف",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Overlapping Avatar Picker
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 18.dp)
                            .size(104.dp)
                            .testTag("edit_avatar_photo_button")
                            .clickable {
                                avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(98.dp)
                                .clip(CircleShape)
                                .border(4.dp, ext.cardBg, CircleShape)
                                .background(ext.cardBg)
                        ) {
                            if (pendingAvatarUri != null) {
                                AsyncImage(
                                    model = pendingAvatarUri,
                                    contentDescription = "صورة الملف الشخصي الجديدة",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                CustomAvatar(imageUrl = user?.avatarFullUrl, name = name.ifBlank { "User" }, size = 98.dp)
                            }
                        }

                        // Camera badge (48dp touch area handled by parent Box)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ext.primary)
                                .border(2.5.dp, ext.cardBg, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "تغيير صورة الملف الشخصي", tint = Color.White, modifier = Modifier.size(17.dp))
                        }
                    }

                    // Helper label
                    Text(
                        text = if (pendingAvatarUri != null) "تم اختيار صورة شخصية جديدة" else "اضغط على الصورة أو الغلاف للتغيير",
                        color = if (pendingAvatarUri != null) ext.primary else ext.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (pendingAvatarUri != null) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 16.dp, bottom = 14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Basic Info Card
                BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(Icons.Filled.Person, "المعلومات الأساسية")
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("الاسم الكامل") },
                            leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null, tint = ext.primary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_profile_name_input")
                        )
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it },
                            label = { Text("النبذة التعريفية (Bio)") },
                            leadingIcon = { Icon(Icons.Filled.Notes, contentDescription = null, tint = ext.primary) },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_profile_bio_input")
                        )
                        OutlinedTextField(
                            value = work,
                            onValueChange = { work = it },
                            label = { Text("العمل / المسمى الوظيفي") },
                            leadingIcon = { Icon(Icons.Filled.WorkOutline, contentDescription = null, tint = ext.primary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = education,
                            onValueChange = { education = it },
                            label = { Text("التعليم / الجامعة") },
                            leadingIcon = { Icon(Icons.Filled.School, contentDescription = null, tint = ext.primary) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = location,
                            onValueChange = { location = it },
                            label = { Text("المدينة / الموقع") },
                            leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = ext.accentRed) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Contact & Website Card
                BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionTitle(Icons.Filled.ContactPhone, "التواصل والموقع الإلكتروني")
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("رقم الهاتف") },
                            placeholder = { Text("+966 5X XXX XXXX") },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null, tint = ext.primary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_profile_phone_input")
                        )
                        OutlinedTextField(
                            value = website,
                            onValueChange = { website = it },
                            label = { Text("موقع الويب / الرابط الشخصي") },
                            placeholder = { Text("https://example.com") },
                            leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, tint = ext.primary) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("edit_profile_website_input")
                        )
                    }
                }

                // Interests Card
                BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Box(modifier = Modifier.weight(1f)) {
                                SectionTitle(Icons.Filled.Interests, "الاهتمامات")
                            }
                            Surface(
                                color = ext.primary.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "${selectedInterests.size} / 20",
                                    color = ext.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Custom interest input
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customInterest,
                                onValueChange = { customInterest = it },
                                placeholder = { Text("أضف اهتماماً خاصاً...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("edit_profile_interest_input")
                            )
                            Button(
                                onClick = { addCustomInterest() },
                                enabled = customInterest.isNotBlank(),
                                colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.heightIn(min = 52.dp).testTag("edit_profile_add_interest_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "إضافة اهتمام", tint = Color.White)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("إضافة", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Selected Interests (removable)
                        if (selectedInterests.isNotEmpty()) {
                            Text("اهتماماتك المختارة:", color = ext.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                selectedInterests.forEach { tag ->
                                    InputChip(
                                        selected = true,
                                        onClick = { selectedInterests = selectedInterests - tag },
                                        label = { Text(tag, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                        trailingIcon = {
                                            Icon(Icons.Filled.Close, contentDescription = "إزالة $tag", modifier = Modifier.size(16.dp))
                                        },
                                        colors = InputChipDefaults.inputChipColors(
                                            selectedContainerColor = ext.primary.copy(alpha = 0.14f),
                                            selectedLabelColor = ext.primary,
                                            selectedTrailingIconColor = ext.accentRed
                                        )
                                    )
                                }
                            }
                            HorizontalDivider(color = ext.divider)
                        }

                        Text("اقتراحات شائعة:", color = ext.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SuggestedInterests.forEach { suggestion ->
                                val isSelected = selectedInterests.any { it.equals(suggestion, ignoreCase = true) }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedInterests = if (isSelected) {
                                            selectedInterests.filterNot { it.equals(suggestion, ignoreCase = true) }
                                        } else if (selectedInterests.size < 20) {
                                            selectedInterests + suggestion
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("الحد الأقصى 20 اهتماماً") }
                                            selectedInterests
                                        }
                                    },
                                    label = { Text(suggestion, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ext.accentRed.copy(alpha = 0.12f),
                                        selectedLabelColor = ext.accentRed
                                    )
                                )
                            }
                        }
                    }
                }

                // Save Button
                GradientPrimaryButton(
                    text = "حفظ التغييرات",
                    isLoading = isSaving,
                    enabled = name.isNotBlank() && !isSaving,
                    onClick = {
                        scope.launch {
                            isSaving = true
                            when (
                                val res = viewModel.repo.updateFullProfile(
                                    context = context,
                                    name = name,
                                    bio = bio,
                                    phone = phone,
                                    website = website,
                                    work = work,
                                    education = education,
                                    location = location,
                                    interests = selectedInterests,
                                    avatarUri = pendingAvatarUri,
                                    coverUri = pendingCoverUri
                                )
                            ) {
                                is RepoResult.Success -> {
                                    viewModel.updateCurrentUserLocally(res.data.first)
                                    val msg = if (res.data.second) {
                                        "تم حفظ وتحديث الملف الشخصي بنجاح!"
                                    } else {
                                        "تم تحديث بياناتك والصور! تم حفظ الاهتمامات محلياً (شغّل supabase_schema_v2_upgrade.sql لمزامنتها سحابياً)."
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                    delay(500)
                                    onBack()
                                }
                                is RepoResult.Error -> {
                                    snackbarHostState.showSnackbar(res.message)
                                }
                            }
                            isSaving = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("edit_profile_save_button")
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String
) {
    val ext = LocalInfluxColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, contentDescription = null, tint = ext.primary, modifier = Modifier.size(20.dp))
        Text(title, color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}
