package JunZi.Pixiv

import kotlinx.coroutines.flow.update

internal fun PixivViewModel.openHome() {
    navigateTo(AppScreen.Home, addToBackStack = false)
    loadHome(refresh = false)
}
internal fun PixivViewModel.openSearch() {
    navigateTo(AppScreen.Search, addToBackStack = false)
    loadTrendingTags(refresh = false)
    loadDiscover(refresh = false)
}
internal fun PixivViewModel.openMe() {
    navigateTo(AppScreen.Me, addToBackStack = false)
    loadMine(refresh = false)
}
internal fun PixivViewModel.openSettings() {
    navigateTo(AppScreen.Settings)
}
internal fun PixivViewModel.openWebPixiv() {
    navigateTo(AppScreen.WebPixiv)
}
internal fun PixivViewModel.openLoginScreen() {
    navigateTo(AppScreen.Login)
}
internal fun PixivViewModel.showMainPage(screen: AppScreen) {
    if (screen !in setOf(AppScreen.Home, AppScreen.Spotlight, AppScreen.Search, AppScreen.Me)) return
    navigateTo(screen, addToBackStack = false)
}
internal fun PixivViewModel.ensureMainPageLoaded(screen: AppScreen) {
    // 特辑分类页匿名可读，未登录也允许加载。
    if (_authState.value.session == null && screen !in setOf(AppScreen.Home, AppScreen.Spotlight, AppScreen.Me)) return
    when (screen) {
        AppScreen.Home -> loadHome(refresh = false)
        AppScreen.Spotlight -> loadSpotlight(refresh = false)
        AppScreen.Search -> {
            loadTrendingTags(refresh = false)
            loadDiscover(refresh = false)
        }
        AppScreen.Me -> loadMine(refresh = false)
        else -> Unit
    }
}
internal fun PixivViewModel.backToLogin() = goBack()

/**
 * 非破坏性地查看当前页面执行一次返回后将落到的真实目标，用于返回预测手势期间实时渲染底层页面。
 * 注意：此方法绝不能弹出或修改任何状态，以便用户取消返回手势时零代价恢复。
 */
internal fun PixivViewModel.peekBackTarget(): BackTargetPreview? {
    val current = _shellState.value.screen
    val preview = _previewState.value
    if (current == AppScreen.Preview && preview.isFullScreenPreview) {
        return BackTargetPreview.Screen(screen = AppScreen.Preview)
    }
    if (current == AppScreen.Preview && previewBackStack.isNotEmpty()) {
        return BackTargetPreview.PreviewSnapshotTarget(previewBackStack.last())
    }
    if (current in MAIN_TAB_SCREENS) {
        return if (current == AppScreen.Home) null else BackTargetPreview.MainTab(AppScreen.Home)
    }
    val entry = backStack.lastOrNull()
    val target = entry?.screen ?: current.defaultBackTarget()
    if (target in MAIN_TAB_SCREENS) {
        return BackTargetPreview.MainTab(target)
    }
    return BackTargetPreview.Screen(
        screen = target,
        preview = entry?.preview?.takeIf { target == AppScreen.Preview },
        author = entry?.author?.takeIf { target == AppScreen.Author },
        series = entry?.series?.takeIf { target == AppScreen.Series },
    )
}

internal val MAIN_TAB_SCREENS = setOf(
    AppScreen.Home,
    AppScreen.Spotlight,
    AppScreen.Search,
    AppScreen.Me,
)

internal fun PixivViewModel.goBack() {
    val currentState = _shellState.value
    val current = currentState.screen
    if (current == AppScreen.Preview && _previewState.value.isFullScreenPreview) {
        closeFullScreenPreview()
        return
    }
    if (current == AppScreen.Spotlight || current == AppScreen.Search || current == AppScreen.Me) {
        openHome()
        return
    }
    if (current == AppScreen.Preview && previewBackStack.isNotEmpty()) {
        val previous = previewBackStack.removeLast()
        _previewState.update {
            it.copy(
                selectedIllust = previous.illust,
                selectedBookmark = previous.selectedBookmark,
                selectedImageIndex = previous.selectedImageIndex,
                related = previous.related,
                comments = previous.comments,
                ugoiraFrames = previous.ugoiraFrames,
                ugoiraLoadedFrames = previous.ugoiraLoadedFrames,
                ugoiraTotalFrames = previous.ugoiraTotalFrames,
                previewReturnScreen = previous.returnScreen,
                isFullScreenPreview = false,
                isPreviewLoading = false,
            )
        }
        showMessage(null)
        return
    }
    val targetEntry = backStack.removeLastOrNull()
    val target = targetEntry?.screen ?: current.defaultBackTarget()
    if (current == AppScreen.Preview) {
        previewBackStack.clear()
    }
    val previewSnapshot = targetEntry?.preview?.takeIf { target == AppScreen.Preview }
    val authorSnapshot = targetEntry?.author?.takeIf {
        target == AppScreen.Author && _authorState.value.author.userId != it.userId
    }
    val seriesSnapshot = targetEntry?.series?.takeIf { target == AppScreen.Series }
    _previewState.update { state ->
        state.copy(
            selectedIllust = when {
                previewSnapshot != null -> previewSnapshot.illust
                current == AppScreen.Preview -> null
                else -> state.selectedIllust
            },
            selectedBookmark = when {
                previewSnapshot != null -> previewSnapshot.selectedBookmark
                current == AppScreen.Preview -> SelectedBookmarkState()
                else -> state.selectedBookmark
            },
            selectedImageIndex = previewSnapshot?.selectedImageIndex
                ?: if (current == AppScreen.Preview) 0 else state.selectedImageIndex,
            related = previewSnapshot?.related ?: if (current == AppScreen.Preview) FeedState() else state.related,
            comments = previewSnapshot?.comments ?: if (current == AppScreen.Preview) CommentState() else state.comments,
            ugoiraFrames = previewSnapshot?.ugoiraFrames ?: if (current == AppScreen.Preview) emptyList() else state.ugoiraFrames,
            ugoiraLoadedFrames = previewSnapshot?.ugoiraLoadedFrames ?: if (current == AppScreen.Preview) 0 else state.ugoiraLoadedFrames,
            ugoiraTotalFrames = previewSnapshot?.ugoiraTotalFrames ?: if (current == AppScreen.Preview) 0 else state.ugoiraTotalFrames,
            previewReturnScreen = previewSnapshot?.returnScreen ?: state.previewReturnScreen,
            isFullScreenPreview = if (previewSnapshot != null || current == AppScreen.Preview) false else state.isFullScreenPreview,
            isPreviewLoading = if (previewSnapshot != null || current == AppScreen.Preview) false else state.isPreviewLoading,
        )
    }
    if (current == AppScreen.NovelReader && target != AppScreen.NovelReader) {
        _novelState.update { it.copy(novelReader = NovelReaderState()) }
    }
    if (current == AppScreen.SpotlightArticle && target != AppScreen.SpotlightArticle) {
        _spotlightState.update { it.copy(article = null, articleState = SpotlightArticleState()) }
    }
    if (authorSnapshot != null) {
        _authorState.update { it.copy(author = authorSnapshot) }
    } else if (current == AppScreen.Author && target != AppScreen.Preview) {
        _authorState.update { it.copy(author = AuthorState()) }
    }
    if (seriesSnapshot != null) {
        _novelState.update { it.copy(series = seriesSnapshot) }
    } else if (current == AppScreen.Series && target != AppScreen.Series) {
        _novelState.update { it.copy(series = SeriesState()) }
    }
    _shellState.update { it.copy(screen = target) }
    showMessage(null)
    when (target) {
        AppScreen.Home -> loadHome(refresh = false)
        AppScreen.Search -> {
            loadTrendingTags(refresh = false)
            loadDiscover(refresh = false)
        }
        AppScreen.Me -> loadMine(refresh = false)
        AppScreen.Author -> {
            if (_authorState.value.author.userId != null) {
                loadAuthorProfile()
                loadAuthorWorks(
                    refresh = _authorState.value.author.feed(_authorState.value.author.selectedTab).items.isEmpty(),
                    tab = _authorState.value.author.selectedTab,
                )
            }
        }
        else -> Unit
    }
}
internal fun PixivViewModel.navigateTo(screen: AppScreen, addToBackStack: Boolean = true) {
    val current = _shellState.value.screen
    if (current == screen) return
    if (addToBackStack) pushBackStack(current)
    _shellState.update { it.copy(screen = screen) }
}
internal fun PixivViewModel.pushBackStack(screen: AppScreen) {
    val entry = toNavigationEntry(screen) ?: return
    if (backStack.lastOrNull()?.screen == screen) {
        backStack.removeLast()
    }
    backStack.addLast(entry)
}
internal fun PixivViewModel.resetNavigation(screen: AppScreen) {
    backStack.clear()
    previewBackStack.clear()
    _shellState.update { it.copy(screen = screen) }
}
