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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.AudioMixSettings
import com.example.core.BlendModeType
import com.example.core.ClipModel
import com.example.core.EffectType
import com.example.core.InspectorTab
import com.example.core.LayerKind
import com.example.core.LayerModel
import com.example.core.MediaType
import com.example.core.TimecodeUtil
import com.example.core.TransformState
import com.example.ui.ActiveDialog
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import java.util.Locale

@Composable
fun InspectorPanel(
    state: StudioUiState,
    onTabChange: (InspectorTab) -> Unit,
    onUpdateTransform: (String, (TransformState) -> TransformState) -> Unit,
    onUpdateClipAudio: (String, (AudioMixSettings) -> AudioMixSettings) -> Unit,
    onUpdateClipDuration: (String, Long) -> Unit,
    onUpdateClipText: (String, String) -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleLayerVisible: (String) -> Unit,
    onToggleLayerLock: (String) -> Unit,
    onMoveLayerOrder: (String, Boolean) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onGroupLayer: () -> Unit,
    onOpenDialog: (ActiveDialog) -> Unit,
    onUpdateEffect: (String, String, Boolean?, Float?) -> Unit,
    onRemoveEffect: (String, String) -> Unit,
    onQuickAddEffect: (EffectType) -> Unit,
    onCollapse: () -> Unit,
    // Stages 11–20 VFX callbacks
    onSetAlphaMode: (String, com.example.core.AlphaMode) -> Unit,
    onSetBlendStrength: (String, Float) -> Unit,
    onUpdateChromaKey: (String, (com.example.core.ChromaKeySettings) -> com.example.core.ChromaKeySettings) -> Unit,
    onToggleEyedropper: () -> Unit,
    onAddMask: (String, com.example.core.MaskShapeType) -> Unit,
    onSelectMask: (String) -> Unit,
    onDeleteMask: (String, String) -> Unit,
    onUpdateMask: (String, String, (com.example.core.MaskModel) -> com.example.core.MaskModel) -> Unit,
    onSaveMaskKeyframe: (String, String) -> Unit,
    onDeleteMaskKeyframe: (String, String, String) -> Unit,
    onJumpToTime: (Long) -> Unit,
    onUpdateSegmentation: (String, (com.example.core.SegmentationSettings) -> com.example.core.SegmentationSettings) -> Unit,
    onRunSegmentation: (String) -> Unit,
    onCancelSegmentation: () -> Unit,
    onUpdateTracking: (String, (com.example.core.TrackingSettings) -> com.example.core.TrackingSettings) -> Unit,
    onRunTracking: (String, com.example.core.TrackDirection) -> Unit,
    onCancelTracking: () -> Unit,
    onApplyTrackingToMask: (String) -> Unit,
    onClearTracking: (String) -> Unit,
    onUpdateNodeParam: (String, String, Float) -> Unit,
    onUpdateNodeStringParam: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(c.panel)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(
            title = stringResource(R.string.panel_inspector),
            accentColor = c.compositing,
        ) {
            StudioIconButton(
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_toggle_inspector_panel),
                onClick = onCollapse,
            )
        }

        // Tab Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.base)
                .border(0.5.dp, c.border)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            InspectorTab.entries.forEach { tab ->
                val active = state.inspectorTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inspector_tab_${tab.label.lowercase()}")
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (active) c.elevated else androidx.compose.ui.graphics.Color.Transparent)
                        .border(0.75.dp, if (active) c.playhead else c.border, RoundedCornerShape(2.dp))
                        .clickable { onTabChange(tab) }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) c.playhead else c.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        when (state.inspectorTab) {
            InspectorTab.PROPERTIES -> PropertiesTabContent(
                clip = state.primarySelectedClip,
                onUpdateTransform = onUpdateTransform,
                onUpdateAudio = onUpdateClipAudio,
                onUpdateDuration = onUpdateClipDuration,
                onUpdateText = onUpdateClipText,
            )
            InspectorTab.LAYERS -> LayersTabContent(
                layers = state.project.layers,
                selectedLayerId = state.selectedLayerId,
                onSelectLayer = onSelectLayer,
                onAddLayerClick = { onOpenDialog(ActiveDialog.ADD_LAYER) },
                onGroupClick = onGroupLayer,
                onToggleVisible = onToggleLayerVisible,
                onToggleLock = onToggleLayerLock,
                onMoveOrder = onMoveLayerOrder,
                onDuplicate = onDuplicateLayer,
                onDelete = onDeleteLayer,
            )
            InspectorTab.EFFECTS -> EffectsTabContent(
                clip = state.primarySelectedClip,
                onOpenAddEffect = { onOpenDialog(ActiveDialog.ADD_EFFECT) },
                onQuickAddEffect = onQuickAddEffect,
                onUpdateEffect = onUpdateEffect,
                onRemoveEffect = onRemoveEffect,
            )
            InspectorTab.VFX -> VfxInspectorTabContent(
                clip = state.primarySelectedClip,
                selectedNode = state.selectedNode,
                selectedMaskId = state.selectedMaskId,
                currentTimeMs = state.project.playheadMs,
                eyedropperActive = state.eyedropperActive,
                viewerMode = state.viewerMode,
                segmentationProgress = state.segmentationProgress,
                trackingProgress = state.trackingProgress,
                onSetAlphaMode = onSetAlphaMode,
                onSetBlendStrength = onSetBlendStrength,
                onUpdateChromaKey = onUpdateChromaKey,
                onToggleEyedropper = onToggleEyedropper,
                onAddMask = onAddMask,
                onSelectMask = onSelectMask,
                onDeleteMask = onDeleteMask,
                onUpdateMask = onUpdateMask,
                onSaveMaskKeyframe = onSaveMaskKeyframe,
                onDeleteMaskKeyframe = onDeleteMaskKeyframe,
                onJumpToTime = onJumpToTime,
                onUpdateSegmentation = onUpdateSegmentation,
                onRunSegmentation = onRunSegmentation,
                onCancelSegmentation = onCancelSegmentation,
                onUpdateTracking = onUpdateTracking,
                onRunTracking = onRunTracking,
                onCancelTracking = onCancelTracking,
                onApplyTrackingToMask = onApplyTrackingToMask,
                onClearTracking = onClearTracking,
                onUpdateNodeParam = onUpdateNodeParam,
                onUpdateNodeStringParam = onUpdateNodeStringParam,
            )
        }
    }
}

@Composable
private fun PropertiesTabContent(
    clip: ClipModel?,
    onUpdateTransform: (String, (TransformState) -> TransformState) -> Unit,
    onUpdateAudio: (String, (AudioMixSettings) -> AudioMixSettings) -> Unit,
    onUpdateDuration: (String, Long) -> Unit,
    onUpdateText: (String, String) -> Unit,
) {
    val c = StudioTheme.colors
    if (clip == null) {
        Box(modifier = Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.empty_selection_hint),
                color = c.textMuted,
                fontSize = 10.sp,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Clip Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.elevated, RoundedCornerShape(2.dp))
                .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(clip.name, color = c.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                StudioTextBadge(clip.mediaType.shortCode, androidx.compose.ui.graphics.Color(clip.colorTagHex))
            }
            Text(
                text = "IN ${TimecodeUtil.formatShort(clip.timelineStartMs)}  •  DUR ${TimecodeUtil.formatShort(clip.durationMs)}",
                color = c.textMuted,
                style = MonoTextStyles.micro,
            )
            // Quick duration steppers
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.padding(top = 3.dp)) {
                StudioActionChip("-0.5s", false, { onUpdateDuration(clip.id, (clip.durationMs - 500L).coerceAtLeast(100L)) })
                StudioActionChip("+0.5s", false, { onUpdateDuration(clip.id, clip.durationMs + 500L) })
                StudioActionChip("+2s", false, { onUpdateDuration(clip.id, clip.durationMs + 2000L) })
            }
        }

        // Text layer content editor
        if (clip.textContent != null) {
            InspectorSection("TEXT CONTENT") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.void, RoundedCornerShape(2.dp))
                        .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
                        .padding(6.dp),
                ) {
                    BasicTextField(
                        value = clip.textContent,
                        onValueChange = { onUpdateText(clip.id, it) },
                        textStyle = TextStyle(color = c.textPrimary, fontSize = 11.sp),
                        cursorBrush = SolidColor(c.playhead),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Visual Transform controls
        if (clip.mediaType != MediaType.AUDIO) {
            InspectorSection("TRANSFORM & COMPOSITE") {
                InspectorSlider("Opacity", clip.transform.opacity, 0f..1f, "${(clip.transform.opacity * 100).toInt()}%") { v ->
                    onUpdateTransform(clip.id) { it.copy(opacity = v) }
                }
                InspectorSlider("Pos X", clip.transform.positionX, -1f..1f, String.format(Locale.US, "%.2f", clip.transform.positionX)) { v ->
                    onUpdateTransform(clip.id) { it.copy(positionX = v) }
                }
                InspectorSlider("Pos Y", clip.transform.positionY, -1f..1f, String.format(Locale.US, "%.2f", clip.transform.positionY)) { v ->
                    onUpdateTransform(clip.id) { it.copy(positionY = v) }
                }
                InspectorSlider("Scale", clip.transform.scaleX, 0.1f..3f, String.format(Locale.US, "%.2fx", clip.transform.scaleX)) { v ->
                    onUpdateTransform(clip.id) { it.copy(scaleX = v, scaleY = v) }
                }
                InspectorSlider("Rotation", clip.transform.rotationDeg, -180f..180f, "${clip.transform.rotationDeg.toInt()}°") { v ->
                    onUpdateTransform(clip.id) { it.copy(rotationDeg = v) }
                }
                Spacer(Modifier.height(2.dp))
                Text("Blend Mode", color = c.textSecondary, fontSize = 9.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    BlendModeType.entries.forEach { bm ->
                        StudioActionChip(bm.label, clip.transform.blendMode == bm, {
                            onUpdateTransform(clip.id) { it.copy(blendMode = bm) }
                        })
                    }
                }
                Spacer(Modifier.height(3.dp))
                StudioActionChip("Reset Transform", false, {
                    onUpdateTransform(clip.id) { TransformState() }
                }, modifier = Modifier.fillMaxWidth())
            }
        }

        // Audio Mix controls (Audio & Video clips)
        if (clip.mediaType == MediaType.AUDIO || clip.mediaType == MediaType.VIDEO) {
            InspectorSection("AUDIO MIX & ENVELOPE", accentColor = c.audio) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioToolButton(
                        icon = if (clip.audio.muted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = "Mute clip audio",
                        label = if (clip.audio.muted) "MUTED" else "MUTE",
                        active = clip.audio.muted,
                        accentColor = c.danger,
                        onClick = { onUpdateAudio(clip.id) { it.copy(muted = !it.muted) } },
                        modifier = Modifier.weight(1f),
                    )
                    StudioToolButton(
                        icon = Icons.Default.AutoFixHigh,
                        contentDescription = "Solo clip audio",
                        label = "SOLO",
                        active = clip.audio.solo,
                        accentColor = c.audio,
                        onClick = { onUpdateAudio(clip.id) { it.copy(solo = !it.solo) } },
                        modifier = Modifier.weight(1f),
                    )
                }
                InspectorSlider("Volume", clip.audio.volume, 0f..1.5f, TimecodeUtil.linearToDb(clip.audio.volume), accent = c.audio) { v ->
                    onUpdateAudio(clip.id) { it.copy(volume = v) }
                }
                InspectorSlider("Fade In", clip.audio.fadeInMs.toFloat(), 0f..minOf(5000f, clip.durationMs.toFloat()), "${clip.audio.fadeInMs}ms", accent = c.audio) { v ->
                    onUpdateAudio(clip.id) { it.copy(fadeInMs = v.toLong()) }
                }
                InspectorSlider("Fade Out", clip.audio.fadeOutMs.toFloat(), 0f..minOf(5000f, clip.durationMs.toFloat()), "${clip.audio.fadeOutMs}ms", accent = c.audio) { v ->
                    onUpdateAudio(clip.id) { it.copy(fadeOutMs = v.toLong()) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun LayersTabContent(
    layers: List<LayerModel>,
    selectedLayerId: String?,
    onSelectLayer: (String) -> Unit,
    onAddLayerClick: () -> Unit,
    onGroupClick: () -> Unit,
    onToggleVisible: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveOrder: (String, Boolean) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit,
) {
    val c = StudioTheme.colors
    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StudioToolButton(
                icon = Icons.Default.Add,
                contentDescription = "Add layer",
                label = "Add Layer",
                onClick = onAddLayerClick,
                active = true,
                accentColor = c.compositing,
                modifier = Modifier.weight(1f),
                testTag = "layers_add_button",
            )
            StudioToolButton(
                icon = Icons.Default.Folder,
                contentDescription = "Group selected layer",
                label = "Group",
                onClick = onGroupClick,
                enabled = selectedLayerId != null,
                testTag = "layers_group_button",
            )
        }

        if (layers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No layers yet. Add a Text, Solid, Adjustment, or Media clip.", color = c.textMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
            }
        } else {
            val ordered = layers.sortedByDescending { it.zOrder }
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                items(ordered, key = { it.id }) { layer ->
                    val isSel = layer.id == selectedLayerId
                    val isGrouped = layer.parentGroupId != null
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = if (isGrouped) 10.dp else 0.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSel) c.compositingDim else c.elevated)
                            .border(0.75.dp, if (isSel) c.compositing else c.border, RoundedCornerShape(2.dp))
                            .clickable { onSelectLayer(layer.id) }
                            .padding(horizontal = 5.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StudioIconButton(
                            icon = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Toggle layer visibility",
                            onClick = { onToggleVisible(layer.id) },
                            tintOverride = if (layer.visible) c.textPrimary else c.textMuted,
                        )
                        StudioIconButton(
                            icon = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "Toggle layer lock",
                            onClick = { onToggleLock(layer.id) },
                            tintOverride = if (layer.locked) c.audio else c.textMuted,
                        )
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 3.dp)) {
                            Text(layer.name, color = c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${layer.kind.label}  •  ${(layer.transform.opacity * 100).toInt()}%",
                                color = c.textMuted,
                                style = MonoTextStyles.micro,
                            )
                        }
                        if (isSel) {
                            StudioIconButton(Icons.Default.ArrowUpward, "Move layer up", { onMoveOrder(layer.id, true) })
                            StudioIconButton(Icons.Default.ArrowDownward, "Move layer down", { onMoveOrder(layer.id, false) })
                            StudioIconButton(Icons.Default.ContentCopy, "Duplicate layer", { onDuplicate(layer.id) })
                            StudioIconButton(Icons.Default.Delete, "Delete layer", { onDelete(layer.id) }, tintOverride = c.danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectsTabContent(
    clip: ClipModel?,
    onOpenAddEffect: () -> Unit,
    onQuickAddEffect: (EffectType) -> Unit,
    onUpdateEffect: (String, String, Boolean?, Float?) -> Unit,
    onRemoveEffect: (String, String) -> Unit,
) {
    val c = StudioTheme.colors
    if (clip == null) {
        Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
            Text("Select a clip on the timeline to apply VFX & color grading effects.", color = c.textMuted, fontSize = 10.sp, textAlign = TextAlign.Center)
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        StudioToolButton(
            icon = Icons.Default.Add,
            contentDescription = "Add VFX effect",
            label = "Add Effect to ${clip.name}",
            onClick = onOpenAddEffect,
            active = true,
            accentColor = c.compositing,
            modifier = Modifier.fillMaxWidth(),
            testTag = "effects_add_button",
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            listOf(EffectType.CONTRAST, EffectType.SATURATION, EffectType.TINT_WARM, EffectType.BLUR, EffectType.VIGNETTE, EffectType.SCANLINES).forEach { fx ->
                StudioActionChip("+ ${fx.label.substringBefore(' ')}", false, { onQuickAddEffect(fx) }, accentColor = c.compositing)
            }
        }

        if (clip.effects.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No effects applied to this clip.", color = c.textMuted, fontSize = 10.sp)
            }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(clip.effects, key = { it.id }) { fx ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.elevated, RoundedCornerShape(2.dp))
                            .border(0.5.dp, if (fx.enabled) c.compositing.copy(alpha = 0.7f) else c.border, RoundedCornerShape(2.dp))
                            .padding(5.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                StudioIconButton(
                                    icon = if (fx.enabled) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                    contentDescription = "Toggle effect",
                                    onClick = { onUpdateEffect(clip.id, fx.id, !fx.enabled, null) },
                                    tintOverride = if (fx.enabled) c.compositing else c.textMuted,
                                )
                                Text(fx.type.label, color = c.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                            }
                            StudioIconButton(
                                icon = Icons.Default.Delete,
                                contentDescription = "Remove effect",
                                onClick = { onRemoveEffect(clip.id, fx.id) },
                                tintOverride = c.danger,
                            )
                        }
                        InspectorSlider(
                            label = "Amount",
                            value = fx.intensity,
                            range = fx.type.minValue..fx.type.maxValue,
                            displayValue = String.format(Locale.US, "%.2f%s", fx.intensity, fx.type.unit),
                            accent = c.compositing,
                        ) { newVal ->
                            onUpdateEffect(clip.id, fx.id, null, newVal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorSection(
    title: String,
    accentColor: androidx.compose.ui.graphics.Color = StudioTheme.colors.playhead,
    content: @Composable () -> Unit,
) {
    val c = StudioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.elevated, RoundedCornerShape(2.dp))
            .border(0.5.dp, c.border, RoundedCornerShape(2.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(2.dp).height(9.dp).background(accentColor))
            Spacer(Modifier.width(5.dp))
            Text(title, color = c.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        }
        Spacer(Modifier.height(1.dp))
        content()
    }
}

@Composable
private fun InspectorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    displayValue: String,
    accent: androidx.compose.ui.graphics.Color = StudioTheme.colors.playhead,
    onValueChange: (Float) -> Unit,
) {
    val c = StudioTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = c.textSecondary, fontSize = 9.sp)
            Text(displayValue, color = c.textPrimary, style = MonoTextStyles.micro)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = c.void,
            ),
            modifier = Modifier.fillMaxWidth().height(18.dp),
        )
    }
}
