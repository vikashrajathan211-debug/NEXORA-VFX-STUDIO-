package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.core.CameraSolveResult
import com.example.core.LightType
import com.example.core.Parsed3DModelMeta
import com.example.core.PolyforgeExchangeManifest
import com.example.core.SceneLightModel
import com.example.core.Vec3
import com.example.core.VirtualCameraModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Steps 36–40: Real 3D Model Importer (OBJ, MTL, ASCII/Binary STL, GLTF, GLB),
 * Polyforge 3D v1 versioned exchange manifest, Virtual 3D Camera projection,
 * and Lighting/Shadow software CGI preview renderer.
 */
object Mesh3DAndPolyforgeEngine {

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val manifestAdapter = moshi.adapter(PolyforgeExchangeManifest::class.java).indent("  ")

    // ─── STEP 37: 3D MODEL FORMAT PARSERS ────────────────────────────

    fun parseModelBytes(assetId: String, name: String, extension: String, bytes: ByteArray): Parsed3DModelMeta {
        val ext = extension.lowercase(Locale.US)
        if (bytes.isEmpty()) {
            return Parsed3DModelMeta(assetId, name, ext.uppercase(), valid = false, warning = "File is empty.")
        }
        return when (ext) {
            "obj" -> parseObj(assetId, name, bytes.decodeToString())
            "mtl" -> parseMtl(assetId, name, bytes.decodeToString())
            "stl" -> parseStl(assetId, name, bytes)
            "gltf" -> parseGltfJson(assetId, name, bytes.decodeToString())
            "glb" -> parseGlb(assetId, name, bytes)
            "fbx" -> Parsed3DModelMeta(
                assetId = assetId, name = name, format = "FBX", valid = false,
                warning = "FBX requires a proprietary native SDK (e.g., Autodesk FBX/Assimp NDK) not bundled in this APK. Convert to GLB/GLTF or OBJ.",
            )
            else -> Parsed3DModelMeta(
                assetId = assetId, name = name, format = ext.uppercase(), valid = false,
                warning = "Unsupported 3D format: .$ext",
            )
        }
    }

    fun parseObj(assetId: String, name: String, text: String): Parsed3DModelMeta {
        var verts = 0; var faces = 0; var normals = 0; val texRefs = mutableListOf<String>()
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE

        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            when {
                line.startsWith("v ") -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 4) {
                        val x = parts[1].toFloatOrNull() ?: 0f
                        val y = parts[2].toFloatOrNull() ?: 0f
                        val z = parts[3].toFloatOrNull() ?: 0f
                        minX = min(minX, x); minY = min(minY, y); minZ = min(minZ, z)
                        maxX = max(maxX, x); maxY = max(maxY, y); maxZ = max(maxZ, z)
                        verts++
                    }
                }
                line.startsWith("vn ") -> normals++
                line.startsWith("f ") -> faces++
                line.startsWith("mtllib ") -> texRefs.add(line.removePrefix("mtllib ").trim())
            }
        }
        return Parsed3DModelMeta(
            assetId = assetId, name = name, format = "OBJ",
            vertexCount = verts, faceCount = faces, hasNormals = normals > 0,
            materialCount = texRefs.size, textureRefs = texRefs,
            boundsMin = if (verts > 0) Vec3(minX, minY, minZ) else Vec3(),
            boundsMax = if (verts > 0) Vec3(maxX, maxY, maxZ) else Vec3(),
            valid = verts > 0,
            warning = if (verts == 0) "No vertices found in OBJ file." else null,
        )
    }

    fun parseMtl(assetId: String, name: String, text: String): Parsed3DModelMeta {
        var mats = 0
        val texRefs = mutableListOf<String>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("newmtl ")) mats++
            if (line.startsWith("map_")) {
                line.substringAfter(' ', "").trim().takeIf { it.isNotEmpty() }?.let { texRefs.add(it) }
            }
        }
        return Parsed3DModelMeta(
            assetId = assetId, name = name, format = "MTL",
            materialCount = mats, textureRefs = texRefs.distinct(),
            valid = mats > 0,
            warning = if (mats == 0) "No material definitions found in MTL file." else null,
        )
    }

    fun parseStl(assetId: String, name: String, bytes: ByteArray): Parsed3DModelMeta {
        val header = bytes.copyOfRange(0, min(80, bytes.size)).decodeToString()
        val isAscii = header.trimStart().startsWith("solid") && bytes.size < 2_000_000 &&
            bytes.copyOfRange(0, min(512, bytes.size)).decodeToString().contains("facet")
        return if (isAscii) {
            val text = bytes.decodeToString()
            val facets = Regex("\\bfacet\\s+normal\\b").findAll(text).count()
            Parsed3DModelMeta(
                assetId = assetId, name = name, format = "STL-ASCII",
                vertexCount = facets * 3, faceCount = facets, hasNormals = true,
                valid = facets > 0,
                warning = if (facets == 0) "No STL facets found." else null,
            )
        } else {
            if (bytes.size < 84) {
                return Parsed3DModelMeta(assetId, name, "STL-BIN", valid = false, warning = "Truncated binary STL header.")
            }
            val triCount = ByteBuffer.wrap(bytes, 80, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val expectedBytes = 84L + triCount.toLong() * 50L
            val valid = triCount in 1..2_000_000 && expectedBytes <= bytes.size.toLong() + 16L
            Parsed3DModelMeta(
                assetId = assetId, name = name, format = "STL-BIN",
                vertexCount = if (valid) triCount * 3 else 0,
                faceCount = if (valid) triCount else 0,
                hasNormals = true,
                valid = valid,
                warning = if (!valid) "Corrupt or mismatched binary STL size ($triCount triangles)." else null,
            )
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun parseGltfJson(assetId: String, name: String, jsonText: String): Parsed3DModelMeta {
        return runCatching {
            val mapAdapter = moshi.adapter<Map<String, Any?>>(Map::class.java)
            val root = mapAdapter.fromJson(jsonText) ?: error("Empty GLTF JSON.")
            val meshes = root["meshes"] as? List<*>
            val mats = root["materials"] as? List<*>
            val textures = root["images"] as? List<*>
            val accessors = root["accessors"] as? List<*>
            var estVerts = 0
            accessors?.forEach { raw ->
                val acc = raw as? Map<*, *> ?: return@forEach
                if (acc["type"] == "VEC3") {
                    estVerts += (acc["count"] as? Number)?.toInt() ?: 0
                }
            }
            val texList = mutableListOf<String>()
            textures?.forEach { raw ->
                val img = raw as? Map<*, *> ?: return@forEach
                val uri = img["uri"] as? String ?: ""
                if (uri.isNotEmpty() && !uri.startsWith("data:")) texList.add(uri)
            }
            val hasMeshes = (meshes?.size ?: 0) > 0
            Parsed3DModelMeta(
                assetId = assetId, name = name, format = "GLTF",
                vertexCount = estVerts, faceCount = estVerts / 3,
                hasNormals = true, materialCount = mats?.size ?: 0,
                textureRefs = texList, valid = hasMeshes,
                warning = if (!hasMeshes) "GLTF contains no mesh entries." else null,
            )
        }.getOrElse {
            Parsed3DModelMeta(assetId, name, "GLTF", valid = false, warning = "Invalid GLTF JSON: ${it.message}")
        }
    }

    fun parseGlb(assetId: String, name: String, bytes: ByteArray): Parsed3DModelMeta {
        if (bytes.size < 20) {
            return Parsed3DModelMeta(assetId, name, "GLB", valid = false, warning = "Truncated GLB header.")
        }
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = bb.int
        val version = bb.int
        val totalLen = bb.int
        if (magic != 0x46546C67) {
            return Parsed3DModelMeta(assetId, name, "GLB", valid = false, warning = "Invalid GLB magic bytes.")
        }
        val chunkLen = bb.int
        val chunkType = bb.int
        if (chunkType != 0x4E4F534A || chunkLen <= 0 || 20 + chunkLen > bytes.size) {
            return Parsed3DModelMeta(assetId, name, "GLB", valid = false, warning = "GLB missing valid JSON chunk (v$version, $totalLen bytes).")
        }
        val jsonChunk = bytes.copyOfRange(20, 20 + chunkLen).decodeToString()
        return parseGltfJson(assetId, name, jsonChunk).copy(format = "GLB")
    }

    // ─── STEP 36: POLYFORGE 3D EXCHANGE (VERSIONED MANIFEST) ─────────

    fun exportPolyforgeManifest(manifest: PolyforgeExchangeManifest): String = manifestAdapter.toJson(manifest)

    fun importPolyforgeManifest(json: String): Result<PolyforgeExchangeManifest> = runCatching {
        val m = manifestAdapter.fromJson(json) ?: error("Empty Polyforge manifest.")
        require(m.schemaVersion.startsWith("polyforge.exchange.")) {
            "Unsupported Polyforge schema '${m.schemaVersion}'."
        }
        m
    }

    // ─── STEPS 38–40: VIRTUAL CAMERA, LIGHTING & CGI PREVIEW ─────────

    fun focalToFovDeg(focalMm: Float, sensorWidthMm: Float = 36f): Float {
        val f = focalMm.coerceIn(10f, 300f)
        return Math.toDegrees(2.0 * atan((sensorWidthMm / (2.0 * f)))).toFloat()
    }

    fun evaluateVirtualCameraAt(cam: VirtualCameraModel, timeMs: Long): VirtualCameraModel {
        if (cam.keyframes.isEmpty()) return cam
        val sorted = cam.keyframes.sortedBy { it.timeMs }
        if (timeMs <= sorted.first().timeMs) return cam.copy(pos = sorted.first().pos, rotDeg = sorted.first().rotDeg, focalMm = sorted.first().focalMm)
        if (timeMs >= sorted.last().timeMs) return cam.copy(pos = sorted.last().pos, rotDeg = sorted.last().rotDeg, focalMm = sorted.last().focalMm)
        val idx = sorted.indexOfFirst { it.timeMs >= timeMs }
        val a = sorted[idx - 1]; val b = sorted[idx]
        val t = ((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        fun lerpV(v1: Vec3, v2: Vec3) = Vec3(v1.x + (v2.x - v1.x) * t, v1.y + (v2.y - v1.y) * t, v1.z + (v2.z - v1.z) * t)
        return cam.copy(pos = lerpV(a.pos, b.pos), rotDeg = lerpV(a.rotDeg, b.rotDeg), focalMm = a.focalMm + (b.focalMm - a.focalMm) * t)
    }

    /**
     * Renders a combined software-projected 3D CGI stage (ground grid, shaded proxy cubes
     * for imported models, tracked 3D point cloud, and directional/point/spot lighting + shadow)
     * directly synced with VirtualCameraModel and optional CameraSolveResult.
     */
    fun renderCgiSceneOverlay(
        camera: VirtualCameraModel,
        lights: List<SceneLightModel>,
        models: List<Parsed3DModelMeta>,
        solve: CameraSolveResult,
        timeMs: Long,
        outW: Int,
        outH: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        if (!camera.enabled) return bmp

        val cam = evaluateVirtualCameraAt(camera, timeMs)
        val camPos = if (cam.followCameraSolve && solve.cameraPath.isNotEmpty()) {
            solve.cameraPath.minByOrNull { abs(it.timeMs - timeMs) }?.position ?: cam.pos
        } else cam.pos
        val focalNorm = cam.focalMm / cam.sensorWidthMm.coerceAtLeast(1f)
        val yaw = Math.toRadians(cam.rotDeg.y.toDouble()).toFloat()
        val pitch = Math.toRadians(cam.rotDeg.x.toDouble()).toFloat()

        fun project(p: Vec3): Pair<Float, Float>? {
            val dx = p.x - camPos.x
            val dy = p.y - camPos.y
            val dz = p.z - camPos.z
            val rx = dx * cos(yaw) - dz * sin(yaw)
            val rz1 = dx * sin(yaw) + dz * cos(yaw)
            val ry = dy * cos(pitch) - rz1 * sin(pitch)
            val rz = dy * sin(pitch) + rz1 * cos(pitch)
            if (rz <= 0.15f) return null
            val sx = outW * (0.5f + (rx * focalNorm) / rz)
            val sy = outH * (0.5f + (ry * focalNorm) / rz)
            return sx to sy
        }

        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Ground grid at y = 1.2
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.argb(95, 56, 189, 248)
        for (i in -4..4) {
            val a = project(Vec3(i.toFloat(), 1.2f, -2f))
            val b = project(Vec3(i.toFloat(), 1.2f, 10f))
            if (a != null && b != null) canvas.drawLine(a.first, a.second, b.first, b.second, paint)
            val z = i + 4f
            val c = project(Vec3(-4f, 1.2f, z))
            val d = project(Vec3(4f, 1.2f, z))
            if (c != null && d != null) canvas.drawLine(c.first, c.second, d.first, d.second, paint)
        }

        // Compute aggregate light tint & intensity for proxy geometry
        var ambR = 0.18f; var ambG = 0.20f; var ambB = 0.24f
        var keyLight = lights.firstOrNull { it.enabled && it.type != LightType.AMBIENT }
        for (l in lights.filter { it.enabled }) {
            val col = l.colorHex.toInt()
            val f = (l.intensity * 0.45f).coerceIn(0f, 1.2f)
            if (l.type == LightType.AMBIENT) {
                ambR += (Color.red(col) / 255f) * f
                ambG += (Color.green(col) / 255f) * f
                ambB += (Color.blue(col) / 255f) * f
            }
        }

        // Render shaded proxy boxes for imported 3D models (or 1 default cube if none)
        val proxies = if (models.isNotEmpty()) models.take(4) else listOf(Parsed3DModelMeta("default", "Proxy Cube", "3D", valid = true))
        proxies.forEachIndexed { idx, _ ->
            val offsetX = (idx - (proxies.size - 1) * 0.5f) * 2.0f
            val center = Vec3(offsetX, 0.35f, 3.8f)
            val shadowCenter = project(Vec3(offsetX, 1.19f, 3.8f))
            if (keyLight?.castShadows == true && shadowCenter != null) {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(90, 0, 0, 0)
                val sw = outW * 0.11f
                canvas.drawOval(shadowCenter.first - sw, shadowCenter.second - sw * 0.28f, shadowCenter.first + sw, shadowCenter.second + sw * 0.28f, paint)
            }
            val s = 0.72f
            val corners = listOf(
                Vec3(center.x - s, center.y - s, center.z - s),
                Vec3(center.x + s, center.y - s, center.z - s),
                Vec3(center.x + s, center.y + s, center.z - s),
                Vec3(center.x - s, center.y + s, center.z - s),
                Vec3(center.x - s, center.y - s, center.z + s),
                Vec3(center.x + s, center.y - s, center.z + s),
                Vec3(center.x + s, center.y + s, center.z + s),
                Vec3(center.x - s, center.y + s, center.z + s),
            )
            val p2 = corners.map(::project)
            val edges = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 4, 0 to 4, 1 to 5, 2 to 6, 3 to 7)
            val keyCol = keyLight?.colorHex?.toInt() ?: Color.WHITE
            val cr = ((ambR + (Color.red(keyCol) / 255f) * (keyLight?.intensity ?: 0.8f) * 0.6f) * 255f).toInt().coerceIn(0, 255)
            val cg = ((ambG + (Color.green(keyCol) / 255f) * (keyLight?.intensity ?: 0.8f) * 0.6f) * 255f).toInt().coerceIn(0, 255)
            val cb = ((ambB + (Color.blue(keyCol) / 255f) * (keyLight?.intensity ?: 0.8f) * 0.6f) * 255f).toInt().coerceIn(0, 255)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.argb(220, cr, cg, cb)
            for ((a, b) in edges) {
                val pa = p2[a]; val pb = p2[b]
                if (pa != null && pb != null) canvas.drawLine(pa.first, pa.second, pb.first, pb.second, paint)
            }
        }

        // Light source gizmos
        paint.style = Paint.Style.FILL
        for (l in lights.filter { it.enabled && it.type != LightType.AMBIENT }) {
            val lp = project(l.pos) ?: continue
            paint.color = l.colorHex.toInt()
            canvas.drawCircle(lp.first, lp.second, 6f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.2f
            canvas.drawCircle(lp.first, lp.second, 11f, paint)
            paint.style = Paint.Style.FILL
        }

        // 3D point cloud from Camera Solve
        for (pt in solve.pointCloud) {
            val sp = project(pt.position) ?: continue
            paint.color = if (pt.inlier) Color.argb(200, 45, 212, 191) else Color.argb(170, 245, 158, 11)
            canvas.drawCircle(sp.first, sp.second, 2.5f, paint)
        }
        return bmp
    }
}
