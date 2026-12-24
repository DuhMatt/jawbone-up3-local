package com.up3local.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val Up3Dark = darkColorScheme(
    primary = Color(0xFF5AD2C2),
    onPrimary = Color(0xFF003731),
    primaryContainer = Color(0xFF005048),
    onPrimaryContainer = Color(0xFF80F8E7),
    secondary = Color(0xFFAFCCC6),
    onSecondary = Color(0xFF193531),
    secondaryContainer = Color(0xFF304B46),
    onSecondaryContainer = Color(0xFFCCE9E3),
    tertiary = Color(0xFFFF8B6A),
    onTertiary = Color(0xFF521B09),
    tertiaryContainer = Color(0xFF76321D),
    onTertiaryContainer = Color(0xFFFFDBD0),
    background = Color(0xFF101415),
    onBackground = Color(0xFFE1E5E5),
    surface = Color(0xFF101415),
    onSurface = Color(0xFFE1E5E5),
    surfaceVariant = Color(0xFF3E4947),
    onSurfaceVariant = Color(0xFFBECAC7),
    surfaceDim = Color(0xFF101415),
    surfaceBright = Color(0xFF363B3C),
    surfaceContainerLowest = Color(0xFF0B0F10),
    surfaceContainerLow = Color(0xFF181C1D),
    surfaceContainer = Color(0xFF1C2021),
    surfaceContainerHigh = Color(0xFF262B2C),
    surfaceContainerHighest = Color(0xFF313637),
    inversePrimary = Color(0xFF006B60),
    outline = Color(0xFF899491),
    outlineVariant = Color(0xFF3E4947),
)

private val Up3Shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private val Up3Typography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontWeight = FontWeight.ExtraBold),
        displayMedium = displayMedium.copy(fontWeight = FontWeight.Bold),
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold),
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Up3ExpressiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> Up3Dark
        else -> expressiveLightColorScheme()
    }
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = Up3Shapes,
        typography = Up3Typography,
        content = content,
    )
}
