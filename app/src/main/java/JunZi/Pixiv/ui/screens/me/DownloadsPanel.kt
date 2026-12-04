package JunZi.Pixiv.ui.screens.me

import JunZi.Pixiv.DownloadItem
import JunZi.Pixiv.DownloadStatus
import JunZi.Pixiv.model.DownloadKind
import JunZi.Pixiv.model.label
import JunZi.Pixiv.ui.EmptyStateCard
import JunZi.Pixiv.ui.GlideImage
import JunZi.Pixiv.ui.image.PuxivCardImageSize
import JunZi.Pixiv.ui.localSavedUris
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun DownloadsPanel(
    downloads: List<DownloadItem>,
    onOpenPreview: (DownloadItem) -> Unit,
    onDelete: (DownloadItem) -> Unit,
) {
    var selectedKind by remember { mutableStateOf(DownloadKind.Illust) }
    val visibleDownloads = remember(downloads, selectedKind) {
        downloads.filter { item ->
            val isNovel = item.illust?.type.equals("novel", ignoreCase = true)
            when (selectedKind) {
                DownloadKind.Illust -> !isNovel
                DownloadKind.Novel -> isNovel
            }
        }
    }
    val novelCount = remember(downloads) { downloads.count { it.illust?.type.equals("novel", ignoreCase = true) } }
    val illustCount = downloads.size - novelCount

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text("下载内容", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "作品可本地预览，小说保存为文本文件",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val running = remember(downloads) {
                    downloads.count { it.status == DownloadStatus.Running || it.status == DownloadStatus.Queued }
                }
                if (running > 0) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(
                    selected = selectedKind == DownloadKind.Illust,
                    onClick = { selectedKind = DownloadKind.Illust },
                    label = { Text("作品 $illustCount") },
                )
                FilterChip(
                    selected = selectedKind == DownloadKind.Novel,
                    onClick = { selectedKind = DownloadKind.Novel },
                    label = { Text("小说 $novelCount") },
                )
            }
            if (visibleDownloads.isEmpty()) {
                EmptyStateCard(
                    if (selectedKind == DownloadKind.Novel) "还没有下载小说" else "还没有下载作品",
                    Modifier.fillMaxWidth(),
                )
            } else {
                // 使用带高度约束的 LazyColumn 虚拟化下载记录，即使下载数上千也不再阻塞主线程展开。
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(
                        items = visibleDownloads,
                        key = { it.key },
                        contentType = { "download-row" },
                    ) { item ->
                        DownloadRowCard(
                            item = item,
                            modifier = Modifier.animateItem(),
                            onOpenPreview = { onOpenPreview(item) },
                            onDelete = { onDelete(item) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadRowCard(
    item: DownloadItem,
    modifier: Modifier = Modifier,
    onOpenPreview: () -> Unit,
    onDelete: () -> Unit,
) {
    val isNovel = item.illust?.type.equals("novel", ignoreCase = true)
    val savedUris = remember(item) { item.localSavedUris() }
    val canOpen = !isNovel && item.status == DownloadStatus.Finished && savedUris.any { it.isNotBlank() }
    val previewUrl = savedUris.firstOrNull { it.isNotBlank() } ?: item.illust?.previewUrl

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (canOpen) onOpenPreview() },
                onLongClick = onDelete,
            ),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                if (!isNovel && !previewUrl.isNullOrBlank()) {
                    GlideImage(
                        url = previewUrl,
                        modifier = Modifier.matchParentSize(),
                        aspectRatio = 1f,
                        crop = true,
                        requestSize = PuxivCardImageSize,
                    )
                } else {
                    Icon(
                        imageVector = when (item.status) {
                            DownloadStatus.Finished -> if (isNovel) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.Save
                            DownloadStatus.Failed -> Icons.Default.Refresh
                            else -> Icons.Default.Download
                        },
                        contentDescription = null,
                        tint = when (item.status) {
                            DownloadStatus.Failed -> MaterialTheme.colorScheme.error
                            DownloadStatus.Finished -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ) {
                    Icon(
                        imageVector = when (item.status) {
                            DownloadStatus.Finished -> if (isNovel) Icons.AutoMirrored.Filled.MenuBook else Icons.Default.Save
                            DownloadStatus.Failed -> Icons.Default.Refresh
                            else -> Icons.Default.Download
                        },
                        contentDescription = null,
                        modifier = Modifier.padding(4.dp).size(14.dp),
                        tint = when (item.status) {
                            DownloadStatus.Failed -> MaterialTheme.colorScheme.error
                            DownloadStatus.Finished -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title.ifBlank { item.fileName },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val typeText = when {
                    isNovel -> "小说文本"
                    item.isUgoira -> "动图 ${item.fileName.substringAfterLast('.', "WEBP").uppercase()}"
                    item.pageCount > 1 -> "${item.pageCount} 张图片"
                    else -> "单张图片"
                }
                Text(
                    text = typeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (item.status != DownloadStatus.Finished) {
                    Text(
                        text = item.detail.ifBlank { item.status.label },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.status == DownloadStatus.Running) {
                    val progress = item.progress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                        )
                    }
                }
            }
            if (canOpen) {
                Icon(
                    Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                )
            } else {
                Text(
                    text = item.status.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.status == DownloadStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                )
            }
        }
    }
}
