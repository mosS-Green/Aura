package com.aura.aod.ui

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.aod.data.AuraApp
import com.aura.aod.data.AuraPreferencesRepo
import com.aura.aod.data.SystemDiagnostics
import com.aura.aod.ui.screens.AppsScreen
import com.aura.aod.ui.screens.DesignScreen
import com.aura.aod.ui.screens.HomeScreen
import com.aura.aod.ui.screens.SetupScreen
import com.aura.aod.ui.screens.SystemScreen
import com.aura.aod.ui.theme.AuraColors
import com.aura.aod.ui.theme.AuraTheme
import kotlinx.coroutines.launch

private enum class AuraTab(val label: String, val icon: ImageVector) {
    Aura("Aura", Icons.Rounded.GraphicEq),
    Apps("Apps", Icons.Rounded.Apps),
    Design("Design", Icons.Rounded.Palette),
    System("System", Icons.Rounded.SettingsSuggest)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        val repo = AuraPreferencesRepo.get(this)

        setContent {
            val settings by repo.settings.collectAsStateWithLifecycle()
            val vectorStatus by AuraApp.vectorStatus.collectAsStateWithLifecycle()
            var diagnostics by remember { mutableStateOf(SystemDiagnostics.collect(this)) }

            AuraTheme(useDynamicColor = settings.useDynamicColor) {
                if (!settings.setupCompleted) {
                    SetupScreen(
                        vectorStatus = vectorStatus,
                        aodAvailable = diagnostics.aodConfigAvailable,
                        onContinue = {
                            repo.update { it.copy(setupCompleted = true) }
                        }
                    )
                } else {
                    AuraMainScaffold(
                        settings = settings,
                        vectorStatus = vectorStatus,
                        diagnostics = diagnostics,
                        onUpdateSettings = { transform -> repo.update(transform) },
                        onRefreshDiagnostics = { diagnostics = SystemDiagnostics.collect(this) }
                    )
                }
            }
        }
    }
}

@Composable
private fun AuraMainScaffold(
    settings: com.aura.aod.data.AuraUiSettings,
    vectorStatus: com.aura.aod.data.VectorStatus,
    diagnostics: com.aura.aod.data.DeviceDiagnostics,
    onUpdateSettings: ((com.aura.aod.data.AuraUiSettings) -> com.aura.aod.data.AuraUiSettings) -> Unit,
    onRefreshDiagnostics: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(AuraTab.Aura) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AuraColors.PureBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = AuraColors.SurfaceCard) {
                AuraTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                AuraTab.Aura -> HomeScreen(
                    settings = settings,
                    vectorStatus = vectorStatus,
                    diagnostics = diagnostics,
                    onUpdateSettings = onUpdateSettings
                )
                AuraTab.Apps -> AppsScreen(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
                AuraTab.Design -> DesignScreen(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings
                )
                AuraTab.System -> SystemScreen(
                    settings = settings,
                    vectorStatus = vectorStatus,
                    diagnostics = diagnostics,
                    onUpdateSettings = onUpdateSettings,
                    onRequestScope = {
                        SystemDiagnostics.requestSystemUiScope { _, message ->
                            showMessage(message)
                        }
                    },
                    onHotReload = {
                        SystemDiagnostics.triggerHotReload { message ->
                            showMessage(message)
                        }
                    },
                    onRefreshDiagnostics = onRefreshDiagnostics,
                    onShowMessage = showMessage
                )
            }
        }
    }
}
