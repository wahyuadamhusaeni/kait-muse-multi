package id.kakait.musemulti.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.kakait.musemulti.BuildConfig
import id.kakait.musemulti.data.ProfileTransfer
import id.kakait.musemulti.update.GitHubUpdate
import id.kakait.musemulti.update.ReleaseInfo
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPinDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }
    var biometricOn by remember { mutableStateOf(state.settings.biometricEnabled) }
    var notificationsOn by remember { mutableStateOf(state.settings.notificationsEnabled) }
    var hasPin by remember { mutableStateOf(state.settings.hasPin) }
    var hasRecovery by remember { mutableStateOf(state.settings.hasRecoveryCode) }
    var issuedCode by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(
                        ProfileTransfer.exportJson(state.profiles)
                            .toByteArray(Charsets.UTF_8)
                    )
                }
                state.toast = "Daftar profil diekspor tanpa sesi login."
            }.onFailure { state.toast = "Ekspor gagal: ${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.readText()
                    ?: throw IllegalStateException("File kosong")
                state.importProfiles(ProfileTransfer.importJson(raw))
            }.onFailure { state.toast = "Impor gagal: ${it.message}" }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Spacer(Modifier.height(28.dp))
            Text("Setelan", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))

            NeoCard {
                Text("Keamanan", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (hasPin) "Kunci PIN aktif. Aplikasi meminta PIN saat dibuka."
                    else "Kunci PIN belum aktif. Aktifkan untuk menjaga sesi banyak akun.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeoButton(
                        if (hasPin) "Ganti PIN" else "Aktifkan PIN",
                        background = KaitColors.Amber
                    ) { showPinDialog = true }
                    if (hasPin) {
                        NeoButton("Matikan PIN", background = KaitColors.Pink) {
                            state.settings.setPin(null)
                            state.settings.biometricEnabled = false
                            biometricOn = false
                            hasPin = false
                            hasRecovery = false
                            state.toast = "Kunci PIN dimatikan."
                        }
                    }
                }
                if (hasPin) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (hasRecovery) {
                            "Kode pemulihan aktif. Kalau PIN lupa, pakai kode itu " +
                                "di layar kunci untuk reset PIN tanpa menghapus sesi."
                        } else {
                            "PIN lama belum punya kode pemulihan. Buat sekarang " +
                                "supaya tidak terkunci kalau PIN lupa."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    NeoButton(
                        if (hasRecovery) "Buat Ulang Kode Pemulihan"
                        else "Buat Kode Pemulihan",
                        background = KaitColors.Sky
                    ) {
                        issuedCode = state.settings.generateRecoveryCode()
                        hasRecovery = true
                    }
                }
                Spacer(Modifier.height(12.dp))
                SettingSwitch(
                    title = "Buka kunci dengan biometrik",
                    subtitle = "Sidik jari atau wajah, PIN tetap jadi cadangan.",
                    checked = biometricOn,
                    enabled = hasPin
                ) { value ->
                    biometricOn = value
                    state.settings.biometricEnabled = value
                }
                SettingSwitch(
                    title = "Notifikasi pesan dan approval",
                    subtitle = "Beri tahu saat ada balasan baru atau persetujuan menunggu.",
                    checked = notificationsOn,
                    enabled = true
                ) { value ->
                    notificationsOn = value
                    state.settings.notificationsEnabled = value
                }
            }

            Spacer(Modifier.height(14.dp))
            NeoCard(background = KaitColors.Mint) {
                Text("Profil", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Ekspor hanya berisi nama dan warna kartu, tanpa sesi login, " +
                        "cookies, atau kata sandi. Aman untuk pindah perangkat.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NeoButton("Ekspor Profil", background = KaitColors.White) {
                        exportLauncher.launch("kait-muse-multi-profil.json")
                    }
                    NeoButton("Impor Profil", background = KaitColors.White) {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            NeoCard(background = KaitColors.Sky) {
                Text("Pembaruan", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Versi terpasang ${BuildConfig.VERSION_NAME}. " +
                        "Pembaruan diambil dari GitHub Releases ${GitHubUpdate.REPO}.",
                    style = MaterialTheme.typography.bodyMedium
                )
                availableRelease?.let { release ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Tersedia ${release.tag}: ${release.name}",
                        fontWeight = FontWeight.Bold
                    )
                    if (release.notes.isNotBlank()) {
                        Text(
                            release.notes.take(600),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    downloadProgress?.let { pct ->
                        Spacer(Modifier.height(6.dp))
                        Text("Mengunduh $pct%")
                        QuotaBar(pct)
                    }
                    Spacer(Modifier.height(10.dp))
                    NeoButton(
                        "Unduh dan Pasang",
                        background = KaitColors.Amber,
                        enabled = downloadProgress == null
                    ) {
                        scope.launch {
                            downloadProgress = 0
                            GitHubUpdate.downloadAndInstall(context, release) { pct ->
                                downloadProgress = pct
                            }.onFailure {
                                state.toast = "Unduhan gagal: ${it.message}"
                            }
                            downloadProgress = null
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                NeoButton(
                    if (checkingUpdate) "Memeriksa..." else "Periksa Pembaruan",
                    background = KaitColors.White,
                    enabled = !checkingUpdate
                ) {
                    checkingUpdate = true
                    scope.launch {
                        GitHubUpdate.checkLatest(BuildConfig.VERSION_NAME)
                            .onSuccess { release ->
                                availableRelease = release
                                state.toast = if (release == null) {
                                    "Sudah versi terbaru."
                                } else {
                                    "Ada versi baru ${release.tag}."
                                }
                            }
                            .onFailure {
                                state.toast = "Periksa pembaruan gagal: ${it.message}"
                            }
                        checkingUpdate = false
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            NeoCard(background = KaitColors.Peach) {
                Text("Tentang", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Kait Muse Multi ${BuildConfig.VERSION_NAME} oleh Wahyu Adam Husaeni. " +
                        "Container multi-akun muse.ai dengan isolasi sesi per profil. " +
                        "Terinspirasi dari muse-multi karya gustitriprayoga dan peraja, " +
                        "kode ditulis sendiri. Lisensi MIT.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Spacer(Modifier.height(90.dp))
        }
    }

    if (showPinDialog) {
        PinDialog(
            onDismiss = { showPinDialog = false },
            onSave = { pin ->
                issuedCode = state.settings.setPin(pin)
                hasPin = true
                hasRecovery = state.settings.hasRecoveryCode
                showPinDialog = false
                state.toast = "Kunci PIN aktif."
            }
        )
    }

    issuedCode?.let { code ->
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        AlertDialog(
            onDismissRequest = { issuedCode = null },
            title = { Text("Kode Pemulihan PIN", fontWeight = FontWeight.Black) },
            text = {
                androidx.compose.foundation.layout.Column {
                    Text(
                        "Simpan kode ini di tempat aman. Kode hanya ditampilkan " +
                            "sekali ini dan dipakai untuk reset PIN kalau lupa, " +
                            "tanpa menghapus sesi akun."
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(code, style = MaterialTheme.typography.headlineSmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(
                        androidx.compose.ui.text.AnnotatedString(code)
                    )
                    state.toast = "Kode pemulihan disalin."
                }) { Text("Salin") }
            },
            dismissButton = {
                TextButton(onClick = { issuedCode = null }) {
                    Text("Sudah Disimpan")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = KaitColors.Muted)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun PinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin.all { it.isDigit() } && pin == confirm
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Atur PIN", fontWeight = FontWeight.Black) },
        text = {
            androidx.compose.foundation.layout.Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text("PIN baru, 4 sampai 8 digit") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text("Ulangi PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (confirm.isNotEmpty() && pin != confirm) {
                    Spacer(Modifier.height(6.dp))
                    Text("PIN tidak sama.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin) }, enabled = valid) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
