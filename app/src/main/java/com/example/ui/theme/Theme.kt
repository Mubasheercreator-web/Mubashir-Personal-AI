package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

val SpaceGroteskFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val PlusJakartaSansFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium)
)

@Immutable
data class ExtendedColors(
    val userBubble: Color,
    val onUserBubble: Color,
    val assistantBubble: Color,
    val codeBackground: Color,
    val codeHeaderBackground: Color,
    val codeText: Color,
    val inlineCodeBackground: Color,
    val inlineCodeText: Color,
    val subtleBorder: Color,
    val linkColor: Color,
    val accentGlow: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val successColor: Color
)

val LocalExtendedColors = staticCompositionLocalOf {
    ExtendedColors(
        userBubble = Color(0xFF1D4ED8),
        onUserBubble = Color(0xFFF8FAFC),
        assistantBubble = Color(0xFF162133),
        codeBackground = Color(0xFF0A111D),
        codeHeaderBackground = Color(0xFF1E293B),
        codeText = Color(0xFFE2E8F0),
        inlineCodeBackground = Color(0xFF0F172A),
        inlineCodeText = Color(0xFF7DD3FC),
        subtleBorder = Color(0xFF2B3B55),
        linkColor = Color(0xFF7DD3FC),
        accentGlow = Color(0xFF38BDF8),
        warningContainer = Color(0xFF2D220B),
        onWarningContainer = Color(0xFFFCD34D),
        successColor = Color(0xFF34D399)
    )
}

private val MubasheerDarkScheme = darkColorScheme(
    primary = Color(0xFF3B82F6),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF1E3A5F),
    onPrimaryContainer = Color(0xFFDBEAFE),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF06202F),
    secondaryContainer = Color(0xFF15324B),
    onSecondaryContainer = Color(0xFFBAE6FD),
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE5EAF2),
    surface = Color(0xFF111A2B),
    onSurface = Color(0xFFE5EAF2),
    surfaceVariant = Color(0xFF1B273B),
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF33445E),
    outlineVariant = Color(0xFF233248),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0909),
    errorContainer = Color(0xFF3F1515),
    onErrorContainer = Color(0xFFFECACA)
)

private val MubasheerLightScheme = lightColorScheme(
    primary = Color(0xFF1D4ED8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDBEAFE),
    onPrimaryContainer = Color(0xFF0F2957),
    secondary = Color(0xFF0284C7),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    background = Color(0xFFF4F7FB),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE8EEF6),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

private val DarkExtended = ExtendedColors(
    userBubble = Color(0xFF1D4ED8),
    onUserBubble = Color(0xFFF8FAFC),
    assistantBubble = Color(0xFF141F31),
    codeBackground = Color(0xFF070D17),
    codeHeaderBackground = Color(0xFF1C293D),
    codeText = Color(0xFFE2E8F0),
    inlineCodeBackground = Color(0xFF0B1220),
    inlineCodeText = Color(0xFF7DD3FC),
    subtleBorder = Color(0xFF283850),
    linkColor = Color(0xFF7DD3FC),
    accentGlow = Color(0xFF38BDF8),
    warningContainer = Color(0xFF2B210B),
    onWarningContainer = Color(0xFFFCD34D),
    successColor = Color(0xFF34D399)
)

private val LightExtended = ExtendedColors(
    userBubble = Color(0xFF1D4ED8),
    onUserBubble = Color(0xFFFFFFFF),
    assistantBubble = Color(0xFFFFFFFF),
    codeBackground = Color(0xFF0F172A),
    codeHeaderBackground = Color(0xFF1E293B),
    codeText = Color(0xFFE2E8F0),
    inlineCodeBackground = Color(0xFFE2E8F0),
    inlineCodeText = Color(0xFF0F3D91),
    subtleBorder = Color(0xFFD5DFEC),
    linkColor = Color(0xFF1D4ED8),
    accentGlow = Color(0xFF0284C7),
    warningContainer = Color(0xFFFEF3C7),
    onWarningContainer = Color(0xFF92400E),
    successColor = Color(0xFF059669)
)

val MubasheerTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = SpaceGroteskFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = PlusJakartaSansFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)

val MubasheerShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MubasheerTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MubasheerDarkScheme else MubasheerLightScheme
    val extended = if (darkTheme) DarkExtended else LightExtended

    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MubasheerTypography,
            shapes = MubasheerShapes,
            content = content
        )
    }
}

val MaterialTheme.extendedColors: ExtendedColors
    @Composable
    get() = LocalExtendedColors.current
