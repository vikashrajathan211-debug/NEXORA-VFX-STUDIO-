package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.core.BlendModeType
import com.example.core.ParticleLayerModel
import com.example.core.ParticleSystemKind
import com.example.core.PointTrackModel
import com.example.engine.ParticleEngine
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Real-time GPU-accelerated Compose Canvas overlay for Particle, Fire, Smoke,
 * Rain, Snow, and Sparks/Electric Arc effects (Steps 26–30).
 * Deterministic with respect to timeMs so scrubbing & playback stay synced.
 */
@Composable
fun ParticlePreviewOverlay(
    layers: List<ParticleLayerModel>,
    selectedLayerId: String?,
    pointTracks: List<PointTrackModel>,
    timeMs: Long,
    interactiveEmitterDrag: Boolean,
    onMoveEmitter: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val curSelectedId by rememberUpdatedState(selectedLayerId)
    val curLayers by rememberUpdatedState(layers)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (interactiveEmitterDrag) {
                    Modifier.pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            val target = curLayers.firstOrNull { it.id == curSelectedId } ?: return@detectDragGestures
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nx = (change.position.x / w).coerceIn(0f, 1f)
                            val ny = (change.position.y / h).coerceIn(0f, 1f)
                            onMoveEmitter(target.id, nx, ny)
                            change.consume()
                        }
                    }
                } else Modifier
            )
    ) {
        val w = size.width
        val h = size.height
        val scaleFactor = min(w, h) / 480f

        for (layer in layers) {
            if (!layer.enabled || !layer.visible) continue
            val followPos = resolveTrackPositionAt(pointTracks, layer.followTrackId, timeMs)
            val startCol = Color(layer.colorStartHex)
            val endCol = Color(layer.colorEndHex)
            val blend = when (layer.blendMode) {
                BlendModeType.ADD -> BlendMode.Plus
                BlendModeType.SCREEN -> BlendMode.Screen
                BlendModeType.MULTIPLY -> BlendMode.Multiply
                else -> BlendMode.SrcOver
            }

            if (layer.kind == ParticleSystemKind.SMOKE) {
                val grid = ParticleEngine.simulateSmokeGrid(layer, timeMs, followPos)
                val cw = w / grid.width
                val ch = h / grid.height
                val cellRad = max(cw, ch) * 1.15f
                for (gy in 0 until grid.height) {
                    for (gx in 0 until grid.width) {
                        val d = grid.density[gy * grid.width + gx]
                        if (d < 0.045f) continue
                        val alpha = (d.coerceIn(0f, 1f) * layer.opacity * 0.72f).coerceIn(0f, 0.85f)
                        val t = (1f - gy.toFloat() / grid.height).coerceIn(0f, 1f)
                        val col = lerpComposeColor(startCol, endCol, t)
                        val center = Offset((gx + 0.5f) * cw, (gy + 0.5f) * ch)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(col.copy(alpha = alpha), Color.Transparent),
                                center = center,
                                radius = cellRad,
                            ),
                            radius = cellRad,
                            center = center,
                            blendMode = blend,
                        )
                    }
                }
            } else {
                val particles = ParticleEngine.simulateParticles(layer, timeMs, followPos)
                for (p in particles) {
                    val t = p.lifeT
                    val fade = if (layer.kind == ParticleSystemKind.RAIN || layer.kind == ParticleSystemKind.SNOW) {
                        (1f - t * 0.25f) * p.depth
                    } else {
                        sin((t * PI).toDouble()).toFloat().coerceIn(0f, 1f)
                    }
                    val alpha = (fade * layer.opacity).coerceIn(0f, 1f)
                    val col = lerpComposeColor(startCol, endCol, t)
                    val center = Offset(p.x * w, p.y * h)
                    val rad = (p.size * scaleFactor * (if (layer.kind == ParticleSystemKind.FIRE) (1.3f - t * 0.65f) else 1f)).coerceAtLeast(1f)

                    when (layer.kind) {
                        ParticleSystemKind.RAIN -> {
                            val sx = center.x - p.vx * layer.streakLength * w * 0.35f
                            val sy = center.y - p.vy * layer.streakLength * h * 0.35f
                            drawLine(
                                color = col.copy(alpha = alpha),
                                start = Offset(sx, sy),
                                end = center,
                                strokeWidth = max(1f, rad * 0.7f),
                                blendMode = blend,
                            )
                            if (layer.splashEnabled && p.bounced && p.splashProgress in 0f..0.98f) {
                                val sr = (4f + p.splashProgress * 12f) * scaleFactor
                                drawOval(
                                    color = col.copy(alpha = (1f - p.splashProgress) * alpha * 0.75f),
                                    topLeft = Offset(center.x - sr, center.y - sr * 0.28f),
                                    size = Size(sr * 2f, sr * 0.56f),
                                    style = Stroke(1f),
                                )
                            }
                        }
                        ParticleSystemKind.SPARKS -> {
                            val tx = center.x - p.vx * layer.trailLength * w * 1.4f
                            val ty = center.y - p.vy * layer.trailLength * h * 1.4f
                            drawLine(
                                color = col.copy(alpha = alpha),
                                start = Offset(tx, ty),
                                end = center,
                                strokeWidth = max(1.2f, rad * 0.85f),
                                blendMode = blend,
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = alpha), col.copy(alpha = alpha * 0.6f), Color.Transparent),
                                    center = center,
                                    radius = rad * (1.8f + layer.glowIntensity),
                                ),
                                radius = rad * (1.8f + layer.glowIntensity),
                                center = center,
                                blendMode = blend,
                            )
                        }
                        ParticleSystemKind.FIRE -> {
                            val fAlpha = (alpha * layer.flameIntensity).coerceIn(0f, 1f)
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(col.copy(alpha = fAlpha), col.copy(alpha = fAlpha * 0.35f), Color.Transparent),
                                    center = center,
                                    radius = rad * 1.9f,
                                ),
                                radius = rad * 1.9f,
                                center = center,
                                blendMode = blend,
                            )
                        }
                        else -> {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(col.copy(alpha = alpha), Color.Transparent),
                                    center = center,
                                    radius = rad * 1.5f,
                                ),
                                radius = rad * 1.5f,
                                center = center,
                                blendMode = blend,
                            )
                        }
                    }
                }

                // Electric arcs (Step 30)
                if (layer.kind == ParticleSystemKind.SPARKS && layer.electricArcCount > 0) {
                    val arcs = ParticleEngine.generateElectricArcs(layer, timeMs, followPos)
                    for (arc in arcs) {
                        val path = Path()
                        arc.points.forEachIndexed { idx, pt ->
                            if (idx == 0) path.moveTo(pt.x * w, pt.y * h) else path.lineTo(pt.x * w, pt.y * h)
                        }
                        drawPath(
                            path = path,
                            color = endCol.copy(alpha = (arc.intensity * 0.45f * layer.opacity).coerceIn(0f, 0.8f)),
                            style = Stroke(width = 6f * scaleFactor * layer.glowIntensity.coerceAtLeast(0.25f)),
                            blendMode = BlendMode.Plus,
                        )
                        drawPath(
                            path = path,
                            color = Color.White.copy(alpha = (arc.intensity * layer.opacity).coerceIn(0f, 1f)),
                            style = Stroke(width = 1.6f * scaleFactor),
                            blendMode = BlendMode.Plus,
                        )
                    }
                }
            }

            // Emitter gizmo when editing particles
            if (interactiveEmitterDrag && layer.id == selectedLayerId) {
                val ex = (followPos?.x ?: layer.emitterX) * w
                val ey = (followPos?.y ?: layer.emitterY) * h
                val gizmoCol = Color(layer.kind.accentHex)
                drawCircle(gizmoCol.copy(alpha = 0.25f), 11f, Offset(ex, ey))
                drawCircle(gizmoCol, 7f, Offset(ex, ey), style = Stroke(1.6f))
                drawLine(gizmoCol, Offset(ex - 12f, ey), Offset(ex + 12f, ey), 1.2f)
                drawLine(gizmoCol, Offset(ex, ey - 12f), Offset(ex, ey + 12f), 1.2f)
                if (layer.collisionEnabled) {
                    val cy = layer.collisionPlaneY * h
                    drawLine(gizmoCol.copy(0.45f), Offset(0f, cy), Offset(w, cy), 1f)
                }
            }
        }
    }
}

private fun lerpComposeColor(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = a.alpha + (b.alpha - a.alpha) * k,
    )
}
