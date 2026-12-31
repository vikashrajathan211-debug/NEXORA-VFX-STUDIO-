package com.example

import com.example.core.BlendModeType
import com.example.core.ChromaKeySettings
import com.example.core.MaskKeyframe
import com.example.core.MaskModel
import com.example.core.MaskPoint
import com.example.core.MaskShapeType
import com.example.core.NodeGraph
import com.example.core.NodeType
import com.example.core.ProjectModel
import com.example.core.TrackingSettings
import com.example.engine.MotionTrackerEngine
import com.example.engine.NodeGraphEngine
import com.example.engine.PixelCompositorEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VfxStagesTest {

    // ─── STEP 13: ALPHA PREMULTIPLY / UNPREMULTIPLY ─────────────────

    @Test
    fun `alpha premultiply and unpremultiply round trip accurately`() {
        val straight = (0x80 shl 24) or (200 shl 16) or (100 shl 8) or 50
        val premul = PixelCompositorEngine.premultiplyArgb(straight)
        val pr = (premul ushr 16) and 0xFF
        val pg = (premul ushr 8) and 0xFF
        val pb = premul and 0xFF
        assertTrue("Expected premultiplied red ~100, got $pr", abs(pr - 100) <= 2)
        assertTrue("Expected premultiplied green ~50, got $pg", abs(pg - 50) <= 2)
        assertTrue("Expected premultiplied blue ~25, got $pb", abs(pb - 25) <= 2)

        val restored = PixelCompositorEngine.unpremultiplyArgb(premul)
        assertEquals(0x80, (restored ushr 24) and 0xFF)
        assertTrue(abs(((restored ushr 16) and 0xFF) - 200) <= 3)
        assertTrue(abs(((restored ushr 8) and 0xFF) - 100) <= 3)
        assertTrue(abs((restored and 0xFF) - 50) <= 3)

        assertEquals(0, PixelCompositorEngine.premultiplyArgb(0x00AABBCC))
        assertEquals(0xFF112233.toInt(), PixelCompositorEngine.premultiplyArgb(0xFF112233.toInt()))
    }

    // ─── STEP 14: BLEND MODES ────────────────────────────────────────

    @Test
    fun `all 10 blend modes return valid clamped outputs`() {
        val bg = 0.4f
        val fg = 0.7f
        for (mode in BlendModeType.entries) {
            val out = PixelCompositorEngine.blendChannel(bg, fg, mode)
            assertTrue("Blend $mode out of range: $out", out in 0f..1f)
        }
        assertEquals(0.7f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.NORMAL), 0.001f)
        assertEquals(0.28f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.MULTIPLY), 0.001f)
        assertEquals(1f - 0.6f * 0.3f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.SCREEN), 0.001f)
        assertEquals(1f, PixelCompositorEngine.blendChannel(0.6f, 0.8f, BlendModeType.ADD), 0.001f)
        assertEquals(0.3f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.DIFFERENCE), 0.001f)
        assertEquals(0.4f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.DARKEN), 0.001f)
        assertEquals(0.7f, PixelCompositorEngine.blendChannel(0.4f, 0.7f, BlendModeType.LIGHTEN), 0.001f)
    }

    @Test
    fun `blendArgb honors blendStrength and opacity`() {
        val bg = 0xFF808080.toInt()
        val fg = 0xFFFFFFFF.toInt()
        val zeroStrength = PixelCompositorEngine.blendArgb(bg, fg, BlendModeType.MULTIPLY, opacity = 1f, blendStrength = 0f)
        val fullStrength = PixelCompositorEngine.blendArgb(bg, fg, BlendModeType.DIFFERENCE, opacity = 1f, blendStrength = 1f)
        // With blendStrength = 0, NORMAL fg wins completely (white)
        assertEquals(0xFF, (zeroStrength ushr 16) and 0xFF)
        // DIFFERENCE between 0x80 and 0xFF is ~0x7F
        val diffR = (fullStrength ushr 16) and 0xFF
        assertTrue("Expected difference ~127, got $diffR", abs(diffR - 127) <= 2)
    }

    // ─── STEP 16 & 17: CHROMA KEY & SPILL SUPPRESSION ────────────────

    @Test
    fun `chromaKeyPixel removes green screen and preserves skin tone`() {
        val settings = ChromaKeySettings(
            enabled = true,
            keyColorHex = ChromaKeySettings.CHROMA_GREEN,
            similarity = 0.25f,
            smoothness = 0.08f,
            spillSuppression = 0.8f,
            blackClip = 0.05f,
            whiteClip = 0.95f,
        )
        val pureGreen = 0xFF00D62B.toInt()
        val keyedGreen = PixelCompositorEngine.chromaKeyPixel(pureGreen, settings)
        val greenAlpha = (keyedGreen ushr 24) and 0xFF
        assertTrue("Expected pure green to be keyed out (alpha < 15), got $greenAlpha", greenAlpha < 15)

        val warmSubject = 0xFFC68642.toInt()
        val keyedSubject = PixelCompositorEngine.chromaKeyPixel(warmSubject, settings)
        val subjectAlpha = (keyedSubject ushr 24) and 0xFF
        assertTrue("Expected subject to remain opaque (alpha > 235), got $subjectAlpha", subjectAlpha > 235)

        // Fringe pixel with excess green should get despilled
        val greenSpillPixel = 0xFF80E080.toInt()
        val noSpillOut = PixelCompositorEngine.chromaKeyPixel(greenSpillPixel, settings.copy(spillSuppression = 0f))
        val despilledOut = PixelCompositorEngine.chromaKeyPixel(greenSpillPixel, settings.copy(spillSuppression = 1f))
        val rawG = (noSpillOut ushr 8) and 0xFF
        val cleanG = (despilledOut ushr 8) and 0xFF
        assertTrue("Expected spill suppression to reduce green ($rawG -> $cleanG)", cleanG < rawG)
    }

    // ─── STEP 15 & 19: MASK KEYFRAME INTERPOLATION ───────────────────

    @Test
    fun `evaluateMaskAt linearly interpolates points feather and tracked offset`() {
        val kf0 = MaskKeyframe(
            timeMs = 0L,
            points = listOf(MaskPoint(0.2f, 0.2f), MaskPoint(0.4f, 0.4f)),
            featherPx = 0f,
            expansionPx = 0f,
            opacity = 1f,
            trackedOffsetX = 0f,
            trackedOffsetY = 0f,
        )
        val kf1 = MaskKeyframe(
            timeMs = 1000L,
            points = listOf(MaskPoint(0.6f, 0.2f), MaskPoint(0.8f, 0.6f)),
            featherPx = 20f,
            expansionPx = 10f,
            opacity = 0.5f,
            trackedOffsetX = 0.1f,
            trackedOffsetY = -0.2f,
        )
        val mask = MaskModel(name = "Roto 1", shapeType = MaskShapeType.POLYGON, keyframes = listOf(kf0, kf1))

        val mid = PixelCompositorEngine.evaluateMaskAt(mask, 500L)
        assertEquals(0.4f, mid.points[0].x, 0.001f)
        assertEquals(0.5f, mid.points[1].y, 0.001f)
        assertEquals(10f, mid.featherPx, 0.001f)
        assertEquals(5f, mid.expansionPx, 0.001f)
        assertEquals(0.75f, mid.opacity, 0.001f)
        assertEquals(0.05f, mid.trackedOffsetX, 0.001f)
        assertEquals(-0.1f, mid.trackedOffsetY, 0.001f)
    }

    // ─── STEP 11: NODE GRAPH VALIDATION & DAG ────────────────────────

    @Test
    fun `node graph supports CRUD rejects socket mismatch and rejects cycles`() {
        val g0 = NodeGraph.defaultGraph()
        val val0 = NodeGraphEngine.validateGraph(g0)
        assertTrue("Default graph should be valid: ${val0.errors}", val0.valid)
        assertTrue(val0.hasOutput)
        assertFalse(val0.hasCycle)
        assertTrue(val0.executionOrder.isNotEmpty())

        // Add Chroma Key & Mask nodes
        val (g1, keyNode) = NodeGraphEngine.addNode(g0, NodeType.CHROMA_KEY, 200f, 100f)
        val (g2, blurNode) = NodeGraphEngine.addNode(g1, NodeType.BLUR, 380f, 100f)
        assertEquals(g0.nodes.size + 2, g2.nodes.size)

        // Socket type mismatch: CHROMA_KEY.matte (MASK) -> BLUR.in (RGBA)
        val (_, mismatchErr) = NodeGraphEngine.connectSockets(g2, keyNode.id, "matte", blurNode.id, "in")
        assertNotNull("Expected socket mismatch error", mismatchErr)
        assertTrue("Expected mismatch message, got: $mismatchErr", mismatchErr!!.contains("mismatch", ignoreCase = true))

        // Valid connection: KEY.out -> BLUR.in
        val (g3, okErr) = NodeGraphEngine.connectSockets(g2, keyNode.id, "out", blurNode.id, "in")
        assertNull("Unexpected error on valid wire: $okErr", okErr)

        // Cycle rejection: BLUR.out -> KEY.in
        val (_, cycleErr) = NodeGraphEngine.connectSockets(g3, blurNode.id, "out", keyNode.id, "in")
        assertNotNull("Expected cycle rejection error", cycleErr)
        assertTrue("Expected circular message, got: $cycleErr", cycleErr!!.contains("circular", ignoreCase = true))

        // Delete removes node & attached wires
        val g4 = NodeGraphEngine.deleteNode(g3, keyNode.id)
        assertFalse(g4.nodes.any { it.id == keyNode.id })
        assertFalse(g4.connections.any { it.fromNodeId == keyNode.id || it.toNodeId == keyNode.id })
    }

    // ─── STEP 20: MOTION TRACKER SAD SHIFT RECOVERY ──────────────────

    @Test
    fun `motion tracker recovers synthetic patch translation accurately`() {
        val w = 96
        val h = 96
        fun makeFrame(cx: Int, cy: Int): FloatArray {
            return FloatArray(w * h) { idx ->
                val x = idx % w
                val y = idx / w
                val dx = x - cx
                val dy = y - cy
                val d2 = dx * dx + dy * dy
                // Bright high-contrast target disc with textured cross inside
                when {
                    abs(dx) <= 1 && abs(dy) <= 6 -> 250f
                    abs(dy) <= 1 && abs(dx) <= 6 -> 240f
                    d2 <= 64 -> 170f
                    else -> 20f
                }
            }
        }

        val ref = makeFrame(40, 44)
        val shifted = makeFrame(48, 38) // +8px X, -6px Y

        val result = MotionTrackerEngine.trackSingleStep(
            refLuma = ref,
            refW = w,
            refH = h,
            refCenterX = 40f,
            refCenterY = 44f,
            targetLuma = shifted,
            targetW = w,
            targetH = h,
            settings = TrackingSettings(
                enabled = true,
                trackPosition = true,
                trackScale = false,
                trackRotation = false,
                patchRadiusPx = 10,
                searchRadiusPx = 16,
            ),
        )
        assertTrue("Expected high confidence (>0.85), got ${result.confidence}", result.confidence > 0.85f)
        val expectedNormDx = 8f / w.toFloat()
        val expectedNormDy = -6f / h.toFloat()
        assertTrue("X offset mismatch: ${result.offsetX} vs $expectedNormDx", abs(result.offsetX - expectedNormDx) <= 2f / w)
        assertTrue("Y offset mismatch: ${result.offsetY} vs $expectedNormDy", abs(result.offsetY - expectedNormDy) <= 2f / h)
    }

    // ─── BACKWARD COMPATIBILITY: v1 -> v2 PROJECT JSON ───────────────

    @Test
    fun `legacy v1 project json deserializes cleanly with v2 defaults`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectModel::class.java)
        val legacyJson = """
            {
              "id": "legacy_01",
              "name": "Stage 10 Project",
              "createdAtMs": 1700000000000,
              "updatedAtMs": 1700000000000,
              "settings": {
                "aspectRatio": "RATIO_16_9",
                "width": 1280,
                "height": 720,
                "fps": 30,
                "sampleRate": 48000,
                "backgroundColorHex": 4279374872,
                "previewQuality": "FULL"
              },
              "tracks": [],
              "assets": [],
              "clips": [
                {
                  "id": "c1",
                  "trackId": "v1",
                  "name": "Old Clip",
                  "mediaType": "VIDEO",
                  "timelineStartMs": 0,
                  "durationMs": 4000,
                  "sourceStartMs": 0,
                  "sourceDurationMs": 4000
                }
              ],
              "layers": []
            }
        """.trimIndent()

        val decoded = adapter.fromJson(legacyJson)
        assertNotNull(decoded)
        assertEquals("legacy_01", decoded!!.id)
        assertEquals(4, decoded.schemaVersion)
        assertTrue("Default node graph should be populated", decoded.nodeGraph.nodes.isNotEmpty())
        assertEquals(1, decoded.clips.size)
        assertEquals(1f, decoded.clips.first().blendStrength, 0.001f)
        assertFalse(decoded.clips.first().chromaKey.enabled)
        assertTrue(decoded.clips.first().masks.isEmpty())
    }
}
