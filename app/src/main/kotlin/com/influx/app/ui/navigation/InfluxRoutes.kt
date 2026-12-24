package com.influx.app.ui.navigation

object InfluxRoutes {
    const val MAIN = "main"
    const val PROFILE = "profile/{userId}"
    const val CREATE_POST = "create_post?mode={mode}&groupId={groupId}&pageSlug={pageSlug}"
    const val SINGLE_POST = "post/{postId}"
    const val CREATE_STORY = "create_story"
    const val REELS = "reels"
    const val HASHTAG = "hashtag/{tag}"
    const val CREATOR_DASHBOARD = "creator_dashboard"
    const val ADMIN_DASHBOARD = "admin_dashboard"
    const val LIVE_ROOM = "live_room/{uuid}"
    const val CALL_SCREEN = "call/{callId}/{channel}/{name}/{callType}/{incoming}"
    const val SEARCH = "search"
    const val CONVERSATIONS = "conversations"
    const val CHAT = "chat/{conversationId}/{title}/{isRoom}/{otherUserId}"
    const val CALL_LOGS = "call_logs"
    const val MARKETPLACE = "marketplace"
    const val WALLET = "wallet"
    const val BADGE_SHOP = "badge_shop"
    const val CAMPAIGNS = "campaigns"
    const val MY_CAMPAIGNS = "my_campaigns"
    const val CREATORS = "creators"
    const val BLOGS = "blogs"
    const val EVENTS = "events"
    const val MEMORIES = "memories"
    const val COMMON_THINGS = "common_things"
    const val SAVED_ITEMS = "saved_items"
    const val FORUM = "forum"
    const val THREADS = "threads"
    const val SUPPORT = "support"
    const val SETTINGS = "settings"
    const val EDIT_PROFILE = "edit_profile"
    const val FAN_PAGES = "fan_pages"
    const val LIVE_STREAMS = "live_streams"
    const val FRIENDS = "friends?tab={tab}"
    const val GROUP_DETAILS = "group/{groupId}"
    const val CUSTOM_PAGE = "custom_page/{slug}/{title}"

    fun createPost(
        mode: String? = null,
        groupId: Int? = null,
        pageSlug: String? = null
    ): String {
        val params = mutableListOf<String>()
        if (!mode.isNullOrBlank()) params.add("mode=${java.net.URLEncoder.encode(mode, "UTF-8")}")
        if (groupId != null && groupId > 0) params.add("groupId=$groupId")
        if (!pageSlug.isNullOrBlank()) params.add("pageSlug=${java.net.URLEncoder.encode(pageSlug, "UTF-8")}")
        return if (params.isEmpty()) "create_post" else "create_post?${params.joinToString("&")}"
    }

    fun hashtag(tag: String): String {
        val clean = tag.removePrefix("#").trim()
        return "hashtag/${java.net.URLEncoder.encode(clean, "UTF-8")}"
    }

    fun liveRoom(uuid: String): String = "live_room/${java.net.URLEncoder.encode(uuid, "UTF-8")}"

    fun callScreen(
        callId: Int,
        channel: String,
        name: String,
        callType: String,
        incoming: Boolean
    ): String {
        val safeChan = java.net.URLEncoder.encode(channel.ifBlank { "call" }, "UTF-8")
        val safeName = java.net.URLEncoder.encode(name.ifBlank { "مستخدم" }, "UTF-8")
        return "call/$callId/$safeChan/$safeName/$callType/$incoming"
    }

    fun profile(userId: Int) = "profile/$userId"
    fun singlePost(postId: Int) = "post/$postId"
    fun groupDetails(groupId: Int) = "group/$groupId"
    fun friends(tab: Int = 0) = "friends?tab=${tab.coerceIn(0, 2)}"
    fun chat(conversationId: Int, title: String, isRoom: Boolean, otherUserId: Int = 0): String {
        val safeTitle = java.net.URLEncoder.encode(title.ifBlank { "Chat" }, "UTF-8")
        return "chat/$conversationId/$safeTitle/$isRoom/$otherUserId"
    }
    fun customPage(slug: String, title: String): String {
        val safeTitle = java.net.URLEncoder.encode(title.ifBlank { "Page" }, "UTF-8")
        return "custom_page/$slug/$safeTitle"
    }
}
