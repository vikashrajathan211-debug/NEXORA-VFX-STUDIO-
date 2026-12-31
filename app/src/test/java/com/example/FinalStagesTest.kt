package com.example

import com.example.core.DestructionSimModel
import com.example.core.JobPriority
import com.example.core.PolyforgeExchangeManifest
import com.example.core.ProjectModel
import com.example.core.RenderJobModel
import com.example.core.RigidBodyModel
import com.example.core.RigidShapeType
import com.example.core.VirtualCameraModel
import com.example.engine.ColorLensCompositorEngine
import com.example.engine.FluidHeightfield
import com.example.engine.Mesh3DAndPolyforgeEngine
import com.example.engine.PhysicsAndFluidEngine
import com.example.engine.VideoExportAndBackupEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

class FinalStagesTest {

    @Test
    fun fluidHeightfield_propagatesAndDampsWaves() {
        val field = FluidHeightfield(32)
        field.addSplash(0.5f, 0.8f, radiusCols = 2)
        repeat(8) { field.step(0.03f, waveSpeed = 0.6f, viscosity = 0.25f, gravity = 0.9f) }
        val peakAfterSplash = field.heights.maxOf { abs(it) }
        assertTrue("Splash must displace surface", peakAfterSplash > 0.01f)
        // Neighboring columns should react
        assertTrue("Wave should propagate outwards", abs(field.heights[12]) > 0.0005f || abs(field.heights[20]) > 0.0005f)

        // Heavy viscosity dampens energy over time
        repeat(120) { field.step(0.03f, waveSpeed = 0.4f, viscosity = 0.9f, gravity = 0.9f) }
        val settled = field.heights.maxOf { abs(it) }
        assertTrue("Viscosity must damp wave amplitude", settled < peakAfterSplash)
    }

    @Test
    fun rigidBodyPhysics_gravityFloorBounceAndPairwiseCollision() {
        val falling = RigidBodyModel(
            name = "Ball",
            shape = RigidShapeType.SPHERE,
            startX = 0.5f,
            startY = 0.2f,
            velX = 0f,
            velY = 0f,
            sizeNorm = 0.1f,
            gravity = 1.2f,
            floorY = 0.85f,
            restitution = 0.6f,
        )
        val statesAtT0 = PhysicsAndFluidEngine.simulateRigidBodiesAt(listOf(falling), 0L)
        val statesLater = PhysicsAndFluidEngine.simulateRigidBodiesAt(listOf(falling), 600L)
        assertTrue("Gravity should pull body downward", statesLater.first().y > statesAtT0.first().y)

        val statesSettled = PhysicsAndFluidEngine.simulateRigidBodiesAt(listOf(falling), 6000L)
        assertTrue("Body must not tunnel through floor", statesSettled.first().y <= 0.85f - 0.05f + 0.001f)

        // Pairwise collision test
        val a = RigidBodyModel(id = "a", startX = 0.42f, startY = 0.5f, velX = 0.4f, velY = 0f, gravity = 0f, sizeNorm = 0.08f, restitution = 0.9f)
        val b = RigidBodyModel(id = "b", startX = 0.58f, startY = 0.5f, velX = -0.4f, velY = 0f, gravity = 0f, sizeNorm = 0.08f, restitution = 0.9f)
        val post = PhysicsAndFluidEngine.simulateRigidBodiesAt(listOf(a, b), 400L).associateBy { it.id }
        assertTrue("Left body should rebound left", post["a"]!!.vx < 0f)
        assertTrue("Right body should rebound right", post["b"]!!.vx > 0f)
    }

    @Test
    fun destructionSystem_generatesOutwardShards() {
        val model = DestructionSimModel(
            enabled = true,
            centerX = 0.5f,
            centerY = 0.5f,
            triggerTimeMs = 100L,
            fragmentCount = 12,
            explosionImpulse = 0.8f,
            lifetimeSec = 3.0f,
        )
        val before = PhysicsAndFluidEngine.generateFractureFragments(model, 50L)
        val after = PhysicsAndFluidEngine.generateFractureFragments(model, 700L)
        assertEquals(12, before.size)
        assertEquals(12, after.size)
        val spreadBefore = before.maxOf { abs(it.x - 0.5f) }
        val spreadAfter = after.maxOf { abs(it.x - 0.5f) }
        assertTrue("Explosion should scatter shards outward", spreadAfter > spreadBefore)
    }

    @Test
    fun mesh3DImporter_parsesObjMtlStlGltfAndRejectsFbx() {
        val objText = """
            mtllib brick.mtl
            v 0.0 0.0 0.0
            v 1.0 0.0 0.0
            v 0.0 1.0 0.0
            vn 0.0 0.0 1.0
            f 1//1 2//1 3//1
        """.trimIndent()
        val objMeta = Mesh3DAndPolyforgeEngine.parseObj("id1", "tri.obj", objText)
        assertTrue(objMeta.valid)
        assertEquals(3, objMeta.vertexCount)
        assertEquals(1, objMeta.faceCount)
        assertTrue(objMeta.hasNormals)
        assertEquals(listOf("brick.mtl"), objMeta.textureRefs)

        val mtlText = "newmtl Brick\nmap_Kd brick_albedo.png\n"
        val mtlMeta = Mesh3DAndPolyforgeEngine.parseMtl("id2", "brick.mtl", mtlText)
        assertTrue(mtlMeta.valid)
        assertEquals(1, mtlMeta.materialCount)

        val stlAscii = """
            solid cube
              facet normal 0 0 1
                outer loop
                  vertex 0 0 0
                  vertex 1 0 0
                  vertex 0 1 0
                endloop
              endfacet
            endsolid cube
        """.trimIndent()
        val stlMeta = Mesh3DAndPolyforgeEngine.parseStl("id3", "tri.stl", stlAscii.toByteArray())
        assertTrue(stlMeta.valid)
        assertEquals("STL-ASCII", stlMeta.format)
        assertEquals(1, stlMeta.faceCount)

        val gltfJson = """{"asset":{"version":"2.0"},"meshes":[{"primitives":[]}],"accessors":[{"type":"VEC3","count":6}],"materials":[{}]}"""
        val gltfMeta = Mesh3DAndPolyforgeEngine.parseGltfJson("id4", "box.gltf", gltfJson)
        assertTrue(gltfMeta.valid)
        assertEquals(6, gltfMeta.vertexCount)

        val fbxMeta = Mesh3DAndPolyforgeEngine.parseModelBytes("id5", "char.fbx", "fbx", byteArrayOf(1, 2, 3, 4))
        assertFalse("FBX must be rejected honestly", fbxMeta.valid)
        assertNotNull(fbxMeta.warning)
    }

    @Test
    fun polyforgeManifest_roundTripsAndComputesFov() {
        val manifest = PolyforgeExchangeManifest(
            projectName = "Scene01",
            camera = VirtualCameraModel(enabled = true, focalMm = 36f, sensorWidthMm = 36f),
        )
        val json = Mesh3DAndPolyforgeEngine.exportPolyforgeManifest(manifest)
        val decoded = Mesh3DAndPolyforgeEngine.importPolyforgeManifest(json)
        assertTrue(decoded.isSuccess)
        assertEquals("polyforge.exchange.v1", decoded.getOrNull()?.schemaVersion)

        val fov = Mesh3DAndPolyforgeEngine.focalToFovDeg(36f, 36f)
        // 2 * atan(0.5) ≈ 53.13 deg
        assertEquals(53.13f, fov, 0.2f)
    }

    @Test
    fun colorGradingAndCubeLut_parseAndLookup() {
        val graded = ColorLensCompositorEngine.gradeChannel(
            value = 0.5f,
            lift = 0.05f,
            gamma = 1.0f,
            gain = 1.2f,
            exposureMul = 1.0f,
            contrast = 1.0f,
        )
        assertEquals(0.65f, graded, 0.01f)

        val cubeText = """
            TITLE "Identity2"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()
        val lut = ColorLensCompositorEngine.parseCubeLut(cubeText)
        assertNotNull(lut)
        assertEquals(2, lut!!.size)
        val (r, g, b) = ColorLensCompositorEngine.lookupCubeLut(lut, 1f, 0f, 1f)
        assertEquals(1f, r, 0.001f)
        assertEquals(0f, g, 0.001f)
        assertEquals(1f, b, 0.001f)
    }

    @Test
    fun renderQueuePriorityAndZipSlipProtection() {
        val low = RenderJobModel(projectId = "p", projectName = "P", outputName = "low.mp4", priority = JobPriority.LOW, createdAtMs = 1L)
        val high = RenderJobModel(projectId = "p", projectName = "P", outputName = "high.mp4", priority = JobPriority.HIGH, createdAtMs = 10L)
        val norm = RenderJobModel(projectId = "p", projectName = "P", outputName = "norm.mp4", priority = JobPriority.NORMAL, createdAtMs = 5L)
        val sorted = VideoExportAndBackupEngine.sortQueueByPriority(listOf(low, norm, high))
        assertEquals(listOf("high.mp4", "norm.mp4", "low.mp4"), sorted.map { it.outputName })

        val tempRoot = Files.createTempDirectory("nexora_zip_test").toFile()
        try {
            // Safe round-trip
            val safeZip = File(tempRoot, "safe.nxarchive")
            val asset = File(tempRoot, "sample.txt").apply { writeText("hello") }
            val exportRes = VideoExportAndBackupEngine.exportProjectArchiveZip("{\"ok\":true}", listOf(asset), safeZip)
            assertTrue(exportRes.isSuccess)
            val extractDir = File(tempRoot, "extracted")
            val importRes = VideoExportAndBackupEngine.importProjectArchiveZip(safeZip, extractDir)
            assertTrue(importRes.isSuccess)
            assertTrue(File(extractDir, "project.nxvfx").exists())

            // Malicious Zip-Slip entry must be blocked
            val evilZip = File(tempRoot, "evil.zip")
            ZipOutputStream(FileOutputStream(evilZip)).use { zos ->
                zos.putNextEntry(ZipEntry("../../escaped.txt"))
                zos.write("boom".toByteArray())
                zos.closeEntry()
            }
            val evilRes = VideoExportAndBackupEngine.importProjectArchiveZip(evilZip, File(tempRoot, "safe_dest"))
            assertTrue("Zip-Slip traversal must fail", evilRes.isFailure)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun projectModel_backwardCompatibilityV3ToV4() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ProjectModel::class.java)
        val v3Json = """
            {
              "id": "proj_v3",
              "name": "Legacy V3",
              "settings": { "width": 1280, "height": 720, "fps": 30, "aspectRatio": "RATIO_16_9", "previewQuality": "FULL" },
              "tracks": [], "assets": [], "clips": [], "layers": []
            }
        """.trimIndent()
        val decoded = adapter.fromJson(v3Json)
        assertNotNull(decoded)
        assertEquals(4, decoded!!.schemaVersion)
        assertFalse(decoded.fluidSim.enabled)
        assertFalse(decoded.colorGrading.enabled)
        assertFalse(decoded.lensFx.enabled)
        assertFalse(decoded.virtualCamera.enabled)
    }
}
