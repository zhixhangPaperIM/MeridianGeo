package io.meridian.geotz

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.meridian.geotz.core.astro.SolarAtmosphere
import io.meridian.geotz.core.model.ThemeMode
import io.meridian.geotz.ui.MeridianViewModel
import io.meridian.geotz.ui.screens.HomeScreen
import io.meridian.geotz.ui.screens.SettingsScreen
import io.meridian.geotz.ui.screens.VaultScreen
import io.meridian.geotz.ui.theme.AtmosphericBackdrop
import io.meridian.geotz.ui.theme.FloatingGlassDock
import io.meridian.geotz.ui.theme.LocalAtmospherePalette
import io.meridian.geotz.ui.theme.MeridianTheme
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: MeridianViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            MeridianRoot(
                viewModel = viewModel,
                onApplySystemBarContrast = { isNightSky ->
                    val controller = WindowInsetsControllerCompat(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !isNightSky
                    controller.isAppearanceLightNavigationBars = !isNightSky
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDiagnostics()
    }
}

@Composable
private fun MeridianRoot(
    viewModel: MeridianViewModel,
    onApplySystemBarContrast: (Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val preferDark = when (state.settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val targetPalette = SolarAtmosphere.paletteFor(
        phase = state.solarState.phase,
        preferDarkTheme = preferDark,
        dynamicAtmosphere = state.settings.dynamicAtmosphere
    )

    LaunchedEffect(targetPalette.isNightSky) {
        onApplySystemBarContrast(targetPalette.isNightSky)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshDiagnostics()
    }

    val requestMissingPermissions = remember {
        {
            val perms = buildList {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            if (perms.isNotEmpty()) {
                permLauncher.launch(perms.toTypedArray())
            } else {
                viewModel.openAppDetailsSettings()
            }
        }
    }

    val isChinese = Locale.getDefault().language == "zh"

    MeridianTheme(palette = targetPalette) {
        val animatedPalette = LocalAtmospherePalette.current
        var selectedTab by rememberSaveable { mutableIntStateOf(0) }

        Box(modifier = Modifier.fillMaxSize()) {
            AtmosphericBackdrop(palette = animatedPalette)

            Crossfade(
                targetState = selectedTab,
                animationSpec = tween(260),
                label = "mainTabCrossfade"
            ) { tab ->
                when (tab) {
                    0 -> HomeScreen(
                        state = state,
                        tileCache = viewModel.tileCache,
                        isChinese = isChinese,
                        onSyncFromIp = viewModel::syncFromIp,
                        onProbeIpOnly = { viewModel.probeIpOnly(silent = false) },
                        onApplyFineTuned = viewModel::applyFineTunedCoordinates,
                        onSavePlace = viewModel::savePlace,
                        onRestore = viewModel::stopAndRestore,
                        onToggleDrift = {
                            viewModel.updateSettings { it.copy(driftEnabled = !it.driftEnabled) }
                        },
                        onToggleAutoMonitor = {
                            viewModel.updateSettings { it.copy(autoMonitorNetwork = !it.autoMonitorNetwork) }
                        },
                        onOpenSettings = { selectedTab = 2 },
                        onGrantMockLocation = viewModel::grantMockLocationNow,
                        onOpenDateTimeSettings = viewModel::openDateTimeSettings,
                        onCopyTimezone = { tz -> viewModel.copyText("Timezone", tz) }
                    )

                    1 -> VaultScreen(
                        state = state,
                        isChinese = isChinese,
                        onApplyPlace = viewModel::applyPlace,
                        onSavePlace = viewModel::savePlace,
                        onRenamePlace = viewModel::renamePlace,
                        onDeletePlace = viewModel::deletePlace,
                        onApplyHistory = viewModel::applyHistoryItem,
                        onClearHistory = viewModel::clearHistory
                    )

                    else -> SettingsScreen(
                        state = state,
                        isChinese = isChinese,
                        onUpdateSettings = viewModel::updateSettings,
                        onRefreshDiagnostics = viewModel::refreshDiagnostics,
                        onRequestShizuku = viewModel::requestShizukuPermission,
                        onOpenShizukuApp = viewModel::openShizukuApp,
                        onGrantMockLocation = viewModel::grantMockLocationNow,
                        onRequestRuntimePermissions = requestMissingPermissions,
                        onOpenDateTimeSettings = viewModel::openDateTimeSettings,
                        onRunBenchmarks = viewModel::runBenchmarks,
                        onNotify = viewModel::notifyMessage
                    )
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 86.dp, start = 16.dp, end = 16.dp)
            )

            FloatingGlassDock(
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
                labels = if (isChinese) {
                    Triple("时境", "足迹", "控制台")
                } else {
                    Triple("Sync", "Vault", "Console")
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
