package com.influx.app.data.ranking

import com.influx.app.data.models.AdModel
import com.influx.app.data.models.FeedItem
import com.influx.app.data.models.LiveStreamModel
import com.influx.app.data.models.PostModel
import com.influx.app.data.models.UserModel
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.math.exp
import kotlin.math.ln

enum class FeedSortMode(val key: String, val labelAr: String, val labelEn: String) {
    TOP("top", "الأبرز", "Top"),
    LATEST("latest", "الأحدث", "Latest"),
    FRIENDS("friends", "الأصدقاء", "Friends"),
    REELS("reels", "الريلز", "Reels")
}

/**
 * Multi-signal Facebook-style feed ranking & diversity interleaver:
 * - Recency decay (exponential half-life ~18h so fresh content always surfaces)
 * - Engagement velocity (comments weighted higher than likes, shares highest)
 * - Relationship affinity (friends, followed creators, same country, own posts)
 * - Rich content bonus (media, video/reel, YouTube, pinned posts)
 * - Diversity penalty (avoids clustering consecutive posts from the same author)
 * - Interleaves Reels strip, Friend Suggestions, Live Streams, and Sponsored Ads
 */
object FeedRanker {

    fun rankPosts(
        posts: List<PostModel>,
        currentUserId: Int,
        currentCountry: String?,
        friendIds: Set<Int>,
        mode: FeedSortMode
    ): List<PostModel> {
        val filtered = when (mode) {
            FeedSortMode.FRIENDS -> posts.filter { it.userId == currentUserId || it.userId in friendIds }
            FeedSortMode.REELS -> posts.filter {
                it.postType == "reel" || it.media.any { m -> m.mediaType == "video" } || !it.youtubeVideoId.isNullOrBlank()
            }
            else -> posts
        }

        if (mode == FeedSortMode.LATEST) {
            return filtered.sortedByDescending { parseEpochHours(it.createdAt) }
        }

        val nowHours = System.currentTimeMillis() / 3_600_000.0
        val scored = filtered.map { post ->
            val postHours = parseEpochHours(post.createdAt)
            val ageHours = (nowHours - postHours).coerceAtLeast(0.05)

            // 1. Recency decay (fresh posts strongly boosted, half-life ~18h)
            val recencyScore = exp(-ageHours / 26.0) * 40.0

            // 2. Engagement velocity
            val rawEngagement =
                post.likesCount * 1.2 +
                    post.commentsCount * 3.0 +
                    post.sharesCount * 4.5 +
                    post.viewsCount * 0.08 +
                    post.reactionSummary.size * 2.5
            val engagementScore = ln(1.0 + rawEngagement) * 8.0 / (1.0 + ageHours / 36.0)

            // 3. Relationship & affinity
            var affinity = 0.0
            if (post.userId == currentUserId) affinity += 14.0
            if (post.userId in friendIds) affinity += 22.0
            if (!currentCountry.isNullOrBlank() && currentCountry != "all" &&
                post.user?.country.equals(currentCountry, ignoreCase = true)
            ) {
                affinity += 7.0
            }
            if (post.user?.kycStatus == "approved" || post.user?.role == "admin" || post.user?.role == "creator") {
                affinity += 6.0
            }

            // 4. Content richness
            var richness = 0.0
            if (post.isPinned) richness += 35.0
            if (post.postType == "reel") richness += 12.0
            if (!post.youtubeVideoId.isNullOrBlank()) richness += 9.0
            if (post.media.isNotEmpty()) richness += 6.0
            if (post.hashtags.isNotEmpty()) richness += 3.0
            if ((post.content?.length ?: 0) > 60) richness += 3.0

            post to (recencyScore + engagementScore + affinity + richness)
        }.sortedByDescending { it.second }

        // Diversity pass: avoid consecutive posts from the exact same author when alternatives exist
        val remaining = scored.map { it.first }.toMutableList()
        val ordered = mutableListOf<PostModel>()
        while (remaining.isNotEmpty()) {
            val prevAuthor = ordered.lastOrNull()?.userId
            val pickIdx = if (prevAuthor != null && remaining.size > 1) {
                remaining.indexOfFirst { it.userId != prevAuthor }.takeIf { it >= 0 } ?: 0
            } else 0
            ordered.add(remaining.removeAt(pickIdx))
        }
        return ordered
    }

    fun buildFeedStream(
        rankedPosts: List<PostModel>,
        reels: List<PostModel>,
        suggestedUsers: List<UserModel>,
        liveStreams: List<LiveStreamModel>,
        ads: List<AdModel>,
        page: Int
    ): List<FeedItem> {
        val items = mutableListOf<FeedItem>()
        if (page == 1 && liveStreams.isNotEmpty()) {
            items.add(FeedItem.LiveStreamsItem(liveStreams))
        }
        rankedPosts.forEachIndexed { idx, post ->
            items.add(FeedItem.PostItem(post))
            if (page == 1) {
                if (idx == 0 && reels.isNotEmpty()) {
                    items.add(FeedItem.ReelsCarouselItem(reels.take(10)))
                }
                if (idx == 1 && ads.isNotEmpty()) {
                    items.add(FeedItem.AdFeedItem(ads.first()))
                }
                if (idx == 2 && suggestedUsers.isNotEmpty()) {
                    items.add(FeedItem.SuggestedUsersItem(suggestedUsers))
                }
                if (idx == 5 && ads.size > 1) {
                    items.add(FeedItem.AdFeedItem(ads[1]))
                }
            } else if (idx == 4 && ads.isNotEmpty()) {
                items.add(FeedItem.AdFeedItem(ads[(page - 1) % ads.size]))
            }
        }
        // Always show reels & suggested users on page 1 even if there are few posts
        if (page == 1 && rankedPosts.isEmpty()) {
            if (reels.isNotEmpty()) items.add(FeedItem.ReelsCarouselItem(reels.take(10)))
            if (suggestedUsers.isNotEmpty()) items.add(FeedItem.SuggestedUsersItem(suggestedUsers))
        } else if (page == 1 && rankedPosts.size == 1 && suggestedUsers.isNotEmpty()) {
            items.add(FeedItem.SuggestedUsersItem(suggestedUsers))
        }
        return items
    }

    private fun parseEpochHours(iso: String?): Double {
        if (iso.isNullOrBlank()) return 0.0
        return runCatching {
            OffsetDateTime.parse(iso).toInstant().toEpochMilli() / 3_600_000.0
        }.recoverCatching {
            Instant.parse(iso).toEpochMilli() / 3_600_000.0
        }.getOrDefault(0.0)
    }
}
