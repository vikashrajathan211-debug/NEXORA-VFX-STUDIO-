package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.ClipModel
import com.example.core.EditorTool
import com.example.core.MediaAsset
import com.example.core.MediaType
import com.example.core.TimecodeUtil
import com.example.core.TrackModel
import com.example.core.TrackType
import com.example.ui.ActiveDialog
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import kotlin.math.max
import kotlin.math.roundToLong

@Composable
fun TimelinePanel(
    state: StudioUiState,
    onSeekTo: (Long) -> Unit,
    onSetTool: (EditorTool) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onSplitClipAt: (String, Long) -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: (Boolean) -> Unit,
    onToggleMultiSelect: () -> Unit,
    onToggleSnap: () -> Unit,
    onSnapPlayheadToEdge: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onSelectClip: (String, Boolean) -> Unit,
    onMoveClip: (String, Long, String?) -> Unit,
    onTrimStart: (String, Long) -> Unit,
    onTrimEnd: (String, Long) -> Unit,
    onCommitUndo: () -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackSolo: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackVisible: (String) -> Unit,
    onRenameTrack: (String, String) -> Unit,
    onDeleteTrack: (String) -> Unit,
    onOpenAddTrack: () -> Unit,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val project = state.project
    val density = LocalDensity.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

    var renameTrackTarget by remember { mutableStateOf<TrackModel?>(null) }
    var renameText by remember { mutableStateOf("") }

    val pxPerSec = state.timelineZoomPxPerSec
    val pxPerMs = pxPerSec / 1000f
    val timelineDurationMs = max(project.durationMs + 10_000L, 30_000L)
    val contentWidthDp = with(density) { (timelineDurationMs * pxPerMs).toDp() }.coerceAtLeast(640.dp)
    val headerWidthDp = 128.dp
    val rulerHeightDp = 24.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.base)
            .border(0.5.dp, c.border)
    ) {
        // Timeline Editing Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(Brush.verticalGradient(listOf(c.elevated, c.panel)))
                .border(0.5.dp, c.border)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(R.string.panel_timeline),
                color = c.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.padding(end = 6.dp),
            )
            StudioToolButton(
                icon = Icons.Default.NearMe,
                contentDescription = "Select tool",
                active = state.activeTool == EditorTool.SELECT,
                onClick = { onSetTool(EditorTool.SELECT) },
                visualHeight = 22.dp,
                testTag = "tool_select",
            )
            StudioToolButton(
                icon = Icons.Default.ContentCut,
                contentDescription = "Razor tool",
                active = state.activeTool == EditorTool.RAZOR,
                accentColor = c.audio,
                onClick = { onSetTool(EditorTool.RAZOR) },
                visualHeight = 22.dp,
                testTag = "tool_razor",
            )
            StudioToolButton(
                icon = Icons.Default.ContentCut,
                contentDescription = "Split at playhead",
                label = "Split",
                onClick = onSplitAtPlayhead,
                visualHeight = 22.dp,
                testTag = "timeline_split_btn",
            )
            StudioToolButton(
                icon = Icons.Default.ContentCut,
                contentDescription = "Cut selected clip",
                label = "Cut",
                enabled = state.selectedClipIds.isNotEmpty(),
                onClick = onCut,
                visualHeight = 22.dp,
                testTag = "timeline_cut_btn",
            )
            StudioToolButton(
                icon = Icons.Default.ContentPaste,
                contentDescription = "Paste clips",
                label = "Paste",
                enabled = state.clipboardClips.isNotEmpty(),
                onClick = onPaste,
                visualHeight = 22.dp,
                testTag = "timeline_paste_btn",
            )
            StudioToolButton(
                icon = Icons.Default.ContentCopy,
                contentDescription = "Duplicate selected clips",
                enabled = state.selectedClipIds.isNotEmpty(),
                onClick = onDuplicate,
                visualHeight = 22.dp,
                testTag = "timeline_duplicate_btn",
            )
            StudioToolButton(
                icon = Icons.Default.Delete,
                contentDescription = "Delete selected clips",
                enabled = state.selectedClipIds.isNotEmpty(),
                accentColor = c.danger,
                onClick = { onDelete(false) },
                visualHeight = 22.dp,
                testTag = "timeline_delete_btn",
            )
            StudioToolButton(
                icon = Icons.Default.DeleteSweep,
                contentDescription = "Ripple delete selected clips",
                label = "Ripple",
                enabled = state.selectedClipIds.isNotEmpty(),
                accentColor = c.danger,
                onClick = { onDelete(true) },
                visualHeight = 22.dp,
                testTag = "timeline_ripple_btn",
            )
            StudioToolButton(
                icon = Icons.Default.SelectAll,
                contentDescription = "Toggle multi-clip selection",
                active = state.multiSelectMode,
                onClick = onToggleMultiSelect,
                visualHeight = 22.dp,
                testTag = "timeline_multiselect_btn",
            )
            StudioToolButton(
                icon = Icons.Default.PushPin,
                contentDescription = "Toggle snap",
                active = state.workspacePrefs.snapEnabled,
                onClick = onToggleSnap,
                label = "Snap",
                visualHeight = 22.dp,
                testTag = "timeline_snap_btn",
            )
            StudioActionChip(
                text = "⇤Edge",
                selected = false,
                onClick = onSnapPlayheadToEdge,
            )
            Spacer(Modifier.width(4.dp))
            StudioIconButton(Icons.Default.ZoomOut, "Zoom out timeline", { onSetZoom(pxPerSec - 20f) })
            Text("${pxPerSec.toInt()}px/s", color = c.textMuted, style = MonoTextStyles.micro)
            StudioIconButton(Icons.Default.ZoomIn, "Zoom in timeline", { onSetZoom(pxPerSec + 20f) })
            StudioToolButton(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.cd_add_track),
                label = "Track",
                active = true,
                onClick = onOpenAddTrack,
                visualHeight = 22.dp,
                testTag = "timeline_add_track_btn",
            )
            StudioIconButton(Icons.Default.Close, stringResource(R.string.cd_toggle_timeline_panel), onCollapse)
        }

        // Scrollable Multi-Track Body
        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Left Pinned Track Headers
            Column(
                modifier = Modifier
                    .width(headerWidthDp)
                    .fillMaxHeight()
                    .background(c.panel)
                    .border(0.5.dp, c.border)
            ) {
                // Ruler corner cell
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rulerHeightDp)
                        .background(c.elevated)
                        .border(0.5.dp, c.border)
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = TimecodeUtil.formatShort(project.playheadMs),
                        color = c.playhead,
                        style = MonoTextStyles.timecodeSmall,
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(vScroll)
                ) {
                    project.tracks.sortedBy { it.orderIndex }.forEach { track ->
                        TrackHeaderRow(
                            track = track,
                            onMute = { onToggleTrackMute(track.id) },
                            onSolo = { onToggleTrackSolo(track.id) },
                            onLock = { onToggleTrackLock(track.id) },
                            onVisible = { onToggleTrackVisible(track.id) },
                            onRename = {
                                renameTrackTarget = track
                                renameText = track.name
                            },
                            onDelete = { onDeleteTrack(track.id) },
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            // Right Scrollable Ruler + Track Lanes
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(c.void)
                    .horizontalScroll(hScroll)
            ) {
                val sortedTracks = remember(project.tracks) { project.tracks.sortedBy { it.orderIndex } }
                val totalTracksHeight = sortedTracks.sumOf { it.heightDp.toDouble() }.toFloat().dp + 16.dp

                Column(modifier = Modifier.width(contentWidthDp).fillMaxHeight()) {
                    // Time Ruler
                    val rulerDesc = stringResource(R.string.cd_playhead)
                    val rulerTickColor = c.textMuted
                    val rulerBg = c.elevated
                    val rulerBorder = c.border
                    val majorStepMs = when {
                        pxPerSec >= 160f -> 1_000L
                        pxPerSec >= 80f -> 2_000L
                        pxPerSec >= 40f -> 5_000L
                        else -> 10_000L
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rulerHeightDp)
                            .background(rulerBg)
                            .border(0.5.dp, rulerBorder)
                            .semantics { contentDescription = rulerDesc }
                            .pointerInput(pxPerMs) {
                                detectTapGestures { offset ->
                                    onSeekTo((offset.x / pxPerMs).roundToLong().coerceAtLeast(0L))
                                }
                            }
                            .pointerInput(pxPerMs) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    onSeekTo((change.position.x / pxPerMs).roundToLong().coerceAtLeast(0L))
                                }
                            }
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            var t = 0L
                            val minor = (majorStepMs / 4L).coerceAtLeast(250L)
                            while (t <= timelineDurationMs) {
                                val x = t * pxPerMs
                                val isMajor = (t % majorStepMs) == 0L
                                val tickH = if (isMajor) size.height * 0.6f else size.height * 0.28f
                                drawLine(
                                    color = if (isMajor) rulerTickColor else rulerTickColor.copy(alpha = 0.4f),
                                    start = Offset(x, size.height - tickH),
                                    end = Offset(x, size.height),
                                    strokeWidth = if (isMajor) 1.2f else 0.75f,
                                )
                                t += minor
                            }
                        }
                        // Tick labels
                        var tLabel = 0L
                        while (tLabel <= timelineDurationMs) {
                            val xDp = with(density) { (tLabel * pxPerMs).toDp() }
                            Text(
                                text = TimecodeUtil.formatRulerTick(tLabel),
                                color = c.textSecondary,
                                style = MonoTextStyles.micro,
                                modifier = Modifier.offset(x = xDp + 3.dp, y = 2.dp),
                            )
                            tLabel += majorStepMs
                        }
                    }

                    // Track Lanes
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(vScroll)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            sortedTracks.forEach { track ->
                                val laneClips = project.clips.filter { it.trackId == track.id }
                                TrackLaneRow(
                                    track = track,
                                    clips = laneClips,
                                    assetMap = assetMap,
                                    selectedClipIds = state.selectedClipIds,
                                    activeTool = state.activeTool,
                                    pxPerMs = pxPerMs,
                                    snapLineMs = state.snapTargetIndicatorMs,
                                    onSelectClip = onSelectClip,
                                    onSplitClipAt = onSplitClipAt,
                                    onMoveClip = onMoveClip,
                                    onTrimStart = onTrimStart,
                                    onTrimEnd = onTrimEnd,
                                    onCommitUndo = onCommitUndo,
                                    onSeekTo = onSeekTo,
                                )
                            }
                            if (project.clips.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_timeline_hint),
                                        color = c.textMuted,
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }

                        // Snap Indicator Line
                        state.snapTargetIndicatorMs?.let { snapMs ->
                            val snapX = with(density) { (snapMs * pxPerMs).toDp() }
                            Box(
                                modifier = Modifier
                                    .offset(x = snapX)
                                    .width(1.5.dp)
                                    .height(totalTracksHeight)
                                    .background(c.audio)
                            )
                        }

                        // Playhead Line Overlay
                        val playheadX = with(density) { (project.playheadMs * pxPerMs).toDp() }
                        Box(
                            modifier = Modifier
                                .offset(x = playheadX)
                                .width(1.5.dp)
                                .height(totalTracksHeight)
                                .background(c.playhead)
                        )
                    }
                }

                // Playhead diamond handle on ruler
                val handleX = with(density) { (project.playheadMs * pxPerMs).toDp() } - 5.dp
                Box(
                    modifier = Modifier
                        .offset(x = handleX, y = rulerHeightDp - 10.dp)
                        .size(11.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(c.playhead)
                        .border(0.75.dp, c.void, RoundedCornerShape(2.dp))
                )
            }
        }
    }

    renameTrackTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTrackTarget = null },
            containerColor = c.elevated,
            title = { Text("Rename Track", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("Track Name", fontSize = 11.sp) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameTrack(target.id, renameText)
                    renameTrackTarget = null
                }) { Text("Save", color = c.playhead) }
            },
            dismissButton = {
                TextButton(onClick = { renameTrackTarget = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}

@Composable
private fun TrackHeaderRow(
    track: TrackModel,
    onMute: () -> Unit,
    onSolo: () -> Unit,
    onLock: () -> Unit,
    onVisible: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = StudioTheme.colors
    val accent = when (track.type) {
        TrackType.VIDEO -> c.video
        TrackType.AUDIO -> c.audio
        TrackType.OVERLAY -> c.overlay
        TrackType.COMPOSITING -> c.compositing
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(track.heightDp.dp)
            .background(if (track.muted || !track.visible) c.base else c.panel)
            .border(0.5.dp, c.border)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(Modifier.width(3.dp).height(12.dp).background(accent))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = track.name,
                    color = if (track.visible) c.textPrimary else c.textMuted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = onRename),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Edit,
                    contentDescription = "Rename track",
                    tint = c.textMuted,
                    modifier = Modifier.size(11.dp).clickable(onClick = onRename),
                )
                Spacer(Modifier.width(3.dp))
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete track",
                    tint = c.textMuted,
                    modifier = Modifier.size(11.dp).clickable(onClick = onDelete),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniTrackToggle("M", track.muted, c.danger, onMute)
            MiniTrackToggle("S", track.solo, c.audio, onSolo)
            Icon(
                if (track.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = "Toggle track visibility",
                tint = if (track.visible) c.textSecondary else c.textMuted,
                modifier = Modifier.size(13.dp).clickable(onClick = onVisible),
            )
            Icon(
                if (track.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                contentDescription = "Toggle track lock",
                tint = if (track.locked) c.audio else c.textMuted,
                modifier = Modifier.size(13.dp).clickable(onClick = onLock),
            )
        }
    }
}

@Composable
private fun MiniTrackToggle(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val c = StudioTheme.colors
    Box(
        modifier = Modifier
            .size(width = 16.dp, height = 14.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(if (active) accent.copy(alpha = 0.25f) else c.control)
            .border(0.5.dp, if (active) accent else c.border, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (active) accent else c.textSecondary,
            style = MonoTextStyles.micro.copy(fontWeight = FontWeight.Bold, fontSize = 8.sp),
        )
    }
}

@Composable
private fun TrackLaneRow(
    track: TrackModel,
    clips: List<ClipModel>,
    assetMap: Map<String, MediaAsset>,
    selectedClipIds: Set<String>,
    activeTool: EditorTool,
    pxPerMs: Float,
    snapLineMs: Long?,
    onSelectClip: (String, Boolean) -> Unit,
    onSplitClipAt: (String, Long) -> Unit,
    onMoveClip: (String, Long, String?) -> Unit,
    onTrimStart: (String, Long) -> Unit,
    onTrimEnd: (String, Long) -> Unit,
    onCommitUndo: () -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val c = StudioTheme.colors
    val density = LocalDensity.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(track.heightDp.dp)
            .background(if (track.muted) c.void.copy(alpha = 0.85f) else c.base.copy(alpha = 0.6f))
            .border(0.5.dp, c.gridLine)
            .pointerInput(pxPerMs) {
                detectTapGestures { offset ->
                    onSeekTo((offset.x / pxPerMs).roundToLong().coerceAtLeast(0L))
                }
            }
    ) {
        for (clip in clips) {
            val selected = clip.id in selectedClipIds
            val startDp = with(density) { (clip.timelineStartMs * pxPerMs).toDp() }
            val widthDp = with(density) { (clip.durationMs * pxPerMs).toDp() }.coerceAtLeast(18.dp)
            val asset = clip.assetId?.let { assetMap[it] }
            val baseColor = Color(clip.colorTagHex)
            var dragStartMs by remember(clip.id, clip.timelineStartMs) { mutableFloatStateOf(clip.timelineStartMs.toFloat()) }
            var trimStartMs by remember(clip.id, clip.timelineStartMs) { mutableFloatStateOf(clip.timelineStartMs.toFloat()) }
            var trimEndMs by remember(clip.id, clip.timelineEndMs) { mutableFloatStateOf(clip.timelineEndMs.toFloat()) }

            Box(
                modifier = Modifier
                    .offset(x = startDp)
                    .width(widthDp)
                    .fillMaxHeight()
                    .padding(vertical = 2.dp)
                    .testTag("clip_${clip.id}")
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                baseColor.copy(alpha = if (selected) 0.42f else 0.26f),
                                baseColor.copy(alpha = if (selected) 0.22f else 0.14f),
                            )
                        )
                    )
                    .border(
                        width = if (selected) 1.5.dp else 0.75.dp,
                        color = if (selected) c.playhead else baseColor.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(2.dp),
                    )
                    .pointerInput(clip.id, activeTool, pxPerMs) {
                        detectTapGestures { offset ->
                            if (activeTool == EditorTool.RAZOR) {
                                val splitMs = clip.timelineStartMs + (offset.x / pxPerMs).roundToLong()
                                onSplitClipAt(clip.id, splitMs)
                            } else {
                                onSelectClip(clip.id, false)
                            }
                        }
                    }
                    .pointerInput(clip.id, pxPerMs, track.locked, clip.locked) {
                        if (!track.locked && !clip.locked) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    dragStartMs = clip.timelineStartMs.toFloat()
                                    onSelectClip(clip.id, false)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragStartMs = (dragStartMs + dragAmount / pxPerMs).coerceAtLeast(0f)
                                    onMoveClip(clip.id, dragStartMs.roundToLong(), track.id)
                                },
                                onDragEnd = { onCommitUndo() },
                                onDragCancel = { onCommitUndo() },
                            )
                        }
                    }
            ) {
                // Waveform visualization for Audio and Video clips with extracted peaks
                if (asset != null && asset.waveformPeaks.isNotEmpty() && (clip.mediaType == MediaType.AUDIO || clip.mediaType == MediaType.VIDEO)) {
                    val peaks = asset.waveformPeaks
                    val waveColor = if (clip.audio.muted || track.muted) c.textMuted else if (clip.mediaType == MediaType.AUDIO) c.audio else baseColor.copy(alpha = 0.85f)
                    Canvas(modifier = Modifier.fillMaxSize().padding(top = 12.dp, bottom = 2.dp)) {
                        val barCount = (size.width / 3f).toInt().coerceIn(8, peaks.size)
                        val stepW = size.width / barCount
                        val midY = if (clip.mediaType == MediaType.AUDIO) size.height * 0.5f else size.height * 0.72f
                        val srcStartFrac = (clip.sourceInMs.toFloat() / asset.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                        val srcSpanFrac = (clip.durationMs.toFloat() / asset.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0.01f, 1f)
                        for (i in 0 until barCount) {
                            val localFrac = i.toFloat() / barCount.toFloat()
                            val pIdx = (((srcStartFrac + localFrac * srcSpanFrac) * peaks.size).toInt()).coerceIn(0, peaks.lastIndex)
                            val amp = peaks[pIdx] * size.height * (if (clip.mediaType == MediaType.AUDIO) 0.9f else 0.55f) * clip.audio.volume.coerceIn(0f, 1.3f)
                            val x = i * stepW + stepW * 0.5f
                            drawLine(waveColor.copy(alpha = 0.8f), Offset(x, midY - amp * 0.5f), Offset(x, midY + amp * 0.5f), strokeWidth = 1.5f)
                        }

                        // Fade-in / Fade-out envelope shading
                        if (clip.audio.fadeInMs > 0L) {
                            val fiW = (clip.audio.fadeInMs.toFloat() / clip.durationMs.coerceAtLeast(1L).toFloat()) * size.width
                            val p = Path().apply {
                                moveTo(0f, 0f); lineTo(fiW, 0f); lineTo(0f, size.height); close()
                            }
                            drawPath(p, Color.Black.copy(alpha = 0.45f))
                        }
                        if (clip.audio.fadeOutMs > 0L) {
                            val foW = (clip.audio.fadeOutMs.toFloat() / clip.durationMs.coerceAtLeast(1L).toFloat()) * size.width
                            val p = Path().apply {
                                moveTo(size.width, 0f); lineTo(size.width - foW, 0f); lineTo(size.width, size.height); close()
                            }
                            drawPath(p, Color.Black.copy(alpha = 0.45f))
                        }
                    }
                }

                // Clip Title Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(baseColor.copy(alpha = 0.3f))
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = clip.name,
                        color = c.textPrimary,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (clip.effects.isNotEmpty()) {
                        Text("FX:${clip.effects.size}", color = c.compositing, style = MonoTextStyles.micro.copy(fontSize = 7.sp))
                    }
                }

                // Left Trim Handle
                if (!track.locked && !clip.locked) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .width(8.dp)
                            .fillMaxHeight()
                            .background(if (selected) c.playhead.copy(alpha = 0.7f) else Color.Transparent)
                            .pointerInput(clip.id, pxPerMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = { trimStartMs = clip.timelineStartMs.toFloat() },
                                    onHorizontalDrag = { change, drag ->
                                        change.consume()
                                        trimStartMs = (trimStartMs + drag / pxPerMs).coerceAtLeast(0f)
                                        onTrimStart(clip.id, trimStartMs.roundToLong())
                                    },
                                    onDragEnd = { onCommitUndo() },
                                )
                            }
                    )
                    // Right Trim Handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(8.dp)
                            .fillMaxHeight()
                            .background(if (selected) c.playhead.copy(alpha = 0.7f) else Color.Transparent)
                            .pointerInput(clip.id, pxPerMs) {
                                detectHorizontalDragGestures(
                                    onDragStart = { trimEndMs = clip.timelineEndMs.toFloat() },
                                    onHorizontalDrag = { change, drag ->
                                        change.consume()
                                        trimEndMs = (trimEndMs + drag / pxPerMs).coerceAtLeast(100f)
                                        onTrimEnd(clip.id, trimEndMs.roundToLong())
                                    },
                                    onDragEnd = { onCommitUndo() },
                                )
                            }
                    )
                }
            }
        }
    }
}
