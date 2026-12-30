package com.kubodrift.app

import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.gl.CameraCompRotation
import com.kubodrift.app.gl.HandTwistCommit
import com.kubodrift.app.gl.HandTwistEngine
import com.kubodrift.app.gl.MegaminxMeshBuilder
import com.kubodrift.app.gl.PyraminxMeshBuilder
import com.kubodrift.app.gl.ShapeModMeshBuilder
import com.kubodrift.app.gl.Square1MeshBuilder
import com.kubodrift.app.gl.TwistTarget
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbAxis
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

class HandTwistEngineTest {

    private val vw = 1080f
    private val vh = 1920f

    private fun perspectiveM(fovDeg: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val f = 1f / tan(Math.toRadians(fovDeg * 0.5)).toFloat()
        val nf = 1f / (near - far)
        return floatArrayOf(
            f / aspect, 0f, 0f, 0f,
            0f, f, 0f, 0f,
            0f, 0f, (far + near) * nf, -1f,
            0f, 0f, 2f * far * near * nf, 0f
        )
    }

    private fun translateM(tx: Float, ty: Float, tz: Float): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        tx, ty, tz, 1f
    )

    private fun rotYM(deg: Float): FloatArray {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        return floatArrayOf(c, 0f, -s, 0f, 0f, 1f, 0f, 0f, s, 0f, c, 0f, 0f, 0f, 0f, 1f)
    }

    private fun rotXM(deg: Float): FloatArray {
        val r = Math.toRadians(deg.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        return floatArrayOf(1f, 0f, 0f, 0f, 0f, c, s, 0f, 0f, -s, c, 0f, 0f, 0f, 0f, 1f)
    }

    /** Camera looking at origin from +Z with cube rotated by typical home yaw/pitch. */
    private fun defaultMvp(camDist: Float = 8.8f, yawDeg: Float = -34f, pitchDeg: Float = 26f): FloatArray {
        val proj = perspectiveM(36f, vw / vh, 1f, 60f)
        val view = translateM(0f, 0f, -camDist)
        val vp = FloatArray(16)
        HandTwistEngine.mulMat4(vp, proj, view)
        val rot = FloatArray(16)
        HandTwistEngine.mulMat4(rot, rotXM(pitchDeg), rotYM(yawDeg))
        val mvp = FloatArray(16)
        HandTwistEngine.mulMat4(mvp, vp, rot)
        return mvp
    }

    private fun rayAt(mvp: FloatArray, x: Float, y: Float, z: Float): Pair<FloatArray, FloatArray> {
        val screen = HandTwistEngine.projectToScreen(mvp, vw, vh, x, y, z)!!
        val inv = FloatArray(16)
        assertTrue(HandTwistEngine.invertMat4(inv, mvp))
        return HandTwistEngine.unprojectRay(inv, vw, vh, screen.first, screen.second)!!
    }

    @Test
    fun matrixInvertAndRayRoundTrip() {
        val mvp = defaultMvp()
        val inv = FloatArray(16)
        assertTrue(HandTwistEngine.invertMat4(inv, mvp))
        val prod = FloatArray(16)
        HandTwistEngine.mulMat4(prod, mvp, inv)
        for (r in 0..3) {
            for (c in 0..3) {
                val expected = if (r == c) 1f else 0f
                assertEquals(expected, prod[c * 4 + r], 1e-3f)
            }
        }
    }

    @Test
    fun nxnPickingCovers2Through7AndDirectionMatchesCubeMove() {
        val mvp = defaultMvp()
        for (n in 2..7) {
            val pitch = 3.0f / n
            // Hit front face top-right cubie
            val hx = 1.5f - pitch * 0.5f
            val hy = 1.5f - pitch * 0.5f
            val hz = 1.5f
            val (ro, rd) = rayAt(mvp, hx, hy, hz)
            val candidates = HandTwistEngine.pickNxN(ro, rd, mvp, vw, vh, n)
            assertTrue("Expected candidates for ${n}x${n}", candidates.any { it.target == TwistTarget.NxNLayer(CubeFace.U, MoveLayer.OUTER) })
            assertTrue("Expected R candidate for ${n}x${n}", candidates.any { it.target == TwistTarget.NxNLayer(CubeFace.R, MoveLayer.OUTER) })

            val uCand = candidates.first { it.target == TwistTarget.NxNLayer(CubeFace.U, MoveLayer.OUTER) }
            // Dragging left on front face top row should produce U (CW looking from +Y)
            val dragAngle = HandTwistEngine.dragAngleDeg(uCand, -200f, 0f)
            assertTrue("Expected negative angle past snap threshold for left swipe on U, got $dragAngle", dragAngle < -28f)
            val snap = HandTwistEngine.resolveSnapAngle(uCand.target, dragAngle, 0f, cancelled = false)
            assertEquals(-90f, snap, 0.01f)
            assertEquals(HandTwistCommit.NxN(CubeMove.U), HandTwistEngine.buildCommit(uCand.target, snap))
        }

        // 4x4 inner slice & 7x7 third inner slice
        val (ro4, rd4) = rayAt(mvp, 0f, 1.5f - 1.5f * (3f / 4f), 1.5f)
        val c4 = HandTwistEngine.pickNxN(ro4, rd4, mvp, vw, vh, 4)
        assertTrue(c4.any { it.target == TwistTarget.NxNLayer(CubeFace.U, MoveLayer.INNER) })

        val (ro7, rd7) = rayAt(mvp, 0f, 1.5f - 2.5f * (3f / 7f), 1.5f)
        val c7 = HandTwistEngine.pickNxN(ro7, rd7, mvp, vw, vh, 7)
        assertTrue(c7.any { it.target == TwistTarget.NxNLayer(CubeFace.U, MoveLayer.INNER_3) })

        // Odd NxN (3, 5, 7) exact middle slices yield both X and Y middle-slice candidates
        for ((n, expectedLayer) in listOf(3 to MoveLayer.OUTER, 5 to MoveLayer.WIDE, 7 to MoveLayer.WIDE_3)) {
            val (roMid, rdMid) = rayAt(mvp, 0f, 0f, 1.5f)
            val midCands = HandTwistEngine.pickNxN(roMid, rdMid, mvp, vw, vh, n)
            assertTrue("Expected X middle slice for ${n}x${n}", midCands.any { it.target == TwistTarget.NxNMiddleSlice(0, n) })
            assertTrue("Expected Y middle slice for ${n}x${n}", midCands.any { it.target == TwistTarget.NxNMiddleSlice(1, n) })

            val res = HandTwistEngine.resolveCommit(TwistTarget.NxNMiddleSlice(0, n), 90f)
            assertNotNull(res)
            assertEquals(CameraCompRotation(1f, 0f, 0f, 90f), res!!.cameraComp)
            val commit = res.commit as HandTwistCommit.NxN
            assertEquals(
                listOf(CubeMove.of(CubeFace.R, expectedLayer, 1), CubeMove.of(CubeFace.L, expectedLayer, -1)),
                commit.moves
            )
            // Centers must stay strictly canonical for all solvers after committing a middle-slice turn
            val after = CubeState.solved(n).applyMoves(commit.moves)
            for (face in CubeFace.entries) {
                val mid = n / 2
                assertEquals(
                    "Center on $face must remain canonical for ${n}x${n}",
                    face.defaultCenter,
                    after.get(face, mid, mid)
                )
            }
        }
    }

    @Test
    fun mirrorAndMastermorphixPickOuterFacesAndMiddleSlices() {
        val mvp = defaultMvp(camDist = 10.5f)
        // Mirror front-top-right piece (slot ix=2, iy=2, iz=2)
        val (roM, rdM) = rayAt(mvp, 1.2f, 0.8f, 1.84f)
        val cM = HandTwistEngine.pickMirror(roM, rdM, mvp, vw, vh, SuperCube3x3State.SOLVED)
        assertTrue(cM.any { it.target == TwistTarget.ShapeModLayer(CubeFace.U) })
        assertTrue(cM.any { it.target == TwistTarget.ShapeModLayer(CubeFace.R) })

        // Solved Mirror Cube center hits middle slices
        val (roMC, rdMC) = rayAt(mvp, 0f, 0f, 1.84f)
        val cMC = HandTwistEngine.pickMirror(roMC, rdMC, mvp, vw, vh, SuperCube3x3State.SOLVED)
        assertTrue("Expected Mirror X middle slice", cMC.any { it.target == TwistTarget.ShapeModMiddleSlice(0) })
        assertTrue("Expected Mirror Y middle slice", cMC.any { it.target == TwistTarget.ShapeModMiddleSlice(1) })
        val mirrorMidRes = HandTwistEngine.resolveCommit(TwistTarget.ShapeModMiddleSlice(0), 90f)
        assertNotNull(mirrorMidRes)
        assertEquals(CameraCompRotation(1f, 0f, 0f, 90f), mirrorMidRes!!.cameraComp)
        val mirrorMidCommit = mirrorMidRes.commit as HandTwistCommit.ShapeMod
        assertEquals(listOf(CubeMove.R, CubeMove.L_PRIME), mirrorMidCommit.moves)
        val afterMirrorMid = SuperCube3x3State.SOLVED.applyMoves(mirrorMidCommit.moves)
        assertTrue(afterMirrorMid.toCubeState().size == 3)

        // Scrambled Mirror Cube still picks cleanly across front face
        val scrambledState = SuperCube3x3State.SOLVED.applyMoves(
            listOf(CubeMove.R, CubeMove.U, CubeMove.F_PRIME, CubeMove.L2, CubeMove.D)
        )
        val cMS = HandTwistEngine.pickMirror(roM, rdM, mvp, vw, vh, scrambledState)
        assertTrue("Expected scrambled Mirror candidates", cMS.isNotEmpty())
        assertTrue(HandTwistEngine.resolveCommit(cMS.first().target, -90f)?.commit is HandTwistCommit.ShapeMod)

        val morphPieces = ShapeModMeshBuilder.buildMastermorphixPieces()
        // Solved Mastermorphix corner/edge area + center ridge area
        val (roP, rdP) = rayAt(mvp, 0.8f, 0.8f, 0.8f)
        val cP = HandTwistEngine.pickMastermorphix(roP, rdP, mvp, vw, vh, SuperCube3x3State.SOLVED, morphPieces)
        assertTrue("Expected Mastermorphix candidates", cP.isNotEmpty())
        val commit = HandTwistEngine.buildCommit(cP.first().target, -90f)
        assertTrue(commit is HandTwistCommit.ShapeMod)

        val (roPC, rdPC) = rayAt(mvp, 0f, 0f, 1.5f)
        val cPC = HandTwistEngine.pickMastermorphix(roPC, rdPC, mvp, vw, vh, SuperCube3x3State.SOLVED, morphPieces)
        assertTrue("Expected Mastermorphix center ridge candidates", cPC.isNotEmpty())
        val cPS = HandTwistEngine.pickMastermorphix(roPC, rdPC, mvp, vw, vh, scrambledState, morphPieces)
        assertTrue("Expected scrambled Mastermorphix candidates", cPS.isNotEmpty())
        assertTrue(HandTwistEngine.resolveCommit(cPS.first().target, 90f)?.commit is HandTwistCommit.ShapeMod)
    }

    @Test
    fun pyraminxTipVsBodyAndBaseLayerPickingAndCommit() {
        val mvp = defaultMvp(camDist = 10f, yawDeg = 0f, pitchDeg = 12f)
        val (u, l, r) = PyraminxMeshBuilderFacePoints.front
        // Near U apex -> tipOnly = true for horizontal drag
        val tx = u[0] * 0.85f + l[0] * 0.075f + r[0] * 0.075f
        val ty = u[1] * 0.85f + l[1] * 0.075f + r[1] * 0.075f
        val tz = u[2] * 0.85f + l[2] * 0.075f + r[2] * 0.075f
        val (roT, rdT) = rayAt(mvp, tx, ty, tz)
        val tipCands = HandTwistEngine.pickPyraminx(roT, rdT, mvp, vw, vh)
        assertTrue(tipCands.any { it.target == TwistTarget.PyraminxLayer(PyraminxAxis.U, tipOnly = true) })
        val tipLocked = HandTwistEngine.lockCandidate(tipCands, -120f, 0f)
        assertEquals(TwistTarget.PyraminxLayer(PyraminxAxis.U, tipOnly = true), tipLocked?.target)
        assertEquals(
            HandTwistCommit.Pyraminx(PyraminxMove.u),
            HandTwistEngine.buildCommit(tipLocked!!.target, -120f)
        )

        // Bottom-middle row on face F (wU=0.15, wL=0.425, wR=0.425) -> includes PyraminxBaseLayer(U)
        val bx = u[0] * 0.15f + l[0] * 0.425f + r[0] * 0.425f
        val by = u[1] * 0.15f + l[1] * 0.425f + r[1] * 0.425f
        val bz = u[2] * 0.15f + l[2] * 0.425f + r[2] * 0.425f
        val (roBot, rdBot) = rayAt(mvp, bx, by, bz)
        val botCands = HandTwistEngine.pickPyraminx(roBot, rdBot, mvp, vw, vh)
        assertTrue(
            "Expected PyraminxBaseLayer(U) on bottom row, got ${botCands.map { it.target }}",
            botCands.any { it.target == TwistTarget.PyraminxBaseLayer(PyraminxAxis.U) }
        )
        val baseLocked = HandTwistEngine.lockCandidate(botCands, 150f, 0f)
        assertEquals(TwistTarget.PyraminxBaseLayer(PyraminxAxis.U), baseLocked?.target)
        val (ux, uy, uz) = PyraminxMeshBuilder.axisVector(PyraminxAxis.U)
        val baseRes = HandTwistEngine.resolveCommit(baseLocked!!.target, 120f)
        assertEquals(HandTwistCommit.Pyraminx(PyraminxMove.U), baseRes?.commit)
        assertEquals(CameraCompRotation(ux, uy, uz, 120f), baseRes?.cameraComp)

        // Mid-face -> body layers (tipOnly = false)
        val mx = (u[0] + l[0] + r[0]) / 3f
        val my = (u[1] + l[1] + r[1]) / 3f
        val mz = (u[2] + l[2] + r[2]) / 3f
        val (roB, rdB) = rayAt(mvp, mx, my, mz)
        val bodyCands = HandTwistEngine.pickPyraminx(roB, rdB, mvp, vw, vh)
        assertTrue(bodyCands.isNotEmpty())
        assertTrue(bodyCands.none { (it.target as? TwistTarget.PyraminxLayer)?.tipOnly == true })
    }

    @Test
    fun skewbAndMegaminxPickingAndSnap() {
        val mvp = defaultMvp(camDist = 9.5f)
        // Skewb front-center anchor corner UFR (+1.4, +1.4, +1.48) now yields all 3 invertedHalf cuts
        val (roAnchor, rdAnchor) = rayAt(mvp, 1.4f, 1.4f, 1.48f)
        val anchorCands = HandTwistEngine.pickSkewb(roAnchor, rdAnchor, mvp, vw, vh)
        assertEquals(3, anchorCands.size)
        assertTrue(anchorCands.all { (it.target as TwistTarget.SkewbLayer).invertedHalf })
        val invRes = HandTwistEngine.resolveCommit(TwistTarget.SkewbLayer(SkewbAxis.L, invertedHalf = true), 120f)
        assertEquals(HandTwistCommit.Skewb(SkewbMove.L), invRes?.commit)
        val (lx, ly, lz) = SkewbAxis.L.triple()
        assertEquals(CameraCompRotation(lx, ly, lz, 120f), invRes?.cameraComp)

        // Skewb F center yields 2 orthogonal closest cuts (deduplicating farther parallel diagonals)
        val (roCenter, rdCenter) = rayAt(mvp, 0.1f, 0.2f, 1.48f)
        val centerCands = HandTwistEngine.pickSkewb(roCenter, rdCenter, mvp, vw, vh)
        assertEquals("Expected 2 orthogonal Skewb cuts on F center, got ${centerCands.map { it.target }}", 2, centerCands.size)
        val centerAxes = centerCands.map { (it.target as TwistTarget.SkewbLayer).axis }.toSet()
        assertEquals(setOf(SkewbAxis.L, SkewbAxis.U), centerAxes)

        // Skewb DLF corner should include non-inverted L axis
        val (roL, rdL) = rayAt(mvp, -1.2f, -1.2f, 1.48f)
        val skewbCands = HandTwistEngine.pickSkewb(roL, rdL, mvp, vw, vh)
        assertTrue(skewbCands.any { it.target == TwistTarget.SkewbLayer(SkewbAxis.L, invertedHalf = false) })
        assertEquals(
            HandTwistCommit.Skewb(SkewbMove.L),
            HandTwistEngine.buildCommit(TwistTarget.SkewbLayer(SkewbAxis.L, invertedHalf = false), -120f)
        )

        // Megaminx hit near F-U edge
        val megaMvp = defaultMvp(camDist = 10f, yawDeg = -18f, pitchDeg = 22f)
        val r = MegaminxMeshBuilder.SCALE
        val p = floatArrayOf(0f, MegaminxFace.U.ny * r, MegaminxFace.F.nz * r * 0.85f)
        val (roMg, rdMg) = rayAt(megaMvp, p[0], p[1], p[2])
        val megaCands = HandTwistEngine.pickMegaminx(roMg, rdMg, megaMvp, vw, vh)
        assertNotNull(megaCands.firstOrNull())
        val megaSnap = HandTwistEngine.resolveSnapAngle(TwistTarget.MegaminxLayer(MegaminxFace.U), -26f, 0f, false)
        assertEquals(-72f, megaSnap, 0.01f)
        assertEquals(
            HandTwistCommit.Megaminx(MegaminxMove.U),
            HandTwistEngine.buildCommit(TwistTarget.MegaminxLayer(MegaminxFace.U), megaSnap)
        )
    }

    @Test
    fun square1PickingBlockedSliceAndTurnCommitSigns() {
        val mvp = defaultMvp(camDist = 9.5f, yawDeg = -28f, pitchDeg = 22f)
        val meshes = Square1MeshBuilder.buildMeshes()

        // Hit top-front-right corner (sliceable right half)
        val (roTop, rdTop) = rayAt(mvp, 0.9f, 1.1f, 1.50f)
        val topCands = HandTwistEngine.pickSquare1(roTop, rdTop, mvp, vw, vh, Square1State.SOLVED, meshes)
        assertTrue(topCands.any { it.target == TwistTarget.Square1Turn(isTop = true) })
        assertTrue(topCands.any { it.target == TwistTarget.Square1Slice(canSlice = true) })

        // Verify U/D sign agreement with CubeRenderer
        assertEquals(
            HandTwistCommit.Square1(Square1Move.Turn(-1, 0)),
            HandTwistEngine.buildCommit(TwistTarget.Square1Turn(isTop = true), 30f)
        )
        assertEquals(
            HandTwistCommit.Square1(Square1Move.Turn(0, 1)),
            HandTwistEngine.buildCommit(TwistTarget.Square1Turn(isTop = false), 30f)
        )
        assertEquals(
            HandTwistCommit.Square1(Square1Move.Slice),
            HandTwistEngine.buildCommit(TwistTarget.Square1Slice(canSlice = true), 180f)
        )

        // Blocked slice must always snap back to 0° and never commit
        val blocked = TwistTarget.Square1Slice(canSlice = false)
        assertEquals(0f, HandTwistEngine.resolveSnapAngle(blocked, 95f, 600f, cancelled = false), 0.01f)
        assertNull(HandTwistEngine.buildCommit(blocked, 180f))

        // Unaligned / cancelled gestures must bounce back
        assertEquals(
            0f,
            HandTwistEngine.resolveSnapAngle(TwistTarget.NxNLayer(CubeFace.U, MoveLayer.OUTER), 70f, 500f, cancelled = true),
            0.01f
        )
        // Quick flick past velocity threshold commits even below angle threshold
        assertEquals(
            -90f,
            HandTwistEngine.resolveSnapAngle(TwistTarget.NxNLayer(CubeFace.U, MoveLayer.OUTER), -12f, -350f, cancelled = false),
            0.01f
        )
    }

    private object PyraminxMeshBuilderFacePoints {
        private const val R = 2.15f
        private val SQRT6_OVER_3 = (kotlin.math.sqrt(6.0) / 3.0).toFloat()
        private val SQRT2_OVER_3 = (kotlin.math.sqrt(2.0) / 3.0).toFloat()
        val front = Triple(
            floatArrayOf(0f, R, 0f),
            floatArrayOf(-SQRT6_OVER_3 * R, -R / 3f, SQRT2_OVER_3 * R),
            floatArrayOf(SQRT6_OVER_3 * R, -R / 3f, SQRT2_OVER_3 * R)
        )
    }
}
