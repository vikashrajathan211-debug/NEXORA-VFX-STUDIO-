package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.core.NexoraLogger
import com.example.core.SegmentationMode
import com.example.core.SegmentationProgressState
import com.example.core.SegmentationSettings
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/**
 * Real On-Device AI Segmentation Engine (Step 18).
 * Powered by Google ML Kit Selfie Segmentation (offline, no API key embedded).
 * Supports per-pixel confidence mask extraction, threshold, feather refinement,
 * temporal EMA consistency smoothing across frames, cancellation, and disk matte cache.
 */
class SegmentationEngine {
    private val segmenter: Segmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    private var previousMaskFloats: FloatArray? = null
    private var previousMaskW = 0
    private var previousMaskH = 0

    suspend fun runSegmentation(
        frame: Bitmap,
        settings: SegmentationSettings,
        outputMatteFile: File,
        onProgress: (SegmentationProgressState) -> Unit,
    ): Result<Bitmap> = withContext(Dispatchers.Default) {
        if (settings.mode == SegmentationMode.OBJECT_SERVICE_UNCONFIGURED) {
            val msg = "General multi-object segmentation requires an external model/service configuration. Switch mode to Person (ML Kit) for offline on-device segmentation."
            onProgress(SegmentationProgressState(active = false, error = msg))
            return@withContext Result.failure(UnsupportedOperationException(msg))
        }

        runCatching {
            onProgress(SegmentationProgressState(active = true, statusText = "Running on-device ML Kit segmentation...", fraction = 0.2f))
            coroutineContext.ensureActive()

            val image = InputImage.fromBitmap(frame, 0)
            val maskResult = suspendCancellableCoroutine { cont ->
                segmenter.process(image)
                    .addOnSuccessListener { mask ->
                        if (cont.isActive) cont.resume(mask)
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }

            coroutineContext.ensureActive()
            onProgress(SegmentationProgressState(active = true, statusText = "Refining alpha edges & temporal matte...", fraction = 0.65f))

            val mw = maskResult.width
            val mh = maskResult.height
            val buf = maskResult.buffer
            buf.rewind()

            val currentFloats = FloatArray(mw * mh)
            for (i in currentFloats.indices) {
                currentFloats[i] = buf.float.coerceIn(0f, 1f)
            }

            // Temporal EMA smoothing against previous processed frame of same dimensions
            val alphaPrev = settings.temporalSmoothing.coerceIn(0f, 0.9f)
            val smoothed = if (previousMaskFloats != null && previousMaskW == mw && previousMaskH == mh && alphaPrev > 0.01f) {
                val prev = previousMaskFloats!!
                FloatArray(mw * mh) { i -> currentFloats[i] * (1f - alphaPrev) + prev[i] * alphaPrev }
            } else {
                currentFloats
            }
            previousMaskFloats = smoothed
            previousMaskW = mw
            previousMaskH = mh

            // Soft threshold matte generation
            val thr = settings.threshold.coerceIn(0.05f, 0.95f)
            val band = 0.14f
            val pixels = IntArray(mw * mh)
            for (i in pixels.indices) {
                var a = ((smoothed[i] - (thr - band * 0.5f)) / band).coerceIn(0f, 1f)
                if (settings.invertMask) a = 1f - a
                val v = (a * 255f).roundToInt().coerceIn(0, 255)
                pixels[i] = Color.argb(255, v, v, v)
            }

            val rawMatte = Bitmap.createBitmap(pixels, mw, mh, Bitmap.Config.ARGB_8888)
            val refined = if (settings.featherPx > 0.5f) {
                val blurred = PixelCompositorEngine.applyBoxBlur(rawMatte, settings.featherPx.roundToInt().coerceIn(1, 10))
                rawMatte.recycle()
                blurred
            } else rawMatte

            outputMatteFile.parentFile?.mkdirs()
            FileOutputStream(outputMatteFile).use { stream ->
                refined.compress(Bitmap.CompressFormat.PNG, 95, stream)
            }

            NexoraLogger.i("AISegment", "Saved ML Kit segmentation matte (${mw}×${mh}) to ${outputMatteFile.name}")
            onProgress(SegmentationProgressState(active = false, statusText = "Segmentation complete", fraction = 1f))
            refined
        }.onFailure { err ->
            NexoraLogger.e("AISegment", "Segmentation failed", err)
            onProgress(SegmentationProgressState(active = false, error = err.message ?: "Segmentation failed"))
        }
    }

    fun resetTemporalHistory() {
        previousMaskFloats = null
        previousMaskW = 0
        previousMaskH = 0
    }

    fun close() {
        runCatching { segmenter.close() }
        resetTemporalHistory()
    }
}
