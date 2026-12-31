package com.kubodrift.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.cube.SolutionStage
import com.kubodrift.app.data.MoveMetric
import com.kubodrift.app.data.ScanColorProfile
import com.kubodrift.app.data.ScanTolerance
import com.kubodrift.app.data.ThemeMode
import com.kubodrift.app.data.TopFacePreference
import com.kubodrift.app.gl.Cube3DView
import com.kubodrift.app.gl.HandTwistCommit
import com.kubodrift.app.gl.rememberCubeGlController
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.featureStringsFor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.megaminx.MegaminxColor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.skewb.SkewbState
import kotlin.math.hypot
import com.kubodrift.app.ui.components.IconClickEffect
import com.kubodrift.app.ui.components.InteractiveCircleButton
import com.kubodrift.app.ui.components.PuzzlePickerButton
import com.kubodrift.app.ui.components.PuzzlePickerPopoverOverlay
import com.kubodrift.app.ui.components.SpringPopupSpecs
import com.kubodrift.app.ui.theme.CubeColors

@Composable
fun HomeSolveScreen(
    uiState: MainUiState,
    onSelectPuzzleType: (PuzzleType) -> Unit = {},
    onSolve: () -> Unit,
    onScramble: () -> Unit,
    onReset: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenEdit: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onJumpToStep: (Int) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectStepPauseMs: (Long) -> Unit = {},
    onSetThemeMode: (ThemeMode) -> Unit = {},
    onSetLanguage: (AppLanguage) -> Unit = {},
    onSetSoundEnabled: (Boolean) -> Unit = {},
    onSetTurnSoundEnabled: (Boolean) -> Unit = {},
    onSetManualCaptureSoundEnabled: (Boolean) -> Unit = {},
    onSetAutoCaptureSoundEnabled: (Boolean) -> Unit = {},
    onSetHapticEnabled: (Boolean) -> Unit = {},
    onSetUiHapticEnabled: (Boolean) -> Unit = {},
    onSetManualCaptureHapticEnabled: (Boolean) -> Unit = {},
    onSetAutoCaptureHapticEnabled: (Boolean) -> Unit = {},
    onSetMoveMetric: (MoveMetric) -> Unit = {},
    onSetScanColorProfile: (ScanColorProfile) -> Unit = {},
    onSetScanTolerance: (ScanTolerance) -> Unit = {},
    onSetTopFacePreference: (TopFacePreference) -> Unit = {},
    onDivingToScanChanged: (Boolean) -> Unit = {},
    onModalOverlayChanged: (Boolean) -> Unit = {},
    onToggleHandTwist: () -> Unit = {},
    onHandTwistCommitted: (HandTwistCommit) -> Unit = {},
    onAnimationFinished: (Long) -> Unit,
    onMoveQueueFinished: (Long) -> Unit = {}
) {
    val glController = rememberCubeGlController()
    LaunchedEffect(uiState.cameraResetNonce) {
        if (uiState.cameraResetNonce > 0L) glController.resetCamera()
    }
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val density = LocalDensity.current
    val accentCyan = CubeColors.AccentCyan
    val isLightMode = !CubeColors.isDark
    var isDivingToScan by remember { mutableStateOf(false) }
    LaunchedEffect(isDivingToScan) {
        onDivingToScanChanged(isDivingToScan)
    }
    DisposableEffect(Unit) {
        onDispose {
            onDivingToScanChanged(false)
            onModalOverlayChanged(false)
        }
    }
    var sizeMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var speedMenuExpanded by remember { mutableStateOf(false) }
    var pauseMenuExpanded by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var puzzleAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var speedAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var pauseAnchorRect by remember { mutableStateOf(Rect.Zero) }

    LaunchedEffect(showSettingsDialog, showAboutDialog) {
        onModalOverlayChanged(showSettingsDialog || showAboutDialog)
    }
    LaunchedEffect(uiState.hasSolution) {
        if (!uiState.hasSolution) {
            speedMenuExpanded = false
            pauseMenuExpanded = false
        }
    }

    val anyOverlayOpen = sizeMenuExpanded || moreMenuExpanded || speedMenuExpanded ||
        pauseMenuExpanded || showSettingsDialog || showAboutDialog
    BackHandler(enabled = anyOverlayOpen) {
        when {
            showSettingsDialog -> showSettingsDialog = false
            showAboutDialog -> showAboutDialog = false
            pauseMenuExpanded -> pauseMenuExpanded = false
            speedMenuExpanded -> speedMenuExpanded = false
            moreMenuExpanded -> moreMenuExpanded = false
            sizeMenuExpanded -> sizeMenuExpanded = false
        }
    }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (isDivingToScan) 0f else 1f,
        animationSpec = tween(durationMillis = 260),
        label = "ChromeFade"
    )
    val morphGridAlpha by animateFloatAsState(
        targetValue = if (isDivingToScan) 1f else 0f,
        animationSpec = tween(durationMillis = 480, delayMillis = 280),
        label = "MorphGridAlpha"
    )
    val morphGridScale by animateFloatAsState(
        targetValue = if (isDivingToScan) 1f else 1.16f,
        animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
        label = "MorphGridScale"
    )

    val targetMegaFace = remember(uiState.megaminxScannedFacesLab) {
        MegaminxState.SCAN_ORDER.firstOrNull { !uiState.megaminxScannedFacesLab.containsKey(it) }
            ?: MegaminxState.SCAN_ORDER.first()
    }
    val targetPyraFace = remember(uiState.pyraminxScannedFacesLab) {
        PyraminxFace.SCAN_ORDER.firstOrNull { !uiState.pyraminxScannedFacesLab.containsKey(it) }
            ?: PyraminxFace.SCAN_ORDER.first()
    }
    val targetSkewbFace = remember(uiState.skewbScannedFacesLab) {
        SkewbState.SCAN_ORDER.firstOrNull { !uiState.skewbScannedFacesLab.containsKey(it) }
            ?: SkewbState.SCAN_ORDER.first()
    }
    val targetNxNFace = remember(uiState.cubeSize, uiState.scannedFacesLab) {
        val order = CubeFace.scanOrderFor(uiState.cubeSize)
        order.firstOrNull { !uiState.scannedFacesLab.containsKey(it) } ?: order.first()
    }

    fun triggerScanTransition() {
        if (isDivingToScan) return
        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        isDivingToScan = true
        when {
            uiState.isPyraminx -> glController.startPyraminxScanDive(
                targetFace = targetPyraFace
            ) {
                onOpenScan()
            }
            uiState.isSkewb -> glController.startScanDive(
                targetFace = targetSkewbFace,
                centerless = true
            ) {
                onOpenScan()
            }
            uiState.isMegaminx -> glController.startMegaminxScanDive(
                targetFace = targetMegaFace
            ) {
                onOpenScan()
            }
            else -> {
                val isCenterless = !CubeFace.hasFixedCenter(uiState.cubeSize)
                glController.startScanDive(targetFace = targetNxNFace, centerless = isCenterless) {
                    onOpenScan()
                }
            }
        }
    }

    val hasTopBanner = uiState.errorBanner != null || uiState.statusBanner != null
    val configuration = LocalConfiguration.current
    val isTabletLandscape = configuration.screenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val tabletActionCardWidth = minOf(196.dp, (configuration.screenWidthDp.dp / 3f) - 24.dp)
        .coerceAtLeast(142.dp)

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val cubeCenterX = if (isTabletLandscape) (if (isRtl) 0.667f else 0.333f) else 0.50f
    val cubeCenterY = if (isTabletLandscape) {
        0.50f
    } else {
        (if (uiState.hasSolution) 0.39f else 0.40f) + (if (hasTopBanner) 0.025f else 0f)
    }
    val cubeFramingScale = if (isTabletLandscape) {
        1.42f
    } else {
        (if (uiState.hasSolution) 1.28f else 1.18f) + (if (hasTopBanner) 0.07f else 0f)
    }

    val stageOverlayContent: @Composable BoxScope.() -> Unit = {
        // Floating error / status banner overlaid so it never shifts or resizes anything
        // Exact same height (36.dp), top offset (8.dp), and capsule radius (18.dp) as 回正 pill
        androidx.compose.animation.AnimatedVisibility(
            visible = uiState.errorBanner != null || uiState.statusBanner != null,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer { alpha = chromeAlpha }
                .padding(
                    top = 8.dp,
                    start = if (isTabletLandscape) 96.dp else if (!uiState.hasSolution) 92.dp else 20.dp,
                    end = if (isTabletLandscape) 20.dp else 92.dp
                )
        ) {
            val isError = uiState.errorBanner != null
            val rawMsg = uiState.errorBanner ?: uiState.statusBanner
            val text = rawMsg?.let { strings.formatMessage(it) }.orEmpty()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isError) CubeColors.BannerErrorBg else CubeColors.BannerInfoBg)
                    .border(
                        1.dp,
                        if (isError) CubeColors.BannerErrorBorder else CubeColors.BannerInfoBorder,
                        RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = text,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (isError) CubeColors.BannerErrorText else CubeColors.BannerInfoText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Reset camera floating pill (pixel-aligned top/bottom edges with status banner)
        Row(
            modifier = Modifier
                .align(if (isTabletLandscape) Alignment.TopStart else Alignment.TopEnd)
                .graphicsLayer { alpha = chromeAlpha }
                .padding(
                    top = 8.dp,
                    start = if (isTabletLandscape) 20.dp else 0.dp,
                    end = if (isTabletLandscape) 0.dp else 20.dp
                )
                .height(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(CubeColors.SurfaceGlass)
                .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                .clickable { glController.resetCamera() }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ViewInAr,
                contentDescription = strings.recenter,
                tint = CubeColors.TextSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = strings.recenter,
                fontSize = 11.sp,
                color = CubeColors.TextSecondary
            )
        }

        // Hand-twist toggle pill: phone top-left mirroring 回正; tablet bottom-left aligned with 回正 & Dock
        if (!uiState.hasSolution) {
            val twistOn = uiState.handTwistEnabled
            val twistBg by animateColorAsState(
                targetValue = if (twistOn) CubeColors.PillSelectedBg else CubeColors.SurfaceGlass,
                animationSpec = tween(180),
                label = "HandTwistBg"
            )
            val twistBorder by animateColorAsState(
                targetValue = if (twistOn) CubeColors.AccentCyan else CubeColors.BorderHairline,
                animationSpec = tween(180),
                label = "HandTwistBorder"
            )
            val twistTint by animateColorAsState(
                targetValue = if (twistOn) CubeColors.AccentCyan else CubeColors.TextSecondary,
                animationSpec = tween(180),
                label = "HandTwistTint"
            )
            Row(
                modifier = Modifier
                    .align(if (isTabletLandscape) Alignment.BottomStart else Alignment.TopStart)
                    .graphicsLayer { alpha = chromeAlpha }
                    .padding(
                        top = if (isTabletLandscape) 0.dp else 8.dp,
                        start = 20.dp,
                        bottom = if (isTabletLandscape) 10.dp else 0.dp
                    )
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(twistBg)
                    .border(1.dp, twistBorder, RoundedCornerShape(18.dp))
                    .clickable {
                        if (uiState.uiHapticActive) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onToggleHandTwist()
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = strings.handTwist,
                    tint = twistTint,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = strings.handTwist,
                    fontSize = 11.sp,
                    fontWeight = if (twistOn) FontWeight.SemiBold else FontWeight.Normal,
                    color = twistTint
                )
            }
        }

        // Active move guidance pill near bottom of 3D stage (stays synced with animating forward move)
        if (uiState.hasSolution && !isDivingToScan) {
            val activeCubeMove = (if (uiState.isShapeMod3x3) uiState.shapeModActiveAnimation?.move else uiState.activeAnimation?.move)?.takeIf {
                uiState.currentStepIndex > 0 && uiState.solutionMoves.getOrNull(uiState.currentStepIndex - 1) == it
            } ?: uiState.currentMoveToExecute
            val activePyraminxMove = uiState.pyraminxActiveAnimation?.move?.takeIf {
                uiState.currentStepIndex > 0 && uiState.pyraminxSolutionMoves.getOrNull(uiState.currentStepIndex - 1) == it
            } ?: uiState.currentPyraminxMoveToExecute
            val activeSkewbMove = uiState.skewbActiveAnimation?.move?.takeIf {
                uiState.currentStepIndex > 0 && uiState.skewbSolutionMoves.getOrNull(uiState.currentStepIndex - 1) == it
            } ?: uiState.currentSkewbMoveToExecute
            val activeMegaminxMove = uiState.megaminxActiveAnimation?.move?.takeIf {
                uiState.currentStepIndex > 0 && uiState.megaminxSolutionMoves.getOrNull(uiState.currentStepIndex - 1) == it
            } ?: uiState.currentMegaminxMoveToExecute
            val activeSquare1Move = uiState.square1ActiveAnimation?.move?.takeIf {
                uiState.currentStepIndex > 0 && uiState.square1SolutionMoves.getOrNull(uiState.currentStepIndex - 1) == it
            } ?: uiState.currentSquare1MoveToExecute

            val activeLabel: Triple<String, String, Color>? = when {
                uiState.isPyraminx -> activePyraminxMove?.let { m ->
                    Triple(
                        m.notation,
                        strings.pyraminxMoveInstruction(m),
                        if (m.tipOnly) CubeColors.AccentAmber else CubeColors.AccentCyan
                    )
                }
                uiState.isSkewb -> activeSkewbMove?.let { m ->
                    Triple(m.notation, strings.skewbMoveInstruction(m), CubeColors.AccentCyan)
                }
                uiState.isMegaminx -> activeMegaminxMove?.let { m ->
                    Triple(m.notation, strings.megaminxMoveInstruction(m), m.face.defaultColor.composeColor)
                }
                uiState.isSquare1 -> activeSquare1Move?.let { m ->
                    Triple(
                        m.notation,
                        strings.square1MoveInstruction(m),
                        if (m === com.kubodrift.app.square1.Square1Move.Slice) CubeColors.AccentAmber else CubeColors.AccentCyan
                    )
                }
                else -> activeCubeMove?.let { m ->
                    Triple(m.notation, strings.moveInstruction(m), m.face.defaultCenter.composeColor)
                }
            }
            AnimatedContent(
                targetState = activeLabel,
                transitionSpec = {
                    ((fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 }) togetherWith
                        (fadeOut(tween(140)) + slideOutVertically(tween(140)) { -it / 4 }))
                        .using(SizeTransform(clip = false))
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 16.dp,
                        end = 16.dp,
                        bottom = if (isTabletLandscape) 24.dp else 18.dp
                    ),
                label = "ActiveMovePill"
            ) { info ->
                if (info != null) {
                    val (notation, instruction, badgeColor) = info
                    val darkText = when {
                        uiState.isPyraminx -> badgeColor == CubeColors.AccentAmber
                        uiState.isSkewb -> false
                        uiState.isSquare1 -> badgeColor == CubeColors.AccentAmber
                        uiState.isMegaminx -> activeMegaminxMove?.face?.defaultColor in setOf(
                            MegaminxColor.WHITE, MegaminxColor.YELLOW, MegaminxColor.BEIGE, MegaminxColor.LIGHT_GREEN
                        )
                        else -> activeCubeMove?.face?.defaultCenter?.useDarkContent == true
                    }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(CubeColors.SurfaceGlass)
                            .border(1.dp, CubeColors.BorderBright, RoundedCornerShape(25.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .widthIn(min = 34.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                                .padding(
                                    horizontal = if (notation.length >= 3) 10.dp else 6.dp,
                                    vertical = 4.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = notation,
                                style = TextStyle(textDirection = TextDirection.Ltr),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = when {
                                    notation.length >= 4 -> 12.sp
                                    notation.length == 3 -> 13.sp
                                    else -> 14.sp
                                },
                                maxLines = 1,
                                softWrap = false,
                                color = if (darkText) Color(0xFF0F172A) else Color.White
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = instruction,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = CubeColors.TextPrimary
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .background(CubeColors.BannerSuccessBg)
                            .border(1.dp, CubeColors.BannerSuccessBorder, RoundedCornerShape(25.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = CubeColors.AccentEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = strings.solvedDone,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CubeColors.BannerSuccessText
                        )
                    }
                }
            }
        } else if (!isTabletLandscape) {
            Text(
                text = strings.dragHint,
                fontSize = 11.sp,
                color = CubeColors.TextMuted,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { alpha = chromeAlpha }
                    .padding(bottom = 8.dp)
            )
        }
    }

    val controlDockContent: @Composable () -> Unit = {
        if (uiState.hasSolution) {
            val notations = when {
                uiState.isPyraminx -> uiState.pyraminxSolutionMoves.map { it.notation }
                uiState.isSkewb -> uiState.skewbSolutionMoves.map { it.notation }
                uiState.isMegaminx -> uiState.megaminxSolutionMoves.map { it.notation }
                uiState.isSquare1 -> uiState.square1SolutionMoves.map { it.notation }
                else -> uiState.solutionMoves.map { it.notation }
            }
            PlaybackControlPanel(
                moveNotations = notations,
                stages = when {
                    uiState.isPyraminx || uiState.isSkewb -> emptyList()
                    uiState.isMegaminx -> uiState.megaminxSolutionStages
                    uiState.isSquare1 -> uiState.square1SolutionStages
                    else -> uiState.solutionStages
                },
                supportsCameraScan = uiState.puzzleType.supportsCameraScan,
                currentStepIndex = uiState.currentStepIndex,
                isPlaying = uiState.isPlaying,
                speed = uiState.playbackSpeed,
                speedMenuExpanded = speedMenuExpanded,
                stepPauseMs = uiState.stepPauseMs,
                pauseMenuExpanded = pauseMenuExpanded,
                hapticEnabled = uiState.uiHapticActive,
                elapsedMs = uiState.lastSolveElapsedMs,
                onPrev = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrev()
                },
                onNext = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNext()
                },
                onTogglePlay = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onTogglePlay()
                },
                onJumpToStep = onJumpToStep,
                onToggleSpeedMenu = {
                    sizeMenuExpanded = false
                    moreMenuExpanded = false
                    pauseMenuExpanded = false
                    speedMenuExpanded = !speedMenuExpanded
                },
                onSpeedButtonPositioned = { rect -> speedAnchorRect = rect },
                onTogglePauseMenu = {
                    sizeMenuExpanded = false
                    moreMenuExpanded = false
                    speedMenuExpanded = false
                    pauseMenuExpanded = !pauseMenuExpanded
                },
                onPauseButtonPositioned = { rect -> pauseAnchorRect = rect },
                onOpenScan = { triggerScanTransition() },
                onOpenEdit = onOpenEdit
            )
        } else {
            InputAndSolvePanel(
                isSolving = uiState.isSolving,
                stackedActions = isTabletLandscape,
                supportsCameraScan = uiState.puzzleType.supportsCameraScan,
                onSolve = {
                    if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSolve()
                },
                onOpenScan = { triggerScanTransition() },
                onOpenEdit = onOpenEdit
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CubeColors.Background)
            .onGloballyPositioned { coords -> rootBounds = coords.boundsInRoot() }
    ) {
        // Fullscreen 3D cube layer: OpenGL viewport NEVER resizes, framing animates linearly at 120Hz
        Cube3DView(
            state = uiState.displayCubeState,
            animationRequest = uiState.activeAnimation,
            moveQueueRequest = uiState.activeMoveQueue,
            controller = glController,
            onAnimationFinished = onAnimationFinished,
            onMoveQueueFinished = onMoveQueueFinished,
            framingScale = cubeFramingScale,
            verticalCenterFraction = cubeCenterY,
            horizontalCenterFraction = cubeCenterX,
            isLightMode = isLightMode,
            topFaceYellow = uiState.topFacePreference == TopFacePreference.YELLOW_TOP &&
                uiState.puzzleType.supportsTopFacePreference,
            isPyraminx = uiState.isPyraminx,
            pyraminxState = uiState.pyraminxDisplayState,
            pyraminxAnimationRequest = uiState.pyraminxActiveAnimation,
            pyraminxMoveQueueRequest = uiState.pyraminxActiveMoveQueue,
            isSkewb = uiState.isSkewb,
            skewbState = uiState.skewbDisplayState,
            skewbAnimationRequest = uiState.skewbActiveAnimation,
            skewbMoveQueueRequest = uiState.skewbActiveMoveQueue,
            isMegaminx = uiState.isMegaminx,
            megaminxState = uiState.megaminxDisplayState,
            megaminxAnimationRequest = uiState.megaminxActiveAnimation,
            megaminxMoveQueueRequest = uiState.megaminxActiveMoveQueue,
            isSquare1 = uiState.isSquare1,
            square1State = uiState.square1DisplayState,
            square1AnimationRequest = uiState.square1ActiveAnimation,
            square1MoveQueueRequest = uiState.square1ActiveMoveQueue,
            isMirrorCube = uiState.isMirrorCube,
            isMastermorphix = uiState.isMastermorphix,
            shapeModState = uiState.shapeModDisplayState,
            shapeModAnimationRequest = uiState.shapeModActiveAnimation,
            shapeModMoveQueueRequest = uiState.shapeModActiveMoveQueue,
            handTwistEnabled = uiState.handTwistEnabled && !uiState.hasSolution && !isDivingToScan && !uiState.isSolving,
            onHandTwistCommitted = { commit ->
                if (uiState.uiHapticActive) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onHandTwistCommitted(commit)
                glController.ackHandTwistCommit()
            },
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar: subtitle removed, title, icon puzzle selector, and right action circles optically centered
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = chromeAlpha }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "KuboDrift",
                        style = TextStyle(textDirection = TextDirection.Ltr),
                        fontSize = 24.sp,
                        lineHeight = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = CubeColors.TextPrimary,
                        letterSpacing = (-0.5).sp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    PuzzlePickerButton(
                        selectedType = uiState.puzzleType,
                        expanded = sizeMenuExpanded,
                        hapticEnabled = uiState.uiHapticActive,
                        onAnchorPositioned = { rect -> puzzleAnchorRect = rect },
                        onClick = {
                            moreMenuExpanded = false
                            speedMenuExpanded = false
                            sizeMenuExpanded = !sizeMenuExpanded
                        }
                    )
                }

                Row(
                    modifier = if (isTabletLandscape) Modifier.width(tabletActionCardWidth) else Modifier,
                    horizontalArrangement = if (isTabletLandscape) Arrangement.SpaceBetween else Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = strings.scramble,
                        clickEffect = IconClickEffect.SHAKE_WIGGLE,
                        onClick = {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onScramble()
                        }
                    )
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = strings.resetSolved,
                        clickEffect = IconClickEffect.SPIN_360,
                        onClick = {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            glController.resetCamera()
                            onReset()
                        }
                    )
                    InteractiveCircleButton(
                        icon = Icons.Rounded.Menu,
                        contentDescription = strings.menu,
                        isActive = moreMenuExpanded,
                        iconRotationDeg = if (moreMenuExpanded) 90f else 0f,
                        clickEffect = IconClickEffect.NONE,
                        onClick = {
                            if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            sizeMenuExpanded = false
                            speedMenuExpanded = false
                            pauseMenuExpanded = false
                            moreMenuExpanded = !moreMenuExpanded
                        }
                    )
                }
            }

            if (isTabletLandscape) {
                // Tablet landscape: Left 2/3 3D Cube stage, Right 1/3 frosted control dock
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .weight(2f)
                            .fillMaxHeight(),
                        content = stageOverlayContent
                    )
                    if (uiState.hasSolution) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    alpha = chromeAlpha
                                    translationX = if (isRtl) -(1f - chromeAlpha) * 28f else (1f - chromeAlpha) * 28f
                                }
                                .padding(
                                    start = 4.dp,
                                    end = 20.dp,
                                    top = 8.dp,
                                    bottom = 20.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(CubeColors.SurfaceGlass)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(28.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .animateContentSize(
                                        animationSpec = tween(durationMillis = 300, easing = LinearEasing)
                                    )
                                    .padding(18.dp)
                            ) {
                                controlDockContent()
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    alpha = chromeAlpha
                                    translationX = if (isRtl) -(1f - chromeAlpha) * 28f else (1f - chromeAlpha) * 28f
                                }
                                .padding(
                                    start = 4.dp,
                                    end = 20.dp,
                                    top = 8.dp,
                                    bottom = 10.dp
                                ),
                            horizontalAlignment = Alignment.End
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .width(tabletActionCardWidth),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.dragHint,
                                    fontSize = 11.5.sp,
                                    color = CubeColors.TextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(tabletActionCardWidth)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(CubeColors.SurfaceGlass)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(24.dp))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = {}
                                    )
                                    .verticalScroll(rememberScrollState())
                                    .animateContentSize(
                                        animationSpec = tween(durationMillis = 300, easing = LinearEasing)
                                    )
                                    .padding(12.dp)
                            ) {
                                controlDockContent()
                            }
                        }
                    }
                }
            } else {
                // Phone portrait: Center 3D stage with bottom frosted dock
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    content = stageOverlayContent
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = chromeAlpha
                            translationY = (1f - chromeAlpha) * 28f
                        }
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = if (uiState.hasSolution) 12.dp else 82.dp
                        )
                        .clip(RoundedCornerShape(28.dp))
                        .background(CubeColors.SurfaceGlass)
                        .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(28.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .animateContentSize(
                            animationSpec = tween(durationMillis = 300, easing = LinearEasing)
                        )
                        .padding(16.dp)
                ) {
                    controlDockContent()
                }
            }
        }

        // Fullscreen morphing viewfinder overlay aligned with each puzzle's scan screen
        if (morphGridAlpha > 0.01f) {
            val megaVerts = remember(targetMegaFace) { MegaminxFace.faceVertices2D(targetMegaFace) }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = morphGridAlpha
                        scaleX = morphGridScale
                        scaleY = morphGridScale
                    }
            ) {
                when {
                    uiState.isMegaminx -> {
                        val radiusFrac = 0.36f
                        val centerYFrac = 0.48f
                        val maxR = megaVerts.maxOf { (u, v) -> hypot(u, v) }.coerceAtLeast(1e-4f)
                        val pentR = minOf(size.width, size.height) * radiusFrac
                        val scale = pentR / maxR
                        val cx = size.width * 0.5f
                        val cy = size.height * centerYFrac
                        val pts = megaVerts.map { (u, v) -> Offset(cx + u * scale, cy - v * scale) }
                        fun lerp(p1: Offset, p2: Offset, t: Float) = Offset(
                            p1.x + (p2.x - p1.x) * t,
                            p1.y + (p2.y - p1.y) * t
                        )
                        val path = Path().apply {
                            moveTo(pts[0].x, pts[0].y)
                            for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                            close()
                        }
                        for (k in 0 until 5) {
                            drawLine(
                                color = accentCyan.copy(alpha = 0.67f),
                                start = lerp(pts[k], pts[(k + 4) % 5], 0.391f),
                                end = lerp(pts[(k + 1) % 5], pts[(k + 2) % 5], 0.391f),
                                strokeWidth = 1.2.dp.toPx()
                            )
                        }
                        drawPath(
                            path = path,
                            color = accentCyan,
                            style = Stroke(width = 3.2.dp.toPx(), join = StrokeJoin.Round)
                        )
                    }
                    uiState.isPyraminx -> {
                        val triFraction = if (isTabletLandscape) 0.64f else 0.72f
                        val triCenterY = if (isTabletLandscape) 0.50f else 0.48f
                        val side = minOf(size.width, size.height) * triFraction
                        val h = side * 0.8660254f
                        val cx = size.width * 0.5f
                        val topY = size.height * triCenterY - h * 0.52f
                        val a = Offset(cx, topY)
                        val b = Offset(cx - side * 0.5f, topY + h)
                        val c = Offset(cx + side * 0.5f, topY + h)
                        fun lerp(p1: Offset, p2: Offset, t: Float) = Offset(
                            p1.x + (p2.x - p1.x) * t,
                            p1.y + (p2.y - p1.y) * t
                        )
                        val triPath = Path().apply {
                            moveTo(a.x, a.y)
                            lineTo(b.x, b.y)
                            lineTo(c.x, c.y)
                            close()
                        }
                        for (t in listOf(1f / 3f, 2f / 3f)) {
                            drawLine(accentCyan.copy(alpha = 0.67f), lerp(a, b, t), lerp(a, c, t), strokeWidth = 1.2.dp.toPx())
                            drawLine(accentCyan.copy(alpha = 0.67f), lerp(a, b, t), lerp(c, b, t), strokeWidth = 1.2.dp.toPx())
                            drawLine(accentCyan.copy(alpha = 0.67f), lerp(a, c, t), lerp(b, c, t), strokeWidth = 1.2.dp.toPx())
                        }
                        drawPath(
                            path = triPath,
                            color = accentCyan,
                            style = Stroke(width = 3.dp.toPx(), join = StrokeJoin.Round)
                        )
                    }
                    uiState.isSkewb -> {
                        val boxSize = minOf(size.width, size.height) * (if (isTabletLandscape) 0.62f else 0.68f)
                        val left = (size.width - boxSize) * 0.5f
                        val top = size.height * (if (isTabletLandscape) 0.50f else 0.48f) - boxSize * 0.5f
                        val corner = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                        val midT = Offset(left + boxSize * 0.5f, top)
                        val midR = Offset(left + boxSize, top + boxSize * 0.5f)
                        val midB = Offset(left + boxSize * 0.5f, top + boxSize)
                        val midL = Offset(left, top + boxSize * 0.5f)
                        val diamond = Path().apply {
                            moveTo(midT.x, midT.y)
                            lineTo(midR.x, midR.y)
                            lineTo(midB.x, midB.y)
                            lineTo(midL.x, midL.y)
                            close()
                        }
                        drawPath(
                            path = diamond,
                            color = accentCyan.copy(alpha = 0.67f),
                            style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
                        )
                        drawRoundRect(
                            color = accentCyan,
                            topLeft = Offset(left, top),
                            size = Size(boxSize, boxSize),
                            cornerRadius = corner,
                            style = Stroke(width = 3.dp.toPx())
                        )
                    }
                    else -> {
                        val boxSize = minOf(size.width, size.height) * (if (isTabletLandscape) 0.62f else 0.68f)
                        val left = (size.width - boxSize) * 0.5f
                        val top = size.height * (if (isTabletLandscape) 0.50f else 0.48f) - boxSize * 0.5f
                        val corner = CornerRadius(24.dp.toPx(), 24.dp.toPx())

                        drawRoundRect(
                            color = accentCyan,
                            topLeft = Offset(left, top),
                            size = Size(boxSize, boxSize),
                            cornerRadius = corner,
                            style = Stroke(width = 3.dp.toPx())
                        )
                        val n = uiState.cubeSize
                        val cell = boxSize / n.toFloat()
                        for (i in 1 until n) {
                            drawLine(
                                color = accentCyan.copy(alpha = 0.67f),
                                start = Offset(left + cell * i, top + 8.dp.toPx()),
                                end = Offset(left + cell * i, top + boxSize - 8.dp.toPx()),
                                strokeWidth = 1.2.dp.toPx()
                            )
                            drawLine(
                                color = accentCyan.copy(alpha = 0.67f),
                                start = Offset(left + 8.dp.toPx(), top + cell * i),
                                end = Offset(left + boxSize - 8.dp.toPx(), top + cell * i),
                                strokeWidth = 1.2.dp.toPx()
                            )
                        }
                    }
                }
            }
        }

        // Dismiss scrim when any anchored popover menu is expanded
        if (sizeMenuExpanded || moreMenuExpanded || speedMenuExpanded || pauseMenuExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            sizeMenuExpanded = false
                            moreMenuExpanded = false
                            speedMenuExpanded = false
                            pauseMenuExpanded = false
                        }
                    )
            )
        }

        // Solved-icon 3-column Puzzle Picker popover with elastic spring bloom from the puzzle button
        PuzzlePickerPopoverOverlay(
            expanded = sizeMenuExpanded,
            selectedType = uiState.puzzleType,
            anchorRect = puzzleAnchorRect,
            rootBounds = rootBounds,
            hapticEnabled = uiState.uiHapticActive,
            onSelect = onSelectPuzzleType,
            onDismiss = { sizeMenuExpanded = false },
            includeScrim = false
        )

        // Hamburger menu with iOS-style elastic spring bloom from top-end menu icon
        val moreOrigin = TransformOrigin(if (isRtl) 0.14f else 0.86f, 0f)
        AnimatedVisibility(
            visible = moreMenuExpanded,
            enter = SpringPopupSpecs.enterTransition(moreOrigin),
            exit = SpringPopupSpecs.exitTransition(moreOrigin),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 64.dp, end = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(IntrinsicSize.Max)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(CubeColors.SurfaceElevated)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MoreMenuRow(
                    icon = Icons.Rounded.Settings,
                    label = strings.settings,
                    onClick = {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        moreMenuExpanded = false
                        showSettingsDialog = true
                    }
                )
                MoreMenuRow(
                    icon = Icons.Rounded.Info,
                    label = strings.about,
                    onClick = {
                        if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        moreMenuExpanded = false
                        showAboutDialog = true
                    }
                )
            }
        }

        // Playback speed selector popover springing upward from the speed button
        val speedMenuWidthPx = with(density) { 104.dp.roundToPx() }
        val speedMenuHeightEstPx = with(density) { 210.dp.roundToPx() }
        val speedGapPx = with(density) { 8.dp.roundToPx() }
        val speedOffset = if (speedAnchorRect != Rect.Zero) {
            val anchorX = (speedAnchorRect.center.x - rootBounds.left).roundToInt()
            val anchorTop = (speedAnchorRect.top - rootBounds.top).roundToInt()
            val maxW = rootBounds.width.roundToInt().coerceAtLeast(speedMenuWidthPx)
            val x = (anchorX - speedMenuWidthPx / 2).coerceIn(16, (maxW - speedMenuWidthPx - 16).coerceAtLeast(16))
            val y = (anchorTop - speedMenuHeightEstPx - speedGapPx).coerceAtLeast(24)
            IntOffset(x, y)
        } else {
            IntOffset(24, 300)
        }
        val speedOrigin = TransformOrigin(if (isRtl) 0.72f else 0.28f, 1f)
        AnimatedVisibility(
            visible = speedMenuExpanded && uiState.hasSolution,
            enter = SpringPopupSpecs.enterTransition(speedOrigin),
            exit = SpringPopupSpecs.exitTransition(speedOrigin),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { speedOffset }
        ) {
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(CubeColors.SurfaceElevated)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (option in MainViewModel.PLAYBACK_SPEEDS) {
                    val isSelected = option == uiState.playbackSpeed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSelected) CubeColors.PillSelectedBg else Color.Transparent)
                            .clickable {
                                if (uiState.uiHapticActive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectSpeed(option)
                                speedMenuExpanded = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatSpeed(option),
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) CubeColors.AccentCyan else CubeColors.TextPrimary
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = CubeColors.AccentCyan,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // Step interval (pause) selector popover springing upward from the pause button
        val pauseMenuWidthPx = with(density) { 104.dp.roundToPx() }
        val pauseMenuHeightEstPx = with(density) { 246.dp.roundToPx() }
        val pauseOffset = if (pauseAnchorRect != Rect.Zero) {
            val anchorX = (pauseAnchorRect.center.x - rootBounds.left).roundToInt()
            val anchorTop = (pauseAnchorRect.top - rootBounds.top).roundToInt()
            val maxW = rootBounds.width.roundToInt().coerceAtLeast(pauseMenuWidthPx)
            val x = (anchorX - pauseMenuWidthPx / 2).coerceIn(16, (maxW - pauseMenuWidthPx - 16).coerceAtLeast(16))
            val y = (anchorTop - pauseMenuHeightEstPx - speedGapPx).coerceAtLeast(24)
            IntOffset(x, y)
        } else {
            IntOffset(24, 300)
        }
        val pauseOrigin = TransformOrigin(if (isRtl) 0.28f else 0.72f, 1f)
        AnimatedVisibility(
            visible = pauseMenuExpanded && uiState.hasSolution,
            enter = SpringPopupSpecs.enterTransition(pauseOrigin),
            exit = SpringPopupSpecs.exitTransition(pauseOrigin),
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { pauseOffset }
        ) {
            Column(
                modifier = Modifier
                    .width(104.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = Color.Black.copy(alpha = 0.30f),
                        spotColor = Color.Black.copy(alpha = 0.30f)
                    )
                    .clip(RoundedCornerShape(18.dp))
                    .background(CubeColors.SurfaceElevated)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(18.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (option in MainViewModel.STEP_PAUSE_OPTIONS) {
                    val isSelected = option == uiState.stepPauseMs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (isSelected) CubeColors.PillSelectedBg else Color.Transparent)
                            .clickable {
                                if (uiState.uiHapticActive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                onSelectStepPauseMs(option)
                                pauseMenuExpanded = false
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatPauseMs(option),
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) CubeColors.AccentCyan else CubeColors.TextPrimary
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = CubeColors.AccentCyan,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        val modalOrigin = TransformOrigin(if (isRtl) 0.18f else 0.82f, 0.08f)
        SettingsDialog(
            visible = showSettingsDialog,
            transformOrigin = modalOrigin,
            themeMode = uiState.themeMode,
            language = uiState.language,
            moveMetric = uiState.moveMetric,
            soundEnabled = uiState.soundEnabled,
            turnSoundEnabled = uiState.turnSoundEnabled,
            manualCaptureSoundEnabled = uiState.manualCaptureSoundEnabled,
            autoCaptureSoundEnabled = uiState.autoCaptureSoundEnabled,
            hapticEnabled = uiState.hapticEnabled,
            uiHapticEnabled = uiState.uiHapticEnabled,
            manualCaptureHapticEnabled = uiState.manualCaptureHapticEnabled,
            autoCaptureHapticEnabled = uiState.autoCaptureHapticEnabled,
            onSelectThemeMode = { mode ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetThemeMode(mode)
            },
            onSelectLanguage = { lang ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetLanguage(lang)
            },
            onSelectMoveMetric = { metric ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetMoveMetric(metric)
            },
            onToggleSound = onSetSoundEnabled,
            onToggleTurnSound = onSetTurnSoundEnabled,
            onToggleManualCaptureSound = onSetManualCaptureSoundEnabled,
            onToggleAutoCaptureSound = onSetAutoCaptureSoundEnabled,
            onToggleHaptic = onSetHapticEnabled,
            onToggleUiHaptic = onSetUiHapticEnabled,
            onToggleManualCaptureHaptic = onSetManualCaptureHapticEnabled,
            onToggleAutoCaptureHaptic = onSetAutoCaptureHapticEnabled,
            scanColorProfile = uiState.scanColorProfile,
            scanTolerance = uiState.scanTolerance,
            topFacePreference = uiState.topFacePreference,
            onSelectScanColorProfile = { profile ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetScanColorProfile(profile)
            },
            onSelectScanTolerance = { tol ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetScanTolerance(tol)
            },
            onSelectTopFacePreference = { pref ->
                if (uiState.uiHapticActive) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSetTopFacePreference(pref)
            },
            onDismiss = { showSettingsDialog = false }
        )

        AboutDialog(
            visible = showAboutDialog,
            transformOrigin = modalOrigin,
            onDismiss = { showAboutDialog = false }
        )
    }
}

@Composable
private fun InputAndSolvePanel(
    isSolving: Boolean,
    stackedActions: Boolean = false,
    supportsCameraScan: Boolean = true,
    onSolve: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenEdit: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(if (stackedActions) 10.dp else 12.dp)) {
        // Primary glowing Solve button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (stackedActions) 48.dp else 54.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                    )
                )
                .clickable(enabled = !isSolving, onClick = onSolve),
            contentAlignment = Alignment.Center
        ) {
            if (isSolving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = Color.White,
                    strokeWidth = 2.5.dp
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(if (stackedActions) 18.dp else 20.dp)
                    )
                    Spacer(modifier = Modifier.width(if (stackedActions) 6.dp else 8.dp))
                    Text(
                        text = strings.solveNow,
                        fontSize = if (stackedActions) 14.5.sp else 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Dual input actions: hide camera scan for puzzles that only support custom manual input
        if (!supportsCameraScan) {
            SecondaryActionCard(
                icon = Icons.Rounded.Edit,
                title = strings.manualInput,
                accent = CubeColors.AccentIndigo,
                onClick = onOpenEdit,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (stackedActions) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryActionCard(
                    icon = Icons.Rounded.CameraAlt,
                    title = strings.cameraScan,
                    accent = CubeColors.AccentCyan,
                    onClick = onOpenScan,
                    modifier = Modifier.fillMaxWidth()
                )
                SecondaryActionCard(
                    icon = Icons.Rounded.Edit,
                    title = strings.manualInput,
                    accent = CubeColors.AccentIndigo,
                    onClick = onOpenEdit,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SecondaryActionCard(
                    icon = Icons.Rounded.CameraAlt,
                    title = strings.cameraScan,
                    accent = CubeColors.AccentCyan,
                    onClick = onOpenScan,
                    modifier = Modifier.weight(1f)
                )
                SecondaryActionCard(
                    icon = Icons.Rounded.Edit,
                    title = strings.manualInput,
                    accent = CubeColors.AccentIndigo,
                    onClick = onOpenEdit,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlaybackControlPanel(
    moveNotations: List<String>,
    stages: List<SolutionStage>,
    currentStepIndex: Int,
    isPlaying: Boolean,
    speed: Float,
    speedMenuExpanded: Boolean,
    stepPauseMs: Long,
    pauseMenuExpanded: Boolean,
    hapticEnabled: Boolean,
    elapsedMs: Long?,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onJumpToStep: (Int) -> Unit,
    onToggleSpeedMenu: () -> Unit,
    onSpeedButtonPositioned: (Rect) -> Unit,
    onTogglePauseMenu: () -> Unit,
    onPauseButtonPositioned: (Rect) -> Unit,
    onOpenScan: () -> Unit,
    onOpenEdit: () -> Unit,
    supportsCameraScan: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val featureStrings = remember(strings.language) { featureStringsFor(strings.language) }
    val listState = rememberLazyListState()
    LaunchedEffect(currentStepIndex) {
        val target = currentStepIndex.coerceIn(0, (moveNotations.size - 1).coerceAtLeast(0))
        listState.animateScrollToItem((target - 2).coerceAtLeast(0))
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Header row: progress + timing
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = strings.stepProgress(currentStepIndex, moveNotations.size),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = CubeColors.TextPrimary
            )
            if (elapsedMs != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "· ${elapsedMs}ms",
                    fontSize = 12.sp,
                    color = CubeColors.TextMuted
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = strings.replay,
                fontSize = 12.sp,
                color = CubeColors.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onJumpToStep(0)
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            if (supportsCameraScan) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.rescan,
                    fontSize = 12.sp,
                    color = CubeColors.AccentCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenScan)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = strings.editColors,
                fontSize = 12.sp,
                color = CubeColors.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenEdit)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        if (stages.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (stage in stages) {
                    val isDone = currentStepIndex >= stage.endStepIndexExclusive
                    val isActive = currentStepIndex in stage.startStepIndex until stage.endStepIndexExclusive
                    val count = stage.endStepIndexExclusive - stage.startStepIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    isActive -> CubeColors.PillSelectedBg
                                    isDone -> CubeColors.BannerSuccessBg
                                    else -> CubeColors.SurfaceElevated
                                }
                            )
                            .border(
                                width = 1.dp,
                                color = when {
                                    isActive -> CubeColors.AccentCyan
                                    isDone -> CubeColors.BannerSuccessBorder
                                    else -> CubeColors.BorderHairline
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onJumpToStep(stage.startStepIndex)
                            }
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${strings.stageTitle(stage.kind)} · $count",
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isActive -> CubeColors.PillSelectedText
                                isDone -> CubeColors.BannerSuccessText
                                else -> CubeColors.TextSecondary
                            }
                        )
                    }
                }
            }
        }

        LinearProgressIndicator(
            progress = {
                if (moveNotations.isEmpty()) 0f else currentStepIndex.toFloat() / moveNotations.size.toFloat()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = CubeColors.AccentCyan,
            trackColor = CubeColors.ProgressTrack,
            strokeCap = StrokeCap.Round
        )

        // Scrollable move chip strip
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            itemsIndexed(moveNotations) { index, notation ->
                val isCurrent = index == currentStepIndex
                val isDone = index < currentStepIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            when {
                                isCurrent -> Brush.horizontalGradient(
                                    listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                                )
                                isDone -> Brush.horizontalGradient(
                                    listOf(CubeColors.BannerSuccessBg, CubeColors.BannerSuccessBg)
                                )
                                else -> Brush.horizontalGradient(
                                    listOf(CubeColors.SurfaceElevated, CubeColors.SurfaceElevated)
                                )
                            }
                        )
                        .border(
                            width = if (isCurrent) 1.dp else 0.5.dp,
                            color = when {
                                isCurrent -> Color.White.copy(alpha = 0.5f)
                                isDone -> CubeColors.BannerSuccessBorder
                                else -> CubeColors.BorderHairline
                            },
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onJumpToStep(index + 1) }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = notation,
                        style = TextStyle(textDirection = TextDirection.Ltr),
                        fontSize = 13.sp,
                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = when {
                            isCurrent -> Color.White
                            isDone -> CubeColors.BannerSuccessText
                            else -> CubeColors.TextPrimary
                        }
                    )
                }
            }
        }

        // Playback transport row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Speed selector trigger (popover renders in root Box for crisp unclipped Q弹 bloom)
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .height(44.dp)
                    .onGloballyPositioned { coords -> onSpeedButtonPositioned(coords.boundsInRoot()) }
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (speedMenuExpanded) CubeColors.PillSelectedBg else CubeColors.SurfaceElevated)
                    .border(
                        1.dp,
                        if (speedMenuExpanded) CubeColors.AccentCyan else CubeColors.BorderHairline,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSpeedMenu()
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = featureStrings.playbackSpeedLabel,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = CubeColors.TextMuted
                    )
                    Text(
                        text = formatSpeed(speed),
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CubeColors.AccentCyan
                    )
                }
            }

            // Prev
            InteractiveCircleButton(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = strings.prevStep,
                size = 46.dp,
                iconSize = 25.dp,
                enabled = currentStepIndex > 0,
                tint = if (currentStepIndex > 0) CubeColors.TextPrimary else CubeColors.TextMuted,
                containerBrush = SolidColor(CubeColors.SurfaceElevated),
                clickEffect = IconClickEffect.NUDGE_LEFT,
                onClick = onPrev
            )

            // Play / Pause
            InteractiveCircleButton(
                icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) strings.pause else strings.play,
                size = 56.dp,
                iconSize = 29.dp,
                containerBrush = Brush.linearGradient(
                    listOf(CubeColors.AccentCyan, CubeColors.AccentIndigo)
                ),
                activeAccentColor = Color.White,
                showBorder = false,
                clickEffect = IconClickEffect.POP_BOUNCE,
                onClick = onTogglePlay,
                iconContent = { mod ->
                    AnimatedContent(
                        targetState = isPlaying,
                        transitionSpec = {
                            fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                        },
                        label = "PlayPauseIcon"
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) strings.pause else strings.play,
                            tint = Color.White,
                            modifier = mod.size(29.dp)
                        )
                    }
                }
            )

            // Next
            InteractiveCircleButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = strings.nextStep,
                size = 46.dp,
                iconSize = 25.dp,
                enabled = currentStepIndex < moveNotations.size,
                tint = if (currentStepIndex < moveNotations.size) CubeColors.TextPrimary else CubeColors.TextMuted,
                containerBrush = SolidColor(CubeColors.SurfaceElevated),
                clickEffect = IconClickEffect.NUDGE_RIGHT,
                onClick = onNext
            )

            // Step interval (pause) selector trigger
            Box(
                modifier = Modifier
                    .width(60.dp)
                    .height(44.dp)
                    .onGloballyPositioned { coords -> onPauseButtonPositioned(coords.boundsInRoot()) }
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (pauseMenuExpanded) CubeColors.PillSelectedBg else CubeColors.SurfaceElevated)
                    .border(
                        1.dp,
                        if (pauseMenuExpanded) CubeColors.AccentCyan else CubeColors.BorderHairline,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable {
                        if (hapticEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePauseMenu()
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = featureStrings.playbackPauseLabel,
                        fontSize = 9.sp,
                        lineHeight = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = CubeColors.TextMuted
                    )
                    Text(
                        text = formatPauseMs(stepPauseMs),
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CubeColors.AccentCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun SecondaryActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(CubeColors.SurfaceElevated)
            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
            color = CubeColors.TextPrimary
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "${speed}×"

private fun formatPauseMs(ms: Long): String = when {
    ms <= 0L -> "0s"
    ms % 1000L == 0L -> "${ms / 1000L}s"
    else -> "${ms / 1000f}s"
}

@Composable
private fun MoreMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = CubeColors.TextPrimary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = CubeColors.TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsDialog(
    visible: Boolean,
    transformOrigin: TransformOrigin,
    themeMode: ThemeMode,
    language: AppLanguage,
    moveMetric: MoveMetric = MoveMetric.HTM,
    soundEnabled: Boolean,
    turnSoundEnabled: Boolean,
    manualCaptureSoundEnabled: Boolean,
    autoCaptureSoundEnabled: Boolean,
    hapticEnabled: Boolean,
    uiHapticEnabled: Boolean,
    manualCaptureHapticEnabled: Boolean,
    autoCaptureHapticEnabled: Boolean,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectMoveMetric: (MoveMetric) -> Unit = {},
    onToggleSound: (Boolean) -> Unit,
    onToggleTurnSound: (Boolean) -> Unit,
    onToggleManualCaptureSound: (Boolean) -> Unit,
    onToggleAutoCaptureSound: (Boolean) -> Unit,
    onToggleHaptic: (Boolean) -> Unit,
    onToggleUiHaptic: (Boolean) -> Unit,
    onToggleManualCaptureHaptic: (Boolean) -> Unit,
    onToggleAutoCaptureHaptic: (Boolean) -> Unit,
    scanColorProfile: ScanColorProfile = ScanColorProfile.STANDARD,
    scanTolerance: ScanTolerance = ScanTolerance.BALANCED,
    topFacePreference: TopFacePreference = TopFacePreference.WHITE_TOP,
    onSelectScanColorProfile: (ScanColorProfile) -> Unit = {},
    onSelectScanTolerance: (ScanTolerance) -> Unit = {},
    onSelectTopFacePreference: (TopFacePreference) -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val fs = remember(strings.language) { featureStringsFor(strings.language) }
    val themeOptions = listOf(
        ThemeMode.SYSTEM to strings.followSystem,
        ThemeMode.LIGHT to strings.themeLight,
        ThemeMode.DARK to strings.themeDark
    )
    val currentThemeLabel = themeOptions.firstOrNull { it.first == themeMode }?.second ?: strings.followSystem
    val currentLangLabel = if (language == AppLanguage.SYSTEM) strings.followSystem else language.nativeName
    val currentMoveMetricLabel = if (moveMetric == MoveMetric.HTM) fs.moveMetricHtm else fs.moveMetricQtm

    var themeExpanded by remember { mutableStateOf(false) }
    var langExpanded by remember { mutableStateOf(false) }
    var moveMetricExpanded by remember { mutableStateOf(false) }
    var soundExpanded by remember { mutableStateOf(false) }
    var hapticExpanded by remember { mutableStateOf(false) }
    var scanExpanded by remember { mutableStateOf(false) }
    var topFaceExpanded by remember { mutableStateOf(false) }
    val profileOptions = listOf(
        ScanColorProfile.STANDARD to fs.scanProfileStandard,
        ScanColorProfile.VIVID to fs.scanProfileVivid,
        ScanColorProfile.PASTEL to fs.scanProfilePastel
    )
    val toleranceOptions = listOf(
        ScanTolerance.STRICT to fs.scanTolStrict,
        ScanTolerance.BALANCED to fs.scanTolBalanced,
        ScanTolerance.RELAXED to fs.scanTolRelaxed
    )
    val topFaceOptions = listOf(
        TopFacePreference.WHITE_TOP to fs.topFaceWhite,
        TopFacePreference.YELLOW_TOP to fs.topFaceYellow
    )
    val currentProfileLabel = profileOptions.firstOrNull { it.first == scanColorProfile }?.second ?: fs.scanProfileStandard
    val currentTolLabel = toleranceOptions.firstOrNull { it.first == scanTolerance }?.second ?: fs.scanTolBalanced
    val currentTopFaceLabel = topFaceOptions.firstOrNull { it.first == topFacePreference }?.second ?: fs.topFaceWhite

    val maxDialogHeight = LocalConfiguration.current.screenHeightDp.dp * 0.80f

    SpringModalOverlay(
        visible = visible,
        transformOrigin = transformOrigin,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxDialogHeight)
                .padding(horizontal = 22.dp, vertical = 20.dp)
        ) {
            Text(
                text = strings.settings,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = CubeColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(14.dp))
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsExpandableSection(
                    title = strings.settingTheme,
                    subtitle = currentThemeLabel,
                    expanded = themeExpanded,
                    onToggleExpand = { themeExpanded = !themeExpanded }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((mode, label) in themeOptions) {
                            SettingsOptionPill(
                                label = label,
                                selected = themeMode == mode,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectThemeMode(mode) }
                            )
                        }
                    }
                }

                SettingsExpandableSection(
                    title = strings.settingLanguage,
                    subtitle = currentLangLabel,
                    expanded = langExpanded,
                    onToggleExpand = { langExpanded = !langExpanded }
                ) {
                    val allLangs = listOf(AppLanguage.SYSTEM) + AppLanguage.CONCRETE_LANGUAGES
                    SettingsOptionPill(
                        label = strings.followSystem,
                        selected = language == AppLanguage.SYSTEM,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectLanguage(AppLanguage.SYSTEM) }
                    )
                    val concreteRows = allLangs.drop(1).chunked(2)
                    for (pair in concreteRows) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (lang in pair) {
                                SettingsOptionPill(
                                    label = lang.nativeName,
                                    selected = language == lang,
                                    modifier = Modifier.weight(1f),
                                    onClick = { onSelectLanguage(lang) }
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                SettingsExpandableSection(
                    title = fs.settingMoveMetric,
                    subtitle = currentMoveMetricLabel,
                    expanded = moveMetricExpanded,
                    onToggleExpand = { moveMetricExpanded = !moveMetricExpanded }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SettingsOptionPill(
                            label = fs.moveMetricHtm,
                            selected = moveMetric == MoveMetric.HTM,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectMoveMetric(MoveMetric.HTM) }
                        )
                        SettingsOptionPill(
                            label = fs.moveMetricQtm,
                            selected = moveMetric == MoveMetric.QTM,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectMoveMetric(MoveMetric.QTM) }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = if (moveMetric == MoveMetric.HTM) fs.moveMetricHtmDesc else fs.moveMetricQtmDesc,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = CubeColors.TextSecondary
                        )
                    }
                }

                SettingsExpandableSection(
                    title = strings.settingSound,
                    subtitle = if (soundEnabled) strings.settingSoundSubOn else strings.settingSoundSubOff,
                    masterChecked = soundEnabled,
                    expanded = soundExpanded,
                    onToggleExpand = { soundExpanded = !soundExpanded },
                    onToggleMaster = onToggleSound
                ) {
                    SettingsSubToggleRow(
                        title = strings.subTurnSound,
                        checked = turnSoundEnabled,
                        enabled = soundEnabled,
                        onCheckedChange = onToggleTurnSound
                    )
                    SettingsSubToggleRow(
                        title = strings.subManualCapSound,
                        checked = manualCaptureSoundEnabled,
                        enabled = soundEnabled,
                        onCheckedChange = onToggleManualCaptureSound
                    )
                    SettingsSubToggleRow(
                        title = strings.subAutoCapSound,
                        checked = autoCaptureSoundEnabled,
                        enabled = soundEnabled,
                        onCheckedChange = onToggleAutoCaptureSound
                    )
                }

                SettingsExpandableSection(
                    title = strings.settingHaptic,
                    subtitle = if (hapticEnabled) strings.settingHapticSubOn else strings.settingHapticSubOff,
                    masterChecked = hapticEnabled,
                    expanded = hapticExpanded,
                    onToggleExpand = { hapticExpanded = !hapticExpanded },
                    onToggleMaster = onToggleHaptic
                ) {
                    SettingsSubToggleRow(
                        title = strings.subUiHaptic,
                        checked = uiHapticEnabled,
                        enabled = hapticEnabled,
                        onCheckedChange = onToggleUiHaptic
                    )
                    SettingsSubToggleRow(
                        title = strings.subManualCapHaptic,
                        checked = manualCaptureHapticEnabled,
                        enabled = hapticEnabled,
                        onCheckedChange = onToggleManualCaptureHaptic
                    )
                    SettingsSubToggleRow(
                        title = strings.subAutoCapHaptic,
                        checked = autoCaptureHapticEnabled,
                        enabled = hapticEnabled,
                        onCheckedChange = onToggleAutoCaptureHaptic
                    )
                }

                SettingsExpandableSection(
                    title = fs.settingScanProfile,
                    subtitle = "$currentProfileLabel · $currentTolLabel",
                    expanded = scanExpanded,
                    onToggleExpand = { scanExpanded = !scanExpanded }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((profile, label) in profileOptions) {
                            SettingsOptionPill(
                                label = label,
                                selected = scanColorProfile == profile,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectScanColorProfile(profile) }
                            )
                        }
                    }
                    Text(
                        text = fs.settingScanTolerance,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = CubeColors.TextMuted
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((tol, label) in toleranceOptions) {
                            SettingsOptionPill(
                                label = label,
                                selected = scanTolerance == tol,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectScanTolerance(tol) }
                            )
                        }
                    }
                }

                SettingsExpandableSection(
                    title = fs.settingTopFace,
                    subtitle = currentTopFaceLabel,
                    expanded = topFaceExpanded,
                    onToggleExpand = { topFaceExpanded = !topFaceExpanded }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for ((pref, label) in topFaceOptions) {
                            SettingsOptionPill(
                                label = label,
                                selected = topFacePreference == pref,
                                modifier = Modifier.weight(1f),
                                onClick = { onSelectTopFacePreference(pref) }
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CubeColors.SurfaceCard)
                            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = fs.topFaceSupportedDesc,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = CubeColors.TextSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = strings.done,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.AccentCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsOptionPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) CubeColors.PillSelectedBg else CubeColors.SurfaceCard)
            .border(
                width = 1.dp,
                color = if (selected) CubeColors.AccentCyan else CubeColors.BorderHairline,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) CubeColors.PillSelectedText else CubeColors.TextSecondary
        )
    }
}

@Composable
private fun SettingsExpandableSection(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    masterChecked: Boolean? = null,
    onToggleMaster: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val chevronRot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180, easing = LinearEasing),
        label = "ChevronRot"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CubeColors.SurfaceElevated)
            .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleExpand)
                .padding(horizontal = 12.dp, vertical = if (masterChecked != null) 8.dp else 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = CubeColors.TextSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer { rotationZ = chevronRot }
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CubeColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = CubeColors.TextMuted
                )
            }
            if (masterChecked != null && onToggleMaster != null) {
                Spacer(modifier = Modifier.width(8.dp))
                SmoothCapsuleSwitch(
                    checked = masterChecked,
                    onCheckedChange = onToggleMaster
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(150, easing = LinearEasing)) + expandVertically(tween(160, easing = LinearEasing)),
            exit = fadeOut(tween(120, easing = LinearEasing)) + shrinkVertically(tween(140, easing = LinearEasing))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CubeColors.SubMenuBg)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSubToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            color = CubeColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
        SmoothCapsuleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled
        )
    }
}

/**
 * Single-driver synchronized capsule switch: track fill, border, thumb position,
 * subtle press stretch, and soft radial thumb shadow all animate in lockstep at 120Hz
 * with zero Material ripple lag.
 */
@Composable
private fun SmoothCapsuleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "CapsuleSwitchProgress"
    )
    val pressStretch by animateFloatAsState(
        targetValue = if (pressed && enabled) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 680f),
        label = "CapsuleSwitchStretch"
    )

    val uncheckedTrack = CubeColors.SurfaceCard
    val checkedTrack = CubeColors.AccentCyan
    val uncheckedBorder = CubeColors.BorderHairline
    val uncheckedThumb = CubeColors.TextSecondary
    val disabledTrack = CubeColors.SurfaceCard
    val disabledThumb = CubeColors.TextMuted

    Canvas(
        modifier = modifier
            .size(width = 48.dp, height = 28.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) { onCheckedChange(!checked) }
    ) {
        val w = size.width
        val h = size.height
        val r = h * 0.5f
        val p = progress.coerceIn(0f, 1f)
        val strokeW = 1.dp.toPx()

        val trackColor = if (enabled) lerp(uncheckedTrack, checkedTrack, p) else disabledTrack
        val borderColor = if (enabled) lerp(uncheckedBorder, checkedTrack, p) else uncheckedBorder

        // Track fill & hairline border
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(r, r)
        )
        drawRoundRect(
            color = borderColor,
            topLeft = Offset(strokeW * 0.5f, strokeW * 0.5f),
            size = Size(w - strokeW, h - strokeW),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(width = strokeW)
        )

        val inset = 3.dp.toPx()
        val thumbD = 22.dp.toPx()
        val thumbR = thumbD * 0.5f
        val extraW = 2.dp.toPx() * pressStretch
        val thumbW = thumbD + extraW
        val minCenterX = inset + thumbR
        val maxCenterX = w - inset - thumbR
        val thumbCenterX = minCenterX + (maxCenterX - minCenterX) * p
        val thumbCenterY = h * 0.5f

        // Shift stretched thumb gently inward from the outer edge it sits against
        val stretchedLeft = (thumbCenterX - thumbR) - extraW * p
        val drawnCenterX = stretchedLeft + thumbW * 0.5f

        // Soft radial drop shadow locked pixel-for-pixel to the thumb's live center
        val shadowRadius = thumbR + 4.dp.toPx()
        val shadowCenter = Offset(drawnCenterX, thumbCenterY + 1.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent),
                center = shadowCenter,
                radius = shadowRadius
            ),
            radius = shadowRadius,
            center = shadowCenter
        )

        val thumbColor = if (enabled) lerp(uncheckedThumb, Color.White, p) else disabledThumb
        drawRoundRect(
            color = thumbColor,
            topLeft = Offset(stretchedLeft, thumbCenterY - thumbR),
            size = Size(thumbW, thumbD),
            cornerRadius = CornerRadius(thumbR, thumbR)
        )
    }
}

@Composable
internal fun SpringModalOverlay(
    visible: Boolean,
    transformOrigin: TransformOrigin,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = SpringPopupSpecs.scrimEnter,
            exit = SpringPopupSpecs.scrimExit
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = SpringPopupSpecs.enterTransition(transformOrigin),
            exit = SpringPopupSpecs.exitTransition(transformOrigin),
            modifier = Modifier
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(26.dp),
                        ambientColor = Color.Black.copy(alpha = 0.42f),
                        spotColor = Color.Black.copy(alpha = 0.42f)
                    )
                    .clip(RoundedCornerShape(26.dp))
                    .background(CubeColors.SurfaceCard)
                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(26.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            ) {
                content()
            }
        }
    }
}

@Composable
private fun AboutDialog(
    visible: Boolean,
    transformOrigin: TransformOrigin,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    SpringModalOverlay(
        visible = visible,
        transformOrigin = transformOrigin,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "KuboDrift",
                    style = TextStyle(textDirection = TextDirection.Ltr),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = CubeColors.TextPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(CubeColors.BadgeBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "v1.0.1",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.AccentCyan
                    )
                }
            }
            Text(
                text = strings.aboutTagline,
                fontSize = 13.sp,
                color = CubeColors.TextPrimary
            )
            Text(
                text = strings.aboutBullets,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = CubeColors.TextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = strings.close,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = CubeColors.AccentCyan
                    )
                }
            }
        }
    }
}
