package com.kubodrift.app.cube

/**
 * Exact IDA* solver for 2x2x2 cube anchored at DBL using <U, R, F> moves.
 * Generates pure 90° quarter-turns (<= 14 QTM optimal moves).
 * Pruning tables are tiny: permDist[5040] + orientDist[729] (~23 KB).
 */
object PocketCubeSolver {

    private val ACTIVE_CORNERS = intArrayOf(0, 1, 2, 3, 4, 5, 7) // exclude DBL (6)
    private val CORNER_SLOT_OF_RAW = IntArray(8) { -1 }.apply {
        ACTIVE_CORNERS.forEachIndexed { idx, raw -> this[raw] = idx }
    }

    // 6 virtual quarter-turns in <U, R, F>
    private val MOVES = arrayOf(
        CubeMove.U, CubeMove.U_PRIME,
        CubeMove.R, CubeMove.R_PRIME,
        CubeMove.F, CubeMove.F_PRIME
    )
    private val MOVE_FACE = IntArray(6) { it / 2 }
    private val MOVE_SIGN = IntArray(6) { if (it % 2 == 0) 1 else -1 }

    // Canonical CW corner faces (face, isBottom, isRight) for size N (using m = N - 1)
    internal data class CornerPos(val f0: CubeFace, val r0: Int, val c0: Int,
                                  val f1: CubeFace, val r1: Int, val c1: Int,
                                  val f2: CubeFace, val r2: Int, val c2: Int)

    internal val CORNER_FACES = arrayOf(
        Triple(CubeFace.U, CubeFace.R, CubeFace.F), // 0 URF
        Triple(CubeFace.U, CubeFace.F, CubeFace.L), // 1 UFL
        Triple(CubeFace.U, CubeFace.L, CubeFace.B), // 2 ULB
        Triple(CubeFace.U, CubeFace.B, CubeFace.R), // 3 UBR
        Triple(CubeFace.D, CubeFace.F, CubeFace.R), // 4 DFR
        Triple(CubeFace.D, CubeFace.L, CubeFace.F), // 5 DLF
        Triple(CubeFace.D, CubeFace.B, CubeFace.L), // 6 DBL
        Triple(CubeFace.D, CubeFace.R, CubeFace.B)  // 7 DRB
    )

    internal val CORNER_COLORS = Array(8) { i ->
        val (a, b, c) = CORNER_FACES[i]
        Triple(a.defaultCenter, b.defaultCenter, c.defaultCenter)
    }

    private val FACT = IntArray(8).apply {
        this[0] = 1
        for (i in 1..7) this[i] = this[i - 1] * i
    }

    private val POW3 = IntArray(7).apply {
        this[0] = 1
        for (i in 1..6) this[i] = this[i - 1] * 3
    }

    private const val NUM_PERM = 5040
    private const val NUM_ORIENT = 729

    // Exact move actions on the 7 active corners derived directly from CubeState.solved(2)
    private lateinit var cornerPermByMove: Array<IntArray>
    private lateinit var cornerTwistByMove: Array<IntArray>
    private lateinit var permMove: Array<IntArray>
    private lateinit var orientMove: Array<IntArray>
    private lateinit var permDist: ByteArray
    private lateinit var orientDist: ByteArray
    private lateinit var permParity: ByteArray

    @Volatile
    private var initialized = false

    private fun ensureInit() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val solved = CubeState.solved(2)
            cornerPermByMove = Array(6) { IntArray(7) }
            cornerTwistByMove = Array(6) { IntArray(7) }

            for (mi in 0 until 6) {
                val moved = solved.applyMove(MOVES[mi])
                val (p, o) = extractRawCorners(moved)
                    ?: error("Failed to extract corners from solved 2x2 after ${MOVES[mi]}")
                for (si in 0 until 7) {
                    val rawSlot = ACTIVE_CORNERS[si]
                    val rawPiece = p[rawSlot]
                    val pieceIdx = CORNER_SLOT_OF_RAW[rawPiece]
                    check(pieceIdx >= 0) { "Anchor corner DBL moved by ${MOVES[mi]}" }
                    cornerPermByMove[mi][si] = pieceIdx
                    cornerTwistByMove[mi][si] = o[rawSlot]
                }
            }

            permMove = Array(NUM_PERM) { IntArray(6) }
            permParity = ByteArray(NUM_PERM)
            val tmpP = IntArray(7)
            val nxtP = IntArray(7)
            for (idx in 0 until NUM_PERM) {
                decodePerm(idx, tmpP)
                permParity[idx] = computeParity(tmpP).toByte()
                for (mi in 0 until 6) {
                    val map = cornerPermByMove[mi]
                    for (si in 0 until 7) {
                        nxtP[si] = tmpP[map[si]]
                    }
                    permMove[idx][mi] = encodePerm(nxtP)
                }
            }

            orientMove = Array(NUM_ORIENT) { IntArray(6) }
            val tmpO = IntArray(7)
            val nxtO = IntArray(7)
            for (idx in 0 until NUM_ORIENT) {
                decodeOrient(idx, tmpO)
                for (mi in 0 until 6) {
                    val pMap = cornerPermByMove[mi]
                    val oMap = cornerTwistByMove[mi]
                    for (si in 0 until 7) {
                        nxtO[si] = (tmpO[pMap[si]] + oMap[si]) % 3
                    }
                    orientMove[idx][mi] = encodeOrient(nxtO)
                }
            }

            permDist = bfsDist(NUM_PERM, permMove)
            orientDist = bfsDist(NUM_ORIENT, orientMove)
            initialized = true
        }
    }

    private fun bfsDist(size: Int, moveTable: Array<IntArray>): ByteArray {
        val dist = ByteArray(size) { -1 }
        val queue = IntArray(size)
        var head = 0
        var tail = 0
        dist[0] = 0
        queue[tail++] = 0
        while (head < tail) {
            val cur = queue[head++]
            val nd = (dist[cur] + 1).toByte()
            val row = moveTable[cur]
            for (mi in 0 until 6) {
                val nxt = row[mi]
                if (dist[nxt].toInt() == -1) {
                    dist[nxt] = nd
                    queue[tail++] = nxt
                }
            }
        }
        return dist
    }

    internal fun cornerCoords(size: Int, cornerIdx: Int): CornerPos {
        val m = size - 1
        return when (cornerIdx) {
            0 -> CornerPos(CubeFace.U, m, m, CubeFace.R, 0, 0, CubeFace.F, 0, m) // URF
            1 -> CornerPos(CubeFace.U, m, 0, CubeFace.F, 0, 0, CubeFace.L, 0, m) // UFL
            2 -> CornerPos(CubeFace.U, 0, 0, CubeFace.L, 0, 0, CubeFace.B, 0, m) // ULB
            3 -> CornerPos(CubeFace.U, 0, m, CubeFace.B, 0, 0, CubeFace.R, 0, m) // UBR
            4 -> CornerPos(CubeFace.D, 0, m, CubeFace.F, m, m, CubeFace.R, m, 0) // DFR
            5 -> CornerPos(CubeFace.D, 0, 0, CubeFace.L, m, m, CubeFace.F, m, 0) // DLF
            6 -> CornerPos(CubeFace.D, m, 0, CubeFace.B, m, m, CubeFace.L, m, 0) // DBL
            7 -> CornerPos(CubeFace.D, m, m, CubeFace.R, m, m, CubeFace.B, m, 0) // DRB
            else -> error("Invalid corner index $cornerIdx")
        }
    }

    internal fun extractRawCorners(state: CubeState): Pair<IntArray, IntArray>? {
        val perm = IntArray(8)
        val orient = IntArray(8)
        val seen = BooleanArray(8)
        val size = state.size
        for (slot in 0 until 8) {
            val cp = cornerCoords(size, slot)
            val c0 = state.get(cp.f0, cp.r0, cp.c0)
            val c1 = state.get(cp.f1, cp.r1, cp.c1)
            val c2 = state.get(cp.f2, cp.r2, cp.c2)
            val matched = matchCorner(c0, c1, c2) ?: return null
            val (piece, twist) = matched
            if (seen[piece]) return null
            seen[piece] = true
            perm[slot] = piece
            orient[slot] = twist
        }
        return perm to orient
    }

    private fun matchCorner(c0: CubeColor, c1: CubeColor, c2: CubeColor): Pair<Int, Int>? {
        for (piece in 0 until 8) {
            val (p0, p1, p2) = CORNER_COLORS[piece]
            if (c0 == p0 && c1 == p1 && c2 == p2) return piece to 0
            if (c1 == p0 && c2 == p1 && c0 == p2) return piece to 1
            if (c2 == p0 && c0 == p1 && c1 == p2) return piece to 2
        }
        return null
    }

    private fun oppositeFace(f: CubeFace): CubeFace = when (f) {
        CubeFace.U -> CubeFace.D
        CubeFace.D -> CubeFace.U
        CubeFace.R -> CubeFace.L
        CubeFace.L -> CubeFace.R
        CubeFace.F -> CubeFace.B
        CubeFace.B -> CubeFace.F
    }

    private fun stickerOfCornerAtFace(state: CubeState, slot: Int, face: CubeFace): CubeColor {
        val cp = cornerCoords(state.size, slot)
        return when (face) {
            cp.f0 -> state.get(cp.f0, cp.r0, cp.c0)
            cp.f1 -> state.get(cp.f1, cp.r1, cp.c1)
            cp.f2 -> state.get(cp.f2, cp.r2, cp.c2)
            else -> error("Face $face not part of corner $slot")
        }
    }

    private fun faceTripleOfCorner(slot: Int): Triple<CubeFace, CubeFace, CubeFace> = CORNER_FACES[slot]

    /**
     * Re-indexes the 2x2 cube so the physical {D, B, L} corner sits at virtual DBL in solved orientation.
     * Returns (virtualPerm[7], virtualOrient[7], virtualToPhysicalFaceMap) or null if invalid.
     */
    private fun normalizeToDblAnchor(state: CubeState): Triple<Int, Int, Map<CubeFace, CubeFace>>? {
        val (rawPerm, rawOrient) = extractRawCorners(state) ?: return null
        val twistSum = rawOrient.sum()
        if (twistSum % 3 != 0) return null

        // Find physical slot containing piece 6 (DBL)
        val dblSlot = rawPerm.indexOf(6)
        if (dblSlot < 0) return null
        val (f0, f1, f2) = faceTripleOfCorner(dblSlot)
        val twist = rawOrient[dblSlot]
        // Which physical face currently holds D, B, L of the DBL piece?
        val (faceOfD, faceOfB, faceOfL) = when (twist) {
            0 -> Triple(f0, f1, f2)
            1 -> Triple(f1, f2, f0)
            else -> Triple(f2, f0, f1)
        }

        val v2p = mapOf(
            CubeFace.D to faceOfD,
            CubeFace.B to faceOfB,
            CubeFace.L to faceOfL,
            CubeFace.U to oppositeFace(faceOfD),
            CubeFace.F to oppositeFace(faceOfB),
            CubeFace.R to oppositeFace(faceOfL)
        )

        val virtPerm = IntArray(7)
        val virtOrient = IntArray(7)
        for (si in 0 until 7) {
            val vSlot = ACTIVE_CORNERS[si]
            val (vf0, vf1, vf2) = faceTripleOfCorner(vSlot)
            val pf0 = v2p.getValue(vf0)
            val pf1 = v2p.getValue(vf1)
            val pf2 = v2p.getValue(vf2)
            val targetSet = setOf(pf0, pf1, pf2)
            val pSlot = (0 until 8).firstOrNull { cand ->
                val (cf0, cf1, cf2) = faceTripleOfCorner(cand)
                setOf(cf0, cf1, cf2) == targetSet
            } ?: return null
            val c0 = stickerOfCornerAtFace(state, pSlot, pf0)
            val c1 = stickerOfCornerAtFace(state, pSlot, pf1)
            val c2 = stickerOfCornerAtFace(state, pSlot, pf2)
            val matched = matchCorner(c0, c1, c2) ?: return null
            val pieceIdx = CORNER_SLOT_OF_RAW[matched.first]
            if (pieceIdx < 0) return null
            virtPerm[si] = pieceIdx
            virtOrient[si] = matched.second
        }

        return Triple(encodePerm(virtPerm), encodeOrient(virtOrient), v2p)
    }

    fun solve(state: CubeState): SolveResult {
        val t0 = System.nanoTime()
        if (state.size != 2) {
            return SolveResult.Error(-1, "二阶求解器仅支持 2×2 魔方")
        }

        val counts = state.colorCounts()
        val mismatched = CubeColor.entries.filter { (counts[it] ?: 0) != 4 }
        if (mismatched.isNotEmpty()) {
            val detail = mismatched.joinToString("、") { "${it.displayName}${counts[it] ?: 0}/4" }
            return SolveResult.Error(1, "每种颜色必须恰好 4 格，当前：$detail")
        }

        if (state.isSolved()) {
            return SolveResult.AlreadySolved
        }

        val rawExtracted = extractRawCorners(state)
            ?: return SolveResult.Error(4, "角块组合异常（8 个角块未唯一匹配），请检查录入颜色")
        if (rawExtracted.second.sum() % 3 != 0) {
            return SolveResult.Error(5, "检测到单个角块扭转（物理上无法还原），请检查是否有角块颜色录反")
        }

        val (startPerm, startOrient, v2p) = normalizeToDblAnchor(state)
            ?: return SolveResult.Error(4, "角块状态异常，无法建立二阶基准坐标系")

        if (startPerm == 0 && startOrient == 0) {
            return SolveResult.AlreadySolved
        }

        ensureInit()

        val path = IntArray(15)
        var foundLen = -1
        val minBound = maxOf(permDist[startPerm].toInt(), orientDist[startOrient].toInt())
        val parityStart = permParity[startPerm].toInt()
        for (limit in minBound..14) {
            // Each quarter-turn flips 7-corner permutation parity.
            if ((limit and 1) != parityStart) continue
            if (dfs(startPerm, startOrient, 0, limit, -1, path)) {
                foundLen = limit
                break
            }
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        if (foundLen < 0) {
            return SolveResult.Error(7, "二阶魔方在 14 步内未找到解法，请检查颜色")
        }

        val resultMoves = ArrayList<CubeMove>(foundLen)
        for (i in 0 until foundLen) {
            val vm = MOVES[path[i]]
            val physicalFace = v2p.getValue(vm.face)
            resultMoves.add(CubeMove.of(physicalFace, MoveLayer.OUTER, vm.quarterTurns))
        }
        return SolveResult.Success(moves = resultMoves, elapsedMs = elapsedMs)
    }

    private fun dfs(
        perm: Int,
        orient: Int,
        depth: Int,
        limit: Int,
        lastMove: Int,
        path: IntArray
    ): Boolean {
        val h = maxOf(permDist[perm].toInt(), orientDist[orient].toInt())
        if (depth + h > limit) return false
        if (perm == 0 && orient == 0) return true
        if (depth == limit) return false

        val lastFace = if (lastMove >= 0) MOVE_FACE[lastMove] else -1
        val pRow = permMove[perm]
        val oRow = orientMove[orient]

        for (mi in 0 until 6) {
            val f = MOVE_FACE[mi]
            if (f == lastFace) {
                // Only allow same-face repeat in canonical CW+CW direction (avoid CW+CCW and CCW+CCW).
                if (mi != lastMove || MOVE_SIGN[mi] != 1) continue
                // Never allow 3 identical quarter-turns in a row.
                if (depth >= 2 && path[depth - 2] == mi) continue
            }
            path[depth] = mi
            if (dfs(pRow[mi], oRow[mi], depth + 1, limit, mi, path)) return true
        }
        return false
    }

    private fun encodePerm(p: IntArray): Int {
        var idx = 0
        for (i in 0 until 7) {
            var smaller = 0
            for (j in i + 1 until 7) {
                if (p[j] < p[i]) smaller++
            }
            idx += smaller * FACT[6 - i]
        }
        return idx
    }

    private fun decodePerm(idx: Int, out: IntArray) {
        var rem = idx
        val avail = IntArray(7) { it }
        for (i in 0 until 7) {
            val f = FACT[6 - i]
            val q = rem / f
            rem %= f
            out[i] = avail[q]
            for (k in q until 6 - i) {
                avail[k] = avail[k + 1]
            }
        }
    }

    private fun computeParity(p: IntArray): Int {
        var inv = 0
        for (i in 0 until 7) {
            for (j in i + 1 until 7) {
                if (p[i] > p[j]) inv++
            }
        }
        return inv and 1
    }

    private fun encodeOrient(o: IntArray): Int {
        var idx = 0
        for (i in 0 until 6) {
            idx = idx * 3 + o[i]
        }
        return idx
    }

    private fun decodeOrient(idx: Int, out: IntArray) {
        var rem = idx
        var sum = 0
        for (i in 5 downTo 0) {
            val d = rem % 3
            rem /= 3
            out[i] = d
            sum += d
        }
        out[6] = (3 - (sum % 3)) % 3
    }
}
