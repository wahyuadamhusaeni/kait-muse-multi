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
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import id.kakait.musemulti.data.AccountProfile
import org.json.JSONArray
import java.lang.ref.WeakReference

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
 * Catatan bug v0.1.0: WebView dibuat dari applicationContext dan
 * loadUrl dipanggil sebelum view terpasang ke window, sehingga halaman
 * selesai dimuat di luar layar dan tidak pernah digambar ulang saat
 * ditampilkan, hasilnya blank putih. Sekarang WebView dibuat dari
 * context Activity yang diberikan pemanggil, diberi layoutParams
 * MATCH_PARENT, di-resume dan di-invalidate saat attach, dan dimuat
 * ulang sekali bila halaman terlanjur selesai sebelum attach pertama.
 */
class WebPool(
    context: Context,
    private val events: PageEvents
) {
    private val appContext = context.applicationContext
    private var activityRef = WeakReference(context)
    private val warm = LinkedHashMap<String, WebView>(16, 0.75f, true)
    private val main = Handler(Looper.getMainLooper())

    /** Akun yang sedang terbuka di workspace, dilindungi dari trim. */
    var protectedAccountId: String? = null

    /** Diisi Activity untuk membuka pemilih file saat halaman meminta upload. */
    var fileChooser: ((Array<String>, Boolean, ValueCallback<Array<Uri>>) -> Boolean)? = null

    val warmAccountIds: Set<String> get() = warm.keys.toSet()
    fun isWarm(accountId: String): Boolean = warm.containsKey(accountId)
    fun peek(accountId: String): WebView? = warm[accountId]

    private fun hostContext(): Context = activityRef.get() ?: appContext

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
        val profileCookies = if (
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        ) {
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
            databaseEnabled = true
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
                val uri = request.url
                val scheme = uri.scheme?.lowercase()
                if (scheme == "https" || scheme == "http") return false
                // Skema lain (mailto, tel, intent, dan sejenisnya) dibuka
                // aplikasi luar, jangan ditelan diam-diam.
                runCatching {
                    val intent = if (scheme == "intent") {
                        Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    } else {
                        Intent(Intent.ACTION_VIEW, uri)
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    hostContext().startActivity(intent)
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                events.onPageError(profile.id, null)
                events.onPageProgress(profile.id, 1)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!everAttached) finishedBeforeAttach = true
                if (url.contains("muse.ai")) {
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
                if (warm[profile.id] === view) warm.remove(profile.id)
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
                // Popup login dan sejenisnya diarahkan ke WebView yang sama
                // supaya tidak membuka jendela kosong.
                val transport = resultMsg.obj as? WebView.WebViewTransport
                    ?: return false
                transport.webView = view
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
    }

    fun freeAllRam() {
        val all = warm.values.toList()
        warm.clear()
        all.forEach { destroy(it) }
    }

    /** Hapus sesi login akun ini saja, profil lain tidak tersentuh. */
    fun resetSession(profile: AccountProfile) {
        freeRam(profile.id)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            runCatching { ProfileStore.getInstance().deleteProfile(profile.webProfileName) }
        }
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
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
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

    fun triggerWebAction(accountId: String, testId: String) {
        warm[accountId]?.evaluateJavascript(PageScripts.clickTestIdJs(testId), null)
    }

    /**
     * Kirim prompt grup ke satu akun. Menunggu halaman siap sampai
     * 15 detik bila WebView baru dibuat di latar belakang.
     */
    fun sendGroupPrompt(
        profile: AccountProfile,
        prompt: String,
        onResult: (String) -> Unit
    ) {
        val webView = obtain(profile)
        val escaped = org.json.JSONObject.quote(prompt)
        fun attempt(left: Int) {
            if (warm[profile.id] !== webView) {
                onResult("gagal")
                return
            }
            webView.evaluateJavascript(
                "window.__kaitSendPrompt ? window.__kaitSendPrompt($escaped) : 'belum-siap'"
            ) { value ->
                val result = value?.trim('"') ?: "gagal"
                if (result == "belum-siap" && left > 0) {
                    main.postDelayed({ attempt(left - 1) }, 1_000)
                } else {
                    onResult(result)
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
            val text = runCatching {
                org.json.JSONTokener(value ?: "\"\"").nextValue() as? String
            }.getOrNull() ?: ""
            onResult(text)
        }
    }

    companion object {
        const val HOME_URL = "https://muse.ai"
        const val MAX_WARM = 6
    }
}
