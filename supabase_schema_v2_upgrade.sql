-- =====================================================================
-- ABOTALAL v2.2 Upgrade Migration (Idempotent — Safe to run multiple times)
-- Adds:
--  1. Admin-only secrets table for LiveKit API Secret (never bundled in APK!)
--  2. Rich Campaigns / Ads Manager columns (placement, objective, analytics, creative)
--  3. Posts YouTube URL & mentions columns
--  4. Deposit Requests table for full Admin Wallet approval workflow
--  5. Strict RLS Policies protecting admin secrets & financial actions
-- =====================================================================

-- 1) Admin-only secrets table (LiveKit API Secret, gateway keys, etc.)
CREATE TABLE IF NOT EXISTS public.app_admin_secrets (
  key_name TEXT PRIMARY KEY,
  key_value TEXT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE public.app_admin_secrets ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "admins_only_select_secrets" ON public.app_admin_secrets;
CREATE POLICY "admins_only_select_secrets" ON public.app_admin_secrets
  FOR SELECT USING (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND p.role = 'admin'
    )
  );

DROP POLICY IF EXISTS "admins_only_write_secrets" ON public.app_admin_secrets;
CREATE POLICY "admins_only_write_secrets" ON public.app_admin_secrets
  FOR ALL USING (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND p.role = 'admin'
    )
  ) WITH CHECK (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND p.role = 'admin'
    )
  );

-- 2) Extend campaigns table for full Ads Manager
ALTER TABLE public.campaigns
  ADD COLUMN IF NOT EXISTS brand_name TEXT,
  ADD COLUMN IF NOT EXISTS objective TEXT DEFAULT 'awareness',
  ADD COLUMN IF NOT EXISTS placement TEXT DEFAULT 'feed',
  ADD COLUMN IF NOT EXISTS daily_budget NUMERIC(12,2),
  ADD COLUMN IF NOT EXISTS target_country TEXT DEFAULT 'all',
  ADD COLUMN IF NOT EXISTS media_url TEXT,
  ADD COLUMN IF NOT EXISTS cta_text TEXT DEFAULT 'اعرف المزيد',
  ADD COLUMN IF NOT EXISTS target_url TEXT,
  ADD COLUMN IF NOT EXISTS duration_days INTEGER DEFAULT 7,
  ADD COLUMN IF NOT EXISTS impressions_count INTEGER DEFAULT 0,
  ADD COLUMN IF NOT EXISTS clicks_count INTEGER DEFAULT 0,
  ADD COLUMN IF NOT EXISTS spend_amount NUMERIC(12,2) DEFAULT 0;

-- 3) Extend posts table for YouTube embeds & mentions
ALTER TABLE public.posts
  ADD COLUMN IF NOT EXISTS youtube_url TEXT,
  ADD COLUMN IF NOT EXISTS mentions TEXT[] DEFAULT ARRAY[]::TEXT[];

-- 3b) Extend profiles table for user interests
ALTER TABLE public.profiles
  ADD COLUMN IF NOT EXISTS interests TEXT[] DEFAULT ARRAY[]::TEXT[];

-- 4) Deposit requests table for Admin Wallet management
CREATE TABLE IF NOT EXISTS public.deposit_requests (
  id BIGSERIAL PRIMARY KEY,
  user_id INTEGER NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
  gateway TEXT NOT NULL DEFAULT 'تحويل بنكي',
  reference_note TEXT,
  status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'completed', 'rejected')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  reviewed_at TIMESTAMPTZ
);

ALTER TABLE public.deposit_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "users_read_own_deposits_or_admin" ON public.deposit_requests;
CREATE POLICY "users_read_own_deposits_or_admin" ON public.deposit_requests
  FOR SELECT USING (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND (p.id = user_id OR p.role = 'admin')
    )
  );

DROP POLICY IF EXISTS "users_create_own_deposits" ON public.deposit_requests;
CREATE POLICY "users_create_own_deposits" ON public.deposit_requests
  FOR INSERT WITH CHECK (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND p.id = user_id
    )
  );

DROP POLICY IF EXISTS "admins_update_deposits" ON public.deposit_requests;
CREATE POLICY "admins_update_deposits" ON public.deposit_requests
  FOR UPDATE USING (
    EXISTS (
      SELECT 1 FROM public.profiles p
      WHERE p.auth_uid = auth.uid() AND p.role = 'admin'
    )
  );

-- 5) Ensure app_settings defaults point to ABOTALAL & LiveKit public endpoint
UPDATE public.app_settings
SET app_name = 'ABOTALAL',
    updated_at = NOW()
WHERE id = 1;

-- 6) User follows table (profiles follow/unfollow + counters trigger)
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
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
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

-- 7) Optional stream_uuid column on notifications for direct live-stream deep linking
ALTER TABLE public.notifications
  ADD COLUMN IF NOT EXISTS stream_uuid TEXT;

-- 8) Prevent new self-conversations and self-calls at the database level
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'conversations_no_self_chat'
  ) THEN
    ALTER TABLE public.conversations
      ADD CONSTRAINT conversations_no_self_chat CHECK (user_one_id <> user_two_id) NOT VALID;
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM pg_constraint WHERE conname = 'calls_no_self_call'
  ) THEN
    ALTER TABLE public.calls
      ADD CONSTRAINT calls_no_self_call CHECK (caller_id <> callee_id) NOT VALID;
  END IF;
END $$;

-- 9) Clean up any legacy self-notifications so unread badges stay 100% real
DELETE FROM public.notifications WHERE actor_id = user_id;

-- Note: After running this migration, enter your LiveKit API Secret in either:
--   (a) Supabase Edge Function Secrets: LIVEKIT_URL, LIVEKIT_API_KEY, LIVEKIT_API_SECRET
--   (b) Or via ABOTALAL Admin Panel -> Agora & LiveKit -> Secret field (admin RLS protected)
-- And make sure Agora App ID is a valid 32-character hexadecimal App ID from Agora Console
-- (do NOT paste the 15-character LiveKit API Key into Agora App ID).

