package id.kakait.musemulti.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String?,
    val apkSize: Long = 0,
    val htmlUrl: String
)

/**
 * Pemeriksa pembaruan dari GitHub Releases repo Kait Muse Multi.
 * Bekerja penuh saat repo sudah publik. Selama repo masih pribadi,
 * API tanpa token akan menjawab 404 dan aplikasi menampilkan
 * pesan bahwa pembaruan belum bisa diperiksa.
 */
object GitHubUpdate {
    const val REPO = "wahyuadamhusaeni/kait-muse-multi"

    suspend fun checkLatest(currentVersion: String): Result<ReleaseInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL("https://api.github.com/repos/$REPO/releases/latest")
                    .openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "KaitMuseMulti")
                }
                if (conn.responseCode == 404) {
                    throw IllegalStateException(
                        "Release belum ditemukan. Repo mungkin masih pribadi."
                    )
                }
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("GitHub menjawab HTTP ${conn.responseCode}")
                }
                val body = conn.inputStream.bufferedReader().readText()
                val json = JSONObject(body)
                val tag = json.optString("tag_name")
                val assets = json.optJSONArray("assets")
                var apkUrl: String? = null
                var apkSize = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            apkSize = asset.optLong("size")
                            break
                        }
                    }
                }
                val info = ReleaseInfo(
                    tag = tag,
                    name = json.optString("name").ifBlank { tag },
                    notes = json.optString("body"),
                    apkUrl = apkUrl,
                    apkSize = apkSize,
                    htmlUrl = json.optString("html_url")
                )
                if (isNewer(tag, currentVersion)) info else null
            }
        }

    /** Bandingkan versi semantik sederhana, misalnya v0.2.0 lawan 0.1.0. */
    fun isNewer(tag: String, current: String): Boolean {
        fun parts(v: String) = v.trim().removePrefix("v").removePrefix("V")
            .split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(tag)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Unduh APK rilis ke cache lalu buka installer Android. */
    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = release.apkUrl
                ?: throw IllegalStateException("Release tidak punya file APK")
            // Izin install dicek sebelum unduh supaya tidak membuang
            // kuota untuk file yang belum bisa dipasang.
            if (android.os.Build.VERSION.SDK_INT >= 26 &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                withContext(Dispatchers.Main) { context.startActivity(settingsIntent) }
                throw IllegalStateException(
                    "Izinkan pemasangan aplikasi dari Kait Muse Multi, " +
                        "lalu ketuk Unduh dan Pasang lagi."
                )
            }
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val target = File(dir, "kait-muse-multi-${release.tag}.apk")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "KaitMuseMulti")
            }
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("Unduhan gagal, HTTP ${conn.responseCode}")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            withContext(Dispatchers.Main) { onProgress(pct) }
                        }
                    }
                }
            }
            if (release.apkSize > 0 && target.length() != release.apkSize) {
                throw IllegalStateException(
                    "Ukuran unduhan tidak cocok dengan release, coba lagi."
                )
            }
            if (target.length() < 100_000) {
                throw IllegalStateException(
                    "File unduhan tidak utuh, coba lagi."
                )
            }
            if (android.os.Build.VERSION.SDK_INT >= 26 &&
                !context.packageManager.canRequestPackageInstalls()
            ) {
                val settingsIntent = Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                withContext(Dispatchers.Main) { context.startActivity(settingsIntent) }
                throw IllegalStateException(
                    "Izinkan pemasangan aplikasi dari Kait Muse Multi, " +
                        "lalu ketuk Unduh dan Pasang lagi."
                )
            }
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", target
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) { context.startActivity(intent) }
        }
    }
}
