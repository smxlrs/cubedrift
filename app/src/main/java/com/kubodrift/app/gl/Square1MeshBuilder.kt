package com.kubodrift.app.gl

import com.kubodrift.app.cube.CubeColor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

class Square1EdgeMesh(
    val body: MeshData,
    val capSticker: MeshData,
    val outerSticker: MeshData
)

class Square1CornerMesh(
    val body: MeshData,
    val capSticker: MeshData,
    val leftOuterSticker: MeshData,
    val rightOuterSticker: MeshData
)

class Square1EquatorHalfMesh(
    val body: MeshData,
    val stickers: List<Pair<CubeColor, MeshData>>
)

class Square1Meshes(
    val edge: Square1EdgeMesh,
    val corner: Square1CornerMesh,
    val equatorLeft: Square1EquatorHalfMesh,
    val equatorRight: Square1EquatorHalfMesh
)

/**
 * Procedural 3D mesh builder for a Square-1 matching exact 30°/60° geometry:
 * - Cube half-extent H = 1.50f
 * - Top layer y in [+0.50f, +1.50f], Equator y in [-0.50f, +0.50f], Bottom layer y in [-1.50f, -0.50f]
 * - Slice plane at +15°..+195°, rotation axis normal n_plane = (cos 15°, 0, -sin 15°)
 */
object Square1MeshBuilder {

    const val H = 1.50f
    private const val Y_BOT = 0.50f
    private const val Y_TOP = 1.50f
    private const val EQ_HALF = 0.50f
    private const val SHRINK = 0.965f
    private const val STICKER_INSET = 0.84f
    private const val STICKER_LIFT = 0.020f

    private val RAD15 = 15.0 * PI / 180.0
    private val RAD30 = 30.0 * PI / 180.0
    private val TAN15 = tan(RAD15).toFloat()
    private val COS15 = cos(RAD15).toFloat()
    private val SIN15 = sin(RAD15).toFloat()
    private val SIN30 = sin(RAD30).toFloat()
    private val COS30 = cos(RAD30).toFloat()

    /** Unit normal of the slice plane pointing into the right (sliceable) half (slots 0..5). */
    val SLICE_AXIS = floatArrayOf(COS15, 0f, -SIN15)

    /** Azimuth start angle (degrees CCW from +Z toward +X) for slot 0..11. */
    fun slotStartAngleDeg(slot: Int): Float = 15f + slot * 30f

    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun add(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])
    private fun scale(a: FloatArray, s: Float) = floatArrayOf(a[0] * s, a[1] * s, a[2] * s)
    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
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
        val inv = 1f / pts.size
        return floatArrayOf(sx * inv, sy * inv, sz * inv)
    }

    private fun shrinkPt(p: FloatArray, c: FloatArray, f: Float) = floatArrayOf(
        c[0] + (p[0] - c[0]) * f,
        c[1] + (p[1] - c[1]) * f,
        c[2] + (p[2] - c[2]) * f
    )

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vb = ByteBuffer.allocateDirect(verts.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in verts) put(f); position(0) }
        val nb = ByteBuffer.allocateDirect(norms.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            .apply { for (f in norms) put(f); position(0) }
        return MeshData(vb, nb, verts.size / 3)
    }

    private fun buildPrism(base2D: List<Pair<Float, Float>>, y0: Float, y1: Float): Pair<MeshData, FloatArray> {
        val bot = base2D.map { (x, z) -> floatArrayOf(x, y0, z) }
        val top = base2D.map { (x, z) -> floatArrayOf(x, y1, z) }
        val centroid = avg(bot + top)
        val polys = ArrayList<List<FloatArray>>(base2D.size + 2)
        polys.add(top)
        polys.add(bot.asReversed())
        for (i in base2D.indices) {
            val j = (i + 1) % base2D.size
            polys.add(listOf(bot[i], bot[j], top[j], top[i]))
        }
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        for (poly in polys) {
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
        return toMeshData(verts, norms) to centroid
    }

    private fun buildSticker(poly: List<FloatArray>, faceNormal: FloatArray, bodyCentroid: FloatArray): MeshData {
        val shrunk = poly.map { shrinkPt(it, bodyCentroid, SHRINK) }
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

    fun buildMeshes(): Square1Meshes {
        val up = floatArrayOf(0f, 1f, 0f)
        val front = floatArrayOf(0f, 0f, 1f)

        // 1. Canonical 30° Edge Piece (centered along +Z, on U layer)
        val ex = H * TAN15
        val edgeBase = listOf(0f to 0f, -ex to H, ex to H)
        val (edgeBody, edgeCentroid) = buildPrism(edgeBase, Y_BOT, Y_TOP)
        val edgeCap = buildSticker(
            edgeBase.map { (x, z) -> floatArrayOf(x, Y_TOP, z) },
            up,
            edgeCentroid
        )
        val edgeOuter = buildSticker(
            listOf(
                floatArrayOf(-ex, Y_BOT, H),
                floatArrayOf(ex, Y_BOT, H),
                floatArrayOf(ex, Y_TOP, H),
                floatArrayOf(-ex, Y_TOP, H)
            ),
            front,
            edgeCentroid
        )

        // 2. Canonical 60° Corner Piece (centered along +Z, on U layer)
        // Left face normal sits at -15° from +Z; right face normal sits at +15° from +Z
        val rMid = H / COS15
        val lx = -rMid * SIN30; val lz = rMid * COS30
        val rx = rMid * SIN30; val rz = rMid * COS30
        val tipZ = H * sqrt(2f)
        val cornerBase = listOf(0f to 0f, lx to lz, 0f to tipZ, rx to rz)
        val (cornerBody, cornerCentroid) = buildPrism(cornerBase, Y_BOT, Y_TOP)
        val cornerCap = buildSticker(
            cornerBase.map { (x, z) -> floatArrayOf(x, Y_TOP, z) },
            up,
            cornerCentroid
        )
        val leftNormal = norm(floatArrayOf(lz - tipZ, 0f, 0f - lx)) // outward normal pointing toward -X/+Z
        val leftPoly = listOf(
            floatArrayOf(lx, Y_BOT, lz),
            floatArrayOf(0f, Y_BOT, tipZ),
            floatArrayOf(0f, Y_TOP, tipZ),
            floatArrayOf(lx, Y_TOP, lz)
        )
        val lnFixed = if (dot(leftNormal, avg(leftPoly)) < 0f) scale(leftNormal, -1f) else leftNormal
        val cornerLeft = buildSticker(leftPoly, lnFixed, cornerCentroid)

        val rightNormal = norm(floatArrayOf(tipZ - rz, 0f, rx - 0f))
        val rightPoly = listOf(
            floatArrayOf(0f, Y_BOT, tipZ),
            floatArrayOf(rx, Y_BOT, rz),
            floatArrayOf(rx, Y_TOP, rz),
            floatArrayOf(0f, Y_TOP, tipZ)
        )
        val rnFixed = if (dot(rightNormal, avg(rightPoly)) < 0f) scale(rightNormal, -1f) else rightNormal
        val cornerRight = buildSticker(rightPoly, rnFixed, cornerCentroid)

        // 3. Equator Left & Right halves split by x = z * tan(15°)
        val dx = H * TAN15
        val leftBase = listOf(-H to -H, -dx to -H, dx to H, -H to H)
        val (eqLeftBody, eqLeftCentroid) = buildPrism(leftBase, -EQ_HALF, EQ_HALF)
        val eqLeftStickers = listOf(
            CubeColor.F to buildSticker(
                listOf(floatArrayOf(-H, -EQ_HALF, H), floatArrayOf(dx, -EQ_HALF, H), floatArrayOf(dx, EQ_HALF, H), floatArrayOf(-H, EQ_HALF, H)),
                floatArrayOf(0f, 0f, 1f),
                eqLeftCentroid
            ),
            CubeColor.L to buildSticker(
                listOf(floatArrayOf(-H, -EQ_HALF, -H), floatArrayOf(-H, -EQ_HALF, H), floatArrayOf(-H, EQ_HALF, H), floatArrayOf(-H, EQ_HALF, -H)),
                floatArrayOf(-1f, 0f, 0f),
                eqLeftCentroid
            ),
            CubeColor.B to buildSticker(
                listOf(floatArrayOf(-dx, -EQ_HALF, -H), floatArrayOf(-H, -EQ_HALF, -H), floatArrayOf(-H, EQ_HALF, -H), floatArrayOf(-dx, EQ_HALF, -H)),
                floatArrayOf(0f, 0f, -1f),
                eqLeftCentroid
            )
        )

        val rightBase = listOf(-dx to -H, H to -H, H to H, dx to H)
        val (eqRightBody, eqRightCentroid) = buildPrism(rightBase, -EQ_HALF, EQ_HALF)
        val eqRightStickers = listOf(
            CubeColor.F to buildSticker(
                listOf(floatArrayOf(dx, -EQ_HALF, H), floatArrayOf(H, -EQ_HALF, H), floatArrayOf(H, EQ_HALF, H), floatArrayOf(dx, EQ_HALF, H)),
                floatArrayOf(0f, 0f, 1f),
                eqRightCentroid
            ),
            CubeColor.R to buildSticker(
                listOf(floatArrayOf(H, -EQ_HALF, H), floatArrayOf(H, -EQ_HALF, -H), floatArrayOf(H, EQ_HALF, -H), floatArrayOf(H, EQ_HALF, H)),
                floatArrayOf(1f, 0f, 0f),
                eqRightCentroid
            ),
            CubeColor.B to buildSticker(
                listOf(floatArrayOf(H, -EQ_HALF, -H), floatArrayOf(-dx, -EQ_HALF, -H), floatArrayOf(-dx, EQ_HALF, -H), floatArrayOf(H, EQ_HALF, -H)),
                floatArrayOf(0f, 0f, -1f),
                eqRightCentroid
            )
        )

        return Square1Meshes(
            edge = Square1EdgeMesh(edgeBody, edgeCap, edgeOuter),
            corner = Square1CornerMesh(cornerBody, cornerCap, cornerLeft, cornerRight),
            equatorLeft = Square1EquatorHalfMesh(eqLeftBody, eqLeftStickers),
            equatorRight = Square1EquatorHalfMesh(eqRightBody, eqRightStickers)
        )
    }
}
