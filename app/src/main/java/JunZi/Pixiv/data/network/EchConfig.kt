package JunZi.Pixiv.data.network

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * `cloudflare-ech.com` 的 ECHConfigList 生命周期管理 —— 唯一持有者。
 *
 * 为什么需要它：Cloudflare 会**轮换** ECH 的公钥，HTTPS RR 的 TTL 只有几分钟。
 * 旧实现把 config 存进 SharedPreferences 并给了一个 24 小时的 TTL，进程内存里更是
 * 永不失效；一旦服务端换了 key，旧 config 会被拒绝（握手里 ECH 解不开内层 ClientHello），
 * 而 Cloudflare 前置域没有可用 SNI 就什么都路由不到 —— 表现就是「链接已重置」。
 *
 * 现在的策略分四层，逐层兜底：
 *  1. **TTL 驱动**：刷新周期 = HTTPS RR 的 TTL（夹在 [MIN_REFRESH_INTERVAL_SECONDS] ~
 *     [MAX_REFRESH_INTERVAL_SECONDS] 之间），到期先刷新再继续用。
 *  2. **运行时定时任务**：进程活着就每隔 [TICK_MILLIS] 检查一次，过期的配置在后台换新，
 *     不用等到某个请求撞墙。
 *  3. **握手失败自救**：[LocalPixivProxy] 建链失败且失败点在 TLS 层时调用
 *     [recoverAfterRejection]，强制重取一份 config 后重试一次。
 *  4. **冷启动按需补**：内存里一份都没有（首次安装 / 缓存被清）时，建链前同步补一次，
 *     预算 [COLD_BUDGET_MILLIS]；补不到就让调用方明确失败，而不是拿无 SNI 去撞墙。
 *
 * 所有网络 IO 都不在锁内长时间持有；同一时刻只有一个线程会真的去查 DoH，
 * 并发请求共享结果。
 */
object EchConfigManager {
    private const val TAG = "PixivEch"
    private const val ECH_PUBLIC_NAME = "cloudflare-ech.com"

    /** DNS 没给 TTL 时的兜底刷新周期。 */
    private const val DEFAULT_REFRESH_INTERVAL_SECONDS = 1_800L

    /** 刷新周期下限：Cloudflare 的 HTTPS RR TTL 一般 300s，再密没有意义。 */
    private const val MIN_REFRESH_INTERVAL_SECONDS = 300L

    /** 刷新周期上限：即使 DNS 给了很大的 TTL 也要定期换，避免长期吃一份可能已被轮换的 key。 */
    private const val MAX_REFRESH_INTERVAL_SECONDS = 3_600L

    /** 持久化恢复的硬上限：超过这个年龄的缓存直接丢掉（进程重启后不宜再信任）。 */
    private const val PERSISTED_MAX_AGE_MILLIS = 6L * 60 * 60 * 1000

    /** 冷启动（内存里没有配置）时，允许请求路径同步等待 DoH 的预算。 */
    private const val COLD_BUDGET_MILLIS = 4_000L

    /** 握手被拒后强制重取的预算。 */
    private const val RECOVER_BUDGET_MILLIS = 5_000L

    /** 常规（DNS 刷新顺带）刷新的预算。 */
    private const val ENSURE_BUDGET_MILLIS = 6_000L

    /** 强制重取的最小间隔：多线程同时握手失败时只打一次 DoH。 */
    private const val FORCE_REFRESH_COOLDOWN_MILLIS = 3_000L

    /** 后台定时任务的检查间隔。 */
    private const val TICK_MILLIS = 120_000L

    /** 一次 ECH 查询的单端点超时，比常规解析短，避免拖住请求线程。 */
    private const val LOOKUP_CONNECT_TIMEOUT_MILLIS = 3_000L
    private const val LOOKUP_READ_TIMEOUT_MILLIS = 4_000L
    private const val LOOKUP_CALL_TIMEOUT_MILLIS = 5_000L

    private data class Entry(
        val config: String,
        val fetchedAtMillis: Long,
        val ttlSeconds: Long,
        val configId: Int?,
        val publicName: String?,
    ) {
        /** 实际刷新周期：DNS TTL 夹在上下限之间。 */
        val refreshAfterSeconds: Long
            get() = ttlSeconds.takeIf { it > 0L }?.coerceIn(
                MIN_REFRESH_INTERVAL_SECONDS,
                MAX_REFRESH_INTERVAL_SECONDS,
            ) ?: DEFAULT_REFRESH_INTERVAL_SECONDS

        fun isDue(now: Long): Boolean {
            val age = now - fetchedAtMillis
            return age < 0L || age >= refreshAfterSeconds * 1000L
        }
    }

    @Volatile
    private var entry: Entry? = null

    /** 每次成功换新 +1；调用方用它在失败后判断「别人是不是已经换过了」。 */
    private val generation = AtomicLong(0L)

    @Volatile
    private var lastAttemptElapsed = 0L

    @Volatile
    private var lastError: String? = null

    @Volatile
    private var prefs: DohPreferences? = null

    /** 串行化「真的去查 DoH」这件事。 */
    private val refreshLock = Any()

    private val stateLock = Any()

    private val refreshPending = AtomicBoolean(false)

    @Volatile
    private var schedulerStarted = false

    private val executor: ScheduledExecutorService by lazy {
        Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "pixiv-ech").apply { isDaemon = true }
        }
    }

    // ---------------------------------------------------------------- 生命周期

    /**
     * 接入持久化。可在任意时机重复调用：只认第一次注入的实例（都是同一份
     * SharedPreferences，等价），内存里还没有配置时顺带恢复一次。
     */
    fun attachPreferences(preferences: DohPreferences) {
        synchronized(stateLock) {
            if (prefs == null) prefs = preferences
            if (entry == null) restoreLocked()
        }
    }

    /** 启动时调用：恢复持久化配置 + 开启运行时定时刷新。 */
    fun install(context: Context) {
        attachPreferences(DohPreferences(context.applicationContext))
        startScheduler()
    }

    // ---------------------------------------------------------------- 对外接口

    /** 当前内存里的 config（可能是陈旧的，但仍是最后一次可用的）；不做任何 IO。 */
    fun cached(): String? = entry?.config

    /** 当前 config 的代际号。 */
    fun generation(): Long = generation.get()

    /**
     * 建链前取一个 config。
     *  - 有缓存：直接返回（若已到期，顺手丢一个后台刷新，不阻塞本次请求）
     *  - 没缓存：同步补一次（预算 [COLD_BUDGET_MILLIS]），补不到返回 null
     */
    fun acquireForRequest(): String? {
        val current = entry
        if (current != null) {
            if (current.isDue(System.currentTimeMillis())) requestRefreshAsync("request-due")
            return current.config
        }
        val refreshed = refresh(
            force = true,
            budgetMillis = COLD_BUDGET_MILLIS,
            primary = null,
            reason = "cold-start",
        )
        return if (refreshed) entry?.config else null
    }

    /**
     * 握手被服务端拒绝后调用：换一份新 config。
     *
     * 返回比 [observedGeneration] 更新的 config（说明确实换到了新的）；拿不到返回 null，
     * 调用方就别再重试同一条路了。
     */
    fun recoverAfterRejection(observedGeneration: Long): String? {
        val current = entry
        // 别的线程在本次失败之后已经换过新配置：直接用，不必再打一次 DoH。
        if (current != null && generation.get() != observedGeneration) return current.config
        val refreshed = refresh(
            force = true,
            budgetMillis = RECOVER_BUDGET_MILLIS,
            primary = null,
            reason = "ech-rejected",
        )
        if (!refreshed) return null
        val renewed = entry ?: return null
        return renewed.config.takeIf { generation.get() != observedGeneration }
    }

    /**
     * 确保配置在有效期内（到期 / 缺失才真的去查）。
     * [primary] 给 DNS 刷新流程复用已经探测成功的端点，省一次探测。
     */
    fun ensureFresh(primary: DohClient? = null): Boolean {
        val current = entry
        if (current != null && !current.isDue(System.currentTimeMillis())) return false
        return refresh(
            force = current == null,
            budgetMillis = ENSURE_BUDGET_MILLIS,
            primary = primary,
            reason = "ensure",
        )
    }

    /** 后台发起一次「到期才刷新」的检查（非阻塞）。 */
    fun requestRefresh(reason: String) {
        if (!schedulerStarted) startScheduler()
        requestRefreshAsync(reason)
    }

    /** 彻底作废当前配置（切换 DoH 端点、诊断重置等）。 */
    fun invalidate(reason: String) {
        synchronized(stateLock) {
            entry = null
            lastError = null
            prefs?.echPayload = null
        }
        lastAttemptElapsed = 0L
        Log.i(TAG, "ECH config invalidated ($reason)")
    }

    /** 状态描述，供诊断日志 / 设置页展示。 */
    fun describe(): String {
        val current = entry ?: return "未缓存（下一次建链前会现查）"
        val ageSeconds = ((System.currentTimeMillis() - current.fetchedAtMillis) / 1000L).coerceAtLeast(0L)
        val state = if (current.isDue(System.currentTimeMillis())) "待刷新" else "有效"
        val id = current.configId?.takeIf { it >= 0 }?.toString() ?: "?"
        return "config_id=$id ${state}，已缓存 ${ageSeconds}s / 周期 ${current.refreshAfterSeconds}s" +
            (lastError?.let { "，上次错误：$it" } ?: "")
    }

    // ---------------------------------------------------------------- 内部实现

    private fun startScheduler() {
        if (schedulerStarted) return
        synchronized(stateLock) {
            if (schedulerStarted) return
            schedulerStarted = true
            runCatching {
                executor.scheduleWithFixedDelay(
                    { runCatching { onTick() }.onFailure { Log.w(TAG, "ECH tick failed", it) } },
                    TICK_MILLIS,
                    TICK_MILLIS,
                    TimeUnit.MILLISECONDS,
                )
            }.onFailure {
                schedulerStarted = false
                Log.w(TAG, "unable to start ECH scheduler", it)
            }
        }
    }

    private fun onTick() {
        val current = entry
        val due = current == null || current.isDue(System.currentTimeMillis())
        if (!due) return
        refresh(
            force = current == null,
            budgetMillis = ENSURE_BUDGET_MILLIS,
            primary = null,
            reason = "tick",
        )
    }

    private fun requestRefreshAsync(reason: String) {
        if (!refreshPending.compareAndSet(false, true)) return
        val submitted = runCatching {
            executor.execute {
                try {
                    val current = entry
                    if (current == null || current.isDue(System.currentTimeMillis())) {
                        refresh(
                            force = current == null,
                            budgetMillis = ENSURE_BUDGET_MILLIS,
                            primary = null,
                            reason = reason,
                        )
                    }
                } catch (throwable: Throwable) {
                    Log.w(TAG, "background ECH refresh failed ($reason)", throwable)
                } finally {
                    refreshPending.set(false)
                }
            }
            true
        }.getOrDefault(false)
        if (!submitted) refreshPending.set(false)
    }

    /**
     * 真正去查 DoH 的地方。返回 true = 拿到了一份新的 config。
     *
     * 双检 + 串行：并发请求只在第一个线程上真的发查询，其余线程拿到的要么是
     * 刚刷新的结果，要么是冷却期内的空转（返回 false，不阻塞）。
     */
    private fun refresh(
        force: Boolean,
        budgetMillis: Long,
        primary: DohClient?,
        reason: String,
    ): Boolean {
        if (!force) {
            val current = entry
            if (current != null && !current.isDue(System.currentTimeMillis())) return false
        }
        synchronized(refreshLock) {
            val now = System.currentTimeMillis()
            val current = entry
            if (!force && current != null && !current.isDue(now)) return false

            val elapsed = SystemClock.elapsedRealtime()
            if (lastAttemptElapsed > 0L && elapsed - lastAttemptElapsed < FORCE_REFRESH_COOLDOWN_MILLIS) {
                // 冷却中：不管是到期刷新还是失败自救，都不再打一次 DoH。
                return false
            }
            lastAttemptElapsed = elapsed

            val lookup = fetch(primary, budgetMillis)
            if (lookup == null) {
                lastError = "DoH 未返回可用 ECH config"
                Log.w(TAG, "ECH config refresh failed ($reason)")
                return false
            }
            store(lookup, reason)
            return true
        }
    }

    private fun fetch(primary: DohClient?, budgetMillis: Long): EchLookup? {
        val started = SystemClock.elapsedRealtime()
        if (primary != null) {
            val lookup = runCatching { primary.resolveEchRecord(ECH_PUBLIC_NAME) }.getOrNull()
            if (lookup != null) return lookup
        }
        for (endpoint in DohRoute.candidates(prefs)) {
            if (SystemClock.elapsedRealtime() - started > budgetMillis) break
            val lookup = runCatching {
                DohClient(
                    endpoint = endpoint,
                    connectTimeoutMillis = LOOKUP_CONNECT_TIMEOUT_MILLIS,
                    readTimeoutMillis = LOOKUP_READ_TIMEOUT_MILLIS,
                    callTimeoutMillis = LOOKUP_CALL_TIMEOUT_MILLIS,
                ).resolveEchRecord(ECH_PUBLIC_NAME)
            }.getOrNull() ?: continue
            if (!DnsWire.isValidEchConfigList(lookup.configB64)) continue
            DohRoute.recordSuccess(prefs, endpoint)
            return lookup
        }
        return null
    }

    private fun store(lookup: EchLookup, reason: String) {
        val now = System.currentTimeMillis()
        val previous = entry
        val next = Entry(
            config = lookup.configB64,
            fetchedAtMillis = now,
            ttlSeconds = lookup.ttlSeconds,
            configId = lookup.configId,
            publicName = lookup.publicName,
        )
        synchronized(stateLock) {
            entry = next
            lastError = null
            prefs?.echPayload = EchConfigPayload(
                config = next.config,
                savedAt = now,
                ttlSeconds = next.refreshAfterSeconds,
            )
        }
        generation.incrementAndGet()
        val rotation = when {
            previous == null -> "first"
            previous.configId != next.configId -> "rotated ${previous.configId}->${next.configId}"
            previous.config == next.config -> "same"
            else -> "updated"
        }
        Log.i(
            TAG,
            "ECH config ready ($reason): config_id=${next.configId ?: -1} " +
                "public_name=${next.publicName ?: "?"} ttl=${lookup.ttlSeconds}s " +
                "refresh=${next.refreshAfterSeconds}s ($rotation)",
        )
    }

    private fun restoreLocked() {
        val payload = prefs?.echPayload ?: return
        val age = System.currentTimeMillis() - payload.savedAt
        if (age < -60_000L || age > PERSISTED_MAX_AGE_MILLIS) {
            Log.i(TAG, "drop persisted ECH config (age=${age / 1000L}s)")
            prefs?.echPayload = null
            return
        }
        entry = Entry(
            config = payload.config,
            fetchedAtMillis = payload.savedAt,
            ttlSeconds = payload.ttlSeconds,
            configId = DnsWire.echConfigId(payload.config),
            publicName = DnsWire.echPublicName(payload.config),
        )
        Log.i(TAG, "restored ECH config (age=${age / 1000L}s, ttl=${payload.ttlSeconds}s)")
        // 恢复出来的配置通常已经过了刷新周期：立刻在后台换一份，不阻塞启动。
        if (entry?.isDue(System.currentTimeMillis()) == true) requestRefreshAsync("restored-stale")
    }
}
