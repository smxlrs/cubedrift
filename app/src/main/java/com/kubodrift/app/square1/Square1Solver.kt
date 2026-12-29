package com.kubodrift.app.square1

import com.kubodrift.app.cube.SolutionStage
import com.kubodrift.app.cube.StageKind
import java.util.PriorityQueue

sealed class Square1SolveResult {
    data object AlreadySolved : Square1SolveResult()
    data class Success(
        val moves: List<Square1Move>,
        val elapsedMs: Long,
        val stages: List<SolutionStage>
    ) : Square1SolveResult()

    data class Error(val code: Int, val message: String) : Square1SolveResult()
}

/**
 * High-efficiency pure-Kotlin Square-1 CSP + 3-Table solver (100% offline, zero external deps):
 * 1. Cubeshape + CSP (Cubeshape Parity) A* Multi-Arrival Search:
 *    Uses the exact optimal backward-BFS cubeshape table as an A* heuristic to collect up to 28
 *    distinct short paths arriving directly in EVEN piece parity (eliminating odd-parity detours!).
 * 2. Weighted Corner Table (S_8 = 40,320 states):
 *    Exact move+slice-weighted Dijkstra over all 15 canonical (3u, 3d) turns + 1-slice & 3-slice
 *    corner generators.
 * 3. Weighted Edge Table (A_8 = 20,160 states):
 *    Exact move+slice-weighted Dijkstra over runtime-verified 2-, 3-, and 4-slice non-cubeshape
 *    excursion edge macros (M2 / Opp-Opp / Adj-Adj / U / Z / H perms) conjugated across all 16 alignments.
 */
object Square1Solver {

    private const val SQ_EDGE_START = 0x6DB // 0b011011011011: edges at 0,3,6,9; corners at 1-2,4-5,7-8,10-11
    private const val SQ_CORN_START = 0xB6D // 0b101101101101: corners at 0-1,3-4,6-7,9-10; edges at 2,5,8,11
    private const val SLICEABLE_BITS = 0x41 // bits 0 and 6 must both be 1

    private const val FACT8 = 40320
    private val FACTS = intArrayOf(5040, 720, 120, 24, 6, 2, 1, 1)

    // Precomputed 64-entry reversal map for a 6-bit sliceable half-layer mask
    private val REV_HALF_MASK: IntArray by lazy {
        IntArray(64) { m ->
            if ((m and 1) == 0) {
                0
            } else {
                val widths = ArrayList<Int>(6)
                var pos = 0
                var valid = true
                while (pos < 6) {
                    if ((m and (1 shl pos)) == 0) {
                        valid = false
                        break
                    }
                    if (pos + 1 < 6 && (m and (1 shl (pos + 1))) == 0) {
                        widths.add(2)
                        pos += 2
                    } else {
                        widths.add(1)
                        pos += 1
                    }
                }
                if (!valid || pos != 6) {
                    0
                } else {
                    var rev = 0
                    var outPos = 0
                    for (i in widths.lastIndex downTo 0) {
                        rev = rev or (1 shl outPos)
                        outPos += widths[i]
                    }
                    rev
                }
            }
        }
    }

    private fun rotateMaskU(mask: Int, du: Int): Int {
        val s = ((du % 12) + 12) % 12
        return ((mask ushr s) or (mask shl (12 - s))) and 0xFFF
    }

    private fun rotateMaskD(mask: Int, dd: Int): Int {
        val s = ((dd % 12) + 12) % 12
        return ((mask shl s) or (mask ushr (12 - s))) and 0xFFF
    }

    private fun isSliceableMask(mask: Int): Boolean = (mask and SLICEABLE_BITS) == SLICEABLE_BITS

    private fun sliceMasks(uMask: Int, dMask: Int): Pair<Int, Int> {
        val uLow = REV_HALF_MASK[dMask and 0x3F]
        val dLow = REV_HALF_MASK[uMask and 0x3F]
        return ((uMask and 0xFC0) or uLow) to ((dMask and 0xFC0) or dLow)
    }

    // ---- Table 1: Exact Optimal Cubeshape BFS ----

    private class ShapeNode(val dist: Int, val nextTurnU: Int, val nextTurnD: Int)

    private val CUBESHAPE_TABLE: HashMap<Int, ShapeNode> by lazy {
        val map = HashMap<Int, ShapeNode>(8192)
        val q = ArrayDeque<Int>(8192)
        val seeds = intArrayOf(SQ_EDGE_START, SQ_CORN_START)
        for (um in seeds) {
            for (dm in seeds) {
                val key = (um shl 12) or dm
                if (key !in map) {
                    map[key] = ShapeNode(0, 0, 0)
                    q.add(key)
                }
            }
        }
        while (q.isNotEmpty()) {
            val sKey = q.removeFirst()
            val sU = sKey ushr 12
            val sD = sKey and 0xFFF
            val sDist = map.getValue(sKey).dist
            for (tu in -5..6) {
                val midU = rotateMaskU(sU, -tu)
                if (!isSliceableMask(midU)) continue
                for (td in -5..6) {
                    val midD = rotateMaskD(sD, -td)
                    if (!isSliceableMask(midD)) continue
                    val (pU, pD) = sliceMasks(midU, midD)
                    val pKey = (pU shl 12) or pD
                    if (pKey !in map) {
                        map[pKey] = ShapeNode(sDist + 1, tu, td)
                        q.add(pKey)
                    }
                }
            }
        }
        check(map.size >= 3678) { "Expected >= 3678 sliceable Square-1 shapes, got ${map.size}" }
        map
    }

    val cubeshapeTableSize: Int get() = CUBESHAPE_TABLE.size

    /** Minimum slices from any arbitrary (not necessarily aligned) Square1State to cubeshape. */
    private fun minSlicesToCubeshape(rawU: Int, rawD: Int): Int {
        if ((rawU == SQ_EDGE_START || rawU == SQ_CORN_START) &&
            (rawD == SQ_EDGE_START || rawD == SQ_CORN_START)
        ) return 0
        var best = 32
        for (u0 in -5..6) {
            val uM = rotateMaskU(rawU, u0)
            if (!isSliceableMask(uM)) continue
            for (d0 in -5..6) {
                val dM = rotateMaskD(rawD, d0)
                if (!isSliceableMask(dM)) continue
                val node = CUBESHAPE_TABLE[(uM shl 12) or dM] ?: continue
                if (node.dist < best) {
                    best = node.dist
                    if (best <= 1) return best
                }
            }
        }
        return best
    }

    // ---- Permutation encoding helpers (S_8 = 0..40319) ----

    private fun encodePerm8(p: IntArray): Int {
        var code = 0
        for (i in 0 until 8) {
            var smaller = 0
            for (j in i + 1 until 8) if (p[j] < p[i]) smaller++
            code += smaller * FACTS[i]
        }
        return code
    }

    private fun decodePerm8(code: Int, out: IntArray) {
        var rem = code
        val avail = IntArray(8) { it }
        var availLen = 8
        for (i in 0 until 8) {
            val idx = rem / FACTS[i]
            rem %= FACTS[i]
            out[i] = avail[idx]
            for (k in idx until availLen - 1) avail[k] = avail[k + 1]
            availLen--
        }
    }

    private fun isEvenPerm(p: IntArray): Boolean {
        var inv = 0
        for (i in p.indices) for (j in i + 1 until p.size) if (p[i] > p[j]) inv++
        return inv % 2 == 0
    }

    private fun extractCorners(st: Square1State): IntArray = intArrayOf(
        st.u[1], st.u[4], st.u[7], st.u[10],
        st.d[1], st.d[4], st.d[7], st.d[10]
    )

    private fun extractEdges(st: Square1State): IntArray = intArrayOf(
        st.u[0] - 8, st.u[3] - 8, st.u[6] - 8, st.u[9] - 8,
        st.d[0] - 8, st.d[3] - 8, st.d[6] - 8, st.d[9] - 8
    )

    private fun invertPull(p: IntArray): IntArray {
        val inv = IntArray(8)
        for (i in 0 until 8) inv[p[i]] = i
        return inv
    }

    // ---- Canonical cubeshape generators & 2..4-slice non-cubeshape excursion discovery ----

    private class CanonGen(
        val moves: List<Square1Move>,
        val cornerPull: IntArray, // newC[i] = oldC[cornerPull[i]]
        val edgePull: IntArray,   // newE[i] = oldE[edgePull[i]]
        val sliceCost: Int,
        val weight: Int           // sliceCost * 3 + moves.size (optimizes both slices and moves!)
    )

    private fun makeCanonGen(moves: List<Square1Move>): CanonGen {
        val after = Square1State.CANONICAL_SOLVED.applyMoves(moves)
        check(after.isCanonicalCubeshape()) { "Generator left canonical cubeshape: $moves" }
        val cMap = extractCorners(after)
        val eMap = extractEdges(after)
        val baseC = extractCorners(Square1State.CANONICAL_SOLVED)
        val baseE = extractEdges(Square1State.CANONICAL_SOLVED)
        val cInv = IntArray(8)
        val eInv = IntArray(8)
        for (i in 0 until 8) { cInv[baseC[i]] = i; eInv[baseE[i]] = i }
        val cPull = IntArray(8) { i -> cInv[cMap[i]] }
        val ePull = IntArray(8) { i -> eInv[eMap[i]] }
        val slices = moves.count { it === Square1Move.Slice }
        return CanonGen(moves, cPull, ePull, slices, slices * 3 + moves.size)
    }

    /**
     * Exhaustively enumerates all 2-, 3-, and 4-slice non-cubeshape excursions starting at
     * CANONICAL_SOLVED and returning cleanly to CANONICAL_SOLVED (e.g. M2, Opp-Opp, Adj-Adj, J-perm).
     */
    private val EXCURSION_SEQS: List<List<Square1Move>> by lazy {
        CUBESHAPE_TABLE.size
        val base = Square1State.CANONICAL_SOLVED
        val out = ArrayList<List<Square1Move>>(1024)

        fun sliceableTurns(st: Square1State, skipZero: Boolean): List<Pair<Int, Int>> {
            val (ru, rd) = st.shapeMasks()
            val uOk = ArrayList<Int>(6)
            val dOk = ArrayList<Int>(6)
            for (t in -5..6) {
                if (isSliceableMask(rotateMaskU(ru, t))) uOk.add(t)
                if (isSliceableMask(rotateMaskD(rd, t))) dOk.add(t)
            }
            val pairs = ArrayList<Pair<Int, Int>>(uOk.size * dOk.size)
            for (u in uOk) {
                for (d in dOk) {
                    if (skipZero && u == 0 && d == 0) continue
                    pairs.add(u to d)
                }
            }
            return pairs
        }

        // Slice 1 (16 states)
        for ((u1, d1) in sliceableTurns(base, skipZero = false)) {
            val p1 = ArrayList<Square1Move>(10)
            if (u1 != 0 || d1 != 0) p1.add(Square1Move.Turn(u1, d1))
            p1.add(Square1Move.Slice)
            val s1 = base.applyTurn(u1, d1).applySlice()

            // Slice 2 (~220 states)
            for ((u2, d2) in sliceableTurns(s1, skipZero = true)) {
                val s2 = s1.applyTurn(u2, d2).applySlice()
                val p2 = ArrayList<Square1Move>(10).apply {
                    addAll(p1)
                    add(Square1Move.Turn(u2, d2))
                    add(Square1Move.Slice)
                }
                if (s2.isCubeshape()) {
                    alignToCanonicalCubeshape(s2)?.let { al -> out.add(simplifyMoves(p2 + al)) }
                }

                // Slice 3: keep states that either reach cubeshape (3 slices) or are 1 slice from cubeshape (4 slices)
                for ((u3, d3) in sliceableTurns(s2, skipZero = true)) {
                    val s2Turn = s2.applyTurn(u3, d3)
                    val (m3U, m3D) = s2Turn.shapeMasks()
                    val (after3U, after3D) = sliceMasks(m3U, m3D)
                    val remAfter3 = minSlicesToCubeshape(after3U, after3D)
                    if (remAfter3 > 1) continue

                    val s3 = s2Turn.applySlice()
                    val p3 = ArrayList<Square1Move>(10).apply {
                        addAll(p2)
                        add(Square1Move.Turn(u3, d3))
                        add(Square1Move.Slice)
                    }
                    if (s3.isCubeshape()) {
                        alignToCanonicalCubeshape(s3)?.let { al -> out.add(simplifyMoves(p3 + al)) }
                    } else if (remAfter3 == 1) {
                        // Slice 4 returning directly to cubeshape!
                        for ((u4, d4) in sliceableTurns(s3, skipZero = true)) {
                            val s3Turn = s3.applyTurn(u4, d4)
                            val (m4U, m4D) = s3Turn.shapeMasks()
                            val (after4U, after4D) = sliceMasks(m4U, m4D)
                            if ((after4U == SQ_EDGE_START || after4U == SQ_CORN_START) &&
                                (after4D == SQ_EDGE_START || after4D == SQ_CORN_START)
                            ) {
                                val s4 = s3Turn.applySlice()
                                alignToCanonicalCubeshape(s4)?.let { al ->
                                    val p4 = ArrayList<Square1Move>(11).apply {
                                        addAll(p3)
                                        add(Square1Move.Turn(u4, d4))
                                        add(Square1Move.Slice)
                                        addAll(al)
                                    }
                                    out.add(simplifyMoves(p4))
                                }
                            }
                        }
                    }
                }
            }
        }
        out
    }

    private val CORNER_GENS: List<CanonGen> by lazy {
        val bestByCornerPull = LinkedHashMap<String, CanonGen>(128)
        val id = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)

        fun register(moves: List<Square1Move>) {
            val clean = simplifyMoves(moves)
            if (clean.isEmpty()) return
            val g = makeCanonGen(clean)
            if (g.cornerPull.contentEquals(id)) return
            val sig = g.cornerPull.joinToString(",")
            val prev = bestByCornerPull[sig]
            if (prev == null || g.weight < prev.weight) {
                bestByCornerPull[sig] = g
            }
        }

        // 1. All 15 non-identity (3*au, 3*ad) 0-slice canonical turns (single Turn move, weight = 1!)
        val mults = intArrayOf(0, 3, -3, 6)
        for (u in mults) {
            for (d in mults) {
                if (u != 0 || d != 0) register(listOf(Square1Move.Turn(u, d)))
            }
        }

        // 2. Standard 1-slice cubeshape-preserving corner swaps + all (3u, 3d) pre/post alignments
        val slA = listOf(Square1Move.Turn(1, 0), Square1Move.Slice, Square1Move.Turn(-1, 0))
        val slB = listOf(Square1Move.Turn(0, -1), Square1Move.Slice, Square1Move.Turn(0, 1))
        register(slA)
        register(slB)
        for (u in mults) {
            for (d in mults) {
                if (u == 0 && d == 0) continue
                val pre = listOf(Square1Move.Turn(u, d))
                register(pre + slA)
                register(pre + slB)
            }
        }

        // 3. Any 2- or 3-slice non-cubeshape excursion that permutes corners cleanly (e.g. 3-slice J/N-perms)
        for (seq in EXCURSION_SEQS) {
            val sc = seq.count { it === Square1Move.Slice }
            if (sc <= 3 && isEvenPerm(extractCorners(Square1State.CANONICAL_SOLVED.applyMoves(seq))) ==
                isEvenPerm(extractEdges(Square1State.CANONICAL_SOLVED.applyMoves(seq)))
            ) {
                register(seq)
            }
        }

        bestByCornerPull.values.sortedBy { it.weight }
    }

    // ---- Table 2: Exact Move+Slice-Weighted Corner Solver (S_8 = 40,320 states) ----

    private val CORNER_NEXT_GEN = IntArray(FACT8) { -1 }
    private val CORNER_DIST = IntArray(FACT8) { -1 }

    private fun ensureCornerTable() {
        if (CORNER_DIST[0] >= 0) return
        val gens = CORNER_GENS
        val invPulls = gens.map { invertPull(it.cornerPull) }
        val solvedCode = encodePerm8(extractCorners(Square1State.CANONICAL_SOLVED))

        val maxBucket = 128
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        val dist = IntArray(FACT8) { Int.MAX_VALUE }
        dist[solvedCode] = 0
        CORNER_NEXT_GEN[solvedCode] = -1
        buckets[0].add(solvedCode)

        val cur = IntArray(8)
        val prev = IntArray(8)
        var visited = 0
        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val sCode = q.removeFirst()
                if (dist[sCode] != d) continue
                visited++
                decodePerm8(sCode, cur)
                for (gi in gens.indices) {
                    val invP = invPulls[gi]
                    for (j in 0 until 8) prev[j] = cur[invP[j]]
                    val pCode = encodePerm8(prev)
                    val nd = d + gens[gi].weight
                    if (nd < dist[pCode] && nd < maxBucket) {
                        dist[pCode] = nd
                        CORNER_NEXT_GEN[pCode] = gi
                        buckets[nd].add(pCode)
                    }
                }
            }
            if (visited == FACT8) break
        }
        check(visited == FACT8) { "Expected 40320 corner states, visited $visited" }
        System.arraycopy(dist, 0, CORNER_DIST, 0, FACT8)
    }

    // ---- Table 3: Exact Move+Slice-Weighted Edge Solver (A_8 = 20,160 states) ----

    private val EDGE_MACROS: List<CanonGen> by lazy {
        val bestByEdgePull = HashMap<String, CanonGen>(256)
        val id = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7)

        fun tryAddMacro(rawMoves: List<Square1Move>): CanonGen? {
            val cleaned = simplifyMoves(rawMoves)
            if (cleaned.isEmpty()) return null
            val st = try {
                Square1State.CANONICAL_SOLVED.applyMoves(cleaned)
            } catch (_: Exception) {
                return null
            }
            if (!st.isCanonicalCubeshape()) return null
            val g = makeCanonGen(cleaned)
            if (!g.cornerPull.contentEquals(id)) return null
            if (g.edgePull.contentEquals(id)) return null
            if (g.sliceCost > 6) return null
            val sig = g.edgePull.joinToString(",")
            val prev = bestByEdgePull[sig]
            if (prev == null || g.weight < prev.weight) {
                bestByEdgePull[sig] = g
                return g
            }
            return null
        }

        ensureCornerTable()
        val uniqueBasesByPull = LinkedHashMap<String, CanonGen>(128)

        // 1. Direct 2-, 3-, and 4-slice non-cubeshape excursion pure edge macros (M2, Opp-Opp, Adj-Adj, U/Z/H!)
        //    plus 2- and 3-slice excursions completed with Corner Table when total slices <= 5
        for (seq in EXCURSION_SEQS) {
            val st = Square1State.CANONICAL_SOLVED.applyMoves(seq)
            val cPull = extractCorners(st)
            if (cPull.contentEquals(extractCorners(Square1State.CANONICAL_SOLVED))) {
                val g = tryAddMacro(seq)
                if (g != null) uniqueBasesByPull[g.edgePull.joinToString(",")] = g
            } else {
                val sc = seq.count { it === Square1Move.Slice }
                if (sc <= 3 && isEvenPerm(cPull) == isEvenPerm(extractEdges(st))) {
                    val fixC = solveCornersInternal(st)
                    val full = simplifyMoves(seq + fixC)
                    if (full.count { it === Square1Move.Slice } <= 5) {
                        val g = tryAddMacro(full)
                        if (g != null) uniqueBasesByPull[g.edgePull.joinToString(",")] = g
                    }
                }
            }
        }

        // 2. Conjugate each unique shortest base macro (and its inverse) across all 16 (U3^au, D3^ad) alignments
        val baseSnapshot = uniqueBasesByPull.values.map { it.moves }
        for (base in baseSnapshot) {
            val invBase = base.asReversed().map { it.inverse() }
            for (au in 0 until 4) {
                for (ad in 0 until 4) {
                    val pre = if (au == 0 && ad == 0) emptyList() else listOf(Square1Move.Turn(au * 3, ad * 3))
                    val post = if (au == 0 && ad == 0) emptyList() else listOf(Square1Move.Turn(-au * 3, -ad * 3))
                    tryAddMacro(pre + base + post)
                    tryAddMacro(pre + invBase + post)
                }
            }
        }

        bestByEdgePull.values.sortedBy { it.weight }
    }

    private val EDGE_NEXT_MACRO = IntArray(FACT8) { -1 }
    private val EDGE_DIST = IntArray(FACT8) { -1 }

    private fun ensureEdgeTable() {
        if (EDGE_DIST[0] >= 0) return
        val macros = EDGE_MACROS
        val invPulls = macros.map { invertPull(it.edgePull) }
        val solvedCode = encodePerm8(extractEdges(Square1State.CANONICAL_SOLVED))

        val pq = PriorityQueue<Long>(compareBy { it ushr 16 })
        EDGE_DIST[solvedCode] = 0
        EDGE_NEXT_MACRO[solvedCode] = -1
        pq.add(solvedCode.toLong())

        val cur = IntArray(8)
        val prev = IntArray(8)
        var visited = 0
        while (pq.isNotEmpty()) {
            val entry = pq.poll()!!
            val sDist = (entry ushr 16).toInt()
            val sCode = (entry and 0xFFFFL).toInt()
            if (sDist > EDGE_DIST[sCode]) continue
            visited++
            decodePerm8(sCode, cur)
            for (mi in macros.indices) {
                val invP = invPulls[mi]
                for (j in 0 until 8) prev[j] = cur[invP[j]]
                val pCode = encodePerm8(prev)
                val nDist = sDist + macros[mi].weight.coerceAtLeast(1)
                if (EDGE_DIST[pCode] < 0 || nDist < EDGE_DIST[pCode]) {
                    EDGE_DIST[pCode] = nDist
                    EDGE_NEXT_MACRO[pCode] = mi
                    pq.add((nDist.toLong() shl 16) or pCode.toLong())
                }
            }
        }
        check(visited == FACT8 / 2) { "Expected 20160 even edge states, visited $visited (macros=${macros.size})" }
    }

    // ---- Short odd-parity cubeshape detour fallback (used only if CSP cap hit on an already-square odd state) ----

    private val ODD_PARITY_DETOUR: List<Square1Move> by lazy {
        // First check if any 3- or 4-slice EXCURSION_SEQS directly flips piece parity in <= 7 slices!
        var best: List<Square1Move>? = null
        var bestWeight = Int.MAX_VALUE
        for (seq in EXCURSION_SEQS) {
            val st = Square1State.CANONICAL_SOLVED.applyMoves(seq)
            if (isEvenPerm(extractCorners(st)) != isEvenPerm(extractEdges(st))) {
                val w = seq.count { it === Square1Move.Slice } * 3 + seq.size
                if (w < bestWeight) { bestWeight = w; best = seq }
            }
        }
        if (best == null) {
            val base = Square1State.CANONICAL_SOLVED
            val rng = kotlin.random.Random(1337)
            for (trial in 0 until 300) {
                val walkLen = 5 + (trial % 3)
                var cur = base
                val prefix = ArrayList<Square1Move>(walkLen * 2)
                repeat(walkLen) { step ->
                    val sliceableTurns = ArrayList<Pair<Int, Int>>(32)
                    for (u in -5..6) {
                        for (d in -5..6) {
                            if (step > 0 && u == 0 && d == 0) continue
                            if (cur.applyTurn(u, d).canSlice()) sliceableTurns.add(u to d)
                        }
                    }
                    val (u, d) = sliceableTurns[rng.nextInt(sliceableTurns.size)]
                    if (u != 0 || d != 0) {
                        val mv = Square1Move.Turn(u, d)
                        prefix.add(mv)
                        cur = cur.applyMove(mv)
                    }
                    prefix.add(Square1Move.Slice)
                    cur = cur.applySlice()
                }
                val shapeMoves = solveCubeshapeGreedy(cur) ?: continue
                val after = cur.applyMoves(shapeMoves)
                val align = alignToCanonicalCubeshape(after) ?: continue
                val total = simplifyMoves(prefix + shapeMoves + align)
                val finalSt = base.applyMoves(total)
                if (!finalSt.isCanonicalCubeshape()) continue
                if (isEvenPerm(extractCorners(finalSt)) != isEvenPerm(extractEdges(finalSt))) {
                    val w = total.count { it === Square1Move.Slice } * 3 + total.size
                    if (w < bestWeight) {
                        bestWeight = w
                        best = total
                        if (total.count { it === Square1Move.Slice } <= 6) break
                    }
                }
            }
        }
        checkNotNull(best) { "Failed to discover Square-1 odd-parity cubeshape detour" }
    }

    // ---- Verified 3-slice Equator Flip (leaves U & D 100% unchanged) ----

    private val EQUATOR_FLIP: List<Square1Move> by lazy {
        val candidates = listOf(
            Square1Move.parseSequence("/ (6, 0) / (6, 0) / (6, 0)"),
            Square1Move.parseSequence("/ (0, 6) / (0, 6) / (0, 6)"),
            Square1Move.parseSequence("(1, 0) / (6, 0) / (6, 0) / (-1, 0)"),
            Square1Move.parseSequence("(0, -1) / (6, 0) / (6, 0) / (0, 1)"),
            Square1Move.parseSequence("(1, 0) / (6, 6) / (-1, 0)")
        ) + EXCURSION_SEQS
        for (c in candidates) {
            val st = try { Square1State.CANONICAL_SOLVED.applyMoves(c) } catch (_: Exception) { continue }
            if (st.equatorFlipped != Square1State.CANONICAL_SOLVED.equatorFlipped &&
                st.u.contentEquals(Square1State.CANONICAL_SOLVED.u) &&
                st.d.contentEquals(Square1State.CANONICAL_SOLVED.d)
            ) {
                return@lazy c
            }
        }
        error("Verified Square-1 equator flip failed")
    }

    fun warmup() {
        CUBESHAPE_TABLE.size
        ensureCornerTable()
        ensureEdgeTable()
        ODD_PARITY_DETOUR.size
        EQUATOR_FLIP.size
    }

    // ---- Phase 1: CSP (Cubeshape Parity) Multi-Arrival A* Search ----

    private fun solveCubeshapeGreedy(state: Square1State): List<Square1Move>? {
        if (state.isCubeshape()) return emptyList()
        val (rawU, rawD) = state.shapeMasks()
        var bestDist = Int.MAX_VALUE
        var bestU0 = 0
        var bestD0 = 0
        var bestKey = -1

        for (u0 in -5..6) {
            val uM = rotateMaskU(rawU, u0)
            if (!isSliceableMask(uM)) continue
            for (d0 in -5..6) {
                val dM = rotateMaskD(rawD, d0)
                if (!isSliceableMask(dM)) continue
                val key = (uM shl 12) or dM
                val node = CUBESHAPE_TABLE[key] ?: continue
                if (node.dist < bestDist) {
                    bestDist = node.dist
                    bestU0 = u0
                    bestD0 = d0
                    bestKey = key
                }
            }
        }
        if (bestKey < 0) return null

        val out = ArrayList<Square1Move>(bestDist * 2 + 2)
        if (bestU0 != 0 || bestD0 != 0) out.add(Square1Move.Turn(bestU0, bestD0))
        var cur = state.applyMoves(out)
        while (!cur.isCubeshape()) {
            val (uM, dM) = cur.shapeMasks()
            val node = CUBESHAPE_TABLE[(uM shl 12) or dM] ?: return null
            if (node.dist == 0) break
            out.add(Square1Move.Slice)
            cur = cur.applySlice()
            if (node.nextTurnU != 0 || node.nextTurnD != 0) {
                val t = Square1Move.Turn(node.nextTurnU, node.nextTurnD)
                out.add(t)
                cur = cur.applyMove(t)
            }
        }
        return out
    }

    private fun stateHash64(st: Square1State): Long {
        var h = if (st.equatorFlipped) -3750763034362895579L else 1469598103934665603L
        for (i in 0 until 12) h = (h xor st.u[i].toLong()) * 1099511628211L
        for (i in 0 until 12) h = (h xor (st.d[i].toLong() + 31L)) * 1099511628211L
        return h
    }

    /**
     * Collects up to [maxEvenArrivals] distinct canonical cubeshape arrivals with EVEN total piece parity
     * (so corners & edges solve directly with 0 odd-parity detour!), plus the shortest odd arrival fallback.
     */
    private fun findCubeshapeArrivals(
        start: Square1State,
        maxEvenArrivals: Int = 48
    ): List<Pair<Square1State, List<Square1Move>>> {
        val evenArrivals = ArrayList<Pair<Square1State, List<Square1Move>>>(maxEvenArrivals + 4)
        var fallbackOdd: Pair<Square1State, List<Square1Move>>? = null
        val seenArrivals = HashSet<Long>(64)

        fun recordCubeshape(st: Square1State, moves: List<Square1Move>) {
            val align = alignToCanonicalCubeshape(st) ?: return
            val canonical = if (align.isEmpty()) st else st.applyMoves(align)
            val fullMoves = simplifyMoves(if (align.isEmpty()) moves else moves + align)
            val h = stateHash64(canonical)
            if (!seenArrivals.add(h)) return
            val isEven = isEvenPerm(extractCorners(canonical)) == isEvenPerm(extractEdges(canonical))
            if (isEven) {
                evenArrivals.add(canonical to fullMoves)
            } else if (fallbackOdd == null) {
                fallbackOdd = canonical to fullMoves
            }
        }

        val (startU, startD) = start.shapeMasks()
        val optDist = minSlicesToCubeshape(startU, startD)
        if (optDist > 20) return emptyList()

        if (start.isCubeshape()) {
            recordCubeshape(start, emptyList())
        }

        // Allow up to +4 extra slices beyond optDist (or up to 7 slices if already in cubeshape with odd parity!)
        val maxF = if (start.isCubeshape() && evenArrivals.isEmpty()) 7 else (optDist + 4)

        data class AStarNode(
            val st: Square1State,
            val moves: List<Square1Move>,
            val slices: Int,
            val fScore: Int
        )

        val pq = PriorityQueue<AStarNode>(compareBy<AStarNode> { it.fScore }.thenBy { it.moves.size })
        val visitedStates = HashMap<Long, Int>(2048)
        pq.add(AStarNode(start, emptyList(), 0, optDist))
        visitedStates[stateHash64(start)] = 0

        var minEvenSlices = if (evenArrivals.isNotEmpty()) 0 else Int.MAX_VALUE
        var expanded = 0

        while (pq.isNotEmpty() && expanded < 700 && evenArrivals.size < maxEvenArrivals) {
            val node = pq.poll()!!
            if (node.fScore > maxF) continue
            if (minEvenSlices < Int.MAX_VALUE && node.fScore > minEvenSlices + 2) continue
            expanded++

            val (ru, rd) = node.st.shapeMasks()
            val uSliceable = ArrayList<Int>(6)
            val dSliceable = ArrayList<Int>(6)
            for (t in -5..6) {
                if (isSliceableMask(rotateMaskU(ru, t))) uSliceable.add(t)
                if (isSliceableMask(rotateMaskD(rd, t))) dSliceable.add(t)
            }

            for (tu in uSliceable) {
                val mU = rotateMaskU(ru, tu)
                for (td in dSliceable) {
                    if (node.slices > 0 && tu == 0 && td == 0) continue
                    val mD = rotateMaskD(rd, td)
                    val nodeInfo = CUBESHAPE_TABLE[(mU shl 12) or mD] ?: continue
                    // Slicing from (mU, mD) decreases cubeshape distance to (nodeInfo.dist - 1) when nodeInfo.dist > 0;
                    // compute exact remaining heuristic after slicing:
                    val (afterU, afterD) = sliceMasks(mU, mD)
                    val hAfter = minSlicesToCubeshape(afterU, afterD)
                    val nSlices = node.slices + 1
                    val nF = nSlices + hAfter
                    if (nF > maxF) continue
                    if (minEvenSlices < Int.MAX_VALUE && nF > minEvenSlices + 2) continue

                    val nextSt = node.st.applyTurn(tu, td).applySlice()
                    val stepMoves = ArrayList<Square1Move>(node.moves.size + 2)
                    stepMoves.addAll(node.moves)
                    if (tu != 0 || td != 0) stepMoves.add(Square1Move.Turn(tu, td))
                    stepMoves.add(Square1Move.Slice)

                    if (nextSt.isCubeshape()) {
                        val beforeCnt = evenArrivals.size
                        recordCubeshape(nextSt, stepMoves)
                        if (evenArrivals.size > beforeCnt && nSlices < minEvenSlices) {
                            minEvenSlices = nSlices
                        }
                    }

                    val hKey = stateHash64(nextSt)
                    val prevG = visitedStates[hKey]
                    if (prevG == null || nSlices < prevG) {
                        visitedStates[hKey] = nSlices
                        pq.add(AStarNode(nextSt, stepMoves, nSlices, nF))
                    }
                }
            }
        }

        // Also guarantee the greedy optimal cubeshape path is evaluated
        if (evenArrivals.isEmpty() && fallbackOdd == null) {
            solveCubeshapeGreedy(start)?.let { g ->
                recordCubeshape(start.applyMoves(g), g)
            }
        }

        return if (evenArrivals.isNotEmpty()) evenArrivals else listOfNotNull(fallbackOdd)
    }

    private fun alignToCanonicalCubeshape(state: Square1State): List<Square1Move>? {
        if (!state.isCubeshape()) return null
        if (state.isCanonicalCubeshape()) return emptyList()
        var du = 0
        for (x in intArrayOf(0, 1, -1, 2, -2)) {
            if (state.applyTurn(x, 0).u[0] >= 8) { du = x; break }
        }
        var dd = 0
        for (x in intArrayOf(0, 1, -1, 2, -2)) {
            if (state.applyTurn(0, x).d[0] >= 8) { dd = x; break }
        }
        return if (du == 0 && dd == 0) emptyList() else listOf(Square1Move.Turn(du, dd))
    }

    private fun solveCornersInternal(state: Square1State): List<Square1Move> {
        ensureCornerTable()
        val out = ArrayList<Square1Move>(24)
        var cur = state
        val gens = CORNER_GENS
        var guard = 0
        while (guard++ < 40) {
            val code = encodePerm8(extractCorners(cur))
            val gi = CORNER_NEXT_GEN[code]
            if (gi < 0) break
            val g = gens[gi]
            out.addAll(g.moves)
            cur = cur.applyMoves(g.moves)
        }
        return out
    }

    private fun solveEdgesInternal(state: Square1State): List<Square1Move> {
        ensureEdgeTable()
        val out = ArrayList<Square1Move>(36)
        var cur = state
        val macros = EDGE_MACROS
        var guard = 0
        while (guard++ < 40) {
            val code = encodePerm8(extractEdges(cur))
            val mi = EDGE_NEXT_MACRO[code]
            if (mi < 0) break
            val m = macros[mi]
            out.addAll(m.moves)
            cur = cur.applyMoves(m.moves)
        }
        return out
    }

    private fun permPairHash64(c: IntArray, e: IntArray, eqFlip: Boolean): Long {
        var h = if (eqFlip) -3750763034362895579L else 1469598103934665603L
        for (i in 0 until 8) h = (h xor c[i].toLong()) * 1099511628211L
        for (i in 0 until 8) h = (h xor (e[i].toLong() + 17L)) * 1099511628211L
        return h
    }

    private class CornerPathCand(
        val ePerm: IntArray,
        val eqFlip: Boolean,
        val genIndices: IntArray,
        val slices: Int,
        val estMoves: Int
    )

    private fun findShortCornerPaths(
        start: Square1State,
        maxPaths: Int = 20
    ): List<CornerPathCand> {
        ensureCornerTable()
        val startC = extractCorners(start)
        val startE = extractEdges(start)
        val solvedCode = encodePerm8(extractCorners(Square1State.CANONICAL_SOLVED))
        val startCode = encodePerm8(startC)
        if (startCode == solvedCode) {
            return listOf(CornerPathCand(startE, start.equatorFlipped, IntArray(0), 0, 0))
        }

        val optWeight = CORNER_DIST[startCode].coerceAtLeast(0)
        val maxWeight = optWeight + 4
        val gens = CORNER_GENS
        val genCount = gens.size
        val cPulls = Array(genCount) { gens[it].cornerPull }
        val ePulls = Array(genCount) { gens[it].edgePull }
        val gWeights = IntArray(genCount) { gens[it].weight }
        val gSlices = IntArray(genCount) { gens[it].sliceCost }
        val gMoves = IntArray(genCount) { gens[it].moves.size }
        val gFlips = BooleanArray(genCount) { (gens[it].sliceCost and 1) == 1 }

        class CNode(
            val cPerm: IntArray,
            val ePerm: IntArray,
            val eqFlip: Boolean,
            val parent: CNode?,
            val genIdx: Int,
            val depth: Int,
            val slices: Int,
            val estMoves: Int,
            val gWeight: Int,
            val fWeight: Int
        )

        fun collectIndices(leaf: CNode): IntArray {
            val arr = IntArray(leaf.depth)
            var cur: CNode? = leaf
            var i = leaf.depth - 1
            while (cur != null && cur.genIdx >= 0) {
                arr[i--] = cur.genIdx
                cur = cur.parent
            }
            return arr
        }

        val pq = PriorityQueue<CNode>(compareBy<CNode> { it.fWeight }.thenBy { it.gWeight }.thenBy { it.estMoves })
        val visited = HashMap<Long, Int>(512)
        val results = ArrayList<CornerPathCand>(maxPaths)
        val seenSolved = HashSet<Long>(maxPaths * 2)
        val tmpC = IntArray(8)

        pq.add(CNode(startC, startE, start.equatorFlipped, null, -1, 0, 0, 0, 0, optWeight))
        visited[permPairHash64(startC, startE, start.equatorFlipped)] = 0

        var expanded = 0
        while (pq.isNotEmpty() && expanded < 240 && results.size < maxPaths) {
            val node = pq.poll()!!
            if (node.fWeight > maxWeight) continue
            expanded++
            val baseC = node.cPerm
            val baseE = node.ePerm
            for (gi in 0 until genCount) {
                val ng = node.gWeight + gWeights[gi]
                if (ng > maxWeight) continue
                val cp = cPulls[gi]
                for (j in 0 until 8) tmpC[j] = baseC[cp[j]]
                val nc = encodePerm8(tmpC)
                val h = CORNER_DIST[nc]
                if (h < 0) continue
                val nf = ng + h
                if (nf > maxWeight) continue

                val ep = ePulls[gi]
                val nextE = IntArray(8) { j -> baseE[ep[j]] }
                val nextEq = if (gFlips[gi]) !node.eqFlip else node.eqFlip
                val nextC = tmpC.copyOf()
                val hash = permPairHash64(nextC, nextE, nextEq)

                val nSlices = node.slices + gSlices[gi]
                val nMoves = node.estMoves + gMoves[gi]
                val nextNode = CNode(nextC, nextE, nextEq, node, gi, node.depth + 1, nSlices, nMoves, ng, nf)

                if (nc == solvedCode) {
                    if (seenSolved.add(hash)) {
                        results.add(CornerPathCand(nextE, nextEq, collectIndices(nextNode), nSlices, nMoves))
                    }
                    continue
                }
                val prevG = visited[hash]
                if (prevG == null || ng < prevG) {
                    visited[hash] = ng
                    pq.add(nextNode)
                }
            }
        }

        if (results.isEmpty()) {
            val cMoves = solveCornersInternal(start)
            val afterC = start.applyMoves(cMoves)
            results.add(
                CornerPathCand(
                    ePerm = extractEdges(afterC),
                    eqFlip = afterC.equatorFlipped,
                    genIndices = IntArray(0),
                    slices = cMoves.count { it === Square1Move.Slice },
                    estMoves = cMoves.size
                )
            )
        }
        return results
    }

    // ---- Public Solve Entry Point ----

    fun solve(state: Square1State): Square1SolveResult {
        val t0 = System.nanoTime()
        val invalidMsg = state.validatePieces()
        if (invalidMsg != null) return Square1SolveResult.Error(1, invalidMsg)
        if (state.isSolved()) return Square1SolveResult.AlreadySolved

        ensureCornerTable()
        ensureEdgeTable()

        val arrivals = findCubeshapeArrivals(state, maxEvenArrivals = 48)
        if (arrivals.isEmpty()) {
            return Square1SolveResult.Error(2, "复形查表失败，请检查顶底形状是否合法")
        }

        val gens = CORNER_GENS
        var bestFinalMoves: List<Square1Move>? = null
        var bestP1Clean: List<Square1Move> = emptyList()
        var bestP2Clean: List<Square1Move> = emptyList()
        var bestScore = Int.MAX_VALUE

        for ((canonSt, p1Moves) in arrivals) {
            val p1Clean = simplifyMoves(p1Moves)
            val p1Slices = p1Clean.count { it === Square1Move.Slice }
            val cornerPaths = findShortCornerPaths(canonSt, maxPaths = 20)

            val evenRanked = ArrayList<Pair<Int, CornerPathCand>>(cornerPaths.size)
            val oddFallback = ArrayList<Pair<Int, CornerPathCand>>(2)

            for (cand in cornerPaths) {
                if (isEvenPerm(cand.ePerm)) {
                    val eCode = encodePerm8(cand.ePerm)
                    val eDist = EDGE_DIST[eCode].coerceAtLeast(0)
                    val est = p1Clean.size * 10 + p1Slices * 24 + cand.estMoves * 10 + cand.slices * 24 + eDist * 4 +
                        (if (cand.eqFlip) 60 else 0)
                    evenRanked.add(est to cand)
                } else if (oddFallback.isEmpty()) {
                    val est = p1Clean.size * 10 + p1Slices * 24 + cand.estMoves * 10 + cand.slices * 24 + 200
                    oddFallback.add(est to cand)
                }
            }

            evenRanked.sortBy { it.first }
            val chosenBranches = if (evenRanked.isNotEmpty()) evenRanked.take(2) else oddFallback.take(1)

            for ((_, cand) in chosenBranches) {
                val cMoves = if (cand.genIndices.isEmpty()) {
                    solveCornersInternal(canonSt)
                } else {
                    val rawC = ArrayList<Square1Move>(cand.estMoves)
                    for (gi in cand.genIndices) rawC.addAll(gens[gi].moves)
                    simplifyMoves(rawC)
                }
                var cur = canonSt.applyMoves(cMoves)
                val phase2Moves = ArrayList<Square1Move>(cMoves.size + 40)
                phase2Moves.addAll(cMoves)

                if (!isEvenPerm(extractEdges(cur))) {
                    phase2Moves.addAll(ODD_PARITY_DETOUR)
                    cur = cur.applyMoves(ODD_PARITY_DETOUR)
                    val c2 = solveCornersInternal(cur)
                    phase2Moves.addAll(c2)
                    cur = cur.applyMoves(c2)
                }

                // Phase 3: Solve all 8 edges (100% corner-preserving)
                val eMoves = solveEdgesInternal(cur)
                phase2Moves.addAll(eMoves)
                cur = cur.applyMoves(eMoves)

                // Equator flip if needed
                if (cur.equatorFlipped) {
                    phase2Moves.addAll(EQUATOR_FLIP)
                    cur = cur.applyMoves(EQUATOR_FLIP)
                }

                // Final alignment back to SOLVED seam (+15° right of UF)
                if (cur.u[0] != 0 || cur.d[0] != 4) {
                    val endAlign = Square1Move.Turn(1, -1)
                    if (cur.applyMove(endAlign).isSolved()) {
                        phase2Moves.add(endAlign)
                        cur = cur.applyMove(endAlign)
                    }
                }

                val p2Clean = simplifyMoves(phase2Moves)
                val candidate = simplifyMoves(p1Clean + p2Clean)
                if (!state.applyMoves(candidate).isSolved()) continue

                val slices = candidate.count { it === Square1Move.Slice }
                val score = slices * 24 + candidate.size * 10
                if (score < bestScore) {
                    bestScore = score
                    bestFinalMoves = candidate
                    bestP1Clean = p1Clean
                    bestP2Clean = p2Clean
                }
            }
        }

        val finalMoves = bestFinalMoves
            ?: return Square1SolveResult.Error(7, "SQ-1 求解验证未通过，请重试")

        val stages = ArrayList<SolutionStage>(2)
        if (bestP1Clean.isNotEmpty() && bestP2Clean.isNotEmpty()) {
            val p1Count = bestP1Clean.size.coerceAtMost(finalMoves.size)
            stages.add(SolutionStage("复形", 0, p1Count, StageKind.CENTERS))
            if (p1Count < finalMoves.size) {
                stages.add(SolutionStage("复色", p1Count, finalMoves.size, StageKind.REDUCED))
            }
        } else if (finalMoves.isNotEmpty()) {
            stages.add(SolutionStage("复色", 0, finalMoves.size, StageKind.REDUCED))
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return if (finalMoves.isEmpty()) Square1SolveResult.AlreadySolved
        else Square1SolveResult.Success(finalMoves, elapsedMs, stages)
    }

    private fun simplifyMoves(moves: List<Square1Move>): List<Square1Move> {
        val out = ArrayList<Square1Move>(moves.size)
        for (m in moves) {
            when (m) {
                is Square1Move.Turn -> {
                    val nu = Square1Move.normalizeTurn(m.u)
                    val nd = Square1Move.normalizeTurn(m.d)
                    if (nu == 0 && nd == 0) continue
                    val prev = out.lastOrNull()
                    if (prev is Square1Move.Turn) {
                        val cu = Square1Move.normalizeTurn(prev.u + nu)
                        val cd = Square1Move.normalizeTurn(prev.d + nd)
                        out.removeAt(out.lastIndex)
                        if (cu != 0 || cd != 0) out.add(Square1Move.Turn(cu, cd))
                    } else {
                        out.add(Square1Move.Turn(nu, nd))
                    }
                }
                Square1Move.Slice -> {
                    if (out.lastOrNull() === Square1Move.Slice) {
                        out.removeAt(out.lastIndex)
                    } else {
                        out.add(Square1Move.Slice)
                    }
                }
            }
        }
        return out
    }
}
