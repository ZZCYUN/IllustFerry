package JunZi.Pixiv.ui

import JunZi.Pixiv.DownloadItem
import JunZi.Pixiv.data.UgoiraStage
import JunZi.Pixiv.data.model.Illust
import JunZi.Pixiv.ui.image.PuxivImageCache
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.webkit.CookieManager
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.load.resource.gif.GifDrawable
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.RequestOptions
import com.bumptech.glide.request.target.CustomTarget
import com.bumptech.glide.request.target.Target
import com.bumptech.glide.request.transition.Transition

@Composable
internal fun GlideImage(
    url: String?,
    modifier: Modifier = Modifier,
    aspectRatio: Float? = null,
    crop: Boolean = true,
    showLoadingBar: Boolean = false,
    requestSize: Int? = null,
    onDrawableSize: ((Int, Int) -> Unit)? = null,
    animate: Boolean = true,
) {
    val background = MaterialTheme.colorScheme.surfaceVariant
    val imageModifier = if (aspectRatio != null) modifier.aspectRatio(aspectRatio) else modifier
    val imageUrl = url?.takeIf { it.isNotBlank() }
    if (imageUrl != null && imageUrl.shouldUseDrawableGlide()) {
        AnimatedGlideImage(
            url = imageUrl,
            modifier = imageModifier,
            crop = crop,
            showLoadingBar = showLoadingBar,
            requestSize = requestSize,
            onDrawableSize = onDrawableSize,
            animate = animate,
        )
        return
    }
    val cacheKey = remember(imageUrl, requestSize) { PuxivImageCache.key(imageUrl, requestSize) }
    var bitmap by remember(cacheKey) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(cacheKey) { mutableStateOf(cacheKey != null) }
    val context = LocalContext.current
    val currentOnDrawableSize by rememberUpdatedState(onDrawableSize)

    DisposableEffect(context, cacheKey) {
        val key = cacheKey
        if (key == null || imageUrl == null) {
            bitmap = null
            isLoading = false
            onDispose {}
        } else {
            isLoading = true
            var isDisposed = false
            val requestManager = Glide.with(context.applicationContext)
            val target = object : CustomTarget<Bitmap>() {
                override fun onResourceReady(
                    resource: Bitmap,
                    transition: Transition<in Bitmap>?,
                ) {
                    if (isDisposed || resource.isRecycled) {
                        isLoading = false
                        return
                    }
                    bitmap = resource
                    isLoading = false
                    currentOnDrawableSize?.invoke(
                        resource.width.coerceAtLeast(1),
                        resource.height.coerceAtLeast(1),
                    )
                }

                override fun onLoadFailed(errorDrawable: Drawable?) {
                    if (!isDisposed) {
                        isLoading = false
                    }
                }

                override fun onLoadCleared(placeholder: Drawable?) {
                    bitmap = null
                }
            }
            val options = if (requestSize != null) {
                RequestOptions().override(requestSize)
            } else {
                RequestOptions()
            }
            requestManager
                .asBitmap()
                .load(imageUrl.glideModel())
                .apply(options)
                .into(target)
            onDispose {
                isDisposed = true
                bitmap = null
                PuxivImageCache.mainHandler.post {
                    requestManager.clear(target)
                }
            }
        }
    }

    Box(
        modifier = imageModifier
            .background(background)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        bitmap?.takeUnless { it.isRecycled }?.let { loaded ->
            val imageBitmap = remember(loaded) { loaded.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
            )
        }
        if (showLoadingBar && isLoading) {
            PreviewLoadingStrip(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun AnimatedGlideImage(
    url: String?,
    modifier: Modifier = Modifier,
    crop: Boolean = true,
    showLoadingBar: Boolean = false,
    requestSize: Int? = null,
    onDrawableSize: ((Int, Int) -> Unit)? = null,
    animate: Boolean = true,
) {
    val background = MaterialTheme.colorScheme.surfaceVariant
    val backgroundColor = background.toArgb()
    val imageUrl = url?.takeIf { it.isNotBlank() }
    var isLoading by remember(imageUrl, requestSize) { mutableStateOf(imageUrl != null) }
    val currentOnDrawableSize by rememberUpdatedState(onDrawableSize)

    Box(
        modifier = modifier
            .background(background)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { context ->
                ImageView(context).apply {
                    setBackgroundColor(backgroundColor)
                    scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = false
                }
            },
            update = { view ->
                view.setBackgroundColor(backgroundColor)
                view.scaleType = if (crop) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                val loadKey = "${imageUrl.orEmpty()}|${requestSize ?: 0}|$crop|$animate"
                if (view.tag == loadKey) return@AndroidView
                view.tag = loadKey
                if (imageUrl == null) {
                    Glide.with(view).clear(view)
                    view.setImageDrawable(null)
                    isLoading = false
                    return@AndroidView
                }
                isLoading = true
                val isGif = imageUrl.isGifLike(view.context)
                val baseOptions = RequestOptions().let { options ->
                    if (requestSize != null && !imageUrl.isLocalUriGif(view.context)) {
                        options.override(requestSize)
                    } else {
                        options
                    }
                }
                if (isGif && !animate) {
                    Glide.with(view)
                        .asBitmap()
                        .load(imageUrl.glideModel())
                        .apply(baseOptions)
                        .listener(object : RequestListener<Bitmap> {
                            override fun onLoadFailed(
                                e: GlideException?,
                                model: Any?,
                                target: Target<Bitmap>?,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                return false
                            }

                            override fun onResourceReady(
                                resource: Bitmap,
                                model: Any?,
                                target: Target<Bitmap>?,
                                dataSource: DataSource,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                currentOnDrawableSize?.invoke(
                                    resource.width.coerceAtLeast(1),
                                    resource.height.coerceAtLeast(1),
                                )
                                return false
                            }
                        })
                        .into(view)
                } else if (isGif) {
                    Glide.with(view)
                        .asGif()
                        .load(imageUrl.glideModel())
                        .apply(baseOptions)
                        .listener(object : RequestListener<GifDrawable> {
                            override fun onLoadFailed(
                                e: GlideException?,
                                model: Any?,
                                target: Target<GifDrawable>?,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                return false
                            }

                            override fun onResourceReady(
                                resource: GifDrawable,
                                model: Any?,
                                target: Target<GifDrawable>?,
                                dataSource: DataSource,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                currentOnDrawableSize?.invoke(
                                    resource.intrinsicWidth.coerceAtLeast(1),
                                    resource.intrinsicHeight.coerceAtLeast(1),
                                )
                                return false
                            }
                        })
                        .into(view)
                } else {
                    Glide.with(view)
                        .load(imageUrl.glideModel())
                        .apply(baseOptions)
                        .listener(object : RequestListener<Drawable> {
                            override fun onLoadFailed(
                                e: GlideException?,
                                model: Any?,
                                target: Target<Drawable>?,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                return false
                            }

                            override fun onResourceReady(
                                resource: Drawable,
                                model: Any?,
                                target: Target<Drawable>?,
                                dataSource: DataSource,
                                isFirstResource: Boolean,
                            ): Boolean {
                                isLoading = false
                                currentOnDrawableSize?.invoke(
                                    resource.intrinsicWidth.coerceAtLeast(1),
                                    resource.intrinsicHeight.coerceAtLeast(1),
                                )
                                return false
                            }
                        })
                        .into(view)
                }
            },
        )
        if (showLoadingBar && isLoading) {
            PreviewLoadingStrip(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
            )
        }
    }
}

internal fun String.glideModel(): Any {
    return when {
        startsWith("content://", ignoreCase = true) ||
            startsWith("file://", ignoreCase = true) ||
            startsWith("android.resource://", ignoreCase = true) -> toUri()
        contains("embed.pixiv.net") -> GlideUrl(
            this,
            LazyHeaders.Builder()
                .addHeader("Cookie", CookieManager.getInstance().getCookie("https://www.pixiv.net").orEmpty())
                .addHeader("Referer", "https://www.pixiv.net/collection")
                .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36")
                .build(),
        )
        else -> GlideUrl(this)
    }
}

internal fun String.shouldUseDrawableGlide(): Boolean {
    val lower = substringBefore('?').substringBefore('#').lowercase()
    return startsWith("content://", ignoreCase = true) ||
        startsWith("file://", ignoreCase = true) ||
        lower.endsWith(".gif") ||
        lower.endsWith(".webp")
}

internal fun String.isGifLike(): Boolean {
    return substringBefore('?')
        .substringBefore('#')
        .lowercase()
        .endsWith(".gif")
}

internal fun String.isGifLike(context: Context): Boolean {
    if (isGifLike()) return true
    if (!startsWith("content://", ignoreCase = true)) return false
    return runCatching {
        context.contentResolver.getType(toUri()).equals("image/gif", ignoreCase = true)
    }.getOrDefault(false)
}

internal fun String.isLocalUriGif(context: Context): Boolean {
    return (
        startsWith("content://", ignoreCase = true) ||
            startsWith("file://", ignoreCase = true)
        ) && isGifLike(context)
}

internal fun DownloadItem.localSavedUris(): List<String> {
    return savedUris.orEmpty()
        .mapNotNull(::nonBlankStringOrNull)
        .ifEmpty { listOfNotNull(savedUri?.takeIf { it.isNotBlank() }) }
}

internal fun nonBlankStringOrNull(value: String?): String? {
    return value?.takeIf { it.isNotBlank() }
}

internal fun String.downloadMimeType(): String {
    return when (substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "zip" -> "application/zip"
        else -> "image/jpeg"
    }
}

internal val Illust.typeLabel: String
    get() = when (type.lowercase()) {
        "ugoira" -> "动画"
        "manga" -> "漫画"
        "novel" -> "小说"
        else -> "插画"
    }

@Composable
internal fun UgoiraLoadingProgress(
    loaded: Int,
    total: Int,
    stage: UgoiraStage? = null,
    stageProgress: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.widthIn(min = 160.dp, max = 240.dp),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val progress = when (stage) {
                UgoiraStage.Download -> stageProgress
                UgoiraStage.Encode ->
                    if (total > 0) loaded.toFloat() / total.toFloat() else stageProgress
                null -> if (total > 0) loaded.toFloat() / total.toFloat() else 0f
            }
            CircularProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                strokeWidth = 3.dp,
            )
            val label = when (stage) {
                UgoiraStage.Download -> "下载动图"
                UgoiraStage.Encode -> "解析动图"
                null -> "加载动画"
            }
            Text(
                text = when {
                    stage == UgoiraStage.Encode && total > 0 -> "$label $loaded / $total"
                    progress > 0f -> "$label ${(progress * 100).toInt()}%"
                    else -> label
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal fun String.plainCaption(): String {
    return replace(Regex("<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()
}

internal fun Uri.extractPixivCode(): String? {
    val isPixivCallback = scheme == "pixiv" ||
        scheme == "pixiv-inner" ||
        (host == "app-api.pixiv.net" && path == "/web/v1/users/auth/pixiv/callback")
    if (!isPixivCallback) return null
    getQueryParameter("code")?.let { return it }
    val fragmentValue = fragment ?: return null
    return runCatching {
        "https://puxiv.local?$fragmentValue".toUri().getQueryParameter("code")
    }.getOrNull()
}
