package com.pocketbrowser.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Colours outside Material's scheme: the two brand accents and the private-mode tint. */
@Immutable
data class PocketColors(
    val whatsApp: Color,
    val onWhatsApp: Color,
    val whatsAppSoft: Color,
    val privateBar: Color,
    val onPrivateBar: Color,
    val insecure: Color,
)

val LocalPocketColors = staticCompositionLocalOf {
    PocketColors(Color.Green, Color.Black, Color.Green, Color.DarkGray, Color.White, Color.Red)
}

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF9E7BFF),
    onPrimary = Color(0xFF1A0B45),
    primaryContainer = Color(0xFF5B3CC4),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF9E7BFF),
    onSecondary = Color(0xFF1A0B45),
    secondaryContainer = Color(0xFF2A2342),
    onSecondaryContainer = Color(0xFFE3DAFF),
    background = Color(0xFF0B0A10),
    onBackground = Color(0xFFF1EFF7),
    surface = Color(0xFF0B0A10),
    onSurface = Color(0xFFF1EFF7),
    surfaceVariant = Color(0xFF1C1928),
    onSurfaceVariant = Color(0xFFA19DB3),
    surfaceContainerLowest = Color(0xFF07060B),
    surfaceContainerLow = Color(0xFF121019),
    surfaceContainer = Color(0xFF16131F),
    surfaceContainerHigh = Color(0xFF1D1A29),
    surfaceContainerHighest = Color(0xFF262236),
    surfaceBright = Color(0xFF2D2840),
    outline = Color(0xFF3A3550),
    outlineVariant = Color(0xFF25212F),
    error = Color(0xFFFF6B6B),
    inverseSurface = Color(0xFFE9E6F2),
    inverseOnSurface = Color(0xFF16131F),
    scrim = Color(0xFF000000),
)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF6A43E8),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF6A43E8),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF6A43E8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECE6FF),
    onSecondaryContainer = Color(0xFF241160),
    background = Color(0xFFF6F4FB),
    onBackground = Color(0xFF15121F),
    surface = Color(0xFFF6F4FB),
    onSurface = Color(0xFF15121F),
    surfaceVariant = Color(0xFFECE9F4),
    onSurfaceVariant = Color(0xFF5F5A70),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0EDF8),
    surfaceContainerHighest = Color(0xFFE6E2F1),
    surfaceBright = Color.White,
    outline = Color(0xFFCBC5DB),
    outlineVariant = Color(0xFFE4E0EE),
    error = Color(0xFFC62828),
    inverseSurface = Color(0xFF1D1A29),
    inverseOnSurface = Color(0xFFF1EFF7),
)

private val DarkExtras = PocketColors(
    whatsApp = Color(0xFF25D366),
    onWhatsApp = Color(0xFF04210F),
    whatsAppSoft = Color(0xFF12291C),
    privateBar = Color(0xFF1E1533),
    onPrivateBar = Color(0xFFDDD2FF),
    insecure = Color(0xFFFF8A65),
)

private val LightExtras = PocketColors(
    whatsApp = Color(0xFF169C4C),
    onWhatsApp = Color.White,
    whatsAppSoft = Color(0xFFE3F6EA),
    privateBar = Color(0xFF2B2140),
    onPrivateBar = Color(0xFFEDE7FF),
    insecure = Color(0xFFD84315),
)

private val PocketTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = 0.sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp),
        bodyLarge = bodyLarge.copy(fontSize = 15.sp, letterSpacing = 0.1.sp),
        bodyMedium = bodyMedium.copy(fontSize = 14.sp, letterSpacing = 0.1.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp),
        labelSmall = labelSmall.copy(fontSize = 11.sp, letterSpacing = 0.2.sp),
    )
}

private val PocketShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val SectionLabelStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp)

@Composable
fun PocketTheme(dark: Boolean, content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalPocketColors provides if (dark) DarkExtras else LightExtras) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = PocketTypography,
            shapes = PocketShapes,
            content = content,
        )
    }
}

object Pocket {
    val colors: PocketColors
        @Composable get() = LocalPocketColors.current
}
