package com.kubodrift.app.cube

/**
 * High-efficiency pure-Kotlin reduction solver for 6×6×6 and 7×7×7 cubes:
 * 1. Face-by-face Centers (U → D → F → R → adjacent B/L):
 *    - Multi-orientation axis selection, aligned multi-bar insertion (1–5 moves),
 *      exact 24-wing orbit OLL-parity elimination right after Face 1 (4 QTM vs 19 QTM per orbit),
 *      and pure 3-cycle commutators across ALL center orbits (including 7×7 T-centers).
 * 2. True 4-Slice Freeslice Beam Search (2U, 3U, 3D, 2D) pairing the first 7–9 full composite
 *    edges into U/D slots at ~3.5 QTM/wing, followed by Two-Pass L4E finish (INNER_3 then INNER).
 * 3. Parallel-axis commuting slice simplifier + Virtual 3×3 solve (+ 6×6 PLL parity).
 */
object BigCubeSolver {

    private val FACES = CubeFace.entries // U, R, F, D, L, B

    private fun axisOf(face: CubeFace): Int = when (face) {
        CubeFace.U, CubeFace.D -> 0
        CubeFace.R, CubeFace.L -> 1
        CubeFace.F, CubeFace.B -> 2
    }

    private fun qtmCost(moves: List<CubeMove>): Int {
        var total = 0
        for (m in moves) total += if (m.quarterTurns == 2) 2 else 1
        return total
    }

    // ---- 24-element proper cube rotation conjugation table ----

    private data class FaceMap(val map: IntArray, val inv: IntArray) {
        fun apply(face: CubeFace): CubeFace = FACES[map[face.ordinal]]
        fun unapply(face: CubeFace): CubeFace = FACES[inv[face.ordinal]]
        fun conjugate(move: CubeMove): CubeMove =
            CubeMove.of(apply(move.face), move.layer, move.quarterTurns)
        fun conjugate(moves: List<CubeMove>): List<CubeMove> = moves.map { conjugate(it) }
    }

    private fun compose(a: IntArray, b: IntArray): IntArray = IntArray(6) { i -> a[b[i]] }

    private fun invertMap(m: IntArray): IntArray {
        val out = IntArray(6)
        for (i in 0..5) out[m[i]] = i
        return out
    }

    // U=0, R=1, F=2, D=3, L=4, B=5
    // rotY (CW from +Y): F->L, L->B, B->R, R->F
    private val ROT_Y = intArrayOf(0, 2, 4, 3, 5, 1)
    // rotX (CW from +X): F->U, U->B, B->D, D->F
    private val ROT_X = intArrayOf(5, 1, 0, 2, 4, 3)
    private val ROT_X_INV = invertMap(ROT_X)
    private val ROT_X2 = compose(ROT_X, ROT_X)

    private val ALL_FACE_MAPS: List<FaceMap> by lazy {
        val id = intArrayOf(0, 1, 2, 3, 4, 5)
        val seen = HashSet<String>()
        val queue = ArrayDeque<IntArray>()
        val out = ArrayList<FaceMap>(24)
        queue.add(id)
        seen.add(id.joinToString(","))
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            out.add(FaceMap(cur, invertMap(cur)))
            for (gen in arrayOf(ROT_X, ROT_Y)) {
                val next = compose(gen, cur)
                val key = next.joinToString(",")
                if (seen.add(key)) queue.add(next)
            }
        }
        out
    }

    // 6 distinct orientations placing each of the 6 physical faces onto logical U
    private val SIX_AXIS_MAPS: List<FaceMap> by lazy {
        FACES.map { targetU -> ALL_FACE_MAPS.first { it.apply(CubeFace.U) == targetU } }
    }

    // ---- Edge geometry (12 edges, k in 1..n-2 ordered consistently along each edge) ----

    private data class StickerCoord(val face: CubeFace, val r: Int, val c: Int)

    private data class EdgeDef(
        val name: String,
        val f0: CubeFace,
        val f1: CubeFace,
        val coords0: Array<StickerCoord>, // length n-2 (k = 1..n-2)
        val coords1: Array<StickerCoord>,
        val flat0: IntArray,
        val flat1: IntArray
    )

    private fun buildEdges(n: Int): Array<EdgeDef> {
        val m = n - 1
        val w = n - 2
        fun e(name: String, f0: CubeFace, f1: CubeFace, p0: (Int) -> Pair<Int, Int>, p1: (Int) -> Pair<Int, Int>): EdgeDef {
            val c0 = Array(w) { i -> val (r, c) = p0(i + 1); StickerCoord(f0, r, c) }
            val c1 = Array(w) { i -> val (r, c) = p1(i + 1); StickerCoord(f1, r, c) }
            val fl0 = IntArray(w) { i -> c0[i].face.offset(n) + c0[i].r * n + c0[i].c }
            val fl1 = IntArray(w) { i -> c1[i].face.offset(n) + c1[i].r * n + c1[i].c }
            return EdgeDef(name, f0, f1, c0, c1, fl0, fl1)
        }
        return arrayOf(
            // 0..3: U-layer
            e("UF", CubeFace.U, CubeFace.F, { k -> m to k }, { k -> 0 to k }),
            e("UR", CubeFace.U, CubeFace.R, { k -> k to m }, { k -> 0 to (m - k) }),
            e("UB", CubeFace.U, CubeFace.B, { k -> 0 to (m - k) }, { k -> 0 to k }),
            e("UL", CubeFace.U, CubeFace.L, { k -> (m - k) to 0 }, { k -> 0 to (m - k) }),
            // 4..7: D-layer
            e("DF", CubeFace.D, CubeFace.F, { k -> 0 to k }, { k -> m to k }),
            e("DR", CubeFace.D, CubeFace.R, { k -> (m - k) to m }, { k -> m to (m - k) }),
            e("DB", CubeFace.D, CubeFace.B, { k -> m to (m - k) }, { k -> m to k }),
            e("DL", CubeFace.D, CubeFace.L, { k -> k to 0 }, { k -> m to (m - k) }),
            // 8..11: E-layer (vertical, k=1 is top row near U, k=m-1 is bottom row near D)
            e("FR", CubeFace.F, CubeFace.R, { k -> k to m }, { k -> k to 0 }),
            e("FL", CubeFace.F, CubeFace.L, { k -> k to 0 }, { k -> k to m }),
            e("BL", CubeFace.B, CubeFace.L, { k -> k to m }, { k -> k to 0 }),
            e("BR", CubeFace.B, CubeFace.R, { k -> k to 0 }, { k -> k to m })
        )
    }

    private data class EdgeKey(val c0: CubeColor, val c1: CubeColor)

    private const val EDGE_UF = 0
    private const val EDGE_FR = 8
    private const val EDGE_FL = 9
    private const val EDGE_BL = 10
    private const val EDGE_BR = 11

    // Standard in-place edge flip at FR / FL (preserves all 6 centers and all other 11 edges)
    private val FLIP_FR = CubeMove.parseSequence("R U R' F R' F' R")
    private val FLIP_FL = CubeMove.parseSequence("L' U' L F' L F L'")

    private val U_EDGE_SWAPS: List<List<CubeMove>> = listOf(
        "R U' R'", "R U R'", "R U2 R'",
        "L' U L", "L' U' L", "L' U2 L",
        "F' U F", "F' U' F",
        "B U' B'", "B U B'"
    ).map { CubeMove.parseSequence(it) }

    private val D_EDGE_SWAPS: List<List<CubeMove>> = listOf(
        "R' D R", "R' D' R", "R' D2 R",
        "L D' L'", "L D L'", "L D2 L'",
        "F D' F'", "F D F'",
        "B' D B", "B' D' B"
    ).map { CubeMove.parseSequence(it) }

    // Corner sticker triplets used to deduce target face colors for even (6×6) cubes
    private val CORNER_TRIPLETS = arrayOf(
        arrayOf(CubeFace.U to (0 to 0), CubeFace.B to (0 to 1), CubeFace.L to (0 to 0)),
        arrayOf(CubeFace.U to (0 to 1), CubeFace.B to (0 to 0), CubeFace.R to (0 to 1)),
        arrayOf(CubeFace.U to (1 to 1), CubeFace.F to (0 to 1), CubeFace.R to (0 to 0)),
        arrayOf(CubeFace.U to (1 to 0), CubeFace.F to (0 to 0), CubeFace.L to (0 to 1)),
        arrayOf(CubeFace.D to (0 to 0), CubeFace.F to (1 to 0), CubeFace.L to (1 to 1)),
        arrayOf(CubeFace.D to (0 to 1), CubeFace.F to (1 to 1), CubeFace.R to (1 to 0)),
        arrayOf(CubeFace.D to (1 to 1), CubeFace.B to (1 to 0), CubeFace.R to (1 to 1)),
        arrayOf(CubeFace.D to (1 to 0), CubeFace.B to (1 to 1), CubeFace.L to (1 to 0))
    )

    // ---- 3D Chiral Wing Key Helper (for exact 24-wing orbit parity check) ----

    private fun faceNormal(faceOrd: Int): Triple<Int, Int, Int> = when (faceOrd) {
        0 -> Triple(0, 1, 0)   // U
        1 -> Triple(1, 0, 0)   // R
        2 -> Triple(0, 0, 1)   // F
        3 -> Triple(0, -1, 0)  // D
        4 -> Triple(-1, 0, 0)  // L
        else -> Triple(0, 0, -1) // B
    }

    private fun stickerPosScaled(s: StickerCoord, n: Int): Triple<Int, Int, Int> {
        val m = n - 1
        val u = 2 * s.c - m
        val v = m - 2 * s.r
        return when (s.face) {
            CubeFace.F -> Triple(u, v, n)
            CubeFace.B -> Triple(-u, v, -n)
            CubeFace.R -> Triple(n, v, -u)
            CubeFace.L -> Triple(-n, v, u)
            CubeFace.U -> Triple(u, n, -v)
            CubeFace.D -> Triple(u, -n, v)
        }
    }

    private fun chiralWingCode(
        fOrd0: Int,
        coord0: StickerCoord,
        fOrd1: Int,
        coord1: StickerCoord,
        n: Int
    ): Int {
        if (fOrd0 == fOrd1) return -1
        val aFace: Int
        val aCoord: StickerCoord
        val bFace: Int
        val bCoord: StickerCoord
        if (fOrd0 < fOrd1) {
            aFace = fOrd0; aCoord = coord0; bFace = fOrd1; bCoord = coord1
        } else {
            aFace = fOrd1; aCoord = coord1; bFace = fOrd0; bCoord = coord0
        }
        val nA = faceNormal(aFace)
        val nB = faceNormal(bFace)
        val cx = nA.second * nB.third - nA.third * nB.second
        val cy = nA.third * nB.first - nA.first * nB.third
        val cz = nA.first * nB.second - nA.second * nB.first
        val p = stickerPosScaled(aCoord, n)
        val dot = cx * p.first + cy * p.second + cz * p.third
        val signBit = when {
            dot > 0 -> 1
            dot < 0 -> 2
            else -> return -1
        }
        return (aFace shl 8) or (bFace shl 4) or signBit
    }

    // ---- Precomputed verified pure 3-cycle commutators & wing tables for size n in {6, 7} ----

    private sealed interface MidToken {
        data class Move(val mv: CubeMove) : MidToken
        data object MPrime : MidToken
        data object M : MidToken
        data object M2 : MidToken
    }

    private fun expandMiddleSliceSeq7(tokens: List<MidToken>, invertFrameDir: Boolean): List<CubeMove> {
        var frame = intArrayOf(0, 1, 2, 3, 4, 5)
        val out = ArrayList<CubeMove>(12)
        val stepMPrime = if (!invertFrameDir) ROT_X_INV else ROT_X
        val stepM = if (!invertFrameDir) ROT_X else ROT_X_INV
        for (tok in tokens) {
            when (tok) {
                is MidToken.Move -> {
                    val phys = FACES[frame[tok.mv.face.ordinal]]
                    out.add(CubeMove.of(phys, tok.mv.layer, tok.mv.quarterTurns))
                }
                MidToken.MPrime -> {
                    out.add(CubeMove.of(FACES[frame[CubeFace.R.ordinal]], MoveLayer.WIDE_3, -1))
                    out.add(CubeMove.of(FACES[frame[CubeFace.L.ordinal]], MoveLayer.WIDE_3, 1))
                    frame = compose(frame, stepMPrime)
                }
                MidToken.M -> {
                    out.add(CubeMove.of(FACES[frame[CubeFace.R.ordinal]], MoveLayer.WIDE_3, 1))
                    out.add(CubeMove.of(FACES[frame[CubeFace.L.ordinal]], MoveLayer.WIDE_3, -1))
                    frame = compose(frame, stepM)
                }
                MidToken.M2 -> {
                    out.add(CubeMove.of(FACES[frame[CubeFace.R.ordinal]], MoveLayer.WIDE_3, 2))
                    out.add(CubeMove.of(FACES[frame[CubeFace.L.ordinal]], MoveLayer.WIDE_3, 2))
                    frame = compose(frame, ROT_X2)
                }
            }
        }
        return out
    }

    private data class CenterComm(val seq: List<CubeMove>, val donorR: Int, val donorC: Int)

    private class SizeTables(val n: Int) {
        val edges = buildEdges(n)
        val niklasAdj = Array(n) { arrayOfNulls<CenterComm>(n) } // donor on F -> target U(r, c)
        val niklasOpp = Array(n) { arrayOfNulls<CenterComm>(n) } // donor on D -> target U(r, c)

        // Verified pure 3-cycles for EVERY interior slot (r, c) (including 7×7 T-centers!), sorted by QTM ascending
        val commsByTargetAndDonor = Array(6) { Array(6) { Array(n) { arrayOfNulls<List<List<CubeMove>>>(n) } } }

        // Exact chiral 24-wing index maps for depth = 1 (index 0) and depth = 2 (index 1)
        val solvedWingIndex = Array(2) { HashMap<Int, Int>(32) }

        init {
            buildWingOrbitMaps()
            buildNiklasTables()
            buildMappedCommutators()
        }

        private fun buildWingOrbitMaps() {
            for (dIdx in 0..1) {
                val depth = dIdx + 1
                val lo = depth - 1
                val hi = n - 2 - depth
                val map = solvedWingIndex[dIdx]
                var slotCounter = 0
                for (e in edges) {
                    for (idx in intArrayOf(lo, hi)) {
                        val c0 = e.coords0[idx]
                        val c1 = e.coords1[idx]
                        val code = chiralWingCode(c0.face.ordinal, c0, c1.face.ordinal, c1, n)
                        check(code >= 0) { "Invalid chiral wing code on ${n}x${n} depth=$depth edge=${e.name}" }
                        map[code] = slotCounter++
                    }
                }
                check(map.size == 24) { "Expected 24 unique chiral wings for ${n}x${n} depth=$depth, got ${map.size}" }
            }
        }

        private fun buildMappedCommutators() {
            val total = 6 * n * n
            val fs = n * n
            val id = IntArray(total) { it }
            val buf = IntArray(total)
            val m = n - 1
            val mid = if (n % 2 == 1) n / 2 else -1
            val seenShapes = Array(6) { Array(6) { Array(n) { Array(n) { HashSet<Int>() } } } }
            val accum = Array(6) { Array(6) { Array(n) { Array<ArrayList<List<CubeMove>>?>(n) { null } } } }

            fun register(seq: List<CubeMove>) {
                System.arraycopy(id, 0, buf, 0, total)
                applyMovesInt(buf, n, seq)
                val changed = IntArray(4)
                var cnt = 0
                for (i in 0 until total) {
                    if (buf[i] != i) {
                        if (cnt >= 3) return
                        changed[cnt++] = i
                    }
                }
                if (cnt != 3) return
                for (k in 0 until 3) {
                    val dst = changed[k]
                    val src = buf[dst]
                    val tfOrd = dst / fs
                    val dfOrd = src / fs
                    if (tfOrd == dfOrd) continue
                    val local = dst - tfOrd * fs
                    val r = local / n
                    val c = local % n
                    if (r !in 1 until m || c !in 1 until m) continue
                    if (n % 2 == 1 && r == mid && c == mid) continue
                    val allInPair = (0 until 3).all { j ->
                        val fOrd = changed[j] / fs
                        fOrd == tfOrd || fOrd == dfOrd
                    }
                    if (!allInPair) continue
                    val tfCount = (0 until 3).count { j -> changed[j] / fs == tfOrd }
                    val donorLocal = src - dfOrd * fs
                    var other = -1
                    for (j in 0 until 3) {
                        if (changed[j] != dst && changed[j] != src) {
                            other = changed[j]
                            break
                        }
                    }
                    if (other < 0) continue
                    val otherLocal = other % fs
                    val shapeKey = (tfCount shl 20) or (donorLocal shl 10) or otherLocal
                    if (!seenShapes[tfOrd][dfOrd][r][c].add(shapeKey)) continue
                    var list = accum[tfOrd][dfOrd][r][c]
                    if (list == null) {
                        list = ArrayList(8)
                        accum[tfOrd][dfOrd][r][c] = list
                    }
                    list.add(seq)
                }
            }

            val bases = HashSet<List<CubeMove>>()
            for (r in 1 until m) {
                for (c in 1 until m) {
                    if (n % 2 == 1 && r == mid && c == mid) continue
                    niklasAdj[r][c]?.let {
                        bases.add(it.seq)
                        bases.add(it.seq.asReversed().map { mv -> mv.inverse() })
                    }
                    niklasOpp[r][c]?.let {
                        bases.add(it.seq)
                        bases.add(it.seq.asReversed().map { mv -> mv.inverse() })
                    }
                }
            }
            for (base in bases) {
                for (fm in ALL_FACE_MAPS) {
                    register(fm.conjugate(base))
                }
            }
            for (tfOrd in 0 until 6) {
                for (dfOrd in 0 until 6) {
                    for (r in 1 until m) {
                        for (c in 1 until m) {
                            accum[tfOrd][dfOrd][r][c]?.let { list ->
                                list.sortBy { qtmCost(it) }
                                commsByTargetAndDonor[tfOrd][dfOrd][r][c] = list
                            }
                        }
                    }
                }
            }
        }

        private fun colUpSlice(c: Int): CubeMove? {
            val m = n - 1
            return when (c) {
                1 -> CubeMove.L_INNER_PRIME
                2 -> if (n >= 6) CubeMove.L_INNER3_PRIME else null
                m - 2 -> if (n >= 6) CubeMove.R_INNER3 else null
                m - 1 -> CubeMove.R_INNER
                else -> null
            }
        }

        private fun testPure3Cycle(seq: List<CubeMove>, targetFace: CubeFace, tr: Int, tc: Int, donorFace: CubeFace): Pair<Int, Int>? {
            val total = 6 * n * n
            val id = IntArray(total) { it }
            applyMovesInt(id, n, seq)
            val tIdx = targetFace.offset(n) + tr * n + tc
            val src = id[tIdx]
            val dOff = donorFace.offset(n)
            if (src !in dOff until (dOff + n * n)) return null
            var changed = 0
            for (i in 0 until total) {
                if (id[i] != i) {
                    changed++
                    if (changed > 3) return null
                }
            }
            if (changed != 3) return null
            val local = src - dOff
            return (local / n) to (local % n)
        }

        private fun buildNiklasTables() {
            val m = n - 1
            val mid = if (n % 2 == 1) n / 2 else -1
            val uTurns = listOf(CubeMove.U, CubeMove.U_PRIME, CubeMove.U2)

            fun rotatePos(r: Int, c: Int, u: CubeMove): Pair<Int, Int> = when (u) {
                CubeMove.U -> c to (m - r)
                CubeMove.U_PRIME -> (m - c) to r
                CubeMove.U2 -> (m - r) to (m - c)
                else -> r to c
            }

            // 1. Non-T interior slots (6×6 all centers; 7×7 X & oblique centers)
            for (r in 1 until m) {
                for (c in 1 until m) {
                    if (n % 2 == 1 && (r == mid || c == mid)) continue
                    val directSlices = listOfNotNull(colUpSlice(c))
                    var found: CenterComm? = null
                    outer@ for (s1 in directSlices) {
                        for (u in uTurns) {
                            val (_, c2) = rotatePos(r, c, u)
                            val s2Base = colUpSlice(c2) ?: continue
                            for (s2 in listOf(s2Base, s2Base.inverse())) {
                                val seq1 = listOf(s1, u, s2, u.inverse(), s1.inverse(), u, s2.inverse(), u.inverse())
                                val h1 = testPure3Cycle(seq1, CubeFace.U, r, c, CubeFace.F)
                                if (h1 != null) { found = CenterComm(seq1, h1.first, h1.second); break@outer }
                                val seq2 = listOf(u, s2, u.inverse(), s1, u, s2.inverse(), u.inverse(), s1.inverse())
                                val h2 = testPure3Cycle(seq2, CubeFace.U, r, c, CubeFace.F)
                                if (h2 != null) { found = CenterComm(seq2, h2.first, h2.second); break@outer }
                            }
                        }
                    }
                    niklasAdj[r][c] = found

                    var foundOpp: CenterComm? = null
                    outerD@ for (pre in listOf(null, CubeMove.U, CubeMove.U_PRIME, CubeMove.U2)) {
                        val (pr, pc) = if (pre != null) rotatePos(r, c, pre) else (r to c)
                        val s1Base = colUpSlice(pc) ?: continue
                        val s1d = CubeMove.of(s1Base.face, s1Base.layer, 2)
                        for (u in uTurns) {
                            val (_, c2) = rotatePos(pr, pc, u)
                            val s2Base = colUpSlice(c2) ?: continue
                            val s2d = CubeMove.of(s2Base.face, s2Base.layer, 2)
                            if (s1d.face == s2d.face && s1d.layer == s2d.layer) continue
                            val core = listOf(s1d, u, s2d, u.inverse(), s1d, u, s2d, u.inverse())
                            val seq = if (pre != null) listOf(pre) + core + listOf(pre.inverse()) else core
                            val h = testPure3Cycle(seq, CubeFace.U, r, c, CubeFace.D)
                            if (h != null) { foundOpp = CenterComm(seq, h.first, h.second); break@outerD }
                        }
                    }
                    niklasOpp[r][c] = foundOpp
                }
            }

            // 2. 7×7 pure T-center 3-cycles (changed == 3 out of 294 stickers!) via frame-tracked M'/M/M2
            if (n == 7) {
                val preList = listOf(null, CubeMove.U, CubeMove.U_PRIME, CubeMove.U2)
                for (r in 1 until m) {
                    for (c in 1 until m) {
                        if ((r == mid) == (c == mid)) continue
                        // Adjacent F -> U pure T-center 3-cycle
                        var foundAdj: CenterComm? = null
                        adjT@ for (pre in preList) {
                            val (_, pc) = if (pre != null) rotatePos(r, c, pre) else (r to c)
                            val s1Base = colUpSlice(pc) ?: continue
                            for (s1 in listOf(s1Base, s1Base.inverse())) {
                                for (u in listOf(CubeMove.U, CubeMove.U_PRIME)) {
                                    for ((mFwd, mInv) in listOf(MidToken.MPrime to MidToken.M, MidToken.M to MidToken.MPrime)) {
                                        val tok1 = buildList {
                                            if (pre != null) add(MidToken.Move(pre))
                                            add(MidToken.Move(s1))
                                            add(MidToken.Move(u))
                                            add(mFwd)
                                            add(MidToken.Move(u.inverse()))
                                            add(MidToken.Move(s1.inverse()))
                                            add(MidToken.Move(u))
                                            add(mInv)
                                            add(MidToken.Move(u.inverse()))
                                            if (pre != null) add(MidToken.Move(pre.inverse()))
                                        }
                                        val tok2 = buildList {
                                            if (pre != null) add(MidToken.Move(pre))
                                            add(MidToken.Move(u))
                                            add(mFwd)
                                            add(MidToken.Move(u.inverse()))
                                            add(MidToken.Move(s1))
                                            add(MidToken.Move(u))
                                            add(mInv)
                                            add(MidToken.Move(u.inverse()))
                                            add(MidToken.Move(s1.inverse()))
                                            if (pre != null) add(MidToken.Move(pre.inverse()))
                                        }
                                        for (invDir in booleanArrayOf(false, true)) {
                                            for (toks in listOf(tok1, tok2)) {
                                                val seq = simplifyParallelMoves(expandMiddleSliceSeq7(toks, invDir))
                                                val h = testPure3Cycle(seq, CubeFace.U, r, c, CubeFace.F)
                                                if (h != null) {
                                                    foundAdj = CenterComm(seq, h.first, h.second)
                                                    break@adjT
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        checkNotNull(foundAdj) { "Missing 7x7 pure adjacent T-center 3-cycle at ($r, $c)" }
                        niklasAdj[r][c] = foundAdj

                        // Opposite D -> U pure T-center 3-cycle
                        var foundOpp: CenterComm? = null
                        oppT@ for (pre in preList) {
                            val (_, pc) = if (pre != null) rotatePos(r, c, pre) else (r to c)
                            val s1Base = colUpSlice(pc) ?: continue
                            val s1d = CubeMove.of(s1Base.face, s1Base.layer, 2)
                            for (u in listOf(CubeMove.U, CubeMove.U_PRIME)) {
                                val tok1 = buildList {
                                    if (pre != null) add(MidToken.Move(pre))
                                    add(MidToken.Move(s1d))
                                    add(MidToken.Move(u))
                                    add(MidToken.M2)
                                    add(MidToken.Move(u.inverse()))
                                    add(MidToken.Move(s1d))
                                    add(MidToken.Move(u))
                                    add(MidToken.M2)
                                    add(MidToken.Move(u.inverse()))
                                    if (pre != null) add(MidToken.Move(pre.inverse()))
                                }
                                val tok2 = buildList {
                                    if (pre != null) add(MidToken.Move(pre))
                                    add(MidToken.Move(u))
                                    add(MidToken.M2)
                                    add(MidToken.Move(u.inverse()))
                                    add(MidToken.Move(s1d))
                                    add(MidToken.Move(u))
                                    add(MidToken.M2)
                                    add(MidToken.Move(u.inverse()))
                                    add(MidToken.Move(s1d))
                                    if (pre != null) add(MidToken.Move(pre.inverse()))
                                }
                                for (invDir in booleanArrayOf(false, true)) {
                                    for (toks in listOf(tok1, tok2)) {
                                        val seq = simplifyParallelMoves(expandMiddleSliceSeq7(toks, invDir))
                                        val h = testPure3Cycle(seq, CubeFace.U, r, c, CubeFace.D)
                                        if (h != null) {
                                            foundOpp = CenterComm(seq, h.first, h.second)
                                            break@oppT
                                        }
                                    }
                                }
                            }
                        }
                        checkNotNull(foundOpp) { "Missing 7x7 pure opposite T-center 3-cycle at ($r, $c)" }
                        niklasOpp[r][c] = foundOpp
                    }
                }
            }
        }
    }

    private val TABLES_6 by lazy { SizeTables(6) }
    private val TABLES_7 by lazy { SizeTables(7) }

    private fun tablesFor(size: Int): SizeTables = if (size == 6) TABLES_6 else TABLES_7

    // ---- Lightweight IntArray simulator ----

    private fun stateToColorOrds(state: CubeState): IntArray =
        IntArray(state.facelets.size) { state.facelets[it].ordinal }

    private fun applyMoveInt(a: IntArray, size: Int, move: CubeMove) {
        val reps = when (move.quarterTurns) { 1 -> 1; 2 -> 2; else -> 3 }
        repeat(reps) {
            when (move.layer) {
                MoveLayer.OUTER -> rotateSliceInt(a, size, move.face, 0)
                MoveLayer.WIDE -> { rotateSliceInt(a, size, move.face, 0); rotateSliceInt(a, size, move.face, 1) }
                MoveLayer.INNER -> rotateSliceInt(a, size, move.face, 1)
                MoveLayer.WIDE_3 -> {
                    rotateSliceInt(a, size, move.face, 0)
                    rotateSliceInt(a, size, move.face, 1)
                    rotateSliceInt(a, size, move.face, 2)
                }
                MoveLayer.INNER_3 -> rotateSliceInt(a, size, move.face, 2)
            }
        }
    }

    private fun applyMovesInt(a: IntArray, size: Int, moves: List<CubeMove>) {
        for (move in moves) applyMoveInt(a, size, move)
    }

    private fun rotateSliceInt(a: IntArray, size: Int, face: CubeFace, depth: Int) {
        val fs = size * size
        val max = size - 1
        val s = max - depth
        if (depth == 0) {
            val b = face.offset(size)
            val tmp = IntArray(fs) { a[b + it] }
            for (r in 0 until size) for (c in 0 until size) {
                a[b + r * size + c] = tmp[(max - c) * size + r]
            }
        }
        val uOff = CubeFace.U.offset(size)
        val rOff = CubeFace.R.offset(size)
        val fOff = CubeFace.F.offset(size)
        val dOff = CubeFace.D.offset(size)
        val lOff = CubeFace.L.offset(size)
        val bOff = CubeFace.B.offset(size)
        fun cyc(i1: Int, i2: Int, i3: Int, i4: Int) {
            val t = a[i4]; a[i4] = a[i3]; a[i3] = a[i2]; a[i2] = a[i1]; a[i1] = t
        }
        when (face) {
            CubeFace.U -> for (c in 0 until size) cyc(fOff + depth * size + c, lOff + depth * size + c, bOff + depth * size + c, rOff + depth * size + c)
            CubeFace.D -> for (c in 0 until size) cyc(fOff + s * size + c, rOff + s * size + c, bOff + s * size + c, lOff + s * size + c)
            CubeFace.R -> for (r in 0 until size) cyc(fOff + r * size + s, uOff + r * size + s, bOff + (max - r) * size + depth, dOff + r * size + s)
            CubeFace.L -> for (r in 0 until size) cyc(uOff + r * size + depth, fOff + r * size + depth, dOff + r * size + depth, bOff + (max - r) * size + s)
            CubeFace.F -> for (i in 0 until size) cyc(uOff + s * size + i, rOff + i * size + depth, dOff + depth * size + (max - i), lOff + (max - i) * size + s)
            CubeFace.B -> for (i in 0 until size) cyc(uOff + depth * size + (max - i), lOff + i * size + depth, dOff + s * size + i, rOff + (max - i) * size + s)
        }
    }

    // ---- Exact 24-Wing Orbit Permutation Parity (0 = even / no OLL parity, 1 = odd / +19 QTM OLL parity) ----

    private fun wingOrbitParity(
        colorOrds: IntArray,
        tables: SizeTables,
        colorToFaceOrd: IntArray,
        depth: Int
    ): Int {
        val n = tables.n
        val lo = depth - 1
        val hi = n - 2 - depth
        val map = tables.solvedWingIndex[depth - 1]
        val perm = IntArray(24)
        var k = 0
        for (e in tables.edges) {
            for (idx in intArrayOf(lo, hi)) {
                val f0 = colorToFaceOrd[colorOrds[e.flat0[idx]]]
                val f1 = colorToFaceOrd[colorOrds[e.flat1[idx]]]
                val code = chiralWingCode(f0, e.coords0[idx], f1, e.coords1[idx], n)
                val targetSlot = map[code] ?: return 0
                perm[k++] = targetSlot
            }
        }
        var inv = 0
        for (i in 0 until 24) {
            val pi = perm[i]
            for (j in i + 1 until 24) if (pi > perm[j]) inv++
        }
        return inv and 1
    }

    // ---- Public Solve Entry Point ----

    fun solve(state: CubeState): SolveResult {
        val t0 = System.nanoTime()
        val n = state.size
        if (n != 6 && n != 7) {
            return SolveResult.Error(-1, "BigCubeSolver only supports 6×6 and 7×7 (got ${n}×${n})")
        }
        val expectedPerColor = n * n
        val counts = state.colorCounts()
        val mismatched = CubeColor.entries.filter { (counts[it] ?: 0) != expectedPerColor }
        if (mismatched.isNotEmpty()) {
            val detail = mismatched.joinToString("、") { "${it.displayName}${counts[it] ?: 0}/$expectedPerColor" }
            return SolveResult.Error(1, "每种颜色必须恰好 $expectedPerColor 格，当前：$detail")
        }
        if (state.isSolved()) return SolveResult.AlreadySolved

        val targetColors = deduceTargetColors(state)
            ?: return SolveResult.Error(1, "中心块或角块配色关系异常，请核对录入")

        val tables = tablesFor(n)
        var cur = state
        val stages = ArrayList<SolutionStage>(3)

        // Stage 1: Multi-axis Face-by-face Centers (U -> D -> F -> R -> adjacent B/L) + Zero-OLL-Parity fix
        val centerRes = solveCentersBestOrientation(cur, targetColors, tables)
        if (centerRes.first == null) {
            return SolveResult.Error(7, "中心块还原失败: ${centerRes.second}")
        }
        val centerMoves = centerRes.first!!
        cur = cur.applyMoves(centerMoves)

        // Stage 2: True 4-Slice Freeslice Beam Search + Two-Pass Remainder (INNER_3 then INNER)
        val edgeResult = solveEdgesWithFreeslice(cur, targetColors, tables)
        if (edgeResult.first == null) {
            return SolveResult.Error(7, "棱块配对失败: ${edgeResult.third}")
        }
        val edgeMoves = edgeResult.first!!
        val edgeHadParity = edgeResult.second
        cur = cur.applyMoves(edgeMoves)

        // Stage 3: Virtual 3×3 Solve (+ 6×6 full-edge OLL/PLL parity)
        val v3Result = solveVirtual3x3(cur, tables)
            ?: return SolveResult.Error(7, "降阶后的虚拟三阶求解失败，请核对边角颜色")
        val (v3Moves, v3HadParity) = v3Result
        cur = cur.applyMoves(v3Moves)
        if (!cur.isSolved()) {
            return SolveResult.Error(7, "验证还原结果未通过，请重试")
        }

        // Parallel-axis simplification + cross-stage boundary cancellation
        val s1Q0 = simplifyParallelMoves(centerMoves).flatMap { it.expandToQuarterTurns() }
        val s2Q0 = simplifyParallelMoves(edgeMoves).flatMap { it.expandToQuarterTurns() }
        val s3Q0 = simplifyParallelMoves(v3Moves).flatMap { it.expandToQuarterTurns() }
        val (s1Q, s2Q, s3Q) = crossStageCancel(s1Q0, s2Q0, s3Q0)

        val rawExpanded = ArrayList<CubeMove>(s1Q.size + s2Q.size + s3Q.size)
        if (s1Q.isNotEmpty()) {
            stages.add(SolutionStage("中心", rawExpanded.size, rawExpanded.size + s1Q.size, StageKind.CENTERS))
            rawExpanded.addAll(s1Q)
        }
        if (s2Q.isNotEmpty()) {
            stages.add(SolutionStage("棱块", rawExpanded.size, rawExpanded.size + s2Q.size, StageKind.EDGES))
            rawExpanded.addAll(s2Q)
        }
        if (s3Q.isNotEmpty()) {
            stages.add(
                SolutionStage(
                    title = if (edgeHadParity || v3HadParity) "三阶+校验" else "三阶",
                    startStepIndex = rawExpanded.size,
                    endStepIndexExclusive = rawExpanded.size + s3Q.size,
                    kind = if (edgeHadParity || v3HadParity) StageKind.REDUCED_PARITY else StageKind.REDUCED
                )
            )
            rawExpanded.addAll(s3Q)
        }

        if (!state.applyMoves(rawExpanded).isSolved()) {
            return SolveResult.Error(7, "简化后步骤校验未通过，请重试")
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return if (rawExpanded.isEmpty()) SolveResult.AlreadySolved
        else SolveResult.Success(moves = rawExpanded, elapsedMs = elapsedMs, stages = stages)
    }

    private fun deduceTargetColors(state: CubeState): Map<CubeFace, CubeColor>? {
        val n = state.size
        if (n % 2 == 1) {
            val mid = n / 2
            val map = CubeFace.entries.associateWith { state.get(it, mid, mid) }
            return if (map.values.toSet().size == 6) map else null
        }
        val m = n - 1
        val triplets = CORNER_TRIPLETS.map { trip ->
            trip.map { (face, rc) ->
                state.get(face, if (rc.first == 0) 0 else m, if (rc.second == 0) 0 else m)
            }.toSet()
        }
        if (triplets.any { it.size != 3 }) return null
        fun oppositeColor(c: CubeColor): CubeColor? {
            val adj = HashSet<CubeColor>()
            for (t in triplets) if (c in t) adj.addAll(t)
            val opp = CubeColor.entries.filter { it !in adj }
            return opp.singleOrNull()
        }
        val dColor = state.get(CubeFace.D, m, 0)
        val bColor = state.get(CubeFace.B, m, m)
        val lColor = state.get(CubeFace.L, m, 0)
        val uColor = oppositeColor(dColor) ?: return null
        val fColor = oppositeColor(bColor) ?: return null
        val rColor = oppositeColor(lColor) ?: return null
        val map = mapOf(
            CubeFace.U to uColor,
            CubeFace.D to dColor,
            CubeFace.F to fColor,
            CubeFace.B to bColor,
            CubeFace.L to lColor,
            CubeFace.R to rColor
        )
        return if (map.values.toSet().size == 6) map else null
    }

    // ---- Stage 1: Fast IntArray Face-by-Face Centers (U -> D -> F -> R -> adjacent B/L) ----

    private fun faceCenterSolvedInt(a: IntArray, n: Int, face: CubeFace, targetOrd: Int): Boolean {
        val m = n - 1
        val off = face.offset(n)
        for (r in 1 until m) {
            val rowOff = off + r * n
            for (c in 1 until m) {
                if (a[rowOff + c] != targetOrd) return false
            }
        }
        return true
    }

    private fun countSolvedOnFaceInt(a: IntArray, n: Int, face: CubeFace, targetOrd: Int): Int {
        val m = n - 1
        val off = face.offset(n)
        var cnt = 0
        for (r in 1 until m) {
            val rowOff = off + r * n
            for (c in 1 until m) {
                if (a[rowOff + c] == targetOrd) cnt++
            }
        }
        return cnt
    }

    private fun solveCentersBestOrientation(
        initial: CubeState,
        targets: Map<CubeFace, CubeColor>,
        tables: SizeTables
    ): Pair<List<CubeMove>?, String> {
        val initArr = stateToColorOrds(initial)
        // Rank the 6 starting faces by how many center stickers are already solved on them + opposite face
        val rankedMaps = SIX_AXIS_MAPS.sortedByDescending { fm ->
            val fU = fm.apply(CubeFace.U)
            val fD = fm.apply(CubeFace.D)
            countSolvedOnFaceInt(initArr, tables.n, fU, targets.getValue(fU).ordinal) * 2 +
                countSolvedOnFaceInt(initArr, tables.n, fD, targets.getValue(fD).ordinal)
        }.take(3)

        var bestMoves: List<CubeMove>? = null
        var bestQtm = Int.MAX_VALUE
        var lastErr = ""
        for (fm in rankedMaps) {
            val res = solveCentersWithMap(initArr, targets, tables, fm)
            if (res.first != null) {
                val clean = simplifyParallelMoves(res.first!!)
                val cost = qtmCost(clean)
                if (cost < bestQtm) {
                    bestQtm = cost
                    bestMoves = clean
                    if (cost == 0) break
                }
            } else {
                lastErr = res.second
            }
        }
        return bestMoves to lastErr
    }

    private fun centerBarScoreInt(
        a: IntArray,
        n: Int,
        tf: CubeFace,
        targetOrd: Int,
        unlockedFaces: List<CubeFace>
    ): Int {
        val m = n - 1
        val off = tf.offset(n)
        var score = 0
        // Horizontal and vertical adjacent matching pairs + full-bar bonuses on target face
        for (r in 1 until m) {
            val rowOff = off + r * n
            var run = 0
            for (c in 1 until m) {
                if (a[rowOff + c] == targetOrd) {
                    run++
                    if (run >= 2) score += 2
                } else run = 0
            }
            if (run == n - 2) score += 3
        }
        for (c in 1 until m) {
            var run = 0
            for (r in 1 until m) {
                if (a[off + r * n + c] == targetOrd) {
                    run++
                    if (run >= 2) score += 2
                } else run = 0
            }
            if (run == n - 2) score += 3
        }
        // Adjacent matching pairs on unlocked donor faces (encourages bar-building before insertion!)
        for (uf in unlockedFaces) {
            if (uf == tf) continue
            val uOff = uf.offset(n)
            for (r in 1 until m) {
                val rowOff = uOff + r * n
                var run = 0
                for (c in 1 until m) {
                    if (a[rowOff + c] == targetOrd) {
                        run++
                        if (run >= 2) score += 1
                    } else run = 0
                }
            }
            for (c in 1 until m) {
                var run = 0
                for (r in 1 until m) {
                    if (a[uOff + r * n + c] == targetOrd) {
                        run++
                        if (run >= 2) score += 1
                    } else run = 0
                }
            }
        }
        return score
    }

    private fun centerRegionHash64(a: IntArray, n: Int): Long {
        val m = n - 1
        var h = -3750763034362895579L
        for (fOrd in 0 until 6) {
            val off = fOrd * n * n
            for (r in 1 until m) {
                val rowOff = off + r * n
                for (c in 1 until m) {
                    h = (h xor a[rowOff + c].toLong()) * 1099511628211L
                }
            }
        }
        return h
    }

    private fun solveFaceCentersBeamInt(
        start: IntArray,
        n: Int,
        tf: CubeFace,
        targetOrd: Int,
        allowedMoves: List<List<CubeMove>>,
        preservedFaces: List<CubeFace>,
        targetOrdByFace: IntArray,
        unlockedFaces: List<CubeFace>,
        beamWidth: Int,
        maxDepth: Int,
        requireEvenParity: Boolean = false,
        initP1: Int = 0,
        initP2: Int = 0
    ): Triple<IntArray, List<CubeMove>, Boolean> {
        val fullCount = (n - 2) * (n - 2)
        val initOn = countSolvedOnFaceInt(start, n, tf, targetOrd)
        if (initOn == fullCount && (!requireEvenParity || (initP1 == 0 && initP2 == 0))) {
            return Triple(start.copyOf(), emptyList(), true)
        }

        val total = start.size
        data class CNode(
            val arr: IntArray,
            val moves: List<CubeMove>,
            val qtm: Int,
            val onTarget: Int,
            val bars: Int,
            val p1: Int,
            val p2: Int
        ) {
            val score: Double get() = qtm.toDouble() - 2.0 * onTarget.toDouble() - 0.35 * bars.toDouble() +
                (if (requireEvenParity) 0.55 * (p1 + p2) else 0.0)
        }

        val moveCosts = IntArray(allowedMoves.size) { qtmCost(allowedMoves[it]) }
        val moveFlipP1 = IntArray(allowedMoves.size) { mi ->
            var f = 0
            for (m in allowedMoves[mi]) if (m.layer == MoveLayer.INNER && m.quarterTurns != 2) f = f xor 1
            f
        }
        val moveFlipP2 = IntArray(allowedMoves.size) { mi ->
            var f = 0
            for (m in allowedMoves[mi]) if (m.layer == MoveLayer.INNER_3 && m.quarterTurns != 2) f = f xor 1
            f
        }
        val initBars = centerBarScoreInt(start, n, tf, targetOrd, unlockedFaces)
        var beam = listOf(CNode(start.copyOf(), emptyList(), 0, initOn, initBars, initP1, initP2))
        var bestDone: CNode? = null
        var bestPartial = beam[0]
        var lastImproveDepth = 0
        val buf = IntArray(total)

        for (depth in 1..maxDepth) {
            val next = ArrayList<CNode>(beam.size * 12)
            for (node in beam) {
                val lastMv = node.moves.lastOrNull()
                for (mi in allowedMoves.indices) {
                    val mv = allowedMoves[mi]
                    if (mv.size == 1 && lastMv != null && mv[0].face == lastMv.face && mv[0].layer == lastMv.layer) {
                        continue
                    }
                    val nQtm = node.qtm + moveCosts[mi]
                    if (bestDone != null && nQtm >= bestDone.qtm) continue
                    System.arraycopy(node.arr, 0, buf, 0, total)
                    applyMovesInt(buf, n, mv)
                    var ok = true
                    for (pi in preservedFaces.indices) {
                        val pf = preservedFaces[pi]
                        if (!faceCenterSolvedInt(buf, n, pf, targetOrdByFace[pf.ordinal])) { ok = false; break }
                    }
                    if (!ok) continue
                    val nP1 = if (requireEvenParity) node.p1 xor moveFlipP1[mi] else 0
                    val nP2 = if (requireEvenParity) node.p2 xor moveFlipP2[mi] else 0
                    val onT = countSolvedOnFaceInt(buf, n, tf, targetOrd)
                    if (onT == fullCount) {
                        val cand = CNode(buf.copyOf(), node.moves + mv, nQtm, onT, 0, nP1, nP2)
                        if (!requireEvenParity || (nP1 == 0 && nP2 == 0)) {
                            if (bestDone == null || cand.qtm < bestDone.qtm) {
                                bestDone = cand
                                lastImproveDepth = depth
                            }
                        } else {
                            // Keep exploring so beam can flip wing parity and re-close face cleanly
                            next.add(cand)
                        }
                    } else {
                        val bars = centerBarScoreInt(buf, n, tf, targetOrd, unlockedFaces)
                        val cand = CNode(buf.copyOf(), node.moves + mv, nQtm, onT, bars, nP1, nP2)
                        next.add(cand)
                        if (cand.onTarget > bestPartial.onTarget ||
                            (cand.onTarget == bestPartial.onTarget && cand.qtm < bestPartial.qtm)
                        ) {
                            if (cand.onTarget > bestPartial.onTarget) lastImproveDepth = depth
                            bestPartial = cand
                        }
                    }
                }
            }
            if (bestDone != null && depth >= 3 && bestDone.qtm <= depth + 3) break
            if (depth >= 12 && depth - lastImproveDepth >= 5) break
            if (next.isEmpty()) break
            val dedup = HashMap<Long, CNode>(next.size * 2)
            for (c in next) {
                val baseH = centerRegionHash64(c.arr, n)
                val h = if (requireEvenParity) (baseH shl 2) or (c.p1.toLong() shl 1) or c.p2.toLong() else baseH
                val prev = dedup[h]
                if (prev == null || c.qtm < prev.qtm) dedup[h] = c
            }
            beam = dedup.values.sortedBy { it.score }.take(beamWidth)
        }

        if (bestDone != null) return Triple(bestDone.arr, bestDone.moves, true)
        return if (!requireEvenParity && bestPartial.onTarget > initOn) {
            Triple(bestPartial.arr, bestPartial.moves, false)
        } else {
            Triple(start.copyOf(), emptyList(), false)
        }
    }

    private fun buildSolvedCenterTestArr(n: Int): IntArray {
        val fs = n * n
        return IntArray(6 * fs) { i -> i / fs }
    }

    private fun preservesLogicalFaces(
        n: Int,
        testArr: IntArray,
        buf: IntArray,
        seq: List<CubeMove>,
        facesToPreserve: List<CubeFace>
    ): Boolean {
        if (facesToPreserve.isEmpty()) return true
        System.arraycopy(testArr, 0, buf, 0, testArr.size)
        applyMovesInt(buf, n, seq)
        for (f in facesToPreserve) {
            if (!faceCenterSolvedInt(buf, n, f, f.ordinal)) return false
        }
        return true
    }

    private fun buildStageBeamMoves(n: Int, stageIdx: Int): List<List<CubeMove>> {
        val testArr = buildSolvedCenterTestArr(n)
        val buf = IntArray(testArr.size)
        val out = LinkedHashMap<String, List<CubeMove>>(64)
        fun tryAdd(seq: List<CubeMove>, preserve: List<CubeFace>) {
            val clean = simplifyParallelMoves(seq)
            if (clean.isEmpty()) return
            if (!preservesLogicalFaces(n, testArr, buf, clean, preserve)) return
            val key = clean.joinToString(" ") { it.notation }
            out.putIfAbsent(key, clean)
        }

        when (stageIdx) {
            0 -> {
                // Stage 0 (U): 18 outer + 24 orthogonal inner slices + 12 paired 2-slice + opposite parallel pairs
                for (mv in CubeMove.OUTER_MOVES) tryAdd(listOf(mv), emptyList())
                for (f in listOf(CubeFace.R, CubeFace.L, CubeFace.F, CubeFace.B)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, layer, qt)), emptyList())
                    }
                    for (qt in intArrayOf(1, -1, 2)) {
                        tryAdd(listOf(CubeMove.of(f, MoveLayer.INNER, qt), CubeMove.of(f, MoveLayer.INNER_3, qt)), emptyList())
                    }
                }
                for ((fA, fB) in listOf(CubeFace.R to CubeFace.L, CubeFace.F to CubeFace.B)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1)) {
                            tryAdd(listOf(CubeMove.of(fA, layer, qt), CubeMove.of(fB, layer, -qt)), emptyList())
                        }
                    }
                }
            }
            1 -> {
                // Stage 1 (D, preserve U): outer {R,F,D,L,B} + inner {U,D} + (sl, d, sl') + paired + opposite parallel pairs
                val pres = listOf(CubeFace.U)
                for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.D, CubeFace.L, CubeFace.B)) {
                    for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, MoveLayer.OUTER, qt)), pres)
                }
                for (f in listOf(CubeFace.U, CubeFace.D)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, layer, qt)), pres)
                    }
                }
                val dTurns = listOf(CubeMove.D, CubeMove.D_PRIME, CubeMove.D2)
                for (sf in listOf(CubeFace.R, CubeFace.L, CubeFace.F, CubeFace.B)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1)) {
                            val sl = CubeMove.of(sf, layer, qt)
                            val slInv = sl.inverse()
                            for (dt in dTurns) tryAdd(listOf(sl, dt, slInv), pres)
                        }
                    }
                    for (qt in intArrayOf(1, -1)) {
                        val a = CubeMove.of(sf, MoveLayer.INNER, qt)
                        val b = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                        for (dt in dTurns) tryAdd(listOf(a, b, dt, b.inverse(), a.inverse()), pres)
                    }
                }
                for ((fA, fB) in listOf(CubeFace.R to CubeFace.L, CubeFace.F to CubeFace.B)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1)) {
                            val a = CubeMove.of(fA, layer, qt)
                            val b = CubeMove.of(fB, layer, -qt)
                            for (dt in dTurns) tryAdd(listOf(a, b, dt, b.inverse(), a.inverse()), pres)
                        }
                    }
                }
            }
            2 -> {
                // Stage 2 (F, preserve U, D, parity-tracked in beam!): outer {R,F,L,B} + ALL {U,D} inner slices
                // + paired 2-slice shifts + (sl, f, sl') + paired
                val pres = listOf(CubeFace.U, CubeFace.D)
                for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.L, CubeFace.B)) {
                    for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, MoveLayer.OUTER, qt)), pres)
                }
                for (f in listOf(CubeFace.U, CubeFace.D)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, layer, qt)), pres)
                    }
                    for (qt in intArrayOf(1, -1)) {
                        tryAdd(listOf(CubeMove.of(f, MoveLayer.INNER, qt), CubeMove.of(f, MoveLayer.INNER_3, qt)), pres)
                    }
                }
                for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                    for (qt in intArrayOf(1, -1)) {
                        tryAdd(listOf(CubeMove.of(CubeFace.U, layer, qt), CubeMove.of(CubeFace.D, layer, -qt)), pres)
                    }
                }
                val fTurns = listOf(CubeMove.F, CubeMove.F_PRIME, CubeMove.F2)
                for (sf in listOf(CubeFace.U, CubeFace.D)) {
                    for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                        for (qt in intArrayOf(1, -1, 2)) {
                            val sl = CubeMove.of(sf, layer, qt)
                            val slInv = sl.inverse()
                            for (ft in fTurns) tryAdd(listOf(sl, ft, slInv), pres)
                        }
                    }
                    for (qt in intArrayOf(1, -1, 2)) {
                        val a = CubeMove.of(sf, MoveLayer.INNER, qt)
                        val b = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                        for (ft in fTurns) tryAdd(listOf(a, b, ft, b.inverse(), a.inverse()), pres)
                    }
                }
            }
            3 -> {
                // Stage 3 (R, preserve U, D, F & wing parity): outer {R,B,L} + {U,D} (sl, r/b/l, sl') + paired + opposite parallel pairs
                val pres = listOf(CubeFace.U, CubeFace.D, CubeFace.F)
                for (f in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                    for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, MoveLayer.OUTER, qt)), pres)
                }
                for (sf in listOf(CubeFace.U, CubeFace.D)) {
                    for (tf in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                        for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                            for (qt in intArrayOf(1, -1, 2)) {
                                val sl = CubeMove.of(sf, layer, qt)
                                val slInv = sl.inverse()
                                for (tqt in intArrayOf(1, -1, 2)) {
                                    tryAdd(listOf(sl, CubeMove.of(tf, MoveLayer.OUTER, tqt), slInv), pres)
                                }
                            }
                        }
                        for (qt in intArrayOf(1, -1)) {
                            val a = CubeMove.of(sf, MoveLayer.INNER, qt)
                            val b = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                            for (tqt in intArrayOf(1, -1, 2)) {
                                tryAdd(listOf(a, b, CubeMove.of(tf, MoveLayer.OUTER, tqt), b.inverse(), a.inverse()), pres)
                            }
                        }
                    }
                }
                for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                    for (qt in intArrayOf(1, -1)) {
                        val a = CubeMove.of(CubeFace.U, layer, qt)
                        val b = CubeMove.of(CubeFace.D, layer, -qt)
                        for (tf in listOf(CubeFace.R, CubeFace.B, CubeFace.L)) {
                            for (tqt in intArrayOf(1, -1, 2)) {
                                tryAdd(listOf(a, b, CubeMove.of(tf, MoveLayer.OUTER, tqt), b.inverse(), a.inverse()), pres)
                            }
                        }
                    }
                }
            }
            4 -> {
                // Stage 4 (B / adjacent L2C, preserve U, D, F, R & wing parity):
                // Clean symmetric 1-to-9 QTM bar triggers: {B,L} outer + all 15 subsets S around {L,L',L2} and {B,B',B2}!
                val pres = listOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.R)
                for (f in listOf(CubeFace.B, CubeFace.L)) {
                    for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, MoveLayer.OUTER, qt)), pres)
                }
                val sliceSetL = arrayOf(CubeMove.U_INNER_PRIME, CubeMove.U_INNER3_PRIME, CubeMove.D_INNER3, CubeMove.D_INNER)
                val sliceSetB = arrayOf(CubeMove.U_INNER, CubeMove.U_INNER3, CubeMove.D_INNER3_PRIME, CubeMove.D_INNER_PRIME)
                for (mask in 1..15) {
                    val sL = ArrayList<CubeMove>(4)
                    val sLInv = ArrayList<CubeMove>(4)
                    val sB = ArrayList<CubeMove>(4)
                    val sBInv = ArrayList<CubeMove>(4)
                    for (bi in 0..3) {
                        if ((mask and (1 shl bi)) != 0) {
                            sL.add(sliceSetL[bi]); sLInv.add(sliceSetL[bi].inverse())
                            sB.add(sliceSetB[bi]); sBInv.add(sliceSetB[bi].inverse())
                        }
                    }
                    sLInv.reverse()
                    sBInv.reverse()
                    for (t in listOf(CubeMove.L, CubeMove.L_PRIME, CubeMove.L2)) {
                        tryAdd(sL + t + sLInv, pres)
                    }
                    for (t in listOf(CubeMove.B, CubeMove.B_PRIME, CubeMove.B2)) {
                        tryAdd(sB + t + sBInv, pres)
                    }
                }
            }
        }
        return out.values.sortedBy { qtmCost(it) }
    }

    private fun buildStage2EvenMoves(n: Int): List<List<CubeMove>> {
        val testArr = buildSolvedCenterTestArr(n)
        val buf = IntArray(testArr.size)
        val pres = listOf(CubeFace.U, CubeFace.D)
        val out = LinkedHashMap<String, List<CubeMove>>(64)
        fun tryAdd(seq: List<CubeMove>) {
            val clean = simplifyParallelMoves(seq)
            if (clean.isEmpty()) return
            if (!preservesLogicalFaces(n, testArr, buf, clean, pres)) return
            out.putIfAbsent(clean.joinToString(" ") { it.notation }, clean)
        }
        for (f in listOf(CubeFace.R, CubeFace.F, CubeFace.L, CubeFace.B)) {
            for (qt in intArrayOf(1, -1, 2)) tryAdd(listOf(CubeMove.of(f, MoveLayer.OUTER, qt)))
        }
        for (f in listOf(CubeFace.U, CubeFace.D)) {
            for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                tryAdd(listOf(CubeMove.of(f, layer, 2)))
            }
        }
        val fTurns = listOf(CubeMove.F, CubeMove.F_PRIME, CubeMove.F2)
        for (sf in listOf(CubeFace.U, CubeFace.D)) {
            for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                for (qt in intArrayOf(1, -1, 2)) {
                    val sl = CubeMove.of(sf, layer, qt)
                    for (ft in fTurns) tryAdd(listOf(sl, ft, sl.inverse()))
                }
            }
            for (qt in intArrayOf(1, -1, 2)) {
                val a = CubeMove.of(sf, MoveLayer.INNER, qt)
                val b = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                for (ft in fTurns) tryAdd(listOf(a, b, ft, b.inverse(), a.inverse()))
            }
        }
        return out.values.sortedBy { qtmCost(it) }
    }

    private val STAGE_MOVES_6: Array<List<List<CubeMove>>> by lazy { Array(5) { s -> buildStageBeamMoves(6, s) } }
    private val STAGE_MOVES_7: Array<List<List<CubeMove>>> by lazy { Array(5) { s -> buildStageBeamMoves(7, s) } }
    private val STAGE2_EVEN_MOVES_6: List<List<CubeMove>> by lazy { buildStage2EvenMoves(6) }
    private val STAGE2_EVEN_MOVES_7: List<List<CubeMove>> by lazy { buildStage2EvenMoves(7) }

    private fun stageBeamMovesFor(n: Int, stageIdx: Int): List<List<CubeMove>> =
        if (n == 6) STAGE_MOVES_6[stageIdx] else STAGE_MOVES_7[stageIdx]

    private fun stage2EvenMovesFor(n: Int): List<List<CubeMove>> =
        if (n == 6) STAGE2_EVEN_MOVES_6 else STAGE2_EVEN_MOVES_7

    private fun solveCentersWithMap(
        initArr: IntArray,
        targets: Map<CubeFace, CubeColor>,
        tables: SizeTables,
        fm: FaceMap
    ): Pair<List<CubeMove>?, String> {
        val n = tables.n
        val m = n - 1
        val mid = if (n % 2 == 1) n / 2 else -1
        val total = 6 * n * n
        val cur = initArr.copyOf()
        val buf = IntArray(total)
        val buf1 = IntArray(total)
        val buf2 = IntArray(total)
        val out = ArrayList<CubeMove>(220)

        val targetOrdByFace = IntArray(6) { fOrd -> targets.getValue(FACES[fOrd]).ordinal }
        val colorToFaceOrd = IntArray(6)
        for (f in FACES) colorToFaceOrd[targets.getValue(f).ordinal] = f.ordinal

        // Solve in adjacent-L2C order: logical U -> D -> F -> R -> B (logical L auto-solved!)
        val logicalOrder = arrayOf(CubeFace.U, CubeFace.D, CubeFace.F, CubeFace.R, CubeFace.B)
        val faceOrder = Array(5) { fm.apply(logicalOrder[it]) }
        val lastFace = fm.apply(CubeFace.L)

        val solvedMaskFaces = ArrayList<CubeFace>(5)
        fun preservedOk(arr: IntArray): Boolean {
            for (i in 0 until solvedMaskFaces.size) {
                val f = solvedMaskFaces[i]
                if (!faceCenterSolvedInt(arr, n, f, targetOrdByFace[f.ordinal])) return false
            }
            return true
        }

        val outerTurnsWithIdByFace = Array(6) { fOrd ->
            val f = FACES[fOrd]
            arrayOf(
                null,
                CubeMove.of(f, MoveLayer.OUTER, 1),
                CubeMove.of(f, MoveLayer.OUTER, -1),
                CubeMove.of(f, MoveLayer.OUTER, 2)
            )
        }
        val outerTurnsNonIdByFace = Array(6) { fOrd ->
            val f = FACES[fOrd]
            arrayOf(
                CubeMove.of(f, MoveLayer.OUTER, 1),
                CubeMove.of(f, MoveLayer.OUTER, -1),
                CubeMove.of(f, MoveLayer.OUTER, 2)
            )
        }

        val allSlices = buildList(36) {
            for (f in FACES) {
                for (layer in arrayOf(MoveLayer.INNER, MoveLayer.INNER_3)) {
                    for (qt in intArrayOf(1, -1, 2)) add(CubeMove.of(f, layer, qt))
                }
            }
        }

        for (stageIdx in faceOrder.indices) {
            val tf = faceOrder[stageIdx]
            val targetOrd = targetOrdByFace[tf.ordinal]
            val tfAxis = axisOf(tf)
            val relevantSlices = allSlices.filter { axisOf(it.face) != tfAxis }
            val unlockedDonors = FACES.filter { it != tf && it !in solvedMaskFaces }

            // Phase 0: Bar-building Beam Search (with parity-tracked free {U,D} slices on Stage 2, multi-bar L2C on Stage 4!)
            val conjBeamMoves = stageBeamMovesFor(n, stageIdx).map { fm.conjugate(it) }
            val (beamBW, beamDepth) = when (stageIdx) {
                0 -> 22 to (if (n == 6) 20 else 28)
                1 -> 22 to (if (n == 6) 22 else 30)
                2 -> 24 to (if (n == 6) 22 else 30)
                3 -> 22 to (if (n == 6) 22 else 30)
                else -> 26 to (if (n == 6) 20 else 26)
            }
            if (!faceCenterSolvedInt(cur, n, tf, targetOrd)) {
                if (stageIdx == 2) {
                    val curBeforeStage2 = cur.copyOf()
                    val initP1 = wingOrbitParity(cur, tables, colorToFaceOrd, depth = 1)
                    val initP2 = wingOrbitParity(cur, tables, colorToFaceOrd, depth = 2)
                    val (afterBeam, beamMoves, doneEven) = solveFaceCentersBeamInt(
                        start = cur,
                        n = n,
                        tf = tf,
                        targetOrd = targetOrd,
                        allowedMoves = conjBeamMoves,
                        preservedFaces = solvedMaskFaces,
                        targetOrdByFace = targetOrdByFace,
                        unlockedFaces = unlockedDonors,
                        beamWidth = beamBW,
                        maxDepth = beamDepth,
                        requireEvenParity = true,
                        initP1 = initP1,
                        initP2 = initP2
                    )
                    if (doneEven &&
                        wingOrbitParity(afterBeam, tables, colorToFaceOrd, depth = 1) == 0 &&
                        wingOrbitParity(afterBeam, tables, colorToFaceOrd, depth = 2) == 0
                    ) {
                        System.arraycopy(afterBeam, 0, cur, 0, total)
                        out.addAll(beamMoves)
                    } else {
                        // Fallback: revert, fix both wing parities in 0-1 QTM each, then run parity-even Stage 2 beam
                        System.arraycopy(curBeforeStage2, 0, cur, 0, total)
                        val p1 = fm.conjugate(CubeMove.U_INNER)
                        if (wingOrbitParity(cur, tables, colorToFaceOrd, depth = 1) != 0) {
                            System.arraycopy(cur, 0, buf, 0, total)
                            applyMoveInt(buf, n, p1)
                            if (preservedOk(buf) && wingOrbitParity(buf, tables, colorToFaceOrd, depth = 1) == 0) {
                                System.arraycopy(buf, 0, cur, 0, total)
                                out.add(p1)
                            }
                        }
                        val p2 = fm.conjugate(CubeMove.U_INNER3)
                        if (wingOrbitParity(cur, tables, colorToFaceOrd, depth = 2) != 0) {
                            System.arraycopy(cur, 0, buf, 0, total)
                            applyMoveInt(buf, n, p2)
                            if (preservedOk(buf) && wingOrbitParity(buf, tables, colorToFaceOrd, depth = 2) == 0) {
                                System.arraycopy(buf, 0, cur, 0, total)
                                out.add(p2)
                            }
                        }
                        val evenMoves = stage2EvenMovesFor(n).map { fm.conjugate(it) }
                        val (fbArr, fbMoves, _) = solveFaceCentersBeamInt(
                            start = cur,
                            n = n,
                            tf = tf,
                            targetOrd = targetOrd,
                            allowedMoves = evenMoves,
                            preservedFaces = solvedMaskFaces,
                            targetOrdByFace = targetOrdByFace,
                            unlockedFaces = unlockedDonors,
                            beamWidth = beamBW,
                            maxDepth = beamDepth
                        )
                        if (fbMoves.isNotEmpty()) {
                            System.arraycopy(fbArr, 0, cur, 0, total)
                            out.addAll(fbMoves)
                        }
                    }
                } else {
                    val (afterBeam, beamMoves, _) = solveFaceCentersBeamInt(
                        start = cur,
                        n = n,
                        tf = tf,
                        targetOrd = targetOrd,
                        allowedMoves = conjBeamMoves,
                        preservedFaces = solvedMaskFaces,
                        targetOrdByFace = targetOrdByFace,
                        unlockedFaces = unlockedDonors,
                        beamWidth = beamBW,
                        maxDepth = beamDepth
                    )
                    if (beamMoves.isNotEmpty()) {
                        System.arraycopy(afterBeam, 0, cur, 0, total)
                        out.addAll(beamMoves)
                    }
                }
            }

            // Phase 1A: Aligned multi-bar insertion (1 to 5 moves, highest gain / QTM)
            var improved = true
            var guard = 0
            while (improved && guard++ < 40 && !faceCenterSolvedInt(cur, n, tf, targetOrd)) {
                improved = false
                val baseSolved = countSolvedOnFaceInt(cur, n, tf, targetOrd)
                var bestRatio = 0.0
                var bestGain = 0
                var bestSeq: List<CubeMove>? = null

                fun consider(arrAfter: IntArray, gain: Int, seq: List<CubeMove>) {
                    if (gain <= 0) return
                    if (!preservedOk(arrAfter)) return
                    val cost = qtmCost(seq)
                    val ratio = gain.toDouble() / cost.toDouble() + gain * 0.015
                    if (ratio > bestRatio || (ratio == bestRatio && gain > bestGain)) {
                        bestRatio = ratio
                        bestGain = gain
                        bestSeq = seq
                    }
                }

                // On Stage 4 (L2C): also test multi-bar L2C triggers!
                if (stageIdx == 4) {
                    for (trig in conjBeamMoves) {
                        if (trig.size <= 1) continue
                        System.arraycopy(cur, 0, buf, 0, total)
                        applyMovesInt(buf, n, trig)
                        val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                        if (g >= 2) consider(buf, g, trig)
                    }
                }

                // Direct (dt?) + (t0?) + slice:
                // - On stageIdx == 0 (first face): any 90° or 180° slice is free (parity fixed right after stage 1!).
                // - On stageIdx >= 1: 180° slices (quarterTurns == 2) preserve 24-wing parity (0 flip) and slide bars!
                val directSlices = if (stageIdx == 0) relevantSlices else relevantSlices.filter { it.quarterTurns == 2 }
                if (directSlices.isNotEmpty() && solvedMaskFaces.size <= 2) {
                    for (t0 in outerTurnsWithIdByFace[tf.ordinal]) {
                        System.arraycopy(cur, 0, buf1, 0, total)
                        if (t0 != null) applyMoveInt(buf1, n, t0)
                        for (sl in directSlices) {
                            System.arraycopy(buf1, 0, buf, 0, total)
                            applyMoveInt(buf, n, sl)
                            val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                            if (g > 0) {
                                val seq = if (t0 == null) listOf(sl) else listOf(t0, sl)
                                consider(buf, g, seq)
                            }
                        }
                        for (df in unlockedDonors) {
                            for (dt in outerTurnsNonIdByFace[df.ordinal]) {
                                System.arraycopy(buf1, 0, buf2, 0, total)
                                applyMoveInt(buf2, n, dt)
                                for (sl in directSlices) {
                                    System.arraycopy(buf2, 0, buf, 0, total)
                                    applyMoveInt(buf, n, sl)
                                    val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                                    if (g >= 2) {
                                        val seq = if (t0 == null) listOf(dt, sl) else listOf(t0, dt, sl)
                                        consider(buf, g, seq)
                                    }
                                }
                            }
                        }
                    }
                }

                // Aligned 3-to-5-move bar insert: (t0?) + (dt?) + sl + t1 + sl'
                // Always uses (sl, sl') => 0 wing-parity change on every stage!
                val tfTurns = outerTurnsNonIdByFace[tf.ordinal]
                for (t0 in outerTurnsWithIdByFace[tf.ordinal]) {
                    System.arraycopy(cur, 0, buf1, 0, total)
                    if (t0 != null) applyMoveInt(buf1, n, t0)

                    // Without donor turn: (t0?) + sl + t1 + sl'
                    for (sl in relevantSlices) {
                        val slInv = sl.inverse()
                        for (t1 in tfTurns) {
                            System.arraycopy(buf1, 0, buf, 0, total)
                            applyMoveInt(buf, n, sl)
                            applyMoveInt(buf, n, t1)
                            applyMoveInt(buf, n, slInv)
                            val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                            if (g > 0) {
                                val seq = if (t0 == null) listOf(sl, t1, slInv) else listOf(t0, sl, t1, slInv)
                                consider(buf, g, seq)
                            }
                        }
                    }

                    // With unlocked donor pre-turn: (t0?) + dt + sl + t1 + sl' (no dt' undo needed!)
                    for (df in unlockedDonors) {
                        val dfAxis = axisOf(df)
                        for (dt in outerTurnsNonIdByFace[df.ordinal]) {
                            System.arraycopy(buf1, 0, buf2, 0, total)
                            applyMoveInt(buf2, n, dt)
                            for (sl in relevantSlices) {
                                if (axisOf(sl.face) == dfAxis) continue // slice doesn't cross df
                                val slInv = sl.inverse()
                                for (t1 in tfTurns) {
                                    System.arraycopy(buf2, 0, buf, 0, total)
                                    applyMoveInt(buf, n, sl)
                                    applyMoveInt(buf, n, t1)
                                    applyMoveInt(buf, n, slInv)
                                    val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                                    if (g >= 1) {
                                        val seq = if (t0 == null) listOf(dt, sl, t1, slInv) else listOf(t0, dt, sl, t1, slInv)
                                        consider(buf, g, seq)
                                    }
                                }
                            }
                        }
                    }
                }

                // Aligned 2-slice paired bar insert (INNER + INNER_3 together): (t0?) + (dt?) + slA + slB + t1 + slB' + slA'
                for (t0 in outerTurnsWithIdByFace[tf.ordinal]) {
                    System.arraycopy(cur, 0, buf1, 0, total)
                    if (t0 != null) applyMoveInt(buf1, n, t0)
                    for (sf in FACES) {
                        if (axisOf(sf) == tfAxis) continue
                        for (qt in intArrayOf(1, -1, 2)) {
                            val slA = CubeMove.of(sf, MoveLayer.INNER, qt)
                            val slB = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                            val slAInv = slA.inverse()
                            val slBInv = slB.inverse()
                            for (t1 in tfTurns) {
                                System.arraycopy(buf1, 0, buf, 0, total)
                                applyMoveInt(buf, n, slA); applyMoveInt(buf, n, slB)
                                applyMoveInt(buf, n, t1)
                                applyMoveInt(buf, n, slBInv); applyMoveInt(buf, n, slAInv)
                                val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                                if (g >= 3) {
                                    val seq = buildList(6) {
                                        if (t0 != null) add(t0)
                                        add(slA); add(slB); add(t1); add(slBInv); add(slAInv)
                                    }
                                    consider(buf, g, seq)
                                }
                            }
                        }
                    }
                }

                if (bestSeq != null && bestGain > 0) {
                    applyMovesInt(cur, n, bestSeq!!)
                    out.addAll(bestSeq!!)
                    improved = true
                }
            }

            // Phase 1B: Best-gain / lowest-QTM pure 3-cycle commutator cleanup
            // Because neither tf nor df is in solvedMaskFaces yet, tSetup and dSetup need NO undo!
            var iter = 0
            while (!faceCenterSolvedInt(cur, n, tf, targetOrd)) {
                if (iter++ > 250) {
                    return null to "tf=$tf iter>250 rem=${countSolvedOnFaceInt(cur, n, tf, targetOrd)}"
                }
                val baseSolved = countSolvedOnFaceInt(cur, n, tf, targetOrd)
                var bestCommSeq: List<CubeMove>? = null
                var bestCommScore = -1.0
                var lastMiss = ""

                for (t0 in outerTurnsWithIdByFace[tf.ordinal]) {
                    System.arraycopy(cur, 0, buf1, 0, total)
                    if (t0 != null) applyMoveInt(buf1, n, t0)
                    val tfOff = tf.offset(n)
                    for (r in 1 until m) {
                        for (c in 1 until m) {
                            if (n % 2 == 1 && r == mid && c == mid) continue
                            if (buf1[tfOff + r * n + c] == targetOrd) continue
                            for (df in unlockedDonors) {
                                val commList = tables.commsByTargetAndDonor[tf.ordinal][df.ordinal][r][c]
                                if (commList == null) {
                                    if (lastMiss.isEmpty()) lastMiss = "no-comm($tf,$df,$r,$c)"
                                    continue
                                }
                                for (dt in outerTurnsWithIdByFace[df.ordinal]) {
                                    System.arraycopy(buf1, 0, buf2, 0, total)
                                    if (dt != null) applyMoveInt(buf2, n, dt)
                                    for (mappedSeq in commList) {
                                        val prefixCost = (if (t0 == null) 0 else if (t0.quarterTurns == 2) 2 else 1) +
                                            (if (dt == null) 0 else if (dt.quarterTurns == 2) 2 else 1)
                                        val estCost = prefixCost + qtmCost(mappedSeq)
                                        // Quick prune if even +1 gain cannot beat bestCommScore and we already have a hit
                                        if (bestCommScore >= 2.0 / estCost.toDouble()) continue
                                        System.arraycopy(buf2, 0, buf, 0, total)
                                        applyMovesInt(buf, n, mappedSeq)
                                        val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                                        if (g > 0 && preservedOk(buf)) {
                                            val sc = g.toDouble() / estCost.toDouble()
                                            if (sc > bestCommScore) {
                                                bestCommScore = sc
                                                bestCommSeq = buildList(mappedSeq.size + 2) {
                                                    if (t0 != null) add(t0)
                                                    if (dt != null) add(dt)
                                                    addAll(mappedSeq)
                                                }
                                            }
                                            break // commList is sorted by QTM ascending
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (bestCommScore >= 0.25) break // Keep searching for multi-sticker commutators!
                }

                // Multi-row 2-slice commutator scan: (t0?) + (dt?) + [INNER+INNER_3, t1]
                if (bestCommScore < 0.25) {
                    val tfTurns = outerTurnsNonIdByFace[tf.ordinal]
                    for (t0 in outerTurnsWithIdByFace[tf.ordinal]) {
                        System.arraycopy(cur, 0, buf1, 0, total)
                        if (t0 != null) applyMoveInt(buf1, n, t0)
                        for (sf in FACES) {
                            if (axisOf(sf) == tfAxis) continue
                            for (qt in intArrayOf(1, -1)) {
                                val slA = CubeMove.of(sf, MoveLayer.INNER, qt)
                                val slB = CubeMove.of(sf, MoveLayer.INNER_3, qt)
                                val slAInv = slA.inverse()
                                val slBInv = slB.inverse()
                                for (t1 in tfTurns) {
                                    val t1Inv = t1.inverse()
                                    val costBase = 4 + (if (t1.quarterTurns == 2) 4 else 2) +
                                        (if (t0 == null) 0 else if (t0.quarterTurns == 2) 2 else 1)
                                    if (bestCommScore >= 4.0 / costBase.toDouble()) continue
                                    System.arraycopy(buf1, 0, buf, 0, total)
                                    applyMoveInt(buf, n, slA); applyMoveInt(buf, n, slB)
                                    applyMoveInt(buf, n, t1)
                                    applyMoveInt(buf, n, slAInv); applyMoveInt(buf, n, slBInv)
                                    applyMoveInt(buf, n, t1Inv)
                                    val g = countSolvedOnFaceInt(buf, n, tf, targetOrd) - baseSolved
                                    if (g >= 2 && preservedOk(buf)) {
                                        val sc = g.toDouble() / costBase.toDouble()
                                        if (sc > bestCommScore) {
                                            bestCommScore = sc
                                            bestCommSeq = buildList(7) {
                                                if (t0 != null) add(t0)
                                                add(slA); add(slB); add(t1); add(slAInv); add(slBInv); add(t1Inv)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (bestCommSeq != null) {
                    applyMovesInt(cur, n, bestCommSeq!!)
                    out.addAll(bestCommSeq!!)
                } else {
                    return null to (lastMiss.ifEmpty { "no-gain($tf)" })
                }
            }

            solvedMaskFaces.add(tf)
        }

        if (!faceCenterSolvedInt(cur, n, lastFace, targetOrdByFace[lastFace.ordinal])) {
            return null to "lastFace-unsolved($lastFace)"
        }
        return out to ""
    }

    // ---- Stage 2A: True 4-Slice Freeslice Beam Search (first 7-9 full composite edges) ----

    private fun isFullEdgePairedInt(a: IntArray, edge: EdgeDef, w: Int): Boolean {
        val c0 = a[edge.flat0[0]]
        val c1 = a[edge.flat1[0]]
        for (i in 1 until w) {
            if (a[edge.flat0[i]] != c0 || a[edge.flat1[i]] != c1) return false
        }
        return true
    }

    private fun countFullUdDoneInt(a: IntArray, edges: Array<EdgeDef>, w: Int): Int {
        var cnt = 0
        for (ei in 0 until 8) if (isFullEdgePairedInt(a, edges[ei], w)) cnt++
        return cnt
    }

    private fun countFullEDoneInt(a: IntArray, edges: Array<EdgeDef>, w: Int): Int {
        var cnt = 0
        for (ei in 8 until 12) if (isFullEdgePairedInt(a, edges[ei], w)) cnt++
        return cnt
    }

    private fun countFullTotalDoneInt(a: IntArray, edges: Array<EdgeDef>, w: Int): Int {
        var cnt = 0
        for (ei in 0 until 12) if (isFullEdgePairedInt(a, edges[ei], w)) cnt++
        return cnt
    }

    private fun freesliceWingScoreInt(a: IntArray, edges: Array<EdgeDef>, n: Int): Int {
        val w = n - 2
        var score = 0
        if (n % 2 == 1) {
            val midIdx = w / 2
            for (e in edges) {
                val m0 = a[e.flat0[midIdx]]
                val m1 = a[e.flat1[midIdx]]
                for (i in 0 until w) {
                    if (i != midIdx && a[e.flat0[i]] == m0 && a[e.flat1[i]] == m1) score++
                }
            }
        } else {
            // 6×6 (w = 4): sum matched excess (count - 1) across ALL distinct wing pairs (scores AA,BB as 2, not 1!)
            for (e in edges) {
                var matched = 0
                for (i in 0 until w) {
                    val c0 = a[e.flat0[i]]
                    val c1 = a[e.flat1[i]]
                    var dup = false
                    for (j in 0 until i) {
                        if (a[e.flat0[j]] == c0 && a[e.flat1[j]] == c1) { dup = true; break }
                    }
                    if (!dup) {
                        var cnt = 1
                        for (j in i + 1 until w) {
                            if (a[e.flat0[j]] == c0 && a[e.flat1[j]] == c1) cnt++
                        }
                        matched += cnt - 1
                    }
                }
                score += matched
            }
        }
        return score
    }

    private fun edgeHash64Int(a: IntArray, edges: Array<EdgeDef>, w: Int): Long {
        var h = -3750763034362895579L
        for (e in edges) {
            for (i in 0 until w) {
                val v = a[e.flat0[i]] * 7 + a[e.flat1[i]]
                h = (h xor v.toLong()) * 1099511628211L
            }
        }
        return h
    }

    private fun sliceAlignMove(face: CubeFace, layer: MoveLayer, off: Int): CubeMove? =
        when (((-off) % 4 + 4) % 4) {
            0 -> null
            1 -> CubeMove.of(face, layer, 1)
            2 -> CubeMove.of(face, layer, 2)
            else -> CubeMove.of(face, layer, -1)
        }

    private fun allCentersMatchTargetsInt(a: IntArray, n: Int, targets: Map<CubeFace, CubeColor>): Boolean =
        FACES.all { f -> faceCenterSolvedInt(a, n, f, targets.getValue(f).ordinal) }

    private fun solveFreeslicePrefix(
        start: CubeState,
        targets: Map<CubeFace, CubeColor>,
        tables: SizeTables
    ): List<CubeMove> {
        val n = tables.n
        val w = n - 2
        val total = 6 * n * n
        val edges = tables.edges
        val fr = edges[EDGE_FR]

        // 4 horizontal E-slice rows on FR: slotIdx 0=2U(row 0), 1=3U(row 1), 2=3D(row w-2), 3=2D(row w-1)
        val rowForSlot = intArrayOf(0, 1, w - 2, w - 1)
        val sliceMovesBySlot = arrayOf(
            arrayOf(CubeMove.U_INNER to 1, CubeMove.U_INNER_PRIME to 3, CubeMove.U_INNER2 to 2),
            arrayOf(CubeMove.U_INNER3 to 1, CubeMove.U_INNER3_PRIME to 3, CubeMove.U_INNER3_2 to 2),
            arrayOf(CubeMove.D_INNER3 to 1, CubeMove.D_INNER3_PRIME to 3, CubeMove.D_INNER3_2 to 2),
            arrayOf(CubeMove.D_INNER to 1, CubeMove.D_INNER_PRIME to 3, CubeMove.D_INNER2 to 2)
        )

        // Swaps using ONLY L and B so FR (slot 8) is 100% untouched while fetching wings from U/D!
        val lbUSwaps = listOf("L' U L", "L' U' L", "L' U2 L", "B U' B'", "B U B'", "B U2 B'")
            .map { CubeMove.parseSequence(it) }
        val lbDSwaps = listOf("L D' L'", "L D L'", "L D2 L'", "B' D B", "B' D' B", "B' D2 B")
            .map { CubeMove.parseSequence(it) }
        val uAlign = listOf(emptyList(), listOf(CubeMove.U), listOf(CubeMove.U_PRIME), listOf(CubeMove.U2))
        val dAlign = listOf(emptyList(), listOf(CubeMove.D), listOf(CubeMove.D_PRIME), listOf(CubeMove.D2))

        val lbSingleSetups: List<List<CubeMove>> = buildList(48) {
            for (al in uAlign) for (sw in lbUSwaps) add(al + sw)
            for (al in dAlign) for (sw in lbDSwaps) add(al + sw)
        }.sortedBy { qtmCost(it) }

        // Park macros that move completed FR into U/D (simultaneously loading an unpaired U/D edge into FR)
        val frParkMacros: List<List<CubeMove>> = buildList(40) {
            val uParks = listOf("R U' R'", "R U R'", "R U2 R'", "F' U F", "F' U' F").map { CubeMove.parseSequence(it) }
            val dParks = listOf("R' D R", "R' D' R", "R' D2 R", "F D' F'", "F D F'").map { CubeMove.parseSequence(it) }
            for (al in uAlign) for (sw in uParks) add(al + sw)
            for (al in dAlign) for (sw in dParks) add(al + sw)
        }.sortedBy { qtmCost(it) }

        val cur = stateToColorOrds(start)
        val bufA = IntArray(total)
        val bufB = IntArray(total)
        val bufC = IntArray(total)
        val offs = IntArray(4)
        val moves = ArrayList<CubeMove>(160)

        fun applyTracked(seq: List<CubeMove>) {
            for (mv in seq) {
                applyMoveInt(cur, n, mv)
                moves.add(mv)
                when (mv) {
                    CubeMove.U_INNER -> offs[0] = (offs[0] + 1) and 3
                    CubeMove.U_INNER_PRIME -> offs[0] = (offs[0] + 3) and 3
                    CubeMove.U_INNER2 -> offs[0] = (offs[0] + 2) and 3
                    CubeMove.U_INNER3 -> offs[1] = (offs[1] + 1) and 3
                    CubeMove.U_INNER3_PRIME -> offs[1] = (offs[1] + 3) and 3
                    CubeMove.U_INNER3_2 -> offs[1] = (offs[1] + 2) and 3
                    CubeMove.D_INNER3 -> offs[2] = (offs[2] + 1) and 3
                    CubeMove.D_INNER3_PRIME -> offs[2] = (offs[2] + 3) and 3
                    CubeMove.D_INNER3_2 -> offs[2] = (offs[2] + 2) and 3
                    CubeMove.D_INNER -> offs[3] = (offs[3] + 1) and 3
                    CubeMove.D_INNER_PRIME -> offs[3] = (offs[3] + 3) and 3
                    CubeMove.D_INNER2 -> offs[3] = (offs[3] + 2) and 3
                    else -> Unit
                }
            }
        }

        // Targeted FR-Anchor Loop: assemble up to 8 complete full edges and park them into U & D!
        var round = 0
        while (round++ < 10 && countFullUdDoneInt(cur, edges, w) < 8) {
            val baseUdDone = countFullUdDoneInt(cur, edges, w)

            // If any E-edge (FR, FL, BL, BR) is already complete, park it into U/D immediately
            if (countFullEDoneInt(cur, edges, w) > 0) {
                var parkedSeq: List<CubeMove>? = null
                val allPark = buildList(96) {
                    addAll(frParkMacros)
                    for (al in uAlign) for (sw in lbUSwaps) add(al + sw)
                    for (al in dAlign) for (sw in lbDSwaps) add(al + sw)
                }.sortedBy { qtmCost(it) }
                for (pk in allPark) {
                    System.arraycopy(cur, 0, bufA, 0, total)
                    applyMovesInt(bufA, n, pk)
                    if (countFullUdDoneInt(bufA, edges, w) > baseUdDone) {
                        parkedSeq = pk
                        break
                    }
                }
                if (parkedSeq != null) {
                    applyTracked(parkedSeq)
                    continue
                }
            }

            // Choose target orientation (tC0, tC1) at FR: midge on 7×7, majority wing cluster on 6×6
            val tC0: Int
            val tC1: Int
            if (n % 2 == 1) {
                val midIdx = w / 2
                tC0 = cur[fr.flat0[midIdx]]
                tC1 = cur[fr.flat1[midIdx]]
            } else {
                var bestIdx = 0
                var bestCnt = 0
                for (i in 0 until w) {
                    val c0 = cur[fr.flat0[i]]
                    val c1 = cur[fr.flat1[i]]
                    var cnt = 0
                    for (j in 0 until w) if (cur[fr.flat0[j]] == c0 && cur[fr.flat1[j]] == c1) cnt++
                    if (cnt > bestCnt) { bestCnt = cnt; bestIdx = i }
                }
                tC0 = cur[fr.flat0[bestIdx]]
                tC1 = cur[fr.flat1[bestIdx]]
            }

            val lockedSlots = BooleanArray(4)
            for (si in 0..3) {
                val ri = rowForSlot[si]
                if (cur[fr.flat0[ri]] == tC0 && cur[fr.flat1[ri]] == tC1) lockedSlots[si] = true
            }

            fun matchesRowAndLocks(arr: IntArray, targetSlot: Int): Boolean {
                val tr = rowForSlot[targetSlot]
                if (arr[fr.flat0[tr]] != tC0 || arr[fr.flat1[tr]] != tC1) return false
                for (si in 0..3) {
                    if (lockedSlots[si]) {
                        val lr = rowForSlot[si]
                        if (arr[fr.flat0[lr]] != tC0 || arr[fr.flat1[lr]] != tC1) return false
                    }
                }
                return countFullUdDoneInt(arr, edges, w) >= baseUdDone
            }

            fun findInsertFromBase(baseArr: IntArray, targetSlot: Int): List<CubeMove>? {
                val slOpts = sliceMovesBySlot[targetSlot]
                // Tier 1: Direct 1-move slice
                for ((slMv, _) in slOpts) {
                    System.arraycopy(baseArr, 0, bufC, 0, total)
                    applyMoveInt(bufC, n, slMv)
                    if (matchesRowAndLocks(bufC, targetSlot)) return listOf(slMv)
                }
                // Tier 2: Single LB U/D swap + 1-move slice (4-6 QTM)
                val safeSetups = ArrayList<Pair<List<CubeMove>, IntArray>>(32)
                for (stSeq in lbSingleSetups) {
                    System.arraycopy(baseArr, 0, bufB, 0, total)
                    applyMovesInt(bufB, n, stSeq)
                    if (countFullUdDoneInt(bufB, edges, w) < baseUdDone) continue
                    for ((slMv, _) in slOpts) {
                        System.arraycopy(bufB, 0, bufC, 0, total)
                        applyMoveInt(bufC, n, slMv)
                        if (matchesRowAndLocks(bufC, targetSlot)) return stSeq + slMv
                    }
                    safeSetups.add(stSeq to bufB.copyOf())
                }
                // Tier 3A: FLIP_FL + 1-move slice (8 QTM), plus mirror-row slice -> FLIP_FL -> (undo mirror if locked) -> slice
                System.arraycopy(baseArr, 0, bufB, 0, total)
                applyMovesInt(bufB, n, FLIP_FL)
                for ((slMv, _) in slOpts) {
                    System.arraycopy(bufB, 0, bufC, 0, total)
                    applyMoveInt(bufC, n, slMv)
                    if (matchesRowAndLocks(bufC, targetSlot)) return FLIP_FL + slMv
                }
                val mirrorSlot = 3 - targetSlot
                for ((mSl, _) in sliceMovesBySlot[mirrorSlot]) {
                    val mUndo = if (lockedSlots[mirrorSlot]) listOf(mSl.inverse()) else emptyList()
                    val prefix = listOf(mSl) + FLIP_FL + mUndo
                    System.arraycopy(baseArr, 0, bufB, 0, total)
                    applyMovesInt(bufB, n, prefix)
                    for ((slMv, _) in slOpts) {
                        System.arraycopy(bufB, 0, bufC, 0, total)
                        applyMoveInt(bufC, n, slMv)
                        if (matchesRowAndLocks(bufC, targetSlot)) return prefix + slMv
                    }
                }
                // Tier 3B: Single LB swap + FLIP_FL + slice, OR Two LB swaps (covering all U & D orientations!) + slice
                for ((st1, arr1) in safeSetups) {
                    System.arraycopy(arr1, 0, bufB, 0, total)
                    applyMovesInt(bufB, n, FLIP_FL)
                    for ((slMv, _) in slOpts) {
                        System.arraycopy(bufB, 0, bufC, 0, total)
                        applyMoveInt(bufC, n, slMv)
                        if (matchesRowAndLocks(bufC, targetSlot)) return st1 + FLIP_FL + slMv
                    }
                    for (st2 in lbSingleSetups) {
                        System.arraycopy(arr1, 0, bufB, 0, total)
                        applyMovesInt(bufB, n, st2)
                        if (countFullUdDoneInt(bufB, edges, w) < baseUdDone) continue
                        for ((slMv, _) in slOpts) {
                            System.arraycopy(bufB, 0, bufC, 0, total)
                            applyMoveInt(bufC, n, slMv)
                            if (matchesRowAndLocks(bufC, targetSlot)) return st1 + st2 + slMv
                        }
                    }
                }
                return null
            }

            var edgeCompleted = true
            for (slotIdx in 0..3) {
                if (lockedSlots[slotIdx]) continue
                var seq = findInsertFromBase(cur, slotIdx)
                if (seq == null) {
                    // Needed wing is sitting on FR itself -> kick slice by +1 first (and restore mirror if locked)!
                    for (kickSlot in intArrayOf(slotIdx, 3 - slotIdx)) {
                        val kickMv = sliceMovesBySlot[kickSlot][0].first
                        if (lockedSlots[kickSlot]) {
                            // FR[mirror] cannot hold targetSlot's wing since FR[mirror] already holds mirror's solved wing
                            continue
                        }
                        System.arraycopy(cur, 0, bufA, 0, total)
                        applyMoveInt(bufA, n, kickMv)
                        val afterKick = findInsertFromBase(bufA, slotIdx)
                        if (afterKick != null) {
                            seq = listOf(kickMv) + afterKick
                            break
                        }
                    }
                }
                if (seq == null) {
                    edgeCompleted = false
                    break
                }
                applyTracked(seq)
                lockedSlots[slotIdx] = true
            }

            if (!edgeCompleted || !isFullEdgePairedInt(cur, fr, w)) {
                // Swap a fresh unpaired U/D edge into FR if stalled
                val swapFresh = frParkMacros.firstOrNull { pk ->
                    System.arraycopy(cur, 0, bufA, 0, total)
                    applyMovesInt(bufA, n, pk)
                    countFullUdDoneInt(bufA, edges, w) >= baseUdDone
                } ?: break
                applyTracked(swapFresh)
                continue
            }

            // Park completed FR into an unparked U or D slot (pick lowest QTM park!)
            val parkSeq = frParkMacros.filter { pk ->
                System.arraycopy(cur, 0, bufA, 0, total)
                applyMovesInt(bufA, n, pk)
                countFullUdDoneInt(bufA, edges, w) > baseUdDone
            }.minByOrNull { qtmCost(it) }
            if (parkSeq != null) {
                applyTracked(parkSeq)
            } else {
                break
            }
        }

        // Realign all 4 horizontal E-slices back to 0 so all 6 centers are 100% restored!
        val fix = ArrayList<CubeMove>(4)
        sliceAlignMove(CubeFace.U, MoveLayer.INNER, offs[0])?.let { fix.add(it) }
        sliceAlignMove(CubeFace.U, MoveLayer.INNER_3, offs[1])?.let { fix.add(it) }
        sliceAlignMove(CubeFace.D, MoveLayer.INNER_3, offs[2])?.let { fix.add(it) }
        sliceAlignMove(CubeFace.D, MoveLayer.INNER, offs[3])?.let { fix.add(it) }
        if (fix.isNotEmpty()) applyTracked(fix)

        return if (allCentersMatchTargetsInt(cur, n, targets)) moves else emptyList()
    }

    // ---- Stage 2B: Two-Pass Remainder Edge Pairing (INNER_3 then INNER) ----

    private fun edgeKeyAt(state: CubeState, edge: EdgeDef, idx: Int): EdgeKey {
        val c0 = state.get(edge.coords0[idx].face, edge.coords0[idx].r, edge.coords0[idx].c)
        val c1 = state.get(edge.coords1[idx].face, edge.coords1[idx].r, edge.coords1[idx].c)
        return if (c0.ordinal <= c1.ordinal) EdgeKey(c0, c1) else EdgeKey(c1, c0)
    }

    private fun edgeOrientationAt(state: CubeState, edge: EdgeDef, idx: Int): Pair<CubeColor, CubeColor> =
        state.get(edge.coords0[idx].face, edge.coords0[idx].r, edge.coords0[idx].c) to
            state.get(edge.coords1[idx].face, edge.coords1[idx].r, edge.coords1[idx].c)

    private fun orbitScore(state: CubeState, edges: Array<EdgeDef>, n: Int, depth: Int): Int {
        val lo = depth - 1
        val hi = n - 2 - depth
        var score = 0
        for (edge in edges) {
            val pLo = edgeOrientationAt(state, edge, lo)
            val pHi = edgeOrientationAt(state, edge, hi)
            if (n % 2 == 1) {
                val mid = edgeOrientationAt(state, edge, (n - 2) / 2)
                if (pLo == mid) score++
                if (pHi == mid) score++
            } else if (depth == 1) {
                val inner = edgeOrientationAt(state, edge, 1)
                if (pLo == inner) score++
                if (pHi == inner) score++
            } else {
                if (pLo == pHi) score += 2
            }
        }
        return score
    }

    private fun buildSliceReplaceMacros(
        dU: CubeMove,
        dUInv: CubeMove,
        dD: CubeMove,
        dDInv: CubeMove
    ): List<List<CubeMove>> {
        val dU2 = CubeMove.of(dU.face, dU.layer, 2)
        val dD2 = CubeMove.of(dD.face, dD.layer, 2)
        return buildList(60) {
            for (s in arrayOf(dU, dUInv, dU2)) {
                val sInv = s.inverse()
                for (swap in U_EDGE_SWAPS) add(listOf(s) + swap + listOf(sInv))
            }
            for (s in arrayOf(dD, dDInv, dD2)) {
                val sInv = s.inverse()
                for (swap in D_EDGE_SWAPS) add(listOf(s) + swap + listOf(sInv))
            }
        }
    }

    private fun isOrbitPaired(state: CubeState, edge: EdgeDef, n: Int, depth: Int): Boolean {
        val lo = depth - 1
        val hi = n - 2 - depth
        val pLo = edgeOrientationAt(state, edge, lo)
        val pHi = edgeOrientationAt(state, edge, hi)
        if (pLo != pHi) return false
        return if (n % 2 == 1) {
            val mid = edgeOrientationAt(state, edge, (n - 2) / 2)
            pLo == mid
        } else if (depth == 1) {
            val inner = edgeOrientationAt(state, edge, 1)
            pLo == inner
        } else {
            true
        }
    }

    private fun rotateWholeCubeCW(state: CubeState, f: CubeFace): CubeState {
        val n = state.size
        val a = stateToColorOrds(state)
        for (d in 0 until n) rotateSliceInt(a, n, f, d)
        val opp = when (f) {
            CubeFace.U -> CubeFace.D; CubeFace.D -> CubeFace.U
            CubeFace.R -> CubeFace.L; CubeFace.L -> CubeFace.R
            CubeFace.F -> CubeFace.B; CubeFace.B -> CubeFace.F
        }
        val b = opp.offset(n); val max = n - 1
        repeat(3) {
            val tmp = IntArray(n * n) { a[b + it] }
            for (r in 0 until n) for (c in 0 until n) a[b + r * n + c] = tmp[(max - c) * n + r]
        }
        return CubeState(a.map { CubeColor.entries[it] }, size = n)
    }

    private fun unmapFaceForWholeRot(face: CubeFace, rotFace: CubeFace?): CubeFace = when (rotFace) {
        null -> face
        // Inverse of F CW (U->R, R->D, D->L, L->U): U->L, R->U, D->R, L->D
        CubeFace.F -> when (face) {
            CubeFace.U -> CubeFace.L; CubeFace.R -> CubeFace.U
            CubeFace.D -> CubeFace.R; CubeFace.L -> CubeFace.D
            else -> face
        }
        // Inverse of R CW (F->U, U->B, B->D, D->F): U->F, F->D, D->B, B->U
        CubeFace.R -> when (face) {
            CubeFace.U -> CubeFace.F; CubeFace.F -> CubeFace.D
            CubeFace.D -> CubeFace.B; CubeFace.B -> CubeFace.U
            else -> face
        }
        else -> face
    }

    private fun alignCost4(offs: IntArray): Int {
        var c = 0
        for (i in 0..3) {
            c += when (offs[i] and 3) {
                0 -> 0
                2 -> 2
                else -> 1
            }
        }
        return c
    }

    private fun updateOffs4(offs: IntArray, mv: CubeMove) {
        when (mv) {
            CubeMove.U_INNER -> offs[0] = (offs[0] + 1) and 3
            CubeMove.U_INNER_PRIME -> offs[0] = (offs[0] + 3) and 3
            CubeMove.U_INNER2 -> offs[0] = (offs[0] + 2) and 3
            CubeMove.U_INNER3 -> offs[1] = (offs[1] + 1) and 3
            CubeMove.U_INNER3_PRIME -> offs[1] = (offs[1] + 3) and 3
            CubeMove.U_INNER3_2 -> offs[1] = (offs[1] + 2) and 3
            CubeMove.D_INNER3 -> offs[2] = (offs[2] + 1) and 3
            CubeMove.D_INNER3_PRIME -> offs[2] = (offs[2] + 3) and 3
            CubeMove.D_INNER3_2 -> offs[2] = (offs[2] + 2) and 3
            CubeMove.D_INNER -> offs[3] = (offs[3] + 1) and 3
            CubeMove.D_INNER_PRIME -> offs[3] = (offs[3] + 3) and 3
            CubeMove.D_INNER2 -> offs[3] = (offs[3] + 2) and 3
            else -> Unit
        }
    }

    /**
     * True 4-Slice Multi-Edge Freeslice Beam Search (2U, 3U, 3D, 2D) pairing the first 8 full
     * composite edges simultaneously into U/D slots before realigning centers back to (0,0,0,0).
     */
    private fun solveFreesliceBeam(
        start: CubeState,
        targets: Map<CubeFace, CubeColor>,
        tables: SizeTables,
        beamWidth: Int = 24,
        maxAlignedOut: Int = 4
    ): List<Pair<CubeState, List<CubeMove>>> {
        val n = tables.n
        val w = n - 2
        val total = 6 * n * n
        val edges = tables.edges

        val eSlices = arrayOf(
            CubeMove.U_INNER, CubeMove.U_INNER_PRIME, CubeMove.U_INNER2,
            CubeMove.U_INNER3, CubeMove.U_INNER3_PRIME, CubeMove.U_INNER3_2,
            CubeMove.D_INNER3, CubeMove.D_INNER3_PRIME, CubeMove.D_INNER3_2,
            CubeMove.D_INNER, CubeMove.D_INNER_PRIME, CubeMove.D_INNER2
        )
        val uAlign = listOf(emptyList(), listOf(CubeMove.U), listOf(CubeMove.U_PRIME), listOf(CubeMove.U2))
        val dAlign = listOf(emptyList(), listOf(CubeMove.D), listOf(CubeMove.D_PRIME), listOf(CubeMove.D2))
        val uSetups = buildList(40) { for (al in uAlign) for (sw in U_EDGE_SWAPS) add(al + sw) }.sortedBy { qtmCost(it) }
        val dSetups = buildList(40) { for (al in dAlign) for (sw in D_EDGE_SWAPS) add(al + sw) }.sortedBy { qtmCost(it) }
        val allSetups = (uSetups + dSetups).sortedBy { qtmCost(it) }

        data class FNode(
            val arr: IntArray,
            val moves: List<CubeMove>,
            val qtm: Int,
            val offs: IntArray,
            val udDone: Int,
            val totalDone: Int,
            val wings: Int
        ) {
            val rank: Double get() = (qtm + alignCost4(offs)).toDouble() -
                4.4 * wings.toDouble() - 2.8 * totalDone.toDouble() - 2.0 * udDone.toDouble()
        }

        val aligned = ArrayList<Pair<CubeState, List<CubeMove>>>(maxAlignedOut * 2)
        val alignedHashes = HashSet<Long>()
        val buf = IntArray(total)
        val buf2 = IntArray(total)

        fun tryAlignAndAdd(node: FNode) {
            val fix = ArrayList<CubeMove>(4)
            sliceAlignMove(CubeFace.U, MoveLayer.INNER, node.offs[0])?.let { fix.add(it) }
            sliceAlignMove(CubeFace.U, MoveLayer.INNER_3, node.offs[1])?.let { fix.add(it) }
            sliceAlignMove(CubeFace.D, MoveLayer.INNER_3, node.offs[2])?.let { fix.add(it) }
            sliceAlignMove(CubeFace.D, MoveLayer.INNER, node.offs[3])?.let { fix.add(it) }
            System.arraycopy(node.arr, 0, buf, 0, total)
            applyMovesInt(buf, n, fix)
            if (!allCentersMatchTargetsInt(buf, n, targets)) return
            val h = edgeHash64Int(buf, edges, w)
            if (alignedHashes.add(h)) {
                val st = CubeState(buf.map { CubeColor.entries[it] }, size = n)
                aligned.add(st to (node.moves + fix))
            }
        }

        val initArr = stateToColorOrds(start)
        var beam = listOf(
            FNode(
                arr = initArr,
                moves = emptyList(),
                qtm = 0,
                offs = IntArray(4),
                udDone = countFullUdDoneInt(initArr, edges, w),
                totalDone = countFullTotalDoneInt(initArr, edges, w),
                wings = freesliceWingScoreInt(initArr, edges, n)
            )
        )

        var iter = 0
        while (beam.isNotEmpty() && iter++ < 52) {
            val nextRaw = ArrayList<FNode>(beam.size * 10)
            for (node in beam) {
                if (node.udDone >= 8 || node.totalDone >= 8) {
                    tryAlignAndAdd(node)
                    if (node.totalDone == 12) continue
                }

                // Step 1: Direct 1-move E-slice turns that increase wing score
                var foundDirectSlice = false
                for (s in eSlices) {
                    System.arraycopy(node.arr, 0, buf, 0, total)
                    applyMoveInt(buf, n, s)
                    val nw = freesliceWingScoreInt(buf, edges, n)
                    if (nw > node.wings) {
                        foundDirectSlice = true
                        val nOffs = node.offs.copyOf().also { updateOffs4(it, s) }
                        val sCost = if (s.quarterTurns == 2) 2 else 1
                        val nDone = countFullTotalDoneInt(buf, edges, w)
                        val step = listOf(s)
                        nextRaw.add(FNode(buf.copyOf(), node.moves + step, node.qtm + sCost, nOffs, node.udDone, nDone, nw))

                        if (countFullEDoneInt(buf, edges, w) > 0 && node.udDone < 8) {
                            var parked = 0
                            for (pk in allSetups) {
                                System.arraycopy(buf, 0, buf2, 0, total)
                                applyMovesInt(buf2, n, pk)
                                val nUd = countFullUdDoneInt(buf2, edges, w)
                                if (nUd > node.udDone) {
                                    nextRaw.add(
                                        FNode(
                                            buf2.copyOf(), node.moves + step + pk, node.qtm + sCost + qtmCost(pk),
                                            nOffs, nUd, countFullTotalDoneInt(buf2, edges, w), freesliceWingScoreInt(buf2, edges, n)
                                        )
                                    )
                                    if (++parked >= 2) break
                                }
                            }
                        }
                    }
                }

                // Step 1B: FLIP_FR / FLIP_FL + E-slice ONLY when no direct 1-move slice matched
                if (!foundDirectSlice) {
                    for (flip in listOf(FLIP_FR, FLIP_FL)) {
                        val fCost = qtmCost(flip)
                        System.arraycopy(node.arr, 0, buf2, 0, total)
                        applyMovesInt(buf2, n, flip)
                        for (s in eSlices) {
                            System.arraycopy(buf2, 0, buf, 0, total)
                            applyMoveInt(buf, n, s)
                            val nw = freesliceWingScoreInt(buf, edges, n)
                            if (nw > node.wings) {
                                val nOffs = node.offs.copyOf().also { updateOffs4(it, s) }
                                val sCost = if (s.quarterTurns == 2) 2 else 1
                                nextRaw.add(
                                    FNode(
                                        buf.copyOf(), node.moves + flip + s, node.qtm + fCost + sCost,
                                        nOffs, node.udDone, countFullTotalDoneInt(buf, edges, w), nw
                                    )
                                )
                            }
                        }
                    }
                }

                // Step 2: If E already holds a completed full edge, park it into U/D immediately
                if (countFullEDoneInt(node.arr, edges, w) > 0 && node.udDone < 8) {
                    var parked = 0
                    for (pk in allSetups) {
                        System.arraycopy(node.arr, 0, buf, 0, total)
                        applyMovesInt(buf, n, pk)
                        val nUd = countFullUdDoneInt(buf, edges, w)
                        if (nUd > node.udDone) {
                            nextRaw.add(
                                FNode(
                                    buf.copyOf(), node.moves + pk, node.qtm + qtmCost(pk),
                                    node.offs, nUd, countFullTotalDoneInt(buf, edges, w), freesliceWingScoreInt(buf, edges, n)
                                )
                            )
                            if (++parked >= 4) break
                        }
                    }
                    if (parked > 0) continue
                }

                // Step 3: U/D setup swap (preserving udDone) + E-slice; keep top 8 by QTM/gain ratio
                if (node.udDone < 8) {
                    val stepCands = ArrayList<Pair<Double, FNode>>(16)
                    for (setup in allSetups) {
                        val stCost = qtmCost(setup)
                        System.arraycopy(node.arr, 0, buf2, 0, total)
                        applyMovesInt(buf2, n, setup)
                        if (countFullUdDoneInt(buf2, edges, w) < node.udDone) continue
                        for (s in eSlices) {
                            System.arraycopy(buf2, 0, buf, 0, total)
                            applyMoveInt(buf, n, s)
                            val nw = freesliceWingScoreInt(buf, edges, n)
                            if (nw > node.wings) {
                                val sCost = if (s.quarterTurns == 2) 2 else 1
                                val totalStepCost = stCost + sCost
                                val nDone = countFullTotalDoneInt(buf, edges, w)
                                val gain = (nw - node.wings).toDouble() + 0.4 * (nDone - node.totalDone).coerceAtLeast(0).toDouble()
                                val nOffs = node.offs.copyOf().also { updateOffs4(it, s) }
                                stepCands.add(
                                    (totalStepCost.toDouble() / gain) to FNode(
                                        buf.copyOf(), node.moves + setup + s, node.qtm + totalStepCost,
                                        nOffs, countFullUdDoneInt(buf, edges, w), nDone, nw
                                    )
                                )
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
            val bestByHash = HashMap<Long, FNode>(nextRaw.size * 2)
            for (c in nextRaw) {
                val offPack = (c.offs[0].toLong() shl 48) or (c.offs[1].toLong() shl 52) or
                    (c.offs[2].toLong() shl 56) or (c.offs[3].toLong() shl 60)
                val h = edgeHash64Int(c.arr, edges, w) xor offPack
                val prev = bestByHash[h]
                if (prev == null || c.qtm < prev.qtm) bestByHash[h] = c
            }
            beam = bestByHash.values.sortedBy { it.rank }.take(beamWidth)
        }

        return aligned.sortedBy { qtmCost(simplifyParallelMoves(it.second)) }.take(maxAlignedOut)
    }

    private val V3_CORNER_FACELETS = arrayOf(
        intArrayOf(8, 9, 20), intArrayOf(6, 18, 38), intArrayOf(0, 36, 47), intArrayOf(2, 45, 11),
        intArrayOf(29, 26, 15), intArrayOf(27, 44, 24), intArrayOf(33, 53, 42), intArrayOf(35, 17, 51)
    )
    private val V3_CORNER_COLORS = Array(8) { i -> IntArray(3) { k -> V3_CORNER_FACELETS[i][k] / 9 } }
    private val V3_EDGE_FACELETS = arrayOf(
        intArrayOf(5, 10), intArrayOf(7, 19), intArrayOf(3, 37), intArrayOf(1, 46),
        intArrayOf(32, 16), intArrayOf(28, 25), intArrayOf(30, 43), intArrayOf(34, 52),
        intArrayOf(23, 12), intArrayOf(21, 41), intArrayOf(50, 39), intArrayOf(48, 14)
    )
    private val V3_EDGE_COLORS = Array(12) { i -> IntArray(2) { k -> V3_EDGE_FACELETS[i][k] / 9 } }

    private fun hasVirtual3x3PllParity(facelets: String): Boolean {
        if (facelets.length != 54) return false
        val f = IntArray(54) { i ->
            when (facelets[i]) { 'U' -> 0; 'R' -> 1; 'F' -> 2; 'D' -> 3; 'L' -> 4; 'B' -> 5; else -> return false }
        }
        val ep = IntArray(12) { -1 }
        for (i in 0 until 12) {
            val c0 = f[V3_EDGE_FACELETS[i][0]]; val c1 = f[V3_EDGE_FACELETS[i][1]]
            for (j in 0 until 12) {
                val e0 = V3_EDGE_COLORS[j][0]; val e1 = V3_EDGE_COLORS[j][1]
                if ((c0 == e0 && c1 == e1) || (c0 == e1 && c1 == e0)) { ep[i] = j; break }
            }
            if (ep[i] < 0) return false
        }
        val cp = IntArray(8) { -1 }
        for (i in 0 until 8) {
            val s0 = f[V3_CORNER_FACELETS[i][0]]; val s1 = f[V3_CORNER_FACELETS[i][1]]; val s2 = f[V3_CORNER_FACELETS[i][2]]
            var ori = -1
            if (s0 == 0 || s0 == 3) ori = 0 else if (s1 == 0 || s1 == 3) ori = 1 else if (s2 == 0 || s2 == 3) ori = 2
            if (ori < 0) return false
            val c0 = f[V3_CORNER_FACELETS[i][ori]]
            val c1 = f[V3_CORNER_FACELETS[i][(ori + 1) % 3]]
            val c2 = f[V3_CORNER_FACELETS[i][(ori + 2) % 3]]
            for (j in 0 until 8) {
                val cc = V3_CORNER_COLORS[j]
                if (c0 == cc[0] && c1 == cc[1] && c2 == cc[2]) { cp[i] = j; break }
            }
            if (cp[i] < 0) return false
        }
        var cPar = 0
        for (i in 0 until 8) for (j in i + 1 until 8) if (cp[i] > cp[j]) cPar = cPar xor 1
        var ePar = 0
        for (i in 0 until 12) for (j in i + 1 until 12) if (ep[i] > ep[j]) ePar = ePar xor 1
        return cPar != ePar
    }

    private fun solveEdgesWithFreeslice(
        initial: CubeState,
        targets: Map<CubeFace, CubeColor>,
        tables: SizeTables
    ): Triple<List<CubeMove>?, Boolean, String> {
        val n = tables.n
        var bestSeq: List<CubeMove>? = null
        var bestParity = false
        var bestEffQtm = Int.MAX_VALUE
        var lastErr = ""

        // Try 4-slice Multi-Edge Freeslice Beam along all 3 distinct cube axes (U/D, R/L, F/B)
        for (rotFace in listOf(null, CubeFace.F, CubeFace.R)) {
            val rotState = if (rotFace == null) initial else rotateWholeCubeCW(initial, rotFace)
            val rotTargets = if (rotFace == null) targets else {
                FACES.associateWith { f -> targets.getValue(unmapFaceForWholeRot(f, rotFace)) }
            }
            fun unmap(moves: List<CubeMove>): List<CubeMove> =
                if (rotFace == null) moves
                else moves.map { CubeMove.of(unmapFaceForWholeRot(it.face, rotFace), it.layer, it.quarterTurns) }

            val beamAligned = solveFreesliceBeam(rotState, rotTargets, tables, beamWidth = 24, maxAlignedOut = 4)
            val alignedList = if (beamAligned.isNotEmpty()) {
                beamAligned.take(3)
            } else {
                val pfx = solveFreeslicePrefix(rotState, rotTargets, tables)
                if (pfx.isNotEmpty()) listOf(rotState.applyMoves(pfx) to pfx) else emptyList()
            }

            for ((afterFs, fsPrefix) in alignedList) {
                val tail = solveEdgesTwoPass(afterFs, tables)
                if (tail.first != null) {
                    val endSt = afterFs.applyMoves(tail.first!!)
                    val cand = simplifyParallelMoves(unmap(fsPrefix + tail.first!!))
                    val pllPenalty = if (n == 6 && hasVirtual3x3PllParity(toVirtual3x3FaceletString(endSt))) 18 else 0
                    val effQ = qtmCost(cand) + pllPenalty
                    if (effQ < bestEffQtm) {
                        bestSeq = cand
                        bestParity = tail.second
                        bestEffQtm = effQ
                    }
                } else {
                    lastErr = tail.third
                }
            }

            if (rotFace == null) {
                val direct = solveEdgesTwoPass(rotState, tables)
                if (direct.first != null) {
                    val endSt = rotState.applyMoves(direct.first!!)
                    val cand = simplifyParallelMoves(direct.first!!)
                    val pllPenalty = if (n == 6 && hasVirtual3x3PllParity(toVirtual3x3FaceletString(endSt))) 18 else 0
                    val effQ = qtmCost(cand) + pllPenalty
                    if (effQ < bestEffQtm) {
                        bestSeq = cand
                        bestParity = direct.second
                        bestEffQtm = effQ
                    }
                } else {
                    lastErr = direct.third
                }
            }
        }
        return if (bestSeq != null) Triple(bestSeq, bestParity, "") else Triple(null, false, lastErr)
    }

    private fun solveEdgesTwoPass(initial: CubeState, tables: SizeTables): Triple<List<CubeMove>?, Boolean, String> {
        val n = tables.n
        var cur = initial
        val out = ArrayList<CubeMove>(240)
        var hadParity = false

        val passes = listOf(2 to MoveLayer.INNER_3, 1 to MoveLayer.INNER)
        for ((depth, sliceLayer) in passes) {
            val lo = depth - 1
            val hi = n - 2 - depth
            val dU = CubeMove.of(CubeFace.U, sliceLayer, 1)
            val dUInv = dU.inverse()
            val dD = CubeMove.of(CubeFace.D, sliceLayer, 1)
            val dDInv = dD.inverse()

            val res = pairOrbit(cur, tables, n, depth, lo, hi, sliceLayer, dU, dUInv, dD, dDInv)
            if (res.first == null) return Triple(null, hadParity, res.third)
            cur = cur.applyMoves(res.first!!)
            out.addAll(res.first!!)
            if (res.second) hadParity = true
        }
        return Triple(out, hadParity, "")
    }

    private fun pairOrbit(
        initial: CubeState,
        tables: SizeTables,
        n: Int,
        depth: Int,
        lo: Int,
        hi: Int,
        sliceLayer: MoveLayer,
        dU: CubeMove,
        dUInv: CubeMove,
        dD: CubeMove,
        dDInv: CubeMove
    ): Triple<List<CubeMove>?, Boolean, String> {
        var cur = initial
        val out = ArrayList<CubeMove>(140)
        var hadParity = false
        val edges = tables.edges

        fun unpairedList(st: CubeState): List<Int> =
            edges.indices.filter { !isOrbitPaired(st, edges[it], n, depth) }

        val sliceReplaceMacros = buildSliceReplaceMacros(dU, dUInv, dD, dDInv)
        val sR = CubeMove.of(CubeFace.R, sliceLayer, 1)
        val sRInv = sR.inverse()
        val sR2 = CubeMove.of(CubeFace.R, sliceLayer, 2)
        val sL = CubeMove.of(CubeFace.L, sliceLayer, 1)
        val sLInv = sL.inverse()
        val ollParity = listOf(
            sR2, CubeMove.B2, CubeMove.U2, sL, CubeMove.U2,
            sRInv, CubeMove.U2, sR, CubeMove.U2, CubeMove.F2,
            sR, CubeMove.F2, sLInv, CubeMove.B2, sR2
        )

        fun moveEdgeToSlot(edgeIdx: Int, destIdx: Int): List<CubeMove>? {
            if (edgeIdx == destIdx) return emptyList()
            val setupMoves = CubeMove.OUTER_MOVES
            data class Node(val pos: Int, val moves: List<CubeMove>)
            val q = ArrayDeque<Node>()
            q.add(Node(edgeIdx, emptyList()))
            val seen = HashSet<Int>()
            seen.add(edgeIdx)
            while (q.isNotEmpty()) {
                val node = q.removeFirst()
                if (node.moves.size >= 4) continue
                for (mv in setupMoves) {
                    val np = trackEdgeAfterOuter(node.pos, mv)
                    if (np == destIdx) return node.moves + mv
                    if (seen.add(np)) q.add(Node(np, node.moves + mv))
                }
            }
            return null
        }

        var iter = 0
        while (true) {
            val unpaired = unpairedList(cur)
            if (unpaired.isEmpty()) break
            if (iter++ > 80) {
                return Triple(null, hadParity, "d=$depth iter>80 unpaired=${unpaired.size} score=${orbitScore(cur, edges, n, depth)}")
            }

            if (unpaired.size == 1) {
                val setup = moveEdgeToSlot(unpaired[0], EDGE_UF)
                    ?: return Triple(null, hadParity, "d=$depth single-setup-null edge=${unpaired[0]}")
                val seq = setup + ollParity
                val after = cur.applyMoves(seq)
                if (unpairedList(after).isEmpty()) {
                    cur = after
                    out.addAll(seq)
                    hadParity = true
                    break
                }
                return Triple(null, hadParity, "d=$depth single-parity-failed")
            }

            if (unpaired.size == 2) {
                val res = solveLastTwoEdges(
                    cur, edges, n, depth, lo, hi, unpaired[0], unpaired[1], dU, dUInv, dD, dDInv, ollParity
                ) ?: return Triple(null, hadParity, "d=$depth l2e-null e=$unpaired")
                if (res.second) hadParity = true
                cur = cur.applyMoves(res.first)
                out.addAll(res.first)
                continue
            }

            val baseScore = orbitScore(cur, edges, n, depth)
            var seq = findSlicePairSequence(
                cur, edges, n, depth, lo, hi, baseScore, unpaired, sliceReplaceMacros
            )
            if (seq == null) {
                if (n % 2 == 1) {
                    val midIdx = (n - 2) / 2
                    val selfFlipped = unpaired.firstOrNull { eIdx ->
                        val midKey = edgeKeyAt(cur, edges[eIdx], midIdx)
                        edgeKeyAt(cur, edges[eIdx], lo) == midKey && edgeKeyAt(cur, edges[eIdx], hi) == midKey
                    }
                    if (selfFlipped != null) {
                        val setup = moveEdgeToSlot(selfFlipped, EDGE_UF)
                        if (setup != null) {
                            seq = setup + ollParity
                            hadParity = true
                        }
                    }
                }
                if (seq == null) {
                    val l2eRes = solveLastTwoEdges(
                        cur, edges, n, depth, lo, hi, unpaired[0], unpaired[1], dU, dUInv, dD, dDInv, ollParity
                    )
                    if (l2eRes != null) {
                        seq = l2eRes.first
                        if (l2eRes.second) hadParity = true
                    }
                }
            }
            if (seq == null) {
                return Triple(null, hadParity, "d=$depth slice-null unpaired=${unpaired.size} score=$baseScore")
            }
            cur = cur.applyMoves(seq)
            out.addAll(seq)
        }
        return Triple(out, hadParity, "")
    }

    private fun trackEdgeAfterOuter(pos: Int, move: CubeMove): Int {
        val reps = when (move.quarterTurns) { 1 -> 1; 2 -> 2; else -> 3 }
        var p = pos
        repeat(reps) {
            p = when (move.face) {
                CubeFace.U -> when (p) { 0 -> 3; 3 -> 2; 2 -> 1; 1 -> 0; else -> p }
                CubeFace.D -> when (p) { 4 -> 5; 5 -> 6; 6 -> 7; 7 -> 4; else -> p }
                CubeFace.R -> when (p) { 8 -> 1; 1 -> 11; 11 -> 5; 5 -> 8; else -> p }
                CubeFace.L -> when (p) { 3 -> 9; 9 -> 7; 7 -> 10; 10 -> 3; else -> p }
                CubeFace.F -> when (p) { 0 -> 8; 8 -> 4; 4 -> 9; 9 -> 0; else -> p }
                CubeFace.B -> when (p) { 2 -> 10; 10 -> 6; 6 -> 11; 11 -> 2; else -> p }
            }
        }
        return p
    }

    private val DUAL_SLICE_REPLACE_MACROS: List<List<CubeMove>> by lazy {
        buildList(60) {
            val uPairs = arrayOf(
                listOf(CubeMove.U_INNER3, CubeMove.U_INNER),
                listOf(CubeMove.U_INNER3_PRIME, CubeMove.U_INNER_PRIME),
                listOf(CubeMove.U_INNER3_2, CubeMove.U_INNER2)
            )
            val dPairs = arrayOf(
                listOf(CubeMove.D_INNER3, CubeMove.D_INNER),
                listOf(CubeMove.D_INNER3_PRIME, CubeMove.D_INNER_PRIME),
                listOf(CubeMove.D_INNER3_2, CubeMove.D_INNER2)
            )
            for (p in uPairs) {
                val inv = p.asReversed().map { it.inverse() }
                for (swap in U_EDGE_SWAPS) add(p + swap + inv)
            }
            for (p in dPairs) {
                val inv = p.asReversed().map { it.inverse() }
                for (swap in D_EDGE_SWAPS) add(p + swap + inv)
            }
        }
    }

    private fun findSlicePairSequence(
        cur: CubeState,
        edges: Array<EdgeDef>,
        n: Int,
        depth: Int,
        lo: Int,
        hi: Int,
        baseScore: Int,
        unpaired: List<Int>,
        sliceReplaceMacros: List<List<CubeMove>>
    ): List<CubeMove>? {
        val outerMoves = CubeMove.OUTER_MOVES
        val curCompleted = 12 - unpaired.size
        val baseDepth1Score = if (depth == 2) orbitScore(cur, edges, n, 1) else 0
        val macroPool = if (depth == 2) sliceReplaceMacros + DUAL_SLICE_REPLACE_MACROS else sliceReplaceMacros
        var bestScorePerQtm = 0.0
        var bestSeq: List<CubeMove>? = null

        fun evalMacros(st: CubeState, prefix: List<CubeMove>) {
            val pCost = qtmCost(prefix)
            for (macro in macroPool) {
                val after = st.applyMoves(macro)
                val newComp = edges.count { isOrbitPaired(after, it, n, depth) }
                if (newComp < curCompleted) continue
                val gain = orbitScore(after, edges, n, depth) - baseScore
                if (gain > 0) {
                    val d1Bonus = if (depth == 2) {
                        0.35 * (orbitScore(after, edges, n, 1) - baseDepth1Score).toDouble()
                    } else 0.0
                    val ratio = (gain.toDouble() + 0.35 * (newComp - curCompleted) + d1Bonus) / (pCost + qtmCost(macro)).toDouble()
                    if (ratio > bestScorePerQtm) {
                        bestScorePerQtm = ratio
                        bestSeq = if (prefix.isEmpty()) macro else prefix + macro
                    }
                }
            }
        }

        // 0-move setup
        evalMacros(cur, emptyList())
        if (bestSeq != null && bestScorePerQtm >= 0.32) return bestSeq

        // 1-move outer setup
        val level1 = ArrayList<Pair<CubeState, CubeMove>>(18)
        for (m1 in outerMoves) {
            val s1 = cur.applyMove(m1)
            evalMacros(s1, listOf(m1))
            level1.add(s1 to m1)
        }
        if (bestSeq != null) return bestSeq

        // 2-move outer setup (quarter turns only for speed)
        for ((s1, m1) in level1) {
            if (m1.quarterTurns == 2) continue
            for (m2 in CubeMove.OUTER_QUARTER_MOVES) {
                if (m2.face == m1.face) continue
                evalMacros(s1.applyMove(m2), listOf(m1, m2))
            }
        }
        if (bestSeq != null) return bestSeq

        // 3. Guaranteed fallback: route unpaired target eA -> FR, donor eB -> FL, dummy unpaired eC -> U/D layer
        for (eA in unpaired) {
            val neededKeys = if (n % 2 == 1) {
                listOf(edgeKeyAt(cur, edges[eA], (n - 2) / 2))
            } else {
                listOf(edgeKeyAt(cur, edges[eA], lo), edgeKeyAt(cur, edges[eA], hi))
            }
            val eB = unpaired.firstOrNull { idx ->
                idx != eA && (edgeKeyAt(cur, edges[idx], lo) in neededKeys || edgeKeyAt(cur, edges[idx], hi) in neededKeys)
            } ?: continue
            val eC = unpaired.firstOrNull { it != eA && it != eB } ?: continue

            data class NodeAB(val pA: Int, val pB: Int, val seq: List<CubeMove>)
            val q = ArrayDeque<NodeAB>()
            q.add(NodeAB(eA, eB, emptyList()))
            val seen = HashSet<Int>()
            seen.add(eA * 16 + eB)
            var setupAB: List<CubeMove>? = null
            while (q.isNotEmpty() && setupAB == null) {
                val node = q.removeFirst()
                if (node.pA == EDGE_FR && node.pB == EDGE_FL) {
                    setupAB = node.seq
                    break
                }
                if (node.seq.size >= 4) continue
                for (mv in outerMoves) {
                    val nA = trackEdgeAfterOuter(node.pA, mv)
                    val nB = trackEdgeAfterOuter(node.pB, mv)
                    if (seen.add(nA * 16 + nB)) q.add(NodeAB(nA, nB, node.seq + mv))
                }
            }
            val prepAB = setupAB ?: continue
            var pC = eC
            for (mv in prepAB) pC = trackEdgeAfterOuter(pC, mv)
            val stAB = cur.applyMoves(prepAB)

            val prepCBase = when (pC) {
                EDGE_BL -> listOf(CubeMove.B)
                EDGE_BR -> listOf(CubeMove.B_PRIME)
                else -> emptyList()
            }
            var pCAfter = pC
            for (mv in prepCBase) pCAfter = trackEdgeAfterOuter(pCAfter, mv)
            val layerTurns = if (pCAfter in 0..3) {
                listOf(emptyList(), listOf(CubeMove.U), listOf(CubeMove.U_PRIME), listOf(CubeMove.U2))
            } else {
                listOf(emptyList(), listOf(CubeMove.D), listOf(CubeMove.D_PRIME), listOf(CubeMove.D2))
            }
            val flips = listOf(emptyList(), FLIP_FR, FLIP_FL, FLIP_FR + FLIP_FL)
            for (lt in layerTurns) {
                val prepC = prepCBase + lt
                val stABC = stAB.applyMoves(prepC)
                for (flipOpt in flips) {
                    val stFlip = stABC.applyMoves(flipOpt)
                    for (macro in sliceReplaceMacros) {
                        val after = stFlip.applyMoves(macro)
                        val gain = orbitScore(after, edges, n, depth) - baseScore
                        if (gain > 0) {
                            return prepAB + prepC + flipOpt + macro
                        }
                    }
                }
            }
        }
        return null
    }

    private fun solveLastTwoEdges(
        cur: CubeState,
        edges: Array<EdgeDef>,
        n: Int,
        depth: Int,
        lo: Int,
        hi: Int,
        eA: Int,
        eB: Int,
        dU: CubeMove,
        dUInv: CubeMove,
        dD: CubeMove,
        dDInv: CubeMove,
        ollParity: List<CubeMove>
    ): Pair<List<CubeMove>, Boolean>? {
        val moves = CubeMove.OUTER_MOVES
        data class SetupNode(val pA: Int, val pB: Int, val seq: List<CubeMove>)
        val q = ArrayDeque<SetupNode>()
        q.add(SetupNode(eA, eB, emptyList()))
        val seen = HashSet<Int>()
        seen.add(eA * 16 + eB)
        var setup: List<CubeMove>? = null
        while (q.isNotEmpty() && setup == null) {
            val node = q.removeFirst()
            if ((node.pA == EDGE_FR && node.pB == EDGE_FL) || (node.pA == EDGE_FL && node.pB == EDGE_FR)) {
                setup = node.seq
                break
            }
            if (node.seq.size >= 4) continue
            for (mv in moves) {
                val nA = trackEdgeAfterOuter(node.pA, mv)
                val nB = trackEdgeAfterOuter(node.pB, mv)
                val key = nA * 16 + nB
                if (seen.add(key)) q.add(SetupNode(nA, nB, node.seq + mv))
            }
        }
        val prep = setup ?: return null
        val stPrep = cur.applyMoves(prep)

        val l2eMacros: List<Pair<List<CubeMove>, Boolean>> = listOf(
            FLIP_FR to false,
            FLIP_FL to false,
            (listOf(dD) + FLIP_FR + listOf(dDInv)) to false,
            (listOf(dDInv) + FLIP_FR + listOf(dD)) to false,
            (listOf(dUInv) + FLIP_FR + listOf(dU)) to false,
            (listOf(dU) + FLIP_FR + listOf(dUInv)) to false,
            (listOf(CubeMove.R, CubeMove.U) + ollParity + listOf(CubeMove.U_PRIME, CubeMove.R_PRIME)) to true
        )

        val refIdx = when {
            n % 2 == 1 -> (n - 2) / 2
            depth == 1 -> 1
            else -> -1
        }
        val fl = edges[EDGE_FL]
        val fr = edges[EDGE_FR]

        fun signature(st: CubeState): String = buildString(12) {
            for (edge in arrayOf(fl, fr)) {
                val pLo = edgeOrientationAt(st, edge, lo)
                append(pLo.first.faceChar); append(pLo.second.faceChar)
                if (refIdx >= 0) {
                    val pRef = edgeOrientationAt(st, edge, refIdx)
                    append(pRef.first.faceChar); append(pRef.second.faceChar)
                }
                val pHi = edgeOrientationAt(st, edge, hi)
                append(pHi.first.faceChar); append(pHi.second.faceChar)
            }
        }

        data class Node(val state: CubeState, val moves: List<CubeMove>, val qtm: Int, val usedParity: Boolean)
        val pq = java.util.PriorityQueue<Node>(compareBy { it.qtm })
        val bestCost = HashMap<String, Int>(512)
        val startSig = signature(stPrep)
        pq.add(Node(stPrep, emptyList(), 0, false))
        bestCost[startSig] = 0

        var explored = 0
        while (pq.isNotEmpty() && explored++ < 4000) {
            val node = pq.poll()!!
            val nodeSig = signature(node.state)
            if (node.qtm > (bestCost[nodeSig] ?: Int.MAX_VALUE)) continue
            if (isOrbitPaired(node.state, fl, n, depth) && isOrbitPaired(node.state, fr, n, depth)) {
                return (prep + node.moves) to node.usedParity
            }
            for ((macro, isParity) in l2eMacros) {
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

    // ---- Stage 3: Virtual 3×3 Solve (+ 6×6 Full-Edge OLL / PLL Parity) ----

    private fun toVirtual3x3FaceletString(state: CubeState): String {
        val n = state.size
        val m = n - 1
        val mid = n / 2
        val sampleEdge = if (n % 2 == 1) mid else 1
        val colorToFaceChar = CubeFace.entries.associate { f -> state.get(f, 1, 1) to f.shortCode[0] }
        return buildString(54) {
            for (f in CubeFace.entries) {
                for (r in 0 until 3) {
                    for (c in 0 until 3) {
                        val sr = when (r) { 0 -> 0; 1 -> sampleEdge; else -> m }
                        val sc = when (c) { 0 -> 0; 1 -> sampleEdge; else -> m }
                        append(colorToFaceChar[state.get(f, sr, sc)] ?: 'U')
                    }
                }
            }
        }
    }

    private fun solveVirtual3x3(state: CubeState, tables: SizeTables): Pair<List<CubeMove>, Boolean>? {
        val n = tables.n
        val out = ArrayList<CubeMove>(48)
        var cur = state
        var hadParity = false

        val fullOllParity = if (n == 6) {
            CubeMove.parseSequence("3Rw2 B2 U2 3Lw U2 3Rw' U2 3Rw U2 F2 3Rw F2 3Lw' B2 3Rw2")
        } else emptyList()
        val fullPllParity = if (n == 6) {
            CubeMove.parseSequence("2R2 3R2 U2 2R2 3R2 3Uw2 2R2 3R2 3Uw2")
        } else emptyList()

        repeat(3) {
            if (cur.isSolved()) return out to hadParity
            val facelets = toVirtual3x3FaceletString(cur)
            when (val res = StandardCubeSolver.solveFaceletsCandidates(facelets, maxCandidates = 24, budgetMs = 70L)) {
                StandardCubeSolver.MultiRawResult.AlreadySolved -> return out to hadParity
                is StandardCubeSolver.MultiRawResult.Success -> {
                    val bestM = res.candidates.minByOrNull { qtmCost(simplifyParallelMoves(it)) } ?: return null
                    out.addAll(bestM)
                    cur = cur.applyMoves(bestM)
                    return if (cur.isSolved()) out to hadParity else null
                }
                is StandardCubeSolver.MultiRawResult.Error -> when {
                    n == 6 && res.code == 3 -> {
                        hadParity = true
                        out.addAll(fullOllParity)
                        cur = cur.applyMoves(fullOllParity)
                    }
                    n == 6 && res.code == 6 -> {
                        hadParity = true
                        out.addAll(fullPllParity)
                        cur = cur.applyMoves(fullPllParity)
                    }
                    else -> return null
                }
            }
        }
        return if (cur.isSolved()) out to hadParity else null
    }

    // ---- Parallel-Axis Commuting Move Simplifier & Cross-Stage Cancellation ----

    private fun simplifyParallelMoves(moves: List<CubeMove>): List<CubeMove> {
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
            if (m.layer == MoveLayer.WIDE || m.layer == MoveLayer.WIDE_3) {
                flushRun()
                if (simplified.isNotEmpty()) {
                    val prev = simplified.last()
                    if (prev.face == m.face && prev.layer == m.layer) {
                        val sum = (((prev.quarterTurns + m.quarterTurns) % 4) + 4) % 4
                        simplified.removeAt(simplified.lastIndex)
                        if (sum != 0) {
                            simplified.add(CubeMove.of(m.face, m.layer, if (sum == 3) -1 else sum))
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
        return simplified
    }

    private fun crossStageCancel(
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
                        left.addAll(CubeMove.of(a.face, a.layer, if (sum == 3) -1 else sum).expandToQuarterTurns())
                    }
                } else break
            }
        }
        cancelBoundary(s1, s2)
        cancelBoundary(s2, s3)
        return Triple(s1, s2, s3)
    }
}
