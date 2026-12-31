package com.kubodrift.app.cube

import com.kubodrift.app.data.MoveMetric

enum class MoveLayer {
    OUTER,
    WIDE,
    INNER,
    WIDE_3,
    INNER_3
}

/**
 * Standard outer turns (2x2/3x3/4x4) plus 4x4 wide (Uw..Bw2) and inner slice (2U..2B2) turns.
 * quarterTurns: +1 = 90° CW looking at face, -1 = 90° CCW, 2 = 180°.
 */
enum class CubeMove(
    val notation: String,
    val face: CubeFace,
    val quarterTurns: Int,
    val instruction: String,
    val layer: MoveLayer = MoveLayer.OUTER
) {
    U("U", CubeFace.U, 1, "顶层顺时针转 90°"),
    U_PRIME("U'", CubeFace.U, -1, "顶层逆时针转 90°"),
    U2("U2", CubeFace.U, 2, "顶层旋转 180°"),

    R("R", CubeFace.R, 1, "右侧顺时针转 90°"),
    R_PRIME("R'", CubeFace.R, -1, "右侧逆时针转 90°"),
    R2("R2", CubeFace.R, 2, "右侧旋转 180°"),

    F("F", CubeFace.F, 1, "前面顺时针转 90°"),
    F_PRIME("F'", CubeFace.F, -1, "前面逆时针转 90°"),
    F2("F2", CubeFace.F, 2, "前面旋转 180°"),

    D("D", CubeFace.D, 1, "底层顺时针转 90°"),
    D_PRIME("D'", CubeFace.D, -1, "底层逆时针转 90°"),
    D2("D2", CubeFace.D, 2, "底层旋转 180°"),

    L("L", CubeFace.L, 1, "左侧顺时针转 90°"),
    L_PRIME("L'", CubeFace.L, -1, "左侧逆时针转 90°"),
    L2("L2", CubeFace.L, 2, "左侧旋转 180°"),

    B("B", CubeFace.B, 1, "背面顺时针转 90°"),
    B_PRIME("B'", CubeFace.B, -1, "背面逆时针转 90°"),
    B2("B2", CubeFace.B, 2, "背面旋转 180°"),

    // 4x4 wide (two outer layers) moves
    UW("Uw", CubeFace.U, 1, "顶两层顺时针转 90°", MoveLayer.WIDE),
    UW_PRIME("Uw'", CubeFace.U, -1, "顶两层逆时针转 90°", MoveLayer.WIDE),
    UW2("Uw2", CubeFace.U, 2, "顶两层旋转 180°", MoveLayer.WIDE),

    RW("Rw", CubeFace.R, 1, "右两层顺时针转 90°", MoveLayer.WIDE),
    RW_PRIME("Rw'", CubeFace.R, -1, "右两层逆时针转 90°", MoveLayer.WIDE),
    RW2("Rw2", CubeFace.R, 2, "右两层旋转 180°", MoveLayer.WIDE),

    FW("Fw", CubeFace.F, 1, "前两层顺时针转 90°", MoveLayer.WIDE),
    FW_PRIME("Fw'", CubeFace.F, -1, "前两层逆时针转 90°", MoveLayer.WIDE),
    FW2("Fw2", CubeFace.F, 2, "前两层旋转 180°", MoveLayer.WIDE),

    DW("Dw", CubeFace.D, 1, "底两层顺时针转 90°", MoveLayer.WIDE),
    DW_PRIME("Dw'", CubeFace.D, -1, "底两层逆时针转 90°", MoveLayer.WIDE),
    DW2("Dw2", CubeFace.D, 2, "底两层旋转 180°", MoveLayer.WIDE),

    LW("Lw", CubeFace.L, 1, "左两层顺时针转 90°", MoveLayer.WIDE),
    LW_PRIME("Lw'", CubeFace.L, -1, "左两层逆时针转 90°", MoveLayer.WIDE),
    LW2("Lw2", CubeFace.L, 2, "左两层旋转 180°", MoveLayer.WIDE),

    BW("Bw", CubeFace.B, 1, "后两层顺时针转 90°", MoveLayer.WIDE),
    BW_PRIME("Bw'", CubeFace.B, -1, "后两层逆时针转 90°", MoveLayer.WIDE),
    BW2("Bw2", CubeFace.B, 2, "后两层旋转 180°", MoveLayer.WIDE),

    // 4x4 inner slice (second layer from face) moves
    U_INNER("2U", CubeFace.U, 1, "顶内层顺时针转 90°", MoveLayer.INNER),
    U_INNER_PRIME("2U'", CubeFace.U, -1, "顶内层逆时针转 90°", MoveLayer.INNER),
    U_INNER2("2U2", CubeFace.U, 2, "顶内层旋转 180°", MoveLayer.INNER),

    R_INNER("2R", CubeFace.R, 1, "右内层顺时针转 90°", MoveLayer.INNER),
    R_INNER_PRIME("2R'", CubeFace.R, -1, "右内层逆时针转 90°", MoveLayer.INNER),
    R_INNER2("2R2", CubeFace.R, 2, "右内层旋转 180°", MoveLayer.INNER),

    F_INNER("2F", CubeFace.F, 1, "前内层顺时针转 90°", MoveLayer.INNER),
    F_INNER_PRIME("2F'", CubeFace.F, -1, "前内层逆时针转 90°", MoveLayer.INNER),
    F_INNER2("2F2", CubeFace.F, 2, "前内层旋转 180°", MoveLayer.INNER),

    D_INNER("2D", CubeFace.D, 1, "底内层顺时针转 90°", MoveLayer.INNER),
    D_INNER_PRIME("2D'", CubeFace.D, -1, "底内层逆时针转 90°", MoveLayer.INNER),
    D_INNER2("2D2", CubeFace.D, 2, "底内层旋转 180°", MoveLayer.INNER),

    L_INNER("2L", CubeFace.L, 1, "左内层顺时针转 90°", MoveLayer.INNER),
    L_INNER_PRIME("2L'", CubeFace.L, -1, "左内层逆时针转 90°", MoveLayer.INNER),
    L_INNER2("2L2", CubeFace.L, 2, "左内层旋转 180°", MoveLayer.INNER),

    B_INNER("2B", CubeFace.B, 1, "后内层顺时针转 90°", MoveLayer.INNER),
    B_INNER_PRIME("2B'", CubeFace.B, -1, "后内层逆时针转 90°", MoveLayer.INNER),
    B_INNER2("2B2", CubeFace.B, 2, "后内层旋转 180°", MoveLayer.INNER),

    // 6x6 / 7x7 triple-wide (three outer layers) moves
    UW3("3Uw", CubeFace.U, 1, "顶三层顺时针转 90°", MoveLayer.WIDE_3),
    UW3_PRIME("3Uw'", CubeFace.U, -1, "顶三层逆时针转 90°", MoveLayer.WIDE_3),
    UW3_2("3Uw2", CubeFace.U, 2, "顶三层旋转 180°", MoveLayer.WIDE_3),

    RW3("3Rw", CubeFace.R, 1, "右三层顺时针转 90°", MoveLayer.WIDE_3),
    RW3_PRIME("3Rw'", CubeFace.R, -1, "右三层逆时针转 90°", MoveLayer.WIDE_3),
    RW3_2("3Rw2", CubeFace.R, 2, "右三层旋转 180°", MoveLayer.WIDE_3),

    FW3("3Fw", CubeFace.F, 1, "前三层顺时针转 90°", MoveLayer.WIDE_3),
    FW3_PRIME("3Fw'", CubeFace.F, -1, "前三层逆时针转 90°", MoveLayer.WIDE_3),
    FW3_2("3Fw2", CubeFace.F, 2, "前三层旋转 180°", MoveLayer.WIDE_3),

    DW3("3Dw", CubeFace.D, 1, "底三层顺时针转 90°", MoveLayer.WIDE_3),
    DW3_PRIME("3Dw'", CubeFace.D, -1, "底三层逆时针转 90°", MoveLayer.WIDE_3),
    DW3_2("3Dw2", CubeFace.D, 2, "底三层旋转 180°", MoveLayer.WIDE_3),

    LW3("3Lw", CubeFace.L, 1, "左三层顺时针转 90°", MoveLayer.WIDE_3),
    LW3_PRIME("3Lw'", CubeFace.L, -1, "左三层逆时针转 90°", MoveLayer.WIDE_3),
    LW3_2("3Lw2", CubeFace.L, 2, "左三层旋转 180°", MoveLayer.WIDE_3),

    BW3("3Bw", CubeFace.B, 1, "后三层顺时针转 90°", MoveLayer.WIDE_3),
    BW3_PRIME("3Bw'", CubeFace.B, -1, "后三层逆时针转 90°", MoveLayer.WIDE_3),
    BW3_2("3Bw2", CubeFace.B, 2, "后三层旋转 180°", MoveLayer.WIDE_3),

    // 6x6 / 7x7 third inner slice (depth 2 from face) moves
    U_INNER3("3U", CubeFace.U, 1, "顶三内层顺时针转 90°", MoveLayer.INNER_3),
    U_INNER3_PRIME("3U'", CubeFace.U, -1, "顶三内层逆时针转 90°", MoveLayer.INNER_3),
    U_INNER3_2("3U2", CubeFace.U, 2, "顶三内层旋转 180°", MoveLayer.INNER_3),

    R_INNER3("3R", CubeFace.R, 1, "右三内层顺时针转 90°", MoveLayer.INNER_3),
    R_INNER3_PRIME("3R'", CubeFace.R, -1, "右三内层逆时针转 90°", MoveLayer.INNER_3),
    R_INNER3_2("3R2", CubeFace.R, 2, "右三内层旋转 180°", MoveLayer.INNER_3),

    F_INNER3("3F", CubeFace.F, 1, "前三内层顺时针转 90°", MoveLayer.INNER_3),
    F_INNER3_PRIME("3F'", CubeFace.F, -1, "前三内层逆时针转 90°", MoveLayer.INNER_3),
    F_INNER3_2("3F2", CubeFace.F, 2, "前三内层旋转 180°", MoveLayer.INNER_3),

    D_INNER3("3D", CubeFace.D, 1, "底三内层顺时针转 90°", MoveLayer.INNER_3),
    D_INNER3_PRIME("3D'", CubeFace.D, -1, "底三内层逆时针转 90°", MoveLayer.INNER_3),
    D_INNER3_2("3D2", CubeFace.D, 2, "底三内层旋转 180°", MoveLayer.INNER_3),

    L_INNER3("3L", CubeFace.L, 1, "左三内层顺时针转 90°", MoveLayer.INNER_3),
    L_INNER3_PRIME("3L'", CubeFace.L, -1, "左三内层逆时针转 90°", MoveLayer.INNER_3),
    L_INNER3_2("3L2", CubeFace.L, 2, "左三内层旋转 180°", MoveLayer.INNER_3),

    B_INNER3("3B", CubeFace.B, 1, "后三内层顺时针转 90°", MoveLayer.INNER_3),
    B_INNER3_PRIME("3B'", CubeFace.B, -1, "后三内层逆时针转 90°", MoveLayer.INNER_3),
    B_INNER3_2("3B2", CubeFace.B, 2, "后三内层旋转 180°", MoveLayer.INNER_3);

    fun inverse(): CubeMove = when (quarterTurns) {
        2 -> this
        1 -> of(face, layer, -1)
        -1 -> of(face, layer, 1)
        else -> this
    }

    /** Splits any 180° half-turn into two 90° clockwise quarter-turns so animations only turn 90° at a time. */
    fun expandToQuarterTurns(): List<CubeMove> = if (quarterTurns == 2) {
        val single = of(face, layer, 1)
        listOf(single, single)
    } else {
        listOf(this)
    }

    companion object {
        private val byNotation = entries.associateBy { it.notation }
        private val byKey = entries.associateBy { Triple(it.face, it.layer, it.quarterTurns) }

        val OUTER_MOVES: List<CubeMove> = entries.filter { it.layer == MoveLayer.OUTER }
        val OUTER_QUARTER_MOVES: List<CubeMove> = OUTER_MOVES.filter { it.quarterTurns != 2 }
        val WIDE_MOVES: List<CubeMove> = entries.filter { it.layer == MoveLayer.WIDE }
        val INNER_MOVES: List<CubeMove> = entries.filter { it.layer == MoveLayer.INNER }
        val WIDE_3_MOVES: List<CubeMove> = entries.filter { it.layer == MoveLayer.WIDE_3 }
        val INNER_3_MOVES: List<CubeMove> = entries.filter { it.layer == MoveLayer.INNER_3 }

        fun of(face: CubeFace, layer: MoveLayer, quarterTurns: Int): CubeMove {
            val normalized = ((quarterTurns % 4) + 4) % 4
            val qt = when (normalized) {
                1 -> 1
                2 -> 2
                3 -> -1
                else -> error("Invalid quarterTurns: $quarterTurns")
            }
            return byKey[Triple(face, layer, qt)]
                ?: error("Unknown move: $face $layer $quarterTurns")
        }

        fun fromNotation(token: String): CubeMove? = byNotation[token.trim()]

        fun parseSequence(solution: String): List<CubeMove> {
            return solution.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() && !it.startsWith("(") && it != "." }
                .mapNotNull { fromNotation(it) }
        }

        /** Merges adjacent moves on the same (face, layer) modulo 4 so 180° turns count as 1 HTM move. */
        fun compressToHtm(moves: List<CubeMove>): List<CubeMove> {
            if (moves.isEmpty()) return emptyList()
            val out = ArrayList<CubeMove>(moves.size)
            for (m in moves) {
                val add = when (m.quarterTurns) {
                    1 -> 1
                    2 -> 2
                    -1 -> 3
                    else -> 0
                }
                if (add == 0) continue
                if (out.isNotEmpty()) {
                    val last = out[out.lastIndex]
                    if (last.face == m.face && last.layer == m.layer) {
                        val lastAdd = when (last.quarterTurns) {
                            1 -> 1
                            2 -> 2
                            -1 -> 3
                            else -> 0
                        }
                        val sum = (lastAdd + add) % 4
                        if (sum == 0) {
                            out.removeAt(out.lastIndex)
                        } else {
                            val qt = if (sum == 3) -1 else sum
                            out[out.lastIndex] = of(last.face, last.layer, qt)
                        }
                        continue
                    }
                }
                out.add(m)
            }
            return out
        }

        /**
         * Formats moves (and optional stage ranges) according to [metric]:
         * - [MoveMetric.HTM]: merges consecutive same-layer turns so 180° counts as 1 move.
         * - [MoveMetric.QTM]: expands 180° turns into two 90° clockwise quarter-turns.
         */
        fun formatForMetric(
            moves: List<CubeMove>,
            stages: List<SolutionStage> = emptyList(),
            metric: MoveMetric
        ): Pair<List<CubeMove>, List<SolutionStage>> {
            fun transform(seg: List<CubeMove>): List<CubeMove> = when (metric) {
                MoveMetric.HTM -> compressToHtm(seg)
                MoveMetric.QTM -> seg.flatMap { it.expandToQuarterTurns() }
            }
            if (stages.isEmpty()) return transform(moves) to emptyList()

            val outMoves = ArrayList<CubeMove>(moves.size)
            val outStages = ArrayList<SolutionStage>(stages.size)
            var cursor = 0
            for (s in stages) {
                val safeStart = s.startStepIndex.coerceIn(cursor, moves.size)
                val safeEnd = s.endStepIndexExclusive.coerceIn(safeStart, moves.size)
                if (safeStart > cursor) {
                    outMoves.addAll(transform(moves.subList(cursor, safeStart)))
                }
                val startIdx = outMoves.size
                val seg = transform(moves.subList(safeStart, safeEnd))
                if (seg.isNotEmpty()) {
                    outMoves.addAll(seg)
                    outStages.add(s.copy(startStepIndex = startIdx, endStepIndexExclusive = outMoves.size))
                }
                cursor = safeEnd
            }
            if (cursor < moves.size) {
                outMoves.addAll(transform(moves.subList(cursor, moves.size)))
            }
            return outMoves to outStages
        }
    }
}
