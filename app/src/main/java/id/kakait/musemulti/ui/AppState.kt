package id.kakait.musemulti.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.AccountStore
import id.kakait.musemulti.data.QuotaInfo
import id.kakait.musemulti.data.SettingsStore
import id.kakait.musemulti.web.Notifier
import id.kakait.musemulti.web.PageEvents
import id.kakait.musemulti.web.WebPool
import java.io.File

/**
 * Keadaan aplikasi dan jembatan antara halaman WebView dengan UI.
 * Semua perubahan profil disimpan ke AccountStore.
 */
class AppState(private val context: Context) : PageEvents {
    private val appContext = context.applicationContext
    private val store = AccountStore(appContext)
    val settings = SettingsStore(appContext)

    val profiles = mutableStateListOf<AccountProfile>().apply { addAll(store.load()) }

    var openAccountId by mutableStateOf<String?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
    var quotaSyncingId by mutableStateOf<String?>(null)
        private set

    val pool = WebPool(appContext, this)

    fun profile(id: String?): AccountProfile? = profiles.firstOrNull { it.id == id }

    private fun persist() = store.save(profiles.toList())

    private fun update(id: String, transform: (AccountProfile) -> AccountProfile) {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return
        profiles[index] = transform(profiles[index])
        persist()
    }

    // ---------- CRUD profil ----------
    fun addProfile(name: String, colorIndex: Int): AccountProfile {
        val profile = AccountProfile(
            name = name.ifBlank { "Akun ${profiles.size + 1}" },
            colorIndex = colorIndex
        )
        profiles.add(profile)
        persist()
        return profile
    }

    fun renameProfile(id: String, name: String) {
        if (name.isBlank()) return
        update(id) { it.copy(name = name.trim()) }
    }

    fun setColor(id: String, colorIndex: Int) = update(id) { it.copy(colorIndex = colorIndex) }

    fun deleteProfile(id: String) {
        val profile = profile(id) ?: return
        pool.resetSession(profile)
        profile.avatarPath?.let { runCatching { File(it).delete() } }
        profiles.removeAll { it.id == id }
        if (openAccountId == id) openAccountId = null
        persist()
    }

    fun resetSession(id: String) {
        val profile = profile(id) ?: return
        pool.resetSession(profile)
        update(id) {
            it.copy(
                detectedName = "", quota = null, unreadCount = 0,
                pendingApprovals = 0, vmState = "", vmName = "",
                sessionExpired = false, scheduledTasks = emptyList(), lastUrl = ""
            )
        }
        toast = "Sesi ${profile.name} direset. Silakan login lagi."
    }

    fun importProfiles(imported: List<AccountProfile>) {
        profiles.addAll(imported)
        persist()
        toast = "${imported.size} profil diimpor. Login ulang di tiap profil."
    }

    // ---------- avatar ----------
    fun setAvatarFromUri(id: String, uri: Uri) {
        runCatching {
            val dir = File(appContext.filesDir, "avatars").apply { mkdirs() }
            val target = File(dir, "$id.jpg")
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                val bitmap = BitmapFactory.decodeStream(input)
                    ?: throw IllegalStateException("Gambar tidak terbaca")
                val scaled = scaleDown(bitmap, 512)
                target.outputStream().use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
            } ?: throw IllegalStateException("Gambar tidak bisa dibuka")
            update(id) { it.copy(avatarPath = target.absolutePath) }
            toast = "Avatar diperbarui."
        }.onFailure { toast = "Gagal memasang avatar: ${it.message}" }
    }

    private fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = maxOf(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / largest
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    // ---------- buka dan tutup workspace ----------
    fun openAccount(id: String) {
        openAccountId = id
        pool.markAllInactive()
        profile(id)?.let { pool.obtain(it) }
        pool.setActive(id, true)
        update(id) { it.copy(unreadCount = 0) }
    }

    fun closeWorkspace() {
        pool.setActive(openAccountId, false)
        openAccountId = null
    }

    fun syncQuota(id: String) {
        val profile = profile(id) ?: return
        quotaSyncingId = id
        pool.syncQuota(profile, manual = true)
    }

    fun syncAllQuotas() {
        profiles.forEach { pool.syncQuota(it, manual = false) }
        toast = "Sinkron kuota semua akun dimulai."
    }

    fun freeRam(id: String) {
        pool.freeRam(id)
        toast = "RAM ${profile(id)?.name ?: "akun"} dibebaskan, sesi tetap login."
    }

    fun freeAllRam() {
        pool.freeAllRam()
        toast = "Semua WebView dibebaskan dari RAM, sesi tetap login."
    }

    // ---------- PageEvents ----------
    override fun onQuota(accountId: String, payloadJson: String, manual: Boolean) {
        val quota = QuotaInfo.parseBridgePayload(payloadJson)
        if (quotaSyncingId == accountId) quotaSyncingId = null
        if (quota != null) {
            update(accountId) { it.copy(quota = quota, sessionExpired = false) }
            if (manual) toast = "Kuota ${profile(accountId)?.name} diperbarui."
        }
    }

    override fun onQuotaFailed(accountId: String) {
        if (quotaSyncingId == accountId) quotaSyncingId = null
        toast = "Kuota ${profile(accountId)?.name} belum terbaca. " +
            "Pastikan sudah login, lalu coba lagi."
    }

    override fun onIdentity(accountId: String, name: String) {
        if (profile(accountId)?.detectedName != name) {
            update(accountId) { it.copy(detectedName = name) }
        }
    }

    override fun onUnread(accountId: String, delta: Int) {
        if (accountId == openAccountId) return
        update(accountId) { it.copy(unreadCount = it.unreadCount + delta) }
        val profile = profile(accountId) ?: return
        if (settings.notificationsEnabled) {
            Notifier.notifyUnread(appContext, accountId, profile.name, profile.unreadCount)
        }
    }

    override fun onApprovals(accountId: String, count: Int) {
        val before = profile(accountId)?.pendingApprovals ?: 0
        if (before == count) return
        update(accountId) { it.copy(pendingApprovals = count) }
        if (count > before && settings.notificationsEnabled) {
            Notifier.notifyApprovals(
                appContext, accountId, profile(accountId)?.name ?: "Akun", count
            )
        }
    }

    override fun onScheduledTasks(accountId: String, tasks: List<String>) {
        if (profile(accountId)?.scheduledTasks != tasks) {
            update(accountId) { it.copy(scheduledTasks = tasks) }
        }
    }

    override fun onSession(
        accountId: String, vmState: String, vmName: String, expired: Boolean
    ) {
        val current = profile(accountId) ?: return
        if (current.vmState == vmState && current.vmName == vmName &&
            current.sessionExpired == expired
        ) return
        update(accountId) {
            it.copy(
                vmState = if (vmState.isNotBlank()) vmState else it.vmState,
                vmName = if (vmName.isNotBlank()) vmName else it.vmName,
                sessionExpired = expired
            )
        }
    }

    override fun onUrlChanged(accountId: String, url: String) {
        if (url.contains("muse.ai") && profile(accountId)?.lastUrl != url) {
            update(accountId) { it.copy(lastUrl = url) }
        }
    }
}
