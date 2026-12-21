package id.kakait.musemulti.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.kakait.musemulti.web.WebPool

/**
 * Ruang kerja satu akun.
 * Bar atas ringkas: kembali, nama akun sekaligus ganti akun, sinkron kuota.
 * Bar bawah untuk aksi utama supaya enak dijangkau satu tangan:
 * Chat, Cari, Beranda, Muat ulang, Menu Muse, dan Lainnya.
 * Tombol Chat, Cari, Menu Muse memicu elemen web muse.ai dan memberi tahu
 * bila elemen itu tidak ditemukan, bukan diam saja.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkspaceScreen(state: AppState, accountId: String) {
    val profile = state.profile(accountId)
    if (profile == null) {
        LaunchedEffect(accountId) { state.closeWorkspace() }
        return
    }
    LaunchedEffect(accountId) { state.pool.setActive(accountId, true) }
    var switcherOpen by remember { mutableStateOf(false) }
    var overflowOpen by remember { mutableStateOf(false) }
    val syncing = state.quotaSyncing[accountId] == true

    BackHandler {
        val webView = state.pool.peek(accountId)
        if (webView != null && webView.canGoBack()) webView.goBack()
        else state.closeWorkspace()
    }

    fun trigger(testId: String, label: String) {
        state.pool.triggerWebAction(accountId, testId) { found ->
            if (!found) {
                state.toast = "Tombol $label tidak ditemukan di halaman Muse. " +
                    "Buka halaman utama Muse lalu coba lagi."
            }
        }
    }

    Column(Modifier.fillMaxSize().background(KaitColors.Paper)) {
        // Bar atas: permukaan penuh sampai status bar, isi diberi padding aman.
        Column(
            Modifier
                .fillMaxWidth()
                .background(KaitColors.Surface)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { state.closeWorkspace() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali ke daftar akun",
                        tint = KaitColors.Ink
                    )
                }
                Box(Modifier.weight(1f)) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClickLabel = "Ganti akun") {
                                switcherOpen = true
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(profile, 36)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                profile.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                color = KaitColors.Ink
                            )
                            val quotaText = when {
                                profile.quota?.unlimited == true -> "Tanpa batas"
                                profile.quota?.weeklyUsedPercent != null ->
                                    "Sisa ${100 - profile.quota.weeklyUsedPercent}% mingguan"
                                else -> "Belum ada data kuota"
                            }
                            Text(
                                quotaText,
                                style = MaterialTheme.typography.bodySmall,
                                color = KaitColors.Muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            tint = KaitColors.Ink
                        )
                    }
                    DropdownMenu(
                        expanded = switcherOpen,
                        onDismissRequest = { switcherOpen = false }
                    ) {
                        state.profiles.forEach { other ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        other.name + (other.quota?.weeklyUsedPercent
                                            ?.let { "  (sisa ${100 - it}%)" } ?: "")
                                    )
                                },
                                leadingIcon = {
                                    if (other.id == accountId) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Akun aktif",
                                            tint = KaitColors.Accent
                                        )
                                    }
                                },
                                onClick = {
                                    switcherOpen = false
                                    if (other.id != accountId) state.openAccount(other.id)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { state.syncQuota(accountId) },
                    enabled = !syncing,
                    modifier = Modifier.size(48.dp)
                ) {
                    if (syncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = KaitColors.Accent
                        )
                    } else {
                        Icon(
                            Icons.Filled.Sync,
                            contentDescription = "Sinkronkan kuota",
                            tint = KaitColors.Ink
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(KaitColors.Line))
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                factory = { ctx -> state.pool.obtain(profile, ctx) },
                update = { webView: WebView -> webView.requestLayout() },
                onRelease = { webView: WebView ->
                    webView.onPause()
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                },
                modifier = Modifier.fillMaxSize()
            )

            val progress = state.pageProgress[accountId] ?: 0
            val error = state.pageErrors[accountId]
            if (error != null) {
                KaitCard(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                ) {
                    Text(
                        "Halaman bermasalah",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KaitButton("Muat ulang") {
                            state.pageErrors[accountId] = null
                            val webView = state.pool.peek(accountId)
                            if (webView == null ||
                                webView.url.isNullOrBlank() ||
                                webView.url == "about:blank"
                            ) {
                                webView?.loadUrl(WebPool.HOME_URL)
                            } else {
                                webView.reload()
                            }
                        }
                        KaitButton("Beranda Muse", variant = KaitButtonVariant.Secondary) {
                            state.pageErrors[accountId] = null
                            state.pool.peek(accountId)?.loadUrl(WebPool.HOME_URL)
                        }
                    }
                }
            } else if (progress in 1..99) {
                Column(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(KaitColors.Surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        "Memuat muse.ai... $progress%",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = KaitColors.Accent,
                        trackColor = KaitColors.SurfaceAlt
                    )
                }
            }
        }

        // Bar bawah aksi utama, aman dari gesture bar.
        Column(
            Modifier
                .fillMaxWidth()
                .background(KaitColors.Surface)
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(KaitColors.Line))
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomAction(Icons.AutoMirrored.Filled.Chat, "Chat", Modifier.weight(1f)) {
                    trigger("hatch-chat-switcher-trigger", "Chat")
                }
                BottomAction(Icons.Filled.Search, "Cari", Modifier.weight(1f)) {
                    trigger("hatch-nav-search", "Cari")
                }
                BottomAction(Icons.Filled.Home, "Beranda", Modifier.weight(1f)) {
                    val webView = state.pool.peek(accountId)
                    if (webView == null) state.toast = "Halaman belum siap."
                    else webView.loadUrl(WebPool.HOME_URL)
                }
                BottomAction(
                    Icons.Filled.Refresh,
                    "Muat",
                    Modifier.weight(1f),
                    onClickLabel = "Muat ulang"
                ) {
                    val webView = state.pool.peek(accountId)
                    if (webView == null) state.toast = "Halaman belum siap."
                    else if (webView.url.isNullOrBlank() || webView.url == "about:blank") {
                        webView.loadUrl(WebPool.HOME_URL)
                    } else webView.reload()
                }
                BottomAction(
                    Icons.Filled.Menu,
                    "Menu",
                    Modifier.weight(1f),
                    onClickLabel = "Menu Muse"
                ) {
                    trigger("hatch-dock-more", "Menu Muse")
                }
                Box(Modifier.weight(1f)) {
                    BottomAction(Icons.Filled.MoreVert, "Lainnya", Modifier.fillMaxWidth()) {
                        overflowOpen = true
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Sinkronkan kuota") },
                            enabled = !syncing,
                            onClick = {
                                overflowOpen = false
                                state.syncQuota(accountId)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Bebaskan RAM akun ini") },
                            onClick = {
                                overflowOpen = false
                                state.freeRam(accountId)
                                state.closeWorkspace()
                            }
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Kembali ke daftar akun") },
                            onClick = {
                                overflowOpen = false
                                state.closeWorkspace()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClickLabel: String = label,
    onClick: () -> Unit
) {
    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = onClickLabel) { onClick() }
            .heightIn(min = 56.dp)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = KaitColors.Ink,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = KaitColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
