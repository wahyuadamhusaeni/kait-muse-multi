package id.kakait.musemulti.web

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import id.kakait.musemulti.data.AccountProfile
import org.json.JSONArray
import java.lang.ref.WeakReference
import java.net.URI

/** True bila WebView perangkat mendukung profil terpisah (cookie/storage per akun). */
fun profilesAvailable(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

/** Kejadian dari halaman muse.ai, diteruskan ke lapisan UI. */
interface PageEvents {
    fun onQuota(accountId: String, payloadJson: String, manual: Boolean)
    fun onQuotaFailed(accountId: String)
    fun onIdentity(accountId: String, name: String)
    fun onUnread(accountId: String, delta: Int)
    fun onApprovals(accountId: String, count: Int)
    fun onScheduledTasks(accountId: String, tasks: List<String>)
    fun onSession(accountId: String, vmState: String, vmName: String, expired: Boolean)
    fun onUrlChanged(accountId: String, url: String)
    fun onPageProgress(accountId: String, progress: Int)
    fun onPageError(accountId: String, message: String?)
    fun onRendererGone(accountId: String)
    fun onMessage(accountId: String, text: String)
}

/** Jembatan JavaScript. Nama method dijaga dari obfuscation di proguard-rules. */
class PageBridge(
    private val accountId: String,
    private val events: PageEvents
) {
    private val main = Handler(Looper.getMainLooper())
    private fun post(block: () -> Unit) = main.post(block)

    @JavascriptInterface
    fun onQuota(payloadJson: String, manual: Boolean) =
        post { events.onQuota(accountId, payloadJson, manual) }

    @JavascriptInterface
    fun onQuotaFailed() = post { events.onQuotaFailed(accountId) }

    @JavascriptInterface
    fun onIdentity(name: String) = post { events.onIdentity(accountId, name) }

    @JavascriptInterface
    fun onUnread(delta: Int) = post { events.onUnread(accountId, delta) }

    @JavascriptInterface
    fun onApprovals(count: Int) = post { events.onApprovals(accountId, count) }

    @JavascriptInterface
    fun onScheduledTasks(tasksJson: String) = post {
        val tasks = runCatching {
            val arr = JSONArray(tasksJson)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
        events.onScheduledTasks(accountId, tasks)
    }

    @JavascriptInterface
    fun onSession(vmState: String, vmName: String, expired: Boolean) =
        post { events.onSession(accountId, vmState, vmName, expired) }
}

/**
 * Kolam WebView hangat per profil. Setiap profil memakai ProfileStore
 * androidx.webkit sehingga cookies dan storage benar-benar terpisah.
 * Maksimal [MAX_WARM] WebView hidup bersamaan, yang paling lama tidak
 * dipakai dibebaskan dari RAM tanpa menghapus sesi login. Akun yang
 * sedang terbuka tidak pernah jadi korban pembersihan.
 *
 * Navigasi utama dibatasi ke domain Muse dan penyedia login tepercaya.
 * Tautan lain dibuka di browser luar, sehingga halaman asing tidak pernah
 * mendapat akses ke jembatan JavaScript KaitBridge.
 */
class WebPool(
    context: Context,
    private val events: PageEvents
) {
    private val appContext = context.applicationContext
    private var activityRef = WeakReference(context)
    private val warm = LinkedHashMap<String, WebView>(16, 0.75f, true)
    private val main = Handler(Looper.getMainLooper())

    /** Salinan state dari [warm] supaya UI ikut berubah saat WebView dibuat/dibuang. */
    var warmIds by mutableStateOf<Set<String>>(emptySet())
        private set

    /** Akun yang sedang terbuka di workspace, dilindungi dari trim. */
    var protectedAccountId: String? = null

    /** Diisi Activity untuk membuka pemilih file saat halaman meminta upload. */
    var fileChooser: ((Array<String>, Boolean, ValueCallback<Array<Uri>>) -> Boolean)? = null

    val warmAccountIds: Set<String> get() = warmIds
    fun isWarm(accountId: String): Boolean = accountId in warmIds
    fun peek(accountId: String): WebView? = warm[accountId]

    private fun publishWarm() {
        val next = warm.keys.toSet()
        if (next != warmIds) warmIds = next
    }

    private fun hostContext(): Context = activityRef.get() ?: appContext

    private fun openExternal(uri: Uri) {
        runCatching {
            val scheme = uri.scheme?.lowercase()
            val intent = if (scheme == "intent") {
                Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
            } else {
                Intent(Intent.ACTION_VIEW, uri)
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            hostContext().startActivity(intent)
        }.onFailure {
            events.onMessage("", "Tidak ada aplikasi yang bisa membuka tautan itu.")
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(profile: AccountProfile, uiContext: Context? = null): WebView {
        if (uiContext != null) activityRef = WeakReference(uiContext)
        warm[profile.id]?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.post {
                existing.resumeTimers()
                existing.onResume()
                existing.requestLayout()
                existing.invalidate()
                if (existing.url.isNullOrBlank() || existing.url == "about:blank") {
                    existing.loadUrl(startUrl(profile))
                }
            }
            return existing
        }

        val webView = WebView(hostContext())
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        webView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        webView.overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS

        // Profil diisolasi sebelum menyentuh settings atau navigasi.
        val profileCookies = if (profilesAvailable()) {
            val storeProfile = ProfileStore.getInstance()
                .getOrCreateProfile(profile.webProfileName)
            WebViewCompat.setProfile(webView, profile.webProfileName)
            storeProfile.cookieManager
        } else {
            CookieManager.getInstance()
        }
        profileCookies.setAcceptCookie(true)
        profileCookies.setAcceptThirdPartyCookies(webView, true)

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            allowFileAccess = false
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            userAgentString = userAgentString.replace("; wv", "")
        }
        webView.addJavascriptInterface(PageBridge(profile.id, events), "KaitBridge")

        var everAttached = false
        var finishedBeforeAttach = false
        webView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                val wv = v as? WebView ?: return
                val firstAttach = !everAttached
                everAttached = true
                wv.resumeTimers()
                wv.onResume()
                wv.requestLayout()
                wv.invalidate()
                wv.post {
                    wv.requestLayout()
                    wv.invalidate()
                    when {
                        wv.url.isNullOrBlank() || wv.url == "about:blank" ->
                            wv.loadUrl(startUrl(profile))
                        firstAttach && finishedBeforeAttach -> {
                            // Halaman selesai dimuat saat view belum terpasang,
                            // muat ulang supaya benar-benar tergambar.
                            finishedBeforeAttach = false
                            wv.reload()
                        }
                    }
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                (v as? WebView)?.onPause()
            }
        })

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, request: WebResourceRequest
            ): Boolean {
                if (!request.isForMainFrame) return false
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "http" || scheme == "https") {
                    if (isTrustedUrl(uri.toString())) return false
                    // http di domain tepercaya dinaikkan ke https; selain itu
                    // dibuka di browser luar.
                    if (scheme == "http") {
                        val upgraded = uri.toString().replaceFirst("http://", "https://")
                        if (isTrustedUrl(upgraded)) {
                            view.loadUrl(upgraded)
                            return true
                        }
                    }
                    openExternal(uri)
                    return true
                }
                // Skema lain (mailto, tel, intent, dan sejenisnya) dibuka
                // aplikasi luar, jangan ditelan diam-diam.
                openExternal(uri)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (url != "about:blank" && !isTrustedUrl(url)) {
                    view.stopLoading()
                    events.onPageProgress(profile.id, 100)
                    events.onPageError(
                        profile.id,
                        "Alamat di luar Muse dan penyedia login diblokir."
                    )
                    return
                }
                events.onPageError(profile.id, null)
                events.onPageProgress(profile.id, 1)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!everAttached) finishedBeforeAttach = true
                if (AccountProfile.isMuseUrl(url)) {
                    view.evaluateJavascript(PageScripts.observerJs, null)
                }
                runCatching { profileCookies.flush() }
                events.onPageProgress(profile.id, 100)
                events.onUrlChanged(profile.id, url)
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    events.onPageProgress(profile.id, 100)
                    events.onPageError(
                        profile.id,
                        "Halaman gagal dimuat (${error.description}). " +
                            "Periksa koneksi lalu muat ulang."
                    )
                }
            }

            override fun onRenderProcessGone(
                view: WebView, detail: RenderProcessGoneDetail
            ): Boolean {
                // Renderer mati, misalnya kehabisan memori. Buang WebView
                // ini dan minta UI membuat ulang, jangan blank diam.
                if (warm[profile.id] === view) {
                    warm.remove(profile.id)
                    publishWarm()
                }
                destroy(view)
                events.onRendererGone(profile.id)
                return true
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                events.onPageProgress(profile.id, newProgress)
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                val handler = fileChooser ?: return false
                val types = (params.acceptTypes ?: emptyArray())
                    .filter { it.contains("/") }
                    .toTypedArray()
                    .ifEmpty { arrayOf("*/*") }
                val multiple = params.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                return handler(types, multiple, callback)
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                // Kontrak onCreateWindow mewajibkan WebView BARU sebagai
                // jendela anak. Menyerahkan WebView induk yang sama ke
                // transport membuat Chromium mengganti native contents
                // induk dengan pending popup, dan proses mati (force
                // close) saat link target _blank seperti Account Center
                // diklik. Jadi buat WebView anak sungguhan, tangkap alamat
                // pertamanya, lalu muat alamat itu di WebView akun yang
                // sama supaya sesi login profil ini tetap dipakai dan
                // tidak ada jendela kosong yang tertinggal.
                val transport = resultMsg.obj as? WebView.WebViewTransport
                    ?: return false
                val child = WebView(view.context)
                child.settings.javaScriptEnabled = true
                child.settings.domStorageEnabled = true
                if (profilesAvailable()) {
                    runCatching {
                        WebViewCompat.setProfile(child, profile.webProfileName)
                    }
                }
                var handedOff = false
                fun handOff(uri: Uri): Boolean {
                    if (handedOff) return true
                    handedOff = true
                    val scheme = uri.scheme?.lowercase()
                    val target = when {
                        isTrustedUrl(uri.toString()) -> uri.toString()
                        scheme == "http" -> uri.toString()
                            .replaceFirst("http://", "https://")
                            .takeIf { isTrustedUrl(it) }
                        else -> null
                    }
                    if (target != null) {
                        view.loadUrl(target)
                    } else {
                        openExternal(uri)
                    }
                    child.post { destroy(child) }
                    return true
                }
                child.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        childView: WebView,
                        request: WebResourceRequest
                    ): Boolean {
                        if (!request.isForMainFrame) return false
                        return handOff(request.url)
                    }

                    override fun onPageStarted(
                        childView: WebView,
                        url: String,
                        favicon: android.graphics.Bitmap?
                    ) {
                        // window.open(url) bisa langsung mulai memuat tanpa
                        // melewati shouldOverrideUrlLoading.
                        if (url != "about:blank") handOff(Uri.parse(url))
                    }
                }
                child.webChromeClient = object : WebChromeClient() {
                    override fun onCloseWindow(window: WebView) {
                        destroy(window)
                    }
                }
                transport.webView = child
                resultMsg.sendToTarget()
                return true
            }
        }
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                events.onMessage(
                    profile.id,
                    "Unduhan jenis ini belum didukung di dalam aplikasi."
                )
                return@setDownloadListener
            }
            runCatching {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    profileCookies.getCookie(url)?.let {
                        addRequestHeader("Cookie", it)
                    }
                    setTitle(fileName)
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, fileName
                    )
                }
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE)
                    as DownloadManager
                dm.enqueue(request)
                events.onMessage(profile.id, "Mengunduh $fileName ke folder Download.")
            }.onFailure {
                events.onMessage(profile.id, "Unduhan gagal dimulai: ${it.message}")
            }
        }
        warm[profile.id] = webView
        publishWarm()
        trim()
        webView.loadUrl(startUrl(profile))
        return webView
    }

    private fun startUrl(profile: AccountProfile): String =
        profile.lastUrl.takeIf { AccountProfile.isMuseUrl(it) } ?: HOME_URL

    private fun trim() {
        while (warm.size > MAX_WARM) {
            val eldest = warm.entries.firstOrNull {
                it.key != protectedAccountId
            } ?: break
            warm.remove(eldest.key)
            destroy(eldest.value)
        }
        publishWarm()
    }

    private fun destroy(webView: WebView) {
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.removeJavascriptInterface("KaitBridge")
            webView.webChromeClient = null
            webView.destroy()
        }
    }

    /** Bebaskan RAM satu akun. Sesi login tetap tersimpan di profilnya. */
    fun freeRam(accountId: String) {
        warm.remove(accountId)?.let { destroy(it) }
        publishWarm()
    }

    fun freeAllRam() {
        val all = warm.values.toList()
        warm.clear()
        destroyAll(all)
        publishWarm()
    }

    private fun destroyAll(list: List<WebView>) = list.forEach { destroy(it) }

    /**
     * Hapus sesi login akun ini saja, profil lain tidak tersentuh.
     * Mengembalikan true bila profil masih dipakai WebView dan perlu
     * dicoba lagi saat aplikasi dibuka berikutnya.
     */
    fun resetSession(profile: AccountProfile): Boolean {
        freeRam(profile.id)
        if (!profilesAvailable()) {
            // Tanpa profil terpisah hanya ada satu wadah cookie bersama.
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            }
            return false
        }
        return !deleteProfile(profile.webProfileName)
    }

    /**
     * Coba hapus profil WebView. False berarti profil masih ada (misalnya
     * masih dimuat) sehingga harus dicoba lagi nanti. Cookies dan storage
     * profil tetap dibersihkan lebih dulu supaya sesi langsung hangus.
     */
    private fun deleteProfile(name: String): Boolean {
        if (!profilesAvailable()) return true
        val store = ProfileStore.getInstance()
        val exists = runCatching { name in store.allProfileNames }.getOrDefault(false)
        val deleted = runCatching { store.deleteProfile(name) }.getOrDefault(false)
        if (deleted || !exists) return true
        runCatching {
            store.getProfile(name)?.let { profile ->
                profile.cookieManager.removeAllCookies(null)
                profile.cookieManager.flush()
                profile.webStorage.deleteAllData()
            }
        }
        return false
    }

    /**
     * Coba hapus profil yang tertunda dari sesi sebelumnya. Mengembalikan
     * daftar nama yang masih perlu dicoba lagi.
     */
    fun retryPendingDeletes(pending: Set<String>, activeNames: Set<String>): Set<String> {
        if (pending.isEmpty() || !profilesAvailable()) return pending
        val remaining = linkedSetOf<String>()
        pending.forEach { name ->
            if (name in activeNames) return@forEach
            if (!deleteProfile(name)) remaining += name
        }
        return remaining
    }

    fun setActive(accountId: String?, active: Boolean) {
        if (accountId == null) return
        warm[accountId]?.evaluateJavascript(PageScripts.setActiveJs(active), null)
    }

    fun markAllInactive() {
        warm.values.forEach {
            it.evaluateJavascript(PageScripts.setActiveJs(false), null)
        }
    }

    fun flushCookies() {
        if (profilesAvailable()) {
            runCatching {
                ProfileStore.getInstance().allProfileNames.forEach { name ->
                    ProfileStore.getInstance().getProfile(name)?.cookieManager?.flush()
                }
            }
        } else {
            runCatching { CookieManager.getInstance().flush() }
        }
    }

    /**
     * Sinkron kuota. Menunggu skrip observer siap sampai 15 detik,
     * bukan sekali coba, dan selalu memanggil onDone supaya indikator
     * sinkron di UI tidak menggantung.
     */
    fun syncQuota(
        profile: AccountProfile,
        manual: Boolean = true,
        onDone: () -> Unit = {}
    ) {
        val webView = obtain(profile)
        var finished = false
        fun finish() {
            if (!finished) {
                finished = true
                onDone()
            }
        }
        fun attempt(left: Int) {
            if (warm[profile.id] !== webView) {
                finish()
                return
            }
            webView.evaluateJavascript(
                "typeof window.__kaitSyncQuota === 'function'"
            ) { value ->
                if (value == "true") {
                    webView.evaluateJavascript(
                        "window.__kaitSyncQuota($manual)", null
                    )
                    // Beri waktu bridge menjawab sebelum antrean lanjut.
                    main.postDelayed({ finish() }, 6_000)
                } else if (left > 0) {
                    main.postDelayed({ attempt(left - 1) }, 1_000)
                } else {
                    if (manual) events.onQuotaFailed(profile.id)
                    finish()
                }
            }
        }
        attempt(15)
    }

    /** Klik elemen web berdasarkan data-testid, lalu laporkan berhasil/tidak. */
    fun triggerWebAction(accountId: String, testId: String, onResult: (Boolean) -> Unit = {}) {
        val webView = warm[accountId]
        if (webView == null) {
            onResult(false)
            return
        }
        webView.evaluateJavascript(PageScripts.clickTestIdJs(testId)) { value ->
            onResult(value == "true")
        }
    }

    /**
     * Kirim prompt grup ke satu akun. Menunggu halaman siap sampai
     * 15 detik bila WebView baru dibuat di latar belakang.
     * [isCancelled] dicek sebelum setiap percobaan ulang supaya pengiriman
     * yang dihentikan pengguna tidak berlanjut diam-diam.
     */
    fun sendGroupPrompt(
        profile: AccountProfile,
        prompt: String,
        isCancelled: () -> Boolean = { false },
        onResult: (String) -> Unit
    ) {
        val webView = obtain(profile)
        val escaped = org.json.JSONObject.quote(prompt)
        fun attempt(left: Int) {
            if (isCancelled()) {
                onResult("cancelled")
                return
            }
            if (warm[profile.id] !== webView) {
                onResult("gagal")
                return
            }
            webView.evaluateJavascript(
                "window.__kaitSendPrompt ? window.__kaitSendPrompt($escaped) : 'belum-siap'"
            ) { value ->
                val result = value?.trim('"') ?: "gagal"
                if (isCancelled()) {
                    onResult("cancelled")
                } else if (result == "belum-siap" && left > 0) {
                    main.postDelayed({ attempt(left - 1) }, 1_000)
                } else {
                    onResult(result)
                }
            }
        }
        attempt(15)
    }

    /**
     * Baca balasan asisten terakhir sebelum prompt dikirim. Bila WebView
     * belum hangat, WebView dibuat dan ditunggu sampai skrip observer siap,
     * supaya balasan lama di thread yang dipulihkan tetap terbaca sebagai
     * baseline, bukan sebagai balasan baru.
     */
    fun readBaselineReply(profile: AccountProfile, onResult: (String) -> Unit) {
        val webView = obtain(profile)
        fun read() {
            webView.evaluateJavascript("window.__kaitLastReply()") { value ->
                onResult(parseJsString(value))
            }
        }
        fun attempt(left: Int) {
            if (warm[profile.id] !== webView) {
                onResult("")
                return
            }
            webView.evaluateJavascript(
                "typeof window.__kaitLastReply === 'function'"
            ) { ready ->
                if (ready == "true") {
                    read()
                } else if (left > 0) {
                    main.postDelayed({ attempt(left - 1) }, 1_000)
                } else {
                    onResult("")
                }
            }
        }
        attempt(15)
    }

    fun readLastReply(accountId: String, onResult: (String) -> Unit) {
        val webView = warm[accountId]
        if (webView == null) {
            onResult("")
            return
        }
        webView.evaluateJavascript(
            "window.__kaitLastReply ? window.__kaitLastReply() : ''"
        ) { value ->
            onResult(parseJsString(value))
        }
    }

    private fun parseJsString(value: String?): String =
        runCatching {
            org.json.JSONTokener(value ?: "\"\"").nextValue() as? String
        }.getOrNull() ?: ""

    /** True bila balasan terakhir akun masih ditulis Muse. */
    fun isReplyInProgress(accountId: String, onResult: (Boolean) -> Unit) {
        val webView = warm[accountId]
        if (webView == null) {
            onResult(false)
            return
        }
        webView.evaluateJavascript(
            "window.__kaitWorking ? window.__kaitWorking() : false"
        ) { value ->
            onResult(value == "true")
        }
    }

    companion object {
        const val HOME_URL = "https://muse.ai"
        const val MAX_WARM = 6

        // Domain yang boleh dimuat di WebView. Muse sendiri plus penyedia
        // login yang dipakai halaman masuk. Domain lain dibuka di browser.
        private val TRUSTED_HOSTS = listOf(
            "muse.ai", "agent.meta.ai", "meta.com", "facebook.com",
            "instagram.com", "accounts.google.com", "appleid.apple.com"
        )

        fun isTrustedHost(host: String): Boolean =
            TRUSTED_HOSTS.any { host == it || host.endsWith(".$it") }

        /** URL https tanpa userinfo/port aneh di domain tepercaya. */
        fun isTrustedUrl(url: String): Boolean {
            val uri = runCatching { URI(url) }.getOrNull() ?: return false
            val host = uri.host?.lowercase() ?: return false
            return uri.scheme.equals("https", ignoreCase = true) &&
                uri.userInfo == null &&
                (uri.port == -1 || uri.port == 443) &&
                isTrustedHost(host)
        }
    }
}
