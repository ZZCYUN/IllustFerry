package JunZi.Pixiv.ui

import JunZi.Pixiv.CommentState
import JunZi.Pixiv.NovelReaderState
import JunZi.Pixiv.SeriesState
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.data.model.NovelDetail
import JunZi.Pixiv.model.NovelBlock
import JunZi.Pixiv.ui.image.PuxivAvatarImageSize
import JunZi.Pixiv.ui.image.PuxivCardImageSize
import JunZi.Pixiv.ui.image.PuxivImageShape
import JunZi.Pixiv.ui.image.PuxivSurfaceShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NovelReaderScreen(
    illust: Illust?,
    readerState: NovelReaderState,
    comments: CommentState,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onDownload: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenAuthor: (Illust) -> Unit,
    onTagClick: (String) -> Unit,
    onCommentInputChange: (String) -> Unit,
    onSendComment: () -> Unit,
) {
    val detail = readerState.detail
    val title = detail?.title ?: illust?.title ?: "小说"
    val linkColor = MaterialTheme.colorScheme.primary
    val blocks = remember(readerState.text, readerState.uploadedImages, readerState.pixivImages, linkColor) {
        parseNovelBlocks(
            text = readerState.text,
            uploadedImages = readerState.uploadedImages,
            pixivImages = readerState.pixivImages,
            linkStyle = SpanStyle(color = linkColor),
        )
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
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
                    IconButton(onClick = onDownload, enabled = !readerState.isLoading) {
                        Icon(Icons.Default.Download, contentDescription = "下载小说")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                readerState.isLoading && readerState.text.isBlank() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                readerState.error != null && readerState.text.isBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = readerState.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onReload) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("重试")
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        item(key = "novel-cover") {
                            NovelCover(illust = illust, detail = detail)
                        }
                        item(key = "novel-meta") {
                            NovelMetaPanel(
                                illust = illust,
                                detail = detail,
                                readerState = readerState,
                                onOpenAuthor = onOpenAuthor,
                                onTagClick = onTagClick,
                                onToggleBookmark = onToggleBookmark,
                            )
                        }
                        item(key = "novel-text-header") {
                            Spacer(Modifier.height(4.dp))
                        }
                        itemsIndexed(
                            items = blocks,
                            key = { index, _ -> "b-$index" },
                        ) { _, block ->
                            NovelBlockRow(block)
                        }
                        item(key = "novel-comments") {
                            CommentsPanel(
                                comments = comments,
                                onInputChange = onCommentInputChange,
                                onSend = onSendComment,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item(key = "novel-footer") { Spacer(Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SeriesScreen(
    state: SeriesState,
    onBack: () -> Unit,
    onOpenPreview: (Illust) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
) {
    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(state.seriesId, state.items.size, state.nextUrl, state.isLoading) {
        if (state.items.isEmpty() || state.isLoading || state.nextUrl.isNullOrBlank()) return@LaunchedEffect
        snapshotFlow {
            val layout = gridState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow false
            last >= layout.totalItemsCount - 4
        }.distinctUntilChanged().collect { needsMore ->
            if (needsMore) onLoadMore()
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = state.title.ifBlank { "系列" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = buildString {
                            append("作品系列")
                            if (state.items.isNotEmpty()) {
                                append(" · ${state.items.size} 件")
                            }
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = onRetry, enabled = !state.isLoading) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when {
                state.items.isEmpty() && state.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.items.isEmpty() && state.error != null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Button(onClick = onRetry) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("重试")
                        }
                    }
                }
                state.items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "系列暂无作品",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Adaptive(150.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, top = 10.dp, end = 12.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalItemSpacing = 8.dp,
                    ) {
                        items(
                            state.items,
                            key = { "series-${state.seriesId}-${it.id}" },
                            contentType = { "illust-card" },
                        ) { illust ->
                            IllustCard(
                                illust = illust,
                                onClick = onOpenPreview,
                            )
                        }
                        item(span = StaggeredGridItemSpan.FullLine) {
                            PagingFooter(
                                isLoadingMore = state.isLoading && state.items.isNotEmpty(),
                                nextUrl = state.nextUrl,
                                hasItems = state.items.isNotEmpty(),
                                onLoadMore = onLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun parseNovelBlocks(
    text: String,
    uploadedImages: Map<String, String>,
    pixivImages: Map<String, String>,
    linkStyle: SpanStyle,
): List<NovelBlock> {
    if (text.isBlank()) return emptyList()
    val lines = text.replace("\r\n", "\n").split("\n")
    val chapterRegex = Regex("^\\[chapter:(.+)\\]$")
    val uploadedRegex = Regex("^\\[uploadedimage:(\\d+)\\]$")
    val pixivImageRegex = Regex("^\\[pixivimage:([0-9-]+)\\]$")
    val result = mutableListOf<NovelBlock>()
    for (raw in lines) {
        val line = raw.trim()
        if (line.isEmpty() || line.equals("[newpage]", ignoreCase = true)) {
            result += NovelBlock.Blank
            continue
        }
        val chapter = chapterRegex.matchEntire(line)
        if (chapter != null) {
            result += NovelBlock.Chapter(chapter.groupValues[1])
            continue
        }
        val uploaded = uploadedRegex.matchEntire(line)
        if (uploaded != null) {
            val id = uploaded.groupValues[1]
            result += NovelBlock.Image(uploadedImages[id], "uploadedimage:$id")
            continue
        }
        val pixiv = pixivImageRegex.matchEntire(line)
        if (pixiv != null) {
            val key = pixiv.groupValues[1]
            val url = pixivImages[key]
                ?: pixivImages["$key-1"]
                ?: pixivImages[key.substringBefore('-')]
            result += NovelBlock.Image(url, "pixivimage:$key")
            continue
        }
        result += NovelBlock.Paragraph(parseInlineNovel(line, linkStyle))
    }
    return result
}

internal fun parseInlineNovel(text: String, linkStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    val jumpuriRegex = Regex("^jumpuri:(.*?)>(.+)$")
    val rbRegex = Regex("^rb:(.*?)>(.+)$")
    val jumpRegex = Regex("^jump:(\\d+)$")
    var i = 0
    while (i < text.length) {
        val open = text.indexOf("[[", i)
        if (open < 0) {
            append(text.substring(i))
            break
        }
        if (open > i) append(text.substring(i, open))
        val close = text.indexOf("]]", open + 2)
        if (close < 0) {
            append(text.substring(open))
            break
        }
        val inner = text.substring(open + 2, close)
        val jumpuriMatch = jumpuriRegex.matchEntire(inner)
        val rbMatch = rbRegex.matchEntire(inner)
        val jumpMatch = jumpRegex.matchEntire(inner)
        when {
            jumpuriMatch != null -> {
                val display = jumpuriMatch.groupValues[1].ifBlank { jumpuriMatch.groupValues[2] }
                val url = jumpuriMatch.groupValues[2]
                withLink(LinkAnnotation.Url(url, TextLinkStyles(style = linkStyle))) {
                    append(display)
                }
            }
            rbMatch != null -> {
                append(rbMatch.groupValues[1])
                append("(")
                append(rbMatch.groupValues[2])
                append(")")
            }
            jumpMatch != null -> append("→ 第${jumpMatch.groupValues[1]}页")
            else -> append("[[$inner]]")
        }
        i = close + 2
    }
}

@Composable
internal fun NovelBlockRow(block: NovelBlock) {
    when (block) {
        is NovelBlock.Blank -> Spacer(Modifier.height(8.dp))
        is NovelBlock.Chapter -> Text(
            text = block.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        )
        is NovelBlock.Paragraph -> Text(
            text = block.text,
            style = MaterialTheme.typography.bodyLarge,
            lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.2f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
        )
        is NovelBlock.Image -> NovelInlineImage(url = block.url, rawTag = block.rawTag)
    }
}

@Composable
internal fun NovelInlineImage(url: String?, rawTag: String) {
    var aspect by remember(url) { mutableStateOf<Float?>(null) }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            GlideImage(
                url = url,
                modifier = Modifier.fillMaxWidth(),
                aspectRatio = aspect,
                crop = false,
                onDrawableSize = { width, height ->
                    if (width > 0 && height > 0) {
                        aspect = width.toFloat() / height.toFloat()
                    }
                },
            )
        } else {
            Text(
                text = "[$rawTag]",
                style = MaterialTheme.typography.bodySmall,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(16.dp),
            )
        }
    }
}

@Composable
internal fun NovelCover(illust: Illust?, detail: NovelDetail?) {
    val coverUrl = illust?.previewUrl ?: detail?.coverUrl
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (!coverUrl.isNullOrBlank()) {
            GlideImage(
                url = coverUrl,
                modifier = Modifier.fillMaxSize(),
                crop = true,
            )
        } else {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.MenuBook,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun NovelMetaPanel(
    illust: Illust?,
    detail: NovelDetail?,
    readerState: NovelReaderState,
    onOpenAuthor: (Illust) -> Unit,
    onTagClick: (String) -> Unit,
    onToggleBookmark: () -> Unit,
) {
    val tags = detail?.tags ?: illust?.tags ?: emptyList()
    val caption = (detail?.caption?.takeIf { it.isNotBlank() }
        ?: illust?.caption?.takeIf { it.isNotBlank() })
        ?.plainCaption()
    val totalView = detail?.totalView ?: illust?.totalView ?: 0
    val totalBookmarks = detail?.totalBookmarks ?: illust?.totalBookmarks ?: 0
    val textLength = detail?.textLength ?: 0
    val seriesTitle = detail?.seriesTitle?.takeIf { it.isNotBlank() }
        ?: illust?.seriesTitle?.takeIf { it.isNotBlank() }
    val isBookmarked = illust?.isBookmarked == true
    val canBookmark = illust != null && !readerState.isBookmarkBusy
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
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
                    url = illust?.authorAvatarUrl ?: detail?.authorAvatarUrl,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = illust != null) { illust?.let(onOpenAuthor) },
                    crop = true,
                    requestSize = PuxivAvatarImageSize,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = illust != null) { illust?.let(onOpenAuthor) },
                ) {
                    Text(
                        text = (detail?.title ?: illust?.title.orEmpty()).ifBlank { "#${illust?.id ?: 0}" },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val authorName = detail?.authorName ?: illust?.authorName.orEmpty()
                    val authorAccount = detail?.authorAccount ?: illust?.authorAccount.orEmpty()
                    Text(
                        text = buildString {
                            append(authorName.ifBlank { "Unknown author" })
                            authorAccount.takeIf { it.isNotBlank() }?.let { append(" @").append(it) }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            BookmarkActionButton(
                isBookmarked = isBookmarked,
                enabled = canBookmark,
                onPublicBookmark = onToggleBookmark,
                onPrivateBookmark = onToggleBookmark,
                onDeleteBookmark = onToggleBookmark,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MetadataPill("小说")
            if (textLength > 0) MetadataPill("${textLength} 字")
            if (totalBookmarks > 0) MetadataPill("${totalBookmarks} 收藏")
            if (totalView > 0) MetadataPill("${totalView} 浏览")
            detail?.createDate?.takeIf { it.isNotBlank() }?.take(10)?.let { MetadataPill(it) }
                ?: illust?.createDate?.takeIf { it.isNotBlank() }?.take(10)?.let { MetadataPill(it) }
            if (detail?.isOriginal == true) MetadataPill("原创")
            if (detail?.xRestrict != null && detail.xRestrict > 0) MetadataPill("R-18")
        }
        if (!seriesTitle.isNullOrBlank() && illust?.type?.equals("novel", ignoreCase = true) != true) {
            val seriesId = detail?.seriesId ?: illust?.seriesId
            val seriesOpener = LocalSeriesOpener.current
            val openSeries = if (seriesId != null && seriesId > 0L && seriesOpener != null && illust != null) {
                {
                    seriesOpener(
                        illust.copy(
                            seriesId = seriesId,
                            seriesTitle = seriesTitle,
                            type = "novel",
                        ),
                    )
                }
            } else {
                null
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .let {
                        if (openSeries != null) it.clickable(onClick = openSeries) else it
                    },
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
                            text = seriesTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (openSeries != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                            contentDescription = "查看系列",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tags.forEach { tag ->
                    AssistChip(onClick = { onTagClick(tag) }, label = { Text(tag) })
                }
            }
        }
        caption?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
