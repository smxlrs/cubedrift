package com.kubodrift.app.ui

import android.util.Log
import com.kubodrift.app.i18n.featureStringsFor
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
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
import com.kubodrift.app.megaminx.MegaminxColor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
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
import kotlin.math.hypot

@Composable
fun MegaminxScanScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (MegaminxFace) -> Unit,
    onCaptureFace: (MegaminxFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    CompositionLocalProvider(LocalCubePalette provides DarkCubePalette) {
        MegaminxScanScreenContent(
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
private fun MegaminxScanScreenContent(
    uiState: MainUiState,
    onBack: () -> Unit,
    onOpenManualEdit: () -> Unit,
    onSelectFace: (MegaminxFace) -> Unit,
    onCaptureFace: (MegaminxFace, List<LabColor>, Boolean) -> Unit,
    onPlayCaptureSound: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val radiusFrac = 0.36f
    val centerYFrac = 0.48f

    val permState = rememberCameraPermissionState()
    val hasPermission = permState.hasPermission

    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val latestLabRef = remember { AtomicReference<List<LabColor>?>(null) }
    var livePreviewColors by remember { mutableStateOf(List(11) { MegaminxColor.WHITE }) }
    var autoCaptureEnabled by remember { mutableStateOf(false) }
    var wrongFaceWarning by remember { mutableStateOf<String?>(null) }
    var stableFrames by remember { mutableIntStateOf(0) }
    var prevLabRef by remember { mutableStateOf<List<LabColor>?>(null) }
    val flashAlpha = remember { Animatable(0f) }

    val activeFace = uiState.megaminxActiveScanFace
    val livePrototypes = remember(uiState.megaminxScannedFacesLab) {
        buildMap {
            for ((face, samples) in uiState.megaminxScannedFacesLab) {
                if (samples.size == 11) put(face.defaultColor, samples[0])
            }
        }
    }
    val activeFaceRef = remember { AtomicReference(activeFace) }
    val livePrototypesRef = remember { AtomicReference(livePrototypes) }
    val scanProfileRef = remember { AtomicReference(uiState.scanColorProfile) }
    SideEffect {
        activeFaceRef.set(activeFace)
        livePrototypesRef.set(livePrototypes)
        scanProfileRef.set(uiState.scanColorProfile)
    }

    // Build pre-colored 3D Megaminx state reflecting fixed centers + scanned faces (like 3x3)
    val transitionMegaminxState = remember(uiState.megaminxScannedFacePreviews) {
        var st = MegaminxState.SOLVED
        for ((face, previewColors) in uiState.megaminxScannedFacePreviews) {
            if (previewColors.size == 11) {
                val fixed = previewColors.toMutableList()
                fixed[0] = face.defaultColor
                st = st.withFace(face, fixed)
            }
        }
        st
    }

    // Warm paused 3D overlay driving smooth 120Hz dodecahedron face-to-face transitions
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    var cameraInitFailed by remember { mutableStateOf(false) }
    val transitionController = rememberCubeGlController()
    var lastVisualFace by remember { mutableStateOf(activeFace) }
    var displayFrameFace by remember { mutableStateOf(activeFace) }
    val displayFrameVerts = remember(displayFrameFace) { MegaminxFace.faceVertices2D(displayFrameFace) }
    var isTransitioning by remember { mutableStateOf(false) }
    var overlayAlphaTarget by remember { mutableStateOf(0f) }
    val overlayAlpha by animateFloatAsState(
        targetValue = overlayAlphaTarget,
        animationSpec = tween(durationMillis = if (overlayAlphaTarget > 0.5f) 200 else 280, easing = FastOutSlowInEasing),
        label = "MegaScanTransitionAlpha"
    )
    var sweepTrigger by remember { mutableIntStateOf(0) }
    val enterSweep = remember { Animatable(0f) }
    LaunchedEffect(sweepTrigger) {
        enterSweep.snapTo(0f)
        enterSweep.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
    }

    LaunchedEffect(activeFace) {
        if (activeFace != lastVisualFace) {
            val from = lastVisualFace
            transitionController.snapToMegaminxScanFace(from)
            isTransitioning = true
            overlayAlphaTarget = 1f
            // Fade out the old pentagon completely behind the opaque 3D Megaminx before swapping orientation or rotating
            if (overlayAlpha < 0.92f) {
                delay(205L)
            }
            displayFrameFace = activeFace
            lastVisualFace = activeFace
            transitionController.startMegaminxFaceTransition(
                fromFace = from,
                toFace = activeFace,
                onFadeOutStart = {
                    overlayAlphaTarget = 0f
                    sweepTrigger++
                },
                onFinished = {
                    overlayAlphaTarget = 0f
                    isTransitioning = false
                }
            )
        } else {
            displayFrameFace = activeFace
            transitionController.snapToMegaminxScanFace(activeFace)
        }
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) {
        onDispose { analyzerExecutor.shutdown() }
    }

    // Auto-capture loop verifying center matches expected face color
    LaunchedEffect(autoCaptureEnabled, activeFace, isTransitioning, hasPermission) {
        stableFrames = 0
        prevLabRef = null
        wrongFaceWarning = null
        if (!autoCaptureEnabled || !hasPermission) return@LaunchedEffect
        while (autoCaptureEnabled && !isTransitioning) {
            delay(180L)
            val samples = latestLabRef.get() ?: continue
            if (samples.size != 11) continue
            val preview = ColorClassifier.previewMegaminxFace(samples, livePrototypes, uiState.scanColorProfile)
            if (preview[0] != activeFace.defaultColor) {
                wrongFaceWarning = strings.wrongFaceWarning(activeFace.defaultColor.displayName, preview[0].displayName)
                stableFrames = 0
                prevLabRef = samples
                continue
            }
            wrongFaceWarning = null
            val prev = prevLabRef
            if (prev != null && prev.size == 11) {
                val maxDelta = (1 until 11).maxOf { i -> samples[i].deltaE(prev[i]) }
                if (maxDelta < 8.5) {
                    stableFrames++
                    if (stableFrames >= 4) {
                        stableFrames = 0
                        prevLabRef = null
                        flashAlpha.snapTo(0.45f)
                        flashAlpha.animateTo(0f, tween(220))
                        if (uiState.autoCaptureHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        onPlayCaptureSound(true)
                        onCaptureFace(activeFace, samples, true)
                        delay(420L)
                    }
                } else {
                    stableFrames = 0
                }
            }
            prevLabRef = samples
        }
    }

    fun triggerManualCapture() {
        val samples = latestLabRef.get() ?: return
        if (samples.size != 11) return
        if (uiState.manualCaptureHapticActive) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        onPlayCaptureSound(false)
        onCaptureFace(activeFace, samples, false)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .onSizeChanged { viewSize = it }
    ) {
        if (hasPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            try {
                                val provider = providerFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                analysis.setAnalyzer(analyzerExecutor) { image ->
                                    try {
                                        if (viewSize.width > 0 && viewSize.height > 0) {
                                            val sampledFace = activeFaceRef.get()
                                            val sampled = YuvGridSampler.sampleMegaminxFace(
                                                image = image,
                                                viewWidth = viewSize.width.toFloat(),
                                                viewHeight = viewSize.height.toFloat(),
                                                pentagonVerticesNorm = MegaminxFace.faceVertices2D(sampledFace),
                                                radiusFractionOfMinDim = radiusFrac,
                                                centerYFraction = centerYFrac
                                            )
                                            if (sampled != null && sampled.size == 11) {
                                                latestLabRef.set(sampled)
                                                livePreviewColors = ColorClassifier.previewMegaminxFace(
                                                    sampled, livePrototypesRef.get(), scanProfileRef.get()
                                                )
                                            }
                                        }
                                    } finally {
                                        image.close()
                                    }
                                }
                                provider.unbindAll()
                                camera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                                cameraInitFailed = false
                            } catch (e: Exception) {
                                Log.e("MegaminxScanScreen", "Camera bind failed", e)
                                cameraInitFailed = true
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Warm 3D dodecahedron face transition overlay (pre-colored fixed centers + scanned faces)
        Cube3DView(
            state = CubeState.SOLVED,
            animationRequest = null,
            controller = transitionController,
            onAnimationFinished = {},
            interactive = false,
            isActive = isTransitioning || overlayAlpha > 0.01f,
            framingScale = 1.0f,
            verticalCenterFraction = centerYFrac,
            horizontalCenterFraction = 0.50f,
            immediateFraming = true,
            unscannedFaceMask = 0,
            isMegaminx = true,
            megaminxState = transitionMegaminxState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = overlayAlpha }
        )

        // Pentagon viewfinder cutout, thin internal block dividers, scan-line sweep & 11 live color dots
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = (1f - overlayAlpha).coerceIn(0f, 1f) }
        ) {
            val maxR = displayFrameVerts.maxOf { (u, v) -> hypot(u, v) }.coerceAtLeast(1e-4f)
            val pentR = minOf(size.width, size.height) * radiusFrac
            val scale = pentR / maxR
            val cx = size.width * 0.5f
            val cy = size.height * centerYFrac
            val pts = displayFrameVerts.map { (u, v) -> Offset(cx + u * scale, cy - v * scale) }
            fun lerp(p1: Offset, p2: Offset, t: Float) = Offset(
                p1.x + (p2.x - p1.x) * t,
                p1.y + (p2.y - p1.y) * t
            )
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                close()
            }
            clipPath(path, clipOp = ClipOp.Difference) {
                drawRect(Color(0xA6090D16))
            }

            // Glowing cyan scan-line sweep inside the pentagon viewfinder on arrival
            val sweep = enterSweep.value
            if (sweep in 0.02f..0.98f) {
                val minX = pts.minOf { it.x }
                val maxX = pts.maxOf { it.x }
                val minY = pts.minOf { it.y }
                val maxY = pts.maxOf { it.y }
                val lineY = minY + (maxY - minY) * sweep
                val lineAlpha = (1f - kotlin.math.abs(sweep - 0.5f) * 1.8f).coerceIn(0f, 1f)
                clipPath(path) {
                    val gradTop = (lineY - 46.dp.toPx()).coerceAtLeast(minY)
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
                        topLeft = Offset(minX, gradTop),
                        size = androidx.compose.ui.geometry.Size(maxX - minX, (lineY - gradTop).coerceAtLeast(1f))
                    )
                    drawLine(
                        color = Color(0xFF7DD3FC).copy(alpha = lineAlpha),
                        start = Offset(minX, lineY),
                        end = Offset(maxX, lineY),
                        strokeWidth = 2.5.dp.toPx()
                    )
                }
            }

            val frameColor = if (wrongFaceWarning != null) Color(0xFFF59E0B) else Color(0xFF38BDF8)
            // Exact 3D-cut block divider chords partitioning the pentagon into 11 regions
            for (k in 0 until 5) {
                drawLine(
                    color = frameColor.copy(alpha = 0.67f),
                    start = lerp(pts[k], pts[(k + 4) % 5], 0.391f),
                    end = lerp(pts[(k + 1) % 5], pts[(k + 2) % 5], 0.391f),
                    strokeWidth = 1.2.dp.toPx()
                )
            }
            drawPath(
                path,
                color = frameColor,
                style = Stroke(width = 3.2.dp.toPx(), join = StrokeJoin.Round)
            )
            // Center pre-filled dot
            drawCircle(displayFrameFace.defaultColor.composeColor, radius = 12.dp.toPx(), center = Offset(cx, cy))
            drawCircle(Color(0xCC0F172A), radius = 12.dp.toPx(), center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
            // 10 outer live color dots
            for (k in 0 until 5) {
                val a = pts[k]
                val b = pts[(k + 1) % 5]
                val cornerPt = Offset(cx + (a.x - cx) * 0.72f, cy + (a.y - cy) * 0.72f)
                val edgePt = Offset(cx + ((a.x + b.x) * 0.5f - cx) * 0.72f, cy + ((a.y + b.y) * 0.5f - cy) * 0.72f)
                val cCol = livePreviewColors[1 + 2 * k].composeColor
                val eCol = livePreviewColors[2 + 2 * k].composeColor
                drawCircle(cCol, radius = 8.5.dp.toPx(), center = cornerPt)
                drawCircle(Color(0xBBFFFFFF), radius = 8.5.dp.toPx(), center = cornerPt, style = Stroke(1.4.dp.toPx()))
                drawCircle(eCol, radius = 8.5.dp.toPx(), center = edgePt)
                drawCircle(Color(0xBBFFFFFF), radius = 8.5.dp.toPx(), center = edgePt, style = Stroke(1.4.dp.toPx()))
            }
        }

        if (flashAlpha.value > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha.value))
            )
        }
        } else {
            CameraPermissionPrompt(
                isPermanentlyDenied = permState.isPermanentlyDenied,
                onRequestOrOpenSettings = permState.requestOrOpenSettings,
                onOpenManualEdit = onOpenManualEdit,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (hasPermission && cameraInitFailed && !isTransitioning) {
            CameraInitErrorOverlay(
                message = fs.scanCameraInitFailed,
                manualLabel = strings.manualInput,
                onOpenManualEdit = onOpenManualEdit,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Chrome overlay
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InteractiveCircleButton(
                        icon = Icons.Rounded.ArrowBackIosNew,
                        contentDescription = strings.back,
                        size = 40.dp,
                        iconSize = 16.dp,
                        clickEffect = IconClickEffect.NUDGE_LEFT,
                        onClick = onBack
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (hasPermission) {
                        InteractiveCircleButton(
                            icon = if (torchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Flash",
                            size = 40.dp,
                            iconSize = 19.dp,
                            tint = if (torchOn) Color(0xFFFACC15) else Color.White,
                            onClick = {
                                val next = !torchOn
                                torchOn = next
                                camera?.cameraControl?.enableTorch(next)
                            }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = strings.manualInput,
                        size = 40.dp,
                        iconSize = 18.dp,
                        onClick = onOpenManualEdit
                    )
                }

                if (hasPermission) {
                // Active face guidance card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xB80F172A))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(activeFace.defaultColor.composeColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = activeFace.shortCode,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (activeFace.defaultColor == MegaminxColor.WHITE || activeFace.defaultColor == MegaminxColor.YELLOW) Color(0xFF0F172A) else Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.megaminxFaceNames[activeFace] ?: activeFace.shortCode} · ${uiState.megaminxScannedFacesLab.size}/12",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        if (wrongFaceWarning != null) {
                            Text(
                                text = wrongFaceWarning.orEmpty(),
                                fontSize = 11.sp,
                                color = Color(0xFFFBBF24)
                            )
                        }
                    }
                }
                }
            }

            if (hasPermission) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = if (isTabletLandscape) 8.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Auto capture toggle
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (autoCaptureEnabled) Color(0xFF0284C7) else Color(0xAA0F172A))
                            .border(
                                1.dp,
                                if (autoCaptureEnabled) Color(0xFF38BDF8) else Color(0x33FFFFFF),
                                RoundedCornerShape(18.dp)
                            )
                            .clickable { autoCaptureEnabled = !autoCaptureEnabled }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AutoMode, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (autoCaptureEnabled) strings.autoCapturing else strings.autoCapture,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }

                // 12-face scrollable selector strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xB80F172A))
                        .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(18.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (face in MegaminxFace.entries) {
                        val isActive = face == activeFace
                        val isScanned = face in uiState.megaminxScannedFacesLab
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isActive) Color(0x3338BDF8) else Color.Transparent)
                                .border(
                                    width = if (isActive) 1.5.dp else 0.dp,
                                    color = if (isActive) Color(0xFF38BDF8) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectFace(face) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(face.defaultColor.composeColor),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isScanned) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF0F172A),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = face.shortCode,
                                fontSize = 10.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                color = if (isActive) Color.White else Color(0xFFCBD5E1)
                            )
                        }
                    }
                }

                // Capture CTA button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (autoCaptureEnabled) Brush.horizontalGradient(listOf(Color(0xFF334155), Color(0xFF1E293B)))
                            else Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))
                        )
                        .clickable(enabled = !autoCaptureEnabled && hasPermission) { triggerManualCapture() },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.captureFace3x3(strings.megaminxFaceNames[activeFace] ?: activeFace.shortCode, activeFace.shortCode),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (autoCaptureEnabled) Color(0xFF94A3B8) else Color.White
                    )
                }
            }
            }
        }
    }
}
