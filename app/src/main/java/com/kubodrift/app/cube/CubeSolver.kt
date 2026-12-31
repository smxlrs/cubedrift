package com.kubodrift.app.cube

import com.kubodrift.app.data.MoveMetric
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class StageKind {
    CENTERS,
    EDGES,
    REDUCED,
    REDUCED_PARITY
}

data class SolutionStage(
    val title: String,
    val startStepIndex: Int,
    val endStepIndexExclusive: Int,
    val kind: StageKind = StageKind.REDUCED
)

sealed interface SolveResult {
    data class Success(
        val moves: List<CubeMove>,
        val elapsedMs: Long,
        val stages: List<SolutionStage> = emptyList()
    ) : SolveResult
    data object AlreadySolved : SolveResult
    data class Error(val code: Int, val message: String) : SolveResult
}

object CubeSolver {
    @Volatile
    private var warmedUp = false

    suspend fun warmup() = withContext(Dispatchers.Default) {
        if (!warmedUp) {
            StandardCubeSolver.warmup()
            warmedUp = true
        }
    }

    suspend fun solve(
        state: CubeState,
        moveMetric: MoveMetric = MoveMetric.HTM
    ): SolveResult = withContext(Dispatchers.Default) {
        val rawResult = when (state.size) {
            2 -> PocketCubeSolver.solve(state)
            3 -> solve3x3(state, moveMetric)
            4 -> {
                if (!warmedUp) {
                    StandardCubeSolver.warmup()
                    warmedUp = true
                }
                RevengeCubeSolver.solve(state)
            }
            5 -> {
                if (!warmedUp) {
                    StandardCubeSolver.warmup()
                    warmedUp = true
                }
                ProfessorCubeSolver.solve(state)
            }
            6, 7 -> {
                if (!warmedUp) {
                    StandardCubeSolver.warmup()
                    warmedUp = true
                }
                BigCubeSolver.solve(state)
            }
            else -> SolveResult.Error(-1, "暂不支持 ${state.size} 阶魔方")
        }
        if (state.size != 3 && rawResult is SolveResult.Success) {
            val (formattedMoves, formattedStages) = CubeMove.formatForMetric(
                rawResult.moves,
                rawResult.stages,
                moveMetric
            )
            rawResult.copy(moves = formattedMoves, stages = formattedStages)
        } else {
            rawResult
        }
    }

    private fun solve3x3(state: CubeState, moveMetric: MoveMetric): SolveResult {
        val t0 = System.nanoTime()

        // Fast pre-check: distinct centers
        val centers = CubeFace.entries.map { state.get(it.centerIndex) }.toSet()
        if (centers.size != 6) {
            return SolveResult.Error(
                code = 1,
                message = "6 个面的中心块颜色必须各不相同，请检查中心色"
            )
        }

        // Fast pre-check: exactly 9 stickers per color
        val counts = state.colorCounts()
        val mismatched = CubeColor.entries.filter { (counts[it] ?: 0) != 9 }
        if (mismatched.isNotEmpty()) {
            val detail = mismatched.joinToString("、") { "${it.displayName}${counts[it] ?: 0}/9" }
            return SolveResult.Error(
                code = 1,
                message = "每种颜色必须恰好 9 格，当前：$detail"
            )
        }

        if (state.isSolved()) {
            return SolveResult.AlreadySolved
        }

        if (!warmedUp) {
            StandardCubeSolver.warmup()
            warmedUp = true
        }

        val result = StandardCubeSolver.solve(state, optimizeQtm = (moveMetric == MoveMetric.QTM))
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L

        return when (result) {
            StandardCubeSolver.RawResult.AlreadySolved -> SolveResult.AlreadySolved
            is StandardCubeSolver.RawResult.Error -> SolveResult.Error(
                code = result.code,
                message = translateError(result.code)
            )
            is StandardCubeSolver.RawResult.Success -> {
                val (moves, _) = CubeMove.formatForMetric(result.moves, emptyList(), moveMetric)
                if (moves.isEmpty()) SolveResult.AlreadySolved
                else SolveResult.Success(moves = moves, elapsedMs = elapsedMs)
            }
        }
    }

    fun translateError(code: Int): String = when (code) {
        1 -> "颜色数量有误，请确保每种颜色恰好 9 格且 6 个中心块各不相同"
        2 -> "棱块组合异常（12 个棱块未唯一匹配），请重点核对边中色块"
        3 -> "检测到单个棱块翻转（物理上无法还原），请检查棱块颜色是否录入有误"
        4 -> "角块组合异常（8 个角块未唯一匹配），请重点核对四个角的色块"
        5 -> "检测到单个角块扭转（物理上无法还原），请检查是否有角块颜色录反"
        6 -> "奇偶校验错误（疑似两块棱/角互换），请核对相近色（如红/橙、白/黄）"
        7 -> "在最大步数内未找到解法，请重试"
        8 -> "求解超时，请稍后再试"
        else -> "魔方状态无法求解，请检查颜色录入是否正确"
    }
}
