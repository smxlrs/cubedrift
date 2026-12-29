package com.kubodrift.app.cube

import kotlin.random.Random

/**
 * Immutable N×N×N cube state (N in 2, 3, 4) in URFDLB order.
 * Each face has N*N stickers in row-major top-left to bottom-right canonical order.
 */
data class CubeState(val facelets: List<CubeColor>, val size: Int = 3) {

    val faceSize: Int get() = size * size

    init {
        require(size in 2..7) { "Supported cube sizes are 2..7; got $size" }
        val expected = 6 * size * size
        require(facelets.size == expected) {
            "CubeState(${size}x${size}) requires exactly $expected facelets, got ${facelets.size}"
        }
    }

    fun get(index: Int): CubeColor = facelets[index]

    fun get(face: CubeFace, row: Int, col: Int): CubeColor =
        facelets[face.offset(size) + row * size + col]

    fun getFace(face: CubeFace): List<CubeColor> {
        val start = face.offset(size)
        return facelets.subList(start, start + faceSize)
    }

    fun withFacelet(index: Int, color: CubeColor): CubeState {
        if (index !in facelets.indices) return this
        val copy = facelets.toMutableList()
        copy[index] = color
        return CubeState(copy, size)
    }

    fun withFace(face: CubeFace, colors: List<CubeColor>): CubeState {
        require(colors.size == faceSize) { "A ${size}x${size} face must have exactly $faceSize stickers" }
        val copy = facelets.toMutableList()
        val start = face.offset(size)
        for (i in 0 until faceSize) {
            copy[start + i] = colors[i]
        }
        return CubeState(copy, size)
    }

    fun colorCounts(): Map<CubeColor, Int> {
        val counts = CubeColor.entries.associateWith { 0 }.toMutableMap()
        for (c in facelets) {
            counts[c] = (counts[c] ?: 0) + 1
        }
        return counts
    }

    fun toFaceletString(): String = buildString(facelets.size) {
        if (size == 3) {
            // Map each sticker's color to the face whose center shares that color.
            val colorToFaceChar = CubeFace.entries.associate { face ->
                facelets[face.centerIndex] to face.shortCode[0]
            }
            val fallback = colorToFaceChar.size == 6
            for (c in facelets) {
                append(if (fallback) colorToFaceChar[c] ?: c.faceChar else c.faceChar)
            }
        } else {
            for (c in facelets) {
                append(c.faceChar)
            }
        }
    }

    fun isSolved(): Boolean {
        for (face in CubeFace.entries) {
            val start = face.offset(size)
            val ref = facelets[start]
            for (i in 1 until faceSize) {
                if (facelets[start + i] != ref) return false
            }
        }
        return true
    }

    fun applyMove(move: CubeMove): CubeState {
        val cwRepeats = when (move.quarterTurns) {
            1 -> 1
            2 -> 2
            -1 -> 3
            else -> 1
        }
        val arr = facelets.toTypedArray()
        repeat(cwRepeats) {
            applySingleQuarterCW(arr, size, move.face, move.layer)
        }
        return CubeState(arr.toList(), size)
    }

    fun applyMoves(moves: List<CubeMove>): CubeState {
        if (moves.isEmpty()) return this
        val arr = facelets.toTypedArray()
        for (move in moves) {
            val cwRepeats = when (move.quarterTurns) {
                1 -> 1
                2 -> 2
                -1 -> 3
                else -> 1
            }
            repeat(cwRepeats) {
                applySingleQuarterCW(arr, size, move.face, move.layer)
            }
        }
        return CubeState(arr.toList(), size)
    }

    companion object {
        private val SOLVED_CACHE = (2..7).associateWith { n ->
            val fs = n * n
            CubeState(
                List(6 * fs) { idx ->
                    when (idx / fs) {
                        0 -> CubeColor.U
                        1 -> CubeColor.R
                        2 -> CubeColor.F
                        3 -> CubeColor.D
                        4 -> CubeColor.L
                        else -> CubeColor.B
                    }
                },
                size = n
            )
        }

        val SOLVED: CubeState = SOLVED_CACHE.getValue(3)

        fun solved(size: Int): CubeState =
            SOLVED_CACHE[size] ?: error("Unsupported cube size: $size")

        internal fun applySingleQuarterCW(
            a: Array<CubeColor>,
            size: Int,
            face: CubeFace,
            layer: MoveLayer
        ) {
            when (layer) {
                MoveLayer.OUTER -> rotateSliceClockwise(a, size, face, 0)
                MoveLayer.WIDE -> {
                    rotateSliceClockwise(a, size, face, 0)
                    if (size >= 3) rotateSliceClockwise(a, size, face, 1)
                }
                MoveLayer.INNER -> {
                    if (size >= 3) rotateSliceClockwise(a, size, face, 1)
                }
                MoveLayer.WIDE_3 -> {
                    rotateSliceClockwise(a, size, face, 0)
                    if (size >= 3) rotateSliceClockwise(a, size, face, 1)
                    if (size >= 5) rotateSliceClockwise(a, size, face, 2)
                }
                MoveLayer.INNER_3 -> {
                    if (size >= 5) rotateSliceClockwise(a, size, face, 2)
                }
            }
        }

        private fun rotateSliceClockwise(
            a: Array<CubeColor>,
            size: Int,
            face: CubeFace,
            depth: Int
        ) {
            val fs = size * size
            val max = size - 1
            val s = max - depth

            if (depth == 0) {
                val b = face.offset(size)
                val tmp = Array(fs) { a[b + it] }
                for (r in 0 until size) {
                    for (c in 0 until size) {
                        a[b + r * size + c] = tmp[(max - c) * size + r]
                    }
                }
            }

            val uOff = CubeFace.U.offset(size)
            val rOff = CubeFace.R.offset(size)
            val fOff = CubeFace.F.offset(size)
            val dOff = CubeFace.D.offset(size)
            val lOff = CubeFace.L.offset(size)
            val bOff = CubeFace.B.offset(size)

            when (face) {
                CubeFace.U -> {
                    for (c in 0 until size) {
                        cycle(
                            a,
                            fOff + depth * size + c,
                            lOff + depth * size + c,
                            bOff + depth * size + c,
                            rOff + depth * size + c
                        )
                    }
                }
                CubeFace.D -> {
                    for (c in 0 until size) {
                        cycle(
                            a,
                            fOff + s * size + c,
                            rOff + s * size + c,
                            bOff + s * size + c,
                            lOff + s * size + c
                        )
                    }
                }
                CubeFace.R -> {
                    for (r in 0 until size) {
                        cycle(
                            a,
                            fOff + r * size + s,
                            uOff + r * size + s,
                            bOff + (max - r) * size + depth,
                            dOff + r * size + s
                        )
                    }
                }
                CubeFace.L -> {
                    for (r in 0 until size) {
                        cycle(
                            a,
                            uOff + r * size + depth,
                            fOff + r * size + depth,
                            dOff + r * size + depth,
                            bOff + (max - r) * size + s
                        )
                    }
                }
                CubeFace.F -> {
                    for (i in 0 until size) {
                        cycle(
                            a,
                            uOff + s * size + i,
                            rOff + i * size + depth,
                            dOff + depth * size + (max - i),
                            lOff + (max - i) * size + s
                        )
                    }
                }
                CubeFace.B -> {
                    for (i in 0 until size) {
                        cycle(
                            a,
                            uOff + depth * size + (max - i),
                            lOff + i * size + depth,
                            dOff + s * size + i,
                            rOff + (max - i) * size + s
                        )
                    }
                }
            }
        }

        private fun cycle(a: Array<CubeColor>, i1: Int, i2: Int, i3: Int, i4: Int) {
            val tmp = a[i4]
            a[i4] = a[i3]
            a[i3] = a[i2]
            a[i2] = a[i1]
            a[i1] = tmp
        }

        private fun axisOf(face: CubeFace): Int = when (face) {
            CubeFace.U, CubeFace.D -> 0
            CubeFace.R, CubeFace.L -> 1
            CubeFace.F, CubeFace.B -> 2
        }

        fun randomScramble(
            length: Int = 20,
            random: Random = Random.Default,
            size: Int = 3
        ): Pair<CubeState, List<CubeMove>> {
            val moves = randomScrambleMoves(size = size, length = length, quarterTurnsOnly = false, random = random)
            return solved(size).applyMoves(moves) to moves
        }

        /** Generates a real scramble consisting strictly of 90° quarter-turns (never 180°). */
        fun randomQuarterTurnScramble(
            length: Int = 20,
            random: Random = Random.Default,
            size: Int = 3
        ): List<CubeMove> {
            return randomScrambleMoves(size = size, length = length, quarterTurnsOnly = true, random = random)
        }

        private fun randomScrambleMoves(
            size: Int,
            length: Int,
            quarterTurnsOnly: Boolean,
            random: Random
        ): List<CubeMove> {
            val allowedFaces = if (size == 2) {
                listOf(CubeFace.U, CubeFace.R, CubeFace.F)
            } else {
                CubeFace.entries.toList()
            }
            val pool = buildList {
                addAll(CubeMove.OUTER_MOVES.filter { it.face in allowedFaces && (!quarterTurnsOnly || it.quarterTurns != 2) })
                if (size >= 4) {
                    val wideFaces = if (size == 4) {
                        listOf(CubeFace.U, CubeFace.R, CubeFace.F)
                    } else {
                        CubeFace.entries.toList()
                    }
                    addAll(CubeMove.WIDE_MOVES.filter {
                        it.face in wideFaces && (!quarterTurnsOnly || it.quarterTurns != 2)
                    })
                }
                if (size >= 6) {
                    val wide3Faces = if (size == 6) {
                        listOf(CubeFace.U, CubeFace.R, CubeFace.F)
                    } else {
                        CubeFace.entries.toList()
                    }
                    addAll(CubeMove.WIDE_3_MOVES.filter {
                        it.face in wide3Faces && (!quarterTurnsOnly || it.quarterTurns != 2)
                    })
                }
            }
            val moves = ArrayList<CubeMove>(length)
            var lastMove: CubeMove? = null
            var prevFace: CubeFace? = null

            repeat(length) {
                val candidates = pool.filter { m ->
                    val lm = lastMove
                    if (lm != null && m.face == lm.face && m.layer == lm.layer) return@filter false
                    if (lm != null && size != 2 && prevFace != null &&
                        axisOf(m.face) == axisOf(lm.face) &&
                        axisOf(m.face) == axisOf(prevFace!!) &&
                        m.layer == lm.layer
                    ) {
                        return@filter false
                    }
                    true
                }
                val chosen = candidates[random.nextInt(candidates.size)]
                moves.add(chosen)
                prevFace = lastMove?.face
                lastMove = chosen
            }
            return moves
        }
    }
}
