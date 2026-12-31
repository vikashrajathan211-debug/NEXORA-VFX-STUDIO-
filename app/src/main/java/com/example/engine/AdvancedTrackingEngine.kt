package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import com.example.core.AdvancedTrackProgress
import com.example.core.CameraPose3D
import com.example.core.CameraSolveResult
import com.example.core.CameraTrackSettings
import com.example.core.DetectedFeature
import com.example.core.ObjectTrackKeyframe
import com.example.core.ObjectTrackModel
import com.example.core.PlanarCornerKeyframe
import com.example.core.PlanarTrackModel
import com.example.core.Point2D
import com.example.core.PointCloud3D
import com.example.core.PointTrackModel
import com.example.core.PointTrackSample
import com.example.core.TrackDirection
import com.example.core.TrackingSettings
import com.example.core.Vec3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Advanced Motion Tracking Engine (Steps 21–25).
 * Implements:
 * - Step 21: Shi-Tomasi corner feature detection & single/multi-point SAD tracking
 * - Step 22: 4-corner planar surface tracking with DLT 3x3 homography & corner-pin rendering
 * - Step 23: Sparse 2D camera feature tracking & frame-to-frame motion estimation
 * - Step 24: Approximate 3D camera path, parallax point cloud, ground plane & honest warnings
 * - Step 25: Bounding-box object tracking (position/scale/rotation) with occlusion prediction & recovery
 */
object AdvancedTrackingEngine {

    // ─── STEP 21: SHI-TOMASI CORNER FEATURE DETECTOR ─────────────────

    /**
     * Detects strong corner features on a grayscale luma buffer using the minimum
     * eigenvalue (Shi-Tomasi response) of the 2x2 structure tensor with NMS.
     */
    fun detectFeaturePoints(
        luma: FloatArray,
        width: Int,
        height: Int,
        maxFeatures: Int = 24,
        minScore: Float = 12f,
        minDistancePx: Int = 14,
    ): List<DetectedFeature> {
        if (width < 12 || height < 12 || luma.size < width * height) return emptyList()
        val margin = 6
        val candidates = mutableListOf<Triple<Int, Int, Float>>()

        for (y in margin until height - margin step 2) {
            for (x in margin until width - margin step 2) {
                var ixx = 0f
                var iyy = 0f
                var ixy = 0f
                for (wy in -2..2) {
                    val row = (y + wy) * width
                    for (wx in -2..2) {
                        val idx = row + (x + wx)
                        val gx = luma[idx + 1] - luma[idx - 1]
                        val gy = luma[idx + width] - luma[idx - width]
                        ixx += gx * gx
                        iyy += gy * gy
                        ixy += gx * gy
                    }
                }
                ixx /= 25f; iyy /= 25f; ixy /= 25f
                val trace = ixx + iyy
                val diff = ixx - iyy
                val disc = sqrt(max(0f, diff * diff + 4f * ixy * ixy))
                val minEigen = 0.5f * (trace - disc)
                val response = sqrt(max(0f, minEigen))
                if (response >= minScore) {
                    candidates.add(Triple(x, y, response))
                }
            }
        }

        candidates.sortByDescending { it.third }
        val selected = mutableListOf<DetectedFeature>()
        val minDistSq = (minDistancePx * minDistancePx).toFloat()
        for ((cx, cy, score) in candidates) {
            if (selected.size >= maxFeatures) break
            val tooClose = selected.any { f ->
                val dx = f.x * width - cx
                val dy = f.y * height - cy
                dx * dx + dy * dy < minDistSq
            }
            if (!tooClose) {
                selected.add(
                    DetectedFeature(
                        x = (cx.toFloat() / width.toFloat()).coerceIn(0.02f, 0.98f),
                        y = (cy.toFloat() / height.toFloat()).coerceIn(0.02f, 0.98f),
                        score = score,
                    )
                )
            }
        }
        return selected
    }

    /**
     * Tracks a single normalized point from refLuma into targetLuma via SAD template matching.
     */
    fun trackPointStep(
        refLuma: FloatArray,
        refW: Int,
        refH: Int,
        normX: Float,
        normY: Float,
        targetLuma: FloatArray,
        targetW: Int,
        targetH: Int,
        patchRadiusPx: Int = 10,
        searchRadiusPx: Int = 18,
    ): Pair<Point2D, Float> {
        val kf = MotionTrackerEngine.trackSingleStep(
            refLuma = refLuma,
            refW = refW,
            refH = refH,
            refCenterX = normX * refW,
            refCenterY = normY * refH,
            targetLuma = targetLuma,
            targetW = targetW,
            targetH = targetH,
            settings = TrackingSettings(
                enabled = true,
                trackPosition = true,
                trackScale = false,
                trackRotation = false,
                patchRadiusPx = patchRadiusPx,
                searchRadiusPx = searchRadiusPx,
            ),
        )
        val nx = (normX + kf.offsetX).coerceIn(0.01f, 0.99f)
        val ny = (normY + kf.offsetY).coerceIn(0.01f, 0.99f)
        return Point2D(nx, ny) to kf.confidence
    }

    suspend fun trackMultiPoints(
        tracks: List<PointTrackModel>,
        startTimeMs: Long,
        endTimeMs: Long,
        stepMs: Long,
        direction: TrackDirection,
        frameLoader: suspend (Long) -> Bitmap?,
        onProgress: (AdvancedTrackProgress) -> Unit,
    ): Map<String, List<PointTrackSample>> = withContext(Dispatchers.Default) {
        if (tracks.isEmpty()) return@withContext emptyMap()
        val safeStep = stepMs.coerceAtLeast(40L)
        val timestamps = buildTimestamps(startTimeMs, endTimeMs, safeStep, direction)
        if (timestamps.size < 2) return@withContext emptyMap()

        val firstBmp = frameLoader(timestamps.first()) ?: return@withContext emptyMap()
        var prevLuma = MotionTrackerEngine.toGrayscaleBuffer(firstBmp)
        var prevW = firstBmp.width
        var prevH = firstBmp.height
        firstBmp.recycle()

        val currentPos = tracks.associate { it.id to Point2D(it.anchorX, it.anchorY) }.toMutableMap()
        val results = tracks.associate { track ->
            track.id to mutableListOf(
                PointTrackSample(timestamps.first(), track.anchorX, track.anchorY, confidence = 1f)
            )
        }

        for (i in 1 until timestamps.size) {
            coroutineContext.ensureActive()
            val t = timestamps[i]
            onProgress(
                AdvancedTrackProgress(
                    active = true,
                    taskLabel = "Point Track",
                    fraction = i.toFloat() / (timestamps.size - 1).coerceAtLeast(1),
                    statusText = "Tracking ${tracks.size} pt(s) @ ${t}ms",
                )
            )
            val bmp = frameLoader(t) ?: continue
            val currLuma = MotionTrackerEngine.toGrayscaleBuffer(bmp)
            val currW = bmp.width
            val currH = bmp.height
            bmp.recycle()

            for (track in tracks) {
                val prevPt = currentPos[track.id] ?: continue
                val (nextPt, conf) = trackPointStep(
                    refLuma = prevLuma,
                    refW = prevW,
                    refH = prevH,
                    normX = prevPt.x,
                    normY = prevPt.y,
                    targetLuma = currLuma,
                    targetW = currW,
                    targetH = currH,
                    patchRadiusPx = track.patchRadiusPx,
                    searchRadiusPx = track.searchRadiusPx,
                )
                currentPos[track.id] = nextPt
                results[track.id]?.add(PointTrackSample(t, nextPt.x, nextPt.y, confidence = conf))
            }

            prevLuma = currLuma
            prevW = currW
            prevH = currH
        }

        onProgress(AdvancedTrackProgress(active = false, statusText = "Point tracking complete"))
        results.mapValues { (_, list) -> list.sortedBy { it.timeMs } }
    }

    // ─── STEP 22: PLANAR TRACKING & CORNER PIN ───────────────────────

    fun trackPlanarStep(
        prevLuma: FloatArray,
        prevW: Int,
        prevH: Int,
        currLuma: FloatArray,
        currW: Int,
        currH: Int,
        refQuad: List<Point2D>,
        prevQuad: List<Point2D>,
        timeMs: Long,
        minConfidenceThreshold: Float = 0.42f,
    ): PlanarCornerKeyframe {
        val tracked = prevQuad.map { pt ->
            trackPointStep(prevLuma, prevW, prevH, pt.x, pt.y, currLuma, currW, currH, 10, 20)
        }
        val pts = tracked.map { it.first }
        val avgConf = tracked.map { it.second }.average().toFloat()
        val quadOk = HomographyMath.isQuadValid(pts[0], pts[1], pts[2], pts[3])
        val h = if (quadOk) HomographyMath.solveHomography4Points(refQuad, pts) else null
        val lost = !quadOk || h == null || avgConf < minConfidenceThreshold

        return if (lost) {
            // Retain previous valid corners on loss-of-track to avoid exploding quad
            val fallbackH = HomographyMath.solveHomography4Points(refQuad, prevQuad)
                ?: listOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
            PlanarCornerKeyframe(
                timeMs = timeMs,
                topLeft = prevQuad[0],
                topRight = prevQuad[1],
                bottomRight = prevQuad[2],
                bottomLeft = prevQuad[3],
                confidence = avgConf,
                homography = fallbackH,
                lostTrack = true,
            )
        } else {
            PlanarCornerKeyframe(
                timeMs = timeMs,
                topLeft = pts[0],
                topRight = pts[1],
                bottomRight = pts[2],
                bottomLeft = pts[3],
                confidence = avgConf,
                homography = h!!,
                lostTrack = false,
            )
        }
    }

    suspend fun trackPlanarSequence(
        plane: PlanarTrackModel,
        startTimeMs: Long,
        endTimeMs: Long,
        stepMs: Long,
        direction: TrackDirection,
        frameLoader: suspend (Long) -> Bitmap?,
        onProgress: (AdvancedTrackProgress) -> Unit,
    ): List<PlanarCornerKeyframe> = withContext(Dispatchers.Default) {
        val timestamps = buildTimestamps(startTimeMs, endTimeMs, stepMs.coerceAtLeast(40L), direction)
        if (timestamps.size < 2) return@withContext emptyList()
        val refQuad = listOf(plane.refTopLeft, plane.refTopRight, plane.refBottomRight, plane.refBottomLeft)

        val firstBmp = frameLoader(timestamps.first()) ?: return@withContext emptyList()
        var prevLuma = MotionTrackerEngine.toGrayscaleBuffer(firstBmp)
        var prevW = firstBmp.width
        var prevH = firstBmp.height
        firstBmp.recycle()

        var prevQuad = refQuad
        val out = mutableListOf(
            PlanarCornerKeyframe(
                timeMs = timestamps.first(),
                topLeft = refQuad[0],
                topRight = refQuad[1],
                bottomRight = refQuad[2],
                bottomLeft = refQuad[3],
                confidence = 1f,
            )
        )

        for (i in 1 until timestamps.size) {
            coroutineContext.ensureActive()
            val t = timestamps[i]
            onProgress(
                AdvancedTrackProgress(
                    active = true,
                    taskLabel = "Planar Track",
                    fraction = i.toFloat() / (timestamps.size - 1).coerceAtLeast(1),
                    statusText = "Solving homography @ ${t}ms",
                )
            )
            val bmp = frameLoader(t) ?: continue
            val currLuma = MotionTrackerEngine.toGrayscaleBuffer(bmp)
            val currW = bmp.width
            val currH = bmp.height
            bmp.recycle()

            val kf = trackPlanarStep(
                prevLuma, prevW, prevH, currLuma, currW, currH,
                refQuad, prevQuad, t, plane.minConfidenceThreshold,
            )
            out.add(kf)
            if (!kf.lostTrack) {
                prevQuad = listOf(kf.topLeft, kf.topRight, kf.bottomRight, kf.bottomLeft)
            }
            prevLuma = currLuma
            prevW = currW
            prevH = currH
        }
        onProgress(AdvancedTrackProgress(active = false, statusText = "Planar track complete"))
        out.sortedBy { it.timeMs }
    }

    fun evaluatePlanarAt(plane: PlanarTrackModel, timeMs: Long): PlanarCornerKeyframe {
        if (plane.keyframes.isEmpty()) {
            return PlanarCornerKeyframe(
                timeMs = timeMs,
                topLeft = plane.refTopLeft,
                topRight = plane.refTopRight,
                bottomRight = plane.refBottomRight,
                bottomLeft = plane.refBottomLeft,
            )
        }
        val sorted = plane.keyframes.sortedBy { it.timeMs }
        if (timeMs <= sorted.first().timeMs) return sorted.first()
        if (timeMs >= sorted.last().timeMs) return sorted.last()
        val idx = sorted.indexOfFirst { it.timeMs >= timeMs }
        val a = sorted[idx - 1]
        val b = sorted[idx]
        val t = ((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        fun lerpPt(p1: Point2D, p2: Point2D) = Point2D(p1.x + (p2.x - p1.x) * t, p1.y + (p2.y - p1.y) * t)
        val tl = lerpPt(a.topLeft, b.topLeft)
        val tr = lerpPt(a.topRight, b.topRight)
        val br = lerpPt(a.bottomRight, b.bottomRight)
        val bl = lerpPt(a.bottomLeft, b.bottomLeft)
        val ref = listOf(plane.refTopLeft, plane.refTopRight, plane.refBottomRight, plane.refBottomLeft)
        val h = HomographyMath.solveHomography4Points(ref, listOf(tl, tr, br, bl)) ?: a.homography
        return PlanarCornerKeyframe(
            timeMs = timeMs,
            topLeft = tl, topRight = tr, bottomRight = br, bottomLeft = bl,
            confidence = a.confidence + (b.confidence - a.confidence) * t,
            homography = h,
            lostTrack = a.lostTrack || b.lostTrack,
        )
    }

    /**
     * Composites a screen-replacement Bitmap or solid/text card into a canvas using real 4-point
     * perspective Matrix.setPolyToPoly corner-pin mapping.
     */
    fun renderCornerPinOverlay(
        canvas: Canvas,
        plane: PlanarTrackModel,
        timeMs: Long,
        outW: Int,
        outH: Int,
        replacementBitmap: Bitmap? = null,
    ) {
        if (!plane.enabled) return
        val kf = evaluatePlanarAt(plane, timeMs)
        val dst = floatArrayOf(
            kf.topLeft.x * outW, kf.topLeft.y * outH,
            kf.topRight.x * outW, kf.topRight.y * outH,
            kf.bottomRight.x * outW, kf.bottomRight.y * outH,
            kf.bottomLeft.x * outW, kf.bottomLeft.y * outH,
        )
        val alphaInt = (plane.screenReplaceOpacity.coerceIn(0f, 1f) * 255).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = alphaInt }

        if (replacementBitmap != null && !replacementBitmap.isRecycled) {
            val src = floatArrayOf(
                0f, 0f,
                replacementBitmap.width.toFloat(), 0f,
                replacementBitmap.width.toFloat(), replacementBitmap.height.toFloat(),
                0f, replacementBitmap.height.toFloat(),
            )
            val mat = Matrix()
            if (mat.setPolyToPoly(src, 0, dst, 0, 4)) {
                canvas.save()
                canvas.concat(mat)
                canvas.drawBitmap(replacementBitmap, 0f, 0f, paint)
                canvas.restore()
            }
        } else if (plane.screenReplaceColorHex != null || !plane.screenReplaceText.isNullOrBlank()) {
            val path = Path().apply {
                moveTo(dst[0], dst[1])
                lineTo(dst[2], dst[3])
                lineTo(dst[4], dst[5])
                lineTo(dst[6], dst[7])
                close()
            }
            if (plane.screenReplaceColorHex != null) {
                paint.color = plane.screenReplaceColorHex.toInt()
                paint.alpha = alphaInt
                paint.style = Paint.Style.FILL
                canvas.drawPath(path, paint)
            }
            if (!plane.screenReplaceText.isNullOrBlank()) {
                val src = floatArrayOf(0f, 0f, 200f, 0f, 200f, 100f, 0f, 100f)
                val mat = Matrix()
                if (mat.setPolyToPoly(src, 0, dst, 0, 4)) {
                    canvas.save()
                    canvas.concat(mat)
                    paint.color = Color.WHITE
                    paint.alpha = alphaInt
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = 24f
                    canvas.drawText(plane.screenReplaceText, 100f, 58f, paint)
                    canvas.restore()
                }
            }
        }
    }

    // ─── STEPS 23 & 24: CAMERA TRACKING & 3D CAMERA SOLVING ──────────

    /**
     * Runs sparse 2D feature tracking + approximate 3D camera path reconstruction,
     * parallax-depth point cloud triangulation, ground plane fitting, and reprojection
     * error estimation. Emits honest warnings when parallax or feature count is insufficient.
     */
    suspend fun solveCameraMotion(
        settings: CameraTrackSettings,
        frameWidth: Int,
        frameHeight: Int,
        startTimeMs: Long,
        endTimeMs: Long,
        stepMs: Long,
        frameLoader: suspend (Long) -> Bitmap?,
        onProgress: (AdvancedTrackProgress) -> Unit,
    ): CameraSolveResult = withContext(Dispatchers.Default) {
        val timestamps = buildTimestamps(startTimeMs, endTimeMs, stepMs.coerceAtLeast(100L), TrackDirection.FORWARD).take(45)
        if (timestamps.size < 2) {
            return@withContext CameraSolveResult(
                solved = false,
                qualityLabel = "Insufficient Frames",
                warnings = listOf("Need at least 2 distinct frames to analyze camera motion."),
            )
        }

        val warnings = mutableListOf<String>()
        val firstBmp = frameLoader(timestamps.first())
            ?: return@withContext CameraSolveResult(
                solved = false,
                qualityLabel = "No Footage",
                warnings = listOf("Unable to decode initial video/image frame for camera tracking."),
            )
        var prevLuma = MotionTrackerEngine.toGrayscaleBuffer(firstBmp)
        var prevW = firstBmp.width
        var prevH = firstBmp.height
        firstBmp.recycle()

        val initialFeatures = detectFeaturePoints(prevLuma, prevW, prevH, settings.maxFeatures, settings.minFeatureScore)
        if (initialFeatures.size < 6) {
            warnings.add("Low texture: detected only ${initialFeatures.size} corner features (recommend >= 12).")
        }

        // Track each feature id across frames
        data class TrackBuf(val id: Int, val samples: MutableList<Pair<Long, Point2D>>, var alive: Boolean = true)
        val buffers = initialFeatures.mapIndexed { idx, f ->
            TrackBuf(idx, mutableListOf(timestamps.first() to Point2D(f.x, f.y)))
        }

        val focalPx = if (settings.assumeFixedFocal) {
            (settings.manualFocalMm / settings.sensorWidthMm.coerceAtLeast(1f)) * frameWidth.coerceAtLeast(640)
        } else {
            frameWidth.coerceAtLeast(640) * 0.95f
        }
        val poses = mutableListOf(
            CameraPose3D(
                timeMs = timestamps.first(),
                position = Vec3(0f, 0f, 0f),
                rotationDeg = Vec3(0f, 0f, 0f),
                focalLengthPx = focalPx,
                trackedFeatureCount = initialFeatures.size,
            )
        )

        var camX = 0f; var camY = 0f; var camZ = 0f
        var yaw = 0f; var pitch = 0f; var roll = 0f
        var totalMotionAccum = 0f
        var featCountSum = initialFeatures.size

        for (i in 1 until timestamps.size) {
            coroutineContext.ensureActive()
            val t = timestamps[i]
            onProgress(
                AdvancedTrackProgress(
                    active = true,
                    taskLabel = "Camera Solve",
                    fraction = i.toFloat() / (timestamps.size - 1).coerceAtLeast(1),
                    statusText = "Analyzing frame ${i + 1}/${timestamps.size}",
                )
            )
            val bmp = frameLoader(t) ?: continue
            val currLuma = MotionTrackerEngine.toGrayscaleBuffer(bmp)
            val currW = bmp.width
            val currH = bmp.height
            bmp.recycle()

            val prevPts = mutableListOf<Point2D>()
            val currPts = mutableListOf<Point2D>()
            for (tb in buffers) {
                if (!tb.alive) continue
                val last = tb.samples.last().second
                val (nextPt, conf) = trackPointStep(prevLuma, prevW, prevH, last.x, last.y, currLuma, currW, currH, 8, 16)
                if (conf >= 0.35f) {
                    prevPts.add(last)
                    currPts.add(nextPt)
                    tb.samples.add(t to nextPt)
                } else {
                    tb.alive = false
                }
            }

            val est = HomographyMath.estimateSimilarity2D(prevPts, currPts)
            val motionMag = hypot(est.dx, est.dy) + abs(est.scale - 1f)
            totalMotionAccum += motionMag
            featCountSum += currPts.size

            // Approximate camera translation (inverted optical flow) & rotation integration
            val smooth = (1f - settings.smoothingFactor.coerceIn(0f, 0.85f))
            camX -= est.dx * 3.2f * smooth
            camY -= est.dy * 2.4f * smooth
            camZ += (est.scale - 1f) * 6.0f * smooth
            roll -= est.rotationDeg * smooth
            yaw -= est.dx * 28f * smooth
            pitch += est.dy * 18f * smooth

            poses.add(
                CameraPose3D(
                    timeMs = t,
                    position = Vec3(camX, camY, camZ),
                    rotationDeg = Vec3(pitch, yaw, roll),
                    focalLengthPx = focalPx,
                    trackedFeatureCount = currPts.size,
                    residualPx = (1f - est.inlierRatio) * 6f,
                )
            )
            prevLuma = currLuma
            prevW = currW
            prevH = currH
        }

        val validTracks = buffers.filter { it.samples.size >= settings.minTrackFrames.coerceAtLeast(2) }
        if (totalMotionAccum < 0.025f) {
            warnings.add("Minimal camera parallax detected (static shot or single frame). 3D depth estimates are unreliable.")
        }
        if (validTracks.size < 4) {
            warnings.add("Only ${validTracks.size} long-lived feature track(s) survived. Consider higher-contrast footage.")
        }

        // Approximate parallax-based 3D point cloud reconstruction
        val cloud = validTracks.map { tb ->
            val first = tb.samples.first().second
            val last = tb.samples.last().second
            val flowMag = hypot(last.x - first.x, last.y - first.y)
            val depth = if (flowMag > 0.005f && totalMotionAccum > 0.02f) {
                (totalMotionAccum * 1.4f / flowMag).coerceIn(1.2f, 18f)
            } else {
                8f
            }
            val pos = Vec3(
                x = (first.x - 0.5f) * depth * 1.3f,
                y = (first.y - 0.5f) * depth * 0.9f,
                z = depth,
            )
            val reprojected = HomographyMath.projectToScreen(pos, poses.first().position, focalPx / frameWidth.coerceAtLeast(640))
            val errPx = if (reprojected != null) {
                hypot((reprojected.x - first.x) * frameWidth, (reprojected.y - first.y) * frameHeight)
            } else 4f
            PointCloud3D(
                position = pos,
                reprojectionErrorPx = errPx,
                trackLength = tb.samples.size,
                inlier = errPx < 12f,
            )
        }

        val groundPlane = HomographyMath.fitGroundPlane(cloud.map { it.position })
        if (!groundPlane.valid) {
            warnings.add("Could not fit a reliable ground plane from the 3D point cloud.")
        }
        val rmse = HomographyMath.computeRmsePx(cloud, frameWidth, frameHeight)
        val solved = validTracks.size >= 4 && totalMotionAccum >= 0.015f
        val quality = when {
            !solved -> "Low / Insufficient Parallax"
            rmse < 2.5f && warnings.isEmpty() -> "Good (Approx.)"
            rmse < 6f -> "Fair (Approx.)"
            else -> "Weak Solve"
        }

        val focal35mm = (focalPx / frameWidth.coerceAtLeast(640)) * settings.sensorWidthMm
        if (!warnings.any { it.contains("Approximate", ignoreCase = true) }) {
            warnings.add("Note: 3D solve uses lightweight monocular optical-flow approximation (not full bundle adjustment).")
        }

        onProgress(AdvancedTrackProgress(active = false, statusText = "Camera solve: $quality"))
        CameraSolveResult(
            solved = solved,
            qualityLabel = quality,
            focalLengthPx = focalPx,
            focalLength35mmEq = focal35mm,
            rmseReprojectionPx = rmse,
            avgTrackedFeatures = featCountSum.toFloat() / poses.size.coerceAtLeast(1),
            baselineParallax = totalMotionAccum,
            cameraPath = poses,
            featureSamples2D = initialFeatures.map { Point2D(it.x, it.y) },
            pointCloud = cloud,
            groundPlane = groundPlane,
            warnings = warnings,
            solvedAtMs = System.currentTimeMillis(),
        )
    }

    // ─── STEP 25: OBJECT TRACKING WITH OCCLUSION & RECOVERY ──────────

    suspend fun trackObjectSequence(
        obj: ObjectTrackModel,
        startTimeMs: Long,
        endTimeMs: Long,
        stepMs: Long,
        direction: TrackDirection,
        frameLoader: suspend (Long) -> Bitmap?,
        onProgress: (AdvancedTrackProgress) -> Unit,
    ): List<ObjectTrackKeyframe> = withContext(Dispatchers.Default) {
        val timestamps = buildTimestamps(startTimeMs, endTimeMs, stepMs.coerceAtLeast(50L), direction)
        if (timestamps.size < 2) return@withContext emptyList()

        val firstBmp = frameLoader(timestamps.first()) ?: return@withContext emptyList()
        val refLuma = MotionTrackerEngine.toGrayscaleBuffer(firstBmp)
        val refW = firstBmp.width
        val refH = firstBmp.height
        firstBmp.recycle()

        var currCx = obj.initialCenterX
        var currCy = obj.initialCenterY
        var currW = obj.initialWidth
        var currH = obj.initialHeight
        var currScale = 1f
        var currRot = 0f
        var velX = 0f
        var velY = 0f
        var wasOccluded = false

        val keys = mutableListOf(
            ObjectTrackKeyframe(
                timeMs = timestamps.first(),
                centerX = currCx, centerY = currCy,
                boxWidth = currW, boxHeight = currH,
                rotationDeg = 0f, scale = 1f, confidence = 1f,
            )
        )

        for (i in 1 until timestamps.size) {
            coroutineContext.ensureActive()
            val t = timestamps[i]
            onProgress(
                AdvancedTrackProgress(
                    active = true,
                    taskLabel = "Object Track",
                    fraction = i.toFloat() / (timestamps.size - 1).coerceAtLeast(1),
                    statusText = if (wasOccluded) "Re-acquiring target @ ${t}ms" else "Tracking object @ ${t}ms",
                )
            )
            val bmp = frameLoader(t) ?: continue
            val targetLuma = MotionTrackerEngine.toGrayscaleBuffer(bmp)
            val tw = bmp.width
            val th = bmp.height
            bmp.recycle()

            val searchRad = if (wasOccluded) 32 else 18
            val patchRad = (min(currW * tw, currH * th) * 0.28f).toInt().coerceIn(8, 18)
            val predCx = (currCx + velX).coerceIn(0.05f, 0.95f)
            val predCy = (currCy + velY).coerceIn(0.05f, 0.95f)

            val match = MotionTrackerEngine.trackSingleStep(
                refLuma = refLuma,
                refW = refW,
                refH = refH,
                refCenterX = obj.initialCenterX * refW,
                refCenterY = obj.initialCenterY * refH,
                targetLuma = targetLuma,
                targetW = tw,
                targetH = th,
                settings = TrackingSettings(
                    enabled = true,
                    trackPosition = true,
                    trackScale = obj.trackScale,
                    trackRotation = obj.trackRotation,
                    anchorX = predCx,
                    anchorY = predCy,
                    patchRadiusPx = patchRad,
                    searchRadiusPx = searchRad,
                ),
            )

            val candidateX = (obj.initialCenterX + match.offsetX).coerceIn(0.04f, 0.96f)
            val candidateY = (obj.initialCenterY + match.offsetY).coerceIn(0.04f, 0.96f)
            val isOccluded = match.confidence < obj.occlusionThreshold

            val recovered = wasOccluded && !isOccluded
            if (isOccluded) {
                // Constant-velocity prediction holds bounding box across temporary occlusion
                currCx = predCx
                currCy = predCy
                velX *= 0.85f
                velY *= 0.85f
            } else {
                velX = (candidateX - currCx) * 0.6f + velX * 0.4f
                velY = (candidateY - currCy) * 0.6f + velY * 0.4f
                currCx = candidateX
                currCy = candidateY
                currScale = (currScale * 0.5f + match.scale * 0.5f).coerceIn(0.4f, 2.5f)
                currRot = match.rotationDeg
                currW = (obj.initialWidth * currScale).coerceIn(0.05f, 0.95f)
                currH = (obj.initialHeight * currScale).coerceIn(0.05f, 0.95f)
            }
            wasOccluded = isOccluded

            keys.add(
                ObjectTrackKeyframe(
                    timeMs = t,
                    centerX = currCx,
                    centerY = currCy,
                    boxWidth = currW,
                    boxHeight = currH,
                    rotationDeg = currRot,
                    scale = currScale,
                    confidence = match.confidence,
                    occluded = isOccluded,
                    recovered = recovered,
                )
            )
        }
        onProgress(AdvancedTrackProgress(active = false, statusText = "Object track complete"))
        keys.sortedBy { it.timeMs }
    }

    fun evaluateObjectAt(obj: ObjectTrackModel, timeMs: Long): ObjectTrackKeyframe {
        if (obj.keyframes.isEmpty()) {
            return ObjectTrackKeyframe(
                timeMs = timeMs,
                centerX = obj.initialCenterX,
                centerY = obj.initialCenterY,
                boxWidth = obj.initialWidth,
                boxHeight = obj.initialHeight,
            )
        }
        val sorted = obj.keyframes.sortedBy { it.timeMs }
        if (timeMs <= sorted.first().timeMs) return sorted.first()
        if (timeMs >= sorted.last().timeMs) return sorted.last()
        val idx = sorted.indexOfFirst { it.timeMs >= timeMs }
        val a = sorted[idx - 1]
        val b = sorted[idx]
        val t = ((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
        return ObjectTrackKeyframe(
            timeMs = timeMs,
            centerX = a.centerX + (b.centerX - a.centerX) * t,
            centerY = a.centerY + (b.centerY - a.centerY) * t,
            boxWidth = a.boxWidth + (b.boxWidth - a.boxWidth) * t,
            boxHeight = a.boxHeight + (b.boxHeight - a.boxHeight) * t,
            rotationDeg = a.rotationDeg + (b.rotationDeg - a.rotationDeg) * t,
            scale = a.scale + (b.scale - a.scale) * t,
            confidence = a.confidence + (b.confidence - a.confidence) * t,
            occluded = a.occluded || b.occluded,
        )
    }

    // ─── EXPORT TRACKING & CAMERA DATA (CSV / JSON) ──────────────────

    fun exportPointTracksCsv(tracks: List<PointTrackModel>, outFile: File): File {
        val sb = StringBuilder("track_name,time_ms,x_norm,y_norm,confidence,manual\n")
        for (tr in tracks) {
            for (s in tr.samples) {
                sb.append(
                    String.format(
                        Locale.US, "%s,%d,%.5f,%.5f,%.3f,%b\n",
                        tr.name, s.timeMs, s.x, s.y, s.confidence, s.manualCorrection
                    )
                )
            }
        }
        outFile.writeText(sb.toString())
        return outFile
    }

    fun exportPlanarCornerPinJson(plane: PlanarTrackModel, outFile: File): File {
        val sb = StringBuilder("{\n  \"name\": \"${plane.name}\",\n  \"keyframes\": [\n")
        plane.keyframes.forEachIndexed { idx, kf ->
            val hStr = kf.homography.joinToString(",") { String.format(Locale.US, "%.5f", it) }
            sb.append(
                String.format(
                    Locale.US,
                    "    {\"timeMs\":%d,\"tl\":[%.4f,%.4f],\"tr\":[%.4f,%.4f],\"br\":[%.4f,%.4f],\"bl\":[%.4f,%.4f],\"conf\":%.3f,\"lost\":%b,\"H\":[%s]}%s\n",
                    kf.timeMs, kf.topLeft.x, kf.topLeft.y, kf.topRight.x, kf.topRight.y,
                    kf.bottomRight.x, kf.bottomRight.y, kf.bottomLeft.x, kf.bottomLeft.y,
                    kf.confidence, kf.lostTrack, hStr,
                    if (idx < plane.keyframes.lastIndex) "," else "",
                )
            )
        }
        sb.append("  ]\n}\n")
        outFile.writeText(sb.toString())
        return outFile
    }

    fun exportCameraSolveJson(solve: CameraSolveResult, outFile: File): File {
        val sb = StringBuilder("{\n")
        sb.append(
            String.format(
                Locale.US,
                "  \"solved\":%b,\"quality\":\"%s\",\"focalPx\":%.2f,\"focal35mm\":%.2f,\"rmsePx\":%.3f,\n",
                solve.solved, solve.qualityLabel, solve.focalLengthPx, solve.focalLength35mmEq, solve.rmseReprojectionPx
            )
        )
        sb.append("  \"note\":\"Monocular optical-flow approximation\",\n  \"poses\":[\n")
        solve.cameraPath.forEachIndexed { idx, p ->
            sb.append(
                String.format(
                    Locale.US,
                    "    {\"t\":%d,\"pos\":[%.4f,%.4f,%.4f],\"rotDeg\":[%.2f,%.2f,%.2f],\"feats\":%d}%s\n",
                    p.timeMs, p.position.x, p.position.y, p.position.z,
                    p.rotationDeg.x, p.rotationDeg.y, p.rotationDeg.z, p.trackedFeatureCount,
                    if (idx < solve.cameraPath.lastIndex) "," else "",
                )
            )
        }
        sb.append("  ]\n}\n")
        outFile.writeText(sb.toString())
        return outFile
    }

    private fun buildTimestamps(startMs: Long, endMs: Long, stepMs: Long, dir: TrackDirection): List<Long> {
        val out = mutableListOf<Long>()
        if (dir == TrackDirection.FORWARD) {
            var t = startMs
            val target = max(startMs, endMs)
            while (t <= target && out.size < 90) { out.add(t); t += stepMs }
            if (out.isNotEmpty() && out.last() < target && out.size < 90) out.add(target)
        } else {
            var t = startMs
            val target = min(startMs, endMs)
            while (t >= target && out.size < 90) { out.add(t); t -= stepMs }
            if (out.isNotEmpty() && out.last() > target && out.size < 90) out.add(target)
        }
        return out
    }
}
