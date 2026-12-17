package com.influx.app.data.network

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.influx.app.config.AppConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiResult(
    val isSuccess: Boolean,
    val statusCode: Int,
    val rawBody: String,
    val jsonObject: JSONObject? = null,
    val jsonArray: JSONArray? = null,
    val errorMessage: String? = null
)

data class MultipartFilePart(
    val fieldName: String,
    val fileName: String,
    val mimeType: String,
    val bytes: ByteArray
)

class ApiClient {

    @Volatile
    var authToken: String? = null

    @Volatile
    var languageCode: String = "en"

    @Volatile
    var onUnauthorized: (() -> Unit)? = null

    private val client: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private fun buildUrl(path: String, query: Map<String, String?> = emptyMap()): String {
        val cleanBase = AppConfig.BASE_URL.trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        val full = "$cleanBase$cleanPath"
        if (query.isEmpty()) return full
        val builder = full.toHttpUrlOrNull()?.newBuilder() ?: return full
        query.forEach { (k, v) ->
            if (!v.isNullOrBlank()) builder.addQueryParameter(k, v)
        }
        return builder.build().toString()
    }

    private fun Request.Builder.withCommonHeaders(): Request.Builder {
        addHeader("Accept", "application/json")
        addHeader("Accept-Language", languageCode)
        addHeader("X-Locale", languageCode)
        authToken?.takeIf { it.isNotBlank() }?.let {
            addHeader("Authorization", "Bearer $it")
        }
        return this
    }

    suspend fun get(path: String, query: Map<String, String?> = emptyMap()): ApiResult =
        execute {
            Request.Builder()
                .url(buildUrl(path, query))
                .withCommonHeaders()
                .get()
                .build()
        }

    suspend fun postJson(
        path: String,
        body: JSONObject = JSONObject(),
        query: Map<String, String?> = emptyMap()
    ): ApiResult = execute {
        val reqBody = body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        Request.Builder()
            .url(buildUrl(path, query))
            .withCommonHeaders()
            .post(reqBody)
            .build()
    }

    suspend fun putJson(
        path: String,
        body: JSONObject = JSONObject()
    ): ApiResult = execute {
        val reqBody = body.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
        Request.Builder()
            .url(buildUrl(path))
            .withCommonHeaders()
            .put(reqBody)
            .build()
    }

    suspend fun delete(path: String): ApiResult = execute {
        Request.Builder()
            .url(buildUrl(path))
            .withCommonHeaders()
            .delete()
            .build()
    }

    suspend fun postMultipart(
        path: String,
        fields: Map<String, String?> = emptyMap(),
        files: List<MultipartFilePart> = emptyList()
    ): ApiResult = execute {
        val builder = MultipartBody.Builder().setType(MultipartBody.FORM)
        fields.forEach { (k, v) ->
            if (v != null) builder.addFormDataPart(k, v)
        }
        files.forEach { part ->
            builder.addFormDataPart(
                part.fieldName,
                part.fileName,
                part.bytes.toRequestBody(part.mimeType.toMediaTypeOrNull())
            )
        }
        Request.Builder()
            .url(buildUrl(path))
            .withCommonHeaders()
            .post(builder.build())
            .build()
    }

    private suspend fun execute(buildRequest: () -> Request): ApiResult = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest()
            client.newCall(request).execute().use { response ->
                val code = response.code
                val raw = response.body?.string().orEmpty()
                val trimmed = raw.trim()
                val obj = if (trimmed.startsWith("{")) runCatching { JSONObject(trimmed) }.getOrNull() else null
                val arr = if (trimmed.startsWith("[")) runCatching { JSONArray(trimmed) }.getOrNull() else null

                if (code == 401) {
                    onUnauthorized?.invoke()
                }

                val ok = code in 200..299
                val errMsg = if (!ok) extractErrorMessage(obj, code) else null
                ApiResult(
                    isSuccess = ok,
                    statusCode = code,
                    rawBody = raw,
                    jsonObject = obj,
                    jsonArray = arr,
                    errorMessage = errMsg
                )
            }
        } catch (e: Exception) {
            ApiResult(
                isSuccess = false,
                statusCode = -1,
                rawBody = "",
                errorMessage = e.localizedMessage ?: "Network error"
            )
        }
    }

    private fun extractErrorMessage(obj: JSONObject?, code: Int): String {
        if (obj == null) return "Request failed ($code)"
        val errors = obj.optJSONObject("errors")
        if (errors != null) {
            val msgs = mutableListOf<String>()
            val keys = errors.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = errors.optJSONArray(k)
                if (arr != null && arr.length() > 0) {
                    msgs.add(arr.optString(0))
                } else {
                    val str = errors.optString(k)
                    if (str.isNotBlank()) msgs.add(str)
                }
            }
            if (msgs.isNotEmpty()) return msgs.joinToString("\n")
        }
        val msg = obj.optString("message")
        if (msg.isNotBlank()) return msg
        return "Request failed ($code)"
    }

    companion object {
        fun readMultipartFromUri(context: Context, uri: Uri, fieldName: String): MultipartFilePart? {
            return try {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri) ?: "application/octet-stream"
                var fileName = "upload_${System.currentTimeMillis()}"
                resolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && cursor.moveToFirst()) {
                        cursor.getString(nameIndex)?.let { fileName = it }
                    }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
                MultipartFilePart(
                    fieldName = fieldName,
                    fileName = fileName,
                    mimeType = mime,
                    bytes = bytes
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}
