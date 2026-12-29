package com.kubodrift.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors

@Composable
fun ManualEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSelectBrush: (CubeColor) -> Unit,
    onSelectEraser: () -> Unit,
    onPaintSticker: (Int) -> Unit,
    onClearAll: () -> Unit,
    onReset: () -> Unit,
    onOpenScan: () -> Unit,
    onSolve: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val featureStrings = remember(strings.language) { featureStringsFor(strings.language) }
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val n = uiState.cubeSize
    val faceCells = n * n
    val zoomedScale = when (n) {
        2 -> 1.45f
        3 -> 1.65f
        4 -> 2.0f
        5 -> 2.35f
        6 -> 2.75f
        else -> 3.15f
    }
    var isZoomed by remember(n) { mutableStateOf(false) }
    var panOffset by remember(n) { mutableStateOf(Offset.Zero) }
    var isDragging by remember(n) { mutableStateOf(false) }
    val animatedZoom by animateFloatAsState(
        targetValue = if (isZoomed) zoomedScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "EditNetZoom"
    )
    val effectivePan by animateOffsetAsState(
        targetValue = if (isZoomed) panOffset else Offset.Zero,
        animationSpec = if (isDragging) snap() else spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "EditNetPan"
    )
    val latestIsZoomed by rememberUpdatedState(isZoomed)
    val latestZoom by rememberUpdatedState(animatedZoom)
    val latestEffectivePan by rememberUpdatedState(effectivePan)
    val latestPanOffset by rememberUpdatedState(panOffset)
    val latestHapticActive by rememberUpdatedState(uiState.uiHapticActive)
    val latestOnPaint by rememberUpdatedState(onPaintSticker)
    val counts = CubeColor.entries.associateWith { color ->
        uiState.editCubeState.facelets.withIndex().count { (idx, c) ->
            idx !in uiState.editClearedIndices && c == color
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(CubeColors.BackgroundTop, CubeColors.Background, CubeColors.BackgroundDeep)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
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
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (uiState.fromCameraScan) strings.editTitleVerify else strings.editTitleManual,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = CubeColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            InteractiveCircleButton(
                icon = Icons.Rounded.DeleteOutline,
                contentDescription = strings.clearAll,
                size = 40.dp,
                iconSize = 18.dp,
                tint = CubeColors.TextSecondary,
                activeAccentColor = CubeColors.AccentRose,
                clickEffect = IconClickEffect.SHAKE_WIGGLE,
                onClick = {
                    if (uiState.uiHapticActive) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onClearAll()
                }
            )
            Spacer(modifier = Modifier.width(8.dp))
            InteractiveCircleButton(
                icon = Icons.Rounded.Refresh,
                contentDescription = strings.reset,
                size = 40.dp,
                iconSize = 18.dp,
                tint = CubeColors.TextSecondary,
                clickEffect = IconClickEffect.SPIN_360,
                onClick = {
                    if (uiState.uiHapticActive) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onReset()
                }
            )
        }

        // Smooth animated info or validation error banner (no stale scan banner after leaving scan flow)
        val bannerMsg = uiState.editErrorMessage ?: uiState.scanSummaryMessage.takeIf { uiState.fromCameraScan }
        AnimatedVisibility(
            visible = bannerMsg != null,
            enter = fadeIn(tween(200)) + expandVertically(tween(220)),
            exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
        ) {
            val isErr = uiState.editErrorMessage != null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isErr) CubeColors.BannerErrorBg else CubeColors.BannerWarnBg)
                    .border(
                        1.dp,
                        if (isErr) CubeColors.BannerErrorBorder else CubeColors.BannerWarnBorder,
                        RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = bannerMsg?.let { strings.formatMessage(it) }.orEmpty(),
                    fontSize = 12.sp,
                    color = if (isErr) CubeColors.BannerErrorText else CubeColors.BannerWarnText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Unfolded 2D Cross Net: B on top, L U R D across middle, F on bottom
        val netContent: @Composable (Modifier) -> Unit = { netMod ->
            BoxWithConstraints(
                modifier = netMod.clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                // Snap every cell, gap, and frame padding to exact integer pixels to avoid sub-pixel blur
                val density = LocalDensity.current
                val cellGapPx = with(density) { (if (n >= 6) 1.dp else if (n >= 4) 1.5.dp else 2.dp).toPx() }.toInt().coerceAtLeast(1)
                val facePadPx = with(density) { 3.dp.toPx() }.toInt().coerceAtLeast(2)
                val faceGapPx = with(density) { 8.dp.toPx() }.toInt().coerceAtLeast(4)
                val maxFaceWPx = (with(density) { maxWidth.toPx() } - faceGapPx * 3) / 4f
                val maxFaceHPx = (with(density) { (maxHeight - 20.dp).toPx() } - faceGapPx * 2) / 3f
                val faceOuterPx = minOf(maxFaceWPx, maxFaceHPx).coerceAtLeast(with(density) { 62.dp.toPx() })
                val innerAvailPx = (faceOuterPx - facePadPx * 2 - cellGapPx * (n - 1)).coerceAtLeast(n.toFloat())
                val cellSizePx = kotlin.math.floor(innerAvailPx / n).toInt().coerceAtLeast(4)
                val faceOuterExactPx = cellSizePx * n + cellGapPx * (n - 1) + facePadPx * 2
                val exactFaceSize = with(density) { faceOuterExactPx.toDp() }
                val exactCellSize = with(density) { cellSizePx.toDp() }
                val exactCellGap = with(density) { cellGapPx.toDp() }
                val exactFacePad = with(density) { facePadPx.toDp() }
                val exactFaceGap = with(density) { faceGapPx.toDp() }
                val netW = (faceOuterExactPx * 4 + faceGapPx * 3).toFloat()
                val netH = (faceOuterExactPx * 3 + faceGapPx * 2).toFloat()
                val maxPanX = (netW * (zoomedScale - 1f) * 0.58f).coerceAtLeast(0f)
                val maxPanY = (netH * (zoomedScale - 1f) * 0.58f).coerceAtLeast(0f)
                val faceSlots = remember {
                    listOf(
                        Triple(CubeFace.B, 1, 0),
                        Triple(CubeFace.L, 0, 1),
                        Triple(CubeFace.U, 1, 1),
                        Triple(CubeFace.R, 2, 1),
                        Triple(CubeFace.D, 3, 1),
                        Triple(CubeFace.F, 1, 2)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(n, faceOuterExactPx, faceGapPx, facePadPx, cellSizePx, cellGapPx, maxPanX, maxPanY) {
                            val faceStride = (faceOuterExactPx + faceGapPx).toFloat()
                            val faceSizeF = faceOuterExactPx.toFloat()
                            val pitch = (cellSizePx + cellGapPx).toFloat()

                            fun toNetLocal(pos: Offset): Offset = Offset(
                                x = (pos.x - size.width * 0.5f - latestEffectivePan.x) / latestZoom + netW * 0.5f,
                                y = (pos.y - size.height * 0.5f - latestEffectivePan.y) / latestZoom + netH * 0.5f
                            )

                            fun findFaceSlot(pt: Offset): Triple<CubeFace, Int, Int>? =
                                faceSlots.firstOrNull { (_, col, row) ->
                                    val fx = col * faceStride
                                    val fy = row * faceStride
                                    pt.x in fx..(fx + faceSizeF) && pt.y in fy..(fy + faceSizeF)
                                }

                            fun hitTestSticker(pt: Offset): Int {
                                val (face, col, row) = findFaceSlot(pt) ?: return -1
                                val fx = col * faceStride
                                val fy = row * faceStride
                                val rx = pt.x - fx - facePadPx
                                val ry = pt.y - fy - facePadPx
                                if (rx < 0f || ry < 0f) return -1
                                val c = (rx / pitch).toInt()
                                val r = (ry / pitch).toInt()
                                if (c !in 0 until n || r !in 0 until n) return -1
                                if (rx - c * pitch > cellSizePx || ry - r * pitch > cellSizePx) return -1
                                val local = face.netDisplayToCanonicalLocal(r, c, n)
                                if (CubeFace.hasFixedCenter(n) && local == CubeFace.centerLocalIndex(n)) return -1
                                return face.offset(n) + local
                            }

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val localDown = toNetLocal(down.position)
                                val startedInsideFace = findFaceSlot(localDown) != null

                                if (!startedInsideFace && latestIsZoomed) {
                                    // Pan mode when dragging outside any face while zoomed in
                                    isDragging = true
                                    down.consume()
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) break
                                            val delta = change.positionChange()
                                            if (delta != Offset.Zero) {
                                                val cur = latestPanOffset
                                                panOffset = Offset(
                                                    x = (cur.x + delta.x).coerceIn(-maxPanX, maxPanX),
                                                    y = (cur.y + delta.y).coerceIn(-maxPanY, maxPanY)
                                                )
                                                change.consume()
                                            }
                                        }
                                    } finally {
                                        isDragging = false
                                    }
                                } else {
                                    // Swipe-to-paint mode (inside a face in any zoom state, or anywhere in full view)
                                    down.consume()
                                    var lastPainted = -1
                                    fun paintAt(pos: Offset) {
                                        val idx = hitTestSticker(toNetLocal(pos))
                                        if (idx >= 0 && idx != lastPainted) {
                                            lastPainted = idx
                                            if (latestHapticActive) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            latestOnPaint(idx)
                                        }
                                    }
                                    paintAt(down.position)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) break
                                        paintAt(change.position)
                                        change.consume()
                                    }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Column(
                            modifier = Modifier.graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = effectivePan.x
                                translationY = effectivePan.y
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(exactFaceGap)
                        ) {
                            // Row 1: B
                            Row(horizontalArrangement = Arrangement.spacedBy(exactFaceGap)) {
                                Spacer(modifier = Modifier.size(exactFaceSize))
                                FaceGrid(
                                    face = CubeFace.B,
                                    cubeState = uiState.editCubeState,
                                    clearedIndices = uiState.editClearedIndices,
                                    lowConfidence = uiState.lowConfidenceIndices,
                                    cellSize = exactCellSize,
                                    cellGap = exactCellGap,
                                    facePad = exactFacePad
                                )
                                Spacer(modifier = Modifier.size(exactFaceSize))
                                Spacer(modifier = Modifier.size(exactFaceSize))
                            }

                            // Row 2: L, U, R, D
                            Row(horizontalArrangement = Arrangement.spacedBy(exactFaceGap)) {
                                for (face in listOf(CubeFace.L, CubeFace.U, CubeFace.R, CubeFace.D)) {
                                    FaceGrid(
                                        face = face,
                                        cubeState = uiState.editCubeState,
                                        clearedIndices = uiState.editClearedIndices,
                                        lowConfidence = uiState.lowConfidenceIndices,
                                        cellSize = exactCellSize,
                                        cellGap = exactCellGap,
                                        facePad = exactFacePad
                                    )
                                }
                            }

                            // Row 3: F
                            Row(horizontalArrangement = Arrangement.spacedBy(exactFaceGap)) {
                                Spacer(modifier = Modifier.size(exactFaceSize))
                                FaceGrid(
                                    face = CubeFace.F,
                                    cubeState = uiState.editCubeState,
                                    clearedIndices = uiState.editClearedIndices,
                                    lowConfidence = uiState.lowConfidenceIndices,
                                    cellSize = exactCellSize,
                                    cellGap = exactCellGap,
                                    facePad = exactFacePad
                                )
                                Spacer(modifier = Modifier.size(exactFaceSize))
                                Spacer(modifier = Modifier.size(exactFaceSize))
                            }
                        }
                    }
                }

                // Eraser + binary Zoom toggle anchored at bottom-right of the net
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val eraserSelected = uiState.isEraserSelected
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = strings.eraserLabel,
                        size = 40.dp,
                        iconSize = 19.dp,
                        isActive = eraserSelected,
                        activeAccentColor = CubeColors.AccentRose,
                        tint = if (eraserSelected) CubeColors.BannerErrorText else CubeColors.TextPrimary,
                        clickEffect = IconClickEffect.POP_BOUNCE,
                        onClick = {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectEraser()
                        }
                    )
                    InteractiveCircleButton(
                        icon = if (isZoomed) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                        contentDescription = if (isZoomed) featureStrings.zoomOut else featureStrings.zoomIn,
                        size = 40.dp,
                        iconSize = 20.dp,
                        isActive = isZoomed,
                        tint = if (isZoomed) CubeColors.AccentCyan else CubeColors.TextPrimary,
                        clickEffect = IconClickEffect.POP_BOUNCE,
                        onClick = {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            if (isZoomed) {
                                isZoomed = false
                                panOffset = Offset.Zero
                            } else {
                                isZoomed = true
                            }
                        }
                    )
                }
            }
        }

        val colorToolItem: @Composable (CubeColor) -> Unit = { color ->
            val count = counts[color] ?: 0
            val selected = !uiState.isEraserSelected && uiState.selectedBrush == color
            val isTarget = count == faceCells
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectBrush(color)
                    }
                    .padding(horizontal = 2.dp, vertical = 4.dp)
            ) {
                val swatchSize by animateDpAsState(
                    targetValue = if (selected) 38.dp else 32.dp,
                    animationSpec = tween(durationMillis = 180),
                    label = "SwatchSize"
                )
                Box(
                    modifier = Modifier.size(38.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(swatchSize)
                            .clip(RoundedCornerShape(10.dp))
                            .background(color.composeColor)
                            .then(
                                if (selected) {
                                    Modifier.border(
                                        width = 2.5.dp,
                                        color = CubeColors.AccentCyan,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                } else {
                                    Modifier.border(
                                        width = 1.dp,
                                        color = if (CubeColors.isDark) Color(0x38FFFFFF) else Color(0x2E0F172A),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = if (color.useDarkContent) Color(0xFF0F172A) else Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${strings.colorName(color)} $count/$faceCells",
                    fontSize = 9.5.sp,
                    fontWeight = if (isTarget) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isTarget -> CubeColors.AccentEmerald
                        count > faceCells -> CubeColors.AccentRose
                        else -> CubeColors.TextSecondary
                    }
                )
            }
        }

        val paletteDockContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(CubeColors.SurfaceGlass)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(26.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isTabletLandscape) {
                    val paletteColors = CubeColor.entries
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (c in paletteColors.take(3)) colorToolItem(c)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (c in paletteColors.drop(3)) colorToolItem(c)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (c in CubeColor.entries) colorToolItem(c)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CubeColors.SurfaceElevated)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenScan)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = strings.cameraScan,
                            tint = CubeColors.AccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.fromCameraScan) strings.rescanShort else strings.scanShort,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubeColors.TextPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                                )
                            )
                            .clickable(enabled = !uiState.isSolving) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSolve()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.isSolving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.verifyAndSolve,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isTabletLandscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                netContent(Modifier.weight(1.7f).fillMaxHeight())
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    paletteDockContent()
                }
            }
        } else {
            netContent(Modifier.weight(1f).fillMaxWidth())
            Box(modifier = Modifier.padding(bottom = 14.dp)) {
                paletteDockContent()
            }
        }
    }
}

@Composable
private fun FaceGrid(
    face: CubeFace,
    cubeState: CubeState,
    clearedIndices: Set<Int>,
    lowConfidence: Set<Int>,
    cellSize: Dp,
    cellGap: Dp,
    facePad: Dp
) {
    val n = cubeState.size
    val cellRadius = when (n) {
        2 -> 6.dp
        4 -> 3.dp
        5 -> 2.dp
        6, 7 -> 1.5.dp
        else -> 4.dp
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(CubeColors.CubeNetFrameBg)
            .border(1.dp, CubeColors.CubeNetFrameBorder, RoundedCornerShape(8.dp))
            .padding(facePad)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
            for (r in 0 until n) {
                Row(horizontalArrangement = Arrangement.spacedBy(cellGap)) {
                    for (c in 0 until n) {
                        val local = face.netDisplayToCanonicalLocal(r, c, n)
                        val globalIdx = face.offset(n) + local
                        val isCleared = globalIdx in clearedIndices
                        val color = cubeState.get(globalIdx)
                        val isCenter = CubeFace.hasFixedCenter(n) && local == CubeFace.centerLocalIndex(n)
                        val isLowConf = !isCleared && globalIdx in lowConfidence

                        Box(
                            modifier = Modifier
                                .size(cellSize)
                                .clip(RoundedCornerShape(cellRadius))
                                .background(if (isCleared) CubeColors.BlankStickerBg else color.composeColor)
                                .then(
                                    when {
                                        isLowConf -> Modifier.border(
                                            width = 2.dp,
                                            color = CubeColors.AccentAmber,
                                            shape = RoundedCornerShape(cellRadius)
                                        )
                                        isCleared -> Modifier.border(
                                            width = 1.dp,
                                            color = CubeColors.BlankStickerBorder,
                                            shape = RoundedCornerShape(cellRadius)
                                        )
                                        else -> Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isCenter) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = if (color.useDarkContent) {
                                        Color(0x660F172A)
                                    } else Color(0x88FFFFFF),
                                    modifier = Modifier.size((cellSize.value * 0.42f).dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
