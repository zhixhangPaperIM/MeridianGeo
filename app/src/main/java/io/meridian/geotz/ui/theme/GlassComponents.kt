package io.meridian.geotz.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.meridian.geotz.core.astro.AtmospherePalette
import io.meridian.geotz.core.astro.SolarPhase
import io.meridian.geotz.core.astro.SolarState
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun AtmosphericBackdrop(
    palette: AtmospherePalette,
    modifier: Modifier = Modifier
) {
    val stars = remember {
        val rng = Random(2026)
        List(44) {
            Triple(rng.nextFloat(), rng.nextFloat() * 0.58f, 1.0f + rng.nextFloat() * 1.8f)
        }
    }
    val showStars = palette.phase == SolarPhase.MIDNIGHT || palette.phase == SolarPhase.TWILIGHT
    val starAlphaMultiplier = when (palette.phase) {
        SolarPhase.MIDNIGHT -> 0.50f
        SolarPhase.TWILIGHT -> 0.24f
        else -> 0f
    }

    val infinite = rememberInfiniteTransition(label = "skyPulse")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowDrift"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to palette.skyTop,
                    0.46f to palette.skyMid,
                    1.0f to palette.skyBottom
                )
            )
        )

        val orbCenter = Offset(
            x = size.width * (0.76f + (drift - 0.5f) * 0.06f),
            y = size.height * (0.14f + (drift - 0.5f) * 0.03f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.celestialGlow, Color.Transparent),
                center = orbCenter,
                radius = size.width * 0.72f
            ),
            radius = size.width * 0.72f,
            center = orbCenter
        )

        val secondaryGlow = Offset(
            x = size.width * 0.16f,
            y = size.height * 0.34f
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.accentSecondary.copy(alpha = 0.14f), Color.Transparent),
                center = secondaryGlow,
                radius = size.width * 0.58f
            ),
            radius = size.width * 0.58f,
            center = secondaryGlow
        )

        if (showStars && starAlphaMultiplier > 0f) {
            stars.forEachIndexed { idx, (nx, ny, radius) ->
                val phase = (drift * 2f * PI + idx * 0.7).toFloat()
                val twinkle = 0.55f + 0.45f * sin(phase)
                drawCircle(
                    color = Color.White.copy(alpha = starAlphaMultiplier * twinkle),
                    radius = radius,
                    center = Offset(nx * size.width, ny * size.height)
                )
            }
        }
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    elevated: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAtmospherePalette.current
    val shape = RoundedCornerShape(cornerRadius)
    val glass = if (elevated) palette.glassElevatedFill else palette.glassFill
    val fill = if (palette.isNightSky) {
        lerp(palette.skyMid, Color.White, if (elevated) 0.075f else 0.04f).copy(alpha = 0.88f)
    } else glass
    val borderBrush = Brush.verticalGradient(
        colors = listOf(palette.glassBorderTop, palette.glassBorderBottom)
    )

    val clickableMod = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .shadow(
                elevation = if (elevated) 6.dp else 2.dp,
                shape = shape,
                clip = false,
                ambientColor = palette.skyTop.copy(alpha = if (elevated) 0.22f else 0.12f),
                spotColor = palette.skyTop.copy(alpha = if (elevated) 0.28f else 0.16f)
            )
            .clip(shape)
            .background(fill)
            .border(BorderStroke(0.75.dp, borderBrush), shape)
            .then(clickableMod),
        content = content
    )
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalAtmospherePalette.current
    val shape = RoundedCornerShape(50)
    Surface(
        modifier = modifier.then(
            if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
        ),
        shape = shape,
        color = containerColor ?: palette.pillContainer,
        border = BorderStroke(0.75.dp, palette.glassBorderTop.copy(alpha = 0.16f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun TabularText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    maxLines: Int = 1
) {
    Text(
        text = text,
        modifier = modifier,
        style = style.copy(
            fontFeatureSettings = "tnum",
            fontSize = if (fontSize != TextUnit.Unspecified) fontSize else style.fontSize,
            fontWeight = fontWeight ?: style.fontWeight,
            lineHeight = if (lineHeight != TextUnit.Unspecified) lineHeight else style.lineHeight
        ),
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
fun SolarArcIndicator(
    solarState: SolarState,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtmospherePalette.current
    val progress = solarState.dayArcProgress.coerceIn(0.03f, 0.97f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
    ) {
        val leftX = 8.dp.toPx()
        val rightX = size.width - leftX
        val horizonY = size.height - 6.dp.toPx()
        val peakY = 6.dp.toPx()
        val ctrlX = size.width / 2f
        val ctrlY = 2f * peakY - horizonY

        // Horizon baseline
        drawLine(
            color = palette.textSecondary.copy(alpha = 0.25f),
            start = Offset(leftX, horizonY),
            end = Offset(rightX, horizonY),
            strokeWidth = 0.6.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()), 0f)
        )

        // Full arc background
        val fullPath = Path().apply {
            moveTo(leftX, horizonY)
            quadraticTo(ctrlX, ctrlY, rightX, horizonY)
        }
        drawPath(
            path = fullPath,
            color = palette.textSecondary.copy(alpha = 0.22f),
            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
        )

        // Active path sampled up to progress
        val t = progress
        val sunX = (1 - t) * (1 - t) * leftX + 2 * (1 - t) * t * ctrlX + t * t * rightX
        val sunY = (1 - t) * (1 - t) * horizonY + 2 * (1 - t) * t * ctrlY + t * t * horizonY

        val activePath = Path().apply {
            moveTo(leftX, horizonY)
            quadraticTo(leftX + t * (ctrlX - leftX), horizonY + t * (ctrlY - horizonY), sunX, sunY)
        }
        drawPath(
            path = activePath,
            color = palette.accentPrimary.copy(alpha = 0.85f),
            style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        )

        // Celestial orb
        val orbColor = if (solarState.isDaylight) palette.celestialCore else palette.accentSecondary
        drawCircle(
            color = orbColor.copy(alpha = 0.35f),
            radius = 8.dp.toPx(),
            center = Offset(sunX, sunY)
        )
        drawCircle(
            color = orbColor,
            radius = 3.5.dp.toPx(),
            center = Offset(sunX, sunY)
        )
    }
}

@Composable
fun FloatingGlassDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    labels: Triple<String, String, String>,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtmospherePalette.current
    val items: List<Pair<String, ImageVector>> = listOf(
        labels.first to Icons.Rounded.Public,
        labels.second to Icons.Rounded.Bookmarks,
        labels.third to Icons.Rounded.Tune
    )
    val dockShape = RoundedCornerShape(32.dp)
    val dockFill = if (palette.isNightSky) Color(0xF00D182D) else Color(0xF5FFFFFF)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        palette.skyBottom.copy(alpha = 0.84f),
                        palette.skyBottom.copy(alpha = 0.98f)
                    )
                )
            )
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .shadow(8.dp, dockShape)
                .clip(dockShape)
                .background(dockFill)
                .border(
                    BorderStroke(
                        1.dp,
                        Brush.verticalGradient(listOf(palette.glassBorderTop, palette.glassBorderBottom))
                    ),
                    dockShape
                )
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, (label, icon) ->
                val selected = selectedTab == index
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        palette.accentPrimary.copy(alpha = 0.12f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(260),
                    label = "dockTabBg"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) palette.accentPrimary else palette.textSecondary,
                    animationSpec = tween(260),
                    label = "dockTabFg"
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillColor)
                        .selectable(selected = selected, role = Role.Tab) { onSelectTab(index) }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        color = contentColor,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun PulseDot(
    color: Color,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "dotPulse")
    val scale by infinite.animateFloat(
        initialValue = 0.75f,
        targetValue = 1.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dotScale"
    )
    val alpha by infinite.animateFloat(
        initialValue = 0.65f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dotAlpha"
    )

    Box(modifier = modifier.size(16.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Box(
                modifier = Modifier
                    .size((9 * scale).dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
        }
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
    }
}
