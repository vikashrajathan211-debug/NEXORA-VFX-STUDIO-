package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.core.CameraSolveResult
import com.example.core.DetectedFeature
import com.example.core.ObjectTrackModel
import com.example.core.PlanarTrackModel
import com.example.core.Point2D
import com.example.core.PointTrackModel
import com.example.engine.AdvancedTrackingEngine
import com.example.ui.theme.MonoTextStyles
import kotlin.math.hypot

/**
 * Interactive canvas overlays for Steps 21–25:
 * - Multi-point track markers + trajectories (draggable)
 * - Planar 4-corner perspective quad + corner pin handles (draggable)
 * - Camera track 2D features + 3D point cloud/path mini-viewport
 * - Object bounding box with occlusion badge (draggable)
 */
@Composable
fun TrackingCanvasOverlay(
    pointTracks: List<PointTrackModel>,
    selectedPointTrackId: String?,
    detectedFeatures: List<DetectedFeature>,
    planarTracks: List<PlanarTrackModel>,
    selectedPlanarTrackId: String?,
    objectTracks: List<ObjectTrackModel>,
    selectedObjectTrackId: String?,
    cameraSolve: CameraSolveResult,
    timeMs: Long,
    showCamera3DViewport: Boolean,
    onMovePointTrack: (String, Float, Float) -> Unit,
    onMovePlanarCorner: (String, Int, Float, Float) -> Unit,
    onMoveObjectCenter: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val curPointTracks by rememberUpdatedState(pointTracks)
    val curPlanar by rememberUpdatedState(planarTracks.firstOrNull { it.id == selectedPlanarTrackId } ?: planarTracks.firstOrNull())
    val curObject by rememberUpdatedState(objectTracks.firstOrNull { it.id == selectedObjectTrackId } ?: objectTracks.firstOrNull())
    val curTime by rememberUpdatedState(timeMs)

    var activeDragKind by remember { mutableStateOf("") } // "pt:id" | "corner:idx" | "obj"
    var activeCornerIdx by remember { mutableIntStateOf(-1) }

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nx = start.x / w
                            val ny = start.y / h
                            activeDragKind = ""
                            activeCornerIdx = -1

                            // 1. Check active planar quad corners first
                            curPlanar?.let { plane ->
                                if (plane.enabled) {
                                    val kf = AdvancedTrackingEngine.evaluatePlanarAt(plane, curTime)
                                    val corners = listOf(kf.topLeft, kf.topRight, kf.bottomRight, kf.bottomLeft)
                                    corners.forEachIndexed { idx, pt ->
                                        if (hypot((pt.x - nx) * w, (pt.y - ny) * h) < 36f) {
                                            activeDragKind = "corner:${plane.id}"
                                            activeCornerIdx = idx
                                        }
                                    }
                                }
                            }
                            // 2. Check point tracks
                            if (activeDragKind.isEmpty()) {
                                curPointTracks.firstOrNull { pt ->
                                    if (!pt.enabled) return@firstOrNull false
                                    val s = pt.samples.minByOrNull { kotlin.math.abs(it.timeMs - curTime) }
                                    val px = s?.x ?: pt.anchorX
                                    val py = s?.y ?: pt.anchorY
                                    hypot((px - nx) * w, (py - ny) * h) < 34f
                                }?.let { activeDragKind = "pt:${it.id}" }
                            }
                            // 3. Check object bounding box center
                            if (activeDragKind.isEmpty()) {
                                curObject?.let { obj ->
                                    if (obj.enabled) {
                                        val kf = AdvancedTrackingEngine.evaluateObjectAt(obj, curTime)
                                        if (hypot((kf.centerX - nx) * w, (kf.centerY - ny) * h) < 48f) {
                                            activeDragKind = "obj:${obj.id}"
                                        }
                                    }
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nx = (change.position.x / w).coerceIn(0.02f, 0.98f)
                            val ny = (change.position.y / h).coerceIn(0.02f, 0.98f)
                            when {
                                activeDragKind.startsWith("corner:") && activeCornerIdx in 0..3 -> {
                                    onMovePlanarCorner(activeDragKind.removePrefix("corner:"), activeCornerIdx, nx, ny)
                                    change.consume()
                                }
                                activeDragKind.startsWith("pt:") -> {
                                    onMovePointTrack(activeDragKind.removePrefix("pt:"), nx, ny)
                                    change.consume()
                                }
                                activeDragKind.startsWith("obj:") -> {
                                    onMoveObjectCenter(activeDragKind.removePrefix("obj:"), nx, ny)
                                    change.consume()
                                }
                            }
                        },
                    )
                }
        ) {
            val w = size.width
            val h = size.height

            // Detected Shi-Tomasi candidate corners
            for (feat in detectedFeatures) {
                val p = Offset(feat.x * w, feat.y * h)
                drawCircle(Color(0xFF2DD4BF).copy(alpha = 0.72f), radius = 3.5f, center = p)
                drawCircle(Color(0xFF2DD4BF).copy(alpha = 0.28f), radius = 7f, center = p, style = Stroke(1f))
            }

            // Camera 2D feature points
            if (showCamera3DViewport) {
                for (fp in cameraSolve.featureSamples2D) {
                    val p = Offset(fp.x * w, fp.y * h)
                    drawLine(Color(0xFF38BDF8).copy(0.6f), Offset(p.x - 4, p.y), Offset(p.x + 4, p.y), 1f)
                    drawLine(Color(0xFF38BDF8).copy(0.6f), Offset(p.x, p.y - 4), Offset(p.x, p.y + 4), 1f)
                }
            }

            // Planar tracking 4-corner quads
            for (plane in planarTracks.filter { it.enabled }) {
                val isSel = plane.id == selectedPlanarTrackId
                val kf = AdvancedTrackingEngine.evaluatePlanarAt(plane, timeMs)
                val pts = listOf(kf.topLeft, kf.topRight, kf.bottomRight, kf.bottomLeft)
                    .map { Offset(it.x * w, it.y * h) }
                val borderCol = when {
                    kf.lostTrack -> Color(0xFFEF4444)
                    isSel -> Color(0xFFF59E0B)
                    else -> Color(0xFF38BDF8).copy(alpha = 0.65f)
                }
                val path = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    lineTo(pts[1].x, pts[1].y)
                    lineTo(pts[2].x, pts[2].y)
                    lineTo(pts[3].x, pts[3].y)
                    close()
                }
                drawPath(path, borderCol.copy(alpha = 0.14f))
                drawPath(
                    path, borderCol,
                    style = Stroke(width = if (isSel) 2.2f else 1.4f, pathEffect = if (kf.lostTrack) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null),
                )
                // Interior perspective cross grid
                drawLine(borderCol.copy(0.35f), Offset((pts[0].x + pts[1].x) * 0.5f, (pts[0].y + pts[1].y) * 0.5f), Offset((pts[3].x + pts[2].x) * 0.5f, (pts[3].y + pts[2].y) * 0.5f), 1f)
                drawLine(borderCol.copy(0.35f), Offset((pts[0].x + pts[3].x) * 0.5f, (pts[0].y + pts[3].y) * 0.5f), Offset((pts[1].x + pts[2].x) * 0.5f, (pts[1].y + pts[2].y) * 0.5f), 1f)
                if (isSel) {
                    pts.forEach { corner ->
                        drawCircle(Color(0xFF14181F), radius = 7.5f, center = corner)
                        drawCircle(borderCol, radius = 6f, center = corner, style = Stroke(2f))
                    }
                }
            }

            // Point Track markers + trajectory trails
            for (pt in pointTracks.filter { it.enabled }) {
                val isSel = pt.id == selectedPointTrackId
                val col = Color(pt.colorHex)
                if (pt.samples.size >= 2) {
                    val trail = Path()
                    pt.samples.forEachIndexed { idx, s ->
                        if (idx == 0) trail.moveTo(s.x * w, s.y * h) else trail.lineTo(s.x * w, s.y * h)
                    }
                    drawPath(trail, col.copy(alpha = 0.55f), style = Stroke(1.3f))
                }
                val active = pt.samples.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }
                val cx = (active?.x ?: pt.anchorX) * w
                val cy = (active?.y ?: pt.anchorY) * h
                val conf = active?.confidence ?: 1f
                val ringCol = if (conf < 0.45f) Color(0xFFEF4444) else if (isSel) Color.White else col
                drawRect(ringCol, Offset(cx - 10f, cy - 10f), Size(20f, 20f), style = Stroke(if (isSel) 2f else 1.2f))
                drawLine(ringCol, Offset(cx - 15f, cy), Offset(cx - 5f, cy), 1.3f)
                drawLine(ringCol, Offset(cx + 5f, cy), Offset(cx + 15f, cy), 1.3f)
                drawLine(ringCol, Offset(cx, cy - 15f), Offset(cx, cy - 5f), 1.3f)
                drawLine(ringCol, Offset(cx, cy + 5f), Offset(cx, cy + 15f), 1.3f)
                drawCircle(col, 2.5f, Offset(cx, cy))
            }

            // Object Tracking bounding boxes
            for (obj in objectTracks.filter { it.enabled }) {
                val kf = AdvancedTrackingEngine.evaluateObjectAt(obj, timeMs)
                val isSel = obj.id == selectedObjectTrackId
                val col = when {
                    kf.occluded -> Color(0xFFF59E0B)
                    kf.recovered -> Color(0xFF22C55E)
                    isSel -> Color(0xFFA78BFA)
                    else -> Color(0xFFA78BFA).copy(0.6f)
                }
                val cx = kf.centerX * w
                val cy = kf.centerY * h
                val bw = kf.boxWidth * w
                val bh = kf.boxHeight * h
                rotate(kf.rotationDeg, pivot = Offset(cx, cy)) {
                    drawRect(
                        color = col.copy(alpha = 0.08f),
                        topLeft = Offset(cx - bw * 0.5f, cy - bh * 0.5f),
                        size = Size(bw, bh),
                    )
                    drawRect(
                        color = col,
                        topLeft = Offset(cx - bw * 0.5f, cy - bh * 0.5f),
                        size = Size(bw, bh),
                        style = Stroke(
                            width = if (isSel) 2.2f else 1.4f,
                            pathEffect = if (kf.occluded) PathEffect.dashPathEffect(floatArrayOf(10f, 6f)) else null,
                        ),
                    )
                    drawCircle(col, 4f, Offset(cx, cy))
                }
            }
        }

        // Occlusion warning badge if active object track is occluded at current frame
        val activeObj = curObject
        if (activeObj != null && activeObj.enabled) {
            val kf = AdvancedTrackingEngine.evaluateObjectAt(activeObj, timeMs)
            if (kf.occluded) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xCC451A03))
                        .border(0.75.dp, Color(0xFFF59E0B), RoundedCornerShape(2.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("OCCLUDED • PREDICTING VELOCITY", color = Color(0xFFFDE68A), style = MonoTextStyles.micro)
                }
            }
        }

        // Mini 3D Camera Path & Point Cloud Viewport (Steps 23 & 24)
        if (showCamera3DViewport && (cameraSolve.cameraPath.isNotEmpty() || cameraSolve.pointCloud.isNotEmpty())) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(width = 132.dp, height = 96.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xDC0B0E12))
                    .border(0.75.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                    .padding(4.dp),
            ) {
                Text(
                    "3D SOLVE • ${cameraSolve.pointCloud.size} pts",
                    color = Color(0xFF38BDF8),
                    style = MonoTextStyles.micro,
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val vw = size.width
                    val vh = size.height
                    // Ground plane grid hint
                    if (cameraSolve.groundPlane.valid) {
                        for (i in 0..4) {
                            val t = i / 4f
                            drawLine(Color(0xFF334155), Offset(vw * 0.1f + vw * 0.8f * t, vh * 0.82f), Offset(vw * 0.25f + vw * 0.5f * t, vh * 0.28f), 0.7f)
                        }
                    }
                    // 3D point cloud (top-down X-Z projection)
                    for (pc in cameraSolve.pointCloud) {
                        val px = vw * 0.5f + pc.position.x * 5f
                        val py = vh * 0.85f - (pc.position.z / 18f) * vh * 0.72f
                        val col = if (pc.inlier) Color(0xFF2DD4BF) else Color(0xFFF59E0B)
                        drawCircle(col, 2f, Offset(px.coerceIn(2f, vw - 2f), py.coerceIn(2f, vh - 2f)))
                    }
                    // Camera path polyline
                    if (cameraSolve.cameraPath.size >= 2) {
                        val path = Path()
                        cameraSolve.cameraPath.forEachIndexed { idx, pose ->
                            val cx = (vw * 0.5f + pose.position.x * 8f).coerceIn(3f, vw - 3f)
                            val cy = (vh * 0.86f - pose.position.z * 6f).coerceIn(3f, vh - 3f)
                            if (idx == 0) path.moveTo(cx, cy) else path.lineTo(cx, cy)
                        }
                        drawPath(path, Color(0xFFF59E0B), style = Stroke(1.8f))
                    }
                }
            }
        }
    }
}

/**
 * Helper to resolve normalized point track position at a timestamp for particle follow-track binding.
 */
fun resolveTrackPositionAt(tracks: List<PointTrackModel>, trackId: String?, timeMs: Long): Point2D? {
    if (trackId == null) return null
    val tr = tracks.firstOrNull { it.id == trackId } ?: return null
    val sample = tr.samples.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }
    return if (sample != null) Point2D(sample.x, sample.y) else Point2D(tr.anchorX, tr.anchorY)
}
