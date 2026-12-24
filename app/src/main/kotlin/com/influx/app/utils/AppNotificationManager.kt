package com.influx.app.utils

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.influx.app.MainActivity
import com.influx.app.R
import com.influx.app.data.models.IncomingCallModel
import com.influx.app.data.models.LiveStreamModel
import com.influx.app.data.models.NotificationModel

data class NotificationDeepLink(
    val type: String = "",
    val notifId: Int = 0,
    val postId: Int = 0,
    val groupId: Int = 0,
    val userId: Int = 0,
    val streamUuid: String = "",
    val callId: Int = 0,
    val callChannel: String = "",
    val callName: String = "",
    val callType: String = "audio"
)

object AppNotificationManager {
    const val CHANNEL_SOCIAL = "abotalal_social"
    const val CHANNEL_FRIENDS = "abotalal_friends"
    const val CHANNEL_LIVE = "abotalal_live"
    const val CHANNEL_CALLS = "abotalal_calls"

    const val EXTRA_NOTIF_TYPE = "abotalal_notif_type"
    const val EXTRA_NOTIF_ID = "abotalal_notif_id"
    const val EXTRA_POST_ID = "abotalal_post_id"
    const val EXTRA_GROUP_ID = "abotalal_group_id"
    const val EXTRA_USER_ID = "abotalal_user_id"
    const val EXTRA_STREAM_UUID = "abotalal_stream_uuid"
    const val EXTRA_CALL_ID = "abotalal_call_id"
    const val EXTRA_CALL_CHANNEL = "abotalal_call_channel"
    const val EXTRA_CALL_NAME = "abotalal_call_name"
    const val EXTRA_CALL_TYPE = "abotalal_call_type"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val social = NotificationChannel(
            CHANNEL_SOCIAL,
            "التفاعلات والنشاط",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "إشعارات الإعجابات والتعليقات والمشاركات والمتابعات"
        }

        val friends = NotificationChannel(
            CHANNEL_FRIENDS,
            "الأصدقاء",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "إشعارات طلبات الصداقة والرد عليها"
        }

        val live = NotificationChannel(
            CHANNEL_LIVE,
            "البث المباشر",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات عند بدء بث مباشر جديد"
            enableVibration(true)
        }

        val calls = NotificationChannel(
            CHANNEL_CALLS,
            "المكالمات الواردة",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "تنبيهات المكالمات الصوتية والمرئية"
            enableVibration(true)
        }

        nm.createNotificationChannels(listOf(social, friends, live, calls))
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showForModel(context: Context, notif: NotificationModel) {
        val channel = when (notif.type) {
            "friend_request", "friend_accepted", "friend_rejected" -> CHANNEL_FRIENDS
            "live_stream" -> CHANNEL_LIVE
            else -> CHANNEL_SOCIAL
        }
        val title = when (notif.type) {
            "reaction", "like" -> "إعجاب جديد"
            "comment" -> "تعليق جديد"
            "share" -> "مشاركة منشورك"
            "follow" -> "متابع جديد"
            "friend_request" -> "طلب صداقة جديد"
            "friend_accepted" -> "تم قبول طلب الصداقة"
            "friend_rejected" -> "رد على طلب الصداقة"
            "live_stream" -> "بث مباشر الآن"
            "story_reply" -> "رد على قصتك"
            else -> "إشعار جديد • ABOTALAL"
        }
        val body = "${notif.actorName} ${notif.message}".trim()
        val deepLink = NotificationDeepLink(
            type = notif.type,
            notifId = notif.id,
            postId = notif.postId ?: 0,
            groupId = notif.groupId ?: 0,
            userId = notif.userId ?: 0
        )
        postNotification(
            context = context,
            notificationId = ("notif_${notif.id}").hashCode(),
            channelId = channel,
            title = title,
            body = body,
            deepLink = deepLink,
            highPriority = channel != CHANNEL_SOCIAL
        )
    }

    fun showLiveStream(context: Context, stream: LiveStreamModel) {
        val hostName = stream.broadcasterName.ifBlank { "مستخدم" }
        val deepLink = NotificationDeepLink(
            type = "live_stream",
            userId = stream.userId,
            streamUuid = stream.uuid
        )
        postNotification(
            context = context,
            notificationId = ("live_${stream.uuid}").hashCode(),
            channelId = CHANNEL_LIVE,
            title = "🔴 بث مباشر الآن",
            body = "$hostName بدأ بثاً مباشراً: ${stream.title}",
            deepLink = deepLink,
            highPriority = true
        )
    }

    fun showIncomingCall(context: Context, call: IncomingCallModel) {
        val label = if (call.callType == "video") "مكالمة فيديو واردة" else "مكالمة صوتية واردة"
        val deepLink = NotificationDeepLink(
            type = "call",
            callId = call.id,
            callChannel = call.channelName,
            callName = call.callerName,
            callType = call.callType,
            userId = call.callerId
        )
        postNotification(
            context = context,
            notificationId = ("call_${call.id}").hashCode(),
            channelId = CHANNEL_CALLS,
            title = label,
            body = "من ${call.callerName} — اضغط للرد",
            deepLink = deepLink,
            highPriority = true
        )
    }

    private fun postNotification(
        context: Context,
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
        deepLink: NotificationDeepLink,
        highPriority: Boolean
    ) {
        ensureChannels(context)
        if (!canPostNotifications(context)) return

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIF_TYPE, deepLink.type)
            putExtra(EXTRA_NOTIF_ID, deepLink.notifId)
            putExtra(EXTRA_POST_ID, deepLink.postId)
            putExtra(EXTRA_GROUP_ID, deepLink.groupId)
            putExtra(EXTRA_USER_ID, deepLink.userId)
            putExtra(EXTRA_STREAM_UUID, deepLink.streamUuid)
            putExtra(EXTRA_CALL_ID, deepLink.callId)
            putExtra(EXTRA_CALL_CHANNEL, deepLink.callChannel)
            putExtra(EXTRA_CALL_NAME, deepLink.callName)
            putExtra(EXTRA_CALL_TYPE, deepLink.callType)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pendingIntent)
            .setPriority(
                if (highPriority) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )

        if (deepLink.type == "call") {
            builder.setCategory(NotificationCompat.CATEGORY_CALL)
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        }
    }

    fun parseIntent(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        val type = intent.getStringExtra(EXTRA_NOTIF_TYPE)?.trim().orEmpty()
        if (type.isBlank()) return null
        return NotificationDeepLink(
            type = type,
            notifId = intent.getIntExtra(EXTRA_NOTIF_ID, 0),
            postId = intent.getIntExtra(EXTRA_POST_ID, 0),
            groupId = intent.getIntExtra(EXTRA_GROUP_ID, 0),
            userId = intent.getIntExtra(EXTRA_USER_ID, 0),
            streamUuid = intent.getStringExtra(EXTRA_STREAM_UUID).orEmpty(),
            callId = intent.getIntExtra(EXTRA_CALL_ID, 0),
            callChannel = intent.getStringExtra(EXTRA_CALL_CHANNEL).orEmpty(),
            callName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty(),
            callType = intent.getStringExtra(EXTRA_CALL_TYPE) ?: "audio"
        )
    }

    fun clearIntentExtras(intent: Intent?) {
        if (intent == null) return
        listOf(
            EXTRA_NOTIF_TYPE,
            EXTRA_NOTIF_ID,
            EXTRA_POST_ID,
            EXTRA_GROUP_ID,
            EXTRA_USER_ID,
            EXTRA_STREAM_UUID,
            EXTRA_CALL_ID,
            EXTRA_CALL_CHANNEL,
            EXTRA_CALL_NAME,
            EXTRA_CALL_TYPE
        ).forEach { intent.removeExtra(it) }
    }
}
