package id.kakait.musemulti.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.AccountStore
import id.kakait.musemulti.data.QuotaInfo
import id.kakait.musemulti.data.SettingsStore
import id.kakait.musemulti.web.Notifier
import id.kakait.musemulti.web.PageEvents
import id.kakait.musemulti.web.WebPool
import id.kakait.musemulti.web.profilesAvailable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Satu balasan grup yang belum atau sudah selesai. Immutable supaya recompose rapi. */
data class GroupMessage(
    val id: String,
    val accountId: String,
    val accountName: String,
    val colorIndex: Int,
    val text: String,
    val pending: Boolean,
    val failed: Boolean = false,
    val baselineReply: String = "",
    val stablePolls: Int = 0
)

/** State tab Grup yang hidup selama proses aplikasi, jadi tidak hilang saat pindah tab. */
class GroupState {
    val selected = mutableStateMapOf<String, Boolean>()
    val messages = mutableStateListOf<GroupMessage>()
    var prompt by mutableStateOf("")
    var sending by mutableStateOf(false)
}

/**
 * Keadaan aplikasi dan jembatan antara halaman WebView dengan UI.
 * Semua perubahan profil disimpan ke AccountStore.
 */
class AppState(private val context: Context) : PageEvents {
    private val appContext = context.applicationContext
    private val store = AccountStore(appContext)
    val settings = SettingsStore(appContext)

    val profiles = mutableStateListOf<AccountProfile>().apply { addAll(store.load()) }

    /** True bila WebView mendukung profil terpisah untuk banyak akun. */
    val canIsolateProfiles: Boolean = profilesAvailable()

    var openAccountId by mutableStateOf<String?>(null)
        private set
    var toast by mutableStateOf<String?>(null)
    var syncingAll by mutableStateOf(false)
        private set

    /** Status sinkron per akun, supaya beberapa kartu bisa tampil sinkron bersamaan. */
    val quotaSyncing = mutableStateMapOf<String, Boolean>()

    /** Progres muat halaman per akun, 0 sampai 100. */
    val pageProgress = androidx.compose.runtime.mutableStateMapOf<String, Int>()

    /** Pesan error halaman per akun, null bila sehat. */
    val pageErrors = androidx.compose.runtime.mutableStateMapOf<String, String?>()

    /** Naik saat WebView harus dibuat ulang, misalnya renderer mati. */
    var workspaceEpoch by mutableStateOf(0)
        private set

    var themeMode by mutableStateOf(parseThemeMode(settings.themeMode))
        private set

    val group = GroupState()

    /** Naik setiap sesi Grup baru atau saat dihentikan, mencegah poll lama menimpa sesi baru. */
    private var groupGeneration = 0

    val pool = WebPool(context, this)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    init {
        retryPendingDeletes()
    }

    private fun parseThemeMode(raw: String): ThemeMode =
        runCatching { ThemeMode.valueOf(raw) }.getOrDefault(ThemeMode.SYSTEM)

    fun changeThemeMode(mode: ThemeMode) {
        themeMode = mode
        settings.themeMode = mode.name
    }

    fun profile(id: String?): AccountProfile? = profiles.firstOrNull { it.id == id }

    private fun persist() = store.save(profiles.toList())

    private fun update(id: String, transform: (AccountProfile) -> AccountProfile) {
        val index = profiles.indexOfFirst { it.id == id }
        if (index < 0) return
        profiles[index] = transform(profiles[index])
        persist()
    }

    // ---------- CRUD profil ----------
    fun addProfile(name: String, colorIndex: Int): AccountProfile? {
        if (!canIsolateProfiles && profiles.isNotEmpty()) {
            toast = "WebView di perangkat ini belum mendukung profil terpisah. " +
                "Perbarui Android System WebView untuk memakai lebih dari satu akun."
            return null
        }
        val profile = AccountProfile(
            name = name.trim().take(48).ifBlank { "Akun ${profiles.size + 1}" },
            colorIndex = colorIndex
        )
        profiles.add(profile)
        persist()
        return profile
    }

    fun renameProfile(id: String, name: String) {
        if (name.isBlank()) return
        update(id) { it.copy(name = name.trim().take(48)) }
    }

    fun setColor(id: String, colorIndex: Int) = update(id) { it.copy(colorIndex = colorIndex) }

    fun deleteProfile(id: String) {
        val profile = profile(id) ?: return
        if (openAccountId == id) closeWorkspace()
        val needsRetry = pool.resetSession(profile)
        if (needsRetry) {
            settings.pendingProfileDeletes = settings.pendingProfileDeletes + profile.webProfileName
        }
        profile.avatarPath?.let { runCatching { File(it).delete() } }
        profiles.removeAll { it.id == id }
        pageProgress.remove(id)
        pageErrors.remove(id)
        quotaSyncing.remove(id)
        group.selected.remove(id)
        group.messages.removeAll { it.accountId == id }
        persist()
    }

    fun resetSession(id: String) {
        val profile = profile(id) ?: return
        if (openAccountId == id) closeWorkspace()
        val needsRetry = pool.resetSession(profile)
        if (needsRetry) {
            settings.pendingProfileDeletes = settings.pendingProfileDeletes + profile.webProfileName
        }
        update(id) {
            it.copy(
                detectedName = "", quota = null, unreadCount = 0,
                pendingApprovals = 0, vmState = "", vmName = "",
                sessionExpired = false, quotaStale = false, scheduledTasks = emptyList(), lastUrl = ""
            )
        }
        toast = "Sesi ${profile.name} direset. Silakan login lagi."
    }

    fun importProfiles(imported: List<AccountProfile>) {
        if (imported.isEmpty()) {
            toast = "File tidak berisi profil."
            return
        }
        val room = if (canIsolateProfiles) imported.size else maxOf(0, 1 - profiles.size)
        val accepted = if (canIsolateProfiles) imported else imported.take(room)
        if (accepted.isEmpty()) {
            toast = "WebView di perangkat ini belum mendukung profil terpisah."
            return
        }
        profiles.addAll(accepted)
        persist()
        toast = if (accepted.size < imported.size) {
            "${accepted.size} profil diimpor. Sisanya dilewati karena WebView belum mendukung banyak profil."
        } else {
            "${accepted.size} profil diimpor. Login ulang di tiap profil."
        }
    }

    fun retryPendingDeletes() {
        val active = profiles.map { it.webProfileName }.toSet()
        val remaining = pool.retryPendingDeletes(settings.pendingProfileDeletes, active)
        if (remaining != settings.pendingProfileDeletes) settings.pendingProfileDeletes = remaining
    }

    // ---------- avatar ----------
    fun setAvatarFromUri(id: String, uri: Uri) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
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
                    target.absolutePath
                }
            }
            result.onSuccess { path ->
                update(id) { it.copy(avatarPath = path) }
                toast = "Avatar diperbarui."
            }.onFailure { toast = "Gagal memasang avatar: ${it.message}" }
        }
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
        if (quotaSyncing[id] == true) return
        val profile = profile(id) ?: return
        quotaSyncing[id] = true
        pool.syncQuota(profile, manual = true) {
            quotaSyncing.remove(id)
        }
    }

    fun syncAllQuotas() {
        if (syncingAll) return
        val queue = profiles.toList()
        if (queue.isEmpty()) {
            toast = "Belum ada akun untuk disinkronkan."
            return
        }
        // Berurutan, bukan sekaligus, supaya tidak membuat banyak
        // WebView latar yang saling mengusir dari kolam hangat.
        syncingAll = true
        toast = "Menyinkronkan kuota ${queue.size} akun..."
        fun next(index: Int) {
            if (index >= queue.size) {
                syncingAll = false
                toast = "Sinkron kuota selesai."
                return
            }
            val current = profile(queue[index].id)
            if (current == null) {
                next(index + 1)
                return
            }
            quotaSyncing[current.id] = true
            pool.syncQuota(current, manual = false) {
                quotaSyncing.remove(current.id)
                next(index + 1)
            }
        }
        next(0)
    }

    fun freeRam(id: String) {
        val profile = profile(id) ?: return
        pool.freeRam(id)
        retryPendingDeletes()
        toast = "RAM ${profile.name} dibebaskan, sesi tetap login."
    }

    fun freeAllRam() {
        pool.freeAllRam()
        retryPendingDeletes()
        toast = "Semua WebView dibebaskan dari RAM, sesi tetap login."
    }

    // ---------- tab Grup ----------
    fun sendGroup() {
        if (group.sending) return
        val targets = profiles.filter { group.selected[it.id] == true }
        if (targets.isEmpty()) {
            toast = "Pilih minimal satu akun dulu."
            return
        }
        val text = group.prompt.trim()
        if (text.isEmpty()) {
            toast = "Tulis prompt dulu."
            return
        }
        group.sending = true
        group.prompt = ""
        val generation = ++groupGeneration
        val batch = targets.map { profile ->
            val message = GroupMessage(
                id = UUID.randomUUID().toString(),
                accountId = profile.id,
                accountName = profile.name,
                colorIndex = profile.colorIndex,
                text = "Mengirim prompt...",
                pending = true
            )
            group.messages.add(0, message)
            message to profile
        }
        val ids = batch.map { it.first.id }
        scope.launch {
            // Beri napas dulu supaya ketukan tombol selesai diproses dan UI
            // menampilkan status mengirim sebelum WebView dingin dibuat.
            delay(150)
            batch.forEachIndexed { index, (message, profile) ->
                if (groupGeneration != generation) return@launch
                val current = group.messages.firstOrNull { it.id == message.id }
                if (current != null && current.pending) {
                    // Baseline diambil SETELAH halaman siap dan SEBELUM mengirim,
                    // supaya balasan lama di thread tidak pernah dianggap balasan baru.
                    pool.readBaselineReply(profile) { baseline ->
                        val latest = group.messages.firstOrNull { it.id == message.id }
                        if (latest == null || !latest.pending) return@readBaselineReply
                        updateGroupMessage(message.id) { it.copy(baselineReply = baseline) }
                        pool.sendGroupPrompt(
                            profile = profile,
                            prompt = text,
                            isCancelled = {
                                group.messages.firstOrNull { it.id == message.id }?.pending != true
                            }
                        ) { result ->
                            if (result != "sent") {
                                val done = group.messages.firstOrNull { it.id == message.id }
                                if (done == null || !done.pending) return@sendGroupPrompt
                                val reason = when (result) {
                                    "draft" -> "Ada draf lain di kotak pesan akun ini. Kosongkan dulu di Muse."
                                    "no-input" -> "Kotak pesan Muse tidak ditemukan. Buka akun ini sekali dan pastikan sudah login."
                                    "login" -> "Sesi akun ini sudah berakhir. Login lagi lewat halaman Muse."
                                    "rejected" -> "Kotak pesan menolak teks. Coba lagi dari halaman Muse."
                                    "belum-siap" -> "Halaman Muse belum siap. Coba lagi sebentar."
                                    else -> "Pengiriman gagal ($result). Buka akun ini sekali lalu coba lagi."
                                }
                                updateGroupMessage(message.id) {
                                    it.copy(text = reason, pending = false, failed = true)
                                }
                            }
                        }
                    }
                }
                // Satu WebView per giliran: membuat beberapa WebView dingin
                // sekaligus di main thread bisa memicu ANR saat akun belum hangat.
                if (index < batch.lastIndex) delay(900)
            }
            if (groupGeneration == generation) pollGroup(ids, generation)
        }
    }

    private suspend fun pollGroup(ids: List<String>, generation: Int) {
        val deadline = System.currentTimeMillis() + 180_000
        while (groupGeneration == generation &&
            System.currentTimeMillis() < deadline &&
            ids.any { id -> group.messages.firstOrNull { it.id == id }?.pending == true }
        ) {
            delay(4_000)
            if (groupGeneration != generation) break
            ids.forEach { id ->
                val current = group.messages.firstOrNull { it.id == id } ?: return@forEach
                if (!current.pending) return@forEach
                pool.isReplyInProgress(current.accountId) { working ->
                    if (working || groupGeneration != generation) return@isReplyInProgress
                    pool.readLastReply(current.accountId) { reply ->
                        val latest = group.messages.firstOrNull { it.id == id } ?: return@readLastReply
                        if (!latest.pending || groupGeneration != generation) return@readLastReply
                        if (reply.isNotBlank() && reply != latest.baselineReply) {
                            if (reply == latest.text) {
                                val stable = latest.stablePolls + 1
                                updateGroupMessage(id) {
                                    it.copy(stablePolls = stable, pending = stable < 2)
                                }
                            } else {
                                updateGroupMessage(id) {
                                    it.copy(text = reply, stablePolls = 0)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (groupGeneration != generation) return
        ids.forEach { id ->
            val message = group.messages.firstOrNull { it.id == id } ?: return@forEach
            if (message.pending && message.text == "Mengirim prompt...") {
                updateGroupMessage(id) {
                    it.copy(
                        text = "Belum ada balasan terbaca. Buka akun ini untuk melihat langsung.",
                        pending = false
                    )
                }
            } else if (message.pending) {
                updateGroupMessage(id) { it.copy(pending = false) }
            }
        }
        group.sending = false
    }

    fun cancelGroup() {
        if (!group.sending) return
        groupGeneration++
        for (index in group.messages.indices) {
            val message = group.messages[index]
            if (!message.pending) continue
            group.messages[index] = message.copy(
                text = if (message.text == "Mengirim prompt...") {
                    "Dibatalkan sebelum terkirim."
                } else {
                    message.text + "\n\nDihentikan. Pesan yang sudah terkirim tetap berjalan di Muse."
                },
                pending = false
            )
        }
        group.sending = false
    }

    private fun updateGroupMessage(id: String, transform: (GroupMessage) -> GroupMessage) {
        val index = group.messages.indexOfFirst { it.id == id }
        if (index >= 0) group.messages[index] = transform(group.messages[index])
    }

    // ---------- PageEvents ----------
    override fun onQuota(accountId: String, payloadJson: String, manual: Boolean) {
        val quota = QuotaInfo.parseBridgePayload(payloadJson)
        quotaSyncing.remove(accountId)
        if (quota != null) {
            update(accountId) {
                it.copy(quota = quota, sessionExpired = false, quotaStale = false)
            }
            if (manual) toast = "Kuota ${profile(accountId)?.name ?: "akun"} diperbarui."
        }
    }

    override fun onQuotaFailed(accountId: String) {
        quotaSyncing.remove(accountId)
        val current = profile(accountId)
        if (current != null && (current.quota != null || current.quotaStale)) {
            update(accountId) { it.copy(quotaStale = true) }
        }
        toast = "Kuota ${current?.name ?: "akun"} belum terbaca. " +
            "Pastikan sudah login, lalu coba lagi."
        // Belum login: tampilkan kartu dengan tombol muat ulang, jangan
        // biarkan halaman blank putih tanpa jalan keluar.
        if (current != null && (current.sessionExpired || current.quota == null)) {
            pageErrors[accountId] =
                "Belum login atau sesi belum terbentuk, jadi kuota belum bisa dibaca. " +
                "Muat ulang halaman login, selesaikan login, lalu sinkronkan kuota lagi."
        }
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
        // Baru saja login: bersihkan kartu belum login dan sinkron kuota sekali.
        if (current.sessionExpired && !expired) {
            pageErrors[accountId] = null
            profile(accountId)?.let { pool.syncQuota(it, manual = false) }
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
