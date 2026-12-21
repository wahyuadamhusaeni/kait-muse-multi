package id.kakait.musemulti.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Warna kartu yang bisa dipilih pengguna. Nilai disimpan sebagai indeks. */
object CardColors {
    val names = listOf(
        "Indigo", "Teal", "Rose", "Biru",
        "Ungu", "Amber", "Hijau", "Coral"
    )
    // ARGB, warna aksen modern untuk avatar dan kartu akun
    val argb = listOf(
        0xFF5B5BD6, 0xFF0E9594, 0xFFE56399, 0xFF3E8EDE,
        0xFF8E6BC8, 0xFFF0A020, 0xFF4CAF50, 0xFFFF7A59
    )
    fun argbAt(index: Int): Long = argb[((index % argb.size) + argb.size) % argb.size]
}

/** Kuota langganan satu akun, hasil sinkron dari sesi muse.ai. */
data class QuotaInfo(
    val planName: String = "",
    val weeklyUsedPercent: Int? = null,
    val weeklyResetText: String = "",
    val additionalUsedPercent: Int? = null,
    val additionalLeftText: String = "",
    val additionalPermanent: Boolean = false,
    val unlimited: Boolean = false,
    val syncedAtMillis: Long = 0L
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("planName", planName)
        weeklyUsedPercent?.let { put("weeklyUsedPercent", it) }
        put("weeklyResetText", weeklyResetText)
        additionalUsedPercent?.let { put("additionalUsedPercent", it) }
        put("additionalLeftText", additionalLeftText)
        put("additionalPermanent", additionalPermanent)
        put("unlimited", unlimited)
        put("syncedAtMillis", syncedAtMillis)
    }

    companion object {
        fun fromJson(o: JSONObject): QuotaInfo = QuotaInfo(
            planName = o.optString("planName"),
            weeklyUsedPercent = if (o.has("weeklyUsedPercent")) o.optInt("weeklyUsedPercent") else null,
            weeklyResetText = o.optString("weeklyResetText"),
            additionalUsedPercent = if (o.has("additionalUsedPercent")) o.optInt("additionalUsedPercent") else null,
            additionalLeftText = o.optString("additionalLeftText"),
            additionalPermanent = o.optBoolean("additionalPermanent"),
            unlimited = o.optBoolean("unlimited"),
            syncedAtMillis = o.optLong("syncedAtMillis")
        )

        /** Parse payload JSON dari bridge JavaScript. Null bila tidak valid. */
        fun parseBridgePayload(raw: String): QuotaInfo? = runCatching {
            val o = JSONObject(raw)
            val q = fromJson(o).copy(syncedAtMillis = System.currentTimeMillis())
            if (!q.unlimited && q.weeklyUsedPercent == null && q.additionalUsedPercent == null) null else q
        }.getOrNull()
    }
}

/** Satu profil akun Muse. Sesi login hidup di profil WebView, bukan di sini. */
data class AccountProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val colorIndex: Int = 0,
    val avatarPath: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val detectedName: String = "",
    val quota: QuotaInfo? = null,
    val unreadCount: Int = 0,
    val pendingApprovals: Int = 0,
    val vmState: String = "",
    val vmName: String = "",
    val sessionExpired: Boolean = false,
    val quotaStale: Boolean = false,
    val scheduledTasks: List<String> = emptyList(),
    val lastUrl: String = ""
) {
    /** Nama profil WebView yang mengisolasi cookies dan storage akun ini. */
    val webProfileName: String get() = "kait_$id"

    fun toJson(includeRuntime: Boolean = true): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("colorIndex", colorIndex)
        avatarPath?.let { put("avatarPath", it) }
        put("createdAtMillis", createdAtMillis)
        if (includeRuntime) {
            put("detectedName", detectedName)
            quota?.let { put("quota", it.toJson()) }
            put("unreadCount", unreadCount)
            put("pendingApprovals", pendingApprovals)
            put("vmState", vmState)
            put("vmName", vmName)
            put("sessionExpired", sessionExpired)
            put("quotaStale", quotaStale)
            put("scheduledTasks", JSONArray(scheduledTasks))
            put("lastUrl", lastUrl)
        }
    }

    companion object {
        /** True hanya untuk URL https di domain muse.ai atau subdomainnya. */
        fun isMuseUrl(url: String): Boolean {
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return false
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443) &&
                (host == "muse.ai" || host.endsWith(".muse.ai"))
        }

        fun fromJson(o: JSONObject): AccountProfile = AccountProfile(
            id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
            name = o.optString("name").ifBlank { "Akun" },
            colorIndex = o.optInt("colorIndex"),
            avatarPath = o.optString("avatarPath").ifBlank { null },
            createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
            detectedName = o.optString("detectedName"),
            quota = o.optJSONObject("quota")?.let { QuotaInfo.fromJson(it) },
            unreadCount = o.optInt("unreadCount"),
            pendingApprovals = o.optInt("pendingApprovals"),
            vmState = o.optString("vmState"),
            vmName = o.optString("vmName"),
            sessionExpired = o.optBoolean("sessionExpired"),
            quotaStale = o.optBoolean("quotaStale"),
            scheduledTasks = o.optJSONArray("scheduledTasks")?.let { arr ->
                List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
            } ?: emptyList(),
            lastUrl = o.optString("lastUrl")
        )
    }
}

/** Hasil ekspor daftar profil. Sengaja tanpa sesi, cookies, dan avatar biner. */
object ProfileTransfer {
    const val FORMAT = "kait-muse-multi/profiles"
    const val VERSION = 1

    fun exportJson(profiles: List<AccountProfile>): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", VERSION)
        put("exportedAtMillis", System.currentTimeMillis())
        put("profiles", JSONArray().apply {
            profiles.forEach { p ->
                put(JSONObject().apply {
                    put("name", p.name)
                    put("colorIndex", p.colorIndex)
                })
            }
        })
    }.toString(2)

    /** Impor selalu membuat id baru supaya tidak menimpa sesi profil lama. */
    fun importJson(raw: String): List<AccountProfile> {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "Format file tidak dikenal" }
        require(root.optInt("version", VERSION) <= VERSION) { "Versi file belum didukung" }
        val arr = root.optJSONArray("profiles") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AccountProfile(
                name = o.optString("name").trim().take(48).ifBlank { "Akun ${i + 1}" },
                colorIndex = o.optInt("colorIndex", i)
            )
        }
    }
}
