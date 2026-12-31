package com.example.engine

import com.example.core.GroundPlane3D
import com.example.core.Point2D
import com.example.core.PointCloud3D
import com.example.core.Vec3
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Pure Kotlin linear algebra & projective geometry helper (Steps 22, 23, 24).
 * Provides real 4-point DLT homography solving via Gaussian elimination with
 * partial pivoting, projective transform evaluation, 2D motion decomposition,
 * stereo baseline triangulation, and ground plane estimation.
 */
object HomographyMath {

    /**
     * Solves Ax = b using Gaussian elimination with partial pivoting.
     * Returns null if matrix is singular or ill-conditioned.
     */
    fun solveLinearSystem(aIn: Array<DoubleArray>, bIn: DoubleArray): DoubleArray? {
        val n = bIn.size
        val a = Array(n) { r -> aIn[r].clone() }
        val b = bIn.clone()

        for (col in 0 until n) {
            var pivotRow = col
            var maxAbs = abs(a[col][col])
            for (r in col + 1 until n) {
                val v = abs(a[r][col])
                if (v > maxAbs) {
                    maxAbs = v
                    pivotRow = r
                }
            }
            if (maxAbs < 1e-10) return null
            if (pivotRow != col) {
                val tmp = a[col]; a[col] = a[pivotRow]; a[pivotRow] = tmp
                val tb = b[col]; b[col] = b[pivotRow]; b[pivotRow] = tb
            }
            val pivot = a[col][col]
            for (r in col + 1 until n) {
                val factor = a[r][col] / pivot
                for (c in col until n) {
                    a[r][c] -= factor * a[col][c]
                }
                b[r] -= factor * b[col]
            }
        }

        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var sum = b[r]
            for (c in r + 1 until n) {
                sum -= a[r][c] * x[c]
            }
            if (abs(a[r][r]) < 1e-10) return null
            x[r] = sum / a[r][r]
        }
        return x
    }

    /**
     * Computes 3x3 row-major homography H mapping 4 source points -> 4 destination points
     * with h[8] = 1.0. Returns null for degenerate/collinear configurations.
     */
    fun solveHomography4Points(src: List<Point2D>, dst: List<Point2D>): List<Float>? {
        if (src.size != 4 || dst.size != 4) return null
        val a = Array(8) { DoubleArray(8) }
        val b = DoubleArray(8)
        for (i in 0 until 4) {
            val sx = src[i].x.toDouble()
            val sy = src[i].y.toDouble()
            val dx = dst[i].x.toDouble()
            val dy = dst[i].y.toDouble()
            val r0 = i * 2
            val r1 = r0 + 1

            a[r0][0] = sx; a[r0][1] = sy; a[r0][2] = 1.0
            a[r0][6] = -sx * dx; a[r0][7] = -sy * dx
            b[r0] = dx

            a[r1][3] = sx; a[r1][4] = sy; a[r1][5] = 1.0
            a[r1][6] = -sx * dy; a[r1][7] = -sy * dy
            b[r1] = dy
        }
        val h = solveLinearSystem(a, b) ?: return null
        return listOf(
            h[0].toFloat(), h[1].toFloat(), h[2].toFloat(),
            h[3].toFloat(), h[4].toFloat(), h[5].toFloat(),
            h[6].toFloat(), h[7].toFloat(), 1f,
        )
    }

    fun projectPoint(h: List<Float>, p: Point2D): Point2D {
        if (h.size != 9) return p
        val w = h[6] * p.x + h[7] * p.y + h[8]
        if (abs(w) < 1e-6f) return p
        val x = (h[0] * p.x + h[1] * p.y + h[2]) / w
        val y = (h[3] * p.x + h[4] * p.y + h[5]) / w
        return Point2D(x, y)
    }

    /**
     * Checks whether a 4-corner quad is strictly convex and has non-degenerate area.
     */
    fun isQuadValid(tl: Point2D, tr: Point2D, br: Point2D, bl: Point2D, minArea: Float = 0.002f): Boolean {
        val pts = listOf(tl, tr, br, bl)
        var sign = 0f
        var area2 = 0f
        for (i in 0 until 4) {
            val a = pts[i]
            val b = pts[(i + 1) % 4]
            val c = pts[(i + 2) % 4]
            val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
            if (abs(cross) < 1e-6f) return false
            if (sign == 0f) sign = cross else if (sign * cross < 0f) return false
            area2 += a.x * b.y - b.x * a.y
        }
        return abs(area2) * 0.5f >= minArea
    }

    /**
     * Estimates 2D similarity transform (dx, dy, scale, rotationDeg) between matched feature pairs.
     */
    data class Motion2DEstimate(
        val dx: Float,
        val dy: Float,
        val scale: Float,
        val rotationDeg: Float,
        val inlierRatio: Float,
    )

    fun estimateSimilarity2D(prev: List<Point2D>, curr: List<Point2D>): Motion2DEstimate {
        val n = minOf(prev.size, curr.size)
        if (n == 0) return Motion2DEstimate(0f, 0f, 1f, 0f, 0f)
        if (n == 1) {
            return Motion2DEstimate(curr[0].x - prev[0].x, curr[0].y - prev[0].y, 1f, 0f, 1f)
        }

        val dxs = FloatArray(n) { curr[it].x - prev[it].x }.sorted()
        val dys = FloatArray(n) { curr[it].y - prev[it].y }.sorted()
        val medDx = dxs[n / 2]
        val medDy = dys[n / 2]

        val inliers = (0 until n).filter { i ->
            hypot(curr[i].x - prev[i].x - medDx, curr[i].y - prev[i].y - medDy) < 0.08f
        }
        val active = if (inliers.size >= 2) inliers else (0 until n).toList()
        val pCx = active.map { prev[it].x }.average().toFloat()
        val pCy = active.map { prev[it].y }.average().toFloat()
        val cCx = active.map { curr[it].x }.average().toFloat()
        val cCy = active.map { curr[it].y }.average().toFloat()

        var scaleSum = 0f
        var scaleCount = 0
        var sinSum = 0f
        var cosSum = 0f
        for (i in active) {
            val px = prev[i].x - pCx
            val py = prev[i].y - pCy
            val cx = curr[i].x - cCx
            val cy = curr[i].y - cCy
            val pDist = hypot(px, py)
            val cDist = hypot(cx, cy)
            if (pDist > 0.01f && cDist > 0.01f) {
                scaleSum += (cDist / pDist).coerceIn(0.8f, 1.25f)
                val dot = (px * cx + py * cy) / (pDist * cDist)
                val cross = (px * cy - py * cx) / (pDist * cDist)
                cosSum += dot
                sinSum += cross
                scaleCount++
            }
        }
        val scale = if (scaleCount > 0) (scaleSum / scaleCount).coerceIn(0.85f, 1.2f) else 1f
        val rotDeg = if (scaleCount > 0) Math.toDegrees(atan2(sinSum.toDouble(), cosSum.toDouble())).toFloat() else 0f
        return Motion2DEstimate(
            dx = medDx,
            dy = medDy,
            scale = scale,
            rotationDeg = rotDeg,
            inlierRatio = active.size.toFloat() / n.toFloat(),
        )
    }

    /**
     * Fits a horizontal-biased ground plane from a 3D point cloud using deterministic sampling.
     */
    fun fitGroundPlane(points: List<Vec3>): GroundPlane3D {
        if (points.size < 3) return GroundPlane3D(valid = false)
        var bestNormal = Vec3(0f, 1f, 0f)
        var bestOffset = 0f
        var bestInliers = 0
        val threshold = 0.25f
        val stride = maxOf(1, points.size / 12)
        val candidates = points.filterIndexed { i, _ -> i % stride == 0 }.take(12)

        for (i in 0 until candidates.size - 2) {
            val p0 = candidates[i]
            for (j in i + 1 until candidates.size - 1) {
                val p1 = candidates[j]
                val u = Vec3(p1.x - p0.x, p1.y - p0.y, p1.z - p0.z)
                for (k in j + 1 until candidates.size) {
                    val p2 = candidates[k]
                    val v = Vec3(p2.x - p0.x, p2.y - p0.y, p2.z - p0.z)
                    val nx = u.y * v.z - u.z * v.y
                    val ny = u.z * v.x - u.x * v.z
                    val nz = u.x * v.y - u.y * v.x
                    val len = sqrt(nx * nx + ny * ny + nz * nz)
                    if (len < 1e-4f) continue
                    var nnx = nx / len
                    var nny = ny / len
                    var nnz = nz / len
                    if (nny < 0f) { nnx = -nnx; nny = -nny; nnz = -nnz }
                    // Favor floor-like planes
                    if (nny < 0.35f) continue
                    val d = -(nnx * p0.x + nny * p0.y + nnz * p0.z)
                    val inliers = points.count { pt ->
                        abs(nnx * pt.x + nny * pt.y + nnz * pt.z + d) < threshold
                    }
                    if (inliers > bestInliers) {
                        bestInliers = inliers
                        bestNormal = Vec3(nnx, nny, nnz)
                        bestOffset = -d
                    }
                }
            }
        }
        return GroundPlane3D(
            valid = bestInliers >= 3,
            normal = bestNormal,
            offsetY = bestOffset,
            inlierCount = bestInliers,
        )
    }

    /**
     * Reprojects a 3D point into normalized screen space using a simple pinhole model.
     */
    fun projectToScreen(point: Vec3, camPos: Vec3, focalNorm: Float): Point2D? {
        val dz = point.z - camPos.z
        if (dz <= 0.1f) return null
        val x = 0.5f + ((point.x - camPos.x) * focalNorm) / dz
        val y = 0.5f + ((point.y - camPos.y) * focalNorm) / dz
        return Point2D(x, y)
    }

    /**
     * Computes RMSE reprojection error between observed 2D tracks and projected 3D points.
     */
    fun computeRmsePx(
        cloud: List<PointCloud3D>,
        frameW: Int,
        frameH: Int,
    ): Float {
        if (cloud.isEmpty()) return 0f
        val meanSq = cloud.map { it.reprojectionErrorPx * it.reprojectionErrorPx }.average()
        val scaleCheck = if (frameW > 0 && frameH > 0) 1.0 else 1.0
        return sqrt(meanSq * scaleCheck).toFloat()
    }
}
