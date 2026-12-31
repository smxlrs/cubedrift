package com.kubodrift.app.gl

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.square1.Square1State
import kotlin.math.PI
import kotlin.math.atan2

class CubeGlController(val renderer: CubeRenderer) {
    fun resetCamera() {
        renderer.resetCamera()
    }

    fun ackHandTwistCommit() {
        renderer.ackHandTwistCommit()
    }

    fun flashShapeModSlot(slot: Int) {
        renderer.flashShapeModSlot(slot)
    }

    fun flashSquare1Slot(isTop: Boolean, slotStart: Int = -1) {
        renderer.flashSquare1Slot(isTop, slotStart)
    }

    fun startScanDive(
        targetFace: CubeFace = CubeFace.U,
        centerless: Boolean = false,
        onFinished: () -> Unit
    ) {
        renderer.startScanDive(targetFace, centerless, onFinished)
    }

    fun snapToScanFace(face: CubeFace, centerless: Boolean = false) {
        renderer.snapToScanFace(face, centerless)
    }

    fun startFaceTransition(
        fromFace: CubeFace,
        toFace: CubeFace,
        centerless: Boolean = false,
        onFadeOutStart: () -> Unit = {},
        onFinished: () -> Unit
    ) {
        renderer.startFaceTransition(fromFace, toFace, centerless, onFadeOutStart, onFinished)
    }

    fun startPyraminxScanDive(
        targetFace: PyraminxFace = PyraminxFace.F,
        onFinished: () -> Unit
    ) {
        renderer.startPyraminxScanDive(targetFace, onFinished)
    }

    fun snapToPyraminxScanFace(face: PyraminxFace) {
        renderer.snapToPyraminxScanFace(face)
    }

    fun startPyraminxFaceTransition(
        fromFace: PyraminxFace,
        toFace: PyraminxFace,
        onFadeOutStart: () -> Unit = {},
        onFinished: () -> Unit
    ) {
        renderer.startPyraminxFaceTransition(fromFace, toFace, onFadeOutStart, onFinished)
    }

    fun startMegaminxScanDive(
        targetFace: MegaminxFace = MegaminxFace.U,
        onFinished: () -> Unit
    ) {
        renderer.startMegaminxScanDive(targetFace, onFinished)
    }

    fun snapToMegaminxScanFace(face: MegaminxFace) {
        renderer.snapToMegaminxScanFace(face)
    }

    fun startMegaminxFaceTransition(
        fromFace: MegaminxFace,
        toFace: MegaminxFace,
        onFadeOutStart: () -> Unit = {},
        onFinished: () -> Unit
    ) {
        renderer.startMegaminxFaceTransition(fromFace, toFace, onFadeOutStart, onFinished)
    }
}

@Composable
fun rememberCubeGlController(): CubeGlController = remember {
    CubeGlController(CubeRenderer())
}

@Composable
fun Cube3DView(
    state: CubeState,
    animationRequest: MoveAnimationRequest?,
    controller: CubeGlController,
    onAnimationFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
    moveQueueRequest: MoveQueueRequest? = null,
    onMoveQueueFinished: (Long) -> Unit = {},
    interactive: Boolean = true,
    isActive: Boolean = true,
    framingScale: Float = 1.18f,
    verticalCenterFraction: Float = 0.44f,
    horizontalCenterFraction: Float = 0.50f,
    immediateFraming: Boolean = false,
    unscannedFaceMask: Int = 0,
    isLightMode: Boolean = false,
    topFaceYellow: Boolean = false,
    isPyraminx: Boolean = false,
    pyraminxState: PyraminxState = PyraminxState.SOLVED,
    pyraminxAnimationRequest: PyraminxMoveAnimationRequest? = null,
    pyraminxMoveQueueRequest: PyraminxMoveQueueRequest? = null,
    isSkewb: Boolean = false,
    skewbState: SkewbState = SkewbState.SOLVED,
    skewbAnimationRequest: SkewbMoveAnimationRequest? = null,
    skewbMoveQueueRequest: SkewbMoveQueueRequest? = null,
    isMegaminx: Boolean = false,
    megaminxState: MegaminxState = MegaminxState.SOLVED,
    megaminxAnimationRequest: MegaminxMoveAnimationRequest? = null,
    megaminxMoveQueueRequest: MegaminxMoveQueueRequest? = null,
    isSquare1: Boolean = false,
    square1State: Square1State = Square1State.SOLVED,
    square1AnimationRequest: Square1MoveAnimationRequest? = null,
    square1MoveQueueRequest: Square1MoveQueueRequest? = null,
    isMirrorCube: Boolean = false,
    isMastermorphix: Boolean = false,
    shapeModState: SuperCube3x3State = SuperCube3x3State.SOLVED,
    shapeModAnimationRequest: ShapeModMoveAnimationRequest? = null,
    shapeModMoveQueueRequest: ShapeModMoveQueueRequest? = null,
    mirrorThicknessPreviewGrid: List<CubeColor?>? = null,
    square1PartialPreview: Square1PartialPreview? = null,
    handTwistEnabled: Boolean = false,
    onHandTwistCommitted: (HandTwistCommit) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Seed light mode before EGL thread can render frame 1 (prevents dark->light flash)
    controller.renderer.setLightMode(isLightMode)

    val textureView = remember {
        CubeTextureView(context, controller.renderer, interactive)
    }

    DisposableEffect(lifecycleOwner, textureView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> textureView.setLifecycleActive(true)
                Lifecycle.Event.ON_PAUSE -> textureView.setLifecycleActive(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            textureView.shutdown()
        }
    }

    AndroidView(
        factory = { textureView },
        modifier = modifier,
        update = { view ->
            view.setInteractive(interactive)
            view.setHandTwistEnabled(handTwistEnabled)
            view.setActive(isActive)
            controller.renderer.setUnscannedFaceMask(unscannedFaceMask)
            controller.renderer.setLightMode(isLightMode)
            controller.renderer.setTopFaceYellow(topFaceYellow)
            controller.renderer.setRenderModePyraminx(isPyraminx)
            controller.renderer.setRenderModeSkewb(isSkewb)
            controller.renderer.setRenderModeMegaminx(isMegaminx)
            controller.renderer.setRenderModeSquare1(isSquare1)
            controller.renderer.setRenderModeMirror(isMirrorCube)
            controller.renderer.setRenderModeMastermorphix(isMastermorphix)
            controller.renderer.setMirrorThicknessPreviewGrid(mirrorThicknessPreviewGrid)
            controller.renderer.setSquare1PartialPreview(square1PartialPreview)
            controller.renderer.setFraming(
                scaleMultiplier = framingScale,
                centerYFraction = verticalCenterFraction,
                centerXFraction = horizontalCenterFraction,
                immediate = immediateFraming
            )
            controller.renderer.onAnimationFinished = onAnimationFinished
            controller.renderer.onMoveQueueFinished = onMoveQueueFinished
            controller.renderer.onHandTwistCommitted = onHandTwistCommitted
            when {
                isMirrorCube || isMastermorphix -> when {
                    shapeModMoveQueueRequest != null -> controller.renderer.submitShapeModMoveQueue(shapeModMoveQueueRequest)
                    shapeModAnimationRequest != null -> controller.renderer.submitShapeModAnimation(shapeModAnimationRequest)
                    else -> {
                        controller.renderer.submitShapeModMoveQueue(null)
                        controller.renderer.setShapeModStaticState(shapeModState)
                    }
                }
                isSquare1 -> when {
                    square1MoveQueueRequest != null -> controller.renderer.submitSquare1MoveQueue(square1MoveQueueRequest)
                    square1AnimationRequest != null -> controller.renderer.submitSquare1Animation(square1AnimationRequest)
                    else -> {
                        controller.renderer.submitSquare1MoveQueue(null)
                        controller.renderer.setSquare1StaticState(square1State)
                    }
                }
                isMegaminx -> when {
                    megaminxMoveQueueRequest != null -> controller.renderer.submitMegaminxMoveQueue(megaminxMoveQueueRequest)
                    megaminxAnimationRequest != null -> controller.renderer.submitMegaminxAnimation(megaminxAnimationRequest)
                    else -> {
                        controller.renderer.submitMegaminxMoveQueue(null)
                        controller.renderer.setMegaminxStaticState(megaminxState)
                    }
                }
                isPyraminx -> when {
                    pyraminxMoveQueueRequest != null -> controller.renderer.submitPyraminxMoveQueue(pyraminxMoveQueueRequest)
                    pyraminxAnimationRequest != null -> controller.renderer.submitPyraminxAnimation(pyraminxAnimationRequest)
                    else -> {
                        controller.renderer.submitPyraminxMoveQueue(null)
                        controller.renderer.setPyraminxStaticState(pyraminxState)
                    }
                }
                isSkewb -> when {
                    skewbMoveQueueRequest != null -> controller.renderer.submitSkewbMoveQueue(skewbMoveQueueRequest)
                    skewbAnimationRequest != null -> controller.renderer.submitSkewbAnimation(skewbAnimationRequest)
                    else -> {
                        controller.renderer.submitSkewbMoveQueue(null)
                        controller.renderer.setSkewbStaticState(skewbState)
                    }
                }
                else -> when {
                    moveQueueRequest != null -> controller.renderer.submitMoveQueue(moveQueueRequest)
                    animationRequest != null -> controller.renderer.submitAnimation(animationRequest)
                    else -> {
                        controller.renderer.submitMoveQueue(null)
                        controller.renderer.setStaticState(state)
                    }
                }
            }
        }
    )
}

/**
 * Hardware-composited opaque TextureView backed by a Choreographer VSync-driven EGL14 render thread.
 * Locks cleanly to native 120Hz (no eglSwapInterval(1) double-sync cap), supports 1:1 viewport-scaled
 * touch dragging, and sleeps completely (0% GPU/CPU) when paused or hidden.
 */
@SuppressLint("ViewConstructor")
private class CubeTextureView(
    context: Context,
    private val cubeRenderer: CubeRenderer,
    private var interactive: Boolean
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: EglRenderThread? = null
    private var lastX = 0f
    private var lastY = 0f
    private var isTwoFingerTwist = false
    private var lastTwistAngleRad = 0f
    private var handTwistEnabled = false
    private var handTwistCapturing = false
    private var lifecycleActive = true
    private var desiredActive = true
    private val mainHandler = Handler(Looper.getMainLooper())
    private var vsyncRunning = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!vsyncRunning) return
            renderThread?.requestFrame()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private fun degPerPx(): Float {
        val minDim = minOf(width, height).coerceAtLeast(300)
        // ~180° turn across 88% of viewport width feels tightly glued 1:1 to your finger
        return 180f / (minDim * 0.88f)
    }

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (!interactive) return false
                cubeRenderer.resetCamera()
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (!interactive || handTwistCapturing || cubeRenderer.isHandTwistActive()) return false
                val s = degPerPx() * 0.22f
                cubeRenderer.fling(velocityX * s, velocityY * s)
                return true
            }
        }
    )

    init {
        isOpaque = true
        alpha = 0f
        surfaceTextureListener = this
    }

    fun setInteractive(enabled: Boolean) {
        interactive = enabled
    }

    fun setHandTwistEnabled(enabled: Boolean) {
        if (handTwistEnabled != enabled) {
            handTwistEnabled = enabled
            if (!enabled && handTwistCapturing) {
                cubeRenderer.endHandTwist(cancelled = true)
                handTwistCapturing = false
            }
        }
    }

    fun setActive(active: Boolean) {
        desiredActive = active
        syncRunState()
    }

    fun setLifecycleActive(active: Boolean) {
        lifecycleActive = active
        syncRunState()
    }

    private fun syncRunState() {
        val shouldRun = lifecycleActive && desiredActive && renderThread != null
        renderThread?.setPaused(!shouldRun)
        mainHandler.post {
            if (shouldRun && !vsyncRunning) {
                vsyncRunning = true
                Choreographer.getInstance().postFrameCallback(frameCallback)
            } else if (!shouldRun && vsyncRunning) {
                vsyncRunning = false
                Choreographer.getInstance().removeFrameCallback(frameCallback)
            }
        }
    }

    fun shutdown() {
        vsyncRunning = false
        mainHandler.post {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
        }
        renderThread?.requestExitAsync(releaseTextureOnExit = false)
        renderThread = null
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.requestExitAsync(releaseTextureOnExit = false)
        alpha = 0f
        lateinit var thread: EglRenderThread
        thread = EglRenderThread(cubeRenderer, surface, width, height) {
            mainHandler.post {
                if (renderThread === thread) {
                    alpha = 1f
                }
            }
        }
        thread.start()
        renderThread = thread
        syncRunState()
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        renderThread?.updateSize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        alpha = 0f
        vsyncRunning = false
        mainHandler.post {
            Choreographer.getInstance().removeFrameCallback(frameCallback)
        }
        val thread = renderThread
        renderThread = null
        return if (thread != null) {
            thread.requestExitAsync(releaseTextureOnExit = true)
            false
        } else {
            true
        }
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        if (!isTwoFingerTwist && event.pointerCount == 1) {
            gestureDetector.onTouchEvent(event)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cubeRenderer.stopFling()
                isTwoFingerTwist = false
                lastX = event.x
                lastY = event.y
                handTwistCapturing = handTwistEnabled &&
                    cubeRenderer.beginHandTwist(event.x, event.y, resources.displayMetrics.density)
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount == 2) {
                    if (handTwistCapturing) {
                        cubeRenderer.endHandTwist(cancelled = true)
                        handTwistCapturing = false
                    }
                    cubeRenderer.stopFling()
                    isTwoFingerTwist = true
                    lastTwistAngleRad = atan2(
                        event.getY(1) - event.getY(0),
                        event.getX(1) - event.getX(0)
                    )
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    val curAngle = atan2(
                        event.getY(1) - event.getY(0),
                        event.getX(1) - event.getX(0)
                    )
                    var deltaRad = curAngle - lastTwistAngleRad
                    while (deltaRad > PI.toFloat()) deltaRad -= (2f * PI.toFloat())
                    while (deltaRad < -PI.toFloat()) deltaRad += (2f * PI.toFloat())
                    lastTwistAngleRad = curAngle
                    val deltaDeg = deltaRad * (180f / PI.toFloat())
                    // Negate so CW twist on screen rolls the cube CW around screen +Z
                    cubeRenderer.rollBy(-deltaDeg)
                } else if (!isTwoFingerTwist) {
                    if (handTwistCapturing) {
                        val status = cubeRenderer.updateHandTwist(event.x, event.y, resources.displayMetrics.density)
                        if (status == 0) {
                            handTwistCapturing = false
                            val dx = event.x - lastX
                            val dy = event.y - lastY
                            lastX = event.x
                            lastY = event.y
                            val s = degPerPx()
                            cubeRenderer.rotateBy(dx * s, dy * s)
                        }
                    } else {
                        val dx = event.x - lastX
                        val dy = event.y - lastY
                        lastX = event.x
                        lastY = event.y
                        val s = degPerPx()
                        cubeRenderer.rotateBy(dx * s, dy * s)
                    }
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                if (event.pointerCount == 2) {
                    val remainingIdx = if (event.actionIndex == 0) 1 else 0
                    lastX = event.getX(remainingIdx)
                    lastY = event.getY(remainingIdx)
                    isTwoFingerTwist = false
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (handTwistCapturing) {
                    cubeRenderer.endHandTwist(cancelled = event.actionMasked == MotionEvent.ACTION_CANCEL)
                    handTwistCapturing = false
                }
                isTwoFingerTwist = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}

private class EglRenderThread(
    private val renderer: CubeRenderer,
    private val surfaceTexture: SurfaceTexture,
    initialWidth: Int,
    initialHeight: Int,
    private val onFirstFrameRendered: () -> Unit
) : Thread("CubeEglThread") {

    private val lock = Object()
    private var paused = true
    private var exiting = false
    private var frameRequested = true
    private var sizeChanged = true
    private var width = initialWidth
    private var height = initialHeight

    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var windowSurface: Surface? = null
    private var releaseTextureOnExit = false

    fun setPaused(pause: Boolean) {
        synchronized(lock) {
            paused = pause
            if (!pause) frameRequested = true
            lock.notifyAll()
        }
    }

    fun requestFrame() {
        synchronized(lock) {
            frameRequested = true
            lock.notifyAll()
        }
    }

    fun updateSize(newWidth: Int, newHeight: Int) {
        synchronized(lock) {
            width = newWidth
            height = newHeight
            sizeChanged = true
            frameRequested = true
            lock.notifyAll()
        }
    }

    /** Signals the GL thread to exit asynchronously without ever blocking the Main Thread. */
    fun requestExitAsync(releaseTextureOnExit: Boolean) {
        synchronized(lock) {
            if (releaseTextureOnExit) {
                this.releaseTextureOnExit = true
            }
            exiting = true
            lock.notifyAll()
        }
    }

    override fun run() {
        if (!initEgl()) {
            releaseEgl()
            return
        }
        try {
            renderer.onSurfaceCreated(null, null)
            var firstFrameNotified = false
            while (true) {
                var w: Int
                var h: Int
                var doResize: Boolean
                synchronized(lock) {
                    while ((paused || !frameRequested) && !exiting) {
                        try {
                            lock.wait()
                        } catch (_: InterruptedException) {
                            return
                        }
                    }
                    if (exiting) return
                    frameRequested = false
                    w = width
                    h = height
                    doResize = sizeChanged
                    sizeChanged = false
                }

                if (doResize && w > 0 && h > 0) {
                    renderer.onSurfaceChanged(null, w, h)
                }

                renderer.onDrawFrame(null)
                EGL14.eglSwapBuffers(eglDisplay, eglSurface)
                if (!firstFrameNotified) {
                    firstFrameNotified = true
                    onFirstFrameRendered()
                }
            }
        } finally {
            releaseEgl()
        }
    }

    private fun initEgl(): Boolean {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (eglDisplay === EGL14.EGL_NO_DISPLAY) return false

        val version = IntArray(2)
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

        val configAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_STENCIL_SIZE, 0,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] <= 0 || configs[0] == null
        ) {
            return false
        }
        val config = configs[0]!!

        val contextAttribs = intArrayOf(
            EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
            EGL14.EGL_NONE
        )
        eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
        if (eglContext === EGL14.EGL_NO_CONTEXT) return false

        val surface = Surface(surfaceTexture)
        windowSurface = surface
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            surface.setFrameRate(
                120f,
                Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                Surface.CHANGE_FRAME_RATE_ALWAYS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            surface.setFrameRate(120f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
        }

        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surface, surfaceAttribs, 0)
        if (eglSurface === EGL14.EGL_NO_SURFACE) return false

        if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false
        // Disable EGL swap interval so Choreographer hardware VSync drives smooth native 120Hz
        EGL14.eglSwapInterval(eglDisplay, 0)
        return true
    }

    private fun releaseEgl() {
        if (eglDisplay !== EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(
                eglDisplay,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_SURFACE,
                EGL14.EGL_NO_CONTEXT
            )
            if (eglSurface !== EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, eglSurface)
                eglSurface = EGL14.EGL_NO_SURFACE
            }
            if (eglContext !== EGL14.EGL_NO_CONTEXT) {
                EGL14.eglDestroyContext(eglDisplay, eglContext)
                eglContext = EGL14.EGL_NO_CONTEXT
            }
            EGL14.eglTerminate(eglDisplay)
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
        windowSurface?.release()
        windowSurface = null
        val shouldReleaseTex = synchronized(lock) { releaseTextureOnExit }
        if (shouldReleaseTex) {
            try {
                surfaceTexture.release()
            } catch (_: Exception) {
                // Already released
            }
        }
    }
}
