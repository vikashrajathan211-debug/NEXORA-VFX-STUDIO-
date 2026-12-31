package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.ViewTimeline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.CompactWorkspaceTab
import com.example.media.MediaManager
import com.example.ui.components.DesktopMenuAndToolbar
import com.example.ui.components.HorizontalSplitter
import com.example.ui.components.InspectorPanel
import com.example.ui.components.MediaBrowserPanel
import com.example.ui.components.StudioDialogsHost
import com.example.ui.components.StudioTextBadge
import com.example.ui.components.TimelinePanel
import com.example.ui.components.VerticalSplitter
import com.example.ui.components.VideoPreviewPanel
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun NexoraWorkspaceScreen(
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val c = StudioTheme.colors
    val density = LocalDensity.current.density
    androidx.activity.compose.BackHandler {
        viewModel.returnToLibrary()
    }

    // Android Storage Access Framework launchers (zero broad storage permissions)
    val mediaImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMediaUris(uris)
    }

    val importProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { viewModel.importProjectPackage(it) }
    }

    val exportProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let { viewModel.exportProjectPackage(it) }
    }

    val import3DLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { viewModel.importAndParse3DAsset(it) }
    }

    val exportPolyforgeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        uri?.let { viewModel.exportPolyforgeManifestToUri(it) }
    }

    val importPolyforgeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { viewModel.importPolyforgeManifestFromUri(it) }
    }

    val importCubeLutLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri?.let { viewModel.importCubeLutFromUri(it) }
    }

    val launchMediaImport = {
        mediaImportLauncher.launch(MediaManager.SAF_MIME_TYPES)
    }
    val launchExportProject = {
        val safeName = state.project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
        exportProjectLauncher.launch("$safeName.nxvfx")
    }
    val launch3DImport = {
        import3DLauncher.launch(arrayOf("*/*"))
    }
    val launchPolyforgeExport = {
        val safeName = state.project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "scene" }
        exportPolyforgeLauncher.launch("${safeName}.polyforge.json")
    }
    val launchPolyforgeImport = {
        importPolyforgeLauncher.launch(arrayOf("application/json", "*/*"))
    }
    val launchCubeLutImport = {
        importCubeLutLauncher.launch(arrayOf("*/*"))
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Top Desktop Menu Bar + Quick Toolbar
        DesktopMenuAndToolbar(
            state = state,
            onImportMedia = launchMediaImport,
            onImportProject = { importProjectLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
            onExportProject = launchExportProject,
            onSave = viewModel::saveCurrentProject,
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onSplit = viewModel::splitAtPlayhead,
            onCut = viewModel::cutSelectedClips,
            onPaste = viewModel::pasteClips,
            onDuplicate = viewModel::duplicateSelectedClips,
            onRippleDelete = { viewModel.deleteSelectedClips(ripple = true) },
            onDelete = { viewModel.deleteSelectedClips(ripple = false) },
            onSetTool = viewModel::setActiveTool,
            onToggleMedia = viewModel::toggleMediaPanel,
            onToggleInspector = viewModel::toggleInspectorPanel,
            onToggleTimeline = viewModel::toggleTimelinePanel,
            onToggleSnap = viewModel::toggleSnap,
            onToggleGuides = viewModel::toggleSafeGuides,
            onToggleAutosave = viewModel::toggleAutosave,
            onSetAspectRatio = viewModel::setAspectRatio,
            onAddEffect = viewModel::addEffect,
            onAddTrack = { viewModel.addTrack(it) },
            onOpenDialog = { viewModel.openDialog(it) },
            onSetViewerMode = viewModel::setViewerMode,
            onOpenVfxInspector = { viewModel.setInspectorTab(com.example.core.InspectorTab.VFX) },
            onSetWorkspaceMode = viewModel::setWorkspaceMode,
            onReturnHome = viewModel::returnToLibrary,
        )

        // Adaptive Workspace Body: Landscape 4-panel desktop vs Portrait tabbed workstation
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isLandscapeDesktop = maxWidth >= maxHeight || maxWidth >= 600.dp
            val totalMaxWidthValue = maxWidth.value
            val totalHeightPx = with(LocalDensity.current) { maxHeight.toPx() }.coerceAtLeast(1f)

            if (isLandscapeDesktop) {
                val showTimeline = state.workspacePrefs.showTimelinePanel
                val timelineFraction = if (showTimeline) state.workspacePrefs.timelineHeightFraction.coerceIn(0.24f, 0.64f) else 0f
                val upperFraction = (1f - timelineFraction).coerceIn(0.35f, 1f)

                Column(modifier = Modifier.fillMaxSize()) {
                    // Upper Row: Media | Monitor | Inspector
                    Row(modifier = Modifier.weight(upperFraction).fillMaxWidth()) {
                        if (state.workspacePrefs.showMediaPanel) {
                            val clampedMediaW = state.workspacePrefs.mediaPanelWidthDp
                                .coerceIn(136f, (totalMaxWidthValue * 0.34f).coerceAtLeast(150f))
                            MediaBrowserPanel(
                                state = state,
                                onImportClick = launchMediaImport,
                                onCancelImport = viewModel::cancelMediaImport,
                                onSearchChange = viewModel::setMediaSearch,
                                onFilterChange = viewModel::setMediaTypeFilter,
                                onSortChange = viewModel::setMediaSortMode,
                                onSelectAsset = viewModel::selectAsset,
                                onAddAssetToTimeline = { viewModel.addAssetToTimeline(it) },
                                onInspectAsset = { viewModel.openDialog(ActiveDialog.ASSET_INFO, it.id) },
                                onRemoveAsset = viewModel::removeAsset,
                                onCollapse = viewModel::toggleMediaPanel,
                                modifier = Modifier.width(clampedMediaW.dp),
                            )
                            VerticalSplitter(
                                onDragDp = viewModel::resizeMediaPanel,
                                density = density,
                            )
                        }

                        // Center Video Monitor
                        VideoPreviewPanel(
                            state = state,
                            exoPlayer = viewModel.exoPlayer,
                            onPlayPause = viewModel::togglePlayPause,
                            onStop = viewModel::stopPlayback,
                            onRestart = viewModel::restartPlayback,
                            onStepFrame = viewModel::stepFrames,
                            onSetSpeed = viewModel::setPlaybackSpeed,
                            onSetQuality = viewModel::setPreviewQuality,
                            onSetAspectRatio = viewModel::setAspectRatio,
                            onToggleGuides = viewModel::toggleSafeGuides,
                            onSetViewerMode = viewModel::setViewerMode,
                            onBeforeAfterSplitChange = viewModel::setBeforeAfterSplit,
                            onPickChromaAt = viewModel::pickChromaColorAt,
                            onMoveMaskPoint = viewModel::moveActiveMaskPoint,
                            onAddMaskPoint = viewModel::addPointToActiveMask,
                            onMoveTrackerAnchor = viewModel::setTrackingAnchor,
                            onSelectNode = viewModel::selectNode,
                            onAddNode = viewModel::addNode,
                            onDeleteNode = viewModel::deleteNode,
                            onMoveNode = viewModel::moveNode,
                            onToggleNodeBypass = viewModel::toggleNodeBypass,
                            onConnectNodeSockets = viewModel::connectNodeSockets,
                            onDisconnectNodeWire = viewModel::disconnectNodeWire,
                            onNodePanZoom = viewModel::setNodePanZoom,
                            onNodeUndo = viewModel::nodeUndo,
                            onNodeRedo = viewModel::nodeRedo,
                            onEvaluateNodeGraph = viewModel::evaluateNodeGraphPreview,
                            onMovePointTrack = viewModel::movePointTrack,
                            onMovePlanarCorner = viewModel::movePlanarCorner,
                            onMoveObjectCenter = viewModel::moveObjectTrackCenter,
                            onMoveParticleEmitter = viewModel::moveParticleEmitter,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )

                        if (state.workspacePrefs.showInspectorPanel) {
                            VerticalSplitter(
                                onDragDp = { delta -> viewModel.resizeInspectorPanel(-delta) },
                                density = density,
                            )
                            val clampedInspW = state.workspacePrefs.inspectorPanelWidthDp
                                .coerceIn(150f, (totalMaxWidthValue * 0.38f).coerceAtLeast(160f))
                            when (state.workspaceMode) {
                                com.example.core.WorkspaceMode.TRACKING -> com.example.ui.components.TrackingWorkspacePanel(
                                    state = state,
                                    onSubTabChange = viewModel::setTrackingSubTab,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    onDetectFeatures = viewModel::detectFrameFeatures,
                                    onAddPointTrack = viewModel::addPointTrack,
                                    onSelectPointTrack = viewModel::selectPointTrack,
                                    onDeletePointTrack = viewModel::deletePointTrack,
                                    onRunPointTracking = viewModel::runPointTracking,
                                    onApplyPointToMask = viewModel::applyPointTrackToMask,
                                    onExportPointsCsv = viewModel::exportPointTracksCsv,
                                    onAddPlanarTrack = viewModel::addPlanarTrack,
                                    onSelectPlanarTrack = viewModel::selectPlanarTrack,
                                    onDeletePlanarTrack = viewModel::deletePlanarTrack,
                                    onUpdatePlanarTrack = viewModel::updatePlanarTrack,
                                    onRunPlanarTracking = viewModel::runPlanarTracking,
                                    onExportPlanarJson = viewModel::exportPlanarJson,
                                    onUpdateCameraSettings = viewModel::updateCameraTrackSettings,
                                    onRunCameraSolve = viewModel::runCameraSolve,
                                    onExportCameraJson = viewModel::exportCameraSolveJson,
                                    onAddObjectTrack = viewModel::addObjectTrack,
                                    onSelectObjectTrack = viewModel::selectObjectTrack,
                                    onDeleteObjectTrack = viewModel::deleteObjectTrack,
                                    onUpdateObjectTrack = viewModel::updateObjectTrack,
                                    onRunObjectTracking = viewModel::runObjectTracking,
                                    onApplyObjectToMask = viewModel::applyObjectTrackToMask,
                                    onCancelAdvancedTracking = viewModel::cancelAdvancedTracking,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                com.example.core.WorkspaceMode.PARTICLES -> com.example.ui.components.ParticleWorkspacePanel(
                                    state = state,
                                    onAddParticleLayer = viewModel::addParticleLayer,
                                    onSelectParticleLayer = viewModel::selectParticleLayer,
                                    onDeleteParticleLayer = viewModel::deleteParticleLayer,
                                    onUpdateParticleLayer = viewModel::updateParticleLayer,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                com.example.core.WorkspaceMode.SIM -> com.example.ui.components.SimAndPhysicsPanel(
                                    state = state,
                                    onUpdateFluid = viewModel::updateFluidSim,
                                    onAddRigidBody = viewModel::addRigidBody,
                                    onSelectRigidBody = viewModel::selectRigidBody,
                                    onDeleteRigidBody = viewModel::deleteRigidBody,
                                    onUpdateRigidBody = viewModel::updateRigidBody,
                                    onUpdateDestruction = viewModel::updateDestruction,
                                    onUpdateEnvironment = viewModel::updateEnvironmentFx,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                com.example.core.WorkspaceMode.CGI_3D -> com.example.ui.components.Cgi3DPanel(
                                    state = state,
                                    onImport3DFile = launch3DImport,
                                    onExportPolyforgeManifest = launchPolyforgeExport,
                                    onImportPolyforgeManifest = launchPolyforgeImport,
                                    onUpdateCamera = viewModel::updateVirtualCamera,
                                    onSaveCameraKeyframe = viewModel::saveVirtualCameraKeyframe,
                                    onClearCameraKeyframes = viewModel::clearVirtualCameraKeyframes,
                                    onAddLight = viewModel::addSceneLight,
                                    onSelectLight = viewModel::selectSceneLight,
                                    onDeleteLight = viewModel::deleteSceneLight,
                                    onUpdateLight = viewModel::updateSceneLight,
                                    onSetPerformanceMode = viewModel::setPerformanceMode,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                com.example.core.WorkspaceMode.GRADE -> com.example.ui.components.ColorGradeLensPanel(
                                    state = state,
                                    onUpdateGrade = viewModel::updateColorGrading,
                                    onImportCubeLut = launchCubeLutImport,
                                    onClearLut = viewModel::clearCubeLut,
                                    onUpdateLensFx = viewModel::updateLensFx,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                com.example.core.WorkspaceMode.EXPORT -> com.example.ui.components.RenderQueueBackupPanel(
                                    state = state,
                                    onProbeGpu = viewModel::probeGpuCapabilities,
                                    onSetRenderBackend = viewModel::setRenderBackend,
                                    onEnqueueRenderJob = viewModel::enqueueRenderJob,
                                    onStartNextJob = viewModel::startNextQueuedRenderJob,
                                    onTogglePauseJob = viewModel::togglePauseExportJob,
                                    onCancelJob = viewModel::cancelRenderJob,
                                    onCreateBackup = viewModel::createBackupNow,
                                    onRestoreBackup = viewModel::restoreBackup,
                                    onRunAssetAudit = viewModel::runAssetHealthAudit,
                                    onExportArchiveZip = viewModel::exportArchiveZip,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                                else -> InspectorPanel(
                                    state = state,
                                    onTabChange = viewModel::setInspectorTab,
                                    onUpdateTransform = viewModel::updateClipTransform,
                                    onUpdateClipAudio = viewModel::updateClipAudio,
                                    onUpdateClipDuration = viewModel::setClipDuration,
                                    onUpdateClipText = viewModel::updateClipText,
                                    onSelectLayer = viewModel::selectLayer,
                                    onToggleLayerVisible = viewModel::toggleLayerVisible,
                                    onToggleLayerLock = viewModel::toggleLayerLock,
                                    onMoveLayerOrder = viewModel::moveLayerOrder,
                                    onDuplicateLayer = viewModel::duplicateLayer,
                                    onDeleteLayer = viewModel::deleteLayer,
                                    onGroupLayer = viewModel::groupSelectedOrCurrentLayer,
                                    onOpenDialog = { viewModel.openDialog(it) },
                                    onUpdateEffect = viewModel::updateEffect,
                                    onRemoveEffect = viewModel::removeEffect,
                                    onQuickAddEffect = viewModel::addEffect,
                                    onCollapse = viewModel::toggleInspectorPanel,
                                    onSetAlphaMode = viewModel::setClipAlphaMode,
                                    onSetBlendStrength = viewModel::setClipBlendStrength,
                                    onUpdateChromaKey = viewModel::updateChromaKey,
                                    onToggleEyedropper = viewModel::toggleEyedropper,
                                    onAddMask = viewModel::addMask,
                                    onSelectMask = viewModel::selectMask,
                                    onDeleteMask = viewModel::deleteMask,
                                    onUpdateMask = viewModel::updateMask,
                                    onSaveMaskKeyframe = viewModel::saveMaskKeyframe,
                                    onDeleteMaskKeyframe = viewModel::deleteMaskKeyframe,
                                    onJumpToTime = viewModel::seekTo,
                                    onUpdateSegmentation = viewModel::updateSegmentationSettings,
                                    onRunSegmentation = viewModel::runAiSegmentation,
                                    onCancelSegmentation = viewModel::cancelAiSegmentation,
                                    onUpdateTracking = viewModel::updateTrackingSettings,
                                    onRunTracking = viewModel::runMotionTracking,
                                    onCancelTracking = viewModel::cancelMotionTracking,
                                    onApplyTrackingToMask = viewModel::applyTrackingToMask,
                                    onClearTracking = viewModel::clearTrackingKeyframes,
                                    onUpdateNodeParam = viewModel::updateNodeParam,
                                    onUpdateNodeStringParam = viewModel::updateNodeStringParam,
                                    modifier = Modifier.width(clampedInspW.dp),
                                )
                            }
                        }
                    }

                    // Bottom Timeline Panel with draggable splitter
                    if (showTimeline) {
                        HorizontalSplitter(
                            onDragPx = { dragPx ->
                                viewModel.resizeTimelineFraction(-dragPx / totalHeightPx)
                            }
                        )
                        TimelinePanel(
                            state = state,
                            onSeekTo = viewModel::seekTo,
                            onSetTool = viewModel::setActiveTool,
                            onSplitAtPlayhead = viewModel::splitAtPlayhead,
                            onSplitClipAt = viewModel::splitClipAt,
                            onCut = viewModel::cutSelectedClips,
                            onPaste = viewModel::pasteClips,
                            onDuplicate = viewModel::duplicateSelectedClips,
                            onDelete = viewModel::deleteSelectedClips,
                            onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                            onToggleSnap = viewModel::toggleSnap,
                            onSnapPlayheadToEdge = viewModel::snapPlayheadToEdge,
                            onSetZoom = viewModel::setTimelineZoom,
                            onSelectClip = viewModel::selectClip,
                            onMoveClip = viewModel::moveClip,
                            onTrimStart = viewModel::trimClipStart,
                            onTrimEnd = viewModel::trimClipEnd,
                            onCommitUndo = viewModel::commitUndoSnapshot,
                            onToggleTrackMute = viewModel::toggleTrackMute,
                            onToggleTrackSolo = viewModel::toggleTrackSolo,
                            onToggleTrackLock = viewModel::toggleTrackLock,
                            onToggleTrackVisible = viewModel::toggleTrackVisible,
                            onRenameTrack = viewModel::renameTrack,
                            onDeleteTrack = viewModel::deleteTrack,
                            onOpenAddTrack = { viewModel.openDialog(ActiveDialog.ADD_TRACK) },
                            onCollapse = viewModel::toggleTimelinePanel,
                            modifier = Modifier.weight(timelineFraction).fillMaxWidth(),
                        )
                    }
                }
            } else {
                // Portrait Adaptation: Persistent top Preview + bottom tabbed Media/Timeline/Inspector so both orientations work smoothly
                Column(modifier = Modifier.fillMaxSize()) {
                    VideoPreviewPanel(
                        state = state,
                        exoPlayer = viewModel.exoPlayer,
                        onPlayPause = viewModel::togglePlayPause,
                        onStop = viewModel::stopPlayback,
                        onRestart = viewModel::restartPlayback,
                        onStepFrame = viewModel::stepFrames,
                        onSetSpeed = viewModel::setPlaybackSpeed,
                        onSetQuality = viewModel::setPreviewQuality,
                        onSetAspectRatio = viewModel::setAspectRatio,
                        onToggleGuides = viewModel::toggleSafeGuides,
                        onSetViewerMode = viewModel::setViewerMode,
                        onBeforeAfterSplitChange = viewModel::setBeforeAfterSplit,
                        onPickChromaAt = viewModel::pickChromaColorAt,
                        onMoveMaskPoint = viewModel::moveActiveMaskPoint,
                        onAddMaskPoint = viewModel::addPointToActiveMask,
                        onMoveTrackerAnchor = viewModel::setTrackingAnchor,
                        onSelectNode = viewModel::selectNode,
                        onAddNode = viewModel::addNode,
                        onDeleteNode = viewModel::deleteNode,
                        onMoveNode = viewModel::moveNode,
                        onToggleNodeBypass = viewModel::toggleNodeBypass,
                        onConnectNodeSockets = viewModel::connectNodeSockets,
                        onDisconnectNodeWire = viewModel::disconnectNodeWire,
                        onNodePanZoom = viewModel::setNodePanZoom,
                        onNodeUndo = viewModel::nodeUndo,
                        onNodeRedo = viewModel::nodeRedo,
                        onEvaluateNodeGraph = viewModel::evaluateNodeGraphPreview,
                        onMovePointTrack = viewModel::movePointTrack,
                        onMovePlanarCorner = viewModel::movePlanarCorner,
                        onMoveObjectCenter = viewModel::moveObjectTrackCenter,
                        onMoveParticleEmitter = viewModel::moveParticleEmitter,
                        modifier = Modifier.weight(0.42f).fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .background(c.elevated)
                            .border(0.5.dp, c.border)
                            .padding(horizontal = 4.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            CompactWorkspaceTab.TIMELINE to Icons.Default.ViewTimeline,
                            CompactWorkspaceTab.MEDIA to Icons.Default.FolderOpen,
                            CompactWorkspaceTab.INSPECTOR to Icons.Default.Layers,
                        ).forEach { (tab, icon) ->
                            val active = state.compactTab == tab
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (active) c.playheadDim else c.control)
                                    .border(0.75.dp, if (active) c.playhead else c.border, RoundedCornerShape(2.dp))
                                    .clickable { viewModel.setCompactTab(tab) },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(icon, null, tint = if (active) c.playhead else c.textSecondary, modifier = Modifier.width(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(tab.label, color = if (active) c.playhead else c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    Box(modifier = Modifier.weight(0.58f).fillMaxWidth()) {
                        when (state.compactTab) {
                            CompactWorkspaceTab.MEDIA -> MediaBrowserPanel(
                                state = state,
                                onImportClick = launchMediaImport,
                                onCancelImport = viewModel::cancelMediaImport,
                                onSearchChange = viewModel::setMediaSearch,
                                onFilterChange = viewModel::setMediaTypeFilter,
                                onSortChange = viewModel::setMediaSortMode,
                                onSelectAsset = viewModel::selectAsset,
                                onAddAssetToTimeline = { viewModel.addAssetToTimeline(it) },
                                onInspectAsset = { viewModel.openDialog(ActiveDialog.ASSET_INFO, it.id) },
                                onRemoveAsset = viewModel::removeAsset,
                                onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                modifier = Modifier.fillMaxSize(),
                            )
                            CompactWorkspaceTab.INSPECTOR -> when (state.workspaceMode) {
                                com.example.core.WorkspaceMode.TRACKING -> com.example.ui.components.TrackingWorkspacePanel(
                                    state = state,
                                    onSubTabChange = viewModel::setTrackingSubTab,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    onDetectFeatures = viewModel::detectFrameFeatures,
                                    onAddPointTrack = viewModel::addPointTrack,
                                    onSelectPointTrack = viewModel::selectPointTrack,
                                    onDeletePointTrack = viewModel::deletePointTrack,
                                    onRunPointTracking = viewModel::runPointTracking,
                                    onApplyPointToMask = viewModel::applyPointTrackToMask,
                                    onExportPointsCsv = viewModel::exportPointTracksCsv,
                                    onAddPlanarTrack = viewModel::addPlanarTrack,
                                    onSelectPlanarTrack = viewModel::selectPlanarTrack,
                                    onDeletePlanarTrack = viewModel::deletePlanarTrack,
                                    onUpdatePlanarTrack = viewModel::updatePlanarTrack,
                                    onRunPlanarTracking = viewModel::runPlanarTracking,
                                    onExportPlanarJson = viewModel::exportPlanarJson,
                                    onUpdateCameraSettings = viewModel::updateCameraTrackSettings,
                                    onRunCameraSolve = viewModel::runCameraSolve,
                                    onExportCameraJson = viewModel::exportCameraSolveJson,
                                    onAddObjectTrack = viewModel::addObjectTrack,
                                    onSelectObjectTrack = viewModel::selectObjectTrack,
                                    onDeleteObjectTrack = viewModel::deleteObjectTrack,
                                    onUpdateObjectTrack = viewModel::updateObjectTrack,
                                    onRunObjectTracking = viewModel::runObjectTracking,
                                    onApplyObjectToMask = viewModel::applyObjectTrackToMask,
                                    onCancelAdvancedTracking = viewModel::cancelAdvancedTracking,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                com.example.core.WorkspaceMode.PARTICLES -> com.example.ui.components.ParticleWorkspacePanel(
                                    state = state,
                                    onAddParticleLayer = viewModel::addParticleLayer,
                                    onSelectParticleLayer = viewModel::selectParticleLayer,
                                    onDeleteParticleLayer = viewModel::deleteParticleLayer,
                                    onUpdateParticleLayer = viewModel::updateParticleLayer,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                com.example.core.WorkspaceMode.SIM -> com.example.ui.components.SimAndPhysicsPanel(
                                    state = state,
                                    onUpdateFluid = viewModel::updateFluidSim,
                                    onAddRigidBody = viewModel::addRigidBody,
                                    onSelectRigidBody = viewModel::selectRigidBody,
                                    onDeleteRigidBody = viewModel::deleteRigidBody,
                                    onUpdateRigidBody = viewModel::updateRigidBody,
                                    onUpdateDestruction = viewModel::updateDestruction,
                                    onUpdateEnvironment = viewModel::updateEnvironmentFx,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                com.example.core.WorkspaceMode.CGI_3D -> com.example.ui.components.Cgi3DPanel(
                                    state = state,
                                    onImport3DFile = launch3DImport,
                                    onExportPolyforgeManifest = launchPolyforgeExport,
                                    onImportPolyforgeManifest = launchPolyforgeImport,
                                    onUpdateCamera = viewModel::updateVirtualCamera,
                                    onSaveCameraKeyframe = viewModel::saveVirtualCameraKeyframe,
                                    onClearCameraKeyframes = viewModel::clearVirtualCameraKeyframes,
                                    onAddLight = viewModel::addSceneLight,
                                    onSelectLight = viewModel::selectSceneLight,
                                    onDeleteLight = viewModel::deleteSceneLight,
                                    onUpdateLight = viewModel::updateSceneLight,
                                    onSetPerformanceMode = viewModel::setPerformanceMode,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                com.example.core.WorkspaceMode.GRADE -> com.example.ui.components.ColorGradeLensPanel(
                                    state = state,
                                    onUpdateGrade = viewModel::updateColorGrading,
                                    onImportCubeLut = launchCubeLutImport,
                                    onClearLut = viewModel::clearCubeLut,
                                    onUpdateLensFx = viewModel::updateLensFx,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                com.example.core.WorkspaceMode.EXPORT -> com.example.ui.components.RenderQueueBackupPanel(
                                    state = state,
                                    onProbeGpu = viewModel::probeGpuCapabilities,
                                    onSetRenderBackend = viewModel::setRenderBackend,
                                    onEnqueueRenderJob = viewModel::enqueueRenderJob,
                                    onStartNextJob = viewModel::startNextQueuedRenderJob,
                                    onTogglePauseJob = viewModel::togglePauseExportJob,
                                    onCancelJob = viewModel::cancelRenderJob,
                                    onCreateBackup = viewModel::createBackupNow,
                                    onRestoreBackup = viewModel::restoreBackup,
                                    onRunAssetAudit = viewModel::runAssetHealthAudit,
                                    onExportArchiveZip = viewModel::exportArchiveZip,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                                else -> InspectorPanel(
                                    state = state,
                                    onTabChange = viewModel::setInspectorTab,
                                    onUpdateTransform = viewModel::updateClipTransform,
                                    onUpdateClipAudio = viewModel::updateClipAudio,
                                    onUpdateClipDuration = viewModel::setClipDuration,
                                    onUpdateClipText = viewModel::updateClipText,
                                    onSelectLayer = viewModel::selectLayer,
                                    onToggleLayerVisible = viewModel::toggleLayerVisible,
                                    onToggleLayerLock = viewModel::toggleLayerLock,
                                    onMoveLayerOrder = viewModel::moveLayerOrder,
                                    onDuplicateLayer = viewModel::duplicateLayer,
                                    onDeleteLayer = viewModel::deleteLayer,
                                    onGroupLayer = viewModel::groupSelectedOrCurrentLayer,
                                    onOpenDialog = { viewModel.openDialog(it) },
                                    onUpdateEffect = viewModel::updateEffect,
                                    onRemoveEffect = viewModel::removeEffect,
                                    onQuickAddEffect = viewModel::addEffect,
                                    onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.TIMELINE) },
                                    onSetAlphaMode = viewModel::setClipAlphaMode,
                                    onSetBlendStrength = viewModel::setClipBlendStrength,
                                    onUpdateChromaKey = viewModel::updateChromaKey,
                                    onToggleEyedropper = viewModel::toggleEyedropper,
                                    onAddMask = viewModel::addMask,
                                    onSelectMask = viewModel::selectMask,
                                    onDeleteMask = viewModel::deleteMask,
                                    onUpdateMask = viewModel::updateMask,
                                    onSaveMaskKeyframe = viewModel::saveMaskKeyframe,
                                    onDeleteMaskKeyframe = viewModel::deleteMaskKeyframe,
                                    onJumpToTime = viewModel::seekTo,
                                    onUpdateSegmentation = viewModel::updateSegmentationSettings,
                                    onRunSegmentation = viewModel::runAiSegmentation,
                                    onCancelSegmentation = viewModel::cancelAiSegmentation,
                                    onUpdateTracking = viewModel::updateTrackingSettings,
                                    onRunTracking = viewModel::runMotionTracking,
                                    onCancelTracking = viewModel::cancelMotionTracking,
                                    onApplyTrackingToMask = viewModel::applyTrackingToMask,
                                    onClearTracking = viewModel::clearTrackingKeyframes,
                                    onUpdateNodeParam = viewModel::updateNodeParam,
                                    onUpdateNodeStringParam = viewModel::updateNodeStringParam,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            else -> TimelinePanel(
                                state = state,
                                onSeekTo = viewModel::seekTo,
                                onSetTool = viewModel::setActiveTool,
                                onSplitAtPlayhead = viewModel::splitAtPlayhead,
                                onSplitClipAt = viewModel::splitClipAt,
                                onCut = viewModel::cutSelectedClips,
                                onPaste = viewModel::pasteClips,
                                onDuplicate = viewModel::duplicateSelectedClips,
                                onDelete = viewModel::deleteSelectedClips,
                                onToggleMultiSelect = viewModel::toggleMultiSelectMode,
                                onToggleSnap = viewModel::toggleSnap,
                                onSnapPlayheadToEdge = viewModel::snapPlayheadToEdge,
                                onSetZoom = viewModel::setTimelineZoom,
                                onSelectClip = viewModel::selectClip,
                                onMoveClip = viewModel::moveClip,
                                onTrimStart = viewModel::trimClipStart,
                                onTrimEnd = viewModel::trimClipEnd,
                                onCommitUndo = viewModel::commitUndoSnapshot,
                                onToggleTrackMute = viewModel::toggleTrackMute,
                                onToggleTrackSolo = viewModel::toggleTrackSolo,
                                onToggleTrackLock = viewModel::toggleTrackLock,
                                onToggleTrackVisible = viewModel::toggleTrackVisible,
                                onRenameTrack = viewModel::renameTrack,
                                onDeleteTrack = viewModel::deleteTrack,
                                onOpenAddTrack = { viewModel.openDialog(ActiveDialog.ADD_TRACK) },
                                onCollapse = { viewModel.setCompactTab(CompactWorkspaceTab.MEDIA) },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        // Bottom Retro Status Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .background(c.panel)
                .border(0.5.dp, c.border)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = state.statusBanner ?: "${state.project.name} • ${state.project.clips.size} clips • ${state.project.layers.size} layers",
                    color = if (state.statusBanner != null) c.playhead else c.textSecondary,
                    style = MonoTextStyles.micro,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioTextBadge(
                    text = if (state.isDirty) "MODIFIED" else state.lastSavedLabel.uppercase(),
                    color = if (state.isDirty) c.audio else c.live,
                )
                Text(
                    text = "GPU",
                    color = c.live,
                    style = MonoTextStyles.micro,
                )
                Text(
                    text = "RAM ${state.memoryTelemetry.usedHeapMb}/${state.memoryTelemetry.maxHeapMb}MB",
                    color = c.textMuted,
                    style = MonoTextStyles.micro,
                    modifier = Modifier.clickable { viewModel.openDialog(ActiveDialog.DIAGNOSTICS) },
                )
                Text(
                    text = state.project.settings.aspectRatio.label,
                    color = c.textSecondary,
                    style = MonoTextStyles.micro,
                )
            }
        }
    }

    StudioDialogsHost(
        state = state,
        onDismiss = viewModel::closeDialog,
        onCreateProject = viewModel::createNewProject,
        onOpenProject = viewModel::openProject,
        onSaveAs = viewModel::saveProjectAs,
        onRenameProject = viewModel::renameCurrentProject,
        onDeleteProject = viewModel::deleteProject,
        onUpdateSettings = viewModel::updateProjectSettings,
        onApplyLayout = viewModel::applyLayoutPreset,
        onSaveCustomLayout = viewModel::saveCurrentAsCustomLayout,
        onDeleteCustomLayout = viewModel::deleteCustomLayout,
        onAddLayer = viewModel::addLayer,
        onAddTrack = viewModel::addTrack,
        onAddEffect = viewModel::addEffect,
        onRenderFramePng = viewModel::renderCurrentFramePng,
        onExportPackage = launchExportProject,
        onRestoreRecovery = viewModel::restoreRecovery,
        onDiscardRecovery = viewModel::discardRecovery,
        onClearLogs = viewModel::clearLogs,
    )
}
