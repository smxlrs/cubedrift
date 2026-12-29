package com.kubodrift.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kubodrift.app.ui.theme.CubeColors
import kotlinx.coroutines.launch

enum class IconClickEffect {
    NONE,
    SPIN_360,
    SHAKE_WIGGLE,
    POP_BOUNCE,
    NUDGE_LEFT,
    NUDGE_RIGHT
}

/**
 * Tactile circular glass button with spring press compression, glowing border flash,
 * and expressive GPU-accelerated icon micro-animations on click.
 */
@Composable
fun InteractiveCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    isActive: Boolean = false,
    tint: Color = CubeColors.TextPrimary,
    activeAccentColor: Color = CubeColors.AccentCyan,
    containerBrush: Brush = SolidColor(CubeColors.SurfaceGlass),
    borderWidth: Dp = 1.dp,
    showBorder: Boolean = true,
    iconRotationDeg: Float = 0f,
    clickEffect: IconClickEffect = IconClickEffect.POP_BOUNCE,
    iconContent: (@Composable (Modifier) -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.84f else 1f,
        animationSpec = spring(
            dampingRatio = 0.52f,
            stiffness = 480f
        ),
        label = "CircleBtnPressScale"
    )

    val glowAlpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0f
            isPressed -> 0.24f
            isActive -> 0.14f
            else -> 0f
        },
        animationSpec = tween(durationMillis = if (isPressed) 70 else 240),
        label = "CircleBtnGlow"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> CubeColors.BorderHairline.copy(alpha = 0.45f)
            isPressed -> activeAccentColor.copy(alpha = 0.90f)
            isActive -> activeAccentColor.copy(alpha = 0.78f)
            else -> CubeColors.BorderHairline
        },
        animationSpec = tween(durationMillis = if (isPressed) 70 else 220),
        label = "CircleBtnBorder"
    )

    val continuousRot by animateFloatAsState(
        targetValue = iconRotationDeg,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = 420f
        ),
        label = "CircleBtnIconRot"
    )

    val effectRot = remember { Animatable(0f) }
    val effectScale = remember { Animatable(1f) }
    val effectTxPx = remember { Animatable(0f) }

    fun triggerClickEffect() {
        val nudgePx = with(density) { 4.dp.toPx() }
        scope.launch {
            when (clickEffect) {
                IconClickEffect.SPIN_360 -> {
                    effectRot.snapTo(0f)
                    effectRot.animateTo(
                        targetValue = 360f,
                        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
                    )
                    effectRot.snapTo(0f)
                }
                IconClickEffect.SHAKE_WIGGLE -> {
                    launch {
                        effectScale.snapTo(1.18f)
                        effectScale.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.45f, stiffness = 460f)
                        )
                    }
                    effectRot.snapTo(0f)
                    effectRot.animateTo(-16f, tween(60))
                    effectRot.animateTo(14f, tween(70))
                    effectRot.animateTo(-6f, tween(65))
                    effectRot.animateTo(0f, tween(65))
                }
                IconClickEffect.POP_BOUNCE -> {
                    effectScale.snapTo(1.22f)
                    effectScale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.45f, stiffness = 480f)
                    )
                }
                IconClickEffect.NUDGE_LEFT -> {
                    effectTxPx.snapTo(-nudgePx)
                    effectTxPx.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 500f)
                    )
                }
                IconClickEffect.NUDGE_RIGHT -> {
                    effectTxPx.snapTo(nudgePx)
                    effectTxPx.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.46f, stiffness = 500f)
                    )
                }
                IconClickEffect.NONE -> Unit
            }
        }
    }

    val iconModifier = Modifier.graphicsLayer {
        rotationZ = continuousRot + effectRot.value
        scaleX = effectScale.value
        scaleY = effectScale.value
        translationX = effectTxPx.value
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(CircleShape)
            .background(containerBrush)
            .then(
                if (glowAlpha > 0.005f) {
                    Modifier.background(activeAccentColor.copy(alpha = glowAlpha))
                } else {
                    Modifier
                }
            )
            .then(
                if (showBorder) {
                    Modifier.border(borderWidth, borderColor, CircleShape)
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                triggerClickEffect()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (iconContent != null) {
            iconContent(iconModifier)
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = iconModifier.size(iconSize)
            )
        }
    }
}
