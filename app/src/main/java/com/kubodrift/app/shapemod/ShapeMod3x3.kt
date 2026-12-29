package com.kubodrift.app.shapemod

import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.MoveLayer

/**
 * Full orientation-tracking 3x3 Supercube state used by Mirror Cube & Mastermorphix.
 *
 * Slots are indexed by `slot = ix * 9 + iy * 3 + iz` for `ix, iy, iz in 0..2`
 * (matching exact OpenGL coordinates x, y, z in {-1, 0, +1}).
 *
 * Every piece stores both its solved slot id (`pieceId[slot] in 0..26`) and its exact
 * element of the 24-element proper cube rotation group (`rotIdx[slot] in 0..23`),
 * enabling collision-free rigid 3D animation and exact Mastermorphix center-spin solving.
 */
class SuperCube3x3State(
    val pieceId: IntArray,
    val rotIdx: IntArray
) {
    init {
        require(pieceId.size == 27 && rotIdx.size == 27) {
            "SuperCube3x3State requires 27 pieceIds and 27 rotIdx entries"
        }
    }

    fun applyMove(move: CubeMove): SuperCube3x3State {
        if (move.layer != MoveLayer.OUTER) return this
        val reps = when (move.quarterTurns) {
            1 -> 1
            2 -> 2
            else -> 3
        }
        val np = pieceId.copyOf()
        val nr = rotIdx.copyOf()
        val tp = IntArray(27)
        val tr = IntArray(27)
        val cwRot = FACE_CW_ROT.getValue(move.face)
        val mat = ROT_INT[cwRot]

        repeat(reps) {
            System.arraycopy(np, 0, tp, 0, 27)
            System.arraycopy(nr, 0, tr, 0, 27)
            for (ix in 0..2) {
                for (iy in 0..2) {
                    for (iz in 0..2) {
                        val inLayer = when (move.face) {
                            CubeFace.U -> iy == 2
                            CubeFace.D -> iy == 0
                            CubeFace.R -> ix == 2
                            CubeFace.L -> ix == 0
                            CubeFace.F -> iz == 2
                            CubeFace.B -> iz == 0
                        }
                        if (!inLayer) continue
                        val x = ix - 1; val y = iy - 1; val z = iz - 1
                        val nx = mat[0] * x + mat[1] * y + mat[2] * z
                        val ny = mat[3] * x + mat[4] * y + mat[5] * z
                        val nz = mat[6] * x + mat[7] * y + mat[8] * z
                        val src = ix * 9 + iy * 3 + iz
                        val dst = (nx + 1) * 9 + (ny + 1) * 3 + (nz + 1)
                        tp[dst] = np[src]
                        tr[dst] = ROT_MUL[cwRot][nr[src]]
                    }
                }
            }
            System.arraycopy(tp, 0, np, 0, 27)
            System.arraycopy(tr, 0, nr, 0, 27)
        }
        return SuperCube3x3State(np, nr)
    }

    fun applyMoves(moves: List<CubeMove>): SuperCube3x3State {
        var cur = this
        for (m in moves) cur = cur.applyMove(m)
        return cur
    }

    /** Returns the CW 90° spin count (0..3) of the center piece on [face] relative to identity. */
    fun centerSpinOf(face: CubeFace): Int {
        val slot = centerSlot(face)
        val r = rotIdx[slot]
        if (r == 0) return 0
        val cw = FACE_CW_ROT.getValue(face)
        var cur = 0
        for (k in 1..3) {
            cur = ROT_MUL[cw][cur]
            if (cur == r) return k
        }
        return 0
    }

    fun centerSpins(): IntArray = IntArray(6) { i -> centerSpinOf(CubeFace.entries[i]) }

    /** Projects piece positions & orientations into a standard 54-sticker 3x3 [CubeState]. */
    fun toCubeState(): CubeState {
        val facelets = Array(54) { CubeColor.U }
        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val slot = ix * 9 + iy * 3 + iz
                    val pid = pieceId[slot]
                    val invR = ROT_INV[rotIdx[slot]]
                    val invM = ROT_INT[invR]
                    val homeX = (pid / 9) - 1
                    val homeY = ((pid % 9) / 3) - 1
                    val homeZ = (pid % 3) - 1

                    fun colorAtNormal(nx: Int, ny: Int, nz: Int): CubeColor {
                        val lx = invM[0] * nx + invM[1] * ny + invM[2] * nz
                        val ly = invM[3] * nx + invM[4] * ny + invM[5] * nz
                        val lz = invM[6] * nx + invM[7] * ny + invM[8] * nz
                        return when {
                            ly == 1 && homeY == 1 -> CubeColor.U
                            ly == -1 && homeY == -1 -> CubeColor.D
                            lz == 1 && homeZ == 1 -> CubeColor.F
                            lz == -1 && homeZ == -1 -> CubeColor.B
                            lx == 1 && homeX == 1 -> CubeColor.R
                            lx == -1 && homeX == -1 -> CubeColor.L
                            else -> CubeColor.U
                        }
                    }

                    if (iy == 2) facelets[CubeFace.U.offset(3) + iz * 3 + ix] = colorAtNormal(0, 1, 0)
                    if (iy == 0) facelets[CubeFace.D.offset(3) + (2 - iz) * 3 + ix] = colorAtNormal(0, -1, 0)
                    if (iz == 2) facelets[CubeFace.F.offset(3) + (2 - iy) * 3 + ix] = colorAtNormal(0, 0, 1)
                    if (iz == 0) facelets[CubeFace.B.offset(3) + (2 - iy) * 3 + (2 - ix)] = colorAtNormal(0, 0, -1)
                    if (ix == 2) facelets[CubeFace.R.offset(3) + (2 - iy) * 3 + (2 - iz)] = colorAtNormal(1, 0, 0)
                    if (ix == 0) facelets[CubeFace.L.offset(3) + (2 - iy) * 3 + iz] = colorAtNormal(-1, 0, 0)
                }
            }
        }
        return CubeState(facelets.toList(), size = 3)
    }

    /** Mirror Cube has invisible center spins, so solved matches 3x3 facelet equality. */
    fun isMirrorSolved(): Boolean = toCubeState().isSolved()

    /** Mastermorphix requires both 3x3 facelets AND all 6 center orientations == identity. */
    fun isMastermorphixSolved(): Boolean {
        if (!toCubeState().isSolved()) return false
        for (face in CubeFace.entries) {
            if (rotIdx[centerSlot(face)] != 0) return false
        }
        return true
    }

    fun isSolved(): Boolean = isMastermorphixSolved()

    /**
     * Places [chosenPieceId] into [targetSlot] by swapping it with the piece currently occupying
     * [targetSlot]. If [chosenPieceId] is already in [targetSlot], cycles its orientation instead.
     */
    fun placePieceBySwap(targetSlot: Int, chosenPieceId: Int): SuperCube3x3State {
        if (targetSlot !in 0..26 || chosenPieceId !in 0..26) return this
        val displacedPid = pieceId[targetSlot]
        if (displacedPid == chosenPieceId) return cycleSlotOrientation(targetSlot)
        val oldSlot = pieceId.indexOf(chosenPieceId)
        if (oldSlot < 0) return this
        val validTarget = validRotationsFor(chosenPieceId, targetSlot)
        val validOld = validRotationsFor(displacedPid, oldSlot)
        if (validTarget.isEmpty() || validOld.isEmpty()) return this

        val np = pieceId.copyOf()
        val nr = rotIdx.copyOf()
        np[targetSlot] = chosenPieceId
        np[oldSlot] = displacedPid
        nr[targetSlot] = if (targetSlot == chosenPieceId && 0 in validTarget) 0 else validTarget[0]
        nr[oldSlot] = if (oldSlot == displacedPid && 0 in validOld) 0 else validOld[0]
        return SuperCube3x3State(np, nr)
    }

    /** Advances the orientation of the piece in [slot] to the next valid rotation in place. */
    fun cycleSlotOrientation(slot: Int): SuperCube3x3State {
        if (slot !in 0..26) return this
        val valid = validRotationsFor(pieceId[slot], slot)
        if (valid.size <= 1) return this
        val curIdx = valid.indexOf(rotIdx[slot])
        val nextRot = if (curIdx >= 0) valid[(curIdx + 1) % valid.size] else valid[0]
        val nr = rotIdx.copyOf()
        nr[slot] = nextRot
        return SuperCube3x3State(pieceId.copyOf(), nr)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SuperCube3x3State) return false
        return pieceId.contentEquals(other.pieceId) && rotIdx.contentEquals(other.rotIdx)
    }

    override fun hashCode(): Int = 31 * pieceId.contentHashCode() + rotIdx.contentHashCode()

    companion object {
        val SOLVED: SuperCube3x3State = SuperCube3x3State(
            pieceId = IntArray(27) { it },
            rotIdx = IntArray(27) { 0 }
        )

        fun slotOf(ix: Int, iy: Int, iz: Int): Int = ix * 9 + iy * 3 + iz

        fun centerSlot(face: CubeFace): Int = when (face) {
            CubeFace.U -> slotOf(1, 2, 1)
            CubeFace.D -> slotOf(1, 0, 1)
            CubeFace.R -> slotOf(2, 1, 1)
            CubeFace.L -> slotOf(0, 1, 1)
            CubeFace.F -> slotOf(1, 1, 2)
            CubeFace.B -> slotOf(1, 1, 0)
        }

        // ---- 24-element proper cube rotation group O ----

        private fun mul3(a: IntArray, b: IntArray): IntArray = IntArray(9) { idx ->
            val r = idx / 3
            val c = idx % 3
            a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
        }

        private fun transpose3(m: IntArray): IntArray = intArrayOf(
            m[0], m[3], m[6],
            m[1], m[4], m[7],
            m[2], m[5], m[8]
        )

        /** Row-major 3x3 integer rotation matrices (24 elements, index 0 = identity). */
        val ROT_INT: Array<IntArray> by lazy {
            val id = intArrayOf(1, 0, 0, 0, 1, 0, 0, 0, 1)
            // Generators: -90° around +Y (U CW), -90° around +X (R CW), -90° around +Z (F CW)
            val rotU = intArrayOf(0, 0, -1, 0, 1, 0, 1, 0, 0)
            val rotR = intArrayOf(1, 0, 0, 0, 0, 1, 0, -1, 0)
            val rotF = intArrayOf(0, 1, 0, -1, 0, 0, 0, 0, 1)
            val seen = HashSet<String>(32)
            val q = ArrayDeque<IntArray>()
            val out = ArrayList<IntArray>(24)
            seen.add(id.joinToString(","))
            q.add(id)
            while (q.isNotEmpty()) {
                val cur = q.removeFirst()
                out.add(cur)
                for (g in arrayOf(rotU, rotR, rotF)) {
                    val next = mul3(g, cur)
                    if (seen.add(next.joinToString(","))) q.add(next)
                }
            }
            check(out.size == 24) { "Expected 24 cube rotations, got ${out.size}" }
            out.toTypedArray()
        }

        /** Column-major 4x4 OpenGL rotation matrices corresponding to [ROT_INT]. */
        val ROT_GL: Array<FloatArray> by lazy {
            Array(24) { i ->
                val m = ROT_INT[i]
                floatArrayOf(
                    m[0].toFloat(), m[3].toFloat(), m[6].toFloat(), 0f,
                    m[1].toFloat(), m[4].toFloat(), m[7].toFloat(), 0f,
                    m[2].toFloat(), m[5].toFloat(), m[8].toFloat(), 0f,
                    0f, 0f, 0f, 1f
                )
            }
        }

        private val ROT_KEY_MAP: Map<String, Int> by lazy {
            ROT_INT.indices.associateBy { ROT_INT[it].joinToString(",") }
        }

        /** Cayley multiplication table: ROT_MUL[a][b] = index of (ROT_INT[a] * ROT_INT[b]). */
        val ROT_MUL: Array<IntArray> by lazy {
            Array(24) { a ->
                IntArray(24) { b ->
                    ROT_KEY_MAP.getValue(mul3(ROT_INT[a], ROT_INT[b]).joinToString(","))
                }
            }
        }

        val ROT_INV: IntArray by lazy {
            IntArray(24) { a -> ROT_KEY_MAP.getValue(transpose3(ROT_INT[a]).joinToString(",")) }
        }

        val FACE_CW_ROT: Map<CubeFace, Int> by lazy {
            mapOf(
                CubeFace.U to ROT_KEY_MAP.getValue(intArrayOf(0, 0, -1, 0, 1, 0, 1, 0, 0).joinToString(",")),
                CubeFace.D to ROT_KEY_MAP.getValue(intArrayOf(0, 0, 1, 0, 1, 0, -1, 0, 0).joinToString(",")),
                CubeFace.R to ROT_KEY_MAP.getValue(intArrayOf(1, 0, 0, 0, 0, 1, 0, -1, 0).joinToString(",")),
                CubeFace.L to ROT_KEY_MAP.getValue(intArrayOf(1, 0, 0, 0, 0, -1, 0, 1, 0).joinToString(",")),
                CubeFace.F to ROT_KEY_MAP.getValue(intArrayOf(0, 1, 0, -1, 0, 0, 0, 0, 1).joinToString(",")),
                CubeFace.B to ROT_KEY_MAP.getValue(intArrayOf(0, -1, 0, 1, 0, 0, 0, 0, 1).joinToString(","))
            )
        }

        fun faceNormal(face: CubeFace): Triple<Int, Int, Int> = when (face) {
            CubeFace.U -> Triple(0, 1, 0)
            CubeFace.D -> Triple(0, -1, 0)
            CubeFace.R -> Triple(1, 0, 0)
            CubeFace.L -> Triple(-1, 0, 0)
            CubeFace.F -> Triple(0, 0, 1)
            CubeFace.B -> Triple(0, 0, -1)
        }

        /**
         * Returns all indices `ri in 0..23` such that `ROT_INT[ri]` maps the home vector of
         * [pieceId] onto the world vector of [targetSlot].
         * Yields 4 spins for centers, 2 orientations for edges, and 3 twists for corners.
         */
        fun validRotationsFor(pieceId: Int, targetSlot: Int): IntArray {
            if (pieceId !in 0..26 || targetSlot !in 0..26) return IntArray(0)
            val hx = (pieceId / 9) - 1
            val hy = ((pieceId % 9) / 3) - 1
            val hz = (pieceId % 3) - 1
            val wx = (targetSlot / 9) - 1
            val wy = ((targetSlot % 9) / 3) - 1
            val wz = (targetSlot % 3) - 1
            val out = ArrayList<Int>(4)
            for (ri in 0..23) {
                val m = ROT_INT[ri]
                val rx = m[0] * hx + m[1] * hy + m[2] * hz
                val ry = m[3] * hx + m[4] * hy + m[5] * hz
                val rz = m[6] * hx + m[7] * hy + m[8] * hz
                if (rx == wx && ry == wy && rz == wz) out.add(ri)
            }
            return out.toIntArray()
        }

        /**
         * Reconstructs a full [SuperCube3x3State] from any valid 54-sticker 3x3 [CubeState]
         * plus optional center CW quarter-turn spins (0..3 in CubeFace order).
         */
        fun fromCubeState(
            cube: CubeState,
            centerSpins: IntArray = IntArray(6)
        ): SuperCube3x3State? {
            if (cube.size != 3) return null
            val pieceId = IntArray(27) { it }
            val rotIdx = IntArray(27) { 0 }
            val usedPieces = BooleanArray(27)

            for (ix in 0..2) {
                for (iy in 0..2) {
                    for (iz in 0..2) {
                        if (ix == 1 && iy == 1 && iz == 1) continue
                        val slot = slotOf(ix, iy, iz)
                        val normals = ArrayList<Triple<Int, Int, Int>>(3)
                        val colors = ArrayList<CubeColor>(3)
                        if (iy == 2) { normals.add(Triple(0, 1, 0)); colors.add(cube.get(CubeFace.U, iz, ix)) }
                        if (iy == 0) { normals.add(Triple(0, -1, 0)); colors.add(cube.get(CubeFace.D, 2 - iz, ix)) }
                        if (iz == 2) { normals.add(Triple(0, 0, 1)); colors.add(cube.get(CubeFace.F, 2 - iy, ix)) }
                        if (iz == 0) { normals.add(Triple(0, 0, -1)); colors.add(cube.get(CubeFace.B, 2 - iy, 2 - ix)) }
                        if (ix == 2) { normals.add(Triple(1, 0, 0)); colors.add(cube.get(CubeFace.R, 2 - iy, 2 - iz)) }
                        if (ix == 0) { normals.add(Triple(-1, 0, 0)); colors.add(cube.get(CubeFace.L, 2 - iy, iz)) }

                        // Center piece (1 face)
                        if (normals.size == 1) {
                            val face = CubeFace.entries.first { it.defaultCenter == colors[0] }
                            val homeSlot = centerSlot(face)
                            val spinFace = CubeFace.entries.first { faceNormal(it) == normals[0] }
                            val cw = FACE_CW_ROT.getValue(spinFace)
                            var r = 0
                            repeat(((centerSpins.getOrNull(spinFace.ordinal) ?: 0) % 4 + 4) % 4) {
                                r = ROT_MUL[cw][r]
                            }
                            if (usedPieces[homeSlot]) return null
                            usedPieces[homeSlot] = true
                            pieceId[slot] = homeSlot
                            rotIdx[slot] = r
                            continue
                        }

                        // Edge or corner: match unique piece & rotation mapping home normals -> world normals
                        var matchedPid = -1
                        var matchedRot = -1
                        val targetColorSet = colors.toSet()
                        for (hp in 0..26) {
                            if (usedPieces[hp]) continue
                            val hx = (hp / 9) - 1; val hy = ((hp % 9) / 3) - 1; val hz = (hp % 3) - 1
                            val homeMap = HashMap<CubeColor, Triple<Int, Int, Int>>(3)
                            if (hy == 1) homeMap[CubeColor.U] = Triple(0, 1, 0)
                            if (hy == -1) homeMap[CubeColor.D] = Triple(0, -1, 0)
                            if (hz == 1) homeMap[CubeColor.F] = Triple(0, 0, 1)
                            if (hz == -1) homeMap[CubeColor.B] = Triple(0, 0, -1)
                            if (hx == 1) homeMap[CubeColor.R] = Triple(1, 0, 0)
                            if (hx == -1) homeMap[CubeColor.L] = Triple(-1, 0, 0)
                            if (homeMap.size != normals.size || homeMap.keys != targetColorSet) continue

                            for (ri in 0..23) {
                                val m = ROT_INT[ri]
                                val ok = colors.indices.all { k ->
                                    val hn = homeMap.getValue(colors[k])
                                    val wn = normals[k]
                                    val rx = m[0] * hn.first + m[1] * hn.second + m[2] * hn.third
                                    val ry = m[3] * hn.first + m[4] * hn.second + m[5] * hn.third
                                    val rz = m[6] * hn.first + m[7] * hn.second + m[8] * hn.third
                                    rx == wn.first && ry == wn.second && rz == wn.third
                                }
                                if (ok) {
                                    matchedPid = hp
                                    matchedRot = ri
                                    break
                                }
                            }
                            if (matchedPid >= 0) break
                        }
                        if (matchedPid < 0) return null
                        usedPieces[matchedPid] = true
                        pieceId[slot] = matchedPid
                        rotIdx[slot] = matchedRot
                    }
                }
            }
            return SuperCube3x3State(pieceId, rotIdx)
        }
    }
}
