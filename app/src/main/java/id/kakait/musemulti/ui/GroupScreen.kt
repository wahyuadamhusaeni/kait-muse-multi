package id.kakait.musemulti.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.kakait.musemulti.data.CardColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class GroupMessage(
    val accountId: String,
    val accountName: String,
    val colorIndex: Int,
    var text: String,
    var pending: Boolean,
    var baselineReply: String = "",
    var stablePolls: Int = 0
)

/**
 * Tab Grup: satu prompt dikirim paralel ke beberapa akun terpilih.
 * Orkestrasi murni lokal lewat WebView tiap profil, tanpa server luar.
 * Balasan dibaca berkala dari pesan asisten terakhir tiap akun.
 */
@Composable
fun GroupScreen(state: AppState) {
    val selected = remember { mutableStateMapOf<String, Boolean>() }
    var prompt by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val messages = remember { mutableStateListOf<GroupMessage>() }
    val scope = rememberCoroutineScope()

    fun send() {
        val targets = state.profiles.filter { selected[it.id] == true }
        if (targets.isEmpty()) {
            state.toast = "Pilih minimal satu akun dulu."
            return
        }
        if (prompt.isBlank()) {
            state.toast = "Tulis prompt dulu."
            return
        }
        sending = true
        val text = prompt.trim()
        targets.forEach { profile ->
            val entry = GroupMessage(
                profile.id, profile.name, profile.colorIndex,
                "Mengirim prompt...", pending = true
            )
            messages.add(0, entry)
            // Catat balasan lama supaya tidak dikira balasan baru.
            state.pool.readLastReply(profile.id) { entry.baselineReply = it }
            state.pool.sendGroupPrompt(profile, text) { result ->
                if (result != "sent") {
                    entry.text = "Gagal mengirim ($result). " +
                        "Buka akun ini sekali dan pastikan sudah login, lalu coba lagi."
                    entry.pending = false
                    refresh(messages)
                }
            }
        }
        prompt = ""
        // Pantau balasan tiap akun selama maksimal 3 menit.
        scope.launch {
            val deadline = System.currentTimeMillis() + 180_000
            while (System.currentTimeMillis() < deadline &&
                messages.any { it.pending }
            ) {
                delay(4_000)
                messages.filter { it.pending }.forEach { entry ->
                    state.pool.readLastReply(entry.accountId) { reply ->
                        if (reply.isNotBlank() && reply != entry.baselineReply) {
                            if (reply == entry.text) {
                                entry.stablePolls++
                                // Teks tidak berubah dua kali pantau,
                                // anggap balasan selesai.
                                if (entry.stablePolls >= 2) entry.pending = false
                            } else {
                                entry.text = reply
                                entry.stablePolls = 0
                            }
                            refresh(messages)
                        }
                    }
                }
            }
            messages.forEach { entry ->
                if (entry.pending && entry.text == "Mengirim prompt...") {
                    entry.text = "Belum ada balasan terbaca. Buka akun ini " +
                        "untuk melihat langsung."
                }
                entry.pending = false
            }
            refresh(messages)
            sending = false
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Text("Grup Multi-Akun", style = MaterialTheme.typography.headlineLarge)
            Text(
                "Satu prompt untuk beberapa akun Muse sekaligus. " +
                    "Semua berjalan lokal di perangkat ini.",
                style = MaterialTheme.typography.bodyMedium, color = KaitColors.Muted
            )
            Spacer(Modifier.height(12.dp))
            if (state.profiles.isEmpty()) {
                NeoCard(background = KaitColors.Peach) {
                    Text("Tambah akun dulu di tab Akun untuk memakai Grup.")
                }
            } else {
                NeoCard {
                    Text("Pilih akun penerima", style = MaterialTheme.typography.titleMedium)
                    state.profiles.forEach { profile ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected[profile.id] =
                                        selected[profile.id] != true
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Checkbox(
                                checked = selected[profile.id] == true,
                                onCheckedChange = { selected[profile.id] = it }
                            )
                            Avatar(profile, 34)
                            Spacer(Modifier.padding(horizontal = 4.dp))
                            Text(profile.name, Modifier.weight(1f))
                            profile.quota?.weeklyUsedPercent?.let {
                                NeoChip("weekly $it%")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NeoButton("Pilih Semua", background = KaitColors.Mint) {
                            state.profiles.forEach { selected[it.id] = true }
                        }
                        NeoButton("Kosongkan", background = KaitColors.Paper) {
                            selected.clear()
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = prompt, onValueChange = { prompt = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Tulis prompt untuk semua akun terpilih") },
                    minLines = 3, maxLines = 6,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                NeoButton(
                    if (sending) "Mengirim dan memantau balasan..." else "Kirim ke Grup",
                    background = KaitColors.Amber,
                    enabled = !sending
                ) { send() }
                if (messages.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    SectionTitle("Balasan")
                }
            }
        }
        items(messages.toList(), key = { it.accountId + it.hashCode() }) { message ->
            NeoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(12.dp)
                            .background(
                                Color(CardColors.argbAt(message.colorIndex)),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.padding(horizontal = 5.dp))
                    Text(
                        message.accountName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (message.pending) NeoChip("menunggu", KaitColors.Lilac)
                }
                Spacer(Modifier.height(6.dp))
                Text(message.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

/** Paksa recompose daftar pesan yang isinya berubah di tempat. */
private fun refresh(messages: MutableList<GroupMessage>) {
    if (messages.isEmpty()) return
    val first = messages[0]
    messages[0] = first.copy()
}
