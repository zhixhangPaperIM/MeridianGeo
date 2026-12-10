package io.meridian.geotz.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.astro.SolarPhase
import io.meridian.geotz.core.model.SavedPlace
import io.meridian.geotz.core.model.SyncHistoryItem
import io.meridian.geotz.core.privilege.TimezoneSanitizer
import io.meridian.geotz.ui.MeridianUiState
import io.meridian.geotz.ui.theme.GlassCard
import io.meridian.geotz.ui.theme.GlassPill
import io.meridian.geotz.ui.theme.LocalAtmospherePalette
import io.meridian.geotz.ui.theme.TabularText
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

private fun starterPresets(isChinese: Boolean): List<SavedPlace> = listOf(
    SavedPlace(
        id = "starter-tokyo",
        name = if (isChinese) "东京 · 新宿" else "Tokyo · Shinjuku",
        city = if (isChinese) "东京" else "Tokyo",
        country = if (isChinese) "日本" else "Japan",
        countryCode = "JP",
        latitude = 35.6895,
        longitude = 139.6917,
        timezoneId = "Asia/Tokyo",
        createdAt = 0L
    ),
    SavedPlace(
        id = "starter-london",
        name = if (isChinese) "伦敦 · 威斯敏斯特" else "London · Westminster",
        city = if (isChinese) "伦敦" else "London",
        country = if (isChinese) "英国" else "United Kingdom",
        countryCode = "GB",
        latitude = 51.5074,
        longitude = -0.1278,
        timezoneId = "Europe/London",
        createdAt = 0L
    ),
    SavedPlace(
        id = "starter-ny",
        name = if (isChinese) "纽约 · 曼哈顿" else "New York · Manhattan",
        city = if (isChinese) "纽约" else "New York",
        country = if (isChinese) "美国" else "United States",
        countryCode = "US",
        latitude = 40.7128,
        longitude = -74.0060,
        timezoneId = "America/New_York",
        createdAt = 0L
    ),
    SavedPlace(
        id = "starter-la",
        name = if (isChinese) "洛杉矶 · 圣莫尼卡" else "Los Angeles · Santa Monica",
        city = if (isChinese) "洛杉矶" else "Los Angeles",
        country = if (isChinese) "美国" else "United States",
        countryCode = "US",
        latitude = 34.0195,
        longitude = -118.4912,
        timezoneId = "America/Los_Angeles",
        createdAt = 0L
    ),
    SavedPlace(
        id = "starter-sg",
        name = if (isChinese) "新加坡 · 滨海湾" else "Singapore · Marina Bay",
        city = if (isChinese) "新加坡" else "Singapore",
        country = if (isChinese) "新加坡" else "Singapore",
        countryCode = "SG",
        latitude = 1.2834,
        longitude = 103.8607,
        timezoneId = "Asia/Singapore",
        createdAt = 0L
    )
)

@Composable
fun VaultScreen(
    state: MeridianUiState,
    isChinese: Boolean,
    onApplyPlace: (SavedPlace) -> Unit,
    onSavePlace: (String, Double, Double, String, String, String, String) -> Unit,
    onRenamePlace: (SavedPlace, String) -> Unit,
    onDeletePlace: (String) -> Unit,
    onApplyHistory: (SyncHistoryItem) -> Unit,
    onClearHistory: () -> Unit
) {
    val palette = LocalAtmospherePalette.current
    var subTab by remember { mutableIntStateOf(0) }
    var renameTarget by remember { mutableStateOf<SavedPlace?>(null) }
    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val histFormatter = remember { DateTimeFormatter.ofPattern("MM-dd HH:mm") }
    val starters = remember(isChinese) { starterPresets(isChinese) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isChinese) "足迹" else "Vault",
                    color = palette.textPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                GlassPill(
                    onClick = {
                        onSavePlace(
                            state.displayCity,
                            state.displayLat,
                            state.displayLon,
                            state.displayCity,
                            state.displayCountry,
                            state.displayCountryCode,
                            state.displayTimezoneId
                        )
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            tint = palette.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isChinese) "收藏当前" else "Bookmark Current",
                            color = palette.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Segmented switcher
        item {
            GlassCard(cornerRadius = 20.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tabs = listOf(
                        if (isChinese) "收藏预设 (${state.savedPlaces.size})" else "Presets (${state.savedPlaces.size})",
                        if (isChinese) "同步历史 (${state.history.size})" else "History (${state.history.size})"
                    )
                    tabs.forEachIndexed { idx, label ->
                        val selected = subTab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(15.dp))
                                .background(
                                    if (selected) palette.accentPrimary.copy(alpha = if (palette.isNightSky) 0.28f else 0.16f)
                                    else Color.Transparent
                                )
                                .clickable { subTab = idx }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.accentPrimary else palette.textSecondary,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (subTab == 0) {
            // Starter quick strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isChinese) "快捷全球体验预设（点击直达）" else "Quick Global Presets (Tap to Apply)",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        starters.forEach { preset ->
                            val z = remember(preset.timezoneId) {
                                runCatching { ZoneId.of(preset.timezoneId) }.getOrElse { ZoneId.systemDefault() }
                            }
                            val localTime = state.nowInstant.atZone(z).format(timeFormatter)
                            GlassCard(
                                cornerRadius = 18.dp,
                                onClick = { onApplyPlace(preset) }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = preset.city,
                                        color = palette.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    TabularText(
                                        text = "$localTime · ${TimezoneSanitizer.formatUtcOffset(preset.timezoneId)}",
                                        color = palette.accentPrimary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.savedPlaces.isEmpty()) {
                item {
                    GlassCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.Public,
                                contentDescription = null,
                                tint = palette.accentPrimary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isChinese) "暂无自定义收藏" else "No Custom Presets Yet",
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isChinese) {
                                    "可在主页或全屏地图中点击书签图标收藏任意坐标，或上方一键体验全球城市。"
                                } else {
                                    "Bookmark any IP anchor or map-picked point from Home, or tap a global city above."
                                },
                                color = palette.textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            } else {
                items(state.savedPlaces, key = { it.id }) { place ->
                    val solar = SolarAtmosphere.calculateSolarState(
                        place.latitude,
                        place.longitude,
                        state.nowInstant
                    )
                    val z = remember(place.timezoneId) {
                        runCatching { ZoneId.of(place.timezoneId) }.getOrElse { ZoneId.systemDefault() }
                    }
                    val localClock = state.nowInstant.atZone(z).format(timeFormatter)
                    val phaseDotColor = when (solar.phase) {
                        SolarPhase.DAYLIGHT -> Color(0xFF38BDF8)
                        SolarPhase.DAWN -> Color(0xFFFB923C)
                        SolarPhase.GOLDEN_HOUR -> Color(0xFFF59E0B)
                        SolarPhase.TWILIGHT -> Color(0xFF818CF8)
                        SolarPhase.MIDNIGHT -> Color(0xFF64748B)
                    }

                    GlassCard(cornerRadius = 22.dp, elevated = true) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(phaseDotColor)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = place.name,
                                            color = palette.textPrimary,
                                            fontSize = 15.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${place.timezoneId} · ${TimezoneSanitizer.formatUtcOffset(place.timezoneId)}",
                                            color = palette.textSecondary,
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }

                                TabularText(
                                    text = localClock,
                                    color = palette.accentPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Light
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TabularText(
                                    text = "%.4f°, %.4f°".format(place.latitude, place.longitude),
                                    color = palette.textSecondary,
                                    fontSize = 12.sp
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    IconButton(onClick = { renameTarget = place }) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Rename",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(onClick = { onDeletePlace(place.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete",
                                            tint = palette.dangerColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    GlassPill(
                                        containerColor = palette.accentPrimary.copy(alpha = 0.2f),
                                        onClick = { onApplyPlace(place) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Rounded.PlayArrow,
                                                contentDescription = null,
                                                tint = palette.accentPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text(
                                                text = if (isChinese) "应用" else "Apply",
                                                color = palette.accentPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (state.history.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isChinese) "最近同步记录" else "Recent Sync Events",
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )
                        TextButton(onClick = onClearHistory) {
                            Text(
                                text = if (isChinese) "清空历史" else "Clear All",
                                color = palette.dangerColor,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (state.history.isEmpty()) {
                item {
                    GlassCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = palette.textSecondary,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (isChinese) "暂无同步历史" else "No Sync History",
                                color = palette.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                items(state.history, key = { it.id }) { item ->
                    val ts = Instant.ofEpochMilli(item.timestamp)
                        .atZone(ZoneId.systemDefault())
                        .format(histFormatter)
                    GlassCard(cornerRadius = 20.dp) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${item.city}${if (item.country.isNotBlank()) " · ${item.country}" else ""}",
                                        color = palette.textPrimary,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    TabularText(
                                        text = "${item.ip} · ${item.timezoneId}",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    TabularText(
                                        text = ts,
                                        color = palette.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (item.timezoneApplied) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = if (item.timezoneApplied) palette.positiveColor else palette.warningColor,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = item.privilegeMode.name,
                                            color = palette.textSecondary,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TabularText(
                                    text = "%.4f°, %.4f°".format(item.latitude, item.longitude),
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassPill(
                                        onClick = {
                                            onSavePlace(
                                                item.city,
                                                item.latitude,
                                                item.longitude,
                                                item.city,
                                                item.country,
                                                item.countryCode,
                                                item.timezoneId
                                            )
                                        }
                                    ) {
                                        Text(
                                            text = if (isChinese) "收藏" else "Save",
                                            color = palette.textPrimary,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                    GlassPill(
                                        containerColor = palette.accentPrimary.copy(alpha = 0.2f),
                                        onClick = { onApplyHistory(item) }
                                    ) {
                                        Text(
                                            text = if (isChinese) "复用" else "Apply",
                                            color = palette.accentPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(if (isChinese) "重命名预设" else "Rename Preset") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePlace(target, newName)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accentPrimary)
                ) {
                    Text(if (isChinese) "确定" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(if (isChinese) "取消" else "Cancel")
                }
            }
        )
    }
}
