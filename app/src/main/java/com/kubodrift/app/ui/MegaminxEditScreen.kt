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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.megaminx.MegaminxColor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private class MegaFaceLayout(
    val face: MegaminxFace,
    val center: Offset,
    val verts: List<Offset>,
    val stickerPolys: List<List<Offset>> // length 11: 0=center, 1,3,5,7,9=corners, 2,4,6,8,10=edges
)

private fun buildMegaFaceLayout(
    face: MegaminxFace,
    center: Offset,
    radius: Float,
    rotationRad: Float
): MegaFaceLayout {
    val raw = MegaminxFace.faceVertices2D(face)
    val maxR = raw.maxOf { (u, v) -> hypot(u, v) }.coerceAtLeast(1e-4f)
    val scale = radius / maxR
    val cosR = cos(rotationRad)
    val sinR = sin(rotationRad)
    // Convert (u, v) [+v up] to screen coords [+y down], then rotate by rotationRad
    val verts = raw.map { (u, v) ->
        val sx = u * scale
        val sy = -v * scale
        Offset(
            center.x + sx * cosR - sy * sinR,
            center.y + sx * sinR + sy * cosR
        )
    }
    fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
    val innerR = 0.46f
    val inner = verts.map { lerp(center, it, innerR) }
    val polys = ArrayList<List<Offset>>(11)
    polys.add(inner)
    for (k in 0 until 5) {
        val next = (k + 1) % 5
        val prev = (k + 4) % 5
        val aK = lerp(verts[k], verts[next], 0.30f)
        val bK = lerp(verts[k], verts[prev], 0.30f)
        val bNext = lerp(verts[next], verts[k], 0.30f)
        // Corner k (local 1 + 2k)
        polys.add(listOf(verts[k], aK, inner[k], bK))
        // Edge k (local 2 + 2k)
        polys.add(listOf(aK, bNext, inner[next], inner[k]))
    }
    return MegaFaceLayout(face, center, verts, polys)
}

private fun buildDualStarNet(
    width: Float,
    height: Float,
    sideBySide: Boolean
): List<MegaFaceLayout> {
    val apothemRatio = cos(PI / 5.0).toFloat()
    // Each flower spans ~ (2 + 4 * apothemRatio) * faceR * 1.12 in diameter
    val flowerSpanFactor = 2.0f + 4.0f * apothemRatio * 1.07f
    val pad = 16f
    val faceR: Float
    val upperCenter: Offset
    val lowerCenter: Offset
    if (sideBySide) {
        val availW = (width - pad * 3f) * 0.5f
        val availH = height - pad * 2f
        faceR = (minOf(availW, availH) / flowerSpanFactor).coerceAtLeast(16f)
        upperCenter = Offset(width * 0.26f, height * 0.5f)
        lowerCenter = Offset(width * 0.74f, height * 0.5f)
    } else {
        val availW = width - pad * 2f
        val availH = (height - pad * 3f) * 0.5f
        faceR = (minOf(availW, availH) / flowerSpanFactor).coerceAtLeast(16f)
        upperCenter = Offset(width * 0.5f, height * 0.255f)
        lowerCenter = Offset(width * 0.5f, height * 0.745f)
    }
    val dist = 2.0f * faceR * apothemRatio * 1.06f
    val layouts = ArrayList<MegaFaceLayout>(12)

    fun edgeMidAngle(face: MegaminxFace, edgeIdx: Int, rotRad: Float): Float {
        val raw = MegaminxFace.faceVertices2D(face)
        val a = raw[edgeIdx]
        val b = raw[(edgeIdx + 1) % 5]
        val mx = (a.first + b.first) * 0.5f
        val my = -(a.second + b.second) * 0.5f
        val rx = mx * cos(rotRad) - my * sin(rotRad)
        val ry = mx * sin(rotRad) + my * cos(rotRad)
        return atan2(ry, rx)
    }

    fun addFlower(hub: MegaminxFace, hubCenter: Offset) {
        layouts.add(buildMegaFaceLayout(hub, hubCenter, faceR, 0f))
        for (k in 0 until 5) {
            val nbr = hub.neighbors[k]
            val outAng = edgeMidAngle(hub, k, 0f)
            val nbrCenter = Offset(hubCenter.x + cos(outAng) * dist, hubCenter.y + sin(outAng) * dist)
            val sharedEdgeIdx = nbr.neighbors.indexOf(hub).coerceAtLeast(0)
            val nbrBaseAng = edgeMidAngle(nbr, sharedEdgeIdx, 0f)
            val rot = (outAng + PI.toFloat()) - nbrBaseAng
            layouts.add(buildMegaFaceLayout(nbr, nbrCenter, faceR, rot))
        }
    }

    addFlower(MegaminxFace.U, upperCenter)
    addFlower(MegaminxFace.D, lowerCenter)
    return layouts
}

private fun pointInConvexPoly(p: Offset, poly: List<Offset>): Boolean {
    var pos = false
    var neg = false
    for (i in poly.indices) {
        val a = poly[i]
        val b = poly[(i + 1) % poly.size]
        val cross = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
        if (cross > 1e-3f) pos = true
        if (cross < -1e-3f) neg = true
        if (pos && neg) return false
    }
    return true
}

@Composable
fun MegaminxEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSelectBrush: (MegaminxColor) -> Unit,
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
    val counts = uiState.megaminxEditState.colorCounts()
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val zoomedScale = 2.15f
    var isZoomed by remember { mutableStateOf(false) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedZoom by animateFloatAsState(
        targetValue = if (isZoomed) zoomedScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "MegaminxEditNetZoom"
    )
    val effectivePan by animateOffsetAsState(
        targetValue = if (isZoomed) panOffset else Offset.Zero,
        animationSpec = if (isDragging) snap() else spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "MegaminxEditNetPan"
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
                val wPx = with(density) { maxWidth.toPx() }.coerceAtLeast(100f)
                val hPx = with(density) { maxHeight.toPx() }.coerceAtLeast(100f)
                val layouts = remember(wPx, hPx, isTabletLandscape) {
                    buildDualStarNet(wPx, hPx, sideBySide = isTabletLandscape)
                }
                val maxPanX = (wPx * (zoomedScale - 1f) * 0.56f).coerceAtLeast(0f)
                val maxPanY = (hPx * (zoomedScale - 1f) * 0.56f).coerceAtLeast(0f)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(layouts, maxPanX, maxPanY) {
                            fun toNetLocal(pos: Offset): Offset = Offset(
                                x = (pos.x - size.width * 0.5f - latestEffectivePan.x) / latestZoom + size.width * 0.5f,
                                y = (pos.y - size.height * 0.5f - latestEffectivePan.y) / latestZoom + size.height * 0.5f
                            )

                            fun hitOuterSticker(localPos: Offset): Int? {
                                for (fl in layouts) {
                                    for (s in 1 until 11) {
                                        if (pointInConvexPoly(localPos, fl.stickerPolys[s])) {
                                            return MegaminxState.faceOffset(fl.face) + s
                                        }
                                    }
                                }
                                return null
                            }

                            fun insideAnyFace(localPos: Offset): Boolean =
                                layouts.any { fl -> pointInConvexPoly(localPos, fl.verts) }

                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downLocal = toNetLocal(down.position)
                                val hitIdx = hitOuterSticker(downLocal)
                                val onFace = hitIdx != null || insideAnyFace(downLocal)
                                val panMode = latestIsZoomed && !onFace

                                if (panMode) {
                                    isDragging = true
                                    var curPan = latestPanOffset
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        val d = ch.positionChange()
                                        if (d != Offset.Zero) {
                                            curPan = Offset(
                                                (curPan.x + d.x).coerceIn(-maxPanX, maxPanX),
                                                (curPan.y + d.y).coerceIn(-maxPanY, maxPanY)
                                            )
                                            panOffset = curPan
                                            ch.consume()
                                        }
                                    }
                                    isDragging = false
                                } else {
                                    var lastPainted = -1
                                    if (hitIdx != null) {
                                        lastPainted = hitIdx
                                        if (latestHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnPaint(hitIdx)
                                    }
                                    while (true) {
                                        val ev = awaitPointerEvent()
                                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                        if (!ch.pressed) break
                                        val idx = hitOuterSticker(toNetLocal(ch.position))
                                        if (idx != null && idx != lastPainted) {
                                            lastPainted = idx
                                            if (latestHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnPaint(idx)
                                            ch.consume()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    val emptyColor = CubeColors.SurfaceElevated
                    val strokeDark = Color(0xFF0F172A)
                    val warnColor = CubeColors.AccentAmber
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedZoom
                                scaleY = animatedZoom
                                translationX = effectivePan.x
                                translationY = effectivePan.y
                            }
                    ) {
                        for (fl in layouts) {
                            val faceBase = MegaminxState.faceOffset(fl.face)
                            for (local in 0 until 11) {
                                val idx = faceBase + local
                                val isCleared = local != 0 && idx in uiState.megaminxEditClearedIndices
                                val fillColor = when {
                                    local == 0 -> fl.face.defaultColor.composeColor
                                    isCleared -> emptyColor
                                    else -> uiState.megaminxEditState.get(idx).composeColor
                                }
                                val poly = fl.stickerPolys[local]
                                val path = Path().apply {
                                    moveTo(poly[0].x, poly[0].y)
                                    for (i in 1 until poly.size) lineTo(poly[i].x, poly[i].y)
                                    close()
                                }
                                drawPath(path, fillColor)
                                drawPath(
                                    path,
                                    if (idx in uiState.lowConfidenceIndices) warnColor else strokeDark,
                                    style = Stroke(
                                        width = if (idx in uiState.lowConfidenceIndices) 3.0f else 1.8f,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            // Subtle outer pentagon frame + lock dot on center
                            val outerPath = Path().apply {
                                moveTo(fl.verts[0].x, fl.verts[0].y)
                                for (i in 1 until fl.verts.size) lineTo(fl.verts[i].x, fl.verts[i].y)
                                close()
                            }
                            drawPath(outerPath, strokeDark, style = Stroke(width = 2.6f, join = StrokeJoin.Round))
                            val centerColor = fl.face.defaultColor
                            val dotColor = if (centerColor == MegaminxColor.WHITE || centerColor == MegaminxColor.YELLOW || centerColor == MegaminxColor.BEIGE) {
                                Color(0x660F172A)
                            } else {
                                Color(0x88FFFFFF)
                            }
                            drawCircle(dotColor, radius = 3.2f, center = fl.center)
                        }
                    }
                }
            }
        }

        val controlsContent: @Composable () -> Unit = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Eraser + Zoom quick action row (unified InteractiveCircleButton pair)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val eraserActive = uiState.isEraserSelected
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = strings.eraserLabel,
                        size = 40.dp,
                        iconSize = 19.dp,
                        isActive = eraserActive,
                        activeAccentColor = CubeColors.AccentRose,
                        tint = if (eraserActive) CubeColors.BannerErrorText else CubeColors.TextPrimary,
                        clickEffect = IconClickEffect.POP_BOUNCE,
                        onClick = {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            isZoomed = !isZoomed
                            if (!isZoomed) panOffset = Offset.Zero
                        }
                    )
                }

                // 12-color compact palette (2 rows x 6 swatches with live count / 11)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CubeColors.SurfaceCard)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val allColors = MegaminxColor.entries
                    for (rowIdx in 0 until 2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (colIdx in 0 until 6) {
                                val c = allColors[rowIdx * 6 + colIdx]
                                val selected = !uiState.isEraserSelected && uiState.megaminxSelectedBrush == c
                                val cnt = counts[c] ?: 0
                                val ok = cnt == 11
                                val borderWidth by animateDpAsState(if (selected) 2.5.dp else 1.dp, label = "megaBrush")
                                val darkCheck = c == MegaminxColor.WHITE || c == MegaminxColor.YELLOW || c == MegaminxColor.BEIGE || c == MegaminxColor.LIGHT_GREEN
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) CubeColors.SurfaceElevated else Color.Transparent)
                                        .clickable {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectBrush(c)
                                        }
                                        .padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(c.composeColor)
                                            .border(
                                                borderWidth,
                                                if (selected) CubeColors.AccentCyan else Color(0x440F172A),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (ok) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = if (darkCheck) Color(0xFF0F172A) else Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "$cnt/11",
                                        fontSize = 9.sp,
                                        fontWeight = if (ok) FontWeight.Bold else FontWeight.Medium,
                                        color = if (ok) CubeColors.AccentEmerald else if (cnt > 11) CubeColors.AccentRose else CubeColors.TextMuted
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom CTAs: Camera Scan + Solve
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                            .clickable {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenScan()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = CubeColors.AccentCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.scanShort, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = CubeColors.TextPrimary, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier
                            .height(48.dp)
                            .weight(1.4f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)))
                            .clickable(enabled = !uiState.isSolving) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSolve()
                            },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isSolving) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.solveNow, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }

        if (isTabletLandscape) {
            Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                netContent(Modifier.weight(1.4f).fillMaxHeight())
                Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    controlsContent()
                }
            }
        } else {
            netContent(Modifier.fillMaxWidth().weight(1f))
            Spacer(modifier = Modifier.height(6.dp))
            controlsContent()
        }
    }
}
