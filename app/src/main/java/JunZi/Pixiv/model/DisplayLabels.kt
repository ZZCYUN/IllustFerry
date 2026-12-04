package JunZi.Pixiv.model

import JunZi.Pixiv.BookmarkFeed
import JunZi.Pixiv.DiscoverFeed
import JunZi.Pixiv.DownloadStatus
import JunZi.Pixiv.FollowUserFeed
import JunZi.Pixiv.PuxivThemeMode
import JunZi.Pixiv.PuxivThemePalette
import JunZi.Pixiv.SearchKind
import JunZi.Pixiv.data.model.RankingMode
import JunZi.Pixiv.data.model.SearchSort
import JunZi.Pixiv.data.model.SearchTarget
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString

internal enum class MyTab(val label: String) {
    Works("作品"),
    Bookmarks("收藏"),
    History("历史"),
    Following("关注"),
    Downloads("下载"),
    Upload("投稿"),
}

internal enum class DownloadKind {
    Illust,
    Novel,
}

internal val UI_HEX_COLOR_PATTERN = Regex("""#[0-9A-Fa-f]{6}""")

internal data class OpenSourceLibrary(
    val name: String,
    val license: String,
    val licenseUrl: String,
)

internal val OpenSourceLibraries = listOf(
    OpenSourceLibrary(
        name = "Kotlin",
        license = "Apache License 2.0",
        licenseUrl = "https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt",
    ),
    OpenSourceLibrary(
        name = "AndroidX Activity / Core / Lifecycle / WebKit",
        license = "Apache License 2.0",
        licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
    ),
    OpenSourceLibrary(
        name = "Jetpack Compose / Material 3 / Material Icons",
        license = "Apache License 2.0",
        licenseUrl = "https://www.apache.org/licenses/LICENSE-2.0",
    ),
    OpenSourceLibrary(
        name = "Kotlinx Coroutines",
        license = "Apache License 2.0",
        licenseUrl = "https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt",
    ),
    OpenSourceLibrary(
        name = "OkHttp",
        license = "Apache License 2.0",
        licenseUrl = "https://github.com/square/okhttp/blob/master/LICENSE.txt",
    ),
    OpenSourceLibrary(
        name = "Gson",
        license = "Apache License 2.0",
        licenseUrl = "https://github.com/google/gson/blob/main/LICENSE",
    ),
    OpenSourceLibrary(
        name = "Jsoup",
        license = "MIT License",
        licenseUrl = "https://jsoup.org/license",
    ),
    OpenSourceLibrary(
        name = "Glide / Glide OkHttp / Glide GIF Encoder",
        license = "Simplified BSD License / Apache License 2.0",
        licenseUrl = "https://github.com/bumptech/glide/blob/master/LICENSE",
    ),
    OpenSourceLibrary(
        name = "webp-android",
        license = "MIT License",
        licenseUrl = "https://github.com/UdaraWanasinghe/webp-android/blob/main/LICENSE",
    ),
    OpenSourceLibrary(
        name = "Bouncy Castle bcprov / bcpkix",
        license = "Bouncy Castle Licence",
        licenseUrl = "https://www.bouncycastle.org/licence.html",
    ),
)

internal sealed interface NovelBlock {
    data class Paragraph(val text: AnnotatedString) : NovelBlock
    data class Image(val url: String?, val rawTag: String) : NovelBlock
    data class Chapter(val title: String) : NovelBlock
    data object Blank : NovelBlock
}

internal val PuxivThemeMode.label: String
    get() = when (this) {
        PuxivThemeMode.System -> "跟随系统"
        PuxivThemeMode.Light -> "亮色"
        PuxivThemeMode.Dark -> "暗色"
    }

internal val PuxivThemePalette.label: String
    get() = when (this) {
        PuxivThemePalette.Puxiv -> "Puxiv 蓝"
        PuxivThemePalette.Sakura -> "樱花"
        PuxivThemePalette.Mint -> "薄荷"
        PuxivThemePalette.Violet -> "紫罗兰"
        PuxivThemePalette.Amber -> "琥珀"
        PuxivThemePalette.Slate -> "青石"
        PuxivThemePalette.Custom -> "自定义"
    }

internal val BookmarkFeed.label: String
    get() = when (this) {
        BookmarkFeed.Public -> "收藏作品"
        BookmarkFeed.Private -> "私密收藏"
    }

internal val BookmarkFeed.icon: ImageVector
    get() = when (this) {
        BookmarkFeed.Public -> Icons.Default.Favorite
        BookmarkFeed.Private -> Icons.Default.Lock
    }

internal val FollowUserFeed.label: String
    get() = when (this) {
        FollowUserFeed.Public -> "公开关注"
        FollowUserFeed.Private -> "悄悄关注"
    }

internal val FollowUserFeed.icon: ImageVector
    get() = when (this) {
        FollowUserFeed.Public -> Icons.Default.AccountCircle
        FollowUserFeed.Private -> Icons.Default.Lock
    }

internal val DiscoverFeed.label: String
    get() = when (this) {
        DiscoverFeed.Public -> "公开关注"
        DiscoverFeed.Private -> "悄悄关注"
    }

internal val DiscoverFeed.icon: ImageVector
    get() = when (this) {
        DiscoverFeed.Public -> Icons.Default.AccountCircle
        DiscoverFeed.Private -> Icons.Default.Lock
    }

internal val RankingMode.label: String
    get() = when (this) {
        RankingMode.Day -> "日榜"
        RankingMode.DayAi -> "AI 日榜"
        RankingMode.Week -> "周榜"
        RankingMode.Month -> "月榜"
        RankingMode.Male -> "男性向"
        RankingMode.Female -> "女性向"
        RankingMode.Rookie -> "新人"
        RankingMode.Original -> "原创"
        RankingMode.DayManga -> "漫画日榜"
        RankingMode.WeekManga -> "漫画周榜"
        RankingMode.MonthManga -> "漫画月榜"
        RankingMode.DayNovel -> "小说日榜"
        RankingMode.DayAiNovel -> "AI 小说日榜"
        RankingMode.WeekNovel -> "小说周榜"
        RankingMode.MonthNovel -> "小说月榜"
        RankingMode.WeekRookieNovel -> "小说新人"
        RankingMode.MaleNovel -> "小说男性向"
        RankingMode.FemaleNovel -> "小说女性向"
    }

internal val SearchSort.label: String
    get() = when (this) {
        SearchSort.DateDesc -> "最新"
        SearchSort.DateAsc -> "最早"
        SearchSort.PopularDesc -> "热度"
        SearchSort.PopularMale -> "男性热门"
        SearchSort.PopularFemale -> "女性热门"
    }

internal val SearchTarget.label: String
    get() = when (this) {
        SearchTarget.Partial -> "标签部分一致"
        SearchTarget.Exact -> "标签完全一致"
        SearchTarget.TitleCaption -> "标题/说明"
    }

internal val SearchKind.label: String
    get() = when (this) {
        SearchKind.Illust -> "作品"
        SearchKind.Novel -> "小说"
        SearchKind.User -> "作者"
    }

internal val DownloadStatus.label: String
    get() = when (this) {
        DownloadStatus.Queued -> "排队"
        DownloadStatus.Running -> "下载中"
        DownloadStatus.Finished -> "完成"
        DownloadStatus.Failed -> "失败"
    }
