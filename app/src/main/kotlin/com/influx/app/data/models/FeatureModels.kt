package com.influx.app.data.models

import com.influx.app.utils.UrlUtils
import org.json.JSONObject

data class GroupModel(
    val id: Int,
    val name: String,
    val slug: String = "",
    val description: String? = null,
    val avatar: String? = null,
    val coverPhoto: String? = null,
    val privacy: String = "public",
    val memberCount: Int = 0,
    val isMember: Boolean = false,
    val role: String? = null,
    val creatorId: Int? = null
) {
    val fullAvatar: String
        get() = avatar?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(name)

    val fullCover: String?
        get() = coverPhoto?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): GroupModel {
            return GroupModel(
                id = json.optIntSafe("id"),
                name = json.optStr("name") ?: "",
                slug = json.optStr("slug") ?: "",
                description = json.optStr("description"),
                avatar = json.optStr("avatar"),
                coverPhoto = json.optStr("cover_photo"),
                privacy = json.optStr("privacy") ?: "public",
                memberCount = json.optIntSafe("member_count"),
                isMember = json.optBool("is_member"),
                role = json.optStr("role"),
                creatorId = if (json.has("creator_id") && !json.isNull("creator_id")) json.optIntSafe("creator_id") else null
            )
        }
    }
}

data class FanPageCategoryModel(
    val id: Int,
    val name: String,
    val slug: String = "",
    val icon: String? = null
) {
    companion object {
        fun fromJson(json: JSONObject): FanPageCategoryModel {
            return FanPageCategoryModel(
                id = json.optIntSafe("id"),
                name = json.optStr("name") ?: "",
                slug = json.optStr("slug") ?: "",
                icon = json.optStr("icon")
            )
        }
    }
}

data class FanPageModel(
    val id: Int,
    val name: String,
    val slug: String,
    val bio: String? = null,
    val description: String? = null,
    val avatar: String? = null,
    val coverPhoto: String? = null,
    val website: String? = null,
    val location: String? = null,
    val ctaButtonType: String = "message",
    val ctaButtonUrl: String? = null,
    val isVerified: Boolean = false,
    val followersCount: Int = 0,
    val postsCount: Int = 0,
    val averageRating: Double = 5.0,
    val isFollowing: Boolean = false,
    val canManage: Boolean = false,
    val categoryName: String? = null
) {
    val fullAvatar: String
        get() = avatar?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(name)

    val fullCover: String?
        get() = coverPhoto?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): FanPageModel {
            val catObj = json.optJSONObject("category")
            val catStr = catObj?.optStr("name") ?: json.optStr("category")
            return FanPageModel(
                id = json.optIntSafe("id"),
                name = json.optStr("name") ?: "",
                slug = json.optStr("slug") ?: "",
                bio = json.optStr("bio"),
                description = json.optStr("description"),
                avatar = json.optStr("avatar_url") ?: json.optStr("avatar"),
                coverPhoto = json.optStr("cover_url") ?: json.optStr("cover_photo"),
                website = json.optStr("website"),
                location = json.optStr("location"),
                ctaButtonType = json.optStr("cta_button_type") ?: "message",
                ctaButtonUrl = json.optStr("cta_button_url"),
                isVerified = json.optBool("is_verified"),
                followersCount = json.optIntSafe("followers_count"),
                postsCount = json.optIntSafe("posts_count"),
                averageRating = if (json.has("rating") && !json.isNull("rating")) json.optDoubleSafe("rating", 5.0)
                else json.optDoubleSafe("average_rating", 5.0),
                isFollowing = json.optBool("is_following") || json.optBool("is_followed"),
                canManage = json.optBool("can_manage"),
                categoryName = catStr
            )
        }
    }
}

data class ProductMediaModel(
    val id: Int,
    val fileUrl: String,
    val isPrimary: Boolean = false
) {
    val fullUrl: String get() = UrlUtils.getFullUrl(fileUrl)

    companion object {
        fun fromJson(json: JSONObject): ProductMediaModel = ProductMediaModel(
            id = json.optIntSafe("id"),
            fileUrl = json.optStr("file_url") ?: "",
            isPrimary = json.optBool("is_primary")
        )
    }
}

data class CategoryModel(
    val id: Int,
    val name: String,
    val slug: String = "",
    val icon: String? = null
) {
    companion object {
        fun fromJson(json: JSONObject): CategoryModel = CategoryModel(
            id = json.optIntSafe("id"),
            name = json.optStr("name") ?: "",
            slug = json.optStr("slug") ?: "",
            icon = json.optStr("icon")
        )
    }
}

data class ProductModel(
    val id: Int,
    val title: String,
    val slug: String = "",
    val description: String? = null,
    val price: Double = 0.0,
    val currency: String = "$",
    val formattedPriceRaw: String? = null,
    val location: String? = null,
    val condition: String = "new",
    val status: String = "available",
    val categoryId: Int = 0,
    val userId: Int = 0,
    val primaryImageUrl: String? = null,
    val media: List<ProductMediaModel> = emptyList(),
    val sellerName: String? = null,
    val sellerUsername: String? = null,
    val sellerAvatar: String? = null,
    val sellerId: Int = 0,
    val categoryName: String? = null,
    val isSaved: Boolean = false,
    val createdAt: String = ""
) {
    val fullPrimaryImage: String?
        get() = (primaryImageUrl ?: media.firstOrNull()?.fileUrl)
            ?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    val formattedPrice: String
        get() = formattedPriceRaw?.takeIf { it.isNotBlank() } ?: "$currency${String.format("%.2f", price)}"

    val conditionLabel: String
        get() = when (condition) {
            "new" -> "Brand New"
            "used_like_new" -> "Used - Like New"
            "used_good" -> "Used - Good"
            "used_fair" -> "Used - Fair"
            else -> condition
        }

    companion object {
        fun fromJson(json: JSONObject): ProductModel {
            val mediaArr = json.optJSONArray("media")
            val mediaList = mutableListOf<ProductMediaModel>()
            if (mediaArr != null) {
                for (i in 0 until mediaArr.length()) {
                    mediaArr.optJSONObject(i)?.let { mediaList.add(ProductMediaModel.fromJson(it)) }
                }
            }
            val sellerObj = json.optJSONObject("seller")
            val catObj = json.optJSONObject("category")
            return ProductModel(
                id = json.optIntSafe("id"),
                title = json.optStr("title") ?: "",
                slug = json.optStr("slug") ?: "",
                description = json.optStr("description"),
                price = json.optDoubleSafe("price"),
                currency = json.optStr("currency") ?: "$",
                formattedPriceRaw = json.optStr("formatted_price"),
                location = json.optStr("location"),
                condition = json.optStr("condition") ?: "new",
                status = json.optStr("status") ?: "available",
                categoryId = json.optIntSafe("category_id"),
                userId = json.optIntSafe("user_id"),
                primaryImageUrl = json.optStr("primary_image_url"),
                media = mediaList,
                sellerName = sellerObj?.optStr("name"),
                sellerUsername = sellerObj?.optStr("username"),
                sellerAvatar = sellerObj?.optStr("avatar_url")?.let { UrlUtils.getFullUrl(it) },
                sellerId = sellerObj?.optIntSafe("id") ?: json.optIntSafe("user_id"),
                categoryName = catObj?.optStr("name"),
                isSaved = json.optBool("is_saved"),
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class CreatorModel(
    val id: Int,
    val name: String,
    val username: String? = null,
    val avatar: String? = null,
    val bio: String? = null,
    val work: String? = null,
    val profileType: String = "creator",
    val followersCount: Int = 0,
    val postsCount: Int = 0,
    val relation: String = "none"
) {
    val fullAvatar: String
        get() = avatar?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(name)

    companion object {
        fun fromJson(json: JSONObject): CreatorModel {
            val stats = json.optJSONObject("stats")
            return CreatorModel(
                id = json.optIntSafe("id"),
                name = json.optStr("name") ?: "",
                username = json.optStr("username"),
                avatar = json.optStr("avatar"),
                bio = json.optStr("bio"),
                work = json.optStr("work"),
                profileType = json.optStr("profile_type") ?: "creator",
                followersCount = stats?.optIntSafe("followers_count") ?: 0,
                postsCount = stats?.optIntSafe("posts_count") ?: 0,
                relation = json.optStr("relation") ?: "none"
            )
        }
    }
}

data class CampaignModel(
    val id: Int,
    val userId: Int,
    val title: String,
    val description: String? = null,
    val niche: String? = null,
    val type: String = "campaign", // campaign, portfolio, collab
    val budgetFrom: Double? = null,
    val budgetTo: Double? = null,
    val platforms: List<String> = emptyList(),
    val mediaType: String = "none",
    val status: String = "active",
    val createdAt: String? = null,
    val user: UserModel? = null,
    val mediaUrls: List<String> = emptyList(),
    val brandName: String? = null,
    val objective: String = "awareness", // awareness, traffic, engagement, conversion
    val placement: String = "feed",      // feed, stories, reels, banner
    val dailyBudget: Double? = null,
    val targetCountry: String = "all",
    val ctaText: String = "اعرف المزيد",
    val targetUrl: String? = null,
    val impressionsCount: Int = 0,
    val clicksCount: Int = 0,
    val spendAmount: Double = 0.0,
    val durationDays: Int = 7
) {
    val ctrPercent: Double
        get() = if (impressionsCount > 0) (clicksCount.toDouble() / impressionsCount.toDouble()) * 100.0 else 0.0

    companion object {
        fun fromJson(json: JSONObject): CampaignModel {
            val platArr = json.optJSONArray("platforms")
            val plats = mutableListOf<String>()
            if (platArr != null) {
                for (i in 0 until platArr.length()) {
                    platArr.optString(i).takeIf { it.isNotBlank() }?.let { plats.add(it) }
                }
            }
            val mediaArr = json.optJSONArray("media")
            val media = mutableListOf<String>()
            if (mediaArr != null) {
                for (i in 0 until mediaArr.length()) {
                    mediaArr.optJSONObject(i)?.optStr("file_path")?.let {
                        media.add(UrlUtils.getFullUrl(it))
                    }
                }
            }
            val directMedia = json.optStr("media_url") ?: json.optStr("image_url")
            if (!directMedia.isNullOrBlank() && media.isEmpty()) {
                media.add(UrlUtils.getFullUrl(directMedia))
            }
            return CampaignModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                title = json.optStr("title") ?: "",
                description = json.optStr("description"),
                niche = json.optStr("niche"),
                type = json.optStr("type") ?: "campaign",
                budgetFrom = if (json.has("budget_from") && !json.isNull("budget_from")) json.optDoubleSafe("budget_from") else null,
                budgetTo = if (json.has("budget_to") && !json.isNull("budget_to")) json.optDoubleSafe("budget_to") else null,
                platforms = plats,
                mediaType = json.optStr("media_type") ?: "none",
                status = json.optStr("status") ?: "active",
                createdAt = json.optStr("created_at"),
                user = (json.optJSONObject("user") ?: json.optJSONObject("profiles"))?.let { UserModel.fromJson(it) },
                mediaUrls = media,
                brandName = json.optStr("brand_name") ?: json.optJSONObject("user")?.optStr("name"),
                objective = json.optStr("objective") ?: "awareness",
                placement = json.optStr("placement") ?: "feed",
                dailyBudget = if (json.has("daily_budget") && !json.isNull("daily_budget")) json.optDoubleSafe("daily_budget") else null,
                targetCountry = json.optStr("target_country") ?: "all",
                ctaText = json.optStr("cta_text") ?: "اعرف المزيد",
                targetUrl = json.optStr("target_url"),
                impressionsCount = json.optIntSafe("impressions_count"),
                clicksCount = json.optIntSafe("clicks_count"),
                spendAmount = json.optDoubleSafe("spend_amount"),
                durationDays = json.optIntSafe("duration_days", 7)
            )
        }
    }
}

data class BlogModel(
    val id: Int,
    val title: String,
    val slug: String,
    val excerpt: String? = null,
    val content: String? = null,
    val category: String? = null,
    val status: String = "published",
    val featuredImage: String? = null,
    val viewsCount: Int = 0,
    val readingTime: Int = 1,
    val publishedAtHuman: String? = null,
    val authorName: String? = null,
    val authorAvatar: String? = null
) {
    val fullFeaturedImage: String?
        get() = featuredImage?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): BlogModel {
            val author = json.optJSONObject("author")
            return BlogModel(
                id = json.optIntSafe("id"),
                title = json.optStr("title") ?: "",
                slug = json.optStr("slug") ?: "",
                excerpt = json.optStr("excerpt"),
                content = json.optStr("content"),
                category = json.optStr("category"),
                status = json.optStr("status") ?: "published",
                featuredImage = json.optStr("featured_image"),
                viewsCount = json.optIntSafe("views_count"),
                readingTime = json.optIntSafe("reading_time", 1),
                publishedAtHuman = json.optStr("published_at_human") ?: json.optStr("published_at_formatted") ?: json.optStr("created_at"),
                authorName = author?.optStr("name"),
                authorAvatar = author?.optStr("avatar")?.let { UrlUtils.getFullUrl(it) }
            )
        }
    }
}

data class EventModel(
    val id: Int,
    val name: String,
    val description: String? = null,
    val type: String = "in_person",
    val category: String? = null,
    val startDateFormatted: String? = null,
    val startTimeFormatted: String? = null,
    val location: String? = null,
    val link: String? = null,
    val coverImage: String? = null,
    val status: String = "upcoming",
    val isPaid: Boolean = false,
    val ticketPrice: Double = 0.0,
    val currencySymbol: String = "$",
    val goingCount: Int = 0,
    val interestedCount: Int = 0,
    val userStatus: String? = null,
    val hostName: String? = null
) {
    val fullCoverImage: String?
        get() = coverImage?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): EventModel {
            val host = json.optJSONObject("host")
            return EventModel(
                id = json.optIntSafe("id"),
                name = json.optStr("name") ?: "",
                description = json.optStr("description"),
                type = json.optStr("type") ?: "in_person",
                category = json.optStr("category"),
                startDateFormatted = json.optStr("start_date_formatted") ?: json.optStr("start_date"),
                startTimeFormatted = json.optStr("start_time_formatted"),
                location = json.optStr("location"),
                link = json.optStr("link"),
                coverImage = json.optStr("cover_image"),
                status = json.optStr("status") ?: "upcoming",
                isPaid = json.optBool("is_paid"),
                ticketPrice = json.optDoubleSafe("ticket_price"),
                currencySymbol = json.optStr("currency_symbol") ?: "$",
                goingCount = json.optIntSafe("going_count"),
                interestedCount = json.optIntSafe("interested_count"),
                userStatus = json.optStr("user_status"),
                hostName = host?.optStr("name")
            )
        }
    }
}

data class ConversationModel(
    val id: Int,
    val kind: String = "direct", // direct or room
    val roomType: String? = null,
    val title: String,
    val avatar: String,
    val otherUserId: Int = 0,
    val isOnline: Boolean = false,
    val lastMessageText: String? = null,
    val lastMessageTime: String = "",
    val unreadCount: Int = 0,
    val status: String = "inbox"
) {
    companion object {
        fun fromJson(json: JSONObject): ConversationModel {
            val kind = json.optStr("kind") ?: "direct"
            val last = json.optJSONObject("last_message")
            val lastBody = when {
                last == null -> null
                !last.optStr("body").isNullOrBlank() -> last.optStr("body")
                !last.optStr("attachment_type").isNullOrBlank() -> "[${last.optStr("attachment_type")}]"
                else -> null
            }
            val lastTime = last?.optStr("time") ?: ""

            if (kind == "room") {
                val title = json.optStr("title") ?: "Room"
                val av = json.optStr("avatar")?.let { UrlUtils.getFullUrl(it) }
                    ?: UrlUtils.avatarFallbackUrl(title)
                return ConversationModel(
                    id = json.optIntSafe("id"),
                    kind = "room",
                    roomType = json.optStr("room_type"),
                    title = title,
                    avatar = av,
                    lastMessageText = lastBody,
                    lastMessageTime = lastTime,
                    unreadCount = json.optIntSafe("unread_count"),
                    status = "inbox"
                )
            }
            val userObj = json.optJSONObject("user") ?: JSONObject()
            val name = userObj.optStr("name") ?: "User"
            val av = userObj.optStr("avatar")?.let { UrlUtils.getFullUrl(it) }
                ?: UrlUtils.avatarFallbackUrl(name)
            return ConversationModel(
                id = json.optIntSafe("id"),
                kind = "direct",
                title = name,
                avatar = av,
                otherUserId = userObj.optIntSafe("id"),
                isOnline = userObj.optBool("is_online"),
                lastMessageText = lastBody,
                lastMessageTime = lastTime,
                unreadCount = json.optIntSafe("unread_count"),
                status = json.optStr("status") ?: "inbox"
            )
        }
    }
}

data class ChatMessageModel(
    val id: Int,
    val body: String? = null,
    val senderId: Int = 0,
    val isMine: Boolean = false,
    val senderName: String = "",
    val senderAvatar: String = "",
    val attachment: String? = null,
    val attachmentType: String? = null,
    val isRead: Boolean = false,
    val time: String = "",
    val date: String = "",
    val isDeleted: Boolean = false
) {
    val fullAttachment: String?
        get() = attachment?.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }

    companion object {
        fun fromJson(json: JSONObject): ChatMessageModel {
            return ChatMessageModel(
                id = json.optIntSafe("id"),
                body = json.optStr("body"),
                senderId = json.optIntSafe("sender_id"),
                isMine = json.optBool("is_mine"),
                senderName = json.optStr("sender_name") ?: "",
                senderAvatar = json.optStr("sender_avatar")?.let { UrlUtils.getFullUrl(it) } ?: "",
                attachment = json.optStr("attachment"),
                attachmentType = json.optStr("attachment_type"),
                isRead = json.optBool("is_read"),
                time = json.optStr("time") ?: "",
                date = json.optStr("date") ?: "",
                isDeleted = json.optBool("is_deleted")
            )
        }
    }
}

data class NotificationModel(
    val id: Int,
    val type: String,
    val message: String,
    val actorName: String,
    val actorAvatar: String,
    val actorUsername: String? = null,
    val isUnread: Boolean = false,
    val time: String = "",
    val postId: Int? = null,
    val groupId: Int? = null,
    val userId: Int? = null
) {
    val fullActorAvatar: String
        get() = actorAvatar.takeIf { it.isNotBlank() }?.let { UrlUtils.getFullUrl(it) }
            ?: UrlUtils.avatarFallbackUrl(actorName)

    companion object {
        fun fromJson(json: JSONObject): NotificationModel {
            val meta = json.optJSONObject("metadata")
            return NotificationModel(
                id = json.optIntSafe("id"),
                type = json.optStr("type") ?: "",
                message = json.optStr("message") ?: "",
                actorName = json.optStr("actor_name") ?: "User",
                actorAvatar = json.optStr("actor_avatar") ?: "",
                actorUsername = json.optStr("actor_username"),
                isUnread = json.optBool("is_unread"),
                time = json.optStr("time") ?: "",
                postId = meta?.let { if (it.has("post_id")) it.optIntSafe("post_id") else null },
                groupId = meta?.let { if (it.has("group_id")) it.optIntSafe("group_id") else null },
                userId = meta?.let { if (it.has("user_id")) it.optIntSafe("user_id") else null }
            )
        }
    }
}

data class FriendRequestModel(
    val id: Int,
    val senderId: Int,
    val sender: UserModel,
    val createdAt: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): FriendRequestModel {
            val senderObj = json.optJSONObject("sender") ?: json.optJSONObject("user") ?: json
            val sender = UserModel.fromJson(senderObj)
            return FriendRequestModel(
                id = json.optIntSafe("id"),
                senderId = json.optIntSafe("sender_id", sender.id),
                sender = sender,
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class WalletStats(
    val currencySymbol: String = "$",
    val balance: Double = 0.0,
    val formattedBalance: String = "0.00",
    val totalCredits: String = "0.00",
    val totalDebits: String = "0.00",
    val monthCredits: String = "0.00",
    val monthDebits: String = "0.00"
)

data class WalletLogModel(
    val id: Int,
    val type: String, // credit, debit
    val formattedAmount: String,
    val action: String,
    val description: String? = null,
    val date: String = "",
    val time: String = "",
    val relative: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): WalletLogModel = WalletLogModel(
            id = json.optIntSafe("id"),
            type = json.optStr("type") ?: "credit",
            formattedAmount = json.optStr("formatted_amount") ?: json.optStr("amount") ?: "0.00",
            action = json.optStr("action") ?: "",
            description = json.optStr("description"),
            date = json.optStr("date") ?: "",
            time = json.optStr("time") ?: "",
            relative = json.optStr("relative") ?: ""
        )
    }
}

data class TransactionModel(
    val id: Int,
    val uuid: String = "",
    val gateway: String = "",
    val formattedAmount: String = "0.00",
    val status: String = "pending",
    val date: String = "",
    val relative: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): TransactionModel = TransactionModel(
            id = json.optIntSafe("id"),
            uuid = json.optStr("uuid") ?: "",
            gateway = json.optStr("gateway") ?: "",
            formattedAmount = json.optStr("formatted_amount") ?: json.optStr("amount") ?: "0.00",
            status = json.optStr("status") ?: "pending",
            date = json.optStr("date") ?: "",
            relative = json.optStr("relative") ?: ""
        )
    }
}

data class BadgeModel(
    val id: Int,
    val name: String,
    val description: String? = null,
    val iconUrl: String = "",
    val price: Double = 0.0,
    val formattedPrice: String = "$0.00",
    val extraStorageMb: Int = 0,
    val isOwned: Boolean = false
) {
    val fullIconUrl: String get() = UrlUtils.getFullUrl(iconUrl)

    companion object {
        fun fromJson(json: JSONObject): BadgeModel = BadgeModel(
            id = json.optIntSafe("id"),
            name = json.optStr("name") ?: "",
            description = json.optStr("description"),
            iconUrl = json.optStr("icon_url") ?: "",
            price = json.optDoubleSafe("price"),
            formattedPrice = json.optStr("formatted_price") ?: "$0.00",
            extraStorageMb = json.optIntSafe("extra_storage_mb"),
            isOwned = json.optBool("is_owned")
        )
    }
}

data class UserBadgeModel(
    val id: Int,
    val badgeId: Int,
    val isEquipped: Boolean,
    val badge: BadgeModel
) {
    companion object {
        fun fromJson(json: JSONObject): UserBadgeModel = UserBadgeModel(
            id = json.optIntSafe("id"),
            badgeId = json.optIntSafe("badge_id"),
            isEquipped = json.optBool("is_equipped"),
            badge = BadgeModel.fromJson(json.optJSONObject("badge") ?: JSONObject())
        )
    }
}

data class ForumCategoryModel(
    val id: Int,
    val name: String,
    val slug: String,
    val description: String? = null,
    val topicsCount: Int = 0
) {
    companion object {
        fun fromJson(json: JSONObject): ForumCategoryModel = ForumCategoryModel(
            id = json.optIntSafe("id"),
            name = json.optStr("name") ?: "",
            slug = json.optStr("slug") ?: "",
            description = json.optStr("description"),
            topicsCount = json.optIntSafe("topics_count")
        )
    }
}

data class ForumReplyModel(
    val id: Int,
    val content: String,
    val authorName: String,
    val authorAvatar: String?,
    val isSolution: Boolean,
    val likesCount: Int,
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): ForumReplyModel {
            val u = json.optJSONObject("user")
            return ForumReplyModel(
                id = json.optIntSafe("id"),
                content = json.optStr("content") ?: "",
                authorName = u?.optStr("name") ?: "User",
                authorAvatar = u?.optStr("avatar_url")?.let { UrlUtils.getFullUrl(it) },
                isSolution = json.optBool("is_solution"),
                likesCount = json.optIntSafe("likes_count"),
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}

data class ForumTopicModel(
    val id: Int,
    val categoryId: Int,
    val title: String,
    val slug: String,
    val content: String,
    val isPinned: Boolean = false,
    val isSolved: Boolean = false,
    val viewsCount: Int = 0,
    val repliesCount: Int = 0,
    val likesCount: Int = 0,
    val createdAt: String = "",
    val authorName: String? = null,
    val authorAvatar: String? = null,
    val categoryName: String? = null,
    val replies: List<ForumReplyModel> = emptyList()
) {
    companion object {
        fun fromJson(json: JSONObject): ForumTopicModel {
            val u = json.optJSONObject("user")
            val c = json.optJSONObject("category")
            val rArr = json.optJSONArray("replies")
            val repliesList = mutableListOf<ForumReplyModel>()
            if (rArr != null) {
                for (i in 0 until rArr.length()) {
                    rArr.optJSONObject(i)?.let { repliesList.add(ForumReplyModel.fromJson(it)) }
                }
            }
            return ForumTopicModel(
                id = json.optIntSafe("id"),
                categoryId = json.optIntSafe("category_id"),
                title = json.optStr("title") ?: "",
                slug = json.optStr("slug") ?: "",
                content = json.optStr("content") ?: "",
                isPinned = json.optBool("is_pinned"),
                isSolved = json.optBool("is_solved"),
                viewsCount = json.optIntSafe("views_count"),
                repliesCount = json.optIntSafe("replies_count"),
                likesCount = json.optIntSafe("likes_count"),
                createdAt = json.optStr("created_at") ?: "",
                authorName = u?.optStr("name"),
                authorAvatar = u?.optStr("avatar_url")?.let { UrlUtils.getFullUrl(it) },
                categoryName = c?.optStr("name"),
                replies = repliesList
            )
        }
    }
}

data class ThreadModel(
    val id: Int,
    val userId: Int,
    val content: String,
    val likesCount: Int = 0,
    val repliesCount: Int = 0,
    val createdAt: String = "",
    val authorName: String? = null,
    val authorAvatar: String? = null,
    val replies: List<ThreadModel> = emptyList()
) {
    companion object {
        fun fromJson(json: JSONObject): ThreadModel {
            val u = json.optJSONObject("user")
            val rArr = json.optJSONArray("replies")
            val repliesList = mutableListOf<ThreadModel>()
            if (rArr != null) {
                for (i in 0 until rArr.length()) {
                    rArr.optJSONObject(i)?.let { repliesList.add(fromJson(it)) }
                }
            }
            return ThreadModel(
                id = json.optIntSafe("id"),
                userId = json.optIntSafe("user_id"),
                content = json.optStr("content") ?: "",
                likesCount = json.optIntSafe("likes_count"),
                repliesCount = json.optIntSafe("replies_count"),
                createdAt = json.optStr("created_at") ?: "",
                authorName = u?.optStr("name"),
                authorAvatar = u?.optStr("avatar_url")?.let { UrlUtils.getFullUrl(it) },
                replies = repliesList
            )
        }
    }
}

data class TicketModel(
    val id: Int,
    val subject: String,
    val category: String = "",
    val priority: String = "",
    val status: String = "Open",
    val lastReplyAt: String = "",
    val createdAt: String = ""
) {
    companion object {
        fun fromJson(json: JSONObject): TicketModel = TicketModel(
            id = json.optIntSafe("id"),
            subject = json.optStr("subject") ?: "",
            category = json.optStr("category") ?: "",
            priority = json.optStr("priority") ?: "",
            status = json.optStr("status") ?: "Open",
            lastReplyAt = json.optStr("last_reply_at") ?: "",
            createdAt = json.optStr("created_at") ?: ""
        )
    }
}

data class TicketMessageModel(
    val id: Int,
    val userName: String,
    val isAdmin: Boolean,
    val message: String,
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): TicketMessageModel = TicketMessageModel(
            id = json.optIntSafe("id"),
            userName = json.optStr("user_name") ?: "User",
            isAdmin = json.optBool("is_admin"),
            message = json.optStr("message") ?: "",
            createdAt = json.optStr("created_at") ?: ""
        )
    }
}

data class WatchVideoModel(
    val mediaId: Int,
    val videoUrl: String,
    val viewsCount: Int,
    val post: PostModel
) {
    val fullVideoUrl: String get() = UrlUtils.getFullUrl(videoUrl)

    companion object {
        fun fromJson(json: JSONObject): WatchVideoModel = WatchVideoModel(
            mediaId = json.optIntSafe("media_id"),
            videoUrl = json.optStr("video_url") ?: "",
            viewsCount = json.optIntSafe("views_count"),
            post = PostModel.fromJson(json.optJSONObject("post") ?: JSONObject())
        )
    }
}

data class CallLogItem(
    val id: Int,
    val peerName: String,
    val peerAvatar: String,
    val callType: String, // audio, video
    val direction: String, // incoming, outgoing
    val status: String,
    val durationText: String,
    val createdAt: String
) {
    companion object {
        fun fromJson(json: JSONObject): CallLogItem {
            val peer = json.optJSONObject("peer") ?: json.optJSONObject("other_user")
            val name = peer?.optStr("name") ?: json.optStr("peer_name") ?: "User"
            val av = (peer?.optStr("avatar") ?: json.optStr("peer_avatar"))
                ?.let { UrlUtils.getFullUrl(it) } ?: UrlUtils.avatarFallbackUrl(name)
            return CallLogItem(
                id = json.optIntSafe("id"),
                peerName = name,
                peerAvatar = av,
                callType = json.optStr("type") ?: json.optStr("call_type") ?: "audio",
                direction = json.optStr("direction") ?: "outgoing",
                status = json.optStr("status") ?: "",
                durationText = json.optStr("duration_formatted") ?: json.optStr("duration") ?: "",
                createdAt = json.optStr("created_at") ?: ""
            )
        }
    }
}
