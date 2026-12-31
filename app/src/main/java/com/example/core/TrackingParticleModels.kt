package com.example.core

import com.squareup.moshi.JsonClass
import java.util.UUID

// ─── WORKSPACE MODE (Stages 21–30 dedicated workspaces) ───────────────

enum class WorkspaceMode(val label: String) {
    EDIT("Edit"),
    TRACKING("Track"),
    PARTICLES("FX"),
    SIM("Sim"),
    CGI_3D("3D"),
    GRADE("Grade"),
    NODES("Nodes"),
    EXPORT("Render"),
}

// ─── STEP 21: POINT & MULTI-POINT TRACKING ───────────────────────────

@JsonClass(generateAdapter = true)
data class Point2D(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
)

@JsonClass(generateAdapter = true)
data class DetectedFeature(
    val id: String = UUID.randomUUID().toString(),
    val x: Float,
    val y: Float,
    val score: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class PointTrackSample(
    val timeMs: Long,
    val x: Float,
    val y: Float,
    val confidence: Float = 1f,
    val manualCorrection: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PointTrackModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Pt 1",
    val clipId: String? = null,
    val colorHex: Long = 0xFF00E5FFL,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val patchRadiusPx: Int = 10,
    val searchRadiusPx: Int = 18,
    val samples: List<PointTrackSample> = emptyList(),
    val enabled: Boolean = true,
)

// ─── STEP 22: PLANAR TRACKING & CORNER PIN ───────────────────────────

@JsonClass(generateAdapter = true)
data class PlanarCornerKeyframe(
    val timeMs: Long,
    val topLeft: Point2D,
    val topRight: Point2D,
    val bottomRight: Point2D,
    val bottomLeft: Point2D,
    val confidence: Float = 1f,
    // Row-major 3x3 homography mapping normalized reference quad -> frame quad
    val homography: List<Float> = listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f),
    val lostTrack: Boolean = false,
    val manualCorrection: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class PlanarTrackModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Plane 1",
    val clipId: String? = null,
    val enabled: Boolean = true,
    val refTopLeft: Point2D = Point2D(0.32f, 0.28f),
    val refTopRight: Point2D = Point2D(0.68f, 0.28f),
    val refBottomRight: Point2D = Point2D(0.68f, 0.72f),
    val refBottomLeft: Point2D = Point2D(0.32f, 0.72f),
    val minConfidenceThreshold: Float = 0.42f,
    val screenReplaceAssetId: String? = null,
    val screenReplaceColorHex: Long? = 0xFF1E293BL,
    val screenReplaceText: String? = null,
    val screenReplaceOpacity: Float = 0.9f,
    val keyframes: List<PlanarCornerKeyframe> = emptyList(),
)

// ─── STEP 23 & 24: CAMERA TRACKING & 3D CAMERA SOLVING ───────────────

@JsonClass(generateAdapter = true)
data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class CameraPose3D(
    val timeMs: Long,
    val position: Vec3 = Vec3(),
    val rotationDeg: Vec3 = Vec3(), // pitch, yaw, roll
    val focalLengthPx: Float = 1000f,
    val trackedFeatureCount: Int = 0,
    val residualPx: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class PointCloud3D(
    val id: String = UUID.randomUUID().toString(),
    val position: Vec3,
    val reprojectionErrorPx: Float = 0f,
    val trackLength: Int = 2,
    val inlier: Boolean = true,
)

@JsonClass(generateAdapter = true)
data class GroundPlane3D(
    val valid: Boolean = false,
    val normal: Vec3 = Vec3(0f, 1f, 0f),
    val offsetY: Float = 0f,
    val inlierCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class CameraTrackSettings(
    val maxFeatures: Int = 24,
    val minFeatureScore: Float = 12f,
    val minTrackFrames: Int = 3,
    val sensorWidthMm: Float = 36f,
    val assumeFixedFocal: Boolean = true,
    val manualFocalMm: Float = 35f,
    val smoothingFactor: Float = 0.35f,
)

@JsonClass(generateAdapter = true)
data class CameraSolveResult(
    val solved: Boolean = false,
    val qualityLabel: String = "Unsolved",
    val focalLengthPx: Float = 0f,
    val focalLength35mmEq: Float = 0f,
    val rmseReprojectionPx: Float = 0f,
    val avgTrackedFeatures: Float = 0f,
    val baselineParallax: Float = 0f,
    val cameraPath: List<CameraPose3D> = emptyList(),
    val featureSamples2D: List<Point2D> = emptyList(),
    val pointCloud: List<PointCloud3D> = emptyList(),
    val groundPlane: GroundPlane3D = GroundPlane3D(),
    val warnings: List<String> = emptyList(),
    val solvedAtMs: Long = 0L,
)

// ─── STEP 25: OBJECT TRACKING (BBOX + ROT/SCALE + OCCLUSION) ─────────

@JsonClass(generateAdapter = true)
data class ObjectTrackKeyframe(
    val timeMs: Long,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val boxWidth: Float = 0.22f,
    val boxHeight: Float = 0.28f,
    val rotationDeg: Float = 0f,
    val scale: Float = 1f,
    val confidence: Float = 1f,
    val occluded: Boolean = false,
    val recovered: Boolean = false,
    val manualCorrection: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class ObjectTrackModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Object 1",
    val clipId: String? = null,
    val enabled: Boolean = true,
    val initialCenterX: Float = 0.5f,
    val initialCenterY: Float = 0.5f,
    val initialWidth: Float = 0.22f,
    val initialHeight: Float = 0.28f,
    val trackRotation: Boolean = true,
    val trackScale: Boolean = true,
    val occlusionThreshold: Float = 0.45f,
    val linkedMaskId: String? = null,
    val keyframes: List<ObjectTrackKeyframe> = emptyList(),
)

data class AdvancedTrackProgress(
    val active: Boolean = false,
    val taskLabel: String = "",
    val fraction: Float = 0f,
    val statusText: String = "",
    val error: String? = null,
)

enum class TrackingSubTab(val label: String) {
    POINT("Point"),
    PLANAR("Planar"),
    CAMERA("Cam 3D"),
    OBJECT("Object"),
}

// ─── STEPS 26–30: PARTICLE, FIRE, SMOKE, RAIN/SNOW, SPARKS/ENERGY ────

enum class ParticleSystemKind(val label: String, val accentHex: Long, val simNote: String) {
    GENERIC("Particles", 0xFF38BDF8L, "Euler particle solver"),
    FIRE("Fire", 0xFFF97316L, "Procedural flame + heat warp"),
    SMOKE("Smoke", 0xFF94A3B8L, "2D density advection grid"),
    RAIN("Rain", 0xFF60A5FAL, "Parallax streaks + splash"),
    SNOW("Snow", 0xFFE2E8F0L, "Drift field + turbulence"),
    SPARKS("Sparks/Arc", 0xFFFACC15L, "Ballistic trails + plasma arcs"),
}

enum class EmitterShape(val label: String) {
    POINT("Point"),
    LINE("Line"),
    CIRCLE("Circle"),
    BOX("Box"),
}

enum class SimQualityPreset(val label: String, val countScale: Float, val gridW: Int, val gridH: Int) {
    LOW("Low", 0.5f, 24, 14),
    MEDIUM("Med", 1.0f, 36, 20),
    HIGH("High", 1.5f, 48, 28),
}

@JsonClass(generateAdapter = true)
data class ParticleLayerModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "FX Layer",
    val kind: ParticleSystemKind = ParticleSystemKind.GENERIC,
    val enabled: Boolean = true,
    val visible: Boolean = true,
    val seed: Int = 42,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 30_000L,
    val emitterX: Float = 0.5f,      // Normalized canvas 0..1
    val emitterY: Float = 0.65f,     // Normalized canvas 0..1
    val emitterShape: EmitterShape = EmitterShape.POINT,
    val emitterWidth: Float = 0.25f,
    val emitterHeight: Float = 0.08f,
    val particleCount: Int = 120,
    val emissionRate: Float = 60f,
    val sizePx: Float = 6f,
    val sizeRandomness: Float = 0.45f,
    val speed: Float = 0.28f,
    val directionDeg: Float = -90f,  // -90 = up
    val spreadDeg: Float = 45f,
    val lifetimeSec: Float = 1.6f,
    val gravityX: Float = 0f,
    val gravityY: Float = 0.18f,
    val windX: Float = 0f,
    val windY: Float = 0f,
    val turbulence: Float = 0.18f,
    val damping: Float = 0.08f,
    val collisionEnabled: Boolean = false,
    val collisionPlaneY: Float = 0.90f,
    val collisionBounce: Float = 0.45f,
    val opacity: Float = 0.9f,
    val blendMode: BlendModeType = BlendModeType.SCREEN,
    val quality: SimQualityPreset = SimQualityPreset.MEDIUM,
    val colorStartHex: Long = 0xFF38BDF8L,
    val colorEndHex: Long = 0xFF0EA5E9L,
    // Step 27: Fire parameters
    val flameIntensity: Float = 0.85f,
    val heatDistortion: Float = 0.35f,
    val flameFlicker: Float = 0.6f,
    // Step 28: Smoke parameters
    val smokeDensity: Float = 0.72f,
    val smokeDissipation: Float = 0.35f,
    // Step 29: Rain & Snow parameters
    val weatherDepth: Float = 0.75f,
    val streakLength: Float = 0.045f,
    val splashEnabled: Boolean = true,
    // Step 30: Sparks & Energy parameters
    val trailLength: Float = 0.035f,
    val electricArcCount: Int = 3,
    val electricArcJitter: Float = 0.45f,
    val glowIntensity: Float = 0.75f,
    val followTrackId: String? = null,
) {
    companion object {
        fun preset(kind: ParticleSystemKind, index: Int): ParticleLayerModel = when (kind) {
            ParticleSystemKind.GENERIC -> ParticleLayerModel(
                name = "Particles $index",
                kind = kind,
                particleCount = 140,
                speed = 0.30f,
                directionDeg = -90f,
                spreadDeg = 180f,
                gravityY = 0.22f,
                collisionEnabled = true,
                colorStartHex = 0xFF38BDF8L,
                colorEndHex = 0xFF6366F1L,
                blendMode = BlendModeType.SCREEN,
            )
            ParticleSystemKind.FIRE -> ParticleLayerModel(
                name = "Fire Plume $index",
                kind = kind,
                emitterShape = EmitterShape.LINE,
                emitterX = 0.5f,
                emitterY = 0.78f,
                emitterWidth = 0.22f,
                particleCount = 130,
                sizePx = 18f,
                speed = 0.26f,
                directionDeg = -90f,
                spreadDeg = 28f,
                lifetimeSec = 1.15f,
                gravityY = -0.25f,
                turbulence = 0.42f,
                colorStartHex = 0xFFFFF3B0L,
                colorEndHex = 0xFFDC2626L,
                blendMode = BlendModeType.ADD,
                flameIntensity = 0.9f,
                heatDistortion = 0.4f,
                glowIntensity = 0.7f,
            )
            ParticleSystemKind.SMOKE -> ParticleLayerModel(
                name = "Smoke Grid $index",
                kind = kind,
                emitterShape = EmitterShape.CIRCLE,
                emitterX = 0.5f,
                emitterY = 0.76f,
                emitterWidth = 0.14f,
                particleCount = 80,
                sizePx = 28f,
                speed = 0.14f,
                directionDeg = -90f,
                spreadDeg = 35f,
                lifetimeSec = 2.8f,
                gravityY = -0.06f,
                windX = 0.08f,
                turbulence = 0.36f,
                colorStartHex = 0xFFCBD5E1L,
                colorEndHex = 0xFF334155L,
                blendMode = BlendModeType.NORMAL,
                opacity = 0.72f,
                smokeDensity = 0.78f,
                smokeDissipation = 0.32f,
            )
            ParticleSystemKind.RAIN -> ParticleLayerModel(
                name = "Rain FX $index",
                kind = kind,
                emitterShape = EmitterShape.LINE,
                emitterX = 0.5f,
                emitterY = 0.0f,
                emitterWidth = 1.1f,
                particleCount = 180,
                sizePx = 2.2f,
                speed = 1.15f,
                directionDeg = 98f,
                spreadDeg = 6f,
                lifetimeSec = 1.2f,
                gravityY = 0.65f,
                windX = 0.12f,
                collisionEnabled = true,
                collisionPlaneY = 0.92f,
                colorStartHex = 0xFFBAE6FDL,
                colorEndHex = 0xFF38BDF8L,
                blendMode = BlendModeType.SCREEN,
                opacity = 0.78f,
                streakLength = 0.055f,
                splashEnabled = true,
            )
            ParticleSystemKind.SNOW -> ParticleLayerModel(
                name = "Snow FX $index",
                kind = kind,
                emitterShape = EmitterShape.LINE,
                emitterX = 0.5f,
                emitterY = 0.0f,
                emitterWidth = 1.1f,
                particleCount = 160,
                sizePx = 4.5f,
                speed = 0.16f,
                directionDeg = 90f,
                spreadDeg = 22f,
                lifetimeSec = 5.5f,
                gravityY = 0.03f,
                windX = 0.06f,
                turbulence = 0.45f,
                colorStartHex = 0xFFFFFFFFL,
                colorEndHex = 0xFFCBD5E1L,
                blendMode = BlendModeType.SCREEN,
                opacity = 0.85f,
                weatherDepth = 0.85f,
            )
            ParticleSystemKind.SPARKS -> ParticleLayerModel(
                name = "Sparks/Arc $index",
                kind = kind,
                emitterShape = EmitterShape.POINT,
                emitterX = 0.5f,
                emitterY = 0.55f,
                particleCount = 95,
                sizePx = 3.2f,
                speed = 0.58f,
                directionDeg = -65f,
                spreadDeg = 135f,
                lifetimeSec = 1.1f,
                gravityY = 0.52f,
                collisionEnabled = true,
                collisionPlaneY = 0.88f,
                collisionBounce = 0.62f,
                colorStartHex = 0xFFFEF08AL,
                colorEndHex = 0xFF38BDF8L,
                blendMode = BlendModeType.ADD,
                trailLength = 0.042f,
                electricArcCount = 3,
                electricArcJitter = 0.48f,
                glowIntensity = 0.85f,
            )
        }
    }
}
