package JunZi.Pixiv.ui

import JunZi.Pixiv.DiagnosticsState
import JunZi.Pixiv.HistoryLimitOption
import JunZi.Pixiv.PreviewQuality
import JunZi.Pixiv.PreviewSwipeMode
import JunZi.Pixiv.PuxivCustomPalette
import JunZi.Pixiv.PuxivThemeMode
import JunZi.Pixiv.PuxivThemePalette
import JunZi.Pixiv.RelatedWorksLayout
import JunZi.Pixiv.UgoiraSaveFormat
import JunZi.Pixiv.data.network.DohEndpoints
import JunZi.Pixiv.model.OpenSourceLibraries
import JunZi.Pixiv.model.OpenSourceLibrary
import JunZi.Pixiv.model.UI_HEX_COLOR_PATTERN
import JunZi.Pixiv.model.label
import JunZi.Pixiv.ui.theme.puxivColorScheme
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    diagnostics: DiagnosticsState,
    useHostIpRouting: Boolean,
    dohEndpoint: String,
    useRemoteImageProxy: Boolean,
    imageProxyInput: String,
    saveUgoiraZip: Boolean,
    previewQuality: PreviewQuality,
    filteredTagsInput: String,
    historyLimit: Int,
    previewSwipeMode: PreviewSwipeMode,
    relatedWorksLayout: RelatedWorksLayout,
    ugoiraSaveFormat: UgoiraSaveFormat,
    themeMode: PuxivThemeMode,
    useMaterialYou: Boolean,
    themePalette: PuxivThemePalette,
    customPalette: PuxivCustomPalette,
    predictiveBackEnabled: Boolean,
    reducedMotionEnabled: Boolean,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onRefreshDns: () -> Unit,
    onDiagnostics: () -> Unit,
    onHostIpRoutingEnabledChange: (Boolean) -> Unit,
    onDohEndpointChange: (String) -> Unit,
    onPreviewSwipeModeChange: (PreviewSwipeMode) -> Unit,
    onRelatedWorksLayoutChange: (RelatedWorksLayout) -> Unit,
    onThemeModeChange: (PuxivThemeMode) -> Unit,
    onMaterialYouEnabledChange: (Boolean) -> Unit,
    onThemePaletteChange: (PuxivThemePalette) -> Unit,
    onCustomThemePaletteChange: (PuxivCustomPalette) -> Unit,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
    onReducedMotionEnabledChange: (Boolean) -> Unit,
    onImageProxyEnabledChange: (Boolean) -> Unit,
    onImageProxyInputChange: (String) -> Unit,
    onSaveImageProxy: () -> Unit,
    onResetImageProxy: () -> Unit,
    onSaveUgoiraZipChange: (Boolean) -> Unit,
    onPreviewQualityChange: (PreviewQuality) -> Unit,
    onFilteredTagsInputChange: (String) -> Unit,
    onSaveFilteredTags: () -> Unit,
    onHistoryLimitChange: (Int) -> Unit,
    onUgoiraSaveFormatChange: (UgoiraSaveFormat) -> Unit,
    onOpenWebPixiv: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.padding(contentPadding),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Column {
                        Text("设置")
                        Text(
                            text = "外观、返回预测、网络路由与预览方式",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "theme") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ThemeSettingsSection(
                        themeMode = themeMode,
                        useMaterialYou = useMaterialYou,
                        themePalette = themePalette,
                        customPalette = customPalette,
                        onThemeModeChange = onThemeModeChange,
                        onMaterialYouEnabledChange = onMaterialYouEnabledChange,
                        onThemePaletteChange = onThemePaletteChange,
                        onCustomThemePaletteChange = onCustomThemePaletteChange,
                    )
                }
            }

            item(key = "motion-predictive-back") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    NavigationAndMotionSection(
                        predictiveBackEnabled = predictiveBackEnabled,
                        reducedMotionEnabled = reducedMotionEnabled,
                        onPredictiveBackEnabledChange = onPredictiveBackEnabledChange,
                        onReducedMotionEnabledChange = onReducedMotionEnabledChange,
                    )
                }
            }

            item(key = "network-and-diagnostics") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "网络与诊断",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "启用 Host/IP 兼容路由",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (useHostIpRouting) {
                                        "使用内置 Host IP 与 DNS 映射改善 pixiv 直连"
                                    } else {
                                        "跟随系统网络，适合 VPN 或全局代理环境"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = useHostIpRouting,
                                onCheckedChange = onHostIpRoutingEnabledChange,
                            )
                        }
                    }
                    DohSettingsSection(
                        current = dohEndpoint,
                        onChanged = onDohEndpointChange,
                    )
                    if (useHostIpRouting) {
                        DiagnosticsPanel(
                            diagnostics = diagnostics,
                            onRefreshDns = onRefreshDns,
                            onDiagnostics = onDiagnostics,
                        )
                    }
                }
            }

            item(key = "image-loading-header") {
                Text(
                    text = "图片加载",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            item(key = "image-proxy") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "远端图片代理",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (useRemoteImageProxy) {
                                "使用代理获取图片，可能更快"
                            } else {
                                "使用官方链接进行获取图片"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = !useRemoteImageProxy,
                                onClick = { onImageProxyEnabledChange(false) },
                                label = { Text("关闭") },
                            )
                            FilterChip(
                                selected = useRemoteImageProxy,
                                onClick = { onImageProxyEnabledChange(true) },
                                label = { Text("开启") },
                            )
                        }
                        if (useRemoteImageProxy) {
                            OutlinedTextField(
                                value = imageProxyInput,
                                onValueChange = onImageProxyInputChange,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("图片代理地址") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Done,
                                ),
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = onSaveImageProxy,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("保存")
                                }
                                OutlinedButton(
                                    onClick = onResetImageProxy,
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("默认")
                                }
                            }
                        }
                    }
                }
            }

            item(key = "preview-quality") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "预览画质",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "非全屏模式按所选档位加载，点击全屏后加载原图。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PreviewQuality.entries.forEach { option ->
                                FilterChip(
                                    selected = previewQuality == option,
                                    onClick = { onPreviewQualityChange(option) },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "ugoira-format") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "动图保存格式",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "WebP 体积更小质量更好，GIF 兼容性更广。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = ugoiraSaveFormat == UgoiraSaveFormat.WEBP,
                                onClick = { onUgoiraSaveFormatChange(UgoiraSaveFormat.WEBP) },
                                label = { Text("WebP") },
                            )
                            FilterChip(
                                selected = ugoiraSaveFormat == UgoiraSaveFormat.GIF,
                                onClick = { onUgoiraSaveFormatChange(UgoiraSaveFormat.GIF) },
                                label = { Text("GIF") },
                            )
                        }
                    }
                }
            }

            item(key = "content-filter-header") {
                Text(
                    text = "内容过滤",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            item(key = "save-ugoira-zip") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "下载动图时保留 zip",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "默认只保留动图文件。开启后会额外把原始 zip 存到 Downloads/IllustFerry。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = saveUgoiraZip,
                            onCheckedChange = onSaveUgoiraZipChange,
                        )
                    }
                }
            }

            item(key = "filtered-tags") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "过滤标签",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "用半角逗号分隔，命中标签的作品会从列表里隐藏。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = filteredTagsInput,
                            onValueChange = onFilteredTagsInputChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("例：AI生成,R-18,苦手标签") },
                        )
                        FilledTonalButton(
                            onClick = onSaveFilteredTags,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("保存过滤标签")
                        }
                    }
                }
            }

            item(key = "storage-header") {
                Text(
                    text = "数据存储",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            item(key = "history-limit") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "历史记录上限",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "超过上限时自动删除最旧的浏览历史。下载记录不设上限，元数据永不丢弃。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HistoryLimitOption.entries.forEach { option ->
                                FilterChip(
                                    selected = historyLimit == option.value,
                                    onClick = { onHistoryLimitChange(option.value) },
                                    label = { Text(option.label) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "preview-header") {
                Text(
                    text = "作品预览",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            item(key = "preview-swipe-mode") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "多图作品浏览方向",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "影响作品详情页和全屏预览。漫画建议上下连续滚动，插画组图建议左右滑动。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = previewSwipeMode == PreviewSwipeMode.Vertical,
                                onClick = { onPreviewSwipeModeChange(PreviewSwipeMode.Vertical) },
                                label = { Text("上下连续滚动") },
                            )
                            FilterChip(
                                selected = previewSwipeMode == PreviewSwipeMode.Horizontal,
                                onClick = { onPreviewSwipeModeChange(PreviewSwipeMode.Horizontal) },
                                label = { Text("左右滑动") },
                            )
                        }
                    }
                }
            }

            item(key = "related-works-layout") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "相关作品样式",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "相关作品在预览页的排布方式",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = relatedWorksLayout == RelatedWorksLayout.Horizontal,
                                onClick = { onRelatedWorksLayoutChange(RelatedWorksLayout.Horizontal) },
                                label = { Text("横向") },
                            )
                            FilterChip(
                                selected = relatedWorksLayout == RelatedWorksLayout.Vertical,
                                onClick = { onRelatedWorksLayoutChange(RelatedWorksLayout.Vertical) },
                                label = { Text("竖向") },
                            )
                        }
                    }
                }
            }

            item(key = "experimental") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExperimentalFeaturesSection(onOpenWebPixiv = onOpenWebPixiv)
                }
            }

            item(key = "licenses") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OpenSourceLicenseSection()
                }
            }
        }
    }
}

@Composable
private fun NavigationAndMotionSection(
    predictiveBackEnabled: Boolean,
    reducedMotionEnabled: Boolean,
    onPredictiveBackEnabledChange: (Boolean) -> Unit,
    onReducedMotionEnabledChange: (Boolean) -> Unit,
) {
    Text(
        text = "导航与动效",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "返回预测 (Predictive Back)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (predictiveBackEnabled) {
                            "边缘返回手势会实时缩放并透出上一级页面，取消时弹性回弹"
                        } else {
                            "使用标准返回过渡，不响应手势跟手缩放预览"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = predictiveBackEnabled,
                    onCheckedChange = onPredictiveBackEnabledChange,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "减弱动效",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "缩短页面切换与微交互动画时长，适合偏好简洁响应或省电场景",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = reducedMotionEnabled,
                    onCheckedChange = onReducedMotionEnabledChange,
                )
            }
        }
    }
}

@Composable
private fun DohSettingsSection(
    current: String,
    onChanged: (String) -> Unit,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { showPicker = true },
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "DoH 解析服务器",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (current == DohEndpoints.AUTO) {
                    "自动（按列表顺序探测，成功的写入本地）"
                } else {
                    current.substringAfter("https://").trimEnd('/')
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "Cloudflare 前置域名的 IP 与 ECH 配置都从这里解析；解析失败自动跳过换下一个，" +
                    "ECH 配置按 DNS TTL 到期自动换新，握手被拒时会重取一次",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showPicker) {
        DohEndpointPickerDialog(
            current = current,
            onDismiss = { showPicker = false },
            onChanged = onChanged,
        )
    }
}

@Composable
private fun DohEndpointPickerDialog(
    current: String,
    onDismiss: () -> Unit,
    onChanged: (String) -> Unit,
) {
    var showCustomInput by rememberSaveable { mutableStateOf(false) }
    var customInput by rememberSaveable { mutableStateOf("") }
    var customError by rememberSaveable { mutableStateOf<String?>(null) }
    val customEndpoint = current.takeIf { url ->
        url != DohEndpoints.AUTO && DohEndpoints.sourceOf(url) == null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择 DoH 服务器") },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                DohEndpointOption(
                    title = "自动（推荐）",
                    subtitle = "按列表顺序依次尝试，成功的端点会被记住",
                    selected = current == DohEndpoints.AUTO,
                    onClick = {
                        onChanged(DohEndpoints.AUTO)
                        onDismiss()
                    },
                )
                DohEndpoints.ALL.forEach { endpoint ->
                    DohEndpointOption(
                        title = endpoint.url.substringAfter("https://").trimEnd('/'),
                        subtitle = endpoint.source,
                        selected = current == endpoint.url,
                        onClick = {
                            onChanged(endpoint.url)
                            onDismiss()
                        },
                    )
                }
                DohEndpointOption(
                    title = "自定义",
                    subtitle = customEndpoint ?: "手动输入一个 RFC 8484 DoH 端点",
                    selected = customEndpoint != null && current == customEndpoint,
                    onClick = {
                        customInput = customEndpoint.orEmpty()
                        customError = null
                        showCustomInput = true
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )

    if (showCustomInput) {
        AlertDialog(
            onDismissRequest = { showCustomInput = false },
            title = { Text("自定义 DoH 服务器") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = {
                            customInput = it
                            customError = null
                        },
                        singleLine = true,
                        label = { Text("https://example.com/dns-query") },
                        supportingText = { customError?.let { Text(it) } },
                        isError = customError != null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "需要支持 RFC 8484 wire format（application/dns-message）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = customInput.trim()
                        if (!DohEndpoints.isValidCustom(trimmed)) {
                            customError = "请输入以 https:// 开头的 DoH 端点"
                        } else {
                            onChanged(trimmed)
                            showCustomInput = false
                            onDismiss()
                        }
                    },
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showCustomInput = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun DohEndpointOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun ThemeSettingsSection(
    themeMode: PuxivThemeMode,
    useMaterialYou: Boolean,
    themePalette: PuxivThemePalette,
    customPalette: PuxivCustomPalette,
    onThemeModeChange: (PuxivThemeMode) -> Unit,
    onMaterialYouEnabledChange: (Boolean) -> Unit,
    onThemePaletteChange: (PuxivThemePalette) -> Unit,
    onCustomThemePaletteChange: (PuxivCustomPalette) -> Unit,
) {
    val materialYouAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val materialYouActive = useMaterialYou && materialYouAvailable
    var showCustomPaletteDialog by remember { mutableStateOf(false) }
    val previewDark = when (themeMode) {
        PuxivThemeMode.System -> isSystemInDarkTheme()
        PuxivThemeMode.Light -> false
        PuxivThemeMode.Dark -> true
    }
    val paletteScheme = themePalette.puxivColorScheme(previewDark, customPalette)

    if (showCustomPaletteDialog) {
        CustomPaletteDialog(
            customPalette = customPalette,
            previewDark = previewDark,
            onDismiss = { showCustomPaletteDialog = false },
            onSave = { palette ->
                onCustomThemePaletteChange(palette)
                showCustomPaletteDialog = false
            },
        )
    }

    Text(
        text = "外观",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Material You 动态取色",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (materialYouAvailable) "跟随系统壁纸生成应用色彩。" else "Android 12 及以上可用。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = materialYouActive,
                    onCheckedChange = { if (materialYouAvailable) onMaterialYouEnabledChange(it) },
                    enabled = materialYouAvailable,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "亮色 / 暗色",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PuxivThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            if (!materialYouActive) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "调色板",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    PuxivThemePalette.entries.chunked(2).forEach { rowPalettes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowPalettes.forEach { palette ->
                                ThemePaletteChip(
                                    palette = palette,
                                    selected = themePalette == palette,
                                    previewDark = previewDark,
                                    customPalette = customPalette,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(64.dp),
                                    onClick = {
                                        if (palette == PuxivThemePalette.Custom) {
                                            showCustomPaletteDialog = true
                                        } else {
                                            onThemePaletteChange(palette)
                                        }
                                    },
                                )
                            }
                            if (rowPalettes.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    PaletteDetailPreview(colorScheme = paletteScheme)
                }
            }
        }
    }
}

@Composable
internal fun ThemePaletteChip(
    palette: PuxivThemePalette,
    selected: Boolean,
    previewDark: Boolean,
    customPalette: PuxivCustomPalette,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colorScheme = palette.puxivColorScheme(previewDark, customPalette)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaletteMiniSwatches(colorScheme = colorScheme)
            Text(
                text = palette.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PaletteMiniSwatches(colorScheme: ColorScheme) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(
            colorScheme.primary,
            colorScheme.secondary,
            colorScheme.tertiary,
        ).forEach { color ->
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color),
            )
        }
    }
}

@Composable
internal fun CustomPaletteDialog(
    customPalette: PuxivCustomPalette,
    previewDark: Boolean,
    onDismiss: () -> Unit,
    onSave: (PuxivCustomPalette) -> Unit,
) {
    var primaryHex by remember(customPalette) { mutableStateOf(customPalette.primaryHex) }
    var secondaryHex by remember(customPalette) { mutableStateOf(customPalette.secondaryHex) }
    var tertiaryHex by remember(customPalette) { mutableStateOf(customPalette.tertiaryHex) }
    var backgroundHex by remember(customPalette) { mutableStateOf(customPalette.backgroundHex) }
    var surfaceHex by remember(customPalette) { mutableStateOf(customPalette.surfaceHex) }
    val candidate = PuxivCustomPalette(
        primaryHex = primaryHex.normalizedHexOrEmpty(),
        secondaryHex = secondaryHex.normalizedHexOrEmpty(),
        tertiaryHex = tertiaryHex.normalizedHexOrEmpty(),
        backgroundHex = backgroundHex.normalizedHexOrEmpty(),
        surfaceHex = surfaceHex.normalizedHexOrEmpty(),
    )
    val isValid = listOf(
        primaryHex,
        secondaryHex,
        tertiaryHex,
        backgroundHex,
        surfaceHex,
    ).all { it.normalizedHexOrNull() != null }
    val previewScheme = PuxivThemePalette.Custom.puxivColorScheme(previewDark, candidate)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义调色板") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CustomPaletteField("主色", primaryHex, { primaryHex = it })
                CustomPaletteField("辅色", secondaryHex, { secondaryHex = it })
                CustomPaletteField("强调色", tertiaryHex, { tertiaryHex = it })
                CustomPaletteField("背景", backgroundHex, { backgroundHex = it })
                CustomPaletteField("表面", surfaceHex, { surfaceHex = it })
                if (!isValid) {
                    Text(
                        text = "请输入 #RRGGBB 格式的颜色。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                PaletteDetailPreview(colorScheme = previewScheme)
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = { onSave(candidate) },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
internal fun CustomPaletteField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val color = value.toColorOrNull()
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(color ?: MaterialTheme.colorScheme.errorContainer),
        )
        OutlinedTextField(
            value = value,
            onValueChange = { onValueChange(it.take(7)) },
            modifier = Modifier.weight(1f),
            label = { Text(label) },
            singleLine = true,
            isError = value.normalizedHexOrNull() == null,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Next,
            ),
        )
    }
}

@Composable
internal fun PaletteDetailPreview(
    colorScheme: ColorScheme,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaletteDetailToken("主色", colorScheme.primary)
            PaletteDetailToken("辅色", colorScheme.secondary)
            PaletteDetailToken("强调", colorScheme.tertiary)
            PaletteDetailToken("容器", colorScheme.primaryContainer)
            PaletteDetailToken("背景", colorScheme.background)
            PaletteDetailToken("表面", colorScheme.surfaceVariant)
        }
    }
}

@Composable
internal fun PaletteDetailToken(
    label: String,
    color: Color,
) {
    Row(
        modifier = Modifier.widthIn(min = 116.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(color),
        )
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = color.toHexString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun Color.toHexString(): String {
    val rgb = toArgb() and 0x00FFFFFF
    return "#${rgb.toString(16).padStart(6, '0').uppercase()}"
}

internal fun String.normalizedHexOrEmpty(): String {
    return normalizedHexOrNull().orEmpty()
}

internal fun String.normalizedHexOrNull(): String? {
    val raw = trim()
    val withHash = if (raw.startsWith("#")) raw else "#$raw"
    return if (UI_HEX_COLOR_PATTERN.matches(withHash)) withHash.uppercase() else null
}

internal fun String.toColorOrNull(): Color? {
    val hex = normalizedHexOrNull()?.removePrefix("#") ?: return null
    return Color(0xFF000000 or hex.toLong(16))
}

@Composable
internal fun ExperimentalFeaturesSection(
    onOpenWebPixiv: () -> Unit,
) {
    Text(
        text = "实验功能",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onOpenWebPixiv),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Web Pixiv",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "使用登录页的内置代理 WebView 模式访问 Pixiv 官网",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.NavigateNext,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun OpenSourceLicenseSection() {
    val context = LocalContext.current
    Text(
        text = "开源许可",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
    )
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
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "IllustFerry",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "GPL-3.0-only 开源协议",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OpenSourceLibraries.forEach { library ->
                OpenSourceLicenseRow(
                    library = library,
                    onOpen = { openExternalUrl(context, it) },
                )
            }
        }
    }
}

@Composable
internal fun OpenSourceLicenseRow(
    library: OpenSourceLibrary,
    onOpen: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onOpen(library.licenseUrl) }
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Default.Link,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.secondary,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = library.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = library.license,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    }
}
