package JunZi.Pixiv.ui

import JunZi.Pixiv.*
import JunZi.Pixiv.data.model.BookmarkRestrict
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.ui.app.MainShell
import JunZi.Pixiv.ui.image.PuxivAvatarImageSize
import JunZi.Pixiv.ui.image.PuxivImageShape
import JunZi.Pixiv.ui.image.PuxivSurfaceShape
import JunZi.Pixiv.ui.motion.LocalPuxivMotionConfig
import JunZi.Pixiv.ui.motion.PredictiveBackLayer
import JunZi.Pixiv.ui.motion.PredictiveBackProgressState
import JunZi.Pixiv.ui.motion.PuxivMotionConfig
import JunZi.Pixiv.ui.motion.PuxivTransitions
import JunZi.Pixiv.ui.motion.findComponentActivity
import JunZi.Pixiv.ui.screens.auth.LoginScreen
import JunZi.Pixiv.ui.theme.PuxivTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal val LocalSeriesOpener = staticCompositionLocalOf<((Illust) -> Unit)?> { null }

private val MAIN_TAB_SET = setOf(
    AppScreen.Home,
    AppScreen.Spotlight,
    AppScreen.Search,
    AppScreen.Me,
)

/** 全屏浮层页面（以覆盖层形式盖在主壳之上，进出带过渡与返回预测）。 */
private val TRANSIENT_SCREENS = setOf(
    AppScreen.Login,
    AppScreen.WebLogin,
    AppScreen.WebPixiv,
    AppScreen.SpotlightArticle,
    AppScreen.CollectionDetail,
    AppScreen.Preview,
    AppScreen.Author,
    AppScreen.NovelReader,
    AppScreen.Series,
    AppScreen.Settings,
)

@Composable
fun PuxivApp(viewModel: PixivViewModel) {
    val shell by viewModel.shellState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val preview by viewModel.previewState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val transientStateHolder = rememberSaveableStateHolder()

    val mainShellScreen = remember(shell.screen, preview.previewReturnScreen) {
        when {
            shell.screen in MAIN_TAB_SET -> shell.screen
            shell.screen == AppScreen.Preview -> preview.previewReturnScreen
            else -> viewModel.backStack.lastOrNull { it.screen in MAIN_TAB_SET }?.screen ?: AppScreen.Home
        }
    }
    val showMainShell = mainShellScreen in MAIN_TAB_SET
    val showTransientScreen = shell.screen in TRANSIENT_SCREENS
    var lastTransientScreen by remember { mutableStateOf<AppScreen?>(null) }
    LaunchedEffect(shell.screen) {
        if (shell.screen in TRANSIENT_SCREENS) {
            lastTransientScreen = shell.screen
        }
    }
    val activeTransientScreen = if (showTransientScreen) shell.screen else lastTransientScreen
    val motionConfig = remember(settings.predictiveBackEnabled, settings.reducedMotionEnabled) {
        PuxivMotionConfig(
            predictiveBackEnabled = settings.predictiveBackEnabled,
            reducedMotionEnabled = settings.reducedMotionEnabled,
        )
    }

    PuxivTheme(
        themeMode = settings.themeMode,
        useMaterialYou = settings.useMaterialYou,
        palette = settings.themePalette,
        customPalette = settings.customPalette,
    ) {
        val context = LocalContext.current
        val windowBackground = MaterialTheme.colorScheme.background
        LaunchedEffect(context, windowBackground) {
            context.findComponentActivity()?.window?.setBackgroundDrawable(windowBackground.toArgb().toDrawable())
        }

        LaunchedEffect(shell.message) {
            val message = shell.message
            if (message != null) {
                snackbarHostState.showSnackbar(message)
                viewModel.clearMessage()
            }
        }

        val seriesOpener: (Illust) -> Unit = remember(viewModel) {
            { illust ->
                val sid = illust.seriesId ?: 0L
                if (sid > 0L && !illust.type.equals("novel", ignoreCase = true)) {
                    viewModel.openSeries(
                        seriesId = sid,
                        initialTitle = illust.seriesTitle.orEmpty(),
                    )
                }
            }
        }

        CompositionLocalProvider(
            LocalPuxivMotionConfig provides motionConfig,
            LocalSeriesOpener provides seriesOpener,
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Box(Modifier.fillMaxSize()) {
                    val backTarget = viewModel.peekBackTarget()
                    val hasNestedUnderlay = backTarget is BackTargetPreview.PreviewSnapshotTarget ||
                        backTarget is BackTargetPreview.Screen
                    val transientBackReveal = remember { PredictiveBackProgressState() }
                    var frozenBackTarget by remember { mutableStateOf(backTarget) }
                    var frozenHasNestedUnderlay by remember { mutableStateOf(hasNestedUnderlay) }
                    val effectiveBackTarget = if (transientBackReveal.isActive) frozenBackTarget else backTarget
                    val effectiveHasNestedUnderlay = if (transientBackReveal.isActive) {
                        frozenHasNestedUnderlay
                    } else {
                        hasNestedUnderlay
                    }
                    SideEffect {
                        if (!transientBackReveal.isActive) {
                            frozenBackTarget = backTarget
                            frozenHasNestedUnderlay = hasNestedUnderlay
                        }
                    }
                    var suppressNextTransientExit by remember { mutableStateOf(false) }
                    var suppressNextTransientSwitch by remember { mutableStateOf(false) }
                    var suppressNextPreviewSwitch by remember { mutableStateOf(false) }

                    LaunchedEffect(showTransientScreen) {
                        if (!showTransientScreen) {
                            suppressNextTransientExit = false
                        }
                    }
                    LaunchedEffect(activeTransientScreen) {
                        suppressNextTransientSwitch = false
                    }

                    if (showMainShell) {
                        MainShell(
                            screen = mainShellScreen,
                            isTransientOverlayActive = showTransientScreen,
                            viewModel = viewModel,
                            transientBackReveal = transientBackReveal,
                            suppressTransientReveal = effectiveHasNestedUnderlay,
                        )
                    }

                    AnimatedVisibility(
                        visible = showTransientScreen,
                        enter = PuxivTransitions.transientEnter(motionConfig),
                        exit = if (suppressNextTransientExit) {
                            ExitTransition.None
                        } else {
                            PuxivTransitions.transientExit(motionConfig)
                        },
                    ) {
                        PredictiveBackLayer(
                            enabled = showTransientScreen &&
                                activeTransientScreen != AppScreen.Login &&
                                !preview.isFullScreenPreview,
                            onCommitBack = { fromPredictive ->
                                val prevScreen = activeTransientScreen
                                val prevIllustId = preview.selectedIllust?.id
                                viewModel.goBack()
                                val nextScreen = viewModel.shellState.value.screen
                                val nextIllustId = viewModel.previewState.value.selectedIllust?.id
                                if (fromPredictive) {
                                    when {
                                        nextScreen !in TRANSIENT_SCREENS -> suppressNextTransientExit = true
                                        nextScreen != prevScreen -> suppressNextTransientSwitch = true
                                        nextScreen == AppScreen.Preview && nextIllustId != prevIllustId -> {
                                            suppressNextPreviewSwitch = true
                                        }
                                    }
                                }
                                nextScreen in TRANSIENT_SCREENS
                            },
                            allowUnderlyingDuringGesture = effectiveHasNestedUnderlay,
                            progressState = transientBackReveal,
                            underlayContent = {
                                PredictiveBackUnderlay(target = effectiveBackTarget)
                            },
                        ) {
                            AnimatedContent(
                                targetState = activeTransientScreen,
                                transitionSpec = {
                                    when {
                                        suppressNextTransientSwitch -> {
                                            EnterTransition.None togetherWith ExitTransition.None
                                        }
                                        initialState in TRANSIENT_SCREENS && targetState in TRANSIENT_SCREENS -> {
                                            PuxivTransitions.screenSwitch<AppScreen?>(motionConfig)(this)
                                        }
                                        else -> {
                                            EnterTransition.None togetherWith ExitTransition.None
                                        }
                                    }
                                },
                                label = "transient-screen",
                            ) { screen ->
                                when (screen) {
                                    AppScreen.Login -> LoginRoute(viewModel = viewModel)
                                    AppScreen.WebLogin -> WebLoginRoute(viewModel = viewModel)
                                    AppScreen.WebPixiv -> WebPixivScreen(onBack = viewModel::goBack)
                                    AppScreen.SpotlightArticle -> transientStateHolder.SaveableStateProvider(
                                        key = "spotlight-article",
                                    ) {
                                        SpotlightArticleRoute(viewModel = viewModel)
                                    }
                                    AppScreen.CollectionDetail -> transientStateHolder.SaveableStateProvider(
                                        key = "collection-detail",
                                    ) {
                                        CollectionDetailRoute(viewModel = viewModel)
                                    }
                                    AppScreen.Preview -> PreviewRoute(
                                        viewModel = viewModel,
                                        suppressNextSwitch = suppressNextPreviewSwitch,
                                        onResetSuppressSwitch = { suppressNextPreviewSwitch = false },
                                    )
                                    AppScreen.Author -> AuthorRoute(
                                        viewModel = viewModel,
                                        stateHolder = transientStateHolder,
                                    )
                                    AppScreen.NovelReader -> NovelReaderRoute(viewModel = viewModel)
                                    AppScreen.Series -> SeriesRoute(viewModel = viewModel)
                                    AppScreen.Settings -> SettingsRoute(viewModel = viewModel)
                                    else -> Unit
                                }
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginRoute(viewModel: PixivViewModel) {
    val auth by viewModel.authState.collectAsStateWithLifecycle()
    val shell by viewModel.shellState.collectAsStateWithLifecycle()

    LoginScreen(
        accessTokenInput = auth.accessTokenInput,
        refreshTokenInput = auth.refreshTokenInput,
        authCodeInput = auth.authCodeInput,
        isBusy = shell.isBusy,
        loginUrl = auth.loginUrl,
        onAccessTokenChange = viewModel::updateAccessToken,
        onRefreshTokenChange = viewModel::updateRefreshToken,
        onAuthCodeChange = viewModel::updateAuthCode,
        onSaveToken = viewModel::saveManualToken,
        onStartWebLogin = viewModel::startWebLogin,
        onExchangeCode = { viewModel.exchangeAuthCode() },
    )
}

@Composable
private fun WebLoginRoute(viewModel: PixivViewModel) {
    val auth by viewModel.authState.collectAsStateWithLifecycle()

    WebLoginScreen(
        loginUrl = auth.loginUrl,
        onBack = viewModel::goBack,
        onCode = { code, useNetworkProxy -> viewModel.exchangeAuthCode(code, useNetworkProxy) },
    )
}

@Composable
private fun SpotlightArticleRoute(viewModel: PixivViewModel) {
    val spotlight by viewModel.spotlightState.collectAsStateWithLifecycle()

    SpotlightArticleScreen(
        headline = spotlight.article,
        state = spotlight.articleState,
        contentPadding = PaddingValues(0.dp),
        onBack = viewModel::goBack,
        onRetry = { spotlight.article?.let { viewModel.loadSpotlightArticle(it.id) } },
        onOpenIllust = viewModel::openPreview,
        onTagClick = viewModel::searchTag,
    )
}

@Composable
private fun CollectionDetailRoute(viewModel: PixivViewModel) {
    val collectionDetail by viewModel.collectionDetailState.collectAsStateWithLifecycle()

    CollectionDetailScreen(
        state = collectionDetail,
        contentPadding = PaddingValues(0.dp),
        onBack = viewModel::goBack,
        onRetry = { collectionDetail.collection?.let { viewModel.loadCollectionDetail(it.id) } },
        onOpenWork = viewModel::openPreview,
        onOpenWorkById = viewModel::openPreviewById,
    )
}

@Composable
private fun PreviewRoute(
    viewModel: PixivViewModel,
    suppressNextSwitch: Boolean,
    onResetSuppressSwitch: () -> Unit,
) {
    val preview by viewModel.previewState.collectAsStateWithLifecycle()
    val shell by viewModel.shellState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val mine by viewModel.mineState.collectAsStateWithLifecycle()
    val motionConfig = LocalPuxivMotionConfig.current

    LaunchedEffect(preview.selectedIllust?.id) {
        onResetSuppressSwitch()
    }

    AnimatedContent(
        targetState = preview.selectedIllust?.id ?: 0L,
        transitionSpec = {
            if (suppressNextSwitch) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                PuxivTransitions.screenSwitch<Long>(motionConfig)(this)
            }
        },
        label = "preview-stack-switch",
    ) { _ ->
        PreviewScreen(
            preview = preview,
            shell = shell,
            settings = settings,
            onBack = viewModel::goBack,
            onSelectImage = viewModel::selectImage,
            bookmarkTags = mine.mine.bookmarkTags(),
            areBookmarkTagsLoaded = mine.mine.hasBookmarkTagsLoaded,
            onBookmarkPublic = { tags ->
                viewModel.bookmarkSelected(
                    restrict = BookmarkRestrict.Public,
                    tags = tags,
                )
            },
            onBookmarkPrivate = { tags ->
                viewModel.bookmarkSelected(
                    restrict = BookmarkRestrict.Private,
                    tags = tags,
                )
            },
            onAddBookmarkTags = viewModel::addTagsToSelectedBookmark,
            onToggleBookmarkTag = viewModel::toggleSelectedBookmarkTag,
            onDeleteBookmark = viewModel::deleteSelectedBookmark,
            onLoadBookmarkDetail = { id, force -> viewModel.loadSelectedBookmarkDetail(id, force) },
            onLoadBookmarkTags = { viewModel.loadMyBookmarkTags(refresh = false) },
            onLoadRelated = { viewModel.loadRelated(refresh = true) },
            onLoadMoreRelated = { viewModel.loadRelated(refresh = false) },
            onOpenPreview = viewModel::openPreview,
            onOpenFullScreen = viewModel::openFullScreenPreview,
            onCloseFullScreen = viewModel::closeFullScreenPreview,
            onTagClick = viewModel::searchTag,
            onDownload = viewModel::downloadSelectedIllust,
            onCommentInputChange = viewModel::updateCommentInput,
            onSendComment = viewModel::sendComment,
            onOpenAuthor = viewModel::openAuthor,
        )
    }
}

@Composable
private fun AuthorRoute(
    viewModel: PixivViewModel,
    stateHolder: androidx.compose.runtime.saveable.SaveableStateHolder,
) {
    val author by viewModel.authorState.collectAsStateWithLifecycle()

    stateHolder.SaveableStateProvider(
        key = "author-${author.author.userId ?: 0L}",
    ) {
        AuthorScreen(
            author = author.author,
            onBack = viewModel::goBack,
            onRefreshProfile = viewModel::loadAuthorProfile,
            onRefreshWorks = { viewModel.loadAuthorWorks(refresh = true) },
            onLoadMore = { viewModel.loadAuthorWorks(refresh = false) },
            onSelectTab = viewModel::selectAuthorTab,
            onFollowPublic = { viewModel.followAuthor(BookmarkRestrict.Public) },
            onFollowPrivate = { viewModel.followAuthor(BookmarkRestrict.Private) },
            onUnfollow = viewModel::unfollowAuthor,
            onOpenPreview = viewModel::openPreview,
        )
    }
}

@Composable
private fun NovelReaderRoute(viewModel: PixivViewModel) {
    val preview by viewModel.previewState.collectAsStateWithLifecycle()
    val novel by viewModel.novelState.collectAsStateWithLifecycle()

    NovelReaderScreen(
        illust = preview.selectedIllust,
        readerState = novel.novelReader,
        comments = preview.comments,
        onBack = viewModel::closeNovelReader,
        onReload = { preview.selectedIllust?.id?.let { viewModel.loadNovelReader(it) } },
        onDownload = viewModel::downloadSelectedNovel,
        onToggleBookmark = viewModel::toggleNovelBookmark,
        onOpenAuthor = viewModel::openAuthor,
        onTagClick = viewModel::searchTag,
        onCommentInputChange = viewModel::updateCommentInput,
        onSendComment = viewModel::sendComment,
    )
}

@Composable
private fun SeriesRoute(viewModel: PixivViewModel) {
    val novel by viewModel.novelState.collectAsStateWithLifecycle()

    SeriesScreen(
        state = novel.series,
        onBack = viewModel::goBack,
        onOpenPreview = viewModel::openPreview,
        onLoadMore = viewModel::loadMoreSeries,
        onRetry = { viewModel.loadSeries(refresh = true) },
    )
}

@Composable
private fun SettingsRoute(viewModel: PixivViewModel) {
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val home by viewModel.homeState.collectAsStateWithLifecycle()

    SettingsScreen(
        diagnostics = home.home.diagnostics,
        useHostIpRouting = settings.useHostIpRouting,
        dohEndpoint = settings.dohEndpoint,
        useRemoteImageProxy = settings.useRemoteImageProxy,
        imageProxyInput = settings.imageProxyInput,
        saveUgoiraZip = settings.saveUgoiraZip,
        previewQuality = settings.previewQuality,
        filteredTagsInput = settings.filteredTagsInput,
        historyLimit = settings.historyLimit,
        previewSwipeMode = settings.previewSwipeMode,
        relatedWorksLayout = settings.relatedWorksLayout,
        ugoiraSaveFormat = settings.ugoiraSaveFormat,
        themeMode = settings.themeMode,
        useMaterialYou = settings.useMaterialYou,
        themePalette = settings.themePalette,
        customPalette = settings.customPalette,
        predictiveBackEnabled = settings.predictiveBackEnabled,
        reducedMotionEnabled = settings.reducedMotionEnabled,
        contentPadding = PaddingValues(0.dp),
        onBack = viewModel::goBack,
        onRefreshDns = { viewModel.refreshDns(showMessage = true) },
        onDiagnostics = viewModel::runDiagnostics,
        onHostIpRoutingEnabledChange = viewModel::updateHostIpRoutingEnabled,
        onDohEndpointChange = viewModel::updateDohEndpoint,
        onPreviewSwipeModeChange = viewModel::updatePreviewSwipeMode,
        onRelatedWorksLayoutChange = viewModel::updateRelatedWorksLayout,
        onThemeModeChange = viewModel::updateThemeMode,
        onMaterialYouEnabledChange = viewModel::updateMaterialYouEnabled,
        onThemePaletteChange = viewModel::updateThemePalette,
        onCustomThemePaletteChange = viewModel::updateCustomThemePalette,
        onPredictiveBackEnabledChange = viewModel::updatePredictiveBackEnabled,
        onReducedMotionEnabledChange = viewModel::updateReducedMotionEnabled,
        onImageProxyEnabledChange = viewModel::updateImageProxyEnabled,
        onImageProxyInputChange = viewModel::updateImageProxyInput,
        onSaveImageProxy = viewModel::saveImageProxyOrigin,
        onResetImageProxy = viewModel::resetImageProxyOrigin,
        onSaveUgoiraZipChange = viewModel::updateSaveUgoiraZip,
        onPreviewQualityChange = viewModel::updatePreviewQuality,
        onFilteredTagsInputChange = viewModel::updateFilteredTagsInput,
        onSaveFilteredTags = viewModel::saveFilteredTags,
        onHistoryLimitChange = viewModel::updateHistoryLimit,
        onUgoiraSaveFormatChange = viewModel::updateUgoiraSaveFormat,
        onOpenWebPixiv = viewModel::openWebPixiv,
    )
}

@Composable
private fun PredictiveBackUnderlay(target: BackTargetPreview?) {
    val snapshot = when (target) {
        is BackTargetPreview.PreviewSnapshotTarget -> target.snapshot
        is BackTargetPreview.Screen -> target.preview
        else -> null
    }
    val author = (target as? BackTargetPreview.Screen)?.author
    val series = (target as? BackTargetPreview.Screen)?.series

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        when {
            snapshot?.illust != null -> {
                val illust = snapshot.illust
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = illust.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                GlideImage(
                    url = illust.previewUrl ?: illust.imageUrls.firstOrNull() ?: illust.thumbnailUrls.firstOrNull(),
                    crop = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlideImage(
                            url = illust.authorAvatarUrl,
                            crop = true,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(PuxivSurfaceShape),
                            requestSize = PuxivAvatarImageSize,
                        )
                        Text(
                            text = illust.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (illust.tags.isNotEmpty()) {
                        Text(
                            text = illust.tags.take(6).joinToString("  #") { it },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            author != null -> {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = author.userName.ifBlank { "画师主页" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlideImage(
                            url = author.userAvatarUrl,
                            crop = true,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(PuxivSurfaceShape),
                            requestSize = PuxivAvatarImageSize,
                        )
                        Text(
                            text = author.userName,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (author.userComment.isNotBlank()) {
                        Text(
                            text = author.userComment,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            series != null -> {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = series.title.ifBlank { "系列作品" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "共 ${series.items.size} 话",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            target is BackTargetPreview.Screen -> {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = target.screen.name,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
}
