package id.kakait.musemulti.ui

import android.app.ActivityManager
import android.content.Context
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private data class DeviceStats(
    val ramUsedMb: Long = 0,
    val ramTotalMb: Long = 0,
    val heapUsedMb: Long = 0,
    val storageMb: Double = 0.0,
    val latencyMs: Long? = null,
    val webViewVersion: String = "-"
)

private fun dirSizeMb(dir: File): Double {
    if (!dir.exists()) return 0.0
    var total = 0L
    dir.walkTopDown().forEach { if (it.isFile) total += it.length() }
    return total / 1024.0 / 1024.0
}

@Composable
fun MonitorScreen(state: AppState) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf(DeviceStats()) }
    var refreshTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(refreshTick) {
        stats = withContext(Dispatchers.IO) {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mem = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val runtime = Runtime.getRuntime()
            val latency = runCatching {
                val start = System.currentTimeMillis()
                val conn = (URL("https://muse.ai").openConnection()
                    as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    instanceFollowRedirects = false
                }
                conn.responseCode
                System.currentTimeMillis() - start
            }.getOrNull()
            DeviceStats(
                ramUsedMb = (mem.totalMem - mem.availMem) / 1024 / 1024,
                ramTotalMb = mem.totalMem / 1024 / 1024,
                heapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / 1024 / 1024,
                storageMb = dirSizeMb(context.dataDir),
                latencyMs = latency,
                webViewVersion = runCatching {
                    WebView.getCurrentWebViewPackage()?.versionName ?: "-"
                }.getOrDefault("-")
            )
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Text("Monitor", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            NeoCard(background = KaitColors.Sky) {
                Text("Perangkat", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                StatLine("RAM perangkat", "${stats.ramUsedMb} / ${stats.ramTotalMb} MB")
                StatLine("Heap aplikasi", "${stats.heapUsedMb} MB")
                StatLine("Storage aplikasi", "%.1f MB".format(stats.storageMb))
                StatLine(
                    "Latensi muse.ai",
                    stats.latencyMs?.let { "$it ms" } ?: "tidak terjangkau"
                )
                StatLine("Versi WebView", stats.webViewVersion)
                StatLine("WebView hangat", "${state.pool.warmAccountIds.size} akun")
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeoButton("Perbarui", background = KaitColors.White) {
                        refreshTick = System.currentTimeMillis()
                    }
                    NeoButton("Bebaskan Semua RAM", background = KaitColors.Pink) {
                        state.freeAllRam()
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Ringkasan Akun")
            val liveVm = state.profiles.count {
                it.vmState.isNotBlank() && !it.sessionExpired
            }
            val totalUnread = state.profiles.sumOf { it.unreadCount }
            val totalApprovals = state.profiles.sumOf { it.pendingApprovals }
            val expired = state.profiles.count { it.sessionExpired }
            NeoCard(background = KaitColors.Mint) {
                StatLine("VM terdeteksi aktif", "$liveVm dari ${state.profiles.size} akun")
                StatLine("Pesan belum dibaca", "$totalUnread")
                StatLine("Approval tertunda", "$totalApprovals")
                StatLine("Sesi kedaluwarsa", "$expired")
            }
            Spacer(Modifier.height(16.dp))
            SectionTitle("Kuota dan Tugas per Akun")
        }

        items(state.profiles, key = { it.id }) { profile ->
            NeoCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium)
                        val q = profile.quota
                        Text(
                            when {
                                profile.sessionExpired -> "Sesi kedaluwarsa"
                                q == null -> "Kuota belum tersinkron"
                                else -> "Weekly ${q.weeklyUsedPercent ?: "-"}% terpakai" +
                                    (q.additionalUsedPercent?.let {
                                        ", additional $it% terpakai"
                                    } ?: "")
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (profile.vmState.isNotBlank()) {
                            Text(
                                "VM ${profile.vmState}" +
                                    if (profile.vmName.isNotBlank()) " (${profile.vmName})" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = KaitColors.Muted
                            )
                        }
                    }
                    NeoButton("Sinkron", background = KaitColors.Amber) {
                        state.syncQuota(profile.id)
                    }
                }
                if (profile.scheduledTasks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Scheduled tasks", fontWeight = FontWeight.Bold)
                    profile.scheduledTasks.take(8).forEach { task ->
                        Text("- $task", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
