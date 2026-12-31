package com.kubodrift.app.square1

import com.kubodrift.app.cube.CubeColor
import kotlin.random.Random

/**
 * Metadata for the 16 pieces of a Square-1 (0..7 = 60° corners, 8..15 = 30° edges).
 *
 * Colors are stored in the canonical U-layer mesh frame (smaller angle = meshLeftColor,
 * larger angle = meshRightColor, CCW from +Y). When a piece sits on the D layer, rotating
 * its canonical mesh 180° around its local radial axis puts capColor on -Y and automatically
 * swaps left/right outer colors identically to a physical 180° slice flip.
 */
data class Square1PieceInfo(
    val id: Int,
    val code: String,
    val isCorner: Boolean,
    val capColor: CubeColor,
    val meshLeftColor: CubeColor,
    val meshRightColor: CubeColor? = null
) {
    val width: Int get() = if (isCorner) 2 else 1
}

sealed class Square1Move {
    abstract val notation: String
    abstract fun inverse(): Square1Move

    /**
     * Simultaneous top/bottom layer twist in 30° units (u, d in -5..6).
     * Positive u turns U clockwise looking from +Y; positive d turns D clockwise looking from -Y.
     */
    data class Turn(val u: Int, val d: Int) : Square1Move() {
        override val notation: String get() = "($u, $d)"
        override fun inverse(): Square1Move = Turn(normalizeTurn(-u), normalizeTurn(-d))
    }

    /** 180° right-half slice flip along the (+15° .. +195°) seam. */
    data object Slice : Square1Move() {
        override val notation: String get() = "/"
        override fun inverse(): Square1Move = Slice
    }

    companion object {
        /** Normalizes any 30°-unit turn mod 12 into the canonical range -5..6. */
        fun normalizeTurn(x: Int): Int {
            val m = ((x % 12) + 12) % 12
            return if (m > 6) m - 12 else m
        }

        private val TURN_REGEX = Regex("""\(\s*(-?\d+)\s*,\s*(-?\d+)\s*\)""")

        fun parseSequence(sequence: String): List<Square1Move> {
            val out = ArrayList<Square1Move>()
            var idx = 0
            while (idx < sequence.length) {
                when {
                    sequence[idx].isWhitespace() -> idx++
                    sequence[idx] == '/' -> {
                        out.add(Slice)
                        idx++
                    }
                    sequence[idx] == '(' -> {
                        val match = TURN_REGEX.find(sequence, idx) ?: break
                        if (match.range.first != idx) {
                            idx++
                            continue
                        }
                        val u = normalizeTurn(match.groupValues[1].toInt())
                        val d = normalizeTurn(match.groupValues[2].toInt())
                        if (u != 0 || d != 0) out.add(Turn(u, d))
                        idx = match.range.last + 1
                    }
                    else -> idx++
                }
            }
            return out
        }
    }
}

/**
 * Exact 24-slot Square-1 state representation.
 *
 * Slots 0..11 run CCW looking from +Y starting at the +15° front-right slice seam:
 * - Right (sliceable) half: slots 0..5 ([+15°, +195°])
 * - Left (fixed) half:      slots 6..11 ([+195°, +375°])
 *
 * Each corner (0..7) occupies 2 consecutive slots; each edge (8..15) occupies 1 slot.
 */
class Square1State(
    val u: IntArray,
    val d: IntArray,
    val equatorFlipped: Boolean = false
) {
    init {
        require(u.size == 12 && d.size == 12) { "Square1State requires 12 U slots and 12 D slots" }
    }

    /** True iff neither the +15° nor the +195° slice seam bisects a 60° corner on U or D. */
    fun canSlice(): Boolean =
        u[0] != u[11] && u[5] != u[6] && d[0] != d[11] && d[5] != d[6]

    fun applyTurn(du: Int, dd: Int): Square1State {
        val nu = Square1Move.normalizeTurn(du)
        val nd = Square1Move.normalizeTurn(dd)
        if (nu == 0 && nd == 0) return this
        val newU = IntArray(12) { i -> u[(i + nu + 120) % 12] }
        val newD = IntArray(12) { i -> d[(i - nd + 120) % 12] }
        return Square1State(newU, newD, equatorFlipped)
    }

    fun applySlice(): Square1State {
        check(canSlice()) { "Illegal Square-1 slice: seam cuts through a corner" }
        val newU = u.copyOf()
        val newD = d.copyOf()
        for (k in 0..5) {
            newU[k] = d[5 - k]
            newD[k] = u[5 - k]
        }
        return Square1State(newU, newD, !equatorFlipped)
    }

    fun applyMove(move: Square1Move): Square1State = when (move) {
        is Square1Move.Turn -> applyTurn(move.u, move.d)
        Square1Move.Slice -> applySlice()
    }

    fun applyMoves(moves: List<Square1Move>): Square1State {
        var cur = this
        for (m in moves) cur = cur.applyMove(m)
        return cur
    }

    /** True iff both U and D alternate 30° edges and 60° corners (4 of each per layer). */
    fun isCubeshape(): Boolean = isLayerSquare(u) && isLayerSquare(d)

    /** True iff in canonical cubeshape with edges at slots 0, 3, 6, 9 and corners starting at 1, 4, 7, 10. */
    fun isCanonicalCubeshape(): Boolean {
        if (u[0] < 8 || u[3] < 8 || u[6] < 8 || u[9] < 8) return false
        if (d[0] < 8 || d[3] < 8 || d[6] < 8 || d[9] < 8) return false
        return isCubeshape()
    }

    fun isSolved(): Boolean =
        !equatorFlipped && u.contentEquals(SOLVED.u) && d.contentEquals(SOLVED.d)

    /** Returns 12-bit piece-start masks (bit i = 1 iff slot i starts a new piece). */
    fun shapeMasks(): Pair<Int, Int> = maskOf(u) to maskOf(d)

    /** Returns list of (pieceId, startSlot) for distinct pieces on the given layer. */
    fun layerPieces(isTop: Boolean): List<Pair<Int, Int>> {
        val arr = if (isTop) u else d
        val out = ArrayList<Pair<Int, Int>>(10)
        for (i in 0 until 12) {
            if (arr[i] != arr[(i + 11) % 12]) {
                out.add(arr[i] to i)
            }
        }
        return out
    }

    fun formatWca(moves: List<Square1Move>): String =
        moves.joinToString(" ") { it.notation }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Square1State) return false
        return equatorFlipped == other.equatorFlipped &&
            u.contentEquals(other.u) &&
            d.contentEquals(other.d)
    }

    override fun hashCode(): Int {
        var result = u.contentHashCode()
        result = 31 * result + d.contentHashCode()
        result = 31 * result + equatorFlipped.hashCode()
        return result
    }

    override fun toString(): String =
        "Square1State(U=${u.contentToString()}, D=${d.contentToString()}, flip=$equatorFlipped)"

    companion object {
        /**
         * All 16 pieces matching standard WCA orientation: White (U), Yellow (D), Green (F),
         * Red (R), Blue (B), Orange (L).
         */
        val PIECES: Array<Square1PieceInfo> = arrayOf(
            // U corners (0..3) - meshLeft = smaller angle on U, meshRight = larger angle on U
            Square1PieceInfo(0, "UFR", true, CubeColor.U, CubeColor.F, CubeColor.R),
            Square1PieceInfo(1, "UBR", true, CubeColor.U, CubeColor.R, CubeColor.B),
            Square1PieceInfo(2, "UBL", true, CubeColor.U, CubeColor.B, CubeColor.L),
            Square1PieceInfo(3, "UFL", true, CubeColor.U, CubeColor.L, CubeColor.F),
            // D corners (4..7) - stored in U-mesh frame so Z-180° flip matches D CCW order
            Square1PieceInfo(4, "DFR", true, CubeColor.D, CubeColor.R, CubeColor.F),
            Square1PieceInfo(5, "DBR", true, CubeColor.D, CubeColor.B, CubeColor.R),
            Square1PieceInfo(6, "DBL", true, CubeColor.D, CubeColor.L, CubeColor.B),
            Square1PieceInfo(7, "DFL", true, CubeColor.D, CubeColor.F, CubeColor.L),
            // U edges (8..11)
            Square1PieceInfo(8, "UF", false, CubeColor.U, CubeColor.F),
            Square1PieceInfo(9, "UR", false, CubeColor.U, CubeColor.R),
            Square1PieceInfo(10, "UB", false, CubeColor.U, CubeColor.B),
            Square1PieceInfo(11, "UL", false, CubeColor.U, CubeColor.L),
            // D edges (12..15)
            Square1PieceInfo(12, "DF", false, CubeColor.D, CubeColor.F),
            Square1PieceInfo(13, "DR", false, CubeColor.D, CubeColor.R),
            Square1PieceInfo(14, "DB", false, CubeColor.D, CubeColor.B),
            Square1PieceInfo(15, "DL", false, CubeColor.D, CubeColor.L)
        )

        /**
         * Solved state with seam at +15° (right of UF) / +195° (left of UB).
         * Slots 0..11 run CCW from +Y starting at +15°.
         */
        val SOLVED: Square1State = Square1State(
            u = intArrayOf(0, 0, 9, 1, 1, 10, 2, 2, 11, 3, 3, 8),
            d = intArrayOf(4, 4, 13, 5, 5, 14, 6, 6, 15, 7, 7, 12),
            equatorFlipped = false
        )

        /** Canonical cubeshape solved state (edges at 0, 3, 6, 9; corners at 1-2, 4-5, 7-8, 10-11). */
        val CANONICAL_SOLVED: Square1State = SOLVED.applyTurn(-1, 1)

        fun maskOf(layer: IntArray): Int {
            var mask = 0
            for (i in 0 until 12) {
                if (layer[i] != layer[(i + 11) % 12]) mask = mask or (1 shl i)
            }
            return mask
        }

        private fun isLayerSquare(layer: IntArray): Boolean {
            var starts = 0
            var corners = 0
            for (i in 0 until 12) {
                if (layer[i] != layer[(i + 11) % 12]) {
                    starts++
                    val next = layer[(i + 1) % 12]
                    if (layer[i] == layer[(i + 2) % 12]) return false
                    if (next == layer[i]) {
                        corners++
                        // Must be preceded and followed by an edge (width 1)
                        val afterStart = (i + 2) % 12
                        val afterNext = (i + 3) % 12
                        if (layer[afterStart] == layer[afterNext]) return false
                    }
                }
            }
            return starts == 8 && corners == 4
        }

        /** Returns (pieceId, startSlot) pairs starting at [offset] mod 12 for any partial or full list. */
        fun computeLayerPairs(pieces: List<Int>, offset: Int = 0): List<Pair<Int, Int>> {
            val base = ((offset % 12) + 12) % 12
            var cursor = 0
            val out = ArrayList<Pair<Int, Int>>(pieces.size)
            for (pid in pieces) {
                if (pid !in 0..15) continue
                out.add(pid to ((base + cursor) % 12))
                cursor += PIECES[pid].width
            }
            return out
        }

        /** Builds a Square1State from ordered piece lists starting at topOffset / bottomOffset mod 12. */
        fun fromPieceLists(
            topPieces: List<Int>,
            bottomPieces: List<Int>,
            equatorFlipped: Boolean = false,
            topOffset: Int = 0,
            bottomOffset: Int = 0
        ): Square1State? {
            val uArr = expandLayer(topPieces, topOffset) ?: return null
            val dArr = expandLayer(bottomPieces, bottomOffset) ?: return null
            val st = Square1State(uArr, dArr, equatorFlipped)
            return if (st.validatePieces() == null) st else null
        }

        private fun expandLayer(pieces: List<Int>, offset: Int = 0): IntArray? {
            val out = IntArray(12)
            val offsetNorm = ((offset % 12) + 12) % 12
            var idx = 0
            for (pid in pieces) {
                if (pid !in 0..15) return null
                val w = PIECES[pid].width
                if (idx + w > 12) return null
                repeat(w) { out[(idx + offsetNorm) % 12] = pid; idx++ }
            }
            return if (idx == 12) out else null
        }

        fun randomScramble(
            slices: Int = 14,
            random: Random = Random.Default
        ): Pair<Square1State, List<Square1Move>> =
            randomScrambleFrom(SOLVED, slices, random)

        fun randomScrambleFrom(
            start: Square1State,
            slices: Int = 14,
            random: Random = Random.Default
        ): Pair<Square1State, List<Square1Move>> {
            var cur = start
            val moves = ArrayList<Square1Move>(slices * 2 + 1)
            repeat(slices) { step ->
                val sliceableTurns = ArrayList<Pair<Int, Int>>(32)
                for (u in -5..6) {
                    for (d in -5..6) {
                        if (step > 0 && u == 0 && d == 0) continue
                        val t = cur.applyTurn(u, d)
                        if (t.canSlice()) sliceableTurns.add(u to d)
                    }
                }
                val (u, d) = sliceableTurns[random.nextInt(sliceableTurns.size)]
                if (u != 0 || d != 0) {
                    val mv = Square1Move.Turn(u, d)
                    moves.add(mv)
                    cur = cur.applyMove(mv)
                }
                moves.add(Square1Move.Slice)
                cur = cur.applySlice()
            }
            // Optional finishing turn
            val fu = Square1Move.normalizeTurn(random.nextInt(-5, 7))
            val fd = Square1Move.normalizeTurn(random.nextInt(-5, 7))
            if (fu != 0 || fd != 0) {
                val mv = Square1Move.Turn(fu, fd)
                moves.add(mv)
                cur = cur.applyMove(mv)
            }
            return cur to moves
        }
    }

    /** Returns null if all 16 pieces 0..15 are validly placed, or a concise error message. */
    fun validatePieces(): String? {
        val counts = IntArray(16)
        for (x in u) {
            if (x !in 0..15) return "存在未知块编号 ($x)"
            counts[x]++
        }
        for (x in d) {
            if (x !in 0..15) return "存在未知块编号 ($x)"
            counts[x]++
        }
        for (pid in 0..15) {
            val expected = PIECES[pid].width
            if (counts[pid] != expected) {
                return "块 ${PIECES[pid].code} 数量异常（需 $expected 格，当前 ${counts[pid]} 格）"
            }
        }
        // Check every piece is contiguous (allowing wrap across 11->0)
        for (arr in arrayOf(u, d)) {
            val seen = BooleanArray(16)
            var i = 0
            while (i < 12) {
                if (arr[i] == arr[(i + 11) % 12]) {
                    i++
                    continue
                }
                val pid = arr[i]
                if (seen[pid]) return "块 ${PIECES[pid].code} 被拆分为不相邻片段"
                seen[pid] = true
                val w = PIECES[pid].width
                for (k in 0 until w) {
                    if (arr[(i + k) % 12] != pid) return "块 ${PIECES[pid].code} 位置不连续"
                }
                i += w
            }
        }
        return null
    }
}
