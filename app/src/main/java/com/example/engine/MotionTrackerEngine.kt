package com.example.engine

import android.graphics.Bitmap
import com.example.core.TrackDirection
import com.example.core.TrackingKeyframe
import com.example.core.TrackingProgressState
import com.example.core.TrackingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Real Pixel Motion Mask Tracking Engine (Step 20).
 * Uses grayscale luma patch Sum-of-Absolute-Differences (SAD) template matching
 * to track Position (X/Y), Scale, and Rotation forward or backward across frames
 * with real normalized confidence scores.
 */
object MotionTrackerEngine {

    fun toGrayscaleBuffer(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        return FloatArray(w * h) { i ->
            val p = px[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            0.299f * r + 0.587f * g + 0.114f * b
        }
    }

    private fun sampleLumaBilinear(buf: FloatArray, w: Int, h: Int, x: Float, y: Float): Float {
        val cx = x.coerceIn(0f, (w - 1).toFloat())
        val cy = y.coerceIn(0f, (h - 1).toFloat())
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = min(x0 + 1, w - 1)
        val y1 = min(y0 + 1, h - 1)
        val fx = cx - x0
        val fy = cy - y0
        val v00 = buf[y0 * w + x0]
        val v10 = buf[y0 * w + x1]
        val v01 = buf[y1 * w + x0]
        val v11 = buf[y1 * w + x1]
        val top = v00 + (v10 - v00) * fx
        val bot = v01 + (v11 - v01) * fx
        return top + (bot - top) * fy
    }

    /**
     * Tracks a single step from template luma patch at (refX, refY) into target frame.
     * Returns (bestX, bestY, bestScale, bestRotDeg, confidence 0..1).
     */
    fun trackSingleStep(
        refLuma: FloatArray,
        refW: Int,
        refH: Int,
        refCenterX: Float,
        refCenterY: Float,
        targetLuma: FloatArray,
        targetW: Int,
        targetH: Int,
        settings: TrackingSettings,
    ): TrackingKeyframe {
        val patchR = settings.patchRadiusPx.coerceIn(6, 20)
        val searchR = settings.searchRadiusPx.coerceIn(8, 36)
        val step = 2

        // Build reference patch grid
        val patchPoints = mutableListOf<Pair<Int, Int>>()
        for (dy in -patchR..patchR step step) {
            for (dx in -patchR..patchR step step) {
                patchPoints.add(dx to dy)
            }
        }
        val refSamples = FloatArray(patchPoints.size) { idx ->
            val (dx, dy) = patchPoints[idx]
            sampleLumaBilinear(refLuma, refW, refH, refCenterX + dx, refCenterY + dy)
        }

        fun scoreCandidate(cx: Float, cy: Float, scale: Float, rotDeg: Float): Float {
            val rad = Math.toRadians(rotDeg.toDouble())
            val c = cos(rad).toFloat()
            val s = sin(rad).toFloat()
            var sad = 0f
            for (idx in patchPoints.indices) {
                val (dx, dy) = patchPoints[idx]
                val rx = (dx * c - dy * s) * scale
                val ry = (dx * s + dy * c) * scale
                val tVal = sampleLumaBilinear(targetLuma, targetW, targetH, cx + rx, cy + ry)
                sad += abs(refSamples[idx] - tVal)
            }
            return sad / max(1, patchPoints.size)
        }

        // Coarse position search
        var bestX = refCenterX
        var bestY = refCenterY
        var bestScore = Float.MAX_VALUE
        if (settings.trackPosition) {
            for (sy in -searchR..searchR step 2) {
                val cy = (refCenterY + sy).coerceIn(patchR.toFloat(), (targetH - patchR).toFloat())
                for (sx in -searchR..searchR step 2) {
                    val cx = (refCenterX + sx).coerceIn(patchR.toFloat(), (targetW - patchR).toFloat())
                    val sc = scoreCandidate(cx, cy, 1f, 0f)
                    if (sc < bestScore) {
                        bestScore = sc
                        bestX = cx
                        bestY = cy
                    }
                }
            }
            // Fine 1px refinement
            val baseX = bestX
            val baseY = bestY
            for (sy in -1..1) {
                for (sx in -1..1) {
                    val cx = (baseX + sx).coerceIn(patchR.toFloat(), (targetW - patchR).toFloat())
                    val cy = (baseY + sy).coerceIn(patchR.toFloat(), (targetH - patchR).toFloat())
                    val sc = scoreCandidate(cx, cy, 1f, 0f)
                    if (sc < bestScore) {
                        bestScore = sc
                        bestX = cx
                        bestY = cy
                    }
                }
            }
        } else {
            bestScore = scoreCandidate(bestX, bestY, 1f, 0f)
        }

        // Scale & rotation refinement
        var bestScale = 1f
        if (settings.trackScale) {
            for (candidate in floatArrayOf(0.94f, 0.97f, 1.0f, 1.03f, 1.06f)) {
                val sc = scoreCandidate(bestX, bestY, candidate, 0f)
                if (sc < bestScore) {
                    bestScore = sc
                    bestScale = candidate
                }
            }
        }

        var bestRot = 0f
        if (settings.trackRotation) {
            for (angle in floatArrayOf(-6f, -3f, 0f, 3f, 6f)) {
                val sc = scoreCandidate(bestX, bestY, bestScale, angle)
                if (sc < bestScore) {
                    bestScore = sc
                    bestRot = angle
                }
            }
        }

        val confidence = (1f - (bestScore / 95f)).coerceIn(0f, 1f)
        return TrackingKeyframe(
            timeMs = 0L,
            offsetX = (bestX - refCenterX) / max(1, targetW).toFloat(),
            offsetY = (bestY - refCenterY) / max(1, targetH).toFloat(),
            scale = bestScale,
            rotationDeg = bestRot,
            confidence = confidence,
        )
    }

    suspend fun trackSequence(
        settings: TrackingSettings,
        startTimeMs: Long,
        endTimeMs: Long,
        stepMs: Long,
        direction: TrackDirection,
        frameLoader: (Long) -> Bitmap?,
        onProgress: (TrackingProgressState) -> Unit,
    ): List<TrackingKeyframe> = withContext(Dispatchers.Default) {
        val times = mutableListOf<Long>()
        val safeStep = stepMs.coerceAtLeast(33L)
        if (direction == TrackDirection.FORWARD) {
            var t = startTimeMs
            while (t <= endTimeMs) {
                times.add(t)
                t += safeStep
            }
        } else {
            var t = startTimeMs
            while (t >= endTimeMs) {
                times.add(t)
                t -= safeStep
            }
        }
        if (times.isEmpty()) return@withContext emptyList()

        val results = mutableListOf<TrackingKeyframe>()
        val firstBmp = frameLoader(times.first()) ?: run {
            onProgress(TrackingProgressState(active = false, error = "Could not extract reference video frame for tracking."))
            return@withContext emptyList()
        }

        val tw = min(192, firstBmp.width)
        val th = max(1, (firstBmp.height * (tw.toFloat() / firstBmp.width.coerceAtLeast(1))).roundToInt())
        var refBmp = Bitmap.createScaledBitmap(firstBmp, tw, th, true)
        var refLuma = toGrayscaleBuffer(refBmp)
        if (refBmp !== firstBmp) refBmp.recycle()

        var currX = settings.anchorX.coerceIn(0.05f, 0.95f) * tw
        var currY = settings.anchorY.coerceIn(0.05f, 0.95f) * th
        var cumOffsetX = 0f
        var cumOffsetY = 0f
        var cumScale = 1f
        var cumRot = 0f

        results.add(TrackingKeyframe(timeMs = times.first(), offsetX = 0f, offsetY = 0f, scale = 1f, rotationDeg = 0f, confidence = 1f))

        for (i in 1 until times.size) {
            coroutineContext.ensureActive()
            val tMs = times[i]
            onProgress(
                TrackingProgressState(
                    active = true,
                    currentFrame = i,
                    totalFrames = times.size,
                    fraction = i.toFloat() / times.size.toFloat(),
                    lastConfidence = results.last().confidence,
                )
            )
            val raw = frameLoader(tMs) ?: continue
            val scaled = Bitmap.createScaledBitmap(raw, tw, th, true)
            val targetLuma = toGrayscaleBuffer(scaled)
            if (scaled !== raw) scaled.recycle()

            val delta = trackSingleStep(refLuma, tw, th, currX, currY, targetLuma, tw, th, settings)
            cumOffsetX += delta.offsetX
            cumOffsetY += delta.offsetY
            cumScale = (cumScale * delta.scale).coerceIn(0.3f, 3.0f)
            cumRot = (cumRot + delta.rotationDeg).coerceIn(-180f, 180f)
            currX = (currX + delta.offsetX * tw).coerceIn(6f, (tw - 6).toFloat())
            currY = (currY + delta.offsetY * th).coerceIn(6f, (th - 6).toFloat())

            results.add(
                TrackingKeyframe(
                    timeMs = tMs,
                    offsetX = cumOffsetX,
                    offsetY = cumOffsetY,
                    scale = cumScale,
                    rotationDeg = cumRot,
                    confidence = delta.confidence,
                )
            )
            refLuma = targetLuma
        }

        onProgress(TrackingProgressState(active = false, currentFrame = times.size, totalFrames = times.size, fraction = 1f, lastConfidence = results.last().confidence))
        results.sortedBy { it.timeMs }
    }
}
