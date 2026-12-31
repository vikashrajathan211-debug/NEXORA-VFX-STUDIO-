package com.example.media

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.core.ImportProgressState
import com.example.core.MediaAsset
import com.example.core.MediaType
import com.example.core.NexoraLogger
import com.example.core.NexoraMemoryManager
import com.example.data.ProjectRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class MediaManager(
    private val context: Context,
    private val projectRepository: ProjectRepository,
) {
    companion object {
        val VIDEO_EXTENSIONS = setOf("mp4", "mov", "m4v", "mkv", "webm")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        val AUDIO_EXTENSIONS = setOf("mp3", "wav", "aac", "m4a", "ogg", "flac")
        val MODEL_3D_EXTENSIONS = setOf("obj", "glb", "gltf", "stl", "fbx")

        val SAF_MIME_TYPES = arrayOf(
            "video/mp4",
            "video/quicktime",
            "image/jpeg",
            "image/png",
            "image/webp",
            "audio/mpeg",
            "audio/wav",
            "audio/x-wav",
            "audio/aac",
            "audio/mp4",
            "application/octet-stream",
            "model/gltf-binary",
            "model/gltf+json",
            "model/obj",
            "model/stl",
        )

        fun classifyMedia(extension: String, mimeType: String): MediaType {
            val ext = extension.lowercase(Locale.US)
            val mime = mimeType.lowercase(Locale.US)
            return when {
                ext in VIDEO_EXTENSIONS -> MediaType.VIDEO
                ext in IMAGE_EXTENSIONS -> MediaType.IMAGE
                ext in AUDIO_EXTENSIONS -> MediaType.AUDIO
                ext in MODEL_3D_EXTENSIONS -> MediaType.MODEL_3D
                mime.startsWith("video/") -> MediaType.VIDEO
                mime.startsWith("image/") -> MediaType.IMAGE
                mime.startsWith("audio/") -> MediaType.AUDIO
                mime.startsWith("model/") -> MediaType.MODEL_3D
                else -> MediaType.UNSUPPORTED
            }
        }
    }

    suspend fun importUris(
        projectId: String,
        uris: List<Uri>,
        onProgress: (ImportProgressState) -> Unit,
    ): List<MediaAsset> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext emptyList()
        val thumbDir = projectRepository.getThumbCacheDir(projectId)
        val imported = mutableListOf<MediaAsset>()
        val errors = mutableListOf<String>()

        onProgress(ImportProgressState(active = true, currentFileName = "Preparing...", completedCount = 0, totalCount = uris.size, fraction = 0f))

        for ((index, uri) in uris.withIndex()) {
            coroutineContext.ensureActive()
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val (displayName, sizeBytes) = queryDisplayNameAndSize(uri)
            val mimeType = context.contentResolver.getType(uri) ?: "application/octet-stream"
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            val mediaType = classifyMedia(ext, mimeType)

            onProgress(
                ImportProgressState(
                    active = true,
                    currentFileName = displayName,
                    completedCount = index,
                    totalCount = uris.size,
                    fraction = index.toFloat() / uris.size.toFloat(),
                    errors = errors.toList(),
                )
            )

            try {
                val asset = when (mediaType) {
                    MediaType.VIDEO -> inspectVideo(uri, displayName, mimeType, ext, sizeBytes, thumbDir)
                    MediaType.IMAGE -> inspectImage(uri, displayName, mimeType, ext, sizeBytes, thumbDir)
                    MediaType.AUDIO -> inspectAudio(uri, displayName, mimeType, ext, sizeBytes)
                    MediaType.MODEL_3D -> inspect3DModel(uri, displayName, mimeType, ext, sizeBytes)
                    MediaType.UNSUPPORTED -> {
                        val msg = "Unsupported format: .$ext ($mimeType)"
                        errors.add("$displayName: $msg")
                        NexoraLogger.w("Media", "Rejected unsupported file '$displayName': $msg")
                        MediaAsset(
                            name = displayName,
                            uriString = uri.toString(),
                            mimeType = mimeType,
                            extension = ext,
                            mediaType = MediaType.UNSUPPORTED,
                            fileSizeBytes = sizeBytes,
                            isCorrupt = true,
                            errorMessage = msg,
                        )
                    }
                }
                imported.add(asset)
                if (asset.isCorrupt && asset.errorMessage != null && mediaType != MediaType.UNSUPPORTED) {
                    errors.add("$displayName: ${asset.errorMessage}")
                }
            } catch (ce: CancellationException) {
                NexoraLogger.i("Media", "Import cancelled by user after ${imported.size} assets")
                onProgress(ImportProgressState(active = false))
                throw ce
            } catch (t: Throwable) {
                val msg = t.message ?: "Corrupt or unreadable file"
                errors.add("$displayName: $msg")
                NexoraLogger.e("Media", "Failed importing '$displayName'", t)
                imported.add(
                    MediaAsset(
                        name = displayName,
                        uriString = uri.toString(),
                        mimeType = mimeType,
                        extension = ext,
                        mediaType = mediaType,
                        fileSizeBytes = sizeBytes,
                        isCorrupt = true,
                        errorMessage = msg,
                    )
                )
            }
        }

        onProgress(
            ImportProgressState(
                active = false,
                completedCount = uris.size,
                totalCount = uris.size,
                fraction = 1f,
                errors = errors.toList(),
            )
        )
        NexoraLogger.i("Media", "Imported ${imported.size} asset(s) (${errors.size} warning/error)")
        imported
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "asset_${UUID.randomUUID().toString().take(6)}"
        var size = 0L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    private fun inspectVideo(
        uri: Uri,
        name: String,
        mimeType: String,
        ext: String,
        sizeBytes: Long,
        thumbDir: File,
    ): MediaAsset {
        val id = UUID.randomUUID().toString()
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
            val captureFps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 0f
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"

            val frame = runCatching {
                val raw = retriever.getFrameAtTime(min(durationMs * 500L, 1_000_000L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                raw?.let { scaleDownBitmap(it, 240) }
            }.getOrNull()

            val thumbPath = frame?.let { saveThumbnail(it, thumbDir, id) }
            val waveform = if (hasAudio && durationMs > 0L) extractWaveformPeaks(uri, targetBuckets = 96) else emptyList()

            if (durationMs <= 0L && width <= 0) {
                MediaAsset(
                    id = id,
                    name = name,
                    uriString = uri.toString(),
                    mimeType = mimeType,
                    extension = ext,
                    mediaType = MediaType.VIDEO,
                    fileSizeBytes = sizeBytes,
                    isCorrupt = true,
                    errorMessage = "Video header missing duration/dimensions",
                )
            } else {
                MediaAsset(
                    id = id,
                    name = name,
                    uriString = uri.toString(),
                    mimeType = mimeType,
                    extension = ext,
                    mediaType = MediaType.VIDEO,
                    durationMs = durationMs.coerceAtLeast(100L),
                    width = width,
                    height = height,
                    frameRate = if (captureFps > 0f) captureFps else 30f,
                    bitrateBps = bitrate,
                    fileSizeBytes = sizeBytes,
                    thumbnailPath = thumbPath,
                    waveformPeaks = waveform,
                )
            }
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun inspectImage(
        uri: Uri,
        name: String,
        mimeType: String,
        ext: String,
        sizeBytes: Long,
        thumbDir: File,
    ): MediaAsset {
        val id = UUID.randomUUID().toString()
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: throw IllegalStateException("Cannot open image stream")

        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            throw IllegalStateException("Corrupt or unreadable image data")
        }

        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, 256, 256)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val thumb = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
        val thumbPath = thumb?.let { saveThumbnail(it, thumbDir, id) }

        return MediaAsset(
            id = id,
            name = name,
            uriString = uri.toString(),
            mimeType = mimeType,
            extension = ext,
            mediaType = MediaType.IMAGE,
            durationMs = 5_000L, // Default still duration on timeline
            width = boundsOpts.outWidth,
            height = boundsOpts.outHeight,
            fileSizeBytes = sizeBytes,
            thumbnailPath = thumbPath,
        )
    }

    private fun inspectAudio(
        uri: Uri,
        name: String,
        mimeType: String,
        ext: String,
        sizeBytes: Long,
    ): MediaAsset {
        val id = UUID.randomUUID().toString()
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var bitrate = 0L
        var sampleRate = 48000
        var channels = 2
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull() ?: 0L
        } catch (t: Throwable) {
            NexoraLogger.w("Media", "MetadataRetriever failed for audio '$name'", t)
        } finally {
            runCatching { retriever.release() }
        }

        runCatching {
            val extractor = MediaExtractor()
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                    break
                }
            }
            extractor.release()
        }

        if (durationMs <= 0L) {
            throw IllegalStateException("Audio stream has zero duration or invalid encoding")
        }

        val peaks = extractWaveformPeaks(uri, targetBuckets = 128)
        return MediaAsset(
            id = id,
            name = name,
            uriString = uri.toString(),
            mimeType = mimeType,
            extension = ext,
            mediaType = MediaType.AUDIO,
            durationMs = durationMs,
            bitrateBps = bitrate,
            sampleRateHz = sampleRate,
            channels = channels,
            fileSizeBytes = sizeBytes,
            waveformPeaks = peaks,
        )
    }

    private fun inspect3DModel(
        uri: Uri,
        name: String,
        mimeType: String,
        ext: String,
        sizeBytes: Long,
    ): MediaAsset {
        var vertices = 0
        var faces = 0
        var valid = true
        var errMsg: String? = null
        runCatching {
            when (ext.lowercase(Locale.US)) {
                "obj" -> {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.useLines { lines ->
                        for (line in lines.take(200_000)) {
                            when {
                                line.startsWith("v ") -> vertices++
                                line.startsWith("f ") -> faces++
                            }
                        }
                    }
                }
                "stl" -> {
                    // Header check only
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val header = ByteArray(84)
                        val read = stream.read(header)
                        if (read < 80) {
                            valid = false
                            errMsg = "Truncated STL header"
                        }
                    }
                }
                "glb" -> {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val magic = ByteArray(4)
                        if (stream.read(magic) == 4) {
                            val signature = String(magic, Charsets.US_ASCII)
                            if (signature != "glTF") {
                                valid = false
                                errMsg = "Invalid GLB magic header"
                            }
                        }
                    }
                }
                "gltf" -> {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
                        val snippet = CharArray(512)
                        val read = r.read(snippet)
                        if (read <= 0 || !String(snippet, 0, read).trimStart().startsWith("{")) {
                            valid = false
                            errMsg = "Invalid glTF JSON structure"
                        }
                    }
                }
            }
        }.onFailure {
            valid = false
            errMsg = it.message
        }

        return MediaAsset(
            id = UUID.randomUUID().toString(),
            name = name,
            uriString = uri.toString(),
            mimeType = mimeType,
            extension = ext,
            mediaType = MediaType.MODEL_3D,
            durationMs = 5_000L,
            fileSizeBytes = sizeBytes,
            vertexCount = vertices,
            faceCount = faces,
            isCorrupt = !valid,
            errorMessage = errMsg,
        )
    }

    /**
     * Real PCM RMS peak waveform extraction using MediaExtractor + MediaCodec.
     * Samples up to a capped budget to avoid blocking or blowing heap on long tracks.
     */
    private fun extractWaveformPeaks(uri: Uri, targetBuckets: Int): List<Float> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val m = f.getString(MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = f
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return emptyList()

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 10_000_000L
            extractor.selectTrack(audioTrackIndex)

            val buckets = FloatArray(targetBuckets)
            val counts = IntArray(targetBuckets)
            val info = MediaCodec.BufferInfo()

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            var sawInputEos = false
            var sawOutputEos = false
            var iterations = 0
            val maxIterations = 900 // Fast responsive cap on mobile devices

            while (!sawOutputEos && iterations < maxIterations) {
                iterations++
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                if (outIdx >= 0) {
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEos = true
                    }
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size >= 2) {
                        outBuf.order(ByteOrder.LITTLE_ENDIAN)
                        outBuf.position(info.offset)
                        val sampleCount = info.size / 2
                        var sumSq = 0.0
                        var readCount = 0
                        val stride = max(1, sampleCount / 16)
                        var s = 0
                        while (s < sampleCount) {
                            val pos = info.offset + s * 2
                            if (pos + 2 <= info.offset + info.size) {
                                val v = outBuf.getShort(pos).toDouble() / 32768.0
                                sumSq += v * v
                                readCount++
                            }
                            s += stride
                        }
                        if (readCount > 0) {
                            val rms = sqrt(sumSq / readCount).toFloat()
                            val frac = (info.presentationTimeUs.toFloat() / max(1L, durationUs).toFloat()).coerceIn(0f, 0.999f)
                            val bIdx = (frac * targetBuckets).toInt().coerceIn(0, targetBuckets - 1)
                            buckets[bIdx] = max(buckets[bIdx], rms)
                            counts[bIdx]++
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                }
            }

            // Fill sparse gaps cleanly via neighbor interpolation & normalize
            val peakMax = buckets.maxOrNull()?.coerceAtLeast(0.05f) ?: 1f
            val normalized = FloatArray(targetBuckets)
            for (i in 0 until targetBuckets) {
                val raw = if (counts[i] > 0) {
                    buckets[i]
                } else {
                    val left = if (i > 0) buckets[i - 1] else 0f
                    val right = if (i < targetBuckets - 1) buckets[i + 1] else 0f
                    (left + right) * 0.5f
                }
                normalized[i] = (raw / peakMax).coerceIn(0.04f, 1f)
            }
            normalized.toList()
        } catch (t: Throwable) {
            NexoraLogger.w("AudioWaveform", "Could not decode PCM waveform for $uri", t)
            emptyList()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun saveThumbnail(bitmap: Bitmap, thumbDir: File, id: String): String? = runCatching {
        if (!thumbDir.exists()) thumbDir.mkdirs()
        val file = File(thumbDir, "$id.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        }
        NexoraMemoryManager.putThumbnail(id, bitmap)
        file.absolutePath
    }.getOrNull()

    private fun scaleDownBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val scale = maxDim.toFloat() / max(w, h).toFloat()
        val targetW = max(1, (w * scale).toInt())
        val targetH = max(1, (h * scale).toInt())
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        if (scaled != source) source.recycle()
        return scaled
    }

    private fun calculateInSampleSize(rawW: Int, rawH: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (rawH > reqH || rawW > reqW) {
            val halfH = rawH / 2
            val halfW = rawW / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
