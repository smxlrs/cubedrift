package com.kubodrift.app.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class MeshData(
    val vertexBuffer: FloatBuffer,
    val normalBuffer: FloatBuffer,
    val vertexCount: Int
)

/**
 * Procedural geometry builder for a high-craft chamfered 3x3x3 Rubik's cube:
 * - Chamfered dark cubie body (6 main faces + 12 edge bevels + 8 corner bevels)
 * - Rounded-octagon sticker plate with subtle beveled edge glow
 * - Curved 3D directional turn arrow floating outside the active rotating face
 */
object CubeMeshBuilder {

    /** Creates a sealed chamfered cube centered at origin with guaranteed outward CCW winding. */
    fun buildChamferedCubie(half: Float = 0.495f, bevel: Float = 0.056f): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        val i = half - bevel

        fun pushTri(
            x0: Float, y0: Float, z0: Float, nx0: Float, ny0: Float, nz0: Float,
            x1: Float, y1: Float, z1: Float, nx1: Float, ny1: Float, nz1: Float,
            x2: Float, y2: Float, z2: Float, nx2: Float, ny2: Float, nz2: Float
        ) {
            // Auto-enforce outward CCW winding so GL_CULL_FACE never hides any face or bevel
            val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
            val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0
            val cx = e1y * e2z - e1z * e2y
            val cy = e1z * e2x - e1x * e2z
            val cz = e1x * e2y - e1y * e2x
            val anx = nx0 + nx1 + nx2
            val any = ny0 + ny1 + ny2
            val anz = nz0 + nz1 + nz2
            val dot = cx * anx + cy * any + cz * anz

            if (dot >= 0f) {
                verts.add(x0); verts.add(y0); verts.add(z0)
                verts.add(x1); verts.add(y1); verts.add(z1)
                verts.add(x2); verts.add(y2); verts.add(z2)
                norms.add(nx0); norms.add(ny0); norms.add(nz0)
                norms.add(nx1); norms.add(ny1); norms.add(nz1)
                norms.add(nx2); norms.add(ny2); norms.add(nz2)
            } else {
                verts.add(x0); verts.add(y0); verts.add(z0)
                verts.add(x2); verts.add(y2); verts.add(z2)
                verts.add(x1); verts.add(y1); verts.add(z1)
                norms.add(nx0); norms.add(ny0); norms.add(nz0)
                norms.add(nx2); norms.add(ny2); norms.add(nz2)
                norms.add(nx1); norms.add(ny1); norms.add(nz1)
            }
        }

        fun pushQuad(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            n0: FloatArray, n1: FloatArray, n2: FloatArray, n3: FloatArray
        ) {
            pushTri(
                p0[0], p0[1], p0[2], n0[0], n0[1], n0[2],
                p1[0], p1[1], p1[2], n1[0], n1[1], n1[2],
                p2[0], p2[1], p2[2], n2[0], n2[1], n2[2]
            )
            pushTri(
                p0[0], p0[1], p0[2], n0[0], n0[1], n0[2],
                p2[0], p2[1], p2[2], n2[0], n2[1], n2[2],
                p3[0], p3[1], p3[2], n3[0], n3[1], n3[2]
            )
        }

        fun norm(x: Float, y: Float, z: Float): FloatArray {
            val len = sqrt(x * x + y * y + z * z)
            return floatArrayOf(x / len, y / len, z / len)
        }

        fun pushFlatQuad(p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray, n: FloatArray) {
            pushQuad(p0, p1, p2, p3, n, n, n, n)
        }

        // 6 flat main faces
        pushFlatQuad(
            floatArrayOf(-i, -i, half), floatArrayOf(i, -i, half),
            floatArrayOf(i, i, half), floatArrayOf(-i, i, half),
            floatArrayOf(0f, 0f, 1f)
        ) // +Z
        pushFlatQuad(
            floatArrayOf(i, -i, -half), floatArrayOf(-i, -i, -half),
            floatArrayOf(-i, i, -half), floatArrayOf(i, i, -half),
            floatArrayOf(0f, 0f, -1f)
        ) // -Z
        pushFlatQuad(
            floatArrayOf(half, -i, i), floatArrayOf(half, -i, -i),
            floatArrayOf(half, i, -i), floatArrayOf(half, i, i),
            floatArrayOf(1f, 0f, 0f)
        ) // +X
        pushFlatQuad(
            floatArrayOf(-half, -i, -i), floatArrayOf(-half, -i, i),
            floatArrayOf(-half, i, i), floatArrayOf(-half, i, -i),
            floatArrayOf(-1f, 0f, 0f)
        ) // -X
        pushFlatQuad(
            floatArrayOf(-i, half, i), floatArrayOf(i, half, i),
            floatArrayOf(i, half, -i), floatArrayOf(-i, half, -i),
            floatArrayOf(0f, 1f, 0f)
        ) // +Y
        pushFlatQuad(
            floatArrayOf(-i, -half, -i), floatArrayOf(i, -half, -i),
            floatArrayOf(i, -half, i), floatArrayOf(-i, -half, i),
            floatArrayOf(0f, -1f, 0f)
        ) // -Y

        // 12 smooth edge bevels
        // Front-Top, Front-Bottom, Back-Top, Back-Bottom
        val nFZ = floatArrayOf(0f, 0f, 1f)
        val nBZ = floatArrayOf(0f, 0f, -1f)
        val nPY = floatArrayOf(0f, 1f, 0f)
        val nNY = floatArrayOf(0f, -1f, 0f)
        val nPX = floatArrayOf(1f, 0f, 0f)
        val nNX = floatArrayOf(-1f, 0f, 0f)

        // Z-axis parallel bevels (4)
        pushQuad(
            floatArrayOf(i, i, half), floatArrayOf(half, i, i),
            floatArrayOf(half, -i, i), floatArrayOf(i, -i, half),
            nFZ, nPX, nPX, nFZ
        )
        pushQuad(
            floatArrayOf(-half, i, i), floatArrayOf(-i, i, half),
            floatArrayOf(-i, -i, half), floatArrayOf(-half, -i, i),
            nNX, nFZ, nFZ, nNX
        )
        pushQuad(
            floatArrayOf(half, i, -i), floatArrayOf(i, i, -half),
            floatArrayOf(i, -i, -half), floatArrayOf(half, -i, -i),
            nPX, nBZ, nBZ, nPX
        )
        pushQuad(
            floatArrayOf(-i, i, -half), floatArrayOf(-half, i, -i),
            floatArrayOf(-half, -i, -i), floatArrayOf(-i, -i, -half),
            nBZ, nNX, nNX, nBZ
        )

        // X-axis parallel bevels (4)
        pushQuad(
            floatArrayOf(-i, i, half), floatArrayOf(i, i, half),
            floatArrayOf(i, half, i), floatArrayOf(-i, half, i),
            nFZ, nFZ, nPY, nPY
        )
        pushQuad(
            floatArrayOf(-i, -half, i), floatArrayOf(i, -half, i),
            floatArrayOf(i, -i, half), floatArrayOf(-i, -i, half),
            nNY, nNY, nFZ, nFZ
        )
        pushQuad(
            floatArrayOf(i, i, -half), floatArrayOf(-i, i, -half),
            floatArrayOf(-i, half, -i), floatArrayOf(i, half, -i),
            nBZ, nBZ, nPY, nPY
        )
        pushQuad(
            floatArrayOf(i, -half, -i), floatArrayOf(-i, -half, -i),
            floatArrayOf(-i, -i, -half), floatArrayOf(i, -i, -half),
            nNY, nNY, nBZ, nBZ
        )

        // Z-Y side bevels (4)
        pushQuad(
            floatArrayOf(half, i, i), floatArrayOf(i, half, i),
            floatArrayOf(i, half, -i), floatArrayOf(half, i, -i),
            nPX, nPY, nPY, nPX
        )
        pushQuad(
            floatArrayOf(-i, half, i), floatArrayOf(-half, i, i),
            floatArrayOf(-half, i, -i), floatArrayOf(-i, half, -i),
            nPY, nNX, nNX, nPY
        )
        pushQuad(
            floatArrayOf(i, -half, i), floatArrayOf(half, -i, i),
            floatArrayOf(half, -i, -i), floatArrayOf(i, -half, -i),
            nNY, nPX, nPX, nNY
        )
        pushQuad(
            floatArrayOf(-half, -i, i), floatArrayOf(-i, -half, i),
            floatArrayOf(-i, -half, -i), floatArrayOf(-half, -i, -i),
            nNX, nNY, nNY, nNX
        )

        // 8 corner bevel triangles (CCW outward winding)
        for (sx in floatArrayOf(-1f, 1f)) {
            for (sy in floatArrayOf(-1f, 1f)) {
                for (sz in floatArrayOf(-1f, 1f)) {
                    val px = floatArrayOf(sx * half, sy * i, sz * i)
                    val py = floatArrayOf(sx * i, sy * half, sz * i)
                    val pz = floatArrayOf(sx * i, sy * i, sz * half)
                    val nx = floatArrayOf(sx, 0f, 0f)
                    val ny = floatArrayOf(0f, sy, 0f)
                    val nz = floatArrayOf(0f, 0f, sz)
                    // Ensure outward winding via sign product
                    if (sx * sy * sz > 0f) {
                        pushTri(
                            px[0], px[1], px[2], nx[0], nx[1], nx[2],
                            py[0], py[1], py[2], ny[0], ny[1], ny[2],
                            pz[0], pz[1], pz[2], nz[0], nz[1], nz[2]
                        )
                    } else {
                        pushTri(
                            px[0], px[1], px[2], nx[0], nx[1], nx[2],
                            pz[0], pz[1], pz[2], nz[0], nz[1], nz[2],
                            py[0], py[1], py[2], ny[0], ny[1], ny[2]
                        )
                    }
                }
            }
        }

        // Quick sanity touch of unused helper avoided
        return toMeshData(verts, norms)
    }

    /** Sealed solid dark core cube placed inside the 3x3x3 so no background leaks through seams. */
    fun buildSolidCore(half: Float = 1.41f): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        val h = half

        fun pushFace(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            nx: Float, ny: Float, nz: Float
        ) {
            val pts = arrayOf(p0, p1, p2, p0, p2, p3)
            for (p in pts) {
                verts.add(p[0]); verts.add(p[1]); verts.add(p[2])
                norms.add(nx); norms.add(ny); norms.add(nz)
            }
        }

        pushFace(floatArrayOf(-h, -h, h), floatArrayOf(h, -h, h), floatArrayOf(h, h, h), floatArrayOf(-h, h, h), 0f, 0f, 1f)
        pushFace(floatArrayOf(h, -h, -h), floatArrayOf(-h, -h, -h), floatArrayOf(-h, h, -h), floatArrayOf(h, h, -h), 0f, 0f, -1f)
        pushFace(floatArrayOf(h, -h, h), floatArrayOf(h, -h, -h), floatArrayOf(h, h, -h), floatArrayOf(h, h, h), 1f, 0f, 0f)
        pushFace(floatArrayOf(-h, -h, -h), floatArrayOf(-h, -h, h), floatArrayOf(-h, h, h), floatArrayOf(-h, h, -h), -1f, 0f, 0f)
        pushFace(floatArrayOf(-h, h, h), floatArrayOf(h, h, h), floatArrayOf(h, h, -h), floatArrayOf(-h, h, -h), 0f, 1f, 0f)
        pushFace(floatArrayOf(-h, -h, -h), floatArrayOf(h, -h, -h), floatArrayOf(h, -h, h), floatArrayOf(-h, -h, h), 0f, -1f, 0f)

        return toMeshData(verts, norms)
    }

    /**
     * Rounded-octagon sticker plate lying in the XY plane at z = 0, facing +Z.
     * Slightly domed edge normal gives realistic glossy acrylic tile reflections.
     */
    fun buildStickerPlate(half: Float = 0.422f, cornerCut: Float = 0.082f): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()
        val c = half - cornerCut
        val edgeLift = 0.014f

        val ring = arrayOf(
            floatArrayOf(c, -half),
            floatArrayOf(half, -c),
            floatArrayOf(half, c),
            floatArrayOf(c, half),
            floatArrayOf(-c, half),
            floatArrayOf(-half, c),
            floatArrayOf(-half, -c),
            floatArrayOf(-c, -half)
        )

        val innerScale = 0.88f
        val inner = Array(8) { idx ->
            floatArrayOf(ring[idx][0] * innerScale, ring[idx][1] * innerScale)
        }

        fun addVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            verts.add(x); verts.add(y); verts.add(z)
            norms.add(nx / len); norms.add(ny / len); norms.add(nz / len)
        }

        // Center flat fan
        for (i in 0 until 8) {
            val next = (i + 1) % 8
            addVert(0f, 0f, edgeLift, 0f, 0f, 1f)
            addVert(inner[i][0], inner[i][1], edgeLift, 0f, 0f, 1f)
            addVert(inner[next][0], inner[next][1], edgeLift, 0f, 0f, 1f)
        }

        // Slight glossy bevel skirt around perimeter
        for (i in 0 until 8) {
            val next = (i + 1) % 8
            val ox0 = ring[i][0]; val oy0 = ring[i][1]
            val ox1 = ring[next][0]; val oy1 = ring[next][1]
            val ix0 = inner[i][0]; val iy0 = inner[i][1]
            val ix1 = inner[next][0]; val iy1 = inner[next][1]

            val n0x = ox0 * 0.42f; val n0y = oy0 * 0.42f
            val n1x = ox1 * 0.42f; val n1y = oy1 * 0.42f

            addVert(ix0, iy0, edgeLift, 0f, 0f, 1f)
            addVert(ox0, oy0, 0f, n0x, n0y, 1f)
            addVert(ox1, oy1, 0f, n1x, n1y, 1f)

            addVert(ix0, iy0, edgeLift, 0f, 0f, 1f)
            addVert(ox1, oy1, 0f, n1x, n1y, 1f)
            addVert(ix1, iy1, edgeLift, 0f, 0f, 1f)
        }

        return toMeshData(verts, norms)
    }

    /**
     * Curved 3D turn arrow lying in the XY plane facing +Z.
     * By default points clockwise (negative angle sweep in standard math coords).
     * Renderer flips X scale for CCW arrows.
     */
    fun buildCurvedArrow(
        radius: Float = 0.88f,
        halfWidth: Float = 0.085f,
        startDeg: Float = 148f,
        endDeg: Float = 38f,
        segments: Int = 24
    ): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()

        fun addVert(x: Float, y: Float, z: Float) {
            verts.add(x); verts.add(y); verts.add(z)
            norms.add(0f); norms.add(0f); norms.add(1f)
        }

        val innerR = radius - halfWidth
        val outerR = radius + halfWidth

        for (s in 0 until segments) {
            val t0 = s.toFloat() / segments
            val t1 = (s + 1).toFloat() / segments
            val a0 = Math.toRadians((startDeg + (endDeg - startDeg) * t0).toDouble())
            val a1 = Math.toRadians((startDeg + (endDeg - startDeg) * t1).toDouble())
            val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat()
            val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()

            // Outer->inner CW strip with CCW winding facing +Z
            addVert(c0 * innerR, s0 * innerR, 0f)
            addVert(c0 * outerR, s0 * outerR, 0f)
            addVert(c1 * outerR, s1 * outerR, 0f)

            addVert(c0 * innerR, s0 * innerR, 0f)
            addVert(c1 * outerR, s1 * outerR, 0f)
            addVert(c1 * innerR, s1 * innerR, 0f)
        }

        // Arrowhead at endDeg pointing along clockwise tangent
        val endRad = Math.toRadians(endDeg.toDouble())
        val ce = cos(endRad).toFloat()
        val se = sin(endRad).toFloat()
        // CW tangent direction = (sin, -cos)
        val tx = se
        val ty = -ce
        val headLen = 0.28f
        val headHalfW = 0.20f

        val tipX = ce * radius + tx * headLen
        val tipY = se * radius + ty * headLen
        val bOuterX = ce * (radius + headHalfW)
        val bOuterY = se * (radius + headHalfW)
        val bInnerX = ce * (radius - headHalfW)
        val bInnerY = se * (radius - headHalfW)

        addVert(bInnerX, bInnerY, 0f)
        addVert(bOuterX, bOuterY, 0f)
        addVert(tipX, tipY, 0f)

        return toMeshData(verts, norms)
    }

    /**
     * Curved cylindrical belt arrow hugging an inner slice around the Z axis (centered at z = 0).
     * By default sweeps clockwise looking down from +Z toward origin.
     */
    fun buildSliceBeltArrow(
        radius: Float = 2.26f,
        halfBeltZ: Float = 0.13f,
        startDeg: Float = 142f,
        endDeg: Float = 54f,
        segments: Int = 20
    ): MeshData {
        val verts = ArrayList<Float>()
        val norms = ArrayList<Float>()

        fun addVert(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) {
            verts.add(x); verts.add(y); verts.add(z)
            norms.add(nx); norms.add(ny); norms.add(nz)
        }

        for (s in 0 until segments) {
            val t0 = s.toFloat() / segments
            val t1 = (s + 1).toFloat() / segments
            val a0 = Math.toRadians((startDeg + (endDeg - startDeg) * t0).toDouble())
            val a1 = Math.toRadians((startDeg + (endDeg - startDeg) * t1).toDouble())
            val c0 = cos(a0).toFloat(); val s0 = sin(a0).toFloat()
            val c1 = cos(a1).toFloat(); val s1 = sin(a1).toFloat()

            val x0 = c0 * radius; val y0 = s0 * radius
            val x1 = c1 * radius; val y1 = s1 * radius

            // Two triangles forming outward-facing belt segment
            addVert(x0, y0, -halfBeltZ, c0, s0, 0f)
            addVert(x0, y0, halfBeltZ, c0, s0, 0f)
            addVert(x1, y1, halfBeltZ, c1, s1, 0f)

            addVert(x0, y0, -halfBeltZ, c0, s0, 0f)
            addVert(x1, y1, halfBeltZ, c1, s1, 0f)
            addVert(x1, y1, -halfBeltZ, c1, s1, 0f)
        }

        // Tangent arrowhead at endDeg pointing clockwise (sin, -cos, 0)
        val endRad = Math.toRadians(endDeg.toDouble())
        val ce = cos(endRad).toFloat()
        val se = sin(endRad).toFloat()
        val tx = se
        val ty = -ce
        val headLen = 0.34f
        val headHalfZ = halfBeltZ * 2.15f

        val tipX = ce * radius + tx * headLen
        val tipY = se * radius + ty * headLen
        val bx = ce * radius
        val by = se * radius

        addVert(bx, by, -headHalfZ, ce, se, 0f)
        addVert(bx, by, headHalfZ, ce, se, 0f)
        addVert(tipX, tipY, 0f, ce, se, 0f)

        return toMeshData(verts, norms)
    }

    private fun toMeshData(verts: List<Float>, norms: List<Float>): MeshData {
        val vArr = verts.toFloatArray()
        val nArr = norms.toFloatArray()
        val vb = ByteBuffer.allocateDirect(vArr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(vArr); position(0) }
        val nb = ByteBuffer.allocateDirect(nArr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(nArr); position(0) }
        return MeshData(vb, nb, vArr.size / 3)
    }
}
