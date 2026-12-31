package com.kubodrift.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubodrift.app.cube.AlgorithmCategory
import com.kubodrift.app.cube.AlgorithmLibrary
import com.kubodrift.app.cube.PuzzleAlgorithmEntry
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.ui.components.PuzzlePickerButton
import com.kubodrift.app.ui.components.PuzzlePickerPopoverOverlay
import com.kubodrift.app.ui.theme.CubeColors

private fun filterAlgorithms(
    puzzle: PuzzleType,
    tab: Int,
    cfopFilter: AlgorithmCategory?
): List<PuzzleAlgorithmEntry> {
    val all = AlgorithmLibrary.forPuzzle(puzzle)
    return if (tab == 0) {
        all.filter { !it.isAdvanced }
    } else {
        val advanced = all.filter { it.isAdvanced }
        if (cfopFilter != null) {
            advanced.filter { it.category == cfopFilter }
        } else {
            advanced
        }
    }
}

@Composable
fun LearnScreen(
    hapticEnabled: Boolean,
    selectedPuzzle: PuzzleType = PuzzleType.CUBE_3,
    onSelectPuzzle: (PuzzleType) -> Unit = {},
    highlightAlgId: String? = null,
    highlightAlgPuzzle: PuzzleType? = null,
    highlightAlgTab: Int = 0,
    highlightAlgCfopFilter: AlgorithmCategory? = null,
    highlightAlgNonce: Long = 0L,
    onConsumeHighlight: () -> Unit = {},
    onDemoAlgorithm: (PuzzleAlgorithmEntry, Int, AlgorithmCategory?) -> Unit
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val haptic = LocalHapticFeedback.current
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp

    var activeTab by remember { mutableIntStateOf(0) } // 0=Beginner, 1=Advanced (CFOP / Ortega / Advanced)
    var cfopFilter by remember { mutableStateOf<AlgorithmCategory?>(null) }
    val beginnerGridState = rememberLazyGridState()
    val advancedGridState = rememberLazyGridState()
    var flashingId by remember { mutableStateOf<String?>(null) }
    val flashAnim = remember { Animatable(0f) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var pickerAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(highlightAlgNonce) {
        if (highlightAlgNonce > 0L && highlightAlgId != null) {
            val targetPuzzle = highlightAlgPuzzle ?: selectedPuzzle
            if (targetPuzzle != selectedPuzzle) {
                onSelectPuzzle(targetPuzzle)
            }
            activeTab = highlightAlgTab
            cfopFilter = highlightAlgCfopFilter
            val targetList = filterAlgorithms(targetPuzzle, highlightAlgTab, highlightAlgCfopFilter)
            val idx = targetList.indexOfFirst { it.id == highlightAlgId }
            if (idx >= 0) {
                val targetGrid = if (highlightAlgTab == 0) beginnerGridState else advancedGridState
                targetGrid.scrollToItem(idx)
            }
            flashingId = highlightAlgId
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = fs.learnTitle,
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

                // 2-tab Beginner / Advanced segmented capsule for ALL 12 puzzles (dock-style sliding pill)
                val tabLabels = when (selectedPuzzle) {
                    PuzzleType.CUBE_3 -> listOf(fs.learnTabLbl, fs.learnTabCfop)
                    PuzzleType.CUBE_2 -> listOf(fs.learnTabLbl, fs.learnTabOrtega)
                    else -> listOf(fs.learnTabLbl, fs.learnTabAdvanced)
                }
                val isDark = CubeColors.isDark
                val pillShape = RoundedCornerShape(17.dp)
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(42.dp)
                        .clip(RoundedCornerShape(21.dp))
                        .background(CubeColors.SurfaceCard)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(21.dp))
                        .padding(4.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val slotWidth = maxWidth / tabLabels.size
                        val indicatorOffset by animateDpAsState(
                            targetValue = slotWidth * activeTab,
                            animationSpec = tween(durationMillis = 220),
                            label = "LearnTabOffset"
                        )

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
                            tabLabels.forEachIndexed { idx, label ->
                                val selected = activeTab == idx
                                val tint by animateColorAsState(
                                    targetValue = if (selected) CubeColors.AccentCyan else CubeColors.TextSecondary,
                                    animationSpec = tween(180),
                                    label = "LearnTabTint"
                                )
                                val scale by animateFloatAsState(
                                    targetValue = if (selected) 1.03f else 0.97f,
                                    animationSpec = tween(180),
                                    label = "LearnTabScale"
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(pillShape)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            if (!selected) {
                                                if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeTab = idx
                                            }
                                        }
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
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

            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(tween(260)) togetherWith fadeOut(tween(220))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "LearnTabContentTransition"
            ) { tab ->
                val tabEntries = remember(selectedPuzzle, tab, cfopFilter) {
                    filterAlgorithms(selectedPuzzle, tab, cfopFilter)
                }
                val tabGridState = if (tab == 0) beginnerGridState else advancedGridState

                val availableCategories = remember(selectedPuzzle) {
                    listOf(AlgorithmCategory.F2L, AlgorithmCategory.OLL, AlgorithmCategory.PLL).filter { cat ->
                        AlgorithmLibrary.forPuzzle(selectedPuzzle).any { it.isAdvanced && it.category == cat }
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    if (tab == 1 && availableCategories.size >= 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val filters = listOf(null to fs.learnAll) +
                                availableCategories.map { cat -> cat to fs.learnFilterLabel(selectedPuzzle, cat) }
                            for ((cat, label) in filters) {
                                val selected = cfopFilter == cat
                                Box(
                                    modifier = Modifier
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(15.dp))
                                        .background(if (selected) CubeColors.PillSelectedBg else CubeColors.SurfaceCard)
                                        .border(
                                            1.dp,
                                            if (selected) CubeColors.AccentCyan else CubeColors.BorderHairline,
                                            RoundedCornerShape(15.dp)
                                        )
                                        .clickable {
                                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            cfopFilter = cat
                                        }
                                        .padding(horizontal = 12.dp),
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
                    }

                    LazyVerticalGrid(
                        state = tabGridState,
                        columns = GridCells.Fixed(if (isTabletLandscape) 2 else 1),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 104.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(tabEntries, key = { it.id }) { entry ->
                            val badge = entry.badgeOverride ?: entry.stepNumber?.let { fs.learnStepLabel(it) } ?: entry.category.name
                            val badgeAccent = when (entry.category) {
                                AlgorithmCategory.LBL -> CubeColors.AccentCyan
                                AlgorithmCategory.F2L -> CubeColors.AccentEmerald
                                AlgorithmCategory.OLL -> CubeColors.AccentAmber
                                AlgorithmCategory.PLL -> CubeColors.AccentIndigo
                            }
                            AlgorithmCard(
                                entry = entry,
                                badge = badge,
                                badgeAccent = badgeAccent,
                                title = fs.algName(entry.id),
                                tip = fs.algTip(entry.id),
                                demoLabel = fs.learnDemo3d,
                                flashAlpha = if (flashingId == entry.id) flashAnim.value else 0f,
                                onDemo = {
                                    if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDemoAlgorithm(entry, tab, cfopFilter)
                                }
                            )
                        }
                    }
                }
            }
        }

        PuzzlePickerPopoverOverlay(
            expanded = pickerExpanded,
            selectedType = selectedPuzzle,
            anchorRect = pickerAnchorRect,
            rootBounds = rootBounds,
            hapticEnabled = hapticEnabled,
            onSelect = { next ->
                if (next != selectedPuzzle) {
                    onSelectPuzzle(next)
                    activeTab = 0
                    cfopFilter = null
                }
            },
            onDismiss = { pickerExpanded = false }
        )
    }
}

@Composable
private fun AlgorithmCard(
    entry: PuzzleAlgorithmEntry,
    badge: String,
    badgeAccent: Color,
    title: String,
    tip: String,
    demoLabel: String,
    flashAlpha: Float = 0f,
    onDemo: () -> Unit
) {
    val borderWidth = (1f + 1.5f * flashAlpha).dp
    val borderColor = lerp(CubeColors.BorderHairline, CubeColors.AccentCyan, flashAlpha)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CubeColors.SurfaceCard)
            .border(borderWidth, borderColor, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeAccent.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeAccent
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = CubeColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        )
                        .clickable(onClick = onDemo)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = demoLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            if (tip.isNotEmpty()) {
                Text(
                    text = tip,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = CubeColors.TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CubeColors.SurfaceElevated)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = entry.notation,
                    style = TextStyle(textDirection = TextDirection.Ltr),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = CubeColors.AccentCyan
                )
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
