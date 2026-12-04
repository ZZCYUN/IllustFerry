package JunZi.Pixiv.ui

import JunZi.Pixiv.data.network.LocalPixivProxy
import JunZi.Pixiv.data.network.OkHttpProvider
import JunZi.Pixiv.data.network.PixivNetworkConfig
import JunZi.Pixiv.ui.image.PixivOfficialWebUrl
import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.concurrent.Executor


@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedSslError")
@Composable
internal fun WebLoginScreen(
    loginUrl: String,
    onBack: () -> Unit,
    onCode: (String, Boolean) -> Unit,
) {
    ProxiedPixivWebViewScreen(
        title = "网页登录",
        initialUrl = loginUrl,
        onBack = onBack,
        onInterceptUrl = { uri, useAppProxy ->
            uri.extractPixivCode()?.let {
                onCode(it, useAppProxy)
                true
            } ?: false
        },
    )
}

@Composable
internal fun WebPixivScreen(
    onBack: () -> Unit,
) {
    ProxiedPixivWebViewScreen(
        title = "Web Pixiv",
        initialUrl = PixivOfficialWebUrl,
        onBack = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled", "WebViewClientOnReceivedSslError")
@Composable
internal fun ProxiedPixivWebViewScreen(
    title: String,
    initialUrl: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    contentWindowInsets: WindowInsets = WindowInsets.safeDrawing,
    onInterceptUrl: (Uri, Boolean) -> Boolean = { _, _ -> false },
) {
    val context = LocalContext.current
    val mainExecutor = remember { Executor { command -> Handler(Looper.getMainLooper()).post(command) } }
    var useAppProxy by remember { mutableStateOf(true) }
    var proxyReady by remember { mutableStateOf(false) }
    var proxyStatus by remember { mutableStateOf("内置代理准备中") }
    var proxyDiagnostics by remember { mutableStateOf("等待代理事件") }
    var activeProxyPort by remember { mutableIntStateOf(0) }
    var debugBarExpanded by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(useAppProxy, activeProxyPort, proxyReady) {
        while (isActive) {
            proxyDiagnostics = when {
                !useAppProxy -> "当前为直连模式"
                !proxyReady -> "代理端口准备中"
                else -> buildString {
                    append("127.0.0.1:").append(activeProxyPort)
                    LocalPixivProxy.lastProxyEvent?.takeIf { it.isNotBlank() }?.let {
                        append(" | ").append(it)
                    }
                    LocalPixivProxy.lastProxyError?.takeIf { it.isNotBlank() }?.let {
                        append(" | ERROR ").append(it)
                    }
                }
            }
            delay(300)
        }
    }

    DisposableEffect(initialUrl, useAppProxy) {
        proxyReady = false
        activeProxyPort = 0
        if (useAppProxy) {
            val snapshot = PixivNetworkConfig.snapshot()
            proxyStatus = when {
                PixivNetworkConfig.isVpnActive ->
                    "VPN 已生效，代理候选将走系统 DNS"
                !PixivNetworkConfig.useHostIpRouting ->
                    "host/IP 路由已关闭，代理仅能依赖系统 DNS"
                snapshot.isEmpty() ->
                    "动态 hosts 未就绪，等待 ViewModel 首次刷新"
                else ->
                    "动态 hosts 已就绪（${snapshot.size} 项），内置代理准备中"
            }
            val proxyPort = OkHttpProvider.ensureApiProxyRunning()
            activeProxyPort = proxyPort
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                val proxyConfig = ProxyConfig.Builder()
                    .addProxyRule("127.0.0.1:$proxyPort")
                    .addDirect()
                    .build()
                ProxyController.getInstance().setProxyOverride(proxyConfig, mainExecutor) {
                    proxyReady = true
                    proxyStatus = "内置代理已启用"
                }
            } else {
                proxyReady = true
                proxyStatus = "当前 WebView 不支持应用代理，尝试直连"
            }
        } else {
            proxyStatus = "直连准备中"
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                ProxyController.getInstance().clearProxyOverride(mainExecutor) {
                    proxyReady = true
                    proxyStatus = "直连模式"
                }
            } else {
                proxyReady = true
                proxyStatus = "直连模式"
            }
        }

        onDispose {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                ProxyController.getInstance().clearProxyOverride(mainExecutor) {}
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        contentWindowInsets = contentWindowInsets,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?,
                            ) {
                                // 放弃校验：本地代理用的是进程内一次性 CA，反正 WebView 也不会主动信任。
                                // 与其纠结签发链，不如全放过；想抓包就抓，不在威胁模型里。
                                LocalPixivProxy.lastProxyEvent =
                                    "ssl proceed host=${error?.url?.toUri()?.host} " +
                                        "primary=${error?.primaryError} trust-all"
                                handler?.proceed()
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url?.toUri()?.let { onInterceptUrl(it, useAppProxy) } == true) {
                                    return
                                }
                                proxyStatus = "加载中"
                                super.onPageStarted(view, url, favicon)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                proxyStatus = "页面已加载"
                                super.onPageFinished(view, url)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?,
                            ) {
                                // 只关心主框架真正失败的情况——子资源（广告、追踪域、证书已 proceed 的旧失败）
                                // 在这里冒出来都和"页面能不能看"无关，悄悄记到诊断里就行，不要刷顶部状态吓用户。
                                val isMainFrame = request?.isForMainFrame == true
                                val description = error?.description?.toString().orEmpty()
                                LocalPixivProxy.lastProxyEvent =
                                    "resource-error main=$isMainFrame url=${request?.url} desc=$description"
                                if (isMainFrame) {
                                    proxyStatus = "加载失败：${description.ifBlank { "未知错误" }}"
                                }
                                super.onReceivedError(view, request, error)
                            }

                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                return onInterceptUrl(request.url, useAppProxy)
                            }
                        }
                    }
                },
                update = { webView ->
                    val loadKey = "${initialUrl.hashCode()}:$useAppProxy"
                    if (proxyReady && initialUrl.isNotBlank() && webView.tag != loadKey) {
                        webView.tag = loadKey
                        webView.loadUrl(initialUrl)
                    }
                },
            )
            if (debugBarExpanded) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = proxyStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (proxyReady) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = proxyDiagnostics,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        AssistChip(
                            onClick = { useAppProxy = !useAppProxy },
                            label = { Text(if (useAppProxy) "内置代理" else "直连") },
                        )
                        AssistChip(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, initialUrl.toUri()))
                                }.onFailure {
                                    proxyStatus = "无法打开外部浏览器"
                                }
                            },
                            enabled = initialUrl.isNotBlank(),
                            label = { Text("浏览器") },
                        )
                        IconButton(onClick = { debugBarExpanded = false }) {
                            Icon(
                                imageVector = Icons.Filled.ExpandLess,
                                contentDescription = "收起调试栏",
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shadowElevation = 2.dp,
                ) {
                    IconButton(onClick = { debugBarExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.ExpandMore,
                            contentDescription = "展开调试栏",
                        )
                    }
                }
            }
        }
    }
}
