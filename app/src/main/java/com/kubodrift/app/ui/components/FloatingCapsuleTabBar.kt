package com.kubodrift.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.ui.AppScreen
import com.kubodrift.app.ui.theme.CubeColors

private data class TabItem(
    val screen: AppScreen,
    val icon: ImageVector,
    val label: String
)

/**
 * Floating translucent capsule bottom tab bar with layered glass sheen,
 * specular vertical border, and smooth sliding active highlight pill.
 */
@Composable
fun FloatingCapsuleTabBar(
    currentScreen: AppScreen,
    hapticEnabled: Boolean,
    onSelectScreen: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val haptic = LocalHapticFeedback.current
    val isDark = CubeColors.isDark

    val tabs = remember(fs) {
        listOf(
            TabItem(AppScreen.SOLVE, Icons.Rounded.ViewInAr, fs.tabSolve),
            TabItem(AppScreen.PATTERNS, Icons.Rounded.GridView, fs.tabPatterns),
            TabItem(AppScreen.TIMER, Icons.Rounded.Timer, fs.tabTimer),
            TabItem(AppScreen.LEARN, Icons.Rounded.School, fs.tabLearn)
        )
    }
    val selectedIndex = tabs.indexOfFirst { it.screen == currentScreen }.coerceAtLeast(0)

    val outerShape = RoundedCornerShape(30.dp)
    val pillShape = RoundedCornerShape(24.dp)

    val glassBase = if (isDark) Color(0xD9101829) else Color(0xE8FFFFFF)
    val glassSheen = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.02f), Color.Transparent)
        } else {
            listOf(Color.White.copy(alpha = 0.85f), Color.White.copy(alpha = 0.25f), Color.Transparent)
        }
    )
    val specularBorder = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(Color.White.copy(alpha = 0.26f), Color(0x3394A3B8), Color.White.copy(alpha = 0.06f))
        } else {
            listOf(Color.White.copy(alpha = 0.95f), Color(0x280F172A), Color(0x180F172A))
        }
    )
    val activePillBg = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(CubeColors.AccentCyan.copy(alpha = 0.26f), CubeColors.AccentIndigo.copy(alpha = 0.22f))
        } else {
            listOf(CubeColors.AccentCyan.copy(alpha = 0.16f), CubeColors.AccentIndigo.copy(alpha = 0.12f))
        }
    )
    val activePillBorder = Brush.verticalGradient(
        colors = listOf(
            CubeColors.AccentCyan.copy(alpha = if (isDark) 0.65f else 0.50f),
            CubeColors.AccentIndigo.copy(alpha = if (isDark) 0.30f else 0.20f)
        )
    )

    Box(
        modifier = modifier
            .widthIn(max = 390.dp)
            .fillMaxWidth()
            .height(60.dp)
            .shadow(
                elevation = if (isDark) 18.dp else 14.dp,
                shape = outerShape,
                ambientColor = if (isDark) Color.Black else Color(0x330F172A),
                spotColor = if (isDark) Color(0x660284C7) else Color(0x220F172A)
            )
            .clip(outerShape)
            .background(glassBase)
            .background(glassSheen)
            .border(1.dp, specularBorder, outerShape)
            .padding(5.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = tween(durationMillis = 220),
                label = "ActiveTabOffset"
            )

            // Sliding translucent highlight capsule
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(activePillBg)
                    .border(1.dp, activePillBorder, pillShape)
            )

            Row(modifier = Modifier.fillMaxSize()) {
                tabs.forEachIndexed { idx, tab ->
                    val selected = idx == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (selected) CubeColors.AccentCyan else CubeColors.TextSecondary,
                        animationSpec = tween(180),
                        label = "TabTint"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.04f else 0.96f,
                        animationSpec = tween(180),
                        label = "TabScale"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(pillShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!selected) {
                                    if (hapticEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    onSelectScreen(tab.screen)
                                }
                            }
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
