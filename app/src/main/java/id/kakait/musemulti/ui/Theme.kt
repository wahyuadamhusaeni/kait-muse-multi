package id.kakait.musemulti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Bahasa desain modern Kait Muse Multi: permukaan lembut netral,
 * satu aksen indigo elegan, sudut membulat besar, bayangan halus
 * berlapis, tipografi bersih. Mode gelap mengikuti sistem.
 *
 * Nama warna dipertahankan dari versi lama supaya semua layar ikut
 * berubah tanpa menyentuh logika: Paper adalah latar, White adalah
 * permukaan kartu, Ink adalah teks utama, Amber adalah aksen utama,
 * sisanya tint lembut untuk chip dan kartu berwarna.
 */
object KaitColors {
    var Paper by mutableStateOf(Color(0xFFF5F6FA))
    var Ink by mutableStateOf(Color(0xFF16181D))
    var Amber by mutableStateOf(Color(0xFF5B5BD6))
    var Mint by mutableStateOf(Color(0xFFDFF3EA))
    var Pink by mutableStateOf(Color(0xFFFBE3EC))
    var Sky by mutableStateOf(Color(0xFFE1ECFB))
    var Lilac by mutableStateOf(Color(0xFFE9E4FB))
    var Peach by mutableStateOf(Color(0xFFFDEBD8))
    var Leaf by mutableStateOf(Color(0xFFE4F3DC))
    var Brick by mutableStateOf(Color(0xFFFBE0DB))
    var White by mutableStateOf(Color(0xFFFFFFFF))
    var Muted by mutableStateOf(Color(0xFF6B7280))

    fun apply(dark: Boolean) {
        if (dark) {
            Paper = Color(0xFF0F1115)
            Ink = Color(0xFFF2F4F8)
            Amber = Color(0xFF8B8BF5)
            Mint = Color(0xFF17352A)
            Pink = Color(0xFF3A2230)
            Sky = Color(0xFF1D2C42)
            Lilac = Color(0xFF2A2445)
            Peach = Color(0xFF3D2C1A)
            Leaf = Color(0xFF24351D)
            Brick = Color(0xFF3D2420)
            White = Color(0xFF1A1D24)
            Muted = Color(0xFF9AA3B2)
        } else {
            Paper = Color(0xFFF5F6FA)
            Ink = Color(0xFF16181D)
            Amber = Color(0xFF5B5BD6)
            Mint = Color(0xFFDFF3EA)
            Pink = Color(0xFFFBE3EC)
            Sky = Color(0xFFE1ECFB)
            Lilac = Color(0xFFE9E4FB)
            Peach = Color(0xFFFDEBD8)
            Leaf = Color(0xFFE4F3DC)
            Brick = Color(0xFFFBE0DB)
            White = Color(0xFFFFFFFF)
            Muted = Color(0xFF6B7280)
        }
    }
}

@Composable
fun KaitTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    KaitColors.apply(dark)
    val scheme = if (dark) {
        darkColorScheme(
            primary = KaitColors.Amber,
            onPrimary = Color(0xFF101018),
            secondary = KaitColors.Mint,
            onSecondary = KaitColors.Ink,
            background = KaitColors.Paper,
            onBackground = KaitColors.Ink,
            surface = KaitColors.White,
            onSurface = KaitColors.Ink,
            surfaceVariant = Color(0xFF232833),
            onSurfaceVariant = KaitColors.Muted,
            outline = Color(0xFF3A4152),
            error = Color(0xFFFF8A80)
        )
    } else {
        lightColorScheme(
            primary = KaitColors.Amber,
            onPrimary = Color.White,
            secondary = KaitColors.Mint,
            onSecondary = KaitColors.Ink,
            background = KaitColors.Paper,
            onBackground = KaitColors.Ink,
            surface = KaitColors.White,
            onSurface = KaitColors.Ink,
            surfaceVariant = Color(0xFFECEEF5),
            onSurfaceVariant = KaitColors.Muted,
            outline = Color(0xFFC9CEDA),
            error = Color(0xFFD32F2F)
        )
    }
    val type = Typography(
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
            fontSize = 18.sp, lineHeight = 24.sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp, lineHeight = 20.sp
        ),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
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

private val CardShape = RoundedCornerShape(20.dp)

/** Kartu modern: permukaan lembut, sudut besar, bayangan halus. */
@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    background: Color = KaitColors.White,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val inner = modifier
        .fillMaxWidth()
        .shadow(3.dp, CardShape, clip = false)
        .background(background, CardShape)
        .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
        .padding(18.dp)
    Column(inner, content = content)
}

/** Tombol modern: aksen penuh atau permukaan lembut, tanpa border. */
@Composable
fun NeoButton(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = KaitColors.Amber,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val bg = if (enabled) background else background.copy(alpha = 0.45f)
    Box(
        modifier
            .shadow(2.dp, shape, clip = false)
            .background(bg, shape)
            .clickable(enabled = enabled) { onClick() }
            .heightIn(min = 48.dp)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (bg.luminance() < 0.35f) Color.White else KaitColors.Ink,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

/** Chip status halus. */
@Composable
fun NeoChip(text: String, background: Color = KaitColors.White) {
    Box(
        Modifier
            .background(background, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = KaitColors.Ink
        )
    }
}

/** Bar kuota modern: rel lembut, isi berwarna sesuai persentase. */
@Composable
fun QuotaBar(percent: Int?, modifier: Modifier = Modifier) {
    val pct = (percent ?: 0).coerceIn(0, 100)
    val fill = when {
        percent == null -> KaitColors.Muted
        pct >= 90 -> Color(0xFFE5484D)
        pct >= 70 -> Color(0xFFF76B15)
        else -> Color(0xFF30A46C)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .background(KaitColors.Paper, RoundedCornerShape(50))
    ) {
        if (pct > 0) {
            Box(
                Modifier
                    .fillMaxWidth(pct / 100f)
                    .height(8.dp)
                    .background(fill, RoundedCornerShape(50))
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
    Spacer(Modifier.height(8.dp))
}
