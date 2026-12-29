package com.kubodrift.app.data

import android.content.Context
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.i18n.AppLanguage

enum class ThemeMode(val code: Int) {
    SYSTEM(0),
    LIGHT(1),
    DARK(2);

    companion object {
        fun fromCode(code: Int): ThemeMode = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

enum class ScanColorProfile(val code: Int) {
    STANDARD(0),
    VIVID(1),
    PASTEL(2);

    companion object {
        fun fromCode(code: Int): ScanColorProfile = entries.firstOrNull { it.code == code } ?: STANDARD
    }
}

enum class ScanTolerance(val code: Int) {
    STRICT(0),
    BALANCED(1),
    RELAXED(2);

    companion object {
        fun fromCode(code: Int): ScanTolerance = entries.firstOrNull { it.code == code } ?: BALANCED
    }
}

enum class TopFacePreference(val code: Int) {
    WHITE_TOP(0),
    YELLOW_TOP(1);

    companion object {
        fun fromCode(code: Int): TopFacePreference = entries.firstOrNull { it.code == code } ?: WHITE_TOP
    }
}

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPuzzleType(): PuzzleType =
        PuzzleType.fromId(prefs.getInt(KEY_CUBE_SIZE, PuzzleType.CUBE_3.id))

    fun savePuzzleType(type: PuzzleType) {
        prefs.edit().putInt(KEY_CUBE_SIZE, type.id).apply()
    }

    fun loadPatternsPuzzleType(): PuzzleType =
        PuzzleType.fromId(prefs.getInt(KEY_PATTERNS_PUZZLE_TYPE, PuzzleType.CUBE_3.id))

    fun savePatternsPuzzleType(type: PuzzleType) {
        prefs.edit().putInt(KEY_PATTERNS_PUZZLE_TYPE, type.id).apply()
    }

    fun loadTimerPuzzleType(): PuzzleType =
        PuzzleType.fromId(prefs.getInt(KEY_TIMER_PUZZLE_TYPE, PuzzleType.CUBE_3.id))

    fun saveTimerPuzzleType(type: PuzzleType) {
        prefs.edit().putInt(KEY_TIMER_PUZZLE_TYPE, type.id).apply()
    }

    fun loadLearnPuzzleType(): PuzzleType =
        PuzzleType.fromId(prefs.getInt(KEY_LEARN_PUZZLE_TYPE, PuzzleType.CUBE_3.id))

    fun saveLearnPuzzleType(type: PuzzleType) {
        prefs.edit().putInt(KEY_LEARN_PUZZLE_TYPE, type.id).apply()
    }

    /** 0 = remember last used puzzle; otherwise a specific PuzzleType.id. */
    fun loadDefaultPuzzleMode(): Int {
        val raw = prefs.getInt(KEY_DEFAULT_CUBE_SIZE_MODE, DEFAULT_MODE_REMEMBER)
        return if (PuzzleType.entries.any { it.id == raw }) raw else DEFAULT_MODE_REMEMBER
    }

    fun saveDefaultPuzzleMode(mode: Int) {
        val valid = if (PuzzleType.entries.any { it.id == mode }) mode else DEFAULT_MODE_REMEMBER
        prefs.edit().putInt(KEY_DEFAULT_CUBE_SIZE_MODE, valid).apply()
    }

    fun resolveStartupPuzzleType(): PuzzleType {
        val mode = loadDefaultPuzzleMode()
        return if (mode != DEFAULT_MODE_REMEMBER) PuzzleType.fromId(mode) else loadPuzzleType()
    }

    fun loadPlaybackSpeed(): Float = prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f)

    fun savePlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, speed).apply()
    }

    fun loadStepPauseMs(): Long = prefs.getLong(KEY_STEP_PAUSE_MS, DEFAULT_STEP_PAUSE_MS)

    fun saveStepPauseMs(ms: Long) {
        prefs.edit().putLong(KEY_STEP_PAUSE_MS, ms).apply()
    }

    // Theme & Language
    fun loadThemeMode(): ThemeMode = ThemeMode.fromCode(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.code))
    fun saveThemeMode(mode: ThemeMode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode.code).apply()
    }

    fun loadLanguage(): AppLanguage = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.code))
    fun saveLanguage(lang: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, lang.code).apply()
    }

    // Master & granular Sound settings
    fun loadSoundEnabled(): Boolean = prefs.getBoolean(KEY_SOUND_ENABLED, true)
    fun saveSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    fun loadTurnSoundEnabled(): Boolean = prefs.getBoolean(KEY_TURN_SOUND_ENABLED, true)
    fun saveTurnSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_TURN_SOUND_ENABLED, enabled).apply()
    }

    fun loadManualCaptureSoundEnabled(): Boolean = prefs.getBoolean(KEY_MANUAL_CAPTURE_SOUND_ENABLED, true)
    fun saveManualCaptureSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MANUAL_CAPTURE_SOUND_ENABLED, enabled).apply()
    }

    fun loadAutoCaptureSoundEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_CAPTURE_SOUND_ENABLED, true)
    fun saveAutoCaptureSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE_SOUND_ENABLED, enabled).apply()
    }

    // Master & granular Haptic settings
    fun loadHapticEnabled(): Boolean = prefs.getBoolean(KEY_HAPTIC_ENABLED, true)
    fun saveHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun loadUiHapticEnabled(): Boolean = prefs.getBoolean(KEY_UI_HAPTIC_ENABLED, true)
    fun saveUiHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_UI_HAPTIC_ENABLED, enabled).apply()
    }

    fun loadManualCaptureHapticEnabled(): Boolean = prefs.getBoolean(KEY_MANUAL_CAPTURE_HAPTIC_ENABLED, true)
    fun saveManualCaptureHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MANUAL_CAPTURE_HAPTIC_ENABLED, enabled).apply()
    }

    fun loadAutoCaptureHapticEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_CAPTURE_HAPTIC_ENABLED, true)
    fun saveAutoCaptureHapticEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CAPTURE_HAPTIC_ENABLED, enabled).apply()
    }

    // Scan & 3D interaction settings
    fun loadScanColorProfile(): ScanColorProfile =
        ScanColorProfile.fromCode(prefs.getInt(KEY_SCAN_COLOR_PROFILE, ScanColorProfile.STANDARD.code))
    fun saveScanColorProfile(profile: ScanColorProfile) {
        prefs.edit().putInt(KEY_SCAN_COLOR_PROFILE, profile.code).apply()
    }

    fun loadScanTolerance(): ScanTolerance =
        ScanTolerance.fromCode(prefs.getInt(KEY_SCAN_TOLERANCE, ScanTolerance.BALANCED.code))
    fun saveScanTolerance(tolerance: ScanTolerance) {
        prefs.edit().putInt(KEY_SCAN_TOLERANCE, tolerance.code).apply()
    }

    fun loadTopFacePreference(): TopFacePreference =
        TopFacePreference.fromCode(prefs.getInt(KEY_TOP_FACE_PREFERENCE, TopFacePreference.WHITE_TOP.code))
    fun saveTopFacePreference(preference: TopFacePreference) {
        prefs.edit().putInt(KEY_TOP_FACE_PREFERENCE, preference.code).apply()
    }

    companion object {
        const val DEFAULT_MODE_REMEMBER = 0
        const val DEFAULT_STEP_PAUSE_MS = 1000L

        private const val PREFS_NAME = "kubodrift_prefs"
        private const val KEY_CUBE_SIZE = "cube_size"
        private const val KEY_PATTERNS_PUZZLE_TYPE = "patterns_puzzle_type"
        private const val KEY_TIMER_PUZZLE_TYPE = "timer_puzzle_type"
        private const val KEY_LEARN_PUZZLE_TYPE = "learn_puzzle_type"
        private const val KEY_DEFAULT_CUBE_SIZE_MODE = "default_cube_size_mode"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_STEP_PAUSE_MS = "step_pause_ms"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_TURN_SOUND_ENABLED = "turn_sound_enabled"
        private const val KEY_MANUAL_CAPTURE_SOUND_ENABLED = "manual_capture_sound_enabled"
        private const val KEY_AUTO_CAPTURE_SOUND_ENABLED = "auto_capture_sound_enabled"
        private const val KEY_HAPTIC_ENABLED = "haptic_enabled"
        private const val KEY_UI_HAPTIC_ENABLED = "ui_haptic_enabled"
        private const val KEY_MANUAL_CAPTURE_HAPTIC_ENABLED = "manual_capture_haptic_enabled"
        private const val KEY_AUTO_CAPTURE_HAPTIC_ENABLED = "auto_capture_haptic_enabled"
        private const val KEY_SCAN_COLOR_PROFILE = "scan_color_profile"
        private const val KEY_SCAN_TOLERANCE = "scan_tolerance"
        private const val KEY_TOP_FACE_PREFERENCE = "top_face_preference"
    }
}
