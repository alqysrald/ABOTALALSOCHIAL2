package com.influx.app.ui.screens.splash

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.R
import com.influx.app.config.AppConfig
import com.influx.app.data.models.AppControlModel
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import com.influx.app.ui.components.LanguagePickerSheet
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    appControl: AppControlModel?,
    showUpdateDialog: Boolean,
    onDismissUpdate: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val context = LocalContext.current
    val scale = remember { Animatable(0.75f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            scale.animateTo(1.0f, animationSpec = tween(700, easing = FastOutSlowInEasing))
        }
        launch {
            alpha.animateTo(1f, animationSpec = tween(700))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .scale(scale.value)
                .alpha(alpha.value)
        ) {
            Image(
                painter = painterResource(R.drawable.abutalal_launcher_icon_1797518673086),
                contentDescription = AppConfig.APP_NAME,
                modifier = Modifier
                    .size(116.dp)
                    .clip(RoundedCornerShape(28.dp))
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = AppConfig.APP_NAME,
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AppColors.Primary,
                letterSpacing = (-1).sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = AppStrings.tr("app_tagline"),
                color = ext.textSecondary,
                fontSize = 15.sp,
                letterSpacing = 0.8.sp
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 48.dp)
        ) {
            CircularProgressIndicator(
                color = AppColors.Primary,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "v${AppConfig.APP_VERSION}",
                color = ext.textSecondary.copy(alpha = 0.5f),
                fontSize = 12.sp
            )
        }
    }

    if (showUpdateDialog && appControl != null) {
        AlertDialog(
            onDismissRequest = { if (!appControl.forceUpdate) onDismissUpdate() },
            containerColor = ext.cardBg,
            title = { Text(AppStrings.tr("update_required"), fontWeight = FontWeight.Bold) },
            text = { Text(appControl.updateMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        val url = appControl.storeUrlAndroid ?: "https://${AppConfig.WEB_DOMAIN}"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary)
                ) {
                    Text(AppStrings.tr("update_now"))
                }
            },
            dismissButton = if (!appControl.forceUpdate) {
                {
                    TextButton(onClick = onDismissUpdate) {
                        Text(AppStrings.tr("continue_anyway"))
                    }
                }
            } else null
        )
    }
}

@Composable
fun MaintenanceScreen(
    message: String,
    onRetry: () -> Unit
) {
    val ext = LocalInfluxColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(AppColors.Warning.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Engineering,
                    contentDescription = null,
                    tint = AppColors.Warning,
                    modifier = Modifier.size(48.dp)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = AppStrings.tr("maintenance_mode"),
                style = MaterialTheme.typography.headlineSmall,
                color = ext.textMain,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.Primary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("maintenance_retry_button")
            ) {
                Text(AppStrings.tr("retry"))
            }
        }
    }
}

private data class OnboardingSlide(
    val titleKey: String,
    val descKey: String,
    val icon: ImageVector
)

@Composable
fun OnboardingScreen(
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onComplete: () -> Unit
) {
    val ext = LocalInfluxColors.current
    val slides = remember {
        listOf(
            OnboardingSlide("onboarding_title_1", "onboarding_desc_1", Icons.Filled.Groups),
            OnboardingSlide("onboarding_title_2", "onboarding_desc_2", Icons.Filled.PhotoLibrary),
            OnboardingSlide("onboarding_title_3", "onboarding_desc_3", Icons.Filled.TrendingUp)
        )
    }
    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    var showLangSheet by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        // Subtle glow circle matching Flutter onboarding_page.dart
        Box(
            modifier = Modifier
                .size(280.dp)
                .offset(x = (-80).dp, y = (-80).dp)
                .blur(70.dp)
                .clip(CircleShape)
                .background(AppColors.Primary.copy(alpha = 0.25f))
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilledTonalButton(
                    onClick = { showLangSheet = true },
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.testTag("onboarding_language_button")
                ) {
                    Text("${currentLanguage.flag} ${currentLanguage.displayName.substringBefore(" ")}")
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f)
            ) { pageIndex ->
                val slide = slides[pageIndex]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = AppStrings.tr(slide.titleKey),
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ext.textMain
                    )
                    Spacer(modifier = Modifier.height(36.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(CircleShape)
                                .background(AppColors.Primary.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = slide.icon,
                                contentDescription = null,
                                tint = AppColors.Primary,
                                modifier = Modifier.size(110.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(36.dp))
                    Text(
                        text = AppStrings.tr(slide.descKey),
                        style = MaterialTheme.typography.bodyLarge,
                        color = ext.textSecondary,
                        lineHeight = 24.sp
                    )
                }
            }

            val isLast = pagerState.currentPage == slides.lastIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onComplete,
                    modifier = Modifier.testTag("onboarding_skip_button")
                ) {
                    Text(
                        text = AppStrings.tr("skip"),
                        color = ext.textMain,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slides.size) { index ->
                        val active = index == pagerState.currentPage
                        Box(
                            modifier = Modifier
                                .height(8.dp)
                                .width(if (active) 24.dp else 8.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) AppColors.Primary
                                    else ext.textSecondary.copy(alpha = 0.25f)
                                )
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = AppColors.Primary,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(60.dp)
                        .testTag("onboarding_next_button")
                        .clickable {
                            if (isLast) onComplete()
                            else scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isLast) Icons.Filled.LockOpen else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Next",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }
    }

    if (showLangSheet) {
        LanguagePickerSheet(
            currentLanguage = currentLanguage,
            onSelect = onLanguageChange,
            onDismiss = { showLangSheet = false }
        )
    }
}
