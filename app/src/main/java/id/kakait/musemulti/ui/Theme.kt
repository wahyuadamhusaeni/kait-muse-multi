package id.kakait.musemulti.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Neo-Brutalism khas Kait: kertas hangat, border hitam tebal,
 * bayangan keras bergeser, blok warna pastel dan vivid.
 */
object KaitColors {
    val Paper = Color(0xFFFFF6E9)
    val Ink = Color(0xFF111111)
    val Amber = Color(0xFFFFB000)
    val Mint = Color(0xFF9BE8C3)
    val Pink = Color(0xFFFFB3C7)
    val Sky = Color(0xFFA8D8FF)
    val Lilac = Color(0xFFD3B8FF)
    val Peach = Color(0xFFFFC48F)
    val Leaf = Color(0xFFB5E48C)
    val Brick = Color(0xFFFF9B8A)
    val White = Color(0xFFFFFFFF)
    val Muted = Color(0xFF5A5248)
}

@Composable
fun KaitTheme(content: @Composable () -> Unit) {
    val scheme = lightColorScheme(
        primary = KaitColors.Amber,
        onPrimary = KaitColors.Ink,
        secondary = KaitColors.Mint,
        onSecondary = KaitColors.Ink,
        background = KaitColors.Paper,
        onBackground = KaitColors.Ink,
        surface = KaitColors.White,
        onSurface = KaitColors.Ink,
        error = Color(0xFFD62828)
    )
    val type = Typography(
        headlineLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
            fontSize = 30.sp, lineHeight = 34.sp
        ),
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Black,
            fontSize = 23.sp, lineHeight = 27.sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.ExtraBold,
            fontSize = 19.sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        ),
        bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
        bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
        labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp)
    )
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}

private val CardShape = RoundedCornerShape(14.dp)

/** Kartu Neo-Brutalism: bayangan keras hitam di belakang, border 2,5 dp. */
@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    background: Color = KaitColors.White,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 5.dp, y = 5.dp)
                .background(KaitColors.Ink, CardShape)
        )
        val inner = Modifier
            .fillMaxWidth()
            .background(background, CardShape)
            .border(2.5.dp, KaitColors.Ink, CardShape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(14.dp)
        Column(inner, content = content)
    }
}

@Composable
fun NeoButton(
    text: String,
    modifier: Modifier = Modifier,
    background: Color = KaitColors.Amber,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(modifier = modifier) {
        Box(
            Modifier
                .matchParentSize()
                .offset(x = 4.dp, y = 4.dp)
                .background(KaitColors.Ink, RoundedCornerShape(10.dp))
        )
        Box(
            Modifier
                .background(
                    if (enabled) background else background.copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp)
                )
                .border(2.5.dp, KaitColors.Ink, RoundedCornerShape(10.dp))
                .clickable(enabled = enabled) { onClick() }
                .padding(horizontal = 16.dp, vertical = 11.dp)
        ) {
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = KaitColors.Ink
            )
        }
    }
}

/** Chip kecil berbatas hitam untuk status. */
@Composable
fun NeoChip(text: String, background: Color = KaitColors.White) {
    Box(
        Modifier
            .background(background, RoundedCornerShape(50))
            .border(1.5.dp, KaitColors.Ink, RoundedCornerShape(50))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
    }
}

/** Bar kuota: rel putih berbatas hitam, isi berwarna sesuai persentase. */
@Composable
fun QuotaBar(percent: Int?, modifier: Modifier = Modifier) {
    val pct = (percent ?: 0).coerceIn(0, 100)
    val fill = when {
        percent == null -> KaitColors.Muted
        pct >= 90 -> Color(0xFFD62828)
        pct >= 70 -> Color(0xFFFF7B00)
        else -> Color(0xFF2A9D5C)
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(14.dp)
            .background(KaitColors.White, RoundedCornerShape(7.dp))
            .border(2.dp, KaitColors.Ink, RoundedCornerShape(7.dp))
    ) {
        if (pct > 0) {
            Box(
                Modifier
                    .fillMaxWidth(pct / 100f)
                    .height(14.dp)
                    .background(fill, RoundedCornerShape(7.dp))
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
