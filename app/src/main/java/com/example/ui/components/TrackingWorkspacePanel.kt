package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CameraTrackSettings
import com.example.core.ObjectTrackModel
import com.example.core.PlanarTrackModel
import com.example.core.TrackDirection
import com.example.core.TrackingSubTab
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.util.Locale

@Composable
fun TrackingWorkspacePanel(
    state: StudioUiState,
    onSubTabChange: (TrackingSubTab) -> Unit,
    onCollapse: () -> Unit,
    onDetectFeatures: () -> Unit,
    onAddPointTrack: () -> Unit,
    onSelectPointTrack: (String) -> Unit,
    onDeletePointTrack: (String) -> Unit,
    onRunPointTracking: (TrackDirection) -> Unit,
    onApplyPointToMask: (String) -> Unit,
    onExportPointsCsv: () -> Unit,
    onAddPlanarTrack: () -> Unit,
    onSelectPlanarTrack: (String) -> Unit,
    onDeletePlanarTrack: (String) -> Unit,
    onUpdatePlanarTrack: (String, (PlanarTrackModel) -> PlanarTrackModel) -> Unit,
    onRunPlanarTracking: (String, TrackDirection) -> Unit,
    onExportPlanarJson: (String) -> Unit,
    onUpdateCameraSettings: ((CameraTrackSettings) -> CameraTrackSettings) -> Unit,
    onRunCameraSolve: () -> Unit,
    onExportCameraJson: () -> Unit,
    onAddObjectTrack: () -> Unit,
    onSelectObjectTrack: (String) -> Unit,
    onDeleteObjectTrack: (String) -> Unit,
    onUpdateObjectTrack: (String, (ObjectTrackModel) -> ObjectTrackModel) -> Unit,
    onRunObjectTracking: (String, TrackDirection) -> Unit,
    onApplyObjectToMask: (String) -> Unit,
    onCancelAdvancedTracking: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val project = state.project
    val prog = state.advancedTrackProgress

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(title = "Tracking Studio", accentColor = c.live) {
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Collapse panel",
                onClick = onCollapse,
            )
        }

        // Sub-tab bar: Point | Planar | Cam 3D | Object
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .background(c.base)
                .border(0.5.dp, c.border)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            TrackingSubTab.entries.forEach { tab ->
                StudioActionChip(
                    text = tab.label,
                    selected = state.trackingSubTab == tab,
                    onClick = { onSubTabChange(tab) },
                    accentColor = c.live,
                    modifier = Modifier.weight(1f),
                    testTag = "track_tab_${tab.name.lowercase()}",
                )
            }
        }

        if (prog.active) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.elevated)
                    .border(0.5.dp, c.live.copy(alpha = 0.5f))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("${prog.taskLabel}: ${prog.statusText}", color = c.live, style = MonoTextStyles.micro, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    StudioActionChip(text = "Cancel", selected = false, onClick = onCancelAdvancedTracking, accentColor = c.danger)
                }
                LinearProgressIndicator(
                    progress = { prog.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = c.live,
                    trackColor = c.control,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state.trackingSubTab) {
                TrackingSubTab.POINT -> {
                    Text("POINT & MULTI-POINT (STEP 21)", color = c.textMuted, style = MonoTextStyles.micro)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StudioActionChip(text = "Detect Corners", selected = state.detectedFeatures.isNotEmpty(), onClick = onDetectFeatures, accentColor = c.live, modifier = Modifier.weight(1f))
                        StudioActionChip(text = "+ Point", selected = false, onClick = onAddPointTrack, accentColor = c.playhead)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        StudioActionChip(text = "Track Bwd", selected = false, onClick = { onRunPointTracking(TrackDirection.BACKWARD) }, modifier = Modifier.weight(1f))
                        StudioActionChip(text = "Track Fwd", selected = true, onClick = { onRunPointTracking(TrackDirection.FORWARD) }, accentColor = c.live, modifier = Modifier.weight(1f))
                    }
                    if (state.detectedFeatures.isNotEmpty()) {
                        Text("Detected ${state.detectedFeatures.size} Shi-Tomasi corners on current frame.", color = c.live, style = MonoTextStyles.micro)
                    }
                    project.pointTracks.forEach { pt ->
                        val isSel = pt.id == state.selectedPointTrackId
                        val avgConf = if (pt.samples.isNotEmpty()) pt.samples.map { it.confidence }.average().toFloat() else 1f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isSel) c.playheadDim else c.control)
                                .border(0.75.dp, if (isSel) Color(pt.colorHex) else c.border, RoundedCornerShape(2.dp))
                                .clickable { onSelectPointTrack(pt.id) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(pt.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${pt.samples.size} pts • conf ${(avgConf * 100).toInt()}%",
                                    color = if (avgConf < 0.45f) c.danger else c.textMuted,
                                    style = MonoTextStyles.micro,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                StudioActionChip(text = "→Mask", selected = false, onClick = { onApplyPointToMask(pt.id) })
                                StudioIconButton(Icons.Default.Delete, "Delete point", onClick = { onDeletePointTrack(pt.id) }, tintOverride = c.textMuted)
                            }
                        }
                    }
                    if (project.pointTracks.isNotEmpty()) {
                        StudioActionChip(text = "Export Points CSV", selected = false, onClick = onExportPointsCsv, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text("Add a point or run corner detection. Drag markers directly on the preview canvas to correct.", color = c.textMuted, fontSize = 10.sp)
                    }
                }

                TrackingSubTab.PLANAR -> {
                    Text("PLANAR CORNER PIN (STEP 22)", color = c.textMuted, style = MonoTextStyles.micro)
                    StudioActionChip(text = "+ New Planar Surface", selected = false, onClick = onAddPlanarTrack, accentColor = c.audio, modifier = Modifier.fillMaxWidth())
                    val activePlane = project.planarTracks.firstOrNull { it.id == state.selectedPlanarTrackId } ?: project.planarTracks.firstOrNull()
                    project.planarTracks.forEach { pl ->
                        val isSel = pl.id == activePlane?.id
                        val lostCount = pl.keyframes.count { it.lostTrack }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isSel) c.playheadDim else c.control)
                                .border(0.75.dp, if (isSel) c.audio else c.border, RoundedCornerShape(2.dp))
                                .clickable { onSelectPlanarTrack(pl.id) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(pl.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text("${pl.keyframes.size} keys • $lostCount lost", color = if (lostCount > 0) c.audio else c.textMuted, style = MonoTextStyles.micro)
                            }
                            StudioIconButton(Icons.Default.Delete, "Delete planar track", onClick = { onDeletePlanarTrack(pl.id) }, tintOverride = c.textMuted)
                        }
                    }
                    if (activePlane != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudioActionChip(text = "Track Bwd", selected = false, onClick = { onRunPlanarTracking(activePlane.id, TrackDirection.BACKWARD) }, modifier = Modifier.weight(1f))
                            StudioActionChip(text = "Track Fwd", selected = true, onClick = { onRunPlanarTracking(activePlane.id, TrackDirection.FORWARD) }, accentColor = c.audio, modifier = Modifier.weight(1f))
                        }
                        TrackSliderRow("Loss Thresh", activePlane.minConfidenceThreshold, 0.1f..0.85f) { v ->
                            onUpdatePlanarTrack(activePlane.id) { it.copy(minConfidenceThreshold = v) }
                        }
                        TrackSliderRow("Replace Opacity", activePlane.screenReplaceOpacity, 0f..1f) { v ->
                            onUpdatePlanarTrack(activePlane.id) { it.copy(screenReplaceOpacity = v) }
                        }
                        Text("Screen Replace Overlay Color", color = c.textMuted, style = MonoTextStyles.micro)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                "None" to null,
                                "Slate" to 0xFF1E293BL,
                                "Cyan" to 0xFF0284C7L,
                                "Green" to 0xFF15803DL,
                                "Amber" to 0xFFB45309L,
                            ).forEach { (label, hex) ->
                                StudioActionChip(
                                    text = label,
                                    selected = activePlane.screenReplaceColorHex == hex,
                                    onClick = { onUpdatePlanarTrack(activePlane.id) { it.copy(screenReplaceColorHex = hex) } },
                                )
                            }
                        }
                        StudioActionChip(text = "Export Corner Pin JSON", selected = false, onClick = { onExportPlanarJson(activePlane.id) }, modifier = Modifier.fillMaxWidth())
                        Text("Drag the 4 orange corners directly on the canvas to adjust perspective or recover lost tracks.", color = c.textMuted, fontSize = 10.sp)
                    }
                }

                TrackingSubTab.CAMERA -> {
                    Text("CAMERA & 3D SOLVE (STEPS 23–24)", color = c.textMuted, style = MonoTextStyles.micro)
                    val s = project.cameraTrackSettings
                    val solve = project.cameraSolve
                    TrackSliderRow("Max Features", s.maxFeatures.toFloat(), 8f..48f) { v ->
                        onUpdateCameraSettings { it.copy(maxFeatures = v.toInt()) }
                    }
                    TrackSliderRow("Focal (mm)", s.manualFocalMm, 14f..120f) { v ->
                        onUpdateCameraSettings { it.copy(manualFocalMm = v) }
                    }
                    TrackSliderRow("Smoothing", s.smoothingFactor, 0f..0.85f) { v ->
                        onUpdateCameraSettings { it.copy(smoothingFactor = v) }
                    }
                    StudioActionChip(
                        text = "Analyze & Solve 3D Camera",
                        selected = true,
                        onClick = onRunCameraSolve,
                        accentColor = c.playhead,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(c.void)
                            .border(0.75.dp, if (solve.solved) c.live.copy(0.6f) else c.border, RoundedCornerShape(3.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text("Status: ${solve.qualityLabel}", color = if (solve.solved) c.live else c.audio, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(String.format(Locale.US, "Focal: %.0fpx (%.1fmm eq)", solve.focalLengthPx, solve.focalLength35mmEq), color = c.textSecondary, style = MonoTextStyles.micro)
                        Text(String.format(Locale.US, "RMSE: %.2fpx • Parallax: %.3f", solve.rmseReprojectionPx, solve.baselineParallax), color = c.textSecondary, style = MonoTextStyles.micro)
                        Text("Cloud: ${solve.pointCloud.size} pts • Poses: ${solve.cameraPath.size}", color = c.textSecondary, style = MonoTextStyles.micro)
                        Text("Ground Plane: ${if (solve.groundPlane.valid) "OK (${solve.groundPlane.inlierCount} inliers)" else "Not found"}", color = if (solve.groundPlane.valid) c.live else c.textMuted, style = MonoTextStyles.micro)
                        if (solve.warnings.isNotEmpty()) {
                            Spacer(Modifier.height(2.dp))
                            solve.warnings.forEach { w ->
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Default.Warning, null, tint = c.audio, modifier = Modifier.size(12.dp))
                                    Text(w, color = c.audio, fontSize = 9.sp)
                                }
                            }
                        }
                    }
                    if (solve.cameraPath.isNotEmpty()) {
                        StudioActionChip(text = "Export Camera JSON", selected = false, onClick = onExportCameraJson, modifier = Modifier.fillMaxWidth())
                    }
                }

                TrackingSubTab.OBJECT -> {
                    Text("OBJECT TRACK & OCCLUSION (STEP 25)", color = c.textMuted, style = MonoTextStyles.micro)
                    StudioActionChip(text = "+ Add Object Box", selected = false, onClick = onAddObjectTrack, accentColor = c.compositing, modifier = Modifier.fillMaxWidth())
                    val activeObj = project.objectTracks.firstOrNull { it.id == state.selectedObjectTrackId } ?: project.objectTracks.firstOrNull()
                    project.objectTracks.forEach { obj ->
                        val isSel = obj.id == activeObj?.id
                        val occCount = obj.keyframes.count { it.occluded }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (isSel) c.playheadDim else c.control)
                                .border(0.75.dp, if (isSel) c.compositing else c.border, RoundedCornerShape(2.dp))
                                .clickable { onSelectObjectTrack(obj.id) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(obj.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                Text("${obj.keyframes.size} keys • $occCount occluded", color = if (occCount > 0) c.audio else c.textMuted, style = MonoTextStyles.micro)
                            }
                            StudioIconButton(Icons.Default.Delete, "Delete object track", onClick = { onDeleteObjectTrack(obj.id) }, tintOverride = c.textMuted)
                        }
                    }
                    if (activeObj != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudioActionChip(text = "Track Bwd", selected = false, onClick = { onRunObjectTracking(activeObj.id, TrackDirection.BACKWARD) }, modifier = Modifier.weight(1f))
                            StudioActionChip(text = "Track Fwd", selected = true, onClick = { onRunObjectTracking(activeObj.id, TrackDirection.FORWARD) }, accentColor = c.compositing, modifier = Modifier.weight(1f))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudioActionChip(
                                text = "Scale",
                                selected = activeObj.trackScale,
                                onClick = { onUpdateObjectTrack(activeObj.id) { it.copy(trackScale = !it.trackScale) } },
                                modifier = Modifier.weight(1f),
                            )
                            StudioActionChip(
                                text = "Rotate",
                                selected = activeObj.trackRotation,
                                onClick = { onUpdateObjectTrack(activeObj.id) { it.copy(trackRotation = !it.trackRotation) } },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        TrackSliderRow("Occlusion Thresh", activeObj.occlusionThreshold, 0.15f..0.85f) { v ->
                            onUpdateObjectTrack(activeObj.id) { it.copy(occlusionThreshold = v) }
                        }
                        StudioActionChip(text = "Apply Track to Clip Mask", selected = false, onClick = { onApplyObjectToMask(activeObj.id) }, modifier = Modifier.fillMaxWidth())
                        Text("Drag the purple bounding box on the preview canvas to reposition or manually override.", color = c.textMuted, fontSize = 10.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TrackSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val c = StudioTheme.colors
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = c.textSecondary, fontSize = 10.sp)
            Text(String.format(Locale.US, "%.2f", value), color = c.textPrimary, style = MonoTextStyles.micro)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(22.dp),
            colors = SliderDefaults.colors(
                thumbColor = c.playhead,
                activeTrackColor = c.playhead,
                inactiveTrackColor = c.control,
            ),
        )
    }
}
