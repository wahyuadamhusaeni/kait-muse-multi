package id.kakait.musemulti.ui

import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import id.kakait.musemulti.data.CardColors
import id.kakait.musemulti.web.WebPool

/**
 * Ruang kerja satu akun: toolbar atas plus WebView profil.
 * Tombol Chats, Search, Settings memicu elemen web muse.ai.
 */
@Composable
fun WorkspaceScreen(state: AppState, accountId: String) {
    val profile = state.profile(accountId) ?: run {
        state.closeWorkspace()
        return
    }
    var switcherOpen by remember { mutableStateOf(false) }

    BackHandler {
        val webView = state.pool.peek(accountId)
        if (webView != null && webView.canGoBack()) webView.goBack()
        else state.closeWorkspace()
    }

    Column(Modifier.fillMaxSize().background(KaitColors.Paper)) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(CardColors.argbAt(profile.colorIndex)))
                .border(2.dp, KaitColors.Ink)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { state.closeWorkspace() }) {
                Icon(Icons.Filled.Home, contentDescription = "Beranda")
            }
            Box(Modifier.weight(1f)) {
                Row(
                    Modifier.clickable { switcherOpen = true }.padding(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Avatar(profile, 34)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            profile.name, maxLines = 1,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Black
                        )
                        val quotaText = profile.quota?.weeklyUsedPercent
                            ?.let { "Weekly $it% terpakai" }
                        if (quotaText != null) {
                            Text(quotaText, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = "Ganti akun")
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
            IconButton(onClick = { state.syncQuota(accountId) }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Sinkron kuota")
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ToolbarChip("Muat Ulang") { state.pool.peek(accountId)?.reload() }
            ToolbarChip("Chats") {
                state.pool.triggerWebAction(accountId, "hatch-chat-switcher-trigger")
            }
            ToolbarChip("Search") {
                state.pool.triggerWebAction(accountId, "hatch-nav-search")
            }
            ToolbarChip("Settings") {
                state.pool.triggerWebAction(accountId, "hatch-dock-more")
            }
            ToolbarChip("Beranda Muse") {
                state.pool.peek(accountId)?.loadUrl(WebPool.HOME_URL)
            }
            ToolbarChip("Bebaskan RAM") {
                state.freeRam(accountId)
                state.closeWorkspace()
            }
        }

        AndroidView(
            factory = { state.pool.obtain(profile) },
            update = { webView: WebView ->
                val current = state.pool.obtain(profile)
                if (webView !== current) {
                    // Profil berganti, AndroidView dibuat ulang oleh key di pemanggil.
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ToolbarChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(KaitColors.White, RoundedCornerShape(50))
            .border(2.dp, KaitColors.Ink, RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
