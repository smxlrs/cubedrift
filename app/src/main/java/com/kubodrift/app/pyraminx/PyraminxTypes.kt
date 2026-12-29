package com.kubodrift.app.pyraminx

import androidx.compose.ui.graphics.Color
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.scanner.LabColor
import kotlin.random.Random

/**
 * Standard Pyraminx 4-color scheme:
 * Green (Front), Red (Right), Blue (Left), Yellow (Bottom).
 */
enum class PyraminxColor(
    val code: Char,
    val composeColor: Color,
    val glRgb: FloatArray,
    val referenceLab: LabColor,
    val useDarkContent: Boolean
) {
    GREEN(
        code = 'G',
        composeColor = Color(0xFF16A34A),
        glRgb = floatArrayOf(0.09f, 0.64f, 0.29f),
        referenceLab = CubeColor.F.referenceLab,
        useDarkContent = false
    ),
    RED(
        code = 'R',
        composeColor = Color(0xFFDC2626),
        glRgb = floatArrayOf(0.86f, 0.15f, 0.15f),
        referenceLab = CubeColor.R.referenceLab,
        useDarkContent = false
    ),
    BLUE(
        code = 'B',
        composeColor = Color(0xFF2563EB),
        glRgb = floatArrayOf(0.15f, 0.39f, 0.92f),
        referenceLab = CubeColor.B.referenceLab,
        useDarkContent = false
    ),
    YELLOW(
        code = 'Y',
        composeColor = Color(0xFFEAB308),
        glRgb = floatArrayOf(0.92f, 0.70f, 0.03f),
        referenceLab = CubeColor.D.referenceLab,
        useDarkContent = true
    )
}

/**
 * The 4 triangular faces of a Pyraminx, each with 9 stickers:
 * Row 0:        [0]
 * Row 1:     [1][2][3]
 * Row 2:  [4][5][6][7][8]
 * (0,4,8 = tips; 2,5,7 = axial centers; 1,3,6 = edges)
 */
enum class PyraminxFace(
    val offset: Int,
    val shortCode: String,
    val defaultColor: PyraminxColor
) {
    F(0, "F", PyraminxColor.GREEN),
    R(9, "R", PyraminxColor.RED),
    L(18, "L", PyraminxColor.BLUE),
    D(27, "D", PyraminxColor.YELLOW);

    companion object {
        val SCAN_ORDER: List<PyraminxFace> = listOf(F, R, L, D)
    }
}

enum class PyraminxAxis {
    U, L, R, B
}

/**
 * All 16 standard Pyraminx moves (8 body + 8 tip-only, 120° CW/CCW looking down each vertex).
 */
enum class PyraminxMove(
    val notation: String,
    val axis: PyraminxAxis,
    val clockwise: Boolean,
    val tipOnly: Boolean
) {
    U("U", PyraminxAxis.U, true, false),
    U_PRIME("U'", PyraminxAxis.U, false, false),
    L("L", PyraminxAxis.L, true, false),
    L_PRIME("L'", PyraminxAxis.L, false, false),
    R("R", PyraminxAxis.R, true, false),
    R_PRIME("R'", PyraminxAxis.R, false, false),
    B("B", PyraminxAxis.B, true, false),
    B_PRIME("B'", PyraminxAxis.B, false, false),

    u("u", PyraminxAxis.U, true, true),
    u_PRIME("u'", PyraminxAxis.U, false, true),
    l("l", PyraminxAxis.L, true, true),
    l_PRIME("l'", PyraminxAxis.L, false, true),
    r("r", PyraminxAxis.R, true, true),
    r_PRIME("r'", PyraminxAxis.R, false, true),
    b("b", PyraminxAxis.B, true, true),
    b_PRIME("b'", PyraminxAxis.B, false, true);

    fun inverse(): PyraminxMove = entries.first {
        it.axis == axis && it.tipOnly == tipOnly && it.clockwise != clockwise
    }

    companion object {
        val BODY_MOVES: List<PyraminxMove> = entries.filter { !it.tipOnly }
        val TIP_MOVES: List<PyraminxMove> = entries.filter { it.tipOnly }
        private val BY_NOTATION = entries.associateBy { it.notation }

        fun parseSequence(sequence: String): List<PyraminxMove> =
            sequence.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .mapNotNull { BY_NOTATION[it] }

        fun tipMove(axis: PyraminxAxis, clockwise: Boolean): PyraminxMove =
            TIP_MOVES.first { it.axis == axis && it.clockwise == clockwise }
    }
}

/**
 * Immutable 36-facelet Pyraminx state (F, R, L, D; 9 stickers per face).
 */
data class PyraminxState(val facelets: List<PyraminxColor>) {
    init {
        require(facelets.size == 36) { "PyraminxState requires 36 facelets, got ${facelets.size}" }
    }

    fun get(index: Int): PyraminxColor = facelets[index]

    fun getFace(face: PyraminxFace): List<PyraminxColor> =
        facelets.subList(face.offset, face.offset + 9)

    fun withFacelet(index: Int, color: PyraminxColor): PyraminxState {
        if (index !in facelets.indices) return this
        val copy = facelets.toMutableList()
        copy[index] = color
        return PyraminxState(copy)
    }

    fun withFace(face: PyraminxFace, colors: List<PyraminxColor>): PyraminxState {
        require(colors.size == 9) { "A Pyraminx face requires 9 stickers" }
        val copy = facelets.toMutableList()
        for (i in 0 until 9) copy[face.offset + i] = colors[i]
        return PyraminxState(copy)
    }

    fun colorCounts(): Map<PyraminxColor, Int> {
        val map = PyraminxColor.entries.associateWith { 0 }.toMutableMap()
        for (c in facelets) map[c] = (map[c] ?: 0) + 1
        return map
    }

    fun isSolved(): Boolean {
        for (face in PyraminxFace.entries) {
            val base = face.offset
            val ref = facelets[base]
            for (i in 1 until 9) {
                if (facelets[base + i] != ref) return false
            }
        }
        return true
    }

    fun applyMove(move: PyraminxMove): PyraminxState {
        val arr = facelets.toTypedArray()
        val reps = if (move.clockwise) 1 else 2
        repeat(reps) {
            applyCw(arr, move.axis, move.tipOnly)
        }
        return PyraminxState(arr.toList())
    }

    fun applyMoves(moves: List<PyraminxMove>): PyraminxState {
        if (moves.isEmpty()) return this
        val arr = facelets.toTypedArray()
        for (move in moves) {
            val reps = if (move.clockwise) 1 else 2
            repeat(reps) {
                applyCw(arr, move.axis, move.tipOnly)
            }
        }
        return PyraminxState(arr.toList())
    }

    companion object {
        private const val F = 0
        private const val R = 9
        private const val L = 18
        private const val D = 27

        val SOLVED: PyraminxState = PyraminxState(
            List(36) { idx -> PyraminxFace.entries[idx / 9].defaultColor }
        )

        private fun cycle3(a: Array<PyraminxColor>, i1: Int, i2: Int, i3: Int) {
            val tmp = a[i3]
            a[i3] = a[i2]
            a[i2] = a[i1]
            a[i1] = tmp
        }

        private fun applyCw(a: Array<PyraminxColor>, axis: PyraminxAxis, tipOnly: Boolean) {
            when (axis) {
                PyraminxAxis.U -> {
                    cycle3(a, F + 0, L + 0, R + 0)
                    if (!tipOnly) {
                        cycle3(a, F + 2, L + 2, R + 2)
                        cycle3(a, F + 1, L + 1, R + 1)
                        cycle3(a, L + 3, R + 3, F + 3)
                    }
                }
                PyraminxAxis.L -> {
                    cycle3(a, F + 4, D + 8, L + 8)
                    if (!tipOnly) {
                        cycle3(a, F + 5, D + 7, L + 7)
                        cycle3(a, F + 1, D + 6, L + 6)
                        cycle3(a, L + 3, F + 6, D + 3)
                    }
                }
                PyraminxAxis.R -> {
                    cycle3(a, F + 8, R + 4, D + 4)
                    if (!tipOnly) {
                        cycle3(a, F + 7, R + 5, D + 5)
                        cycle3(a, F + 3, R + 6, D + 6)
                        cycle3(a, R + 1, D + 1, F + 6)
                    }
                }
                PyraminxAxis.B -> {
                    cycle3(a, R + 8, L + 4, D + 0)
                    if (!tipOnly) {
                        cycle3(a, R + 7, L + 5, D + 2)
                        cycle3(a, R + 3, L + 6, D + 1)
                        cycle3(a, L + 1, D + 3, R + 6)
                    }
                }
            }
        }

        fun randomScramble(
            bodyLength: Int = 11,
            random: Random = Random.Default
        ): Pair<PyraminxState, List<PyraminxMove>> {
            val moves = ArrayList<PyraminxMove>(bodyLength + 4)
            var lastAxis: PyraminxAxis? = null
            repeat(bodyLength) {
                val candidates = PyraminxMove.BODY_MOVES.filter { it.axis != lastAxis }
                val m = candidates[random.nextInt(candidates.size)]
                moves.add(m)
                lastAxis = m.axis
            }
            for (axis in PyraminxAxis.entries) {
                when (random.nextInt(3)) {
                    1 -> moves.add(PyraminxMove.tipMove(axis, true))
                    2 -> moves.add(PyraminxMove.tipMove(axis, false))
                }
            }
            return SOLVED.applyMoves(moves) to moves
        }
    }
}
