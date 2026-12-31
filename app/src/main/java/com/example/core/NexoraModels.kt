package com.example.core

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class AspectRatioPreset(val label: String, val ratioWidth: Float, val ratioHeight: Float, val defaultW: Int, val defaultH: Int) {
    RATIO_16_9("16:9", 16f, 9f, 1920, 1080),
    RATIO_9_16("9:16", 9f, 16f, 1080, 1920),
    RATIO_1_1("1:1", 1f, 1f, 1080, 1080),
    RATIO_4_3("4:3", 4f, 3f, 1440, 1080),
}

enum class FrameRatePreset(val fps: Int, val label: String) {
    FPS_24(24, "24 fps"),
    FPS_25(25, "25 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps"),
}

enum class PreviewQuality(val label: String, val scaleFactor: Float) {
    FULL("FULL", 1.0f),
    HALF("1/2", 0.5f),
    QUARTER("1/4", 0.25f),
}

enum class MediaType(val label: String, val shortCode: String) {
    VIDEO("Video", "VID"),
    IMAGE("Image", "IMG"),
    AUDIO("Audio", "AUD"),
    MODEL_3D("3D Asset", "3D"),
    UNSUPPORTED("Unsupported", "ERR"),
}

enum class MediaSortMode(val label: String) {
    NAME("Name"),
    DATE("Date Added"),
    TYPE("Type"),
    DURATION("Duration"),
    SIZE("Size"),
}

enum class TrackType(val label: String, val prefix: String) {
    VIDEO("Video", "V"),
    OVERLAY("Overlay", "O"),
    COMPOSITING("Compositing", "C"),
    AUDIO("Audio", "A"),
}

enum class BlendModeType(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    SOFT_LIGHT("Soft Light"),
    HARD_LIGHT("Hard Light"),
    ADD("Add"),
    DIFFERENCE("Difference"),
    DARKEN("Darken"),
    LIGHTEN("Lighten"),
}

enum class EffectType(
    val label: String,
    val category: String,
    val defaultValue: Float,
    val minValue: Float,
    val maxValue: Float,
    val unit: String,
) {
    BRIGHTNESS("Brightness", "Color", 0f, -1f, 1f, ""),
    CONTRAST("Contrast", "Color", 1f, 0f, 2.5f, "x"),
    SATURATION("Saturation", "Color", 1f, 0f, 2.5f, "x"),
    EXPOSURE("Exposure", "Color", 0f, -2f, 2f, "EV"),
    SEPIA("Sepia Tone", "Stylize", 0f, 0f, 1f, "%"),
    INVERT("Invert", "Stylize", 0f, 0f, 1f, "%"),
    TINT_WARM("Amber Tint", "Color", 0f, 0f, 1f, "%"),
    TINT_CYAN("Cyan Grade", "Color", 0f, 0f, 1f, "%"),
    BLUR("Gaussian Blur", "Blur", 0f, 0f, 24f, "px"),
    VIGNETTE("Vignette", "Optics", 0f, 0f, 1f, "%"),
    SCANLINES("CRT Scanlines", "Retro", 0f, 0f, 1f, "%"),
    LETTERBOX("Cinema Bars", "Optics", 0f, 0f, 0.25f, "%"),
}

enum class EditorTool(val label: String, val shortcut: String) {
    SELECT("Select", "V"),
    RAZOR("Razor", "C"),
    TRIM("Trim", "T"),
    HAND("Pan", "H"),
    LAYER("Layer", "L"),
}

enum class LayerKind(val label: String) {
    MEDIA_CLIP("Media"),
    TEXT_OVERLAY("Text"),
    SOLID_COLOR("Solid"),
    ADJUSTMENT("Adjustment"),
    GROUP("Group"),
    MODEL_3D("3D Layer"),
}

enum class InspectorTab(val label: String) {
    PROPERTIES("Props"),
    LAYERS("Layers"),
    EFFECTS("Effects"),
    VFX("VFX"),
}

enum class CompactWorkspaceTab(val label: String) {
    MONITOR("Monitor"),
    MEDIA("Media"),
    TIMELINE("Timeline"),
    INSPECTOR("Inspector"),
}

enum class AppRoute {
    SPLASH,
    HOME,
    CREATE_PROJECT,
    EDITOR,
    ASSET_LIBRARY,
    TEMPLATES,
    ALL_TOOLS,
}

enum class ProjectType(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val defaultWorkspace: WorkspaceMode,
    val defaultAspect: AspectRatioPreset,
    val defaultFps: Int,
    val accentHex: Long,
) {
    VIDEO_EDIT("Video Editing Project", "Video", "Multi-track cutting, audio mix & timeline", WorkspaceMode.EDIT, AspectRatioPreset.RATIO_16_9, 30, 0xFF38BDF8L),
    VFX_COMPOSITING("VFX Compositing Project", "VFX", "Nodes, alpha mattes, keying & masking", WorkspaceMode.NODES, AspectRatioPreset.RATIO_16_9, 24, 0xFFA78BFAL),
    CGI_3D("3D CGI Scene", "3D CGI", "Virtual camera, lights & 3D assets", WorkspaceMode.CGI_3D, AspectRatioPreset.RATIO_16_9, 24, 0xFF2DD4BFL),
    FILM_CINEMATIC("Film / Cinematic Project", "Film", "24fps color grading, lens FX & cinema ratio", WorkspaceMode.GRADE, AspectRatioPreset.RATIO_16_9, 24, 0xFFF59E0BL),
    IMAGE_EDIT("Image Editing Project", "Image", "Single-frame layers, masks & retouch grade", WorkspaceMode.EDIT, AspectRatioPreset.RATIO_1_1, 30, 0xFFE879F9L),
    CUSTOM("Custom Project", "Custom", "Manual resolution, FPS, ratio & canvas", WorkspaceMode.EDIT, AspectRatioPreset.RATIO_16_9, 30, 0xFF22C55EL),
}

enum class ResolutionPreset(val label: String, val maxLongEdge: Int) {
    HD_720("720p", 1280),
    FHD_1080("1080p", 1920),
    UHD_4K("4K", 3840),
}

enum class ProjectSortMode(val label: String) {
    MODIFIED("Recent"),
    NAME("Name"),
    DURATION("Duration"),
    SIZE("Size"),
    TYPE("Type"),
}

@JsonClass(generateAdapter = true)
data class ProjectSettings(
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_16_9,
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Int = 30,
    val sampleRate: Int = 48000,
    val previewQuality: PreviewQuality = PreviewQuality.FULL,
    val backgroundColorHex: Long = 0xFF0E1014L,
)

@JsonClass(generateAdapter = true)
data class MediaAsset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val uriString: String,
    val mimeType: String,
    val extension: String,
    val mediaType: MediaType,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val bitrateBps: Long = 0L,
    val sampleRateHz: Int = 0,
    val channels: Int = 0,
    val fileSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val vertexCount: Int = 0,
    val faceCount: Int = 0,
    val dateAddedMs: Long = System.currentTimeMillis(),
    val isCorrupt: Boolean = false,
    val errorMessage: String? = null,
)

@JsonClass(generateAdapter = true)
data class TransformState(
    val positionX: Float = 0f,   // Normalized offset (-1f..1f of canvas width)
    val positionY: Float = 0f,   // Normalized offset (-1f..1f of canvas height)
    val scaleX: Float = 1f,      // 0.1f..5f
    val scaleY: Float = 1f,      // 0.1f..5f
    val rotationDeg: Float = 0f, // -360..360
    val opacity: Float = 1f,     // 0..1
    val blendMode: BlendModeType = BlendModeType.NORMAL,
)

@JsonClass(generateAdapter = true)
data class EffectNode(
    val id: String = UUID.randomUUID().toString(),
    val type: EffectType,
    val enabled: Boolean = true,
    val intensity: Float = type.defaultValue,
)

@JsonClass(generateAdapter = true)
data class AudioMixSettings(
    val volume: Float = 1f,        // 0f..2f (0%..200%, 1f = 0dB)
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val muted: Boolean = false,
    val solo: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ClipModel(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val assetId: String? = null,
    val name: String,
    val mediaType: MediaType,
    val timelineStartMs: Long,
    val durationMs: Long,
    val sourceInMs: Long = 0L,
    val sourceDurationMs: Long = durationMs,
    val colorTagHex: Long = 0xFF38BDF8L,
    val transform: TransformState = TransformState(),
    val effects: List<EffectNode> = emptyList(),
    val audio: AudioMixSettings = AudioMixSettings(),
    val textContent: String? = null,
    val solidColorHex: Long? = null,
    val locked: Boolean = false,
    val visible: Boolean = true,
    // Stages 11–20 VFX extensions (backward compatible defaults for v1 projects)
    val alphaMode: AlphaMode = AlphaMode.STRAIGHT,
    val blendStrength: Float = 1f,
    val masks: List<MaskModel> = emptyList(),
    val chromaKey: ChromaKeySettings = ChromaKeySettings(),
    val segmentation: SegmentationSettings = SegmentationSettings(),
    val tracking: TrackingSettings = TrackingSettings(),
) {
    val timelineEndMs: Long get() = timelineStartMs + durationMs
    val sourceOutMs: Long get() = sourceInMs + durationMs
}

@JsonClass(generateAdapter = true)
data class TrackModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: TrackType,
    val orderIndex: Int = 0,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val volume: Float = 1f,
    val heightDp: Float = 44f,
)

@JsonClass(generateAdapter = true)
data class LayerModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val kind: LayerKind,
    val linkedClipId: String? = null,
    val parentGroupId: String? = null,
    val zOrder: Int = 0,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val expanded: Boolean = true,
    val transform: TransformState = TransformState(),
    val effects: List<EffectNode> = emptyList(),
    val textContent: String? = null,
    val solidColorHex: Long? = null,
)

@JsonClass(generateAdapter = true)
data class ProjectModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Sequence",
    val projectType: ProjectType = ProjectType.VIDEO_EDIT,
    val thumbnailPath: String? = null,
    val folderPath: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val settings: ProjectSettings = ProjectSettings(),
    val assets: List<MediaAsset> = emptyList(),
    val tracks: List<TrackModel> = defaultTracks(),
    val clips: List<ClipModel> = emptyList(),
    val layers: List<LayerModel> = emptyList(),
    val playheadMs: Long = 0L,
    val nodeGraph: NodeGraph = NodeGraph.defaultGraph(),
    // Stages 21–30 Tracking & Particle VFX extensions (backward compatible defaults for v1/v2 projects)
    val pointTracks: List<PointTrackModel> = emptyList(),
    val planarTracks: List<PlanarTrackModel> = emptyList(),
    val cameraTrackSettings: CameraTrackSettings = CameraTrackSettings(),
    val cameraSolve: CameraSolveResult = CameraSolveResult(),
    val objectTracks: List<ObjectTrackModel> = emptyList(),
    val particleLayers: List<ParticleLayerModel> = emptyList(),
    // Steps 31–50 Physics, 3D/CGI, Color Grading, Lens FX & Render extensions (defaults preserve v1–v3)
    val fluidSim: FluidSimModel = FluidSimModel(),
    val rigidBodies: List<RigidBodyModel> = emptyList(),
    val destruction: DestructionSimModel = DestructionSimModel(),
    val environmentFx: EnvironmentFxModel = EnvironmentFxModel(),
    val virtualCamera: VirtualCameraModel = VirtualCameraModel(),
    val sceneLights: List<SceneLightModel> = listOf(SceneLightModel()),
    val imported3DMetas: List<Parsed3DModelMeta> = emptyList(),
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val colorGrading: ColorGradingSettings = ColorGradingSettings(),
    val lensFx: LensFxSettings = LensFxSettings(),
    val renderBackend: RenderBackend = RenderBackend.AUTO_GPU,
    val schemaVersion: Int = 4,
) {
    val durationMs: Long
        get() = clips.maxOfOrNull { it.timelineEndMs }?.coerceAtLeast(10_000L) ?: 10_000L

    companion object {
        fun defaultTracks(): List<TrackModel> = listOf(
            TrackModel(id = "track_c1", name = "C1 • Comp FX", type = TrackType.COMPOSITING, orderIndex = 0, heightDp = 38f),
            TrackModel(id = "track_o1", name = "O1 • Overlay", type = TrackType.OVERLAY, orderIndex = 1, heightDp = 38f),
            TrackModel(id = "track_v1", name = "V1 • Main Video", type = TrackType.VIDEO, orderIndex = 2, heightDp = 46f),
            TrackModel(id = "track_a1", name = "A1 • Audio Mix", type = TrackType.AUDIO, orderIndex = 3, heightDp = 44f),
        )
    }
}

@JsonClass(generateAdapter = true)
data class ProjectSummary(
    val id: String,
    val name: String,
    val updatedAtMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val aspectRatio: String,
    val clipCount: Int,
    val assetCount: Int,
    val hasRecoverySnapshot: Boolean = false,
    val projectType: ProjectType = ProjectType.VIDEO_EDIT,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
    val folderPath: String = "",
)

@JsonClass(generateAdapter = true)
data class WorkspaceLayoutPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val showMediaPanel: Boolean = true,
    val showInspectorPanel: Boolean = true,
    val showTimelinePanel: Boolean = true,
    val mediaPanelWidthDp: Float = 200f,
    val inspectorPanelWidthDp: Float = 220f,
    val timelineHeightFraction: Float = 0.42f,
    val isBuiltIn: Boolean = false,
) {
    companion object {
        val BUILT_INS = listOf(
            WorkspaceLayoutPreset(
                id = "layout_default",
                name = "Default VFX",
                showMediaPanel = true,
                showInspectorPanel = true,
                showTimelinePanel = true,
                mediaPanelWidthDp = 196f,
                inspectorPanelWidthDp = 216f,
                timelineHeightFraction = 0.42f,
                isBuiltIn = true,
            ),
            WorkspaceLayoutPreset(
                id = "layout_grading",
                name = "Monitor & FX",
                showMediaPanel = false,
                showInspectorPanel = true,
                showTimelinePanel = true,
                mediaPanelWidthDp = 190f,
                inspectorPanelWidthDp = 250f,
                timelineHeightFraction = 0.34f,
                isBuiltIn = true,
            ),
            WorkspaceLayoutPreset(
                id = "layout_timeline",
                name = "Timeline Edit",
                showMediaPanel = true,
                showInspectorPanel = false,
                showTimelinePanel = true,
                mediaPanelWidthDp = 180f,
                inspectorPanelWidthDp = 200f,
                timelineHeightFraction = 0.56f,
                isBuiltIn = true,
            ),
            WorkspaceLayoutPreset(
                id = "layout_screening",
                name = "Cinema Preview",
                showMediaPanel = false,
                showInspectorPanel = false,
                showTimelinePanel = false,
                mediaPanelWidthDp = 196f,
                inspectorPanelWidthDp = 216f,
                timelineHeightFraction = 0.35f,
                isBuiltIn = true,
            ),
            WorkspaceLayoutPreset(
                id = "layout_tracking",
                name = "Tracking Studio",
                showMediaPanel = false,
                showInspectorPanel = true,
                showTimelinePanel = true,
                mediaPanelWidthDp = 160f,
                inspectorPanelWidthDp = 264f,
                timelineHeightFraction = 0.32f,
                isBuiltIn = true,
            ),
            WorkspaceLayoutPreset(
                id = "layout_particles",
                name = "Particle FX",
                showMediaPanel = false,
                showInspectorPanel = true,
                showTimelinePanel = true,
                mediaPanelWidthDp = 160f,
                inspectorPanelWidthDp = 268f,
                timelineHeightFraction = 0.30f,
                isBuiltIn = true,
            ),
        )
    }
}

data class ImportProgressState(
    val active: Boolean = false,
    val currentFileName: String = "",
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val fraction: Float = 0f,
    val errors: List<String> = emptyList(),
)

data class RenderProgressState(
    val active: Boolean = false,
    val statusText: String = "",
    val fraction: Float = 0f,
    val outputPath: String? = null,
    val error: String? = null,
)
