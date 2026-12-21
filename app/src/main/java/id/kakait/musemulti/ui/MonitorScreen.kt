package id.kakait.musemulti.ui

import android.app.ActivityManager
import android.content.Context
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    var stats by remember { mutableStateOf<DeviceStats?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(refreshTick) {
        loading = true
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
                conn.disconnect()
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
        loading = false
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader(
                title = "Monitor",
                subtitle = "Kondisi perangkat dan ringkasan akun",
                actions = {
                    IconButton(
                        onClick = { refreshTick = System.currentTimeMillis() },
                        enabled = !loading
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Perbarui data perangkat",
                            tint = KaitColors.Ink
                        )
                    }
                }
            )
            Spacer(Modifier.height(14.dp))
            KaitCard {
                SectionHeader("Perangkat")
                Spacer(Modifier.height(6.dp))
                val s = stats
                StatRow("RAM perangkat", s?.let { "${it.ramUsedMb} / ${it.ramTotalMb} MB" } ?: "-")
                StatRow("Memori aplikasi", s?.let { "${it.heapUsedMb} MB" } ?: "-")
                StatRow("Penyimpanan aplikasi", s?.let { "%.1f MB".format(it.storageMb) } ?: "-")
                StatRow(
                    "Respons muse.ai",
                    when {
                        s == null -> "-"
                        s.latencyMs != null -> "${s.latencyMs} ms"
                        else -> "Tidak terjangkau"
                    }
                )
                StatRow("Versi WebView", s?.webViewVersion ?: "-")
                StatRow("Akun di memori", "${state.pool.warmIds.size} akun")
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = KaitColors.Accent,
                        trackColor = KaitColors.SurfaceAlt
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Mengukur perangkat...",
                        style = MaterialTheme.typography.bodySmall,
                        color = KaitColors.Muted
                    )
                }
                Spacer(Modifier.height(10.dp))
                KaitButton(
                    "Bebaskan semua RAM",
                    variant = KaitButtonVariant.Secondary,
                    enabled = state.pool.warmIds.isNotEmpty()
                ) { state.freeAllRam() }
            }
        }

        if (state.profiles.isEmpty()) {
            item {
                KaitCard {
                    EmptyState(
                        title = "Belum ada akun",
                        body = "Tambahkan akun di tab Akun untuk melihat ringkasan kuota dan tugasnya di sini."
                    )
                }
            }
        } else {
            item {
                Spacer(Modifier.height(2.dp))
                SectionHeader("Ringkasan akun")
                Spacer(Modifier.height(10.dp))
                val liveVm = state.profiles.count {
                    it.vmState.isNotBlank() && !it.sessionExpired
                }
                val totalUnread = state.profiles.sumOf { it.unreadCount }
                val totalApprovals = state.profiles.sumOf { it.pendingApprovals }
                val expired = state.profiles.count { it.sessionExpired }
                KaitCard {
                    StatRow("VM aktif", "$liveVm dari ${state.profiles.size} akun")
                    StatRow("Pesan belum dibaca", "$totalUnread")
                    StatRow("Persetujuan tertunda", "$totalApprovals")
                    StatRow("Sesi berakhir", "$expired")
                }
                Spacer(Modifier.height(14.dp))
                SectionHeader("Kuota dan tugas per akun")
            }

            items(state.profiles, key = { it.id }) { profile ->
                val syncing = state.quotaSyncing[profile.id] == true
                KaitCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                profile.name,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val q = profile.quota
                            Text(
                                when {
                                    profile.sessionExpired -> "Sesi berakhir"
                                    q == null -> "Belum ada data kuota"
                                    q.unlimited -> "Kuota tanpa batas"
                                    else -> buildString {
                                        append("Mingguan ${q.weeklyUsedPercent?.let { "$it% terpakai" } ?: "-"}")
                                        q.additionalUsedPercent?.let {
                                            append(", tambahan $it% terpakai")
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (profile.sessionExpired) KaitColors.Danger else KaitColors.Ink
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
                        Spacer(Modifier.width(8.dp))
                        KaitButton(
                            if (syncing) "Menyinkronkan..." else "Sinkronkan",
                            variant = KaitButtonVariant.Secondary,
                            enabled = !syncing
                        ) { state.syncQuota(profile.id) }
                    }
                    val q = profile.quota
                    if (q != null && !q.unlimited && q.weeklyUsedPercent != null) {
                        Spacer(Modifier.height(10.dp))
                        QuotaMeter(q.weeklyUsedPercent)
                    }
                    if (profile.quotaStale) {
                        Spacer(Modifier.height(8.dp))
                        KaitTag("Data lama, sinkron gagal", KaitTagTone.Accent)
                    }
                    if (profile.scheduledTasks.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Tugas terjadwal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        profile.scheduledTasks.take(8).forEach { task ->
                            Text(
                                "· $task",
                                style = MaterialTheme.typography.bodySmall,
                                color = KaitColors.Muted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = KaitColors.Muted,
                modifier = Modifier.weight(1f)
            )
            MonoText(
                value,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1.2f),
                textAlign = androidx.compose.ui.text.style.TextAlign.End
            )
        }
        HorizontalDivider(color = KaitColors.Line)
    }
}
