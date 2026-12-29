package com.kubodrift.app

import com.kubodrift.app.cube.AlgorithmLibrary
import com.kubodrift.app.cube.BigCubeSolver
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubePatterns
import com.kubodrift.app.cube.CubeSolver
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.cube.PocketCubeSolver
import com.kubodrift.app.cube.ProfessorCubeSolver
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.cube.RevengeCubeSolver
import com.kubodrift.app.cube.SolveResult
import com.kubodrift.app.cube.StandardCubeSolver
import com.kubodrift.app.data.AppPreferences
import com.kubodrift.app.data.ScanColorProfile
import com.kubodrift.app.data.ScanTolerance
import com.kubodrift.app.data.SolveRecord
import com.kubodrift.app.data.TimerPenalty
import com.kubodrift.app.data.TimerStatsCalculator
import com.kubodrift.app.data.WcaScrambleGenerator
import com.kubodrift.app.gl.CubeRenderer
import com.kubodrift.app.gl.MegaminxMeshBuilder
import com.kubodrift.app.gl.PyraminxMeshBuilder
import com.kubodrift.app.gl.ShapeModMeshBuilder
import com.kubodrift.app.gl.Square1MeshBuilder
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.i18n.stringsFor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.megaminx.MegaminxSolveResult
import com.kubodrift.app.megaminx.MegaminxSolver
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.shapemod.ShapeModSolver
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1SolveResult
import com.kubodrift.app.square1.Square1Solver
import com.kubodrift.app.square1.Square1State
import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.pyraminx.PyraminxSolver
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.scanner.ColorClassifier
import com.kubodrift.app.scanner.LabColor
import com.kubodrift.app.skewb.SkewbAxis
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.skewb.SkewbSolver
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.ui.MainViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import kotlin.random.Random

class CubeStateAndSolverTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun initSolver() {
            StandardCubeSolver.warmup()
        }
    }

    @Test
    fun basicMoveOrdersAreExact() {
        for (face in CubeFace.entries) {
            val cw = CubeMove.entries.first { it.face == face && it.quarterTurns == 1 }
            val ccw = cw.inverse()
            val dbl = CubeMove.entries.first { it.face == face && it.quarterTurns == 2 }

            // 4 quarter turns == identity
            assertEquals("M^4 should solve for $cw", CubeState.SOLVED, CubeState.SOLVED.applyMoves(listOf(cw, cw, cw, cw)))
            // M * M' == identity
            assertEquals("M*M' should solve for $cw", CubeState.SOLVED, CubeState.SOLVED.applyMoves(listOf(cw, ccw)))
            // M2 * M2 == identity
            assertEquals("M2^2 should solve for $dbl", CubeState.SOLVED, CubeState.SOLVED.applyMoves(listOf(dbl, dbl)))
            // M * M == M2
            assertEquals("M^2 should equal M2 for $cw", CubeState.SOLVED.applyMove(dbl), CubeState.SOLVED.applyMoves(listOf(cw, cw)))
        }
    }

    @Test
    fun standardSolverHandlesSuperflipAndAlreadySolved() {
        assertEquals(StandardCubeSolver.RawResult.AlreadySolved, StandardCubeSolver.solve(CubeState.SOLVED))

        // Superflip: all 12 edges flipped in place (classic 20-move hard position)
        val superflipMoves = CubeMove.parseSequence(
            "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2"
        )
        val superflip = CubeState.SOLVED.applyMoves(superflipMoves)
        assertFalse(superflip.isSolved())

        val res = StandardCubeSolver.solve(superflip)
        assertTrue("Superflip failed: $res", res is StandardCubeSolver.RawResult.Success)
        val solMoves = (res as StandardCubeSolver.RawResult.Success).moves
        assertTrue("Superflip solution too long: ${solMoves.size}", solMoves.size in 1..24)
        assertTrue("Superflip solution did not solve", superflip.applyMoves(solMoves).isSolved())
    }

    @Test
    fun fiftyRandomScramblesSolveBackToSolved() {
        val random = Random(2026)
        var totalMoves = 0
        val t0 = System.nanoTime()
        repeat(50) { trial ->
            val (scrambled, _) = CubeState.randomScramble(25, random)
            assertFalse("Scrambled cube should not be solved on trial $trial", scrambled.isSolved())

            val res = StandardCubeSolver.solve(scrambled)
            assertTrue("Solver returned error on trial $trial: $res", res is StandardCubeSolver.RawResult.Success)

            val moves = (res as StandardCubeSolver.RawResult.Success).moves
            assertTrue("Solution should be 1..24 moves, got ${moves.size} on trial $trial", moves.size in 1..24)
            totalMoves += moves.size

            val solved = scrambled.applyMoves(moves)
            assertTrue("Applying solution failed to solve on trial $trial: $moves", solved.isSolved())
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("StandardCubeSolver 50x3x3: avg=${"%.2f".format(totalMoves / 50.0)} HTM moves, total=${elapsedMs}ms (${elapsedMs / 50}ms/solve)")
    }

    @Test
    fun invalidStatesReturnExpectedErrorCodes() {
        // Error 1: wrong sticker count
        val badCount = CubeState.SOLVED.withFacelet(0, CubeColor.R)
        assertEquals(StandardCubeSolver.RawResult.Error(1), StandardCubeSolver.solve(badCount))

        // Error 2: invalid edge piece (swap F1 and D1 -> creates impossible U-D and F-F edges)
        val badEdge = CubeState.SOLVED
            .withFacelet(CubeFace.F.offset + 1, CubeColor.D)
            .withFacelet(CubeFace.D.offset + 1, CubeColor.F)
        assertEquals(StandardCubeSolver.RawResult.Error(2), StandardCubeSolver.solve(badEdge))

        // Error 3: single flipped edge (swap U7 and F1)
        val flippedEdge = CubeState.SOLVED
            .withFacelet(CubeFace.U.offset + 7, CubeColor.F)
            .withFacelet(CubeFace.F.offset + 1, CubeColor.U)
        assertEquals(StandardCubeSolver.RawResult.Error(3), StandardCubeSolver.solve(flippedEdge))

        // Error 4: invalid corner piece (swap R0 and L2 so UR-front-top corner gets U/L/F impossible duplicate colors? swap F0 and B0)
        val badCorner = CubeState.SOLVED
            .withFacelet(CubeFace.F.offset + 0, CubeColor.B)
            .withFacelet(CubeFace.B.offset + 0, CubeColor.F)
        assertEquals(StandardCubeSolver.RawResult.Error(4), StandardCubeSolver.solve(badCorner))

        // Error 5: single twisted corner (cycle U8, R0, F2)
        val twistedCorner = CubeState.SOLVED
            .withFacelet(CubeFace.U.offset + 8, CubeColor.F)
            .withFacelet(CubeFace.F.offset + 2, CubeColor.R)
            .withFacelet(CubeFace.R.offset + 0, CubeColor.U)
        assertEquals(StandardCubeSolver.RawResult.Error(5), StandardCubeSolver.solve(twistedCorner))

        // Error 6: parity error (swap two adjacent edges UF and UL)
        val parity = CubeState.SOLVED
            .withFacelet(CubeFace.U.offset + 7, CubeColor.U)
            .withFacelet(CubeFace.F.offset + 1, CubeColor.L)
            .withFacelet(CubeFace.L.offset + 1, CubeColor.F)
        assertEquals(StandardCubeSolver.RawResult.Error(6), StandardCubeSolver.solve(parity))

        // Ensure Chinese translations exist
        for (code in 1..8) {
            assertTrue(CubeSolver.translateError(code).isNotBlank())
        }
    }

    @Test
    fun scanRotationToCanonicalMapsAllSixFacesAccurately() {
        val (scrambled, _) = CubeState.randomScramble(20, Random(99))
        assertEquals(
            listOf(CubeFace.U, CubeFace.R, CubeFace.D, CubeFace.L, CubeFace.B, CubeFace.F),
            CubeFace.SCAN_ORDER
        )

        val reconstructed = Array(54) { CubeColor.U }
        for (face in CubeFace.SCAN_ORDER) {
            val canonical = scrambled.getFace(face)
            // Inverse of scanRotationToCanonicalDeg produces the physical camera view
            val captured = when (face.scanRotationToCanonicalDeg) {
                0 -> canonical
                90 -> List(9) { idx -> val r = idx / 3; val c = idx % 3; canonical[c * 3 + (2 - r)] }
                180 -> List(9) { idx -> canonical[8 - idx] }
                270 -> List(9) { idx -> val r = idx / 3; val c = idx % 3; canonical[(2 - c) * 3 + r] }
                else -> canonical
            }
            val backToCanonical = face.toCanonicalGrid(captured)
            assertEquals("Round-trip failed for face $face", canonical, backToCanonical)
            for (i in 0 until 9) {
                reconstructed[face.offset + i] = backToCanonical[i]
            }
        }
        assertEquals(scrambled, CubeState(reconstructed.toList()))
    }

    @Test
    fun manualNetDisplayMappingPreservesAllAdjacentFolds() {
        for (face in CubeFace.entries) {
            val mapped = (0 until 3).flatMap { r ->
                (0 until 3).map { c -> face.netDisplayToCanonicalLocal(r, c) }
            }
            assertEquals("Net mapping must be a bijection for $face", (0..8).toSet(), mapped.toSet())
            assertEquals("Center must stay locked at 4 for $face", 4, face.netDisplayToCanonicalLocal(1, 1))
        }

        // Verify corner indices touching U in the cross net: B on top, L/U/R/D across, F on bottom
        assertEquals(CubeFace.U.offset + 0, CubeFace.U.offset + CubeFace.U.netDisplayToCanonicalLocal(0, 0))
        assertEquals(CubeFace.B.offset + 2, CubeFace.B.offset + CubeFace.B.netDisplayToCanonicalLocal(2, 0))
        assertEquals(CubeFace.L.offset + 0, CubeFace.L.offset + CubeFace.L.netDisplayToCanonicalLocal(0, 2))

        assertEquals(CubeFace.U.offset + 2, CubeFace.U.offset + CubeFace.U.netDisplayToCanonicalLocal(0, 2))
        assertEquals(CubeFace.B.offset + 0, CubeFace.B.offset + CubeFace.B.netDisplayToCanonicalLocal(2, 2))
        assertEquals(CubeFace.R.offset + 2, CubeFace.R.offset + CubeFace.R.netDisplayToCanonicalLocal(0, 0))

        assertEquals(CubeFace.U.offset + 6, CubeFace.U.offset + CubeFace.U.netDisplayToCanonicalLocal(2, 0))
        assertEquals(CubeFace.F.offset + 0, CubeFace.F.offset + CubeFace.F.netDisplayToCanonicalLocal(0, 0))
        assertEquals(CubeFace.L.offset + 2, CubeFace.L.offset + CubeFace.L.netDisplayToCanonicalLocal(2, 2))

        assertEquals(CubeFace.U.offset + 8, CubeFace.U.offset + CubeFace.U.netDisplayToCanonicalLocal(2, 2))
        assertEquals(CubeFace.F.offset + 2, CubeFace.F.offset + CubeFace.F.netDisplayToCanonicalLocal(0, 2))
        assertEquals(CubeFace.R.offset + 0, CubeFace.R.offset + CubeFace.R.netDisplayToCanonicalLocal(2, 0))

        // D sits right of R: top-left corner of D touches top-right corner of R (R8, B6, D8)
        assertEquals(CubeFace.R.offset + 8, CubeFace.R.offset + CubeFace.R.netDisplayToCanonicalLocal(0, 2))
        assertEquals(CubeFace.D.offset + 8, CubeFace.D.offset + CubeFace.D.netDisplayToCanonicalLocal(0, 0))
    }

    @Test
    fun expandedSolutionUsesOnlyQuarterTurnsAndSolvesCube() {
        val random = Random(777)
        repeat(25) { trial ->
            val (scrambled, _) = CubeState.randomScramble(20, random)
            val res = StandardCubeSolver.solve(scrambled)
            assertTrue("Solver failed on trial $trial: $res", res is StandardCubeSolver.RawResult.Success)
            val rawMoves = (res as StandardCubeSolver.RawResult.Success).moves
            val expanded = rawMoves.flatMap { it.expandToQuarterTurns() }
            assertTrue("Expected only 90° moves on trial $trial", expanded.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertTrue("Expanded sequence failed to solve on trial $trial: $rawMoves", scrambled.applyMoves(expanded).isSolved())
        }
    }

    @Test
    fun pocketCubeBasicOrdersAndFiftyScramblesSolveInAtMost14QuarterTurns() {
        val solved2 = CubeState.solved(2)
        for (face in CubeFace.entries) {
            val cw = CubeMove.of(face, MoveLayer.OUTER, 1)
            val ccw = cw.inverse()
            assertEquals(solved2, solved2.applyMoves(listOf(cw, cw, cw, cw)))
            assertEquals(solved2, solved2.applyMoves(listOf(cw, ccw)))
        }

        // Also test a whole-cube rotation case where DBL has moved
        val rotatedScramble = solved2.applyMoves(CubeMove.parseSequence("D B L R U' F R2 D'"))
        val rotResult = PocketCubeSolver.solve(rotatedScramble)
        assertTrue("Rotated 2x2 failed: $rotResult", rotResult is SolveResult.Success)
        val rotMoves = (rotResult as SolveResult.Success).moves
        assertTrue("Rotated 2x2 moves should be <= 14 QTM, got ${rotMoves.size}", rotMoves.size in 1..14)
        assertTrue(rotMoves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
        assertTrue(rotatedScramble.applyMoves(rotMoves).isSolved())

        val random = Random(2222)
        repeat(50) { trial ->
            val (scrambled, _) = CubeState.randomScramble(length = 16, random = random, size = 2)
            if (scrambled.isSolved()) return@repeat
            val res = PocketCubeSolver.solve(scrambled)
            assertTrue("2x2 solve failed on trial $trial: $res", res is SolveResult.Success)
            val moves = (res as SolveResult.Success).moves
            assertTrue("2x2 solution on trial $trial exceeded 14 QTM: ${moves.size}", moves.size in 1..14)
            assertTrue("2x2 moves must be pure 90° on trial $trial", moves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertTrue("2x2 solution failed to solve on trial $trial", scrambled.applyMoves(moves).isSolved())
        }

        // Invalid 2x2: bad sticker count
        val badCount = solved2.withFacelet(0, CubeColor.R)
        assertTrue(PocketCubeSolver.solve(badCount) is SolveResult.Error)

        // Invalid 2x2: single twisted corner (twist URF)
        val twisted = solved2
            .withFacelet(CubeFace.U.offset(2) + 3, CubeColor.F)
            .withFacelet(CubeFace.F.offset(2) + 1, CubeColor.R)
            .withFacelet(CubeFace.R.offset(2) + 0, CubeColor.U)
        val twistRes = PocketCubeSolver.solve(twisted)
        assertTrue("Twisted 2x2 should error, got $twistRes", twistRes is SolveResult.Error)
        assertEquals(5, (twistRes as SolveResult.Error).code)
    }

    @Test
    fun revengeCubeMoveOrdersWideInnerAndThirtyScramblesSolve() {
        val solved4 = CubeState.solved(4)
        for (layer in MoveLayer.entries) {
            for (face in CubeFace.entries) {
                val cw = CubeMove.of(face, layer, 1)
                val ccw = cw.inverse()
                val dbl = CubeMove.of(face, layer, 2)
                assertEquals("M^4 failed for $cw", solved4, solved4.applyMoves(listOf(cw, cw, cw, cw)))
                assertEquals("M*M' failed for $cw", solved4, solved4.applyMoves(listOf(cw, ccw)))
                assertEquals("M^2 != M2 for $cw", solved4.applyMove(dbl), solved4.applyMoves(listOf(cw, cw)))
            }
        }

        // Check net display bijection for 2x2 and 4x4
        for (size in listOf(2, 4)) {
            for (face in CubeFace.entries) {
                val mapped = (0 until size).flatMap { r ->
                    (0 until size).map { c -> face.netDisplayToCanonicalLocal(r, c, size) }
                }
                assertEquals("Net bijection failed for ${size}x${size} $face", (0 until size * size).toSet(), mapped.toSet())
            }
        }

        // Explicit OLL parity case
        val ollParityMoves = CubeMove.parseSequence("Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2")
        val ollState = solved4.applyMoves(ollParityMoves)
        val ollRes = RevengeCubeSolver.solve(ollState)
        assertTrue("4x4 OLL parity failed: $ollRes", ollRes is SolveResult.Success)
        assertTrue("4x4 OLL parity solution did not solve", ollState.applyMoves((ollRes as SolveResult.Success).moves).isSolved())

        // Explicit PLL parity case
        val pllParityMoves = CubeMove.parseSequence("2R2 U2 2R2 Uw2 2R2 Uw2")
        val pllState = solved4.applyMoves(pllParityMoves)
        val pllRes = RevengeCubeSolver.solve(pllState)
        assertTrue("4x4 PLL parity failed: $pllRes", pllRes is SolveResult.Success)
        assertTrue("4x4 PLL parity solution did not solve", pllState.applyMoves((pllRes as SolveResult.Success).moves).isSolved())

        // 30 random 40-move scrambles including wide/inner turns
        val random = Random(4444)
        var totalMoves4 = 0
        var totalObtm4 = 0
        var totalC4 = 0; var totalE4 = 0; var total34 = 0
        var solvedCount4 = 0
        var ollParity4 = 0
        val t04 = System.nanoTime()
        repeat(30) { trial ->
            val (scrambled, _) = CubeState.randomScramble(length = 40, random = random, size = 4)
            if (scrambled.isSolved()) return@repeat
            val res = RevengeCubeSolver.solve(scrambled)
            assertTrue("4x4 solve failed on trial $trial: $res", res is SolveResult.Success)
            val success = res as SolveResult.Success
            val moves = success.moves
            totalMoves4 += moves.size
            var obtm = 0
            var mi = 0
            while (mi < moves.size) {
                if (mi + 1 < moves.size && moves[mi] == moves[mi + 1]) { obtm++; mi += 2 } else { obtm++; mi++ }
            }
            totalObtm4 += obtm
            for (st in success.stages) {
                val len = st.endStepIndexExclusive - st.startStepIndex
                when (st.kind) {
                    com.kubodrift.app.cube.StageKind.CENTERS -> totalC4 += len
                    com.kubodrift.app.cube.StageKind.EDGES -> totalE4 += len
                    else -> {
                        total34 += len
                        if (st.kind == com.kubodrift.app.cube.StageKind.REDUCED_PARITY) ollParity4++
                    }
                }
            }
            solvedCount4++
            assertTrue("4x4 moves must be pure 90° on trial $trial", moves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertTrue("4x4 solution failed to solve on trial $trial", scrambled.applyMoves(moves).isSolved())
            // Verify contiguous stage ranges covering 0..moves.size
            assertTrue("4x4 stages should not be empty on trial $trial", success.stages.isNotEmpty())
            assertEquals("First stage must start at 0 on trial $trial", 0, success.stages.first().startStepIndex)
            assertEquals("Last stage must end at moves.size on trial $trial", moves.size, success.stages.last().endStepIndexExclusive)
            for (si in success.stages.indices) {
                val st = success.stages[si]
                assertTrue("Stage title blank on trial $trial", st.title.isNotBlank())
                assertTrue("Stage range invalid on trial $trial: $st", st.endStepIndexExclusive > st.startStepIndex)
                if (si > 0) {
                    assertEquals(
                        "Stage ranges must be contiguous on trial $trial",
                        success.stages[si - 1].endStepIndexExclusive,
                        st.startStepIndex
                    )
                }
            }
        }
        val elapsed4Ms = (System.nanoTime() - t04) / 1_000_000L
        val denom4 = solvedCount4.coerceAtLeast(1)
        val avg4 = totalMoves4.toDouble() / denom4
        println(
            "RevengeCubeSolver ${solvedCount4}x4x4: avg=${"%.1f".format(avg4)} QTM (${"%.1f".format(totalObtm4.toDouble() / denom4)} OBTM) " +
                "[C=${"%.1f".format(totalC4.toDouble() / denom4)}, E=${"%.1f".format(totalE4.toDouble() / denom4)}, 3x3=${"%.1f".format(total34.toDouble() / denom4)}, parity=$ollParity4/$denom4], " +
                "total=${elapsed4Ms}ms (${elapsed4Ms / denom4}ms/solve)"
        )
        assertTrue("4x4 avg QTM ($avg4) should be <= 108.0", avg4 <= 108.0)

        // Invalid 4x4: wrong color count
        assertTrue(RevengeCubeSolver.solve(solved4.withFacelet(0, CubeColor.R)) is SolveResult.Error)

        // Invalid 4x4: duplicate/impossible wing (swap two stickers on UF dedge to create white-white wing)
        val badWing = solved4
            .withFacelet(CubeFace.U.offset(4) + 3 * 4 + 1, CubeColor.F)
            .withFacelet(CubeFace.F.offset(4) + 0 * 4 + 1, CubeColor.U)
        val badWingRes = RevengeCubeSolver.solve(badWing)
        assertTrue("Invalid 4x4 wing should error, got $badWingRes", badWingRes is SolveResult.Error)
    }

    @Test
    fun centerlessScanOrderRoundTripAndRotated4x4OrientationSolve() {
        // Verify scan order selection
        assertEquals(CubeFace.SCAN_ORDER, CubeFace.scanOrderFor(3))
        assertEquals(
            listOf(CubeFace.F, CubeFace.R, CubeFace.B, CubeFace.L, CubeFace.U, CubeFace.D),
            CubeFace.scanOrderFor(2)
        )
        assertEquals(CubeFace.SCAN_ORDER_CENTERLESS, CubeFace.scanOrderFor(4))

        // Verify F->R->B->L->U->D round-trip for 2x2 and 4x4 is exact identity (0° rotation)
        for (size in listOf(2, 4)) {
            val (scrambled, _) = CubeState.randomScramble(length = 16, random = Random(500 + size), size = size)
            val reconstructed = Array(6 * size * size) { CubeColor.U }
            val stepNumbers = mutableListOf<Int>()
            for (face in CubeFace.scanOrderFor(size)) {
                stepNumbers.add(face.centerlessStepNumber())
                val canonical = scrambled.getFace(face)
                val back = face.toCanonicalGrid(canonical, size)
                assertEquals("Centerless round-trip failed for ${size}x${size} $face", canonical, back)
                val off = face.offset(size)
                for (i in 0 until size * size) reconstructed[off + i] = back[i]
            }
            assertEquals(listOf(1, 2, 3, 4, 5, 6), stepNumbers)
            assertEquals(scrambled, CubeState(reconstructed.toList(), size = size))
        }

        // Verify RevengeCubeSolver handles a 4x4 cube whose entire Western color scheme is rotated
        // (e.g., 90° Y rotation: U=U, D=D, F->R, R->B, B->L, L->F; plus a 90° X rotation)
        val rotYMap = mapOf(
            CubeColor.U to CubeColor.U,
            CubeColor.D to CubeColor.D,
            CubeColor.F to CubeColor.R,
            CubeColor.R to CubeColor.B,
            CubeColor.B to CubeColor.L,
            CubeColor.L to CubeColor.F
        )
        val rotXMap = mapOf(
            CubeColor.F to CubeColor.D,
            CubeColor.U to CubeColor.F,
            CubeColor.B to CubeColor.U,
            CubeColor.D to CubeColor.B,
            CubeColor.R to CubeColor.R,
            CubeColor.L to CubeColor.L
        )
        val rotXYMap = rotYMap.mapValues { (_, v) -> rotXMap.getValue(v) }

        val random = Random(9090)
        for ((name, cmap) in listOf("rotY" to rotYMap, "rotX" to rotXMap, "rotXY" to rotXYMap)) {
            val (scrambled, _) = CubeState.randomScramble(length = 28, random = random, size = 4)
            val relabeled = CubeState(scrambled.facelets.map { cmap.getValue(it) }, size = 4)
            val res = RevengeCubeSolver.solve(relabeled)
            assertTrue("Rotated 4x4 ($name) failed to solve: $res", res is SolveResult.Success)
            val moves = (res as SolveResult.Success).moves
            assertTrue("Rotated 4x4 ($name) moves not pure 90°", moves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertTrue("Rotated 4x4 ($name) solution did not solve", relabeled.applyMoves(moves).isSolved())
        }
    }

    @Test
    fun allTenLanguagesProvideCompleteStringsAndMoveInstructions() {
        assertEquals(10, AppLanguage.CONCRETE_LANGUAGES.size)
        for (lang in AppLanguage.CONCRETE_LANGUAGES) {
            val s = stringsFor(lang)
            assertEquals(lang, s.language)
            assertTrue("Blank solveNow in $lang", s.solveNow.isNotBlank())
            assertTrue("Blank settings in $lang", s.settings.isNotBlank())
            assertTrue("Blank about in $lang", s.about.isNotBlank())
            assertTrue("Blank exitPrompt in $lang", s.exitPrompt.isNotBlank())
            assertTrue("Blank theme label in $lang", s.themeLight.isNotBlank() && s.themeDark.isNotBlank())
            assertEquals("Expected 6 color names in $lang", 6, s.colorNames.size)
            assertEquals("Expected 6 face labels in $lang", 6, s.faceLabels.size)
            assertEquals("Expected 4 stage titles in $lang", 4, s.stageTitles.size)
            for (move in CubeMove.entries) {
                val inst = s.moveInstruction(move)
                assertTrue("Blank move instruction for $move in $lang", inst.isNotBlank())
            }
        }
        assertEquals(AppLanguage.IT, AppLanguage.SYSTEM.resolve(java.util.Locale("it")))
        assertEquals(AppLanguage.AR, AppLanguage.SYSTEM.resolve(java.util.Locale("ar")))
    }

    @Test
    fun professorCubeMoveOrdersParityAndTwentyScramblesSolve() {
        val solved5 = CubeState.solved(5)
        assertEquals(150, solved5.facelets.size)

        // 1. Basic move orders for OUTER, WIDE, INNER
        for (layer in MoveLayer.entries) {
            for (face in CubeFace.entries) {
                val cw = CubeMove.of(face, layer, 1)
                val ccw = cw.inverse()
                val dbl = CubeMove.of(face, layer, 2)
                assertEquals("5x5 M^4 failed for $cw", solved5, solved5.applyMoves(listOf(cw, cw, cw, cw)))
                assertEquals("5x5 M*M' failed for $cw", solved5, solved5.applyMoves(listOf(cw, ccw)))
                assertEquals("5x5 M2^2 failed for $dbl", solved5, solved5.applyMoves(listOf(dbl, dbl)))
            }
        }

        // 2. Explicit 5x5 single-edge parity case
        val parityState = solved5.applyMoves(
            CubeMove.parseSequence("Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2")
        )
        assertFalse(parityState.isSolved())
        val parityRes = ProfessorCubeSolver.solve(parityState)
        assertTrue("5x5 edge parity failed: $parityRes", parityRes is SolveResult.Success)
        val parityMoves = (parityRes as SolveResult.Success).moves
        assertTrue("5x5 edge parity solution did not solve", parityState.applyMoves(parityMoves).isSolved())

        // 3. 20 random 35-move 5x5 scrambles
        val random = Random(5050)
        var totalMoves = 0
        var totalObtm5 = 0
        var totalC5 = 0; var totalE5 = 0; var total35 = 0
        val t0 = System.nanoTime()
        repeat(20) { trial ->
            val (scrambled, _) = CubeState.randomScramble(length = 35, random = random, size = 5)
            assertFalse("5x5 scramble $trial was solved", scrambled.isSolved())
            val res = ProfessorCubeSolver.solve(scrambled)
            assertTrue("5x5 solve failed on trial $trial: $res", res is SolveResult.Success)
            val success = res as SolveResult.Success
            assertTrue("5x5 moves not pure 90° on trial $trial", success.moves.all { it.quarterTurns == 1 || it.quarterTurns == -1 })
            assertTrue("5x5 solution did not solve on trial $trial", scrambled.applyMoves(success.moves).isSolved())
            assertTrue("5x5 stages empty on trial $trial", success.stages.isNotEmpty())
            var cursor = 0
            for (st in success.stages) {
                assertEquals("Non-contiguous stage on trial $trial", cursor, st.startStepIndex)
                val len = st.endStepIndexExclusive - st.startStepIndex
                when (st.kind) {
                    com.kubodrift.app.cube.StageKind.CENTERS -> totalC5 += len
                    com.kubodrift.app.cube.StageKind.EDGES -> totalE5 += len
                    else -> total35 += len
                }
                cursor = st.endStepIndexExclusive
            }
            assertEquals("Stages do not cover all moves on trial $trial", success.moves.size, cursor)
            totalMoves += success.moves.size
            var obtm = 0
            var mi = 0
            while (mi < success.moves.size) {
                if (mi + 1 < success.moves.size && success.moves[mi] == success.moves[mi + 1]) { obtm++; mi += 2 } else { obtm++; mi++ }
            }
            totalObtm5 += obtm
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        val avg5 = totalMoves / 20.0
        println(
            "ProfessorCubeSolver 20x5x5: avg=${"%.1f".format(avg5)} QTM (${"%.1f".format(totalObtm5 / 20.0)} OBTM) " +
                "[C=${"%.1f".format(totalC5 / 20.0)}, E=${"%.1f".format(totalE5 / 20.0)}, 3x3=${"%.1f".format(total35 / 20.0)}], " +
                "total=${elapsedMs}ms (${elapsedMs / 20}ms/solve)"
        )
        assertTrue("5x5 avg QTM ($avg5) should be <= 230.0", avg5 <= 230.0)

        // 4. 5x5 CIELAB classifier assigns exact 25 stickers per color
        val (sample5, _) = CubeState.randomScramble(length = 20, random = Random(5151), size = 5)
        val scanned = CubeFace.entries.associateWith { face ->
            sample5.getFace(face).map { it.referenceLab }
        }
        val cls = ColorClassifier.classifyAllSixFaces(scanned, size = 5)
        assertEquals(5, cls.cubeState.size)
        val counts = cls.cubeState.colorCounts()
        for (c in CubeColor.entries) {
            assertEquals("Expected 25 stickers for $c on 5x5", 25, counts[c])
        }
    }

    @Test
    fun pyraminxMoveOrdersOptimalSolveValidationAndClassifier() {
        val solved = PyraminxState.SOLVED
        assertEquals(36, solved.facelets.size)

        for (move in PyraminxMove.entries) {
            assertEquals("M^3 != SOLVED for $move", solved, solved.applyMoves(listOf(move, move, move)))
            assertEquals("M*M' != SOLVED for $move", solved, solved.applyMoves(listOf(move, move.inverse())))
        }

        // 100 random Pyraminx scrambles
        val random = Random(31415)
        var totalBody = 0
        val t0 = System.nanoTime()
        repeat(100) { trial ->
            val (scrambled, _) = PyraminxState.randomScramble(bodyLength = 11, random = random)
            val res = PyraminxSolver.solve(scrambled)
            if (scrambled.isSolved()) {
                assertEquals(PyraminxSolver.PyraminxSolveResult.AlreadySolved, res)
            } else {
                assertTrue("Pyraminx failed on trial $trial: $res", res is PyraminxSolver.PyraminxSolveResult.Success)
                val moves = (res as PyraminxSolver.PyraminxSolveResult.Success).moves
                val bodyCount = moves.count { !it.tipOnly }
                val tipCount = moves.count { it.tipOnly }
                assertTrue("Body moves > 11 on trial $trial: $bodyCount", bodyCount <= 11)
                assertTrue("Tip moves > 4 on trial $trial: $tipCount", tipCount <= 4)
                assertTrue("Pyraminx solution failed on trial $trial", scrambled.applyMoves(moves).isSolved())
                totalBody += bodyCount
            }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("PyraminxSolver 100x: avg=${"%.2f".format(totalBody / 100.0)} body moves, total=${elapsedMs}ms")

        // Validation error codes
        val badCount = solved.withFacelet(0, PyraminxColor.RED)
        assertEquals(1, (PyraminxSolver.solve(badCount) as PyraminxSolver.PyraminxSolveResult.Error).code)

        // Invalid edge: swap F+1 (G) and R+6 (R) -> wait swap F+1(G) with D+6(Y) on same edge -> creates (Y,B) & (G,G)
        val badEdge = solved.withFacelet(1, PyraminxColor.YELLOW).withFacelet(27 + 6, PyraminxColor.GREEN)
        assertEquals(2, (PyraminxSolver.solve(badEdge) as PyraminxSolver.PyraminxSolveResult.Error).code)

        // Flipped single edge: swap F+1 (G) and L+3 (B)
        val flippedEdge = solved.withFacelet(1, PyraminxColor.BLUE).withFacelet(18 + 3, PyraminxColor.GREEN)
        assertEquals(3, (PyraminxSolver.solve(flippedEdge) as PyraminxSolver.PyraminxSolveResult.Error).code)

        // Invalid tip chirality: swap L+0 (B) and R+0 (R) on U tip
        val badTip = solved.withFacelet(18 + 0, PyraminxColor.RED).withFacelet(9 + 0, PyraminxColor.BLUE)
        assertEquals(4, (PyraminxSolver.solve(badTip) as PyraminxSolver.PyraminxSolveResult.Error).code)

        // Odd edge permutation parity: swap UL (F+1/L+3) and UR (F+3/R+1) -> swap L+3 (B) and R+1 (R)
        val oddParity = solved.withFacelet(18 + 3, PyraminxColor.RED).withFacelet(9 + 1, PyraminxColor.BLUE)
        assertEquals(6, (PyraminxSolver.solve(oddParity) as PyraminxSolver.PyraminxSolveResult.Error).code)

        // Classifier assigns exact 9 stickers per color
        val (sampleP, _) = PyraminxState.randomScramble(bodyLength = 8, random = Random(999))
        val scanned = PyraminxFace.entries.associateWith { f -> sampleP.getFace(f).map { it.referenceLab } }
        val cls = ColorClassifier.classifyPyraminx(scanned)
        for (c in PyraminxColor.entries) {
            assertEquals("Expected 9 stickers for $c", 9, cls.state.colorCounts()[c])
        }
    }

    @Test
    fun skewbMoveOrdersOptimalSolveValidationAndClassifier() {
        val solved = SkewbState.SOLVED
        assertEquals(30, solved.facelets.size)

        // All 8 moves have order 3 and keep anchor UFR (U+4=4, R+1=6, F+2=12) fixed
        for (move in SkewbMove.entries) {
            val once = solved.applyMove(move)
            assertEquals("Anchor U+4 moved on $move", CubeColor.U, once.get(4))
            assertEquals("Anchor R+1 moved on $move", CubeColor.R, once.get(6))
            assertEquals("Anchor F+2 moved on $move", CubeColor.F, once.get(12))
            assertEquals("M^3 != SOLVED for $move", solved, solved.applyMoves(listOf(move, move, move)))
            assertEquals("M*M' != SOLVED for $move", solved, solved.applyMoves(listOf(move, move.inverse())))
        }

        // 100 random Skewb scrambles
        val random = Random(271828)
        var totalMoves = 0
        val t0 = System.nanoTime()
        repeat(100) { trial ->
            val (scrambled, _) = SkewbState.randomScramble(length = 11, random = random)
            val res = SkewbSolver.solve(scrambled)
            if (scrambled.isSolved()) {
                assertEquals(SkewbSolver.SkewbSolveResult.AlreadySolved, res)
            } else {
                assertTrue("Skewb failed on trial $trial: $res", res is SkewbSolver.SkewbSolveResult.Success)
                val moves = (res as SkewbSolver.SkewbSolveResult.Success).moves
                assertTrue("Skewb moves > 11 on trial $trial: ${moves.size}", moves.size <= 11)
                assertTrue("Skewb solution failed on trial $trial", scrambled.applyMoves(moves).isSolved())
                totalMoves += moves.size
            }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("SkewbSolver 100x: avg=${"%.2f".format(totalMoves / 100.0)} moves, total=${elapsedMs}ms")

        // Rotated orientation solve
        val rotY = mapOf(
            CubeColor.U to CubeColor.U, CubeColor.D to CubeColor.D,
            CubeColor.F to CubeColor.R, CubeColor.R to CubeColor.B,
            CubeColor.B to CubeColor.L, CubeColor.L to CubeColor.F
        )
        val (scr, _) = SkewbState.randomScramble(length = 10, random = Random(4242))
        val rotated = SkewbState(scr.facelets.map { rotY.getValue(it) })
        val rotRes = SkewbSolver.solve(rotated)
        assertTrue("Rotated Skewb failed: $rotRes", rotRes is SkewbSolver.SkewbSolveResult.Success)
        assertTrue(rotated.applyMoves((rotRes as SkewbSolver.SkewbSolveResult.Success).moves).isSolved())

        // Validation error codes
        val badCount = solved.withFacelet(0, CubeColor.R)
        assertEquals(1, (SkewbSolver.solve(badCount) as SkewbSolver.SkewbSolveResult.Error).code)

        // Twist a single corner (UBL: U+1=1, L+1=21, B+2=27)
        val twisted = solved
            .withFacelet(1, CubeColor.L)
            .withFacelet(21, CubeColor.B)
            .withFacelet(27, CubeColor.U)
        assertEquals(5, (SkewbSolver.solve(twisted) as SkewbSolver.SkewbSolveResult.Error).code)

        // Classifier assigns exact 5 stickers per color
        val (sampleS, _) = SkewbState.randomScramble(length = 8, random = Random(888))
        val scanned = CubeFace.entries.associateWith { f -> sampleS.getFace(f).map { it.referenceLab } }
        val cls = ColorClassifier.classifySkewb(scanned)
        for (c in CubeColor.entries) {
            assertEquals("Expected 5 stickers for $c on Skewb", 5, cls.state.colorCounts()[c])
        }
    }

    @Test
    fun cubePatternsAllValidAndSolvable() {
        assertEquals(10, CubePatterns.ALL.size)
        for (pattern in CubePatterns.ALL) {
            assertTrue("Pattern ${pattern.id} moves empty", pattern.moves.isNotEmpty())
            assertTrue(
                "Pattern ${pattern.id} quarterMoves must be 90°",
                pattern.quarterMoves.all { it.quarterTurns == 1 || it.quarterTurns == -1 }
            )
            assertFalse("Pattern ${pattern.id} should not equal SOLVED", pattern.previewState.isSolved())
            val res = StandardCubeSolver.solve(pattern.previewState)
            assertTrue("Pattern ${pattern.id} failed to solve: $res", res is StandardCubeSolver.RawResult.Success)
            val solMoves = (res as StandardCubeSolver.RawResult.Success).moves
            assertTrue(
                "Pattern ${pattern.id} solution did not restore SOLVED",
                pattern.previewState.applyMoves(solMoves).isSolved()
            )
            for (lang in AppLanguage.CONCRETE_LANGUAGES) {
                val fs = featureStringsFor(lang)
                assertTrue("Missing pattern title for ${pattern.id} in $lang", fs.patternName(pattern.id).isNotBlank())
            }
        }

        // Verify ALL 12 puzzles have >= 4 valid, non-solved patterns with legal moves & 10-language names
        for (type in PuzzleType.entries) {
            val list = CubePatterns.forPuzzle(type)
            assertTrue("Expected >= 4 patterns for $type, got ${list.size}", list.size >= 4)
            for (p in list) {
                assertTrue("Empty move count for pattern ${p.id}", p.moveCount > 0)
                when {
                    type.isNxN -> assertFalse("Pattern ${p.id} should not equal SOLVED", p.nxnPreviewState.isSolved())
                    type == PuzzleType.MIRROR_CUBE -> assertFalse("Pattern ${p.id} should not equal mirror SOLVED", p.shapeModPreviewState.isMirrorSolved())
                    type == PuzzleType.MASTERMORPHIX -> assertFalse("Pattern ${p.id} should not equal morphix SOLVED", p.shapeModPreviewState.isMastermorphixSolved())
                    type == PuzzleType.PYRAMINX -> assertFalse("Pattern ${p.id} should not equal pyra SOLVED", p.pyraminxPreviewState.isSolved())
                    type == PuzzleType.SKEWB -> assertFalse("Pattern ${p.id} should not equal skewb SOLVED", p.skewbPreviewState.isSolved())
                    type == PuzzleType.MEGAMINX -> assertFalse("Pattern ${p.id} should not equal megaminx SOLVED", p.megaminxPreviewState.isSolved())
                    type == PuzzleType.SQUARE_1 -> {
                        var cur = Square1State.SOLVED
                        for (mv in p.square1Moves) {
                            if (mv === Square1Move.Slice) assertTrue("Illegal slice in pattern ${p.id}", cur.canSlice())
                            cur = cur.applyMove(mv)
                        }
                        assertFalse("Pattern ${p.id} should not equal SQ-1 SOLVED", cur.isSolved())
                        when (p.id) {
                            "sq1_equator_flip" -> {
                                assertTrue("sq1_equator_flip must flip equator", cur.equatorFlipped)
                                assertTrue("sq1_equator_flip must keep U solved", cur.u.contentEquals(Square1State.SOLVED.u))
                                assertTrue("sq1_equator_flip must keep D solved", cur.d.contentEquals(Square1State.SOLVED.d))
                            }
                            "sq1_kite_scallop", "sq1_barrel" -> {
                                assertFalse("Pattern ${p.id} should be shape-shifted (non-cubeshape)", cur.isCubeshape())
                            }
                        }
                    }
                }
                for (lang in AppLanguage.CONCRETE_LANGUAGES) {
                    val fs = featureStringsFor(lang)
                    val title = fs.patternName(p.id)
                    assertTrue("Missing pattern title for ${p.id} in $lang", title.isNotBlank() && title != p.id)
                }
            }
        }
    }

    @Test
    fun algorithmLibrarySetupAndSolveIdentity() {
        assertEquals(7, AlgorithmLibrary.LBL_STEPS.size)
        assertEquals(20, AlgorithmLibrary.CFOP_ALGORITHMS.size)
        for (entry in AlgorithmLibrary.ALL) {
            assertTrue("Alg ${entry.id} parsed empty", entry.moves.isNotEmpty())
            assertTrue(
                "Alg ${entry.id} quarterMoves must be 90°",
                entry.quarterMoves.all { it.quarterTurns == 1 || it.quarterTurns == -1 }
            )
            assertEquals(
                "Alg ${entry.id} setupState + quarterMoves != SOLVED",
                CubeState.SOLVED,
                entry.setupState.applyMoves(entry.quarterMoves)
            )
            for (lang in AppLanguage.CONCRETE_LANGUAGES) {
                val fs = featureStringsFor(lang)
                assertTrue("Missing alg title for ${entry.id} in $lang", fs.algName(entry.id).isNotBlank())
            }
        }

        // Verify ALL 12 puzzles have >= 4 beginner AND >= 4 advanced tutorials/algorithms whose setupState + moves == SOLVED
        for (type in PuzzleType.entries) {
            val list = AlgorithmLibrary.forPuzzle(type)
            assertTrue("Expected >= 4 algorithms for $type, got ${list.size}", list.size >= 4)
            assertTrue(
                "Expected >= 4 beginner algorithms for $type, got ${list.count { !it.isAdvanced }}",
                list.count { !it.isAdvanced } >= 4
            )
            assertTrue(
                "Expected >= 4 advanced algorithms for $type, got ${list.count { it.isAdvanced }}",
                list.count { it.isAdvanced } >= 4
            )
            for (e in list) {
                when {
                    type.isNxN -> {
                        assertTrue("Empty moves for alg ${e.id}", e.cubeMoves.isNotEmpty())
                        assertEquals("Alg ${e.id} setup+moves != SOLVED", CubeState.solved(type.cubeSize), e.nxnSetupState.applyMoves(e.quarterMoves))
                    }
                    type.isShapeMod3x3 -> {
                        assertTrue("Empty moves for alg ${e.id}", e.cubeMoves.isNotEmpty())
                        assertEquals("Alg ${e.id} setup+moves != SOLVED", SuperCube3x3State.SOLVED, e.shapeModSetupState.applyMoves(e.quarterMoves))
                    }
                    type == PuzzleType.PYRAMINX -> {
                        assertTrue("Empty moves for alg ${e.id}", e.pyraminxMoves.isNotEmpty())
                        assertEquals("Alg ${e.id} setup+moves != SOLVED", PyraminxState.SOLVED, e.pyraminxSetupState.applyMoves(e.pyraminxMoves))
                    }
                    type == PuzzleType.SKEWB -> {
                        assertTrue("Empty moves for alg ${e.id}", e.skewbMoves.isNotEmpty())
                        assertEquals("Alg ${e.id} setup+moves != SOLVED", SkewbState.SOLVED, e.skewbSetupState.applyMoves(e.skewbMoves))
                    }
                    type == PuzzleType.MEGAMINX -> {
                        assertTrue("Empty moves for alg ${e.id}", e.megaminxMoves.isNotEmpty())
                        assertEquals("Alg ${e.id} setup+moves != SOLVED", MegaminxState.SOLVED, e.megaminxSetupState.applyMoves(e.megaminxMoves))
                    }
                    type == PuzzleType.SQUARE_1 -> {
                        assertTrue("Empty moves for alg ${e.id}", e.square1Moves.isNotEmpty())
                        var inv = Square1State.SOLVED
                        for (mv in e.square1Moves.reversed().map { it.inverse() }) {
                            if (mv === Square1Move.Slice) assertTrue("Illegal inverse slice in alg ${e.id}", inv.canSlice())
                            inv = inv.applyMove(mv)
                        }
                        var fwd = inv
                        for (mv in e.square1Moves) {
                            if (mv === Square1Move.Slice) assertTrue("Illegal forward slice in alg ${e.id}", fwd.canSlice())
                            fwd = fwd.applyMove(mv)
                        }
                        assertEquals("Alg ${e.id} SQ-1 setup+moves != SOLVED", Square1State.SOLVED, fwd)
                    }
                }
                for (lang in AppLanguage.CONCRETE_LANGUAGES) {
                    val fs = featureStringsFor(lang)
                    val title = fs.algName(e.id)
                    assertTrue("Missing alg title for ${e.id} in $lang", title.isNotBlank() && title != e.id)
                    assertTrue("Missing alg tip for ${e.id} in $lang", fs.algTip(e.id).isNotBlank())
                }
            }
        }
    }

    @Test
    fun timerStatsWcaAverageAndPenalties() {
        fun rec(id: Long, ms: Long, penalty: TimerPenalty = TimerPenalty.NONE) = SolveRecord(
            id = id,
            puzzleType = PuzzleType.CUBE_3,
            timeMs = ms,
            penalty = penalty,
            scramble = "R U R' U'",
            timestampMs = id
        )

        // 0 DNF Ao5: [10000, 12000, 14000, 16000, 20000] -> drop 10000 & 20000 -> avg(12,14,16)=14000
        val s0 = TimerStatsCalculator.compute(
            listOf(rec(5, 10_000), rec(4, 12_000), rec(3, 14_000), rec(2, 16_000), rec(1, 20_000))
        )
        assertEquals(10_000L, s0.bestMs)
        assertEquals(14_000L, s0.ao5Ms)
        assertFalse(s0.ao5IsDnf)
        assertEquals(null, s0.ao12Ms)

        // 1 DNF Ao5 + one +2 penalty: [10000, 12000+, 15000, 18000, DNF] -> valid sorted [10000,14000,15000,18000]
        // Drop 10000 (best) and DNF (worst) -> avg(14000, 15000, 18000) = 15666
        val s1 = TimerStatsCalculator.compute(
            listOf(
                rec(5, 10_000),
                rec(4, 12_000, TimerPenalty.PLUS_TWO),
                rec(3, 15_000),
                rec(2, 18_000),
                rec(1, 9_000, TimerPenalty.DNF)
            )
        )
        assertEquals(10_000L, s1.bestMs)
        assertEquals(15_666L, s1.ao5Ms)
        assertFalse(s1.ao5IsDnf)

        // 2 DNFs -> Ao5 is DNF
        val s2 = TimerStatsCalculator.compute(
            listOf(
                rec(5, 10_000),
                rec(4, 11_000, TimerPenalty.DNF),
                rec(3, 12_000, TimerPenalty.DNF),
                rec(2, 13_000),
                rec(1, 14_000)
            )
        )
        assertTrue(s2.ao5IsDnf)
        assertEquals(null, s2.ao5Ms)

        // Ao12: 12 solves from 10000..21000 -> drop 10000 & 21000 -> mean of 11..20 = 15500
        val list12 = (0 until 12).map { i -> rec(i.toLong(), 10_000L + i * 1_000L) }
        val s12 = TimerStatsCalculator.compute(list12)
        assertEquals(15_500L, s12.ao12Ms)
        assertFalse(s12.ao12IsDnf)

        // Time formatting
        assertEquals("0.00", TimerStatsCalculator.formatTime(0L))
        assertEquals("12.34", TimerStatsCalculator.formatTime(12_340L))
        assertEquals("1:05.42", TimerStatsCalculator.formatTime(65_420L))
    }

    @Test
    fun wcaScrambleGeneratorAllPuzzles() {
        val random = Random(2026)
        for (type in PuzzleType.entries) {
            val scramble = WcaScrambleGenerator.generate(type, random)
            val tokens = scramble.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            assertTrue("Empty scramble for $type", tokens.size >= 8)
            assertFalse("Unexpected pipe char in scramble for $type", scramble.contains('|'))
        }
    }

    @Test
    fun colorClassifierProfilesAndTolerance() {
        val (sample3, _) = CubeState.randomScramble(length = 15, random = Random(7070), size = 3)
        val cleanFaces = CubeFace.entries.associateWith { f -> sample3.getFace(f).map { it.referenceLab } }
        for (profile in ScanColorProfile.entries) {
            for (tol in ScanTolerance.entries) {
                val res = ColorClassifier.classifyAllSixFaces(cleanFaces, size = 3, profile = profile, tolerance = tol)
                assertEquals("Profile $profile / $tol misclassified clean 3x3", sample3, res.cubeState)
            }
        }

        // Noisy shift should yield >= low-confidence flags under STRICT than RELAXED
        val noisyFaces = CubeFace.entries.associateWith { f ->
            sample3.getFace(f).mapIndexed { idx, col ->
                val base = col.referenceLab
                if (idx == 4) base else LabColor(base.l - 12.0, base.a * 0.72, base.b * 0.72)
            }
        }
        val strictRes = ColorClassifier.classifyAllSixFaces(noisyFaces, size = 3, tolerance = ScanTolerance.STRICT)
        val relaxedRes = ColorClassifier.classifyAllSixFaces(noisyFaces, size = 3, tolerance = ScanTolerance.RELAXED)
        assertTrue(
            "STRICT (${strictRes.lowConfidenceIndices.size}) should flag >= RELAXED (${relaxedRes.lowConfidenceIndices.size})",
            strictRes.lowConfidenceIndices.size >= relaxedRes.lowConfidenceIndices.size
        )

        // Pyraminx & Skewb clean classification with profiles
        val (sampleP, _) = PyraminxState.randomScramble(bodyLength = 6, random = Random(7171))
        val pFaces = PyraminxFace.entries.associateWith { f -> sampleP.getFace(f).map { it.referenceLab } }
        assertEquals(sampleP, ColorClassifier.classifyPyraminx(pFaces, ScanColorProfile.VIVID, ScanTolerance.BALANCED).state)

        val (sampleS, _) = SkewbState.randomScramble(length = 6, random = Random(7272))
        val sFaces = CubeFace.entries.associateWith { f -> sampleS.getFace(f).map { it.referenceLab } }
        assertEquals(sampleS, ColorClassifier.classifySkewb(sFaces, ScanColorProfile.PASTEL, ScanTolerance.BALANCED).state)
    }

    @Test
    fun pyraminxScanQuaternionsAlignFaceBasesToCameraAndPauseOptionsIncludeDefault() {
        assertTrue(
            "DEFAULT_STEP_PAUSE_MS (${AppPreferences.DEFAULT_STEP_PAUSE_MS}) must be in STEP_PAUSE_OPTIONS",
            AppPreferences.DEFAULT_STEP_PAUSE_MS in MainViewModel.STEP_PAUSE_OPTIONS
        )

        fun norm(vx: Float, vy: Float, vz: Float): FloatArray {
            val len = kotlin.math.sqrt(vx * vx + vy * vy + vz * vz)
            return floatArrayOf(vx / len, vy / len, vz / len)
        }
        fun mulMatVec(m: FloatArray, v: FloatArray): FloatArray = floatArrayOf(
            m[0] * v[0] + m[4] * v[1] + m[8] * v[2],
            m[1] * v[0] + m[5] * v[1] + m[9] * v[2],
            m[2] * v[0] + m[6] * v[1] + m[10] * v[2]
        )

        for (face in PyraminxFace.entries) {
            val q = CubeRenderer.quatForPyraminxScanFace(face)
            val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]
            val qLen = kotlin.math.sqrt(x * x + y * y + z * z + w * w)
            assertEquals("Non-unit quaternion for $face", 1f, qLen, 1e-4f)

            val xx = x * x; val yy = y * y; val zz = z * z
            val xy = x * y; val xz = x * z; val yz = y * z
            val wx = w * x; val wy = w * y; val wz = w * z
            val m = floatArrayOf(
                1f - 2f * (yy + zz), 2f * (xy + wz), 2f * (xz - wy), 0f,
                2f * (xy - wz), 1f - 2f * (xx + zz), 2f * (yz + wx), 0f,
                2f * (xz + wy), 2f * (yz - wx), 1f - 2f * (xx + yy), 0f,
                0f, 0f, 0f, 1f
            )

            val (a, b, c) = PyraminxMeshBuilder.faceVertices(face)
            val right = norm(c[0] - b[0], c[1] - b[1], c[2] - b[2])
            val midX = (b[0] + c[0]) * 0.5f
            val midY = (b[1] + c[1]) * 0.5f
            val midZ = (b[2] + c[2]) * 0.5f
            val up = norm(a[0] - midX, a[1] - midY, a[2] - midZ)
            val normal = norm(
                right[1] * up[2] - right[2] * up[1],
                right[2] * up[0] - right[0] * up[2],
                right[0] * up[1] - right[1] * up[0]
            )

            val rRight = mulMatVec(m, right)
            val rUp = mulMatVec(m, up)
            val rNormal = mulMatVec(m, normal)

            assertEquals("$face right.x", 1f, rRight[0], 1e-4f)
            assertEquals("$face right.y", 0f, rRight[1], 1e-4f)
            assertEquals("$face right.z", 0f, rRight[2], 1e-4f)

            assertEquals("$face up.x", 0f, rUp[0], 1e-4f)
            assertEquals("$face up.y", 1f, rUp[1], 1e-4f)
            assertEquals("$face up.z", 0f, rUp[2], 1e-4f)

            assertEquals("$face normal.x", 0f, rNormal[0], 1e-4f)
            assertEquals("$face normal.y", 0f, rNormal[1], 1e-4f)
            assertEquals("$face normal.z", 1f, rNormal[2], 1e-4f)
        }
    }

    @Test
    fun turnArrowBasisAlignsAllPyraminxAndSkewbAxesWithRightHandedFrame() {
        val identityRot = floatArrayOf(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )
        // Tilted camera rotation matrix (approx +26 deg X, -34 deg Y)
        val cx = kotlin.math.cos(Math.toRadians(26.0)).toFloat()
        val sx = kotlin.math.sin(Math.toRadians(26.0)).toFloat()
        val cy = kotlin.math.cos(Math.toRadians(-34.0)).toFloat()
        val sy = kotlin.math.sin(Math.toRadians(-34.0)).toFloat()
        val tiltedRot = floatArrayOf(
            cy, sx * sy, -cx * sy, 0f,
            0f, cx, sx, 0f,
            sy, -sx * cy, cx * cy, 0f,
            0f, 0f, 0f, 1f
        )

        val axes = PyraminxAxis.entries.map { "Pyraminx.$it" to PyraminxMeshBuilder.axisVector(it) } +
            SkewbAxis.entries.map { "Skewb.$it" to it.triple() } +
            listOf(
                "Cube.F" to Triple(0f, 0f, 1f),
                "Cube.B" to Triple(0f, 0f, -1f),
                "Cube.R" to Triple(1f, 0f, 0f),
                "Cube.L" to Triple(-1f, 0f, 0f),
                "Cube.U" to Triple(0f, 1f, 0f),
                "Cube.D" to Triple(0f, -1f, 0f)
            )

        fun dot(ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float) =
            ax * bx + ay * by + az * bz

        val out = FloatArray(16)
        for ((rotName, worldRot) in listOf("identity" to identityRot, "tilted" to tiltedRot)) {
            val camX = worldRot[2]; val camY = worldRot[6]; val camZ = worldRot[10]
            for ((label, axis) in axes) {
                val (nx, ny, nz) = axis
                CubeRenderer.buildAxisArrowBasis(nx, ny, nz, worldRot, out)
                val rx = out[0]; val ry = out[1]; val rz = out[2]
                val ux = out[4]; val uy = out[5]; val uz = out[6]
                val zx = out[8]; val zy = out[9]; val zz = out[10]

                // Local +Z must align exactly with rotation axis
                assertEquals("$label ($rotName) z.x", nx, zx, 1e-4f)
                assertEquals("$label ($rotName) z.y", ny, zy, 1e-4f)
                assertEquals("$label ($rotName) z.z", nz, zz, 1e-4f)

                // Orthonormality
                assertEquals("$label ($rotName) |r|", 1f, dot(rx, ry, rz, rx, ry, rz), 1e-4f)
                assertEquals("$label ($rotName) |u|", 1f, dot(ux, uy, uz, ux, uy, uz), 1e-4f)
                assertEquals("$label ($rotName) |z|", 1f, dot(zx, zy, zz, zx, zy, zz), 1e-4f)
                assertEquals("$label ($rotName) r.u", 0f, dot(rx, ry, rz, ux, uy, uz), 1e-4f)
                assertEquals("$label ($rotName) r.z", 0f, dot(rx, ry, rz, zx, zy, zz), 1e-4f)
                assertEquals("$label ($rotName) u.z", 0f, dot(ux, uy, uz, zx, zy, zz), 1e-4f)

                // Strictly right-handed: (r x u) . z == +1
                val crx = ry * uz - rz * uy
                val cry = rz * ux - rx * uz
                val crz = rx * uy - ry * ux
                assertEquals("$label ($rotName) det", 1f, dot(crx, cry, crz, zx, zy, zz), 1e-4f)

                // Arrow ring front (+Y) always faces toward the camera hemisphere
                assertTrue(
                    "$label ($rotName) up should face camera (dot=${dot(ux, uy, uz, camX, camY, camZ)})",
                    dot(ux, uy, uz, camX, camY, camZ) >= -1e-4f
                )
            }
        }

        // Skewb turns always cycle 3 face center diamonds, so centers are never fixed
        val afterSkewbU = SkewbState.SOLVED.applyMove(SkewbMove.U)
        val movedCenters = CubeFace.entries.count { f ->
            afterSkewbU.getFace(f)[0] != SkewbState.SOLVED.getFace(f)[0]
        }
        assertEquals("Skewb U move must permute 3 face centers", 3, movedCenters)
    }

    @Test
    fun sixBySixAndSevenBySevenFullRoundTripAndSolver() {
        // 1. All WIDE_3 and INNER_3 moves invert cleanly on 6x6 and 7x7
        for (size in listOf(6, 7)) {
            val solved = CubeState.solved(size)
            for (move in CubeMove.WIDE_3_MOVES + CubeMove.INNER_3_MOVES) {
                assertEquals(
                    "Invert failed on ${size}x${size} for ${move.notation}",
                    solved,
                    solved.applyMove(move).applyMove(move.inverse())
                )
            }
            // Clean classifier round-trip
            val (sample, _) = CubeState.randomScramble(length = 24, random = Random(6000 + size), size = size)
            val cleanFaces = CubeFace.entries.associateWith { f -> sample.getFace(f).map { it.referenceLab } }
            val cls = ColorClassifier.classifyAllSixFaces(cleanFaces, size = size)
            assertEquals("Classifier round-trip failed for ${size}x${size}", sample, cls.cubeState)
        }

        // 2. WCA scramble generation for 6x6 and 7x7
        val s6 = WcaScrambleGenerator.generate(PuzzleType.CUBE_6, Random(6060))
        val s7 = WcaScrambleGenerator.generate(PuzzleType.CUBE_7, Random(7070))
        assertEquals(80, s6.trim().split(Regex("\\s+")).size)
        assertEquals(100, s7.trim().split(Regex("\\s+")).size)

        // 3. BigCubeSolver: 12 random 6x6 and 12 random 7x7 scrambles
        StandardCubeSolver.warmup()
        for ((size, scrLen) in listOf(6 to 36, 7 to 44)) {
            val t0 = System.nanoTime()
            var totalQ = 0
            val count = 12
            for (i in 0 until count) {
                val (scrambled, _) = CubeState.randomScramble(length = scrLen, random = Random(size * 1000 + i), size = size)
                val res = BigCubeSolver.solve(scrambled)
                assertTrue("Expected Success on ${size}x${size} seed=$i, got $res", res is SolveResult.Success)
                val ok = res as SolveResult.Success
                assertTrue(
                    "Solution did not solve ${size}x${size} seed=$i (moves=${ok.moves.size})",
                    scrambled.applyMoves(ok.moves).isSolved()
                )
                assertTrue("Every move must be 90 deg quarter-turn", ok.moves.all { it.quarterTurns != 2 })
                totalQ += ok.moves.size
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
            println("BigCubeSolver ${count}x ${size}x${size}: avg=${totalQ.toDouble() / count} QTM, total=${elapsedMs}ms (${elapsedMs / count}ms/solve)")
        }
    }

    @Test
    fun megaminxFullRoundTripAndSolver() {
        val solved = MegaminxState.SOLVED

        // 1. All 24 moves invert cleanly, have order 5, and move exactly 26 stickers
        for (move in MegaminxMove.entries) {
            assertEquals("Invert failed for ${move.notation}", solved, solved.applyMove(move).applyMove(move.inverse()))
            var cur = solved
            repeat(5) { cur = cur.applyMove(move) }
            assertEquals("Order-5 failed for ${move.notation}", solved, cur)
            val perm = MegaminxState.CW_PERM.getValue(move.face)
            val moved = (0 until 132).count { perm[it] != it }
            assertEquals("Displaced sticker count failed for ${move.face}", 25, moved)
            val centerIdx = MegaminxState.faceOffset(move.face)
            assertEquals("Center must stay fixed for ${move.face}", centerIdx, perm[centerIdx])
        }

        // 2. 3D dodecahedron mesh covers all 62 pieces and all 132 unique stickers
        val pieces = MegaminxMeshBuilder.buildAllPieces()
        assertEquals("Expected 62 Megaminx pieces", 62, pieces.size)
        val coveredStickers = pieces.flatMap { p -> p.stickers.map { it.first } }
        assertEquals("Expected 132 total sticker meshes", 132, coveredStickers.size)
        assertEquals("Expected 132 unique stickers 0..131", (0 until 132).toSet(), coveredStickers.toSet())

        // 3. Clean 12-face classifier round-trip
        val (sample, _) = MegaminxState.randomScramble(length = 28, random = Random(12001))
        val cleanFaces = MegaminxFace.entries.associateWith { f -> sample.getFace(f).map { it.referenceLab } }
        val cls = ColorClassifier.classifyMegaminx(cleanFaces)
        assertEquals("Megaminx classifier round-trip failed", sample, cls.state)

        // 4. Authentic 7-line WCA Pochmann scramble (77 tokens)
        val wcaScramble = WcaScrambleGenerator.generate(PuzzleType.MEGAMINX, Random(12002))
        val lines = wcaScramble.lines()
        assertEquals("Expected 7 lines in Megaminx WCA scramble", 7, lines.size)
        assertEquals("Expected 77 tokens in Megaminx WCA scramble", 77, wcaScramble.trim().split(Regex("\\s+")).size)

        // 5. Pure-Kotlin MegaminxSolver: 20/20 random 40-move scrambles
        MegaminxSolver.warmup()
        val t0 = System.nanoTime()
        var totalMoves = 0
        val count = 20
        for (i in 0 until count) {
            val (scrambled, _) = MegaminxState.randomScramble(length = 40, random = Random(12100 + i))
            val res = MegaminxSolver.solve(scrambled)
            assertTrue("Expected Success on Megaminx seed=$i, got $res", res is MegaminxSolveResult.Success)
            val ok = res as MegaminxSolveResult.Success
            assertTrue(
                "Solution did not solve Megaminx seed=$i (moves=${ok.moves.size})",
                scrambled.applyMoves(ok.moves).isSolved()
            )
            totalMoves += ok.moves.size
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("MegaminxSolver ${count}x: avg=${totalMoves.toDouble() / count} moves, total=${elapsedMs}ms (${elapsedMs / count}ms/solve)")
    }

    @Test
    fun square1FullRoundTripAndSolver() {
        val solved = Square1State.SOLVED

        // 1. State invariants: turns invert cleanly, slice legality & equator flip
        assertTrue(solved.canSlice())
        assertEquals(solved, solved.applyMove(Square1Move.Slice).applyMove(Square1Move.Slice))
        assertEquals(solved, solved.applyTurn(3, -5).applyTurn(-3, 5))
        assertFalse("Solved rotated (1,0) must block slice", solved.applyTurn(1, 0).canSlice())
        assertTrue("Solved rotated (-1,0) must allow slice", solved.applyTurn(-1, 0).canSlice())
        assertFalse("Square-1 must not expose camera scan", PuzzleType.SQUARE_1.supportsCameraScan)

        // 3. 3D meshes build cleanly
        val meshes = Square1MeshBuilder.buildMeshes()
        assertTrue(meshes.edge.body.vertexCount > 0)
        assertTrue(meshes.corner.body.vertexCount > 0)
        assertTrue(meshes.equatorLeft.body.vertexCount > 0)
        assertTrue(meshes.equatorRight.body.vertexCount > 0)

        // 3b. randomScrambleFrom continues legally from an already-scrambled state
        val (midSq1, _) = Square1State.randomScramble(slices = 6, random = Random(13002))
        val (nextSq1, nextMoves) = Square1State.randomScrambleFrom(midSq1, slices = 8, random = Random(13003))
        var chkFrom = midSq1
        for (mv in nextMoves) {
            if (mv === Square1Move.Slice) assertTrue("Illegal slice in randomScrambleFrom", chkFrom.canSlice())
            chkFrom = chkFrom.applyMove(mv)
        }
        assertEquals("randomScrambleFrom final state mismatch", nextSq1, chkFrom)

        // 3. WCA scramble parses cleanly and every '/' is legal
        val scrStr = WcaScrambleGenerator.generate(PuzzleType.SQUARE_1, Random(13001))
        val parsed = Square1Move.parseSequence(scrStr)
        assertTrue("Expected non-empty parsed SQ-1 scramble", parsed.isNotEmpty())
        var chk = solved
        for (mv in parsed) {
            if (mv === Square1Move.Slice) assertTrue("Illegal slice in WCA scramble: $scrStr", chk.canSlice())
            chk = chk.applyMove(mv)
        }

        // 4. Exact 3-table Square1Solver warmup & 30/30 random 16-slice scrambles
        Square1Solver.warmup()
        val t0 = System.nanoTime()
        var totalMoves = 0
        var totalSlices = 0
        val count = 30
        for (i in 0 until count) {
            val (scrambled, _) = Square1State.randomScramble(slices = 16, random = Random(13100 + i))
            val res = Square1Solver.solve(scrambled)
            assertTrue("Expected Success on SQ-1 seed=$i, got $res", res is Square1SolveResult.Success)
            val ok = res as Square1SolveResult.Success
            var replay = scrambled
            for (mv in ok.moves) {
                if (mv === Square1Move.Slice) assertTrue("Illegal slice in SQ-1 solution seed=$i", replay.canSlice())
                replay = replay.applyMove(mv)
            }
            assertTrue("Solution did not solve SQ-1 seed=$i (moves=${ok.moves.size})", replay.isSolved())
            totalMoves += ok.moves.size
            totalSlices += ok.moves.count { it === Square1Move.Slice }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("Square1Solver ${count}x (cubeshapeTable=${Square1Solver.cubeshapeTableSize}): avg=${totalSlices.toDouble() / count} slices, ${totalMoves.toDouble() / count} moves, total=${elapsedMs}ms (${elapsedMs / count}ms/solve)")
    }

    @Test
    fun mirrorCubeAndMastermorphixFullRoundTripAndSolver() {
        // 1. Scan-less capability & WCA scrambles
        assertFalse(PuzzleType.MIRROR_CUBE.supportsCameraScan)
        assertFalse(PuzzleType.MASTERMORPHIX.supportsCameraScan)
        assertEquals(20, WcaScrambleGenerator.generate(PuzzleType.MIRROR_CUBE, Random(14001)).trim().split(Regex("\\s+")).size)
        assertEquals(20, WcaScrambleGenerator.generate(PuzzleType.MASTERMORPHIX, Random(14002)).trim().split(Regex("\\s+")).size)

        // 2. SuperCube3x3State matches CubeState(3) across 10 random scrambles and round-trips fromCubeState
        for (seed in 0 until 10) {
            val moves = CubeState.randomQuarterTurnScramble(length = 20, size = 3, random = Random(14100 + seed))
            val sm = SuperCube3x3State.SOLVED.applyMoves(moves)
            val c3 = CubeState.SOLVED.applyMoves(moves)
            assertEquals("SuperCube3x3State projection mismatch seed=$seed", c3, sm.toCubeState())
            val rebuilt = SuperCube3x3State.fromCubeState(c3, sm.centerSpins())
            assertEquals("fromCubeState round-trip mismatch seed=$seed", sm, rebuilt)
        }

        // 3. Procedural 3D meshes: Mirror Cube (26 pieces) & Mastermorphix (26 pillowed zongzi pieces, 40 curved stickers, compact radius <= 1.90f)
        val mirrorPieces = ShapeModMeshBuilder.buildMirrorPieces().filterNotNull()
        assertEquals("Expected 26 Mirror Cube pieces", 26, mirrorPieces.size)
        val morphPieces = ShapeModMeshBuilder.buildMastermorphixPieces().filterNotNull()
        assertEquals("Expected 26 Mastermorphix pieces", 26, morphPieces.size)
        val morphCore = ShapeModMeshBuilder.buildMastermorphixCoreMesh()
        assertTrue("Expected non-empty Mastermorphix core mesh", morphCore.vertexCount > 0)
        val morphColorKeys = morphPieces.flatMap { p -> p.stickers.map { it.first.joinToString(",") } }.toSet()
        assertEquals("Expected all 4 Mastermorphix face colors", 4, morphColorKeys.size)
        val colorCounts = mutableMapOf<String, Int>()
        var maxMorphRadius = 0f
        for (piece in morphPieces) {
            assertTrue("Mastermorphix piece body must be non-empty", piece.bodyMesh.vertexCount > 0)
            assertTrue("Mastermorphix piece must have at least 1 sticker", piece.stickers.isNotEmpty())
            val bvb = piece.bodyMesh.vertexBuffer.duplicate().apply { position(0) }
            while (bvb.remaining() >= 3) {
                val x = bvb.get(); val y = bvb.get(); val z = bvb.get()
                val r = kotlin.math.sqrt(x * x + y * y + z * z)
                if (r > maxMorphRadius) maxMorphRadius = r
            }
            for ((col, sm) in piece.stickers) {
                val key = col.joinToString(",")
                colorCounts[key] = (colorCounts[key] ?: 0) + 1
                assertTrue("Mastermorphix sticker mesh must be non-empty", sm.vertexCount > 0)
                val svb = sm.vertexBuffer.duplicate().apply { position(0) }
                while (svb.remaining() >= 3) {
                    val x = svb.get(); val y = svb.get(); val z = svb.get()
                    val r = kotlin.math.sqrt(x * x + y * y + z * z)
                    if (r > maxMorphRadius) maxMorphRadius = r
                }
            }
        }
        assertEquals("Expected 40 total Mastermorphix stickers", 40, colorCounts.values.sum())
        for ((k, cnt) in colorCounts) {
            assertEquals("Expected 10 stickers for Mastermorphix color $k", 10, cnt)
        }
        assertTrue(
            "Expected scaled Mastermorphix radius in 2.15..2.40f, got $maxMorphRadius",
            maxMorphRadius in 2.15f..2.40f
        )

        // 4. Mirror Cube & Mastermorphix solvers: 20/20 random 25-move scrambles
        StandardCubeSolver.warmup()
        ShapeModSolver.warmup()
        var totalMirrorQ = 0
        var totalMorphQ = 0
        val count = 20
        val t0 = System.nanoTime()
        for (i in 0 until count) {
            val moves = CubeState.randomQuarterTurnScramble(length = 25, size = 3, random = Random(14200 + i))
            val scrambled = SuperCube3x3State.SOLVED.applyMoves(moves)

            val mRes = ShapeModSolver.solveMirrorCube(scrambled)
            assertTrue("Expected Success for Mirror seed=$i, got $mRes", mRes is SolveResult.Success)
            val mOk = mRes as SolveResult.Success
            assertTrue("Mirror solution failed seed=$i", scrambled.applyMoves(mOk.moves).isMirrorSolved())
            totalMirrorQ += mOk.moves.size

            val mmRes = ShapeModSolver.solveMastermorphix(scrambled)
            assertTrue("Expected Success for Mastermorphix seed=$i, got $mmRes", mmRes is SolveResult.Success)
            val mmOk = mmRes as SolveResult.Success
            assertTrue("Mastermorphix solution failed seed=$i", scrambled.applyMoves(mmOk.moves).isMastermorphixSolved())
            totalMorphQ += mmOk.moves.size
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        println("ShapeModSolver ${count}x: Mirror avg=${totalMirrorQ.toDouble() / count} QTM, Mastermorphix avg=${totalMorphQ.toDouble() / count} QTM, total=${elapsedMs}ms")

        // 5. 3x3 AlgorithmLibrary sync demo on SuperCube3x3State (all LBL + CFOP)
        for (entry in AlgorithmLibrary.ALL) {
            val smSetup = SuperCube3x3State.SOLVED.applyMoves(entry.moves.reversed().map { it.inverse() })
            assertTrue(
                "Sync demo failed for algorithm ${entry.id}",
                smSetup.applyMoves(entry.quarterMoves).isMastermorphixSolved()
            )
        }
    }
}
