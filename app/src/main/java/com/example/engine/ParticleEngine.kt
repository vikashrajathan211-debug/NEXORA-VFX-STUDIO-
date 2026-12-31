package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.core.BlendModeType
import com.example.core.EmitterShape
import com.example.core.ParticleLayerModel
import com.example.core.ParticleSystemKind
import com.example.core.Point2D
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Deterministic simulated particle state (Steps 26–30).
 * Pure data so simulation math is 100% unit-testable on the JVM.
 */
data class SimParticle(
    val id: Int,
    val x: Float,
    val y: Float,
    val prevX: Float,
    val prevY: Float,
    val vx: Float,
    val vy: Float,
    val age: Float,
    val lifetime: Float,
    val size: Float,
    val depth: Float,
    val bounced: Boolean,
    val splashProgress: Float,
) {
    val lifeT: Float get() = (age / lifetime.coerceAtLeast(0.05f)).coerceIn(0f, 1f)
}

data class ElectricArcSegment(
    val points: List<Point2D>,
    val intensity: Float,
)

/**
 * Mobile-optimized 2D density & velocity advection grid for Smoke FX (Step 28).
 * NOTE: This is a lightweight real-time 2D Eulerian advection/dissipation grid
 * tailored for Android memory budgets — NOT a full 3D Navier-Stokes fluid solver.
 */
class SmokeAdvectionGrid(val width: Int, val height: Int) {
    var density = FloatArray(width * height)
        private set
    private var nextDensity = FloatArray(width * height)

    fun clear() {
        density.fill(0f)
        nextDensity.fill(0f)
    }

    fun inject(normX: Float, normY: Float, radiusCells: Float, amount: Float) {
        val cx = normX * width
        val cy = normY * height
        val r = radiusCells.coerceAtLeast(1f)
        val x0 = max(0, (cx - r).toInt())
        val x1 = min(width - 1, (cx + r).toInt())
        val y0 = max(0, (cy - r).toInt())
        val y1 = min(height - 1, (cy + r).toInt())
        for (y in y0..y1) {
            for (x in x0..x1) {
                val d = hypot(x - cx, y - cy)
                if (d <= r) {
                    val falloff = 1f - (d / r)
                    val idx = y * width + x
                    density[idx] = (density[idx] + amount * falloff * falloff).coerceIn(0f, 1.5f)
                }
            }
        }
    }

    fun step(dt: Float, windX: Float, buoyancyY: Float, turbulence: Float, dissipation: Float, timeSec: Float) {
        val decay = (1f - dissipation.coerceIn(0.02f, 0.95f) * dt).coerceIn(0.2f, 0.995f)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val nx = x.toFloat() / width
                val ny = y.toFloat() / height
                val curlX = sin((ny * 9f + timeSec * 1.4f).toDouble()).toFloat() * turbulence * 0.45f
                val curlY = cos((nx * 8f - timeSec * 1.1f).toDouble()).toFloat() * turbulence * 0.25f
                val vx = (windX + curlX) * width * dt
                val vy = (buoyancyY + curlY) * height * dt

                val srcX = (x - vx).coerceIn(0f, (width - 1).toFloat())
                val srcY = (y - vy).coerceIn(0f, (height - 1).toFloat())
                val x0 = srcX.toInt()
                val y0 = srcY.toInt()
                val x1 = min(x0 + 1, width - 1)
                val y1 = min(y0 + 1, height - 1)
                val fx = srcX - x0
                val fy = srcY - y0

                val v00 = density[y0 * width + x0]
                val v10 = density[y0 * width + x1]
                val v01 = density[y1 * width + x0]
                val v11 = density[y1 * width + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                nextDensity[y * width + x] = ((top + (bot - top) * fy) * decay).coerceIn(0f, 1.5f)
            }
        }
        val tmp = density
        density = nextDensity
        nextDensity = tmp
    }
}

/**
 * Deterministic Particle & Procedural VFX Engine (Steps 26–30).
 * Reproduces exact particle positions, collisions, smoke advection, rain/snow parallax,
 * fire turbulence, and electric arcs for any timeline timestamp.
 */
object ParticleEngine {

    /**
     * Evaluates all active particles of a ParticleLayerModel at timeline timestamp timeMs.
     * Supports deterministic scrubbing because every particle's birth offset and initial
     * velocity derive purely from layer.seed and particle index.
     */
    fun simulateParticles(
        layer: ParticleLayerModel,
        timeMs: Long,
        emitterOverride: Point2D? = null,
    ): List<SimParticle> {
        if (!layer.enabled || !layer.visible) return emptyList()
        if (timeMs < layer.startTimeMs || timeMs > layer.endTimeMs) return emptyList()

        val elapsedSec = ((timeMs - layer.startTimeMs).coerceAtLeast(0L)) / 1000f
        val count = (layer.particleCount * layer.quality.countScale).roundToInt().coerceIn(8, 360)
        val rng = Random(layer.seed)
        val ex = emitterOverride?.x ?: layer.emitterX
        val ey = emitterOverride?.y ?: layer.emitterY
        val baseDirRad = Math.toRadians(layer.directionDeg.toDouble())
        val spreadRad = Math.toRadians(layer.spreadDeg.toDouble())
        val baseLife = layer.lifetimeSec.coerceIn(0.2f, 10f)
        val simDt = 1f / 30f

        val result = ArrayList<SimParticle>(count)
        for (i in 0 until count) {
            val phase = rng.nextFloat() * baseLife
            val lifeVar = baseLife * (0.65f + rng.nextFloat() * 0.7f)
            val age = (elapsedSec + phase) % lifeVar
            val depth = if (layer.kind == ParticleSystemKind.RAIN || layer.kind == ParticleSystemKind.SNOW) {
                (0.35f + rng.nextFloat() * 0.65f * layer.weatherDepth).coerceIn(0.25f, 1f)
            } else {
                0.7f + rng.nextFloat() * 0.3f
            }

            // Spawn offset from emitter shape
            val ox: Float
            val oy: Float
            when (layer.emitterShape) {
                EmitterShape.POINT -> { ox = 0f; oy = 0f }
                EmitterShape.LINE -> {
                    ox = (rng.nextFloat() - 0.5f) * layer.emitterWidth
                    oy = 0f
                }
                EmitterShape.CIRCLE -> {
                    val ang = rng.nextFloat() * 2f * PI.toFloat()
                    val rad = sqrt(rng.nextFloat()) * layer.emitterWidth * 0.5f
                    ox = cos(ang) * rad
                    oy = sin(ang) * rad * 0.65f
                }
                EmitterShape.BOX -> {
                    ox = (rng.nextFloat() - 0.5f) * layer.emitterWidth
                    oy = (rng.nextFloat() - 0.5f) * layer.emitterHeight
                }
            }

            val angle = baseDirRad + (rng.nextFloat() - 0.5f) * spreadRad
            val spd = layer.speed * (0.6f + rng.nextFloat() * 0.8f) * depth
            val initVx = (cos(angle) * spd).toFloat()
            val initVy = (sin(angle) * spd).toFloat()
            val sizeMul = 1f - layer.sizeRandomness * 0.5f + rng.nextFloat() * layer.sizeRandomness
            val size = (layer.sizePx * sizeMul * depth).coerceAtLeast(1f)
            val turbSeed = rng.nextFloat() * 100f

            // Integrate deterministically across particle age (fixed small steps for accurate bounce)
            var px = ex + ox
            var py = ey + oy
            var prevX = px
            var prevY = py
            var vx = initVx
            var vy = initVy
            var bounced = false
            var splashProgress = -1f

            val steps = (age / simDt).toInt().coerceIn(0, 60)
            val actualDt = if (steps > 0) age / steps else 0f
            for (s in 0 until steps) {
                prevX = px
                prevY = py
                val tLocal = s * actualDt
                val turbX = if (layer.turbulence > 0f) {
                    sin((tLocal * 6.5f + turbSeed).toDouble()).toFloat() * layer.turbulence * 0.35f
                } else 0f
                val turbY = if (layer.turbulence > 0f) {
                    cos((tLocal * 5.2f + turbSeed * 1.3f).toDouble()).toFloat() * layer.turbulence * 0.22f
                } else 0f

                val drag = (1f - layer.damping.coerceIn(0f, 0.8f) * actualDt).coerceIn(0.4f, 1f)
                vx = (vx + (layer.gravityX + layer.windX + turbX) * actualDt) * drag
                vy = (vy + (layer.gravityY + layer.windY + turbY) * actualDt) * drag
                px += vx * actualDt
                py += vy * actualDt

                if (layer.collisionEnabled && py >= layer.collisionPlaneY) {
                    py = layer.collisionPlaneY
                    if (!bounced) {
                        bounced = true
                        splashProgress = 0f
                    }
                    vy = -abs(vy) * layer.collisionBounce.coerceIn(0f, 0.95f)
                    vx *= 0.82f
                } else if (bounced && splashProgress >= 0f) {
                    splashProgress = (splashProgress + actualDt * 2.8f).coerceAtMost(1f)
                }
            }

            result.add(
                SimParticle(
                    id = i,
                    x = px,
                    y = py,
                    prevX = prevX,
                    prevY = prevY,
                    vx = vx,
                    vy = vy,
                    age = age,
                    lifetime = lifeVar,
                    size = size,
                    depth = depth,
                    bounced = bounced,
                    splashProgress = splashProgress,
                )
            )
        }
        return result
    }

    /**
     * Generates a mobile-budget 2D advection smoke density grid evaluated at timeMs.
     */
    fun simulateSmokeGrid(layer: ParticleLayerModel, timeMs: Long, emitterOverride: Point2D? = null): SmokeAdvectionGrid {
        val grid = SmokeAdvectionGrid(layer.quality.gridW, layer.quality.gridH)
        if (!layer.enabled || !layer.visible) return grid
        val ex = emitterOverride?.x ?: layer.emitterX
        val ey = emitterOverride?.y ?: layer.emitterY
        val elapsedSec = ((timeMs - layer.startTimeMs).coerceAtLeast(0L) / 1000f)
        val simWindow = min(elapsedSec, 2.2f)
        val steps = 22
        val dt = (simWindow / steps).coerceIn(0.03f, 0.12f)
        val buoyancy = min(-0.08f, layer.gravityY - 0.16f)
        for (s in 0 until steps) {
            val tSec = elapsedSec - simWindow + s * dt
            val wobble = sin((tSec * 2.6f + layer.seed).toDouble()).toFloat() * layer.emitterWidth * 0.25f
            grid.inject(ex + wobble, ey, max(1.8f, layer.emitterWidth * grid.width * 0.45f), layer.smokeDensity * 0.24f)
            grid.step(dt, layer.windX * 1.4f, buoyancy, layer.turbulence, layer.smokeDissipation, tSec)
        }
        return grid
    }

    /**
     * Generates deterministic midpoint-displacement electric arc polylines (Step 30).
     */
    fun generateElectricArcs(layer: ParticleLayerModel, timeMs: Long, emitterOverride: Point2D? = null): List<ElectricArcSegment> {
        if (!layer.enabled || !layer.visible || layer.electricArcCount <= 0) return emptyList()
        val ex = emitterOverride?.x ?: layer.emitterX
        val ey = emitterOverride?.y ?: layer.emitterY
        val frameBucket = (timeMs / 65L).toInt()
        val rng = Random(layer.seed * 31 + frameBucket * 97)
        val arcs = mutableListOf<ElectricArcSegment>()
        val arcLen = (0.14f + layer.speed * 0.22f).coerceIn(0.10f, 0.45f)

        for (a in 0 until layer.electricArcCount.coerceIn(1, 8)) {
            val ang = Math.toRadians((layer.directionDeg + (rng.nextFloat() - 0.5f) * layer.spreadDeg).toDouble())
            val endX = (ex + cos(ang).toFloat() * arcLen * (0.6f + rng.nextFloat() * 0.7f)).coerceIn(0.02f, 0.98f)
            val endY = (ey + sin(ang).toFloat() * arcLen * (0.6f + rng.nextFloat() * 0.7f)).coerceIn(0.02f, 0.98f)
            var pts = listOf(Point2D(ex, ey), Point2D(endX, endY))
            var disp = layer.electricArcJitter.coerceIn(0.05f, 1f) * 0.085f
            repeat(3) {
                val next = mutableListOf<Point2D>()
                for (i in 0 until pts.size - 1) {
                    val p0 = pts[i]
                    val p1 = pts[i + 1]
                    next.add(p0)
                    val mx = (p0.x + p1.x) * 0.5f + (rng.nextFloat() - 0.5f) * disp
                    val my = (p0.y + p1.y) * 0.5f + (rng.nextFloat() - 0.5f) * disp
                    next.add(Point2D(mx, my))
                }
                next.add(pts.last())
                pts = next
                disp *= 0.52f
            }
            arcs.add(ElectricArcSegment(pts, intensity = 0.55f + rng.nextFloat() * 0.45f))
        }
        return arcs
    }

    /**
     * Procedural vertical/horizontal sinusoidal heat distortion ripple over a Bitmap (Step 27).
     */
    fun applyHeatDistortion(
        src: Bitmap,
        centerXNorm: Float,
        centerYNorm: Float,
        intensity: Float,
        timeMs: Long,
    ): Bitmap {
        val strength = intensity.coerceIn(0f, 1f)
        if (strength < 0.03f) return src.copy(Bitmap.Config.ARGB_8888, false)
        val w = src.width
        val h = src.height
        val srcPx = IntArray(w * h)
        val dstPx = IntArray(w * h)
        src.getPixels(srcPx, 0, w, 0, 0, w, h)
        val phase = (timeMs / 1000f) * 9f
        val maxShift = (strength * 8f).coerceAtMost(10f)

        for (y in 0 until h) {
            val ny = y.toFloat() / h
            val aboveFlame = ((centerYNorm - ny) / 0.55f).coerceIn(0f, 1f)
            val verticalFalloff = if (ny <= centerYNorm) 1f - abs(aboveFlame - 0.3f) * 0.8f else 0f
            val wave = sin((ny * 28f - phase).toDouble()).toFloat() * maxShift * verticalFalloff.coerceIn(0f, 1f)
            for (x in 0 until w) {
                val nx = x.toFloat() / w
                val dxNorm = abs(nx - centerXNorm)
                val horizFalloff = (1f - (dxNorm / 0.28f)).coerceIn(0f, 1f)
                val sx = (x + (wave * horizFalloff).roundToInt()).coerceIn(0, w - 1)
                dstPx[y * w + x] = srcPx[y * w + sx]
            }
        }
        return Bitmap.createBitmap(dstPx, w, h, Bitmap.Config.ARGB_8888)
    }

    // ─── ANDROID BITMAP RENDERER (INTEGRATES WITH RENDER ENGINE) ─────

    fun renderParticleLayersToBitmap(
        layers: List<ParticleLayerModel>,
        timeMs: Long,
        outW: Int,
        outH: Int,
        emitterOverrides: Map<String, Point2D> = emptyMap(),
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (layer in layers) {
            if (!layer.enabled || !layer.visible) continue
            renderLayerToAndroidCanvas(canvas, layer, timeMs, outW.toFloat(), outH.toFloat(), emitterOverrides[layer.id], paint)
        }
        return bmp
    }

    fun renderLayerToAndroidCanvas(
        canvas: Canvas,
        layer: ParticleLayerModel,
        timeMs: Long,
        w: Float,
        h: Float,
        emitterOverride: Point2D?,
        paint: Paint,
    ) {
        val mode = when (layer.blendMode) {
            BlendModeType.ADD -> PorterDuff.Mode.ADD
            BlendModeType.SCREEN -> PorterDuff.Mode.SCREEN
            BlendModeType.MULTIPLY -> PorterDuff.Mode.MULTIPLY
            else -> PorterDuff.Mode.SRC_OVER
        }
        paint.xfermode = PorterDuffXfermode(mode)
        paint.style = Paint.Style.FILL

        val startC = layer.colorStartHex.toInt()
        val endC = layer.colorEndHex.toInt()
        val scaleFactor = min(w, h) / 480f

        if (layer.kind == ParticleSystemKind.SMOKE) {
            val grid = simulateSmokeGrid(layer, timeMs, emitterOverride)
            val cw = w / grid.width
            val ch = h / grid.height
            for (gy in 0 until grid.height) {
                for (gx in 0 until grid.width) {
                    val d = grid.density[gy * grid.width + gx]
                    if (d < 0.04f) continue
                    val alpha = (d.coerceIn(0f, 1f) * layer.opacity * 200f).toInt().coerceIn(0, 220)
                    val t = (1f - gy.toFloat() / grid.height).coerceIn(0f, 1f)
                    val col = lerpColor(startC, endC, t)
                    paint.shader = RadialGradient(
                        (gx + 0.5f) * cw, (gy + 0.5f) * ch, max(cw, ch) * 1.15f,
                        Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col)),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle((gx + 0.5f) * cw, (gy + 0.5f) * ch, max(cw, ch) * 1.15f, paint)
                }
            }
            paint.shader = null
            paint.xfermode = null
            return
        }

        val particles = simulateParticles(layer, timeMs, emitterOverride)
        for (p in particles) {
            val t = p.lifeT
            val fade = if (layer.kind == ParticleSystemKind.RAIN || layer.kind == ParticleSystemKind.SNOW) {
                (1f - t * 0.25f) * p.depth
            } else {
                sin((t * PI).toDouble()).toFloat().coerceIn(0f, 1f)
            }
            val alpha = (fade * layer.opacity * 255f).toInt().coerceIn(0, 255)
            val col = lerpColor(startC, endC, t)
            val x = p.x * w
            val y = p.y * h
            val rad = (p.size * scaleFactor * (if (layer.kind == ParticleSystemKind.FIRE) (1.25f - t * 0.7f) else 1f)).coerceAtLeast(1f)

            when (layer.kind) {
                ParticleSystemKind.RAIN -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1f, rad * 0.7f)
                    paint.shader = null
                    paint.color = Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col))
                    val sx = x - p.vx * layer.streakLength * w * 0.35f
                    val sy = y - p.vy * layer.streakLength * h * 0.35f
                    canvas.drawLine(sx, sy, x, y, paint)
                    if (layer.splashEnabled && p.bounced && p.splashProgress in 0f..0.98f) {
                        val sr = (4f + p.splashProgress * 12f) * scaleFactor
                        paint.strokeWidth = 1f
                        paint.alpha = ((1f - p.splashProgress) * alpha * 0.7f).toInt()
                        canvas.drawOval(x - sr, y - sr * 0.28f, x + sr, y + sr * 0.28f, paint)
                    }
                    paint.style = Paint.Style.FILL
                }
                ParticleSystemKind.SPARKS -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = max(1.2f, rad * 0.85f)
                    paint.shader = null
                    paint.color = Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col))
                    val tx = x - p.vx * layer.trailLength * w * 1.4f
                    val ty = y - p.vy * layer.trailLength * h * 1.4f
                    canvas.drawLine(tx, ty, x, y, paint)
                    paint.style = Paint.Style.FILL
                    canvas.drawCircle(x, y, rad, paint)
                }
                ParticleSystemKind.FIRE -> {
                    val fAlpha = (alpha * layer.flameIntensity).toInt().coerceIn(0, 255)
                    paint.shader = RadialGradient(
                        x, y, rad * 1.8f,
                        Color.argb(fAlpha, Color.red(col), Color.green(col), Color.blue(col)),
                        Color.TRANSPARENT,
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(x, y, rad * 1.8f, paint)
                }
                else -> {
                    paint.shader = RadialGradient(
                        x, y, rad * 1.4f,
                        Color.argb(alpha, Color.red(col), Color.green(col), Color.blue(col)),
                        Color.argb(0, Color.red(col), Color.green(col), Color.blue(col)),
                        Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(x, y, rad * 1.4f, paint)
                }
            }
        }

        if (layer.kind == ParticleSystemKind.SPARKS && layer.electricArcCount > 0) {
            val arcs = generateElectricArcs(layer, timeMs, emitterOverride)
            paint.style = Paint.Style.STROKE
            paint.shader = null
            for (arc in arcs) {
                val path = Path()
                arc.points.forEachIndexed { idx, pt ->
                    if (idx == 0) path.moveTo(pt.x * w, pt.y * h) else path.lineTo(pt.x * w, pt.y * h)
                }
                // Glow halo
                paint.strokeWidth = 6f * scaleFactor * layer.glowIntensity.coerceAtLeast(0.2f)
                paint.color = Color.argb((arc.intensity * 100 * layer.opacity).toInt().coerceIn(0, 180), Color.red(endC), Color.green(endC), Color.blue(endC))
                canvas.drawPath(path, paint)
                // Bright core
                paint.strokeWidth = 1.8f * scaleFactor
                paint.color = Color.argb((arc.intensity * 255 * layer.opacity).toInt().coerceIn(0, 255), 255, 255, 255)
                canvas.drawPath(path, paint)
            }
        }

        paint.shader = null
        paint.xfermode = null
    }

    fun lerpColor(c0: Int, c1: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(c0) + (Color.red(c1) - Color.red(c0)) * k).roundToInt().coerceIn(0, 255)
        val g = (Color.green(c0) + (Color.green(c1) - Color.green(c0)) * k).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(c0) + (Color.blue(c1) - Color.blue(c0)) * k).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
