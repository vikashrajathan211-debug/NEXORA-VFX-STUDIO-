package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.core.DestructionSimModel
import com.example.core.EnvironmentFxModel
import com.example.core.FluidSimModel
import com.example.core.RigidBodyModel
import com.example.core.RigidShapeType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Step 31: 1D-column / shallow-water heightfield fluid simulation.
 * Mobile-optimized real wave propagation, viscosity damping, flow drift, and splash drops
 * (clearly distinguished from full 3D FLIP/PIC CFD fluid simulation).
 */
class FluidHeightfield(val columns: Int) {
    val heights = FloatArray(columns)
    val velocities = FloatArray(columns)

    fun addSplash(normX: Float, strength: Float, radiusCols: Int = 3) {
        val center = (normX.coerceIn(0f, 1f) * (columns - 1)).toInt()
        for (i in -radiusCols..radiusCols) {
            val idx = center + i
            if (idx in 0 until columns) {
                val falloff = 1f - abs(i).toFloat() / (radiusCols + 1)
                velocities[idx] -= strength * falloff
            }
        }
    }

    fun step(dt: Float, waveSpeed: Float, viscosity: Float, gravity: Float) {
        val tension = (waveSpeed * 18f).coerceIn(1f, 28f)
        val damping = (1f - (viscosity.coerceIn(0.02f, 0.95f) * 2.2f * dt)).coerceIn(0.55f, 0.995f)
        val accel = FloatArray(columns)
        for (i in 0 until columns) {
            val left = if (i > 0) heights[i - 1] else heights[i]
            val right = if (i < columns - 1) heights[i + 1] else heights[i]
            val restoring = -heights[i] * gravity * 6f
            accel[i] = (left + right - 2f * heights[i]) * tension + restoring
        }
        for (i in 0 until columns) {
            velocities[i] = (velocities[i] + accel[i] * dt) * damping
            heights[i] = (heights[i] + velocities[i] * dt).coerceIn(-0.22f, 0.22f)
        }
    }
}

data class RigidBodyState(
    val id: String,
    val name: String,
    val shape: RigidShapeType,
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val sizeNorm: Float,
    val rotationDeg: Float,
    val angularVelDeg: Float,
    val colorHex: Long,
)

data class FractureShard(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float,
    val alpha: Float,
    val seed: Int,
)

object PhysicsAndFluidEngine {

    // ─── STEP 31: DETERMINISTIC FLUID WAVE & SPLASH ──────────────────

    fun evaluateFluidAt(fluid: FluidSimModel, timeMs: Long): FluidHeightfield {
        val cols = fluid.resolutionPreset.gridW.coerceIn(18, 64)
        val field = FluidHeightfield(cols)
        if (!fluid.enabled) return field
        val tSec = (timeMs.coerceAtLeast(0L) / 1000f).coerceAtMost(8f)
        val steps = 32
        val dt = 0.032f
        val rng = Random(42)
        for (s in 0 until steps) {
            val simT = tSec - (steps - s) * dt
            if (simT >= 0f && s % 9 == 0) {
                val dropX = ((0.2f + (s * 0.27f + simT * fluid.flowX * 2f) % 0.6f)).coerceIn(0.1f, 0.9f)
                field.addSplash(dropX, fluid.splashStrength * 0.14f * (0.6f + rng.nextFloat() * 0.6f), 2)
            }
            field.step(dt, fluid.waveSpeed, fluid.viscosity, fluid.gravity)
        }
        // Superimpose directional travelling wave ripple
        for (i in 0 until cols) {
            val nx = i.toFloat() / (cols - 1)
            val wave = sin((nx * 14f - tSec * (2.5f + fluid.flowX * 6f)).toDouble()).toFloat() * 0.015f * fluid.density
            field.heights[i] = (field.heights[i] + wave).coerceIn(-0.22f, 0.22f)
        }
        return field
    }

    // ─── STEP 32: RIGID BODY 2D PHYSICS (GRAVITY/BOUNCE/COLLISION) ────

    fun simulateRigidBodiesAt(bodies: List<RigidBodyModel>, timeMs: Long): List<RigidBodyState> {
        val active = bodies.filter { it.enabled }
        if (active.isEmpty()) return emptyList()
        val elapsedSec = (timeMs.coerceAtLeast(0L) / 1000f).coerceAtMost(12f)
        val dt = 1f / 30f
        val steps = (elapsedSec / dt).toInt().coerceIn(0, 360)

        data class MutableBody(
            val model: RigidBodyModel,
            var x: Float, var y: Float,
            var vx: Float, var vy: Float,
            var rot: Float, var angVel: Float,
        )

        val sim = active.map {
            MutableBody(it, it.startX, it.startY, it.velX, it.velY, it.rotationDeg, it.angularVelDeg)
        }

        for (step in 0 until steps) {
            for (b in sim) {
                b.vy += b.model.gravity * dt
                b.x += b.vx * dt
                b.y += b.vy * dt
                b.rot += b.angVel * dt

                val half = b.model.sizeNorm * 0.5f
                if (b.y + half >= b.model.floorY) {
                    b.y = b.model.floorY - half
                    if (b.vy > 0f) {
                        b.vy = -b.vy * b.model.restitution.coerceIn(0f, 0.95f)
                        if (abs(b.vy) < 0.025f) b.vy = 0f
                    }
                    b.vx *= (1f - b.model.friction.coerceIn(0f, 0.9f) * dt * 4f).coerceIn(0.4f, 1f)
                    b.angVel *= (1f - b.model.friction.coerceIn(0f, 0.9f) * dt * 3f).coerceIn(0.5f, 1f)
                }
                if (b.x - half < 0.02f) { b.x = 0.02f + half; b.vx = abs(b.vx) * 0.8f }
                if (b.x + half > 0.98f) { b.x = 0.98f - half; b.vx = -abs(b.vx) * 0.8f }
            }

            // Pairwise elastic collision resolution
            for (i in 0 until sim.size) {
                for (j in i + 1 until sim.size) {
                    val a = sim[i]
                    val b = sim[j]
                    val dx = b.x - a.x
                    val dy = b.y - a.y
                    val dist = kotlin.math.hypot(dx, dy)
                    val minDist = (a.model.sizeNorm + b.model.sizeNorm) * 0.5f
                    if (dist > 1e-4f && dist < minDist) {
                        val nx = dx / dist
                        val ny = dy / dist
                        val overlap = (minDist - dist) * 0.5f
                        a.x -= nx * overlap; a.y -= ny * overlap
                        b.x += nx * overlap; b.y += ny * overlap

                        val rvx = b.vx - a.vx
                        val rvy = b.vy - a.vy
                        val velAlongNormal = rvx * nx + rvy * ny
                        if (velAlongNormal < 0f) {
                            val e = min(a.model.restitution, b.model.restitution)
                            val invMa = 1f / a.model.mass.coerceAtLeast(0.1f)
                            val invMb = 1f / b.model.mass.coerceAtLeast(0.1f)
                            val jImp = -(1f + e) * velAlongNormal / (invMa + invMb)
                            a.vx -= jImp * invMa * nx; a.vy -= jImp * invMa * ny
                            b.vx += jImp * invMb * nx; b.vy += jImp * invMb * ny
                        }
                    }
                }
            }
        }

        return sim.map {
            RigidBodyState(
                id = it.model.id, name = it.model.name, shape = it.model.shape,
                x = it.x, y = it.y, vx = it.vx, vy = it.vy,
                sizeNorm = it.model.sizeNorm, rotationDeg = it.rot, angularVelDeg = it.angVel,
                colorHex = it.model.colorHex,
            )
        }
    }

    // ─── STEPS 33 & 34: DESTRUCTION, FRACTURE & DEBRIS ───────────────

    fun generateFractureFragments(model: DestructionSimModel, timeMs: Long): List<FractureShard> {
        if (!model.enabled) return emptyList()
        val count = model.fragmentCount.coerceIn(4, 48)
        val cols = kotlin.math.sqrt(count.toFloat()).toInt().coerceAtLeast(2)
        val rows = max(2, (count + cols - 1) / cols)
        val cellW = model.widthNorm / cols
        val cellH = model.heightNorm / rows
        val dtSec = ((timeMs - model.triggerTimeMs).toFloat() / 1000f).coerceAtLeast(0f)
        val rng = Random(model.seed)
        val shards = mutableListOf<FractureShard>()

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (shards.size >= count) break
                val startX = model.centerX - model.widthNorm * 0.5f + (c + 0.5f) * cellW
                val startY = model.centerY - model.heightNorm * 0.5f + (r + 0.5f) * cellH
                val dx = startX - model.centerX
                val dy = startY - model.centerY
                val dist = kotlin.math.hypot(dx, dy).coerceAtLeast(0.015f)
                val impulse = model.explosionImpulse * (1.15f - min(0.8f, model.strength * 0.5f)) * (0.65f + rng.nextFloat() * 0.85f)
                val vx = (dx / dist) * impulse * 0.65f + (rng.nextFloat() - 0.5f) * 0.14f
                val vy = (dy / dist) * impulse * 0.65f - 0.22f * model.explosionImpulse
                val spin = (rng.nextFloat() - 0.5f) * 340f

                if (dtSec <= 0f) {
                    shards.add(FractureShard(startX, startY, 0f, 0f, cellW * model.debrisSizeScale, cellH * model.debrisSizeScale, 0f, 1f, rng.nextInt()))
                } else {
                    var px = startX
                    var py = startY
                    var curVx = vx
                    var curVy = vy
                    val stepDt = 1f / 30f
                    val maxT = min(dtSec, model.lifetimeSec.coerceAtLeast(0.4f))
                    val steps = (maxT / stepDt).toInt().coerceIn(1, 180)
                    val actDt = maxT / steps
                    for (s in 0 until steps) {
                        curVy += model.gravity * actDt
                        px += curVx * actDt
                        py += curVy * actDt
                        if (py >= 0.90f) {
                            py = 0.90f
                            curVy = -abs(curVy) * model.bounce.coerceIn(0f, 0.9f)
                            curVx *= 0.82f
                        }
                    }
                    val alpha = (1f - (dtSec / model.lifetimeSec.coerceAtLeast(0.4f))).coerceIn(0f, 1f)
                    if (alpha > 0.02f) {
                        shards.add(
                            FractureShard(
                                px, py, curVx, curVy,
                                cellW * model.debrisSizeScale,
                                cellH * model.debrisSizeScale,
                                spin * maxT,
                                alpha,
                                rng.nextInt(),
                            )
                        )
                    }
                }
            }
        }
        return shards
    }

    // ─── RENDER ALL SIM / PHYSICS / ENVIRONMENT TO ANDROID CANVAS ────

    fun renderAllToBitmap(
        fluid: FluidSimModel,
        rigidBodies: List<RigidBodyModel>,
        destruction: DestructionSimModel,
        env: EnvironmentFxModel,
        timeMs: Long,
        outW: Int,
        outH: Int,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val w = outW.toFloat()
        val h = outH.toFloat()

        // Step 35: Procedural clouds, fog, haze, and dust
        if (env.enabled) {
            val tSec = timeMs / 1000f
            val fogC = env.fogColorHex.toInt()
            if (env.cloudDensity > 0.02f) {
                for (i in 0 until 7) {
                    val cx = (((i * 0.21f + tSec * env.cloudSpeed * (0.04f + i * 0.008f)) % 1.4f) - 0.2f) * w
                    val cy = (0.10f + (i % 3) * 0.08f) * h
                    val rx = w * (0.16f + (i % 2) * 0.08f)
                    paint.shader = RadialGradient(
                        cx, cy, rx,
                        Color.argb((env.cloudDensity * 120f).toInt().coerceIn(0, 180), Color.red(fogC), Color.green(fogC), Color.blue(fogC)),
                        Color.TRANSPARENT, Shader.TileMode.CLAMP,
                    )
                    canvas.drawCircle(cx, cy, rx, paint)
                }
                paint.shader = null
            }
            if (env.fogDensity > 0.02f || env.hazeAmount > 0.02f) {
                val fogAlpha = (env.fogDensity * 155f).toInt().coerceIn(0, 210)
                val hazeAlpha = (env.hazeAmount * 90f).toInt().coerceIn(0, 140)
                paint.shader = LinearGradient(
                    0f, h * 0.35f, 0f, h,
                    Color.argb(hazeAlpha, Color.red(fogC), Color.green(fogC), Color.blue(fogC)),
                    Color.argb(fogAlpha, Color.red(fogC), Color.green(fogC), Color.blue(fogC)),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, w, h, paint)
                paint.shader = null
            }
            if (env.dustCount > 0) {
                val rng = Random(303)
                paint.style = Paint.Style.FILL
                for (i in 0 until env.dustCount.coerceIn(0, 100)) {
                    val baseX = rng.nextFloat()
                    val baseY = rng.nextFloat()
                    val px = ((baseX + tSec * env.windX * (0.08f + rng.nextFloat() * 0.12f)) % 1f + 1f) % 1f
                    val py = ((baseY + sin((tSec + i).toDouble()).toFloat() * 0.02f) % 1f + 1f) % 1f
                    paint.color = Color.argb((60 + rng.nextInt(100)), 235, 240, 245)
                    canvas.drawCircle(px * w, py * h, 1.5f + rng.nextFloat() * 2f, paint)
                }
            }
        }

        // Step 31: Fluid surface polygon
        if (fluid.enabled) {
            val field = evaluateFluidAt(fluid, timeMs)
            val path = Path()
            val colInt = fluid.colorHex.toInt()
            path.moveTo(0f, h)
            for (i in 0 until field.columns) {
                val x = (i.toFloat() / (field.columns - 1)) * w
                val y = ((fluid.surfaceY + field.heights[i]) * h).coerceIn(0f, h)
                path.lineTo(x, y)
            }
            path.lineTo(w, h)
            path.close()
            paint.shader = LinearGradient(
                0f, fluid.surfaceY * h - 18f, 0f, h,
                Color.argb((fluid.opacity * 220f).toInt().coerceIn(0, 240), Color.red(colInt), Color.green(colInt), Color.blue(colInt)),
                Color.argb((fluid.opacity * 245f).toInt().coerceIn(0, 255), Color.red(colInt) / 3, Color.green(colInt) / 3, Color.blue(colInt) / 2),
                Shader.TileMode.CLAMP,
            )
            canvas.drawPath(path, paint)
            paint.shader = null
            // Crisp foam crest line
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.4f
            paint.color = Color.argb((fluid.opacity * 230f).toInt().coerceIn(0, 255), 224, 242, 254)
            for (i in 0 until field.columns - 1) {
                val x0 = (i.toFloat() / (field.columns - 1)) * w
                val y0 = (fluid.surfaceY + field.heights[i]) * h
                val x1 = ((i + 1).toFloat() / (field.columns - 1)) * w
                val y1 = (fluid.surfaceY + field.heights[i + 1]) * h
                canvas.drawLine(x0, y0, x1, y1, paint)
            }
            paint.style = Paint.Style.FILL
        }

        // Step 32: Rigid bodies
        val bodyStates = simulateRigidBodiesAt(rigidBodies, timeMs)
        for (bs in bodyStates) {
            val cx = bs.x * w
            val cy = bs.y * h
            val sz = bs.sizeNorm * min(w, h)
            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(bs.rotationDeg)
            paint.color = bs.colorHex.toInt()
            if (bs.shape == RigidShapeType.SPHERE) {
                canvas.drawCircle(0f, 0f, sz * 0.5f, paint)
            } else {
                canvas.drawRect(-sz * 0.5f, -sz * 0.5f, sz * 0.5f, sz * 0.5f, paint)
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = Color.argb(180, 255, 255, 255)
            if (bs.shape == RigidShapeType.SPHERE) canvas.drawCircle(0f, 0f, sz * 0.5f, paint)
            else canvas.drawRect(-sz * 0.5f, -sz * 0.5f, sz * 0.5f, sz * 0.5f, paint)
            paint.style = Paint.Style.FILL
            canvas.restore()
        }

        // Steps 33 & 34: Destruction shards & dust
        if (destruction.enabled) {
            val shards = generateFractureFragments(destruction, timeMs)
            val baseCol = destruction.colorHex.toInt()
            val dtSec = ((timeMs - destruction.triggerTimeMs) / 1000f)
            if (dtSec > 0f && destruction.dustAmount > 0.05f && dtSec < destruction.lifetimeSec) {
                val dustAlpha = ((1f - dtSec / destruction.lifetimeSec) * destruction.dustAmount * 140f).toInt().coerceIn(0, 180)
                val rad = min(w, h) * (0.14f + dtSec * 0.12f)
                paint.shader = RadialGradient(
                    destruction.centerX * w, destruction.centerY * h, rad,
                    Color.argb(dustAlpha, 180, 184, 192), Color.TRANSPARENT, Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(destruction.centerX * w, destruction.centerY * h, rad, paint)
                paint.shader = null
            }
            for (sh in shards) {
                canvas.save()
                canvas.translate(sh.x * w, sh.y * h)
                canvas.rotate(sh.rotationDeg)
                val a = (sh.alpha * 255f).toInt().coerceIn(0, 255)
                paint.color = Color.argb(a, Color.red(baseCol), Color.green(baseCol), Color.blue(baseCol))
                val sw = sh.width * w
                val shH = sh.height * h
                val poly = Path().apply {
                    moveTo(-sw * 0.45f, -shH * 0.42f)
                    lineTo(sw * 0.5f, -shH * 0.30f)
                    lineTo(sw * 0.38f, shH * 0.52f)
                    lineTo(-sw * 0.48f, shH * 0.34f)
                    close()
                }
                canvas.drawPath(poly, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = Color.argb((a * 0.6f).toInt(), 255, 255, 255)
                canvas.drawPath(poly, paint)
                paint.style = Paint.Style.FILL
                canvas.restore()
            }
        }
        return bmp
    }
}
