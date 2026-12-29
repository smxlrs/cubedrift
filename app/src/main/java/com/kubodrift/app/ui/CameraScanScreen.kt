package com.kubodrift.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.scanner.ColorClassifier
import com.kubodrift.app.scanner.LabColor
import com.kubodrift.app.scanner.YuvGridSampler
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import com.kubodrift.app.ui.theme.DarkCubePalette
import com.kubodrift.app.ui.theme.LocalCubePalette
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

@Composable
fun CameraScanScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (CubeFace) -> Unit,
    onCaptureFace: (CubeFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit = {}
) = CompositionLocalProvider(LocalCubePalette provides DarkCubePalette) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val accentCyan = CubeColors.AccentCyan
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val boxFraction = if (isTabletLandscape) 0.62f else 0.68f
    val boxCenterY = if (isTabletLandscape) 0.50f else 0.48f

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val n = uiState.cubeSize
    val faceCells = n * n
    val isCenterless = !CubeFace.hasFixedCenter(n)
    val centerLocal = CubeFace.centerLocalIndex(n)
    val scanOrder = remember(n) { CubeFace.scanOrderFor(n) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val latestLabRef = remember { AtomicReference<List<LabColor>?>(null) }
    var livePreviewColors by remember(n) { mutableStateOf<List<CubeColor>>(List(faceCells) { CubeColor.U }) }
    var flashTrigger by remember { mutableStateOf(false) }
    val flashAlpha by animateFloatAsState(
        targetValue = if (flashTrigger) 0.55f else 0f,
        animationSpec = tween(160),
        label = "ShutterFlash"
    )
    LaunchedEffect(flashTrigger) {
        if (flashTrigger) {
            delay(130L)
            flashTrigger = false
        }
    }

    // One-shot viewfinder entrance scale (runs ONLY once on screen open, never jumps on face switch)
    val enterScale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterScale.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
    }

    // Laser scan-line sweep (re-triggered smoothly after every face transition)
    var sweepTrigger by remember { mutableIntStateOf(0) }
    val enterSweep = remember { Animatable(0f) }
    LaunchedEffect(sweepTrigger) {
        enterSweep.snapTo(0f)
        enterSweep.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing)
        )
    }

    val activeFace = uiState.activeScanFace
    val transitionGlController = rememberCubeGlController()
    var isTransitioning by remember { mutableStateOf(false) }
    var showTransitionCube by remember { mutableStateOf(false) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var autoProgress by remember { mutableFloatStateOf(0f) }
    var wrongFaceWarning by remember { mutableStateOf<String?>(null) }
    val transitionCubeAlpha by animateFloatAsState(
        targetValue = if (showTransitionCube) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "FaceTransitionCubeAlpha"
    )

    LaunchedEffect(Unit) {
        transitionGlController.snapToScanFace(activeFace, centerless = isCenterless)
    }

    // Build live 3D cube preview reflecting already-scanned faces
    val transitionCubeState = remember(uiState.scannedFacePreviews, n) {
        var st = CubeState.solved(n)
        for ((face, previewColors) in uiState.scannedFacePreviews) {
            if (previewColors.size == faceCells) {
                st = st.withFace(face, face.toCanonicalGrid(previewColors, n))
            }
        }
        st
    }

    val unscannedMask = remember(uiState.scannedFacePreviews, isCenterless) {
        if (!isCenterless) {
            0
        } else {
            CubeFace.entries.fold(0) { acc, face ->
                if (!uiState.scannedFacePreviews.containsKey(face)) acc or (1 shl face.ordinal) else acc
            }
        }
    }

    fun triggerFaceTransition(fromFace: CubeFace, toFace: CubeFace, onSwitch: () -> Unit) {
        if (fromFace == toFace) {
            onSwitch()
            return
        }
        isTransitioning = true
        showTransitionCube = true
        onSwitch()
        transitionGlController.startFaceTransition(
            fromFace = fromFace,
            toFace = toFace,
            centerless = isCenterless,
            onFadeOutStart = {
                showTransitionCube = false
                sweepTrigger++
            },
            onFinished = {
                isTransitioning = false
                showTransitionCube = false
            }
        )
    }

    // Automatic stability detection loop (runs safely on main dispatcher, resets on face/transition change)
    LaunchedEffect(autoCaptureEnabled, activeFace, isTransitioning, hasPermission) {
        autoProgress = 0f
        wrongFaceWarning = null
        if (!autoCaptureEnabled || isTransitioning || !hasPermission) return@LaunchedEffect

        // Brief settle cooldown after face transition or toggle so the hand can steady the cube
        delay(450L)
        var anchorLab: List<LabColor>? = null
        var stableSinceMs = 0L
        val requiredHoldMs = 550L

        while (autoCaptureEnabled && !isTransitioning) {
            delay(33L)
            val sampled = latestLabRef.get() ?: continue
            if (sampled.size != faceCells) continue

            // On odd cubes (3x3 / 5x5), verify the fixed center sticker matches the expected face color before auto-capturing
            if (!isCenterless) {
                val centerLab = sampled[centerLocal]
                val detectedCenter = ColorClassifier.classifySingleSticker(centerLab)
                val expectedDist = centerLab.weightedDistance(activeFace.defaultCenter.referenceLab)
                val detectedDist = centerLab.weightedDistance(detectedCenter.referenceLab)
                if (detectedCenter != activeFace.defaultCenter && (expectedDist - detectedDist) > 8.0) {
                    wrongFaceWarning = strings.wrongFaceWarning(
                        strings.colorName(detectedCenter),
                        strings.colorName(activeFace.defaultCenter)
                    )
                    anchorLab = null
                    autoProgress = 0f
                    continue
                } else {
                    wrongFaceWarning = null
                }
            }

            val anchor = anchorLab
            if (anchor == null || anchor.size != sampled.size) {
                anchorLab = sampled
                stableSinceMs = android.os.SystemClock.uptimeMillis()
                autoProgress = 0f
                continue
            }

            var maxDeltaE = 0.0
            var sumDeltaE = 0.0
            for (i in sampled.indices) {
                val d = anchor[i].deltaE(sampled[i])
                if (d > maxDeltaE) maxDeltaE = d
                sumDeltaE += d
            }
            val avgDeltaE = sumDeltaE / sampled.size
            if (maxDeltaE < 5.5 && avgDeltaE < 3.5) {
                val heldMs = android.os.SystemClock.uptimeMillis() - stableSinceMs
                val p = (heldMs.toFloat() / requiredHoldMs.toFloat()).coerceIn(0f, 1f)
                autoProgress = p
                if (p >= 1f) {
                    if (uiState.autoCaptureHapticActive) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onPlayCaptureSound(true)
                    flashTrigger = true
                    autoProgress = 0f
                    wrongFaceWarning = null
                    val curIdx = scanOrder.indexOf(activeFace)
                    val nextForward = if (curIdx >= 0) {
                        scanOrder.drop(curIdx + 1).firstOrNull { !uiState.scannedFacesLab.containsKey(it) }
                    } else null
                    val willCompleteAll = (uiState.scannedFacesLab + (activeFace to sampled)).size == 6
                    when {
                        nextForward != null -> {
                            triggerFaceTransition(activeFace, nextForward) {
                                onCaptureFace(activeFace, sampled, true)
                            }
                        }
                        willCompleteAll -> {
                            onCaptureFace(activeFace, sampled, true)
                        }
                        else -> {
                            // Never wrap backwards to earlier unscanned faces in auto mode
                            onCaptureFace(activeFace, sampled, true)
                            autoCaptureEnabled = false
                        }
                    }
                    break
                }
            } else {
                anchorLab = sampled
                stableSinceMs = android.os.SystemClock.uptimeMillis()
                autoProgress = 0f
            }
        }
    }

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose {
            analysisExecutor.shutdown()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.BackgroundDeep)
            .onSizeChanged { viewSize = it }
    ) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                    cameraProviderFuture.addListener({
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { ia ->
                                ia.setAnalyzer(analysisExecutor) { image ->
                                    try {
                                        val w = viewSize.width.toFloat()
                                        val h = viewSize.height.toFloat()
                                        val sampled = YuvGridSampler.sampleFace(
                                            image = image,
                                            viewWidth = w,
                                            viewHeight = h,
                                            boxSizeFractionOfMinDim = boxFraction,
                                            boxCenterYFraction = boxCenterY,
                                            gridSize = n
                                        )
                                        if (sampled != null) {
                                            latestLabRef.set(sampled)
                                            livePreviewColors = sampled.map {
                                                ColorClassifier.classifySingleSticker(it, uiState.scanColorProfile)
                                            }
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                            }
                        try {
                            provider.unbindAll()
                            camera = provider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview,
                                analysis
                            )
                        } catch (_: Exception) {
                            // Gracefully ignore camera bind failure on emulators without camera
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Warm EGL14 TextureView kept paused (0% GPU) when idle for instant zero-lag transitions
            Cube3DView(
                state = transitionCubeState,
                animationRequest = null,
                controller = transitionGlController,
                onAnimationFinished = {},
                interactive = false,
                isActive = isTransitioning || transitionCubeAlpha > 0.01f,
                framingScale = 1.0f,
                verticalCenterFraction = boxCenterY,
                immediateFraming = true,
                unscannedFaceMask = unscannedMask,
                isLightMode = false,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = transitionCubeAlpha }
            )

            // Dimmed viewfinder + 3x3 grid + live color dots overlay
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sweep = enterSweep.value
                val frameScale = 0.94f + 0.06f * enterScale.value
                val boxSize = minOf(size.width, size.height) * boxFraction * frameScale
                val left = (size.width - boxSize) * 0.5f
                val top = size.height * boxCenterY - boxSize * 0.5f
                val corner = CornerRadius(24.dp.toPx(), 24.dp.toPx())

                val holePath = Path().apply {
                    addRoundRect(RoundRect(Rect(left, top, left + boxSize, top + boxSize), corner))
                }
                clipPath(holePath, clipOp = ClipOp.Difference) {
                    drawRect(Color(0xA6060910).copy(alpha = 0.65f * (1f - transitionCubeAlpha)))
                }

                // Glowing cyan activation scan line sweeping top -> bottom once on enter
                if (sweep in 0.02f..0.98f) {
                    val lineY = top + boxSize * sweep
                    val lineAlpha = (1f - kotlin.math.abs(sweep - 0.5f) * 1.8f).coerceIn(0f, 1f)
                    clipPath(holePath) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x5538BDF8).copy(alpha = 0.45f * lineAlpha),
                                    Color(0xCC38BDF8).copy(alpha = 0.85f * lineAlpha)
                                ),
                                startY = (lineY - 46.dp.toPx()).coerceAtLeast(top),
                                endY = lineY
                            ),
                            topLeft = Offset(left, (lineY - 46.dp.toPx()).coerceAtLeast(top)),
                            size = Size(boxSize, (lineY - (lineY - 46.dp.toPx()).coerceAtLeast(top)).coerceAtLeast(1f))
                        )
                        drawLine(
                            color = Color(0xFF7DD3FC).copy(alpha = lineAlpha),
                            start = Offset(left + 4.dp.toPx(), lineY),
                            end = Offset(left + boxSize - 4.dp.toPx(), lineY),
                            strokeWidth = 2.5.dp.toPx()
                        )
                    }
                }

                // Frame glow border
                drawRoundRect(
                    color = if (autoCaptureEnabled) accentCyan.copy(alpha = 0.35f) else accentCyan,
                    topLeft = Offset(left, top),
                    size = Size(boxSize, boxSize),
                    cornerRadius = corner,
                    style = Stroke(width = 2.5.dp.toPx())
                )

                // Auto-capture stability progress ring tracing the viewfinder rounded rect
                if (autoCaptureEnabled && autoProgress > 0.01f && transitionCubeAlpha < 0.2f) {
                    val pathMeasure = PathMeasure()
                    pathMeasure.setPath(holePath, false)
                    val totalLen = pathMeasure.length
                    if (totalLen > 0f) {
                        val progressPath = Path()
                        pathMeasure.getSegment(0f, totalLen * autoProgress.coerceIn(0f, 1f), progressPath, true)
                        drawPath(
                            path = progressPath,
                            color = accentCyan,
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }

                val cell = boxSize / n.toFloat()
                // Internal grid lines
                for (i in 1 until n) {
                    drawLine(
                        color = Color(0x88FFFFFF),
                        start = Offset(left + cell * i, top + 8.dp.toPx()),
                        end = Offset(left + cell * i, top + boxSize - 8.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color(0x88FFFFFF),
                        start = Offset(left + 8.dp.toPx(), top + cell * i),
                        end = Offset(left + boxSize - 8.dp.toPx(), top + cell * i),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Live detected color dots (hidden while 3D transition rotates); odd-cube center cell is pre-filled
                val dotsAlpha = (1f - transitionCubeAlpha * 1.4f).coerceIn(0f, 1f)
                val dotOuterR = when (n) {
                    7 -> 5.5f
                    6 -> 6.5f
                    5 -> 7.5f
                    4 -> 9.5f
                    else -> 12f
                }.dp.toPx()
                val dotInnerR = when (n) {
                    7 -> 4f
                    6 -> 4.7f
                    5 -> 5.5f
                    4 -> 7f
                    else -> 9f
                }.dp.toPx()
                if (dotsAlpha > 0.02f) {
                    for (r in 0 until n) {
                        for (c in 0 until n) {
                            val idx = r * n + c
                            val cx = left + (c + 0.5f) * cell
                            val cy = top + (r + 0.5f) * cell
                            if (!isCenterless && idx == centerLocal) {
                                val tileSize = when (n) {
                                    7 -> 15f
                                    5 -> 20f
                                    else -> 28f
                                }.dp.toPx()
                                val tileCorner = CornerRadius(
                                    (if (n >= 5) 4f else 7f).dp.toPx(),
                                    (if (n >= 5) 4f else 7f).dp.toPx()
                                )
                                val tileTopLeft = Offset(cx - tileSize * 0.5f, cy - tileSize * 0.5f)
                                val tileRectSize = Size(tileSize, tileSize)
                                drawRoundRect(
                                    color = activeFace.defaultCenter.composeColor.copy(alpha = dotsAlpha),
                                    topLeft = tileTopLeft,
                                    size = tileRectSize,
                                    cornerRadius = tileCorner
                                )
                                drawRoundRect(
                                    color = (if (activeFace.defaultCenter.useDarkContent) {
                                        Color(0xB30F172A)
                                    } else {
                                        Color(0xE6FFFFFF)
                                    }).let { it.copy(alpha = it.alpha * dotsAlpha) },
                                    topLeft = tileTopLeft,
                                    size = tileRectSize,
                                    cornerRadius = tileCorner,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                val innerSize = (if (n == 5) 12f else 18f).dp.toPx()
                                drawRoundRect(
                                    color = (if (activeFace.defaultCenter.useDarkContent) {
                                        Color(0x400F172A)
                                    } else {
                                        Color(0x55FFFFFF)
                                    }).let { it.copy(alpha = it.alpha * dotsAlpha) },
                                    topLeft = Offset(cx - innerSize * 0.5f, cy - innerSize * 0.5f),
                                    size = Size(innerSize, innerSize),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            } else {
                                val color = livePreviewColors.getOrNull(idx) ?: CubeColor.U
                                drawCircle(
                                    color = Color(0x88000000).copy(alpha = 0.53f * dotsAlpha),
                                    radius = dotOuterR,
                                    center = Offset(cx, cy)
                                )
                                drawCircle(
                                    color = color.composeColor.copy(alpha = dotsAlpha),
                                    radius = dotInnerR,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }
                }
            }

            if (flashAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = flashAlpha))
                )
            }

            // Top-edge orientation alignment badge right above the 3x3 viewfinder
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val boxSize = minOf(maxWidth, maxHeight) * boxFraction
                val boxTop = maxHeight * boxCenterY - boxSize * 0.5f
                val topBadgeBorderColor = if (isCenterless) {
                    CubeColors.AccentCyan.copy(alpha = 0.7f)
                } else {
                    activeFace.topNeighbor.composeColor.copy(alpha = 0.7f)
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = (boxTop - 36.dp).coerceAtLeast(if (isTabletLandscape) 20.dp else 148.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, topBadgeBorderColor, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "▲",
                        fontSize = 10.sp,
                        color = if (isCenterless) CubeColors.AccentCyan else activeFace.topNeighbor.composeColor
                    )
                    if (!isCenterless) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(activeFace.topNeighbor.composeColor)
                                .border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isCenterless) {
                            strings.topBadgeCenterless(activeFace)
                        } else {
                            strings.topTowardColor(strings.colorName(activeFace.topNeighbor))
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextPrimary
                    )
                }

                // Wrong-face warning pill directly beneath the viewfinder square
                AnimatedVisibility(
                    visible = wrongFaceWarning != null && !isTransitioning,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = boxTop + boxSize + 14.dp, start = 24.dp, end = 24.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xD93B1D0A))
                            .border(1.dp, Color(0xAAF59E0B), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = wrongFaceWarning.orEmpty(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFFDE68A),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Permission missing card
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0x2238BDF8)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = CubeColors.AccentCyan,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.scanPermTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = CubeColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = strings.scanPermBody,
                    fontSize = 13.sp,
                    color = CubeColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        )
                        .clickable { permissionLauncher.launch(Manifest.permission.CAMERA) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = strings.grantCamera,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = strings.switchToManual,
                    fontSize = 13.sp,
                    color = CubeColors.AccentCyan,
                    modifier = Modifier
                        .clickable(onClick = onOpenManualEdit)
                        .padding(8.dp)
                )
            }
        }

        // Reusable guidance card, auto-capture toggle, face strip/grid, and capture button
        val guidanceCard: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CubeColors.SurfaceGlass)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCenterless) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeFace.centerlessStepNumber().toString(),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(activeFace.defaultCenter.composeColor)
                            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(9.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeFace.shortCode,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = if (activeFace.defaultCenter.useDarkContent) {
                                Color(0xFF0F172A)
                            } else Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCenterless) {
                            strings.currentScanCenterless(activeFace.centerlessStepNumber(), uiState.scannedFacesLab.size)
                        } else {
                            strings.currentScan3x3(
                                strings.faceLabel(activeFace),
                                strings.colorName(activeFace.defaultCenter),
                                uiState.scannedFacesLab.size
                            )
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextPrimary
                    )
                    Text(
                        text = strings.scanHint(activeFace, n),
                        fontSize = 12.sp,
                        color = CubeColors.TextSecondary
                    )
                }
            }
        }

        val autoCaptureToggle: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            if (autoCaptureEnabled) {
                                Brush.horizontalGradient(
                                    listOf(Color(0x5538BDF8), Color(0x556366F1))
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(CubeColors.SurfaceGlass, CubeColors.SurfaceGlass)
                                )
                            }
                        )
                        .border(
                            width = 1.dp,
                            color = if (autoCaptureEnabled) CubeColors.AccentCyan else CubeColors.BorderHairline,
                            shape = RoundedCornerShape(17.dp)
                        )
                        .clickable {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            autoCaptureEnabled = !autoCaptureEnabled
                            autoProgress = 0f
                            wrongFaceWarning = null
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (autoCaptureEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.AutoMode,
                        contentDescription = strings.autoCapture,
                        tint = if (autoCaptureEnabled) Color(0xFF7DD3FC) else CubeColors.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (autoCaptureEnabled) strings.autoCapturing else strings.autoCapture,
                        fontSize = 12.sp,
                        fontWeight = if (autoCaptureEnabled) FontWeight.Bold else FontWeight.Medium,
                        color = if (autoCaptureEnabled) Color.White else CubeColors.TextPrimary
                    )
                }
            }
        }

        val faceThumbItem: @Composable (CubeFace) -> Unit = { face ->
            val preview = uiState.scannedFacePreviews[face]
            val isSelected = face == activeFace
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = if (isSelected) 1.5.dp else 0.dp,
                        color = if (isSelected) CubeColors.AccentCyan else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        if (!isTransitioning) {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            autoProgress = 0f
                            wrongFaceWarning = null
                            triggerFaceTransition(activeFace, face) {
                                onSelectFace(face)
                            }
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                MiniFacePreview(face = face, size = n, colors = preview)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isCenterless) {
                        strings.faceThumbCenterless(face.centerlessStepNumber())
                    } else {
                        strings.colorName(face.defaultCenter)
                    },
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (preview != null) CubeColors.AccentEmerald else CubeColors.TextSecondary
                )
            }
        }

        val captureButton: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (autoCaptureEnabled) {
                            Brush.horizontalGradient(
                                listOf(Color(0xFF1E293B), Color(0xFF1E293B))
                            )
                        } else {
                            Brush.horizontalGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        }
                    )
                    .border(
                        width = if (autoCaptureEnabled) 1.dp else 0.dp,
                        color = if (autoCaptureEnabled) Color(0x2894A3B8) else Color.Transparent,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable(enabled = !autoCaptureEnabled) {
                        if (isTransitioning) return@clickable
                        val sampled = latestLabRef.get() ?: return@clickable
                        if (uiState.manualCaptureHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onPlayCaptureSound(false)
                        flashTrigger = true
                        val nextUnscanned = scanOrder.firstOrNull {
                            it != activeFace && !uiState.scannedFacesLab.containsKey(it)
                        }
                        if (nextUnscanned != null) {
                            triggerFaceTransition(activeFace, nextUnscanned) {
                                onCaptureFace(activeFace, sampled, false)
                            }
                        } else {
                            onCaptureFace(activeFace, sampled, false)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isCenterless) {
                        strings.captureFaceCenterless(activeFace.centerlessStepNumber())
                    } else {
                        strings.captureFace3x3(
                            strings.faceLabel(activeFace),
                            strings.colorName(activeFace.defaultCenter)
                        )
                    },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoCaptureEnabled) CubeColors.TextMuted else Color.White
                )
            }
        }

        // Top HUD overlay
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InteractiveCircleButton(
                    icon = Icons.Rounded.ArrowBackIosNew,
                    contentDescription = strings.back,
                    size = 40.dp,
                    iconSize = 16.dp,
                    clickEffect = IconClickEffect.NUDGE_LEFT,
                    onClick = {
                        if (uiState.uiHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onBack()
                    }
                )
                Spacer(modifier = Modifier.weight(1f))
                if (hasPermission) {
                    InteractiveCircleButton(
                        icon = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = strings.torch,
                        size = 40.dp,
                        iconSize = 20.dp,
                        isActive = torchOn,
                        tint = if (torchOn) CubeColors.AccentAmber else CubeColors.TextPrimary,
                        activeAccentColor = CubeColors.AccentAmber,
                        clickEffect = IconClickEffect.POP_BOUNCE,
                        onClick = {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            torchOn = !torchOn
                            camera?.cameraControl?.enableTorch(torchOn)
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                InteractiveCircleButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = strings.manualInput,
                    size = 40.dp,
                    iconSize = 18.dp,
                    clickEffect = IconClickEffect.POP_BOUNCE,
                    onClick = {
                        if (uiState.uiHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onOpenManualEdit()
                    }
                )
            }

            if (!isTabletLandscape) {
                Spacer(modifier = Modifier.height(10.dp))
                guidanceCard()
            }
        }

        if (isTabletLandscape && hasPermission) {
            // Unobstructed right-side frosted HUD column on tablets
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(top = 60.dp, end = 20.dp, bottom = 16.dp)
                    .width(268.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                guidanceCard()
                autoCaptureToggle()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (chunk in scanOrder.chunked(3)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            for (face in chunk) faceThumbItem(face)
                        }
                    }
                }
                captureButton()
            }
        } else if (hasPermission) {
            // Phone portrait bottom 6-face progress strip + capture button
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                autoCaptureToggle()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (face in scanOrder) faceThumbItem(face)
                }
                captureButton()
            }
        }
    }
}

@Composable
private fun MiniFacePreview(face: CubeFace, size: Int, colors: List<CubeColor>?) {
    val tileDp = when (size) {
        2 -> 14.dp
        4 -> 6.5.dp
        5 -> 5.dp
        6 -> 3.8.dp
        7 -> 3.2.dp
        else -> 9.dp
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
            for (r in 0 until size) {
                Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    for (c in 0 until size) {
                        val idx = r * size + c
                        val tileColor = when {
                            colors != null && colors.size == size * size -> colors[idx].composeColor
                            CubeFace.hasFixedCenter(size) && idx == CubeFace.centerLocalIndex(size) -> face.defaultCenter.composeColor
                            else -> Color(0x3394A3B8)
                        }
                        Box(
                            modifier = Modifier
                                .size(tileDp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(tileColor)
                        )
                    }
                }
            }
        }
    }
}
