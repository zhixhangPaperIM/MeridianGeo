package io.meridian.geotz.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.meridian.geotz.core.astro.SolarPhase
import io.meridian.geotz.core.model.PrivilegeMode
import io.meridian.geotz.core.privilege.TimezoneSanitizer
import io.meridian.geotz.ui.MeridianUiState
import io.meridian.geotz.ui.map.ChronoMapView
import io.meridian.geotz.ui.map.FullScreenMapPickerDialog
import io.meridian.geotz.ui.map.SlippyTileCache
import io.meridian.geotz.ui.theme.GlassCard
import io.meridian.geotz.ui.theme.GlassPill
import io.meridian.geotz.ui.theme.LocalAtmospherePalette
import io.meridian.geotz.ui.theme.PulseDot
import io.meridian.geotz.ui.theme.SolarArcIndicator
import io.meridian.geotz.ui.theme.TabularText
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: MeridianUiState,
    tileCache: SlippyTileCache,
    isChinese: Boolean,
    onSyncFromIp: () -> Unit,
    onProbeIpOnly: () -> Unit,
    onApplyFineTuned: (Double, Double) -> Unit,
    onSavePlace: (String, Double, Double, String, String, String, String) -> Unit,
    onRestore: () -> Unit,
    onToggleDrift: () -> Unit,
    onToggleAutoMonitor: () -> Unit,
    onOpenSettings: () -> Unit,
    onGrantMockLocation: () -> Unit,
    onOpenDateTimeSettings: () -> Unit,
    onCopyTimezone: (String) -> Unit
) {
    val palette = LocalAtmospherePalette.current
    var showFullMap by remember { mutableStateOf(false) }
    var saveDialogCoords by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val targetZone = remember(state.displayTimezoneId) {
        runCatching { ZoneId.of(state.displayTimezoneId) }.getOrElse { ZoneId.systemDefault() }
    }
    val zonedNow = remember(state.nowInstant, targetZone) {
        state.nowInstant.atZone(targetZone)
    }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm:ss") }
    val dateFormatter = remember(isChinese) {
        DateTimeFormatter.ofPattern(if (isChinese) "M月d日 EEEE" else "EEE, MMM d", Locale.getDefault())
    }

    val solar = state.solarState
    val phaseLabel = when (solar.phase) {
        SolarPhase.DAWN -> if (isChinese) "破晓" else "Dawn"
        SolarPhase.DAYLIGHT -> if (isChinese) "晴昼" else "Daylight"
        SolarPhase.GOLDEN_HOUR -> if (isChinese) "暮光" else "Golden Hour"
        SolarPhase.TWILIGHT -> if (isChinese) "蓝调" else "Twilight"
        SolarPhase.MIDNIGHT -> if (isChinese) "静夜" else "Midnight"
    }
    val phaseIcon = when (solar.phase) {
        SolarPhase.DAYLIGHT -> Icons.Rounded.WbSunny
        SolarPhase.DAWN, SolarPhase.GOLDEN_HOUR -> Icons.Rounded.WbTwilight
        SolarPhase.TWILIGHT, SolarPhase.MIDNIGHT -> Icons.Rounded.DarkMode
    }

    val privLabel = when (state.diagnostics.activeMode) {
        PrivilegeMode.ROOT -> "Root"
        PrivilegeMode.SHIZUKU -> "Shizuku"
        PrivilegeMode.STANDARD -> if (isChinese) "标准模式" else "Standard"
    }
    val privColor = when (state.diagnostics.activeMode) {
        PrivilegeMode.ROOT, PrivilegeMode.SHIZUKU -> palette.positiveColor
        PrivilegeMode.STANDARD -> palette.warningColor
    }

    val utcOffset = TimezoneSanitizer.formatUtcOffset(state.displayTimezoneId, state.nowInstant)
    val deltaFromDevice = TimezoneSanitizer.formatDeltaFromDevice(
        state.displayTimezoneId,
        state.deviceZoneId,
        state.nowInstant
    )
    val tzSynced = state.displayTimezoneId == state.deviceZoneId

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Top Status Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PulseDot(
                        color = if (state.serviceState.isRunning) palette.positiveColor else palette.accentPrimary,
                        active = state.serviceState.isRunning
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isChinese) "时境" else "Meridian",
                        color = palette.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            state.serviceState.isSyncing -> if (isChinese) "同步中..." else "Syncing..."
                            state.serviceState.isRunning -> if (isChinese) "守护中" else "Active"
                            else -> if (isChinese) "待命" else "Standby"
                        },
                        color = if (state.serviceState.isRunning) palette.positiveColor else palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassPill(onClick = onOpenSettings) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = privColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = privLabel,
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (state.serviceState.isRunning) {
                        GlassPill(onClick = onRestore) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = "Restore",
                                tint = palette.dangerColor,
                                modifier = Modifier
                                    .padding(7.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Celestial Hero Clock Card
        item {
            GlassCard(cornerRadius = 24.dp, elevated = true) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val cityTitle = buildString {
                                append(state.displayCity)
                                if (state.displayCountry.isNotBlank() && state.displayCountry != state.displayCity) {
                                    append(" · ")
                                    append(state.displayCountry)
                                }
                            }
                            Text(
                                text = cityTitle,
                                color = palette.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.serviceState.isCustomFineTuned) {
                                    if (isChinese) "地图微调锚点 · 时区已保留" else "Fine-tuned anchor · TZ kept"
                                } else {
                                    zonedNow.format(dateFormatter)
                                },
                                color = palette.textSecondary,
                                fontSize = 11.5.sp
                            )
                        }

                        GlassPill {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = phaseIcon,
                                    contentDescription = null,
                                    tint = palette.accentPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = phaseLabel,
                                    color = palette.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        TabularText(
                            text = zonedNow.format(timeFormatter),
                            color = palette.textPrimary,
                            fontSize = 38.sp,
                            fontWeight = FontWeight.Light
                        )

                        Column(horizontalAlignment = Alignment.End) {
                            TabularText(
                                text = "${if (solar.elevationDeg >= 0) "+" else ""}${solar.elevationDeg.roundToInt()}°",
                                color = palette.accentPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isChinese) "太阳高度角" else "Solar Elev.",
                                color = palette.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    SolarArcIndicator(solarState = solar)
                    Spacer(modifier = Modifier.height(9.dp))

                    // Telemetry 2x2 Grid
                    val ipInfo = state.displayIpInfo
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TelemetryCell(
                            modifier = Modifier.weight(1f),
                            label = if (isChinese) "目标时区" else "Target TZ",
                            value = "${state.displayTimezoneId.substringAfterLast('/')} · $utcOffset"
                        )
                        TelemetryCell(
                            modifier = Modifier.weight(1f),
                            label = if (isChinese) "本机时区" else "Device TZ",
                            value = if (tzSynced) {
                                if (isChinese) "已同步 ✓" else "Synced ✓"
                            } else {
                                if (isChinese) "相差 $deltaFromDevice" else "Delta $deltaFromDevice"
                            },
                            valueColor = if (tzSynced) palette.positiveColor else palette.warningColor
                        )
                    }
                    Spacer(modifier = Modifier.height(7.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val ipStr = when {
                            state.isProbingIp -> if (isChinese) "探测中..." else "Probing..."
                            ipInfo != null -> ipInfo.ip
                            else -> "—"
                        }
                        TelemetryCell(
                            modifier = Modifier.weight(1.08f),
                            label = if (isChinese) "当前出口 IP" else "Exit IP",
                            value = ipStr,
                            compact = ipStr.length > 16
                        )
                        val ispText = if (ipInfo != null) {
                            val rawIsp = ipInfo.isp.ifBlank { ipInfo.providerName }
                                .substringBefore(',')
                                .trim()
                            val shortIsp = if (rawIsp.length > 8) rawIsp.take(8).trimEnd() + "…" else rawIsp
                            "$shortIsp · ${ipInfo.latencyMs}ms"
                        } else {
                            "—"
                        }
                        TelemetryCell(
                            modifier = Modifier.weight(0.92f),
                            label = if (isChinese) "节点 / 延迟" else "Source / Ping",
                            value = ispText,
                            compact = ispText.length > 14
                        )
                    }
                }
            }
        }

        // 3. Contextual Guidance Banners (Mock Permission / Manual TZ Fallback / Error)
        if (state.serviceState.mockPermissionMissing) {
            item {
                GuidanceBanner(
                    icon = Icons.Rounded.WarningAmber,
                    accent = palette.dangerColor,
                    title = if (isChinese) "尚未开启模拟定位权限" else "Mock Location Permission Required",
                    body = if (isChinese) {
                        "需要授予本应用「模拟位置信息」权限才能接管 GPS 坐标。"
                    } else {
                        "Grant mock location permission so Meridian can update GPS coordinates."
                    },
                    actionLabel = if (isChinese) "一键授权 / 去设置" else "Grant / Open Settings",
                    onAction = onGrantMockLocation
                )
            }
        }

        if (state.serviceState.isRunning && state.serviceState.timezoneNeedsManualFallback) {
            item {
                GuidanceBanner(
                    icon = Icons.Rounded.Schedule,
                    accent = palette.warningColor,
                    title = if (isChinese) "定位已生效 · 时区需手动确认" else "Location Active · Manual Timezone Needed",
                    body = if (isChinese) {
                        "当前模式或系统 ROM 限制直接写入时区，请点击下方按钮前往系统设置选择 ${state.displayTimezoneId}。"
                    } else {
                        "System restricted direct timezone write. Tap below to copy ${state.displayTimezoneId} & open Date & Time settings."
                    },
                    actionLabel = if (isChinese) "复制时区并打开设置" else "Copy & Open Settings",
                    onAction = {
                        onCopyTimezone(state.displayTimezoneId)
                        onOpenDateTimeSettings()
                    }
                )
            }
        }

        state.serviceState.lastError?.let { err ->
            item {
                GuidanceBanner(
                    icon = Icons.Rounded.WarningAmber,
                    accent = palette.dangerColor,
                    title = if (isChinese) "同步异常" else "Sync Issue",
                    body = err,
                    actionLabel = if (isChinese) "重试" else "Retry",
                    onAction = onSyncFromIp
                )
            }
        }

        // 4. Interactive Map Preview Card
        item {
            GlassCard(cornerRadius = 22.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .clickable { showFullMap = true }
                ) {
                    ChronoMapView(
                        anchorLat = state.displayLat,
                        anchorLon = state.displayLon,
                        driftedLat = state.displayDriftedLat,
                        driftedLon = state.displayDriftedLon,
                        driftRadiusMeters = state.settings.driftRadiusMeters,
                        showDriftRing = state.settings.driftEnabled,
                        mapStyle = state.settings.mapStyle,
                        tileCache = tileCache,
                        zoom = 11.4f,
                        interactive = false
                    )

                    // Bottom Overlay Bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0x88040B18))
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            TabularText(
                                text = "%.4f°, %.4f°".format(state.displayDriftedLat, state.displayDriftedLon),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (state.settings.driftEnabled && state.serviceState.isRunning) {
                                    if (isChinese) "微漂移半径 ${state.settings.driftRadiusMeters.toInt()}m · 实时推送" else "Drift ${state.settings.driftRadiusMeters.toInt()}m · Live"
                                } else {
                                    if (isChinese) "点击地图全屏微调坐标" else "Tap map to fine-tune pin"
                                },
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 11.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x990F172A))
                                    .clickable {
                                        saveDialogCoords = state.displayLat to state.displayLon
                                    }
                                    .padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.BookmarkAdd,
                                    contentDescription = "Save Place",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x990F172A))
                                    .clickable { showFullMap = true }
                                    .padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Expand Map",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Quick Chips + Hero CTA
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickToggleChip(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Radar,
                        label = if (isChinese) "微漂移 ${state.settings.driftRadiusMeters.toInt()}m" else "Drift ${state.settings.driftRadiusMeters.toInt()}m",
                        active = state.settings.driftEnabled,
                        onClick = onToggleDrift
                    )
                    QuickToggleChip(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Tune,
                        label = if (isChinese) "自动监听" else "Auto Watch",
                        active = state.settings.autoMonitorNetwork,
                        onClick = onToggleAutoMonitor
                    )
                    QuickToggleChip(
                        modifier = Modifier.weight(0.85f),
                        icon = Icons.Rounded.Refresh,
                        label = if (isChinese) "仅查 IP" else "Probe IP",
                        active = state.isProbingIp,
                        onClick = onProbeIpOnly
                    )
                }

                val ctaGradient = Brush.horizontalGradient(
                    colors = listOf(palette.accentPrimary, palette.accentSecondary)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(ctaGradient)
                        .clickable(enabled = !state.serviceState.isSyncing) { onSyncFromIp() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.serviceState.isSyncing) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (isChinese) "正在解析出口 IP 并同步..." else "Detecting Exit IP & Syncing...",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isChinese) "一键按 IP 同步定位与时区" else "Sync Location & Timezone by IP",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = state.serviceState.isRunning) {
                    GlassPill(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        onClick = onRestore
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = null,
                                tint = palette.dangerColor,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isChinese) "停止模拟并还原真实定位与自动时区" else "Stop & Restore Real GPS & Auto Timezone",
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullMap) {
        FullScreenMapPickerDialog(
            initialLat = state.displayLat,
            initialLon = state.displayLon,
            ipAnchorLat = state.displayIpInfo?.latitude,
            ipAnchorLon = state.displayIpInfo?.longitude,
            driftRadiusMeters = state.settings.driftRadiusMeters,
            driftEnabled = state.settings.driftEnabled,
            mapStyle = state.settings.mapStyle,
            tileCache = tileCache,
            isChinese = isChinese,
            onDismiss = { showFullMap = false },
            onSavePlace = { lat, lon ->
                showFullMap = false
                saveDialogCoords = lat to lon
            },
            onApplyCoordinates = { lat, lon ->
                showFullMap = false
                onApplyFineTuned(lat, lon)
            }
        )
    }

    saveDialogCoords?.let { (lat, lon) ->
        var label by remember(lat, lon) { mutableStateOf(state.displayCity) }
        AlertDialog(
            onDismissRequest = { saveDialogCoords = null },
            title = { Text(if (isChinese) "收藏坐标预设" else "Save Location Preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        singleLine = true,
                        label = { Text(if (isChinese) "预设名称" else "Preset Name") }
                    )
                    Text(
                        text = "%.5f, %.5f · %s".format(lat, lon, state.displayTimezoneId),
                        fontSize = 12.sp,
                        color = palette.textSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSavePlace(
                            label,
                            lat,
                            lon,
                            state.displayCity,
                            state.displayCountry,
                            state.displayCountryCode,
                            state.displayTimezoneId
                        )
                        saveDialogCoords = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary)
                ) {
                    Text(if (isChinese) "保存" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { saveDialogCoords = null }) {
                    Text(if (isChinese) "取消" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun TelemetryCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color? = null,
    compact: Boolean = false
) {
    val palette = LocalAtmospherePalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.pillContainer)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = palette.textSecondary,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        TabularText(
            text = value,
            color = valueColor ?: palette.textPrimary,
            fontSize = if (compact) 11.sp else 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun QuickToggleChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAtmospherePalette.current
    val bg = if (active) {
        palette.accentPrimary.copy(alpha = if (palette.isNightSky) 0.28f else 0.16f)
    } else {
        palette.pillContainer
    }
    GlassPill(
        modifier = modifier.height(38.dp),
        containerColor = bg,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) palette.accentPrimary else palette.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = if (active) palette.accentPrimary else palette.textPrimary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GuidanceBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    val palette = LocalAtmospherePalette.current
    GlassCard(cornerRadius = 20.dp, elevated = true) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            GlassPill(
                containerColor = accent.copy(alpha = 0.18f),
                onClick = onAction
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = actionLabel,
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
