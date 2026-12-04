package JunZi.Pixiv.ui.image

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

internal val PuxivSurfaceShape = RoundedCornerShape(8.dp)
internal val PuxivControlShape = RoundedCornerShape(6.dp)
internal val PuxivImageShape = RoundedCornerShape(6.dp)

internal const val PuxivPreviewImageSize = 1600
internal const val PuxivCardImageSize = 520
internal const val PuxivAvatarImageSize = 96
internal const val PuxivTrendImageSize = 360
internal const val PuxivFullScreenMaxScale = 5f
internal const val PuxivZoomReleaseEpsilon = 0.01f
internal const val PuxivZoomedPageTurnThresholdDp = 72f
internal val PuxivFullScreenTopBarHeight = 64.dp
internal const val PixivOfficialWebUrl = "https://www.pixiv.net/"

internal object PuxivImageCache {
    internal val mainHandler = Handler(Looper.getMainLooper())

    fun key(url: String?, requestSize: Int?): String? {
        val imageUrl = url?.takeIf { it.isNotBlank() } ?: return null
        return "${requestSize ?: 0}|$imageUrl"
    }
}
