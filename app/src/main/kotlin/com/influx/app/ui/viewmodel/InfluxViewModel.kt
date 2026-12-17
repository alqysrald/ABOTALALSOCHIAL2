package com.influx.app.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.influx.app.config.AppConfig
import com.influx.app.data.models.*
import com.influx.app.data.network.SupabaseClient
import com.influx.app.data.prefs.AppPreferences
import com.influx.app.data.repository.*
import com.influx.app.l10n.AppLanguage
import com.influx.app.l10n.AppStrings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

sealed class StartupDestination {
    data object Splash : StartupDestination()
    data object Maintenance : StartupDestination()
    data object Onboarding : StartupDestination()
    data object Auth : StartupDestination()
    data object Main : StartupDestination()
}

data class FeedUiState(
    val items: List<FeedItem> = emptyList(),
    val stories: List<StoryGroup> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val currentPage: Int = 1,
    val latestPostId: Int? = null,
    val newPostsCount: Int = 0,
    val error: String? = null
)

class InfluxViewModel(application: Application) : AndroidViewModel(application) {

    val prefs = AppPreferences(application.applicationContext)
    val supabase = SupabaseClient()
    val repo = InfluxRepository(supabase, prefs)
    val modulesRepo = ModulesRepository(supabase, prefs)

    private val _startupState = MutableStateFlow<StartupDestination>(StartupDestination.Splash)
    val startupState: StateFlow<StartupDestination> = _startupState.asStateFlow()

    private val _themeMode = MutableStateFlow("system")
    val themeMode: StateFlow<String> = _themeMode.asStateFlow()

    private val _language = MutableStateFlow(AppLanguage.ARABIC)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _currencySymbol = MutableStateFlow("$")
    val currencySymbol: StateFlow<String> = _currencySymbol.asStateFlow()

    private val _selectedCountry = MutableStateFlow("all")
    val selectedCountry: StateFlow<String> = _selectedCountry.asStateFlow()

    private val _hasChosenCountry = MutableStateFlow(true)
    val hasChosenCountry: StateFlow<Boolean> = _hasChosenCountry.asStateFlow()

    private val _currentUser = MutableStateFlow<UserModel?>(null)
    val currentUser: StateFlow<UserModel?> = _currentUser.asStateFlow()

    private val _features = MutableStateFlow(FeatureFlags())
    val features: StateFlow<FeatureFlags> = _features.asStateFlow()

    private val _appControl = MutableStateFlow<AppControlModel?>(null)
    val appControl: StateFlow<AppControlModel?> = _appControl.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _countries = MutableStateFlow<List<CountryItem>>(emptyList())
    val countries: StateFlow<List<CountryItem>> = _countries.asStateFlow()

    private val _newsTicker = MutableStateFlow(NewsTickerState())
    val newsTicker: StateFlow<NewsTickerState> = _newsTicker.asStateFlow()

    private val _customPages = MutableStateFlow<List<CustomPageItem>>(emptyList())
    val customPages: StateFlow<List<CustomPageItem>> = _customPages.asStateFlow()

    private val _trendingHashtags = MutableStateFlow<List<HashtagItem>>(emptyList())
    val trendingHashtags: StateFlow<List<HashtagItem>> = _trendingHashtags.asStateFlow()

    private val _hasAnyAdmin = MutableStateFlow(true)
    val hasAnyAdmin: StateFlow<Boolean> = _hasAnyAdmin.asStateFlow()

    private val _unreadNotifCount = MutableStateFlow(0)
    val unreadNotifCount: StateFlow<Int> = _unreadNotifCount.asStateFlow()

    private val _unreadMsgCount = MutableStateFlow(0)
    val unreadMsgCount: StateFlow<Int> = _unreadMsgCount.asStateFlow()

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading.asStateFlow()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _feedState = MutableStateFlow(FeedUiState())
    val feedState: StateFlow<FeedUiState> = _feedState.asStateFlow()

    private val _mainTabIndex = MutableStateFlow(0)
    val mainTabIndex: StateFlow<Int> = _mainTabIndex.asStateFlow()

    private val _incomingCall = MutableStateFlow<IncomingCallModel?>(null)
    val incomingCall: StateFlow<IncomingCallModel?> = _incomingCall.asStateFlow()

    val agoraAppId: String
        get() = _appControl.value?.agoraAppId.orEmpty()

    private var pollingJob: Job? = null

    init {
        supabase.onTokensUpdated = { access, refresh, uid ->
            viewModelScope.launch {
                prefs.setSessionTokens(access, refresh, uid)
            }
        }
        supabase.onUnauthorized = {
            viewModelScope.launch {
                prefs.clearSession()
                supabase.accessToken = null
                supabase.refreshToken = null
                supabase.authUid = null
                supabase.currentProfileId = 0
                _currentUser.value = null
                pollingJob?.cancel()
                if (_startupState.value == StartupDestination.Main) {
                    _startupState.value = StartupDestination.Auth
                }
            }
        }
        bootstrap()
    }

    fun bootstrap() {
        viewModelScope.launch {
            _startupState.value = StartupDestination.Splash

            val langCode = prefs.getLanguage()
            val lang = AppLanguage.fromCode(langCode)
            _language.value = lang
            supabase.languageCode = lang.code

            _themeMode.value = prefs.themeModeFlow.first()
            _selectedCountry.value = prefs.getSelectedCountry()
            _hasChosenCountry.value = prefs.hasChosenCountry()
            _currencySymbol.value = prefs.currencySymbolFlow.first()

            val token = prefs.getToken()
            val refresh = prefs.getRefreshToken()
            val uid = prefs.getAuthUid()
            val profileId = prefs.getProfileId()
            supabase.accessToken = token
            supabase.refreshToken = refresh
            supabase.authUid = uid
            supabase.currentProfileId = profileId

            if (!token.isNullOrBlank()) {
                prefs.getCachedUserJson()?.let { jsonStr ->
                    runCatching { JSONObject(jsonStr) }.getOrNull()?.let {
                        val cached = UserModel.fromJson(it)
                        _currentUser.value = cached
                        if (cached.id > 0) supabase.currentProfileId = cached.id
                    }
                }
            }

            // Fetch app_settings (maintenance, feature flags, agora app id)
            val configPair = runCatching { repo.getAppConfig() }.getOrNull()
            if (configPair != null) {
                _currencySymbol.value = configPair.first
                _appControl.value = configPair.second
                configPair.second?.let { ctrl ->
                    if (ctrl.maintenanceMode && _currentUser.value?.isAdmin != true) {
                        _startupState.value = StartupDestination.Maintenance
                        return@launch
                    }
                    if (isVersionOlder(AppConfig.APP_VERSION, ctrl.minVersion) ||
                        (ctrl.forceUpdate && isVersionOlder(AppConfig.APP_VERSION, ctrl.latestVersion))
                    ) {
                        _showUpdateDialog.value = true
                    }
                }
            }

            runCatching { repo.getFeatures() }.getOrNull()?.let { _features.value = it }

            var isAuthed = !token.isNullOrBlank()
            if (isAuthed) {
                val freshUser = runCatching { repo.fetchCurrentUser() }.getOrNull()
                if (freshUser != null) {
                    if (freshUser.isBanned) {
                        repo.logout()
                        isAuthed = false
                        _currentUser.value = null
                    } else {
                        _currentUser.value = freshUser
                    }
                } else if (_currentUser.value == null) {
                    isAuthed = false
                }
            }

            delay(500)
            val seenOnboarding = prefs.hasSeenOnboarding()
            when {
                !seenOnboarding -> _startupState.value = StartupDestination.Onboarding
                isAuthed -> {
                    _startupState.value = StartupDestination.Main
                    onEnteredMain()
                }
                else -> _startupState.value = StartupDestination.Auth
            }
        }
    }

    private fun isVersionOlder(current: String, target: String): Boolean {
        val cParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        val tParts = target.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(cParts.size, tParts.size)) {
            val c = cParts.getOrElse(i) { 0 }
            val t = tParts.getOrElse(i) { 0 }
            if (c < t) return true
            if (c > t) return false
        }
        return false
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            prefs.setHasSeenOnboarding(true)
            if (_currentUser.value != null && !supabase.accessToken.isNullOrBlank()) {
                _startupState.value = StartupDestination.Main
                onEnteredMain()
            } else {
                _startupState.value = StartupDestination.Auth
            }
        }
    }

    fun setThemeMode(mode: String) {
        _themeMode.value = mode
        viewModelScope.launch { prefs.setThemeMode(mode) }
    }

    fun setLanguage(lang: AppLanguage) {
        _language.value = lang
        supabase.languageCode = lang.code
        viewModelScope.launch {
            prefs.setLanguage(lang.code)
            if (_startupState.value == StartupDestination.Main) {
                refreshFeed()
                loadNewsTicker()
            }
        }
    }

    fun clearAuthMessage() {
        _authMessage.value = null
    }

    fun login(login: String, password: String) {
        if (login.isBlank() || password.isBlank()) {
            _authMessage.value = "يرجى تعبئة جميع الحقول"
            return
        }
        viewModelScope.launch {
            _authLoading.value = true
            _authMessage.value = null
            when (val res = repo.login(login, password)) {
                is RepoResult.Success -> {
                    _currentUser.value = res.data
                    _startupState.value = StartupDestination.Main
                    onEnteredMain()
                }
                is RepoResult.Error -> {
                    _authMessage.value = res.message
                }
            }
            _authLoading.value = false
        }
    }

    fun register(
        name: String,
        username: String,
        email: String,
        password: String,
        confirmPassword: String
    ) {
        if (name.isBlank() || username.isBlank() || email.isBlank() || password.isBlank()) {
            _authMessage.value = "يرجى تعبئة جميع الحقول"
            return
        }
        if (password.length < 6) {
            _authMessage.value = "كلمة المرور يجب أن تكون 6 أحرف على الأقل"
            return
        }
        if (password != confirmPassword) {
            _authMessage.value = "كلمتا المرور غير متطابقتين"
            return
        }
        viewModelScope.launch {
            _authLoading.value = true
            _authMessage.value = null
            when (val res = repo.register(name, username, email, password, confirmPassword)) {
                is RepoResult.Success -> {
                    val (user, token) = res.data
                    if (user != null && !token.isNullOrBlank()) {
                        _currentUser.value = user
                        _startupState.value = StartupDestination.Main
                        onEnteredMain()
                    } else {
                        _authMessage.value = res.message ?: "تم إنشاء الحساب! يرجى تأكيد البريد الإلكتروني ثم تسجيل الدخول."
                    }
                }
                is RepoResult.Error -> {
                    _authMessage.value = res.message
                }
            }
            _authLoading.value = false
        }
    }

    fun forgotPassword(email: String, onDone: (String) -> Unit) {
        viewModelScope.launch {
            _authLoading.value = true
            when (val res = repo.forgotPassword(email)) {
                is RepoResult.Success -> onDone(res.data)
                is RepoResult.Error -> onDone(res.message)
            }
            _authLoading.value = false
        }
    }

    fun logout() {
        viewModelScope.launch {
            pollingJob?.cancel()
            repo.logout()
            _currentUser.value = null
            _feedState.value = FeedUiState()
            _unreadNotifCount.value = 0
            _unreadMsgCount.value = 0
            _incomingCall.value = null
            _startupState.value = StartupDestination.Auth
        }
    }

    fun selectMainTab(index: Int) {
        _mainTabIndex.value = index
    }

    private fun onEnteredMain() {
        refreshAppSettings()
        refreshFeed()
        loadNewsTicker()
        loadCustomPages()
        loadCountries()
        loadTrendingHashtags()
        checkAdminStatus()
        startNotificationPolling()
    }

    fun refreshAppSettings() {
        viewModelScope.launch {
            runCatching { repo.getAppConfig() }.getOrNull()?.let { (curr, ctrl) ->
                _currencySymbol.value = curr
                _appControl.value = ctrl
            }
            runCatching { repo.getFeatures() }.getOrNull()?.let { _features.value = it }
        }
    }

    fun checkAdminStatus() {
        viewModelScope.launch {
            _hasAnyAdmin.value = runCatching { repo.hasAnyAdmin() }.getOrDefault(true)
        }
    }

    fun claimInitialAdmin(onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            when (val res = repo.claimInitialAdmin()) {
                is RepoResult.Success -> {
                    _hasAnyAdmin.value = true
                    refreshCurrentUser()
                    onResult(true, "تم تفعيل صلاحيات المسؤول لحسابك بنجاح!")
                }
                is RepoResult.Error -> onResult(false, res.message)
            }
        }
    }

    fun loadCountries() {
        viewModelScope.launch { _countries.value = repo.getCountries() }
    }

    fun selectCountry(code: String) {
        _selectedCountry.value = code
        _hasChosenCountry.value = true
        viewModelScope.launch {
            prefs.setSelectedCountry(code)
            refreshFeed()
        }
    }

    fun dismissCountryPrompt() {
        _hasChosenCountry.value = true
        viewModelScope.launch { prefs.setSelectedCountry(_selectedCountry.value) }
    }

    fun loadNewsTicker() {
        viewModelScope.launch { _newsTicker.value = repo.getNewsTicker() }
    }

    fun loadCustomPages() {
        viewModelScope.launch { _customPages.value = repo.getCustomPages() }
    }

    fun loadTrendingHashtags() {
        viewModelScope.launch {
            _trendingHashtags.value = runCatching { repo.getTrendingHashtags(15) }.getOrDefault(emptyList())
        }
    }

    private fun startNotificationPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                runCatching {
                    val (nCount, mCount) = repo.getNotificationCounts()
                    _unreadNotifCount.value = nCount
                    _unreadMsgCount.value = mCount

                    val latestId = _feedState.value.latestPostId
                    if (latestId != null && latestId > 0) {
                        val newCount = repo.getNewPostsCount(latestId)
                        if (newCount > 0) {
                            _feedState.update { it.copy(newPostsCount = newCount) }
                        }
                    }

                    val incoming = modulesRepo.pollIncomingCall()
                    _incomingCall.value = incoming
                }
                delay(6_000)
            }
        }
    }

    fun dismissIncomingCall() {
        _incomingCall.value = null
    }

    fun rejectIncomingCall(callId: Int) {
        _incomingCall.value = null
        viewModelScope.launch { modulesRepo.updateCallStatus(callId, "rejected") }
    }

    fun refreshCurrentUser() {
        viewModelScope.launch {
            repo.fetchCurrentUser()?.let { _currentUser.value = it }
        }
    }

    fun updateCurrentUserLocally(user: UserModel) {
        _currentUser.value = user
    }

    // ---- Feed Management ----

    fun refreshFeed(isPullToRefresh: Boolean = false) {
        viewModelScope.launch {
            _feedState.update {
                it.copy(
                    isLoading = !isPullToRefresh && it.items.isEmpty(),
                    isRefreshing = isPullToRefresh,
                    error = null,
                    newPostsCount = 0
                )
            }
            when (val res = repo.getFeed(page = 1, country = _selectedCountry.value)) {
                is RepoResult.Success -> {
                    val pageRes = res.data
                    _feedState.update {
                        it.copy(
                            items = pageRes.items,
                            stories = pageRes.stories,
                            isLoading = false,
                            isRefreshing = false,
                            hasMore = pageRes.hasMore,
                            currentPage = pageRes.currentPage,
                            latestPostId = pageRes.posts.firstOrNull()?.id ?: it.latestPostId,
                            newPostsCount = 0
                        )
                    }
                    loadTrendingHashtags()
                }
                is RepoResult.Error -> {
                    _feedState.update {
                        it.copy(isLoading = false, isRefreshing = false, error = res.message)
                    }
                }
            }
        }
    }

    fun loadMoreFeed() {
        val current = _feedState.value
        if (current.isLoadingMore || !current.hasMore) return
        viewModelScope.launch {
            _feedState.update { it.copy(isLoadingMore = true) }
            val nextPage = current.currentPage + 1
            when (val res = repo.getFeed(page = nextPage, country = _selectedCountry.value)) {
                is RepoResult.Success -> {
                    val pageRes = res.data
                    _feedState.update { state ->
                        state.copy(
                            items = state.items + pageRes.items,
                            isLoadingMore = false,
                            hasMore = pageRes.hasMore,
                            currentPage = pageRes.currentPage
                        )
                    }
                }
                is RepoResult.Error -> {
                    _feedState.update { it.copy(isLoadingMore = false) }
                }
            }
        }
    }

    fun togglePostReaction(postId: Int, type: String = "like") {
        // Optimistic update including reactionSummary
        _feedState.update { state ->
            val updated = state.items.map { item ->
                if (item is FeedItem.PostItem && item.post.id == postId) {
                    val p = item.post
                    val prev = p.userReaction
                    val wasSame = prev == type
                    val newReaction = if (wasSame) null else type
                    val delta = when {
                        wasSame -> -1
                        prev == null -> 1
                        else -> 0
                    }
                    val newSummary = p.reactionSummary.toMutableMap()
                    if (prev != null) {
                        val c = (newSummary[prev] ?: 1) - 1
                        if (c <= 0) newSummary.remove(prev) else newSummary[prev] = c
                    }
                    if (newReaction != null) {
                        newSummary[newReaction] = (newSummary[newReaction] ?: 0) + 1
                    }
                    FeedItem.PostItem(
                        p.copy(
                            userReaction = newReaction,
                            likesCount = (p.likesCount + delta).coerceAtLeast(0),
                            reactionSummary = newSummary
                        )
                    )
                } else item
            }
            state.copy(items = updated)
        }
        viewModelScope.launch {
            when (val res = repo.toggleReaction(postId, type)) {
                is RepoResult.Success -> {
                    val (reaction, count, summary) = res.data
                    _feedState.update { state ->
                        state.copy(items = state.items.map { item ->
                            if (item is FeedItem.PostItem && item.post.id == postId) {
                                FeedItem.PostItem(
                                    item.post.copy(
                                        userReaction = reaction,
                                        likesCount = count,
                                        reactionSummary = summary
                                    )
                                )
                            } else item
                        })
                    }
                }
                is RepoResult.Error -> Unit
            }
        }
    }

    fun toggleSavePost(postId: Int) {
        viewModelScope.launch {
            when (val res = repo.toggleSavePost(postId)) {
                is RepoResult.Success -> {
                    _feedState.update { state ->
                        state.copy(items = state.items.map { item ->
                            if (item is FeedItem.PostItem && item.post.id == postId) {
                                FeedItem.PostItem(item.post.copy(isSaved = res.data))
                            } else item
                        })
                    }
                }
                is RepoResult.Error -> Unit
            }
        }
    }

    fun hidePost(postId: Int) {
        viewModelScope.launch {
            if (repo.hidePost(postId) is RepoResult.Success) {
                _feedState.update { state ->
                    state.copy(items = state.items.filterNot { it is FeedItem.PostItem && it.post.id == postId })
                }
            }
        }
    }

    fun deletePost(postId: Int) {
        viewModelScope.launch {
            if (repo.deletePost(postId) is RepoResult.Success) {
                _feedState.update { state ->
                    state.copy(items = state.items.filterNot { it is FeedItem.PostItem && it.post.id == postId })
                }
            }
        }
    }

    fun reportPost(postId: Int, reason: String) {
        viewModelScope.launch { repo.reportPost(postId, reason) }
    }

    fun sharePost(postId: Int, note: String?) {
        viewModelScope.launch {
            if (repo.sharePost(postId, note) is RepoResult.Success) {
                refreshFeed(isPullToRefresh = true)
            }
        }
    }

    fun createPost(
        context: Context,
        content: String,
        privacy: String,
        bgColor: String?,
        feeling: String?,
        location: String?,
        groupId: Int?,
        fanPageSlug: String?,
        mediaUris: List<Uri>,
        taggedUserIds: List<Int> = emptyList(),
        linkMetadata: LinkMetadata? = null,
        onResult: (RepoResult<PostModel>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repo.createPost(
                context = context,
                content = content,
                privacy = privacy,
                backgroundColor = bgColor,
                feeling = feeling,
                feelingAction = if (!feeling.isNullOrBlank()) AppStrings.get("feeling_action_word", _language.value.code) else null,
                feelingValue = feeling?.takeIf { it.isNotBlank() },
                location = location,
                groupId = groupId,
                fanPageSlug = fanPageSlug,
                taggedUserIds = taggedUserIds,
                linkMetadata = linkMetadata,
                mediaUris = mediaUris
            )
            if (res is RepoResult.Success) {
                refreshFeed(isPullToRefresh = true)
            }
            onResult(res)
        }
    }

    fun setNotificationsUnreadZero() {
        _unreadNotifCount.value = 0
    }

    fun decrementNotifCount() {
        _unreadNotifCount.update { (it - 1).coerceAtLeast(0) }
    }
}
