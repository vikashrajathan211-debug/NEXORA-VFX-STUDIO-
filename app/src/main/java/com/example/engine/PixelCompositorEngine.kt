package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.core.AlphaMode
import com.example.core.BlendModeType
import com.example.core.ChromaKeySettings
import com.example.core.MaskKeyframe
import com.example.core.MaskModel
import com.example.core.MaskPoint
import com.example.core.MaskShapeType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure pixel-level VFX algorithms (Steps 12, 13, 14, 15, 16, 17, 19).
 * Written with zero UI coupling so blend math, alpha handling, chroma keying,
 * and mask interpolation are directly unit-testable.
 */
object PixelCompositorEngine {

    // ─── STEP 13: ALPHA CHANNEL HANDLING ─────────────────────────────

    fun premultiplyArgb(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 255) return argb
        if (a == 0) return 0
        val f = a / 255f
        val r = (((argb ushr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * f).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun unpremultiplyArgb(argb: Int): Int {
        val a = (argb ushr 24) and 0xFF
        if (a == 255 || a == 0) return argb
        val inv = 255f / a.toFloat()
        val r = (((argb ushr 16) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val g = (((argb ushr 8) and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        val b = ((argb and 0xFF) * inv).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun applyAlphaMode(src: Bitmap, mode: AlphaMode, reuseCopy: Boolean = false): Bitmap {
        val w = src.width
        val h = src.height
        val out = if (reuseCopy && src.isMutable) src else Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        when (mode) {
            AlphaMode.STRAIGHT -> {
                if (out !== src) out.setPixels(pixels, 0, w, 0, 0, w, h)
                return out
            }
            AlphaMode.PREMULTIPLIED -> {
                for (i in pixels.indices) pixels[i] = premultiplyArgb(pixels[i])
            }
            AlphaMode.IGNORE -> {
                for (i in pixels.indices) pixels[i] = (pixels[i] and 0x00FFFFFF) or (0xFF shl 24)
            }
            AlphaMode.INVERT_MATTE -> {
                for (i in pixels.indices) {
                    val a = 255 - ((pixels[i] ushr 24) and 0xFF)
                    pixels[i] = (a shl 24) or (pixels[i] and 0x00FFFFFF)
                }
            }
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    fun extractAlphaMatteBitmap(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            val a = (pixels[i] ushr 24) and 0xFF
            pixels[i] = (0xFF shl 24) or (a shl 16) or (a shl 8) or a
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun applyMaskToBitmap(src: Bitmap, maskMatte: Bitmap, invert: Boolean = false): Bitmap {
        val w = src.width
        val h = src.height
        val scaledMask = if (maskMatte.width != w || maskMatte.height != h) {
            Bitmap.createScaledBitmap(maskMatte, w, h, true)
        } else maskMatte
        val srcPx = IntArray(w * h)
        val maskPx = IntArray(w * h)
        src.getPixels(srcPx, 0, w, 0, 0, w, h)
        scaledMask.getPixels(maskPx, 0, w, 0, 0, w, h)
        for (i in srcPx.indices) {
            val sa = (srcPx[i] ushr 24) and 0xFF
            var m = (maskPx[i] ushr 16) and 0xFF
            if (invert) m = 255 - m
            val outA = (sa * m) / 255
            srcPx[i] = (outA shl 24) or (srcPx[i] and 0x00FFFFFF)
        }
        if (scaledMask !== maskMatte) scaledMask.recycle()
        return Bitmap.createBitmap(srcPx, w, h, Bitmap.Config.ARGB_8888)
    }

    // ─── STEP 14: BLEND MODES (REAL PER-PIXEL MATH) ──────────────────

    fun blendChannel(bg: Float, fg: Float, mode: BlendModeType): Float {
        return when (mode) {
            BlendModeType.NORMAL -> fg
            BlendModeType.MULTIPLY -> bg * fg
            BlendModeType.SCREEN -> 1f - (1f - bg) * (1f - fg)
            BlendModeType.OVERLAY -> if (bg < 0.5f) 2f * bg * fg else 1f - 2f * (1f - bg) * (1f - fg)
            BlendModeType.SOFT_LIGHT -> {
                if (fg <= 0.5f) bg - (1f - 2f * fg) * bg * (1f - bg)
                else {
                    val d = if (bg <= 0.25f) ((16f * bg - 12f) * bg + 4f) * bg else sqrt(bg)
                    bg + (2f * fg - 1f) * (d - bg)
                }
            }
            BlendModeType.HARD_LIGHT -> if (fg < 0.5f) 2f * bg * fg else 1f - 2f * (1f - bg) * (1f - fg)
            BlendModeType.ADD -> (bg + fg).coerceAtMost(1f)
            BlendModeType.DIFFERENCE -> abs(bg - fg)
            BlendModeType.DARKEN -> min(bg, fg)
            BlendModeType.LIGHTEN -> max(bg, fg)
        }.coerceIn(0f, 1f)
    }

    fun blendArgb(
        bgArgb: Int,
        fgArgb: Int,
        mode: BlendModeType,
        opacity: Float = 1f,
        blendStrength: Float = 1f,
    ): Int {
        val ba = ((bgArgb ushr 24) and 0xFF) / 255f
        val br = ((bgArgb ushr 16) and 0xFF) / 255f
        val bg = ((bgArgb ushr 8) and 0xFF) / 255f
        val bb = (bgArgb and 0xFF) / 255f

        val fa = (((fgArgb ushr 24) and 0xFF) / 255f) * opacity.coerceIn(0f, 1f)
        if (fa <= 0.001f) return bgArgb
        val fr = ((fgArgb ushr 16) and 0xFF) / 255f
        val fg = ((fgArgb ushr 8) and 0xFF) / 255f
        val fb = (fgArgb and 0xFF) / 255f

        val s = blendStrength.coerceIn(0f, 1f)
        val blendedR = fr + (blendChannel(br, fr, mode) - fr) * s
        val blendedG = fg + (blendChannel(bg, fg, mode) - fg) * s
        val blendedB = fb + (blendChannel(bb, fb, mode) - fb) * s

        val outA = fa + ba * (1f - fa)
        if (outA <= 0.0001f) return 0
        val outR = (blendedR * fa + br * ba * (1f - fa)) / outA
        val outG = (blendedG * fa + bg * ba * (1f - fa)) / outA
        val outB = (blendedB * fa + bb * ba * (1f - fa)) / outA

        return ((outA * 255f).roundToInt().coerceIn(0, 255) shl 24) or
            ((outR * 255f).roundToInt().coerceIn(0, 255) shl 16) or
            ((outG * 255f).roundToInt().coerceIn(0, 255) shl 8) or
            (outB * 255f).roundToInt().coerceIn(0, 255)
    }

    fun blendBitmaps(
        background: Bitmap,
        foreground: Bitmap,
        mode: BlendModeType,
        opacity: Float = 1f,
        blendStrength: Float = 1f,
        mask: Bitmap? = null,
    ): Bitmap {
        val w = background.width
        val h = background.height
        val fgScaled = if (foreground.width != w || foreground.height != h) {
            Bitmap.createScaledBitmap(foreground, w, h, true)
        } else foreground
        val maskScaled = mask?.let {
            if (it.width != w || it.height != h) Bitmap.createScaledBitmap(it, w, h, true) else it
        }
        val bgPx = IntArray(w * h)
        val fgPx = IntArray(w * h)
        val maskPx = maskScaled?.let { IntArray(w * h).also { arr -> it.getPixels(arr, 0, w, 0, 0, w, h) } }
        background.getPixels(bgPx, 0, w, 0, 0, w, h)
        fgScaled.getPixels(fgPx, 0, w, 0, 0, w, h)

        for (i in bgPx.indices) {
            val mFactor = if (maskPx != null) ((maskPx[i] ushr 16) and 0xFF) / 255f else 1f
            bgPx[i] = blendArgb(bgPx[i], fgPx[i], mode, opacity * mFactor, blendStrength)
        }
        if (fgScaled !== foreground) fgScaled.recycle()
        if (maskScaled != null && maskScaled !== mask) maskScaled.recycle()
        return Bitmap.createBitmap(bgPx, w, h, Bitmap.Config.ARGB_8888)
    }

    // ─── STEP 16 & 17: CHROMA KEY & ADVANCED GREEN SCREEN REMOVAL ────

    private fun rgbToCbCr(r: Float, g: Float, b: Float): Pair<Float, Float> {
        val cb = 128f - 0.168736f * r - 0.331264f * g + 0.5f * b
        val cr = 128f + 0.5f * r - 0.418688f * g - 0.081312f * b
        return cb to cr
    }

    fun chromaKeyPixel(argb: Int, settings: ChromaKeySettings): Int {
        val a0 = (argb ushr 24) and 0xFF
        if (a0 == 0) return 0
        val r = ((argb ushr 16) and 0xFF).toFloat()
        val g = ((argb ushr 8) and 0xFF).toFloat()
        val b = (argb and 0xFF).toFloat()

        val kr = ((settings.keyColorHex ushr 16) and 0xFF).toFloat()
        val kg = ((settings.keyColorHex ushr 8) and 0xFF).toFloat()
        val kb = (settings.keyColorHex and 0xFF).toFloat()

        val (cb, cr) = rgbToCbCr(r, g, b)
        val (kcb, kcr) = rgbToCbCr(kr, kg, kb)

        val dist = sqrt((cb - kcb) * (cb - kcb) + (cr - kcr) * (cr - kcr)) / 181f
        val sim = settings.similarity.coerceIn(0.02f, 0.95f)
        val smooth = settings.smoothness.coerceIn(0.005f, 0.6f)

        var alpha = ((dist - sim) / smooth).coerceIn(0f, 1f)

        // Shadow preservation: retain dark neutral pixels that aren't strongly tinted toward key color
        val luma = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        if (settings.shadowPreserve > 0f && luma < 0.25f && dist > sim * 0.45f) {
            val shadowRetention = (1f - luma / 0.25f) * settings.shadowPreserve * 0.6f
            alpha = max(alpha, shadowRetention).coerceIn(0f, 1f)
        }

        // Hair/fine edge contrast retention on partial alpha fringe
        if (settings.hairDetailPreserve > 0f && alpha in 0.05f..0.95f) {
            val boosted = alpha * (1f + settings.hairDetailPreserve * 0.35f)
            alpha = boosted.coerceIn(0f, 1f)
        }

        // Black / white matte clipping
        val bClip = settings.blackClip.coerceIn(0f, 0.45f)
        val wClip = settings.whiteClip.coerceIn(bClip + 0.05f, 1f)
        alpha = ((alpha - bClip) / (wClip - bClip)).coerceIn(0f, 1f)

        // Spill suppression (green or blue dominant key detection)
        var outR = r
        var outG = g
        var outB = b
        val isGreenKey = kg >= kb
        if (settings.spillSuppression > 0f) {
            val spillAmt = settings.spillSuppression.coerceIn(0f, 1f)
            val balance = settings.despillBalance.coerceIn(0f, 1f)
            if (isGreenKey) {
                val limit = outR * (1f - balance) + outB * balance
                if (outG > limit) {
                    val excess = outG - limit
                    outG -= excess * spillAmt
                    // Subtle neutral warmth recovery on despilled edges
                    outR = (outR + excess * spillAmt * 0.12f).coerceAtMost(255f)
                }
            } else {
                val limit = outR * (1f - balance) + outG * balance
                if (outB > limit) {
                    val excess = outB - limit
                    outB -= excess * spillAmt
                    outG = (outG + excess * spillAmt * 0.10f).coerceAtMost(255f)
                }
            }
        }

        // Foreground luminance boost/trim
        val fgGain = settings.foregroundGain.coerceIn(0.5f, 1.5f)
        if (abs(fgGain - 1f) > 0.01f) {
            outR = (outR * fgGain).coerceIn(0f, 255f)
            outG = (outG * fgGain).coerceIn(0f, 255f)
            outB = (outB * fgGain).coerceIn(0f, 255f)
        }

        val finalA = ((alpha * a0).roundToInt()).coerceIn(0, 255)
        return if (settings.mattePreview) {
            (0xFF shl 24) or (finalA shl 16) or (finalA shl 8) or finalA
        } else {
            (finalA shl 24) or
                (outR.roundToInt().coerceIn(0, 255) shl 16) or
                (outG.roundToInt().coerceIn(0, 255) shl 8) or
                outB.roundToInt().coerceIn(0, 255)
        }
    }

    fun applyChromaKey(src: Bitmap, settings: ChromaKeySettings): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) {
            pixels[i] = chromaKeyPixel(pixels[i], settings)
        }
        // Optional edge cleanup / despeckle pass on alpha channel
        if (settings.edgeCleanup > 0.05f && w > 2 && h > 2) {
            val cleaned = pixels.copyOf()
            val strength = settings.edgeCleanup.coerceIn(0f, 1f)
            for (y in 1 until h - 1) {
                for (x in 1 until w - 1) {
                    val idx = y * w + x
                    val a = (pixels[idx] ushr 24) and 0xFF
                    if (settings.mattePreview) {
                        val avg = (
                            ((pixels[idx - 1] ushr 16) and 0xFF) +
                                ((pixels[idx + 1] ushr 16) and 0xFF) +
                                ((pixels[idx - w] ushr 16) and 0xFF) +
                                ((pixels[idx + w] ushr 16) and 0xFF)
                            ) / 4
                        val c = ((pixels[idx] ushr 16) and 0xFF)
                        val m = (c * (1f - strength * 0.5f) + avg * (strength * 0.5f)).roundToInt().coerceIn(0, 255)
                        cleaned[idx] = (0xFF shl 24) or (m shl 16) or (m shl 8) or m
                    } else if (a in 1..254) {
                        val avgA = (
                            ((pixels[idx - 1] ushr 24) and 0xFF) +
                                ((pixels[idx + 1] ushr 24) and 0xFF) +
                                ((pixels[idx - w] ushr 24) and 0xFF) +
                                ((pixels[idx + w] ushr 24) and 0xFF)
                            ) / 4
                        val outA = (a * (1f - strength * 0.5f) + avgA * (strength * 0.5f)).roundToInt().coerceIn(0, 255)
                        cleaned[idx] = (outA shl 24) or (pixels[idx] and 0x00FFFFFF)
                    }
                }
            }
            return Bitmap.createBitmap(cleaned, w, h, Bitmap.Config.ARGB_8888)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun sampleAverageColorAt(bitmap: Bitmap, normX: Float, normY: Float, radius: Int = 2): Long {
        val cx = (normX.coerceIn(0f, 1f) * (bitmap.width - 1)).roundToInt()
        val cy = (normY.coerceIn(0f, 1f) * (bitmap.height - 1)).roundToInt()
        var sumR = 0L; var sumG = 0L; var sumB = 0L; var count = 0L
        for (dy in -radius..radius) {
            val y = (cy + dy).coerceIn(0, bitmap.height - 1)
            for (dx in -radius..radius) {
                val x = (cx + dx).coerceIn(0, bitmap.width - 1)
                val p = bitmap.getPixel(x, y)
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
                count++
            }
        }
        if (count == 0L) return ChromaKeySettings.CHROMA_GREEN
        val r = (sumR / count).toInt().coerceIn(0, 255)
        val g = (sumG / count).toInt().coerceIn(0, 255)
        val b = (sumB / count).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    // ─── FAST SEPARABLE BOX BLUR (MASK FEATHER & BLUR NODE) ──────────

    fun applyBoxBlur(src: Bitmap, radiusPx: Int): Bitmap {
        val r = radiusPx.coerceIn(0, 24)
        if (r <= 0) return src.copy(Bitmap.Config.ARGB_8888, false)
        val w = src.width
        val h = src.height
        val input = IntArray(w * h)
        val horiz = IntArray(w * h)
        val output = IntArray(w * h)
        src.getPixels(input, 0, w, 0, 0, w, h)
        val div = (r * 2 + 1).toFloat()

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var sa = 0; var sr = 0; var sg = 0; var sb = 0
                for (dx in -r..r) {
                    val px = input[rowOff + (x + dx).coerceIn(0, w - 1)]
                    sa += (px ushr 24) and 0xFF
                    sr += (px ushr 16) and 0xFF
                    sg += (px ushr 8) and 0xFF
                    sb += px and 0xFF
                }
                horiz[rowOff + x] =
                    ((sa / div).roundToInt() shl 24) or
                        ((sr / div).roundToInt() shl 16) or
                        ((sg / div).roundToInt() shl 8) or
                        (sb / div).roundToInt()
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var sa = 0; var sr = 0; var sg = 0; var sb = 0
                for (dy in -r..r) {
                    val px = horiz[(y + dy).coerceIn(0, h - 1) * w + x]
                    sa += (px ushr 24) and 0xFF
                    sr += (px ushr 16) and 0xFF
                    sg += (px ushr 8) and 0xFF
                    sb += px and 0xFF
                }
                output[y * w + x] =
                    ((sa / div).roundToInt() shl 24) or
                        ((sr / div).roundToInt() shl 16) or
                        ((sg / div).roundToInt() shl 8) or
                        (sb / div).roundToInt()
            }
        }
        return Bitmap.createBitmap(output, w, h, Bitmap.Config.ARGB_8888)
    }

    // ─── STEP 15 & 19: MASK KEYFRAME INTERPOLATION & RASTERIZATION ───

    fun evaluateMaskAt(mask: MaskModel, timeMs: Long): MaskKeyframe {
        if (mask.keyframes.isEmpty()) {
            return MaskKeyframe(
                timeMs = timeMs,
                points = mask.points,
                featherPx = mask.featherPx,
                expansionPx = mask.expansionPx,
                opacity = mask.opacity,
            )
        }
        val sorted = mask.keyframes.sortedBy { it.timeMs }
        if (timeMs <= sorted.first().timeMs) return sorted.first()
        if (timeMs >= sorted.last().timeMs) return sorted.last()

        val afterIdx = sorted.indexOfFirst { it.timeMs >= timeMs }
        val a = sorted[afterIdx - 1]
        val b = sorted[afterIdx]
        val span = (b.timeMs - a.timeMs).coerceAtLeast(1L)
        val t = ((timeMs - a.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)

        val lerpedPoints = if (a.points.size == b.points.size) {
            a.points.zip(b.points) { p1, p2 ->
                MaskPoint(
                    x = p1.x + (p2.x - p1.x) * t,
                    y = p1.y + (p2.y - p1.y) * t,
                    inHandleX = p1.inHandleX + (p2.inHandleX - p1.inHandleX) * t,
                    inHandleY = p1.inHandleY + (p2.inHandleY - p1.inHandleY) * t,
                    outHandleX = p1.outHandleX + (p2.outHandleX - p1.outHandleX) * t,
                    outHandleY = p1.outHandleY + (p2.outHandleY - p1.outHandleY) * t,
                )
            }
        } else {
            a.points
        }

        return MaskKeyframe(
            timeMs = timeMs,
            points = lerpedPoints,
            featherPx = a.featherPx + (b.featherPx - a.featherPx) * t,
            expansionPx = a.expansionPx + (b.expansionPx - a.expansionPx) * t,
            opacity = a.opacity + (b.opacity - a.opacity) * t,
            trackedOffsetX = a.trackedOffsetX + (b.trackedOffsetX - a.trackedOffsetX) * t,
            trackedOffsetY = a.trackedOffsetY + (b.trackedOffsetY - a.trackedOffsetY) * t,
            trackedScale = a.trackedScale + (b.trackedScale - a.trackedScale) * t,
            trackedRotationDeg = a.trackedRotationDeg + (b.trackedRotationDeg - a.trackedRotationDeg) * t,
            confidence = a.confidence + (b.confidence - a.confidence) * t,
        )
    }

    fun rasterizeMask(mask: MaskModel, width: Int, height: Int, timeMs: Long): Bitmap {
        val evaluated = evaluateMaskAt(mask, timeMs)
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(16), height.coerceAtLeast(16), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = (evaluated.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
            style = Paint.Style.FILL
        }

        canvas.save()
        canvas.translate(evaluated.trackedOffsetX * width, evaluated.trackedOffsetY * height)
        canvas.rotate(evaluated.trackedRotationDeg, width * 0.5f, height * 0.5f)
        canvas.scale(evaluated.trackedScale, evaluated.trackedScale, width * 0.5f, height * 0.5f)

        val pts = evaluated.points
        val path = Path()
        when (mask.shapeType) {
            MaskShapeType.RECTANGLE -> if (pts.size >= 2) {
                val minX = pts.minOf { it.x } * width - evaluated.expansionPx
                val maxX = pts.maxOf { it.x } * width + evaluated.expansionPx
                val minY = pts.minOf { it.y } * height - evaluated.expansionPx
                val maxY = pts.maxOf { it.y } * height + evaluated.expansionPx
                path.addRect(RectF(minX, minY, maxX, maxY), Path.Direction.CW)
            }
            MaskShapeType.ELLIPSE -> if (pts.size >= 2) {
                val minX = pts.minOf { it.x } * width - evaluated.expansionPx
                val maxX = pts.maxOf { it.x } * width + evaluated.expansionPx
                val minY = pts.minOf { it.y } * height - evaluated.expansionPx
                val maxY = pts.maxOf { it.y } * height + evaluated.expansionPx
                path.addOval(RectF(minX, minY, maxX, maxY), Path.Direction.CW)
            }
            MaskShapeType.POLYGON, MaskShapeType.FREEHAND -> if (pts.size >= 2) {
                path.moveTo(pts.first().x * width, pts.first().y * height)
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * width, pts[i].y * height)
                }
                if (mask.closed) path.close()
            }
            MaskShapeType.BEZIER -> if (pts.size >= 2) {
                path.moveTo(pts.first().x * width, pts.first().y * height)
                for (i in 0 until pts.size) {
                    val curr = pts[i]
                    val next = pts[(i + 1) % pts.size]
                    if (i == pts.lastIndex && !mask.closed) break
                    path.cubicTo(
                        (curr.x + curr.outHandleX) * width, (curr.y + curr.outHandleY) * height,
                        (next.x + next.inHandleX) * width, (next.y + next.inHandleY) * height,
                        next.x * width, next.y * height,
                    )
                }
                if (mask.closed) path.close()
            }
        }
        canvas.drawPath(path, paint)
        canvas.restore()

        val feathered = if (evaluated.featherPx > 0.5f) {
            val f = applyBoxBlur(bmp, (evaluated.featherPx * 0.5f).roundToInt().coerceIn(1, 18))
            bmp.recycle()
            f
        } else bmp

        return if (mask.inverted) {
            val px = IntArray(feathered.width * feathered.height)
            feathered.getPixels(px, 0, feathered.width, 0, 0, feathered.width, feathered.height)
            for (i in px.indices) {
                val inv = 255 - ((px[i] ushr 16) and 0xFF)
                px[i] = (0xFF shl 24) or (inv shl 16) or (inv shl 8) or inv
            }
            feathered.setPixels(px, 0, feathered.width, 0, 0, feathered.width, feathered.height)
            feathered
        } else feathered
    }
}
