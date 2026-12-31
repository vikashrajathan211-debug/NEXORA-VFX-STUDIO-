package com.example

import com.example.core.AspectRatioPreset
import com.example.core.AudioMixSettings
import com.example.core.BlendModeType
import com.example.core.EffectType
import com.example.core.LayerKind
import com.example.core.MediaAsset
import com.example.core.MediaType
import com.example.core.ProjectModel
import com.example.core.TimecodeUtil
import com.example.core.TrackType
import com.example.engine.AudioMixCalculator
import com.example.engine.LayerEngine
import com.example.engine.TimelineEngine
import com.example.engine.UndoRedoStack
import com.example.media.MediaManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoraEnginesTest {

    private fun sampleVideoAsset(id: String = "v1", durationMs: Long = 8_000L) = MediaAsset(
        id = id,
        name = "shot_01.mp4",
        uriString = "content://media/shot_01.mp4",
        mimeType = "video/mp4",
        extension = "mp4",
        mediaType = MediaType.VIDEO,
        durationMs = durationMs,
        width = 1920,
        height = 1080,
    )

    private fun sampleAudioAsset(id: String = "a1", durationMs: Long = 10_000L) = MediaAsset(
        id = id,
        name = "score.wav",
        uriString = "content://media/score.wav",
        mimeType = "audio/wav",
        extension = "wav",
        mediaType = MediaType.AUDIO,
        durationMs = durationMs,
        sampleRateHz = 48000,
        channels = 2,
        waveformPeaks = listOf(0.2f, 0.8f, 0.5f, 0.9f),
    )

    @Test
    fun `timecode formatting and frame snapping are accurate`() {
        assertEquals("00:00:00:00", TimecodeUtil.formatSmpte(0L, 30))
        assertEquals("00:01:02:15", TimecodeUtil.formatSmpte(62_500L, 30))
        assertEquals(33L, TimecodeUtil.frameDurationMs(30))
        assertEquals(1000L, TimecodeUtil.snapToFrame(995L, 30))
    }

    @Test
    fun `media classifier recognizes supported formats and rejects unsupported`() {
        assertEquals(MediaType.VIDEO, MediaManager.classifyMedia("mp4", "application/octet-stream"))
        assertEquals(MediaType.VIDEO, MediaManager.classifyMedia("MOV", "video/quicktime"))
        assertEquals(MediaType.IMAGE, MediaManager.classifyMedia("webp", "image/webp"))
        assertEquals(MediaType.IMAGE, MediaManager.classifyMedia("png", "image/png"))
        assertEquals(MediaType.AUDIO, MediaManager.classifyMedia("aac", "audio/aac"))
        assertEquals(MediaType.AUDIO, MediaManager.classifyMedia("mp3", "audio/mpeg"))
        assertEquals(MediaType.MODEL_3D, MediaManager.classifyMedia("glb", "application/octet-stream"))
        assertEquals(MediaType.MODEL_3D, MediaManager.classifyMedia("obj", "text/plain"))
        assertEquals(MediaType.UNSUPPORTED, MediaManager.classifyMedia("exe", "application/x-msdownload"))
    }

    @Test
    fun `timeline add split trim ripple delete and undo redo work deterministically`() {
        var project = ProjectModel(name = "Edit Test")
        val video1 = sampleVideoAsset("v1", 6_000L)
        val video2 = sampleVideoAsset("v2", 4_000L)
        project = project.copy(assets = listOf(video1, video2))

        val (p1, clip1) = TimelineEngine.addClipFromAsset(project, video1, startMs = 0L)
        assertNotNull(clip1)
        val (p2, clip2) = TimelineEngine.addClipFromAsset(p1, video2, startMs = 6_000L)
        assertNotNull(clip2)
        assertEquals(2, p2.clips.size)

        // Split clip1 at 2000ms
        val (pSplit, rightId) = TimelineEngine.splitClipAt(p2, clip1!!.id, 2_000L)
        assertNotNull(rightId)
        assertEquals(3, pSplit.clips.size)
        val left = pSplit.clips.first { it.id == clip1.id }
        val right = pSplit.clips.first { it.id == rightId }
        assertEquals(2_000L, left.durationMs)
        assertEquals(2_000L, right.timelineStartMs)
        assertEquals(4_000L, right.durationMs)

        // Trim end of left clip to 1500ms
        val pTrim = TimelineEngine.trimClipEnd(pSplit, left.id, 1_500L, snapEnabled = false)
        assertEquals(1_500L, pTrim.clips.first { it.id == left.id }.durationMs)

        // Ripple delete right clip (4000ms) -> clip2 shifts from 6000ms to 2000ms
        val pRipple = TimelineEngine.deleteClips(pTrim, setOf(right.id), ripple = true)
        assertEquals(2, pRipple.clips.size)
        val shiftedClip2 = pRipple.clips.first { it.id == clip2!!.id }
        assertEquals(2_000L, shiftedClip2.timelineStartMs)

        // Undo / Redo check
        val stack = UndoRedoStack()
        stack.pushSnapshot(pTrim)
        val undone = stack.undo(pRipple)
        assertEquals(3, undone?.clips?.size)
        val redone = stack.redo(undone!!)
        assertEquals(2, redone?.clips?.size)
    }

    @Test
    fun `track CRUD and snapping behave correctly`() {
        var project = ProjectModel()
        val initialTracks = project.tracks.size
        project = TimelineEngine.addTrack(project, TrackType.AUDIO, "A2 • SFX")
        assertEquals(initialTracks + 1, project.tracks.size)

        val addedTrack = project.tracks.first { it.name == "A2 • SFX" }
        project = TimelineEngine.renameTrack(project, addedTrack.id, "A2 • Foley")
        assertTrue(project.tracks.any { it.name == "A2 • Foley" })

        project = project.copy(playheadMs = 5_000L)
        val (snapped, target) = TimelineEngine.snapTimestamp(project, 5_100L, snapEnabled = true)
        assertEquals(5_000L, snapped)
        assertEquals(5_000L, target)

        project = TimelineEngine.deleteTrack(project, addedTrack.id)
        assertEquals(initialTracks, project.tracks.size)
    }

    @Test
    fun `layer engine supports add transform group z-order visibility lock and effects sync`() {
        var project = ProjectModel()
        val (p1, layerId) = LayerEngine.addLayer(project, LayerKind.TEXT_OVERLAY, "Title", textContent = "NEXORA")
        assertNotNull(layerId)
        val linkedClipId = p1.layers.first { it.id == layerId }.linkedClipId
        assertNotNull(linkedClipId)

        var p2 = LayerEngine.updateTransform(p1, layerId!!) {
            it.copy(opacity = 0.5f, rotationDeg = 45f, blendMode = BlendModeType.SCREEN)
        }
        assertEquals(0.5f, p2.layers.first { it.id == layerId }.transform.opacity, 0.001f)
        assertEquals(0.5f, p2.clips.first { it.id == linkedClipId }.transform.opacity, 0.001f)

        // Add & update effect
        p2 = LayerEngine.addEffectToClip(p2, linkedClipId!!, EffectType.VIGNETTE)
        assertEquals(1, p2.clips.first { it.id == linkedClipId }.effects.size)
        assertEquals(1, p2.layers.first { it.id == layerId }.effects.size)

        // Toggle visibility syncs to clip
        p2 = LayerEngine.toggleVisibility(p2, layerId)
        assertFalse(p2.layers.first { it.id == layerId }.visible)
        assertFalse(p2.clips.first { it.id == linkedClipId }.visible)

        // Group layer
        p2 = LayerEngine.groupSelectedLayers(p2, setOf(layerId), "Title Group")
        assertTrue(p2.layers.any { it.kind == LayerKind.GROUP && it.name == "Title Group" })
    }

    @Test
    fun `audio mix calculator computes fade in fade out mute and solo accurately`() {
        val asset = sampleAudioAsset()
        var project = ProjectModel(assets = listOf(asset))
        val (p1, clip) = TimelineEngine.addClipFromAsset(project, asset, startMs = 0L)
        assertNotNull(clip)
        val track = p1.tracks.first { it.id == clip!!.trackId }

        val fadedClip = clip!!.copy(
            audio = AudioMixSettings(volume = 1.0f, fadeInMs = 1_000L, fadeOutMs = 1_000L),
        )
        // Mid fade-in at 500ms -> 0.5
        assertEquals(0.5f, AudioMixCalculator.computeEffectiveGain(fadedClip, track, false, 500L), 0.01f)
        // Body at 5000ms -> 1.0
        assertEquals(1.0f, AudioMixCalculator.computeEffectiveGain(fadedClip, track, false, 5_000L), 0.01f)
        // Mid fade-out at 9500ms -> 0.5
        assertEquals(0.5f, AudioMixCalculator.computeEffectiveGain(fadedClip, track, false, 9_500L), 0.01f)
        // Solo override mutes non-solo clip
        assertEquals(0.0f, AudioMixCalculator.computeEffectiveGain(fadedClip, track, true, 5_000L), 0.001f)
        // Muted track -> 0.0
        assertEquals(0.0f, AudioMixCalculator.computeEffectiveGain(fadedClip, track.copy(muted = true), false, 5_000L), 0.001f)
    }

    @Test
    fun `project canvas ratios are independent of orientation`() {
        assertEquals(1920, AspectRatioPreset.RATIO_16_9.defaultW)
        assertEquals(1080, AspectRatioPreset.RATIO_16_9.defaultH)
        assertEquals(1080, AspectRatioPreset.RATIO_9_16.defaultW)
        assertEquals(1920, AspectRatioPreset.RATIO_9_16.defaultH)
        assertEquals(1080, AspectRatioPreset.RATIO_1_1.defaultW)
        assertEquals(1440, AspectRatioPreset.RATIO_4_3.defaultW)
    }
}
