package com.influx.app.data.models

import com.influx.app.utils.UrlUtils
import org.json.JSONArray
import org.json.JSONObject

internal fun JSONObject.optStr(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() && it != "null" }

internal fun JSONObject.optBool(key: String, default: Boolean = false): Boolean {
    if (!has(key) || isNull(key)) return default
    return when (val v = opt(key)) {
        is Boolean -> v
        is Number -> v.toInt() == 1
        is String -> v == "true" || v == "1"
        else -> default
    }
}

internal fun JSONObject.optIntSafe(key: String, default: Int = 0): Int {
    if (!has(key) || isNull(key)) return default
    return when (val v = opt(key)) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull() ?: default
        else -> default
    }
}

internal fun JSONObject.optDoubleSafe(key: String, default: Double = 0.0): Double {
    if (!has(key) || isNull(key)) return default
    return when (val v = opt(key)) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull() ?: default
        else -> default
    }
}

data class BrandConfig(
    val appName: String = "ABOTALAL",
    val tagline: String = "منصة التواصل والمبدعين",
    val logoUrl: String = "",
    val primaryHex: String = "#1565C0",
    val secondaryHex: String = "#0D47A1",
    val accentHex: String = "#D32F2F",
    val fontFamilyKey: String = "cairo",
    val customFontUrl: String = "",
    val enableGradients: Boolean = true,
    val enableWaves: Boolean = true,
    val enableGlass: Boolean = true,
    val activeCallEngine: String = "livekit", // "livekit" or "agora"
    val livekitEnabled: Boolean = true,
    val livekitUrl: String = "wss://abotalal-jiwvr8he.livekit.cloud",
    val livekitApiKey: String = "",
    val agoraEnabled: Boolean = false,
    val minDeposit: Double = 5.0,
    val maxWithdrawal: Double = 5000.0
) {
    fun toJson(): JSONObject = JSONObject()
        .put("app_name", appName)
        .put("tagline", tagline)
        .put("logo_url", logoUrl)
        .put("primary_hex", primaryHex)
        .put("secondary_hex", secondaryHex)
        .put("accent_hex", accentHex)
        .put("font_family", fontFamilyKey)
        .put("custom_font_url", customFontUrl)
        .put("enable_gradients", enableGradients)
        .put("enable_waves", enableWaves)
        .put("enable_glass", enableGlass)
        .put("active_call_engine", activeCallEngine)
        .put("livekit_enabled", livekitEnabled)
        .put("livekit_url", livekitUrl)
        .put("livekit_api_key", livekitApiKey)
        .put("agora_enabled", agoraEnabled)
        .put("min_deposit", minDeposit)
        .put("max_withdrawal", maxWithdrawal)

    companion object {
        fun fromJson(json: JSONObject?): BrandConfig {
            if (json == null) return BrandConfig()
            val rawEngine = (json.optStr("active_call_engine") ?: "livekit").lowercase()
            val lkEnabled = json.optBool("livekit_enabled", rawEngine != "agora")
            val agEnabled = json.optBool("agora_enabled", rawEngine == "agora")
            return BrandConfig(
                appName = json.optStr("app_name") ?: "ABOTALAL",
                tagline = json.optStr("tagline") ?: "منصة التواصل والمبدعين",
                logoUrl = json.optStr("logo_url") ?: "",
                primaryHex = json.optStr("primary_hex") ?: "#1565C0",
                secondaryHex = json.optStr("secondary_hex") ?: "#0D47A1",
                accentHex = json.optStr("accent_hex") ?: "#D32F2F",
                fontFamilyKey = json.optStr("font_family") ?: "cairo",
                customFontUrl = json.optStr("custom_font_url") ?: "",
                enableGradients = json.optBool("enable_gradients", true),
                enableWaves = json.optBool("enable_waves", true),
                enableGlass = json.optBool("enable_glass", true),
                activeCallEngine = if (rawEngine == "agora") "agora" else "livekit",
                livekitEnabled = lkEnabled,
                livekitUrl = json.optStr("livekit_url") ?: "wss://abotalal-jiwvr8he.livekit.cloud",
                livekitApiKey = json.optStr("livekit_api_key") ?: "",
                agoraEnabled = agEnabled,
                minDeposit = json.optDoubleSafe("min_deposit", 5.0),
                maxWithdrawal = json.optDoubleSafe("max_withdrawal", 5000.0)
            )
        }
    }
}

data class AppControlModel(
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "نقوم حالياً بأعمال صيانة مجدولة. سنعود قريباً.",
    val minVersion: String = "1.0.0",
    val latestVersion: String = "2.2.0",
    val forceUpdate: Boolean = false,
    val updateMessage: String = "يتوفر إصدار جديد من تطبيق ABOTALAL. يرجى التحديث للمتابعة.",
    val storeUrlAndroid: String? = null,
    val storeUrlIos: String? = null,
    val agoraAppId: String = "",
    val appName: String = "ABOTALAL",
    val currencySymbol: String = "$",
    val newsTickerEnabled: Boolean = true,
    val newsTickerText: String = "",
    val newsTickerLink: String = "",
    val brandConfig: BrandConfig = BrandConfig()
) {
    val livekitUrl: String get() = brandConfig.livekitUrl
    val livekitApiKey: String get() = brandConfig.livekitApiKey
    val livekitEnabled: Boolean get() = brandConfig.livekitEnabled
    val agoraEnabled: Boolean get() = brandConfig.agoraEnabled
    val activeCallEngine: String get() = brandConfig.activeCallEngine

    /** Returns "livekit", "agora", or "none" strictly honoring enabled flags without cross-requiring the other service. */
    fun resolvedActiveEngine(): String = when (brandConfig.activeCallEngine.lowercase()) {
        "livekit" -> when {
            brandConfig.livekitEnabled -> "livekit"
            brandConfig.agoraEnabled -> "agora"
            else -> "none"
        }
        "agora" -> when {
            brandConfig.agoraEnabled -> "agora"
            brandConfig.livekitEnabled -> "livekit"
            else -> "none"
        }
        else -> when {
            brandConfig.livekitEnabled -> "livekit"
            brandConfig.agoraEnabled -> "agora"
            else -> "none"
        }
    }

    companion object {
        fun fromJson(json: JSONObject): AppControlModel {
            val flags = json.optJSONObject("feature_flags")
            val brandObj = json.optJSONObject("brand_config") ?: flags?.optJSONObject("_brand")
            return AppControlModel(
                maintenanceMode = json.optBool("maintenance_mode"),
                maintenanceMessage = json.optStr("maintenance_message")
                    ?: "نقوم حالياً بأعمال صيانة مجدولة. سنعود قريباً.",
                minVersion = json.optStr("min_version") ?: "1.0.0",
                latestVersion = json.optStr("latest_version") ?: "2.2.0",
                forceUpdate = json.optBool("force_update"),
                updateMessage = json.optStr("update_message")
                    ?: "يتوفر إصدار جديد من تطبيق ABOTALAL. يرجى التحديث للمتابعة.",
                storeUrlAndroid = json.optStr("store_url_android"),
                storeUrlIos = json.optStr("store_url_ios"),
                agoraAppId = json.optStr("agora_app_id") ?: "",
                appName = json.optStr("app_name") ?: brandObj?.optStr("app_name") ?: "ABOTALAL",
                currencySymbol = json.optStr("currency_symbol") ?: "$",
                newsTickerEnabled = json.optBool("news_ticker_enabled", true),
                newsTickerText = json.optStr("news_ticker_text") ?: "",
                newsTickerLink = json.optStr("news_ticker_link") ?: "",
                brandConfig = BrandConfig.fromJson(brandObj)
            )
        }
    }
}

data class FeatureFlags(
    val liveStreaming: Boolean = true,
    val reelsSystem: Boolean = true,
    val groupsSystem: Boolean = true,
    val marketplaceSystem: Boolean = true,
    val pagesSystem: Boolean = true,
    val creatorCampaigns: Boolean = true,
    val watchSystem: Boolean = true,
    val chatSystem: Boolean = true,
    val newsTicker: Boolean = true,
    val countryFilter: Boolean = true,
    val walletSystem: Boolean = true,
    val badgeSystem: Boolean = true,
    val blogsSystem: Boolean = true,
    val eventsSystem: Boolean = true,
    val memoriesSystem: Boolean = true,
    val commonThingsSystem: Boolean = true,
    val savedPostsSystem: Boolean = true,
    val forumSystem: Boolean = true,
    val threadsSystem: Boolean = true,
    val fanPageJobsSystem: Boolean = true
) {
    fun toJson(preserveBrand: JSONObject? = null): JSONObject = JSONObject().apply {
        put("live_streaming", liveStreaming)
        put("reels_system", reelsSystem)
        put("groups_system", groupsSystem)
        put("marketplace_system", marketplaceSystem)
        put("pages_system", pagesSystem)
        put("creator_campaigns", creatorCampaigns)
        put("watch_system", watchSystem)
        put("chat_system", chatSystem)
        put("news_ticker", newsTicker)
        put("country_filter", countryFilter)
        put("wallet_system", walletSystem)
        put("badge_system", badgeSystem)
        put("blogs_system", blogsSystem)
        put("events_system", eventsSystem)
        put("memories_system", memoriesSystem)
        put("common_things_system", commonThingsSystem)
        put("saved_posts_system", savedPostsSystem)
        put("forum_system", forumSystem)
        put("threads_system", threadsSystem)
        put("fan_page_jobs_system", fanPageJobsSystem)
        if (preserveBrand != null) put("_brand", preserveBrand)
    }

    companion object {
        fun fromJson(json: JSONObject): FeatureFlags {
            fun flag(key: String, def: Boolean) = json.optBool(key, def)
            return FeatureFlags(
                liveStreaming = flag("live_streaming", true),
                reelsSystem = flag("reels_system", true),
                groupsSystem = flag("groups_system", true),
                marketplaceSystem = flag("marketplace_system", true),
                pagesSystem = flag("pages_system", true),
                creatorCampaigns = flag("creator_campaigns", true),
                watchSystem = flag("watch_system", true),
                chatSystem = flag("chat_system", true),
                newsTicker = flag("news_ticker", true),
                countryFilter = flag("country_filter", true),
                walletSystem = flag("wallet_system", true),
                badgeSystem = flag("badge_system", true),
                blogsSystem = flag("blogs_system", true),
                eventsSystem = flag("events_system", true),
                memoriesSystem = flag("memories_system", true),
                commonThingsSystem = flag("common_things_system", true),
                savedPostsSystem = flag("saved_posts_system", true),
                forumSystem = flag("forum_system", true),
                threadsSystem = flag("threads_system", true),
                fanPageJobsSystem = flag("fan_page_jobs_system", true)
            )
        }
    }
}

data class UserModel(
    val id: Int,
    val authUid: String? = null,
    val name: String,
    val username: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val avatar: String? = null,
    val coverPhoto: String? = null,
    val bio: String? = null,
    val location: String? = null,
    val work: String? = null,
    val education: String? = null,
    val website: String? = null,
    val gender: String? = null,
    val birthDate: String? = null,
    val country: String? = null,
    val state: String? = null,
    val city: String? = null,
    val zipCode: String? = null,
    val address: String? = null,
    val interests: List<String> = emptyList(),
    val isOnline: Boolean = false,
    val lastSeenAt: String? = null,
    val friendsCount: Int = 0,
    val followersCount: Int = 0,
    val followingCount: Int = 0,
    val role: String = "user", // user, creator, admin
    val profileType: String? = "user", // user, creator, business
    val isBanned: Boolean = false,
    val walletBalance: Double = 0.0,
    val businessStatus: String? = null,
    val businessName: String? = null,
    val kycStatus: String = "none",
    val equippedBadgeIcon: String? = null,
    val equippedBadgeName: String? = null,
    val notifyFriendRequests: Boolean = true,
    val notifyMessages: Boolean = true,
    val notifyComments: Boolean = true,
    val notifyLikes: Boolean = true,
    val notifyShares: Boolean = true,
    val notifyGroupActivity: Boolean = true,
    val notifyMentions: Boolean = true,
    val notifyEmail: Boolean = false,
    val privacyProfile: String = "public",
    val privacyPosts: String = "public",
    val privacyFriendsList: String = "public",
    val privacyPhotos: String = "public",
    val privacySearchVisible: Boolean = true,
    val privacyOnlineStatus: Boolean = true,
    val rawJson: String = "{}"
) {
    val isAdmin: Boolean get() = role == "admin"
    val isCreatorOrAdmin: Boolean get() = role == "admin" || role == "creator" || profileType == "creator"

    val avatarFullUrl: String
        get() = avatar?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(name)

    val coverFullUrl: String?
        get() = coverPhoto?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): UserModel {
            val badgeObj = json.optJSONObject("equipped_badge")
            return UserModel(
                id = json.optIntSafe("id"),
                authUid = json.optStr("auth_uid"),
                name = json.optStr("name") ?: "",
                username = json.optStr("username"),
                email = json.optStr("email"),
                phone = json.optStr("phone"),
                avatar = json.optStr("avatar") ?: json.optStr("avatar_url"),
                coverPhoto = json.optStr("cover_photo") ?: json.optStr("cover_url"),
                bio = json.optStr("bio"),
                location = json.optStr("location"),
                work = json.optStr("work"),
                education = json.optStr("education"),
                website = json.optStr("website"),
                gender = json.optStr("gender"),
                birthDate = json.optStr("birth_date"),
                country = json.optStr("country"),
                state = json.optStr("state"),
                city = json.optStr("city"),
                zipCode = json.optStr("zip_code"),
                address = json.optStr("address"),
                interests = run {
                    val arr = json.optJSONArray("interests")
                    if (arr != null) {
                        buildList {
                            for (i in 0 until arr.length()) {
                                arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                            }
                        }
                    } else {
                        json.optStr("interests")
                            ?.split(",", "،")
                            ?.map { it.trim() }
                            ?.filter { it.isNotBlank() }
                            ?: emptyList()
                    }
                },
                isOnline = json.optBool("is_online"),
                lastSeenAt = json.optStr("last_seen_at"),
                friendsCount = json.optIntSafe("friends_count"),
                followersCount = json.optIntSafe("followers_count"),
                followingCount = json.optIntSafe("following_count"),
                role = json.optStr("role") ?: "user",
                profileType = json.optStr("profile_type") ?: "user",
                isBanned = json.optBool("is_banned"),
                walletBalance = json.optDoubleSafe("wallet_balance"),
                businessStatus = json.optStr("business_status"),
                businessName = json.optStr("business_name"),
                kycStatus = json.optStr("kyc_status") ?: "none",
                equippedBadgeIcon = badgeObj?.optStr("icon_url")?.let { UrlUtils.getFullUrl(it) },
                equippedBadgeName = badgeObj?.optStr("name"),
                notifyFriendRequests = json.optBool("notify_friend_requests", true),
                notifyMessages = json.optBool("notify_messages", true),
                notifyComments = json.optBool("notify_comments", true),
                notifyLikes = json.optBool("notify_likes", true),
                notifyShares = json.optBool("notify_shares", true),
                notifyGroupActivity = json.optBool("notify_group_activity", true),
                notifyMentions = json.optBool("notify_mentions", true),
                notifyEmail = json.optBool("notify_email", false),
                privacyProfile = json.optStr("privacy_profile") ?: "public",
                privacyPosts = json.optStr("privacy_posts") ?: "public",
                privacyFriendsList = json.optStr("privacy_friends_list") ?: "public",
                privacyPhotos = json.optStr("privacy_photos") ?: "public",
                privacySearchVisible = json.optBool("privacy_search_visible", true),
                privacyOnlineStatus = json.optBool("privacy_online_status", true),
                rawJson = json.toString()
            )
        }
    }
}

data class PostMediaModel(
    val id: Int,
    val mediaUrl: String,
    val mediaType: String, // image, video, audio
    val fileName: String? = null
) {
    val fullUrl: String get() = UrlUtils.getFullUrl(mediaUrl)

    companion object {
        fun fromJson(json: JSONObject): PostMediaModel {
            return PostMediaModel(
                id = json.optIntSafe("id"),
                mediaUrl = json.optStr("media_url") ?: json.optStr("file_path") ?: "",
                mediaType = json.optStr("media_type") ?: json.optStr("type") ?: "image",
                fileName = json.optStr("file_name")
            )
        }
    }
}

data class CommentModel(
    val id: Int,
    val userId: Int,
    val content: String? = null,
    val mediaUrl: String? = null,
    val user: UserModel? = null,
    val likesCount: Int = 0,
    val userReaction: String? = null,
    val replies: List<CommentModel> = emptyList(),
    val createdAt: String? = null
) {
    companion object {
        fun fromJson(json: JSONObject): CommentModel {
            val userObj = json.optJSONObject("user") ?: json.optJSONObject("profiles")
            val repliesArr = json.optJSONArray("replies")
            val replies = mutableListOf<CommentModel>()
            if (repliesArr != null) {
                for (i in 0 until repliesArr.length()) {
                    repliesArr.optJSONObject(i)?.let { replies.add(fromJson(it)) }
                }
            }
            return CommentModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                content = json.optStr("content"),
                mediaUrl = json.optStr("media_url")?.let { UrlUtils.getFullUrl(it) },
                user = userObj?.let { UserModel.fromJson(it) },
                likesCount = json.optIntSafe("likes_count"),
                userReaction = json.optStr("user_reaction"),
                replies = replies,
                createdAt = json.optStr("created_at")
            )
        }
    }
}

data class PostModel(
    val id: Int,
    val userId: Int,
    val groupId: Int? = null,
    val fanPageId: Int? = null,
    val content: String? = null,
    val postType: String = "text",
    val privacy: String = "public",
    val backgroundColor: String? = null,
    val feeling: String? = null,
    val feelingAction: String? = null,
    val feelingValue: String? = null,
    val location: String? = null,
    val hashtags: List<String> = emptyList(),
    val taggedUserIds: List<Int> = emptyList(),
    val media: List<PostMediaModel> = emptyList(),
    val user: UserModel? = null,
    val groupName: String? = null,
    val fanPageName: String? = null,
    val fanPageSlug: String? = null,
    val sharedPost: PostModel? = null,
    val viewsCount: Int = 0,
    val likesCount: Int = 0,
    val commentsCount: Int = 0,
    val sharesCount: Int = 0,
    val userReaction: String? = null,
    val reactionSummary: Map<String, Int> = emptyMap(),
    val isSaved: Boolean = false,
    val isPinned: Boolean = false,
    val createdAt: String? = null,
    val createdAtHuman: String? = null,
    val linkPreviewTitle: String? = null,
    val linkPreviewDesc: String? = null,
    val linkPreviewImage: String? = null,
    val linkPreviewUrl: String? = null,
    val youtubeUrl: String? = null,
    val mentions: List<String> = emptyList()
) {
    val youtubeVideoId: String?
        get() = com.influx.app.ui.components.YouTubeHelper.extractVideoId(youtubeUrl)
            ?: com.influx.app.ui.components.YouTubeHelper.extractVideoId(linkPreviewUrl)
            ?: com.influx.app.ui.components.YouTubeHelper.extractVideoId(
                com.influx.app.ui.components.YouTubeHelper.extractFirstYouTubeUrl(content)
            )
    companion object {
        fun fromJson(json: JSONObject): PostModel {
            val mediaArr = json.optJSONArray("media") ?: json.optJSONArray("post_media")
            val mediaList = mutableListOf<PostMediaModel>()
            if (mediaArr != null) {
                for (i in 0 until mediaArr.length()) {
                    mediaArr.optJSONObject(i)?.let { mediaList.add(PostMediaModel.fromJson(it)) }
                }
            }
            val groupObj = json.optJSONObject("group") ?: json.optJSONObject("groups")
            val pageObj = json.optJSONObject("fan_page") ?: json.optJSONObject("fan_pages") ?: json.optJSONObject("fanPage")
            val sharedObj = json.optJSONObject("shared_post") ?: json.optJSONObject("sharedPost")
            val linkObj = json.optJSONObject("link_preview")

            val hashtagsArr = json.optJSONArray("hashtags")
            val hashtagList = mutableListOf<String>()
            if (hashtagsArr != null) {
                for (i in 0 until hashtagsArr.length()) {
                    val t = hashtagsArr.optString(i).trim()
                    if (t.isNotBlank()) hashtagList.add(t)
                }
            }

            val taggedArr = json.optJSONArray("tagged_user_ids")
            val taggedList = mutableListOf<Int>()
            if (taggedArr != null) {
                for (i in 0 until taggedArr.length()) {
                    val uid = taggedArr.optInt(i)
                    if (uid > 0) taggedList.add(uid)
                }
            }

            val summaryObj = json.optJSONObject("reaction_summary")
            val summaryMap = mutableMapOf<String, Int>()
            if (summaryObj != null) {
                val keys = summaryObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = summaryObj.optInt(k, 0)
                    if (v > 0) summaryMap[k] = v
                }
            }

            val feelingAction = json.optStr("feeling_action")
            val feelingValue = json.optStr("feeling_value")
            val feelingCombined = json.optStr("feeling") ?: listOfNotNull(feelingAction, feelingValue)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .takeIf { it.isNotBlank() }

            return PostModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                groupId = if (json.has("group_id") && !json.isNull("group_id")) json.optIntSafe("group_id") else null,
                fanPageId = if (json.has("fan_page_id") && !json.isNull("fan_page_id")) json.optIntSafe("fan_page_id") else null,
                content = json.optStr("content"),
                postType = json.optStr("post_type") ?: "text",
                privacy = json.optStr("privacy") ?: "public",
                backgroundColor = json.optStr("background_color") ?: json.optStr("bg_color"),
                feeling = feelingCombined,
                feelingAction = feelingAction,
                feelingValue = feelingValue,
                location = json.optStr("location"),
                hashtags = hashtagList,
                taggedUserIds = taggedList,
                media = mediaList,
                user = (json.optJSONObject("user") ?: json.optJSONObject("profiles"))?.let { UserModel.fromJson(it) },
                groupName = groupObj?.optStr("name"),
                fanPageName = pageObj?.optStr("name"),
                fanPageSlug = pageObj?.optStr("slug"),
                sharedPost = sharedObj?.let { fromJson(it) },
                viewsCount = json.optIntSafe("views_count"),
                likesCount = json.optIntSafe("likes_count"),
                commentsCount = json.optIntSafe("comments_count"),
                sharesCount = json.optIntSafe("shares_count"),
                userReaction = json.optStr("user_reaction"),
                reactionSummary = summaryMap,
                isSaved = json.optBool("is_saved"),
                isPinned = json.optBool("is_pinned"),
                createdAt = json.optStr("created_at"),
                createdAtHuman = json.optStr("created_at_human") ?: formatHumanTime(json.optStr("created_at")),
                linkPreviewTitle = linkObj?.optStr("title") ?: json.optStr("link_title"),
                linkPreviewDesc = linkObj?.optStr("description") ?: json.optStr("link_description"),
                linkPreviewImage = linkObj?.optStr("image") ?: json.optStr("link_image"),
                linkPreviewUrl = linkObj?.optStr("url") ?: json.optStr("link_url"),
                youtubeUrl = json.optStr("youtube_url")
                    ?: com.influx.app.ui.components.YouTubeHelper.extractFirstYouTubeUrl(json.optStr("content")),
                mentions = buildList {
                    val mArr = json.optJSONArray("mentions")
                    if (mArr != null) {
                        for (i in 0 until mArr.length()) {
                            val m = mArr.optString(i).trim()
                            if (m.isNotBlank()) add(m)
                        }
                    }
                }
            )
        }

        private fun formatHumanTime(iso: String?): String? {
            if (iso.isNullOrBlank()) return null
            return iso.replace("T", " ").substringBefore(".").substringBefore("+")
        }
    }
}

data class StoryModel(
    val id: Int,
    val userId: Int,
    val type: String = "image",
    val mediaUrl: String? = null,
    val content: String? = null,
    val bgColor: String? = null,
    val fontStyle: String? = null,
    val privacy: String = "public",
    val createdAt: String? = null,
    val expiresAt: String? = null,
    val isViewed: Boolean = false,
    val viewsCount: Int = 0
) {
    val fullMediaUrl: String? get() = mediaUrl?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): StoryModel {
            return StoryModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                type = json.optStr("type") ?: "image",
                mediaUrl = json.optStr("media_url"),
                content = json.optStr("content"),
                bgColor = json.optStr("bg_color"),
                fontStyle = json.optStr("font_style"),
                privacy = json.optStr("privacy") ?: "public",
                createdAt = json.optStr("created_at"),
                expiresAt = json.optStr("expires_at"),
                isViewed = json.optBool("is_viewed"),
                viewsCount = json.optIntSafe("views_count")
            )
        }
    }
}

data class StoryGroup(
    val user: UserModel,
    val stories: List<StoryModel>,
    val hasUnseen: Boolean = true
) {
    companion object {
        fun fromJson(json: JSONObject): StoryGroup {
            val userObj = json.optJSONObject("user") ?: json
            val user = UserModel.fromJson(userObj)
            val arr = json.optJSONArray("stories")
            val stories = mutableListOf<StoryModel>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { stories.add(StoryModel.fromJson(it)) }
                }
            }
            val unseen = json.optBool("has_unseen", stories.any { !it.isViewed })
            return StoryGroup(user = user, stories = stories, hasUnseen = unseen)
        }
    }
}

data class LiveStreamModel(
    val id: Int,
    val uuid: String,
    val postId: Int? = null,
    val channelName: String,
    val title: String,
    val description: String? = null,
    val category: String = "general",
    val thumbnailUrl: String = "",
    val status: String = "live",
    val isPaid: Boolean = false,
    val entryFee: Double = 0.0,
    val isUnlocked: Boolean = true,
    val viewerCount: Int = 0,
    val peakViewerCount: Int = 0,
    val durationSeconds: Int = 0,
    val durationLabel: String = "0s",
    val totalReactionsCount: Int = 0,
    val eventsCount: Int = 0,
    val totalEarnings: Double = 0.0,
    val broadcasterName: String = "Streamer",
    val broadcasterAvatar: String = "",
    val broadcasterVerified: Boolean = false,
    val userId: Int = 0,
    val currencySymbol: String? = null
) {
    val isLive: Boolean get() = status == "live"
    val fullThumbnailUrl: String get() = UrlUtils.getFullUrl(thumbnailUrl)
    val fullBroadcasterAvatar: String
        get() = broadcasterAvatar.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(broadcasterName)

    companion object {
        fun fromJson(json: JSONObject): LiveStreamModel {
            val host = json.optJSONObject("user") ?: json.optJSONObject("profiles")
            val hostName = json.optStr("broadcaster_name") ?: host?.optStr("name") ?: "مبدع"
            val hostAvatar = json.optStr("broadcaster_avatar") ?: host?.optStr("avatar") ?: ""
            val hostVerified = json.optBool("broadcaster_verified") || (host?.optStr("kyc_status") == "approved")
            return LiveStreamModel(
                id = json.optIntSafe("id"),
                uuid = json.optStr("uuid") ?: "",
                postId = if (json.has("post_id") && !json.isNull("post_id")) json.optIntSafe("post_id") else null,
                channelName = json.optStr("channel_name") ?: "",
                title = json.optStr("title") ?: "بث مباشر",
                description = json.optStr("description"),
                category = json.optStr("category") ?: "general",
                thumbnailUrl = json.optStr("thumbnail_url") ?: "",
                status = json.optStr("status") ?: "live",
                isPaid = json.optBool("is_paid"),
                entryFee = json.optDoubleSafe("entry_fee"),
                isUnlocked = if (json.has("is_unlocked") && !json.isNull("is_unlocked")) json.optBool("is_unlocked", true) else true,
                viewerCount = json.optIntSafe("viewer_count", 1),
                peakViewerCount = json.optIntSafe("peak_viewer_count", 1),
                durationSeconds = json.optIntSafe("duration_seconds"),
                durationLabel = json.optStr("duration_label") ?: "مباشر",
                totalReactionsCount = json.optIntSafe("total_reactions_count"),
                eventsCount = json.optIntSafe("events_count"),
                totalEarnings = json.optDoubleSafe("total_earnings"),
                broadcasterName = hostName,
                broadcasterAvatar = hostAvatar,
                broadcasterVerified = hostVerified,
                userId = json.optIntSafe("user_id"),
                currencySymbol = json.optStr("currency_symbol")
            )
        }
    }
}

data class AdModel(
    val id: Int,
    val title: String,
    val description: String? = null,
    val imageUrl: String? = null,
    val targetUrl: String? = null,
    val advertiserName: String? = null,
    val ctaText: String = "اعرف المزيد",
    val placement: String = "feed"
) {
    companion object {
        fun fromJson(json: JSONObject): AdModel {
            return AdModel(
                id = json.optIntSafe("id"),
                title = json.optStr("title") ?: json.optStr("name") ?: "إعلان ممول",
                description = json.optStr("description") ?: json.optStr("content"),
                imageUrl = (json.optStr("image_url") ?: json.optStr("media_url"))?.let { UrlUtils.getFullUrl(it) },
                targetUrl = json.optStr("target_url") ?: json.optStr("url"),
                advertiserName = json.optStr("advertiser_name") ?: json.optStr("brand_name"),
                ctaText = json.optStr("cta_text") ?: "اعرف المزيد",
                placement = json.optStr("placement") ?: "feed"
            )
        }
    }
}

data class AdminWalletOverview(
    val totalBalance: Double = 0.0,
    val totalCredits: Double = 0.0,
    val totalDebits: Double = 0.0,
    val pendingDepositsCount: Int = 0,
    val pendingDepositsAmount: Double = 0.0,
    val currencySymbol: String = "$"
)

data class DepositRequestItem(
    val id: Int,
    val userId: Int,
    val userName: String,
    val userAvatar: String? = null,
    val amount: Double,
    val gateway: String,
    val referenceNote: String? = null,
    val status: String, // pending, completed, rejected
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): DepositRequestItem {
            val u = json.optJSONObject("user") ?: json.optJSONObject("profiles")
            return DepositRequestItem(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                userName = u?.optStr("name") ?: json.optStr("user_name") ?: "مستخدم",
                userAvatar = u?.optStr("avatar")?.let { UrlUtils.getFullUrl(it) },
                amount = json.optDoubleSafe("amount"),
                gateway = json.optStr("gateway") ?: "تحويل بنكي",
                referenceNote = json.optStr("reference_note") ?: json.optStr("note") ?: json.optStr("uuid"),
                status = json.optStr("status") ?: "pending",
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class AdminWalletLogRow(
    val id: Int,
    val userId: Int,
    val userName: String,
    val type: String,
    val amount: Double,
    val action: String,
    val description: String?,
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): AdminWalletLogRow {
            val u = json.optJSONObject("user") ?: json.optJSONObject("profiles")
            return AdminWalletLogRow(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                userName = u?.optStr("name") ?: "مستخدم #${json.optIntSafe("user_id")}",
                type = json.optStr("type") ?: "credit",
                amount = json.optDoubleSafe("amount"),
                action = json.optStr("action") ?: "",
                description = json.optStr("description"),
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class LiveKitTestResult(
    val reachable: Boolean,
    val httpCode: Int,
    val latencyMs: Long,
    val message: String
)

sealed class FeedItem {
    data class PostItem(val post: PostModel) : FeedItem()
    data class ReelsCarouselItem(val reels: List<PostModel>) : FeedItem()
    data class SuggestedUsersItem(val users: List<UserModel>) : FeedItem()
    data class SuggestedGroupsItem(val groups: List<GroupModel>) : FeedItem()
    data class SuggestedPagesItem(val pages: List<FanPageModel>) : FeedItem()
    data class SuggestedProductsItem(val products: List<ProductModel>) : FeedItem()
    data class AdFeedItem(val ad: AdModel) : FeedItem()
    data class LiveStreamsItem(val streams: List<LiveStreamModel>) : FeedItem()
}

data class CountryItem(
    val code: String,
    val name: String,
    val flag: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): CountryItem {
            return CountryItem(
                code = json.optStr("code") ?: json.optStr("country_code") ?: json.optStr("name") ?: "",
                name = json.optStr("name") ?: json.optStr("country") ?: "",
                flag = json.optStr("flag") ?: ""
            )
        }
    }
}

data class NewsTickerState(
    val enabled: Boolean = false,
    val type: String = "custom",
    val text: String = "",
    val link: String = "",
    val blogItems: List<Pair<String, String>> = emptyList()
)

data class CustomPageItem(
    val id: Int,
    val title: String,
    val slug: String,
    val content: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): CustomPageItem {
            return CustomPageItem(
                id = json.optIntSafe("id"),
                title = json.optStr("title") ?: "",
                slug = json.optStr("slug") ?: "",
                content = json.optStr("content") ?: json.optStr("body") ?: ""
            )
        }
    }
}

// =========================================================================
// New AbuTalal Models: Hashtags, Creator Dashboard, Admin, Live, Calls
// =========================================================================

data class HashtagItem(
    val tag: String,
    val postsCount: Int = 0
) {
    companion object {
        fun fromJson(json: JSONObject): HashtagItem = HashtagItem(
            tag = json.optStr("tag") ?: "",
            postsCount = json.optIntSafe("posts_count", 1)
        )
    }
}

data class LinkMetadata(
    val url: String,
    val title: String,
    val description: String = "",
    val imageUrl: String = ""
)

data class PlaceSuggestion(
    val displayName: String,
    val city: String = "",
    val country: String = ""
)

data class CreatorDashboardData(
    val totalViews: Int = 0,
    val totalReach: Int = 0,
    val totalInteractions: Int = 0,
    val totalPosts: Int = 0,
    val followersCount: Int = 0,
    val walletBalance: Double = 0.0,
    val kycStatus: String = "none",
    val role: String = "user",
    val chartLabels: List<String> = listOf("السبت", "الأحد", "الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة"),
    val chartViews: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0),
    val chartReach: List<Int> = listOf(0, 0, 0, 0, 0, 0, 0),
    val topPosts: List<PostModel> = emptyList()
)

data class AdminOverviewStats(
    val usersCount: Int = 0,
    val creatorsCount: Int = 0,
    val postsCount: Int = 0,
    val liveStreamsCount: Int = 0,
    val pendingReportsCount: Int = 0,
    val pendingKycCount: Int = 0
)

data class ReportItem(
    val id: Int,
    val reporterName: String,
    val postId: Int?,
    val postContent: String?,
    val reason: String,
    val details: String?,
    val status: String,
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): ReportItem {
            val reporter = json.optJSONObject("reporter") ?: json.optJSONObject("profiles")
            val post = json.optJSONObject("post") ?: json.optJSONObject("posts")
            return ReportItem(
                id = json.optIntSafe("id"),
                reporterName = reporter?.optStr("name") ?: "مستخدم",
                postId = if (json.has("post_id") && !json.isNull("post_id")) json.optIntSafe("post_id") else null,
                postContent = post?.optStr("content"),
                reason = json.optStr("reason") ?: "",
                details = json.optStr("details"),
                status = json.optStr("status") ?: "pending",
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class LiveCommentModel(
    val id: Int,
    val userId: Int,
    val userName: String,
    val userAvatar: String,
    val content: String,
    val isGift: Boolean = false,
    val giftAmount: Double = 0.0,
    val createdAt: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): LiveCommentModel {
            val user = json.optJSONObject("user") ?: json.optJSONObject("profiles")
            val name = user?.optStr("name") ?: "مشاهد"
            return LiveCommentModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                userName = name,
                userAvatar = user?.optStr("avatar")?.let { UrlUtils.getFullUrl(it) }
                    ?: UrlUtils.avatarFallbackUrl(name),
                content = json.optStr("content") ?: "",
                isGift = json.optBool("is_gift"),
                giftAmount = json.optDoubleSafe("gift_amount"),
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class IncomingCallModel(
    val id: Int,
    val callerId: Int,
    val calleeId: Int,
    val callerName: String,
    val callerAvatar: String,
    val channelName: String,
    val callType: String, // audio or video
    val status: String
) {
    companion object {
        fun fromJson(json: JSONObject): IncomingCallModel {
            val caller = json.optJSONObject("caller") ?: json.optJSONObject("profiles")
            val name = caller?.optStr("name") ?: "متصل"
            return IncomingCallModel(
                id = json.optIntSafe("id"),
                callerId = json.optIntSafe("caller_id"),
                calleeId = json.optIntSafe("callee_id"),
                callerName = name,
                callerAvatar = caller?.optStr("avatar")?.let { UrlUtils.getFullUrl(it) }
                    ?: UrlUtils.avatarFallbackUrl(name),
                channelName = json.optStr("channel_name") ?: "",
                callType = json.optStr("call_type") ?: "audio",
                status = json.optStr("status") ?: "ringing"
            )
        }
    }
}

fun JSONArray.toUserList(): List<UserModel> {
    val out = mutableListOf<UserModel>()
    for (i in 0 until length()) {
        optJSONObject(i)?.let { out.add(UserModel.fromJson(it)) }
    }
    return out
}
