package com.kubodrift.app.shapemod

import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.cube.SolutionStage
import com.kubodrift.app.cube.SolveResult
import com.kubodrift.app.cube.StageKind
import com.kubodrift.app.cube.StandardCubeSolver

/**
 * High-efficiency pure-Kotlin offline solvers for 3x3 shape mods:
 * - Mirror Cube: collects up to 36 distinct short Kociemba trajectories across all 6 symmetry/inverse
 *   views and picks the true minimum Quarter-Turn Metric (QTM) solution.
 * - Mastermorphix:
 *   1. Precomputes an exact 2,048-state QTM-optimal Dijkstra table over ALL valid 6-center Supercube
 *      spin states using 24-orientation-conjugated pure-outer single-180, double-180 (16 QTM),
 *      adjacent (+90,-90) (14 QTM), opposite (+90,-90) (18 QTM), and 3-center (+90,+90,180) macros.
 *   2. Evaluates up to 56 diverse short 3x3 solutions jointly with the exact 2,048-state Supercube
 *      center table + cross-stage move cancellation to minimize total QTM!
 */
object ShapeModSolver {

    private val FACES = CubeFace.entries

    private fun qtmCost(moves: List<CubeMove>): Int {
        var total = 0
        for (m in moves) total += if (m.quarterTurns == 2) 2 else 1
        return total
    }

    private fun axisOf(face: CubeFace): Int = when (face) {
        CubeFace.U, CubeFace.D -> 0
        CubeFace.R, CubeFace.L -> 1
        CubeFace.F, CubeFace.B -> 2
    }

    // Conjugate any outer move by a proper cube rotation rotIdx
    private fun conjugateMove(move: CubeMove, rotIdx: Int): CubeMove {
        val m = SuperCube3x3State.ROT_INT[rotIdx]
        val (nx, ny, nz) = SuperCube3x3State.faceNormal(move.face)
        val rx = m[0] * nx + m[1] * ny + m[2] * nz
        val ry = m[3] * nx + m[4] * ny + m[5] * nz
        val rz = m[6] * nx + m[7] * ny + m[8] * nz
        val dstFace = FACES.first { SuperCube3x3State.faceNormal(it) == Triple(rx, ry, rz) }
        return CubeMove.of(dstFace, MoveLayer.OUTER, move.quarterTurns)
    }

    // Expands a sequence containing slice moves M'/M/M2/E/E'/E2 into pure outer {U,D,R,L,F,B} moves
    // by tracking the whole-cube frame orientation.
    private fun expandPureOuter(tokens: List<String>): List<CubeMove> {
        var frame = SuperCube3x3State.ROT_INT[0]
        val rotMul = SuperCube3x3State.ROT_INT
        fun matMul(a: IntArray, b: IntArray): IntArray = IntArray(9) { idx ->
            val r = idx / 3; val c = idx % 3
            a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
        }
        fun mapFace(f: CubeFace): CubeFace {
            val (nx, ny, nz) = SuperCube3x3State.faceNormal(f)
            val rx = frame[0] * nx + frame[1] * ny + frame[2] * nz
            val ry = frame[3] * nx + frame[4] * ny + frame[5] * nz
            val rz = frame[6] * nx + frame[7] * ny + frame[8] * nz
            return FACES.first { SuperCube3x3State.faceNormal(it) == Triple(rx, ry, rz) }
        }
        val out = ArrayList<CubeMove>(24)
        val rotR = rotMul[SuperCube3x3State.FACE_CW_ROT.getValue(CubeFace.R)]
        val rotL = rotMul[SuperCube3x3State.FACE_CW_ROT.getValue(CubeFace.L)]
        val rotU = rotMul[SuperCube3x3State.FACE_CW_ROT.getValue(CubeFace.U)]
        val rotD = rotMul[SuperCube3x3State.FACE_CW_ROT.getValue(CubeFace.D)]
        for (tok in tokens) {
            when (tok) {
                "M'" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.R), MoveLayer.OUTER, -1))
                    out.add(CubeMove.of(mapFace(CubeFace.L), MoveLayer.OUTER, 1))
                    frame = matMul(frame, rotL)
                }
                "M" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.R), MoveLayer.OUTER, 1))
                    out.add(CubeMove.of(mapFace(CubeFace.L), MoveLayer.OUTER, -1))
                    frame = matMul(frame, rotR)
                }
                "M2" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.R), MoveLayer.OUTER, 2))
                    out.add(CubeMove.of(mapFace(CubeFace.L), MoveLayer.OUTER, 2))
                    frame = matMul(matMul(frame, rotR), rotR)
                }
                "E" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.U), MoveLayer.OUTER, 1))
                    out.add(CubeMove.of(mapFace(CubeFace.D), MoveLayer.OUTER, -1))
                    frame = matMul(frame, rotU)
                }
                "E'" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.U), MoveLayer.OUTER, -1))
                    out.add(CubeMove.of(mapFace(CubeFace.D), MoveLayer.OUTER, 1))
                    frame = matMul(frame, rotD)
                }
                "E2" -> {
                    out.add(CubeMove.of(mapFace(CubeFace.U), MoveLayer.OUTER, 2))
                    out.add(CubeMove.of(mapFace(CubeFace.D), MoveLayer.OUTER, 2))
                    frame = matMul(matMul(frame, rotU), rotU)
                }
                else -> {
                    val mv = CubeMove.parseSequence(tok).single()
                    out.add(CubeMove.of(mapFace(mv.face), MoveLayer.OUTER, mv.quarterTurns))
                }
            }
        }
        return out
    }

    // ---- Exact 2,048-State QTM-Optimal Supercube Center-Spin Table ----

    private fun encodeCenterSpins(spins: IntArray): Int {
        var code = 0
        for (i in 0 until 6) code = code or ((spins[i] and 3) shl (i * 2))
        return code
    }

    private fun encodeCenterSpins(state: SuperCube3x3State): Int {
        var code = 0
        for (i in 0 until 6) {
            code = code or ((state.centerSpinOf(FACES[i]) and 3) shl (i * 2))
        }
        return code
    }

    private fun decodeCenterSpins(code: Int, out: IntArray) {
        for (i in 0 until 6) out[i] = (code ushr (i * 2)) and 3
    }

    private class SuperCenterMacro(
        val moves: List<CubeMove>,
        val deltaSpins: IntArray, // mod-4 spin added to each of the 6 centers
        val qtm: Int
    )

    private class SuperCenterTable(
        val macros: Array<SuperCenterMacro>,
        val dist: IntArray,       // size 4096 (2048 reachable even states)
        val parentMacro: IntArray // size 4096
    )

    private val SUPER_CENTER_TABLE: SuperCenterTable by lazy {
        val rawTemplates = listOf(
            // Single center 180° (14 QTM, both R-leading and U-leading for boundary cancellation!)
            CubeMove.parseSequence("R L U2 R' L' U R L U2 R' L' U"),
            CubeMove.parseSequence("U R L U2 R' L' U R L U2 R' L'"),
            CubeMove.parseSequence("R' L' U2 R L U' R' L' U2 R L U'"),
            // Adjacent (+90°, -90°) center pair (14 QTM, both M-leading and E-leading)
            expandPureOuter("M' U M E M' U' M E'".split(" ")),
            expandPureOuter("E M' U M E' M' U' M".split(" ")),
            // Adjacent (180°, 180°) two-center twist (16 QTM instead of 28 QTM!)
            expandPureOuter("M' U2 M E M' U2 M E'".split(" ")),
            expandPureOuter("E M' U2 M E' M' U2 M".split(" ")),
            // Opposite (+90°, -90°) center pair (18 QTM instead of 28 QTM!)
            expandPureOuter("M' U M E2 M' U' M E2".split(" ")),
            expandPureOuter("E2 M' U M E2 M' U' M".split(" ")),
            // Opposite (180°, 180°) two-center twists (tested & verified automatically)
            expandPureOuter("M' U2 M E2 M' U2 M E2".split(" ")),
            CubeMove.parseSequence("R L U2 D2 R' L' U D R L U2 D2 R' L' U D"),
            CubeMove.parseSequence("R L U2 D2 R' L' U D' R L U2 D2 R' L' U D'"),
            // 3-center (+90°, +90°, 180°) simultaneous twists (22 QTM instead of 28-42 QTM!)
            expandPureOuter("M' U M E M' U M E M' U2 M E2".split(" ")),
            expandPureOuter("M' U M E2 M' U M E M' U2 M E".split(" ")),
            expandPureOuter("M' U' M E M' U' M E M' U2 M E2".split(" "))
        )

        // Keep up to 2 shortest distinct-leading-axis macros per unique 6-center delta tuple!
        val bestByDeltaAndLead = LinkedHashMap<Int, SuperCenterMacro>(256)

        fun tryRegister(seqIn: List<CubeMove>) {
            val clean = simplifyParallelOuter(seqIn)
            if (clean.isEmpty()) return
            val after = SuperCube3x3State.SOLVED.applyMoves(clean)
            if (!after.toCubeState().isSolved()) return
            val deltas = IntArray(6) { i -> after.centerSpinOf(FACES[i]) }
            val deltaCode = encodeCenterSpins(deltas)
            if (deltaCode == 0) return
            val q = qtmCost(clean)
            val leadAxis = axisOf(clean.first().face)
            val key = (deltaCode shl 2) or leadAxis
            val prev = bestByDeltaAndLead[key]
            if (prev == null || q < prev.qtm) {
                bestByDeltaAndLead[key] = SuperCenterMacro(clean, deltas, q)
            }
        }

        for (tmpl in rawTemplates) {
            val inv = tmpl.asReversed().map { it.inverse() }
            for (ri in 0..23) {
                tryRegister(tmpl.map { conjugateMove(it, ri) })
                tryRegister(inv.map { conjugateMove(it, ri) })
            }
        }

        val macros = bestByDeltaAndLead.values.sortedBy { it.qtm }.toTypedArray()
        check(macros.isNotEmpty()) { "No verified Supercube center macros generated" }

        // Exact QTM-optimal bucketed Dijkstra over all 2,048 valid 6-center spin states
        val dist = IntArray(4096) { Int.MAX_VALUE }
        val parentMacro = IntArray(4096) { -1 }
        val maxBucket = 96
        val buckets = Array(maxBucket) { ArrayDeque<Int>() }
        dist[0] = 0
        buckets[0].add(0)
        var visited = 0

        val curSpins = IntArray(6)
        val prevSpins = IntArray(6)

        for (d in 0 until maxBucket) {
            val q = buckets[d]
            while (q.isNotEmpty()) {
                val sCode = q.removeFirst()
                if (dist[sCode] != d) continue
                visited++
                decodeCenterSpins(sCode, curSpins)
                for (mi in macros.indices) {
                    val m = macros[mi]
                    // If P --macro--> S, then S[i] = (P[i] + delta[i]) mod 4 => P[i] = (S[i] - delta[i]) mod 4
                    for (i in 0 until 6) {
                        prevSpins[i] = (curSpins[i] + 4 - m.deltaSpins[i]) and 3
                    }
                    val pCode = encodeCenterSpins(prevSpins)
                    val nd = d + m.qtm
                    if (nd < dist[pCode] && nd < maxBucket) {
                        dist[pCode] = nd
                        parentMacro[pCode] = mi
                        buckets[nd].add(pCode)
                    }
                }
            }
            if (visited == 2048) break
        }
        check(visited == 2048) { "Expected 2048 reachable Supercube center states, visited $visited" }
        SuperCenterTable(macros, dist, parentMacro)
    }

    private fun solveCenterSpinsOptimal(startCode: Int): List<CubeMove> {
        if (startCode == 0) return emptyList()
        val table = SUPER_CENTER_TABLE
        val out = ArrayList<CubeMove>(36)
        val spins = IntArray(6)
        var code = startCode
        var guard = 0
        while (code != 0 && guard++ < 16) {
            val mi = table.parentMacro[code]
            check(mi >= 0) { "Unreachable Supercube center spin code=$code" }
            val m = table.macros[mi]
            out.addAll(m.moves)
            decodeCenterSpins(code, spins)
            for (i in 0 until 6) spins[i] = (spins[i] + m.deltaSpins[i]) and 3
            code = encodeCenterSpins(spins)
        }
        return out
    }

    fun warmup() {
        SUPER_CENTER_TABLE.macros.size
    }

    // ---- Mirror Cube (True Multi-Trajectory QTM Optimizer) ----

    fun solveMirrorCube(state: SuperCube3x3State): SolveResult {
        if (state.isMirrorSolved()) return SolveResult.AlreadySolved
        val t0 = System.nanoTime()
        val facelets = state.toCubeState().toFaceletString()
        val candidates = when (val raw = StandardCubeSolver.solveFaceletsCandidates(facelets, maxCandidates = 100, budgetMs = 220L)) {
            StandardCubeSolver.MultiRawResult.AlreadySolved -> return SolveResult.AlreadySolved
            is StandardCubeSolver.MultiRawResult.Success -> raw.candidates
            is StandardCubeSolver.MultiRawResult.Error -> {
                return SolveResult.Error(raw.code, "三阶求解校验未通过 (code=${raw.code})")
            }
        }

        var bestQMoves: List<CubeMove>? = null
        for (htmMoves in candidates) {
            val qMoves = simplifyParallelOuter(htmMoves).flatMap { it.expandToQuarterTurns() }
            if (bestQMoves == null || qMoves.size < bestQMoves.size) {
                bestQMoves = qMoves
            }
        }
        val chosen = bestQMoves ?: return SolveResult.Error(7, "镜面魔方未找到可行解")
        if (!state.applyMoves(chosen).isMirrorSolved()) {
            return SolveResult.Error(7, "镜面魔方求解校验未通过")
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return SolveResult.Success(moves = chosen, elapsedMs = elapsedMs)
    }

    // ---- Mastermorphix (Joint Multi-Trajectory 3x3 + Exact 2,048-State Supercube Center Optimizer) ----

    private class MorphixBest(
        var s1Q: List<CubeMove>? = null,
        var s2Q: List<CubeMove>? = null,
        var total: Int = Int.MAX_VALUE,
        var sawOddCenterParity: Boolean = false
    )

    private fun evaluateMastermorphixCandidates(
        state: SuperCube3x3State,
        candidates: List<List<CubeMove>>,
        best: MorphixBest
    ) {
        val table = SUPER_CENTER_TABLE
        for (s1Htm in candidates) {
            val afterS1 = state.applyMoves(s1Htm)
            val spinCode = encodeCenterSpins(afterS1)
            if (table.dist[spinCode] == Int.MAX_VALUE) {
                best.sawOddCenterParity = true
                continue
            }
            val s2Htm = solveCenterSpinsOptimal(spinCode)
            val s1Raw = simplifyParallelOuter(s1Htm)
            val s2Raw = simplifyParallelOuter(s2Htm)
            val combinedRaw = simplifyParallelOuter(s1Raw + s2Raw)
            val combinedQ = combinedRaw.flatMap { it.expandToQuarterTurns() }
            if (combinedQ.size >= best.total) continue

            // Also keep accurate stage split reflecting boundary cancellation
            val s1Q = s1Raw.flatMap { it.expandToQuarterTurns() }.toMutableList()
            val s2Q = s2Raw.flatMap { it.expandToQuarterTurns() }.toMutableList()
            while (s1Q.isNotEmpty() && s2Q.isNotEmpty() && s1Q.last().face == s2Q.first().face) {
                val a = s1Q.removeAt(s1Q.lastIndex)
                val b = s2Q.removeAt(0)
                val sum = (((a.quarterTurns + b.quarterTurns) % 4) + 4) % 4
                if (sum != 0) {
                    s1Q.addAll(CubeMove.of(a.face, MoveLayer.OUTER, if (sum == 3) -1 else sum).expandToQuarterTurns())
                }
            }
            if (combinedQ.size < s1Q.size + s2Q.size) {
                // Opposite-face commuting cancellation occurred across the boundary
                best.total = combinedQ.size
                best.s1Q = combinedQ
                best.s2Q = emptyList()
            } else {
                best.total = s1Q.size + s2Q.size
                best.s1Q = s1Q
                best.s2Q = s2Q
            }
            if (spinCode == 0 && best.total <= 22) break
        }
    }

    fun solveMastermorphix(state: SuperCube3x3State): SolveResult {
        if (state.isMastermorphixSolved()) return SolveResult.AlreadySolved
        val t0 = System.nanoTime()

        // Validate center spin parity upfront if 3x3 facelets are already solved
        val cube = state.toCubeState()
        if (cube.isSolved()) {
            val oddSum = FACES.sumOf { state.centerSpinOf(it) }
            if (oddSum % 2 != 0) {
                return SolveResult.Error(6, "中心块总朝向奇偶性非法，请核对中心旋转状态")
            }
            val cMoves = simplifyParallelOuter(solveCenterSpinsOptimal(encodeCenterSpins(state)))
                .flatMap { it.expandToQuarterTurns() }
            if (!state.applyMoves(cMoves).isMastermorphixSolved()) {
                return SolveResult.Error(7, "魔粽中心朝向校验未通过")
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            return if (cMoves.isEmpty()) SolveResult.AlreadySolved
            else SolveResult.Success(
                moves = cMoves,
                elapsedMs = elapsedMs,
                stages = listOf(SolutionStage("中心对齐", 0, cMoves.size, StageKind.CENTERS))
            )
        }

        // Primary: True Supercube Two-Phase Kociemba (solves pieces + all 6 center spins together!)
        when (val sc = StandardCubeSolver.solveSupercube(
            facelets = cube.toFaceletString(),
            centerSpins = state.centerSpins(),
            targetQtm = 26,
            goodBudgetMs = 200L,
            fallbackBudgetMs = 650L
        )) {
            StandardCubeSolver.RawResult.AlreadySolved -> return SolveResult.AlreadySolved
            is StandardCubeSolver.RawResult.Success -> {
                val qMoves = simplifyParallelOuter(sc.moves).flatMap { it.expandToQuarterTurns() }
                if (state.applyMoves(qMoves).isMastermorphixSolved()) {
                    val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                    return if (qMoves.isEmpty()) SolveResult.AlreadySolved
                    else SolveResult.Success(
                        moves = qMoves,
                        elapsedMs = elapsedMs,
                        stages = listOf(SolutionStage("魔粽复原", 0, qMoves.size, StageKind.REDUCED))
                    )
                }
            }
            is StandardCubeSolver.RawResult.Error -> when (sc.code) {
                6 -> return SolveResult.Error(6, "中心块总朝向奇偶性非法，请核对中心旋转状态")
                in 1..5 -> return SolveResult.Error(sc.code, "三阶求解校验未通过 (code=${sc.code})")
                // code 7/8 falls through to multi-candidate + center-table backup below
            }
        }

        val best = MorphixBest()

        // Step A: Wide candidate pool on raw state (rare fallback only)
        val candidates = when (val raw = StandardCubeSolver.solveFaceletsCandidates(
            cube.toFaceletString(),
            maxCandidates = 80,
            budgetMs = 120L
        )) {
            StandardCubeSolver.MultiRawResult.AlreadySolved -> listOf(emptyList())
            is StandardCubeSolver.MultiRawResult.Success -> raw.candidates
            is StandardCubeSolver.MultiRawResult.Error -> {
                return SolveResult.Error(raw.code, "三阶求解校验未通过 (code=${raw.code})")
            }
        }
        evaluateMastermorphixCandidates(state, candidates, best)

        // Step B: Probe 1-move quarter-turn prefixes only if fallback solution is still long (> 44 QTM)
        if (best.total > 44) {
            val cwPrefixes = listOf(CubeMove.U, CubeMove.R, CubeMove.F, CubeMove.D, CubeMove.L, CubeMove.B)
            for (p in cwPrefixes) {
                if (best.total <= 26) break
                val prefState = state.applyMove(p)
                val sub = StandardCubeSolver.solveFaceletsCandidates(
                    prefState.toCubeState().toFaceletString(),
                    maxCandidates = 44,
                    budgetMs = 32L
                )
                if (sub is StandardCubeSolver.MultiRawResult.Success) {
                    evaluateMastermorphixCandidates(state, sub.candidates.map { listOf(p) + it }, best)
                }
            }
        }
        if (best.total > 44) {
            val ccwPrefixes = listOf(
                CubeMove.U_PRIME, CubeMove.R_PRIME, CubeMove.F_PRIME,
                CubeMove.D_PRIME, CubeMove.L_PRIME, CubeMove.B_PRIME
            )
            for (p in ccwPrefixes) {
                if (best.total <= 26) break
                val prefState = state.applyMove(p)
                val sub = StandardCubeSolver.solveFaceletsCandidates(
                    prefState.toCubeState().toFaceletString(),
                    maxCandidates = 44,
                    budgetMs = 32L
                )
                if (sub is StandardCubeSolver.MultiRawResult.Success) {
                    evaluateMastermorphixCandidates(state, sub.candidates.map { listOf(p) + it }, best)
                }
            }
        }

        val bestS1Q = best.s1Q
        val bestS2Q = best.s2Q
        if (bestS1Q == null || bestS2Q == null) {
            return if (best.sawOddCenterParity) {
                SolveResult.Error(6, "中心块总朝向奇偶性非法，请核对中心旋转状态")
            } else {
                SolveResult.Error(7, "魔粽求解未收敛，请重试")
            }
        }

        val allMoves = ArrayList<CubeMove>(bestS1Q.size + bestS2Q.size)
        val stages = ArrayList<SolutionStage>(2)
        if (bestS1Q.isNotEmpty()) {
            stages.add(SolutionStage("三阶复形", 0, bestS1Q.size, StageKind.REDUCED))
            allMoves.addAll(bestS1Q)
        }
        if (bestS2Q.isNotEmpty()) {
            stages.add(SolutionStage("中心对齐", allMoves.size, allMoves.size + bestS2Q.size, StageKind.CENTERS))
            allMoves.addAll(bestS2Q)
        }

        if (!state.applyMoves(allMoves).isMastermorphixSolved()) {
            return SolveResult.Error(7, "魔粽中心朝向校验未通过")
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        return if (allMoves.isEmpty()) SolveResult.AlreadySolved
        else SolveResult.Success(moves = allMoves, elapsedMs = elapsedMs, stages = stages)
    }

    /** Simplifies outer 3x3 moves including commuting opposite faces (U/D, R/L, F/B). */
    private fun simplifyParallelOuter(moves: List<CubeMove>): List<CubeMove> {
        val out = ArrayList<CubeMove>(moves.size)
        val axisCounts = LinkedHashMap<CubeFace, Int>()
        var curAxis = -1

        fun flush() {
            for ((face, rawSum) in axisCounts) {
                val sum = ((rawSum % 4) + 4) % 4
                if (sum != 0) {
                    val qt = when (sum) { 1 -> 1; 2 -> 2; else -> -1 }
                    out.add(CubeMove.of(face, MoveLayer.OUTER, qt))
                }
            }
            axisCounts.clear()
            curAxis = -1
        }

        for (m in moves) {
            val ax = axisOf(m.face)
            if (curAxis != -1 && ax != curAxis) flush()
            curAxis = ax
            axisCounts[m.face] = (axisCounts[m.face] ?: 0) + m.quarterTurns
        }
        flush()
        return out
    }
}
