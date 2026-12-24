package com.influx.app.data.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.influx.app.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SupabaseResponse(
    val statusCode: Int,
    val isSuccess: Boolean,
    val rawBody: String,
    val jsonObject: JSONObject? = null,
    val jsonArray: JSONArray? = null,
    val totalCount: Int? = null,
    val errorMessage: String? = null,
    val isMissingSchema: Boolean = false
)

class SupabaseClient {

    @Volatile
    var accessToken: String? = null

    @Volatile
    var refreshToken: String? = null

    @Volatile
    var authUid: String? = null

    @Volatile
    var currentProfileId: Int = 0

    @Volatile
    var languageCode: String = AppConfig.DEFAULT_LANGUAGE

    var onTokensUpdated: ((accessToken: String?, refreshToken: String?, authUid: String?) -> Unit)? = null
    var onUnauthorized: (() -> Unit)? = null

    private val refreshMutex = Mutex()

    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
        redactHeader("Authorization")
        redactHeader("apikey")
    }

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(logging)
        .build()

    private fun baseUrl(): String = AppConfig.SUPABASE_URL.trimEnd('/')
    private fun apiKey(): String = AppConfig.SUPABASE_PUBLISHABLE_KEY

    private fun activeBearer(): String = accessToken?.takeIf { it.isNotBlank() } ?: apiKey()

    private fun Request.Builder.applySupabaseHeaders(useUserToken: Boolean = true): Request.Builder {
        header("apikey", apiKey())
        val bearer = if (useUserToken) activeBearer() else apiKey()
        header("Authorization", "Bearer $bearer")
        header("Accept", "application/json")
        header("Accept-Language", languageCode)
        return this
    }

    // =========================================================================
    // GoTrue Auth (/auth/v1)
    // =========================================================================

    suspend fun authSignIn(email: String, password: String): SupabaseResponse = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
        executeAuthPost("${baseUrl()}/auth/v1/token?grant_type=password", body)
    }

    suspend fun authSignUp(email: String, password: String, metadata: JSONObject): SupabaseResponse = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("email", email.trim())
            .put("password", password)
            .put("data", metadata)
        executeAuthPost("${baseUrl()}/auth/v1/signup", body)
    }

    suspend fun authRecover(email: String): SupabaseResponse = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email.trim())
        executeAuthPost("${baseUrl()}/auth/v1/recover", body)
    }

    suspend fun authResend(email: String): SupabaseResponse = withContext(Dispatchers.IO) {
        val body = JSONObject()
            .put("type", "signup")
            .put("email", email.trim())
        executeAuthPost("${baseUrl()}/auth/v1/resend", body)
    }

    suspend fun authUpdatePassword(newPassword: String): SupabaseResponse = withContext(Dispatchers.IO) {
        val body = JSONObject().put("password", newPassword)
        executeRaw(
            Request.Builder()
                .url("${baseUrl()}/auth/v1/user")
                .put(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .applySupabaseHeaders(useUserToken = true)
                .build(),
            retryOn401 = true
        )
    }

    suspend fun authSignOut() = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank()) return@withContext
        runCatching {
            val req = Request.Builder()
                .url("${baseUrl()}/auth/v1/logout")
                .post("{}".toRequestBody("application/json; charset=utf-8".toMediaType()))
                .applySupabaseHeaders(useUserToken = true)
                .build()
            httpClient.newCall(req).execute().use { }
        }
    }

    private suspend fun refreshSessionInternal(): Boolean = refreshMutex.withLock {
        val rt = refreshToken?.takeIf { it.isNotBlank() } ?: return@withLock false
        val body = JSONObject().put("refresh_token", rt)
        val res = executeAuthPost("${baseUrl()}/auth/v1/token?grant_type=refresh_token", body)
        val obj = res.jsonObject
        val newAccess = obj?.optString("access_token")?.takeIf { it.isNotBlank() }
        val newRefresh = obj?.optString("refresh_token")?.takeIf { it.isNotBlank() } ?: rt
        val uid = obj?.optJSONObject("user")?.optString("id")?.takeIf { it.isNotBlank() } ?: authUid
        if (res.isSuccess && newAccess != null) {
            accessToken = newAccess
            refreshToken = newRefresh
            authUid = uid
            onTokensUpdated?.invoke(newAccess, newRefresh, uid)
            true
        } else {
            false
        }
    }

    private fun executeAuthPost(url: String, body: JSONObject): SupabaseResponse {
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = false)
            .build()
        return executeSync(req)
    }

    // =========================================================================
    // PostgREST (/rest/v1)
    // =========================================================================

    suspend fun select(
        table: String,
        params: List<Pair<String, String>> = emptyList(),
        withCount: Boolean = false
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val urlBuilder = "${baseUrl()}/rest/v1/$table".toHttpUrlOrNull()!!.newBuilder()
        params.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val builder = Request.Builder()
            .url(urlBuilder.build())
            .get()
            .applySupabaseHeaders(useUserToken = true)
        if (withCount) {
            builder.header("Prefer", "count=exact")
        }
        executeRaw(builder.build(), retryOn401 = true)
    }

    suspend fun count(
        table: String,
        filters: List<Pair<String, String>> = emptyList()
    ): Int {
        val params = filters + ("select" to "id") + ("limit" to "1")
        val res = select(table, params, withCount = true)
        return res.totalCount ?: (res.jsonArray?.length() ?: 0)
    }

    suspend fun insert(
        table: String,
        body: JSONObject,
        preferReturn: Boolean = true
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/$table")
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = true)
            .header("Prefer", if (preferReturn) "return=representation" else "return=minimal")
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun upsert(
        table: String,
        body: JSONObject,
        onConflict: String? = null
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val url = if (!onConflict.isNullOrBlank()) {
            "${baseUrl()}/rest/v1/$table?on_conflict=$onConflict"
        } else {
            "${baseUrl()}/rest/v1/$table"
        }
        val req = Request.Builder()
            .url(url)
            .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = true)
            .header("Prefer", "resolution=merge-duplicates,return=representation")
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun update(
        table: String,
        filters: List<Pair<String, String>>,
        body: JSONObject
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val urlBuilder = "${baseUrl()}/rest/v1/$table".toHttpUrlOrNull()!!.newBuilder()
        filters.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .patch(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = true)
            .header("Prefer", "return=representation")
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun delete(
        table: String,
        filters: List<Pair<String, String>>
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val urlBuilder = "${baseUrl()}/rest/v1/$table".toHttpUrlOrNull()!!.newBuilder()
        filters.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
        val req = Request.Builder()
            .url(urlBuilder.build())
            .delete()
            .applySupabaseHeaders(useUserToken = true)
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun rpc(
        functionName: String,
        params: JSONObject = JSONObject()
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${baseUrl()}/rest/v1/rpc/$functionName")
            .post(params.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = true)
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun invokeEdgeFunction(
        functionName: String,
        payload: JSONObject = JSONObject()
    ): SupabaseResponse = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("${baseUrl()}/functions/v1/$functionName")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .applySupabaseHeaders(useUserToken = true)
            .build()
        executeRaw(req, retryOn401 = true)
    }

    suspend fun checkEdgeFunctionStatus(functionName: String): Int = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${baseUrl()}/functions/v1/$functionName")
                .method("OPTIONS", null)
                .applySupabaseHeaders(useUserToken = false)
                .build()
            httpClient.newCall(req).execute().use { it.code }
        } catch (_: Exception) {
            -1
        }
    }

    // =========================================================================
    // Storage (/storage/v1)
    // =========================================================================

    suspend fun uploadUri(
        context: Context,
        uri: Uri,
        folder: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri) ?: "image/jpeg"
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType) ?: "jpg"
            var rawName = "upload_${System.currentTimeMillis()}.$ext"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) rawName = c.getString(idx) ?: rawName
                }
            }
            val safeName = rawName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val objectPath = "$folder/${UUID.randomUUID().toString().take(8)}_$safeName"

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16384)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > 25 * 1024 * 1024) {
                        return@withContext Result.failure(IllegalArgumentException("الحد الأقصى لحجم الملف 25 ميجابايت"))
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return@withContext Result.failure(IllegalStateException("تعذر قراءة الملف المختار"))

            val mediaType = if (mimeType.startsWith("video/")) "video" else "image"
            val uploadUrl = "${baseUrl()}/storage/v1/object/${AppConfig.SUPABASE_STORAGE_BUCKET}/$objectPath"
            val reqBody: RequestBody = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
            val req = Request.Builder()
                .url(uploadUrl)
                .post(reqBody)
                .applySupabaseHeaders(useUserToken = true)
                .header("x-upsert", "true")
                .build()
            val res = executeRaw(req, retryOn401 = true)
            if (!res.isSuccess) {
                return@withContext Result.failure(IllegalStateException(res.errorMessage ?: "فشل رفع الملف (${res.statusCode})"))
            }
            val publicUrl = "${baseUrl()}/storage/v1/object/public/${AppConfig.SUPABASE_STORAGE_BUCKET}/$objectPath"
            Result.success(publicUrl to mediaType)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // =========================================================================
    // Low-level execution + 401 refresh + schema diagnostics
    // =========================================================================

    private suspend fun executeRaw(request: Request, retryOn401: Boolean): SupabaseResponse {
        val res = executeSync(request)
        val shouldRefresh = retryOn401 &&
            !refreshToken.isNullOrBlank() &&
            (res.statusCode == 401 || res.rawBody.contains("JWT expired", ignoreCase = true))

        if (shouldRefresh) {
            val refreshed = refreshSessionInternal()
            if (refreshed) {
                val retried = request.newBuilder()
                    .header("Authorization", "Bearer ${activeBearer()}")
                    .build()
                return executeSync(retried)
            } else if (!accessToken.isNullOrBlank()) {
                onUnauthorized?.invoke()
            }
        }
        return res
    }

    private fun executeSync(request: Request): SupabaseResponse {
        return try {
            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val trimmed = raw.trim()
                val jObj = if (trimmed.startsWith("{")) runCatching { JSONObject(trimmed) }.getOrNull() else null
                val jArr = if (trimmed.startsWith("[")) runCatching { JSONArray(trimmed) }.getOrNull() else null

                val contentRange = response.header("Content-Range")
                val totalCount = contentRange?.substringAfter("/")?.toIntOrNull()

                val isMissingSchema = (jObj?.optString("code") == "42P01") ||
                    raw.contains("relation", ignoreCase = true) && raw.contains("does not exist", ignoreCase = true) ||
                    raw.contains("Could not find the table", ignoreCase = true)

                val errorMsg = if (!response.isSuccessful) {
                    if (isMissingSchema) {
                        "قاعدة البيانات غير مهيأة بعد: نفّذ ملف supabase_schema.sql في Supabase SQL Editor"
                    } else {
                        extractError(jObj, response.code, raw)
                    }
                } else null

                SupabaseResponse(
                    statusCode = response.code,
                    isSuccess = response.isSuccessful,
                    rawBody = raw,
                    jsonObject = jObj,
                    jsonArray = jArr,
                    totalCount = totalCount,
                    errorMessage = errorMsg,
                    isMissingSchema = isMissingSchema
                )
            }
        } catch (e: Exception) {
            SupabaseResponse(
                statusCode = -1,
                isSuccess = false,
                rawBody = "",
                errorMessage = e.localizedMessage ?: "خطأ في الاتصال بالخادم"
            )
        }
    }

    private fun extractError(obj: JSONObject?, code: Int, raw: String): String {
        if (obj != null) {
            val msg = obj.optString("msg").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("error_description").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("message").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("error").takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("hint").takeIf { it.isNotBlank() && it != "null" }
            if (msg != null) {
                return when {
                    msg.contains("Invalid login credentials", true) -> "البريد الإلكتروني أو كلمة المرور غير صحيحة"
                    msg.contains("Email not confirmed", true) -> "يرجى تأكيد بريدك الإلكتروني أولاً أو تعطيل تأكيد البريد في إعدادات Supabase"
                    msg.contains("User already registered", true) -> "هذا البريد الإلكتروني مسجل مسبقاً"
                    msg.contains("row-level security", true) -> "ليس لديك صلاحية تنفيذ هذا الإجراء"
                    else -> msg
                }
            }
        }
        return if (raw.isNotBlank() && raw.length < 180) raw else "خطأ من الخادم ($code)"
    }
}
