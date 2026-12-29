package com.kubodrift.app.gl

import com.kubodrift.app.cube.CubeFace
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class SkewbPieceMesh(
    val bodyMesh: MeshData,
    val stickers: List<Pair<Int, MeshData>>, // (faceletIndex in 0..29, MeshData)
    val centroid: FloatArray
)

/**
 * Procedural 3D mesh builder for a Skewb:
 * Partitions [-H, +H]^3 along the 4 diagonal planes through the origin into 14 solid pieces:
 * - 6 center square-pyramids (1 diamond sticker each)
 * - 8 corner triangular-bipyramids (3 corner-triangle stickers each)
 */
object SkewbMeshBuilder {

    private const val H = 1.48f
    private const val SHRINK = 0.968f

    private val ORIGIN = floatArrayOf(0f, 0f, 0f)

    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun add(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
    private fun scale(a: FloatArray, s: Float) = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)
    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )
    private fun normalize(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }

    private fun average(pts: List<FloatArray>): FloatArray = floatArrayOf(
        pts.map { it[0] }.average().toFloat(),
        pts.map { it[1] }.average().toFloat(),
        pts.map { it[2] }.average().toFloat()
    )

    private fun shrinkPt(p: FloatArray, centroid: FloatArray, factor: Float): FloatArray =
        floatArrayOf(
            centroid[0] + (p[0] - centroid[0]) * factor,
            centroid[1] + (p[1] - centroid[1]) * factor,
            centroid[2] + (p[2] - centroid[2]) * factor
        )

    private fun buildConvex(polys: List<List<FloatArray>>, centroid: FloatArray): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (poly in polys) {
            val p0 = shrinkPt(poly[0], centroid, SHRINK)
            for (k in 1 until poly.size - 1) {
                val p1 = shrinkPt(poly[k], centroid, SHRINK)
                val p2 = shrinkPt(poly[k + 1], centroid, SHRINK)
                var n = normalize(cross(sub(p1, p0), sub(p2, p0)))
                val mid = average(listOf(p0, p1, p2))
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

    private fun buildSticker(poly: List<FloatArray>, faceNormal: FloatArray, centroid: FloatArray): MeshData {
        val shrunk = poly.map { shrinkPt(it, centroid, SHRINK) }
        val sc = average(shrunk)
        val inset = 0.84f
        val lift = 0.022f
        val finalPts = shrunk.map { add(shrinkPt(it, sc, inset), scale(faceNormal, lift)) }

        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        val p0 = finalPts[0]
        for (k in 1 until finalPts.size - 1) {
            val p1 = finalPts[k]
            val p2 = finalPts[k + 1]
            val flip = dot(cross(sub(p1, p0), sub(p2, p0)), faceNormal) < 0f
            val b = if (flip) p2 else p1
            val c = if (flip) p1 else p2
            verts.add(p0[0]); verts.add(p0[1]); verts.add(p0[2])
            verts.add(b[0]); verts.add(b[1]); verts.add(b[2])
            verts.add(c[0]); verts.add(c[1]); verts.add(c[2])
            repeat(3) {
                norms.add(faceNormal[0]); norms.add(faceNormal[1]); norms.add(faceNormal[2])
            }
        }
        return toMeshData(verts, norms)
    }

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in verts) put(f); position(0) }
        val nb = ByteBuffer.allocateDirect(norms.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in norms) put(f); position(0) }
        return MeshData(vb, nb, verts.size / 3)
    }

    /** Returns the 4 outer corners of a face matching exact SkewbTypes (TL, TR, BL, BR). */
    private fun faceCorners(face: CubeFace): Array<FloatArray> = when (face) {
        CubeFace.U -> arrayOf(
            floatArrayOf(-H, H, -H), floatArrayOf(H, H, -H),
            floatArrayOf(-H, H, H), floatArrayOf(H, H, H)
        )
        CubeFace.R -> arrayOf(
            floatArrayOf(H, H, H), floatArrayOf(H, H, -H),
            floatArrayOf(H, -H, H), floatArrayOf(H, -H, -H)
        )
        CubeFace.F -> arrayOf(
            floatArrayOf(-H, H, H), floatArrayOf(H, H, H),
            floatArrayOf(-H, -H, H), floatArrayOf(H, -H, H)
        )
        CubeFace.D -> arrayOf(
            floatArrayOf(-H, -H, H), floatArrayOf(H, -H, H),
            floatArrayOf(-H, -H, -H), floatArrayOf(H, -H, -H)
        )
        CubeFace.L -> arrayOf(
            floatArrayOf(-H, H, -H), floatArrayOf(-H, H, H),
            floatArrayOf(-H, -H, -H), floatArrayOf(-H, -H, H)
        )
        CubeFace.B -> arrayOf(
            floatArrayOf(H, H, -H), floatArrayOf(-H, H, -H),
            floatArrayOf(H, -H, -H), floatArrayOf(-H, -H, -H)
        )
    }

    private fun faceNormal(face: CubeFace): FloatArray = when (face) {
        CubeFace.U -> floatArrayOf(0f, 1f, 0f)
        CubeFace.R -> floatArrayOf(1f, 0f, 0f)
        CubeFace.F -> floatArrayOf(0f, 0f, 1f)
        CubeFace.D -> floatArrayOf(0f, -1f, 0f)
        CubeFace.L -> floatArrayOf(-1f, 0f, 0f)
        CubeFace.B -> floatArrayOf(0f, 0f, -1f)
    }

    fun buildAllPieces(): List<SkewbPieceMesh> {
        val pieces = ArrayList<SkewbPieceMesh>(14)

        // 1. 6 Center square-pyramids (outer diamond + 4 internal triangular cuts meeting at origin)
        for (face in CubeFace.entries) {
            val (tl, tr, bl, br) = faceCorners(face)
            val mT = scale(add(tl, tr), 0.5f)
            val mR = scale(add(tr, br), 0.5f)
            val mB = scale(add(br, bl), 0.5f)
            val mL = scale(add(bl, tl), 0.5f)
            val diamond = listOf(mT, mR, mB, mL)
            val centroid = average(diamond + ORIGIN)
            val polys = listOf(
                diamond,
                listOf(mT, mR, ORIGIN),
                listOf(mR, mB, ORIGIN),
                listOf(mB, mL, ORIGIN),
                listOf(mL, mT, ORIGIN)
            )
            val sticker = (face.ordinal * 5 + 0) to buildSticker(diamond, faceNormal(face), centroid)
            pieces.add(SkewbPieceMesh(buildConvex(polys, centroid), listOf(sticker), centroid))
        }

        // 2. 8 Corner pieces: corner vertex C, 3 adjacent edge midpoints, and origin
        for (sx in intArrayOf(-1, 1)) {
            for (sy in intArrayOf(-1, 1)) {
                for (sz in intArrayOf(-1, 1)) {
                    val corner = floatArrayOf(sx * H, sy * H, sz * H)
                    val mx = floatArrayOf(0f, sy * H, sz * H)
                    val my = floatArrayOf(sx * H, 0f, sz * H)
                    val mz = floatArrayOf(sx * H, sy * H, 0f)
                    val centroid = average(listOf(corner, mx, my, mz, ORIGIN))
                    val polys = listOf(
                        listOf(corner, mx, mz), // Y face
                        listOf(corner, my, mz), // X face
                        listOf(corner, mx, my), // Z face
                        listOf(ORIGIN, mx, mz),
                        listOf(ORIGIN, my, mz),
                        listOf(ORIGIN, mx, my)
                    )
                    // Match each of the 3 outer triangles to its exact CubeFace sticker index (1..4)
                    val stickers = ArrayList<Pair<Int, MeshData>>(3)
                    val faceDefs = listOf(
                        (if (sy > 0) CubeFace.U else CubeFace.D) to listOf(corner, mx, mz),
                        (if (sx > 0) CubeFace.R else CubeFace.L) to listOf(corner, my, mz),
                        (if (sz > 0) CubeFace.F else CubeFace.B) to listOf(corner, mx, my)
                    )
                    for ((face, tri) in faceDefs) {
                        val fc = faceCorners(face)
                        var local = 1
                        var bestDist = Float.MAX_VALUE
                        for (k in 0 until 4) {
                            val d = sub(corner, fc[k])
                            val dist = d[0] * d[0] + d[1] * d[1] + d[2] * d[2]
                            if (dist < bestDist) {
                                bestDist = dist
                                local = k + 1
                            }
                        }
                        stickers.add((face.ordinal * 5 + local) to buildSticker(tri, faceNormal(face), centroid))
                    }
                    pieces.add(SkewbPieceMesh(buildConvex(polys, centroid), stickers, centroid))
                }
            }
        }
        return pieces
    }
}
