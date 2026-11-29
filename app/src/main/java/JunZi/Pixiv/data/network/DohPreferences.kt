package JunZi.Pixiv.data.network

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

/**
 * ECH config 的持久化载荷。
 *
 * [ttlSeconds] 来自 cloudflare-ech.com 的 HTTPS RR —— 刷新节奏跟着 DNS 走，
 * 不再用「自己拍一个 24 小时」这种会直接把过期 key 留在本地的做法。
 */
data class EchConfigPayload(
    val config: String,
    val savedAt: Long,
    val ttlSeconds: Long,
)

/**
 * DoH 链路的持久化状态：
 *   - 用户在设置页选择的端点（auto = 按顺序自动）
 *   - 自动模式下上次成功的端点（下次直接先用它，失效再按序重试）
 *   - ECH config（带写入时间与 DNS TTL，过期判定交给 [EchConfigManager]）
 *   - 各域名解析结果（带 TTL，失效后由 [PixivDnsResolver] 重查）
 */
class DohPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    /** 设置页选择：[DohEndpoints.AUTO] 或具体 URL。 */
    var selectedEndpoint: String
        get() = preferences.getString(KEY_SELECTED, DohEndpoints.AUTO) ?: DohEndpoints.AUTO
        set(value) = preferences.edit { putString(KEY_SELECTED, value) }

    /** 用户手动输入的自定义 DoH 端点（用于在列表里回显）。 */
    var customEndpoint: String?
        get() = preferences.getString(KEY_CUSTOM, null)?.takeIf { it.isNotBlank() }
        set(value) = preferences.edit {
            if (value.isNullOrBlank()) remove(KEY_CUSTOM) else putString(KEY_CUSTOM, value)
        }

    /** 自动模式下上次成功的端点；为 null 表示还没有成功记录。 */
    var workingEndpoint: String?
        get() = preferences.getString(KEY_WORKING, null)?.takeIf { it.isNotBlank() }
        set(value) = preferences.edit {
            if (value == null) remove(KEY_WORKING) else putString(KEY_WORKING, value)
        }

    /** 上次成功解析的域名 -> IP 列表。 */
    var resolvedHosts: Map<String, List<String>>
        get() {
            val raw = preferences.getString(KEY_RESOLVED, null) ?: return emptyMap()
            return runCatching {
                gson.fromJson(raw, ResolvedPayload::class.java).hosts
            }.getOrDefault(emptyMap())
        }
        set(value) {
            val payload = ResolvedPayload(hosts = value, savedAt = System.currentTimeMillis())
            preferences.edit { putString(KEY_RESOLVED, gson.toJson(payload)) }
        }

    /** 上次解析结果的保存时间。 */
    val resolvedSavedAt: Long
        get() {
            val raw = preferences.getString(KEY_RESOLVED, null) ?: return 0L
            return runCatching { gson.fromJson(raw, ResolvedPayload::class.java).savedAt }.getOrDefault(0L)
        }

    /**
     * cloudflare-ech.com 的 ECHConfigList（base64）+ 写入时间 + DNS TTL。
     * null = 没有缓存或缓存已不可用（格式非法）。
     *
     * 注意：这里只负责「存」和基本合法性，**是否该刷新由 [EchConfigManager] 判断**。
     * 旧版本的 24 小时硬 TTL 就是过期 key 被继续使用的根源，已经移除。
     */
    var echPayload: EchConfigPayload?
        get() {
            val raw = preferences.getString(KEY_ECH, null)?.takeIf { it.isNotBlank() } ?: return null
            val savedAt = preferences.getLong(KEY_ECH_SAVED_AT, 0L)
            if (savedAt <= 0L) return null
            if (!DnsWire.isValidEchConfigList(raw)) return null
            val ttl = preferences.getLong(KEY_ECH_TTL, 0L).takeIf { it > 0L } ?: DEFAULT_ECH_TTL_SECONDS
            return EchConfigPayload(config = raw, savedAt = savedAt, ttlSeconds = ttl)
        }
        set(value) = preferences.edit {
            if (value == null) {
                remove(KEY_ECH)
                remove(KEY_ECH_SAVED_AT)
                remove(KEY_ECH_TTL)
            } else {
                putString(KEY_ECH, value.config)
                putLong(KEY_ECH_SAVED_AT, value.savedAt)
                putLong(KEY_ECH_TTL, value.ttlSeconds)
            }
        }

    private data class ResolvedPayload(
        val hosts: Map<String, List<String>> = emptyMap(),
        val savedAt: Long = 0L,
    )

    private companion object {
        const val PREF_NAME = "puxiv_doh"
        const val KEY_SELECTED = "selected_endpoint"
        const val KEY_WORKING = "working_endpoint"
        const val KEY_CUSTOM = "custom_endpoint"
        const val KEY_RESOLVED = "resolved_hosts"
        const val KEY_ECH = "ech_config_b64"
        const val KEY_ECH_SAVED_AT = "ech_saved_at"
        const val KEY_ECH_TTL = "ech_ttl_s"

        /** 旧版本只写过 b64 + 时间戳，没有 TTL；迁移时按一个保守的小值处理，尽快换新。 */
        const val DEFAULT_ECH_TTL_SECONDS = 300L
    }
}
