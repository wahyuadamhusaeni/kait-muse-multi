package id.kakait.musemulti.web

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import id.kakait.musemulti.data.AccountProfile
import org.json.JSONArray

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
 * dipakai dibebaskan dari RAM tanpa menghapus sesi login.
 */
class WebPool(
    private val context: Context,
    private val events: PageEvents
) {
    private val appContext = context.applicationContext
    private val warm = LinkedHashMap<String, WebView>(16, 0.75f, true)

    /** Diisi Activity untuk membuka pemilih file saat halaman meminta upload. */
    var fileChooser: ((Array<String>, ValueCallback<Array<Uri>>) -> Boolean)? = null

    val warmAccountIds: Set<String> get() = warm.keys.toSet()
    fun isWarm(accountId: String): Boolean = warm.containsKey(accountId)
    fun peek(accountId: String): WebView? = warm[accountId]

    @SuppressLint("SetJavaScriptEnabled")
    fun obtain(profile: AccountProfile): WebView {
        warm[profile.id]?.let { return it }
        val webView = WebView(appContext)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            ProfileStore.getInstance().getOrCreateProfile(profile.webProfileName)
            WebViewCompat.setProfile(webView, profile.webProfileName)
        }
        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = userAgentString.replace("; wv", "")
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        webView.addJavascriptInterface(PageBridge(profile.id, events), "KaitBridge")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, request: WebResourceRequest
            ): Boolean {
                val url = request.url.toString()
                // Tautan luar muse.ai dibuka di dalam WebView juga supaya
                // alur login tidak terlempar ke browser lain.
                return !(url.startsWith("https://") || url.startsWith("http://"))
            }

            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript(PageScripts.observerJs, null)
                events.onUrlChanged(profile.id, url)
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                val handler = fileChooser ?: return false
                return handler(params.acceptTypes ?: arrayOf("*/*"), callback)
            }
        }
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            runCatching {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    addRequestHeader("User-Agent", userAgent)
                    CookieManager.getInstance().getCookie(url)?.let {
                        addRequestHeader("Cookie", it)
                    }
                    setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType))
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        URLUtil.guessFileName(url, contentDisposition, mimeType)
                    )
                }
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(request)
            }
        }
        val startUrl = profile.lastUrl
            .takeIf { it.startsWith("https://") && it.contains("muse.ai") }
            ?: HOME_URL
        webView.loadUrl(startUrl)
        warm[profile.id] = webView
        trim()
        return webView
    }

    private fun trim() {
        while (warm.size > MAX_WARM) {
            val eldest = warm.entries.firstOrNull() ?: break
            warm.remove(eldest.key)
            destroy(eldest.value)
        }
    }

    private fun destroy(webView: WebView) {
        runCatching {
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.removeJavascriptInterface("KaitBridge")
            webView.destroy()
        }
    }

    /** Bebaskan RAM satu akun. Sesi login tetap tersimpan di profilnya. */
    fun freeRam(accountId: String) {
        warm.remove(accountId)?.let { destroy(it) }
    }

    fun freeAllRam() {
        warm.values.forEach { destroy(it) }
        warm.clear()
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

    /** Sinkron kuota. Membuat WebView latar bila akun belum hangat. */
    fun syncQuota(profile: AccountProfile, manual: Boolean = true) {
        val webView = obtain(profile)
        val js = "if (window.__kaitSyncQuota) { window.__kaitSyncQuota($manual); }" +
            " else { setTimeout(function(){ if (window.__kaitSyncQuota)" +
            " window.__kaitSyncQuota($manual); }, 2500); }"
        webView.evaluateJavascript(js, null)
    }

    fun triggerWebAction(accountId: String, testId: String) {
        warm[accountId]?.evaluateJavascript(PageScripts.clickTestIdJs(testId), null)
    }

    /** Kirim prompt grup ke satu akun. Hasil lewat callback teks status. */
    fun sendGroupPrompt(
        profile: AccountProfile,
        prompt: String,
        onResult: (String) -> Unit
    ) {
        val webView = obtain(profile)
        val escaped = org.json.JSONObject.quote(prompt)
        webView.evaluateJavascript(
            "window.__kaitSendPrompt ? window.__kaitSendPrompt($escaped) : 'belum-siap'"
        ) { value -> onResult(value?.trim('"') ?: "gagal") }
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
