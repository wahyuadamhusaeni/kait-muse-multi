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

    /** Progres muat halaman per akun, 0 sampai 100. */
    val pageProgress = androidx.compose.runtime.mutableStateMapOf<String, Int>()

    /** Pesan error halaman per akun, null bila sehat. */
    val pageErrors = androidx.compose.runtime.mutableStateMapOf<String, String?>()

    /** Naik saat WebView harus dibuat ulang, misalnya renderer mati. */
    var workspaceEpoch by mutableStateOf(0)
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
        if (openAccountId == id) closeWorkspace()
        pool.resetSession(profile)
        profile.avatarPath?.let { runCatching { File(it).delete() } }
        profiles.removeAll { it.id == id }
        if (openAccountId == id) openAccountId = null
        persist()
    }

    fun resetSession(id: String) {
        val profile = profile(id) ?: return
        if (openAccountId == id) closeWorkspace()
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
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, bounds)
            }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                val bitmap = BitmapFactory.decodeStream(input, null, options)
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
        if (profile(id) == null) return
        // WebView sengaja TIDAK dibuat di sini. Pembuatan dan loadUrl
        // terjadi di AndroidView workspace dengan context Activity,
        // supaya halaman tidak selesai dimuat di luar layar lalu
        // tampil blank putih seperti bug v0.1.0.
        pool.markAllInactive()
        pool.protectedAccountId = id
        pageErrors[id] = null
        openAccountId = id
        update(id) { it.copy(unreadCount = 0) }
    }

    fun closeWorkspace() {
        pool.setActive(openAccountId, false)
        pool.protectedAccountId = null
        pool.flushCookies()
        openAccountId = null
    }

    fun syncQuota(id: String) {
        val profile = profile(id) ?: return
        quotaSyncingId = id
        pool.syncQuota(profile, manual = true) {
            if (quotaSyncingId == id) quotaSyncingId = null
        }
    }

    fun syncAllQuotas() {
        // Berurutan, bukan sekaligus, supaya tidak membuat banyak
        // WebView latar yang saling mengusir dari kolam hangat.
        val queue = profiles.toList()
        if (queue.isEmpty()) return
        toast = "Sinkron kuota ${queue.size} akun dimulai."
        fun next(index: Int) {
            if (index >= queue.size) {
                quotaSyncingId = null
                return
            }
            quotaSyncingId = queue[index].id
            pool.syncQuota(queue[index], manual = false) { next(index + 1) }
        }
        next(0)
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
        if (AccountProfile.isMuseUrl(url) && profile(accountId)?.lastUrl != url) {
            update(accountId) { it.copy(lastUrl = url) }
        }
    }

    override fun onPageProgress(accountId: String, progress: Int) {
        if (pageProgress[accountId] != progress) {
            pageProgress[accountId] = progress
        }
    }

    override fun onPageError(accountId: String, message: String?) {
        if (pageErrors[accountId] != message) {
            pageErrors[accountId] = message
        }
    }

    override fun onRendererGone(accountId: String) {
        pageErrors[accountId] =
            "Mesin halaman berhenti, mungkin kehabisan memori. Halaman dibuat ulang."
        if (accountId == openAccountId) workspaceEpoch++
    }

    override fun onMessage(accountId: String, text: String) {
        toast = text
    }
}
