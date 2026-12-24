package com.influx.app.ui.screens.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.influx.app.config.AppConfig
import com.influx.app.ui.components.BrandGlassCard
import com.influx.app.ui.theme.AppColors
import com.influx.app.ui.theme.LocalInfluxColors
import com.influx.app.ui.viewmodel.InfluxViewModel
import kotlinx.coroutines.launch

private const val LATEST_SQL_UPGRADE = """-- =====================================================================
-- ABOTALAL Latest Upgrade Migration (Idempotent — Safe to re-run)
-- الصق هذا الكود في: Supabase Dashboard -> SQL Editor -> Run
-- =====================================================================

-- 1) Admin-only secrets table (LiveKit API Secret)
CREATE TABLE IF NOT EXISTS public.app_admin_secrets (
  key_name TEXT PRIMARY KEY,
  key_value TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.app_admin_secrets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "admins_only_select_secrets" ON public.app_admin_secrets;
CREATE POLICY "admins_only_select_secrets" ON public.app_admin_secrets
  FOR SELECT USING (
    EXISTS (SELECT 1 FROM public.profiles p WHERE p.auth_uid = auth.uid() AND p.role = 'admin')
  );

DROP POLICY IF EXISTS "admins_only_write_secrets" ON public.app_admin_secrets;
CREATE POLICY "admins_only_write_secrets" ON public.app_admin_secrets
  FOR ALL USING (
    EXISTS (SELECT 1 FROM public.profiles p WHERE p.auth_uid = auth.uid() AND p.role = 'admin')
  ) WITH CHECK (
    EXISTS (SELECT 1 FROM public.profiles p WHERE p.auth_uid = auth.uid() AND p.role = 'admin')
  );

-- 2) User follows table + followers/following counters trigger
CREATE TABLE IF NOT EXISTS public.user_follows (
  id BIGSERIAL PRIMARY KEY,
  follower_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  following_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  UNIQUE (follower_id, following_id),
  CHECK (follower_id <> following_id)
);

CREATE INDEX IF NOT EXISTS idx_user_follows_follower ON public.user_follows(follower_id);
CREATE INDEX IF NOT EXISTS idx_user_follows_following ON public.user_follows(following_id);

ALTER TABLE public.user_follows ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "user_follows_select_all" ON public.user_follows;
CREATE POLICY "user_follows_select_all" ON public.user_follows
  FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS "user_follows_insert_own" ON public.user_follows;
CREATE POLICY "user_follows_insert_own" ON public.user_follows
  FOR INSERT WITH CHECK (follower_id = public.current_profile_id() AND follower_id <> following_id);

DROP POLICY IF EXISTS "user_follows_delete_own" ON public.user_follows;
CREATE POLICY "user_follows_delete_own" ON public.user_follows
  FOR DELETE USING (follower_id = public.current_profile_id());

CREATE OR REPLACE FUNCTION public.handle_user_follow_change()
RETURNS TRIGGER LANGUAGE plpgsql SECURITY DEFINER SET search_path = public AS $$
BEGIN
  IF TG_OP = 'INSERT' THEN
    UPDATE public.profiles SET followers_count = followers_count + 1 WHERE id = NEW.following_id;
    UPDATE public.profiles SET following_count = following_count + 1 WHERE id = NEW.follower_id;
    RETURN NEW;
  ELSIF TG_OP = 'DELETE' THEN
    UPDATE public.profiles SET followers_count = GREATEST(0, followers_count - 1) WHERE id = OLD.following_id;
    UPDATE public.profiles SET following_count = GREATEST(0, following_count - 1) WHERE id = OLD.follower_id;
    RETURN OLD;
  END IF;
  RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS on_user_follow_change ON public.user_follows;
CREATE TRIGGER on_user_follow_change
  AFTER INSERT OR DELETE ON public.user_follows
  FOR EACH ROW EXECUTE FUNCTION public.handle_user_follow_change();

-- 3) Direct live-stream deep-link column on notifications
ALTER TABLE public.notifications
  ADD COLUMN IF NOT EXISTS stream_uuid TEXT;

-- 4) Prevent new self-conversations and self-calls at DB level
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'conversations_no_self_chat') THEN
    ALTER TABLE public.conversations
      ADD CONSTRAINT conversations_no_self_chat CHECK (user_one_id <> user_two_id) NOT VALID;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'calls_no_self_call') THEN
    ALTER TABLE public.calls
      ADD CONSTRAINT calls_no_self_call CHECK (caller_id <> callee_id) NOT VALID;
  END IF;
END $$;

-- 5) Clean up any legacy self-notifications so badge counts stay 100% accurate
DELETE FROM public.notifications WHERE actor_id = user_id;

-- 6) Ensure profile interests column exists
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS interests TEXT[] DEFAULT ARRAY[]::TEXT[];"""

private const val LIVEKIT_EDGE_FUNCTION_COMMANDS = """supabase secrets set LIVEKIT_URL="wss://abotalal-jiwvr8he.livekit.cloud"
supabase secrets set LIVEKIT_API_KEY="YOUR_LIVEKIT_API_KEY"
supabase secrets set LIVEKIT_API_SECRET="YOUR_LIVEKIT_API_SECRET"
supabase functions deploy livekit-token"""

@Composable
internal fun AdminSupabaseTab(
    viewModel: InfluxViewModel,
    snackbar: SnackbarHostState
) {
    val ext = LocalInfluxColors.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var showPublishableKey by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var schemaChecks by remember { mutableStateOf<List<Triple<String, Boolean, String>>>(emptyList()) }

    fun copyText(label: String, text: String) {
        clipboard.setText(AnnotatedString(text))
        scope.launch { snackbar.showSnackbar("تم نسخ $label إلى الحافظة") }
    }

    fun runHealthCheck() {
        scope.launch {
            isChecking = true
            schemaChecks = viewModel.repo.adminCheckSupabaseSchema()
            isChecking = false
        }
    }

    LaunchedEffect(Unit) { runHealthCheck() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1) Connection Info Card
        BrandGlassCard(modifier = Modifier.fillMaxWidth(), highlightAccent = true) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Storage, contentDescription = null, tint = ext.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("بيانات الاتصال بـ Supabase", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }

                InfoCopyRow(
                    label = "Project URL",
                    value = AppConfig.SUPABASE_URL,
                    onCopy = { copyText("رابط المشروع", AppConfig.SUPABASE_URL) }
                )

                val maskedKey = if (showPublishableKey) {
                    AppConfig.SUPABASE_PUBLISHABLE_KEY
                } else {
                    AppConfig.SUPABASE_PUBLISHABLE_KEY.take(18) + "••••••••••••"
                }
                InfoCopyRow(
                    label = "Publishable Key (آمن للعميل)",
                    value = maskedKey,
                    onCopy = { copyText("المفتاح العام", AppConfig.SUPABASE_PUBLISHABLE_KEY) },
                    extraActionIcon = if (showPublishableKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    extraActionDesc = "إظهار أو إخفاء المفتاح",
                    onExtraAction = { showPublishableKey = !showPublishableKey }
                )

                InfoCopyRow(
                    label = "Storage Bucket",
                    value = AppConfig.SUPABASE_STORAGE_BUCKET,
                    onCopy = { copyText("اسم الحاوية", AppConfig.SUPABASE_STORAGE_BUCKET) }
                )

                InfoCopyRow(
                    label = "LiveKit Edge Function URL",
                    value = "${AppConfig.SUPABASE_URL}/functions/v1/livekit-token",
                    onCopy = { copyText("رابط دالة LiveKit", "${AppConfig.SUPABASE_URL}/functions/v1/livekit-token") }
                )

                Text(
                    "ملاحظة أمنية: مفتاح الخدمة السري (sb_secret_) ومفتاح LiveKit السري لا يُحفظان أبداً داخل التطبيق.",
                    color = ext.textSecondary,
                    fontSize = 11.sp
                )
            }
        }

        // 2) Live Schema Health Check Card
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("فحص الجداول والخدمات مباشرة", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    OutlinedButton(
                        enabled = !isChecking,
                        onClick = { runHealthCheck() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("admin_supabase_check_button")
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ext.primary)
                        } else {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("فحص الآن", fontSize = 12.sp)
                        }
                    }
                }

                if (schemaChecks.isEmpty() && isChecking) {
                    Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ext.primary)
                    }
                } else {
                    schemaChecks.forEach { (label, ok, detail) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background((if (ok) AppColors.Success else ext.accentRed).copy(alpha = 0.08f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (ok) AppColors.Success else ext.accentRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Filled.Check else Icons.Filled.Close,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, color = ext.textMain, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(detail, color = if (ok) AppColors.Success else ext.accentRed, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 3) Copyable Latest SQL Upgrade Migration
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("أحدث كود تحديث الجداول (SQL)", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    "بدل فتح مجلد المشروع، انسخ هذا الكود مباشرة والصقه في:\nSupabase Dashboard ← SQL Editor ← Run\n(آمن للتكرار ولا يحذف بياناتك.)",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
                Button(
                    onClick = { copyText("كود SQL", LATEST_SQL_UPGRADE) },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.primary),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_copy_sql_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("نسخ كود SQL بالكامل", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A))
                        .border(1.dp, ext.divider, RoundedCornerShape(12.dp))
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = LATEST_SQL_UPGRADE,
                            color = Color(0xFFE2E8F0),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // 4) LiveKit Edge Function Deploy Commands
        BrandGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("أوامر نشر دالة LiveKit (livekit-token)", color = ext.textMain, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "لتشغيل المكالمات والبث عبر LiveKit Cloud، يجب نشر دالة supabase/functions/livekit-token على مشروعك في Supabase وضبط الأسرار التالية:",
                    color = ext.textSecondary,
                    fontSize = 12.sp
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0F172A))
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = LIVEKIT_EDGE_FUNCTION_COMMANDS,
                            color = Color(0xFF93C5FD),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
                OutlinedButton(
                    onClick = { copyText("أوامر نشر LiveKit", LIVEKIT_EDGE_FUNCTION_COMMANDS) },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("نسخ أوامر النشر")
                }
            }
        }
    }
}

@Composable
private fun InfoCopyRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
    extraActionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    extraActionDesc: String? = null,
    onExtraAction: (() -> Unit)? = null
) {
    val ext = LocalInfluxColors.current
    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ext.divider, RoundedCornerShape(12.dp))
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, color = ext.textSecondary, fontSize = 11.sp)
                Text(
                    value,
                    color = ext.textMain,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
            }
            if (extraActionIcon != null && onExtraAction != null) {
                IconButton(onClick = onExtraAction) {
                    Icon(extraActionIcon, contentDescription = extraActionDesc, tint = ext.textSecondary, modifier = Modifier.size(20.dp))
                }
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ $label", tint = ext.primary, modifier = Modifier.size(20.dp))
            }
        }
    }
}
