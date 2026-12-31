package com.kubodrift.app

import com.kubodrift.app.cube.AlgorithmLibrary
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgorithmLibraryTest {

    @Test
    fun allPuzzlesHaveRichAndBalancedAlgorithms() {
        val all = AlgorithmLibrary.ALL_PUZZLE_ALGORITHMS
        val ids = all.map { it.id }
        assertEquals("Algorithm IDs must be globally unique", ids.size, ids.toSet().size)

        val complexPuzzles = setOf(
            PuzzleType.CUBE_4,
            PuzzleType.CUBE_5,
            PuzzleType.CUBE_6,
            PuzzleType.CUBE_7,
            PuzzleType.MEGAMINX,
            PuzzleType.SQUARE_1,
            PuzzleType.MIRROR_CUBE,
            PuzzleType.MASTERMORPHIX
        )

        for (puzzle in PuzzleType.entries) {
            val entries = AlgorithmLibrary.forPuzzle(puzzle)
            assertTrue("$puzzle must have beginner entries", entries.any { !it.isAdvanced })
            assertTrue("$puzzle must have advanced entries", entries.any { it.isAdvanced })
            if (puzzle in complexPuzzles) {
                assertTrue(
                    "$puzzle expected >= 18 entries, got ${entries.size}",
                    entries.size >= 18
                )
            }
        }
    }

    @Test
    fun allAlgorithmsParseWithoutDroppedTokensAndRoundTripToSolved() {
        val failures = mutableListOf<String>()
        for (entry in AlgorithmLibrary.ALL_PUZZLE_ALGORITHMS) {
            val rawTokens = entry.notation.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            try {
                when {
                    entry.puzzleType.isNxN -> {
                        if (rawTokens.size != entry.cubeMoves.size) {
                            failures.add("${entry.id} (${entry.puzzleType}) dropped tokens in '${entry.notation}'")
                            continue
                        }
                        val allowedLayers = when (entry.puzzleType.cubeSize) {
                            2, 3 -> setOf(MoveLayer.OUTER)
                            4, 5 -> setOf(MoveLayer.OUTER, MoveLayer.WIDE, MoveLayer.INNER)
                            else -> MoveLayer.entries.toSet()
                        }
                        for (m in entry.cubeMoves) {
                            if (m.layer !in allowedLayers) {
                                failures.add("${entry.id} uses disallowed layer ${m.layer} (${m.notation}) for ${entry.puzzleType}")
                            }
                        }
                        val solved = CubeState.solved(entry.puzzleType.cubeSize)
                        val setup = entry.nxnSetupState
                        if (solved == setup) {
                            failures.add("${entry.id} setupState must not be solved (no-op)")
                        } else if (solved != setup.applyMoves(entry.quarterMoves)) {
                            failures.add("${entry.id} forward quarter moves must restore solved")
                        }
                    }

                    entry.puzzleType.isShapeMod3x3 -> {
                        if (rawTokens.size != entry.cubeMoves.size) {
                            failures.add("${entry.id} (${entry.puzzleType}) dropped tokens in '${entry.notation}'")
                            continue
                        }
                        for (m in entry.cubeMoves) {
                            if (m.layer != MoveLayer.OUTER) {
                                failures.add("${entry.id} must use OUTER moves only, got ${m.notation}")
                            }
                        }
                        val solved = SuperCube3x3State.SOLVED
                        val setup = entry.shapeModSetupState
                        if (solved == setup) {
                            failures.add("${entry.id} setupState must not be solved (no-op)")
                        } else if (solved != setup.applyMoves(entry.quarterMoves)) {
                            failures.add("${entry.id} forward quarter moves must restore SuperCube solved")
                        }
                    }

                    entry.puzzleType == PuzzleType.PYRAMINX -> {
                        if (rawTokens.size != entry.pyraminxMoves.size) {
                            failures.add("${entry.id} dropped Pyraminx tokens in '${entry.notation}'")
                            continue
                        }
                        val setup = entry.pyraminxSetupState
                        if (PyraminxState.SOLVED == setup) {
                            failures.add("${entry.id} Pyraminx setupState must not be solved")
                        } else if (PyraminxState.SOLVED != setup.applyMoves(entry.pyraminxMoves)) {
                            failures.add("${entry.id} must restore Pyraminx solved")
                        }
                    }

                    entry.puzzleType == PuzzleType.SKEWB -> {
                        if (rawTokens.size != entry.skewbMoves.size) {
                            failures.add("${entry.id} dropped Skewb tokens in '${entry.notation}'")
                            continue
                        }
                        val setup = entry.skewbSetupState
                        if (SkewbState.SOLVED == setup) {
                            failures.add("${entry.id} Skewb setupState must not be solved")
                        } else if (SkewbState.SOLVED != setup.applyMoves(entry.skewbMoves)) {
                            failures.add("${entry.id} must restore Skewb solved")
                        }
                    }

                    entry.puzzleType == PuzzleType.MEGAMINX -> {
                        if (rawTokens.size != entry.megaminxMoves.size) {
                            failures.add("${entry.id} dropped Megaminx tokens in '${entry.notation}'")
                            continue
                        }
                        val setup = entry.megaminxSetupState
                        if (MegaminxState.SOLVED == setup) {
                            failures.add("${entry.id} Megaminx setupState must not be solved")
                        } else if (MegaminxState.SOLVED != setup.applyMoves(entry.megaminxMoves)) {
                            failures.add("${entry.id} must restore Megaminx solved")
                        }
                    }

                    entry.puzzleType == PuzzleType.SQUARE_1 -> {
                        val moves = entry.square1Moves
                        if (moves.isEmpty()) {
                            failures.add("${entry.id} must parse non-empty Square-1 moves")
                            continue
                        }
                        val reformatted = moves.joinToString(" ") { it.notation }
                        if (entry.notation.trim() != reformatted) {
                            failures.add("${entry.id} Square-1 notation mismatch: '$reformatted' vs '${entry.notation.trim()}'")
                            continue
                        }
                        var cur = Square1State.SOLVED
                        var ok = true
                        for ((step, m) in moves.reversed().map { it.inverse() }.withIndex()) {
                            if (m is Square1Move.Slice && !cur.canSlice()) {
                                failures.add("${entry.id} reverse setup step $step slice blocked! notation='${entry.notation}'")
                                ok = false
                                break
                            }
                            cur = cur.applyMove(m)
                        }
                        if (!ok) continue
                        if (Square1State.SOLVED == cur) {
                            failures.add("${entry.id} Square-1 setupState must not be solved")
                            continue
                        }
                        for ((step, m) in moves.withIndex()) {
                            if (m is Square1Move.Slice && !cur.canSlice()) {
                                failures.add("${entry.id} forward step $step slice blocked! notation='${entry.notation}'")
                                ok = false
                                break
                            }
                            cur = cur.applyMove(m)
                        }
                        if (ok && Square1State.SOLVED != cur) {
                            failures.add("${entry.id} Square-1 must restore solved")
                        }
                    }
                }
            } catch (t: Throwable) {
                failures.add("${entry.id} threw ${t::class.simpleName}: ${t.message}")
            }
        }
        assertTrue(
            "Algorithm verification failed (${failures.size}):\n" + failures.joinToString("\n"),
            failures.isEmpty()
        )
    }

    @Test
    fun allAlgorithmsHaveEnglishAndChineseLocalization() {
        val en = featureStringsFor(AppLanguage.EN)
        val zh = featureStringsFor(AppLanguage.ZH_CN)
        val zhTw = featureStringsFor(AppLanguage.ZH_TW)

        for (entry in AlgorithmLibrary.ALL_PUZZLE_ALGORITHMS) {
            assertNotEquals("Missing EN name for ${entry.id}", entry.id, en.algName(entry.id))
            assertFalse("Blank EN tip for ${entry.id}", en.algTip(entry.id).isBlank())
            assertNotEquals("Missing ZH_CN name for ${entry.id}", entry.id, zh.algName(entry.id))
            assertFalse("Blank ZH_CN tip for ${entry.id}", zh.algTip(entry.id).isBlank())
            assertNotEquals("Missing ZH_TW name for ${entry.id}", entry.id, zhTw.algName(entry.id))
            assertFalse("Blank ZH_TW tip for ${entry.id}", zhTw.algTip(entry.id).isBlank())
        }
    }
}
