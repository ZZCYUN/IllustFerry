package JunZi.Pixiv

import android.app.Application
import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import JunZi.Pixiv.data.PixivRepository
import JunZi.Pixiv.data.auth.OAuthPkce
import JunZi.Pixiv.data.auth.TokenStore
import JunZi.Pixiv.data.local.HistoryStore
import JunZi.Pixiv.data.model.AuthSession
import JunZi.Pixiv.data.model.AuthorProfile
import JunZi.Pixiv.data.model.BookmarkRestrict
import JunZi.Pixiv.data.model.BookmarkTag
import JunZi.Pixiv.data.model.HomeCategory
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.data.model.IllustComment
import JunZi.Pixiv.data.model.IllustPage
import JunZi.Pixiv.data.model.NovelDetail
import JunZi.Pixiv.data.model.RankingMode
import JunZi.Pixiv.data.model.SearchSort
import JunZi.Pixiv.data.model.SearchTarget
import JunZi.Pixiv.data.model.TrendingTag
import JunZi.Pixiv.data.model.UploadIllustRequest
import JunZi.Pixiv.data.model.UploadImagePart
import JunZi.Pixiv.data.model.UploadNovelRequest
import JunZi.Pixiv.data.model.UgoiraFrameImage
import JunZi.Pixiv.data.model.UserPreview
import JunZi.Pixiv.data.model.UserPreviewPage
import JunZi.Pixiv.data.network.EchConfigManager
import JunZi.Pixiv.data.network.OkHttpProvider
import JunZi.Pixiv.data.network.PixivApiException
import JunZi.Pixiv.data.network.PixivImageProxy
import JunZi.Pixiv.data.network.PixivNetworkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val APP_API_HOST = "app-api.pixiv.net"
internal const val DNS_RETRY_DELAY_MS = 2_000L

/** 请求失败后触发强制 DNS 刷新的最小间隔，避免持续失败时打爆 DoH 端点。 */
internal const val DNS_RETRY_REFRESH_MIN_INTERVAL_MS = 5_000L

class PixivViewModel(application: Application) : AndroidViewModel(application) {
    internal val store = TokenStore(application)
    internal val repository = PixivRepository(application)
    internal val historyStore = HistoryStore(application)
    internal val downloadStore = JunZi.Pixiv.data.local.DownloadStore(application)
    internal val connectivityManager = application.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    internal val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateVpnState()
            // 换网（Wi-Fi <-> 蜂窝/VPN）后 ECH config 不一定还有效，顺手排一次到期检查；
            // EchConfigManager 自己会判是否真需要重查、并做并发去重。
            EchConfigManager.requestRefresh("network-available")
        }

        override fun onLost(network: Network) = updateVpnState()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = updateVpnState()
    }
    internal val backStack = ArrayDeque<NavigationEntry>()
    internal val previewBackStack = ArrayDeque<PreviewSnapshot>()
    internal val dnsWarmupMutex = Mutex()
    internal var dnsWarmupAttempted = false

    /**
     * 动态 Host IP 的「代际」计数：每次 DoH 刷新成功且确实更新了 IP 就 +1。
     * 请求开始时记下代际，失败时对比——若期间有新 IP 落表（后台静默刷新完成），
     * 说明刚才的请求可能一直挂在旧 IP 上，用新 IP 重试一次。
     */
    internal val dnsRefreshGeneration = AtomicLong(0L)

    /** 上次「失败触发的强制刷新」时间，做 5s 冷却，防止连环失败时反复打 DoH。 */
    @Volatile
    internal var lastRetryDnsRefreshAtMillis = 0L

    internal val _shellState = MutableStateFlow(ShellUiState(screen = AppScreen.Home))
    internal val _authState = MutableStateFlow(AuthUiState())
    internal val _homeState = MutableStateFlow(HomeUiState())
    internal val _searchState = MutableStateFlow(SearchUiState())
    internal val _previewState = MutableStateFlow(PreviewUiState())
    internal val _authorState = MutableStateFlow(AuthorUiState())
    internal val _novelState = MutableStateFlow(NovelUiState())
    internal val _mineState = MutableStateFlow(MineUiState())
    internal val _settingsState = MutableStateFlow(SettingsUiState())
    internal val _spotlightState = MutableStateFlow(SpotlightState())
    internal val _collectionDetailState = MutableStateFlow(CollectionDetailState())
    internal val _collectionBooksState = MutableStateFlow(CollectionBooksState())

    val shellState: StateFlow<ShellUiState> = _shellState
    val authState: StateFlow<AuthUiState> = _authState
    val homeState: StateFlow<HomeUiState> = _homeState
    val searchState: StateFlow<SearchUiState> = _searchState
    val previewState: StateFlow<PreviewUiState> = _previewState
    val authorState: StateFlow<AuthorUiState> = _authorState
    val novelState: StateFlow<NovelUiState> = _novelState
    val mineState: StateFlow<MineUiState> = _mineState
    val settingsState: StateFlow<SettingsUiState> = _settingsState
    val spotlightState: StateFlow<SpotlightState> = _spotlightState
    val collectionDetailState: StateFlow<CollectionDetailState> = _collectionDetailState
    val collectionBooksState: StateFlow<CollectionBooksState> = _collectionBooksState

    /** 跨领域共享：全局消息（snackbar）。 */
    internal fun showMessage(message: String?) {
        _shellState.update { it.copy(message = message) }
    }
    internal fun clearMessage() = _shellState.update { it.copy(message = null) }

    init {
        val session = store.readSession()
        val useHostIpRouting = store.readUseHostIpRouting()
        val useRemoteImageProxy = store.readUseRemoteImageProxy()
        val storedImageProxyOrigin = store.readImageProxyOrigin()
        val previewSwipeMode = store.readPreviewSwipeMode()
        val relatedWorksLayout = store.readRelatedWorksLayout()
        val saveUgoiraZip = store.readSaveUgoiraZip()
        val filteredTagsInput = store.readFilteredTagsInput()
        val historyLimit = store.readHistoryLimit()
        historyStore.retentionLimit = historyLimit
        val storedUgoiraFormat = store.readUgoiraSaveFormat()
        val ugoiraSaveFormat = UgoiraSaveFormat.entries.find { it.name == storedUgoiraFormat } ?: UgoiraSaveFormat.WEBP
        val previewQuality = store.readPreviewQuality()
        val themeMode = store.readThemeMode()
        val useMaterialYou = store.readUseMaterialYou()
        val themePalette = store.readThemePalette()
        val customPalette = store.readCustomThemePalette()
        val predictiveBackEnabled = store.readPredictiveBackEnabled()
        val reducedMotionEnabled = store.readReducedMotionEnabled()
        val imageProxyOrigin = storedImageProxyOrigin
            ?.takeIf { PixivImageProxy.setProxyOrigin(it) }
            ?.let { PixivImageProxy.proxyOrigin }
            ?: PixivImageProxy.DEFAULT_PROXY_ORIGIN
        PixivNetworkConfig.useHostIpRouting = useHostIpRouting
        PixivNetworkConfig.isVpnActive = isVpnActive()
        PixivNetworkConfig.replaceAll(store.readDynamicHostIps())
        // DoH 端点选择与 ECH config 的持久化恢复。ECH 的有效期/轮换由 EchConfigManager
        // 自己接管（TTL 刷新 + 运行时定时刷新 + 握手失败自救），这里只是把它接起来。
        val dohPrefs = JunZi.Pixiv.data.network.DohPreferences(application)
        EchConfigManager.install(application)
        val dohEndpoint = dohPrefs.selectedEndpoint
        PixivImageProxy.useRemoteProxy = useRemoteImageProxy
        OkHttpProvider.ensureApiProxyRunning()
        _authState.update {
            it.copy(
                session = session,
                accessTokenInput = session?.accessToken.orEmpty(),
                refreshTokenInput = session?.refreshToken.orEmpty(),
            )
        }
        _settingsState.update {
            it.copy(
                useHostIpRouting = useHostIpRouting,
                useRemoteImageProxy = useRemoteImageProxy,
                dohEndpoint = dohEndpoint,
                imageProxyInput = imageProxyOrigin,
                previewSwipeMode = previewSwipeMode,
                relatedWorksLayout = relatedWorksLayout,
                saveUgoiraZip = saveUgoiraZip,
                filteredTagsInput = filteredTagsInput,
                historyLimit = historyLimit,
                ugoiraSaveFormat = ugoiraSaveFormat,
                themeMode = themeMode,
                useMaterialYou = useMaterialYou,
                themePalette = themePalette,
                customPalette = customPalette,
                previewQuality = previewQuality,
                predictiveBackEnabled = predictiveBackEnabled,
                reducedMotionEnabled = reducedMotionEnabled,
            )
        }
        _homeState.update {
            it.copy(
                home = it.home.copy(
                    diagnostics = it.home.diagnostics.copy(hostSnapshot = PixivNetworkConfig.snapshot()),
                ),
            )
        }
        // 下载记录不再有数量上限，改为后台异步加载，记录多时也不拖慢启动。
        viewModelScope.launch(Dispatchers.IO) {
            val items = downloadStore.all()
            _mineState.update { it.copy(downloads = DownloadState(items)) }
        }
        viewModelScope.launch {
            // 启动即用持久化 IP 直接加载首页，不再阻塞等待 DoH 全量刷新。
            loadHome(refresh = false)
            // 后台静默刷新动态 IP；期间发出的请求若失败，会按代际判断用刷新后的 IP 重连。
            refreshDnsSilently()
        }
        registerNetworkCallback()
    }
















































































































































    internal fun List<Uri>.toUploadParts(prefix: String = "image"): List<UploadImagePart> {
        val resolver = getApplication<Application>().contentResolver
        return mapIndexed { index, uri ->
            val mimeType = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "image/jpeg"
            val bytes = resolver.openInputStream(uri)?.use { input -> input.readBytes() }
                ?: throw IllegalStateException("无法读取第 ${index + 1} 张图片")
            val extension = when (mimeType.substringAfter('/', "jpeg").substringBefore(';').lowercase()) {
                "png" -> "png"
                "webp" -> "webp"
                else -> "jpg"
            }
            UploadImagePart(
                bytes = bytes,
                mimeType = mimeType,
                fileName = "${prefix}_${index + 1}.$extension",
            )
        }
    }

    internal fun AuthSession.withFallbackUser(previous: AuthSession): AuthSession {
        return copy(
            userId = userId ?: previous.userId,
            userName = userName ?: previous.userName,
            userAccount = userAccount ?: previous.userAccount,
            userAvatarUrl = userAvatarUrl ?: previous.userAvatarUrl,
        )
    }

    internal fun AuthSession.shouldRefresh(): Boolean {
        val expiresAt = expiresAtMillis ?: return false
        return expiresAt <= System.currentTimeMillis() + 60_000L
    }

    internal fun toPreviewSnapshot(): PreviewSnapshot {
        val preview = _previewState.value
        return PreviewSnapshot(
            illust = preview.selectedIllust,
            selectedImageIndex = preview.selectedImageIndex,
            selectedBookmark = preview.selectedBookmark.copy(isLoading = false),
            related = preview.related.copy(isLoading = false),
            comments = preview.comments.copy(isLoading = false, isSending = false),
            ugoiraFrames = preview.ugoiraFrames,
            ugoiraLoadedFrames = preview.ugoiraLoadedFrames,
            ugoiraTotalFrames = preview.ugoiraTotalFrames,
            returnScreen = preview.previewReturnScreen,
        )
    }

    internal fun toNavigationEntry(screen: AppScreen): NavigationEntry? {
        return when (screen) {
            AppScreen.Preview -> _previewState.value.selectedIllust?.let {
                NavigationEntry(screen = screen, preview = toPreviewSnapshot())
            }
            AppScreen.Author -> _authorState.value.author.userId?.let {
                NavigationEntry(screen = screen, author = _authorState.value.author.navigationSnapshot())
            }
            AppScreen.Series -> _novelState.value.series.takeIf { it.seriesId > 0L }?.let {
                NavigationEntry(screen = screen, series = it)
            }
            else -> NavigationEntry(screen = screen)
        }
    }

    internal fun Throwable.readableMessage(): String {
        if (this is PixivApiException) {
            return buildString {
                append(message)
                bodyExcerpt?.takeIf { it.isNotBlank() }?.let { append(" · ").append(it) }
            }
        }
        return message?.takeIf { it.isNotBlank() } ?: this::class.java.simpleName
    }

    override fun onCleared() {
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
        super.onCleared()
    }



}

internal fun HomeState.categoryState(category: HomeCategory): HomeCategoryState {
    return when (category) {
        HomeCategory.Illust -> illust
        HomeCategory.Manga -> manga
        HomeCategory.Novel -> novel
    }
}

internal fun HomeState.withCategoryState(
    category: HomeCategory,
    transform: (HomeCategoryState) -> HomeCategoryState,
): HomeState {
    return when (category) {
        HomeCategory.Illust -> copy(illust = transform(illust))
        HomeCategory.Manga -> copy(manga = transform(manga))
        HomeCategory.Novel -> copy(novel = transform(novel))
    }
}

internal fun HomeState.feed(feed: HomeFeed): FeedState {
    return feed(category, feed)
}

internal fun HomeState.feed(category: HomeCategory, feed: HomeFeed): FeedState {
    if (feed == HomeFeed.Walkthrough) return walkthrough
    val cat = categoryState(category)
    return when (feed) {
        HomeFeed.Walkthrough -> walkthrough
        HomeFeed.Recommended -> cat.recommended
        HomeFeed.Ranking -> cat.ranking
        HomeFeed.Latest -> cat.latest
    }
}

internal fun HomeState.withFeed(feed: HomeFeed, transform: (FeedState) -> FeedState): HomeState {
    return withFeed(category, feed, transform)
}

internal fun HomeState.withFeed(
    category: HomeCategory,
    feed: HomeFeed,
    transform: (FeedState) -> FeedState,
): HomeState {
    if (feed == HomeFeed.Walkthrough) return copy(walkthrough = transform(walkthrough))
    return withCategoryState(category) { cat ->
        when (feed) {
            HomeFeed.Walkthrough -> cat
            HomeFeed.Recommended -> cat.copy(recommended = transform(cat.recommended))
            HomeFeed.Ranking -> cat.copy(ranking = transform(cat.ranking))
            HomeFeed.Latest -> cat.copy(latest = transform(cat.latest))
        }
    }
}

internal fun HomeCategoryState.withBookmarkState(illustId: Long, isBookmarked: Boolean): HomeCategoryState {
    val updatedRecommended = recommended.withBookmarkState(illustId, isBookmarked)
    val updatedRanking = ranking.withBookmarkState(illustId, isBookmarked)
    val updatedLatest = latest.withBookmarkState(illustId, isBookmarked)
    if (
        updatedRecommended === recommended &&
        updatedRanking === ranking &&
        updatedLatest === latest
    ) return this
    return copy(
        recommended = updatedRecommended,
        ranking = updatedRanking,
        latest = updatedLatest,
    )
}

internal fun HomeState.withBookmarkState(illustId: Long, isBookmarked: Boolean): HomeState {
    val updatedWalkthrough = walkthrough.withBookmarkState(illustId, isBookmarked)
    val updatedIllust = illust.withBookmarkState(illustId, isBookmarked)
    val updatedManga = manga.withBookmarkState(illustId, isBookmarked)
    val updatedNovel = novel.withBookmarkState(illustId, isBookmarked)
    if (
        updatedWalkthrough === walkthrough &&
        updatedIllust === illust &&
        updatedManga === manga &&
        updatedNovel === novel
    ) {
        return this
    }
    return copy(
        walkthrough = updatedWalkthrough,
        illust = updatedIllust,
        manga = updatedManga,
        novel = updatedNovel,
    )
}

internal fun DiscoverState.feed(feed: DiscoverFeed): FeedState {
    return when (feed) {
        DiscoverFeed.Public -> publicWorks
        DiscoverFeed.Private -> privateWorks
    }
}

internal fun DiscoverState.withFeed(feed: DiscoverFeed, transform: (FeedState) -> FeedState): DiscoverState {
    return when (feed) {
        DiscoverFeed.Public -> copy(publicWorks = transform(publicWorks))
        DiscoverFeed.Private -> copy(privateWorks = transform(privateWorks))
    }
}

internal fun DiscoverState.withBookmarkState(illustId: Long, isBookmarked: Boolean): DiscoverState {
    val updatedPublicWorks = publicWorks.withBookmarkState(illustId, isBookmarked)
    val updatedPrivateWorks = privateWorks.withBookmarkState(illustId, isBookmarked)
    if (updatedPublicWorks === publicWorks && updatedPrivateWorks === privateWorks) return this
    return copy(
        publicWorks = updatedPublicWorks,
        privateWorks = updatedPrivateWorks,
    )
}

internal fun MyState.bookmarks(feed: BookmarkFeed): FeedState {
    return when (feed) {
        BookmarkFeed.Public -> bookmarks
        BookmarkFeed.Private -> privateBookmarks
    }
}

internal fun MyState.withBookmarks(
    feed: BookmarkFeed,
    transform: (FeedState) -> FeedState,
): MyState {
    return when (feed) {
        BookmarkFeed.Public -> copy(bookmarks = transform(bookmarks))
        BookmarkFeed.Private -> copy(privateBookmarks = transform(privateBookmarks))
    }
}

internal fun MyState.bookmarkNovels(feed: BookmarkFeed): FeedState {
    return when (feed) {
        BookmarkFeed.Public -> bookmarkNovels
        BookmarkFeed.Private -> privateBookmarkNovels
    }
}

internal fun MyState.withBookmarkNovels(
    feed: BookmarkFeed,
    transform: (FeedState) -> FeedState,
): MyState {
    return when (feed) {
        BookmarkFeed.Public -> copy(bookmarkNovels = transform(bookmarkNovels))
        BookmarkFeed.Private -> copy(privateBookmarkNovels = transform(privateBookmarkNovels))
    }
}

internal fun MyState.following(feed: FollowUserFeed): UserPreviewFeedState {
    return when (feed) {
        FollowUserFeed.Public -> publicFollowing
        FollowUserFeed.Private -> privateFollowing
    }
}

internal fun MyState.withFollowing(
    feed: FollowUserFeed,
    transform: (UserPreviewFeedState) -> UserPreviewFeedState,
): MyState {
    return when (feed) {
        FollowUserFeed.Public -> copy(publicFollowing = transform(publicFollowing))
        FollowUserFeed.Private -> copy(privateFollowing = transform(privateFollowing))
    }
}

internal fun MyState.withBookmarkState(illustId: Long, isBookmarked: Boolean): MyState {
    val updatedBookmarks = if (isBookmarked) {
        bookmarks.withBookmarkState(illustId, isBookmarked)
    } else {
        val filtered = bookmarks.items.filterNot { it.id == illustId }
        if (filtered.size == bookmarks.items.size) bookmarks else bookmarks.copy(items = filtered)
    }
    val updatedPrivateBookmarks = if (isBookmarked) {
        privateBookmarks.withBookmarkState(illustId, isBookmarked)
    } else {
        val filtered = privateBookmarks.items.filterNot { it.id == illustId }
        if (filtered.size == privateBookmarks.items.size) privateBookmarks else privateBookmarks.copy(items = filtered)
    }
        val updatedWorks = works.withBookmarkState(illustId, isBookmarked)
        if (
            updatedWorks === works &&
            updatedBookmarks === bookmarks &&
            updatedPrivateBookmarks === privateBookmarks
        ) {
            return this
        }
    return copy(
        works = updatedWorks,
        bookmarks = updatedBookmarks,
        privateBookmarks = updatedPrivateBookmarks,
    )
}

internal fun AuthorState.withBookmarkState(illustId: Long, isBookmarked: Boolean): AuthorState {
    val updatedIllusts = illusts.withBookmarkState(illustId, isBookmarked)
    val updatedManga = manga.withBookmarkState(illustId, isBookmarked)
    val updatedNovels = novels.withBookmarkState(illustId, isBookmarked)
    val updatedBookmarks = bookmarks.withBookmarkState(illustId, isBookmarked)
    if (
        updatedIllusts === illusts &&
        updatedManga === manga &&
        updatedNovels === novels &&
        updatedBookmarks === bookmarks
    ) {
        return this
    }
    return copy(
        illusts = updatedIllusts,
        manga = updatedManga,
        novels = updatedNovels,
        bookmarks = updatedBookmarks,
    )
}

internal fun AuthorState.feed(tab: AuthorWorkTab): FeedState {
    return when (tab) {
        AuthorWorkTab.Illust -> illusts
        AuthorWorkTab.Manga -> manga
        AuthorWorkTab.Novel -> novels
        AuthorWorkTab.Bookmarks -> bookmarks
    }
}

internal fun AuthorState.withFeed(tab: AuthorWorkTab, transform: (FeedState) -> FeedState): AuthorState {
    return when (tab) {
        AuthorWorkTab.Illust -> copy(illusts = transform(illusts))
        AuthorWorkTab.Manga -> copy(manga = transform(manga))
        AuthorWorkTab.Novel -> copy(novels = transform(novels))
        AuthorWorkTab.Bookmarks -> copy(bookmarks = transform(bookmarks))
    }
}

internal fun AuthorState.mergeProfile(profile: AuthorProfile): AuthorState {
    return copy(
        userId = profile.userId,
        userName = profile.userName,
        userAccount = profile.userAccount,
        userAvatarUrl = profile.avatarUrl,
        userComment = profile.comment,
        isFollowed = profile.isFollowed,
        followingCount = profile.followingCount,
        followerCount = profile.followerCount,
        myPixivCount = profile.myPixivCount,
        totalIllusts = profile.totalIllusts,
        totalManga = profile.totalManga,
        totalNovels = profile.totalNovels,
        totalBookmarks = profile.totalBookmarks,
    )
}

internal fun AuthorState.navigationSnapshot(): AuthorState {
    return copy(
        isLoadingProfile = false,
        isLoadingWorks = false,
        isFollowBusy = false,
        illusts = illusts.copy(isLoading = false),
        manga = manga.copy(isLoading = false),
        novels = novels.copy(isLoading = false),
        bookmarks = bookmarks.copy(isLoading = false),
    )
}

internal fun PixivViewModel.rankingRequestChanged(
    category: HomeCategory,
    mode: RankingMode,
    date: String?,
): Boolean {
    val home = _homeState.value
    val current = home.home.categoryState(category)
    return home.home.category != category || current.rankingMode != mode || home.rankingDate.apiDateOrNull() != date
}

internal fun String.apiDateOrNull(): String? {
    val value = trim().takeIf { it.isNotBlank() } ?: return null
    return value.takeIf { API_DATE_PATTERN.matches(it) }
}

internal fun String.apiPositiveIntOrNull(): Int? {
    return trim().toIntOrNull()?.takeIf { it > 0 }
}

internal val API_DATE_PATTERN = Regex("""\d{4}-\d{2}-\d{2}""")

internal fun FeedState.withBookmarkState(illustId: Long, isBookmarked: Boolean): FeedState {
    val updatedItems = items.withBookmarkState(illustId, isBookmarked)
    if (updatedItems === items) return this
    return copy(items = updatedItems)
}

internal fun PreviewSnapshot.withBookmarkState(illustId: Long, isBookmarked: Boolean): PreviewSnapshot {
    val updatedIllust = illust?.let {
        if (it.id == illustId) it.withBookmarkState(isBookmarked) else it
    }
    val updatedRelated = related.withBookmarkState(illustId, isBookmarked)
    if (updatedIllust === illust && updatedRelated === related) return this
    return copy(illust = updatedIllust, related = updatedRelated)
}

internal fun List<Illust>.withBookmarkState(illustId: Long, isBookmarked: Boolean): List<Illust> {
    val index = indexOfFirst { it.id == illustId }
    if (index == -1) return this
    val updated = this[index].withBookmarkState(isBookmarked)
    if (updated === this[index]) return this
    return toMutableList().also { it[index] = updated }
}

internal fun Illust.withBookmarkState(isBookmarked: Boolean): Illust {
    if (this.isBookmarked == isBookmarked) return this
    val adjustedBookmarks = when {
        isBookmarked && !this.isBookmarked -> totalBookmarks + 1
        !isBookmarked && this.isBookmarked -> (totalBookmarks - 1).coerceAtLeast(0)
        else -> totalBookmarks
    }
    return copy(isBookmarked = isBookmarked, totalBookmarks = adjustedBookmarks)
}

internal fun Illust.safeDownloadBaseName(suffix: String): String {
    val cleanTitle = title.ifBlank { "illust_$id" }
        .replace(Regex("""[\\/:*?"<>|]"""), "_")
        .take(80)
        .trim('_', ' ', '.')
        .ifBlank { "illust_$id" }
    return "${id}_${cleanTitle}_$suffix"
}

internal fun Illust.safeFolderName(): String {
    return title.sanitizeFileSegment(maxLength = 80).ifBlank { "illust_$id" }
}

internal fun String.sanitizeFileSegment(maxLength: Int = 64): String {
    return trim()
        .replace(Regex("""[\\/:*?"<>|]"""), "_")
        .replace(Regex("""\s+"""), " ")
        .trim('_', ' ', '.')
        .take(maxLength)
        .ifBlank { "unknown" }
}

internal fun buildDownloadRelativePath(
    rootDirectory: String,
    authorName: String,
    title: String? = null,
): String {
    val authorSegment = authorName.sanitizeFileSegment()
    val base = "$rootDirectory/IllustFerry/$authorSegment"
    val titleSegment = title?.sanitizeFileSegment()
    return if (titleSegment.isNullOrBlank()) base else "$base/$titleSegment"
}

internal fun List<Illust>.filteredBy(excludedTags: Set<String>): List<Illust> {
    if (excludedTags.isEmpty()) return this
    return filterNot { illust ->
        illust.tags.any { tag ->
            excludedTags.contains(tag.trim().trimStart('#').lowercase(Locale.ROOT))
        }
    }
}

internal fun IllustPage.filteredBy(excludedTags: Set<String>): IllustPage {
    if (excludedTags.isEmpty()) return this
    return copy(items = items.filteredBy(excludedTags))
}

internal fun UserPreviewPage.filteredBy(excludedTags: Set<String>): UserPreviewPage {
    if (excludedTags.isEmpty()) return this
    return copy(
        items = items.mapNotNull { user ->
            val filteredIllusts = user.illusts.filteredBy(excludedTags)
            if (filteredIllusts.isEmpty() && user.illusts.isNotEmpty()) null else user.copy(illusts = filteredIllusts)
        },
    )
}

internal fun normalizeFilteredTagsInput(value: String): String {
    return value.split(',')
        .map { it.trim().trimStart('#') }
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase(Locale.ROOT) }
        .joinToString(",")
}

internal fun normalizeBookmarkTag(value: String): String? {
    return value.trim()
        .trimStart('#')
        .replace(Regex("""\s+"""), " ")
        .take(40)
        .takeIf { it.isNotBlank() }
}

internal fun normalizeBookmarkTags(values: List<String>): List<String> {
    return values.mapNotNull(::normalizeBookmarkTag)
        .distinctBy { it.lowercase(Locale.ROOT) }
        .take(MAX_BOOKMARK_TAGS)
}

internal fun PuxivThemePalette.messageLabel(): String {
    return when (this) {
        PuxivThemePalette.Puxiv -> "Puxiv 蓝"
        PuxivThemePalette.Sakura -> "樱花"
        PuxivThemePalette.Mint -> "薄荷"
        PuxivThemePalette.Violet -> "紫罗兰"
        PuxivThemePalette.Amber -> "琥珀"
        PuxivThemePalette.Slate -> "青石"
        PuxivThemePalette.Custom -> "自定义"
    }
}

internal fun PixivViewModel.excludedTags(): Set<String> {
    return _settingsState.value.excludedTags()
}

internal fun SettingsUiState.excludedTags(): Set<String> {
    return filteredTagsInput.split(',')
        .map { it.trim().trimStart('#').lowercase(Locale.ROOT) }
        .filter { it.isNotBlank() }
        .toSet()
}

internal fun Illust.previewImageCount(): Int = imageUrls.ifEmpty { listOfNotNull(previewUrl) }.size

internal fun String.fileExtension(): String {
    val cleanPath = substringBefore('?').substringBefore('#')
    val extension = cleanPath.substringAfterLast('.', "").lowercase(Locale.US)
    return when (extension) {
        "jpg", "jpeg" -> ".jpg"
        "png" -> ".png"
        "webp" -> ".webp"
        "gif" -> ".gif"
        else -> ".jpg"
    }
}

internal fun String.mimeType(): String {
    return when (substringAfterLast('.', "").lowercase(Locale.US)) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "zip" -> "application/zip"
        "txt" -> "text/plain"
        else -> "image/jpeg"
    }
}
