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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.ShapeModMoveAnimationRequest
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.theme.CubeColors
import com.kubodrift.app.ui.theme.LocalCubePalette

private val MORPH_GREEN = Color(0xFF16A34A)
private val MORPH_RED = Color(0xFFDC2626)
private val MORPH_BLUE = Color(0xFF2563EB)
private val MORPH_YELLOW = Color(0xFFFACC15)

private data class MorphFaceMeta(
    val face: CubeFace,
    val cwMove: CubeMove,
    val ccwMove: CubeMove,
    val colorA: Color,
    val colorB: Color,
    val zhName: String,
    val enName: String
)

// Exact 2-color pairs meeting at each 3x3 axis center on the physical Reuleaux Mastermorphix mesh
private val MORPH_FACE_META = listOf(
    MorphFaceMeta(CubeFace.U, CubeMove.U, CubeMove.U_PRIME, MORPH_RED, MORPH_BLUE, "上", "U"),
    MorphFaceMeta(CubeFace.R, CubeMove.R, CubeMove.R_PRIME, MORPH_GREEN, MORPH_RED, "右", "R"),
    MorphFaceMeta(CubeFace.F, CubeMove.F, CubeMove.F_PRIME, MORPH_GREEN, MORPH_BLUE, "前", "F"),
    MorphFaceMeta(CubeFace.D, CubeMove.D, CubeMove.D_PRIME, MORPH_GREEN, MORPH_YELLOW, "下", "D"),
    MorphFaceMeta(CubeFace.L, CubeMove.L, CubeMove.L_PRIME, MORPH_BLUE, MORPH_YELLOW, "左", "L"),
    MorphFaceMeta(CubeFace.B, CubeMove.B, CubeMove.B_PRIME, MORPH_RED, MORPH_YELLOW, "后", "B")
)

private data class MorphCornerMeta(
    val slot: Int,
    val code: String,
    val zhDesc: String,
    val enDesc: String,
    val colors: List<Color>,
    val isBigCorner: Boolean
)

// Exact matching of ShapeModMeshBuilder.kt TET_NORMALS:
// F0 (+1,-1,+1) Green, F1 (+1,+1,-1) Red, F2 (-1,+1,+1) Blue, F3 (-1,-1,-1) Yellow
private val MORPH_BIG_CORNERS = listOf(
    MorphCornerMeta(SuperCube3x3State.slotOf(2, 2, 2), "UFR", "绿红蓝", "G·R·B", listOf(MORPH_GREEN, MORPH_RED, MORPH_BLUE), true),
    MorphCornerMeta(SuperCube3x3State.slotOf(2, 0, 0), "DBR", "绿红黄", "G·R·Y", listOf(MORPH_GREEN, MORPH_RED, MORPH_YELLOW), true),
    MorphCornerMeta(SuperCube3x3State.slotOf(0, 2, 0), "UBL", "红蓝黄", "R·B·Y", listOf(MORPH_RED, MORPH_BLUE, MORPH_YELLOW), true),
    MorphCornerMeta(SuperCube3x3State.slotOf(0, 0, 2), "DFL", "绿蓝黄", "G·B·Y", listOf(MORPH_GREEN, MORPH_BLUE, MORPH_YELLOW), true)
)

private val MORPH_SMALL_CORNERS = listOf(
    MorphCornerMeta(SuperCube3x3State.slotOf(2, 0, 2), "DFR", "纯绿", "Green", listOf(MORPH_GREEN), false),
    MorphCornerMeta(SuperCube3x3State.slotOf(2, 2, 0), "UBR", "纯红", "Red", listOf(MORPH_RED), false),
    MorphCornerMeta(SuperCube3x3State.slotOf(0, 2, 2), "UFL", "纯蓝", "Blue", listOf(MORPH_BLUE), false),
    MorphCornerMeta(SuperCube3x3State.slotOf(0, 0, 0), "DBL", "纯黄", "Yellow", listOf(MORPH_YELLOW), false)
)

private val MORPH_ALL_CORNERS = MORPH_BIG_CORNERS + MORPH_SMALL_CORNERS
private val MORPH_CORNER_BY_SLOT = MORPH_ALL_CORNERS.associateBy { it.slot }

private data class MorphEdgeMeta(
    val slot: Int,
    val code: String,
    val color: Color,
    val colorNameZh: String,
    val colorNameEn: String
)

private val MORPH_EDGES = listOf(
    // F0 Green face edges
    MorphEdgeMeta(SuperCube3x3State.slotOf(2, 1, 2), "FR", MORPH_GREEN, "绿", "G"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(1, 0, 2), "DF", MORPH_GREEN, "绿", "G"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(2, 0, 1), "DR", MORPH_GREEN, "绿", "G"),
    // F1 Red face edges
    MorphEdgeMeta(SuperCube3x3State.slotOf(2, 2, 1), "UR", MORPH_RED, "红", "R"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(1, 2, 0), "UB", MORPH_RED, "红", "R"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(2, 1, 0), "BR", MORPH_RED, "红", "R"),
    // F2 Blue face edges
    MorphEdgeMeta(SuperCube3x3State.slotOf(1, 2, 2), "UF", MORPH_BLUE, "蓝", "B"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(0, 2, 1), "UL", MORPH_BLUE, "蓝", "B"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(0, 1, 2), "FL", MORPH_BLUE, "蓝", "B"),
    // F3 Yellow face edges
    MorphEdgeMeta(SuperCube3x3State.slotOf(0, 0, 1), "DL", MORPH_YELLOW, "黄", "Y"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(1, 0, 0), "DB", MORPH_YELLOW, "黄", "Y"),
    MorphEdgeMeta(SuperCube3x3State.slotOf(0, 1, 0), "BL", MORPH_YELLOW, "黄", "Y")
)

private val MORPH_EDGE_BY_SLOT = MORPH_EDGES.associateBy { it.slot }

/**
 * Two-tab manual editor for Mastermorphix ("魔粽", NO camera scan):
 * - Tab 0 ("按转动"): live animated 3D preview + 6-center spin strip + 2-color turn pad.
 * - Tab 1 ("按块拼装"): direct piece swapping for corners (4 big 3-color + 4 small 1-color),
 *   12 single-color edges, and 6 two-color center orientations with parity badge.
 */
@Composable
fun MastermorphixEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onApplyMove: (CubeMove) -> Unit,
    onUndoMove: () -> Unit,
    onPlacePiece: (targetSlot: Int, chosenPieceId: Int) -> Unit,
    onCycleSlotOrientation: (slot: Int) -> Unit,
    onRotateCenter: (CubeFace) -> Unit,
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

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Turns, 1 = Pieces
    var pieceSubTab by remember { mutableIntStateOf(0) } // 0 = Corners, 1 = Edges, 2 = Centers
    var selectedCornerSlot by remember { mutableIntStateOf(MORPH_BIG_CORNERS[0].slot) }
    var selectedEdgeSlot by remember { mutableIntStateOf(MORPH_EDGES[0].slot) }

    val glController = rememberCubeGlController()
    val editState = uiState.shapeModEditState
    val spins = editState.centerSpins()
    val spinSum = spins.sum()
    var localAnim by remember { mutableStateOf<ShapeModMoveAnimationRequest?>(null) }
    var animNonce by remember { mutableLongStateOf(1L) }

    fun triggerMove(move: CubeMove) {
        val base = uiState.shapeModEditState
        localAnim = ShapeModMoveAnimationRequest(
            id = animNonce++,
            baseState = base,
            move = move,
            durationMs = 200L,
            showArrow = true
        )
        onApplyMove(move)
    }

    val solveCta: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .height(48.dp)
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
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.solveNow, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }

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
                    state = editState.toCubeState(),
                    animationRequest = null,
                    controller = glController,
                    onAnimationFinished = { id -> if (localAnim?.id == id) localAnim = null },
                    framingScale = 1.38f,
                    verticalCenterFraction = 0.50f,
                    horizontalCenterFraction = 0.50f,
                    immediateFraming = true,
                    isLightMode = !isDark,
                    isMastermorphix = true,
                    shapeModState = editState,
                    shapeModAnimationRequest = localAnim,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(14.dp))
                        .clickable { glController.resetCamera() }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewInAr,
                        contentDescription = strings.recenter,
                        tint = CubeColors.TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = strings.recenter,
                        fontSize = 10.5.sp,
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CubeColors.SurfaceCard)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (modeTab == 1) {
                        if (isZh) "选槽位 → 点目标块互换，支持尖角与小三角混换" else "Pick slot → tap piece to swap (big & small tips allowed)"
                    } else fs.editMorphHoldGuide,
                    fontSize = 10.5.sp,
                    color = CubeColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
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
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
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
                    tint = if (uiState.shapeModEditHistory.isNotEmpty()) CubeColors.TextPrimary else CubeColors.TextMuted,
                    onClick = {
                        if (uiState.shapeModEditHistory.isNotEmpty()) {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val inv = uiState.shapeModEditHistory.last().inverse()
                            localAnim = ShapeModMoveAnimationRequest(
                                id = animNonce++,
                                baseState = uiState.shapeModEditState,
                                move = inv,
                                durationMs = 200L,
                                showArrow = true
                            )
                            onUndoMove()
                        }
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

        // 2-segment mode capsule
        val modeLabels = if (isZh) listOf("按转动", "按块拼装") else listOf("By Turns", "By Pieces")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(19.dp))
                .background(CubeColors.SurfaceCard)
                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(19.dp))
                .padding(3.dp)
        ) {
            modeLabels.forEachIndexed { idx, label ->
                val selected = modeTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (selected) CubeColors.PillSelectedBg else Color.Transparent)
                        .border(
                            if (selected) 1.dp else 0.dp,
                            if (selected) CubeColors.AccentCyan else Color.Transparent,
                            RoundedCornerShape(16.dp)
                        )
                        .clickable {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            modeTab = idx
                            if (idx == 1) {
                                val flashSlot = when (pieceSubTab) {
                                    0 -> selectedCornerSlot
                                    1 -> selectedEdgeSlot
                                    else -> SuperCube3x3State.centerSlot(MORPH_FACE_META[0].face)
                                }
                                glController.flashShapeModSlot(flashSlot)
                            }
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

        if (modeTab == 0) {
            // ---- Tab 0: Live 3D Turn Pad ----
            val controlsPane: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.shapeModEditHistory.isNotEmpty()) {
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
                                text = fs.editHistoryCount(uiState.shapeModEditHistory.size),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = CubeColors.AccentCyan
                            )
                            Text(
                                text = uiState.shapeModEditHistory.takeLast(12).joinToString(" ") { it.notation },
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

                    // 6-Center Orientation Strip
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = fs.editMorphCenterStripTitle,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CubeColors.TextSecondary,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            for (meta in MORPH_FACE_META) {
                                val spinDeg = spins[meta.face.ordinal] * 90
                                val aligned = spinDeg == 0
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (aligned) CubeColors.SurfaceElevated else CubeColors.BannerWarnBg)
                                        .border(
                                            1.dp,
                                            if (aligned) CubeColors.BorderHairline else CubeColors.AccentAmber,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onRotateCenter(meta.face)
                                        }
                                        .padding(vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    MorphTwoColorDots(meta.colorA, meta.colorB, dotSize = 7.dp)
                                    Text(
                                        text = if (isZh) meta.zhName else meta.enName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (aligned) CubeColors.TextPrimary else CubeColors.AccentAmber
                                    )
                                    Text(
                                        text = "$spinDeg°",
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (aligned) CubeColors.AccentEmerald else CubeColors.AccentAmber
                                    )
                                }
                            }
                        }
                    }

                    // 2-color-coded 6-face turn pad
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (rowMetas in MORPH_FACE_META.chunked(3)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (meta in rowMetas) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(CubeColors.SurfaceElevated)
                                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(13.dp))
                                            .padding(horizontal = 6.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            MorphTwoColorDots(meta.colorA, meta.colorB, dotSize = 8.dp)
                                            Text(
                                                text = if (isZh) "${meta.zhName} ${meta.face.shortCode}" else meta.enName,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CubeColors.TextPrimary,
                                                maxLines = 1
                                            )
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(CubeColors.SurfaceCard)
                                                    .border(1.dp, meta.colorA.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        triggerMove(meta.cwMove)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("↻", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = CubeColors.TextPrimary)
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(34.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(CubeColors.SurfaceCard)
                                                    .border(1.dp, meta.colorB.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        triggerMove(meta.ccwMove)
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text("↺", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = CubeColors.TextPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    solveCta()
                }
            }

            if (isTabletLandscape) {
                Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    previewPane(Modifier.weight(1.2f).fillMaxHeight().padding(bottom = 12.dp))
                    Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        controlsPane()
                    }
                }
            } else {
                previewPane(Modifier.fillMaxWidth().weight(1f))
                Spacer(modifier = Modifier.height(10.dp))
                controlsPane()
            }
        } else {
            // ---- Tab 1: Piece Assembly Mode (Corners / Edges / Centers) ----
            val pieceControls: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 3-way sub-toggle
                    val subTabs = if (isZh) listOf("角块 (8)", "棱块 (12)", "中心 (6)") else listOf("Corners (8)", "Edges (12)", "Centers (6)")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                            .padding(3.dp)
                    ) {
                        subTabs.forEachIndexed { idx, label ->
                            val active = pieceSubTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (active) CubeColors.AccentCyan.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(
                                        if (active) 1.dp else 0.dp,
                                        if (active) CubeColors.AccentCyan else Color.Transparent,
                                        RoundedCornerShape(9.dp)
                                    )
                                    .clickable {
                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        pieceSubTab = idx
                                        val flashSlot = when (idx) {
                                            0 -> selectedCornerSlot
                                            1 -> selectedEdgeSlot
                                            else -> SuperCube3x3State.centerSlot(MORPH_FACE_META[0].face)
                                        }
                                        glController.flashShapeModSlot(flashSlot)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) CubeColors.AccentCyan else CubeColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    when (pieceSubTab) {
                        0 -> {
                            // Corners sub-tab
                            val occupantPid = editState.pieceId[selectedCornerSlot]
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isZh) "1. 选择角块槽位（上排三色尖角位 / 下排单色小三角位）" else "1. Select Corner Slot (Top: Big 3-color / Bottom: Small 1-color)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                for (rowSlots in MORPH_ALL_CORNERS.chunked(4)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (meta in rowSlots) {
                                            val isSel = meta.slot == selectedCornerSlot
                                            val curPid = editState.pieceId[meta.slot]
                                            val atHome = curPid == meta.slot
                                            val oriented = atHome && editState.rotIdx[meta.slot] == 0
                                            val curMeta = MORPH_CORNER_BY_SLOT[curPid]
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) CubeColors.AccentCyan.copy(alpha = 0.16f) else CubeColors.SurfaceElevated)
                                                    .border(
                                                        if (isSel) 1.5.dp else 1.dp,
                                                        if (isSel) CubeColors.AccentCyan else CubeColors.BorderHairline,
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        selectedCornerSlot = meta.slot
                                                        glController.flashShapeModSlot(meta.slot)
                                                    }
                                                    .padding(vertical = 5.dp, horizontal = 2.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Text(
                                                        text = meta.code,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isSel) CubeColors.AccentCyan else CubeColors.TextPrimary
                                                    )
                                                    if (atHome) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(6.dp)
                                                                .clip(CircleShape)
                                                                .background(if (oriented) CubeColors.AccentEmerald else CubeColors.AccentAmber)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (atHome) (if (isZh) "原位" else "Home") else (curMeta?.code ?: ""),
                                                    fontSize = 8.5.sp,
                                                    color = if (oriented) CubeColors.AccentEmerald else CubeColors.TextMuted,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Twist button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.AccentAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCycleSlotOrientation(selectedCornerSlot)
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, null, tint = CubeColors.AccentAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isZh) "旋转当前角块朝向 (120°)" else "Rotate Corner Orientation (120°)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CubeColors.AccentAmber
                                )
                            }

                            // Corner candidates split: 4 big 3-color corners + 4 small 1-color tips
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isZh) "4 个三色大尖角" else "4 Big 3-Color Corners",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CubeColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    for (cand in MORPH_BIG_CORNERS) {
                                        MorphCornerCandidateChip(
                                            meta = cand,
                                            isCurrent = cand.slot == occupantPid,
                                            isZh = isZh,
                                            onClick = {
                                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPlacePiece(selectedCornerSlot, cand.slot)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Text(
                                    text = if (isZh) "4 个单色小三角" else "4 Small 1-Color Tips",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CubeColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    for (cand in MORPH_SMALL_CORNERS) {
                                        MorphCornerCandidateChip(
                                            meta = cand,
                                            isCurrent = cand.slot == occupantPid,
                                            isZh = isZh,
                                            onClick = {
                                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPlacePiece(selectedCornerSlot, cand.slot)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            // Edges sub-tab
                            val occupantPid = editState.pieceId[selectedEdgeSlot]
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isZh) "1. 选择棱块槽位（绿 / 红 / 蓝 / 黄 四面各 3 个）" else "1. Select Edge Slot (3 per face color)",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                for (rowSlots in MORPH_EDGES.chunked(4)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (meta in rowSlots) {
                                            val isSel = meta.slot == selectedEdgeSlot
                                            val curPid = editState.pieceId[meta.slot]
                                            val atHome = curPid == meta.slot
                                            val oriented = atHome && editState.rotIdx[meta.slot] == 0
                                            val curMeta = MORPH_EDGE_BY_SLOT[curPid]
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isSel) CubeColors.AccentCyan.copy(alpha = 0.16f) else CubeColors.SurfaceElevated)
                                                    .border(
                                                        if (isSel) 1.5.dp else 1.dp,
                                                        if (isSel) CubeColors.AccentCyan else CubeColors.BorderHairline,
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        selectedEdgeSlot = meta.slot
                                                        glController.flashShapeModSlot(meta.slot)
                                                    }
                                                    .padding(vertical = 5.dp, horizontal = 2.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Box(Modifier.size(7.dp).clip(CircleShape).background(meta.color))
                                                    Text(
                                                        text = meta.code,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = if (isSel) CubeColors.AccentCyan else CubeColors.TextPrimary
                                                    )
                                                    if (atHome) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(if (oriented) CubeColors.AccentEmerald else CubeColors.AccentAmber)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = if (atHome) (if (isZh) "原位" else "Home") else (curMeta?.code ?: ""),
                                                    fontSize = 8.5.sp,
                                                    color = if (oriented) CubeColors.AccentEmerald else CubeColors.TextMuted,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Flip button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.AccentAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCycleSlotOrientation(selectedEdgeSlot)
                                    },
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, null, tint = CubeColors.AccentAmber, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isZh) "翻转当前棱块朝向 (180°)" else "Flip Edge Orientation (180°)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CubeColors.AccentAmber
                                )
                            }

                            // 3x4 color-grouped edge candidates (Green, Red, Blue, Yellow columns? Better: 4 rows of 3!)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                    .padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isZh) "2. 按面色选择要放入 ${MORPH_EDGE_BY_SLOT[selectedEdgeSlot]?.code} 的棱块" else "2. Pick edge piece for ${MORPH_EDGE_BY_SLOT[selectedEdgeSlot]?.code}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextSecondary,
                                    modifier = Modifier.padding(horizontal = 2.dp)
                                )
                                for (rowEdges in MORPH_EDGES.chunked(3)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (cand in rowEdges) {
                                            val isCurrent = cand.slot == occupantPid
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(36.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(if (isCurrent) CubeColors.AccentEmerald.copy(alpha = 0.14f) else CubeColors.SurfaceElevated)
                                                    .border(
                                                        if (isCurrent) 1.5.dp else 1.dp,
                                                        if (isCurrent) CubeColors.AccentEmerald else cand.color.copy(alpha = 0.45f),
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onPlacePiece(selectedEdgeSlot, cand.slot)
                                                    }
                                                    .padding(horizontal = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(cand.color)
                                                        .border(0.7.dp, Color(0x660F172A), RoundedCornerShape(3.dp))
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "${if (isZh) cand.colorNameZh else cand.colorNameEn} ${cand.code}",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isCurrent) CubeColors.AccentEmerald else CubeColors.TextPrimary,
                                                    maxLines = 1
                                                )
                                                if (isCurrent) {
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Icon(Icons.Rounded.Check, null, tint = CubeColors.AccentEmerald, modifier = Modifier.size(12.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            // Centers sub-tab (2x3 grid + live parity badge)
                            val parityEven = spinSum % 2 == 0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(CubeColors.SurfaceCard)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isZh) "点击双色中心每次顺时针转 90°" else "Tap any 2-color center to rotate +90°",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CubeColors.TextSecondary
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (parityEven) CubeColors.AccentEmerald.copy(alpha = 0.16f)
                                                else CubeColors.AccentAmber.copy(alpha = 0.18f)
                                            )
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (parityEven) {
                                                if (isZh) "校验和 $spinSum · 偶数" else "Sum $spinSum · Even"
                                            } else {
                                                if (isZh) "校验和 $spinSum · 奇数" else "Sum $spinSum · Odd"
                                            },
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (parityEven) CubeColors.AccentEmerald else CubeColors.AccentAmber
                                        )
                                    }
                                }
                                for (rowMetas in MORPH_FACE_META.chunked(3)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                        for (meta in rowMetas) {
                                            val spinCount = spins[meta.face.ordinal]
                                            val spinDeg = spinCount * 90
                                            val aligned = spinDeg == 0
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(if (aligned) CubeColors.SurfaceElevated else CubeColors.BannerWarnBg)
                                                    .border(
                                                        1.2.dp,
                                                        if (aligned) CubeColors.BorderHairline else CubeColors.AccentAmber,
                                                        RoundedCornerShape(14.dp)
                                                    )
                                                    .clickable {
                                                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onRotateCenter(meta.face)
                                                        glController.flashShapeModSlot(SuperCube3x3State.centerSlot(meta.face))
                                                    }
                                                    .padding(vertical = 10.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                MorphTwoColorDots(meta.colorA, meta.colorB, dotSize = 11.dp)
                                                Text(
                                                    text = if (isZh) "${meta.zhName} ${meta.face.shortCode}" else meta.enName,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = CubeColors.TextPrimary
                                                )
                                                Text(
                                                    text = "$spinDeg°",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (aligned) CubeColors.AccentEmerald else CubeColors.AccentAmber
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    solveCta()
                }
            }

            if (isTabletLandscape) {
                Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    previewPane(Modifier.weight(1.05f).fillMaxHeight().padding(bottom = 12.dp))
                    Box(modifier = Modifier.weight(1.1f).fillMaxHeight()) {
                        pieceControls()
                    }
                }
            } else {
                previewPane(Modifier.fillMaxWidth().weight(0.62f))
                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    pieceControls()
                }
            }
        }
    }
}

@Composable
private fun MorphCornerCandidateChip(
    meta: MorphCornerMeta,
    isCurrent: Boolean,
    isZh: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (isCurrent) CubeColors.AccentEmerald.copy(alpha = 0.14f) else CubeColors.SurfaceElevated)
            .border(
                if (isCurrent) 1.5.dp else 1.dp,
                if (isCurrent) CubeColors.AccentEmerald else CubeColors.BorderHairline,
                RoundedCornerShape(11.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
            MorphCornerTriangleIcon(colors = meta.colors, isBig = meta.isBigCorner)
            if (isCurrent) {
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = CubeColors.AccentEmerald,
                    modifier = Modifier.align(Alignment.TopEnd).size(11.dp)
                )
            }
        }
        Text(
            text = meta.code,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (isCurrent) CubeColors.AccentEmerald else CubeColors.TextPrimary
        )
        Text(
            text = if (isZh) meta.zhDesc else meta.enDesc,
            fontSize = 8.sp,
            color = CubeColors.TextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun MorphCornerTriangleIcon(colors: List<Color>, isBig: Boolean) {
    Canvas(modifier = Modifier.size(26.dp)) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.56f
        val r = if (isBig) size.minDimension * 0.44f else size.minDimension * 0.34f
        val pTop = Offset(cx, cy - r)
        val pLeft = Offset(cx - r * 0.92f, cy + r * 0.7f)
        val pRight = Offset(cx + r * 0.92f, cy + r * 0.7f)
        val stroke = Stroke(width = 1.5f, join = StrokeJoin.Round)
        val outline = Color(0xFF0F172A)

        if (colors.size == 3) {
            val c = Offset(cx, cy + r * 0.14f)
            val s0 = Path().apply { moveTo(c.x, c.y); lineTo(pTop.x, pTop.y); lineTo(pRight.x, pRight.y); close() }
            val s1 = Path().apply { moveTo(c.x, c.y); lineTo(pRight.x, pRight.y); lineTo(pLeft.x, pLeft.y); close() }
            val s2 = Path().apply { moveTo(c.x, c.y); lineTo(pLeft.x, pLeft.y); lineTo(pTop.x, pTop.y); close() }
            drawPath(s0, colors[0])
            drawPath(s1, colors[1])
            drawPath(s2, colors[2])
            drawPath(s0, outline, style = stroke)
            drawPath(s1, outline, style = stroke)
            drawPath(s2, outline, style = stroke)
        } else {
            val tri = Path().apply { moveTo(pTop.x, pTop.y); lineTo(pRight.x, pRight.y); lineTo(pLeft.x, pLeft.y); close() }
            drawPath(tri, colors.firstOrNull() ?: Color.Gray)
            drawPath(tri, outline, style = stroke)
        }
    }
}

@Composable
private fun MorphTwoColorDots(
    colorA: Color,
    colorB: Color,
    dotSize: androidx.compose.ui.unit.Dp
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(colorA)
                .border(0.6.dp, Color(0x660F172A), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(colorB)
                .border(0.6.dp, Color(0x660F172A), CircleShape)
        )
    }
}
