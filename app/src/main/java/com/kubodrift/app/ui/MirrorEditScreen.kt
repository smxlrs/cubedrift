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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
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
import com.kubodrift.app.cube.CubeColor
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

private data class MirrorFaceCue(
    val face: CubeFace,
    val color: CubeColor,
    val level: Int,
    val cwMove: CubeMove,
    val ccwMove: CubeMove,
    val thicknessRatio: Float,
    val zhLabel: String,
    val enLabel: String,
    val tint: Color
)

private val MIRROR_FACE_CUES = listOf(
    MirrorFaceCue(CubeFace.U, CubeColor.U, 1, CubeMove.U, CubeMove.U_PRIME, 0.24f, "上·最薄", "U·Thin", Color(0xFFE2E8F0)),
    MirrorFaceCue(CubeFace.L, CubeColor.L, 2, CubeMove.L, CubeMove.L_PRIME, 0.39f, "左·次薄", "L·Thin+", Color(0xFFCBD5E1)),
    MirrorFaceCue(CubeFace.B, CubeColor.B, 3, CubeMove.B, CubeMove.B_PRIME, 0.54f, "后·中薄", "B·Med-", Color(0xFF94A3B8)),
    MirrorFaceCue(CubeFace.F, CubeColor.F, 4, CubeMove.F, CubeMove.F_PRIME, 0.70f, "前·中厚", "F·Med+", Color(0xFF64748B)),
    MirrorFaceCue(CubeFace.D, CubeColor.D, 5, CubeMove.D, CubeMove.D_PRIME, 0.85f, "下·次厚", "D·Thick-", Color(0xFF475569)),
    MirrorFaceCue(CubeFace.R, CubeColor.R, 6, CubeMove.R, CubeMove.R_PRIME, 1.00f, "右·最厚", "R·Thick", Color(0xFF334155))
)

private val MIRROR_CUE_BY_COLOR = MIRROR_FACE_CUES.associateBy { it.color }

// Physical widths matching ShapeModMeshBuilder.kt (x: L/M/R, y: D/E/U, z: B/S/F)
private val MIRROR_X_W = floatArrayOf(0.62f, 0.96f, 1.42f)
private val MIRROR_Y_H = floatArrayOf(1.40f, 0.96f, 0.64f)
private val MIRROR_Z_D = floatArrayOf(0.68f, 0.96f, 1.36f)

private data class MirrorSlotMeta(val slot: Int, val code: String)

private val MIRROR_CORNER_SLOTS = listOf(
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 2, 2), "UFL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 2, 2), "UFR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 2, 0), "UBL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 2, 0), "UBR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 0, 2), "DFL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 0, 2), "DFR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 0, 0), "DBL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 0, 0), "DBR")
)

private val MIRROR_EDGE_SLOTS = listOf(
    MirrorSlotMeta(SuperCube3x3State.slotOf(1, 2, 2), "UF"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 2, 1), "UR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(1, 2, 0), "UB"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 2, 1), "UL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 1, 2), "FL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 1, 2), "FR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 1, 0), "BL"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 1, 0), "BR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(1, 0, 2), "DF"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(2, 0, 1), "DR"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(1, 0, 0), "DB"),
    MirrorSlotMeta(SuperCube3x3State.slotOf(0, 0, 1), "DL")
)

private val MIRROR_SLOT_CODE = (MIRROR_CORNER_SLOTS + MIRROR_EDGE_SLOTS).associate { it.slot to it.code }

private fun mirrorPieceSizeLabel(pid: Int, isZh: Boolean): String {
    val ix = pid / 9
    val iy = (pid % 9) / 3
    val iz = pid % 3
    val xTag = when (ix) { 0 -> if (isZh) "窄" else "S"; 2 -> if (isZh) "宽" else "L"; else -> if (isZh) "中" else "M" }
    val yTag = when (iy) { 2 -> if (isZh) "扁" else "S"; 0 -> if (isZh) "高" else "L"; else -> if (isZh) "中" else "M" }
    val zTag = when (iz) { 0 -> if (isZh) "薄" else "S"; 2 -> if (isZh) "厚" else "L"; else -> if (isZh) "中" else "M" }
    return "$xTag·$yTag·$zTag"
}

/**
 * Three-tab manual editor for Mirror Cube (NO camera scan):
 * - Tab 0 ("按转动"): live animated 3D preview + thickness-cued outer turn pad.
 * - Tab 1 ("按块拼装"): direct piece swapping + orientation cycling with isometric size previews.
 * - Tab 2 ("按厚度填格"): 6-face unfold net painted with thickness levels 1–6.
 */
@Composable
fun MirrorEditScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onApplyMove: (CubeMove) -> Unit,
    onUndoMove: () -> Unit,
    onPlacePiece: (targetSlot: Int, chosenPieceId: Int) -> Unit,
    onCycleSlotOrientation: (slot: Int) -> Unit,
    onPaintThicknessSticker: (index: Int, color: CubeColor?) -> Unit,
    onClearThicknessGrid: () -> Unit,
    onReset: () -> Unit,
    onSolve: () -> Unit,
    onSolveThicknessGrid: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val isZh = strings.language.resolve() in setOf(AppLanguage.ZH_CN, AppLanguage.ZH_TW)
    val isDark = LocalCubePalette.current.isDark
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp

    var modeTab by remember { mutableIntStateOf(0) } // 0 = Turns, 1 = Pieces, 2 = Thickness Grid
    var pieceKind by remember { mutableIntStateOf(0) } // 0 = Corners, 1 = Edges
    var selectedCornerSlot by remember { mutableIntStateOf(MIRROR_CORNER_SLOTS[1].slot) } // UFR
    var selectedEdgeSlot by remember { mutableIntStateOf(MIRROR_EDGE_SLOTS[0].slot) } // UF
    var selectedBrush by remember { mutableStateOf<CubeColor?>(CubeColor.U) } // null = eraser

    val glController = rememberCubeGlController()
    val netCube = remember(uiState.shapeModEditState) { uiState.shapeModEditState.toCubeState() }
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

    val previewPane: @Composable (Modifier, Boolean) -> Unit = { mod, compact ->
        val shape = RoundedCornerShape(if (compact) 18.dp else 24.dp)
        Column(
            modifier = mod
                .clip(shape)
                .background(CubeColors.SurfaceCard)
                .border(1.dp, CubeColors.BorderHairline, shape)
        ) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Cube3DView(
                    state = netCube,
                    animationRequest = null,
                    controller = glController,
                    onAnimationFinished = { id -> if (localAnim?.id == id) localAnim = null },
                    framingScale = if (compact) 1.24f else 1.38f,
                    verticalCenterFraction = 0.50f,
                    horizontalCenterFraction = 0.50f,
                    immediateFraming = true,
                    isLightMode = !isDark,
                    isMirrorCube = true,
                    shapeModState = uiState.shapeModEditState,
                    shapeModAnimationRequest = localAnim,
                    mirrorThicknessPreviewGrid = if (modeTab == 2) uiState.mirrorThicknessGrid else null,
                    modifier = Modifier.fillMaxSize()
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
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
            if (!compact) {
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
                        text = when (modeTab) {
                            1 -> if (isZh) "选槽位 → 点目标块互换，再点旋转朝向" else "Pick slot → tap piece to swap, tap again to twist"
                            2 -> if (isZh) "点下方展开图填厚度，上方 3D 实时同步凹凸轮廓" else "Tap net cells below — 3D preview updates live"
                            else -> fs.editMirrorHoldGuide
                        },
                        fontSize = 10.5.sp,
                        color = CubeColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    val solveCta: @Composable (Boolean, String, () -> Unit) -> Unit = { enabled, label, action ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (enabled) Brush.horizontalGradient(listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo))
                    else Brush.horizontalGradient(listOf(CubeColors.SurfaceElevated, CubeColors.SurfaceElevated))
                )
                .clickable(enabled = !uiState.isSolving && enabled) {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    action()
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
                    tint = if (enabled) Color.White else CubeColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    label,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) Color.White else CubeColors.TextMuted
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
            } else if (modeTab == 2) {
                InteractiveCircleButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = strings.clearAll,
                    size = 40.dp,
                    iconSize = 19.dp,
                    tint = CubeColors.TextSecondary,
                    clickEffect = IconClickEffect.SHAKE_WIGGLE,
                    onClick = {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClearThicknessGrid()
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

        // 3-segment mode capsule
        val tabs = if (isZh) listOf("按转动", "按块拼装", "按厚度填格") else listOf("By Turns", "By Pieces", "By Grid")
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
            tabs.forEachIndexed { idx, label ->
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
                                glController.flashShapeModSlot(if (pieceKind == 0) selectedCornerSlot else selectedEdgeSlot)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) CubeColors.PillSelectedText else CubeColors.TextSecondary,
                        maxLines = 1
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

        when (modeTab) {
            0 -> {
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

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (rowCues in MIRROR_FACE_CUES.chunked(3)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (cue in rowCues) {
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
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width((8f + 14f * cue.thicknessRatio).dp)
                                                        .height(6.dp)
                                                        .clip(RoundedCornerShape(3.dp))
                                                        .background(
                                                            Brush.horizontalGradient(
                                                                listOf(cue.tint, Color(0xFFF1F5F9))
                                                            )
                                                        )
                                                        .border(0.6.dp, Color(0x550F172A), RoundedCornerShape(3.dp))
                                                )
                                                Text(
                                                    text = if (isZh) cue.zhLabel else cue.enLabel,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CubeColors.TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(34.dp)
                                                        .clip(RoundedCornerShape(9.dp))
                                                        .background(CubeColors.SurfaceCard)
                                                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(9.dp))
                                                        .clickable {
                                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            triggerMove(cue.cwMove)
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
                                                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(9.dp))
                                                        .clickable {
                                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            triggerMove(cue.ccwMove)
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

                        solveCta(true, strings.solveNow, onSolve)
                    }
                }

                if (isTabletLandscape) {
                    Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        previewPane(Modifier.weight(1.2f).fillMaxHeight().padding(bottom = 12.dp), false)
                        Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            controlsPane()
                        }
                    }
                } else {
                    previewPane(Modifier.fillMaxWidth().weight(1f), false)
                    Spacer(modifier = Modifier.height(10.dp))
                    controlsPane()
                }
            }

            1 -> {
                // ---- Tab 1: Piece Assembly Mode ----
                val state = uiState.shapeModEditState
                val slots = if (pieceKind == 0) MIRROR_CORNER_SLOTS else MIRROR_EDGE_SLOTS
                val selectedSlot = if (pieceKind == 0) selectedCornerSlot else selectedEdgeSlot
                val occupantPid = state.pieceId[selectedSlot]

                val pieceControls: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Corner / Edge toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                                .padding(3.dp)
                        ) {
                            val kinds = if (isZh) listOf("角块 (8)", "棱块 (12)") else listOf("Corners (8)", "Edges (12)")
                            kinds.forEachIndexed { idx, label ->
                                val active = pieceKind == idx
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
                                            pieceKind = idx
                                            glController.flashShapeModSlot(if (idx == 0) selectedCornerSlot else selectedEdgeSlot)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) CubeColors.AccentCyan else CubeColors.TextSecondary
                                    )
                                }
                            }
                        }

                        // Slot selector grid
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
                                text = if (isZh) "1. 选择槽位（绿点=已归位，黄点=位置对朝向偏）" else "1. Select Slot (Green=Solved, Amber=Twisted)",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CubeColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            for (rowSlots in slots.chunked(4)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    for (sm in rowSlots) {
                                        val isSel = sm.slot == selectedSlot
                                        val curPid = state.pieceId[sm.slot]
                                        val atHome = curPid == sm.slot
                                        val oriented = atHome && state.rotIdx[sm.slot] == 0
                                        val curCode = MIRROR_SLOT_CODE[curPid].orEmpty()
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
                                                    if (pieceKind == 0) selectedCornerSlot = sm.slot else selectedEdgeSlot = sm.slot
                                                    glController.flashShapeModSlot(sm.slot)
                                                }
                                                .padding(vertical = 5.dp, horizontal = 3.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = sm.code,
                                                    fontSize = 10.5.sp,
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
                                                text = if (atHome) (if (isZh) "原位" else "Home") else curCode,
                                                fontSize = 9.sp,
                                                color = if (oriented) CubeColors.AccentEmerald else CubeColors.TextMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Rotate / Flip orientation button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.AccentAmber.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onCycleSlotOrientation(selectedSlot)
                                },
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.RotateRight,
                                contentDescription = null,
                                tint = CubeColors.AccentAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (pieceKind == 0) {
                                    if (isZh) "旋转当前槽位朝向 (120°)" else "Rotate Slot Orientation (120°)"
                                } else {
                                    if (isZh) "翻转当前槽位朝向 (180°)" else "Flip Slot Orientation (180°)"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CubeColors.AccentAmber
                            )
                        }

                        // Candidate piece grid with isometric Mirror cuboid previews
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
                                text = if (isZh) "2. 点击要放入 ${MIRROR_SLOT_CODE[selectedSlot]} 的真实块（等比尺寸示意）" else "2. Tap physical piece for ${MIRROR_SLOT_CODE[selectedSlot]}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CubeColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            )
                            for (rowCand in slots.chunked(4)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    for (cand in rowCand) {
                                        val isCurrent = cand.slot == occupantPid
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(if (isCurrent) CubeColors.AccentEmerald.copy(alpha = 0.14f) else CubeColors.SurfaceElevated)
                                                .border(
                                                    if (isCurrent) 1.5.dp else 1.dp,
                                                    if (isCurrent) CubeColors.AccentEmerald else CubeColors.BorderHairline,
                                                    RoundedCornerShape(11.dp)
                                                )
                                                .clickable {
                                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onPlacePiece(selectedSlot, cand.slot)
                                                }
                                                .padding(vertical = 4.dp, horizontal = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                                                MirrorPieceIsoIcon(pieceId = cand.slot, isDark = isDark)
                                                if (isCurrent) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = CubeColors.AccentEmerald,
                                                        modifier = Modifier
                                                            .align(Alignment.TopEnd)
                                                            .size(12.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = cand.code,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrent) CubeColors.AccentEmerald else CubeColors.TextPrimary
                                            )
                                            Text(
                                                text = mirrorPieceSizeLabel(cand.slot, isZh),
                                                fontSize = 8.sp,
                                                color = CubeColors.TextMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        solveCta(true, strings.solveNow, onSolve)
                    }
                }

                if (isTabletLandscape) {
                    Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        previewPane(Modifier.weight(1.05f).fillMaxHeight().padding(bottom = 12.dp), false)
                        Box(modifier = Modifier.weight(1.1f).fillMaxHeight()) {
                            pieceControls()
                        }
                    }
                } else {
                    previewPane(Modifier.fillMaxWidth().weight(0.62f), false)
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        pieceControls()
                    }
                }
            }

            else -> {
                // ---- Tab 2: Thickness 6-Face Unfold Net ----
                val grid = uiState.mirrorThicknessGrid
                val filledCount = grid.count { it != null }
                val counts = remember(grid) {
                    CubeColor.entries.associateWith { c -> grid.count { it == c } }
                }
                val canSolveGrid = filledCount == 54 && counts.values.all { it == 9 }

                val gridEditorPane: @Composable () -> Unit = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 6-face unfold cross net (U top, L-F-R-B middle, D bottom) with corner eraser button
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isZh) "先选下方 1–6 厚度，再点击展开图色格（中心已锁定）" else "Pick thickness 1–6 below, then tap cells (centers locked)",
                                    fontSize = 10.sp,
                                    color = CubeColors.TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                val cellGap = 3.dp
                                // Top face: U
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                    MirrorNetFace(
                                        face = CubeFace.U,
                                        grid = grid,
                                        cellGap = cellGap,
                                        onTap = { idx ->
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPaintThicknessSticker(idx, selectedBrush)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.weight(2f))
                                }
                                // Middle row: L F R B
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    for (face in listOf(CubeFace.L, CubeFace.F, CubeFace.R, CubeFace.B)) {
                                        MirrorNetFace(
                                            face = face,
                                            grid = grid,
                                            cellGap = cellGap,
                                            onTap = { idx ->
                                                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPaintThicknessSticker(idx, selectedBrush)
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                // Bottom face: D
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Spacer(modifier = Modifier.weight(1f))
                                    MirrorNetFace(
                                        face = CubeFace.D,
                                        grid = grid,
                                        cellGap = cellGap,
                                        onTap = { idx ->
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPaintThicknessSticker(idx, selectedBrush)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.weight(2f))
                                }
                            }
                            val eraserActive = selectedBrush == null
                            InteractiveCircleButton(
                                icon = Icons.Rounded.Close,
                                contentDescription = strings.eraserLabel,
                                size = 40.dp,
                                iconSize = 19.dp,
                                isActive = eraserActive,
                                activeAccentColor = CubeColors.AccentRose,
                                tint = if (eraserActive) CubeColors.BannerErrorText else CubeColors.TextPrimary,
                                clickEffect = IconClickEffect.POP_BOUNCE,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 10.dp, bottom = 10.dp),
                                onClick = {
                                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedBrush = if (selectedBrush == null) CubeColor.U else null
                                }
                            )
                        }

                        // 6-level thickness palette
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(CubeColors.SurfaceCard)
                                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (cue in MIRROR_FACE_CUES.take(3)) {
                                    ThicknessBrushChip(
                                        cue = cue,
                                        count = counts[cue.color] ?: 0,
                                        selected = selectedBrush == cue.color,
                                        isZh = isZh,
                                        onClick = {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedBrush = cue.color
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                for (cue in MIRROR_FACE_CUES.drop(3)) {
                                    ThicknessBrushChip(
                                        cue = cue,
                                        count = counts[cue.color] ?: 0,
                                        selected = selectedBrush == cue.color,
                                        isZh = isZh,
                                        onClick = {
                                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedBrush = cue.color
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        solveCta(
                            canSolveGrid,
                            if (canSolveGrid) strings.solveNow else (if (isZh) "已填 $filledCount / 54" else "$filledCount / 54 filled"),
                            onSolveThicknessGrid
                        )
                    }
                }

                if (isTabletLandscape) {
                    Row(modifier = Modifier.fillMaxSize().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        previewPane(Modifier.weight(0.95f).fillMaxHeight().padding(bottom = 12.dp), false)
                        Box(modifier = Modifier.weight(1.25f).fillMaxHeight()) {
                            gridEditorPane()
                        }
                    }
                } else {
                    previewPane(Modifier.fillMaxWidth().height(168.dp), false)
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        gridEditorPane()
                    }
                }
            }
        }
    }
}

@Composable
private fun MirrorNetFace(
    face: CubeFace,
    grid: List<CubeColor?>,
    cellGap: androidx.compose.ui.unit.Dp,
    onTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.aspectRatio(1f), verticalArrangement = Arrangement.spacedBy(cellGap)) {
        for (r in 0..2) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(cellGap)) {
                for (c in 0..2) {
                    val idx = face.offset(3) + r * 3 + c
                    val isCenter = r == 1 && c == 1
                    val col = grid[idx]
                    val cue = col?.let { MIRROR_CUE_BY_COLOR[it] }
                    val bg = cue?.tint ?: CubeColors.SurfaceElevated
                    val txtColor = when {
                        cue == null -> CubeColors.TextMuted
                        cue.level <= 2 -> Color(0xFF0F172A)
                        else -> Color.White
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(bg)
                            .border(
                                width = if (isCenter) 1.2.dp else 0.7.dp,
                                color = if (isCenter) CubeColors.AccentCyan.copy(alpha = 0.75f) else Color(0x440F172A),
                                shape = RoundedCornerShape(4.dp)
                            )
                            .clickable(enabled = !isCenter) { onTap(idx) },
                        contentAlignment = Alignment.Center
                    ) {
                        if (cue != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${cue.level}",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = txtColor,
                                    lineHeight = 10.sp
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(0.28f + 0.56f * cue.thicknessRatio)
                                        .height(2.dp)
                                        .clip(RoundedCornerShape(1.dp))
                                        .background(txtColor.copy(alpha = 0.78f))
                                )
                            }
                            if (isCenter) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = txtColor.copy(alpha = 0.55f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(1.dp)
                                        .size(6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThicknessBrushChip(
    cue: MirrorFaceCue,
    count: Int,
    selected: Boolean,
    isZh: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val countColor = when {
        count == 9 -> CubeColors.AccentEmerald
        count > 9 -> CubeColors.BannerErrorText
        else -> CubeColors.TextMuted
    }
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CubeColors.AccentCyan.copy(alpha = 0.16f) else CubeColors.SurfaceElevated)
            .border(
                if (selected) 1.5.dp else 1.dp,
                if (selected) CubeColors.AccentCyan else CubeColors.BorderHairline,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(cue.tint)
                .border(0.8.dp, Color(0x550F172A), RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "${cue.level}",
                fontSize = 10.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (cue.level <= 2) Color(0xFF0F172A) else Color.White
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = if (isZh) cue.zhLabel else cue.enLabel,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Bold,
                color = CubeColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count/9",
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = countColor,
                maxLines = 1
            )
        }
    }
}

/** Isometric 3D cuboid icon scaled proportionally to the real Mirror Cube piece dimensions. */
@Composable
private fun MirrorPieceIsoIcon(pieceId: Int, isDark: Boolean) {
    val ix = pieceId / 9
    val iy = (pieceId % 9) / 3
    val iz = pieceId % 3
    val wx = MIRROR_X_W[ix]
    val wy = MIRROR_Y_H[iy]
    val wz = MIRROR_Z_D[iz]

    Canvas(modifier = Modifier.size(30.dp)) {
        val maxSpan = 1.45f
        val unit = size.minDimension * 0.34f / maxSpan
        val sx = wx * unit
        val sy = wy * unit
        val sz = wz * unit
        val cx = size.width * 0.5f
        val cy = size.height * 0.54f

        // Isometric basis vectors
        val ex = Offset(sx * 0.86f, sx * 0.45f)
        val ez = Offset(-sz * 0.86f, sz * 0.45f)
        val ey = Offset(0f, -sy * 0.95f)

        fun pt(dx: Float, dy: Float, dz: Float): Offset = Offset(
            cx + ex.x * dx + ey.x * dy + ez.x * dz,
            cy + ex.y * dx + ey.y * dy + ez.y * dz
        )

        val p010 = pt(-0.5f, 0.5f, -0.5f)
        val p110 = pt(0.5f, 0.5f, -0.5f)
        val p111 = pt(0.5f, 0.5f, 0.5f)
        val p011 = pt(-0.5f, 0.5f, 0.5f)
        val p100 = pt(0.5f, -0.5f, -0.5f)
        val p101 = pt(0.5f, -0.5f, 0.5f)
        val p001 = pt(-0.5f, -0.5f, 0.5f)

        val topFace = Path().apply { moveTo(p010.x, p010.y); lineTo(p110.x, p110.y); lineTo(p111.x, p111.y); lineTo(p011.x, p011.y); close() }
        val rightFace = Path().apply { moveTo(p111.x, p111.y); lineTo(p110.x, p110.y); lineTo(p100.x, p100.y); lineTo(p101.x, p101.y); close() }
        val leftFace = Path().apply { moveTo(p011.x, p011.y); lineTo(p111.x, p111.y); lineTo(p101.x, p101.y); lineTo(p001.x, p001.y); close() }

        val topColor = if (isDark) Color(0xFFE2E8F0) else Color(0xFFCBD5E1)
        val leftColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF94A3B8)
        val rightColor = if (isDark) Color(0xFF475569) else Color(0xFF64748B)
        val strokeCol = if (isDark) Color(0xFF0F172A) else Color(0xFF1E293B)

        drawPath(topFace, topColor)
        drawPath(leftFace, leftColor)
        drawPath(rightFace, rightColor)
        val stroke = Stroke(width = 1.6f, join = StrokeJoin.Round)
        drawPath(topFace, strokeCol, style = stroke)
        drawPath(leftFace, strokeCol, style = stroke)
        drawPath(rightFace, strokeCol, style = stroke)
    }
}
