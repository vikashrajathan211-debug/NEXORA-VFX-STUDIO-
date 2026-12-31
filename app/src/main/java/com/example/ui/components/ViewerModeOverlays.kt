package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.MaskModel
import com.example.core.MaskPoint
import com.example.core.MaskShapeType
import com.example.engine.PixelCompositorEngine
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme

@Composable
fun CheckerboardBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val tile = 14f
        val c1 = Color(0xFF262B34)
        val c2 = Color(0xFF1A1E25)
        var y = 0f
        var row = 0
        while (y < size.height) {
            var x = 0f
            var col = 0
            while (x < size.width) {
                drawRect(
                    color = if ((row + col) % 2 == 0) c1 else c2,
                    topLeft = Offset(x, y),
                    size = Size(tile, tile),
                )
                x += tile
                col++
            }
            y += tile
            row++
        }
    }
}

@Composable
fun MaskInteractiveOverlay(
    mask: MaskModel,
    timeMs: Long,
    onMovePoint: (Int, Float, Float) -> Unit,
    onAddPoint: (MaskPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    val evaluated = PixelCompositorEngine.evaluateMaskAt(mask, timeMs)
    val pts = evaluated.points
    val accent = Color(0xFFFB7185)

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(mask.id, mask.shapeType) {
                if (mask.shapeType == MaskShapeType.POLYGON || mask.shapeType == MaskShapeType.BEZIER) {
                    detectTapGestures { offset ->
                        if (size.width > 0 && size.height > 0) {
                            onAddPoint(
                                MaskPoint(
                                    x = (offset.x / size.width.toFloat()).coerceIn(0f, 1f),
                                    y = (offset.y / size.height.toFloat()).coerceIn(0f, 1f),
                                    inHandleX = -0.05f,
                                    outHandleX = 0.05f,
                                )
                            )
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val path = Path()
            when (mask.shapeType) {
                MaskShapeType.RECTANGLE -> if (pts.size >= 2) {
                    val minX = pts.minOf { it.x } * w
                    val maxX = pts.maxOf { it.x } * w
                    val minY = pts.minOf { it.y } * h
                    val maxY = pts.maxOf { it.y } * h
                    path.addRect(androidx.compose.ui.geometry.Rect(minX, minY, maxX, maxY))
                }
                MaskShapeType.ELLIPSE -> if (pts.size >= 2) {
                    val minX = pts.minOf { it.x } * w
                    val maxX = pts.maxOf { it.x } * w
                    val minY = pts.minOf { it.y } * h
                    val maxY = pts.maxOf { it.y } * h
                    path.addOval(androidx.compose.ui.geometry.Rect(minX, minY, maxX, maxY))
                }
                MaskShapeType.POLYGON, MaskShapeType.FREEHAND -> if (pts.size >= 2) {
                    path.moveTo(pts.first().x * w, pts.first().y * h)
                    for (i in 1 until pts.size) path.lineTo(pts[i].x * w, pts[i].y * h)
                    if (mask.closed) path.close()
                }
                MaskShapeType.BEZIER -> if (pts.size >= 2) {
                    path.moveTo(pts.first().x * w, pts.first().y * h)
                    for (i in 0 until pts.size) {
                        val curr = pts[i]
                        val next = pts[(i + 1) % pts.size]
                        if (i == pts.lastIndex && !mask.closed) break
                        path.cubicTo(
                            (curr.x + curr.outHandleX) * w, (curr.y + curr.outHandleY) * h,
                            (next.x + next.inHandleX) * w, (next.y + next.inHandleY) * h,
                            next.x * w, next.y * h,
                        )
                    }
                    if (mask.closed) path.close()
                }
            }
            drawPath(path, accent.copy(alpha = 0.9f), style = Stroke(width = 2f))

            // Draw control points & Bezier tangent handles
            pts.forEachIndexed { idx, p ->
                val px = (p.x + evaluated.trackedOffsetX) * w
                val py = (p.y + evaluated.trackedOffsetY) * h
                if (mask.shapeType == MaskShapeType.BEZIER) {
                    val inX = px + p.inHandleX * w
                    val inY = py + p.inHandleY * h
                    val outX = px + p.outHandleX * w
                    val outY = py + p.outHandleY * h
                    drawLine(Color.White.copy(alpha = 0.45f), Offset(inX, inY), Offset(outX, outY), 1f)
                    drawCircle(Color(0xFF00C8F0), radius = 3.5f, center = Offset(inX, inY))
                    drawCircle(Color(0xFF00C8F0), radius = 3.5f, center = Offset(outX, outY))
                }
                drawCircle(Color(0xFF13161B), radius = 7f, center = Offset(px, py))
                drawCircle(accent, radius = 5f, center = Offset(px, py))
            }
        }

        // Draggable invisible touch handles over each control point
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val cw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val ch = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            pts.forEachIndexed { idx, p ->
                val xDp = with(androidx.compose.ui.platform.LocalDensity.current) { ((p.x + evaluated.trackedOffsetX) * cw).toDp() }
                val yDp = with(androidx.compose.ui.platform.LocalDensity.current) { ((p.y + evaluated.trackedOffsetY) * ch).toDp() }
                Box(
                    modifier = Modifier
                        .offset(x = xDp - 14.dp, y = yDp - 14.dp)
                        .size(28.dp)
                        .pointerInput(mask.id, idx, cw, ch) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val nx = (p.x + drag.x / cw).coerceIn(0f, 1f)
                                val ny = (p.y + drag.y / ch).coerceIn(0f, 1f)
                                onMovePoint(idx, nx, ny)
                            }
                        }
                )
            }
        }
    }
}

@Composable
fun BeforeAfterSplitHandle(
    splitFraction: Float,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val xDp = with(androidx.compose.ui.platform.LocalDensity.current) { (splitFraction * cw).toDp() }
        Box(
            modifier = Modifier
                .offset(x = xDp - 12.dp)
                .width(24.dp)
                .fillMaxSize()
                .pointerInput(cw) {
                    detectHorizontalDragGestures { change, drag ->
                        change.consume()
                        onSplitChange((splitFraction + drag / cw).coerceIn(0.05f, 0.95f))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.width(2.dp).fillMaxSize().background(c.playhead))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(c.elevated)
                    .border(1.5.dp, c.playhead, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("↔", color = c.playhead, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "BEFORE",
            color = c.audio,
            style = MonoTextStyles.micro,
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).background(c.void.copy(alpha = 0.7f), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
        Text(
            "AFTER",
            color = c.live,
            style = MonoTextStyles.micro,
            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(c.void.copy(alpha = 0.7f), RoundedCornerShape(2.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

@Composable
fun TrackerAnchorReticle(
    anchorX: Float,
    anchorY: Float,
    confidence: Float?,
    onMoveAnchor: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = StudioTheme.colors
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val cw = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val ch = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val xDp = with(androidx.compose.ui.platform.LocalDensity.current) { (anchorX * cw).toDp() }
        val yDp = with(androidx.compose.ui.platform.LocalDensity.current) { (anchorY * ch).toDp() }
        val tint = if ((confidence ?: 1f) >= 0.6f) c.live else c.audio
        Box(
            modifier = Modifier
                .offset(x = xDp - 18.dp, y = yDp - 18.dp)
                .size(36.dp)
                .border(1.5.dp, tint, RoundedCornerShape(2.dp))
                .pointerInput(cw, ch) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onMoveAnchor((anchorX + drag.x / cw).coerceIn(0.05f, 0.95f), (anchorY + drag.y / ch).coerceIn(0.05f, 0.95f))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(4.dp).background(tint, CircleShape))
        }
    }
}
