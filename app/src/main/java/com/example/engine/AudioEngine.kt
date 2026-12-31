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
import com.example.core.MediaType
import com.example.core.NexoraLogger
import com.example.core.ProjectModel
import com.example.core.TrackModel
import kotlin.math.abs

/**
 * Pure audio mix math (unit-testable) + pooled Media3 audio track playback engine.
 */
object AudioMixCalculator {

    fun computeEffectiveGain(
        clip: ClipModel,
        track: TrackModel?,
        anySoloActive: Boolean,
        timeMs: Long,
    ): Float {
        if (timeMs < clip.timelineStartMs || timeMs >= clip.timelineEndMs) return 0f
        if (!clip.visible || clip.audio.muted) return 0f
        if (track != null && (!track.visible || track.muted)) return 0f
        if (anySoloActive && !(clip.audio.solo || (track?.solo == true))) return 0f

        val baseGain = (clip.audio.volume * (track?.volume ?: 1f)).coerceIn(0f, 2f)
        val localPos = (timeMs - clip.timelineStartMs).coerceAtLeast(0L)
        val remaining = (clip.timelineEndMs - timeMs).coerceAtLeast(0L)

        val fadeInFactor = if (clip.audio.fadeInMs > 0L && localPos < clip.audio.fadeInMs) {
            (localPos.toFloat() / clip.audio.fadeInMs.toFloat()).coerceIn(0f, 1f)
        } else 1f

        val fadeOutFactor = if (clip.audio.fadeOutMs > 0L && remaining < clip.audio.fadeOutMs) {
            (remaining.toFloat() / clip.audio.fadeOutMs.toFloat()).coerceIn(0f, 1f)
        } else 1f

        return (baseGain * fadeInFactor * fadeOutFactor).coerceIn(0f, 1.5f)
    }

    fun hasAnySolo(project: ProjectModel): Boolean {
        return project.tracks.any { it.solo } || project.clips.any { it.audio.solo }
    }

    fun estimatePeakLevel(project: ProjectModel, timeMs: Long, isPlaying: Boolean): Float {
        if (!isPlaying) return 0f
        val solo = hasAnySolo(project)
        val trackMap = project.tracks.associateBy { it.id }
        val assetMap = project.assets.associateBy { it.id }
        var total = 0f
        for (clip in project.clips) {
            if (clip.mediaType != MediaType.AUDIO && clip.mediaType != MediaType.VIDEO) continue
            val gain = computeEffectiveGain(clip, trackMap[clip.trackId], solo, timeMs)
            if (gain <= 0f) continue
            val asset = clip.assetId?.let { assetMap[it] }
            val sampleAmp = if (asset != null && asset.waveformPeaks.isNotEmpty() && asset.durationMs > 0L) {
                val srcPos = clip.sourceInMs + (timeMs - clip.timelineStartMs)
                val frac = (srcPos.toFloat() / asset.durationMs.toFloat()).coerceIn(0f, 0.999f)
                asset.waveformPeaks[(frac * asset.waveformPeaks.size).toInt().coerceIn(0, asset.waveformPeaks.lastIndex)]
            } else {
                0.35f
            }
            total = maxOf(total, (sampleAmp * gain).coerceIn(0f, 1f))
        }
        return total
    }
}

class AudioEngine(private val context: Context) {
    private val maxConcurrentPlayers = 4
    private val audioPlayers = LinkedHashMap<String, ExoPlayer>(maxConcurrentPlayers, 0.75f, true)
    private val currentUriByClip = mutableMapOf<String, String>()

    fun syncToTimeline(
        project: ProjectModel,
        timeMs: Long,
        isPlaying: Boolean,
        speed: Float,
    ) {
        val soloActive = AudioMixCalculator.hasAnySolo(project)
        val trackMap = project.tracks.associateBy { it.id }
        val assetMap = project.assets.associateBy { it.id }

        val activeAudioClips = project.clips
            .filter { it.mediaType == MediaType.AUDIO && timeMs >= it.timelineStartMs && timeMs < it.timelineEndMs }
            .take(maxConcurrentPlayers)

        val activeIds = activeAudioClips.map { it.id }.toSet()

        // Pause inactive players (keep pooled up to cap)
        for ((clipId, player) in audioPlayers) {
            if (clipId !in activeIds && player.isPlaying) {
                player.pause()
            }
        }

        for (clip in activeAudioClips) {
            val asset = clip.assetId?.let { assetMap[it] } ?: continue
            if (asset.isCorrupt) continue
            val player = obtainPlayer(clip.id, asset.uriString) ?: continue
            val gain = AudioMixCalculator.computeEffectiveGain(clip, trackMap[clip.trackId], soloActive, timeMs)
            player.volume = gain.coerceIn(0f, 1f)
            player.setPlaybackSpeed(speed.coerceIn(0.25f, 4f))

            val targetSourcePos = (clip.sourceInMs + (timeMs - clip.timelineStartMs)).coerceAtLeast(0L)
            if (abs(player.currentPosition - targetSourcePos) > 140L) {
                player.seekTo(targetSourcePos)
            }
            if (isPlaying) {
                if (!player.isPlaying) player.play()
            } else {
                if (player.isPlaying) player.pause()
            }
        }
    }

    private fun obtainPlayer(clipId: String, uriString: String): ExoPlayer? {
        val existing = audioPlayers[clipId]
        if (existing != null) {
            if (currentUriByClip[clipId] != uriString) {
                existing.setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                existing.prepare()
                currentUriByClip[clipId] = uriString
            }
            return existing
        }

        if (audioPlayers.size >= maxConcurrentPlayers) {
            val eldestKey = audioPlayers.entries.firstOrNull()?.key
            if (eldestKey != null) {
                audioPlayers.remove(eldestKey)?.release()
                currentUriByClip.remove(eldestKey)
            }
        }

        return runCatching {
            ExoPlayer.Builder(context)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    false,
                )
                .build().also { player ->
                    player.addListener(object : Player.Listener {
                        override fun onPlayerError(error: PlaybackException) {
                            NexoraLogger.w("AudioEngine", "Audio clip $clipId error: ${error.errorCodeName}")
                        }
                    })
                    player.setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
                    player.prepare()
                    audioPlayers[clipId] = player
                    currentUriByClip[clipId] = uriString
                }
        }.onFailure {
            NexoraLogger.e("AudioEngine", "Failed allocating ExoPlayer for audio clip $clipId", it)
        }.getOrNull()
    }

    fun pauseAll() {
        for (player in audioPlayers.values) {
            if (player.isPlaying) player.pause()
        }
    }

    fun release() {
        for (player in audioPlayers.values) {
            runCatching { player.release() }
        }
        audioPlayers.clear()
        currentUriByClip.clear()
        NexoraLogger.d("AudioEngine", "Released pooled audio players")
    }
}
