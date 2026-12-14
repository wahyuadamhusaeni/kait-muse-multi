package id.kakait.musemulti.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.CardColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Avatar(profile: AccountProfile, size: Int = 52) {
    val bitmap = remember(profile.avatarPath) {
        profile.avatarPath?.let { path ->
            runCatching {
                if (File(path).exists()) BitmapFactory.decodeFile(path) else null
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(Color(CardColors.argbAt(profile.colorIndex))),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(), contentDescription = profile.name,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
            )
        } else {
            Text(
                profile.name.trim().take(1).uppercase().ifBlank { "K" },
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
fun HomeScreen(state: AppState) {
    var query by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    val filtered = state.profiles.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            it.detectedName.contains(query, ignoreCase = true)
    }

    LazyColumn(
        Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Text("Kait Muse Multi", style = MaterialTheme.typography.headlineLarge)
            Text(
                "${state.profiles.size} akun, sesi terisolasi per profil.",
                style = MaterialTheme.typography.bodyMedium, color = KaitColors.Muted
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Cari akun") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Cari", tint = KaitColors.Muted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NeoButton("+ Tambah Akun", background = KaitColors.Amber) { showAdd = true }
                NeoButton("Sinkron Semua Kuota", background = KaitColors.Mint) {
                    state.syncAllQuotas()
                }
            }
            if (state.profiles.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                SectionTitle("Grid Mini")
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    state.profiles.forEach { profile ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { state.openAccount(profile.id) }
                                .padding(vertical = 4.dp)
                        ) {
                            Box {
                                Avatar(profile, 52)
                                if (profile.unreadCount > 0) {
                                    Box(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .size(20.dp)
                                            .background(Color(0xFFE5484D), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            "${profile.unreadCount}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Text(
                                profile.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            profile.quota?.weeklyUsedPercent?.let {
                                Text("$it% weekly", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                SectionTitle("Kartu Akun")
            }
        }

        if (filtered.isEmpty()) {
            item {
                NeoCard(background = KaitColors.Peach) {
                    Text(
                        if (state.profiles.isEmpty())
                            "Belum ada akun. Ketuk Tambah Akun, lalu login muse.ai di profil itu."
                        else "Tidak ada akun yang cocok dengan pencarian.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { profile ->
            AccountCard(state, profile)
        }
        item { Spacer(Modifier.height(90.dp)) }
    }

    if (showAdd) {
        ProfileEditDialog(
            title = "Tambah Akun",
            initialName = "",
            initialColor = state.profiles.size % CardColors.names.size,
            onDismiss = { showAdd = false },
            onSave = { name, color ->
                val created = state.addProfile(name, color)
                showAdd = false
                state.openAccount(created.id)
            }
        )
    }
}

@Composable
private fun AccountCard(state: AppState, profile: AccountProfile) {
    var menuOpen by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) state.setAvatarFromUri(profile.id, uri) }

    NeoCard(onClick = { state.openAccount(profile.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                val subtitle = when {
                    profile.sessionExpired -> "Sesi kedaluwarsa, login lagi"
                    profile.detectedName.isNotBlank() -> profile.detectedName
                    else -> "Ketuk untuk membuka"
                }
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, color = KaitColors.Muted)
            }
            if (profile.unreadCount > 0) {
                NeoChip("${profile.unreadCount} baru", Color(0xFFD62828).copy(alpha = 0.25f))
                Spacer(Modifier.width(6.dp))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Menu akun", tint = KaitColors.Ink)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Buka akun") }, onClick = {
                        menuOpen = false; state.openAccount(profile.id)
                    })
                    DropdownMenuItem(text = { Text("Sinkron kuota") }, onClick = {
                        menuOpen = false; state.syncQuota(profile.id)
                    })
                    DropdownMenuItem(text = { Text("Ubah nama dan warna") }, onClick = {
                        menuOpen = false; showEdit = true
                    })
                    DropdownMenuItem(text = { Text("Avatar dari galeri") }, onClick = {
                        menuOpen = false
                        avatarPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    })
                    DropdownMenuItem(text = { Text("Bebaskan RAM") }, onClick = {
                        menuOpen = false; state.freeRam(profile.id)
                    })
                    DropdownMenuItem(text = { Text("Reset sesi login") }, onClick = {
                        menuOpen = false; confirmReset = true
                    })
                    DropdownMenuItem(text = { Text("Hapus akun") }, onClick = {
                        menuOpen = false; confirmDelete = true
                    })
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (state.pool.isWarm(profile.id)) NeoChip("RAM aktif", KaitColors.Mint)
            else NeoChip("RAM bebas")
            if (profile.vmState.isNotBlank()) {
                NeoChip("VM ${profile.vmState}", KaitColors.Sky)
            }
            if (profile.pendingApprovals > 0) {
                NeoChip("${profile.pendingApprovals} approval", KaitColors.Pink)
            }
            if (profile.sessionExpired) NeoChip("Kedaluwarsa", KaitColors.Brick)
        }

        val quota = profile.quota
        Spacer(Modifier.height(10.dp))
        if (quota == null) {
            Text(
                "Kuota belum tersinkron.",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Weekly ${quota.weeklyUsedPercent?.let { "$it% terpakai" } ?: "-"}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (quota.weeklyResetText.isNotBlank()) {
                    Text("Reset ${quota.weeklyResetText}", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(4.dp))
            QuotaBar(quota.weeklyUsedPercent)
            if (quota.additionalUsedPercent != null || quota.additionalLeftText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Additional ${quota.additionalUsedPercent?.let { "$it% terpakai" } ?: ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        listOf(quota.additionalLeftText,
                            if (quota.additionalPermanent) "permanen" else "")
                            .filter { it.isNotBlank() }.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(4.dp))
                QuotaBar(quota.additionalUsedPercent)
            }
            if (quota.syncedAtMillis > 0) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Sinkron " + SimpleDateFormat("d MMM HH:mm", Locale("id", "ID"))
                        .format(Date(quota.syncedAtMillis)) +
                        if (quota.planName.isNotBlank()) ", paket ${quota.planName}" else "",
                    style = MaterialTheme.typography.bodySmall, color = KaitColors.Muted
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NeoButton("Buka", background = KaitColors.Amber) { state.openAccount(profile.id) }
            NeoButton(
                if (state.quotaSyncingId == profile.id) "Menyinkron..." else "Sinkron Kuota",
                background = KaitColors.Paper
            ) { state.syncQuota(profile.id) }
        }
    }

    if (showEdit) {
        ProfileEditDialog(
            title = "Ubah Akun",
            initialName = profile.name,
            initialColor = profile.colorIndex,
            onDismiss = { showEdit = false },
            onSave = { name, color ->
                state.renameProfile(profile.id, name)
                state.setColor(profile.id, color)
                showEdit = false
            }
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Hapus akun ${profile.name}?",
            text = "Profil dan sesi login akun ini dihapus dari perangkat. Akun Muse-nya sendiri tidak terhapus.",
            confirmText = "Hapus",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; state.deleteProfile(profile.id) }
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset sesi ${profile.name}?",
            text = "Cookies dan storage profil ini dibersihkan. Kamu harus login lagi di akun ini.",
            confirmText = "Reset Sesi",
            onDismiss = { confirmReset = false },
            onConfirm = { confirmReset = false; state.resetSession(profile.id) }
        )
    }
}

@Composable
fun ProfileEditDialog(
    title: String,
    initialName: String,
    initialColor: Int,
    onDismiss: () -> Unit,
    onSave: (String, Int) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableIntStateOf(initialColor) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nama akun") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Warna kartu", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardColors.argb.forEachIndexed { index, argb ->
                        Box(
                            Modifier
                                .size(48.dp)
                                .background(Color(argb), CircleShape)
                                .border(
                                    if (index == color) 3.dp else 0.dp,
                                    KaitColors.Amber, CircleShape
                                )
                                .clickable { color = index }
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(CardColors.names[color], style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, color) }) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
