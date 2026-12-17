-- ============================================================================
-- منصة أبوطلال (AbuTalal) — Complete Supabase PostgreSQL Schema, Triggers & RLS
-- انسخ هذا الملف بالكامل والصقه في: Supabase Dashboard -> SQL Editor -> Run
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1) App Global Settings (Admin controlled)
CREATE TABLE IF NOT EXISTS public.app_settings (
    id INT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
    app_name TEXT NOT NULL DEFAULT 'أبوطلال',
    maintenance_mode BOOLEAN NOT NULL DEFAULT FALSE,
    maintenance_message TEXT NOT NULL DEFAULT 'نقوم حالياً بأعمال صيانة مجدولة. سنعود قريباً.',
    currency_symbol TEXT NOT NULL DEFAULT '$',
    news_ticker_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    news_ticker_text TEXT NOT NULL DEFAULT 'مرحباً بكم في منصة أبوطلال للتواصل الاجتماعي وصناع المحتوى!',
    news_ticker_link TEXT DEFAULT '',
    agora_app_id TEXT NOT NULL DEFAULT '',
    min_version TEXT NOT NULL DEFAULT '1.0.0',
    latest_version TEXT NOT NULL DEFAULT '2.1.0',
    force_update BOOLEAN NOT NULL DEFAULT FALSE,
    feature_flags JSONB NOT NULL DEFAULT '{
      "live_streaming": true,
      "groups_system": true,
      "marketplace_system": true,
      "pages_system": true,
      "creator_campaigns": true,
      "watch_system": true,
      "chat_system": true,
      "news_ticker": true,
      "country_filter": true,
      "wallet_system": true,
      "badge_system": true,
      "blogs_system": true,
      "events_system": true,
      "memories_system": true,
      "common_things_system": true,
      "saved_posts_system": true,
      "forum_system": true,
      "threads_system": true
    }'::jsonb,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO public.app_settings (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

-- 2) User Profiles (linked 1:1 with Supabase Auth users)
CREATE TABLE IF NOT EXISTS public.profiles (
    id BIGSERIAL PRIMARY KEY,
    auth_uid UUID UNIQUE NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    username TEXT UNIQUE NOT NULL,
    email TEXT,
    phone TEXT,
    avatar TEXT,
    cover_photo TEXT,
    bio TEXT,
    location TEXT,
    work TEXT,
    education TEXT,
    website TEXT,
    gender TEXT,
    birth_date TEXT,
    country TEXT DEFAULT 'SA',
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'creator', 'admin')),
    profile_type TEXT NOT NULL DEFAULT 'user' CHECK (profile_type IN ('user', 'creator', 'business')),
    kyc_status TEXT NOT NULL DEFAULT 'none' CHECK (kyc_status IN ('none', 'pending', 'approved', 'rejected')),
    is_banned BOOLEAN NOT NULL DEFAULT FALSE,
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    last_seen_at TIMESTAMPTZ DEFAULT NOW(),
    friends_count INT NOT NULL DEFAULT 0,
    followers_count INT NOT NULL DEFAULT 0,
    following_count INT NOT NULL DEFAULT 0,
    wallet_balance NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    equipped_badge_id BIGINT,
    privacy_profile TEXT NOT NULL DEFAULT 'public',
    privacy_posts TEXT NOT NULL DEFAULT 'public',
    privacy_online_status BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_profiles_auth_uid ON public.profiles(auth_uid);
CREATE INDEX IF NOT EXISTS idx_profiles_username ON public.profiles(username);

-- Helper functions for RLS
CREATE OR REPLACE FUNCTION public.current_profile_id()
RETURNS BIGINT
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT id FROM public.profiles WHERE auth_uid = auth.uid() LIMIT 1;
$$;

CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE auth_uid = auth.uid() AND role = 'admin' AND is_banned = FALSE
    );
$$;

-- First registered user (or owner email) automatically becomes Admin + Creator
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_count INT;
    v_name TEXT;
    v_username TEXT;
    v_is_first BOOLEAN;
BEGIN
    SELECT COUNT(*) INTO v_count FROM public.profiles;
    v_is_first := (v_count = 0) OR (LOWER(COALESCE(NEW.email, '')) = 'abdualhamid100@gmail.com');
    v_name := COALESCE(NULLIF(TRIM(NEW.raw_user_meta_data->>'name'), ''), SPLIT_PART(COALESCE(NEW.email, 'User'), '@', 1));
    v_username := LOWER(REGEXP_REPLACE(
        COALESCE(NULLIF(TRIM(NEW.raw_user_meta_data->>'username'), ''), SPLIT_PART(COALESCE(NEW.email, 'user'), '@', 1) || '_' || SUBSTR(NEW.id::TEXT, 1, 5)),
        '[^a-zA-Z0-9_]', '_', 'g'
    ));

    INSERT INTO public.profiles (auth_uid, name, username, email, role, profile_type, kyc_status)
    VALUES (
        NEW.id,
        v_name,
        v_username,
        NEW.email,
        CASE WHEN v_is_first THEN 'admin' ELSE 'user' END,
        CASE WHEN v_is_first THEN 'creator' ELSE 'user' END,
        CASE WHEN v_is_first THEN 'approved' ELSE 'none' END
    )
    ON CONFLICT (auth_uid) DO NOTHING;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- Atomic one-time claim if no admin exists yet
CREATE OR REPLACE FUNCTION public.claim_initial_admin()
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_has_admin BOOLEAN;
BEGIN
    SELECT EXISTS (SELECT 1 FROM public.profiles WHERE role = 'admin') INTO v_has_admin;
    IF v_has_admin THEN
        RETURN FALSE;
    END IF;
    UPDATE public.profiles
    SET role = 'admin', profile_type = 'creator', kyc_status = 'approved'
    WHERE auth_uid = auth.uid();
    RETURN FOUND;
END;
$$;

-- 3) Groups & Fan Pages
CREATE TABLE IF NOT EXISTS public.groups (
    id BIGSERIAL PRIMARY KEY,
    creator_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    slug TEXT,
    description TEXT,
    avatar TEXT,
    cover_photo TEXT,
    privacy TEXT NOT NULL DEFAULT 'public',
    member_count INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.group_members (
    group_id BIGINT NOT NULL REFERENCES public.groups(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'member',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (group_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.fan_pages (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL,
    bio TEXT,
    description TEXT,
    avatar TEXT,
    cover_photo TEXT,
    category_name TEXT DEFAULT 'Creator',
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    followers_count INT NOT NULL DEFAULT 0,
    posts_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.fan_page_followers (
    page_id BIGINT NOT NULL REFERENCES public.fan_pages(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    PRIMARY KEY (page_id, user_id)
);

-- 4) Posts, Media, Reactions, Comments, Hashtags
CREATE TABLE IF NOT EXISTS public.hashtags (
    tag TEXT PRIMARY KEY,
    posts_count INT NOT NULL DEFAULT 1,
    last_used_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.posts (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    group_id BIGINT REFERENCES public.groups(id) ON DELETE CASCADE,
    fan_page_id BIGINT REFERENCES public.fan_pages(id) ON DELETE CASCADE,
    shared_post_id BIGINT REFERENCES public.posts(id) ON DELETE SET NULL,
    content TEXT,
    post_type TEXT NOT NULL DEFAULT 'text',
    privacy TEXT NOT NULL DEFAULT 'public' CHECK (privacy IN ('public', 'friends', 'only_me')),
    bg_color TEXT,
    feeling_action TEXT,
    feeling_value TEXT,
    location TEXT,
    country TEXT DEFAULT 'all',
    hashtags TEXT[] NOT NULL DEFAULT '{}',
    tagged_user_ids BIGINT[] NOT NULL DEFAULT '{}',
    link_url TEXT,
    link_title TEXT,
    link_description TEXT,
    link_image TEXT,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    views_count INT NOT NULL DEFAULT 0,
    likes_count INT NOT NULL DEFAULT 0,
    comments_count INT NOT NULL DEFAULT 0,
    shares_count INT NOT NULL DEFAULT 0,
    reaction_summary JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_posts_created_at ON public.posts(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_posts_hashtags ON public.posts USING GIN(hashtags);
CREATE INDEX IF NOT EXISTS idx_posts_user_id ON public.posts(user_id);

CREATE TABLE IF NOT EXISTS public.post_media (
    id BIGSERIAL PRIMARY KEY,
    post_id BIGINT NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    media_url TEXT NOT NULL,
    media_type TEXT NOT NULL DEFAULT 'image',
    file_name TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.post_reactions (
    id BIGSERIAL PRIMARY KEY,
    post_id BIGINT NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reaction_type TEXT NOT NULL CHECK (reaction_type IN ('like', 'love', 'care', 'haha', 'wow', 'sad', 'angry')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (post_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.comments (
    id BIGSERIAL PRIMARY KEY,
    post_id BIGINT NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    parent_id BIGINT REFERENCES public.comments(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    likes_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.comment_reactions (
    id BIGSERIAL PRIMARY KEY,
    comment_id BIGINT NOT NULL REFERENCES public.comments(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reaction_type TEXT NOT NULL DEFAULT 'like',
    UNIQUE (comment_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.saved_posts (
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    post_id BIGINT NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (user_id, post_id)
);

CREATE TABLE IF NOT EXISTS public.hidden_posts (
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    post_id BIGINT NOT NULL REFERENCES public.posts(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, post_id)
);

CREATE TABLE IF NOT EXISTS public.reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    post_id BIGINT REFERENCES public.posts(id) ON DELETE CASCADE,
    target_user_id BIGINT REFERENCES public.profiles(id) ON DELETE SET NULL,
    reason TEXT NOT NULL,
    details TEXT,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'resolved', 'dismissed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 5) Stories
CREATE TABLE IF NOT EXISTS public.stories (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL DEFAULT 'text',
    media_url TEXT,
    content TEXT,
    bg_color TEXT,
    privacy TEXT NOT NULL DEFAULT 'public',
    views_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL DEFAULT (NOW() + INTERVAL '24 hours')
);

CREATE TABLE IF NOT EXISTS public.story_views (
    story_id BIGINT NOT NULL REFERENCES public.stories(id) ON DELETE CASCADE,
    viewer_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reaction TEXT,
    PRIMARY KEY (story_id, viewer_id)
);

-- 6) Friendships & Notifications
CREATE TABLE IF NOT EXISTS public.friendships (
    id BIGSERIAL PRIMARY KEY,
    sender_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    receiver_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (sender_id, receiver_id)
);

CREATE TABLE IF NOT EXISTS public.notifications (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    actor_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL,
    message TEXT NOT NULL,
    post_id BIGINT,
    group_id BIGINT,
    is_unread BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 7) Chat & Audio/Video Calls & Live Streams
CREATE TABLE IF NOT EXISTS public.conversations (
    id BIGSERIAL PRIMARY KEY,
    user_one_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    user_two_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'inbox',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_one_id, user_two_id)
);

CREATE TABLE IF NOT EXISTS public.messages (
    id BIGSERIAL PRIMARY KEY,
    conversation_id BIGINT NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    body TEXT,
    attachment_url TEXT,
    attachment_type TEXT,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.live_streams (
    id BIGSERIAL PRIMARY KEY,
    uuid TEXT UNIQUE NOT NULL,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    channel_name TEXT NOT NULL,
    title TEXT NOT NULL,
    description TEXT,
    category TEXT NOT NULL DEFAULT 'general',
    thumbnail_url TEXT DEFAULT '',
    status TEXT NOT NULL DEFAULT 'live' CHECK (status IN ('live', 'ended')),
    is_paid BOOLEAN NOT NULL DEFAULT FALSE,
    entry_fee NUMERIC(10,2) NOT NULL DEFAULT 0,
    viewer_count INT NOT NULL DEFAULT 1,
    peak_viewer_count INT NOT NULL DEFAULT 1,
    total_reactions_count INT NOT NULL DEFAULT 0,
    total_earnings NUMERIC(12,2) NOT NULL DEFAULT 0,
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.live_stream_comments (
    id BIGSERIAL PRIMARY KEY,
    stream_uuid TEXT NOT NULL REFERENCES public.live_streams(uuid) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    is_gift BOOLEAN NOT NULL DEFAULT FALSE,
    gift_amount NUMERIC(10,2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.calls (
    id BIGSERIAL PRIMARY KEY,
    caller_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    callee_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    channel_name TEXT NOT NULL,
    call_type TEXT NOT NULL DEFAULT 'audio' CHECK (call_type IN ('audio', 'video')),
    status TEXT NOT NULL DEFAULT 'ringing' CHECK (status IN ('ringing', 'accepted', 'rejected', 'ended', 'missed')),
    duration_seconds INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ended_at TIMESTAMPTZ
);

-- 8) Marketplace, Wallet, Badges, Campaigns, Blogs, Events, Forum, Threads, Support, Pages
CREATE TABLE IF NOT EXISTS public.marketplace_categories (
    id BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL
);

INSERT INTO public.marketplace_categories (name, slug) VALUES
    ('إلكترونيات', 'electronics'),
    ('أزياء وجمال', 'fashion'),
    ('سيارات', 'vehicles'),
    ('عقارات', 'real-estate'),
    ('خدمات رقمية', 'digital-services')
ON CONFLICT (slug) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.marketplace_products (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    category_id BIGINT REFERENCES public.marketplace_categories(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    slug TEXT,
    description TEXT,
    price NUMERIC(12,2) NOT NULL DEFAULT 0,
    currency TEXT NOT NULL DEFAULT '$',
    location TEXT,
    condition TEXT NOT NULL DEFAULT 'new',
    status TEXT NOT NULL DEFAULT 'available',
    primary_image_url TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.campaigns (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    niche TEXT DEFAULT 'Tech',
    type TEXT NOT NULL DEFAULT 'campaign',
    budget_from NUMERIC(12,2),
    budget_to NUMERIC(12,2),
    platforms TEXT[] NOT NULL DEFAULT '{}',
    status TEXT NOT NULL DEFAULT 'active',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.wallet_logs (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL CHECK (type IN ('credit', 'debit')),
    amount NUMERIC(12,2) NOT NULL,
    action TEXT NOT NULL,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.badges (
    id BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT,
    icon_url TEXT DEFAULT '',
    price NUMERIC(10,2) NOT NULL DEFAULT 0,
    extra_storage_mb INT NOT NULL DEFAULT 100
);

INSERT INTO public.badges (name, description, price, extra_storage_mb)
SELECT 'شارة المبدع الذهبية', 'تمنحك تميزاً فورياً بجانب اسمك في المنشورات', 9.99, 500
WHERE NOT EXISTS (SELECT 1 FROM public.badges);

CREATE TABLE IF NOT EXISTS public.user_badges (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    badge_id BIGINT NOT NULL REFERENCES public.badges(id) ON DELETE CASCADE,
    is_equipped BOOLEAN NOT NULL DEFAULT FALSE,
    UNIQUE (user_id, badge_id)
);

CREATE TABLE IF NOT EXISTS public.blogs (
    id BIGSERIAL PRIMARY KEY,
    author_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL,
    excerpt TEXT,
    content TEXT NOT NULL,
    category TEXT DEFAULT 'General',
    featured_image TEXT,
    views_count INT NOT NULL DEFAULT 0,
    reading_time INT NOT NULL DEFAULT 2,
    status TEXT NOT NULL DEFAULT 'published',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.custom_pages (
    id BIGSERIAL PRIMARY KEY,
    title TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL,
    content TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.events (
    id BIGSERIAL PRIMARY KEY,
    host_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    description TEXT,
    type TEXT NOT NULL DEFAULT 'online',
    category TEXT DEFAULT 'Community',
    start_date_formatted TEXT,
    start_time_formatted TEXT,
    location TEXT,
    link TEXT,
    cover_image TEXT,
    going_count INT NOT NULL DEFAULT 0,
    interested_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.event_attendees (
    event_id BIGINT NOT NULL REFERENCES public.events(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL CHECK (status IN ('going', 'interested')),
    PRIMARY KEY (event_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.forum_categories (
    id BIGSERIAL PRIMARY KEY,
    name TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL,
    description TEXT
);

INSERT INTO public.forum_categories (name, slug, description) VALUES
    ('نقاشات عامة', 'general', 'تحدث في أي موضوع مع المجتمع'),
    ('صناعة المحتوى', 'creators', 'نصائح التصوير والمونتاج والنمو'),
    ('التقنية والتطوير', 'tech', 'أسئلة تقنية ومشاريع')
ON CONFLICT (slug) DO NOTHING;

CREATE TABLE IF NOT EXISTS public.forum_topics (
    id BIGSERIAL PRIMARY KEY,
    category_id BIGINT NOT NULL REFERENCES public.forum_categories(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    slug TEXT UNIQUE NOT NULL,
    content TEXT NOT NULL,
    is_pinned BOOLEAN NOT NULL DEFAULT FALSE,
    is_solved BOOLEAN NOT NULL DEFAULT FALSE,
    views_count INT NOT NULL DEFAULT 0,
    replies_count INT NOT NULL DEFAULT 0,
    likes_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.forum_replies (
    id BIGSERIAL PRIMARY KEY,
    topic_id BIGINT NOT NULL REFERENCES public.forum_topics(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    is_solution BOOLEAN NOT NULL DEFAULT FALSE,
    likes_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.threads (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    content TEXT NOT NULL,
    likes_count INT NOT NULL DEFAULT 0,
    replies_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS public.support_tickets (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    subject TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'General',
    priority TEXT NOT NULL DEFAULT 'normal',
    message TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'Open',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- ============================================================================
-- Triggers & Atomic RPCs (Hashtags, Reactions, Comments, Notifications, Gifts)
-- ============================================================================

CREATE OR REPLACE FUNCTION public.sync_post_hashtags()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    t TEXT;
BEGIN
    IF NEW.hashtags IS NOT NULL THEN
        FOREACH t IN ARRAY NEW.hashtags LOOP
            IF LENGTH(TRIM(t)) > 0 THEN
                INSERT INTO public.hashtags(tag, posts_count, last_used_at)
                VALUES (LOWER(TRIM(t)), 1, NOW())
                ON CONFLICT (tag) DO UPDATE
                SET posts_count = public.hashtags.posts_count + 1,
                    last_used_at = NOW();
            END IF;
        END LOOP;
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_post_hashtags ON public.posts;
CREATE TRIGGER trg_sync_post_hashtags
    AFTER INSERT ON public.posts
    FOR EACH ROW EXECUTE FUNCTION public.sync_post_hashtags();

-- Atomic Post Reaction Toggle + Breakdown Summary + Notification
CREATE OR REPLACE FUNCTION public.toggle_post_reaction(p_post_id BIGINT, p_reaction TEXT DEFAULT 'like')
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid BIGINT := public.current_profile_id();
    v_existing TEXT;
    v_new_reaction TEXT;
    v_total INT;
    v_summary JSONB;
    v_post_owner BIGINT;
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT reaction_type INTO v_existing
    FROM public.post_reactions
    WHERE post_id = p_post_id AND user_id = v_uid;

    IF v_existing = p_reaction THEN
        DELETE FROM public.post_reactions WHERE post_id = p_post_id AND user_id = v_uid;
        v_new_reaction := NULL;
    ELSIF v_existing IS NOT NULL THEN
        UPDATE public.post_reactions SET reaction_type = p_reaction WHERE post_id = p_post_id AND user_id = v_uid;
        v_new_reaction := p_reaction;
    ELSE
        INSERT INTO public.post_reactions(post_id, user_id, reaction_type) VALUES (p_post_id, v_uid, p_reaction);
        v_new_reaction := p_reaction;
    END IF;

    SELECT COUNT(*)::INT INTO v_total FROM public.post_reactions WHERE post_id = p_post_id;
    SELECT COALESCE(jsonb_object_agg(reaction_type, cnt), '{}'::jsonb)
    INTO v_summary
    FROM (
        SELECT reaction_type, COUNT(*)::INT AS cnt
        FROM public.post_reactions
        WHERE post_id = p_post_id
        GROUP BY reaction_type
    ) s;

    UPDATE public.posts
    SET likes_count = v_total, reaction_summary = v_summary
    WHERE id = p_post_id
    RETURNING user_id INTO v_post_owner;

    IF v_new_reaction IS NOT NULL AND v_post_owner IS NOT NULL AND v_post_owner <> v_uid THEN
        INSERT INTO public.notifications(user_id, actor_id, type, message, post_id)
        VALUES (v_post_owner, v_uid, 'reaction', 'تفاعل مع منشورك', p_post_id);
    END IF;

    RETURN jsonb_build_object(
        'user_reaction', v_new_reaction,
        'likes_count', v_total,
        'reaction_summary', v_summary
    );
END;
$$;

-- Comment Count Sync + Notification
CREATE OR REPLACE FUNCTION public.on_comment_change()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_post_id BIGINT := COALESCE(NEW.post_id, OLD.post_id);
    v_owner BIGINT;
BEGIN
    UPDATE public.posts
    SET comments_count = (SELECT COUNT(*) FROM public.comments WHERE post_id = v_post_id)
    WHERE id = v_post_id
    RETURNING user_id INTO v_owner;

    IF TG_OP = 'INSERT' AND v_owner IS NOT NULL AND v_owner <> NEW.user_id THEN
        INSERT INTO public.notifications(user_id, actor_id, type, message, post_id)
        VALUES (v_owner, NEW.user_id, 'comment', 'علّق على منشورك', v_post_id);
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_comment_change ON public.comments;
CREATE TRIGGER trg_comment_change
    AFTER INSERT OR DELETE ON public.comments
    FOR EACH ROW EXECUTE FUNCTION public.on_comment_change();

-- Increment post view safely
CREATE OR REPLACE FUNCTION public.increment_post_view(p_post_id BIGINT)
RETURNS VOID
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    UPDATE public.posts SET views_count = views_count + 1 WHERE id = p_post_id;
$$;

-- Live Gift Atomic Wallet Transfer
CREATE OR REPLACE FUNCTION public.send_live_gift(p_stream_uuid TEXT, p_amount NUMERIC, p_label TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_uid BIGINT := public.current_profile_id();
    v_balance NUMERIC(12,2);
    v_host BIGINT;
BEGIN
    IF v_uid IS NULL THEN RAISE EXCEPTION 'Not authenticated'; END IF;
    IF p_amount <= 0 THEN RAISE EXCEPTION 'Invalid amount'; END IF;

    SELECT wallet_balance INTO v_balance FROM public.profiles WHERE id = v_uid FOR UPDATE;
    IF v_balance < p_amount THEN
        RETURN jsonb_build_object('ok', false, 'message', 'رصيد المحفظة غير كافٍ');
    END IF;

    SELECT user_id INTO v_host FROM public.live_streams WHERE uuid = p_stream_uuid;
    IF v_host IS NULL THEN
        RETURN jsonb_build_object('ok', false, 'message', 'البث غير موجود');
    END IF;

    UPDATE public.profiles SET wallet_balance = wallet_balance - p_amount WHERE id = v_uid;
    UPDATE public.profiles SET wallet_balance = wallet_balance + p_amount WHERE id = v_host;
    UPDATE public.live_streams SET total_earnings = total_earnings + p_amount WHERE uuid = p_stream_uuid;

    INSERT INTO public.wallet_logs(user_id, type, amount, action, description)
    VALUES
        (v_uid, 'debit', p_amount, 'live_gift', 'إرسال هدية: ' || p_label),
        (v_host, 'credit', p_amount, 'live_gift', 'استلام هدية في البث: ' || p_label);

    INSERT INTO public.live_stream_comments(stream_uuid, user_id, content, is_gift, gift_amount)
    VALUES (p_stream_uuid, v_uid, 'أرسل هدية ' || p_label, TRUE, p_amount);

    RETURN jsonb_build_object('ok', true, 'new_balance', v_balance - p_amount);
END;
$$;

-- Admin Wallet Adjustment RPC
CREATE OR REPLACE FUNCTION public.admin_adjust_wallet(p_user_id BIGINT, p_delta NUMERIC, p_note TEXT)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NOT public.is_admin() THEN
        RAISE EXCEPTION 'Forbidden: admin only';
    END IF;
    UPDATE public.profiles SET wallet_balance = GREATEST(0, wallet_balance + p_delta) WHERE id = p_user_id;
    INSERT INTO public.wallet_logs(user_id, type, amount, action, description)
    VALUES (p_user_id, CASE WHEN p_delta >= 0 THEN 'credit' ELSE 'debit' END, ABS(p_delta), 'admin_adjustment', COALESCE(p_note, 'تعديل من الإدارة'));
    RETURN TRUE;
END;
$$;

-- ============================================================================
-- Storage Bucket (media)
-- ============================================================================
INSERT INTO storage.buckets (id, name, public)
VALUES ('media', 'media', TRUE)
ON CONFLICT (id) DO NOTHING;

DROP POLICY IF EXISTS "Public read media" ON storage.objects;
CREATE POLICY "Public read media" ON storage.objects FOR SELECT USING (bucket_id = 'media');

DROP POLICY IF EXISTS "Auth upload media" ON storage.objects;
CREATE POLICY "Auth upload media" ON storage.objects FOR INSERT
TO authenticated WITH CHECK (bucket_id = 'media');

DROP POLICY IF EXISTS "Owner delete media" ON storage.objects;
CREATE POLICY "Owner delete media" ON storage.objects FOR DELETE
TO authenticated USING (bucket_id = 'media' AND (owner = auth.uid() OR public.is_admin()));

-- ============================================================================
-- Row Level Security (RLS)
-- ============================================================================
ALTER TABLE public.app_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_media ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.post_reactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.saved_posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.hidden_posts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.hashtags ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friendships ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.groups ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.group_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fan_pages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fan_page_followers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_streams ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.live_stream_comments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.calls ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.marketplace_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.marketplace_products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.campaigns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.wallet_logs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.badges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_badges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blogs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.custom_pages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.event_attendees ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.forum_categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.forum_topics ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.forum_replies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.threads ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.support_tickets ENABLE ROW LEVEL SECURITY;

-- app_settings
DROP POLICY IF EXISTS "Read app_settings" ON public.app_settings;
CREATE POLICY "Read app_settings" ON public.app_settings FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Admin write app_settings" ON public.app_settings;
CREATE POLICY "Admin write app_settings" ON public.app_settings FOR ALL USING (public.is_admin()) WITH CHECK (public.is_admin());

-- profiles
DROP POLICY IF EXISTS "Read profiles" ON public.profiles;
CREATE POLICY "Read profiles" ON public.profiles FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Update own profile or admin" ON public.profiles;
CREATE POLICY "Update own profile or admin" ON public.profiles FOR UPDATE
USING (auth_uid = auth.uid() OR public.is_admin())
WITH CHECK (auth_uid = auth.uid() OR public.is_admin());

-- posts & post_media
DROP POLICY IF EXISTS "Read posts" ON public.posts;
CREATE POLICY "Read posts" ON public.posts FOR SELECT
USING (privacy = 'public' OR user_id = public.current_profile_id() OR public.is_admin());
DROP POLICY IF EXISTS "Insert own posts" ON public.posts;
CREATE POLICY "Insert own posts" ON public.posts FOR INSERT
WITH CHECK (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Update own or admin posts" ON public.posts;
CREATE POLICY "Update own or admin posts" ON public.posts FOR UPDATE
USING (user_id = public.current_profile_id() OR public.is_admin());
DROP POLICY IF EXISTS "Delete own or admin posts" ON public.posts;
CREATE POLICY "Delete own or admin posts" ON public.posts FOR DELETE
USING (user_id = public.current_profile_id() OR public.is_admin());

DROP POLICY IF EXISTS "Read post_media" ON public.post_media;
CREATE POLICY "Read post_media" ON public.post_media FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Insert post_media" ON public.post_media;
CREATE POLICY "Insert post_media" ON public.post_media FOR INSERT
WITH CHECK (EXISTS (SELECT 1 FROM public.posts p WHERE p.id = post_id AND p.user_id = public.current_profile_id()));

-- reactions, comments, hashtags, stories, saved, hidden, reports
DROP POLICY IF EXISTS "Read reactions" ON public.post_reactions;
CREATE POLICY "Read reactions" ON public.post_reactions FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own reactions" ON public.post_reactions;
CREATE POLICY "Manage own reactions" ON public.post_reactions FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read comments" ON public.comments;
CREATE POLICY "Read comments" ON public.comments FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Insert own comments" ON public.comments;
CREATE POLICY "Insert own comments" ON public.comments FOR INSERT WITH CHECK (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Delete own or admin comments" ON public.comments;
CREATE POLICY "Delete own or admin comments" ON public.comments FOR DELETE USING (user_id = public.current_profile_id() OR public.is_admin());

DROP POLICY IF EXISTS "Read hashtags" ON public.hashtags;
CREATE POLICY "Read hashtags" ON public.hashtags FOR SELECT USING (TRUE);

DROP POLICY IF EXISTS "Read stories" ON public.stories;
CREATE POLICY "Read stories" ON public.stories FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Insert own stories" ON public.stories;
CREATE POLICY "Insert own stories" ON public.stories FOR INSERT WITH CHECK (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Delete own or admin stories" ON public.stories;
CREATE POLICY "Delete own or admin stories" ON public.stories FOR DELETE USING (user_id = public.current_profile_id() OR public.is_admin());

DROP POLICY IF EXISTS "Manage own saved_posts" ON public.saved_posts;
CREATE POLICY "Manage own saved_posts" ON public.saved_posts FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Manage own hidden_posts" ON public.hidden_posts;
CREATE POLICY "Manage own hidden_posts" ON public.hidden_posts FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Create report" ON public.reports;
CREATE POLICY "Create report" ON public.reports FOR INSERT WITH CHECK (reporter_id = public.current_profile_id());
DROP POLICY IF EXISTS "Admin read/update reports" ON public.reports;
CREATE POLICY "Admin read/update reports" ON public.reports FOR ALL USING (public.is_admin() OR reporter_id = public.current_profile_id());

-- friendships & notifications
DROP POLICY IF EXISTS "Read own friendships" ON public.friendships;
CREATE POLICY "Read own friendships" ON public.friendships FOR SELECT
USING (sender_id = public.current_profile_id() OR receiver_id = public.current_profile_id() OR status = 'accepted');
DROP POLICY IF EXISTS "Manage own friendships" ON public.friendships;
CREATE POLICY "Manage own friendships" ON public.friendships FOR ALL
USING (sender_id = public.current_profile_id() OR receiver_id = public.current_profile_id())
WITH CHECK (sender_id = public.current_profile_id() OR receiver_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read own notifications" ON public.notifications;
CREATE POLICY "Read own notifications" ON public.notifications FOR SELECT USING (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Update own notifications" ON public.notifications;
CREATE POLICY "Update own notifications" ON public.notifications FOR UPDATE USING (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Insert notifications" ON public.notifications;
CREATE POLICY "Insert notifications" ON public.notifications FOR INSERT WITH CHECK (actor_id = public.current_profile_id());

-- groups, pages
DROP POLICY IF EXISTS "Read groups" ON public.groups;
CREATE POLICY "Read groups" ON public.groups FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Create groups" ON public.groups;
CREATE POLICY "Create groups" ON public.groups FOR INSERT WITH CHECK (creator_id = public.current_profile_id());
DROP POLICY IF EXISTS "Read group_members" ON public.group_members;
CREATE POLICY "Read group_members" ON public.group_members FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own group_members" ON public.group_members;
CREATE POLICY "Manage own group_members" ON public.group_members FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read fan_pages" ON public.fan_pages;
CREATE POLICY "Read fan_pages" ON public.fan_pages FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Create fan_pages" ON public.fan_pages;
CREATE POLICY "Create fan_pages" ON public.fan_pages FOR INSERT WITH CHECK (owner_id = public.current_profile_id());
DROP POLICY IF EXISTS "Read fan_page_followers" ON public.fan_page_followers;
CREATE POLICY "Read fan_page_followers" ON public.fan_page_followers FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own fan_page_followers" ON public.fan_page_followers;
CREATE POLICY "Manage own fan_page_followers" ON public.fan_page_followers FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

-- conversations, messages, calls, live_streams
DROP POLICY IF EXISTS "Participant conversations" ON public.conversations;
CREATE POLICY "Participant conversations" ON public.conversations FOR ALL
USING (user_one_id = public.current_profile_id() OR user_two_id = public.current_profile_id())
WITH CHECK (user_one_id = public.current_profile_id() OR user_two_id = public.current_profile_id());

DROP POLICY IF EXISTS "Participant messages" ON public.messages;
CREATE POLICY "Participant messages" ON public.messages FOR ALL
USING (EXISTS (SELECT 1 FROM public.conversations c WHERE c.id = conversation_id AND (c.user_one_id = public.current_profile_id() OR c.user_two_id = public.current_profile_id())))
WITH CHECK (sender_id = public.current_profile_id());

DROP POLICY IF EXISTS "Participant calls" ON public.calls;
CREATE POLICY "Participant calls" ON public.calls FOR ALL
USING (caller_id = public.current_profile_id() OR callee_id = public.current_profile_id())
WITH CHECK (caller_id = public.current_profile_id() OR callee_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read live_streams" ON public.live_streams;
CREATE POLICY "Read live_streams" ON public.live_streams FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own live_streams" ON public.live_streams;
CREATE POLICY "Manage own live_streams" ON public.live_streams FOR ALL
USING (user_id = public.current_profile_id() OR public.is_admin())
WITH CHECK (user_id = public.current_profile_id() OR public.is_admin());

DROP POLICY IF EXISTS "Read live_comments" ON public.live_stream_comments;
CREATE POLICY "Read live_comments" ON public.live_stream_comments FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Insert live_comments" ON public.live_stream_comments;
CREATE POLICY "Insert live_comments" ON public.live_stream_comments FOR INSERT WITH CHECK (user_id = public.current_profile_id());

-- marketplace, campaigns, wallet, badges, blogs, pages, events, forum, threads, support
DROP POLICY IF EXISTS "Read marketplace_categories" ON public.marketplace_categories;
CREATE POLICY "Read marketplace_categories" ON public.marketplace_categories FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Read marketplace_products" ON public.marketplace_products;
CREATE POLICY "Read marketplace_products" ON public.marketplace_products FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own products" ON public.marketplace_products;
CREATE POLICY "Manage own products" ON public.marketplace_products FOR ALL
USING (user_id = public.current_profile_id() OR public.is_admin()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read campaigns" ON public.campaigns;
CREATE POLICY "Read campaigns" ON public.campaigns FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage own campaigns" ON public.campaigns;
CREATE POLICY "Manage own campaigns" ON public.campaigns FOR ALL
USING (user_id = public.current_profile_id() OR public.is_admin()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read own wallet_logs" ON public.wallet_logs;
CREATE POLICY "Read own wallet_logs" ON public.wallet_logs FOR SELECT USING (user_id = public.current_profile_id() OR public.is_admin());

DROP POLICY IF EXISTS "Read badges" ON public.badges;
CREATE POLICY "Read badges" ON public.badges FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Admin write badges" ON public.badges;
CREATE POLICY "Admin write badges" ON public.badges FOR ALL USING (public.is_admin());

DROP POLICY IF EXISTS "Manage own user_badges" ON public.user_badges;
CREATE POLICY "Manage own user_badges" ON public.user_badges FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read blogs" ON public.blogs;
CREATE POLICY "Read blogs" ON public.blogs FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Admin manage blogs" ON public.blogs;
CREATE POLICY "Admin manage blogs" ON public.blogs FOR ALL USING (public.is_admin());

DROP POLICY IF EXISTS "Read custom_pages" ON public.custom_pages;
CREATE POLICY "Read custom_pages" ON public.custom_pages FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Admin manage custom_pages" ON public.custom_pages;
CREATE POLICY "Admin manage custom_pages" ON public.custom_pages FOR ALL USING (public.is_admin());

DROP POLICY IF EXISTS "Read events" ON public.events;
CREATE POLICY "Read events" ON public.events FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Manage events" ON public.events;
CREATE POLICY "Manage events" ON public.events FOR ALL
USING (host_id = public.current_profile_id() OR public.is_admin()) WITH CHECK (host_id = public.current_profile_id());
DROP POLICY IF EXISTS "Manage own event_attendees" ON public.event_attendees;
CREATE POLICY "Manage own event_attendees" ON public.event_attendees FOR ALL
USING (user_id = public.current_profile_id()) WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read forum_categories" ON public.forum_categories;
CREATE POLICY "Read forum_categories" ON public.forum_categories FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Read forum_topics" ON public.forum_topics;
CREATE POLICY "Read forum_topics" ON public.forum_topics FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Create forum_topics" ON public.forum_topics;
CREATE POLICY "Create forum_topics" ON public.forum_topics FOR INSERT WITH CHECK (user_id = public.current_profile_id());
DROP POLICY IF EXISTS "Read forum_replies" ON public.forum_replies;
CREATE POLICY "Read forum_replies" ON public.forum_replies FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Create forum_replies" ON public.forum_replies;
CREATE POLICY "Create forum_replies" ON public.forum_replies FOR INSERT WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Read threads" ON public.threads;
CREATE POLICY "Read threads" ON public.threads FOR SELECT USING (TRUE);
DROP POLICY IF EXISTS "Create threads" ON public.threads;
CREATE POLICY "Create threads" ON public.threads FOR INSERT WITH CHECK (user_id = public.current_profile_id());

DROP POLICY IF EXISTS "Manage own or admin tickets" ON public.support_tickets;
CREATE POLICY "Manage own or admin tickets" ON public.support_tickets FOR ALL
USING (user_id = public.current_profile_id() OR public.is_admin())
WITH CHECK (user_id = public.current_profile_id() OR public.is_admin());
