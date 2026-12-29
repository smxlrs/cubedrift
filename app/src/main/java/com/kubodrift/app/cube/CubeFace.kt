package com.kubodrift.app.cube

/**
 * The 6 faces in exact Kociemba URFDLB order (9 stickers each, row-major top-left to bottom-right).
 */
enum class CubeFace(
    val offset: Int,
    val label: String,
    val shortCode: String,
    val defaultCenter: CubeColor,
    val topNeighbor: CubeColor,
    val scanRotationToCanonicalDeg: Int,
    val scanHint: String
) {
    U(
        offset = 0,
        label = "顶面",
        shortCode = "U",
        defaultCenter = CubeColor.U,
        topNeighbor = CubeColor.B,
        scanRotationToCanonicalDeg = 0,
        scanHint = "白心朝镜头 · 蓝面朝上"
    ),
    R(
        offset = 9,
        label = "右面",
        shortCode = "R",
        defaultCenter = CubeColor.R,
        topNeighbor = CubeColor.B,
        scanRotationToCanonicalDeg = 90,
        scanHint = "向左翻 90°：红心朝镜头 · 保持蓝面朝上"
    ),
    F(
        offset = 18,
        label = "前面",
        shortCode = "F",
        defaultCenter = CubeColor.F,
        topNeighbor = CubeColor.U,
        scanRotationToCanonicalDeg = 0,
        scanHint = "水平翻至对面：绿心朝镜头 · 保持白面朝上"
    ),
    D(
        offset = 27,
        label = "底面",
        shortCode = "D",
        defaultCenter = CubeColor.D,
        topNeighbor = CubeColor.B,
        scanRotationToCanonicalDeg = 180,
        scanHint = "继续向左翻 90°：黄心朝镜头 · 保持蓝面朝上"
    ),
    L(
        offset = 36,
        label = "左面",
        shortCode = "L",
        defaultCenter = CubeColor.L,
        topNeighbor = CubeColor.B,
        scanRotationToCanonicalDeg = 270,
        scanHint = "继续向左翻 90°：橙心朝镜头 · 保持蓝面朝上"
    ),
    B(
        offset = 45,
        label = "背面",
        shortCode = "B",
        defaultCenter = CubeColor.B,
        topNeighbor = CubeColor.U,
        scanRotationToCanonicalDeg = 0,
        scanHint = "蓝心朝镜头 · 白面朝上"
    );

    val centerIndex: Int get() = offset + 4

    fun offset(size: Int): Int = ordinal * size * size

    fun centerIndex(size: Int): Int = offset(size) + centerLocalIndex(size)

    fun scanHintFor(size: Int): String {
        if (hasFixedCenter(size)) return scanHint
        return centerlessScanHint()
    }

    fun centerlessStepNumber(): Int = when (this) {
        F -> 1
        R -> 2
        B -> 3
        L -> 4
        U -> 5
        D -> 6
    }

    fun centerlessScanHint(): String = when (this) {
        F -> "任意选一面朝向镜头作为第 1 面"
        R -> "保持顶面不变，向左转 90° 扫右侧面"
        B -> "保持顶面不变，继续向左转 90° 扫背面"
        L -> "保持顶面不变，继续向左转 90° 扫左侧面"
        U -> "向左转回第 1 面，再向下翻 90° 扫顶面"
        D -> "从顶面直接向上翻 180° 扫底面"
    }

    fun centerlessTopBadge(): String = when (this) {
        F -> "保持该面朝上（基准顶）"
        R, B, L -> "保持基准顶朝上"
        U -> "顶部朝向原背面"
        D -> "顶部朝向原第 1 面"
    }

    /**
     * Rotates an N×N face captured in physical scan orientation into canonical URFDLB order.
     * Centerless cubes (2×2 and 4×4) use F→R→B→L→U→D capture order where every face is
     * already aligned directly to canonical orientation (0° rotation).
     */
    fun <T> toCanonicalGrid(captured: List<T>, size: Int = 3): List<T> {
        val count = size * size
        require(captured.size == count) { "A ${size}x${size} face must have exactly $count stickers" }
        if (!hasFixedCenter(size)) return captured
        val max = size - 1
        return when (scanRotationToCanonicalDeg) {
            0 -> captured
            90 -> List(count) { idx ->
                val r = idx / size
                val c = idx % size
                captured[(max - c) * size + r]
            }
            180 -> List(count) { idx -> captured[count - 1 - idx] }
            270 -> List(count) { idx ->
                val r = idx / size
                val c = idx % size
                captured[c * size + (max - r)]
            }
            else -> captured
        }
    }

    /**
     * Maps a (row, col) cell displayed in the ManualEdit cross net:
     *              [B 蓝]
     *     [L 橙]   [U 白]   [R 红]   [D 黄]
     *              [F 绿]
     * to its exact canonical local facelet index (0..size*size-1) in URFDLB order.
     */
    fun netDisplayToCanonicalLocal(displayRow: Int, displayCol: Int, size: Int = 3): Int {
        val max = size - 1
        return when (this) {
            U, F -> displayRow * size + displayCol
            L -> (max - displayCol) * size + displayRow
            R -> displayCol * size + (max - displayRow)
            D, B -> size * size - 1 - (displayRow * size + displayCol)
        }
    }

    companion object {
        /** 3×3 scan order: 白 → 红 → 黄 → 橙 → 蓝 → 绿 (U → R → D → L → B → F). */
        val SCAN_ORDER: List<CubeFace> = listOf(U, R, D, L, B, F)

        /** Centerless 2×2 / 4×4 scan order: arbitrary start face then F → R → B → L → U → D. */
        val SCAN_ORDER_CENTERLESS: List<CubeFace> = listOf(F, R, B, L, U, D)

        fun hasFixedCenter(size: Int): Boolean = size % 2 == 1

        fun centerLocalIndex(size: Int): Int = (size * size) / 2

        fun scanOrderFor(size: Int): List<CubeFace> =
            if (hasFixedCenter(size)) SCAN_ORDER else SCAN_ORDER_CENTERLESS
    }
}
