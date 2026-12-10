package io.meridian.geotz.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.meridian.geotz.core.model.AppSettings
import io.meridian.geotz.core.model.MapStyleOption
import io.meridian.geotz.core.model.PrivilegeMode
import io.meridian.geotz.core.model.ProxyType
import io.meridian.geotz.core.model.ThemeMode
import io.meridian.geotz.ui.MeridianUiState
import io.meridian.geotz.ui.theme.GlassCard
import io.meridian.geotz.ui.theme.GlassPill
import io.meridian.geotz.ui.theme.LocalAtmospherePalette
import io.meridian.geotz.ui.theme.TabularText
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: MeridianUiState,
    isChinese: Boolean,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onGrantMockLocation: () -> Unit,
    onRequestRuntimePermissions: () -> Unit,
    onOpenDateTimeSettings: () -> Unit,
    onRunBenchmarks: () -> Unit,
    onNotify: (String) -> Unit
) {
    val palette = LocalAtmospherePalette.current
    val diag = state.diagnostics
    val settings = state.settings

    var proxyHostInput by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPortInput by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }
    var customEndpointInput by remember(settings.customEndpointUrl) { mutableStateOf(settings.customEndpointUrl) }
    var ipInfoTokenInput by remember(settings.ipInfoToken) { mutableStateOf(settings.ipInfoToken) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = if (isChinese) "控制台" else "Console",
                color = palette.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 1. Privilege Diagnostics
        item {
            GlassCard(cornerRadius = 24.dp, elevated = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isChinese) "混合权限引擎诊断" else "Hybrid Privilege Diagnostics",
                                color = palette.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when (diag.activeMode) {
                                    PrivilegeMode.ROOT -> if (isChinese) "当前使用 Root (su) 引擎" else "Active: Root (su)"
                                    PrivilegeMode.SHIZUKU -> if (isChinese) "当前使用 Shizuku 特权引擎" else "Active: Shizuku"
                                    PrivilegeMode.STANDARD -> if (isChinese) "当前为免 Root 标准模式" else "Active: Standard Fallback"
                                },
                                color = palette.accentPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        GlassPill(onClick = onRefreshDiagnostics) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = palette.textPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isChinese) "检测" else "Probe",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    DiagRow(
                        label = "Root (su)",
                        status = if (diag.rootAvailable) {
                            if (isChinese) "已授权 (uid=0)" else "Granted (uid=0)"
                        } else {
                            if (isChinese) "未检测到 / 未授权" else "Unavailable"
                        },
                        ok = diag.rootAvailable
                    )

                    val shizukuStatus = when {
                        diag.shizukuRunning && diag.shizukuPermissionGranted ->
                            "UID ${diag.shizukuUid ?: "?"} ${if (isChinese) "已就绪" else "Ready"}"
                        diag.shizukuRunning ->
                            if (isChinese) "运行中 · 待授权" else "Running · Grant Needed"
                        diag.shizukuInstalled ->
                            if (isChinese) "已安装未启动" else "Installed · Stopped"
                        else ->
                            if (isChinese) "未安装" else "Not Installed"
                    }
                    DiagRow(
                        label = "Shizuku",
                        status = shizukuStatus,
                        ok = diag.shizukuRunning && diag.shizukuPermissionGranted,
                        actionText = when {
                            diag.shizukuRunning && !diag.shizukuPermissionGranted -> if (isChinese) "授权" else "Grant"
                            diag.shizukuInstalled && !diag.shizukuRunning -> if (isChinese) "打开" else "Open"
                            else -> null
                        },
                        onAction = {
                            if (diag.shizukuRunning) onRequestShizuku() else onOpenShizukuApp()
                        }
                    )

                    DiagRow(
                        label = if (isChinese) "模拟定位权限" else "Mock Location",
                        status = if (diag.mockLocationGranted) {
                            if (isChinese) "已允许" else "Allowed"
                        } else {
                            if (isChinese) "未允许" else "Not Set"
                        },
                        ok = diag.mockLocationGranted,
                        actionText = if (!diag.mockLocationGranted) {
                            if (isChinese) "修复" else "Fix"
                        } else null,
                        onAction = onGrantMockLocation
                    )

                    DiagRow(
                        label = if (isChinese) "定位 / 通知权限" else "Location & Notifications",
                        status = if (diag.locationPermissionGranted && diag.notificationPermissionGranted) {
                            if (isChinese) "完整授权" else "Granted"
                        } else {
                            if (isChinese) "建议补全" else "Incomplete"
                        },
                        ok = diag.locationPermissionGranted && diag.notificationPermissionGranted,
                        actionText = if (!(diag.locationPermissionGranted && diag.notificationPermissionGranted)) {
                            if (isChinese) "请求" else "Allow"
                        } else null,
                        onAction = onRequestRuntimePermissions
                    )

                    if (diag.activeMode == PrivilegeMode.STANDARD) {
                        GlassPill(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenDateTimeSettings
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = palette.warningColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isChinese) "快捷打开系统「日期与时间」设置" else "Open System Date & Time Settings",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Automation & Drift
        item {
            GlassCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isChinese) "后台监听与真实感微漂移" else "Automation & GPS Micro-Drift",
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    SettingToggleRow(
                        title = if (isChinese) "后台监听网络/VPN 变化" else "Watch Network / VPN Changes",
                        subtitle = if (isChinese) "运行期间切换代理或 Wi-Fi 后防抖 2.5s 自动刷新 IP 定位与时区" else "Auto-sync on network/VPN switch (2.5s debounce) while active",
                        checked = settings.autoMonitorNetwork,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(autoMonitorNetwork = checked) }
                        }
                    )

                    SettingToggleRow(
                        title = if (isChinese) "真实感 GPS 微漂移" else "Realistic GPS Micro-Drift",
                        subtitle = if (isChinese) "模拟自然步行/基站轻微波动，防止静止坐标僵硬" else "Smooth bounded wandering around anchor coordinate",
                        checked = settings.driftEnabled,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(driftEnabled = checked) }
                        }
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isChinese) "漂移半径" else "Drift Radius",
                                color = palette.textPrimary,
                                fontSize = 13.sp
                            )
                            TabularText(
                                text = "${settings.driftRadiusMeters.roundToInt()} m",
                                color = palette.accentPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = settings.driftRadiusMeters,
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(driftRadiusMeters = v.roundToInt().toFloat()) }
                            },
                            valueRange = 15f..120f,
                            enabled = settings.driftEnabled,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accentPrimary,
                                activeTrackColor = palette.accentPrimary
                            )
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isChinese) "定位推送间隔" else "Push Interval",
                                color = palette.textPrimary,
                                fontSize = 13.sp
                            )
                            TabularText(
                                text = "${settings.updateIntervalSec} s",
                                color = palette.accentPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Slider(
                            value = settings.updateIntervalSec.toFloat(),
                            onValueChange = { v ->
                                onUpdateSettings { it.copy(updateIntervalSec = v.roundToInt().coerceIn(1, 5)) }
                            },
                            valueRange = 1f..5f,
                            steps = 3,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.accentPrimary,
                                activeTrackColor = palette.accentPrimary
                            )
                        )
                    }

                    Text(
                        text = if (isChinese) {
                            "提示：从手机顶部下滑两次并编辑快捷开关，可将「时境同步」磁贴加入控制中心。"
                        } else {
                            "Tip: Edit Android Quick Settings to add the 'Meridian Sync' tile for 1-tap toggle."
                        },
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        // 3. IP Providers & Proxy
        item {
            GlassCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isChinese) "IP 地理源与网络代理" else "IP Providers & Proxy",
                            color = palette.textPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        GlassPill(onClick = onRunBenchmarks) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.isBenchmarking) {
                                    CircularProgressIndicator(
                                        color = palette.accentPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(13.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.Speed,
                                        contentDescription = null,
                                        tint = palette.accentPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isChinese) "节点测速" else "Benchmark",
                                    color = palette.textPrimary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    if (state.benchmarks.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.pillContainer)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            state.benchmarks.forEach { b ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = b.providerName,
                                            color = palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (b.success) "${b.ip} · ${b.summary}" else (b.error ?: "Failed"),
                                            color = palette.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TabularText(
                                        text = if (b.success) "${b.latencyMs}ms" else "ERR",
                                        color = if (b.success) palette.positiveColor else palette.dangerColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    SettingToggleRow(
                        title = if (isChinese) "优先 IPv4 查询" else "Prefer IPv4 Lookup",
                        subtitle = if (isChinese) "避免双栈分流时 IPv6 直连导致误判为本地 IP" else "Prioritize IPv4 DNS to avoid split-tunnel IPv6 leaks",
                        checked = settings.preferIpv4,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(preferIpv4 = checked) }
                        }
                    )

                    Text(
                        text = if (isChinese) "网络通道 / 本地代理" else "Proxy Mode",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    SegmentedChips(
                        options = listOf(
                            ProxyType.DIRECT to if (isChinese) "系统/VPN 直连" else "Direct / VPN",
                            ProxyType.HTTP to "HTTP",
                            ProxyType.SOCKS5 to "SOCKS5"
                        ),
                        selected = settings.proxyType,
                        onSelect = { p -> onUpdateSettings { it.copy(proxyType = p) } }
                    )

                    if (settings.proxyType != ProxyType.DIRECT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = proxyHostInput,
                                onValueChange = { proxyHostInput = it },
                                modifier = Modifier.weight(1.6f),
                                singleLine = true,
                                label = { Text(if (isChinese) "代理主机" else "Host") }
                            )
                            OutlinedTextField(
                                value = proxyPortInput,
                                onValueChange = { proxyPortInput = it.filter { ch -> ch.isDigit() } },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                label = { Text(if (isChinese) "端口" else "Port") }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customEndpointInput,
                        onValueChange = { customEndpointInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (isChinese) "自定义 IP API (可选，优先使用)" else "Custom IP API URL (Optional)") },
                        placeholder = { Text("https://...") }
                    )

                    OutlinedTextField(
                        value = ipInfoTokenInput,
                        onValueChange = { ipInfoTokenInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (isChinese) "IPinfo Token (可选)" else "IPinfo Token (Optional)") }
                    )

                    GlassPill(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = palette.accentPrimary.copy(alpha = 0.18f),
                        onClick = {
                            val port = proxyPortInput.toIntOrNull()?.coerceIn(1, 65535) ?: 7890
                            onUpdateSettings {
                                it.copy(
                                    proxyHost = proxyHostInput.trim().ifEmpty { "127.0.0.1" },
                                    proxyPort = port,
                                    customEndpointUrl = customEndpointInput.trim(),
                                    ipInfoToken = ipInfoTokenInput.trim()
                                )
                            }
                            onNotify(if (isChinese) "网络与接口设置已保存" else "Network settings saved")
                        }
                    ) {
                        Text(
                            text = if (isChinese) "保存网络与接口设置" else "Save Network Settings",
                            color = palette.accentPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(vertical = 10.dp)
                        )
                    }
                }
            }
        }

        // 4. Appearance
        item {
            GlassCard(cornerRadius = 24.dp) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isChinese) "外观与天象" else "Appearance & Atmosphere",
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    SegmentedChips(
                        options = listOf(
                            ThemeMode.SYSTEM to if (isChinese) "跟随系统" else "System",
                            ThemeMode.LIGHT to if (isChinese) "浅色" else "Light",
                            ThemeMode.DARK to if (isChinese) "深色" else "Dark"
                        ),
                        selected = settings.themeMode,
                        onSelect = { m -> onUpdateSettings { it.copy(themeMode = m) } }
                    )

                    SettingToggleRow(
                        title = if (isChinese) "动态太阳天象背景" else "Dynamic Solar Sky",
                        subtitle = if (isChinese) "随目标城市日出、晴昼、暮光与星夜平滑渐变" else "Adapt backdrop colors to target city solar elevation",
                        checked = settings.dynamicAtmosphere,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(dynamicAtmosphere = checked) }
                        }
                    )

                    Text(
                        text = if (isChinese) "地图底图风格" else "Map Style",
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    SegmentedChips(
                        options = listOf(
                            MapStyleOption.AUTO to if (isChinese) "自动" else "Auto",
                            MapStyleOption.VOYAGER to if (isChinese) "亮色" else "Voyager",
                            MapStyleOption.DARK_MATTER to if (isChinese) "暗夜" else "Dark",
                            MapStyleOption.VECTOR_OFFLINE to if (isChinese) "离线矢量" else "Vector"
                        ),
                        selected = settings.mapStyle,
                        onSelect = { style -> onUpdateSettings { it.copy(mapStyle = style) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun DiagRow(
    label: String,
    status: String,
    ok: Boolean,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val palette = LocalAtmospherePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.pillContainer)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) palette.positiveColor else palette.warningColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = label,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = status,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        if (actionText != null && onAction != null) {
            GlassPill(
                containerColor = palette.accentPrimary.copy(alpha = 0.2f),
                onClick = onAction
            ) {
                Text(
                    text = actionText,
                    color = palette.accentPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalAtmospherePalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = palette.accentPrimary
            )
        )
    }
}

@Composable
private fun <T> SegmentedChips(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    val palette = LocalAtmospherePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.pillContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (isSelected) palette.accentPrimary.copy(alpha = if (palette.isNightSky) 0.30f else 0.16f)
                        else Color.Transparent
                    )
                    .clickable { onSelect(value) }
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (isSelected) palette.accentPrimary else palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
