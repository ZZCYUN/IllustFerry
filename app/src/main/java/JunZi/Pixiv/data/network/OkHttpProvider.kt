package JunZi.Pixiv.data.network

import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

object OkHttpProvider {
    private val apiProxy = LocalPixivProxy()

    fun ensureApiProxyRunning(): Int {
        apiProxy.start()
        return apiProxy.port
    }

    fun stopApiProxy() = apiProxy.stop()

    private val proxyPort: Int
        get() {
            ensureApiProxyRunning()
            return apiProxy.port
        }

    private fun apiProxy(): Proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))

    private val proxySslFactory: javax.net.ssl.SSLSocketFactory by lazy {
        val ctx = javax.net.ssl.SSLContext.getInstance("TLS")
        ctx.init(null, arrayOf(PixivUnsafeTls.trustManager), java.security.SecureRandom())
        ctx.socketFactory
    }

    private val apiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(40, TimeUnit.SECONDS)
            .proxy(apiProxy())
            .sslSocketFactory(proxySslFactory, PixivUnsafeTls.trustManager)
            .hostnameVerifier(PixivUnsafeTls.hostnameVerifier)
            .addInterceptor(ApiHeadersInterceptor)
            .addInterceptor(ConnectRetryInterceptor)
            .build()
    }

    private val imageClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .proxy(apiProxy())
            .sslSocketFactory(proxySslFactory, PixivUnsafeTls.trustManager)
            .hostnameVerifier(PixivUnsafeTls.hostnameVerifier)
            .addInterceptor(ImageProxyInterceptor)
            .addInterceptor(ConnectRetryInterceptor)
            .build()
    }

    private val directClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(40, TimeUnit.SECONDS)
            .build()
    }

    /**
     * pixiv web ajax（珍藏册 collections 搜索/详情）专用：与 apiClient 同样走内置代理
     * + MITM/ECH 隧道，但不加 App 请求头（User-Agent / X-Client-时间戳等会覆盖浏览器伪装），
     * 由请求方自带浏览器 UA + Referer。
     */
    private val webAjaxClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(40, TimeUnit.SECONDS)
            .writeTimeout(40, TimeUnit.SECONDS)
            .proxy(apiProxy())
            .sslSocketFactory(proxySslFactory, PixivUnsafeTls.trustManager)
            .hostnameVerifier(PixivUnsafeTls.hostnameVerifier)
            .addInterceptor(ConnectRetryInterceptor)
            .build()
    }

    @JvmStatic
    fun apiClient(): OkHttpClient = apiClient

    @JvmStatic
    fun imageClient(): OkHttpClient = imageClient

    fun directClient(): OkHttpClient = directClient

    fun webAjaxClient(): OkHttpClient = webAjaxClient

    fun currentApiClient(): OkHttpClient = apiClient

    fun currentImageClient(): OkHttpClient = imageClient

    @JvmStatic
    fun imageCallFactory(): Call.Factory = CurrentImageCallFactory

    private object CurrentImageCallFactory : Call.Factory {
        override fun newCall(request: Request): Call {
            return currentImageClient().newCall(request)
        }
    }

    private object ApiHeadersInterceptor : okhttp3.Interceptor {
        override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
            val request = chain.request()
            val pixivHost = PixivHost.from(request.url.host)
            val builder = request.newBuilder()
            PixivHeaders.addAppHeaders(builder, pixivHost?.takeIf { it.isApiHost }?.rawHost)
            return chain.proceed(builder.build())
        }
    }

    private object ImageProxyInterceptor : okhttp3.Interceptor {
        override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
            val request = chain.request()
            val candidates = PixivImageProxy.candidateUrls(request.url)
            var lastFailure: java.io.IOException? = null

            candidates.forEachIndexed { index, url ->
                val candidateRequest = request.newBuilder()
                    .url(url)
                    .removeHeader("Host")
                    .header("User-Agent", PixivHeaders.IMAGE_USER_AGENT)
                    .header("Referer", PixivHeaders.IMAGE_PROXY_REFERER)
                    .build()

                val response = try {
                    chain.proceed(candidateRequest)
                } catch (error: java.io.IOException) {
                    lastFailure = error
                    return@forEachIndexed
                }

                if (response.isSuccessful || index == candidates.lastIndex || !response.shouldRetryImage()) {
                    return response
                }

                response.close()
            }

            throw lastFailure ?: java.io.IOException("Pixiv image request failed without a response")
        }

        private fun okhttp3.Response.shouldRetryImage(): Boolean {
            return code == 403 || code == 404 || code == 429 || code >= 500
        }
    }

    /** CONNECT 未拿到 200 时的重试参数。 */
    private const val CONNECT_MAX_RETRIES = 3
    private const val CONNECT_RETRY_DELAY_MILLIS = 150L
    private const val CONNECT_RETRY_ABORT_MILLIS = 8_000L

    /**
     * CONNECT 重试。
     *
     * 内置代理在 CONNECT 阶段没有返回 200 时，OkHttp 会以 IOException 抛出
     * `Unexpected response code for CONNECT: <code>`。这一步发生在请求真正发出之前，
     * 服务端还没有收到任何内容，所以原样重发是安全的（POST 同样成立）。
     *
     * 策略：最多再重试 [CONNECT_MAX_RETRIES] 次，每次间隔 [CONNECT_RETRY_DELAY_MILLIS]；
     * 如果某一次自身就耗时超过 [CONNECT_RETRY_ABORT_MILLIS]，则不再继续叠加，
     * 避免整体网络不可用时把一个请求拖到几十秒。
     */
    private object ConnectRetryInterceptor : okhttp3.Interceptor {
        override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
            val request = chain.request()
            var retries = 0
            while (true) {
                val attemptStartedAt = System.nanoTime()
                try {
                    return chain.proceed(request)
                } catch (throwable: java.io.IOException) {
                    if (retries >= CONNECT_MAX_RETRIES || !throwable.isConnectStage()) throw throwable
                    val elapsedMillis = (System.nanoTime() - attemptStartedAt) / 1_000_000L
                    if (elapsedMillis > CONNECT_RETRY_ABORT_MILLIS) throw throwable
                    retries += 1
                    try {
                        Thread.sleep(CONNECT_RETRY_DELAY_MILLIS)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw throwable
                    }
                }
            }
        }

        private fun java.io.IOException.isConnectStage(): Boolean =
            message?.contains("for CONNECT", ignoreCase = true) == true
    }
}
