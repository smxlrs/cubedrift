package com.kubodrift.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.data.SolveRecord
import com.kubodrift.app.data.TimerPenalty
import com.kubodrift.app.data.TimerStatsCalculator
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.components.PuzzlePickerButton
import com.kubodrift.app.ui.components.PuzzlePickerPopoverOverlay
import com.kubodrift.app.ui.theme.CubeColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TimerPhase {
    IDLE,
    HOLDING,
    READY,
    RUNNING
}

@Composable
fun TimerScreen(
    uiState: MainUiState,
    onSelectPuzzle: (PuzzleType) -> Unit,
    onRefreshScramble: () -> Unit,
    onRecordSolve: (Long) -> Unit,
    onTogglePenalty: (Long, TimerPenalty) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    onClearRecords: () -> Unit,
    onTimerActiveChanged: (Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp

    var phase by remember { mutableStateOf(TimerPhase.IDLE) }
    var isFullScreen by remember { mutableStateOf(false) }
    var showScrambleDialog by remember { mutableStateOf(false) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var startNanos by remember { mutableLongStateOf(0L) }
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var pickerAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var scrambleBtnBounds by remember { mutableStateOf(Rect.Zero) }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var padBounds by remember { mutableStateOf(Rect.Zero) }
    var exitBtnBounds by remember { mutableStateOf(Rect.Zero) }

    val latestHapticActive by rememberUpdatedState(uiState.uiHapticActive)
    val latestOnRecordSolve by rememberUpdatedState(onRecordSolve)

    BackHandler(enabled = showScrambleDialog || isFullScreen || pickerExpanded) {
        when {
            showScrambleDialog -> showScrambleDialog = false
            isFullScreen -> {
                holdJob?.cancel()
                holdJob = null
                phase = TimerPhase.IDLE
                isFullScreen = false
            }
            pickerExpanded -> pickerExpanded = false
        }
    }

    // Keep last solved time displayed when idle after a solve
    LaunchedEffect(uiState.timerPuzzleType) {
        if (phase == TimerPhase.IDLE) elapsedMs = 0L
    }

    LaunchedEffect(isFullScreen, showScrambleDialog) {
        if (isFullScreen || showScrambleDialog) pickerExpanded = false
        onTimerActiveChanged(isFullScreen || showScrambleDialog)
    }

    LaunchedEffect(phase) {
        if (phase == TimerPhase.RUNNING) {
            while (phase == TimerPhase.RUNNING) {
                withFrameNanos {
                    val now = SystemClock.elapsedRealtimeNanos()
                    elapsedMs = ((now - startNanos) / 1_000_000L).coerceAtLeast(0L)
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            holdJob?.cancel()
            onTimerActiveChanged(false)
        }
    }

    val timerTextColor = when (phase) {
        TimerPhase.IDLE -> CubeColors.TextPrimary
        TimerPhase.HOLDING -> CubeColors.AccentAmber
        TimerPhase.READY -> CubeColors.AccentEmerald
        TimerPhase.RUNNING -> CubeColors.AccentCyan
    }
    val promptText = when (phase) {
        TimerPhase.IDLE -> fs.timerHoldPrompt
        TimerPhase.HOLDING -> fs.timerHoldPrompt
        TimerPhase.READY -> fs.timerReleasePrompt
        TimerPhase.RUNNING -> fs.timerTapStopPrompt
    }

    val timingPad: @Composable (Modifier) -> Unit = { padMod ->
        Box(
            modifier = padMod
                .clip(RoundedCornerShape(28.dp))
                .background(
                    when (phase) {
                        TimerPhase.READY -> CubeColors.BannerSuccessBg
                        TimerPhase.HOLDING -> CubeColors.BannerWarnBg
                        else -> CubeColors.SurfaceCard
                    }
                )
                .border(
                    width = if (phase == TimerPhase.READY || phase == TimerPhase.RUNNING) 1.5.dp else 1.dp,
                    color = when (phase) {
                        TimerPhase.READY -> CubeColors.AccentEmerald
                        TimerPhase.HOLDING -> CubeColors.AccentAmber
                        TimerPhase.RUNNING -> CubeColors.AccentCyan
                        TimerPhase.IDLE -> CubeColors.BorderHairline
                    },
                    shape = RoundedCornerShape(28.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = TimerStatsCalculator.formatTime(elapsedMs),
                    style = TextStyle(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum"
                    ),
                    fontFamily = FontFamily.Monospace,
                    fontSize = if (isTabletLandscape) 64.sp else 54.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = timerTextColor,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = promptText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (phase == TimerPhase.IDLE) CubeColors.TextMuted else timerTextColor
                )
            }
        }
    }

    val statsStrip: @Composable () -> Unit = {
        val stats = uiState.timerStats
        val bestStr = stats.bestMs?.let { TimerStatsCalculator.formatTime(it) } ?: "--"
        val ao5Str = when {
            stats.ao5IsDnf -> "DNF"
            stats.ao5Ms != null -> TimerStatsCalculator.formatTime(stats.ao5Ms)
            else -> "--"
        }
        val ao12Str = when {
            stats.ao12IsDnf -> "DNF"
            stats.ao12Ms != null -> TimerStatsCalculator.formatTime(stats.ao12Ms)
            else -> "--"
        }
        val meanStr = stats.meanMs?.let { TimerStatsCalculator.formatTime(it) } ?: "--"

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTile(fs.timerBest, bestStr, CubeColors.AccentEmerald, Modifier.weight(1f))
            StatTile(fs.timerAo5, ao5Str, CubeColors.AccentCyan, Modifier.weight(1f))
            StatTile(fs.timerAo12, ao12Str, CubeColors.AccentIndigo, Modifier.weight(1f))
            StatTile(fs.timerMean, meanStr, CubeColors.TextPrimary, Modifier.weight(1f))
        }
    }

    val historyHeader: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${fs.timerCount}: ${uiState.timerStats.count}",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = CubeColors.TextSecondary
            )
            if (uiState.timerRecords.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClearRecords()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = fs.timerClearAll,
                        tint = CubeColors.AccentRose,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = fs.timerClearAll,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = CubeColors.AccentRose
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.Background)
            .onGloballyPositioned { coords -> rootBounds = coords.boundsInRoot() }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val globalPos = Offset(rootBounds.left + down.position.x, rootBounds.top + down.position.y)
                    if (!isFullScreen) {
                        if (pickerExpanded || showScrambleDialog || padBounds.isEmpty || !padBounds.contains(globalPos)) {
                            return@awaitEachGesture
                        }
                    } else if (phase == TimerPhase.IDLE && !exitBtnBounds.isEmpty && exitBtnBounds.contains(globalPos)) {
                        return@awaitEachGesture
                    }

                    down.consume()
                    if (phase == TimerPhase.RUNNING) {
                        val stoppedMs = ((SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L)
                            .coerceAtLeast(10L)
                        elapsedMs = stoppedMs
                        phase = TimerPhase.IDLE
                        isFullScreen = false
                        if (latestHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        latestOnRecordSolve(stoppedMs)
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.none { it.pressed }) break
                        }
                        return@awaitEachGesture
                    }

                    if (!isFullScreen) {
                        elapsedMs = 0L
                        isFullScreen = true
                    }
                    exitBtnBounds = Rect.Zero
                    holdJob?.cancel()
                    holdJob = scope.launch {
                        delay(90L)
                        if (isFullScreen && phase == TimerPhase.IDLE) {
                            phase = TimerPhase.HOLDING
                        }
                        delay(260L)
                        if (isFullScreen && phase == TimerPhase.HOLDING) {
                            phase = TimerPhase.READY
                            if (latestHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    }

                    while (true) {
                        val ev = awaitPointerEvent()
                        if (ev.changes.none { it.pressed }) break
                    }

                    holdJob?.cancel()
                    holdJob = null
                    if (isFullScreen && phase == TimerPhase.READY) {
                        startNanos = SystemClock.elapsedRealtimeNanos()
                        elapsedMs = 0L
                        phase = TimerPhase.RUNNING
                    } else {
                        phase = TimerPhase.IDLE
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (!isFullScreen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = fs.timerTitle,
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CubeColors.TextPrimary,
                        letterSpacing = (-0.4).sp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    PuzzlePickerButton(
                        selectedType = uiState.timerPuzzleType,
                        expanded = pickerExpanded,
                        hapticEnabled = uiState.uiHapticActive,
                        onAnchorPositioned = { rect -> pickerAnchorRect = rect },
                        onClick = { pickerExpanded = !pickerExpanded }
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .onGloballyPositioned { coords -> scrambleBtnBounds = coords.boundsInRoot() }
                            .clip(RoundedCornerShape(18.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                            .clickable {
                                if (uiState.uiHapticActive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                pickerExpanded = false
                                onRefreshScramble()
                                showScrambleDialog = true
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = strings.scramble,
                            tint = CubeColors.AccentCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = strings.scramble,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubeColors.TextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

        if (isFullScreen) {
            // Distraction-free full-screen timing surface
            Box(modifier = Modifier.fillMaxSize()) {
                timingPad(
                    Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                )
                if (phase == TimerPhase.IDLE) {
                    InteractiveCircleButton(
                        icon = Icons.Rounded.ArrowBackIosNew,
                        contentDescription = strings.back,
                        size = 40.dp,
                        iconSize = 16.dp,
                        clickEffect = IconClickEffect.NUDGE_LEFT,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(28.dp)
                            .onGloballyPositioned { coords -> exitBtnBounds = coords.boundsInRoot() },
                        onClick = {
                            if (uiState.uiHapticActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            holdJob?.cancel()
                            holdJob = null
                            phase = TimerPhase.IDLE
                            isFullScreen = false
                        }
                    )
                }
            }
        } else if (isTabletLandscape) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, bottom = 84.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    timingPad(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .onGloballyPositioned { coords -> padBounds = coords.boundsInRoot() }
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    statsStrip()
                    historyHeader()
                    TimerHistoryList(
                        records = uiState.timerRecords,
                        emptyText = fs.timerHistoryEmptyTablet,
                        deleteDesc = fs.timerDelete,
                        hapticEnabled = uiState.uiHapticActive,
                        onTogglePenalty = onTogglePenalty,
                        onDeleteRecord = onDeleteRecord,
                        modifier = Modifier.weight(1f),
                        bottomPadding = 16.dp
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                timingPad(
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .onGloballyPositioned { coords -> padBounds = coords.boundsInRoot() }
                )
                statsStrip()
                historyHeader()
                TimerHistoryList(
                    records = uiState.timerRecords,
                    emptyText = fs.timerHistoryEmpty,
                    deleteDesc = fs.timerDelete,
                    hapticEnabled = uiState.uiHapticActive,
                    onTogglePenalty = onTogglePenalty,
                    onDeleteRecord = onDeleteRecord,
                    modifier = Modifier.weight(1f),
                    bottomPadding = 104.dp
                )
            }
        }
        }

        PuzzlePickerPopoverOverlay(
            expanded = pickerExpanded && !isFullScreen && !showScrambleDialog,
            selectedType = uiState.timerPuzzleType,
            anchorRect = pickerAnchorRect,
            rootBounds = rootBounds,
            hapticEnabled = uiState.uiHapticActive,
            onSelect = onSelectPuzzle,
            onDismiss = { pickerExpanded = false }
        )

        val scrambleOrigin = if (!rootBounds.isEmpty && !scrambleBtnBounds.isEmpty && rootBounds.width > 0f && rootBounds.height > 0f) {
            TransformOrigin(
                pivotFractionX = ((scrambleBtnBounds.center.x - rootBounds.left) / rootBounds.width).coerceIn(0.1f, 0.95f),
                pivotFractionY = ((scrambleBtnBounds.center.y - rootBounds.top) / rootBounds.height).coerceIn(0.02f, 0.4f)
            )
        } else {
            TransformOrigin(0.85f, 0.08f)
        }
        TimerScrambleDialog(
            visible = showScrambleDialog && !isFullScreen,
            puzzleType = uiState.timerPuzzleType,
            scramble = uiState.timerScramble,
            transformOrigin = scrambleOrigin,
            hapticEnabled = uiState.uiHapticActive,
            onRefresh = onRefreshScramble,
            onDismiss = { showScrambleDialog = false }
        )
    }
}

private val SQ1_UNIT_REGEX = Regex("""\(\s*-?\d+\s*,\s*-?\d+\s*\)(?:\s*/)?|/""")

@Composable
private fun TimerScrambleDialog(
    visible: Boolean,
    puzzleType: PuzzleType,
    scramble: String,
    transformOrigin: TransformOrigin,
    hapticEnabled: Boolean,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val haptic = LocalHapticFeedback.current

    val stepCount = remember(puzzleType, scramble) {
        when {
            scramble.isBlank() -> 0
            puzzleType == PuzzleType.MEGAMINX -> scramble.lineSequence().count { it.isNotBlank() }
            puzzleType == PuzzleType.SQUARE_1 -> SQ1_UNIT_REGEX.findAll(scramble).count()
            else -> scramble.split(Regex("""\s+""")).count { it.isNotBlank() }
        }
    }

    SpringModalOverlay(
        visible = visible,
        transformOrigin = transformOrigin,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: title + puzzle chip + step badge + re-roll button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.scramble,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CubeColors.TextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(CubeColors.BadgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = strings.puzzleShort(puzzleType),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = CubeColors.AccentCyan
                    )
                }
                if (stepCount > 0) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (puzzleType == PuzzleType.MEGAMINX) "${stepCount}L" else "$stepCount",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.TextMuted
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                InteractiveCircleButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = fs.timerNewScramble,
                    size = 34.dp,
                    iconSize = 17.dp,
                    clickEffect = IconClickEffect.SPIN_360,
                    onClick = {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefresh()
                    }
                )
            }

            // Structured scrollable scramble container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CubeColors.SurfaceElevated)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(16.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                when (puzzleType) {
                    PuzzleType.MEGAMINX -> {
                        val lines = remember(scramble) {
                            scramble.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                        }
                        lines.forEachIndexed { idx, line ->
                            val tokens = line.split(Regex("""\s+""")).filter { it.isNotEmpty() }
                            val uToken = tokens.lastOrNull()?.takeIf { it.startsWith("U") }
                            val bodyText = if (uToken != null) tokens.dropLast(1).joinToString(" ") else line
                            val rowBg = if (idx % 2 == 0) CubeColors.SurfaceCard else Color.Transparent
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(rowBg)
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = (idx + 1).toString().padStart(2, '0'),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextMuted,
                                    modifier = Modifier.width(20.dp)
                                )
                                Text(
                                    text = bodyText,
                                    style = TextStyle(textDirection = TextDirection.Ltr),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (uToken != null) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(CubeColors.AccentCyan.copy(alpha = 0.16f))
                                            .padding(vertical = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = uToken,
                                            style = TextStyle(textDirection = TextDirection.Ltr),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CubeColors.AccentCyan,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PuzzleType.SQUARE_1 -> {
                        val units = remember(scramble) {
                            SQ1_UNIT_REGEX.findAll(scramble).map { it.value.trim() }.toList()
                        }
                        units.chunked(3).forEachIndexed { rowIdx, rowUnits ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = (rowIdx + 1).toString().padStart(2, '0'),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextMuted,
                                    modifier = Modifier.width(20.dp)
                                )
                                for (unit in rowUnits) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(CubeColors.SurfaceCard)
                                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 4.dp, vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = unit,
                                            style = TextStyle(textDirection = TextDirection.Ltr),
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = CubeColors.TextPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                repeat(3 - rowUnits.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    else -> {
                        val tokens = remember(scramble) {
                            scramble.split(Regex("""\s+""")).filter { it.isNotEmpty() }
                        }
                        tokens.chunked(5).forEachIndexed { rowIdx, rowTokens ->
                            val rowBg = if (rowIdx % 2 == 0) CubeColors.SurfaceCard else Color.Transparent
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(rowBg)
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = (rowIdx + 1).toString().padStart(2, '0'),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CubeColors.TextMuted,
                                    modifier = Modifier.width(22.dp)
                                )
                                for (tok in rowTokens) {
                                    Text(
                                        text = tok,
                                        style = TextStyle(textDirection = TextDirection.Ltr),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CubeColors.TextPrimary,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(5 - rowTokens.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Bottom-right Done CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                            )
                        )
                        .clickable {
                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        }
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.done,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(CubeColors.SurfaceCard)
            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = CubeColors.TextMuted,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TextStyle(
                textDirection = TextDirection.Ltr,
                fontFeatureSettings = "tnum"
            ),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun TimerHistoryList(
    records: List<SolveRecord>,
    emptyText: String,
    deleteDesc: String,
    hapticEnabled: Boolean,
    onTogglePenalty: (Long, TimerPenalty) -> Unit,
    onDeleteRecord: (Long) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: androidx.compose.ui.unit.Dp
) {
    val haptic = LocalHapticFeedback.current
    if (records.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(bottom = bottomPadding),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = emptyText,
                fontSize = 13.sp,
                color = CubeColors.TextMuted,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(records, key = { _, rec -> rec.id }) { idx, rec ->
            val solveNumber = records.size - idx
            val displayTime = when (rec.penalty) {
                TimerPenalty.NONE -> TimerStatsCalculator.formatTime(rec.timeMs)
                TimerPenalty.PLUS_TWO -> "${TimerStatsCalculator.formatTime(rec.timeMs + 2000L)}+"
                TimerPenalty.DNF -> "DNF"
            }
            val timeColor = when (rec.penalty) {
                TimerPenalty.NONE -> CubeColors.TextPrimary
                TimerPenalty.PLUS_TWO -> CubeColors.AccentAmber
                TimerPenalty.DNF -> CubeColors.AccentRose
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CubeColors.SurfaceCard)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "#$solveNumber",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CubeColors.TextMuted,
                    modifier = Modifier.width(30.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayTime,
                        style = TextStyle(
                            textDirection = TextDirection.Ltr,
                            fontFeatureSettings = "tnum"
                        ),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = timeColor
                    )
                    if (rec.scramble.isNotBlank()) {
                        Text(
                            text = rec.scramble.replace("\n", "  "),
                            style = TextStyle(textDirection = TextDirection.Ltr),
                            fontSize = 10.sp,
                            color = CubeColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                PenaltyChip(
                    label = "+2",
                    active = rec.penalty == TimerPenalty.PLUS_TWO,
                    activeColor = CubeColors.AccentAmber,
                    onClick = {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePenalty(rec.id, TimerPenalty.PLUS_TWO)
                    }
                )
                Spacer(modifier = Modifier.width(4.dp))
                PenaltyChip(
                    label = "DNF",
                    active = rec.penalty == TimerPenalty.DNF,
                    activeColor = CubeColors.AccentRose,
                    onClick = {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePenalty(rec.id, TimerPenalty.DNF)
                    }
                )
                Spacer(modifier = Modifier.width(4.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDeleteRecord(rec.id)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = deleteDesc,
                        tint = CubeColors.TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PenaltyChip(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(26.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeColor.copy(alpha = 0.22f) else CubeColors.SurfaceElevated)
            .border(
                1.dp,
                if (active) activeColor else CubeColors.BorderHairline,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) activeColor else CubeColors.TextSecondary
        )
    }
}
