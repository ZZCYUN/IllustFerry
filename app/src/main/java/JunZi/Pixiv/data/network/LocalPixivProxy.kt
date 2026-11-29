package JunZi.Pixiv.data.network

import android.os.SystemClock
import android.util.Log
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import java.security.KeyStore
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Date
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.ContentSigner
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder

class LocalPixivProxy(
    preferredPort: Int = 7891,
) {
    private val running = AtomicBoolean(false)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    private val certificateAuthority by lazy { inMemoryCertificateAuthority }
    private val serverSslContexts = ConcurrentHashMap<String, SSLContext>()
    @Volatile
    private var executor: ExecutorService? = null
    private var serverSocket: ServerSocket? = null

    var port: Int = preferredPort
        private set

    @Synchronized
    fun start() {
        if (running.get()) return
        lastProxyError = null
        lastProxyEvent = null
        reportState("start requested")
        val newExecutor = Executors.newCachedThreadPool()
        val newServerSocket = bindServerSocket(port)
        executor = newExecutor
        serverSocket = newServerSocket.also { port = it.localPort }
        running.set(true)
        reportState("listening 127.0.0.1:${newServerSocket.localPort}")
        newExecutor.execute { acceptLoop(newServerSocket, newExecutor) }
    }

    @Synchronized
    fun stop() {
        running.set(false)
        reportState("stop requested")
        runCatching { serverSocket?.close() }
        serverSocket = null
        activeSockets.forEach { socket ->
            runCatching { socket.close() }
        }
        activeSockets.clear()
        executor?.shutdownNow()
        executor = null
    }

    private fun bindServerSocket(preferredPort: Int): ServerSocket {
        return runCatching {
            ServerSocket(preferredPort, 64, InetAddress.getByName("127.0.0.1"))
        }.getOrElse {
            ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        }
    }

    private fun acceptLoop(server: ServerSocket, executor: ExecutorService) {
        while (running.get()) {
            val client = runCatching { server.accept() }.getOrNull() ?: break
            reportState("accepted ${client.inetAddress.hostAddress}:${client.port}")
            trackSocket(client)
            runCatching {
                executor.execute { handleClient(client, executor) }
            }.onFailure {
                reportError("acceptLoop dispatch", it)
                closeAndForget(client)
            }
        }
        if (running.get()) {
            reportState("accept loop ended unexpectedly")
        }
    }

    private fun handleClient(client: Socket, executor: ExecutorService) {
        try {
            client.use { source ->
                source.soTimeout = 20_000
                val input = source.getInputStream()
                val firstLine = input.readAsciiLine() ?: return
                reportState("request $firstLine")
                val requestLine = parseRequestLine(firstLine)
                if (requestLine == null) {
                    sendSimpleResponse(source, 400, "Bad Request")
                    return
                }
                if (requestLine.method.equals("CONNECT", ignoreCase = true)) {
                    handleConnect(source, input, requestLine, executor)
                } else {
                    handleHttp(source, input, requestLine)
                }
            }
        } catch (throwable: Throwable) {
            reportError("handleClient", throwable)
        } finally {
            activeSockets.remove(client)
        }
    }

    private fun handleConnect(
        client: Socket,
        clientInput: InputStream,
        requestLine: RequestLine,
        executor: ExecutorService,
    ) {
        val rawTarget = parseAuthority(requestLine.target, defaultPort = 443)
        if (rawTarget == null) {
            drainHeaders(clientInput)
            sendSimpleResponse(client, 400, "Bad Request")
            return
        }
        drainHeaders(clientInput)

        if (isBlockedHost(rawTarget.host)) {
            reportState("blocked ${rawTarget.host}:${rawTarget.port}")
            sendSimpleResponse(client, 502, "Bad Gateway")
            return
        }
        val target = rewriteHost(rawTarget.host)?.let { rewritten ->
            reportState("rewrite ${rawTarget.host} -> $rewritten")
            rawTarget.copy(host = rewritten)
        } ?: rawTarget

        if (shouldMitm(target.host, target.port)) {
            // MITM 上游（ECH / 无 SNI 隧道）必须在回 200 之前就建好：
            // ECH key 过期、IP 失效这类失败能老老实实回一个 502，而不是先 200 再在
            // TLS 层被 RST —— 后者客户端只会看到「链接已重置」，既没法归因也没法重试。
            val upstream = try {
                openMitmUpstream(target.host, target.port)
            } catch (throwable: Throwable) {
                reportError("mitm upstream ${target.host}:${target.port}", throwable)
                sendSimpleResponse(client, 502, "Bad Gateway")
                return
            }
            var tunnelEstablished = false
            try {
                establishTunnel(client)
                tunnelEstablished = true
                reportState("mitm selected ${target.host}:${target.port}")
                handleMitmTunnel(client, target, upstream, executor)
            } catch (throwable: Throwable) {
                reportError("handleConnect ${target.host}:${target.port}", throwable)
                if (!tunnelEstablished) {
                    sendSimpleResponse(client, 502, "Bad Gateway")
                }
            } finally {
                closeAndForget(upstream)
            }
            return
        }

        var tunnelEstablished = false
        try {
            establishTunnel(client)
            tunnelEstablished = true
            reportState("transparent selected ${target.host}:${target.port}")
            handleTransparentTunnel(client, target, executor)
        } catch (throwable: Throwable) {
            reportError("handleConnect ${target.host}:${target.port}", throwable)
            if (!tunnelEstablished) {
                sendSimpleResponse(client, 502, "Bad Gateway")
            }
        }
    }

    private fun establishTunnel(client: Socket) {
        val clientOutput = client.getOutputStream()
        clientOutput.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray(Charsets.US_ASCII))
        clientOutput.flush()
    }

    private fun handleTransparentTunnel(
        client: Socket,
        target: Authority,
        executor: ExecutorService,
    ) {
        // 透明隧道用 5 秒拨号截止——不可达的子域 / 没在 block 表里的第三方
        // 走到这里就别再陪它磨 20 秒，省得 WebView 等所有子资源齐了才放 onPageFinished。
        val upstream = connectUpstream(target.host, target.port, 5_000)
        upstream.soTimeout = 0
        client.soTimeout = 0
        try {
            proxySockets(
                clientInput = client.getInputStream(),
                clientOutput = client.getOutputStream(),
                clientSocket = client,
                upstreamInput = upstream.getInputStream(),
                upstreamOutput = upstream.getOutputStream(),
                upstreamSocket = upstream,
                executor = executor,
            )
        } finally {
            closeAndForget(upstream)
        }
    }

    private fun handleMitmTunnel(
        client: Socket,
        target: Authority,
        upstream: Socket,
        executor: ExecutorService,
    ) {
        upstream.soTimeout = 0
        client.soTimeout = 0
        reportState("client tls handshake ${target.host}:${target.port}")
        val clientTls = createClientFacingTlsSocket(client, target.host)
        try {
            proxyMitmHttp(
                clientTls = clientTls,
                upstream = upstream,
                host = target.host,
                executor = executor,
            )
        } finally {
            runCatching { clientTls.close() }
            runCatching { upstream.close() }
        }
    }

    /**
     * MITM 上游连接。TLS 全部下沉到 Go 隧道层（libillust_ech.so）完成，Java 侧拿到的是
     * 明文 HTTP 流，按域名分两条路：
     *   - Cloudflare 前置域（app-api / oauth / accounts / source / www / pixivision）：
     *     ECH 模式 —— 外层 SNI 用 cloudflare-ech.com 的 public_name，内层 SNI 才是真实
     *     域名，完整证书校验。config 由 [EchConfigManager] 负责有效期（见 openEchUpstream）。
     *   - Tokyo 自有源站（public-api / *.pximg.net）：无 SNI 模式 —— 按解析到的 IP 直连
     *     并省略 ClientHello 的 SNI 扩展，握手后按证书 SAN 补主机名校验。
     *
     * 候选 IP 逐个尝试（TCP+TLS 原子回退，沿用原有语义）。
     */
    private fun openMitmUpstream(host: String, port: Int): Socket {
        val candidates = mitmUpstreamCandidates(host)
        // 未单独列出但同为 *.pixiv.net / *.pixivision.net 的子域（embed.pixiv.net 等）
        // 也在 Cloudflare 后面，必须走 ECH；枚举外的 host 不能误判成 Tokyo 无 SNI。
        val isCloudflareFronted = PixivHost.from(host)?.isCloudflareFronted
            ?: (host.endsWith(".pixiv.net") || host.endsWith(".pixivision.net"))
        return if (isCloudflareFronted) {
            openEchUpstream(host, port, candidates)
        } else {
            openNoSniUpstream(host, port, candidates)
        }
    }

    /**
     * Cloudflare 前置域：ECH 建链 + ECH key 过期/轮换自救。
     *
     * ECH config 过期时握手会在 TLS 层失败（服务端解不开内层 ClientHello，回 alert 或
     * 直接断），而 Cloudflare 没有可用 SNI 就什么都路由不到 —— 旧实现到这里就是
     * 「链接已重置」。现在按失败性质分流：
     *   - TCP 拨号失败（dial timeout / refused）：换下一个候选 IP，不碰 config。
     *   - TLS 层失败：让 [EchConfigManager] 强制重取一份 config，再整体重试一次。
     * 两次都失败才抛给上层（[handleConnect] 回 502）。
     */
    private fun openEchUpstream(host: String, port: Int, candidates: List<String>): Socket {
        var lastFailure: Throwable? = null
        var config = EchConfigManager.acquireForRequest()
        var attempt = 0
        val deadline = SystemClock.elapsedRealtime() + MITM_UPSTREAM_BUDGET_MILLIS
        while (attempt < MAX_ECH_ATTEMPTS) {
            attempt += 1
            val activeConfig = config
            if (activeConfig.isNullOrBlank()) {
                // 一份 config 都没有：Cloudflare 前置域走无 SNI 注定失败（还会白等 20s），
                // 直接给出明确原因，别伪装成网络重置。
                val failure = IOException(
                    "ECH config unavailable for $host (${EchConfigManager.describe()})",
                )
                lastFailure = failure
                reportError("upstream tunnel ech $host", failure)
                break
            }
            val generation = EchConfigManager.generation()
            var tlsLevelFailure = false
            for (candidate in candidates) {
                if (!running.get()) break
                // 候选之间看总预算：单个候选仍然给足握手时间，但别把一堆死 IP 串到几十秒。
                if (SystemClock.elapsedRealtime() > deadline) {
                    reportState("mitm upstream budget exhausted for $host")
                    break
                }
                try {
                    reportState("upstream tunnel ech $host via $candidate:$port (attempt $attempt)")
                    val handle = EchTunnel.open(candidate, host, activeConfig, port)
                    if (handle > 0) {
                        reportState("tunnel established $host via $candidate (ech)")
                        return TunnelSocket(handle, candidate)
                    }
                    val failure = IOException(
                        "tunnel open $host via $candidate failed code=$handle detail=${EchTunnel.lastError(handle)}",
                    )
                    lastFailure = failure
                    reportError("tunnel open $host", failure)
                    tlsLevelFailure = true
                } catch (throwable: Throwable) {
                    lastFailure = throwable
                    reportError("tunnel open $host via $candidate", throwable)
                    if (isTlsLevelFailure(throwable)) tlsLevelFailure = true
                }
            }
            if (!tlsLevelFailure || attempt >= MAX_ECH_ATTEMPTS) break
            // 握手失败优先怀疑「config 被轮换掉了」：换一份再试，别把过期 key 一直用下去。
            val renewed = EchConfigManager.recoverAfterRejection(generation)
            if (renewed.isNullOrBlank()) {
                reportState("ech config not renewed for $host (${EchConfigManager.describe()})")
                break
            }
            reportState("ech config renewed, retrying $host (attempt ${attempt + 1})")
            config = renewed
        }
        throw IOException(
            "All upstream candidates failed for $host (${candidates.joinToString()}, ech)",
            lastFailure,
        )
    }

    /**
     * Tokyo 自有源站：无 SNI 直连。Go 库不可用时回退到旧的 JVM 无 SNI 链路。
     */
    private fun openNoSniUpstream(host: String, port: Int, candidates: List<String>): Socket {
        var lastFailure: Throwable? = null
        val deadline = SystemClock.elapsedRealtime() + MITM_UPSTREAM_BUDGET_MILLIS
        for (candidate in candidates) {
            if (SystemClock.elapsedRealtime() > deadline) {
                reportState("mitm upstream budget exhausted for $host")
                break
            }
            if (EchTunnel.available) {
                try {
                    reportState("upstream tunnel no-sni $host via $candidate:$port")
                    val handle = EchTunnel.open(candidate, host, "", port)
                    if (handle > 0) {
                        reportState("tunnel established $host via $candidate (no-sni)")
                        return TunnelSocket(handle, candidate)
                    }
                    val failure = IOException(
                        "tunnel open $host via $candidate failed code=$handle detail=${EchTunnel.lastError(handle)}",
                    )
                    lastFailure = failure
                    reportError("tunnel open $host", failure)
                    continue
                } catch (throwable: Throwable) {
                    lastFailure = throwable
                    reportError("tunnel open $host via $candidate", throwable)
                    continue
                }
            }
            // 回退路径：JVM 无 SNI TLS。只对 Tokyo 源站有意义。
            runCatching { openLegacyJvmUpstream(host, candidate, port) }
                .onSuccess { return it }
                .onFailure { error ->
                    lastFailure = error
                    reportError("upstream $host:$port via $candidate", error)
                }
        }
        throw IOException(
            "All upstream candidates failed for $host (${candidates.joinToString()})",
            lastFailure,
        )
    }

    /**
     * 失败是否发生在 TLS 层（值得换 ECH config 重试）。
     *
     * `dial ...` 是 Go 拨号的 TCP 层错误（超时 / 拒绝），换 config 没用，只有换 IP 有用；
     * 其余（alert、handshake、ECH rejected、EOF 等）都按「可能被拒」处理 —— 最坏情况是
     * 多查一次 DoH，代价远小于把过期 key 继续用下去。
     */
    private fun isTlsLevelFailure(throwable: Throwable): Boolean {
        val text = generateSequence(throwable) { current -> current.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase(Locale.US)
        if (text.isBlank()) return true
        return !text.contains("dial ")
    }

    /**
     * 旧链路：JVM 无 SNI TLS（Go 库不可用时的兜底）。
     * 返回的是 SSLSocket——getInputStream/getOutputStream 已是 TLS 解密后的明文流，
     * 与 TunnelSocket 的明文语义一致，上层无感知。
     */
    private fun openLegacyJvmUpstream(host: String, candidate: String, port: Int): Socket {
        val tcp = Socket()
        tcp.connect(InetSocketAddress(candidate, port), 12_000)
        tcp.soTimeout = 20_000
        reportState("upstream tls strategy no-sni $host via $candidate:$port")
        val socket = (clientSslContext.socketFactory.createSocket(tcp, candidate, port, true) as SSLSocket)
        socket.useClientMode = true
        socket.enabledProtocols = socket.supportedProtocols
        forceHttp11Alpn(socket)
        socket.startHandshake()
        return socket
    }

    private fun mitmUpstreamCandidates(host: String): List<String> {
        val mapped = PixivNetworkConfig.addressesFor(host)
        if (mapped.isNotEmpty()) return mapped
        if (!PixivNetworkConfig.requiresDynamicRoute(host)) return listOf(host)
        return mapped.ifEmpty {
            throw IOException("No dynamic IP for $host; proxy upstream is not ready")
        }
    }

    private fun handleHttp(client: Socket, clientInput: InputStream, requestLine: RequestLine) {
        val headers = readHeaders(clientInput) ?: run {
            sendSimpleResponse(client, 400, "Bad Request")
            return
        }
        val rawTarget = parseHttpTarget(requestLine.target, headers) ?: run {
            sendSimpleResponse(client, 400, "Bad Request")
            return
        }
        if (isBlockedHost(rawTarget.host)) {
            reportState("blocked ${rawTarget.host}:${rawTarget.port}")
            sendSimpleResponse(client, 502, "Bad Gateway")
            return
        }
        val target = rewriteHost(rawTarget.host)?.let { rewritten ->
            reportState("rewrite ${rawTarget.host} -> $rewritten")
            rawTarget.copy(host = rewritten)
        } ?: rawTarget
        val contentLength = headers.contentLength()
        val chunked = headers.isChunked()
        val expectsContinue = headers.expectsContinue()
        if (expectsContinue) {
            sendContinue(client)
        }

        var upstream: Socket? = null
        var responseStarted = false
        try {
            val server = connectUpstream(target.host, target.port, 20_000)
            upstream = server
            server.soTimeout = 20_000

            val upstreamOutput = server.getOutputStream()
            upstreamOutput.write(
                buildHttpRequestHead(
                    requestLine = requestLine,
                    target = target,
                    headers = headers,
                    skipExpect = expectsContinue,
                ),
            )
            if (chunked) {
                copyChunkedBody(clientInput, upstreamOutput)
            } else if (contentLength != null && contentLength > 0) {
                copyFixedLength(clientInput, upstreamOutput, contentLength)
            }
            upstreamOutput.flush()

            server.getInputStream().copyResponseTo(client.getOutputStream()) {
                responseStarted = true
            }
        } catch (throwable: Throwable) {
            reportError("handleHttp ${target.host}:${target.port}", throwable)
            if (!responseStarted) {
                sendSimpleResponse(client, 502, "Bad Gateway")
            }
        } finally {
            upstream?.let { closeAndForget(it) }
        }
    }

    private fun connectUpstream(host: String, port: Int, timeoutMillis: Int): Socket {
        val mapped = PixivNetworkConfig.addressesFor(host)
        val candidates = if (mapped.isNotEmpty()) {
            mapped
        } else if (PixivNetworkConfig.requiresDynamicRoute(host)) {
            throw IOException("No dynamic IP for $host; proxy upstream is not ready")
        } else {
            listOf(host)
        }
        var lastFailure: IOException? = null
        candidates.forEach { candidate ->
            val socket = trackSocket(Socket())
            try {
                reportState("dial $host:$port via $candidate")
                socket.connect(InetSocketAddress(candidate, port), timeoutMillis)
                reportState("dial success $host:$port via $candidate")
                return socket
            } catch (error: IOException) {
                lastFailure = error
                reportError("dial $host:$port via $candidate", error)
                closeAndForget(socket)
            }
        }
        throw lastFailure ?: IOException("No upstream address for $host")
    }

    private fun proxySockets(
        clientInput: InputStream,
        clientOutput: OutputStream,
        clientSocket: Socket,
        upstreamInput: InputStream,
        upstreamOutput: OutputStream,
        upstreamSocket: Socket,
        executor: ExecutorService,
    ) {
        val clientToServer = executor.submit {
            clientInput.copyToAndClose(upstreamOutput, upstreamSocket, clientSocket)
        }
        val serverToClient = executor.submit {
            upstreamInput.copyToAndClose(clientOutput, upstreamSocket, clientSocket)
        }
        runCatching { clientToServer.get() }
        runCatching { serverToClient.get() }
    }

    /**
     * MITM 隧道里走 HTTP 明文层的诊断管道：在 ALPN 强制为 http/1.1 的前提下，按行解析
     * 请求 / 响应，把 host + method + path + 状态码 + 端到端耗时打到 [reportState]。
     * 这条路径取代 [proxySockets]：仍然是双向流，但中间是结构化转发，不是 raw byte pump。
     *
     * 设计要点：
     *  - 收到 101 Switching Protocols 时切换到原始字节透传（WebSocket / H2C upgrade），
     *    [upgraded] 同步给请求方向，避免它继续按 HTTP 行解析 WS 二进制帧。
     *  - body 路径完全复用 [copyFixedLength] / [copyChunkedBody]，保证大文件不被 16KB
     *    buffer 拖慢；不引入额外的解码层（不解 HPACK、不解 gzip）。
     *  - [pending] 是 FIFO 队列，自然支持 HTTP/1.1 pipelining；100-continue 用 peek，
     *    真正的最终响应才 poll。
     */
    private fun proxyMitmHttp(
        clientTls: SSLSocket,
        upstream: Socket,
        host: String,
        executor: ExecutorService,
    ) {
        val pending = ConcurrentLinkedDeque<MitmRequest>()
        val upgraded = AtomicBoolean(false)
        val reqJob = executor.submit {
            try {
                relayClientToUpstream(
                    input = clientTls.getInputStream(),
                    output = upstream.getOutputStream(),
                    host = host,
                    pending = pending,
                    upgraded = upgraded,
                )
            } catch (_: Throwable) {
                // 端到端断开（client 关闭 / 上游 RST / TLS close_notify）在 read/write 上抛
                // 都是常规收尾，不写 error 流，免得淹没真正的故障。
            } finally {
                runCatching { upstream.close() }
                runCatching { clientTls.close() }
            }
        }
        val respJob = executor.submit {
            try {
                relayUpstreamToClient(
                    input = upstream.getInputStream(),
                    output = clientTls.getOutputStream(),
                    host = host,
                    pending = pending,
                    upgraded = upgraded,
                )
            } catch (_: Throwable) {
            } finally {
                runCatching { upstream.close() }
                runCatching { clientTls.close() }
            }
        }
        runCatching { reqJob.get() }
        runCatching { respJob.get() }
    }

    private fun relayClientToUpstream(
        input: InputStream,
        output: OutputStream,
        host: String,
        pending: ConcurrentLinkedDeque<MitmRequest>,
        upgraded: AtomicBoolean,
    ) {
        while (!upgraded.get()) {
            val requestLineText = input.readAsciiLine() ?: return
            if (requestLineText.isEmpty()) continue
            val headers = readHeaders(input)
                ?: throw IOException("mitm req malformed headers $host")
            val requestLine = parseRequestLine(requestLineText)
            val method = requestLine?.method ?: "?"
            val path = requestLine?.target ?: requestLineText.take(120)
            reportState("mitm req $host $method $path")
            pending.addLast(
                MitmRequest(
                    method = method,
                    path = path,
                    startedAt = System.currentTimeMillis(),
                ),
            )

            writeAsciiLine(output, requestLineText)
            headers.forEach { writeAsciiLine(output, "${it.name}: ${it.value}") }
            writeAsciiLine(output, "")

            val contentLength = headers.contentLength()
            val chunked = headers.isChunked()
            if (chunked) {
                copyChunkedBody(input, output)
            } else if (contentLength != null && contentLength > 0) {
                copyFixedLength(input, output, contentLength)
            }
            output.flush()
        }
        pumpRawBytes(input, output)
    }

    private fun relayUpstreamToClient(
        input: InputStream,
        output: OutputStream,
        host: String,
        pending: ConcurrentLinkedDeque<MitmRequest>,
        upgraded: AtomicBoolean,
    ) {
        while (!upgraded.get()) {
            val statusLineText = input.readAsciiLine() ?: return
            if (statusLineText.isEmpty()) continue
            val statusCode = parseStatusCode(statusLineText)
            val headers = readHeaders(input)
                ?: throw IOException("mitm resp malformed headers $host")
            val informational = statusCode in 100..199 && statusCode != 101
            val request = if (informational) pending.peekFirst() else pending.pollFirst()
            val elapsedMs = request?.let { System.currentTimeMillis() - it.startedAt }
            val method = request?.method ?: "?"
            val pathPreview = request?.path?.take(80) ?: "?"
            if (elapsedMs != null) {
                reportState("mitm resp $host $statusCode (${elapsedMs}ms) $method $pathPreview")
            } else {
                reportState("mitm resp $host $statusCode $method $pathPreview")
            }

            writeAsciiLine(output, statusLineText)
            headers.forEach { writeAsciiLine(output, "${it.name}: ${it.value}") }
            writeAsciiLine(output, "")

            if (statusCode == 101) {
                // Switching Protocols：之后是非 HTTP 帧（WebSocket / H2C 等）。
                // 通知请求方向也切到 raw，然后这里跳出循环走透传。
                upgraded.set(true)
                output.flush()
                break
            }

            val noBody = informational ||
                statusCode == 204 ||
                statusCode == 304 ||
                method.equals("HEAD", ignoreCase = true)
            if (!noBody) {
                val contentLength = headers.contentLength()
                val chunked = headers.isChunked()
                when {
                    chunked -> copyChunkedBody(input, output)
                    contentLength != null -> {
                        if (contentLength > 0) copyFixedLength(input, output, contentLength)
                    }
                    else -> {
                        // 既无 Content-Length 也非 chunked —— HTTP/1.0 风格，body 到 EOF。
                        // 直接 pump 完后这条 TLS 连接也该结束了。
                        output.flush()
                        pumpRawBytes(input, output)
                        return
                    }
                }
            }
            output.flush()
        }
        if (upgraded.get()) {
            pumpRawBytes(input, output)
        }
    }

    private fun pumpRawBytes(input: InputStream, output: OutputStream) {
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            output.write(buffer, 0, read)
            output.flush()
        }
    }

    private fun parseStatusCode(statusLine: String): Int {
        val parts = statusLine.split(' ', limit = 3)
        return parts.getOrNull(1)?.toIntOrNull() ?: -1
    }

    private fun shouldMitm(host: String, port: Int): Boolean {
        if (port != 443) return false
        return isMitmHost(host)
    }

    private fun createClientFacingTlsSocket(client: Socket, host: String): SSLSocket {
        val socket = (serverSslContextFor(host).socketFactory.createSocket(client, host, client.port, false) as SSLSocket)
        socket.useClientMode = false
        socket.needClientAuth = false
        forceHttp11Alpn(socket)
        socket.startHandshake()
        return socket
    }

    private fun createUpstreamTlsSocket(upstream: Socket, host: String, port: Int): SSLSocket {
        // peerHost 必须传 IP literal：JSSE 看到 IP 就会把 SNI 扩展整个略掉（RFC 6066
        // 不允许 SNI 是 IP）。这条无 SNI 链路依赖候选 IP 与证书域名匹配，由握手后的
        // 证书校验兜底；配对依赖：www.pixiv.net 的候选 IP 必须来自 Pixiv Tokyo 段
        // （见 PixivDnsUpdater），CF 节点没有 SNI 是无法路由的。
        val dialHost = upstream.inetAddress.hostAddress ?: host
        reportState("upstream tls strategy no-sni $host via $dialHost:$port")
        val socket = (clientSslContext.socketFactory.createSocket(upstream, dialHost, port, true) as SSLSocket)
        socket.useClientMode = true
        socket.enabledProtocols = socket.supportedProtocols
        forceHttp11Alpn(socket)
        socket.startHandshake()
        return socket
    }

    /**
     * 强制 ALPN 只剩 http/1.1，这样上下游协商出来一定是 1.1 文本协议——MITM 里能直接按行
     * 解析 [proxyMitmHttp]。不强制的话 conscrypt 会拿到 h2，框架二进制 + HPACK 没办法
     * 在不引依赖的前提下做日志。`setApplicationProtocols` 是 API 29 才进 JDK 的，
     * 通过反射兜底，旧机型上拿不到方法就直接放过，连接仍按默认协议跑只是少一份诊断。
     */
    private fun forceHttp11Alpn(socket: SSLSocket) {
        runCatching {
            val params = socket.sslParameters
            params.javaClass.getMethod("setApplicationProtocols", Array<String>::class.java)
                .invoke(params, arrayOf("http/1.1"))
            socket.sslParameters = params
        }
    }

    private fun serverSslContextFor(host: String): SSLContext {
        val normalized = host.trim().lowercase(Locale.US).removeSuffix(".")
        return serverSslContexts.getOrPut(normalized) {
            lastProxyEvent = "build server ssl context $normalized"
            stage("build server ssl context $normalized") {
                val leafKeyPair = stage("build leaf keypair $normalized") { generateKeyPair() }
                val ca = stage("load ca $normalized") { certificateAuthority }
                val issuer = X500Name(ca.certificate.subjectX500Principal.name)
                val subject = X500Name("CN=$normalized")
                val notBefore = Date(System.currentTimeMillis() - 24L * 60L * 60L * 1000L)
                val notAfter = Date(System.currentTimeMillis() + 365L * 24L * 60L * 60L * 1000L)
                val builder = JcaX509v3CertificateBuilder(
                    issuer,
                    randomSerialNumber(),
                    notBefore,
                    notAfter,
                    subject,
                    leafKeyPair.public,
                )
                builder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
                builder.addExtension(
                    Extension.keyUsage,
                    true,
                    KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment),
                )
                builder.addExtension(
                    Extension.extendedKeyUsage,
                    false,
                    ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth),
                )
                builder.addExtension(
                    Extension.subjectAlternativeName,
                    false,
                    GeneralNames(GeneralName(GeneralName.dNSName, normalized)),
                )
                builder.addExtension(
                    Extension.subjectKeyIdentifier,
                    false,
                    extensionUtils.createSubjectKeyIdentifier(leafKeyPair.public),
                )
                builder.addExtension(
                    Extension.authorityKeyIdentifier,
                    false,
                    extensionUtils.createAuthorityKeyIdentifier(ca.certificate),
                )
                val signer = stage("build leaf signer $normalized") { buildContentSigner(ca.privateKey) }
                val holder = stage("build leaf certificate holder $normalized") { builder.build(signer) }
                val leafCertificate = stage("convert leaf certificate $normalized") { convertCertificate(holder) }
                stage("verify leaf certificate $normalized") { leafCertificate.verify(ca.certificate.publicKey) }

                val keyStore = stage("create keystore $normalized") {
                    KeyStore.getInstance(KeyStore.getDefaultType()).apply {
                        load(null, null)
                        setKeyEntry(
                            "puxiv-local-proxy-$normalized",
                            leafKeyPair.private,
                            CharArray(0),
                            arrayOf<X509Certificate>(leafCertificate, ca.certificate),
                        )
                    }
                }
                val keyManagers = stage("create key managers $normalized") {
                    KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
                        init(keyStore, CharArray(0))
                    }.keyManagers
                }
                stage("create ssl context $normalized") {
                    SSLContext.getInstance("TLS").apply {
                        init(keyManagers, null, secureRandom)
                    }
                }
            }
        }
    }

    private fun drainHeaders(input: InputStream) {
        while (true) {
            val line = input.readAsciiLine() ?: return
            if (line.isEmpty()) return
        }
    }

    private fun readHeaders(input: InputStream): List<HttpHeader>? {
        val headers = mutableListOf<HttpHeader>()
        while (true) {
            val line = input.readAsciiLine() ?: return null
            if (line.isEmpty()) return headers
            val separator = line.indexOf(':')
            if (separator <= 0) return null
            headers += HttpHeader(
                name = line.substring(0, separator),
                value = line.substring(separator + 1).trimStart(),
            )
        }
    }

    private fun parseRequestLine(line: String): RequestLine? {
        val parts = line.trim().split(Regex("\\s+"), limit = 3)
        if (parts.size != 3) return null
        val method = parts[0]
        val target = parts[1]
        val version = parts[2]
        if (method.isBlank() || target.isBlank() || !version.startsWith("HTTP/", ignoreCase = true)) return null
        return RequestLine(method = method, target = target, version = version)
    }

    private fun parseHttpTarget(requestTarget: String, headers: List<HttpHeader>): HttpTarget? {
        val uri = runCatching { URI(requestTarget) }.getOrNull()
        if (uri?.isAbsolute == true) {
            if (!uri.scheme.equals("http", ignoreCase = true)) return null
            val host = uri.host ?: parseAuthority(uri.rawAuthority.orEmpty(), defaultPort = 80)?.host ?: return null
            val explicitPort = uri.port != -1
            val port = if (explicitPort) uri.port else 80
            return HttpTarget(
                host = host,
                port = port,
                hostHeader = buildHostHeader(host, port, explicitPort),
                originTarget = buildOriginTarget(uri),
            )
        }

        val hostHeader = headers.lastOrNull { it.name.equals("Host", ignoreCase = true) }?.value ?: return null
        val authority = parseAuthority(hostHeader.trim(), defaultPort = 80) ?: return null
        return HttpTarget(
            host = authority.host,
            port = authority.port,
            hostHeader = hostHeader.trim(),
            originTarget = requestTarget.ifEmpty { "/" },
        )
    }

    private fun parseAuthority(authority: String, defaultPort: Int): Authority? {
        if (authority.isBlank()) return null
        val host: String
        val port: Int
        if (authority.startsWith("[")) {
            val endBracket = authority.indexOf(']')
            if (endBracket <= 1) return null
            host = authority.substring(1, endBracket)
            port = if (authority.length > endBracket + 1 && authority[endBracket + 1] == ':') {
                authority.substring(endBracket + 2).toIntOrNull() ?: return null
            } else {
                defaultPort
            }
        } else {
            val separator = authority.lastIndexOf(':').takeIf { it == authority.indexOf(':') }
            host = if (separator == null || separator < 0) authority else authority.substring(0, separator)
            port = if (separator == null || separator < 0) {
                defaultPort
            } else {
                authority.substring(separator + 1).toIntOrNull() ?: return null
            }
        }
        if (host.isBlank() || port !in 1..65535) return null
        return Authority(host = host, port = port)
    }

    private fun buildOriginTarget(uri: URI): String {
        val path = uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val query = uri.rawQuery
        return if (query == null) path else "$path?$query"
    }

    private fun buildHostHeader(host: String, port: Int, explicitPort: Boolean): String {
        val formattedHost = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host
        return if (explicitPort) "$formattedHost:$port" else formattedHost
    }

    private fun buildHttpRequestHead(
        requestLine: RequestLine,
        target: HttpTarget,
        headers: List<HttpHeader>,
        skipExpect: Boolean,
    ): ByteArray {
        val builder = StringBuilder()
        builder.append(requestLine.method)
            .append(' ')
            .append(target.originTarget)
            .append(' ')
            .append(requestLine.version)
            .append("\r\n")
        builder.append("Host: ").append(target.hostHeader).append("\r\n")
        headers.forEach { header ->
            val name = header.name.lowercase(Locale.US)
            if (name == "host" ||
                name == "proxy-connection" ||
                name == "connection" ||
                name == "keep-alive" ||
                name == "proxy-authorization" ||
                (skipExpect && name == "expect")
            ) {
                return@forEach
            }
            builder.append(header.name).append(": ").append(header.value).append("\r\n")
        }
        builder.append("Connection: close\r\n")
        builder.append("\r\n")
        return builder.toString().toByteArray(Charsets.ISO_8859_1)
    }

    private fun List<HttpHeader>.contentLength(): Long? {
        return lastOrNull { it.name.equals("Content-Length", ignoreCase = true) }
            ?.value
            ?.trim()
            ?.toLongOrNull()
            ?.takeIf { it >= 0 }
    }

    private fun List<HttpHeader>.isChunked(): Boolean {
        return any { header ->
            header.name.equals("Transfer-Encoding", ignoreCase = true) &&
                header.value.split(',')
                    .any { it.trim().equals("chunked", ignoreCase = true) }
        }
    }

    private fun List<HttpHeader>.expectsContinue(): Boolean {
        return any { header ->
            header.name.equals("Expect", ignoreCase = true) &&
                header.value.equals("100-continue", ignoreCase = true)
        }
    }

    private fun copyFixedLength(input: InputStream, output: OutputStream, byteCount: Long) {
        var remaining = byteCount
        val buffer = ByteArray(16 * 1024)
        while (remaining > 0) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (read == -1) throw IOException("Unexpected end of request body")
            output.write(buffer, 0, read)
            remaining -= read
        }
    }

    private fun copyChunkedBody(input: InputStream, output: OutputStream) {
        while (true) {
            val sizeLine = input.readAsciiLine() ?: throw IOException("Unexpected end of chunked request body")
            writeAsciiLine(output, sizeLine)
            val size = sizeLine.substringBefore(';').trim().toLongOrNull(radix = 16)
                ?: throw IOException("Invalid chunk size")
            if (size == 0L) {
                copyTrailers(input, output)
                return
            }
            copyFixedLength(input, output, size)
            copyChunkEnding(input, output)
        }
    }

    private fun copyTrailers(input: InputStream, output: OutputStream) {
        while (true) {
            val line = input.readAsciiLine() ?: throw IOException("Unexpected end of chunk trailers")
            writeAsciiLine(output, line)
            if (line.isEmpty()) return
        }
    }

    private fun copyChunkEnding(input: InputStream, output: OutputStream) {
        val first = input.read()
        val second = input.read()
        if (first != '\r'.code || second != '\n'.code) throw IOException("Invalid chunk ending")
        output.write(first)
        output.write(second)
    }

    private fun writeAsciiLine(output: OutputStream, line: String) {
        output.write(line.toByteArray(Charsets.ISO_8859_1))
        output.write("\r\n".toByteArray(Charsets.ISO_8859_1))
    }

    private fun InputStream.copyResponseTo(output: OutputStream, onFirstByte: () -> Unit) {
        val buffer = ByteArray(16 * 1024)
        var started = false
        while (true) {
            val read = read(buffer)
            if (read == -1) break
            if (!started) {
                started = true
                onFirstByte()
            }
            output.write(buffer, 0, read)
        }
        output.flush()
    }

    private fun InputStream.readAsciiLine(): String? {
        val bytes = ArrayList<Byte>(128)
        while (true) {
            val next = read()
            if (next == -1) return if (bytes.isEmpty()) null else bytes.toByteArray().toString(Charsets.US_ASCII)
            if (next == '\n'.code) {
                if (bytes.lastOrNull() == '\r'.code.toByte()) {
                    bytes.removeAt(bytes.lastIndex)
                }
                return bytes.toByteArray().toString(Charsets.US_ASCII)
            }
            bytes += next.toByte()
        }
    }

    private fun sendContinue(socket: Socket) {
        runCatching {
            socket.getOutputStream().write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
        }
    }

    private fun sendSimpleResponse(socket: Socket, statusCode: Int, reason: String) {
        runCatching {
            socket.getOutputStream().write(
                "HTTP/1.1 $statusCode $reason\r\nConnection: close\r\nContent-Length: 0\r\n\r\n"
                    .toByteArray(Charsets.US_ASCII),
            )
            socket.getOutputStream().flush()
        }
    }

    private fun trackSocket(socket: Socket): Socket {
        activeSockets += socket
        if (!running.get()) {
            runCatching { socket.close() }
        }
        return socket
    }

    private fun closeAndForget(socket: Socket) {
        runCatching { socket.close() }
        activeSockets.remove(socket)
    }

    private fun InputStream.copyToAndClose(
        output: java.io.OutputStream,
        upstream: Socket,
        client: Socket,
    ) {
        runCatching {
            copyTo(output, bufferSize = 16 * 1024)
            output.flush()
        }
        runCatching { upstream.close() }
        runCatching { client.close() }
    }

    private fun reportState(message: String) {
        lastProxyEvent = message
        Log.d(TAG, message)
    }

    /**
     * 供 WebViewClient 等外部回调写诊断用。
     * onReceivedSslError 内部不能直接动 private 的 reportState，借此入口把每次
     * 信任决策（proceed / cancel + host + 原因）落到统一的事件流里。
     */
    fun noteWebViewEvent(message: String) {
        reportState(message)
    }

    private fun reportError(stage: String, throwable: Throwable) {
        val chain = buildString {
            var current: Throwable? = throwable
            var depth = 0
            while (current != null && depth < 4) {
                if (isNotEmpty()) append(" <= ")
                append(current.javaClass.simpleName)
                current.message?.takeIf { it.isNotBlank() }?.let {
                    append(": ").append(it)
                }
                current = current.cause
                depth += 1
            }
        }
        val summary = "$stage: $chain"
        lastProxyError = summary
        Log.e(TAG, summary, throwable)
    }

    private data class RequestLine(
        val method: String,
        val target: String,
        val version: String,
    )

    private data class HttpHeader(
        val name: String,
        val value: String,
    )

    private data class Authority(
        val host: String,
        val port: Int,
    )

    private data class HttpTarget(
        val host: String,
        val port: Int,
        val hostHeader: String,
        val originTarget: String,
    )

    private data class MitmRequest(
        val method: String,
        val path: String,
        val startedAt: Long,
    )

    companion object {
        // pixiv 自家域名统一 MITM：透明 CONNECT 在部分网络环境下握手不稳定，容易反复
        // 拨号超时。靠白名单穷举子域（embed / fanbox 商品页 / 新拆出来的子站）永远赶不上
        // 运营节奏，按 eTLD+1 后缀放行更稳。
        // pixivision.net（精选特辑站，CF 前置）一并 MITM，走 openMitmUpstream 的 ECH 模式。
        // d.pixiv.org 单独列：是 pixiv 自家但 TLD 不一样。被 BLOCKED_EXACT_HOSTS 拦下来的
        // a.pixiv.org / lc-event.pixiv.net 已经在 isBlockedHost 阶段 502 短路，不会落到这里。
        val MITM_HOST_SUFFIXES: List<String> = listOf(
            "pixiv.net",
            "pximg.net",
            "pixivsketch.net",
            "pixivision.net",
        )

        val MITM_EXACT_HOSTS: Set<String> = setOf(
            "d.pixiv.org",
        )

        // 把 reCAPTCHA 的入口域改投到 recaptcha.net（Google 在部分地区的官方替代域名）。
        // 只换 TCP 拨号目标，client 看到的 URL/Host 仍然是 www.google.com；
        // recaptcha.net 后端会按原路径服务相同的脚本，登录就不会卡在人机验证。
        // 证书不匹配由 WebView 的 onReceivedSslError -> proceed() 兜底。
        val HOST_REWRITES: Map<String, String> = mapOf(
            "www.google.com" to "www.recaptcha.net",
            "google.com" to "www.recaptcha.net",
            "recaptcha.google.com" to "www.recaptcha.net",
        )

        // pixiv 页面里夹带的广告 / 统计 / 社交分享域名在多数网络环境不可达，让透明隧道
        // 去试就是 20 秒起步的超时，单条页面要等好几次。直接 502 短路，DOMContentLoaded
        // 后的子资源就能立刻结束。reCAPTCHA 用的 gstatic / googleapis 不进这张表，
        // 留给系统 DNS 自己试。
        val BLOCKED_HOST_SUFFIXES: List<String> = listOf(
            "google-analytics.com",
            "googletagmanager.com",
            "googletagservices.com",
            "googleadservices.com",
            "googlesyndication.com",
            "doubleclick.net",
            "criteo.com",
            "criteo.net",
            "ads-pixiv.net",
            "facebook.com",
            "facebook.net",
            "fbcdn.net",
            "twitter.com",
            "twimg.com",
            "t.co",
        )

        // 精准匹配。*.google.com 不能整段砍——www.google.com 留给 reCAPTCHA 改写；
        // a.pixiv.org / lc-event.pixiv.net 属于在主域下的分析端点，suffix 表会误伤
        // pixiv.net 主体，必须按完整 host 拦。
        val BLOCKED_EXACT_HOSTS: Set<String> = setOf(
            "fundingchoicesmessages.google.com",
            "adservice.google.com",
            "pagead.googlesyndication.com",
            "a.pixiv.org",
            "lc-event.pixiv.net",
        )

        val secureRandom = SecureRandom()

        private val inMemoryCertificateAuthority: CertificateAuthority by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
            stage("generate in-memory ca") {
                val keyPair = stage("build ca keypair") { generateKeyPair() }
                val subject = X500Name("CN=Puxiv Local Proxy CA")
                val notBefore = Date(System.currentTimeMillis() - 24L * 60L * 60L * 1000L)
                val notAfter = Date(System.currentTimeMillis() + 3650L * 24L * 60L * 60L * 1000L)
                val builder = JcaX509v3CertificateBuilder(
                    subject,
                    randomSerialNumber(),
                    notBefore,
                    notAfter,
                    subject,
                    keyPair.public,
                )
                builder.addExtension(Extension.basicConstraints, true, BasicConstraints(true))
                builder.addExtension(
                    Extension.keyUsage,
                    true,
                    KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign),
                )
                builder.addExtension(
                    Extension.subjectKeyIdentifier,
                    false,
                    extensionUtils.createSubjectKeyIdentifier(keyPair.public),
                )
                val signer = stage("build ca signer") { buildContentSigner(keyPair.private) }
                val holder = stage("build ca certificate holder") { builder.build(signer) }
                val certificate = stage("convert ca certificate") { convertCertificate(holder) }
                stage("verify in-memory ca certificate") { certificate.verify(certificate.publicKey) }
                CertificateAuthority(privateKey = keyPair.private, certificate = certificate)
            }
        }

        val permissiveTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val extensionUtils by lazy {
            JcaX509ExtensionUtils()
        }

        val clientSslContext: SSLContext by lazy {
            SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<TrustManager>(permissiveTrustManager), SecureRandom())
            }
        }

        fun generateKeyPair(): KeyPair {
            val generator = KeyPairGenerator.getInstance("RSA")
            generator.initialize(2048, secureRandom)
            return generator.generateKeyPair()
        }

        fun randomSerialNumber(): java.math.BigInteger {
            return java.math.BigInteger(128, secureRandom).abs()
        }

        fun isMitmHost(host: String?): Boolean {
            val normalized = normalizeHost(host) ?: return false
            if (normalized in MITM_EXACT_HOSTS) return true
            return MITM_HOST_SUFFIXES.any { suffix ->
                normalized == suffix || normalized.endsWith(".$suffix")
            }
        }

        fun rewriteHost(host: String?): String? {
            val normalized = normalizeHost(host) ?: return null
            return HOST_REWRITES[normalized]
        }

        fun isBlockedHost(host: String?): Boolean {
            val normalized = normalizeHost(host) ?: return false
            if (normalized in BLOCKED_EXACT_HOSTS) return true
            return BLOCKED_HOST_SUFFIXES.any { suffix ->
                normalized == suffix || normalized.endsWith(".$suffix")
            }
        }

        fun normalizeHost(host: String?): String? {
            return host?.trim()?.lowercase(Locale.US)?.removeSuffix(".")?.takeIf { it.isNotEmpty() }
        }

        val bundledBouncyCastleProvider: Provider by lazy {
            BouncyCastleProvider()
        }

        fun ensureBouncyCastle() {
            val existing = Security.getProvider(BOUNCY_CASTLE_PROVIDER)
            if (existing == null || existing.javaClass.name != bundledBouncyCastleProvider.javaClass.name) {
                existing?.let { Security.removeProvider(BOUNCY_CASTLE_PROVIDER) }
                Security.insertProviderAt(bundledBouncyCastleProvider, 1)
            }
        }

        fun convertCertificate(holder: X509CertificateHolder): X509Certificate {
            ensureBouncyCastle()
            val attempts = listOf(
                { JcaX509CertificateConverter().setProvider(bundledBouncyCastleProvider).getCertificate(holder) },
                { JcaX509CertificateConverter().getCertificate(holder) },
            )
            var lastError: Throwable? = null
            attempts.forEach { attempt ->
                try {
                    return attempt()
                } catch (throwable: Throwable) {
                    lastError = throwable
                }
            }
            throw lastError ?: IllegalStateException("Unable to create certificate converter")
        }

        fun buildContentSigner(privateKey: java.security.PrivateKey): ContentSigner {
            ensureBouncyCastle()
            val attempts = listOf(
                { JcaContentSignerBuilder("SHA256withRSA").setProvider(bundledBouncyCastleProvider).build(privateKey) },
                { JcaContentSignerBuilder("SHA256withRSA").build(privateKey) },
                { JcaContentSignerBuilder("SHA256WithRSAEncryption").setProvider(bundledBouncyCastleProvider).build(privateKey) },
                { JcaContentSignerBuilder("SHA256WithRSAEncryption").build(privateKey) },
            )
            var lastError: Throwable? = null
            attempts.forEach { attempt ->
                try {
                    return attempt()
                } catch (throwable: Throwable) {
                    lastError = throwable
                }
            }
            throw lastError ?: IllegalStateException("Unable to create content signer")
        }

        inline fun <T> stage(label: String, block: () -> T): T {
            lastProxyEvent = label
            return try {
                block()
            } catch (throwable: Throwable) {
                throw IllegalStateException(label, throwable)
            }
        }

        const val BOUNCY_CASTLE_PROVIDER = "BC"
        const val TAG = "LocalPixivProxy"

        /**
         * ECH 建链最多尝试次数：第一次用当前 config，TLS 层失败后换一份新 config 再试一次。
         * 再多就是拿同一个网络问题反复打 DoH 了。
         */
        const val MAX_ECH_ATTEMPTS = 2

        /**
         * MITM 上游（在回 200 之前建）的总时间预算。
         * 单个候选仍然给足拨号 + 握手时间，这里只防「一串死 IP 叠起来」把 CONNECT 拖到几十秒。
         */
        const val MITM_UPSTREAM_BUDGET_MILLIS = 25_000L

        @Volatile
        var lastProxyError: String? = null

        @Volatile
        var lastProxyEvent: String? = null

        data class CertificateAuthority(
            val privateKey: PrivateKey,
            val certificate: X509Certificate,
        )
    }
}
