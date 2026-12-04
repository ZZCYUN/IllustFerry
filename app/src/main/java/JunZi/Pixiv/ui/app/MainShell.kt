package JunZi.Pixiv.ui.app

import JunZi.Pixiv.*
import JunZi.Pixiv.ui.HomeScreen
import JunZi.Pixiv.ui.MeScreen
import JunZi.Pixiv.ui.SearchScreen
import JunZi.Pixiv.ui.SpotlightScreen
import JunZi.Pixiv.ui.motion.LocalPuxivMotionConfig
import JunZi.Pixiv.ui.motion.PredictiveBackLayer
import JunZi.Pixiv.ui.motion.PredictiveBackProgressState
import JunZi.Pixiv.ui.motion.PuxivMotionTokens
import JunZi.Pixiv.ui.motion.sanitizeBackProgress
import androidx.activity.BackEventCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
internal fun MainShell(
    screen: AppScreen,
    isTransientOverlayActive: Boolean,
    viewModel: PixivViewModel,
    transientBackReveal: PredictiveBackProgressState,
    suppressTransientReveal: Boolean = false,
) {
    val mainScreens = remember {
        listOf(AppScreen.Home, AppScreen.Spotlight, AppScreen.Search, AppScreen.Me)
    }
    val initialMainScreen = if (screen == AppScreen.Settings) AppScreen.Me else screen
    val pagerState = rememberPagerState(
        initialPage = mainScreens.indexOf(initialMainScreen).takeIf { it >= 0 } ?: 0,
    ) { mainScreens.size }
    val coroutineScope = rememberCoroutineScope()
    val currentScreen by rememberUpdatedState(screen)
    var requestedPage by remember {
        mutableIntStateOf(mainScreens.indexOf(initialMainScreen).takeIf { it >= 0 } ?: 0)
    }
    var snapNextPageScroll by remember { mutableStateOf(false) }
    val selectedMainScreen = if (screen == AppScreen.Settings) {
        AppScreen.Me
    } else {
        mainScreens.getOrNull(requestedPage) ?: AppScreen.Home
    }

    LaunchedEffect(screen) {
        val target = mainScreens.indexOf(
            if (screen == AppScreen.Settings) AppScreen.Me else screen,
        )
        if (target >= 0) {
            val wasRequested = requestedPage
            requestedPage = target
            if (wasRequested != target && target != pagerState.currentPage) {
                if (snapNextPageScroll) {
                    snapNextPageScroll = false
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(target)
                }
            } else {
                snapNextPageScroll = false
            }
        }
    }
    LaunchedEffect(pagerState) {
        var hasInitialPage = false
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page ->
                if (!hasInitialPage) {
                    hasInitialPage = true
                    return@collect
                }
                val settledScreen = mainScreens.getOrNull(page) ?: return@collect
                if (settledScreen == currentScreen) {
                    viewModel.ensureMainPageLoaded(settledScreen)
                    return@collect
                }
                viewModel.showMainPage(settledScreen)
                viewModel.ensureMainPageLoaded(settledScreen)
            }
    }

    fun animateToMainPage(index: Int) {
        requestedPage = index
        val targetScreen = mainScreens[index]
        if (pagerState.currentPage == index) {
            if (currentScreen != targetScreen) {
                viewModel.showMainPage(targetScreen)
            }
            viewModel.ensureMainPageLoaded(targetScreen)
            return
        }
        coroutineScope.launch {
            pagerState.animateScrollToPage(index)
        }
    }

    val motion = LocalPuxivMotionConfig.current
    val tabBackReveal = remember { PredictiveBackProgressState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val reveal = if (isTransientOverlayActive &&
                    !suppressTransientReveal &&
                    motion.predictiveBackEnabled &&
                    !motion.reducedMotionEnabled &&
                    transientBackReveal.isActive
                ) {
                    sanitizeBackProgress(transientBackReveal.revealProgress, fallback = 0f)
                } else {
                    0f
                }
                if (reveal > 0.002f) {
                    val minScale = PuxivMotionTokens.PredictiveUnderlyingMinScale
                    val scale = minScale + (1f - minScale) * reveal
                    scaleX = scale
                    scaleY = scale
                    val dir = if (transientBackReveal.swipeEdge == BackEventCompat.EDGE_LEFT) -1f else 1f
                    translationX = dir * size.width * PuxivMotionTokens.PredictiveUnderlyingParallaxFraction * (1f - reveal)
                    alpha = 0.78f + 0.22f * reveal
                } else {
                    scaleX = 1f
                    scaleY = 1f
                    translationX = 0f
                    alpha = 1f
                }
            },
    ) {
        Scaffold(
            bottomBar = {
                MainBottomBar(
                    current = selectedMainScreen,
                    onHome = { animateToMainPage(0) },
                    onSpotlight = { animateToMainPage(1) },
                    onSearch = { animateToMainPage(2) },
                    onMe = { animateToMainPage(3) },
                    predictiveTarget = if (!isTransientOverlayActive && selectedMainScreen != AppScreen.Home) {
                        AppScreen.Home
                    } else {
                        null
                    },
                    predictiveState = tabBackReveal,
                    modifier = Modifier.graphicsLayer {
                        val reveal = if (isTransientOverlayActive &&
                            !suppressTransientReveal &&
                            motion.predictiveBackEnabled &&
                            !motion.reducedMotionEnabled &&
                            transientBackReveal.isActive
                        ) {
                            sanitizeBackProgress(transientBackReveal.revealProgress, fallback = 0f)
                        } else {
                            0f
                        }
                        if (reveal > 0.002f) {
                            translationY = 24.dp.toPx() * (1f - reveal)
                            alpha = 0.7f + 0.3f * reveal
                        } else {
                            translationY = 0f
                            alpha = 1f
                        }
                    },
                )
            },
            contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        ) { padding ->
            PredictiveBackLayer(
                enabled = !isTransientOverlayActive && selectedMainScreen != AppScreen.Home,
                onCommitBack = { fromPredictive ->
                    if (fromPredictive) {
                        snapNextPageScroll = true
                        requestedPage = 0
                        viewModel.goBack()
                        pagerState.scrollToPage(0)
                    } else {
                        viewModel.goBack()
                    }
                    true
                },
                allowUnderlyingDuringGesture = selectedMainScreen != AppScreen.Home,
                anchorToBottomCorners = true,
                progressState = tabBackReveal,
                underlayContent = {
                    HomeTabRoute(viewModel = viewModel, contentPadding = padding)
                },
            ) {
                Box(Modifier.fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                        userScrollEnabled = true,
                        key = { index -> mainScreens[index].name },
                    ) { page ->
                        when (mainScreens[page]) {
                            AppScreen.Home -> HomeTabRoute(viewModel = viewModel, contentPadding = padding)
                            AppScreen.Spotlight -> SpotlightTabRoute(viewModel = viewModel, contentPadding = padding)
                            AppScreen.Search -> SearchTabRoute(viewModel = viewModel, contentPadding = padding)
                            AppScreen.Me -> MeTabRoute(
                                isActive = selectedMainScreen == AppScreen.Me,
                                viewModel = viewModel,
                                contentPadding = padding,
                            )
                            else -> Unit
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val reveal = if (isTransientOverlayActive &&
                        !suppressTransientReveal &&
                        motion.predictiveBackEnabled &&
                        !motion.reducedMotionEnabled &&
                        transientBackReveal.isActive
                    ) {
                        sanitizeBackProgress(transientBackReveal.revealProgress, fallback = 0f)
                    } else {
                        0f
                    }
                    if (reveal > 0.002f && reveal < 0.998f) {
                        val scrimAlpha = PuxivMotionTokens.PredictiveScrimMaxAlpha * (1f - reveal)
                        if (scrimAlpha > 0.001f) {
                            drawRect(color = Color.Black, alpha = scrimAlpha)
                        }
                    }
                },
        )
    }
}

@Composable
private fun HomeTabRoute(
    viewModel: PixivViewModel,
    contentPadding: PaddingValues,
) {
    val home by viewModel.homeState.collectAsStateWithLifecycle()
    val auth by viewModel.authState.collectAsStateWithLifecycle()
    val search by viewModel.searchState.collectAsStateWithLifecycle()
    val shell by viewModel.shellState.collectAsStateWithLifecycle()
    val collectionBooks by viewModel.collectionBooksState.collectAsStateWithLifecycle()

    HomeScreen(
        session = auth.session,
        home = home.home,
        keyword = search.keyword,
        isBusy = shell.isBusy,
        contentPadding = contentPadding,
        onKeywordChange = viewModel::updateKeyword,
        onSubmitSearch = viewModel::submitHomeSearch,
        onLoadHome = { viewModel.loadHome(refresh = true) },
        onLoadFeed = { feed, refresh -> viewModel.loadHomeFeed(feed, refresh) },
        onRankingModeChange = viewModel::updateRankingMode,
        onOpenPreview = viewModel::openPreview,
        onSelectHomeTab = viewModel::selectHomeTab,
        onSelectFeedPage = viewModel::selectHomeFeedPage,
        collectionBooks = collectionBooks,
        onLoadMoreCollectionBooks = viewModel::loadMoreCollectionBooks,
        onOpenCollectionBook = viewModel::openCollectionBook,
    )
}

@Composable
private fun SpotlightTabRoute(
    viewModel: PixivViewModel,
    contentPadding: PaddingValues,
) {
    val spotlight by viewModel.spotlightState.collectAsStateWithLifecycle()

    SpotlightScreen(
        spotlight = spotlight,
        contentPadding = contentPadding,
        onBack = viewModel::goBack,
        onSelectCategory = viewModel::selectSpotlightCategory,
        onLoad = { viewModel.loadSpotlight(refresh = true) },
        onLoadMore = viewModel::loadMoreSpotlight,
        onOpenArticle = viewModel::openSpotlightArticle,
    )
}

@Composable
private fun SearchTabRoute(
    viewModel: PixivViewModel,
    contentPadding: PaddingValues,
) {
    val search by viewModel.searchState.collectAsStateWithLifecycle()
    val shell by viewModel.shellState.collectAsStateWithLifecycle()

    SearchScreen(
        keyword = search.keyword,
        isBusy = shell.isBusy,
        searchKind = search.searchKind,
        searchTarget = search.searchTarget,
        searchSort = search.searchSort,
        isTrendingLoading = search.isTrendingLoading,
        trendingTags = search.trendingTags,
        discover = search.discover,
        items = search.items,
        searchUsers = search.searchUsers,
        isSearchActive = search.isSearchActive,
        isLoadingMore = search.isLoadingMore,
        nextUrl = search.nextUrl,
        contentPadding = contentPadding,
        onKeywordChange = viewModel::updateKeyword,
        onSearch = viewModel::search,
        onLoadMore = viewModel::loadMore,
        onSearchKindChange = viewModel::updateSearchKind,
        onSearchSortChange = viewModel::updateSearchSort,
        onSearchTargetChange = viewModel::updateSearchTarget,
        onTrendingTagClick = viewModel::searchTrendingTag,
        onReturnToDiscover = viewModel::returnToDiscover,
        onOpenPreview = viewModel::openPreview,
        onOpenAuthor = viewModel::openAuthor,
        onRefreshDiscover = { viewModel.loadDiscover(refresh = true) },
        onLoadMoreDiscover = viewModel::loadDiscoverFeed,
    )
}

@Composable
private fun MeTabRoute(
    isActive: Boolean,
    viewModel: PixivViewModel,
    contentPadding: PaddingValues,
) {
    val auth by viewModel.authState.collectAsStateWithLifecycle()
    val mine by viewModel.mineState.collectAsStateWithLifecycle()

    MeScreen(
        isActive = isActive,
        session = auth.session,
        mine = mine.mine,
        history = mine.history,
        downloads = mine.downloads.items,
        contentPadding = contentPadding,
        onLoadMine = { viewModel.loadMine(refresh = true) },
        onLoadWorks = { viewModel.loadMyWorks(refresh = true) },
        onLoadBookmarks = { feed, tag -> viewModel.loadMyBookmarks(feed, tag, refresh = true) },
        onLoadBookmarkNovels = { feed, tag -> viewModel.loadMyBookmarkNovels(feed, tag, refresh = true) },
        onLoadBookmarkTags = { viewModel.loadMyBookmarkTags(refresh = true) },
        onLoadHistory = { viewModel.loadHistory(refresh = true) },
        onLoadMoreWorks = { viewModel.loadMyWorks(refresh = false) },
        onLoadMoreBookmarks = { feed, tag -> viewModel.loadMyBookmarks(feed, tag, refresh = false) },
        onLoadMoreBookmarkNovels = { feed, tag -> viewModel.loadMyBookmarkNovels(feed, tag, refresh = false) },
        onLoadMoreHistory = viewModel::loadMoreHistory,
        onLoadFollowing = { viewModel.loadMyFollowing(it, refresh = true) },
        onLoadMoreFollowing = { viewModel.loadMyFollowing(it, refresh = false) },
        onClearHistory = viewModel::clearHistory,
        onDeleteHistory = viewModel::deleteHistoryItem,
        onDeleteDownload = viewModel::deleteDownloadItem,
        onOpenPreview = viewModel::openPreview,
        onOpenAuthor = viewModel::openAuthor,
        onUploadIllust = viewModel::uploadIllust,
        onUploadNovel = viewModel::uploadNovel,
        onOpenDownloadPreview = viewModel::openDownloadedPreview,
        onOpenSettings = viewModel::openSettings,
        onLogout = viewModel::logout,
        onOpenLogin = viewModel::openLoginScreen,
        onStartWebLogin = viewModel::startWebLogin,
    )
}
