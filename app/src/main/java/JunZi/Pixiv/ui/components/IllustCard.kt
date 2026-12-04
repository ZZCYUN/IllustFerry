package JunZi.Pixiv.ui

import JunZi.Pixiv.BookmarkFeed
import JunZi.Pixiv.DiscoverFeed
import JunZi.Pixiv.DiscoverState
import JunZi.Pixiv.FeedState
import JunZi.Pixiv.FollowUserFeed
import JunZi.Pixiv.HistoryItem
import JunZi.Pixiv.MyState
import JunZi.Pixiv.PreviewQuality
import JunZi.Pixiv.UserPreviewFeedState
import JunZi.Pixiv.data.model.BookmarkTag
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.ui.image.PuxivCardImageSize
import JunZi.Pixiv.ui.motion.puxivPressScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun HistoryIllustCard(
    entry: HistoryItem,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IllustCard(
            illust = entry.illust,
            onLongPress = onDelete,
            onClick = { onClick() },
        )
        Text(
            text = formatViewedAt(entry.viewedAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
internal fun EmptyStateCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.height(112.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun formatViewedAt(viewedAtMillis: Long): String {
    return runCatching {
        DateTimeFormatter.ofPattern("MM-dd HH:mm")
            .format(Instant.ofEpochMilli(viewedAtMillis).atZone(ZoneId.systemDefault()))
    }.getOrElse { viewedAtMillis.toString() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun IllustCard(
    illust: Illust,
    modifier: Modifier = Modifier,
    forceSquare: Boolean = false,
    clearSemantics: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    onClick: (Illust) -> Unit,
) {
    val cardModifier = if (clearSemantics) {
        modifier.clearAndSetSemantics {}
    } else {
        modifier
    }
    val interactiveModifier = cardModifier
        .puxivPressScale()
        .combinedClickable(
            onClick = { onClick(illust) },
            onLongClick = onLongPress,
        )
    val seriesOpener = LocalSeriesOpener.current
    ElevatedCard(
        modifier = interactiveModifier,
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box {
            GlideImage(
                url = illust.previewUrl,
                modifier = Modifier.fillMaxWidth(),
                aspectRatio = if (forceSquare) 1f else illust.aspectRatio,
                crop = true,
                requestSize = PuxivCardImageSize,
            )
            if (illust.type.equals("novel", ignoreCase = true) && illust.tags.isNotEmpty()) {
                NovelTagOverlay(
                    tags = illust.tags,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            } else if (illust.aiType == 2) {
                OverlayChip(
                    "AI",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OverlayChip(illust.typeLabel)
                    if (illust.pageCount > 1 && !illust.type.equals("novel", ignoreCase = true)) {
                        OverlayChip("${illust.pageCount}P")
                    }
                    if (illust.seriesId != null && seriesOpener != null && !illust.type.equals("novel", ignoreCase = true)) {
                        SeriesBadge(onClick = { seriesOpener(illust) })
                    }
                }
            }
        }
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = illust.title.ifBlank { "#${illust.id}" },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = illust.authorName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PagingFooter(
    isLoadingMore: Boolean,
    nextUrl: String?,
    hasItems: Boolean,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isLoadingMore -> CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 2.dp)
            nextUrl != null -> Button(onClick = onLoadMore) { Text("加载更多") }
            hasItems -> Text(
                text = "已经到底了",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

internal fun Illust.previewUrls(quality: PreviewQuality = PreviewQuality.Medium): List<String> {
    val local = imageUrls.ifEmpty { listOfNotNull(previewUrl) }
    if (local.isNotEmpty() && local.all { it.isLocalUri() }) return local
    if (quality == PreviewQuality.Original) return local
    val derived = local.map { it.withPreviewQuality(quality) }
    return if (derived.all { it != null }) {
        derived.mapNotNull { it }
    } else {
        if (thumbnailUrls.isNotEmpty() && thumbnailUrls.size == local.size) thumbnailUrls else local
    }
}

internal fun String.withPreviewQuality(quality: PreviewQuality): String? {
    if (quality == PreviewQuality.Original) return this
    val match = ORIGINAL_IMG_REGEX.find(this) ?: return null
    val (host, path, filename) = match.destructured
    val dot = filename.lastIndexOf('.')
    if (dot <= 0) return null
    val stem = filename.substring(0, dot)
    val variant = when (quality) {
        PreviewQuality.Large -> "/c/1200x1200_90_webp/img-master/img/$path/${stem}_master1200.jpg"
        PreviewQuality.Medium -> "/c/540x540_10_webp/img-master/img/$path/${stem}_master1200.jpg"
        PreviewQuality.Small -> "/c/250x250_80_a2/img-master/img/$path/${stem}_square1200.jpg"
        PreviewQuality.Original -> return this
    }
    return "$host$variant"
}

private val ORIGINAL_IMG_REGEX = Regex("""(https://i\.pximg\.net)/img-original/img/(.+)/([^/]+)$""")

private fun String.isLocalUri(): Boolean =
    startsWith("content://", ignoreCase = true) ||
        startsWith("file://", ignoreCase = true) ||
        startsWith("android.resource://", ignoreCase = true)

internal fun isLocalIllust(illust: Illust): Boolean {
    val urls = illust.imageUrls.ifEmpty { listOfNotNull(illust.previewUrl) }
    return urls.isNotEmpty() && urls.all { it.isLocalUri() }
}

internal fun MyState.bookmarkFeed(feed: BookmarkFeed): FeedState {
    return when (feed) {
        BookmarkFeed.Public -> bookmarks
        BookmarkFeed.Private -> privateBookmarks
    }
}

internal fun MyState.bookmarkNovelsFeed(feed: BookmarkFeed): FeedState {
    return when (feed) {
        BookmarkFeed.Public -> bookmarkNovels
        BookmarkFeed.Private -> privateBookmarkNovels
    }
}

internal fun MyState.bookmarkTags(feed: BookmarkFeed): List<BookmarkTag> {
    return when (feed) {
        BookmarkFeed.Public -> publicBookmarkTags
        BookmarkFeed.Private -> privateBookmarkTags
    }
}

internal fun MyState.followingFeed(feed: FollowUserFeed): UserPreviewFeedState {
    return when (feed) {
        FollowUserFeed.Public -> publicFollowing
        FollowUserFeed.Private -> privateFollowing
    }
}

internal fun DiscoverState.feed(feed: DiscoverFeed): FeedState {
    return when (feed) {
        DiscoverFeed.Public -> publicWorks
        DiscoverFeed.Private -> privateWorks
    }
}

internal fun MyState.bookmarkTags(): List<String> {
    return (publicBookmarkTags.map { it.name } + privateBookmarkTags.map { it.name })
        .distinctBy { it.lowercase() }
        .take(10)
}
