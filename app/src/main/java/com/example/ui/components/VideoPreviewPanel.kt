package com.example.ui.components

import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.AspectRatioPreset
import com.example.core.BlendModeType
import com.example.core.ClipModel
import com.example.core.EffectNode
import com.example.core.EffectType
import com.example.core.MediaType
import com.example.core.PreviewQuality
import com.example.core.TimecodeUtil
import com.example.engine.RenderEngine
import com.example.engine.TimelineEngine
import com.example.ui.StudioUiState
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VideoPreviewPanel(
    state: StudioUiState,
    exoPlayer: ExoPlayer,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onStepFrame: (Int) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSetQuality: (PreviewQuality) -> Unit,
    onSetAspectRatio: (AspectRatioPreset) -> Unit,
    onToggleGuides: () -> Unit,
    // Stages 11–20 VFX Viewer & Node Graph callbacks
    onSetViewerMode: (com.example.core.ViewerMode) -> Unit,
    onBeforeAfterSplitChange: (Float) -> Unit,
    onPickChromaAt: (Float, Float) -> Unit,
    onMoveMaskPoint: (Int, Float, Float) -> Unit,
    onAddMaskPoint: (com.example.core.MaskPoint) -> Unit,
    onMoveTrackerAnchor: (Float, Float) -> Unit,
    onSelectNode: (String?) -> Unit,
    onAddNode: (com.example.core.NodeType) -> Unit,
    onDeleteNode: (String) -> Unit,
    onMoveNode: (String, Float, Float) -> Unit,
    onToggleNodeBypass: (String) -> Unit,
    onConnectNodeSockets: (String, String, String, String) -> Unit,
    onDisconnectNodeWire: (String) -> Unit,
    onNodePanZoom: (Float, Float, Float) -> Unit,
    onNodeUndo: () -> Unit,
    onNodeRedo: () -> Unit,
    onEvaluateNodeGraph: () -> Unit,
    // Stages 21–30 Tracking & Particle overlay callbacks
    onMovePointTrack: (String, Float, Float) -> Unit,
    onMovePlanarCorner: (String, Int, Float, Float) -> Unit,
    onMoveObjectCenter: (String, Float, Float) -> Unit,
    onMoveParticleEmitter: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    val project = state.project
    val ratio = project.settings.aspectRatio
    val activeClips = remember(project, project.playheadMs) {
        TimelineEngine.activeVisualClipsAt(project, project.playheadMs)
    }
    val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

    var speedMenuOpen by remember { mutableStateOf(false) }
    var qualityMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.void)
            .border(0.5.dp, c.border)
    ) {
        PanelHeaderBar(
            title = "${stringResource(R.string.panel_preview)}  •  ${project.settings.width}×${project.settings.height}  •  ${project.settings.fps} FPS",
            accentColor = c.playhead,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                AspectRatioPreset.entries.forEach { preset ->
                    StudioActionChip(
                        text = preset.label,
                        selected = ratio == preset,
                        onClick = { onSetAspectRatio(preset) },
                        testTag = "ratio_chip_${preset.label}",
                    )
                }
                StudioIconButton(
                    icon = Icons.Default.GridOn,
                    contentDescription = "Toggle safe guides",
                    onClick = onToggleGuides,
                    active = state.workspacePrefs.showSafeGuides,
                )
            }
        }

        // Compact VFX Viewer Mode Strip (Comp | Alpha | Checker | Matte | Split | Roto | Nodes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .background(c.base)
                .border(0.5.dp, c.border)
                .padding(horizontal = 6.dp)
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            com.example.core.ViewerMode.entries.forEach { vm ->
                val accent = when (vm) {
                    com.example.core.ViewerMode.NODE_GRAPH -> c.compositing
                    com.example.core.ViewerMode.ROTO_MASK -> c.overlay
                    com.example.core.ViewerMode.CHROMA_MATTE -> c.live
                    com.example.core.ViewerMode.ALPHA_MATTE, com.example.core.ViewerMode.CHECKERBOARD -> c.model3D
                    com.example.core.ViewerMode.BEFORE_AFTER -> c.audio
                    else -> c.playhead
                }
                StudioActionChip(
                    text = vm.label,
                    selected = state.viewerMode == vm,
                    onClick = { onSetViewerMode(vm) },
                    accentColor = accent,
                    testTag = "viewer_mode_${vm.name.lowercase()}",
                )
            }
            if (state.eyedropperActive) {
                StudioTextBadge("PICK COLOR ON CANVAS", c.audio)
            }
        }

        // If Node Editor mode is selected, display interactive NodeGraph workspace
        if (state.viewerMode == com.example.core.ViewerMode.NODE_GRAPH) {
            NodeEditorPanel(
                graph = project.nodeGraph,
                selectedNodeId = state.selectedNodeId,
                canNodeUndo = state.canNodeUndo,
                canNodeRedo = state.canNodeRedo,
                onSelectNode = onSelectNode,
                onAddNode = onAddNode,
                onDeleteNode = onDeleteNode,
                onMoveNode = onMoveNode,
                onToggleBypass = onToggleNodeBypass,
                onConnectSockets = onConnectNodeSockets,
                onDisconnectWire = onDisconnectNodeWire,
                onPanZoomChange = onNodePanZoom,
                onUndo = onNodeUndo,
                onRedo = onNodeRedo,
                onRenderComposite = onEvaluateNodeGraph,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
        // Canvas Preview Stage (aspect ratio strictly independent of screen orientation)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(c.void)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val canvasDesc = stringResource(R.string.cd_preview_surface)
            val targetAspect = ratio.ratioWidth / ratio.ratioHeight
            val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
            val stageModifier = if (containerAspect > targetAspect) {
                Modifier.fillMaxHeight().aspectRatio(targetAspect)
            } else {
                Modifier.fillMaxWidth().aspectRatio(targetAspect)
            }

            Box(
                modifier = stageModifier
                    .semantics { contentDescription = canvasDesc }
                    .background(Color(project.settings.backgroundColorHex))
                    .border(1.dp, if (state.eyedropperActive) c.audio else c.bevel)
                    .clip(RoundedCornerShape(1.dp))
                    .then(
                        if (state.eyedropperActive) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (size.width > 0 && size.height > 0) {
                                        onPickChromaAt(
                                            (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                            (offset.y / size.height.toFloat()).coerceIn(0f, 1f),
                                        )
                                    }
                                }
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (state.viewerMode == com.example.core.ViewerMode.CHECKERBOARD) {
                    CheckerboardBackdrop()
                }
                val compBmp = state.compositePreviewBitmap
                if (state.viewerMode != com.example.core.ViewerMode.COMPOSITE &&
                    state.viewerMode != com.example.core.ViewerMode.ROTO_MASK &&
                    compBmp != null && !compBmp.isRecycled
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = compBmp.asImageBitmap(),
                        contentDescription = "Composited VFX preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (state.viewerMode == com.example.core.ViewerMode.BEFORE_AFTER) {
                        val beforeBmp = state.rawBeforeBitmap
                        if (beforeBmp != null && !beforeBmp.isRecycled) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(
                                        androidx.compose.foundation.shape.GenericShape { size, _ ->
                                            addRect(
                                                androidx.compose.ui.geometry.Rect(
                                                    0f, 0f,
                                                    size.width * state.beforeAfterSplit,
                                                    size.height,
                                                )
                                            )
                                        }
                                    )
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = beforeBmp.asImageBitmap(),
                                    contentDescription = "Before VFX preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        BeforeAfterSplitHandle(
                            splitFraction = state.beforeAfterSplit,
                            onSplitChange = onBeforeAfterSplitChange,
                        )
                    }
                } else if (activeClips.isEmpty()) {
                    EmptyMonitorBackdrop(ratio.label, project.settings.width, project.settings.height, project.settings.fps)
                } else {
                    for (clip in activeClips) {
                        val asset = clip.assetId?.let { assetMap[it] }
                        val colorMatrix = RenderEngine.buildAndroidColorMatrix(clip.effects)
                        val blurPx = clip.effects.firstOrNull { it.enabled && it.type == EffectType.BLUR }?.intensity ?: 0f
                        val vignette = clip.effects.firstOrNull { it.enabled && it.type == EffectType.VIGNETTE }?.intensity ?: 0f
                        val scanlines = clip.effects.firstOrNull { it.enabled && it.type == EffectType.SCANLINES }?.intensity ?: 0f
                        val letterbox = clip.effects.firstOrNull { it.enabled && it.type == EffectType.LETTERBOX }?.intensity ?: 0f

                        val transformModifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = clip.transform.positionX * size.width * 0.5f
                                translationY = clip.transform.positionY * size.height * 0.5f
                                scaleX = clip.transform.scaleX
                                scaleY = clip.transform.scaleY
                                rotationZ = clip.transform.rotationDeg
                                alpha = clip.transform.opacity.coerceIn(0f, 1f)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurPx > 0.5f) {
                                    renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                        blurPx,
                                        blurPx,
                                        android.graphics.Shader.TileMode.CLAMP,
                                    ).asComposeRenderEffect()
                                }
                            }

                        Box(modifier = transformModifier, contentAlignment = Alignment.Center) {
                            when {
                                clip.solidColorHex != null -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color(clip.solidColorHex))
                                    )
                                }
                                clip.textContent != null -> {
                                    Text(
                                        text = clip.textContent,
                                        color = Color.White,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(16.dp),
                                    )
                                }
                                clip.mediaType == MediaType.VIDEO && asset != null && !asset.isCorrupt -> {
                                    AndroidView(
                                        factory = { ctx ->
                                            PlayerView(ctx).apply {
                                                player = exoPlayer
                                                useController = false
                                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                layoutParams = ViewGroup.LayoutParams(
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                                )
                                            }
                                        },
                                        update = { pv ->
                                            if (pv.player !== exoPlayer) pv.player = exoPlayer
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                clip.mediaType == MediaType.IMAGE && asset != null && !asset.isCorrupt -> {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current)
                                            .data(Uri.parse(asset.uriString))
                                            .build(),
                                        contentDescription = clip.name,
                                        contentScale = ContentScale.Fit,
                                        colorFilter = colorMatrix?.let { ColorFilter.colorMatrix(ColorMatrix(it.array)) },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                clip.mediaType == MediaType.MODEL_3D -> {
                                    Wireframe3DPreview(
                                        name = clip.name,
                                        rotationDeg = (project.playheadMs / 35f) + clip.transform.rotationDeg,
                                        tint = c.model3D,
                                        vertices = asset?.vertexCount ?: 0,
                                    )
                                }
                            }
                        }

                        // Real-time post FX overlays
                        if (colorMatrix != null && clip.mediaType == MediaType.VIDEO) {
                            // Subtle tint grade feedback layer over Texture/SurfaceView
                            val warm = clip.effects.firstOrNull { it.enabled && it.type == EffectType.TINT_WARM }?.intensity ?: 0f
                            val cyan = clip.effects.firstOrNull { it.enabled && it.type == EffectType.TINT_CYAN }?.intensity ?: 0f
                            val sepia = clip.effects.firstOrNull { it.enabled && it.type == EffectType.SEPIA }?.intensity ?: 0f
                            if (warm > 0f) Box(Modifier.fillMaxSize().background(Color(0xFFF59E0B).copy(alpha = warm * 0.25f)))
                            if (cyan > 0f) Box(Modifier.fillMaxSize().background(Color(0xFF00C8F0).copy(alpha = cyan * 0.25f)))
                            if (sepia > 0f) Box(Modifier.fillMaxSize().background(Color(0xFF704214).copy(alpha = sepia * 0.30f)))
                        }
                        if (vignette > 0f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(
                                    brush = Brush.radialGradient(
                                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = vignette.coerceIn(0f, 1f) * 0.85f)),
                                        center = center,
                                        radius = size.maxDimension * 0.65f,
                                    )
                                )
                            }
                        }
                        if (scanlines > 0f) {
                            Canvas(modifier = Modifier.fillMaxSize().alpha(scanlines.coerceIn(0f, 1f) * 0.45f)) {
                                var y = 0f
                                while (y < size.height) {
                                    drawLine(Color.Black, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                                    y += 4f
                                }
                            }
                        }
                        if (letterbox > 0f) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val bh = size.height * letterbox.coerceIn(0f, 0.25f)
                                drawRect(Color.Black, Offset.Zero, Size(size.width, bh))
                                drawRect(Color.Black, Offset(0f, size.height - bh), Size(size.width, bh))
                            }
                        }
                    }
                }

                // Interactive Mask / Rotoscoping Overlay
                val activeMask = state.activeMask
                if (state.viewerMode == com.example.core.ViewerMode.ROTO_MASK && activeMask != null) {
                    MaskInteractiveOverlay(
                        mask = activeMask,
                        timeMs = project.playheadMs,
                        onMovePoint = onMoveMaskPoint,
                        onAddPoint = onAddMaskPoint,
                    )
                }

                // Motion Tracker Anchor Reticle
                val selClip = state.primarySelectedClip
                if (selClip != null && selClip.tracking.enabled) {
                    val lastConf = selClip.tracking.keyframes.lastOrNull()?.confidence
                    TrackerAnchorReticle(
                        anchorX = selClip.tracking.anchorX,
                        anchorY = selClip.tracking.anchorY,
                        confidence = lastConf,
                        onMoveAnchor = onMoveTrackerAnchor,
                    )
                }

                // Steps 26–30: Real-time GPU-accelerated Particle / Fire / Smoke / Rain / Snow / Sparks-Arc FX
                if (project.particleLayers.any { it.enabled && it.visible }) {
                    ParticlePreviewOverlay(
                        layers = project.particleLayers,
                        selectedLayerId = state.selectedParticleLayerId,
                        pointTracks = project.pointTracks,
                        timeMs = project.playheadMs,
                        interactiveEmitterDrag = state.workspaceMode == com.example.core.WorkspaceMode.PARTICLES,
                        onMoveEmitter = onMoveParticleEmitter,
                    )
                }

                // Steps 21–25: Point, Planar 4-Corner, Camera 3D Cloud/Path & Object Tracking Overlays
                if (state.workspaceMode == com.example.core.WorkspaceMode.TRACKING ||
                    project.pointTracks.isNotEmpty() ||
                    project.planarTracks.isNotEmpty() ||
                    project.objectTracks.isNotEmpty()
                ) {
                    TrackingCanvasOverlay(
                        pointTracks = project.pointTracks,
                        selectedPointTrackId = state.selectedPointTrackId,
                        detectedFeatures = state.detectedFeatures,
                        planarTracks = project.planarTracks,
                        selectedPlanarTrackId = state.selectedPlanarTrackId,
                        objectTracks = project.objectTracks,
                        selectedObjectTrackId = state.selectedObjectTrackId,
                        cameraSolve = project.cameraSolve,
                        timeMs = project.playheadMs,
                        showCamera3DViewport = state.workspaceMode == com.example.core.WorkspaceMode.TRACKING &&
                            state.trackingSubTab == com.example.core.TrackingSubTab.CAMERA,
                        onMovePointTrack = onMovePointTrack,
                        onMovePlanarCorner = onMovePlanarCorner,
                        onMoveObjectCenter = onMoveObjectCenter,
                    )
                }

                // Safe margins & rule-of-thirds guides
                if (state.workspacePrefs.showSafeGuides) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val guideColor = Color(0xFF00C8F0).copy(alpha = 0.42f)
                        val titleInsetX = size.width * 0.10f
                        val titleInsetY = size.height * 0.10f
                        drawRect(guideColor, Offset(titleInsetX, titleInsetY), Size(size.width - titleInsetX * 2, size.height - titleInsetY * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(1f))
                        // Rule of thirds
                        drawLine(guideColor.copy(alpha = 0.25f), Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1f)
                        drawLine(guideColor.copy(alpha = 0.25f), Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1f)
                        drawLine(guideColor.copy(alpha = 0.25f), Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1f)
                        drawLine(guideColor.copy(alpha = 0.25f), Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1f)
                        // Center crosshair
                        drawLine(guideColor, Offset(center.x - 8f, center.y), Offset(center.x + 8f, center.y), 1f)
                        drawLine(guideColor, Offset(center.x, center.y - 8f), Offset(center.x, center.y + 8f), 1f)
                    }
                }
            }
        }
        } // end else (non-node mode)

        // Transport Control Deck
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(Brush.verticalGradient(listOf(c.panel, c.elevated)))
                .border(0.5.dp, c.border)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left: SMPTE Timecode + Live VU meter
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = TimecodeUtil.formatSmpte(project.playheadMs, project.settings.fps),
                    color = c.playhead,
                    style = MonoTextStyles.timecodeLarge,
                    modifier = Modifier.testTag("timecode_readout"),
                )
                StereoVuMeter(level = state.audioPeakLevel, modifier = Modifier.width(48.dp))
            }

            // Center: Transport buttons
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                StudioIconButton(
                    icon = Icons.Default.Replay,
                    contentDescription = stringResource(R.string.action_restart),
                    onClick = onRestart,
                    testTag = "transport_restart",
                )
                StudioIconButton(
                    icon = Icons.Default.ChevronLeft,
                    contentDescription = stringResource(R.string.action_prev_frame),
                    onClick = { onStepFrame(-1) },
                    testTag = "transport_prev_frame",
                )
                StudioToolButton(
                    icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (state.isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                    onClick = onPlayPause,
                    active = state.isPlaying,
                    accentColor = if (state.isPlaying) c.audio else c.playhead,
                    visualHeight = 26.dp,
                    testTag = "transport_play_pause",
                )
                StudioIconButton(
                    icon = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.action_stop),
                    onClick = onStop,
                    testTag = "transport_stop",
                )
                StudioIconButton(
                    icon = Icons.Default.ChevronRight,
                    contentDescription = stringResource(R.string.action_next_frame),
                    onClick = { onStepFrame(1) },
                    testTag = "transport_next_frame",
                )
            }

            // Right: Speed & Preview Quality
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                Box {
                    StudioActionChip(
                        text = "${state.playbackSpeed}x",
                        selected = state.playbackSpeed != 1f,
                        onClick = { speedMenuOpen = true },
                        accentColor = c.audio,
                        testTag = "speed_selector",
                    )
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false },
                        modifier = Modifier.background(c.elevated).border(0.75.dp, c.bevel),
                    ) {
                        listOf(0.25f, 0.5f, 1f, 1.5f, 2f).forEach { spd ->
                            DropdownMenuItem(
                                text = { Text("${spd}x", color = if (state.playbackSpeed == spd) c.playhead else c.textPrimary, style = MonoTextStyles.readout) },
                                onClick = {
                                    speedMenuOpen = false
                                    onSetSpeed(spd)
                                },
                                modifier = Modifier.height(32.dp),
                            )
                        }
                    }
                }
                Box {
                    StudioActionChip(
                        text = project.settings.previewQuality.label,
                        selected = project.settings.previewQuality != PreviewQuality.FULL,
                        onClick = { qualityMenuOpen = true },
                        testTag = "quality_selector",
                    )
                    DropdownMenu(
                        expanded = qualityMenuOpen,
                        onDismissRequest = { qualityMenuOpen = false },
                        modifier = Modifier.background(c.elevated).border(0.75.dp, c.bevel),
                    ) {
                        PreviewQuality.entries.forEach { q ->
                            DropdownMenuItem(
                                text = { Text(q.label, color = if (project.settings.previewQuality == q) c.playhead else c.textPrimary, style = MonoTextStyles.readout) },
                                onClick = {
                                    qualityMenuOpen = false
                                    onSetQuality(q)
                                },
                                modifier = Modifier.height(32.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMonitorBackdrop(ratioLabel: String, w: Int, h: Int, fps: Int) {
    val c = StudioTheme.colors
    Canvas(modifier = Modifier.fillMaxSize()) {
        val grid = 36f
        val lineColor = c.border.copy(alpha = 0.25f)
        var x = 0f
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), 0.75f)
            x += grid
        }
        var y = 0f
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), 0.75f)
            y += grid
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = "NEXORA MONITOR",
            color = c.textMuted,
            style = MonoTextStyles.timecodeSmall.copy(letterSpacing = 1.5.sp),
        )
        Text(
            text = "$ratioLabel  •  ${w}×${h}  •  ${fps}fps",
            color = c.textMuted.copy(alpha = 0.7f),
            style = MonoTextStyles.micro,
        )
    }
}

@Composable
private fun Wireframe3DPreview(
    name: String,
    rotationDeg: Float,
    tint: Color,
    vertices: Int,
) {
    val rad = Math.toRadians(rotationDeg.toDouble())
    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension * 0.24f
            val pts = arrayOf(
                floatArrayOf(-1f, -1f, -1f), floatArrayOf(1f, -1f, -1f),
                floatArrayOf(1f, 1f, -1f), floatArrayOf(-1f, 1f, -1f),
                floatArrayOf(-1f, -1f, 1f), floatArrayOf(1f, -1f, 1f),
                floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, 1f),
            )
            val proj = pts.map { (px, py, pz) ->
                val rx = px * cos(rad) - pz * sin(rad)
                val rz = px * sin(rad) + pz * cos(rad)
                val ry = py * cos(rad * 0.4) - rz * sin(rad * 0.4)
                Offset((center.x + rx * r).toFloat(), (center.y + ry * r).toFloat())
            }
            val edges = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 0, 4 to 5, 5 to 6, 6 to 7, 7 to 4, 0 to 4, 1 to 5, 2 to 6, 3 to 7)
            edges.forEach { (a, b) -> drawLine(tint, proj[a], proj[b], strokeWidth = 2f) }
        }
        Column(
            modifier = Modifier.align(Alignment.BottomCenter).padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("3D • $name ($vertices verts)", color = tint, style = MonoTextStyles.micro)
        }
    }
}
