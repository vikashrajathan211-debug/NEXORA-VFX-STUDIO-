package com.example.engine

import com.example.core.BlendModeType
import com.example.core.ClipModel
import com.example.core.EffectNode
import com.example.core.LayerKind
import com.example.core.LayerModel
import com.example.core.MediaAsset
import com.example.core.MediaType
import com.example.core.ProjectModel
import com.example.core.TimecodeUtil
import com.example.core.TrackModel
import com.example.core.TrackType
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure deterministic Timeline & Cutting/Trimming Engine.
 * Zero Android UI dependency so every editing operation is directly unit-testable.
 */
object TimelineEngine {

    const val MIN_CLIP_DURATION_MS = 100L
    const val DEFAULT_SNAP_THRESHOLD_MS = 160L

    fun addTrack(project: ProjectModel, type: TrackType, customName: String? = null): ProjectModel {
        val countOfType = project.tracks.count { it.type == type } + 1
        val name = customName?.trim().takeUnless { it.isNullOrBlank() } ?: "${type.prefix}$countOfType • ${type.label}"
        val newTrack = TrackModel(
            id = "track_${UUID.randomUUID().toString().take(8)}",
            name = name,
            type = type,
            orderIndex = if (type == TrackType.AUDIO) project.tracks.size else 0,
            heightDp = if (type == TrackType.VIDEO || type == TrackType.AUDIO) 44f else 38f,
        )
        val updated = if (type == TrackType.AUDIO) {
            project.tracks + newTrack
        } else {
            listOf(newTrack) + project.tracks
        }.mapIndexed { idx, t -> t.copy(orderIndex = idx) }
        return project.copy(tracks = updated)
    }

    fun deleteTrack(project: ProjectModel, trackId: String): ProjectModel {
        if (project.tracks.size <= 1) return project
        val removedClipIds = project.clips.filter { it.trackId == trackId }.map { it.id }.toSet()
        return project.copy(
            tracks = project.tracks.filterNot { it.id == trackId }.mapIndexed { idx, t -> t.copy(orderIndex = idx) },
            clips = project.clips.filterNot { it.trackId == trackId },
            layers = project.layers.filterNot { it.linkedClipId in removedClipIds },
        )
    }

    fun renameTrack(project: ProjectModel, trackId: String, newName: String): ProjectModel {
        val clean = newName.trim().ifBlank { return project }
        return project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(name = clean) else it })
    }

    fun updateTrack(project: ProjectModel, trackId: String, transform: (TrackModel) -> TrackModel): ProjectModel {
        return project.copy(tracks = project.tracks.map { if (it.id == trackId) transform(it) else it })
    }

    fun findBestTrackForMedia(project: ProjectModel, mediaType: MediaType): TrackModel? {
        return when (mediaType) {
            MediaType.AUDIO -> project.tracks.firstOrNull { it.type == TrackType.AUDIO && !it.locked }
                ?: project.tracks.firstOrNull { it.type == TrackType.AUDIO }
            MediaType.VIDEO -> project.tracks.firstOrNull { it.type == TrackType.VIDEO && !it.locked }
                ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }
            MediaType.IMAGE, MediaType.MODEL_3D -> project.tracks.firstOrNull { it.type == TrackType.OVERLAY && !it.locked }
                ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO && !it.locked }
                ?: project.tracks.firstOrNull()
            MediaType.UNSUPPORTED -> null
        }
    }

    fun colorTagForMedia(mediaType: MediaType): Long = when (mediaType) {
        MediaType.VIDEO -> 0xFF38BDF8L
        MediaType.AUDIO -> 0xFFF59E0BL
        MediaType.IMAGE -> 0xFFFB7185L
        MediaType.MODEL_3D -> 0xFF2DD4BFL
        MediaType.UNSUPPORTED -> 0xFFEF4444L
    }

    fun addClipFromAsset(
        project: ProjectModel,
        asset: MediaAsset,
        startMs: Long? = null,
        targetTrackId: String? = null,
    ): Pair<ProjectModel, ClipModel?> {
        if (asset.isCorrupt || asset.mediaType == MediaType.UNSUPPORTED) return project to null
        val track = targetTrackId?.let { id -> project.tracks.firstOrNull { it.id == id } }
            ?: findBestTrackForMedia(project, asset.mediaType)
            ?: return project to null
        if (track.locked) return project to null

        val duration = when (asset.mediaType) {
            MediaType.VIDEO, MediaType.AUDIO -> asset.durationMs.coerceAtLeast(500L)
            MediaType.IMAGE, MediaType.MODEL_3D -> 5_000L
            MediaType.UNSUPPORTED -> return project to null
        }

        val resolvedStart = startMs ?: run {
            val endOnTrack = project.clips.filter { it.trackId == track.id }.maxOfOrNull { it.timelineEndMs } ?: 0L
            max(0L, endOnTrack)
        }

        val clip = ClipModel(
            trackId = track.id,
            assetId = asset.id,
            name = asset.name.substringBeforeLast('.').ifBlank { asset.name },
            mediaType = asset.mediaType,
            timelineStartMs = resolvedStart,
            durationMs = duration,
            sourceInMs = 0L,
            sourceDurationMs = duration,
            colorTagHex = colorTagForMedia(asset.mediaType),
        )

        val updatedLayers = if (asset.mediaType != MediaType.AUDIO) {
            val kind = if (asset.mediaType == MediaType.MODEL_3D) LayerKind.MODEL_3D else LayerKind.MEDIA_CLIP
            val layer = LayerModel(
                name = clip.name,
                kind = kind,
                linkedClipId = clip.id,
                zOrder = (project.layers.maxOfOrNull { it.zOrder } ?: -1) + 1,
            )
            project.layers + layer
        } else {
            project.layers
        }

        return project.copy(
            clips = project.clips + clip,
            layers = updatedLayers,
        ) to clip
    }

    fun addProceduralLayerClip(
        project: ProjectModel,
        kind: LayerKind,
        name: String,
        startMs: Long,
        durationMs: Long = 4_000L,
        textContent: String? = null,
        solidColorHex: Long? = null,
    ): Pair<ProjectModel, ClipModel?> {
        val targetTrack = project.tracks.firstOrNull {
            it.type == if (kind == LayerKind.ADJUSTMENT) TrackType.COMPOSITING else TrackType.OVERLAY
        } ?: project.tracks.firstOrNull { it.type != TrackType.AUDIO } ?: return project to null

        val clip = ClipModel(
            trackId = targetTrack.id,
            assetId = null,
            name = name,
            mediaType = MediaType.IMAGE,
            timelineStartMs = startMs.coerceAtLeast(0L),
            durationMs = durationMs.coerceAtLeast(MIN_CLIP_DURATION_MS),
            sourceInMs = 0L,
            sourceDurationMs = durationMs.coerceAtLeast(MIN_CLIP_DURATION_MS),
            colorTagHex = if (kind == LayerKind.ADJUSTMENT) 0xFFA78BFAL else 0xFFFB7185L,
            textContent = textContent,
            solidColorHex = solidColorHex,
        )
        val layer = LayerModel(
            name = name,
            kind = kind,
            linkedClipId = clip.id,
            zOrder = (project.layers.maxOfOrNull { it.zOrder } ?: -1) + 1,
            textContent = textContent,
            solidColorHex = solidColorHex,
        )
        return project.copy(
            clips = project.clips + clip,
            layers = project.layers + layer,
        ) to clip
    }

    fun snapTimestamp(
        project: ProjectModel,
        candidateMs: Long,
        snapEnabled: Boolean,
        excludeClipIds: Set<String> = emptySet(),
        thresholdMs: Long = DEFAULT_SNAP_THRESHOLD_MS,
    ): Pair<Long, Long?> {
        val clamped = candidateMs.coerceAtLeast(0L)
        if (!snapEnabled) return clamped to null

        val snapTargets = mutableListOf(0L, project.playheadMs)
        for (clip in project.clips) {
            if (clip.id !in excludeClipIds) {
                snapTargets.add(clip.timelineStartMs)
                snapTargets.add(clip.timelineEndMs)
            }
        }
        var bestTarget: Long? = null
        var bestDiff = thresholdMs + 1L
        for (target in snapTargets) {
            val diff = abs(target - clamped)
            if (diff <= thresholdMs && diff < bestDiff) {
                bestDiff = diff
                bestTarget = target
            }
        }
        val finalMs = bestTarget ?: TimecodeUtil.snapToFrame(clamped, project.settings.fps)
        return finalMs.coerceAtLeast(0L) to bestTarget
    }

    fun moveClip(
        project: ProjectModel,
        clipId: String,
        newStartMs: Long,
        newTrackId: String? = null,
        snapEnabled: Boolean = true,
    ): ProjectModel {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (clip.locked) return project
        val targetTrackId = newTrackId ?: clip.trackId
        val targetTrack = project.tracks.firstOrNull { it.id == targetTrackId } ?: return project
        if (targetTrack.locked) return project

        // Keep audio clips on audio tracks and visual clips on visual tracks
        val isAudioClip = clip.mediaType == MediaType.AUDIO
        val isAudioTrack = targetTrack.type == TrackType.AUDIO
        val resolvedTrackId = if (isAudioClip == isAudioTrack) targetTrackId else clip.trackId

        val (snappedStart, _) = snapTimestamp(project, newStartMs, snapEnabled, excludeClipIds = setOf(clipId))
        return project.copy(
            clips = project.clips.map {
                if (it.id == clipId) it.copy(timelineStartMs = snappedStart, trackId = resolvedTrackId) else it
            }
        )
    }

    fun splitClipAt(project: ProjectModel, clipId: String, splitTimeMs: Long): Pair<ProjectModel, String?> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to null
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (clip.locked || track?.locked == true) return project to null

        val snapped = TimecodeUtil.snapToFrame(splitTimeMs, project.settings.fps)
        val minCut = clip.timelineStartMs + MIN_CLIP_DURATION_MS
        val maxCut = clip.timelineEndMs - MIN_CLIP_DURATION_MS
        if (snapped < minCut || snapped > maxCut) return project to null

        val leftDuration = snapped - clip.timelineStartMs
        val rightDuration = clip.durationMs - leftDuration

        val leftClip = clip.copy(durationMs = leftDuration)
        val rightClip = clip.copy(
            id = UUID.randomUUID().toString(),
            name = "${clip.name} (2)",
            timelineStartMs = snapped,
            durationMs = rightDuration,
            sourceInMs = clip.sourceInMs + leftDuration,
            // Split fade-in on left, fade-out on right cleanly
            audio = clip.audio.copy(fadeOutMs = 0L),
        )
        val adjustedLeft = leftClip.copy(audio = leftClip.audio.copy(fadeOutMs = min(leftClip.audio.fadeOutMs, leftDuration / 2)))
        val adjustedRight = rightClip.copy(audio = rightClip.audio.copy(fadeInMs = 0L, fadeOutMs = clip.audio.fadeOutMs))

        val newClips = project.clips.flatMap {
            if (it.id == clipId) listOf(adjustedLeft, adjustedRight) else listOf(it)
        }
        val parentLayer = project.layers.firstOrNull { it.linkedClipId == clipId }
        val newLayers = if (parentLayer != null) {
            project.layers + parentLayer.copy(
                id = UUID.randomUUID().toString(),
                name = "${parentLayer.name} (2)",
                linkedClipId = adjustedRight.id,
                zOrder = parentLayer.zOrder + 1,
            )
        } else {
            project.layers
        }
        return project.copy(clips = newClips, layers = newLayers) to adjustedRight.id
    }

    fun splitAllAtPlayhead(project: ProjectModel, selectedIds: Set<String>): Pair<ProjectModel, Set<String>> {
        val candidates = if (selectedIds.isNotEmpty()) {
            project.clips.filter { it.id in selectedIds && project.playheadMs > it.timelineStartMs && project.playheadMs < it.timelineEndMs }
        } else {
            project.clips.filter { project.playheadMs > it.timelineStartMs && project.playheadMs < it.timelineEndMs }
        }
        if (candidates.isEmpty()) return project to selectedIds
        var current = project
        val createdIds = mutableSetOf<String>()
        for (c in candidates) {
            val (next, rightId) = splitClipAt(current, c.id, project.playheadMs)
            current = next
            if (rightId != null) createdIds.add(rightId)
        }
        return current to if (createdIds.isNotEmpty()) createdIds else selectedIds
    }

    fun trimClipStart(project: ProjectModel, clipId: String, newStartMs: Long, snapEnabled: Boolean = true): ProjectModel {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (clip.locked) return project
        val (snapped, _) = snapTimestamp(project, newStartMs, snapEnabled, excludeClipIds = setOf(clipId))
        val minAllowedStart = if (clip.mediaType == MediaType.IMAGE || clip.mediaType == MediaType.MODEL_3D) {
            0L
        } else {
            (clip.timelineStartMs - clip.sourceInMs).coerceAtLeast(0L)
        }
        val maxAllowedStart = clip.timelineEndMs - MIN_CLIP_DURATION_MS
        val clampedStart = snapped.coerceIn(minAllowedStart, maxAllowedStart)
        val delta = clampedStart - clip.timelineStartMs
        val newDuration = clip.durationMs - delta
        val newSourceIn = (clip.sourceInMs + delta).coerceAtLeast(0L)
        return project.copy(
            clips = project.clips.map {
                if (it.id == clipId) it.copy(
                    timelineStartMs = clampedStart,
                    durationMs = newDuration,
                    sourceInMs = if (clip.mediaType == MediaType.IMAGE) 0L else newSourceIn,
                ) else it
            }
        )
    }

    fun trimClipEnd(project: ProjectModel, clipId: String, newEndMs: Long, snapEnabled: Boolean = true): ProjectModel {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (clip.locked) return project
        val (snapped, _) = snapTimestamp(project, newEndMs, snapEnabled, excludeClipIds = setOf(clipId))
        val minAllowedEnd = clip.timelineStartMs + MIN_CLIP_DURATION_MS
        val maxAllowedEnd = if (clip.mediaType == MediaType.IMAGE || clip.mediaType == MediaType.MODEL_3D) {
            clip.timelineStartMs + 300_000L
        } else {
            clip.timelineStartMs + (clip.sourceDurationMs - clip.sourceInMs).coerceAtLeast(MIN_CLIP_DURATION_MS)
        }
        val clampedEnd = snapped.coerceIn(minAllowedEnd, max(minAllowedEnd, maxAllowedEnd))
        return project.copy(
            clips = project.clips.map {
                if (it.id == clipId) it.copy(durationMs = clampedEnd - it.timelineStartMs) else it
            }
        )
    }

    fun adjustDuration(project: ProjectModel, clipId: String, durationMs: Long): ProjectModel {
        return trimClipEnd(project, clipId, (project.clips.firstOrNull { it.id == clipId }?.timelineStartMs ?: 0L) + durationMs, snapEnabled = false)
    }

    fun deleteClips(project: ProjectModel, clipIds: Set<String>, ripple: Boolean): ProjectModel {
        if (clipIds.isEmpty()) return project
        val toRemove = project.clips.filter { it.id in clipIds && !it.locked }
        if (toRemove.isEmpty()) return project
        val removeIds = toRemove.map { it.id }.toSet()

        val remaining = project.clips.filterNot { it.id in removeIds }
        val finalClips = if (ripple) {
            // Shift subsequent clips on each affected track left by the removed gap
            val groupedByTrack = remaining.groupBy { it.trackId }.toMutableMap()
            for (removed in toRemove.sortedByDescending { it.timelineStartMs }) {
                val trackClips = groupedByTrack[removed.trackId] ?: continue
                groupedByTrack[removed.trackId] = trackClips.map { c ->
                    if (c.timelineStartMs >= removed.timelineEndMs) {
                        c.copy(timelineStartMs = (c.timelineStartMs - removed.durationMs).coerceAtLeast(0L))
                    } else {
                        c
                    }
                }
            }
            groupedByTrack.values.flatten()
        } else {
            remaining
        }

        return project.copy(
            clips = finalClips,
            layers = project.layers.filterNot { it.linkedClipId in removeIds },
        )
    }

    fun duplicateClips(project: ProjectModel, clipIds: Set<String>): Pair<ProjectModel, Set<String>> {
        val sources = project.clips.filter { it.id in clipIds }
        if (sources.isEmpty()) return project to emptySet()
        val newClips = mutableListOf<ClipModel>()
        val newLayers = mutableListOf<LayerModel>()
        val newIds = mutableSetOf<String>()
        for (src in sources) {
            val copy = src.copy(
                id = UUID.randomUUID().toString(),
                name = "${src.name} Copy",
                timelineStartMs = src.timelineEndMs,
            )
            newClips.add(copy)
            newIds.add(copy.id)
            project.layers.firstOrNull { it.linkedClipId == src.id }?.let { srcLayer ->
                newLayers.add(
                    srcLayer.copy(
                        id = UUID.randomUUID().toString(),
                        name = "${srcLayer.name} Copy",
                        linkedClipId = copy.id,
                        zOrder = (project.layers.maxOfOrNull { it.zOrder } ?: 0) + newLayers.size + 1,
                    )
                )
            }
        }
        return project.copy(
            clips = project.clips + newClips,
            layers = project.layers + newLayers,
        ) to newIds
    }

    fun pasteClips(project: ProjectModel, clipboard: List<ClipModel>, atTimeMs: Long): Pair<ProjectModel, Set<String>> {
        if (clipboard.isEmpty()) return project to emptySet()
        val earliest = clipboard.minOf { it.timelineStartMs }
        val offset = atTimeMs.coerceAtLeast(0L) - earliest
        val pasted = mutableListOf<ClipModel>()
        val pastedIds = mutableSetOf<String>()
        for (src in clipboard) {
            val trackExists = project.tracks.any { it.id == src.trackId }
            val trackId = if (trackExists) src.trackId else findBestTrackForMedia(project, src.mediaType)?.id ?: continue
            val copy = src.copy(
                id = UUID.randomUUID().toString(),
                trackId = trackId,
                timelineStartMs = (src.timelineStartMs + offset).coerceAtLeast(0L),
            )
            pasted.add(copy)
            pastedIds.add(copy.id)
        }
        return project.copy(clips = project.clips + pasted) to pastedIds
    }

    fun updateClip(project: ProjectModel, clipId: String, updater: (ClipModel) -> ClipModel): ProjectModel {
        return project.copy(clips = project.clips.map { if (it.id == clipId) updater(it) else it })
    }

    fun snapPlayheadToNearestClipEdge(project: ProjectModel): Long {
        val edges = project.clips.flatMap { listOf(it.timelineStartMs, it.timelineEndMs) } + 0L
        return edges.minByOrNull { abs(it - project.playheadMs) } ?: project.playheadMs
    }

    fun activeVisualClipsAt(project: ProjectModel, timeMs: Long): List<ClipModel> {
        val visibleTrackIds = project.tracks.filter { it.visible && it.type != TrackType.AUDIO }.associateBy { it.id }
        return project.clips
            .filter { clip ->
                clip.visible &&
                    clip.mediaType != MediaType.AUDIO &&
                    clip.trackId in visibleTrackIds &&
                    timeMs >= clip.timelineStartMs &&
                    timeMs < clip.timelineEndMs
            }
            .sortedByDescending { visibleTrackIds[it.trackId]?.orderIndex ?: 0 }
    }

    fun activeAudioClipsAt(project: ProjectModel, timeMs: Long): List<ClipModel> {
        return project.clips.filter { clip ->
            clip.visible &&
                (clip.mediaType == MediaType.AUDIO || clip.mediaType == MediaType.VIDEO) &&
                timeMs >= clip.timelineStartMs &&
                timeMs < clip.timelineEndMs
        }
    }
}

/**
 * Bounded Undo/Redo snapshot history manager.
 */
class UndoRedoStack(private val maxHistory: Int = 50) {
    private val undoStack = ArrayDeque<ProjectModel>()
    private val redoStack = ArrayDeque<ProjectModel>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushSnapshot(state: ProjectModel) {
        if (undoStack.size >= maxHistory) undoStack.removeFirst()
        undoStack.addLast(state)
        redoStack.clear()
    }

    fun undo(current: ProjectModel): ProjectModel? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: ProjectModel): ProjectModel? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
