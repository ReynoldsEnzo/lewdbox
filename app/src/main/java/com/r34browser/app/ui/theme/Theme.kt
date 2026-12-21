package com.r34browser.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.r34browser.app.data.model.AccentTheme

val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)
val DangerRed = Color(0xFFF87171)
val DangerContainer = Color(0xFF3B1519)

private data class AccentPalette(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color
)

private fun paletteFor(accent: AccentTheme): AccentPalette = when (accent) {
    AccentTheme.MINT -> AccentPalette(
        primary = Color(0xFFAEE5A4),
        onPrimary = Color(0xFF0A210B),
        primaryContainer = Color(0xFF1B331F),
        onPrimaryContainer = Color(0xFFD5F5CE),
        secondary = Color(0xFF6EE7B7)
    )
    AccentTheme.GALAXY_BLUE -> AccentPalette(
        primary = Color(0xFF7CC4FA),
        onPrimary = Color(0xFF082032),
        primaryContainer = Color(0xFF152E47),
        onPrimaryContainer = Color(0xFFCEE9FF),
        secondary = Color(0xFF38BDF8)
    )
    AccentTheme.PURPLE -> AccentPalette(
        primary = Color(0xFFD8B4FE),
        onPrimary = Color(0xFF270B44),
        primaryContainer = Color(0xFF311B4D),
        onPrimaryContainer = Color(0xFFF3E8FF),
        secondary = Color(0xFFC084FC)
    )
    AccentTheme.ROSE -> AccentPalette(
        primary = Color(0xFFFDA4AF),
        onPrimary = Color(0xFF3D0A14),
        primaryContainer = Color(0xFF471822),
        onPrimaryContainer = Color(0xFFFFE4E6),
        secondary = Color(0xFFFB7185)
    )
    AccentTheme.ORANGE -> AccentPalette(
        primary = Color(0xFFFDBA74),
        onPrimary = Color(0xFF3B1904),
        primaryContainer = Color(0xFF45240E),
        onPrimaryContainer = Color(0xFFFFEDD5),
        secondary = Color(0xFFFB923C)
    )
}

private val R34Typography = Typography(
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 21.sp,
        lineHeight = 27.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun R34BrowserTheme(
    accentTheme: AccentTheme = AccentTheme.MINT,
    pureAmoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val accent = paletteFor(accentTheme)
    val bg = if (pureAmoledBlack) Color(0xFF000000) else Color(0xFF090B0E)
    val surface = if (pureAmoledBlack) Color(0xFF0B0D11) else Color(0xFF11151B)
    val surfaceVariant = if (pureAmoledBlack) Color(0xFF14181F) else Color(0xFF1A2029)
    val surfaceHighest = if (pureAmoledBlack) Color(0xFF1C212A) else Color(0xFF222934)
    val outline = if (pureAmoledBlack) Color(0xFF222933) else Color(0xFF2B3442)

    val scheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer,
        onPrimaryContainer = accent.onPrimaryContainer,
        secondary = accent.secondary,
        onSecondary = accent.onPrimary,
        secondaryContainer = accent.primaryContainer,
        onSecondaryContainer = accent.onPrimaryContainer,
        tertiary = Color(0xFF93C5FD),
        background = bg,
        onBackground = TextPrimary,
        surface = surface,
        onSurface = TextPrimary,
        surfaceVariant = surfaceVariant,
        onSurfaceVariant = TextSecondary,
        surfaceContainerHighest = surfaceHighest,
        outline = outline,
        error = DangerRed,
        errorContainer = DangerContainer,
        onErrorContainer = Color(0xFFFECACA)
    )

    MaterialTheme(
        colorScheme = scheme,
        typography = R34Typography,
        content = content
    )
}
