package id.kakait.musemulti.ui

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import kotlin.math.max
import kotlin.math.min

/** Pilihan tema aplikasi. Sistem mengikuti setelan Android. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/**
 * Palet Kait Muse Multi.
 *
 * Identitas diambil dari ikon peluncur: kertas krem, tinta gelap, dan satu
 * aksen amber. Warna netral tidak dihitung sebagai aksen, dan hijau/merah
 * hanya dipakai untuk status nyata (kuota sehat, peringatan, galat).
 * Semua pasangan teks di bawah sudah dihitung terhadap WCAG AA.
 */
object KaitColors {
    var isDark by mutableStateOf(false)
        private set
    private var applied = false

    var Paper by mutableStateOf(Color(0xFFFBF7EE)); private set
    var Surface by mutableStateOf(Color(0xFFFFFFFF)); private set
    var SurfaceAlt by mutableStateOf(Color(0xFFF3EDDF)); private set
    var Ink by mutableStateOf(Color(0xFF191610)); private set
    var Muted by mutableStateOf(Color(0xFF6B6357)); private set
    var Line by mutableStateOf(Color(0xFFE4DCCB)); private set
    var LineStrong by mutableStateOf(Color(0xFF8C7F68)); private set
    var Accent by mutableStateOf(Color(0xFF9A5400)); private set
    var OnAccent by mutableStateOf(Color(0xFFFFFFFF)); private set
    var AccentFill by mutableStateOf(Color(0xFFFFB000)); private set
    var OnAccentFill by mutableStateOf(Color(0xFF1A1206)); private set
    var AccentSoft by mutableStateOf(Color(0xFFFBEBCB)); private set
    var OnAccentSoft by mutableStateOf(Color(0xFF4A2A00)); private set
    var Good by mutableStateOf(Color(0xFF1E7A52)); private set
    var GoodSoft by mutableStateOf(Color(0xFFDFF3E7)); private set
    var Danger by mutableStateOf(Color(0xFFC62828)); private set
    var DangerSoft by mutableStateOf(Color(0xFFFBE3E0)); private set
    var OnDanger by mutableStateOf(Color(0xFFFFFFFF)); private set

    fun apply(dark: Boolean) {
        if (applied && isDark == dark) return
        applied = true
        isDark = dark
        if (dark) {
            Paper = Color(0xFF121110)
            Surface = Color(0xFF1C1A17)
            SurfaceAlt = Color(0xFF26231E)
            Ink = Color(0xFFF5EFE2)
            Muted = Color(0xFFA8A095)
            Line = Color(0xFF35312A)
            LineStrong = Color(0xFF8A8175)
            Accent = Color(0xFFFFB86B)
            OnAccent = Color(0xFF1A1206)
            AccentFill = Color(0xFFFFB000)
            OnAccentFill = Color(0xFF1A1206)
            AccentSoft = Color(0xFF3A2A12)
            OnAccentSoft = Color(0xFFFFE0B0)
            Good = Color(0xFF5FD3A0)
            GoodSoft = Color(0xFF143126)
            Danger = Color(0xFFFF8A80)
            DangerSoft = Color(0xFF3A1F1C)
            OnDanger = Color(0xFF2A0A0A)
        } else {
            Paper = Color(0xFFFBF7EE)
            Surface = Color(0xFFFFFFFF)
            SurfaceAlt = Color(0xFFF3EDDF)
            Ink = Color(0xFF191610)
            Muted = Color(0xFF6B6357)
            Line = Color(0xFFE4DCCB)
            LineStrong = Color(0xFF8C7F68)
            Accent = Color(0xFF9A5400)
            OnAccent = Color(0xFFFFFFFF)
            AccentFill = Color(0xFFFFB000)
            OnAccentFill = Color(0xFF1A1206)
            AccentSoft = Color(0xFFFBEBCB)
            OnAccentSoft = Color(0xFF4A2A00)
            Good = Color(0xFF1E7A52)
            GoodSoft = Color(0xFFDFF3E7)
            Danger = Color(0xFFC62828)
            DangerSoft = Color(0xFFFBE3E0)
            OnDanger = Color(0xFFFFFFFF)
        }
    }
}

/** Rasio kontras WCAG 2.x antara dua warna. */
fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

/** Pilih tinta gelap atau putih, mana yang kontrasnya lebih tinggi. */
fun readableOn(background: Color): Color {
    val dark = Color(0xFF1A1206)
    val light = Color.White
    return if (contrastRatio(background, dark) >= contrastRatio(background, light)) dark else light
}

@Composable
fun KaitTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    KaitColors.apply(dark)
    val scheme = if (dark) {
        darkColorScheme(
            primary = KaitColors.Accent,
            onPrimary = KaitColors.OnAccent,
            primaryContainer = KaitColors.AccentSoft,
            onPrimaryContainer = KaitColors.OnAccentSoft,
            secondary = KaitColors.SurfaceAlt,
            onSecondary = KaitColors.Ink,
            secondaryContainer = KaitColors.SurfaceAlt,
            onSecondaryContainer = KaitColors.Ink,
            background = KaitColors.Paper,
            onBackground = KaitColors.Ink,
            surface = KaitColors.Surface,
            onSurface = KaitColors.Ink,
            surfaceVariant = KaitColors.SurfaceAlt,
            onSurfaceVariant = KaitColors.Muted,
            outline = KaitColors.LineStrong,
            outlineVariant = KaitColors.Line,
            error = KaitColors.Danger,
            onError = KaitColors.OnDanger,
            errorContainer = KaitColors.DangerSoft,
            onErrorContainer = KaitColors.Danger,
            surfaceDim = Color(0xFFE8E1D2),
            surfaceBright = Color(0xFFFFFFFF),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFFFFDF8),
            surfaceContainer = Color(0xFFF9F4EA),
            surfaceContainerHigh = KaitColors.SurfaceAlt,
            surfaceContainerHighest = Color(0xFFEDE6D6),
            inverseSurface = KaitColors.Ink,
            inverseOnSurface = KaitColors.Paper
        )
    } else {
        lightColorScheme(
            primary = KaitColors.Accent,
            onPrimary = KaitColors.OnAccent,
            primaryContainer = KaitColors.AccentSoft,
            onPrimaryContainer = KaitColors.OnAccentSoft,
            secondary = KaitColors.SurfaceAlt,
            onSecondary = KaitColors.Ink,
            secondaryContainer = KaitColors.SurfaceAlt,
            onSecondaryContainer = KaitColors.Ink,
            background = KaitColors.Paper,
            onBackground = KaitColors.Ink,
            surface = KaitColors.Surface,
            onSurface = KaitColors.Ink,
            surfaceVariant = KaitColors.SurfaceAlt,
            onSurfaceVariant = KaitColors.Muted,
            outline = KaitColors.LineStrong,
            outlineVariant = KaitColors.Line,
            error = KaitColors.Danger,
            onError = KaitColors.OnDanger,
            errorContainer = KaitColors.DangerSoft,
            onErrorContainer = KaitColors.Danger,
            surfaceDim = KaitColors.Paper,
            surfaceBright = Color(0xFF322E28),
            surfaceContainerLowest = Color(0xFF0D0C0B),
            surfaceContainerLow = Color(0xFF171512),
            surfaceContainer = KaitColors.Surface,
            surfaceContainerHigh = KaitColors.SurfaceAlt,
            surfaceContainerHighest = Color(0xFF302C26),
            inverseSurface = KaitColors.Ink,
            inverseOnSurface = KaitColors.Paper
        )
    }
    // Font sistem Android dipakai dengan sengaja: cepat, sudah dikenal
    // pengguna, dan tidak menambah unduhan font. Karakter aplikasi datang
    // dari palet kertas-tinta-amber, aturan tipis, dan angka monospasi.
    val type = Typography(
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.2).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 19.sp, lineHeight = 25.sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp, lineHeight = 24.sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp, lineHeight = 21.sp
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium,
            fontSize = 13.sp, lineHeight = 18.sp
        ),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
        labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
    )
    // Ikon status bar dan gesture bar mengikuti tema: terang di mode
    // gelap, gelap di mode terang.
    val view = LocalView.current
    val context = LocalContext.current
    SideEffect {
        val window = (context as? Activity)?.window ?: return@SideEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }
    MaterialTheme(colorScheme = scheme, typography = type) {
        // Tanpa ini LocalContentColor bawaan hitam, ikon dan teks tanpa
        // warna eksplisit jadi hitam di atas latar gelap.
        CompositionLocalProvider(LocalContentColor provides KaitColors.Ink) {
            content()
        }
    }
}

val KaitCardShape = RoundedCornerShape(14.dp)
val KaitButtonShape = RoundedCornerShape(12.dp)

/**
 * Kartu datar bergaris tipis. Tanpa bayangan sama sekali: garis tipis dan
 * warna permukaan sudah cukup memisahkan kartu dari kertas.
 */
@Composable
fun KaitCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    background: Color = KaitColors.Surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(KaitCardShape)
            .background(background)
            .border(1.dp, KaitColors.Line, KaitCardShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClickLabel = onClickLabel) { onClick() }
                } else Modifier
            )
            .padding(16.dp),
        content = content
    )
}

enum class KaitButtonVariant { Primary, Secondary, Ghost, Danger }

/**
 * Tombol dengan tiga tingkat aksi yang jelas:
 * Primary (amber penuh) untuk satu aksi utama per layar, Secondary (permukaan
 * bergaris) untuk aksi pendukung, Ghost untuk tautan aksi, Danger untuk
 * tindakan merusak. Semua tinggi minimum 48dp.
 */
@Composable
fun KaitButton(
    text: String,
    modifier: Modifier = Modifier,
    variant: KaitButtonVariant = KaitButtonVariant.Primary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val background = when {
        !enabled -> KaitColors.SurfaceAlt
        variant == KaitButtonVariant.Primary -> KaitColors.AccentFill
        variant == KaitButtonVariant.Secondary -> KaitColors.Surface
        variant == KaitButtonVariant.Danger -> KaitColors.DangerSoft
        else -> Color.Transparent
    }
    val foreground = when {
        !enabled -> KaitColors.Muted
        variant == KaitButtonVariant.Primary -> KaitColors.OnAccentFill
        variant == KaitButtonVariant.Secondary -> KaitColors.Ink
        variant == KaitButtonVariant.Danger -> KaitColors.Danger
        else -> KaitColors.Accent
    }
    val border = if (variant == KaitButtonVariant.Secondary && enabled) {
        Modifier.border(1.dp, KaitColors.LineStrong, KaitButtonShape)
    } else Modifier
    Row(
        modifier
            .clip(KaitButtonShape)
            .background(background)
            .then(border)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = text) { onClick() }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = foreground,
            textAlign = TextAlign.Center
        )
    }
}

enum class KaitTagTone { Neutral, Accent, Good, Danger }

/** Label status kecil. Bentuknya tag bersudut 6dp, bukan kapsul. */
@Composable
fun KaitTag(text: String, tone: KaitTagTone = KaitTagTone.Neutral) {
    val (background, foreground) = when (tone) {
        KaitTagTone.Neutral -> KaitColors.SurfaceAlt to KaitColors.Ink
        KaitTagTone.Accent -> KaitColors.AccentSoft to KaitColors.OnAccentSoft
        KaitTagTone.Good -> KaitColors.GoodSoft to KaitColors.Good
        KaitTagTone.Danger -> KaitColors.DangerSoft to KaitColors.Danger
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = foreground)
    }
}

/**
 * Meter kuota sepuluh blok. Setiap blok mewakili 10% pemakaian, jadi
 * sisa kuota bisa dibaca sekilas tanpa membaca angka. Warna mengikuti
 * tingkat pemakaian: hijau di bawah 70%, amber 70-89%, merah 90% ke atas.
 */
@Composable
fun QuotaMeter(percent: Int?, modifier: Modifier = Modifier) {
    val pct = percent?.coerceIn(0, 100)
    val fill = when {
        pct == null -> KaitColors.Muted
        pct >= 90 -> KaitColors.Danger
        pct >= 70 -> KaitColors.Accent
        else -> KaitColors.Good
    }
    val filled = if (pct == null) 0 else (pct + 9) / 10
    Row(
        modifier
            .fillMaxWidth()
            .height(10.dp)
            .semantics {
                contentDescription = if (pct == null) "Data kuota belum tersedia"
                else "Kuota terpakai $pct persen"
                if (pct != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(pct.toFloat(), 0f..100f)
                }
            },
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        repeat(10) { index ->
            Box(
                Modifier
                    .weight(1f)
                    .height(10.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (index < filled) fill else KaitColors.SurfaceAlt)
            )
        }
    }
}

/** Judul bagian dengan garis tipis, motif ledger yang mengulang di semua layar. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            action?.invoke()
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(KaitColors.Line))
    }
}

/** Header layar: judul, subjudul, aksi opsional, lalu garis tipis. */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineLarge)
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = KaitColors.Muted)
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(KaitColors.Line))
    }
}

/** Monogram K dari ikon aplikasi, dipakai sebagai penanda merek di beranda. */
@Composable
fun BrandMark(size: Int = 32) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape((size * 0.28f).dp))
            .background(KaitColors.AccentFill),
        contentAlignment = Alignment.Center
    ) {
        Text(
            "K",
            color = KaitColors.OnAccentFill,
            fontWeight = FontWeight.Black,
            fontSize = (size * 0.56f).sp
        )
    }
}

/** Angka kuota dan statistik memakai monospasi agar sejajar antarbaris. */
@Composable
fun MonoText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = KaitColors.Ink,
    textAlign: TextAlign = TextAlign.Start
) {
    Text(
        text,
        modifier = modifier,
        style = style.copy(fontFamily = FontFamily.Monospace),
        color = color,
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Baris setelan dengan seluruh area baris bisa diketuk. */
@Composable
fun SettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) KaitColors.Ink else KaitColors.Muted
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = KaitColors.Muted)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/**
 * Modifier untuk AlertDialog supaya tombol Escape menutup dialog, sama seperti
 * tombol Back. Fokus awal dipegang permukaan dialog agar event tombol tidak
 * hilang saat belum ada kolom yang difokuskan.
 */
@Composable
fun rememberEscapeDismiss(onDismiss: () -> Unit): Modifier {
    val requester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { requester.requestFocus() }
    }
    return Modifier
        .focusRequester(requester)
        .focusable()
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                onDismiss()
                true
            } else {
                false
            }
        }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = false,
    dismissText: String = "Batal"
) {
    AlertDialog(
        modifier = rememberEscapeDismiss(onDismiss),
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (danger) KaitColors.Danger else KaitColors.Accent
                )
            ) { Text(confirmText, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissText) }
        }
    )
}

@Composable
fun EmptyState(
    title: String,
    body: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = KaitColors.Muted)
        if (actionText != null && onAction != null) {
            Spacer(Modifier.height(14.dp))
            KaitButton(actionText, onClick = onAction)
        }
    }
}
