package io.meridian.geotz.ui.map

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.location.LocationDriftEngine
import io.meridian.geotz.core.model.MapStyleOption
import io.meridian.geotz.ui.theme.GlassCard
import io.meridian.geotz.ui.theme.GlassPill
import io.meridian.geotz.ui.theme.LocalAtmospherePalette
import io.meridian.geotz.ui.theme.TabularText
import java.time.Instant
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh

object WebMercator {
    private const val MAX_LAT = 85.05112878

    fun latToNormY(lat: Double): Double {
        val clamped = lat.coerceIn(-MAX_LAT, MAX_LAT)
        val sinLat = sin(Math.toRadians(clamped))
        return (0.5 - ln((1.0 + sinLat) / (1.0 - sinLat)) / (4.0 * PI)).coerceIn(0.0, 1.0)
    }

    fun lonToNormX(lon: Double): Double {
        return (((lon + 180.0) / 360.0) % 1.0 + 1.0) % 1.0
    }

    fun normToLatLon(nx: Double, ny: Double): Pair<Double, Double> {
        val wrappedX = ((nx % 1.0) + 1.0) % 1.0
        val lon = wrappedX * 360.0 - 180.0
        val clampedY = ny.coerceIn(0.0, 1.0)
        val n = PI - 2.0 * PI * clampedY
        val lat = Math.toDegrees(atan(sinh(n)))
        return lat.coerceIn(-85.0, 85.0) to lon
    }
}

@Composable
fun ChronoMapView(
    anchorLat: Double,
    anchorLon: Double,
    driftedLat: Double,
    driftedLon: Double,
    driftRadiusMeters: Float,
    showDriftRing: Boolean,
    mapStyle: MapStyleOption,
    tileCache: SlippyTileCache,
    modifier: Modifier = Modifier,
    zoom: Float = 11.2f,
    interactive: Boolean = false,
    onMapTap: ((Double, Double) -> Unit)? = null,
    onCenterChanged: ((Double, Double) -> Unit)? = null,
    onZoomChanged: ((Float) -> Unit)? = null
) {
    val palette = LocalAtmospherePalette.current
    val tick = tileCache.invalidationTick

    var cameraLat by remember { mutableDoubleStateOf(anchorLat) }
    var cameraLon by remember { mutableDoubleStateOf(anchorLon) }

    LaunchedEffect(anchorLat, anchorLon, interactive) {
        if (!interactive) {
            cameraLat = anchorLat
            cameraLon = anchorLon
        }
    }

    val animCenterX by animateFloatAsState(
        targetValue = WebMercator.lonToNormX(if (interactive) cameraLon else anchorLon).toFloat(),
        animationSpec = tween(if (interactive) 80 else 650, easing = FastOutSlowInEasing),
        label = "mapCamX"
    )
    val animCenterY by animateFloatAsState(
        targetValue = WebMercator.latToNormY(if (interactive) cameraLat else anchorLat).toFloat(),
        animationSpec = tween(if (interactive) 80 else 650, easing = FastOutSlowInEasing),
        label = "mapCamY"
    )
    val animZoom by animateFloatAsState(
        targetValue = zoom.coerceIn(1.5f, 16.5f),
        animationSpec = tween(if (interactive) 80 else 550, easing = FastOutSlowInEasing),
        label = "mapZoom"
    )

    val infinite = rememberInfiniteTransition(label = "sonar")
    val sonarProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sonarPhase"
    )

    val useDarkTiles = when (mapStyle) {
        MapStyleOption.DARK_MATTER -> true
        MapStyleOption.VOYAGER -> false
        MapStyleOption.AUTO -> palette.isNightSky
        MapStyleOption.VECTOR_OFFLINE -> palette.isNightSky
    }
    val fetchTiles = mapStyle != MapStyleOption.VECTOR_OFFLINE

    val terminatorData = remember(Instant.now().epochSecond / 120L) {
        SolarAtmosphere.computeTerminatorCurve(Instant.now(), samples = 64)
    }

    val gestureMod = if (interactive) {
        Modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoomChange, _ ->
                    val currentZ = zoom.coerceIn(1.5f, 16.5f)
                    val newZoom = (currentZ + kotlin.math.log2(zoomChange.toDouble()).toFloat())
                        .coerceIn(1.5f, 16.5f)
                    onZoomChanged?.invoke(newZoom)

                    val tilePx = 256.0 * density * 2.0.pow(newZoom.toDouble())
                    val nx = WebMercator.lonToNormX(cameraLon) - pan.x / tilePx
                    val ny = (WebMercator.latToNormY(cameraLat) - pan.y / tilePx).coerceIn(0.02, 0.98)
                    val (newLat, newLon) = WebMercator.normToLatLon(nx, ny)
                    cameraLat = newLat
                    cameraLon = newLon
                    onCenterChanged?.invoke(newLat, newLon)
                }
            }
            .pointerInput(zoom) {
                detectTapGestures { offset ->
                    val tilePx = 256.0 * density * 2.0.pow(zoom.toDouble())
                    val centerNx = WebMercator.lonToNormX(cameraLon)
                    val centerNy = WebMercator.latToNormY(cameraLat)
                    val dx = (offset.x - size.width / 2f) / tilePx
                    val dy = (offset.y - size.height / 2f) / tilePx
                    val (lat, lon) = WebMercator.normToLatLon(centerNx + dx, centerNy + dy)
                    onMapTap?.invoke(lat, lon)
                }
            }
    } else {
        Modifier
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(gestureMod)
    ) {
        // Consume tick so tile decode completion triggers redraw
        @Suppress("UNUSED_VARIABLE")
        val invalidateRef = tick

        val baseBg = if (useDarkTiles) Color(0xFF0A1424) else Color(0xFFE7EFF8)
        drawRect(baseBg)

        val tileSizePx = 256f * density
        val worldPx = tileSizePx * 2.0.pow(animZoom.toDouble())
        val camNx = animCenterX.toDouble()
        val camNy = animCenterY.toDouble()
        val halfW = size.width / 2.0
        val halfH = size.height / 2.0

        fun project(lat: Double, lon: Double): Offset {
            var dxNorm = WebMercator.lonToNormX(lon) - camNx
            if (dxNorm > 0.5) dxNorm -= 1.0
            if (dxNorm < -0.5) dxNorm += 1.0
            val dyNorm = WebMercator.latToNormY(lat) - camNy
            return Offset(
                x = (halfW + dxNorm * worldPx).toFloat(),
                y = (halfH + dyNorm * worldPx).toFloat()
            )
        }

        // Vector graticule & offline coastlines underneath tiles (instant visual even while loading)
        val gridColor = if (useDarkTiles) Color(0x1893C5FD) else Color(0x220284C7)
        for (lonLine in -150..180 step 30) {
            val p1 = project(80.0, lonLine.toDouble())
            val p2 = project(-80.0, lonLine.toDouble())
            if (kotlin.math.abs(p1.x - p2.x) < size.width * 0.7f) {
                drawLine(gridColor, p1, p2, strokeWidth = 1f)
            }
        }
        for (latLine in -60..60 step 30) {
            val p1 = project(latLine.toDouble(), -180.0)
            val p2 = project(latLine.toDouble(), 179.9)
            drawLine(gridColor, Offset(0f, p1.y), Offset(size.width, p2.y), strokeWidth = 1f)
        }

        val landFill = if (useDarkTiles) Color(0xFF152844) else Color(0xFFD2E1F0)
        val landStroke = if (useDarkTiles) Color(0x4038BDF8) else Color(0x550284C7)
        for (poly in WorldCoastlines.landmasses) {
            if (poly.size < 3) continue
            val path = Path()
            var prevX: Float? = null
            poly.forEachIndexed { idx, (lat, lon) ->
                val pt = project(lat, lon)
                if (idx == 0 || (prevX != null && kotlin.math.abs(pt.x - prevX!!) > size.width * 0.65f)) {
                    path.moveTo(pt.x, pt.y)
                } else {
                    path.lineTo(pt.x, pt.y)
                }
                prevX = pt.x
            }
            drawPath(path, color = landFill)
            drawPath(
                path,
                color = landStroke,
                style = Stroke(width = 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Online Slippy Tiles
        if (fetchTiles) {
            val zInt = floor(animZoom).toInt().coerceIn(1, 16)
            val maxTile = 1 shl zInt
            val zTilePx = (worldPx / maxTile).toFloat()
            val viewLeftPx = camNx * worldPx - halfW
            val viewTopPx = camNy * worldPx - halfH
            val startTx = floor(viewLeftPx / zTilePx).toInt()
            val endTx = ceil((viewLeftPx + size.width) / zTilePx).toInt()
            val startTy = floor(viewTopPx / zTilePx).toInt().coerceIn(0, maxTile - 1)
            val endTy = ceil((viewTopPx + size.height) / zTilePx).toInt().coerceIn(0, maxTile - 1)
            val tileStyle = if (useDarkTiles) TileStyle.DARK_MATTER else TileStyle.VOYAGER

            for (tx in startTx..endTx) {
                for (ty in startTy..endTy) {
                    val dstX = (tx * zTilePx - viewLeftPx).roundToInt()
                    val dstY = (ty * zTilePx - viewTopPx).roundToInt()
                    val dstSize = ceil(zTilePx).toInt() + 1
                    val bmp = tileCache.getOrFetchTile(tileStyle, zInt, tx, ty)
                    if (bmp != null) {
                        drawImage(
                            image = bmp,
                            dstOffset = IntOffset(dstX, dstY),
                            dstSize = IntSize(dstSize, dstSize)
                        )
                    }
                    if (useDarkTiles) {
                        val refBmp = tileCache.getOrFetchTile(TileStyle.DARK_REFERENCE, zInt, tx, ty)
                        if (refBmp != null) {
                            drawImage(
                                image = refBmp,
                                dstOffset = IntOffset(dstX, dstY),
                                dstSize = IntSize(dstSize, dstSize)
                            )
                        }
                    }
                }
            }
        }

        // Solar Terminator overlay on wide/regional zooms
        if (animZoom <= 5.2f) {
            val (curve, darkIsSouth) = terminatorData
            if (curve.isNotEmpty()) {
                val termPath = Path()
                val shadowPath = Path()
                val edgeLat = if (darkIsSouth) -84.9 else 84.9

                val pts = curve.map { (lat, lon) -> project(lat, lon) }
                    .sortedBy { it.x }
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) {
                        termPath.moveTo(p.x, p.y)
                        shadowPath.moveTo(p.x, p.y)
                    } else {
                        termPath.lineTo(p.x, p.y)
                        shadowPath.lineTo(p.x, p.y)
                    }
                }
                val edgeY = project(edgeLat, 0.0).y
                shadowPath.lineTo(pts.last().x, edgeY)
                shadowPath.lineTo(pts.first().x, edgeY)
                shadowPath.close()

                drawPath(
                    path = shadowPath,
                    color = Color(0xFF030A18).copy(alpha = if (useDarkTiles) 0.34f else 0.20f)
                )
                drawPath(
                    path = termPath,
                    color = palette.warningColor.copy(alpha = 0.65f),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                )
            }
        }

        // Target Anchor + Drift Radius + Live Drifted GPS Marker
        val anchorPt = project(anchorLat, anchorLon)
        val driftedPt = project(driftedLat, driftedLon)

        if (showDriftRing) {
            val cosLat = cos(Math.toRadians(anchorLat)).coerceAtLeast(0.1)
            val metersPerPx = (40_075_016.686 * cosLat) / worldPx
            val radiusPx = (driftRadiusMeters / metersPerPx).toFloat().coerceIn(8f, 220f)
            drawCircle(
                color = palette.accentPrimary.copy(alpha = 0.14f),
                radius = radiusPx,
                center = anchorPt
            )
            drawCircle(
                color = palette.accentPrimary.copy(alpha = 0.45f),
                radius = radiusPx,
                center = anchorPt,
                style = Stroke(width = 1.6f)
            )
        }

        // Sonar pulse ring around anchor
        drawCircle(
            color = palette.accentPrimary.copy(alpha = (1f - sonarProgress) * 0.48f),
            radius = 12f + sonarProgress * 38f,
            center = anchorPt,
            style = Stroke(width = 2.4f)
        )

        // Anchor pin
        drawCircle(color = Color.White, radius = 11f, center = anchorPt)
        drawCircle(color = palette.accentPrimary, radius = 7.5f, center = anchorPt)

        // Live drifted dot when drift separates it visually from anchor
        val driftedDist = kotlin.math.hypot(driftedPt.x - anchorPt.x, driftedPt.y - anchorPt.y)
        if (driftedDist > 3f) {
            drawLine(
                color = palette.accentSecondary.copy(alpha = 0.7f),
                start = anchorPt,
                end = driftedPt,
                strokeWidth = 2f
            )
            drawCircle(color = Color.White, radius = 7.5f, center = driftedPt)
            drawCircle(color = palette.positiveColor, radius = 5f, center = driftedPt)
        }
    }
}

@Composable
fun FullScreenMapPickerDialog(
    initialLat: Double,
    initialLon: Double,
    ipAnchorLat: Double?,
    ipAnchorLon: Double?,
    driftRadiusMeters: Float,
    driftEnabled: Boolean,
    mapStyle: MapStyleOption,
    tileCache: SlippyTileCache,
    isChinese: Boolean,
    onDismiss: () -> Unit,
    onSavePlace: (Double, Double) -> Unit,
    onApplyCoordinates: (Double, Double) -> Unit
) {
    val palette = LocalAtmospherePalette.current
    var pickedLat by remember { mutableDoubleStateOf(initialLat) }
    var pickedLon by remember { mutableDoubleStateOf(initialLon) }
    var zoom by remember { mutableFloatStateOf(12.2f) }
    var mapCenterLat by remember { mutableDoubleStateOf(initialLat) }
    var mapCenterLon by remember { mutableDoubleStateOf(initialLon) }

    val deltaMeters = if (ipAnchorLat != null && ipAnchorLon != null) {
        LocationDriftEngine.distanceMeters(ipAnchorLat, ipAnchorLon, pickedLat, pickedLon)
    } else null

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            ChronoMapView(
                anchorLat = pickedLat,
                anchorLon = pickedLon,
                driftedLat = pickedLat,
                driftedLon = pickedLon,
                driftRadiusMeters = driftRadiusMeters,
                showDriftRing = driftEnabled,
                mapStyle = mapStyle,
                tileCache = tileCache,
                zoom = zoom,
                interactive = true,
                onMapTap = { lat, lon ->
                    pickedLat = lat
                    pickedLon = lon
                },
                onCenterChanged = { lat, lon ->
                    mapCenterLat = lat
                    mapCenterLon = lon
                },
                onZoomChanged = { z -> zoom = z }
            )

            // Top HUD
            GlassCard(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth(),
                cornerRadius = 22.dp,
                elevated = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isChinese) "点击地图微调锚点坐标" else "Tap anywhere on map to adjust pin",
                            color = palette.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        val distStr = deltaMeters?.let { d ->
                            if (d >= 1000) " · %.1f km".format(d / 1000.0) else " · %d m".format(d.toInt())
                        }.orEmpty()
                        TabularText(
                            text = "%.5f, %.5f%s".format(pickedLat, pickedLon, distStr),
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = palette.textPrimary
                        )
                    }
                }
            }

            // Zoom & World View controls
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassPill(
                    modifier = Modifier.size(42.dp),
                    onClick = { zoom = (zoom + 1.2f).coerceAtMost(16.5f) }
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = palette.textPrimary)
                }
                GlassPill(
                    modifier = Modifier.size(42.dp),
                    onClick = { zoom = (zoom - 1.2f).coerceAtLeast(1.8f) }
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = palette.textPrimary)
                }
                GlassPill(
                    modifier = Modifier.size(42.dp),
                    onClick = {
                        zoom = if (zoom > 4f) 2.2f else 12.2f
                    }
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = "World / City view", tint = palette.accentPrimary)
                }
            }

            // Bottom Actions
            GlassCard(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth(),
                cornerRadius = 24.dp,
                elevated = true
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (ipAnchorLat != null && ipAnchorLon != null) {
                            GlassPill(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp),
                                onClick = {
                                    pickedLat = ipAnchorLat
                                    pickedLon = ipAnchorLon
                                    zoom = 12.2f
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.MyLocation,
                                        contentDescription = null,
                                        tint = palette.accentPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isChinese) "回 IP 原点" else "IP Origin",
                                        color = palette.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        GlassPill(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp),
                            onClick = { onSavePlace(pickedLat, pickedLon) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.BookmarkAdd,
                                    contentDescription = null,
                                    tint = palette.accentSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isChinese) "收藏此点" else "Save Pin",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Button(
                        onClick = { onApplyCoordinates(pickedLat, pickedLon) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accentPrimary,
                            contentColor = if (palette.isNightSky) Color(0xFF06101E) else Color.White
                        )
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isChinese) "应用微调坐标（保留时区）" else "Apply Fine-Tuned Coordinates",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
