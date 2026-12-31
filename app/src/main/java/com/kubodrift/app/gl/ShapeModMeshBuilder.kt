package com.kubodrift.app.gl

import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class ShapeModPieceMesh(
    val bodyMesh: MeshData,
    val stickers: List<Pair<FloatArray, MeshData>> // (rgb, MeshData)
)

/**
 * Procedural 3D mesh builders for 3x3 shape-mod puzzles sharing a symmetric core cube [-CUT, +CUT]^3:
 * - Mirror Cube: unequal slice widths with brushed metallic silver/titanium stickers.
 * - Mastermorphix: regular tetrahedron clipped along x, y, z = ±CUT into 26 solid 4-color pieces.
 *
 * Every piece mesh is authored directly in its solved world coordinates around (0, 0, 0), so
 * multiplying by `SuperCube3x3State.ROT_GL[rotIdx[slot]]` places and orients the piece identically
 * to the physical puzzle with zero collision drift.
 */
object ShapeModMeshBuilder {

    const val CUT = 0.48f
    const val MORPH_CUT = 0.46f
    private const val MORPH_FACE_R = 1.61f
    private const val MORPH_SPHERE_K = 1.50f
    private const val MORPH_SPHERE_R = MORPH_FACE_R + MORPH_SPHERE_K
    private const val MORPH_SPHERE_C = MORPH_SPHERE_R * MORPH_SPHERE_R - MORPH_SPHERE_K * MORPH_SPHERE_K
    private const val MORPH_BODY_GAP = 0.018f
    private const val MORPH_STICKER_CUT_INSET = 0.056f
    private const val MORPH_STICKER_RIDGE_INSET = 0.066f
    private const val MORPH_STICKER_LIFT = 0.018f
    private const val MORPH_SUBDIV = 16

    private const val SHRINK = 0.955f
    private const val STICKER_INSET = 0.84f
    private const val STICKER_LIFT = 0.018f
    private const val EPS = 1e-4f

    // Brushed metallic titanium/silver tints (slightly differentiated per axis for crisp depth cues)
    private val SILVER_U = floatArrayOf(0.86f, 0.89f, 0.94f)
    private val SILVER_D = floatArrayOf(0.71f, 0.75f, 0.82f)
    private val SILVER_R = floatArrayOf(0.82f, 0.84f, 0.89f)
    private val SILVER_L = floatArrayOf(0.74f, 0.78f, 0.85f)
    private val SILVER_F = floatArrayOf(0.80f, 0.85f, 0.92f)
    private val SILVER_B = floatArrayOf(0.70f, 0.76f, 0.86f)

    // Classic 4-color Mastermorphix palette (Green, Red, Blue, Yellow)
    private val MORPH_COLORS = arrayOf(
        floatArrayOf(0.08f, 0.72f, 0.32f), // F0: Green
        floatArrayOf(0.92f, 0.22f, 0.24f), // F1: Red
        floatArrayOf(0.14f, 0.44f, 0.92f), // F2: Blue
        floatArrayOf(0.98f, 0.82f, 0.12f)  // F3: Yellow
    )

    private val INV_SQRT3 = (1.0 / sqrt(3.0)).toFloat()

    // 4 outward unit normals of regular tetrahedron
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
        if (pts.isEmpty()) return floatArrayOf(0f, 0f, 0f)
        var sx = 0f; var sy = 0f; var sz = 0f
        for (p in pts) { sx += p[0]; sy += p[1]; sz += p[2] }
        val inv = 1f / pts.size
        return floatArrayOf(sx * inv, sy * inv, sz * inv)
    }

    private fun shrinkPt(p: FloatArray, c: FloatArray, f: Float) = floatArrayOf(
        c[0] + (p[0] - c[0]) * f,
        c[1] + (p[1] - c[1]) * f,
        c[2] + (p[2] - c[2]) * f
    )

    private fun dedupPoints(pts: List<FloatArray>, eps: Float = 1e-3f): List<FloatArray> {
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

    private fun clipConvex(polys: List<List<FloatArray>>, n: FloatArray, d: Float): List<List<FloatArray>> {
        val out = ArrayList<List<FloatArray>>(polys.size + 1)
        val cutPts = ArrayList<FloatArray>()
        for (poly in polys) {
            val clipped = clipPolygon(poly, n, d)
            if (clipped.size >= 3) out.add(clipped)
            for (p in clipped) {
                if (abs(dot(p, n) - d) < 1.5e-3f) cutPts.add(p)
            }
        }
        val cap = dedupPoints(cutPts)
        if (cap.size >= 3) out.add(sortPolygonCCW(cap, n))
        return out
    }

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in verts) put(f); position(0) }
        val nb = ByteBuffer.allocateDirect(norms.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in norms) put(f); position(0) }
        return MeshData(vb, nb, verts.size / 3)
    }

    private fun boxPolys(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float): List<List<FloatArray>> = listOf(
        listOf(floatArrayOf(x0, y1, z0), floatArrayOf(x0, y1, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y1, z0)), // +Y
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x1, y0, z0), floatArrayOf(x1, y0, z1), floatArrayOf(x0, y0, z1)), // -Y
        listOf(floatArrayOf(x1, y0, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y1, z1), floatArrayOf(x1, y0, z1)), // +X
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y0, z1), floatArrayOf(x0, y1, z1), floatArrayOf(x0, y1, z0)), // -X
        listOf(floatArrayOf(x0, y0, z1), floatArrayOf(x1, y0, z1), floatArrayOf(x1, y1, z1), floatArrayOf(x0, y1, z1)), // +Z
        listOf(floatArrayOf(x0, y0, z0), floatArrayOf(x0, y1, z0), floatArrayOf(x1, y1, z0), floatArrayOf(x1, y0, z0))  // -Z
    )

    private fun buildBodyMesh(polys: List<List<FloatArray>>, centroid: FloatArray): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (poly in polys) {
            if (poly.size < 3) continue
            val sp = poly.map { shrinkPt(it, centroid, SHRINK) }
            val p0 = sp[0]
            for (k in 1 until sp.size - 1) {
                val p1 = sp[k]; val p2 = sp[k + 1]
                var n = norm(cross(sub(p1, p0), sub(p2, p0)))
                val mid = avg(listOf(p0, p1, p2))
                val flip = dot(n, sub(mid, centroid)) < 0f
                if (flip) n = scale(n, -1f)
                val b = if (flip) p2 else p1
                val c = if (flip) p1 else p2
                verts.add(p0[0]); verts.add(p0[1]); verts.add(p0[2])
                verts.add(b[0]); verts.add(b[1]); verts.add(b[2])
                verts.add(c[0]); verts.add(c[1]); verts.add(c[2])
                repeat(3) { norms.add(n[0]); norms.add(n[1]); norms.add(n[2]) }
            }
        }
        return toMeshData(verts, norms)
    }

    private fun buildStickerMesh(poly: List<FloatArray>, faceNormal: FloatArray, centroid: FloatArray): MeshData {
        val shrunk = poly.map { shrinkPt(it, centroid, SHRINK) }
        val sc = avg(shrunk)
        val pts = shrunk.map { add(shrinkPt(it, sc, STICKER_INSET), scale(faceNormal, STICKER_LIFT)) }
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        val p0 = pts[0]
        for (k in 1 until pts.size - 1) {
            val p1 = pts[k]; val p2 = pts[k + 1]
            val flip = dot(cross(sub(p1, p0), sub(p2, p0)), faceNormal) < 0f
            val b = if (flip) p2 else p1
            val c = if (flip) p1 else p2
            verts.add(p0[0]); verts.add(p0[1]); verts.add(p0[2])
            verts.add(b[0]); verts.add(b[1]); verts.add(b[2])
            verts.add(c[0]); verts.add(c[1]); verts.add(c[2])
            repeat(3) { norms.add(faceNormal[0]); norms.add(faceNormal[1]); norms.add(faceNormal[2]) }
        }
        return toMeshData(verts, norms)
    }

    fun buildCoreMesh(): MeshData {
        val c = CUT - 0.02f
        return buildBodyMesh(boxPolys(-c, c, -c, c, -c, c), floatArrayOf(0f, 0f, 0f))
    }

    fun buildMastermorphixCoreMesh(): MeshData {
        val c = MORPH_CUT - 0.02f
        return buildBodyMesh(boxPolys(-c, c, -c, c, -c, c), floatArrayOf(0f, 0f, 0f))
    }

    /** 26 unequal-thickness Mirror Cube piece meshes indexed by slot = ix * 9 + iy * 3 + iz. */
    fun buildMirrorPieces(): Array<ShapeModPieceMesh?> {
        val xBounds = floatArrayOf(-1.10f, -CUT, CUT, 1.90f)
        val yBounds = floatArrayOf(-1.88f, -CUT, CUT, 1.12f)
        val zBounds = floatArrayOf(-1.16f, -CUT, CUT, 1.84f)
        val pieces = arrayOfNulls<ShapeModPieceMesh>(27)

        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val x0 = xBounds[ix]; val x1 = xBounds[ix + 1]
                    val y0 = yBounds[iy]; val y1 = yBounds[iy + 1]
                    val z0 = zBounds[iz]; val z1 = zBounds[iz + 1]
                    val polys = boxPolys(x0, x1, y0, y1, z0, z1)
                    val centroid = floatArrayOf((x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)
                    val stickers = ArrayList<Pair<FloatArray, MeshData>>(3)
                    if (iy == 2) stickers.add(SILVER_U to buildStickerMesh(polys[0], floatArrayOf(0f, 1f, 0f), centroid))
                    if (iy == 0) stickers.add(SILVER_D to buildStickerMesh(polys[1], floatArrayOf(0f, -1f, 0f), centroid))
                    if (ix == 2) stickers.add(SILVER_R to buildStickerMesh(polys[2], floatArrayOf(1f, 0f, 0f), centroid))
                    if (ix == 0) stickers.add(SILVER_L to buildStickerMesh(polys[3], floatArrayOf(-1f, 0f, 0f), centroid))
                    if (iz == 2) stickers.add(SILVER_F to buildStickerMesh(polys[4], floatArrayOf(0f, 0f, 1f), centroid))
                    if (iz == 0) stickers.add(SILVER_B to buildStickerMesh(polys[5], floatArrayOf(0f, 0f, -1f), centroid))
                    pieces[ix * 9 + iy * 3 + iz] = ShapeModPieceMesh(buildBodyMesh(polys, centroid), stickers)
                }
            }
        }
        return pieces
    }

    /**
     * Live 3D preview meshes built directly from the 54-cell Mirror thickness grid (allowing
     * partial or temporarily invalid combinations so the user gets immediate visual feedback).
     */
    fun buildMirrorPiecesFromGrid(grid: List<CubeColor?>): Array<ShapeModPieceMesh?> {
        fun ext(c: CubeColor?): Float = when (c) {
            CubeColor.U -> 0.56f
            CubeColor.L -> 0.72f
            CubeColor.B -> 0.88f
            CubeColor.F -> 1.06f
            CubeColor.D -> 1.24f
            CubeColor.R -> 1.42f
            null -> 0.80f
        }
        val slateUnfilled = floatArrayOf(0.28f, 0.33f, 0.42f)
        val levelSilverU = floatArrayOf(0.88f, 0.91f, 0.96f)
        val levelSilverL = floatArrayOf(0.82f, 0.86f, 0.92f)
        val levelSilverB = floatArrayOf(0.76f, 0.80f, 0.88f)
        val levelSilverF = floatArrayOf(0.71f, 0.76f, 0.84f)
        val levelSilverD = floatArrayOf(0.66f, 0.71f, 0.80f)
        val levelSilverR = floatArrayOf(0.61f, 0.67f, 0.76f)
        fun tint(c: CubeColor?): FloatArray = when (c) {
            CubeColor.U -> levelSilverU
            CubeColor.L -> levelSilverL
            CubeColor.B -> levelSilverB
            CubeColor.F -> levelSilverF
            CubeColor.D -> levelSilverD
            CubeColor.R -> levelSilverR
            null -> slateUnfilled
        }

        val pieces = arrayOfNulls<ShapeModPieceMesh>(27)
        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val colL = if (ix == 0) grid.getOrNull(CubeFace.L.offset(3) + (2 - iy) * 3 + iz) else null
                    val colR = if (ix == 2) grid.getOrNull(CubeFace.R.offset(3) + (2 - iy) * 3 + (2 - iz)) else null
                    val colD = if (iy == 0) grid.getOrNull(CubeFace.D.offset(3) + (2 - iz) * 3 + ix) else null
                    val colU = if (iy == 2) grid.getOrNull(CubeFace.U.offset(3) + iz * 3 + ix) else null
                    val colB = if (iz == 0) grid.getOrNull(CubeFace.B.offset(3) + (2 - iy) * 3 + (2 - ix)) else null
                    val colF = if (iz == 2) grid.getOrNull(CubeFace.F.offset(3) + (2 - iy) * 3 + ix) else null

                    val x0 = if (ix == 0) -CUT - ext(colL) else if (ix == 1) -CUT else CUT
                    val x1 = if (ix == 2) CUT + ext(colR) else if (ix == 1) CUT else -CUT
                    val y0 = if (iy == 0) -CUT - ext(colD) else if (iy == 1) -CUT else CUT
                    val y1 = if (iy == 2) CUT + ext(colU) else if (iy == 1) CUT else -CUT
                    val z0 = if (iz == 0) -CUT - ext(colB) else if (iz == 1) -CUT else CUT
                    val z1 = if (iz == 2) CUT + ext(colF) else if (iz == 1) CUT else -CUT

                    val polys = boxPolys(x0, x1, y0, y1, z0, z1)
                    val centroid = floatArrayOf((x0 + x1) * 0.5f, (y0 + y1) * 0.5f, (z0 + z1) * 0.5f)
                    val stickers = ArrayList<Pair<FloatArray, MeshData>>(3)
                    if (iy == 2) stickers.add(tint(colU) to buildStickerMesh(polys[0], floatArrayOf(0f, 1f, 0f), centroid))
                    if (iy == 0) stickers.add(tint(colD) to buildStickerMesh(polys[1], floatArrayOf(0f, -1f, 0f), centroid))
                    if (ix == 2) stickers.add(tint(colR) to buildStickerMesh(polys[2], floatArrayOf(1f, 0f, 0f), centroid))
                    if (ix == 0) stickers.add(tint(colL) to buildStickerMesh(polys[3], floatArrayOf(-1f, 0f, 0f), centroid))
                    if (iz == 2) stickers.add(tint(colF) to buildStickerMesh(polys[4], floatArrayOf(0f, 0f, 1f), centroid))
                    if (iz == 0) stickers.add(tint(colB) to buildStickerMesh(polys[5], floatArrayOf(0f, 0f, -1f), centroid))
                    pieces[ix * 9 + iy * 3 + iz] = ShapeModPieceMesh(buildBodyMesh(polys, centroid), stickers)
                }
            }
        }
        return pieces
    }

    private fun projectOntoMorphSphere(q: FloatArray, faceIdx: Int): FloatArray {
        val u = norm(q)
        val n = TET_NORMALS[faceIdx]
        val s = dot(u, n)
        val disc = (MORPH_SPHERE_K * MORPH_SPHERE_K * s * s + MORPH_SPHERE_C).coerceAtLeast(0f)
        val rho = -MORPH_SPHERE_K * s + sqrt(disc)
        return scale(u, rho)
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
        return if (tMax - tMin > 1e-4f) {
            listOf(add(pA, scale(d, tMin)), add(pA, scale(d, tMax)))
        } else {
            listOf(add(pA, scale(d, 0.5f * (tMin + tMax))))
        }
    }

    /**
     * 26 compact, plump Reuleaux-pillowed Mastermorphix ("魔粽") pieces indexed by
     * slot = ix * 9 + iy * 3 + iz. Each outer surface lies on sphere B(C_i, MORPH_SPHERE_R)
     * with smooth analytical normals; internal slab cut faces are sealed watertight.
     */
    fun buildMastermorphixPieces(): Array<ShapeModPieceMesh?> {
        // Opposite-sign corners of each tetrahedral face {q . n_j <= 1}
        val rawFaceVerts = arrayOf(
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(1f, -1f, -1f), floatArrayOf(-1f, -1f, 1f)),
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(1f, -1f, -1f)),
            arrayOf(floatArrayOf(1f, 1f, 1f), floatArrayOf(-1f, -1f, 1f), floatArrayOf(-1f, 1f, -1f)),
            arrayOf(floatArrayOf(1f, -1f, -1f), floatArrayOf(-1f, 1f, -1f), floatArrayOf(-1f, -1f, 1f))
        )

        // Precompute 4 subdivided curved spherical face patches (each has 2 * N^2 / 2 = N^2 = 256 tris)
        val faceMeshes = Array(4) { fi ->
            val v0 = rawFaceVerts[fi][0]
            var v1 = rawFaceVerts[fi][1]
            var v2 = rawFaceVerts[fi][2]
            val fn = TET_NORMALS[fi]
            if (dot(cross(sub(v1, v0), sub(v2, v0)), fn) < 0f) {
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
                    val a = grid[i][j]
                    val b = grid[i + 1][j]
                    val c = grid[i][j + 1]
                    tris.add(listOf(a, b, c))
                    if (j + 1 < MORPH_SUBDIV - i) {
                        val d = grid[i + 1][j + 1]
                        tris.add(listOf(b, d, c))
                    }
                }
            }
            tris
        }

        val ridgePlanes = Array(4) { fi ->
            ArrayList<FloatArray>(3).apply {
                for (j in 0..3) {
                    if (j != fi) add(sub(TET_NORMALS[j], TET_NORMALS[fi]))
                }
            }
        }

        val nxNeg = floatArrayOf(-1f, 0f, 0f)
        val nxPos = floatArrayOf(1f, 0f, 0f)
        val nyNeg = floatArrayOf(0f, -1f, 0f)
        val nyPos = floatArrayOf(0f, 1f, 0f)
        val nzNeg = floatArrayOf(0f, 0f, -1f)
        val nzPos = floatArrayOf(0f, 0f, 1f)

        val pieces = arrayOfNulls<ShapeModPieceMesh>(27)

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

                    val bodyVerts = ArrayList<Float>()
                    val bodyNorms = ArrayList<Float>()

                    // Track boundary points along each of the 6 potential internal slab planes:
                    // 0: x=x0 (-X), 1: x=x1 (+X), 2: y=y0 (-Y), 3: y=y1 (+Y), 4: z=z0 (-Z), 5: z=z1 (+Z)
                    val capPts = Array(6) { ArrayList<FloatArray>() }

                    // 1. Curved outer body shell triangles clipped to the piece's slab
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
                                if (abs(x0) < 2.0f && abs(p[0] - x0) < 2e-3f) capPts[0].add(p)
                                if (abs(x1) < 2.0f && abs(p[0] - x1) < 2e-3f) capPts[1].add(p)
                                if (abs(y0) < 2.0f && abs(p[1] - y0) < 2e-3f) capPts[2].add(p)
                                if (abs(y1) < 2.0f && abs(p[1] - y1) < 2e-3f) capPts[3].add(p)
                                if (abs(z0) < 2.0f && abs(p[2] - z0) < 2e-3f) capPts[4].add(p)
                                if (abs(z1) < 2.0f && abs(p[2] - z1) < 2e-3f) capPts[5].add(p)
                            }

                            val p0 = poly[0]
                            val n0 = norm(sub(p0, center))
                            for (k in 1 until poly.size - 1) {
                                val p1 = poly[k]
                                val p2 = poly[k + 1]
                                val n1 = norm(sub(p1, center))
                                val n2 = norm(sub(p2, center))
                                val geomN = cross(sub(p1, p0), sub(p2, p0))
                                val flip = dot(geomN, n0) < 0f
                                val b = if (flip) p2 else p1
                                val c = if (flip) p1 else p2
                                val nb = if (flip) n2 else n1
                                val nc = if (flip) n1 else n2
                                bodyVerts.add(p0[0]); bodyVerts.add(p0[1]); bodyVerts.add(p0[2])
                                bodyVerts.add(b[0]); bodyVerts.add(b[1]); bodyVerts.add(b[2])
                                bodyVerts.add(c[0]); bodyVerts.add(c[1]); bodyVerts.add(c[2])
                                bodyNorms.add(n0[0]); bodyNorms.add(n0[1]); bodyNorms.add(n0[2])
                                bodyNorms.add(nb[0]); bodyNorms.add(nb[1]); bodyNorms.add(nb[2])
                                bodyNorms.add(nc[0]); bodyNorms.add(nc[1]); bodyNorms.add(nc[2])
                            }
                        }
                    }

                    // 2. Flat internal cut caps (watertight seal on every active internal slab face)
                    fun addCap(planeIdx: Int, planeVal: Float, outward: FloatArray, axis: Int) {
                        if (abs(planeVal) >= 2.0f) return
                        val pts = capPts[planeIdx]
                        // Clip the 4 straight edges of this plane's rectangle against all 4 spheres
                        val rectCorners = when (axis) {
                            0 -> arrayOf(
                                floatArrayOf(planeVal, y0, z0),
                                floatArrayOf(planeVal, y1, z0),
                                floatArrayOf(planeVal, y1, z1),
                                floatArrayOf(planeVal, y0, z1)
                            )
                            1 -> arrayOf(
                                floatArrayOf(x0, planeVal, z0),
                                floatArrayOf(x1, planeVal, z0),
                                floatArrayOf(x1, planeVal, z1),
                                floatArrayOf(x0, planeVal, z1)
                            )
                            else -> arrayOf(
                                floatArrayOf(x0, y0, planeVal),
                                floatArrayOf(x1, y0, planeVal),
                                floatArrayOf(x1, y1, planeVal),
                                floatArrayOf(x0, y1, planeVal)
                            )
                        }
                        for (e in 0..3) {
                            pts.addAll(clipSegmentAgainstMorphSpheres(rectCorners[e], rectCorners[(e + 1) % 4]))
                        }
                        val dedup = dedupPoints(pts, eps = 2e-3f)
                        if (dedup.size < 3) return
                        val sorted = sortPolygonCCW(dedup, outward)
                        val p0 = sorted[0]
                        for (k in 1 until sorted.size - 1) {
                            val p1 = sorted[k]
                            val p2 = sorted[k + 1]
                            val flip = dot(cross(sub(p1, p0), sub(p2, p0)), outward) < 0f
                            val b = if (flip) p2 else p1
                            val c = if (flip) p1 else p2
                            bodyVerts.add(p0[0]); bodyVerts.add(p0[1]); bodyVerts.add(p0[2])
                            bodyVerts.add(b[0]); bodyVerts.add(b[1]); bodyVerts.add(b[2])
                            bodyVerts.add(c[0]); bodyVerts.add(c[1]); bodyVerts.add(c[2])
                            repeat(3) {
                                bodyNorms.add(outward[0]); bodyNorms.add(outward[1]); bodyNorms.add(outward[2])
                            }
                        }
                    }

                    addCap(0, x0, nxNeg, 0)
                    addCap(1, x1, nxPos, 0)
                    addCap(2, y0, nyNeg, 1)
                    addCap(3, y1, nyPos, 1)
                    addCap(4, z0, nzNeg, 2)
                    addCap(5, z1, nzPos, 2)

                    // 3. Curved 4-color stickers lifted along analytical sphere normals
                    val sx0 = when (ix) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sx1 = when (ix) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }
                    val sy0 = when (iy) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sy1 = when (iy) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }
                    val sz0 = when (iz) { 0 -> -2.6f; 1 -> -MORPH_CUT + MORPH_STICKER_CUT_INSET; else -> MORPH_CUT + MORPH_STICKER_CUT_INSET }
                    val sz1 = when (iz) { 2 ->  2.6f; 1 ->  MORPH_CUT - MORPH_STICKER_CUT_INSET; else -> -MORPH_CUT - MORPH_STICKER_CUT_INSET }

                    val stickers = ArrayList<Pair<FloatArray, MeshData>>(4)
                    for (fi in 0..3) {
                        val center = MORPH_SPHERE_CENTERS[fi]
                        val sVerts = ArrayList<Float>()
                        val sNorms = ArrayList<Float>()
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
                                if (poly.size < 3) {
                                    ok = false
                                    break
                                }
                            }
                            if (!ok) continue

                            val lifted = poly.map { p ->
                                val sn = norm(sub(p, center))
                                add(p, scale(sn, MORPH_STICKER_LIFT)) to sn
                            }
                            val (p0, n0) = lifted[0]
                            for (k in 1 until lifted.size - 1) {
                                val (p1, n1) = lifted[k]
                                val (p2, n2) = lifted[k + 1]
                                val flip = dot(cross(sub(p1, p0), sub(p2, p0)), n0) < 0f
                                val b = if (flip) p2 else p1
                                val c = if (flip) p1 else p2
                                val nb = if (flip) n2 else n1
                                val nc = if (flip) n1 else n2
                                sVerts.add(p0[0]); sVerts.add(p0[1]); sVerts.add(p0[2])
                                sVerts.add(b[0]); sVerts.add(b[1]); sVerts.add(b[2])
                                sVerts.add(c[0]); sVerts.add(c[1]); sVerts.add(c[2])
                                sNorms.add(n0[0]); sNorms.add(n0[1]); sNorms.add(n0[2])
                                sNorms.add(nb[0]); sNorms.add(nb[1]); sNorms.add(nb[2])
                                sNorms.add(nc[0]); sNorms.add(nc[1]); sNorms.add(nc[2])
                            }
                        }
                        if (sVerts.isNotEmpty()) {
                            stickers.add(MORPH_COLORS[fi] to toMeshData(sVerts, sNorms))
                        }
                    }

                    pieces[ix * 9 + iy * 3 + iz] = ShapeModPieceMesh(toMeshData(bodyVerts, bodyNorms), stickers)
                }
            }
        }
        return pieces
    }
}
