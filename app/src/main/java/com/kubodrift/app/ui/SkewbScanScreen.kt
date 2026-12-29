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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.scanner.ColorClassifier
import com.kubodrift.app.scanner.LabColor
import com.kubodrift.app.scanner.YuvGridSampler
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import com.kubodrift.app.ui.theme.DarkCubePalette
import com.kubodrift.app.ui.theme.LocalCubePalette
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

@Composable
fun SkewbScanScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (CubeFace) -> Unit,
    onCaptureFace: (CubeFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    CompositionLocalProvider(LocalCubePalette provides DarkCubePalette) {
        SkewbScanScreenContent(uiState, onBack, onOpenManualEdit, onSelectFace, onCaptureFace, onPlayCaptureSound)
    }
}

@Composable
private fun SkewbScanScreenContent(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (CubeFace) -> Unit,
    onCaptureFace: (CubeFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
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
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) { if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA) }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val latestLabRef = remember { AtomicReference<List<LabColor>?>(null) }
    var livePreviewColors by remember { mutableStateOf(List(5) { CubeColor.U }) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var autoProgress by remember { mutableFloatStateOf(0f) }
    var flashTrigger by remember { mutableStateOf(false) }
    val flashAlpha by animateFloatAsState(if (flashTrigger) 0.55f else 0f, tween(160), label = "SkewbFlash")
    LaunchedEffect(flashTrigger) {
        if (flashTrigger) { delay(130L); flashTrigger = false }
    }

    val enterScale = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enterScale.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }

    var sweepTrigger by remember { mutableIntStateOf(0) }
    val enterSweep = remember { Animatable(0f) }
    LaunchedEffect(sweepTrigger) {
        enterSweep.snapTo(0f)
        enterSweep.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
    }

    val activeFace = uiState.skewbActiveScanFace
    val scanOrder = SkewbState.SCAN_ORDER
    val transitionGlController = rememberCubeGlController()
    var isTransitioning by remember { mutableStateOf(false) }
    var showTransitionCube by remember { mutableStateOf(false) }
    val transitionCubeAlpha by animateFloatAsState(
        targetValue = if (showTransitionCube) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "SkewbFaceTransitionAlpha"
    )

    LaunchedEffect(Unit) {
        transitionGlController.snapToScanFace(activeFace, centerless = true)
    }

    val transitionSkewbState = remember(uiState.skewbScannedFacePreviews) {
        var st = SkewbState.SOLVED
        for ((face, previewColors) in uiState.skewbScannedFacePreviews) {
            if (previewColors.size == 5) {
                st = st.withFace(face, previewColors)
            }
        }
        st
    }

    val unscannedMask = remember(uiState.skewbScannedFacePreviews) {
        CubeFace.entries.fold(0) { acc, face ->
            if (!uiState.skewbScannedFacePreviews.containsKey(face)) acc or (1 shl face.ordinal) else acc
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
            centerless = true,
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

    LaunchedEffect(autoCaptureEnabled, activeFace, isTransitioning, hasPermission) {
        autoProgress = 0f
        if (!autoCaptureEnabled || isTransitioning || !hasPermission) return@LaunchedEffect
        delay(450L)
        var anchorLab: List<LabColor>? = null
        var stableSinceMs = 0L
        val requiredHoldMs = 550L
        while (autoCaptureEnabled && !isTransitioning) {
            delay(33L)
            val sampled = latestLabRef.get() ?: continue
            if (sampled.size != 5) continue
            val anchor = anchorLab
            if (anchor == null || anchor.size != 5) {
                anchorLab = sampled
                stableSinceMs = android.os.SystemClock.uptimeMillis()
                autoProgress = 0f
                continue
            }
            var maxD = 0.0
            var sumD = 0.0
            for (i in 0 until 5) {
                val d = anchor[i].deltaE(sampled[i])
                if (d > maxD) maxD = d
                sumD += d
            }
            if (maxD < 5.5 && sumD / 5.0 < 3.5) {
                val p = ((android.os.SystemClock.uptimeMillis() - stableSinceMs).toFloat() / requiredHoldMs).coerceIn(0f, 1f)
                autoProgress = p
                if (p >= 1f) {
                    if (uiState.autoCaptureHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onPlayCaptureSound(true)
                    flashTrigger = true
                    autoProgress = 0f
                    val curIdx = scanOrder.indexOf(activeFace)
                    val nextFwd = if (curIdx >= 0) {
                        scanOrder.drop(curIdx + 1).firstOrNull { !uiState.skewbScannedFacesLab.containsKey(it) }
                    } else null
                    val willComplete = (uiState.skewbScannedFacesLab + (activeFace to sampled)).size == 6
                    when {
                        nextFwd != null -> {
                            triggerFaceTransition(activeFace, nextFwd) {
                                onCaptureFace(activeFace, sampled, true)
                            }
                        }
                        willComplete -> onCaptureFace(activeFace, sampled, true)
                        else -> {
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
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    Box(modifier = Modifier.fillMaxSize().background(CubeColors.BackgroundDeep).onSizeChanged { viewSize = it }) {
        if (hasPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                        val analysis = ImageAnalysis.Builder()
                            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { ia ->
                                ia.setAnalyzer(analysisExecutor) { image ->
                                    try {
                                        val sampled = YuvGridSampler.sampleSkewbFace(
                                            image = image,
                                            viewWidth = viewSize.width.toFloat(),
                                            viewHeight = viewSize.height.toFloat(),
                                            boxSizeFractionOfMinDim = boxFraction,
                                            boxCenterYFraction = boxCenterY
                                        )
                                        if (sampled != null) {
                                            latestLabRef.set(sampled)
                                            livePreviewColors = sampled.map { ColorClassifier.classifySingleSticker(it, uiState.scanColorProfile) }
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                            }
                        try {
                            provider.unbindAll()
                            camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                        } catch (_: Exception) {
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                }
            )

            // Warm EGL14 TextureView kept paused (0% GPU) when idle for instant zero-lag face transitions
            Cube3DView(
                state = CubeState.SOLVED,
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
                isSkewb = true,
                skewbState = transitionSkewbState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = transitionCubeAlpha }
            )

            val accentCyan = CubeColors.AccentCyan
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sweep = enterSweep.value
                val frameScale = 0.94f + 0.06f * enterScale.value
                val boxSize = minOf(size.width, size.height) * boxFraction * frameScale
                val left = (size.width - boxSize) * 0.5f
                val top = size.height * boxCenterY - boxSize * 0.5f
                val right = left + boxSize
                val bottom = top + boxSize
                val corner = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                val holePath = Path().apply {
                    addRoundRect(RoundRect(Rect(left, top, right, bottom), corner))
                }
                clipPath(holePath, clipOp = ClipOp.Difference) {
                    drawRect(Color(0xA6060910).copy(alpha = 0.65f * (1f - transitionCubeAlpha)))
                }

                // Glowing cyan scan-line sweep on enter / face arrival
                if (sweep in 0.02f..0.98f) {
                    val lineY = top + boxSize * sweep
                    val lineAlpha = (1f - kotlin.math.abs(sweep - 0.5f) * 1.8f).coerceIn(0f, 1f)
                    clipPath(holePath) {
                        val gradTop = (lineY - 46.dp.toPx()).coerceAtLeast(top)
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0x5538BDF8).copy(alpha = 0.45f * lineAlpha),
                                    Color(0xCC38BDF8).copy(alpha = 0.85f * lineAlpha)
                                ),
                                startY = gradTop,
                                endY = lineY
                            ),
                            topLeft = Offset(left, gradTop),
                            size = androidx.compose.ui.geometry.Size(boxSize, (lineY - gradTop).coerceAtLeast(1f))
                        )
                        drawLine(
                            color = Color(0xFF7DD3FC).copy(alpha = lineAlpha),
                            start = Offset(left + 4.dp.toPx(), lineY),
                            end = Offset(right - 4.dp.toPx(), lineY),
                            strokeWidth = 2.5.dp.toPx()
                        )
                    }
                }

                // Skewb center diamond divider lines
                val mT = Offset((left + right) * 0.5f, top)
                val mR = Offset(right, (top + bottom) * 0.5f)
                val mB = Offset((left + right) * 0.5f, bottom)
                val mL = Offset(left, (top + bottom) * 0.5f)
                val diamond = Path().apply {
                    moveTo(mT.x, mT.y); lineTo(mR.x, mR.y); lineTo(mB.x, mB.y); lineTo(mL.x, mL.y); close()
                }
                drawPath(diamond, Color(0xAAFFFFFF), style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
                drawPath(holePath, accentCyan.copy(alpha = 0.85f), style = Stroke(2.5.dp.toPx()))

                if (autoProgress > 0.01f && transitionCubeAlpha < 0.2f) {
                    val pm = PathMeasure().apply { setPath(holePath, true) }
                    val seg = Path()
                    pm.getSegment(0f, pm.length * autoProgress, seg, true)
                    drawPath(seg, Color(0xFF7DD3FC), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                }

                val dotAlpha = (1f - transitionCubeAlpha).coerceIn(0f, 1f)
                if (dotAlpha > 0.05f) {
                    val outerR = 12.dp.toPx()
                    val innerR = 9.5.dp.toPx()
                    for ((idx, pt) in YuvGridSampler.SKEWB_SAMPLE_POINTS.withIndex()) {
                        val cx = left + pt.first * boxSize
                        val cy = top + pt.second * boxSize
                        val col = livePreviewColors.getOrNull(idx) ?: CubeColor.U
                        drawCircle(Color(0x88000000).copy(alpha = 0.53f * dotAlpha), outerR, Offset(cx, cy))
                        drawCircle(col.composeColor.copy(alpha = dotAlpha), innerR, Offset(cx, cy))
                    }
                }
            }

            if (flashAlpha > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.CameraAlt, null, tint = CubeColors.AccentCyan, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(14.dp))
                Text(strings.scanPermTitle, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CubeColors.TextPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text(strings.scanPermBody, fontSize = 13.sp, color = CubeColors.TextSecondary, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)))
                        .clickable { permissionLauncher.launch(Manifest.permission.CAMERA) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Text(strings.grantCamera, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.switchToManual, fontSize = 13.sp, color = CubeColors.AccentCyan, modifier = Modifier.clickable(onClick = onOpenManualEdit).padding(8.dp))
            }
        }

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
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(Brush.linearGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(activeFace.centerlessStepNumber().toString(), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Color.White)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        strings.currentScanCenterless(activeFace.centerlessStepNumber(), uiState.skewbScannedFacesLab.size),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextPrimary
                    )
                    Text(strings.scanHint(activeFace, 2), fontSize = 12.sp, color = CubeColors.TextSecondary)
                }
            }
        }

        val autoCaptureToggle: @Composable () -> Unit = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            if (autoCaptureEnabled) Brush.horizontalGradient(listOf(Color(0x5538BDF8), Color(0x556366F1)))
                            else Brush.horizontalGradient(listOf(CubeColors.SurfaceGlass, CubeColors.SurfaceGlass))
                        )
                        .border(1.dp, if (autoCaptureEnabled) CubeColors.AccentCyan else CubeColors.BorderHairline, RoundedCornerShape(17.dp))
                        .clickable {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            autoCaptureEnabled = !autoCaptureEnabled
                            autoProgress = 0f
                        }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (autoCaptureEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.AutoMode,
                        strings.autoCapture,
                        tint = if (autoCaptureEnabled) Color(0xFF7DD3FC) else CubeColors.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        if (autoCaptureEnabled) strings.autoCapturing else strings.autoCapture,
                        fontSize = 12.sp,
                        fontWeight = if (autoCaptureEnabled) FontWeight.Bold else FontWeight.Medium,
                        color = if (autoCaptureEnabled) Color.White else CubeColors.TextPrimary
                    )
                }
            }
        }

        val faceThumbItem: @Composable (CubeFace) -> Unit = { face ->
            val preview = uiState.skewbScannedFacePreviews[face]
            val selected = face == activeFace
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(if (selected) 1.5.dp else 0.dp, if (selected) CubeColors.AccentCyan else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        autoProgress = 0f
                        triggerFaceTransition(activeFace, face) {
                            onSelectFace(face)
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Canvas(modifier = Modifier.size(28.dp)) {
                    val w = size.width; val h = size.height
                    fun col(i: Int) = preview?.getOrNull(i)?.composeColor ?: Color(0x3394A3B8)
                    drawPath(Path().apply { moveTo(w * 0.5f, 0f); lineTo(w, h * 0.5f); lineTo(w * 0.5f, h); lineTo(0f, h * 0.5f); close() }, col(0))
                    drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * 0.5f, 0f); lineTo(0f, h * 0.5f); close() }, col(1))
                    drawPath(Path().apply { moveTo(w * 0.5f, 0f); lineTo(w, 0f); lineTo(w, h * 0.5f); close() }, col(2))
                    drawPath(Path().apply { moveTo(0f, h * 0.5f); lineTo(0f, h); lineTo(w * 0.5f, h); close() }, col(3))
                    drawPath(Path().apply { moveTo(w, h * 0.5f); lineTo(w, h); lineTo(w * 0.5f, h); close() }, col(4))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    strings.faceThumbCenterless(face.centerlessStepNumber()),
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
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
                        if (autoCaptureEnabled) Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))
                        else Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))
                    )
                    .border(if (autoCaptureEnabled) 1.dp else 0.dp, if (autoCaptureEnabled) Color(0x2894A3B8) else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable(enabled = !autoCaptureEnabled && !isTransitioning) {
                        val sampled = latestLabRef.get() ?: return@clickable
                        if (uiState.manualCaptureHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onPlayCaptureSound(false)
                        flashTrigger = true
                        val newLab = uiState.skewbScannedFacesLab + (activeFace to sampled)
                        if (newLab.size == 6) {
                            onCaptureFace(activeFace, sampled, false)
                        } else {
                            val nextFace = scanOrder.firstOrNull { !newLab.containsKey(it) } ?: activeFace
                            triggerFaceTransition(activeFace, nextFace) {
                                onCaptureFace(activeFace, sampled, false)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    strings.captureFaceCenterless(activeFace.centerlessStepNumber()),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoCaptureEnabled) CubeColors.TextMuted else Color.White
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                InteractiveCircleButton(
                    icon = Icons.Rounded.ArrowBackIosNew,
                    contentDescription = strings.back,
                    size = 40.dp,
                    iconSize = 16.dp,
                    clickEffect = IconClickEffect.NUDGE_LEFT,
                    onClick = {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CubeColors.SurfaceGlass).border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (chunk in scanOrder.chunked(3)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (face in chunk) faceThumbItem(face)
                        }
                    }
                }
                captureButton()
            }
        } else if (hasPermission) {
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                autoCaptureToggle()
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CubeColors.SurfaceGlass).border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp)).padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for (face in scanOrder) faceThumbItem(face)
                }
                captureButton()
            }
        }
    }
}
