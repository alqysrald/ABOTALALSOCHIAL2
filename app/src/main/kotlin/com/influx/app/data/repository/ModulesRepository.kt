package com.influx.app.data.repository

import android.content.Context
import android.net.Uri
import com.influx.app.data.models.*
import com.influx.app.data.network.SupabaseClient
import com.influx.app.data.prefs.AppPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.util.UUID

data class DiscoverOverviewData(
    val creatorsCount: Int = 0,
    val campaignsCount: Int = 0,
    val dealsCount: Int = 0,
    val trendingCreators: List<CreatorModel> = emptyList(),
    val openCampaigns: List<CampaignModel> = emptyList(),
    val creatorPitches: List<CampaignModel> = emptyList(),
    val blogs: List<BlogModel> = emptyList(),
    val events: List<EventModel> = emptyList(),
    val communityPosts: List<PostModel> = emptyList()
)

class ModulesRepository(
    private val supabase: SupabaseClient,
    private val prefs: AppPreferences
) {

    private suspend fun myProfileId(): Int {
        if (supabase.currentProfileId > 0) return supabase.currentProfileId
        return prefs.getProfileId().also { if (it > 0) supabase.currentProfileId = it }
    }

    // ---- Discover & Campaigns ----

    suspend fun getDiscoverOverview(niche: String? = null): RepoResult<DiscoverOverviewData> {
        val creatorsCount = supabase.count("profiles", listOf("or" to "(role.eq.creator,role.eq.admin,profile_type.eq.creator)"))
        val campaignsCount = supabase.count("campaigns")

        val uRes = supabase.select("profiles", listOf("order" to "followers_count.desc,created_at.desc", "limit" to "10"))
        val trendingCreators = mutableListOf<CreatorModel>()
        uRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { u ->
                    trendingCreators.add(
                        CreatorModel(
                            id = u.optIntSafe("id"),
                            name = u.optStr("name") ?: "",
                            username = u.optStr("username"),
                            avatar = u.optStr("avatar"),
                            bio = u.optStr("bio"),
                            work = u.optStr("work"),
                            profileType = u.optStr("profile_type") ?: "creator",
                            followersCount = u.optIntSafe("followers_count"),
                            postsCount = 0
                        )
                    )
                }
            }
        }

        val openCampaigns = getCampaigns(page = 1, niche = niche, type = "campaign")
        val creatorPitches = getCampaigns(page = 1, niche = niche, type = "portfolio")
        val blogs = getBlogs(page = 1)
        val (events, _, _) = getEvents(page = 1)

        val pRes = supabase.select(
            "posts",
            listOf(
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*)",
                "order" to "likes_count.desc,created_at.desc",
                "limit" to "8"
            )
        )
        val communityPosts = mutableListOf<PostModel>()
        pRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { communityPosts.add(PostModel.fromJson(it)) }
        }

        return RepoResult.Success(
            DiscoverOverviewData(
                creatorsCount = creatorsCount,
                campaignsCount = campaignsCount,
                dealsCount = creatorPitches.size,
                trendingCreators = trendingCreators,
                openCampaigns = openCampaigns,
                creatorPitches = creatorPitches,
                blogs = blogs,
                events = events,
                communityPosts = communityPosts
            )
        )
    }

    suspend fun getCampaigns(page: Int = 1, niche: String? = null, type: String? = null): List<CampaignModel> {
        val params = mutableListOf(
            "select" to "*,user:profiles(*)",
            "order" to "created_at.desc",
            "limit" to "20",
            "offset" to ((page - 1) * 20).toString()
        )
        if (!niche.isNullOrBlank() && niche != "All") params.add("niche" to "eq.$niche")
        if (!type.isNullOrBlank() && type != "All") params.add("type" to "eq.$type")
        val res = supabase.select("campaigns", params)
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<CampaignModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(CampaignModel.fromJson(it)) }
        return out
    }

    suspend fun getMyCampaigns(page: Int = 1): List<CampaignModel> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "campaigns",
            listOf("user_id" to "eq.$myId", "select" to "*,user:profiles(*)", "order" to "created_at.desc")
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<CampaignModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(CampaignModel.fromJson(it)) }
        return out
    }

    suspend fun createCampaign(
        title: String,
        type: String,
        niche: String,
        description: String,
        budgetFrom: Double?,
        budgetTo: Double?
    ): RepoResult<CampaignModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("user_id", myId)
            put("title", title)
            put("type", type)
            put("niche", niche)
            put("description", description)
            put("status", "active")
            if (budgetFrom != null) put("budget_from", budgetFrom)
            if (budgetTo != null) put("budget_to", budgetTo)
        }
        val res = supabase.insert("campaigns", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر إنشاء الحملة")
        return RepoResult.Success(CampaignModel.fromJson(row))
    }

    suspend fun createRichCampaign(
        context: android.content.Context,
        title: String,
        brandName: String,
        description: String,
        niche: String,
        type: String,
        objective: String,
        placement: String,
        budgetTotal: Double?,
        dailyBudget: Double?,
        durationDays: Int,
        targetCountry: String,
        ctaText: String,
        targetUrl: String,
        mediaUri: android.net.Uri?
    ): RepoResult<CampaignModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")

        var uploadedMediaUrl: String? = null
        var uploadedMediaType = "none"
        if (mediaUri != null) {
            val up = supabase.uploadUri(context, mediaUri, "campaigns/$myId")
            up.onSuccess { (url, mType) ->
                uploadedMediaUrl = url
                uploadedMediaType = mType
            }.onFailure {
                return RepoResult.Error(it.message ?: "فشل رفع تصميم الإعلان")
            }
        }

        val richBody = JSONObject().apply {
            put("user_id", myId)
            put("title", title)
            put("brand_name", brandName)
            put("type", type)
            put("niche", niche)
            put("description", description)
            put("objective", objective)
            put("placement", placement)
            put("target_country", targetCountry)
            put("cta_text", ctaText.ifBlank { "اعرف المزيد" })
            put("target_url", targetUrl.trim())
            put("duration_days", durationDays.coerceAtLeast(1))
            put("media_type", uploadedMediaType)
            if (uploadedMediaUrl != null) put("media_url", uploadedMediaUrl)
            if (budgetTotal != null) {
                put("budget_from", budgetTotal)
                put("budget_to", budgetTotal)
            }
            if (dailyBudget != null) put("daily_budget", dailyBudget)
            put("status", "active")
        }

        var res = supabase.insert("campaigns", richBody)
        if (!res.isSuccess && (res.statusCode == 400 || res.rawBody.contains("PGRST204"))) {
            // Fallback to core columns if supabase_schema_v2_upgrade.sql has not been run yet
            val coreBody = JSONObject().apply {
                put("user_id", myId)
                put("title", title)
                put("type", type)
                put("niche", niche)
                put("description", buildString {
                    append(description)
                    if (brandName.isNotBlank()) append("\nالعلامة: $brandName")
                    if (ctaText.isNotBlank()) append("\nزر الإجراء: $ctaText")
                    if (targetUrl.isNotBlank()) append("\nالرابط: $targetUrl")
                })
                put("media_type", uploadedMediaType)
                put("status", "active")
                if (budgetTotal != null) {
                    put("budget_from", budgetTotal)
                    put("budget_to", budgetTotal)
                }
            }
            res = supabase.insert("campaigns", coreBody)
        }
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر إنشاء الحملة الإعلانية")
        return RepoResult.Success(CampaignModel.fromJson(row))
    }

    suspend fun updateCampaignStatus(campaignId: Int, status: String): RepoResult<Boolean> {
        val res = supabase.update("campaigns", listOf("id" to "eq.$campaignId"), JSONObject().put("status", status))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "تعذر تحديث الحالة")
    }

    suspend fun deleteCampaign(campaignId: Int): RepoResult<Boolean> {
        val res = supabase.delete("campaigns", listOf("id" to "eq.$campaignId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "تعذر حذف الحملة")
    }

    // ---- Groups ----

    suspend fun getGroupsLanding(): RepoResult<Pair<List<GroupModel>, List<GroupModel>>> {
        val myId = myProfileId()
        val joinedIds = mutableSetOf<Int>()
        if (myId > 0) {
            val mRes = supabase.select("group_members", listOf("user_id" to "eq.$myId", "select" to "group_id"))
            mRes.jsonArray?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.optIntSafe("group_id")?.takeIf { it > 0 }?.let { joinedIds.add(it) }
                }
            }
        }
        val gRes = supabase.select("groups", listOf("order" to "created_at.desc", "limit" to "40"))
        if (!gRes.isSuccess) return RepoResult.Error(gRes.errorMessage ?: "تعذر تحميل المجموعات")
        val arr = gRes.jsonArray ?: JSONArray()
        val myGroups = mutableListOf<GroupModel>()
        val suggested = mutableListOf<GroupModel>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val g = GroupModel.fromJson(obj).copy(isMember = obj.optIntSafe("id") in joinedIds)
            if (g.isMember) myGroups.add(g) else suggested.add(g)
        }
        return RepoResult.Success(myGroups to suggested)
    }

    suspend fun getGroupDetails(groupId: Int): RepoResult<Pair<GroupModel, List<PostModel>>> {
        val myId = myProfileId()
        val gRes = supabase.select("groups", listOf("id" to "eq.$groupId", "limit" to "1"))
        val gObj = gRes.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(gRes.errorMessage ?: "المجموعة غير موجودة")
        val isMember = if (myId > 0) {
            (supabase.select("group_members", listOf("group_id" to "eq.$groupId", "user_id" to "eq.$myId")).jsonArray?.length() ?: 0) > 0
        } else false
        val group = GroupModel.fromJson(gObj).copy(isMember = isMember)

        val pRes = supabase.select(
            "posts",
            listOf(
                "group_id" to "eq.$groupId",
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*)",
                "order" to "created_at.desc",
                "limit" to "25"
            )
        )
        val posts = mutableListOf<PostModel>()
        pRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { posts.add(PostModel.fromJson(it)) }
        }
        return RepoResult.Success(group to posts)
    }

    suspend fun joinGroup(groupId: Int): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.upsert("group_members", JSONObject().put("group_id", groupId).put("user_id", myId))
        if (res.isSuccess) {
            val g = supabase.select("groups", listOf("id" to "eq.$groupId", "select" to "member_count", "limit" to "1"))
            val cnt = g.jsonArray?.optJSONObject(0)?.optIntSafe("member_count") ?: 0
            supabase.update("groups", listOf("id" to "eq.$groupId"), JSONObject().put("member_count", cnt + 1))
            return RepoResult.Success(true)
        }
        return RepoResult.Error(res.errorMessage ?: "فشل الانضمام")
    }

    suspend fun leaveGroup(groupId: Int): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.delete("group_members", listOf("group_id" to "eq.$groupId", "user_id" to "eq.$myId"))
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل المغادرة")
    }

    suspend fun createGroup(name: String, description: String, privacy: String): RepoResult<GroupModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("creator_id", myId)
            put("name", name)
            put("slug", "grp-${System.currentTimeMillis()}")
            put("description", description)
            put("privacy", privacy)
            put("member_count", 1)
        }
        val res = supabase.insert("groups", body)
        val row = res.jsonArray?.optJSONObject(0) ?: return RepoResult.Error(res.errorMessage ?: "فشل الإنشاء")
        val group = GroupModel.fromJson(row).copy(isMember = true)
        supabase.upsert("group_members", JSONObject().put("group_id", group.id).put("user_id", myId).put("role", "admin"))
        return RepoResult.Success(group)
    }

    // ---- Chat & Calls ----

    suspend fun getConversations(box: String = "inbox", page: Int = 1): RepoResult<List<ConversationModel>> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Success(emptyList())
        val res = supabase.select(
            "conversations",
            listOf(
                "or" to "(user_one_id.eq.$myId,user_two_id.eq.$myId)",
                "status" to "eq.$box",
                "select" to "*,user_one:profiles!conversations_user_one_id_fkey(*),user_two:profiles!conversations_user_two_id_fkey(*)",
                "order" to "updated_at.desc"
            )
        )
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "تعذر تحميل المحادثات")
        val arr = res.jsonArray ?: JSONArray()
        val list = mutableListOf<ConversationModel>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val convId = row.optIntSafe("id")
            val oneId = row.optIntSafe("user_one_id")
            val twoId = row.optIntSafe("user_two_id")
            if (oneId == twoId) continue
            val otherObj = if (oneId == myId) row.optJSONObject("user_two") else row.optJSONObject("user_one")
            val other = otherObj?.let { UserModel.fromJson(it) } ?: continue
            if (other.id == myId) continue

            val lastMsgRes = supabase.select(
                "messages",
                listOf("conversation_id" to "eq.$convId", "order" to "created_at.desc", "limit" to "1")
            )
            val lastMsg = lastMsgRes.jsonArray?.optJSONObject(0)
            val unread = supabase.count(
                "messages",
                listOf("conversation_id" to "eq.$convId", "sender_id" to "neq.$myId", "is_read" to "eq.false")
            )
            list.add(
                ConversationModel(
                    id = convId,
                    kind = "direct",
                    title = other.name,
                    avatar = other.avatarFullUrl,
                    otherUserId = other.id,
                    isOnline = other.isOnline,
                    lastMessageText = lastMsg?.optStr("body") ?: lastMsg?.optStr("attachment_type")?.let { "[$it]" },
                    lastMessageTime = lastMsg?.optStr("created_at")?.replace("T", " ")?.substringBefore(".") ?: "",
                    unreadCount = unread,
                    status = row.optStr("status") ?: "inbox"
                )
            )
        }
        return RepoResult.Success(list)
    }

    suspend fun getMessages(conversationId: Int, isRoom: Boolean = false, page: Int = 1): RepoResult<List<ChatMessageModel>> {
        val myId = myProfileId()
        val res = supabase.select(
            "messages",
            listOf(
                "conversation_id" to "eq.$conversationId",
                "select" to "*,sender:profiles(id,name,avatar)",
                "order" to "created_at.asc",
                "limit" to "100"
            )
        )
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "تعذر تحميل الرسائل")
        val arr = res.jsonArray ?: JSONArray()
        val list = mutableListOf<ChatMessageModel>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val sId = row.optIntSafe("sender_id")
            val sender = row.optJSONObject("sender")
            val ts = row.optStr("created_at")?.replace("T", " ")?.substringBefore(".") ?: ""
            list.add(
                ChatMessageModel(
                    id = row.optIntSafe("id"),
                    body = row.optStr("body"),
                    senderId = sId,
                    isMine = sId == myId,
                    senderName = sender?.optStr("name") ?: "",
                    senderAvatar = sender?.optStr("avatar") ?: "",
                    attachment = row.optStr("attachment_url"),
                    attachmentType = row.optStr("attachment_type"),
                    isRead = row.optBool("is_read"),
                    time = ts.takeLast(8),
                    date = ts.take(10)
                )
            )
        }
        if (myId > 0) {
            runCatching {
                supabase.update(
                    "messages",
                    listOf("conversation_id" to "eq.$conversationId", "sender_id" to "neq.$myId", "is_read" to "eq.false"),
                    JSONObject().put("is_read", true)
                )
            }
        }
        return RepoResult.Success(list)
    }

    suspend fun sendMessage(
        context: Context,
        conversationId: Int?,
        userId: Int?,
        isRoom: Boolean,
        body: String?,
        attachmentUri: Uri? = null
    ): RepoResult<ChatMessageModel?> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (userId != null && userId == myId) return RepoResult.Error("لا يمكنك مراسلة نفسك")
        var convId = conversationId
        if (convId == null && userId != null) {
            val started = startConversation(userId)
            if (started is RepoResult.Error) return RepoResult.Error(started.message)
            if (started is RepoResult.Success) convId = started.data?.id
        }
        if (convId == null || convId <= 0) return RepoResult.Error("المحادثة غير موجودة")
        if (!isRoom) {
            val peer = getConversationPeer(convId)
            if (peer != null && peer.id == myId) return RepoResult.Error("لا يمكنك مراسلة نفسك")
        }

        var attUrl: String? = null
        var attType: String? = null
        if (attachmentUri != null) {
            supabase.uploadUri(context, attachmentUri, "chat/$convId")
                .onSuccess {
                    attUrl = it.first
                    attType = it.second
                }
                .onFailure { return RepoResult.Error(it.message ?: "فشل رفع المرفق") }
        }

        val payload = JSONObject().apply {
            put("conversation_id", convId)
            put("sender_id", myId)
            if (!body.isNullOrBlank()) put("body", body)
            if (!attUrl.isNullOrBlank()) put("attachment_url", attUrl)
            if (!attType.isNullOrBlank()) put("attachment_type", attType)
        }
        val res = supabase.insert("messages", payload)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "فشل إرسال الرسالة")
        supabase.update("conversations", listOf("id" to "eq.$convId"), JSONObject().put("updated_at", Instant.now().toString()))
        return RepoResult.Success(
            ChatMessageModel(
                id = row.optIntSafe("id"),
                body = row.optStr("body"),
                senderId = myId,
                isMine = true,
                attachment = row.optStr("attachment_url"),
                attachmentType = row.optStr("attachment_type"),
                time = "الآن"
            )
        )
    }

    suspend fun startConversation(userId: Int): RepoResult<ConversationModel?> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (userId <= 0) return RepoResult.Error("المستخدم غير صالح")
        if (userId == myId) return RepoResult.Error("لا يمكنك مراسلة نفسك")
        val one = minOf(myId, userId)
        val two = maxOf(myId, userId)
        val existing = supabase.select("conversations", listOf("user_one_id" to "eq.$one", "user_two_id" to "eq.$two", "limit" to "1"))
        val found = existing.jsonArray?.optJSONObject(0)
        val row = found ?: run {
            val ins = supabase.insert("conversations", JSONObject().put("user_one_id", one).put("user_two_id", two))
            ins.jsonArray?.optJSONObject(0) ?: return RepoResult.Error(ins.errorMessage ?: "تعذر بدء المحادثة")
        }
        val uRes = supabase.select("profiles", listOf("id" to "eq.$userId", "limit" to "1"))
        val other = uRes.jsonArray?.optJSONObject(0)?.let { UserModel.fromJson(it) }
        return RepoResult.Success(
            ConversationModel(
                id = row.optIntSafe("id"),
                kind = "direct",
                title = other?.name ?: "مستخدم",
                avatar = other?.avatarFullUrl ?: "",
                otherUserId = userId,
                isOnline = other?.isOnline == true
            )
        )
    }

    suspend fun getConversationPeer(conversationId: Int): UserModel? {
        val myId = myProfileId()
        val res = supabase.select(
            "conversations",
            listOf(
                "id" to "eq.$conversationId",
                "select" to "user_one_id,user_two_id,user_one:profiles!conversations_user_one_id_fkey(*),user_two:profiles!conversations_user_two_id_fkey(*)",
                "limit" to "1"
            )
        )
        val row = res.jsonArray?.optJSONObject(0) ?: return null
        val oneId = row.optIntSafe("user_one_id")
        val twoId = row.optIntSafe("user_two_id")
        if (oneId == twoId) return null
        val peerObj = if (oneId == myId) row.optJSONObject("user_two") else row.optJSONObject("user_one")
        return peerObj?.let { UserModel.fromJson(it) }?.takeIf { it.id != myId }
    }

    // ---- Audio/Video Calls (Supabase Signaling + Agora RTC) ----

    suspend fun getCallLogs(): List<CallLogItem> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "calls",
            listOf(
                "or" to "(caller_id.eq.$myId,callee_id.eq.$myId)",
                "select" to "*,caller:profiles!calls_caller_id_fkey(id,name,avatar),callee:profiles!calls_callee_id_fkey(id,name,avatar)",
                "order" to "created_at.desc",
                "limit" to "30"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<CallLogItem>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val callerId = row.optIntSafe("caller_id")
            val calleeId = row.optIntSafe("callee_id")
            if (callerId == calleeId) continue
            val isOutgoing = callerId == myId
            val peer = if (isOutgoing) row.optJSONObject("callee") else row.optJSONObject("caller")
            val name = peer?.optStr("name") ?: "مستخدم"
            val secs = row.optIntSafe("duration_seconds")
            val durText = if (secs > 0) String.format("%02d:%02d", secs / 60, secs % 60) else ""
            out.add(
                CallLogItem(
                    id = row.optIntSafe("id"),
                    peerName = name,
                    peerAvatar = peer?.optStr("avatar") ?: "",
                    callType = row.optStr("call_type") ?: "audio",
                    direction = if (isOutgoing) "outgoing" else "incoming",
                    status = row.optStr("status") ?: "",
                    durationText = durText,
                    createdAt = row.optStr("created_at")?.replace("T", " ")?.substringBefore(".") ?: ""
                )
            )
        }
        return out
    }

    suspend fun startCall(calleeId: Int, callType: String): RepoResult<IncomingCallModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        if (calleeId <= 0) return RepoResult.Error("المستخدم غير صالح")
        if (calleeId == myId) return RepoResult.Error("لا يمكنك الاتصال بنفسك")
        val channelName = "call_${minOf(myId, calleeId)}_${maxOf(myId, calleeId)}_${System.currentTimeMillis()}"
        val body = JSONObject().apply {
            put("caller_id", myId)
            put("callee_id", calleeId)
            put("channel_name", channelName)
            put("call_type", callType)
            put("status", "ringing")
        }
        val res = supabase.insert("calls", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر بدء المكالمة")
        return RepoResult.Success(IncomingCallModel.fromJson(row))
    }

    suspend fun pollIncomingCall(): IncomingCallModel? {
        val myId = myProfileId()
        if (myId <= 0) return null
        val res = supabase.select(
            "calls",
            listOf(
                "callee_id" to "eq.$myId",
                "caller_id" to "neq.$myId",
                "status" to "eq.ringing",
                "select" to "*,caller:profiles!calls_caller_id_fkey(id,name,avatar)",
                "order" to "created_at.desc",
                "limit" to "1"
            )
        )
        val row = res.jsonArray?.optJSONObject(0) ?: return null
        val call = IncomingCallModel.fromJson(row)
        return call.takeIf { it.callerId != myId }
    }

    suspend fun getCallStatus(callId: Int): String? {
        val res = supabase.select("calls", listOf("id" to "eq.$callId", "select" to "status", "limit" to "1"))
        return res.jsonArray?.optJSONObject(0)?.optStr("status")
    }

    suspend fun updateCallStatus(callId: Int, status: String, durationSeconds: Int = 0) {
        val body = JSONObject().put("status", status)
        if (durationSeconds > 0) body.put("duration_seconds", durationSeconds)
        if (status == "ended" || status == "rejected") body.put("ended_at", Instant.now().toString())
        supabase.update("calls", listOf("id" to "eq.$callId"), body)
    }

    // ---- Live Streaming Room ----

    suspend fun startLiveStream(
        title: String,
        category: String = "general",
        description: String? = null,
        isPaid: Boolean = false,
        entryFee: Double = 0.0
    ): RepoResult<LiveStreamModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val uuid = UUID.randomUUID().toString()
        val channel = "live_${myId}_${uuid.take(8)}"
        val cleanTitle = title.ifBlank { "بث مباشر" }
        val body = JSONObject().apply {
            put("uuid", uuid)
            put("user_id", myId)
            put("channel_name", channel)
            put("title", cleanTitle)
            if (!description.isNullOrBlank()) put("description", description)
            put("category", category)
            put("status", "live")
            put("is_paid", isPaid)
            put("entry_fee", entryFee)
        }
        val res = supabase.insert("live_streams", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر بدء البث المباشر")
        // Notify accepted friends that this user started a live stream
        runCatching {
            val fRes = supabase.select(
                "friendships",
                listOf(
                    "status" to "eq.accepted",
                    "or" to "(sender_id.eq.$myId,receiver_id.eq.$myId)",
                    "select" to "sender_id,receiver_id",
                    "limit" to "50"
                )
            )
            val notified = mutableSetOf<Int>()
            fRes.jsonArray?.let { arr ->
                for (i in 0 until arr.length()) {
                    val f = arr.optJSONObject(i) ?: continue
                    val s = f.optIntSafe("sender_id")
                    val r = f.optIntSafe("receiver_id")
                    val friendId = if (s == myId) r else s
                    if (friendId > 0 && friendId != myId && notified.add(friendId)) {
                        supabase.insert(
                            "notifications",
                            JSONObject()
                                .put("user_id", friendId)
                                .put("actor_id", myId)
                                .put("type", "live_stream")
                                .put("message", "بدأ بثاً مباشراً: $cleanTitle"),
                            preferReturn = false
                        )
                    }
                }
            }
        }
        return RepoResult.Success(LiveStreamModel.fromJson(row))
    }

    suspend fun getActiveLiveStreamForUser(userId: Int): LiveStreamModel? {
        if (userId <= 0) return null
        val res = supabase.select(
            "live_streams",
            listOf(
                "user_id" to "eq.$userId",
                "status" to "eq.live",
                "order" to "created_at.desc",
                "limit" to "1"
            )
        )
        return res.jsonArray?.optJSONObject(0)?.let { LiveStreamModel.fromJson(it) }
    }

    suspend fun getLiveStreamByUuid(uuid: String): LiveStreamModel? {
        val res = supabase.select(
            "live_streams",
            listOf(
                "uuid" to "eq.$uuid",
                "select" to "*,user:profiles(id,name,username,avatar,kyc_status)",
                "limit" to "1"
            )
        )
        return res.jsonArray?.optJSONObject(0)?.let { LiveStreamModel.fromJson(it) }
    }

    suspend fun endLiveStream(uuid: String) {
        supabase.update(
            "live_streams",
            listOf("uuid" to "eq.$uuid"),
            JSONObject().put("status", "ended").put("ended_at", Instant.now().toString())
        )
    }

    suspend fun getLiveComments(uuid: String): List<LiveCommentModel> {
        val res = supabase.select(
            "live_stream_comments",
            listOf(
                "stream_uuid" to "eq.$uuid",
                "select" to "*,user:profiles(id,name,avatar)",
                "order" to "created_at.asc",
                "limit" to "60"
            )
        )
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<LiveCommentModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(LiveCommentModel.fromJson(it)) }
        return out
    }

    suspend fun postLiveComment(uuid: String, content: String): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.insert(
            "live_stream_comments",
            JSONObject().put("stream_uuid", uuid).put("user_id", myId).put("content", content)
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإرسال")
    }

    suspend fun sendLiveGift(uuid: String, amount: Double, label: String): RepoResult<String> {
        val res = supabase.rpc(
            "send_live_gift",
            JSONObject().put("p_stream_uuid", uuid).put("p_amount", amount).put("p_label", label)
        )
        val obj = res.jsonObject
        return if (res.isSuccess && obj?.optBool("ok", false) == true) {
            RepoResult.Success("تم إرسال الهدية بنجاح!")
        } else {
            RepoResult.Error(obj?.optStr("message") ?: res.errorMessage ?: "تعذر إرسال الهدية")
        }
    }

    suspend fun incrementLiveHeart(uuid: String) {
        val s = getLiveStreamByUuid(uuid) ?: return
        supabase.update(
            "live_streams",
            listOf("uuid" to "eq.$uuid"),
            JSONObject().put("total_reactions_count", s.totalReactionsCount + 1)
        )
    }

    // ---- Wallet & Badges ----

    suspend fun getWalletOverview(): RepoResult<Triple<WalletStats, List<WalletLogModel>, List<TransactionModel>>> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val pRes = supabase.select("profiles", listOf("id" to "eq.$myId", "select" to "wallet_balance", "limit" to "1"))
        val balance = pRes.jsonArray?.optJSONObject(0)?.optDoubleSafe("wallet_balance") ?: 0.0

        val sRes = supabase.select("app_settings", listOf("id" to "eq.1", "select" to "currency_symbol", "limit" to "1"))
        val curr = sRes.jsonArray?.optJSONObject(0)?.optStr("currency_symbol") ?: "$"

        val lRes = supabase.select(
            "wallet_logs",
            listOf("user_id" to "eq.$myId", "order" to "created_at.desc", "limit" to "30")
        )
        val logs = mutableListOf<WalletLogModel>()
        var credits = 0.0
        var debits = 0.0
        lRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val t = obj.optStr("type") ?: "credit"
                val amt = obj.optDoubleSafe("amount")
                if (t == "credit") credits += amt else debits += amt
                logs.add(
                    WalletLogModel(
                        id = obj.optIntSafe("id"),
                        type = t,
                        formattedAmount = String.format("%.2f", amt),
                        action = obj.optStr("action") ?: "",
                        description = obj.optStr("description"),
                        date = obj.optStr("created_at")?.take(10) ?: "",
                        time = obj.optStr("created_at")?.drop(11)?.take(5) ?: ""
                    )
                )
            }
        }
        val stats = WalletStats(
            currencySymbol = curr,
            balance = balance,
            formattedBalance = String.format("%.2f", balance),
            totalCredits = String.format("%.2f", credits),
            totalDebits = String.format("%.2f", debits),
            monthCredits = String.format("%.2f", credits),
            monthDebits = String.format("%.2f", debits)
        )
        return RepoResult.Success(Triple(stats, logs, emptyList()))
    }

    suspend fun submitOfflineDeposit(
        context: Context,
        amount: Double,
        referenceId: String,
        receiptUri: Uri,
        note: String?
    ): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        supabase.uploadUri(context, receiptUri, "receipts/$myId")
            .onFailure { return RepoResult.Error(it.message ?: "فشل رفع الإيصال") }
        val res = supabase.insert(
            "support_tickets",
            JSONObject().apply {
                put("user_id", myId)
                put("subject", "طلب شحن محفظة: $amount")
                put("category", "Wallet")
                put("priority", "high")
                put("message", "المبلغ: $amount | المرجع: $referenceId | ملاحظة: ${note.orEmpty()}")
            }
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الإرسال")
    }

    suspend fun getBadges(): RepoResult<Triple<String, List<BadgeModel>, List<UserBadgeModel>>> {
        val myId = myProfileId()
        val pRes = supabase.select("profiles", listOf("id" to "eq.$myId", "select" to "wallet_balance", "limit" to "1"))
        val balance = pRes.jsonArray?.optJSONObject(0)?.optDoubleSafe("wallet_balance") ?: 0.0

        val bRes = supabase.select("badges", listOf("order" to "price.asc"))
        val ownedRes = if (myId > 0) supabase.select("user_badges", listOf("user_id" to "eq.$myId", "select" to "*,badge:badges(*)")) else null

        val ownedList = mutableListOf<UserBadgeModel>()
        val ownedIds = mutableSetOf<Int>()
        ownedRes?.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let {
                    val m = UserBadgeModel.fromJson(it)
                    ownedList.add(m)
                    ownedIds.add(m.badgeId)
                }
            }
        }

        val avail = mutableListOf<BadgeModel>()
        bRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { obj ->
                    val b = BadgeModel.fromJson(obj)
                    avail.add(b.copy(isOwned = b.id in ownedIds, formattedPrice = "$${String.format("%.2f", b.price)}"))
                }
            }
        }
        return RepoResult.Success(Triple("$${String.format("%.2f", balance)}", avail, ownedList))
    }

    suspend fun buyBadge(id: Int): RepoResult<String> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.upsert("user_badges", JSONObject().put("user_id", myId).put("badge_id", id).put("is_equipped", true))
        return if (res.isSuccess) RepoResult.Success("تم اقتناء الشارة!") else RepoResult.Error(res.errorMessage ?: "تعذر الشراء")
    }

    suspend fun equipBadge(id: Int): RepoResult<String> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        supabase.update("user_badges", listOf("user_id" to "eq.$myId"), JSONObject().put("is_equipped", false))
        supabase.update("user_badges", listOf("user_id" to "eq.$myId", "badge_id" to "eq.$id"), JSONObject().put("is_equipped", true))
        supabase.update("profiles", listOf("id" to "eq.$myId"), JSONObject().put("equipped_badge_id", id))
        return RepoResult.Success("تم تفعيل الشارة!")
    }

    // ---- Marketplace ----

    suspend fun getMarketplaceCategories(): List<CategoryModel> {
        val res = supabase.select("marketplace_categories", listOf("order" to "id.asc"))
        val arr = res.jsonArray ?: return emptyList()
        val out = mutableListOf<CategoryModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(CategoryModel.fromJson(it)) }
        return out
    }

    suspend fun getProducts(
        page: Int = 1,
        categoryId: Int? = null,
        query: String? = null,
        condition: String? = null,
        country: String = "all"
    ): RepoResult<Pair<List<ProductModel>, Boolean>> {
        val params = mutableListOf(
            "select" to "*,seller:profiles(id,name,username,avatar),category:marketplace_categories(id,name,slug)",
            "order" to "created_at.desc",
            "limit" to "20",
            "offset" to ((page - 1) * 20).toString()
        )
        if (categoryId != null) params.add("category_id" to "eq.$categoryId")
        if (!condition.isNullOrBlank()) params.add("condition" to "eq.$condition")
        if (!query.isNullOrBlank()) params.add("title" to "ilike.*${query.trim()}*")
        val res = supabase.select("marketplace_products", params)
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "تعذر تحميل المنتجات")
        val arr = res.jsonArray ?: JSONArray()
        val out = mutableListOf<ProductModel>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(ProductModel.fromJson(it)) }
        return RepoResult.Success(out to (arr.length() >= 20))
    }

    suspend fun getMyListings(): List<ProductModel> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "marketplace_products",
            listOf("user_id" to "eq.$myId", "select" to "*,seller:profiles(id,name,username,avatar)", "order" to "created_at.desc")
        )
        val out = mutableListOf<ProductModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(ProductModel.fromJson(it)) }
        }
        return out
    }

    suspend fun createProduct(
        context: Context,
        title: String,
        description: String,
        price: Double,
        categoryId: Int,
        condition: String,
        location: String?,
        imageUris: List<Uri>
    ): RepoResult<ProductModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        var primaryUrl: String? = null
        imageUris.firstOrNull()?.let { uri ->
            supabase.uploadUri(context, uri, "marketplace/$myId")
                .onSuccess { primaryUrl = it.first }
                .onFailure { return RepoResult.Error(it.message ?: "فشل رفع صورة المنتج") }
        }
        val body = JSONObject().apply {
            put("user_id", myId)
            put("title", title)
            put("slug", "prod-${System.currentTimeMillis()}")
            put("description", description)
            put("price", price)
            put("category_id", categoryId)
            put("condition", condition)
            if (!location.isNullOrBlank()) put("location", location)
            if (!primaryUrl.isNullOrBlank()) put("primary_image_url", primaryUrl)
        }
        val res = supabase.insert("marketplace_products", body)
        val row = res.jsonArray?.optJSONObject(0)
            ?: return RepoResult.Error(res.errorMessage ?: "تعذر إضافة المنتج")
        return RepoResult.Success(ProductModel.fromJson(row))
    }

    suspend fun toggleSaveProduct(productId: Int): Boolean = true

    // ---- Fan Pages ----

    suspend fun getFanPages(query: String? = null, page: Int = 1): Pair<List<FanPageModel>, List<FanPageModel>> {
        val myId = myProfileId()
        val followedIds = mutableSetOf<Int>()
        if (myId > 0) {
            supabase.select("fan_page_followers", listOf("user_id" to "eq.$myId", "select" to "page_id"))
                .jsonArray?.let { arr ->
                    for (i in 0 until arr.length()) arr.optJSONObject(i)?.optIntSafe("page_id")?.let { followedIds.add(it) }
                }
        }
        val params = mutableListOf("order" to "followers_count.desc", "limit" to "30")
        if (!query.isNullOrBlank()) params.add("name" to "ilike.*${query.trim()}*")
        val res = supabase.select("fan_pages", params)
        val allPages = mutableListOf<FanPageModel>()
        val myPages = mutableListOf<FanPageModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val p = FanPageModel.fromJson(obj).copy(
                    isFollowing = obj.optIntSafe("id") in followedIds,
                    canManage = obj.optIntSafe("owner_id") == myId
                )
                allPages.add(p)
                if (p.canManage) myPages.add(p)
            }
        }
        return allPages to myPages
    }

    suspend fun toggleFollowFanPage(slug: String): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val pRes = supabase.select("fan_pages", listOf("slug" to "eq.$slug", "select" to "id,followers_count", "limit" to "1"))
        val pObj = pRes.jsonArray?.optJSONObject(0) ?: return RepoResult.Error("الصفحة غير موجودة")
        val pageId = pObj.optIntSafe("id")
        val cnt = pObj.optIntSafe("followers_count")

        val check = supabase.select("fan_page_followers", listOf("page_id" to "eq.$pageId", "user_id" to "eq.$myId"))
        val exists = (check.jsonArray?.length() ?: 0) > 0
        return if (exists) {
            supabase.delete("fan_page_followers", listOf("page_id" to "eq.$pageId", "user_id" to "eq.$myId"))
            supabase.update("fan_pages", listOf("id" to "eq.$pageId"), JSONObject().put("followers_count", (cnt - 1).coerceAtLeast(0)))
            RepoResult.Success(false)
        } else {
            supabase.upsert("fan_page_followers", JSONObject().put("page_id", pageId).put("user_id", myId))
            supabase.update("fan_pages", listOf("id" to "eq.$pageId"), JSONObject().put("followers_count", cnt + 1))
            RepoResult.Success(true)
        }
    }

    suspend fun createFanPage(name: String, categoryName: String, description: String): RepoResult<FanPageModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("owner_id", myId)
            put("name", name)
            put("slug", "page-${System.currentTimeMillis()}")
            put("category_name", categoryName.ifBlank { "Creator" })
            put("description", description)
        }
        val res = supabase.insert("fan_pages", body)
        val row = res.jsonArray?.optJSONObject(0) ?: return RepoResult.Error(res.errorMessage ?: "تعذر إنشاء الصفحة")
        return RepoResult.Success(FanPageModel.fromJson(row).copy(canManage = true))
    }

    // ---- Blogs, Events, Forum, Threads, Support, Extras, Settings ----

    suspend fun getBlogs(page: Int = 1): List<BlogModel> {
        val res = supabase.select(
            "blogs",
            listOf("select" to "*,author:profiles(id,name,avatar)", "order" to "created_at.desc", "limit" to "25")
        )
        val out = mutableListOf<BlogModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(BlogModel.fromJson(it)) }
        }
        return out
    }

    suspend fun getEvents(page: Int = 1): Triple<List<EventModel>, List<EventModel>, List<EventModel>> {
        val myId = myProfileId()
        val res = supabase.select(
            "events",
            listOf("select" to "*,host:profiles!events_host_id_fkey(id,name,avatar)", "order" to "created_at.desc", "limit" to "25")
        )
        val discover = mutableListOf<EventModel>()
        val hosted = mutableListOf<EventModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val ev = EventModel.fromJson(obj)
                discover.add(ev)
                if (obj.optIntSafe("host_id") == myId) hosted.add(ev)
            }
        }
        return Triple(discover, emptyList(), hosted)
    }

    suspend fun attendEvent(eventId: Int, status: String): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.upsert(
            "event_attendees",
            JSONObject().put("event_id", eventId).put("user_id", myId).put("status", status),
            onConflict = "event_id,user_id"
        )
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "تعذر التسجيل")
    }

    suspend fun getForumData(search: String? = null, categoryId: Int? = null): Pair<List<ForumCategoryModel>, List<ForumTopicModel>> {
        val cRes = supabase.select("forum_categories", listOf("order" to "id.asc"))
        val cats = mutableListOf<ForumCategoryModel>()
        cRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { cats.add(ForumCategoryModel.fromJson(it)) }
        }

        val tParams = mutableListOf(
            "select" to "*,user:profiles(id,name,avatar),category:forum_categories(id,name)",
            "order" to "is_pinned.desc,created_at.desc",
            "limit" to "30"
        )
        if (categoryId != null) tParams.add("category_id" to "eq.$categoryId")
        if (!search.isNullOrBlank()) tParams.add("title" to "ilike.*${search.trim()}*")
        val tRes = supabase.select("forum_topics", tParams)
        val topics = mutableListOf<ForumTopicModel>()
        tRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { topics.add(ForumTopicModel.fromJson(it)) }
        }
        return cats to topics
    }

    suspend fun getForumTopic(slug: String): ForumTopicModel? {
        val tRes = supabase.select(
            "forum_topics",
            listOf("slug" to "eq.$slug", "select" to "*,user:profiles(id,name,avatar),category:forum_categories(id,name)", "limit" to "1")
        )
        val tObj = tRes.jsonArray?.optJSONObject(0) ?: return null
        val topicId = tObj.optIntSafe("id")
        val rRes = supabase.select(
            "forum_replies",
            listOf("topic_id" to "eq.$topicId", "select" to "*,user:profiles(id,name,avatar)", "order" to "created_at.asc")
        )
        val replies = mutableListOf<ForumReplyModel>()
        rRes.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { replies.add(ForumReplyModel.fromJson(it)) }
        }
        return ForumTopicModel.fromJson(tObj).copy(replies = replies)
    }

    suspend fun createForumTopic(categoryId: Int, title: String, content: String): RepoResult<ForumTopicModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject().apply {
            put("category_id", categoryId)
            put("user_id", myId)
            put("title", title)
            put("slug", "topic-${System.currentTimeMillis()}")
            put("content", content)
        }
        val res = supabase.insert("forum_topics", body)
        val row = res.jsonArray?.optJSONObject(0) ?: return RepoResult.Error(res.errorMessage ?: "فشل إنشاء الموضوع")
        return RepoResult.Success(ForumTopicModel.fromJson(row))
    }

    suspend fun postForumReply(slug: String, content: String): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val tRes = supabase.select("forum_topics", listOf("slug" to "eq.$slug", "select" to "id,replies_count", "limit" to "1"))
        val tObj = tRes.jsonArray?.optJSONObject(0) ?: return RepoResult.Error("الموضوع غير موجود")
        val tid = tObj.optIntSafe("id")
        val cnt = tObj.optIntSafe("replies_count")
        val res = supabase.insert("forum_replies", JSONObject().put("topic_id", tid).put("user_id", myId).put("content", content))
        if (res.isSuccess) {
            supabase.update("forum_topics", listOf("id" to "eq.$tid"), JSONObject().put("replies_count", cnt + 1))
            return RepoResult.Success(true)
        }
        return RepoResult.Error(res.errorMessage ?: "فشل إرسال الرد")
    }

    suspend fun getThreads(page: Int = 1): List<ThreadModel> {
        val res = supabase.select(
            "threads",
            listOf("select" to "*,user:profiles(id,name,avatar)", "order" to "created_at.desc", "limit" to "30")
        )
        val out = mutableListOf<ThreadModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(ThreadModel.fromJson(it)) }
        }
        return out
    }

    suspend fun createThread(content: String): RepoResult<ThreadModel> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val res = supabase.insert("threads", JSONObject().put("user_id", myId).put("content", content))
        val row = res.jsonArray?.optJSONObject(0) ?: return RepoResult.Error(res.errorMessage ?: "فشل النشر")
        return RepoResult.Success(ThreadModel.fromJson(row))
    }

    suspend fun reactThread(id: Int): Boolean {
        val tRes = supabase.select("threads", listOf("id" to "eq.$id", "select" to "likes_count", "limit" to "1"))
        val cnt = tRes.jsonArray?.optJSONObject(0)?.optIntSafe("likes_count") ?: 0
        return supabase.update("threads", listOf("id" to "eq.$id"), JSONObject().put("likes_count", cnt + 1)).isSuccess
    }

    suspend fun getTickets(page: Int = 1): List<TicketModel> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "support_tickets",
            listOf("user_id" to "eq.$myId", "order" to "created_at.desc", "limit" to "30")
        )
        val out = mutableListOf<TicketModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(TicketModel.fromJson(it)) }
        }
        return out
    }

    suspend fun createTicket(subject: String, category: String, priority: String, message: String): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject()
            .put("user_id", myId)
            .put("subject", subject)
            .put("category", category)
            .put("priority", priority)
            .put("message", message)
        val res = supabase.insert("support_tickets", body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل إرسال التذكرة")
    }

    suspend fun getSavedPosts(): List<PostModel> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "saved_posts",
            listOf(
                "user_id" to "eq.$myId",
                "select" to "post:posts(*,user:profiles!posts_user_id_fkey(*),media:post_media(*))",
                "order" to "created_at.desc"
            )
        )
        val out = mutableListOf<PostModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.optJSONObject("post")?.let {
                    out.add(PostModel.fromJson(it).copy(isSaved = true))
                }
            }
        }
        return out
    }

    suspend fun getMemories(): List<PostModel> {
        val myId = myProfileId()
        if (myId <= 0) return emptyList()
        val res = supabase.select(
            "posts",
            listOf(
                "user_id" to "eq.$myId",
                "select" to "*,user:profiles!posts_user_id_fkey(*),media:post_media(*)",
                "order" to "created_at.asc",
                "limit" to "15"
            )
        )
        val out = mutableListOf<PostModel>()
        res.jsonArray?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { out.add(PostModel.fromJson(it)) }
        }
        return out
    }

    suspend fun getCommonUsers(): List<UserModel> {
        val myId = myProfileId()
        val params = mutableListOf("order" to "followers_count.desc", "limit" to "20")
        if (myId > 0) params.add("id" to "neq.$myId")
        return supabase.select("profiles", params).jsonArray?.toUserList() ?: emptyList()
    }

    suspend fun updateGeneralSettings(fields: Map<String, String>): RepoResult<UserModel?> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject()
        fields.forEach { (k, v) -> if (v.isNotBlank()) body.put(k, v) }
        val res = supabase.update("profiles", listOf("id" to "eq.$myId"), body)
        if (!res.isSuccess) return RepoResult.Error(res.errorMessage ?: "فشل الحفظ")
        val row = res.jsonArray?.optJSONObject(0)
        row?.let { prefs.setCachedUserJson(it.toString()) }
        return RepoResult.Success(row?.let { UserModel.fromJson(it) })
    }

    suspend fun updatePrivacySettings(privacyProfile: String, privacyPosts: String, onlineStatus: Boolean): RepoResult<Boolean> {
        val myId = myProfileId()
        if (myId <= 0) return RepoResult.Error("يرجى تسجيل الدخول")
        val body = JSONObject()
            .put("privacy_profile", privacyProfile)
            .put("privacy_posts", privacyPosts)
            .put("privacy_online_status", onlineStatus)
        val res = supabase.update("profiles", listOf("id" to "eq.$myId"), body)
        return if (res.isSuccess) RepoResult.Success(true) else RepoResult.Error(res.errorMessage ?: "فشل الحفظ")
    }

    suspend fun changePassword(current: String, newPass: String, confirm: String): RepoResult<String> {
        if (newPass != confirm) return RepoResult.Error("كلمات المرور غير متطابقة")
        val res = supabase.authUpdatePassword(newPass)
        return if (res.isSuccess) RepoResult.Success("تم تحديث كلمة المرور بنجاح")
        else RepoResult.Error(res.errorMessage ?: "تعذر تحديث كلمة المرور")
    }
}
