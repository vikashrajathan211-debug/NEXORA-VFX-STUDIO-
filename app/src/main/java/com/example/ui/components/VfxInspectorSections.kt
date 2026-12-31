package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.AlphaMode
import com.example.core.BlendModeType
import com.example.core.ChromaKeySettings
import com.example.core.ClipModel
import com.example.core.MaskModel
import com.example.core.MaskShapeType
import com.example.core.NodeModel
import com.example.core.SegmentationMode
import com.example.core.SegmentationProgressState
import com.example.core.SegmentationSettings
import com.example.core.TimecodeUtil
import com.example.core.TrackDirection
import com.example.core.TrackingProgressState
import com.example.core.TrackingSettings
import com.example.core.ViewerMode
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.util.Locale

enum class VfxSubSection(val label: String) {
    KEY("Key"),
    MASK("Mask/Roto"),
    AI("AI Seg"),
    TRACK("Track"),
    NODE("Node"),
}

@Composable
fun VfxInspectorTabContent(
    clip: ClipModel?,
    selectedNode: NodeModel?,
    selectedMaskId: String?,
    currentTimeMs: Long,
    eyedropperActive: Boolean,
    viewerMode: ViewerMode,
    segmentationProgress: SegmentationProgressState,
    trackingProgress: TrackingProgressState,
    onSetAlphaMode: (String, AlphaMode) -> Unit,
    onSetBlendStrength: (String, Float) -> Unit,
    onUpdateChromaKey: (String, (ChromaKeySettings) -> ChromaKeySettings) -> Unit,
    onToggleEyedropper: () -> Unit,
    onAddMask: (String, MaskShapeType) -> Unit,
    onSelectMask: (String) -> Unit,
    onDeleteMask: (String, String) -> Unit,
    onUpdateMask: (String, String, (MaskModel) -> MaskModel) -> Unit,
    onSaveMaskKeyframe: (String, String) -> Unit,
    onDeleteMaskKeyframe: (String, String, String) -> Unit,
    onJumpToTime: (Long) -> Unit,
    onUpdateSegmentation: (String, (SegmentationSettings) -> SegmentationSettings) -> Unit,
    onRunSegmentation: (String) -> Unit,
    onCancelSegmentation: () -> Unit,
    onUpdateTracking: (String, (TrackingSettings) -> TrackingSettings) -> Unit,
    onRunTracking: (String, TrackDirection) -> Unit,
    onCancelTracking: () -> Unit,
    onApplyTrackingToMask: (String) -> Unit,
    onClearTracking: (String) -> Unit,
    onUpdateNodeParam: (String, String, Float) -> Unit,
    onUpdateNodeStringParam: (String, String, String) -> Unit,
) {
    val c = StudioTheme.colors
    var sub by remember(selectedNode != null && viewerMode == ViewerMode.NODE_GRAPH) {
        mutableStateOf(if (selectedNode != null && viewerMode == ViewerMode.NODE_GRAPH) VfxSubSection.NODE else VfxSubSection.KEY)
    }

    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // Sub-section chips
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            VfxSubSection.entries.forEach { s ->
                StudioActionChip(
                    text = s.label,
                    selected = sub == s,
                    onClick = { sub = s },
                    accentColor = when (s) {
                        VfxSubSection.KEY -> c.live
                        VfxSubSection.MASK -> c.overlay
                        VfxSubSection.AI -> c.model3D
                        VfxSubSection.TRACK -> c.audio
                        VfxSubSection.NODE -> c.compositing
                    },
                    testTag = "vfx_sub_${s.name.lowercase()}",
                )
            }
        }

        if (sub == VfxSubSection.NODE) {
            NodePropertiesInspector(selectedNode, onUpdateNodeParam, onUpdateNodeStringParam)
            return@Column
        }

        if (clip == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Select a video/image clip on the timeline to edit Alpha, Masks, Chroma Key, AI Segmentation & Tracking.", color = c.textMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
            }
            return@Column
        }

        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            when (sub) {
                VfxSubSection.KEY -> {
                    // Step 13 & 14: Alpha Mode & Blend Strength
                    VfxCard("ALPHA & BLEND", c.playhead) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            AlphaMode.entries.forEach { am ->
                                StudioActionChip(am.label, clip.alphaMode == am, { onSetAlphaMode(clip.id, am) })
                            }
                        }
                        VfxMiniSlider("Blend Strength", clip.blendStrength, 0f..1f, "${(clip.blendStrength * 100).toInt()}%", c.playhead) {
                            onSetBlendStrength(clip.id, it)
                        }
                    }

                    // Step 16 & 17: Chroma Key & Advanced Green Screen Removal
                    val ck = clip.chromaKey
                    VfxCard("CHROMA KEY & ADV GREEN SCREEN", c.live) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                            StudioActionChip(if (ck.enabled) "ON" else "OFF", ck.enabled, { onUpdateChromaKey(clip.id) { it.copy(enabled = !it.enabled) } }, accentColor = c.live)
                            StudioActionChip("Green", ck.keyColorHex == ChromaKeySettings.CHROMA_GREEN, { onUpdateChromaKey(clip.id) { it.copy(keyColorHex = ChromaKeySettings.CHROMA_GREEN, enabled = true) } }, accentColor = Color(0xFF22C55E))
                            StudioActionChip("Blue", ck.keyColorHex == ChromaKeySettings.CHROMA_BLUE, { onUpdateChromaKey(clip.id) { it.copy(keyColorHex = ChromaKeySettings.CHROMA_BLUE, enabled = true) } }, accentColor = Color(0xFF3B82F6))
                            StudioToolButton(
                                icon = Icons.Default.Colorize,
                                contentDescription = "Pick key color",
                                active = eyedropperActive,
                                accentColor = c.audio,
                                onClick = onToggleEyedropper,
                                visualHeight = 20.dp,
                            )
                            Box(Modifier.size(16.dp).clip(CircleShape).background(Color(ck.keyColorHex)).border(1.dp, Color.White, CircleShape))
                        }
                        StudioActionChip(if (ck.mattePreview) "Matte Preview: ON" else "Matte Preview: OFF", ck.mattePreview, { onUpdateChromaKey(clip.id) { it.copy(mattePreview = !it.mattePreview) } }, modifier = Modifier.fillMaxWidth())
                        VfxMiniSlider("Similarity", ck.similarity, 0.02f..0.90f, String.format(Locale.US, "%.2f", ck.similarity), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(similarity = v) } }
                        VfxMiniSlider("Smoothness", ck.smoothness, 0.01f..0.55f, String.format(Locale.US, "%.2f", ck.smoothness), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(smoothness = v) } }
                        VfxMiniSlider("Spill Suppress", ck.spillSuppression, 0f..1f, "${(ck.spillSuppression * 100).toInt()}%", c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(spillSuppression = v) } }
                        VfxMiniSlider("Despill Balance", ck.despillBalance, 0f..1f, String.format(Locale.US, "%.2f", ck.despillBalance), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(despillBalance = v) } }
                        VfxMiniSlider("Edge Cleanup", ck.edgeCleanup, 0f..1f, "${(ck.edgeCleanup * 100).toInt()}%", c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(edgeCleanup = v) } }
                        VfxMiniSlider("Hair Detail", ck.hairDetailPreserve, 0f..1f, "${(ck.hairDetailPreserve * 100).toInt()}%", c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(hairDetailPreserve = v) } }
                        VfxMiniSlider("Shadow Preserve", ck.shadowPreserve, 0f..1f, "${(ck.shadowPreserve * 100).toInt()}%", c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(shadowPreserve = v) } }
                        VfxMiniSlider("Black Clip", ck.blackClip, 0f..0.45f, String.format(Locale.US, "%.2f", ck.blackClip), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(blackClip = v) } }
                        VfxMiniSlider("White Clip", ck.whiteClip, 0.55f..1f, String.format(Locale.US, "%.2f", ck.whiteClip), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(whiteClip = v) } }
                        VfxMiniSlider("FG Gain", ck.foregroundGain, 0.5f..1.5f, String.format(Locale.US, "%.2fx", ck.foregroundGain), c.live) { v -> onUpdateChromaKey(clip.id) { it.copy(foregroundGain = v) } }
                    }
                }

                VfxSubSection.MASK -> {
                    VfxCard("MASKS & ROTOSCOPING", c.overlay) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            MaskShapeType.entries.forEach { shape ->
                                StudioActionChip("+ ${shape.label}", false, { onAddMask(clip.id, shape) }, accentColor = c.overlay)
                            }
                        }
                        if (clip.masks.isEmpty()) {
                            Text("Add a Rect, Ellipse, Polygon, Bezier or Freehand mask.", color = c.textMuted, fontSize = 9.sp)
                        } else {
                            clip.masks.forEach { m ->
                                val isSel = m.id == selectedMaskId || (selectedMaskId == null && m == clip.masks.first())
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (isSel) c.overlayDim else c.base)
                                        .border(0.5.dp, if (isSel) c.overlay else c.border, RoundedCornerShape(2.dp))
                                        .clickable { onSelectMask(m.id) }
                                        .padding(horizontal = 5.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("${m.name} (${m.shapeType.label} • ${m.points.size}pt)", color = c.textPrimary, fontSize = 10.sp)
                                    Row {
                                        StudioIconButton(if (m.enabled) Icons.Default.Visibility else Icons.Default.VisibilityOff, "Toggle mask", { onUpdateMask(clip.id, m.id) { it.copy(enabled = !it.enabled) } })
                                        StudioIconButton(Icons.Default.Delete, "Delete mask", { onDeleteMask(clip.id, m.id) }, tintOverride = c.danger)
                                    }
                                }
                            }
                            val activeMask = clip.masks.firstOrNull { it.id == selectedMaskId } ?: clip.masks.first()
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StudioActionChip(if (activeMask.inverted) "Inverted" else "Normal", activeMask.inverted, { onUpdateMask(clip.id, activeMask.id) { it.copy(inverted = !it.inverted) } }, accentColor = c.overlay)
                                StudioActionChip("◆ Set Keyframe", true, { onSaveMaskKeyframe(clip.id, activeMask.id) }, accentColor = c.audio)
                            }
                            VfxMiniSlider("Feather", activeMask.featherPx, 0f..36f, "${activeMask.featherPx.toInt()}px", c.overlay) { v -> onUpdateMask(clip.id, activeMask.id) { it.copy(featherPx = v) } }
                            VfxMiniSlider("Expansion", activeMask.expansionPx, -24f..48f, "${activeMask.expansionPx.toInt()}px", c.overlay) { v -> onUpdateMask(clip.id, activeMask.id) { it.copy(expansionPx = v) } }
                            VfxMiniSlider("Opacity", activeMask.opacity, 0f..1f, "${(activeMask.opacity * 100).toInt()}%", c.overlay) { v -> onUpdateMask(clip.id, activeMask.id) { it.copy(opacity = v) } }

                            if (activeMask.keyframes.isNotEmpty()) {
                                Text("Keyframes (${activeMask.keyframes.size}):", color = c.textSecondary, fontSize = 9.sp)
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    activeMask.keyframes.sortedBy { it.timeMs }.forEach { kf ->
                                        StudioActionChip(
                                            text = "◆ ${TimecodeUtil.formatShort(kf.timeMs)}",
                                            selected = kotlin.math.abs(kf.timeMs - currentTimeMs) < 120L,
                                            onClick = { onJumpToTime(kf.timeMs) },
                                            accentColor = c.audio,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                VfxSubSection.AI -> {
                    val seg = clip.segmentation
                    VfxCard("AI OBJECT SEGMENTATION", c.model3D) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            SegmentationMode.entries.forEach { sm ->
                                StudioActionChip(sm.label, seg.mode == sm, { onUpdateSegmentation(clip.id) { it.copy(mode = sm) } }, accentColor = c.model3D)
                            }
                        }
                        if (seg.mode == SegmentationMode.OBJECT_SERVICE_UNCONFIGURED) {
                            Text("Multi-class object segmentation requires an external model/service. Switch to Person (ML Kit) for real offline on-device segmentation.", color = c.warning, fontSize = 9.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudioToolButton(
                                icon = Icons.Default.AutoAwesome,
                                contentDescription = "Run AI segmentation",
                                label = "Segment Frame",
                                active = true,
                                enabled = !segmentationProgress.active,
                                accentColor = c.model3D,
                                onClick = { onRunSegmentation(clip.id) },
                                modifier = Modifier.weight(1f),
                                testTag = "ai_segment_run_btn",
                            )
                            if (segmentationProgress.active) {
                                StudioActionChip("Cancel", true, onCancelSegmentation, accentColor = c.danger)
                            }
                        }
                        if (segmentationProgress.active) {
                            LinearProgressIndicator(progress = { segmentationProgress.fraction }, modifier = Modifier.fillMaxWidth(), color = c.model3D)
                            Text(segmentationProgress.statusText, color = c.model3D, fontSize = 9.sp)
                        }
                        segmentationProgress.error?.let { err ->
                            Text(err, color = c.danger, fontSize = 9.sp)
                        }
                        if (seg.cachedMaskPath != null) {
                            StudioActionChip(if (seg.enabled) "Matte Active" else "Matte Disabled", seg.enabled, { onUpdateSegmentation(clip.id) { it.copy(enabled = !it.enabled) } }, accentColor = c.live)
                        }
                        StudioActionChip(if (seg.invertMask) "Mask Inverted" else "Keep Subject", seg.invertMask, { onUpdateSegmentation(clip.id) { it.copy(invertMask = !it.invertMask) } }, accentColor = c.model3D)
                        VfxMiniSlider("Threshold", seg.threshold, 0.1f..0.9f, String.format(Locale.US, "%.2f", seg.threshold), c.model3D) { v -> onUpdateSegmentation(clip.id) { it.copy(threshold = v) } }
                        VfxMiniSlider("Edge Feather", seg.featherPx, 0f..10f, "${seg.featherPx.toInt()}px", c.model3D) { v -> onUpdateSegmentation(clip.id) { it.copy(featherPx = v) } }
                        VfxMiniSlider("Temporal Smooth", seg.temporalSmoothing, 0f..0.85f, "${(seg.temporalSmoothing * 100).toInt()}%", c.model3D) { v -> onUpdateSegmentation(clip.id) { it.copy(temporalSmoothing = v) } }
                    }
                }

                VfxSubSection.TRACK -> {
                    val tr = clip.tracking
                    VfxCard("MOTION MASK TRACKING", c.audio) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            StudioActionChip("Pos", tr.trackPosition, { onUpdateTracking(clip.id) { it.copy(trackPosition = !it.trackPosition) } }, accentColor = c.audio)
                            StudioActionChip("Scale", tr.trackScale, { onUpdateTracking(clip.id) { it.copy(trackScale = !it.trackScale) } }, accentColor = c.audio)
                            StudioActionChip("Rot", tr.trackRotation, { onUpdateTracking(clip.id) { it.copy(trackRotation = !it.trackRotation) } }, accentColor = c.audio)
                        }
                        Text("Anchor: (${String.format(Locale.US, "%.2f", tr.anchorX)}, ${String.format(Locale.US, "%.2f", tr.anchorY)})", color = c.textMuted, style = MonoTextStyles.micro)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            StudioToolButton(
                                icon = Icons.Default.FastRewind,
                                contentDescription = "Track backward",
                                label = "Back",
                                enabled = !trackingProgress.active,
                                accentColor = c.audio,
                                onClick = { onRunTracking(clip.id, TrackDirection.BACKWARD) },
                                modifier = Modifier.weight(1f),
                            )
                            StudioToolButton(
                                icon = Icons.Default.FastForward,
                                contentDescription = "Track forward",
                                label = "Forward",
                                active = true,
                                enabled = !trackingProgress.active,
                                accentColor = c.audio,
                                onClick = { onRunTracking(clip.id, TrackDirection.FORWARD) },
                                modifier = Modifier.weight(1f),
                                testTag = "track_forward_btn",
                            )
                        }
                        if (trackingProgress.active) {
                            LinearProgressIndicator(progress = { trackingProgress.fraction }, modifier = Modifier.fillMaxWidth(), color = c.audio)
                            Text("Frame ${trackingProgress.currentFrame}/${trackingProgress.totalFrames} • Conf ${(trackingProgress.lastConfidence * 100).toInt()}%", color = c.audio, style = MonoTextStyles.micro)
                            StudioActionChip("Cancel Tracking", true, onCancelTracking, accentColor = c.danger)
                        }
                        trackingProgress.error?.let { Text(it, color = c.danger, fontSize = 9.sp) }
                        if (tr.keyframes.isNotEmpty()) {
                            val avgConf = tr.keyframes.map { it.confidence }.average().toFloat()
                            Text("Tracked: ${tr.keyframes.size} keys • Avg Conf ${(avgConf * 100).toInt()}%", color = c.live, style = MonoTextStyles.micro)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                StudioActionChip("Apply to Mask", true, { onApplyTrackingToMask(clip.id) }, accentColor = c.live, modifier = Modifier.weight(1f))
                                StudioToolButton(Icons.Default.Refresh, "Reset tracking", { onClearTracking(clip.id) }, accentColor = c.danger, visualHeight = 20.dp)
                            }
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun NodePropertiesInspector(
    node: NodeModel?,
    onUpdateParam: (String, String, Float) -> Unit,
    onUpdateStringParam: (String, String, String) -> Unit,
) {
    val c = StudioTheme.colors
    if (node == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Switch Monitor to 'Nodes' and tap a node to edit its parameters.", color = c.textMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        VfxCard("NODE: ${node.title.uppercase()}", Color(node.type.colorHex)) {
            Text("Type: ${node.type.label} (${node.type.category})", color = c.textSecondary, fontSize = 10.sp)
            if (node.type == com.example.core.NodeType.BLEND) {
                val curr = node.stringParams["mode"] ?: BlendModeType.NORMAL.name
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    BlendModeType.entries.forEach { bm ->
                        StudioActionChip(bm.label, curr == bm.name, { onUpdateStringParam(node.id, "mode", bm.name) }, accentColor = c.audio)
                    }
                }
            }
            node.params.forEach { (key, value) ->
                val range = when (key) {
                    "radius" -> 0f..18f
                    "scale" -> 0.1f..3f
                    "rotation" -> -180f..180f
                    "brightness", "exposure", "posX", "posY" -> -1f..1f
                    "contrast", "saturation" -> 0f..2.5f
                    else -> 0f..1f
                }
                VfxMiniSlider(key.replaceFirstChar(Char::uppercase), value, range, String.format(Locale.US, "%.2f", value), Color(node.type.colorHex)) { newVal ->
                    onUpdateParam(node.id, key, newVal)
                }
            }
        }
    }
}

@Composable
private fun VfxCard(title: String, accent: Color, content: @Composable () -> Unit) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.elevated, RoundedCornerShape(2.dp))
            .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(2.dp).height(9.dp).background(accent))
            Spacer(Modifier.width(5.dp))
            Text(title, color = c.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        }
        content()
    }
}

@Composable
private fun VfxMiniSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    display: String,
    accent: Color,
    onChange: (Float) -> Unit,
) {
    val c = StudioTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = c.textSecondary, fontSize = 9.sp)
            Text(display, color = c.textPrimary, style = MonoTextStyles.micro)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = c.void),
            modifier = Modifier.fillMaxWidth().height(18.dp),
        )
    }
}
