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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import kotlin.math.sqrt

private data class TriHitTarget(
    val globalIndex: Int,
    val p0: Offset,
    val p1: Offset,
    val p2: Offset
)

/**
 * Interactive unfolded Triforce 4-face Pyraminx manual color editor:
 *         /\       /\
 *        / L\     / R\
 *       /____\___/____\
 *             \F/   (Center F inverted, surrounded by L, R, D? No:
 *                    Classic upright F in center, L on left, R on right, D below!)
 */
@Composable
fun PyraminxEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSelectBrush: (PyraminxColor) -> Unit,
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
    val counts = uiState.pyraminxEditState.colorCounts()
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
        label = "PyraEditNetZoom"
    )
    val effectivePan by animateOffsetAsState(
        targetValue = if (isZoomed) panOffset else Offset.Zero,
        animationSpec = if (isDragging) snap() else spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "PyraEditNetPan"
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
            BoxWithConstraints(
                modifier = netMod.clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                val hPx = with(density) { (maxHeight - 16.dp).toPx() }
                val sqrt3 = sqrt(3f)
                // Layout: 2x2 grid of upright equilateral triangles (top row: L, R; bottom row: F, D)
                val gap = with(density) { 18.dp.toPx() }
                val labelH = with(density) { 22.dp.toPx() }
                val maxSideByW = (wPx - gap * 1.5f) / 2f
                val maxSideByH = ((hPx - gap - labelH * 2f) / 2f) / (sqrt3 * 0.5f)
                val side = minOf(maxSideByW, maxSideByH).coerceAtLeast(with(density) { 100.dp.toPx() })
                val triH = side * sqrt3 * 0.5f
                val faceGrid = listOf(
                    listOf(PyraminxFace.F, PyraminxFace.R),
                    listOf(PyraminxFace.L, PyraminxFace.D)
                )

                val totalW = side * 2f + gap
                val totalH = triH * 2f + gap + labelH * 2f
                val maxPanX = (totalW * (zoomedScale - 1f) * 0.58f).coerceAtLeast(0f)
                val maxPanY = (totalH * (zoomedScale - 1f) * 0.58f).coerceAtLeast(0f)
                val hitTargets = remember(side, triH, gap, labelH) {
                    buildTriforceTargets(faceGrid, side, triH, gap, labelH)
                }
                val outerFaceTris = remember(side, triH, gap, labelH) {
                    buildList {
                        for (row in 0..1) {
                            for (col in 0..1) {
                                val x0 = col * (side + gap)
                                val y0 = row * (triH + gap + labelH) + labelH
                                add(Triple(Offset(x0 + side * 0.5f, y0), Offset(x0, y0 + triH), Offset(x0 + side, y0 + triH)))
                            }
                        }
                    }
                }
                val frameBg = CubeColors.CubeNetFrameBg
                val blankBg = CubeColors.BlankStickerBg
                val blankBorder = CubeColors.BlankStickerBorder
                val amber = CubeColors.AccentAmber
                val labelColor = CubeColors.TextSecondary

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(side, triH, gap, labelH, maxPanX, maxPanY) {
                            fun toNetLocal(pos: Offset): Offset = Offset(
                                x = (pos.x - size.width * 0.5f - latestEffectivePan.x) / latestZoom + totalW * 0.5f,
                                y = (pos.y - size.height * 0.5f - latestEffectivePan.y) / latestZoom + totalH * 0.5f
                            )

                            fun isInsideAnyFace(pt: Offset): Boolean =
                                outerFaceTris.any { (a, b, c) -> pointInTriangle(pt, a, b, c) }

                            fun hitTestSticker(pt: Offset): Int =
                                hitTargets.firstOrNull { pointInTriangle(pt, it.p0, it.p1, it.p2) }?.globalIndex ?: -1

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val localDown = toNetLocal(down.position)
                                val startedInsideFace = isInsideAnyFace(localDown)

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
                        Box(
                            modifier = Modifier
                                .size(
                                    width = with(density) { totalW.toDp() },
                                    height = with(density) { totalH.toDp() }
                                )
                                .graphicsLayer {
                                    scaleX = animatedZoom
                                    scaleY = animatedZoom
                                    translationX = effectivePan.x
                                    translationY = effectivePan.y
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                // Subtle dark triangular backing frame behind each face
                                for (row in 0..1) {
                                    for (col in 0..1) {
                                        val x0 = col * (side + gap)
                                        val y0 = row * (triH + gap + labelH) + labelH
                                        val pad = 5.dp.toPx()
                                        val backPath = Path().apply {
                                            moveTo(x0 + side * 0.5f, y0 - pad)
                                            lineTo(x0 - pad, y0 + triH + pad * 0.6f)
                                            lineTo(x0 + side + pad, y0 + triH + pad * 0.6f)
                                            close()
                                        }
                                        drawPath(backPath, color = frameBg)
                                    }
                                }

                                for (target in hitTargets) {
                                    val isCleared = target.globalIndex in uiState.pyraminxEditClearedIndices
                                    val isLowConf = !isCleared && target.globalIndex in uiState.lowConfidenceIndices
                                    val color = if (isCleared) blankBg else uiState.pyraminxEditState.get(target.globalIndex).composeColor

                                    val cx = (target.p0.x + target.p1.x + target.p2.x) / 3f
                                    val cy = (target.p0.y + target.p1.y + target.p2.y) / 3f
                                    val inset = 0.88f
                                    val path = Path().apply {
                                        moveTo(cx + (target.p0.x - cx) * inset, cy + (target.p0.y - cy) * inset)
                                        lineTo(cx + (target.p1.x - cx) * inset, cy + (target.p1.y - cy) * inset)
                                        lineTo(cx + (target.p2.x - cx) * inset, cy + (target.p2.y - cy) * inset)
                                        close()
                                    }
                                    drawPath(path, color = color)
                                    when {
                                        isLowConf -> drawPath(
                                            path,
                                            color = amber,
                                            style = Stroke(width = 2.dp.toPx(), join = StrokeJoin.Round)
                                        )
                                        isCleared -> drawPath(
                                            path,
                                            color = blankBorder,
                                            style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
                                        )
                                    }
                                }
                            }

                            // Face labels above each triangle
                            for (row in 0..1) {
                                for (col in 0..1) {
                                    val face = faceGrid[row][col]
                                    val xDp = with(density) { (col * (side + gap)).toDp() }
                                    val yDp = with(density) { (row * (triH + gap + labelH)).toDp() }
                                    val wDp = with(density) { side.toDp() }
                                    Box(
                                        modifier = Modifier
                                            .padding(start = xDp, top = yDp)
                                            .width(wDp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = strings.pyraminxFaceLabel(face),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = labelColor
                                        )
                                    }
                                }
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
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (color in PyraminxColor.entries) {
                        val count = counts[color] ?: 0
                        val selected = !uiState.isEraserSelected && uiState.pyraminxSelectedBrush == color
                        val isTarget = count == 9
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectBrush(color)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            val swatchSize by animateDpAsState(
                                targetValue = if (selected) 40.dp else 34.dp,
                                animationSpec = tween(180),
                                label = "PyraSwatchSize"
                            )
                            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    modifier = Modifier
                                        .size(swatchSize)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(color.composeColor)
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, CubeColors.AccentCyan, RoundedCornerShape(10.dp))
                                            else Modifier
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = if (color.useDarkContent) Color(0xFF0F172A) else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "$count/9",
                                fontSize = 11.sp,
                                fontWeight = if (isTarget) FontWeight.SemiBold else FontWeight.Medium,
                                color = when {
                                    isTarget -> CubeColors.AccentEmerald
                                    count > 9 -> CubeColors.BannerErrorText
                                    else -> CubeColors.AccentAmber
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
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
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = null,
                                tint = CubeColors.AccentCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.scanShort,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CubeColors.TextPrimary
                            )
                        }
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
                    modifier = Modifier.weight(1f).fillMaxHeight(),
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

private fun buildTriforceTargets(
    grid: List<List<PyraminxFace>>,
    side: Float,
    triH: Float,
    gap: Float,
    labelH: Float
): List<TriHitTarget> {
    val out = ArrayList<TriHitTarget>(36)
    for (row in 0..1) {
        for (col in 0..1) {
            val face = grid[row][col]
            val x0 = col * (side + gap)
            val y0 = row * (triH + gap + labelH) + labelH
            val top = Offset(x0 + side * 0.5f, y0)
            val bl = Offset(x0, y0 + triH)
            val br = Offset(x0 + side, y0 + triH)
            fun pt(wa: Int, wb: Int, wc: Int): Offset = Offset(
                (top.x * wa + bl.x * wb + br.x * wc) / 3f,
                (top.y * wa + bl.y * wb + br.y * wc) / 3f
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
            for (local in 0 until 9) {
                val (p0, p1, p2) = tris[local]
                out.add(TriHitTarget(face.offset + local, p0, p1, p2))
            }
        }
    }
    return out
}

private fun pointInTriangle(p: Offset, a: Offset, b: Offset, c: Offset): Boolean {
    fun sign(p1: Offset, p2: Offset, p3: Offset): Float =
        (p1.x - p3.x) * (p2.y - p3.y) - (p2.x - p3.x) * (p1.y - p3.y)
    val d1 = sign(p, a, b)
    val d2 = sign(p, b, c)
    val d3 = sign(p, c, a)
    val hasNeg = (d1 < 0f) || (d2 < 0f) || (d3 < 0f)
    val hasPos = (d1 > 0f) || (d2 > 0f) || (d3 > 0f)
    return !(hasNeg && hasPos)
}
