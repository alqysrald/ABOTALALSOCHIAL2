package com.influx.app.data.repository

import android.content.Context
import android.net.Uri
import com.influx.app.config.AppConfig
import com.influx.app.data.models.*
import com.influx.app.data.network.SupabaseClient
import com.influx.app.data.prefs.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

sealed class RepoResult<out T> {
    data class Success<T>(val data: T, val message: String? = null) : RepoResult<T>()
    data class Error(val message: String, val statusCode: Int = -1) : RepoResult<Nothing>()
}

data class FeedPageResult(
    val posts: List<PostModel>,
    val items: List<FeedItem>,
    val stories: List<StoryGroup>,
    val liveStreams: List<LiveStreamModel>,
    val hasMore: Boolean,
    val currentPage: Int
)

class InfluxRepository(
    val supabase: SupabaseClient,
    val prefs: AppPreferences
) {

    companion object {
        private val HASHTAG_REGEX = Regex("#([\\p{L}\\p{N}_]{2,64})")
        private val URL_REGEX = Regex("https?://[\\w\\-._~:/?#\\[\\]@!$&'()*+,;=%]+", RegexOption.IGNORE_CASE)

        fun extractHashtags(text: String?): List<String> {
            if (text.isNullOrBlank()) return emptyList()
            return HASHTAG_REGEX.findAll(text)
                .map { it.groupValues[1].trim().lowercase() }
                .filter { it.isNotBlank() }
                .distinct()
                .toList()
        }

        fun extractFirstUrl(text: String?): String? {
            if (text.isNullOrBlank()) return null
            return URL_REGEX.find(text)?.value
        }
    }

    private suspend fun ensureProfileId(): Int {
        if (supabase.currentProfileId > 0) return supabase.currentProfileId
        val cachedId = prefs.getProfileId()
        if (cachedId > 0) {
            supabase.currentProfileId = cachedId
            return cachedId
        }
        val uid = supabase.authUid ?: prefs.getAuthUid()
        if (!uid.isNullOrBlank()) {
            val res = supabase.select("profiles", listOf("auth_uid" to "eq.$uid", "limit" to "1"))
            val row = res.jsonArray?.optJSONObject(0)
            if (row != null) {
                val id = row.optIntSafe("id")
                if (id > 0) {
                    supabase.currentProfileId = id
                    prefs.setProfileId(id)
                    prefs.setCachedUserJson(row.toString())
                    return id
                }
            }
        }
        return 0
    }

    // ---- App Config & Features ----

    suspend fun getAppConfig(): Pair<String, AppControlModel?> {
        val res = supabase.select("app_settings", listOf("id" to "eq.1", "limit" to "1"))
        val row = res.jsonArray?.optJSONObject(0) ?: return "$" to null
        val currency = row.optStr("currency_symbol") ?: "$"
        prefs.setCurrencySymbol(currency)
        return currency to AppControlModel.fromJson(row)
    }

    suspend fun getFeatures(): FeatureFlags {
        val res = supabase.select("app_settings", listOf("id" to "eq.1", "select" to "feature_flags", "limit" to "1"))
        val row = res.jsonArray?.optJSONObject(0) ?: return FeatureFlags()
        val flagsObj = row.optJSONObject("feature_flags") ?: return FeatureFlags()
        return FeatureFlags.fromJson(flagsObj)
    }

    suspend fun getCountries(): List<CountryItem> = listOf(
        CountryItem("all", "كل الدول", "🌍"),
        CountryItem("SA", "السعودية", "🇸🇦"),
        CountryItem("AE", "الإمارات", "🇦🇪"),
        CountryItem("KW", "الكويت", "🇰🇼"),
        CountryItem("QA", "قطر", "🇶🇦"),
        CountryItem("BH", "البحرين", "🇧🇭"),
        CountryItem("OM", "عُمان", "🇴🇲"),
        CountryItem("EG", "مصر", "🇪🇬"),
        CountryItem("JO", "الأردن", "🇯🇴"),
        CountryItem("IQ", "العراق", "🇮🇶"),
        CountryItem("YE", "اليمن", "🇾🇪"),
        CountryItem("MA", "المغرب", "🇲🇦")
    )

    suspend fun getNewsTicker(): NewsTickerState {
        val res = supabase.select(
            "app_settings",
            listOf("id" to "eq.1", "select" to "news_ticker_enabled,news_ticker_text,news_ticker_link", "limit" to "1")
        )
        val row = res.jsonArray?.optJSONObject(0) ?: return NewsTickerState()
        val blogsRes = supabase.select("blogs", listOf("select" to "title,slug", "order" to "created_at.desc", "limit" to "5"))
        val blogItems = mutableListOf<Pair<String, String>>()
        blogsRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let {
                    val t = it.optStr("title") ?: ""
                    val s = it.optStr("slug") ?: ""
                    if (t.isNotBlank()) blogItems.add(t to s)
                }
            }
        }
        return NewsTickerState(
            enabled = row.optBool("news_ticker_enabled", true),
            type = if (blogItems.isNotEmpty() && (row.optStr("news_ticker_text").isNullOrBlank())) "blogs" else "custom",
            text = row.optStr("news_ticker_text") ?: "مرحباً بكم في منصة ABOTALAL",
            link = row.optStr("news_ticker_link") ?: "",
            blogItems = blogItems
        )
    }

    suspend fun getCustomPages(): List<CustomPageItem> {
        val res = supabase.select("custom_pages", listOf("order" to "id.asc"))
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<CustomPageItem>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(CustomPageItem.fromJson(it)) }
        return out
    }

    suspend fun getCustomPageDetail(slug: String): CustomPageItem? {
        val res = supabase.select("custom_pages", listOf("slug" to "eq.$slug", "limit" to "1"))
        val row = res.jsonArray?.optJSONObject(0) ?: return null
        return CustomPageItem.fromJson(row)
    }

    // ---- Auth (Supabase GoTrue + Profiles) ----

    suspend fun fetchCurrentUser(): UserModel? {
        val uid = supabase.authUid ?: prefs.getAuthUid() ?: return null
        val res = supabase.select("profiles", listOf("auth_uid" to "eq.$uid", "limit" to "1"))
        val row = res.jsonArray?.optJSONObject(0) ?: return null
        val rawUser = UserModel.fromJson(row)
        val cachedInterests = if (rawUser.interests.isEmpty()) prefs.getUserInterests(rawUser.id) else rawUser.interests
        val user = if (rawUser.interests.isEmpty() && cachedInterests.isNotEmpty()) rawUser.copy(interests = cachedInterests) else rawUser
        if (user.id > 0) {
            supabase.currentProfileId = user.id
            prefs.setProfileId(user.id)
            if (rawUser.interests.isNotEmpty()) prefs.setUserInterests(user.id, rawUser.interests)
            prefs.setCachedUserJson(row.toString())
            // Keep online flag fresh silently
            runCatching {
                supabase.update(
                    "profiles",
                    listOf("id" to "eq.${user.id}"),
                    JSONObject().put("is_online", true).put("last_seen_at", Instant.now().toString())
                )
            }
            return user
        }
        return null
    }

    suspend fun login(login: String, password: String): RepoResult<UserModel> {
        val rawInput = login.trim()
        // Support logging in by email OR username
        val resolvedEmail = if (rawInput.contains("@")) {
            rawInput
        } else {
            val cleanUsername = rawInput.removePrefix("@").lowercase()
            val lookup = supabase.select(
                "profiles",
                listOf("username" to "eq.$cleanUsername", "select" to "email", "limit" to "1")
            )
            val found = lookup.jsonArray?.optJSONObject(0)?.optStr("email")
            if (found.isNullOrBlank()) {
                return RepoResult.Error("لم يتم العثور على حساب باسم المستخدم @$cleanUsername")
            }
            found
        }

        val authRes = supabase.authSignIn(resolvedEmail, password)
        val authObj = authRes.jsonObject
        if (!authRes.isSuccess || authObj == null) {
            return RepoResult.Error(authRes.errorMessage ?: "فشل تسجيل الدخول", authRes.statusCode)
        }

        val accessToken = authObj.optStr("access_token")
        val refreshToken = authObj.optStr("refresh_token")
        val uid = authObj.optJSONObject("user")?.optStr("id")
        if (accessToken.isNullOrBlank() || uid.isNullOrBlank()) {
            return RepoResult.Error("استجابة غير صالحة من خادم المصادقة")
        }

        supabase.accessToken = accessToken
        supabase.refreshToken = refreshToken
        supabase.authUid = uid
        prefs.setSessionTokens(accessToken, refreshToken, uid)

        val profile = fetchCurrentUser()
            ?: createFallbackProfile(uid, resolvedEmail, resolvedEmail.substringBefore("@"), resolvedEmail.substringBefore("@"))
            ?: return RepoResult.Error("تعذر تحميل ملف المستخدم. تأكد من تنفيذ ملف supabase_schema.sql")

        if (profile.isBanned) {
            logout()
            return RepoResult.Error("تم حظر هذا الحساب من قِبل الإدارة")
        }

        return RepoResult.Success(profile)
    }

    suspend fun register(
        name: String,
        username: String,
        email: String,
        password: String,
        confirmPassword: String
    ): RepoResult<Pair<UserModel?, String?>> {
        val cleanName = name.trim()
        val cleanUsername = username.trim().removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "_")
        val cleanEmail = email.trim()

        val metadata = JSONObject()
            .put("name", cleanName)
            .put("username", cleanUsername)

        val authRes = supabase.authSignUp(cleanEmail, password, metadata)
        val authObj = authRes.jsonObject
        if (!authRes.isSuccess || authObj == null) {
            return RepoResult.Error(authRes.errorMessage ?: "فشل إنشاء الحساب", authRes.statusCode)
        }

        val accessToken = authObj.optStr("access_token")
        val refreshToken = authObj.optStr("refresh_token")
        val uid = authObj.optJSONObject("user")?.optStr("id")

        if (!accessToken.isNullOrBlank() && !uid.isNullOrBlank()) {
            supabase.accessToken = accessToken
            supabase.refreshToken = refreshToken
            supabase.authUid = uid
            prefs.setSessionTokens(accessToken, refreshToken, uid)

            val profile = fetchCurrentUser() ?: createFallbackProfile(uid, cleanEmail, cleanName, cleanUsername)
            return RepoResult.Success(profile to accessToken, "تم إنشاء الحساب بنجاح")
        }

        return RepoResult.Success(null to null, "تم إنشاء الحساب! يرجى تأكيد بريدك الإلكتروني ثم تسجيل الدخول.")
    }

    private suspend fun createFallbackProfile(uid: String, email: String, name: String, username: String): UserModel? {
        val existingCount = supabase.count("profiles")
        val isOwner = email.equals("abdualhamid100@gmail.com", ignoreCase = true) || existingCount == 0
        val body = JSONObject().apply {
            put("auth_uid", uid)
            put("name", name.ifBlank { email.substringBefore("@") })
            put("username", username.ifBlank { "user_${uid.take(6)}" })
            put("email", email)
            put("role", if (isOwner) "admin" else "user")
            put("profile_type", if (isOwner) "creator" else "user")
            put("kyc_status", if (isOwner) "approved" else "none")
        }
        val res = supabase.upsert("profiles", body, onConflict = "auth_uid")
        val row = res.jsonArray?.optJSONObject(0) ?: return null
        val user = UserModel.fromJson(row)
        supabase.currentProfileId = user.id
        prefs.setProfileId(user.id)
        prefs.setCachedUserJson(row.toString())
        return user
    }

    suspend fun forgotPassword(email: String): RepoResult<String> {
        val res = supabase.authRecover(email)
        return if (res.isSuccess) RepoResult.Success("تم إرسال رابط استعادة كلمة المرور إلى بريدك الإلكتروني")
        else RepoResult.Error(res.errorMessage ?: "تعذر إرسال رابط الاستعادة", res.statusCode)
    }

    suspend fun resendActivation(email: String): RepoResult<String> {
        val res = supabase.authResend(email)
        return if (res.isSuccess) RepoResult.Success("تم إعادة إرسال رسالة التأكيد")
        else RepoResult.Error(res.errorMessage ?: "فشل إرسال الرسالة", res.statusCode)
    }

    suspend fun logout() {
        val myId = supabase.currentProfileId
        if (myId > 0) {
            runCatching {
                supabase.update("profiles", listOf("id" to "eq.$myId"), JSONObject().put("is_online", false))
            }
        }
        supabase.authSignOut()
        supabase.accessToken = null
        supabase.refreshToken = null
        supabase.authUid = null
        supabase.currentProfileId = 0
        prefs.clearSession()
    }

    // ---- Feed & Hashtags & Stories & Watch ----

    suspend fun getFeed(
        page: Int = 1,
        country: String = "all",
        sortMode: com.influx.app.data.ranking.FeedSortMode = com.influx.app.data.ranking.FeedSortMode.TOP
    ): RepoResult<FeedPageResult> {
        val myId = ensureProfileId()
        val pageSize = 20
        val offset = (page - 1) * pageSize

        val params = mutableListOf(
            "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*),group:groups(id,name,slug),fan_page:fan_pages(id,name,slug)",
            "order" to "is_pinned.desc,created_at.desc",
            "limit" to pageSize.toString(),
            "offset" to offset.toString()
        )
        if (country != "all" && country.isNotBlank()) {
            params.add("country" to "eq.$country")
        }
        if (sortMode == com.influx.app.data.ranking.FeedSortMode.REELS) {
            params.add("post_type" to "in.(reel,video)")
        }

        val postsRes = supabase.select("posts", params)
        if (!postsRes.isSuccess) {
            return RepoResult.Error(postsRes.errorMessage ?: "تعذر تحميل المنشورات", postsRes.statusCode)
        }

        val rawPosts = parsePostList(postsRes.jsonArray)
        val hiddenIds = if (myId > 0) fetchHiddenPostIds(myId) else emptySet()
        val filtered = rawPosts.filterNot { it.id in hiddenIds }
        val hydrated = hydratePostsForUser(filtered, myId)
        val friendIds = if (myId > 0) fetchAcceptedFriendIds(myId) else emptySet()
        val rankedPosts = com.influx.app.data.ranking.FeedRanker.rankPosts(
            posts = hydrated,
            currentUserId = myId,
            currentCountry = country,
            friendIds = friendIds,
            mode = sortMode
        )

        var stories = emptyList<StoryGroup>()
        var lives = emptyList<LiveStreamModel>()
        var suggestedUsers = emptyList<UserModel>()
        var reels = emptyList<PostModel>()
        var ads = emptyList<AdModel>()

        if (page == 1) {
            stories = fetchActiveStories(myId)
            lives = getActiveLiveStreams()
            suggestedUsers = getFriendSuggestions().take(8)
            reels = getReelsFeed(limit = 10)
            ads = fetchFeedAds()
        } else {
            ads = fetchFeedAds()
        }

        val items = com.influx.app.data.ranking.FeedRanker.buildFeedStream(
            rankedPosts = rankedPosts,
            reels = reels,
            suggestedUsers = suggestedUsers,
            liveStreams = lives,
            ads = ads,
            page = page
        )
        val hasMore = rawPosts.size >= pageSize

        return RepoResult.Success(
            FeedPageResult(
                posts = rankedPosts,
                items = items,
                stories = stories,
                liveStreams = lives,
                hasMore = hasMore,
                currentPage = page
            )
        )
    }

    suspend fun getReelsFeed(page: Int = 1, limit: Int = 20): List<PostModel> {
        val myId = ensureProfileId()
        val offset = (page - 1) * limit
        val res = supabase.select(
            "posts",
            listOf(
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*),group:groups(id,name,slug),fan_page:fan_pages(id,name,slug)",
                "or" to "(post_type.eq.reel,post_type.eq.video)",
                "order" to "created_at.desc",
                "limit" to limit.toString(),
                "offset" to offset.toString()
            )
        )
        if (!res.isSuccess) return emptyList()
        val raw = parsePostList(res.jsonArray)
        // Prioritize explicit reels, then videos or YouTube Shorts
        val sorted = raw.sortedWith(
            compareByDescending<PostModel> { it.postType == "reel" }
                .thenByDescending { it.viewsCount + it.likesCount * 2 }
        )
        return hydratePostsForUser(sorted, myId)
    }

    private suspend fun fetchAcceptedFriendIds(myId: Int): Set<Int> {
        val res = supabase.select(
            "friendships",
            listOf(
                "status" to "eq.accepted",
                "or" to "(sender_id.eq.$myId,receiver_id.eq.$myId)",
                "select" to "sender_id,receiver_id"
            )
        )
        val arr = res.jsonArray ?: return emptySet()
        val out = mutableSetOf<Int>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val s = o.optIntSafe("sender_id")
            val r = o.optIntSafe("receiver_id")
            if (s > 0 && s != myId) out.add(s)
            if (r > 0 && r != myId) out.add(r)
        }
        return out
    }

    private suspend fun fetchFeedAds(): List<AdModel> {
        val res = supabase.select(
            "campaigns",
            listOf(
                "status" to "eq.active",
                "select" to "*,user:profiles!campaigns_user_id_fkey(id,name,avatar)",
                "order" to "created_at.desc",
                "limit" to "5"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<AdModel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val u = obj.optJSONObject("user")
            val directMedia = obj.optStr("media_url") ?: obj.optStr("image_url")
            out.add(
                AdModel(
                    id = obj.optIntSafe("id"),
                    title = obj.optStr("title") ?: "إعلان ممول",
                    description = obj.optStr("description"),
                    imageUrl = directMedia?.let { com.influx.app.utils.UrlUtils.getFullUrl(it) },
                    targetUrl = obj.optStr("target_url"),
                    advertiserName = obj.optStr("brand_name") ?: u?.optStr("name") ?: "إعلان ممول",
                    ctaText = obj.optStr("cta_text") ?: "اعرف المزيد",
                    placement = obj.optStr("placement") ?: "feed"
                )
            )
        }
        return out
    }

    fun extractMentions(text: String): List<String> {
        val regex = Regex("@([\\p{L}\\p{N}_.]{2,40})")
        return regex.findAll(text).map { it.groupValues[1].lowercase() }.distinct().toList()
    }

    suspend fun getPostsByHashtag(tag: String, page: Int = 1): RepoResult<Pair<List<PostModel>, Boolean>> {
        val cleanTag = tag.removePrefix("#").trim().lowercase()
        val myId = ensureProfileId()
        val pageSize = 20
        val offset = (page - 1) * pageSize
        val res = supabase.select(
            "posts",
            listOf(
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*),group:groups(id,name,slug),fan_page:fan_pages(id,name,slug)",
                "hashtags" to "cs.{\"$cleanTag\"}",
                "order" to "created_at.desc",
                "limit" to pageSize.toString(),
                "offset" to offset.toString()
            )
        )
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "تعذر تحميل الوسم")
        val posts = hydratePostsForUser(parsePostList(res.jsonArray), myId)
        return RepoResult.Success(posts to (posts.size >= pageSize))
    }

    suspend fun getTrendingHashtags(limit: Int = 15): List<HashtagItem> {
        val res = supabase.select(
            "hashtags",
            listOf("order" to "posts_count.desc,last_used_at.desc", "limit" to limit.toString())
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<HashtagItem>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(HashtagItem.fromJson(it)) }
        return out
    }

    private suspend fun fetchHiddenPostIds(myId: Int): Set<Int> {
        val res = supabase.select("hidden_posts", listOf("user_id" to "eq.$myId", "select" to "post_id"))
        val arr = res.jsonArray ?: return emptySet()
        val out = HashSet<Int>()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.optIntSafe("post_id")?.takeIf { it > 0 }?.let { out.add(it) }
        }
        return out
    }

    suspend fun hydratePostsForUser(posts: List<PostModel>, myId: Int): List<PostModel> {
        if (posts.isEmpty()) return emptyList()
        val idsCsv = posts.joinToString(",") { it.id.toString() }

        val reactionMap = mutableMapOf<Int, String>()
        val savedSet = mutableSetOf<Int>()

        if (myId > 0) {
            val reactRes = supabase.select(
                "post_reactions",
                listOf("user_id" to "eq.$myId", "post_id" to "in.($idsCsv)", "select" to "post_id,reaction_type")
            )
            reactRes.jsonArray?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val pid = obj.optIntSafe("post_id")
                    val rt = obj.optStr("reaction_type")
                    if (pid > 0 && rt != null) reactionMap[pid] = rt
                }
            }

            val savedRes = supabase.select(
                "saved_posts",
                listOf("user_id" to "eq.$myId", "post_id" to "in.($idsCsv)", "select" to "post_id")
            )
            savedRes.jsonArray?.let { arr ->
                for (i in 0 until arr.length()) {
                    val pid = arr.optJSONObject(i)?.optIntSafe("post_id") ?: 0
                    if (pid > 0) savedSet.add(pid)
                }
            }
        }

        // Hydrate shared posts if any
        val sharedIds = posts.mapNotNull { null as Int? }.toMutableSet()
        // Wait: shared_post_id isn't in PostModel directly, so we already fetched flat columns. If needed, check rawJson if stored or skip self join.
        return posts.map { post ->
            post.copy(
                userReaction = reactionMap[post.id] ?: post.userReaction,
                isSaved = (post.id in savedSet) || post.isSaved
            )
        }
    }

    private fun parsePostList(arr: JSONArray?): List<PostModel> {
        if (arr == null) return emptyList()
        val out = mutableListOf<PostModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(PostModel.fromJson(it)) }
        return out
    }

    private suspend fun fetchActiveStories(myId: Int): List<StoryGroup> {
        val nowIso = Instant.now().toString()
        val res = supabase.select(
            "stories",
            listOf(
                "select" to "*,user:profiles!stories_user_id_fkey(*)",
                "expires_at" to "gt.$nowIso",
                "order" to "created_at.desc",
                "limit" to "50"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val viewedIds = mutableSetOf<Int>()
        if (myId > 0) {
            val vRes = supabase.select("story_views", listOf("viewer_id" to "eq.$myId", "select" to "story_id"))
            vRes.jsonArray?.let { vArr ->
                for (i in 0 until vArr.length()) {
                    vArr.optJSONObject(i)?.optIntSafe("story_id")?.takeIf { it > 0 }?.let { viewedIds.add(it) }
                }
            }
        }
        val byUser = linkedMapOf<Int, Pair<UserModel, MutableList<StoryModel>>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val uObj = obj.optJSONObject("user") ?: continue
            val user = UserModel.fromJson(uObj)
            val sModel = StoryModel.fromJson(obj).copy(isViewed = obj.optIntSafe("id") in viewedIds)
            val entry = byUser.getOrPut(user.id) { user to mutableListOf() }
            entry.second.add(sModel)
        }
        return byUser.values.map { (user, list) ->
            StoryGroup(user = user, stories = list, hasUnseen = list.any { !it.isViewed })
        }
    }

    private suspend fun fetchSuggestedGroups(myId: Int): List<GroupModel> {
        val res = supabase.select("groups", listOf("order" to "member_count.desc", "limit" to "8"))
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<GroupModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(GroupModel.fromJson(it)) }
        return out
    }

    private fun buildFeedItems(
        posts: List<PostModel>,
        lives: List<LiveStreamModel>,
        users: List<UserModel>,
        groups: List<GroupModel>,
        page: Int
    ): List<FeedItem> {
        val result = mutableListOf<FeedItem>()
        if (page == 1 && lives.isNotEmpty()) {
            result.add(FeedItem.LiveStreamsItem(lives))
        }
        posts.forEachIndexed { index, post ->
            result.add(FeedItem.PostItem(post))
            when (index) {
                2 -> if (users.isNotEmpty()) result.add(FeedItem.SuggestedUsersItem(users))
                5 -> if (groups.isNotEmpty()) result.add(FeedItem.SuggestedGroupsItem(groups))
            }
        }
        if (posts.size < 3 && page == 1) {
            if (users.isNotEmpty()) result.add(FeedItem.SuggestedUsersItem(users))
            if (groups.isNotEmpty()) result.add(FeedItem.SuggestedGroupsItem(groups))
        }
        return result
    }

    suspend fun getNewPostsCount(latestId: Int): Int {
        return supabase.count("posts", listOf("id" to "gt.$latestId"))
    }

    // ---- Create Post + Media Upload + Hashtags + Link Preview + Place Search ----

    suspend fun createPost(
        context: Context,
        content: String,
        privacy: String = "public",
        backgroundColor: String? = null,
        feeling: String? = null,
        feelingAction: String? = null,
        feelingValue: String? = null,
        location: String? = null,
        groupId: Int? = null,
        fanPageSlug: String? = null,
        taggedUserIds: List<Int> = emptyList(),
        linkMetadata: LinkMetadata? = null,
        mediaUris: List<Uri> = emptyList(),
        isReel: Boolean = false,
        youtubeUrl: String? = null
    ): RepoResult<PostModel> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول أولاً")

        val uploadedMedia = mutableListOf<Pair<String, String>>()
        for (uri in mediaUris) {
            val uploadRes = supabase.uploadUri(context, uri, if (isReel) "reels/$myId" else "posts/$myId")
            uploadRes.onSuccess { uploadedMedia.add(it) }
                .onFailure { return RepoResult.Error(it.message ?: "فشل رفع الوسائط") }
        }

        var fanPageId: Int? = null
        if (!fanPageSlug.isNullOrBlank()) {
            val fpRes = supabase.select("fan_pages", listOf("slug" to "eq.$fanPageSlug", "select" to "id", "limit" to "1"))
            fanPageId = fpRes.jsonArray?.optJSONObject(0)?.optIntSafe("id")?.takeIf { it > 0 }
        }

        val resolvedYoutube = youtubeUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: com.influx.app.ui.components.YouTubeHelper.extractFirstYouTubeUrl(content)
        val finalContent = if (!youtubeUrl.isNullOrBlank() && !content.contains(youtubeUrl.trim())) {
            listOf(content.trim(), youtubeUrl.trim()).filter { it.isNotBlank() }.joinToString("\n")
        } else content

        val hashtags = extractHashtags(finalContent)
        val mentions = extractMentions(finalContent)
        val postType = when {
            isReel -> "reel"
            uploadedMedia.any { it.second == "video" } -> "video"
            !resolvedYoutube.isNullOrBlank() && com.influx.app.ui.components.YouTubeHelper.isShortUrl(resolvedYoutube) -> "reel"
            !resolvedYoutube.isNullOrBlank() -> "video"
            uploadedMedia.isNotEmpty() -> "image"
            !backgroundColor.isNullOrBlank() -> "color"
            linkMetadata != null -> "link"
            else -> "text"
        }

        val parsedFeelingAction = feelingAction ?: feeling?.substringBefore(" ")?.takeIf { feeling.contains(" ") }
        val parsedFeelingValue = feelingValue ?: feeling?.substringAfter(" ", feeling ?: "")?.takeIf { it.isNotBlank() }

        val country = prefs.getSelectedCountry().takeIf { it != "all" } ?: "all"

        val body = JSONObject().apply {
            put("user_id", myId)
            put("content", finalContent)
            put("post_type", postType)
            put("privacy", privacy)
            put("country", country)
            put("hashtags", JSONArray(hashtags))
            put("tagged_user_ids", JSONArray(taggedUserIds))
            if (!backgroundColor.isNullOrBlank()) put("bg_color", backgroundColor)
            if (!parsedFeelingAction.isNullOrBlank()) put("feeling_action", parsedFeelingAction)
            if (!parsedFeelingValue.isNullOrBlank()) put("feeling_value", parsedFeelingValue)
            if (!location.isNullOrBlank()) put("location", location)
            if (groupId != null) put("group_id", groupId)
            if (fanPageId != null) put("fan_page_id", fanPageId)
            if (linkMetadata != null) {
                put("link_url", linkMetadata.url)
                put("link_title", linkMetadata.title)
                put("link_description", linkMetadata.description)
                put("link_image", linkMetadata.imageUrl)
            } else if (!resolvedYoutube.isNullOrBlank()) {
                val ytId = com.influx.app.ui.components.YouTubeHelper.extractVideoId(resolvedYoutube)
                put("link_url", resolvedYoutube)
                put("link_title", "YouTube Video")
                if (ytId != null) put("link_image", com.influx.app.ui.components.YouTubeHelper.thumbnailUrl(ytId))
            }
        }

        val insertRes = supabase.insert("posts", body)
        val createdRow = insertRes.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(insertRes.errorMessage ?: "تعذر نشر المنشور", insertRes.statusCode)

        val postId = createdRow.optIntSafe("id")
        val mediaModels = mutableListOf<PostMediaModel>()
        uploadedMedia.forEach { (url, mType) ->
            val mRes = supabase.insert(
                "post_media",
                JSONObject().apply {
                    put("post_id", postId)
                    put("media_url", url)
                    put("media_type", mType)
                }
            )
            mRes.jsonArray?.optJSONObject(0)?.let { mediaModels.add(PostMediaModel.fromJson(it)) }
        }

        val userObj = prefs.getCachedUserJson()?.let { runCatching { JSONObject(it) }.getOrNull() }
        val model = PostModel.fromJson(createdRow).copy(
            media = mediaModels,
            user = userObj?.let { UserModel.fromJson(it) },
            youtubeUrl = resolvedYoutube,
            mentions = mentions
        )
        return RepoResult.Success(model, if (isReel) "تم نشر الريلز بنجاح!" else "تم النشر بنجاح")
    }

    suspend fun createPost(
        context: Context,
        content: String,
        privacy: String = "public",
        backgroundColor: String? = null,
        feeling: String? = null,
        location: String? = null,
        groupId: Int? = null,
        fanPageSlug: String? = null,
        mediaUris: List<Uri> = emptyList()
    ): RepoResult<PostModel> = createPost(
        context = context,
        content = content,
        privacy = privacy,
        backgroundColor = backgroundColor,
        feeling = feeling,
        feelingAction = null,
        feelingValue = null,
        location = location,
        groupId = groupId,
        fanPageSlug = fanPageSlug,
        taggedUserIds = emptyList(),
        linkMetadata = null,
        mediaUris = mediaUris
    )

    suspend fun fetchLinkMetadata(url: String): LinkMetadata? = withContext(Dispatchers.IO) {
        try {
            val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val parsed = java.net.URL(cleanUrl)
            val host = parsed.host?.lowercase() ?: return@withContext null
            if (host == "localhost" || host == "127.0.0.1" || host == "::1") return@withContext null
            val addr = InetAddress.getByName(host)
            if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress) {
                return@withContext null
            }

            val req = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (compatible; AbuTalalPreview/2.1)")
                .get()
                .build()
            supabase.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val html = resp.body?.string()?.take(120_000) ?: return@withContext null

                fun extractMeta(prop: String): String {
                    val p1 = Regex("<meta[^>]+(?:property|name)=[\"']$prop[\"'][^>]+content=[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE)
                    val p2 = Regex("<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+(?:property|name)=[\"']$prop[\"']", RegexOption.IGNORE_CASE)
                    return p1.find(html)?.groupValues?.get(1) ?: p2.find(html)?.groupValues?.get(1) ?: ""
                }

                val ogTitle = extractMeta("og:title").ifBlank {
                    Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)?.trim() ?: host
                }
                val ogDesc = extractMeta("og:description").ifBlank { extractMeta("description") }
                val ogImage = extractMeta("og:image")
                LinkMetadata(url = cleanUrl, title = ogTitle, description = ogDesc, imageUrl = ogImage)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchPlaces(query: String): List<PlaceSuggestion> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        try {
            val req = Request.Builder()
                .url("https://nominatim.openstreetmap.org/search?format=json&q=$encoded&limit=8&accept-language=ar")
                .header("User-Agent", "AbuTalalAndroidApp/2.1 (abdualhamid100@gmail.com)")
                .get()
                .build()
            supabase.httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful && raw.trim().startsWith("[")) {
                    val arr = JSONArray(raw)
                    val out = mutableListOf<PlaceSuggestion>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val display = obj.optStr("display_name") ?: continue
                        out.add(PlaceSuggestion(displayName = display.split(",").take(2).joinToString("، ")))
                    }
                    if (out.isNotEmpty()) return@withContext out
                }
            }
        } catch (_: Exception) {
        }

        // Photon fallback
        try {
            val req = Request.Builder()
                .url("https://photon.komoot.io/api/?q=$encoded&limit=8")
                .header("User-Agent", "AbuTalalAndroidApp/2.1")
                .get()
                .build()
            supabase.httpClient.newCall(req).execute().use { resp ->
                val obj = runCatching { JSONObject(resp.body?.string().orEmpty()) }.getOrNull() ?: return@withContext emptyList()
                val features = obj.optJSONArray("features") ?: return@withContext emptyList()
                val out = mutableListOf<PlaceSuggestion>()
                for (i in 0 until features.length()) {
                    val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
                    val name = props.optStr("name") ?: props.optStr("city") ?: continue
                    val country = props.optStr("country") ?: ""
                    out.add(
                        PlaceSuggestion(
                            displayName = listOf(name, country).filter { it.isNotBlank() }.joinToString("، "),
                            city = props.optStr("city") ?: "",
                            country = country
                        )
                    )
                }
                return@withContext out
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun incrementPostView(postId: Int) {
        runCatching {
            supabase.rpc("increment_post_view", JSONObject().put("p_post_id", postId))
        }
    }

    suspend fun getPostDetails(postId: Int): RepoResult<Pair<PostModel, List<CommentModel>>> {
        val myId = ensureProfileId()
        val pRes = supabase.select(
            "posts",
            listOf(
                "id" to "eq.$postId",
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*),group:groups(id,name,slug),fan_page:fan_pages(id,name,slug)",
                "limit" to "1"
            )
        )
        val pRow = pRes.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(pRes.errorMessage ?: "المنشور غير موجود", pRes.statusCode)
        val hydrated = hydratePostsForUser(listOf(PostModel.fromJson(pRow)), myId).first()

        incrementPostView(postId)

        val cRes = supabase.select(
            "comments",
            listOf(
                "post_id" to "eq.$postId",
                "select" to "*,user:profiles(*)",
                "order" to "created_at.asc"
            )
        )
        val cArr = cRes.jsonArray ?: JSONArray()
        val allComments = mutableListOf<Pair<Int?, CommentModel>>()
        for (i in 0 until cArr.length()) {
            val cObj = cArr.optJSONObject(i) ?: continue
            val parentId = if (cObj.has("parent_id") && !cObj.isNull("parent_id")) cObj.optIntSafe("parent_id") else null
            allComments.add(parentId to CommentModel.fromJson(cObj))
        }
        val repliesByParent = allComments.filter { it.first != null }.groupBy({ it.first!! }, { it.second })
        val topLevel = allComments.filter { it.first == null }.map { (_, c) ->
            c.copy(replies = repliesByParent[c.id].orEmpty())
        }

        return RepoResult.Success(hydrated to topLevel)
    }

    suspend fun toggleReaction(postId: Int, type: String = "like"): RepoResult<Triple<String?, Int, Map<String, Int>>> {
        val params = JSONObject()
            .put("p_post_id", postId)
            .put("p_reaction", type)
        val res = supabase.rpc("toggle_post_reaction", params)
        val obj = res.jsonObject
        if (!res.isSuccess || obj == null) {
            return RepoResult.Error(res.errorMessage ?: "تعذر تسجيل التفاعل", res.statusCode)
        }
        val userReaction = obj.optStr("user_reaction")
        val likesCount = obj.optIntSafe("likes_count")
        val summaryObj = obj.optJSONObject("reaction_summary")
        val summaryMap = mutableMapOf<String, Int>()
        if (summaryObj != null) {
            val keys = summaryObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = summaryObj.optInt(k, 0)
                if (v > 0) summaryMap[k] = v
            }
        }
        return RepoResult.Success(Triple(userReaction, likesCount, summaryMap))
    }

    suspend fun addComment(postId: Int, content: String, parentId: Int? = null): RepoResult<CommentModel> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject()
            .put("post_id", postId)
            .put("user_id", myId)
            .put("content", content)
        if (parentId != null) body.put("parent_id", parentId)
        val res = supabase.insert("comments", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر إضافة التعليق", res.statusCode)
        val userObj = prefs.getCachedUserJson()?.let { runCatching { JSONObject(it) }.getOrNull() }
        return RepoResult.Success(
            CommentModel.fromJson(row).copy(user = userObj?.let { UserModel.fromJson(it) })
        )
    }

    suspend fun reactComment(commentId: Int, type: String = "like"): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.upsert(
            "comment_reactions",
            JSONObject().put("comment_id", commentId).put("user_id", myId).put("reaction_type", type),
            onConflict = "comment_id,user_id"
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل التفاعل")
    }

    suspend fun sharePost(postId: Int, content: String? = null, privacy: String = "public"): RepoResult<PostModel?> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("user_id", myId)
            put("shared_post_id", postId)
            put("post_type", "shared")
            put("privacy", privacy)
            if (!content.isNullOrBlank()) put("content", content)
        }
        val res = supabase.insert("posts", body)
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل المشاركة")
        // Increment shares_count safely and notify original post owner
        runCatching {
            val orig = supabase.select("posts", listOf("id" to "eq.$postId", "select" to "user_id,shares_count", "limit" to "1"))
            val origRow = orig.jsonArray?.optJSONObject(0)
            val cnt = origRow?.optIntSafe("shares_count") ?: 0
            val ownerId = origRow?.optIntSafe("user_id") ?: 0
            supabase.update("posts", listOf("id" to "eq.$postId"), JSONObject().put("shares_count", cnt + 1))
            if (ownerId > 0 && ownerId != myId) {
                supabase.insert(
                    "notifications",
                    JSONObject()
                        .put("user_id", ownerId)
                        .put("actor_id", myId)
                        .put("type", "share")
                        .put("post_id", postId)
                        .put("message", "شارك منشورك"),
                    preferReturn = false
                )
            }
        }
        val row = res.jsonArray?.optJSONObject(0)
        return RepoResult.Success(row?.let { PostModel.fromJson(it) })
    }

    suspend fun toggleSavePost(postId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val check = supabase.select("saved_posts", listOf("user_id" to "eq.$myId", "post_id" to "eq.$postId"))
        val exists = (check.jsonArray?.length() ?: 0) > 0
        return if (exists) {
            supabase.delete("saved_posts", listOf("user_id" to "eq.$myId", "post_id" to "eq.$postId"))
            RepoResult.Success(false)
        } else {
            supabase.insert("saved_posts", JSONObject().put("user_id", myId).put("post_id", postId), preferReturn = false)
            RepoResult.Success(true)
        }
    }

    suspend fun hidePost(postId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.upsert("hidden_posts", JSONObject().put("user_id", myId).put("post_id", postId))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإخفاء")
    }

    suspend fun reportPost(postId: Int, reason: String, details: String? = null): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("reporter_id", myId)
            put("post_id", postId)
            put("reason", reason)
            if (!details.isNullOrBlank()) put("details", details)
        }
        val res = supabase.insert("reports", body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإبلاغ")
    }

    suspend fun deletePost(postId: Int): RepoResult<Boolean> {
        val res = supabase.delete("posts", listOf("id" to "eq.$postId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الحذف")
    }

    // ---- Stories ----

    suspend fun createStory(
        context: Context,
        type: String,
        content: String? = null,
        bgColor: String? = null,
        mediaUri: Uri? = null,
        privacy: String = "public"
    ): RepoResult<StoryModel> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        var mediaUrl: String? = null
        if (mediaUri != null) {
            supabase.uploadUri(context, mediaUri, "stories/$myId")
                .onSuccess { mediaUrl = it.first }
                .onFailure { return RepoResult.Error(it.message ?: "فشل رفع القصة") }
        }
        val body = JSONObject().apply {
            put("user_id", myId)
            put("type", type)
            put("privacy", privacy)
            if (!content.isNullOrBlank()) put("content", content)
            if (!bgColor.isNullOrBlank()) put("bg_color", bgColor)
            if (!mediaUrl.isNullOrBlank()) put("media_url", mediaUrl)
        }
        val res = supabase.insert("stories", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "فشل نشر القصة", res.statusCode)
        return RepoResult.Success(StoryModel.fromJson(row))
    }

    suspend fun recordStoryView(storyId: Int) {
        val myId = ensureProfileId()
        if (myId <= 0) return
        supabase.upsert(
            "story_views",
            JSONObject().put("story_id", storyId).put("viewer_id", myId),
            onConflict = "story_id,viewer_id"
        )
    }

    suspend fun reactStory(storyId: Int, reaction: String) {
        val myId = ensureProfileId()
        if (myId <= 0) return
        supabase.upsert(
            "story_views",
            JSONObject().put("story_id", storyId).put("viewer_id", myId).put("reaction", reaction),
            onConflict = "story_id,viewer_id"
        )
    }

    suspend fun replyStory(storyId: Int, body: String): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val sRes = supabase.select("stories", listOf("id" to "eq.$storyId", "select" to "user_id", "limit" to "1"))
        val ownerId = sRes.jsonArray?.optJSONObject(0)?.optIntSafe("user_id") ?: return RepoResult.Error("القصة غير موجودة")
        supabase.insert(
            "notifications",
            JSONObject().put("user_id", ownerId).put("actor_id", myId).put("type", "story_reply").put("message", "رد على قصتك: $body")
        )
        return RepoResult.Success(true)
    }

    suspend fun deleteStory(storyId: Int): RepoResult<Boolean> {
        val res = supabase.delete("stories", listOf("id" to "eq.$storyId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الحذف")
    }

    // ---- Watch ----

    suspend fun getWatchFeed(page: Int = 1): RepoResult<Pair<List<WatchVideoModel>, Boolean>> {
        val myId = ensureProfileId()
        val pageSize = 15
        val offset = (page - 1) * pageSize
        val res = supabase.select(
            "post_media",
            listOf(
                "media_type" to "eq.video",
                "select" to "id,media_url,post:posts(*,user:profiles!posts_user_id_fkey(*),media:post_media(*))",
                "order" to "created_at.desc",
                "limit" to pageSize.toString(),
                "offset" to offset.toString()
            )
        )
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل تحميل الفيديوهات")
        val arr = res.jsonArray ?: JSONArray()
        val rawModels = mutableListOf<WatchVideoModel>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val pObj = row.optJSONObject("post") ?: continue
            val post = PostModel.fromJson(pObj)
            rawModels.add(
                WatchVideoModel(
                    mediaId = row.optIntSafe("id"),
                    videoUrl = row.optStr("media_url") ?: "",
                    viewsCount = post.viewsCount,
                    post = post
                )
            )
        }
        val hydratedPosts = hydratePostsForUser(rawModels.map { it.post }, myId).associateBy { it.id }
        val list = rawModels.map { it.copy(post = hydratedPosts[it.post.id] ?: it.post) }
        return RepoResult.Success(list to (arr.length() >= pageSize))
    }

    // ---- Profile & Friends ----

    suspend fun getProfile(userIdOrUsername: String): RepoResult<Pair<UserModel, String>> {
        val myId = ensureProfileId()
        val clean = userIdOrUsername.removePrefix("@").trim()
        val filter = if (clean.toIntOrNull() != null) "id" to "eq.$clean" else "username" to "eq.${clean.lowercase()}"
        val res = supabase.select("profiles", listOf(filter, "limit" to "1"))
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "المستخدم غير موجود", res.statusCode)
        val rawUser = UserModel.fromJson(row)
        val user = if (rawUser.interests.isEmpty() && rawUser.id == myId) {
            val localInterests = prefs.getUserInterests(myId)
            if (localInterests.isNotEmpty()) rawUser.copy(interests = localInterests) else rawUser
        } else {
            rawUser
        }

        var relation = "none"
        if (myId > 0 && myId != user.id) {
            val fRes = supabase.select(
                "friendships",
                listOf(
                    "or" to "(and(sender_id.eq.$myId,receiver_id.eq.${user.id}),and(sender_id.eq.${user.id},receiver_id.eq.$myId))",
                    "limit" to "1"
                )
            )
            val fObj = fRes.jsonArray?.optJSONObject(0)
            if (fObj != null) {
                val st = fObj.optStr("status")
                val sender = fObj.optIntSafe("sender_id")
                relation = when {
                    st == "accepted" -> "friends"
                    st == "pending" && sender == myId -> "pending_sent"
                    st == "pending" -> "pending_received"
                    else -> "none"
                }
            }
        }
        return RepoResult.Success(user to relation)
    }

    suspend fun getProfilePosts(userId: Int, page: Int = 1): RepoResult<Pair<List<PostModel>, Boolean>> {
        val myId = ensureProfileId()
        val pageSize = 15
        val res = supabase.select(
            "posts",
            listOf(
                "user_id" to "eq.$userId",
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*),group:groups(id,name,slug),fan_page:fan_pages(id,name,slug)",
                "order" to "is_pinned.desc,created_at.desc",
                "limit" to pageSize.toString(),
                "offset" to ((page - 1) * pageSize).toString()
            )
        )
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل تحميل المنشورات")
        val posts = hydratePostsForUser(parsePostList(res.jsonArray), myId)
        return RepoResult.Success(posts to (posts.size >= pageSize))
    }

    suspend fun getProfileMedia(userId: Int, type: String, page: Int = 1): List<PostMediaModel> {
        val postsRes = supabase.select("posts", listOf("user_id" to "eq.$userId", "select" to "id"))
        val postIds = mutableListOf<Int>()
        postsRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optIntSafe("id")?.takeIf { it > 0 }?.let { postIds.add(it) }
            }
        }
        if (postIds.isEmpty()) return emptyList()
        val idsCsv = postIds.take(50).joinToString(",")
        val mRes = supabase.select(
            "post_media",
            listOf(
                "post_id" to "in.($idsCsv)",
                "media_type" to "eq.$type",
                "order" to "created_at.desc",
                "limit" to "30"
            )
        )
        val arr = mRes.jsonArray ?: return emptyList()
        val out = mutableListOf<PostMediaModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(PostMediaModel.fromJson(it)) }
        return out
    }

    suspend fun updateProfilePhoto(context: Context, uri: Uri, type: String): RepoResult<String> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val folder = if (type == "cover") "covers/$myId" else "avatars/$myId"
        val upload = supabase.uploadUri(context, uri, folder)
        val url = upload.getOrElse { return RepoResult.Error(it.message ?: "فشل رفع الصورة") }.first
        val col = if (type == "cover") "cover_photo" else "avatar"
        val res = supabase.update("profiles", listOf("id" to "eq.$myId"), JSONObject().put(col, url))
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل التحديث")
        fetchCurrentUser()
        return RepoResult.Success(url)
    }

    suspend fun updateFullProfile(
        context: Context,
        name: String,
        bio: String,
        phone: String,
        website: String,
        work: String,
        education: String,
        location: String,
        interests: List<String>,
        avatarUri: Uri? = null,
        coverUri: Uri? = null
    ): RepoResult<Pair<UserModel, Boolean>> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val cleanName = name.trim()
        if (cleanName.isBlank()) return RepoResult.Error("الاسم الكامل مطلوب")

        val cleanWebsite = website.trim().let { raw ->
            when {
                raw.isEmpty() -> ""
                raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
                else -> "https://$raw"
            }
        }
        if (cleanWebsite.isNotEmpty()) {
            val parsed = runCatching { Uri.parse(cleanWebsite) }.getOrNull()
            if (parsed == null || parsed.host.isNullOrBlank() || !parsed.host!!.contains(".")) {
                return RepoResult.Error("رابط موقع الويب غير صالح")
            }
        }

        val cleanInterests = interests.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(20)

        var uploadedAvatarUrl: String? = null
        var uploadedCoverUrl: String? = null
        if (avatarUri != null) {
            uploadedAvatarUrl = supabase.uploadUri(context, avatarUri, "avatars/$myId")
                .getOrElse { return RepoResult.Error(it.message ?: "فشل رفع صورة الملف الشخصي") }.first
        }
        if (coverUri != null) {
            uploadedCoverUrl = supabase.uploadUri(context, coverUri, "covers/$myId")
                .getOrElse { return RepoResult.Error(it.message ?: "فشل رفع صورة الغلاف") }.first
        }

        val coreBody = JSONObject().apply {
            put("name", cleanName)
            put("bio", bio.trim())
            put("phone", phone.trim())
            put("website", cleanWebsite)
            put("work", work.trim())
            put("education", education.trim())
            put("location", location.trim())
            if (uploadedAvatarUrl != null) put("avatar", uploadedAvatarUrl)
            if (uploadedCoverUrl != null) put("cover_photo", uploadedCoverUrl)
        }

        val interestsArr = org.json.JSONArray().apply { cleanInterests.forEach { put(it) } }
        val fullBody = JSONObject(coreBody.toString()).put("interests", interestsArr)

        var res = supabase.update("profiles", listOf("id" to "eq.$myId"), fullBody)
        var interestsSyncedCloud = true
        if (!res.isSuccess && (res.statusCode == 400 || res.rawBody.contains("PGRST204") || res.rawBody.contains("42703") || res.rawBody.contains("interests"))) {
            // Fallback before supabase_schema_v2_upgrade.sql adds profiles.interests column
            interestsSyncedCloud = false
            res = supabase.update("profiles", listOf("id" to "eq.$myId"), coreBody)
        }
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل تحديث الملف الشخصي")

        // Always persist interests locally as well for instant hydration
        prefs.setUserInterests(myId, cleanInterests)

        val row = res.jsonArray?.optJSONObject(0)
        if (row != null) {
            prefs.setCachedUserJson(row.toString())
        }
        val refreshed = fetchCurrentUser()
            ?: row?.let { UserModel.fromJson(it).copy(interests = cleanInterests) }
            ?: return RepoResult.Error("تم التحديث لكن تعذر إعادة تحميل البيانات")

        return RepoResult.Success(refreshed.copy(interests = if (refreshed.interests.isEmpty()) cleanInterests else refreshed.interests) to interestsSyncedCloud)
    }

    suspend fun getFriendRequests(): List<FriendRequestModel> {
        val myId = ensureProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "friendships",
            listOf(
                "receiver_id" to "eq.$myId",
                "status" to "eq.pending",
                "select" to "*,sender:profiles!friendships_sender_id_fkey(*)",
                "order" to "created_at.desc"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<FriendRequestModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(FriendRequestModel.fromJson(it)) }
        return out
    }

    suspend fun getFriendSuggestions(): List<UserModel> {
        val myId = ensureProfileId()
        val params = mutableListOf("limit" to "15", "order" to "created_at.desc")
        if (myId > 0) params.add("id" to "neq.$myId")
        val res = supabase.select("profiles", params)
        return res.jsonArray?.toUserList() ?: emptyList()
    }

    suspend fun getFriends(userId: Int): List<UserModel> {
        val res = supabase.select(
            "friendships",
            listOf(
                "status" to "eq.accepted",
                "or" to "(sender_id.eq.$userId,receiver_id.eq.$userId)",
                "select" to "sender_id,receiver_id,sender:profiles!friendships_sender_id_fkey(*),receiver:profiles!friendships_receiver_id_fkey(*)"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<UserModel>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val sId = row.optIntSafe("sender_id")
            val otherObj = if (sId == userId) row.optJSONObject("receiver") else row.optJSONObject("sender")
            otherObj?.let { out.add(UserModel.fromJson(it)) }
        }
        return out
    }

    suspend fun sendFriendRequest(userId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (userId <= 0 || userId == myId) return RepoResult.Error("لا يمكنك إرسال طلب صداقة لنفسك")
        val res = supabase.upsert(
            "friendships",
            JSONObject().put("sender_id", myId).put("receiver_id", userId).put("status", "pending"),
            onConflict = "sender_id,receiver_id"
        )
        if (res.isSuccess) {
            supabase.insert(
                "notifications",
                JSONObject().put("user_id", userId).put("actor_id", myId).put("type", "friend_request").put("message", "أرسل لك طلب صداقة"),
                preferReturn = false
            )
            return RepoResult.Success(true)
        }
        return RepoResult.Error(res.errorMessage ?: "فشل إرسال الطلب")
    }

    suspend fun acceptFriendRequest(userId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (userId <= 0 || userId == myId) return RepoResult.Error("طلب غير صالح")
        val res = supabase.update(
            "friendships",
            listOf("sender_id" to "eq.$userId", "receiver_id" to "eq.$myId"),
            JSONObject().put("status", "accepted")
        )
        if (res.isSuccess) {
            runCatching {
                supabase.insert(
                    "notifications",
                    JSONObject()
                        .put("user_id", userId)
                        .put("actor_id", myId)
                        .put("type", "friend_accepted")
                        .put("message", "وافق على طلب صداقتك"),
                    preferReturn = false
                )
            }
            return RepoResult.Success(true)
        }
        return RepoResult.Error(res.errorMessage ?: "فشل القبول")
    }

    suspend fun rejectFriendRequest(userId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (userId <= 0 || userId == myId) return RepoResult.Error("طلب غير صالح")
        val res = supabase.delete("friendships", listOf("sender_id" to "eq.$userId", "receiver_id" to "eq.$myId"))
        if (res.isSuccess) {
            runCatching {
                supabase.insert(
                    "notifications",
                    JSONObject()
                        .put("user_id", userId)
                        .put("actor_id", myId)
                        .put("type", "friend_rejected")
                        .put("message", "اعتذر عن قبول طلب صداقتك"),
                    preferReturn = false
                )
            }
            return RepoResult.Success(true)
        }
        return RepoResult.Error(res.errorMessage ?: "فشل الرفض")
    }

    suspend fun isFollowingUser(targetUserId: Int): Boolean {
        val myId = ensureProfileId()
        if (myId <= 0 || targetUserId <= 0 || targetUserId == myId) return false
        val res = supabase.select(
            "user_follows",
            listOf("follower_id" to "eq.$myId", "following_id" to "eq.$targetUserId", "select" to "id", "limit" to "1")
        )
        if (!res.isSuccess) return false
        return (res.jsonArray?.length() ?: 0) > 0
    }

    suspend fun toggleFollowUser(targetUserId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (targetUserId <= 0 || targetUserId == myId) return RepoResult.Error("لا يمكنك متابعة نفسك")
        val check = supabase.select(
            "user_follows",
            listOf("follower_id" to "eq.$myId", "following_id" to "eq.$targetUserId", "select" to "id", "limit" to "1")
        )
        if (!check.isSuccess && (check.statusCode == 404 || check.rawBody.contains("PGRST205"))) {
            return RepoResult.Error("يرجى تشغيل ملف تحديث قاعدة البيانات supabase_schema_v2_upgrade.sql لتفعيل المتابعة.")
        }
        val exists = (check.jsonArray?.length() ?: 0) > 0
        return if (exists) {
            val del = supabase.delete(
                "user_follows",
                listOf("follower_id" to "eq.$myId", "following_id" to "eq.$targetUserId")
            )
            if (del.isSuccess) RepoResult.Success(false) else RepoResult.Error(del.errorMessage ?: "تعذر إلغاء المتابعة")
        } else {
            val ins = supabase.upsert(
                "user_follows",
                JSONObject().put("follower_id", myId).put("following_id", targetUserId),
                onConflict = "follower_id,following_id"
            )
            if (ins.isSuccess) {
                runCatching {
                    supabase.insert(
                        "notifications",
                        JSONObject()
                            .put("user_id", targetUserId)
                            .put("actor_id", myId)
                            .put("type", "follow")
                            .put("message", "بدأ بمتابعتك"),
                        preferReturn = false
                    )
                }
                RepoResult.Success(true)
            } else {
                RepoResult.Error(ins.errorMessage ?: "تعذرت المتابعة")
            }
        }
    }

    suspend fun cancelFriendRequest(userId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.delete("friendships", listOf("sender_id" to "eq.$myId", "receiver_id" to "eq.$userId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإلغاء")
    }

    suspend fun unfriend(userId: Int): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.delete(
            "friendships",
            listOf("or" to "(and(sender_id.eq.$myId,receiver_id.eq.$userId),and(sender_id.eq.$userId,receiver_id.eq.$myId))")
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإلغاء")
    }

    // ---- Notifications ----

    suspend fun getNotifications(page: Int = 1, filter: String = "all"): RepoResult<Pair<List<NotificationModel>, Boolean>> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Success(emptyList<NotificationModel>() to false)
        val params = mutableListOf(
            "user_id" to "eq.$myId",
            "select" to "*,actor:profiles!notifications_actor_id_fkey(id,name,username,avatar)",
            "order" to "created_at.desc",
            "limit" to "30",
            "offset" to ((page - 1) * 30).toString()
        )
        if (filter == "unread") params.add("is_unread" to "eq.true")
        val res = supabase.select("notifications", params)
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل التحميل")
        val arr = res.jsonArray ?: JSONArray()
        val list = mutableListOf<NotificationModel>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val actor = row.optJSONObject("actor")
            val actorId = actor?.optIntSafe("id") ?: row.optIntSafe("actor_id")
            if (actorId == myId) continue
            list.add(
                NotificationModel(
                    id = row.optIntSafe("id"),
                    type = row.optStr("type") ?: "",
                    message = row.optStr("message") ?: "",
                    actorName = actor?.optStr("name") ?: "مستخدم",
                    actorAvatar = actor?.optStr("avatar") ?: "",
                    actorUsername = actor?.optStr("username"),
                    isUnread = row.optBool("is_unread", true),
                    time = row.optStr("created_at")?.replace("T", " ")?.substringBefore(".") ?: "",
                    postId = if (row.has("post_id") && !row.isNull("post_id")) row.optIntSafe("post_id") else null,
                    groupId = if (row.has("group_id") && !row.isNull("group_id")) row.optIntSafe("group_id") else null,
                    userId = actorId.takeIf { it > 0 }
                )
            )
        }
        return RepoResult.Success(list to (arr.length() >= 30))
    }

    suspend fun getNotificationCounts(): Pair<Int, Int> {
        val myId = ensureProfileId()
        if (myId <= 0) return 0 to 0
        // Count only notifications from OTHER users (matches getNotifications() list exactly)
        val notifCount = supabase.count(
            "notifications",
            listOf(
                "user_id" to "eq.$myId",
                "is_unread" to "eq.true",
                "or" to "(actor_id.is.null,actor_id.neq.$myId)"
            )
        )
        // Count only unread messages inside THIS user's own direct conversations (excluding self-chats)
        val convRes = supabase.select(
            "conversations",
            listOf(
                "or" to "(user_one_id.eq.$myId,user_two_id.eq.$myId)",
                "select" to "id,user_one_id,user_two_id"
            )
        )
        val myConvIds = mutableListOf<Int>()
        convRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val oneId = c.optIntSafe("user_one_id")
                val twoId = c.optIntSafe("user_two_id")
                val id = c.optIntSafe("id")
                if (id > 0 && oneId != twoId) myConvIds.add(id)
            }
        }
        val msgCount = if (myConvIds.isEmpty()) {
            0
        } else {
            supabase.count(
                "messages",
                listOf(
                    "conversation_id" to "in.(${myConvIds.joinToString(",")})",
                    "sender_id" to "neq.$myId",
                    "is_read" to "eq.false"
                )
            )
        }
        return notifCount to msgCount
    }

    suspend fun markNotificationRead(id: Int) {
        supabase.update("notifications", listOf("id" to "eq.$id"), JSONObject().put("is_unread", false))
    }

    suspend fun markAllNotificationsRead() {
        val myId = ensureProfileId()
        if (myId <= 0) return
        supabase.update("notifications", listOf("user_id" to "eq.$myId", "is_unread" to "eq.true"), JSONObject().put("is_unread", false))
    }

    // ---- Global Search ----

    suspend fun globalSearch(query: String): RepoResult<Triple<List<UserModel>, List<GroupModel>, List<PostModel>>> {
        val clean = query.trim().removePrefix("#")
        if (clean.isBlank()) return RepoResult.Success(Triple(emptyList(), emptyList(), emptyList()))
        val myId = ensureProfileId()

        val uRes = supabase.select(
            "profiles",
            listOf("or" to "(name.ilike.*$clean*,username.ilike.*$clean*)", "limit" to "15")
        )
        val people = uRes.jsonArray?.toUserList() ?: emptyList()

        val gRes = supabase.select(
            "groups",
            listOf("or" to "(name.ilike.*$clean*,description.ilike.*$clean*)", "limit" to "15")
        )
        val groups = mutableListOf<GroupModel>()
        gRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { groups.add(GroupModel.fromJson(it)) }
        }

        val pRes = supabase.select(
            "posts",
            listOf(
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*)",
                "or" to "(content.ilike.*$clean*,hashtags.cs.{\"${clean.lowercase()}\"})",
                "order" to "created_at.desc",
                "limit" to "20"
            )
        )
        val posts = hydratePostsForUser(parsePostList(pRes.jsonArray), myId)
        return RepoResult.Success(Triple(people, groups, posts))
    }

    suspend fun searchUsersForTagging(query: String): List<UserModel> {
        val clean = query.trim().removePrefix("@")
        val params = mutableListOf("limit" to "12")
        if (clean.isNotBlank()) {
            params.add("or" to "(name.ilike.*$clean*,username.ilike.*$clean*)")
        }
        val res = supabase.select("profiles", params)
        return res.jsonArray?.toUserList() ?: emptyList()
    }

    // ---- Live Streams + Agora + Gifts ----

    suspend fun getActiveLiveStreams(): List<LiveStreamModel> {
        val res = supabase.select(
            "live_streams",
            listOf(
                "status" to "eq.live",
                "select" to "*,user:profiles(id,name,username,avatar,kyc_status)",
                "order" to "started_at.desc"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<LiveStreamModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(LiveStreamModel.fromJson(it)) }
        return out
    }

    // ---- Creator Dashboard & KYC ----

    suspend fun getCreatorDashboard(userId: Int): RepoResult<CreatorDashboardData> {
        val pRes = supabase.select(
            "posts",
            listOf(
                "user_id" to "eq.$userId",
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*)",
                "order" to "created_at.desc",
                "limit" to "50"
            )
        )
        if (!pRes.isSuccess) return RepoResult.Error(pRes.errorMessage ?: "تعذر تحميل إحصائيات المبدع")
        val posts = parsePostList(pRes.jsonArray)
        val profile = fetchCurrentUser()

        val totalViews = posts.sumOf { it.viewsCount }
        val totalInteractions = posts.sumOf { it.likesCount + it.commentsCount + it.sharesCount }
        val totalReach = totalViews + totalInteractions * 3

        // Group last 7 days
        val now = Instant.now()
        val labels = mutableListOf<String>()
        val viewsByDay = mutableListOf<Int>()
        val reachByDay = mutableListOf<Int>()
        val fmt = DateTimeFormatter.ofPattern("MM/dd").withZone(ZoneId.systemDefault())

        for (d in 6 downTo 0) {
            val dayStart = now.minus(d.toLong(), ChronoUnit.DAYS).truncatedTo(ChronoUnit.DAYS)
            val dayEnd = dayStart.plus(1, ChronoUnit.DAYS)
            labels.add(fmt.format(dayStart))
            val dayPosts = posts.filter { p ->
                val ts = p.createdAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ts != null && !ts.isBefore(dayStart) && ts.isBefore(dayEnd)
            }
            val dv = dayPosts.sumOf { it.viewsCount }
            val di = dayPosts.sumOf { it.likesCount + it.commentsCount + it.sharesCount }
            viewsByDay.add(dv)
            reachByDay.add(dv + di * 3)
        }

        val topPosts = posts.sortedByDescending { it.viewsCount + it.likesCount * 2 }.take(5)
        return RepoResult.Success(
            CreatorDashboardData(
                totalViews = totalViews,
                totalReach = totalReach,
                totalInteractions = totalInteractions,
                totalPosts = posts.size,
                followersCount = profile?.followersCount ?: 0,
                walletBalance = profile?.walletBalance ?: 0.0,
                kycStatus = profile?.kycStatus ?: "none",
                role = profile?.role ?: "user",
                chartLabels = labels,
                chartViews = viewsByDay,
                chartReach = reachByDay,
                topPosts = topPosts
            )
        )
    }

    suspend fun requestCreatorVerification(): RepoResult<Boolean> {
        val myId = ensureProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.update(
            "profiles",
            listOf("id" to "eq.$myId"),
            JSONObject().put("kyc_status", "pending").put("profile_type", "creator")
        )
        return if (res.isSuccess) {
            fetchCurrentUser()
            RepoResult.Success(true)
        } else {
            RepoResult.Error(res.errorMessage ?: "فشل إرسال الطلب")
        }
    }

    // ---- Admin Panel APIs (protected by PostgreSQL RLS is_admin()) ----

    suspend fun hasAnyAdmin(): Boolean {
        return supabase.count("profiles", listOf("role" to "eq.admin")) > 0
    }

    suspend fun claimInitialAdmin(): RepoResult<Boolean> {
        val res = supabase.rpc("claim_initial_admin")
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "تعذر تفعيل صلاحية المسؤول")
        val claimed = res.rawBody.trim() == "true"
        if (claimed) fetchCurrentUser()
        return if (claimed) RepoResult.Success(true) else RepoResult.Error("يوجد مسؤول معيّن مسبقاً")
    }

    suspend fun getAdminOverview(): RepoResult<AdminOverviewStats> {
        val usersCount = supabase.count("profiles")
        val creatorsCount = supabase.count("profiles", listOf("or" to "(role.eq.creator,role.eq.admin,profile_type.eq.creator)"))
        val postsCount = supabase.count("posts")
        val livesCount = supabase.count("live_streams", listOf("status" to "eq.live"))
        val reportsCount = supabase.count("reports", listOf("status" to "eq.pending"))
        val pendingKyc = supabase.count("profiles", listOf("kyc_status" to "eq.pending"))
        return RepoResult.Success(
            AdminOverviewStats(
                usersCount = usersCount,
                creatorsCount = creatorsCount,
                postsCount = postsCount,
                liveStreamsCount = livesCount,
                pendingReportsCount = reportsCount,
                pendingKycCount = pendingKyc
            )
        )
    }

    suspend fun adminListUsers(query: String = ""): List<UserModel> {
        val params = mutableListOf("order" to "created_at.desc", "limit" to "50")
        if (query.isNotBlank()) {
            params.add("or" to "(name.ilike.*${query.trim()}*,username.ilike.*${query.trim()}*,email.ilike.*${query.trim()}*)")
        }
        val res = supabase.select("profiles", params)
        return res.jsonArray?.toUserList() ?: emptyList()
    }

    suspend fun adminUpdateUserRole(userId: Int, role: String, kycStatus: String): RepoResult<Boolean> {
        val body = JSONObject()
            .put("role", role)
            .put("kyc_status", kycStatus)
            .put("profile_type", if (role == "user") "user" else "creator")
        val res = supabase.update("profiles", listOf("id" to "eq.$userId"), body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل التحديث")
    }

    suspend fun adminToggleBan(userId: Int, banned: Boolean): RepoResult<Boolean> {
        val res = supabase.update("profiles", listOf("id" to "eq.$userId"), JSONObject().put("is_banned", banned))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل تنفيذ الحظر")
    }

    suspend fun adminAdjustWallet(userId: Int, delta: Double, note: String): RepoResult<Boolean> {
        val res = supabase.rpc(
            "admin_adjust_wallet",
            JSONObject().put("p_user_id", userId).put("p_delta", delta).put("p_note", note)
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل تعديل الرصيد")
    }

    suspend fun adminListReports(): List<ReportItem> {
        val res = supabase.select(
            "reports",
            listOf(
                "select" to "*,reporter:profiles!reports_reporter_id_fkey(id,name),post:posts(id,content)",
                "order" to "created_at.desc",
                "limit" to "50"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<ReportItem>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(ReportItem.fromJson(it)) }
        return out
    }

    suspend fun adminResolveReport(reportId: Int, status: String, deletePostId: Int? = null): RepoResult<Boolean> {
        if (deletePostId != null && deletePostId > 0) {
            supabase.delete("posts", listOf("id" to "eq.$deletePostId"))
        }
        val res = supabase.update("reports", listOf("id" to "eq.$reportId"), JSONObject().put("status", status))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل التحديث")
    }

    suspend fun adminUpdateAppSettings(
        maintenanceMode: Boolean,
        maintenanceMessage: String,
        agoraAppId: String,
        tickerEnabled: Boolean,
        tickerText: String,
        currencySymbol: String,
        featureFlagsJson: JSONObject
    ): RepoResult<Boolean> {
        val body = JSONObject().apply {
            put("maintenance_mode", maintenanceMode)
            put("maintenance_message", maintenanceMessage)
            put("agora_app_id", agoraAppId.trim())
            put("news_ticker_enabled", tickerEnabled)
            put("news_ticker_text", tickerText)
            put("currency_symbol", currencySymbol)
            put("feature_flags", featureFlagsJson)
            put("updated_at", Instant.now().toString())
        }
        val res = supabase.update("app_settings", listOf("id" to "eq.1"), body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل حفظ الإعدادات")
    }

    suspend fun adminPublishBlog(title: String, category: String, content: String): RepoResult<Boolean> {
        val myId = ensureProfileId()
        val slug = "blog-${System.currentTimeMillis()}"
        val body = JSONObject().apply {
            put("author_id", myId)
            put("title", title)
            put("slug", slug)
            put("category", category)
            put("excerpt", content.take(120))
            put("content", content)
            put("status", "published")
        }
        val res = supabase.insert("blogs", body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل نشر المقال")
    }

    suspend fun adminSaveCustomPage(title: String, slug: String, content: String): RepoResult<Boolean> {
        val cleanSlug = slug.trim().lowercase().replace(Regex("[^a-z0-9-]"), "-")
        val body = JSONObject().put("title", title).put("slug", cleanSlug).put("content", content)
        val res = supabase.upsert("custom_pages", body, onConflict = "slug")
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل حفظ الصفحة")
    }

    suspend fun adminDeleteCustomPage(id: Int): RepoResult<Boolean> {
        val res = supabase.delete("custom_pages", listOf("id" to "eq.$id"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل حذف الصفحة")
    }

    suspend fun adminSaveAppNameAndBrand(
        appName: String,
        maintenanceMode: Boolean,
        maintenanceMessage: String,
        agoraAppId: String,
        tickerEnabled: Boolean,
        tickerText: String,
        currencySymbol: String,
        featureFlags: FeatureFlags,
        brandConfig: BrandConfig
    ): RepoResult<Boolean> {
        val flagsWithBrand = featureFlags.toJson(preserveBrand = brandConfig.toJson())
        val body = JSONObject().apply {
            put("app_name", appName.trim().ifBlank { "ABOTALAL" })
            put("maintenance_mode", maintenanceMode)
            put("maintenance_message", maintenanceMessage)
            put("agora_app_id", agoraAppId.trim())
            put("news_ticker_enabled", tickerEnabled)
            put("news_ticker_text", tickerText)
            put("currency_symbol", currencySymbol)
            put("feature_flags", flagsWithBrand)
            put("updated_at", Instant.now().toString())
        }
        val res = supabase.update("app_settings", listOf("id" to "eq.1"), body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل حفظ الهوية والإعدادات")
    }

    suspend fun adminSaveActiveRtcEngine(
        activeEngine: String,
        featureFlags: FeatureFlags,
        brandConfig: BrandConfig
    ): RepoResult<BrandConfig> {
        val normalized = if (activeEngine.lowercase() == "agora") "agora" else "livekit"
        val updatedBrand = brandConfig.copy(activeCallEngine = normalized)
        val body = JSONObject()
            .put("feature_flags", featureFlags.toJson(preserveBrand = updatedBrand.toJson()))
            .put("updated_at", Instant.now().toString())
        val res = supabase.update("app_settings", listOf("id" to "eq.1"), body)
        return if (res.isSuccess) RepoResult.Success(updatedBrand)
        else RepoResult.Error(res.errorMessage ?: "فشل اعتماد محرك الاتصال")
    }

    suspend fun adminSaveLiveKitSettings(
        livekitEnabled: Boolean,
        livekitUrl: String,
        livekitApiKey: String,
        setAsActive: Boolean,
        featureFlags: FeatureFlags,
        brandConfig: BrandConfig
    ): RepoResult<BrandConfig> {
        val updatedBrand = brandConfig.copy(
            livekitEnabled = livekitEnabled,
            livekitUrl = livekitUrl.trim(),
            livekitApiKey = livekitApiKey.trim(),
            activeCallEngine = if (setAsActive && livekitEnabled) "livekit" else brandConfig.activeCallEngine
        )
        val body = JSONObject()
            .put("feature_flags", featureFlags.toJson(preserveBrand = updatedBrand.toJson()))
            .put("updated_at", Instant.now().toString())
        val res = supabase.update("app_settings", listOf("id" to "eq.1"), body)
        return if (res.isSuccess) RepoResult.Success(updatedBrand)
        else RepoResult.Error(res.errorMessage ?: "فشل حفظ إعدادات LiveKit")
    }

    suspend fun adminSaveAgoraSettings(
        agoraEnabled: Boolean,
        agoraAppId: String,
        setAsActive: Boolean,
        featureFlags: FeatureFlags,
        brandConfig: BrandConfig
    ): RepoResult<BrandConfig> {
        val updatedBrand = brandConfig.copy(
            agoraEnabled = agoraEnabled,
            activeCallEngine = if (setAsActive && agoraEnabled) "agora" else brandConfig.activeCallEngine
        )
        val body = JSONObject()
            .put("agora_app_id", agoraAppId.trim())
            .put("feature_flags", featureFlags.toJson(preserveBrand = updatedBrand.toJson()))
            .put("updated_at", Instant.now().toString())
        val res = supabase.update("app_settings", listOf("id" to "eq.1"), body)
        return if (res.isSuccess) RepoResult.Success(updatedBrand)
        else RepoResult.Error(res.errorMessage ?: "فشل حفظ إعدادات Agora")
    }

    suspend fun fetchLiveKitToken(
        roomName: String,
        identity: String,
        participantName: String,
        isPublisher: Boolean
    ): RepoResult<Pair<String, String?>> {
        val payload = JSONObject()
            .put("roomName", roomName)
            .put("identity", identity)
            .put("participantName", participantName)
            .put("isPublisher", isPublisher)
        val res = supabase.invokeEdgeFunction("livekit-token", payload)
        if (!res.isSuccess) {
            return when (res.statusCode) {
                404 -> RepoResult.Error(
                    "خادم LiveKit مفعّل، لكن دالة livekit-token غير منشورة بعد على Supabase. " +
                        "افتح لوحة المسؤول ← Supabase لنسخ التعليمات أو فعّل Agora RTC."
                )
                401 -> RepoResult.Error("يرجى تسجيل الدخول مجدداً للحصول على توكن LiveKit.")
                500 -> RepoResult.Error(
                    "دالة livekit-token بحاجة إلى ضبط الأسرار (LIVEKIT_URL / LIVEKIT_API_KEY / LIVEKIT_API_SECRET) في Supabase Edge Function Secrets."
                )
                else -> RepoResult.Error(res.errorMessage ?: "تعذر جلب توكن LiveKit (${res.statusCode})")
            }
        }
        val token = res.jsonObject?.optStr("token")
        val url = res.jsonObject?.optStr("url")
        return if (!token.isNullOrBlank()) RepoResult.Success(token to url)
        else RepoResult.Error("استجابة دالة livekit-token غير صالحة (التوكن فارغ).")
    }

    suspend fun adminCheckSupabaseSchema(): List<Triple<String, Boolean, String>> = withContext(Dispatchers.IO) {
        val checks = mutableListOf<Triple<String, Boolean, String>>()
        suspend fun checkTable(label: String, table: String, select: String = "id") {
            val r = supabase.select(table, listOf("select" to select, "limit" to "1"))
            val ok = r.statusCode in 200..299
            val detail = when {
                ok -> "متاح وجاهز (HTTP ${r.statusCode})"
                r.statusCode == 404 -> "غير موجود — انسخ كود SQL أدناه ونفّذه"
                r.statusCode == 400 -> "عمود ناقص — نفّذ تحديث SQL أدناه"
                else -> "حالة: HTTP ${r.statusCode}"
            }
            checks.add(Triple(label, ok, detail))
        }
        checkTable("جدول app_settings", "app_settings", "id,agora_app_id,feature_flags")
        checkTable("جدول app_admin_secrets", "app_admin_secrets", "key_name")
        checkTable("جدول user_follows (المتابعات)", "user_follows", "id")
        checkTable("جدول deposit_requests (الشحن)", "deposit_requests", "id")
        checkTable("عمود notifications.stream_uuid", "notifications", "id,stream_uuid")
        checkTable("جدول conversations", "conversations", "id")
        checkTable("جدول calls", "calls", "id")
        val fnCode = supabase.checkEdgeFunctionStatus("livekit-token")
        val fnOk = fnCode in 200..299 || fnCode == 204
        val fnDetail = when {
            fnOk -> "منشورة وجاهزة (HTTP $fnCode)"
            fnCode == 404 -> "غير منشورة بعد (مطلوبة لتشغيل LiveKit)"
            fnCode == -1 -> "تعذر الاتصال بالشبكة"
            else -> "حالة: HTTP $fnCode"
        }
        checks.add(Triple("دالة LiveKit (livekit-token)", fnOk, fnDetail))
        checks
    }

    suspend fun adminSaveLiveKitSecret(secret: String): RepoResult<Boolean> {
        if (secret.isBlank()) return RepoResult.Error("يرجى إدخال المفتاح السري")
        val res = supabase.upsert(
            "app_admin_secrets",
            JSONObject().put("key_name", "livekit_api_secret").put("key_value", secret.trim()),
            onConflict = "key_name"
        )
        return if (res.isSuccess) {
            RepoResult.Success(true)
        } else {
            RepoResult.Error("قم بتشغيل ملف supabase_schema_v2_upgrade.sql لحفظ الأسرار في جدول app_admin_secrets المحمي (${res.errorMessage ?: ""})")
        }
    }

    suspend fun testLiveKitConnection(wsUrl: String): LiveKitTestResult = withContext(Dispatchers.IO) {
        val clean = wsUrl.trim()
        if (clean.isBlank()) {
            return@withContext LiveKitTestResult(false, 0, 0, "يرجى إدخال رابط LiveKit أولاً")
        }
        val httpUrl = clean
            .replaceFirst(Regex("^wss://", RegexOption.IGNORE_CASE), "https://")
            .replaceFirst(Regex("^ws://", RegexOption.IGNORE_CASE), "http://")
        val start = System.currentTimeMillis()
        return@withContext try {
            val conn = (java.net.URL(httpUrl).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 6000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            val latency = System.currentTimeMillis() - start
            conn.disconnect()
            val ok = code in 200..499
            LiveKitTestResult(
                reachable = ok,
                httpCode = code,
                latencyMs = latency,
                message = if (ok) "متصل بخادم LiveKit بنجاح (HTTP $code • ${latency}ms)"
                else "تعذر الوصول للخادم (HTTP $code)"
            )
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            LiveKitTestResult(false, 0, latency, "فشل الاتصال: ${e.localizedMessage ?: "تحقق من الرابط"}")
        }
    }

    suspend fun adminUploadAsset(context: Context, uri: Uri, folder: String): RepoResult<String> {
        val res = supabase.uploadUri(context, uri, folder)
        return res.fold(
            onSuccess = { (url, _) -> RepoResult.Success(url) },
            onFailure = { RepoResult.Error(it.message ?: "فشل رفع الملف") }
        )
    }

    suspend fun adminGetWalletOverview(currencySymbol: String = "$"): AdminWalletOverview {
        val usersRes = supabase.select("profiles", listOf("select" to "wallet_balance"))
        var totalBalance = 0.0
        usersRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                totalBalance += arr.optJSONObject(i)?.optDoubleSafe("wallet_balance") ?: 0.0
            }
        }
        val logsRes = supabase.select("wallet_logs", listOf("select" to "type,amount"))
        var credits = 0.0
        var debits = 0.0
        logsRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val amt = obj.optDoubleSafe("amount")
                if (obj.optStr("type") == "credit") credits += amt else debits += amt
            }
        }
        val depRes = supabase.select("deposit_requests", listOf("status" to "eq.pending", "select" to "amount"))
        var pendingCnt = 0
        var pendingAmt = 0.0
        depRes.jsonArray?.let { arr ->
            pendingCnt = arr.length()
            for (i in 0 until arr.length()) {
                pendingAmt += arr.optJSONObject(i)?.optDoubleSafe("amount") ?: 0.0
            }
        }
        return AdminWalletOverview(
            totalBalance = totalBalance,
            totalCredits = credits,
            totalDebits = debits,
            pendingDepositsCount = pendingCnt,
            pendingDepositsAmount = pendingAmt,
            currencySymbol = currencySymbol
        )
    }

    suspend fun adminListAllWalletLogs(): List<AdminWalletLogRow> {
        val res = supabase.select(
            "wallet_logs",
            listOf(
                "select" to "*,user:profiles(id,name)",
                "order" to "created_at.desc",
                "limit" to "60"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(AdminWalletLogRow.fromJson(it)) }
        }
    }

    suspend fun adminListDepositRequests(): List<DepositRequestItem> {
        val res = supabase.select(
            "deposit_requests",
            listOf(
                "select" to "*,user:profiles(id,name,avatar)",
                "order" to "created_at.desc",
                "limit" to "50"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(DepositRequestItem.fromJson(it)) }
        }
    }

    suspend fun adminReviewDeposit(req: DepositRequestItem, approve: Boolean): RepoResult<Boolean> {
        val newStatus = if (approve) "completed" else "rejected"
        val upd = supabase.update(
            "deposit_requests",
            listOf("id" to "eq.${req.id}"),
            JSONObject().put("status", newStatus)
        )
        if (!upd.isSuccess) return RepoResult.Error(upd.errorMessage ?: "فشل تحديث الطلب")
        if (approve && req.amount > 0) {
            return adminAdjustWallet(req.userId, req.amount, "شحن رصيد موافق عليه (${req.gateway})")
        }
        return RepoResult.Success(true)
    }

    suspend fun adminListAllCampaigns(): List<CampaignModel> {
        val res = supabase.select(
            "campaigns",
            listOf(
                "select" to "*,user:profiles(id,name,username,avatar)",
                "order" to "created_at.desc",
                "limit" to "50"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(CampaignModel.fromJson(it)) }
        }
    }

    suspend fun adminUpdateCampaignStatus(campaignId: Int, status: String): RepoResult<Boolean> {
        val res = supabase.update("campaigns", listOf("id" to "eq.$campaignId"), JSONObject().put("status", status))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل تحديث الحالة")
    }

    suspend fun adminDeleteCampaign(campaignId: Int): RepoResult<Boolean> {
        val res = supabase.delete("campaigns", listOf("id" to "eq.$campaignId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل حذف الحملة")
    }
}
