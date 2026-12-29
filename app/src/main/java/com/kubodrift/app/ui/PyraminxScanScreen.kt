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
import androidx.compose.ui.geometry.Offset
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
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxState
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
fun PyraminxScanScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (PyraminxFace) -> Unit,
    onCaptureFace: (PyraminxFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    CompositionLocalProvider(LocalCubePalette provides DarkCubePalette) {
        PyraminxScanScreenContent(
            uiState = uiState,
            onBack = onBack,
            onOpenManualEdit = onOpenManualEdit,
            onSelectFace = onSelectFace,
            onCaptureFace = onCaptureFace,
            onPlayCaptureSound = onPlayCaptureSound
        )
    }
}

@Composable
private fun PyraminxScanScreenContent(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (PyraminxFace) -> Unit,
    onCaptureFace: (PyraminxFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val triFraction = if (isTabletLandscape) 0.64f else 0.72f
    val triCenterY = if (isTabletLandscape) 0.50f else 0.48f

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> hasPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val latestLabRef = remember { AtomicReference<List<LabColor>?>(null) }
    var livePreviewColors by remember { mutableStateOf(List(9) { PyraminxColor.GREEN }) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var autoProgress by remember { mutableFloatStateOf(0f) }
    var flashTrigger by remember { mutableStateOf(false) }
    val flashAlpha by animateFloatAsState(
        targetValue = if (flashTrigger) 0.55f else 0f,
        animationSpec = tween(160),
        label = "PyraFlash"
    )
    LaunchedEffect(flashTrigger) {
        if (flashTrigger) {
            delay(130L)
            flashTrigger = false
        }
    }

    val enterScale = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterScale.animateTo(1f, tween(380, easing = FastOutSlowInEasing))
    }

    var sweepTrigger by remember { mutableIntStateOf(0) }
    val enterSweep = remember { Animatable(0f) }
    LaunchedEffect(sweepTrigger) {
        enterSweep.snapTo(0f)
        enterSweep.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
    }

    val activeFace = uiState.pyraminxActiveScanFace
    val scanOrder = PyraminxFace.SCAN_ORDER
    val transitionGlController = rememberCubeGlController()
    var isTransitioning by remember { mutableStateOf(false) }
    var showTransitionCube by remember { mutableStateOf(false) }
    val transitionCubeAlpha by animateFloatAsState(
        targetValue = if (showTransitionCube) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "PyraFaceTransitionAlpha"
    )

    LaunchedEffect(Unit) {
        transitionGlController.snapToPyraminxScanFace(activeFace)
    }

    val transitionPyraminxState = remember(uiState.pyraminxScannedFacePreviews) {
        var st = PyraminxState.SOLVED
        for ((face, previewColors) in uiState.pyraminxScannedFacePreviews) {
            if (previewColors.size == 9) {
                st = st.withFace(face, previewColors)
            }
        }
        st
    }

    val unscannedMask = remember(uiState.pyraminxScannedFacePreviews) {
        PyraminxFace.entries.fold(0) { acc, face ->
            if (!uiState.pyraminxScannedFacePreviews.containsKey(face)) acc or (1 shl face.ordinal) else acc
        }
    }

    fun triggerFaceTransition(fromFace: PyraminxFace, toFace: PyraminxFace, onSwitch: () -> Unit) {
        if (fromFace == toFace) {
            onSwitch()
            return
        }
        isTransitioning = true
        showTransitionCube = true
        onSwitch()
        transitionGlController.startPyraminxFaceTransition(
            fromFace = fromFace,
            toFace = toFace,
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

    // Automatic stability capture loop (forward-only advance)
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
            if (sampled.size != 9) continue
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
            if (maxDeltaE < 5.5 && sumDeltaE / sampled.size < 3.5) {
                val held = android.os.SystemClock.uptimeMillis() - stableSinceMs
                val p = (held.toFloat() / requiredHoldMs.toFloat()).coerceIn(0f, 1f)
                autoProgress = p
                if (p >= 1f) {
                    if (uiState.autoCaptureHapticActive) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onPlayCaptureSound(true)
                    flashTrigger = true
                    autoProgress = 0f
                    val curIdx = scanOrder.indexOf(activeFace)
                    val nextForward = if (curIdx >= 0) {
                        scanOrder.drop(curIdx + 1).firstOrNull { !uiState.pyraminxScannedFacesLab.containsKey(it) }
                    } else null
                    val willComplete = (uiState.pyraminxScannedFacesLab + (activeFace to sampled)).size == 4
                    when {
                        nextForward != null -> {
                            triggerFaceTransition(activeFace, nextForward) {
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
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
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
                                        val sampled = YuvGridSampler.samplePyraminxFace(
                                            image = image,
                                            viewWidth = viewSize.width.toFloat(),
                                            viewHeight = viewSize.height.toFloat(),
                                            triSizeFractionOfMinDim = triFraction,
                                            triCenterYFraction = triCenterY
                                        )
                                        if (sampled != null) {
                                            latestLabRef.set(sampled)
                                            livePreviewColors = sampled.map {
                                                ColorClassifier.classifySinglePyraminxSticker(it, uiState.scanColorProfile)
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
                verticalCenterFraction = triCenterY,
                immediateFraming = true,
                unscannedFaceMask = unscannedMask,
                isLightMode = false,
                isPyraminx = true,
                pyraminxState = transitionPyraminxState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = transitionCubeAlpha }
            )

            // Equilateral triangle viewfinder + internal 9-sticker grid + stability progress ring
            val accentCyan = CubeColors.AccentCyan
            Canvas(modifier = Modifier.fillMaxSize()) {
                val sweep = enterSweep.value
                val frameScale = 0.94f + 0.06f * enterScale.value
                val side = minOf(size.width, size.height) * triFraction * frameScale
                val h = side * 0.8660254f
                val cx = size.width * 0.5f
                val topY = size.height * triCenterY - h * 0.52f
                val a = Offset(cx, topY)
                val b = Offset(cx - side * 0.5f, topY + h)
                val c = Offset(cx + side * 0.5f, topY + h)

                val triPath = Path().apply {
                    moveTo(a.x, a.y)
                    lineTo(b.x, b.y)
                    lineTo(c.x, c.y)
                    close()
                }
                clipPath(triPath, clipOp = ClipOp.Difference) {
                    drawRect(Color(0xA6060910).copy(alpha = 0.65f * (1f - transitionCubeAlpha)))
                }

                // Glowing cyan scan-line sweep inside the triangular viewfinder on arrival
                if (sweep in 0.02f..0.98f) {
                    val lineY = topY + h * sweep
                    val lineAlpha = (1f - kotlin.math.abs(sweep - 0.5f) * 1.8f).coerceIn(0f, 1f)
                    clipPath(triPath) {
                        val gradTop = (lineY - 46.dp.toPx()).coerceAtLeast(topY)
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
                            topLeft = Offset(cx - side * 0.5f, gradTop),
                            size = androidx.compose.ui.geometry.Size(side, (lineY - gradTop).coerceAtLeast(1f))
                        )
                        drawLine(
                            color = Color(0xFF7DD3FC).copy(alpha = lineAlpha),
                            start = Offset(cx - side * 0.5f, lineY),
                            end = Offset(cx + side * 0.5f, lineY),
                            strokeWidth = 2.5.dp.toPx()
                        )
                    }
                }

                // Internal triangular grid dividers (thirds)
                fun lerp(p1: Offset, p2: Offset, t: Float) = Offset(
                    p1.x + (p2.x - p1.x) * t,
                    p1.y + (p2.y - p1.y) * t
                )
                for (t in listOf(1f / 3f, 2f / 3f)) {
                    drawLine(Color(0x88FFFFFF), lerp(a, b, t), lerp(a, c, t), strokeWidth = 1.dp.toPx())
                    drawLine(Color(0x88FFFFFF), lerp(a, b, t), lerp(c, b, t), strokeWidth = 1.dp.toPx())
                    drawLine(Color(0x88FFFFFF), lerp(a, c, t), lerp(b, c, t), strokeWidth = 1.dp.toPx())
                }

                // Outer frame border
                drawPath(
                    triPath,
                    color = accentCyan.copy(alpha = 0.85f),
                    style = Stroke(width = 2.5.dp.toPx(), join = StrokeJoin.Round)
                )

                // Auto-capture stability progress trace around perimeter
                if (autoProgress > 0.01f && transitionCubeAlpha < 0.2f) {
                    val pm = PathMeasure()
                    pm.setPath(triPath, true)
                    val seg = Path()
                    pm.getSegment(0f, pm.length * autoProgress, seg, true)
                    drawPath(
                        seg,
                        color = Color(0xFF7DD3FC),
                        style = Stroke(width = 4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }

                // Live detected color dots at the 9 barycentric centroids
                val dotAlpha = (1f - transitionCubeAlpha).coerceIn(0f, 1f)
                if (dotAlpha > 0.05f) {
                    val dotOuterR = 11.dp.toPx()
                    val dotInnerR = 8.5.dp.toPx()
                    for ((idx, bc) in YuvGridSampler.PYRAMINX_BARY_CENTERS.withIndex()) {
                        val px = a.x * bc.first + b.x * bc.second + c.x * bc.third
                        val py = a.y * bc.first + b.y * bc.second + c.y * bc.third
                        val col = livePreviewColors.getOrNull(idx) ?: PyraminxColor.GREEN
                        drawCircle(Color(0x88000000).copy(alpha = 0.53f * dotAlpha), radius = dotOuterR, center = Offset(px, py))
                        drawCircle(col.composeColor.copy(alpha = dotAlpha), radius = dotInnerR, center = Offset(px, py))
                    }
                }
            }

            if (flashAlpha > 0.01f) {
                Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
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
                Text(
                    strings.switchToManual,
                    fontSize = 13.sp,
                    color = CubeColors.AccentCyan,
                    modifier = Modifier.clickable(onClick = onOpenManualEdit).padding(8.dp)
                )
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
                        .background(
                            Brush.linearGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = (scanOrder.indexOf(activeFace) + 1).toString(),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.pyraminxCurrentScan(
                            strings.pyraminxFaceLabel(activeFace),
                            uiState.pyraminxScannedFacesLab.size
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextPrimary
                    )
                    Text(
                        text = strings.pyraminxScanHint(activeFace),
                        fontSize = 12.sp,
                        color = CubeColors.TextSecondary
                    )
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
                            if (autoCaptureEnabled) {
                                Brush.horizontalGradient(listOf(Color(0x5538BDF8), Color(0x556366F1)))
                            } else {
                                Brush.horizontalGradient(listOf(CubeColors.SurfaceGlass, CubeColors.SurfaceGlass))
                            }
                        )
                        .border(
                            1.dp,
                            if (autoCaptureEnabled) CubeColors.AccentCyan else CubeColors.BorderHairline,
                            RoundedCornerShape(17.dp)
                        )
                        .clickable {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            autoCaptureEnabled = !autoCaptureEnabled
                            autoProgress = 0f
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

        val faceThumbItem: @Composable (PyraminxFace) -> Unit = { face ->
            val preview = uiState.pyraminxScannedFacePreviews[face]
            val selected = face == activeFace
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        if (selected) 1.5.dp else 0.dp,
                        if (selected) CubeColors.AccentCyan else Color.Transparent,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        autoProgress = 0f
                        triggerFaceTransition(activeFace, face) {
                            onSelectFace(face)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                MiniTriPreview(colors = preview)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = strings.pyraminxFaceLabel(face),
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
                        if (autoCaptureEnabled) {
                            Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF1E293B)))
                        } else {
                            Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))
                        }
                    )
                    .border(
                        if (autoCaptureEnabled) 1.dp else 0.dp,
                        if (autoCaptureEnabled) Color(0x2894A3B8) else Color.Transparent,
                        RoundedCornerShape(18.dp)
                    )
                    .clickable(enabled = !autoCaptureEnabled && !isTransitioning) {
                        val sampled = latestLabRef.get() ?: return@clickable
                        if (uiState.manualCaptureHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onPlayCaptureSound(false)
                        flashTrigger = true
                        val newLab = uiState.pyraminxScannedFacesLab + (activeFace to sampled)
                        if (newLab.size == 4) {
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
                    text = strings.pyraminxCaptureFace(strings.pyraminxFaceLabel(activeFace)),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (autoCaptureEnabled) CubeColors.TextMuted else Color.White
                )
            }
        }

        // Top HUD bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (pair in scanOrder.chunked(2)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (face in pair) faceThumbItem(face)
                        }
                    }
                }
                captureButton()
            }
        } else if (hasPermission) {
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
private fun MiniTriPreview(colors: List<PyraminxColor>?) {
    Canvas(modifier = Modifier.size(30.dp)) {
        val side = size.width
        val h = side * 0.8660254f
        val topY = (size.height - h) * 0.5f
        val a = Offset(side * 0.5f, topY)
        val b = Offset(0f, topY + h)
        val c = Offset(side, topY + h)
        if (colors != null && colors.size == 9) {
            fun pt(wa: Int, wb: Int, wc: Int) = Offset(
                (a.x * wa + b.x * wb + c.x * wc) / 3f,
                (a.y * wa + b.y * wb + c.y * wc) / 3f
            )
            val tris = listOf(
                Triple(pt(3, 0, 0), pt(2, 1, 0), pt(2, 0, 1)),
                Triple(pt(2, 1, 0), pt(1, 2, 0), pt(1, 1, 1)),
                Triple(pt(2, 1, 0), pt(1, 1, 1), pt(2, 0, 1)),
                Triple(pt(2, 0, 1), pt(1, 1, 1), pt(1, 0, 2)),
                Triple(pt(1, 2, 0), pt(0, 3, 0), pt(0, 2, 1)),
                Triple(pt(1, 2, 0), pt(0, 2, 1), pt(1, 1, 1)),
                Triple(pt(1, 1, 1), pt(0, 2, 1), pt(0, 1, 2)),
                Triple(pt(1, 1, 1), pt(0, 1, 2), pt(1, 0, 2)),
                Triple(pt(1, 0, 2), pt(0, 1, 2), pt(0, 0, 3))
            )
            for (i in 0 until 9) {
                val (p0, p1, p2) = tris[i]
                drawPath(Path().apply { moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }, colors[i].composeColor)
            }
        } else {
            drawPath(
                Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() },
                color = Color(0x3394A3B8)
            )
            drawPath(
                Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close() },
                color = Color(0x6694A3B8),
                style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
            )
        }
    }
}
