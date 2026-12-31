package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppRoute
import com.example.firebase.configureAppCheck
import com.example.ui.NexoraWorkspaceScreen
import com.example.ui.StudioViewModel
import com.example.ui.home.AllToolsScreen
import com.example.ui.home.AssetLibraryScreen
import com.example.ui.home.CreateProjectScreen
import com.example.ui.home.NexoraHomeLibraryScreen
import com.example.ui.home.NexoraSplashScreen
import com.example.ui.home.TemplatesScreen
import com.example.ui.theme.NexoraTheme

class MainActivity : ComponentActivity() {
    private val studioViewModel: StudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Black.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Black.toArgb()),
        )
        setContent {
            NexoraTheme {
                val state by studioViewModel.uiState.collectAsStateWithLifecycle()
                when (state.appRoute) {
                    AppRoute.SPLASH -> NexoraSplashScreen(
                        isLibraryReady = state.isLoaded,
                        onFinish = studioViewModel::finishSplash,
                    )
                    AppRoute.HOME -> NexoraHomeLibraryScreen(
                        state = state,
                        onNewProjectClick = { studioViewModel.openCreateProjectScreen() },
                        onQuickCreate = { type, ws ->
                            studioViewModel.openCreateProjectScreen(presetType = type, workspaceOverride = ws)
                        },
                        onNavigateRoute = studioViewModel::navigateToRoute,
                        onOpenProject = studioViewModel::openProject,
                        onRenameProject = studioViewModel::renameProjectById,
                        onDuplicateProject = studioViewModel::duplicateProjectById,
                        onDeleteProject = studioViewModel::deleteProject,
                        onToggleAutosave = studioViewModel::toggleAutosave,
                        onProbeGpu = studioViewModel::probeGpuCapabilities,
                    )
                    AppRoute.CREATE_PROJECT -> CreateProjectScreen(
                        state = state,
                        initialType = state.createPresetType,
                        initialWorkspaceOverride = state.createWorkspaceOverride,
                        initialAspect = state.createPresetAspect,
                        initialResolution = state.createPresetResolution,
                        initialFps = state.createPresetFps,
                        onCreate = studioViewModel::createConfiguredProject,
                        onCancel = { studioViewModel.navigateToRoute(AppRoute.HOME) },
                    )
                    AppRoute.ASSET_LIBRARY -> AssetLibraryScreen(
                        projects = state.recentProjects,
                        onOpenProject = studioViewModel::openProject,
                        onCreateProject = { studioViewModel.openCreateProjectScreen() },
                        onBack = { studioViewModel.navigateToRoute(AppRoute.HOME) },
                    )
                    AppRoute.TEMPLATES -> TemplatesScreen(
                        onSelectTemplate = { tpl ->
                            studioViewModel.openCreateProjectScreen(
                                presetType = tpl.type,
                                presetAspect = tpl.ratio,
                                presetResolution = tpl.resolution,
                                presetFps = tpl.fps,
                            )
                        },
                        onBack = { studioViewModel.navigateToRoute(AppRoute.HOME) },
                    )
                    AppRoute.ALL_TOOLS -> AllToolsScreen(
                        onLaunchTool = { type, ws ->
                            studioViewModel.openCreateProjectScreen(presetType = type, workspaceOverride = ws)
                        },
                        onBack = { studioViewModel.navigateToRoute(AppRoute.HOME) },
                    )
                    AppRoute.EDITOR -> NexoraWorkspaceScreen(viewModel = studioViewModel)
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        studioViewModel.onHostPaused()
    }
}
