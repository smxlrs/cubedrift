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
                PuzzleAlgorithmEntry("2x2_ort_4", PuzzleType.CUBE_2, AlgorithmCategory.OLL, null, "Ortega", "F R U R' U' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_5", PuzzleType.CUBE_2, AlgorithmCategory.OLL, null, "OLL", "R U2 R' U' R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_6", PuzzleType.CUBE_2, AlgorithmCategory.OLL, null, "OLL", "R2 U2 R U2 R2", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_7", PuzzleType.CUBE_2, AlgorithmCategory.OLL, null, "OLL", "F R U R' U' R U R' U' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("2x2_ort_8", PuzzleType.CUBE_2, AlgorithmCategory.PLL, null, "PBL", "R U' R F2 R' U R'", isAdvanced = true)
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
                PuzzleAlgorithmEntry("4x4_5", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 5, null, "Uw R U' R' Uw'"),
                PuzzleAlgorithmEntry("4x4_6", PuzzleType.CUBE_4, AlgorithmCategory.LBL, 6, null, "R U R' F R' F' R"),
                // L2C / Yau
                PuzzleAlgorithmEntry("4x4_adv_1", PuzzleType.CUBE_4, AlgorithmCategory.F2L, null, "Yau", "Rw U2 Rw' U' Rw U' Rw'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_3", PuzzleType.CUBE_4, AlgorithmCategory.F2L, null, "L2C", "Rw U2 Rw'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_4", PuzzleType.CUBE_4, AlgorithmCategory.F2L, null, "Comm", "2R U 2L' U' 2R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_5", PuzzleType.CUBE_4, AlgorithmCategory.F2L, null, "Yau", "Rw U' Rw' U2 Rw U Rw'", isAdvanced = true),
                // L2E / OLL Parity
                PuzzleAlgorithmEntry("4x4_oll_parity", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "OLL", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_6", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "Pure", "2R U2 2R U2 F2 2R F2 2L' U2 2L U2 2R2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_7", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "L2E", "Uw' R U' R' F' U F Uw", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_8", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "L2E", "Dw R F' U R' F Dw'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_9", PuzzleType.CUBE_4, AlgorithmCategory.OLL, null, "L2E", "Uw2 Rw2 F2 2U2 F2 Rw2 Uw2", isAdvanced = true),
                // PLL Parities
                PuzzleAlgorithmEntry("4x4_pll_parity", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "PLL", "2R2 U2 2R2 Uw2 2R2 Uw2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_2", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "Adj", "R U R' U' 2R2 U2 2R2 Uw2 2R2 Uw2 U R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_10", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "Pure", "2R2 U2 2R2 Uw2 2R2 2U2", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_11", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "Diag", "2R2 U2 2R2 Uw2 2R2 2U2 R U R' U' R' F R2 U' R' U' R U R' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("4x4_adv_12", PuzzleType.CUBE_4, AlgorithmCategory.PLL, null, "W-Adj", "R2 U R2 U' R2 2R2 U2 2R2 Uw2 2R2 2U2 R2 U R2 U' R2", isAdvanced = true)
            ),
            PuzzleType.CUBE_5 to listOf(
                PuzzleAlgorithmEntry("5x5_1", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 1, null, "Rw U Rw'"),
                PuzzleAlgorithmEntry("5x5_2", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 2, null, "Rw U Rw' U Rw U2 Rw'"),
                PuzzleAlgorithmEntry("5x5_3", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 3, null, "R U R' F R' F' R"),
                PuzzleAlgorithmEntry("5x5_4", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 4, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("5x5_5", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 5, null, "Uw R U' R' Uw'"),
                PuzzleAlgorithmEntry("5x5_6", PuzzleType.CUBE_5, AlgorithmCategory.LBL, 6, null, "Rw U2 Rw'"),
                // L2C / Commutators
                PuzzleAlgorithmEntry("5x5_adv_1", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "L2C", "Rw U2 Rw' U' Rw U' Rw'", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_3", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "X-Comm", "2R U 2L' U' 2R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_4", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "T-Comm", "Rw U' 2R' U Rw' U' 2R U", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_5", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "L2C", "Rw U Rw' U' Rw' F Rw F'", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_6", PuzzleType.CUBE_5, AlgorithmCategory.F2L, null, "Bar", "2R U2 2R' U2 2R U2 2R'", isAdvanced = true),
                // L2E / Parity
                PuzzleAlgorithmEntry("5x5_parity", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "Parity", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_2", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "Pure", "Rw' U2 Rw' U2 F2 Rw' F2 Lw U2 Lw' U2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_7", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "In-L2E", "2R U2 2R U2 F2 2R F2 2L' U2 2L U2 2R2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_8", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "L2E", "Uw' R U' R' F' U F Uw", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_9", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "Checker", "Rw2 F2 U2 2R2 U2 F2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_10", PuzzleType.CUBE_5, AlgorithmCategory.OLL, null, "L2E", "Dw R F' U R' F Dw'", isAdvanced = true),
                // Wing Swaps / Finishing
                PuzzleAlgorithmEntry("5x5_adv_11", PuzzleType.CUBE_5, AlgorithmCategory.PLL, null, "Opp", "2R2 U2 2R2 Uw2 2R2 2U2", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_12", PuzzleType.CUBE_5, AlgorithmCategory.PLL, null, "Adj", "R U R' U' 2R2 U2 2R2 Uw2 2R2 2U2 U R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("5x5_adv_13", PuzzleType.CUBE_5, AlgorithmCategory.PLL, null, "3-Cyc", "2R U R' U' 2R' U R U'", isAdvanced = true)
            ),
            PuzzleType.CUBE_6 to listOf(
                PuzzleAlgorithmEntry("6x6_1", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 1, null, "3Rw U 3Rw'"),
                PuzzleAlgorithmEntry("6x6_2", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 2, null, "2R U 3R' U' 2R' U 3R U'"),
                PuzzleAlgorithmEntry("6x6_3", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 3, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("6x6_b4", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 4, null, "3Rw U 3Rw' U 3Rw U2 3Rw'"),
                PuzzleAlgorithmEntry("6x6_b5", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 5, null, "3Uw' R F' U R' F 3Uw"),
                PuzzleAlgorithmEntry("6x6_b6", PuzzleType.CUBE_6, AlgorithmCategory.LBL, 6, null, "Rw U Rw' U Rw U2 Rw'"),
                // 4x4 Centers / Obliques
                PuzzleAlgorithmEntry("6x6_adv_2", PuzzleType.CUBE_6, AlgorithmCategory.F2L, null, "Obliq-L", "3R U 2L' U' 3R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_3", PuzzleType.CUBE_6, AlgorithmCategory.F2L, null, "Obliq-R", "2R U 3L' U' 2R' U 3L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_4", PuzzleType.CUBE_6, AlgorithmCategory.F2L, null, "In-X", "3R U 3L' U' 3R' U 3L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_5", PuzzleType.CUBE_6, AlgorithmCategory.F2L, null, "Out-X", "2R U 2L' U' 2R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_6", PuzzleType.CUBE_6, AlgorithmCategory.F2L, null, "L2C", "3Rw U2 3Rw' U' 3Rw U' 3Rw'", isAdvanced = true),
                // L2E / OLL Parities
                PuzzleAlgorithmEntry("6x6_4", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "Out-OLL", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_1", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "Full-OLL", "3Rw2 B2 U2 3Lw U2 3Rw' U2 3Rw U2 F2 3Rw F2 3Lw' B2 3Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_7", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "In-OLL", "3R2 B2 U2 3L U2 3R' U2 3R U2 F2 3R F2 3L' B2 3R2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_8", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "Pure-O", "2R U2 2R U2 F2 2R F2 2L' U2 2L U2 2R2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_9", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "Pure-I", "3R U2 3R U2 F2 3R F2 3L' U2 3L U2 3R2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_10", PuzzleType.CUBE_6, AlgorithmCategory.OLL, null, "L2E", "3Uw' R U' R' F' U F 3Uw", isAdvanced = true),
                // PLL Parities
                PuzzleAlgorithmEntry("6x6_5", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "Full-PLL", "2R2 3R2 U2 2R2 3R2 3Uw2 2R2 3R2 3Uw2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_11", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "Out-PLL", "2R2 U2 2R2 Uw2 2R2 2U2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_12", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "In-PLL", "3R2 U2 3R2 3Uw2 3R2 3U2", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_13", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "Adj-PLL", "R U R' U' 2R2 3R2 U2 2R2 3R2 3Uw2 2R2 3R2 3Uw2 U R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("6x6_adv_14", PuzzleType.CUBE_6, AlgorithmCategory.PLL, null, "Checker", "3Rw2 F2 U2 3R2 U2 F2 3Rw2", isAdvanced = true)
            ),
            PuzzleType.CUBE_7 to listOf(
                PuzzleAlgorithmEntry("7x7_1", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 1, null, "3Rw U 3Rw'"),
                PuzzleAlgorithmEntry("7x7_2", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 2, null, "2R U 3R' U' 2R' U 3R U'"),
                PuzzleAlgorithmEntry("7x7_3", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 3, null, "3Uw' R F' U R' F 3Uw"),
                PuzzleAlgorithmEntry("7x7_b4", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 4, null, "3Rw U 3Rw' U 3Rw U2 3Rw'"),
                PuzzleAlgorithmEntry("7x7_b5", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 5, null, "Uw' R F' U R' F Uw"),
                PuzzleAlgorithmEntry("7x7_b6", PuzzleType.CUBE_7, AlgorithmCategory.LBL, 6, null, "Rw U Rw' U Rw U2 Rw'"),
                // 5x5 Center Commutators
                PuzzleAlgorithmEntry("7x7_adv_2", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "In-X", "3R U 3L' U' 3R' U 3L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_3", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "Out-X", "2R U 2L' U' 2R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_4", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "Obliq-L", "3R U 2L' U' 3R' U 2L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_5", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "Obliq-R", "2R U 3L' U' 2R' U 3L U'", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_6", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "T-Comm", "3Rw U' 3R' U 3Rw' U' 3R U", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_7", PuzzleType.CUBE_7, AlgorithmCategory.F2L, null, "L2C", "3Rw U2 3Rw' U' 3Rw U' 3Rw'", isAdvanced = true),
                // Wing Orbit Parities & L2E
                PuzzleAlgorithmEntry("7x7_4", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Out-Par", "Rw2 B2 U2 Lw U2 Rw' U2 Rw U2 F2 Rw F2 Lw' B2 Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_5", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Full-Par", "3Rw2 B2 U2 3Lw U2 3Rw' U2 3Rw U2 F2 3Rw F2 3Lw' B2 3Rw2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_8", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "In-Par", "3R2 B2 U2 3L U2 3R' U2 3R U2 F2 3R F2 3L' B2 3R2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_1", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Pure-O", "2R U2 2R U2 F2 2R F2 2L' U2 2L U2 2R2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_9", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "Pure-I", "3R U2 3R U2 F2 3R F2 3L' U2 3L U2 3R2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_10", PuzzleType.CUBE_7, AlgorithmCategory.OLL, null, "L2E", "3Uw' R U' R' F' U F 3Uw", isAdvanced = true),
                // Wing Swaps & Finishing
                PuzzleAlgorithmEntry("7x7_adv_11", PuzzleType.CUBE_7, AlgorithmCategory.PLL, null, "Out-Swp", "2R2 U2 2R2 Uw2 2R2 2U2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_12", PuzzleType.CUBE_7, AlgorithmCategory.PLL, null, "In-Swp", "3R2 U2 3R2 3Uw2 3R2 3U2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_13", PuzzleType.CUBE_7, AlgorithmCategory.PLL, null, "Both-Swp", "2R2 3R2 U2 2R2 3R2 3Uw2 2R2 3R2 3Uw2", isAdvanced = true),
                PuzzleAlgorithmEntry("7x7_adv_14", PuzzleType.CUBE_7, AlgorithmCategory.PLL, null, "Checker", "3Rw2 F2 U2 3R2 U2 F2 3Rw2", isAdvanced = true)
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
                PuzzleAlgorithmEntry("pyra_adv_4", PuzzleType.PYRAMINX, AlgorithmCategory.F2L, null, "L4E", "L' U L U' R U R'", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_5", PuzzleType.PYRAMINX, AlgorithmCategory.PLL, null, "L4E", "L' U' L U' L' U' L", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_6", PuzzleType.PYRAMINX, AlgorithmCategory.OLL, null, "L4E", "R U R' U' R' L R L'", isAdvanced = true),
                PuzzleAlgorithmEntry("pyra_adv_7", PuzzleType.PYRAMINX, AlgorithmCategory.F2L, null, "Keyhole", "L R' L' R U' R U R'", isAdvanced = true)
            ),
            PuzzleType.SKEWB to listOf(
                PuzzleAlgorithmEntry("skewb_1", PuzzleType.SKEWB, AlgorithmCategory.LBL, 1, null, "R' L R L'"),
                PuzzleAlgorithmEntry("skewb_2", PuzzleType.SKEWB, AlgorithmCategory.LBL, 2, null, "R' L R L' R' L R L'"),
                PuzzleAlgorithmEntry("skewb_3", PuzzleType.SKEWB, AlgorithmCategory.LBL, 3, null, "R' L R L' U' L' U L"),
                PuzzleAlgorithmEntry("skewb_4", PuzzleType.SKEWB, AlgorithmCategory.LBL, 4, null, "R' L R L' R' L R L' U R' L R L' R' L R L' U'"),
                PuzzleAlgorithmEntry("skewb_adv_1", PuzzleType.SKEWB, AlgorithmCategory.F2L, null, "Hedge", "L R' L' R", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_2", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "Z-Perm", "R' L R L' R' L R L' R' L R L'", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_3", PuzzleType.SKEWB, AlgorithmCategory.OLL, null, "Peanut", "R' L R L' U R' L R L' U'", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_4", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "Swirl", "L R' L' R U' R' L R L' U", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_5", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "3-Cyc", "R' L R L' U' R' L R L' U", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_6", PuzzleType.SKEWB, AlgorithmCategory.F2L, null, "Back", "B L' B' L", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_7", PuzzleType.SKEWB, AlgorithmCategory.OLL, null, "Pi", "L R' L' R L R' L' R", isAdvanced = true),
                PuzzleAlgorithmEntry("skewb_adv_8", PuzzleType.SKEWB, AlgorithmCategory.PLL, null, "U-Perm", "L R' L' R U L R' L' R U'", isAdvanced = true)
            ),
            PuzzleType.MEGAMINX to listOf(
                PuzzleAlgorithmEntry("mega_1", PuzzleType.MEGAMINX, AlgorithmCategory.LBL, 1, null, "R U R' U'"),
                PuzzleAlgorithmEntry("mega_b2", PuzzleType.MEGAMINX, AlgorithmCategory.LBL, 2, null, "L' U' L U"),
                PuzzleAlgorithmEntry("mega_2", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, 3, null, "F R U R' U' F'"),
                PuzzleAlgorithmEntry("mega_3", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, 4, null, "R U R' U R U' U' R'"),
                PuzzleAlgorithmEntry("mega_4", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, 5, null, "R U R' U' R' F R F'"),
                PuzzleAlgorithmEntry("mega_5", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, 6, null, "R' F' R F R' F' R F"),
                // S2L / EO
                PuzzleAlgorithmEntry("mega_adv_1", PuzzleType.MEGAMINX, AlgorithmCategory.F2L, null, "EO-Bar", "F U R U' R' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_5", PuzzleType.MEGAMINX, AlgorithmCategory.F2L, null, "EO-L", "F R U R' U' R U R' U' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_6", PuzzleType.MEGAMINX, AlgorithmCategory.F2L, null, "S2L-R", "U R U' R' U' F' U F", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_7", PuzzleType.MEGAMINX, AlgorithmCategory.F2L, null, "S2L-L", "U' L' U L U F U' F'", isAdvanced = true),
                // CO
                PuzzleAlgorithmEntry("mega_adv_2", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "Anti", "R U' U' R' U' R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_8", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "D-Sune", "R U R' U R U' R' U R U' U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_9", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "Bowtie", "F R' F' R U R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_10", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "Pi", "R U' U' R' R' U' R R U' R' R' U' U' R", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_11", PuzzleType.MEGAMINX, AlgorithmCategory.OLL, null, "Sune-L", "L' U' L U' L' U U L", isAdvanced = true),
                // EP & CP
                PuzzleAlgorithmEntry("mega_adv_3", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "T-Perm", "R U R' U' R' F R R U' R' U' R U R' F'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_4", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "Ua-EP", "R U' R U R U R U' R' U' R' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_12", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "Ub-EP", "R R U R U R' U' R' U' R' U R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_13", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "Jb-Perm", "R U R' F' R U R' U' R' F R R U' R' U'", isAdvanced = true),
                PuzzleAlgorithmEntry("mega_adv_14", PuzzleType.MEGAMINX, AlgorithmCategory.PLL, null, "CP-Nik", "R U' U' L' U U R' U' U' L U U", isAdvanced = true)
            ),
            PuzzleType.SQUARE_1 to listOf(
                PuzzleAlgorithmEntry("sq1_1", PuzzleType.SQUARE_1, AlgorithmCategory.LBL, 1, null, "(-1, 0) / (1, 1) / (0, -1)"),
                PuzzleAlgorithmEntry("sq1_2", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, 2, null, "/ (3, 0) / (-3, -3) / (0, 3) /"),
                PuzzleAlgorithmEntry("sq1_3", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, 3, null, "/ (-3, 0) / (3, 3) / (0, -3) /"),
                PuzzleAlgorithmEntry("sq1_4", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, 4, null, "/ (6, 0) / (6, 0) / (6, 0)"),
                PuzzleAlgorithmEntry("sq1_5", PuzzleType.SQUARE_1, AlgorithmCategory.LBL, 5, null, "/ (6, 6) /"),
                PuzzleAlgorithmEntry("sq1_6", PuzzleType.SQUARE_1, AlgorithmCategory.LBL, 6, null, "/ (-3, -3) /"),
                // Cubeshape (CS)
                PuzzleAlgorithmEntry("sq1_adv_5", PuzzleType.SQUARE_1, AlgorithmCategory.F2L, null, "CS-Fist", "/ (-3, 3) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_6", PuzzleType.SQUARE_1, AlgorithmCategory.F2L, null, "CS-2S", "/ (-2, 1) / (-3, -3) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_7", PuzzleType.SQUARE_1, AlgorithmCategory.F2L, null, "CS-Kite", "/ (6, 0) / (-3, -3) /", isAdvanced = true),
                // CO & EO
                PuzzleAlgorithmEntry("sq1_adv_1", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, null, "CO", "/ (3, 0) / (-3, 0) / (3, 0) / (-3, 0) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_8", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, null, "EO-Opp", "(-1, 0) / (1, 1) / (6, 0) / (-1, -1) / (1, 0)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_9", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, null, "EO-Adj", "(-1, 0) / (-3, 0) / (4, 1) / (-4, -1) / (3, 0) / (1, 0)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_10", PuzzleType.SQUARE_1, AlgorithmCategory.OLL, null, "CO-UD", "/ (3, 3) / (-3, -3) /", isAdvanced = true),
                // CP & EP
                PuzzleAlgorithmEntry("sq1_adv_2", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "CP-AA", "/ (3, -3) / (-3, 3) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_3", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "EP-M2", "(0, 1) / (-1, -1) / (1, 0)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_4", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "EP-Adj", "/ (3, 0) / (0, 3) / (-3, -3) / (3, 0) / (0, 3)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_11", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "CP-NN", "/ (3, -3) / (3, -3) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_12", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "CP-Top", "/ (3, -3) / (0, 3) / (-3, 0) / (3, 0) / (-3, 0) /", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_13", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "EP-H", "(-1, 0) / (1, 1) / (-3, 0) / (-1, -1) / (3, 0) / (1, 0)", isAdvanced = true),
                PuzzleAlgorithmEntry("sq1_adv_14", PuzzleType.SQUARE_1, AlgorithmCategory.PLL, null, "EP-Opp", "/ (6, 0) / (3, 3) / (6, 0) / (-3, -3) /", isAdvanced = true)
            ),
            PuzzleType.MIRROR_CUBE to listOf(
                PuzzleAlgorithmEntry("mirror_1", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 1, null, "F' U L' U'"),
                PuzzleAlgorithmEntry("mirror_2", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 2, null, "R U R' U'"),
                PuzzleAlgorithmEntry("mirror_3", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 3, null, "U R U' R' U' F' U F"),
                PuzzleAlgorithmEntry("mirror_b4", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 4, null, "U' L' U L U F U' F'"),
                PuzzleAlgorithmEntry("mirror_4", PuzzleType.MIRROR_CUBE, AlgorithmCategory.LBL, 5, null, "R U R' U R U2 R'"),
                PuzzleAlgorithmEntry("mirror_5", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, 6, null, "R U R' U' R' F R2 U' R' U' R U R' F'"),
                // F2L
                PuzzleAlgorithmEntry("mirror_adv_1", PuzzleType.MIRROR_CUBE, AlgorithmCategory.F2L, null, "F2L", "U R U' R' U' F' U F", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_5", PuzzleType.MIRROR_CUBE, AlgorithmCategory.F2L, null, "F2L", "U R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_6", PuzzleType.MIRROR_CUBE, AlgorithmCategory.F2L, null, "F2L", "R U R' U2 R U' R' U R U' R'", isAdvanced = true),
                // OLL
                PuzzleAlgorithmEntry("mirror_adv_2", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "OLL", "R U2 R2 U' R2 U' R2 U2 R", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_7", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "Anti", "R U2 R' U' R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_8", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "H-OLL", "R U R' U R U' R' U R U2 R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_9", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "Head", "R2 D R' U2 R D' R' U2 R'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_10", PuzzleType.MIRROR_CUBE, AlgorithmCategory.OLL, null, "T-OLL", "F R U R' U' F'", isAdvanced = true),
                // PLL
                PuzzleAlgorithmEntry("mirror_adv_3", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "PLL", "R U R' F' R U R' U' R' F R2 U' R' U'", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_4", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "PLL", "R2 U2 R U2 R2 U2 R2 U2 R U2 R2", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_11", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "Ua", "R U' R U R U R U' R' U' R2", isAdvanced = true),
                PuzzleAlgorithmEntry("mirror_adv_12", PuzzleType.MIRROR_CUBE, AlgorithmCategory.PLL, null, "Y-Perm", "F R U' R' U' R U R' F' R U R' U' R' F R F'", isAdvanced = true)
            ),
            PuzzleType.MASTERMORPHIX to listOf(
                PuzzleAlgorithmEntry("morph_1", PuzzleType.MASTERMORPHIX, AlgorithmCategory.LBL, 1, null, "R U R' U'"),
                PuzzleAlgorithmEntry("morph_2", PuzzleType.MASTERMORPHIX, AlgorithmCategory.LBL, 2, null, "U R U' R' U' F' U F"),
                PuzzleAlgorithmEntry("morph_b3", PuzzleType.MASTERMORPHIX, AlgorithmCategory.LBL, 3, null, "U' L' U L U F U' F'"),
                PuzzleAlgorithmEntry("morph_3", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, 4, null, "F R U R' U' F'"),
                PuzzleAlgorithmEntry("morph_4", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, 5, null, "R U R' U R U2 R'"),
                PuzzleAlgorithmEntry("morph_b6", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, 6, null, "U R U' L' U R' U' L"),
                // Center Orientation (Supercube-specific)
                PuzzleAlgorithmEntry("morph_5", PuzzleType.MASTERMORPHIX, AlgorithmCategory.F2L, null, "180°", "U R L U2 R' L' U R L U2 R' L'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_4", PuzzleType.MASTERMORPHIX, AlgorithmCategory.F2L, null, "5×Trig", "R U R' U R U R' U R U R' U R U R' U R U R' U", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_5", PuzzleType.MASTERMORPHIX, AlgorithmCategory.F2L, null, "2×180°", "R' L F2 R L' U2 R' L F2 R L' U2", isAdvanced = true),
                // Orient Tips & Ridges
                PuzzleAlgorithmEntry("morph_adv_2", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Flip", "R' F R F' R' F R F' R' F R F'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_6", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Anti", "R U2 R' U' R U' R'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_7", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Sledge", "R' F R F'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_8", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Hedge", "F R' F' R", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_9", PuzzleType.MASTERMORPHIX, AlgorithmCategory.OLL, null, "Twist", "R' D' R D R' D' R D", isAdvanced = true),
                // Permute Corners & Edges
                PuzzleAlgorithmEntry("morph_adv_1", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "Niklas", "U R U' L' U R' U' L", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_3", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "Ua", "R U' R U R U R U' R' U' R2", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_10", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "Ub", "R2 U R U R' U' R' U' R' U R'", isAdvanced = true),
                PuzzleAlgorithmEntry("morph_adv_11", PuzzleType.MASTERMORPHIX, AlgorithmCategory.PLL, null, "H-Perm", "R2 U2 R U2 R2 U2 R2 U2 R U2 R2", isAdvanced = true)
            )
        )
    }

    val ALL_PUZZLE_ALGORITHMS: List<PuzzleAlgorithmEntry> by lazy {
        PuzzleType.entries.flatMap { BY_PUZZLE[it].orEmpty() }
    }

    fun forPuzzle(type: PuzzleType): List<PuzzleAlgorithmEntry> = BY_PUZZLE[type].orEmpty()
}
