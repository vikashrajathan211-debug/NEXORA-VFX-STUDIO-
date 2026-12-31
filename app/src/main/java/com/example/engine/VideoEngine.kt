package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.core.ClipModel
import com.example.core.MediaAsset
import com.example.core.MediaType
import com.example.core.NexoraLogger
import com.example.core.ProjectModel
import kotlin.math.abs

/**
 * Primary Video Playback Engine powered by Android Media3 ExoPlayer.
 * Handles Play/Pause/Stop/Restart/Speed/Seek and safe timeline sync.
 */
class VideoEngine(
    context: Context,
    private val onError: (String) -> Unit,
) {
    val player: ExoPlayer = ExoPlayer.Builder(context)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(),
            true,
        )
        .build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    val msg = "Playback error (${error.errorCodeName}): ${error.message ?: "Unsupported stream"}"
                    NexoraLogger.e("VideoEngine", msg, error)
                    onError(msg)
                }
            })
        }

    private var boundClipId: String? = null
    private var boundUri: String? = null

    fun syncActiveVideoClip(
        project: ProjectModel,
        playheadMs: Long,
        isPlaying: Boolean,
        speed: Float,
    ): ClipModel? {
        val visualClips = TimelineEngine.activeVisualClipsAt(project, playheadMs)
        val activeVideo = visualClips.firstOrNull { it.mediaType == MediaType.VIDEO }
        val assetMap = project.assets.associateBy { it.id }

        if (activeVideo == null) {
            if (player.isPlaying) player.pause()
            if (boundClipId != null) {
                boundClipId = null
                boundUri = null
                player.clearMediaItems()
            }
            return null
        }

        val asset: MediaAsset = activeVideo.assetId?.let { assetMap[it] } ?: return activeVideo
        if (asset.isCorrupt) {
            if (player.isPlaying) player.pause()
            return activeVideo
        }

        val uriChanged = boundClipId != activeVideo.id || boundUri != asset.uriString
        if (uriChanged) {
            boundClipId = activeVideo.id
            boundUri = asset.uriString
            runCatching {
                player.setMediaItem(MediaItem.fromUri(Uri.parse(asset.uriString)))
                player.prepare()
            }.onFailure {
                NexoraLogger.e("VideoEngine", "Failed preparing video URI '${asset.name}'", it)
                onError("Could not load video '${asset.name}'")
            }
        }

        val track = project.tracks.firstOrNull { it.id == activeVideo.trackId }
        val gain = AudioMixCalculator.computeEffectiveGain(
            clip = activeVideo,
            track = track,
            anySoloActive = AudioMixCalculator.hasAnySolo(project),
            timeMs = playheadMs,
        )
        player.volume = gain.coerceIn(0f, 1f)
        player.setPlaybackSpeed(speed.coerceIn(0.25f, 4f))

        val desiredSourceMs = (activeVideo.sourceInMs + (playheadMs - activeVideo.timelineStartMs)).coerceAtLeast(0L)
        if (uriChanged || !isPlaying || abs(player.currentPosition - desiredSourceMs) > 180L) {
            player.seekTo(desiredSourceMs)
        }

        if (isPlaying) {
            if (!player.isPlaying) player.play()
        } else {
            if (player.isPlaying) player.pause()
        }
        return activeVideo
    }

    fun pause() {
        if (player.isPlaying) player.pause()
    }

    fun stopAndReset() {
        player.pause()
        player.seekTo(0L)
    }

    fun release() {
        runCatching { player.release() }
        boundClipId = null
        boundUri = null
        NexoraLogger.d("VideoEngine", "Released Media3 ExoPlayer")
    }
}
