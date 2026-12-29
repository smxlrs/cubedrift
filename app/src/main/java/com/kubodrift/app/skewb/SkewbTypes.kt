package com.kubodrift.app.skewb

import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * WCA Fixed-Corner Skewb axes (anchor corner UFR (+1, +1, +1) never moves):
 * - U: UBL (-1, +1, -1)
 * - R: DRB (+1, -1, -1)
 * - L: DLF (-1, -1, +1)
 * - B: DBL (-1, -1, -1)
 */
enum class SkewbAxis(val x: Float, val y: Float, val z: Float) {
    U(-1f, 1f, -1f),
    R(1f, -1f, -1f),
    L(-1f, -1f, 1f),
    B(-1f, -1f, -1f);

    val normal: FloatArray = run {
        val len = sqrt(x * x + y * y + z * z)
        floatArrayOf(x / len, y / len, z / len)
    }

    fun triple(): Triple<Float, Float, Float> = Triple(normal[0], normal[1], normal[2])
}

/**
 * All 8 WCA Skewb moves (120° CW/CCW looking from outside along each vertex axis).
 */
enum class SkewbMove(
    val notation: String,
    val axis: SkewbAxis,
    val clockwise: Boolean
) {
    U("U", SkewbAxis.U, true),
    U_PRIME("U'", SkewbAxis.U, false),
    R("R", SkewbAxis.R, true),
    R_PRIME("R'", SkewbAxis.R, false),
    L("L", SkewbAxis.L, true),
    L_PRIME("L'", SkewbAxis.L, false),
    B("B", SkewbAxis.B, true),
    B_PRIME("B'", SkewbAxis.B, false);

    fun inverse(): SkewbMove = entries.first { it.axis == axis && it.clockwise != clockwise }

    companion object {
        private val BY_NOTATION = entries.associateBy { it.notation }

        fun parseSequence(sequence: String): List<SkewbMove> =
            sequence.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .mapNotNull { BY_NOTATION[it] }
    }
}

/**
 * Immutable 30-facelet Skewb state (6 faces in CubeFace URFDLB order, 5 stickers per face):
 * - 0: center diamond
 * - 1: top-left corner triangle
 * - 2: top-right corner triangle
 * - 3: bottom-left corner triangle
 * - 4: bottom-right corner triangle
 *
 * Move permutations are derived mathematically via exact 3D Rodrigues rotation (-120° CW)
 * around the 4 WCA corner normals so solver logic and OpenGL rendering match 100%.
 */
data class SkewbState(val facelets: List<CubeColor>) {
    init {
        require(facelets.size == 30) { "SkewbState requires 30 facelets, got ${facelets.size}" }
    }

    fun get(index: Int): CubeColor = facelets[index]

    fun getFace(face: CubeFace): List<CubeColor> {
        val base = face.ordinal * 5
        return facelets.subList(base, base + 5)
    }

    fun withFacelet(index: Int, color: CubeColor): SkewbState {
        if (index !in facelets.indices) return this
        val copy = facelets.toMutableList()
        copy[index] = color
        return SkewbState(copy)
    }

    fun withFace(face: CubeFace, colors: List<CubeColor>): SkewbState {
        require(colors.size == 5) { "A Skewb face requires 5 stickers" }
        val copy = facelets.toMutableList()
        val base = face.ordinal * 5
        for (i in 0 until 5) copy[base + i] = colors[i]
        return SkewbState(copy)
    }

    fun colorCounts(): Map<CubeColor, Int> {
        val map = CubeColor.entries.associateWith { 0 }.toMutableMap()
        for (c in facelets) map[c] = (map[c] ?: 0) + 1
        return map
    }

    fun isSolved(): Boolean {
        for (face in CubeFace.entries) {
            val base = face.ordinal * 5
            val ref = facelets[base]
            for (i in 1 until 5) {
                if (facelets[base + i] != ref) return false
            }
        }
        return true
    }

    fun applyMove(move: SkewbMove): SkewbState {
        val perm = if (move.clockwise) CW_PERM.getValue(move.axis) else CCW_PERM.getValue(move.axis)
        return SkewbState(List(30) { dst -> facelets[perm[dst]] })
    }

    fun applyMoves(moves: List<SkewbMove>): SkewbState {
        if (moves.isEmpty()) return this
        var cur = facelets.toTypedArray()
        val tmp = Array(30) { CubeColor.U }
        for (move in moves) {
            val perm = if (move.clockwise) CW_PERM.getValue(move.axis) else CCW_PERM.getValue(move.axis)
            for (dst in 0 until 30) tmp[dst] = cur[perm[dst]]
            val swap = cur
            cur = tmp.copyOf()
            // simple safe copy avoids aliasing
            @Suppress("UNUSED_VALUE")
            swap
        }
        return SkewbState(cur.toList())
    }

    companion object {
        val SCAN_ORDER: List<CubeFace> = CubeFace.SCAN_ORDER_CENTERLESS

        val SOLVED: SkewbState = SkewbState(
            List(30) { idx -> CubeFace.entries[idx / 5].defaultCenter }
        )

        fun faceOffset(face: CubeFace): Int = face.ordinal * 5

        /** Maps a cross-net local sticker index (0=center, 1..4=TL,TR,BL,BR) to canonical local index. */
        fun netDisplayToCanonicalLocal(face: CubeFace, displayLocal: Int): Int {
            if (displayLocal == 0) return 0
            val r = (displayLocal - 1) / 2
            val c = (displayLocal - 1) % 2
            return face.netDisplayToCanonicalLocal(r, c, size = 2) + 1
        }

        // Exact 3D centroids of all 30 stickers on [-1, +1]^3 matching CubeRenderer orientation
        private val STICKER_CENTROIDS: Array<FloatArray> = Array(30) { idx ->
            val face = CubeFace.entries[idx / 5]
            val local = idx % 5
            val d = 0.6f
            when (face) {
                CubeFace.U -> when (local) {
                    0 -> floatArrayOf(0f, 1f, 0f)
                    1 -> floatArrayOf(-d, 1f, -d)
                    2 -> floatArrayOf(d, 1f, -d)
                    3 -> floatArrayOf(-d, 1f, d)
                    else -> floatArrayOf(d, 1f, d)
                }
                CubeFace.R -> when (local) {
                    0 -> floatArrayOf(1f, 0f, 0f)
                    1 -> floatArrayOf(1f, d, d)
                    2 -> floatArrayOf(1f, d, -d)
                    3 -> floatArrayOf(1f, -d, d)
                    else -> floatArrayOf(1f, -d, -d)
                }
                CubeFace.F -> when (local) {
                    0 -> floatArrayOf(0f, 0f, 1f)
                    1 -> floatArrayOf(-d, d, 1f)
                    2 -> floatArrayOf(d, d, 1f)
                    3 -> floatArrayOf(-d, -d, 1f)
                    else -> floatArrayOf(d, -d, 1f)
                }
                CubeFace.D -> when (local) {
                    0 -> floatArrayOf(0f, -1f, 0f)
                    1 -> floatArrayOf(-d, -1f, d)
                    2 -> floatArrayOf(d, -1f, d)
                    3 -> floatArrayOf(-d, -1f, -d)
                    else -> floatArrayOf(d, -1f, -d)
                }
                CubeFace.L -> when (local) {
                    0 -> floatArrayOf(-1f, 0f, 0f)
                    1 -> floatArrayOf(-1f, d, -d)
                    2 -> floatArrayOf(-1f, d, d)
                    3 -> floatArrayOf(-1f, -d, -d)
                    else -> floatArrayOf(-1f, -d, d)
                }
                CubeFace.B -> when (local) {
                    0 -> floatArrayOf(0f, 0f, -1f)
                    1 -> floatArrayOf(d, d, -1f)
                    2 -> floatArrayOf(-d, d, -1f)
                    3 -> floatArrayOf(d, -d, -1f)
                    else -> floatArrayOf(-d, -d, -1f)
                }
            }
        }

        private fun rotateRodrigues(v: FloatArray, axis: FloatArray, angleRad: Double): FloatArray {
            val c = cos(angleRad).toFloat()
            val s = sin(angleRad).toFloat()
            val dot = v[0] * axis[0] + v[1] * axis[1] + v[2] * axis[2]
            val cx = axis[1] * v[2] - axis[2] * v[1]
            val cy = axis[2] * v[0] - axis[0] * v[2]
            val cz = axis[0] * v[1] - axis[1] * v[0]
            return floatArrayOf(
                v[0] * c + cx * s + axis[0] * dot * (1f - c),
                v[1] * c + cy * s + axis[1] * dot * (1f - c),
                v[2] * c + cz * s + axis[2] * dot * (1f - c)
            )
        }

        // Pull map: new[dst] = old[perm[dst]]
        private val CW_PERM: Map<SkewbAxis, IntArray> = SkewbAxis.entries.associateWith { axis ->
            val n = axis.normal
            val perm = IntArray(30) { it }
            for (src in 0 until 30) {
                val p = STICKER_CENTROIDS[src]
                val side = p[0] * n[0] + p[1] * n[1] + p[2] * n[2]
                if (side > 0.05f) {
                    // -120° around outward vertex normal = clockwise looking down at the vertex
                    val rot = rotateRodrigues(p, n, -2.0 * Math.PI / 3.0)
                    var bestDst = -1
                    var bestDist = Float.MAX_VALUE
                    for (dst in 0 until 30) {
                        val q = STICKER_CENTROIDS[dst]
                        val dx = rot[0] - q[0]
                        val dy = rot[1] - q[1]
                        val dz = rot[2] - q[2]
                        val dist = dx * dx + dy * dy + dz * dz
                        if (dist < bestDist) {
                            bestDist = dist
                            bestDst = dst
                        }
                    }
                    check(bestDst >= 0 && bestDist < 0.01f) {
                        "Skewb rotation mapping failed for axis $axis sticker $src (bestDist=$bestDist)"
                    }
                    perm[bestDst] = src
                }
            }
            perm
        }

        private val CCW_PERM: Map<SkewbAxis, IntArray> = CW_PERM.mapValues { (_, cw) ->
            IntArray(30) { dst -> cw[cw[dst]] }
        }

        fun randomScramble(
            length: Int = 11,
            random: Random = Random.Default
        ): Pair<SkewbState, List<SkewbMove>> {
            val moves = ArrayList<SkewbMove>(length)
            var lastAxis: SkewbAxis? = null
            repeat(length) {
                val candidates = SkewbMove.entries.filter { it.axis != lastAxis }
                val m = candidates[random.nextInt(candidates.size)]
                moves.add(m)
                lastAxis = m.axis
            }
            return SOLVED.applyMoves(moves) to moves
        }
    }
}
