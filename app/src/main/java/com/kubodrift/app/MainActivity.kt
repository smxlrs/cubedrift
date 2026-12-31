package com.kubodrift.app

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kubodrift.app.data.AppPreferences
import com.kubodrift.app.data.ThemeMode
import com.kubodrift.app.data.TopFacePreference
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.LocalAppStrings
import com.kubodrift.app.i18n.stringsFor
import com.kubodrift.app.ui.AppScreen
import com.kubodrift.app.ui.CameraScanScreen
import com.kubodrift.app.ui.HomeSolveScreen
import com.kubodrift.app.ui.LearnScreen
import com.kubodrift.app.ui.MainViewModel
import com.kubodrift.app.ui.ManualEditScreen
import com.kubodrift.app.ui.MastermorphixEditScreen
import com.kubodrift.app.ui.MegaminxEditScreen
import com.kubodrift.app.ui.MegaminxScanScreen
import com.kubodrift.app.ui.MirrorEditScreen
import com.kubodrift.app.ui.PatternsScreen
import com.kubodrift.app.ui.PyraminxEditScreen
import com.kubodrift.app.ui.PyraminxScanScreen
import com.kubodrift.app.ui.SkewbEditScreen
import com.kubodrift.app.ui.SkewbScanScreen
import com.kubodrift.app.ui.Square1EditScreen
import com.kubodrift.app.ui.TimerScreen
import com.kubodrift.app.ui.components.FloatingCapsuleTabBar
import com.kubodrift.app.ui.theme.CubeColors
import com.kubodrift.app.ui.theme.KuboDriftTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val isTablet = resources.configuration.smallestScreenWidthDp >= 600
        requestedOrientation = if (isTablet) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        requestMaxRefreshRate()
        val systemDarkInitial = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val initialDark = when (AppPreferences(this).loadThemeMode()) {
            ThemeMode.SYSTEM -> systemDarkInitial
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        window.setBackgroundDrawable(
            ColorDrawable(if (initialDark) 0xFF090D16.toInt() else 0xFFF1F5FA.toInt())
        )
        val initialBarStyle = if (initialDark) {
            SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        } else {
            SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle
        )
        setContent {
            val vm: MainViewModel = viewModel()
            val uiState by vm.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val appStrings = remember(uiState.language) { stringsFor(uiState.language) }

            // Camera scan always uses dark system bars over the live viewfinder
            val useDarkBars = !isDarkTheme && uiState.currentScreen != AppScreen.SCAN
            LaunchedEffect(useDarkBars) {
                val style = if (useDarkBars) {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            val layoutDirection = if (appStrings.language == AppLanguage.AR) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalLayoutDirection provides layoutDirection
            ) {
                KuboDriftTheme(darkTheme = isDarkTheme) {
                    val haptic = LocalHapticFeedback.current
                    val strings = LocalAppStrings.current

                    var lastBackPressMs by remember { mutableLongStateOf(0L) }
                    var showExitHint by remember { mutableStateOf(false) }

                    LaunchedEffect(showExitHint) {
                        if (showExitHint) {
                            delay(2000L)
                            showExitHint = false
                        }
                    }

                    BackHandler(enabled = true) {
                        if (uiState.currentScreen != AppScreen.SOLVE) {
                            vm.navigateTo(AppScreen.SOLVE)
                        } else if (uiState.returnScreenAfterSolve != null) {
                            vm.returnFromSolveToSource()
                        } else if (uiState.hasSolution) {
                            vm.exitSolutionPlayback()
                        } else {
                            val now = SystemClock.uptimeMillis()
                            if (now - lastBackPressMs <= 2000L) {
                                finish()
                            } else {
                                lastBackPressMs = now
                                showExitHint = true
                                if (uiState.uiHapticActive) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    }

                    val showTabBar = uiState.currentScreen in setOf(
                        AppScreen.SOLVE,
                        AppScreen.PATTERNS,
                        AppScreen.TIMER,
                        AppScreen.LEARN
                    ) && !uiState.hasSolution && !uiState.isTimerActive && !uiState.isDivingToScan && !uiState.isModalOverlayOpen

                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = uiState.currentScreen,
                            transitionSpec = {
                                if (initialState == AppScreen.SOLVE && targetState == AppScreen.SCAN) {
                                    fadeIn(tween(300, easing = FastOutSlowInEasing)) togetherWith
                                        fadeOut(tween(280, easing = FastOutSlowInEasing))
                                } else {
                                    fadeIn(tween(260)) togetherWith fadeOut(tween(220))
                                }
                            },
                            label = "ScreenTransition"
                        ) { screen ->
                            when (screen) {
                                AppScreen.SOLVE -> HomeSolveScreen(
                                    uiState = uiState,
                                    onSelectPuzzleType = vm::selectPuzzleType,
                                    onSolve = vm::solveCurrentCube,
                                    onScramble = vm::scrambleCube,
                                    onReset = vm::resetToSolved,
                                    onOpenScan = { vm.navigateTo(AppScreen.SCAN) },
                                    onOpenEdit = { vm.navigateTo(AppScreen.EDIT) },
                                    onPrev = vm::stepBackward,
                                    onNext = { vm.stepForward(animate = true) },
                                    onTogglePlay = vm::togglePlayback,
                                    onJumpToStep = vm::jumpToStep,
                                    onSelectSpeed = vm::setPlaybackSpeed,
                                    onSelectStepPauseMs = vm::setStepPauseMs,
                                    onSetThemeMode = vm::setThemeMode,
                                    onSetLanguage = vm::setLanguage,
                                    onSetSoundEnabled = vm::setSoundEnabled,
                                    onSetTurnSoundEnabled = vm::setTurnSoundEnabled,
                                    onSetManualCaptureSoundEnabled = vm::setManualCaptureSoundEnabled,
                                    onSetAutoCaptureSoundEnabled = vm::setAutoCaptureSoundEnabled,
                                    onSetHapticEnabled = vm::setHapticEnabled,
                                    onSetUiHapticEnabled = vm::setUiHapticEnabled,
                                    onSetManualCaptureHapticEnabled = vm::setManualCaptureHapticEnabled,
                                    onSetAutoCaptureHapticEnabled = vm::setAutoCaptureHapticEnabled,
                                    onSetMoveMetric = vm::setMoveMetric,
                                    onSetScanColorProfile = vm::setScanColorProfile,
                                    onSetScanTolerance = vm::setScanTolerance,
                                    onSetTopFacePreference = vm::setTopFacePreference,
                                    onDivingToScanChanged = vm::setDivingToScan,
                                    onModalOverlayChanged = vm::setModalOverlayOpen,
                                    onToggleHandTwist = vm::toggleHandTwist,
                                    onHandTwistCommitted = vm::onHandTwistCommitted,
                                    onAnimationFinished = vm::onAnimationFinished,
                                    onMoveQueueFinished = vm::onMoveQueueFinished
                                )
                                AppScreen.PATTERNS -> PatternsScreen(
                                    hapticEnabled = uiState.uiHapticActive,
                                    selectedPuzzle = uiState.patternsPuzzleType,
                                    topFaceYellow = uiState.topFacePreference == TopFacePreference.YELLOW_TOP &&
                                        uiState.patternsPuzzleType.supportsTopFacePreference,
                                    moveMetric = uiState.moveMetric,
                                    onSelectPuzzle = vm::selectPatternsPuzzle,
                                    highlightPatternId = uiState.highlightPatternId,
                                    highlightPatternPuzzle = uiState.highlightPatternPuzzle,
                                    highlightPatternNonce = uiState.highlightPatternNonce,
                                    onConsumeHighlight = vm::consumePatternHighlight,
                                    onBuildPattern = vm::launchPuzzlePatternBuild,
                                    onPreviewPattern = vm::launchPuzzlePatternPreview
                                )
                                AppScreen.TIMER -> TimerScreen(
                                    uiState = uiState,
                                    onSelectPuzzle = vm::selectTimerPuzzle,
                                    onRefreshScramble = vm::regenerateTimerScramble,
                                    onRecordSolve = vm::recordTimerSolve,
                                    onTogglePenalty = vm::toggleTimerRecordPenalty,
                                    onDeleteRecord = vm::deleteTimerRecord,
                                    onClearRecords = vm::clearTimerRecords,
                                    onTimerActiveChanged = vm::setTimerActive
                                )
                                AppScreen.LEARN -> LearnScreen(
                                    hapticEnabled = uiState.uiHapticActive,
                                    selectedPuzzle = uiState.learnPuzzleType,
                                    onSelectPuzzle = vm::selectLearnPuzzle,
                                    highlightAlgId = uiState.highlightAlgId,
                                    highlightAlgPuzzle = uiState.highlightAlgPuzzle,
                                    highlightAlgTab = uiState.highlightAlgTab,
                                    highlightAlgCfopFilter = uiState.highlightAlgCfopFilter,
                                    highlightAlgNonce = uiState.highlightAlgNonce,
                                    onConsumeHighlight = vm::consumeAlgorithmHighlight,
                                    onDemoAlgorithm = { entry, tab, cfop ->
                                        vm.launchPuzzleAlgorithmDemo(entry, tab, cfop)
                                    }
                                )
                                AppScreen.EDIT -> when {
                                    uiState.isPyraminx -> PyraminxEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectBrush = vm::selectPyraminxBrush,
                                        onSelectEraser = vm::selectEraser,
                                        onPaintSticker = vm::paintPyraminxSticker,
                                        onClearAll = vm::clearAllPyraminxStickers,
                                        onReset = vm::resetPyraminxEdit,
                                        onOpenScan = { vm.navigateTo(AppScreen.SCAN) },
                                        onSolve = vm::solveEditedPyraminx
                                    )
                                    uiState.isSkewb -> SkewbEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectBrush = vm::selectSkewbBrush,
                                        onSelectEraser = vm::selectEraser,
                                        onPaintSticker = vm::paintSkewbSticker,
                                        onClearAll = vm::clearAllSkewbStickers,
                                        onReset = vm::resetSkewbEdit,
                                        onOpenScan = { vm.navigateTo(AppScreen.SCAN) },
                                        onSolve = vm::solveEditedSkewb
                                    )
                                    uiState.isMegaminx -> MegaminxEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectBrush = vm::selectMegaminxBrush,
                                        onSelectEraser = vm::selectEraser,
                                        onPaintSticker = vm::paintMegaminxSticker,
                                        onClearAll = vm::clearAllMegaminxStickers,
                                        onReset = vm::resetMegaminxEdit,
                                        onOpenScan = { vm.navigateTo(AppScreen.SCAN) },
                                        onSolve = vm::solveEditedMegaminx
                                    )
                                    uiState.isSquare1 -> Square1EditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectActiveLayer = vm::setSquare1EditActiveLayer,
                                        onAppendPiece = vm::appendSquare1EditPiece,
                                        onRemovePiece = vm::removeSquare1EditPiece,
                                        onRotateLayer = vm::rotateSquare1EditLayer,
                                        onSlice = vm::sliceSquare1Edit,
                                        onUndoMove = vm::undoSquare1EditMove,
                                        onToggleEquator = vm::toggleSquare1EditEquator,
                                        onClearActiveLayer = vm::clearSquare1EditLayer,
                                        onClearAll = vm::clearSquare1Edit,
                                        onReset = vm::resetSquare1Edit,
                                        onSolve = vm::solveEditedSquare1
                                    )
                                    uiState.isMirrorCube -> MirrorEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onApplyMove = vm::applyShapeModEditMove,
                                        onUndoMove = vm::undoShapeModEditMove,
                                        onPlacePiece = vm::placeShapeModEditPiece,
                                        onCycleSlotOrientation = vm::cycleShapeModEditSlotOrientation,
                                        onPaintThicknessSticker = vm::paintMirrorEditSticker,
                                        onClearThicknessGrid = vm::clearMirrorThicknessGrid,
                                        onReset = vm::resetShapeModEdit,
                                        onSolve = vm::solveEditedShapeMod,
                                        onSolveThicknessGrid = vm::solveEditedMirrorGrid
                                    )
                                    uiState.isMastermorphix -> MastermorphixEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onApplyMove = vm::applyShapeModEditMove,
                                        onUndoMove = vm::undoShapeModEditMove,
                                        onPlacePiece = vm::placeShapeModEditPiece,
                                        onCycleSlotOrientation = vm::cycleShapeModEditSlotOrientation,
                                        onRotateCenter = vm::rotateMastermorphixEditCenter,
                                        onReset = vm::resetShapeModEdit,
                                        onSolve = vm::solveEditedShapeMod
                                    )
                                    else -> ManualEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectBrush = vm::selectBrush,
                                        onSelectEraser = vm::selectEraser,
                                        onPaintSticker = vm::paintSticker,
                                        onClearAll = vm::clearAllEditStickers,
                                        onReset = vm::resetEditCube,
                                        onOpenScan = { vm.navigateTo(AppScreen.SCAN) },
                                        onSolve = vm::solveEditedCube
                                    )
                                }
                                AppScreen.SCAN -> when {
                                    uiState.isPyraminx -> PyraminxScanScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onOpenManualEdit = { vm.navigateTo(AppScreen.EDIT) },
                                        onSelectFace = vm::selectPyraminxScanFace,
                                        onCaptureFace = vm::capturePyraminxScannedFace,
                                        onPlayCaptureSound = vm::playCaptureSound
                                    )
                                    uiState.isSkewb -> SkewbScanScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onOpenManualEdit = { vm.navigateTo(AppScreen.EDIT) },
                                        onSelectFace = vm::selectSkewbScanFace,
                                        onCaptureFace = vm::captureSkewbScannedFace,
                                        onPlayCaptureSound = vm::playCaptureSound
                                    )
                                    uiState.isSquare1 -> Square1EditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onSelectActiveLayer = vm::setSquare1EditActiveLayer,
                                        onAppendPiece = vm::appendSquare1EditPiece,
                                        onRemovePiece = vm::removeSquare1EditPiece,
                                        onRotateLayer = vm::rotateSquare1EditLayer,
                                        onSlice = vm::sliceSquare1Edit,
                                        onUndoMove = vm::undoSquare1EditMove,
                                        onToggleEquator = vm::toggleSquare1EditEquator,
                                        onClearActiveLayer = vm::clearSquare1EditLayer,
                                        onClearAll = vm::clearSquare1Edit,
                                        onReset = vm::resetSquare1Edit,
                                        onSolve = vm::solveEditedSquare1
                                    )
                                    uiState.isMirrorCube -> MirrorEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onApplyMove = vm::applyShapeModEditMove,
                                        onUndoMove = vm::undoShapeModEditMove,
                                        onPlacePiece = vm::placeShapeModEditPiece,
                                        onCycleSlotOrientation = vm::cycleShapeModEditSlotOrientation,
                                        onPaintThicknessSticker = vm::paintMirrorEditSticker,
                                        onClearThicknessGrid = vm::clearMirrorThicknessGrid,
                                        onReset = vm::resetShapeModEdit,
                                        onSolve = vm::solveEditedShapeMod,
                                        onSolveThicknessGrid = vm::solveEditedMirrorGrid
                                    )
                                    uiState.isMastermorphix -> MastermorphixEditScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onApplyMove = vm::applyShapeModEditMove,
                                        onUndoMove = vm::undoShapeModEditMove,
                                        onPlacePiece = vm::placeShapeModEditPiece,
                                        onCycleSlotOrientation = vm::cycleShapeModEditSlotOrientation,
                                        onRotateCenter = vm::rotateMastermorphixEditCenter,
                                        onReset = vm::resetShapeModEdit,
                                        onSolve = vm::solveEditedShapeMod
                                    )
                                    uiState.isMegaminx -> MegaminxScanScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onOpenManualEdit = { vm.navigateTo(AppScreen.EDIT) },
                                        onSelectFace = vm::selectMegaminxScanFace,
                                        onCaptureFace = vm::captureMegaminxScannedFace,
                                        onPlayCaptureSound = vm::playCaptureSound
                                    )
                                    else -> CameraScanScreen(
                                        uiState = uiState,
                                        onBack = { vm.navigateTo(AppScreen.SOLVE) },
                                        onOpenManualEdit = { vm.navigateTo(AppScreen.EDIT) },
                                        onSelectFace = vm::selectScanFace,
                                        onCaptureFace = vm::captureScannedFace,
                                        onPlayCaptureSound = vm::playCaptureSound
                                    )
                                }
                            }
                        }

                        // Floating capsule bottom tab bar (layered translucent glass)
                        AnimatedVisibility(
                            visible = showTabBar,
                            enter = fadeIn(tween(200)) + slideInVertically(tween(220)) { it / 2 },
                            exit = fadeOut(tween(160)) + slideOutVertically(tween(180)) { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        ) {
                            FloatingCapsuleTabBar(
                                currentScreen = uiState.currentScreen,
                                hapticEnabled = uiState.uiHapticActive,
                                onSelectScreen = vm::navigateTo
                            )
                        }

                        // Sleek frosted pill prompt for double-press-back-to-exit
                        AnimatedVisibility(
                            visible = showExitHint,
                            enter = fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 2 },
                            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = if (showTabBar) 82.dp else 26.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(CubeColors.SurfaceGlass)
                                    .border(1.dp, CubeColors.BorderHairline, RoundedCornerShape(22.dp))
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = strings.exitPrompt,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = CubeColors.TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun requestMaxRefreshRate() {
        val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            windowManager.defaultDisplay
        } ?: return
        val currentMode = currentDisplay.mode ?: return
        val bestMode = currentDisplay.supportedModes
            .filter { it.physicalWidth == currentMode.physicalWidth && it.physicalHeight == currentMode.physicalHeight }
            .maxByOrNull { it.refreshRate } ?: currentMode
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = bestMode.modeId
            preferredRefreshRate = bestMode.refreshRate
        }
    }
}
