package com.kubodrift.app.cube

import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future

/**
 * Original pure-Kotlin Two-Phase IDA* solver for the 3x3x3 Rubik's Cube.
 *
 * Uses compact coordinate move tables and exact BFS pruning tables without external dependencies:
 * - Phase 1 (G -> G1): corner twist (2,187), edge flip (2,048), E-slice combination (495).
 * - Phase 2 (G1 -> Solved): corner permutation (40,320), UD-edge permutation (40,320),
 *   E-slice permutation (24).
 */
object StandardCubeSolver {

    sealed interface RawResult {
        data object AlreadySolved : RawResult
        data class Success(val moves: List<CubeMove>) : RawResult
        data class Error(val code: Int) : RawResult
    }

    private class Cubie(
        val cp: IntArray,
        val co: IntArray,
        val ep: IntArray,
        val eo: IntArray
    )

    // 18 HTM moves ordered as: face (U, R, F, D, L, B) * power (CW, 2, CCW)
    private val ALL_MOVES: Array<CubeMove> = arrayOf(
        CubeMove.U, CubeMove.U2, CubeMove.U_PRIME,
        CubeMove.R, CubeMove.R2, CubeMove.R_PRIME,
        CubeMove.F, CubeMove.F2, CubeMove.F_PRIME,
        CubeMove.D, CubeMove.D2, CubeMove.D_PRIME,
        CubeMove.L, CubeMove.L2, CubeMove.L_PRIME,
        CubeMove.B, CubeMove.B2, CubeMove.B_PRIME
    )

    // Phase-2 subgroup moves (10): U, U2, U', R2, F2, D, D2, D', L2, B2
    private val P2_TO_HTM = intArrayOf(0, 1, 2, 4, 7, 9, 10, 11, 13, 16)
    private val P2_FACES = IntArray(P2_TO_HTM.size) { P2_TO_HTM[it] / 3 }
    private val IS_P2_MOVE = BooleanArray(18).apply {
        for (m in P2_TO_HTM) this[m] = true
    }

    // Facelet index order: U=0..8, R=9..17, F=18..26, D=27..35, L=36..44, B=45..53
    // Corner triplets ordered [U/D primary, CW-2nd, CW-3rd] viewed from outside.
    private val CORNER_FACELETS = arrayOf(
        intArrayOf(8, 9, 20),   // URF
        intArrayOf(6, 18, 38),  // UFL
        intArrayOf(0, 36, 47),  // ULB
        intArrayOf(2, 45, 11),  // UBR
        intArrayOf(29, 26, 15), // DFR
        intArrayOf(27, 44, 24), // DLF
        intArrayOf(33, 53, 42), // DBL
        intArrayOf(35, 17, 51)  // DRB
    )

    private val CORNER_COLORS = Array(8) { i ->
        IntArray(3) { k -> CORNER_FACELETS[i][k] / 9 }
    }

    // Edge pairs ordered [primary (U/D or F/B), secondary].
    private val EDGE_FACELETS = arrayOf(
        intArrayOf(5, 10),  // UR
        intArrayOf(7, 19),  // UF
        intArrayOf(3, 37),  // UL
        intArrayOf(1, 46),  // UB
        intArrayOf(32, 16), // DR
        intArrayOf(28, 25), // DF
        intArrayOf(30, 43), // DL
        intArrayOf(34, 52), // DB
        intArrayOf(23, 12), // FR
        intArrayOf(21, 41), // FL
        intArrayOf(50, 39), // BL
        intArrayOf(48, 14)  // BR
    )

    private val EDGE_COLORS = Array(12) { i ->
        IntArray(2) { k -> EDGE_FACELETS[i][k] / 9 }
    }

    private const val N_TWIST = 2187
    private const val N_FLIP = 2048
    private const val N_SLICE_COMBO = 495
    private const val N_SLICE_PERM = 24
    private const val N_SLICE_SORTED = N_SLICE_COMBO * N_SLICE_PERM // 11,880
    private const val N_CORNER_PERM = 40320
    private const val N_UD_EDGE_PERM = 40320

    private val BINOM = Array(13) { IntArray(5) }.apply {
        for (n in 0..12) {
            this[n][0] = 1
            val maxK = minOf(n, 4)
            for (k in 1..maxK) {
                this[n][k] = if (k == n) 1 else this[n - 1][k - 1] + this[n - 1][k]
            }
        }
    }

    private val FACTORIAL = IntArray(9).apply {
        this[0] = 1
        for (i in 1..8) this[i] = this[i - 1] * i
    }

    // Derived programmatically from CubeState move geometry
    private lateinit var moveCubies: Array<Cubie>

    // Move transition tables
    private lateinit var twistMove: ShortArray
    private lateinit var flipMove: ShortArray
    private lateinit var sliceSortedMove: ShortArray
    private lateinit var cpMove: CharArray
    private lateinit var udEpMove: CharArray
    private lateinit var spMove: ByteArray

    // Exact BFS pruning tables
    private lateinit var twistSlicePrun: ByteArray
    private lateinit var flipSlicePrun: ByteArray
    private lateinit var cpSpPrun: ByteArray
    private lateinit var udEpSpPrun: ByteArray
    private lateinit var spSpinHtmPrun: ByteArray
    private lateinit var spSpinQtmPrun: ByteArray

    @Volatile
    private var initialized = false

    fun warmup() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            buildTables()
            initialized = true
        }
    }

    // 3-axis 120° cyclic symmetry (U->F->R->U, D->B->L->D) for 6-view round-robin search
    // FACE_ROT[oldFace] = newFace; FACE_UNROT[newFace] = oldFace
    private val FACE_ROT = intArrayOf(2, 0, 1, 5, 3, 4)   // U->F, R->U, F->R, D->B, L->D, B->L
    private val FACE_UNROT = intArrayOf(1, 2, 0, 4, 5, 3) // inverse of FACE_ROT
    private val ROT_FACELET_SRC: Array<IntArray> by lazy { buildRotFaceletSrc() }

    private fun buildRotFaceletSrc(): Array<IntArray> {
        fun idxToVec(idx: Int): Triple<Int, Int, Int> {
            val face = idx / 9
            val r = (idx % 9) / 3
            val c = idx % 3
            return when (face) {
                0 -> Triple(c - 1, 2, r - 1)   // U
                1 -> Triple(2, 1 - r, 1 - c)   // R
                2 -> Triple(c - 1, 1 - r, 2)   // F
                3 -> Triple(c - 1, -2, 1 - r)  // D
                4 -> Triple(-2, 1 - r, c - 1)  // L
                else -> Triple(1 - c, 1 - r, -2) // B
            }
        }
        val vecToIdx = HashMap<Triple<Int, Int, Int>, Int>(54)
        for (i in 0 until 54) vecToIdx[idxToVec(i)] = i

        val rot1Src = IntArray(54)
        for (src in 0 until 54) {
            val (x, y, z) = idxToVec(src)
            val dst = vecToIdx.getValue(Triple(z, x, y))
            rot1Src[dst] = src
        }
        val rot2Src = IntArray(54) { dst -> rot1Src[rot1Src[dst]] }
        return arrayOf(IntArray(54) { it }, rot1Src, rot2Src)
    }

    private fun rotateFacelets(facelets: String, rot: Int): String {
        if (rot == 0) return facelets
        val chars = charArrayOf('U', 'R', 'F', 'D', 'L', 'B')
        val colorMap = IntArray(6) { it }
        repeat(rot) {
            val next = IntArray(6)
            for (c in 0 until 6) next[c] = FACE_ROT[colorMap[c]]
            System.arraycopy(next, 0, colorMap, 0, 6)
        }
        val srcMap = ROT_FACELET_SRC[rot]
        val out = CharArray(54)
        for (dst in 0 until 54) {
            val ch = facelets[srcMap[dst]]
            val oldCol = when (ch) {
                'U' -> 0; 'R' -> 1; 'F' -> 2; 'D' -> 3; 'L' -> 4; 'B' -> 5
                else -> return facelets
            }
            out[dst] = chars[colorMap[oldCol]]
        }
        return String(out)
    }

    private fun unmapMoveIdx(m: Int, rot: Int): Int {
        var face = m / 3
        val pow = m % 3
        repeat(rot) { face = FACE_UNROT[face] }
        return face * 3 + pow
    }

    private fun invertMoveIdx(m: Int): Int {
        val face = m / 3
        val pow = m % 3 // 0=CW, 1=2, 2=CCW
        val invPow = when (pow) {
            0 -> 2
            2 -> 0
            else -> 1
        }
        return face * 3 + invPow
    }

    private fun invertCubie(c: Cubie): Cubie {
        val cp = IntArray(8)
        val co = IntArray(8)
        for (i in 0 until 8) {
            val piece = c.cp[i]
            cp[piece] = i
            co[piece] = (3 - c.co[i]) % 3
        }
        val ep = IntArray(12)
        val eo = IntArray(12)
        for (i in 0 until 12) {
            val piece = c.ep[i]
            ep[piece] = i
            eo[piece] = c.eo[i]
        }
        return Cubie(cp, co, ep, eo)
    }

    private fun qtmOfMoves(moves: IntArray): Int {
        var q = 0
        for (m in moves) q += if (m % 3 == 1) 2 else 1
        return q
    }

    private val solverPool: ExecutorService by lazy {
        val threads = minOf(6, Runtime.getRuntime().availableProcessors().coerceAtLeast(2))
        Executors.newFixedThreadPool(threads) { r ->
            Thread(r, "KuboDrift-3x3-Solver").apply { isDaemon = true }
        }
    }

    fun solve(state: CubeState, optimizeQtm: Boolean = false): RawResult {
        if (state.size != 3) return RawResult.Error(-1)
        return solveFacelets(
            facelets = state.toFaceletString(),
            targetHtm = 18,
            goodBudgetMs = 360L,
            fallbackBudgetMs = 750L,
            optimizeQtm = optimizeQtm,
            targetQtm = 21,
            parallel = true
        )
    }

    fun solveFacelets(
        facelets: String,
        targetHtm: Int = 20,
        goodBudgetMs: Long = 60L,
        fallbackBudgetMs: Long = 160L,
        optimizeQtm: Boolean = false,
        targetQtm: Int = 21,
        parallel: Boolean = true
    ): RawResult {
        val parsed = parseFacelets(facelets)
        if (parsed is ParseOutcome.Invalid) return RawResult.Error(parsed.code)
        val start0 = (parsed as ParseOutcome.Valid).cubie

        val startTwist = getTwist(start0.co)
        val startFlip = getFlip(start0.eo)
        val startSliceSorted = getSliceSorted(start0.ep)
        val startCp = encodePerm8(start0.cp, 0)
        val startUdEp = if (startSliceSorted < N_SLICE_PERM) encodePerm8(start0.ep, 0) else -1

        if (startTwist == 0 && startFlip == 0 && startSliceSorted == 0 && startCp == 0 && startUdEp == 0) {
            return RawResult.AlreadySolved
        }

        warmup()

        // Build 6 views: 3 cyclic URF rotations x (forward, inverse)
        val views = ArrayList<SearchContext>(6)
        val startTimeNs = System.nanoTime()
        val goodBudgetNs = goodBudgetMs * 1_000_000L
        val fallbackBudgetNs = fallbackBudgetMs * 1_000_000L

        for (rot in 0..2) {
            val rf = rotateFacelets(facelets, rot)
            val rp = parseFacelets(rf)
            if (rp !is ParseOutcome.Valid) continue
            val fwd = rp.cubie
            views.add(SearchContext(fwd, rot, inverted = false))
            views.add(SearchContext(invertCubie(fwd), rot, inverted = true))
        }

        val shared = SharedBest(
            targetHtm = targetHtm,
            startTimeNs = startTimeNs,
            goodBudgetNs = goodBudgetNs,
            fallbackBudgetNs = fallbackBudgetNs,
            optimizeQtm = optimizeQtm,
            targetQtm = targetQtm
        )

        if (parallel && views.size > 1) {
            val futures = ArrayList<Future<*>>(views.size)
            for (v in views) {
                futures.add(
                    solverPool.submit {
                        for (d1 in 0..12) {
                            if (shared.shouldStop(checkD1 = d1)) break
                            v.searchAtD1(d1, shared)
                        }
                    }
                )
            }
            for (f in futures) {
                f.get()
            }
        } else {
            // Round-robin iterative deepening on Phase-1 depth across all 6 views simultaneously
            for (d1 in 0..12) {
                if (shared.shouldStop(checkD1 = d1)) break
                for (v in views) {
                    if (shared.shouldStop(checkD1 = d1)) break
                    v.searchAtD1(d1, shared)
                }
            }
        }

        val best = shared.bestMoves ?: return RawResult.Error(if (shared.timedOut) 8 else 7)
        return RawResult.Success(best.map { ALL_MOVES[it] })
    }

    sealed interface MultiRawResult {
        data object AlreadySolved : MultiRawResult
        data class Success(val candidates: List<List<CubeMove>>) : MultiRawResult
        data class Error(val code: Int) : MultiRawResult
    }

    /**
     * Collects up to [maxCandidates] diverse short 3x3 solutions across all 6 symmetry/inverse views,
     * optimizing Quarter-Turn Metric (QTM) and exploring distinct Phase-1 trajectories (ideal for
     * QTM-playback Mirror Cube and Supercube center-spin selection on Mastermorphix).
     */
    fun solveFaceletsCandidates(
        facelets: String,
        maxCandidates: Int = 48,
        budgetMs: Long = 150L
    ): MultiRawResult {
        val parsed = parseFacelets(facelets)
        if (parsed is ParseOutcome.Invalid) return MultiRawResult.Error(parsed.code)
        val start0 = (parsed as ParseOutcome.Valid).cubie

        val startTwist = getTwist(start0.co)
        val startFlip = getFlip(start0.eo)
        val startSliceSorted = getSliceSorted(start0.ep)
        val startCp = encodePerm8(start0.cp, 0)
        val startUdEp = if (startSliceSorted < N_SLICE_PERM) encodePerm8(start0.ep, 0) else -1

        if (startTwist == 0 && startFlip == 0 && startSliceSorted == 0 && startCp == 0 && startUdEp == 0) {
            return MultiRawResult.AlreadySolved
        }

        warmup()

        val views = ArrayList<SearchContext>(6)
        val startTimeNs = System.nanoTime()
        val budgetNs = budgetMs * 1_000_000L

        for (rot in 0..2) {
            val rf = rotateFacelets(facelets, rot)
            val rp = parseFacelets(rf)
            if (rp !is ParseOutcome.Valid) continue
            val fwd = rp.cubie
            views.add(SearchContext(fwd, rot, inverted = false))
            views.add(SearchContext(invertCubie(fwd), rot, inverted = true))
        }

        val shared = SharedBest(
            targetHtm = 18,
            startTimeNs = startTimeNs,
            goodBudgetNs = budgetNs,
            fallbackBudgetNs = budgetNs,
            collectMode = true,
            maxCandidates = maxCandidates
        )

        for (d1 in 0..12) {
            if (shared.shouldStop(checkD1 = d1)) break
            for (v in views) {
                if (shared.shouldStop(checkD1 = d1)) break
                v.searchAtD1(d1, shared)
            }
        }

        if (shared.collected.isNotEmpty()) {
            val list = shared.collected.values.sortedBy { it.first }.map { it.second }.toMutableList()
            val bestM = shared.bestMoves?.map { ALL_MOVES[it] }
            if (bestM != null && list.none { it == bestM }) list.add(0, bestM)
            return MultiRawResult.Success(list)
        }
        val best = shared.bestMoves ?: return MultiRawResult.Error(if (shared.timedOut) 8 else 7)
        return MultiRawResult.Success(listOf(best.map { ALL_MOVES[it] }))
    }

    private sealed interface ParseOutcome {
        data class Valid(val cubie: Cubie) : ParseOutcome
        data class Invalid(val code: Int) : ParseOutcome
    }

    private fun parseFacelets(facelets: String): ParseOutcome {
        if (facelets.length != 54) return ParseOutcome.Invalid(1)
        val f = IntArray(54)
        val counts = IntArray(6)
        for (i in 0 until 54) {
            val col = when (facelets[i]) {
                'U' -> 0
                'R' -> 1
                'F' -> 2
                'D' -> 3
                'L' -> 4
                'B' -> 5
                else -> return ParseOutcome.Invalid(1)
            }
            f[i] = col
            counts[col]++
        }
        // Check distinct standard centers and exact 9 stickers per color
        for (face in 0 until 6) {
            if (f[face * 9 + 4] != face || counts[face] != 9) {
                return ParseOutcome.Invalid(1)
            }
        }

        // Parse 12 edges
        val ep = IntArray(12) { -1 }
        val eo = IntArray(12)
        val edgeSeen = BooleanArray(12)
        for (i in 0 until 12) {
            val c0 = f[EDGE_FACELETS[i][0]]
            val c1 = f[EDGE_FACELETS[i][1]]
            var matched = false
            for (j in 0 until 12) {
                val e0 = EDGE_COLORS[j][0]
                val e1 = EDGE_COLORS[j][1]
                if (c0 == e0 && c1 == e1) {
                    if (edgeSeen[j]) return ParseOutcome.Invalid(2)
                    edgeSeen[j] = true
                    ep[i] = j
                    eo[i] = 0
                    matched = true
                    break
                } else if (c0 == e1 && c1 == e0) {
                    if (edgeSeen[j]) return ParseOutcome.Invalid(2)
                    edgeSeen[j] = true
                    ep[i] = j
                    eo[i] = 1
                    matched = true
                    break
                }
            }
            if (!matched) return ParseOutcome.Invalid(2)
        }

        // Parse 8 corners
        val cp = IntArray(8) { -1 }
        val co = IntArray(8)
        val cornerSeen = BooleanArray(8)
        for (i in 0 until 8) {
            var ori = -1
            for (k in 0 until 3) {
                val c = f[CORNER_FACELETS[i][k]]
                if (c == 0 || c == 3) {
                    ori = k
                    break
                }
            }
            if (ori == -1) return ParseOutcome.Invalid(4)
            val c0 = f[CORNER_FACELETS[i][ori]]
            val c1 = f[CORNER_FACELETS[i][(ori + 1) % 3]]
            val c2 = f[CORNER_FACELETS[i][(ori + 2) % 3]]
            var matched = false
            for (j in 0 until 8) {
                val cc = CORNER_COLORS[j]
                if (c0 == cc[0] && c1 == cc[1] && c2 == cc[2]) {
                    if (cornerSeen[j]) return ParseOutcome.Invalid(4)
                    cornerSeen[j] = true
                    cp[i] = j
                    co[i] = ori
                    matched = true
                    break
                }
            }
            if (!matched) return ParseOutcome.Invalid(4)
        }

        // Orientation parity checks (edge flip first so 4x4 OLL parity maps cleanly to code 3)
        var eoSum = 0
        for (v in eo) eoSum += v
        if (eoSum % 2 != 0) return ParseOutcome.Invalid(3)

        var coSum = 0
        for (v in co) coSum += v
        if (coSum % 3 != 0) return ParseOutcome.Invalid(5)

        // Permutation parity check
        if (inversionParity(cp) != inversionParity(ep)) {
            return ParseOutcome.Invalid(6)
        }

        return ParseOutcome.Valid(Cubie(cp, co, ep, eo))
    }

    private fun inversionParity(perm: IntArray): Int {
        var parity = 0
        for (i in perm.indices) {
            val pi = perm[i]
            for (j in i + 1 until perm.size) {
                if (pi > perm[j]) parity = parity xor 1
            }
        }
        return parity
    }

    private fun buildTables() {
        moveCubies = Array(18) { m ->
            val facelets = CubeState.SOLVED.applyMove(ALL_MOVES[m]).toFaceletString()
            val outcome = parseFacelets(facelets)
            check(outcome is ParseOutcome.Valid) {
                "Internal move table error for ${ALL_MOVES[m]}: $outcome"
            }
            outcome.cubie
        }

        // 1. Twist move table (2187 * 18)
        twistMove = ShortArray(N_TWIST * 18)
        val co = IntArray(8)
        val dstCo = IntArray(8)
        for (t in 0 until N_TWIST) {
            setTwist(co, t)
            val base = t * 18
            for (m in 0 until 18) {
                val mv = moveCubies[m]
                for (i in 0 until 8) {
                    dstCo[i] = (co[mv.cp[i]] + mv.co[i]) % 3
                }
                twistMove[base + m] = getTwist(dstCo).toShort()
            }
        }

        // 2. Flip move table (2048 * 18)
        flipMove = ShortArray(N_FLIP * 18)
        val eo = IntArray(12)
        val dstEo = IntArray(12)
        for (fl in 0 until N_FLIP) {
            setFlip(eo, fl)
            val base = fl * 18
            for (m in 0 until 18) {
                val mv = moveCubies[m]
                for (i in 0 until 12) {
                    dstEo[i] = eo[mv.ep[i]] xor mv.eo[i]
                }
                flipMove[base + m] = getFlip(dstEo).toShort()
            }
        }

        // 3. SliceSorted move table (11880 * 18)
        sliceSortedMove = ShortArray(N_SLICE_SORTED * 18)
        val ep = IntArray(12)
        val dstEp = IntArray(12)
        for (ss in 0 until N_SLICE_SORTED) {
            setSliceSorted(ep, ss)
            val base = ss * 18
            for (m in 0 until 18) {
                val mv = moveCubies[m]
                for (i in 0 until 12) {
                    dstEp[i] = ep[mv.ep[i]]
                }
                sliceSortedMove[base + m] = getSliceSorted(dstEp).toShort()
            }
        }

        // Precompute Phase-1 slice-combo transition table locally for BFS pruning
        val sliceComboMove = ShortArray(N_SLICE_COMBO * 18)
        for (c in 0 until N_SLICE_COMBO) {
            val srcBase = (c * N_SLICE_PERM) * 18
            val dstBase = c * 18
            for (m in 0 until 18) {
                sliceComboMove[dstBase + m] = (sliceSortedMove[srcBase + m].toInt() / N_SLICE_PERM).toShort()
            }
        }

        // 4. Phase-2 corner permutation move table (40320 * 10)
        cpMove = CharArray(N_CORNER_PERM * 10)
        val cp = IntArray(8)
        val dstCp = IntArray(8)
        for (code in 0 until N_CORNER_PERM) {
            decodePerm8(cp, code)
            val base = code * 10
            for (pm in 0 until 10) {
                val mv = moveCubies[P2_TO_HTM[pm]]
                for (i in 0 until 8) {
                    dstCp[i] = cp[mv.cp[i]]
                }
                cpMove[base + pm] = encodePerm8(dstCp, 0).toChar()
            }
        }

        // 5. Phase-2 UD-edge permutation move table (40320 * 10)
        udEpMove = CharArray(N_UD_EDGE_PERM * 10)
        val uep = IntArray(8)
        val dstUep = IntArray(8)
        for (code in 0 until N_UD_EDGE_PERM) {
            decodePerm8(uep, code)
            val base = code * 10
            for (pm in 0 until 10) {
                val mv = moveCubies[P2_TO_HTM[pm]]
                for (i in 0 until 8) {
                    dstUep[i] = uep[mv.ep[i]]
                }
                udEpMove[base + pm] = encodePerm8(dstUep, 0).toChar()
            }
        }

        // 6. Phase-2 E-slice permutation move table (24 * 10)
        spMove = ByteArray(N_SLICE_PERM * 10)
        for (sp in 0 until N_SLICE_PERM) {
            val base = sp * 10
            for (pm in 0 until 10) {
                spMove[base + pm] = sliceSortedMove[sp * 18 + P2_TO_HTM[pm]].toByte()
            }
        }

        // 7. Exact BFS pruning tables
        twistSlicePrun = buildBfsPrunTable(
            nPrimary = N_TWIST,
            nSecondary = N_SLICE_COMBO,
            moveCount = 18
        ) { p, s, m ->
            val np = twistMove[p * 18 + m].toInt()
            val ns = sliceComboMove[s * 18 + m].toInt()
            np * N_SLICE_COMBO + ns
        }

        flipSlicePrun = buildBfsPrunTable(
            nPrimary = N_FLIP,
            nSecondary = N_SLICE_COMBO,
            moveCount = 18
        ) { p, s, m ->
            val np = flipMove[p * 18 + m].toInt()
            val ns = sliceComboMove[s * 18 + m].toInt()
            np * N_SLICE_COMBO + ns
        }

        cpSpPrun = buildBfsPrunTable(
            nPrimary = N_CORNER_PERM,
            nSecondary = N_SLICE_PERM,
            moveCount = 10
        ) { p, s, pm ->
            val np = cpMove[p * 10 + pm].code
            val ns = spMove[s * 10 + pm].toInt()
            np * N_SLICE_PERM + ns
        }

        udEpSpPrun = buildBfsPrunTable(
            nPrimary = N_UD_EDGE_PERM,
            nSecondary = N_SLICE_PERM,
            moveCount = 10
        ) { p, s, pm ->
            val np = udEpMove[p * 10 + pm].code
            val ns = spMove[s * 10 + pm].toInt()
            np * N_SLICE_PERM + ns
        }

        // 8. Exact G1 (E-slice permutation x G1 center-spin) HTM & QTM pruning tables (3,072 reachable states)
        spSpinHtmPrun = ByteArray(N_SLICE_PERM * 256) { -1 }
        val qH = ArrayDeque<Int>(3072)
        spSpinHtmPrun[0] = 0
        qH.add(0)
        var visitedH = 0
        while (qH.isNotEmpty()) {
            val idx = qH.removeFirst()
            visitedH++
            val sp = idx ushr 8
            val spins = unpackG1Spins(idx and 0xFF)
            val curD = spSpinHtmPrun[idx].toInt()
            val sBase = sp * 10
            for (pm in 0 until 10) {
                val nSp = spMove[sBase + pm].toInt()
                val nSpins = applySpinMove(spins, P2_TO_HTM[pm])
                val nIdx = (nSp shl 8) or packG1Spins(nSpins)
                if (spSpinHtmPrun[nIdx].toInt() == -1) {
                    spSpinHtmPrun[nIdx] = (curD + 1).toByte()
                    qH.add(nIdx)
                }
            }
        }
        check(visitedH == 3072) { "Expected 3072 reachable spSpin HTM states, got $visitedH" }

        val distQ = IntArray(N_SLICE_PERM * 256) { Int.MAX_VALUE }
        val maxB = 32
        val bucketsQ = Array(maxB) { ArrayDeque<Int>() }
        distQ[0] = 0
        bucketsQ[0].add(0)
        var visitedQ = 0
        for (d in 0 until maxB) {
            val q = bucketsQ[d]
            while (q.isNotEmpty()) {
                val idx = q.removeFirst()
                if (distQ[idx] != d) continue
                visitedQ++
                val sp = idx ushr 8
                val spins = unpackG1Spins(idx and 0xFF)
                val sBase = sp * 10
                for (pm in 0 until 10) {
                    val htmM = P2_TO_HTM[pm]
                    val cost = if (htmM % 3 == 1) 2 else 1
                    val nSp = spMove[sBase + pm].toInt()
                    val nSpins = applySpinMove(spins, htmM)
                    val nIdx = (nSp shl 8) or packG1Spins(nSpins)
                    val nd = d + cost
                    if (nd < distQ[nIdx] && nd < maxB) {
                        distQ[nIdx] = nd
                        bucketsQ[nd].add(nIdx)
                    }
                }
            }
            if (visitedQ == 3072) break
        }
        check(visitedQ == 3072) { "Expected 3072 reachable spSpin QTM states, got $visitedQ" }
        spSpinQtmPrun = ByteArray(N_SLICE_PERM * 256) { i ->
            if (distQ[i] == Int.MAX_VALUE) -1 else distQ[i].toByte()
        }
    }

    private inline fun buildBfsPrunTable(
        nPrimary: Int,
        nSecondary: Int,
        moveCount: Int,
        transition: (primary: Int, secondary: Int, move: Int) -> Int
    ): ByteArray {
        val total = nPrimary * nSecondary
        val table = ByteArray(total) { -1 }
        table[0] = 0
        var done = 1
        var depth = 0
        while (done < total) {
            val dByte = depth.toByte()
            val nextByte = (depth + 1).toByte()
            var added = 0
            for (idx in 0 until total) {
                if (table[idx] != dByte) continue
                val p = idx / nSecondary
                val s = idx - p * nSecondary
                for (m in 0 until moveCount) {
                    val nextIdx = transition(p, s, m)
                    if (table[nextIdx].toInt() == -1) {
                        table[nextIdx] = nextByte
                        added++
                    }
                }
            }
            check(added > 0) { "BFS pruning table stuck at depth $depth ($done / $total)" }
            done += added
            depth++
        }
        return table
    }

    private fun getTwist(co: IntArray): Int {
        var ret = 0
        for (i in 0 until 7) ret = ret * 3 + co[i]
        return ret
    }

    private fun setTwist(co: IntArray, twist: Int) {
        var t = twist
        var sum = 0
        for (i in 6 downTo 0) {
            val v = t % 3
            co[i] = v
            sum += v
            t /= 3
        }
        co[7] = (3 - (sum % 3)) % 3
    }

    private fun getFlip(eo: IntArray): Int {
        var ret = 0
        for (i in 0 until 11) ret = (ret shl 1) or eo[i]
        return ret
    }

    private fun setFlip(eo: IntArray, flip: Int) {
        var f = flip
        var sum = 0
        for (i in 10 downTo 0) {
            val v = f and 1
            eo[i] = v
            sum = sum xor v
            f = f shr 1
        }
        eo[11] = sum
    }

    private fun getSliceSorted(ep: IntArray): Int {
        var rank = 0
        var k = 1
        var v0 = 0
        var v1 = 0
        var v2 = 0
        var v3 = 0
        for (i in 0 until 12) {
            val piece = ep[i]
            if (piece >= 8) {
                rank += BINOM[i][k]
                val val4 = piece - 8
                when (k) {
                    1 -> v0 = val4
                    2 -> v1 = val4
                    3 -> v2 = val4
                    4 -> v3 = val4
                }
                k++
            }
        }
        val combo = 494 - rank
        val perm = encodePerm4(v0, v1, v2, v3)
        return combo * N_SLICE_PERM + perm
    }

    private fun setSliceSorted(ep: IntArray, idx: Int) {
        var rank = 494 - (idx / N_SLICE_PERM)
        val perm = idx % N_SLICE_PERM
        val chosen = BooleanArray(12)
        var k = 4
        for (i in 11 downTo 0) {
            if (k == 0) break
            val b = BINOM[i][k]
            if (rank >= b) {
                rank -= b
                chosen[i] = true
                k--
            }
        }
        val vals = IntArray(4)
        decodePerm4(vals, perm)
        var vi = 0
        var other = 0
        for (i in 0 until 12) {
            if (chosen[i]) {
                ep[i] = 8 + vals[vi++]
            } else {
                ep[i] = other++
            }
        }
    }

    private fun encodePerm4(v0: Int, v1: Int, v2: Int, v3: Int): Int {
        var c0 = 0
        if (v1 < v0) c0++
        if (v2 < v0) c0++
        if (v3 < v0) c0++
        var c1 = 0
        if (v2 < v1) c1++
        if (v3 < v1) c1++
        val c2 = if (v3 < v2) 1 else 0
        return c0 * 6 + c1 * 2 + c2
    }

    private fun decodePerm4(out: IntArray, code: Int) {
        var rem = code
        val used = BooleanArray(4)
        for (i in 0 until 4) {
            val f = FACTORIAL[3 - i]
            val q = rem / f
            rem -= q * f
            var count = 0
            for (v in 0 until 4) {
                if (!used[v]) {
                    if (count == q) {
                        out[i] = v
                        used[v] = true
                        break
                    }
                    count++
                }
            }
        }
    }

    private fun encodePerm8(arr: IntArray, offset: Int): Int {
        var code = 0
        for (i in 0 until 7) {
            val ai = arr[offset + i]
            var inv = 0
            for (j in i + 1 until 8) {
                if (arr[offset + j] < ai) inv++
            }
            code += inv * FACTORIAL[7 - i]
        }
        return code
    }

    private fun decodePerm8(out: IntArray, code: Int) {
        var rem = code
        val used = BooleanArray(8)
        for (i in 0 until 8) {
            val f = FACTORIAL[7 - i]
            val q = rem / f
            rem -= q * f
            var count = 0
            for (v in 0 until 8) {
                if (!used[v]) {
                    if (count == q) {
                        out[i] = v
                        used[v] = true
                        break
                    }
                    count++
                }
            }
        }
    }

    private fun skipMove(prevFace: Int, face: Int): Boolean =
        prevFace == face || prevFace - face == 3

    private class SharedBest(
        val targetHtm: Int,
        val startTimeNs: Long,
        val goodBudgetNs: Long,
        val fallbackBudgetNs: Long,
        val collectMode: Boolean = false,
        val maxCandidates: Int = 1,
        val optimizeQtm: Boolean = false,
        val targetQtm: Int = 21
    ) {
        @Volatile var bestHtm: Int = 28
        @Volatile var bestQtm: Int = Int.MAX_VALUE
        @Volatile var bestMoves: IntArray? = null
        val collected = LinkedHashMap<String, Pair<Int, List<CubeMove>>>()
        @Volatile var timedOut: Boolean = false
        @Volatile var stopSearch: Boolean = false

        private fun isGoodEnough(elapsed: Long): Boolean = if (optimizeQtm) {
            bestQtm <= targetQtm ||
                (bestQtm <= targetQtm + 2 && elapsed >= goodBudgetNs) ||
                elapsed >= fallbackBudgetNs
        } else {
            bestHtm <= targetHtm ||
                (bestHtm <= targetHtm + 1 && elapsed >= goodBudgetNs) ||
                elapsed >= fallbackBudgetNs
        }

        fun checkTime(localNodes: Int): Boolean {
            if (stopSearch) return true
            if ((localNodes and 0xFFF) == 0) {
                val elapsed = System.nanoTime() - startTimeNs
                if (elapsed >= HARD_TIMEOUT_NS) {
                    timedOut = true
                    stopSearch = true
                    return true
                }
                if (bestMoves != null) {
                    if (collectMode) {
                        if (elapsed >= fallbackBudgetNs || (bestQtm <= 20 && collected.size >= maxCandidates / 2)) {
                            stopSearch = true
                            return true
                        }
                    } else if (isGoodEnough(elapsed)) {
                        stopSearch = true
                        return true
                    }
                }
            }
            return stopSearch
        }

        fun shouldStop(checkD1: Int): Boolean {
            if (stopSearch || timedOut) return true
            if (!collectMode && !optimizeQtm && bestMoves != null && checkD1 >= bestHtm) return true
            if ((collectMode || optimizeQtm) && bestMoves != null && checkD1 >= bestQtm) return true
            val elapsed = System.nanoTime() - startTimeNs
            if (bestMoves != null) {
                if (collectMode) {
                    if (elapsed >= fallbackBudgetNs || (bestQtm <= 20 && collected.size >= maxCandidates / 2)) {
                        stopSearch = true
                        return true
                    }
                } else if (isGoodEnough(elapsed)) {
                    stopSearch = true
                    return true
                }
            }
            return false
        }

        private fun mapRawMoves(rawMoves: IntArray, rot: Int, inverted: Boolean): IntArray {
            val htm = rawMoves.size
            val mapped = IntArray(htm)
            if (inverted) {
                for (i in 0 until htm) {
                    mapped[i] = unmapMoveIdx(invertMoveIdx(rawMoves[htm - 1 - i]), rot)
                }
            } else {
                for (i in 0 until htm) {
                    mapped[i] = unmapMoveIdx(rawMoves[i], rot)
                }
            }
            return mapped
        }

        fun consider(rawMoves: IntArray, rot: Int, inverted: Boolean) = synchronized(this) {
            val htm = rawMoves.size
            val qtm = qtmOfMoves(rawMoves)
            if (collectMode) {
                var mapped: IntArray? = null
                if (qtm < bestQtm || (qtm == bestQtm && htm < bestHtm)) {
                    mapped = mapRawMoves(rawMoves, rot, inverted)
                    bestQtm = qtm
                    bestMoves = mapped
                }
                if (htm < bestHtm) {
                    if (mapped == null) mapped = mapRawMoves(rawMoves, rot, inverted)
                    bestHtm = htm
                    if (bestMoves == null) bestMoves = mapped
                }
                if (qtm <= bestQtm + 5 && htm <= 22) {
                    val m = mapped ?: mapRawMoves(rawMoves, rot, inverted)
                    val key = m.joinToString(",")
                    if (!collected.containsKey(key)) {
                        if (collected.size >= maxCandidates) {
                            // Evict the highest-QTM candidate so deeper low-QTM d1=9..12 solutions replace early d1=7..8 ones!
                            var worstKey: String? = null
                            var worstQ = qtm
                            for ((k, v) in collected) {
                                if (v.first > worstQ) {
                                    worstQ = v.first
                                    worstKey = k
                                }
                            }
                            if (worstKey != null) {
                                collected.remove(worstKey)
                                collected[key] = qtm to m.map { ALL_MOVES[it] }
                            }
                        } else {
                            collected[key] = qtm to m.map { ALL_MOVES[it] }
                        }
                    }
                }
                val elapsed = System.nanoTime() - startTimeNs
                if (elapsed >= fallbackBudgetNs) {
                    stopSearch = true
                }
                return@synchronized
            }

            val isBetter = if (optimizeQtm) {
                qtm < bestQtm || (qtm == bestQtm && htm < bestHtm)
            } else {
                htm < bestHtm || (htm == bestHtm && qtm < bestQtm)
            }
            if (isBetter) {
                val mapped = mapRawMoves(rawMoves, rot, inverted)
                bestHtm = htm
                bestQtm = qtm
                bestMoves = mapped
                val elapsed = System.nanoTime() - startTimeNs
                if (isGoodEnough(elapsed)) {
                    stopSearch = true
                }
            }
        }
    }

    private class SearchContext(
        private val start: Cubie,
        private val rot: Int,
        private val inverted: Boolean
    ) {
        private val startTwist = getTwist(start.co)
        private val startFlip = getFlip(start.eo)
        private val startSliceSorted = getSliceSorted(start.ep)
        private val p1Moves = IntArray(32)
        private val p2Moves = IntArray(32)
        private val tmpCpA = IntArray(8)
        private val tmpCpB = IntArray(8)
        private val tmpEpA = IntArray(12)
        private val tmpEpB = IntArray(12)

        private var activeShared: SharedBest? = null
        private var localNodes: Int = 0

        fun searchAtD1(d1: Int, shared: SharedBest) {
            if (!shared.collectMode && !shared.optimizeQtm && d1 >= shared.bestHtm) return
            if ((shared.collectMode || shared.optimizeQtm) && shared.bestMoves != null && d1 >= shared.bestQtm) return
            activeShared = shared
            localNodes = 0
            searchP1(startTwist, startFlip, startSliceSorted, d1, -1, 0)
        }

        private fun searchP1(
            twist: Int,
            flip: Int,
            sliceSorted: Int,
            rem: Int,
            prevFace: Int,
            depth: Int
        ): Boolean {
            val shared = activeShared!!
            if (shared.checkTime(++localNodes)) return true

            val combo = sliceSorted / N_SLICE_PERM
            val h1 = maxOf(
                twistSlicePrun[twist * N_SLICE_COMBO + combo].toInt(),
                flipSlicePrun[flip * N_SLICE_COMBO + combo].toInt()
            )
            if (h1 > rem) return false

            if (rem == 0) {
                if (depth > 0 && IS_P2_MOVE[p1Moves[depth - 1]]) return false

                val (cp, udEp) = computePhase2StartCoords(depth)
                val sp = sliceSorted
                val h2 = maxOf(
                    cpSpPrun[cp * N_SLICE_PERM + sp].toInt(),
                    udEpSpPrun[udEp * N_SLICE_PERM + sp].toInt()
                )
                val p1Qtm = if (shared.optimizeQtm) {
                    var q = 0
                    for (i in 0 until depth) q += if (p1Moves[i] % 3 == 1) 2 else 1
                    q
                } else 0
                val maxD2 = when {
                    shared.collectMode -> minOf(22, shared.bestHtm + 2) - depth
                    shared.optimizeQtm -> minOf(22, shared.bestQtm - 1 - p1Qtm)
                    else -> shared.bestHtm - 1 - depth
                }
                if (h2 <= maxD2) {
                    val initPrevFace = if (depth > 0) p1Moves[depth - 1] / 3 else -1
                    for (d2 in h2..maxD2) {
                        if (!shared.collectMode && !shared.optimizeQtm && depth + d2 >= shared.bestHtm) break
                        if (shared.optimizeQtm && p1Qtm + d2 >= shared.bestQtm) break
                        if (shared.collectMode && depth + d2 > minOf(22, shared.bestHtm + 2)) break
                        if (searchP2(cp, udEp, sp, d2, initPrevFace, 0)) {
                            if (shared.stopSearch || shared.timedOut) return true
                            val total = depth + d2
                            val sol = IntArray(total)
                            System.arraycopy(p1Moves, 0, sol, 0, depth)
                            for (i in 0 until d2) sol[depth + i] = P2_TO_HTM[p2Moves[i]]
                            shared.consider(sol, rot, inverted)
                            if (shared.collectMode) {
                                // Move on to other Phase-1 leaves once the shortest Phase-2 completion for this leaf is recorded
                                break
                            }
                            if (shared.optimizeQtm && p1Qtm + d2 >= shared.bestQtm) {
                                break
                            }
                            return shared.stopSearch
                        }
                        if (shared.stopSearch || shared.timedOut) return true
                    }
                }
                return false
            }

            val tBase = twist * 18
            val fBase = flip * 18
            val sBase = sliceSorted * 18
            val nextRem = rem - 1
            val nextDepth = depth + 1
            // In QTM mode, explore 90° quarter turns (pow 0, 2) before 180° half turns (pow 1)
            val order = if (shared.collectMode || shared.optimizeQtm) QTM_FIRST_MOVES else HTM_ORDER_MOVES
            for (mi in 0 until 18) {
                val m = order[mi]
                val face = m / 3
                if (skipMove(prevFace, face)) continue
                p1Moves[depth] = m
                if (searchP1(
                        twistMove[tBase + m].toInt(),
                        flipMove[fBase + m].toInt(),
                        sliceSortedMove[sBase + m].toInt(),
                        nextRem,
                        face,
                        nextDepth
                    )
                ) {
                    return true
                }
            }
            return false
        }

        private fun searchP2(
            cp: Int,
            udEp: Int,
            sp: Int,
            rem: Int,
            prevFace: Int,
            depth: Int
        ): Boolean {
            val shared = activeShared!!
            if (shared.checkTime(++localNodes)) return true

            val h2 = maxOf(
                cpSpPrun[cp * N_SLICE_PERM + sp].toInt(),
                udEpSpPrun[udEp * N_SLICE_PERM + sp].toInt()
            )
            if (h2 > rem) return false
            if (rem == 0) return true

            val cBase = cp * 10
            val uBase = udEp * 10
            val sBase = sp * 10
            val nextRem = rem - 1
            val nextDepth = depth + 1
            for (pm in 0 until 10) {
                val face = P2_FACES[pm]
                if (skipMove(prevFace, face)) continue
                p2Moves[depth] = pm
                if (searchP2(
                        cpMove[cBase + pm].code,
                        udEpMove[uBase + pm].code,
                        spMove[sBase + pm].toInt(),
                        nextRem,
                        face,
                        nextDepth
                    )
                ) {
                    return true
                }
            }
            return false
        }

        private fun computePhase2StartCoords(d1: Int): Pair<Int, Int> {
            var curCp = tmpCpA
            var nextCp = tmpCpB
            var curEp = tmpEpA
            var nextEp = tmpEpB
            System.arraycopy(start.cp, 0, curCp, 0, 8)
            System.arraycopy(start.ep, 0, curEp, 0, 12)
            for (step in 0 until d1) {
                val mv = moveCubies[p1Moves[step]]
                val mCp = mv.cp
                val mEp = mv.ep
                for (i in 0 until 8) nextCp[i] = curCp[mCp[i]]
                for (i in 0 until 12) nextEp[i] = curEp[mEp[i]]
                val tc = curCp; curCp = nextCp; nextCp = tc
                val te = curEp; curEp = nextEp; nextEp = te
            }
            return encodePerm8(curCp, 0) to encodePerm8(curEp, 0)
        }
    }

    private val HTM_ORDER_MOVES = IntArray(18) { it }
    private val QTM_FIRST_MOVES = intArrayOf(
        0, 2, 3, 5, 6, 8, 9, 11, 12, 14, 15, 17,
        1, 4, 7, 10, 13, 16
    )

    // ---- Supercube (center-spin-tracking) Two-Phase Kociemba ----

    private val SPIN_HLB_TABLE = ByteArray(4096) { code ->
        var h = 0
        for (f in 0 until 6) if (((code ushr (f * 2)) and 3) != 0) h++
        h.toByte()
    }

    private val SPIN_QLB_TABLE = ByteArray(4096) { code ->
        var q = 0
        for (f in 0 until 6) {
            val s = (code ushr (f * 2)) and 3
            q += when (s) {
                0 -> 0
                2 -> 2
                else -> 1
            }
        }
        q.toByte()
    }

    private val P2_QTM_ORDER = intArrayOf(0, 2, 5, 7, 1, 6, 3, 4, 8, 9)

    private fun packG1Spins(spins: Int): Int =
        (spins and 3) or
            (((spins ushr 6) and 3) shl 2) or
            (((spins ushr 3) and 1) shl 4) or
            (((spins ushr 5) and 1) shl 5) or
            (((spins ushr 9) and 1) shl 6) or
            (((spins ushr 11) and 1) shl 7)

    private fun unpackG1Spins(g1: Int): Int =
        (g1 and 3) or
            (((g1 ushr 4) and 1) shl 3) or
            (((g1 ushr 5) and 1) shl 5) or
            (((g1 ushr 2) and 3) shl 6) or
            (((g1 ushr 6) and 1) shl 9) or
            (((g1 ushr 7) and 1) shl 11)

    private fun applySpinMove(spins: Int, m: Int): Int {
        val shift = (m / 3) * 2
        val nextS = ((spins ushr shift) + (m % 3) + 1) and 3
        return (spins and (3 shl shift).inv()) or (nextS shl shift)
    }

    private fun packSpins(spins: IntArray): Int {
        var code = 0
        for (f in 0 until 6) code = code or ((spins[f] and 3) shl (f * 2))
        return code
    }

    private fun mapRawMovesStatic(rawMoves: IntArray, rot: Int, inverted: Boolean): IntArray {
        val htm = rawMoves.size
        val mapped = IntArray(htm)
        if (inverted) {
            for (i in 0 until htm) {
                mapped[i] = unmapMoveIdx(invertMoveIdx(rawMoves[htm - 1 - i]), rot)
            }
        } else {
            for (i in 0 until htm) {
                mapped[i] = unmapMoveIdx(rawMoves[i], rot)
            }
        }
        return mapped
    }

    private class SuperSharedBest(
        val targetQtm: Int,
        val startTimeNs: Long,
        val goodBudgetNs: Long,
        val fallbackBudgetNs: Long
    ) {
        var bestQtm: Int = Int.MAX_VALUE
        var bestHtm: Int = 40
        var bestMoves: IntArray? = null
        var timedOut: Boolean = false
        var stopSearch: Boolean = false
        private var nodes: Int = 0

        fun checkTime(): Boolean {
            if ((++nodes and 0xFFF) == 0) {
                val elapsed = System.nanoTime() - startTimeNs
                if (elapsed >= HARD_TIMEOUT_NS) {
                    timedOut = true
                    stopSearch = true
                    return true
                }
                if (bestMoves != null && (
                        bestQtm <= targetQtm ||
                            (bestQtm <= targetQtm + 6 && elapsed >= goodBudgetNs) ||
                            elapsed >= fallbackBudgetNs
                        )
                ) {
                    stopSearch = true
                    return true
                }
            }
            return stopSearch
        }

        fun shouldStop(checkD1: Int): Boolean {
            if (stopSearch || timedOut) return true
            if (bestMoves != null && checkD1 >= bestQtm) return true
            val elapsed = System.nanoTime() - startTimeNs
            if (bestMoves != null && (
                    bestQtm <= targetQtm ||
                        (bestQtm <= targetQtm + 6 && elapsed >= goodBudgetNs) ||
                        elapsed >= fallbackBudgetNs
                    )
            ) {
                stopSearch = true
                return true
            }
            return false
        }

        fun consider(rawMoves: IntArray, rot: Int, inverted: Boolean) {
            val htm = rawMoves.size
            val qtm = qtmOfMoves(rawMoves)
            if (qtm < bestQtm || (qtm == bestQtm && htm < bestHtm)) {
                bestQtm = qtm
                bestHtm = htm
                bestMoves = mapRawMovesStatic(rawMoves, rot, inverted)
                val elapsed = System.nanoTime() - startTimeNs
                if (bestQtm <= targetQtm ||
                    (bestQtm <= targetQtm + 6 && elapsed >= goodBudgetNs) ||
                    elapsed >= fallbackBudgetNs
                ) {
                    stopSearch = true
                }
            }
        }
    }

    private class SuperSearchContext(
        private val start: Cubie,
        private val startSpins: Int,
        private val rot: Int,
        private val inverted: Boolean
    ) {
        private val startTwist = getTwist(start.co)
        private val startFlip = getFlip(start.eo)
        private val startSliceSorted = getSliceSorted(start.ep)
        private val p1Moves = IntArray(32)
        private val p2Moves = IntArray(32)
        private val tmpCpA = IntArray(8)
        private val tmpCpB = IntArray(8)
        private val tmpEpA = IntArray(12)
        private val tmpEpB = IntArray(12)
        private var leafNodes: Int = 0
        private var activeShared: SuperSharedBest? = null

        fun searchAtD1(d1: Int, shared: SuperSharedBest) {
            if (shared.bestMoves != null && d1 >= shared.bestQtm) return
            activeShared = shared
            searchP1Super(startTwist, startFlip, startSliceSorted, startSpins, d1, -1, 0, 0)
        }

        private fun searchP1Super(
            twist: Int,
            flip: Int,
            sliceSorted: Int,
            spins: Int,
            rem: Int,
            prevFace: Int,
            depth: Int,
            curQtm: Int
        ): Boolean {
            val shared = activeShared!!
            if (shared.checkTime()) return true

            val combo = sliceSorted / N_SLICE_PERM
            // Faces R=1, F=2, L=4, B=5 must have even spin at G1 entry (Phase-2 uses only R2, F2, L2, B2)
            val oddRflb = Integer.bitCount(spins and 0x514)
            val h1 = maxOf(
                twistSlicePrun[twist * N_SLICE_COMBO + combo].toInt(),
                flipSlicePrun[flip * N_SLICE_COMBO + combo].toInt(),
                oddRflb
            )
            if (h1 > rem) return false
            if (shared.bestMoves != null && curQtm + h1 >= shared.bestQtm) return false

            if (rem == 0) {
                if (depth > 0 && IS_P2_MOVE[p1Moves[depth - 1]]) return false

                // Check exact G1 (sp, spins) parity & QTM lower bound FIRST (instant 50% pruning at 0 nodes!)
                val sp = sliceSorted
                val g1Idx = packG1Spins(spins)
                val spH = spSpinHtmPrun[sp * 256 + g1Idx].toInt()
                if (spH < 0) return false
                val spQ = spSpinQtmPrun[sp * 256 + g1Idx].toInt()
                if (shared.bestMoves != null && curQtm + spQ >= shared.bestQtm) return false

                val (cp, udEp) = computePhase2StartCoords(depth)
                val h2 = maxOf(
                    cpSpPrun[cp * N_SLICE_PERM + sp].toInt(),
                    udEpSpPrun[udEp * N_SLICE_PERM + sp].toInt(),
                    spH
                )
                if (shared.bestMoves != null && curQtm + maxOf(h2, spQ) >= shared.bestQtm) return false
                val maxD2 = if (shared.bestMoves != null) {
                    minOf(14, shared.bestQtm - curQtm - 1)
                } else {
                    if (depth >= 10) 15 else 13
                }
                val leafCap = if (shared.bestMoves != null) {
                    500
                } else {
                    if (depth >= 10) 2000 else 600
                }
                if (h2 <= maxD2) {
                    val initPrevFace = if (depth > 0) p1Moves[depth - 1] / 3 else -1
                    leafNodes = 0
                    for (d2 in h2..maxD2) {
                        if (shared.bestMoves != null && curQtm + d2 >= shared.bestQtm) break
                        if (leafNodes > leafCap) break
                        if (searchP2Super(cp, udEp, sp, spins, d2, initPrevFace, 0, curQtm, leafCap)) {
                            if (shared.stopSearch || shared.timedOut) return true
                            val total = depth + d2
                            val sol = IntArray(total)
                            System.arraycopy(p1Moves, 0, sol, 0, depth)
                            for (i in 0 until d2) sol[depth + i] = P2_TO_HTM[p2Moves[i]]
                            shared.consider(sol, rot, inverted)
                            break
                        }
                        if (shared.stopSearch || shared.timedOut) return true
                    }
                }
                return shared.stopSearch
            }

            val tBase = twist * 18
            val fBase = flip * 18
            val sBase = sliceSorted * 18
            val nextRem = rem - 1
            val nextDepth = depth + 1
            val order = QTM_FIRST_MOVES
            for (mi in 0 until 18) {
                val m = order[mi]
                val face = m / 3
                if (skipMove(prevFace, face)) continue
                p1Moves[depth] = m
                val mQtm = if (m % 3 == 1) 2 else 1
                if (searchP1Super(
                        twistMove[tBase + m].toInt(),
                        flipMove[fBase + m].toInt(),
                        sliceSortedMove[sBase + m].toInt(),
                        applySpinMove(spins, m),
                        nextRem,
                        face,
                        nextDepth,
                        curQtm + mQtm
                    )
                ) {
                    return true
                }
            }
            return false
        }

        private fun searchP2Super(
            cp: Int,
            udEp: Int,
            sp: Int,
            spins: Int,
            rem: Int,
            prevFace: Int,
            depth: Int,
            curQtm: Int,
            leafCap: Int
        ): Boolean {
            val shared = activeShared!!
            if (++leafNodes > leafCap) return false
            if (shared.checkTime()) return true

            val g1Idx = packG1Spins(spins)
            val spH = spSpinHtmPrun[sp * 256 + g1Idx].toInt()
            if (spH < 0 || spH > rem) return false
            val h2 = maxOf(
                cpSpPrun[cp * N_SLICE_PERM + sp].toInt(),
                udEpSpPrun[udEp * N_SLICE_PERM + sp].toInt()
            )
            if (h2 > rem) return false
            val spQ = spSpinQtmPrun[sp * 256 + g1Idx].toInt()
            if (shared.bestMoves != null && curQtm + maxOf(h2, spQ) >= shared.bestQtm) return false
            if (rem == 0) return cp == 0 && udEp == 0 && sp == 0 && spins == 0

            val cBase = cp * 10
            val uBase = udEp * 10
            val sBase = sp * 10
            val nextRem = rem - 1
            val nextDepth = depth + 1
            for (pi in 0 until 10) {
                val pm = P2_QTM_ORDER[pi]
                val face = P2_FACES[pm]
                if (skipMove(prevFace, face)) continue
                val htmM = P2_TO_HTM[pm]
                p2Moves[depth] = pm
                val mQtm = if (htmM % 3 == 1) 2 else 1
                if (searchP2Super(
                        cpMove[cBase + pm].code,
                        udEpMove[uBase + pm].code,
                        spMove[sBase + pm].toInt(),
                        applySpinMove(spins, htmM),
                        nextRem,
                        face,
                        nextDepth,
                        curQtm + mQtm,
                        leafCap
                    )
                ) {
                    return true
                }
            }
            return false
        }

        private fun computePhase2StartCoords(d1: Int): Pair<Int, Int> {
            var curCp = tmpCpA
            var nextCp = tmpCpB
            var curEp = tmpEpA
            var nextEp = tmpEpB
            System.arraycopy(start.cp, 0, curCp, 0, 8)
            System.arraycopy(start.ep, 0, curEp, 0, 12)
            for (step in 0 until d1) {
                val mv = moveCubies[p1Moves[step]]
                val mCp = mv.cp
                val mEp = mv.ep
                for (i in 0 until 8) nextCp[i] = curCp[mCp[i]]
                for (i in 0 until 12) nextEp[i] = curEp[mEp[i]]
                val tc = curCp; curCp = nextCp; nextCp = tc
                val te = curEp; curEp = nextEp; nextEp = te
            }
            return encodePerm8(curCp, 0) to encodePerm8(curEp, 0)
        }
    }

    /**
     * Solves a 3x3 Supercube (pieces + all 6 center CW 90-degree spins) directly inside
     * Two-Phase Kociemba search, avoiding separate trailing center-twist algorithms.
     */
    fun solveSupercube(
        facelets: String,
        centerSpins: IntArray,
        targetQtm: Int = 26,
        goodBudgetMs: Long = 200L,
        fallbackBudgetMs: Long = 650L
    ): RawResult {
        if (centerSpins.size != 6) return RawResult.Error(1)
        val parsed = parseFacelets(facelets)
        if (parsed is ParseOutcome.Invalid) return RawResult.Error(parsed.code)
        val start0 = (parsed as ParseOutcome.Valid).cubie

        val spinSum = centerSpins.sum()
        if ((spinSum and 1) != inversionParity(start0.cp)) return RawResult.Error(6)

        val startTwist = getTwist(start0.co)
        val startFlip = getFlip(start0.eo)
        val startSliceSorted = getSliceSorted(start0.ep)
        val startCp = encodePerm8(start0.cp, 0)
        val startUdEp = if (startSliceSorted < N_SLICE_PERM) encodePerm8(start0.ep, 0) else -1
        val startSpins = packSpins(centerSpins)

        if (startTwist == 0 && startFlip == 0 && startSliceSorted == 0 &&
            startCp == 0 && startUdEp == 0 && startSpins == 0
        ) {
            return RawResult.AlreadySolved
        }

        warmup()

        val views = ArrayList<SuperSearchContext>(6)
        val startTimeNs = System.nanoTime()
        val goodBudgetNs = goodBudgetMs * 1_000_000L
        val fallbackBudgetNs = fallbackBudgetMs * 1_000_000L

        for (rot in 0..2) {
            val rf = rotateFacelets(facelets, rot)
            val rp = parseFacelets(rf)
            if (rp !is ParseOutcome.Valid) continue
            val faceMap = IntArray(6) { it }
            repeat(rot) {
                val next = IntArray(6)
                for (f in 0 until 6) next[f] = FACE_ROT[faceMap[f]]
                System.arraycopy(next, 0, faceMap, 0, 6)
            }
            val rotSpins = IntArray(6)
            for (oldF in 0 until 6) {
                rotSpins[faceMap[oldF]] = centerSpins[oldF] and 3
            }
            val invSpins = IntArray(6) { f -> (4 - rotSpins[f]) and 3 }
            val fwd = rp.cubie
            views.add(SuperSearchContext(fwd, packSpins(rotSpins), rot, inverted = false))
            views.add(SuperSearchContext(invertCubie(fwd), packSpins(invSpins), rot, inverted = true))
        }

        val shared = SuperSharedBest(
            targetQtm = targetQtm,
            startTimeNs = startTimeNs,
            goodBudgetNs = goodBudgetNs,
            fallbackBudgetNs = fallbackBudgetNs
        )

        for (d1 in 0..12) {
            if (shared.shouldStop(checkD1 = d1)) break
            for (v in views) {
                if (shared.shouldStop(checkD1 = d1)) break
                v.searchAtD1(d1, shared)
            }
        }

        val best = shared.bestMoves ?: return RawResult.Error(if (shared.timedOut) 8 else 7)
        return RawResult.Success(best.map { ALL_MOVES[it] })
    }

    private const val HARD_TIMEOUT_NS = 4_000_000_000L   // 4 s hard safety limit
}
