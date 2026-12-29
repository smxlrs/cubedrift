package com.kubodrift.app.pyraminx

/**
 * Exact globally optimal pure-Kotlin IDA* solver for the Pyraminx.
 * Guarantees at most 11 body moves + 0..4 tip moves in < 2 ms per solve.
 */
object PyraminxSolver {

    sealed interface PyraminxSolveResult {
        data object AlreadySolved : PyraminxSolveResult
        data class Success(val moves: List<PyraminxMove>, val elapsedMs: Long) : PyraminxSolveResult
        data class Error(val code: Int, val message: String) : PyraminxSolveResult
    }

    private const val F = 0
    private const val R = 9
    private const val L = 18
    private const val D = 27

    // Axial centers ordered U, L, R, B (each in exact CW sticker order around vertex)
    private val CENTER_STICKERS = arrayOf(
        intArrayOf(F + 2, L + 2, R + 2), // U
        intArrayOf(F + 5, D + 7, L + 7), // L
        intArrayOf(F + 7, R + 5, D + 5), // R
        intArrayOf(R + 7, L + 5, D + 2)  // B
    )

    // Tips ordered U, L, R, B (same CW order as axial centers)
    private val TIP_STICKERS = arrayOf(
        intArrayOf(F + 0, L + 0, R + 0), // U
        intArrayOf(F + 4, D + 8, L + 8), // L
        intArrayOf(F + 8, R + 4, D + 4), // R
        intArrayOf(R + 8, L + 4, D + 0)  // B
    )

    // Missing face for each axial center (U->D, L->R, R->L, B->F)
    private val OPPOSITE_FACE = arrayOf(
        PyraminxFace.D,
        PyraminxFace.R,
        PyraminxFace.L,
        PyraminxFace.F
    )

    // 6 edges ordered UL, UR, UB, LR, RB, LB
    private val EDGE_STICKERS = arrayOf(
        intArrayOf(F + 1, L + 3), // 0 UL (G, B)
        intArrayOf(F + 3, R + 1), // 1 UR (G, R)
        intArrayOf(R + 3, L + 1), // 2 UB (R, B)
        intArrayOf(F + 6, D + 6), // 3 LR (G, Y)
        intArrayOf(R + 6, D + 1), // 4 RB (R, Y)
        intArrayOf(L + 6, D + 3)  // 5 LB (B, Y)
    )

    private val SOLVED_CENTER_COLORS = Array(4) { v ->
        Array(3) { k -> PyraminxState.SOLVED.get(CENTER_STICKERS[v][k]) }
    }

    private val SOLVED_EDGE_COLORS = Array(6) { e ->
        Array(2) { k -> PyraminxState.SOLVED.get(EDGE_STICKERS[e][k]) }
    }

    private val BODY_MOVES = PyraminxMove.BODY_MOVES // 8 moves
    private val MOVE_COUNT = BODY_MOVES.size

    private const val N_EP = 720 // 6!
    private const val N_EO = 32  // 2^5
    private const val N_CO = 81  // 3^4

    private val FACT = intArrayOf(1, 1, 2, 6, 24, 120, 720)

    private lateinit var moveEp: Array<IntArray>
    private lateinit var moveEo: Array<IntArray>
    private lateinit var moveCo: Array<IntArray>

    private lateinit var epMove: ShortArray
    private lateinit var eoMove: ByteArray
    private lateinit var coMove: ByteArray
    private lateinit var epEoPrun: ByteArray
    private lateinit var coEoPrun: ByteArray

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

    private data class ParsedState(
        val ep: IntArray,
        val eo: IntArray,
        val co: IntArray,
        val normalized: PyraminxState
    )

    private sealed interface ParseOutcome {
        data class Valid(val state: ParsedState) : ParseOutcome
        data class Invalid(val code: Int, val msg: String) : ParseOutcome
    }

    private fun parseState(state: PyraminxState, allowArbitraryOrientation: Boolean): ParseOutcome {
        val counts = state.colorCounts()
        val badCount = PyraminxColor.entries.any { (counts[it] ?: 0) != 9 }
        if (badCount) {
            return ParseOutcome.Invalid(1, "每种颜色必须恰好 9 格，请检查录入")
        }

        // Map observed face colors to canonical (G, R, B, Y) using the 4 axial centers
        val norm = if (allowArbitraryOrientation) {
            val faceColorByOpposite = HashMap<PyraminxFace, PyraminxColor>(4)
            val allColors = PyraminxColor.entries.toSet()
            for (v in 0 until 4) {
                val cSet = CENTER_STICKERS[v].map { state.get(it) }.toSet()
                if (cSet.size != 3) {
                    return ParseOutcome.Invalid(1, "中心角块颜色重复，请检查中心 3 格")
                }
                val missing = (allColors - cSet).single()
                faceColorByOpposite[OPPOSITE_FACE[v]] = missing
            }
            if (faceColorByOpposite.values.toSet().size != 4) {
                return ParseOutcome.Invalid(1, "四个轴心配色异常，无法组成合法金字塔")
            }
            val colorMap = faceColorByOpposite.entries.associate { (face, observed) ->
                observed to face.defaultColor
            }
            PyraminxState(state.facelets.map { colorMap.getValue(it) })
        } else {
            state
        }

        // Parse 4 axial centers (0..2 CW rotation)
        val co = IntArray(4)
        for (v in 0 until 4) {
            val s0 = norm.get(CENTER_STICKERS[v][0])
            val s1 = norm.get(CENTER_STICKERS[v][1])
            val s2 = norm.get(CENTER_STICKERS[v][2])
            val target = SOLVED_CENTER_COLORS[v]
            var found = -1
            for (rot in 0 until 3) {
                if (s0 == target[rot] && s1 == target[(rot + 1) % 3] && s2 == target[(rot + 2) % 3]) {
                    found = rot
                    break
                }
            }
            if (found == -1) {
                return ParseOutcome.Invalid(1, "中心角块朝向异常（颜色手性相反），请检查录入")
            }
            co[v] = found
        }

        // Validate 4 tips (must match the cyclic orientation of their axial center colors)
        for (v in 0 until 4) {
            val t0 = norm.get(TIP_STICKERS[v][0])
            val t1 = norm.get(TIP_STICKERS[v][1])
            val t2 = norm.get(TIP_STICKERS[v][2])
            val target = SOLVED_CENTER_COLORS[v]
            val valid = (0 until 3).any { rot ->
                t0 == target[rot] && t1 == target[(rot + 1) % 3] && t2 == target[(rot + 2) % 3]
            }
            if (!valid) {
                return ParseOutcome.Invalid(4, "小角块颜色组合异常，请检查 4 个尖角")
            }
        }

        // Parse 6 edges
        val ep = IntArray(6)
        val eo = IntArray(6)
        val seen = BooleanArray(6)
        for (i in 0 until 6) {
            val c0 = norm.get(EDGE_STICKERS[i][0])
            val c1 = norm.get(EDGE_STICKERS[i][1])
            var matched = false
            for (j in 0 until 6) {
                val e0 = SOLVED_EDGE_COLORS[j][0]
                val e1 = SOLVED_EDGE_COLORS[j][1]
                if (c0 == e0 && c1 == e1) {
                    if (seen[j]) return ParseOutcome.Invalid(2, "棱块重复，请核对 6 个棱块颜色")
                    seen[j] = true
                    ep[i] = j
                    eo[i] = 0
                    matched = true
                    break
                } else if (c0 == e1 && c1 == e0) {
                    if (seen[j]) return ParseOutcome.Invalid(2, "棱块重复，请核对 6 个棱块颜色")
                    seen[j] = true
                    ep[i] = j
                    eo[i] = 1
                    matched = true
                    break
                }
            }
            if (!matched) return ParseOutcome.Invalid(2, "棱块颜色异常，请核对 6 个棱块颜色")
        }

        // Edge orientation parity
        if (eo.sum() % 2 != 0) {
            return ParseOutcome.Invalid(3, "检测到单个棱块翻转（物理上无法还原）")
        }

        // Edge permutation parity (Pyraminx allows only even permutations!)
        var inv = 0
        for (i in 0 until 6) {
            for (j in i + 1 until 6) {
                if (ep[i] > ep[j]) inv = inv xor 1
            }
        }
        if (inv != 0) {
            return ParseOutcome.Invalid(6, "棱块奇偶校验错误（疑似两棱互换）")
        }

        return ParseOutcome.Valid(ParsedState(ep, eo, co, norm))
    }

    private fun buildTables() {
        moveEp = Array(MOVE_COUNT) { IntArray(6) }
        moveEo = Array(MOVE_COUNT) { IntArray(6) }
        moveCo = Array(MOVE_COUNT) { IntArray(4) }
        for (m in 0 until MOVE_COUNT) {
            val st = PyraminxState.SOLVED.applyMove(BODY_MOVES[m])
            val parsed = parseState(st, allowArbitraryOrientation = false)
            check(parsed is ParseOutcome.Valid) { "Internal Pyraminx move error for ${BODY_MOVES[m]}: $parsed" }
            moveEp[m] = parsed.state.ep
            moveEo[m] = parsed.state.eo
            moveCo[m] = parsed.state.co
        }

        // 1. Edge permutation move table (720 * 8)
        epMove = ShortArray(N_EP * MOVE_COUNT)
        val ep = IntArray(6)
        val nextEp = IntArray(6)
        for (code in 0 until N_EP) {
            decodePerm6(ep, code)
            for (m in 0 until MOVE_COUNT) {
                val mep = moveEp[m]
                for (i in 0 until 6) nextEp[i] = ep[mep[i]]
                epMove[code * MOVE_COUNT + m] = encodePerm6(nextEp).toShort()
            }
        }

        // 2. Edge orientation move table (32 * 8)
        eoMove = ByteArray(N_EO * MOVE_COUNT)
        val eo = IntArray(6)
        val nextEo = IntArray(6)
        for (code in 0 until N_EO) {
            decodeEo(eo, code)
            for (m in 0 until MOVE_COUNT) {
                val mep = moveEp[m]
                val meo = moveEo[m]
                for (i in 0 until 6) nextEo[i] = eo[mep[i]] xor meo[i]
                eoMove[code * MOVE_COUNT + m] = encodeEo(nextEo).toByte()
            }
        }

        // 3. Axial center orientation move table (81 * 8)
        coMove = ByteArray(N_CO * MOVE_COUNT)
        val co = IntArray(4)
        val nextCo = IntArray(4)
        for (code in 0 until N_CO) {
            decodeCo(co, code)
            for (m in 0 until MOVE_COUNT) {
                val mco = moveCo[m]
                for (i in 0 until 4) nextCo[i] = (co[i] + mco[i]) % 3
                coMove[code * MOVE_COUNT + m] = encodeCo(nextCo).toByte()
            }
        }

        // 4. Exact BFS pruning tables
        epEoPrun = ByteArray(N_EP * N_EO) { -1 }
        buildBfsPrun(epEoPrun, N_EO) { epIdx, eoIdx, m ->
            val nep = epMove[epIdx * MOVE_COUNT + m].toInt()
            val neo = eoMove[eoIdx * MOVE_COUNT + m].toInt()
            nep * N_EO + neo
        }

        coEoPrun = ByteArray(N_CO * N_EO) { -1 }
        buildBfsPrun(coEoPrun, N_EO) { coIdx, eoIdx, m ->
            val nco = coMove[coIdx * MOVE_COUNT + m].toInt()
            val neo = eoMove[eoIdx * MOVE_COUNT + m].toInt()
            nco * N_EO + neo
        }
    }

    private inline fun buildBfsPrun(
        table: ByteArray,
        stride: Int,
        transition: (p: Int, s: Int, m: Int) -> Int
    ) {
        val total = table.size
        val queue = IntArray(total)
        var head = 0
        var tail = 0
        table[0] = 0
        queue[tail++] = 0
        while (head < tail) {
            val cur = queue[head++]
            val nextDist = (table[cur] + 1).toByte()
            val p = cur / stride
            val s = cur - p * stride
            for (m in 0 until MOVE_COUNT) {
                val nxt = transition(p, s, m)
                if (table[nxt].toInt() == -1) {
                    table[nxt] = nextDist
                    queue[tail++] = nxt
                }
            }
        }
    }

    private fun encodePerm6(p: IntArray): Int {
        var code = 0
        for (i in 0 until 5) {
            val pi = p[i]
            var inv = 0
            for (j in i + 1 until 6) {
                if (p[j] < pi) inv++
            }
            code += inv * FACT[5 - i]
        }
        return code
    }

    private fun decodePerm6(out: IntArray, code: Int) {
        var rem = code
        val used = BooleanArray(6)
        for (i in 0 until 6) {
            val f = FACT[5 - i]
            val q = rem / f
            rem -= q * f
            var cnt = 0
            for (v in 0 until 6) {
                if (!used[v]) {
                    if (cnt == q) {
                        out[i] = v
                        used[v] = true
                        break
                    }
                    cnt++
                }
            }
        }
    }

    private fun encodeEo(eo: IntArray): Int {
        var code = 0
        for (i in 0 until 5) code = (code shl 1) or eo[i]
        return code
    }

    private fun decodeEo(out: IntArray, code: Int) {
        var v = code
        var parity = 0
        for (i in 4 downTo 0) {
            val b = v and 1
            out[i] = b
            parity = parity xor b
            v = v shr 1
        }
        out[5] = parity
    }

    private fun encodeCo(co: IntArray): Int {
        var code = 0
        for (i in 0 until 4) code = code * 3 + co[i]
        return code
    }

    private fun decodeCo(out: IntArray, code: Int) {
        var v = code
        for (i in 3 downTo 0) {
            out[i] = v % 3
            v /= 3
        }
    }

    fun solve(state: PyraminxState): PyraminxSolveResult {
        val t0 = System.nanoTime()
        if (state.isSolved()) return PyraminxSolveResult.AlreadySolved

        val parsed = parseState(state, allowArbitraryOrientation = true)
        if (parsed is ParseOutcome.Invalid) {
            return PyraminxSolveResult.Error(parsed.code, parsed.msg)
        }
        val ps = (parsed as ParseOutcome.Valid).state

        warmup()

        val ep0 = encodePerm6(ps.ep)
        val eo0 = encodeEo(ps.eo)
        val co0 = encodeCo(ps.co)

        // Optimal IDA* for body moves (max depth 11)
        val path = IntArray(12)
        var bodyMoves: List<PyraminxMove> = emptyList()
        if (ep0 != 0 || eo0 != 0 || co0 != 0) {
            var found = false
            for (limit in 0..11) {
                if (idaStar(ep0, eo0, co0, limit, -1, 0, path)) {
                    bodyMoves = (0 until limit).map { BODY_MOVES[path[it]] }
                    found = true
                    break
                }
            }
            if (!found) {
                return PyraminxSolveResult.Error(7, "未能找到金字塔还原步骤，请重试")
            }
        }

        // Align tips at the end (intuitive for users)
        var cur = ps.normalized.applyMoves(bodyMoves)
        val allMoves = ArrayList<PyraminxMove>(bodyMoves.size + 4)
        allMoves.addAll(bodyMoves)
        for ((v, axis) in PyraminxAxis.entries.withIndex()) {
            val tIdx = TIP_STICKERS[v][0]
            val cIdx = CENTER_STICKERS[v][0]
            if (cur.get(tIdx) != cur.get(cIdx)) {
                val cw = PyraminxMove.tipMove(axis, true)
                val ccw = PyraminxMove.tipMove(axis, false)
                if (cur.applyMove(cw).get(tIdx) == cur.get(cIdx)) {
                    allMoves.add(cw)
                    cur = cur.applyMove(cw)
                } else {
                    allMoves.add(ccw)
                    cur = cur.applyMove(ccw)
                }
            }
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        if (allMoves.isEmpty()) return PyraminxSolveResult.AlreadySolved
        check(state.applyMoves(allMoves).isSolved()) { "Internal Pyraminx solve verification failed" }
        return PyraminxSolveResult.Success(moves = allMoves, elapsedMs = elapsedMs)
    }

    private fun idaStar(
        ep: Int,
        eo: Int,
        co: Int,
        rem: Int,
        prevAxis: Int,
        depth: Int,
        path: IntArray
    ): Boolean {
        val h1 = epEoPrun[ep * N_EO + eo].toInt()
        val h2 = coEoPrun[co * N_EO + eo].toInt()
        if (h1 > rem || h2 > rem) return false
        if (rem == 0) return ep == 0 && eo == 0 && co == 0

        val epBase = ep * MOVE_COUNT
        val eoBase = eo * MOVE_COUNT
        val coBase = co * MOVE_COUNT
        for (m in 0 until MOVE_COUNT) {
            val axis = m / 2
            if (axis == prevAxis) continue
            path[depth] = m
            if (idaStar(
                    epMove[epBase + m].toInt(),
                    eoMove[eoBase + m].toInt(),
                    coMove[coBase + m].toInt(),
                    rem - 1,
                    axis,
                    depth + 1,
                    path
                )
            ) {
                return true
            }
        }
        return false
    }
}
