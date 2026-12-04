package JunZi.Pixiv.ui

import JunZi.Pixiv.*
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.data.model.SearchSort
import JunZi.Pixiv.data.model.SearchTarget
import JunZi.Pixiv.data.model.TrendingTag
import JunZi.Pixiv.data.model.UserPreview
import JunZi.Pixiv.model.icon
import JunZi.Pixiv.model.label
import JunZi.Pixiv.ui.image.PuxivAvatarImageSize
import JunZi.Pixiv.ui.image.PuxivControlShape
import JunZi.Pixiv.ui.image.PuxivImageShape
import JunZi.Pixiv.ui.image.PuxivSurfaceShape
import JunZi.Pixiv.ui.image.PuxivTrendImageSize
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SearchScreen(
    keyword: String,
    isBusy: Boolean,
    searchKind: SearchKind,
    searchTarget: SearchTarget,
    searchSort: SearchSort,
    isTrendingLoading: Boolean,
    trendingTags: List<TrendingTag>,
    discover: DiscoverState,
    items: List<Illust>,
    searchUsers: List<UserPreview>,
    isSearchActive: Boolean,
    isLoadingMore: Boolean,
    nextUrl: String?,
    contentPadding: PaddingValues,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onLoadMore: () -> Unit,
    onSearchKindChange: (SearchKind) -> Unit,
    onSearchSortChange: (SearchSort) -> Unit,
    onSearchTargetChange: (SearchTarget) -> Unit,
    onTrendingTagClick: (TrendingTag) -> Unit,
    onReturnToDiscover: () -> Unit,
    onOpenPreview: (Illust) -> Unit,
    onOpenAuthor: (UserPreview) -> Unit,
    onRefreshDiscover: () -> Unit,
    onLoadMoreDiscover: (DiscoverFeed, Boolean) -> Unit,
) {
    val searchGridState = rememberLazyStaggeredGridState()
    val decorativeFeedSemantics = rememberDecorativeFeedSemantics()
    val resultGridState = rememberLazyStaggeredGridState()
    var selectedDiscoverFeed by remember { mutableStateOf(DiscoverFeed.Public) }

    val activeResultCount = if (searchKind == SearchKind.User) searchUsers.size else items.size
    LaunchedEffect(isSearchActive, nextUrl, isLoadingMore, isBusy, activeResultCount, searchKind) {
        if (!isSearchActive) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = resultGridState.layoutInfo
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            layoutInfo.totalItemsCount > 0 && lastVisibleIndex >= layoutInfo.totalItemsCount - 3
        }
            .distinctUntilChanged()
            .collect { shouldLoadMore ->
                if (shouldLoadMore && nextUrl != null && !isLoadingMore && !isBusy) {
                    onLoadMore()
                }
            }
    }

    Scaffold(
        modifier = Modifier.padding(contentPadding),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("发现")
                        Text(
                            text = if (isSearchActive) {
                                "$activeResultCount 搜索结果"
                            } else {
                                "关注作品"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        if (!isSearchActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .feedSemanticsBoundary(decorativeFeedSemantics),
            ) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(154.dp),
                    state = searchGridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                ) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        SearchControlPanel(
                            keyword = keyword,
                            isBusy = isBusy,
                            searchKind = searchKind,
                            searchTarget = searchTarget,
                            searchSort = searchSort,
                            isTrendingLoading = isTrendingLoading,
                            trendingTags = trendingTags,
                            onKeywordChange = onKeywordChange,
                            onSearch = onSearch,
                            onSearchKindChange = onSearchKindChange,
                            onSearchSortChange = onSearchSortChange,
                            onSearchTargetChange = onSearchTargetChange,
                            onTrendingTagClick = onTrendingTagClick,
                        )
                    }
                    discoverItems(
                        discover = discover,
                        selectedFeed = selectedDiscoverFeed,
                        onSelectFeed = { feed ->
                            selectedDiscoverFeed = feed
                            if (discover.feed(feed).items.isEmpty()) {
                                onLoadMoreDiscover(feed, true)
                            }
                        },
                        onRefresh = onRefreshDiscover,
                        onLoadMore = onLoadMoreDiscover,
                        onOpenPreview = onOpenPreview,
                        clearSemantics = decorativeFeedSemantics,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .feedSemanticsBoundary(decorativeFeedSemantics),
            ) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(154.dp),
                    state = resultGridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                ) {
                    item(span = StaggeredGridItemSpan.FullLine) {
                        SearchControlPanel(
                            keyword = keyword,
                            isBusy = isBusy,
                            searchKind = searchKind,
                            searchTarget = searchTarget,
                            searchSort = searchSort,
                            isTrendingLoading = isTrendingLoading,
                            trendingTags = trendingTags,
                            onKeywordChange = onKeywordChange,
                            onSearch = onSearch,
                            onSearchKindChange = onSearchKindChange,
                            onSearchSortChange = onSearchSortChange,
                            onSearchTargetChange = onSearchTargetChange,
                            onTrendingTagClick = onTrendingTagClick,
                        )
                    }
                    item(span = StaggeredGridItemSpan.FullLine) {
                        SearchResultHeader(
                            resultCount = activeResultCount,
                            isBusy = isBusy,
                            onBack = onReturnToDiscover,
                        )
                    }
                    if (activeResultCount == 0 && !isBusy) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            EmptySearch(Modifier.fillMaxWidth())
                        }
                    } else if (searchKind == SearchKind.User) {
                        items(
                            searchUsers,
                            key = { "user-${it.userId}" },
                            contentType = { "user-card" },
                        ) { user ->
                            FollowingUserCard(
                                user = user,
                                onClick = { onOpenAuthor(user) },
                            )
                        }
                        item(span = StaggeredGridItemSpan.FullLine) {
                            PagingFooter(
                                isLoadingMore = isLoadingMore,
                                nextUrl = nextUrl,
                                hasItems = searchUsers.isNotEmpty(),
                                onLoadMore = onLoadMore,
                            )
                        }
                    } else {
                        items(
                            items,
                            key = { it.id },
                            contentType = { "illust-card" },
                        ) { illust ->
                            IllustCard(
                                illust = illust,
                                clearSemantics = decorativeFeedSemantics,
                                onClick = onOpenPreview,
                            )
                        }
                        item(span = StaggeredGridItemSpan.FullLine) {
                            PagingFooter(
                                isLoadingMore = isLoadingMore,
                                nextUrl = nextUrl,
                                hasItems = items.isNotEmpty(),
                                onLoadMore = onLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchControlPanel(
    keyword: String,
    isBusy: Boolean,
    searchKind: SearchKind,
    searchTarget: SearchTarget,
    searchSort: SearchSort,
    isTrendingLoading: Boolean,
    trendingTags: List<TrendingTag>,
    onKeywordChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSearchKindChange: (SearchKind) -> Unit,
    onSearchSortChange: (SearchSort) -> Unit,
    onSearchTargetChange: (SearchTarget) -> Unit,
    onTrendingTagClick: (TrendingTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                PixivSearchField(
                    value = keyword,
                    onValueChange = onKeywordChange,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    placeholder = when (searchKind) {
                        SearchKind.Illust -> "搜索作品、标签、标题"
                        SearchKind.Novel -> "搜索小说、标签、标题"
                        SearchKind.User -> "搜索作者名或账号"
                    },
                    onSearch = onSearch,
                )
                IconButton(
                    onClick = onSearch,
                    enabled = !isBusy,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = "搜索",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SearchKind.entries.forEach { kind ->
                    FilterChip(
                        selected = searchKind == kind,
                        onClick = { onSearchKindChange(kind) },
                        label = { Text(kind.label) },
                    )
                }
            }

            if (searchKind != SearchKind.User) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SearchTarget.values().forEach { target ->
                        FilterChip(
                            selected = searchTarget == target,
                            onClick = { onSearchTargetChange(target) },
                            label = { Text(target.label) },
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SearchSort.entries.forEach { sort ->
                        FilterChip(
                            selected = searchSort == sort,
                            onClick = { onSearchSortChange(sort) },
                            label = { Text(sort.label) },
                        )
                    }
                }
            }

            if (isTrendingLoading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (trendingTags.isNotEmpty()) {
                TrendingTagRail(
                    tags = trendingTags,
                    onTrendingTagClick = onTrendingTagClick,
                )
            }
        }
    }
}

@Composable
internal fun TrendingTagRail(
    tags: List<TrendingTag>,
    onTrendingTagClick: (TrendingTag) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(end = 2.dp),
    ) {
        lazyRowItems(tags, key = { it.name }) { tag ->
            ElevatedCard(
                onClick = { onTrendingTagClick(tag) },
                modifier = Modifier.width(142.dp),
                shape = RoundedCornerShape(8.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp, pressedElevation = 2.dp),
            ) {
                Box {
                    GlideImage(
                        url = tag.previewUrl,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(96.dp),
                        crop = true,
                        requestSize = PuxivTrendImageSize,
                    )
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(),
                        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) {
                        Column(Modifier.padding(8.dp)) {
                            Text(
                                text = "#${tag.name}",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            tag.translatedName?.takeIf { it.isNotBlank() }?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchResultHeader(
    resultCount: Int,
    isBusy: Boolean,
    onBack: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("返回关注")
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (isBusy) "搜索中" else "$resultCount 个结果",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun DiscoverFollowPanel(
    discover: DiscoverState,
    selectedFeed: DiscoverFeed,
    onSelectFeed: (DiscoverFeed) -> Unit,
    onRefresh: () -> Unit,
) {
    val feed = discover.feed(selectedFeed)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SectionHeader(
                title = "关注作品",
                count = feed.items.size,
                countLabel = null,
                isLoading = feed.isLoading,
                onRefresh = onRefresh,
                showRefresh = true,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiscoverFeed.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedFeed == tab,
                        onClick = { onSelectFeed(tab) },
                        label = { Text(tab.label) },
                        leadingIcon = {
                            Icon(tab.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                    )
                }
            }
        }
    }
}

internal fun LazyStaggeredGridScope.discoverItems(
    discover: DiscoverState,
    selectedFeed: DiscoverFeed,
    onSelectFeed: (DiscoverFeed) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: (DiscoverFeed, Boolean) -> Unit,
    onOpenPreview: (Illust) -> Unit,
    clearSemantics: Boolean,
) {
    val feed = discover.feed(selectedFeed)
    item(span = StaggeredGridItemSpan.FullLine) {
        DiscoverFollowPanel(
            discover = discover,
            selectedFeed = selectedFeed,
            onSelectFeed = onSelectFeed,
            onRefresh = onRefresh,
        )
    }
    discoverFeedMessages(
        feed = feed,
        emptyText = if (selectedFeed == DiscoverFeed.Private) "还没有加载到悄悄关注作品" else "还没有加载到关注用户作品",
    )
    items(
        feed.items,
        key = { "discover-${selectedFeed.name}-${it.id}" },
        contentType = { "illust-card" },
    ) { illust ->
        IllustCard(
            illust = illust,
            clearSemantics = clearSemantics,
            onClick = onOpenPreview,
        )
    }
    item(span = StaggeredGridItemSpan.FullLine) {
        DiscoverPagingFooter(
            feed = feed,
            onLoadMore = { onLoadMore(selectedFeed, false) },
        )
    }
}

internal fun LazyStaggeredGridScope.discoverFeedMessages(
    feed: FeedState,
    emptyText: String,
) {
    if (feed.error != null) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            ) {
                Text(
                    text = feed.error,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    if (feed.items.isEmpty() && !feed.isLoading) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Text(
                text = emptyText,
                modifier = Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun DiscoverPagingFooter(
    feed: FeedState,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            feed.isLoading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            feed.nextUrl != null -> FilledTonalButton(onClick = onLoadMore) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("加载更多")
            }
            feed.items.isNotEmpty() -> Text(
                text = "已经到底了",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
internal fun EmptySearch(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                Icons.Default.Image,
                contentDescription = null,
                modifier = Modifier.size(44.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Text("输入关键词开始搜索", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun rememberDecorativeFeedSemantics(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        manager?.isEnabled == true && manager.isTouchExplorationEnabled == false
    }
}

internal fun Modifier.feedSemanticsBoundary(enabled: Boolean): Modifier {
    return if (enabled) clearAndSetSemantics {} else this
}
