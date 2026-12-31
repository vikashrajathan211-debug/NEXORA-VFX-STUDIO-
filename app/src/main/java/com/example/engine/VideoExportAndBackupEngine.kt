package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.GLES20
import com.example.core.AssetHealthIssue
import com.example.core.BackupRecord
import com.example.core.ExportCodec
import com.example.core.GpuCapabilityReport
import com.example.core.MediaType
import com.example.core.NexoraLogger
import com.example.core.ProjectModel
import com.example.core.RenderBackend
import com.example.core.RenderJobModel
import com.example.core.ViewerMode
import com.example.data.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/**
 * Steps 46–49:
 * - Step 46: GPU & hardware video encoder capability probe (EGL14/GLES20 + MediaCodecList).
 * - Step 47: Render queue priority sorting & scheduling helper.
 * - Step 48: Real MP4 video export via MediaCodec (H.264 / H.265 when supported) + MediaMuxer.
 *            Note: Video-only MP4 stream (audio track muxing is not yet included).
 * - Step 49: Backup snapshots, restore, asset health audit, and Zip-Slip-safe .nxarchive ZIP.
 */
object VideoExportAndBackupEngine {

    // ─── STEP 46: GPU & CODEC PROBE ──────────────────────────────────

    fun probeGpuCapabilities(): GpuCapabilityReport {
        var glVersion = "Unavailable"
        var renderer = "Software / CPU"
        var maxTex = 2048
        var hasHardwareGl = false

        runCatching {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display != EGL14.EGL_NO_DISPLAY) {
                val version = IntArray(2)
                if (EGL14.eglInitialize(display, version, 0, version, 1)) {
                    val attribs = intArrayOf(
                        EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                        EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
                        EGL14.EGL_RED_SIZE, 8,
                        EGL14.EGL_GREEN_SIZE, 8,
                        EGL14.EGL_BLUE_SIZE, 8,
                        EGL14.EGL_NONE,
                    )
                    val configs = arrayOfNulls<EGLConfig>(1)
                    val numConfigs = IntArray(1)
                    if (EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] != null) {
                        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
                        val eglCtx = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
                        val pbAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
                        val eglSurface = EGL14.eglCreatePbufferSurface(display, configs[0], pbAttribs, 0)
                        if (eglCtx != EGL14.EGL_NO_CONTEXT && eglSurface != EGL14.EGL_NO_SURFACE) {
                            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, eglCtx)
                            glVersion = GLES20.glGetString(GLES20.GL_VERSION) ?: "OpenGL ES 2.0"
                            renderer = GLES20.glGetString(GLES20.GL_RENDERER) ?: "GLES2 Renderer"
                            val texBuf = IntArray(1)
                            GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, texBuf, 0)
                            if (texBuf[0] > 0) maxTex = texBuf[0]
                            hasHardwareGl = !renderer.contains("swiftshader", ignoreCase = true) &&
                                !renderer.contains("android emulator", ignoreCase = true)
                            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                        }
                        if (eglSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
                        if (eglCtx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, eglCtx)
                    }
                    EGL14.eglTerminate(display)
                }
            }
        }

        val h264 = hasVideoEncoder(ExportCodec.H264.mimeType)
        val h265 = hasVideoEncoder(ExportCodec.H265.mimeType)
        val recommended = if (hasHardwareGl && maxTex >= 4096) RenderBackend.AUTO_GPU else RenderBackend.CPU_SAFE

        return GpuCapabilityReport(
            glVersion = glVersion,
            rendererName = renderer,
            maxTextureSize = maxTex,
            supportsH264Encode = h264,
            supportsH265Encode = h265,
            recommendedBackend = recommended,
        )
    }

    private fun hasVideoEncoder(mimeType: String): Boolean = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
    }.getOrDefault(false)

    // ─── STEP 47: RENDER QUEUE PRIORITY SORT ─────────────────────────

    fun sortQueueByPriority(jobs: List<RenderJobModel>): List<RenderJobModel> =
        jobs.sortedWith(compareBy<RenderJobModel> { it.priority.rank }.thenBy { it.createdAtMs })

    // ─── STEP 48: REAL MP4 EXPORT (MEDIACODEC + MEDIAMUXER) ──────────

    suspend fun exportProjectToMp4(
        project: ProjectModel,
        job: RenderJobModel,
        renderEngine: RenderEngine,
        isPaused: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): Result<String> = withContext(Dispatchers.Default) {
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        runCatching {
            val mime = job.codec.mimeType
            val codecInfo = selectEncoderForMime(mime)
                ?: error("No ${job.codec.label} encoder available on this device. Try H.264.")
            val colorFormat = selectYuvColorFormat(codecInfo, mime)
                ?: error("Encoder ${codecInfo.name} does not advertise a supported YUV420 input format.")

            val aspect = project.settings.aspectRatio.ratioWidth / project.settings.aspectRatio.ratioHeight
            val longEdge = job.resolution.maxLongEdge.coerceIn(320, 3840)
            val rawW = if (aspect >= 1f) longEdge else (longEdge * aspect).roundToInt()
            val rawH = if (aspect >= 1f) (longEdge / aspect).roundToInt() else longEdge
            // Round down to even multiples of 16 for broad hardware encoder compatibility
            val outW = (rawW / 16).coerceAtLeast(16) * 16
            val outH = (rawH / 16).coerceAtLeast(16) * 16
            val fps = job.fps.coerceIn(15, 60)
            val bitrate = (job.bitrateMbps.coerceIn(1, 50)) * 1_000_000
            val durationMs = job.durationMs.coerceIn(500L, 120_000L)
            val totalFrames = ((durationMs / 1000.0) * fps).roundToInt().coerceAtLeast(2)

            val safeFile = job.outputName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .let { if (it.endsWith(".mp4", ignoreCase = true)) it else "$it.mp4" }
            val outFile = renderEngine.getExportFile(project.id, safeFile)

            val format = MediaFormat.createVideoFormat(mime, outW, outH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, colorFormat)
                setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            codec = MediaCodec.createByCodecName(codecInfo.name)
            codec!!.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec!!.start()

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var trackIndex = -1
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps
            val yuvSize = outW * outH * 3 / 2
            val yuvBuffer = ByteArray(yuvSize)
            val isSemiPlanar = colorFormat == MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
            val previewCapW = outW.coerceAtMost(960)

            for (frameIdx in 0 until totalFrames) {
                currentCoroutineContext().ensureActive()
                while (isPaused()) {
                    currentCoroutineContext().ensureActive()
                    delay(150L)
                }

                val tMs = ((frameIdx * 1000L) / fps).coerceAtMost(durationMs)
                val rendered = renderEngine.compositePreviewBitmap(
                    project = project,
                    timeMs = tMs,
                    viewerMode = ViewerMode.COMPOSITE,
                    maxWidth = previewCapW,
                    preserveAlphaTransparency = false,
                )
                val frameBmp = if (rendered.width != outW || rendered.height != outH) {
                    Bitmap.createScaledBitmap(rendered, outW, outH, true).also {
                        if (it !== rendered) rendered.recycle()
                    }
                } else {
                    rendered
                }

                convertBitmapToYuv420(frameBmp, yuvBuffer, semiPlanar = isSemiPlanar)
                frameBmp.recycle()

                val inIdx = codec!!.dequeueInputBuffer(10_000L)
                if (inIdx >= 0) {
                    val inBuf: ByteBuffer? = codec!!.getInputBuffer(inIdx)
                    if (inBuf != null) {
                        inBuf.clear()
                        val bytesToCopy = minOf(inBuf.remaining(), yuvBuffer.size)
                        inBuf.put(yuvBuffer, 0, bytesToCopy)
                        codec!!.queueInputBuffer(inIdx, 0, bytesToCopy, frameIdx * frameDurationUs, 0)
                    }
                }

                val drainResult = drainEncoder(codec!!, muxer!!, bufferInfo, endOfStream = false, trackIndex, muxerStarted)
                trackIndex = drainResult.first
                muxerStarted = drainResult.second

                onProgress(((frameIdx + 1).toFloat() / totalFrames.toFloat()).coerceIn(0f, 0.96f))
            }

            // Signal EOS
            val eosInIdx = codec!!.dequeueInputBuffer(10_000L)
            if (eosInIdx >= 0) {
                codec!!.queueInputBuffer(eosInIdx, 0, 0, totalFrames * frameDurationUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            }
            drainEncoder(codec!!, muxer!!, bufferInfo, endOfStream = true, trackIndex, muxerStarted)
            onProgress(1f)
            NexoraLogger.i("Export", "Exported MP4 ($outW×$outH @ ${fps}fps, ${job.codec.label}): ${outFile.absolutePath}")
            outFile.absolutePath
        }.also {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun drainEncoder(
        codec: MediaCodec,
        muxer: MediaMuxer,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        currentTrackIndex: Int,
        currentMuxerStarted: Boolean,
    ): Pair<Int, Boolean> {
        var trackIndex = currentTrackIndex
        var muxerStarted = currentMuxerStarted
        var tries = 0
        while (true) {
            val status = codec.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000L else 2_000L)
            when {
                status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream || ++tries > 20) break
                }
                status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    if (muxerStarted) error("Muxer format changed after starting.")
                    trackIndex = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxerStarted = true
                }
                status >= 0 -> {
                    val outBuf = codec.getOutputBuffer(status)
                    if (outBuf != null && bufferInfo.size > 0 && muxerStarted &&
                        (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    ) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                    }
                    codec.releaseOutputBuffer(status, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                else -> break
            }
        }
        return trackIndex to muxerStarted
    }

    private fun selectEncoderForMime(mime: String): MediaCodecInfo? = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.firstOrNull { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
    }.getOrNull()

    private fun selectYuvColorFormat(info: MediaCodecInfo, mime: String): Int? = runCatching {
        val caps = info.getCapabilitiesForType(mime)
        when {
            caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar) ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420SemiPlanar
            caps.colorFormats.contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar) ->
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Planar
            else -> null
        }
    }.getOrNull()

    private fun convertBitmapToYuv420(bitmap: Bitmap, out: ByteArray, semiPlanar: Boolean) {
        val w = bitmap.width
        val h = bitmap.height
        val argb = IntArray(w * h)
        bitmap.getPixels(argb, 0, w, 0, 0, w, h)
        val frameSize = w * h
        var yIndex = 0
        var uvIndex = frameSize
        val vOffset = frameSize + frameSize / 4

        var rowOffset = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val c = argb[rowOffset + x]
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                out[yIndex++] = yVal.coerceIn(0, 255).toByte()
                if ((y and 1) == 0 && (x and 1) == 0) {
                    val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    if (semiPlanar) {
                        if (uvIndex + 1 < out.size) {
                            out[uvIndex++] = uVal.coerceIn(0, 255).toByte()
                            out[uvIndex++] = vVal.coerceIn(0, 255).toByte()
                        }
                    } else {
                        val planePos = (y / 2) * (w / 2) + (x / 2)
                        if (uvIndex + planePos < vOffset && vOffset + planePos < out.size) {
                            out[uvIndex + planePos] = uVal.coerceIn(0, 255).toByte()
                            out[vOffset + planePos] = vVal.coerceIn(0, 255).toByte()
                        }
                    }
                }
            }
            rowOffset += w
        }
    }

    // ─── STEP 49: BACKUPS, RESTORE, ASSET HEALTH & SAFE ZIP ──────────

    fun createBackupSnapshot(project: ProjectModel, projectJson: String, backupDir: File): BackupRecord {
        backupDir.mkdirs()
        val now = System.currentTimeMillis()
        val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "project" }
        val file = File(backupDir, "${safeName}_backup_$now.nxvfx")
        file.writeText(projectJson, Charsets.UTF_8)
        return BackupRecord(
            id = UUID.randomUUID().toString(),
            filename = file.name,
            path = file.absolutePath,
            createdAtMs = now,
            sizeBytes = file.length(),
        )
    }

    fun listBackups(backupDir: File): List<BackupRecord> {
        if (!backupDir.exists()) return emptyList()
        return backupDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".nxvfx") }
            ?.sortedByDescending { it.lastModified() }
            ?.map {
                BackupRecord(
                    id = it.name,
                    filename = it.name,
                    path = it.absolutePath,
                    createdAtMs = it.lastModified(),
                    sizeBytes = it.length(),
                )
            } ?: emptyList()
    }

    suspend fun restoreBackup(file: File, repo: ProjectRepository): Result<ProjectModel> = withContext(Dispatchers.IO) {
        runCatching {
            require(file.exists() && file.isFile) { "Backup file does not exist." }
            val json = file.readText(Charsets.UTF_8)
            val parsed = repo.deserialize(json) ?: error("Backup JSON is corrupt or invalid.")
            repo.saveProject(parsed, clearRecovery = true)
        }
    }

    fun auditAssetHealth(context: Context, project: ProjectModel): List<AssetHealthIssue> {
        val issues = mutableListOf<AssetHealthIssue>()
        val assetIds = project.assets.map { it.id }.toSet()

        for (asset in project.assets) {
            when {
                asset.isCorrupt -> issues.add(AssetHealthIssue(asset.id, asset.name, "Marked corrupt or unreadable"))
                asset.mediaType == MediaType.UNSUPPORTED -> issues.add(AssetHealthIssue(asset.id, asset.name, "Unsupported media format"))
                else -> {
                    val uri = runCatching { Uri.parse(asset.uriString) }.getOrNull()
                    if (uri == null) {
                        issues.add(AssetHealthIssue(asset.id, asset.name, "Invalid URI"))
                    } else if (uri.scheme == "file") {
                        val f = File(uri.path ?: "")
                        if (!f.exists()) issues.add(AssetHealthIssue(asset.id, asset.name, "Missing local file"))
                    } else if (uri.scheme == "content") {
                        val readable = runCatching {
                            context.contentResolver.openInputStream(uri)?.use { true } ?: false
                        }.getOrDefault(false)
                        if (!readable) issues.add(AssetHealthIssue(asset.id, asset.name, "SAF permission lost or file moved"))
                    }
                }
            }
        }

        for (clip in project.clips) {
            val aid = clip.assetId
            if (aid != null && aid !in assetIds) {
                issues.add(AssetHealthIssue(aid, clip.name, "Clip references deleted or missing asset"))
            }
        }
        return issues
    }

    fun exportProjectArchiveZip(
        projectJson: String,
        assetFiles: List<File>,
        outFile: File,
    ): Result<File> = runCatching {
        outFile.parentFile?.mkdirs()
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile))).use { zos ->
            val projEntry = ZipEntry("project.nxvfx")
            zos.putNextEntry(projEntry)
            zos.write(projectJson.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (f in assetFiles) {
                if (!f.exists() || !f.isFile) continue
                val safeName = f.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                val entry = ZipEntry("assets/$safeName")
                zos.putNextEntry(entry)
                BufferedInputStream(FileInputStream(f)).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }
        outFile
    }

    /**
     * Zip-Slip-safe archive extraction: rejects any entry whose canonical destination
     * escapes destDir.
     */
    fun importProjectArchiveZip(zipFile: File, destDir: File): Result<List<File>> = runCatching {
        require(zipFile.exists() && zipFile.isFile) { "Archive does not exist." }
        destDir.mkdirs()
        val canonicalRoot = destDir.canonicalPath + File.separator
        val extracted = mutableListOf<File>()

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val targetFile = File(destDir, entry.name)
                val canonicalTarget = targetFile.canonicalPath
                if (!canonicalTarget.startsWith(canonicalRoot)) {
                    throw SecurityException("Blocked unsafe ZIP entry path: ${entry.name}")
                }
                if (entry.isDirectory) {
                    targetFile.mkdirs()
                } else {
                    targetFile.parentFile?.mkdirs()
                    BufferedOutputStream(FileOutputStream(targetFile)).use { bos ->
                        zis.copyTo(bos)
                    }
                    extracted.add(targetFile)
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        extracted
    }
}
