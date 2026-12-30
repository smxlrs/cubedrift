package com.kubodrift.app.gl

import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbAxis
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

sealed interface HandTwistCommit {
    data class NxN(val moves: List<CubeMove>) : HandTwistCommit {
        constructor(move: CubeMove) : this(listOf(move))
    }
    data class ShapeMod(val moves: List<CubeMove>) : HandTwistCommit {
        constructor(move: CubeMove) : this(listOf(move))
    }
    data class Pyraminx(val move: PyraminxMove) : HandTwistCommit
    data class Skewb(val move: SkewbMove) : HandTwistCommit
    data class Megaminx(val move: MegaminxMove) : HandTwistCommit
    data class Square1(val move: Square1Move) : HandTwistCommit
}

sealed interface TwistTarget {
    data class NxNLayer(val face: CubeFace, val layer: MoveLayer) : TwistTarget
    data class NxNMiddleSlice(val axisIdx: Int, val size: Int) : TwistTarget
    data class ShapeModLayer(val face: CubeFace) : TwistTarget
    data class ShapeModMiddleSlice(val axisIdx: Int) : TwistTarget
    data class PyraminxLayer(val axis: PyraminxAxis, val tipOnly: Boolean) : TwistTarget
    data class PyraminxBaseLayer(val axis: PyraminxAxis) : TwistTarget
    data class SkewbLayer(val axis: SkewbAxis, val invertedHalf: Boolean = false) : TwistTarget
    data class MegaminxLayer(val face: MegaminxFace) : TwistTarget
    data class Square1Turn(val isTop: Boolean) : TwistTarget
    data class Square1Slice(val canSlice: Boolean) : TwistTarget
}

data class CameraCompRotation(
    val axisX: Float,
    val axisY: Float,
    val axisZ: Float,
    val angleDeg: Float
)

data class HandTwistResolution(
    val commit: HandTwistCommit,
    val cameraComp: CameraCompRotation? = null
)

data class TwistCandidate(
    val target: TwistTarget,
    val axisX: Float,
    val axisY: Float,
    val axisZ: Float,
    val screenUx: Float,
    val screenUy: Float,
    val pxPerRad: Float
)

data class LiveTwistRender(
    val target: TwistTarget,
    val angleDeg: Float
)

data class RayHit(
    val t: Float,
    val point: FloatArray,
    val normal: FloatArray
)

/**
 * Pure-Kotlin 3D ray picking, swipe-to-axis projection, and magnetic snap physics
 * shared by all 12 puzzles (zero dependency on android.opengl.Matrix so JVM tests run cleanly).
 */
object HandTwistEngine {

    private const val EPS = 1e-6f
    private const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()
    private const val DEG_TO_RAD = (Math.PI / 180.0).toFloat()
    // Ergonomic multiplier so dragging across one face width turns ~90° instead of ~40°
    private const val DRAG_SENSITIVITY = 2.2f

    // Exact Mirror Cube solved piece bounds matching ShapeModMeshBuilder.buildMirrorPieces()
    private val MIRROR_X_BOUNDS = floatArrayOf(-1.10f, -ShapeModMeshBuilder.CUT, ShapeModMeshBuilder.CUT, 1.90f)
    private val MIRROR_Y_BOUNDS = floatArrayOf(-1.88f, -ShapeModMeshBuilder.CUT, ShapeModMeshBuilder.CUT, 1.12f)
    private val MIRROR_Z_BOUNDS = floatArrayOf(-1.16f, -ShapeModMeshBuilder.CUT, ShapeModMeshBuilder.CUT, 1.84f)

    private val PYRA_FACE_AXES = mapOf(
        PyraminxFace.F to Triple(PyraminxAxis.U, PyraminxAxis.L, PyraminxAxis.R),
        PyraminxFace.R to Triple(PyraminxAxis.U, PyraminxAxis.R, PyraminxAxis.B),
        PyraminxFace.L to Triple(PyraminxAxis.U, PyraminxAxis.B, PyraminxAxis.L),
        PyraminxFace.D to Triple(PyraminxAxis.B, PyraminxAxis.R, PyraminxAxis.L)
    )

    // ---- Pure-Kotlin 4x4 column-major matrix & ray math ----

    fun mulMat4(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (col in 0..3) {
            val b0 = b[col * 4]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]
            out[col * 4] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
    }

    /** Exact cofactor-expansion inverse for a column-major 4x4 matrix. */
    fun invertMat4(out: FloatArray, m: FloatArray): Boolean {
        val inv = FloatArray(16)
        inv[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] +
            m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10]
        inv[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] -
            m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10]
        inv[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] +
            m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9]
        inv[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] -
            m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9]
        inv[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] -
            m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10]
        inv[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] +
            m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10]
        inv[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] -
            m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9]
        inv[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] +
            m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9]
        inv[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] +
            m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6]
        inv[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] -
            m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6]
        inv[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] +
            m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5]
        inv[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] -
            m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5]
        inv[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] -
            m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6]
        inv[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] +
            m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6]
        inv[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] -
            m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5]
        inv[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] +
            m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5]

        var det = m[0] * inv[0] + m[1] * inv[4] + m[2] * inv[8] + m[3] * inv[12]
        if (abs(det) < 1e-12f) return false
        det = 1f / det
        for (i in 0..15) out[i] = inv[i] * det
        return true
    }

    fun projectToScreen(
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        x: Float,
        y: Float,
        z: Float
    ): Pair<Float, Float>? {
        val cx = mvp[0] * x + mvp[4] * y + mvp[8] * z + mvp[12]
        val cy = mvp[1] * x + mvp[5] * y + mvp[9] * z + mvp[13]
        val cw = mvp[3] * x + mvp[7] * y + mvp[11] * z + mvp[15]
        if (abs(cw) < EPS) return null
        val ndcX = cx / cw
        val ndcY = cy / cw
        return ((ndcX + 1f) * 0.5f * vw) to ((1f - ndcY) * 0.5f * vh)
    }

    private fun unprojectPoint(invMvp: FloatArray, ndcX: Float, ndcY: Float, ndcZ: Float): FloatArray? {
        val wx = invMvp[0] * ndcX + invMvp[4] * ndcY + invMvp[8] * ndcZ + invMvp[12]
        val wy = invMvp[1] * ndcX + invMvp[5] * ndcY + invMvp[9] * ndcZ + invMvp[13]
        val wz = invMvp[2] * ndcX + invMvp[6] * ndcY + invMvp[10] * ndcZ + invMvp[14]
        val ww = invMvp[3] * ndcX + invMvp[7] * ndcY + invMvp[11] * ndcZ + invMvp[15]
        if (abs(ww) < EPS) return null
        val invW = 1f / ww
        return floatArrayOf(wx * invW, wy * invW, wz * invW)
    }

    /** Returns puzzle-local (origin, unitDir) ray for screen pixel (sx, sy). */
    fun unprojectRay(
        invMvp: FloatArray,
        vw: Float,
        vh: Float,
        sx: Float,
        sy: Float
    ): Pair<FloatArray, FloatArray>? {
        if (vw <= 1f || vh <= 1f) return null
        val ndcX = (2f * sx / vw) - 1f
        val ndcY = 1f - (2f * sy / vh)
        val nearP = unprojectPoint(invMvp, ndcX, ndcY, -1f) ?: return null
        val farP = unprojectPoint(invMvp, ndcX, ndcY, 1f) ?: return null
        val dx = farP[0] - nearP[0]
        val dy = farP[1] - nearP[1]
        val dz = farP[2] - nearP[2]
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < EPS) return null
        return nearP to floatArrayOf(dx / len, dy / len, dz / len)
    }

    private fun dot(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    private fun norm(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(EPS)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }

    /** Transforms a point by a pure rotation matrix (upper-left 3x3). */
    private fun rotPoint(m: FloatArray, p: FloatArray): FloatArray = floatArrayOf(
        m[0] * p[0] + m[4] * p[1] + m[8] * p[2],
        m[1] * p[0] + m[5] * p[1] + m[9] * p[2],
        m[2] * p[0] + m[6] * p[1] + m[10] * p[2]
    )

    /** Transforms a point by the transpose (inverse) of a pure rotation matrix. */
    private fun rotPointTranspose(m: FloatArray, p: FloatArray): FloatArray = floatArrayOf(
        m[0] * p[0] + m[1] * p[1] + m[2] * p[2],
        m[4] * p[0] + m[5] * p[1] + m[6] * p[2],
        m[8] * p[0] + m[9] * p[1] + m[10] * p[2]
    )

    private fun buildRotY(deg: Float): FloatArray {
        val rad = deg * DEG_TO_RAD
        val c = cos(rad)
        val s = sin(rad)
        return floatArrayOf(
            c, 0f, -s, 0f,
            0f, 1f, 0f, 0f,
            s, 0f, c, 0f,
            0f, 0f, 0f, 1f
        )
    }

    private fun buildRotZ180(): FloatArray = floatArrayOf(
        -1f, 0f, 0f, 0f,
        0f, -1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )

    private fun buildAxisAngleRot(ax: Float, ay: Float, az: Float, deg: Float): FloatArray {
        val rad = deg * DEG_TO_RAD
        val c = cos(rad)
        val s = sin(rad)
        val nc = 1f - c
        return floatArrayOf(
            ax * ax * nc + c, ax * ay * nc + az * s, ax * az * nc - ay * s, 0f,
            ay * ax * nc - az * s, ay * ay * nc + c, ay * az * nc + ax * s, 0f,
            az * ax * nc + ay * s, az * ay * nc - ax * s, az * az * nc + c, 0f,
            0f, 0f, 0f, 1f
        )
    }

    fun postRotateMat4(out: FloatArray, mat: FloatArray, ax: Float, ay: Float, az: Float, deg: Float) {
        mulMat4(out, mat, buildAxisAngleRot(ax, ay, az, deg))
    }

    private fun intersectRaySphere(ro: FloatArray, rd: FloatArray, radius: Float): Boolean {
        val b = dot(ro, rd)
        val c = dot(ro, ro) - radius * radius
        if (c <= 0f) return true
        if (b > 0f) return false
        return (b * b - c) >= 0f
    }

    fun intersectRayAabb(
        ro: FloatArray,
        rd: FloatArray,
        x0: Float,
        x1: Float,
        y0: Float,
        y1: Float,
        z0: Float,
        z1: Float
    ): RayHit? {
        var tMin = -Float.MAX_VALUE
        var tMax = Float.MAX_VALUE
        var nx = 0f; var ny = 0f; var nz = 0f

        fun slab(o: Float, d: Float, lo: Float, hi: Float, ax: Float, ay: Float, az: Float): Boolean {
            if (abs(d) < EPS) {
                return o in lo..hi
            }
            val invD = 1f / d
            var t1 = (lo - o) * invD
            var t2 = (hi - o) * invD
            var nSign = -1f
            if (t1 > t2) {
                val tmp = t1; t1 = t2; t2 = tmp
                nSign = 1f
            }
            if (t1 > tMin) {
                tMin = t1
                nx = ax * nSign
                ny = ay * nSign
                nz = az * nSign
            }
            if (t2 < tMax) tMax = t2
            return tMin <= tMax
        }

        if (!slab(ro[0], rd[0], x0, x1, 1f, 0f, 0f)) return null
        if (!slab(ro[1], rd[1], y0, y1, 0f, 1f, 0f)) return null
        if (!slab(ro[2], rd[2], z0, z1, 0f, 0f, 1f)) return null
        if (tMax < 0f) return null
        val t = if (tMin >= 0f) tMin else return null
        val hit = floatArrayOf(ro[0] + rd[0] * t, ro[1] + rd[1] * t, ro[2] + rd[2] * t)
        return RayHit(t, hit, floatArrayOf(nx, ny, nz))
    }

    data class TriHit(
        val t: Float,
        val point: FloatArray,
        val wA: Float,
        val wB: Float,
        val wC: Float
    )

    /** Möller–Trumbore ray-triangle intersection (two-sided, returns barycentric weights). */
    fun intersectRayTriangle(
        ro: FloatArray,
        rd: FloatArray,
        a: FloatArray,
        b: FloatArray,
        c: FloatArray
    ): TriHit? {
        val e1x = b[0] - a[0]; val e1y = b[1] - a[1]; val e1z = b[2] - a[2]
        val e2x = c[0] - a[0]; val e2y = c[1] - a[1]; val e2z = c[2] - a[2]
        val hx = rd[1] * e2z - rd[2] * e2y
        val hy = rd[2] * e2x - rd[0] * e2z
        val hz = rd[0] * e2y - rd[1] * e2x
        val det = e1x * hx + e1y * hy + e1z * hz
        if (abs(det) < 1e-7f) return null
        val invDet = 1f / det
        val sx = ro[0] - a[0]; val sy = ro[1] - a[1]; val sz = ro[2] - a[2]
        val u = (sx * hx + sy * hy + sz * hz) * invDet
        if (u < -1e-4f || u > 1.0001f) return null
        val qx = sy * e1z - sz * e1y
        val qy = sz * e1x - sx * e1z
        val qz = sx * e1y - sy * e1x
        val v = (rd[0] * qx + rd[1] * qy + rd[2] * qz) * invDet
        if (v < -1e-4f || u + v > 1.0001f) return null
        val t = (e2x * qx + e2y * qy + e2z * qz) * invDet
        if (t <= 1e-4f) return null
        val wA = (1f - u - v).coerceIn(0f, 1f)
        val wB = u.coerceIn(0f, 1f)
        val wC = v.coerceIn(0f, 1f)
        return TriHit(
            t = t,
            point = floatArrayOf(ro[0] + rd[0] * t, ro[1] + rd[1] * t, ro[2] + rd[2] * t),
            wA = wA,
            wB = wB,
            wC = wC
        )
    }

    /** Iterates triangles in MeshData without mutating vertexBuffer position. */
    fun intersectRayMesh(ro: FloatArray, rd: FloatArray, mesh: MeshData): RayHit? {
        val vb = mesh.vertexBuffer
        val triCount = mesh.vertexCount / 3
        var bestT = Float.MAX_VALUE
        var bestHit: FloatArray? = null
        var bestNormal: FloatArray? = null
        val a = FloatArray(3)
        val b = FloatArray(3)
        val c = FloatArray(3)
        for (i in 0 until triCount) {
            val base = i * 9
            a[0] = vb.get(base); a[1] = vb.get(base + 1); a[2] = vb.get(base + 2)
            b[0] = vb.get(base + 3); b[1] = vb.get(base + 4); b[2] = vb.get(base + 5)
            c[0] = vb.get(base + 6); c[1] = vb.get(base + 7); c[2] = vb.get(base + 8)
            val e1x = b[0] - a[0]; val e1y = b[1] - a[1]; val e1z = b[2] - a[2]
            val e2x = c[0] - a[0]; val e2y = c[1] - a[1]; val e2z = c[2] - a[2]
            val hx = rd[1] * e2z - rd[2] * e2y
            val hy = rd[2] * e2x - rd[0] * e2z
            val hz = rd[0] * e2y - rd[1] * e2x
            val det = e1x * hx + e1y * hy + e1z * hz
            if (abs(det) < 1e-7f) continue // two-sided Möller–Trumbore for thin/curved shape-mod meshes
            val invDet = 1f / det
            val sx = ro[0] - a[0]; val sy = ro[1] - a[1]; val sz = ro[2] - a[2]
            val u = (sx * hx + sy * hy + sz * hz) * invDet
            if (u < 0f || u > 1f) continue
            val qx = sy * e1z - sz * e1y
            val qy = sz * e1x - sx * e1z
            val qz = sx * e1y - sy * e1x
            val v = (rd[0] * qx + rd[1] * qy + rd[2] * qz) * invDet
            if (v < 0f || u + v > 1f) continue
            val t = (e2x * qx + e2y * qy + e2z * qz) * invDet
            if (t > 1e-4f && t < bestT) {
                bestT = t
                bestHit = floatArrayOf(ro[0] + rd[0] * t, ro[1] + rd[1] * t, ro[2] + rd[2] * t)
                val sign = if (det < 0f) -1f else 1f
                val nx = (e1y * e2z - e1z * e2y) * sign
                val ny = (e1z * e2x - e1x * e2z) * sign
                val nz = (e1x * e2y - e1y * e2x) * sign
                bestNormal = norm(floatArrayOf(nx, ny, nz))
            }
        }
        return if (bestHit != null && bestNormal != null) RayHit(bestT, bestHit, bestNormal) else null
    }

    /**
     * Projects an infinitesimal positive right-hand rotation around [axis] at [hitPoint]
     * into screen pixels per radian.
     */
    fun buildCandidate(
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        hitPoint: FloatArray,
        axisX: Float,
        axisY: Float,
        axisZ: Float,
        target: TwistTarget
    ): TwistCandidate? {
        val len = sqrt(axisX * axisX + axisY * axisY + axisZ * axisZ)
        if (len < EPS) return null
        val ax = axisX / len; val ay = axisY / len; val az = axisZ / len
        // v = axis x hitPoint (instantaneous tangent velocity for +1 rad rotation)
        val wx = ay * hitPoint[2] - az * hitPoint[1]
        val wy = az * hitPoint[0] - ax * hitPoint[2]
        val wz = ax * hitPoint[1] - ay * hitPoint[0]
        val p0 = projectToScreen(mvp, vw, vh, hitPoint[0], hitPoint[1], hitPoint[2]) ?: return null
        val step = 0.08f
        val p1 = projectToScreen(
            mvp, vw, vh,
            hitPoint[0] + wx * step,
            hitPoint[1] + wy * step,
            hitPoint[2] + wz * step
        ) ?: return null
        val vx = (p1.first - p0.first) / step
        val vy = (p1.second - p0.second) / step
        val pxPerRad = hypot(vx, vy)
        if (pxPerRad < 12f) return null
        return TwistCandidate(
            target = target,
            axisX = ax,
            axisY = ay,
            axisZ = az,
            screenUx = vx / pxPerRad,
            screenUy = vy / pxPerRad,
            pxPerRad = pxPerRad
        )
    }

    fun rotationAxis(face: CubeFace): Triple<Float, Float, Float> = when (face) {
        CubeFace.U, CubeFace.D -> Triple(0f, 1f, 0f)
        CubeFace.R, CubeFace.L -> Triple(1f, 0f, 0f)
        CubeFace.F, CubeFace.B -> Triple(0f, 0f, 1f)
    }

    fun axisVectorForIdx(axisIdx: Int): Triple<Float, Float, Float> = when (axisIdx) {
        0 -> Triple(1f, 0f, 0f)
        1 -> Triple(0f, 1f, 0f)
        else -> Triple(0f, 0f, 1f)
    }

    fun targetAxis(target: TwistTarget): Triple<Float, Float, Float> = when (target) {
        is TwistTarget.NxNLayer -> rotationAxis(target.face)
        is TwistTarget.NxNMiddleSlice -> axisVectorForIdx(target.axisIdx)
        is TwistTarget.ShapeModLayer -> rotationAxis(target.face)
        is TwistTarget.ShapeModMiddleSlice -> axisVectorForIdx(target.axisIdx)
        is TwistTarget.PyraminxLayer -> PyraminxMeshBuilder.axisVector(target.axis)
        is TwistTarget.PyraminxBaseLayer -> PyraminxMeshBuilder.axisVector(target.axis)
        is TwistTarget.SkewbLayer -> target.axis.triple()
        is TwistTarget.MegaminxLayer -> target.face.normalTriple()
        is TwistTarget.Square1Turn -> Triple(0f, 1f, 0f)
        is TwistTarget.Square1Slice -> {
            val s = Square1MeshBuilder.SLICE_AXIS
            Triple(s[0], s[1], s[2])
        }
    }

    // ---- Per-puzzle pickers (all 12 puzzles) ----

    private fun mapSliceToFaceLayer(
        s: Int,
        size: Int,
        negFace: CubeFace,
        posFace: CubeFace
    ): Pair<CubeFace, MoveLayer>? {
        if (size % 2 == 1 && s == size / 2) return null
        return when {
            s == 0 -> negFace to MoveLayer.OUTER
            s == size - 1 -> posFace to MoveLayer.OUTER
            s == 1 -> negFace to MoveLayer.INNER
            s == size - 2 -> posFace to MoveLayer.INNER
            s == 2 -> negFace to MoveLayer.INNER_3
            s == size - 3 -> posFace to MoveLayer.INNER_3
            else -> null
        }
    }

    fun pickNxN(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        size: Int
    ): List<TwistCandidate> {
        val hit = intersectRayAabb(ro, rd, -1.5f, 1.5f, -1.5f, 1.5f, -1.5f, 1.5f) ?: return emptyList()
        val p = hit.point
        val n = hit.normal
        val pitch = 3.0f / size
        val maxIdx = size - 1
        val ix = if (abs(n[0]) > 0.5f) (if (n[0] > 0f) maxIdx else 0) else floor((p[0] + 1.5f) / pitch).toInt().coerceIn(0, maxIdx)
        val iy = if (abs(n[1]) > 0.5f) (if (n[1] > 0f) maxIdx else 0) else floor((p[1] + 1.5f) / pitch).toInt().coerceIn(0, maxIdx)
        val iz = if (abs(n[2]) > 0.5f) (if (n[2] > 0f) maxIdx else 0) else floor((p[2] + 1.5f) / pitch).toInt().coerceIn(0, maxIdx)

        val out = ArrayList<TwistCandidate>(2)
        if (abs(n[0]) < 0.5f) {
            if (size % 2 == 1 && ix == size / 2) {
                buildCandidate(mvp, vw, vh, p, 1f, 0f, 0f, TwistTarget.NxNMiddleSlice(0, size))?.let(out::add)
            } else {
                mapSliceToFaceLayer(ix, size, CubeFace.L, CubeFace.R)?.let { (f, l) ->
                    buildCandidate(mvp, vw, vh, p, 1f, 0f, 0f, TwistTarget.NxNLayer(f, l))?.let(out::add)
                }
            }
        }
        if (abs(n[1]) < 0.5f) {
            if (size % 2 == 1 && iy == size / 2) {
                buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.NxNMiddleSlice(1, size))?.let(out::add)
            } else {
                mapSliceToFaceLayer(iy, size, CubeFace.D, CubeFace.U)?.let { (f, l) ->
                    buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.NxNLayer(f, l))?.let(out::add)
                }
            }
        }
        if (abs(n[2]) < 0.5f) {
            if (size % 2 == 1 && iz == size / 2) {
                buildCandidate(mvp, vw, vh, p, 0f, 0f, 1f, TwistTarget.NxNMiddleSlice(2, size))?.let(out::add)
            } else {
                mapSliceToFaceLayer(iz, size, CubeFace.B, CubeFace.F)?.let { (f, l) ->
                    buildCandidate(mvp, vw, vh, p, 0f, 0f, 1f, TwistTarget.NxNLayer(f, l))?.let(out::add)
                }
            }
        }
        return out
    }

    fun pickMirror(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        state: SuperCube3x3State
    ): List<TwistCandidate> {
        var bestT = Float.MAX_VALUE
        var bestSlot = -1
        var bestIx = 0; var bestIy = 0; var bestIz = 0
        var bestHit: FloatArray? = null
        var bestNormal: FloatArray? = null

        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                    val pid = state.pieceId[slot]
                    val pix = pid / 9
                    val piy = (pid % 9) / 3
                    val piz = pid % 3
                    val rotM = SuperCube3x3State.ROT_GL[state.rotIdx[slot]]
                    val localRo = rotPointTranspose(rotM, ro)
                    val localRd = rotPointTranspose(rotM, rd)
                    val hit = intersectRayAabb(
                        localRo, localRd,
                        MIRROR_X_BOUNDS[pix], MIRROR_X_BOUNDS[pix + 1],
                        MIRROR_Y_BOUNDS[piy], MIRROR_Y_BOUNDS[piy + 1],
                        MIRROR_Z_BOUNDS[piz], MIRROR_Z_BOUNDS[piz + 1]
                    ) ?: continue
                    if (hit.t < bestT) {
                        bestT = hit.t
                        bestSlot = slot
                        bestIx = ix; bestIy = iy; bestIz = iz
                        bestHit = rotPoint(rotM, hit.point)
                        bestNormal = norm(rotPoint(rotM, hit.normal))
                    }
                }
            }
        }
        if (bestSlot < 0 || bestHit == null || bestNormal == null) return emptyList()
        val p = bestHit
        val n = bestNormal
        val out = ArrayList<TwistCandidate>(3)
        fun tryTarget(target: TwistTarget, ax: Float, ay: Float, az: Float) {
            if (abs(ax * n[0] + ay * n[1] + az * n[2]) < 0.85f) {
                buildCandidate(mvp, vw, vh, p, ax, ay, az, target)?.let(out::add)
            }
        }
        when (bestIx) {
            0 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.L), 1f, 0f, 0f)
            1 -> tryTarget(TwistTarget.ShapeModMiddleSlice(0), 1f, 0f, 0f)
            2 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.R), 1f, 0f, 0f)
        }
        when (bestIy) {
            0 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.D), 0f, 1f, 0f)
            1 -> tryTarget(TwistTarget.ShapeModMiddleSlice(1), 0f, 1f, 0f)
            2 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.U), 0f, 1f, 0f)
        }
        when (bestIz) {
            0 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.B), 0f, 0f, 1f)
            1 -> tryTarget(TwistTarget.ShapeModMiddleSlice(2), 0f, 0f, 1f)
            2 -> tryTarget(TwistTarget.ShapeModLayer(CubeFace.F), 0f, 0f, 1f)
        }
        return out
    }

    fun pickMastermorphix(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        state: SuperCube3x3State,
        pieces: Array<ShapeModPieceMesh?>
    ): List<TwistCandidate> {
        if (!intersectRaySphere(ro, rd, 2.4f)) return emptyList()
        var bestT = Float.MAX_VALUE
        var bestIx = 0; var bestIy = 0; var bestIz = 0
        var bestHit: FloatArray? = null

        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                    val pid = state.pieceId[slot]
                    val piece = pieces[pid] ?: continue
                    val rotM = SuperCube3x3State.ROT_GL[state.rotIdx[slot]]
                    val localRo = rotPointTranspose(rotM, ro)
                    val localRd = rotPointTranspose(rotM, rd)
                    val hit = intersectRayMesh(localRo, localRd, piece.bodyMesh) ?: continue
                    if (hit.t < bestT) {
                        bestT = hit.t
                        bestIx = ix; bestIy = iy; bestIz = iz
                        bestHit = rotPoint(rotM, hit.point)
                    }
                }
            }
        }
        val p = bestHit ?: return emptyList()
        val out = ArrayList<TwistCandidate>(3)
        when (bestIx) {
            0 -> buildCandidate(mvp, vw, vh, p, 1f, 0f, 0f, TwistTarget.ShapeModLayer(CubeFace.L))?.let(out::add)
            1 -> buildCandidate(mvp, vw, vh, p, 1f, 0f, 0f, TwistTarget.ShapeModMiddleSlice(0))?.let(out::add)
            2 -> buildCandidate(mvp, vw, vh, p, 1f, 0f, 0f, TwistTarget.ShapeModLayer(CubeFace.R))?.let(out::add)
        }
        when (bestIy) {
            0 -> buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.ShapeModLayer(CubeFace.D))?.let(out::add)
            1 -> buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.ShapeModMiddleSlice(1))?.let(out::add)
            2 -> buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.ShapeModLayer(CubeFace.U))?.let(out::add)
        }
        when (bestIz) {
            0 -> buildCandidate(mvp, vw, vh, p, 0f, 0f, 1f, TwistTarget.ShapeModLayer(CubeFace.B))?.let(out::add)
            1 -> buildCandidate(mvp, vw, vh, p, 0f, 0f, 1f, TwistTarget.ShapeModMiddleSlice(2))?.let(out::add)
            2 -> buildCandidate(mvp, vw, vh, p, 0f, 0f, 1f, TwistTarget.ShapeModLayer(CubeFace.F))?.let(out::add)
        }
        return out
    }

    fun pickPyraminx(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float
    ): List<TwistCandidate> {
        var bestT = Float.MAX_VALUE
        var bestFace: PyraminxFace? = null
        var bestHit: TriHit? = null
        for (face in PyraminxFace.entries) {
            val (a, b, c) = PyraminxMeshBuilder.faceVertices(face)
            val hit = intersectRayTriangle(ro, rd, a, b, c) ?: continue
            if (hit.t < bestT) {
                bestT = hit.t
                bestFace = face
                bestHit = hit
            }
        }
        val face = bestFace ?: return emptyList()
        val hit = bestHit ?: return emptyList()
        val (axA, axB, axC) = PYRA_FACE_AXES.getValue(face)
        val p = hit.point
        val weights = listOf(axA to hit.wA, axB to hit.wB, axC to hit.wC)
        val tipHit = weights.firstOrNull { it.second > 0.667f }
        val out = ArrayList<TwistCandidate>(3)
        if (tipHit != null) {
            val (ax, ay, az) = PyraminxMeshBuilder.axisVector(tipHit.first)
            buildCandidate(mvp, vw, vh, p, ax, ay, az, TwistTarget.PyraminxLayer(tipHit.first, tipOnly = true))?.let(out::add)
            for ((axis, w) in weights) {
                if (axis != tipHit.first && w < 0.333f) {
                    val (bx, by, bz) = PyraminxMeshBuilder.axisVector(axis)
                    buildCandidate(mvp, vw, vh, p, bx, by, bz, TwistTarget.PyraminxBaseLayer(axis))?.let(out::add)
                }
            }
        } else {
            for ((axis, w) in weights) {
                val (ax, ay, az) = PyraminxMeshBuilder.axisVector(axis)
                val target = if (w >= 0.33f) {
                    TwistTarget.PyraminxLayer(axis, tipOnly = false)
                } else {
                    TwistTarget.PyraminxBaseLayer(axis)
                }
                buildCandidate(mvp, vw, vh, p, ax, ay, az, target)?.let(out::add)
            }
        }
        return out
    }

    fun pickSkewb(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float
    ): List<TwistCandidate> {
        val hit = intersectRayAabb(ro, rd, -1.48f, 1.48f, -1.48f, 1.48f, -1.48f, 1.48f) ?: return emptyList()
        val p = hit.point
        val scored = ArrayList<Pair<Float, TwistCandidate>>(4)
        for (axis in SkewbAxis.entries) {
            val n = axis.normal
            val d = dot(p, n)
            if (abs(d) > 0.05f) {
                val cand = buildCandidate(
                    mvp, vw, vh, p, n[0], n[1], n[2],
                    TwistTarget.SkewbLayer(axis, invertedHalf = d < 0f)
                )
                if (cand != null) scored.add(abs(d) to cand)
            }
        }
        val nHit = hit.normal
        val tangentL1 = (if (abs(nHit[0]) < 0.5f) abs(p[0]) else 0f) +
            (if (abs(nHit[1]) < 0.5f) abs(p[1]) else 0f) +
            (if (abs(nHit[2]) < 0.5f) abs(p[2]) else 0f)
        if (tangentL1 < 1.48f) {
            // Center diamond: prefer closest diagonal cut planes
            scored.sortBy { it.first }
        } else {
            // Corner triangle: prefer the corner's own apex axis over the opposite cut
            scored.sortByDescending { it.first }
        }
        val out = ArrayList<TwistCandidate>(4)
        for ((_, cand) in scored) {
            val duplicate = out.any { k ->
                abs(cand.screenUx * k.screenUx + cand.screenUy * k.screenUy) >= 0.94f
            }
            if (!duplicate) out.add(cand)
        }
        return out
    }

    fun pickMegaminx(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float
    ): List<TwistCandidate> {
        val r = MegaminxMeshBuilder.SCALE
        var tEnter = -Float.MAX_VALUE
        var tExit = Float.MAX_VALUE
        var hitFace: MegaminxFace? = null
        for (face in MegaminxFace.ALL_FACES) {
            val n = face.normal
            val num = r - dot(n, ro)
            val den = dot(n, rd)
            if (abs(den) < EPS) {
                if (num < 0f) return emptyList()
            } else {
                val t = num / den
                if (den < 0f) {
                    if (t > tEnter) {
                        tEnter = t
                        hitFace = face
                    }
                } else {
                    if (t < tExit) tExit = t
                }
                if (tEnter > tExit) return emptyList()
            }
        }
        if (tEnter <= 1e-4f || hitFace == null) return emptyList()
        val p = floatArrayOf(ro[0] + rd[0] * tEnter, ro[1] + rd[1] * tEnter, ro[2] + rd[2] * tEnter)
        val cutThresh = MegaminxFace.CUT_D * r
        val out = ArrayList<TwistCandidate>(5)
        for (nb in hitFace.neighbors) {
            if (dot(p, nb.normal) >= cutThresh - 0.03f) {
                buildCandidate(mvp, vw, vh, p, nb.nx, nb.ny, nb.nz, TwistTarget.MegaminxLayer(nb))?.let(out::add)
            }
        }
        return out
    }

    private enum class Sq1Zone { TOP, BOTTOM, EQUATOR }

    fun pickSquare1(
        ro: FloatArray,
        rd: FloatArray,
        mvp: FloatArray,
        vw: Float,
        vh: Float,
        state: Square1State,
        meshes: Square1Meshes
    ): List<TwistCandidate> {
        if (!intersectRaySphere(ro, rd, 2.3f)) return emptyList()
        var bestT = Float.MAX_VALUE
        var bestHit: FloatArray? = null
        var bestZone: Sq1Zone? = null
        val zFlip = buildRotZ180()
        val combined = FloatArray(16)

        fun testLayer(isTop: Boolean) {
            val zone = if (isTop) Sq1Zone.TOP else Sq1Zone.BOTTOM
            for ((pid, startSlot) in state.layerPieces(isTop)) {
                val info = Square1State.PIECES[pid]
                val centerAngDeg = Square1MeshBuilder.slotStartAngleDeg(startSlot) + if (info.isCorner) 30f else 15f
                val rotY = buildRotY(centerAngDeg)
                val rotM = if (isTop) rotY else {
                    mulMat4(combined, rotY, zFlip)
                    combined
                }
                val localRo = rotPointTranspose(rotM, ro)
                val localRd = rotPointTranspose(rotM, rd)
                val body = if (info.isCorner) meshes.corner.body else meshes.edge.body
                val hit = intersectRayMesh(localRo, localRd, body) ?: continue
                if (hit.t < bestT) {
                    bestT = hit.t
                    bestHit = rotPoint(rotM, hit.point)
                    bestZone = zone
                }
            }
        }

        testLayer(isTop = true)
        testLayer(isTop = false)

        // Equator left (fixed)
        intersectRayMesh(ro, rd, meshes.equatorLeft.body)?.let { hit ->
            if (hit.t < bestT) {
                bestT = hit.t
                bestHit = hit.point
                bestZone = Sq1Zone.EQUATOR
            }
        }
        // Equator right (may be flipped 180° around slice axis)
        val eqHit = if (state.equatorFlipped) {
            val sa = Square1MeshBuilder.SLICE_AXIS
            val eqRot = buildAxisAngleRot(sa[0], sa[1], sa[2], 180f)
            intersectRayMesh(rotPointTranspose(eqRot, ro), rotPointTranspose(eqRot, rd), meshes.equatorRight.body)?.let { h ->
                RayHit(h.t, rotPoint(eqRot, h.point), rotPoint(eqRot, h.normal))
            }
        } else {
            intersectRayMesh(ro, rd, meshes.equatorRight.body)
        }
        if (eqHit != null && eqHit.t < bestT) {
            bestT = eqHit.t
            bestHit = eqHit.point
            bestZone = Sq1Zone.EQUATOR
        }

        val p = bestHit ?: return emptyList()
        val zone = bestZone ?: return emptyList()
        val out = ArrayList<TwistCandidate>(2)
        when (zone) {
            Sq1Zone.TOP -> buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.Square1Turn(isTop = true))?.let(out::add)
            Sq1Zone.BOTTOM -> buildCandidate(mvp, vw, vh, p, 0f, 1f, 0f, TwistTarget.Square1Turn(isTop = false))?.let(out::add)
            Sq1Zone.EQUATOR -> Unit
        }
        val sa = Square1MeshBuilder.SLICE_AXIS
        if (dot(p, sa) > 0.02f) {
            buildCandidate(mvp, vw, vh, p, sa[0], sa[1], sa[2], TwistTarget.Square1Slice(canSlice = state.canSlice()))?.let(out::add)
        }
        return out
    }

    /** Picks the candidate whose screen-space tangent best matches drag vector (dx, dy). */
    fun lockCandidate(candidates: List<TwistCandidate>, dx: Float, dy: Float): TwistCandidate? {
        val len = hypot(dx, dy)
        if (len < 1e-4f || candidates.isEmpty()) return null
        val ux = dx / len
        val uy = dy / len
        var best: TwistCandidate? = null
        var bestScore = 0.28f // require clear alignment (~74° cone) so ambiguous drags fall back to camera
        for (c in candidates) {
            val score = abs(ux * c.screenUx + uy * c.screenUy)
            if (score > bestScore) {
                bestScore = score
                best = c
            }
        }
        return best
    }

    // ---- Snap & Commit Resolver ----

    fun resolveSnapAngle(
        target: TwistTarget,
        dragAngleDeg: Float,
        angularVelDegPerSec: Float,
        cancelled: Boolean
    ): Float {
        if (cancelled) return 0f
        val absDrag = abs(dragAngleDeg)
        val absVel = abs(angularVelDegPerSec)
        val sign = if (absDrag >= 1f) (if (dragAngleDeg >= 0f) 1f else -1f) else (if (angularVelDegPerSec >= 0f) 1f else -1f)
        return when (target) {
            is TwistTarget.NxNLayer, is TwistTarget.NxNMiddleSlice,
            is TwistTarget.ShapeModLayer, is TwistTarget.ShapeModMiddleSlice -> when {
                absDrag >= 135f -> sign * 180f
                absDrag >= 28f || (absVel >= 220f && absDrag >= 8f) -> sign * 90f
                else -> 0f
            }
            is TwistTarget.PyraminxLayer, is TwistTarget.PyraminxBaseLayer, is TwistTarget.SkewbLayer -> {
                if (absDrag >= 34f || (absVel >= 260f && absDrag >= 10f)) sign * 120f else 0f
            }
            is TwistTarget.MegaminxLayer -> {
                if (absDrag >= 22f || (absVel >= 180f && absDrag >= 6f)) sign * 72f else 0f
            }
            is TwistTarget.Square1Turn -> {
                if (absDrag < 10f && absVel < 160f) 0f
                else {
                    val projected = dragAngleDeg + (angularVelDegPerSec * 0.05f).coerceIn(-16f, 16f)
                    val steps = (projected / 30f).roundToInt().coerceIn(-6, 6)
                    steps * 30f
                }
            }
            is TwistTarget.Square1Slice -> {
                if (!target.canSlice) 0f
                else if (absDrag >= 42f || (absVel >= 300f && absDrag >= 14f)) sign * 180f
                else 0f
            }
        }
    }

    fun resolveCommit(target: TwistTarget, targetAngleDeg: Float): HandTwistResolution? {
        if (abs(targetAngleDeg) < 1f) return null
        return when (target) {
            is TwistTarget.NxNLayer -> {
                val cwAngle = when (target.face) {
                    CubeFace.U, CubeFace.R, CubeFace.F -> -90f
                    CubeFace.D, CubeFace.L, CubeFace.B -> 90f
                }
                val q = if (abs(targetAngleDeg) > 135f) 2 else if (targetAngleDeg * cwAngle > 0f) 1 else -1
                HandTwistResolution(HandTwistCommit.NxN(CubeMove.of(target.face, target.layer, q)))
            }
            is TwistTarget.NxNMiddleSlice -> {
                val (ax, ay, az) = axisVectorForIdx(target.axisIdx)
                val (posFace, negFace) = when (target.axisIdx) {
                    0 -> CubeFace.R to CubeFace.L
                    1 -> CubeFace.U to CubeFace.D
                    else -> CubeFace.F to CubeFace.B
                }
                val layer = when {
                    target.size >= 7 -> MoveLayer.WIDE_3
                    target.size >= 5 -> MoveLayer.WIDE
                    else -> MoveLayer.OUTER
                }
                val posQ: Int
                val negQ: Int
                if (abs(targetAngleDeg) > 135f) {
                    posQ = 2; negQ = 2
                } else if (targetAngleDeg > 0f) {
                    posQ = 1; negQ = -1
                } else {
                    posQ = -1; negQ = 1
                }
                val moves = listOf(CubeMove.of(posFace, layer, posQ), CubeMove.of(negFace, layer, negQ))
                HandTwistResolution(
                    HandTwistCommit.NxN(moves),
                    CameraCompRotation(ax, ay, az, targetAngleDeg)
                )
            }
            is TwistTarget.ShapeModLayer -> {
                val cwAngle = when (target.face) {
                    CubeFace.U, CubeFace.R, CubeFace.F -> -90f
                    CubeFace.D, CubeFace.L, CubeFace.B -> 90f
                }
                val q = if (abs(targetAngleDeg) > 135f) 2 else if (targetAngleDeg * cwAngle > 0f) 1 else -1
                HandTwistResolution(HandTwistCommit.ShapeMod(CubeMove.of(target.face, MoveLayer.OUTER, q)))
            }
            is TwistTarget.ShapeModMiddleSlice -> {
                val (ax, ay, az) = axisVectorForIdx(target.axisIdx)
                val (posFace, negFace) = when (target.axisIdx) {
                    0 -> CubeFace.R to CubeFace.L
                    1 -> CubeFace.U to CubeFace.D
                    else -> CubeFace.F to CubeFace.B
                }
                val posQ: Int
                val negQ: Int
                if (abs(targetAngleDeg) > 135f) {
                    posQ = 2; negQ = 2
                } else if (targetAngleDeg > 0f) {
                    posQ = 1; negQ = -1
                } else {
                    posQ = -1; negQ = 1
                }
                val moves = listOf(
                    CubeMove.of(posFace, MoveLayer.OUTER, posQ),
                    CubeMove.of(negFace, MoveLayer.OUTER, negQ)
                )
                HandTwistResolution(
                    HandTwistCommit.ShapeMod(moves),
                    CameraCompRotation(ax, ay, az, targetAngleDeg)
                )
            }
            is TwistTarget.PyraminxLayer -> {
                val cw = targetAngleDeg < 0f
                val move = PyraminxMove.entries.firstOrNull {
                    it.axis == target.axis && it.tipOnly == target.tipOnly && it.clockwise == cw
                } ?: return null
                HandTwistResolution(HandTwistCommit.Pyraminx(move))
            }
            is TwistTarget.PyraminxBaseLayer -> {
                val cw = targetAngleDeg > 0f
                val move = PyraminxMove.entries.firstOrNull {
                    it.axis == target.axis && !it.tipOnly && it.clockwise == cw
                } ?: return null
                val (ax, ay, az) = PyraminxMeshBuilder.axisVector(target.axis)
                HandTwistResolution(
                    HandTwistCommit.Pyraminx(move),
                    CameraCompRotation(ax, ay, az, targetAngleDeg)
                )
            }
            is TwistTarget.SkewbLayer -> {
                val cw = if (target.invertedHalf) targetAngleDeg > 0f else targetAngleDeg < 0f
                val move = SkewbMove.entries.firstOrNull {
                    it.axis == target.axis && it.clockwise == cw
                } ?: return null
                val comp = if (target.invertedHalf) {
                    val (ax, ay, az) = target.axis.triple()
                    CameraCompRotation(ax, ay, az, targetAngleDeg)
                } else null
                HandTwistResolution(HandTwistCommit.Skewb(move), comp)
            }
            is TwistTarget.MegaminxLayer -> {
                val cw = targetAngleDeg < 0f
                val move = MegaminxMove.entries.firstOrNull {
                    it.face == target.face && it.clockwise == cw
                } ?: return null
                HandTwistResolution(HandTwistCommit.Megaminx(move))
            }
            is TwistTarget.Square1Turn -> {
                val steps = (targetAngleDeg / 30f).roundToInt()
                if (steps == 0) return null
                val move = if (target.isTop) {
                    val u = Square1Move.normalizeTurn(-steps)
                    if (u == 0) return null
                    Square1Move.Turn(u, 0)
                } else {
                    val d = Square1Move.normalizeTurn(steps)
                    if (d == 0) return null
                    Square1Move.Turn(0, d)
                }
                HandTwistResolution(HandTwistCommit.Square1(move))
            }
            is TwistTarget.Square1Slice -> {
                if (!target.canSlice) null else HandTwistResolution(HandTwistCommit.Square1(Square1Move.Slice))
            }
        }
    }

    fun buildCommit(target: TwistTarget, targetAngleDeg: Float): HandTwistCommit? =
        resolveCommit(target, targetAngleDeg)?.commit

    /** Computes screen-space delta projected onto locked candidate axis in degrees. */
    fun dragAngleDeg(candidate: TwistCandidate, dx: Float, dy: Float): Float {
        val projPx = dx * candidate.screenUx + dy * candidate.screenUy
        val rawDeg = (projPx / candidate.pxPerRad.coerceAtLeast(12f)) * RAD_TO_DEG * DRAG_SENSITIVITY
        return when (val t = candidate.target) {
            is TwistTarget.Square1Slice -> {
                if (!t.canSlice) {
                    // Subtle rubbery resistance feedback when seam is blocked
                    (rawDeg * 0.14f).coerceIn(-12f, 12f)
                } else {
                    rawDeg.coerceIn(-210f, 210f)
                }
            }
            is TwistTarget.NxNLayer, is TwistTarget.NxNMiddleSlice,
            is TwistTarget.ShapeModLayer, is TwistTarget.ShapeModMiddleSlice -> rawDeg.coerceIn(-210f, 210f)
            is TwistTarget.PyraminxLayer, is TwistTarget.PyraminxBaseLayer,
            is TwistTarget.SkewbLayer -> rawDeg.coerceIn(-150f, 150f)
            is TwistTarget.MegaminxLayer -> rawDeg.coerceIn(-100f, 100f)
            is TwistTarget.Square1Turn -> rawDeg.coerceIn(-195f, 195f)
        }
    }
}
