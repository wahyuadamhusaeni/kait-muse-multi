package id.kakait.musemulti.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PersistableBundle
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import id.kakait.musemulti.BuildConfig
import id.kakait.musemulti.data.ProfileTransfer
import id.kakait.musemulti.update.GitHubUpdate
import id.kakait.musemulti.update.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun notificationsAllowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showPinDialog by remember { mutableStateOf(false) }
    var confirmPinOff by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadProgress by remember { mutableStateOf<Int?>(null) }
    var biometricOn by remember { mutableStateOf(state.settings.biometricEnabled) }
    var notificationsOn by remember { mutableStateOf(state.settings.notificationsEnabled) }
    var notificationAllowed by remember { mutableStateOf(notificationsAllowed(context)) }
    var hasPin by remember { mutableStateOf(state.settings.hasPin) }
    var hasRecovery by remember { mutableStateOf(state.settings.hasRecoveryCode) }
    var issuedCode by remember { mutableStateOf<String?>(null) }
    val canBiometric = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationAllowed = granted
        if (!granted) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                )
            }
        }
    }

    // Saat kembali dari setelan notifikasi Android, baca ulang izinnya.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAllowed = notificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val profiles = state.profiles.toList()
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val json = ProfileTransfer.exportJson(profiles)
                            .toByteArray(Charsets.UTF_8)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json)
                        } ?: throw IllegalStateException("File tidak bisa ditulis")
                    }
                }.onSuccess {
                    state.toast = "Daftar profil diekspor tanpa sesi login."
                }.onFailure { state.toast = "Ekspor gagal: ${it.message}" }
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val raw = withContext(Dispatchers.IO) {
                        val size = context.contentResolver
                            .openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                        if (size > 1_000_000L) {
                            throw IllegalStateException("File terlalu besar")
                        }
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader()?.use { it.readText() }
                            ?: throw IllegalStateException("File kosong")
                    }
                    state.importProfiles(ProfileTransfer.importJson(raw))
                }.onFailure { state.toast = "Impor gagal: ${it.message}" }
            }
        }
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
                title = "Setelan",
                subtitle = "Keamanan, tampilan, notifikasi, dan profil"
            )
            Spacer(Modifier.height(14.dp))

            KaitCard {
                SectionHeader("Tampilan")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Tema mengikuti setelan Android, atau pilih terang atau gelap sendiri.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KaitColors.Muted
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeOption("Ikuti sistem", ThemeMode.SYSTEM, state)
                    ThemeOption("Terang", ThemeMode.LIGHT, state)
                    ThemeOption("Gelap", ThemeMode.DARK, state)
                }
            }

            Spacer(Modifier.height(14.dp))
            KaitCard {
                SectionHeader("Keamanan")
                Spacer(Modifier.height(10.dp))
                Text(
                    if (hasPin) "Kunci PIN aktif. Aplikasi meminta PIN saat dibuka."
                    else "Kunci PIN belum aktif. Aktifkan untuk menjaga sesi banyak akun.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KaitButton(if (hasPin) "Ganti PIN" else "Aktifkan PIN") {
                        showPinDialog = true
                    }
                    if (hasPin) {
                        KaitButton(
                            "Matikan PIN",
                            variant = KaitButtonVariant.Danger
                        ) { confirmPinOff = true }
                    }
                }
                if (hasPin) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (hasRecovery) {
                            "Kode pemulihan aktif. Kalau PIN lupa, pakai kode itu di layar kunci " +
                                "untuk reset PIN tanpa menghapus sesi."
                        } else {
                            "PIN lama belum punya kode pemulihan. Buat sekarang supaya tidak " +
                                "terkunci kalau PIN lupa."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = KaitColors.Muted
                    )
                    Spacer(Modifier.height(8.dp))
                    KaitButton(
                        if (hasRecovery) "Buat ulang kode pemulihan" else "Buat kode pemulihan",
                        variant = KaitButtonVariant.Secondary
                    ) {
                        issuedCode = state.settings.generateRecoveryCode()
                        hasRecovery = true
                    }
                }
                Spacer(Modifier.height(6.dp))
                SettingRow(
                    title = "Buka kunci dengan biometrik",
                    subtitle = if (canBiometric) {
                        "Sidik jari atau wajah, PIN tetap jadi cadangan."
                    } else {
                        "Perangkat ini belum punya biometrik terdaftar."
                    },
                    checked = biometricOn,
                    enabled = hasPin && canBiometric
                ) { value ->
                    biometricOn = value
                    state.settings.biometricEnabled = value
                }
            }

            Spacer(Modifier.height(14.dp))
            KaitCard {
                SectionHeader("Notifikasi")
                Spacer(Modifier.height(6.dp))
                SettingRow(
                    title = "Notifikasi pesan dan persetujuan",
                    subtitle = "Beri tahu saat ada balasan baru atau persetujuan menunggu.",
                    checked = notificationsOn,
                    enabled = true
                ) { value ->
                    notificationsOn = value
                    state.settings.notificationsEnabled = value
                }
                if (notificationsOn && !notificationAllowed) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Izin notifikasi belum diberikan di Android. Tanpa izin itu, " +
                            "notifikasi tidak bisa muncul.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KaitColors.Danger
                    )
                    Spacer(Modifier.height(8.dp))
                    KaitButton(
                        "Izinkan notifikasi",
                        variant = KaitButtonVariant.Secondary
                    ) {
                        if (Build.VERSION.SDK_INT >= 33) {
                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            KaitCard {
                SectionHeader("Profil")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Ekspor hanya berisi nama dan warna kartu, tanpa sesi login, cookies, " +
                        "atau kata sandi. Aman untuk pindah perangkat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KaitColors.Muted
                )
                if (!state.canIsolateProfiles) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "WebView perangkat ini belum mendukung profil terpisah, jadi impor " +
                            "dibatasi sampai satu akun.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KaitColors.Danger
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    KaitButton(
                        "Ekspor profil",
                        variant = KaitButtonVariant.Secondary,
                        enabled = state.profiles.isNotEmpty()
                    ) { exportLauncher.launch("kait-muse-multi-profil.json") }
                    KaitButton(
                        "Impor profil",
                        variant = KaitButtonVariant.Secondary,
                        enabled = state.canIsolateProfiles || state.profiles.isEmpty()
                    ) { importLauncher.launch(arrayOf("application/json", "text/plain")) }
                }
            }

            Spacer(Modifier.height(14.dp))
            KaitCard {
                SectionHeader("Pembaruan")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Versi terpasang ${BuildConfig.VERSION_NAME}. Pembaruan diambil dari " +
                        "GitHub Releases ${GitHubUpdate.REPO}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KaitColors.Muted
                )
                availableRelease?.let { release ->
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Tersedia ${release.tag}: ${release.name}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (release.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            release.notes.take(600),
                            style = MaterialTheme.typography.bodySmall,
                            color = KaitColors.Muted,
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    downloadProgress?.let { pct ->
                        Spacer(Modifier.height(8.dp))
                        Text("Mengunduh $pct%", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = KaitColors.Accent,
                            trackColor = KaitColors.SurfaceAlt
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    KaitButton(
                        "Unduh dan pasang",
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
                KaitButton(
                    if (checkingUpdate) "Memeriksa..." else "Periksa pembaruan",
                    variant = KaitButtonVariant.Secondary,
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
            KaitCard {
                SectionHeader("Tentang")
                Spacer(Modifier.height(10.dp))
                Text(
                    "Kait Muse Multi ${BuildConfig.VERSION_NAME} oleh Wahyu Adam Husaeni. " +
                        "Container multi-akun muse.ai dengan isolasi sesi per profil. Lisensi MIT.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Profil WebView terpisah",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KaitColors.Muted,
                        modifier = Modifier.weight(1f)
                    )
                    KaitTag(
                        if (state.canIsolateProfiles) "Didukung" else "Belum didukung",
                        if (state.canIsolateProfiles) KaitTagTone.Good else KaitTagTone.Danger
                    )
                }
            }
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

    if (confirmPinOff) {
        ConfirmDialog(
            title = "Matikan kunci PIN?",
            text = "PIN, kode pemulihan, dan buka kunci biometrik akan dinonaktifkan. " +
                "Siapa pun yang memegang perangkat ini bisa membuka akun tanpa PIN.",
            confirmText = "Matikan PIN",
            danger = true,
            onDismiss = { confirmPinOff = false },
            onConfirm = {
                confirmPinOff = false
                state.settings.setPin(null)
                state.settings.biometricEnabled = false
                biometricOn = false
                hasPin = false
                hasRecovery = false
                state.toast = "Kunci PIN dimatikan."
            }
        )
    }

    issuedCode?.let { code ->
        AlertDialog(
            modifier = rememberEscapeDismiss { issuedCode = null },
            onDismissRequest = { issuedCode = null },
            title = { Text("Kode pemulihan PIN", fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        "Simpan kode ini di tempat aman. Kode hanya ditampilkan sekali ini dan " +
                            "dipakai untuk reset PIN kalau lupa, tanpa menghapus sesi akun."
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        code,
                        style = MaterialTheme.typography.headlineSmall,
                        color = KaitColors.Accent
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                            as ClipboardManager
                        val clip = ClipData.newPlainText("Kode pemulihan", code)
                        if (Build.VERSION.SDK_INT >= 33) {
                            clip.description.extras = PersistableBundle().apply {
                                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                            }
                        }
                        clipboard.setPrimaryClip(clip)
                        state.toast = "Kode pemulihan disalin."
                    }.onFailure { state.toast = "Gagal menyalin kode." }
                }) { Text("Salin", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { issuedCode = null }) { Text("Sudah disimpan") }
            }
        )
    }
}

@Composable
private fun ThemeOption(label: String, mode: ThemeMode, state: AppState) {
    KaitButton(
        label,
        variant = if (state.themeMode == mode) KaitButtonVariant.Primary else KaitButtonVariant.Secondary
    ) { state.changeThemeMode(mode) }
}

@Composable
private fun PinDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    val valid = pin.length in 4..8 && pin.all { it.isDigit() } && pin == confirm
    AlertDialog(
        modifier = rememberEscapeDismiss(onDismiss),
        onDismissRequest = onDismiss,
        title = { Text("Atur PIN", fontWeight = FontWeight.Bold) },
        text = {
            Column {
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
                    Text(
                        "PIN tidak sama.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(pin) }, enabled = valid) {
                Text("Simpan", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
