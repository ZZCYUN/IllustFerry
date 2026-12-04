package JunZi.Pixiv.ui

import JunZi.Pixiv.AuthorState
import JunZi.Pixiv.AuthorWorkTab
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.ui.image.PuxivAvatarImageSize
import JunZi.Pixiv.ui.image.PuxivSurfaceShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuthorScreen(
    author: AuthorState,
    onBack: () -> Unit,
    onRefreshProfile: () -> Unit,
    onRefreshWorks: () -> Unit,
    onLoadMore: () -> Unit,
    onSelectTab: (AuthorWorkTab) -> Unit,
    onFollowPublic: () -> Unit,
    onFollowPrivate: () -> Unit,
    onUnfollow: () -> Unit,
    onOpenPreview: (Illust) -> Unit,
) {
    val gridState = rememberLazyStaggeredGridState()
    val feed = when (author.selectedTab) {
        AuthorWorkTab.Illust -> author.illusts
        AuthorWorkTab.Manga -> author.manga
        AuthorWorkTab.Novel -> author.novels
        AuthorWorkTab.Bookmarks -> author.bookmarks
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = author.userName.ifBlank { "作者" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        onRefreshProfile()
                        onRefreshWorks()
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Adaptive(154.dp),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalItemSpacing = 12.dp,
        ) {
            item(span = StaggeredGridItemSpan.FullLine) {
                AuthorHeader(
                    author = author,
                    onRefresh = onRefreshProfile,
                    onFollowPublic = onFollowPublic,
                    onFollowPrivate = onFollowPrivate,
                    onUnfollow = onUnfollow,
                )
            }
            item(span = StaggeredGridItemSpan.FullLine) {
                AuthorTabRow(
                    selected = author.selectedTab,
                    illustCount = author.totalIllusts,
                    mangaCount = author.totalManga,
                    novelCount = author.totalNovels,
                    bookmarkCount = author.totalBookmarks,
                    onSelect = onSelectTab,
                )
            }
            if (feed.error != null) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    ) {
                        Text(
                            text = feed.error,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (feed.items.isEmpty() && (author.isLoadingProfile || author.isLoadingWorks)) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (feed.items.isEmpty()) {
                item(span = StaggeredGridItemSpan.FullLine) {
                    EmptySearch(Modifier.fillMaxWidth())
                }
            } else {
                items(
                    feed.items,
                    key = { "author-${author.userId}-${it.id}" },
                    contentType = { "illust-card" },
                ) { illust ->
                    IllustCard(
                        illust = illust,
                        onClick = onOpenPreview,
                    )
                }
                item(span = StaggeredGridItemSpan.FullLine) {
                    PagingFooter(
                        isLoadingMore = author.isLoadingWorks && feed.items.isNotEmpty(),
                        nextUrl = feed.nextUrl,
                        hasItems = feed.items.isNotEmpty(),
                        onLoadMore = onLoadMore,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AuthorHeader(
    author: AuthorState,
    onRefresh: () -> Unit,
    onFollowPublic: () -> Unit,
    onFollowPrivate: () -> Unit,
    onUnfollow: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlideImage(
                    url = author.userAvatarUrl,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    crop = true,
                    requestSize = PuxivAvatarImageSize,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = author.userName.ifBlank { "Unknown artist" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    author.userAccount.takeIf { it.isNotBlank() }?.let {
                        Text(
                            text = "@$it",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "关注 ${author.followingCount} · 好友 ${author.myPixivCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MetadataPill("${author.totalIllusts} 插画")
                MetadataPill("${author.totalManga} 漫画")
                MetadataPill("${author.totalBookmarks} 收藏")
            }
            author.userComment.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (author.isFollowed) {
                    FilledTonalButton(onClick = onUnfollow, enabled = !author.isFollowBusy) {
                        Text("取消关注")
                    }
                } else {
                    FilledTonalButton(onClick = onFollowPublic, enabled = !author.isFollowBusy) {
                        Text("关注")
                    }
                    OutlinedButton(onClick = onFollowPrivate, enabled = !author.isFollowBusy) {
                        Text("悄悄关注")
                    }
                }
                OutlinedButton(onClick = onRefresh, enabled = !author.isLoadingProfile) {
                    Text("刷新")
                }
            }
        }
    }
}

@Composable
internal fun AuthorTabRow(
    selected: AuthorWorkTab,
    illustCount: Int,
    mangaCount: Int,
    novelCount: Int,
    bookmarkCount: Int,
    onSelect: (AuthorWorkTab) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selected == AuthorWorkTab.Illust,
                onClick = { onSelect(AuthorWorkTab.Illust) },
                label = { Text("插画 $illustCount") },
            )
            FilterChip(
                selected = selected == AuthorWorkTab.Manga,
                onClick = { onSelect(AuthorWorkTab.Manga) },
                label = { Text("漫画 $mangaCount") },
            )
            FilterChip(
                selected = selected == AuthorWorkTab.Novel,
                onClick = { onSelect(AuthorWorkTab.Novel) },
                label = { Text("小说 $novelCount") },
            )
            FilterChip(
                selected = selected == AuthorWorkTab.Bookmarks,
                onClick = { onSelect(AuthorWorkTab.Bookmarks) },
                label = { Text("收藏 $bookmarkCount") },
            )
        }
    }
}
