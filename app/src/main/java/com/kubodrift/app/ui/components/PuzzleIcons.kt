package com.kubodrift.app.ui.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.kubodrift.app.cube.PuzzleType

/**
 * Shared iOS-inspired spring popup enter/exit transitions that bloom smoothly
 * from the anchor button's [TransformOrigin] with a lively elastic overshoot
 * and snap cleanly back into the anchor on dismiss.
 */
object SpringPopupSpecs {
    fun enterTransition(transformOrigin: TransformOrigin): EnterTransition =
        scaleIn(
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 440f),
            initialScale = 0.16f,
            transformOrigin = transformOrigin
        ) + fadeIn(
            animationSpec = tween(durationMillis = 95, easing = LinearEasing)
        )

    fun exitTransition(transformOrigin: TransformOrigin): ExitTransition =
        scaleOut(
            animationSpec = spring(dampingRatio = 0.80f, stiffness = 540f),
            targetScale = 0.16f,
            transformOrigin = transformOrigin
        ) + fadeOut(
            animationSpec = tween(durationMillis = 150, delayMillis = 25, easing = LinearEasing)
        )

    val scrimEnter: EnterTransition = fadeIn(tween(150, easing = LinearEasing))
    val scrimExit: ExitTransition = fadeOut(tween(150, easing = LinearEasing))
}

private val SolvedWhite = Color(0xFFF8FAFC)
private val SolvedGreen = Color(0xFF22C55E)
private val SolvedRed = Color(0xFFEF4444)
private val FrameDark = Color(0xFF0F172A)

/**
 * Crisp isometric solved-state illustration for every supported puzzle type.
 */
@Composable
fun PuzzleIcon(
    type: PuzzleType,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        when (type) {
            PuzzleType.CUBE_2 -> drawSolvedNxN(2)
            PuzzleType.CUBE_3 -> drawSolvedNxN(3)
            PuzzleType.CUBE_4 -> drawSolvedNxN(4)
            PuzzleType.CUBE_5 -> drawSolvedNxN(5)
            PuzzleType.CUBE_6 -> drawSolvedNxN(6)
            PuzzleType.CUBE_7 -> drawSolvedNxN(7)
            PuzzleType.PYRAMINX -> drawSolvedPyraminx()
            PuzzleType.SKEWB -> drawSolvedSkewb()
            PuzzleType.MEGAMINX -> drawSolvedMegaminx()
            PuzzleType.SQUARE_1 -> drawSolvedSquare1()
            PuzzleType.MIRROR_CUBE -> drawSolvedMirrorCube()
            PuzzleType.MASTERMORPHIX -> drawSolvedMastermorphix()
        }
    }
}

private fun DrawScope.drawQuad(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    p3: Offset,
    fill: Color,
    strokeWidth: Float
) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        close()
    }
    drawPath(path, fill)
    drawPath(path, FrameDark, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
}

private fun DrawScope.drawTri(
    p0: Offset,
    p1: Offset,
    p2: Offset,
    fill: Color,
    strokeWidth: Float
) {
    val path = Path().apply {
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path, fill)
    drawPath(path, FrameDark, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedNxN(n: Int) {
    val minDim = minOf(size.width, size.height)
    val radius = minDim * 0.44f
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

    val strokeW = (minDim * 0.085f / n.toFloat()).coerceIn(minDim * 0.011f, minDim * 0.055f)

    fun bilerp(a: Offset, b: Offset, c: Offset, d: Offset, u: Float, v: Float): Offset {
        val ab = Offset(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)
        val dc = Offset(d.x + (c.x - d.x) * u, d.y + (c.y - d.y) * u)
        return Offset(ab.x + (dc.x - ab.x) * v, ab.y + (dc.y - ab.y) * v)
    }

    val inv = 1f / n.toFloat()
    // U face (top, White)
    for (r in 0 until n) {
        for (c in 0 until n) {
            val u0 = c * inv; val u1 = (c + 1) * inv
            val v0 = r * inv; val v1 = (r + 1) * inv
            drawQuad(
                bilerp(top, right, center, left, u0, v0),
                bilerp(top, right, center, left, u1, v0),
                bilerp(top, right, center, left, u1, v1),
                bilerp(top, right, center, left, u0, v1),
                SolvedWhite,
                strokeW
            )
        }
    }
    // F face (front-left, Green)
    for (r in 0 until n) {
        for (c in 0 until n) {
            val u0 = c * inv; val u1 = (c + 1) * inv
            val v0 = r * inv; val v1 = (r + 1) * inv
            drawQuad(
                bilerp(left, center, bot, botLeft, u0, v0),
                bilerp(left, center, bot, botLeft, u1, v0),
                bilerp(left, center, bot, botLeft, u1, v1),
                bilerp(left, center, bot, botLeft, u0, v1),
                SolvedGreen,
                strokeW
            )
        }
    }
    // R face (front-right, Red)
    for (r in 0 until n) {
        for (c in 0 until n) {
            val u0 = c * inv; val u1 = (c + 1) * inv
            val v0 = r * inv; val v1 = (r + 1) * inv
            drawQuad(
                bilerp(center, right, botRight, bot, u0, v0),
                bilerp(center, right, botRight, bot, u1, v0),
                bilerp(center, right, botRight, bot, u1, v1),
                bilerp(center, right, botRight, bot, u0, v1),
                SolvedRed,
                strokeW
            )
        }
    }

    // Crisp outer silhouette border
    val outline = Path().apply {
        moveTo(top.x, top.y)
        lineTo(right.x, right.y)
        lineTo(botRight.x, botRight.y)
        lineTo(bot.x, bot.y)
        lineTo(botLeft.x, botLeft.y)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = (minDim * 0.042f), join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedPyraminx() {
    val minDim = minOf(size.width, size.height)
    val cx = size.width * 0.5f
    val apex = Offset(cx, size.height * 0.11f)
    val front = Offset(cx, size.height * 0.90f)
    val left = Offset(size.width * 0.11f, size.height * 0.66f)
    val right = Offset(size.width * 0.89f, size.height * 0.66f)
    val strokeW = minDim * 0.028f

    fun drawFaceGrid(a: Offset, b: Offset, c: Offset, fill: Color) {
        fun pt(wa: Int, wb: Int, wc: Int): Offset = Offset(
            (a.x * wa + b.x * wb + c.x * wc) / 3f,
            (a.y * wa + b.y * wb + c.y * wc) / 3f
        )
        drawTri(pt(3, 0, 0), pt(2, 1, 0), pt(2, 0, 1), fill, strokeW)
        drawTri(pt(2, 1, 0), pt(1, 2, 0), pt(1, 1, 1), fill, strokeW)
        drawTri(pt(2, 1, 0), pt(1, 1, 1), pt(2, 0, 1), fill, strokeW)
        drawTri(pt(2, 0, 1), pt(1, 1, 1), pt(1, 0, 2), fill, strokeW)
        drawTri(pt(1, 2, 0), pt(0, 3, 0), pt(0, 2, 1), fill, strokeW)
        drawTri(pt(1, 2, 0), pt(0, 2, 1), pt(1, 1, 1), fill, strokeW)
        drawTri(pt(1, 1, 1), pt(0, 2, 1), pt(0, 1, 2), fill, strokeW)
        drawTri(pt(1, 1, 1), pt(0, 1, 2), pt(1, 0, 2), fill, strokeW)
        drawTri(pt(1, 0, 2), pt(0, 1, 2), pt(0, 0, 3), fill, strokeW)
    }

    drawFaceGrid(apex, left, front, SolvedGreen)
    drawFaceGrid(apex, front, right, SolvedRed)

    val outline = Path().apply {
        moveTo(apex.x, apex.y)
        lineTo(right.x, right.y)
        lineTo(front.x, front.y)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = minDim * 0.042f, join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedSkewb() {
    val minDim = minOf(size.width, size.height)
    val radius = minDim * 0.44f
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

    val strokeW = minDim * 0.036f
    fun mid(a: Offset, b: Offset) = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)

    fun drawSkewbFace(a: Offset, b: Offset, c: Offset, d: Offset, fill: Color) {
        val mAB = mid(a, b)
        val mBC = mid(b, c)
        val mCD = mid(c, d)
        val mDA = mid(d, a)
        // Center diamond + 4 corner triangles
        drawQuad(mAB, mBC, mCD, mDA, fill, strokeW)
        drawTri(a, mAB, mDA, fill, strokeW)
        drawTri(b, mBC, mAB, fill, strokeW)
        drawTri(c, mCD, mBC, fill, strokeW)
        drawTri(d, mDA, mCD, fill, strokeW)
    }

    drawSkewbFace(top, right, center, left, SolvedWhite)
    drawSkewbFace(left, center, bot, botLeft, SolvedGreen)
    drawSkewbFace(center, right, botRight, bot, SolvedRed)

    val outline = Path().apply {
        moveTo(top.x, top.y)
        lineTo(right.x, right.y)
        lineTo(botRight.x, botRight.y)
        lineTo(bot.x, bot.y)
        lineTo(botLeft.x, botLeft.y)
        lineTo(left.x, left.y)
        close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = minDim * 0.044f, join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedMegaminx() {
    val minDim = minOf(size.width, size.height)
    val cx = size.width * 0.5f
    val cy = size.height * 0.51f
    val outerR = minDim * 0.45f
    val innerR = outerR * 0.44f
    val strokeW = minDim * 0.030f
    val beltColors = arrayOf(
        SolvedGreen,
        SolvedRed,
        Color(0xFF1D4ED8),
        Color(0xFFFACC15),
        Color(0xFF7E22CE)
    )
    fun pentPt(r: Float, deg: Double): Offset {
        val rad = deg * kotlin.math.PI / 180.0
        return Offset(cx + (r * kotlin.math.cos(rad)).toFloat(), cy + (r * kotlin.math.sin(rad)).toFloat())
    }
    // 5 surrounding colored belt pentagon wedges
    val innerVerts = Array(5) { k -> pentPt(innerR, -90.0 + k * 72.0) }
    val outerVerts = Array(5) { k -> pentPt(outerR, -90.0 + k * 72.0) }
    val outerMids = Array(5) { k -> pentPt(outerR * 0.90f, -90.0 + k * 72.0 + 36.0) }
    for (k in 0 until 5) {
        val next = (k + 1) % 5
        drawQuad(innerVerts[k], outerVerts[k], outerMids[k], outerVerts[next], beltColors[k], strokeW)
        drawTri(innerVerts[k], outerMids[k], innerVerts[next], beltColors[k], strokeW)
    }
    // Outer decagonal silhouette
    val decOutline = Path().apply {
        moveTo(outerVerts[0].x, outerVerts[0].y)
        for (k in 0 until 5) {
            val next = (k + 1) % 5
            lineTo(outerMids[k].x, outerMids[k].y)
            lineTo(outerVerts[next].x, outerVerts[next].y)
        }
        close()
    }
    drawPath(decOutline, FrameDark, style = Stroke(width = minDim * 0.042f, join = StrokeJoin.Round))
    // Central white pentagon face + inner star cut
    val centerPath = Path().apply {
        moveTo(innerVerts[0].x, innerVerts[0].y)
        for (k in 1 until 5) lineTo(innerVerts[k].x, innerVerts[k].y)
        close()
    }
    drawPath(centerPath, SolvedWhite)
    drawPath(centerPath, FrameDark, style = Stroke(width = strokeW * 1.15f, join = StrokeJoin.Round))
    val coreR = innerR * 0.50f
    val coreVerts = Array(5) { k -> pentPt(coreR, -90.0 + k * 72.0) }
    val corePath = Path().apply {
        moveTo(coreVerts[0].x, coreVerts[0].y)
        for (k in 1 until 5) lineTo(coreVerts[k].x, coreVerts[k].y)
        close()
    }
    drawPath(corePath, FrameDark, style = Stroke(width = strokeW * 0.75f, join = StrokeJoin.Round))
    for (k in 0 until 5) {
        drawLine(FrameDark, innerVerts[k], coreVerts[k], strokeWidth = strokeW * 0.7f)
    }
}

private fun DrawScope.drawSolvedSquare1() {
    val minDim = minOf(size.width, size.height)
    val radius = minDim * 0.44f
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

    val strokeW = minDim * 0.036f
    fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

    // Base U / F / R faces
    drawQuad(top, right, center, left, SolvedWhite, strokeW)
    drawQuad(left, center, bot, botLeft, SolvedGreen, strokeW)
    drawQuad(center, right, botRight, bot, SolvedRed, strokeW)

    // Square-1 horizontal layer cuts (top 1/3, middle equator 1/3, bottom 1/3)
    val l1 = lerp(left, botLeft, 0.34f); val c1 = lerp(center, bot, 0.34f); val r1 = lerp(right, botRight, 0.34f)
    val l2 = lerp(left, botLeft, 0.66f); val c2 = lerp(center, bot, 0.66f); val r2 = lerp(right, botRight, 0.66f)
    drawLine(FrameDark, l1, c1, strokeW); drawLine(FrameDark, c1, r1, strokeW)
    drawLine(FrameDark, l2, c2, strokeW); drawLine(FrameDark, c2, r2, strokeW)

    // Diagonal +15°/+195° slice seam across U and front/right vertical cuts
    val uFrontCut = lerp(left, center, 0.64f)
    val uBackCut = lerp(top, right, 0.36f)
    drawLine(FrameDark, uFrontCut, uBackCut, strokeW)
    drawLine(FrameDark, lerp(left, center, 0.36f), lerp(botLeft, bot, 0.36f), strokeW * 0.85f)
    drawLine(FrameDark, uFrontCut, lerp(center, bot, 0.34f).let { Offset(lerp(left, center, 0.64f).x, it.y) }, strokeW * 0.9f)
    drawLine(FrameDark, lerp(center, right, 0.38f), lerp(bot, botRight, 0.38f), strokeW * 0.85f)

    // Crisp outer silhouette
    val outline = Path().apply {
        moveTo(top.x, top.y); lineTo(right.x, right.y); lineTo(botRight.x, botRight.y)
        lineTo(bot.x, bot.y); lineTo(botLeft.x, botLeft.y); lineTo(left.x, left.y); close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = minDim * 0.044f, join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedMirrorCube() {
    val minDim = minOf(size.width, size.height)
    val radius = minDim * 0.44f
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
    val strokeW = minDim * 0.032f

    fun bilerp(a: Offset, b: Offset, c: Offset, d: Offset, u: Float, v: Float): Offset {
        val ab = Offset(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)
        val dc = Offset(d.x + (c.x - d.x) * u, d.y + (c.y - d.y) * u)
        return Offset(ab.x + (dc.x - ab.x) * v, ab.y + (dc.y - ab.y) * v)
    }

    // Unequal cuts visually highlight Mirror Cube's asymmetric layers
    val cutsX = floatArrayOf(0f, 0.22f, 0.56f, 1f)
    val cutsY = floatArrayOf(0f, 0.20f, 0.54f, 1f)
    val cutsZ = floatArrayOf(0f, 0.24f, 0.58f, 1f)

    for (r in 0..2) for (c in 0..2) {
        drawQuad(
            bilerp(top, right, center, left, cutsX[c], cutsZ[r]),
            bilerp(top, right, center, left, cutsX[c + 1], cutsZ[r]),
            bilerp(top, right, center, left, cutsX[c + 1], cutsZ[r + 1]),
            bilerp(top, right, center, left, cutsX[c], cutsZ[r + 1]),
            Color(0xFFE2E8F0), strokeW
        )
        drawQuad(
            bilerp(left, center, bot, botLeft, cutsZ[c], cutsY[r]),
            bilerp(left, center, bot, botLeft, cutsZ[c + 1], cutsY[r]),
            bilerp(left, center, bot, botLeft, cutsZ[c + 1], cutsY[r + 1]),
            bilerp(left, center, bot, botLeft, cutsZ[c], cutsY[r + 1]),
            Color(0xFFBDC7D6), strokeW
        )
        drawQuad(
            bilerp(center, right, botRight, bot, cutsX[c], cutsY[r]),
            bilerp(center, right, botRight, bot, cutsX[c + 1], cutsY[r]),
            bilerp(center, right, botRight, bot, cutsX[c + 1], cutsY[r + 1]),
            bilerp(center, right, botRight, bot, cutsX[c], cutsY[r + 1]),
            Color(0xFF94A3B8), strokeW
        )
    }
    val outline = Path().apply {
        moveTo(top.x, top.y); lineTo(right.x, right.y); lineTo(botRight.x, botRight.y)
        lineTo(bot.x, bot.y); lineTo(botLeft.x, botLeft.y); lineTo(left.x, left.y); close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = minDim * 0.044f, join = StrokeJoin.Round))
}

private fun DrawScope.drawSolvedMastermorphix() {
    val minDim = minOf(size.width, size.height)
    val cx = size.width * 0.5f
    val apex = Offset(cx, size.height * 0.12f)
    val front = Offset(cx, size.height * 0.90f)
    val left = Offset(size.width * 0.10f, size.height * 0.63f)
    val right = Offset(size.width * 0.90f, size.height * 0.63f)
    val strokeW = minDim * 0.032f

    // Plump pillowed Zongzi control points bulging smoothly outward from the straight edges
    val ctrlAL = Offset(size.width * 0.19f, size.height * 0.27f)
    val ctrlAR = Offset(size.width * 0.81f, size.height * 0.27f)
    val ctrlLF = Offset(size.width * 0.21f, size.height * 0.86f)
    val ctrlFR = Offset(size.width * 0.79f, size.height * 0.86f)
    val ctrlRidge = Offset(cx, size.height * 0.50f)

    // Left plump green face
    val leftFace = Path().apply {
        moveTo(apex.x, apex.y)
        quadraticTo(ctrlRidge.x, ctrlRidge.y, front.x, front.y)
        quadraticTo(ctrlLF.x, ctrlLF.y, left.x, left.y)
        quadraticTo(ctrlAL.x, ctrlAL.y, apex.x, apex.y)
        close()
    }
    drawPath(leftFace, SolvedGreen)

    // Right plump red face
    val rightFace = Path().apply {
        moveTo(apex.x, apex.y)
        quadraticTo(ctrlAR.x, ctrlAR.y, right.x, right.y)
        quadraticTo(ctrlFR.x, ctrlFR.y, front.x, front.y)
        quadraticTo(ctrlRidge.x, ctrlRidge.y, apex.x, apex.y)
        close()
    }
    drawPath(rightFace, SolvedRed)

    // Subtle yellow apex highlight cap mimicking a wrapped zongzi leaf crown
    val capHighlight = Path().apply {
        moveTo(apex.x, apex.y)
        quadraticTo(size.width * 0.41f, size.height * 0.23f, size.width * 0.35f, size.height * 0.31f)
        quadraticTo(cx, size.height * 0.25f, size.width * 0.65f, size.height * 0.31f)
        quadraticTo(size.width * 0.59f, size.height * 0.23f, apex.x, apex.y)
        close()
    }
    drawPath(capHighlight, Color(0xFFFACC15).copy(alpha = 0.28f))

    fun qPt(p0: Offset, c: Offset, p1: Offset, t: Float): Offset {
        val u = 1f - t
        return Offset(
            u * u * p0.x + 2f * u * t * c.x + t * t * p1.x,
            u * u * p0.y + 2f * u * t * c.y + t * t * p1.y
        )
    }

    // Curved 3x3 internal cuts wrapped around the bulging zongzi belly
    val lCut1 = qPt(apex, ctrlAL, left, 0.34f)
    val lCut2 = qPt(apex, ctrlAL, left, 0.68f)
    val fCut1 = qPt(left, ctrlLF, front, 0.36f)
    val fCut2 = qPt(left, ctrlLF, front, 0.72f)
    val rCut1 = qPt(apex, ctrlAR, right, 0.34f)
    val rCut2 = qPt(apex, ctrlAR, right, 0.68f)
    val frCut1 = qPt(front, ctrlFR, right, 0.28f)
    val frCut2 = qPt(front, ctrlFR, right, 0.64f)
    val midCut1 = qPt(apex, ctrlRidge, front, 0.34f)
    val midCut2 = qPt(apex, ctrlRidge, front, 0.68f)

    fun drawCurvedCut(a: Offset, c: Offset, b: Offset) {
        val p = Path().apply {
            moveTo(a.x, a.y)
            quadraticTo(c.x, c.y, b.x, b.y)
        }
        drawPath(p, FrameDark, style = Stroke(width = strokeW * 0.85f, join = StrokeJoin.Round))
    }

    drawCurvedCut(lCut1, Offset(size.width * 0.36f, size.height * 0.42f), fCut1)
    drawCurvedCut(lCut2, Offset(size.width * 0.32f, size.height * 0.61f), fCut2)
    drawCurvedCut(midCut1, Offset(size.width * 0.34f, size.height * 0.56f), lCut2)
    drawCurvedCut(midCut2, Offset(size.width * 0.34f, size.height * 0.72f), fCut1)

    drawCurvedCut(rCut1, Offset(size.width * 0.64f, size.height * 0.42f), frCut2)
    drawCurvedCut(rCut2, Offset(size.width * 0.68f, size.height * 0.61f), frCut1)
    drawCurvedCut(midCut1, Offset(size.width * 0.66f, size.height * 0.56f), rCut2)
    drawCurvedCut(midCut2, Offset(size.width * 0.66f, size.height * 0.72f), frCut2)

    // Central curved ridge + crisp plump outer zongzi silhouette
    val ridge = Path().apply {
        moveTo(apex.x, apex.y)
        quadraticTo(ctrlRidge.x, ctrlRidge.y, front.x, front.y)
    }
    drawPath(ridge, FrameDark, style = Stroke(width = strokeW, join = StrokeJoin.Round))

    val outline = Path().apply {
        moveTo(apex.x, apex.y)
        quadraticTo(ctrlAR.x, ctrlAR.y, right.x, right.y)
        quadraticTo(ctrlFR.x, ctrlFR.y, front.x, front.y)
        quadraticTo(ctrlLF.x, ctrlLF.y, left.x, left.y)
        quadraticTo(ctrlAL.x, ctrlAL.y, apex.x, apex.y)
        close()
    }
    drawPath(outline, FrameDark, style = Stroke(width = minDim * 0.044f, join = StrokeJoin.Round))
}
