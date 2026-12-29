package com.kubodrift.app.cube

/**
 * Original pure-Kotlin reduction solver for the 5x5x5 Professor's Cube:
 * 1. Exact 5-stage weighted BFS for the 24 T-centers (U, D, F, B, R/L).
 * 2. Exact 5-stage weighted BFS for the 24 X-centers using T-center-preserving macros.
 * 3. Deterministic tredge pairing (outer BFS setup + slice-flip-unslice macros + parity fix).
 * 4. Virtual 3x3 solve via StandardCubeSolver.
 */
object ProfessorCubeSolver {

    private const val SIZE = 5

    // 24 T-centers: 4 slots per face in order U, R, F, D, L, B
    private val T_LOCAL = arrayOf(1 to 2, 2 to 3, 3 to 2, 2 to 1)
    private val T_COORDS = Array(24) { idx ->
        val face = CubeFace.entries[idx / 4]
        val (r, c) = T_LOCAL[idx % 4]
        Triple(face, r, c)
    }

    // 24 X-centers: 4 slots per face in order U, R, F, D, L, B
    private val X_LOCAL = arrayOf(1 to 1, 1 to 3, 3 to 3, 3 to 1)
    private val X_COORDS = Array(24) { idx ->
        val face = CubeFace.entries[idx / 4]
        val (r, c) = X_LOCAL[idx % 4]
        Triple(face, r, c)
    }

    private data class StickerCoord(val face: CubeFace, val r: Int, val c: Int)
    private data class WingSlot(val s0: StickerCoord, val s1: StickerCoord)
    private data class TredgeSlot(
        val name: String,
        val w0: WingSlot,
        val mid: WingSlot,
        val w1: WingSlot,
        val f0: CubeFace,
        val f1: CubeFace
    )

    // 12 tredges; w0, mid, w1 are aligned so paired iff (w0.s0==mid.s0==w1.s0) && (w0.s1==mid.s1==w1.s1)
    private val TREDGES = arrayOf(
        // 0..3: U-layer tredges
        TredgeSlot(
            "UF",
            WingSlot(StickerCoord(CubeFace.U, 4, 1), StickerCoord(CubeFace.F, 0, 1)),
            WingSlot(StickerCoord(CubeFace.U, 4, 2), StickerCoord(CubeFace.F, 0, 2)),
            WingSlot(StickerCoord(CubeFace.U, 4, 3), StickerCoord(CubeFace.F, 0, 3)),
            CubeFace.U, CubeFace.F
        ),
        TredgeSlot(
            "UR",
            WingSlot(StickerCoord(CubeFace.U, 1, 4), StickerCoord(CubeFace.R, 0, 3)),
            WingSlot(StickerCoord(CubeFace.U, 2, 4), StickerCoord(CubeFace.R, 0, 2)),
            WingSlot(StickerCoord(CubeFace.U, 3, 4), StickerCoord(CubeFace.R, 0, 1)),
            CubeFace.U, CubeFace.R
        ),
        TredgeSlot(
            "UB",
            WingSlot(StickerCoord(CubeFace.U, 0, 3), StickerCoord(CubeFace.B, 0, 1)),
            WingSlot(StickerCoord(CubeFace.U, 0, 2), StickerCoord(CubeFace.B, 0, 2)),
            WingSlot(StickerCoord(CubeFace.U, 0, 1), StickerCoord(CubeFace.B, 0, 3)),
            CubeFace.U, CubeFace.B
        ),
        TredgeSlot(
            "UL",
            WingSlot(StickerCoord(CubeFace.U, 3, 0), StickerCoord(CubeFace.L, 0, 3)),
            WingSlot(StickerCoord(CubeFace.U, 2, 0), StickerCoord(CubeFace.L, 0, 2)),
            WingSlot(StickerCoord(CubeFace.U, 1, 0), StickerCoord(CubeFace.L, 0, 1)),
            CubeFace.U, CubeFace.L
        ),
        // 4..7: D-layer tredges
        TredgeSlot(
            "DF",
            WingSlot(StickerCoord(CubeFace.D, 0, 1), StickerCoord(CubeFace.F, 4, 1)),
            WingSlot(StickerCoord(CubeFace.D, 0, 2), StickerCoord(CubeFace.F, 4, 2)),
            WingSlot(StickerCoord(CubeFace.D, 0, 3), StickerCoord(CubeFace.F, 4, 3)),
            CubeFace.D, CubeFace.F
        ),
        TredgeSlot(
            "DR",
            WingSlot(StickerCoord(CubeFace.D, 3, 4), StickerCoord(CubeFace.R, 4, 3)),
            WingSlot(StickerCoord(CubeFace.D, 2, 4), StickerCoord(CubeFace.R, 4, 2)),
            WingSlot(StickerCoord(CubeFace.D, 1, 4), StickerCoord(CubeFace.R, 4, 1)),
            CubeFace.D, CubeFace.R
        ),
        TredgeSlot(
            "DB",
            WingSlot(StickerCoord(CubeFace.D, 4, 3), StickerCoord(CubeFace.B, 4, 1)),
            WingSlot(StickerCoord(CubeFace.D, 4, 2), StickerCoord(CubeFace.B, 4, 2)),
            WingSlot(StickerCoord(CubeFace.D, 4, 1), StickerCoord(CubeFace.B, 4, 3)),
            CubeFace.D, CubeFace.B
        ),
        TredgeSlot(
            "DL",
            WingSlot(StickerCoord(CubeFace.D, 1, 0), StickerCoord(CubeFace.L, 4, 3)),
            WingSlot(StickerCoord(CubeFace.D, 2, 0), StickerCoord(CubeFace.L, 4, 2)),
            WingSlot(StickerCoord(CubeFace.D, 3, 0), StickerCoord(CubeFace.L, 4, 1)),
            CubeFace.D, CubeFace.L
        ),
        // 8..11: E-slice tredges (w0 = row 1, mid = row 2, w1 = row 3)
        TredgeSlot(
            "FL",
            WingSlot(StickerCoord(CubeFace.F, 1, 0), StickerCoord(CubeFace.L, 1, 4)),
            WingSlot(StickerCoord(CubeFace.F, 2, 0), StickerCoord(CubeFace.L, 2, 4)),
            WingSlot(StickerCoord(CubeFace.F, 3, 0), StickerCoord(CubeFace.L, 3, 4)),
            CubeFace.F, CubeFace.L
        ),
        TredgeSlot(
            "FR",
            WingSlot(StickerCoord(CubeFace.F, 1, 4), StickerCoord(CubeFace.R, 1, 0)),
            WingSlot(StickerCoord(CubeFace.F, 2, 4), StickerCoord(CubeFace.R, 2, 0)),
            WingSlot(StickerCoord(CubeFace.F, 3, 4), StickerCoord(CubeFace.R, 3, 0)),
            CubeFace.F, CubeFace.R
        ),
        TredgeSlot(
            "BR",
            WingSlot(StickerCoord(CubeFace.B, 1, 0), StickerCoord(CubeFace.R, 1, 4)),
            WingSlot(StickerCoord(CubeFace.B, 2, 0), StickerCoord(CubeFace.R, 2, 4)),
            WingSlot(StickerCoord(CubeFace.B, 3, 0), StickerCoord(CubeFace.R, 3, 4)),
            CubeFace.B, CubeFace.R
        ),
        TredgeSlot(
            "BL",
            WingSlot(StickerCoord(CubeFace.B, 1, 4), StickerCoord(CubeFace.L, 1, 0)),
            WingSlot(StickerCoord(CubeFace.B, 2, 4), StickerCoord(CubeFace.L, 2, 0)),
            WingSlot(StickerCoord(CubeFace.B, 3, 4), StickerCoord(CubeFace.L, 3, 0)),
            CubeFace.B, CubeFace.L
        )
    )

    private const val TREDGE_UF = 0
    private const val TREDGE_FL = 8
    private const val TREDGE_FR = 9

    private val FLIP_FR = CubeMove.parseSequence("R U R' F R' F' R")
    private val FLIP_FL = CubeMove.parseSequence("L' U' L F' L F L'")
    private val MACRO_D = listOf(CubeMove.D_INNER) + FLIP_FR + listOf(CubeMove.D_INNER_PRIME)
    private val MACRO_D_INV = listOf(CubeMove.D_INNER_PRIME) + FLIP_FR + listOf(CubeMove.D_INNER)
    private val MACRO_U = listOf(CubeMove.U_INNER_PRIME) + FLIP_FR + listOf(CubeMove.U_INNER)
    private val MACRO_U_INV = listOf(CubeMove.U_INNER) + FLIP_FR + listOf(CubeMove.U_INNER_PRIME)
    private val ALL_FLIP_INSERT_MACROS = listOf(MACRO_D, MACRO_D_INV, MACRO_U, MACRO_U_INV)
    private val EDGE_PARITY_UF = CubeMove.parseSequence("Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2")
    private val PARITY_FR = listOf(CubeMove.R, CubeMove.U) + EDGE_PARITY_UF + listOf(CubeMove.U_PRIME, CubeMove.R_PRIME)

    // Full 32-macro center-preserving 5-QTM slice-replace-unslice pool for fast tredge pairing
    private val FAST_SLICE_MACROS: List<List<CubeMove>> = buildList(32) {
        val uSwaps = listOf(
            "R U' R'", "R U R'",
            "L' U L", "L' U' L",
            "F' U F", "F' U' F",
            "B U' B'", "B U B'"
        )
        for (s in listOf(CubeMove.U_INNER, CubeMove.U_INNER_PRIME)) {
            val sInv = s.inverse()
            for (swap in uSwaps) {
                add(listOf(s) + CubeMove.parseSequence(swap) + listOf(sInv))
            }
        }
        val dSwaps = listOf(
            "R' D R", "R' D' R",
            "L D' L'", "L D L'",
            "F D' F'", "F D F'",
            "B' D B", "B' D' B"
        )
        for (s in listOf(CubeMove.D_INNER, CubeMove.D_INNER_PRIME)) {
            val sInv = s.inverse()
            for (swap in dSwaps) {
                add(listOf(s) + CubeMove.parseSequence(swap) + listOf(sInv))
            }
        }
    }

    private val OUTER_QUARTER = CubeMove.OUTER_QUARTER_MOVES
    private val OUTER_MOVES = CubeMove.OUTER_MOVES
    private val INNER_MOVES = CubeMove.INNER_MOVES

    private data class WingKey(val minColor: CubeColor, val maxColor: CubeColor, val chirality: Int)

    private fun faceNormal(face: CubeFace): Triple<Int, Int, Int> = when (face) {
        CubeFace.U -> Triple(0, 1, 0)
        CubeFace.D -> Triple(0, -1, 0)
        CubeFace.R -> Triple(1, 0, 0)
        CubeFace.L -> Triple(-1, 0, 0)
        CubeFace.F -> Triple(0, 0, 1)
        CubeFace.B -> Triple(0, 0, -1)
    }

    private fun stickerPos2(s: StickerCoord): Triple<Int, Int, Int> {
        val u = 2 * s.c - 4
        val v = 4 - 2 * s.r
        return when (s.face) {
            CubeFace.F -> Triple(u, v, 5)
            CubeFace.B -> Triple(-u, v, -5)
            CubeFace.R -> Triple(5, v, -u)
            CubeFace.L -> Triple(-5, v, u)
            CubeFace.U -> Triple(u, 5, -v)
            CubeFace.D -> Triple(u, -5, v)
        }
    }

    private fun wingKey(state: CubeState, ws: WingSlot): WingKey? {
        val c0 = state.get(ws.s0.face, ws.s0.r, ws.s0.c)
        val c1 = state.get(ws.s1.face, ws.s1.r, ws.s1.c)
        if (c0 == c1) return null
        val (aColor, aCoord, bColor, bCoord) = if (c0.ordinal < c1.ordinal) {
            arrayOf(c0, ws.s0, c1, ws.s1)
        } else {
            arrayOf(c1, ws.s1, c0, ws.s0)
        }
        val nA = faceNormal((aCoord as StickerCoord).face)
        val nB = faceNormal((bCoord as StickerCoord).face)
        val cx = nA.second * nB.third - nA.third * nB.second
        val cy = nA.third * nB.first - nA.first * nB.third
        val cz = nA.first * nB.second - nA.second * nB.first
        val p = stickerPos2(aCoord)
        val dot = cx * p.first + cy * p.second + cz * p.third
        val sign = when {
            dot > 0 -> 1
            dot < 0 -> -1
            else -> return null
        }
        return WingKey(aColor as CubeColor, bColor as CubeColor, sign)
    }

    private val SOLVED_WING_INDEX: Map<WingKey, Int> by lazy {
        val solved = CubeState.solved(SIZE)
        val map = LinkedHashMap<WingKey, Int>(32)
        var idx = 0
        for (t in TREDGES) {
            map[wingKey(solved, t.w0)!!] = idx++
            map[wingKey(solved, t.w1)!!] = idx++
        }
        check(map.size == 24) { "Expected 24 distinct chiral 5x5 wing keys, got ${map.size}" }
        map
    }

    private val SOLVED_WING_KEYS: Set<WingKey> get() = SOLVED_WING_INDEX.keys

    /** Returns 0 if the 24 chiral wings form an even permutation (0 OLL parity), 1 if odd (+19 QTM OLL parity). */
    private fun wingPermParity24(state: CubeState): Int {
        val p = IntArray(24)
        var k = 0
        for (t in TREDGES) {
            val idx0 = SOLVED_WING_INDEX[wingKey(state, t.w0)] ?: return 0
            val idx1 = SOLVED_WING_INDEX[wingKey(state, t.w1)] ?: return 0
            p[k++] = idx0
            p[k++] = idx1
        }
        var inv = 0
        for (i in 0 until 24) {
            val pi = p[i]
            for (j in i + 1 until 24) if (pi > p[j]) inv++
        }
        return inv and 1
    }

    private class CenterStageTable(
        val coords: Array<Triple<CubeFace, Int, Int>>,
        val slots: IntArray,
        val targetMask: Int,
        val macros: Array<List<CubeMove>>,
        val macroMap: Array<IntArray>,
        val comboIndex: Map<Int, Int>,
        val parentState: IntArray,
        val parentMacro: IntArray
    )

    private class JointL2CTable(
        val slots: IntArray, // 8 slots: L (16..19) + B (20..23)
        val targetMask: Int, // 0xF0 (B's 4 slots)
        val macros: Array<List<CubeMove>>,
        val comboIndex: IntArray, // mask (0..255) -> 0..69 or -1
        val dist: IntArray,       // size 4900 (tIdx * 70 + xIdx)
        val parentMacro: IntArray // size 4900
    )

    private lateinit var tableTU: CenterStageTable
    private lateinit var tableTD: CenterStageTable
    private lateinit var tableTF: CenterStageTable
    private lateinit var tableTB: CenterStageTable
    private lateinit var tableTR: CenterStageTable

    private lateinit var tableXU: CenterStageTable
    private lateinit var tableXD: CenterStageTable
    private lateinit var tableXF: CenterStageTable
    private lateinit var tableXB: CenterStageTable
    private lateinit var tableXR: CenterStageTable

    // Fallback tables for solving R (with U, D, F locked) + exact optimal 4,900-state joint L2C(B, L)
    private lateinit var tableTR_UDF: CenterStageTable
    private lateinit var tableXR_UDF: CenterStageTable
    private lateinit var tableL2C_BL: JointL2CTable

    // Outer quarter-turn permutation of the 12 tredges (id = tredge*2 + orientationBit)
    private lateinit var tredgeAction: Array<IntArray>

    // Exact 2-tredge solver macros (preserving all 48 centers and other 10 tredges)
    private val TWO_TREDGE_MACROS = listOf(
        FLIP_FR to false,
        FLIP_FL to false,
        MACRO_D to false,
        MACRO_D_INV to false,
        MACRO_U to false,
        MACRO_U_INV to false,
        PARITY_FR to true
    )

    @Volatile
    private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return

            // 1. Build outer quarter-turn tredge action table
            val stickerToTredge = HashMap<StickerCoord, Int>(24)
            for (ti in TREDGES.indices) {
                val t = TREDGES[ti]
                stickerToTredge[t.mid.s0] = ti * 2
                stickerToTredge[t.mid.s1] = ti * 2 + 1
            }
            val solved = CubeState.solved(SIZE)
            tredgeAction = Array(OUTER_QUARTER.size) { mi ->
                val mv = OUTER_QUARTER[mi]
                val invAfter = solved.applyMove(mv.inverse())
                IntArray(24) { dstId ->
                    val ti = dstId / 2
                    val flip = dstId % 2
                    val slot = TREDGES[ti].mid
                    val s = if (flip == 0) slot.s0 else slot.s1
                    // Find which original sticker ended up at s after `mv`
                    val movedSticker = findSourceSticker(mv, s, invAfter)
                    stickerToTredge[movedSticker] ?: error("Missing source sticker for $mv at $s")
                }
            }

            // 2. Build unified macro candidate pool with precomputed (tMap, xMap) ONCE
            val allTAndX = LinkedHashMap<List<CubeMove>, Pair<IntArray, IntArray>>()
            fun registerCandidates(list: List<List<CubeMove>>) {
                for (macro in list) {
                    if (!allTAndX.containsKey(macro)) {
                        allTAndX[macro] = buildCoordMap(T_COORDS, macro) to buildCoordMap(X_COORDS, macro)
                    }
                }
            }
            registerCandidates(buildTCenterCandidates())
            registerCandidates(buildXCenterCandidates())
            val pool = allTAndX.entries.map { Triple(it.key, it.value.first, it.value.second) }

            val allFaces = setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.B, CubeFace.R, CubeFace.L)
            val all24 = 0..23
            val noU = 4..23
            val sides = listOf(4..7, 8..11, 16..19, 20..23).flatten()
            val rbl = listOf(4..7, 16..19, 20..23).flatten()
            val rl = listOf(4..7, 16..19).flatten()
            val bl = listOf(16..19, 20..23).flatten()

            // Interleaved face-by-face center tables: U_T -> U_X -> D_T -> D_X -> F_T -> F_X -> B_T -> B_X -> R_T -> R_X
            tableTU = buildCenterTable(T_COORDS, all24, 0..3, emptySet(), emptySet(), pool, isT = true, "TU")
            tableXU = buildCenterTable(X_COORDS, all24, 0..3, setOf(CubeFace.U), emptySet(), pool, isT = false, "XU")
            tableTD = buildCenterTable(T_COORDS, noU, 8..11, setOf(CubeFace.U), setOf(CubeFace.U), pool, isT = true, "TD")
            tableXD = buildCenterTable(X_COORDS, noU, 8..11, setOf(CubeFace.U, CubeFace.D), setOf(CubeFace.U), pool, isT = false, "XD")
            tableTF = buildCenterTable(T_COORDS, sides, 4..7, setOf(CubeFace.U, CubeFace.D), setOf(CubeFace.U, CubeFace.D), pool, isT = true, "TF")
            tableXF = buildCenterTable(X_COORDS, sides, 4..7, setOf(CubeFace.U, CubeFace.D, CubeFace.F), setOf(CubeFace.U, CubeFace.D), pool, isT = false, "XF")
            tableTB = buildCenterTable(T_COORDS, rbl, 8..11, setOf(CubeFace.U, CubeFace.D, CubeFace.F), setOf(CubeFace.U, CubeFace.D, CubeFace.F), pool, isT = true, "TB")
            tableXB = buildCenterTable(X_COORDS, rbl, 8..11, setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.B), setOf(CubeFace.U, CubeFace.D, CubeFace.F), pool, isT = false, "XB")
            tableTR = buildCenterTable(T_COORDS, rl, 0..3, setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.B), setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.B), pool, isT = true, "TR")
            tableXR = buildCenterTable(X_COORDS, rl, 0..3, allFaces, setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.B), pool, isT = false, "XR")

            // U -> D -> F -> R -> Exact Joint L2C(B, L) tables
            val udf = setOf(CubeFace.U, CubeFace.D, CubeFace.F)
            val udfr = setOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.R)
            tableTR_UDF = buildCenterTable(T_COORDS, rbl, 0..3, udf, udf, pool, isT = true, "TR_UDF")
            tableXR_UDF = buildCenterTable(X_COORDS, rbl, 0..3, udfr, udf, pool, isT = false, "XR_UDF")
            tableL2C_BL = buildJointL2CTable(bl, 4..7, udfr, pool)

            // Verify every fast tredge-pairing macro strictly preserves all 24 T-center & 24 X-center face colors
            for (macro in FAST_SLICE_MACROS + ALL_FLIP_INSERT_MACROS) {
                check(preservesAllCenterFaces(T_COORDS, macro)) { "5x5 macro $macro disturbed T-centers" }
                check(preservesAllCenterFaces(X_COORDS, macro)) { "5x5 macro $macro disturbed X-centers" }
            }

            initialized = true
        }
    }

    private fun findSourceSticker(mv: CubeMove, dst: StickerCoord, @Suppress("UNUSED_PARAMETER") unused: CubeState): StickerCoord {
        val base = CubeState.solved(SIZE)
        val probe = base.facelets.toMutableList()
        // Encode unique sticker positions onto CubeColor? Too many stickers (150 > 6), so apply single move directly
        // on an IntArray of size 150 matching CubeState's rotation.
        val arr = IntArray(150) { it }
        applyOuterQuarterCWIndices(arr, mv.face, if (mv.quarterTurns == 1) 1 else 3)
        val dstIdx = dst.face.offset(SIZE) + dst.r * SIZE + dst.c
        val srcIdx = arr[dstIdx]
        val f = CubeFace.entries[srcIdx / 25]
        val local = srcIdx % 25
        return StickerCoord(f, local / 5, local % 5)
    }

    private fun applyOuterQuarterCWIndices(a: IntArray, face: CubeFace, repeats: Int) {
        val max = 4
        val uOff = CubeFace.U.offset(SIZE)
        val rOff = CubeFace.R.offset(SIZE)
        val fOff = CubeFace.F.offset(SIZE)
        val dOff = CubeFace.D.offset(SIZE)
        val lOff = CubeFace.L.offset(SIZE)
        val bOff = CubeFace.B.offset(SIZE)
        repeat(repeats) {
            val b = face.offset(SIZE)
            val tmp = IntArray(25) { a[b + it] }
            for (r in 0..max) {
                for (c in 0..max) {
                    a[b + r * SIZE + c] = tmp[(max - c) * SIZE + r]
                }
            }
            when (face) {
                CubeFace.U -> for (c in 0..max) cycleInt(a, fOff + c, lOff + c, bOff + c, rOff + c)
                CubeFace.D -> for (c in 0..max) cycleInt(a, fOff + max * SIZE + c, rOff + max * SIZE + c, bOff + max * SIZE + c, lOff + max * SIZE + c)
                CubeFace.R -> for (r in 0..max) cycleInt(a, fOff + r * SIZE + max, uOff + r * SIZE + max, bOff + (max - r) * SIZE, dOff + r * SIZE + max)
                CubeFace.L -> for (r in 0..max) cycleInt(a, uOff + r * SIZE, fOff + r * SIZE, dOff + r * SIZE, bOff + (max - r) * SIZE + max)
                CubeFace.F -> for (i in 0..max) cycleInt(a, uOff + max * SIZE + i, rOff + i * SIZE, dOff + (max - i), lOff + (max - i) * SIZE + max)
                CubeFace.B -> for (i in 0..max) cycleInt(a, uOff + (max - i), lOff + i * SIZE, dOff + max * SIZE + i, rOff + (max - i) * SIZE + max)
            }
        }
    }

    private fun cycleInt(a: IntArray, i1: Int, i2: Int, i3: Int, i4: Int) {
        val t = a[i4]; a[i4] = a[i3]; a[i3] = a[i2]; a[i2] = a[i1]; a[i1] = t
    }

    private fun axisOf(face: CubeFace): Int = when (face) {
        CubeFace.U, CubeFace.D -> 0
        CubeFace.R, CubeFace.L -> 1
        CubeFace.F, CubeFace.B -> 2
    }

    private fun buildTCenterCandidates(): List<List<CubeMove>> {
        val out = ArrayList<List<CubeMove>>(500)
        for (m in OUTER_MOVES) out.add(listOf(m))
        for (s in INNER_MOVES) out.add(listOf(s))
        // 3-move slice-turn-unslice: s f s'
        for (s in INNER_MOVES) {
            val sAxis = axisOf(s.face)
            val sInv = s.inverse()
            for (f in OUTER_MOVES) {
                if (axisOf(f.face) != sAxis) {
                    out.add(listOf(s, f, sInv))
                }
            }
        }
        // 4-move commutators: s f s' f'
        for (s in INNER_MOVES) {
            val sAxis = axisOf(s.face)
            val sInv = s.inverse()
            for (f in OUTER_MOVES) {
                if (axisOf(f.face) != sAxis) {
                    out.add(listOf(s, f, sInv, f.inverse()))
                }
            }
        }
        // 5-QTM parallel double-slice bar macros (even wing parity): s1 s2 f s1' s2'
        val oppPairs = listOf(CubeFace.U to CubeFace.D, CubeFace.R to CubeFace.L, CubeFace.F to CubeFace.B)
        for ((fA, fB) in oppPairs) {
            val ax = axisOf(fA)
            for (q1 in intArrayOf(1, -1)) {
                val s1 = CubeMove.of(fA, MoveLayer.INNER, q1)
                val s1Inv = s1.inverse()
                for (q2 in intArrayOf(1, -1)) {
                    val s2 = CubeMove.of(fB, MoveLayer.INNER, q2)
                    val s2Inv = s2.inverse()
                    for (f in OUTER_MOVES) {
                        if (axisOf(f.face) != ax) {
                            out.add(listOf(s1, s2, f, s1Inv, s2Inv))
                        }
                    }
                }
            }
        }
        return out
    }

    private fun buildXCenterCandidates(): List<List<CubeMove>> {
        val out = ArrayList<List<CubeMove>>(800)
        for (m in OUTER_MOVES) out.add(listOf(m))

        // Orthogonal 4-move inner slice commutators [s1, s2]: ALWAYS 100% identity on all 24 T-centers!
        for (s1 in INNER_MOVES) {
            val a1 = axisOf(s1.face)
            val s1Inv = s1.inverse()
            for (s2 in INNER_MOVES) {
                if (axisOf(s2.face) == a1) continue
                out.add(listOf(s1, s2, s1Inv, s2.inverse()))
            }
        }

        val quarterInner = INNER_MOVES.filter { it.quarterTurns != 2 }
        val quarterOuter = OUTER_MOVES.filter { it.quarterTurns != 2 }

        // 7-move and 8-move Niklas pure-X-center 3-cycles:
        // (sA f sB f' sA' f sB' [f']) preserves all 24 T-center faces and moves X-centers cleanly.
        val oppositePairs = listOf(
            CubeFace.R to CubeFace.L, CubeFace.L to CubeFace.R,
            CubeFace.U to CubeFace.D, CubeFace.D to CubeFace.U,
            CubeFace.F to CubeFace.B, CubeFace.B to CubeFace.F
        )
        for ((fA, fB) in oppositePairs) {
            val ax = axisOf(fA)
            for (qA in intArrayOf(1, -1)) {
                val sA = CubeMove.of(fA, MoveLayer.INNER, qA)
                val sAInv = sA.inverse()
                for (qB in intArrayOf(1, -1)) {
                    val sB = CubeMove.of(fB, MoveLayer.INNER, qB)
                    val sBInv = sB.inverse()
                    for (f in OUTER_MOVES) {
                        if (axisOf(f.face) == ax) continue
                        val fInv = f.inverse()
                        val nik7 = listOf(sA, f, sB, fInv, sAInv, f, sBInv)
                        if (preservesAllCenterFaces(T_COORDS, nik7)) out.add(nik7)
                        val nik8 = nik7 + fInv
                        if (preservesAllCenterFaces(T_COORDS, nik8)) out.add(nik8)
                    }
                }
            }
        }

        // 10-move pure-X commutators [[s1, s2], f]: fallback coverage preserving all 24 T-center faces
        for (s1 in quarterInner) {
            val a1 = axisOf(s1.face)
            val s1Inv = s1.inverse()
            for (s2 in quarterInner) {
                if (axisOf(s2.face) == a1) continue
                val s2Inv = s2.inverse()
                val comm = listOf(s1, s2, s1Inv, s2Inv)
                val commInv = listOf(s2, s1, s2Inv, s1Inv)
                for (f in quarterOuter) {
                    out.add(comm + f + commInv + f.inverse())
                }
            }
        }

        // Order-3 repeats of [s_2, f] (12 moves): identity on all 24 T-centers & all 4 side faces
        val halfInner = INNER_MOVES.filter { it.quarterTurns == 2 }
        for (s in halfInner) {
            val sAxis = axisOf(s.face)
            for (f in quarterOuter) {
                if (axisOf(f.face) == sAxis) continue
                val comm = listOf(s, f, s, f.inverse())
                val triple = comm + comm + comm
                if (preservesAllCenterFaces(T_COORDS, triple)) {
                    out.add(triple)
                }
            }
        }

        // Keep all pure X-center candidate macros; buildCenterTable filters strictly per stage locks
        return out
    }

    private fun buildCoordMap(coords: Array<Triple<CubeFace, Int, Int>>, macro: List<CubeMove>): IntArray {
        val perm = IntArray(150) { it }
        for (m in macro) {
            val reps = when (m.quarterTurns) {
                1 -> 1
                2 -> 2
                else -> 3
            }
            repeat(reps) {
                when (m.layer) {
                    MoveLayer.OUTER -> applyOuterQuarterCWIndices(perm, m.face, 1)
                    MoveLayer.INNER -> applyInnerQuarterCWIndices(perm, m.face)
                    MoveLayer.WIDE -> {
                        applyOuterQuarterCWIndices(perm, m.face, 1)
                        applyInnerQuarterCWIndices(perm, m.face)
                    }
                    else -> Unit
                }
            }
        }
        val idxToSlot = HashMap<Int, Int>(24)
        for (i in coords.indices) {
            val (f, r, c) = coords[i]
            idxToSlot[f.offset(SIZE) + r * SIZE + c] = i
        }
        return IntArray(coords.size) { dstSlot ->
            val (f, r, c) = coords[dstSlot]
            val srcIdx = perm[f.offset(SIZE) + r * SIZE + c]
            idxToSlot[srcIdx] ?: error("Center coord left orbit for $macro")
        }
    }

    private fun applyInnerQuarterCWIndices(a: IntArray, face: CubeFace) {
        val depth = 1
        val max = 4
        val s = max - depth // 3
        val uOff = CubeFace.U.offset(SIZE)
        val rOff = CubeFace.R.offset(SIZE)
        val fOff = CubeFace.F.offset(SIZE)
        val dOff = CubeFace.D.offset(SIZE)
        val lOff = CubeFace.L.offset(SIZE)
        val bOff = CubeFace.B.offset(SIZE)
        when (face) {
            CubeFace.U -> for (c in 0..max) cycleInt(a, fOff + depth * SIZE + c, lOff + depth * SIZE + c, bOff + depth * SIZE + c, rOff + depth * SIZE + c)
            CubeFace.D -> for (c in 0..max) cycleInt(a, fOff + s * SIZE + c, rOff + s * SIZE + c, bOff + s * SIZE + c, lOff + s * SIZE + c)
            CubeFace.R -> for (r in 0..max) cycleInt(a, fOff + r * SIZE + s, uOff + r * SIZE + s, bOff + (max - r) * SIZE + depth, dOff + r * SIZE + s)
            CubeFace.L -> for (r in 0..max) cycleInt(a, uOff + r * SIZE + depth, fOff + r * SIZE + depth, dOff + r * SIZE + depth, bOff + (max - r) * SIZE + s)
            CubeFace.F -> for (i in 0..max) cycleInt(a, uOff + s * SIZE + i, rOff + i * SIZE + depth, dOff + depth * SIZE + (max - i), lOff + (max - i) * SIZE + s)
            CubeFace.B -> for (i in 0..max) cycleInt(a, uOff + depth * SIZE + (max - i), lOff + i * SIZE + depth, dOff + s * SIZE + i, rOff + (max - i) * SIZE + s)
        }
    }

    private fun preservesAllCenterFaces(coords: Array<Triple<CubeFace, Int, Int>>, macro: List<CubeMove>): Boolean {
        val map = buildCoordMap(coords, macro)
        for (i in map.indices) {
            if (coords[map[i]].first != coords[i].first) return false
        }
        return true
    }

    private fun qtmCost(moves: List<CubeMove>): Int {
        var total = 0
        for (m in moves) total += if (m.quarterTurns == 2) 2 else 1
        return total
    }

    private fun buildCenterTable(
        coords: Array<Triple<CubeFace, Int, Int>>,
        activeSlotsList: Iterable<Int>,
        targetLocalIndices: IntRange,
        lockedTFaces: Set<CubeFace>,
        lockedXFaces: Set<CubeFace>,
        pool: List<Triple<List<CubeMove>, IntArray, IntArray>>,
        isT: Boolean,
        label: String
    ): CenterStageTable {
        val slots = activeSlotsList.toList().toIntArray()
        val k = slots.size
        val slotToLocal = IntArray(24) { -1 }
        for (li in 0 until k) slotToLocal[slots[li]] = li

        val lockedTSlots = T_COORDS.indices.filter { T_COORDS[it].first in lockedTFaces }
        val lockedXSlots = X_COORDS.indices.filter { X_COORDS[it].first in lockedXFaces }

        // Keep lowest-QTM macro per unique active-slot permutation preserving BOTH lockedTFaces and lockedXFaces
        val bestByPerm = LinkedHashMap<String, Pair<List<CubeMove>, IntArray>>()
        for ((macro, tMap, xMap) in pool) {
            var locksOk = true
            for (ls in lockedTSlots) {
                if (T_COORDS[tMap[ls]].first != T_COORDS[ls].first) {
                    locksOk = false
                    break
                }
            }
            if (!locksOk) continue
            for (ls in lockedXSlots) {
                if (X_COORDS[xMap[ls]].first != X_COORDS[ls].first) {
                    locksOk = false
                    break
                }
            }
            if (!locksOk) continue
            val map = if (isT) tMap else xMap
            val localMap = IntArray(k) { li -> slotToLocal[map[slots[li]]] }
            var isIdentity = true
            for (li in 0 until k) {
                if (localMap[li] != li) {
                    isIdentity = false
                    break
                }
            }
            if (isIdentity) continue
            val key = localMap.joinToString(",")
            val prev = bestByPerm[key]
            if (prev == null || qtmCost(macro) < qtmCost(prev.first)) {
                bestByPerm[key] = macro to localMap
            }
        }

        val macros = bestByPerm.values.map { it.first }.toTypedArray()
        val macroMaps = bestByPerm.values.map { it.second }.toTypedArray()
        val macroCosts = IntArray(macros.size) { qtmCost(macros[it]) }

        // Enumerate all C(k, 4) bitmasks
        val combos = ArrayList<Int>(binom(k, 4))
        for (a in 0 until k) {
            for (b in a + 1 until k) {
                for (c in b + 1 until k) {
                    for (d in c + 1 until k) {
                        combos.add((1 shl a) or (1 shl b) or (1 shl c) or (1 shl d))
                    }
                }
            }
        }
        val comboIndex = HashMap<Int, Int>(combos.size * 2)
        for (i in combos.indices) comboIndex[combos[i]] = i

        var targetMask = 0
        for (li in targetLocalIndices) targetMask = targetMask or (1 shl li)
        val rootIdx = comboIndex[targetMask] ?: error("Missing target mask for $label")

        val n = combos.size
        val dist = IntArray(n) { Int.MAX_VALUE }
        val parentState = IntArray(n) { -1 }
        val parentMacro = IntArray(n) { -1 }

        // Precompute inverse maps so expanding outward from target works with forward macro application
        val forwardInvMaps = Array(macroMaps.size) { mi ->
            val m = macroMaps[mi]
            IntArray(k) { i -> m[i] }
        }

        // Dijkstra via simple QTM-cost buckets
        val maxBucket = 260
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        dist[rootIdx] = 0
        buckets[0].add(rootIdx)
        var visited = 0

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val curIdx = q.removeFirst()
                if (dist[curIdx] != d) continue
                visited++
                val curMask = combos[curIdx]
                for (mi in macros.indices) {
                    // If applying forward macro M takes state S -> target, then S[i] = mask[inv(M)[i]]
                    // Wait: applyMove pulls new[i] = old[map[i]].
                    // So mask `curMask` equals `new`, meaning `old` has bit set at `map[i]` iff `curMask` has bit `i`.
                    val mMap = forwardInvMaps[mi]
                    var prevMask = 0
                    for (i in 0 until k) {
                        if ((curMask and (1 shl i)) != 0) {
                            prevMask = prevMask or (1 shl mMap[i])
                        }
                    }
                    val prevIdx = comboIndex[prevMask] ?: continue
                    val nd = d + macroCosts[mi]
                    if (nd < dist[prevIdx] && nd < maxBucket) {
                        dist[prevIdx] = nd
                        parentState[prevIdx] = curIdx
                        parentMacro[prevIdx] = mi
                        buckets[nd].add(prevIdx)
                    }
                }
            }
            if (visited == n) break
        }

        check(visited == n) { "5x5 center BFS table $label incomplete: visited $visited / $n" }
        return CenterStageTable(
            coords = coords,
            slots = slots,
            targetMask = targetMask,
            macros = macros,
            macroMap = macroMaps,
            comboIndex = comboIndex,
            parentState = parentState,
            parentMacro = parentMacro
        )
    }

    private fun binom(n: Int, k: Int): Int {
        var r = 1
        for (i in 1..k) r = r * (n - i + 1) / i
        return r
    }

    private fun buildJointL2CTable(
        activeSlotsList: Iterable<Int>,
        targetLocalIndices: IntRange,
        lockedFaces: Set<CubeFace>,
        pool: List<Triple<List<CubeMove>, IntArray, IntArray>>
    ): JointL2CTable {
        val slots = activeSlotsList.toList().toIntArray() // 8 slots
        val k = slots.size
        val slotToLocal = IntArray(24) { -1 }
        for (li in 0 until k) slotToLocal[slots[li]] = li

        val lockedTSlots = T_COORDS.indices.filter { T_COORDS[it].first in lockedFaces }
        val lockedXSlots = X_COORDS.indices.filter { X_COORDS[it].first in lockedFaces }

        val bestByPerm = LinkedHashMap<String, Triple<List<CubeMove>, IntArray, IntArray>>()
        for ((macro, tMap, xMap) in pool) {
            var ok = true
            for (ls in lockedTSlots) {
                if (T_COORDS[tMap[ls]].first != T_COORDS[ls].first) { ok = false; break }
            }
            if (!ok) continue
            for (ls in lockedXSlots) {
                if (X_COORDS[xMap[ls]].first != X_COORDS[ls].first) { ok = false; break }
            }
            if (!ok) continue
            val tLocal = IntArray(k) { li -> slotToLocal[tMap[slots[li]]] }
            val xLocal = IntArray(k) { li -> slotToLocal[xMap[slots[li]]] }
            var isId = true
            for (li in 0 until k) {
                if (tLocal[li] != li || xLocal[li] != li) { isId = false; break }
            }
            if (isId) continue
            val key = tLocal.joinToString(",") + "|" + xLocal.joinToString(",")
            val prev = bestByPerm[key]
            if (prev == null || qtmCost(macro) < qtmCost(prev.first)) {
                bestByPerm[key] = Triple(macro, tLocal, xLocal)
            }
        }

        val entries = bestByPerm.values.toList()
        val macros = entries.map { it.first }.toTypedArray()
        val tMaps = entries.map { it.second }.toTypedArray()
        val xMaps = entries.map { it.third }.toTypedArray()
        val costs = IntArray(macros.size) { qtmCost(macros[it]) }

        val combos = ArrayList<Int>(70)
        val comboIndex = IntArray(256) { -1 }
        for (a in 0 until k) {
            for (b in a + 1 until k) {
                for (c in b + 1 until k) {
                    for (d in c + 1 until k) {
                        val mask = (1 shl a) or (1 shl b) or (1 shl c) or (1 shl d)
                        comboIndex[mask] = combos.size
                        combos.add(mask)
                    }
                }
            }
        }
        check(combos.size == 70) { "Expected 70 L2C masks, got ${combos.size}" }

        var targetMask = 0
        for (li in targetLocalIndices) targetMask = targetMask or (1 shl li)
        val rootPart = comboIndex[targetMask]
        check(rootPart >= 0) { "Invalid L2C target mask" }
        val rootIdx = rootPart * 70 + rootPart

        // Precompute backward macro transition on the 70 masks for T and X
        val backT = Array(macros.size) { mi ->
            val m = tMaps[mi]
            IntArray(70) { ci ->
                val curMask = combos[ci]
                var prevMask = 0
                for (i in 0 until k) {
                    if ((curMask and (1 shl i)) != 0) prevMask = prevMask or (1 shl m[i])
                }
                comboIndex[prevMask]
            }
        }
        val backX = Array(macros.size) { mi ->
            val m = xMaps[mi]
            IntArray(70) { ci ->
                val curMask = combos[ci]
                var prevMask = 0
                for (i in 0 until k) {
                    if ((curMask and (1 shl i)) != 0) prevMask = prevMask or (1 shl m[i])
                }
                comboIndex[prevMask]
            }
        }

        val totalStates = 4900
        val dist = IntArray(totalStates) { Int.MAX_VALUE }
        val parentMacro = IntArray(totalStates) { -1 }
        val maxBucket = 64
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        dist[rootIdx] = 0
        buckets[0].add(rootIdx)
        var visited = 0

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val cur = q.removeFirst()
                if (dist[cur] != d) continue
                visited++
                val ct = cur / 70
                val cx = cur % 70
                for (mi in macros.indices) {
                    val pt = backT[mi][ct]
                    val px = backX[mi][cx]
                    val prev = pt * 70 + px
                    val nd = d + costs[mi]
                    if (nd < dist[prev] && nd < maxBucket) {
                        dist[prev] = nd
                        parentMacro[prev] = mi
                        buckets[nd].add(prev)
                    }
                }
            }
            if (visited == totalStates) break
        }
        check(visited == totalStates) { "5x5 Joint L2C table incomplete: visited $visited / $totalStates" }
        return JointL2CTable(slots, targetMask, macros, comboIndex, dist, parentMacro)
    }

    private fun encodeJointL2C(state: CubeState, table: JointL2CTable, targetColor: CubeColor): Int {
        val slots = table.slots
        var tMask = 0
        var xMask = 0
        for (li in slots.indices) {
            val s = slots[li]
            val (tf, tr, tc) = T_COORDS[s]
            if (state.get(tf, tr, tc) == targetColor) tMask = tMask or (1 shl li)
            val (xf, xr, xc) = X_COORDS[s]
            if (state.get(xf, xr, xc) == targetColor) xMask = xMask or (1 shl li)
        }
        val ti = table.comboIndex[tMask]
        val xi = table.comboIndex[xMask]
        return if (ti >= 0 && xi >= 0) ti * 70 + xi else -1
    }

    private fun solveJointL2C(
        start: CubeState,
        table: JointL2CTable,
        targetColor: CubeColor,
        out: MutableList<CubeMove>
    ): CubeState {
        var cur = start
        val goalPart = table.comboIndex[table.targetMask]
        val goalIdx = goalPart * 70 + goalPart
        var guard = 0
        while (guard++ < 32) {
            val idx = encodeJointL2C(cur, table, targetColor)
            check(idx >= 0) { "Invalid L2C mask during 5x5 center solve" }
            if (idx == goalIdx) return cur
            val mi = table.parentMacro[idx]
            check(mi >= 0) { "Missing parent macro in 5x5 Joint L2C solve" }
            val macro = table.macros[mi]
            out.addAll(macro)
            cur = cur.applyMoves(macro)
        }
        error("5x5 Joint L2C exceeded guard limit")
    }

    private fun solveCenterStage(
        start: CubeState,
        table: CenterStageTable,
        targetColor: CubeColor,
        out: MutableList<CubeMove>
    ): CubeState {
        var cur = start
        val slots = table.slots
        val coords = table.coords
        var guard = 0
        while (guard++ < 40) {
            var mask = 0
            for (li in slots.indices) {
                val (face, r, c) = coords[slots[li]]
                if (cur.get(face, r, c) == targetColor) mask = mask or (1 shl li)
            }
            if (mask == table.targetMask) return cur
            val idx = table.comboIndex[mask] ?: error("Invalid mask in 5x5 center solve")
            val mi = table.parentMacro[idx]
            check(mi >= 0) { "No macro path found in 5x5 center solve" }
            val macro = table.macros[mi]
            out.addAll(macro)
            cur = cur.applyMoves(macro)
        }
        error("5x5 center stage exceeded guard limit")
    }

    // 6 proper cube rotations putting each of the 6 faces on U for Stage 1 search
    private data class CubeRot5(
        val srcFacelet: IntArray,      // dstFlat -> srcFlat
        val faceMap: Array<CubeFace>,  // oldFace -> newFace
        val unmapFace: Array<CubeFace> // newFace -> oldFace
    )

    private val SIX_ROTATIONS_5: List<CubeRot5> by lazy {
        fun idxToVec(idx: Int): Triple<Int, Int, Int> {
            val f = idx / 25
            val rem = idx % 25
            val r = rem / 5
            val c = rem % 5
            return when (f) {
                0 -> Triple(c - 2, 3, r - 2)   // U
                1 -> Triple(3, 2 - r, 2 - c)   // R
                2 -> Triple(c - 2, 2 - r, 3)   // F
                3 -> Triple(c - 2, -3, 2 - r)  // D
                4 -> Triple(-3, 2 - r, c - 2)  // L
                else -> Triple(2 - c, 2 - r, -3) // B
            }
        }
        val vecToIdx = HashMap<Triple<Int, Int, Int>, Int>(150)
        for (i in 0 until 150) vecToIdx[idxToVec(i)] = i

        fun buildRot(vecFn: (Int, Int, Int) -> Triple<Int, Int, Int>): CubeRot5 {
            val srcMap = IntArray(150)
            for (src in 0 until 150) {
                val (x, y, z) = idxToVec(src)
                val dst = vecToIdx.getValue(vecFn(x, y, z))
                srcMap[dst] = src
            }
            val faceMap = Array(6) { oldF ->
                val dstCenter = (0 until 150).first { srcMap[it] == oldF * 25 + 12 }
                CubeFace.entries[dstCenter / 25]
            }
            val unmapFace = Array(6) { CubeFace.U }
            for (oldF in 0 until 6) unmapFace[faceMap[oldF].ordinal] = CubeFace.entries[oldF]
            return CubeRot5(srcMap, faceMap, unmapFace)
        }

        // Exact right-handed rotations placing U, F, B, D, R, L onto U
        listOf(
            buildRot { x, y, z -> Triple(x, y, z) },    // identity (U->U)
            buildRot { x, y, z -> Triple(x, z, -y) },   // x' (F->U)
            buildRot { x, y, z -> Triple(x, -z, y) },   // x  (B->U)
            buildRot { x, y, z -> Triple(x, -y, -z) },  // x2 (D->U)
            buildRot { x, y, z -> Triple(-y, x, z) },   // z' (R->U)
            buildRot { x, y, z -> Triple(y, -x, z) }    // z  (L->U)
        )
    }

    private fun conjugateState5(state: CubeState, rot: CubeRot5): CubeState {
        val out = MutableList(150) { CubeColor.U }
        for (dst in 0 until 150) {
            val oldColor = state.facelets[rot.srcFacelet[dst]]
            val mappedFace = rot.faceMap[oldColor.ordinal]
            out[dst] = CubeColor.entries[mappedFace.ordinal]
        }
        return CubeState(out, size = SIZE)
    }

    private fun unmapMoves5(moves: List<CubeMove>, rot: CubeRot5): List<CubeMove> =
        moves.map { m -> CubeMove.of(rot.unmapFace[m.face.ordinal], m.layer, m.quarterTurns) }

    private fun solveInterleavedCenters(start: CubeState): Pair<CubeState, List<CubeMove>> {
        val raw = ArrayList<CubeMove>(64)
        var cur = start
        // Interleaved face-by-face: U -> D -> F -> B -> R (L auto-solved)
        cur = solveCenterStage(cur, tableTU, CubeColor.U, raw)
        cur = solveCenterStage(cur, tableXU, CubeColor.U, raw)
        cur = solveCenterStage(cur, tableTD, CubeColor.D, raw)
        cur = solveCenterStage(cur, tableXD, CubeColor.D, raw)
        cur = solveCenterStage(cur, tableTF, CubeColor.F, raw)
        cur = solveCenterStage(cur, tableXF, CubeColor.F, raw)
        cur = solveCenterStage(cur, tableTB, CubeColor.B, raw)
        cur = solveCenterStage(cur, tableXB, CubeColor.B, raw)
        cur = solveCenterStage(cur, tableTR, CubeColor.R, raw)
        cur = solveCenterStage(cur, tableXR, CubeColor.R, raw)
        return cur to raw
    }

    private fun wingHash64(state: CubeState): Long {
        var h = -3750763034362895579L
        for (t in TREDGES) {
            val k0 = state.get(t.w0.s0.face, t.w0.s0.r, t.w0.s0.c).ordinal * 7 +
                state.get(t.w0.s1.face, t.w0.s1.r, t.w0.s1.c).ordinal
            val km = state.get(t.mid.s0.face, t.mid.s0.r, t.mid.s0.c).ordinal * 7 +
                state.get(t.mid.s1.face, t.mid.s1.r, t.mid.s1.c).ordinal
            val k1 = state.get(t.w1.s0.face, t.w1.s0.r, t.w1.s0.c).ordinal * 7 +
                state.get(t.w1.s1.face, t.w1.s1.r, t.w1.s1.c).ordinal
            h = (h xor (k0.toLong() + 43L * km + 1849L * k1)) * 1099511628211L
        }
        return h
    }

    private fun solveAllTredgesBeam(
        start: CubeState,
        maxFinished: Int = 2,
        beamWidth: Int = 10
    ): List<Triple<CubeState, List<CubeMove>, Boolean>> {
        data class Node(
            val state: CubeState,
            val moves: List<CubeMove>,
            val qtm: Int,
            val completed: Int,
            val wings: Int,
            val hadParity: Boolean
        ) {
            val rank: Double get() = qtm.toDouble() - 5.2 * wings.toDouble() - 1.5 * completed.toDouble()
        }

        val finished = ArrayList<Triple<CubeState, List<CubeMove>, Boolean>>(maxFinished * 2)
        val finishedHashes = HashSet<Long>()
        var beam = listOf(
            Node(
                state = start,
                moves = emptyList(),
                qtm = 0,
                completed = 12 - countUnpairedTredges(start),
                wings = totalMatchedWings(start),
                hadParity = false
            )
        )

        var iter = 0
        while (beam.isNotEmpty() && iter++ < 36) {
            val nextRaw = ArrayList<Node>(beam.size * 4)
            for (node in beam) {
                val unpaired = TREDGES.indices.filter { !isTredgePaired(node.state, it) }
                if (unpaired.isEmpty()) {
                    val h = wingHash64(node.state)
                    if (finishedHashes.add(h)) finished.add(Triple(node.state, node.moves, node.hadParity))
                    continue
                }
                if (unpaired.size == 1) {
                    val setup = bfsMoveSingleTredge(node.state, unpaired[0], TREDGE_UF) ?: continue
                    val step = setup + EDGE_PARITY_UF
                    val st = node.state.applyMoves(step)
                    if (countUnpairedTredges(st) == 0) {
                        val h = wingHash64(st)
                        if (finishedHashes.add(h)) {
                            finished.add(Triple(st, node.moves + step, true))
                        }
                    }
                    continue
                }
                if (unpaired.size == 2) {
                    val setup = bfsMovePairToExactFlFr(unpaired[0], unpaired[1]) ?: continue
                    val moved = node.state.applyMoves(setup)
                    val (l2eSeq, usedParity) = solveLastTwoTredgesAtFlFr(moved) ?: continue
                    val st = moved.applyMoves(l2eSeq)
                    if (countUnpairedTredges(st) == 0) {
                        val h = wingHash64(st)
                        if (finishedHashes.add(h)) {
                            finished.add(Triple(st, node.moves + setup + l2eSeq, node.hadParity || usedParity))
                        }
                    }
                    continue
                }

                // Expand using depth 0..1 outer setups + 32 FAST_SLICE_MACROS
                data class Child(val moves: List<CubeMove>, val st: CubeState, val comp: Int, val wings: Int, val score: Double)
                val children = ArrayList<Child>(16)

                fun evalState(cur: CubeState, setup: List<CubeMove>) {
                    val sc = qtmCost(setup)
                    for (macro in FAST_SLICE_MACROS) {
                        val after = cur.applyMoves(macro)
                        val nc = 12 - countUnpairedTredges(after)
                        if (nc < node.completed) continue
                        val nw = totalMatchedWings(after)
                        val dw = nw - node.wings
                        if (dw > 0) {
                            val dc = nc - node.completed
                            val gain = dw.toDouble() + 0.35 * dc.toDouble()
                            val full = if (setup.isEmpty()) macro else setup + macro
                            children.add(Child(full, after, nc, nw, (sc + qtmCost(macro)).toDouble() / gain))
                        }
                    }
                }

                evalState(node.state, emptyList())
                val setupMoves = if (unpaired.size <= 4) OUTER_MOVES else OUTER_QUARTER
                for (m in setupMoves) evalState(node.state.applyMove(m), listOf(m))

                if (children.isNotEmpty()) {
                    children.sortBy { it.score }
                    for (ch in children.take(4)) {
                        nextRaw.add(
                            Node(ch.st, node.moves + ch.moves, node.qtm + qtmCost(ch.moves), ch.comp, ch.wings, node.hadParity)
                        )
                    }
                } else {
                    // Fallback deterministic step on this beam node
                    val tmp = ArrayList<CubeMove>(24)
                    val fbPair = findBestFastSlicePairing(node.state, node.completed, node.wings)
                    val step = if (fbPair != null) {
                        fbPair.first + fbPair.second
                    } else {
                        var bestFb: List<CubeMove>? = null
                        var bestCost = Int.MAX_VALUE
                        for (cand in unpaired) {
                            val mid = TREDGES[cand].mid
                            val c0 = node.state.get(mid.s0.face, mid.s0.r, mid.s0.c)
                            val c1 = node.state.get(mid.s1.face, mid.s1.r, mid.s1.c)
                            val donors = findWingsMatchingColors(node.state, c0, c1).map { it.first }.distinct().filter { it != cand }
                            for (donor in donors) {
                                val setup = bfsMovePairToExactFlFr(cand, donor) ?: continue
                                val moved = node.state.applyMoves(setup)
                                val seq = findInsertSequenceForFl(moved, matchedWingCount(moved, TREDGE_FL)) ?: continue
                                val full = setup + seq
                                val cost = qtmCost(full)
                                if (cost < bestCost) { bestCost = cost; bestFb = full }
                            }
                        }
                        val fallbackKick = if (bestFb == null) {
                            val t0 = unpaired.first()
                            val sac = unpaired.firstOrNull { it != t0 }
                            val kickSetup = if (sac != null) bfsMovePairToExactFlFr(t0, sac) else null
                            if (kickSetup != null) kickSetup + MACRO_D else null
                        } else null
                        bestFb ?: fallbackKick ?: continue
                    }
                    tmp.addAll(step)
                    val st = node.state.applyMoves(tmp)
                    nextRaw.add(
                        Node(
                            st,
                            node.moves + tmp,
                            node.qtm + qtmCost(tmp),
                            12 - countUnpairedTredges(st),
                            totalMatchedWings(st),
                            node.hadParity
                        )
                    )
                }
            }
            if (finished.size >= maxFinished) break
            val bestByHash = HashMap<Long, Node>(nextRaw.size * 2)
            for (n in nextRaw) {
                val h = wingHash64(n.state)
                val prev = bestByHash[h]
                if (prev == null || n.qtm < prev.qtm) bestByHash[h] = n
            }
            beam = bestByHash.values.sortedBy { it.rank }.take(beamWidth)
        }

        if (finished.isEmpty()) {
            val fbMoves = ArrayList<CubeMove>(110)
            val fb = solveAllTredges(start, fbMoves) ?: return emptyList()
            finished.add(Triple(fb.first, fbMoves, fb.second))
        }
        return finished.sortedBy { simplifyAndExpand(it.second).size }.take(maxFinished)
    }

    // Pre-verified U/D/F-preserving move pools for bar-building beam search on first 3 center faces
    private val FACE1_MOVES: List<List<CubeMove>> by lazy {
        buildList(36) {
            for (m in OUTER_MOVES) add(listOf(m))
            for (m in INNER_MOVES) add(listOf(m))
        }
    }

    private val FACE2_MOVES: List<List<CubeMove>> by lazy {
        buildList(45) {
            for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.D, CubeFace.L, CubeFace.B)) {
                for (q in intArrayOf(1, -1, 2)) add(listOf(CubeMove.of(f, MoveLayer.OUTER, q)))
            }
            for (f in listOf(CubeFace.U, CubeFace.D)) {
                for (q in intArrayOf(1, -1, 2)) add(listOf(CubeMove.of(f, MoveLayer.INNER, q)))
            }
            for (sFace in listOf(CubeFace.R, CubeFace.L, CubeFace.F, CubeFace.B)) {
                for (q in intArrayOf(1, -1)) {
                    val s = CubeMove.of(sFace, MoveLayer.INNER, q)
                    val sInv = s.inverse()
                    for (d in listOf(CubeMove.D, CubeMove.D_PRIME, CubeMove.D2)) {
                        val macro = listOf(s, d, sInv)
                        if (preservesFaceColors(CubeFace.U, macro)) add(macro)
                    }
                }
            }
            for ((fA, fB) in listOf(CubeFace.R to CubeFace.L, CubeFace.F to CubeFace.B)) {
                for (q1 in intArrayOf(1, -1)) {
                    val s1 = CubeMove.of(fA, MoveLayer.INNER, q1)
                    val s1Inv = s1.inverse()
                    for (q2 in intArrayOf(1, -1)) {
                        val s2 = CubeMove.of(fB, MoveLayer.INNER, q2)
                        val s2Inv = s2.inverse()
                        for (d in listOf(CubeMove.D, CubeMove.D_PRIME, CubeMove.D2)) {
                            val macro = listOf(s1, s2, d, s1Inv, s2Inv)
                            if (preservesFaceColors(CubeFace.U, macro)) add(macro)
                        }
                    }
                }
            }
        }
    }

    private val FACE3_MOVES: List<List<CubeMove>> by lazy {
        buildList(48) {
            for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.L, CubeFace.B)) {
                for (q in intArrayOf(1, -1, 2)) add(listOf(CubeMove.of(f, MoveLayer.OUTER, q)))
            }
            for (f in listOf(CubeFace.U, CubeFace.D)) {
                for (q in intArrayOf(1, -1, 2)) add(listOf(CubeMove.of(f, MoveLayer.INNER, q)))
            }
            for (sFace in listOf(CubeFace.U, CubeFace.D)) {
                for (q in intArrayOf(1, -1, 2)) {
                    val s = CubeMove.of(sFace, MoveLayer.INNER, q)
                    val sInv = s.inverse()
                    for (fm in listOf(CubeMove.F, CubeMove.F_PRIME, CubeMove.F2)) {
                        val macro = listOf(s, fm, sInv)
                        if (preservesFaceColors(CubeFace.U, macro) && preservesFaceColors(CubeFace.D, macro)) {
                            add(macro)
                        }
                    }
                }
            }
            for (q1 in intArrayOf(1, -1)) {
                val s1 = CubeMove.of(CubeFace.U, MoveLayer.INNER, q1)
                val s1Inv = s1.inverse()
                for (q2 in intArrayOf(1, -1)) {
                    val s2 = CubeMove.of(CubeFace.D, MoveLayer.INNER, q2)
                    val s2Inv = s2.inverse()
                    for (fm in listOf(CubeMove.F, CubeMove.F_PRIME, CubeMove.F2)) {
                        val macro = listOf(s1, s2, fm, s1Inv, s2Inv)
                        if (preservesFaceColors(CubeFace.U, macro) && preservesFaceColors(CubeFace.D, macro)) {
                            add(macro)
                        }
                    }
                }
            }
        }
    }

    // Moves preserving U, D, and F centers, used to solve Face 4 (R) leaving adjacent (B, L) for Joint L2C
    private val FACE4_R_MOVES: List<List<CubeMove>> by lazy {
        buildList(64) {
            for (f in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                for (q in intArrayOf(1, -1, 2)) add(listOf(CubeMove.of(f, MoveLayer.OUTER, q)))
            }
            for (sFace in listOf(CubeFace.U, CubeFace.D)) {
                for (q in intArrayOf(1, -1, 2)) {
                    val s = CubeMove.of(sFace, MoveLayer.INNER, q)
                    val sInv = s.inverse()
                    for (f in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                        for (fq in intArrayOf(1, -1, 2)) {
                            val macro = listOf(s, CubeMove.of(f, MoveLayer.OUTER, fq), sInv)
                            if (preservesFaceColors(CubeFace.U, macro) &&
                                preservesFaceColors(CubeFace.D, macro) &&
                                preservesFaceColors(CubeFace.F, macro)
                            ) {
                                add(macro)
                            }
                        }
                    }
                }
            }
            for (q1 in intArrayOf(1, -1)) {
                val s1 = CubeMove.of(CubeFace.U, MoveLayer.INNER, q1)
                val s1Inv = s1.inverse()
                for (q2 in intArrayOf(1, -1)) {
                    val s2 = CubeMove.of(CubeFace.D, MoveLayer.INNER, q2)
                    val s2Inv = s2.inverse()
                    for (f in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                        for (fq in intArrayOf(1, -1, 2)) {
                            val macro = listOf(s1, s2, CubeMove.of(f, MoveLayer.OUTER, fq), s1Inv, s2Inv)
                            if (preservesFaceColors(CubeFace.U, macro) &&
                                preservesFaceColors(CubeFace.D, macro) &&
                                preservesFaceColors(CubeFace.F, macro)
                            ) {
                                add(macro)
                            }
                        }
                    }
                }
            }
        }
    }

    private val U_EDGE_SWAPS_5: List<List<CubeMove>> = listOf(
        "R U' R'", "R U R'",
        "L' U L", "L' U' L",
        "F' U F", "F' U' F",
        "B U' B'", "B U B'"
    ).map { CubeMove.parseSequence(it) }

    private val D_EDGE_SWAPS_5: List<List<CubeMove>> = listOf(
        "R' D R", "R' D' R",
        "L D' L'", "L D L'",
        "F D' F'", "F D F'",
        "B' D B", "B' D' B"
    ).map { CubeMove.parseSequence(it) }

    private fun preservesFaceColors(face: CubeFace, macro: List<CubeMove>): Boolean {
        val tMap = buildCoordMap(T_COORDS, macro)
        for (i in T_COORDS.indices) {
            if (T_COORDS[i].first == face && T_COORDS[tMap[i]].first != face) return false
        }
        val xMap = buildCoordMap(X_COORDS, macro)
        for (i in X_COORDS.indices) {
            if (X_COORDS[i].first == face && X_COORDS[xMap[i]].first != face) return false
        }
        return true
    }

    private fun areAllCentersSolved5(state: CubeState): Boolean {
        for ((f, r, c) in T_COORDS) if (state.get(f, r, c) != f.defaultCenter) return false
        for ((f, r, c) in X_COORDS) if (state.get(f, r, c) != f.defaultCenter) return false
        return true
    }

    private fun countCentersOnFace(state: CubeState, face: CubeFace, color: CubeColor): Int {
        var cnt = 0
        for (r in 1..3) {
            for (c in 1..3) {
                if (r == 2 && c == 2) continue
                if (state.get(face, r, c) == color) cnt++
            }
        }
        return cnt
    }

    private fun barHeuristic(state: CubeState, targetColor: CubeColor, unlockedFaces: List<CubeFace>): Int {
        var score = 0
        for (f in unlockedFaces) {
            // Rows 1, 2, 3 (horizontal 1x3 bars) and cols 1, 2, 3 (vertical 1x3 bars)
            for (r in 1..3) {
                var run = 0
                for (c in 1..3) {
                    if (state.get(f, r, c) == targetColor) {
                        run++
                        if (run >= 2) score += if (run == 3) 2 else 1
                    } else run = 0
                }
            }
            for (c in 1..3) {
                var run = 0
                for (r in 1..3) {
                    if (state.get(f, r, c) == targetColor) {
                        run++
                        if (run >= 2) score += if (run == 3) 2 else 1
                    } else run = 0
                }
            }
        }
        return score
    }

    private fun centerHash64(state: CubeState): Long {
        var h = -3750763034362895579L
        for ((f, r, c) in T_COORDS) h = (h xor state.get(f, r, c).ordinal.toLong()) * 1099511628211L
        for ((f, r, c) in X_COORDS) h = (h xor (state.get(f, r, c).ordinal.toLong() + 7L)) * 1099511628211L
        return h
    }

    private fun solveSingleFaceCentersBeam(
        start: CubeState,
        targetFace: CubeFace,
        targetColor: CubeColor,
        movesPool: List<List<CubeMove>>,
        unlockedFaces: List<CubeFace>,
        beamWidth: Int = 34,
        maxDepth: Int = 12,
        requireEvenWingParity: Boolean = false
    ): Pair<CubeState, List<CubeMove>>? {
        if (countCentersOnFace(start, targetFace, targetColor) == 8 &&
            (!requireEvenWingParity || wingPermParity24(start) == 0)
        ) {
            return start to emptyList()
        }
        data class CNode(
            val state: CubeState,
            val moves: List<CubeMove>,
            val qtm: Int,
            val onTarget: Int,
            val bars: Int,
            val oddParity: Int
        ) {
            val score: Double get() = qtm.toDouble() - 2.45 * onTarget.toDouble() - 0.45 * bars.toDouble() +
                (if (requireEvenWingParity && oddParity != 0) 0.65 else 0.0)
        }
        val initOdd = if (requireEvenWingParity) wingPermParity24(start) else 0
        var beam = listOf(CNode(start, emptyList(), 0, countCentersOnFace(start, targetFace, targetColor), 0, initOdd))
        var bestDone: CNode? = null
        var bestAnyParityDone: CNode? = null

        for (depth in 1..maxDepth) {
            val next = ArrayList<CNode>(beam.size * 12)
            for (node in beam) {
                val lastMove = node.moves.lastOrNull()
                for (mv in movesPool) {
                    if (mv.size == 1 && lastMove != null && mv[0].face == lastMove.face && mv[0].layer == lastMove.layer) {
                        continue
                    }
                    val nQtm = node.qtm + qtmCost(mv)
                    if (bestDone != null && nQtm >= bestDone.qtm) continue
                    val flipBit = if (requireEvenWingParity) {
                        var fb = 0
                        for (m in mv) {
                            if (m.layer == MoveLayer.INNER && m.quarterTurns != 2) fb = fb xor 1
                        }
                        fb
                    } else 0
                    val nOdd = node.oddParity xor flipBit
                    val st = node.state.applyMoves(mv)
                    val onT = countCentersOnFace(st, targetFace, targetColor)
                    if (onT == 8) {
                        val cand = CNode(st, node.moves + mv, nQtm, 8, 0, nOdd)
                        if (bestAnyParityDone == null || cand.qtm < bestAnyParityDone.qtm) {
                            bestAnyParityDone = cand
                        }
                        if (!requireEvenWingParity || nOdd == 0) {
                            if (bestDone == null || cand.qtm < bestDone.qtm) bestDone = cand
                        } else {
                            // Keep exploring from solved-D odd-parity state so it can flip wing parity & re-close D
                            next.add(cand)
                        }
                    } else {
                        next.add(CNode(st, node.moves + mv, nQtm, onT, barHeuristic(st, targetColor, unlockedFaces), nOdd))
                    }
                }
            }
            if (bestDone != null && depth >= 2) {
                if (bestDone.qtm <= depth + 2) break
            }
            if (next.isEmpty()) break
            val dedup = HashMap<Long, CNode>(next.size * 2)
            for (c in next) {
                val baseH = centerHash64(c.state)
                val h = if (requireEvenWingParity) (baseH shl 1) or c.oddParity.toLong() else baseH
                val prev = dedup[h]
                if (prev == null || c.qtm < prev.qtm) dedup[h] = c
            }
            beam = dedup.values.sortedBy { it.score }.take(beamWidth)
        }
        val pick = bestDone ?: bestAnyParityDone
        return pick?.let { it.state to it.moves }
    }

    private fun solveFace4AndJointL2CBeam(
        start: CubeState,
        beamWidth: Int = 72,
        maxDepth: Int = 15
    ): Pair<CubeState, List<CubeMove>>? {
        data class RNode(val state: CubeState, val moves: List<CubeMove>, val qtm: Int, val onR: Int, val bars: Int) {
            val score: Double get() = qtm.toDouble() - 2.55 * onR.toDouble() - 0.45 * bars.toDouble()
        }
        val rblFaces = listOf(CubeFace.R, CubeFace.B, CubeFace.L)
        var bestTotalQtm = Int.MAX_VALUE
        var bestRState: CubeState? = null
        var bestRMoves: List<CubeMove>? = null

        fun considerSolvedR(st: CubeState, moves: List<CubeMove>, qtm: Int) {
            val l2cIdx = encodeJointL2C(st, tableL2C_BL, CubeColor.B)
            if (l2cIdx < 0) return
            val total = qtm + tableL2C_BL.dist[l2cIdx]
            if (total < bestTotalQtm) {
                bestTotalQtm = total
                bestRState = st
                bestRMoves = moves
            }
        }

        val initOnR = countCentersOnFace(start, CubeFace.R, CubeColor.R)
        if (initOnR == 8) {
            considerSolvedR(start, emptyList(), 0)
        }
        var beam = listOf(RNode(start, emptyList(), 0, initOnR, barHeuristic(start, CubeColor.R, rblFaces)))

        for (depth in 1..maxDepth) {
            val next = ArrayList<RNode>(beam.size * 14)
            for (node in beam) {
                if (node.qtm >= bestTotalQtm) continue
                val lastMove = node.moves.lastOrNull()
                for (mv in FACE4_R_MOVES) {
                    if (mv.size == 1 && lastMove != null && mv[0].face == lastMove.face && mv[0].layer == lastMove.layer) {
                        continue
                    }
                    val nQtm = node.qtm + qtmCost(mv)
                    if (nQtm >= bestTotalQtm) continue
                    val st = node.state.applyMoves(mv)
                    val onR = countCentersOnFace(st, CubeFace.R, CubeColor.R)
                    if (onR == 8) {
                        considerSolvedR(st, node.moves + mv, nQtm)
                    } else {
                        next.add(RNode(st, node.moves + mv, nQtm, onR, barHeuristic(st, CubeColor.R, rblFaces)))
                    }
                }
            }
            if (bestRState != null && depth >= 4 && bestTotalQtm <= depth + 5) break
            if (next.isEmpty()) break
            val dedup = HashMap<Long, RNode>(next.size * 2)
            for (c in next) {
                val h = centerHash64(c.state)
                val prev = dedup[h]
                if (prev == null || c.qtm < prev.qtm) dedup[h] = c
            }
            beam = dedup.values.sortedBy { it.score }.take(beamWidth)
        }

        val rSt = bestRState ?: return null
        val out = ArrayList<CubeMove>(bestRMoves!!.size + 16)
        out.addAll(bestRMoves!!)
        val endSt = solveJointL2C(rSt, tableL2C_BL, CubeColor.B, out)
        return endSt to out
    }

    private fun solveBarBuildingCenters(start: CubeState): Pair<CubeState, List<CubeMove>> {
        val raw = ArrayList<CubeMove>(64)
        var cur = start

        // Face 1: U (bar-building beam, fallback to exact Dijkstra)
        val uBeam = solveSingleFaceCentersBeam(cur, CubeFace.U, CubeColor.U, FACE1_MOVES, CubeFace.entries, beamWidth = 48, maxDepth = 12)
        if (uBeam != null) {
            cur = uBeam.first
            raw.addAll(uBeam.second)
        } else {
            cur = solveCenterStage(cur, tableTU, CubeColor.U, raw)
            cur = solveCenterStage(cur, tableXU, CubeColor.U, raw)
        }

        // Face 2: D (preserving U 8/8)
        val dUnlocked = listOf(CubeFace.D, CubeFace.F, CubeFace.B, CubeFace.R, CubeFace.L)
        val dBeam = solveSingleFaceCentersBeam(
            cur, CubeFace.D, CubeColor.D, FACE2_MOVES, dUnlocked,
            beamWidth = 56, maxDepth = 14, requireEvenWingParity = false
        )
        if (dBeam != null) {
            cur = dBeam.first
            raw.addAll(dBeam.second)
        } else {
            cur = solveCenterStage(cur, tableTD, CubeColor.D, raw)
            cur = solveCenterStage(cur, tableXD, CubeColor.D, raw)
        }

        // Face 3: F (preserving U 8/8 and D 8/8 AND enforcing even 24-wing parity right before R+L2C,
        // because R+L2C and Freeslice are 100% wing-parity-invariant!)
        val fUnlocked = listOf(CubeFace.F, CubeFace.B, CubeFace.R, CubeFace.L)
        val fBeam = solveSingleFaceCentersBeam(
            cur, CubeFace.F, CubeColor.F, FACE3_MOVES, fUnlocked,
            beamWidth = 68, maxDepth = 15, requireEvenWingParity = true
        )
        if (fBeam != null) {
            cur = fBeam.first
            raw.addAll(fBeam.second)
        } else {
            cur = solveCenterStage(cur, tableTF, CubeColor.F, raw)
            cur = solveCenterStage(cur, tableXF, CubeColor.F, raw)
        }

        // Faces 4, 5, 6: R (adjacent to F) + Exact Optimal 4,900-State Joint L2C on adjacent (B, L)!
        val rAndL2C = solveFace4AndJointL2CBeam(cur, beamWidth = 68, maxDepth = 15)
        if (rAndL2C != null) {
            cur = rAndL2C.first
            raw.addAll(rAndL2C.second)
        } else {
            cur = solveCenterStage(cur, tableTR_UDF, CubeColor.R, raw)
            cur = solveCenterStage(cur, tableXR_UDF, CubeColor.R, raw)
            cur = solveJointL2C(cur, tableL2C_BL, CubeColor.B, raw)
        }
        return cur to raw
    }

    private fun countCompletedInUd5(state: CubeState): Int {
        var cnt = 0
        for (i in 0 until 8) if (isTredgePaired(state, i)) cnt++
        return cnt
    }

    private fun countCompletedInE5(state: CubeState): Int {
        var cnt = 0
        for (i in 8 until 12) if (isTredgePaired(state, i)) cnt++
        return cnt
    }

    private fun offsetStepMoves5(face: CubeFace, stepsCW: Int): List<CubeMove> =
        when (((stepsCW % 4) + 4) % 4) {
            0 -> emptyList()
            1 -> listOf(CubeMove.of(face, MoveLayer.INNER, 1))
            2 -> listOf(CubeMove.of(face, MoveLayer.INNER, 2))
            else -> listOf(CubeMove.of(face, MoveLayer.INNER, -1))
        }

    private fun deltaOff5(mv: CubeMove): Pair<Int, Int> = when (mv) {
        CubeMove.U_INNER -> 1 to 0
        CubeMove.U_INNER_PRIME -> 3 to 0
        CubeMove.U_INNER2 -> 2 to 0
        CubeMove.D_INNER -> 0 to 1
        CubeMove.D_INNER_PRIME -> 0 to 3
        CubeMove.D_INNER2 -> 0 to 2
        else -> 0 to 0
    }

    /**
     * True Freeslice Beam Search for the first 8 tredges on 5x5:
     * freely slices 2U/2D WITHOUT immediately restoring E-slice centers,
     * parking completed 3-piece tredges into unpaired U/D slots. Aligns 2U and 2D
     * centers back to (0, 0) once >= 8 U/D tredges are paired!
     */
    private fun solveTrueFreesliceTredges(
        start: CubeState,
        beamWidth: Int = 24,
        maxAlignedOut: Int = 6
    ): List<Pair<CubeState, List<CubeMove>>> {
        data class FNode5(
            val state: CubeState,
            val moves: List<CubeMove>,
            val qtm: Int,
            val offU: Int,
            val offD: Int,
            val udDone: Int,
            val totalDone: Int,
            val wings: Int
        ) {
            val rank: Double get() {
                val alignU = if (offU == 2) 2 else if (offU == 0) 0 else 1
                val alignD = if (offD == 2) 2 else if (offD == 0) 0 else 1
                return (qtm + alignU + alignD).toDouble() - 5.2 * wings.toDouble() - 2.4 * totalDone.toDouble() - 1.6 * udDone.toDouble()
            }
        }

        val aligned = ArrayList<Pair<CubeState, List<CubeMove>>>(maxAlignedOut * 2)
        val alignedHashes = HashSet<Long>()
        val eSlices = listOf(
            CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.U_INNER2,
            CubeMove.D_INNER, CubeMove.D_INNER_PRIME, CubeMove.D_INNER2
        )
        val uAlign = listOf(emptyList(), listOf(CubeMove.U), listOf(CubeMove.U_PRIME), listOf(CubeMove.U2))
        val dAlign = listOf(emptyList(), listOf(CubeMove.D), listOf(CubeMove.D_PRIME), listOf(CubeMove.D2))

        fun tryAlignAndAdd(node: FNode5) {
            val fix = offsetStepMoves5(CubeFace.U, -node.offU) + offsetStepMoves5(CubeFace.D, -node.offD)
            val st = node.state.applyMoves(fix)
            if (!areAllCentersSolved5(st)) return
            val h = wingHash64(st)
            if (alignedHashes.add(h)) {
                aligned.add(st to (node.moves + fix))
            }
        }

        var beam = listOf(
            FNode5(
                state = start,
                moves = emptyList(),
                qtm = 0,
                offU = 0,
                offD = 0,
                udDone = countCompletedInUd5(start),
                totalDone = 12 - countUnpairedTredges(start),
                wings = totalMatchedWings(start)
            )
        )

        var iter = 0
        while (beam.isNotEmpty() && iter++ < 30) {
            val nextRaw = ArrayList<FNode5>(beam.size * 10)
            for (node in beam) {
                if (node.udDone >= 8 || node.totalDone >= 8) {
                    tryAlignAndAdd(node)
                    if (node.totalDone == 12) continue
                }

                // 1. Direct E-slice turns (and E-flip + E-slice) that increase totalWings without hurting udDone
                var foundDirectSlice = false
                for (s in eSlices) {
                    val st = node.state.applyMove(s)
                    val nw = totalMatchedWings(st)
                    val nd = 12 - countUnpairedTredges(st)
                    if (nw > node.wings) {
                        foundDirectSlice = true
                        val (du, dd) = deltaOff5(s)
                        val nu = (node.offU + du) and 3
                        val nD = (node.offD + dd) and 3
                        val step = listOf(s)
                        nextRaw.add(
                            FNode5(st, node.moves + step, node.qtm + qtmCost(step), nu, nD, node.udDone, nd, nw)
                        )
                        // If that slice completed an E-tredge, immediately try parking it into U/D
                        if (countCompletedInE5(st) > 0 && node.udDone < 8) {
                            var parked = 0
                            pLoop@ for (isU in booleanArrayOf(s.face == CubeFace.U, s.face != CubeFace.U)) {
                                val swaps = if (isU) U_EDGE_SWAPS_5 else D_EDGE_SWAPS_5
                                val aligns = if (isU) uAlign else dAlign
                                for (al in aligns) {
                                    val stA = if (al.isEmpty()) st else st.applyMoves(al)
                                    for (sw in swaps) {
                                        val stP = stA.applyMoves(sw)
                                        val nUd = countCompletedInUd5(stP)
                                        if (nUd > node.udDone) {
                                            val pStep = step + al + sw
                                            nextRaw.add(
                                                FNode5(
                                                    stP, node.moves + pStep, node.qtm + qtmCost(pStep),
                                                    nu, nD, nUd, 12 - countUnpairedTredges(stP), totalMatchedWings(stP)
                                                )
                                            )
                                            if (++parked >= 3) break@pLoop
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 1B. In-place E-tredge flip (FR / FL) + slice only when no direct 1-slice match exists
                if (!foundDirectSlice) {
                    for (flip in listOf(FLIP_FR, FLIP_FL)) {
                        val stFlip = node.state.applyMoves(flip)
                        for (s in eSlices) {
                            val st2 = stFlip.applyMove(s)
                            val nw = totalMatchedWings(st2)
                            if (nw > node.wings) {
                                val step = flip + s
                                val (du, dd) = deltaOff5(s)
                                nextRaw.add(
                                    FNode5(
                                        st2, node.moves + step, node.qtm + qtmCost(step),
                                        (node.offU + du) and 3, (node.offD + dd) and 3,
                                        node.udDone, 12 - countUnpairedTredges(st2), nw
                                    )
                                )
                            }
                        }
                    }
                }

                // 2. If E already contains a completed tredge, park it directly into U/D
                if (countCompletedInE5(node.state) > 0 && node.udDone < 8) {
                    var parked = 0
                    for (isU in booleanArrayOf(true, false)) {
                        val swaps = if (isU) U_EDGE_SWAPS_5 else D_EDGE_SWAPS_5
                        val aligns = if (isU) uAlign else dAlign
                        for (al in aligns) {
                            val stA = if (al.isEmpty()) node.state else node.state.applyMoves(al)
                            for (sw in swaps) {
                                val stP = stA.applyMoves(sw)
                                val nUd = countCompletedInUd5(stP)
                                if (nUd > node.udDone) {
                                    val pStep = al + sw
                                    nextRaw.add(
                                        FNode5(
                                            stP, node.moves + pStep, node.qtm + qtmCost(pStep),
                                            node.offU, node.offD, nUd, 12 - countUnpairedTredges(stP), totalMatchedWings(stP)
                                        )
                                    )
                                    parked++
                                }
                            }
                        }
                    }
                    if (parked > 0) continue
                }

                // 3. Align U/D + swap an unpaired U/D tredge into E (preserving udDone) + slice to match wings
                if (node.udDone < 8) {
                    val stepCands = ArrayList<Pair<Double, FNode5>>(16)
                    for (isU in booleanArrayOf(true, false)) {
                        val aligns = if (isU) uAlign else dAlign
                        val swaps = if (isU) U_EDGE_SWAPS_5 else D_EDGE_SWAPS_5
                        val slices = if (isU) listOf(CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.U_INNER2, CubeMove.D_INNER, CubeMove.D_INNER_PRIME)
                                     else listOf(CubeMove.D_INNER, CubeMove.D_INNER_PRIME, CubeMove.D_INNER2, CubeMove.U_INNER, CubeMove.U_INNER_PRIME)
                        for (al in aligns) {
                            val stAl = if (al.isEmpty()) node.state else node.state.applyMoves(al)
                            for (sw in swaps) {
                                val stSw = stAl.applyMoves(sw)
                                if (countCompletedInUd5(stSw) < node.udDone) continue
                                for (s in slices) {
                                    val st2 = stSw.applyMove(s)
                                    val nw = totalMatchedWings(st2)
                                    if (nw > node.wings) {
                                        val step = al + sw + s
                                        val stepCost = qtmCost(step)
                                        val nDone = 12 - countUnpairedTredges(st2)
                                        val ratio = stepCost.toDouble() / (
                                            (nw - node.wings).toDouble() +
                                                0.4 * (nDone - node.totalDone).coerceAtLeast(0).toDouble()
                                            )
                                        val (du, dd) = deltaOff5(s)
                                        stepCands.add(
                                            ratio to FNode5(
                                                st2, node.moves + step, node.qtm + stepCost,
                                                (node.offU + du) and 3, (node.offD + dd) and 3,
                                                countCompletedInUd5(st2), nDone, nw
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (stepCands.isNotEmpty()) {
                        stepCands.sortBy { it.first }
                        for (i in 0 until stepCands.size.coerceAtMost(8)) {
                            nextRaw.add(stepCands[i].second)
                        }
                    }
                }
            }
            if (aligned.size >= maxAlignedOut * 3) break
            val bestByHash = HashMap<Long, FNode5>(nextRaw.size * 2)
            for (c in nextRaw) {
                val h = wingHash64(c.state) xor (c.offU.toLong() shl 52) xor (c.offD.toLong() shl 56)
                val prev = bestByHash[h]
                if (prev == null || c.qtm < prev.qtm) bestByHash[h] = c
            }
            beam = bestByHash.values.sortedBy { it.rank }.take(beamWidth)
        }

        return aligned.sortedBy { simplifyAndExpand(it.second).size }.take(maxAlignedOut)
    }

    private fun crossStageSimplify5(
        s1In: List<CubeMove>,
        s2In: List<CubeMove>,
        s3In: List<CubeMove>
    ): Triple<List<CubeMove>, List<CubeMove>, List<CubeMove>> {
        val s1 = s1In.toMutableList()
        val s2 = s2In.toMutableList()
        val s3 = s3In.toMutableList()
        fun cancelBoundary(left: MutableList<CubeMove>, right: MutableList<CubeMove>) {
            while (left.isNotEmpty() && right.isNotEmpty()) {
                val a = left.last()
                val b = right.first()
                if (a.face == b.face && a.layer == b.layer) {
                    val sum = (((a.quarterTurns + b.quarterTurns) % 4) + 4) % 4
                    left.removeAt(left.lastIndex)
                    right.removeAt(0)
                    if (sum != 0) {
                        val merged = CubeMove.of(a.face, a.layer, if (sum == 3) -1 else sum).expandToQuarterTurns()
                        left.addAll(merged)
                    }
                } else break
            }
        }
        cancelBoundary(s1, s2)
        cancelBoundary(s2, s3)
        return Triple(s1, s2, s3)
    }

    fun solve(state: CubeState): SolveResult {
        val t0 = System.nanoTime()
        if (state.size != SIZE) return SolveResult.Error(-1, "仅支持 5 阶魔方")

        // 1. Validate 6 distinct fixed centers
        val fixedCenters = CubeFace.entries.map { state.get(it, 2, 2) }
        if (fixedCenters.toSet().size != 6) {
            return SolveResult.Error(1, "6 个面的中心块颜色必须各不相同，请检查中心色")
        }

        // 2. Validate exact 25 stickers per color
        val counts = state.colorCounts()
        val mismatched = CubeColor.entries.filter { (counts[it] ?: 0) != 25 }
        if (mismatched.isNotEmpty()) {
            val detail = mismatched.joinToString("、") { "${it.displayName}${counts[it] ?: 0}/25" }
            return SolveResult.Error(1, "五阶每种颜色必须恰好 25 格，当前：$detail")
        }

        if (state.isSolved()) return SolveResult.AlreadySolved

        val colorMap = CubeFace.entries.associate { face ->
            state.get(face, 2, 2) to face.defaultCenter
        }
        val normalized = CubeState(state.facelets.map { colorMap.getValue(it) }, size = SIZE)

        val tCounts = HashMap<CubeColor, Int>()
        for ((f, r, c) in T_COORDS) {
            val col = normalized.get(f, r, c)
            tCounts[col] = (tCounts[col] ?: 0) + 1
        }
        if (CubeColor.entries.any { (tCounts[it] ?: 0) != 4 }) {
            return SolveResult.Error(1, "五阶十字中心块（T 中心）每种颜色必须恰好 4 格")
        }
        val xCounts = HashMap<CubeColor, Int>()
        for ((f, r, c) in X_COORDS) {
            val col = normalized.get(f, r, c)
            xCounts[col] = (xCounts[col] ?: 0) + 1
        }
        if (CubeColor.entries.any { (xCounts[it] ?: 0) != 4 }) {
            return SolveResult.Error(1, "五阶斜角中心块（X 中心）每种颜色必须恰好 4 格")
        }

        val seenWings = HashSet<WingKey>(24)
        for (t in TREDGES) {
            val k0 = wingKey(normalized, t.w0) ?: return SolveResult.Error(2, "五阶边棱块颜色组合异常")
            val k1 = wingKey(normalized, t.w1) ?: return SolveResult.Error(2, "五阶边棱块颜色组合异常")
            if (k0 !in SOLVED_WING_KEYS || !seenWings.add(k0) ||
                k1 !in SOLVED_WING_KEYS || !seenWings.add(k1)
            ) {
                return SolveResult.Error(2, "五阶 24 个边棱翼块未唯一匹配，请重点核对边棱颜色")
            }
        }

        StandardCubeSolver.warmup()
        when (val check3 = StandardCubeSolver.solveFacelets(toVirtual3x3FaceletString(normalized), targetHtm = 20, goodBudgetMs = 30L, fallbackBudgetMs = 80L)) {
            is StandardCubeSolver.RawResult.Error -> {
                return SolveResult.Error(check3.code, CubeSolver.translateError(check3.code))
            }
            else -> Unit
        }

        ensureInit()

        // Stage 1: Run BOTH bar-building (48/56/68/68) and interleaved centers on ALL 6 orientations
        val stage1Pool = ArrayList<Triple<CubeState, List<CubeMove>, Int>>(12)
        for (rot in SIX_ROTATIONS_5) {
            val rotState = conjugateState5(normalized, rot)
            val (_, barMoves) = solveBarBuildingCenters(rotState)
            val barUnmapped = unmapMoves5(barMoves, rot)
            val barAfter = normalized.applyMoves(barUnmapped)
            val barEffCost = simplifyAndExpand(barUnmapped).size + wingPermParity24(barAfter) * 19
            stage1Pool.add(Triple(barAfter, barUnmapped, barEffCost))

            val (_, intMoves) = solveInterleavedCenters(rotState)
            val intUnmapped = unmapMoves5(intMoves, rot)
            val intAfter = normalized.applyMoves(intUnmapped)
            val intEffCost = simplifyAndExpand(intUnmapped).size + wingPermParity24(intAfter) * 19
            stage1Pool.add(Triple(intAfter, intUnmapped, intEffCost))
        }

        val sortedStage1 = stage1Pool.sortedBy { it.third }
        val bestEffCost = sortedStage1.first().third
        val topCentersDedup = LinkedHashMap<Long, Pair<CubeState, List<CubeMove>>>()
        for ((afterSt, s1Moves, effCost) in sortedStage1) {
            if (topCentersDedup.isNotEmpty() && effCost > bestEffCost + 4) break
            topCentersDedup.putIfAbsent(wingHash64(afterSt), afterSt to s1Moves)
            if (topCentersDedup.size >= 2) break
        }
        val topCenters = topCentersDedup.values.toList()

        // Stage 2A: 3-axis True Freeslice on #1 center state (+ U/D Freeslice on #2 if close)
        data class S2Cand5(
            val endState: CubeState,
            val s1Moves: List<CubeMove>,
            val s2Moves: List<CubeMove>,
            val hadParity: Boolean
        )
        val stage2Candidates = ArrayList<S2Cand5>(18)
        val (primaryCenterSt, primaryS1Moves) = topCenters.first()
        for (axisRot in listOf(SIX_ROTATIONS_5[0], SIX_ROTATIONS_5[1], SIX_ROTATIONS_5[4])) {
            val rotCenterSt = conjugateState5(primaryCenterSt, axisRot)
            val freesliceAligned = solveTrueFreesliceTredges(rotCenterSt, beamWidth = 28, maxAlignedOut = 4)
            for ((_, prefixRotMoves) in freesliceAligned) {
                val prefixMoves = unmapMoves5(prefixRotMoves, axisRot)
                val alignedSt = primaryCenterSt.applyMoves(prefixMoves)
                if (countUnpairedTredges(alignedSt) == 0) {
                    stage2Candidates.add(S2Cand5(alignedSt, primaryS1Moves, prefixMoves, false))
                } else {
                    val tails = solveAllTredgesBeam(alignedSt, maxFinished = 2, beamWidth = 10)
                    for ((endSt, tailMoves, usedParity) in tails) {
                        stage2Candidates.add(S2Cand5(endSt, primaryS1Moves, prefixMoves + tailMoves, usedParity))
                    }
                }
            }
        }
        if (topCenters.size >= 2) {
            val (secondCenterSt, secondS1Moves) = topCenters[1]
            val freesliceAligned = solveTrueFreesliceTredges(secondCenterSt, beamWidth = 24, maxAlignedOut = 3)
            for ((alignedSt, prefixMoves) in freesliceAligned) {
                if (countUnpairedTredges(alignedSt) == 0) {
                    stage2Candidates.add(S2Cand5(alignedSt, secondS1Moves, prefixMoves, false))
                } else {
                    val tails = solveAllTredgesBeam(alignedSt, maxFinished = 2, beamWidth = 10)
                    for ((endSt, tailMoves, usedParity) in tails) {
                        stage2Candidates.add(S2Cand5(endSt, secondS1Moves, prefixMoves + tailMoves, usedParity))
                    }
                }
            }
        }
        // Always include classic beam fallback on #1 center state
        for ((endSt, tailMoves, usedParity) in solveAllTredgesBeam(primaryCenterSt, maxFinished = 2, beamWidth = 12)) {
            stage2Candidates.add(S2Cand5(endSt, primaryS1Moves, tailMoves, usedParity))
        }

        if (stage2Candidates.isEmpty()) {
            return SolveResult.Error(-1, "五阶棱块合并失败，请重试")
        }

        // Deduplicate & take top 5 lowest total (s1 + s2) QTM candidates
        val dedup = LinkedHashMap<Long, S2Cand5>()
        for (c in stage2Candidates.sortedBy { simplifyAndExpand(it.s1Moves).size + simplifyAndExpand(it.s2Moves).size }) {
            dedup.putIfAbsent(wingHash64(c.endState), c)
            if (dedup.size >= 5) break
        }

        // Stage 3: Solve virtual 3x3 with multi-candidate minimum-QTM selection across top 5 candidates
        var bestS1: List<CubeMove>? = null
        var bestS2: List<CubeMove>? = null
        var bestS3: List<CubeMove>? = null
        var bestHadParity = false
        var bestTotal = Int.MAX_VALUE

        for (cand in dedup.values) {
            val s3Raw = when (val res = StandardCubeSolver.solveFaceletsCandidates(
                toVirtual3x3FaceletString(cand.endState),
                maxCandidates = 24,
                budgetMs = 70L
            )) {
                StandardCubeSolver.MultiRawResult.AlreadySolved -> emptyList()
                is StandardCubeSolver.MultiRawResult.Success -> {
                    res.candidates.minByOrNull { simplifyAndExpand(it).size } ?: continue
                }
                is StandardCubeSolver.MultiRawResult.Error -> continue
            }
            val (s1c, s2c, s3c) = crossStageSimplify5(
                simplifyAndExpand(cand.s1Moves),
                simplifyAndExpand(cand.s2Moves),
                simplifyAndExpand(s3Raw)
            )
            val total = s1c.size + s2c.size + s3c.size
            if (total < bestTotal) {
                bestTotal = total
                bestS1 = s1c
                bestS2 = s2c
                bestS3 = s3c
                bestHadParity = cand.hadParity
            }
        }

        if (bestS1 == null || bestS2 == null || bestS3 == null) {
            return SolveResult.Error(-1, "五阶降阶后求解失败，请重试")
        }

        val s1 = bestS1
        val s2 = bestS2
        val s3 = bestS3
        val hadParity = bestHadParity

        val finalMoves = ArrayList<CubeMove>(s1.size + s2.size + s3.size)
        val stages = ArrayList<SolutionStage>(3)
        if (s1.isNotEmpty()) {
            val startIdx = finalMoves.size
            finalMoves.addAll(s1)
            stages.add(SolutionStage("中心还原", startIdx, finalMoves.size, StageKind.CENTERS))
        }
        if (s2.isNotEmpty()) {
            val startIdx = finalMoves.size
            finalMoves.addAll(s2)
            stages.add(SolutionStage("合并棱块", startIdx, finalMoves.size, StageKind.EDGES))
        }
        if (s3.isNotEmpty()) {
            val startIdx = finalMoves.size
            finalMoves.addAll(s3)
            val kind = if (hadParity) StageKind.REDUCED_PARITY else StageKind.REDUCED
            val title = if (hadParity) "降阶复原(含奇偶)" else "降阶复原"
            stages.add(SolutionStage(title, startIdx, finalMoves.size, kind))
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        if (finalMoves.isEmpty()) return SolveResult.AlreadySolved
        return SolveResult.Success(moves = finalMoves, elapsedMs = elapsedMs, stages = stages)
    }

    private fun isWingMatched(state: CubeState, ws: WingSlot, mid: WingSlot): Boolean =
        state.get(ws.s0.face, ws.s0.r, ws.s0.c) == state.get(mid.s0.face, mid.s0.r, mid.s0.c) &&
            state.get(ws.s1.face, ws.s1.r, ws.s1.c) == state.get(mid.s1.face, mid.s1.r, mid.s1.c)

    private fun matchedWingCount(state: CubeState, ti: Int): Int {
        val t = TREDGES[ti]
        var cnt = 0
        if (isWingMatched(state, t.w0, t.mid)) cnt++
        if (isWingMatched(state, t.w1, t.mid)) cnt++
        return cnt
    }

    private fun isTredgePaired(state: CubeState, ti: Int): Boolean = matchedWingCount(state, ti) == 2

    private fun totalMatchedWings(state: CubeState): Int {
        var total = 0
        for (ti in TREDGES.indices) total += matchedWingCount(state, ti)
        return total
    }

    private fun countUnpairedTredges(state: CubeState): Int =
        TREDGES.indices.count { !isTredgePaired(state, it) }

    /** Computes the chiral wing key matching a midge slot (either s0-s1 or flipped). */
    private fun targetWingKeyForMid(state: CubeState, mid: WingSlot): WingKey? {
        // Compute chirality using a solved edge orientation at the same slot?
        // Easier: the two valid wings sharing {c0, c1} have opposite chirality!
        val c0 = state.get(mid.s0.face, mid.s0.r, mid.s0.c)
        val c1 = state.get(mid.s1.face, mid.s1.r, mid.s1.c)
        val minC = if (c0.ordinal < c1.ordinal) c0 else c1
        val maxC = if (c0.ordinal < c1.ordinal) c1 else c0
        return SOLVED_WING_KEYS.firstOrNull { it.minColor == minC && it.maxColor == maxC }
    }

    private fun findWingsMatchingColors(state: CubeState, cA: CubeColor, cB: CubeColor): List<Pair<Int, Int>> {
        val out = ArrayList<Pair<Int, Int>>(2)
        for (ti in TREDGES.indices) {
            val t = TREDGES[ti]
            for (wi in 0..1) {
                val ws = if (wi == 0) t.w0 else t.w1
                val s0 = state.get(ws.s0.face, ws.s0.r, ws.s0.c)
                val s1 = state.get(ws.s1.face, ws.s1.r, ws.s1.c)
                if ((s0 == cA && s1 == cB) || (s0 == cB && s1 == cA)) {
                    out.add(ti to wi)
                }
            }
        }
        return out
    }

    private fun findBestFastSlicePairing(
        state: CubeState,
        curCompleted: Int,
        curMatchedWings: Int
    ): Pair<List<CubeMove>, List<CubeMove>>? {
        var bestSetup: List<CubeMove> = emptyList()
        var bestMacro: List<CubeMove>? = null
        var bestScore = Double.MAX_VALUE

        fun evalState(cur: CubeState, setup: List<CubeMove>) {
            val setupCost = qtmCost(setup)
            for (macro in FAST_SLICE_MACROS) {
                val after = cur.applyMoves(macro)
                val newCompleted = 12 - countUnpairedTredges(after)
                if (newCompleted < curCompleted) continue
                val newWings = totalMatchedWings(after)
                val deltaWings = newWings - curMatchedWings
                if (deltaWings > 0) {
                    val deltaCompleted = newCompleted - curCompleted
                    val gain = deltaWings.toDouble() + 0.35 * deltaCompleted.toDouble()
                    val score = (setupCost + qtmCost(macro)).toDouble() / gain
                    if (score < bestScore) {
                        bestScore = score
                        bestSetup = setup
                        bestMacro = macro
                    }
                }
            }
        }

        // Depth 0
        evalState(state, emptyList())
        if (bestMacro != null && bestScore <= 3.0) return bestSetup to bestMacro!!

        // Depth 1 (12 outer quarter turns)
        val level1 = ArrayList<Pair<CubeState, List<CubeMove>>>(12)
        for (m in OUTER_QUARTER) {
            val st1 = state.applyMove(m)
            val p1 = listOf(m)
            evalState(st1, p1)
            level1.add(st1 to p1)
        }
        if (bestMacro != null && bestScore <= 3.5) return bestSetup to bestMacro!!

        // Depth 2
        for ((st1, p1) in level1) {
            val prev = p1[0]
            for (m2 in OUTER_QUARTER) {
                if (m2.face == prev.face && m2.quarterTurns == -prev.quarterTurns) continue
                val st2 = st1.applyMove(m2)
                evalState(st2, listOf(prev, m2))
            }
        }
        return bestMacro?.let { bestSetup to it }
    }

    private fun solveAllTredges(start: CubeState, out: MutableList<CubeMove>): Pair<CubeState, Boolean>? {
        var cur = start
        var hadParity = false
        var guard = 0

        while (guard++ < 48) {
            val unpaired = TREDGES.indices.filter { !isTredgePaired(cur, it) }
            if (unpaired.isEmpty()) return cur to hadParity

            if (unpaired.size == 1) {
                val target = unpaired[0]
                val setup = bfsMoveSingleTredge(cur, target, TREDGE_UF) ?: return null
                out.addAll(setup)
                cur = cur.applyMoves(setup)
                out.addAll(EDGE_PARITY_UF)
                cur = cur.applyMoves(EDGE_PARITY_UF)
                hadParity = true
                continue
            }

            if (unpaired.size == 2) {
                val d1 = unpaired[0]
                val d2 = unpaired[1]
                val setup = bfsMovePairToExactFlFr(d1, d2) ?: return null
                out.addAll(setup)
                cur = cur.applyMoves(setup)
                val (seq, usedParity) = solveLastTwoTredgesAtFlFr(cur) ?: return null
                out.addAll(seq)
                cur = cur.applyMoves(seq)
                if (usedParity) hadParity = true
                continue
            }

            // Phase A (fast): try depth 0..2 outer setup + 5-QTM slice-replace-unslice macro
            // preserving all completed tredges and strictly increasing total matched wings.
            val curCompleted = 12 - unpaired.size
            val curWings = totalMatchedWings(cur)
            val fast = findBestFastSlicePairing(cur, curCompleted, curWings)
            if (fast != null) {
                out.addAll(fast.first)
                out.addAll(fast.second)
                cur = cur.applyMoves(fast.first).applyMoves(fast.second)
                continue
            }

            // Phase B (deterministic fallback): pick lowest-QTM (target, donor) insertion at FL
            var bestFallback: List<CubeMove>? = null
            var bestFallbackCost = Int.MAX_VALUE
            var fallbackTarget = -1
            for (cand in unpaired) {
                val mid = TREDGES[cand].mid
                val c0 = cur.get(mid.s0.face, mid.s0.r, mid.s0.c)
                val c1 = cur.get(mid.s1.face, mid.s1.r, mid.s1.c)
                val donors = findWingsMatchingColors(cur, c0, c1)
                    .map { it.first }
                    .distinct()
                    .filter { it != cand }
                for (donor in donors) {
                    val setup = bfsMovePairToExactFlFr(cand, donor) ?: continue
                    val moved = cur.applyMoves(setup)
                    val curMatches = matchedWingCount(moved, TREDGE_FL)
                    val seq = findInsertSequenceForFl(moved, curMatches) ?: continue
                    val full = setup + seq
                    val c = qtmCost(full)
                    if (c < bestFallbackCost) {
                        bestFallbackCost = c
                        bestFallback = full
                        fallbackTarget = cand
                    }
                }
            }
            if (bestFallback != null) {
                out.addAll(bestFallback)
                cur = cur.applyMoves(bestFallback)
                continue
            }

            // Rare case: every unpaired tredge has both matching wings on itself (swapped/flipped)
            val target = unpaired.first()
            val sac = unpaired.firstOrNull { it != target } ?: return null
            val setup = bfsMovePairToExactFlFr(target, sac) ?: return null
            out.addAll(setup)
            cur = cur.applyMoves(setup)
            out.addAll(MACRO_D)
            cur = cur.applyMoves(MACRO_D)
            check(fallbackTarget == -1)
        }
        return if (countUnpairedTredges(cur) == 0) cur to hadParity else null
    }

    private fun findInsertSequenceForFl(state: CubeState, curMatches: Int): List<CubeMove>? {
        val candidates = ArrayList<List<CubeMove>>(16)
        for (m in ALL_FLIP_INSERT_MACROS) candidates.add(m)
        for (m in ALL_FLIP_INSERT_MACROS) candidates.add(FLIP_FR + m)
        for (m in ALL_FLIP_INSERT_MACROS) candidates.add(FLIP_FL + m)
        for (m in ALL_FLIP_INSERT_MACROS) candidates.add(FLIP_FL + FLIP_FR + m)

        var best: List<CubeMove>? = null
        var bestCost = Int.MAX_VALUE
        for (seq in candidates) {
            val next = state.applyMoves(seq)
            if (matchedWingCount(next, TREDGE_FL) > curMatches) {
                val c = qtmCost(seq)
                if (c < bestCost) {
                    bestCost = c
                    best = seq
                }
            }
        }
        return best
    }

    /** Exact outer-move BFS placing d1 specifically at TREDGE_FL and d2 specifically at TREDGE_FR. */
    private fun bfsMovePairToExactFlFr(d1: Int, d2: Int): List<CubeMove>? {
        val start = (d1 * 2) * 24 + (d2 * 2)
        val visited = BooleanArray(24 * 24)
        val parent = IntArray(24 * 24) { -1 }
        val parentMove = IntArray(24 * 24) { -1 }
        val q = ArrayDeque<Int>()
        visited[start] = true
        q.add(start)

        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            val p1 = cur / 24
            val p2 = cur % 24
            if (p1 / 2 == TREDGE_FL && p2 / 2 == TREDGE_FR) {
                return reconstructOuterPath(cur, parent, parentMove)
            }
            for (mi in OUTER_QUARTER.indices) {
                val act = tredgeAction[mi]
                val np1 = findInv(act, p1)
                val np2 = findInv(act, p2)
                val nid = np1 * 24 + np2
                if (!visited[nid]) {
                    visited[nid] = true
                    parent[nid] = cur
                    parentMove[nid] = mi
                    q.add(nid)
                }
            }
        }
        return null
    }

    private fun findInv(act: IntArray, src: Int): Int {
        for (dst in act.indices) {
            if (act[dst] == src) return dst
        }
        error("Inverse not found for tredge action")
    }

    private fun bfsMoveSingleTredge(
        @Suppress("UNUSED_PARAMETER") state: CubeState,
        target: Int,
        goal: Int
    ): List<CubeMove>? {
        val start = target * 2
        val visited = BooleanArray(24)
        val parent = IntArray(24) { -1 }
        val parentMove = IntArray(24) { -1 }
        val q = ArrayDeque<Int>()
        visited[start] = true
        q.add(start)
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            if (cur / 2 == goal) {
                return reconstructOuterPath(cur, parent, parentMove)
            }
            for (mi in OUTER_QUARTER.indices) {
                val nid = findInv(tredgeAction[mi], cur)
                if (!visited[nid]) {
                    visited[nid] = true
                    parent[nid] = cur
                    parentMove[nid] = mi
                    q.add(nid)
                }
            }
        }
        return null
    }

    private fun reconstructOuterPath(end: Int, parent: IntArray, parentMove: IntArray): List<CubeMove> {
        val path = ArrayList<CubeMove>()
        var cur = end
        while (parent[cur] != -1) {
            path.add(OUTER_QUARTER[parentMove[cur]])
            cur = parent[cur]
        }
        path.reverse()
        return path
    }

    /** QTM-weighted Dijkstra solving the final 2 unpaired tredges sitting at FL and FR. */
    private fun solveLastTwoTredgesAtFlFr(start: CubeState): Pair<List<CubeMove>, Boolean>? {
        data class Node(val state: CubeState, val moves: List<CubeMove>, val qtm: Int, val usedParity: Boolean)

        fun signature(st: CubeState): String {
            val fl = TREDGES[TREDGE_FL]
            val fr = TREDGES[TREDGE_FR]
            return buildString(12) {
                for (ws in listOf(fl.w0, fl.mid, fl.w1, fr.w0, fr.mid, fr.w1)) {
                    append(st.get(ws.s0.face, ws.s0.r, ws.s0.c).faceChar)
                    append(st.get(ws.s1.face, ws.s1.r, ws.s1.c).faceChar)
                }
            }
        }

        val pq = java.util.PriorityQueue<Node>(compareBy { it.qtm })
        val bestCost = HashMap<String, Int>(512)
        val startSig = signature(start)
        pq.add(Node(start, emptyList(), 0, false))
        bestCost[startSig] = 0

        var explored = 0
        while (pq.isNotEmpty() && explored++ < 6000) {
            val node = pq.poll()!!
            val nodeSig = signature(node.state)
            if (node.qtm > (bestCost[nodeSig] ?: Int.MAX_VALUE)) continue
            if (isTredgePaired(node.state, TREDGE_FL) && isTredgePaired(node.state, TREDGE_FR)) {
                return node.moves to node.usedParity
            }
            for ((macro, isParity) in TWO_TREDGE_MACROS) {
                val nextState = node.state.applyMoves(macro)
                val sig = signature(nextState)
                val nCost = node.qtm + qtmCost(macro)
                if (nCost < (bestCost[sig] ?: Int.MAX_VALUE)) {
                    bestCost[sig] = nCost
                    pq.add(Node(nextState, node.moves + macro, nCost, node.usedParity || isParity))
                }
            }
        }
        return null
    }

    private fun toVirtual3x3FaceletString(state: CubeState): String {
        val sb = StringBuilder(54)
        for (face in CubeFace.entries) {
            // 3x3 row/col maps directly to 5x5 indices 0, 2, 4
            for (r in intArrayOf(0, 2, 4)) {
                for (c in intArrayOf(0, 2, 4)) {
                    sb.append(state.get(face, r, c).faceChar)
                }
            }
        }
        return sb.toString()
    }

    private fun simplifyAndExpand(moves: List<CubeMove>): List<CubeMove> {
        val simplified = ArrayList<CubeMove>(moves.size)
        val runCounts = LinkedHashMap<Pair<CubeFace, MoveLayer>, Int>()
        var runAxis = -1

        fun flushRun() {
            for ((key, rawSum) in runCounts) {
                val sum = ((rawSum % 4) + 4) % 4
                if (sum != 0) {
                    val qt = if (sum == 3) -1 else sum
                    simplified.add(CubeMove.of(key.first, key.second, qt))
                }
            }
            runCounts.clear()
            runAxis = -1
        }

        for (m in moves) {
            if (m.layer == MoveLayer.WIDE) {
                flushRun()
                if (simplified.isNotEmpty()) {
                    val prev = simplified.last()
                    if (prev.face == m.face && prev.layer == MoveLayer.WIDE) {
                        val sum = (((prev.quarterTurns + m.quarterTurns) % 4) + 4) % 4
                        simplified.removeAt(simplified.lastIndex)
                        if (sum != 0) {
                            simplified.add(CubeMove.of(m.face, MoveLayer.WIDE, if (sum == 3) -1 else sum))
                        }
                        continue
                    }
                }
                simplified.add(m)
                continue
            }
            val ax = axisOf(m.face)
            if (runAxis != -1 && ax != runAxis) {
                flushRun()
            }
            runAxis = ax
            val key = m.face to m.layer
            runCounts[key] = (runCounts[key] ?: 0) + m.quarterTurns
        }
        flushRun()
        return simplified.flatMap { it.expandToQuarterTurns() }
    }
}
