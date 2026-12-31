package com.kubodrift.app.cube

/**
 * All supported twisty puzzles in KuboDrift.
 * IDs 2..5 map directly to NxN cube orders; 10+ map to non-cubic puzzles.
 */
enum class PuzzleType(val id: Int) {
    CUBE_2(2),
    CUBE_3(3),
    CUBE_4(4),
    CUBE_5(5),
    CUBE_6(6),
    CUBE_7(7),
    PYRAMINX(10),
    SKEWB(11),
    MEGAMINX(12),
    SQUARE_1(13),
    MIRROR_CUBE(14),
    MASTERMORPHIX(15);

    val isNxN: Boolean get() = id in 2..7
    val cubeSize: Int get() = if (isNxN) id else 3
    val supportsCameraScan: Boolean get() = this !in setOf(SQUARE_1, MIRROR_CUBE, MASTERMORPHIX)
    val isShapeMod3x3: Boolean get() = this == MIRROR_CUBE || this == MASTERMORPHIX

    /** Puzzles whose canonical orientation has White U / Yellow D opposite faces. */
    val supportsTopFacePreference: Boolean
        get() = isNxN || this == SKEWB || this == SQUARE_1

    companion object {
        fun fromId(id: Int): PuzzleType = entries.firstOrNull { it.id == id } ?: CUBE_3
        fun fromCubeSize(size: Int): PuzzleType = fromId(size)
    }
}
