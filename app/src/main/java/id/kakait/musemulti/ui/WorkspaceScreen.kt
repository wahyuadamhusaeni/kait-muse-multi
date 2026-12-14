package id.kakait.musemulti.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.kakait.musemulti.web.WebPool

/**
 * Ruang kerja satu akun.
 * Bar atas ringkas: kembali, nama akun sekaligus ganti akun, sinkron kuota.
 * Bar bawah untuk aksi utama supaya enak dijangkau satu tangan:
 * Chats, Search, Beranda Muse, Muat Ulang, Settings, menu lain-lain.
 * Tombol Chats, Search, Settings memicu elemen web muse.ai.
 */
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

    BackHandler {
        val webView = state.pool.peek(accountId)
        if (webView != null && webView.canGoBack()) webView.goBack()
        else state.closeWorkspace()
    }

    Column(Modifier.fillMaxSize().background(KaitColors.Paper)) {
        // Bar atas. Warna kartu akun mengisi sampai ke status bar,
        // isi bar diberi statusBarsPadding supaya tidak mepet ke atas.
        Box(
            Modifier
                .fillMaxWidth()
                .background(KaitColors.White)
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
                            .clickable { switcherOpen = true }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Avatar(profile, 38)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f, fill = false)) {
                            Text(
                                profile.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold, color = KaitColors.Ink
                            )
                            val quotaText = profile.quota?.weeklyUsedPercent
                                ?.let { "Weekly $it% terpakai" }
                            if (quotaText != null) {
                                Text(
                                    quotaText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KaitColors.Muted
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = "Ganti akun",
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
                                        other.name +
                                            (other.quota?.weeklyUsedPercent
                                                ?.let { "  (weekly $it%)" } ?: "")
                                    )
                                },
                                onClick = {
                                    switcherOpen = false
                                    state.openAccount(other.id)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { state.syncQuota(accountId) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Sync, contentDescription = "Sinkron kuota", tint = KaitColors.Ink)
                }
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            AndroidView(
                factory = { ctx -> state.pool.obtain(profile, ctx) },
                update = { webView: WebView ->
                    webView.resumeTimers()
                    webView.onResume()
                },
                onRelease = { webView: WebView ->
                    webView.onPause()
                    (webView.parent as? android.view.ViewGroup)?.removeView(webView)
                },
                modifier = Modifier.fillMaxSize()
            )

            val progress = state.pageProgress[accountId] ?: 0
            val error = state.pageErrors[accountId]
            if (error != null) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                        .shadow(6.dp, RoundedCornerShape(20.dp), clip = false)
                        .background(KaitColors.White, RoundedCornerShape(20.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Halaman bermasalah",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ToolbarChip("Muat Ulang") {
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
                        ToolbarChip("Beranda Muse") {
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
                        .background(KaitColors.White)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        "Memuat muse.ai... $progress%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        color = KaitColors.Ink,
                        trackColor = KaitColors.Paper
                    )
                }
            }
        }

        // Bar bawah aksi utama, aman dari gesture bar.
        Box(
            Modifier
                .fillMaxWidth()
                .background(KaitColors.White)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomAction(Icons.AutoMirrored.Filled.Chat, "Chats", Modifier.weight(1f)) {
                    state.pool.triggerWebAction(accountId, "hatch-chat-switcher-trigger")
                }
                BottomAction(Icons.Filled.Search, "Search", Modifier.weight(1f)) {
                    state.pool.triggerWebAction(accountId, "hatch-nav-search")
                }
                BottomAction(Icons.Filled.Home, "Beranda", Modifier.weight(1f)) {
                    state.pool.peek(accountId)?.loadUrl(WebPool.HOME_URL)
                }
                BottomAction(Icons.Filled.Refresh, "Muat Ulang", Modifier.weight(1f)) {
                    state.pool.peek(accountId)?.reload()
                }
                BottomAction(Icons.Filled.Settings, "Settings", Modifier.weight(1f)) {
                    state.pool.triggerWebAction(accountId, "hatch-dock-more")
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
                            text = { Text("Sinkron kuota") },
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
    onClick: () -> Unit
) {
    Column(
        modifier
            .clickable { onClick() }
            .heightIn(min = 56.dp)
            .padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = KaitColors.Ink, modifier = Modifier.size(24.dp))
        Text(
            label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = KaitColors.Ink,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToolbarChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(KaitColors.Paper, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
