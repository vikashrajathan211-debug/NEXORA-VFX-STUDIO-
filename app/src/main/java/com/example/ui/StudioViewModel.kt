package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.ExoPlayer
import com.example.NexoraApplication
import com.example.core.AspectRatioPreset
import com.example.core.AudioMixSettings
import com.example.core.ClipModel
import com.example.core.CompactWorkspaceTab
import com.example.core.EditorTool
import com.example.core.EffectType
import com.example.core.ImportProgressState
import com.example.core.InspectorTab
import com.example.core.LayerKind
import com.example.core.MediaAsset
import com.example.core.MediaSortMode
import com.example.core.MediaType
import com.example.core.MemoryTelemetry
import com.example.core.NexoraLogger
import com.example.core.NexoraMemoryManager
import com.example.core.PreviewQuality
import com.example.core.ProjectModel
import com.example.core.ProjectSettings
import com.example.core.ProjectSummary
import com.example.core.RenderProgressState
import com.example.core.TimecodeUtil
import com.example.core.TrackType
import com.example.core.TransformState
import com.example.core.WorkspaceLayoutPreset
import com.example.data.WorkspaceUiPrefs
import com.example.engine.AudioEngine
import com.example.engine.AudioMixCalculator
import com.example.engine.LayerEngine
import com.example.engine.RenderPreflightReport
import com.example.engine.TimelineEngine
import com.example.engine.UndoRedoStack
import com.example.engine.VideoEngine
import android.graphics.Bitmap
import com.example.core.AlphaMode
import com.example.core.ChromaKeySettings
import com.example.core.MaskKeyframe
import com.example.core.MaskModel
import com.example.core.MaskPoint
import com.example.core.MaskShapeType
import com.example.core.NodeGraph
import com.example.core.NodeModel
import com.example.core.NodeType
import com.example.core.SegmentationProgressState
import com.example.core.SegmentationSettings
import com.example.core.TrackDirection
import com.example.core.TrackingProgressState
import com.example.core.TrackingSettings
import com.example.core.ViewerMode
import com.example.core.AdvancedTrackProgress
import com.example.core.CameraTrackSettings
import com.example.core.DetectedFeature
import com.example.core.ObjectTrackKeyframe
import com.example.core.ObjectTrackModel
import com.example.core.ParticleLayerModel
import com.example.core.ParticleSystemKind
import com.example.core.PlanarCornerKeyframe
import com.example.core.PlanarTrackModel
import com.example.core.Point2D
import com.example.core.PointTrackModel
import com.example.core.PointTrackSample
import com.example.core.TrackingSubTab
import com.example.core.WorkspaceMode
import com.example.engine.AdvancedTrackingEngine
import com.example.engine.MotionTrackerEngine
import com.example.engine.NodeGraphEngine
import com.example.engine.PixelCompositorEngine
import com.example.engine.SegmentationEngine
import com.example.core.AssetHealthIssue
import com.example.core.BackupRecord
import com.example.core.ColorGradingSettings
import com.example.core.DestructionSimModel
import com.example.core.EnvironmentFxModel
import com.example.core.ExportCodec
import com.example.core.ExportResolution
import com.example.core.FluidSimModel
import com.example.core.GpuCapabilityReport
import com.example.core.JobPriority
import com.example.core.LensFxSettings
import com.example.core.LightType
import com.example.core.PerformanceMode
import com.example.core.PolyforgeExchangeManifest
import com.example.core.RenderBackend
import com.example.core.RenderJobModel
import com.example.core.RenderJobStatus
import com.example.core.RigidBodyModel
import com.example.core.RigidShapeType
import com.example.core.SceneLightModel
import com.example.core.VirtualCameraKeyframe
import com.example.core.VirtualCameraModel
import com.example.core.AppRoute
import com.example.core.ProjectType
import com.example.core.ResolutionPreset
import com.example.engine.Mesh3DAndPolyforgeEngine
import com.example.engine.VideoExportAndBackupEngine
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ActiveDialog {
    NONE,
    PROJECT_MANAGER,
    PROJECT_SETTINGS,
    NEW_PROJECT,
    SAVE_AS,
    RENAME_PROJECT,
    WORKSPACE_LAYOUTS,
    ADD_LAYER,
    ADD_TRACK,
    ADD_EFFECT,
    RENDER_EXPORT,
    DIAGNOSTICS,
    SHORTCUTS_HELP,
    ASSET_INFO,
    RECOVERY_PROMPT,
}

data class StudioUiState(
    val isLoaded: Boolean = false,
    val project: ProjectModel = ProjectModel(),
    val recentProjects: List<ProjectSummary> = emptyList(),
    val savedLayouts: List<WorkspaceLayoutPreset> = WorkspaceLayoutPreset.BUILT_INS,
    val workspacePrefs: WorkspaceUiPrefs = WorkspaceUiPrefs(),
    val isDirty: Boolean = false,
    val lastSavedLabel: String = "Ready",
    val recoveryCandidate: ProjectModel? = null,

    // Playback
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1f,
    val audioPeakLevel: Float = 0f,

    // Editing state
    val activeTool: EditorTool = EditorTool.SELECT,
    val selectedClipIds: Set<String> = emptySet(),
    val selectedLayerId: String? = null,
    val selectedAssetId: String? = null,
    val multiSelectMode: Boolean = false,
    val timelineZoomPxPerSec: Float = 84f,
    val clipboardClips: List<ClipModel> = emptyList(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val snapTargetIndicatorMs: Long? = null,

    // Browser filters
    val mediaSearchQuery: String = "",
    val mediaTypeFilter: MediaType? = null,
    val mediaSortMode: MediaSortMode = MediaSortMode.DATE,

    // UI panels / dialogs
    val inspectorTab: InspectorTab = InspectorTab.PROPERTIES,
    val compactTab: CompactWorkspaceTab = CompactWorkspaceTab.MONITOR,
    val activeDialog: ActiveDialog = ActiveDialog.NONE,
    val dialogAssetId: String? = null,

    // Progress & Feedback
    val importProgress: ImportProgressState = ImportProgressState(),
    val renderProgress: RenderProgressState = RenderProgressState(),
    val renderPreflight: RenderPreflightReport? = null,
    val statusBanner: String? = null,
    val memoryTelemetry: MemoryTelemetry = MemoryTelemetry(32, 256, 0),

    // Stages 11–20 VFX state
    val viewerMode: ViewerMode = ViewerMode.COMPOSITE,
    val beforeAfterSplit: Float = 0.5f,
    val eyedropperActive: Boolean = false,
    val selectedNodeId: String? = null,
    val canNodeUndo: Boolean = false,
    val canNodeRedo: Boolean = false,
    val selectedMaskId: String? = null,
    val compositePreviewBitmap: Bitmap? = null,
    val rawBeforeBitmap: Bitmap? = null,
    val segmentationProgress: SegmentationProgressState = SegmentationProgressState(),
    val trackingProgress: TrackingProgressState = TrackingProgressState(),
    // Stages 21–30 Tracking & Particle FX Studio state
    val workspaceMode: WorkspaceMode = WorkspaceMode.EDIT,
    val trackingSubTab: TrackingSubTab = TrackingSubTab.POINT,
    val detectedFeatures: List<DetectedFeature> = emptyList(),
    val selectedPointTrackId: String? = null,
    val selectedPlanarTrackId: String? = null,
    val selectedObjectTrackId: String? = null,
    val selectedParticleLayerId: String? = null,
    val advancedTrackProgress: AdvancedTrackProgress = AdvancedTrackProgress(),
    // Steps 31–50 Sim, 3D CGI, Color/Lens, Render Queue & Backup state
    val selectedRigidBodyId: String? = null,
    val selectedLightId: String? = null,
    val gpuCapabilities: GpuCapabilityReport = GpuCapabilityReport(),
    val renderQueue: List<RenderJobModel> = emptyList(),
    val exportPaused: Boolean = false,
    val backups: List<BackupRecord> = emptyList(),
    val assetHealthIssues: List<AssetHealthIssue> = emptyList(),
    // Launch, Home Library & Create New Project navigation state
    val appRoute: AppRoute = AppRoute.SPLASH,
    val createPresetType: ProjectType = ProjectType.VIDEO_EDIT,
    val createWorkspaceOverride: WorkspaceMode? = null,
    val createPresetAspect: AspectRatioPreset? = null,
    val createPresetResolution: ResolutionPreset? = null,
    val createPresetFps: Int? = null,
    val isCreatingProject: Boolean = false,
    val isOpeningProject: Boolean = false,
    val hasActiveProject: Boolean = false,
) {
    val primarySelectedClip: ClipModel?
        get() = selectedClipIds.firstOrNull()?.let { id -> project.clips.firstOrNull { it.id == id } }

    val selectedLayer
        get() = selectedLayerId?.let { id -> project.layers.firstOrNull { it.id == id } }
            ?: primarySelectedClip?.let { c -> project.layers.firstOrNull { it.linkedClipId == c.id } }

    val selectedNode: NodeModel?
        get() = selectedNodeId?.let { id -> project.nodeGraph.nodes.firstOrNull { it.id == id } }

    val activeMask: MaskModel?
        get() {
            val clip = primarySelectedClip ?: return null
            return selectedMaskId?.let { id -> clip.masks.firstOrNull { it.id == id } } ?: clip.masks.firstOrNull()
        }

    val filteredAssets: List<MediaAsset>
        get() {
            val q = mediaSearchQuery.trim().lowercase()
            val filtered = project.assets.filter { asset ->
                val matchesType = mediaTypeFilter == null || asset.mediaType == mediaTypeFilter
                val matchesQuery = q.isEmpty() || asset.name.lowercase().contains(q) || asset.extension.lowercase().contains(q)
                matchesType && matchesQuery
            }
            return when (mediaSortMode) {
                MediaSortMode.NAME -> filtered.sortedBy { it.name.lowercase() }
                MediaSortMode.DATE -> filtered.sortedByDescending { it.dateAddedMs }
                MediaSortMode.TYPE -> filtered.sortedBy { it.mediaType.name }
                MediaSortMode.DURATION -> filtered.sortedByDescending { it.durationMs }
                MediaSortMode.SIZE -> filtered.sortedByDescending { it.fileSizeBytes }
            }
        }
}

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as NexoraApplication
    private val projectRepo = app.container.projectRepository
    private val workspacePrefsRepo = app.container.workspacePreferences
    private val mediaManager = app.container.mediaManager
    private val renderEngine = app.container.renderEngine

    private val undoStack = UndoRedoStack(maxHistory = 50)
    private val nodeUndoStack = ArrayDeque<NodeGraph>()
    private val nodeRedoStack = ArrayDeque<NodeGraph>()
    private var autosaveJob: Job? = null
    private var importJob: Job? = null
    private var playbackJob: Job? = null
    private var statusClearJob: Job? = null
    private var compositeJob: Job? = null
    private var segmentationJob: Job? = null
    private var trackingJob: Job? = null
    private var advancedTrackJob: Job? = null
    private var exportJob: Job? = null
    @Volatile private var exportPausedFlag: Boolean = false

    private val segmentationEngine = SegmentationEngine()
    private val videoEngine = VideoEngine(application) { errMsg ->
        showStatus(errMsg)
        pausePlayback()
    }
    private val audioEngine = AudioEngine(application)

    val exoPlayer: ExoPlayer get() = videoEngine.player

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            workspacePrefsRepo.prefsFlow.collect { prefs ->
                _uiState.update { it.copy(workspacePrefs = prefs) }
            }
        }
        viewModelScope.launch {
            projectRepo.recentProjects.collect { list ->
                _uiState.update { it.copy(recentProjects = list) }
            }
        }
        viewModelScope.launch {
            projectRepo.savedLayouts.collect { layouts ->
                _uiState.update { it.copy(savedLayouts = layouts) }
            }
        }
        viewModelScope.launch {
            // Do NOT auto-open or auto-create a blank project on launch.
            // Fresh launches start cleanly on Splash -> Home / Library.
            _uiState.update {
                it.copy(
                    isLoaded = true,
                    memoryTelemetry = NexoraMemoryManager.telemetry(),
                )
            }
        }
        // Periodic telemetry update
        viewModelScope.launch {
            while (isActive) {
                delay(4_000L)
                _uiState.update { it.copy(memoryTelemetry = NexoraMemoryManager.telemetry()) }
            }
        }
    }

    private fun showStatus(msg: String) {
        statusClearJob?.cancel()
        _uiState.update { it.copy(statusBanner = msg) }
        statusClearJob = viewModelScope.launch {
            delay(3_200L)
            _uiState.update { if (it.statusBanner == msg) it.copy(statusBanner = null) else it }
        }
    }

    private fun mutateProject(
        recordUndo: Boolean = true,
        transform: (ProjectModel) -> ProjectModel,
    ) {
        var nextProject: ProjectModel? = null
        _uiState.update { state ->
            val updated = transform(state.project)
            if (updated == state.project) return@update state
            if (recordUndo) {
                undoStack.pushSnapshot(state.project)
            }
            nextProject = updated
            state.copy(
                project = updated,
                isDirty = true,
                canUndo = undoStack.canUndo,
                canRedo = undoStack.canRedo,
            )
        }
        nextProject?.let { proj ->
            scheduleAutosave(proj)
            syncMediaEngines(proj, proj.playheadMs, _uiState.value.isPlaying)
        }
    }

    private fun scheduleAutosave(project: ProjectModel) {
        if (!_uiState.value.workspacePrefs.autosaveEnabled) return
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(2_200L)
            projectRepo.saveAutosaveRecovery(project)
            _uiState.update { it.copy(lastSavedLabel = "Autosaved") }
        }
    }

    private fun syncMediaEngines(project: ProjectModel, timeMs: Long, isPlaying: Boolean) {
        val speed = _uiState.value.playbackSpeed
        videoEngine.syncActiveVideoClip(project, timeMs, isPlaying, speed)
        audioEngine.syncToTimeline(project, timeMs, isPlaying, speed)
        val peak = AudioMixCalculator.estimatePeakLevel(project, timeMs, isPlaying)
        _uiState.update { it.copy(audioPeakLevel = peak) }
    }

    // ─── PLAYBACK ENGINE ─────────────────────────────────────────────

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) pausePlayback() else startPlayback()
    }

    fun startPlayback() {
        val state = _uiState.value
        val maxEnd = state.project.durationMs
        if (state.project.playheadMs >= maxEnd) {
            seekTo(0L)
        }
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastWallMs = System.currentTimeMillis()
            while (isActive && _uiState.value.isPlaying) {
                delay(33L) // ~30Hz UI sync ticker
                val now = System.currentTimeMillis()
                val elapsedWall = (now - lastWallMs).coerceIn(0L, 120L)
                lastWallMs = now

                val current = _uiState.value
                val step = (elapsedWall * current.playbackSpeed).toLong()
                val nextPos = current.project.playheadMs + step
                val endMs = current.project.durationMs
                if (nextPos >= endMs) {
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            project = it.project.copy(playheadMs = endMs),
                            audioPeakLevel = 0f,
                        )
                    }
                    syncMediaEngines(current.project, endMs, isPlaying = false)
                    break
                } else {
                    val updatedProj = current.project.copy(playheadMs = nextPos)
                    _uiState.update { it.copy(project = updatedProj) }
                    syncMediaEngines(updatedProj, nextPos, isPlaying = true)
                }
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        videoEngine.pause()
        audioEngine.pauseAll()
        _uiState.update { it.copy(isPlaying = false, audioPeakLevel = 0f) }
    }

    fun stopPlayback() {
        pausePlayback()
        videoEngine.stopAndReset()
        seekTo(0L)
    }

    fun restartPlayback() {
        seekTo(0L)
        startPlayback()
    }

    fun seekTo(timeMs: Long) {
        val clamped = timeMs.coerceIn(0L, _uiState.value.project.durationMs.coerceAtLeast(10_000L))
        _uiState.update { it.copy(project = it.project.copy(playheadMs = clamped)) }
        syncMediaEngines(_uiState.value.project, clamped, _uiState.value.isPlaying)
        val vm = _uiState.value.viewerMode
        if (!_uiState.value.isPlaying && vm != ViewerMode.COMPOSITE && vm != ViewerMode.NODE_GRAPH) {
            refreshCompositePreview()
        }
    }

    fun stepFrames(deltaFrames: Int) {
        pausePlayback()
        val fps = _uiState.value.project.settings.fps
        val stepMs = TimecodeUtil.frameDurationMs(fps) * deltaFrames
        seekTo(_uiState.value.project.playheadMs + stepMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4f)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        syncMediaEngines(_uiState.value.project, _uiState.value.project.playheadMs, _uiState.value.isPlaying)
        showStatus("Playback speed: ${clamped}x")
    }

    fun setPreviewQuality(quality: PreviewQuality) {
        mutateProject(recordUndo = false) { it.copy(settings = it.settings.copy(previewQuality = quality)) }
        showStatus("Preview quality: ${quality.label}")
    }

    fun setAspectRatio(ratio: AspectRatioPreset) {
        mutateProject { proj ->
            proj.copy(
                settings = proj.settings.copy(
                    aspectRatio = ratio,
                    width = ratio.defaultW,
                    height = ratio.defaultH,
                )
            )
        }
        showStatus("Canvas ratio: ${ratio.label} (${ratio.defaultW}×${ratio.defaultH})")
    }

    fun onHostPaused() {
        if (_uiState.value.isPlaying) {
            pausePlayback()
        }
        if (_uiState.value.hasActiveProject && _uiState.value.isDirty) {
            viewModelScope.launch {
                projectRepo.saveAutosaveRecovery(_uiState.value.project)
            }
        }
    }

    // ─── APP NAVIGATION (SPLASH / HOME / CREATE / EDITOR) ────────────

    fun finishSplash() {
        _uiState.update {
            if (it.appRoute == AppRoute.SPLASH) it.copy(appRoute = AppRoute.HOME) else it
        }
        probeGpuCapabilities()
    }

    fun navigateToRoute(route: AppRoute) {
        if (_uiState.value.appRoute == AppRoute.EDITOR && route != AppRoute.EDITOR) {
            returnToLibrary()
            if (route != AppRoute.HOME) {
                _uiState.update { it.copy(appRoute = route) }
            }
            return
        }
        _uiState.update { it.copy(appRoute = route) }
    }

    fun openCreateProjectScreen(
        presetType: ProjectType = ProjectType.VIDEO_EDIT,
        workspaceOverride: WorkspaceMode? = null,
        presetAspect: AspectRatioPreset? = null,
        presetResolution: ResolutionPreset? = null,
        presetFps: Int? = null,
    ) {
        _uiState.update {
            it.copy(
                appRoute = AppRoute.CREATE_PROJECT,
                createPresetType = presetType,
                createWorkspaceOverride = workspaceOverride,
                createPresetAspect = presetAspect,
                createPresetResolution = presetResolution,
                createPresetFps = presetFps,
            )
        }
    }

    fun returnToLibrary() {
        pausePlayback()
        val state = _uiState.value
        val activeProj = state.project
        val shouldPersist = state.hasActiveProject
        val dirty = state.isDirty
        _uiState.update { it.copy(appRoute = AppRoute.HOME, activeDialog = ActiveDialog.NONE) }
        if (shouldPersist) {
            viewModelScope.launch {
                runCatching {
                    val thumbBmp = renderEngine.compositePreviewBitmap(
                        project = activeProj,
                        timeMs = activeProj.playheadMs,
                        viewerMode = ViewerMode.COMPOSITE,
                        maxWidth = 320,
                    )
                    val thumbPath = projectRepo.saveProjectThumbnail(activeProj.id, thumbBmp)
                    thumbBmp.recycle()
                    val toSave = if (thumbPath != null) activeProj.copy(thumbnailPath = thumbPath) else activeProj
                    if (dirty || thumbPath != activeProj.thumbnailPath) {
                        val saved = projectRepo.saveProject(toSave, clearRecovery = dirty)
                        _uiState.update { if (it.project.id == saved.id) it.copy(project = saved, isDirty = false, lastSavedLabel = "Saved") else it }
                    }
                }
            }
        }
    }

    // ─── PROJECT MANAGEMENT ──────────────────────────────────────────

    fun createNewProject(name: String, ratio: AspectRatioPreset, fps: Int) {
        createConfiguredProject(
            name = name,
            type = ProjectType.VIDEO_EDIT,
            ratio = ratio,
            width = ratio.defaultW,
            height = ratio.defaultH,
            fps = fps,
            bgColorHex = 0xFF0E1014L,
            workspaceOverride = null,
        )
    }

    fun createConfiguredProject(
        name: String,
        type: ProjectType,
        ratio: AspectRatioPreset,
        width: Int,
        height: Int,
        fps: Int,
        bgColorHex: Long,
        workspaceOverride: WorkspaceMode?,
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            showStatus("Enter a valid project name")
            return
        }
        pausePlayback()
        _uiState.update { it.copy(isCreatingProject = true) }
        viewModelScope.launch {
            runCatching {
                val base = ProjectModel(
                    projectType = type,
                    settings = ProjectSettings(
                        aspectRatio = ratio,
                        width = width.coerceIn(320, 3840),
                        height = height.coerceIn(320, 3840),
                        fps = fps.coerceIn(12, 120),
                        backgroundColorHex = bgColorHex,
                    ),
                )
                val created = projectRepo.createNewProject(cleanName, base)
                val thumbBmp = renderEngine.compositePreviewBitmap(created, 0L, ViewerMode.COMPOSITE, maxWidth = 320)
                val thumbPath = projectRepo.saveProjectThumbnail(created.id, thumbBmp)
                thumbBmp.recycle()
                if (thumbPath != null) projectRepo.saveProject(created.copy(thumbnailPath = thumbPath), clearRecovery = true) else created
            }.onSuccess { created ->
                undoStack.clear()
                val targetWorkspace = workspaceOverride ?: type.defaultWorkspace
                _uiState.update {
                    it.copy(
                        project = created,
                        hasActiveProject = true,
                        isCreatingProject = false,
                        workspaceMode = targetWorkspace,
                        viewerMode = if (targetWorkspace == WorkspaceMode.NODES) ViewerMode.NODE_GRAPH else ViewerMode.COMPOSITE,
                        appRoute = AppRoute.EDITOR,
                        selectedClipIds = emptySet(),
                        selectedLayerId = null,
                        selectedAssetId = null,
                        isDirty = false,
                        canUndo = false,
                        canRedo = false,
                        lastSavedLabel = "Saved",
                        activeDialog = ActiveDialog.NONE,
                    )
                }
                syncMediaEngines(created, 0L, false)
                showStatus("Created '${created.name}'")
            }.onFailure { err ->
                _uiState.update { it.copy(isCreatingProject = false) }
                showStatus("Failed to create project: ${err.message}")
            }
        }
    }

    fun saveCurrentProject() {
        viewModelScope.launch {
            val proj = _uiState.value.project
            val thumbBmp = runCatching { renderEngine.compositePreviewBitmap(proj, proj.playheadMs, ViewerMode.COMPOSITE, maxWidth = 320) }.getOrNull()
            val thumbPath = thumbBmp?.let { bmp ->
                projectRepo.saveProjectThumbnail(proj.id, bmp).also { bmp.recycle() }
            }
            val stamped = if (thumbPath != null) proj.copy(thumbnailPath = thumbPath) else proj
            val saved = projectRepo.saveProject(stamped, clearRecovery = true)
            _uiState.update { it.copy(project = saved, isDirty = false, lastSavedLabel = "Saved") }
            showStatus("Saved '${saved.name}'")
        }
    }

    fun saveProjectAs(newName: String) {
        viewModelScope.launch {
            val copy = projectRepo.saveAs(_uiState.value.project, newName)
            _uiState.update { it.copy(project = copy, isDirty = false, lastSavedLabel = "Saved", activeDialog = ActiveDialog.NONE) }
            showStatus("Saved copy as '${copy.name}'")
        }
    }

    fun openProject(id: String) {
        pausePlayback()
        _uiState.update { it.copy(isOpeningProject = true) }
        viewModelScope.launch {
            val res = projectRepo.openProject(id)
            if (res == null) {
                _uiState.update { it.copy(isOpeningProject = false) }
                showStatus("Failed to load project from storage")
                return@launch
            }
            val (proj, recovery) = res
            undoStack.clear()
            val targetWorkspace = proj.projectType.defaultWorkspace
            _uiState.update {
                it.copy(
                    project = proj,
                    hasActiveProject = true,
                    isOpeningProject = false,
                    recoveryCandidate = recovery,
                    workspaceMode = targetWorkspace,
                    viewerMode = if (targetWorkspace == WorkspaceMode.NODES) ViewerMode.NODE_GRAPH else ViewerMode.COMPOSITE,
                    appRoute = AppRoute.EDITOR,
                    selectedClipIds = emptySet(),
                    selectedLayerId = null,
                    selectedAssetId = null,
                    isDirty = false,
                    canUndo = false,
                    canRedo = false,
                    lastSavedLabel = "Loaded",
                    activeDialog = if (recovery != null) ActiveDialog.RECOVERY_PROMPT else ActiveDialog.NONE,
                )
            }
            syncMediaEngines(proj, proj.playheadMs, false)
            showStatus("Opened '${proj.name}'")
        }
    }

    fun renameCurrentProject(newName: String) = renameProjectById(_uiState.value.project.id, newName)

    fun renameProjectById(id: String, newName: String) {
        viewModelScope.launch {
            val renamed = projectRepo.renameProject(id, newName)
            if (renamed != null) {
                _uiState.update { st ->
                    if (st.project.id == id) {
                        st.copy(project = renamed, activeDialog = ActiveDialog.NONE, lastSavedLabel = "Saved")
                    } else st
                }
                showStatus("Renamed to '${renamed.name}'")
            }
        }
    }

    fun duplicateProjectById(id: String) {
        viewModelScope.launch {
            val copy = projectRepo.duplicateProject(id)
            if (copy != null) {
                showStatus("Duplicated as '${copy.name}'")
            } else {
                showStatus("Failed to duplicate project")
            }
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            val isCurrent = _uiState.value.hasActiveProject && _uiState.value.project.id == id
            projectRepo.deleteProject(id)
            if (isCurrent) {
                undoStack.clear()
                _uiState.update {
                    it.copy(
                        hasActiveProject = false,
                        appRoute = AppRoute.HOME,
                        selectedClipIds = emptySet(),
                        selectedLayerId = null,
                        isDirty = false,
                    )
                }
            }
            showStatus("Project deleted")
        }
    }

    fun restoreRecovery() {
        val rec = _uiState.value.recoveryCandidate ?: return
        _uiState.update {
            it.copy(
                project = rec,
                recoveryCandidate = null,
                isDirty = true,
                activeDialog = ActiveDialog.NONE,
            )
        }
        showStatus("Recovered unsaved session")
    }

    fun discardRecovery() {
        val pid = _uiState.value.project.id
        viewModelScope.launch { projectRepo.clearRecovery(pid) }
        _uiState.update { it.copy(recoveryCandidate = null, activeDialog = ActiveDialog.NONE) }
    }

    fun updateProjectSettings(name: String, ratio: AspectRatioPreset, width: Int, height: Int, fps: Int, sampleRate: Int) {
        mutateProject { proj ->
            proj.copy(
                name = name.trim().ifBlank { proj.name },
                settings = proj.settings.copy(
                    aspectRatio = ratio,
                    width = width.coerceIn(320, 3840),
                    height = height.coerceIn(320, 3840),
                    fps = fps.coerceIn(12, 120),
                    sampleRate = sampleRate,
                ),
            )
        }
        closeDialog()
        showStatus("Updated project settings (${width}×${height} @ ${fps}fps)")
    }

    fun exportProjectPackage(uri: Uri) {
        viewModelScope.launch {
            val res = projectRepo.exportProjectJsonToUri(_uiState.value.project, uri)
            res.onSuccess { showStatus("Exported .nxvfx project package") }
                .onFailure { showStatus("Export failed: ${it.message}") }
        }
    }

    fun importProjectPackage(uri: Uri) {
        viewModelScope.launch {
            val res = projectRepo.importProjectJsonFromUri(uri)
            res.onSuccess { imported ->
                undoStack.clear()
                _uiState.update { it.copy(project = imported, selectedClipIds = emptySet(), selectedLayerId = null, isDirty = false) }
                showStatus("Imported project '${imported.name}'")
            }.onFailure {
                showStatus("Import failed: ${it.message}")
            }
        }
    }

    // ─── MEDIA IMPORT & BROWSER ──────────────────────────────────────

    fun importMediaUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        importJob?.cancel()
        importJob = viewModelScope.launch {
            try {
                val imported = mediaManager.importUris(_uiState.value.project.id, uris) { progress ->
                    _uiState.update { it.copy(importProgress = progress) }
                }
                if (imported.isNotEmpty()) {
                    mutateProject(recordUndo = true) { proj ->
                        proj.copy(assets = proj.assets + imported)
                    }
                    val okCount = imported.count { !it.isCorrupt }
                    val errCount = imported.size - okCount
                    val summary = if (errCount > 0) "Imported $okCount OK, $errCount unsupported/corrupt" else "Imported $okCount asset(s)"
                    showStatus(summary)
                }
            } catch (_: CancellationException) {
                showStatus("Media import cancelled")
            }
        }
    }

    fun cancelMediaImport() {
        importJob?.cancel()
        importJob = null
        _uiState.update { it.copy(importProgress = ImportProgressState(active = false)) }
    }

    fun removeAsset(assetId: String) {
        mutateProject { proj ->
            proj.copy(assets = proj.assets.filterNot { it.id == assetId })
        }
        if (_uiState.value.selectedAssetId == assetId) {
            _uiState.update { it.copy(selectedAssetId = null) }
        }
        showStatus("Removed asset from browser")
    }

    fun setMediaSearch(query: String) = _uiState.update { it.copy(mediaSearchQuery = query) }
    fun setMediaTypeFilter(type: MediaType?) = _uiState.update { it.copy(mediaTypeFilter = type) }
    fun setMediaSortMode(mode: MediaSortMode) = _uiState.update { it.copy(mediaSortMode = mode) }
    fun selectAsset(assetId: String?) = _uiState.update { it.copy(selectedAssetId = assetId) }

    fun addAssetToTimeline(asset: MediaAsset, atPlayhead: Boolean = false) {
        val start = if (atPlayhead) _uiState.value.project.playheadMs else null
        var createdId: String? = null
        mutateProject { proj ->
            val (next, clip) = TimelineEngine.addClipFromAsset(proj, asset, startMs = start)
            createdId = clip?.id
            next
        }
        if (createdId != null) {
            _uiState.update { it.copy(selectedClipIds = setOf(createdId!!)) }
            showStatus("Added '${asset.name}' to timeline")
        } else {
            showStatus("Cannot add '${asset.name}' (corrupt or unsupported)")
        }
    }

    // ─── TIMELINE, TRACKS & CUTTING ──────────────────────────────────

    fun setActiveTool(tool: EditorTool) = _uiState.update { it.copy(activeTool = tool) }
    fun setTimelineZoom(pxPerSec: Float) = _uiState.update { it.copy(timelineZoomPxPerSec = pxPerSec.coerceIn(24f, 260f)) }
    fun toggleMultiSelectMode() = _uiState.update { it.copy(multiSelectMode = !it.multiSelectMode) }

    fun selectClip(clipId: String, additive: Boolean = false) {
        val useAdditive = additive || _uiState.value.multiSelectMode
        _uiState.update { state ->
            val nextSet = if (useAdditive) {
                if (clipId in state.selectedClipIds) state.selectedClipIds - clipId else state.selectedClipIds + clipId
            } else {
                setOf(clipId)
            }
            val linkedLayer = state.project.layers.firstOrNull { it.linkedClipId == clipId }?.id
            state.copy(selectedClipIds = nextSet, selectedLayerId = linkedLayer ?: state.selectedLayerId)
        }
    }

    fun clearClipSelection() = _uiState.update { it.copy(selectedClipIds = emptySet()) }

    fun addTrack(type: TrackType, name: String? = null) {
        mutateProject { TimelineEngine.addTrack(it, type, name) }
        closeDialog()
        showStatus("Added ${type.label} track")
    }

    fun deleteTrack(trackId: String) {
        mutateProject { TimelineEngine.deleteTrack(it, trackId) }
        showStatus("Track removed")
    }

    fun renameTrack(trackId: String, newName: String) {
        mutateProject { TimelineEngine.renameTrack(it, trackId, newName) }
    }

    fun toggleTrackMute(trackId: String) = mutateProject(recordUndo = false) { TimelineEngine.updateTrack(it, trackId) { t -> t.copy(muted = !t.muted) } }
    fun toggleTrackSolo(trackId: String) = mutateProject(recordUndo = false) { TimelineEngine.updateTrack(it, trackId) { t -> t.copy(solo = !t.solo) } }
    fun toggleTrackLock(trackId: String) = mutateProject(recordUndo = false) { TimelineEngine.updateTrack(it, trackId) { t -> t.copy(locked = !t.locked) } }
    fun toggleTrackVisible(trackId: String) = mutateProject(recordUndo = false) { TimelineEngine.updateTrack(it, trackId) { t -> t.copy(visible = !t.visible) } }
    fun setTrackVolume(trackId: String, volume: Float) = mutateProject(recordUndo = false) { TimelineEngine.updateTrack(it, trackId) { t -> t.copy(volume = volume.coerceIn(0f, 1.5f)) } }

    fun splitAtPlayhead() {
        var nextSel = _uiState.value.selectedClipIds
        val beforeCount = _uiState.value.project.clips.size
        mutateProject { proj ->
            val (updated, sel) = TimelineEngine.splitAllAtPlayhead(proj, _uiState.value.selectedClipIds)
            nextSel = sel
            updated
        }
        if (_uiState.value.project.clips.size > beforeCount) {
            _uiState.update { it.copy(selectedClipIds = nextSel) }
            showStatus("Split at ${TimecodeUtil.formatShort(_uiState.value.project.playheadMs)}")
        } else {
            showStatus("Move playhead inside a clip to split")
        }
    }

    fun splitClipAt(clipId: String, timeMs: Long) {
        var rightId: String? = null
        mutateProject { proj ->
            val (updated, rid) = TimelineEngine.splitClipAt(proj, clipId, timeMs)
            rightId = rid
            updated
        }
        if (rightId != null) {
            _uiState.update { it.copy(selectedClipIds = setOf(rightId!!)) }
        }
    }

    fun cutSelectedClips() {
        val state = _uiState.value
        val clipsToCut = state.project.clips.filter { it.id in state.selectedClipIds && !it.locked }
        if (clipsToCut.isEmpty()) {
            showStatus("Select unlocked clip(s) to cut")
            return
        }
        _uiState.update { it.copy(clipboardClips = clipsToCut, selectedClipIds = emptySet()) }
        mutateProject { TimelineEngine.deleteClips(it, clipsToCut.map { c -> c.id }.toSet(), ripple = false) }
        showStatus("Cut ${clipsToCut.size} clip(s) to clipboard")
    }

    fun pasteClips() {
        val state = _uiState.value
        if (state.clipboardClips.isEmpty()) {
            showStatus("Clipboard is empty")
            return
        }
        var pastedIds = emptySet<String>()
        mutateProject { proj ->
            val (updated, ids) = TimelineEngine.pasteClips(proj, state.clipboardClips, proj.playheadMs)
            pastedIds = ids
            updated
        }
        _uiState.update { it.copy(selectedClipIds = pastedIds) }
        showStatus("Pasted ${pastedIds.size} clip(s)")
    }

    fun deleteSelectedClips(ripple: Boolean) {
        val ids = _uiState.value.selectedClipIds
        if (ids.isEmpty()) {
            showStatus("Select clip(s) to delete")
            return
        }
        mutateProject { TimelineEngine.deleteClips(it, ids, ripple = ripple) }
        _uiState.update { it.copy(selectedClipIds = emptySet()) }
        showStatus(if (ripple) "Ripple deleted ${ids.size} clip(s)" else "Deleted ${ids.size} clip(s)")
    }

    fun duplicateSelectedClips() {
        val ids = _uiState.value.selectedClipIds
        if (ids.isEmpty()) {
            showStatus("Select clip(s) to duplicate")
            return
        }
        var newIds = emptySet<String>()
        mutateProject { proj ->
            val (updated, created) = TimelineEngine.duplicateClips(proj, ids)
            newIds = created
            updated
        }
        _uiState.update { it.copy(selectedClipIds = newIds) }
        showStatus("Duplicated ${newIds.size} clip(s)")
    }

    fun moveClip(clipId: String, newStartMs: Long, newTrackId: String? = null) {
        val snap = _uiState.value.workspacePrefs.snapEnabled
        val (_, indicator) = TimelineEngine.snapTimestamp(_uiState.value.project, newStartMs, snap, excludeClipIds = setOf(clipId))
        _uiState.update { it.copy(snapTargetIndicatorMs = indicator) }
        mutateProject(recordUndo = false) { TimelineEngine.moveClip(it, clipId, newStartMs, newTrackId, snap) }
    }

    fun commitUndoSnapshot() {
        undoStack.pushSnapshot(_uiState.value.project)
        _uiState.update { it.copy(canUndo = undoStack.canUndo, canRedo = undoStack.canRedo, snapTargetIndicatorMs = null) }
    }

    fun trimClipStart(clipId: String, newStartMs: Long) {
        mutateProject(recordUndo = false) {
            TimelineEngine.trimClipStart(it, clipId, newStartMs, _uiState.value.workspacePrefs.snapEnabled)
        }
    }

    fun trimClipEnd(clipId: String, newEndMs: Long) {
        mutateProject(recordUndo = false) {
            TimelineEngine.trimClipEnd(it, clipId, newEndMs, _uiState.value.workspacePrefs.snapEnabled)
        }
    }

    fun setClipDuration(clipId: String, durationMs: Long) {
        mutateProject { TimelineEngine.adjustDuration(it, clipId, durationMs) }
    }

    fun snapPlayheadToEdge() {
        val snapped = TimelineEngine.snapPlayheadToNearestClipEdge(_uiState.value.project)
        seekTo(snapped)
    }

    fun undo() {
        val prev = undoStack.undo(_uiState.value.project) ?: return
        _uiState.update {
            it.copy(project = prev, isDirty = true, canUndo = undoStack.canUndo, canRedo = undoStack.canRedo)
        }
        syncMediaEngines(prev, prev.playheadMs, _uiState.value.isPlaying)
        showStatus("Undo")
    }

    fun redo() {
        val next = undoStack.redo(_uiState.value.project) ?: return
        _uiState.update {
            it.copy(project = next, isDirty = true, canUndo = undoStack.canUndo, canRedo = undoStack.canRedo)
        }
        syncMediaEngines(next, next.playheadMs, _uiState.value.isPlaying)
        showStatus("Redo")
    }

    fun updateClipAudio(clipId: String, updater: (AudioMixSettings) -> AudioMixSettings) {
        mutateProject(recordUndo = false) { proj ->
            TimelineEngine.updateClip(proj, clipId) { it.copy(audio = updater(it.audio)) }
        }
    }

    fun updateClipTransform(clipId: String, updater: (TransformState) -> TransformState) {
        mutateProject(recordUndo = false) { proj ->
            val updated = TimelineEngine.updateClip(proj, clipId) { it.copy(transform = updater(it.transform)) }
            val newT = updated.clips.firstOrNull { it.id == clipId }?.transform ?: return@mutateProject updated
            updated.copy(layers = updated.layers.map { if (it.linkedClipId == clipId) it.copy(transform = newT) else it })
        }
    }

    fun updateClipText(clipId: String, newText: String) {
        mutateProject(recordUndo = false) { proj ->
            val updated = TimelineEngine.updateClip(proj, clipId) { it.copy(textContent = newText) }
            updated.copy(layers = updated.layers.map { if (it.linkedClipId == clipId) it.copy(textContent = newText) else it })
        }
    }

    // ─── LAYER & EFFECTS ENGINE ──────────────────────────────────────

    fun selectLayer(layerId: String) {
        val linkedClipId = _uiState.value.project.layers.firstOrNull { it.id == layerId }?.linkedClipId
        _uiState.update {
            it.copy(
                selectedLayerId = layerId,
                selectedClipIds = if (linkedClipId != null) setOf(linkedClipId) else it.selectedClipIds,
            )
        }
    }

    fun addLayer(kind: LayerKind, name: String, textContent: String? = null, solidColorHex: Long? = null) {
        var newId: String? = null
        mutateProject { proj ->
            val (updated, id) = LayerEngine.addLayer(proj, kind, name, textContent, solidColorHex)
            newId = id
            updated
        }
        if (newId != null) {
            selectLayer(newId!!)
        }
        closeDialog()
        showStatus("Added ${kind.label} layer")
    }

    fun deleteLayer(layerId: String) {
        mutateProject { LayerEngine.deleteLayer(it, layerId) }
        if (_uiState.value.selectedLayerId == layerId) {
            _uiState.update { it.copy(selectedLayerId = null) }
        }
    }

    fun renameLayer(layerId: String, newName: String) = mutateProject { LayerEngine.renameLayer(it, layerId, newName) }

    fun duplicateLayer(layerId: String) {
        var id: String? = null
        mutateProject { proj ->
            val (updated, newId) = LayerEngine.duplicateLayer(proj, layerId)
            id = newId
            updated
        }
        if (id != null) selectLayer(id!!)
    }

    fun moveLayerOrder(layerId: String, moveUp: Boolean) = mutateProject { LayerEngine.moveLayerOrder(it, layerId, moveUp) }
    fun toggleLayerVisible(layerId: String) = mutateProject(recordUndo = false) { LayerEngine.toggleVisibility(it, layerId) }
    fun toggleLayerLock(layerId: String) = mutateProject(recordUndo = false) { LayerEngine.toggleLock(it, layerId) }

    fun groupSelectedOrCurrentLayer() {
        val layerId = _uiState.value.selectedLayerId ?: return
        mutateProject { LayerEngine.groupSelectedLayers(it, setOf(layerId), "Group ${_uiState.value.project.layers.count { l -> l.kind == LayerKind.GROUP } + 1}") }
        showStatus("Grouped layer")
    }

    fun updateLayerTransform(layerId: String, updater: (TransformState) -> TransformState) {
        mutateProject(recordUndo = false) { LayerEngine.updateTransform(it, layerId, updater) }
    }

    fun addEffect(type: EffectType) {
        val clipId = _uiState.value.primarySelectedClip?.id
            ?: _uiState.value.selectedLayer?.linkedClipId
        if (clipId == null) {
            showStatus("Select a clip or media layer first")
            return
        }
        mutateProject { LayerEngine.addEffectToClip(it, clipId, type) }
        _uiState.update { it.copy(inspectorTab = InspectorTab.EFFECTS, activeDialog = ActiveDialog.NONE) }
        showStatus("Added ${type.label} effect")
    }

    fun updateEffect(clipId: String, effectId: String, enabled: Boolean? = null, intensity: Float? = null) {
        mutateProject(recordUndo = false) { LayerEngine.updateEffectOnClip(it, clipId, effectId, enabled, intensity) }
    }

    fun removeEffect(clipId: String, effectId: String) {
        mutateProject { LayerEngine.removeEffectFromClip(it, clipId, effectId) }
    }

    // ─── WORKSPACE & LAYOUTS ─────────────────────────────────────────

    fun toggleMediaPanel() {
        viewModelScope.launch { workspacePrefsRepo.setToggle(showMedia = !_uiState.value.workspacePrefs.showMediaPanel) }
    }

    fun toggleInspectorPanel() {
        viewModelScope.launch { workspacePrefsRepo.setToggle(showInspector = !_uiState.value.workspacePrefs.showInspectorPanel) }
    }

    fun toggleTimelinePanel() {
        viewModelScope.launch { workspacePrefsRepo.setToggle(showTimeline = !_uiState.value.workspacePrefs.showTimelinePanel) }
    }

    fun toggleSnap() {
        val next = !_uiState.value.workspacePrefs.snapEnabled
        viewModelScope.launch { workspacePrefsRepo.setToggle(snapEnabled = next) }
        showStatus(if (next) "Snapping enabled" else "Snapping disabled")
    }

    fun toggleSafeGuides() {
        viewModelScope.launch { workspacePrefsRepo.setToggle(safeGuides = !_uiState.value.workspacePrefs.showSafeGuides) }
    }

    fun toggleAutosave() {
        viewModelScope.launch { workspacePrefsRepo.setToggle(autosaveEnabled = !_uiState.value.workspacePrefs.autosaveEnabled) }
    }

    fun resizeMediaPanel(deltaDp: Float) {
        val next = (_uiState.value.workspacePrefs.mediaPanelWidthDp + deltaDp).coerceIn(136f, 320f)
        viewModelScope.launch { workspacePrefsRepo.setPanelDimensions(mediaWidthDp = next) }
    }

    fun resizeInspectorPanel(deltaDp: Float) {
        val next = (_uiState.value.workspacePrefs.inspectorPanelWidthDp + deltaDp).coerceIn(150f, 340f)
        viewModelScope.launch { workspacePrefsRepo.setPanelDimensions(inspectorWidthDp = next) }
    }

    fun resizeTimelineFraction(deltaFraction: Float) {
        val next = (_uiState.value.workspacePrefs.timelineHeightFraction + deltaFraction).coerceIn(0.24f, 0.64f)
        viewModelScope.launch { workspacePrefsRepo.setPanelDimensions(timelineFraction = next) }
    }

    fun applyLayoutPreset(layout: WorkspaceLayoutPreset) {
        viewModelScope.launch { workspacePrefsRepo.saveLayoutState(layout) }
        showStatus("Layout: ${layout.name}")
    }

    fun saveCurrentAsCustomLayout(name: String) {
        val p = _uiState.value.workspacePrefs
        val preset = WorkspaceLayoutPreset(
            name = name.trim().ifBlank { "Custom Layout" },
            showMediaPanel = p.showMediaPanel,
            showInspectorPanel = p.showInspectorPanel,
            showTimelinePanel = p.showTimelinePanel,
            mediaPanelWidthDp = p.mediaPanelWidthDp,
            inspectorPanelWidthDp = p.inspectorPanelWidthDp,
            timelineHeightFraction = p.timelineHeightFraction,
            isBuiltIn = false,
        )
        viewModelScope.launch {
            projectRepo.saveCustomLayout(preset)
            workspacePrefsRepo.saveLayoutState(preset)
        }
        showStatus("Saved layout '${preset.name}'")
    }

    fun deleteCustomLayout(id: String) {
        viewModelScope.launch { projectRepo.deleteCustomLayout(id) }
    }

    fun setInspectorTab(tab: InspectorTab) = _uiState.update { it.copy(inspectorTab = tab) }
    fun setCompactTab(tab: CompactWorkspaceTab) = _uiState.update { it.copy(compactTab = tab) }

    fun openDialog(dialog: ActiveDialog, assetId: String? = null) {
        val preflight = if (dialog == ActiveDialog.RENDER_EXPORT) renderEngine.runPreflight(_uiState.value.project) else null
        _uiState.update {
            it.copy(
                activeDialog = dialog,
                dialogAssetId = assetId,
                renderPreflight = preflight ?: it.renderPreflight,
                renderProgress = if (dialog == ActiveDialog.RENDER_EXPORT) RenderProgressState() else it.renderProgress,
            )
        }
    }

    fun closeDialog() = _uiState.update { it.copy(activeDialog = ActiveDialog.NONE, dialogAssetId = null) }

    fun renderCurrentFramePng(withAlpha: Boolean = false, useNodeGraph: Boolean = false) {
        pausePlayback()
        viewModelScope.launch {
            renderEngine.renderCurrentFramePng(
                project = _uiState.value.project,
                timeMs = _uiState.value.project.playheadMs,
                withAlpha = withAlpha,
                useNodeGraph = useNodeGraph,
            ) { progress ->
                _uiState.update { it.copy(renderProgress = progress) }
            }
        }
    }

    // ─── STAGES 11–20: VIEWER, COMPOSITOR, ALPHA & BLEND ─────────────

    fun setViewerMode(mode: ViewerMode) {
        _uiState.update {
            it.copy(
                viewerMode = mode,
                inspectorTab = if (mode == ViewerMode.NODE_GRAPH) InspectorTab.VFX else it.inspectorTab,
            )
        }
        if (mode != ViewerMode.COMPOSITE && mode != ViewerMode.NODE_GRAPH) {
            refreshCompositePreview()
        }
    }

    fun setBeforeAfterSplit(fraction: Float) = _uiState.update { it.copy(beforeAfterSplit = fraction.coerceIn(0.05f, 0.95f)) }

    fun toggleEyedropper() {
        val next = !_uiState.value.eyedropperActive
        _uiState.update { it.copy(eyedropperActive = next) }
        if (next) showStatus("Tap video canvas to pick chroma key color")
    }

    fun refreshCompositePreview() {
        compositeJob?.cancel()
        compositeJob = viewModelScope.launch {
            delay(45L) // Lightweight debounce during slider drags
            val s = _uiState.value
            val compBmp = renderEngine.compositePreviewBitmap(
                project = s.project,
                timeMs = s.project.playheadMs,
                viewerMode = s.viewerMode,
                maxWidth = 420,
                preserveAlphaTransparency = s.viewerMode == ViewerMode.CHECKERBOARD || s.viewerMode == ViewerMode.ALPHA_MATTE,
            )
            val beforeBmp = if (s.viewerMode == ViewerMode.BEFORE_AFTER) {
                withContext(Dispatchers.Default) {
                    s.primarySelectedClip?.let { renderEngine.extractClipSourceFrame(s.project, it, s.project.playheadMs, 420) }
                }
            } else null
            _uiState.update {
                it.copy(compositePreviewBitmap = compBmp, rawBeforeBitmap = beforeBmp ?: it.rawBeforeBitmap)
            }
        }
    }

    fun setClipAlphaMode(clipId: String, mode: AlphaMode) {
        mutateProject { TimelineEngine.updateClip(it, clipId) { c -> c.copy(alphaMode = mode) } }
        refreshCompositePreview()
    }

    fun setClipBlendStrength(clipId: String, strength: Float) {
        mutateProject(recordUndo = false) { TimelineEngine.updateClip(it, clipId) { c -> c.copy(blendStrength = strength.coerceIn(0f, 1f)) } }
        refreshCompositePreview()
    }

    // ─── STEP 11: NODE-BASED COMPOSITING GRAPH ───────────────────────

    private fun mutateNodeGraph(recordUndo: Boolean = true, transform: (NodeGraph) -> NodeGraph) {
        val current = _uiState.value.project.nodeGraph
        val next = transform(current)
        if (next == current) return
        if (recordUndo) {
            if (nodeUndoStack.size >= 40) nodeUndoStack.removeFirst()
            nodeUndoStack.addLast(current)
            nodeRedoStack.clear()
        }
        mutateProject(recordUndo = false) { it.copy(nodeGraph = next) }
        _uiState.update { it.copy(canNodeUndo = nodeUndoStack.isNotEmpty(), canNodeRedo = nodeRedoStack.isNotEmpty()) }
    }

    fun selectNode(nodeId: String?) = _uiState.update { it.copy(selectedNodeId = nodeId) }

    fun addNode(type: NodeType) {
        var newId: String? = null
        mutateNodeGraph { g ->
            val offset = (g.nodes.size % 5) * 28f
            val (next, node) = NodeGraphEngine.addNode(g, type, 120f + offset, 90f + offset)
            newId = node.id
            next
        }
        _uiState.update { it.copy(selectedNodeId = newId, inspectorTab = InspectorTab.VFX) }
        showStatus("Added ${type.label} node")
    }

    fun deleteNode(nodeId: String) {
        mutateNodeGraph { NodeGraphEngine.deleteNode(it, nodeId) }
        if (_uiState.value.selectedNodeId == nodeId) _uiState.update { it.copy(selectedNodeId = null) }
    }

    fun moveNode(nodeId: String, x: Float, y: Float) = mutateNodeGraph(recordUndo = false) { NodeGraphEngine.moveNode(it, nodeId, x, y) }
    fun toggleNodeBypass(nodeId: String) {
        mutateNodeGraph { NodeGraphEngine.toggleBypass(it, nodeId) }
        refreshCompositePreview()
    }
    fun updateNodeParam(nodeId: String, key: String, value: Float) {
        mutateNodeGraph(recordUndo = false) { NodeGraphEngine.updateNodeParam(it, nodeId, key, value) }
    }
    fun updateNodeStringParam(nodeId: String, key: String, value: String) {
        mutateNodeGraph { NodeGraphEngine.updateNodeStringParam(it, nodeId, key, value) }
    }
    fun connectNodeSockets(fromNode: String, fromSock: String, toNode: String, toSock: String) {
        var errorMsg: String? = null
        mutateNodeGraph { g ->
            val (next, err) = NodeGraphEngine.connectSockets(g, fromNode, fromSock, toNode, toSock)
            errorMsg = err
            next
        }
        errorMsg?.let { showStatus(it) } ?: showStatus("Connected $fromSock → $toSock")
    }
    fun disconnectNodeWire(connId: String) = mutateNodeGraph { NodeGraphEngine.disconnect(it, connId) }
    fun setNodePanZoom(panX: Float, panY: Float, zoom: Float) = mutateNodeGraph(recordUndo = false) { it.copy(panX = panX, panY = panY, zoom = zoom) }

    fun nodeUndo() {
        if (nodeUndoStack.isEmpty()) return
        val prev = nodeUndoStack.removeLast()
        nodeRedoStack.addLast(_uiState.value.project.nodeGraph)
        mutateProject(recordUndo = false) { it.copy(nodeGraph = prev) }
        _uiState.update { it.copy(canNodeUndo = nodeUndoStack.isNotEmpty(), canNodeRedo = nodeRedoStack.isNotEmpty()) }
    }

    fun nodeRedo() {
        if (nodeRedoStack.isEmpty()) return
        val next = nodeRedoStack.removeLast()
        nodeUndoStack.addLast(_uiState.value.project.nodeGraph)
        mutateProject(recordUndo = false) { it.copy(nodeGraph = next) }
        _uiState.update { it.copy(canNodeUndo = nodeUndoStack.isNotEmpty(), canNodeRedo = nodeRedoStack.isNotEmpty()) }
    }

    fun evaluateNodeGraphPreview() {
        _uiState.update { it.copy(viewerMode = ViewerMode.NODE_GRAPH) }
        refreshCompositePreview()
        showStatus("Evaluated node graph composite")
    }

    // ─── STEP 16 & 17: CHROMA KEY & ADVANCED GREEN SCREEN ────────────

    fun updateChromaKey(clipId: String, updater: (ChromaKeySettings) -> ChromaKeySettings) {
        mutateProject(recordUndo = false) { TimelineEngine.updateClip(it, clipId) { c -> c.copy(chromaKey = updater(c.chromaKey)) } }
        refreshCompositePreview()
    }

    fun pickChromaColorAt(normX: Float, normY: Float) {
        val clip = _uiState.value.primarySelectedClip ?: return
        viewModelScope.launch {
            val picked = withContext(Dispatchers.Default) {
                val frame = renderEngine.extractClipSourceFrame(_uiState.value.project, clip, _uiState.value.project.playheadMs, 360)
                    ?: return@withContext null
                val col = PixelCompositorEngine.sampleAverageColorAt(frame, normX, normY)
                frame.recycle()
                col
            }
            if (picked != null) {
                updateChromaKey(clip.id) { it.copy(keyColorHex = picked, enabled = true) }
                _uiState.update { it.copy(eyedropperActive = false) }
                showStatus("Picked chroma key color #${(picked and 0xFFFFFFL).toString(16).uppercase()}")
            } else {
                _uiState.update { it.copy(eyedropperActive = false) }
                showStatus("No frame available to sample")
            }
        }
    }

    // ─── STEP 15 & 19: MASKS & ROTOSCOPING ───────────────────────────

    fun addMask(clipId: String, shape: MaskShapeType) {
        val newMask = MaskModel(
            name = "Mask ${(_uiState.value.primarySelectedClip?.masks?.size ?: 0) + 1}",
            shapeType = shape,
            points = MaskModel.defaultPointsFor(shape),
        )
        mutateProject { TimelineEngine.updateClip(it, clipId) { c -> c.copy(masks = c.masks + newMask) } }
        _uiState.update { it.copy(selectedMaskId = newMask.id, viewerMode = ViewerMode.ROTO_MASK) }
        refreshCompositePreview()
    }

    fun selectMask(maskId: String) = _uiState.update { it.copy(selectedMaskId = maskId, viewerMode = ViewerMode.ROTO_MASK) }

    fun deleteMask(clipId: String, maskId: String) {
        mutateProject { TimelineEngine.updateClip(it, clipId) { c -> c.copy(masks = c.masks.filterNot { m -> m.id == maskId }) } }
        if (_uiState.value.selectedMaskId == maskId) _uiState.update { it.copy(selectedMaskId = null) }
        refreshCompositePreview()
    }

    fun updateMask(clipId: String, maskId: String, updater: (MaskModel) -> MaskModel) {
        mutateProject(recordUndo = false) {
            TimelineEngine.updateClip(it, clipId) { c ->
                c.copy(masks = c.masks.map { m -> if (m.id == maskId) updater(m) else m })
            }
        }
        refreshCompositePreview()
    }

    fun moveActiveMaskPoint(index: Int, normX: Float, normY: Float) {
        val clip = _uiState.value.primarySelectedClip ?: return
        val mask = _uiState.value.activeMask ?: return
        if (index !in mask.points.indices) return
        val updatedPts = mask.points.mapIndexed { i, p -> if (i == index) p.copy(x = normX, y = normY) else p }
        updateMask(clip.id, mask.id) { it.copy(points = updatedPts) }
    }

    fun addPointToActiveMask(point: MaskPoint) {
        val clip = _uiState.value.primarySelectedClip ?: return
        val mask = _uiState.value.activeMask ?: return
        updateMask(clip.id, mask.id) { it.copy(points = it.points + point) }
    }

    fun saveMaskKeyframe(clipId: String, maskId: String) {
        val tMs = _uiState.value.project.playheadMs
        mutateProject {
            TimelineEngine.updateClip(it, clipId) { c ->
                c.copy(masks = c.masks.map { m ->
                    if (m.id == maskId) {
                        val kf = MaskKeyframe(
                            timeMs = tMs,
                            points = m.points,
                            featherPx = m.featherPx,
                            expansionPx = m.expansionPx,
                            opacity = m.opacity,
                        )
                        val filtered = m.keyframes.filterNot { kotlin.math.abs(it.timeMs - tMs) < 50L }
                        m.copy(keyframes = (filtered + kf).sortedBy { k -> k.timeMs })
                    } else m
                })
            }
        }
        showStatus("Saved mask keyframe at ${TimecodeUtil.formatShort(tMs)}")
    }

    fun deleteMaskKeyframe(clipId: String, maskId: String, kfId: String) {
        mutateProject {
            TimelineEngine.updateClip(it, clipId) { c ->
                c.copy(masks = c.masks.map { m -> if (m.id == maskId) m.copy(keyframes = m.keyframes.filterNot { k -> k.id == kfId }) else m })
            }
        }
    }

    // ─── STEP 18: AI OBJECT SEGMENTATION (ON-DEVICE ML KIT) ──────────

    fun updateSegmentationSettings(clipId: String, updater: (SegmentationSettings) -> SegmentationSettings) {
        mutateProject(recordUndo = false) { TimelineEngine.updateClip(it, clipId) { c -> c.copy(segmentation = updater(c.segmentation)) } }
        refreshCompositePreview()
    }

    fun runAiSegmentation(clipId: String) {
        val state = _uiState.value
        val clip = state.project.clips.firstOrNull { it.id == clipId } ?: return
        segmentationJob?.cancel()
        segmentationJob = viewModelScope.launch {
            try {
                val frame = withContext(Dispatchers.IO) {
                    renderEngine.extractClipSourceFrame(state.project, clip, state.project.playheadMs, 512)
                }
                if (frame == null) {
                    _uiState.update { it.copy(segmentationProgress = SegmentationProgressState(error = "No readable frame at playhead.")) }
                    return@launch
                }
                val outFile = renderEngine.getMatteCacheFile(state.project.id, clipId, state.project.playheadMs)
                val result = segmentationEngine.runSegmentation(frame, clip.segmentation, outFile) { prog ->
                    _uiState.update { it.copy(segmentationProgress = prog) }
                }
                frame.recycle()
                result.onSuccess { matte ->
                    matte.recycle()
                    updateSegmentationSettings(clipId) {
                        it.copy(
                            enabled = true,
                            cachedMaskPath = outFile.absolutePath,
                            lastProcessedTimeMs = state.project.playheadMs,
                        )
                    }
                    showStatus("AI segmentation matte applied")
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(segmentationProgress = SegmentationProgressState(active = false)) }
                showStatus("AI segmentation cancelled")
            }
        }
    }

    fun cancelAiSegmentation() {
        segmentationJob?.cancel()
        segmentationJob = null
        _uiState.update { it.copy(segmentationProgress = SegmentationProgressState(active = false)) }
    }

    // ─── STEP 20: MOTION MASK TRACKING ───────────────────────────────

    fun updateTrackingSettings(clipId: String, updater: (TrackingSettings) -> TrackingSettings) {
        mutateProject(recordUndo = false) { TimelineEngine.updateClip(it, clipId) { c -> c.copy(tracking = updater(c.tracking)) } }
    }

    fun setTrackingAnchor(normX: Float, normY: Float) {
        val clip = _uiState.value.primarySelectedClip ?: return
        updateTrackingSettings(clip.id) { it.copy(anchorX = normX, anchorY = normY) }
    }

    fun runMotionTracking(clipId: String, direction: TrackDirection) {
        val state = _uiState.value
        val clip = state.project.clips.firstOrNull { it.id == clipId } ?: return
        trackingJob?.cancel()
        trackingJob = viewModelScope.launch {
            try {
                val startMs = state.project.playheadMs.coerceIn(clip.timelineStartMs, clip.timelineEndMs)
                val endMs = if (direction == TrackDirection.FORWARD) clip.timelineEndMs else clip.timelineStartMs
                val stepMs = maxOf(100L, TimecodeUtil.frameDurationMs(state.project.settings.fps) * 4)
                val keys = MotionTrackerEngine.trackSequence(
                    settings = clip.tracking,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    stepMs = stepMs,
                    direction = direction,
                    frameLoader = { t -> renderEngine.extractClipSourceFrame(state.project, clip, t, 224) },
                    onProgress = { prog -> _uiState.update { it.copy(trackingProgress = prog) } },
                )
                if (keys.isNotEmpty()) {
                    updateTrackingSettings(clipId) { it.copy(enabled = true, keyframes = keys) }
                    showStatus("Tracked ${keys.size} keyframe(s) ${direction.label}")
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(trackingProgress = TrackingProgressState(active = false)) }
                showStatus("Tracking cancelled")
            }
        }
    }

    fun cancelMotionTracking() {
        trackingJob?.cancel()
        trackingJob = null
        _uiState.update { it.copy(trackingProgress = TrackingProgressState(active = false)) }
    }

    fun applyTrackingToMask(clipId: String) {
        val clip = _uiState.value.project.clips.firstOrNull { it.id == clipId } ?: return
        val mask = clip.masks.firstOrNull { it.id == _uiState.value.selectedMaskId } ?: clip.masks.firstOrNull() ?: run {
            showStatus("Add a mask first to apply tracking")
            return
        }
        val trackKeys = clip.tracking.keyframes
        if (trackKeys.isEmpty()) return
        val boundKeys = trackKeys.map { tk ->
            MaskKeyframe(
                timeMs = tk.timeMs,
                points = mask.points,
                featherPx = mask.featherPx,
                expansionPx = mask.expansionPx,
                opacity = mask.opacity,
                trackedOffsetX = tk.offsetX,
                trackedOffsetY = tk.offsetY,
                trackedScale = tk.scale,
                trackedRotationDeg = tk.rotationDeg,
                confidence = tk.confidence,
            )
        }
        updateMask(clipId, mask.id) { it.copy(keyframes = boundKeys) }
        showStatus("Applied ${boundKeys.size} tracking keyframes to ${mask.name}")
    }

    fun clearTrackingKeyframes(clipId: String) {
        updateTrackingSettings(clipId) { it.copy(keyframes = emptyList(), enabled = false) }
        showStatus("Tracking data reset")
    }

    // ─── STAGES 21–30: WORKSPACE, TRACKING & PARTICLE FX ─────────────

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _uiState.update {
            it.copy(
                workspaceMode = mode,
                viewerMode = when (mode) {
                    WorkspaceMode.NODES -> ViewerMode.NODE_GRAPH
                    else -> if (it.viewerMode == ViewerMode.NODE_GRAPH) ViewerMode.COMPOSITE else it.viewerMode
                },
            )
        }
        if (mode != WorkspaceMode.EDIT && mode != WorkspaceMode.NODES) {
            viewModelScope.launch { workspacePrefsRepo.setToggle(showInspector = true) }
        }
        if (mode == WorkspaceMode.EXPORT) {
            probeGpuCapabilities()
            refreshBackupsList()
        }
    }

    fun setTrackingSubTab(tab: TrackingSubTab) = _uiState.update { it.copy(trackingSubTab = tab) }

    fun cancelAdvancedTracking() {
        advancedTrackJob?.cancel()
        advancedTrackJob = null
        _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = false, statusText = "Cancelled")) }
        showStatus("Tracking task cancelled")
    }

    private fun activeTrackingClip(): ClipModel? =
        _uiState.value.primarySelectedClip
            ?: TimelineEngine.activeVisualClipsAt(_uiState.value.project, _uiState.value.project.playheadMs).firstOrNull()

    // Step 21: Point & Multi-Point Tracking
    fun detectFrameFeatures() {
        val state = _uiState.value
        val clip = activeTrackingClip()
        if (clip == null) { showStatus("Select or place a video/image clip first"); return }
        advancedTrackJob?.cancel()
        advancedTrackJob = viewModelScope.launch {
            _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = true, taskLabel = "Corners", fraction = 0.4f, statusText = "Scanning frame...")) }
            val features = withContext(Dispatchers.Default) {
                val frame = renderEngine.extractClipSourceFrame(state.project, clip, state.project.playheadMs, 320) ?: return@withContext emptyList()
                val luma = MotionTrackerEngine.toGrayscaleBuffer(frame)
                val f = AdvancedTrackingEngine.detectFeaturePoints(luma, frame.width, frame.height, state.project.cameraTrackSettings.maxFeatures, state.project.cameraTrackSettings.minFeatureScore)
                frame.recycle()
                f
            }
            _uiState.update { it.copy(detectedFeatures = features, advancedTrackProgress = AdvancedTrackProgress(active = false)) }
            showStatus(if (features.isEmpty()) "No strong corners found on current frame" else "Detected ${features.size} Shi-Tomasi corners")
        }
    }

    fun addPointTrack() {
        val palette = listOf(0xFF00E5FFL, 0xFF22C55EL, 0xFFF59E0BL, 0xFFFB7185L, 0xFFA78BFAL)
        val idx = _uiState.value.project.pointTracks.size
        val feat = _uiState.value.detectedFeatures.getOrNull(idx)
        val pt = PointTrackModel(
            name = "Pt ${idx + 1}",
            clipId = activeTrackingClip()?.id,
            colorHex = palette[idx % palette.size],
            anchorX = feat?.x ?: (0.4f + (idx % 4) * 0.08f).coerceAtMost(0.9f),
            anchorY = feat?.y ?: (0.4f + (idx % 3) * 0.08f).coerceAtMost(0.9f),
        )
        mutateProject { it.copy(pointTracks = it.pointTracks + pt) }
        _uiState.update { it.copy(selectedPointTrackId = pt.id) }
    }

    fun selectPointTrack(id: String) = _uiState.update { it.copy(selectedPointTrackId = id) }

    fun deletePointTrack(id: String) {
        mutateProject { it.copy(pointTracks = it.pointTracks.filterNot { p -> p.id == id }) }
        if (_uiState.value.selectedPointTrackId == id) _uiState.update { it.copy(selectedPointTrackId = null) }
    }

    fun movePointTrack(trackId: String, normX: Float, normY: Float) {
        val tMs = _uiState.value.project.playheadMs
        mutateProject(recordUndo = false) { proj ->
            proj.copy(pointTracks = proj.pointTracks.map { tr ->
                if (tr.id != trackId) tr else {
                    val sample = PointTrackSample(tMs, normX, normY, confidence = 1f, manualCorrection = true)
                    val nextSamples = (tr.samples.filterNot { kotlin.math.abs(it.timeMs - tMs) < 60L } + sample).sortedBy { it.timeMs }
                    tr.copy(anchorX = normX, anchorY = normY, samples = nextSamples)
                }
            })
        }
    }

    fun runPointTracking(direction: TrackDirection) {
        val state = _uiState.value
        val clip = activeTrackingClip() ?: run { showStatus("Select a clip to track"); return }
        val tracks = state.project.pointTracks.filter { it.enabled }
        if (tracks.isEmpty()) { showStatus("Add at least one point track first"); return }
        advancedTrackJob?.cancel()
        advancedTrackJob = viewModelScope.launch {
            try {
                val startMs = state.project.playheadMs.coerceIn(clip.timelineStartMs, clip.timelineEndMs)
                val endMs = if (direction == TrackDirection.FORWARD) clip.timelineEndMs else clip.timelineStartMs
                val stepMs = maxOf(100L, TimecodeUtil.frameDurationMs(state.project.settings.fps) * 4)
                val map = AdvancedTrackingEngine.trackMultiPoints(
                    tracks = tracks,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    stepMs = stepMs,
                    direction = direction,
                    frameLoader = { t -> renderEngine.extractClipSourceFrame(state.project, clip, t, 240) },
                    onProgress = { p -> _uiState.update { it.copy(advancedTrackProgress = p) } },
                )
                mutateProject { proj ->
                    proj.copy(pointTracks = proj.pointTracks.map { tr ->
                        val added = map[tr.id] ?: return@map tr
                        val merged = (tr.samples + added).associateBy { it.timeMs / 50L }.values.sortedBy { it.timeMs }
                        tr.copy(samples = merged)
                    })
                }
                showStatus("Tracked ${tracks.size} point(s) ${direction.label}")
            } catch (_: CancellationException) {
                _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = false)) }
            }
        }
    }

    fun applyPointTrackToMask(trackId: String) {
        val state = _uiState.value
        val pt = state.project.pointTracks.firstOrNull { it.id == trackId } ?: return
        val clip = state.primarySelectedClip ?: run { showStatus("Select a clip with a mask"); return }
        val mask = clip.masks.firstOrNull() ?: run { showStatus("Add a mask to the clip first"); return }
        if (pt.samples.isEmpty()) { showStatus("Track the point first"); return }
        val keys = pt.samples.map { s ->
            MaskKeyframe(
                timeMs = s.timeMs,
                points = mask.points,
                featherPx = mask.featherPx,
                expansionPx = mask.expansionPx,
                opacity = mask.opacity,
                trackedOffsetX = s.x - pt.anchorX,
                trackedOffsetY = s.y - pt.anchorY,
                confidence = s.confidence,
            )
        }
        updateMask(clip.id, mask.id) { it.copy(keyframes = keys) }
        showStatus("Applied ${pt.name} to ${mask.name}")
    }

    fun exportPointTracksCsv() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val out = renderEngine.getExportFile(state.project.id, "point_tracks_${System.currentTimeMillis()}.csv")
            AdvancedTrackingEngine.exportPointTracksCsv(state.project.pointTracks, out)
            showStatus("Exported ${out.name}")
        }
    }

    // Step 22: Planar Tracking & Corner Pin
    fun addPlanarTrack() {
        val idx = _uiState.value.project.planarTracks.size + 1
        val plane = PlanarTrackModel(name = "Plane $idx", clipId = activeTrackingClip()?.id)
        mutateProject { it.copy(planarTracks = it.planarTracks + plane) }
        _uiState.update { it.copy(selectedPlanarTrackId = plane.id) }
    }

    fun selectPlanarTrack(id: String) = _uiState.update { it.copy(selectedPlanarTrackId = id) }

    fun deletePlanarTrack(id: String) {
        mutateProject { it.copy(planarTracks = it.planarTracks.filterNot { p -> p.id == id }) }
        if (_uiState.value.selectedPlanarTrackId == id) _uiState.update { it.copy(selectedPlanarTrackId = null) }
    }

    fun updatePlanarTrack(id: String, updater: (PlanarTrackModel) -> PlanarTrackModel) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(planarTracks = proj.planarTracks.map { if (it.id == id) updater(it) else it })
        }
    }

    fun movePlanarCorner(planeId: String, cornerIndex: Int, normX: Float, normY: Float) {
        val tMs = _uiState.value.project.playheadMs
        val newPt = Point2D(normX, normY)
        updatePlanarTrack(planeId) { pl ->
            val curr = AdvancedTrackingEngine.evaluatePlanarAt(pl, tMs)
            val tl = if (cornerIndex == 0) newPt else curr.topLeft
            val tr = if (cornerIndex == 1) newPt else curr.topRight
            val br = if (cornerIndex == 2) newPt else curr.bottomRight
            val bl = if (cornerIndex == 3) newPt else curr.bottomLeft
            val ref = listOf(pl.refTopLeft, pl.refTopRight, pl.refBottomRight, pl.refBottomLeft)
            val h = com.example.engine.HomographyMath.solveHomography4Points(ref, listOf(tl, tr, br, bl)) ?: curr.homography
            val kf = PlanarCornerKeyframe(tMs, tl, tr, br, bl, confidence = 1f, homography = h, lostTrack = false, manualCorrection = true)
            val nextKeys = (pl.keyframes.filterNot { kotlin.math.abs(it.timeMs - tMs) < 60L } + kf).sortedBy { it.timeMs }
            if (pl.keyframes.isEmpty()) {
                pl.copy(refTopLeft = tl, refTopRight = tr, refBottomRight = br, refBottomLeft = bl, keyframes = nextKeys)
            } else {
                pl.copy(keyframes = nextKeys)
            }
        }
    }

    fun runPlanarTracking(planeId: String, direction: TrackDirection) {
        val state = _uiState.value
        val clip = activeTrackingClip() ?: run { showStatus("Select a clip first"); return }
        val plane = state.project.planarTracks.firstOrNull { it.id == planeId } ?: return
        advancedTrackJob?.cancel()
        advancedTrackJob = viewModelScope.launch {
            try {
                val startMs = state.project.playheadMs.coerceIn(clip.timelineStartMs, clip.timelineEndMs)
                val endMs = if (direction == TrackDirection.FORWARD) clip.timelineEndMs else clip.timelineStartMs
                val stepMs = maxOf(100L, TimecodeUtil.frameDurationMs(state.project.settings.fps) * 4)
                val keys = AdvancedTrackingEngine.trackPlanarSequence(
                    plane = plane,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    stepMs = stepMs,
                    direction = direction,
                    frameLoader = { t -> renderEngine.extractClipSourceFrame(state.project, clip, t, 240) },
                    onProgress = { p -> _uiState.update { it.copy(advancedTrackProgress = p) } },
                )
                if (keys.isNotEmpty()) {
                    updatePlanarTrack(planeId) { it.copy(keyframes = keys) }
                    val lost = keys.count { it.lostTrack }
                    showStatus("Planar tracked ${keys.size} key(s)" + if (lost > 0) " ($lost lost)" else "")
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = false)) }
            }
        }
    }

    fun exportPlanarJson(planeId: String) {
        val state = _uiState.value
        val plane = state.project.planarTracks.firstOrNull { it.id == planeId } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val out = renderEngine.getExportFile(state.project.id, "corner_pin_${plane.name.replace(" ", "_")}.json")
            AdvancedTrackingEngine.exportPlanarCornerPinJson(plane, out)
            showStatus("Exported ${out.name}")
        }
    }

    // Steps 23 & 24: Camera Tracking & 3D Camera Solve
    fun updateCameraTrackSettings(updater: (CameraTrackSettings) -> CameraTrackSettings) {
        mutateProject(recordUndo = false) { it.copy(cameraTrackSettings = updater(it.cameraTrackSettings)) }
    }

    fun runCameraSolve() {
        val state = _uiState.value
        val clip = activeTrackingClip() ?: run { showStatus("Select or place a video clip for camera solve"); return }
        advancedTrackJob?.cancel()
        advancedTrackJob = viewModelScope.launch {
            try {
                val stepMs = maxOf(100L, TimecodeUtil.frameDurationMs(state.project.settings.fps) * 4)
                val solve = AdvancedTrackingEngine.solveCameraMotion(
                    settings = state.project.cameraTrackSettings,
                    frameWidth = state.project.settings.width,
                    frameHeight = state.project.settings.height,
                    startTimeMs = clip.timelineStartMs,
                    endTimeMs = clip.timelineEndMs,
                    stepMs = stepMs,
                    frameLoader = { t -> renderEngine.extractClipSourceFrame(state.project, clip, t, 240) },
                    onProgress = { p -> _uiState.update { it.copy(advancedTrackProgress = p) } },
                )
                mutateProject { it.copy(cameraSolve = solve) }
                showStatus("Camera solve: ${solve.qualityLabel}")
            } catch (_: CancellationException) {
                _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = false)) }
            }
        }
    }

    fun exportCameraSolveJson() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val out = renderEngine.getExportFile(state.project.id, "camera_solve_${System.currentTimeMillis()}.json")
            AdvancedTrackingEngine.exportCameraSolveJson(state.project.cameraSolve, out)
            showStatus("Exported ${out.name}")
        }
    }

    // Step 25: Object Tracking & Occlusion Recovery
    fun addObjectTrack() {
        val idx = _uiState.value.project.objectTracks.size + 1
        val obj = ObjectTrackModel(name = "Object $idx", clipId = activeTrackingClip()?.id)
        mutateProject { it.copy(objectTracks = it.objectTracks + obj) }
        _uiState.update { it.copy(selectedObjectTrackId = obj.id) }
    }

    fun selectObjectTrack(id: String) = _uiState.update { it.copy(selectedObjectTrackId = id) }

    fun deleteObjectTrack(id: String) {
        mutateProject { it.copy(objectTracks = it.objectTracks.filterNot { o -> o.id == id }) }
        if (_uiState.value.selectedObjectTrackId == id) _uiState.update { it.copy(selectedObjectTrackId = null) }
    }

    fun updateObjectTrack(id: String, updater: (ObjectTrackModel) -> ObjectTrackModel) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(objectTracks = proj.objectTracks.map { if (it.id == id) updater(it) else it })
        }
    }

    fun moveObjectTrackCenter(id: String, normX: Float, normY: Float) {
        val tMs = _uiState.value.project.playheadMs
        updateObjectTrack(id) { obj ->
            val curr = AdvancedTrackingEngine.evaluateObjectAt(obj, tMs)
            val kf = curr.copy(timeMs = tMs, centerX = normX, centerY = normY, occluded = false, manualCorrection = true, confidence = 1f)
            val next = (obj.keyframes.filterNot { kotlin.math.abs(it.timeMs - tMs) < 60L } + kf).sortedBy { it.timeMs }
            if (obj.keyframes.isEmpty()) obj.copy(initialCenterX = normX, initialCenterY = normY, keyframes = next)
            else obj.copy(keyframes = next)
        }
    }

    fun runObjectTracking(objId: String, direction: TrackDirection) {
        val state = _uiState.value
        val clip = activeTrackingClip() ?: run { showStatus("Select a clip first"); return }
        val obj = state.project.objectTracks.firstOrNull { it.id == objId } ?: return
        advancedTrackJob?.cancel()
        advancedTrackJob = viewModelScope.launch {
            try {
                val startMs = state.project.playheadMs.coerceIn(clip.timelineStartMs, clip.timelineEndMs)
                val endMs = if (direction == TrackDirection.FORWARD) clip.timelineEndMs else clip.timelineStartMs
                val stepMs = maxOf(100L, TimecodeUtil.frameDurationMs(state.project.settings.fps) * 4)
                val keys = AdvancedTrackingEngine.trackObjectSequence(
                    obj = obj,
                    startTimeMs = startMs,
                    endTimeMs = endMs,
                    stepMs = stepMs,
                    direction = direction,
                    frameLoader = { t -> renderEngine.extractClipSourceFrame(state.project, clip, t, 224) },
                    onProgress = { p -> _uiState.update { it.copy(advancedTrackProgress = p) } },
                )
                if (keys.isNotEmpty()) {
                    updateObjectTrack(objId) { it.copy(keyframes = keys) }
                    val occ = keys.count { it.occluded }
                    showStatus("Object tracked ${keys.size} key(s)" + if (occ > 0) " ($occ occluded)" else "")
                }
            } catch (_: CancellationException) {
                _uiState.update { it.copy(advancedTrackProgress = AdvancedTrackProgress(active = false)) }
            }
        }
    }

    fun applyObjectTrackToMask(objId: String) {
        val state = _uiState.value
        val obj = state.project.objectTracks.firstOrNull { it.id == objId } ?: return
        val clip = state.primarySelectedClip ?: run { showStatus("Select a clip first"); return }
        val mask = clip.masks.firstOrNull() ?: run { showStatus("Add a mask to the clip first"); return }
        if (obj.keyframes.isEmpty()) { showStatus("Track the object first"); return }
        val keys = obj.keyframes.map { ok ->
            MaskKeyframe(
                timeMs = ok.timeMs,
                points = mask.points,
                featherPx = mask.featherPx,
                expansionPx = mask.expansionPx,
                opacity = mask.opacity,
                trackedOffsetX = ok.centerX - obj.initialCenterX,
                trackedOffsetY = ok.centerY - obj.initialCenterY,
                trackedScale = ok.scale,
                trackedRotationDeg = ok.rotationDeg,
                confidence = ok.confidence,
            )
        }
        updateMask(clip.id, mask.id) { it.copy(keyframes = keys) }
        showStatus("Linked ${obj.name} to ${mask.name}")
    }

    // Steps 26–30: Particle, Fire, Smoke, Rain, Snow, Sparks/Electric Arcs
    fun addParticleLayer(kind: ParticleSystemKind) {
        val idx = _uiState.value.project.particleLayers.size + 1
        val layer = ParticleLayerModel.preset(kind, idx)
        mutateProject { it.copy(particleLayers = it.particleLayers + layer) }
        _uiState.update { it.copy(selectedParticleLayerId = layer.id, workspaceMode = WorkspaceMode.PARTICLES) }
        showStatus("Added ${layer.name} (${kind.simNote})")
    }

    fun selectParticleLayer(id: String) = _uiState.update { it.copy(selectedParticleLayerId = id) }

    fun deleteParticleLayer(id: String) {
        mutateProject { it.copy(particleLayers = it.particleLayers.filterNot { p -> p.id == id }) }
        if (_uiState.value.selectedParticleLayerId == id) _uiState.update { it.copy(selectedParticleLayerId = null) }
    }

    fun updateParticleLayer(id: String, updater: (ParticleLayerModel) -> ParticleLayerModel) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(particleLayers = proj.particleLayers.map { if (it.id == id) updater(it) else it })
        }
    }

    fun moveParticleEmitter(id: String, normX: Float, normY: Float) {
        updateParticleLayer(id) { it.copy(emitterX = normX, emitterY = normY, followTrackId = null) }
    }

    // ─── STEPS 31–35: FLUID, RIGID BODY, DESTRUCTION & ENV FX ────────

    fun updateFluidSim(updater: (FluidSimModel) -> FluidSimModel) {
        mutateProject(recordUndo = false) { it.copy(fluidSim = updater(it.fluidSim)) }
        refreshCompositePreview()
    }

    fun addRigidBody(shape: RigidShapeType) {
        val idx = _uiState.value.project.rigidBodies.size + 1
        val palette = listOf(0xFFF59E0BL, 0xFF38BDF8L, 0xFF22C55EL, 0xFFFB7185L)
        val body = RigidBodyModel(
            name = "${shape.label} $idx",
            shape = shape,
            startX = (0.35f + (idx % 4) * 0.1f).coerceAtMost(0.85f),
            colorHex = palette[(idx - 1) % palette.size],
        )
        mutateProject { it.copy(rigidBodies = it.rigidBodies + body) }
        _uiState.update { it.copy(selectedRigidBodyId = body.id) }
        refreshCompositePreview()
    }

    fun selectRigidBody(id: String) = _uiState.update { it.copy(selectedRigidBodyId = id) }

    fun deleteRigidBody(id: String) {
        mutateProject { it.copy(rigidBodies = it.rigidBodies.filterNot { b -> b.id == id }) }
        if (_uiState.value.selectedRigidBodyId == id) _uiState.update { it.copy(selectedRigidBodyId = null) }
        refreshCompositePreview()
    }

    fun updateRigidBody(id: String, updater: (RigidBodyModel) -> RigidBodyModel) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(rigidBodies = proj.rigidBodies.map { if (it.id == id) updater(it) else it })
        }
        refreshCompositePreview()
    }

    fun updateDestruction(updater: (DestructionSimModel) -> DestructionSimModel) {
        mutateProject(recordUndo = false) { it.copy(destruction = updater(it.destruction)) }
        refreshCompositePreview()
    }

    fun updateEnvironmentFx(updater: (EnvironmentFxModel) -> EnvironmentFxModel) {
        mutateProject(recordUndo = false) { it.copy(environmentFx = updater(it.environmentFx)) }
        refreshCompositePreview()
    }

    // ─── STEPS 36–40: POLYFORGE, 3D IMPORT, CAMERA & LIGHTING ────────

    fun importAndParse3DAsset(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val contentResolver = getApplication<Application>().contentResolver
            val name = runCatching {
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: (uri.lastPathSegment ?: "model.obj")
            val ext = name.substringAfterLast('.', "").lowercase()
            val bytes = runCatching { contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            if (bytes == null) {
                showStatus("Failed to read 3D file '$name'")
                return@launch
            }
            val meta = Mesh3DAndPolyforgeEngine.parseModelBytes(
                assetId = java.util.UUID.randomUUID().toString(),
                name = name,
                extension = ext,
                bytes = bytes,
            )
            mutateProject { it.copy(imported3DMetas = it.imported3DMetas + meta) }
            val msg = if (meta.valid) "Parsed ${meta.format}: ${meta.vertexCount} verts, ${meta.faceCount} faces" else (meta.warning ?: "3D parse failed")
            showStatus(msg)
            refreshCompositePreview()
        }
    }

    fun exportPolyforgeManifestToUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val p = _uiState.value.project
            val manifest = PolyforgeExchangeManifest(
                projectName = p.name,
                models = p.imported3DMetas,
                camera = p.virtualCamera,
                lights = p.sceneLights,
            )
            val json = Mesh3DAndPolyforgeEngine.exportPolyforgeManifest(manifest)
            runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: error("Could not open output stream")
            }.onSuccess { showStatus("Exported Polyforge v1 manifest") }
                .onFailure { showStatus("Manifest export failed: ${it.message}") }
        }
    }

    fun importPolyforgeManifestFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull() ?: run { showStatus("Failed to read manifest"); return@launch }
            Mesh3DAndPolyforgeEngine.importPolyforgeManifest(text).onSuccess { m ->
                mutateProject {
                    it.copy(
                        imported3DMetas = (it.imported3DMetas + m.models).distinctBy { d -> d.assetId },
                        virtualCamera = m.camera,
                        sceneLights = if (m.lights.isNotEmpty()) m.lights else it.sceneLights,
                    )
                }
                showStatus("Imported Polyforge manifest (${m.models.size} model(s))")
                refreshCompositePreview()
            }.onFailure { showStatus("Invalid manifest: ${it.message}") }
        }
    }

    fun updateVirtualCamera(updater: (VirtualCameraModel) -> VirtualCameraModel) {
        mutateProject(recordUndo = false) { it.copy(virtualCamera = updater(it.virtualCamera)) }
        refreshCompositePreview()
    }

    fun saveVirtualCameraKeyframe() {
        val tMs = _uiState.value.project.playheadMs
        mutateProject { proj ->
            val cam = proj.virtualCamera
            val kf = VirtualCameraKeyframe(tMs, cam.pos, cam.rotDeg, cam.focalMm)
            val next = (cam.keyframes.filterNot { kotlin.math.abs(it.timeMs - tMs) < 50L } + kf).sortedBy { it.timeMs }
            proj.copy(virtualCamera = cam.copy(keyframes = next))
        }
        showStatus("Saved camera keyframe at ${TimecodeUtil.formatShort(tMs)}")
    }

    fun clearVirtualCameraKeyframes() {
        mutateProject { it.copy(virtualCamera = it.virtualCamera.copy(keyframes = emptyList())) }
    }

    fun addSceneLight(type: LightType) {
        val idx = _uiState.value.project.sceneLights.size + 1
        val light = SceneLightModel(name = "${type.label} $idx", type = type)
        mutateProject { it.copy(sceneLights = it.sceneLights + light) }
        _uiState.update { it.copy(selectedLightId = light.id) }
        refreshCompositePreview()
    }

    fun selectSceneLight(id: String) = _uiState.update { it.copy(selectedLightId = id) }

    fun deleteSceneLight(id: String) {
        mutateProject { it.copy(sceneLights = it.sceneLights.filterNot { l -> l.id == id }) }
        if (_uiState.value.selectedLightId == id) _uiState.update { it.copy(selectedLightId = null) }
        refreshCompositePreview()
    }

    fun updateSceneLight(id: String, updater: (SceneLightModel) -> SceneLightModel) {
        mutateProject(recordUndo = false) { proj ->
            proj.copy(sceneLights = proj.sceneLights.map { if (it.id == id) updater(it) else it })
        }
        refreshCompositePreview()
    }

    fun setPerformanceMode(mode: PerformanceMode) {
        mutateProject(recordUndo = false) { it.copy(performanceMode = mode) }
        showStatus("Preview mode: ${mode.label}")
        refreshCompositePreview()
    }

    // ─── STEPS 41–45: COLOR GRADING, .CUBE LUT & LENS FX ─────────────

    fun updateColorGrading(updater: (ColorGradingSettings) -> ColorGradingSettings) {
        mutateProject(recordUndo = false) { it.copy(colorGrading = updater(it.colorGrading)) }
        refreshCompositePreview()
    }

    fun importCubeLutFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val contentResolver = getApplication<Application>().contentResolver
            val name = runCatching {
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull() ?: "custom.cube"
            val text = runCatching { contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            if (text == null || com.example.engine.ColorLensCompositorEngine.parseCubeLut(text) == null) {
                showStatus("Invalid or unreadable .cube LUT file")
                return@launch
            }
            val lutDir = File(projectRepo.ensureProjectFolders(_uiState.value.project.id), "cache/luts").apply { mkdirs() }
            val safeFile = File(lutDir, name.replace(Regex("[^A-Za-z0-9._-]"), "_"))
            safeFile.writeText(text, Charsets.UTF_8)
            updateColorGrading { it.copy(enabled = true, lutPath = safeFile.absolutePath, lutName = name, lutStrength = 1f) }
            showStatus("Loaded LUT '$name'")
        }
    }

    fun clearCubeLut() {
        updateColorGrading { it.copy(lutPath = null, lutName = null) }
        showStatus("Cleared .cube LUT")
    }

    fun updateLensFx(updater: (LensFxSettings) -> LensFxSettings) {
        mutateProject(recordUndo = false) { it.copy(lensFx = updater(it.lensFx)) }
        refreshCompositePreview()
    }

    // ─── STEPS 46–49: GPU PROBE, RENDER QUEUE, MP4 EXPORT & BACKUP ───

    fun probeGpuCapabilities() {
        viewModelScope.launch(Dispatchers.Default) {
            val report = VideoExportAndBackupEngine.probeGpuCapabilities()
            _uiState.update { it.copy(gpuCapabilities = report) }
        }
    }

    fun setRenderBackend(backend: RenderBackend) {
        mutateProject(recordUndo = false) { it.copy(renderBackend = backend) }
        showStatus("Render backend: ${backend.label}")
    }

    fun enqueueRenderJob(
        codec: ExportCodec,
        resolution: ExportResolution,
        fps: Int,
        bitrateMbps: Int,
        priority: JobPriority,
    ) {
        val p = _uiState.value.project
        val safeName = p.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "nexora" }
        val job = RenderJobModel(
            projectId = p.id,
            projectName = p.name,
            outputName = "${safeName}_${resolution.label}_${fps}fps_${System.currentTimeMillis() % 10000}.mp4",
            codec = codec,
            resolution = resolution,
            fps = fps,
            bitrateMbps = bitrateMbps,
            durationMs = p.durationMs.coerceIn(1000L, 120_000L),
            backend = p.renderBackend,
            priority = priority,
        )
        _uiState.update {
            it.copy(renderQueue = VideoExportAndBackupEngine.sortQueueByPriority(it.renderQueue + job))
        }
        showStatus("Queued ${job.outputName}")
    }

    fun startNextQueuedRenderJob() {
        if (exportJob?.isActive == true) {
            showStatus("Another export job is already running")
            return
        }
        val next = VideoExportAndBackupEngine.sortQueueByPriority(
            _uiState.value.renderQueue.filter { it.status == RenderJobStatus.QUEUED }
        ).firstOrNull()
        if (next == null) {
            showStatus("No queued jobs ready to run")
            return
        }
        pausePlayback()
        exportPausedFlag = false
        _uiState.update { state ->
            state.copy(
                exportPaused = false,
                renderQueue = state.renderQueue.map { if (it.id == next.id) it.copy(status = RenderJobStatus.RUNNING, progress = 0f, errorMessage = null) else it },
            )
        }
        exportJob = viewModelScope.launch {
            val res = try {
                VideoExportAndBackupEngine.exportProjectToMp4(
                    project = _uiState.value.project,
                    job = next,
                    renderEngine = renderEngine,
                    isPaused = { exportPausedFlag },
                    onProgress = { prog ->
                        _uiState.update { st ->
                            st.copy(renderQueue = st.renderQueue.map { if (it.id == next.id) it.copy(progress = prog) else it })
                        }
                    },
                )
            } catch (_: CancellationException) {
                _uiState.update { st ->
                    st.copy(renderQueue = st.renderQueue.map { if (it.id == next.id) it.copy(status = RenderJobStatus.CANCELLED) else it })
                }
                showStatus("Render cancelled")
                return@launch
            }
            res.onSuccess { outPath ->
                _uiState.update { st ->
                    st.copy(renderQueue = st.renderQueue.map { if (it.id == next.id) it.copy(status = RenderJobStatus.DONE, progress = 1f, outputPath = outPath) else it })
                }
                showStatus("Exported MP4: ${outPath.substringAfterLast('/')}")
            }.onFailure { err ->
                _uiState.update { st ->
                    st.copy(renderQueue = st.renderQueue.map { if (it.id == next.id) it.copy(status = RenderJobStatus.FAILED, errorMessage = err.message ?: "Export failed") else it })
                }
                showStatus("Export failed: ${err.message}")
            }
        }
    }

    fun togglePauseExportJob() {
        if (exportJob?.isActive != true) return
        exportPausedFlag = !exportPausedFlag
        val paused = exportPausedFlag
        _uiState.update { st ->
            st.copy(
                exportPaused = paused,
                renderQueue = st.renderQueue.map {
                    if (it.status == RenderJobStatus.RUNNING || it.status == RenderJobStatus.PAUSED) {
                        it.copy(status = if (paused) RenderJobStatus.PAUSED else RenderJobStatus.RUNNING)
                    } else it
                },
            )
        }
    }

    fun cancelRenderJob(jobId: String) {
        val target = _uiState.value.renderQueue.firstOrNull { it.id == jobId } ?: return
        if (target.status == RenderJobStatus.RUNNING || target.status == RenderJobStatus.PAUSED) {
            exportPausedFlag = false
            exportJob?.cancel()
            exportJob = null
        }
        _uiState.update { st ->
            st.copy(
                exportPaused = false,
                renderQueue = st.renderQueue.map { if (it.id == jobId) it.copy(status = RenderJobStatus.CANCELLED) else it },
            )
        }
    }

    private fun backupDirFor(projectId: String): File =
        File(projectRepo.ensureProjectFolders(projectId), "backups")

    fun refreshBackupsList() {
        val pid = _uiState.value.project.id
        viewModelScope.launch(Dispatchers.IO) {
            val list = VideoExportAndBackupEngine.listBackups(backupDirFor(pid))
            _uiState.update { it.copy(backups = list) }
        }
    }

    fun createBackupNow() {
        val proj = _uiState.value.project
        viewModelScope.launch(Dispatchers.IO) {
            val json = projectRepo.serialize(proj)
            val rec = VideoExportAndBackupEngine.createBackupSnapshot(proj, json, backupDirFor(proj.id))
            refreshBackupsList()
            showStatus("Backup saved: ${rec.filename}")
        }
    }

    fun restoreBackup(record: BackupRecord) {
        viewModelScope.launch {
            VideoExportAndBackupEngine.restoreBackup(File(record.path), projectRepo)
                .onSuccess { restored ->
                    undoStack.clear()
                    _uiState.update { it.copy(project = restored, isDirty = false, lastSavedLabel = "Restored") }
                    showStatus("Restored backup '${record.filename}'")
                }
                .onFailure { showStatus("Restore failed: ${it.message}") }
        }
    }

    fun runAssetHealthAudit() {
        val proj = _uiState.value.project
        viewModelScope.launch(Dispatchers.IO) {
            val issues = VideoExportAndBackupEngine.auditAssetHealth(getApplication(), proj)
            _uiState.update { it.copy(assetHealthIssues = issues) }
            showStatus(if (issues.isEmpty()) "Asset health OK (0 issues)" else "Found ${issues.size} asset issue(s)")
        }
    }

    fun exportArchiveZip() {
        val proj = _uiState.value.project
        viewModelScope.launch(Dispatchers.IO) {
            val json = projectRepo.serialize(proj)
            val safeName = proj.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
            val outZip = renderEngine.getExportFile(proj.id, "${safeName}.nxarchive")
            val localFiles = proj.assets.mapNotNull { asset ->
                val uri = runCatching { Uri.parse(asset.uriString) }.getOrNull()
                if (uri?.scheme == "file") File(uri.path ?: "").takeIf { it.exists() } else null
            }
            VideoExportAndBackupEngine.exportProjectArchiveZip(json, localFiles, outZip)
                .onSuccess { showStatus("Exported ${it.name} (${it.length() / 1024}KB)") }
                .onFailure { showStatus("Archive failed: ${it.message}") }
        }
    }

    fun clearLogs() = NexoraLogger.clear()

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        importJob?.cancel()
        autosaveJob?.cancel()
        compositeJob?.cancel()
        segmentationJob?.cancel()
        trackingJob?.cancel()
        advancedTrackJob?.cancel()
        exportJob?.cancel()
        segmentationEngine.close()
        videoEngine.release()
        audioEngine.release()
    }
}
