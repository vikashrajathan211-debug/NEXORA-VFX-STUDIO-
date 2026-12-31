package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AspectRatioPreset
import com.example.core.EffectType
import com.example.core.FrameRatePreset
import com.example.core.LayerKind
import com.example.core.NexoraLogger
import com.example.core.TimecodeUtil
import com.example.core.TrackType
import com.example.core.WorkspaceLayoutPreset
import com.example.ui.ActiveDialog
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioDialogsHost(
    state: StudioUiState,
    onDismiss: () -> Unit,
    onCreateProject: (String, AspectRatioPreset, Int) -> Unit,
    onOpenProject: (String) -> Unit,
    onSaveAs: (String) -> Unit,
    onRenameProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit,
    onUpdateSettings: (String, AspectRatioPreset, Int, Int, Int, Int) -> Unit,
    onApplyLayout: (WorkspaceLayoutPreset) -> Unit,
    onSaveCustomLayout: (String) -> Unit,
    onDeleteCustomLayout: (String) -> Unit,
    onAddLayer: (LayerKind, String, String?, Long?) -> Unit,
    onAddTrack: (TrackType, String?) -> Unit,
    onAddEffect: (EffectType) -> Unit,
    onRenderFramePng: (Boolean, Boolean) -> Unit,
    onExportPackage: () -> Unit,
    onRestoreRecovery: () -> Unit,
    onDiscardRecovery: () -> Unit,
    onClearLogs: () -> Unit,
) {
    val c = StudioTheme.colors
    when (state.activeDialog) {
        ActiveDialog.NONE -> Unit

        ActiveDialog.RECOVERY_PROMPT -> {
            val rec = state.recoveryCandidate
            AlertDialog(
                onDismissRequest = onDiscardRecovery,
                containerColor = c.elevated,
                title = { Text("Unsaved Session Found", color = c.audio, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "An autosave recovery snapshot exists for '${rec?.name ?: state.project.name}' (${rec?.clips?.size ?: 0} clips). Restore it or discard?",
                        color = c.textPrimary,
                        fontSize = 12.sp,
                    )
                },
                confirmButton = {
                    TextButton(onClick = onRestoreRecovery) { Text("Restore Snapshot", color = c.playhead) }
                },
                dismissButton = {
                    TextButton(onClick = onDiscardRecovery) { Text("Discard", color = c.textSecondary) }
                },
            )
        }

        ActiveDialog.NEW_PROJECT -> {
            var name by remember { mutableStateOf("Nexora Sequence ${state.recentProjects.size + 1}") }
            var ratio by remember { mutableStateOf(AspectRatioPreset.RATIO_16_9) }
            var fps by remember { mutableIntStateOf(30) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("New Project", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true)
                        Text("Canvas Ratio", color = c.textSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AspectRatioPreset.entries.forEach { preset ->
                                StudioActionChip(preset.label, ratio == preset, { ratio = preset })
                            }
                        }
                        Text("Frame Rate", color = c.textSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FrameRatePreset.entries.forEach { fr ->
                                StudioActionChip(fr.label, fps == fr.fps, { fps = fr.fps })
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { onCreateProject(name, ratio, fps) }) { Text("Create", color = c.playhead) } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.SAVE_AS -> {
            var name by remember { mutableStateOf("${state.project.name} Copy") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Save Project As", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New Project Name") }, singleLine = true)
                },
                confirmButton = { TextButton(onClick = { onSaveAs(name) }) { Text("Save Copy", color = c.playhead) } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.RENAME_PROJECT -> {
            var name by remember { mutableStateOf(state.project.name) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Rename Project", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true)
                },
                confirmButton = { TextButton(onClick = { onRenameProject(name) }) { Text("Rename", color = c.playhead) } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.PROJECT_MANAGER -> {
            val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Project Manager & Recent", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(state.recentProjects, key = { it.id }) { p ->
                            val isCurrent = p.id == state.project.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isCurrent) c.playheadDim else c.panel)
                                    .border(0.75.dp, if (isCurrent) c.playhead else c.border, RoundedCornerShape(2.dp))
                                    .clickable { onOpenProject(p.id) }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${p.aspectRatio} • ${p.width}×${p.height} @ ${p.fps}fps • ${p.clipCount} clips • ${fmt.format(Date(p.updatedAtMs))}",
                                        color = c.textMuted,
                                        style = MonoTextStyles.micro,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (p.hasRecoverySnapshot) {
                                        StudioTextBadge("REC", c.audio, modifier = Modifier.padding(end = 6.dp))
                                    }
                                    StudioIconButton(Icons.Default.Delete, "Delete project", { onDeleteProject(p.id) }, tintOverride = c.danger)
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.playhead) } },
            )
        }

        ActiveDialog.PROJECT_SETTINGS -> {
            var name by remember { mutableStateOf(state.project.name) }
            var ratio by remember { mutableStateOf(state.project.settings.aspectRatio) }
            var width by remember { mutableStateOf(state.project.settings.width.toString()) }
            var height by remember { mutableStateOf(state.project.settings.height.toString()) }
            var fps by remember { mutableIntStateOf(state.project.settings.fps) }
            var sampleRate by remember { mutableIntStateOf(state.project.settings.sampleRate) }

            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Project Settings", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name") }, singleLine = true)
                        Text("Canvas Ratio Preset", color = c.textSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AspectRatioPreset.entries.forEach { preset ->
                                StudioActionChip(preset.label, ratio == preset, {
                                    ratio = preset
                                    width = preset.defaultW.toString()
                                    height = preset.defaultH.toString()
                                })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = width, onValueChange = { width = it.filter(Char::isDigit) }, label = { Text("Width") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = height, onValueChange = { height = it.filter(Char::isDigit) }, label = { Text("Height") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Text("Frame Rate", color = c.textSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FrameRatePreset.entries.forEach { fr ->
                                StudioActionChip(fr.label, fps == fr.fps, { fps = fr.fps })
                            }
                        }
                        Text("Audio Sample Rate", color = c.textSecondary, fontSize = 10.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(44100, 48000).forEach { sr ->
                                StudioActionChip("${sr / 1000} kHz", sampleRate == sr, { sampleRate = sr }, accentColor = c.audio)
                            }
                        }
                        Text(
                            text = "Folder: ${state.project.folderPath.takeLast(44)}",
                            color = c.textMuted,
                            style = MonoTextStyles.micro,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onUpdateSettings(name, ratio, width.toIntOrNull() ?: ratio.defaultW, height.toIntOrNull() ?: ratio.defaultH, fps, sampleRate)
                    }) { Text("Apply", color = c.playhead) }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.WORKSPACE_LAYOUTS -> {
            var newLayoutName by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Workspace Layouts", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(state.savedLayouts, key = { it.id }) { layout ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(c.panel)
                                        .border(0.5.dp, if (state.workspacePrefs.activeLayoutName == layout.name) c.playhead else c.border, RoundedCornerShape(2.dp))
                                        .clickable { onApplyLayout(layout) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(layout.name, color = c.textPrimary, fontSize = 12.sp)
                                    if (!layout.isBuiltIn) {
                                        StudioIconButton(Icons.Default.Delete, "Delete layout", { onDeleteCustomLayout(layout.id) }, tintOverride = c.danger)
                                    } else {
                                        StudioTextBadge("PRESET", c.playhead)
                                    }
                                }
                            }
                        }
                        OutlinedTextField(
                            value = newLayoutName,
                            onValueChange = { newLayoutName = it },
                            label = { Text("Save Current Layout As...") },
                            singleLine = true,
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        if (newLayoutName.isNotBlank()) {
                            onSaveCustomLayout(newLayoutName)
                            newLayoutName = ""
                        } else {
                            onDismiss()
                        }
                    }) { Text(if (newLayoutName.isNotBlank()) "Save Layout" else "Close", color = c.playhead) }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) } },
            )
        }

        ActiveDialog.ADD_LAYER -> {
            var name by remember { mutableStateOf("Title Overlay") }
            var textBody by remember { mutableStateOf("NEXORA STUDIO") }
            var kind by remember { mutableStateOf(LayerKind.TEXT_OVERLAY) }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Add Composition Layer", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(LayerKind.TEXT_OVERLAY, LayerKind.SOLID_COLOR, LayerKind.ADJUSTMENT, LayerKind.GROUP).forEach { k ->
                                StudioActionChip(k.label, kind == k, { kind = k }, accentColor = c.compositing)
                            }
                        }
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Layer Name") }, singleLine = true)
                        if (kind == LayerKind.TEXT_OVERLAY) {
                            OutlinedTextField(value = textBody, onValueChange = { textBody = it }, label = { Text("Display Text") }, singleLine = true)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        onAddLayer(
                            kind,
                            name,
                            if (kind == LayerKind.TEXT_OVERLAY) textBody else null,
                            if (kind == LayerKind.SOLID_COLOR) 0xFF1E293BL else null,
                        )
                    }) { Text("Add Layer", color = c.compositing) }
                },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.ADD_TRACK -> {
            var type by remember { mutableStateOf(TrackType.VIDEO) }
            var name by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Add Timeline Track", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TrackType.entries.forEach { t ->
                                StudioActionChip(t.label, type == t, { type = t })
                            }
                        }
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Track Name (optional)") }, singleLine = true)
                    }
                },
                confirmButton = { TextButton(onClick = { onAddTrack(type, name.ifBlank { null }) }) { Text("Add Track", color = c.playhead) } },
                dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = c.textSecondary) } },
            )
        }

        ActiveDialog.ADD_EFFECT -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("VFX Effects Library", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(EffectType.entries) { fx ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(c.panel)
                                    .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                                    .clickable { onAddEffect(fx) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(fx.label, color = c.textPrimary, fontSize = 12.sp)
                                StudioTextBadge(fx.category.uppercase(), c.compositing)
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.textSecondary) } },
            )
        }

        ActiveDialog.RENDER_EXPORT -> {
            val preflight = state.renderPreflight
            val prog = state.renderProgress
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Render & Export", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Canvas: ${state.project.settings.width}×${state.project.settings.height} (${state.project.settings.aspectRatio.label}) @ ${state.project.settings.fps}fps",
                            color = c.textPrimary,
                            style = MonoTextStyles.readout,
                        )
                        if (preflight != null) {
                            Text(
                                "Clips: ${preflight.totalClips} (${preflight.videoClips} Video, ${preflight.overlayClips} Overlay/3D, ${preflight.audioClips} Audio)",
                                color = c.textSecondary,
                                fontSize = 11.sp,
                            )
                            preflight.notes.forEach { note ->
                                Text("• $note", color = c.textMuted, fontSize = 10.sp)
                            }
                            if (preflight.missingOrCorruptAssets.isNotEmpty()) {
                                Text(
                                    "Warnings: ${preflight.missingOrCorruptAssets.joinToString(", ")}",
                                    color = c.warning,
                                    fontSize = 10.sp,
                                )
                            }
                        }
                        if (prog.active) {
                            Text(prog.statusText, color = c.playhead, fontSize = 10.sp)
                            LinearProgressIndicator(progress = { prog.fraction }, modifier = Modifier.fillMaxWidth(), color = c.playhead)
                        }
                        prog.outputPath?.let { path ->
                            Text("Saved PNG Frame:\n$path", color = c.live, style = MonoTextStyles.micro)
                        }
                        prog.error?.let { err ->
                            Text("Error: $err", color = c.danger, fontSize = 10.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            StudioToolButton(
                                icon = Icons.Default.PlayArrow,
                                contentDescription = "Render composited frame PNG",
                                label = "PNG Frame",
                                active = true,
                                enabled = !prog.active,
                                onClick = { onRenderFramePng(false, false) },
                                modifier = Modifier.weight(1f),
                                visualHeight = 30.dp,
                            )
                            StudioToolButton(
                                icon = Icons.Default.PlayArrow,
                                contentDescription = "Render RGBA PNG with alpha",
                                label = "RGBA Alpha",
                                active = true,
                                enabled = !prog.active,
                                accentColor = StudioTheme.colors.model3D,
                                onClick = { onRenderFramePng(true, false) },
                                modifier = Modifier.weight(1f),
                                visualHeight = 30.dp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            StudioToolButton(
                                icon = Icons.Default.PlayArrow,
                                contentDescription = "Render node graph output",
                                label = "Node Output",
                                enabled = !prog.active,
                                accentColor = StudioTheme.colors.compositing,
                                onClick = { onRenderFramePng(false, true) },
                                modifier = Modifier.weight(1f),
                                visualHeight = 30.dp,
                            )
                            StudioToolButton(
                                icon = Icons.Default.Save,
                                contentDescription = "Export project package",
                                label = "Export .nxvfx",
                                enabled = !prog.active,
                                onClick = onExportPackage,
                                modifier = Modifier.weight(1f),
                                visualHeight = 30.dp,
                            )
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.playhead) } },
            )
        }

        ActiveDialog.ASSET_INFO -> {
            val asset = state.dialogAssetId?.let { id -> state.project.assets.firstOrNull { it.id == id } }
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text(asset?.name ?: "Asset Metadata", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                text = {
                    if (asset != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            MetaRow("Type", "${asset.mediaType.label} (.${asset.extension})")
                            MetaRow("MIME", asset.mimeType)
                            MetaRow("File Size", TimecodeUtil.formatFileSize(asset.fileSizeBytes))
                            if (asset.durationMs > 0L) MetaRow("Duration", TimecodeUtil.formatSmpte(asset.durationMs, state.project.settings.fps))
                            if (asset.width > 0) MetaRow("Dimensions", "${asset.width} × ${asset.height}")
                            if (asset.frameRate > 0f) MetaRow("Frame Rate", "${asset.frameRate} fps")
                            if (asset.sampleRateHz > 0) MetaRow("Audio", "${asset.sampleRateHz} Hz • ${asset.channels} ch")
                            if (asset.vertexCount > 0) MetaRow("3D Mesh", "${asset.vertexCount} verts • ${asset.faceCount} faces")
                            if (asset.isCorrupt) MetaRow("Error", asset.errorMessage ?: "Corrupt file")
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.playhead) } },
            )
        }

        ActiveDialog.DIAGNOSTICS -> {
            val logs by NexoraLogger.entries.collectAsState()
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Engine Diagnostics & Console", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "RAM: ${state.memoryTelemetry.usedHeapMb}/${state.memoryTelemetry.maxHeapMb} MB  •  Thumb Cache: ${state.memoryTelemetry.thumbnailCacheKb} KB",
                            color = c.playhead,
                            style = MonoTextStyles.micro,
                        )
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .background(c.void, RoundedCornerShape(2.dp))
                                .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                                .padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(logs.asReversed()) { entry ->
                                val lvlColor = when (entry.level.tag) {
                                    "ERR" -> c.danger
                                    "WRN" -> c.warning
                                    "INF" -> c.live
                                    else -> c.textMuted
                                }
                                Text(
                                    text = "${entry.formattedTime} [${entry.level.tag}/${entry.subsystem}] ${entry.message}",
                                    color = lvlColor,
                                    style = MonoTextStyles.micro,
                                )
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = c.playhead) } },
                dismissButton = { TextButton(onClick = onClearLogs) { Text("Clear Log", color = c.textSecondary) } },
            )
        }

        ActiveDialog.SHORTCUTS_HELP -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = c.elevated,
                title = { Text("Nexora VFX Studio Reference", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MetaRow("Media Import", "SAF multi-file picker (MP4, MOV, JPG, PNG, WebP, MP3, WAV, AAC, OBJ/GLB/STL)")
                        MetaRow("Playback", "Android Media3 ExoPlayer + timeline playhead sync")
                        MetaRow("Audio Mixer", "Per-track/clip volume, Mute, Solo, Fade In/Out, waveforms")
                        MetaRow("Timeline", "Split, Razor, Trim Handles, Move, Ripple Del, Undo/Redo, Snap")
                        MetaRow("Canvas Ratios", "16:9, 9:16, 1:1, 4:3 independent of device orientation")
                        MetaRow("Rendering", "Composited still-frame PNG export & .nxvfx project package")
                        MetaRow("Persistence", "Local Room DB + JSON folders + DataStore layouts + autosave")
                    }
                },
                confirmButton = { TextButton(onClick = onDismiss) { Text("OK", color = c.playhead) } },
            )
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    val c = StudioTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, color = c.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(86.dp))
        Text(value, color = c.textPrimary, fontSize = 10.sp, modifier = Modifier.weight(1f))
    }
}
