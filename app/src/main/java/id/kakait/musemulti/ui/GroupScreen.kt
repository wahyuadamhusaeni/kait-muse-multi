package id.kakait.musemulti.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.CardColors

/**
 * Tab Grup: satu prompt dikirim paralel ke beberapa akun terpilih.
 * Orkestrasi murni lokal lewat WebView tiap profil, tanpa server luar.
 * State disimpan di AppState supaya balasan tidak hilang saat pindah tab
 * dan pemantauan tetap jalan sampai selesai atau dihentikan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupScreen(state: AppState) {
    val group = state.group
    val selectedCount = state.profiles.count { group.selected[it.id] == true }

    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader(
                title = "Grup",
                subtitle = "Satu prompt untuk beberapa akun Muse. Semua berjalan lokal di perangkat ini."
            )
            Spacer(Modifier.height(14.dp))
            if (state.profiles.isEmpty()) {
                KaitCard {
                    EmptyState(
                        title = "Belum ada akun",
                        body = "Tambahkan akun dulu di tab Akun untuk memakai Grup."
                    )
                }
            } else {
                SectionHeader(
                    "Penerima",
                    action = {
                        Text(
                            "$selectedCount dari ${state.profiles.size} dipilih",
                            style = MaterialTheme.typography.bodySmall,
                            color = KaitColors.Muted
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                KaitCard {
                    state.profiles.forEachIndexed { index, profile ->
                        if (index > 0) {
                            Box(Modifier.fillMaxWidth().height(1.dp).background(KaitColors.Line))
                        }
                        RecipientRow(
                            profile = profile,
                            checked = group.selected[profile.id] == true,
                            onCheckedChange = { group.selected[profile.id] = it }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        KaitButton(
                            "Pilih semua",
                            variant = KaitButtonVariant.Secondary,
                            enabled = selectedCount < state.profiles.size
                        ) {
                            state.profiles.forEach { group.selected[it.id] = true }
                        }
                        KaitButton(
                            "Kosongkan",
                            variant = KaitButtonVariant.Ghost,
                            enabled = selectedCount > 0
                        ) { group.selected.clear() }
                    }
                }
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = group.prompt,
                    onValueChange = { group.prompt = it.take(4000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Prompt") },
                    placeholder = { Text("Tulis pertanyaan yang sama untuk semua akun terpilih") },
                    minLines = 3,
                    maxLines = 6,
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KaitButton(
                        if (group.sending) "Mengirim dan memantau..." else "Kirim ke grup",
                        enabled = !group.sending && selectedCount > 0 && group.prompt.isNotBlank()
                    ) { state.sendGroup() }
                    if (group.sending) {
                        KaitButton(
                            "Hentikan",
                            variant = KaitButtonVariant.Secondary
                        ) { state.cancelGroup() }
                    }
                }
                if (group.sending) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = KaitColors.Accent,
                        trackColor = KaitColors.SurfaceAlt
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Balasan dipantau sampai 3 menit. Kamu boleh pindah tab; " +
                            "pemantauan tetap berjalan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KaitColors.Muted
                    )
                }
                if (group.messages.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    SectionHeader("Balasan")
                }
            }
        }
        items(group.messages, key = { it.id }) { message ->
            GroupMessageCard(message)
        }
    }
}

@Composable
private fun RecipientRow(
    profile: AccountProfile,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .heightIn(min = 52.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(4.dp))
        Avatar(profile, 34)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                profile.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val quotaText = when {
                profile.sessionExpired -> "Sesi berakhir"
                profile.quota?.unlimited == true -> "Kuota tanpa batas"
                profile.quota?.weeklyUsedPercent != null ->
                    "Sisa ${100 - profile.quota.weeklyUsedPercent}% mingguan"
                else -> "Belum ada data kuota"
            }
            Text(
                quotaText,
                style = MaterialTheme.typography.bodySmall,
                color = if (profile.sessionExpired) KaitColors.Danger else KaitColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GroupMessageCard(message: GroupMessage) {
    KaitCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(CardColors.argbAt(message.colorIndex)))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                message.accountName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            when {
                message.pending -> KaitTag("Menunggu", KaitTagTone.Accent)
                message.failed -> KaitTag("Gagal", KaitTagTone.Danger)
            }
        }
        Spacer(Modifier.height(8.dp))
        SelectionContainer {
            Text(
                message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (message.failed) KaitColors.Danger else KaitColors.Ink
            )
        }
    }
}
