package com.pointcam.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pointcam.core.common.AppThemeMode

private val OneUiBlue = Color(0xFF0381FE)
private val OneUiBlueDark = Color(0xFF3B9EFF)

private val LightColors = lightColorScheme(
    primary = OneUiBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF001C3B),
    secondary = Color(0xFF3E5F8A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8EEF7),
    onSecondaryContainer = Color(0xFF1E293B),
    background = Color(0xFFF6F7F8),
    onBackground = Color(0xFF111317),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111317),
    surfaceVariant = Color(0xFFECEFF2),
    onSurfaceVariant = Color(0xFF525866),
    error = Color(0xFFD93025),
    onError = Color.White,
    outline = Color(0xFFD5D9E0)
)

private val DarkColors = darkColorScheme(
    primary = OneUiBlueDark,
    onPrimary = Color(0xFF001733),
    primaryContainer = Color(0xFF0A3263),
    onPrimaryContainer = Color(0xFFD6E7FF),
    secondary = Color(0xFF9CB4D1),
    onSecondary = Color(0xFF16202F),
    secondaryContainer = Color(0xFF253245),
    onSecondaryContainer = Color(0xFFDDE6F2),
    background = Color(0xFF0B0D11),
    onBackground = Color(0xFFF2F4F7),
    surface = Color(0xFF161920),
    onSurface = Color(0xFFF2F4F7),
    surfaceVariant = Color(0xFF222732),
    onSurfaceVariant = Color(0xFFA0A7B6),
    error = Color(0xFFFF6B60),
    onError = Color(0xFF3B0903),
    outline = Color(0xFF303746)
)

private val OneUiShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val OneUiTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 26.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 16.sp
    )
)

@Composable
fun PointCamTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (isDark) DarkColors else LightColors,
        shapes = OneUiShapes,
        typography = OneUiTypography,
        content = content
    )
}
