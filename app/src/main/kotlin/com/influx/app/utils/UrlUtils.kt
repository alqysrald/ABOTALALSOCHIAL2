package com.influx.app.utils

import android.net.Uri
import com.influx.app.config.AppConfig

object UrlUtils {

    fun getFullUrl(path: String?): String {
        if (path.isNullOrBlank()) return ""
        val trimmed = path.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        val cleanPath = trimmed.trimStart('/')
        val base = AppConfig.SUPABASE_URL.trimEnd('/')
        return if (cleanPath.startsWith("storage/v1/object/")) {
            "$base/$cleanPath"
        } else {
            "$base/storage/v1/object/public/${AppConfig.SUPABASE_STORAGE_BUCKET}/$cleanPath"
        }
    }

    fun avatarFallbackUrl(name: String?): String {
        val safeName = Uri.encode(name?.ifBlank { "User" } ?: "User")
        return "https://ui-avatars.com/api/?name=$safeName&background=3EAFFF&color=FFFFFF&bold=true"
    }
}
