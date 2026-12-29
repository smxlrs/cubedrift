package com.kubodrift.app.cube

import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State

/**
 * Curated mathematically verified 3x3 Rubik's Cube patterns.
 * Every pattern builds cleanly from [CubeState.SOLVED] and expands to 90° quarter-turns
 * for smooth step-by-step 3D playback.
 */
data class CubePattern(
    val id: String,
    val notation: String
) {
    val moves: List<CubeMove> = CubeMove.parseSequence(notation)
    val quarterMoves: List<CubeMove> = moves.flatMap { it.expandToQuarterTurns() }
    val previewState: CubeState = CubeState.SOLVED.applyMoves(moves)
}

/**
 * Universal curated pattern entry supporting all 12 puzzle types.
 * Move sequences and preview states are parsed lazily per puzzle type.
 */
data class PuzzlePattern(
    val id: String,
    val puzzleType: PuzzleType,
    val notation: String
) {
    val cubeMoves: List<CubeMove> by lazy {
        if (puzzleType.isNxN || puzzleType.isShapeMod3x3) CubeMove.parseSequence(notation) else emptyList()
    }
    val quarterMoves: List<CubeMove> by lazy {
        cubeMoves.flatMap { it.expandToQuarterTurns() }
    }
    val pyraminxMoves: List<PyraminxMove> by lazy {
        if (puzzleType == PuzzleType.PYRAMINX) PyraminxMove.parseSequence(notation) else emptyList()
    }
    val skewbMoves: List<SkewbMove> by lazy {
        if (puzzleType == PuzzleType.SKEWB) SkewbMove.parseSequence(notation) else emptyList()
    }
    val megaminxMoves: List<MegaminxMove> by lazy {
        if (puzzleType == PuzzleType.MEGAMINX) MegaminxMove.parseSequence(notation) else emptyList()
    }
    val square1Moves: List<Square1Move> by lazy {
        if (puzzleType == PuzzleType.SQUARE_1) Square1Move.parseSequence(notation) else emptyList()
    }
    val moveCount: Int
        get() = when {
            puzzleType.isNxN || puzzleType.isShapeMod3x3 -> cubeMoves.size
            puzzleType == PuzzleType.PYRAMINX -> pyraminxMoves.size
            puzzleType == PuzzleType.SKEWB -> skewbMoves.size
            puzzleType == PuzzleType.MEGAMINX -> megaminxMoves.size
            puzzleType == PuzzleType.SQUARE_1 -> square1Moves.size
            else -> 0
        }
    val nxnPreviewState: CubeState by lazy {
        CubeState.solved(puzzleType.cubeSize).applyMoves(cubeMoves)
    }
    val shapeModPreviewState: SuperCube3x3State by lazy {
        SuperCube3x3State.SOLVED.applyMoves(cubeMoves)
    }
    val pyraminxPreviewState: PyraminxState by lazy {
        PyraminxState.SOLVED.applyMoves(pyraminxMoves)
    }
    val skewbPreviewState: SkewbState by lazy {
        SkewbState.SOLVED.applyMoves(skewbMoves)
    }
    val megaminxPreviewState: MegaminxState by lazy {
        MegaminxState.SOLVED.applyMoves(megaminxMoves)
    }
    val square1PreviewState: Square1State by lazy {
        Square1State.SOLVED.applyMoves(square1Moves)
    }
}

object CubePatterns {
    val ALL: List<CubePattern> by lazy {
        listOf(
            CubePattern(
                id = "checkerboard",
                notation = "U2 D2 R2 L2 F2 B2"
            ),
            CubePattern(
                id = "six_spots",
                notation = "U D' R L' F B' U D'"
            ),
            CubePattern(
                id = "cube_in_cube",
                notation = "F L F U' R U F2 L2 U' L' B D' B' L2 U"
            ),
            CubePattern(
                id = "cube_in_cube_in_cube",
                notation = "U' L' U' F' R2 B' R F U B2 U B' L U' F U R F'"
            ),
            CubePattern(
                id = "superflip",
                notation = "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2"
            ),
            CubePattern(
                id = "six_t",
                notation = "F2 R2 U2 F' B D2 L2 F B"
            ),
            CubePattern(
                id = "tetris",
                notation = "L R F B U' D' L' R'"
            ),
            CubePattern(
                id = "cross",
                notation = "U F B' L2 U2 L2 F' B U2 L2 U"
            ),
            CubePattern(
                id = "anaconda",
                notation = "L U B' U' R L' B R' F B' D R D' F'"
            ),
            CubePattern(
                id = "four_spots",
                notation = "F2 B2 U D' R2 L2 U D'"
            )
        )
    }

    private val BY_PUZZLE: Map<PuzzleType, List<PuzzlePattern>> by lazy {
        mapOf(
            PuzzleType.CUBE_2 to listOf(
                PuzzlePattern("2x2_checkerboard", PuzzleType.CUBE_2, "R2 F2 R2 U2"),
                PuzzlePattern("2x2_bars", PuzzleType.CUBE_2, "R2 F2 U2"),
                PuzzlePattern("2x2_twister", PuzzleType.CUBE_2, "F R' F' R U R U' R'"),
                PuzzlePattern("2x2_zigzag", PuzzleType.CUBE_2, "R U' R' F R' F' R")
            ),
            PuzzleType.CUBE_3 to ALL.map { PuzzlePattern(it.id, PuzzleType.CUBE_3, it.notation) },
            PuzzleType.CUBE_4 to listOf(
                PuzzlePattern("4x4_checkerboard", PuzzleType.CUBE_4, "R2 2L2 U2 2D2 F2 2B2"),
                PuzzlePattern("4x4_big_checker", PuzzleType.CUBE_4, "Rw2 Uw2 Fw2"),
                PuzzlePattern("4x4_center_spots", PuzzleType.CUBE_4, "2U 2D' 2R 2L' 2F 2B' 2U 2D'"),
                PuzzlePattern("4x4_cube_in_cube", PuzzleType.CUBE_4, "Fw Lw Fw Uw' Rw Uw Fw2 Lw2 Uw' Lw' Bw Dw' Bw' Lw2 Uw"),
                PuzzlePattern("4x4_stripes", PuzzleType.CUBE_4, "Rw2 Uw2 Fw2 R2 U2 F2")
            ),
            PuzzleType.CUBE_5 to listOf(
                PuzzlePattern("5x5_checkerboard", PuzzleType.CUBE_5, "2R2 2L2 2U2 2D2 2F2 2B2"),
                PuzzlePattern("5x5_cross", PuzzleType.CUBE_5, "Rw2 Lw2 Uw2 Dw2 Fw2 Bw2"),
                PuzzlePattern("5x5_bullseye", PuzzleType.CUBE_5, "Uw Dw' Rw Lw' Fw Bw' Uw Dw'"),
                PuzzlePattern("5x5_nested_spots", PuzzleType.CUBE_5, "2U 2D' 2R 2L' 2F 2B' 2U 2D' U D' R L' F B' U D'"),
                PuzzlePattern("5x5_cube_in_cube", PuzzleType.CUBE_5, "F L F U' R U F2 L2 U' L' B D' B' L2 U Fw Lw Fw Uw' Rw Uw Fw2 Lw2 Uw' Lw' Bw Dw' Bw' Lw2 Uw")
            ),
            PuzzleType.CUBE_6 to listOf(
                PuzzlePattern("6x6_checkerboard", PuzzleType.CUBE_6, "R2 2L2 3R2 U2 2D2 3U2 F2 2B2 3F2"),
                PuzzlePattern("6x6_quad_checker", PuzzleType.CUBE_6, "3Rw2 3Uw2 3Fw2"),
                PuzzlePattern("6x6_nested_spots", PuzzleType.CUBE_6, "3U 3D' 3R 3L' 3F 3B' 3U 3D' 2U 2D' 2R 2L' 2F 2B' 2U 2D'"),
                PuzzlePattern("6x6_cube_in_cube", PuzzleType.CUBE_6, "3Fw 3Lw 3Fw 3Uw' 3Rw 3Uw 3Fw2 3Lw2 3Uw' 3Lw' 3Bw 3Dw' 3Bw' 3Lw2 3Uw")
            ),
            PuzzleType.CUBE_7 to listOf(
                PuzzlePattern("7x7_checkerboard", PuzzleType.CUBE_7, "R2 L2 3R2 3L2 U2 D2 3U2 3D2 F2 B2 3F2 3B2"),
                PuzzlePattern("7x7_cross", PuzzleType.CUBE_7, "3Rw2 3Lw2 3Uw2 3Dw2 3Fw2 3Bw2"),
                PuzzlePattern("7x7_nested_spots", PuzzleType.CUBE_7, "3U 3D' 3R 3L' 3F 3B' 3U 3D' 2U 2D' 2R 2L' 2F 2B' 2U 2D' U D' R L' F B' U D'"),
                PuzzlePattern("7x7_cube_in_cube", PuzzleType.CUBE_7, "3Fw 3Lw 3Fw 3Uw' 3Rw 3Uw 3Fw2 3Lw2 3Uw' 3Lw' 3Bw 3Dw' 3Bw' 3Lw2 3Uw")
            ),
            PuzzleType.PYRAMINX to listOf(
                PuzzlePattern("pyra_tips", PuzzleType.PYRAMINX, "u r l b"),
                PuzzlePattern("pyra_edge_flip", PuzzleType.PYRAMINX, "R' L R L' U L' U' L"),
                PuzzlePattern("pyra_checker", PuzzleType.PYRAMINX, "U L' R B' U' L R' B"),
                PuzzlePattern("pyra_triforce", PuzzleType.PYRAMINX, "R' L R L' U' R' U R u' r l' b")
            ),
            PuzzleType.SKEWB to listOf(
                PuzzlePattern("skewb_four_centers", PuzzleType.SKEWB, "R' L R L' R' L R L'"),
                PuzzlePattern("skewb_six_spots", PuzzleType.SKEWB, "R' L R L' U' B U B'"),
                PuzzlePattern("skewb_pinwheel", PuzzleType.SKEWB, "U R' L B U' R L' B'"),
                PuzzlePattern("skewb_spiral", PuzzleType.SKEWB, "R' L R L' B' R B R'")
            ),
            PuzzleType.MEGAMINX to listOf(
                PuzzlePattern("mega_star", PuzzleType.MEGAMINX, "U F R BR BL L U' F' R' BR' BL' L'"),
                PuzzlePattern("mega_flower", PuzzleType.MEGAMINX, "U R U' R' F' U F U' R U' R' F' U F"),
                PuzzlePattern("mega_checker", PuzzleType.MEGAMINX, "U U F F R R BR BR BL BL L L"),
                PuzzlePattern("mega_belt", PuzzleType.MEGAMINX, "F R' BR BL' L F' R BR' BL L'")
            ),
            PuzzleType.SQUARE_1 to listOf(
                PuzzlePattern("sq1_ud_swap", PuzzleType.SQUARE_1, "/ (6, 6) /"),
                PuzzlePattern("sq1_equator_flip", PuzzleType.SQUARE_1, "(-1, 0) / (6, 0) / (6, 0) / (-5, 0)"),
                PuzzlePattern("sq1_kite_scallop", PuzzleType.SQUARE_1, "/"),
                PuzzlePattern("sq1_barrel", PuzzleType.SQUARE_1, "/ (3, 3) /")
            ),
            PuzzleType.MIRROR_CUBE to listOf(
                PuzzlePattern("mirror_checkerboard", PuzzleType.MIRROR_CUBE, "U2 D2 R2 L2 F2 B2"),
                PuzzlePattern("mirror_cube_in_cube", PuzzleType.MIRROR_CUBE, "F L F U' R U F2 L2 U' L' B D' B' L2 U"),
                PuzzlePattern("mirror_six_spots", PuzzleType.MIRROR_CUBE, "U D' R L' F B' U D'"),
                PuzzlePattern("mirror_superflip", PuzzleType.MIRROR_CUBE, "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2"),
                PuzzlePattern("mirror_anaconda", PuzzleType.MIRROR_CUBE, "L U B' U' R L' B R' F B' D R D' F'"),
                PuzzlePattern("mirror_tetris", PuzzleType.MIRROR_CUBE, "L R F B U' D' L' R'")
            ),
            PuzzleType.MASTERMORPHIX to listOf(
                PuzzlePattern("morph_checkerboard", PuzzleType.MASTERMORPHIX, "U2 D2 R2 L2 F2 B2"),
                PuzzlePattern("morph_six_spots", PuzzleType.MASTERMORPHIX, "U D' R L' F B' U D'"),
                PuzzlePattern("morph_lotus", PuzzleType.MASTERMORPHIX, "R U' R' U F' U F U' L' U L"),
                PuzzlePattern("morph_cube_in_cube", PuzzleType.MASTERMORPHIX, "F L F U' R U F2 L2 U' L' B D' B' L2 U"),
                PuzzlePattern("morph_superflip", PuzzleType.MASTERMORPHIX, "U R2 F B R B2 R U2 L B2 R U' D' R2 F R' L B2 U2 F2"),
                PuzzlePattern("morph_twist", PuzzleType.MASTERMORPHIX, "R2 U2 F2 L2 D2 B2")
            )
        )
    }

    val ALL_PUZZLE_PATTERNS: List<PuzzlePattern> by lazy {
        PuzzleType.entries.flatMap { BY_PUZZLE[it].orEmpty() }
    }

    fun forPuzzle(type: PuzzleType): List<PuzzlePattern> = BY_PUZZLE[type].orEmpty()
}
