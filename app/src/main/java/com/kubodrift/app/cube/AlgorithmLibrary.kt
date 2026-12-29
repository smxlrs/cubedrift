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

enum class AlgorithmCategory {
    LBL,
    F2L,
    OLL,
    PLL
}

/**
 * Pure outer-face algorithm entry for Beginner LBL Tutorial & CFOP Library.
 * [setupState] is computed as the exact inverse of [moves], guaranteeing that
 * applying [quarterMoves] to [setupState] always lands on [CubeState.SOLVED].
 */
data class AlgorithmEntry(
    val id: String,
    val category: AlgorithmCategory,
    val stepNumber: Int?,
    val code: String,
    val notation: String
) {
    val moves: List<CubeMove> = CubeMove.parseSequence(notation)
    val quarterMoves: List<CubeMove> = moves.flatMap { it.expandToQuarterTurns() }
    val setupState: CubeState = CubeState.SOLVED.applyMoves(moves.reversed().map { it.inverse() })
}

/**
 * Universal tutorial & algorithm entry supporting all 12 puzzle types.
 * Inverse setup states guarantee exact restoration back to `SOLVED`.
 */
data class PuzzleAlgorithmEntry(
    val id: String,
    val puzzleType: PuzzleType,
    val category: AlgorithmCategory,
    val stepNumber: Int?,
    val badgeOverride: String? = null,
    val notation: String,
    val isAdvanced: Boolean = false
) {
    val cubeMoves: List<CubeMove> by lazy {
        if (puzzleType.isNxN || puzzleType.isShapeMod3x3) CubeMove.parseSequence(notation) else emptyList()
    }
    val quarterMoves: List<CubeMove> by lazy {
        cubeMoves.flatMap { it.expandToQuarterTurns() }
    }
    val nxnSetupState: CubeState by lazy {
        CubeState.solved(puzzleType.cubeSize).applyMoves(cubeMoves.reversed().map { it.inverse() })
    }
    val shapeModSetupState: SuperCube3x3State by lazy {
        SuperCube3x3State.SOLVED.applyMoves(cubeMoves.reversed().map { it.inverse() })
    }
    val pyraminxMoves: List<PyraminxMove> by lazy {
        if (puzzleType == PuzzleType.PYRAMINX) PyraminxMove.parseSequence(notation) else emptyList()
    }
    val pyraminxSetupState: PyraminxState by lazy {
        PyraminxState.SOLVED.applyMoves(pyraminxMoves.reversed().map { it.inverse() })
    }
    val skewbMoves: List<SkewbMove> by lazy {
        if (puzzleType == PuzzleType.SKEWB) SkewbMove.parseSequence(notation) else emptyList()
    }
    val skewbSetupState: SkewbState by lazy {
        SkewbState.SOLVED.applyMoves(skewbMoves.reversed().map { it.inverse() })
    }
    val megaminxMoves: List<MegaminxMove> by lazy {
        if (puzzleType == PuzzleType.MEGAMINX) MegaminxMove.parseSequence(notation) else emptyList()
    }
    val megaminxSetupState: MegaminxState by lazy {
        MegaminxState.SOLVED.applyMoves(megaminxMoves.reversed().map { it.inverse() })
    }
    val square1Moves: List<Square1Move> by lazy {
        if (puzzleType == PuzzleType.SQUARE_1) Square1Move.parseSequence(notation) else emptyList()
    }
    val square1SetupState: Square1State by lazy {
        Square1State.SOLVED.applyMoves(square1Moves.reversed().map { it.inverse() })
    }
}

object AlgorithmLibrary {
    val LBL_STEPS: List<AlgorithmEntry> by lazy {
        listOf(
        AlgorithmEntry(
            id = "lbl_1",
            category = AlgorithmCategory.LBL,
            stepNumber = 1,
            code = "01",
            notation = "F' U L' U'"
        ),
        AlgorithmEntry(
            id = "lbl_2",
            category = AlgorithmCategory.LBL,
            stepNumber = 2,
            code = "02",
            notation = "R U R' U'"
        ),
        AlgorithmEntry(
            id = "lbl_3",
            category = AlgorithmCategory.LBL,
            stepNumber = 3,
            code = "03",
            notation = "U R U' R' U' F' U F"
        ),
        AlgorithmEntry(
            id = "lbl_4",
            category = AlgorithmCategory.LBL,
            stepNumber = 4,
            code = "04",
            notation = "F R U R' U' F'"
        ),
        AlgorithmEntry(
            id = "lbl_5",
            category = AlgorithmCategory.LBL,
            stepNumber = 5,
            code = "05",
            notation = "R U R' U R U2 R'"
        ),
        AlgorithmEntry(
            id = "lbl_6",
            category = AlgorithmCategory.LBL,
            stepNumber = 6,
            code = "06",
            notation = "U R U' L' U R' U' L"
        ),
        AlgorithmEntry(
            id = "lbl_7",
            category = AlgorithmCategory.LBL,
            stepNumber = 7,
            code = "07",
            notation = "R U' R U R U R U' R' U' R2"
        )
        )
    }

    val CFOP_ALGORITHMS: List<AlgorithmEntry> by lazy {
        listOf(
        // F2L
        AlgorithmEntry("f2l_1", AlgorithmCategory.F2L, null, "F2L 1", "U R U' R'"),
        AlgorithmEntry("f2l_2", AlgorithmCategory.F2L, null, "F2L 2", "U' F' U F"),
        AlgorithmEntry("f2l_3", AlgorithmCategory.F2L, null, "F2L 3", "R U R' U2 R U' R' U R U' R'"),
        AlgorithmEntry("f2l_4", AlgorithmCategory.F2L, null, "F2L 4", "R U2 R' U' R U R'"),
        // OLL
        AlgorithmEntry("oll_27", AlgorithmCategory.OLL, null, "OLL 27", "R U R' U R U2 R'"),
        AlgorithmEntry("oll_26", AlgorithmCategory.OLL, null, "OLL 26", "R U2 R' U' R U' R'"),
        AlgorithmEntry("oll_21", AlgorithmCategory.OLL, null, "OLL 21", "R U R' U R U' R' U R U2 R'"),
        AlgorithmEntry("oll_22", AlgorithmCategory.OLL, null, "OLL 22", "R U2 R2 U' R2 U' R2 U2 R"),
        AlgorithmEntry("oll_23", AlgorithmCategory.OLL, null, "OLL 23", "R2 D R' U2 R D' R' U2 R'"),
        AlgorithmEntry("oll_25", AlgorithmCategory.OLL, null, "OLL 25", "L F R' F' L' F R F'"),
        AlgorithmEntry("oll_45", AlgorithmCategory.OLL, null, "OLL 45", "F R U R' U' F'"),
        AlgorithmEntry("oll_33", AlgorithmCategory.OLL, null, "OLL 33", "R U R' U' R' F R F'"),
        // PLL
        AlgorithmEntry("pll_t", AlgorithmCategory.PLL, null, "T-Perm", "R U R' U' R' F R2 U' R' U' R U R' F'"),
        AlgorithmEntry("pll_jb", AlgorithmCategory.PLL, null, "Jb-Perm", "R U R' F' R U R' U' R' F R2 U' R' U'"),
        AlgorithmEntry("pll_ua", AlgorithmCategory.PLL, null, "Ua-Perm", "R U' R U R U R U' R' U' R2"),
        AlgorithmEntry("pll_ub", AlgorithmCategory.PLL, null, "Ub-Perm", "R2 U R U R' U' R' U' R' U R'"),
        AlgorithmEntry("pll_h", AlgorithmCategory.PLL, null, "H-Perm", "R2 U2 R U2 R2 U2 R2 U2 R U2 R2"),
        AlgorithmEntry("pll_z", AlgorithmCategory.PLL, null, "Z-Perm", "R' U' R2 U R U R' U' R U R U' R U' R'"),
        AlgorithmEntry("pll_y", AlgorithmCategory.PLL, null, "Y-Perm", "F R U' R' U' R U R' F' R U R' U' R' F R F'"),
        AlgorithmEntry("pll_aa", AlgorithmCategory.PLL, null, "Aa-Perm", "L' B L' F2 L B' L' F2 L2")
        )
    }

    val ALL: List<AlgorithmEntry> by lazy { LBL_STEPS + CFOP_ALGORITHMS }

    private val BY_PUZZLE: Map<PuzzleType, List<PuzzleAlgorithmEntry>> by lazy {
        mapOf(
            PuzzleType.CUBE_2 to listOf(
                PuzzleAlgorithmEntry("2x2_lbl_1", PuzzleType.CUBE_2, AlgorithmCategory.LBL, 1, null, "R U R' U'"),
                PuzzleAlgorithmEntry("2x2_lbl_2", PuzzleType.CUBE_2, AlgorithmCategory.LBL, 2, null, "R U R' U R U2 R'"),
                PuzzleAlgorithmEntry("2x2_lbl_3", PuzzleType.CUBE_2, AlgorithmCategory.LBL, 3, null, "R U R' U' R' F R2 U' R' U' R U R' F'"),
                PuzzleAlgorithmEntry("2x2_lbl_4", PuzzleType.CUBE_2, AlgorithmCategory.LBL, 4, null, "F R U' R' U' R U R' F' R U R' U' R' F R F'"),
                PuzzleAlgorithmEntry("2x2_ort_1", PuzzleType.CUBE_2, AlgorithmCategory.PLL, null, "Ortega", "R2 U' B2 U2 R2 U' R2", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_2", PuzzleType.CUBE_2, AlgorithmCategory.PLL, null, "Ortega", "R2 F2 R2", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_3", PuzzleType.CUBE_2, AlgorithmCategory.PLL, null, "Ortega", "R U R' F' R U R' U' R' F R2 U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_4", PuzzleType.CUBE_2, AlgorithmCategory.OLL, null, "Ortega", "F R U R' U' F'", isAdvanced = true)
            ),
            PuzzleType.CUBE_3 to ALL.map {
                PuzzleAlgorithmEntry(
                    id = it.id,
                    puzzleType = PuzzleType.CUBE_3,
                    category = it.category,
                    stepNumber = it.stepNumber,
                    badgeOverride = null,
                    notation = it.notation,
                    isAdvanced = it.category != AlgorithmCategory.LBL
                )
            },
            PuzzleType.CUBE_4 to listOf(
                PuzzleAlgorithmEntry("4x4_1", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 1, null, "Rw U Rw'"),
                PuzzleAlgorithmEntry("4x4_2", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 2, null, "Rw U Rw' U Rw U2 Rw'"),
                PuzzleAlgorithmEntry("4x4_3", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 3, null, "Uw' R U R' F R' F' R Uw"),
                PuzzleAlgorithmEntry("4x4_4", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 4, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("4x4_oll_parity", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "OLL", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_pll_parity", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "PLL", "2R2 U2 2R2 Uw2 2R2 Uw2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_1", PuzzleType.CUBE_4, AlgorithmCategory.F2L, null, "Yau", "Rw U2 Rw' U' Rw U' Rw'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_2", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "Adj", "R U R' U' 2R2 U2 2R2 Uw2 2R2 Uw2 U R U' R'", isAdvanced = true)
            ),
            PuzzleType.CUBE_5 to listOf(
                PuzzleAlgorithmEntry("5x5_1", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 1, null, "Rw U Rw'"),
                PuzzleAlgorithmEntry("5x5_2", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 2, null, "Rw U Rw' U Rw U2 Rw'"),
                PuzzleAlgorithmEntry("5x5_3", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 3, null, "R U R' F R' F' R"),
                PuzzleAlgorithmEntry("5x5_4", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 4, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("5x5_parity", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "Parity", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_1", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "L2C", "Rw U2 Rw' U' Rw U' Rw'", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_2", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "L2E", "Rw' U2 Rw' U2 F2 Rw' F2 Lw U2 Lw' U2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_3", PuzzleType.CUBE_5, AlgorithmCategory.PLL, null, "Comm", "2R U 2L' U' 2R' U 2L U'", isAdvanced = true)
            ),
            PuzzleType.CUBE_6 to listOf(
                PuzzleAlgorithmEntry("6x6_1", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 1, null, "3Rw U 3Rw'"),
                PuzzleAlgorithmEntry("6x6_2", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 2, null, "2R U 3R' U' 2R' U 3R U'"),
                PuzzleAlgorithmEntry("6x6_3", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 3, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("6x6_b4", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 4, null, "3Rw U 3Rw' U 3Rw U2 3Rw'"),
                PuzzleAlgorithmEntry("6x6_4", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "OLL", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_5", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "PLL", "2R2 3R2 U2 2R2 3R2 3Uw2 2R2 3R2 3Uw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_1", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "Inner", "3Rw2 B2 U2 3Lw U2 3Rw' U2 3Rw U2 F2 3Rw F2 3Lw' B2 3Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_2", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "Comm", "3R U 2L' U' 3R' U 2L U'", isAdvanced = true)
            ),
            PuzzleType.CUBE_7 to listOf(
                PuzzleAlgorithmEntry("7x7_1", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 1, null, "3Rw U 3Rw'"),
                PuzzleAlgorithmEntry("7x7_2", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 2, null, "2R U 3R' U' 2R' U 3R U'"),
                PuzzleAlgorithmEntry("7x7_3", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 3, null, "3Uw' R F' U R' F 3Uw"),
                PuzzleAlgorithmEntry("7x7_b4", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 4, null, "3Rw U 3Rw' U 3Rw U2 3Rw'"),
                PuzzleAlgorithmEntry("7x7_4", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Outer", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_5", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Inner", "3Rw2 B2 U2 3Lw U2 3Rw' U2 3Rw U2 F2 3Rw F2 3Lw' B2 3Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_1", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "L2E", "2R U2 2R U2 F2 2R F2 2L' U2 2L U2 2R2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_2", PuzzleType.CUBE_7, AlgorithmCategory.PLL, null, "Comm", "3R U 3L' U' 3R' U 3L U'", isAdvanced = true)
            ),
            PuzzleType.PYRAMINX to listOf(
                PuzzleAlgorithmEntry("pyra_1", PuzzleType.PYRAMINX, AlgorithmCategory.LBL, 1, null, "u r l b"),
                PuzzleAlgorithmEntry("pyra_2", PuzzleType.PYRAMINX, AlgorithmCategory.LBL, 2, null, "L' U' L"),
                PuzzleAlgorithmEntry("pyra_3", PuzzleType.PYRAMINX, AlgorithmCategory.LBL, 3, null, "R U R' U R U R'"),
                PuzzleAlgorithmEntry("pyra_4", PuzzleType.PYRAMINX, AlgorithmCategory.LBL, 4, null, "R U' R' U' R U' R'"),
                PuzzleAlgorithmEntry("pyra_5", PuzzleType.PYRAMINX, AlgorithmCategory.LBL, 5, null, "R' L R L' U L' U' L"),
                PuzzleAlgorithmEntry("pyra_adv_1", PuzzleType.PYRAMINX, AlgorithmCategory.PLL, null, "L4E", "R' L R L' U' R U R'", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_2", PuzzleType.PYRAMINX, AlgorithmCategory.PLL, null, "L4E", "L R' L' R U L' U' L", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_3", PuzzleType.PYRAMINX, AlgorithmCategory.F2L, null, "L4E", "R U' R' U L' U' L", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_4", PuzzleType.PYRAMINX, AlgorithmCategory.F2L, null, "L4E", "L' U L U' R U R'", isAdvanced = true)
            ),
            PuzzleType.SKEWB to listOf(
                PuzzleAlgorithmEntry("skewb_1", PuzzleType.SKEWB, AlgorithmCategory.LBL, 1, null, "R' L R L'"),
                PuzzleAlgorithmEntry("skewb_2", PuzzleType.SKEWB, AlgorithmCategory.LBL, 2, null, "R' L R L' R' L R L'"),
                PuzzleAlgorithmEntry("skewb_3", PuzzleType.SKEWB, AlgorithmCategory.LBL, 3, null, "R' L R L' U' L' U L"),
                PuzzleAlgorithmEntry("skewb_4", PuzzleType.SKEWB, AlgorithmCategory.LBL, 4, null, "R' L R L' R' L R L' U R' L R L' R' L R L' U'"),
                PuzzleAlgorithmEntry("skewb_adv_1", PuzzleType.SKEWB, AlgorithmCategory.F2L, null, "Hedge", "L R' L' R", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_2", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "Z-Perm", "R' L R L' R' L R L' R' L R L'", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_3", PuzzleType.SKEWB, AlgorithmCategory.OLL, null, "Peanut", "R' L R L' U R' L R L' U'", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_4", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "Swirl", "L R' L' R U' R' L R L' U", isAdvanced = true)
            ),
            PuzzleType.MEGAMINX to listOf(
                PuzzleAlgorithmEntry("mega_1", PuzzleType.MEGAMINX, AlgorithmCategory.LBL, 1, null, "R U R' U'"),
                PuzzleAlgorithmEntry("mega_2", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, 2, null, "F R U R' U' F'"),
                PuzzleAlgorithmEntry("mega_3", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, 3, null, "R U R' U R U' U' R'"),
                PuzzleAlgorithmEntry("mega_4", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, 4, null, "R U R' U' R' F R F'"),
                PuzzleAlgorithmEntry("mega_5", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, 5, null, "R' F' R F R' F' R F"),
                PuzzleAlgorithmEntry("mega_adv_1", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "OLL", "F U R U' R' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_2", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "OLL", "R U' U' R' U' R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_3", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "PLL", "R U R' U' R' F R R U' R' U' R U R' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_4", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "PLL", "R U' R U R U R U' R' U' R' R'", isAdvanced = true)
            ),
            PuzzleType.SQUARE_1 to listOf(
                PuzzleAlgorithmEntry("sq1_1", PuzzleType.SQUARE_1, AlgorithmCategory.LBL, 1, null, "(-1, 0) / (1, 1) / (0, -1)"),
                PuzzleAlgorithmEntry("sq1_2", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, 2, null, "/ (3, 0) / (-3, -3) / (0, 3) /"),
                PuzzleAlgorithmEntry("sq1_3", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, 3, null, "/ (-3, 0) / (3, 3) / (0, -3) /"),
                PuzzleAlgorithmEntry("sq1_4", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, 4, null, "/ (6, 0) / (6, 0) / (6, 0)"),
                PuzzleAlgorithmEntry("sq1_5", PuzzleType.SQUARE_1, AlgorithmCategory.LBL, 5, null, "/ (6, 6) /"),
                PuzzleAlgorithmEntry("sq1_adv_1", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, null, "CO", "/ (3, 0) / (-3, 0) / (3, 0) / (-3, 0) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_2", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "CP", "/ (3, -3) / (-3, 3) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_3", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "EP", "(0, 1) / (-1, -1) / (1, 0)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_4", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "Adj", "/ (3, 0) / (0, 3) / (-3, -3) / (3, 0) / (0, 3)", isAdvanced = true)
            ),
            PuzzleType.MIRROR_CUBE to listOf(
                PuzzleAlgorithmEntry("mirror_1", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 1, null, "F' U L' U'"),
                PuzzleAlgorithmEntry("mirror_2", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 2, null, "R U R' U'"),
                PuzzleAlgorithmEntry("mirror_3", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 3, null, "U R U' R' U' F' U F"),
                PuzzleAlgorithmEntry("mirror_4", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 4, null, "R U R' U R U2 R'"),
                PuzzleAlgorithmEntry("mirror_5", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, 5, null, "R U R' U' R' F R2 U' R' U' R U R' F'"),
                PuzzleAlgorithmEntry("mirror_adv_1", PuzzleType.MIRROR_CUBE, AlgorithmCategory.F2L, null, "F2L", "U R U' R' U' F' U F", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_2", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "OLL", "R U2 R2 U' R2 U' R2 U2 R", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_3", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "PLL", "R U R' F' R U R' U' R' F R2 U' R' U'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_4", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "PLL", "R2 U2 R U2 R2 U2 R2 U2 R U2 R2", isAdvanced = true)
            ),
            PuzzleType.MASTERMORPHIX to listOf(
                PuzzleAlgorithmEntry("morph_1", PuzzleType.MASTERMORPHIX, AlgorithmCategory.LBL, 1, null, "R U R' U'"),
                PuzzleAlgorithmEntry("morph_2", PuzzleType.MASTERMORPHIX, AlgorithmCategory.LBL, 2, null, "U R U' R' U' F' U F"),
                PuzzleAlgorithmEntry("morph_3", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, 3, null, "F R U R' U' F'"),
                PuzzleAlgorithmEntry("morph_4", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, 4, null, "R U R' U R U2 R'"),
                PuzzleAlgorithmEntry("morph_5", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "180°", "U R L U2 R' L' U R L U2 R' L'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_1", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "Niklas", "U R U' L' U R' U' L", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_2", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Flip", "R' F R F' R' F R F' R' F R F'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_3", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "PLL", "R U' R U R U R U' R' U' R2", isAdvanced = true)
            )
        )
    }

    val ALL_PUZZLE_ALGORITHMS: List<PuzzleAlgorithmEntry> by lazy {
        PuzzleType.entries.flatMap { BY_PUZZLE[it].orEmpty() }
    }

    fun forPuzzle(type: PuzzleType): List<PuzzleAlgorithmEntry> = BY_PUZZLE[type].orEmpty()
}
