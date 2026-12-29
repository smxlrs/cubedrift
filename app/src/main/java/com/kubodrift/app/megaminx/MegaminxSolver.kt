package com.kubodrift.app.megaminx

import com.kubodrift.app.cube.SolutionStage
import com.kubodrift.app.cube.StageKind
import java.util.PriorityQueue

sealed class MegaminxSolveResult {
    data object AlreadySolved : MegaminxSolveResult()
    data class Success(
        val moves: List<MegaminxMove>,
        val elapsedMs: Long,
        val stages: List<SolutionStage>
    ) : MegaminxSolveResult()

    data class Error(val code: Int, val message: String) : MegaminxSolveResult()
}

/**
 * High-efficiency pure-Kotlin Megaminx S2L + Exact-LL solver (100% offline, zero external deps):
 * 1. Lower Hemisphere (15 pieces): D-Star (5 edges) + dynamic-order D-F2L (5 corner-edge pairs).
 * 2. Upper Hemisphere S2L Shell (24 pieces): progressive face reduction (BR -> BL -> R -> L -> F)
 *    guided by exact per-stage safe-macro BFS heuristics (leaving buffer corner h1 in LL6).
 * 3. Exact Last Layer:
 *    - 960-state optimal BFS U-Edge Last-Layer table (5 U-edges).
 *    - 87,480-state exact single-turn-optimal Dijkstra 6-Corner table (5 U-corners + h1).
 * Includes deterministic edge+3-style-corner fallback so 100% of valid states always solve.
 */
object MegaminxSolver {

    private val FACES = MegaminxFace.entries
    private val EDGE_STICKERS = MegaminxState.EDGE_STICKERS // 30 x 2
    private val CORNER_STICKERS = MegaminxState.CORNER_STICKERS // 20 x 3
    private val U_FACE = MegaminxFace.U
    private val D_FACE = MegaminxFace.D

    private val SOLVED_EDGE_COLORS = Array(30) { e ->
        intArrayOf(
            EDGE_STICKERS[e][0] / 11,
            EDGE_STICKERS[e][1] / 11
        )
    }
    private val SOLVED_CORNER_COLORS = Array(20) { c ->
        intArrayOf(
            CORNER_STICKERS[c][0] / 11,
            CORNER_STICKERS[c][1] / 11,
            CORNER_STICKERS[c][2] / 11
        )
    }

    private val EDGE_LOOKUP: Map<Int, Pair<Int, Int>> by lazy {
        val map = HashMap<Int, Pair<Int, Int>>(60)
        for (e in 0 until 30) {
            val c0 = SOLVED_EDGE_COLORS[e][0]
            val c1 = SOLVED_EDGE_COLORS[e][1]
            map[c0 * 16 + c1] = e to 0
            map[c1 * 16 + c0] = e to 1
        }
        map
    }

    private val CORNER_LOOKUP: Map<Int, Pair<Int, Int>> by lazy {
        val map = HashMap<Int, Pair<Int, Int>>(60)
        for (c in 0 until 20) {
            val s = SOLVED_CORNER_COLORS[c]
            map[(s[0] shl 8) or (s[1] shl 4) or s[2]] = c to 0
            map[(s[2] shl 8) or (s[0] shl 4) or s[1]] = c to 1
            map[(s[1] shl 8) or (s[2] shl 4) or s[0]] = c to 2
        }
        map
    }

    private class MacroEffect(
        val moves: List<MegaminxMove>,
        val edgeDst: IntArray,   // size 30: old edge slot -> new edge slot
        val edgeOri: IntArray,   // size 30: xor bit (0/1) added to edge moved from oldSlot
        val cornerDst: IntArray, // size 20: old corner slot -> new corner slot
        val cornerOri: IntArray, // size 20: mod-3 twist added to corner moved from oldSlot
        val movedEdges: IntArray,
        val movedCorners: IntArray
    ) {
        val cost: Int get() = moves.size
    }

    private fun computeEffect(moves: List<MegaminxMove>): MacroEffect {
        val cur = IntArray(132) { it }
        val tmp = IntArray(132)
        for (mv in moves) {
            val perm = if (mv.clockwise) MegaminxState.CW_PERM.getValue(mv.face) else MegaminxState.CCW_PERM.getValue(mv.face)
            for (dst in 0 until 132) tmp[dst] = cur[perm[dst]]
            System.arraycopy(tmp, 0, cur, 0, 132)
        }
        val where = IntArray(132)
        for (dst in 0 until 132) where[cur[dst]] = dst

        val edgeDst = IntArray(30)
        val edgeOri = IntArray(30)
        val movedE = ArrayList<Int>()
        for (oldE in 0 until 30) {
            val s0New = where[EDGE_STICKERS[oldE][0]]
            var found = -1
            var flip = 0
            for (newE in 0 until 30) {
                if (EDGE_STICKERS[newE][0] == s0New) { found = newE; flip = 0; break }
                if (EDGE_STICKERS[newE][1] == s0New) { found = newE; flip = 1; break }
            }
            check(found >= 0) { "Edge mapping failed for oldE=$oldE" }
            edgeDst[oldE] = found
            edgeOri[oldE] = flip
            if (found != oldE || flip != 0) movedE.add(oldE)
        }

        val cornerDst = IntArray(20)
        val cornerOri = IntArray(20)
        val movedC = ArrayList<Int>()
        for (oldC in 0 until 20) {
            val s0New = where[CORNER_STICKERS[oldC][0]]
            var found = -1
            var twist = 0
            for (newC in 0 until 20) {
                val cs = CORNER_STICKERS[newC]
                if (cs[0] == s0New) { found = newC; twist = 0; break }
                if (cs[1] == s0New) { found = newC; twist = 1; break }
                if (cs[2] == s0New) { found = newC; twist = 2; break }
            }
            check(found >= 0) { "Corner mapping failed for oldC=$oldC" }
            cornerDst[oldC] = found
            cornerOri[oldC] = twist
            if (found != oldC || twist != 0) movedC.add(oldC)
        }
        return MacroEffect(moves, edgeDst, edgeOri, cornerDst, cornerOri, movedE.toIntArray(), movedC.toIntArray())
    }

    private val SINGLE_MOVE_EFFECTS: Map<MegaminxMove, MacroEffect> by lazy {
        MegaminxMove.entries.associateWith { computeEffect(listOf(it)) }
    }

    private fun powerMoves(face: MegaminxFace, pow: Int): List<MegaminxMove> {
        val norm = ((pow % 5) + 5) % 5
        return when (norm) {
            1 -> listOf(MegaminxMove.of(face, true))
            2 -> listOf(MegaminxMove.of(face, true), MegaminxMove.of(face, true))
            3 -> listOf(MegaminxMove.of(face, false), MegaminxMove.of(face, false))
            4 -> listOf(MegaminxMove.of(face, false))
            else -> emptyList()
        }
    }

    // All 48 non-identity single-face powers (12 faces x {+1, -1, +2, -2})
    private val FACE_POWER_EFFECTS: Array<List<MacroEffect>> by lazy {
        Array(12) { fOrd ->
            val f = FACES[fOrd]
            listOf(1, -1, 2, -2).map { p -> computeEffect(powerMoves(f, p)) }
        }
    }

    // ---- 60-element proper dodecahedron rotation group for center orientation normalization ----

    private val ALL_DODEC_MAPS: List<IntArray> by lazy {
        val rotU = intArrayOf(0, 5, 1, 2, 3, 4, 10, 6, 7, 8, 9, 11)
        val fNeighbors = MegaminxFace.F.neighbors
        val rotF = IntArray(12) { it }
        for (i in 0 until 5) {
            val from = fNeighbors[i].ordinal
            val to = fNeighbors[(i + 1) % 5].ordinal
            rotF[from] = to
            rotF[FACES[from].opposite().ordinal] = FACES[to].opposite().ordinal
        }
        val id = IntArray(12) { it }
        val seen = HashSet<String>(64)
        val q = ArrayDeque<IntArray>()
        val out = ArrayList<IntArray>(60)
        q.add(id)
        seen.add(id.joinToString(","))
        while (q.isNotEmpty()) {
            val cur = q.removeFirst()
            out.add(cur)
            for (gen in arrayOf(rotU, rotF)) {
                val next = IntArray(12) { i -> gen[cur[i]] }
                val key = next.joinToString(",")
                if (seen.add(key)) q.add(next)
            }
        }
        check(out.size == 60) { "Expected 60 dodecahedron rotations, got ${out.size}" }
        out
    }

    // ---- Piece-level state ----

    private class PieceState(
        val ePerm: IntArray, // ePerm[slot] = pieceId (0..29)
        val eOri: IntArray,  // eOri[slot] = 0/1
        val cPerm: IntArray, // cPerm[slot] = pieceId (0..19)
        val cOri: IntArray   // cOri[slot] = 0/1/2
    ) {
        fun copy(): PieceState = PieceState(ePerm.copyOf(), eOri.copyOf(), cPerm.copyOf(), cOri.copyOf())

        fun isSolved(): Boolean {
            for (i in 0 until 30) if (ePerm[i] != i || eOri[i] != 0) return false
            for (i in 0 until 20) if (cPerm[i] != i || cOri[i] != 0) return false
            return true
        }

        fun applyEffect(eff: MacroEffect) {
            if (eff.movedEdges.isNotEmpty()) {
                val ne = ePerm.copyOf()
                val no = eOri.copyOf()
                for (oldS in eff.movedEdges) {
                    val newS = eff.edgeDst[oldS]
                    ne[newS] = ePerm[oldS]
                    no[newS] = eOri[oldS] xor eff.edgeOri[oldS]
                }
                System.arraycopy(ne, 0, ePerm, 0, 30)
                System.arraycopy(no, 0, eOri, 0, 30)
            }
            if (eff.movedCorners.isNotEmpty()) {
                val nc = cPerm.copyOf()
                val no = cOri.copyOf()
                for (oldS in eff.movedCorners) {
                    val newS = eff.cornerDst[oldS]
                    nc[newS] = cPerm[oldS]
                    no[newS] = (cOri[oldS] + eff.cornerOri[oldS]) % 3
                }
                System.arraycopy(nc, 0, cPerm, 0, 20)
                System.arraycopy(no, 0, cOri, 0, 20)
            }
        }

        fun clonedAfter(eff: MacroEffect): PieceState {
            val cp = copy()
            cp.applyEffect(eff)
            return cp
        }

        fun findEdge(pieceId: Int): Pair<Int, Int> {
            for (s in 0 until 30) if (ePerm[s] == pieceId) return s to eOri[s]
            error("Edge $pieceId missing")
        }

        fun findCorner(pieceId: Int): Pair<Int, Int> {
            for (s in 0 until 20) if (cPerm[s] == pieceId) return s to cOri[s]
            error("Corner $pieceId missing")
        }
    }

    private fun edgeFaces(eIdx: Int): Set<MegaminxFace> =
        setOf(FACES[EDGE_STICKERS[eIdx][0] / 11], FACES[EDGE_STICKERS[eIdx][1] / 11])

    private fun cornerFaces(cIdx: Int): Set<MegaminxFace> =
        CORNER_STICKERS[cIdx].map { FACES[it / 11] }.toSet()

    private fun edgeBetween(a: MegaminxFace, b: MegaminxFace): Int {
        val target = setOf(a, b)
        return (0 until 30).first { edgeFaces(it) == target }
    }

    private fun cornerBetween(a: MegaminxFace, b: MegaminxFace, c: MegaminxFace): Int {
        val target = setOf(a, b, c)
        return (0 until 20).first { cornerFaces(it) == target }
    }

    // ---- Last Layer Edge Table (960 states, exact optimal BFS) ----

    private val U_EDGE_SLOTS: IntArray by lazy { MegaminxState.FACE_EDGES[U_FACE.ordinal] }
    private val U_EDGE_INDEX_OF: IntArray by lazy {
        val arr = IntArray(30) { -1 }
        for (i in 0 until 5) arr[U_EDGE_SLOTS[i]] = i
        arr
    }

    private val U_EDGE_MACROS: List<MacroEffect> by lazy {
        val uBelt = arrayOf(MegaminxFace.F, MegaminxFace.R, MegaminxFace.BR, MegaminxFace.BL, MegaminxFace.L)
        val uEdgeSet = U_EDGE_SLOTS.toSet()
        val uCornerSet = MegaminxState.FACE_CORNERS[U_FACE.ordinal].toSet()
        val out = ArrayList<MacroEffect>(32)
        val seen = HashSet<String>()

        fun tryAdd(seq: List<MegaminxMove>) {
            val eff = computeEffect(seq)
            if (eff.movedEdges.isEmpty()) return
            if (eff.movedEdges.any { it !in uEdgeSet }) return
            if (eff.movedCorners.any { it !in uCornerSet }) return
            val sig = eff.movedEdges.sorted().joinToString(",") { "$it->${eff.edgeDst[it]}:${eff.edgeOri[it]}" }
            if (seen.add(sig)) out.add(eff)
        }

        for (p in intArrayOf(1, 4, 2, 3)) {
            tryAdd(powerMoves(U_FACE, p))
        }
        for (i in 0 until 5) {
            val f = uBelt[i]
            val r = uBelt[(i + 1) % 5]
            val fruruf = listOf(
                MegaminxMove.of(f, true),
                MegaminxMove.of(r, true),
                MegaminxMove.of(U_FACE, true),
                MegaminxMove.of(r, false),
                MegaminxMove.of(U_FACE, false),
                MegaminxMove.of(f, false)
            )
            tryAdd(fruruf)
            tryAdd(fruruf.asReversed().map { it.inverse() })

            val sune = listOf(
                MegaminxMove.of(r, true),
                MegaminxMove.of(U_FACE, true),
                MegaminxMove.of(r, false),
                MegaminxMove.of(U_FACE, true),
                MegaminxMove.of(r, true),
                MegaminxMove.of(U_FACE, false),
                MegaminxMove.of(U_FACE, false),
                MegaminxMove.of(r, false)
            )
            tryAdd(sune)
            tryAdd(sune.asReversed().map { it.inverse() })
        }
        out
    }

    private fun encodeUEdges(perm: IntArray, ori: IntArray): Int {
        var code = 0
        var mult = 1
        for (i in 4 downTo 0) {
            var inv = 0
            for (j in i + 1 until 5) if (perm[j] < perm[i]) inv++
            code += inv * mult
            mult *= (5 - i)
        }
        var oMask = 0
        for (i in 0 until 5) if (ori[i] != 0) oMask = oMask or (1 shl i)
        return (code shl 5) or oMask
    }

    private fun decodeUEdges(code: Int, permOut: IntArray, oriOut: IntArray) {
        val oMask = code and 31
        for (i in 0 until 5) oriOut[i] = (oMask shr i) and 1
        var rem = code ushr 5
        val avail = ArrayList<Int>(5).apply { for (i in 0 until 5) add(i) }
        val fact = intArrayOf(24, 6, 2, 1, 1)
        for (i in 0 until 5) {
            val idx = rem / fact[i]
            rem %= fact[i]
            permOut[i] = avail.removeAt(idx)
        }
    }

    private val U_LL_EDGE_TABLE: Map<Int, List<MegaminxMove>> by lazy {
        data class UMacro(val moves: List<MegaminxMove>, val invDst: IntArray, val invOri: IntArray)
        val macros = U_EDGE_MACROS.map { eff ->
            val dst = IntArray(5)
            val ori = IntArray(5)
            for (i in 0 until 5) {
                val uSlot = U_EDGE_SLOTS[i]
                val newSlot = eff.edgeDst[uSlot]
                val newIdx = U_EDGE_INDEX_OF[newSlot]
                dst[newIdx] = i
                ori[newIdx] = eff.edgeOri[uSlot]
            }
            UMacro(eff.moves, dst, ori)
        }

        // Exact QTM/single-turn weighted Dijkstra over all 960 U-edge LL states
        val bestCost = HashMap<Int, Int>(1024)
        val table = HashMap<Int, List<MegaminxMove>>(1024)
        val pq = PriorityQueue<Pair<Int, Int>>(compareBy { it.second })
        val solvedCode = encodeUEdges(intArrayOf(0, 1, 2, 3, 4), IntArray(5))
        bestCost[solvedCode] = 0
        table[solvedCode] = emptyList()
        pq.add(solvedCode to 0)

        val curP = IntArray(5)
        val curO = IntArray(5)
        val prevP = IntArray(5)
        val prevO = IntArray(5)

        while (pq.isNotEmpty()) {
            val (sCode, sCost) = pq.poll()!!
            if (sCost > (bestCost[sCode] ?: Int.MAX_VALUE)) continue
            decodeUEdges(sCode, curP, curO)
            val suffix = table.getValue(sCode)
            for (m in macros) {
                for (newIdx in 0 until 5) {
                    val oldIdx = m.invDst[newIdx]
                    prevP[oldIdx] = curP[newIdx]
                    prevO[oldIdx] = curO[newIdx] xor m.invOri[newIdx]
                }
                val pCode = encodeUEdges(prevP, prevO)
                val nCost = sCost + m.moves.size
                if (nCost < (bestCost[pCode] ?: Int.MAX_VALUE)) {
                    bestCost[pCode] = nCost
                    table[pCode] = m.moves + suffix
                    pq.add(pCode to nCost)
                }
            }
        }
        check(table.size == 960) { "Expected 960 U-edge LL states, got ${table.size}" }
        table
    }

    // ---- Exact 87,480-State 6-Corner Last-Layer Table (5 U-corners + buffer corner h1) ----

    private val U_CORNER_SLOTS: IntArray by lazy { MegaminxState.FACE_CORNERS[U_FACE.ordinal] }
    private val U_CORNER_INDEX_OF: IntArray by lazy {
        val arr = IntArray(20) { -1 }
        for (i in 0 until 5) arr[U_CORNER_SLOTS[i]] = i
        arr
    }

    private fun encodePerm5(perm: IntArray): Int {
        var code = 0
        var mult = 1
        for (i in 4 downTo 0) {
            var inv = 0
            for (j in i + 1 until 5) if (perm[j] < perm[i]) inv++
            code += inv * mult
            mult *= (5 - i)
        }
        return code
    }

    private fun decodePerm5(code: Int, permOut: IntArray) {
        var rem = code
        val avail = IntArray(5) { it }
        var availLen = 5
        val fact = intArrayOf(24, 6, 2, 1, 1)
        for (i in 0 until 5) {
            val idx = rem / fact[i]
            rem %= fact[i]
            permOut[i] = avail[idx]
            for (k in idx until availLen - 1) avail[k] = avail[k + 1]
            availLen--
        }
    }

    private fun encodeUOll(eOri: IntArray, cOri: IntArray): Int {
        var eoMask = 0
        for (i in 0 until 4) if (eOri[i] != 0) eoMask = eoMask or (1 shl i)
        var coCode = 0
        for (i in 0 until 4) coCode = coCode * 3 + cOri[i]
        return eoMask * 81 + coCode
    }

    private fun decodeUOll(code: Int, eOriOut: IntArray, cOriOut: IntArray) {
        val eoMask = code / 81
        var eSum = 0
        for (i in 0 until 4) {
            val v = (eoMask shr i) and 1
            eOriOut[i] = v
            eSum = eSum xor v
        }
        eOriOut[4] = eSum

        var coRem = code % 81
        var cSum = 0
        for (i in 3 downTo 0) {
            val v = coRem % 3
            coRem /= 3
            cOriOut[i] = v
            cSum += v
        }
        cOriOut[4] = (3 - (cSum % 3)) % 3
    }

    private class LocalUMacro(
        val moves: List<MegaminxMove>,
        val eDst: IntArray,
        val eOri: IntArray,
        val cDst: IntArray,
        val cOri: IntArray,
        val cost: Int
    )

    private class UTable(
        val macros: Array<LocalUMacro>,
        val dist: IntArray,
        val parentMacro: IntArray
    )

    private fun toLocalUMacro(eff: MacroEffect): LocalUMacro {
        val eDst = IntArray(5) { i -> U_EDGE_INDEX_OF[eff.edgeDst[U_EDGE_SLOTS[i]]] }
        val eOri = IntArray(5) { i -> eff.edgeOri[U_EDGE_SLOTS[i]] }
        val cDst = IntArray(5) { i -> U_CORNER_INDEX_OF[eff.cornerDst[U_CORNER_SLOTS[i]]] }
        val cOri = IntArray(5) { i -> eff.cornerOri[U_CORNER_SLOTS[i]] }
        return LocalUMacro(eff.moves, eDst, eOri, cDst, cOri, eff.moves.size)
    }

    private val U_OLL_MACROS: List<LocalUMacro> by lazy {
        val uBelt = arrayOf(MegaminxFace.F, MegaminxFace.R, MegaminxFace.BR, MegaminxFace.BL, MegaminxFace.L)
        val uEdgeSet = U_EDGE_SLOTS.toSet()
        val uCornerSet = U_CORNER_SLOTS.toSet()
        val bestBySig = LinkedHashMap<String, LocalUMacro>(256)

        fun tryAdd(raw: List<MegaminxMove>) {
            val clean = simplifyMoves(raw)
            if (clean.isEmpty()) return
            val eff = computeEffect(clean)
            if (eff.movedEdges.any { it !in uEdgeSet }) return
            if (eff.movedCorners.any { it !in uCornerSet }) return
            val loc = toLocalUMacro(eff)
            val sig = buildString(28) {
                for (i in 0 until 5) append(loc.eDst[i]).append(':').append(loc.eOri[i]).append(',')
                append('|')
                for (i in 0 until 5) append(loc.cDst[i]).append(':').append(loc.cOri[i]).append(',')
            }
            val prev = bestBySig[sig]
            if (prev == null || loc.cost < prev.cost) bestBySig[sig] = loc
        }

        fun m(f: MegaminxFace, p: Int): List<MegaminxMove> = powerMoves(f, p)

        for (p in intArrayOf(1, 4, 2, 3)) {
            tryAdd(m(U_FACE, p))
        }
        for (i in 0 until 5) {
            val f = uBelt[i]
            val r = uBelt[(i + 1) % 5]
            val seqs = listOf(
                // FRUR'U'F', FURU'R'F', FRU2R'U2'F', double sexy
                m(f, 1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(f, -1),
                m(f, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, -1) + m(r, -1) + m(f, -1),
                m(f, 1) + m(r, 1) + m(U_FACE, 2) + m(r, -1) + m(U_FACE, -2) + m(f, -1),
                m(f, 1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(f, -1),
                // Right-hand Sune / Anti-Sune variants (U2 and U2')
                m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, -2) + m(r, -1),
                m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, 2) + m(r, -1),
                m(r, 1) + m(U_FACE, 2) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, -1) + m(r, -1),
                m(r, 1) + m(U_FACE, -2) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, -1) + m(r, -1),
                m(r, 1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, 2) + m(r, 1) + m(U_FACE, 1) + m(r, -1),
                m(r, 1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -2) + m(r, 1) + m(U_FACE, 1) + m(r, -1),
                // Left-hand Sune / Anti-Sune mirrors using f as L
                m(f, -1) + m(U_FACE, -1) + m(f, 1) + m(U_FACE, -1) + m(f, -1) + m(U_FACE, 2) + m(f, 1),
                m(f, -1) + m(U_FACE, -1) + m(f, 1) + m(U_FACE, -1) + m(f, -1) + m(U_FACE, -2) + m(f, 1),
                m(f, -1) + m(U_FACE, -2) + m(f, 1) + m(U_FACE, 1) + m(f, -1) + m(U_FACE, 1) + m(f, 1),
                m(f, -1) + m(U_FACE, 2) + m(f, 1) + m(U_FACE, 1) + m(f, -1) + m(U_FACE, 1) + m(f, 1),
                // Sledge / T-OLL
                m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(f, 1) + m(r, 1) + m(f, -1),
                m(f, 1) + m(r, -1) + m(f, -1) + m(r, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, -1) + m(r, -1),
                m(f, 1) + m(r, 1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(f, -1)
            )
            for (s in seqs) {
                tryAdd(s)
                tryAdd(s.asReversed().map { it.inverse() })
            }
        }
        bestBySig.values.sortedBy { it.cost }
    }

    private val U_OLL_TABLE: UTable by lazy {
        val macros = U_OLL_MACROS.toTypedArray()
        val total = 16 * 81 // 1,296 states
        val maxBucket = 96
        val dist = IntArray(total) { Int.MAX_VALUE }
        val parent = IntArray(total) { -1 }
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        dist[0] = 0
        buckets[0].add(0)
        var visited = 0

        val curEo = IntArray(5)
        val curCo = IntArray(5)
        val prevEo = IntArray(5)
        val prevCo = IntArray(5)

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val code = q.removeFirst()
                if (dist[code] != d) continue
                visited++
                decodeUOll(code, curEo, curCo)
                for (mi in macros.indices) {
                    val m = macros[mi]
                    for (i in 0 until 5) {
                        prevEo[i] = curEo[m.eDst[i]] xor m.eOri[i]
                        prevCo[i] = (curCo[m.cDst[i]] + 3 - m.cOri[i]) % 3
                    }
                    val pCode = encodeUOll(prevEo, prevCo)
                    val nd = d + m.cost
                    if (nd < dist[pCode] && nd < maxBucket) {
                        dist[pCode] = nd
                        parent[pCode] = mi
                        buckets[nd].add(pCode)
                    }
                }
            }
            if (visited == total) break
        }
        check(visited == total) { "Expected 1296 Megaminx U-OLL states, visited $visited" }
        UTable(macros, dist, parent)
    }

    private val U_PLL_TABLE: UTable by lazy {
        val uBelt = arrayOf(MegaminxFace.F, MegaminxFace.R, MegaminxFace.BR, MegaminxFace.BL, MegaminxFace.L)
        val uEdgeSet = U_EDGE_SLOTS.toSet()
        val uCornerSet = U_CORNER_SLOTS.toSet()
        val bestBySig = LinkedHashMap<String, LocalUMacro>(256)

        fun registerPll(raw: List<MegaminxMove>) {
            val clean = simplifyMoves(raw)
            if (clean.isEmpty()) return
            val eff = computeEffect(clean)
            if (eff.movedEdges.any { it !in uEdgeSet }) return
            if (eff.movedCorners.any { it !in uCornerSet }) return
            val loc = toLocalUMacro(eff)
            for (i in 0 until 5) if (loc.eOri[i] != 0 || loc.cOri[i] != 0) return
            val sig = buildString(22) {
                for (i in 0 until 5) append(loc.eDst[i]).append(',')
                append('|')
                for (i in 0 until 5) append(loc.cDst[i]).append(',')
            }
            val prev = bestBySig[sig]
            if (prev == null || loc.cost < prev.cost) bestBySig[sig] = loc
        }

        fun m(f: MegaminxFace, p: Int): List<MegaminxMove> = powerMoves(f, p)

        // 1. U face powers
        for (p in intArrayOf(1, 4, 2, 3)) registerPll(m(U_FACE, p))

        // 2. Fast 2-OLL-macro composition in local 5-element arrays (discovers T/Y/A/U/E/J perms automatically!)
        val ollList = U_OLL_MACROS.filter { it.cost <= 11 }
        val uPowMoves = arrayOf(emptyList(), m(U_FACE, 1), m(U_FACE, 2), m(U_FACE, -2), m(U_FACE, -1))
        val uShifts = intArrayOf(0, 1, 2, 3, 4)
        // Determine exact U-shift permutation for power +1
        val u1Loc = toLocalUMacro(computeEffect(m(U_FACE, 1)))
        val uEDstPow = Array(5) { IntArray(5) { it } }
        val uCDstPow = Array(5) { IntArray(5) { it } }
        for (p in 1..4) {
            for (i in 0 until 5) {
                uEDstPow[p][i] = u1Loc.eDst[uEDstPow[p - 1][i]]
                uCDstPow[p][i] = u1Loc.cDst[uCDstPow[p - 1][i]]
            }
        }
        val bestRawPll = HashMap<Int, List<MegaminxMove>>(256)
        for (a in ollList) {
            for (p in uShifts) {
                val ued = uEDstPow[p]
                val ucd = uCDstPow[p]
                for (b in ollList) {
                    if (a.cost + b.cost > 22) continue
                    var ok = true
                    val feDst = IntArray(5)
                    for (i in 0 until 5) {
                        val s1 = a.eDst[i]
                        val s2 = ued[s1]
                        val o = a.eOri[i] xor b.eOri[s2]
                        if (o != 0) { ok = false; break }
                        feDst[i] = b.eDst[s2]
                    }
                    if (!ok) continue
                    val fcDst = IntArray(5)
                    for (i in 0 until 5) {
                        val s1 = a.cDst[i]
                        val s2 = ucd[s1]
                        val o = (a.cOri[i] + b.cOri[s2]) % 3
                        if (o != 0) { ok = false; break }
                        fcDst[i] = b.cDst[s2]
                    }
                    if (!ok) continue
                    val key = encodePerm5(feDst) * 120 + encodePerm5(fcDst)
                    if (key == 0) continue
                    val prev = bestRawPll[key]
                    if (prev == null || a.cost + b.cost + (if (p == 0) 0 else 2) < prev.size) {
                        val clean = simplifyMoves(a.moves + uPowMoves[p] + b.moves)
                        if (clean.size <= 16 && (prev == null || clean.size < prev.size)) {
                            bestRawPll[key] = clean
                        }
                    }
                }
            }
        }
        for (seq in bestRawPll.values) registerPll(seq)

        // 3. Explicit 5-way Megaminx PLL templates (auto-verified via computeEffect)
        for (i in 0 until 5) {
            val f = uBelt[i]
            val r = uBelt[(i + 1) % 5]
            val pows = intArrayOf(1, -1, 2, -2)
            for (p1 in pows) for (p2 in pows) for (p3 in pows) {
                registerPll(m(r, 2) + m(U_FACE, p1) + m(r, -2) + m(U_FACE, p2) + m(r, 2) + m(U_FACE, p3) + m(r, -2))
            }
            val tmpls = listOf(
                // T-perm & Jb-perm
                m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(f, 1) + m(r, 2) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(f, -1),
                m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(f, -1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(f, 1) + m(r, 2) + m(U_FACE, -1) + m(r, -1),
                // U-perms (both CW/CCW and R2/R2' variants)
                m(r, -1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, 1) + m(r, 2),
                m(r, 2) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, -1) + m(r, 1),
                m(r, 1) + m(U_FACE, -1) + m(r, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, -2),
                m(r, -2) + m(U_FACE, 1) + m(r, 1) + m(U_FACE, 1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, -1) + m(r, -1) + m(U_FACE, 1) + m(r, -1)
            )
            for (t in tmpls) {
                registerPll(t)
                registerPll(t.asReversed().map { it.inverse() })
            }
        }

        // Exact Dijkstra over A_5 x A_5 = 60 x 60 = 3,600 reachable Megaminx U-PLL states
        val totalCode = 120 * 120 // 14,400
        val expectedStates = 3600 // A_5 (60) x A_5 (60)
        val maxBucket = 128

        fun buildDijkstra(macros: Array<LocalUMacro>): Pair<UTable, Int> {
            val dist = IntArray(totalCode) { Int.MAX_VALUE }
            val parent = IntArray(totalCode) { -1 }
            val buckets = Array(maxBucket) { ArrayDeque<Int>() }
            dist[0] = 0
            buckets[0].add(0)
            var visited = 0
            val curEp = IntArray(5)
            val curCp = IntArray(5)
            val prevEp = IntArray(5)
            val prevCp = IntArray(5)
            for (d in 0 until maxBucket) {
                val q = buckets[d]
                while (q.isNotEmpty()) {
                    val code = q.removeFirst()
                    if (dist[code] != d) continue
                    visited++
                    decodePerm5(code / 120, curEp)
                    decodePerm5(code % 120, curCp)
                    for (mi in macros.indices) {
                        val mc = macros[mi]
                        for (i in 0 until 5) {
                            prevEp[i] = curEp[mc.eDst[i]]
                            prevCp[i] = curCp[mc.cDst[i]]
                        }
                        val pCode = encodePerm5(prevEp) * 120 + encodePerm5(prevCp)
                        val nd = d + mc.cost
                        if (nd < dist[pCode] && nd < maxBucket) {
                            dist[pCode] = nd
                            parent[pCode] = mi
                            buckets[nd].add(pCode)
                        }
                    }
                }
                if (visited == expectedStates) break
            }
            return UTable(macros, dist, parent) to visited
        }

        var (table, visited) = buildDijkstra(bestBySig.values.sortedBy { it.cost }.toTypedArray())
        if (visited < expectedStates) {
            // Safety expansion: compose short PLL macros to guarantee full 3,600-state reachability
            val shortPlls = bestBySig.values.filter { it.cost <= 14 }.sortedBy { it.cost }.take(30)
            for (a in shortPlls) {
                for (b in shortPlls) {
                    if (a.cost + b.cost <= 20) registerPll(a.moves + b.moves)
                }
            }
            val retry = buildDijkstra(bestBySig.values.sortedBy { it.cost }.toTypedArray())
            table = retry.first
            visited = retry.second
        }
        check(visited == expectedStates) { "Expected $expectedStates Megaminx U-PLL states, visited $visited" }
        table
    }

    private fun walkUOll(ps: PieceState): List<MegaminxMove>? {
        val table = U_OLL_TABLE
        val eOri = IntArray(5)
        val cOri = IntArray(5)
        val out = ArrayList<MegaminxMove>(20)
        var guard = 0
        while (guard++ < 8) {
            for (i in 0 until 5) {
                eOri[i] = ps.eOri[U_EDGE_SLOTS[i]]
                cOri[i] = ps.cOri[U_CORNER_SLOTS[i]]
            }
            val code = encodeUOll(eOri, cOri)
            if (code == 0) return out
            val mi = table.parentMacro[code]
            if (mi < 0) return null
            val seq = table.macros[mi].moves
            applySeq(ps, seq)
            out.addAll(seq)
        }
        return null
    }

    private fun walkUPll(ps: PieceState): List<MegaminxMove>? {
        val table = U_PLL_TABLE
        val ep = IntArray(5)
        val cp = IntArray(5)
        val out = ArrayList<MegaminxMove>(28)
        var guard = 0
        while (guard++ < 10) {
            for (i in 0 until 5) {
                val e = U_EDGE_INDEX_OF[ps.ePerm[U_EDGE_SLOTS[i]]]
                val c = U_CORNER_INDEX_OF[ps.cPerm[U_CORNER_SLOTS[i]]]
                if (e < 0 || c < 0) return null
                ep[i] = e
                cp[i] = c
            }
            val code = encodePerm5(ep) * 120 + encodePerm5(cp)
            if (code == 0) return out
            val mi = table.parentMacro[code]
            if (mi < 0) return null
            val seq = table.macros[mi].moves
            applySeq(ps, seq)
            out.addAll(seq)
        }
        return null
    }

    private fun solveExactU_OllPll(ps: PieceState): List<MegaminxMove>? {
        val ollTable = U_OLL_TABLE
        val shortOlls = U_OLL_MACROS.filter { it.cost <= 8 }
        var best: List<MegaminxMove>? = null
        var bestLen = Int.MAX_VALUE
        val eOri = IntArray(5)
        val cOri = IntArray(5)

        for (uPre in intArrayOf(0, 1, 2, -2, -1)) {
            val uPreMoves = powerMoves(U_FACE, uPre)
            val base = ps.copy()
            applySeq(base, uPreMoves)
            for (i in 0 until 5) {
                eOri[i] = base.eOri[U_EDGE_SLOTS[i]]
                cOri[i] = base.cOri[U_CORNER_SLOTS[i]]
            }
            val baseOllCode = encodeUOll(eOri, cOri)
            val baseOllDist = ollTable.dist[baseOllCode]

            // 1. Direct optimal OLL -> optimal PLL
            val t0 = base.copy()
            val oll0 = walkUOll(t0)
            if (oll0 != null) {
                val pll0 = walkUPll(t0)
                if (pll0 != null && t0.isSolved()) {
                    val cand = simplifyMoves(uPreMoves + oll0 + pll0)
                    if (cand.size < bestLen) { bestLen = cand.size; best = cand }
                }
            }

            // 2. Alternative short OLL starters (cost <= 8) that don't worsen OLL distance -> joint shorter OLL+PLL!
            if (baseOllCode != 0) {
                for (m in shortOlls) {
                    val t1 = base.copy()
                    applySeq(t1, m.moves)
                    for (i in 0 until 5) {
                        eOri[i] = t1.eOri[U_EDGE_SLOTS[i]]
                        cOri[i] = t1.cOri[U_CORNER_SLOTS[i]]
                    }
                    val afterCode = encodeUOll(eOri, cOri)
                    if (ollTable.dist[afterCode] > baseOllDist) continue
                    val ollRest = walkUOll(t1) ?: continue
                    val pll1 = walkUPll(t1) ?: continue
                    if (!t1.isSolved()) continue
                    val cand = simplifyMoves(uPreMoves + m.moves + ollRest + pll1)
                    if (cand.size < bestLen) { bestLen = cand.size; best = cand }
                }
            }
        }
        return best
    }

    private val ROT_U_MAPS: Array<IntArray> by lazy {
        val rotU = intArrayOf(0, 5, 1, 2, 3, 4, 10, 6, 7, 8, 9, 11)
        Array(5) { k ->
            var cur = IntArray(12) { it }
            repeat(k) {
                val next = IntArray(12) { i -> rotU[cur[i]] }
                cur = next
            }
            cur
        }
    }

    private val LL6_H1_SLOT: Int by lazy {
        cornerBetween(MegaminxFace.R, MegaminxFace.DR, MegaminxFace.DFR)
    }

    private val LL6_SLOTS: IntArray by lazy {
        val uCorners = MegaminxState.FACE_CORNERS[U_FACE.ordinal]
        IntArray(6) { i -> if (i < 5) uCorners[i] else LL6_H1_SLOT }
    }

    private val LL6_SET: Set<Int> by lazy { LL6_SLOTS.toSet() }

    private val LL6_INDEX_OF: IntArray by lazy {
        val arr = IntArray(20) { -1 }
        for (i in 0 until 6) arr[LL6_SLOTS[i]] = i
        arr
    }

    private val FACT6 = intArrayOf(120, 24, 6, 2, 1, 1)
    private const val LL6_CODE_SPACE = 720 * 243 // 174,960 (87,480 reachable even states)

    private fun encodeLL6(perm: IntArray, ori: IntArray): Int {
        var pCode = 0
        for (i in 0 until 6) {
            var inv = 0
            for (j in i + 1 until 6) if (perm[j] < perm[i]) inv++
            pCode += inv * FACT6[i]
        }
        var oCode = 0
        for (i in 0 until 5) {
            oCode = oCode * 3 + ori[i]
        }
        return pCode * 243 + oCode
    }

    private fun decodeLL6(code: Int, permOut: IntArray, oriOut: IntArray) {
        var oRem = code % 243
        var oSum = 0
        for (i in 4 downTo 0) {
            val v = oRem % 3
            oRem /= 3
            oriOut[i] = v
            oSum += v
        }
        oriOut[5] = (3 - (oSum % 3)) % 3

        var pRem = code / 243
        val avail = IntArray(6) { it }
        var availLen = 6
        for (i in 0 until 6) {
            val idx = pRem / FACT6[i]
            pRem %= FACT6[i]
            permOut[i] = avail[idx]
            for (k in idx until availLen - 1) avail[k] = avail[k + 1]
            availLen--
        }
    }

    private class LL6CornerTable(
        val macros: Array<List<MegaminxMove>>,
        val dist: ShortArray,
        val parentMacro: ByteArray
    )

    private val LL6_TABLE: LL6CornerTable by lazy {
        // Discover all pure 8- and 10-move 3-cycle commutators touching ONLY LL6_SLOTS (0 edges!)
        // Because h1 = (R, DR, DFR) touches DR (shared by R & BR) and DFR (shared by R & F),
        // triggers from R, BR, and F reach h1 in DIFFERENT mod-3 twist frames, generating all 87,480 states!
        data class CandMacro(val moves: List<MegaminxMove>, val localDst: IntArray, val localOri: IntArray)
        val bestBySig = LinkedHashMap<String, CandMacro>()

        val upperAnchors = listOf(MegaminxFace.R, MegaminxFace.BR, MegaminxFace.F)
        val lowerSides = listOf(MegaminxFace.DR, MegaminxFace.DFR)
        val powers = intArrayOf(1, -1, 2, -2)

        for (a in upperAnchors) {
            for (b in lowerSides) {
                if (b !in a.neighbors) continue
                for (pa in powers) {
                    val ma = powerMoves(a, pa)
                    val maInv = powerMoves(a, -pa)
                    for (pb in powers) {
                        val mb = powerMoves(b, pb)
                        val mbInv = powerMoves(b, -pb)
                        val ins = ma + mb + maInv
                        val insInv = ma + mbInv + maInv
                        for (ur in powers) {
                            val uM = powerMoves(U_FACE, ur)
                            val uMInv = powerMoves(U_FACE, -ur)
                            for (raw in listOf(ins + uM + insInv + uMInv, uM + ins + uMInv + insInv)) {
                                val clean = simplifyMoves(raw)
                                if (clean.isEmpty() || clean.size > 12) continue
                                val eff = computeEffect(clean)
                                if (eff.movedEdges.isNotEmpty() || eff.movedCorners.isEmpty()) continue
                                if (eff.movedCorners.any { it !in LL6_SET }) continue
                                val lDst = IntArray(6) { i -> LL6_INDEX_OF[eff.cornerDst[LL6_SLOTS[i]]] }
                                val lOri = IntArray(6) { i -> eff.cornerOri[LL6_SLOTS[i]] }
                                val sig = (0 until 6).joinToString(",") { "${lDst[it]}:${lOri[it]}" }
                                val prev = bestBySig[sig]
                                if (prev == null || clean.size < prev.moves.size) {
                                    bestBySig[sig] = CandMacro(clean, lDst, lOri)
                                }
                            }
                        }
                    }
                }
            }
        }

        val cands = bestBySig.values.sortedBy { it.moves.size }
        check(cands.size in 8..127) { "Unexpected LL6 macro count: ${cands.size}" }
        val macros = cands.map { it.moves }.toTypedArray()
        val lDsts = cands.map { it.localDst }.toTypedArray()
        val lOris = cands.map { it.localOri }.toTypedArray()
        val costs = IntArray(macros.size) { macros[it].size }

        val dist = ShortArray(LL6_CODE_SPACE) { Short.MAX_VALUE }
        val parentMacro = ByteArray(LL6_CODE_SPACE) { -1 }
        val maxBucket = 112
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }

        val rootCode = encodeLL6(intArrayOf(0, 1, 2, 3, 4, 5), IntArray(6))
        dist[rootCode] = 0
        buckets[0].add(rootCode)
        var visited = 0

        val curP = IntArray(6)
        val curO = IntArray(6)
        val prevP = IntArray(6)
        val prevO = IntArray(6)

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val sCode = q.removeFirst()
                if (dist[sCode].toInt() != d) continue
                visited++
                decodeLL6(sCode, curP, curO)
                for (mi in macros.indices) {
                    val dst = lDsts[mi]
                    val oriD = lOris[mi]
                    // If P --macro--> S: S.perm[dst[i]] = P.perm[i], S.ori[dst[i]] = (P.ori[i] + oriD[i]) % 3
                    for (i in 0 until 6) {
                        val ni = dst[i]
                        prevP[i] = curP[ni]
                        prevO[i] = (curO[ni] + 3 - oriD[i]) % 3
                    }
                    val pCode = encodeLL6(prevP, prevO)
                    val nd = d + costs[mi]
                    if (nd < dist[pCode].toInt() && nd < maxBucket) {
                        dist[pCode] = nd.toShort()
                        parentMacro[pCode] = mi.toByte()
                        buckets[nd].add(pCode)
                    }
                }
            }
            if (visited == 87480) break
        }
        check(visited == 87480) { "Expected 87480 reachable LL6 corner states, visited $visited" }
        LL6CornerTable(macros, dist, parentMacro)
    }

    private fun solveLL6Corners(ps: PieceState): List<MegaminxMove>? {
        val table = LL6_TABLE
        val out = ArrayList<MegaminxMove>(32)
        val rootCode = encodeLL6(intArrayOf(0, 1, 2, 3, 4, 5), IntArray(6))
        val localP = IntArray(6)
        val localO = IntArray(6)
        var guard = 0
        while (guard++ < 12) {
            for (i in 0 until 6) {
                val slot = LL6_SLOTS[i]
                val pid = ps.cPerm[slot]
                val lid = LL6_INDEX_OF[pid]
                if (lid < 0) return null
                localP[i] = lid
                localO[i] = ps.cOri[slot]
            }
            val code = encodeLL6(localP, localO)
            if (code == rootCode) return out
            val mi = table.parentMacro[code].toInt()
            if (mi < 0) return null
            val seq = table.macros[mi]
            applySeq(ps, seq)
            out.addAll(seq)
        }
        return null
    }

    // ---- S2L Block-Building Beam Search Engine ----

    private fun buildSafeStageMacros(
        lockedEdges: Set<Int>,
        lockedCorners: Set<Int>,
        protectH1InLL6: Boolean
    ): List<MacroEffect> {
        val bestBySig = LinkedHashMap<String, MacroEffect>(96)

        fun isSafe(eff: MacroEffect): Boolean {
            for (e in lockedEdges) {
                if (eff.edgeDst[e] != e || eff.edgeOri[e] != 0) return false
            }
            for (c in lockedCorners) {
                if (eff.cornerDst[c] != c || eff.cornerOri[c] != 0) return false
            }
            if (protectH1InLL6) {
                // Any slot mapping into h1 must come from LL6_SET so h1 never acquires a solved non-LL6 corner
                // (In fact, keeping cornerDst[h1] in LL6_SET and preimage(h1) in LL6_SET guarantees LL6 invariance!)
                for (s in 0 until 20) {
                    if (eff.cornerDst[s] == LL6_H1_SLOT && s !in LL6_SET) return false
                }
            }
            return eff.movedEdges.isNotEmpty() || eff.movedCorners.isNotEmpty()
        }

        fun register(eff: MacroEffect) {
            if (!isSafe(eff)) return
            val sig = buildString(eff.movedEdges.size * 6 + eff.movedCorners.size * 6) {
                for (e in eff.movedEdges) append('E').append(e).append('>').append(eff.edgeDst[e]).append(':').append(eff.edgeOri[e]).append(';')
                for (c in eff.movedCorners) append('C').append(c).append('>').append(eff.cornerDst[c]).append(':').append(eff.cornerOri[c]).append(';')
            }
            val prev = bestBySig[sig]
            if (prev == null || eff.cost < prev.cost) {
                bestBySig[sig] = eff
            }
        }

        // 1. Completely free single-face powers (cost 1 or 2)
        val freeFaces = ArrayList<MegaminxFace>(12)
        val lockedTouchFaces = ArrayList<MegaminxFace>(12)
        for (f in FACES) {
            val fEdges = MegaminxState.FACE_EDGES[f.ordinal]
            val fCorners = MegaminxState.FACE_CORNERS[f.ordinal]
            val touchesLock = fEdges.any { it in lockedEdges } ||
                fCorners.any { it in lockedCorners } ||
                (protectH1InLL6 && LL6_H1_SLOT in fCorners)
            if (!touchesLock) {
                freeFaces.add(f)
                for (eff in FACE_POWER_EFFECTS[f.ordinal]) register(eff)
            } else {
                // Only consider trigger faces that still have at least 2 unlocked pieces
                val unlockedCnt = fEdges.count { it !in lockedEdges } + fCorners.count { it !in lockedCorners }
                if (unlockedCnt >= 2) lockedTouchFaces.add(f)
            }
        }

        // 2. 3-to-5-move conjugate triggers: t^p + free^q + t^-p (MUST include p = ±2 = 144° to reach bottom V-slots of pentagons!)
        val freeSet = freeFaces.toSet()
        for (t in lockedTouchFaces) {
            for (u in t.neighbors) {
                if (u !in freeSet) continue
                for (pt in intArrayOf(1, -1, 2, -2)) {
                    val mt = powerMoves(t, pt)
                    val mtInv = powerMoves(t, -pt)
                    for (pu in intArrayOf(1, -1, 2, -2)) {
                        val seq = mt + powerMoves(u, pu) + mtInv
                        register(computeEffect(seq))
                    }
                }
            }
        }

        // 3. Include U_EDGE_MACROS (e.g. F R U R' U' F') whenever safe (critical for final F2L edge flip!)
        for (m in U_EDGE_MACROS) register(m)

        return bestBySig.values.sortedBy { it.cost }
    }

    /**
     * Exact 60-state optimal bucketed Dijkstra for placing a single edge [eId] into ([goalSlot], [goalOri])
     * using [ops] (all strictly preserving lockedEdges and lockedCorners). Runs in < 0.02 ms!
     */
    private fun solveExactEdgeDijkstra(
        start: PieceState,
        eId: Int,
        goalSlot: Int,
        goalOri: Int,
        ops: List<MacroEffect>
    ): List<MegaminxMove>? {
        val (s0, o0) = start.findEdge(eId)
        val startKey = s0 * 2 + o0
        val goalKey = goalSlot * 2 + goalOri
        if (startKey == goalKey) return emptyList()
        if (ops.isEmpty()) return null

        val maxB = 64
        val dist = IntArray(60) { Int.MAX_VALUE }
        val parentKey = IntArray(60) { -1 }
        val parentOp = IntArray(60) { -1 }
        val buckets = Array(maxB) { ArrayDeque<Int>() }
        dist[startKey] = 0
        buckets[0].add(startKey)

        for (d in 0 until maxB) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val k = q.removeFirst()
                if (dist[k] != d) continue
                if (k == goalKey) {
                    val chunks = ArrayList<List<MegaminxMove>>(8)
                    var cur = goalKey
                    while (cur != startKey) {
                        chunks.add(ops[parentOp[cur]].moves)
                        cur = parentKey[cur]
                    }
                    val out = ArrayList<MegaminxMove>(d)
                    for (i in chunks.lastIndex downTo 0) out.addAll(chunks[i])
                    return out
                }
                val sl = k ushr 1
                val or = k and 1
                for (oi in ops.indices) {
                    val op = ops[oi]
                    val nSl = op.edgeDst[sl]
                    val nOr = or xor op.edgeOri[sl]
                    if (nSl == sl && nOr == or) continue
                    val nk = nSl * 2 + nOr
                    val nd = d + op.cost
                    if (nd < dist[nk] && nd < maxB) {
                        dist[nk] = nd
                        parentKey[nk] = k
                        parentOp[nk] = oi
                        buckets[nd].add(nk)
                    }
                }
            }
        }
        return null
    }

    /**
     * Exact 3,600-state optimal bucketed Dijkstra for jointly placing edge [eId] into ([goalESlot], [goalEOri])
     * AND corner [cId] into ([goalCSlot], [goalCOri]) in minimum single-turn moves using [ops].
     * Zero PieceState allocations; runs in ~0.2 ms and finds the mathematically shortest pair solution!
     */
    private fun solveExactPairDijkstra(
        start: PieceState,
        eId: Int,
        cId: Int,
        goalESlot: Int,
        goalEOri: Int,
        goalCSlot: Int,
        goalCOri: Int,
        ops: List<MacroEffect>
    ): List<MegaminxMove>? {
        val (es0, eo0) = start.findEdge(eId)
        val (cs0, co0) = start.findCorner(cId)
        val startKey = (es0 * 2 + eo0) * 60 + (cs0 * 3 + co0)
        val goalKey = (goalESlot * 2 + goalEOri) * 60 + (goalCSlot * 3 + goalCOri)
        if (startKey == goalKey) return emptyList()
        if (ops.isEmpty()) return null

        val maxB = 96
        val dist = IntArray(3600) { Int.MAX_VALUE }
        val parentKey = IntArray(3600) { -1 }
        val parentOp = IntArray(3600) { -1 }
        val buckets = Array(maxB) { ArrayDeque<Int>() }
        dist[startKey] = 0
        buckets[0].add(startKey)

        for (d in 0 until maxB) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val k = q.removeFirst()
                if (dist[k] != d) continue
                if (k == goalKey) {
                    val chunks = ArrayList<List<MegaminxMove>>(12)
                    var cur = goalKey
                    while (cur != startKey) {
                        chunks.add(ops[parentOp[cur]].moves)
                        cur = parentKey[cur]
                    }
                    val out = ArrayList<MegaminxMove>(d)
                    for (i in chunks.lastIndex downTo 0) out.addAll(chunks[i])
                    return out
                }
                val eKey = k / 60
                val cKey = k % 60
                val eSl = eKey ushr 1
                val eOr = eKey and 1
                val cSl = cKey / 3
                val cOr = cKey % 3
                for (oi in ops.indices) {
                    val op = ops[oi]
                    val neSl = op.edgeDst[eSl]
                    val ncSl = op.cornerDst[cSl]
                    val neOr = eOr xor op.edgeOri[eSl]
                    val ncOr = (cOr + op.cornerOri[cSl]) % 3
                    if (neSl == eSl && neOr == eOr && ncSl == cSl && ncOr == cOr) continue
                    val nk = (neSl * 2 + neOr) * 60 + (ncSl * 3 + ncOr)
                    val nd = d + op.cost
                    if (nd < dist[nk] && nd < maxB) {
                        dist[nk] = nd
                        parentKey[nk] = k
                        parentOp[nk] = oi
                        buckets[nd].add(nk)
                    }
                }
            }
        }
        return null
    }

    private val TWELVE_D_MAPS: List<IntArray> by lazy {
        FACES.indices.map { targetD -> ALL_DODEC_MAPS.first { it[D_FACE.ordinal] == targetD } }
    }

    private fun conjugatePieceState(ps: PieceState, map: IntArray): PieceState {
        val invMap = IntArray(12)
        for (i in 0 until 12) invMap[map[i]] = i

        val outEPerm = IntArray(30)
        val outEOri = IntArray(30)
        for (le in 0 until 30) {
            val lf0 = EDGE_STICKERS[le][0] / 11
            val lf1 = EDGE_STICKERS[le][1] / 11
            val (pe, slotOri) = EDGE_LOOKUP.getValue(map[lf0] * 16 + map[lf1])
            val pp = ps.ePerm[pe]
            val ppOri = ps.eOri[pe]
            val s = SOLVED_EDGE_COLORS[pp]
            val c0 = invMap[s[slotOri xor ppOri]]
            val c1 = invMap[s[1 xor slotOri xor ppOri]]
            val (lp, lOri) = EDGE_LOOKUP.getValue(c0 * 16 + c1)
            outEPerm[le] = lp
            outEOri[le] = lOri
        }

        val outCPerm = IntArray(20)
        val outCOri = IntArray(20)
        for (lc in 0 until 20) {
            val lf0 = CORNER_STICKERS[lc][0] / 11
            val lf1 = CORNER_STICKERS[lc][1] / 11
            val lf2 = CORNER_STICKERS[lc][2] / 11
            val (pc, slotOri) = CORNER_LOOKUP.getValue((map[lf0] shl 8) or (map[lf1] shl 4) or map[lf2])
            val pp = ps.cPerm[pc]
            val ppOri = ps.cOri[pc]
            val s = SOLVED_CORNER_COLORS[pp]
            val shift = (slotOri + ppOri) % 3
            val c0 = invMap[s[(3 - shift) % 3]]
            val c1 = invMap[s[(4 - shift) % 3]]
            val c2 = invMap[s[(5 - shift) % 3]]
            val (lp, lOri) = CORNER_LOOKUP.getValue((c0 shl 8) or (c1 shl 4) or c2)
            outCPerm[lc] = lp
            outCOri[lc] = lOri
        }
        return PieceState(outEPerm, outEOri, outCPerm, outCOri)
    }

    private fun unmapMoves(moves: List<MegaminxMove>, map: IntArray): List<MegaminxMove> =
        moves.map { MegaminxMove.of(FACES[map[it.face.ordinal]], it.clockwise) }

    /**
     * Full S2L + Exact-LL pipeline:
     * - Lower Hemisphere: Beam Width 4 for D-Star & D-F2L.
     * - Upper Shell: 5-way cyclic U-rotation search (ROT_U_MAPS), Direct Face L (+ park fallback),
     *   2-order mirror Face F.
     * - Last Layer: Exact 1,296-state U-OLL + 3,600-state U-PLL (with LL6 fallback).
     */
    private fun solveS2LAndExactLL(initial: PieceState): Pair<List<MegaminxMove>, List<MegaminxMove>>? {
        data class LowerNode(
            val ps: PieceState,
            val moves: List<MegaminxMove>,
            val lockedE: Set<Int>,
            val lockedC: Set<Int>,
            val remEdges: List<Int>,
            val remPairs: List<Pair<Int, Int>>,
            val cleanLen: Int
        )

        fun stateKey(p: PieceState, le: Set<Int>, lc: Set<Int>): Long {
            var h = 1469598103934665603L
            for (e in le) h = (h xor (e.toLong() + 1L)) * 1099511628211L
            for (c in lc) h = (h xor (c.toLong() + 41L)) * 1099511628211L
            for (i in 0 until 30) h = (h xor (p.ePerm[i] * 2 + p.eOri[i]).toLong()) * 1099511628211L
            for (i in 0 until 20) h = (h xor (p.cPerm[i] * 3 + p.cOri[i]).toLong()) * 1099511628211L
            return h
        }

        // 1. D-Star (5 D-edges, beam width 4)
        val starInit = MegaminxState.FACE_EDGES[D_FACE.ordinal].toList()
        var starBeam = listOf(LowerNode(initial.copy(), emptyList(), emptySet(), emptySet(), starInit, emptyList(), 0))
        repeat(5) {
            val nextRaw = ArrayList<LowerNode>(starBeam.size * 5)
            for (node in starBeam) {
                val ops = buildSafeStageMacros(node.lockedE, node.lockedC, protectH1InLL6 = false)
                for (i in node.remEdges.indices) {
                    val eId = node.remEdges[i]
                    val seq = solveExactEdgeDijkstra(node.ps, eId, eId, 0, ops) ?: continue
                    val nPs = node.ps.copy()
                    applySeq(nPs, seq)
                    val nMoves = node.moves + seq
                    val nLockedE = node.lockedE + eId
                    val nRem = node.remEdges.toMutableList().apply { removeAt(i) }
                    nextRaw.add(LowerNode(nPs, nMoves, nLockedE, node.lockedC, nRem, emptyList(), simplifyMoves(nMoves).size))
                }
            }
            if (nextRaw.isEmpty()) return null
            val dedup = HashMap<Long, LowerNode>(nextRaw.size * 2)
            for (cand in nextRaw) {
                val k = stateKey(cand.ps, cand.lockedE, cand.lockedC)
                val prev = dedup[k]
                if (prev == null || cand.cleanLen < prev.cleanLen) dedup[k] = cand
            }
            starBeam = dedup.values.sortedBy { it.cleanLen }.take(4)
        }

        // 2. D-F2L (5 lower corner-edge pairs around D, beam width 4)
        val lowerBelt = arrayOf(MegaminxFace.DFR, MegaminxFace.DR, MegaminxFace.B, MegaminxFace.DL, MegaminxFace.DFL)
        val f2lInit = ArrayList<Pair<Int, Int>>(5)
        for (i in 0 until 5) {
            val fA = lowerBelt[i]
            val fB = lowerBelt[(i + 1) % 5]
            f2lInit.add(edgeBetween(fA, fB) to cornerBetween(D_FACE, fA, fB))
        }
        var f2lBeam = starBeam.map { it.copy(remPairs = f2lInit) }
        repeat(5) {
            val nextRaw = ArrayList<LowerNode>(f2lBeam.size * 5)
            for (node in f2lBeam) {
                val ops = buildSafeStageMacros(node.lockedE, node.lockedC, protectH1InLL6 = false)
                for (i in node.remPairs.indices) {
                    val (eId, cId) = node.remPairs[i]
                    val seq = solveExactPairDijkstra(node.ps, eId, cId, eId, 0, cId, 0, ops) ?: continue
                    val nPs = node.ps.copy()
                    applySeq(nPs, seq)
                    val nMoves = node.moves + seq
                    val nLockedE = node.lockedE + eId
                    val nLockedC = node.lockedC + cId
                    val nRem = node.remPairs.toMutableList().apply { removeAt(i) }
                    nextRaw.add(LowerNode(nPs, nMoves, nLockedE, nLockedC, emptyList(), nRem, simplifyMoves(nMoves).size))
                }
            }
            if (nextRaw.isEmpty()) return null
            val dedup = HashMap<Long, LowerNode>(nextRaw.size * 2)
            for (cand in nextRaw) {
                val k = stateKey(cand.ps, cand.lockedE, cand.lockedC)
                val prev = dedup[k]
                if (prev == null || cand.cleanLen < prev.cleanLen) dedup[k] = cand
            }
            f2lBeam = dedup.values.sortedBy { it.cleanLen }.take(4)
        }

        val topLowers = f2lBeam.take(2)
        var bestResult: Pair<List<MegaminxMove>, List<MegaminxMove>>? = null
        var bestTotal = Int.MAX_VALUE

        for (lower in topLowers) {
            for (uMap in ROT_U_MAPS) {
                val rotLower = conjugatePieceState(lower.ps, uMap)
                val res = solveUpperShellAndLL(rotLower, lower.lockedE.mapTo(LinkedHashSet()) { it }, lower.lockedC.mapTo(LinkedHashSet()) { it }, lower.ps, uMap)
                    ?: continue
                val upperUnmapped = unmapMoves(res.first, uMap)
                val llUnmapped = unmapMoves(res.second, uMap)
                val s2l = lower.moves + upperUnmapped
                val total = simplifyMoves(s2l + llUnmapped).size
                if (total < bestTotal) {
                    bestTotal = total
                    bestResult = s2l to llUnmapped
                }
            }
        }
        return bestResult
    }

    private fun solveUpperShellAndLL(
        startPs: PieceState,
        @Suppress("UNUSED_PARAMETER") unusedE: Set<Int>,
        @Suppress("UNUSED_PARAMETER") unusedC: Set<Int>,
        @Suppress("UNUSED_PARAMETER") unusedOrig: PieceState,
        @Suppress("UNUSED_PARAMETER") unusedMap: IntArray
    ): Pair<List<MegaminxMove>, List<MegaminxMove>>? {
        val ps = startPs.copy()
        val upperMoves = ArrayList<MegaminxMove>(100)
        // Compute solved lower hemisphere edges/corners in the rotated frame
        val lockedE = LinkedHashSet<Int>(32)
        val lockedC = LinkedHashSet<Int>(20)
        for (e in MegaminxState.FACE_EDGES[D_FACE.ordinal]) lockedE.add(e)
        val lowerBelt = arrayOf(MegaminxFace.DFR, MegaminxFace.DR, MegaminxFace.B, MegaminxFace.DL, MegaminxFace.DFL)
        for (i in 0 until 5) {
            val fA = lowerBelt[i]; val fB = lowerBelt[(i + 1) % 5]
            lockedE.add(edgeBetween(fA, fB))
            lockedC.add(cornerBetween(D_FACE, fA, fB))
        }

        fun solveEdgeExact(eId: Int): Boolean {
            val ops = buildSafeStageMacros(lockedE, lockedC, protectH1InLL6 = false)
            val seq = solveExactEdgeDijkstra(ps, eId, eId, 0, ops) ?: return false
            applySeq(ps, seq)
            upperMoves.addAll(seq)
            lockedE.add(eId)
            return true
        }

        fun solvePairExact(eId: Int, cId: Int): Boolean {
            val ops = buildSafeStageMacros(lockedE, lockedC, protectH1InLL6 = false)
            val seq = solveExactPairDijkstra(ps, eId, cId, eId, 0, cId, 0, ops) ?: return false
            applySeq(ps, seq)
            upperMoves.addAll(seq)
            lockedE.add(eId)
            lockedC.add(cId)
            return true
        }

        // Block 1: BR
        if (!solveEdgeExact(edgeBetween(MegaminxFace.BR, MegaminxFace.B))) return null
        if (!solvePairExact(
                edgeBetween(MegaminxFace.BR, MegaminxFace.DR),
                cornerBetween(MegaminxFace.BR, MegaminxFace.DR, MegaminxFace.B)
            )
        ) return null

        // Block 2: BL
        if (!solveEdgeExact(edgeBetween(MegaminxFace.BL, MegaminxFace.B))) return null
        if (!solvePairExact(
                edgeBetween(MegaminxFace.BL, MegaminxFace.BR),
                cornerBetween(MegaminxFace.BL, MegaminxFace.BR, MegaminxFace.B)
            )
        ) return null
        if (!solvePairExact(
                edgeBetween(MegaminxFace.BL, MegaminxFace.DL),
                cornerBetween(MegaminxFace.BL, MegaminxFace.B, MegaminxFace.DL)
            )
        ) return null

        // Block 3: R (solves LL6_H1_SLOT too!)
        if (!solveEdgeExact(edgeBetween(MegaminxFace.R, MegaminxFace.DR))) return null
        if (!solvePairExact(
                edgeBetween(MegaminxFace.R, MegaminxFace.BR),
                cornerBetween(MegaminxFace.R, MegaminxFace.DR, MegaminxFace.BR)
            )
        ) return null
        if (!solvePairExact(edgeBetween(MegaminxFace.R, MegaminxFace.DFR), LL6_H1_SLOT)) return null

        // Block 4: L — Direct Path A (both pair orders) vs Park Path B (if needed or shorter)
        val lEBl = edgeBetween(MegaminxFace.L, MegaminxFace.BL)
        val lEDl = edgeBetween(MegaminxFace.L, MegaminxFace.DL)
        val lCBl = cornerBetween(MegaminxFace.L, MegaminxFace.BL, MegaminxFace.DL)
        val lEDfl = edgeBetween(MegaminxFace.L, MegaminxFace.DFL)
        val lCDfl = cornerBetween(MegaminxFace.L, MegaminxFace.DL, MegaminxFace.DFL)

        var bestLSeq: List<MegaminxMove>? = null
        var bestLPs: PieceState? = null
        var bestLLen = Int.MAX_VALUE

        // Direct Path A: solve (L, DL) first, then both orders of the two pairs
        run {
            val baseA = ps.copy()
            val opsDl = buildSafeStageMacros(lockedE, lockedC, protectH1InLL6 = false)
            val dlSeq = solveExactEdgeDijkstra(baseA, lEDl, lEDl, 0, opsDl)
            if (dlSeq != null) {
                applySeq(baseA, dlSeq)
                val pairOrders = listOf(
                    listOf(lEBl to lCBl, lEDfl to lCDfl),
                    listOf(lEDfl to lCDfl, lEBl to lCBl)
                )
                for (order in pairOrders) {
                    val tPs = baseA.copy()
                    val tE = LinkedHashSet<Int>(lockedE).apply { add(lEDl) }
                    val tC = LinkedHashSet<Int>(lockedC)
                    val tMoves = ArrayList<MegaminxMove>(dlSeq)
                    var ok = true
                    for ((pe, pc) in order) {
                        val opsP = buildSafeStageMacros(tE, tC, protectH1InLL6 = false)
                        val seqP = solveExactPairDijkstra(tPs, pe, pc, pe, 0, pc, 0, opsP)
                        if (seqP == null) { ok = false; break }
                        applySeq(tPs, seqP)
                        tMoves.addAll(seqP)
                        tE.add(pe); tC.add(pc)
                    }
                    if (ok && tMoves.size < bestLLen) {
                        bestLLen = tMoves.size
                        bestLSeq = tMoves
                        bestLPs = tPs
                    }
                }
            }
        }

        // Park Path B (fallback or if Direct Path A > 28 moves)
        if (bestLSeq == null || bestLLen > 28) {
            val tPs = ps.copy()
            val tMoves = ArrayList<MegaminxMove>(36)
            val opsL0 = buildSafeStageMacros(lockedE, lockedC, protectH1InLL6 = false)
            val eBlSeq = solveExactEdgeDijkstra(tPs, lEBl, lEBl, 0, opsL0)
            if (eBlSeq != null) {
                applySeq(tPs, eBlSeq); tMoves.addAll(eBlSeq)
                val park2Eff = FACE_POWER_EFFECTS[MegaminxFace.L.ordinal].first { it.edgeDst[lEBl] == lEDfl }
                val unpark2Moves = park2Eff.moves.asReversed().map { it.inverse() }
                val unpark2Eff = computeEffect(unpark2Moves)
                applySeq(tPs, park2Eff.moves); tMoves.addAll(park2Eff.moves)

                val preSlotDl = (0 until 30).first { unpark2Eff.edgeDst[it] == lEDl }
                val preOriDl = unpark2Eff.edgeOri[preSlotDl]
                val preSlotCBl = (0 until 20).first { unpark2Eff.cornerDst[it] == lCBl }
                val preOriCBl = (3 - unpark2Eff.cornerOri[preSlotCBl]) % 3

                val tempLockedE = LinkedHashSet<Int>(lockedE).apply { add(lEDfl) }
                val opsFU = buildSafeStageMacros(tempLockedE, lockedC, protectH1InLL6 = false)
                val prePairSeq = solveExactPairDijkstra(tPs, lEDl, lCBl, preSlotDl, preOriDl, preSlotCBl, preOriCBl, opsFU)
                if (prePairSeq != null) {
                    applySeq(tPs, prePairSeq); tMoves.addAll(prePairSeq)
                    applySeq(tPs, unpark2Moves); tMoves.addAll(unpark2Moves)
                    if (tPs.ePerm[lEBl] == lEBl && tPs.eOri[lEBl] == 0 &&
                        tPs.ePerm[lEDl] == lEDl && tPs.eOri[lEDl] == 0 &&
                        tPs.cPerm[lCBl] == lCBl && tPs.cOri[lCBl] == 0
                    ) {
                        val tE = LinkedHashSet<Int>(lockedE).apply { add(lEBl); add(lEDl) }
                        val tC = LinkedHashSet<Int>(lockedC).apply { add(lCBl) }
                        val opsLast = buildSafeStageMacros(tE, tC, protectH1InLL6 = false)
                        val lastSeq = solveExactPairDijkstra(tPs, lEDfl, lCDfl, lEDfl, 0, lCDfl, 0, opsLast)
                        if (lastSeq != null) {
                            applySeq(tPs, lastSeq); tMoves.addAll(lastSeq)
                            if (tMoves.size < bestLLen) {
                                bestLLen = tMoves.size
                                bestLSeq = tMoves
                                bestLPs = tPs
                            }
                        }
                    }
                }
            }
        }

        val chosenLSeq = bestLSeq ?: return null
        val psAfterL = bestLPs ?: return null
        upperMoves.addAll(chosenLSeq)
        lockedE.add(lEBl); lockedE.add(lEDl); lockedE.add(lEDfl)
        lockedC.add(lCBl); lockedC.add(lCDfl)

        // Block 5: F — try BOTH mirror orders (DFR-first and DFL-first)
        val fOrderA = Triple(
            edgeBetween(MegaminxFace.F, MegaminxFace.DFR),
            listOf(
                edgeBetween(MegaminxFace.F, MegaminxFace.R) to cornerBetween(MegaminxFace.F, MegaminxFace.DFR, MegaminxFace.R),
                edgeBetween(MegaminxFace.F, MegaminxFace.DFL) to cornerBetween(MegaminxFace.F, MegaminxFace.DFL, MegaminxFace.DFR),
                edgeBetween(MegaminxFace.L, MegaminxFace.F) to cornerBetween(MegaminxFace.L, MegaminxFace.DFL, MegaminxFace.F)
            ),
            "A"
        )
        val fOrderB = Triple(
            edgeBetween(MegaminxFace.F, MegaminxFace.DFL),
            listOf(
                edgeBetween(MegaminxFace.L, MegaminxFace.F) to cornerBetween(MegaminxFace.L, MegaminxFace.DFL, MegaminxFace.F),
                edgeBetween(MegaminxFace.F, MegaminxFace.DFR) to cornerBetween(MegaminxFace.F, MegaminxFace.DFL, MegaminxFace.DFR),
                edgeBetween(MegaminxFace.F, MegaminxFace.R) to cornerBetween(MegaminxFace.F, MegaminxFace.DFR, MegaminxFace.R)
            ),
            "B"
        )

        var bestFSeq: List<MegaminxMove>? = null
        var bestFPs: PieceState? = null
        var bestFLen = Int.MAX_VALUE

        for ((firstEdge, pairs, _) in listOf(fOrderA, fOrderB)) {
            val tPs = psAfterL.copy()
            val tE = LinkedHashSet<Int>(lockedE)
            val tC = LinkedHashSet<Int>(lockedC)
            val tMoves = ArrayList<MegaminxMove>(40)
            val ops0 = buildSafeStageMacros(tE, tC, protectH1InLL6 = false)
            val e0 = solveExactEdgeDijkstra(tPs, firstEdge, firstEdge, 0, ops0) ?: continue
            applySeq(tPs, e0); tMoves.addAll(e0); tE.add(firstEdge)
            var ok = true
            for ((pe, pc) in pairs) {
                val opsP = buildSafeStageMacros(tE, tC, protectH1InLL6 = false)
                val seqP = solveExactPairDijkstra(tPs, pe, pc, pe, 0, pc, 0, opsP)
                if (seqP == null) { ok = false; break }
                applySeq(tPs, seqP); tMoves.addAll(seqP); tE.add(pe); tC.add(pc)
            }
            if (ok && tMoves.size < bestFLen) {
                bestFLen = tMoves.size
                bestFSeq = tMoves
                bestFPs = tPs
            }
        }

        val chosenFSeq = bestFSeq ?: return null
        val psDoneS2L = bestFPs ?: return null
        upperMoves.addAll(chosenFSeq)

        // Verify all 25 non-U edges and 14 non-LL6 corners are solved
        val uEdgeSet = U_EDGE_SLOTS.toSet()
        for (e in 0 until 30) {
            if (e !in uEdgeSet && (psDoneS2L.ePerm[e] != e || psDoneS2L.eOri[e] != 0)) return null
        }
        for (c in 0 until 20) {
            if (c !in LL6_SET && (psDoneS2L.cPerm[c] != c || psDoneS2L.cOri[c] != 0)) return null
        }

        // Last Layer: Exact U-OLL (1,296) + Exact U-PLL (3,600) when all 15 non-U corners are solved; fallback to LL6
        val llMoves = if (psDoneS2L.cPerm[LL6_H1_SLOT] == LL6_H1_SLOT && psDoneS2L.cOri[LL6_H1_SLOT] == 0) {
            solveExactU_OllPll(psDoneS2L)
        } else null

        val finalLL = llMoves ?: run {
            var bestLL: List<MegaminxMove>? = null
            var bestLLLen = Int.MAX_VALUE
            for (uPre in intArrayOf(0, 1, 2, -2, -1)) {
                val uPreMoves = powerMoves(U_FACE, uPre)
                val trial = psDoneS2L.copy()
                applySeq(trial, uPreMoves)
                val uPerm = IntArray(5) { i -> U_EDGE_INDEX_OF[trial.ePerm[U_EDGE_SLOTS[i]]] }
                if (uPerm.any { it < 0 }) continue
                val uOri = IntArray(5) { i -> trial.eOri[U_EDGE_SLOTS[i]] }
                val uSeq = U_LL_EDGE_TABLE[encodeUEdges(uPerm, uOri)] ?: continue
                applySeq(trial, uSeq)
                val cSeq = solveLL6Corners(trial) ?: continue
                if (!trial.isSolved()) continue
                val cand = simplifyMoves(uPreMoves + uSeq + cSeq)
                if (cand.size < bestLLLen) {
                    bestLLLen = cand.size
                    bestLL = cand
                }
            }
            bestLL
        } ?: return null

        return upperMoves to finalLL
    }

    // ---- Guaranteed Deterministic Fallback (Edges + 3-Style Corners) ----

    private val EDGE_SOLVE_ORDER: List<Int> by lazy {
        val uSet = U_EDGE_SLOTS.toSet()
        fun distFromU(eIdx: Int): Int {
            val s0 = EDGE_STICKERS[eIdx][0] / 11
            val s1 = EDGE_STICKERS[eIdx][1] / 11
            val yAvg = (FACES[s0].ny + FACES[s1].ny) * 0.5f
            return (yAvg * 1000f).toInt()
        }
        (0 until 30).filter { it !in uSet }.sortedBy { distFromU(it) }
    }

    private val EDGE_3_CYCLES: List<MacroEffect> by lazy {
        val seen = HashSet<String>()
        val out = ArrayList<MacroEffect>(256)
        val powers = intArrayOf(1, -1, 2, -2)
        for (a in FACES) {
            for (b in a.neighbors) {
                for (ka in powers) {
                    val ma = powerMoves(a, ka)
                    val maInv = powerMoves(a, -ka)
                    for (kb in powers) {
                        val mb = powerMoves(b, kb)
                        val mbInv = powerMoves(b, -kb)
                        val seq = ma + mb + maInv + mbInv
                        val eff = computeEffect(seq)
                        if (eff.movedEdges.size == 3) {
                            val sig = eff.movedEdges.joinToString(",") { "${it}->${eff.edgeDst[it]}:${eff.edgeOri[it]}" }
                            if (seen.add(sig)) out.add(eff)
                        }
                    }
                }
            }
        }
        out
    }

    private class CornerEngine(
        val h0: Int,
        val h1: Int,
        val cToT1: MacroEffect,
        val cFromT1: MacroEffect,
        val cToT1OriFromH0: Int,
        val cToT1OriFromH1: Int,
        val trappedCorners: Set<Int>,
        val setupToT1: Array<Array<List<MegaminxMove>?>>,
        val twistH0H1Pos: List<MegaminxMove>,
        val twistH0H1Neg: List<MegaminxMove>
    )

    private val CORNER_ENGINE_PRIMARY: CornerEngine by lazy {
        buildCornerEngine(preferredAnchor = MegaminxFace.R, preferredSide = MegaminxFace.DFR)
    }

    private val CORNER_ENGINE_ALT: CornerEngine by lazy {
        val avoid = CORNER_ENGINE_PRIMARY.trappedCorners
        buildCornerEngine(preferredAnchor = MegaminxFace.L, preferredSide = MegaminxFace.DFL, mustNotTrap = avoid)
    }

    private fun buildCornerEngine(
        preferredAnchor: MegaminxFace,
        preferredSide: MegaminxFace,
        mustNotTrap: Set<Int> = emptySet()
    ): CornerEngine {
        val candidates = ArrayList<Pair<MacroEffect, Triple<Int, Int, Int>>>()
        val anchors = listOf(preferredAnchor) + FACES.filter { it != U_FACE && it != D_FACE && it != preferredAnchor && U_FACE in it.neighbors }
        val uCornerSet = MegaminxState.FACE_CORNERS[U_FACE.ordinal].toSet()

        outer@ for (a in anchors) {
            val sides = listOf(preferredSide).filter { it in a.neighbors } +
                a.neighbors.filter { it != U_FACE && it !in U_FACE.neighbors && it != preferredSide }
            for (b in sides) {
                for (pa in intArrayOf(1, -1)) {
                    val ma = powerMoves(a, pa)
                    val maInv = powerMoves(a, -pa)
                    for (pb in intArrayOf(1, -1)) {
                        val mb = powerMoves(b, pb)
                        val mbInv = powerMoves(b, -pb)
                        val insert = ma + mb + maInv
                        val insertInv = ma + mbInv + maInv
                        for (ur in intArrayOf(1, 2, -2, -1)) {
                            val uM = powerMoves(U_FACE, ur)
                            val uMInv = powerMoves(U_FACE, -ur)
                            val seq = insert + uM + insertInv + uMInv
                            val eff = computeEffect(seq)
                            if (eff.movedEdges.isNotEmpty() || eff.movedCorners.size != 3) continue
                            val onU = eff.movedCorners.filter { it in uCornerSet }
                            val offU = eff.movedCorners.filter { it !in uCornerSet }
                            if (onU.size != 2 || offU.size != 1) continue
                            val h1 = offU[0]
                            val insEff = computeEffect(insert)
                            val h0 = onU.firstOrNull { it in insEff.movedCorners } ?: continue
                            val t1 = onU.first { it != h0 }
                            val forbidden = cornerFaces(h0) + cornerFaces(h1)
                            if (12 - forbidden.size < 7) continue
                            val trapped = (0 until 20).filter { c ->
                                c != h0 && c != h1 && c != t1 && cornerFaces(c).all { it in forbidden }
                            }.toSet()
                            if (mustNotTrap.isNotEmpty() && trapped.any { it in mustNotTrap }) continue
                            if (mustNotTrap.isNotEmpty() && mustNotTrap.any { it == h0 || it == h1 }) continue
                            candidates.add(eff to Triple(h0, t1, h1))
                            if (candidates.size >= 8) break@outer
                        }
                    }
                }
            }
        }

        for ((comm, triple) in candidates) {
            val (h0, t1, h1) = triple
            val commInv = computeEffect(comm.moves.asReversed().map { it.inverse() })
            val (cToT1, cFromT1) = if (comm.cornerDst[h0] == t1) comm to commInv else commInv to comm
            val oriFromH0 = cToT1.cornerOri[h0]
            val oriFromH1 = cFromT1.cornerOri[h1]

            val forbidden = cornerFaces(h0) + cornerFaces(h1)
            val freeFaces = FACES.filter { it !in forbidden }.toSet()
            val trapped = (0 until 20).filter { c ->
                c != h0 && c != h1 && c != t1 && cornerFaces(c).all { it in forbidden }
            }.toSet()

            val setupToT1 = Array(20) { arrayOfNulls<List<MegaminxMove>>(3) }
            val freeMoveEffects = freeFaces.flatMap { f ->
                listOf(SINGLE_MOVE_EFFECTS.getValue(MegaminxMove.of(f, true)), SINGLE_MOVE_EFFECTS.getValue(MegaminxMove.of(f, false)))
            }
            data class Node(val slot: Int, val ori: Int, val revMoves: List<MegaminxMove>)
            val q = ArrayDeque<Node>(64)
            q.add(Node(t1, 0, emptyList()))
            setupToT1[t1][0] = emptyList()
            while (q.isNotEmpty()) {
                val node = q.removeFirst()
                for (me in freeMoveEffects) {
                    val ns = me.cornerDst[node.slot]
                    val no = (node.ori + me.cornerOri[node.slot]) % 3
                    if (setupToT1[ns][no] == null) {
                        val seqToT1 = listOf(me.moves[0].inverse()) + node.revMoves
                        setupToT1[ns][no] = seqToT1
                        q.add(Node(ns, no, seqToT1))
                    }
                }
            }
            val missing = (0 until 20).any { c ->
                c != h0 && c != h1 && c !in trapped && (0 until 3).any { o -> setupToT1[c][o] == null }
            }
            if (missing) continue

            val sTwist = setupToT1[t1][2] ?: continue
            val sTwistInv = sTwist.asReversed().map { it.inverse() }
            val cM = comm.moves
            val cMInv = commInv.moves
            val w1 = cM + sTwist + cMInv + sTwistInv
            val w2 = cMInv + sTwistInv + cM + sTwist
            var twistPos: List<MegaminxMove>? = null
            var twistNeg: List<MegaminxMove>? = null
            for (cand in listOf(w1 + w2, w1 + w2.asReversed().map { it.inverse() }, sTwist + cM + sTwistInv + cMInv + sTwistInv + cMInv + sTwist + cM)) {
                val eff = computeEffect(cand)
                if (eff.movedEdges.isNotEmpty() || eff.movedCorners.size != 2) continue
                if (eff.cornerDst[h0] != h0 || eff.cornerDst[h1] != h1) continue
                val t0 = eff.cornerOri[h0]
                val t1o = eff.cornerOri[h1]
                if (t0 == 1 && t1o == 2) {
                    twistPos = cand; twistNeg = cand.asReversed().map { it.inverse() }; break
                } else if (t0 == 2 && t1o == 1) {
                    twistNeg = cand; twistPos = cand.asReversed().map { it.inverse() }; break
                }
            }
            if (twistPos == null || twistNeg == null) continue

            return CornerEngine(h0, h1, cToT1, cFromT1, oriFromH0, oriFromH1, trapped, setupToT1, twistPos, twistNeg)
        }
        error("Failed to build verified Megaminx CornerEngine")
    }

    private fun solveFallbackEdgesThenCorners(initial: PieceState): Pair<List<MegaminxMove>, List<MegaminxMove>>? {
        val ps = initial.copy()
        val edgeMoves = ArrayList<MegaminxMove>(200)
        val solvedEdges = HashSet<Int>(32)
        for (targetEdge in EDGE_SOLVE_ORDER) {
            val (curSlot, curOri) = ps.findEdge(targetEdge)
            if (curSlot != targetEdge || curOri != 0) {
                val seq = solveSingleEdgeDijkstra(curSlot, curOri, targetEdge, solvedEdges) ?: return null
                applySeq(ps, seq)
                edgeMoves.addAll(seq)
            }
            solvedEdges.add(targetEdge)
        }
        val uPerm = IntArray(5) { i -> U_EDGE_INDEX_OF[ps.ePerm[U_EDGE_SLOTS[i]]] }
        val uOri = IntArray(5) { i -> ps.eOri[U_EDGE_SLOTS[i]] }
        val uSeq = U_LL_EDGE_TABLE[encodeUEdges(uPerm, uOri)] ?: return null
        applySeq(ps, uSeq)
        edgeMoves.addAll(uSeq)

        val cornerMoves = ArrayList<MegaminxMove>(220)
        val primary = CORNER_ENGINE_PRIMARY
        val solvedCorners = HashSet<Int>(20)
        for (trapC in primary.trappedCorners) {
            val (slot, ori) = ps.findCorner(trapC)
            if (slot != trapC || ori != 0) {
                val altSeq = solveCornerWithEngine(ps, trapC, CORNER_ENGINE_ALT) ?: return null
                cornerMoves.addAll(altSeq)
            }
            solvedCorners.add(trapC)
        }
        // Solve up to 14 non-LL6 corners, then finish remaining 6 corners in 1 shot via LL6_TABLE!
        val nonLL6Targets = (0 until 20).filter { it !in LL6_SET && it !in solvedCorners && it != primary.h0 && it != primary.h1 }
        for (targetC in nonLL6Targets) {
            val seq = solveCornerWithEngine(ps, targetC, primary) ?: return null
            cornerMoves.addAll(seq)
            solvedCorners.add(targetC)
        }
        // If primary.h0 or primary.h1 wasn't in LL6_SET, solve it too before LL6
        val ll6Try = if ((0 until 20).all { it in LL6_SET || (ps.cPerm[it] == it && ps.cOri[it] == 0) }) {
            solveLL6Corners(ps)
        } else null
        if (ll6Try != null) {
            cornerMoves.addAll(ll6Try)
        } else {
            val restTargets = (0 until 20).filter { it != primary.h0 && it != primary.h1 && it !in solvedCorners }
            for (targetC in restTargets) {
                val seq = solveCornerWithEngine(ps, targetC, primary) ?: return null
                cornerMoves.addAll(seq)
                solvedCorners.add(targetC)
            }
            when (ps.cOri[primary.h0]) {
                1 -> { applySeq(ps, primary.twistH0H1Neg); cornerMoves.addAll(primary.twistH0H1Neg) }
                2 -> { applySeq(ps, primary.twistH0H1Pos); cornerMoves.addAll(primary.twistH0H1Pos) }
            }
        }
        return if (ps.isSolved()) edgeMoves to cornerMoves else null
    }

    private fun solveSingleEdgeDijkstra(
        startSlot: Int,
        startOri: Int,
        targetEdge: Int,
        solvedEdges: Set<Int>
    ): List<MegaminxMove>? {
        if (startSlot == targetEdge && startOri == 0) return emptyList()
        val safeOps = ArrayList<MacroEffect>(96)
        for (f in FACES) {
            if (MegaminxState.FACE_EDGES[f.ordinal].none { it in solvedEdges }) {
                safeOps.add(SINGLE_MOVE_EFFECTS.getValue(MegaminxMove.of(f, true)))
                safeOps.add(SINGLE_MOVE_EFFECTS.getValue(MegaminxMove.of(f, false)))
            }
        }
        for (eff in EDGE_3_CYCLES) if (eff.movedEdges.none { it in solvedEdges }) safeOps.add(eff)
        for (eff in U_EDGE_MACROS) if (eff.movedEdges.none { it in solvedEdges }) safeOps.add(eff)

        data class Node(val key: Int, val cost: Int, val path: List<MegaminxMove>)
        val startKey = startSlot * 2 + startOri
        val goalKey = targetEdge * 2
        val best = IntArray(60) { Int.MAX_VALUE }
        val pq = PriorityQueue<Node>(compareBy { it.cost })
        best[startKey] = 0
        pq.add(Node(startKey, 0, emptyList()))

        while (pq.isNotEmpty()) {
            val cur = pq.poll()!!
            if (cur.cost > best[cur.key]) continue
            if (cur.key == goalKey) return cur.path
            val slot = cur.key ushr 1
            val ori = cur.key and 1
            for (op in safeOps) {
                val ns = op.edgeDst[slot]
                if (ns == slot && op.edgeOri[slot] == 0) continue
                val no = ori xor op.edgeOri[slot]
                val nKey = ns * 2 + no
                val nCost = cur.cost + op.moves.size
                if (nCost < best[nKey]) {
                    best[nKey] = nCost
                    pq.add(Node(nKey, nCost, cur.path + op.moves))
                }
            }
        }
        return null
    }

    private fun solveCornerWithEngine(
        ps: PieceState,
        targetC: Int,
        engine: CornerEngine
    ): List<MegaminxMove>? {
        val out = ArrayList<MegaminxMove>(36)
        val (curSlot, curOri) = ps.findCorner(targetC)
        if (curSlot == targetC && curOri == 0) return out

        fun sendFromH0ToTarget(pieceCurOriAtH0: Int): List<MegaminxMove>? {
            val arrivingOri = (pieceCurOriAtH0 + engine.cToT1OriFromH0) % 3
            val reqOri = (3 - arrivingOri) % 3
            val setup = engine.setupToT1[targetC][reqOri] ?: return null
            val setupInv = setup.asReversed().map { it.inverse() }
            return setup + engine.cToT1.moves + setupInv
        }

        fun sendFromH1ToTarget(pieceCurOriAtH1: Int): List<MegaminxMove>? {
            val arrivingOri = (pieceCurOriAtH1 + engine.cToT1OriFromH1) % 3
            val reqOri = (3 - arrivingOri) % 3
            val setup = engine.setupToT1[targetC][reqOri] ?: return null
            val setupInv = setup.asReversed().map { it.inverse() }
            return setup + engine.cFromT1.moves + setupInv
        }

        if (curSlot == engine.h0) {
            val seq = sendFromH0ToTarget(curOri) ?: return null
            applySeq(ps, seq); out.addAll(seq)
        } else if (curSlot == engine.h1) {
            val seq = sendFromH1ToTarget(curOri) ?: return null
            applySeq(ps, seq); out.addAll(seq)
        } else {
            val extractSetup = engine.setupToT1[curSlot][0] ?: return null
            val extractInv = extractSetup.asReversed().map { it.inverse() }
            val extractSeq = extractSetup + engine.cFromT1.moves + extractInv
            applySeq(ps, extractSeq); out.addAll(extractSeq)
            val (_, newOri) = ps.findCorner(targetC)
            val insertSeq = sendFromH0ToTarget(newOri) ?: return null
            applySeq(ps, insertSeq); out.addAll(insertSeq)
        }
        return out
    }

    fun warmup() {
        U_LL_EDGE_TABLE.size
        LL6_TABLE.macros.size
        U_OLL_TABLE.macros.size
        U_PLL_TABLE.macros.size
    }

    // ---- Public Solve Entry Point ----

    fun solve(state: MegaminxState): MegaminxSolveResult {
        val t0 = System.nanoTime()
        if (state.isSolved()) return MegaminxSolveResult.AlreadySolved

        // 1. Validate color counts (11 each)
        val counts = state.colorCounts()
        val badColor = MegaminxColor.entries.firstOrNull { (counts[it] ?: 0) != 11 }
        if (badColor != null) {
            return MegaminxSolveResult.Error(
                1,
                "每种颜色必须恰好 11 格，当前「${badColor.displayName}」有 ${counts[badColor] ?: 0} 格"
            )
        }

        // 2. Validate 12 distinct center colors and proper dodecahedron rotation
        val centerColors = Array(12) { fOrd -> state.get(fOrd * 11) }
        if (centerColors.toSet().size != 12) {
            return MegaminxSolveResult.Error(1, "12 个中心块颜色必须互不相同")
        }
        val colorToCanonFace = IntArray(12) { -1 }
        ALL_DODEC_MAPS.firstOrNull { map ->
            FACES.indices.all { f -> centerColors[f] == FACES[map[f]].defaultColor }
        } ?: return MegaminxSolveResult.Error(1, "12 个中心块相对位置与标准五魔方不符")
        for (f in 0 until 12) {
            colorToCanonFace[centerColors[f].ordinal] = f
        }

        // 3. Parse 30 edges and 20 corners
        val ePerm = IntArray(30)
        val eOri = IntArray(30)
        val seenE = BooleanArray(30)
        var eOriSum = 0
        for (e in 0 until 30) {
            val c0 = colorToCanonFace[state.get(EDGE_STICKERS[e][0]).ordinal]
            val c1 = colorToCanonFace[state.get(EDGE_STICKERS[e][1]).ordinal]
            val hit = EDGE_LOOKUP[c0 * 16 + c1]
                ?: return MegaminxSolveResult.Error(2, "存在不可能的棱块配色，请核对录入")
            if (seenE[hit.first]) {
                return MegaminxSolveResult.Error(2, "存在重复的棱块，请核对录入")
            }
            seenE[hit.first] = true
            ePerm[e] = hit.first
            eOri[e] = hit.second
            eOriSum += hit.second
        }
        if (eOriSum % 2 != 0) {
            return MegaminxSolveResult.Error(3, "棱块朝向校验失败（存在奇数次翻转），请核对录入")
        }

        val cPerm = IntArray(20)
        val cOri = IntArray(20)
        val seenC = BooleanArray(20)
        var cOriSum = 0
        for (c in 0 until 20) {
            val c0 = colorToCanonFace[state.get(CORNER_STICKERS[c][0]).ordinal]
            val c1 = colorToCanonFace[state.get(CORNER_STICKERS[c][1]).ordinal]
            val c2 = colorToCanonFace[state.get(CORNER_STICKERS[c][2]).ordinal]
            val hit = CORNER_LOOKUP[(c0 shl 8) or (c1 shl 4) or c2]
                ?: return MegaminxSolveResult.Error(4, "存在不可能或镜像反转的角块配色，请核对录入")
            if (seenC[hit.first]) {
                return MegaminxSolveResult.Error(4, "存在重复的角块，请核对录入")
            }
            seenC[hit.first] = true
            cPerm[c] = hit.first
            cOri[c] = hit.second
            cOriSum += hit.second
        }
        if (cOriSum % 3 != 0) {
            return MegaminxSolveResult.Error(5, "角块色相校验失败，请核对录入")
        }
        if (!isEvenPerm(ePerm) || !isEvenPerm(cPerm)) {
            return MegaminxSolveResult.Error(6, "棱块或角块置换奇偶性非法，请核对录入")
        }

        val ps = PieceState(ePerm, eOri, cPerm, cOri)
        if (ps.isSolved()) return MegaminxSolveResult.AlreadySolved

        // Primary: Multi-orientation (top 4 D-faces out of 12) × 5-way cyclic Upper Shell + Exact OLL/PLL
        val dEdgeSlots = MegaminxState.FACE_EDGES[D_FACE.ordinal]
        val dCornerSlots = MegaminxState.FACE_CORNERS[D_FACE.ordinal]
        val idMap = IntArray(12) { it }
        val rankedMaps = TWELVE_D_MAPS.sortedByDescending { map ->
            val conj = conjugatePieceState(ps, map)
            var score = 0
            for (e in dEdgeSlots) if (conj.ePerm[e] == e && conj.eOri[e] == 0) score += 2
            for (c in dCornerSlots) if (conj.cPerm[c] == c && conj.cOri[c] == 0) score += 3
            score
        }.take(4).toMutableList()
        if (rankedMaps.none { it.contentEquals(idMap) }) {
            rankedMaps[rankedMaps.lastIndex] = idMap
        }

        var bestQuad: Quad? = null
        var bestTotalLen = Int.MAX_VALUE
        for (map in rankedMaps) {
            val conj = conjugatePieceState(ps, map)
            val res = solveS2LAndExactLL(conj) ?: continue
            val s1 = unmapMoves(res.first, map)
            val s2 = unmapMoves(res.second, map)
            val totalLen = simplifyMoves(s1 + s2).size
            if (totalLen < bestTotalLen && state.applyMoves(s1 + s2).isSolved()) {
                bestTotalLen = totalLen
                bestQuad = Quad(s1, s2, "S2L前两层", "顶层复原")
            }
        }

        val (stage1Raw, stage2Raw, s1Title, s2Title) = bestQuad ?: run {
            val fb = solveFallbackEdgesThenCorners(ps)
                ?: return MegaminxSolveResult.Error(7, "五魔方求解未收敛，请核对录入")
            Quad(fb.first, fb.second, "棱块", "角块")
        }

        // Simplify & cancel across stage boundary
        val combined = simplifyMoves(stage1Raw + stage2Raw)
        if (!state.applyMoves(combined).isSolved()) {
            return MegaminxSolveResult.Error(7, "五魔方求解验证未通过")
        }

        val s1Clean = simplifyMoves(stage1Raw)
        val splitIdx = s1Clean.size.coerceAtMost(combined.size)
        val stages = ArrayList<SolutionStage>(2)
        if (splitIdx > 0) {
            stages.add(SolutionStage(s1Title, 0, splitIdx, StageKind.CENTERS))
        }
        if (splitIdx < combined.size) {
            stages.add(SolutionStage(s2Title, splitIdx, combined.size, StageKind.REDUCED))
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return if (combined.isEmpty()) MegaminxSolveResult.AlreadySolved
        else MegaminxSolveResult.Success(combined, elapsedMs, stages)
    }

    private data class Quad(
        val first: List<MegaminxMove>,
        val second: List<MegaminxMove>,
        val t1: String,
        val t2: String
    )

    private fun applySeq(ps: PieceState, seq: List<MegaminxMove>) {
        for (mv in seq) ps.applyEffect(SINGLE_MOVE_EFFECTS.getValue(mv))
    }

    private fun isEvenPerm(p: IntArray): Boolean {
        var inv = 0
        for (i in p.indices) for (j in i + 1 until p.size) if (p[i] > p[j]) inv++
        return inv % 2 == 0
    }

    private fun simplifyMoves(moves: List<MegaminxMove>): List<MegaminxMove> {
        // Also commute non-adjacent Megaminx faces (two faces that are neither equal nor neighbors commute 100%!)
        val out = ArrayList<Pair<MegaminxFace, Int>>(moves.size)
        for (m in moves) {
            val delta = if (m.clockwise) 1 else 4
            // Scan backward across any commuting faces (faces not equal to m.face and not in m.face.neighbors)
            var mergeIdx = -1
            for (k in out.lastIndex downTo 0) {
                val prevFace = out[k].first
                if (prevFace == m.face) {
                    mergeIdx = k
                    break
                }
                if (prevFace in m.face.neighbors) {
                    break // Adjacent faces share an edge & 2 corners -> do not commute!
                }
            }
            if (mergeIdx >= 0) {
                val prevMod = out[mergeIdx].second
                val sum = (prevMod + delta) % 5
                if (sum == 0) {
                    out.removeAt(mergeIdx)
                } else {
                    out[mergeIdx] = m.face to sum
                }
            } else {
                out.add(m.face to delta)
            }
        }
        return expandMod5Pairs(out)
    }

    private fun expandMod5Pairs(pairs: List<Pair<MegaminxFace, Int>>): List<MegaminxMove> {
        val out = ArrayList<MegaminxMove>(pairs.size + 16)
        for ((f, mod) in pairs) {
            when (mod) {
                1 -> out.add(MegaminxMove.of(f, true))
                2 -> { out.add(MegaminxMove.of(f, true)); out.add(MegaminxMove.of(f, true)) }
                3 -> { out.add(MegaminxMove.of(f, false)); out.add(MegaminxMove.of(f, false)) }
                4 -> out.add(MegaminxMove.of(f, false))
            }
        }
        return out
    }
}
