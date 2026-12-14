# Bridge JavaScript dipanggil dari WebView, namanya tidak boleh berubah.
-keepclassmembers class id.kakait.musemulti.web.PageBridge {
    @android.webkit.JavascriptInterface <methods>;
}
