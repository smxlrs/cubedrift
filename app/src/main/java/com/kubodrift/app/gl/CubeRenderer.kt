package com.kubodrift.app.gl

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicInteger
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

data class MoveAnimationRequest(
    val id: Long,
    val baseState: CubeState,
    val move: CubeMove,
    val durationMs: Long,
    val showArrow: Boolean = true
)

/** Rapid multi-move sequence executed entirely on the 120Hz GL thread with zero coroutine jitter. */
data class MoveQueueRequest(
    val id: Long,
    val startState: CubeState,
    val moves: List<CubeMove>,
    val stepDurationsMs: List<Long>
)

data class PyraminxMoveAnimationRequest(
    val id: Long,
    val baseState: PyraminxState,
    val move: PyraminxMove,
    val durationMs: Long = 520L,
    val showArrow: Boolean = true
)

data class PyraminxMoveQueueRequest(
    val id: Long,
    val startState: PyraminxState,
    val moves: List<PyraminxMove>,
    val stepDurationsMs: List<Long>
)

data class SkewbMoveAnimationRequest(
    val id: Long,
    val baseState: SkewbState,
    val move: SkewbMove,
    val durationMs: Long = 520L,
    val showArrow: Boolean = true
)

data class SkewbMoveQueueRequest(
    val id: Long,
    val startState: SkewbState,
    val moves: List<SkewbMove>,
    val stepDurationsMs: List<Long>
)

data class MegaminxMoveAnimationRequest(
    val id: Long,
    val baseState: MegaminxState,
    val move: MegaminxMove,
    val durationMs: Long = 520L,
    val showArrow: Boolean = true
)

data class MegaminxMoveQueueRequest(
    val id: Long,
    val startState: MegaminxState,
    val moves: List<MegaminxMove>,
    val stepDurationsMs: List<Long>
)

data class Square1MoveAnimationRequest(
    val id: Long,
    val baseState: Square1State,
    val move: Square1Move,
    val durationMs: Long = 520L,
    val showArrow: Boolean = true
)

data class Square1MoveQueueRequest(
    val id: Long,
    val startState: Square1State,
    val moves: List<Square1Move>,
    val stepDurationsMs: List<Long>
)

data class Square1PartialPreview(
    val topPairs: List<Pair<Int, Int>>,
    val bottomPairs: List<Pair<Int, Int>>,
    val equatorFlipped: Boolean,
    val nextSlotIsTop: Boolean,
    val nextSlotIndex: Int // -1 if active layer is full
)

data class ShapeModMoveAnimationRequest(
    val id: Long,
    val baseState: SuperCube3x3State,
    val move: CubeMove,
    val durationMs: Long = 520L,
    val showArrow: Boolean = true
)

data class ShapeModMoveQueueRequest(
    val id: Long,
    val startState: SuperCube3x3State,
    val moves: List<CubeMove>,
    val stepDurationsMs: List<Long>
)

/**
 * High-craft OpenGL ES 2.0 3D Rubik's Cube renderer.
 * Features:
 * - Chamfered dark cubie bodies with glossy rounded-octagon stickers
 * - Exact layer-turn animation with cubic ease-in-out curve
 * - 3D glowing curved turn arrow floating outside the active rotating face
 * - Gimbal-lock-free quaternion trackball rotation (infinite 360° horizontal & vertical)
 * - Smooth inertial fling & shortest-arc SLERP reset
 * - Fully opaque gradient backdrop seamlessly matching #090D16 (no system gesture transparency)
 */
class CubeRenderer : GLSurfaceView.Renderer {

    private var program = 0
    private var aPosition = 0
    private var aNormal = 0
    private var uMVPMatrix = 0
    private var uModelMatrix = 0
    private var uColor = 0
    private var uCameraPos = 0
    private var uAlpha = 0
    private var uShininess = 0
    private var uSpecularStrength = 0
    private var uUnlit = 0

    // Opaque fullscreen background shader & quad
    private var bgProgram = 0
    private var bgAPos = 0
    private var bgUAspect = 0
    private var bgULightMode = 0
    private var bgUCenter = 0
    private lateinit var bgQuadBuffer: FloatBuffer
    private var viewportAspect = 1f

    @Volatile
    private var targetLightMode = false
    @Volatile
    private var lightModeInitialized = false
    @Volatile
    private var lightModeBlend = 0f

    private lateinit var cubieMesh: MeshData
    private lateinit var coreMesh: MeshData
    private lateinit var stickerMesh: MeshData
    private lateinit var arrowMesh: MeshData
    private lateinit var sliceBeltArrowMesh: MeshData
    @Volatile
    private var pyraminxPieces: List<PyraminxPieceMesh>? = null
    @Volatile
    private var skewbPieces: List<SkewbPieceMesh>? = null
    @Volatile
    private var megaminxPieces: List<MegaminxPieceMesh>? = null
    private var megaminxCoreMesh: MeshData? = null
    @Volatile
    private var square1Meshes: Square1Meshes? = null
    @Volatile
    private var mirrorPieces: Array<ShapeModPieceMesh?>? = null
    @Volatile
    private var mastermorphixPieces: Array<ShapeModPieceMesh?>? = null
    private var shapeModCoreMesh: MeshData? = null
    private var mastermorphixCoreMesh: MeshData? = null

    // Live Mirror Cube thickness-grid preview (updates every cell immediately even before full 54-cell validity)
    @Volatile
    private var mirrorThicknessPreviewGrid: List<CubeColor?>? = null
    private var lastBuiltMirrorGrid: List<CubeColor?>? = null
    private var mirrorGridPieces: Array<ShapeModPieceMesh?>? = null

    // Live Square-1 partial assembly preview
    @Volatile
    private var square1PartialPreview: Square1PartialPreview? = null

    // 3D slot flash pulse feedback for piece-assembly editors
    @Volatile
    private var flashShapeModSlotId: Int = -1
    @Volatile
    private var flashShapeModStartNs: Long = 0L
    @Volatile
    private var flashSq1Active: Boolean = false
    @Volatile
    private var flashSq1IsTop: Boolean = true
    @Volatile
    private var flashSq1Slot: Int = -1
    @Volatile
    private var flashSq1StartNs: Long = 0L
    private val flashColorScratch = FloatArray(3)
    private val ghostCyanColor = floatArrayOf(0.22f, 0.74f, 0.97f)

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val cubeWorldRotMatrix = FloatArray(16)
    private val cubeTransform = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val layerRotMatrix = FloatArray(16)
    private val cubieLocalMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val stickerLocalMatrix = FloatArray(16)
    private val arrowBaseRot = FloatArray(16)

    // Per-frame GL state cache to minimize redundant driver state switches at 120Hz
    private var boundMesh: MeshData? = null
    private var lastAlpha: Float = -1f
    private var lastShininess: Float = -1f
    private var lastSpecStrength: Float = -1f
    private var lastUnlit: Int = -1

    // Authoritative cube state rendered when idle
    @Volatile
    private var targetState: CubeState = CubeState.SOLVED

    // Bitmask of CubeFace ordinals rendered as neutral unscanned slate (for centerless scanning)
    @Volatile
    private var unscannedFaceMask: Int = 0
    private val unscannedColor = floatArrayOf(0.18f, 0.22f, 0.30f)

    // Active single-move animation state
    @Volatile
    private var activeAnim: MoveAnimationRequest? = null
    @Volatile
    private var activeAnimStartNs: Long = 0L
    private var lastSubmittedAnimId: Long = -1L

    // Active rapid move queue (GL-thread native, zero Compose/coroutine jitter)
    private val queueLock = Any()
    private var activeQueueId: Long = -1L
    private var lastSubmittedQueueId: Long = -1L
    private var queueState: CubeState = CubeState.SOLVED
    private var queueMoves: List<CubeMove> = emptyList()
    private var queueDurationsMs: List<Long> = emptyList()
    private var queueIndex: Int = 0
    private var queueElapsedMs: Float = 0f

    // Pyraminx render mode & state/animation queues
    @Volatile
    private var renderModePyraminx: Boolean = false
    @Volatile
    private var targetPyraminxState: PyraminxState = PyraminxState.SOLVED
    @Volatile
    private var activePyraminxAnim: PyraminxMoveAnimationRequest? = null
    @Volatile
    private var activePyraminxAnimStartNs: Long = 0L
    private var lastSubmittedPyraminxAnimId: Long = -1L

    private val pyraQueueLock = Any()
    private var activePyraQueueId: Long = -1L
    private var lastSubmittedPyraQueueId: Long = -1L
    private var pyraQueueState: PyraminxState = PyraminxState.SOLVED
    private var pyraQueueMoves: List<PyraminxMove> = emptyList()
    private var pyraQueueDurationsMs: List<Long> = emptyList()
    private var pyraQueueIndex: Int = 0
    private var pyraQueueElapsedMs: Float = 0f

    // Skewb render mode & state/animation queues
    @Volatile
    private var renderModeSkewb: Boolean = false
    @Volatile
    private var targetSkewbState: SkewbState = SkewbState.SOLVED
    @Volatile
    private var activeSkewbAnim: SkewbMoveAnimationRequest? = null
    @Volatile
    private var activeSkewbAnimStartNs: Long = 0L
    private var lastSubmittedSkewbAnimId: Long = -1L

    private val skewbQueueLock = Any()
    private var activeSkewbQueueId: Long = -1L
    private var lastSubmittedSkewbQueueId: Long = -1L
    private var skewbQueueState: SkewbState = SkewbState.SOLVED
    private var skewbQueueMoves: List<SkewbMove> = emptyList()
    private var skewbQueueDurationsMs: List<Long> = emptyList()
    private var skewbQueueIndex: Int = 0
    private var skewbQueueElapsedMs: Float = 0f

    // Megaminx render mode & state/animation queues
    @Volatile
    private var renderModeMegaminx: Boolean = false
    @Volatile
    private var targetMegaminxState: MegaminxState = MegaminxState.SOLVED
    @Volatile
    private var activeMegaminxAnim: MegaminxMoveAnimationRequest? = null
    @Volatile
    private var activeMegaminxAnimStartNs: Long = 0L
    private var lastSubmittedMegaminxAnimId: Long = -1L

    private val megaQueueLock = Any()
    private var activeMegaQueueId: Long = -1L
    private var lastSubmittedMegaQueueId: Long = -1L
    private var megaQueueState: MegaminxState = MegaminxState.SOLVED
    private var megaQueueMoves: List<MegaminxMove> = emptyList()
    private var megaQueueDurationsMs: List<Long> = emptyList()
    private var megaQueueIndex: Int = 0
    private var megaQueueElapsedMs: Float = 0f

    // Square-1 render mode & state/animation queues
    @Volatile
    private var renderModeSquare1: Boolean = false
    @Volatile
    private var targetSquare1State: Square1State = Square1State.SOLVED
    @Volatile
    private var activeSquare1Anim: Square1MoveAnimationRequest? = null
    @Volatile
    private var activeSquare1AnimStartNs: Long = 0L
    private var lastSubmittedSquare1AnimId: Long = -1L

    private val sq1QueueLock = Any()
    private var activeSq1QueueId: Long = -1L
    private var lastSubmittedSq1QueueId: Long = -1L
    private var sq1QueueState: Square1State = Square1State.SOLVED
    private var sq1QueueMoves: List<Square1Move> = emptyList()
    private var sq1QueueDurationsMs: List<Long> = emptyList()
    private var sq1QueueIndex: Int = 0
    private var sq1QueueElapsedMs: Float = 0f
    private val sq1PieceLocal = FloatArray(16)
    private val sq1SliceRot = FloatArray(16)
    private val sq1LayerRot = FloatArray(16)

    // 3x3 Shape-mod (Mirror Cube & Mastermorphix) render state & animation queues
    @Volatile
    private var renderModeMirror: Boolean = false
    @Volatile
    private var renderModeMastermorphix: Boolean = false
    @Volatile
    private var targetShapeModState: SuperCube3x3State = SuperCube3x3State.SOLVED
    @Volatile
    private var activeShapeModAnim: ShapeModMoveAnimationRequest? = null
    @Volatile
    private var activeShapeModAnimStartNs: Long = 0L
    private var lastSubmittedShapeModAnimId: Long = -1L

    private val shapeModQueueLock = Any()
    private var activeShapeModQueueId: Long = -1L
    private var lastSubmittedShapeModQueueId: Long = -1L
    private var shapeModQueueState: SuperCube3x3State = SuperCube3x3State.SOLVED
    private var shapeModQueueMoves: List<CubeMove> = emptyList()
    private var shapeModQueueDurationsMs: List<Long> = emptyList()
    private var shapeModQueueIndex: Int = 0
    private var shapeModQueueElapsedMs: Float = 0f

    // Quaternion trackball state: (x, y, z, w)
    private val cameraLock = Any()
    private val defaultQuatWhite: FloatArray = normalizeQuat(
        mulQuat(
            quatFromAxisAngle(1f, 0f, 0f, 26f),
            quatFromAxisAngle(0f, 1f, 0f, -34f)
        )
    )
    // Yellow (D) on top (+Y) while keeping Green (F) forward (+Z)
    private val defaultQuatYellow: FloatArray = normalizeQuat(
        mulQuat(defaultQuatWhite, quatFromAxisAngle(0f, 0f, 1f, 180f))
    )
    @Volatile
    private var topFaceYellow: Boolean = false
    private var topFaceInitialized: Boolean = false
    // Aligns White (U) face straight toward camera (+Z) with Blue (B) face straight UP (+Y)
    private val whiteFaceQuat: FloatArray = normalizeQuat(quatFromAxisAngle(1f, 0f, 0f, 90f))
    private val rotQuat = defaultQuatWhite.copyOf()
    private var camDist = DEFAULT_CAM_DIST
    private var velX = 0f // screen-space horizontal angular velocity (deg/s around +Y)
    private var velY = 0f // screen-space vertical angular velocity (deg/s around +X)
    private var resettingCamera = false
    private var resetAngSpeed = 0f // deg/s for linear-acceleration kinematic reset
    private var lastFrameNs = SystemClock.elapsedRealtimeNanos()

    // Scan-dive & face-to-face transition state (shared linear-acceleration angular kinematics)
    private var scanDiveActive = false
    private var scanDiveStartQuat = defaultQuatWhite.copyOf()
    private var scanDiveTargetQuat = whiteFaceQuat.copyOf()
    private var scanDiveStartDist = DEFAULT_CAM_DIST
    private var scanDiveStartCenterX = 0.50f
    private var scanDiveStartCenterY = 0.44f
    private var scanDiveInitialDeg = 90f
    private var scanDiveAngSpeed = 0f
    private var scanDiveZoomProgress = 0f
    private var scanDiveHandOffFired = false
    private var scanDiveCallback: (() -> Unit)? = null
    private var scanDiveEase = 0f

    private var faceTransitionActive = false
    private var faceTransitionStartQuat = whiteFaceQuat.copyOf()
    private var faceTransitionTargetQuat = whiteFaceQuat.copyOf()
    private var faceTransitionInitialDeg = 90f
    private var faceTransitionAngSpeed = 0f
    private var faceTransitionFadeOutFired = false
    private var faceTransitionFadeOutCb: (() -> Unit)? = null
    private var faceTransitionCallback: (() -> Unit)? = null

    // Smooth linear camera framing targets
    private var targetFramingScale = 1.18f
    private var targetCenterX = 0.50f
    private var currentCenterX = 0.50f
    private var targetCenterY = 0.44f
    private var currentCenterY = 0.44f
    private var camDistInitialized = false
    private var lockedToScanViewfinder = false

    // Pre-allocated camera frame snapshot (zero allocations per 120Hz frame)
    private val frameQuat = FloatArray(4)
    private var frameCamDist = DEFAULT_CAM_DIST
    private var frameCenterX = 0.50f
    private var frameCenterY = 0.44f
    private var frameDiveEase = 0f
    private var lastFloatY = 0f

    private val mainHandler = Handler(Looper.getMainLooper())

    // Subtle idle float breathing angle
    private var startTimeNs = SystemClock.elapsedRealtimeNanos()

    var onAnimationFinished: ((Long) -> Unit)? = null
    var onMoveQueueFinished: ((Long) -> Unit)? = null
    var onHandTwistCommitted: ((HandTwistCommit) -> Unit)? = null

    private val pendingHandTwistCommits = AtomicInteger(0)

    // Pick matrix snapshot updated every frame on GL thread for accurate ray unprojection
    private val pickLock = Any()
    private val snapMvp = FloatArray(16)
    private var snapVw = 0f
    private var snapVh = 0f
    private var snapReady = false

    // Real-time interactive hand-twist state machine (Scheme B: live drag + magnetic snap)
    private enum class HandTwistPhase { IDLE, PENDING, DRAGGING, SNAPPING }
    private val handTwistLock = Any()
    private var htPhase = HandTwistPhase.IDLE
    private var htStartX = 0f
    private var htStartY = 0f
    private var htCandidates: List<TwistCandidate> = emptyList()
    private var htLocked: TwistCandidate? = null
    private var htLiveAngleDeg = 0f
    private var htAngularVelDegPerSec = 0f
    private var htLastMoveNs = 0L
    private var htSnapStartDeg = 0f
    private var htSnapTargetDeg = 0f
    private var htSnapStartNs = 0L
    private var htSnapDurationMs = 120f

    fun ackHandTwistCommit() {
        pendingHandTwistCommits.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun isHandTwistActive(): Boolean = synchronized(handTwistLock) {
        htPhase == HandTwistPhase.DRAGGING || htPhase == HandTwistPhase.SNAPPING
    }

    fun cancelHandTwist() {
        synchronized(handTwistLock) {
            htPhase = HandTwistPhase.IDLE
            htCandidates = emptyList()
            htLocked = null
            htLiveAngleDeg = 0f
            htAngularVelDegPerSec = 0f
        }
        pendingHandTwistCommits.set(0)
    }

    private fun hasActiveProgrammaticAnimation(): Boolean = when {
        renderModePyraminx -> activePyraminxAnim != null || synchronized(pyraQueueLock) { activePyraQueueId >= 0L }
        renderModeSkewb -> activeSkewbAnim != null || synchronized(skewbQueueLock) { activeSkewbQueueId >= 0L }
        renderModeMegaminx -> activeMegaminxAnim != null || synchronized(megaQueueLock) { activeMegaQueueId >= 0L }
        renderModeSquare1 -> activeSquare1Anim != null || synchronized(sq1QueueLock) { activeSq1QueueId >= 0L }
        renderModeMirror || renderModeMastermorphix ->
            activeShapeModAnim != null || synchronized(shapeModQueueLock) { activeShapeModQueueId >= 0L }
        else -> activeAnim != null || synchronized(queueLock) { activeQueueId >= 0L }
    }

    private fun applyCommitOnGlThread(res: HandTwistResolution, onGlThread: Boolean) {
        when (val commit = res.commit) {
            is HandTwistCommit.NxN -> targetState = targetState.applyMoves(commit.moves)
            is HandTwistCommit.ShapeMod -> targetShapeModState = targetShapeModState.applyMoves(commit.moves)
            is HandTwistCommit.Pyraminx -> targetPyraminxState = targetPyraminxState.applyMove(commit.move)
            is HandTwistCommit.Skewb -> targetSkewbState = targetSkewbState.applyMove(commit.move)
            is HandTwistCommit.Megaminx -> targetMegaminxState = targetMegaminxState.applyMove(commit.move)
            is HandTwistCommit.Square1 -> targetSquare1State = targetSquare1State.applyMove(commit.move)
        }
        val comp = res.cameraComp
        if (comp != null) {
            val nextQuat: FloatArray
            synchronized(cameraLock) {
                val qComp = quatFromAxisAngle(comp.axisX, comp.axisY, comp.axisZ, comp.angleDeg)
                nextQuat = normalizeQuat(mulQuat(rotQuat, qComp))
                System.arraycopy(nextQuat, 0, rotQuat, 0, 4)
                if (onGlThread) {
                    System.arraycopy(nextQuat, 0, frameQuat, 0, 4)
                }
            }
            if (onGlThread) {
                quatToMatrix(nextQuat, cubeWorldRotMatrix)
                Matrix.setIdentityM(cubeTransform, 0)
                Matrix.translateM(cubeTransform, 0, 0f, lastFloatY, 0f)
                Matrix.multiplyMM(tempMatrix, 0, cubeTransform, 0, cubeWorldRotMatrix, 0)
                System.arraycopy(tempMatrix, 0, cubeTransform, 0, 16)
                synchronized(pickLock) {
                    Matrix.multiplyMM(snapMvp, 0, vpMatrix, 0, cubeTransform, 0)
                }
            }
        }
        pendingHandTwistCommits.incrementAndGet()
        mainHandler.post { onHandTwistCommitted?.invoke(res.commit) }
    }

    fun beginHandTwist(x: Float, y: Float, density: Float): Boolean {
        synchronized(cameraLock) {
            if (scanDiveActive || faceTransitionActive) return false
        }
        if (hasActiveProgrammaticAnimation()) return false

        // Atomically finalize any in-flight snap so fast consecutive swipes never drop a turn
        var prevRes: HandTwistResolution? = null
        synchronized(handTwistLock) {
            if (htPhase == HandTwistPhase.SNAPPING) {
                val locked = htLocked
                if (locked != null) {
                    prevRes = HandTwistEngine.resolveCommit(locked.target, htSnapTargetDeg)
                }
                htPhase = HandTwistPhase.IDLE
                htCandidates = emptyList()
                htLocked = null
                htLiveAngleDeg = 0f
                htAngularVelDegPerSec = 0f
            }
        }
        if (prevRes != null) {
            applyCommitOnGlThread(prevRes!!, onGlThread = false)
        }

        val mvpCopy = FloatArray(16)
        val vw: Float
        val vh: Float
        synchronized(pickLock) {
            if (!snapReady) return false
            System.arraycopy(snapMvp, 0, mvpCopy, 0, 16)
            vw = snapVw
            vh = snapVh
        }
        val activeMvp = prevRes?.cameraComp?.let { c ->
            val rotMvp = FloatArray(16)
            HandTwistEngine.postRotateMat4(rotMvp, mvpCopy, c.axisX, c.axisY, c.axisZ, c.angleDeg)
            rotMvp
        } ?: mvpCopy
        val invMvp = FloatArray(16)
        if (!HandTwistEngine.invertMat4(invMvp, activeMvp)) return false
        val ray = HandTwistEngine.unprojectRay(invMvp, vw, vh, x, y) ?: return false
        val (ro, rd) = ray

        val candidates: List<TwistCandidate> = when {
            renderModePyraminx -> HandTwistEngine.pickPyraminx(ro, rd, activeMvp, vw, vh)
            renderModeSkewb -> HandTwistEngine.pickSkewb(ro, rd, activeMvp, vw, vh)
            renderModeMegaminx -> HandTwistEngine.pickMegaminx(ro, rd, activeMvp, vw, vh)
            renderModeSquare1 -> {
                val meshes = square1Meshes ?: Square1MeshBuilder.buildMeshes().also { square1Meshes = it }
                HandTwistEngine.pickSquare1(ro, rd, activeMvp, vw, vh, targetSquare1State, meshes)
            }
            renderModeMirror -> HandTwistEngine.pickMirror(ro, rd, activeMvp, vw, vh, targetShapeModState)
            renderModeMastermorphix -> {
                val pieces = mastermorphixPieces ?: ShapeModMeshBuilder.buildMastermorphixPieces().also { mastermorphixPieces = it }
                HandTwistEngine.pickMastermorphix(ro, rd, activeMvp, vw, vh, targetShapeModState, pieces)
            }
            else -> HandTwistEngine.pickNxN(ro, rd, activeMvp, vw, vh, targetState.size)
        }
        if (candidates.isEmpty()) return false

        synchronized(handTwistLock) {
            htPhase = HandTwistPhase.PENDING
            htStartX = x
            htStartY = y
            htCandidates = candidates
            htLocked = null
            htLiveAngleDeg = 0f
            htAngularVelDegPerSec = 0f
            htLastMoveNs = SystemClock.elapsedRealtimeNanos()
        }
        return true
    }

    /**
     * Updates active hand-twist gesture.
     * Returns: 0 = released to camera rotation, 1 = pending threshold, 2 = actively dragging layer.
     */
    fun updateHandTwist(x: Float, y: Float, density: Float): Int {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val thresholdPx = 9f * density.coerceAtLeast(1f)
        synchronized(handTwistLock) {
            when (htPhase) {
                HandTwistPhase.IDLE, HandTwistPhase.SNAPPING -> return 0
                HandTwistPhase.PENDING -> {
                    val dx = x - htStartX
                    val dy = y - htStartY
                    if (hypot(dx, dy) < thresholdPx) return 1
                    val locked = HandTwistEngine.lockCandidate(htCandidates, dx, dy)
                    if (locked == null) {
                        htPhase = HandTwistPhase.IDLE
                        htCandidates = emptyList()
                        return 0
                    }
                    htPhase = HandTwistPhase.DRAGGING
                    htLocked = locked
                    htLiveAngleDeg = HandTwistEngine.dragAngleDeg(locked, dx, dy)
                    htAngularVelDegPerSec = 0f
                    htLastMoveNs = nowNs
                    return 2
                }
                HandTwistPhase.DRAGGING -> {
                    val locked = htLocked ?: run {
                        htPhase = HandTwistPhase.IDLE
                        return 0
                    }
                    val dx = x - htStartX
                    val dy = y - htStartY
                    val nextAngle = HandTwistEngine.dragAngleDeg(locked, dx, dy)
                    val dtSec = ((nowNs - htLastMoveNs).coerceIn(1_000_000L, 100_000_000L)) / 1_000_000_000f
                    val instVel = (nextAngle - htLiveAngleDeg) / dtSec
                    htAngularVelDegPerSec = htAngularVelDegPerSec * 0.45f + instVel * 0.55f
                    htLiveAngleDeg = nextAngle
                    htLastMoveNs = nowNs
                    return 2
                }
            }
        }
    }

    fun endHandTwist(cancelled: Boolean) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        synchronized(handTwistLock) {
            when (htPhase) {
                HandTwistPhase.PENDING -> {
                    htPhase = HandTwistPhase.IDLE
                    htCandidates = emptyList()
                    htLocked = null
                }
                HandTwistPhase.DRAGGING -> {
                    val locked = htLocked
                    if (locked == null) {
                        htPhase = HandTwistPhase.IDLE
                        return
                    }
                    val targetDeg = HandTwistEngine.resolveSnapAngle(
                        target = locked.target,
                        dragAngleDeg = htLiveAngleDeg,
                        angularVelDegPerSec = htAngularVelDegPerSec,
                        cancelled = cancelled
                    )
                    htPhase = HandTwistPhase.SNAPPING
                    htSnapStartDeg = htLiveAngleDeg
                    htSnapTargetDeg = targetDeg
                    htSnapStartNs = nowNs
                    htSnapDurationMs = (65f + abs(targetDeg - htLiveAngleDeg) * 1.15f).coerceIn(75f, 185f)
                }
                else -> Unit
            }
        }
    }

    private fun advanceHandTwistForFrame(nowNs: Long): LiveTwistRender? {
        var pendingRes: HandTwistResolution? = null
        val live: LiveTwistRender? = synchronized(handTwistLock) {
            when (htPhase) {
                HandTwistPhase.DRAGGING -> {
                    val locked = htLocked ?: return@synchronized null
                    LiveTwistRender(locked.target, htLiveAngleDeg)
                }
                HandTwistPhase.SNAPPING -> {
                    val locked = htLocked ?: run {
                        htPhase = HandTwistPhase.IDLE
                        return@synchronized null
                    }
                    val elapsedMs = (nowNs - htSnapStartNs) / 1_000_000f
                    val rawT = (elapsedMs / htSnapDurationMs.coerceAtLeast(1f)).coerceIn(0f, 1f)
                    if (rawT >= 1f) {
                        pendingRes = HandTwistEngine.resolveCommit(locked.target, htSnapTargetDeg)
                        htPhase = HandTwistPhase.IDLE
                        htCandidates = emptyList()
                        htLocked = null
                        htLiveAngleDeg = 0f
                        htAngularVelDegPerSec = 0f
                        null
                    } else {
                        val inv = 1f - rawT
                        val easeOut = 1f - inv * inv * inv
                        val curDeg = htSnapStartDeg + (htSnapTargetDeg - htSnapStartDeg) * easeOut
                        LiveTwistRender(locked.target, curDeg)
                    }
                }
                else -> null
            }
        }
        if (pendingRes != null) {
            applyCommitOnGlThread(pendingRes!!, onGlThread = true)
        }
        return live
    }

    private val bodyColor = floatArrayOf(0.085f, 0.095f, 0.125f)
    private val coreColor = floatArrayOf(0.055f, 0.067f, 0.094f)
    private val arrowColorCw = floatArrayOf(0.22f, 0.74f, 0.97f)     // Cyan #38BDF8
    private val arrowColorDouble = floatArrayOf(0.51f, 0.55f, 0.97f) // Indigo #818CF8
    private val arrowColorInner = floatArrayOf(0.96f, 0.62f, 0.04f)  // Amber #F59E0B

    fun setUnscannedFaceMask(mask: Int) {
        unscannedFaceMask = mask
    }

    private fun activeDefaultQuat(): FloatArray =
        if (topFaceYellow && !renderModePyraminx) defaultQuatYellow else defaultQuatWhite

    fun setTopFaceYellow(yellow: Boolean) {
        synchronized(cameraLock) {
            if (!topFaceInitialized) {
                topFaceYellow = yellow
                topFaceInitialized = true
                System.arraycopy(activeDefaultQuat(), 0, rotQuat, 0, 4)
            } else if (topFaceYellow != yellow) {
                topFaceYellow = yellow
                velX = 0f
                velY = 0f
                resetAngSpeed = 0f
                scanDiveActive = false
                scanDiveCallback = null
                faceTransitionActive = false
                faceTransitionFadeOutCb = null
                faceTransitionCallback = null
                scanDiveEase = 0f
                resettingCamera = true
            }
        }
    }

    fun setLightMode(enabled: Boolean) {
        targetLightMode = enabled
        if (!lightModeInitialized) {
            lightModeInitialized = true
            lightModeBlend = if (enabled) 1f else 0f
        }
    }

    fun setRenderModePyraminx(enabled: Boolean) {
        if (renderModePyraminx != enabled) {
            renderModePyraminx = enabled
            if (!enabled) {
                activePyraminxAnim = null
                synchronized(pyraQueueLock) { activePyraQueueId = -1L; pyraQueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setRenderModeSkewb(enabled: Boolean) {
        if (renderModeSkewb != enabled) {
            renderModeSkewb = enabled
            if (!enabled) {
                activeSkewbAnim = null
                synchronized(skewbQueueLock) { activeSkewbQueueId = -1L; skewbQueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setRenderModeMegaminx(enabled: Boolean) {
        if (renderModeMegaminx != enabled) {
            renderModeMegaminx = enabled
            if (!enabled) {
                activeMegaminxAnim = null
                synchronized(megaQueueLock) { activeMegaQueueId = -1L; megaQueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setRenderModeSquare1(enabled: Boolean) {
        if (renderModeSquare1 != enabled) {
            renderModeSquare1 = enabled
            if (!enabled) {
                activeSquare1Anim = null
                synchronized(sq1QueueLock) { activeSq1QueueId = -1L; sq1QueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setRenderModeMirror(enabled: Boolean) {
        if (renderModeMirror != enabled) {
            renderModeMirror = enabled
            if (!enabled && !renderModeMastermorphix) {
                activeShapeModAnim = null
                synchronized(shapeModQueueLock) { activeShapeModQueueId = -1L; shapeModQueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setRenderModeMastermorphix(enabled: Boolean) {
        if (renderModeMastermorphix != enabled) {
            renderModeMastermorphix = enabled
            if (!enabled && !renderModeMirror) {
                activeShapeModAnim = null
                synchronized(shapeModQueueLock) { activeShapeModQueueId = -1L; shapeModQueueMoves = emptyList() }
            }
            cancelHandTwist()
        }
    }

    fun setMirrorThicknessPreviewGrid(grid: List<CubeColor?>?) {
        mirrorThicknessPreviewGrid = grid
    }

    fun setSquare1PartialPreview(preview: Square1PartialPreview?) {
        square1PartialPreview = preview
    }

    fun flashShapeModSlot(slot: Int) {
        flashShapeModSlotId = slot
        flashShapeModStartNs = SystemClock.elapsedRealtimeNanos()
    }

    fun flashSquare1Slot(isTop: Boolean, slotStart: Int = -1) {
        flashSq1IsTop = isTop
        flashSq1Slot = slotStart
        flashSq1StartNs = SystemClock.elapsedRealtimeNanos()
        flashSq1Active = true
    }

    private fun computeFlashPulse(startNs: Long, nowNs: Long): Float {
        val elapsedMs = (nowNs - startNs) / 1_000_000f
        if (elapsedMs < 0f || elapsedMs > 560f) return 0f
        val p1 = if (elapsedMs <= 260f) sin((elapsedMs / 260f) * PI.toFloat()) else 0f
        val p2 = if (elapsedMs in 240f..560f) sin(((elapsedMs - 240f) / 320f) * PI.toFloat()) * 0.78f else 0f
        return maxOf(p1, p2).coerceIn(0f, 1f)
    }

    private fun blendColor(base: FloatArray, tr: Float, tg: Float, tb: Float, t: Float): FloatArray {
        val ct = t.coerceIn(0f, 1f)
        flashColorScratch[0] = base[0] + (tr - base[0]) * ct
        flashColorScratch[1] = base[1] + (tg - base[1]) * ct
        flashColorScratch[2] = base[2] + (tb - base[2]) * ct
        return flashColorScratch
    }

    fun setShapeModStaticState(state: SuperCube3x3State) {
        synchronized(shapeModQueueLock) {
            if (activeShapeModQueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetShapeModState = state
        activeShapeModAnim = null
    }

    fun submitShapeModAnimation(request: ShapeModMoveAnimationRequest?) {
        if (request == null) {
            activeShapeModAnim = null
            return
        }
        cancelHandTwist()
        synchronized(shapeModQueueLock) {
            activeShapeModQueueId = -1L
            shapeModQueueMoves = emptyList()
        }
        if (request.id == lastSubmittedShapeModAnimId) return
        lastSubmittedShapeModAnimId = request.id
        activeShapeModAnim = request
        activeShapeModAnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetShapeModState = request.baseState.applyMove(request.move)
    }

    fun submitShapeModMoveQueue(request: ShapeModMoveQueueRequest?) {
        if (request == null) {
            synchronized(shapeModQueueLock) {
                activeShapeModQueueId = -1L
                shapeModQueueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(shapeModQueueLock) {
            if (request.id == lastSubmittedShapeModQueueId) return
            lastSubmittedShapeModQueueId = request.id
            if (request.moves.isEmpty()) {
                activeShapeModQueueId = -1L
                shapeModQueueMoves = emptyList()
                targetShapeModState = request.startState
                return
            }
            activeShapeModAnim = null
            activeShapeModQueueId = request.id
            shapeModQueueState = request.startState
            shapeModQueueMoves = request.moves
            shapeModQueueDurationsMs = request.stepDurationsMs
            shapeModQueueIndex = 0
            shapeModQueueElapsedMs = 0f
            targetShapeModState = request.startState.applyMoves(request.moves)
        }
    }

    fun setSquare1StaticState(state: Square1State) {
        synchronized(sq1QueueLock) {
            if (activeSq1QueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetSquare1State = state
        activeSquare1Anim = null
    }

    fun submitSquare1Animation(request: Square1MoveAnimationRequest?) {
        if (request == null) {
            activeSquare1Anim = null
            return
        }
        cancelHandTwist()
        synchronized(sq1QueueLock) {
            activeSq1QueueId = -1L
            sq1QueueMoves = emptyList()
        }
        if (request.id == lastSubmittedSquare1AnimId) return
        lastSubmittedSquare1AnimId = request.id
        activeSquare1Anim = request
        activeSquare1AnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetSquare1State = request.baseState.applyMove(request.move)
    }

    fun submitSquare1MoveQueue(request: Square1MoveQueueRequest?) {
        if (request == null) {
            synchronized(sq1QueueLock) {
                activeSq1QueueId = -1L
                sq1QueueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(sq1QueueLock) {
            if (request.id == lastSubmittedSq1QueueId) return
            lastSubmittedSq1QueueId = request.id
            if (request.moves.isEmpty()) {
                activeSq1QueueId = -1L
                sq1QueueMoves = emptyList()
                targetSquare1State = request.startState
                return
            }
            activeSquare1Anim = null
            activeSq1QueueId = request.id
            sq1QueueState = request.startState
            sq1QueueMoves = request.moves
            sq1QueueDurationsMs = request.stepDurationsMs
            sq1QueueIndex = 0
            sq1QueueElapsedMs = 0f
            targetSquare1State = request.startState.applyMoves(request.moves)
        }
    }

    fun setMegaminxStaticState(state: MegaminxState) {
        synchronized(megaQueueLock) {
            if (activeMegaQueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetMegaminxState = state
        activeMegaminxAnim = null
    }

    fun submitMegaminxAnimation(request: MegaminxMoveAnimationRequest?) {
        if (request == null) {
            activeMegaminxAnim = null
            return
        }
        cancelHandTwist()
        synchronized(megaQueueLock) {
            activeMegaQueueId = -1L
            megaQueueMoves = emptyList()
        }
        if (request.id == lastSubmittedMegaminxAnimId) return
        lastSubmittedMegaminxAnimId = request.id
        activeMegaminxAnim = request
        activeMegaminxAnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetMegaminxState = request.baseState.applyMove(request.move)
    }

    fun submitMegaminxMoveQueue(request: MegaminxMoveQueueRequest?) {
        if (request == null) {
            synchronized(megaQueueLock) {
                activeMegaQueueId = -1L
                megaQueueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(megaQueueLock) {
            if (request.id == lastSubmittedMegaQueueId) return
            lastSubmittedMegaQueueId = request.id
            if (request.moves.isEmpty()) {
                activeMegaQueueId = -1L
                megaQueueMoves = emptyList()
                targetMegaminxState = request.startState
                return
            }
            activeMegaminxAnim = null
            activeMegaQueueId = request.id
            megaQueueState = request.startState
            megaQueueMoves = request.moves
            megaQueueDurationsMs = request.stepDurationsMs
            megaQueueIndex = 0
            megaQueueElapsedMs = 0f
            targetMegaminxState = request.startState.applyMoves(request.moves)
        }
    }

    fun setSkewbStaticState(state: SkewbState) {
        synchronized(skewbQueueLock) {
            if (activeSkewbQueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetSkewbState = state
        activeSkewbAnim = null
    }

    fun submitSkewbAnimation(request: SkewbMoveAnimationRequest?) {
        if (request == null) {
            activeSkewbAnim = null
            return
        }
        cancelHandTwist()
        synchronized(skewbQueueLock) {
            activeSkewbQueueId = -1L
            skewbQueueMoves = emptyList()
        }
        if (request.id == lastSubmittedSkewbAnimId) return
        lastSubmittedSkewbAnimId = request.id
        activeSkewbAnim = request
        activeSkewbAnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetSkewbState = request.baseState.applyMove(request.move)
    }

    fun submitSkewbMoveQueue(request: SkewbMoveQueueRequest?) {
        if (request == null) {
            synchronized(skewbQueueLock) {
                activeSkewbQueueId = -1L
                skewbQueueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(skewbQueueLock) {
            if (request.id == lastSubmittedSkewbQueueId) return
            lastSubmittedSkewbQueueId = request.id
            if (request.moves.isEmpty()) {
                activeSkewbQueueId = -1L
                skewbQueueMoves = emptyList()
                targetSkewbState = request.startState
                return
            }
            activeSkewbAnim = null
            activeSkewbQueueId = request.id
            skewbQueueState = request.startState
            skewbQueueMoves = request.moves
            skewbQueueDurationsMs = request.stepDurationsMs
            skewbQueueIndex = 0
            skewbQueueElapsedMs = 0f
            targetSkewbState = request.startState.applyMoves(request.moves)
        }
    }

    fun setPyraminxStaticState(state: PyraminxState) {
        synchronized(pyraQueueLock) {
            if (activePyraQueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetPyraminxState = state
        activePyraminxAnim = null
    }

    fun submitPyraminxAnimation(request: PyraminxMoveAnimationRequest?) {
        if (request == null) {
            activePyraminxAnim = null
            return
        }
        cancelHandTwist()
        synchronized(pyraQueueLock) {
            activePyraQueueId = -1L
            pyraQueueMoves = emptyList()
        }
        if (request.id == lastSubmittedPyraminxAnimId) return
        lastSubmittedPyraminxAnimId = request.id
        activePyraminxAnim = request
        activePyraminxAnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetPyraminxState = request.baseState.applyMove(request.move)
    }

    fun submitPyraminxMoveQueue(request: PyraminxMoveQueueRequest?) {
        if (request == null) {
            synchronized(pyraQueueLock) {
                activePyraQueueId = -1L
                pyraQueueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(pyraQueueLock) {
            if (request.id == lastSubmittedPyraQueueId) return
            lastSubmittedPyraQueueId = request.id
            if (request.moves.isEmpty()) {
                activePyraQueueId = -1L
                pyraQueueMoves = emptyList()
                targetPyraminxState = request.startState
                return
            }
            activePyraminxAnim = null
            activePyraQueueId = request.id
            pyraQueueState = request.startState
            pyraQueueMoves = request.moves
            pyraQueueDurationsMs = request.stepDurationsMs
            pyraQueueIndex = 0
            pyraQueueElapsedMs = 0f
            targetPyraminxState = request.startState.applyMoves(request.moves)
        }
    }

    fun setStaticState(state: CubeState) {
        synchronized(queueLock) {
            if (activeQueueId >= 0L) return
        }
        if (isHandTwistActive() || pendingHandTwistCommits.get() > 0) return
        targetState = state
        activeAnim = null
    }

    fun submitAnimation(request: MoveAnimationRequest?) {
        if (request == null) {
            activeAnim = null
            return
        }
        cancelHandTwist()
        synchronized(queueLock) {
            activeQueueId = -1L
            queueMoves = emptyList()
        }
        if (request.id == lastSubmittedAnimId) return
        lastSubmittedAnimId = request.id
        activeAnim = request
        activeAnimStartNs = SystemClock.elapsedRealtimeNanos()
        targetState = request.baseState.applyMove(request.move)
    }

    fun submitMoveQueue(request: MoveQueueRequest?) {
        if (request == null) {
            synchronized(queueLock) {
                activeQueueId = -1L
                queueMoves = emptyList()
            }
            return
        }
        cancelHandTwist()
        synchronized(queueLock) {
            if (request.id == lastSubmittedQueueId) return
            lastSubmittedQueueId = request.id
            if (request.moves.isEmpty()) {
                activeQueueId = -1L
                queueMoves = emptyList()
                targetState = request.startState
                return
            }
            activeAnim = null
            activeQueueId = request.id
            queueState = request.startState
            queueMoves = request.moves
            queueDurationsMs = request.stepDurationsMs
            queueIndex = 0
            queueElapsedMs = 0f
            targetState = request.startState.applyMoves(request.moves)
        }
    }

    /**
     * Rotates the cube in screen space with zero gimbal lock:
     * deltaXDeg > 0 (drag right) turns front toward +X;
     * deltaYDeg > 0 (drag down) turns front toward -Y.
     */
    fun rotateBy(deltaXDeg: Float, deltaYDeg: Float) {
        val angle = hypot(deltaXDeg, deltaYDeg)
        if (angle < 1e-4f) return
        val ax = deltaYDeg / angle
        val ay = deltaXDeg / angle
        val qDelta = quatFromAxisAngle(ax, ay, 0f, angle)
        synchronized(cameraLock) {
            if (scanDiveActive || faceTransitionActive) return
            resettingCamera = false
            val next = normalizeQuat(mulQuat(qDelta, rotQuat))
            System.arraycopy(next, 0, rotQuat, 0, 4)
        }
    }

    /** In-plane two-finger twist around screen +Z axis (positive = CCW on screen). */
    fun rollBy(deltaZDeg: Float) {
        if (abs(deltaZDeg) < 1e-4f) return
        val qDelta = quatFromAxisAngle(0f, 0f, 1f, deltaZDeg)
        synchronized(cameraLock) {
            if (scanDiveActive || faceTransitionActive) return
            resettingCamera = false
            velX = 0f
            velY = 0f
            val next = normalizeQuat(mulQuat(qDelta, rotQuat))
            System.arraycopy(next, 0, rotQuat, 0, 4)
        }
    }

    fun fling(velXDegPerSec: Float, velYDegPerSec: Float) {
        synchronized(cameraLock) {
            if (scanDiveActive || faceTransitionActive) return
            resettingCamera = false
            velX = velXDegPerSec.coerceIn(-220f, 220f)
            velY = velYDegPerSec.coerceIn(-220f, 220f)
        }
    }

    fun stopFling() {
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
        }
    }

    fun resetCamera() {
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resetAngSpeed = 0f
            scanDiveActive = false
            scanDiveCallback = null
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            scanDiveEase = 0f
            lockedToScanViewfinder = false
            resettingCamera = true
        }
    }

    fun setFraming(
        scaleMultiplier: Float,
        centerYFraction: Float,
        centerXFraction: Float = 0.50f,
        immediate: Boolean = false
    ) {
        synchronized(cameraLock) {
            targetFramingScale = scaleMultiplier.coerceIn(0.8f, 2.2f)
            targetCenterX = centerXFraction.coerceIn(0.20f, 0.80f)
            targetCenterY = centerYFraction.coerceIn(0.25f, 0.75f)
            if (immediate) {
                currentCenterX = targetCenterX
                currentCenterY = targetCenterY
                if (viewportAspect > 0.1f) {
                    camDist = if (lockedToScanViewfinder) {
                        scanDiveTargetDist()
                    } else {
                        diveTargetDist() * targetFramingScale
                    }
                    camDistInitialized = true
                }
            }
        }
    }

    /**
     * Rotates the cube to the given scan face and zooms smoothly into the viewfinder using the
     * exact same constant-acceleration angular kinematics as [startFaceTransition].
     */
    fun startScanDive(
        targetFace: CubeFace = CubeFace.U,
        centerless: Boolean = false,
        onFinished: () -> Unit
    ) {
        val targetQ = quatForScanFace(targetFace, centerless)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            scanDiveActive = true
            scanDiveStartQuat = rotQuat.copyOf()
            scanDiveTargetQuat = targetQ
            scanDiveStartDist = camDist
            scanDiveStartCenterX = currentCenterX
            scanDiveStartCenterY = currentCenterY
            scanDiveInitialDeg = geodesicAngleDeg(rotQuat, targetQ)
            scanDiveAngSpeed = 0f
            scanDiveZoomProgress = 0f
            scanDiveHandOffFired = false
            scanDiveEase = 0f
            scanDiveCallback = onFinished
        }
    }

    /** Immediately aligns the cube to the given scan face at zoomed-in viewfinder distance. */
    fun snapToScanFace(face: CubeFace, centerless: Boolean = false) {
        val targetQ = quatForScanFace(face, centerless)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            System.arraycopy(targetQ, 0, rotQuat, 0, 4)
            camDist = scanDiveTargetDist()
            currentCenterY = 0.48f
            targetCenterY = 0.48f
            targetFramingScale = 1.0f
            camDistInitialized = true
            lockedToScanViewfinder = true
            scanDiveEase = 1f
        }
    }

    /**
     * Smoothly pulls back into full 3D view, rotates via constant-acceleration linear angular
     * kinematics (0.5× base speed; duration scales naturally with geodesic angle), and zooms
     * straight back into the viewfinder. Triggers [onFadeOutStart] near arrival so alpha
     * dissolves seamlessly while still moving.
     */
    fun startFaceTransition(
        fromFace: CubeFace,
        toFace: CubeFace,
        centerless: Boolean = false,
        onFadeOutStart: (() -> Unit)? = null,
        onFinished: () -> Unit
    ) {
        val startQ = quatForScanFace(fromFace, centerless)
        val targetQ = quatForScanFace(toFace, centerless)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            val activeStart = if (faceTransitionActive) rotQuat.copyOf() else startQ
            faceTransitionStartQuat = activeStart
            faceTransitionTargetQuat = targetQ
            System.arraycopy(activeStart, 0, rotQuat, 0, 4)
            faceTransitionInitialDeg = maxOf(geodesicAngleDeg(activeStart, targetQ), 1f)
            faceTransitionAngSpeed = 0f
            faceTransitionFadeOutFired = false
            faceTransitionFadeOutCb = onFadeOutStart
            faceTransitionActive = true
            faceTransitionCallback = onFinished
            lockedToScanViewfinder = true
            scanDiveEase = 1f
            camDist = scanDiveTargetDist()
        }
    }

    fun startMegaminxScanDive(
        targetFace: MegaminxFace = MegaminxFace.U,
        onFinished: () -> Unit
    ) {
        val targetQ = quatForMegaminxScanFace(targetFace)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            scanDiveActive = true
            scanDiveStartQuat = rotQuat.copyOf()
            scanDiveTargetQuat = targetQ
            scanDiveStartDist = camDist
            scanDiveStartCenterX = currentCenterX
            scanDiveStartCenterY = currentCenterY
            scanDiveInitialDeg = geodesicAngleDeg(rotQuat, targetQ)
            scanDiveAngSpeed = 0f
            scanDiveZoomProgress = 0f
            scanDiveHandOffFired = false
            scanDiveEase = 0f
            scanDiveCallback = onFinished
        }
    }

    fun snapToMegaminxScanFace(face: MegaminxFace) {
        val targetQ = quatForMegaminxScanFace(face)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            System.arraycopy(targetQ, 0, rotQuat, 0, 4)
            camDist = megaminxDiveTargetDist()
            currentCenterY = 0.48f
            targetCenterY = 0.48f
            targetFramingScale = 1.0f
            camDistInitialized = true
            lockedToScanViewfinder = true
            scanDiveEase = 1f
        }
    }

    fun startMegaminxFaceTransition(
        fromFace: MegaminxFace,
        toFace: MegaminxFace,
        onFadeOutStart: (() -> Unit)? = null,
        onFinished: () -> Unit
    ) {
        val startQ = quatForMegaminxScanFace(fromFace)
        val targetQ = quatForMegaminxScanFace(toFace)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            val activeStart = if (faceTransitionActive) rotQuat.copyOf() else startQ
            faceTransitionStartQuat = activeStart
            faceTransitionTargetQuat = targetQ
            System.arraycopy(activeStart, 0, rotQuat, 0, 4)
            faceTransitionInitialDeg = maxOf(geodesicAngleDeg(activeStart, targetQ), 1f)
            faceTransitionAngSpeed = 0f
            faceTransitionFadeOutFired = false
            faceTransitionFadeOutCb = onFadeOutStart
            faceTransitionActive = true
            faceTransitionCallback = onFinished
            lockedToScanViewfinder = true
            scanDiveEase = 1f
            camDist = megaminxDiveTargetDist()
        }
    }

    fun startPyraminxScanDive(
        targetFace: PyraminxFace = PyraminxFace.F,
        onFinished: () -> Unit
    ) {
        val targetQ = quatForPyraminxScanFace(targetFace)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            scanDiveActive = true
            scanDiveStartQuat = rotQuat.copyOf()
            scanDiveTargetQuat = targetQ
            scanDiveStartDist = camDist
            scanDiveStartCenterX = currentCenterX
            scanDiveStartCenterY = currentCenterY
            scanDiveInitialDeg = geodesicAngleDeg(rotQuat, targetQ)
            scanDiveAngSpeed = 0f
            scanDiveZoomProgress = 0f
            scanDiveHandOffFired = false
            scanDiveEase = 0f
            scanDiveCallback = onFinished
        }
    }

    fun snapToPyraminxScanFace(face: PyraminxFace) {
        val targetQ = quatForPyraminxScanFace(face)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            faceTransitionActive = false
            faceTransitionFadeOutCb = null
            faceTransitionCallback = null
            System.arraycopy(targetQ, 0, rotQuat, 0, 4)
            camDist = pyraminxDiveTargetDist()
            currentCenterY = 0.48f
            targetCenterY = 0.48f
            targetFramingScale = 1.0f
            camDistInitialized = true
            lockedToScanViewfinder = true
            scanDiveEase = 1f
        }
    }

    fun startPyraminxFaceTransition(
        fromFace: PyraminxFace,
        toFace: PyraminxFace,
        onFadeOutStart: (() -> Unit)? = null,
        onFinished: () -> Unit
    ) {
        val startQ = quatForPyraminxScanFace(fromFace)
        val targetQ = quatForPyraminxScanFace(toFace)
        synchronized(cameraLock) {
            velX = 0f
            velY = 0f
            resettingCamera = false
            scanDiveActive = false
            scanDiveCallback = null
            val activeStart = if (faceTransitionActive) rotQuat.copyOf() else startQ
            faceTransitionStartQuat = activeStart
            faceTransitionTargetQuat = targetQ
            System.arraycopy(activeStart, 0, rotQuat, 0, 4)
            faceTransitionInitialDeg = maxOf(geodesicAngleDeg(activeStart, targetQ), 1f)
            faceTransitionAngSpeed = 0f
            faceTransitionFadeOutFired = false
            faceTransitionFadeOutCb = onFadeOutStart
            faceTransitionActive = true
            faceTransitionCallback = onFinished
            lockedToScanViewfinder = true
            scanDiveEase = 1f
            camDist = pyraminxDiveTargetDist()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Match initial clear color to active light/dark mode so frame 1 never flashes dark
        val b = lightModeBlend
        GLES20.glClearColor(
            0.0353f + (0.9451f - 0.0353f) * b,
            0.0510f + (0.9608f - 0.0510f) * b,
            0.0863f + (0.9804f - 0.0863f) * b,
            1.0f
        )
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        program = CubeShader.compileProgram(CubeShader.VERTEX_SHADER, CubeShader.FRAGMENT_SHADER)
        aPosition = GLES20.glGetAttribLocation(program, "aPosition")
        aNormal = GLES20.glGetAttribLocation(program, "aNormal")
        uMVPMatrix = GLES20.glGetUniformLocation(program, "uMVPMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(program, "uModelMatrix")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
        uCameraPos = GLES20.glGetUniformLocation(program, "uCameraPos")
        uAlpha = GLES20.glGetUniformLocation(program, "uAlpha")
        uShininess = GLES20.glGetUniformLocation(program, "uShininess")
        uSpecularStrength = GLES20.glGetUniformLocation(program, "uSpecularStrength")
        uUnlit = GLES20.glGetUniformLocation(program, "uUnlit")

        bgProgram = CubeShader.compileProgram(CubeShader.BG_VERTEX_SHADER, CubeShader.BG_FRAGMENT_SHADER)
        bgAPos = GLES20.glGetAttribLocation(bgProgram, "aPos")
        bgUAspect = GLES20.glGetUniformLocation(bgProgram, "uAspect")
        bgULightMode = GLES20.glGetUniformLocation(bgProgram, "uLightMode")
        bgUCenter = GLES20.glGetUniformLocation(bgProgram, "uBgCenter")

        val quadVerts = floatArrayOf(
            -1f, -1f,
             1f, -1f,
            -1f,  1f,
             1f,  1f
        )
        bgQuadBuffer = ByteBuffer.allocateDirect(quadVerts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply { put(quadVerts); position(0) }

        cubieMesh = CubeMeshBuilder.buildChamferedCubie()
        coreMesh = CubeMeshBuilder.buildSolidCore(1.41f)
        stickerMesh = CubeMeshBuilder.buildStickerPlate()
        arrowMesh = CubeMeshBuilder.buildCurvedArrow()
        sliceBeltArrowMesh = CubeMeshBuilder.buildSliceBeltArrow()
        pyraminxPieces = null
        skewbPieces = null
        megaminxPieces = null
        megaminxCoreMesh = null
        square1Meshes = null
        mirrorPieces = null
        mastermorphixPieces = null
        mirrorGridPieces = null
        lastBuiltMirrorGrid = null
        shapeModCoreMesh = null
        mastermorphixCoreMesh = null
        startTimeNs = SystemClock.elapsedRealtimeNanos()
        lastFrameNs = startTimeNs
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        viewportAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        synchronized(pickLock) {
            snapVw = width.toFloat()
            snapVh = height.toFloat()
        }
        Matrix.perspectiveM(projMatrix, 0, 36f, viewportAspect, 1f, 60f)
        synchronized(cameraLock) {
            if (lockedToScanViewfinder && !faceTransitionActive && !scanDiveActive) {
                camDist = scanDiveTargetDist()
                camDistInitialized = true
            } else if (!camDistInitialized) {
                camDist = diveTargetDist() * targetFramingScale
                currentCenterX = targetCenterX
                currentCenterY = targetCenterY
                camDistInitialized = true
            }
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = SystemClock.elapsedRealtimeNanos()
        val dt = ((nowNs - lastFrameNs).coerceIn(1_000_000L, 50_000_000L)) / 1_000_000_000f
        lastFrameNs = nowNs

        updateCameraPhysics(dt, nowNs)
        val currentQuat = frameQuat
        val activeCamDist = frameCamDist
        val activeCenterX = frameCenterX
        val activeCenterY = frameCenterY
        val diveEase = frameDiveEase

        val targetBlend = if (targetLightMode) 1f else 0f
        lightModeBlend = moveToward(lightModeBlend, targetBlend, dt * 4.0f)
        val clearR = 0.0353f + (0.9451f - 0.0353f) * lightModeBlend
        val clearG = 0.0510f + (0.9608f - 0.0510f) * lightModeBlend
        val clearB = 0.0863f + (0.9804f - 0.0863f) * lightModeBlend
        GLES20.glClearColor(clearR, clearG, clearB, 1.0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Draw opaque radial gradient backdrop centered behind the 3D cube
        drawOpaqueBackground(activeCenterX, 1f - activeCenterY)

        GLES20.glUseProgram(program)
        boundMesh = null
        lastAlpha = -1f
        lastShininess = -1f
        lastSpecStrength = -1f
        lastUnlit = -1

        // Subtle idle floating motion for alive feel; smoothly locks dead-center during scan dive
        val floatSec = (nowNs - startTimeNs) / 1_000_000_000f
        val floatY = sin(floatSec * 1.4f) * 0.045f * (1f - diveEase)
        lastFloatY = floatY
        val offsetX = (activeCenterX - 0.50f) * 2f * (activeCamDist - 1.5f) * TAN_HALF_FOV_Y * viewportAspect
        val offsetY = (0.50f - activeCenterY) * 2f * (activeCamDist - 1.5f) * TAN_HALF_FOV_Y
        val camX = -offsetX
        val camY = -offsetY

        Matrix.setLookAtM(viewMatrix, 0, camX, camY, activeCamDist, camX, camY + floatY * 0.25f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        GLES20.glUniform3f(uCameraPos, camX, camY, activeCamDist)

        // Compose world transform for the entire puzzle from quaternion
        quatToMatrix(currentQuat, cubeWorldRotMatrix)
        Matrix.setIdentityM(cubeTransform, 0)
        Matrix.translateM(cubeTransform, 0, 0f, floatY, 0f)
        Matrix.multiplyMM(tempMatrix, 0, cubeTransform, 0, cubeWorldRotMatrix, 0)
        System.arraycopy(tempMatrix, 0, cubeTransform, 0, 16)

        synchronized(pickLock) {
            Matrix.multiplyMM(snapMvp, 0, vpMatrix, 0, cubeTransform, 0)
            if (snapVw > 1f && snapVh > 1f) snapReady = true
        }

        GLES20.glEnableVertexAttribArray(aPosition)
        GLES20.glEnableVertexAttribArray(aNormal)
        try {
            if (renderModePyraminx) {
                drawPyraminxFrame(dt, nowNs)
                return
            }
            if (renderModeSkewb) {
                drawSkewbFrame(dt, nowNs)
                return
            }
            if (renderModeMegaminx) {
                drawMegaminxFrame(dt, nowNs)
                return
            }
            if (renderModeSquare1) {
                drawSquare1Frame(dt, nowNs)
                return
            }
            if (renderModeMirror) {
                drawShapeModFrame(dt, nowNs, isMirror = true)
                return
            }
            if (renderModeMastermorphix) {
                drawShapeModFrame(dt, nowNs, isMirror = false)
                return
            }
            drawNxNFrame(dt, nowNs)
        } finally {
            GLES20.glDisableVertexAttribArray(aPosition)
            GLES20.glDisableVertexAttribArray(aNormal)
        }
    }

    private fun drawNxNFrame(dt: Float, nowNs: Long) {

        // Advance active GL-thread move queue OR single-move animation
        var renderState: CubeState = targetState
        var animMove: CubeMove? = null
        var animShowArrow = true
        var animAngleDeg = 0f
        var animProgress = 0f
        var liveMiddleAxis = -1
        var finishedQueueId: Long = -1L
        var queueRan = false

        synchronized(queueLock) {
            if (activeQueueId >= 0L && queueIndex < queueMoves.size) {
                queueRan = true
                queueElapsedMs += dt * 1000f
                while (queueIndex < queueMoves.size) {
                    val dur = (queueDurationsMs.getOrNull(queueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (queueElapsedMs >= dur) {
                        queueElapsedMs -= dur
                        queueState = queueState.applyMove(queueMoves[queueIndex])
                        queueIndex++
                    } else {
                        val rawT = (queueElapsedMs / dur).coerceIn(0f, 1f)
                        // Blended linear/sine curve avoids harsh cubic mid-turn angle spikes
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = queueState
                        animMove = queueMoves[queueIndex]
                        animShowArrow = false
                        animAngleDeg = fullRotationAngle(queueMoves[queueIndex]) * animProgress
                        break
                    }
                }
                if (queueIndex >= queueMoves.size) {
                    finishedQueueId = activeQueueId
                    activeQueueId = -1L
                    queueMoves = emptyList()
                    renderState = queueState
                    targetState = queueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        if (!queueRan) {
            val anim = activeAnim
            if (anim != null) {
                val elapsedMs = (nowNs - activeAnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activeAnim = null
                    renderState = targetState
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                    animAngleDeg = fullRotationAngle(anim.move) * animProgress
                }
            } else {
                val live = advanceHandTwistForFrame(nowNs)
                renderState = targetState
                if (live != null) {
                    when (val target = live.target) {
                        is TwistTarget.NxNLayer -> {
                            animMove = CubeMove.of(target.face, target.layer, 1)
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        is TwistTarget.NxNMiddleSlice -> {
                            liveMiddleAxis = target.axisIdx
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        else -> Unit
                    }
                }
            }
        }

        val n = renderState.size
        val maxIdx = n - 1
        val cellPitch = 3.0f / n
        val halfExtent = maxIdx * 0.5f

        // Draw sealed dark core inside cube (shrunk slightly while a layer turns so corners never poke out)
        if (animMove == null && liveMiddleAxis < 0) {
            drawMesh(
                mesh = coreMesh,
                model = cubeTransform,
                color = coreColor,
                alpha = 1f,
                shininess = 18f,
                specStrength = 0.08f,
                unlit = false
            )
        } else {
            val coreScale = when {
                liveMiddleAxis >= 0 && n >= 7 -> 0.42f
                liveMiddleAxis >= 0 && n >= 5 -> 0.52f
                liveMiddleAxis >= 0 -> 0.62f
                n == 2 -> 0.52f
                n >= 6 && animMove?.layer != MoveLayer.OUTER -> 0.42f
                n >= 4 && animMove?.layer != MoveLayer.OUTER -> 0.52f
                else -> 0.68f
            }
            Matrix.setIdentityM(tempMatrix, 0)
            Matrix.scaleM(tempMatrix, 0, coreScale, coreScale, coreScale)
            Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
            drawMesh(
                mesh = coreMesh,
                model = modelMatrix,
                color = coreColor,
                alpha = 1f,
                shininess = 18f,
                specStrength = 0.08f,
                unlit = false
            )
        }

        if (animMove != null) {
            Matrix.setIdentityM(layerRotMatrix, 0)
            val (ax, ay, az) = rotationAxis(animMove.face)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        } else if (liveMiddleAxis >= 0) {
            Matrix.setIdentityM(layerRotMatrix, 0)
            val (ax, ay, az) = HandTwistEngine.axisVectorForIdx(liveMiddleAxis)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        }

        // Two-pass batched draw for outer shell cubies:
        // Pass 1 binds cubieMesh once for all bodies; Pass 2 binds stickerMesh once for all stickers.
        val stickerOffset = 0.496f
        val uMask = unscannedFaceMask
        val midIdx = n / 2
        for (ix in 0 until n) {
            for (iy in 0 until n) {
                for (iz in 0 until n) {
                    if (ix in 1 until maxIdx && iy in 1 until maxIdx && iz in 1 until maxIdx) continue

                    val inActiveLayer = (animMove != null && isInLayer(ix, iy, iz, n, animMove)) ||
                        (liveMiddleAxis >= 0 && when (liveMiddleAxis) {
                            0 -> ix == midIdx
                            1 -> iy == midIdx
                            else -> iz == midIdx
                        })
                    Matrix.setIdentityM(cubieLocalMatrix, 0)
                    Matrix.translateM(
                        cubieLocalMatrix,
                        0,
                        (ix - halfExtent) * cellPitch,
                        (iy - halfExtent) * cellPitch,
                        (iz - halfExtent) * cellPitch
                    )
                    Matrix.scaleM(cubieLocalMatrix, 0, cellPitch, cellPitch, cellPitch)

                    if (inActiveLayer) {
                        Matrix.multiplyMM(tempMatrix, 0, layerRotMatrix, 0, cubieLocalMatrix, 0)
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                    } else {
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, cubieLocalMatrix, 0)
                    }

                    drawMesh(
                        mesh = cubieMesh,
                        model = modelMatrix,
                        color = bodyColor,
                        alpha = 1f,
                        shininess = 42f,
                        specStrength = 0.28f,
                        unlit = false
                    )
                }
            }
        }

        for (ix in 0 until n) {
            for (iy in 0 until n) {
                for (iz in 0 until n) {
                    if (ix in 1 until maxIdx && iy in 1 until maxIdx && iz in 1 until maxIdx) continue

                    val inActiveLayer = (animMove != null && isInLayer(ix, iy, iz, n, animMove)) ||
                        (liveMiddleAxis >= 0 && when (liveMiddleAxis) {
                            0 -> ix == midIdx
                            1 -> iy == midIdx
                            else -> iz == midIdx
                        })
                    Matrix.setIdentityM(cubieLocalMatrix, 0)
                    Matrix.translateM(
                        cubieLocalMatrix,
                        0,
                        (ix - halfExtent) * cellPitch,
                        (iy - halfExtent) * cellPitch,
                        (iz - halfExtent) * cellPitch
                    )
                    Matrix.scaleM(cubieLocalMatrix, 0, cellPitch, cellPitch, cellPitch)

                    if (inActiveLayer) {
                        Matrix.multiplyMM(tempMatrix, 0, layerRotMatrix, 0, cubieLocalMatrix, 0)
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                    } else {
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, cubieLocalMatrix, 0)
                    }

                    if (iy == maxIdx) {
                        val idx = CubeFace.U.offset(n) + iz * n + ix
                        val rgb = if ((uMask and (1 shl CubeFace.U.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, 0f, stickerOffset, 0f, -90f, 1f, 0f, 0f, rgb)
                    }
                    if (iy == 0) {
                        val idx = CubeFace.D.offset(n) + (maxIdx - iz) * n + ix
                        val rgb = if ((uMask and (1 shl CubeFace.D.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, 0f, -stickerOffset, 0f, 90f, 1f, 0f, 0f, rgb)
                    }
                    if (iz == maxIdx) {
                        val idx = CubeFace.F.offset(n) + (maxIdx - iy) * n + ix
                        val rgb = if ((uMask and (1 shl CubeFace.F.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, 0f, 0f, stickerOffset, 0f, 0f, 1f, 0f, rgb)
                    }
                    if (iz == 0) {
                        val idx = CubeFace.B.offset(n) + (maxIdx - iy) * n + (maxIdx - ix)
                        val rgb = if ((uMask and (1 shl CubeFace.B.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, 0f, 0f, -stickerOffset, 180f, 0f, 1f, 0f, rgb)
                    }
                    if (ix == maxIdx) {
                        val idx = CubeFace.R.offset(n) + (maxIdx - iy) * n + (maxIdx - iz)
                        val rgb = if ((uMask and (1 shl CubeFace.R.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, stickerOffset, 0f, 0f, 90f, 0f, 1f, 0f, rgb)
                    }
                    if (ix == 0) {
                        val idx = CubeFace.L.offset(n) + (maxIdx - iy) * n + iz
                        val rgb = if ((uMask and (1 shl CubeFace.L.ordinal)) != 0) unscannedColor else renderState.get(idx).glRgb
                        drawSticker(modelMatrix, -stickerOffset, 0f, 0f, -90f, 0f, 1f, 0f, rgb)
                    }
                }
            }
        }

        if (animMove != null && animShowArrow) {
            drawTurnArrow(animMove, animProgress, n)
        }
    }

    private fun drawShapeModFrame(dt: Float, nowNs: Long, isMirror: Boolean) {
        var renderState: SuperCube3x3State = targetShapeModState
        var animMove: CubeMove? = null
        var animShowArrow = true
        var animAngleDeg = 0f
        var animProgress = 0f
        var liveMiddleAxis = -1
        var finishedQueueId = -1L
        var queueRan = false

        synchronized(shapeModQueueLock) {
            if (activeShapeModQueueId >= 0L && shapeModQueueIndex < shapeModQueueMoves.size) {
                queueRan = true
                shapeModQueueElapsedMs += dt * 1000f
                while (shapeModQueueIndex < shapeModQueueMoves.size) {
                    val dur = (shapeModQueueDurationsMs.getOrNull(shapeModQueueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (shapeModQueueElapsedMs >= dur) {
                        shapeModQueueElapsedMs -= dur
                        shapeModQueueState = shapeModQueueState.applyMove(shapeModQueueMoves[shapeModQueueIndex])
                        shapeModQueueIndex++
                    } else {
                        val rawT = (shapeModQueueElapsedMs / dur).coerceIn(0f, 1f)
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = shapeModQueueState
                        animMove = shapeModQueueMoves[shapeModQueueIndex]
                        animShowArrow = false
                        animAngleDeg = fullRotationAngle(shapeModQueueMoves[shapeModQueueIndex]) * animProgress
                        break
                    }
                }
                if (shapeModQueueIndex >= shapeModQueueMoves.size) {
                    finishedQueueId = activeShapeModQueueId
                    activeShapeModQueueId = -1L
                    shapeModQueueMoves = emptyList()
                    renderState = shapeModQueueState
                    targetShapeModState = shapeModQueueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        if (!queueRan) {
            val anim = activeShapeModAnim
            if (anim != null) {
                val elapsedMs = (nowNs - activeShapeModAnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activeShapeModAnim = null
                    renderState = targetShapeModState
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                    animAngleDeg = fullRotationAngle(anim.move) * animProgress
                }
            } else {
                val live = advanceHandTwistForFrame(nowNs)
                renderState = targetShapeModState
                if (live != null) {
                    when (val target = live.target) {
                        is TwistTarget.ShapeModLayer -> {
                            animMove = CubeMove.of(target.face, MoveLayer.OUTER, 1)
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        is TwistTarget.ShapeModMiddleSlice -> {
                            liveMiddleAxis = target.axisIdx
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        else -> Unit
                    }
                }
            }
        }

        val activeCore = if (isMirror) {
            shapeModCoreMesh ?: ShapeModMeshBuilder.buildCoreMesh().also { shapeModCoreMesh = it }
        } else {
            mastermorphixCoreMesh ?: ShapeModMeshBuilder.buildMastermorphixCoreMesh().also { mastermorphixCoreMesh = it }
        }
        drawMesh(activeCore, cubeTransform, coreColor, 1f, 18f, 0.08f, false)

        val previewGrid = if (isMirror && animMove == null && liveMiddleAxis < 0) mirrorThicknessPreviewGrid else null
        if (previewGrid != null) {
            if (previewGrid != lastBuiltMirrorGrid || mirrorGridPieces == null) {
                mirrorGridPieces = ShapeModMeshBuilder.buildMirrorPiecesFromGrid(previewGrid)
                lastBuiltMirrorGrid = previewGrid
            }
            val gridPieces = mirrorGridPieces ?: return
            for (ix in 0..2) {
                for (iy in 0..2) {
                    for (iz in 0..2) {
                        if (ix == 1 && iy == 1 && iz == 1) continue
                        val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                        val piece = gridPieces[slot] ?: continue
                        drawMesh(piece.bodyMesh, cubeTransform, bodyColor, 1f, 42f, 0.28f, false)
                        for ((rgb, sm) in piece.stickers) {
                            drawMesh(sm, cubeTransform, rgb, 1f, 128f, 0.85f, false)
                        }
                    }
                }
            }
            return
        }

        if (animMove != null) {
            Matrix.setIdentityM(layerRotMatrix, 0)
            val (ax, ay, az) = rotationAxis(animMove!!.face)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        } else if (liveMiddleAxis >= 0) {
            Matrix.setIdentityM(layerRotMatrix, 0)
            val (ax, ay, az) = HandTwistEngine.axisVectorForIdx(liveMiddleAxis)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        }

        val pieces = if (isMirror) {
            mirrorPieces ?: ShapeModMeshBuilder.buildMirrorPieces().also { mirrorPieces = it }
        } else {
            mastermorphixPieces ?: ShapeModMeshBuilder.buildMastermorphixPieces().also { mastermorphixPieces = it }
        }
        val stickerShine = if (isMirror) 128f else 92f
        val stickerSpec = if (isMirror) 0.85f else 0.50f
        val activeFlashSlot = flashShapeModSlotId
        val flashPulse = if (activeFlashSlot >= 0) computeFlashPulse(flashShapeModStartNs, nowNs) else 0f
        if (activeFlashSlot >= 0 && flashPulse <= 0f && (nowNs - flashShapeModStartNs) > 600_000_000L) {
            flashShapeModSlotId = -1
        }

        for (ix in 0..2) {
            for (iy in 0..2) {
                for (iz in 0..2) {
                    if (ix == 1 && iy == 1 && iz == 1) continue
                    val slot = SuperCube3x3State.slotOf(ix, iy, iz)
                    val pid = renderState.pieceId[slot]
                    val piece = pieces[pid] ?: continue
                    val rotM = SuperCube3x3State.ROT_GL[renderState.rotIdx[slot]]
                    val rotates = (animMove != null && isInLayer(ix, iy, iz, 3, animMove!!)) ||
                        (liveMiddleAxis >= 0 && when (liveMiddleAxis) {
                            0 -> ix == 1
                            1 -> iy == 1
                            else -> iz == 1
                        })
                    if (rotates) {
                        Matrix.multiplyMM(tempMatrix, 0, layerRotMatrix, 0, rotM, 0)
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                    } else {
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, rotM, 0)
                    }
                    val isFlashing = slot == activeFlashSlot && flashPulse > 0.01f
                    if (isFlashing) {
                        val pop = 1f + 0.045f * flashPulse
                        Matrix.scaleM(modelMatrix, 0, pop, pop, pop)
                        val bodyRgb = blendColor(bodyColor, 0.22f, 0.74f, 0.97f, flashPulse * 0.85f)
                        drawMesh(piece.bodyMesh, modelMatrix, bodyRgb, 1f, 42f, 0.28f, flashPulse > 0.55f)
                        for ((rgb, sm) in piece.stickers) {
                            val sRgb = blendColor(rgb, 0.62f, 0.92f, 1.0f, flashPulse * 0.75f)
                            drawMesh(sm, modelMatrix, sRgb, 1f, stickerShine, stickerSpec, flashPulse > 0.45f)
                        }
                    } else {
                        drawMesh(piece.bodyMesh, modelMatrix, bodyColor, 1f, 42f, 0.28f, false)
                        for ((rgb, sm) in piece.stickers) {
                            drawMesh(sm, modelMatrix, rgb, 1f, stickerShine, stickerSpec, false)
                        }
                    }
                }
            }
        }

        if (animMove != null && animShowArrow) {
            drawTurnArrow(
                move = animMove!!,
                progress = animProgress,
                cubeSize = 3,
                arrowDistScale = if (isMirror) 1.08f else 1.28f,
                beltScale = if (isMirror) 1.05f else 1.18f
            )
        }
    }

    private fun drawSquare1Frame(dt: Float, nowNs: Long) {
        var renderState: Square1State = targetSquare1State
        var animMove: Square1Move? = null
        var animShowArrow = true
        var animProgress = 0f
        var finishedQueueId = -1L
        var queueRan = false

        synchronized(sq1QueueLock) {
            if (activeSq1QueueId >= 0L && sq1QueueIndex < sq1QueueMoves.size) {
                queueRan = true
                sq1QueueElapsedMs += dt * 1000f
                while (sq1QueueIndex < sq1QueueMoves.size) {
                    val dur = (sq1QueueDurationsMs.getOrNull(sq1QueueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (sq1QueueElapsedMs >= dur) {
                        sq1QueueElapsedMs -= dur
                        sq1QueueState = sq1QueueState.applyMove(sq1QueueMoves[sq1QueueIndex])
                        sq1QueueIndex++
                    } else {
                        val rawT = (sq1QueueElapsedMs / dur).coerceIn(0f, 1f)
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = sq1QueueState
                        animMove = sq1QueueMoves[sq1QueueIndex]
                        animShowArrow = false
                        break
                    }
                }
                if (sq1QueueIndex >= sq1QueueMoves.size) {
                    finishedQueueId = activeSq1QueueId
                    activeSq1QueueId = -1L
                    sq1QueueMoves = emptyList()
                    renderState = sq1QueueState
                    targetSquare1State = sq1QueueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        var liveTwistSq1: LiveTwistRender? = null
        if (!queueRan) {
            val anim = activeSquare1Anim
            if (anim != null) {
                val elapsedMs = (nowNs - activeSquare1AnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activeSquare1Anim = null
                    renderState = targetSquare1State
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                }
            } else {
                liveTwistSq1 = advanceHandTwistForFrame(nowNs)
                renderState = targetSquare1State
            }
        }

        val meshes = square1Meshes ?: Square1MeshBuilder.buildMeshes().also { square1Meshes = it }
        val sliceAxis = Square1MeshBuilder.SLICE_AXIS
        val liveSq1Target = liveTwistSq1?.target
        val isSlicing = animMove === Square1Move.Slice || liveSq1Target is TwistTarget.Square1Slice
        val turnMove = animMove as? Square1Move.Turn

        val uTwistDeg = when {
            turnMove != null -> -turnMove.u * 30f * animProgress
            liveSq1Target is TwistTarget.Square1Turn && liveSq1Target.isTop -> liveTwistSq1!!.angleDeg
            else -> 0f
        }
        val dTwistDeg = when {
            turnMove != null -> turnMove.d * 30f * animProgress
            liveSq1Target is TwistTarget.Square1Turn && !liveSq1Target.isTop -> liveTwistSq1!!.angleDeg
            else -> 0f
        }
        val sliceAngleDeg = when {
            animMove === Square1Move.Slice -> 180f * animProgress
            liveSq1Target is TwistTarget.Square1Slice -> liveTwistSq1!!.angleDeg
            else -> 0f
        }

        Matrix.setIdentityM(sq1SliceRot, 0)
        if (isSlicing) {
            Matrix.rotateM(sq1SliceRot, 0, sliceAngleDeg, sliceAxis[0], sliceAxis[1], sliceAxis[2])
        }

        val sq1FlashActiveNow = flashSq1Active
        val sq1FlashPulse = if (sq1FlashActiveNow) computeFlashPulse(flashSq1StartNs, nowNs) else 0f
        if (sq1FlashActiveNow && sq1FlashPulse <= 0f && (nowNs - flashSq1StartNs) > 600_000_000L) {
            flashSq1Active = false
        }

        fun drawSq1Piece(pid: Int, startSlot: Int, isTop: Boolean) {
            val info = Square1State.PIECES[pid]
            val centerAngDeg = Square1MeshBuilder.slotStartAngleDeg(startSlot) + if (info.isCorner) 30f else 15f
            Matrix.setIdentityM(sq1PieceLocal, 0)
            Matrix.rotateM(sq1PieceLocal, 0, centerAngDeg, 0f, 1f, 0f)
            if (!isTop) {
                // Physical 180° flip around piece radial axis puts cap on -Y and swaps left/right outer stickers
                Matrix.rotateM(sq1PieceLocal, 0, 180f, 0f, 0f, 1f)
            }

            val movesWithSlice = isSlicing && startSlot in 0..5
            when {
                movesWithSlice -> {
                    Matrix.multiplyMM(tempMatrix, 0, sq1SliceRot, 0, sq1PieceLocal, 0)
                    Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                }
                isTop && uTwistDeg != 0f -> {
                    Matrix.setIdentityM(sq1LayerRot, 0)
                    Matrix.rotateM(sq1LayerRot, 0, uTwistDeg, 0f, 1f, 0f)
                    Matrix.multiplyMM(tempMatrix, 0, sq1LayerRot, 0, sq1PieceLocal, 0)
                    Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                }
                !isTop && dTwistDeg != 0f -> {
                    Matrix.setIdentityM(sq1LayerRot, 0)
                    Matrix.rotateM(sq1LayerRot, 0, dTwistDeg, 0f, 1f, 0f)
                    Matrix.multiplyMM(tempMatrix, 0, sq1LayerRot, 0, sq1PieceLocal, 0)
                    Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                }
                else -> {
                    Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, sq1PieceLocal, 0)
                }
            }

            val isFlashing = sq1FlashPulse > 0.01f && flashSq1IsTop == isTop &&
                (flashSq1Slot < 0 || flashSq1Slot == startSlot)
            if (isFlashing) {
                val pop = 1f + 0.04f * sq1FlashPulse
                Matrix.scaleM(modelMatrix, 0, pop, pop, pop)
            }
            val bRgb = if (isFlashing) blendColor(bodyColor, 0.22f, 0.74f, 0.97f, sq1FlashPulse * 0.85f) else bodyColor
            val unlitFlash = isFlashing && sq1FlashPulse > 0.45f

            if (info.isCorner) {
                val cm = meshes.corner
                drawMesh(cm.body, modelMatrix, bRgb, 1f, 42f, 0.28f, isFlashing && sq1FlashPulse > 0.55f)
                val capC = if (isFlashing) blendColor(info.capColor.glRgb, 0.62f, 0.92f, 1.0f, sq1FlashPulse * 0.75f) else info.capColor.glRgb
                drawMesh(cm.capSticker, modelMatrix, capC, 1f, 90f, 0.50f, unlitFlash)
                val leftC = if (isFlashing) blendColor(info.meshLeftColor.glRgb, 0.62f, 0.92f, 1.0f, sq1FlashPulse * 0.75f) else info.meshLeftColor.glRgb
                drawMesh(cm.leftOuterSticker, modelMatrix, leftC, 1f, 90f, 0.50f, unlitFlash)
                val baseRight = (info.meshRightColor ?: info.meshLeftColor).glRgb
                val rightC = if (isFlashing) blendColor(baseRight, 0.62f, 0.92f, 1.0f, sq1FlashPulse * 0.75f) else baseRight
                drawMesh(cm.rightOuterSticker, modelMatrix, rightC, 1f, 90f, 0.50f, unlitFlash)
            } else {
                val em = meshes.edge
                drawMesh(em.body, modelMatrix, bRgb, 1f, 42f, 0.28f, isFlashing && sq1FlashPulse > 0.55f)
                val capC = if (isFlashing) blendColor(info.capColor.glRgb, 0.62f, 0.92f, 1.0f, sq1FlashPulse * 0.75f) else info.capColor.glRgb
                drawMesh(em.capSticker, modelMatrix, capC, 1f, 90f, 0.50f, unlitFlash)
                val outC = if (isFlashing) blendColor(info.meshLeftColor.glRgb, 0.62f, 0.92f, 1.0f, sq1FlashPulse * 0.75f) else info.meshLeftColor.glRgb
                drawMesh(em.outerSticker, modelMatrix, outC, 1f, 90f, 0.50f, unlitFlash)
            }
        }

        val partial = if (animMove == null && liveTwistSq1 == null) square1PartialPreview else null
        val topPairs = partial?.topPairs ?: renderState.layerPieces(isTop = true)
        val botPairs = partial?.bottomPairs ?: renderState.layerPieces(isTop = false)
        val eqFlipped = partial?.equatorFlipped ?: renderState.equatorFlipped

        // Draw U and D layer pieces
        for ((pid, slot) in topPairs) {
            drawSq1Piece(pid, slot, isTop = true)
        }
        for ((pid, slot) in botPairs) {
            drawSq1Piece(pid, slot, isTop = false)
        }

        // Draw pulsing translucent cyan ghost wedge at next unfilled slot during partial piece assembly
        if (partial != null && partial.nextSlotIndex in 0..11) {
            val ghostAngDeg = Square1MeshBuilder.slotStartAngleDeg(partial.nextSlotIndex) + 15f
            Matrix.setIdentityM(sq1PieceLocal, 0)
            Matrix.rotateM(sq1PieceLocal, 0, ghostAngDeg, 0f, 1f, 0f)
            if (!partial.nextSlotIsTop) {
                Matrix.rotateM(sq1PieceLocal, 0, 180f, 0f, 0f, 1f)
            }
            Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, sq1PieceLocal, 0)
            val pulseSec = (nowNs - startTimeNs) / 1_000_000_000f
            val ghostAlpha = 0.32f + 0.22f * sin(pulseSec * 4.5f)
            GLES20.glDepthMask(false)
            drawMesh(meshes.edge.body, modelMatrix, ghostCyanColor, ghostAlpha, 1f, 0f, true)
            GLES20.glDepthMask(true)
        }

        // Draw Equator left (fixed) & right (flips 180° around slice axis)
        drawMesh(meshes.equatorLeft.body, cubeTransform, bodyColor, 1f, 42f, 0.28f, false)
        for ((col, sm) in meshes.equatorLeft.stickers) {
            drawMesh(sm, cubeTransform, col.glRgb, 1f, 90f, 0.50f, false)
        }

        val eqRightAngle = (if (eqFlipped) 180f else 0f) + sliceAngleDeg
        Matrix.setIdentityM(sq1LayerRot, 0)
        if (eqRightAngle != 0f) {
            Matrix.rotateM(sq1LayerRot, 0, eqRightAngle, sliceAxis[0], sliceAxis[1], sliceAxis[2])
        }
        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, sq1LayerRot, 0)
        drawMesh(meshes.equatorRight.body, modelMatrix, bodyColor, 1f, 42f, 0.28f, false)
        for ((col, sm) in meshes.equatorRight.stickers) {
            drawMesh(sm, modelMatrix, col.glRgb, 1f, 90f, 0.50f, false)
        }

        if (animMove != null && animShowArrow) {
            drawSquare1TurnArrow(animMove!!, animProgress)
        }
    }

    private fun drawSquare1TurnArrow(move: Square1Move, progress: Float) {
        val alpha = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f) * 0.92f

        fun drawAxisArrow(nx: Float, ny: Float, nz: Float, dist: Float, scale: Float, cw: Boolean, color: FloatArray) {
            buildAxisArrowBasis(nx, ny, nz, cubeWorldRotMatrix, arrowBaseRot)
            val spin = if (cw) -progress * 40f else progress * 40f
            Matrix.translateM(arrowBaseRot, 0, 0f, 0f, dist)
            Matrix.rotateM(arrowBaseRot, 0, spin, 0f, 0f, 1f)
            Matrix.scaleM(arrowBaseRot, 0, if (cw) scale else -scale, scale, 1f)
            Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, arrowBaseRot, 0)
            GLES20.glDisable(GLES20.GL_CULL_FACE)
            drawMesh(arrowMesh, modelMatrix, color, alpha, 1f, 0f, true)
            GLES20.glEnable(GLES20.GL_CULL_FACE)
        }

        when (move) {
            Square1Move.Slice -> {
                val sa = Square1MeshBuilder.SLICE_AXIS
                drawAxisArrow(sa[0], sa[1], sa[2], 1.72f, 1.05f, true, arrowColorInner)
            }
            is Square1Move.Turn -> {
                if (move.u != 0) drawAxisArrow(0f, 1f, 0f, 1.78f, 0.92f, move.u > 0, arrowColorCw)
                if (move.d != 0) drawAxisArrow(0f, -1f, 0f, 1.78f, 0.92f, move.d > 0, arrowColorDouble)
            }
        }
    }

    private fun drawMegaminxFrame(dt: Float, nowNs: Long) {
        var renderState: MegaminxState = targetMegaminxState
        var animMove: MegaminxMove? = null
        var animShowArrow = true
        var animAngleDeg = 0f
        var animProgress = 0f
        var finishedQueueId = -1L
        var queueRan = false

        synchronized(megaQueueLock) {
            if (activeMegaQueueId >= 0L && megaQueueIndex < megaQueueMoves.size) {
                queueRan = true
                megaQueueElapsedMs += dt * 1000f
                while (megaQueueIndex < megaQueueMoves.size) {
                    val dur = (megaQueueDurationsMs.getOrNull(megaQueueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (megaQueueElapsedMs >= dur) {
                        megaQueueElapsedMs -= dur
                        megaQueueState = megaQueueState.applyMove(megaQueueMoves[megaQueueIndex])
                        megaQueueIndex++
                    } else {
                        val rawT = (megaQueueElapsedMs / dur).coerceIn(0f, 1f)
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = megaQueueState
                        animMove = megaQueueMoves[megaQueueIndex]
                        animShowArrow = false
                        animAngleDeg = (if (megaQueueMoves[megaQueueIndex].clockwise) -72f else 72f) * animProgress
                        break
                    }
                }
                if (megaQueueIndex >= megaQueueMoves.size) {
                    finishedQueueId = activeMegaQueueId
                    activeMegaQueueId = -1L
                    megaQueueMoves = emptyList()
                    renderState = megaQueueState
                    targetMegaminxState = megaQueueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        if (!queueRan) {
            val anim = activeMegaminxAnim
            if (anim != null) {
                val elapsedMs = (nowNs - activeMegaminxAnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activeMegaminxAnim = null
                    renderState = targetMegaminxState
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                    animAngleDeg = (if (anim.move.clockwise) -72f else 72f) * animProgress
                }
            } else {
                val live = advanceHandTwistForFrame(nowNs)
                val target = live?.target as? TwistTarget.MegaminxLayer
                renderState = targetMegaminxState
                if (live != null && target != null) {
                    animMove = MegaminxMove.entries.first { it.face == target.face && it.clockwise }
                    animShowArrow = false
                    animAngleDeg = live.angleDeg
                }
            }
        }

        if (animMove != null) {
            val activeCore = megaminxCoreMesh ?: MegaminxMeshBuilder.buildCoreMesh().also { megaminxCoreMesh = it }
            drawMesh(
                mesh = activeCore,
                model = cubeTransform,
                color = coreColor,
                alpha = 1f,
                shininess = 18f,
                specStrength = 0.08f,
                unlit = false
            )
            val (ax, ay, az) = animMove!!.face.normalTriple()
            Matrix.setIdentityM(layerRotMatrix, 0)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        }

        val activeMegaPieces = megaminxPieces ?: MegaminxMeshBuilder.buildAllPieces().also { megaminxPieces = it }
        val uMask = unscannedFaceMask
        for (piece in activeMegaPieces) {
            val rotates = animMove != null && animMove!!.face in piece.faces
            val activeModel = if (rotates) {
                Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, layerRotMatrix, 0)
                modelMatrix
            } else {
                cubeTransform
            }
            drawMesh(
                mesh = piece.bodyMesh,
                model = activeModel,
                color = bodyColor,
                alpha = 1f,
                shininess = 42f,
                specStrength = 0.28f,
                unlit = false
            )
            for ((stickerIdx, stickerMesh) in piece.stickers) {
                val faceOrd = stickerIdx / 11
                val rgb = if ((uMask and (1 shl faceOrd)) != 0) unscannedColor else renderState.facelets[stickerIdx].glRgb
                drawMesh(
                    mesh = stickerMesh,
                    model = activeModel,
                    color = rgb,
                    alpha = 1f,
                    shininess = 90f,
                    specStrength = 0.50f,
                    unlit = false
                )
            }
        }

        if (animMove != null && animShowArrow) {
            drawMegaminxTurnArrow(animMove!!, animProgress)
        }
    }

    private fun drawMegaminxTurnArrow(move: MegaminxMove, progress: Float) {
        val alpha = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f) * 0.92f

        val (nx, ny, nz) = move.face.normalTriple()
        buildAxisArrowBasis(nx, ny, nz, cubeWorldRotMatrix, arrowBaseRot)

        val facingDot = nx * cubeWorldRotMatrix[2] + ny * cubeWorldRotMatrix[6] + nz * cubeWorldRotMatrix[10]
        val arrowScale: Float
        val dist: Float
        if (facingDot < -0.15f) {
            arrowScale = 1.98f
            dist = 0.30f
        } else {
            arrowScale = 0.88f
            dist = 1.62f
        }
        val spinOffset = if (move.clockwise) -progress * 38f else progress * 38f

        Matrix.translateM(arrowBaseRot, 0, 0f, 0f, dist)
        Matrix.rotateM(arrowBaseRot, 0, spinOffset, 0f, 0f, 1f)
        if (!move.clockwise) Matrix.scaleM(arrowBaseRot, 0, -arrowScale, arrowScale, 1f)
        else Matrix.scaleM(arrowBaseRot, 0, arrowScale, arrowScale, 1f)

        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, arrowBaseRot, 0)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        drawMesh(
            mesh = arrowMesh,
            model = modelMatrix,
            color = arrowColorCw,
            alpha = alpha,
            shininess = 1f,
            specStrength = 0f,
            unlit = true
        )
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun drawPyraminxFrame(dt: Float, nowNs: Long) {
        var renderState: PyraminxState = targetPyraminxState
        var animMove: PyraminxMove? = null
        var animShowArrow = true
        var animAngleDeg = 0f
        var animProgress = 0f
        var liveBaseAxis: PyraminxAxis? = null
        var finishedQueueId = -1L
        var queueRan = false

        synchronized(pyraQueueLock) {
            if (activePyraQueueId >= 0L && pyraQueueIndex < pyraQueueMoves.size) {
                queueRan = true
                pyraQueueElapsedMs += dt * 1000f
                while (pyraQueueIndex < pyraQueueMoves.size) {
                    val dur = (pyraQueueDurationsMs.getOrNull(pyraQueueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (pyraQueueElapsedMs >= dur) {
                        pyraQueueElapsedMs -= dur
                        pyraQueueState = pyraQueueState.applyMove(pyraQueueMoves[pyraQueueIndex])
                        pyraQueueIndex++
                    } else {
                        val rawT = (pyraQueueElapsedMs / dur).coerceIn(0f, 1f)
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = pyraQueueState
                        animMove = pyraQueueMoves[pyraQueueIndex]
                        animShowArrow = false
                        animAngleDeg = (if (pyraQueueMoves[pyraQueueIndex].clockwise) -120f else 120f) * animProgress
                        break
                    }
                }
                if (pyraQueueIndex >= pyraQueueMoves.size) {
                    finishedQueueId = activePyraQueueId
                    activePyraQueueId = -1L
                    pyraQueueMoves = emptyList()
                    renderState = pyraQueueState
                    targetPyraminxState = pyraQueueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        if (!queueRan) {
            val anim = activePyraminxAnim
            if (anim != null) {
                val elapsedMs = (nowNs - activePyraminxAnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activePyraminxAnim = null
                    renderState = targetPyraminxState
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                    animAngleDeg = (if (anim.move.clockwise) -120f else 120f) * animProgress
                }
            } else {
                val live = advanceHandTwistForFrame(nowNs)
                renderState = targetPyraminxState
                if (live != null) {
                    when (val target = live.target) {
                        is TwistTarget.PyraminxLayer -> {
                            animMove = PyraminxMove.entries.first {
                                it.axis == target.axis && it.tipOnly == target.tipOnly && it.clockwise
                            }
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        is TwistTarget.PyraminxBaseLayer -> {
                            liveBaseAxis = target.axis
                            animShowArrow = false
                            animAngleDeg = live.angleDeg
                        }
                        else -> Unit
                    }
                }
            }
        }

        val activePyraAxis = animMove?.axis ?: liveBaseAxis
        if (activePyraAxis != null) {
            val (ax, ay, az) = PyraminxMeshBuilder.axisVector(activePyraAxis)
            Matrix.setIdentityM(layerRotMatrix, 0)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        }

        val activePyraPieces = pyraminxPieces ?: PyraminxMeshBuilder.buildAllPieces().also { pyraminxPieces = it }
        val uMask = unscannedFaceMask
        for (piece in activePyraPieces) {
            val rotates = (animMove != null &&
                animMove.axis in piece.axes &&
                (!animMove.tipOnly || piece.isTip)) ||
                (liveBaseAxis != null && liveBaseAxis !in piece.axes)

            val activeModel = if (rotates) {
                Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, layerRotMatrix, 0)
                modelMatrix
            } else {
                cubeTransform
            }

            drawMesh(
                mesh = piece.bodyMesh,
                model = activeModel,
                color = bodyColor,
                alpha = 1f,
                shininess = 42f,
                specStrength = 0.28f,
                unlit = false
            )
            for ((stickerIdx, stickerMesh) in piece.stickers) {
                val faceOrd = stickerIdx / 9
                val rgb = if ((uMask and (1 shl faceOrd)) != 0) unscannedColor else renderState.facelets[stickerIdx].glRgb
                drawMesh(
                    mesh = stickerMesh,
                    model = activeModel,
                    color = rgb,
                    alpha = 1f,
                    shininess = 90f,
                    specStrength = 0.50f,
                    unlit = false
                )
            }
        }

        if (animMove != null && animShowArrow) {
            drawPyraminxTurnArrow(animMove, animProgress)
        }
    }

    private fun drawPyraminxTurnArrow(move: PyraminxMove, progress: Float) {
        val alpha = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f) * 0.92f

        val (vx, vy, vz) = PyraminxMeshBuilder.axisVector(move.axis)
        buildAxisArrowBasis(vx, vy, vz, cubeWorldRotMatrix, arrowBaseRot)

        val facingDot = vx * cubeWorldRotMatrix[2] + vy * cubeWorldRotMatrix[6] + vz * cubeWorldRotMatrix[10]
        val arrowScale: Float
        val dist: Float
        when {
            move.tipOnly -> {
                arrowScale = 0.56f
                dist = 1.82f
            }
            facingDot < -0.20f -> {
                // Back-facing body corner (e.g. B): wrap wide around the tetrahedron silhouette
                arrowScale = 1.95f
                dist = 0.35f
            }
            else -> {
                arrowScale = 0.92f
                dist = 1.32f
            }
        }
        val spinOffset = if (move.clockwise) -progress * 44f else progress * 44f

        Matrix.translateM(arrowBaseRot, 0, 0f, 0f, dist)
        Matrix.rotateM(arrowBaseRot, 0, spinOffset, 0f, 0f, 1f)
        if (!move.clockwise) Matrix.scaleM(arrowBaseRot, 0, -arrowScale, arrowScale, 1f)
        else Matrix.scaleM(arrowBaseRot, 0, arrowScale, arrowScale, 1f)

        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, arrowBaseRot, 0)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        drawMesh(
            mesh = arrowMesh,
            model = modelMatrix,
            color = if (move.tipOnly) arrowColorInner else arrowColorCw,
            alpha = alpha,
            shininess = 1f,
            specStrength = 0f,
            unlit = true
        )
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun drawOpaqueBackground(centerX: Float, centerY: Float) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_CULL_FACE)

        GLES20.glUseProgram(bgProgram)
        GLES20.glUniform1f(bgUAspect, viewportAspect)
        GLES20.glUniform1f(bgULightMode, lightModeBlend)
        GLES20.glUniform2f(bgUCenter, centerX, centerY)
        GLES20.glEnableVertexAttribArray(bgAPos)
        GLES20.glVertexAttribPointer(bgAPos, 2, GLES20.GL_FLOAT, false, 0, bgQuadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(bgAPos)

        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawSticker(
        parentModel: FloatArray,
        tx: Float, ty: Float, tz: Float,
        rotDeg: Float, rx: Float, ry: Float, rz: Float,
        rgb: FloatArray
    ) {
        Matrix.setIdentityM(stickerLocalMatrix, 0)
        Matrix.translateM(stickerLocalMatrix, 0, tx, ty, tz)
        if (rotDeg != 0f) {
            Matrix.rotateM(stickerLocalMatrix, 0, rotDeg, rx, ry, rz)
        }
        Matrix.multiplyMM(tempMatrix, 0, parentModel, 0, stickerLocalMatrix, 0)
        drawMesh(
            mesh = stickerMesh,
            model = tempMatrix,
            color = rgb,
            alpha = 1f,
            shininess = 90f,
            specStrength = 0.50f,
            unlit = false
        )
    }

    private fun drawTurnArrow(
        move: CubeMove,
        progress: Float,
        cubeSize: Int,
        arrowDistScale: Float = 1.0f,
        beltScale: Float = 1.0f
    ) {
        val alpha = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f) * 0.90f

        val arrowDist = 1.66f * arrowDistScale
        val spinOffset = when (move.quarterTurns) {
            1 -> -progress * 32f
            -1 -> progress * 32f
            else -> -progress * 64f
        }

        // Base face orientation: rotates +Z outward to target face
        Matrix.setIdentityM(cubieLocalMatrix, 0)
        when (move.face) {
            CubeFace.F -> Unit
            CubeFace.B -> Matrix.rotateM(cubieLocalMatrix, 0, 180f, 0f, 1f, 0f)
            CubeFace.R -> Matrix.rotateM(cubieLocalMatrix, 0, 90f, 0f, 1f, 0f)
            CubeFace.L -> Matrix.rotateM(cubieLocalMatrix, 0, -90f, 0f, 1f, 0f)
            CubeFace.U -> Matrix.rotateM(cubieLocalMatrix, 0, -90f, 1f, 0f, 0f)
            CubeFace.D -> Matrix.rotateM(cubieLocalMatrix, 0, 90f, 1f, 0f, 0f)
        }

        val (fnx, fny, fnz) = when (move.face) {
            CubeFace.F -> Triple(0f, 0f, 1f)
            CubeFace.B -> Triple(0f, 0f, -1f)
            CubeFace.R -> Triple(1f, 0f, 0f)
            CubeFace.L -> Triple(-1f, 0f, 0f)
            CubeFace.U -> Triple(0f, 1f, 0f)
            CubeFace.D -> Triple(0f, -1f, 0f)
        }
        val facingDot = fnx * cubeWorldRotMatrix[2] + fny * cubeWorldRotMatrix[6] + fnz * cubeWorldRotMatrix[10]
        val outerZ = (cubeSize - 1) * 0.5f * (3.0f / cubeSize)
        val innerZ = ((cubeSize - 1) - 1 - (cubeSize - 1) * 0.5f) * (3.0f / cubeSize)
        buildAxisArrowBasis(fnx, fny, fnz, cubeWorldRotMatrix, arrowBaseRot)

        fun drawBelt(zPos: Float, color: FloatArray, yawExtra: Float = 0f) {
            System.arraycopy(arrowBaseRot, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, 0f, zPos)
            Matrix.rotateM(tempMatrix, 0, yawExtra + spinOffset, 0f, 0f, 1f)
            val sx = if (move.quarterTurns < 0) -beltScale else beltScale
            if (sx != 1f || beltScale != 1f) Matrix.scaleM(tempMatrix, 0, sx, beltScale, 1f)
            Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
            drawMesh(
                mesh = sliceBeltArrowMesh,
                model = modelMatrix,
                color = color,
                alpha = alpha,
                shininess = 1f,
                specStrength = 0f,
                unlit = true
            )
        }

        GLES20.glDisable(GLES20.GL_CULL_FACE)
        when (move.layer) {
            MoveLayer.OUTER -> {
                val arrowColor = if (move.quarterTurns == 2) arrowColorDouble else arrowColorCw
                if (facingDot >= 0.18f) {
                    System.arraycopy(cubieLocalMatrix, 0, tempMatrix, 0, 16)
                    Matrix.translateM(tempMatrix, 0, 0f, 0f, arrowDist)
                    Matrix.rotateM(tempMatrix, 0, spinOffset, 0f, 0f, 1f)
                    if (move.quarterTurns < 0) Matrix.scaleM(tempMatrix, 0, -1f, 1f, 1f)
                    Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                    drawMesh(
                        mesh = arrowMesh,
                        model = modelMatrix,
                        color = arrowColor,
                        alpha = alpha,
                        shininess = 1f,
                        specStrength = 0f,
                        unlit = true
                    )
                }
                if (facingDot < 0.25f) {
                    drawBelt(outerZ, arrowColor)
                }
            }
            MoveLayer.WIDE -> {
                if (facingDot >= 0.18f) {
                    // Concentric dual arrows clearly indicate turning two outer layers together (zero allocs)
                    for (pass in 0..1) {
                        val scale = if (pass == 0) 1.05f else 0.64f
                        val color = if (pass == 0) arrowColorDouble else arrowColorCw
                        System.arraycopy(cubieLocalMatrix, 0, tempMatrix, 0, 16)
                        Matrix.translateM(tempMatrix, 0, 0f, 0f, arrowDist)
                        Matrix.rotateM(tempMatrix, 0, spinOffset, 0f, 0f, 1f)
                        if (move.quarterTurns < 0) Matrix.scaleM(tempMatrix, 0, -scale, scale, 1f)
                        else Matrix.scaleM(tempMatrix, 0, scale, scale, 1f)
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                        drawMesh(
                            mesh = arrowMesh,
                            model = modelMatrix,
                            color = color,
                            alpha = alpha,
                            shininess = 1f,
                            specStrength = 0f,
                            unlit = true
                        )
                    }
                }
                if (facingDot < 0.25f) {
                    drawBelt(outerZ, arrowColorCw)
                    drawBelt(innerZ, arrowColorDouble)
                }
            }
            MoveLayer.INNER -> {
                // Two opposing Amber-Gold ribbon arrows hugging the exact inner slice (0.375f on 4x4, 0.60f on 5x5)
                drawBelt(innerZ, arrowColorInner, 0f)
                drawBelt(innerZ, arrowColorInner, 180f)
            }
            MoveLayer.WIDE_3 -> {
                val inner3Z = ((cubeSize - 1) - 2 - (cubeSize - 1) * 0.5f) * (3.0f / cubeSize)
                if (facingDot >= 0.18f) {
                    // Three concentric arrows indicate turning three outer layers together
                    for (pass in 0..2) {
                        val scale = when (pass) {
                            0 -> 1.08f
                            1 -> 0.76f
                            else -> 0.46f
                        }
                        val color = when (pass) {
                            0 -> arrowColorDouble
                            1 -> arrowColorCw
                            else -> arrowColorInner
                        }
                        System.arraycopy(cubieLocalMatrix, 0, tempMatrix, 0, 16)
                        Matrix.translateM(tempMatrix, 0, 0f, 0f, arrowDist)
                        Matrix.rotateM(tempMatrix, 0, spinOffset, 0f, 0f, 1f)
                        if (move.quarterTurns < 0) Matrix.scaleM(tempMatrix, 0, -scale, scale, 1f)
                        else Matrix.scaleM(tempMatrix, 0, scale, scale, 1f)
                        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, tempMatrix, 0)
                        drawMesh(
                            mesh = arrowMesh,
                            model = modelMatrix,
                            color = color,
                            alpha = alpha,
                            shininess = 1f,
                            specStrength = 0f,
                            unlit = true
                        )
                    }
                }
                if (facingDot < 0.25f) {
                    drawBelt(outerZ, arrowColorCw)
                    drawBelt(innerZ, arrowColorDouble)
                    drawBelt(inner3Z, arrowColorInner)
                }
            }
            MoveLayer.INNER_3 -> {
                val inner3Z = ((cubeSize - 1) - 2 - (cubeSize - 1) * 0.5f) * (3.0f / cubeSize)
                drawBelt(inner3Z, arrowColorInner, 0f)
                drawBelt(inner3Z, arrowColorInner, 180f)
            }
        }
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun drawSkewbFrame(dt: Float, nowNs: Long) {
        var renderState: SkewbState = targetSkewbState
        var animMove: SkewbMove? = null
        var animShowArrow = true
        var animAngleDeg = 0f
        var animProgress = 0f
        var liveSkewbInverted = false
        var finishedQueueId = -1L
        var queueRan = false

        synchronized(skewbQueueLock) {
            if (activeSkewbQueueId >= 0L && skewbQueueIndex < skewbQueueMoves.size) {
                queueRan = true
                skewbQueueElapsedMs += dt * 1000f
                while (skewbQueueIndex < skewbQueueMoves.size) {
                    val dur = (skewbQueueDurationsMs.getOrNull(skewbQueueIndex) ?: 64L).coerceAtLeast(32L).toFloat()
                    if (skewbQueueElapsedMs >= dur) {
                        skewbQueueElapsedMs -= dur
                        skewbQueueState = skewbQueueState.applyMove(skewbQueueMoves[skewbQueueIndex])
                        skewbQueueIndex++
                    } else {
                        val rawT = (skewbQueueElapsedMs / dur).coerceIn(0f, 1f)
                        animProgress = 0.55f * rawT + 0.45f * easeInOutSine(rawT)
                        renderState = skewbQueueState
                        animMove = skewbQueueMoves[skewbQueueIndex]
                        animShowArrow = false
                        animAngleDeg = (if (skewbQueueMoves[skewbQueueIndex].clockwise) -120f else 120f) * animProgress
                        break
                    }
                }
                if (skewbQueueIndex >= skewbQueueMoves.size) {
                    finishedQueueId = activeSkewbQueueId
                    activeSkewbQueueId = -1L
                    skewbQueueMoves = emptyList()
                    renderState = skewbQueueState
                    targetSkewbState = skewbQueueState
                    animMove = null
                }
            }
        }
        if (finishedQueueId >= 0L) {
            mainHandler.post { onMoveQueueFinished?.invoke(finishedQueueId) }
        }

        if (!queueRan) {
            val anim = activeSkewbAnim
            if (anim != null) {
                val elapsedMs = (nowNs - activeSkewbAnimStartNs) / 1_000_000f
                val rawT = (elapsedMs / anim.durationMs.coerceAtLeast(32L).toFloat()).coerceIn(0f, 1f)
                animProgress = easeInOutCubic(rawT)
                if (rawT >= 1f) {
                    val finishedId = anim.id
                    activeSkewbAnim = null
                    renderState = targetSkewbState
                    onAnimationFinished?.invoke(finishedId)
                } else {
                    renderState = anim.baseState
                    animMove = anim.move
                    animShowArrow = anim.showArrow
                    animAngleDeg = (if (anim.move.clockwise) -120f else 120f) * animProgress
                }
            } else {
                val live = advanceHandTwistForFrame(nowNs)
                val target = live?.target as? TwistTarget.SkewbLayer
                renderState = targetSkewbState
                if (live != null && target != null) {
                    animMove = SkewbMove.entries.first { it.axis == target.axis && it.clockwise }
                    animShowArrow = false
                    animAngleDeg = live.angleDeg
                    liveSkewbInverted = target.invertedHalf
                }
            }
        }

        if (animMove != null) {
            val (ax, ay, az) = animMove.axis.triple()
            Matrix.setIdentityM(layerRotMatrix, 0)
            Matrix.rotateM(layerRotMatrix, 0, animAngleDeg, ax, ay, az)
        }

        val activeSkewbPieces = skewbPieces ?: SkewbMeshBuilder.buildAllPieces().also { skewbPieces = it }
        val uMask = unscannedFaceMask
        for (piece in activeSkewbPieces) {
            val rotates = animMove != null && run {
                val n = animMove.axis.normal
                val c = piece.centroid
                val dotVal = c[0] * n[0] + c[1] * n[1] + c[2] * n[2]
                if (liveSkewbInverted) dotVal < -0.01f else dotVal > 0.01f
            }
            val activeModel = if (rotates) {
                Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, layerRotMatrix, 0)
                modelMatrix
            } else {
                cubeTransform
            }
            drawMesh(
                mesh = piece.bodyMesh,
                model = activeModel,
                color = bodyColor,
                alpha = 1f,
                shininess = 42f,
                specStrength = 0.28f,
                unlit = false
            )
            for ((stickerIdx, stickerMesh) in piece.stickers) {
                val faceOrd = stickerIdx / 5
                val rgb = if ((uMask and (1 shl faceOrd)) != 0) unscannedColor else renderState.facelets[stickerIdx].glRgb
                drawMesh(
                    mesh = stickerMesh,
                    model = activeModel,
                    color = rgb,
                    alpha = 1f,
                    shininess = 90f,
                    specStrength = 0.50f,
                    unlit = false
                )
            }
        }

        if (animMove != null && animShowArrow) {
            drawSkewbTurnArrow(animMove, animProgress)
        }
    }

    private fun drawSkewbTurnArrow(move: SkewbMove, progress: Float) {
        val alpha = when {
            progress < 0.15f -> progress / 0.15f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f) * 0.92f

        val (vx, vy, vz) = move.axis.triple()
        buildAxisArrowBasis(vx, vy, vz, cubeWorldRotMatrix, arrowBaseRot)

        val facingDot = vx * cubeWorldRotMatrix[2] + vy * cubeWorldRotMatrix[6] + vz * cubeWorldRotMatrix[10]
        val spinOffset = if (move.clockwise) -progress * 44f else progress * 44f
        val activeMesh: MeshData
        if (facingDot < -0.15f) {
            // Back-facing Skewb corner (e.g. B): wrap-around belt clears the 2.093f equatorial hexagon
            Matrix.translateM(arrowBaseRot, 0, 0f, 0f, 0.38f)
            Matrix.rotateM(arrowBaseRot, 0, spinOffset, 0f, 0f, 1f)
            if (!move.clockwise) Matrix.scaleM(arrowBaseRot, 0, -1f, 1f, 1f)
            activeMesh = sliceBeltArrowMesh
        } else {
            Matrix.translateM(arrowBaseRot, 0, 0f, 0f, 2.15f)
            Matrix.rotateM(arrowBaseRot, 0, spinOffset, 0f, 0f, 1f)
            val s = 0.92f
            if (!move.clockwise) Matrix.scaleM(arrowBaseRot, 0, -s, s, 1f)
            else Matrix.scaleM(arrowBaseRot, 0, s, s, 1f)
            activeMesh = arrowMesh
        }

        Matrix.multiplyMM(modelMatrix, 0, cubeTransform, 0, arrowBaseRot, 0)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        drawMesh(
            mesh = activeMesh,
            model = modelMatrix,
            color = arrowColorCw,
            alpha = alpha,
            shininess = 1f,
            specStrength = 0f,
            unlit = true
        )
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    private fun drawMesh(
        mesh: MeshData,
        model: FloatArray,
        color: FloatArray,
        alpha: Float,
        shininess: Float,
        specStrength: Float,
        unlit: Boolean
    ) {
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, model, 0)
        GLES20.glUniformMatrix4fv(uMVPMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(uModelMatrix, 1, false, model, 0)
        GLES20.glUniform3f(uColor, color[0], color[1], color[2])
        if (alpha != lastAlpha) {
            GLES20.glUniform1f(uAlpha, alpha)
            lastAlpha = alpha
        }
        if (shininess != lastShininess) {
            GLES20.glUniform1f(uShininess, shininess)
            lastShininess = shininess
        }
        if (specStrength != lastSpecStrength) {
            GLES20.glUniform1f(uSpecularStrength, specStrength)
            lastSpecStrength = specStrength
        }
        val unlitInt = if (unlit) 1 else 0
        if (unlitInt != lastUnlit) {
            GLES20.glUniform1f(uUnlit, unlitInt.toFloat())
            lastUnlit = unlitInt
        }

        if (mesh !== boundMesh) {
            GLES20.glVertexAttribPointer(aPosition, 3, GLES20.GL_FLOAT, false, 0, mesh.vertexBuffer)
            GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 0, mesh.normalBuffer)
            boundMesh = mesh
        }

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
    }

    private fun updateCameraPhysics(dt: Float, nowNs: Long) {
        var fadeOutCb: (() -> Unit)? = null
        var finishedCb: (() -> Unit)? = null
        synchronized(cameraLock) {
            if (faceTransitionActive) {
                val remainingDeg = geodesicAngleDeg(rotQuat, faceTransitionTargetQuat)
                scanDiveEase = 1f
                currentCenterX = 0.50f
                currentCenterY = 0.48f
                val zoomedDist = scanDiveTargetDist()
                val brakeSpeed = maxOf(sqrt(2f * FACE_TRANS_DECEL_DEG_S2 * remainingDeg), 18f)
                faceTransitionAngSpeed = minOf(
                    faceTransitionAngSpeed + FACE_TRANS_ACCEL_DEG_S2 * dt,
                    FACE_TRANS_MAX_SPEED_DEG_S,
                    brakeSpeed
                )
                val stepDeg = faceTransitionAngSpeed * dt
                val progress = (1f - remainingDeg / faceTransitionInitialDeg).coerceIn(0f, 1f)
                val arcPullback = (zoomedDist * 0.34f) * sin(PI.toFloat() * progress)
                camDist = zoomedDist + arcPullback

                if (remainingDeg <= stepDeg || remainingDeg < 0.08f) {
                    faceTransitionActive = false
                    faceTransitionAngSpeed = 0f
                    camDist = zoomedDist
                    System.arraycopy(faceTransitionTargetQuat, 0, rotQuat, 0, 4)
                    if (!faceTransitionFadeOutFired) {
                        faceTransitionFadeOutFired = true
                        fadeOutCb = faceTransitionFadeOutCb
                        faceTransitionFadeOutCb = null
                    }
                    finishedCb = faceTransitionCallback
                    faceTransitionCallback = null
                } else {
                    val frac = (stepDeg / remainingDeg).coerceIn(0f, 1f)
                    val next = slerp(rotQuat, faceTransitionTargetQuat, frac)
                    System.arraycopy(next, 0, rotQuat, 0, 4)
                }
            } else if (scanDiveActive) {
                val targetDist = scanDiveTargetDist()
                if (scanDiveInitialDeg >= 20f) {
                    val remainingDeg = geodesicAngleDeg(rotQuat, scanDiveTargetQuat)
                    val brakeSpeed = maxOf(sqrt(2f * FACE_TRANS_DECEL_DEG_S2 * remainingDeg), 18f)
                    scanDiveAngSpeed = minOf(
                        scanDiveAngSpeed + FACE_TRANS_ACCEL_DEG_S2 * dt,
                        FACE_TRANS_MAX_SPEED_DEG_S,
                        brakeSpeed
                    )
                    val stepDeg = scanDiveAngSpeed * dt
                    val progress = (1f - remainingDeg / scanDiveInitialDeg).coerceIn(0f, 1f)
                    scanDiveEase = progress
                    camDist = scanDiveStartDist + (targetDist - scanDiveStartDist) * progress
                    currentCenterX = scanDiveStartCenterX + (0.50f - scanDiveStartCenterX) * progress
                    currentCenterY = scanDiveStartCenterY + (0.48f - scanDiveStartCenterY) * progress
                    if (remainingDeg <= stepDeg || remainingDeg < 0.08f) {
                        scanDiveActive = false
                        scanDiveAngSpeed = 0f
                        scanDiveEase = 1f
                        System.arraycopy(scanDiveTargetQuat, 0, rotQuat, 0, 4)
                        camDist = targetDist
                        currentCenterX = 0.50f
                        currentCenterY = 0.48f
                        if (!scanDiveHandOffFired) {
                            scanDiveHandOffFired = true
                            finishedCb = scanDiveCallback
                            scanDiveCallback = null
                        }
                    } else {
                        val frac = (stepDeg / remainingDeg).coerceIn(0f, 1f)
                        val next = slerp(rotQuat, scanDiveTargetQuat, frac)
                        System.arraycopy(next, 0, rotQuat, 0, 4)
                    }
                } else {
                    // Already facing target nearly head-on: smooth linear 0.42s zoom-in
                    scanDiveZoomProgress = (scanDiveZoomProgress + dt / 0.42f).coerceIn(0f, 1f)
                    val p = scanDiveZoomProgress
                    scanDiveEase = p
                    val next = slerp(scanDiveStartQuat, scanDiveTargetQuat, p)
                    System.arraycopy(next, 0, rotQuat, 0, 4)
                    camDist = scanDiveStartDist + (targetDist - scanDiveStartDist) * p
                    currentCenterX = scanDiveStartCenterX + (0.50f - scanDiveStartCenterX) * p
                    currentCenterY = scanDiveStartCenterY + (0.48f - scanDiveStartCenterY) * p
                    if (p >= 1f) {
                        scanDiveActive = false
                        scanDiveEase = 1f
                        System.arraycopy(scanDiveTargetQuat, 0, rotQuat, 0, 4)
                        camDist = targetDist
                        currentCenterX = 0.50f
                        currentCenterY = 0.48f
                        if (!scanDiveHandOffFired) {
                            scanDiveHandOffFired = true
                            finishedCb = scanDiveCallback
                            scanDiveCallback = null
                        }
                    }
                }
            } else {
                // Smooth linear framing transitions (zero sudden cube jumps on layout/dock changes)
                val desiredDist = if (lockedToScanViewfinder) scanDiveTargetDist() else diveTargetDist() * targetFramingScale
                camDist = moveToward(camDist, desiredDist, FRAMING_DIST_SPEED * dt)
                currentCenterX = moveToward(currentCenterX, targetCenterX, FRAMING_CENTER_SPEED * dt)
                currentCenterY = moveToward(currentCenterY, targetCenterY, FRAMING_CENTER_SPEED * dt)

                if (resettingCamera) {
                    val targetDefault = activeDefaultQuat()
                    val remainingDeg = geodesicAngleDeg(rotQuat, targetDefault)
                    val brakeSpeed = maxOf(sqrt(2f * RESET_DECEL_DEG_S2 * remainingDeg), 24f)
                    resetAngSpeed = minOf(
                        resetAngSpeed + RESET_ACCEL_DEG_S2 * dt,
                        RESET_MAX_SPEED_DEG_S,
                        brakeSpeed
                    )
                    val stepDeg = resetAngSpeed * dt
                    if (remainingDeg <= stepDeg || remainingDeg < 0.08f) {
                        System.arraycopy(targetDefault, 0, rotQuat, 0, 4)
                        resetAngSpeed = 0f
                        resettingCamera = false
                    } else {
                        val frac = (stepDeg / remainingDeg).coerceIn(0f, 1f)
                        val next = slerp(rotQuat, targetDefault, frac)
                        System.arraycopy(next, 0, rotQuat, 0, 4)
                    }
                } else {
                    val speed = hypot(velX, velY)
                    if (speed > 0.4f) {
                        val stepAngle = speed * dt
                        val ax = velY / speed
                        val ay = velX / speed
                        val qStep = quatFromAxisAngle(ax, ay, 0f, stepAngle)
                        val next = normalizeQuat(mulQuat(qStep, rotQuat))
                        System.arraycopy(next, 0, rotQuat, 0, 4)

                        val damping = Math.pow(0.025, dt.toDouble()).toFloat()
                        velX *= damping
                        velY *= damping
                    } else {
                        velX = 0f
                        velY = 0f
                    }
                }
            }
            System.arraycopy(rotQuat, 0, frameQuat, 0, 4)
            frameCamDist = camDist
            frameCenterX = currentCenterX
            frameCenterY = currentCenterY
            frameDiveEase = scanDiveEase
        }
        fadeOutCb?.let { cb -> mainHandler.post { cb() } }
        finishedCb?.let { cb -> mainHandler.post { cb() } }
    }

    private fun moveToward(current: Float, target: Float, maxDelta: Float): Float {
        val diff = target - current
        return if (abs(diff) <= maxDelta) target else current + if (diff > 0f) maxDelta else -maxDelta
    }

    private fun easeInOutCubic(t: Float): Float =
        if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f) * (-2f * t + 2f) * (-2f * t + 2f) / 2f

    private fun easeInOutSine(t: Float): Float =
        (0.5f - 0.5f * cos(PI.toFloat() * t))

    private fun isInLayer(ix: Int, iy: Int, iz: Int, size: Int, move: CubeMove): Boolean {
        val max = size - 1
        return when (move.layer) {
            MoveLayer.OUTER -> when (move.face) {
                CubeFace.U -> iy == max
                CubeFace.D -> iy == 0
                CubeFace.R -> ix == max
                CubeFace.L -> ix == 0
                CubeFace.F -> iz == max
                CubeFace.B -> iz == 0
            }
            MoveLayer.WIDE -> when (move.face) {
                CubeFace.U -> iy >= max - 1
                CubeFace.D -> iy <= 1
                CubeFace.R -> ix >= max - 1
                CubeFace.L -> ix <= 1
                CubeFace.F -> iz >= max - 1
                CubeFace.B -> iz <= 1
            }
            MoveLayer.INNER -> when (move.face) {
                CubeFace.U -> iy == max - 1
                CubeFace.D -> iy == 1
                CubeFace.R -> ix == max - 1
                CubeFace.L -> ix == 1
                CubeFace.F -> iz == max - 1
                CubeFace.B -> iz == 1
            }
            MoveLayer.WIDE_3 -> when (move.face) {
                CubeFace.U -> iy >= max - 2
                CubeFace.D -> iy <= 2
                CubeFace.R -> ix >= max - 2
                CubeFace.L -> ix <= 2
                CubeFace.F -> iz >= max - 2
                CubeFace.B -> iz <= 2
            }
            MoveLayer.INNER_3 -> when (move.face) {
                CubeFace.U -> iy == max - 2
                CubeFace.D -> iy == 2
                CubeFace.R -> ix == max - 2
                CubeFace.L -> ix == 2
                CubeFace.F -> iz == max - 2
                CubeFace.B -> iz == 2
            }
        }
    }

    private fun rotationAxis(face: CubeFace): Triple<Float, Float, Float> = when (face) {
        CubeFace.U, CubeFace.D -> Triple(0f, 1f, 0f)
        CubeFace.R, CubeFace.L -> Triple(1f, 0f, 0f)
        CubeFace.F, CubeFace.B -> Triple(0f, 0f, 1f)
    }

    private fun fullRotationAngle(move: CubeMove): Float {
        val cwAngle = when (move.face) {
            CubeFace.U -> -90f
            CubeFace.D -> 90f
            CubeFace.R -> -90f
            CubeFace.L -> 90f
            CubeFace.F -> -90f
            CubeFace.B -> 90f
        }
        return when (move.quarterTurns) {
            1 -> cwAngle
            -1 -> -cwAngle
            2 -> cwAngle * 2f
            else -> cwAngle
        }
    }

    /**
     * Exact perspective distance so the 3x3 front face (halfWidth = 1.482f at z = +1.5f)
     * fits pixel-perfectly inside the 68% square viewfinder box on any aspect ratio.
     */
    private fun diveTargetDist(): Float {
        val minAxisScale = minOf(1f, viewportAspect.coerceAtLeast(0.25f))
        return 1.5f + 1.482f / (0.68f * TAN_HALF_FOV_Y * minAxisScale)
    }

    private fun pyraminxDiveTargetDist(): Float {
        val minAxisScale = minOf(1f, viewportAspect.coerceAtLeast(0.25f))
        return (2.15f / 3f) + 1.7555f / (0.72f * TAN_HALF_FOV_Y * minAxisScale)
    }

    private fun megaminxDiveTargetDist(): Float {
        val minAxisScale = minOf(1f, viewportAspect.coerceAtLeast(0.25f))
        // Front pentagon sits at z = +1.46f with circumradius ~1.115f
        return MegaminxMeshBuilder.SCALE + 1.1153f / (0.72f * TAN_HALF_FOV_Y * minAxisScale)
    }

    private fun scanDiveTargetDist(): Float = when {
        renderModePyraminx -> pyraminxDiveTargetDist()
        renderModeMegaminx -> megaminxDiveTargetDist()
        else -> diveTargetDist()
    }

    private fun quatForScanFace(face: CubeFace, centerless: Boolean = false): FloatArray =
        if (centerless) {
            when (face) {
                CubeFace.F -> floatArrayOf(0f, 0f, 0f, 1f)
                CubeFace.R -> normalizeQuat(quatFromAxisAngle(0f, 1f, 0f, -90f))
                CubeFace.B -> normalizeQuat(quatFromAxisAngle(0f, 1f, 0f, 180f))
                CubeFace.L -> normalizeQuat(quatFromAxisAngle(0f, 1f, 0f, 90f))
                CubeFace.U -> normalizeQuat(quatFromAxisAngle(1f, 0f, 0f, 90f))
                CubeFace.D -> normalizeQuat(quatFromAxisAngle(1f, 0f, 0f, -90f))
            }
        } else {
            when (face) {
                CubeFace.U -> whiteFaceQuat.copyOf()
                CubeFace.R -> normalizeQuat(mulQuat(quatFromAxisAngle(0f, 1f, 0f, -90f), whiteFaceQuat))
                CubeFace.D -> normalizeQuat(mulQuat(quatFromAxisAngle(0f, 1f, 0f, 180f), whiteFaceQuat))
                CubeFace.L -> normalizeQuat(mulQuat(quatFromAxisAngle(0f, 1f, 0f, 90f), whiteFaceQuat))
                CubeFace.B -> normalizeQuat(quatFromAxisAngle(0f, 1f, 0f, 180f))
                CubeFace.F -> floatArrayOf(0f, 0f, 0f, 1f)
            }
        }

    private fun geodesicAngleDeg(a: FloatArray, b: FloatArray): Float {
        val dot = abs(a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3]).coerceIn(0f, 1f)
        return 2f * acos(dot) * (180f / PI.toFloat())
    }

    // ---- Quaternion helpers: [x, y, z, w] ----

    private fun quatFromAxisAngle(ax: Float, ay: Float, az: Float, angleDeg: Float): FloatArray {
        val half = angleDeg * (PI.toFloat() / 360f)
        val s = sin(half)
        val c = cos(half)
        return floatArrayOf(ax * s, ay * s, az * s, c)
    }

    private fun mulQuat(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
        a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
        a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
        a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]
    )

    private fun normalizeQuat(q: FloatArray): FloatArray {
        val len = sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3])
        if (len < 1e-6f) return floatArrayOf(0f, 0f, 0f, 1f)
        return floatArrayOf(q[0] / len, q[1] / len, q[2] / len, q[3] / len)
    }

    private fun slerp(a: FloatArray, b: FloatArray, t: Float): FloatArray {
        var bx = b[0]
        var by = b[1]
        var bz = b[2]
        var bw = b[3]
        var dot = a[0] * bx + a[1] * by + a[2] * bz + a[3] * bw
        if (dot < 0f) {
            dot = -dot
            bx = -bx; by = -by; bz = -bz; bw = -bw
        }
        if (dot > 0.9995f) {
            return normalizeQuat(
                floatArrayOf(
                    a[0] + t * (bx - a[0]),
                    a[1] + t * (by - a[1]),
                    a[2] + t * (bz - a[2]),
                    a[3] + t * (bw - a[3])
                )
            )
        }
        val theta0 = acos(dot.coerceIn(-1f, 1f))
        val sinTheta0 = sin(theta0)
        val s0 = sin((1f - t) * theta0) / sinTheta0
        val s1 = sin(t * theta0) / sinTheta0
        return normalizeQuat(
            floatArrayOf(
                s0 * a[0] + s1 * bx,
                s0 * a[1] + s1 * by,
                s0 * a[2] + s1 * bz,
                s0 * a[3] + s1 * bw
            )
        )
    }

    private fun quatToMatrix(q: FloatArray, m: FloatArray) {
        val x = q[0]; val y = q[1]; val z = q[2]; val w = q[3]
        val xx = x * x; val yy = y * y; val zz = z * z
        val xy = x * y; val xz = x * z; val yz = y * z
        val wx = w * x; val wy = w * y; val wz = w * z

        m[0] = 1f - 2f * (yy + zz)
        m[1] = 2f * (xy + wz)
        m[2] = 2f * (xz - wy)
        m[3] = 0f

        m[4] = 2f * (xy - wz)
        m[5] = 1f - 2f * (xx + zz)
        m[6] = 2f * (yz + wx)
        m[7] = 0f

        m[8] = 2f * (xz + wy)
        m[9] = 2f * (yz - wx)
        m[10] = 1f - 2f * (xx + yy)
        m[11] = 0f

        m[12] = 0f
        m[13] = 0f
        m[14] = 0f
        m[15] = 1f
    }

    companion object {
        const val DEFAULT_CAM_DIST = 19.0f
        private const val TAN_HALF_FOV_Y = 0.3249197f // tan(18 deg) for fovY = 36 deg
        private const val FRAMING_DIST_SPEED = 7.5f   // linear units/s for dock/framing transitions
        private const val FRAMING_CENTER_SPEED = 0.24f // linear screen fraction/s
        private const val RESET_ACCEL_DEG_S2 = 900f
        private const val RESET_DECEL_DEG_S2 = 900f
        private const val RESET_MAX_SPEED_DEG_S = 520f
        // Snappier linear-accel face transition (~1.00s for 90°, ~1.15s for 120°, ~1.41s for 180°)
        private const val FACE_TRANS_ACCEL_DEG_S2 = 360f
        private const val FACE_TRANS_DECEL_DEG_S2 = 360f
        private const val FACE_TRANS_MAX_SPEED_DEG_S = 320f

        /**
         * Exact unit quaternion [x, y, z, w] orienting a Megaminx face so its
         * right-handed basis (uVec, vVec, normal) aligns with (+X, +Y, +Z).
         */
        internal fun quatForMegaminxScanFace(face: MegaminxFace): FloatArray {
            val right = face.uVec
            val up = face.vVec
            val normal = face.normal
            val r00 = right[0]; val r01 = right[1]; val r02 = right[2]
            val r10 = up[0]; val r11 = up[1]; val r12 = up[2]
            val r20 = normal[0]; val r21 = normal[1]; val r22 = normal[2]
            val trace = r00 + r11 + r22
            val raw = when {
                trace > 0f -> {
                    val s = sqrt(trace + 1f) * 2f
                    floatArrayOf((r21 - r12) / s, (r02 - r20) / s, (r10 - r01) / s, 0.25f * s)
                }
                r00 > r11 && r00 > r22 -> {
                    val s = sqrt(1f + r00 - r11 - r22) * 2f
                    floatArrayOf(0.25f * s, (r01 + r10) / s, (r02 + r20) / s, (r21 - r12) / s)
                }
                r11 > r22 -> {
                    val s = sqrt(1f + r11 - r00 - r22) * 2f
                    floatArrayOf((r01 + r10) / s, 0.25f * s, (r12 + r21) / s, (r02 - r20) / s)
                }
                else -> {
                    val s = sqrt(1f + r22 - r00 - r11) * 2f
                    floatArrayOf((r02 + r20) / s, (r12 + r21) / s, 0.25f * s, (r10 - r01) / s)
                }
            }
            val len = sqrt(raw[0] * raw[0] + raw[1] * raw[1] + raw[2] * raw[2] + raw[3] * raw[3]).coerceAtLeast(1e-6f)
            return floatArrayOf(raw[0] / len, raw[1] / len, raw[2] / len, raw[3] / len)
        }

        /**
         * Exact unit quaternion [x, y, z, w] orienting a Pyraminx face so its
         * (bottom-right - bottom-left, top - mid, outward normal) align with (+X, +Y, +Z).
         */
        internal fun quatForPyraminxScanFace(face: PyraminxFace): FloatArray {
            val (a, b, c) = PyraminxMeshBuilder.faceVertices(face)
            fun norm(vx: Float, vy: Float, vz: Float): FloatArray {
                val len = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-6f)
                return floatArrayOf(vx / len, vy / len, vz / len)
            }
            val right = norm(c[0] - b[0], c[1] - b[1], c[2] - b[2])
            val midX = (b[0] + c[0]) * 0.5f
            val midY = (b[1] + c[1]) * 0.5f
            val midZ = (b[2] + c[2]) * 0.5f
            val up = norm(a[0] - midX, a[1] - midY, a[2] - midZ)
            val normal = norm(
                right[1] * up[2] - right[2] * up[1],
                right[2] * up[0] - right[0] * up[2],
                right[0] * up[1] - right[1] * up[0]
            )
            // Rows of rotation matrix R are (right, up, normal)
            val r00 = right[0]; val r01 = right[1]; val r02 = right[2]
            val r10 = up[0]; val r11 = up[1]; val r12 = up[2]
            val r20 = normal[0]; val r21 = normal[1]; val r22 = normal[2]
            val trace = r00 + r11 + r22
            val raw = when {
                trace > 0f -> {
                    val s = sqrt(trace + 1f) * 2f
                    floatArrayOf((r21 - r12) / s, (r02 - r20) / s, (r10 - r01) / s, 0.25f * s)
                }
                r00 > r11 && r00 > r22 -> {
                    val s = sqrt(1f + r00 - r11 - r22) * 2f
                    floatArrayOf(0.25f * s, (r01 + r10) / s, (r02 + r20) / s, (r21 - r12) / s)
                }
                r11 > r22 -> {
                    val s = sqrt(1f + r11 - r00 - r22) * 2f
                    floatArrayOf((r01 + r10) / s, 0.25f * s, (r12 + r21) / s, (r02 - r20) / s)
                }
                else -> {
                    val s = sqrt(1f + r22 - r00 - r11) * 2f
                    floatArrayOf((r02 + r20) / s, (r12 + r21) / s, 0.25f * s, (r10 - r01) / s)
                }
            }
            val len = sqrt(raw[0] * raw[0] + raw[1] * raw[1] + raw[2] * raw[2] + raw[3] * raw[3]).coerceAtLeast(1e-6f)
            return floatArrayOf(raw[0] / len, raw[1] / len, raw[2] / len, raw[3] / len)
        }

        /**
         * Builds a strictly right-handed orthonormal column-major basis matrix whose local +Z axis
         * aligns with unit axis (nx, ny, nz) and whose local +Y points toward the camera-facing side
         * of the rotation ring (preventing singularity flips on vertical axes such as PyraminxAxis.U).
         */
        internal fun buildAxisArrowBasis(
            nx: Float,
            ny: Float,
            nz: Float,
            worldRotMatrix: FloatArray,
            outMatrix: FloatArray
        ) {
            // Camera direction (+Z in view space) expressed in puzzle model space is Row 2 of worldRotMatrix
            val camX = worldRotMatrix[2]
            val camY = worldRotMatrix[6]
            val camZ = worldRotMatrix[10]

            val dot = camX * nx + camY * ny + camZ * nz
            var ux = camX - dot * nx
            var uy = camY - dot * ny
            var uz = camZ - dot * nz
            var uLen = sqrt(ux * ux + uy * uy + uz * uz)

            if (uLen < 0.05f) {
                val fx = 0f
                val fy = if (abs(ny) < 0.9f) 1f else 0f
                val fz = if (abs(ny) < 0.9f) 0f else 1f
                val fDot = fx * nx + fy * ny + fz * nz
                ux = fx - fDot * nx
                uy = fy - fDot * ny
                uz = fz - fDot * nz
                uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-6f)
            }
            ux /= uLen
            uy /= uLen
            uz /= uLen

            // right = up x n -> guarantees right x up = n (det = +1)
            val rx = uy * nz - uz * ny
            val ry = uz * nx - ux * nz
            val rz = ux * ny - uy * nx

            outMatrix[0] = rx; outMatrix[1] = ry; outMatrix[2] = rz; outMatrix[3] = 0f
            outMatrix[4] = ux; outMatrix[5] = uy; outMatrix[6] = uz; outMatrix[7] = 0f
            outMatrix[8] = nx; outMatrix[9] = ny; outMatrix[10] = nz; outMatrix[11] = 0f
            outMatrix[12] = 0f; outMatrix[13] = 0f; outMatrix[14] = 0f; outMatrix[15] = 1f
        }
    }
}
