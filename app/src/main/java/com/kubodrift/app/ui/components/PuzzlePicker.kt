package com.kubodrift.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.ui.theme.CubeColors

@Composable
fun PuzzlePickerButton(
    selectedType: PuzzleType,
    expanded: Boolean,
    hapticEnabled: Boolean,
    onAnchorPositioned: (Rect) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val puzzleChevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200, easing = LinearEasing),
        label = "PuzzleChevronRot"
    )
    Row(
        modifier = modifier
            .height(38.dp)
            .onGloballyPositioned { coords -> onAnchorPositioned(coords.boundsInRoot()) }
            .clip(RoundedCornerShape(12.dp))
            .background(if (expanded) CubeColors.PillSelectedBg else CubeColors.SurfaceElevated)
            .border(
                1.dp,
                if (expanded) CubeColors.AccentCyan else CubeColors.BorderHairline,
                RoundedCornerShape(12.dp)
            )
            .clickable {
                if (hapticEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
            .padding(start = 8.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PuzzleIcon(
            type = selectedType,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = strings.puzzleShort(selectedType),
            tint = if (expanded) CubeColors.AccentCyan else CubeColors.TextSecondary,
            modifier = Modifier
                .size(15.dp)
                .graphicsLayer { rotationZ = puzzleChevronRot }
        )
    }
}

@Composable
fun BoxScope.PuzzlePickerPopoverOverlay(
    expanded: Boolean,
    selectedType: PuzzleType,
    anchorRect: Rect,
    rootBounds: Rect,
    hapticEnabled: Boolean,
    onSelect: (PuzzleType) -> Unit,
    onDismiss: () -> Unit,
    includeScrim: Boolean = true
) {
    val strings = LocalAppStrings.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    BackHandler(enabled = expanded) {
        onDismiss()
    }

    if (includeScrim && expanded) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )
    }

    val puzzleMenuMaxWidthPx = with(density) { 290.dp.toPx() }
    val puzzleMenuStartPadPx = with(density) { 20.dp.toPx() }
    val puzzleOriginX = if (anchorRect != Rect.Zero) {
        val anchorLocalCenterX = if (isRtl && rootBounds.width > 0f) {
            (rootBounds.right - anchorRect.center.x) - puzzleMenuStartPadPx
        } else {
            (anchorRect.center.x - rootBounds.left) - puzzleMenuStartPadPx
        }
        (anchorLocalCenterX / puzzleMenuMaxWidthPx).coerceIn(0.08f, 0.92f)
    } else {
        if (isRtl) 0.56f else 0.44f
    }
    val puzzleOrigin = TransformOrigin(
        pivotFractionX = if (isRtl) 1f - puzzleOriginX else puzzleOriginX,
        pivotFractionY = 0f
    )
    AnimatedVisibility(
        visible = expanded,
        enter = SpringPopupSpecs.enterTransition(puzzleOrigin),
        exit = SpringPopupSpecs.exitTransition(puzzleOrigin),
        modifier = Modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(top = 64.dp, start = 20.dp, end = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 290.dp)
                .heightIn(max = 380.dp)
                .fillMaxWidth()
                .shadow(
                    elevation = 20.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = Color.Black.copy(alpha = 0.35f),
                    spotColor = Color.Black.copy(alpha = 0.35f)
                )
                .clip(RoundedCornerShape(22.dp))
                .background(CubeColors.SurfaceElevated)
                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (rowTypes in PuzzleType.entries.chunked(3)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (optionType in rowTypes) {
                        val isSelected = optionType == selectedType
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (isSelected) CubeColors.PillSelectedBg else CubeColors.SurfaceCard)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) CubeColors.AccentCyan else CubeColors.BorderHairline,
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .clickable {
                                    if (hapticEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelect(optionType)
                                    onDismiss()
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PuzzleIcon(
                                type = optionType,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = strings.puzzleShort(optionType),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) CubeColors.PillSelectedText else CubeColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}
