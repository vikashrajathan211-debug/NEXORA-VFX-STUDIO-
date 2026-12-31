package com.example.core

import com.squareup.moshi.JsonClass
import java.util.UUID

// ─── STEP 12–14: ALPHA & VIEWER MODES ─────────────────────────────────

enum class AlphaMode(val label: String) {
    STRAIGHT("Straight"),
    PREMULTIPLIED("Premul"),
    IGNORE("Ignore"),
    INVERT_MATTE("Invert"),
}

enum class ViewerMode(val label: String) {
    COMPOSITE("Comp"),
    ALPHA_MATTE("Alpha"),
    CHECKERBOARD("Checker"),
    CHROMA_MATTE("Matte"),
    BEFORE_AFTER("Split"),
    ROTO_MASK("Roto"),
    NODE_GRAPH("Nodes"),
}

// ─── STEP 11: NODE-BASED COMPOSITING MODELS ───────────────────────────

enum class SocketDataType(val label: String) {
    RGBA("RGBA"),
    MASK("MASK"),
}

enum class NodeType(
    val label: String,
    val category: String,
    val colorHex: Long,
    val inputs: List<Pair<String, SocketDataType>>,
    val outputs: List<Pair<String, SocketDataType>>,
) {
    MEDIA_INPUT(
        "Media In", "Source", 0xFF38BDF8L,
        inputs = emptyList(),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    SOLID_COLOR(
        "Solid", "Source", 0xFF64748BL,
        inputs = emptyList(),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    MASK_SOURCE(
        "Mask", "Matte", 0xFFFB7185L,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("mask" to SocketDataType.MASK),
    ),
    CHROMA_KEY(
        "Chroma Key", "Keying", 0xFF22C55EL,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("out" to SocketDataType.RGBA, "matte" to SocketDataType.MASK),
    ),
    AI_SEGMENT(
        "AI Segment", "AI", 0xFF2DD4BFL,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("out" to SocketDataType.RGBA, "mask" to SocketDataType.MASK),
    ),
    ALPHA_MATTE(
        "Set Alpha", "Matte", 0xFF94A3B8L,
        inputs = listOf("rgb" to SocketDataType.RGBA, "mask" to SocketDataType.MASK),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    COLOR_GRADE(
        "Grade", "Color", 0xFFA78BFAL,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    BLUR(
        "Blur", "Filter", 0xFFC084FCL,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    TRANSFORM(
        "Transform", "Spatial", 0xFF60A5FAL,
        inputs = listOf("in" to SocketDataType.RGBA),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    BLEND(
        "Merge/Blend", "Composite", 0xFFF59E0BL,
        inputs = listOf("bg" to SocketDataType.RGBA, "fg" to SocketDataType.RGBA, "mask" to SocketDataType.MASK),
        outputs = listOf("out" to SocketDataType.RGBA),
    ),
    OUTPUT(
        "Output", "Output", 0xFF00C8F0L,
        inputs = listOf("final" to SocketDataType.RGBA),
        outputs = emptyList(),
    ),
}

@JsonClass(generateAdapter = true)
data class NodeModel(
    val id: String = UUID.randomUUID().toString(),
    val type: NodeType,
    val title: String = type.label,
    val posX: Float = 80f,
    val posY: Float = 80f,
    val bypassed: Boolean = false,
    val linkedClipId: String? = null,
    val params: Map<String, Float> = defaultParamsFor(type),
    val stringParams: Map<String, String> = defaultStringParamsFor(type),
) {
    companion object {
        fun defaultParamsFor(type: NodeType): Map<String, Float> = when (type) {
            NodeType.SOLID_COLOR -> mapOf("r" to 0.08f, "g" to 0.12f, "b" to 0.18f, "a" to 1f)
            NodeType.COLOR_GRADE -> mapOf("brightness" to 0f, "contrast" to 1f, "saturation" to 1f, "exposure" to 0f)
            NodeType.BLUR -> mapOf("radius" to 4f)
            NodeType.TRANSFORM -> mapOf("posX" to 0f, "posY" to 0f, "scale" to 1f, "rotation" to 0f, "opacity" to 1f)
            NodeType.BLEND -> mapOf("strength" to 1f, "opacity" to 1f)
            NodeType.CHROMA_KEY -> mapOf("similarity" to 0.36f, "smoothness" to 0.12f, "spill" to 0.6f, "edge" to 0.25f)
            NodeType.AI_SEGMENT -> mapOf("threshold" to 0.5f, "feather" to 2f, "temporal" to 0.5f)
            NodeType.ALPHA_MATTE -> mapOf("invert" to 0f, "premultiply" to 0f)
            NodeType.MASK_SOURCE -> mapOf("feather" to 6f, "expansion" to 0f, "invert" to 0f)
            else -> emptyMap()
        }

        fun defaultStringParamsFor(type: NodeType): Map<String, String> = when (type) {
            NodeType.BLEND -> mapOf("mode" to BlendModeType.NORMAL.name)
            NodeType.CHROMA_KEY -> mapOf("keyColor" to "#00B140")
            else -> emptyMap()
        }
    }
}

@JsonClass(generateAdapter = true)
data class NodeConnection(
    val id: String = UUID.randomUUID().toString(),
    val fromNodeId: String,
    val fromSocket: String,
    val toNodeId: String,
    val toSocket: String,
)

@JsonClass(generateAdapter = true)
data class NodeGraph(
    val nodes: List<NodeModel> = emptyList(),
    val connections: List<NodeConnection> = emptyList(),
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
) {
    companion object {
        fun defaultGraph(): NodeGraph {
            val bg = NodeModel(id = "node_bg", type = NodeType.SOLID_COLOR, title = "BG Solid", posX = 32f, posY = 48f)
            val fg = NodeModel(id = "node_fg", type = NodeType.MEDIA_INPUT, title = "Media In (FG)", posX = 32f, posY = 175f)
            val grade = NodeModel(id = "node_grade", type = NodeType.COLOR_GRADE, title = "Grade FX", posX = 210f, posY = 175f)
            val blend = NodeModel(id = "node_blend", type = NodeType.BLEND, title = "Merge Comp", posX = 395f, posY = 100f)
            val out = NodeModel(id = "node_out", type = NodeType.OUTPUT, title = "Composite Out", posX = 580f, posY = 100f)
            return NodeGraph(
                nodes = listOf(bg, fg, grade, blend, out),
                connections = listOf(
                    NodeConnection(id = "conn_bg", fromNodeId = bg.id, fromSocket = "out", toNodeId = blend.id, toSocket = "bg"),
                    NodeConnection(id = "conn_fg_g", fromNodeId = fg.id, fromSocket = "out", toNodeId = grade.id, toSocket = "in"),
                    NodeConnection(id = "conn_g_b", fromNodeId = grade.id, fromSocket = "out", toNodeId = blend.id, toSocket = "fg"),
                    NodeConnection(id = "conn_b_out", fromNodeId = blend.id, fromSocket = "out", toNodeId = out.id, toSocket = "final"),
                ),
            )
        }
    }
}

// ─── STEP 15 & 19: MASKING & ROTOSCOPING MODELS ───────────────────────

enum class MaskShapeType(val label: String) {
    RECTANGLE("Rect"),
    ELLIPSE("Ellipse"),
    FREEHAND("Freehand"),
    BEZIER("Bezier"),
    POLYGON("Polygon"),
}

@JsonClass(generateAdapter = true)
data class MaskPoint(
    val x: Float,              // Normalized 0..1 of canvas width
    val y: Float,              // Normalized 0..1 of canvas height
    val inHandleX: Float = 0f, // Relative tangent handle for Bezier curves
    val inHandleY: Float = 0f,
    val outHandleX: Float = 0f,
    val outHandleY: Float = 0f,
)

@JsonClass(generateAdapter = true)
data class MaskKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long,
    val points: List<MaskPoint>,
    val featherPx: Float = 8f,
    val expansionPx: Float = 0f,
    val opacity: Float = 1f,
    val trackedOffsetX: Float = 0f,
    val trackedOffsetY: Float = 0f,
    val trackedScale: Float = 1f,
    val trackedRotationDeg: Float = 0f,
    val confidence: Float = 1f,
)

@JsonClass(generateAdapter = true)
data class MaskModel(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Mask 1",
    val shapeType: MaskShapeType = MaskShapeType.ELLIPSE,
    val enabled: Boolean = true,
    val inverted: Boolean = false,
    val closed: Boolean = true,
    val featherPx: Float = 8f,
    val expansionPx: Float = 0f,
    val opacity: Float = 1f,
    val points: List<MaskPoint> = defaultPointsFor(MaskShapeType.ELLIPSE),
    val keyframes: List<MaskKeyframe> = emptyList(),
) {
    companion object {
        fun defaultPointsFor(type: MaskShapeType): List<MaskPoint> = when (type) {
            MaskShapeType.RECTANGLE -> listOf(
                MaskPoint(0.22f, 0.22f),
                MaskPoint(0.78f, 0.22f),
                MaskPoint(0.78f, 0.78f),
                MaskPoint(0.22f, 0.78f),
            )
            MaskShapeType.ELLIPSE -> listOf(
                MaskPoint(0.25f, 0.20f),
                MaskPoint(0.75f, 0.80f),
            )
            MaskShapeType.POLYGON -> listOf(
                MaskPoint(0.50f, 0.18f),
                MaskPoint(0.78f, 0.42f),
                MaskPoint(0.68f, 0.80f),
                MaskPoint(0.32f, 0.80f),
                MaskPoint(0.22f, 0.42f),
            )
            MaskShapeType.BEZIER -> listOf(
                MaskPoint(0.50f, 0.20f, -0.14f, 0f, 0.14f, 0f),
                MaskPoint(0.78f, 0.50f, 0f, -0.14f, 0f, 0.14f),
                MaskPoint(0.50f, 0.80f, 0.14f, 0f, -0.14f, 0f),
                MaskPoint(0.22f, 0.50f, 0f, 0.14f, 0f, -0.14f),
            )
            MaskShapeType.FREEHAND -> listOf(
                MaskPoint(0.30f, 0.30f),
                MaskPoint(0.70f, 0.30f),
                MaskPoint(0.70f, 0.70f),
                MaskPoint(0.30f, 0.70f),
            )
        }
    }
}

// ─── STEP 16 & 17: CHROMA KEY & ADVANCED GREEN SCREEN MODELS ──────────

@JsonClass(generateAdapter = true)
data class ChromaKeySettings(
    val enabled: Boolean = false,
    val keyColorHex: Long = 0xFF00B140L,     // Standard chroma green
    val similarity: Float = 0.36f,           // 0..1 chroma distance threshold
    val smoothness: Float = 0.12f,           // 0..1 soft edge ramp
    val spillSuppression: Float = 0.60f,     // 0..1 despill strength
    val edgeRefine: Float = 0.25f,           // 0..1 edge choke/feather
    val edgeCleanup: Float = 0.20f,          // 0..1 morphological despeckle
    val hairDetailPreserve: Float = 0.45f,   // 0..1 fine edge contrast retention
    val shadowPreserve: Float = 0.35f,       // 0..1 retain neutral dark shadows
    val despillBalance: Float = 0.50f,       // 0..1 channel bias
    val foregroundGain: Float = 1.0f,        // 0.5..1.5 FG luminance trim
    val blackClip: Float = 0.05f,            // 0..0.45 matte floor clip
    val whiteClip: Float = 0.92f,            // 0.55..1.0 matte ceiling clip
    val mattePreview: Boolean = false,
) {
    companion object {
        const val CHROMA_GREEN = 0xFF00B140L
        const val CHROMA_BLUE = 0xFF0047ABL
    }
}

// ─── STEP 18: AI SEGMENTATION MODELS ──────────────────────────────────

enum class SegmentationMode(val label: String) {
    PERSON_ON_DEVICE("Person (ML Kit)"),
    OBJECT_SERVICE_UNCONFIGURED("Object (Ext. API)"),
}

@JsonClass(generateAdapter = true)
data class SegmentationSettings(
    val enabled: Boolean = false,
    val mode: SegmentationMode = SegmentationMode.PERSON_ON_DEVICE,
    val threshold: Float = 0.52f,
    val featherPx: Float = 2f,
    val temporalSmoothing: Float = 0.45f,
    val invertMask: Boolean = false,
    val cachedMaskPath: String? = null,
    val lastProcessedTimeMs: Long = -1L,
    val statusNote: String? = null,
)

data class SegmentationProgressState(
    val active: Boolean = false,
    val statusText: String = "",
    val fraction: Float = 0f,
    val error: String? = null,
)

// ─── STEP 20: MOTION MASK TRACKING MODELS ─────────────────────────────

enum class TrackDirection(val label: String) {
    FORWARD("Forward"),
    BACKWARD("Backward"),
}

@JsonClass(generateAdapter = true)
data class TrackingKeyframe(
    val timeMs: Long,
    val offsetX: Float = 0f,       // Normalized delta from anchor
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val confidence: Float = 1f,    // 0..1 SAD correlation confidence
)

@JsonClass(generateAdapter = true)
data class TrackingSettings(
    val enabled: Boolean = false,
    val targetMaskId: String? = null,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val patchRadiusPx: Int = 14,
    val searchRadiusPx: Int = 22,
    val trackPosition: Boolean = true,
    val trackScale: Boolean = true,
    val trackRotation: Boolean = true,
    val keyframes: List<TrackingKeyframe> = emptyList(),
)

data class TrackingProgressState(
    val active: Boolean = false,
    val currentFrame: Int = 0,
    val totalFrames: Int = 0,
    val fraction: Float = 0f,
    val lastConfidence: Float = 0f,
    val error: String? = null,
)
