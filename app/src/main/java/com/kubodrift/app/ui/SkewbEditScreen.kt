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
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors

@Composable
fun SkewbEditScreen(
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
    val counts = uiState.skewbEditState.colorCounts()
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val zoomedScale = 1.65f
    var isZoomed by remember { mutableStateOf(false) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedZoom by animateFloatAsState(
        targetValue = if (isZoomed) zoomedScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "SkewbEditNetZoom"
    )
    val effectivePan by animateOffsetAsState(
        targetValue = if (isZoomed) panOffset else Offset.Zero,
        animationSpec = if (isDragging) snap() else spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "SkewbEditNetPan"
    )
    val latestIsZoomed by rememberUpdatedState(isZoomed)
    val latestZoom by rememberUpdatedState(animatedZoom)
    val latestEffectivePan by rememberUpdatedState(effectivePan)
    val latestPanOffset by rememberUpdatedState(panOffset)
    val latestHapticActive by rememberUpdatedState(uiState.uiHapticActive)
    val latestOnPaint by rememberUpdatedState(onPaintSticker)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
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
                onClick = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                iconSize = 19.dp,
                tint = CubeColors.TextSecondary,
                clickEffect = IconClickEffect.SHAKE_WIGGLE,
                onClick = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onReset()
                }
            )
        }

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

        val netContent: @Composable (Modifier) -> Unit = { netMod ->
            BoxWithConstraints(modifier = netMod.clipToBounds(), contentAlignment = Alignment.Center) {
                val density = LocalDensity.current
                val gapDp = 8.dp
                val maxFaceW = (maxWidth - gapDp * 3) / 4f
                val maxFaceH = (maxHeight - 20.dp - gapDp * 2) / 3f
                val faceSize = minOf(maxFaceW, maxFaceH).coerceAtLeast(62.dp)
                val faceSizePx = with(density) { faceSize.toPx() }
                val gapPx = with(density) { gapDp.toPx() }
                val padPx = with(density) { 3.dp.toPx() }
                val netW = faceSizePx * 4f + gapPx * 3f
                val netH = faceSizePx * 3f + gapPx * 2f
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
                        .pointerInput(faceSizePx, gapPx, padPx, maxPanX, maxPanY) {
                            val faceStride = faceSizePx + gapPx
                            val innerSize = (faceSizePx - 2f * padPx).coerceAtLeast(1f)

                            fun toNetLocal(pos: Offset): Offset = Offset(
                                x = (pos.x - size.width * 0.5f - latestEffectivePan.x) / latestZoom + netW * 0.5f,
                                y = (pos.y - size.height * 0.5f - latestEffectivePan.y) / latestZoom + netH * 0.5f
                            )

                            fun findFaceSlot(pt: Offset): Triple<CubeFace, Int, Int>? =
                                faceSlots.firstOrNull { (_, col, row) ->
                                    val fx = col * faceStride
                                    val fy = row * faceStride
                                    pt.x in fx..(fx + faceSizePx) && pt.y in fy..(fy + faceSizePx)
                                }

                            fun hitTestSticker(pt: Offset): Int {
                                val (face, col, row) = findFaceSlot(pt) ?: return -1
                                val fx = col * faceStride
                                val fy = row * faceStride
                                val lx = pt.x - fx - padPx
                                val ly = pt.y - fy - padPx
                                if (lx < 0f || ly < 0f || lx > innerSize || ly > innerSize) return -1
                                val nx = (lx / innerSize).coerceIn(0f, 1f)
                                val ny = (ly / innerSize).coerceIn(0f, 1f)
                                val displayLocal = when {
                                    kotlin.math.abs(nx - 0.5f) + kotlin.math.abs(ny - 0.5f) <= 0.5f -> 0
                                    nx < 0.5f && ny < 0.5f -> 1
                                    nx >= 0.5f && ny < 0.5f -> 2
                                    nx < 0.5f && ny >= 0.5f -> 3
                                    else -> 4
                                }
                                val canonicalLocal = SkewbState.netDisplayToCanonicalLocal(face, displayLocal)
                                return SkewbState.faceOffset(face) + canonicalLocal
                            }

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val localDown = toNetLocal(down.position)
                                val startedInsideFace = findFaceSlot(localDown) != null

                                if (!startedInsideFace && latestIsZoomed) {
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
                            verticalArrangement = Arrangement.spacedBy(gapDp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                                Spacer(modifier = Modifier.size(faceSize))
                                SkewbFaceTile(CubeFace.B, uiState, faceSize)
                                Spacer(modifier = Modifier.size(faceSize))
                                Spacer(modifier = Modifier.size(faceSize))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                                for (face in listOf(CubeFace.L, CubeFace.U, CubeFace.R, CubeFace.D)) {
                                    SkewbFaceTile(face, uiState, faceSize)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(gapDp)) {
                                Spacer(modifier = Modifier.size(faceSize))
                                SkewbFaceTile(CubeFace.F, uiState, faceSize)
                                Spacer(modifier = Modifier.size(faceSize))
                                Spacer(modifier = Modifier.size(faceSize))
                            }
                        }
                    }
                }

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

        val paletteDockContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CubeColors.SurfaceGlass)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(24.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (color in CubeColor.entries) {
                        val count = counts[color] ?: 0
                        val selected = !uiState.isEraserSelected && uiState.skewbSelectedBrush == color
                        val isTarget = count == 5
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectBrush(color)
                                }
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                        ) {
                            val swatchSize by animateDpAsState(
                                targetValue = if (selected) 36.dp else 30.dp,
                                animationSpec = tween(180),
                                label = "SkewbSwatch"
                            )
                            Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(swatchSize)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(color.composeColor)
                                        .then(
                                            if (selected) Modifier.border(2.dp, CubeColors.AccentCyan, RoundedCornerShape(9.dp))
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            null,
                                            tint = if (color.useDarkContent) Color(0xFF0F172A) else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "$count/5",
                                fontSize = 10.sp,
                                color = when {
                                    isTarget -> CubeColors.AccentEmerald
                                    count > 5 -> CubeColors.BannerErrorText
                                    else -> CubeColors.AccentAmber
                                }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CubeColors.SurfaceElevated)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenScan)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CameraAlt, null, tint = CubeColors.AccentCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.scanShort, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = CubeColors.TextPrimary)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)))
                            .clickable(enabled = !uiState.isSolving) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSolve()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (uiState.isSolving) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.verifyAndSolve, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        if (isTabletLandscape) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                netContent(Modifier.weight(1.7f).fillMaxHeight())
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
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
private fun SkewbFaceTile(
    face: CubeFace,
    uiState: MainUiState,
    faceSize: Dp
) {
    val frameBg = CubeColors.CubeNetFrameBg
    val frameBorder = CubeColors.CubeNetFrameBorder
    val blankBg = CubeColors.BlankStickerBg
    val blankBorder = CubeColors.BlankStickerBorder
    val amber = CubeColors.AccentAmber
    val base = SkewbState.faceOffset(face)

    Box(
        modifier = Modifier
            .size(faceSize)
            .clip(RoundedCornerShape(8.dp))
            .background(frameBg)
            .border(1.dp, frameBorder, RoundedCornerShape(8.dp))
            .padding(3.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val gap = 2.dp.toPx()

            fun drawPoly(displayLocal: Int, pts: List<Offset>) {
                val canonicalLocal = SkewbState.netDisplayToCanonicalLocal(face, displayLocal)
                val gIdx = base + canonicalLocal
                val isCleared = gIdx in uiState.skewbEditClearedIndices
                val isLowConf = !isCleared && gIdx in uiState.lowConfidenceIndices
                val color = if (isCleared) blankBg else uiState.skewbEditState.get(gIdx).composeColor
                val cx = pts.map { it.x }.average().toFloat()
                val cy = pts.map { it.y }.average().toFloat()
                val path = Path().apply {
                    pts.forEachIndexed { idx, pt ->
                        val dx = pt.x - cx
                        val dy = pt.y - cy
                        val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
                        val shrink = ((len - gap) / len).coerceIn(0.65f, 1f)
                        val x = cx + dx * shrink
                        val y = cy + dy * shrink
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                    close()
                }
                drawPath(path, color = color)
                if (isLowConf) {
                    drawPath(path, amber, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
                } else if (isCleared) {
                    drawPath(path, blankBorder, style = Stroke(1.dp.toPx(), join = StrokeJoin.Round))
                }
            }

            // 0: Center diamond
            drawPoly(0, listOf(Offset(w * 0.5f, 0f), Offset(w, h * 0.5f), Offset(w * 0.5f, h), Offset(0f, h * 0.5f)))
            // 1..4: Corner triangles
            drawPoly(1, listOf(Offset(0f, 0f), Offset(w * 0.5f, 0f), Offset(0f, h * 0.5f)))
            drawPoly(2, listOf(Offset(w * 0.5f, 0f), Offset(w, 0f), Offset(w, h * 0.5f)))
            drawPoly(3, listOf(Offset(0f, h * 0.5f), Offset(0f, h), Offset(w * 0.5f, h)))
            drawPoly(4, listOf(Offset(w, h * 0.5f), Offset(w, h), Offset(w * 0.5f, h)))
        }
    }
}
