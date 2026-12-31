package com.example

import com.example.core.ParticleLayerModel
import com.example.core.ParticleSystemKind
import com.example.core.Point2D
import com.example.core.ProjectModel
import com.example.core.Vec3
import com.example.engine.AdvancedTrackingEngine
import com.example.engine.HomographyMath
import com.example.engine.ParticleEngine
import com.example.engine.SmokeAdvectionGrid
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TrackingAndParticlesTest {

    // ─── STEP 22: HOMOGRAPHY & QUAD VALIDATION ───────────────────────

    @Test
    fun `homography solver recovers exact projective corner mapping`() {
        val src = listOf(
            Point2D(0.2f, 0.2f),
            Point2D(0.8f, 0.2f),
            Point2D(0.8f, 0.8f),
            Point2D(0.2f, 0.8f),
        )
        val dst = listOf(
            Point2D(0.26f, 0.18f),
            Point2D(0.84f, 0.24f),
            Point2D(0.76f, 0.86f),
            Point2D(0.18f, 0.78f),
        )
        assertTrue(HomographyMath.isQuadValid(dst[0], dst[1], dst[2], dst[3]))
        val h = HomographyMath.solveHomography4Points(src, dst)
        assertNotNull("Expected valid homography matrix", h)
        for (i in 0 until 4) {
            val projected = HomographyMath.projectPoint(h!!, src[i])
            assertEquals("Corner $i X mismatch", dst[i].x, projected.x, 0.002f)
            assertEquals("Corner $i Y mismatch", dst[i].y, projected.y, 0.002f)
        }
    }

    @Test
    fun `concave or collapsed quad is rejected`() {
        // Self-intersecting bowtie quad
        assertFalse(
            HomographyMath.isQuadValid(
                Point2D(0.2f, 0.2f),
                Point2D(0.8f, 0.8f),
                Point2D(0.8f, 0.2f),
                Point2D(0.2f, 0.8f),
            )
        )
        // Tiny collapsed quad
        assertFalse(
            HomographyMath.isQuadValid(
                Point2D(0.5f, 0.5f),
                Point2D(0.51f, 0.5f),
                Point2D(0.51f, 0.51f),
                Point2D(0.5f, 0.51f),
            )
        )
    }

    // ─── STEPS 23–24: SIMILARITY MOTION & GROUND PLANE FIT ───────────

    @Test
    fun `estimateSimilarity2D recovers translation shift accurately`() {
        val prev = listOf(
            Point2D(0.2f, 0.3f), Point2D(0.5f, 0.3f),
            Point2D(0.3f, 0.6f), Point2D(0.7f, 0.7f),
        )
        val curr = prev.map { Point2D(it.x + 0.04f, it.y - 0.02f) }
        val est = HomographyMath.estimateSimilarity2D(prev, curr)
        assertEquals(0.04f, est.dx, 0.002f)
        assertEquals(-0.02f, est.dy, 0.002f)
        assertEquals(1f, est.scale, 0.01f)
        assertEquals(0f, est.rotationDeg, 0.5f)
        assertTrue(est.inlierRatio > 0.9f)
    }

    @Test
    fun `fitGroundPlane identifies horizontal floor plane inliers`() {
        val cloud = listOf(
            Vec3(-2f, 1.5f, 4f),
            Vec3(2f, 1.5f, 4f),
            Vec3(0f, 1.5f, 7f),
            Vec3(-1f, 1.52f, 6f),
            Vec3(1.5f, 1.49f, 5f),
            Vec3(0.2f, -1.2f, 5f), // outlier above floor
        )
        val plane = HomographyMath.fitGroundPlane(cloud)
        assertTrue("Expected valid ground plane", plane.valid)
        assertTrue("Expected at least 5 inliers, got ${plane.inlierCount}", plane.inlierCount >= 5)
        assertTrue("Normal should point roughly upward (|ny| > 0.9)", abs(plane.normal.y) > 0.9f)
    }

    // ─── STEP 21: SHI-TOMASI CORNER DETECTION & POINT TRACKING ───────

    @Test
    fun `detectFeaturePoints finds corners on synthetic checkerboard`() {
        val w = 96
        val h = 96
        val luma = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (((x / 16) + (y / 16)) % 2 == 0) 240f else 20f
        }
        val feats = AdvancedTrackingEngine.detectFeaturePoints(luma, w, h, maxFeatures = 20, minScore = 10f)
        assertTrue("Expected strong corners on checkerboard, found ${feats.size}", feats.size >= 4)
        assertTrue(feats.all { it.x in 0f..1f && it.y in 0f..1f && it.score >= 10f })
    }

    @Test
    fun `trackPointStep follows shifted high-contrast marker`() {
        val w = 96
        val h = 96
        fun markerFrame(cx: Int, cy: Int) = FloatArray(w * h) { idx ->
            val x = idx % w; val y = idx / w
            val dx = x - cx; val dy = y - cy
            if (abs(dx) <= 5 && abs(dy) <= 5 && (abs(dx) <= 1 || abs(dy) <= 1)) 250f else 25f
        }
        val ref = markerFrame(44, 48)
        val tgt = markerFrame(52, 42)
        val (pt, conf) = AdvancedTrackingEngine.trackPointStep(ref, w, h, 44f / w, 48f / h, tgt, w, h)
        assertTrue("Expected confident track (>0.8), got $conf", conf > 0.8f)
        assertTrue("X error too large: ${pt.x} vs ${52f / w}", abs(pt.x - 52f / w) <= 2.5f / w)
        assertTrue("Y error too large: ${pt.y} vs ${42f / h}", abs(pt.y - 42f / h) <= 2.5f / h)
    }

    // ─── STEPS 26–30: PARTICLE, SMOKE, FIRE, WEATHER & ARCS ──────────

    @Test
    fun `particle simulation is deterministic and honors floor collision`() {
        val layer = ParticleLayerModel.preset(ParticleSystemKind.GENERIC, 1).copy(
            seed = 77,
            collisionEnabled = true,
            collisionPlaneY = 0.80f,
            collisionBounce = 0.5f,
            gravityY = 0.9f,
        )
        val runA = ParticleEngine.simulateParticles(layer, timeMs = 1_250L)
        val runB = ParticleEngine.simulateParticles(layer, timeMs = 1_250L)
        assertEquals(runA.size, runB.size)
        assertTrue(runA.isNotEmpty())
        assertEquals(runA[0].x, runB[0].x, 0.0001f)
        assertEquals(runA[0].y, runB[0].y, 0.0001f)
        assertTrue("No particle should tunnel below collision plane", runA.all { it.y <= layer.collisionPlaneY + 0.001f })
    }

    @Test
    fun `smoke 2D advection grid remains bounded and dissipates`() {
        val grid = SmokeAdvectionGrid(24, 16)
        grid.inject(0.5f, 0.7f, 3f, 1.0f)
        val initialSum = grid.density.sum()
        assertTrue("Injected density should be positive", initialSum > 1f)
        repeat(8) {
            grid.step(dt = 0.08f, windX = 0.1f, buoyancyY = -0.2f, turbulence = 0.3f, dissipation = 0.4f, timeSec = it * 0.08f)
        }
        val afterSum = grid.density.sum()
        assertTrue("Smoke density should dissipate ($initialSum -> $afterSum)", afterSum < initialSum)
        assertTrue("All cells must stay bounded", grid.density.all { it in 0f..1.5f })
    }

    @Test
    fun `fire rain snow and sparks presets generate valid simulation outputs`() {
        val fire = ParticleEngine.simulateParticles(ParticleLayerModel.preset(ParticleSystemKind.FIRE, 1), 800L)
        val rain = ParticleEngine.simulateParticles(ParticleLayerModel.preset(ParticleSystemKind.RAIN, 1), 800L)
        val snow = ParticleEngine.simulateParticles(ParticleLayerModel.preset(ParticleSystemKind.SNOW, 1), 800L)
        val sparksLayer = ParticleLayerModel.preset(ParticleSystemKind.SPARKS, 1)
        val sparks = ParticleEngine.simulateParticles(sparksLayer, 800L)
        val arcs = ParticleEngine.generateElectricArcs(sparksLayer, 800L)

        assertTrue(fire.isNotEmpty() && rain.isNotEmpty() && snow.isNotEmpty() && sparks.isNotEmpty())
        assertEquals(sparksLayer.electricArcCount, arcs.size)
        assertTrue(arcs.all { it.points.size >= 5 })
    }

    // ─── BACKWARD COMPATIBILITY: v1/v2 -> v3 PROJECT JSON ────────────

    @Test
    fun `v2 project json loads into v3 schema with empty tracking and particle defaults`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectModel::class.java)
        val v2Json = """
            {
              "id": "v2_proj",
              "name": "Stage 20 Project",
              "schemaVersion": 2,
              "settings": {
                "aspectRatio": "RATIO_16_9",
                "width": 1920,
                "height": 1080,
                "fps": 30,
                "sampleRate": 48000,
                "previewQuality": "FULL",
                "backgroundColorHex": 4279374872
              },
              "tracks": [],
              "assets": [],
              "clips": [],
              "layers": []
            }
        """.trimIndent()
        val decoded = adapter.fromJson(v2Json)
        assertNotNull(decoded)
        assertEquals("v2_proj", decoded!!.id)
        assertTrue(decoded.pointTracks.isEmpty())
        assertTrue(decoded.planarTracks.isEmpty())
        assertTrue(decoded.objectTracks.isEmpty())
        assertTrue(decoded.particleLayers.isEmpty())
        assertFalse(decoded.cameraSolve.solved)
    }
}
