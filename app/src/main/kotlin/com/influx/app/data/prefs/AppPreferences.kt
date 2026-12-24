package com.influx.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.influx.app.config.AppConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "abutalal_prefs")

class AppPreferences(private val context: Context) {

    companion object {
        private val KEY_TOKEN = stringPreferencesKey("auth_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        private val KEY_AUTH_UID = stringPreferencesKey("auth_uid")
        private val KEY_PROFILE_ID = intPreferencesKey("profile_id")
        private val KEY_USER_JSON = stringPreferencesKey("cached_user_json")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LANGUAGE = stringPreferencesKey("language_code")
        private val KEY_COUNTRY = stringPreferencesKey("selected_country")
        private val KEY_ONBOARDING = booleanPreferencesKey("has_seen_onboarding")
        private val KEY_COUNTRY_CHOSEN = booleanPreferencesKey("has_chosen_country")
        private val KEY_CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
    }

    val tokenFlow: Flow<String?> = context.dataStore.data.map { it[KEY_TOKEN] }
    val refreshTokenFlow: Flow<String?> = context.dataStore.data.map { it[KEY_REFRESH_TOKEN] }
    val authUidFlow: Flow<String?> = context.dataStore.data.map { it[KEY_AUTH_UID] }
    val profileIdFlow: Flow<Int> = context.dataStore.data.map { it[KEY_PROFILE_ID] ?: 0 }
    val themeModeFlow: Flow<String> = context.dataStore.data.map { it[KEY_THEME_MODE] ?: "system" }
    val languageFlow: Flow<String> = context.dataStore.data.map { it[KEY_LANGUAGE] ?: AppConfig.DEFAULT_LANGUAGE }
    val selectedCountryFlow: Flow<String> = context.dataStore.data.map { it[KEY_COUNTRY] ?: "all" }
    val hasSeenOnboardingFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_ONBOARDING] ?: false }
    val hasChosenCountryFlow: Flow<Boolean> = context.dataStore.data.map { it[KEY_COUNTRY_CHOSEN] ?: false }
    val currencySymbolFlow: Flow<String> = context.dataStore.data.map { it[KEY_CURRENCY_SYMBOL] ?: "$" }

    suspend fun getToken(): String? = tokenFlow.first()
    suspend fun getRefreshToken(): String? = refreshTokenFlow.first()
    suspend fun getAuthUid(): String? = authUidFlow.first()
    suspend fun getProfileId(): Int = profileIdFlow.first()
    suspend fun getLanguage(): String = languageFlow.first()
    suspend fun getSelectedCountry(): String = selectedCountryFlow.first()
    suspend fun getCachedUserJson(): String? = context.dataStore.data.first()[KEY_USER_JSON]
    suspend fun hasSeenOnboarding(): Boolean = hasSeenOnboardingFlow.first()
    suspend fun hasChosenCountry(): Boolean = hasChosenCountryFlow.first()

    suspend fun setSessionTokens(accessToken: String?, refreshToken: String?, authUid: String?) {
        context.dataStore.edit { prefs ->
            if (accessToken.isNullOrBlank()) prefs.remove(KEY_TOKEN) else prefs[KEY_TOKEN] = accessToken
            if (refreshToken.isNullOrBlank()) prefs.remove(KEY_REFRESH_TOKEN) else prefs[KEY_REFRESH_TOKEN] = refreshToken
            if (authUid.isNullOrBlank()) prefs.remove(KEY_AUTH_UID) else prefs[KEY_AUTH_UID] = authUid
        }
    }

    suspend fun setProfileId(id: Int) {
        context.dataStore.edit { prefs ->
            if (id <= 0) prefs.remove(KEY_PROFILE_ID) else prefs[KEY_PROFILE_ID] = id
        }
    }

    suspend fun setToken(token: String?) {
        context.dataStore.edit { prefs ->
            if (token.isNullOrBlank()) prefs.remove(KEY_TOKEN) else prefs[KEY_TOKEN] = token
        }
    }

    suspend fun setCachedUserJson(json: String?) {
        context.dataStore.edit { prefs ->
            if (json.isNullOrBlank()) prefs.remove(KEY_USER_JSON) else prefs[KEY_USER_JSON] = json
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setLanguage(code: String) {
        context.dataStore.edit { it[KEY_LANGUAGE] = code }
    }

    suspend fun setSelectedCountry(country: String) {
        context.dataStore.edit {
            it[KEY_COUNTRY] = country
            it[KEY_COUNTRY_CHOSEN] = true
        }
    }

    suspend fun setHasSeenOnboarding(seen: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDING] = seen }
    }

    suspend fun setCurrencySymbol(symbol: String) {
        context.dataStore.edit { it[KEY_CURRENCY_SYMBOL] = symbol }
    }

    suspend fun getUserInterests(userId: Int): List<String> {
        if (userId <= 0) return emptyList()
        val raw = context.dataStore.data.first()[stringPreferencesKey("user_interests_$userId")].orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun setUserInterests(userId: Int, interests: List<String>) {
        if (userId <= 0) return
        val key = stringPreferencesKey("user_interests_$userId")
        val clean = interests.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val arr = org.json.JSONArray().apply { clean.forEach { put(it) } }
        context.dataStore.edit { it[key] = arr.toString() }
    }

    suspend fun hasSeededNotifications(userId: Int): Boolean {
        if (userId <= 0) return false
        return context.dataStore.data.first()[booleanPreferencesKey("notif_seeded_$userId")] ?: false
    }

    suspend fun setNotificationsSeeded(userId: Int, seeded: Boolean) {
        if (userId <= 0) return
        context.dataStore.edit { it[booleanPreferencesKey("notif_seeded_$userId")] = seeded }
    }

    suspend fun getNotifiedEventKeys(userId: Int): Set<String> {
        if (userId <= 0) return emptySet()
        val raw = context.dataStore.data.first()[stringPreferencesKey("notified_keys_$userId")].orEmpty()
        if (raw.isBlank()) return emptySet()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let { add(it) }
                }
            }
        }.getOrDefault(emptySet())
    }

    suspend fun saveNotifiedEventKeys(userId: Int, keys: Set<String>) {
        if (userId <= 0) return
        val capped = if (keys.size > 300) keys.toList().takeLast(300) else keys.toList()
        val arr = org.json.JSONArray().apply { capped.forEach { put(it) } }
        context.dataStore.edit { it[stringPreferencesKey("notified_keys_$userId")] = arr.toString() }
    }

    suspend fun clearSession() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_TOKEN)
            prefs.remove(KEY_REFRESH_TOKEN)
            prefs.remove(KEY_AUTH_UID)
            prefs.remove(KEY_PROFILE_ID)
            prefs.remove(KEY_USER_JSON)
        }
    }
}
