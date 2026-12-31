package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.core.AlphaMode
import com.example.core.ClipModel
import com.example.core.EffectNode
import com.example.core.EffectType
import com.example.core.MediaType
import com.example.core.NexoraLogger
import com.example.core.ProjectModel
import com.example.core.RenderProgressState
import com.example.core.TimecodeUtil
import com.example.core.ViewerMode
import com.example.data.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

data class RenderPreflightReport(
    val ready: Boolean,
    val totalClips: Int,
    val videoClips: Int,
    val audioClips: Int,
    val overlayClips: Int,
    val missingOrCorruptAssets: List<String>,
    val notes: List<String>,
)

/**
 * Unified Rendering & Real Compositing Pipeline (Stages 1–20).
 * Integrates Alpha Modes, 10 Blend Modes, Masks/Rotoscoping, Chroma Key + Adv GS,
 * AI Segmentation mattes, and Node Graph evaluation.
 */
class RenderEngine(
    private val context: Context,
    private val projectRepository: ProjectRepository,
) {
    fun getMatteCacheFile(projectId: String, clipId: String, timeMs: Long): File {
        val dir = File(projectRepository.ensureProjectFolders(projectId), "cache/mattes")
        dir.mkdirs()
        return File(dir, "${clipId}_${timeMs / 100L}.png")
    }

    fun getExportFile(projectId: String, filename: String): File {
        val dir = projectRepository.getExportDir(projectId)
        dir.mkdirs()
        return File(dir, filename)
    }

    fun runPreflight(project: ProjectModel): RenderPreflightReport {
        val assetMap = project.assets.associateBy { it.id }
        val corrupt = project.assets.filter { it.isCorrupt || it.mediaType == MediaType.UNSUPPORTED }.map { it.name }
        val missing = project.clips.mapNotNull { clip ->
            val aid = clip.assetId
            if (aid != null && assetMap[aid] == null) "${clip.name} (missing asset)" else null
        }
        val notes = mutableListOf<String>()
        if (project.clips.isEmpty()) notes.add("Timeline has no clips — export renders canvas background.")
        if (corrupt.isNotEmpty()) notes.add("${corrupt.size} corrupt or unsupported asset(s) will be skipped.")
        val maskedCount = project.clips.count { it.masks.isNotEmpty() }
        val keyedCount = project.clips.count { it.chromaKey.enabled }
        val segCount = project.clips.count { it.segmentation.enabled }
        if (maskedCount > 0 || keyedCount > 0 || segCount > 0) {
            notes.add("Active VFX: $keyedCount keyed, $maskedCount masked, $segCount AI segmented clip(s).")
        }
        val validation = NodeGraphEngine.validateGraph(project.nodeGraph)
        if (!validation.valid) notes.add("Node graph warning: ${validation.errors.joinToString("; ")}")
        notes.add("Output directory: ${projectRepository.getExportDir(project.id).name}/")
        return RenderPreflightReport(
            ready = true,
            totalClips = project.clips.size,
            videoClips = project.clips.count { it.mediaType == MediaType.VIDEO },
            audioClips = project.clips.count { it.mediaType == MediaType.AUDIO },
            overlayClips = project.clips.count { it.mediaType == MediaType.IMAGE || it.mediaType == MediaType.MODEL_3D },
            missingOrCorruptAssets = corrupt + missing,
            notes = notes,
        )
    }

    fun extractClipSourceFrame(project: ProjectModel, clip: ClipModel, timeMs: Long, maxDim: Int = 640): Bitmap? {
        val asset = clip.assetId?.let { id -> project.assets.firstOrNull { it.id == id } } ?: return null
        if (asset.isCorrupt) return null
        return when (asset.mediaType) {
            MediaType.IMAGE -> decodeImageSampled(Uri.parse(asset.uriString), maxDim)
            MediaType.VIDEO -> {
                val srcPos = (clip.sourceInMs + (timeMs - clip.timelineStartMs)).coerceAtLeast(0L)
                extractVideoFrame(Uri.parse(asset.uriString), srcPos, maxDim)
            }
            else -> null
        }
    }

    /**
     * Composites all active timeline layers using real pixel operations.
     * Supports ViewerMode (COMPOSITE, ALPHA_MATTE, CHROMA_MATTE, NODE_GRAPH, etc.).
     */
    suspend fun compositePreviewBitmap(
        project: ProjectModel,
        timeMs: Long,
        viewerMode: ViewerMode,
        maxWidth: Int = 480,
        preserveAlphaTransparency: Boolean = false,
    ): Bitmap = withContext(Dispatchers.Default) {
        val aspect = project.settings.aspectRatio.ratioWidth / project.settings.aspectRatio.ratioHeight
        val effectiveMaxW = if (maxWidth <= 480) {
            (maxWidth * project.performanceMode.previewScale).roundToInt().coerceIn(160, maxWidth)
        } else {
            maxWidth
        }
        val outW = effectiveMaxW.coerceIn(160, 1280)
        val outH = (outW / aspect).roundToInt().coerceIn(120, 1280)

        if (viewerMode == ViewerMode.NODE_GRAPH) {
            val activeVideo = TimelineEngine.activeVisualClipsAt(project, timeMs).firstOrNull()
            return@withContext NodeGraphEngine.evaluateGraph(
                graph = project.nodeGraph,
                project = project,
                mediaFrameProvider = { linkedId ->
                    val targetClip = linkedId?.let { id -> project.clips.firstOrNull { it.id == id } } ?: activeVideo
                    targetClip?.let { extractClipSourceFrame(project, it, timeMs, outW) }
                },
                segmentationMaskProvider = { linkedId ->
                    val targetClip = linkedId?.let { id -> project.clips.firstOrNull { it.id == id } } ?: activeVideo
                    loadCachedSegmentationMask(targetClip)
                },
                outWidth = outW,
                outHeight = outH,
            )
        }

        var canvasBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        if (!preserveAlphaTransparency) {
            canvasBmp.eraseColor(project.settings.backgroundColorHex.toInt())
        } else {
            canvasBmp.eraseColor(Color.TRANSPARENT)
        }

        val activeClips = TimelineEngine.activeVisualClipsAt(project, timeMs)
        for (clip in activeClips) {
            val layerBmp = renderSingleClipProcessed(
                project = project,
                clip = clip,
                timeMs = timeMs,
                outW = outW,
                outH = outH,
                forceChromaMatte = viewerMode == ViewerMode.CHROMA_MATTE,
            ) ?: continue

            val next = PixelCompositorEngine.blendBitmaps(
                background = canvasBmp,
                foreground = layerBmp,
                mode = clip.transform.blendMode,
                opacity = clip.transform.opacity,
                blendStrength = clip.blendStrength,
            )
            layerBmp.recycle()
            canvasBmp.recycle()
            canvasBmp = next
        }

        // Step 22: Planar corner-pin screen replacement overlays
        if (project.planarTracks.any { it.enabled }) {
            val pinCanvas = Canvas(canvasBmp)
            for (plane in project.planarTracks.filter { it.enabled }) {
                val replaceBmp = plane.screenReplaceAssetId?.let { aid ->
                    val asset = project.assets.firstOrNull { it.id == aid }
                    if (asset != null && !asset.isCorrupt && asset.mediaType == MediaType.IMAGE) {
                        decodeImageSampled(Uri.parse(asset.uriString), 512)
                    } else null
                }
                AdvancedTrackingEngine.renderCornerPinOverlay(pinCanvas, plane, timeMs, outW, outH, replaceBmp)
                replaceBmp?.recycle()
            }
        }

        // Step 27: Procedural heat distortion ripple above active fire layers
        val fireLayer = project.particleLayers.firstOrNull {
            it.enabled && it.visible && it.kind == com.example.core.ParticleSystemKind.FIRE && it.heatDistortion > 0.05f
        }
        if (fireLayer != null) {
            val warped = ParticleEngine.applyHeatDistortion(canvasBmp, fireLayer.emitterX, fireLayer.emitterY, fireLayer.heatDistortion, timeMs)
            canvasBmp.recycle()
            canvasBmp = warped
        }

        // Steps 26–30: Particle, Fire, Smoke, Rain, Snow, Sparks/Arc FX Layers
        if (project.particleLayers.any { it.enabled && it.visible }) {
            val overrides = project.particleLayers.mapNotNull { pl ->
                val trId = pl.followTrackId ?: return@mapNotNull null
                val tr = project.pointTracks.firstOrNull { it.id == trId } ?: return@mapNotNull null
                val s = tr.samples.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }
                pl.id to com.example.core.Point2D(s?.x ?: tr.anchorX, s?.y ?: tr.anchorY)
            }.toMap()
            val fxBmp = ParticleEngine.renderParticleLayersToBitmap(project.particleLayers, timeMs, outW, outH, overrides)
            val combined = PixelCompositorEngine.blendBitmaps(
                background = canvasBmp,
                foreground = fxBmp,
                mode = com.example.core.BlendModeType.NORMAL,
                opacity = 1f,
                blendStrength = 1f,
            )
            fxBmp.recycle()
            canvasBmp.recycle()
            canvasBmp = combined
        }

        // Steps 38–40: Virtual 3D Camera, Lighting/Shadow Proxy CGI & 3D Point Cloud
        if (project.virtualCamera.enabled) {
            val cgiBmp = Mesh3DAndPolyforgeEngine.renderCgiSceneOverlay(
                camera = project.virtualCamera,
                lights = project.sceneLights,
                models = project.imported3DMetas,
                solve = project.cameraSolve,
                timeMs = timeMs,
                outW = outW,
                outH = outH,
            )
            val combined = PixelCompositorEngine.blendBitmaps(
                background = canvasBmp,
                foreground = cgiBmp,
                mode = com.example.core.BlendModeType.NORMAL,
                opacity = 1f,
                blendStrength = 1f,
            )
            cgiBmp.recycle()
            canvasBmp.recycle()
            canvasBmp = combined
        }

        // Steps 31–35: Fluid, Rigid Body Physics, Destruction/Debris & Procedural Environment
        val hasSim = project.fluidSim.enabled ||
            project.rigidBodies.any { it.enabled } ||
            project.destruction.enabled ||
            project.environmentFx.enabled
        if (hasSim) {
            val simBmp = PhysicsAndFluidEngine.renderAllToBitmap(
                fluid = project.fluidSim,
                rigidBodies = project.rigidBodies,
                destruction = project.destruction,
                env = project.environmentFx,
                timeMs = timeMs,
                outW = outW,
                outH = outH,
            )
            val combined = PixelCompositorEngine.blendBitmaps(
                background = canvasBmp,
                foreground = simBmp,
                mode = com.example.core.BlendModeType.NORMAL,
                opacity = 1f,
                blendStrength = 1f,
            )
            simBmp.recycle()
            canvasBmp.recycle()
            canvasBmp = combined
        }

        // Steps 41–45: Color Grading & Lens FX / DoF / Motion Blur / Sharpen / Light Wrap
        if (project.colorGrading.enabled) {
            val graded = ColorLensCompositorEngine.applyColorGrading(canvasBmp, project.colorGrading)
            canvasBmp.recycle()
            canvasBmp = graded
        }
        if (project.lensFx.enabled) {
            val lensed = ColorLensCompositorEngine.applyLensEffects(canvasBmp, project.lensFx)
            canvasBmp.recycle()
            canvasBmp = lensed
        }

        if (viewerMode == ViewerMode.ALPHA_MATTE) {
            val matte = PixelCompositorEngine.extractAlphaMatteBitmap(canvasBmp)
            canvasBmp.recycle()
            return@withContext matte
        }
        canvasBmp
    }

    private fun renderSingleClipProcessed(
        project: ProjectModel,
        clip: ClipModel,
        timeMs: Long,
        outW: Int,
        outH: Int,
        forceChromaMatte: Boolean = false,
    ): Bitmap? {
        val rawStage = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        rawStage.eraseColor(Color.TRANSPARENT)
        val stageCanvas = Canvas(rawStage)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            val cm = buildAndroidColorMatrix(clip.effects)
            if (cm != null) colorFilter = ColorMatrixColorFilter(cm)
        }

        stageCanvas.save()
        val cx = outW * 0.5f + clip.transform.positionX * outW * 0.5f
        val cy = outH * 0.5f + clip.transform.positionY * outH * 0.5f
        stageCanvas.translate(cx, cy)
        stageCanvas.rotate(clip.transform.rotationDeg)
        stageCanvas.scale(clip.transform.scaleX, clip.transform.scaleY)

        when {
            clip.solidColorHex != null -> {
                paint.color = clip.solidColorHex.toInt()
                stageCanvas.drawRect(-outW * 0.5f, -outH * 0.5f, outW * 0.5f, outH * 0.5f, paint)
            }
            clip.textContent != null -> {
                paint.color = Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = outH * 0.085f
                stageCanvas.drawText(clip.textContent, 0f, paint.textSize * 0.35f, paint)
            }
            else -> {
                val srcBmp = extractClipSourceFrame(project, clip, timeMs, maxOf(outW, outH))
                if (srcBmp != null) {
                    val dst = fitCenterRect(srcBmp.width, srcBmp.height, outW.toFloat(), outH.toFloat())
                    stageCanvas.drawBitmap(srcBmp, Rect(0, 0, srcBmp.width, srcBmp.height), dst, paint)
                    srcBmp.recycle()
                }
            }
        }
        stageCanvas.restore()

        var processed = rawStage

        // Step 13: Alpha Mode
        if (clip.alphaMode != AlphaMode.STRAIGHT) {
            val next = PixelCompositorEngine.applyAlphaMode(processed, clip.alphaMode)
            processed.recycle()
            processed = next
        }

        // Step 16 & 17: Chroma Key & Advanced Green Screen Removal
        if (clip.chromaKey.enabled || forceChromaMatte) {
            val keySettings = if (forceChromaMatte) clip.chromaKey.copy(enabled = true, mattePreview = true) else clip.chromaKey
            val keyed = PixelCompositorEngine.applyChromaKey(processed, keySettings)
            processed.recycle()
            processed = keyed
        }

        // Step 18: AI Segmentation Matte
        if (clip.segmentation.enabled) {
            val segMatte = loadCachedSegmentationMask(clip)
            if (segMatte != null) {
                val masked = PixelCompositorEngine.applyMaskToBitmap(processed, segMatte, clip.segmentation.invertMask)
                segMatte.recycle()
                processed.recycle()
                processed = masked
            }
        }

        // Step 15 & 19: Masks & Rotoscoping
        for (mask in clip.masks.filter { it.enabled }) {
            val maskBmp = PixelCompositorEngine.rasterizeMask(mask, outW, outH, timeMs)
            val masked = PixelCompositorEngine.applyMaskToBitmap(processed, maskBmp, invert = false)
            maskBmp.recycle()
            processed.recycle()
            processed = masked
        }

        // Optional Blur effect
        val blurFx = clip.effects.firstOrNull { it.enabled && it.type == EffectType.BLUR && it.intensity > 0.5f }
        if (blurFx != null) {
            val blurred = PixelCompositorEngine.applyBoxBlur(processed, (blurFx.intensity * 0.5f).roundToInt().coerceIn(1, 14))
            processed.recycle()
            processed = blurred
        }

        // Optional Letterbox cinema bars
        val lbFx = clip.effects.firstOrNull { it.enabled && it.type == EffectType.LETTERBOX && it.intensity > 0f }
        if (lbFx != null) {
            val c = Canvas(processed)
            val bh = outH * lbFx.intensity.coerceIn(0f, 0.25f)
            val bp = Paint().apply { color = Color.BLACK }
            c.drawRect(0f, 0f, outW.toFloat(), bh, bp)
            c.drawRect(0f, outH - bh, outW.toFloat(), outH.toFloat(), bp)
        }

        return processed
    }

    fun loadCachedSegmentationMask(clip: ClipModel?): Bitmap? {
        val path = clip?.segmentation?.cachedMaskPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
    }

    suspend fun renderCurrentFramePng(
        project: ProjectModel,
        timeMs: Long,
        withAlpha: Boolean = false,
        useNodeGraph: Boolean = false,
        onProgress: (RenderProgressState) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(RenderProgressState(active = true, statusText = "Compositing frame buffers...", fraction = 0.2f))
            val quality = project.settings.previewQuality.scaleFactor.coerceIn(0.25f, 1.0f)
            val targetW = (project.settings.width * quality).toInt().coerceIn(320, 1280)
            val bitmap = compositePreviewBitmap(
                project = project,
                timeMs = timeMs,
                viewerMode = if (useNodeGraph) ViewerMode.NODE_GRAPH else ViewerMode.COMPOSITE,
                maxWidth = targetW,
                preserveAlphaTransparency = withAlpha,
            )

            onProgress(RenderProgressState(active = true, statusText = if (withAlpha) "Encoding RGBA PNG with Alpha..." else "Encoding PNG frame...", fraction = 0.8f))
            val exportDir = projectRepository.getExportDir(project.id)
            val safeTc = TimecodeUtil.formatSmpte(timeMs, project.settings.fps).replace(":", "-")
            val suffix = when {
                useNodeGraph -> "_NODE"
                withAlpha -> "_RGBA"
                else -> ""
            }
            val outFile = File(exportDir, "${project.name.replace(" ", "_")}_$safeTc$suffix.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            bitmap.recycle()

            NexoraLogger.i("Render", "Rendered frame PNG: ${outFile.absolutePath}")
            onProgress(RenderProgressState(active = false, statusText = "Frame exported", fraction = 1f, outputPath = outFile.absolutePath))
            outFile.absolutePath
        }.onFailure {
            NexoraLogger.e("Render", "Frame render failed", it)
            onProgress(RenderProgressState(active = false, error = it.message ?: "Render failed"))
        }
    }

    private fun decodeImageSampled(uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()

    private fun extractVideoFrame(uri: Uri, posMs: Long, maxDim: Int): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(posMs.coerceAtLeast(0L) * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return null
            if (raw.width > maxDim || raw.height > maxDim) {
                val scale = maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).roundToInt().coerceAtLeast(16),
                    (raw.height * scale).roundToInt().coerceAtLeast(16),
                    true,
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else raw
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun fitCenterRect(srcW: Int, srcH: Int, dstW: Float, dstH: Float): RectF {
        val srcRatio = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        val dstRatio = dstW / dstH.coerceAtLeast(1f)
        return if (srcRatio > dstRatio) {
            val h = dstW / srcRatio
            RectF(-dstW * 0.5f, -h * 0.5f, dstW * 0.5f, h * 0.5f)
        } else {
            val w = dstH * srcRatio
            RectF(-w * 0.5f, -dstH * 0.5f, w * 0.5f, dstH * 0.5f)
        }
    }

    companion object {
        fun buildAndroidColorMatrix(effects: List<EffectNode>): ColorMatrix? {
            val active = effects.filter { it.enabled }
            if (active.isEmpty()) return null
            val cm = ColorMatrix()
            var modified = false
            for (fx in active) {
                when (fx.type) {
                    EffectType.BRIGHTNESS -> {
                        val b = fx.intensity * 100f
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            1f, 0f, 0f, 0f, b,
                            0f, 1f, 0f, 0f, b,
                            0f, 0f, 1f, 0f, b,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.CONTRAST -> {
                        val c = fx.intensity.coerceIn(0f, 3f)
                        val t = (1f - c) * 128f
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.SATURATION -> {
                        cm.postConcat(ColorMatrix().apply { setSaturation(fx.intensity.coerceIn(0f, 3f)) })
                        modified = true
                    }
                    EffectType.EXPOSURE -> {
                        val mult = Math.pow(2.0, fx.intensity.toDouble()).toFloat()
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            mult, 0f, 0f, 0f, 0f,
                            0f, mult, 0f, 0f, 0f,
                            0f, 0f, mult, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.SEPIA -> {
                        val a = fx.intensity.coerceIn(0f, 1f)
                        val inv = 1f - a
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            inv + 0.393f * a, 0.769f * a, 0.189f * a, 0f, 0f,
                            0.349f * a, inv + 0.686f * a, 0.168f * a, 0f, 0f,
                            0.272f * a, 0.534f * a, inv + 0.131f * a, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.INVERT -> {
                        val a = fx.intensity.coerceIn(0f, 1f)
                        val s = 1f - 2f * a
                        val off = 255f * a
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            s, 0f, 0f, 0f, off,
                            0f, s, 0f, 0f, off,
                            0f, 0f, s, 0f, off,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.TINT_WARM -> {
                        val a = fx.intensity.coerceIn(0f, 1f) * 45f
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            1f, 0f, 0f, 0f, a,
                            0f, 1f, 0f, 0f, a * 0.45f,
                            0f, 0f, 1f, 0f, -a * 0.5f,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    EffectType.TINT_CYAN -> {
                        val a = fx.intensity.coerceIn(0f, 1f) * 45f
                        cm.postConcat(ColorMatrix(floatArrayOf(
                            1f, 0f, 0f, 0f, -a * 0.5f,
                            0f, 1f, 0f, 0f, a * 0.4f,
                            0f, 0f, 1f, 0f, a,
                            0f, 0f, 0f, 1f, 0f,
                        )))
                        modified = true
                    }
                    else -> Unit
                }
            }
            return if (modified) cm else null
        }
    }
}
