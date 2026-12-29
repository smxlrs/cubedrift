package com.kubodrift.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.gl.ShapeModMeshBuilder
import com.kubodrift.app.gl.Square1MeshBuilder
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.square1.Square1State
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

private const val PREVIEW_TEX_SIZE = 320
private const val CAM_DIST = 11.2f
private const val STICKER_DEPTH_BIAS = 0.015f

// Exact match to CubeRenderer.defaultQuatWhite: Ry(-34°) followed by Rx(+26°)
private val CAM_YAW_RAD = (-34.0 * PI / 180.0).toFloat()
private val CAM_PITCH_RAD = (26.0 * PI / 180.0).toFloat()
private val CAM_COS_Y = cos(CAM_YAW_RAD)
private val CAM_SIN_Y = sin(CAM_YAW_RAD)
private val CAM_COS_P = cos(CAM_PITCH_RAD)
private val CAM_SIN_P = sin(CAM_PITCH_RAD)

// Pre-normalized lighting vectors matching CubeRenderer look & feel
private val LIGHT_KEY = normalizeConst(0.38f, 0.70f, 0.60f)
private val LIGHT_FILL = normalizeConst(-0.35f, 0.25f, 0.20f)

private fun normalizeConst(x: Float, y: Float, z: Float): FloatArray {
    val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-6f)
    return floatArrayOf(x / len, y / len, z / len)
}

private class SoftTri(
    val p0: FloatArray,
    val p1: FloatArray,
    val p2: FloatArray,
    val n: FloatArray,
    val r: Float,
    val g: Float,
    val b: Float,
    val isSticker: Boolean,
    val shininess: Float,
    val specStrength: Float
)

private class SoftPieceTris(
    val body: List<SoftTri>,
    val stickers: List<SoftTri>
)

/**
 * Per-pixel perspective-exact Z-buffer software rasterizer for crisp, artifact-free
 * 3D puzzle pattern thumbnails. Zero triangle strokes are emitted, eliminating all
 * diagonal slash lines and Painter's algorithm bleed-through.
 */
private class SoftwareZBuffer(
    private val width: Int,
    private val height: Int,
    private val camDist: Float,
    private val projScale: Float,
    private val cx: Float,
    private val cy: Float,
    private val topFaceYellow: Boolean
) {
    val pixels = IntArray(width * height)
    private val zbuf = FloatArray(width * height)

    fun drawTriangles(tris: List<SoftTri>, m: FloatArray?) {
        val flipZ = topFaceYellow
        val cosY = CAM_COS_Y; val sinY = CAM_SIN_Y
        val cosP = CAM_COS_P; val sinP = CAM_SIN_P
        val dist = camDist
        val ps = projScale
        val hcx = cx; val hcy = cy
        val w = width; val h = height
        val pxBuf = pixels; val zb = zbuf

        for (i in tris.indices) {
            val tri = tris[i]
            val p0 = tri.p0; val p1 = tri.p1; val p2 = tri.p2; val n = tri.n

            // Transform vertices into world -> optional yellow Z-180 -> camera space
            var wx0: Float; var wy0: Float; var wz0: Float
            var wx1: Float; var wy1: Float; var wz1: Float
            var wx2: Float; var wy2: Float; var wz2: Float
            var wnx: Float; var wny: Float; var wnz: Float

            if (m != null) {
                wx0 = m[0] * p0[0] + m[4] * p0[1] + m[8] * p0[2]
                wy0 = m[1] * p0[0] + m[5] * p0[1] + m[9] * p0[2]
                wz0 = m[2] * p0[0] + m[6] * p0[1] + m[10] * p0[2]

                wx1 = m[0] * p1[0] + m[4] * p1[1] + m[8] * p1[2]
                wy1 = m[1] * p1[0] + m[5] * p1[1] + m[9] * p1[2]
                wz1 = m[2] * p1[0] + m[6] * p1[1] + m[10] * p1[2]

                wx2 = m[0] * p2[0] + m[4] * p2[1] + m[8] * p2[2]
                wy2 = m[1] * p2[0] + m[5] * p2[1] + m[9] * p2[2]
                wz2 = m[2] * p2[0] + m[6] * p2[1] + m[10] * p2[2]

                wnx = m[0] * n[0] + m[4] * n[1] + m[8] * n[2]
                wny = m[1] * n[0] + m[5] * n[1] + m[9] * n[2]
                wnz = m[2] * n[0] + m[6] * n[1] + m[10] * n[2]
            } else {
                wx0 = p0[0]; wy0 = p0[1]; wz0 = p0[2]
                wx1 = p1[0]; wy1 = p1[1]; wz1 = p1[2]
                wx2 = p2[0]; wy2 = p2[1]; wz2 = p2[2]
                wnx = n[0]; wny = n[1]; wnz = n[2]
            }

            if (flipZ) {
                wx0 = -wx0; wy0 = -wy0
                wx1 = -wx1; wy1 = -wy1
                wx2 = -wx2; wy2 = -wy2
                wnx = -wnx; wny = -wny
            }

            // Ry(-34°) then Rx(+26°)
            val x0a = wx0 * cosY + wz0 * sinY
            val z0a = -wx0 * sinY + wz0 * cosY
            val y0c = wy0 * cosP - z0a * sinP
            val z0c = wy0 * sinP + z0a * cosP

            val x1a = wx1 * cosY + wz1 * sinY
            val z1a = -wx1 * sinY + wz1 * cosY
            val y1c = wy1 * cosP - z1a * sinP
            val z1c = wy1 * sinP + z1a * cosP

            val x2a = wx2 * cosY + wz2 * sinY
            val z2a = -wx2 * sinY + wz2 * cosY
            val y2c = wy2 * cosP - z2a * sinP
            val z2c = wy2 * sinP + z2a * cosP

            val nxa = wnx * cosY + wnz * sinY
            val nza = -wnx * sinY + wnz * cosY
            val nyc = wny * cosP - nza * sinP
            val nzc = wny * sinP + nza * cosP

            // Perspective backface cull with tiny negative margin to avoid silhouette pinholes
            val midX = (x0a + x1a + x2a) * (1f / 3f)
            val midY = (y0c + y1c + y2c) * (1f / 3f)
            val midZ = (z0c + z1c + z2c) * (1f / 3f)
            val vx = -midX
            val vy = -midY
            val vz = dist - midZ
            val nLen = sqrt(nxa * nxa + nyc * nyc + nzc * nzc).coerceAtLeast(1e-6f)
            val nx = nxa / nLen
            val ny = nyc / nLen
            val nz = nzc / nLen
            val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-6f)
            val vxn = vx / vLen
            val vyn = vy / vLen
            val vzn = vz / vLen
            if (nx * vxn + ny * vyn + nz * vzn <= -0.05f) continue

            // Blinn-Phong lighting matching CubeRenderer
            val diffKey = (nx * LIGHT_KEY[0] + ny * LIGHT_KEY[1] + nz * LIGHT_KEY[2]).coerceAtLeast(0f)
            val diffFill = (nx * LIGHT_FILL[0] + ny * LIGHT_FILL[1] + nz * LIGHT_FILL[2]).coerceAtLeast(0f)
            val hx = LIGHT_KEY[0] + vxn
            val hy = LIGHT_KEY[1] + vyn
            val hz = LIGHT_KEY[2] + vzn
            val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-6f)
            val nDotH = (nx * (hx / hLen) + ny * (hy / hLen) + nz * (hz / hLen)).coerceAtLeast(0f)
            val spec = if (tri.specStrength > 0f && diffKey > 0f) {
                nDotH.pow(tri.shininess) * tri.specStrength
            } else 0f

            val baseAmbient = if (tri.isSticker) 0.56f else 0.44f
            val diffScale = if (tri.isSticker) 0.46f else 0.42f
            val fillScale = if (tri.isSticker) 0.14f else 0.12f
            val shade = baseAmbient + diffScale * diffKey + fillScale * diffFill

            val rf = (tri.r * shade + spec).coerceIn(0f, 1f)
            val gf = (tri.g * shade + spec).coerceIn(0f, 1f)
            val bf = (tri.b * shade + spec).coerceIn(0f, 1f)
            val argb = (0xFF shl 24) or
                (((rf * 255f + 0.5f).toInt().coerceIn(0, 255)) shl 16) or
                (((gf * 255f + 0.5f).toInt().coerceIn(0, 255)) shl 8) or
                ((bf * 255f + 0.5f).toInt().coerceIn(0, 255))

            // Slight camera-space depth bias pushes stickers cleanly above their own body faces
            val bias = if (tri.isSticker) STICKER_DEPTH_BIAS else 0f
            val iw0 = 1f / (dist - (z0c + bias)).coerceAtLeast(0.5f)
            val iw1 = 1f / (dist - (z1c + bias)).coerceAtLeast(0.5f)
            val iw2 = 1f / (dist - (z2c + bias)).coerceAtLeast(0.5f)

            var ax = hcx + x0a * ps * iw0
            var ay = hcy - y0c * ps * iw0
            var aiw = iw0
            var bx = hcx + x1a * ps * iw1
            var by = hcy - y1c * ps * iw1
            var biw = iw1
            var cx3 = hcx + x2a * ps * iw2
            var cy3 = hcy - y2c * ps * iw2
            var ciw = iw2

            var area = (bx - ax) * (cy3 - ay) - (cx3 - ax) * (by - ay)
            if (abs(area) < 1e-4f) continue
            if (area < 0f) {
                val tx = bx; bx = cx3; cx3 = tx
                val ty = by; by = cy3; cy3 = ty
                val tiw = biw; biw = ciw; ciw = tiw
                area = -area
            }
            val invArea = 1f / area

            val minX = max(0, min(ax, min(bx, cx3)).toInt())
            val maxX = min(w - 1, (max(ax, max(bx, cx3)) + 1f).toInt())
            val minY = max(0, min(ay, min(by, cy3)).toInt())
            val maxY = min(h - 1, (max(ay, max(by, cy3)) + 1f).toInt())
            if (minX > maxX || minY > maxY) continue

            val cbX = cx3 - bx; val cbY = cy3 - by
            val acX = ax - cx3; val acY = ay - cy3
            val baX = bx - ax; val baY = by - ay

            for (py in minY..maxY) {
                val pyf = py + 0.5f
                val rowOff = py * w
                for (px in minX..maxX) {
                    val pxf = px + 0.5f
                    val w0 = cbX * (pyf - by) - cbY * (pxf - bx)
                    if (w0 < -0.001f) continue
                    val w1 = acX * (pyf - cy3) - acY * (pxf - cx3)
                    if (w1 < -0.001f) continue
                    val w2 = baX * (pyf - ay) - baY * (pxf - ax)
                    if (w2 < -0.001f) continue
                    val invW = (w0 * aiw + w1 * biw + w2 * ciw) * invArea
                    val idx = rowOff + px
                    if (invW > zb[idx]) {
                        zb[idx] = invW
                        pxBuf[idx] = argb
                    }
                }
            }
        }
    }

    fun toImageBitmap(): ImageBitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private object Software3DGeometry {
    private const val EPS = 1e-4f
    private const val SHRINK = 0.955f
    private const val MIRROR_CUT = 0.48f
    private const val MIRROR_STICKER_INSET = 0.84f
    private const val MIRROR_STICKER_LIFT = 0.020f

    // Mastermorphix matching ShapeModMeshBuilder constants (SUBDIV=10 for smooth silhouette)
    private const val MORPH_CUT = ShapeModMeshBuilder.MORPH_CUT
    private const val MORPH_FACE_R = 1.61f
    private const val MORPH_SPHERE_K = 1.50f
    private const val MORPH_SPHERE_R = MORPH_FACE_R + MORPH_SPHERE_K
    private const val MORPH_SPHERE_C = MORPH_SPHERE_R * MORPH_SPHERE_R - MORPH_SPHERE_K * MORPH_SPHERE_K
    private const val MORPH_BODY_GAP = 0.018f
    private const val MORPH_STICKER_CUT_INSET = 0.056f
    private const val MORPH_STICKER_RIDGE_INSET = 0.066f
    private const val MORPH_STICKER_LIFT = 0.024f
    private const val MORPH_SUBDIV = 10

    private val INV_SQRT3 = (1.0 / sqrt(3.0)).toFloat()
    private val TET_NORMALS = arrayOf(
        floatArrayOf(INV_SQRT3, -INV_SQRT3, INV_SQRT3),
        floatArrayOf(INV_SQRT3, INV_SQRT3, -INV_SQRT3),
        floatArrayOf(-INV_SQRT3, INV_SQRT3, INV_SQRT3),
        floatArrayOf(-INV_SQRT3, -INV_SQRT3, -INV_SQRT3)
    )
    private val MORPH_SPHERE_CENTERS = Array(4) { fi ->
        val n = TET_NORMALS[fi]
        floatArrayOf(-n[0] * MORPH_SPHERE_K, -n[1] * MORPH_SPHERE_K, -n[2] * MORPH_SPHERE_K)
    }
    private val MORPH_COLORS = arrayOf(
        floatArrayOf(0.08f, 0.72f, 0.32f), // Green
        floatArrayOf(0.92f, 0.22f, 0.24f), // Red
        floatArrayOf(0.14f, 0.44f, 0.92f), // Blue
        floatArrayOf(0.98f, 0.82f, 0.12f)  // Yellow
    )

    // Dark body & core matching CubeRenderer / ShapeModMeshBuilder
    private val BODY_RGB = floatArrayOf(0.086f, 0.098f, 0.133f) // #161922
    private val CORE_RGB = floatArrayOf(0.065f, 0.075f, 0.102f)

    // Brushed metallic titanium/silver tints matching ShapeModMeshBuilder.kt
    private val SILVER_U = floatArrayOf(0.86f, 0.89f, 0.94f)
    private val SILVER_D = floatArrayOf(0.71f, 0.75f, 0.82f)
    private val SILVER_R = floatArrayOf(0.82f, 0.84f, 0.89f)
    private val SILVER_L = floatArrayOf(0.74f, 0.78f, 0.85f)
    private val SILVER_F = floatArrayOf(0.80f, 0.85f, 0.92f)
    private val SILVER_B = floatArrayOf(0.70f, 0.76f, 0.86f)

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun add(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
    private fun scale(a: FloatArray, s: Float) = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )
    private fun norm(v: FloatArray): FloatArray {
        val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
    }
    private fun avg(pts: List<FloatArray>): FloatArray {
        var sx = 0f; var sy = 0f; var sz = 0f
        for (p in pts) { sx += p[0]; sy += p[1]; sz += p[2] }
        val inv = 1f / pts.size.coerceAtLeast(1)
        return floatArrayOf(sx * inv, sy * inv, sz * inv)
    }
    private fun shrinkPt(p: FloatArray, c: FloatArray, f: Float) = floatArrayOf(
        c[0] + (p[0] - c[0]) * f,
        c[1] + (p[1] - c[1]) * f,
        c[2] + (p[2] - c[2]) * f
    )
    private fun dedupPoints(pts: List<FloatArray>, eps: Float = 1.5e-3f): List<FloatArray> {
        val out = ArrayList<FloatArray>(pts.size)
        val eps2 = eps * eps
        for (p in pts) {
            if (out.none { q ->
                    val dx = p[0] - q[0]; val dy = p[1] - q[1]; val dz = p[2] - q[2]
                    dx * dx + dy * dy + dz * dz < eps2
                }
            ) out.add(p)
        }
        return out
    }
    private fun sortPolygonCCW(pts: List<FloatArray>, normal: FloatArray): List<FloatArray> {
        val c = avg(pts)
        val ref = if (abs(normal[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = norm(cross(ref, normal))
        val v = norm(cross(normal, u))
        return pts.sortedBy { p ->
            val d = sub(p, c)
            atan2(dot(d, v).toDouble(), dot(d, u).toDouble())
        }
    }
    private fun clipPolygon(poly: List<FloatArray>, n: FloatArray, d: Float): List<FloatArray> {
        val out = ArrayList<FloatArray>(poly.size + 1)
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[(i + 1) % poly.size]
            val da = dot(a, n) - d
            val db = dot(b, n) - d
            val inA = da <= EPS
            val inB = db <= EPS
            if (inA) out.add(a)
            if (inA != inB) {
                val t = (da / (da - db)).coerceIn(0f, 1f)
                out.add(floatArrayOf(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t))
            }
        }
        return dedupPoints(out)
    }

    private fun boxPolys(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float): List<List<FloatArray>> = listOf(
        listOf(floatArrayOf(x0, y1, z0), floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0)), // 0: +Y (U)
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1)), // 1: -Y (D)
        listOf(floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y0, z1)), // 2: +X (R)
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0)), // 3: -X (L)
        listOf(floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1)), // 4: +Z (F)
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y0, z0))  // 5: -Z (B)
    )

    private fun buildCoreTris(half: Float): List<SoftTri> {
        val polys = boxPolys(-half, half, -half, half, -half, half)
        val out = ArrayList<SoftTri>(12)
        val origin = floatArrayOf(0f, 0f, 0f)
        for (poly in polys) {
            val n = norm(cross(sub(poly[1], poly[0]), sub(poly[2], poly[0])))
            val fixedN = if (dot(n, sub(avg(poly), origin)) < 0f) scale(n, -1f) else n
            out.add(SoftTri(poly[0], poly[1], poly[2], fixedN, CORE_RGB[0], CORE_RGB[1], CORE_RGB[2], false, 18f, 0.08f))
            out.add(SoftTri(poly[0], poly[2], poly[3], fixedN, CORE_RGB[0], CORE_RGB[1], CORE_RGB[2], false, 18f, 0.08f))
        }
        return out
    }

    private fun buildInsetStickerTris(
        poly: List<FloatArray>,
        faceNormal: FloatArray,
        bodyCentroid: FloatArray,
        shrink: Float,
        inset: Float,
        lift: Float,
        r: Float, g: Float, b: Float,
        shininess: Float,
        specStrength: Float
    ): List<SoftTri> {
        val shrunk = poly.map { shrinkPt(it, bodyCentroid, shrink) }
        val sc = avg(shrunk)
        val pts = shrunk.map { add(shrinkPt(it, sc, inset), scale(faceNormal, lift)) }
        val out = ArrayList<SoftTri>(pts.size - 2)
        val p0 = pts[0]
        for (k in 1 until pts.size - 1) {
            out.add(SoftTri(p0, pts[k], pts[k + 1], faceNormal, r, g, b, true, shininess, specStrength))
        }
        return out
    }

    val mirrorCore: List<SoftTri> by lazy { buildCoreTris(MIRROR_CUT) }
    val morphCore: List<SoftTri> by lazy { buildCoreTris(MORPH_CUT) }

    val mirrorPieces: Array<SoftPieceTris?> by lazy {
        val xBounds = floatArrayOf(-1.10f, -MIRROR_CUT, MIRROR_CUT, 1.90f)
        val yBounds = floatArrayOf(-1.88f, -MIRROR_CUT, MIRROR_CUT, 1.12f)
        val zBounds = floatArrayOf(-1.16f, -MIRROR_CUT, MIRROR_CUT, 1.84f)
        val pieces = arrayOfNulls<SoftPieceTris>(27)
        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val x0 = xBounds[ix]; val x1 = xBounds[ix + 1]
                    val y0 = yBounds[iy]; val y1 = yBounds[iy + 1]
                    val z0 = zBounds[iz]; val z1 = zBounds[iz + 1]
                    val polys = boxPolys(x0, x1, y0, y1, z0, z1)
                    val centroid = floatArrayOf((x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)
                    val bodyTris = ArrayList<SoftTri>(12)
                    for (poly in polys) {
                        val sp = poly.map { shrinkPt(it, centroid, SHRINK) }
                        val n = norm(cross(sub(sp[1], sp[0]), sub(sp[2], sp[0])))
                        val fixedN = if (dot(n, sub(avg(sp), centroid)) < 0f) scale(n, -1f) else n
                        bodyTris.add(SoftTri(sp[0], sp[1], sp[2], fixedN, BODY_RGB[0], BODY_RGB[1], BODY_RGB[2], false, 42f, 0.22f))
                        bodyTris.add(SoftTri(sp[0], sp[2], sp[3], fixedN, BODY_RGB[0], BODY_RGB[1], BODY_RGB[2], false, 42f, 0.22f))
                    }
                    val stickerTris = ArrayList<SoftTri>(6)
                    if (iy == 2) stickerTris.addAll(buildInsetStickerTris(polys[0], floatArrayOf(0f, 1f, 0f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_U[0], SILVER_U[1], SILVER_U[2], 48f, 0.55f))
                    if (iy == 0) stickerTris.addAll(buildInsetStickerTris(polys[1], floatArrayOf(0f, -1f, 0f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_D[0], SILVER_D[1], SILVER_D[2], 48f, 0.55f))
                    if (ix == 2) stickerTris.addAll(buildInsetStickerTris(polys[2], floatArrayOf(1f, 0f, 0f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_R[0], SILVER_R[1], SILVER_R[2], 48f, 0.55f))
                    if (ix == 0) stickerTris.addAll(buildInsetStickerTris(polys[3], floatArrayOf(-1f, 0f, 0f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_L[0], SILVER_L[1], SILVER_L[2], 48f, 0.55f))
                    if (iz == 2) stickerTris.addAll(buildInsetStickerTris(polys[4], floatArrayOf(0f, 0f, 1f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_F[0], SILVER_F[1], SILVER_F[2], 48f, 0.55f))
                    if (iz == 0) stickerTris.addAll(buildInsetStickerTris(polys[5], floatArrayOf(0f, 0f, -1f), centroid, SHRINK, MIRROR_STICKER_INSET, MIRROR_STICKER_LIFT, SILVER_B[0], SILVER_B[1], SILVER_B[2], 48f, 0.55f))
                    pieces[ix * 9 + iy * 3 + iz] = SoftPieceTris(bodyTris, stickerTris)
                }
            }
        }
        pieces
    }

    private fun projectOntoMorphSphere(q: FloatArray, faceIdx: Int): FloatArray {
        val u = norm(q)
        val s = dot(u, TET_NORMALS[faceIdx])
        val disc = (MORPH_SPHERE_K * MORPH_SPHERE_K * s * s + MORPH_SPHERE_C).coerceAtLeast(0f)
        return scale(u, -MORPH_SPHERE_K * s + sqrt(disc))
    }

    private fun clipSegmentAgainstMorphSpheres(pA: FloatArray, pB: FloatArray): List<FloatArray> {
        val d = sub(pB, pA)
        val a = dot(d, d)
        if (a < 1e-8f) return emptyList()
        val r2 = MORPH_SPHERE_R * MORPH_SPHERE_R
        var tMin = 0f
        var tMax = 1f
        for (fi in 0..3) {
            val m = sub(pA, MORPH_SPHERE_CENTERS[fi])
            val b = 2f * dot(m, d)
            val c = dot(m, m) - r2
            val disc = b * b - 4f * a * c
            if (disc < 0f) return emptyList()
            val sq = sqrt(disc)
            val t0 = (-b - sq) / (2f * a)
            val t1 = (-b + sq) / (2f * a)
            if (t0 > tMin) tMin = t0
            if (t1 < tMax) tMax = t1
            if (tMin > tMax) return emptyList()
        }
        return if (tMax - tMin > 1e-4f) listOf(add(pA, scale(d, tMin)), add(pA, scale(d, tMax)))
        else listOf(add(pA, scale(d, 0.5f * (tMin + tMax))))
    }

    val mastermorphixPieces: Array<SoftPieceTris?> by lazy {
        val rawFaceVerts = arrayOf(
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(-1f, -1f, 1f)),
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(1f, -1f, -1f)),
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, -1f, 1f), floatArrayOf(-1f, 1f, -1f)),
            arrayOf(floatArrayOf(1f, -1f, -1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(-1f, -1f, 1f))
        )
        val faceMeshes = Array(4) { fi ->
            val v0 = rawFaceVerts[fi][0]
            var v1 = rawFaceVerts[fi][1]
            var v2 = rawFaceVerts[fi][2]
            if (dot(cross(sub(v1, v0), sub(v2, v0)), TET_NORMALS[fi]) < 0f) {
                val tmp = v1; v1 = v2; v2 = tmp
            }
            val grid = Array(MORPH_SUBDIV + 1) { i ->
                Array(MORPH_SUBDIV - i + 1) { j ->
                    val k = MORPH_SUBDIV - i - j
                    val q = floatArrayOf(
                        (v0[0] * k + v1[0] * i + v2[0] * j) / MORPH_SUBDIV,
                        (v0[1] * k + v1[1] * i + v2[1] * j) / MORPH_SUBDIV,
                        (v0[2] * k + v1[2] * i + v2[2] * j) / MORPH_SUBDIV
                    )
                    projectOntoMorphSphere(q, fi)
                }
            }
            val tris = ArrayList<List<FloatArray>>(MORPH_SUBDIV * MORPH_SUBDIV)
            for (i in 0 until MORPH_SUBDIV) {
                for (j in 0 until MORPH_SUBDIV - i) {
                    val a = grid[i][j]; val b = grid[i + 1][j]; val c = grid[i][j + 1]
                    tris.add(listOf(a, b, c))
                    if (j + 1 < MORPH_SUBDIV - i) tris.add(listOf(b, grid[i + 1][j + 1], c))
                }
            }
            tris
        }
        val ridgePlanes = Array(4) { fi ->
            ArrayList<FloatArray>(3).apply {
                for (j in 0..3) if (j != fi) add(sub(TET_NORMALS[j], TET_NORMALS[fi]))
            }
        }
        val nxNeg = floatArrayOf(-1f, 0f, 0f); val nxPos = floatArrayOf(1f, 0f, 0f)
        val nyNeg = floatArrayOf(0f, -1f, 0f); val nyPos = floatArrayOf(0f, 1f, 0f)
        val nzNeg = floatArrayOf(0f, 0f, -1f); val nzPos = floatArrayOf(0f, 0f, 1f)

        val pieces = arrayOfNulls<SoftPieceTris>(27)
        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val x0 = when (ix) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_BODY_GAP; else -> MORPH_CUT + MORPH_BODY_GAP }
                    val x1 = when (ix) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_BODY_GAP; else -> -MORPH_CUT - MORPH_BODY_GAP }
                    val y0 = when (iy) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_BODY_GAP; else -> MORPH_CUT + MORPH_BODY_GAP }
                    val y1 = when (iy) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_BODY_GAP; else -> -MORPH_CUT - MORPH_BODY_GAP }
                    val z0 = when (iz) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_BODY_GAP; else -> MORPH_CUT + MORPH_BODY_GAP }
                    val z1 = when (iz) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_BODY_GAP; else -> -MORPH_CUT - MORPH_BODY_GAP }

                    val bodyTris = ArrayList<SoftTri>()
                    val stickerTris = ArrayList<SoftTri>()
                    val capPts = Array(6) { ArrayList<FloatArray>() }

                    for (fi in 0..3) {
                        val center = MORPH_SPHERE_CENTERS[fi]
                        for (rawTri in faceMeshes[fi]) {
                            var poly = clipPolygon(rawTri, nxNeg, -x0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nxPos, x1)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nyNeg, -y0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nyPos, y1)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nzNeg, -z0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nzPos, z1)
                            if (poly.size < 3) continue

                            for (p in poly) {
                                if (abs(x0) < 2.0f && abs(p[0] - x0) < 3e-3f) capPts[0].add(p)
                                if (abs(x1) < 2.0f && abs(p[0] - x1) < 3e-3f) capPts[1].add(p)
                                if (abs(y0) < 2.0f && abs(p[1] - y0) < 3e-3f) capPts[2].add(p)
                                if (abs(y1) < 2.0f && abs(p[1] - y1) < 3e-3f) capPts[3].add(p)
                                if (abs(z0) < 2.0f && abs(p[2] - z0) < 3e-3f) capPts[4].add(p)
                                if (abs(z1) < 2.0f && abs(p[2] - z1) < 3e-3f) capPts[5].add(p)
                            }
                            val p0 = poly[0]
                            for (k in 1 until poly.size - 1) {
                                val p1 = poly[k]; val p2 = poly[k + 1]
                                val n = norm(sub(avg(listOf(p0, p1, p2)), center))
                                bodyTris.add(SoftTri(p0, p1, p2, n, BODY_RGB[0], BODY_RGB[1], BODY_RGB[2], false, 42f, 0.22f))
                            }
                        }
                    }

                    fun addCap(idx: Int, planeVal: Float, outward: FloatArray, axis: Int) {
                        if (abs(planeVal) >= 2.0f) return
                        val pts = capPts[idx]
                        val rect = when (axis) {
                            0 -> arrayOf(floatArrayOf(planeVal, y0, z0), floatArrayOf(planeVal, y1, z0), floatArrayOf(planeVal, y1, z1), floatArrayOf(planeVal, y0, z1))
                            1 -> arrayOf(floatArrayOf(x0, planeVal, z0), floatArrayOf(x1, planeVal, z0), floatArrayOf(x1, planeVal, z1), floatArrayOf(x0, planeVal, z1))
                            else -> arrayOf(floatArrayOf(x0, y0, planeVal), floatArrayOf(x1, y0, planeVal), floatArrayOf(x1, y1, planeVal), floatArrayOf(x0, y1, planeVal))
                        }
                        for (e in 0..3) pts.addAll(clipSegmentAgainstMorphSpheres(rect[e], rect[(e + 1) % 4]))
                        val dedup = dedupPoints(pts, 3e-3f)
                        if (dedup.size < 3) return
                        val sorted = sortPolygonCCW(dedup, outward)
                        val p0 = sorted[0]
                        for (k in 1 until sorted.size - 1) {
                            bodyTris.add(SoftTri(p0, sorted[k], sorted[k + 1], outward, BODY_RGB[0], BODY_RGB[1], BODY_RGB[2], false, 42f, 0.22f))
                        }
                    }
                    addCap(0, x0, nxNeg, 0); addCap(1, x1, nxPos, 0)
                    addCap(2, y0, nyNeg, 1); addCap(3, y1, nyPos, 1)
                    addCap(4, z0, nzNeg, 2); addCap(5, z1, nzPos, 2)

                    val sx0 = when (ix) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sx1 = when (ix) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }
                    val sy0 = when (iy) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sy1 = when (iy) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }
                    val sz0 = when (iz) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sz1 = when (iz) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }

                    for (fi in 0..3) {
                        val center = MORPH_SPHERE_CENTERS[fi]
                        val col = MORPH_COLORS[fi]
                        for (rawTri in faceMeshes[fi]) {
                            var poly = clipPolygon(rawTri, nxNeg, -sx0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nxPos, sx1)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nyNeg, -sy0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nyPos, sy1)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nzNeg, -sz0)
                            if (poly.size < 3) continue
                            poly = clipPolygon(poly, nzPos, sz1)
                            if (poly.size < 3) continue
                            var ok = true
                            for (rn in ridgePlanes[fi]) {
                                poly = clipPolygon(poly, rn, -MORPH_STICKER_RIDGE_INSET)
                                if (poly.size < 3) { ok = false; break }
                            }
                            if (!ok) continue
                            val lifted = poly.map { p -> add(p, scale(norm(sub(p, center)), MORPH_STICKER_LIFT)) }
                            val p0 = lifted[0]
                            for (k in 1 until lifted.size - 1) {
                                val p1 = lifted[k]; val p2 = lifted[k + 1]
                                val n = norm(sub(avg(listOf(p0, p1, p2)), center))
                                stickerTris.add(SoftTri(p0, p1, p2, n, col[0], col[1], col[2], true, 64f, 0.34f))
                            }
                        }
                    }
                    pieces[ix * 9 + iy * 3 + iz] = SoftPieceTris(bodyTris, stickerTris)
                }
            }
        }
        pieces
    }

    // ---- Square-1 3D prism templates (exact match to Square1MeshBuilder) ----
    private const val SQ_H = Square1MeshBuilder.H
    private const val SQ_Y0 = 0.50f
    private const val SQ_Y1 = 1.50f
    private const val SQ_EQ = 0.50f
    private const val SQ_SHRINK = 0.965f
    private const val SQ_INSET = 0.84f
    private const val SQ_LIFT = 0.024f

    private fun buildPrismTris(base2D: List<Pair<Float, Float>>, y0: Float, y1: Float): Pair<List<SoftTri>, FloatArray> {
        val bot = base2D.map { (x, z) -> floatArrayOf(x, y0, z) }
        val top = base2D.map { (x, z) -> floatArrayOf(x, y1, z) }
        val centroid = avg(bot + top)
        val polys = ArrayList<List<FloatArray>>(base2D.size + 2)
        polys.add(top); polys.add(bot.asReversed())
        for (i in base2D.indices) {
            val j = (i + 1) % base2D.size
            polys.add(listOf(bot[i], bot[j], top[j], top[i]))
        }
        val tris = ArrayList<SoftTri>()
        for (poly in polys) {
            val sp = poly.map { shrinkPt(it, centroid, SQ_SHRINK) }
            val n = norm(cross(sub(sp[1], sp[0]), sub(sp[2], sp[0])))
            val fn = if (dot(n, sub(avg(sp), centroid)) < 0f) scale(n, -1f) else n
            val p0 = sp[0]
            for (k in 1 until sp.size - 1) {
                tris.add(SoftTri(p0, sp[k], sp[k + 1], fn, BODY_RGB[0], BODY_RGB[1], BODY_RGB[2], false, 42f, 0.22f))
            }
        }
        return tris to centroid
    }

    private fun buildSq1StickerTris(poly: List<FloatArray>, faceNormal: FloatArray, bodyCentroid: FloatArray, color: Color): List<SoftTri> =
        buildInsetStickerTris(poly, faceNormal, bodyCentroid, SQ_SHRINK, SQ_INSET, SQ_LIFT, color.red, color.green, color.blue, 64f, 0.34f)

    private val sqRad15 = 15.0 * PI / 180.0
    private val sqRad30 = 30.0 * PI / 180.0
    private val sqTan15 = tan(sqRad15).toFloat()
    private val sqCos15 = cos(sqRad15).toFloat()
    private val sqSin30 = sin(sqRad30).toFloat()
    private val sqCos30 = cos(sqRad30).toFloat()

    class Sq1EdgeTemplate(val body: List<SoftTri>, val capPoly: List<FloatArray>, val outerPoly: List<FloatArray>, val centroid: FloatArray)
    class Sq1CornerTemplate(val body: List<SoftTri>, val capPoly: List<FloatArray>, val leftPoly: List<FloatArray>, val leftN: FloatArray, val rightPoly: List<FloatArray>, val rightN: FloatArray, val centroid: FloatArray)

    val sq1Edge: Sq1EdgeTemplate by lazy {
        val ex = SQ_H * sqTan15
        val base = listOf(0f to 0f, -ex to SQ_H, ex to SQ_H)
        val (body, c) = buildPrismTris(base, SQ_Y0, SQ_Y1)
        val cap = base.map { (x, z) -> floatArrayOf(x, SQ_Y1, z) }
        val outer = listOf(floatArrayOf(-ex, SQ_Y0, SQ_H), floatArrayOf(ex, SQ_Y0, SQ_H), floatArrayOf(ex, SQ_Y1, SQ_H), floatArrayOf(-ex, SQ_Y1, SQ_H))
        Sq1EdgeTemplate(body, cap, outer, c)
    }

    val sq1Corner: Sq1CornerTemplate by lazy {
        val rMid = SQ_H / sqCos15
        val lx = -rMid * sqSin30; val lz = rMid * sqCos30
        val rx = rMid * sqSin30; val rz = rMid * sqCos30
        val tipZ = SQ_H * sqrt(2f)
        val base = listOf(0f to 0f, lx to lz, 0f to tipZ, rx to rz)
        val (body, c) = buildPrismTris(base, SQ_Y0, SQ_Y1)
        val cap = base.map { (x, z) -> floatArrayOf(x, SQ_Y1, z) }
        val lp = listOf(floatArrayOf(lx, SQ_Y0, lz), floatArrayOf(0f, SQ_Y0, tipZ), floatArrayOf(0f, SQ_Y1, tipZ), floatArrayOf(lx, SQ_Y1, lz))
        val lnRaw = norm(floatArrayOf(lz - tipZ, 0f, -lx))
        val ln = if (dot(lnRaw, avg(lp)) < 0f) scale(lnRaw, -1f) else lnRaw
        val rp = listOf(floatArrayOf(0f, SQ_Y0, tipZ), floatArrayOf(rx, SQ_Y0, rz), floatArrayOf(rx, SQ_Y1, rz), floatArrayOf(0f, SQ_Y1, tipZ))
        val rnRaw = norm(floatArrayOf(tipZ - rz, 0f, rx))
        val rn = if (dot(rnRaw, avg(rp)) < 0f) scale(rnRaw, -1f) else rnRaw
        Sq1CornerTemplate(body, cap, lp, ln, rp, rn, c)
    }

    val sq1EqLeft: List<SoftTri> by lazy {
        val dx = SQ_H * sqTan15
        val base = listOf(-SQ_H to -SQ_H, -dx to -SQ_H, dx to SQ_H, -SQ_H to SQ_H)
        val (body, c) = buildPrismTris(base, -SQ_EQ, SQ_EQ)
        val s = ArrayList<SoftTri>(body)
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(-SQ_H, -SQ_EQ, SQ_H), floatArrayOf(dx, -SQ_EQ, SQ_H), floatArrayOf(dx, SQ_EQ, SQ_H), floatArrayOf(-SQ_H, SQ_EQ, SQ_H)), floatArrayOf(0f, 0f, 1f), c, CubeColor.F.composeColor))
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(-SQ_H, -SQ_EQ, -SQ_H), floatArrayOf(-SQ_H, -SQ_EQ, SQ_H), floatArrayOf(-SQ_H, SQ_EQ, SQ_H), floatArrayOf(-SQ_H, SQ_EQ, -SQ_H)), floatArrayOf(-1f, 0f, 0f), c, CubeColor.L.composeColor))
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(-dx, -SQ_EQ, -SQ_H), floatArrayOf(-SQ_H, -SQ_EQ, -SQ_H), floatArrayOf(-SQ_H, SQ_EQ, -SQ_H), floatArrayOf(-dx, SQ_EQ, -SQ_H)), floatArrayOf(0f, 0f, -1f), c, CubeColor.B.composeColor))
        s
    }

    val sq1EqRight: List<SoftTri> by lazy {
        val dx = SQ_H * sqTan15
        val base = listOf(-dx to -SQ_H, SQ_H to -SQ_H, SQ_H to SQ_H, dx to SQ_H)
        val (body, c) = buildPrismTris(base, -SQ_EQ, SQ_EQ)
        val s = ArrayList<SoftTri>(body)
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(dx, -SQ_EQ, SQ_H), floatArrayOf(SQ_H, -SQ_EQ, SQ_H), floatArrayOf(SQ_H, SQ_EQ, SQ_H), floatArrayOf(dx, SQ_EQ, SQ_H)), floatArrayOf(0f, 0f, 1f), c, CubeColor.F.composeColor))
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(SQ_H, -SQ_EQ, SQ_H), floatArrayOf(SQ_H, -SQ_EQ, -SQ_H), floatArrayOf(SQ_H, SQ_EQ, -SQ_H), floatArrayOf(SQ_H, SQ_EQ, SQ_H)), floatArrayOf(1f, 0f, 0f), c, CubeColor.R.composeColor))
        s.addAll(buildSq1StickerTris(listOf(floatArrayOf(SQ_H, -SQ_EQ, -SQ_H), floatArrayOf(-dx, -SQ_EQ, -SQ_H), floatArrayOf(-dx, SQ_EQ, -SQ_H), floatArrayOf(SQ_H, SQ_EQ, -SQ_H)), floatArrayOf(0f, 0f, -1f), c, CubeColor.B.composeColor))
        s
    }

    fun buildSq1CornerTris(cap: Color, left: Color, right: Color): List<SoftTri> {
        val t = sq1Corner
        val out = ArrayList<SoftTri>(t.body.size + 6)
        out.addAll(t.body)
        out.addAll(buildSq1StickerTris(t.capPoly, floatArrayOf(0f, 1f, 0f), t.centroid, cap))
        out.addAll(buildSq1StickerTris(t.leftPoly, t.leftN, t.centroid, left))
        out.addAll(buildSq1StickerTris(t.rightPoly, t.rightN, t.centroid, right))
        return out
    }

    fun buildSq1EdgeTris(cap: Color, outer: Color): List<SoftTri> {
        val t = sq1Edge
        val out = ArrayList<SoftTri>(t.body.size + 4)
        out.addAll(t.body)
        out.addAll(buildSq1StickerTris(t.capPoly, floatArrayOf(0f, 1f, 0f), t.centroid, cap))
        out.addAll(buildSq1StickerTris(t.outerPoly, floatArrayOf(0f, 0f, 1f), t.centroid, outer))
        return out
    }

    val sqSliceAxis = Square1MeshBuilder.SLICE_AXIS
}

private fun makeAxisRotMat(deg: Float, ax: Float, ay: Float, az: Float): FloatArray {
    val rad = deg * PI.toFloat() / 180f
    val c = cos(rad); val s = sin(rad); val t = 1f - c
    return floatArrayOf(
        t * ax * ax + c, t * ax * ay + s * az, t * ax * az - s * ay, 0f,
        t * ax * ay - s * az, t * ay * ay + c, t * ay * az + s * ax, 0f,
        t * ax * az + s * ay, t * ay * az - s * ax, t * az * az + c, 0f,
        0f, 0f, 0f, 1f
    )
}

private fun mul4x4(a: FloatArray, b: FloatArray): FloatArray {
    val r = FloatArray(16)
    for (col in 0..3) {
        for (row in 0..3) {
            r[col * 4 + row] =
                a[row] * b[col * 4] +
                a[4 + row] * b[col * 4 + 1] +
                a[8 + row] * b[col * 4 + 2] +
                a[12 + row] * b[col * 4 + 3]
        }
    }
    return r
}

@Composable
private fun DrawCachedBitmap(bitmap: ImageBitmap, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val side = minOf(size.width, size.height).toInt().coerceAtLeast(1)
        val ox = ((size.width - side) * 0.5f).toInt()
        val oy = ((size.height - side) * 0.5f).toInt()
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(ox, oy),
            dstSize = IntSize(side, side),
            filterQuality = FilterQuality.Medium
        )
    }
}

private fun renderMirrorBitmap(state: SuperCube3x3State, topFaceYellow: Boolean): ImageBitmap {
    val sz = PREVIEW_TEX_SIZE
    val zbuf = SoftwareZBuffer(
        width = sz,
        height = sz,
        camDist = CAM_DIST,
        projScale = sz * 2.10f,
        cx = sz * 0.50f,
        cy = sz * 0.50f,
        topFaceYellow = topFaceYellow
    )
    zbuf.drawTriangles(Software3DGeometry.mirrorCore, null)
    val pieces = Software3DGeometry.mirrorPieces
    for (ix in 0..2) {
        for (iy in 0..2) {
            for (iz in 0..2) {
                if (ix == 1 && iy == 1 && iz == 1) continue
                val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                val p = pieces[state.pieceId[slot]] ?: continue
                val m = SuperCube3x3State.ROT_GL[state.rotIdx[slot]]
                zbuf.drawTriangles(p.body, m)
                zbuf.drawTriangles(p.stickers, m)
            }
        }
    }
    return zbuf.toImageBitmap()
}

private fun renderMastermorphixBitmap(state: SuperCube3x3State, topFaceYellow: Boolean): ImageBitmap {
    val sz = PREVIEW_TEX_SIZE
    val zbuf = SoftwareZBuffer(
        width = sz,
        height = sz,
        camDist = CAM_DIST,
        projScale = sz * 2.25f,
        cx = sz * 0.50f,
        cy = sz * 0.51f,
        topFaceYellow = topFaceYellow
    )
    zbuf.drawTriangles(Software3DGeometry.morphCore, null)
    val pieces = Software3DGeometry.mastermorphixPieces
    for (ix in 0..2) {
        for (iy in 0..2) {
            for (iz in 0..2) {
                if (ix == 1 && iy == 1 && iz == 1) continue
                val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                val p = pieces[state.pieceId[slot]] ?: continue
                val m = SuperCube3x3State.ROT_GL[state.rotIdx[slot]]
                zbuf.drawTriangles(p.body, m)
                zbuf.drawTriangles(p.stickers, m)
            }
        }
    }
    return zbuf.toImageBitmap()
}

private fun renderSquare1Bitmap(state: Square1State, topFaceYellow: Boolean): ImageBitmap {
    val sz = PREVIEW_TEX_SIZE
    val zbuf = SoftwareZBuffer(
        width = sz,
        height = sz,
        camDist = CAM_DIST,
        projScale = sz * 2.25f,
        cx = sz * 0.50f,
        cy = sz * 0.50f,
        topFaceYellow = topFaceYellow
    )
    fun drawLayerPieces(isTop: Boolean) {
        val flipZ = if (!isTop) makeAxisRotMat(180f, 0f, 0f, 1f) else null
        for ((pid, startSlot) in state.layerPieces(isTop)) {
            val info = Square1State.PIECES[pid]
            val ang = Square1MeshBuilder.slotStartAngleDeg(startSlot) + if (info.isCorner) 30f else 15f
            val ry = makeAxisRotMat(ang, 0f, 1f, 0f)
            val mat = if (flipZ != null) mul4x4(ry, flipZ) else ry
            val tris = if (info.isCorner) {
                Software3DGeometry.buildSq1CornerTris(
                    info.capColor.composeColor,
                    info.meshLeftColor.composeColor,
                    (info.meshRightColor ?: info.meshLeftColor).composeColor
                )
            } else {
                Software3DGeometry.buildSq1EdgeTris(
                    info.capColor.composeColor,
                    info.meshLeftColor.composeColor
                )
            }
            zbuf.drawTriangles(tris, mat)
        }
    }
    drawLayerPieces(isTop = true)
    drawLayerPieces(isTop = false)
    zbuf.drawTriangles(Software3DGeometry.sq1EqLeft, null)
    val sa = Software3DGeometry.sqSliceAxis
    val eqRightMat = if (state.equatorFlipped) makeAxisRotMat(180f, sa[0], sa[1], sa[2]) else null
    zbuf.drawTriangles(Software3DGeometry.sq1EqRight, eqRightMat)
    return zbuf.toImageBitmap()
}

/** True 3D Z-buffered Mirror Cube preview matching OpenGL geometry, lighting, and camera. */
@Composable
fun MirrorCube3DPreview(
    state: SuperCube3x3State,
    topFaceYellow: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bmp = remember(state, topFaceYellow) { renderMirrorBitmap(state, topFaceYellow) }
    DrawCachedBitmap(bmp, modifier)
}

/** True 3D Z-buffered Reuleaux-pillowed Mastermorphix ("魔粽") preview. */
@Composable
fun Mastermorphix3DPreview(
    state: SuperCube3x3State,
    topFaceYellow: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bmp = remember(state, topFaceYellow) { renderMastermorphixBitmap(state, topFaceYellow) }
    DrawCachedBitmap(bmp, modifier)
}

/** True 3D Z-buffered Square-1 preview showing real shape-shifting, stickers & equator. */
@Composable
fun Square13DPreview(
    state: Square1State,
    topFaceYellow: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bmp = remember(state, topFaceYellow) { renderSquare1Bitmap(state, topFaceYellow) }
    DrawCachedBitmap(bmp, modifier)
}
