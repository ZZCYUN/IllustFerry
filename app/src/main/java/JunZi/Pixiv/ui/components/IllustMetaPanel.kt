package JunZi.Pixiv.ui

import JunZi.Pixiv.FeedState
import JunZi.Pixiv.SelectedBookmarkState
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.ui.image.PuxivAvatarImageSize
import JunZi.Pixiv.ui.motion.LocalPuxivMotionConfig
import JunZi.Pixiv.ui.motion.PuxivMotionTokens
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookmarkActionButton(
    isBookmarked: Boolean,
    enabled: Boolean,
    onPublicBookmark: () -> Unit,
    onPrivateBookmark: () -> Unit,
    onDeleteBookmark: () -> Unit,
) {
    val motionConfig = LocalPuxivMotionConfig.current
    val contentColor = if (isBookmarked) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    var targetScale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(isBookmarked) {
        if (!motionConfig.reducedMotionEnabled) {
            targetScale = if (isBookmarked) 1.24f else 0.9f
            kotlinx.coroutines.delay(95L)
            targetScale = 1f
        }
    }
    val heartScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (motionConfig.reducedMotionEnabled) {
            tween(0)
        } else {
            spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            )
        },
        label = "bookmark-heart-scale",
    )

    Box(
        modifier = Modifier
            .size(48.dp)
            .combinedClickable(
                enabled = enabled,
                onClick = {
                    if (isBookmarked) {
                        onDeleteBookmark()
                    } else {
                        onPublicBookmark()
                    }
                },
                onLongClick = if (isBookmarked) null else onPrivateBookmark,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isBookmarked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = if (isBookmarked) "取消收藏" else "收藏",
            tint = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            modifier = Modifier.graphicsLayer {
                scaleX = heartScale
                scaleY = heartScale
            },
        )
    }
}

@Composable
internal fun IllustMeta(
    illust: Illust,
    related: FeedState,
    bookmarkTags: List<String>,
    selectedBookmark: SelectedBookmarkState,
    hideDownload: Boolean = false,
    showRelated: Boolean = true,
    onBookmarkPublic: (List<String>) -> Unit,
    onBookmarkPrivate: (List<String>) -> Unit,
    onAddBookmarkTags: (List<String>) -> Unit,
    onToggleBookmarkTag: (String) -> Unit,
    onDeleteBookmark: () -> Unit,
    onDownload: () -> Unit,
    actionsEnabled: Boolean,
    onLoadRelated: () -> Unit,
    onOpenPreview: (Illust) -> Unit,
    onTagClick: (String) -> Unit,
    onOpenAuthor: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    var bookmarkTagInput by remember(illust.id) { mutableStateOf("") }
    val inputTag = bookmarkTagInput.normalizedBookmarkTagOrNull()
    val activeBookmarkTags = selectedBookmark.tags
    val selectedTags = listOfNotNull(inputTag)
        .mapNotNull { it.normalizedBookmarkTagOrNull() }
        .distinctBy { it.lowercase() }
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlideImage(
                    url = illust.authorAvatarUrl,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenAuthor(illust) },
                    crop = true,
                    requestSize = PuxivAvatarImageSize,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenAuthor(illust) },
                ) {
                    Text(
                        text = illust.title.ifBlank { "#${illust.id}" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(illust.authorName.ifBlank { "Unknown artist" })
                            illust.authorAccount.takeIf { it.isNotBlank() }?.let { append(" @").append(it) }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!hideDownload) {
                IconButton(
                    onClick = onDownload,
                    enabled = actionsEnabled,
                ) {
                    Icon(
                        Icons.Default.Download,
                        contentDescription = "下载",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            BookmarkActionButton(
                isBookmarked = illust.isBookmarked,
                enabled = actionsEnabled,
                onPublicBookmark = { onBookmarkPublic(selectedTags) },
                onPrivateBookmark = { onBookmarkPrivate(selectedTags) },
                onDeleteBookmark = onDeleteBookmark,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MetadataPill(illust.typeLabel)
            if (!illust.type.equals("novel", ignoreCase = true)) {
                MetadataPill("${illust.pageCount}P")
            }
            MetadataPill("${illust.totalBookmarks} 收藏")
            if (illust.totalView > 0) MetadataPill("${illust.totalView} 浏览")
            illust.createDate?.takeIf { it.isNotBlank() }?.take(10)?.let { MetadataPill(it) }
            if (illust.aiType != null && illust.aiType > 1) MetadataPill("AI")
        }
        val seriesId = illust.seriesId
        val seriesOpener = LocalSeriesOpener.current
        if (seriesId != null && seriesOpener != null && !illust.type.equals("novel", ignoreCase = true)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { seriesOpener(illust) },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "系列",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = illust.seriesTitle?.takeIf { it.isNotBlank() } ?: "#$seriesId",
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                        contentDescription = "查看系列",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (illust.tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                illust.tags.forEach { tag ->
                    AssistChip(onClick = { onTagClick(tag) }, label = { Text(tag) })
                }
            }
        }
        if (illust.isBookmarked && (actionsEnabled || bookmarkTags.isNotEmpty() || bookmarkTagInput.isNotBlank())) {
            BookmarkTagSelector(
                tags = bookmarkTags,
                selectedTags = activeBookmarkTags.toSet(),
                input = bookmarkTagInput,
                onInputChange = { bookmarkTagInput = it },
                isBusy = selectedBookmark.isLoading,
                onAddInputTag = {
                    val tag = bookmarkTagInput.normalizedBookmarkTagOrNull() ?: return@BookmarkTagSelector
                    onAddBookmarkTags(listOf(tag))
                    bookmarkTagInput = ""
                },
                onToggle = { tag ->
                    onToggleBookmarkTag(tag)
                },
            )
        }
        illust.caption
            .plainCaption()
            .takeIf { it.isNotBlank() }
            ?.let { caption ->
                Text(
                    text = caption,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        if (showRelated && (related.items.isNotEmpty() || related.isLoading || related.nextUrl != null)) {
            SectionHeader(
                title = "相关作品",
                count = related.items.size,
                isLoading = related.isLoading,
                onRefresh = onLoadRelated,
                actionLabel = if (related.nextUrl != null) "更多" else null,
                showRefresh = related.nextUrl != null || related.isLoading,
            )
            if (related.items.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(end = 2.dp),
                ) {
                    lazyRowItems(related.items.take(12), key = { "related-${it.id}" }) { item ->
                        FeaturedIllustCard(
                            illust = item,
                            onClick = { onOpenPreview(item) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BookmarkTagSelector(
    tags: List<String>,
    selectedTags: Set<String>,
    input: String,
    onInputChange: (String) -> Unit,
    isBusy: Boolean,
    onAddInputTag: () -> Unit,
    onToggle: (String) -> Unit,
) {
    val visibleTags = remember(tags, selectedTags) {
        (tags + selectedTags.filter { selected ->
            tags.none { it.equals(selected, ignoreCase = true) }
        }).distinctBy { it.lowercase() }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Default.LocalOffer,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "收藏标签",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isBusy) {
                    Spacer(Modifier.width(2.dp))
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    label = { Text("新标签") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAddInputTag() }),
                )
                IconButton(
                    onClick = onAddInputTag,
                    enabled = input.normalizedBookmarkTagOrNull() != null && !isBusy,
                    modifier = Modifier.size(56.dp),
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "添加收藏标签",
                        tint = if (input.normalizedBookmarkTagOrNull() != null && !isBusy) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                    )
                }
            }
            if (visibleTags.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(end = 2.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    lazyRowItems(visibleTags, key = { it.lowercase() }) { tag ->
                        val selected = selectedTags.any { it.equals(tag, ignoreCase = true) }
                        BookmarkSelectionChip(
                            tag = tag,
                            selected = selected,
                            enabled = !isBusy,
                            onClick = { onToggle(tag) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BookmarkSelectionChip(
    tag: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.height(32.dp),
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = "#$tag",
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

internal fun String.normalizedBookmarkTagOrNull(): String? {
    return trim()
        .trimStart('#')
        .replace(Regex("""\s+"""), " ")
        .take(40)
        .takeIf { it.isNotBlank() }
}
