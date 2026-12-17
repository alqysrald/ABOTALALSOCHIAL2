package com.influx.app.config

object AppConfig {
    const val APP_NAME = "أبوطلال"
    const val SUPABASE_URL = "https://smwfeczzuqziavaskcur.supabase.co"
    const val SUPABASE_PUBLISHABLE_KEY = "sb_publishable_G1cGsxLWnOsPjUQvquUb2Q_ezSOQ8xZ"
    const val SUPABASE_STORAGE_BUCKET = "media"
    const val BASE_URL = "https://smwfeczzuqziavaskcur.supabase.co"
    const val WEB_DOMAIN = "smwfeczzuqziavaskcur.supabase.co"
    const val DEEP_LINK_SCHEME = "abutalal"
    const val APP_VERSION = "2.1.0"
    const val DEFAULT_LANGUAGE = "ar"

    val webBaseUrl: String
        get() = SUPABASE_URL.trimEnd('/')
}
