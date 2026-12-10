package io.meridian.geotz.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.meridian.geotz.core.astro.AtmospherePalette
import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.astro.SolarPhase

val LocalAtmospherePalette = staticCompositionLocalOf {
    SolarAtmosphere.paletteFor(
        phase = SolarPhase.DAYLIGHT,
        preferDarkTheme = false,
        dynamicAtmosphere = true
    )
}

@Composable
fun rememberAnimatedAtmosphere(target: AtmospherePalette): AtmospherePalette {
    val animSpec = tween<Color>(durationMillis = 850)
    val skyTop by animateColorAsState(target.skyTop, animSpec, label = "skyTop")
    val skyMid by animateColorAsState(target.skyMid, animSpec, label = "skyMid")
    val skyBottom by animateColorAsState(target.skyBottom, animSpec, label = "skyBottom")
    val celestialGlow by animateColorAsState(target.celestialGlow, animSpec, label = "celestialGlow")
    val celestialCore by animateColorAsState(target.celestialCore, animSpec, label = "celestialCore")
    val accentPrimary by animateColorAsState(target.accentPrimary, animSpec, label = "accentPrimary")
    val accentSecondary by animateColorAsState(target.accentSecondary, animSpec, label = "accentSecondary")
    val glassFill by animateColorAsState(target.glassFill, animSpec, label = "glassFill")
    val glassElevatedFill by animateColorAsState(target.glassElevatedFill, animSpec, label = "glassElevated")
    val glassBorderTop by animateColorAsState(target.glassBorderTop, animSpec, label = "borderTop")
    val glassBorderBottom by animateColorAsState(target.glassBorderBottom, animSpec, label = "borderBottom")
    val textPrimary by animateColorAsState(target.textPrimary, animSpec, label = "textPrimary")
    val textSecondary by animateColorAsState(target.textSecondary, animSpec, label = "textSecondary")
    val pillContainer by animateColorAsState(target.pillContainer, animSpec, label = "pillContainer")

    return target.copy(
        skyTop = skyTop,
        skyMid = skyMid,
        skyBottom = skyBottom,
        celestialGlow = celestialGlow,
        celestialCore = celestialCore,
        accentPrimary = accentPrimary,
        accentSecondary = accentSecondary,
        glassFill = glassFill,
        glassElevatedFill = glassElevatedFill,
        glassBorderTop = glassBorderTop,
        glassBorderBottom = glassBorderBottom,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        pillContainer = pillContainer
    )
}

private val MeridianTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 46.sp,
        lineHeight = 50.sp,
        fontWeight = FontWeight.Light,
        letterSpacing = (-1.2).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun MeridianTheme(
    palette: AtmospherePalette,
    content: @Composable () -> Unit
) {
    val animated = rememberAnimatedAtmosphere(palette)
    val colorScheme = if (animated.isNightSky) {
        darkColorScheme(
            primary = animated.accentPrimary,
            secondary = animated.accentSecondary,
            background = animated.skyBottom,
            surface = animated.skyMid,
            onPrimary = Color(0xFF06101E),
            onBackground = animated.textPrimary,
            onSurface = animated.textPrimary,
            onSurfaceVariant = animated.textSecondary
        )
    } else {
        lightColorScheme(
            primary = animated.accentPrimary,
            secondary = animated.accentSecondary,
            background = animated.skyBottom,
            surface = animated.glassElevatedFill,
            onPrimary = Color.White,
            onBackground = animated.textPrimary,
            onSurface = animated.textPrimary,
            onSurfaceVariant = animated.textSecondary
        )
    }

    CompositionLocalProvider(LocalAtmospherePalette provides animated) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MeridianTypography,
            content = content
        )
    }
}
