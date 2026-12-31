package com.kubodrift.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubePatterns
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.PuzzlePattern
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.data.MoveMetric
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.ui.components.Mastermorphix3DPreview
import com.kubodrift.app.ui.components.MirrorCube3DPreview
import com.kubodrift.app.ui.components.PuzzlePickerButton
import com.kubodrift.app.ui.components.PuzzlePickerPopoverOverlay
import com.kubodrift.app.ui.components.Square13DPreview
import com.kubodrift.app.ui.theme.CubeColors
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun PatternsScreen(
    hapticEnabled: Boolean,
    selectedPuzzle: PuzzleType = PuzzleType.CUBE_3,
    topFaceYellow: Boolean = false,
    moveMetric: MoveMetric = MoveMetric.HTM,
    onSelectPuzzle: (PuzzleType) -> Unit = {},
    highlightPatternId: String? = null,
    highlightPatternPuzzle: PuzzleType? = null,
    highlightPatternNonce: Long = 0L,
    onConsumeHighlight: () -> Unit = {},
    onBuildPattern: (PuzzlePattern) -> Unit,
    onPreviewPattern: (PuzzlePattern) -> Unit
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val columns = if (isTabletLandscape) 3 else 2
    val patterns = remember(selectedPuzzle) { CubePatterns.forPuzzle(selectedPuzzle) }
    val gridState = rememberLazyGridState()
    var flashingId by remember { mutableStateOf<String?>(null) }
    val flashAnim = remember { Animatable(0f) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var pickerAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(highlightPatternNonce) {
        if (highlightPatternNonce > 0L && highlightPatternId != null) {
            val targetPuzzle = highlightPatternPuzzle ?: selectedPuzzle
            if (targetPuzzle != selectedPuzzle) {
                onSelectPuzzle(targetPuzzle)
            }
            val targetList = CubePatterns.forPuzzle(targetPuzzle)
            val idx = targetList.indexOfFirst { it.id == highlightPatternId }
            if (idx >= 0) {
                gridState.scrollToItem(idx)
            }
            flashingId = highlightPatternId
            flashAnim.snapTo(0f)
            flashAnim.animateTo(1f, tween(150))
            flashAnim.animateTo(0.22f, tween(160))
            flashAnim.animateTo(0.95f, tween(150))
            flashAnim.animateTo(0f, tween(340))
            flashingId = null
            onConsumeHighlight()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.Background)
            .onGloballyPositioned { coords -> rootBounds = coords.boundsInRoot() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = fs.patternsTitle,
                    fontSize = 24.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CubeColors.TextPrimary,
                    letterSpacing = (-0.4).sp
                )
                Spacer(modifier = Modifier.width(10.dp))
                PuzzlePickerButton(
                    selectedType = selectedPuzzle,
                    expanded = pickerExpanded,
                    hapticEnabled = hapticEnabled,
                    onAnchorPositioned = { rect -> pickerAnchorRect = rect },
                    onClick = { pickerExpanded = !pickerExpanded }
                )
            }

            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 104.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(patterns, key = { it.id }) { pattern ->
                    val displayMoveCount = if (
                        (pattern.puzzleType.isNxN || pattern.puzzleType.isShapeMod3x3) &&
                        moveMetric == MoveMetric.QTM
                    ) {
                        pattern.quarterMoves.size
                    } else {
                        pattern.moveCount
                    }
                    PatternCard(
                        pattern = pattern,
                        title = fs.patternName(pattern.id),
                        movesLabel = fs.patternMovesCount(displayMoveCount),
                        buildLabel = fs.patternBuild,
                        previewLabel = fs.patternPreview,
                        topFaceYellow = topFaceYellow,
                        flashAlpha = if (flashingId == pattern.id) flashAnim.value else 0f,
                        onBuild = {
                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onBuildPattern(pattern)
                        },
                        onPreview = {
                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onPreviewPattern(pattern)
                        }
                    )
                }
            }
        }

        PuzzlePickerPopoverOverlay(
            expanded = pickerExpanded,
            selectedType = selectedPuzzle,
            anchorRect = pickerAnchorRect,
            rootBounds = rootBounds,
            hapticEnabled = hapticEnabled,
            onSelect = onSelectPuzzle,
            onDismiss = { pickerExpanded = false }
        )
    }
}

@Composable
private fun PatternCard(
    pattern: PuzzlePattern,
    title: String,
    movesLabel: String,
    buildLabel: String,
    previewLabel: String,
    topFaceYellow: Boolean = false,
    flashAlpha: Float = 0f,
    onBuild: () -> Unit,
    onPreview: () -> Unit
) {
    val borderWidth = (1f + 1.5f * flashAlpha).dp
    val borderColor = lerp(CubeColors.BorderHairline, CubeColors.AccentCyan, flashAlpha)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(CubeColors.SurfaceCard)
            .border(borderWidth, borderColor, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = CubeColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(CubeColors.BadgeBg)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = movesLabel,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.AccentCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            PuzzlePatternPreview(
                pattern = pattern,
                topFaceYellow = topFaceYellow,
                modifier = Modifier.size(104.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        )
                        .clickable(onClick = onBuild)
                        .padding(horizontal = 3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = buildLabel,
                        fontSize = 10.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(CubeColors.SurfaceElevated)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                        .clickable(onClick = onPreview)
                        .padding(horizontal = 3.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewInAr,
                        contentDescription = null,
                        tint = CubeColors.TextPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = previewLabel,
                        fontSize = 10.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (flashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(CubeColors.AccentCyan.copy(alpha = 0.22f * flashAlpha))
            )
        }
    }
}

@Composable
private fun PuzzlePatternPreview(
    pattern: PuzzlePattern,
    topFaceYellow: Boolean = false,
    modifier: Modifier = Modifier
) {
    when (pattern.puzzleType) {
        PuzzleType.CUBE_2,
        PuzzleType.CUBE_3,
        PuzzleType.CUBE_4,
        PuzzleType.CUBE_5,
        PuzzleType.CUBE_6,
        PuzzleType.CUBE_7 -> IsometricNxNPreview(
            state = pattern.nxnPreviewState,
            n = pattern.puzzleType.cubeSize,
            modifier = modifier
        )
        PuzzleType.MIRROR_CUBE -> MirrorCube3DPreview(
            state = pattern.shapeModPreviewState,
            topFaceYellow = topFaceYellow,
            modifier = modifier
        )
        PuzzleType.MASTERMORPHIX -> Mastermorphix3DPreview(
            state = pattern.shapeModPreviewState,
            topFaceYellow = topFaceYellow,
            modifier = modifier
        )
        PuzzleType.PYRAMINX -> PyraminxPatternPreview(
            state = pattern.pyraminxPreviewState,
            modifier = modifier
        )
        PuzzleType.SKEWB -> SkewbPatternPreview(
            state = pattern.skewbPreviewState,
            modifier = modifier
        )
        PuzzleType.MEGAMINX -> MegaminxPatternPreview(
            state = pattern.megaminxPreviewState,
            modifier = modifier
        )
        PuzzleType.SQUARE_1 -> Square13DPreview(
            state = pattern.square1PreviewState,
            topFaceYellow = topFaceYellow,
            modifier = modifier
        )
    }
}

private fun DrawScope.drawPreviewQuad(p0: Offset, p1: Offset, p2: Offset, p3: Offset, fill: Color, stroke: Color, strokePx: Float) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = strokePx, join = StrokeJoin.Round))
}

private fun DrawScope.drawPreviewTri(p0: Offset, p1: Offset, p2: Offset, fill: Color, stroke: Color, strokePx: Float) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path, fill)
    drawPath(path, stroke, style = Stroke(width = strokePx, join = StrokeJoin.Round))
}

/**
 * Generalized crisp isometric 3-face (U, F, R) preview for any NxN cube (2×2..7×7).
 */
@Composable
private fun IsometricNxNPreview(
    state: CubeState,
    n: Int,
    modifier: Modifier = Modifier
) {
    val frameStroke = CubeColors.CubeNetFrameBg
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.51f
        val radius = minOf(size.width, size.height) * 0.44f
        val dx = radius * 0.8660254f
        val dy = radius * 0.5f
        val top = Offset(cx, cy - radius)
        val left = Offset(cx - dx, cy - dy)
        val center = Offset(cx, cy)
        val right = Offset(cx + dx, cy - dy)
        val botLeft = Offset(cx - dx, cy + dy)
        val bot = Offset(cx, cy + radius)
        val botRight = Offset(cx + dx, cy + dy)
        val strokePx = (minOf(size.width, size.height) * 0.042f / n.toFloat()).coerceIn(0.6.dp.toPx(), 1.6.dp.toPx())
        val inv = 1f / n.toFloat()

        fun bilerp(a: Offset, b: Offset, c: Offset, d: Offset, u: Float, v: Float): Offset {
            val ab = Offset(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)
            val dc = Offset(d.x + (c.x - d.x) * u, d.y + (c.y - d.y) * u)
            return Offset(ab.x + (dc.x - ab.x) * v, ab.y + (dc.y - ab.y) * v)
        }

        for (r in 0 until n) {
            for (c in 0 until n) {
                val u0 = c * inv; val u1 = (c + 1) * inv
                val v0 = r * inv; val v1 = (r + 1) * inv
                drawPreviewQuad(
                    bilerp(top, right, center, left, u0, v0),
                    bilerp(top, right, center, left, u1, v0),
                    bilerp(top, right, center, left, u1, v1),
                    bilerp(top, right, center, left, u0, v1),
                    state.get(CubeFace.U.offset(n) + r * n + c).composeColor,
                    frameStroke,
                    strokePx
                )
                drawPreviewQuad(
                    bilerp(left, center, bot, botLeft, u0, v0),
                    bilerp(left, center, bot, botLeft, u1, v0),
                    bilerp(left, center, bot, botLeft, u1, v1),
                    bilerp(left, center, bot, botLeft, u0, v1),
                    state.get(CubeFace.F.offset(n) + r * n + c).composeColor,
                    frameStroke,
                    strokePx
                )
                drawPreviewQuad(
                    bilerp(center, right, botRight, bot, u0, v0),
                    bilerp(center, right, botRight, bot, u1, v0),
                    bilerp(center, right, botRight, bot, u1, v1),
                    bilerp(center, right, botRight, bot, u0, v1),
                    state.get(CubeFace.R.offset(n) + r * n + c).composeColor,
                    frameStroke,
                    strokePx
                )
            }
        }
    }
}

/**
 * 2-face (F & R) 9-triangle isometric Pyraminx preview.
 */
@Composable
private fun PyraminxPatternPreview(
    state: PyraminxState,
    modifier: Modifier = Modifier
) {
    val frameStroke = CubeColors.CubeNetFrameBg
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val apex = Offset(cx, size.height * 0.11f)
        val front = Offset(cx, size.height * 0.90f)
        val left = Offset(size.width * 0.11f, size.height * 0.66f)
        val right = Offset(size.width * 0.89f, size.height * 0.66f)
        val strokePx = 1.4.dp.toPx()

        fun drawFace(face: PyraminxFace, a: Offset, b: Offset, c: Offset) {
            fun pt(wa: Int, wb: Int, wc: Int): Offset = Offset(
                (a.x * wa + b.x * wb + c.x * wc) / 3f,
                (a.y * wa + b.y * wb + c.y * wc) / 3f
            )
            val cols = state.getFace(face)
            drawPreviewTri(pt(3, 0, 0), pt(2, 1, 0), pt(2, 0, 1), cols[0].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(2, 1, 0), pt(1, 2, 0), pt(1, 1, 1), cols[1].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(2, 1, 0), pt(1, 1, 1), pt(2, 0, 1), cols[2].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(2, 0, 1), pt(1, 1, 1), pt(1, 0, 2), cols[3].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(1, 2, 0), pt(0, 3, 0), pt(0, 2, 1), cols[4].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(1, 2, 0), pt(0, 2, 1), pt(1, 1, 1), cols[5].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(1, 1, 1), pt(0, 2, 1), pt(0, 1, 2), cols[6].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(1, 1, 1), pt(0, 1, 2), pt(1, 0, 2), cols[7].composeColor, frameStroke, strokePx)
            drawPreviewTri(pt(1, 0, 2), pt(0, 1, 2), pt(0, 0, 3), cols[8].composeColor, frameStroke, strokePx)
        }

        drawFace(PyraminxFace.F, apex, left, front)
        drawFace(PyraminxFace.R, apex, front, right)
    }
}

/**
 * 3-face (U, F, R) center-diamond + 4-corner-triangle isometric Skewb preview.
 */
@Composable
private fun SkewbPatternPreview(
    state: SkewbState,
    modifier: Modifier = Modifier
) {
    val frameStroke = CubeColors.CubeNetFrameBg
    Canvas(modifier = modifier) {
        val radius = minOf(size.width, size.height) * 0.44f
        val cx = size.width * 0.5f
        val cy = size.height * 0.51f
        val dx = radius * 0.8660254f
        val dy = radius * 0.5f

        val top = Offset(cx, cy - radius)
        val left = Offset(cx - dx, cy - dy)
        val center = Offset(cx, cy)
        val right = Offset(cx + dx, cy - dy)
        val botLeft = Offset(cx - dx, cy + dy)
        val bot = Offset(cx, cy + radius)
        val botRight = Offset(cx + dx, cy + dy)
        val strokePx = 1.6.dp.toPx()

        fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
        fun drawFace(face: CubeFace, a: Offset, b: Offset, c: Offset, d: Offset) {
            val cols = state.getFace(face)
            val mAB = mid(a, b); val mBC = mid(b, c); val mCD = mid(c, d); val mDA = mid(d, a)
            drawPreviewQuad(mAB, mBC, mCD, mDA, cols[0].composeColor, frameStroke, strokePx)
            drawPreviewTri(a, mAB, mDA, cols[1].composeColor, frameStroke, strokePx)
            drawPreviewTri(b, mBC, mAB, cols[2].composeColor, frameStroke, strokePx)
            drawPreviewTri(d, mDA, mCD, cols[3].composeColor, frameStroke, strokePx)
            drawPreviewTri(c, mCD, mBC, cols[4].composeColor, frameStroke, strokePx)
        }

        drawFace(CubeFace.U, top, right, center, left)
        drawFace(CubeFace.F, left, center, bot, botLeft)
        drawFace(CubeFace.R, center, right, botRight, bot)
    }
}

/**
 * Top-down Megaminx flower preview showing the U pentagon + 5 surrounding belt pentagons
 * with all 11 stickers per face from the real pattern state.
 */
@Composable
private fun MegaminxPatternPreview(
    state: MegaminxState,
    modifier: Modifier = Modifier
) {
    val frameStroke = CubeColors.CubeNetFrameBg
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val apothemRatio = cos(PI / 5.0).toFloat()
        val faceR = (minOf(size.width, size.height) * 0.46f) / (1f + 2f * apothemRatio * 1.05f)
        val dist = 2f * faceR * apothemRatio * 1.04f
        val strokePx = 0.85.dp.toPx()

        fun drawMegaFace(face: MegaminxFace, center: Offset, rotRad: Float) {
            val raw = MegaminxFace.faceVertices2D(face)
            val maxR = raw.maxOf { (u, v) -> hypot(u, v) }.coerceAtLeast(1e-4f)
            val scale = faceR / maxR
            val cosR = cos(rotRad)
            val sinR = sin(rotRad)
            val verts = raw.map { (u, v) ->
                val sx = u * scale
                val sy = -v * scale
                Offset(center.x + sx * cosR - sy * sinR, center.y + sx * sinR + sy * cosR)
            }
            fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
            val inner = verts.map { lerp(center, it, 0.46f) }
            val cols = state.getFace(face)
            val centerPath = Path().apply {
                moveTo(inner[0].x, inner[0].y)
                for (k in 1..4) lineTo(inner[k].x, inner[k].y)
                close()
            }
            drawPath(centerPath, cols[0].composeColor)
            drawPath(centerPath, frameStroke, style = Stroke(width = strokePx, join = StrokeJoin.Round))
            for (k in 0..4) {
                val next = (k + 1) % 5
                val prev = (k + 4) % 5
                val aK = lerp(verts[k], verts[next], 0.30f)
                val bK = lerp(verts[k], verts[prev], 0.30f)
                val bNext = lerp(verts[next], verts[k], 0.30f)
                drawPreviewQuad(verts[k], aK, inner[k], bK, cols[1 + 2 * k].composeColor, frameStroke, strokePx)
                drawPreviewQuad(aK, bNext, inner[next], inner[k], cols[2 + 2 * k].composeColor, frameStroke, strokePx)
            }
        }

        fun edgeMidAngle(face: MegaminxFace, edgeIdx: Int, rotRad: Float): Float {
            val raw = MegaminxFace.faceVertices2D(face)
            val a = raw[edgeIdx]
            val b = raw[(edgeIdx + 1) % 5]
            val mx = (a.first + b.first) * 0.5f
            val my = -(a.second + b.second) * 0.5f
            return atan2(mx * sin(rotRad) + my * cos(rotRad), mx * cos(rotRad) - my * sin(rotRad))
        }

        drawMegaFace(MegaminxFace.U, Offset(cx, cy), 0f)
        for (k in 0..4) {
            val nbr = MegaminxFace.U.neighbors[k]
            val outAng = edgeMidAngle(MegaminxFace.U, k, 0f)
            val nbrCenter = Offset(cx + cos(outAng) * dist, cy + sin(outAng) * dist)
            val sharedEdge = nbr.neighbors.indexOf(MegaminxFace.U).coerceAtLeast(0)
            val rot = (outAng + PI.toFloat()) - edgeMidAngle(nbr, sharedEdge, 0f)
            drawMegaFace(nbr, nbrCenter, rot)
        }
    }
}
