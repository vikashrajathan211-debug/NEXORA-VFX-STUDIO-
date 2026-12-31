package com.example.core

import com.squareup.moshi.JsonClass
import java.util.UUID

// ─── STEP 31: FLUID SIMULATION (2D SHALLOW-WATER HEIGHTFIELD) ─────────

@JsonClass(generateAdapter = true)
data class FluidSimModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Fluid 1",
    val enabled: Boolean = false,
    val viscosity: Float = 0.25f,
    val density: Float = 1.0f,
    val gravity: Float = 0.9f,
    val flowX: Float = 0.15f,
    val splashStrength: Float = 0.65f,
    val waveSpeed: Float = 0.45f,
    val surfaceY: Float = 0.72f,
    val colorHex: Long = 0xFF0EA5E9L,
    val opacity: Float = 0.72f,
    val resolutionPreset: SimQualityPreset = SimQualityPreset.MEDIUM,
)

// ─── STEP 32: RIGID BODY PHYSICS ──────────────────────────────────────

enum class RigidShapeType(val label: String) {
    BOX("Box"),
    SPHERE("Sphere"),
}

@JsonClass(generateAdapter = true)
data class RigidBodyModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Body 1",
    val shape: RigidShapeType = RigidShapeType.BOX,
    val enabled: Boolean = true,
    val mass: Float = 1.5f,
    val startX: Float = 0.5f,
    val startY: Float = 0.22f,
    val velX: Float = 0.08f,
    val velY: Float = 0f,
    val sizeNorm: Float = 0.075f,
    val rotationDeg: Float = 0f,
    val angularVelDeg: Float = 25f,
    val friction: Float = 0.35f,
    val restitution: Float = 0.55f,
    val gravity: Float = 0.85f,
    val floorY: Float = 0.88f,
    val colorHex: Long = 0xFFF59E0BL,
)

// ─── STEPS 33 & 34: DESTRUCTION, FRACTURE & DEBRIS ───────────────────

@JsonClass(generateAdapter = true)
data class DestructionSimModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Shatter 1",
    val enabled: Boolean = false,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.48f,
    val widthNorm: Float = 0.26f,
    val heightNorm: Float = 0.22f,
    val triggerTimeMs: Long = 500L,
    val strength: Float = 0.7f,
    val explosionImpulse: Float = 0.65f,
    val fragmentCount: Int = 18,
    val dustAmount: Float = 0.55f,
    val gravity: Float = 0.92f,
    val bounce: Float = 0.42f,
    val debrisSizeScale: Float = 1.0f,
    val lifetimeSec: Float = 3.2f,
    val colorHex: Long = 0xFF94A3B8L,
    val seed: Int = 101,
)

// ─── STEP 35: PROCEDURAL ENVIRONMENT FX ───────────────────────────────

@JsonClass(generateAdapter = true)
data class EnvironmentFxModel(
    val enabled: Boolean = false,
    val fogDensity: Float = 0.28f,
    val fogColorHex: Long = 0xFF94A3B8L,
    val hazeAmount: Float = 0.22f,
    val dustCount: Int = 45,
    val windX: Float = 0.14f,
    val cloudDensity: Float = 0.35f,
    val cloudSpeed: Float = 0.18f,
)

// ─── STEP 36 & 37: 3D MODEL METADATA & POLYFORGE 3D INTEGRATION ──────

@JsonClass(generateAdapter = true)
data class Parsed3DModelMeta(
    val assetId: String,
    val name: String,
    val format: String,
    val vertexCount: Int = 0,
    val faceCount: Int = 0,
    val hasNormals: Boolean = false,
    val materialCount: Int = 0,
    val textureRefs: List<String> = emptyList(),
    val boundsMin: Vec3 = Vec3(),
    val boundsMax: Vec3 = Vec3(),
    val valid: Boolean = false,
    val warning: String? = null,
)

@JsonClass(generateAdapter = true)
data class PolyforgeExchangeManifest(
    val schemaVersion: String = "polyforge.exchange.v1",
    val sourceApp: String = "Nexora VFX Studio",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val projectName: String = "",
    val models: List<Parsed3DModelMeta> = emptyList(),
    val camera: VirtualCameraModel = VirtualCameraModel(),
    val lights: List<SceneLightModel> = emptyList(),
    val notes: String = "Versioned JSON exchange manifest; direct IPC requires Polyforge 3D companion receiver.",
)

// ─── STEP 38: VIRTUAL 3D CAMERA ───────────────────────────────────────

@JsonClass(generateAdapter = true)
data class VirtualCameraKeyframe(
    val timeMs: Long,
    val pos: Vec3 = Vec3(0f, 0f, -5f),
    val rotDeg: Vec3 = Vec3(0f, 0f, 0f),
    val focalMm: Float = 35f,
)

@JsonClass(generateAdapter = true)
data class VirtualCameraModel(
    val enabled: Boolean = false,
    val pos: Vec3 = Vec3(0f, 0.4f, -5.0f),
    val rotDeg: Vec3 = Vec3(4f, 0f, 0f),
    val focalMm: Float = 35f,
    val sensorWidthMm: Float = 36f,
    val focusDistance: Float = 5.0f,
    val apertureF: Float = 2.8f,
    val followCameraSolve: Boolean = false,
    val keyframes: List<VirtualCameraKeyframe> = emptyList(),
)

// ─── STEP 39: LIGHTING & SHADOW INTEGRATION ───────────────────────────

enum class LightType(val label: String) {
    AMBIENT("Ambient"),
    DIRECTIONAL("Dir"),
    POINT("Point"),
    SPOT("Spot"),
}

@JsonClass(generateAdapter = true)
data class SceneLightModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Key Light",
    val type: LightType = LightType.DIRECTIONAL,
    val enabled: Boolean = true,
    val pos: Vec3 = Vec3(2.5f, -3.0f, -2.5f),
    val colorHex: Long = 0xFFFFF4E0L,
    val intensity: Float = 1.0f,
    val castShadows: Boolean = true,
    val shadowSoftness: Float = 0.45f,
    val spotConeDeg: Float = 40f,
)

// ─── STEP 40: REAL-TIME CGI PERFORMANCE MODE ──────────────────────────

enum class PerformanceMode(val label: String, val previewScale: Float) {
    BALANCED("Balanced", 0.65f),
    HIGH_QUALITY("Quality", 1.0f),
    BATTERY_SAVER("Eco", 0.40f),
}

// ─── STEPS 41–45: COLOR GRADING, LENS FX, DOF, MOTION BLUR, COMP ─────

enum class ColorPreset(val label: String) {
    NEUTRAL("Neutral"),
    TEAL_ORANGE("Teal/Org"),
    NOIR("Noir"),
    WARM_CINEMA("Warm"),
    COLD_SCIFI("Sci-Fi"),
    VINTAGE("Vintage"),
}

@JsonClass(generateAdapter = true)
data class ColorGradingSettings(
    val enabled: Boolean = false,
    val preset: ColorPreset = ColorPreset.NEUTRAL,
    // Lift (shadows), Gamma (midtones), Gain (highlights) per-channel offsets/multipliers
    val liftR: Float = 0f, val liftG: Float = 0f, val liftB: Float = 0f,
    val gammaR: Float = 1f, val gammaG: Float = 1f, val gammaB: Float = 1f,
    val gainR: Float = 1f, val gainG: Float = 1f, val gainB: Float = 1f,
    val exposure: Float = 0f,       // -2..2 EV
    val contrast: Float = 1f,       // 0.4..2.0
    val saturation: Float = 1f,     // 0..2.0
    val temperature: Float = 0f,    // -1..1 (cool..warm)
    val tint: Float = 0f,           // -1..1 (green..magenta)
    val lutPath: String? = null,
    val lutName: String? = null,
    val lutStrength: Float = 1f,
)

@JsonClass(generateAdapter = true)
data class LensFxSettings(
    val enabled: Boolean = false,
    val bloom: Float = 0f,                // 0..1
    val bloomThreshold: Float = 0.72f,    // 0.3..0.98
    val glare: Float = 0f,                // 0..1
    val flareIntensity: Float = 0f,       // 0..1
    val flareX: Float = 0.72f,
    val flareY: Float = 0.25f,
    val chromaticAberration: Float = 0f,  // 0..1
    val vignette: Float = 0f,             // 0..1
    val distortion: Float = 0f,           // -0.4..0.4 (barrel/pincushion)
    // Step 43: Depth of Field & Motion Blur
    val dofEnabled: Boolean = false,
    val dofFocusDist: Float = 0.5f,       // 0..1 normalized radial/depth focus
    val dofBlurStrength: Float = 0f,      // 0..1
    val motionBlur: Float = 0f,           // 0..1
    // Steps 44–45: Compositing & Green-screen/CGI match
    val sharpen: Float = 0f,              // 0..1
    val lightWrap: Float = 0f,            // 0..1
    val edgeRefine: Float = 0f,           // 0..1
    val matchStrength: Float = 0f,        // 0..1
)

// ─── STEPS 46–48: GPU BACKEND, RENDER QUEUE & VIDEO EXPORT ────────────

enum class RenderBackend(val label: String) {
    AUTO_GPU("GPU Auto"),
    CPU_SAFE("CPU Safe"),
}

enum class ExportCodec(val label: String, val mimeType: String) {
    H264("H.264", "video/avc"),
    H265("H.265/HEVC", "video/hevc"),
}

enum class ExportResolution(val label: String, val maxLongEdge: Int) {
    RES_720P("720p", 1280),
    RES_1080P("1080p", 1920),
    RES_4K("4K", 3840),
}

enum class JobPriority(val label: String, val rank: Int) {
    HIGH("High", 0),
    NORMAL("Norm", 1),
    LOW("Low", 2),
}

enum class RenderJobStatus(val label: String) {
    QUEUED("Queued"),
    RUNNING("Running"),
    PAUSED("Paused"),
    DONE("Done"),
    FAILED("Failed"),
    CANCELLED("Cancelled"),
}

@JsonClass(generateAdapter = true)
data class RenderJobModel(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val projectName: String,
    val outputName: String,
    val codec: ExportCodec = ExportCodec.H264,
    val resolution: ExportResolution = ExportResolution.RES_720P,
    val fps: Int = 30,
    val bitrateMbps: Int = 8,
    val durationMs: Long = 3000L,
    val backend: RenderBackend = RenderBackend.AUTO_GPU,
    val priority: JobPriority = JobPriority.NORMAL,
    val status: RenderJobStatus = RenderJobStatus.QUEUED,
    val progress: Float = 0f,
    val outputPath: String? = null,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

data class GpuCapabilityReport(
    val glVersion: String = "Unknown",
    val rendererName: String = "Software",
    val maxTextureSize: Int = 2048,
    val supportsH264Encode: Boolean = true,
    val supportsH265Encode: Boolean = false,
    val recommendedBackend: RenderBackend = RenderBackend.CPU_SAFE,
)

// ─── STEP 49: BACKUP & ASSET HEALTH ───────────────────────────────────

@JsonClass(generateAdapter = true)
data class BackupRecord(
    val id: String = UUID.randomUUID().toString(),
    val filename: String,
    val path: String,
    val createdAtMs: Long,
    val sizeBytes: Long,
)

data class AssetHealthIssue(
    val assetId: String,
    val assetName: String,
    val reason: String,
)
