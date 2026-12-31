package com.kubodrift.app

import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubeSolver
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.cube.SolveResult
import com.kubodrift.app.cube.StandardCubeSolver
import com.kubodrift.app.data.MoveMetric
import com.kubodrift.app.shapemod.ShapeModSolver
import com.kubodrift.app.shapemod.SuperCube3x3State
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MoveMetricAndParallelSolverTest {

    @Test
    fun parallel3x3HtmSolvesWithinGodsNumberRange() {
        StandardCubeSolver.warmup()
        val count = 30
        var totalHtm = 0
        var maxHtm = 0
        var totalMs = 0L

        for (trial in 0 until count) {
            val scramble = CubeState.randomQuarterTurnScramble(length = 28, size = 3, random = Random(9100 + trial))
            val scrambled = CubeState.SOLVED.applyMoves(scramble)
            val t0 = System.nanoTime()
            val res = StandardCubeSolver.solve(scrambled, optimizeQtm = false)
            val ms = (System.nanoTime() - t0) / 1_000_000L
            assertTrue("Trial $trial failed: $res", res is StandardCubeSolver.RawResult.Success)
            val moves = (res as StandardCubeSolver.RawResult.Success).moves
            assertEquals("Trial $trial did not solve cube", CubeState.SOLVED, scrambled.applyMoves(moves))
            totalHtm += moves.size
            if (moves.size > maxHtm) maxHtm = moves.size
            totalMs += ms
        }

        val avgHtm = totalHtm.toDouble() / count
        val avgMs = totalMs.toDouble() / count
        println("Parallel 3x3 HTM ($count scrambles): avg=${"%.2f".format(avgHtm)}, max=$maxHtm, avg=${"%.1f".format(avgMs)}ms")
        assertTrue("Expected avg HTM <= 19.5, got $avgHtm", avgHtm <= 19.5)
        assertTrue("Expected max HTM <= 21, got $maxHtm", maxHtm <= 21)
    }

    @Test
    fun parallel3x3QtmModeProducesValidQuarterTurnSolutions() = runBlocking {
        StandardCubeSolver.warmup()
        val count = 10
        var totalQtm = 0
        for (trial in 0 until count) {
            val scramble = CubeState.randomQuarterTurnScramble(length = 26, size = 3, random = Random(9200 + trial))
            val scrambled = CubeState.SOLVED.applyMoves(scramble)
            val res = CubeSolver.solve(scrambled, MoveMetric.QTM)
            assertTrue("QTM trial $trial failed: $res", res is SolveResult.Success)
            val ok = res as SolveResult.Success
            assertTrue("QTM moves must all be 90°", ok.moves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertEquals("QTM trial $trial did not solve", CubeState.SOLVED, scrambled.applyMoves(ok.moves))
            totalQtm += ok.moves.size
        }
        println("Parallel 3x3 QTM ($count scrambles): avg=${"%.2f".format(totalQtm.toDouble() / count)}")
    }

    @Test
    fun formatForMetricPreservesStagesAndSolutionEquivalence() = runBlocking {
        StandardCubeSolver.warmup()
        ShapeModSolver.warmup()

        // 2x2
        val s2 = CubeState.solved(2).applyMoves(CubeState.randomQuarterTurnScramble(length = 16, size = 2, random = Random(9301)))
        val r2H = CubeSolver.solve(s2, MoveMetric.HTM) as SolveResult.Success
        val r2Q = CubeSolver.solve(s2, MoveMetric.QTM) as SolveResult.Success
        assertTrue(s2.applyMoves(r2H.moves).isSolved())
        assertTrue(s2.applyMoves(r2Q.moves).isSolved())
        assertTrue(r2Q.moves.all { it.quarterTurns != 2 })
        assertTrue(r2H.moves.size <= r2Q.moves.size)

        // 4x4 with stages
        val s4 = CubeState.solved(4).applyMoves(CubeState.randomQuarterTurnScramble(length = 24, size = 4, random = Random(9304)))
        val r4H = CubeSolver.solve(s4, MoveMetric.HTM) as SolveResult.Success
        assertTrue(s4.applyMoves(r4H.moves).isSolved())
        assertStageBoundsValid(r4H.moves.size, r4H.stages)
        val (r4QMoves, r4QStages) = CubeMove.formatForMetric(r4H.moves, r4H.stages, MoveMetric.QTM)
        assertTrue(s4.applyMoves(r4QMoves).isSolved())
        assertTrue(r4QMoves.all { it.quarterTurns != 2 })
        assertStageBoundsValid(r4QMoves.size, r4QStages)
        assertTrue(r4H.moves.size <= r4QMoves.size)

        // Mirror Cube & Mastermorphix with SuperCube3x3State
        val sShape = SuperCube3x3State.SOLVED.applyMoves(CubeState.randomQuarterTurnScramble(length = 22, size = 3, random = Random(9305)))
        val rMir = ShapeModSolver.solveMirrorCube(sShape) as SolveResult.Success
        val (mirH, mirHSt) = CubeMove.formatForMetric(rMir.moves, rMir.stages, MoveMetric.HTM)
        val (mirQ, mirQSt) = CubeMove.formatForMetric(rMir.moves, rMir.stages, MoveMetric.QTM)
        assertEquals(SuperCube3x3State.SOLVED.toCubeState(), sShape.applyMoves(mirH).toCubeState())
        assertEquals(SuperCube3x3State.SOLVED.toCubeState(), sShape.applyMoves(mirQ).toCubeState())
        assertStageBoundsValid(mirH.size, mirHSt)
        assertStageBoundsValid(mirQ.size, mirQSt)
        assertTrue(mirH.size <= mirQ.size)

        val rMm = ShapeModSolver.solveMastermorphix(sShape) as SolveResult.Success
        val (mmH, mmHSt) = CubeMove.formatForMetric(rMm.moves, rMm.stages, MoveMetric.HTM)
        val (mmQ, mmQSt) = CubeMove.formatForMetric(rMm.moves, rMm.stages, MoveMetric.QTM)
        assertTrue(sShape.applyMoves(mmH).isMastermorphixSolved())
        assertTrue(sShape.applyMoves(mmQ).isMastermorphixSolved())
        assertStageBoundsValid(mmH.size, mmHSt)
        assertStageBoundsValid(mmQ.size, mmQSt)
        assertTrue(mmH.size <= mmQ.size)
    }

    @Test
    fun topFacePreferenceScopeMatchesWhiteYellowPuzzles() {
        for (p in listOf(
            PuzzleType.CUBE_2, PuzzleType.CUBE_3, PuzzleType.CUBE_4,
            PuzzleType.CUBE_5, PuzzleType.CUBE_6, PuzzleType.CUBE_7,
            PuzzleType.SKEWB, PuzzleType.SQUARE_1
        )) {
            assertTrue("$p should support top-face preference", p.supportsTopFacePreference)
        }
        for (p in listOf(
            PuzzleType.PYRAMINX, PuzzleType.MEGAMINX,
            PuzzleType.MIRROR_CUBE, PuzzleType.MASTERMORPHIX
        )) {
            assertFalse("$p should NOT support top-face preference", p.supportsTopFacePreference)
        }
    }

    private fun assertStageBoundsValid(totalMoves: Int, stages: List<com.kubodrift.app.cube.SolutionStage>) {
        var prevEnd = 0
        for (s in stages) {
            assertTrue("Stage start >= prevEnd", s.startStepIndex >= prevEnd)
            assertTrue("Stage non-empty", s.endStepIndexExclusive > s.startStepIndex)
            assertTrue("Stage within totalMoves", s.endStepIndexExclusive <= totalMoves)
            prevEnd = s.endStepIndexExclusive
        }
    }
}
