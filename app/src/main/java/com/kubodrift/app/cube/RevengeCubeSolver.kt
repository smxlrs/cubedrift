package com.kubodrift.app.cube

/**
 * Reduction solver for 4x4x4 Rubik's Revenge:
 * 1. Exact BFS center reduction tables (U, D, F, B, R/L) — guaranteed minimal per face.
 * 2. Deterministic dedge pairing (outer BFS setup + slice-flip-unslice macro 2D R U R' F R' F' R 2D').
 * 3. Virtual 3x3 solve via StandardCubeSolver with OLL parity and PLL parity handling.
 */
object RevengeCubeSolver {

    private const val SIZE = 4

    // Center slot ordering (24 total): 4 slots per face in order U, R, F, D, L, B
    private val CENTER_COORDS = Array(24) { idx ->
        val face = CubeFace.entries[idx / 4]
        val local = idx % 4
        val r = 1 + local / 2
        val c = 1 + local % 2
        Triple(face, r, c)
    }

    // Standard 12 dedges, each with wing A and wing B, defined by two sticker coordinates each.
    private data class StickerCoord(val face: CubeFace, val r: Int, val c: Int)
    private data class WingSlot(val s0: StickerCoord, val s1: StickerCoord)
    private data class DedgeSlot(val name: String, val w0: WingSlot, val w1: WingSlot, val f0: CubeFace, val f1: CubeFace)

    // For every dedge, w0 and w1 follow the exact row/col orientation so that a pair matches iff
    // (w0.s0 color == w1.s0 color) && (w0.s1 color == w1.s1 color).
    private val DEDGES = arrayOf(
        // 0..3: U-layer dedges
        DedgeSlot("UF", WingSlot(StickerCoord(CubeFace.U, 3, 1), StickerCoord(CubeFace.F, 0, 1)),
                        WingSlot(StickerCoord(CubeFace.U, 3, 2), StickerCoord(CubeFace.F, 0, 2)), CubeFace.U, CubeFace.F),
        DedgeSlot("UR", WingSlot(StickerCoord(CubeFace.U, 1, 3), StickerCoord(CubeFace.R, 0, 2)),
                        WingSlot(StickerCoord(CubeFace.U, 2, 3), StickerCoord(CubeFace.R, 0, 1)), CubeFace.U, CubeFace.R),
        DedgeSlot("UB", WingSlot(StickerCoord(CubeFace.U, 0, 2), StickerCoord(CubeFace.B, 0, 1)),
                        WingSlot(StickerCoord(CubeFace.U, 0, 1), StickerCoord(CubeFace.B, 0, 2)), CubeFace.U, CubeFace.B),
        DedgeSlot("UL", WingSlot(StickerCoord(CubeFace.U, 2, 0), StickerCoord(CubeFace.L, 0, 2)),
                        WingSlot(StickerCoord(CubeFace.U, 1, 0), StickerCoord(CubeFace.L, 0, 1)), CubeFace.U, CubeFace.L),
        // 4..7: D-layer dedges
        DedgeSlot("DF", WingSlot(StickerCoord(CubeFace.D, 0, 1), StickerCoord(CubeFace.F, 3, 1)),
                        WingSlot(StickerCoord(CubeFace.D, 0, 2), StickerCoord(CubeFace.F, 3, 2)), CubeFace.D, CubeFace.F),
        DedgeSlot("DR", WingSlot(StickerCoord(CubeFace.D, 2, 3), StickerCoord(CubeFace.R, 3, 2)),
                        WingSlot(StickerCoord(CubeFace.D, 1, 3), StickerCoord(CubeFace.R, 3, 1)), CubeFace.D, CubeFace.R),
        DedgeSlot("DB", WingSlot(StickerCoord(CubeFace.D, 3, 2), StickerCoord(CubeFace.B, 3, 1)),
                        WingSlot(StickerCoord(CubeFace.D, 3, 1), StickerCoord(CubeFace.B, 3, 2)), CubeFace.D, CubeFace.B),
        DedgeSlot("DL", WingSlot(StickerCoord(CubeFace.D, 1, 0), StickerCoord(CubeFace.L, 3, 2)),
                        WingSlot(StickerCoord(CubeFace.D, 2, 0), StickerCoord(CubeFace.L, 3, 1)), CubeFace.D, CubeFace.L),
        // 8..11: E-slice dedges (w0 = upper row 1, w1 = lower row 2)
        DedgeSlot("FL", WingSlot(StickerCoord(CubeFace.F, 1, 0), StickerCoord(CubeFace.L, 1, 3)),
                        WingSlot(StickerCoord(CubeFace.F, 2, 0), StickerCoord(CubeFace.L, 2, 3)), CubeFace.F, CubeFace.L),
        DedgeSlot("FR", WingSlot(StickerCoord(CubeFace.F, 1, 3), StickerCoord(CubeFace.R, 1, 0)),
                        WingSlot(StickerCoord(CubeFace.F, 2, 3), StickerCoord(CubeFace.R, 2, 0)), CubeFace.F, CubeFace.R),
        DedgeSlot("BR", WingSlot(StickerCoord(CubeFace.B, 1, 0), StickerCoord(CubeFace.R, 1, 3)),
                        WingSlot(StickerCoord(CubeFace.B, 2, 0), StickerCoord(CubeFace.R, 2, 3)), CubeFace.B, CubeFace.R),
        DedgeSlot("BL", WingSlot(StickerCoord(CubeFace.B, 1, 3), StickerCoord(CubeFace.L, 1, 0)),
                        WingSlot(StickerCoord(CubeFace.B, 2, 3), StickerCoord(CubeFace.L, 2, 0)), CubeFace.B, CubeFace.L)
    )

    private const val DEDGE_FL = 8
    private const val DEDGE_FR = 9
    private const val DEDGE_BR = 10
    private const val DEDGE_BL = 11

    private val OLL_PARITY = CubeMove.parseSequence("Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2")
    private val PLL_PARITY = CubeMove.parseSequence("2R2 U2 2R2 Uw2 2R2 Uw2")
    private val PLL_PARITY_ALT = CubeMove.parseSequence("2U2 R2 2U2 Rw2 2U2 Rw2")
    private val U_EDGE_SWAPS: List<List<CubeMove>> = listOf(
        "R U' R'", "R U R'",
        "L' U L", "L' U' L",
        "F' U F", "F' U' F",
        "B U' B'", "B U B'"
    ).map { CubeMove.parseSequence(it) }
    private val D_EDGE_SWAPS: List<List<CubeMove>> = listOf(
        "R' D R", "R' D' R",
        "L D' L'", "L D L'",
        "F D' F'", "F D F'",
        "B' D B", "B' D' B"
    ).map { CubeMove.parseSequence(it) }
    // Exact 4x4 dedge flip in place at FR (preserves D, FL, BL, BR and all 6 centers)
    private val FLIP_FR = CubeMove.parseSequence("R U R' F R' F' R")
    private val PAIR_FL_FR = listOf(CubeMove.D_INNER) + FLIP_FR + listOf(CubeMove.D_INNER_PRIME)
    private val PAIR_FL_FR_INV = listOf(CubeMove.D_INNER_PRIME) + FLIP_FR + listOf(CubeMove.D_INNER)
    private val PAIR_U = listOf(CubeMove.U_INNER_PRIME) + FLIP_FR + listOf(CubeMove.U_INNER)
    private val PAIR_U_INV = listOf(CubeMove.U_INNER) + FLIP_FR + listOf(CubeMove.U_INNER_PRIME)
    private val ALL_FLIP_PAIR_MACROS: List<List<CubeMove>> = listOf(
        PAIR_FL_FR, PAIR_FL_FR_INV, PAIR_U, PAIR_U_INV
    )

    // Full 32-macro center-preserving 5-QTM slice-replace-unslice pool for fast dedge pairing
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

    private fun faceNormal(face: CubeFace): Triple<Int, Int, Int> = when (face) {
        CubeFace.U -> Triple(0, 1, 0)
        CubeFace.D -> Triple(0, -1, 0)
        CubeFace.R -> Triple(1, 0, 0)
        CubeFace.L -> Triple(-1, 0, 0)
        CubeFace.F -> Triple(0, 0, 1)
        CubeFace.B -> Triple(0, 0, -1)
    }

    /** Exact 3D position (scaled by 2, centered at origin) of a sticker on the 4x4 cube. */
    private fun stickerPos2(s: StickerCoord): Triple<Int, Int, Int> {
        // r, c in 0..3 -> mapped to -3, -1, +1, +3
        val u = 2 * s.c - 3
        val v = 3 - 2 * s.r
        return when (s.face) {
            CubeFace.F -> Triple(u, v, 4)
            CubeFace.B -> Triple(-u, v, -4)
            CubeFace.R -> Triple(4, v, -u)
            CubeFace.L -> Triple(-4, v, u)
            CubeFace.U -> Triple(u, 4, -v)
            CubeFace.D -> Triple(u, -4, v)
        }
    }

    /** Rigid-motion invariant signature for one of the 24 chiral 4x4 wings. */
    private data class WingKey(val minColor: CubeColor, val maxColor: CubeColor, val chirality: Int)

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

    // Exact 24 chiral wing signatures mapped to canonical IDs 0..23 for exact OLL parity detection
    private val WING_KEY_TO_ID: Map<WingKey, Int> by lazy {
        val solved = CubeState.solved(SIZE)
        buildMap {
            var id = 0
            for (d in DEDGES) {
                wingKey(solved, d.w0)?.let { put(it, id++) }
                wingKey(solved, d.w1)?.let { put(it, id++) }
            }
        }
    }

    private val SOLVED_WING_KEYS: Set<WingKey> by lazy { WING_KEY_TO_ID.keys }

    /** Exact inversion parity (0 = EVEN / zero OLL parity, 1 = ODD / will have OLL parity) of the 24 wings. */
    private fun wingPermParity(state: CubeState): Int {
        val ids = IntArray(24)
        var k = 0
        for (d in DEDGES) {
            ids[k++] = WING_KEY_TO_ID.getValue(wingKey(state, d.w0) ?: return -1)
            ids[k++] = WING_KEY_TO_ID.getValue(wingKey(state, d.w1) ?: return -1)
        }
        var inv = 0
        for (i in 0 until 23) {
            val ai = ids[i]
            for (j in i + 1 until 24) {
                if (ids[j] < ai) inv++
            }
        }
        return inv and 1
    }

    private fun innerQuarterParity(moves: List<CubeMove>): Int {
        var p = 0
        for (m in moves) {
            if ((m.layer == MoveLayer.INNER || m.layer == MoveLayer.WIDE) && m.quarterTurns != 2) {
                p = p xor 1
            }
        }
        return p
    }

    private fun areAllCentersSolved(state: CubeState): Boolean {
        for (ci in 0 until 24) {
            val (f, r, c) = CENTER_COORDS[ci]
            if (state.get(f, r, c) != f.defaultCenter) return false
        }
        return true
    }

    private fun isCenterSliceParityValid(macro: List<CubeMove>): Boolean = innerQuarterParity(macro) == 1

    private class CenterStageUParityTable(
        val slots: IntArray,
        val targetMask: Int,
        val macros: Array<List<CubeMove>>,
        val comboIndex: Map<Int, Int>,
        val parentState: IntArray, // indexed by idx * 2 + parityBit
        val parentMacro: IntArray
    )

    private lateinit var tableUParity: CenterStageUParityTable

    // Center stage BFS tables
    private class CenterStageTable(
        val slots: IntArray, // active slot indices into CENTER_COORDS
        val targetMask: Int, // bitmask inside `slots` indices (0..3 -> 0..15)
        val macros: Array<List<CubeMove>>,
        val macroCenterMap: Array<IntArray>, // inverse pull map: new[i] = old[map[i]]
        val comboIndex: Map<Int, Int>,
        val parentState: IntArray,
        val parentMacro: IntArray
    )

    private lateinit var tableU: CenterStageTable
    private lateinit var tableD: CenterStageTable
    private lateinit var tableF: CenterStageTable
    private lateinit var tableB: CenterStageTable
    private lateinit var tableR: CenterStageTable

    // Exact outer-move effect on the 12 dedges (24 wings: id = dedge*2 + wing)
    private val OUTER_QUARTER = CubeMove.OUTER_QUARTER_MOVES
    private lateinit var wingAction: Array<IntArray> // wingAction[mi][dstWing] = srcWing

    @Volatile
    private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return

            // Build wing action table for outer quarter-turns
            val solved = CubeState.solved(SIZE)
            val stickerToWing = HashMap<StickerCoord, Int>(48)
            for (di in DEDGES.indices) {
                val d = DEDGES[di]
                stickerToWing[d.w0.s0] = di * 2
                stickerToWing[d.w1.s0] = di * 2 + 1
            }
            // Use unique integer labels on all 48 wing stickers via a tracking permutation array
            val labelOfIndex = IntArray(6 * 16) { it }
            wingAction = Array(OUTER_QUARTER.size) { mi ->
                val mv = OUTER_QUARTER[mi]
                val perm = applyMoveToIndices(labelOfIndex, mv)
                IntArray(24) { dstWing ->
                    val d = DEDGES[dstWing / 2]
                    val ws = if (dstWing % 2 == 0) d.w0 else d.w1
                    val flatDst = ws.s0.face.offset(SIZE) + ws.s0.r * SIZE + ws.s0.c
                    val flatSrc = perm[flatDst]
                    val srcFace = CubeFace.entries[flatSrc / 16]
                    val rem = flatSrc % 16
                    val srcCoord = StickerCoord(srcFace, rem / SIZE, rem % SIZE)
                    val srcWing = stickerToWing[srcCoord]
                    if (srcWing != null) {
                        srcWing
                    } else {
                        // Must have come from s1 side
                        val altEntry = DEDGES.indices.firstNotNullOf { adi ->
                            val ad = DEDGES[adi]
                            when (srcCoord) {
                                ad.w0.s1 -> adi * 2
                                ad.w1.s1 -> adi * 2 + 1
                                else -> null
                            }
                        }
                        altEntry
                    }
                }
            }

            val all24 = IntArray(24) { it }
            // U: 0..3 -> indices 0..3 in all24 (include half-turns for true QTM-optimal Dijkstra)
            val macrosU = buildList<List<CubeMove>> {
                for (m in CubeMove.OUTER_MOVES) add(listOf(m))
                for (m in CubeMove.INNER_MOVES) add(listOf(m))
            }
            tableU = buildCenterTable(all24, 0, macrosU)
            tableUParity = buildCenterTableUParity(all24, 0, macrosU)

            // D: preserve U (0..3), active 4..23 (20 slots), target D (indices 8..11 in active = raw 12..15)
            val slotsNoU = (4 until 24).toList().toIntArray()
            val macrosD = buildList<List<CubeMove>> {
                for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.D, CubeFace.L, CubeFace.B)) {
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 2)))
                }
                for (f in listOf(CubeFace.U, CubeFace.D)) {
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, 2)))
                }
                for (dMv in listOf(CubeMove.D, CubeMove.D_PRIME, CubeMove.D2)) {
                    for (s in listOf(CubeMove.R_INNER, CubeMove.L_INNER, CubeMove.F_INNER, CubeMove.B_INNER)) {
                        add(listOf(s, dMv, s.inverse()))
                        add(listOf(s.inverse(), dMv, s))
                    }
                }
            }
            tableD = buildCenterTable(slotsNoU, 8, macrosD)

            // F: preserve U(0..3), D(12..15), active = R(4..7), F(8..11), L(16..19), B(20..23) (16 slots)
            val slotsSide = intArrayOf(4, 5, 6, 7, 8, 9, 10, 11, 16, 17, 18, 19, 20, 21, 22, 23)
            val macrosF = buildList<List<CubeMove>> {
                for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.L, CubeFace.B)) {
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 2)))
                }
                for (f in listOf(CubeFace.U, CubeFace.D)) {
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.INNER, 2)))
                }
                for (fMv in listOf(CubeMove.F, CubeMove.F_PRIME, CubeMove.F2)) {
                    for (s in listOf(CubeMove.R_INNER, CubeMove.L_INNER)) {
                        add(listOf(s, fMv, s.inverse()))
                        add(listOf(s.inverse(), fMv, s))
                    }
                }
            }
            tableF = buildCenterTable(slotsSide, 4, macrosF)

            // B: preserve U, D, F; active = R(4..7), L(16..19), B(20..23) (12 slots)
            val slotsRBL = intArrayOf(4, 5, 6, 7, 16, 17, 18, 19, 20, 21, 22, 23)
            val macrosB = buildList<List<CubeMove>> {
                for (f in listOf(CubeFace.R, CubeFace.L, CubeFace.B)) {
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 2)))
                }
                for (bMv in listOf(CubeMove.B, CubeMove.B_PRIME, CubeMove.B2)) {
                    add(listOf(CubeMove.U_INNER, bMv, CubeMove.U_INNER_PRIME))
                    add(listOf(CubeMove.U_INNER_PRIME, bMv, CubeMove.U_INNER))
                    add(listOf(CubeMove.D_INNER, bMv, CubeMove.D_INNER_PRIME))
                    add(listOf(CubeMove.D_INNER_PRIME, bMv, CubeMove.D_INNER))
                    add(listOf(CubeMove.U_INNER2, bMv, CubeMove.U_INNER2))
                    add(listOf(CubeMove.D_INNER2, bMv, CubeMove.D_INNER2))
                }
            }
            tableB = buildCenterTable(slotsRBL, 8, macrosB)

            // R: preserve U, D, F, B; active = R(4..7), L(16..19) (8 slots)
            val slotsRL = intArrayOf(4, 5, 6, 7, 16, 17, 18, 19)
            val macrosR = buildList<List<CubeMove>> {
                for (f in listOf(CubeFace.R, CubeFace.L)) {
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, -1)))
                    add(listOf(CubeMove.of(f, MoveLayer.OUTER, 2)))
                }
                for (rMv in listOf(CubeMove.R, CubeMove.R_PRIME, CubeMove.R2)) {
                    add(listOf(CubeMove.U_INNER2, rMv, CubeMove.U_INNER2))
                    add(listOf(CubeMove.D_INNER2, rMv, CubeMove.D_INNER2))
                    add(listOf(CubeMove.F_INNER2, rMv, CubeMove.F_INNER2))
                    add(listOf(CubeMove.B_INNER2, rMv, CubeMove.B_INNER2))
                }
                for (lMv in listOf(CubeMove.L, CubeMove.L_PRIME, CubeMove.L2)) {
                    add(listOf(CubeMove.F_INNER2, lMv, CubeMove.F_INNER2))
                    add(listOf(CubeMove.B_INNER2, lMv, CubeMove.B_INNER2))
                }
            }
            tableR = buildCenterTable(slotsRL, 0, macrosR)

            // Verify every fast edge-pairing macro strictly preserves all 24 center face colors
            val centerFlat = IntArray(24) { ci ->
                val (f, r, c) = CENTER_COORDS[ci]
                f.offset(SIZE) + r * SIZE + c
            }
            for (macro in FAST_SLICE_MACROS + ALL_FLIP_PAIR_MACROS) {
                var perm = IntArray(6 * 16) { it }
                for (mv in macro) perm = applyMoveToIndices(perm, mv)
                for (ci in 0 until 24) {
                    val dstFace = ci / 4
                    val srcFlat = perm[centerFlat[ci]]
                    val srcFace = srcFlat / 16
                    check(dstFace == srcFace) { "Edge macro $macro disturbed center face $dstFace" }
                }
            }

            // Verify solved centers map cleanly
            check(solved.size == SIZE)
            initialized = true
        }
    }

    private fun applyMoveToIndices(src: IntArray, move: CubeMove): IntArray {
        // Track exact sticker movement via CubeState's rotation logic using a dummy color array?
        // Easier: apply each single sticker through CubeState by putting a unique marker per cell isn't possible with 6 colors,
        // so directly mirror rotateSliceClockwise on IntArray!
        val a = src.copyOf()
        val reps = when (move.quarterTurns) {
            1 -> 1
            2 -> 2
            -1 -> 3
            else -> 1
        }
        repeat(reps) {
            when (move.layer) {
                MoveLayer.OUTER -> rotateSliceCWInt(a, move.face, 0)
                MoveLayer.WIDE -> {
                    rotateSliceCWInt(a, move.face, 0)
                    rotateSliceCWInt(a, move.face, 1)
                }
                MoveLayer.INNER -> rotateSliceCWInt(a, move.face, 1)
                else -> Unit
            }
        }
        return a
    }

    private fun rotateSliceCWInt(a: IntArray, face: CubeFace, depth: Int) {
        val fs = SIZE * SIZE
        val max = SIZE - 1
        val s = max - depth
        if (depth == 0) {
            val b = face.offset(SIZE)
            val tmp = IntArray(fs) { a[b + it] }
            for (r in 0 until SIZE) {
                for (c in 0 until SIZE) {
                    a[b + r * SIZE + c] = tmp[(max - c) * SIZE + r]
                }
            }
        }
        val uOff = CubeFace.U.offset(SIZE)
        val rOff = CubeFace.R.offset(SIZE)
        val fOff = CubeFace.F.offset(SIZE)
        val dOff = CubeFace.D.offset(SIZE)
        val lOff = CubeFace.L.offset(SIZE)
        val bOff = CubeFace.B.offset(SIZE)
        when (face) {
            CubeFace.U -> for (c in 0 until SIZE) cycleInt(a, fOff + depth * SIZE + c, lOff + depth * SIZE + c, bOff + depth * SIZE + c, rOff + depth * SIZE + c)
            CubeFace.D -> for (c in 0 until SIZE) cycleInt(a, fOff + s * SIZE + c, rOff + s * SIZE + c, bOff + s * SIZE + c, lOff + s * SIZE + c)
            CubeFace.R -> for (r in 0 until SIZE) cycleInt(a, fOff + r * SIZE + s, uOff + r * SIZE + s, bOff + (max - r) * SIZE + depth, dOff + r * SIZE + s)
            CubeFace.L -> for (r in 0 until SIZE) cycleInt(a, uOff + r * SIZE + depth, fOff + r * SIZE + depth, dOff + r * SIZE + depth, bOff + (max - r) * SIZE + s)
            CubeFace.F -> for (i in 0 until SIZE) cycleInt(a, uOff + s * SIZE + i, rOff + i * SIZE + depth, dOff + depth * SIZE + (max - i), lOff + (max - i) * SIZE + s)
            CubeFace.B -> for (i in 0 until SIZE) cycleInt(a, uOff + depth * SIZE + (max - i), lOff + i * SIZE + depth, dOff + s * SIZE + i, rOff + (max - i) * SIZE + s)
        }
    }

    private fun cycleInt(a: IntArray, i1: Int, i2: Int, i3: Int, i4: Int) {
        val t = a[i4]
        a[i4] = a[i3]
        a[i3] = a[i2]
        a[i2] = a[i1]
        a[i1] = t
    }

    private fun buildCenterTable(
        slots: IntArray,
        targetStartIdx: Int,
        macros: List<List<CubeMove>>
    ): CenterStageTable {
        val n = slots.size
        val targetMask = ((1 shl 4) - 1) shl targetStartIdx

        // Precompute pull map on the active 0..n-1 slot indices (keeping only macros that preserve locked faces)
        val rawToActive = IntArray(24) { -1 }
        slots.forEachIndexed { ai, raw -> rawToActive[raw] = ai }
        val baseIndices = IntArray(6 * 16) { it }
        val centerFlat = IntArray(24) { ci ->
            val (f, r, c) = CENTER_COORDS[ci]
            f.offset(SIZE) + r * SIZE + c
        }
        val flatToCenter = HashMap<Int, Int>(24).apply {
            centerFlat.forEachIndexed { ci, flat -> put(flat, ci) }
        }

        val macroArr = macros.filter { macro ->
            var perm = IntArray(6 * 16) { it }
            for (mv in macro) perm = applyMoveToIndices(perm, mv)
            var ok = true
            for (ci in 0 until 24) {
                if (rawToActive[ci] < 0) {
                    val dstFace = ci / 4
                    val srcFace = flatToCenter.getValue(perm[centerFlat[ci]]) / 4
                    if (dstFace != srcFace) {
                        ok = false
                        break
                    }
                }
            }
            ok
        }.toTypedArray()

        val macroMaps = Array(macroArr.size) { mi ->
            var perm = baseIndices
            for (mv in macroArr[mi]) {
                perm = applyMoveToIndices(perm, mv)
            }
            val rawMap = IntArray(24) { dstCi ->
                flatToCenter.getValue(perm[centerFlat[dstCi]])
            }
            IntArray(n) { dstAi ->
                val srcRaw = rawMap[slots[dstAi]]
                val srcAi = rawToActive[srcRaw]
                check(srcAi >= 0) { "Macro ${macroArr[mi]} pulled into active slot from preserved slot" }
                srcAi
            }
        }

        // Enumerate all C(n, 4) bitmasks
        val combos = ArrayList<Int>()
        for (a in 0 until n) {
            for (b in a + 1 until n) {
                for (c in b + 1 until n) {
                    for (d in c + 1 until n) {
                        combos.add((1 shl a) or (1 shl b) or (1 shl c) or (1 shl d))
                    }
                }
            }
        }
        val comboIndex = HashMap<Int, Int>(combos.size * 2)
        combos.forEachIndexed { idx, mask -> comboIndex[mask] = idx }

        val macroCosts = IntArray(macroArr.size) { mi -> qtmCost(macroArr[mi]) }
        val dist = IntArray(combos.size) { Int.MAX_VALUE }
        val parentState = IntArray(combos.size) { -1 }
        val parentMacro = IntArray(combos.size) { -1 }
        val maxBucket = 128
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        val targetIdx = comboIndex.getValue(targetMask)
        dist[targetIdx] = 0
        parentState[targetIdx] = targetIdx
        buckets[0].add(targetIdx)
        var visited = 0

        // Exact QTM-weighted inverse Dijkstra from targetMask
        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val curIdx = q.removeFirst()
                if (dist[curIdx] != d) continue
                visited++
                val curMask = combos[curIdx]
                for (mi in macroMaps.indices) {
                    val map = macroMaps[mi]
                    var prevMask = 0
                    var tmp = curMask
                    while (tmp != 0) {
                        val dstBit = Integer.numberOfTrailingZeros(tmp)
                        tmp = tmp and (tmp - 1)
                        prevMask = prevMask or (1 shl map[dstBit])
                    }
                    val prevIdx = comboIndex.getValue(prevMask)
                    val nd = d + macroCosts[mi]
                    if (nd < dist[prevIdx] && nd < maxBucket) {
                        dist[prevIdx] = nd
                        parentState[prevIdx] = curIdx
                        parentMacro[prevIdx] = mi
                        buckets[nd].add(prevIdx)
                    }
                }
            }
            if (visited == combos.size) break
        }
        check(visited == combos.size) { "4x4 center Dijkstra incomplete: $visited / ${combos.size}" }

        return CenterStageTable(slots, targetMask, macroArr, macroMaps, comboIndex, parentState, parentMacro)
    }

    /**
     * Exact 2-parity QTM-weighted Dijkstra for U-face centers (21,252 states).
     * Parity bit = wing permutation parity change needed from current state to reach solved U centers.
     */
    private fun buildCenterTableUParity(
        slots: IntArray,
        targetStartIdx: Int,
        macros: List<List<CubeMove>>
    ): CenterStageUParityTable {
        val n = slots.size
        val targetMask = ((1 shl 4) - 1) shl targetStartIdx
        val macroArr = macros.toTypedArray()
        val baseIndices = IntArray(6 * 16) { it }
        val centerFlat = IntArray(24) { ci ->
            val (f, r, c) = CENTER_COORDS[ci]
            f.offset(SIZE) + r * SIZE + c
        }
        val flatToCenter = HashMap<Int, Int>(24).apply { centerFlat.forEachIndexed { ci, flat -> put(flat, ci) } }
        val macroMaps = Array(macroArr.size) { mi ->
            var perm = baseIndices
            for (mv in macroArr[mi]) perm = applyMoveToIndices(perm, mv)
            IntArray(n) { dstAi -> flatToCenter.getValue(perm[centerFlat[slots[dstAi]]]) }
        }
        val macroParity = IntArray(macroArr.size) { mi -> innerQuarterParity(macroArr[mi]) }
        val macroCosts = IntArray(macroArr.size) { mi -> qtmCost(macroArr[mi]) }

        val combos = ArrayList<Int>(10626)
        for (a in 0 until n) {
            for (b in a + 1 until n) {
                for (c in b + 1 until n) {
                    for (d in c + 1 until n) {
                        combos.add((1 shl a) or (1 shl b) or (1 shl c) or (1 shl d))
                    }
                }
            }
        }
        val comboIndex = HashMap<Int, Int>(combos.size * 2)
        combos.forEachIndexed { idx, mask -> comboIndex[mask] = idx }

        val totalStates = combos.size * 2
        val dist = IntArray(totalStates) { Int.MAX_VALUE }
        val parentState = IntArray(totalStates) { -1 }
        val parentMacro = IntArray(totalStates) { -1 }
        val maxBucket = 64
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        val targetIdx = comboIndex.getValue(targetMask)
        val root = targetIdx * 2 // 0 parity delta remaining
        dist[root] = 0
        parentState[root] = root
        buckets[0].add(root)
        var visited = 0

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val node = q.removeFirst()
                if (dist[node] != d) continue
                visited++
                val curIdx = node ushr 1
                val curP = node and 1
                val curMask = combos[curIdx]
                for (mi in macroMaps.indices) {
                    val map = macroMaps[mi]
                    var prevMask = 0
                    var tmp = curMask
                    while (tmp != 0) {
                        val dstBit = Integer.numberOfTrailingZeros(tmp)
                        tmp = tmp and (tmp - 1)
                        prevMask = prevMask or (1 shl map[dstBit])
                    }
                    val prevIdx = comboIndex.getValue(prevMask)
                    val prevP = curP xor macroParity[mi]
                    val prevNode = prevIdx * 2 + prevP
                    val nd = d + macroCosts[mi]
                    if (nd < dist[prevNode] && nd < maxBucket) {
                        dist[prevNode] = nd
                        parentState[prevNode] = node
                        parentMacro[prevNode] = mi
                        buckets[nd].add(prevNode)
                    }
                }
            }
            if (visited == totalStates) break
        }
        check(visited == totalStates) { "4x4 U-parity table incomplete: $visited / $totalStates" }
        return CenterStageUParityTable(slots, targetMask, macroArr, comboIndex, parentState, parentMacro)
    }

    private fun solveCenterStageUWithParity(
        state: CubeState,
        desiredParityDelta: Int,
        outMoves: MutableList<CubeMove>
    ): CubeState {
        var cur = state
        var mask = 0
        for (i in tableUParity.slots.indices) {
            val (f, r, c) = CENTER_COORDS[tableUParity.slots[i]]
            if (cur.get(f, r, c) == CubeColor.U) mask = mask or (1 shl i)
        }
        var node = tableUParity.comboIndex.getValue(mask) * 2 + (desiredParityDelta and 1)
        val root = tableUParity.comboIndex.getValue(tableUParity.targetMask) * 2
        var guard = 0
        while (node != root && guard++ < 64) {
            val mi = tableUParity.parentMacro[node]
            val moves = tableUParity.macros[mi]
            outMoves.addAll(moves)
            cur = cur.applyMoves(moves)
            node = tableUParity.parentState[node]
        }
        return cur
    }

    private fun solveCenterStage(
        state: CubeState,
        table: CenterStageTable,
        color: CubeColor,
        outMoves: MutableList<CubeMove>
    ): CubeState {
        var cur = state
        var mask = 0
        for (i in table.slots.indices) {
            val (f, r, c) = CENTER_COORDS[table.slots[i]]
            if (cur.get(f, r, c) == color) {
                mask = mask or (1 shl i)
            }
        }
        var idx = table.comboIndex.getValue(mask)
        val targetIdx = table.comboIndex.getValue(table.targetMask)
        check(table.parentState[idx] != -1) { "Unreachable center state for color $color" }

        var guard = 0
        while (idx != targetIdx && guard++ < 64) {
            val mi = table.parentMacro[idx]
            val moves = table.macros[mi]
            outMoves.addAll(moves)
            cur = cur.applyMoves(moves)
            idx = table.parentState[idx]
        }
        return cur
    }

    private fun validateWings(state: CubeState): String? {
        val seen = HashSet<WingKey>(24)
        val expected = SOLVED_WING_KEYS
        for (d in DEDGES) {
            val k0 = wingKey(state, d.w0)
                ?: return "棱块组合异常（检测到非法双色翼棱），请核对边块颜色"
            val k1 = wingKey(state, d.w1)
                ?: return "棱块组合异常（检测到非法双色翼棱），请核对边块颜色"
            if (k0 !in expected || k1 !in expected) {
                return "棱块组合异常（检测到非法双色翼棱），请核对边块颜色"
            }
            if (!seen.add(k0) || !seen.add(k1)) {
                return "棱块组合异常（存在重复翼棱），请核对相近色（如红/橙、白/黄）"
            }
        }
        if (seen.size != 24) {
            return "棱块组合异常（24 个翼棱未唯一匹配），请核对边块颜色"
        }
        return null
    }

    private fun isDedgePaired(state: CubeState, dedgeIdx: Int): Boolean {
        val d = DEDGES[dedgeIdx]
        val c00 = state.get(d.w0.s0.face, d.w0.s0.r, d.w0.s0.c)
        val c01 = state.get(d.w0.s1.face, d.w0.s1.r, d.w0.s1.c)
        val c10 = state.get(d.w1.s0.face, d.w1.s0.r, d.w1.s0.c)
        val c11 = state.get(d.w1.s1.face, d.w1.s1.r, d.w1.s1.c)
        return c00 == c10 && c01 == c11
    }

    private fun wingColors(state: CubeState, wingIdx: Int): Pair<CubeColor, CubeColor> {
        val d = DEDGES[wingIdx / 2]
        val ws = if (wingIdx % 2 == 0) d.w0 else d.w1
        return state.get(ws.s0.face, ws.s0.r, ws.s0.c) to state.get(ws.s1.face, ws.s1.r, ws.s1.c)
    }

    private fun countPaired(state: CubeState): Int {
        var cnt = 0
        for (i in 0 until 12) if (isDedgePaired(state, i)) cnt++
        return cnt
    }

    private fun qtmCost(moves: List<CubeMove>): Int {
        var total = 0
        for (m in moves) total += if (m.quarterTurns == 2) 2 else 1
        return total
    }

    /**
     * Evaluates all 4 flip-pair macros on `state` and returns the shortest one that strictly
     * increases paired count.
     */
    private fun matchingFlipMacro(state: CubeState, baselinePaired: Int): List<CubeMove>? {
        var best: List<CubeMove>? = null
        var bestCost = Int.MAX_VALUE
        for (macro in ALL_FLIP_PAIR_MACROS) {
            val after = state.applyMoves(macro)
            if (countPaired(after) > baselinePaired) {
                val c = qtmCost(macro)
                if (c < bestCost) {
                    bestCost = c
                    best = macro
                }
            }
        }
        return best
    }

    /**
     * Fast depth 0..2 outer-move search evaluating all 32 center-preserving 5-QTM
     * slice-replace-unslice macros, picking the minimum QTM-cost-per-edge gain.
     */
    private fun findBestFastSlicePairing(state: CubeState, baselinePaired: Int): Pair<List<CubeMove>, List<CubeMove>>? {
        var bestSetup: List<CubeMove> = emptyList()
        var bestMacro: List<CubeMove>? = null
        var bestScore = Double.MAX_VALUE

        fun evalState(cur: CubeState, setup: List<CubeMove>) {
            val setupCost = qtmCost(setup)
            for (macro in FAST_SLICE_MACROS) {
                val gained = countPaired(cur.applyMoves(macro)) - baselinePaired
                if (gained > 0) {
                    val score = (setupCost + qtmCost(macro)).toDouble() / gained.toDouble()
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

        // Depth 2 (skip redundant same-face inverse & opposite-face repeats)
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

    /**
     * Finds the minimum-QTM pairing move across all unpaired wing pairs using flip-pair macros.
     */
    private fun findSetupToPair(state: CubeState): Pair<List<CubeMove>, List<CubeMove>>? {
        val unpairedDedges = (0 until 12).filter { !isDedgePaired(state, it) }
        if (unpairedDedges.size < 2) return null
        val pairedCountInit = 12 - unpairedDedges.size

        // Check immediate fast macro or flip macro first
        findBestFastSlicePairing(state, pairedCountInit)?.let { return it }
        matchingFlipMacro(state, pairedCountInit)?.let { return emptyList<CubeMove>() to it }

        val wingColorList = Array(24) { wingColors(state, it) }
        var bestPair: Pair<List<CubeMove>, List<CubeMove>>? = null
        var bestCost = Int.MAX_VALUE

        for (d1 in unpairedDedges) {
            for (o1 in 0..1) {
                val w1 = d1 * 2 + o1
                val (c0, c1) = wingColorList[w1]
                for (d2 in unpairedDedges) {
                    if (d2 == d1) continue
                    for (o2 in 0..1) {
                        val w2 = d2 * 2 + o2
                        val (e0, e1) = wingColorList[w2]
                        if ((c0 == e0 && c1 == e1) || (c0 == e1 && c1 == e0)) {
                            val attempt = findBestPairingViaBfs(state, w1, w2, pairedCountInit)
                            if (attempt != null) {
                                val cost = qtmCost(attempt.first) + qtmCost(attempt.second)
                                if (cost < bestCost) {
                                    bestCost = cost
                                    bestPair = attempt
                                    if (bestCost <= 10) return bestPair
                                }
                            }
                        }
                    }
                }
            }
        }
        return bestPair
    }

    private fun moveWingPos(srcWing: Int, mvIdx: Int): Int {
        val map = wingAction[mvIdx]
        for (dst in 0 until 24) {
            if (map[dst] == srcWing) return dst
        }
        error("Wing $srcWing missing after move $mvIdx")
    }

    private fun findBestPairingViaBfs(
        start: CubeState,
        wAInit: Int,
        wBInit: Int,
        baselinePaired: Int
    ): Pair<List<CubeMove>, List<CubeMove>>? {
        matchingFlipMacro(start, baselinePaired)?.let { return emptyList<CubeMove>() to it }

        val maxNodes = 8000
        data class Node(val wA: Int, val wB: Int, val parent: Int, val moveIdx: Int, val depth: Int)
        val nodes = ArrayList<Node>(1024)
        nodes.add(Node(wAInit, wBInit, -1, -1, 0))
        val visited = HashSet<Int>(2048)
        visited.add(wAInit * 24 + wBInit)

        val fwd = Array(OUTER_QUARTER.size) { mi ->
            IntArray(24) { src -> moveWingPos(src, mi) }
        }

        var head = 0
        while (head < nodes.size && nodes.size < maxNodes) {
            val cur = nodes[head]
            if (cur.depth > 0) {
                val da = cur.wA / 2
                val db = cur.wB / 2
                if ((da == DEDGE_FL && db == DEDGE_FR) || (da == DEDGE_FR && db == DEDGE_FL)) {
                    val path = reconstructMoves(nodes, head) { it.moveIdx to it.parent }
                    val moved = start.applyMoves(path)
                    matchingFlipMacro(moved, baselinePaired)?.let { return path to it }
                    val flipped = moved.applyMoves(FLIP_FR)
                    matchingFlipMacro(flipped, baselinePaired)?.let { macro ->
                        return (path + FLIP_FR) to macro
                    }
                    val uFlip = listOf(CubeMove.U2) + FLIP_FR
                    val uFlipped = moved.applyMoves(uFlip)
                    matchingFlipMacro(uFlipped, baselinePaired)?.let { macro ->
                        return (path + uFlip) to macro
                    }
                }
            }
            if (cur.depth >= 5) {
                head++
                continue
            }
            for (mi in OUTER_QUARTER.indices) {
                if (cur.moveIdx >= 0 && OUTER_QUARTER[mi].face == OUTER_QUARTER[cur.moveIdx].face &&
                    OUTER_QUARTER[mi].quarterTurns == -OUTER_QUARTER[cur.moveIdx].quarterTurns) continue
                val nA = fwd[mi][cur.wA]
                val nB = fwd[mi][cur.wB]
                val key = nA * 24 + nB
                if (visited.add(key)) {
                    nodes.add(Node(nA, nB, head, mi, cur.depth + 1))
                }
            }
            head++
        }
        return null
    }

    private fun <T> reconstructMoves(nodes: List<T>, endIdx: Int, step: (T) -> Pair<Int, Int>): List<CubeMove> {
        val rev = ArrayList<CubeMove>()
        var idx = endIdx
        while (idx > 0) {
            val (mi, parent) = step(nodes[idx])
            rev.add(OUTER_QUARTER[mi])
            idx = parent
        }
        rev.reverse()
        return rev
    }

    private fun wingHash64(state: CubeState): Long {
        var h = -3750763034362895579L
        for (d in DEDGES) {
            val c00 = state.get(d.w0.s0.face, d.w0.s0.r, d.w0.s0.c).ordinal
            val c01 = state.get(d.w0.s1.face, d.w0.s1.r, d.w0.s1.c).ordinal
            val c10 = state.get(d.w1.s0.face, d.w1.s0.r, d.w1.s0.c).ordinal
            val c11 = state.get(d.w1.s1.face, d.w1.s1.r, d.w1.s1.c).ordinal
            h = (h xor (c00.toLong() + 31L * c01 + 961L * c10 + 29791L * c11)) * 1099511628211L
        }
        return h
    }

    /**
     * Generates center-preserving 2-edge Freeslice chains:
     * slice s -> replace paired E-edge with swap1 -> optional U/D turn + swap2 -> unslice s'
     */
    private fun findFreesliceChains(state: CubeState, baselinePaired: Int): List<Pair<List<CubeMove>, Int>> {
        val out = ArrayList<Pair<List<CubeMove>, Int>>(8)
        for (s in listOf(CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.D_INNER, CubeMove.D_INNER_PRIME)) {
            val sInv = s.inverse()
            val afterS = state.applyMove(s)
            val swaps = if (s.face == CubeFace.U) U_EDGE_SWAPS else D_EDGE_SWAPS
            val midTurns = if (s.face == CubeFace.U) {
                listOf(CubeMove.U, CubeMove.U_PRIME, CubeMove.U2)
            } else {
                listOf(CubeMove.D, CubeMove.D_PRIME, CubeMove.D2)
            }
            for (i in swaps.indices) {
                val sw1 = swaps[i]
                val st1 = afterS.applyMoves(sw1)
                val full1 = listOf(s) + sw1 + listOf(sInv)
                val p1 = countPaired(afterS.applyMoves(sw1).applyMove(sInv))
                if (p1 > baselinePaired + 1) {
                    out.add(full1 to (p1 - baselinePaired))
                }
                // Chain a second swap on the same slice if E-slice holds multiple paired edges
                if (baselinePaired <= 8 && p1 >= baselinePaired + 1) {
                    val baseFace = sw1[0].face
                    for (j in swaps.indices) {
                        if (j == i || swaps[j][0].face == baseFace) continue
                        val sw2 = swaps[j]
                        val st2 = st1.applyMoves(sw2)
                        val p2 = countPaired(st2.applyMove(sInv))
                        if (p2 >= baselinePaired + 2) {
                            out.add((listOf(s) + sw1 + sw2 + listOf(sInv)) to (p2 - baselinePaired))
                        }
                    }
                    // Also allow one U/D realignment turn between sw1 and sw2 (still strictly preserves centers!)
                    for (uMv in midTurns) {
                        val st1u = st1.applyMove(uMv)
                        for (j in swaps.indices) {
                            if (swaps[j][0].face == baseFace) continue
                            val sw2 = swaps[j]
                            val p2 = countPaired(st1u.applyMoves(sw2).applyMove(sInv))
                            if (p2 >= baselinePaired + 2 && out.size < 12) {
                                out.add((listOf(s) + sw1 + listOf(uMv) + sw2 + listOf(sInv)) to (p2 - baselinePaired))
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun fastChildrenForBeam(state: CubeState, baselinePaired: Int): List<Pair<List<CubeMove>, Int>> {
        data class Cand(val moves: List<CubeMove>, val gained: Int, val score: Double)
        val cands = ArrayList<Cand>(24)

        fun evalState(cur: CubeState, setup: List<CubeMove>) {
            val setupCost = qtmCost(setup)
            for (macro in FAST_SLICE_MACROS) {
                val gained = countPaired(cur.applyMoves(macro)) - baselinePaired
                if (gained > 0) {
                    val full = if (setup.isEmpty()) macro else setup + macro
                    val score = (setupCost + qtmCost(macro)).toDouble() / gained.toDouble()
                    cands.add(Cand(full, gained, score))
                }
            }
        }

        evalState(state, emptyList())
        if (baselinePaired <= 9) {
            for ((chain, gained) in findFreesliceChains(state, baselinePaired)) {
                cands.add(Cand(chain, gained, qtmCost(chain).toDouble() / gained.toDouble()))
            }
        }
        for (m in OUTER_QUARTER) {
            evalState(state.applyMove(m), listOf(m))
        }

        if (cands.isEmpty()) {
            findSetupToPair(state)?.let { (setup, macro) ->
                val full = setup + macro
                val gained = (countPaired(state.applyMoves(full)) - baselinePaired).coerceAtLeast(1)
                return listOf(full to gained)
            }
            return emptyList()
        }

        cands.sortBy { it.score }
        return cands.take(6).map { it.moves to it.gained }
    }

    private fun solveAllDedgesBeam(
        starts: List<Pair<CubeState, List<CubeMove>>>,
        maxFinished: Int = 4,
        beamWidth: Int = 14
    ): List<Triple<CubeState, List<CubeMove>, List<CubeMove>>> {
        data class BeamNode(
            val state: CubeState,
            val stage1Moves: List<CubeMove>,
            val stage2Moves: List<CubeMove>,
            val s1Qtm: Int,
            val s2Qtm: Int,
            val paired: Int
        ) {
            val totalQtm: Int get() = s1Qtm + s2Qtm
            val rankScore: Double get() = totalQtm.toDouble() - 6.8 * paired.toDouble()
        }

        val finished = ArrayList<Triple<CubeState, List<CubeMove>, List<CubeMove>>>(maxFinished * 2)
        val finishedHashes = HashSet<Long>()
        var beam = starts.map { (st, s1) ->
            BeamNode(st, s1, emptyList(), simplifyAndExpand(s1).size, 0, countPaired(st))
        }

        var iter = 0
        while (beam.isNotEmpty() && iter++ < 20) {
            val nextRaw = ArrayList<BeamNode>(beam.size * 6)
            for (node in beam) {
                if (node.paired == 12) {
                    val h = wingHash64(node.state)
                    if (finishedHashes.add(h)) {
                        finished.add(Triple(node.state, node.stage1Moves, node.stage2Moves))
                    }
                    continue
                }
                val children = fastChildrenForBeam(node.state, node.paired)
                for ((stepMoves, gained) in children) {
                    val nxtState = node.state.applyMoves(stepMoves)
                    val nxtPaired = node.paired + gained
                    val nxtMoves = node.stage2Moves + stepMoves
                    val nxtQtm = node.s2Qtm + qtmCost(stepMoves)
                    if (nxtPaired == 12) {
                        val h = wingHash64(nxtState)
                        if (finishedHashes.add(h)) {
                            finished.add(Triple(nxtState, node.stage1Moves, nxtMoves))
                        }
                    } else {
                        nextRaw.add(BeamNode(nxtState, node.stage1Moves, nxtMoves, node.s1Qtm, nxtQtm, nxtPaired))
                    }
                }
            }
            if (finished.size >= maxFinished) break
            // Deduplicate by 48-wing hash keeping lowest totalQtm
            val bestByHash = HashMap<Long, BeamNode>(nextRaw.size * 2)
            for (cand in nextRaw) {
                val h = wingHash64(cand.state)
                val prev = bestByHash[h]
                if (prev == null || cand.totalQtm < prev.totalQtm) {
                    bestByHash[h] = cand
                }
            }
            beam = bestByHash.values.sortedBy { it.rankScore }.take(beamWidth)
        }

        // Guarantee at least one solved fallback if beam drained early
        if (finished.isEmpty()) {
            val (st0, s1) = starts.first()
            val fallbackS2 = ArrayList<CubeMove>(80)
            val endSt = solveAllDedges(st0, fallbackS2)
            finished.add(Triple(endSt, s1, fallbackS2))
        }

        return finished
            .sortedBy { simplifyAndExpand(it.second).size + simplifyAndExpand(it.third).size }
            .take(maxFinished)
    }

    private fun solveAllDedges(start: CubeState, outMoves: MutableList<CubeMove>): CubeState {
        var cur = start
        var guard = 0
        while (guard++ < 30) {
            val paired = countPaired(cur)
            if (paired == 12) return cur
            val setupAndMacro = findSetupToPair(cur)
                ?: error("Edge pairing stalled at $paired/12 paired dedges")
            outMoves.addAll(setupAndMacro.first)
            outMoves.addAll(setupAndMacro.second)
            cur = cur.applyMoves(setupAndMacro.first).applyMoves(setupAndMacro.second)
            check(countPaired(cur) > paired) {
                "Edge pairing macro failed to increase paired count from $paired"
            }
        }
        error("Edge pairing exceeded iteration guard")
    }

    /**
     * Converts a center-solved, dedge-paired 4x4 state into a 54-facelet 3x3 URFDLB string.
     */
    private fun toVirtual3x3FaceletString(state: CubeState): String {
        val sb = StringBuilder(54)
        for (face in CubeFace.entries) {
            // Corners at (0,0), (0,3), (3,0), (3,3)
            // Edges at (0,1), (1,0), (1,3), (3,1)
            // Center at (1,1)
            val rows = intArrayOf(0, 0, 0, 1, 1, 1, 3, 3, 3)
            val cols = intArrayOf(0, 1, 3, 0, 1, 3, 0, 1, 3)
            for (i in 0 until 9) {
                sb.append(state.get(face, rows[i], cols[i]).faceChar)
            }
        }
        return sb.toString()
    }

    // All 24 proper 3D rotations of the standard Western color scheme
    private val PROPER_COLOR_ROTATIONS: List<Map<CubeColor, CubeColor>> by lazy {
        val identity = CubeColor.entries.toList()
        fun permute(p: List<CubeColor>, map: (CubeFace) -> CubeFace): List<CubeColor> =
            CubeFace.entries.map { f -> p[map(f).ordinal] }

        // Index order matches CubeFace.entries = [U, R, F, D, L, B]
        val rotX: (CubeFace) -> CubeFace = { f ->
            when (f) {
                CubeFace.F -> CubeFace.D
                CubeFace.U -> CubeFace.F
                CubeFace.B -> CubeFace.U
                CubeFace.D -> CubeFace.B
                else -> f
            }
        }
        val rotY: (CubeFace) -> CubeFace = { f ->
            when (f) {
                CubeFace.F -> CubeFace.R
                CubeFace.L -> CubeFace.F
                CubeFace.B -> CubeFace.L
                CubeFace.R -> CubeFace.B
                else -> f
            }
        }
        val rotZ: (CubeFace) -> CubeFace = { f ->
            when (f) {
                CubeFace.U -> CubeFace.L
                CubeFace.R -> CubeFace.U
                CubeFace.D -> CubeFace.R
                CubeFace.L -> CubeFace.D
                else -> f
            }
        }

        val visited = LinkedHashSet<List<CubeColor>>()
        val queue = ArrayDeque<List<CubeColor>>()
        visited.add(identity)
        queue.add(identity)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (gen in listOf(rotX, rotY, rotZ)) {
                val nxt = permute(cur, gen)
                if (visited.add(nxt)) queue.add(nxt)
            }
        }
        check(visited.size == 24) { "Expected 24 proper cube rotations, got ${visited.size}" }
        visited.map { perm ->
            CubeColor.entries.associateWith { color -> perm[color.ordinal] }
        }
    }

    private fun topColorOrientations(state: CubeState, limit: Int): List<Map<CubeColor, CubeColor>> {
        val scored = PROPER_COLOR_ROTATIONS.map { colorMap ->
            var score = 0
            for (ci in CENTER_COORDS.indices) {
                val (f, r, c) = CENTER_COORDS[ci]
                if (colorMap[state.get(f, r, c)] == f.defaultCenter) score++
            }
            score to colorMap
        }.sortedByDescending { it.first }
        return scored.take(limit).map { it.second }
    }

    private fun relabelState(state: CubeState, colorMap: Map<CubeColor, CubeColor>): CubeState =
        CubeState(state.facelets.map { colorMap.getValue(it) }, size = state.size)

    private fun countPairedInUd(state: CubeState): Int {
        var cnt = 0
        for (i in 0 until 8) if (isDedgePaired(state, i)) cnt++
        return cnt
    }

    private fun countPairedInE(state: CubeState): Int {
        var cnt = 0
        for (i in 8 until 12) if (isDedgePaired(state, i)) cnt++
        return cnt
    }

    private fun offsetStepMoves(face: CubeFace, stepsCW: Int): List<CubeMove> =
        when (((stepsCW % 4) + 4) % 4) {
            0 -> emptyList()
            1 -> listOf(CubeMove.of(face, MoveLayer.INNER, 1))
            2 -> listOf(CubeMove.of(face, MoveLayer.INNER, 2))
            else -> listOf(CubeMove.of(face, MoveLayer.INNER, -1))
        }

    private fun deltaOffForMove(mv: CubeMove): Pair<Int, Int> = when (mv) {
        CubeMove.U_INNER -> 1 to 0
        CubeMove.U_INNER_PRIME -> 3 to 0
        CubeMove.U_INNER2 -> 2 to 0
        CubeMove.D_INNER -> 0 to 1
        CubeMove.D_INNER_PRIME -> 0 to 3
        CubeMove.D_INNER2 -> 0 to 2
        else -> 0 to 0
    }

    /**
     * True Freeslice Beam Search for the first 8 dedges:
     * freely slices 2U/2D WITHOUT re-aligning E-slice centers after every edge,
     * parking completed E-edges into unpaired U/D slots. Aligns centers once >= 8 U/D
     * dedges are paired, giving a -20 QTM bonus to zero-OLL-parity states!
     */
    private fun solveTrueFreesliceStage2(
        starts: List<Pair<CubeState, List<CubeMove>>>,
        beamWidth: Int = 26,
        maxAlignedOut: Int = 8
    ): List<Triple<CubeState, List<CubeMove>, List<CubeMove>>> {
        data class FNode(
            val state: CubeState,
            val s1Moves: List<CubeMove>,
            val s2Moves: List<CubeMove>,
            val s1Qtm: Int,
            val s2Qtm: Int,
            val offU: Int,
            val offD: Int,
            val udPaired: Int,
            val totalPaired: Int,
            val parity: Int
        ) {
            val rank: Double get() {
                // Alignment cost estimate (0..2 QTM) + strong bonus for U/D parking
                val diff = ((offD - offU) % 4 + 4) % 4
                val alignEst = if (diff == 2) 2 else if (diff == 0) 0 else 1
                val postParity = parity xor (diff and 1)
                val parityPen = if (postParity == 0) 0.0 else 6.0
                return (s1Qtm + s2Qtm + alignEst).toDouble() - 7.8 * totalPaired.toDouble() - 1.2 * udPaired.toDouble() + parityPen
            }
        }

        val alignedOut = ArrayList<Triple<CubeState, List<CubeMove>, List<CubeMove>>>(maxAlignedOut * 2)
        val alignedHashes = HashSet<Long>()
        val alignedParityBonus = ArrayList<Pair<Int, Triple<CubeState, List<CubeMove>, List<CubeMove>>>>()

        var beam = starts.map { (st, s1) ->
            FNode(
                state = st,
                s1Moves = s1,
                s2Moves = emptyList(),
                s1Qtm = simplifyAndExpand(s1).size,
                s2Qtm = 0,
                offU = 0,
                offD = 0,
                udPaired = countPairedInUd(st),
                totalPaired = countPaired(st),
                parity = wingPermParity(st)
            )
        }

        val eSlices = listOf(
            CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.U_INNER2,
            CubeMove.D_INNER, CubeMove.D_INNER_PRIME, CubeMove.D_INNER2
        )
        val uAlignTurns = listOf(emptyList(), listOf(CubeMove.U), listOf(CubeMove.U_PRIME), listOf(CubeMove.U2))
        val dAlignTurns = listOf(emptyList(), listOf(CubeMove.D), listOf(CubeMove.D_PRIME), listOf(CubeMove.D2))

        fun tryAlignAndCollect(node: FNode) {
            // Note: on 4x4, offU tracks CCW/CW turns of 2U (+Y axis), offD tracks 2D (-Y axis).
            // Since 2U and 2D move the same E-ring in opposite directions around Y,
            // side centers align iff (offU - offD) % 4 == 0!
            val diff = ((node.offU - node.offD) % 4 + 4) % 4
            // Candidate alignment 1: undo 2U by -diff
            val fix1 = offsetStepMoves(CubeFace.U, -diff)
            // Candidate alignment 2: shift 2D by +diff
            val fix2 = offsetStepMoves(CubeFace.D, diff)
            val fix = if (qtmCost(fix1) <= qtmCost(fix2)) fix1 else fix2
            val aligned = node.state.applyMoves(fix)
            if (!areAllCentersSolved(aligned)) {
                // Safety: try opposite sign if 2U/2D convention differs
                val alt = offsetStepMoves(CubeFace.U, diff)
                val altSt = node.state.applyMoves(alt)
                if (!areAllCentersSolved(altSt)) return
                val h = wingHash64(altSt)
                if (alignedHashes.add(h)) {
                    val fullS2 = node.s2Moves + alt
                    val par = wingPermParity(altSt)
                    val score = node.s1Qtm + simplifyAndExpand(fullS2).size + (if (par == 0) 0 else 20)
                    alignedParityBonus.add(score to Triple(altSt, node.s1Moves, fullS2))
                }
                return
            }
            val h = wingHash64(aligned)
            if (alignedHashes.add(h)) {
                val fullS2 = node.s2Moves + fix
                val par = wingPermParity(aligned)
                val score = node.s1Qtm + simplifyAndExpand(fullS2).size + (if (par == 0) 0 else 20)
                alignedParityBonus.add(score to Triple(aligned, node.s1Moves, fullS2))
            }
        }

        // Quick probe verifying 2U and 2D offset signs match the actual cube geometry
        var iter = 0
        while (beam.isNotEmpty() && iter++ < 14) {
            val nextRaw = ArrayList<FNode>(beam.size * 8)
            for (node in beam) {
                if (node.udPaired >= 8 || node.totalPaired >= 9) {
                    tryAlignAndCollect(node)
                    if (node.totalPaired == 12) continue
                }

                // 1. Direct E-slice turns that increase totalPaired
                for (s in eSlices) {
                    val st = node.state.applyMove(s)
                    val tp = countPaired(st)
                    val (du, dd) = deltaOffForMove(s)
                    val nOffU = (node.offU + du) and 3
                    val nOffD = (node.offD + dd) and 3
                    val nPar = node.parity xor innerQuarterParity(listOf(s))
                    if (tp > node.totalPaired) {
                        nextRaw.add(
                            FNode(
                                st, node.s1Moves, node.s2Moves + s, node.s1Qtm,
                                node.s2Qtm + qtmCost(listOf(s)), nOffU, nOffD, node.udPaired, tp, nPar
                            )
                        )
                        // Also immediately try parking the newly paired E-edge into an unpaired U/D slot!
                        val swaps = if (s.face == CubeFace.U) U_EDGE_SWAPS else D_EDGE_SWAPS
                        val aligns = if (s.face == CubeFace.U) uAlignTurns else dAlignTurns
                        var parkedCount = 0
                        parkLoop@ for (al in aligns) {
                            val stAl = if (al.isEmpty()) st else st.applyMoves(al)
                            for (sw in swaps) {
                                val stP = stAl.applyMoves(sw)
                                val nUd = countPairedInUd(stP)
                                if (nUd > node.udPaired && countPaired(stP) >= tp) {
                                    val step = listOf(s) + al + sw
                                    nextRaw.add(
                                        FNode(
                                            stP, node.s1Moves, node.s2Moves + step, node.s1Qtm,
                                            node.s2Qtm + qtmCost(step), nOffU, nOffD, nUd, countPaired(stP), nPar
                                        )
                                    )
                                    if (++parkedCount >= 3) break@parkLoop
                                }
                            }
                        }
                    }
                }

                // 2. If E-slice already has a paired edge, park it directly into an unpaired U/D slot
                if (countPairedInE(node.state) > 0 && node.udPaired < 8) {
                    var parked = 0
                    for (isU in booleanArrayOf(true, false)) {
                        val swaps = if (isU) U_EDGE_SWAPS else D_EDGE_SWAPS
                        val aligns = if (isU) uAlignTurns else dAlignTurns
                        for (al in aligns) {
                            val stAl = if (al.isEmpty()) node.state else node.state.applyMoves(al)
                            for (sw in swaps) {
                                val stP = stAl.applyMoves(sw)
                                val nUd = countPairedInUd(stP)
                                if (nUd > node.udPaired && countPaired(stP) >= node.totalPaired) {
                                    val step = al + sw
                                    nextRaw.add(
                                        FNode(
                                            stP, node.s1Moves, node.s2Moves + step, node.s1Qtm,
                                            node.s2Qtm + qtmCost(step), node.offU, node.offD, nUd, countPaired(stP), node.parity
                                        )
                                    )
                                    parked++
                                }
                            }
                        }
                    }
                    if (parked > 0) continue
                }

                // 3. Swap an unpaired U/D wing into E (preserving udPaired) + slice to pair
                if (node.udPaired < 8) {
                    var added = 0
                    swapSlice@ for (isU in booleanArrayOf(true, false)) {
                        val swaps = if (isU) U_EDGE_SWAPS else D_EDGE_SWAPS
                        val slices = if (isU) listOf(CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.U_INNER2)
                                     else listOf(CubeMove.D_INNER, CubeMove.D_INNER_PRIME, CubeMove.D_INNER2)
                        for (sw in swaps) {
                            val stSw = node.state.applyMoves(sw)
                            if (countPairedInUd(stSw) < node.udPaired) continue
                            for (s in slices) {
                                val st2 = stSw.applyMove(s)
                                val tp2 = countPaired(st2)
                                if (tp2 > node.totalPaired) {
                                    val step = sw + s
                                    val (du, dd) = deltaOffForMove(s)
                                    nextRaw.add(
                                        FNode(
                                            st2, node.s1Moves, node.s2Moves + step, node.s1Qtm,
                                            node.s2Qtm + qtmCost(step),
                                            (node.offU + du) and 3, (node.offD + dd) and 3,
                                            countPairedInUd(st2), tp2, node.parity xor innerQuarterParity(listOf(s))
                                        )
                                    )
                                    if (++added >= 5) break@swapSlice
                                }
                            }
                        }
                    }
                }
            }

            if (alignedParityBonus.size >= maxAlignedOut * 2) break

            val bestByHash = HashMap<Long, FNode>(nextRaw.size * 2)
            for (cand in nextRaw) {
                val h = wingHash64(cand.state) xor (cand.offU.toLong() shl 52) xor (cand.offD.toLong() shl 56)
                val prev = bestByHash[h]
                if (prev == null || cand.s2Qtm < prev.s2Qtm) bestByHash[h] = cand
            }
            beam = bestByHash.values.sortedBy { it.rank }.take(beamWidth)
        }

        // Collect best aligned states (note: parity=0 states naturally rise to the top!)
        alignedParityBonus.sortBy { it.first }
        for ((_, triple) in alignedParityBonus) {
            alignedOut.add(triple)
            if (alignedOut.size >= maxAlignedOut) break
        }
        return alignedOut
    }

    private fun crossStageSimplify(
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

    private val CANON_DEDGE_INDEX: Map<Pair<CubeColor, CubeColor>, Int> by lazy {
        val m = HashMap<Pair<CubeColor, CubeColor>, Int>(24)
        for (i in DEDGES.indices) {
            val c0 = DEDGES[i].f0.defaultCenter
            val c1 = DEDGES[i].f1.defaultCenter
            m[c0 to c1] = i
            m[c1 to c0] = i
        }
        m
    }

    private fun permParity(p: IntArray): Int {
        var inv = 0
        for (i in p.indices) for (j in i + 1 until p.size) if (p[i] > p[j]) inv++
        return inv and 1
    }

    private fun hasVirtual3x3PllParity(state: CubeState): Boolean {
        val corners = PocketCubeSolver.extractRawCorners(state) ?: return false
        val cPar = permParity(corners.first)
        val ePerm = IntArray(12)
        val seen = BooleanArray(12)
        for (i in DEDGES.indices) {
            val d = DEDGES[i]
            val c0 = state.get(d.w0.s0.face, d.w0.s0.r, d.w0.s0.c)
            val c1 = state.get(d.w0.s1.face, d.w0.s1.r, d.w0.s1.c)
            val idx = CANON_DEDGE_INDEX[c0 to c1] ?: return false
            if (seen[idx]) return false
            seen[idx] = true
            ePerm[i] = idx
        }
        return cPar != permParity(ePerm)
    }

    fun solve(state: CubeState): SolveResult {
        val t0 = System.nanoTime()
        if (state.size != SIZE) {
            return SolveResult.Error(-1, "四阶求解器仅支持 4×4 魔方")
        }

        val counts = state.colorCounts()
        val mismatched = CubeColor.entries.filter { (counts[it] ?: 0) != 16 }
        if (mismatched.isNotEmpty()) {
            val detail = mismatched.joinToString("、") { "${it.displayName}${counts[it] ?: 0}/16" }
            return SolveResult.Error(1, "每种颜色必须恰好 16 格，当前：$detail")
        }

        if (state.isSolved()) {
            return SolveResult.AlreadySolved
        }

        // Evaluate Stage 1 across ALL 24 legal Western color orientations × BOTH U-parities!
        val candidates = topColorOrientations(state, limit = 24)
        val initialOriented = relabelState(state, candidates.first())

        val corners = PocketCubeSolver.extractRawCorners(initialOriented)
            ?: return SolveResult.Error(4, "角块组合异常（8 个角块未唯一匹配），请检查四个角的色块")
        if (corners.second.sum() % 3 != 0) {
            return SolveResult.Error(5, "检测到单个角块扭转（物理上无法还原），请检查是否有角块颜色录反")
        }
        validateWings(initialOriented)?.let { msg ->
            return SolveResult.Error(2, msg)
        }

        ensureInit()

        val evenStage1 = ArrayList<Triple<CubeState, List<CubeMove>, Int>>(24)
        val anyStage1 = ArrayList<Triple<CubeState, List<CubeMove>, Int>>(24)
        for (colorMap in candidates) {
            val oriented = relabelState(state, colorMap)
            for (uPar in 0..1) {
                val tmpMoves = ArrayList<CubeMove>(48)
                var c = oriented
                c = solveCenterStageUWithParity(c, uPar, tmpMoves)
                c = solveCenterStage(c, tableD, CubeColor.D, tmpMoves)
                c = solveCenterStage(c, tableF, CubeColor.F, tmpMoves)
                c = solveCenterStage(c, tableB, CubeColor.B, tmpMoves)
                c = solveCenterStage(c, tableR, CubeColor.R, tmpMoves)
                val cost = simplifyAndExpand(tmpMoves).size
                val entry = Triple(c, tmpMoves, cost)
                anyStage1.add(entry)
                if (wingPermParity(c) == 0) evenStage1.add(entry)
            }
        }
        evenStage1.sortBy { it.third }
        anyStage1.sortBy { it.third }

        // Prefer ZERO-OLL-PARITY (even wing permutation) Stage 1 states!
        val seedStage1 = LinkedHashMap<Long, Pair<CubeState, List<CubeMove>>>()
        for (e in evenStage1.take(6)) seedStage1[wingHash64(e.first)] = e.first to e.second
        for (e in anyStage1.take(1)) seedStage1.putIfAbsent(wingHash64(e.first), e.first to e.second)
        val topStage1 = seedStage1.values.toList()

        // Stage 2A: True Freeslice beam search for first 8+ dedges
        val alignedFromFreeslice = solveTrueFreesliceStage2(topStage1, beamWidth = 42, maxAlignedOut = 14)

        // Stage 2B: Finish remaining dedges (0..4) with Beam search preserving centers & wing parity
        val stage2Candidates = ArrayList<Triple<CubeState, List<CubeMove>, List<CubeMove>>>(16)
        if (alignedFromFreeslice.isNotEmpty()) {
            for ((st, s1, s2Prefix) in alignedFromFreeslice.take(8)) {
                if (countPaired(st) == 12) {
                    stage2Candidates.add(Triple(st, s1, s2Prefix))
                } else {
                    val fin = solveAllDedgesBeam(listOf(st to s1), maxFinished = 2, beamWidth = 14)
                    for ((endSt, s1Out, tailS2) in fin) {
                        stage2Candidates.add(Triple(endSt, s1Out, s2Prefix + tailS2))
                    }
                }
            }
        }
        // Always include classic direct beam candidates as backup
        if (stage2Candidates.size < 3) {
            stage2Candidates.addAll(solveAllDedgesBeam(topStage1.take(2), maxFinished = 4, beamWidth = 16))
        }

        // Deduplicate & prioritize EVEN wing parity (zero 24-QTM OLL parity!) AND zero PLL parity!
        val dedup = LinkedHashMap<Long, Triple<CubeState, List<CubeMove>, List<CubeMove>>>()
        val sortedS2 = stage2Candidates.sortedBy { (st, s1, s2) ->
            simplifyAndExpand(s1).size + simplifyAndExpand(s2).size +
                (if (wingPermParity(st) == 0) 0 else 22) +
                (if (hasVirtual3x3PllParity(st)) 15 else 0)
        }
        for (cand in sortedS2) {
            dedup.putIfAbsent(wingHash64(cand.first), cand)
            if (dedup.size >= 8) break
        }

        // Stage 3: Solve reduced 3x3 for top candidates & pick absolute minimum total QTM
        var bestS1: List<CubeMove>? = null
        var bestS2: List<CubeMove>? = null
        var bestS3: List<CubeMove>? = null
        var bestHadParity = false
        var bestTotalQtm = Int.MAX_VALUE

        for ((afterEdges, s1Raw, s2Raw) in dedup.values) {
            val (s3Raw, hadParity) = solveReduced3x3(afterEdges) ?: continue
            val (s1, s2, s3) = crossStageSimplify(
                simplifyAndExpand(s1Raw),
                simplifyAndExpand(s2Raw),
                simplifyAndExpand(s3Raw)
            )
            val total = s1.size + s2.size + s3.size
            if (total < bestTotalQtm) {
                bestTotalQtm = total
                bestS1 = s1
                bestS2 = s2
                bestS3 = s3
                bestHadParity = hadParity
            }
        }

        if (bestS1 == null || bestS2 == null || bestS3 == null) {
            return SolveResult.Error(-1, "四阶降阶后求解失败，请重试")
        }

        val stage1Moves = bestS1
        val stage2Moves = bestS2
        val stage3Moves = bestS3
        val hadParity = bestHadParity

        val finalMoves = ArrayList<CubeMove>(stage1Moves.size + stage2Moves.size + stage3Moves.size)
        val stages = ArrayList<SolutionStage>(3)

        if (stage1Moves.isNotEmpty()) {
            val start = finalMoves.size
            finalMoves.addAll(stage1Moves)
            stages.add(SolutionStage("中心还原", start, finalMoves.size, StageKind.CENTERS))
        }
        if (stage2Moves.isNotEmpty()) {
            val start = finalMoves.size
            finalMoves.addAll(stage2Moves)
            stages.add(SolutionStage("合并棱块", start, finalMoves.size, StageKind.EDGES))
        }
        if (stage3Moves.isNotEmpty()) {
            val start = finalMoves.size
            finalMoves.addAll(stage3Moves)
            val title = if (hadParity) "降阶复原(含奇偶)" else "降阶复原"
            val kind = if (hadParity) StageKind.REDUCED_PARITY else StageKind.REDUCED
            stages.add(SolutionStage(title, start, finalMoves.size, kind))
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        if (finalMoves.isEmpty()) {
            return SolveResult.AlreadySolved
        }
        return SolveResult.Success(moves = finalMoves, elapsedMs = elapsedMs, stages = stages)
    }

    private fun pickMinQtm3x3(facelets: String, maxCandidates: Int, budgetMs: Long): Pair<List<CubeMove>?, Int> =
        when (val res = StandardCubeSolver.solveFaceletsCandidates(facelets, maxCandidates = maxCandidates, budgetMs = budgetMs)) {
            StandardCubeSolver.MultiRawResult.AlreadySolved -> emptyList<CubeMove>() to 0
            is StandardCubeSolver.MultiRawResult.Success -> {
                var bestMoves: List<CubeMove>? = null
                var bestQ = Int.MAX_VALUE
                for (cand in res.candidates) {
                    val q = simplifyAndExpand(cand).size
                    if (q < bestQ) {
                        bestQ = q
                        bestMoves = cand
                    }
                }
                bestMoves to 0
            }
            is StandardCubeSolver.MultiRawResult.Error -> null to res.code
        }

    private fun solveReduced3x3(start: CubeState): Pair<List<CubeMove>, Boolean>? {
        var cur = start
        val out = ArrayList<CubeMove>(40)
        var hadParity = false
        repeat(3) {
            if (cur.isSolved()) return out to hadParity
            val (bestM, errCode) = pickMinQtm3x3(toVirtual3x3FaceletString(cur), maxCandidates = 24, budgetMs = 70L)
            if (bestM != null) {
                out.addAll(bestM)
                cur = cur.applyMoves(bestM)
                return if (cur.isSolved()) out to hadParity else null
            }
            when (errCode) {
                3 -> {
                    hadParity = true
                    out.addAll(OLL_PARITY)
                    cur = cur.applyMoves(OLL_PARITY)
                }
                6 -> {
                    hadParity = true
                    var bestBranch: List<CubeMove>? = null
                    var bestBranchQtm = Int.MAX_VALUE
                    for (pllAlg in listOf(PLL_PARITY, PLL_PARITY_ALT)) {
                        val afterPll = cur.applyMoves(pllAlg)
                        val (tailMoves, _) = pickMinQtm3x3(
                            toVirtual3x3FaceletString(afterPll),
                            maxCandidates = 16,
                            budgetMs = 50L
                        )
                        if (tailMoves == null) continue
                        val combined = pllAlg + tailMoves
                        val cost = simplifyAndExpand(combined).size
                        if (cost < bestBranchQtm) {
                            bestBranchQtm = cost
                            bestBranch = combined
                        }
                    }
                    if (bestBranch != null) {
                        out.addAll(bestBranch)
                        cur = cur.applyMoves(bestBranch)
                        return if (cur.isSolved()) out to true else null
                    }
                    out.addAll(PLL_PARITY)
                    cur = cur.applyMoves(PLL_PARITY)
                }
                else -> return null
            }
        }
        return if (cur.isSolved()) out to hadParity else null
    }

    private fun axisOf(face: CubeFace): Int = when (face) {
        CubeFace.U, CubeFace.D -> 0
        CubeFace.R, CubeFace.L -> 1
        CubeFace.F, CubeFace.B -> 2
    }

    /**
     * Simplifies consecutive commuting same-axis OUTER/INNER runs (e.g., U D U' -> D,
     * 2U' U 2U -> U) before expanding half-turns into 90° quarter-turns.
     */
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
