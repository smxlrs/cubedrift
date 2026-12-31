package com.kubodrift.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kubodrift.app.audio.CubeSoundPlayer
import com.kubodrift.app.cube.AlgorithmCategory
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.CubeSolver
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.cube.PuzzleAlgorithmEntry
import com.kubodrift.app.cube.PuzzlePattern
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.cube.SolutionStage
import com.kubodrift.app.cube.SolveResult
import com.kubodrift.app.data.AppPreferences
import com.kubodrift.app.data.MoveMetric
import com.kubodrift.app.data.ScanColorProfile
import com.kubodrift.app.data.ScanTolerance
import com.kubodrift.app.data.SolveRecord
import com.kubodrift.app.data.ThemeMode
import com.kubodrift.app.data.TimerPenalty
import com.kubodrift.app.data.TimerRepository
import com.kubodrift.app.data.TimerStats
import com.kubodrift.app.data.TimerStatsCalculator
import com.kubodrift.app.data.TopFacePreference
import com.kubodrift.app.data.WcaScrambleGenerator
import com.kubodrift.app.gl.HandTwistCommit
import com.kubodrift.app.gl.MegaminxMoveAnimationRequest
import com.kubodrift.app.gl.MegaminxMoveQueueRequest
import com.kubodrift.app.gl.MoveAnimationRequest
import com.kubodrift.app.gl.MoveQueueRequest
import com.kubodrift.app.gl.PyraminxMoveAnimationRequest
import com.kubodrift.app.gl.PyraminxMoveQueueRequest
import com.kubodrift.app.gl.ShapeModMoveAnimationRequest
import com.kubodrift.app.gl.ShapeModMoveQueueRequest
import com.kubodrift.app.gl.SkewbMoveAnimationRequest
import com.kubodrift.app.gl.SkewbMoveQueueRequest
import com.kubodrift.app.gl.Square1MoveAnimationRequest
import com.kubodrift.app.gl.Square1MoveQueueRequest
import com.kubodrift.app.i18n.AppLanguage
import com.kubodrift.app.i18n.UiMessage
import com.kubodrift.app.megaminx.MegaminxColor
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.megaminx.MegaminxSolveResult
import com.kubodrift.app.megaminx.MegaminxSolver
import com.kubodrift.app.megaminx.MegaminxState
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.pyraminx.PyraminxSolver
import com.kubodrift.app.pyraminx.PyraminxState
import com.kubodrift.app.shapemod.ShapeModSolver
import com.kubodrift.app.shapemod.SuperCube3x3State
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.skewb.SkewbSolver
import com.kubodrift.app.skewb.SkewbState
import com.kubodrift.app.square1.Square1Move
import com.kubodrift.app.square1.Square1SolveResult
import com.kubodrift.app.square1.Square1Solver
import com.kubodrift.app.square1.Square1State
import com.kubodrift.app.scanner.ColorClassifier
import com.kubodrift.app.scanner.LabColor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

enum class AppScreen {
    SOLVE,
    PATTERNS,
    TIMER,
    LEARN,
    EDIT,
    SCAN
}

data class MainUiState(
    val currentScreen: AppScreen = AppScreen.SOLVE,
    val puzzleType: PuzzleType = PuzzleType.CUBE_3,
    val cubeSize: Int = 3,

    // Solve screen state
    val initialCubeState: CubeState = CubeState.SOLVED,
    val displayCubeState: CubeState = CubeState.SOLVED,
    val solutionMoves: List<CubeMove> = emptyList(),
    val solutionStages: List<SolutionStage> = emptyList(),
    val currentStepIndex: Int = 0, // Number of solution moves already applied
    val lastSolveElapsedMs: Long? = null,
    val isSolving: Boolean = false,
    val isPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val stepPauseMs: Long = AppPreferences.DEFAULT_STEP_PAUSE_MS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val soundEnabled: Boolean = true,
    val turnSoundEnabled: Boolean = true,
    val manualCaptureSoundEnabled: Boolean = true,
    val autoCaptureSoundEnabled: Boolean = true,
    val hapticEnabled: Boolean = true,
    val uiHapticEnabled: Boolean = true,
    val manualCaptureHapticEnabled: Boolean = true,
    val autoCaptureHapticEnabled: Boolean = true,
    val scanColorProfile: ScanColorProfile = ScanColorProfile.STANDARD,
    val scanTolerance: ScanTolerance = ScanTolerance.BALANCED,
    val topFacePreference: TopFacePreference = TopFacePreference.WHITE_TOP,
    val moveMetric: MoveMetric = MoveMetric.HTM,
    val isTimerActive: Boolean = false,
    val isDivingToScan: Boolean = false,
    val isModalOverlayOpen: Boolean = false,
    val handTwistEnabled: Boolean = false,
    val cameraResetNonce: Long = 0L,
    val patternsPuzzleType: PuzzleType = PuzzleType.CUBE_3,
    val timerPuzzleType: PuzzleType = PuzzleType.CUBE_3,
    val learnPuzzleType: PuzzleType = PuzzleType.CUBE_3,
    val timerScramble: String = "",
    val timerRecords: List<SolveRecord> = emptyList(),
    val timerStats: TimerStats = TimerStats(0, null, null, false, null, false, null),
    val activeAnimation: MoveAnimationRequest? = null,
    val activeMoveQueue: MoveQueueRequest? = null,
    val statusBanner: UiMessage? = null,
    val errorBanner: UiMessage? = null,

    // Manual edit screen state
    val editCubeState: CubeState = CubeState.SOLVED,
    val editClearedIndices: Set<Int> = emptySet(),
    val isEraserSelected: Boolean = false,
    val selectedBrush: CubeColor = CubeColor.U,
    val lowConfidenceIndices: Set<Int> = emptySet(),
    val editErrorMessage: UiMessage? = null,
    val fromCameraScan: Boolean = false,

    // Camera scan screen state
    val scannedFacesLab: Map<CubeFace, List<LabColor>> = emptyMap(),
    val scannedFacePreviews: Map<CubeFace, List<CubeColor>> = emptyMap(),
    val activeScanFace: CubeFace = CubeFace.SCAN_ORDER.first(),
    val scanSummaryMessage: UiMessage? = null,

    // Pyraminx state
    val pyraminxInitialState: PyraminxState = PyraminxState.SOLVED,
    val pyraminxDisplayState: PyraminxState = PyraminxState.SOLVED,
    val pyraminxSolutionMoves: List<PyraminxMove> = emptyList(),
    val pyraminxActiveAnimation: PyraminxMoveAnimationRequest? = null,
    val pyraminxActiveMoveQueue: PyraminxMoveQueueRequest? = null,
    val pyraminxEditState: PyraminxState = PyraminxState.SOLVED,
    val pyraminxEditClearedIndices: Set<Int> = emptySet(),
    val pyraminxSelectedBrush: PyraminxColor = PyraminxColor.GREEN,
    val pyraminxScannedFacesLab: Map<PyraminxFace, List<LabColor>> = emptyMap(),
    val pyraminxScannedFacePreviews: Map<PyraminxFace, List<PyraminxColor>> = emptyMap(),
    val pyraminxActiveScanFace: PyraminxFace = PyraminxFace.F,

    // Skewb state
    val skewbInitialState: SkewbState = SkewbState.SOLVED,
    val skewbDisplayState: SkewbState = SkewbState.SOLVED,
    val skewbSolutionMoves: List<SkewbMove> = emptyList(),
    val skewbActiveAnimation: SkewbMoveAnimationRequest? = null,
    val skewbActiveMoveQueue: SkewbMoveQueueRequest? = null,
    val skewbEditState: SkewbState = SkewbState.SOLVED,
    val skewbEditClearedIndices: Set<Int> = emptySet(),
    val skewbSelectedBrush: CubeColor = CubeColor.U,
    val skewbScannedFacesLab: Map<CubeFace, List<LabColor>> = emptyMap(),
    val skewbScannedFacePreviews: Map<CubeFace, List<CubeColor>> = emptyMap(),
    val skewbActiveScanFace: CubeFace = SkewbState.SCAN_ORDER.first(),

    // Megaminx state
    val megaminxInitialState: MegaminxState = MegaminxState.SOLVED,
    val megaminxDisplayState: MegaminxState = MegaminxState.SOLVED,
    val megaminxSolutionMoves: List<MegaminxMove> = emptyList(),
    val megaminxSolutionStages: List<SolutionStage> = emptyList(),
    val megaminxActiveAnimation: MegaminxMoveAnimationRequest? = null,
    val megaminxActiveMoveQueue: MegaminxMoveQueueRequest? = null,
    val megaminxEditState: MegaminxState = MegaminxState.SOLVED,
    val megaminxEditClearedIndices: Set<Int> = emptySet(),
    val megaminxSelectedBrush: MegaminxColor = MegaminxColor.WHITE,
    val megaminxScannedFacesLab: Map<MegaminxFace, List<LabColor>> = emptyMap(),
    val megaminxScannedFacePreviews: Map<MegaminxFace, List<MegaminxColor>> = emptyMap(),
    val megaminxActiveScanFace: MegaminxFace = MegaminxState.SCAN_ORDER.first(),

    // Square-1 state (NO camera scan; custom Shape+Piece manual editor)
    val square1InitialState: Square1State = Square1State.SOLVED,
    val square1DisplayState: Square1State = Square1State.SOLVED,
    val square1SolutionMoves: List<Square1Move> = emptyList(),
    val square1SolutionStages: List<SolutionStage> = emptyList(),
    val square1ActiveAnimation: Square1MoveAnimationRequest? = null,
    val square1ActiveMoveQueue: Square1MoveQueueRequest? = null,
    val square1EditState: Square1State = Square1State.SOLVED,
    val square1EditHistory: List<Square1Move> = emptyList(),
    val square1EditTopPieces: List<Int> = Square1State.SOLVED.layerPieces(isTop = true).map { it.first },
    val square1EditBottomPieces: List<Int> = Square1State.SOLVED.layerPieces(isTop = false).map { it.first },
    val square1EditTopOffset: Int = 0,
    val square1EditBottomOffset: Int = 0,
    val square1EditEquatorFlipped: Boolean = false,
    val square1EditActiveLayerTop: Boolean = true,

    // 3x3 Shape-mod state (Mirror Cube & Mastermorphix — NO camera scan)
    val shapeModInitialState: SuperCube3x3State = SuperCube3x3State.SOLVED,
    val shapeModDisplayState: SuperCube3x3State = SuperCube3x3State.SOLVED,
    val shapeModEditState: SuperCube3x3State = SuperCube3x3State.SOLVED,
    val shapeModEditHistory: List<CubeMove> = emptyList(),
    val mirrorThicknessGrid: List<CubeColor?> = CubeState.SOLVED.facelets,
    val shapeModActiveAnimation: ShapeModMoveAnimationRequest? = null,
    val shapeModActiveMoveQueue: ShapeModMoveQueueRequest? = null,

    // Return-to-source & card flash highlight state when launching 3D demos from Patterns / Learn
    val returnScreenAfterSolve: AppScreen? = null,
    val highlightPatternId: String? = null,
    val highlightPatternPuzzle: PuzzleType? = null,
    val highlightPatternNonce: Long = 0L,
    val highlightAlgId: String? = null,
    val highlightAlgPuzzle: PuzzleType? = null,
    val highlightAlgTab: Int = 0,
    val highlightAlgCfopFilter: AlgorithmCategory? = null,
    val highlightAlgNonce: Long = 0L
) {
    val isPyraminx: Boolean get() = puzzleType == PuzzleType.PYRAMINX
    val isSkewb: Boolean get() = puzzleType == PuzzleType.SKEWB
    val isMegaminx: Boolean get() = puzzleType == PuzzleType.MEGAMINX
    val isSquare1: Boolean get() = puzzleType == PuzzleType.SQUARE_1
    val isMirrorCube: Boolean get() = puzzleType == PuzzleType.MIRROR_CUBE
    val isMastermorphix: Boolean get() = puzzleType == PuzzleType.MASTERMORPHIX
    val isShapeMod3x3: Boolean get() = puzzleType.isShapeMod3x3
    val hasSolution: Boolean
        get() = when {
            isPyraminx -> pyraminxSolutionMoves.isNotEmpty()
            isSkewb -> skewbSolutionMoves.isNotEmpty()
            isMegaminx -> megaminxSolutionMoves.isNotEmpty()
            isSquare1 -> square1SolutionMoves.isNotEmpty()
            else -> solutionMoves.isNotEmpty()
        }
    val isCompleted: Boolean
        get() = when {
            isPyraminx -> pyraminxSolutionMoves.isNotEmpty() && currentStepIndex >= pyraminxSolutionMoves.size
            isSkewb -> skewbSolutionMoves.isNotEmpty() && currentStepIndex >= skewbSolutionMoves.size
            isMegaminx -> megaminxSolutionMoves.isNotEmpty() && currentStepIndex >= megaminxSolutionMoves.size
            isSquare1 -> square1SolutionMoves.isNotEmpty() && currentStepIndex >= square1SolutionMoves.size
            else -> solutionMoves.isNotEmpty() && currentStepIndex >= solutionMoves.size
        }
    val currentMoveToExecute: CubeMove?
        get() = solutionMoves.getOrNull(currentStepIndex)
    val currentPyraminxMoveToExecute: PyraminxMove?
        get() = pyraminxSolutionMoves.getOrNull(currentStepIndex)
    val currentSkewbMoveToExecute: SkewbMove?
        get() = skewbSolutionMoves.getOrNull(currentStepIndex)
    val currentMegaminxMoveToExecute: MegaminxMove?
        get() = megaminxSolutionMoves.getOrNull(currentStepIndex)
    val currentSquare1MoveToExecute: Square1Move?
        get() = square1SolutionMoves.getOrNull(currentStepIndex)
    val uiHapticActive: Boolean get() = hapticEnabled && uiHapticEnabled
    val manualCaptureHapticActive: Boolean get() = hapticEnabled && manualCaptureHapticEnabled
    val autoCaptureHapticActive: Boolean get() = hapticEnabled && autoCaptureHapticEnabled
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)
    private val timerRepo = TimerRepository(application)
    private val soundPlayer = CubeSoundPlayer()

    private val initialPuzzleType = prefs.resolveStartupPuzzleType()
    private val initialCubeSize = initialPuzzleType.cubeSize
    private val initialSpeed = prefs.loadPlaybackSpeed().let {
        if (it in PLAYBACK_SPEEDS) it else 1.0f
    }
    private val initialStepPauseMs = prefs.loadStepPauseMs().let {
        if (it in STEP_PAUSE_OPTIONS) it else AppPreferences.DEFAULT_STEP_PAUSE_MS
    }
    private val initialSolved = CubeState.solved(initialCubeSize)
    private val initialPatternsPuzzleType = prefs.loadPatternsPuzzleType()
    private val initialTimerPuzzleType = prefs.loadTimerPuzzleType()
    private val initialLearnPuzzleType = prefs.loadLearnPuzzleType()
    private val initialTimerRecords = timerRepo.loadRecords(initialTimerPuzzleType)

    private val _uiState = MutableStateFlow(
        MainUiState(
            puzzleType = initialPuzzleType,
            cubeSize = initialCubeSize,
            initialCubeState = initialSolved,
            displayCubeState = initialSolved,
            editCubeState = initialSolved,
            playbackSpeed = initialSpeed,
            stepPauseMs = initialStepPauseMs,
            themeMode = prefs.loadThemeMode(),
            language = prefs.loadLanguage(),
            soundEnabled = prefs.loadSoundEnabled(),
            turnSoundEnabled = prefs.loadTurnSoundEnabled(),
            manualCaptureSoundEnabled = prefs.loadManualCaptureSoundEnabled(),
            autoCaptureSoundEnabled = prefs.loadAutoCaptureSoundEnabled(),
            hapticEnabled = prefs.loadHapticEnabled(),
            uiHapticEnabled = prefs.loadUiHapticEnabled(),
            manualCaptureHapticEnabled = prefs.loadManualCaptureHapticEnabled(),
            autoCaptureHapticEnabled = prefs.loadAutoCaptureHapticEnabled(),
            scanColorProfile = prefs.loadScanColorProfile(),
            scanTolerance = prefs.loadScanTolerance(),
            topFacePreference = prefs.loadTopFacePreference(),
            moveMetric = prefs.loadMoveMetric(),
            patternsPuzzleType = initialPatternsPuzzleType,
            timerPuzzleType = initialTimerPuzzleType,
            learnPuzzleType = initialLearnPuzzleType,
            timerScramble = "",
            timerRecords = initialTimerRecords,
            timerStats = TimerStatsCalculator.compute(initialTimerRecords),
            activeScanFace = CubeFace.scanOrderFor(initialCubeSize).first()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val animIdCounter = AtomicLong(1L)
    private var playJob: Job? = null
    private var fastSequenceJob: Job? = null
    private var bannerTimerJob: Job? = null
    private var pendingQueueBanner: UiMessage? = null

    private var returnPatternId: String? = null
    private var returnPatternPuzzle: PuzzleType? = null
    private var returnAlgId: String? = null
    private var returnAlgPuzzle: PuzzleType? = null
    private var returnAlgTab: Int = 0
    private var returnAlgCfopFilter: AlgorithmCategory? = null
    private var highlightCounter: Long = 1L

    // Lightweight move histories from SOLVED for instant zero-latency animated rewind resets
    private var nxnMovesFromSolved: MutableList<CubeMove>? = mutableListOf()
    private var shapeModMovesFromSolved: MutableList<CubeMove>? = mutableListOf()
    private var megaminxMovesFromSolved: MutableList<MegaminxMove>? = mutableListOf()
    private var square1MovesFromSolved: MutableList<Square1Move>? = mutableListOf()
    private var pyraminxMovesFromSolved: MutableList<PyraminxMove>? = mutableListOf()
    private var skewbMovesFromSolved: MutableList<SkewbMove>? = mutableListOf()

    private fun resetAllMoveHistories() {
        nxnMovesFromSolved = mutableListOf()
        shapeModMovesFromSolved = mutableListOf()
        megaminxMovesFromSolved = mutableListOf()
        square1MovesFromSolved = mutableListOf()
        pyraminxMovesFromSolved = mutableListOf()
        skewbMovesFromSolved = mutableListOf()
    }

    init {
        viewModelScope.launch {
            delay(450L)
            CubeSolver.warmup()
        }
    }

    private fun stopFastSequence() {
        fastSequenceJob?.cancel()
        fastSequenceJob = null
        pendingQueueBanner = null
    }

    private fun cancelBannerTimer() {
        bannerTimerJob?.cancel()
        bannerTimerJob = null
    }

    private fun showTimedStatusBanner(message: UiMessage, durationMs: Long = 5_000L) {
        cancelBannerTimer()
        _uiState.update { it.copy(statusBanner = message, errorBanner = null) }
        bannerTimerJob = viewModelScope.launch {
            delay(durationMs)
            _uiState.update { st ->
                if (st.statusBanner == message) st.copy(statusBanner = null) else st
            }
        }
    }

    /**
     * Computes per-move durations (ms) for rapid scramble/reset/pattern sequences played natively
     * on the 120Hz GL thread, unified across all 12 puzzles to the 3x3 baseline:
     * smooth linear-acceleration ramp up and down (153 ms -> 64 ms -> 153 ms for single turns).
     */
    private fun computeFastRampDurations(
        count: Int,
        isDoubleTurn: (Int) -> Boolean = { false }
    ): List<Long> {
        if (count <= 0) return emptyList()
        val peakDegPerSec = FAST_RAMP_PEAK_DEG_PER_SEC
        val startSpeed = peakDegPerSec * 0.42f
        val startRamp = minOf(6f, maxOf(1f, count * 0.25f))
        val endRamp = minOf(4f, maxOf(1f, count * 0.20f))
        return List(count) { idx ->
            val fromStart = idx.toFloat() / startRamp
            val fromEnd = (count - 1 - idx).toFloat() / endRamp
            val ramp = minOf(1f, fromStart, fromEnd).coerceIn(0f, 1f)
            val speedDegPerSec = startSpeed + (peakDegPerSec - startSpeed) * ramp
            val baseMs = (90f / speedDegPerSec * 1000f).coerceAtLeast(FAST_RAMP_MIN_MS.toFloat())
            val scaled = if (isDoubleTurn(idx)) baseMs * DOUBLE_TURN_DURATION_RATIO else baseMs
            scaled.toLong().coerceAtLeast(FAST_RAMP_MIN_MS)
        }
    }

    private fun runFastMoveSequence(
        startState: CubeState,
        moves: List<CubeMove>,
        bannerOnComplete: UiMessage? = null
    ) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        if (moves.isEmpty()) {
            if (bannerOnComplete != null) showTimedStatusBanner(bannerOnComplete)
            return
        }
        val durations = computeFastRampDurations(moves.size) { moves[it].quarterTurns == 2 }
        val finalState = startState.applyMoves(moves)
        val queue = MoveQueueRequest(
            id = animIdCounter.getAndIncrement(),
            startState = startState,
            moves = moves,
            stepDurationsMs = durations
        )
        pendingQueueBanner = bannerOnComplete
        _uiState.update {
            it.copy(
                displayCubeState = finalState,
                initialCubeState = finalState,
                activeAnimation = null,
                activeMoveQueue = queue
            )
        }
    }

    fun onMoveQueueFinished(queueId: Long) {
        val banner = pendingQueueBanner
        pendingQueueBanner = null
        _uiState.update { st ->
            when {
                st.activeMoveQueue?.id == queueId -> st.copy(activeMoveQueue = null)
                st.pyraminxActiveMoveQueue?.id == queueId -> st.copy(pyraminxActiveMoveQueue = null)
                st.skewbActiveMoveQueue?.id == queueId -> st.copy(skewbActiveMoveQueue = null)
                st.megaminxActiveMoveQueue?.id == queueId -> st.copy(megaminxActiveMoveQueue = null)
                st.square1ActiveMoveQueue?.id == queueId -> st.copy(square1ActiveMoveQueue = null)
                st.shapeModActiveMoveQueue?.id == queueId -> st.copy(shapeModActiveMoveQueue = null)
                else -> st
            }
        }
        if (banner != null) {
            showTimedStatusBanner(banner)
        }
    }

    fun navigateTo(screen: AppScreen) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update { state ->
            when (screen) {
                AppScreen.EDIT -> state.copy(
                    currentScreen = AppScreen.EDIT,
                    editCubeState = state.displayCubeState,
                    editClearedIndices = emptySet(),
                    pyraminxEditState = state.pyraminxDisplayState,
                    pyraminxEditClearedIndices = emptySet(),
                    skewbEditState = state.skewbDisplayState,
                    skewbEditClearedIndices = emptySet(),
                    megaminxEditState = state.megaminxDisplayState,
                    megaminxEditClearedIndices = emptySet(),
                    square1EditState = state.square1DisplayState,
                    square1EditHistory = emptyList(),
                    square1EditTopPieces = state.square1DisplayState.layerPieces(isTop = true).map { it.first },
                    square1EditBottomPieces = state.square1DisplayState.layerPieces(isTop = false).map { it.first },
                    square1EditTopOffset = state.square1DisplayState.layerPieces(isTop = true).firstOrNull()?.second ?: 0,
                    square1EditBottomOffset = state.square1DisplayState.layerPieces(isTop = false).firstOrNull()?.second ?: 0,
                    square1EditEquatorFlipped = state.square1DisplayState.equatorFlipped,
                    square1EditActiveLayerTop = true,
                    shapeModEditState = state.shapeModDisplayState,
                    shapeModEditHistory = emptyList(),
                    mirrorThicknessGrid = state.shapeModDisplayState.toCubeState().facelets,
                    isEraserSelected = false,
                    editErrorMessage = null,
                    scanSummaryMessage = null,
                    errorBanner = null,
                    statusBanner = null,
                    fromCameraScan = false,
                    lowConfidenceIndices = emptySet(),
                    activeMoveQueue = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveMoveQueue = null
                )
                AppScreen.SCAN -> {
                    if (!state.puzzleType.supportsCameraScan) {
                        return@update state.copy(
                            currentScreen = AppScreen.EDIT,
                            square1EditState = state.square1DisplayState,
                            square1EditHistory = emptyList(),
                            square1EditTopPieces = state.square1DisplayState.layerPieces(isTop = true).map { it.first },
                            square1EditBottomPieces = state.square1DisplayState.layerPieces(isTop = false).map { it.first },
                            square1EditTopOffset = state.square1DisplayState.layerPieces(isTop = true).firstOrNull()?.second ?: 0,
                            square1EditBottomOffset = state.square1DisplayState.layerPieces(isTop = false).firstOrNull()?.second ?: 0,
                            square1EditEquatorFlipped = state.square1DisplayState.equatorFlipped,
                            square1EditActiveLayerTop = true,
                            shapeModEditState = state.shapeModDisplayState,
                            shapeModEditHistory = emptyList(),
                            mirrorThicknessGrid = state.shapeModDisplayState.toCubeState().facelets,
                            editErrorMessage = null,
                            errorBanner = null,
                            statusBanner = null,
                            square1ActiveMoveQueue = null,
                            shapeModActiveMoveQueue = null
                        )
                    }
                    val order = CubeFace.scanOrderFor(state.cubeSize)
                    val pyraOrder = PyraminxFace.SCAN_ORDER
                    val skewbOrder = SkewbState.SCAN_ORDER
                    val megaOrder = MegaminxState.SCAN_ORDER
                    state.copy(
                        currentScreen = AppScreen.SCAN,
                        errorBanner = null,
                        statusBanner = null,
                        activeMoveQueue = null,
                        pyraminxActiveMoveQueue = null,
                        skewbActiveMoveQueue = null,
                        megaminxActiveMoveQueue = null,
                        activeScanFace = order.firstOrNull { !state.scannedFacesLab.containsKey(it) }
                            ?: order.first(),
                        pyraminxActiveScanFace = pyraOrder.firstOrNull { !state.pyraminxScannedFacesLab.containsKey(it) }
                            ?: pyraOrder.first(),
                        skewbActiveScanFace = skewbOrder.firstOrNull { !state.skewbScannedFacesLab.containsKey(it) }
                            ?: skewbOrder.first(),
                        megaminxActiveScanFace = megaOrder.firstOrNull { !state.megaminxScannedFacesLab.containsKey(it) }
                            ?: megaOrder.first()
                    )
                }
                AppScreen.SOLVE -> state.copy(
                    currentScreen = AppScreen.SOLVE,
                    isTimerActive = false,
                    isModalOverlayOpen = false,
                    returnScreenAfterSolve = null,
                    editErrorMessage = null
                )
                AppScreen.PATTERNS, AppScreen.TIMER, AppScreen.LEARN -> state.copy(
                    currentScreen = screen,
                    isTimerActive = false,
                    isDivingToScan = false,
                    isModalOverlayOpen = false,
                    returnScreenAfterSolve = null,
                    editErrorMessage = null
                )
            }
        }
    }

    fun selectPuzzleType(type: PuzzleType) {
        if (type == _uiState.value.puzzleType) return
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        resetAllMoveHistories()
        _uiState.update { it.copy(returnScreenAfterSolve = null) }
        prefs.savePuzzleType(type)
        if (type.isNxN) {
            val newSize = type.cubeSize
            val solved = CubeState.solved(newSize)
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = newSize,
                    initialCubeState = solved,
                    displayCubeState = solved,
                    editCubeState = solved,
                    editClearedIndices = emptySet(),
                    isEraserSelected = false,
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    pyraminxSolutionMoves = emptyList(),
                    skewbSolutionMoves = emptyList(),
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    scannedFacesLab = emptyMap(),
                    scannedFacePreviews = emptyMap(),
                    activeScanFace = CubeFace.scanOrderFor(newSize).first(),
                    scanSummaryMessage = null
                )
            }
        } else if (type.isShapeMod3x3) {
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = 3,
                    shapeModInitialState = SuperCube3x3State.SOLVED,
                    shapeModDisplayState = SuperCube3x3State.SOLVED,
                    shapeModEditState = SuperCube3x3State.SOLVED,
                    shapeModEditHistory = emptyList(),
                    mirrorThicknessGrid = CubeState.SOLVED.facelets,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    skewbSolutionMoves = emptyList(),
                    pyraminxSolutionMoves = emptyList(),
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    isEraserSelected = false,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    scanSummaryMessage = null
                )
            }
        } else if (type == PuzzleType.SQUARE_1) {
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = 3,
                    square1InitialState = Square1State.SOLVED,
                    square1DisplayState = Square1State.SOLVED,
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    square1EditState = Square1State.SOLVED,
                    square1EditHistory = emptyList(),
                    square1EditTopPieces = Square1State.SOLVED.layerPieces(isTop = true).map { p -> p.first },
                    square1EditBottomPieces = Square1State.SOLVED.layerPieces(isTop = false).map { p -> p.first },
                    square1EditTopOffset = 0,
                    square1EditBottomOffset = 0,
                    square1EditEquatorFlipped = false,
                    square1EditActiveLayerTop = true,
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    skewbSolutionMoves = emptyList(),
                    pyraminxSolutionMoves = emptyList(),
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    isEraserSelected = false,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    scanSummaryMessage = null
                )
            }
        } else if (type == PuzzleType.MEGAMINX) {
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = 3,
                    megaminxInitialState = MegaminxState.SOLVED,
                    megaminxDisplayState = MegaminxState.SOLVED,
                    megaminxEditState = MegaminxState.SOLVED,
                    megaminxEditClearedIndices = emptySet(),
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    skewbSolutionMoves = emptyList(),
                    pyraminxSolutionMoves = emptyList(),
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    isEraserSelected = false,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    megaminxScannedFacesLab = emptyMap(),
                    megaminxScannedFacePreviews = emptyMap(),
                    megaminxActiveScanFace = MegaminxState.SCAN_ORDER.first(),
                    scanSummaryMessage = null
                )
            }
        } else if (type == PuzzleType.SKEWB) {
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = 3,
                    skewbInitialState = SkewbState.SOLVED,
                    skewbDisplayState = SkewbState.SOLVED,
                    skewbEditState = SkewbState.SOLVED,
                    skewbEditClearedIndices = emptySet(),
                    skewbSolutionMoves = emptyList(),
                    pyraminxSolutionMoves = emptyList(),
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    isEraserSelected = false,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    skewbScannedFacesLab = emptyMap(),
                    skewbScannedFacePreviews = emptyMap(),
                    skewbActiveScanFace = SkewbState.SCAN_ORDER.first(),
                    scanSummaryMessage = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    puzzleType = type,
                    cubeSize = 3,
                    pyraminxInitialState = PyraminxState.SOLVED,
                    pyraminxDisplayState = PyraminxState.SOLVED,
                    pyraminxEditState = PyraminxState.SOLVED,
                    pyraminxEditClearedIndices = emptySet(),
                    pyraminxSolutionMoves = emptyList(),
                    skewbSolutionMoves = emptyList(),
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    isEraserSelected = false,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    isSolving = false,
                    activeAnimation = null,
                    activeMoveQueue = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null,
                    errorBanner = null,
                    lowConfidenceIndices = emptySet(),
                    editErrorMessage = null,
                    fromCameraScan = false,
                    pyraminxScannedFacesLab = emptyMap(),
                    pyraminxScannedFacePreviews = emptyMap(),
                    pyraminxActiveScanFace = PyraminxFace.F,
                    scanSummaryMessage = null
                )
            }
        }
    }

    fun exitSolutionPlayback() {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update {
            it.copy(
                solutionMoves = emptyList(),
                solutionStages = emptyList(),
                pyraminxSolutionMoves = emptyList(),
                skewbSolutionMoves = emptyList(),
                megaminxSolutionMoves = emptyList(),
                megaminxSolutionStages = emptyList(),
                square1SolutionMoves = emptyList(),
                square1SolutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                activeAnimation = null,
                activeMoveQueue = null,
                pyraminxActiveAnimation = null,
                pyraminxActiveMoveQueue = null,
                skewbActiveAnimation = null,
                skewbActiveMoveQueue = null,
                megaminxActiveAnimation = null,
                megaminxActiveMoveQueue = null,
                square1ActiveAnimation = null,
                square1ActiveMoveQueue = null,
                shapeModActiveAnimation = null,
                shapeModActiveMoveQueue = null,
                statusBanner = null,
                errorBanner = null,
                returnScreenAfterSolve = null
            )
        }
    }

    fun returnFromSolveToSource() {
        val target = _uiState.value.returnScreenAfterSolve ?: return
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        val nonce = highlightCounter++
        _uiState.update { st ->
            val cleared = st.copy(
                solutionMoves = emptyList(),
                solutionStages = emptyList(),
                pyraminxSolutionMoves = emptyList(),
                skewbSolutionMoves = emptyList(),
                megaminxSolutionMoves = emptyList(),
                megaminxSolutionStages = emptyList(),
                square1SolutionMoves = emptyList(),
                square1SolutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                activeAnimation = null,
                activeMoveQueue = null,
                pyraminxActiveAnimation = null,
                pyraminxActiveMoveQueue = null,
                skewbActiveAnimation = null,
                skewbActiveMoveQueue = null,
                megaminxActiveAnimation = null,
                megaminxActiveMoveQueue = null,
                square1ActiveAnimation = null,
                square1ActiveMoveQueue = null,
                shapeModActiveAnimation = null,
                shapeModActiveMoveQueue = null,
                statusBanner = null,
                errorBanner = null,
                returnScreenAfterSolve = null,
                isTimerActive = false,
                isDivingToScan = false,
                isModalOverlayOpen = false
            )
            when (target) {
                AppScreen.PATTERNS -> cleared.copy(
                    currentScreen = AppScreen.PATTERNS,
                    highlightPatternId = returnPatternId,
                    highlightPatternPuzzle = returnPatternPuzzle,
                    highlightPatternNonce = nonce
                )
                AppScreen.LEARN -> cleared.copy(
                    currentScreen = AppScreen.LEARN,
                    highlightAlgId = returnAlgId,
                    highlightAlgPuzzle = returnAlgPuzzle,
                    highlightAlgTab = returnAlgTab,
                    highlightAlgCfopFilter = returnAlgCfopFilter,
                    highlightAlgNonce = nonce
                )
                else -> cleared.copy(currentScreen = target)
            }
        }
    }

    fun consumePatternHighlight() {
        _uiState.update { it.copy(highlightPatternId = null) }
    }

    fun consumeAlgorithmHighlight() {
        _uiState.update { it.copy(highlightAlgId = null) }
    }

    fun scrambleCube() {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update { it.copy(returnScreenAfterSolve = null) }
        if (_uiState.value.isShapeMod3x3) {
            val start = _uiState.value.shapeModDisplayState
            val moves = CubeState.randomQuarterTurnScramble(length = 20, size = 3)
            val finalState = start.applyMoves(moves)
            shapeModMovesFromSolved?.addAll(moves)
            val queue = ShapeModMoveQueueRequest(
                id = animIdCounter.getAndIncrement(),
                startState = start,
                moves = moves,
                stepDurationsMs = computeFastRampDurations(moves.size) { moves[it].quarterTurns == 2 }
            )
            pendingQueueBanner = UiMessage.Scrambled(moves.size)
            _uiState.update {
                it.copy(
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    shapeModInitialState = finalState,
                    shapeModDisplayState = finalState,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = queue
                )
            }
            return
        }
        if (_uiState.value.isSquare1) {
            val start = _uiState.value.square1DisplayState
            val (finalState, moves) = Square1State.randomScrambleFrom(start, slices = 13)
            square1MovesFromSolved?.addAll(moves)
            val queue = Square1MoveQueueRequest(
                id = animIdCounter.getAndIncrement(),
                startState = start,
                moves = moves,
                stepDurationsMs = computeFastRampDurations(moves.size) { moves[it] === Square1Move.Slice }
            )
            pendingQueueBanner = UiMessage.Scrambled(moves.size)
            _uiState.update {
                it.copy(
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    square1InitialState = finalState,
                    square1DisplayState = finalState,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = queue
                )
            }
            return
        }
        if (_uiState.value.isMegaminx) {
            val start = _uiState.value.megaminxDisplayState
            val (_, moves) = MegaminxState.randomScramble(length = 36)
            val finalState = start.applyMoves(moves)
            megaminxMovesFromSolved?.addAll(moves)
            val queue = MegaminxMoveQueueRequest(
                id = animIdCounter.getAndIncrement(),
                startState = start,
                moves = moves,
                stepDurationsMs = computeFastRampDurations(moves.size)
            )
            pendingQueueBanner = UiMessage.Scrambled(moves.size)
            _uiState.update {
                it.copy(
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    megaminxInitialState = finalState,
                    megaminxDisplayState = finalState,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = queue
                )
            }
            return
        }
        if (_uiState.value.isSkewb) {
            val start = _uiState.value.skewbDisplayState
            val (_, moves) = SkewbState.randomScramble(length = 11)
            val finalState = start.applyMoves(moves)
            skewbMovesFromSolved?.addAll(moves)
            val queue = SkewbMoveQueueRequest(
                id = animIdCounter.getAndIncrement(),
                startState = start,
                moves = moves,
                stepDurationsMs = computeFastRampDurations(moves.size)
            )
            pendingQueueBanner = UiMessage.Scrambled(moves.size)
            _uiState.update {
                it.copy(
                    skewbSolutionMoves = emptyList(),
                    skewbInitialState = finalState,
                    skewbDisplayState = finalState,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null,
                    skewbActiveAnimation = null,
                    skewbActiveMoveQueue = queue
                )
            }
            return
        }
        if (_uiState.value.isPyraminx) {
            val start = _uiState.value.pyraminxDisplayState
            val (_, moves) = PyraminxState.randomScramble(bodyLength = 10)
            val finalState = start.applyMoves(moves)
            pyraminxMovesFromSolved?.addAll(moves)
            val durations = computeFastRampDurations(moves.size)
            val queue = PyraminxMoveQueueRequest(
                id = animIdCounter.getAndIncrement(),
                startState = start,
                moves = moves,
                stepDurationsMs = durations
            )
            pendingQueueBanner = UiMessage.Scrambled(moves.size)
            _uiState.update {
                it.copy(
                    pyraminxSolutionMoves = emptyList(),
                    pyraminxInitialState = finalState,
                    pyraminxDisplayState = finalState,
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = queue
                )
            }
            return
        }
        val size = _uiState.value.cubeSize
        val startState = _uiState.value.displayCubeState
        val length = when (size) {
            2 -> 14
            4 -> 32
            5 -> 40
            6 -> 52
            7 -> 64
            else -> 20
        }
        val moves = CubeState.randomQuarterTurnScramble(length = length, size = size)
        nxnMovesFromSolved?.addAll(moves)
        _uiState.update {
            it.copy(
                solutionMoves = emptyList(),
                solutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                statusBanner = null,
                errorBanner = null
            )
        }
        runFastMoveSequence(
            startState = startState,
            moves = moves,
            bannerOnComplete = UiMessage.Scrambled(moves.size)
        )
    }

    fun resetToSolved() {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update { it.copy(returnScreenAfterSolve = null) }
        if (_uiState.value.isShapeMod3x3) {
            val current = _uiState.value.shapeModDisplayState
            val isMorphix = _uiState.value.isMastermorphix
            _uiState.update {
                it.copy(
                    solutionMoves = emptyList(),
                    solutionStages = emptyList(),
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null
                )
            }
            if (current == SuperCube3x3State.SOLVED) {
                shapeModMovesFromSolved = mutableListOf()
                _uiState.update {
                    it.copy(
                        shapeModInitialState = SuperCube3x3State.SOLVED,
                        shapeModDisplayState = SuperCube3x3State.SOLVED,
                        shapeModActiveAnimation = null,
                        shapeModActiveMoveQueue = null
                    )
                }
                return
            }
            val history = shapeModMovesFromSolved
            if (history != null && history.isNotEmpty() && history.size <= 80) {
                val rewind = history.asReversed().map { it.inverse() }
                shapeModMovesFromSolved = mutableListOf()
                val finalState = current.applyMoves(rewind)
                val queue = ShapeModMoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = current,
                    moves = rewind,
                    stepDurationsMs = computeFastRampDurations(rewind.size) { rewind[it].quarterTurns == 2 }
                )
                _uiState.update {
                    it.copy(
                        shapeModInitialState = finalState,
                        shapeModDisplayState = finalState,
                        shapeModActiveAnimation = null,
                        shapeModActiveMoveQueue = queue
                    )
                }
                return
            }
            shapeModMovesFromSolved = mutableListOf()
            fastSequenceJob = viewModelScope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    if (isMorphix) ShapeModSolver.solveMastermorphix(current)
                    else ShapeModSolver.solveMirrorCube(current)
                }
                when (res) {
                    is SolveResult.Success -> {
                        val (fmtMoves, _) = CubeMove.formatForMetric(res.moves, emptyList(), _uiState.value.moveMetric)
                        val finalState = current.applyMoves(fmtMoves)
                        val queue = ShapeModMoveQueueRequest(
                            id = animIdCounter.getAndIncrement(),
                            startState = current,
                            moves = fmtMoves,
                            stepDurationsMs = computeFastRampDurations(fmtMoves.size) { fmtMoves[it].quarterTurns == 2 }
                        )
                        _uiState.update {
                            it.copy(
                                shapeModInitialState = finalState,
                                shapeModDisplayState = finalState,
                                shapeModActiveAnimation = null,
                                shapeModActiveMoveQueue = queue
                            )
                        }
                    }
                    else -> _uiState.update {
                        it.copy(
                            shapeModInitialState = SuperCube3x3State.SOLVED,
                            shapeModDisplayState = SuperCube3x3State.SOLVED,
                            shapeModActiveAnimation = null,
                            shapeModActiveMoveQueue = null
                        )
                    }
                }
            }
            return
        }
        if (_uiState.value.isSquare1) {
            val current = _uiState.value.square1DisplayState
            _uiState.update {
                it.copy(
                    square1SolutionMoves = emptyList(),
                    square1SolutionStages = emptyList(),
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null
                )
            }
            if (current.isSolved()) {
                square1MovesFromSolved = mutableListOf()
                _uiState.update {
                    it.copy(
                        square1InitialState = Square1State.SOLVED,
                        square1DisplayState = Square1State.SOLVED,
                        square1ActiveAnimation = null,
                        square1ActiveMoveQueue = null
                    )
                }
                return
            }
            val history = square1MovesFromSolved
            if (history != null && history.isNotEmpty() && history.size <= 80) {
                val rewind = history.asReversed().map { it.inverse() }
                square1MovesFromSolved = mutableListOf()
                val finalState = current.applyMoves(rewind)
                val queue = Square1MoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = current,
                    moves = rewind,
                    stepDurationsMs = computeFastRampDurations(rewind.size) { rewind[it] === Square1Move.Slice }
                )
                _uiState.update {
                    it.copy(
                        square1InitialState = finalState,
                        square1DisplayState = finalState,
                        square1ActiveAnimation = null,
                        square1ActiveMoveQueue = queue
                    )
                }
                return
            }
            square1MovesFromSolved = mutableListOf()
            fastSequenceJob = viewModelScope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    Square1Solver.solve(current)
                }
                when (res) {
                    is Square1SolveResult.Success -> {
                        val finalState = current.applyMoves(res.moves)
                        val queue = Square1MoveQueueRequest(
                            id = animIdCounter.getAndIncrement(),
                            startState = current,
                            moves = res.moves,
                            stepDurationsMs = computeFastRampDurations(res.moves.size) { res.moves[it] === Square1Move.Slice }
                        )
                        _uiState.update {
                            it.copy(
                                square1InitialState = finalState,
                                square1DisplayState = finalState,
                                square1ActiveAnimation = null,
                                square1ActiveMoveQueue = queue
                            )
                        }
                    }
                    else -> _uiState.update {
                        it.copy(
                            square1InitialState = Square1State.SOLVED,
                            square1DisplayState = Square1State.SOLVED,
                            square1ActiveAnimation = null,
                            square1ActiveMoveQueue = null
                        )
                    }
                }
            }
            return
        }
        if (_uiState.value.isMegaminx) {
            val current = _uiState.value.megaminxDisplayState
            _uiState.update {
                it.copy(
                    megaminxSolutionMoves = emptyList(),
                    megaminxSolutionStages = emptyList(),
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null
                )
            }
            if (current.isSolved()) {
                megaminxMovesFromSolved = mutableListOf()
                _uiState.update {
                    it.copy(
                        megaminxInitialState = MegaminxState.SOLVED,
                        megaminxDisplayState = MegaminxState.SOLVED,
                        megaminxActiveAnimation = null,
                        megaminxActiveMoveQueue = null
                    )
                }
                return
            }
            val history = megaminxMovesFromSolved
            if (history != null && history.isNotEmpty() && history.size <= 80) {
                val rewind = history.asReversed().map { it.inverse() }
                megaminxMovesFromSolved = mutableListOf()
                val finalState = current.applyMoves(rewind)
                val queue = MegaminxMoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = current,
                    moves = rewind,
                    stepDurationsMs = computeFastRampDurations(rewind.size)
                )
                _uiState.update {
                    it.copy(
                        megaminxInitialState = finalState,
                        megaminxDisplayState = finalState,
                        megaminxActiveAnimation = null,
                        megaminxActiveMoveQueue = queue
                    )
                }
                return
            }
            megaminxMovesFromSolved = mutableListOf()
            fastSequenceJob = viewModelScope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    MegaminxSolver.solve(current)
                }
                when (res) {
                    is MegaminxSolveResult.Success -> {
                        val finalState = current.applyMoves(res.moves)
                        val queue = MegaminxMoveQueueRequest(
                            id = animIdCounter.getAndIncrement(),
                            startState = current,
                            moves = res.moves,
                            stepDurationsMs = computeFastRampDurations(res.moves.size)
                        )
                        _uiState.update {
                            it.copy(
                                megaminxInitialState = finalState,
                                megaminxDisplayState = finalState,
                                megaminxActiveAnimation = null,
                                megaminxActiveMoveQueue = queue
                            )
                        }
                    }
                    else -> _uiState.update {
                        it.copy(
                            megaminxInitialState = MegaminxState.SOLVED,
                            megaminxDisplayState = MegaminxState.SOLVED,
                            megaminxActiveAnimation = null,
                            megaminxActiveMoveQueue = null
                        )
                    }
                }
            }
            return
        }
        if (_uiState.value.isSkewb) {
            val current = _uiState.value.skewbDisplayState
            _uiState.update {
                it.copy(skewbSolutionMoves = emptyList(), currentStepIndex = 0, lastSolveElapsedMs = null, statusBanner = null, errorBanner = null)
            }
            if (current.isSolved()) {
                skewbMovesFromSolved = mutableListOf()
                _uiState.update { it.copy(skewbInitialState = SkewbState.SOLVED, skewbDisplayState = SkewbState.SOLVED, skewbActiveAnimation = null) }
                return
            }
            val history = skewbMovesFromSolved
            if (history != null && history.isNotEmpty() && history.size <= 80) {
                val rewind = history.asReversed().map { it.inverse() }
                skewbMovesFromSolved = mutableListOf()
                val finalState = current.applyMoves(rewind)
                val queue = SkewbMoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = current,
                    moves = rewind,
                    stepDurationsMs = computeFastRampDurations(rewind.size)
                )
                _uiState.update {
                    it.copy(skewbInitialState = finalState, skewbDisplayState = finalState, skewbActiveAnimation = null, skewbActiveMoveQueue = queue)
                }
                return
            }
            skewbMovesFromSolved = mutableListOf()
            fastSequenceJob = viewModelScope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    SkewbSolver.solve(current)
                }
                when (res) {
                    is SkewbSolver.SkewbSolveResult.Success -> {
                        val finalState = current.applyMoves(res.moves)
                        val queue = SkewbMoveQueueRequest(
                            id = animIdCounter.getAndIncrement(),
                            startState = current,
                            moves = res.moves,
                            stepDurationsMs = computeFastRampDurations(res.moves.size)
                        )
                        _uiState.update {
                            it.copy(skewbInitialState = finalState, skewbDisplayState = finalState, skewbActiveAnimation = null, skewbActiveMoveQueue = queue)
                        }
                    }
                    else -> _uiState.update {
                        it.copy(skewbInitialState = SkewbState.SOLVED, skewbDisplayState = SkewbState.SOLVED, skewbActiveAnimation = null)
                    }
                }
            }
            return
        }
        if (_uiState.value.isPyraminx) {
            val current = _uiState.value.pyraminxDisplayState
            _uiState.update {
                it.copy(
                    pyraminxSolutionMoves = emptyList(),
                    currentStepIndex = 0,
                    lastSolveElapsedMs = null,
                    statusBanner = null,
                    errorBanner = null
                )
            }
            if (current.isSolved()) {
                pyraminxMovesFromSolved = mutableListOf()
                _uiState.update {
                    it.copy(
                        pyraminxInitialState = PyraminxState.SOLVED,
                        pyraminxDisplayState = PyraminxState.SOLVED,
                        pyraminxActiveAnimation = null
                    )
                }
                return
            }
            val history = pyraminxMovesFromSolved
            if (history != null && history.isNotEmpty() && history.size <= 80) {
                val rewind = history.asReversed().map { it.inverse() }
                pyraminxMovesFromSolved = mutableListOf()
                val finalState = current.applyMoves(rewind)
                val durations = computeFastRampDurations(rewind.size)
                val queue = PyraminxMoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = current,
                    moves = rewind,
                    stepDurationsMs = durations
                )
                _uiState.update {
                    it.copy(
                        pyraminxInitialState = finalState,
                        pyraminxDisplayState = finalState,
                        pyraminxActiveAnimation = null,
                        pyraminxActiveMoveQueue = queue
                    )
                }
                return
            }
            pyraminxMovesFromSolved = mutableListOf()
            fastSequenceJob = viewModelScope.launch {
                val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    PyraminxSolver.solve(current)
                }
                when (res) {
                    is PyraminxSolver.PyraminxSolveResult.Success -> {
                        val finalState = current.applyMoves(res.moves)
                        val durations = computeFastRampDurations(res.moves.size)
                        val queue = PyraminxMoveQueueRequest(
                            id = animIdCounter.getAndIncrement(),
                            startState = current,
                            moves = res.moves,
                            stepDurationsMs = durations
                        )
                        _uiState.update {
                            it.copy(
                                pyraminxInitialState = finalState,
                                pyraminxDisplayState = finalState,
                                pyraminxActiveAnimation = null,
                                pyraminxActiveMoveQueue = queue
                            )
                        }
                    }
                    else -> _uiState.update {
                        it.copy(
                            pyraminxInitialState = PyraminxState.SOLVED,
                            pyraminxDisplayState = PyraminxState.SOLVED,
                            pyraminxActiveAnimation = null
                        )
                    }
                }
            }
            return
        }
        val size = _uiState.value.cubeSize
        val solvedState = CubeState.solved(size)
        val current = _uiState.value.displayCubeState
        _uiState.update {
            it.copy(
                solutionMoves = emptyList(),
                solutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                statusBanner = null,
                errorBanner = null
            )
        }
        if (current.isSolved()) {
            nxnMovesFromSolved = mutableListOf()
            _uiState.update {
                it.copy(
                    initialCubeState = solvedState,
                    displayCubeState = solvedState,
                    activeAnimation = null
                )
            }
            return
        }
        val history = nxnMovesFromSolved
        if (history != null && history.isNotEmpty() && history.size <= 100) {
            val rewind = history.asReversed().map { it.inverse() }
            nxnMovesFromSolved = mutableListOf()
            runFastMoveSequence(startState = current, moves = rewind)
            return
        }
        nxnMovesFromSolved = mutableListOf()
        fastSequenceJob = viewModelScope.launch {
            val solved = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                CubeSolver.solve(current, _uiState.value.moveMetric)
            }
            when (solved) {
                is SolveResult.Success -> {
                    runFastMoveSequence(startState = current, moves = solved.moves)
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            initialCubeState = solvedState,
                            displayCubeState = solvedState,
                            activeAnimation = null
                        )
                    }
                }
            }
        }
    }

    fun solveCurrentCube() {
        _uiState.update { it.copy(returnScreenAfterSolve = null) }
        if (_uiState.value.isPyraminx) {
            solveGivenPyraminx(_uiState.value.pyraminxDisplayState, fromEdit = false)
            return
        }
        if (_uiState.value.isSkewb) {
            solveGivenSkewb(_uiState.value.skewbDisplayState, fromEdit = false)
            return
        }
        if (_uiState.value.isMegaminx) {
            solveGivenMegaminx(_uiState.value.megaminxDisplayState, fromEdit = false)
            return
        }
        if (_uiState.value.isSquare1) {
            solveGivenSquare1(_uiState.value.square1DisplayState, fromEdit = false)
            return
        }
        if (_uiState.value.isShapeMod3x3) {
            solveGivenShapeMod(_uiState.value.shapeModDisplayState, fromEdit = false)
            return
        }
        val current = _uiState.value.displayCubeState
        solveGivenState(current, fromEdit = false)
    }

    fun solveEditedShapeMod() {
        solveGivenShapeMod(_uiState.value.shapeModEditState, fromEdit = true)
    }

    private fun solveGivenShapeMod(state: SuperCube3x3State, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        val isMorphix = _uiState.value.isMastermorphix
        _uiState.update {
            it.copy(isSolving = true, errorBanner = null, statusBanner = null, editErrorMessage = null, shapeModActiveMoveQueue = null)
        }
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                if (isMorphix) ShapeModSolver.solveMastermorphix(state) else ShapeModSolver.solveMirrorCube(state)
            }
            when (result) {
                is SolveResult.Success -> {
                    val (fmtMoves, fmtStages) = CubeMove.formatForMetric(result.moves, result.stages, _uiState.value.moveMetric)
                    if (fromEdit) shapeModMovesFromSolved = null
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            shapeModInitialState = state,
                            shapeModDisplayState = state,
                            solutionMoves = fmtMoves,
                            solutionStages = fmtStages,
                            currentStepIndex = 0,
                            lastSolveElapsedMs = result.elapsedMs,
                            shapeModActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.Solved(fmtMoves.size, result.elapsedMs))
                }
                SolveResult.AlreadySolved -> {
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            shapeModInitialState = state,
                            shapeModDisplayState = state,
                            solutionMoves = emptyList(),
                            solutionStages = emptyList(),
                            currentStepIndex = 0,
                            shapeModActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.AlreadySolved)
                }
                is SolveResult.Error -> {
                    val msg = UiMessage.SolverError(result.code, result.message)
                    _uiState.update {
                        it.copy(
                            isSolving = false,
                            errorBanner = if (!fromEdit) msg else null,
                            editErrorMessage = if (fromEdit) msg else null
                        )
                    }
                }
            }
        }
    }

    fun solveEditedSquare1() {
        val st = _uiState.value
        val topSum = st.square1EditTopPieces.sumOf { Square1State.PIECES[it].width }
        val botSum = st.square1EditBottomPieces.sumOf { Square1State.PIECES[it].width }
        if (topSum != 12 || botSum != 12 || st.square1EditState.validatePieces() != null) {
            _uiState.update { it.copy(editErrorMessage = UiMessage.SolverError(1, "请先放满顶底各 12 格块")) }
            return
        }
        solveGivenSquare1(st.square1EditState, fromEdit = true)
    }

    private fun solveGivenSquare1(state: Square1State, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update {
            it.copy(isSolving = true, errorBanner = null, statusBanner = null, editErrorMessage = null, square1ActiveMoveQueue = null)
        }
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                Square1Solver.solve(state)
            }
            when (result) {
                is Square1SolveResult.Success -> {
                    if (fromEdit) square1MovesFromSolved = null
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            square1InitialState = state,
                            square1DisplayState = state,
                            square1SolutionMoves = result.moves,
                            square1SolutionStages = result.stages,
                            currentStepIndex = 0,
                            lastSolveElapsedMs = result.elapsedMs,
                            square1ActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            lowConfidenceIndices = emptySet(),
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.Solved(result.moves.size, result.elapsedMs))
                }
                Square1SolveResult.AlreadySolved -> {
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            square1InitialState = state,
                            square1DisplayState = state,
                            square1SolutionMoves = emptyList(),
                            square1SolutionStages = emptyList(),
                            currentStepIndex = 0,
                            square1ActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.AlreadySolved)
                }
                is Square1SolveResult.Error -> {
                    val msg = UiMessage.SolverError(result.code, result.message)
                    _uiState.update {
                        it.copy(
                            isSolving = false,
                            errorBanner = if (!fromEdit) msg else null,
                            editErrorMessage = if (fromEdit) msg else null
                        )
                    }
                }
            }
        }
    }

    fun solveEditedMegaminx() {
        val st = _uiState.value
        if (st.megaminxEditClearedIndices.isNotEmpty()) {
            _uiState.update { it.copy(editErrorMessage = UiMessage.UnfilledEdit(st.megaminxEditClearedIndices.size)) }
            return
        }
        solveGivenMegaminx(st.megaminxEditState, fromEdit = true)
    }

    private fun solveGivenMegaminx(state: MegaminxState, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update {
            it.copy(isSolving = true, errorBanner = null, statusBanner = null, editErrorMessage = null, megaminxActiveMoveQueue = null)
        }
        viewModelScope.launch {
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                MegaminxSolver.solve(state)
            }
            when (result) {
                is MegaminxSolveResult.Success -> {
                    if (fromEdit) megaminxMovesFromSolved = null
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            megaminxInitialState = state,
                            megaminxDisplayState = state,
                            megaminxSolutionMoves = result.moves,
                            megaminxSolutionStages = result.stages,
                            currentStepIndex = 0,
                            lastSolveElapsedMs = result.elapsedMs,
                            megaminxActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            lowConfidenceIndices = emptySet(),
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.Solved(result.moves.size, result.elapsedMs))
                }
                MegaminxSolveResult.AlreadySolved -> {
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            megaminxInitialState = state,
                            megaminxDisplayState = state,
                            megaminxSolutionMoves = emptyList(),
                            megaminxSolutionStages = emptyList(),
                            currentStepIndex = 0,
                            megaminxActiveAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.AlreadySolved)
                }
                is MegaminxSolveResult.Error -> {
                    val msg = UiMessage.SolverError(result.code, result.message)
                    _uiState.update {
                        it.copy(
                            isSolving = false,
                            errorBanner = if (!fromEdit) msg else null,
                            editErrorMessage = if (fromEdit) msg else null
                        )
                    }
                }
            }
        }
    }

    fun solveEditedSkewb() {
        val st = _uiState.value
        if (st.skewbEditClearedIndices.isNotEmpty()) {
            _uiState.update { it.copy(editErrorMessage = UiMessage.UnfilledEdit(st.skewbEditClearedIndices.size)) }
            return
        }
        solveGivenSkewb(st.skewbEditState, fromEdit = true)
    }

    private fun solveGivenSkewb(state: SkewbState, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update { it.copy(isSolving = true, errorBanner = null, statusBanner = null, editErrorMessage = null, skewbActiveMoveQueue = null) }
        when (val result = SkewbSolver.solve(state)) {
            is SkewbSolver.SkewbSolveResult.Success -> {
                if (fromEdit) skewbMovesFromSolved = null
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.SOLVE,
                        skewbInitialState = state,
                        skewbDisplayState = state,
                        skewbSolutionMoves = result.moves,
                        currentStepIndex = 0,
                        lastSolveElapsedMs = result.elapsedMs,
                        skewbActiveAnimation = null,
                        isSolving = false,
                        errorBanner = null,
                        editErrorMessage = null,
                        scanSummaryMessage = null,
                        lowConfidenceIndices = emptySet(),
                        fromCameraScan = false
                    )
                }
                showTimedStatusBanner(UiMessage.Solved(result.moves.size, result.elapsedMs))
            }
            SkewbSolver.SkewbSolveResult.AlreadySolved -> {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.SOLVE,
                        skewbInitialState = state,
                        skewbDisplayState = state,
                        skewbSolutionMoves = emptyList(),
                        currentStepIndex = 0,
                        skewbActiveAnimation = null,
                        isSolving = false,
                        errorBanner = null,
                        editErrorMessage = null,
                        scanSummaryMessage = null,
                        fromCameraScan = false
                    )
                }
                showTimedStatusBanner(UiMessage.AlreadySolved)
            }
            is SkewbSolver.SkewbSolveResult.Error -> {
                val msg = UiMessage.SolverError(result.code, result.message)
                _uiState.update {
                    it.copy(
                        isSolving = false,
                        errorBanner = if (!fromEdit) msg else null,
                        editErrorMessage = if (fromEdit) msg else null
                    )
                }
            }
        }
    }

    fun solveEditedPyraminx() {
        val st = _uiState.value
        if (st.pyraminxEditClearedIndices.isNotEmpty()) {
            _uiState.update {
                it.copy(editErrorMessage = UiMessage.UnfilledEdit(st.pyraminxEditClearedIndices.size))
            }
            return
        }
        solveGivenPyraminx(st.pyraminxEditState, fromEdit = true)
    }

    private fun solveGivenPyraminx(state: PyraminxState, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        _uiState.update {
            it.copy(isSolving = true, errorBanner = null, statusBanner = null, editErrorMessage = null, pyraminxActiveMoveQueue = null)
        }
        when (val result = PyraminxSolver.solve(state)) {
            is PyraminxSolver.PyraminxSolveResult.Success -> {
                if (fromEdit) pyraminxMovesFromSolved = null
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.SOLVE,
                        pyraminxInitialState = state,
                        pyraminxDisplayState = state,
                        pyraminxSolutionMoves = result.moves,
                        currentStepIndex = 0,
                        lastSolveElapsedMs = result.elapsedMs,
                        pyraminxActiveAnimation = null,
                        isSolving = false,
                        errorBanner = null,
                        editErrorMessage = null,
                        scanSummaryMessage = null,
                        lowConfidenceIndices = emptySet(),
                        fromCameraScan = false
                    )
                }
                showTimedStatusBanner(UiMessage.Solved(result.moves.size, result.elapsedMs))
            }
            PyraminxSolver.PyraminxSolveResult.AlreadySolved -> {
                _uiState.update {
                    it.copy(
                        currentScreen = AppScreen.SOLVE,
                        pyraminxInitialState = state,
                        pyraminxDisplayState = state,
                        pyraminxSolutionMoves = emptyList(),
                        currentStepIndex = 0,
                        pyraminxActiveAnimation = null,
                        isSolving = false,
                        errorBanner = null,
                        editErrorMessage = null,
                        scanSummaryMessage = null,
                        fromCameraScan = false
                    )
                }
                showTimedStatusBanner(UiMessage.AlreadySolved)
            }
            is PyraminxSolver.PyraminxSolveResult.Error -> {
                val msg = UiMessage.SolverError(result.code, result.message)
                _uiState.update {
                    it.copy(
                        isSolving = false,
                        errorBanner = if (!fromEdit) msg else null,
                        editErrorMessage = if (fromEdit) msg else null
                    )
                }
            }
        }
    }

    fun solveEditedCube() {
        val st = _uiState.value
        if (st.editClearedIndices.isNotEmpty()) {
            _uiState.update {
                it.copy(editErrorMessage = UiMessage.UnfilledEdit(st.editClearedIndices.size))
            }
            return
        }
        solveGivenState(st.editCubeState, fromEdit = true)
    }

    private fun solveGivenState(cubeState: CubeState, fromEdit: Boolean) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSolving = true,
                    errorBanner = null,
                    statusBanner = null,
                    editErrorMessage = null,
                    activeMoveQueue = null
                )
            }
            when (val result = CubeSolver.solve(cubeState, _uiState.value.moveMetric)) {
                is SolveResult.Success -> {
                    if (fromEdit) nxnMovesFromSolved = null
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            initialCubeState = cubeState,
                            displayCubeState = cubeState,
                            solutionMoves = result.moves,
                            solutionStages = result.stages,
                            currentStepIndex = 0,
                            lastSolveElapsedMs = result.elapsedMs,
                            activeAnimation = null,
                            isSolving = false,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            lowConfidenceIndices = emptySet(),
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.Solved(result.moves.size, result.elapsedMs))
                }
                is SolveResult.AlreadySolved -> {
                    _uiState.update {
                        it.copy(
                            currentScreen = AppScreen.SOLVE,
                            initialCubeState = cubeState,
                            displayCubeState = cubeState,
                            solutionMoves = emptyList(),
                            solutionStages = emptyList(),
                            currentStepIndex = 0,
                            isSolving = false,
                            activeAnimation = null,
                            errorBanner = null,
                            editErrorMessage = null,
                            scanSummaryMessage = null,
                            fromCameraScan = false
                        )
                    }
                    showTimedStatusBanner(UiMessage.AlreadySolved)
                }
                is SolveResult.Error -> {
                    val errMsg = UiMessage.SolverError(result.code, result.message)
                    _uiState.update {
                        it.copy(
                            isSolving = false,
                            errorBanner = if (!fromEdit) errMsg else null,
                            editErrorMessage = if (fromEdit) errMsg else null
                        )
                    }
                }
            }
        }
    }

    fun stepForward(animate: Boolean = true) {
        stopFastSequence()
        cancelBannerTimer()
        val st = _uiState.value
        when {
            st.isPyraminx -> pyraminxMovesFromSolved = null
            st.isSkewb -> skewbMovesFromSolved = null
            st.isMegaminx -> megaminxMovesFromSolved = null
            st.isSquare1 -> square1MovesFromSolved = null
            st.isShapeMod3x3 -> shapeModMovesFromSolved = null
            else -> nxnMovesFromSolved = null
        }
        if (st.isPyraminx) {
            if (st.currentStepIndex >= st.pyraminxSolutionMoves.size) {
                stopPlayback()
                return
            }
            val move = st.pyraminxSolutionMoves[st.currentStepIndex]
            val base = st.pyraminxDisplayState
            val nextState = base.applyMove(move)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            val anim = if (animate) {
                PyraminxMoveAnimationRequest(
                    id = animIdCounter.getAndIncrement(),
                    baseState = base,
                    move = move,
                    durationMs = duration
                )
            } else null
            if (animate && st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    pyraminxDisplayState = nextState,
                    currentStepIndex = it.currentStepIndex + 1,
                    pyraminxActiveAnimation = anim,
                    pyraminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSkewb) {
            if (st.currentStepIndex >= st.skewbSolutionMoves.size) {
                stopPlayback()
                return
            }
            val move = st.skewbSolutionMoves[st.currentStepIndex]
            val base = st.skewbDisplayState
            val nextState = base.applyMove(move)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            val anim = if (animate) {
                SkewbMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = move, durationMs = duration)
            } else null
            if (animate && st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(skewbDisplayState = nextState, currentStepIndex = it.currentStepIndex + 1, skewbActiveAnimation = anim, skewbActiveMoveQueue = null, statusBanner = null)
            }
            return
        }
        if (st.isMegaminx) {
            if (st.currentStepIndex >= st.megaminxSolutionMoves.size) {
                stopPlayback()
                return
            }
            val move = st.megaminxSolutionMoves[st.currentStepIndex]
            val base = st.megaminxDisplayState
            val nextState = base.applyMove(move)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            val anim = if (animate) {
                MegaminxMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = move, durationMs = duration)
            } else null
            if (animate && st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    megaminxDisplayState = nextState,
                    currentStepIndex = it.currentStepIndex + 1,
                    megaminxActiveAnimation = anim,
                    megaminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSquare1) {
            if (st.currentStepIndex >= st.square1SolutionMoves.size) {
                stopPlayback()
                return
            }
            val move = st.square1SolutionMoves[st.currentStepIndex]
            val base = st.square1DisplayState
            val nextState = base.applyMove(move)
            val duration = stepAnimationDuration(isDoubleTurn = move === Square1Move.Slice, st.playbackSpeed)
            val anim = if (animate) {
                Square1MoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = move, durationMs = duration)
            } else null
            if (animate && st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    square1DisplayState = nextState,
                    currentStepIndex = it.currentStepIndex + 1,
                    square1ActiveAnimation = anim,
                    square1ActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isShapeMod3x3) {
            if (st.currentStepIndex >= st.solutionMoves.size) {
                stopPlayback()
                return
            }
            val move = st.solutionMoves[st.currentStepIndex]
            val base = st.shapeModDisplayState
            val nextState = base.applyMove(move)
            val duration = stepAnimationDuration(isDoubleTurn = move.quarterTurns == 2, st.playbackSpeed)
            val anim = if (animate) {
                ShapeModMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = move, durationMs = duration)
            } else null
            if (animate && st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    shapeModDisplayState = nextState,
                    currentStepIndex = it.currentStepIndex + 1,
                    shapeModActiveAnimation = anim,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.currentStepIndex >= st.solutionMoves.size) {
            stopPlayback()
            return
        }
        val move = st.solutionMoves[st.currentStepIndex]
        val base = st.displayCubeState
        val nextState = base.applyMove(move)
        val duration = stepAnimationDuration(isDoubleTurn = move.quarterTurns == 2, st.playbackSpeed)
        val anim = if (animate) {
            MoveAnimationRequest(
                id = animIdCounter.getAndIncrement(),
                baseState = base,
                move = move,
                durationMs = duration
            )
        } else null

        if (animate && st.soundEnabled && st.turnSoundEnabled) {
            soundPlayer.playTurnClick()
        }

        _uiState.update {
            it.copy(
                displayCubeState = nextState,
                currentStepIndex = it.currentStepIndex + 1,
                activeAnimation = anim,
                activeMoveQueue = null,
                statusBanner = null
            )
        }
    }

    fun stepBackward() {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        val st = _uiState.value
        if (st.currentStepIndex <= 0) return
        when {
            st.isPyraminx -> pyraminxMovesFromSolved = null
            st.isSkewb -> skewbMovesFromSolved = null
            st.isMegaminx -> megaminxMovesFromSolved = null
            st.isSquare1 -> square1MovesFromSolved = null
            st.isShapeMod3x3 -> shapeModMovesFromSolved = null
            else -> nxnMovesFromSolved = null
        }
        if (st.isPyraminx) {
            val prevIndex = st.currentStepIndex - 1
            val undo = st.pyraminxSolutionMoves[prevIndex].inverse()
            val base = st.pyraminxDisplayState
            val prevState = base.applyMove(undo)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            if (st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    pyraminxDisplayState = prevState,
                    currentStepIndex = prevIndex,
                    pyraminxActiveAnimation = PyraminxMoveAnimationRequest(
                        id = animIdCounter.getAndIncrement(),
                        baseState = base,
                        move = undo,
                        durationMs = duration
                    ),
                    pyraminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSkewb) {
            val prevIndex = st.currentStepIndex - 1
            val undo = st.skewbSolutionMoves[prevIndex].inverse()
            val base = st.skewbDisplayState
            val prevState = base.applyMove(undo)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            if (st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    skewbDisplayState = prevState,
                    currentStepIndex = prevIndex,
                    skewbActiveAnimation = SkewbMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = undo, durationMs = duration),
                    skewbActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isMegaminx) {
            val prevIndex = st.currentStepIndex - 1
            val undo = st.megaminxSolutionMoves[prevIndex].inverse()
            val base = st.megaminxDisplayState
            val prevState = base.applyMove(undo)
            val duration = stepAnimationDuration(isDoubleTurn = false, st.playbackSpeed)
            if (st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    megaminxDisplayState = prevState,
                    currentStepIndex = prevIndex,
                    megaminxActiveAnimation = MegaminxMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = undo, durationMs = duration),
                    megaminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSquare1) {
            val prevIndex = st.currentStepIndex - 1
            val undo = st.square1SolutionMoves[prevIndex].inverse()
            val base = st.square1DisplayState
            val prevState = base.applyMove(undo)
            val duration = stepAnimationDuration(isDoubleTurn = undo === Square1Move.Slice, st.playbackSpeed)
            if (st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    square1DisplayState = prevState,
                    currentStepIndex = prevIndex,
                    square1ActiveAnimation = Square1MoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = undo, durationMs = duration),
                    square1ActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isShapeMod3x3) {
            val prevIndex = st.currentStepIndex - 1
            val undo = st.solutionMoves[prevIndex].inverse()
            val base = st.shapeModDisplayState
            val prevState = base.applyMove(undo)
            val duration = stepAnimationDuration(isDoubleTurn = undo.quarterTurns == 2, st.playbackSpeed)
            if (st.soundEnabled && st.turnSoundEnabled) soundPlayer.playTurnClick()
            _uiState.update {
                it.copy(
                    shapeModDisplayState = prevState,
                    currentStepIndex = prevIndex,
                    shapeModActiveAnimation = ShapeModMoveAnimationRequest(id = animIdCounter.getAndIncrement(), baseState = base, move = undo, durationMs = duration),
                    shapeModActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        val prevIndex = st.currentStepIndex - 1
        val moveToUndo = st.solutionMoves[prevIndex].inverse()
        val base = st.displayCubeState
        val prevState = base.applyMove(moveToUndo)
        val duration = stepAnimationDuration(isDoubleTurn = moveToUndo.quarterTurns == 2, st.playbackSpeed)

        if (st.soundEnabled && st.turnSoundEnabled) {
            soundPlayer.playTurnClick()
        }

        _uiState.update {
            it.copy(
                displayCubeState = prevState,
                currentStepIndex = prevIndex,
                activeAnimation = MoveAnimationRequest(
                    id = animIdCounter.getAndIncrement(),
                    baseState = base,
                    move = moveToUndo,
                    durationMs = duration
                ),
                activeMoveQueue = null,
                statusBanner = null
            )
        }
    }

    fun jumpToStep(targetIndex: Int) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        val st = _uiState.value
        if (st.isPyraminx) {
            val clamped = targetIndex.coerceIn(0, st.pyraminxSolutionMoves.size)
            val newState = st.pyraminxInitialState.applyMoves(st.pyraminxSolutionMoves.subList(0, clamped))
            pyraminxMovesFromSolved = if (newState.isSolved()) mutableListOf() else null
            _uiState.update {
                it.copy(
                    pyraminxDisplayState = newState,
                    currentStepIndex = clamped,
                    pyraminxActiveAnimation = null,
                    pyraminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSkewb) {
            val clamped = targetIndex.coerceIn(0, st.skewbSolutionMoves.size)
            val newState = st.skewbInitialState.applyMoves(st.skewbSolutionMoves.subList(0, clamped))
            skewbMovesFromSolved = if (newState.isSolved()) mutableListOf() else null
            _uiState.update {
                it.copy(skewbDisplayState = newState, currentStepIndex = clamped, skewbActiveAnimation = null, skewbActiveMoveQueue = null, statusBanner = null)
            }
            return
        }
        if (st.isMegaminx) {
            val clamped = targetIndex.coerceIn(0, st.megaminxSolutionMoves.size)
            val newState = st.megaminxInitialState.applyMoves(st.megaminxSolutionMoves.subList(0, clamped))
            megaminxMovesFromSolved = if (newState.isSolved()) mutableListOf() else null
            _uiState.update {
                it.copy(
                    megaminxDisplayState = newState,
                    currentStepIndex = clamped,
                    megaminxActiveAnimation = null,
                    megaminxActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isSquare1) {
            val clamped = targetIndex.coerceIn(0, st.square1SolutionMoves.size)
            val newState = st.square1InitialState.applyMoves(st.square1SolutionMoves.subList(0, clamped))
            square1MovesFromSolved = if (newState.isSolved()) mutableListOf() else null
            _uiState.update {
                it.copy(
                    square1DisplayState = newState,
                    currentStepIndex = clamped,
                    square1ActiveAnimation = null,
                    square1ActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        if (st.isShapeMod3x3) {
            val clamped = targetIndex.coerceIn(0, st.solutionMoves.size)
            val newState = st.shapeModInitialState.applyMoves(st.solutionMoves.subList(0, clamped))
            shapeModMovesFromSolved = if (newState == SuperCube3x3State.SOLVED) mutableListOf() else null
            _uiState.update {
                it.copy(
                    shapeModDisplayState = newState,
                    currentStepIndex = clamped,
                    shapeModActiveAnimation = null,
                    shapeModActiveMoveQueue = null,
                    statusBanner = null
                )
            }
            return
        }
        val clamped = targetIndex.coerceIn(0, st.solutionMoves.size)
        val newState = st.initialCubeState.applyMoves(st.solutionMoves.subList(0, clamped))
        nxnMovesFromSolved = if (newState.isSolved()) mutableListOf() else null
        _uiState.update {
            it.copy(
                displayCubeState = newState,
                currentStepIndex = clamped,
                activeAnimation = null,
                activeMoveQueue = null,
                statusBanner = null
            )
        }
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        val st = _uiState.value
        val total = when {
            st.isPyraminx -> st.pyraminxSolutionMoves.size
            st.isSkewb -> st.skewbSolutionMoves.size
            st.isMegaminx -> st.megaminxSolutionMoves.size
            st.isSquare1 -> st.square1SolutionMoves.size
            else -> st.solutionMoves.size
        }
        if (total == 0) return
        if (st.currentStepIndex >= total) {
            jumpToStep(0)
        }
        _uiState.update { it.copy(isPlaying = true) }
        playJob?.cancel()
        playJob = viewModelScope.launch {
            while (true) {
                val cur = _uiState.value
                val curTotal = when {
                    cur.isPyraminx -> cur.pyraminxSolutionMoves.size
                    cur.isSkewb -> cur.skewbSolutionMoves.size
                    cur.isMegaminx -> cur.megaminxSolutionMoves.size
                    cur.isSquare1 -> cur.square1SolutionMoves.size
                    else -> cur.solutionMoves.size
                }
                if (!cur.isPlaying || cur.currentStepIndex >= curTotal) {
                    _uiState.update { it.copy(isPlaying = false) }
                    break
                }
                val isDoubleTurn = when {
                    cur.isPyraminx || cur.isSkewb || cur.isMegaminx -> false
                    cur.isSquare1 -> cur.square1SolutionMoves[cur.currentStepIndex] === Square1Move.Slice
                    else -> cur.solutionMoves[cur.currentStepIndex].quarterTurns == 2
                }
                val duration = stepAnimationDuration(isDoubleTurn, cur.playbackSpeed)
                val pauseMs = cur.stepPauseMs.coerceAtLeast(0L)
                stepForward(animate = true)
                delay(duration + pauseMs)
            }
        }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        if (_uiState.value.isPlaying) {
            _uiState.update { it.copy(isPlaying = false) }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val valid = if (speed in PLAYBACK_SPEEDS) speed else 1.0f
        prefs.savePlaybackSpeed(valid)
        _uiState.update { it.copy(playbackSpeed = valid) }
    }

    fun setStepPauseMs(ms: Long) {
        val valid = if (ms in STEP_PAUSE_OPTIONS) ms else AppPreferences.DEFAULT_STEP_PAUSE_MS
        prefs.saveStepPauseMs(valid)
        _uiState.update { it.copy(stepPauseMs = valid) }
    }

    fun setSoundEnabled(enabled: Boolean) {
        prefs.saveSoundEnabled(enabled)
        _uiState.update { it.copy(soundEnabled = enabled) }
    }

    fun setTurnSoundEnabled(enabled: Boolean) {
        prefs.saveTurnSoundEnabled(enabled)
        _uiState.update { it.copy(turnSoundEnabled = enabled) }
    }

    fun setManualCaptureSoundEnabled(enabled: Boolean) {
        prefs.saveManualCaptureSoundEnabled(enabled)
        _uiState.update { it.copy(manualCaptureSoundEnabled = enabled) }
    }

    fun setAutoCaptureSoundEnabled(enabled: Boolean) {
        prefs.saveAutoCaptureSoundEnabled(enabled)
        _uiState.update { it.copy(autoCaptureSoundEnabled = enabled) }
    }

    fun setHapticEnabled(enabled: Boolean) {
        prefs.saveHapticEnabled(enabled)
        _uiState.update { it.copy(hapticEnabled = enabled) }
    }

    fun setUiHapticEnabled(enabled: Boolean) {
        prefs.saveUiHapticEnabled(enabled)
        _uiState.update { it.copy(uiHapticEnabled = enabled) }
    }

    fun setManualCaptureHapticEnabled(enabled: Boolean) {
        prefs.saveManualCaptureHapticEnabled(enabled)
        _uiState.update { it.copy(manualCaptureHapticEnabled = enabled) }
    }

    fun setAutoCaptureHapticEnabled(enabled: Boolean) {
        prefs.saveAutoCaptureHapticEnabled(enabled)
        _uiState.update { it.copy(autoCaptureHapticEnabled = enabled) }
    }

    fun setMoveMetric(metric: MoveMetric) {
        prefs.saveMoveMetric(metric)
        _uiState.update { st ->
            if (st.solutionMoves.isNotEmpty() && st.currentStepIndex == 0 && !st.isPlaying &&
                (st.puzzleType.isNxN || st.puzzleType.isShapeMod3x3)
            ) {
                val (fmtMoves, fmtStages) = CubeMove.formatForMetric(st.solutionMoves, st.solutionStages, metric)
                st.copy(moveMetric = metric, solutionMoves = fmtMoves, solutionStages = fmtStages)
            } else {
                st.copy(moveMetric = metric)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.saveThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setLanguage(language: AppLanguage) {
        prefs.saveLanguage(language)
        _uiState.update { it.copy(language = language) }
    }

    fun setScanColorProfile(profile: ScanColorProfile) {
        prefs.saveScanColorProfile(profile)
        _uiState.update { it.copy(scanColorProfile = profile) }
    }

    fun setScanTolerance(tolerance: ScanTolerance) {
        prefs.saveScanTolerance(tolerance)
        _uiState.update { it.copy(scanTolerance = tolerance) }
    }

    fun setTopFacePreference(preference: TopFacePreference) {
        prefs.saveTopFacePreference(preference)
        _uiState.update { it.copy(topFacePreference = preference) }
    }

    fun setTimerActive(active: Boolean) {
        _uiState.update { it.copy(isTimerActive = active) }
    }

    fun setDivingToScan(diving: Boolean) {
        _uiState.update { it.copy(isDivingToScan = diving) }
    }

    fun setModalOverlayOpen(open: Boolean) {
        _uiState.update { it.copy(isModalOverlayOpen = open) }
    }

    fun selectPatternsPuzzle(type: PuzzleType) {
        prefs.savePatternsPuzzleType(type)
        _uiState.update { it.copy(patternsPuzzleType = type) }
    }

    fun selectLearnPuzzle(type: PuzzleType) {
        prefs.saveLearnPuzzleType(type)
        _uiState.update { it.copy(learnPuzzleType = type) }
    }

    // ---- WCA Timer actions ----

    fun selectTimerPuzzle(type: PuzzleType) {
        prefs.saveTimerPuzzleType(type)
        val records = timerRepo.loadRecords(type)
        _uiState.update {
            it.copy(
                timerPuzzleType = type,
                timerScramble = "",
                timerRecords = records,
                timerStats = TimerStatsCalculator.compute(records)
            )
        }
    }

    fun regenerateTimerScramble() {
        val type = _uiState.value.timerPuzzleType
        _uiState.update { it.copy(timerScramble = WcaScrambleGenerator.generate(type)) }
    }

    fun recordTimerSolve(timeMs: Long) {
        val st = _uiState.value
        val record = SolveRecord(
            id = System.currentTimeMillis() + animIdCounter.getAndIncrement(),
            puzzleType = st.timerPuzzleType,
            timeMs = timeMs.coerceAtLeast(10L),
            penalty = TimerPenalty.NONE,
            scramble = st.timerScramble,
            timestampMs = System.currentTimeMillis()
        )
        val updated = timerRepo.addRecord(record)
        _uiState.update {
            it.copy(
                timerRecords = updated,
                timerStats = TimerStatsCalculator.compute(updated),
                timerScramble = ""
            )
        }
    }

    fun toggleTimerRecordPenalty(recordId: Long, target: TimerPenalty) {
        val st = _uiState.value
        val current = st.timerRecords.firstOrNull { it.id == recordId } ?: return
        val next = if (current.penalty == target) TimerPenalty.NONE else target
        val updated = timerRepo.updatePenalty(st.timerPuzzleType, recordId, next)
        _uiState.update {
            it.copy(
                timerRecords = updated,
                timerStats = TimerStatsCalculator.compute(updated)
            )
        }
    }

    fun deleteTimerRecord(recordId: Long) {
        val type = _uiState.value.timerPuzzleType
        val updated = timerRepo.deleteRecord(type, recordId)
        _uiState.update {
            it.copy(
                timerRecords = updated,
                timerStats = TimerStatsCalculator.compute(updated)
            )
        }
    }

    fun clearTimerRecords() {
        val type = _uiState.value.timerPuzzleType
        timerRepo.clearRecords(type)
        _uiState.update {
            it.copy(
                timerRecords = emptyList(),
                timerStats = TimerStatsCalculator.compute(emptyList())
            )
        }
    }

    // ---- Patterns & Tutorial/CFOP 3D Launch actions ----

    fun launchPuzzlePatternBuild(pattern: PuzzlePattern) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        resetAllMoveHistories()
        returnPatternId = pattern.id
        returnPatternPuzzle = pattern.puzzleType
        val type = pattern.puzzleType
        prefs.savePuzzleType(type)
        val size = if (type.isNxN) type.cubeSize else 3
        val solvedNxN = CubeState.solved(size)
        val metric = _uiState.value.moveMetric
        val loadedCubeMoves = if (metric == MoveMetric.HTM) pattern.cubeMoves else pattern.quarterMoves
        val loadedCount = when {
            type.isNxN || type.isShapeMod3x3 -> loadedCubeMoves.size
            else -> pattern.moveCount
        }
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.SOLVE,
                puzzleType = type,
                cubeSize = size,
                initialCubeState = solvedNxN,
                displayCubeState = solvedNxN,
                editCubeState = solvedNxN,
                shapeModInitialState = SuperCube3x3State.SOLVED,
                shapeModDisplayState = SuperCube3x3State.SOLVED,
                pyraminxInitialState = PyraminxState.SOLVED,
                pyraminxDisplayState = PyraminxState.SOLVED,
                skewbInitialState = SkewbState.SOLVED,
                skewbDisplayState = SkewbState.SOLVED,
                megaminxInitialState = MegaminxState.SOLVED,
                megaminxDisplayState = MegaminxState.SOLVED,
                square1InitialState = Square1State.SOLVED,
                square1DisplayState = Square1State.SOLVED,
                solutionMoves = if (type.isNxN || type.isShapeMod3x3) loadedCubeMoves else emptyList(),
                solutionStages = emptyList(),
                pyraminxSolutionMoves = if (type == PuzzleType.PYRAMINX) pattern.pyraminxMoves else emptyList(),
                skewbSolutionMoves = if (type == PuzzleType.SKEWB) pattern.skewbMoves else emptyList(),
                megaminxSolutionMoves = if (type == PuzzleType.MEGAMINX) pattern.megaminxMoves else emptyList(),
                megaminxSolutionStages = emptyList(),
                square1SolutionMoves = if (type == PuzzleType.SQUARE_1) pattern.square1Moves else emptyList(),
                square1SolutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                isSolving = false,
                activeAnimation = null,
                activeMoveQueue = null,
                pyraminxActiveAnimation = null,
                pyraminxActiveMoveQueue = null,
                skewbActiveAnimation = null,
                skewbActiveMoveQueue = null,
                megaminxActiveAnimation = null,
                megaminxActiveMoveQueue = null,
                square1ActiveAnimation = null,
                square1ActiveMoveQueue = null,
                shapeModActiveAnimation = null,
                shapeModActiveMoveQueue = null,
                errorBanner = null,
                isTimerActive = false,
                isDivingToScan = false,
                cameraResetNonce = it.cameraResetNonce + 1L,
                returnScreenAfterSolve = AppScreen.PATTERNS
            )
        }
        showTimedStatusBanner(UiMessage.PatternLoaded(pattern.id, loadedCount))
    }

    fun launchPuzzlePatternPreview(pattern: PuzzlePattern) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        resetAllMoveHistories()
        returnPatternId = pattern.id
        returnPatternPuzzle = pattern.puzzleType
        val type = pattern.puzzleType
        prefs.savePuzzleType(type)
        val size = if (type.isNxN) type.cubeSize else 3
        val solvedNxN = CubeState.solved(size)

        val baseState = _uiState.value.copy(
            currentScreen = AppScreen.SOLVE,
            puzzleType = type,
            cubeSize = size,
            initialCubeState = solvedNxN,
            displayCubeState = solvedNxN,
            editCubeState = solvedNxN,
            shapeModInitialState = SuperCube3x3State.SOLVED,
            shapeModDisplayState = SuperCube3x3State.SOLVED,
            pyraminxInitialState = PyraminxState.SOLVED,
            pyraminxDisplayState = PyraminxState.SOLVED,
            skewbInitialState = SkewbState.SOLVED,
            skewbDisplayState = SkewbState.SOLVED,
            megaminxInitialState = MegaminxState.SOLVED,
            megaminxDisplayState = MegaminxState.SOLVED,
            square1InitialState = Square1State.SOLVED,
            square1DisplayState = Square1State.SOLVED,
            solutionMoves = emptyList(),
            solutionStages = emptyList(),
            pyraminxSolutionMoves = emptyList(),
            skewbSolutionMoves = emptyList(),
            megaminxSolutionMoves = emptyList(),
            megaminxSolutionStages = emptyList(),
            square1SolutionMoves = emptyList(),
            square1SolutionStages = emptyList(),
            currentStepIndex = 0,
            lastSolveElapsedMs = null,
            isSolving = false,
            activeAnimation = null,
            activeMoveQueue = null,
            pyraminxActiveAnimation = null,
            pyraminxActiveMoveQueue = null,
            skewbActiveAnimation = null,
            skewbActiveMoveQueue = null,
            megaminxActiveAnimation = null,
            megaminxActiveMoveQueue = null,
            square1ActiveAnimation = null,
            square1ActiveMoveQueue = null,
            shapeModActiveAnimation = null,
            shapeModActiveMoveQueue = null,
            errorBanner = null,
            statusBanner = null,
            isTimerActive = false,
            isDivingToScan = false,
            cameraResetNonce = _uiState.value.cameraResetNonce + 1L,
            returnScreenAfterSolve = AppScreen.PATTERNS
        )

        when {
            type.isShapeMod3x3 -> {
                val qMoves = pattern.quarterMoves
                shapeModMovesFromSolved = qMoves.toMutableList()
                val finalState = SuperCube3x3State.SOLVED.applyMoves(qMoves)
                val queue = ShapeModMoveQueueRequest(
                    id = animIdCounter.getAndIncrement(),
                    startState = SuperCube3x3State.SOLVED,
                    moves = qMoves,
                    stepDurationsMs = computeFastRampDurations(qMoves.size) { qMoves[it].quarterTurns == 2 }
                )
                pendingQueueBanner = UiMessage.PatternLoaded(pattern.id, qMoves.size)
                _uiState.value = baseState.copy(
                    shapeModInitialState = finalState,
                    shapeModDisplayState = finalState,
                    shapeModActiveMoveQueue = queue
                )
            }
            type == PuzzleType.PYRAMINX -> {
                val moves = pattern.pyraminxMoves
                pyraminxMovesFromSolved = moves.toMutableList()
                val finalState = PyraminxState.SOLVED.applyMoves(moves)
                val durs = computeFastRampDurations(moves.size)
                val queue = PyraminxMoveQueueRequest(animIdCounter.getAndIncrement(), PyraminxState.SOLVED, moves, durs)
                pendingQueueBanner = UiMessage.PatternLoaded(pattern.id, moves.size)
                _uiState.value = baseState.copy(
                    pyraminxInitialState = finalState,
                    pyraminxDisplayState = finalState,
                    pyraminxActiveMoveQueue = queue
                )
            }
            type == PuzzleType.SKEWB -> {
                val moves = pattern.skewbMoves
                skewbMovesFromSolved = moves.toMutableList()
                val finalState = SkewbState.SOLVED.applyMoves(moves)
                val durs = computeFastRampDurations(moves.size)
                val queue = SkewbMoveQueueRequest(animIdCounter.getAndIncrement(), SkewbState.SOLVED, moves, durs)
                pendingQueueBanner = UiMessage.PatternLoaded(pattern.id, moves.size)
                _uiState.value = baseState.copy(
                    skewbInitialState = finalState,
                    skewbDisplayState = finalState,
                    skewbActiveMoveQueue = queue
                )
            }
            type == PuzzleType.MEGAMINX -> {
                val moves = pattern.megaminxMoves
                megaminxMovesFromSolved = moves.toMutableList()
                val finalState = MegaminxState.SOLVED.applyMoves(moves)
                val durs = computeFastRampDurations(moves.size)
                val queue = MegaminxMoveQueueRequest(animIdCounter.getAndIncrement(), MegaminxState.SOLVED, moves, durs)
                pendingQueueBanner = UiMessage.PatternLoaded(pattern.id, moves.size)
                _uiState.value = baseState.copy(
                    megaminxInitialState = finalState,
                    megaminxDisplayState = finalState,
                    megaminxActiveMoveQueue = queue
                )
            }
            type == PuzzleType.SQUARE_1 -> {
                val moves = pattern.square1Moves
                square1MovesFromSolved = moves.toMutableList()
                val finalState = Square1State.SOLVED.applyMoves(moves)
                val queue = Square1MoveQueueRequest(
                    animIdCounter.getAndIncrement(),
                    Square1State.SOLVED,
                    moves,
                    computeFastRampDurations(moves.size) { moves[it] === Square1Move.Slice }
                )
                pendingQueueBanner = UiMessage.PatternLoaded(pattern.id, moves.size)
                _uiState.value = baseState.copy(
                    square1InitialState = finalState,
                    square1DisplayState = finalState,
                    square1ActiveMoveQueue = queue
                )
            }
            else -> {
                val qMoves = pattern.quarterMoves
                nxnMovesFromSolved = qMoves.toMutableList()
                _uiState.value = baseState
                runFastMoveSequence(
                    startState = solvedNxN,
                    moves = qMoves,
                    bannerOnComplete = UiMessage.PatternLoaded(pattern.id, qMoves.size)
                )
            }
        }
    }

    fun launchPuzzleAlgorithmDemo(
        entry: PuzzleAlgorithmEntry,
        sourceTab: Int = 0,
        sourceCfopFilter: AlgorithmCategory? = null
    ) {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        resetAllMoveHistories()
        returnAlgId = entry.id
        returnAlgPuzzle = entry.puzzleType
        returnAlgTab = sourceTab
        returnAlgCfopFilter = sourceCfopFilter
        val type = entry.puzzleType
        prefs.savePuzzleType(type)
        val size = if (type.isNxN) type.cubeSize else 3
        val nxnSetup = if (type.isNxN) entry.nxnSetupState else CubeState.solved(size)
        val smSetup = if (type.isShapeMod3x3) entry.shapeModSetupState else SuperCube3x3State.SOLVED
        val pyraSetup = if (type == PuzzleType.PYRAMINX) entry.pyraminxSetupState else PyraminxState.SOLVED
        val skewbSetup = if (type == PuzzleType.SKEWB) entry.skewbSetupState else SkewbState.SOLVED
        val megaSetup = if (type == PuzzleType.MEGAMINX) entry.megaminxSetupState else MegaminxState.SOLVED
        val sq1Setup = if (type == PuzzleType.SQUARE_1) entry.square1SetupState else Square1State.SOLVED
        when {
            type.isNxN -> nxnMovesFromSolved = null
            type.isShapeMod3x3 -> shapeModMovesFromSolved = null
            type == PuzzleType.PYRAMINX -> pyraminxMovesFromSolved = null
            type == PuzzleType.SKEWB -> skewbMovesFromSolved = null
            type == PuzzleType.MEGAMINX -> megaminxMovesFromSolved = null
            type == PuzzleType.SQUARE_1 -> square1MovesFromSolved = null
        }
        _uiState.update {
            it.copy(
                currentScreen = AppScreen.SOLVE,
                puzzleType = type,
                cubeSize = size,
                initialCubeState = nxnSetup,
                displayCubeState = nxnSetup,
                editCubeState = nxnSetup,
                shapeModInitialState = smSetup,
                shapeModDisplayState = smSetup,
                pyraminxInitialState = pyraSetup,
                pyraminxDisplayState = pyraSetup,
                skewbInitialState = skewbSetup,
                skewbDisplayState = skewbSetup,
                megaminxInitialState = megaSetup,
                megaminxDisplayState = megaSetup,
                square1InitialState = sq1Setup,
                square1DisplayState = sq1Setup,
                solutionMoves = if (type.isNxN || type.isShapeMod3x3) {
                    if (_uiState.value.moveMetric == MoveMetric.HTM) entry.cubeMoves else entry.quarterMoves
                } else emptyList(),
                solutionStages = emptyList(),
                pyraminxSolutionMoves = if (type == PuzzleType.PYRAMINX) entry.pyraminxMoves else emptyList(),
                skewbSolutionMoves = if (type == PuzzleType.SKEWB) entry.skewbMoves else emptyList(),
                megaminxSolutionMoves = if (type == PuzzleType.MEGAMINX) entry.megaminxMoves else emptyList(),
                megaminxSolutionStages = emptyList(),
                square1SolutionMoves = if (type == PuzzleType.SQUARE_1) entry.square1Moves else emptyList(),
                square1SolutionStages = emptyList(),
                currentStepIndex = 0,
                lastSolveElapsedMs = null,
                isSolving = false,
                activeAnimation = null,
                activeMoveQueue = null,
                pyraminxActiveAnimation = null,
                pyraminxActiveMoveQueue = null,
                skewbActiveAnimation = null,
                skewbActiveMoveQueue = null,
                megaminxActiveAnimation = null,
                megaminxActiveMoveQueue = null,
                square1ActiveAnimation = null,
                square1ActiveMoveQueue = null,
                shapeModActiveAnimation = null,
                shapeModActiveMoveQueue = null,
                errorBanner = null,
                isTimerActive = false,
                isDivingToScan = false,
                returnScreenAfterSolve = AppScreen.LEARN
            )
        }
        showTimedStatusBanner(UiMessage.AlgLoaded(entry.id))
    }

    fun playCaptureSound(isAuto: Boolean) {
        val st = _uiState.value
        if (!st.soundEnabled) return
        val allowed = if (isAuto) st.autoCaptureSoundEnabled else st.manualCaptureSoundEnabled
        if (allowed) {
            soundPlayer.playCaptureTick()
        }
    }

    fun toggleHandTwist() {
        _uiState.update { it.copy(handTwistEnabled = !it.handTwistEnabled) }
    }

    fun onHandTwistCommitted(commit: HandTwistCommit) {
        val st = _uiState.value
        if (st.soundEnabled && st.turnSoundEnabled) {
            soundPlayer.playTurnClick()
        }
        when (commit) {
            is HandTwistCommit.NxN -> {
                val next = st.displayCubeState.applyMoves(commit.moves)
                if (next.isSolved()) {
                    nxnMovesFromSolved = mutableListOf()
                } else {
                    nxnMovesFromSolved?.addAll(commit.moves)
                }
                _uiState.update {
                    it.copy(
                        displayCubeState = next,
                        initialCubeState = next,
                        solutionMoves = emptyList(),
                        solutionStages = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
            is HandTwistCommit.ShapeMod -> {
                val next = st.shapeModDisplayState.applyMoves(commit.moves)
                if (next == SuperCube3x3State.SOLVED) {
                    shapeModMovesFromSolved = mutableListOf()
                } else {
                    shapeModMovesFromSolved?.addAll(commit.moves)
                }
                _uiState.update {
                    it.copy(
                        shapeModDisplayState = next,
                        shapeModInitialState = next,
                        solutionMoves = emptyList(),
                        solutionStages = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
            is HandTwistCommit.Pyraminx -> {
                val next = st.pyraminxDisplayState.applyMove(commit.move)
                if (next.isSolved()) {
                    pyraminxMovesFromSolved = mutableListOf()
                } else {
                    pyraminxMovesFromSolved?.add(commit.move)
                }
                _uiState.update {
                    it.copy(
                        pyraminxDisplayState = next,
                        pyraminxInitialState = next,
                        pyraminxSolutionMoves = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
            is HandTwistCommit.Skewb -> {
                val next = st.skewbDisplayState.applyMove(commit.move)
                if (next.isSolved()) {
                    skewbMovesFromSolved = mutableListOf()
                } else {
                    skewbMovesFromSolved?.add(commit.move)
                }
                _uiState.update {
                    it.copy(
                        skewbDisplayState = next,
                        skewbInitialState = next,
                        skewbSolutionMoves = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
            is HandTwistCommit.Megaminx -> {
                val next = st.megaminxDisplayState.applyMove(commit.move)
                if (next.isSolved()) {
                    megaminxMovesFromSolved = mutableListOf()
                } else {
                    megaminxMovesFromSolved?.add(commit.move)
                }
                _uiState.update {
                    it.copy(
                        megaminxDisplayState = next,
                        megaminxInitialState = next,
                        megaminxSolutionMoves = emptyList(),
                        megaminxSolutionStages = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
            is HandTwistCommit.Square1 -> {
                val next = st.square1DisplayState.applyMove(commit.move)
                if (next.isSolved()) {
                    square1MovesFromSolved = mutableListOf()
                } else {
                    square1MovesFromSolved?.add(commit.move)
                }
                _uiState.update {
                    it.copy(
                        square1DisplayState = next,
                        square1InitialState = next,
                        square1SolutionMoves = emptyList(),
                        square1SolutionStages = emptyList(),
                        currentStepIndex = 0,
                        lastSolveElapsedMs = null,
                        statusBanner = null,
                        errorBanner = null,
                        returnScreenAfterSolve = null
                    )
                }
            }
        }
    }

    fun onAnimationFinished(animId: Long) {
        _uiState.update { st ->
            when {
                st.activeAnimation?.id == animId -> st.copy(activeAnimation = null)
                st.pyraminxActiveAnimation?.id == animId -> st.copy(pyraminxActiveAnimation = null)
                st.skewbActiveAnimation?.id == animId -> st.copy(skewbActiveAnimation = null)
                st.megaminxActiveAnimation?.id == animId -> st.copy(megaminxActiveAnimation = null)
                st.square1ActiveAnimation?.id == animId -> st.copy(square1ActiveAnimation = null)
                st.shapeModActiveAnimation?.id == animId -> st.copy(shapeModActiveAnimation = null)
                else -> st
            }
        }
    }

    // ---- 3x3 Shape-mod (Mirror Cube & Mastermorphix) Edit actions ----

    fun applyShapeModEditMove(move: CubeMove) {
        _uiState.update { st ->
            val next = st.shapeModEditState.applyMove(move)
            st.copy(
                shapeModEditState = next,
                shapeModEditHistory = st.shapeModEditHistory + move,
                mirrorThicknessGrid = next.toCubeState().facelets,
                editErrorMessage = null
            )
        }
    }

    fun undoShapeModEditMove() {
        _uiState.update { st ->
            if (st.shapeModEditHistory.isEmpty()) return@update st
            val last = st.shapeModEditHistory.last()
            val prev = st.shapeModEditState.applyMove(last.inverse())
            st.copy(
                shapeModEditState = prev,
                shapeModEditHistory = st.shapeModEditHistory.dropLast(1),
                mirrorThicknessGrid = prev.toCubeState().facelets,
                editErrorMessage = null
            )
        }
    }

    fun placeShapeModEditPiece(targetSlot: Int, chosenPieceId: Int) {
        _uiState.update { st ->
            val next = st.shapeModEditState.placePieceBySwap(targetSlot, chosenPieceId)
            st.copy(
                shapeModEditState = next,
                shapeModEditHistory = emptyList(),
                mirrorThicknessGrid = next.toCubeState().facelets,
                editErrorMessage = null
            )
        }
    }

    fun cycleShapeModEditSlotOrientation(slot: Int) {
        _uiState.update { st ->
            val next = st.shapeModEditState.cycleSlotOrientation(slot)
            st.copy(
                shapeModEditState = next,
                shapeModEditHistory = emptyList(),
                mirrorThicknessGrid = next.toCubeState().facelets,
                editErrorMessage = null
            )
        }
    }

    fun paintMirrorEditSticker(index: Int, color: CubeColor?) {
        if (index !in 0..53 || index % 9 == 4) return
        _uiState.update { st ->
            val nextGrid = st.mirrorThicknessGrid.toMutableList()
            nextGrid[index] = color
            val rebuilt = if (nextGrid.all { it != null }) {
                val filled = nextGrid.filterNotNull()
                SuperCube3x3State.fromCubeState(CubeState(filled, size = 3))
            } else {
                null
            }
            if (rebuilt != null) {
                st.copy(
                    mirrorThicknessGrid = nextGrid,
                    shapeModEditState = rebuilt,
                    shapeModEditHistory = emptyList(),
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    mirrorThicknessGrid = nextGrid,
                    editErrorMessage = null
                )
            }
        }
    }

    fun clearMirrorThicknessGrid() {
        _uiState.update { st ->
            val cleared = List<CubeColor?>(54) { idx ->
                if (idx % 9 == 4) CubeFace.entries[idx / 9].defaultCenter else null
            }
            st.copy(
                mirrorThicknessGrid = cleared,
                editErrorMessage = null
            )
        }
    }

    fun solveEditedMirrorGrid() {
        val grid = _uiState.value.mirrorThicknessGrid
        val nullCount = grid.count { it == null }
        if (nullCount > 0) {
            _uiState.update { it.copy(editErrorMessage = UiMessage.UnfilledEdit(nullCount)) }
            return
        }
        val filled = grid.filterNotNull()
        val counts = CubeColor.entries.associateWith { c -> filled.count { it == c } }
        if (counts.values.any { it != 9 }) {
            _uiState.update {
                it.copy(editErrorMessage = UiMessage.SolverError(1, "每种厚度格需恰好 9 个，请检查分布"))
            }
            return
        }
        val rebuilt = SuperCube3x3State.fromCubeState(CubeState(filled, size = 3))
        if (rebuilt == null) {
            _uiState.update {
                it.copy(editErrorMessage = UiMessage.SolverError(1, "当前厚度组合无法拼成合法三阶块，请继续调整"))
            }
            return
        }
        _uiState.update {
            it.copy(
                shapeModEditState = rebuilt,
                shapeModEditHistory = emptyList(),
                mirrorThicknessGrid = filled,
                editErrorMessage = null
            )
        }
        solveGivenShapeMod(rebuilt, fromEdit = true)
    }

    fun rotateMastermorphixEditCenter(face: CubeFace) {
        _uiState.update { st ->
            val cur = st.shapeModEditState
            val spins = cur.centerSpins()
            spins[face.ordinal] = (spins[face.ordinal] + 1) % 4
            val rebuilt = SuperCube3x3State.fromCubeState(cur.toCubeState(), spins) ?: return@update st
            st.copy(shapeModEditState = rebuilt, editErrorMessage = null)
        }
    }

    fun resetShapeModEdit() {
        _uiState.update {
            it.copy(
                shapeModEditState = SuperCube3x3State.SOLVED,
                shapeModEditHistory = emptyList(),
                mirrorThicknessGrid = CubeState.SOLVED.facelets,
                editErrorMessage = null
            )
        }
    }

    // ---- Square-1 Shape+Piece Edit actions ----

    fun setSquare1EditActiveLayer(isTop: Boolean) {
        _uiState.update { it.copy(square1EditActiveLayerTop = isTop) }
    }

    fun appendSquare1EditPiece(pieceId: Int) {
        if (pieceId !in 0..15) return
        _uiState.update { st ->
            if (pieceId in st.square1EditTopPieces || pieceId in st.square1EditBottomPieces) return@update st
            val width = Square1State.PIECES[pieceId].width
            val topUsed = st.square1EditTopPieces.sumOf { Square1State.PIECES[it].width }
            val botUsed = st.square1EditBottomPieces.sumOf { Square1State.PIECES[it].width }
            if (st.square1EditActiveLayerTop && topUsed + width <= 12) {
                val nextTop = st.square1EditTopPieces + pieceId
                val built = Square1State.fromPieceLists(
                    nextTop, st.square1EditBottomPieces, st.square1EditEquatorFlipped,
                    st.square1EditTopOffset, st.square1EditBottomOffset
                )
                st.copy(
                    square1EditTopPieces = nextTop,
                    square1EditState = built ?: st.square1EditState,
                    square1EditHistory = if (built != null) emptyList() else st.square1EditHistory,
                    square1EditActiveLayerTop = if (topUsed + width == 12 && botUsed < 12) false else true,
                    editErrorMessage = null
                )
            } else if (!st.square1EditActiveLayerTop && botUsed + width <= 12) {
                val nextBot = st.square1EditBottomPieces + pieceId
                val built = Square1State.fromPieceLists(
                    st.square1EditTopPieces, nextBot, st.square1EditEquatorFlipped,
                    st.square1EditTopOffset, st.square1EditBottomOffset
                )
                st.copy(
                    square1EditBottomPieces = nextBot,
                    square1EditState = built ?: st.square1EditState,
                    square1EditHistory = if (built != null) emptyList() else st.square1EditHistory,
                    editErrorMessage = null
                )
            } else {
                st
            }
        }
    }

    fun removeSquare1EditPiece(isTop: Boolean, indexInList: Int) {
        _uiState.update { st ->
            if (isTop && indexInList in st.square1EditTopPieces.indices) {
                val next = st.square1EditTopPieces.toMutableList().apply { removeAt(indexInList) }
                st.copy(
                    square1EditTopPieces = next,
                    square1EditTopOffset = if (next.isEmpty()) 0 else st.square1EditTopOffset,
                    square1EditHistory = emptyList(),
                    square1EditActiveLayerTop = true,
                    editErrorMessage = null
                )
            } else if (!isTop && indexInList in st.square1EditBottomPieces.indices) {
                val next = st.square1EditBottomPieces.toMutableList().apply { removeAt(indexInList) }
                st.copy(
                    square1EditBottomPieces = next,
                    square1EditBottomOffset = if (next.isEmpty()) 0 else st.square1EditBottomOffset,
                    square1EditHistory = emptyList(),
                    square1EditActiveLayerTop = false,
                    editErrorMessage = null
                )
            } else {
                st
            }
        }
    }

    fun clearSquare1EditLayer(isTop: Boolean) {
        _uiState.update { st ->
            if (isTop) {
                st.copy(
                    square1EditTopPieces = emptyList(),
                    square1EditTopOffset = 0,
                    square1EditHistory = emptyList(),
                    square1EditActiveLayerTop = true,
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    square1EditBottomPieces = emptyList(),
                    square1EditBottomOffset = 0,
                    square1EditHistory = emptyList(),
                    square1EditActiveLayerTop = false,
                    editErrorMessage = null
                )
            }
        }
    }

    fun rotateSquare1EditLayer(isTop: Boolean, delta: Int) {
        _uiState.update { st ->
            val topSum = st.square1EditTopPieces.sumOf { Square1State.PIECES[it].width }
            val botSum = st.square1EditBottomPieces.sumOf { Square1State.PIECES[it].width }
            if (topSum != 12 || botSum != 12) {
                return@update if (isTop) {
                    st.copy(
                        square1EditTopOffset = ((st.square1EditTopOffset - delta) % 12 + 12) % 12,
                        editErrorMessage = null
                    )
                } else {
                    st.copy(
                        square1EditBottomOffset = ((st.square1EditBottomOffset + delta) % 12 + 12) % 12,
                        editErrorMessage = null
                    )
                }
            }
            val mv = if (isTop) Square1Move.Turn(Square1Move.normalizeTurn(delta), 0)
            else Square1Move.Turn(0, Square1Move.normalizeTurn(delta))
            val next = st.square1EditState.applyMove(mv)
            val tPairs = next.layerPieces(isTop = true)
            val bPairs = next.layerPieces(isTop = false)
            st.copy(
                square1EditState = next,
                square1EditHistory = st.square1EditHistory + mv,
                square1EditTopPieces = tPairs.map { it.first },
                square1EditBottomPieces = bPairs.map { it.first },
                square1EditTopOffset = tPairs.firstOrNull()?.second ?: 0,
                square1EditBottomOffset = bPairs.firstOrNull()?.second ?: 0,
                editErrorMessage = null
            )
        }
    }

    fun sliceSquare1Edit() {
        _uiState.update { st ->
            val topSum = st.square1EditTopPieces.sumOf { Square1State.PIECES[it].width }
            val botSum = st.square1EditBottomPieces.sumOf { Square1State.PIECES[it].width }
            if (topSum != 12 || botSum != 12) return@update st
            if (!st.square1EditState.canSlice()) return@update st
            val next = st.square1EditState.applySlice()
            val tPairs = next.layerPieces(isTop = true)
            val bPairs = next.layerPieces(isTop = false)
            st.copy(
                square1EditState = next,
                square1EditHistory = st.square1EditHistory + Square1Move.Slice,
                square1EditTopPieces = tPairs.map { it.first },
                square1EditBottomPieces = bPairs.map { it.first },
                square1EditTopOffset = tPairs.firstOrNull()?.second ?: 0,
                square1EditBottomOffset = bPairs.firstOrNull()?.second ?: 0,
                square1EditEquatorFlipped = next.equatorFlipped,
                editErrorMessage = null
            )
        }
    }

    fun undoSquare1EditMove() {
        _uiState.update { st ->
            if (st.square1EditHistory.isEmpty()) return@update st
            val last = st.square1EditHistory.last()
            val prev = st.square1EditState.applyMove(last.inverse())
            val tPairs = prev.layerPieces(isTop = true)
            val bPairs = prev.layerPieces(isTop = false)
            st.copy(
                square1EditState = prev,
                square1EditHistory = st.square1EditHistory.dropLast(1),
                square1EditTopPieces = tPairs.map { it.first },
                square1EditBottomPieces = bPairs.map { it.first },
                square1EditTopOffset = tPairs.firstOrNull()?.second ?: 0,
                square1EditBottomOffset = bPairs.firstOrNull()?.second ?: 0,
                square1EditEquatorFlipped = prev.equatorFlipped,
                editErrorMessage = null
            )
        }
    }

    fun toggleSquare1EditEquator() {
        _uiState.update { st ->
            val cur = st.square1EditState
            val flipped = !cur.equatorFlipped
            st.copy(
                square1EditState = Square1State(cur.u.copyOf(), cur.d.copyOf(), flipped),
                square1EditEquatorFlipped = flipped,
                editErrorMessage = null
            )
        }
    }

    fun clearSquare1Edit() {
        _uiState.update {
            it.copy(
                square1EditHistory = emptyList(),
                square1EditTopPieces = emptyList(),
                square1EditBottomPieces = emptyList(),
                square1EditTopOffset = 0,
                square1EditBottomOffset = 0,
                square1EditEquatorFlipped = false,
                square1EditActiveLayerTop = true,
                editErrorMessage = null
            )
        }
    }

    fun resetSquare1Edit() {
        _uiState.update {
            it.copy(
                square1EditState = Square1State.SOLVED,
                square1EditHistory = emptyList(),
                square1EditTopPieces = Square1State.SOLVED.layerPieces(isTop = true).map { p -> p.first },
                square1EditBottomPieces = Square1State.SOLVED.layerPieces(isTop = false).map { p -> p.first },
                square1EditTopOffset = 0,
                square1EditBottomOffset = 0,
                square1EditEquatorFlipped = false,
                square1EditActiveLayerTop = true,
                editErrorMessage = null
            )
        }
    }

    // ---- Megaminx Edit & Scan actions ----

    fun selectMegaminxBrush(color: MegaminxColor) {
        _uiState.update { it.copy(megaminxSelectedBrush = color, isEraserSelected = false) }
    }

    fun paintMegaminxSticker(index: Int) {
        if (index !in 0 until 132 || index % 11 == 0) return // centers are fixed
        _uiState.update { st ->
            if (st.isEraserSelected) {
                st.copy(
                    megaminxEditClearedIndices = st.megaminxEditClearedIndices + index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    megaminxEditState = st.megaminxEditState.withFacelet(index, st.megaminxSelectedBrush),
                    megaminxEditClearedIndices = st.megaminxEditClearedIndices - index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            }
        }
    }

    fun clearAllMegaminxStickers() {
        val outerIndices = (0 until 132).filter { it % 11 != 0 }.toSet()
        _uiState.update {
            it.copy(
                megaminxEditClearedIndices = outerIndices,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun resetMegaminxEdit() {
        _uiState.update {
            it.copy(
                megaminxEditState = MegaminxState.SOLVED,
                megaminxEditClearedIndices = emptySet(),
                isEraserSelected = false,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun selectMegaminxScanFace(face: MegaminxFace) {
        _uiState.update { it.copy(megaminxActiveScanFace = face) }
    }

    fun captureMegaminxScannedFace(face: MegaminxFace, samples: List<LabColor>, forwardOnly: Boolean = false) {
        if (samples.size != 11) return
        val st = _uiState.value
        val liveProtos = buildMap {
            for ((f, s) in st.megaminxScannedFacesLab) if (s.size == 11) put(f.defaultColor, s[0])
        }
        val preview = ColorClassifier.previewMegaminxFace(samples, liveProtos, st.scanColorProfile)
        val newLab = st.megaminxScannedFacesLab + (face to samples)
        val newPreview = st.megaminxScannedFacePreviews + (face to preview)
        if (newLab.size == 12) {
            val result = ColorClassifier.classifyMegaminx(newLab, st.scanColorProfile, st.scanTolerance)
            val summary = if (result.lowConfidenceIndices.isEmpty()) UiMessage.ScanDoneClean
            else UiMessage.ScanDoneLowConf(result.lowConfidenceIndices.size)
            _uiState.update {
                it.copy(
                    megaminxScannedFacesLab = newLab,
                    megaminxScannedFacePreviews = newPreview,
                    currentScreen = AppScreen.EDIT,
                    megaminxEditState = result.state,
                    megaminxEditClearedIndices = emptySet(),
                    isEraserSelected = false,
                    lowConfidenceIndices = result.lowConfidenceIndices,
                    editErrorMessage = null,
                    fromCameraScan = true,
                    scanSummaryMessage = summary
                )
            }
        } else {
            val order = MegaminxState.SCAN_ORDER
            val curIdx = order.indexOf(face)
            val nextFace = if (forwardOnly) {
                order.drop(curIdx + 1).firstOrNull { !newLab.containsKey(it) } ?: face
            } else {
                order.firstOrNull { !newLab.containsKey(it) } ?: face
            }
            _uiState.update {
                it.copy(megaminxScannedFacesLab = newLab, megaminxScannedFacePreviews = newPreview, megaminxActiveScanFace = nextFace)
            }
        }
    }

    // ---- Skewb Edit & Scan actions ----

    fun selectSkewbBrush(color: CubeColor) {
        _uiState.update { it.copy(skewbSelectedBrush = color, isEraserSelected = false) }
    }

    fun paintSkewbSticker(index: Int) {
        _uiState.update { st ->
            if (st.isEraserSelected) {
                st.copy(
                    skewbEditClearedIndices = st.skewbEditClearedIndices + index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    skewbEditState = st.skewbEditState.withFacelet(index, st.skewbSelectedBrush),
                    skewbEditClearedIndices = st.skewbEditClearedIndices - index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            }
        }
    }

    fun clearAllSkewbStickers() {
        _uiState.update {
            it.copy(
                skewbEditClearedIndices = (0 until 30).toSet(),
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun resetSkewbEdit() {
        _uiState.update {
            it.copy(
                skewbEditState = SkewbState.SOLVED,
                skewbEditClearedIndices = emptySet(),
                isEraserSelected = false,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun selectSkewbScanFace(face: CubeFace) {
        _uiState.update { it.copy(skewbActiveScanFace = face) }
    }

    fun captureSkewbScannedFace(face: CubeFace, samples: List<LabColor>, forwardOnly: Boolean = false) {
        if (samples.size != 5) return
        val st = _uiState.value
        val preview = samples.map { ColorClassifier.classifySingleSticker(it, st.scanColorProfile) }
        val newLab = st.skewbScannedFacesLab + (face to samples)
        val newPreview = st.skewbScannedFacePreviews + (face to preview)
        if (newLab.size == 6) {
            val result = ColorClassifier.classifySkewb(newLab, st.scanColorProfile, st.scanTolerance)
            val summary = if (result.lowConfidenceIndices.isEmpty()) UiMessage.ScanDoneClean
            else UiMessage.ScanDoneLowConf(result.lowConfidenceIndices.size)
            _uiState.update {
                it.copy(
                    skewbScannedFacesLab = newLab,
                    skewbScannedFacePreviews = newPreview,
                    currentScreen = AppScreen.EDIT,
                    skewbEditState = result.state,
                    skewbEditClearedIndices = emptySet(),
                    isEraserSelected = false,
                    lowConfidenceIndices = result.lowConfidenceIndices,
                    editErrorMessage = null,
                    fromCameraScan = true,
                    scanSummaryMessage = summary
                )
            }
        } else {
            val order = SkewbState.SCAN_ORDER
            val curIdx = order.indexOf(face)
            val nextFace = if (forwardOnly) {
                order.drop(curIdx + 1).firstOrNull { !newLab.containsKey(it) } ?: face
            } else {
                order.firstOrNull { !newLab.containsKey(it) } ?: face
            }
            _uiState.update {
                it.copy(skewbScannedFacesLab = newLab, skewbScannedFacePreviews = newPreview, skewbActiveScanFace = nextFace)
            }
        }
    }

    // ---- Pyraminx Edit & Scan actions ----

    fun selectPyraminxBrush(color: PyraminxColor) {
        _uiState.update { it.copy(pyraminxSelectedBrush = color, isEraserSelected = false) }
    }

    fun paintPyraminxSticker(index: Int) {
        _uiState.update { st ->
            if (st.isEraserSelected) {
                st.copy(
                    pyraminxEditClearedIndices = st.pyraminxEditClearedIndices + index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    pyraminxEditState = st.pyraminxEditState.withFacelet(index, st.pyraminxSelectedBrush),
                    pyraminxEditClearedIndices = st.pyraminxEditClearedIndices - index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            }
        }
    }

    fun clearAllPyraminxStickers() {
        _uiState.update {
            it.copy(
                pyraminxEditClearedIndices = (0 until 36).toSet(),
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun resetPyraminxEdit() {
        _uiState.update {
            it.copy(
                pyraminxEditState = PyraminxState.SOLVED,
                pyraminxEditClearedIndices = emptySet(),
                isEraserSelected = false,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun selectPyraminxScanFace(face: PyraminxFace) {
        _uiState.update { it.copy(pyraminxActiveScanFace = face) }
    }

    fun capturePyraminxScannedFace(face: PyraminxFace, samples: List<LabColor>, forwardOnly: Boolean = false) {
        if (samples.size != 9) return
        val st = _uiState.value
        val preview = samples.map { ColorClassifier.classifySinglePyraminxSticker(it, st.scanColorProfile) }
        val newLab = st.pyraminxScannedFacesLab + (face to samples)
        val newPreview = st.pyraminxScannedFacePreviews + (face to preview)
        if (newLab.size == 4) {
            val result = ColorClassifier.classifyPyraminx(newLab, st.scanColorProfile, st.scanTolerance)
            val summary = if (result.lowConfidenceIndices.isEmpty()) {
                UiMessage.ScanDoneClean
            } else {
                UiMessage.ScanDoneLowConf(result.lowConfidenceIndices.size)
            }
            _uiState.update {
                it.copy(
                    pyraminxScannedFacesLab = newLab,
                    pyraminxScannedFacePreviews = newPreview,
                    currentScreen = AppScreen.EDIT,
                    pyraminxEditState = result.state,
                    pyraminxEditClearedIndices = emptySet(),
                    isEraserSelected = false,
                    lowConfidenceIndices = result.lowConfidenceIndices,
                    editErrorMessage = null,
                    fromCameraScan = true,
                    scanSummaryMessage = summary
                )
            }
        } else {
            val order = PyraminxFace.SCAN_ORDER
            val curIdx = order.indexOf(face)
            val nextFace = if (forwardOnly) {
                order.drop(curIdx + 1).firstOrNull { !newLab.containsKey(it) } ?: face
            } else {
                order.firstOrNull { !newLab.containsKey(it) } ?: face
            }
            _uiState.update {
                it.copy(
                    pyraminxScannedFacesLab = newLab,
                    pyraminxScannedFacePreviews = newPreview,
                    pyraminxActiveScanFace = nextFace
                )
            }
        }
    }

    // ---- Manual Edit actions ----

    fun selectBrush(color: CubeColor) {
        _uiState.update { it.copy(selectedBrush = color, isEraserSelected = false) }
    }

    fun selectEraser() {
        _uiState.update { it.copy(isEraserSelected = true) }
    }

    fun clearAllEditStickers() {
        val size = _uiState.value.cubeSize
        val total = 6 * size * size
        val lockedCenters = if (CubeFace.hasFixedCenter(size)) {
            CubeFace.entries.map { it.centerIndex(size) }.toSet()
        } else emptySet()
        val cleared = (0 until total).toSet() - lockedCenters
        _uiState.update {
            it.copy(
                editClearedIndices = cleared,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    fun paintSticker(index: Int) {
        val size = _uiState.value.cubeSize
        // Keep center stickers locked on odd cubes (3x3, 5x5) only.
        if (CubeFace.hasFixedCenter(size) && CubeFace.entries.any { it.centerIndex(size) == index }) return
        _uiState.update { st ->
            if (st.isEraserSelected) {
                st.copy(
                    editClearedIndices = st.editClearedIndices + index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            } else {
                st.copy(
                    editCubeState = st.editCubeState.withFacelet(index, st.selectedBrush),
                    editClearedIndices = st.editClearedIndices - index,
                    lowConfidenceIndices = st.lowConfidenceIndices - index,
                    editErrorMessage = null
                )
            }
        }
    }

    fun resetEditCube() {
        val solved = CubeState.solved(_uiState.value.cubeSize)
        _uiState.update {
            it.copy(
                editCubeState = solved,
                editClearedIndices = emptySet(),
                isEraserSelected = false,
                lowConfidenceIndices = emptySet(),
                editErrorMessage = null,
                scanSummaryMessage = null,
                fromCameraScan = false
            )
        }
    }

    // ---- Camera Scan actions ----

    fun selectScanFace(face: CubeFace) {
        _uiState.update { it.copy(activeScanFace = face) }
    }

    fun captureScannedFace(face: CubeFace, samples: List<LabColor>, forwardOnly: Boolean = false) {
        val size = _uiState.value.cubeSize
        val expected = size * size
        if (samples.size != expected) return
        val canonicalSamples = face.toCanonicalGrid(samples, size)
        val centerLocal = CubeFace.centerLocalIndex(size)
        val hasCenter = CubeFace.hasFixedCenter(size)
        val previewColors = samples.mapIndexed { idx, lab ->
            if (hasCenter && idx == centerLocal) face.defaultCenter else ColorClassifier.classifySingleSticker(lab, _uiState.value.scanColorProfile)
        }
        val newLabMap = _uiState.value.scannedFacesLab + (face to canonicalSamples)
        val newPreviewMap = _uiState.value.scannedFacePreviews + (face to previewColors)

        if (newLabMap.size == 6) {
            // All 6 faces scanned -> run balanced CIELAB classification for current cube order
            val st = _uiState.value
            val result = ColorClassifier.classifyAllSixFaces(newLabMap, size, st.scanColorProfile, st.scanTolerance)
            val summary = if (result.lowConfidenceIndices.isEmpty()) {
                UiMessage.ScanDoneClean
            } else {
                UiMessage.ScanDoneLowConf(result.lowConfidenceIndices.size)
            }
            _uiState.update {
                it.copy(
                    scannedFacesLab = newLabMap,
                    scannedFacePreviews = newPreviewMap,
                    currentScreen = AppScreen.EDIT,
                    editCubeState = result.cubeState,
                    editClearedIndices = emptySet(),
                    isEraserSelected = false,
                    lowConfidenceIndices = result.lowConfidenceIndices,
                    editErrorMessage = null,
                    fromCameraScan = true,
                    scanSummaryMessage = summary
                )
            }
            return
        }

        val order = CubeFace.scanOrderFor(size)
        val curIdx = order.indexOf(face)
        val nextForward = if (curIdx >= 0) {
            order.drop(curIdx + 1).firstOrNull { !newLabMap.containsKey(it) }
        } else null
        val targetFace = when {
            nextForward != null -> nextForward
            forwardOnly -> face
            else -> order.firstOrNull { !newLabMap.containsKey(it) } ?: face
        }
        _uiState.update {
            it.copy(
                scannedFacesLab = newLabMap,
                scannedFacePreviews = newPreviewMap,
                activeScanFace = targetFace
            )
        }
    }

    private fun stepAnimationDuration(isDoubleTurn: Boolean, speed: Float): Long {
        // Unified across all 12 puzzles to the 3x3 baseline (new 1.0x equals previous 0.75x speed)
        val baseMs = if (isDoubleTurn) STEP_DOUBLE_BASE_MS else STEP_SINGLE_BASE_MS
        return (baseMs / speed.coerceIn(0.5f, 2.0f)).toLong().coerceAtLeast(240L)
    }

    override fun onCleared() {
        stopPlayback()
        stopFastSequence()
        cancelBannerTimer()
        soundPlayer.release()
        super.onCleared()
    }

    companion object {
        val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.5f, 2.0f)
        val STEP_PAUSE_OPTIONS = listOf(0L, 500L, 1000L, 1500L, 2000L, 3000L)

        private const val FAST_RAMP_PEAK_DEG_PER_SEC = 1400f
        private const val FAST_RAMP_MIN_MS = 60L
        private const val STEP_SINGLE_BASE_MS = 1095f
        private const val STEP_DOUBLE_BASE_MS = 1495f
        private const val DOUBLE_TURN_DURATION_RATIO = STEP_DOUBLE_BASE_MS / STEP_SINGLE_BASE_MS
    }
}
