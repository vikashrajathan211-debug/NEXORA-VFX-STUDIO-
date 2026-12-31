package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.core.ColorGradingSettings
import com.example.core.ColorPreset
import com.example.core.LensFxSettings
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Parsed .cube 3D LUT (Step 41).
 */
data class CubeLut3D(
    val size: Int,
    val data: FloatArray, // size * size * size * 3 RGB floats (0..1)
)

/**
 * Steps 41–45: Real pixel-level Cinematic Color Grading (Lift/Gamma/Gain, Presets, .cube LUT),
 * Lens Effects (Bloom, Glare, Flare, Chromatic Aberration, Vignette, Barrel Distortion),
 * Depth of Field, Motion Blur, Sharpen, and Light Wrap compositing.
 */
object ColorLensCompositorEngine {

    fun presetValues(preset: ColorPreset): ColorGradingSettings = when (preset) {
        ColorPreset.NEUTRAL -> ColorGradingSettings(enabled = true, preset = preset)
        ColorPreset.TEAL_ORANGE -> ColorGradingSettings(
            enabled = true, preset = preset,
            liftR = -0.05f, liftG = 0.02f, liftB = 0.08f,
            gainR = 1.12f, gainG = 1.02f, gainB = 0.86f,
            contrast = 1.15f, saturation = 1.18f,
        )
        ColorPreset.NOIR -> ColorGradingSettings(
            enabled = true, preset = preset,
            contrast = 1.38f, saturation = 0.0f, exposure = -0.1f,
        )
        ColorPreset.WARM_CINEMA -> ColorGradingSettings(
            enabled = true, preset = preset,
            temperature = 0.28f, contrast = 1.12f, gainR = 1.08f, gainB = 0.90f,
        )
        ColorPreset.COLD_SCIFI -> ColorGradingSettings(
            enabled = true, preset = preset,
            temperature = -0.30f, tint = 0.06f, contrast = 1.18f, saturation = 1.1f,
        )
        ColorPreset.VINTAGE -> ColorGradingSettings(
            enabled = true, preset = preset,
            liftR = 0.06f, liftG = 0.05f, liftB = 0.02f,
            contrast = 0.92f, saturation = 0.72f, temperature = 0.16f,
        )
    }

    /**
     * Pure Kotlin per-pixel Lift / Gamma / Gain / Exposure / Contrast / Saturation / WB grading.
     */
    fun gradeChannel(
        value: Float,
        lift: Float,
        gamma: Float,
        gain: Float,
        exposureMul: Float,
        contrast: Float,
    ): Float {
        var v = value * exposureMul
        v = (v * gain + lift).coerceIn(0f, 1f)
        val g = gamma.coerceIn(0.25f, 3.0f)
        v = v.pow(1f / g)
        v = ((v - 0.5f) * contrast + 0.5f)
        return v.coerceIn(0f, 1f)
    }

    fun parseCubeLut(cubeText: String): CubeLut3D? {
        var size = 0
        val floats = ArrayList<Float>()
        for (raw in cubeText.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("LUT_3D_SIZE")) {
                size = line.substringAfter(' ').trim().toIntOrNull() ?: 0
                continue
            }
            if (line.startsWith("TITLE") || line.startsWith("DOMAIN_")) continue
            val parts = line.split(Regex("\\s+"))
            if (parts.size == 3) {
                val r = parts[0].toFloatOrNull()
                val g = parts[1].toFloatOrNull()
                val b = parts[2].toFloatOrNull()
                if (r != null && g != null && b != null) {
                    floats.add(r); floats.add(g); floats.add(b)
                }
            }
        }
        val expected = size * size * size * 3
        if (size < 2 || floats.size < expected) return null
        return CubeLut3D(size, floats.take(expected).toFloatArray())
    }

    fun lookupCubeLut(lut: CubeLut3D, rIn: Float, gIn: Float, bIn: Float): Triple<Float, Float, Float> {
        val s = lut.size - 1
        val ri = (rIn.coerceIn(0f, 1f) * s).roundToInt().coerceIn(0, s)
        val gi = (gIn.coerceIn(0f, 1f) * s).roundToInt().coerceIn(0, s)
        val bi = (bIn.coerceIn(0f, 1f) * s).roundToInt().coerceIn(0, s)
        val idx = ((bi * lut.size + gi) * lut.size + ri) * 3
        return Triple(lut.data[idx], lut.data[idx + 1], lut.data[idx + 2])
    }

    fun applyColorGrading(src: Bitmap, settings: ColorGradingSettings): Bitmap {
        if (!settings.enabled) return src.copy(Bitmap.Config.ARGB_8888, false)
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val expMul = 2f.pow(settings.exposure.coerceIn(-2f, 2f))
        val tempShift = settings.temperature.coerceIn(-1f, 1f) * 0.14f
        val tintShift = settings.tint.coerceIn(-1f, 1f) * 0.10f
        val lut = settings.lutPath?.let { path ->
            runCatching { File(path).takeIf { it.exists() }?.readText()?.let(::parseCubeLut) }.getOrNull()
        }
        val lutMix = settings.lutStrength.coerceIn(0f, 1f)

        for (i in px.indices) {
            val c = px[i]
            val a = (c ushr 24) and 0xFF
            var r = ((c ushr 16) and 0xFF) / 255f + tempShift
            var g = ((c ushr 8) and 0xFF) / 255f - tintShift
            var b = (c and 0xFF) / 255f - tempShift

            r = gradeChannel(r.coerceIn(0f, 1f), settings.liftR, settings.gammaR, settings.gainR, expMul, settings.contrast)
            g = gradeChannel(g.coerceIn(0f, 1f), settings.liftG, settings.gammaG, settings.gainG, expMul, settings.contrast)
            b = gradeChannel(b.coerceIn(0f, 1f), settings.liftB, settings.gammaB, settings.gainB, expMul, settings.contrast)

            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            val sat = settings.saturation.coerceIn(0f, 2f)
            r = (luma + (r - luma) * sat).coerceIn(0f, 1f)
            g = (luma + (g - luma) * sat).coerceIn(0f, 1f)
            b = (luma + (b - luma) * sat).coerceIn(0f, 1f)

            if (lut != null && lutMix > 0.01f) {
                val (lr, lg, lb) = lookupCubeLut(lut, r, g, b)
                r = r + (lr - r) * lutMix
                g = g + (lg - g) * lutMix
                b = b + (lb - b) * lutMix
            }

            px[i] = (a shl 24) or
                ((r * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                ((g * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                (b * 255f).roundToInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    // ─── STEPS 42–45: LENS FX, DOF, MOTION BLUR, SHARPEN, LIGHT WRAP ─

    fun applyLensEffects(src: Bitmap, fx: LensFxSettings): Bitmap {
        if (!fx.enabled) return src.copy(Bitmap.Config.ARGB_8888, false)
        var current = src.copy(Bitmap.Config.ARGB_8888, true)

        // Barrel/Pincushion Distortion + Chromatic Aberration (single remap pass)
        if (abs(fx.distortion) > 0.01f || fx.chromaticAberration > 0.01f) {
            val next = applyDistortionAndCA(current, fx.distortion, fx.chromaticAberration)
            current.recycle()
            current = next
        }

        // Motion Blur (horizontal directional streak)
        if (fx.motionBlur > 0.03f) {
            val next = applyDirectionalBlur(current, (fx.motionBlur * 10f).roundToInt().coerceIn(1, 10))
            current.recycle()
            current = next
        }

        // Depth of Field (radial focus band blending sharp + blurred)
        if (fx.dofEnabled && fx.dofBlurStrength > 0.03f) {
            val next = applyRadialDof(current, fx.dofFocusDist, fx.dofBlurStrength)
            current.recycle()
            current = next
        }

        // Sharpen (unsharp mask)
        if (fx.sharpen > 0.03f) {
            val next = applySharpen(current, fx.sharpen)
            current.recycle()
            current = next
        }

        // Light Wrap (glow around bright edges / alpha border)
        if (fx.lightWrap > 0.03f) {
            val blurred = PixelCompositorEngine.applyBoxBlur(current, 4)
            val canvas = Canvas(current)
            val paint = Paint().apply {
                alpha = (fx.lightWrap * 110f).toInt().coerceIn(0, 140)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
            }
            canvas.drawBitmap(blurred, 0f, 0f, paint)
            blurred.recycle()
        }

        // Bloom & Glare (threshold bright-pass + blur + additive blend)
        if (fx.bloom > 0.03f || fx.glare > 0.03f) {
            val bright = extractBrightPass(current, fx.bloomThreshold)
            val blurred = PixelCompositorEngine.applyBoxBlur(bright, 6)
            bright.recycle()
            val canvas = Canvas(current)
            val paint = Paint().apply {
                alpha = ((fx.bloom + fx.glare * 0.6f).coerceIn(0f, 1.3f) * 165f).toInt().coerceIn(0, 220)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            }
            canvas.drawBitmap(blurred, 0f, 0f, paint)
            blurred.recycle()
        }

        // Lens Flare & Vignette overlay
        val canvas = Canvas(current)
        val w = current.width.toFloat()
        val h = current.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (fx.flareIntensity > 0.03f) {
            paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            val fxPos = fx.flareX * w
            val fyPos = fx.flareY * h
            val r = max(w, h) * 0.28f
            paint.shader = RadialGradient(
                fxPos, fyPos, r,
                Color.argb((fx.flareIntensity * 190f).toInt().coerceIn(0, 220), 255, 225, 175),
                Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(fxPos, fyPos, r, paint)
            // Secondary chromatic ghost
            val gx = w - fxPos
            val gy = h - fyPos
            paint.shader = RadialGradient(
                gx, gy, r * 0.35f,
                Color.argb((fx.flareIntensity * 95f).toInt().coerceIn(0, 140), 56, 189, 248),
                Color.TRANSPARENT, Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(gx, gy, r * 0.35f, paint)
            paint.shader = null
            paint.xfermode = null
        }
        if (fx.vignette > 0.02f) {
            paint.shader = RadialGradient(
                w * 0.5f, h * 0.5f, max(w, h) * 0.7f,
                Color.TRANSPARENT,
                Color.argb((fx.vignette * 215f).toInt().coerceIn(0, 235), 0, 0, 0),
                Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
        }
        return current
    }

    private fun applyDistortionAndCA(src: Bitmap, distortion: Float, ca: Float): Bitmap {
        val w = src.width; val h = src.height
        val sp = IntArray(w * h); val dp = IntArray(w * h)
        src.getPixels(sp, 0, w, 0, 0, w, h)
        val cx = w * 0.5f; val cy = h * 0.5f
        val maxR = hypot(cx, cy).coerceAtLeast(1f)
        val k = distortion.coerceIn(-0.4f, 0.4f)
        val caShift = ca.coerceIn(0f, 1f) * 0.018f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = (x - cx) / maxR
                val dy = (y - cy) / maxR
                val r2 = dx * dx + dy * dy
                val dMul = 1f + k * r2
                fun sampleCh(shift: Float): Int {
                    val sx = (cx + dx * maxR * (dMul + shift)).roundToInt().coerceIn(0, w - 1)
                    val sy = (cy + dy * maxR * (dMul + shift)).roundToInt().coerceIn(0, h - 1)
                    return sp[sy * w + sx]
                }
                val rPx = sampleCh(caShift)
                val gPx = sampleCh(0f)
                val bPx = sampleCh(-caShift)
                dp[y * w + x] = (gPx and 0xFF000000.toInt()) or
                    (rPx and 0x00FF0000) or (gPx and 0x0000FF00) or (bPx and 0x000000FF)
            }
        }
        return Bitmap.createBitmap(dp, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applyDirectionalBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width; val h = src.height
        val sp = IntArray(w * h); val dp = IntArray(w * h)
        src.getPixels(sp, 0, w, 0, 0, w, h)
        val div = radius * 2 + 1
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (dx in -radius..radius) {
                    val p = sp[row + (x + dx).coerceIn(0, w - 1)]
                    a += (p ushr 24) and 0xFF; r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF; b += p and 0xFF
                }
                dp[row + x] = ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            }
        }
        return Bitmap.createBitmap(dp, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applyRadialDof(src: Bitmap, focusDist: Float, strength: Float): Bitmap {
        val w = src.width; val h = src.height
        val blur = PixelCompositorEngine.applyBoxBlur(src, (strength * 8f).roundToInt().coerceIn(2, 10))
        val sp = IntArray(w * h); val bp = IntArray(w * h); val dp = IntArray(w * h)
        src.getPixels(sp, 0, w, 0, 0, w, h)
        blur.getPixels(bp, 0, w, 0, 0, w, h)
        blur.recycle()
        val maxR = hypot(w * 0.5f, h * 0.5f).coerceAtLeast(1f)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val distNorm = hypot(x - w * 0.5f, y - h * 0.5f) / maxR
                val mix = (abs(distNorm - focusDist) * 2.1f * strength).coerceIn(0f, 1f)
                val p0 = sp[y * w + x]; val p1 = bp[y * w + x]
                val a = ((((p0 ushr 24) and 0xFF) * (1f - mix) + ((p1 ushr 24) and 0xFF) * mix)).roundToInt()
                val r = ((((p0 ushr 16) and 0xFF) * (1f - mix) + ((p1 ushr 16) and 0xFF) * mix)).roundToInt()
                val g = ((((p0 ushr 8) and 0xFF) * (1f - mix) + ((p1 ushr 8) and 0xFF) * mix)).roundToInt()
                val b = (((p0 and 0xFF) * (1f - mix) + (p1 and 0xFF) * mix)).roundToInt()
                dp[y * w + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(dp, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val blur = PixelCompositorEngine.applyBoxBlur(src, 1)
        val w = src.width; val h = src.height
        val sp = IntArray(w * h); val bp = IntArray(w * h); val dp = IntArray(w * h)
        src.getPixels(sp, 0, w, 0, 0, w, h)
        blur.getPixels(bp, 0, w, 0, 0, w, h)
        blur.recycle()
        val k = amount.coerceIn(0f, 1f) * 1.4f
        for (i in sp.indices) {
            val s = sp[i]; val bl = bp[i]
            val a = (s ushr 24) and 0xFF
            val r = (((s ushr 16) and 0xFF) + (((s ushr 16) and 0xFF) - ((bl ushr 16) and 0xFF)) * k).roundToInt().coerceIn(0, 255)
            val g = (((s ushr 8) and 0xFF) + (((s ushr 8) and 0xFF) - ((bl ushr 8) and 0xFF)) * k).roundToInt().coerceIn(0, 255)
            val b = ((s and 0xFF) + ((s and 0xFF) - (bl and 0xFF)) * k).roundToInt().coerceIn(0, 255)
            dp[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(dp, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun extractBrightPass(src: Bitmap, threshold: Float): Bitmap {
        val w = src.width; val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val thr = threshold.coerceIn(0.3f, 0.98f)
        for (i in px.indices) {
            val c = px[i]
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            if (luma <= thr) {
                px[i] = Color.BLACK
            } else {
                val boost = ((luma - thr) / (1f - thr)).coerceIn(0f, 1f)
                px[i] = (0xFF shl 24) or
                    ((r * boost * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                    ((g * boost * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                    (b * boost * 255f).roundToInt().coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}
