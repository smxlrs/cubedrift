package com.kubodrift.app.gl

import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

class PyraminxPieceMesh(
    val bodyMesh: MeshData,
    val stickers: List<Pair<Int, MeshData>>, // (faceletIndex in 0..35, sticker MeshData)
    val axes: Set<PyraminxAxis>,
    val isTip: Boolean
)

/**
 * Procedural 3D mesh builder for a regular tetrahedral Pyraminx:
 * - 4 tip tetrahedra (isTip = true, 1 axis)
 * - 4 axial-center octahedra (1 axis)
 * - 6 edge tetrahedra (2 axes)
 * - 1 solid inverted center core (0 axes)
 * Every piece is slightly inset toward its centroid for crisp dark bevel seams,
 * and every triangular sticker matches exact URFDLB/FRLD indices from PyraminxTypes.
 */
object PyraminxMeshBuilder {

    private const val R = 2.15f
    private val SQRT6_OVER_3 = (sqrt(6.0) / 3.0).toFloat()
    private val SQRT2_OVER_3 = (sqrt(2.0) / 3.0).toFloat()

    // Regular tetrahedron vertices centered at origin
    val V_U = floatArrayOf(0f, R, 0f)
    val V_L = floatArrayOf(-SQRT6_OVER_3 * R, -R / 3f, SQRT2_OVER_3 * R)
    val V_R = floatArrayOf(SQRT6_OVER_3 * R, -R / 3f, SQRT2_OVER_3 * R)
    val V_B = floatArrayOf(0f, -R / 3f, -2f * SQRT2_OVER_3 * R)

    private val VERTICES = arrayOf(V_U, V_L, V_R, V_B)

    fun axisVector(axis: PyraminxAxis): Triple<Float, Float, Float> {
        val v = when (axis) {
            PyraminxAxis.U -> V_U
            PyraminxAxis.L -> V_L
            PyraminxAxis.R -> V_R
            PyraminxAxis.B -> V_B
        }
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2])
        return Triple(v[0] / len, v[1] / len, v[2] / len)
    }

    /** Tip distance from origin along axis vector (for placing turn arrows). */
    const val ARROW_DIST = 1.98f

    // Faces mapped to (Top, BottomLeft, BottomRight) matching PyraminxTypes exactly
    private val FACE_VERTICES = mapOf(
        PyraminxFace.F to Triple(V_U, V_L, V_R),
        PyraminxFace.R to Triple(V_U, V_R, V_B),
        PyraminxFace.L to Triple(V_U, V_B, V_L),
        PyraminxFace.D to Triple(V_B, V_R, V_L)
    )

    fun faceVertices(face: PyraminxFace): Triple<FloatArray, FloatArray, FloatArray> =
        FACE_VERTICES.getValue(face)

    // Exact mapping of each face's 9 sticker triangles (in barycentric thirds) to (axes, isTip)
    private fun lerp3(a: FloatArray, b: FloatArray, c: FloatArray, wa: Float, wb: Float, wc: Float): FloatArray =
        floatArrayOf(
            a[0] * wa + b[0] * wb + c[0] * wc,
            a[1] * wa + b[1] * wb + c[1] * wc,
            a[2] * wa + b[2] * wb + c[2] * wc
        )

    private fun sub(a: FloatArray, b: FloatArray): FloatArray =
        floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])

    private fun add(a: FloatArray, b: FloatArray): FloatArray =
        floatArrayOf(a[0] + b[0], a[1] + b[1], a[2] + b[2])

    private fun scale(a: FloatArray, s: Float): FloatArray =
        floatArrayOf(a[0] * s, a[1] * s, a[2] * s)

    private fun cross(a: FloatArray, b: FloatArray): FloatArray =
        floatArrayOf(
            a[1] * b[2] - a[2] * b[1],
            a[2] * b[0] - a[0] * b[2],
            a[0] * b[1] - a[1] * b[0]
        )

    private fun dot(a: FloatArray, b: FloatArray): Float =
        a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    private fun normalize(v: FloatArray): FloatArray {
        val len = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-6f)
        return floatArrayOf(v[0] / len, v[1] / len, v[2] / len)
    }

    /** Returns the 3 vertex positions of sticker localIdx (0..8) on a face triangle (a, b, c). */
    private fun faceStickerTri(
        a: FloatArray,
        b: FloatArray,
        c: FloatArray,
        localIdx: Int
    ): Triple<FloatArray, FloatArray, FloatArray> {
        fun pt(i: Int, j: Int, k: Int): FloatArray =
            lerp3(a, b, c, i / 3f, j / 3f, k / 3f)

        return when (localIdx) {
            0 -> Triple(pt(3, 0, 0), pt(2, 1, 0), pt(2, 0, 1))
            1 -> Triple(pt(2, 1, 0), pt(1, 2, 0), pt(1, 1, 1))
            2 -> Triple(pt(2, 1, 0), pt(1, 1, 1), pt(2, 0, 1))
            3 -> Triple(pt(2, 0, 1), pt(1, 1, 1), pt(1, 0, 2))
            4 -> Triple(pt(1, 2, 0), pt(0, 3, 0), pt(0, 2, 1))
            5 -> Triple(pt(1, 2, 0), pt(0, 2, 1), pt(1, 1, 1))
            6 -> Triple(pt(1, 1, 1), pt(0, 2, 1), pt(0, 1, 2))
            7 -> Triple(pt(1, 1, 1), pt(0, 1, 2), pt(1, 0, 2))
            else -> Triple(pt(1, 0, 2), pt(0, 1, 2), pt(0, 0, 3))
        }
    }

    // Which piece owns each of the 36 stickers (identified by pieceId 0..13)
    // 0..3: Tips U, L, R, B
    // 4..7: Axial centers U, L, R, B
    // 8..13: Edges UL, UR, UB, LR, RB, LB
    private val PIECE_STICKERS = arrayOf(
        // Tips
        intArrayOf(0 + 0, 18 + 0, 9 + 0),   // 0 Tip U
        intArrayOf(0 + 4, 27 + 8, 18 + 8),  // 1 Tip L
        intArrayOf(0 + 8, 9 + 4, 27 + 4),   // 2 Tip R
        intArrayOf(9 + 8, 18 + 4, 27 + 0),  // 3 Tip B
        // Axial centers
        intArrayOf(0 + 2, 18 + 2, 9 + 2),   // 4 Center U
        intArrayOf(0 + 5, 27 + 7, 18 + 7),  // 5 Center L
        intArrayOf(0 + 7, 9 + 5, 27 + 5),   // 6 Center R
        intArrayOf(9 + 7, 18 + 5, 27 + 2),  // 7 Center B
        // Edges
        intArrayOf(0 + 1, 18 + 3),          // 8 Edge UL
        intArrayOf(0 + 3, 9 + 1),           // 9 Edge UR
        intArrayOf(9 + 3, 18 + 1),          // 10 Edge UB
        intArrayOf(0 + 6, 27 + 6),          // 11 Edge LR
        intArrayOf(9 + 6, 27 + 1),          // 12 Edge RB
        intArrayOf(18 + 6, 27 + 3)          // 13 Edge LB
    )

    private val PIECE_AXES = arrayOf(
        setOf(PyraminxAxis.U),
        setOf(PyraminxAxis.L),
        setOf(PyraminxAxis.R),
        setOf(PyraminxAxis.B),
        setOf(PyraminxAxis.U),
        setOf(PyraminxAxis.L),
        setOf(PyraminxAxis.R),
        setOf(PyraminxAxis.B),
        setOf(PyraminxAxis.U, PyraminxAxis.L),
        setOf(PyraminxAxis.U, PyraminxAxis.R),
        setOf(PyraminxAxis.U, PyraminxAxis.B),
        setOf(PyraminxAxis.L, PyraminxAxis.R),
        setOf(PyraminxAxis.R, PyraminxAxis.B),
        setOf(PyraminxAxis.L, PyraminxAxis.B)
    )

    private fun faceOutwardNormal(face: PyraminxFace): FloatArray {
        val (a, b, c) = FACE_VERTICES.getValue(face)
        val n = normalize(cross(sub(b, a), sub(c, a)))
        val centroid = lerp3(a, b, c, 1f / 3f, 1f / 3f, 1f / 3f)
        return if (dot(n, centroid) >= 0f) n else scale(n, -1f)
    }

    private fun buildGridPoint(w0: Int, w1: Int, w2: Int, w3: Int): FloatArray =
        floatArrayOf(
            (V_U[0] * w0 + V_L[0] * w1 + V_R[0] * w2 + V_B[0] * w3) / 3f,
            (V_U[1] * w0 + V_L[1] * w1 + V_R[1] * w2 + V_B[1] * w3) / 3f,
            (V_U[2] * w0 + V_L[2] * w1 + V_R[2] * w2 + V_B[2] * w3) / 3f
        )

    private fun buildConvexMesh(faces: List<List<FloatArray>>, shrinkFactor: Float): MeshData {
        // Compute centroid of all unique vertices
        val allPts = faces.flatten()
        val cx = allPts.map { it[0] }.average().toFloat()
        val cy = allPts.map { it[1] }.average().toFloat()
        val cz = allPts.map { it[2] }.average().toFloat()
        val centroid = floatArrayOf(cx, cy, cz)

        fun inset(p: FloatArray): FloatArray =
            floatArrayOf(
                cx + (p[0] - cx) * shrinkFactor,
                cy + (p[1] - cy) * shrinkFactor,
                cz + (p[2] - cz) * shrinkFactor
            )

        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()

        for (poly in faces) {
            if (poly.size < 3) continue
            val p0 = inset(poly[0])
            for (k in 1 until poly.size - 1) {
                val p1 = inset(poly[k])
                val p2 = inset(poly[k + 1])
                var n = normalize(cross(sub(p1, p0), sub(p2, p0)))
                val mid = lerp3(p0, p1, p2, 1f / 3f, 1f / 3f, 1f / 3f)
                val outVec = sub(mid, centroid)
                val flip = dot(n, outVec) < 0f
                if (flip) n = scale(n, -1f)

                val a = p0
                val b = if (flip) p2 else p1
                val c = if (flip) p1 else p2
                verts.add(a[0]); verts.add(a[1]); verts.add(a[2])
                verts.add(b[0]); verts.add(b[1]); verts.add(b[2])
                verts.add(c[0]); verts.add(c[1]); verts.add(c[2])
                repeat(3) {
                    norms.add(n[0]); norms.add(n[1]); norms.add(n[2])
                }
            }
        }
        return toMeshData(verts, norms)
    }

    private fun buildStickerMesh(
        stickerIdx: Int,
        pieceCentroid: FloatArray,
        pieceShrink: Float
    ): MeshData {
        val face = PyraminxFace.entries[stickerIdx / 9]
        val local = stickerIdx % 9
        val (va, vb, vc) = FACE_VERTICES.getValue(face)
        val (p0r, p1r, p2r) = faceStickerTri(va, vb, vc, local)
        val n = faceOutwardNormal(face)

        // Apply same shrink toward piece centroid first, then inset sticker toward its own triangle center
        fun shrinkToPiece(p: FloatArray): FloatArray =
            floatArrayOf(
                pieceCentroid[0] + (p[0] - pieceCentroid[0]) * pieceShrink,
                pieceCentroid[1] + (p[1] - pieceCentroid[1]) * pieceShrink,
                pieceCentroid[2] + (p[2] - pieceCentroid[2]) * pieceShrink
            )

        val q0 = shrinkToPiece(p0r)
        val q1 = shrinkToPiece(p1r)
        val q2 = shrinkToPiece(p2r)
        val tc = lerp3(q0, q1, q2, 1f / 3f, 1f / 3f, 1f / 3f)
        val stickerInset = 0.80f
        val lift = 0.022f

        fun finalPt(p: FloatArray): FloatArray =
            add(
                floatArrayOf(
                    tc[0] + (p[0] - tc[0]) * stickerInset,
                    tc[1] + (p[1] - tc[1]) * stickerInset,
                    tc[2] + (p[2] - tc[2]) * stickerInset
                ),
                scale(n, lift)
            )

        val a = finalPt(q0)
        val b = finalPt(q1)
        val c = finalPt(q2)
        val triN = cross(sub(b, a), sub(c, a))
        val flip = dot(triN, n) < 0f
        val v1 = if (flip) c else b
        val v2 = if (flip) b else c

        val verts = listOf(a[0], a[1], a[2], v1[0], v1[1], v1[2], v2[0], v2[1], v2[2])
        val norms = listOf(n[0], n[1], n[2], n[0], n[1], n[2], n[0], n[1], n[2])
        return toMeshData(verts, norms)
    }

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vb = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                for (f in verts) put(f)
                position(0)
            }
        val nb = ByteBuffer.allocateDirect(norms.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                for (f in norms) put(f)
                position(0)
            }
        return MeshData(vb, nb, verts.size / 3)
    }

    private fun buildTetraFaces(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray): List<List<FloatArray>> =
        listOf(
            listOf(p0, p1, p2),
            listOf(p0, p2, p3),
            listOf(p0, p3, p1),
            listOf(p1, p3, p2)
        )

    private fun buildOctaFaces(
        a0: FloatArray, a1: FloatArray, a2: FloatArray,
        b0: FloatArray, b1: FloatArray, b2: FloatArray
    ): List<List<FloatArray>> = listOf(
        // Top & bottom triangles + 6 surrounding faces (3 outer, 3 internal)
        listOf(a0, a1, a2),
        listOf(b0, b1, b2),
        listOf(a0, a1, b0),
        listOf(a1, a2, b1),
        listOf(a2, a0, b2),
        listOf(b0, b1, a1),
        listOf(b1, b2, a2),
        listOf(b2, b0, a0)
    )

    fun buildAllPieces(): List<PyraminxPieceMesh> {
        val shrink = 0.968f
        val pieces = ArrayList<PyraminxPieceMesh>(15)

        // Exact barycentric grid points (w0 + w1 + w2 + w3 == 3)
        // Tips (4 tetrahedra)
        val tipDefs = listOf(
            listOf(buildGridPoint(3, 0, 0, 0), buildGridPoint(2, 1, 0, 0), buildGridPoint(2, 0, 1, 0), buildGridPoint(2, 0, 0, 1)), // U
            listOf(buildGridPoint(0, 3, 0, 0), buildGridPoint(1, 2, 0, 0), buildGridPoint(0, 2, 1, 0), buildGridPoint(0, 2, 0, 1)), // L
            listOf(buildGridPoint(0, 0, 3, 0), buildGridPoint(1, 0, 2, 0), buildGridPoint(0, 1, 2, 0), buildGridPoint(0, 0, 2, 1)), // R
            listOf(buildGridPoint(0, 0, 0, 3), buildGridPoint(1, 0, 0, 2), buildGridPoint(0, 1, 0, 2), buildGridPoint(0, 0, 1, 2))  // B
        )
        for (i in 0 until 4) {
            val pts = tipDefs[i]
            val centroid = floatArrayOf(
                pts.map { it[0] }.average().toFloat(),
                pts.map { it[1] }.average().toFloat(),
                pts.map { it[2] }.average().toFloat()
            )
            val body = buildConvexMesh(buildTetraFaces(pts[0], pts[1], pts[2], pts[3]), shrink)
            val stickers = PIECE_STICKERS[i].map { idx -> idx to buildStickerMesh(idx, centroid, shrink) }
            pieces.add(PyraminxPieceMesh(body, stickers, PIECE_AXES[i], isTip = true))
        }

        // Axial centers (4 octahedra)
        val centerDefs = listOf(
            // U
            listOf(
                buildGridPoint(2, 1, 0, 0), buildGridPoint(2, 0, 1, 0), buildGridPoint(2, 0, 0, 1),
                buildGridPoint(1, 1, 1, 0), buildGridPoint(1, 0, 1, 1), buildGridPoint(1, 1, 0, 1)
            ),
            // L
            listOf(
                buildGridPoint(1, 2, 0, 0), buildGridPoint(0, 2, 1, 0), buildGridPoint(0, 2, 0, 1),
                buildGridPoint(1, 1, 1, 0), buildGridPoint(0, 1, 1, 1), buildGridPoint(1, 1, 0, 1)
            ),
            // R
            listOf(
                buildGridPoint(1, 0, 2, 0), buildGridPoint(0, 1, 2, 0), buildGridPoint(0, 0, 2, 1),
                buildGridPoint(1, 1, 1, 0), buildGridPoint(0, 1, 1, 1), buildGridPoint(1, 0, 1, 1)
            ),
            // B
            listOf(
                buildGridPoint(1, 0, 0, 2), buildGridPoint(0, 1, 0, 2), buildGridPoint(0, 0, 1, 2),
                buildGridPoint(1, 1, 0, 1), buildGridPoint(0, 1, 1, 1), buildGridPoint(1, 0, 1, 1)
            )
        )
        for (i in 0 until 4) {
            val p = centerDefs[i]
            val centroid = floatArrayOf(
                p.map { it[0] }.average().toFloat(),
                p.map { it[1] }.average().toFloat(),
                p.map { it[2] }.average().toFloat()
            )
            val body = buildConvexMesh(buildOctaFaces(p[0], p[1], p[2], p[3], p[4], p[5]), shrink)
            val stickers = PIECE_STICKERS[4 + i].map { idx -> idx to buildStickerMesh(idx, centroid, shrink) }
            pieces.add(PyraminxPieceMesh(body, stickers, PIECE_AXES[4 + i], isTip = false))
        }

        // Edges (6 octahedra-like / 4-vertex tetrahedra bridging 2 axial centers)
        val edgeDefs = listOf(
            // 8 UL
            listOf(buildGridPoint(2, 1, 0, 0), buildGridPoint(1, 2, 0, 0), buildGridPoint(1, 1, 1, 0), buildGridPoint(1, 1, 0, 1)),
            // 9 UR
            listOf(buildGridPoint(2, 0, 1, 0), buildGridPoint(1, 0, 2, 0), buildGridPoint(1, 1, 1, 0), buildGridPoint(1, 0, 1, 1)),
            // 10 UB
            listOf(buildGridPoint(2, 0, 0, 1), buildGridPoint(1, 0, 0, 2), buildGridPoint(1, 1, 0, 1), buildGridPoint(1, 0, 1, 1)),
            // 11 LR
            listOf(buildGridPoint(0, 2, 1, 0), buildGridPoint(0, 1, 2, 0), buildGridPoint(1, 1, 1, 0), buildGridPoint(0, 1, 1, 1)),
            // 12 RB
            listOf(buildGridPoint(0, 0, 2, 1), buildGridPoint(0, 0, 1, 2), buildGridPoint(1, 0, 1, 1), buildGridPoint(0, 1, 1, 1)),
            // 13 LB
            listOf(buildGridPoint(0, 2, 0, 1), buildGridPoint(0, 1, 0, 2), buildGridPoint(1, 1, 0, 1), buildGridPoint(0, 1, 1, 1))
        )
        for (i in 0 until 6) {
            val pts = edgeDefs[i]
            val centroid = floatArrayOf(
                pts.map { it[0] }.average().toFloat(),
                pts.map { it[1] }.average().toFloat(),
                pts.map { it[2] }.average().toFloat()
            )
            val body = buildConvexMesh(buildTetraFaces(pts[0], pts[1], pts[2], pts[3]), shrink)
            val stickers = PIECE_STICKERS[8 + i].map { idx -> idx to buildStickerMesh(idx, centroid, shrink) }
            pieces.add(PyraminxPieceMesh(body, stickers, PIECE_AXES[8 + i], isTip = false))
        }

        // Solid inner inverted core tetrahedron (fills center completely during turns)
        val c0 = buildGridPoint(1, 1, 1, 0)
        val c1 = buildGridPoint(1, 1, 0, 1)
        val c2 = buildGridPoint(1, 0, 1, 1)
        val c3 = buildGridPoint(0, 1, 1, 1)
        pieces.add(
            PyraminxPieceMesh(
                bodyMesh = buildConvexMesh(buildTetraFaces(c0, c1, c2, c3), 0.96f),
                stickers = emptyList(),
                axes = emptySet(),
                isTip = false
            )
        )

        return pieces
    }
}
