package com.kubodrift.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.Square1MoveAnimationRequest
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1State
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import com.kubodrift.app.ui.theme.LocalCubePalette
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Intuitive dual-mode manual editor for Square-1 (NO camera scan):
 * - Tab 0 (Default, "按转动录入"): Live animated 3D Square-1 viewport + clear physical turn/slice buttons + undo.
 * - Tab 1 ("按块拼装"): Labeled top (U) & bottom (D) disks + explicit 60° corner / 30° edge piece trays.
 */
@Composable
fun Square1EditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSelectActiveLayer: (Boolean) -> Unit,
    onAppendPiece: (Int) -> Unit,
    onRemovePiece: (isTop: Boolean, indexInList: Int) -> Unit,
    onRotateLayer: (isTop: Boolean, delta: Int) -> Unit,
    onSlice: () -> Unit,
    onUndoMove: () -> Unit,
    onToggleEquator: () -> Unit,
    onClearAll: () -> Unit,
    onReset: () -> Unit,
    onSolve: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val isZh = strings.language.resolve() in setOf(AppLanguage.ZH_CN, AppLanguage.ZH_TW)
    val isDark = LocalCubePalette.current.isDark
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp

    var modeTab by remember { mutableIntStateOf(0) } // 0 = By Turns, 1 = By Pieces
    val glController = rememberCubeGlController()
    var localAnim by remember { mutableStateOf<Square1MoveAnimationRequest?>(null) }
    var animNonce by remember { mutableLongStateOf(1L) }

    val topList = uiState.square1EditTopPieces
    val botList = uiState.square1EditBottomPieces
    val topUsed = topList.sumOf { Square1State.PIECES[it].width }
    val botUsed = botList.sumOf { Square1State.PIECES[it].width }
    val placedSet = (topList + botList).toSet()
    val activeTop = uiState.square1EditActiveLayerTop
    val activeRemaining = 12 - (if (activeTop) topUsed else botUsed)
    val layersComplete = topUsed == 12 && botUsed == 12 && uiState.square1EditState.validatePieces() == null
    val canSliceNow = layersComplete && uiState.square1EditState.canSlice()

    fun triggerMove(move: Square1Move, action: () -> Unit) {
        if (!layersComplete) return
        val base = uiState.square1EditState
        localAnim = Square1MoveAnimationRequest(
            id = animNonce++,
            baseState = base,
            move = move,
            durationMs = 200L,
            showArrow = true
        )
        action()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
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
                text = strings.editTitleManual,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = CubeColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (modeTab == 0) {
                InteractiveCircleButton(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = strings.prevStep,
                    size = 40.dp,
                    iconSize = 19.dp,
                    tint = if (uiState.square1EditHistory.isNotEmpty()) CubeColors.TextPrimary else CubeColors.TextMuted,
                    onClick = {
                        if (uiState.square1EditHistory.isNotEmpty()) {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val inv = uiState.square1EditHistory.last().inverse()
                            val base = uiState.square1EditState
                            localAnim = Square1MoveAnimationRequest(
                                id = animNonce++,
                                baseState = base,
                                move = inv,
                                durationMs = 200L,
                                showArrow = true
                            )
                            onUndoMove()
                        }
                    }
                )
            } else {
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
            }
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
                    localAnim = null
                    glController.resetCamera()
                    onReset()
                }
            )
        }

        // Mode toggle capsule
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(CubeColors.SurfaceCard)
                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(20.dp))
                .padding(3.dp)
        ) {
            listOf(fs.editModeTurns, fs.editModePieces).forEachIndexed { idx, label ->
                val selected = modeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(17.dp))
                        .background(if (selected) CubeColors.PillSelectedBg else Color.Transparent)
                        .border(
                            if (selected) 1.dp else 0.dp,
                            if (selected) CubeColors.AccentCyan else Color.Transparent,
                            RoundedCornerShape(17.dp)
                        )
                        .clickable {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            modeTab = idx
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) CubeColors.PillSelectedText else CubeColors.TextSecondary
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = uiState.editErrorMessage != null,
            enter = fadeIn(tween(200)) + expandVertically(tween(220)),
            exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CubeColors.BannerErrorBg)
                    .border(1.dp, CubeColors.BannerErrorBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = uiState.editErrorMessage?.let { strings.formatMessage(it) }.orEmpty(),
                    fontSize = 12.sp,
                    color = CubeColors.BannerErrorText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        val solveButton: @Composable () -> Unit = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .height(50.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (layersComplete) Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))
                        else Brush.horizontalGradient(listOf(CubeColors.SurfaceElevated, CubeColors.SurfaceElevated))
                    )
                    .clickable(enabled = !uiState.isSolving && layersComplete) {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSolve()
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.isSolving) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (layersComplete) Color.White else CubeColors.TextMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (layersComplete) strings.solveNow else "${topUsed + botUsed}/24",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (layersComplete) Color.White else CubeColors.TextMuted
                    )
                }
            }
        }

        if (modeTab == 0) {
            // ---- Tab 0: Intuitive Live 3D Turn Mode ----
            val previewPane: @Composable (Modifier) -> Unit = { mod ->
                val shape = RoundedCornerShape(24.dp)
                Column(
                    modifier = mod
                        .clip(shape)
                        .background(CubeColors.SurfaceCard)
                        .border(1.dp, CubeColors.BorderHairline, shape)
                ) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        Cube3DView(
                            state = CubeState.SOLVED,
                            animationRequest = null,
                            controller = glController,
                            onAnimationFinished = { id -> if (localAnim?.id == id) localAnim = null },
                            framingScale = 1.34f,
                            verticalCenterFraction = 0.50f,
                            horizontalCenterFraction = 0.50f,
                            immediateFraming = true,
                            isLightMode = !isDark,
                            isSquare1 = true,
                            square1State = uiState.square1EditState,
                            square1AnimationRequest = localAnim,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Recenter pill
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(CubeColors.SurfaceGlass)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(15.dp))
                                .clickable { glController.resetCamera() }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ViewInAr,
                                contentDescription = strings.recenter,
                                tint = CubeColors.TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.recenter,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CubeColors.TextSecondary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CubeColors.BorderHairline)
                    )
                    // 1-line orientation guide footer (non-overlapping)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(CubeColors.SurfaceCard)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = fs.editSq1HintTurns,
                            fontSize = 11.sp,
                            color = CubeColors.TextSecondary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val turnsPad: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Compact recent move history strip
                    if (uiState.square1EditHistory.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = fs.editHistoryCount(uiState.square1EditHistory.size),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = CubeColors.AccentCyan
                            )
                            Text(
                                text = uiState.square1EditHistory.takeLast(10).joinToString(" ") { it.notation },
                                style = TextStyle(textDirection = TextDirection.Ltr),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = CubeColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                            )
                        }
                    }

                    // 2-row labeled physical control pad
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Sq1ActionButton(
                                title = "${fs.editSq1TopLayer} ↺",
                                subtitle = "-30°",
                                accent = Color(0xFF94A3B8),
                                enabled = layersComplete,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerMove(Square1Move.Turn(-1, 0)) { onRotateLayer(true, -1) }
                            }
                            Sq1ActionButton(
                                title = if (canSliceNow) fs.editSq1Slice else fs.editSq1SliceBlocked,
                                subtitle = if (canSliceNow) "180°" else "!",
                                accent = if (canSliceNow) CubeColors.AccentAmber else CubeColors.TextMuted,
                                enabled = canSliceNow,
                                highlight = canSliceNow,
                                modifier = Modifier.weight(1.15f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                triggerMove(Square1Move.Slice, onSlice)
                            }
                            Sq1ActionButton(
                                title = "${fs.editSq1TopLayer} ↻",
                                subtitle = "+30°",
                                accent = Color(0xFF94A3B8),
                                enabled = layersComplete,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerMove(Square1Move.Turn(1, 0)) { onRotateLayer(true, 1) }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Sq1ActionButton(
                                title = "${fs.editSq1BotLayer} ↺",
                                subtitle = "-30°",
                                accent = Color(0xFFFACC15),
                                enabled = layersComplete,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerMove(Square1Move.Turn(0, -1)) { onRotateLayer(false, -1) }
                            }
                            Sq1ActionButton(
                                title = fs.editSq1Equator,
                                subtitle = if (uiState.square1EditEquatorFlipped) fs.editSq1EquatorFlipped else fs.editSq1EquatorNormal,
                                accent = if (uiState.square1EditEquatorFlipped) CubeColors.AccentAmber else CubeColors.AccentCyan,
                                enabled = true,
                                highlight = uiState.square1EditEquatorFlipped,
                                modifier = Modifier.weight(1.15f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleEquator()
                            }
                            Sq1ActionButton(
                                title = "${fs.editSq1BotLayer} ↻",
                                subtitle = "+30°",
                                accent = Color(0xFFFACC15),
                                enabled = layersComplete,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                triggerMove(Square1Move.Turn(0, 1)) { onRotateLayer(false, 1) }
                            }
                        }
                    }

                    solveButton()
                }
            }

            if (isTabletLandscape) {
                Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    previewPane(Modifier.weight(1.2f).fillMaxHeight().padding(bottom = 12.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        turnsPad()
                    }
                }
            } else {
                previewPane(Modifier.fillMaxWidth().weight(1f))
                Spacer(modifier = Modifier.height(10.dp))
                turnsPad()
            }
        } else {
            // ---- Tab 1: Explicit Piece Assembly Disks ----
            val topLayerStarts = if (layersComplete) uiState.square1EditState.layerPieces(isTop = true) else null
            val botLayerStarts = if (layersComplete) uiState.square1EditState.layerPieces(isTop = false) else null
            val botDiskLabel = if (isZh) "底层 D（俯视透视）· $botUsed/12" else "Bottom D (top-down) · $botUsed/12"

            val disksSection: @Composable (Modifier) -> Unit = { mod ->
                Column(modifier = mod, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isZh) "青点为起点(+15°)，按逆时针排列；点已放块可拆下" else "Cyan dot = start (+15°), CCW order; tap placed piece to remove",
                        fontSize = 10.5.sp,
                        color = CubeColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Square1LayerDisk(
                                label = "${fs.editSq1TopLayer} · $topUsed/12",
                                pieces = topList,
                                pieceStarts = topLayerStarts,
                                isTop = true,
                                isZh = isZh,
                                isActive = activeTop,
                                onSelectDisk = { onSelectActiveLayer(true) },
                                onTapPiece = { idx ->
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRemovePiece(true, idx)
                                },
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Sq1MicroRotateButton(
                                    label = "↺ -30°",
                                    enabled = layersComplete,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRotateLayer(true, -1)
                                }
                                Sq1MicroRotateButton(
                                    label = "↻ +30°",
                                    enabled = layersComplete,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRotateLayer(true, 1)
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Square1LayerDisk(
                                label = botDiskLabel,
                                pieces = botList,
                                pieceStarts = botLayerStarts,
                                isTop = false,
                                isZh = isZh,
                                isActive = !activeTop,
                                onSelectDisk = { onSelectActiveLayer(false) },
                                onTapPiece = { idx ->
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRemovePiece(false, idx)
                                },
                                modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Sq1MicroRotateButton(
                                    label = "↺ -30°",
                                    enabled = layersComplete,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRotateLayer(false, -1)
                                }
                                Sq1MicroRotateButton(
                                    label = "↻ +30°",
                                    enabled = layersComplete,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onRotateLayer(false, 1)
                                }
                            }
                        }
                    }
                }
            }

            val pieceControlsSection: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Explicit Equator status toggle pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (uiState.square1EditEquatorFlipped) CubeColors.AccentAmber.copy(alpha = 0.2f) else CubeColors.SurfaceCard)
                                .border(
                                    1.dp,
                                    if (uiState.square1EditEquatorFlipped) CubeColors.AccentAmber else CubeColors.BorderHairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onToggleEquator()
                                }
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "${fs.editSq1Equator}: ${if (uiState.square1EditEquatorFlipped) fs.editSq1EquatorFlipped else fs.editSq1EquatorNormal}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.square1EditEquatorFlipped) CubeColors.AccentAmber else CubeColors.TextPrimary
                            )
                        }
                    }

                    // Spacious 2x4 piece trays with 60° kite (corner) & 30° wedge (edge) Canvas icons
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = fs.editSq1CornersLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CubeColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        for (rowIds in (0..7).chunked(4)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (pid in rowIds) {
                                    PieceTrayButton(
                                        pid = pid,
                                        isTopLayerTarget = activeTop,
                                        placed = pid in placedSet,
                                        canFit = activeRemaining >= 2,
                                        onClick = {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onAppendPiece(pid)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = fs.editSq1EdgesLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CubeColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        for (rowIds in (8..15).chunked(4)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (pid in rowIds) {
                                    PieceTrayButton(
                                        pid = pid,
                                        isTopLayerTarget = activeTop,
                                        placed = pid in placedSet,
                                        canFit = activeRemaining >= 1,
                                        onClick = {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onAppendPiece(pid)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    solveButton()
                }
            }

            if (isTabletLandscape) {
                Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(modifier = Modifier.weight(1.25f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        disksSection(Modifier.fillMaxWidth())
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        pieceControlsSection()
                    }
                }
            } else {
                disksSection(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    pieceControlsSection()
                }
            }
        }
    }
}

@Composable
private fun Sq1ActionButton(
    title: String,
    subtitle: String,
    accent: Color,
    enabled: Boolean,
    highlight: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(54.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlight) accent.copy(alpha = 0.20f) else CubeColors.SurfaceElevated)
            .border(
                width = if (highlight) 1.5.dp else 1.dp,
                color = if (highlight) accent else accent.copy(alpha = 0.42f),
                shape = RoundedCornerShape(14.dp)
            )
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (highlight) accent else CubeColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) accent else CubeColors.TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun Sq1MicroRotateButton(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(CubeColors.SurfaceCard)
            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(9.dp))
            .alpha(if (enabled) 1f else 0.4f)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = CubeColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun Square1LayerDisk(
    label: String,
    pieces: List<Int>,
    pieceStarts: List<Pair<Int, Int>>?,
    isTop: Boolean,
    isZh: Boolean,
    isActive: Boolean,
    onSelectDisk: () -> Unit,
    onTapPiece: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(CubeColors.SurfaceCard)
            .border(
                width = if (isActive) 2.dp else 1.dp,
                color = if (isActive) CubeColors.AccentCyan else CubeColors.BorderHairline,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onSelectDisk)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isActive) CubeColors.AccentCyan else CubeColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(pieces, pieceStarts, isActive) {
                    detectTapGestures { pos ->
                        onSelectDisk()
                        val cx = size.width * 0.5f
                        val cy = size.height * 0.5f
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val r = hypot(dx, dy)
                        val maxR = minOf(size.width, size.height) * 0.44f
                        if (r > maxR * 0.14f && r < maxR * 1.15f) {
                            var angDeg = Math.toDegrees(atan2(dx.toDouble(), dy.toDouble()))
                            if (angDeg < 0.0) angDeg += 360.0
                            val rel = ((angDeg - 15.0 + 360.0) % 360.0)
                            val slot = (rel / 30.0).toInt().coerceIn(0, 11)
                            if (pieceStarts != null && pieceStarts.size == pieces.size) {
                                for (i in pieceStarts.indices) {
                                    val (pid, startSlot) = pieceStarts[i]
                                    val w = Square1State.PIECES[pid].width
                                    val hit = (0 until w).any { off -> (startSlot + off) % 12 == slot }
                                    if (hit) {
                                        onTapPiece(i)
                                        break
                                    }
                                }
                            } else {
                                var s = 0
                                for (i in pieces.indices) {
                                    val w = Square1State.PIECES[pieces[i]].width
                                    if (slot in s until (s + w)) {
                                        onTapPiece(i)
                                        break
                                    }
                                    s += w
                                }
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val baseR = minOf(size.width, size.height) * 0.30f
                val outerBandR = baseR * 1.20f
                val tipR = baseR * 1.16f
                val strokeDark = Color(0xFF0F172A)

                fun ptAt(r: Float, deg: Double): Offset {
                    val rad = deg * PI / 180.0
                    return Offset(cx + (r * sin(rad)).toFloat(), cy + (r * cos(rad)).toFloat())
                }

                // Draw dashed placeholder wedges for unfilled slots
                val renderPairs: List<Pair<Int, Int>> = if (pieceStarts != null && pieceStarts.size == pieces.size) {
                    pieceStarts
                } else {
                    var cursor = 0
                    pieces.map { pid ->
                        val p = pid to cursor
                        cursor += Square1State.PIECES[pid].width
                        p
                    }
                }
                val occupied = BooleanArray(12)
                for ((pid, startSlot) in renderPairs) {
                    val w = Square1State.PIECES[pid].width
                    for (off in 0 until w) occupied[(startSlot + off) % 12] = true
                }
                for (slot in 0 until 12) {
                    if (occupied[slot]) continue
                    val a0 = 15.0 + slot * 30.0
                    val a1 = a0 + 30.0
                    val p = Path().apply {
                        moveTo(cx, cy)
                        val v0 = ptAt(baseR, a0)
                        val v1 = ptAt(baseR, a1)
                        lineTo(v0.x, v0.y)
                        lineTo(v1.x, v1.y)
                        close()
                    }
                    drawPath(p, Color(0x1894A3B8))
                    drawPath(
                        p,
                        Color(0x4494A3B8),
                        style = Stroke(width = 1.4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
                    )
                }

                // Draw pieces at their true startSlot (accurately handles seam-straddling corners)
                for ((pid, startSlot) in renderPairs) {
                    val info = Square1State.PIECES[pid]
                    val aStart = 15.0 + startSlot * 30.0
                    val aMid = aStart + if (info.isCorner) 30.0 else 15.0
                    val aEnd = aStart + info.width * 30.0
                    val leftCol = if (isTop) info.meshLeftColor.composeColor else (info.meshRightColor ?: info.meshLeftColor).composeColor
                    val rightCol = if (isTop) (info.meshRightColor ?: info.meshLeftColor).composeColor else info.meshLeftColor.composeColor

                    if (info.isCorner) {
                        val p0 = ptAt(baseR, aStart)
                        val pT = ptAt(tipR, aMid)
                        val p1 = ptAt(baseR, aEnd)
                        val capPath = Path().apply {
                            moveTo(cx, cy); lineTo(p0.x, p0.y); lineTo(pT.x, pT.y); lineTo(p1.x, p1.y); close()
                        }
                        drawPath(capPath, info.capColor.composeColor)
                        drawPath(capPath, strokeDark, style = Stroke(width = 2.0f, join = StrokeJoin.Round))

                        val s0 = ptAt(outerBandR, aStart)
                        val sT = ptAt(tipR * 1.15f, aMid)
                        val s1 = ptAt(outerBandR, aEnd)
                        val leftRim = Path().apply {
                            moveTo(p0.x, p0.y); lineTo(pT.x, pT.y); lineTo(sT.x, sT.y); lineTo(s0.x, s0.y); close()
                        }
                        val rightRim = Path().apply {
                            moveTo(pT.x, pT.y); lineTo(p1.x, p1.y); lineTo(s1.x, s1.y); lineTo(sT.x, sT.y); close()
                        }
                        drawPath(leftRim, leftCol)
                        drawPath(leftRim, strokeDark, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
                        drawPath(rightRim, rightCol)
                        drawPath(rightRim, strokeDark, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
                    } else {
                        val p0 = ptAt(baseR, aStart)
                        val p1 = ptAt(baseR, aEnd)
                        val capPath = Path().apply {
                            moveTo(cx, cy); lineTo(p0.x, p0.y); lineTo(p1.x, p1.y); close()
                        }
                        drawPath(capPath, info.capColor.composeColor)
                        drawPath(capPath, strokeDark, style = Stroke(width = 2.0f, join = StrokeJoin.Round))

                        val s0 = ptAt(outerBandR, aStart)
                        val s1 = ptAt(outerBandR, aEnd)
                        val rim = Path().apply {
                            moveTo(p0.x, p0.y); lineTo(p1.x, p1.y); lineTo(s1.x, s1.y); lineTo(s0.x, s0.y); close()
                        }
                        drawPath(rim, info.meshLeftColor.composeColor)
                        drawPath(rim, strokeDark, style = Stroke(width = 1.4f, join = StrokeJoin.Round))
                    }
                }

                // Slice seam dashed line (+15° .. +195°)
                val seamA = ptAt(outerBandR * 1.13f, 15.0)
                val seamB = ptAt(outerBandR * 1.13f, 195.0)
                drawLine(
                    color = Color(0xFF38BDF8),
                    start = seamA,
                    end = seamB,
                    strokeWidth = 2.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 5f))
                )

                // Cyan start dot (+15°) + CCW arc arrow pointing toward +45°
                val startDot = ptAt(outerBandR * 1.11f, 15.0)
                drawCircle(color = Color(0xFF0EA5E9), radius = 4.2f, center = startDot)
                drawCircle(color = Color.White, radius = 1.6f, center = startDot)

                val arcR = outerBandR * 1.15f
                val arrowPath = Path().apply {
                    val p0 = ptAt(arcR, 21.0)
                    moveTo(p0.x, p0.y)
                    for (deg in 25..48 step 4) {
                        val p = ptAt(arcR, deg.toDouble())
                        lineTo(p.x, p.y)
                    }
                }
                drawPath(arrowPath, Color(0xFF0EA5E9), style = Stroke(width = 2.0f, join = StrokeJoin.Round))
                val tip = ptAt(arcR, 50.0)
                val w1 = ptAt(arcR - 4.5f, 41.0)
                val w2 = ptAt(arcR + 4.5f, 41.0)
                val head = Path().apply {
                    moveTo(tip.x, tip.y); lineTo(w1.x, w1.y); lineTo(w2.x, w2.y); close()
                }
                drawPath(head, Color(0xFF0EA5E9))
            }

            // Compass labels (B top, F bottom, L left, R right)
            val compassColor = CubeColors.TextMuted
            Text(
                text = if (isZh) "后" else "B",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = compassColor,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 1.dp)
            )
            Text(
                text = if (isZh) "前" else "F",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = compassColor,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp)
            )
            Text(
                text = if (isZh) "左" else "L",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = compassColor,
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 1.dp)
            )
            Text(
                text = if (isZh) "右" else "R",
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = compassColor,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 1.dp)
            )
        }
    }
}

@Composable
private fun PieceTrayButton(
    pid: Int,
    isTopLayerTarget: Boolean,
    placed: Boolean,
    canFit: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = Square1State.PIECES[pid]
    val enabled = !placed && canFit
    val leftCol = if (isTopLayerTarget) info.meshLeftColor.composeColor else (info.meshRightColor ?: info.meshLeftColor).composeColor
    val rightCol = if (isTopLayerTarget) (info.meshRightColor ?: info.meshLeftColor).composeColor else info.meshLeftColor.composeColor

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (placed) Color.Transparent else CubeColors.SurfaceElevated)
            .border(1.dp, if (placed) CubeColors.BorderHairline.copy(alpha = 0.35f) else CubeColors.BorderHairline, RoundedCornerShape(10.dp))
            .alpha(if (placed) 0.38f else if (canFit) 1f else 0.55f)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (placed) {
            Box(modifier = Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = null, tint = CubeColors.AccentEmerald, modifier = Modifier.size(15.dp))
            }
        } else {
            Canvas(modifier = Modifier.size(width = 28.dp, height = 22.dp)) {
                val cx = size.width * 0.5f
                val botY = size.height * 0.88f
                val outline = Color(0xFF0F172A)
                val stroke = Stroke(width = 1.3f, join = StrokeJoin.Round)
                if (info.isCorner) {
                    // 60° kite wedge with cap + two outer side bands
                    val apex = Offset(cx, botY)
                    val pL = Offset(cx - 10f, botY - 12f)
                    val pT = Offset(cx, botY - 16f)
                    val pR = Offset(cx + 10f, botY - 12f)
                    val cap = Path().apply {
                        moveTo(apex.x, apex.y); lineTo(pL.x, pL.y); lineTo(pT.x, pT.y); lineTo(pR.x, pR.y); close()
                    }
                    drawPath(cap, info.capColor.composeColor)
                    drawPath(cap, outline, style = stroke)

                    val sL = Offset(cx - 12.5f, botY - 16f)
                    val sT = Offset(cx, botY - 20f)
                    val sR = Offset(cx + 12.5f, botY - 16f)
                    val rimL = Path().apply {
                        moveTo(pL.x, pL.y); lineTo(pT.x, pT.y); lineTo(sT.x, sT.y); lineTo(sL.x, sL.y); close()
                    }
                    val rimR = Path().apply {
                        moveTo(pT.x, pT.y); lineTo(pR.x, pR.y); lineTo(sR.x, sR.y); lineTo(sT.x, sT.y); close()
                    }
                    drawPath(rimL, leftCol)
                    drawPath(rimL, outline, style = stroke)
                    drawPath(rimR, rightCol)
                    drawPath(rimR, outline, style = stroke)
                } else {
                    // 30° narrow triangle wedge with cap + 1 outer side band
                    val apex = Offset(cx, botY)
                    val pL = Offset(cx - 5.5f, botY - 13f)
                    val pR = Offset(cx + 5.5f, botY - 13f)
                    val cap = Path().apply {
                        moveTo(apex.x, apex.y); lineTo(pL.x, pL.y); lineTo(pR.x, pR.y); close()
                    }
                    drawPath(cap, info.capColor.composeColor)
                    drawPath(cap, outline, style = stroke)

                    val sL = Offset(cx - 7.5f, botY - 18f)
                    val sR = Offset(cx + 7.5f, botY - 18f)
                    val rim = Path().apply {
                        moveTo(pL.x, pL.y); lineTo(pR.x, pR.y); lineTo(sR.x, sR.y); lineTo(sL.x, sL.y); close()
                    }
                    drawPath(rim, info.meshLeftColor.composeColor)
                    drawPath(rim, outline, style = stroke)
                }
            }
        }
        Text(
            text = info.code,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = CubeColors.TextSecondary,
            maxLines = 1
        )
    }
}
