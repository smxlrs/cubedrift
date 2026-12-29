package com.kubodrift.app.megaminx

import androidx.compose.ui.graphics.Color
import com.kubodrift.app.scanner.LabColor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Standard 12-color WCA Megaminx palette (maximally separated in sRGB & CIELAB).
 */
enum class MegaminxColor(
    val displayName: String,
    val shortCode: String,
    val argb: Long,
    val r: Int,
    val g: Int,
    val b: Int
) {
    WHITE("白", "W", 0xFFF8FAFC, 248, 250, 252),
    DARK_GREEN("深绿", "G", 0xFF15803D, 21, 128, 61),
    RED("红", "R", 0xFFDC2626, 220, 38, 38),
    DARK_BLUE("深蓝", "B", 0xFF1D4ED8, 29, 78, 216),
    YELLOW("黄", "Y", 0xFFFACC15, 250, 204, 21),
    PURPLE("紫", "P", 0xFF7E22CE, 126, 34, 206),
    BEIGE("米", "Be", 0xFFD6B88C, 214, 184, 140),
    PINK("粉", "Pk", 0xFFF472B6, 244, 114, 182),
    LIGHT_GREEN("浅绿", "Lg", 0xFF84CC16, 132, 204, 22),
    ORANGE("橙", "O", 0xFFF97316, 249, 115, 22),
    LIGHT_BLUE("浅蓝", "Lb", 0xFF38BDF8, 56, 189, 248),
    GREY("灰", "Gy", 0xFF94A3B8, 148, 163, 184);

    val composeColor: Color = Color(argb)
    val glRgb: FloatArray = floatArrayOf(r / 255f, g / 255f, b / 255f)
    val referenceLab: LabColor = LabColor.fromRgb(r, g, b)
}

private val MEGA_INV_SQRT5 = (1.0 / sqrt(5.0)).toFloat()
private val MEGA_BELT_Y = MEGA_INV_SQRT5
private val MEGA_BELT_R = (2.0 / sqrt(5.0)).toFloat()
private fun megaBeltX(deg: Double): Float = (MEGA_BELT_R * sin(deg * PI / 180.0)).toFloat()
private fun megaBeltZ(deg: Double): Float = (MEGA_BELT_R * cos(deg * PI / 180.0)).toFloat()

/**
 * 12 faces of the regular dodecahedron in canonical order (0..11).
 * Upper belt (F, R, BR, BL, L) sits at y = +1/sqrt(5), azimuths 0, 72, 144, 216, 288 deg.
 * Lower belt (DFR, DR, B, DL, DFL) sits at y = -1/sqrt(5), azimuths 36, 108, 180, 252, 324 deg.
 * Antinode pairs: (U, D), (F, B), (R, DL), (BR, DFL), (BL, DFR), (L, DR).
 */
enum class MegaminxFace(
    val shortCode: String,
    val defaultColor: MegaminxColor,
    val nx: Float,
    val ny: Float,
    val nz: Float
) {
    U("U", MegaminxColor.WHITE, 0f, 1f, 0f),
    F("F", MegaminxColor.DARK_GREEN, megaBeltX(0.0), MEGA_BELT_Y, megaBeltZ(0.0)),
    R("R", MegaminxColor.RED, megaBeltX(72.0), MEGA_BELT_Y, megaBeltZ(72.0)),
    BR("BR", MegaminxColor.DARK_BLUE, megaBeltX(144.0), MEGA_BELT_Y, megaBeltZ(144.0)),
    BL("BL", MegaminxColor.YELLOW, megaBeltX(216.0), MEGA_BELT_Y, megaBeltZ(216.0)),
    L("L", MegaminxColor.PURPLE, megaBeltX(288.0), MEGA_BELT_Y, megaBeltZ(288.0)),
    DFR("DFR", MegaminxColor.BEIGE, megaBeltX(36.0), -MEGA_BELT_Y, megaBeltZ(36.0)),
    DR("DR", MegaminxColor.PINK, megaBeltX(108.0), -MEGA_BELT_Y, megaBeltZ(108.0)),
    B("B", MegaminxColor.LIGHT_GREEN, megaBeltX(180.0), -MEGA_BELT_Y, megaBeltZ(180.0)),
    DL("DL", MegaminxColor.ORANGE, megaBeltX(252.0), -MEGA_BELT_Y, megaBeltZ(252.0)),
    DFL("DFL", MegaminxColor.LIGHT_BLUE, megaBeltX(324.0), -MEGA_BELT_Y, megaBeltZ(324.0)),
    D("D", MegaminxColor.GREY, 0f, -1f, 0f);

    val normal: FloatArray get() = floatArrayOf(nx, ny, nz)

    fun normalTriple(): Triple<Float, Float, Float> = Triple(nx, ny, nz)

    /** Right-handed tangent basis (uVec, vVec, normal) with uVec x vVec = normal. */
    val uVec: FloatArray by lazy { computeBasis(this).first }
    val vVec: FloatArray by lazy { computeBasis(this).second }

    /** 5 adjacent faces ordered clockwise around this face (looking from outside). */
    val neighbors: List<MegaminxFace> by lazy { GEOMETRY.neighbors[ordinal] }

    fun opposite(): MegaminxFace = when (this) {
        U -> D
        D -> U
        F -> B
        B -> F
        R -> DL
        DL -> R
        BR -> DFL
        DFL -> BR
        BL -> DFR
        DFR -> BL
        L -> DR
        DR -> L
    }

    companion object {
        val ALL_FACES: List<MegaminxFace> = entries
        val SCAN_ORDER: List<MegaminxFace> = entries

        /** Cut plane constant (0.46 from face center toward outer edge on unit-inradius dodecahedron). */
        val CUT_D: Float = ((1.0 + 0.46 * (sqrt(5.0) - 1.0)) / sqrt(5.0)).toFloat()

        private val INV_SQRT5 = (1.0 / sqrt(5.0)).toFloat()
        private val BELT_Y = INV_SQRT5
        private val BELT_R = (2.0 / sqrt(5.0)).toFloat()

        private fun beltX(deg: Double): Float = (BELT_R * sin(deg * PI / 180.0)).toFloat()
        private fun beltZ(deg: Double): Float = (BELT_R * cos(deg * PI / 180.0)).toFloat()

        private fun dot3(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        private fun cross3(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0]
        )
        private fun norm3(v: FloatArray): FloatArray {
            val l = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
            return floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
        }

        private fun computeBasis(face: MegaminxFace): Pair<FloatArray, FloatArray> = when (face) {
            U -> floatArrayOf(1f, 0f, 0f) to floatArrayOf(0f, 0f, -1f)
            D -> floatArrayOf(1f, 0f, 0f) to floatArrayOf(0f, 0f, 1f)
            else -> {
                val n = floatArrayOf(face.nx, face.ny, face.nz)
                val up = floatArrayOf(0f, 1f, 0f)
                val ny = dot3(n, up)
                val v = norm3(floatArrayOf(up[0] - ny * n[0], up[1] - ny * n[1], up[2] - ny * n[2]))
                val u = norm3(cross3(v, n))
                u to v
            }
        }

        private class DodecGeometry {
            val verts3D: Array<List<FloatArray>> = Array(12) { emptyList() }
            val verts2D: Array<List<Pair<Float, Float>>> = Array(12) { emptyList() }
            val neighbors: Array<List<MegaminxFace>> = Array(12) { emptyList() }

            init {
                val faces = MegaminxFace.entries
                for (f in faces) {
                    val n = floatArrayOf(f.nx, f.ny, f.nz)
                    val (u, v) = computeBasis(f)
                    val adj = faces.filter { g -> g != f && dot3(n, floatArrayOf(g.nx, g.ny, g.nz)) > 0.2f }
                    check(adj.size == 5) { "Expected 5 neighbors for $f, got ${adj.size}" }

                    // Clip large square on plane p.n = 1.0 against the 5 neighbor half-spaces p.n_g <= 1.0
                    val big = 4f
                    var poly = listOf(
                        floatArrayOf(n[0] - u[0] * big - v[0] * big, n[1] - u[1] * big - v[1] * big, n[2] - u[2] * big - v[2] * big),
                        floatArrayOf(n[0] + u[0] * big - v[0] * big, n[1] + u[1] * big - v[1] * big, n[2] + u[2] * big - v[2] * big),
                        floatArrayOf(n[0] + u[0] * big + v[0] * big, n[1] + u[1] * big + v[1] * big, n[2] + u[2] * big + v[2] * big),
                        floatArrayOf(n[0] - u[0] * big + v[0] * big, n[1] - u[1] * big + v[1] * big, n[2] - u[2] * big + v[2] * big)
                    )
                    for (g in adj) {
                        val gn = floatArrayOf(g.nx, g.ny, g.nz)
                        poly = clipPolygon2D(poly, gn, 1.0f)
                    }
                    check(poly.size == 5) { "Expected pentagon for $f, got ${poly.size} vertices" }

                    // Sort vertices clockwise looking from outside (atan2(v, u) descending from +PI/2)
                    fun cwOrderKey(p: FloatArray): Double {
                        val px = dot3(p, u)
                        val py = dot3(p, v)
                        val ang = atan2(py.toDouble(), px.toDouble())
                        // Measure clockwise angle from 12 o'clock (+PI/2), in [0, 2*PI)
                        var cw = PI * 0.5 - ang
                        if (cw < -1e-6) cw += 2.0 * PI
                        if (abs(cw) < 1e-6) cw = 0.0
                        return cw
                    }
                    val sorted3D = poly.sortedBy { cwOrderKey(it) }
                    verts3D[f.ordinal] = sorted3D
                    verts2D[f.ordinal] = sorted3D.map { p -> dot3(p, u) to dot3(p, v) }

                    // Match each edge k..((k+1)%5) midpoint to its unique adjacent face
                    val orderedAdj = ArrayList<MegaminxFace>(5)
                    for (k in 0 until 5) {
                        val a = sorted3D[k]
                        val b = sorted3D[(k + 1) % 5]
                        val mid = floatArrayOf((a[0] + b[0]) * 0.5f, (a[1] + b[1]) * 0.5f, (a[2] + b[2]) * 0.5f)
                        val best = adj.maxBy { g -> dot3(mid, floatArrayOf(g.nx, g.ny, g.nz)) }
                        orderedAdj.add(best)
                    }
                    neighbors[f.ordinal] = orderedAdj
                }
            }

            private fun clipPolygon2D(poly: List<FloatArray>, n: FloatArray, d: Float): List<FloatArray> {
                val out = ArrayList<FloatArray>(poly.size + 1)
                val eps = 1e-5f
                for (i in poly.indices) {
                    val a = poly[i]
                    val b = poly[(i + 1) % poly.size]
                    val da = dot3(a, n) - d
                    val db = dot3(b, n) - d
                    val inA = da <= eps
                    val inB = db <= eps
                    if (inA) out.add(a)
                    if (inA != inB) {
                        val t = da / (da - db)
                        out.add(
                            floatArrayOf(
                                a[0] + (b[0] - a[0]) * t,
                                a[1] + (b[1] - a[1]) * t,
                                a[2] + (b[2] - a[2]) * t
                            )
                        )
                    }
                }
                return out
            }
        }

        private val GEOMETRY: DodecGeometry by lazy { DodecGeometry() }

        /** 5 outer pentagon vertices on unit-inradius dodecahedron (CW looking from outside). */
        fun faceVertices3D(face: MegaminxFace): List<FloatArray> = GEOMETRY.verts3D[face.ordinal]

        /** 5 outer pentagon vertices in face's (u, v) tangent plane (+v up, +u right, CW from 12 o'clock). */
        fun faceVertices2D(face: MegaminxFace): List<Pair<Float, Float>> = GEOMETRY.verts2D[face.ordinal]
    }
}

/**
 * All 24 single 72-degree Megaminx face turns (12 faces x CW/CCW).
 */
enum class MegaminxMove(
    val notation: String,
    val face: MegaminxFace,
    val clockwise: Boolean
) {
    U("U", MegaminxFace.U, true),
    U_PRIME("U'", MegaminxFace.U, false),
    F("F", MegaminxFace.F, true),
    F_PRIME("F'", MegaminxFace.F, false),
    R("R", MegaminxFace.R, true),
    R_PRIME("R'", MegaminxFace.R, false),
    BR("BR", MegaminxFace.BR, true),
    BR_PRIME("BR'", MegaminxFace.BR, false),
    BL("BL", MegaminxFace.BL, true),
    BL_PRIME("BL'", MegaminxFace.BL, false),
    L("L", MegaminxFace.L, true),
    L_PRIME("L'", MegaminxFace.L, false),
    DFR("DFR", MegaminxFace.DFR, true),
    DFR_PRIME("DFR'", MegaminxFace.DFR, false),
    DR("DR", MegaminxFace.DR, true),
    DR_PRIME("DR'", MegaminxFace.DR, false),
    B("B", MegaminxFace.B, true),
    B_PRIME("B'", MegaminxFace.B, false),
    DL("DL", MegaminxFace.DL, true),
    DL_PRIME("DL'", MegaminxFace.DL, false),
    DFL("DFL", MegaminxFace.DFL, true),
    DFL_PRIME("DFL'", MegaminxFace.DFL, false),
    D("D", MegaminxFace.D, true),
    D_PRIME("D'", MegaminxFace.D, false);

    fun inverse(): MegaminxMove = of(face, !clockwise)

    companion object {
        private val BY_NOTATION = entries.associateBy { it.notation }
        private val BY_FACE_CW = entries.associateBy { it.face to it.clockwise }

        fun of(face: MegaminxFace, clockwise: Boolean): MegaminxMove =
            BY_FACE_CW.getValue(face to clockwise)

        fun parseSequence(sequence: String): List<MegaminxMove> =
            sequence.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .mapNotNull { BY_NOTATION[it] }
    }
}

/**
 * Immutable 132-facelet Megaminx state (12 faces x 11 stickers):
 * - Local 0: center pentagon
 * - Local 1, 3, 5, 7, 9: corners at vertices 0..4 (CW from 12 o'clock)
 * - Local 2, 4, 6, 8, 10: edges at midpoints (0-1)..(4-0) (CW)
 *
 * Move permutations and topological piece definitions are derived directly from exact
 * 3D Rodrigues rotation (-72 deg CW) around each dodecahedron face normal.
 */
data class MegaminxState(val facelets: List<MegaminxColor>) {
    init {
        require(facelets.size == 132) { "MegaminxState requires 132 facelets, got ${facelets.size}" }
    }

    fun get(index: Int): MegaminxColor = facelets[index]

    fun getFace(face: MegaminxFace): List<MegaminxColor> {
        val base = face.ordinal * 11
        return facelets.subList(base, base + 11)
    }

    fun withFacelet(index: Int, color: MegaminxColor): MegaminxState {
        if (index !in facelets.indices) return this
        val copy = facelets.toMutableList()
        copy[index] = color
        return MegaminxState(copy)
    }

    fun withFace(face: MegaminxFace, colors: List<MegaminxColor>): MegaminxState {
        require(colors.size == 11) { "A Megaminx face requires 11 stickers" }
        val copy = facelets.toMutableList()
        val base = face.ordinal * 11
        for (i in 0 until 11) copy[base + i] = colors[i]
        return MegaminxState(copy)
    }

    fun colorCounts(): Map<MegaminxColor, Int> {
        val map = MegaminxColor.entries.associateWith { 0 }.toMutableMap()
        for (c in facelets) map[c] = (map[c] ?: 0) + 1
        return map
    }

    fun isSolved(): Boolean {
        for (face in MegaminxFace.entries) {
            val base = face.ordinal * 11
            val ref = facelets[base]
            for (i in 1 until 11) {
                if (facelets[base + i] != ref) return false
            }
        }
        return true
    }

    fun applyMove(move: MegaminxMove): MegaminxState {
        val perm = if (move.clockwise) CW_PERM.getValue(move.face) else CCW_PERM.getValue(move.face)
        return MegaminxState(List(132) { dst -> facelets[perm[dst]] })
    }

    fun applyMoves(moves: List<MegaminxMove>): MegaminxState {
        if (moves.isEmpty()) return this
        var cur = facelets.toTypedArray()
        val tmp = Array(132) { MegaminxColor.WHITE }
        for (move in moves) {
            val perm = if (move.clockwise) CW_PERM.getValue(move.face) else CCW_PERM.getValue(move.face)
            for (dst in 0 until 132) tmp[dst] = cur[perm[dst]]
            System.arraycopy(tmp, 0, cur, 0, 132)
        }
        return MegaminxState(cur.toList())
    }

    companion object {
        val SCAN_ORDER: List<MegaminxFace> = MegaminxFace.SCAN_ORDER

        val SOLVED: MegaminxState = MegaminxState(
            List(132) { idx -> MegaminxFace.entries[idx / 11].defaultColor }
        )

        fun faceOffset(face: MegaminxFace): Int = face.ordinal * 11

        /** Exact 3D centroids of all 132 stickers on the unit-inradius dodecahedron. */
        val STICKER_CENTROIDS: Array<FloatArray> by lazy {
            Array(132) { idx ->
                val face = MegaminxFace.entries[idx / 11]
                val local = idx % 11
                val n = face.normal
                if (local == 0) {
                    n
                } else {
                    val verts = MegaminxFace.faceVertices3D(face)
                    if (local % 2 == 1) {
                        val v = verts[(local - 1) / 2]
                        floatArrayOf(
                            0.78f * v[0] + 0.22f * n[0],
                            0.78f * v[1] + 0.22f * n[1],
                            0.78f * v[2] + 0.22f * n[2]
                        )
                    } else {
                        val k = (local - 2) / 2
                        val a = verts[k]
                        val b = verts[(k + 1) % 5]
                        val mx = (a[0] + b[0]) * 0.5f
                        val my = (a[1] + b[1]) * 0.5f
                        val mz = (a[2] + b[2]) * 0.5f
                        floatArrayOf(
                            0.78f * mx + 0.22f * n[0],
                            0.78f * my + 0.22f * n[1],
                            0.78f * mz + 0.22f * n[2]
                        )
                    }
                }
            }
        }

        private fun dot3(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

        private fun cross3(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0]
        )

        private fun rotateRodrigues(v: FloatArray, axis: FloatArray, angleRad: Double): FloatArray {
            val c = cos(angleRad).toFloat()
            val s = sin(angleRad).toFloat()
            val d = dot3(v, axis)
            val cx = cross3(axis, v)
            return floatArrayOf(
                v[0] * c + cx[0] * s + axis[0] * d * (1f - c),
                v[1] * c + cx[1] * s + axis[1] * d * (1f - c),
                v[2] * c + cx[2] * s + axis[2] * d * (1f - c)
            )
        }

        /** Pull map per face: new[dst] = old[perm[dst]]. Each 72-deg CW turn moves exactly 26 stickers. */
        val CW_PERM: Map<MegaminxFace, IntArray> by lazy {
            val centroids = STICKER_CENTROIDS
            val cutD = MegaminxFace.CUT_D
            MegaminxFace.entries.associateWith { face ->
                val n = face.normal
                val perm = IntArray(132) { it }
                var moved = 0
                for (src in 0 until 132) {
                    val p = centroids[src]
                    if (dot3(p, n) > cutD) {
                        moved++
                        // -72 deg around outward normal = clockwise looking from outside
                        val rot = rotateRodrigues(p, n, -2.0 * PI / 5.0)
                        var bestDst = -1
                        var bestDist = Float.MAX_VALUE
                        for (dst in 0 until 132) {
                            val q = centroids[dst]
                            val dx = rot[0] - q[0]
                            val dy = rot[1] - q[1]
                            val dz = rot[2] - q[2]
                            val dist = dx * dx + dy * dy + dz * dz
                            if (dist < bestDist) {
                                bestDist = dist
                                bestDst = dst
                            }
                        }
                        check(bestDst >= 0 && bestDist < 0.01f) {
                            "Megaminx rotation mapping failed for $face sticker $src (bestDist=$bestDist)"
                        }
                        perm[bestDst] = src
                    }
                }
                check(moved == 26) { "Expected 26 moved stickers for $face, got $moved" }
                perm
            }
        }

        val CCW_PERM: Map<MegaminxFace, IntArray> by lazy {
            CW_PERM.mapValues { (_, cw) ->
                IntArray(132) { dst -> cw[cw[cw[cw[dst]]]] }
            }
        }

        // ---- Topological piece tables derived from dodecahedron adjacency ----

        /** 30 edges, each stored as [stickerIdx0, stickerIdx1]. */
        val EDGE_STICKERS: Array<IntArray> by lazy {
            val out = ArrayList<IntArray>(30)
            val faces = MegaminxFace.entries
            for (i in faces.indices) {
                val f = faces[i]
                val vf = MegaminxFace.faceVertices3D(f)
                for (k in 0 until 5) {
                    val g = f.neighbors[k]
                    if (g.ordinal <= f.ordinal) continue
                    val a = vf[k]
                    val b = vf[(k + 1) % 5]
                    val mid = floatArrayOf((a[0] + b[0]) * 0.5f, (a[1] + b[1]) * 0.5f, (a[2] + b[2]) * 0.5f)
                    val s0 = f.ordinal * 11 + (2 + 2 * k)
                    // Find matching edge sticker on g closest to mid
                    val vg = MegaminxFace.faceVertices3D(g)
                    var bestKg = 0
                    var bestD = Float.MAX_VALUE
                    for (kg in 0 until 5) {
                        val ga = vg[kg]
                        val gb = vg[(kg + 1) % 5]
                        val gm = floatArrayOf((ga[0] + gb[0]) * 0.5f, (ga[1] + gb[1]) * 0.5f, (ga[2] + gb[2]) * 0.5f)
                        val dx = gm[0] - mid[0]; val dy = gm[1] - mid[1]; val dz = gm[2] - mid[2]
                        val d = dx * dx + dy * dy + dz * dz
                        if (d < bestD) { bestD = d; bestKg = kg }
                    }
                    val s1 = g.ordinal * 11 + (2 + 2 * bestKg)
                    out.add(intArrayOf(s0, s1))
                }
            }
            check(out.size == 30) { "Expected 30 Megaminx edges, got ${out.size}" }
            out.toTypedArray()
        }

        /** 20 corners, each stored as [s0, s1, s2] ordered clockwise looking at the vertex from outside. */
        val CORNER_STICKERS: Array<IntArray> by lazy {
            val out = ArrayList<IntArray>(20)
            val seen = HashSet<String>()
            val faces = MegaminxFace.entries
            for (f in faces) {
                val vf = MegaminxFace.faceVertices3D(f)
                for (k in 0 until 5) {
                    val gA = f.neighbors[(k + 4) % 5]
                    val gB = f.neighbors[k]
                    val key = listOf(f.ordinal, gA.ordinal, gB.ordinal).sorted().joinToString(",")
                    if (!seen.add(key)) continue
                    val vPos = vf[k]
                    // Order the 3 stickers CW looking down from outside along vPos
                    val triples = listOf(f, gA, gB).map { face ->
                        val fv = MegaminxFace.faceVertices3D(face)
                        var bestK = 0
                        var bestD = Float.MAX_VALUE
                        for (fk in 0 until 5) {
                            val dx = fv[fk][0] - vPos[0]; val dy = fv[fk][1] - vPos[1]; val dz = fv[fk][2] - vPos[2]
                            val d = dx * dx + dy * dy + dz * dz
                            if (d < bestD) { bestD = d; bestK = fk }
                        }
                        face to (face.ordinal * 11 + (1 + 2 * bestK))
                    }
                    val axisLen = sqrt(vPos[0] * vPos[0] + vPos[1] * vPos[1] + vPos[2] * vPos[2])
                    val ax = floatArrayOf(vPos[0] / axisLen, vPos[1] / axisLen, vPos[2] / axisLen)
                    val ref = if (abs(ax[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
                    val uxRaw = cross3(ref, ax)
                    val uLen = sqrt(dot3(uxRaw, uxRaw)).coerceAtLeast(1e-6f)
                    val u = floatArrayOf(uxRaw[0] / uLen, uxRaw[1] / uLen, uxRaw[2] / uLen)
                    val v = cross3(ax, u)
                    val ordered = triples.sortedBy { (face, _) ->
                        val fn = face.normal
                        val ang = atan2(dot3(fn, v).toDouble(), dot3(fn, u).toDouble())
                        var cw = PI * 0.5 - ang
                        if (cw < -1e-6) cw += 2.0 * PI
                        cw
                    }.map { it.second }.toIntArray()
                    out.add(ordered)
                }
            }
            check(out.size == 20) { "Expected 20 Megaminx corners, got ${out.size}" }
            out.toTypedArray()
        }

        /** For each face, the 5 edge indices touching that face. */
        val FACE_EDGES: Array<IntArray> by lazy {
            Array(12) { fOrd ->
                EDGE_STICKERS.indices.filter { eIdx ->
                    EDGE_STICKERS[eIdx].any { s -> s / 11 == fOrd }
                }.toIntArray()
            }
        }

        /** For each face, the 5 corner indices touching that face. */
        val FACE_CORNERS: Array<IntArray> by lazy {
            Array(12) { fOrd ->
                CORNER_STICKERS.indices.filter { cIdx ->
                    CORNER_STICKERS[cIdx].any { s -> s / 11 == fOrd }
                }.toIntArray()
            }
        }

        fun randomScramble(
            length: Int = 36,
            random: Random = Random.Default
        ): Pair<MegaminxState, List<MegaminxMove>> {
            val moves = ArrayList<MegaminxMove>(length)
            var lastFace: MegaminxFace? = null
            repeat(length) {
                val candidates = MegaminxMove.entries.filter { it.face != lastFace }
                val m = candidates[random.nextInt(candidates.size)]
                moves.add(m)
                lastFace = m.face
            }
            return SOLVED.applyMoves(moves) to moves
        }
    }
}
