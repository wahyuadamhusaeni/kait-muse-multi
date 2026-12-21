package id.kakait.musemulti

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.ValueCallback
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import id.kakait.musemulti.ui.AppState
import id.kakait.musemulti.ui.BrandMark
import id.kakait.musemulti.ui.GroupScreen
import id.kakait.musemulti.ui.HomeScreen
import id.kakait.musemulti.ui.KaitButton
import id.kakait.musemulti.ui.KaitButtonVariant
import id.kakait.musemulti.ui.KaitCard
import id.kakait.musemulti.ui.KaitColors
import id.kakait.musemulti.ui.KaitTheme
import id.kakait.musemulti.ui.MonitorScreen
import id.kakait.musemulti.ui.SettingsScreen
import id.kakait.musemulti.ui.WorkspaceScreen
import id.kakait.musemulti.ui.rememberEscapeDismiss
import id.kakait.musemulti.update.GitHubUpdate
import id.kakait.musemulti.update.ReleaseInfo
import id.kakait.musemulti.web.Notifier
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class KaitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.ensureChannels(this)
    }
}

private enum class Tab(val label: String) {
    AKUN("Akun"), GRUP("Grup"), MONITOR("Monitor"), SETELAN("Setelan")
}

class MainActivity : FragmentActivity() {

    private lateinit var state: AppState
    private var pendingFileCallback: ValueCallback<Array<Uri>>? = null
    private var pendingDeepLinkAccount: String? = null

    private val filePicker =
        registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
            pendingFileCallback?.onReceiveValue(
                if (uris.isEmpty()) null else uris.toTypedArray()
            )
            pendingFileCallback = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state = AppState(this)
        state.pool.fileChooser = { acceptTypes, _, callback ->
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = callback
            // acceptTypes bisa berisi ekstensi seperti ".pdf", itu bukan
            // MIME dan membuat pemilih file gagal dibuka.
            val mime = acceptTypes.firstOrNull {
                it.contains("/") && !it.startsWith(".")
            } ?: "*/*"
            runCatching { filePicker.launch(mime) }
                .onFailure {
                    pendingFileCallback = null
                    callback.onReceiveValue(null)
                }
            true
        }
        pendingDeepLinkAccount = intent?.getStringExtra(Notifier.EXTRA_ACCOUNT_ID)

        setContent {
            KaitTheme(themeMode = state.themeMode) {
                RootScreen(
                    state = state,
                    deepLinkAccount = pendingDeepLinkAccount,
                    onBiometricRequest = { onResult -> promptBiometric(onResult) }
                )
            }
        }
    }

    override fun onPause() {
        if (::state.isInitialized) state.pool.flushCookies()
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(Notifier.EXTRA_ACCOUNT_ID)?.let { accountId ->
            if (::state.isInitialized) state.openAccount(accountId)
        }
    }

    private fun promptBiometric(onResult: (Boolean) -> Unit) {
        val manager = BiometricManager.from(this)
        val can = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
        if (!can) {
            onResult(false)
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) = onResult(true)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) =
                    onResult(false)
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Buka Kait Muse Multi")
                .setSubtitle("Verifikasi sidik jari atau wajah")
                .setNegativeButtonText("Pakai PIN")
                .build()
        )
    }
}

@Composable
private fun RootScreen(
    state: AppState,
    deepLinkAccount: String?,
    onBiometricRequest: ((Boolean) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var unlocked by remember { mutableStateOf(!state.settings.hasPin) }
    var tabName by rememberSaveable { mutableStateOf(Tab.AKUN.name) }
    val tab = runCatching { Tab.valueOf(tabName) }.getOrDefault(Tab.AKUN)
    var updateRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var updateProgress by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(unlocked) {
        if (!unlocked) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(state.toast) {
        state.toast?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            state.toast = null
        }
    }

    LaunchedEffect(unlocked, deepLinkAccount) {
        if (unlocked && deepLinkAccount != null) {
            state.openAccount(deepLinkAccount)
        }
    }

    // Cek pembaruan diam-diam sekali saat aplikasi dibuka dan sudah
    // terbuka kuncinya. Hanya tampil bila ada versi baru, kegagalan
    // jaringan tidak mengganggu.
    LaunchedEffect(unlocked) {
        if (unlocked) {
            GitHubUpdate.checkLatest(BuildConfig.VERSION_NAME)
                .onSuccess { release -> if (release != null) updateRelease = release }
        }
    }

    updateRelease?.let { release ->
        AlertDialog(
            modifier = rememberEscapeDismiss {
                if (updateProgress == null) updateRelease = null
            },
            onDismissRequest = { if (updateProgress == null) updateRelease = null },
            title = { Text("Versi baru ${release.tag}", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        release.notes.ifBlank { release.name }.take(1200),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    updateProgress?.let { pct ->
                        Text("Mengunduh $pct%", fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = KaitColors.Accent,
                            trackColor = KaitColors.SurfaceAlt
                        )
                    }
                }
            },
            confirmButton = {
                KaitButton(
                    if (updateProgress == null) "Unduh dan pasang" else "Mengunduh...",
                    enabled = updateProgress == null
                ) {
                    scope.launch {
                        updateProgress = 0
                        GitHubUpdate.downloadAndInstall(context, release) { pct ->
                            updateProgress = pct
                        }.onFailure {
                            state.toast = "Unduhan gagal: ${it.message}"
                        }
                        updateProgress = null
                    }
                }
            },
            dismissButton = {
                KaitButton(
                    "Nanti saja",
                    variant = KaitButtonVariant.Secondary,
                    enabled = updateProgress == null
                ) { updateRelease = null }
            }
        )
    }

    if (!unlocked) {
        LockScreen(state, onBiometricRequest) { unlocked = true }
        return
    }

    val openId = state.openAccountId
    if (openId != null) {
        // workspaceEpoch naik saat renderer WebView mati, workspace
        // dibuat ulang dengan WebView baru.
        key(openId, state.workspaceEpoch) {
            WorkspaceScreen(state, openId)
        }
        return
    }

    Scaffold(
        containerColor = KaitColors.Paper,
        bottomBar = {
            NavigationBar(
                containerColor = KaitColors.Surface,
                tonalElevation = 0.dp
            ) {
                val items = listOf(
                    Triple(Tab.AKUN, Icons.Filled.AccountCircle, "Akun"),
                    Triple(Tab.GRUP, Icons.Filled.Group, "Grup"),
                    Triple(Tab.MONITOR, Icons.Filled.Monitor, "Monitor"),
                    Triple(Tab.SETELAN, Icons.Filled.Settings, "Setelan")
                )
                items.forEach { (target, icon, label) ->
                    NavigationBarItem(
                        selected = tab == target,
                        onClick = { tabName = target.name },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = KaitColors.Accent,
                            selectedTextColor = KaitColors.Accent,
                            unselectedIconColor = KaitColors.Muted,
                            unselectedTextColor = KaitColors.Muted,
                            indicatorColor = KaitColors.AccentSoft
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                Tab.AKUN -> HomeScreen(state)
                Tab.GRUP -> GroupScreen(state)
                Tab.MONITOR -> MonitorScreen(state)
                Tab.SETELAN -> SettingsScreen(state)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LockScreen(
    state: AppState,
    onBiometricRequest: ((Boolean) -> Unit) -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var showRecovery by remember { mutableStateOf(false) }
    var recoveryCode by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var issuedCode by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var cooldownUntil by remember { mutableLongStateOf(0L) }
    var cooldownLeft by remember { mutableIntStateOf(0) }
    val canBiometric = remember {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    val showBiometric = state.settings.biometricEnabled && canBiometric

    LaunchedEffect(Unit) {
        if (showBiometric) {
            onBiometricRequest { success -> if (success) onUnlocked() }
        }
    }
    LaunchedEffect(cooldownUntil) {
        while (cooldownUntil > System.currentTimeMillis()) {
            cooldownLeft = ((cooldownUntil - System.currentTimeMillis() + 999) / 1000).toInt()
            delay(250)
        }
        cooldownLeft = 0
        if (error.startsWith("Terlalu banyak")) error = ""
    }

    fun tryUnlock() {
        if (cooldownLeft > 0) return
        if (state.settings.verifyPin(pin)) {
            onUnlocked()
        } else {
            pin = ""
            failedAttempts++
            if (failedAttempts >= 5) {
                failedAttempts = 0
                cooldownUntil = System.currentTimeMillis() + 30_000
                cooldownLeft = 30
                error = "Terlalu banyak percobaan. Coba lagi dalam 30 detik."
            } else {
                error = "PIN salah. Sisa ${5 - failedAttempts} percobaan sebelum jeda 30 detik."
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(KaitColors.Paper)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        val viewportHeight = maxHeight
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = viewportHeight)
                .padding(20.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(36)
                Spacer(Modifier.width(10.dp))
                Text("Kait Muse Multi", style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(14.dp))
            KaitCard {
                Text(
                    "Masukkan PIN untuk membuka sesi akun-akunmu.",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text("PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (cooldownLeft > 0) {
                            "Terlalu banyak percobaan. Coba lagi dalam $cooldownLeft detik."
                        } else error,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KaitButton(
                        "Buka",
                        enabled = pin.isNotEmpty() && cooldownLeft == 0
                    ) { tryUnlock() }
                    if (showBiometric) {
                        KaitButton(
                            "Biometrik",
                            variant = KaitButtonVariant.Secondary
                        ) {
                            onBiometricRequest { success -> if (success) onUnlocked() }
                        }
                    }
                }
                if (state.settings.hasRecoveryCode && issuedCode == null) {
                    Spacer(Modifier.height(10.dp))
                    KaitButton(
                        if (showRecovery) "Tutup pemulihan" else "Lupa PIN?",
                        variant = KaitButtonVariant.Ghost
                    ) { showRecovery = !showRecovery }
                }
                if (showRecovery && issuedCode == null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Masukkan kode pemulihan yang kamu simpan saat PIN dibuat, " +
                            "lalu PIN baru. Sesi akun tidak dihapus.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KaitColors.Muted
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = recoveryCode,
                        onValueChange = { recoveryCode = it.uppercase().take(20) },
                        label = { Text("Kode pemulihan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter { c -> c.isDigit() }.take(8) },
                        label = { Text("PIN baru, 4 sampai 8 digit") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    KaitButton(
                        "Reset PIN",
                        variant = KaitButtonVariant.Secondary,
                        enabled = recoveryCode.isNotBlank() && newPin.length in 4..8
                    ) {
                        val fresh = state.settings.resetPinWithRecovery(recoveryCode, newPin)
                        if (fresh == null) {
                            error = "Kode pemulihan salah."
                        } else {
                            error = ""
                            failedAttempts = 0
                            cooldownUntil = 0L
                            issuedCode = fresh
                        }
                    }
                }
                issuedCode?.let { fresh ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "PIN berhasil direset. Ini kode pemulihan BARU, simpan baik-baik, " +
                            "kode lama sudah hangus:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        fresh,
                        style = MaterialTheme.typography.headlineSmall,
                        color = KaitColors.Accent
                    )
                    Spacer(Modifier.height(10.dp))
                    KaitButton("Sudah disimpan, buka", variant = KaitButtonVariant.Secondary) {
                        onUnlocked()
                    }
                }
            }
        }
    }
}
