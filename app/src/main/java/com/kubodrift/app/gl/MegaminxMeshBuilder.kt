package com.kubodrift.app.gl

import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

class MegaminxPieceMesh(
    val bodyMesh: MeshData,
    val stickers: List<Pair<Int, MeshData>>, // (faceletIndex in 0..131, MeshData)
    val faces: Set<MegaminxFace>
)

/**
 * Procedural 3D mesh builder for a regular dodecahedron Megaminx.
 * Partitions the unit-inradius dodecahedron using exact convex half-space clipping along
 * the 12 cut planes (p . n_f = CUT_D) into 62 solid pieces:
 * - 12 pentagonal centers (1 sticker each)
 * - 30 triangular-prism edges (2 stickers each)
 * - 20 corner wedges (3 stickers each)
 * Plus 1 dark inner dodecahedron core visible during layer rotations.
 */
object MegaminxMeshBuilder {

    const val SCALE = 1.46f
    private const val SHRINK = 0.968f
    private const val STICKER_INSET = 0.84f
    private const val STICKER_LIFT = 0.020f
    private const val EPS = 1e-4f

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun add(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
    private fun scale(a: FloatArray, s: Float) = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)
    private fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )
    private fun normalize(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }

    private fun average(pts: List<FloatArray>): FloatArray {
        if (pts.isEmpty()) return floatArrayOf(0f, 0f, 0f)
        var sx = 0f; var sy = 0f; var sz = 0f
        for (p in pts) { sx += p[0]; sy += p[1]; sz += p[2] }
        val inv = 1f / pts.size
        return floatArrayOf(sx * inv, sy * inv, sz * inv)
    }

    private fun shrinkPt(p: FloatArray, centroid: FloatArray, factor: Float): FloatArray = floatArrayOf(
        centroid[0] + (p[0] - centroid[0]) * factor,
        centroid[1] + (p[1] - centroid[1]) * factor,
        centroid[2] + (p[2] - centroid[2]) * factor
    )

    private fun dedupPoints(pts: List<FloatArray>, eps: Float = 1e-3f): List<FloatArray> {
        val out = ArrayList<FloatArray>(pts.size)
        val eps2 = eps * eps
        for (p in pts) {
            if (out.none { q ->
                    val dx = p[0] - q[0]; val dy = p[1] - q[1]; val dz = p[2] - q[2]
                    dx * dx + dy * dy + dz * dz < eps2
                }
            ) {
                out.add(p)
            }
        }
        return out
    }

    private fun sortPolygonCCW(pts: List<FloatArray>, normal: FloatArray): List<FloatArray> {
        val c = average(pts)
        val ref = if (abs(normal[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = normalize(cross(ref, normal))
        val v = normalize(cross(normal, u))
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
                out.add(
                    floatArrayOf(
                        a[0] + (b[0] - a[0]) * t,
                        a[1] + (b[1] - a[1]) * t,
                        a[2] + (b[2] - a[2]) * t
                    )
                )
            }
        }
        return dedupPoints(out)
    }

    /**
     * Clips a closed convex polyhedron (list of planar polygons) against half-space p . n <= d,
     * capping the newly cut face with its sorted CCW polygon.
     */
    private fun clipConvex(polys: List<List<FloatArray>>, n: FloatArray, d: Float): List<List<FloatArray>> {
        val out = ArrayList<List<FloatArray>>(polys.size + 1)
        val cutPts = ArrayList<FloatArray>()
        for (poly in polys) {
            val clipped = clipPolygon(poly, n, d)
            if (clipped.size >= 3) out.add(clipped)
            for (p in clipped) {
                if (abs(dot(p, n) - d) < 1.5e-3f) {
                    cutPts.add(p)
                }
            }
        }
        val cap = dedupPoints(cutPts)
        if (cap.size >= 3) {
            out.add(sortPolygonCCW(cap, n))
        }
        return out
    }

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in verts) put(f); position(0) }
        val nb = ByteBuffer.allocateDirect(norms.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in norms) put(f); position(0) }
        return MeshData(vb, nb, verts.size / 3)
    }

    private fun buildBodyMesh(polys: List<List<FloatArray>>, centroid: FloatArray): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (poly in polys) {
            if (poly.size < 3) continue
            val scaledPoly = poly.map { scale(shrinkPt(it, centroid, SHRINK), SCALE) }
            val sc = scale(centroid, SCALE)
            val p0 = scaledPoly[0]
            for (k in 1 until scaledPoly.size - 1) {
                val p1 = scaledPoly[k]
                val p2 = scaledPoly[k + 1]
                var n = normalize(cross(sub(p1, p0), sub(p2, p0)))
                val mid = average(listOf(p0, p1, p2))
                val flip = dot(n, sub(mid, sc)) < 0f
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
        val sc = average(shrunk)
        val finalPts = shrunk.map { pt ->
            val insetPt = shrinkPt(pt, sc, STICKER_INSET)
            add(scale(insetPt, SCALE), scale(faceNormal, STICKER_LIFT))
        }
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

    private fun buildPieceFromPolys(
        polys: List<List<FloatArray>>,
        faces: Set<MegaminxFace>,
        centroids: Array<FloatArray>
    ): MegaminxPieceMesh {
        val allVerts = dedupPoints(polys.flatten())
        val centroid = average(allVerts)
        val bodyMesh = buildBodyMesh(polys, centroid)
        val stickers = ArrayList<Pair<Int, MeshData>>(faces.size)
        for (f in faces) {
            val fn = f.normal
            // Find the polygon lying on the outer face plane p . n_f = 1.0
            val outerPoly = polys.firstOrNull { poly ->
                poly.all { abs(dot(it, fn) - 1.0f) < 0.015f }
            } ?: continue
            val pc = average(outerPoly)
            val base = f.ordinal * 11
            var bestIdx = base
            var bestDist = Float.MAX_VALUE
            for (local in 0 until 11) {
                val c = centroids[base + local]
                val dx = pc[0] - c[0]; val dy = pc[1] - c[1]; val dz = pc[2] - c[2]
                val d = dx * dx + dy * dy + dz * dz
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = base + local
                }
            }
            stickers.add(bestIdx to buildStickerMesh(outerPoly, fn, centroid))
        }
        return MegaminxPieceMesh(bodyMesh, stickers, faces)
    }

    fun buildCoreMesh(): MeshData {
        val faces = MegaminxFace.entries
        val coreScale = 0.72f * SCALE
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (f in faces) {
            val fn = f.normal
            val poly = MegaminxFace.faceVertices3D(f).map { scale(it, coreScale) }
            val p0 = poly[0]
            for (k in 1 until poly.size - 1) {
                val p1 = poly[k]
                val p2 = poly[k + 1]
                val flip = dot(cross(sub(p1, p0), sub(p2, p0)), fn) < 0f
                val b = if (flip) p2 else p1
                val c = if (flip) p1 else p2
                verts.add(p0[0]); verts.add(p0[1]); verts.add(p0[2])
                verts.add(b[0]); verts.add(b[1]); verts.add(b[2])
                verts.add(c[0]); verts.add(c[1]); verts.add(c[2])
                repeat(3) { norms.add(fn[0]); norms.add(fn[1]); norms.add(fn[2]) }
            }
        }
        return toMeshData(verts, norms)
    }

    fun buildAllPieces(): List<MegaminxPieceMesh> {
        val faces = MegaminxFace.entries
        val cutD = MegaminxFace.CUT_D
        val centroids = MegaminxState.STICKER_CENTROIDS
        val baseDodec: List<List<FloatArray>> = faces.map { MegaminxFace.faceVertices3D(it) }
        val pieces = ArrayList<MegaminxPieceMesh>(62)

        // 1. 12 Center pieces (p . n_f in [0.56, 1.0], p . n_g <= CUT_D for all 5 neighbors)
        for (f in faces) {
            var poly = clipConvex(baseDodec, scale(f.normal, -1f), -0.56f)
            for (g in f.neighbors) {
                poly = clipConvex(poly, g.normal, cutD)
            }
            pieces.add(buildPieceFromPolys(poly, setOf(f), centroids))
        }

        // 2. 30 Edge pieces (p . n_f >= CUT_D, p . n_g >= CUT_D, p . n_h <= CUT_D for common neighbors h)
        for (f in faces) {
            for (g in f.neighbors) {
                if (g.ordinal <= f.ordinal) continue
                var poly = clipConvex(baseDodec, scale(f.normal, -1f), -cutD)
                poly = clipConvex(poly, scale(g.normal, -1f), -cutD)
                val common = f.neighbors.filter { it in g.neighbors }
                for (h in common) {
                    poly = clipConvex(poly, h.normal, cutD)
                }
                pieces.add(buildPieceFromPolys(poly, setOf(f, g), centroids))
            }
        }

        // 3. 20 Corner pieces (mutually adjacent triple {f, g, h})
        val seenCorners = HashSet<String>(24)
        for (f in faces) {
            val nbrs = f.neighbors
            for (k in 0 until 5) {
                val g = nbrs[k]
                val h = nbrs[(k + 1) % 5]
                val key = listOf(f.ordinal, g.ordinal, h.ordinal).sorted().joinToString(",")
                if (!seenCorners.add(key)) continue
                var poly = clipConvex(baseDodec, scale(f.normal, -1f), -cutD)
                poly = clipConvex(poly, scale(g.normal, -1f), -cutD)
                poly = clipConvex(poly, scale(h.normal, -1f), -cutD)
                pieces.add(buildPieceFromPolys(poly, setOf(f, g, h), centroids))
            }
        }

        check(pieces.size == 62) { "Expected 62 Megaminx pieces, got ${pieces.size}" }
        return pieces
    }
}
