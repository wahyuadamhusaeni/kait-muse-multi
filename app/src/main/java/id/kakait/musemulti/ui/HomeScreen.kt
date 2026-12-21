package id.kakait.musemulti.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.kakait.musemulti.data.AccountProfile
import id.kakait.musemulti.data.CardColors
import id.kakait.musemulti.data.QuotaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Avatar akun: ubin bersudut 12dp dengan warna pilihan pengguna dan inisial
 * yang kontrasnya dihitung, bukan selalu putih. Foto dimuat di latar
 * belakang supaya daftar akun tidak tersendat saat pertama dibuka.
 */
@Composable
fun Avatar(profile: AccountProfile, size: Int = 48) {
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, profile.avatarPath) {
        value = withContext(Dispatchers.IO) {
            profile.avatarPath?.let { path ->
                runCatching {
                    if (File(path).exists()) BitmapFactory.decodeFile(path) else null
                }.getOrNull()
            }
        }
    }
    val tile = Color(CardColors.argbAt(profile.colorIndex))
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.26f).dp))
            .background(tile),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap!!.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                profile.name.trim().take(1).uppercase().ifBlank { "K" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = readableOn(tile)
            )
        }
    }
}

/** Akun dengan sisa kuota mingguan terbanyak yang datanya masih segar. */
private fun bestAccount(profiles: List<AccountProfile>): AccountProfile? =
    profiles.filter { profile ->
        !profile.sessionExpired && !profile.quotaStale && profile.quota != null &&
            (profile.quota.unlimited || profile.quota.weeklyUsedPercent != null)
    }.maxByOrNull { profile ->
        val quota = profile.quota
        if (quota?.unlimited == true) 101 else 100 - (quota?.weeklyUsedPercent ?: 0)
    }

private fun sortByRemaining(profiles: List<AccountProfile>): List<AccountProfile> =
    profiles.sortedWith(
        compareByDescending<AccountProfile> { it.quota?.unlimited == true }
            .thenByDescending { profile ->
                profile.quota?.weeklyUsedPercent?.let { 100 - it } ?: -1
            }
    )

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(state: AppState) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var sortByQuota by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }

    val filtered = state.profiles.filter {
        query.isBlank() ||
            it.name.contains(query, ignoreCase = true) ||
            it.detectedName.contains(query, ignoreCase = true)
    }
    val visible = if (sortByQuota) sortByRemaining(filtered) else filtered
    val best = remember(state.profiles) { bestAccount(state.profiles) }

    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ScreenHeader(
                title = "Akun",
                subtitle = if (state.profiles.isEmpty()) {
                    "Belum ada akun terdaftar"
                } else {
                    "${state.profiles.size} akun, sesi terpisah per profil"
                },
                actions = {
                    KaitButton(
                        "Tambah",
                        onClick = { showAdd = true }
                    )
                }
            )
            Spacer(Modifier.height(14.dp))
            if (!state.canIsolateProfiles) {
                KaitCard(background = KaitColors.DangerSoft) {
                    Text(
                        "WebView di perangkat ini belum mendukung profil terpisah",
                        style = MaterialTheme.typography.titleMedium,
                        color = KaitColors.Danger
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Hanya satu akun yang bisa dipakai sampai Android System WebView diperbarui.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    KaitButton(
                        "Buka Play Store",
                        variant = KaitButtonVariant.Secondary
                    ) {
                        val opened = runCatching {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("market://details?id=com.google.android.webview")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }.isSuccess
                        if (!opened) {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse(
                                            "https://play.google.com/store/apps/details?id=com.google.android.webview"
                                        )
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure { state.toast = "Tidak ada browser untuk membuka Play Store." }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Cari akun") },
                leadingIcon = {
                    Icon(Icons.Filled.Search, contentDescription = null, tint = KaitColors.Muted)
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                KaitButton(
                    if (sortByQuota) "Urut: sisa kuota" else "Urut: daftar",
                    variant = KaitButtonVariant.Secondary
                ) { sortByQuota = !sortByQuota }
                KaitButton(
                    if (state.syncingAll) "Menyinkronkan..." else "Sinkronkan semua",
                    variant = KaitButtonVariant.Secondary,
                    enabled = !state.syncingAll && state.profiles.isNotEmpty()
                ) { state.syncAllQuotas() }
            }
            if (state.syncingAll) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = KaitColors.Accent,
                    trackColor = KaitColors.SurfaceAlt
                )
            }
            if (state.profiles.size > 1 && best != null) {
                Spacer(Modifier.height(14.dp))
                BestAccountCard(state, best)
            }
            if (state.profiles.size > 2) {
                Spacer(Modifier.height(14.dp))
                SectionHeader("Pindah cepat")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    state.profiles.forEach { profile ->
                        QuickAccount(state, profile)
                    }
                }
            }
        }

        if (state.profiles.isEmpty()) {
            item {
                KaitCard {
                    EmptyState(
                        title = "Belum ada akun",
                        body = "Tambahkan akun pertama, lalu masuk ke muse.ai di dalam profil itu. " +
                            "Cookies dan sesi tiap akun disimpan terpisah.",
                        actionText = "Tambah akun",
                        onAction = { showAdd = true }
                    )
                }
            }
        } else if (visible.isEmpty()) {
            item {
                KaitCard {
                    EmptyState(
                        title = "Tidak ada akun yang cocok",
                        body = "Tidak ada nama akun atau companion yang cocok dengan \"$query\".",
                        actionText = "Hapus pencarian",
                        onAction = { query = "" }
                    )
                }
            }
        } else {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${visible.size} dari ${state.profiles.size} akun",
                        style = MaterialTheme.typography.bodySmall,
                        color = KaitColors.Muted
                    )
                }
            }
            items(visible, key = { it.id }) { profile ->
                AccountCard(state, profile)
            }
        }
    }

    if (showAdd) {
        ProfileEditDialog(
            title = "Tambah akun",
            initialName = "",
            initialColor = state.profiles.size % CardColors.names.size,
            onDismiss = { showAdd = false },
            onSave = { name, color ->
                val created = state.addProfile(name, color)
                showAdd = false
                if (created != null) state.openAccount(created.id)
            }
        )
    }
}

@Composable
private fun BestAccountCard(state: AppState, profile: AccountProfile) {
    val quota = profile.quota ?: return
    KaitCard(background = KaitColors.AccentSoft) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Sisa kuota terbanyak",
                    style = MaterialTheme.typography.labelSmall,
                    color = KaitColors.OnAccentSoft
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    profile.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = KaitColors.OnAccentSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (quota.unlimited) "Tanpa batas"
                    else "Sisa ${100 - (quota.weeklyUsedPercent ?: 0)}% mingguan",
                    style = MaterialTheme.typography.bodySmall,
                    color = KaitColors.OnAccentSoft
                )
            }
            Spacer(Modifier.width(12.dp))
            KaitButton(
                "Buka",
                variant = KaitButtonVariant.Secondary
            ) { state.openAccount(profile.id) }
        }
    }
}

@Composable
private fun QuickAccount(state: AppState, profile: AccountProfile) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = "Buka akun ${profile.name}") {
                state.openAccount(profile.id)
            }
            .padding(vertical = 4.dp)
    ) {
        Box {
            Avatar(profile, 48)
            if (profile.unreadCount > 0) {
                UnreadBadge(profile.unreadCount, Modifier.align(Alignment.TopEnd))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            profile.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
        )
        profile.quota?.let { quota ->
            Text(
                if (quota.unlimited) "∞" else quota.weeklyUsedPercent?.let { "sisa ${100 - it}%" } ?: "-",
                style = MaterialTheme.typography.labelSmall,
                color = KaitColors.Muted
            )
        }
    }
}

@Composable
private fun UnreadBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(KaitColors.Danger)
            .semantics { contentDescription = "$count pesan belum dibaca" },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 99) "99+" else "$count",
            color = KaitColors.OnDanger,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountCard(state: AppState, profile: AccountProfile) {
    var menuOpen by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val syncing = state.quotaSyncing[profile.id] == true

    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) state.setAvatarFromUri(profile.id, uri) }

    KaitCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClickLabel = "Buka akun ${profile.name}") {
                        state.openAccount(profile.id)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    Avatar(profile, 48)
                    if (profile.unreadCount > 0) {
                        UnreadBadge(profile.unreadCount, Modifier.align(Alignment.TopEnd))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        profile.name,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = when {
                        profile.sessionExpired -> "Sesi berakhir, login lagi"
                        profile.detectedName.isNotBlank() -> profile.detectedName
                        else -> "Ketuk untuk membuka"
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (profile.sessionExpired) KaitColors.Danger else KaitColors.Muted
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Menu akun ${profile.name}",
                        tint = KaitColors.Ink
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text("Buka akun") }, onClick = {
                        menuOpen = false
                        state.openAccount(profile.id)
                    })
                    DropdownMenuItem(
                        text = { Text("Sinkronkan kuota") },
                        enabled = !syncing,
                        onClick = {
                            menuOpen = false
                            state.syncQuota(profile.id)
                        }
                    )
                    DropdownMenuItem(text = { Text("Ubah nama dan warna") }, onClick = {
                        menuOpen = false
                        showEdit = true
                    })
                    DropdownMenuItem(text = { Text("Avatar dari galeri") }, onClick = {
                        menuOpen = false
                        avatarPicker.launch(
                            PickVisualMediaRequest(
                                ActivityResultContracts.PickVisualMedia.ImageOnly
                            )
                        )
                    })
                    DropdownMenuItem(
                        text = { Text("Bebaskan RAM") },
                        enabled = state.pool.isWarm(profile.id),
                        onClick = {
                            menuOpen = false
                            state.freeRam(profile.id)
                        }
                    )
                    HorizontalDivider()
                    DropdownMenuItem(text = { Text("Reset sesi login") }, onClick = {
                        menuOpen = false
                        confirmReset = true
                    })
                    DropdownMenuItem(
                        text = { Text("Hapus akun", color = KaitColors.Danger) },
                        onClick = {
                            menuOpen = false
                            confirmDelete = true
                        }
                    )
                }
            }
        }

        val hasTags = profile.sessionExpired || profile.quotaStale ||
            profile.pendingApprovals > 0 || profile.vmState.isNotBlank() ||
            state.pool.isWarm(profile.id)
        if (hasTags) {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (profile.sessionExpired) KaitTag("Sesi berakhir", KaitTagTone.Danger)
                if (profile.quotaStale) KaitTag("Data lama", KaitTagTone.Accent)
                if (profile.pendingApprovals > 0) {
                    KaitTag("${profile.pendingApprovals} persetujuan", KaitTagTone.Accent)
                }
                if (profile.vmState.isNotBlank()) KaitTag("VM ${profile.vmState}")
                if (state.pool.isWarm(profile.id)) KaitTag("Di memori", KaitTagTone.Good)
            }
        }

        val quota = profile.quota
        Spacer(Modifier.height(12.dp))
        if (quota == null) {
            Text(
                "Belum ada data kuota. Sinkronkan untuk membaca sisa kuota akun ini.",
                style = MaterialTheme.typography.bodyMedium,
                color = KaitColors.Muted
            )
        } else {
            QuotaBlock(quota)
        }

        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KaitButton("Buka akun") { state.openAccount(profile.id) }
            KaitButton(
                if (syncing) "Menyinkronkan..." else "Sinkronkan kuota",
                variant = KaitButtonVariant.Secondary,
                enabled = !syncing
            ) { state.syncQuota(profile.id) }
        }
    }

    if (showEdit) {
        ProfileEditDialog(
            title = "Ubah akun",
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
            text = "Profil dan sesi login akun ini dihapus dari perangkat. " +
                "Akun Muse-nya sendiri tidak terhapus.",
            confirmText = "Hapus akun",
            danger = true,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                state.deleteProfile(profile.id)
            }
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = "Reset sesi ${profile.name}?",
            text = "Cookies dan storage profil ini dibersihkan. Kamu harus login lagi di akun ini.",
            confirmText = "Reset sesi",
            danger = true,
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                state.resetSession(profile.id)
            }
        )
    }
}

@Composable
private fun QuotaBlock(quota: QuotaInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Kuota mingguan",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        MonoText(
            when {
                quota.unlimited -> "Tanpa batas"
                quota.weeklyUsedPercent != null -> "${quota.weeklyUsedPercent}% terpakai"
                else -> "-"
            },
            style = MaterialTheme.typography.titleMedium
        )
    }
    if (!quota.unlimited) {
        Spacer(Modifier.height(6.dp))
        QuotaMeter(quota.weeklyUsedPercent)
    }
    val reset = quota.weeklyResetText
    val synced = if (quota.syncedAtMillis > 0) {
        "Sinkron " + SimpleDateFormat("d MMM HH:mm", Locale("id", "ID"))
            .format(Date(quota.syncedAtMillis))
    } else ""
    if (reset.isNotBlank() || synced.isNotBlank() || quota.planName.isNotBlank()) {
        Spacer(Modifier.height(6.dp))
        Row {
            Text(
                listOf(
                    reset.takeIf { it.isNotBlank() }?.let { "Reset $it" } ?: "",
                    synced
                ).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = KaitColors.Muted,
                modifier = Modifier.weight(1f)
            )
            if (quota.planName.isNotBlank()) {
                Text(
                    "Paket ${quota.planName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = KaitColors.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
    if (quota.additionalUsedPercent != null || quota.additionalLeftText.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Kuota tambahan",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            MonoText(
                quota.additionalUsedPercent?.let { "$it% terpakai" } ?: "-",
                style = MaterialTheme.typography.titleMedium
            )
        }
        if (quota.additionalUsedPercent != null) {
            Spacer(Modifier.height(6.dp))
            QuotaMeter(quota.additionalUsedPercent)
        }
        val left = listOf(
            quota.additionalLeftText,
            if (quota.additionalPermanent) "permanen" else ""
        ).filter { it.isNotBlank() }.joinToString(", ")
        if (left.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(left, style = MaterialTheme.typography.bodySmall, color = KaitColors.Muted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val valid = name.trim().isNotEmpty()
    AlertDialog(
        modifier = rememberEscapeDismiss(onDismiss),
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(48) },
                    label = { Text("Nama akun") },
                    singleLine = true,
                    isError = !valid && name.isNotEmpty(),
                    supportingText = { Text("${name.length}/48") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text("Warna kartu", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CardColors.argb.forEachIndexed { index, argb ->
                        val selected = index == color
                        val swatch = Color(argb)
                        Box(
                            Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) KaitColors.Ink else KaitColors.LineStrong,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .selectable(
                                    selected = selected,
                                    role = Role.RadioButton,
                                    onClick = { color = index }
                                )
                                .semantics {
                                    contentDescription = "Warna ${CardColors.names[index]}"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = readableOn(swatch)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Terpilih: ${CardColors.names[color]}",
                    style = MaterialTheme.typography.bodySmall,
                    color = KaitColors.Muted
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name.trim(), color) },
                enabled = valid
            ) { Text("Simpan", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
