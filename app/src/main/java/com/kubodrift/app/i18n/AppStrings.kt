package com.kubodrift.app.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeMove
import com.kubodrift.app.cube.MoveLayer
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.cube.StageKind
import com.kubodrift.app.megaminx.MegaminxFace
import com.kubodrift.app.megaminx.MegaminxMove
import com.kubodrift.app.pyraminx.PyraminxAxis
import com.kubodrift.app.pyraminx.PyraminxColor
import com.kubodrift.app.pyraminx.PyraminxFace
import com.kubodrift.app.pyraminx.PyraminxMove
import com.kubodrift.app.skewb.SkewbAxis
import com.kubodrift.app.skewb.SkewbMove
import com.kubodrift.app.square1.Square1Move
import java.util.Locale

enum class AppLanguage(val code: String, val nativeName: String) {
    SYSTEM("system", ""),
    ZH_CN("zh-CN", "简体中文"),
    ZH_TW("zh-TW", "繁體中文"),
    EN("en", "English"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    ES("es", "Español"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    IT("it", "Italiano"),
    AR("ar", "العربية");

    fun resolve(locale: Locale = Locale.getDefault()): AppLanguage {
        if (this != SYSTEM) return this
        val lang = locale.language.lowercase(Locale.ROOT)
        val script = locale.script.lowercase(Locale.ROOT)
        val country = locale.country.uppercase(Locale.ROOT)
        return when (lang) {
            "zh" -> if (script == "hant" || country in setOf("TW", "HK", "MO")) ZH_TW else ZH_CN
            "ja" -> JA
            "ko" -> KO
            "es" -> ES
            "fr" -> FR
            "de" -> DE
            "it" -> IT
            "ar" -> AR
            else -> EN
        }
    }

    companion object {
        val CONCRETE_LANGUAGES: List<AppLanguage> = listOf(
            ZH_CN, ZH_TW, EN, JA, KO, ES, FR, DE, IT, AR
        )

        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

sealed interface UiMessage {
    data class Scrambled(val steps: Int) : UiMessage
    data class Solved(val steps: Int, val elapsedMs: Long) : UiMessage
    data object AlreadySolved : UiMessage
    data class SolverError(val code: Int, val fallback: String) : UiMessage
    data class UnfilledEdit(val count: Int) : UiMessage
    data object ScanDoneClean : UiMessage
    data class ScanDoneLowConf(val count: Int) : UiMessage
    data class PatternLoaded(val patternId: String, val steps: Int) : UiMessage
    data class AlgLoaded(val algId: String) : UiMessage
}

data class AppStrings(
    val language: AppLanguage,
    // Common
    val followSystem: String,
    val rememberLast: String,
    val done: String,
    val close: String,
    val back: String,
    val reset: String,
    val clearAll: String,
    val replay: String,
    val menu: String,
    val settings: String,
    val about: String,
    val exitPrompt: String,
    // Home & cube orders
    val size2Short: String,
    val size3Short: String,
    val size4Short: String,
    val size5Short: String,
    val size6Short: String = "6×6",
    val size7Short: String = "7×7",
    val size2Option: String,
    val size3Option: String,
    val size4Option: String,
    val size5Option: String,
    val size6Option: String = "6×6",
    val size7Option: String = "7×7",
    val scramble: String,
    val resetSolved: String,
    val recenter: String,
    val handTwist: String,
    val dragHint: String,
    val solveNow: String,
    val cameraScan: String,
    val manualInput: String,
    // Playback
    val stepProgress: (Int, Int) -> String,
    val rescan: String,
    val editColors: String,
    val solvedDone: String,
    val prevStep: String,
    val nextStep: String,
    val play: String,
    val pause: String,
    // Manual Edit
    val editTitleManual: String,
    val editTitleVerify: String,
    val eraserLabel: String,
    val emptyCount: (Int) -> String,
    val rescanShort: String,
    val scanShort: String,
    val verifyAndSolve: String,
    // Camera Scan
    val torch: String,
    val scanPermTitle: String,
    val scanPermBody: String,
    val grantCamera: String,
    val switchToManual: String,
    val autoCapture: String,
    val autoCapturing: String,
    val currentScan3x3: (String, String, Int) -> String,
    val currentScanCenterless: (Int, Int) -> String,
    val captureFace3x3: (String, String) -> String,
    val captureFaceCenterless: (Int) -> String,
    val topTowardColor: (String) -> String,
    val faceThumbCenterless: (Int) -> String,
    val wrongFaceWarning: (String, String) -> String,
    // Settings & About
    val settingTheme: String,
    val themeLight: String,
    val themeDark: String,
    val settingLanguage: String,
    val settingDefaultCube: String,
    val settingSound: String,
    val settingSoundSubOn: String,
    val settingSoundSubOff: String,
    val subTurnSound: String,
    val subManualCapSound: String,
    val subAutoCapSound: String,
    val settingHaptic: String,
    val settingHapticSubOn: String,
    val settingHapticSubOff: String,
    val subUiHaptic: String,
    val subManualCapHaptic: String,
    val subAutoCapHaptic: String,
    val aboutTagline: String,
    val aboutBullets: String,
    // Domain helpers
    val colorNames: Map<CubeColor, String>,
    val faceLabels: Map<CubeFace, String>,
    val stageTitles: Map<StageKind, String>,
    val scanHints3x3: Map<CubeFace, String>,
    val scanHintsCenterless: Map<CubeFace, String>,
    val topBadgesCenterless: Map<CubeFace, String>,
    val layerNames: Map<MoveLayer, String>,
    val moveActionCw: String,
    val moveActionCcw: String,
    val moveAction180: String,
    val moveInstructionFormatter: (layerName: String, faceLabel: String, action: String) -> String,
    val msgScrambled: (Int) -> String,
    val msgSolved: (Int, Long) -> String,
    val msgAlreadySolved: String,
    val msgUnfilledEdit: (Int) -> String,
    val msgScanDoneClean: String,
    val msgScanDoneLowConf: (Int) -> String,
    val solverErrors: Map<Int, String>,
    // Pyraminx localization (defaulted to English so overrides stay compact)
    val pyraminxShort: String = "Pyraminx",
    val pyraminxOption: String = "Pyraminx",
    val pyraminxTipLabel: String = "Tip",
    val pyraminxCw: String = "120° CW",
    val pyraminxCcw: String = "120° CCW",
    val pyraminxColorNames: Map<PyraminxColor, String> = mapOf(
        PyraminxColor.GREEN to "G",
        PyraminxColor.RED to "R",
        PyraminxColor.BLUE to "B",
        PyraminxColor.YELLOW to "Y"
    ),
    val pyraminxFaceLabels: Map<PyraminxFace, String> = mapOf(
        PyraminxFace.F to "Front",
        PyraminxFace.R to "Right",
        PyraminxFace.L to "Left",
        PyraminxFace.D to "Bottom"
    ),
    val pyraminxAxisNames: Map<PyraminxAxis, String> = mapOf(
        PyraminxAxis.U to "Top",
        PyraminxAxis.L to "Left",
        PyraminxAxis.R to "Right",
        PyraminxAxis.B to "Back"
    ),
    val pyraminxScanHints: Map<PyraminxFace, String> = mapOf(
        PyraminxFace.F to "Any face toward camera · Top vertex up",
        PyraminxFace.R to "Turn left 120° · Keep top vertex up",
        PyraminxFace.L to "Turn left 120° again · Keep top vertex up",
        PyraminxFace.D to "Tilt bottom face up toward camera"
    ),
    val pyraminxCurrentScan: (String, Int) -> String = { face, done ->
        "Scanning: $face · $done/4"
    },
    val pyraminxCaptureFace: (String) -> String = { face ->
        "Capture $face"
    },
    // Skewb localization
    val skewbShort: String = "Skewb",
    val skewbOption: String = "Skewb",
    val skewbAxisNames: Map<SkewbAxis, String> = mapOf(
        SkewbAxis.U to "UBL",
        SkewbAxis.R to "DRB",
        SkewbAxis.L to "DLF",
        SkewbAxis.B to "DBL"
    ),
    // Megaminx localization
    val megaminxShort: String = "Megaminx",
    val megaminxOption: String = "Megaminx",
    val megaminxCw: String = "72° CW",
    val megaminxCcw: String = "72° CCW",
    val megaminxFaceNames: Map<MegaminxFace, String> = mapOf(
        MegaminxFace.U to "Top (White)",
        MegaminxFace.F to "Front (Green)",
        MegaminxFace.R to "Right (Red)",
        MegaminxFace.BR to "Back-Right (Blue)",
        MegaminxFace.BL to "Back-Left (Yellow)",
        MegaminxFace.L to "Left (Purple)",
        MegaminxFace.DFR to "Down-Front-Right (Beige)",
        MegaminxFace.DR to "Down-Right (Pink)",
        MegaminxFace.B to "Back (Lime)",
        MegaminxFace.DL to "Down-Left (Orange)",
        MegaminxFace.DFL to "Down-Front-Left (Sky)",
        MegaminxFace.D to "Bottom (Grey)"
    ),
    // Square-1 localization
    val square1Short: String = "SQ-1",
    val square1Option: String = "Square-1",
    val square1SliceDesc: String = "Slice 180°",
    val square1TurnFmt: (Int, Int) -> String = { u, d ->
        val parts = ArrayList<String>(2)
        if (u != 0) parts.add("Top ${u * 30}°")
        if (d != 0) parts.add("Bot ${d * 30}°")
        parts.joinToString(" · ").ifEmpty { "Hold" }
    },
    // Shape-mod 3x3 localization (Mirror Cube & Mastermorphix)
    val mirrorShort: String = "Mirror",
    val mirrorOption: String = "Mirror Cube",
    val mastermorphixShort: String = "Morphix",
    val mastermorphixOption: String = "Mastermorphix"
) {
    fun puzzleShort(type: PuzzleType): String = when (type) {
        PuzzleType.PYRAMINX -> pyraminxShort
        PuzzleType.SKEWB -> skewbShort
        PuzzleType.MEGAMINX -> megaminxShort
        PuzzleType.SQUARE_1 -> square1Short
        PuzzleType.MIRROR_CUBE -> mirrorShort
        PuzzleType.MASTERMORPHIX -> mastermorphixShort
        else -> sizeShort(type.cubeSize)
    }

    fun square1MoveInstruction(move: Square1Move): String = when (move) {
        Square1Move.Slice -> square1SliceDesc
        is Square1Move.Turn -> square1TurnFmt(move.u, move.d)
    }

    fun megaminxMoveInstruction(move: MegaminxMove): String {
        val faceName = megaminxFaceNames[move.face] ?: move.face.shortCode
        val dir = if (move.clockwise) megaminxCw else megaminxCcw
        return "$faceName $dir"
    }

    fun skewbMoveInstruction(move: SkewbMove): String {
        val axisLabel = skewbAxisNames[move.axis] ?: move.axis.name
        val dir = if (move.clockwise) pyraminxCw else pyraminxCcw
        return "$axisLabel $dir"
    }

    fun pyraminxColorName(c: PyraminxColor): String = pyraminxColorNames[c] ?: c.name
    fun pyraminxFaceLabel(f: PyraminxFace): String = pyraminxFaceLabels[f] ?: f.shortCode
    fun pyraminxScanHint(f: PyraminxFace): String = pyraminxScanHints[f].orEmpty()
    fun pyraminxMoveInstruction(move: PyraminxMove): String {
        val axisLabel = pyraminxAxisNames[move.axis] ?: move.axis.name
        val dir = if (move.clockwise) pyraminxCw else pyraminxCcw
        return if (move.tipOnly) "$axisLabel $pyraminxTipLabel $dir" else "$axisLabel $dir"
    }

    fun sizeShort(size: Int): String = when (size) {
        2 -> size2Short
        4 -> size4Short
        5 -> size5Short
        6 -> size6Short
        7 -> size7Short
        else -> size3Short
    }

    fun colorName(color: CubeColor): String = colorNames[color] ?: color.displayName

    fun faceLabel(face: CubeFace): String = faceLabels[face] ?: face.label

    fun stageTitle(kind: StageKind): String = stageTitles[kind] ?: kind.name

    fun scanHint(face: CubeFace, size: Int): String =
        if (CubeFace.hasFixedCenter(size)) scanHints3x3[face] ?: face.scanHint
        else scanHintsCenterless[face] ?: face.centerlessScanHint()

    fun topBadgeCenterless(face: CubeFace): String =
        topBadgesCenterless[face] ?: face.centerlessTopBadge()

    fun moveInstruction(move: CubeMove): String {
        val action = when (move.quarterTurns) {
            1 -> moveActionCw
            -1 -> moveActionCcw
            else -> moveAction180
        }
        val layerLabel = layerNames[move.layer].orEmpty()
        return moveInstructionFormatter(layerLabel, faceLabel(move.face), action)
    }

    fun formatMessage(msg: UiMessage): String = when (msg) {
        is UiMessage.Scrambled -> msgScrambled(msg.steps)
        is UiMessage.Solved -> msgSolved(msg.steps, msg.elapsedMs)
        is UiMessage.AlreadySolved -> msgAlreadySolved
        is UiMessage.UnfilledEdit -> msgUnfilledEdit(msg.count)
        is UiMessage.ScanDoneClean -> msgScanDoneClean
        is UiMessage.ScanDoneLowConf -> msgScanDoneLowConf(msg.count)
        is UiMessage.PatternLoaded -> {
            val fs = featureStringsFor(language)
            fs.msgPatternLoaded(fs.patternName(msg.patternId), msg.steps)
        }
        is UiMessage.AlgLoaded -> {
            val fs = featureStringsFor(language)
            fs.msgAlgLoaded(fs.algName(msg.algId))
        }
        is UiMessage.SolverError -> {
            if (language == AppLanguage.ZH_CN && msg.fallback.isNotBlank()) msg.fallback
            else solverErrors[msg.code] ?: solverErrors[-1] ?: msg.fallback
        }
    }
}

private val ZH_CN_STRINGS = AppStrings(
    language = AppLanguage.ZH_CN,
    followSystem = "跟随系统",
    rememberLast = "记忆上次",
    done = "完成",
    close = "关闭",
    back = "返回",
    reset = "重置",
    clearAll = "一键清空",
    replay = "重播",
    menu = "菜单",
    settings = "设置",
    about = "关于",
    exitPrompt = "再按一次返回退出",
    size2Short = "二阶",
    size3Short = "三阶",
    size4Short = "四阶",
    size5Short = "五阶",
    size6Short = "六阶",
    size7Short = "七阶",
    size2Option = "二阶 (2×2)",
    size3Option = "三阶 (3×3)",
    size4Option = "四阶 (4×4)",
    size5Option = "五阶 (5×5)",
    size6Option = "六阶 (6×6)",
    size7Option = "七阶 (7×7)",
    scramble = "随机打乱",
    resetSolved = "重置还原",
    recenter = "回正",
    handTwist = "手拧",
    dragHint = "拖动旋转 · 双击回正视角",
    solveNow = "一键求解",
    cameraScan = "相机扫色",
    manualInput = "手动填色",
    stepProgress = { cur, total -> "第 $cur / $total 步" },
    rescan = "重新扫色",
    editColors = "改色",
    solvedDone = "已按全部步骤还原！",
    prevStep = "上一步",
    nextStep = "下一步",
    play = "自动播放",
    pause = "暂停",
    editTitleManual = "手动填色录入",
    editTitleVerify = "核对识别结果",
    eraserLabel = "清除",
    emptyCount = { "空 $it" },
    rescanShort = "补扫",
    scanShort = "扫色",
    verifyAndSolve = "校验并求解",
    torch = "补光灯",
    scanPermTitle = "需要相机权限进行扫色",
    scanPermBody = "扫色完全在本地离线处理，不会上传任何画面。\n您也可以先使用「手动填色」录入魔方。",
    grantCamera = "授予相机权限",
    switchToManual = "改用手动填色",
    autoCapture = "自动采集",
    autoCapturing = "自动采集中",
    currentScan3x3 = { face, col, done -> "当前采集：$face（${col}心） · 已扫 $done/6" },
    currentScanCenterless = { step, done -> "当前采集：第 $step/6 面 · 已扫 $done/6" },
    captureFace3x3 = { face, col -> "采集$face（$col）" },
    captureFaceCenterless = { step -> "采集第 $step 面" },
    topTowardColor = { col -> "顶部朝${col}面" },
    faceThumbCenterless = { step -> "${step}面" },
    wrongFaceWarning = { det, exp -> "中心块疑似${det}色，您可能翻错了面（应扫${exp}心）" },
    settingTheme = "外观主题",
    themeLight = "浅色",
    themeDark = "深色",
    settingLanguage = "语言设置",
    settingDefaultCube = "默认启动魔方",
    settingSound = "音效",
    settingSoundSubOn = "点击展开子项设置",
    settingSoundSubOff = "已全部静音",
    subTurnSound = "复原转动音效",
    subManualCapSound = "手动采集提示音",
    subAutoCapSound = "自动采集成功提示音",
    settingHaptic = "震动",
    settingHapticSubOn = "点击展开子项设置",
    settingHapticSubOff = "已全部关闭",
    subUiHaptic = "按键与切步震动",
    subManualCapHaptic = "手动采集震动",
    subAutoCapHaptic = "自动采集成功震动",
    aboutTagline = "轻量、离线、零广告的全能 3D 魔方求解与练习工具。",
    aboutBullets = "• 覆盖 12 种魔方：二阶至七阶正阶（2×2–7×7）、金字塔、斜转、五魔方、SQ-1、镜面与魔粽\n• 离线 CIELAB 均衡扫色 + 自动抓拍（支持 2–7 阶、金字塔、斜转、五魔方），异形魔方提供 3D 交互录入\n• OpenGL ES 2.0 丝滑 3D 分步引导，支持倍速/步间停顿、高阶分阶段跳转与内/宽层差异箭头\n• 内置全 12 种魔方花式图案库、WCA 竞速计时器与入门/进阶公式教学",
    colorNames = mapOf(
        CubeColor.U to "白", CubeColor.R to "红", CubeColor.F to "绿",
        CubeColor.D to "黄", CubeColor.L to "橙", CubeColor.B to "蓝"
    ),
    faceLabels = mapOf(
        CubeFace.U to "顶面", CubeFace.R to "右面", CubeFace.F to "前面",
        CubeFace.D to "底面", CubeFace.L to "左面", CubeFace.B to "背面"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "中心还原",
        StageKind.EDGES to "合并棱块",
        StageKind.REDUCED to "降阶复原",
        StageKind.REDUCED_PARITY to "降阶复原(含奇偶)"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "白心朝镜头 · 蓝面朝上",
        CubeFace.R to "向左翻 90°：红心朝镜头 · 保持蓝面朝上",
        CubeFace.F to "水平翻至对面：绿心朝镜头 · 保持白面朝上",
        CubeFace.D to "继续向左翻 90°：黄心朝镜头 · 保持蓝面朝上",
        CubeFace.L to "继续向左翻 90°：橙心朝镜头 · 保持蓝面朝上",
        CubeFace.B to "蓝心朝镜头 · 白面朝上"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "任意选一面朝向镜头作为第 1 面",
        CubeFace.R to "保持顶面不变，向左转 90° 扫右侧面",
        CubeFace.B to "保持顶面不变，继续向左转 90° 扫背面",
        CubeFace.L to "保持顶面不变，继续向左转 90° 扫左侧面",
        CubeFace.U to "向左转回第 1 面，再向下翻 90° 扫顶面",
        CubeFace.D to "从顶面直接向上翻 180° 扫底面"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "保持该面朝上（基准顶）",
        CubeFace.R to "保持基准顶朝上",
        CubeFace.B to "保持基准顶朝上",
        CubeFace.L to "保持基准顶朝上",
        CubeFace.U to "顶部朝向原背面",
        CubeFace.D to "顶部朝向原第 1 面"
    ),
    layerNames = mapOf(
        MoveLayer.OUTER to "",
        MoveLayer.WIDE to "两层",
        MoveLayer.INNER to "内层",
        MoveLayer.WIDE_3 to "三层",
        MoveLayer.INNER_3 to "三内层"
    ),
    moveActionCw = "顺时针转 90°",
    moveActionCcw = "逆时针转 90°",
    moveAction180 = "旋转 180°",
    moveInstructionFormatter = { layer, face, act -> "$face$layer$act" },
    msgScrambled = { n -> "已随机打乱 $n 步，点击「一键求解」开始" },
    msgSolved = { n, ms -> "已找到 $n 步解法（耗时 ${ms}ms）" },
    msgAlreadySolved = "当前魔方已是还原状态",
    msgUnfilledEdit = { n -> "还有 $n 个色块未填色，请补全后再求解" },
    msgScanDoneClean = "6 面识别完成，请快速核对后点击「校验并求解」",
    msgScanDoneLowConf = { n -> "6 面识别完成，有 $n 个色块（黄框标注）建议重点核对" },
    solverErrors = mapOf(
        1 to "颜色数量有误，请核对每种颜色的数量是否相等且中心块各不相同",
        2 to "棱块组合异常，请重点核对边块颜色",
        3 to "检测到单个棱块翻转（物理上无法还原），请检查棱块颜色",
        4 to "角块组合异常，请重点核对角块颜色",
        5 to "检测到单个角块扭转（物理上无法还原），请检查角块颜色",
        6 to "奇偶校验错误（疑似两块棱/角互换），请核对相近色（红/橙、白/黄）",
        7 to "在最大步数内未找到解法，请重试",
        8 to "求解超时，请稍后再试",
        -1 to "魔方状态无法求解，请检查颜色录入是否正确"
    ),
    pyraminxShort = "金字塔",
    pyraminxOption = "金字塔 (Pyraminx)",
    pyraminxTipLabel = "小角",
    pyraminxCw = "顺时针 120°",
    pyraminxCcw = "逆时针 120°",
    pyraminxColorNames = mapOf(
        PyraminxColor.GREEN to "绿",
        PyraminxColor.RED to "红",
        PyraminxColor.BLUE to "蓝",
        PyraminxColor.YELLOW to "黄"
    ),
    pyraminxFaceLabels = mapOf(
        PyraminxFace.F to "前面",
        PyraminxFace.R to "右面",
        PyraminxFace.L to "左面",
        PyraminxFace.D to "底面"
    ),
    pyraminxAxisNames = mapOf(
        PyraminxAxis.U to "顶角",
        PyraminxAxis.L to "左下角",
        PyraminxAxis.R to "右下角",
        PyraminxAxis.B to "后角"
    ),
    pyraminxScanHints = mapOf(
        PyraminxFace.F to "任选一面朝向镜头 · 顶角朝上",
        PyraminxFace.R to "向左旋转 120° · 保持顶角朝上",
        PyraminxFace.L to "继续向左旋转 120° · 保持顶角朝上",
        PyraminxFace.D to "将底面向上翻向镜头"
    ),
    pyraminxCurrentScan = { face, done -> "当前采集：$face · 已扫 $done/4" },
    pyraminxCaptureFace = { face -> "采集$face" },
    skewbShort = "斜转",
    skewbOption = "斜转 (Skewb)",
    skewbAxisNames = mapOf(
        SkewbAxis.U to "后左上角",
        SkewbAxis.R to "后右下角",
        SkewbAxis.L to "前左下角",
        SkewbAxis.B to "后左下角"
    ),
    megaminxShort = "五魔方",
    megaminxOption = "五魔方 (Megaminx)",
    megaminxCw = "顺时针 72°",
    megaminxCcw = "逆时针 72°",
    square1Short = "SQ-1",
    square1Option = "SQ-1 (Square-1)",
    square1SliceDesc = "右半切翻 180°",
    mirrorShort = "镜面",
    mirrorOption = "镜面魔方 (Mirror)",
    mastermorphixShort = "魔粽",
    mastermorphixOption = "魔粽 (Mastermorphix)",
    square1TurnFmt = { u, d ->
        val parts = ArrayList<String>(2)
        if (u != 0) parts.add("顶层 ${u * 30}°")
        if (d != 0) parts.add("底层 ${d * 30}°")
        parts.joinToString(" · ").ifEmpty { "保持" }
    },
    megaminxFaceNames = mapOf(
        MegaminxFace.U to "顶面 (白)",
        MegaminxFace.F to "前面 (深绿)",
        MegaminxFace.R to "右面 (红)",
        MegaminxFace.BR to "右后面 (深蓝)",
        MegaminxFace.BL to "左后面 (黄)",
        MegaminxFace.L to "左面 (紫)",
        MegaminxFace.DFR to "下右前面 (米)",
        MegaminxFace.DR to "下右面 (粉)",
        MegaminxFace.B to "背面 (浅绿)",
        MegaminxFace.DL to "下左面 (橙)",
        MegaminxFace.DFL to "下左前面 (浅蓝)",
        MegaminxFace.D to "底面 (灰)"
    )
)

private val ZH_TW_STRINGS = ZH_CN_STRINGS.copy(
    language = AppLanguage.ZH_TW,
    skewbShort = "斜轉",
    skewbOption = "斜轉 (Skewb)",
    megaminxShort = "五魔方",
    megaminxOption = "五魔方 (Megaminx)",
    megaminxCw = "順時針 72°",
    megaminxCcw = "逆時針 72°",
    square1Short = "SQ-1",
    square1Option = "SQ-1 (Square-1)",
    square1SliceDesc = "右半切翻 180°",
    mirrorShort = "鏡面",
    mirrorOption = "鏡面魔方 (Mirror)",
    mastermorphixShort = "魔粽",
    mastermorphixOption = "魔粽 (Mastermorphix)",
    square1TurnFmt = { u, d ->
        val parts = ArrayList<String>(2)
        if (u != 0) parts.add("頂層 ${u * 30}°")
        if (d != 0) parts.add("底層 ${d * 30}°")
        parts.joinToString(" · ").ifEmpty { "保持" }
    },
    megaminxFaceNames = mapOf(
        MegaminxFace.U to "頂面 (白)",
        MegaminxFace.F to "前面 (深綠)",
        MegaminxFace.R to "右面 (紅)",
        MegaminxFace.BR to "右後面 (深藍)",
        MegaminxFace.BL to "左後面 (黃)",
        MegaminxFace.L to "左面 (紫)",
        MegaminxFace.DFR to "下右前面 (米)",
        MegaminxFace.DR to "下右面 (粉)",
        MegaminxFace.B to "背面 (淺綠)",
        MegaminxFace.DL to "下左面 (橙)",
        MegaminxFace.DFL to "下左前面 (淺藍)",
        MegaminxFace.D to "底面 (灰)"
    ),
    skewbAxisNames = mapOf(
        SkewbAxis.U to "後左上角",
        SkewbAxis.R to "後右下角",
        SkewbAxis.L to "前左下角",
        SkewbAxis.B to "後左下角"
    ),
    followSystem = "跟隨系統",
    rememberLast = "記憶上次",
    done = "完成",
    close = "關閉",
    back = "返回",
    reset = "重設",
    clearAll = "一鍵清空",
    replay = "重播",
    menu = "選單",
    settings = "設定",
    about = "關於",
    exitPrompt = "再按一次返回離開",
    size2Short = "二階",
    size3Short = "三階",
    size4Short = "四階",
    size5Short = "五階",
    size6Short = "六階",
    size7Short = "七階",
    size2Option = "二階 (2×2)",
    size3Option = "三階 (3×3)",
    size4Option = "四階 (4×4)",
    size5Option = "五階 (5×5)",
    size6Option = "六階 (6×6)",
    size7Option = "七階 (7×7)",
    scramble = "隨機打亂",
    resetSolved = "重設還原",
    recenter = "回正",
    handTwist = "手擰",
    dragHint = "拖動旋轉 · 雙擊回正視角",
    solveNow = "一鍵求解",
    cameraScan = "相機掃色",
    manualInput = "手動填色",
    stepProgress = { cur, total -> "第 $cur / $total 步" },
    rescan = "重新掃色",
    editColors = "改色",
    solvedDone = "已按全部步驟還原！",
    prevStep = "上一步",
    nextStep = "下一步",
    play = "自動播放",
    pause = "暫停",
    editTitleManual = "手動填色錄入",
    editTitleVerify = "核對辨識結果",
    eraserLabel = "清除",
    emptyCount = { "空 $it" },
    rescanShort = "補掃",
    scanShort = "掃色",
    verifyAndSolve = "校驗並求解",
    torch = "補光燈",
    scanPermTitle = "需要相機權限進行掃色",
    scanPermBody = "掃色完全在本地離線處理，不會上傳任何畫面。\n您也可以先使用「手動填色」錄入魔方。",
    grantCamera = "授予相機權限",
    switchToManual = "改用手動填色",
    autoCapture = "自動擷取",
    autoCapturing = "自動擷取中",
    currentScan3x3 = { face, col, done -> "目前擷取：$face（${col}心） · 已掃 $done/6" },
    currentScanCenterless = { step, done -> "目前擷取：第 $step/6 面 · 已掃 $done/6" },
    captureFace3x3 = { face, col -> "擷取$face（$col）" },
    captureFaceCenterless = { step -> "擷取第 $step 面" },
    topTowardColor = { col -> "頂部朝${col}面" },
    faceThumbCenterless = { step -> "${step}面" },
    wrongFaceWarning = { det, exp -> "中心塊疑似${det}色，您可能翻錯了面（應掃${exp}心）" },
    settingTheme = "外觀主題",
    themeLight = "淺色",
    themeDark = "深色",
    settingLanguage = "語言設定",
    settingDefaultCube = "預設啟動魔方",
    settingSound = "音效",
    settingSoundSubOn = "點擊展開子項設定",
    settingSoundSubOff = "已全部靜音",
    subTurnSound = "復原轉動音效",
    subManualCapSound = "手動擷取提示音",
    subAutoCapSound = "自動擷取成功提示音",
    settingHaptic = "震動",
    settingHapticSubOn = "點擊展開子項設定",
    settingHapticSubOff = "已全部關閉",
    subUiHaptic = "按鍵與切步震動",
    subManualCapHaptic = "手動擷取震動",
    subAutoCapHaptic = "自動擷取成功震動",
    aboutTagline = "輕量、離線、零廣告的全能 3D 魔方求解與練習工具。",
    aboutBullets = "• 涵蓋 12 種魔方：二階至七階正階（2×2–7×7）、金字塔、斜轉、五魔方、SQ-1、鏡面與魔粽\n• 離線 CIELAB 均衡掃色 + 自動擷取（支援 2–7 階、金字塔、斜轉、五魔方），異形魔方提供 3D 互動錄入\n• OpenGL ES 2.0 絲滑 3D 分步引導，支援倍速/步間停頓、高階分階段跳轉與內/寬層差異箭頭\n• 內建全 12 種魔方花式圖案庫、WCA 競速計時器與入門/進階公式教學",
    colorNames = mapOf(
        CubeColor.U to "白", CubeColor.R to "紅", CubeColor.F to "綠",
        CubeColor.D to "黃", CubeColor.L to "橙", CubeColor.B to "藍"
    ),
    faceLabels = mapOf(
        CubeFace.U to "頂面", CubeFace.R to "右面", CubeFace.F to "前面",
        CubeFace.D to "底面", CubeFace.L to "左面", CubeFace.B to "背面"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "中心還原",
        StageKind.EDGES to "合併稜塊",
        StageKind.REDUCED to "降階復原",
        StageKind.REDUCED_PARITY to "降階復原(含奇偶)"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "白心朝鏡頭 · 藍面朝上",
        CubeFace.R to "向左翻 90°：紅心朝鏡頭 · 保持藍面朝上",
        CubeFace.F to "水平翻至對面：綠心朝鏡頭 · 保持白面朝上",
        CubeFace.D to "繼續向左翻 90°：黃心朝鏡頭 · 保持藍面朝上",
        CubeFace.L to "繼續向左翻 90°：橙心朝鏡頭 · 保持藍面朝上",
        CubeFace.B to "藍心朝鏡頭 · 白面朝上"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "任意選一面朝向鏡頭作為第 1 面",
        CubeFace.R to "保持頂面不變，向左轉 90° 掃右側面",
        CubeFace.B to "保持頂面不變，繼續向左轉 90° 掃背面",
        CubeFace.L to "保持頂面不變，繼續向左轉 90° 掃左側面",
        CubeFace.U to "向左轉回第 1 面，再向下翻 90° 掃頂面",
        CubeFace.D to "從頂面直接向上翻 180° 掃底面"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "保持該面朝上（基準頂）",
        CubeFace.R to "保持基準頂朝上",
        CubeFace.B to "保持基準頂朝上",
        CubeFace.L to "保持基準頂朝上",
        CubeFace.U to "頂部朝向原背面",
        CubeFace.D to "頂部朝向原第 1 面"
    ),
    layerNames = mapOf(
        MoveLayer.OUTER to "",
        MoveLayer.WIDE to "兩層",
        MoveLayer.INNER to "內層",
        MoveLayer.WIDE_3 to "三層",
        MoveLayer.INNER_3 to "三內層"
    ),
    moveActionCw = "順時針轉 90°",
    moveActionCcw = "逆時針轉 90°",
    moveAction180 = "旋轉 180°",
    msgScrambled = { n -> "已隨機打亂 $n 步，點擊「一鍵求解」開始" },
    msgSolved = { n, ms -> "已找到 $n 步解法（耗時 ${ms}ms）" },
    msgAlreadySolved = "目前魔方已是還原狀態",
    msgUnfilledEdit = { n -> "還有 $n 個色塊未填色，請補全後再求解" },
    msgScanDoneClean = "6 面辨識完成，請快速核對後點擊「校驗並求解」",
    msgScanDoneLowConf = { n -> "6 面辨識完成，有 $n 個色塊（黃框標註）建議重點核對" },
    solverErrors = mapOf(
        1 to "顏色數量有誤，請核對每種顏色數量是否相等且中心塊各不相同",
        2 to "稜塊組合異常，請重點核對邊塊顏色",
        3 to "偵測到單個稜塊翻轉（物理上無法還原），請檢查稜塊顏色",
        4 to "角塊組合異常，請重點核對角塊顏色",
        5 to "偵測到單個角塊扭轉（物理上無法還原），請檢查角塊顏色",
        6 to "奇偶校驗錯誤（疑似兩塊稜/角互換），請核對相近色（紅/橙、白/黃）",
        7 to "在最大步數內未找到解法，請重試",
        8 to "求解逾時，請稍後再試",
        -1 to "魔方狀態無法求解，請檢查顏色錄入是否正確"
    )
)

private val EN_STRINGS = AppStrings(
    language = AppLanguage.EN,
    followSystem = "System",
    rememberLast = "Last Used",
    done = "Done",
    close = "Close",
    back = "Back",
    reset = "Reset",
    clearAll = "Clear All",
    replay = "Replay",
    menu = "Menu",
    settings = "Settings",
    about = "About",
    exitPrompt = "Press back again to exit",
    size2Short = "2×2",
    size3Short = "3×3",
    size4Short = "4×4",
    size5Short = "5×5",
    size6Short = "6×6",
    size7Short = "7×7",
    size2Option = "2×2 Pocket",
    size3Option = "3×3 Standard",
    size4Option = "4×4 Revenge",
    size5Option = "5×5 Professor",
    size6Option = "6×6 V-Cube 6",
    size7Option = "7×7 V-Cube 7",
    scramble = "Scramble",
    resetSolved = "Reset Cube",
    recenter = "Center",
    handTwist = "Twist",
    dragHint = "Drag to orbit · Double-tap to reset view",
    solveNow = "Solve Cube",
    cameraScan = "Camera Scan",
    manualInput = "Manual Input",
    stepProgress = { cur, total -> "Step $cur / $total" },
    rescan = "Rescan",
    editColors = "Edit",
    solvedDone = "Cube solved!",
    prevStep = "Previous",
    nextStep = "Next",
    play = "Play",
    pause = "Pause",
    editTitleManual = "Manual Color Input",
    editTitleVerify = "Review Scanned Colors",
    eraserLabel = "Erase",
    emptyCount = { "$it empty" },
    rescanShort = "Rescan",
    scanShort = "Scan",
    verifyAndSolve = "Verify & Solve",
    torch = "Flashlight",
    scanPermTitle = "Camera permission needed",
    scanPermBody = "All scanning runs 100% offline on device.\nYou can also use Manual Input instead.",
    grantCamera = "Grant Permission",
    switchToManual = "Use Manual Input",
    autoCapture = "Auto Scan",
    autoCapturing = "Auto Scanning",
    currentScan3x3 = { face, col, done -> "Scanning: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "Scanning: Face $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "Capture $face ($col)" },
    captureFaceCenterless = { step -> "Capture Face $step" },
    topTowardColor = { col -> "Top toward $col" },
    faceThumbCenterless = { step -> "F$step" },
    wrongFaceWarning = { det, exp -> "Center looks $det — wrong face? (Expected $exp)" },
    settingTheme = "Appearance",
    themeLight = "Light",
    themeDark = "Dark",
    settingLanguage = "Language",
    settingDefaultCube = "Startup Cube",
    settingSound = "Sound Effects",
    settingSoundSubOn = "Tap to configure",
    settingSoundSubOff = "All muted",
    subTurnSound = "Cube turn click",
    subManualCapSound = "Manual scan sound",
    subAutoCapSound = "Auto scan success sound",
    settingHaptic = "Haptics",
    settingHapticSubOn = "Tap to configure",
    settingHapticSubOff = "All off",
    subUiHaptic = "Buttons & steps",
    subManualCapHaptic = "Manual scan vibrate",
    subAutoCapHaptic = "Auto scan success vibrate",
    aboutTagline = "Lightweight, offline, ad-free 3D twisty-puzzle solver & companion.",
    aboutBullets = "• 12 puzzles: 2×2–7×7 cubes, Pyraminx, Skewb, Megaminx, Square-1, Mirror Cube & Mastermorphix\n• Offline CIELAB balanced camera scan + auto-capture (2×2–7×7, Pyraminx, Skewb, Megaminx) & 3D manual input for shape mods\n• Smooth OpenGL ES 2.0 step-by-step 3D playback with speed/pause controls, stage jumps & slice arrows\n• Pattern library, WCA timer & Beginner/Advanced tutorials for all 12 puzzles",
    colorNames = mapOf(
        CubeColor.U to "W", CubeColor.R to "R", CubeColor.F to "G",
        CubeColor.D to "Y", CubeColor.L to "O", CubeColor.B to "B"
    ),
    faceLabels = mapOf(
        CubeFace.U to "Top", CubeFace.R to "Right", CubeFace.F to "Front",
        CubeFace.D to "Bottom", CubeFace.L to "Left", CubeFace.B to "Back"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "Centers",
        StageKind.EDGES to "Edges",
        StageKind.REDUCED to "3×3 Solve",
        StageKind.REDUCED_PARITY to "Solve (Parity)"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "White facing camera · Blue on top",
        CubeFace.R to "Turn left 90°: Red front · Blue on top",
        CubeFace.F to "Turn horizontally: Green front · White on top",
        CubeFace.D to "Turn left 90°: Yellow front · Blue on top",
        CubeFace.L to "Turn left 90°: Orange front · Blue on top",
        CubeFace.B to "Blue facing camera · White on top"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "Hold any face toward camera as Face 1",
        CubeFace.R to "Keep top steady, turn left 90° to Right",
        CubeFace.B to "Keep top steady, turn left 90° to Back",
        CubeFace.L to "Keep top steady, turn left 90° to Left",
        CubeFace.U to "Return to Face 1, tilt down 90° to Top",
        CubeFace.D to "Tilt up 180° from Top to Bottom"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "Keep this edge on top",
        CubeFace.R to "Keep reference top up",
        CubeFace.B to "Keep reference top up",
        CubeFace.L to "Keep reference top up",
        CubeFace.U to "Top toward original Back",
        CubeFace.D to "Top toward original Face 1"
    ),
    layerNames = mapOf(
        MoveLayer.OUTER to "",
        MoveLayer.WIDE to "Wide",
        MoveLayer.INNER to "Inner",
        MoveLayer.WIDE_3 to "3-Wide",
        MoveLayer.INNER_3 to "3-Inner"
    ),
    moveActionCw = "90° CW",
    moveActionCcw = "90° CCW",
    moveAction180 = "180°",
    moveInstructionFormatter = { layer, face, act ->
        if (layer.isEmpty()) "$face $act" else "$face $layer $act"
    },
    msgScrambled = { n -> "Scrambled $n moves. Tap Solve to start." },
    msgSolved = { n, ms -> "Found $n moves in ${ms}ms" },
    msgAlreadySolved = "Cube is already solved",
    msgUnfilledEdit = { n -> "$n stickers are empty. Fill them first." },
    msgScanDoneClean = "All 6 faces scanned. Review and tap Verify & Solve.",
    msgScanDoneLowConf = { n -> "Scan complete. Check $n amber-marked stickers." },
    solverErrors = mapOf(
        1 to "Invalid sticker counts or duplicate centers.",
        2 to "Invalid edge combination. Double-check edge stickers.",
        3 to "Flipped edge detected (physically unsolvable).",
        4 to "Invalid corner combination. Double-check corner stickers.",
        5 to "Twisted corner detected (physically unsolvable).",
        6 to "Parity error. Check similar colors (Red/Orange, White/Yellow).",
        7 to "No solution found within move limit.",
        8 to "Solver timed out. Please try again.",
        -1 to "Invalid cube state. Please verify colors."
    )
)

private val JA_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.JA,
    skewbShort = "スキューブ",
    skewbOption = "スキューブ",
    megaminxShort = "メガミンクス",
    megaminxOption = "メガミンクス",
    megaminxCw = "時計回り 72°",
    megaminxCcw = "反時計回り 72°",
    square1Short = "SQ-1",
    square1Option = "スクエア1",
    square1SliceDesc = "右半分を180°反転",
    mirrorShort = "ミラー",
    mirrorOption = "ミラーキューブ",
    mastermorphixShort = "モーフィックス",
    mastermorphixOption = "マスターモーフィックス",
    pyraminxShort = "ピラミンクス",
    pyraminxOption = "ピラミンクス",
    pyraminxTipLabel = "先端",
    pyraminxCw = "時計回り 120°",
    pyraminxCcw = "反時計回り 120°",
    followSystem = "システムに従う",
    rememberLast = "前回を記憶",
    done = "完了",
    close = "閉じる",
    back = "戻る",
    reset = "リセット",
    clearAll = "すべて消去",
    replay = "再生",
    menu = "メニュー",
    settings = "設定",
    about = "このアプリについて",
    exitPrompt = "もう一度戻ると終了します",
    size2Short = "2×2",
    size3Short = "3×3",
    size4Short = "4×4",
    size2Option = "2×2 ポケット",
    size3Option = "3×3 スタンダード",
    size4Option = "4×4 リベンジ",
    size5Option = "5×5 プロフェッサー",
    scramble = "シャッフル",
    resetSolved = "完成状態に戻す",
    recenter = "正面",
    handTwist = "手回し",
    dragHint = "ドラッグで回転 · ダブルタップで正面",
    solveNow = "解法を計算",
    cameraScan = "カメラ読取",
    manualInput = "手動入力",
    stepProgress = { cur, total -> "ステップ $cur / $total" },
    rescan = "再スキャン",
    editColors = "色修正",
    solvedDone = "完成しました！",
    prevStep = "前へ",
    nextStep = "次へ",
    play = "自動再生",
    pause = "一時停止",
    editTitleManual = "手動カラー入力",
    editTitleVerify = "読取結果の確認",
    eraserLabel = "消去",
    emptyCount = { "空 $it" },
    rescanShort = "再撮",
    scanShort = "読取",
    verifyAndSolve = "確認して解く",
    torch = "ライト",
    scanPermTitle = "カメラの権限が必要です",
    scanPermBody = "読取は端末内でオフライン処理されます。\n手動入力を使うこともできます。",
    grantCamera = "権限を許可",
    switchToManual = "手動入力に切替",
    autoCapture = "自動撮影",
    autoCapturing = "自動撮影中",
    currentScan3x3 = { face, col, done -> "読取中：$face（${col}） · $done/6" },
    currentScanCenterless = { step, done -> "読取中：第 $step/6 面 · $done/6" },
    captureFace3x3 = { face, col -> "$face（$col）を撮影" },
    captureFaceCenterless = { step -> "第 $step 面を撮影" },
    topTowardColor = { col -> "上側を${col}面に" },
    faceThumbCenterless = { step -> "${step}面" },
    wrongFaceWarning = { det, exp -> "中央が${det}のようです。面が違う可能性があります（${exp}面）" },
    settingTheme = "外観テーマ",
    themeLight = "ライト",
    themeDark = "ダーク",
    settingLanguage = "言語",
    settingDefaultCube = "起動時のキューブ",
    settingSound = "サウンド",
    settingSoundSubOn = "タップして詳細設定",
    settingSoundSubOff = "ミュート中",
    subTurnSound = "回転クリック音",
    subManualCapSound = "手動撮影音",
    subAutoCapSound = "自動撮影成功音",
    settingHaptic = "バイブレーション",
    settingHapticSubOn = "タップして詳細設定",
    settingHapticSubOff = "すべてオフ",
    subUiHaptic = "ボタン・ステップ振動",
    subManualCapHaptic = "手動撮影振動",
    subAutoCapHaptic = "自動撮影成功振動",
    aboutTagline = "軽量・オフライン・広告なしの 12 種対応 3D パズル解法＆練習アプリ。",
    aboutBullets = "• 全 12 種対応：2×2〜7×7、ピラミンクス、スキューブ、メガミンクス、SQ-1、ミラー、マスターモーフィックス\n• オフライン CIELAB カメラ読取＋自動撮影（2×2〜7×7・ピラミンクス・スキューブ・メガミンクス）＆変形系 3D 手動入力\n• OpenGL ES 2.0 滑らかな 3D ガイド（速度・間隔調整、高次ステージ移動、内層・多層矢印）\n• 全 12 種の模様集・WCA タイマー・初級/上級手順集",
    colorNames = mapOf(
        CubeColor.U to "白", CubeColor.R to "赤", CubeColor.F to "緑",
        CubeColor.D to "黄", CubeColor.L to "橙", CubeColor.B to "青"
    ),
    faceLabels = mapOf(
        CubeFace.U to "上面", CubeFace.R to "右面", CubeFace.F to "前面",
        CubeFace.D to "下面", CubeFace.L to "左面", CubeFace.B to "背面"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "センター",
        StageKind.EDGES to "エッジ",
        StageKind.REDUCED to "3×3 解法",
        StageKind.REDUCED_PARITY to "解法(パリティ)"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "白を正面 · 青を上に",
        CubeFace.R to "左へ 90°：赤を正面 · 青を上に",
        CubeFace.F to "横へ回す：緑を正面 · 白を上に",
        CubeFace.D to "左へ 90°：黄を正面 · 青を上に",
        CubeFace.L to "左へ 90°：橙を正面 · 青を上に",
        CubeFace.B to "青を正面 · 白を上に"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "任意の面を正面にして 1 面目を撮影",
        CubeFace.R to "上を固定して左へ 90° 回し右面へ",
        CubeFace.B to "上を固定してさらに左へ 90° 回し背面へ",
        CubeFace.L to "上を固定してさらに左へ 90° 回し左面へ",
        CubeFace.U to "1 面目に戻し手前に 90° 倒して上面へ",
        CubeFace.D to "上面から 180° 返して下面へ"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "この向きを上（基準）に保持",
        CubeFace.R to "基準の上を維持",
        CubeFace.B to "基準の上を維持",
        CubeFace.L to "基準の上を維持",
        CubeFace.U to "上側を元の背面へ",
        CubeFace.D to "上側を元の 1 面目へ"
    ),
    layerNames = mapOf(MoveLayer.OUTER to "", MoveLayer.WIDE to "2層", MoveLayer.INNER to "内層", MoveLayer.WIDE_3 to "3層", MoveLayer.INNER_3 to "第3内層"),
    moveActionCw = "時計回り 90°",
    moveActionCcw = "反時計回り 90°",
    moveAction180 = "180° 回転",
    moveInstructionFormatter = { layer, face, act -> "$face$layer $act" },
    msgScrambled = { n -> "${n}手シャッフルしました。「解法を計算」を押してください" },
    msgSolved = { n, ms -> "${n}手の解法を ${ms}ms で発見" },
    msgAlreadySolved = "すでに完成状態です",
    msgUnfilledEdit = { n -> "未入力のマスが $n 個あります" },
    msgScanDoneClean = "6 面の読取完了。確認して解いてください",
    msgScanDoneLowConf = { n -> "6 面完了。黄枠の $n 箇所を確認してください" },
    solverErrors = mapOf(
        1 to "色の個数が正しくありません。各色の数を確認してください",
        2 to "エッジの組み合わせが不正です",
        3 to "エッジの反転が検出されました（解けません）",
        4 to "コーナーの組み合わせが不正です",
        5 to "コーナーのねじれが検出されました（解けません）",
        6 to "パリティエラーです。似た色（赤/橙、白/黄）を確認してください",
        7 to "制限手数内に解法が見つかりませんでした",
        8 to "タイムアウトしました。もう一度お試しください",
        -1 to "キューブの状態が不正です"
    )
)

private val KO_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.KO,
    skewbShort = "스큐브",
    skewbOption = "스큐브",
    megaminxShort = "메가밍크스",
    megaminxOption = "메가밍크스",
    megaminxCw = "시계방향 72°",
    megaminxCcw = "반시계방향 72°",
    square1Short = "SQ-1",
    square1Option = "스퀘어-1",
    square1SliceDesc = "오른쪽 180° 절단 회전",
    mirrorShort = "미러",
    mirrorOption = "미러 큐브",
    mastermorphixShort = "모픽스",
    mastermorphixOption = "마스터모픽스",
    pyraminxShort = "피라밍크스",
    pyraminxOption = "피라밍크스",
    pyraminxTipLabel = "팁",
    pyraminxCw = "시계방향 120°",
    pyraminxCcw = "반시계 120°",
    followSystem = "시스템 설정",
    rememberLast = "이전 상태 기억",
    done = "완료",
    close = "닫기",
    back = "뒤로",
    reset = "초기화",
    clearAll = "전체 지우기",
    replay = "다시 보기",
    menu = "메뉴",
    settings = "설정",
    about = "정보",
    exitPrompt = "한 번 더 누르면 종료됩니다",
    scramble = "섞기",
    resetSolved = "완성 상태",
    recenter = "정렬",
    handTwist = "손회전",
    dragHint = "드래그 회전 · 두 번 탭하여 정렬",
    solveNow = "풀이 시작",
    cameraScan = "카메라 스캔",
    manualInput = "직접 입력",
    stepProgress = { cur, total -> "$cur / $total 단계" },
    rescan = "다시 스캔",
    editColors = "수정",
    solvedDone = "모두 맞췄습니다!",
    prevStep = "이전",
    nextStep = "다음",
    play = "자동 재생",
    pause = "일시정지",
    editTitleManual = "직접 색상 입력",
    editTitleVerify = "스캔 결과 확인",
    eraserLabel = "지우개",
    emptyCount = { "빈칸 $it" },
    rescanShort = "재스캔",
    scanShort = "스캔",
    verifyAndSolve = "확인 및 풀이",
    torch = "플래시",
    scanPermTitle = "카메라 권한이 필요합니다",
    scanPermBody = "스캔은 기기 내에서 오프라인으로 처리됩니다.\n직접 입력도 사용할 수 있습니다.",
    grantCamera = "권한 허용",
    switchToManual = "직접 입력으로 전환",
    autoCapture = "자동 촬영",
    autoCapturing = "자동 촬영 중",
    currentScan3x3 = { face, col, done -> "스캔 중: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "스캔 중: $step/6면 · $done/6" },
    captureFace3x3 = { face, col -> "$face ($col) 촬영" },
    captureFaceCenterless = { step -> "${step}면 촬영" },
    topTowardColor = { col -> "위쪽을 $col 면으로" },
    faceThumbCenterless = { step -> "${step}면" },
    wrongFaceWarning = { det, exp -> "중앙이 $det 색입니다. 면이 다른 것 같습니다 ($exp)" },
    settingTheme = "테마",
    themeLight = "라이트",
    themeDark = "다크",
    settingLanguage = "언어",
    settingDefaultCube = "시작 큐브",
    settingSound = "소리",
    settingSoundSubOn = "눌러서 세부 설정",
    settingSoundSubOff = "전체 음소거",
    subTurnSound = "회전 클릭음",
    subManualCapSound = "수동 촬영음",
    subAutoCapSound = "자동 촬영 성공음",
    settingHaptic = "진동",
    settingHapticSubOn = "눌러서 세부 설정",
    settingHapticSubOff = "전체 꺼짐",
    subUiHaptic = "버튼 및 단계 진동",
    subManualCapHaptic = "수동 촬영 진동",
    subAutoCapHaptic = "자동 촬영 성공 진동",
    aboutTagline = "가볍고 오프라인이며 광고 없는 12종 3D 큐브 솔버 및 연습 앱.",
    aboutBullets = "• 12종 퍼즐 지원: 2×2~7×7, 피라밍크스, 스큐브, 메가밍크스, SQ-1, 미러 큐브, 마스터모픽스\n• 오프라인 CIELAB 카메라 스캔 + 자동 촬영(2×2~7×7, 피라밍크스, 스큐브, 메가밍크스) 및 변형 큐브 3D 수동 입력\n• OpenGL ES 2.0 부드러운 3D 단계 가이드(배속/간격 조절, 고차 단계 점프, 내부/다층 화살표)\n• 12종 전체 패턴 라이브러리, WCA 타이머, 초급/고급 공식 학습",
    colorNames = mapOf(
        CubeColor.U to "백", CubeColor.R to "적", CubeColor.F to "녹",
        CubeColor.D to "황", CubeColor.L to "주", CubeColor.B to "청"
    ),
    faceLabels = mapOf(
        CubeFace.U to "윗면", CubeFace.R to "오른면", CubeFace.F to "앞면",
        CubeFace.D to "아랫면", CubeFace.L to "왼면", CubeFace.B to "뒷면"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "센터",
        StageKind.EDGES to "엣지",
        StageKind.REDUCED to "3×3 풀이",
        StageKind.REDUCED_PARITY to "풀이(패리티)"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "흰색 정면 · 파랑 위쪽",
        CubeFace.R to "왼쪽으로 90°: 빨강 정면 · 파랑 위쪽",
        CubeFace.F to "수평 회전: 초록 정면 · 흰색 위쪽",
        CubeFace.D to "왼쪽으로 90°: 노랑 정면 · 파랑 위쪽",
        CubeFace.L to "왼쪽으로 90°: 주황 정면 · 파랑 위쪽",
        CubeFace.B to "파랑 정면 · 흰색 위쪽"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "원하는 면을 정면으로 두고 1면 스캔",
        CubeFace.R to "윗면 유지, 왼쪽으로 90° 돌려 오른면",
        CubeFace.B to "윗면 유지, 왼쪽으로 90° 돌려 뒷면",
        CubeFace.L to "윗면 유지, 왼쪽으로 90° 돌려 왼면",
        CubeFace.U to "1면으로 돌아와 아래로 90° 기울여 윗면",
        CubeFace.D to "윗면에서 180° 돌려 아랫면"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "기준 위쪽 유지",
        CubeFace.R to "기준 위쪽 유지",
        CubeFace.B to "기준 위쪽 유지",
        CubeFace.L to "기준 위쪽 유지",
        CubeFace.U to "위쪽을 원래 뒷면으로",
        CubeFace.D to "위쪽을 원래 1면으로"
    ),
    layerNames = mapOf(MoveLayer.OUTER to "", MoveLayer.WIDE to "2층", MoveLayer.INNER to "안쪽", MoveLayer.WIDE_3 to "3층", MoveLayer.INNER_3 to "3번째"),
    moveActionCw = "시계 90°",
    moveActionCcw = "반시계 90°",
    moveAction180 = "180° 회전",
    moveInstructionFormatter = { layer, face, act -> "$face $layer $act".replace("  ", " ") },
    msgScrambled = { n -> "${n}회 섞었습니다. 풀이 시작을 누르세요." },
    msgSolved = { n, ms -> "${n}회 해법을 ${ms}ms 만에 찾았습니다" },
    msgAlreadySolved = "이미 완성된 상태입니다",
    msgUnfilledEdit = { n -> "비어 있는 칸이 ${n}개 있습니다." },
    msgScanDoneClean = "6면 스캔 완료. 확인 후 풀이하세요.",
    msgScanDoneLowConf = { n -> "6면 완료. 노란 테두리 ${n}칸을 확인하세요." },
    solverErrors = mapOf(
        1 to "색상 개수가 올바르지 않습니다.",
        2 to "엣지 조합이 잘못되었습니다.",
        3 to "뒤집힌 엣지가 감지되었습니다.",
        4 to "코너 조합이 잘못되었습니다.",
        5 to "비틀린 코너가 감지되었습니다.",
        6 to "패리티 오류입니다. 비슷한 색상을 확인하세요.",
        7 to "제한 횟수 내 해법을 찾지 못했습니다.",
        8 to "시간이 초과되었습니다.",
        -1 to "올바르지 않은 큐브 상태입니다."
    )
)

private val ES_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.ES,
    megaminxShort = "Megaminx",
    megaminxOption = "Megaminx",
    megaminxCw = "72° horario",
    megaminxCcw = "72° antihorario",
    square1SliceDesc = "Corte 180°",
    mirrorShort = "Espejo",
    mirrorOption = "Cubo Espejo",
    followSystem = "Sistema",
    rememberLast = "Último uso",
    done = "Listo",
    close = "Cerrar",
    back = "Atrás",
    reset = "Reiniciar",
    clearAll = "Vaciar",
    replay = "Repetir",
    menu = "Menú",
    settings = "Ajustes",
    about = "Acerca de",
    exitPrompt = "Pulsa atrás otra vez para salir",
    scramble = "Mezclar",
    resetSolved = "Restablecer",
    recenter = "Centrar",
    handTwist = "Girar",
    dragHint = "Arrastra para girar · Doble toque para centrar",
    solveNow = "Resolver",
    cameraScan = "Escanear",
    manualInput = "Manual",
    stepProgress = { cur, total -> "Paso $cur / $total" },
    rescan = "Reescanear",
    editColors = "Editar",
    solvedDone = "¡Cubo resuelto!",
    prevStep = "Anterior",
    nextStep = "Siguiente",
    play = "Reproducir",
    pause = "Pausa",
    editTitleManual = "Entrada manual",
    editTitleVerify = "Revisar escaneo",
    eraserLabel = "Borrar",
    emptyCount = { "$it vac." },
    rescanShort = "Reesc.",
    scanShort = "Cámara",
    verifyAndSolve = "Verificar y resolver",
    torch = "Linterna",
    scanPermTitle = "Se requiere permiso de cámara",
    scanPermBody = "El escaneo funciona 100% sin conexión.\nTambién puedes usar la entrada manual.",
    grantCamera = "Permitir cámara",
    switchToManual = "Usar entrada manual",
    autoCapture = "Auto",
    autoCapturing = "Escaneo auto",
    currentScan3x3 = { face, col, done -> "Cara: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "Cara $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "Capturar $face ($col)" },
    captureFaceCenterless = { step -> "Capturar cara $step" },
    topTowardColor = { col -> "Arriba hacia $col" },
    faceThumbCenterless = { step -> "C$step" },
    wrongFaceWarning = { det, exp -> "Centro parece $det — ¿cara incorrecta? ($exp)" },
    settingTheme = "Apariencia",
    themeLight = "Claro",
    themeDark = "Oscuro",
    settingLanguage = "Idioma",
    settingDefaultCube = "Cubo inicial",
    settingSound = "Sonido",
    settingSoundSubOn = "Toca para ajustar",
    settingSoundSubOff = "Silenciado",
    subTurnSound = "Clic de giro",
    subManualCapSound = "Sonido captura manual",
    subAutoCapSound = "Sonido captura auto",
    settingHaptic = "Vibración",
    settingHapticSubOn = "Toca para ajustar",
    settingHapticSubOff = "Desactivado",
    subUiHaptic = "Botones y pasos",
    subManualCapHaptic = "Vibración manual",
    subAutoCapHaptic = "Vibración auto",
    aboutTagline = "Solucionador 3D y compañero de práctica ligero, sin conexión y sin anuncios.",
    aboutBullets = "• 12 puzles: cubos 2×2–7×7, Pyraminx, Skewb, Megaminx, Square-1, Cubo Espejo y Mastermorphix\n• Escaneo CIELAB offline + captura auto (2×2–7×7, Pyraminx, Skewb, Megaminx) y entrada 3D interactiva para variantes de forma\n• Guía 3D fluida en OpenGL ES 2.0 con velocidad/pausa entre pasos, salto de etapas y flechas de capas internas\n• Biblioteca de patrones, cronómetro WCA y tutoriales Básico/Avanzado para los 12 puzles",
    colorNames = mapOf(
        CubeColor.U to "B", CubeColor.R to "R", CubeColor.F to "V",
        CubeColor.D to "A", CubeColor.L to "N", CubeColor.B to "Az"
    ),
    faceLabels = mapOf(
        CubeFace.U to "Arriba", CubeFace.R to "Derecha", CubeFace.F to "Frente",
        CubeFace.D to "Abajo", CubeFace.L to "Izquierda", CubeFace.B to "Atrás"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "Centros",
        StageKind.EDGES to "Aristas",
        StageKind.REDUCED to "Resolver 3×3",
        StageKind.REDUCED_PARITY to "Paridad"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "Blanco al frente · Azul arriba",
        CubeFace.R to "Gira izq. 90°: Rojo frente · Azul arriba",
        CubeFace.F to "Gira lateral: Verde frente · Blanco arriba",
        CubeFace.D to "Gira izq. 90°: Amarillo frente · Azul arriba",
        CubeFace.L to "Gira izq. 90°: Naranja frente · Azul arriba",
        CubeFace.B to "Azul al frente · Blanco arriba"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "Elige cualquier cara como Cara 1",
        CubeFace.R to "Mantén arriba, gira izq. 90° a Derecha",
        CubeFace.B to "Mantén arriba, gira izq. 90° a Atrás",
        CubeFace.L to "Mantén arriba, gira izq. 90° a Izquierda",
        CubeFace.U to "Vuelve a Cara 1 e inclina abajo 90°",
        CubeFace.D to "Desde Arriba gira 180° a Abajo"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "Mantén este borde arriba",
        CubeFace.R to "Mantén referencia arriba",
        CubeFace.B to "Mantén referencia arriba",
        CubeFace.L to "Mantén referencia arriba",
        CubeFace.U to "Arriba hacia Atrás orig.",
        CubeFace.D to "Arriba hacia Cara 1"
    ),
    layerNames = mapOf(MoveLayer.OUTER to "", MoveLayer.WIDE to "Doble", MoveLayer.INNER to "Interna", MoveLayer.WIDE_3 to "Triple", MoveLayer.INNER_3 to "3.ª int."),
    moveActionCw = "90° horario",
    moveActionCcw = "90° antihorario",
    moveAction180 = "180°",
    msgScrambled = { n -> "Mezclado $n mov. Pulsa Resolver." },
    msgSolved = { n, ms -> "$n movimientos en ${ms}ms" },
    msgAlreadySolved = "El cubo ya está resuelto",
    msgUnfilledEdit = { n -> "Faltan $n casillas por pintar." },
    msgScanDoneClean = "6 caras listas. Revisa y resuelve.",
    msgScanDoneLowConf = { n -> "Escaneo listo. Revisa $n casillas ámbar." }
)

private val FR_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.FR,
    megaminxShort = "Megaminx",
    megaminxOption = "Megaminx",
    megaminxCw = "72° horaire",
    megaminxCcw = "72° antihoraire",
    square1SliceDesc = "Coupe 180°",
    mirrorShort = "Miroir",
    mirrorOption = "Cube Miroir",
    followSystem = "Système",
    rememberLast = "Dernier",
    done = "OK",
    close = "Fermer",
    back = "Retour",
    reset = "Réinit.",
    clearAll = "Tout vider",
    replay = "Revoir",
    menu = "Menu",
    settings = "Paramètres",
    about = "À propos",
    exitPrompt = "Appuyez encore pour quitter",
    scramble = "Mélanger",
    resetSolved = "Réinitialiser",
    recenter = "Centrer",
    handTwist = "Tourner",
    dragHint = "Glisser pour tourner · Double-tap recentrer",
    solveNow = "Résoudre",
    cameraScan = "Scanner",
    manualInput = "Manuel",
    stepProgress = { cur, total -> "Étape $cur / $total" },
    rescan = "Rescanner",
    editColors = "Éditer",
    solvedDone = "Cube résolu !",
    prevStep = "Préc.",
    nextStep = "Suiv.",
    play = "Lecture",
    pause = "Pause",
    editTitleManual = "Saisie manuelle",
    editTitleVerify = "Vérifier le scan",
    eraserLabel = "Effacer",
    emptyCount = { "$it vide" },
    rescanShort = "Scan",
    scanShort = "Scan",
    verifyAndSolve = "Vérifier et résoudre",
    torch = "Flash",
    scanPermTitle = "Autorisation caméra requise",
    scanPermBody = "Le scan fonctionne 100% hors ligne.\nVous pouvez aussi saisir manuellement.",
    grantCamera = "Autoriser",
    switchToManual = "Saisie manuelle",
    autoCapture = "Auto",
    autoCapturing = "Scan auto",
    currentScan3x3 = { face, col, done -> "Face : $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "Face $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "Capturer $face ($col)" },
    captureFaceCenterless = { step -> "Capturer face $step" },
    topTowardColor = { col -> "Haut vers $col" },
    faceThumbCenterless = { step -> "F$step" },
    wrongFaceWarning = { det, exp -> "Centre $det détecté — mauvaise face ? ($exp)" },
    settingTheme = "Apparence",
    themeLight = "Clair",
    themeDark = "Sombre",
    settingLanguage = "Langue",
    settingDefaultCube = "Cube au démarrage",
    settingSound = "Son",
    settingSoundSubOn = "Touchez pour régler",
    settingSoundSubOff = "Coupé",
    subTurnSound = "Clic de rotation",
    subManualCapSound = "Son capture manuelle",
    subAutoCapSound = "Son capture auto",
    settingHaptic = "Vibration",
    settingHapticSubOn = "Touchez pour régler",
    settingHapticSubOff = "Désactivé",
    subUiHaptic = "Boutons et étapes",
    subManualCapHaptic = "Vibration manuelle",
    subAutoCapHaptic = "Vibration auto",
    aboutTagline = "Solveur 3D et compagnon d'entraînement léger, hors ligne et sans pub.",
    aboutBullets = "• 12 casse-têtes : cubes 2×2–7×7, Pyraminx, Skewb, Megaminx, Square-1, Cube Miroir et Mastermorphix\n• Scan CIELAB hors ligne + capture auto (2×2–7×7, Pyraminx, Skewb, Megaminx) et saisie 3D interactive pour les variantes de forme\n• Guide 3D fluide OpenGL ES 2.0 avec vitesse/pause entre coups, saut d'étapes et flèches internes/multi-couches\n• Bibliothèque de motifs, chrono WCA et tutoriels Débutant/Avancé pour les 12 puzzles",
    colorNames = mapOf(
        CubeColor.U to "B", CubeColor.R to "R", CubeColor.F to "V",
        CubeColor.D to "J", CubeColor.L to "O", CubeColor.B to "Bl"
    ),
    faceLabels = mapOf(
        CubeFace.U to "Haut", CubeFace.R to "Droite", CubeFace.F to "Avant",
        CubeFace.D to "Bas", CubeFace.L to "Gauche", CubeFace.B to "Arrière"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "Centres",
        StageKind.EDGES to "Arêtes",
        StageKind.REDUCED to "Résoudre 3×3",
        StageKind.REDUCED_PARITY to "Parité"
    ),
    layerNames = mapOf(MoveLayer.OUTER to "", MoveLayer.WIDE to "Double", MoveLayer.INNER to "Interne", MoveLayer.WIDE_3 to "Triple", MoveLayer.INNER_3 to "3e int."),
    moveActionCw = "90° horaire",
    moveActionCcw = "90° anti-h.",
    moveAction180 = "180°",
    msgScrambled = { n -> "Mélangé ($n coups). Touchez Résoudre." },
    msgSolved = { n, ms -> "$n coups trouvés en ${ms}ms" },
    msgAlreadySolved = "Le cube est déjà résolu",
    msgUnfilledEdit = { n -> "$n cases vides à remplir." },
    msgScanDoneClean = "6 faces scannées. Vérifiez et résolvez.",
    msgScanDoneLowConf = { n -> "Scan terminé. Vérifiez $n cases ambre." }
)

private val DE_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.DE,
    megaminxShort = "Megaminx",
    megaminxOption = "Megaminx",
    megaminxCw = "72° im Uhrz.",
    megaminxCcw = "72° gegen Uhrz.",
    square1SliceDesc = "Schnitt 180°",
    mirrorShort = "Spiegel",
    mirrorOption = "Mirror Cube",
    followSystem = "System",
    rememberLast = "Zuletzt",
    done = "Fertig",
    close = "Schließen",
    back = "Zurück",
    reset = "Reset",
    clearAll = "Leeren",
    replay = "Nochmal",
    menu = "Menü",
    settings = "Einstellungen",
    about = "Über",
    exitPrompt = "Nochmal zurück zum Beenden",
    scramble = "Mischen",
    resetSolved = "Zurücksetzen",
    recenter = "Zentrieren",
    handTwist = "Drehen",
    dragHint = "Ziehen zum Drehen · Doppeltipp zentrieren",
    solveNow = "Lösen",
    cameraScan = "Kamera-Scan",
    manualInput = "Manuell",
    stepProgress = { cur, total -> "Schritt $cur / $total" },
    rescan = "Neu scannen",
    editColors = "Ändern",
    solvedDone = "Würfel gelöst!",
    prevStep = "Zurück",
    nextStep = "Weiter",
    play = "Start",
    pause = "Pause",
    editTitleManual = "Manuelle Eingabe",
    editTitleVerify = "Scan prüfen",
    eraserLabel = "Löschen",
    emptyCount = { "$it leer" },
    rescanShort = "Scan",
    scanShort = "Scan",
    verifyAndSolve = "Prüfen & lösen",
    torch = "Licht",
    scanPermTitle = "Kameraberechtigung nötig",
    scanPermBody = "Der Scan läuft 100% offline auf dem Gerät.\nDu kannst auch manuell eingeben.",
    grantCamera = "Erlauben",
    switchToManual = "Manuell eingeben",
    autoCapture = "Auto-Scan",
    autoCapturing = "Auto aktiv",
    currentScan3x3 = { face, col, done -> "Scan: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "Scan: Seite $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "$face ($col) erfassen" },
    captureFaceCenterless = { step -> "Seite $step erfassen" },
    topTowardColor = { col -> "Oben zu $col" },
    faceThumbCenterless = { step -> "S$step" },
    wrongFaceWarning = { det, exp -> "Mitte wirkt $det — falsche Seite? ($exp)" },
    settingTheme = "Erscheinungsbild",
    themeLight = "Hell",
    themeDark = "Dunkel",
    settingLanguage = "Sprache",
    settingDefaultCube = "Start-Würfel",
    settingSound = "Ton",
    settingSoundSubOn = "Tippen für Details",
    settingSoundSubOff = "Stumm",
    subTurnSound = "Dreh-Klickton",
    subManualCapSound = "Manueller Scan-Ton",
    subAutoCapSound = "Auto-Scan-Erfolgston",
    settingHaptic = "Vibration",
    settingHapticSubOn = "Tippen für Details",
    settingHapticSubOff = "Aus",
    subUiHaptic = "Tasten & Schritte",
    subManualCapHaptic = "Manueller Scan",
    subAutoCapHaptic = "Auto-Scan-Erfolg",
    aboutTagline = "Leichter, werbefreier Offline-3D-Löser & Trainingsbegleiter für 12 Puzzles.",
    aboutBullets = "• 12 Puzzles: 2×2–7×7, Pyraminx, Skewb, Megaminx, Square-1, Mirror Cube & Mastermorphix\n• Offline-CIELAB-Kamera-Scan + Auto-Scan (2×2–7×7, Pyraminx, Skewb, Megaminx) & interaktive 3D-Eingabe für Form-Mods\n• Flüssige OpenGL ES 2.0 3D-Anleitung mit Tempo-/Pausensteuerung, Phasensprüngen & Innen-/Mehrschichtpfeilen\n• Musterbibliothek, WCA-Timer & Einsteiger-/Fortgeschrittenen-Tutorials für alle 12 Puzzles",
    colorNames = mapOf(
        CubeColor.U to "W", CubeColor.R to "R", CubeColor.F to "Gn",
        CubeColor.D to "Ge", CubeColor.L to "O", CubeColor.B to "Bl"
    ),
    faceLabels = mapOf(
        CubeFace.U to "Oben", CubeFace.R to "Rechts", CubeFace.F to "Vorne",
        CubeFace.D to "Unten", CubeFace.L to "Links", CubeFace.B to "Hinten"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "Zentren",
        StageKind.EDGES to "Kanten",
        StageKind.REDUCED to "3×3 Lösen",
        StageKind.REDUCED_PARITY to "Parität"
    ),
    layerNames = mapOf(MoveLayer.OUTER to "", MoveLayer.WIDE to "Doppel", MoveLayer.INNER to "Innen", MoveLayer.WIDE_3 to "Dreifach", MoveLayer.INNER_3 to "3. Innen"),
    moveActionCw = "90° rechts",
    moveActionCcw = "90° links",
    moveAction180 = "180°",
    msgScrambled = { n -> "$n Züge gemischt. Tippe auf Lösen." },
    msgSolved = { n, ms -> "$n Züge in ${ms}ms gefunden" },
    msgAlreadySolved = "Würfel ist bereits gelöst",
    msgUnfilledEdit = { n -> "$n Felder sind noch leer." },
    msgScanDoneClean = "6 Seiten gescannt. Prüfen und lösen.",
    msgScanDoneLowConf = { n -> "Scan fertig. $n gelb markierte Felder prüfen." }
)

private val IT_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.IT,
    megaminxShort = "Megaminx",
    megaminxOption = "Megaminx",
    megaminxCw = "72° orario",
    megaminxCcw = "72° antiorario",
    square1SliceDesc = "Taglio 180°",
    mirrorShort = "Specchio",
    mirrorOption = "Mirror Cube",
    followSystem = "Sistema",
    rememberLast = "Ultimo",
    done = "Fatto",
    close = "Chiudi",
    back = "Indietro",
    reset = "Reset",
    clearAll = "Svuota tutto",
    replay = "Ripeti",
    menu = "Menu",
    settings = "Impostazioni",
    about = "Info",
    exitPrompt = "Premi ancora indietro per uscire",
    size2Option = "2×2 Pocket",
    size3Option = "3×3 Standard",
    size4Option = "4×4 Revenge",
    scramble = "Mescola",
    resetSolved = "Reimposta",
    recenter = "Centra",
    handTwist = "Ruota",
    dragHint = "Trascina per ruotare · Doppio tap centra",
    solveNow = "Risolvi",
    cameraScan = "Scansione",
    manualInput = "Manuale",
    stepProgress = { cur, total -> "Passo $cur / $total" },
    rescan = "Riscansiona",
    editColors = "Modifica",
    solvedDone = "Cubo risolto!",
    prevStep = "Prec.",
    nextStep = "Succ.",
    play = "Riproduci",
    pause = "Pausa",
    editTitleManual = "Inserimento manuale",
    editTitleVerify = "Verifica scansione",
    eraserLabel = "Cancella",
    emptyCount = { "$it vuoti" },
    rescanShort = "Scan",
    scanShort = "Scan",
    verifyAndSolve = "Verifica e risolvi",
    torch = "Flash",
    scanPermTitle = "Autorizzazione fotocamera necessaria",
    scanPermBody = "La scansione avviene 100% offline sul dispositivo.\nPuoi anche usare l'inserimento manuale.",
    grantCamera = "Consenti",
    switchToManual = "Inserimento manuale",
    autoCapture = "Auto-scatto",
    autoCapturing = "Scansione auto",
    currentScan3x3 = { face, col, done -> "Faccia: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "Faccia $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "Cattura $face ($col)" },
    captureFaceCenterless = { step -> "Cattura faccia $step" },
    topTowardColor = { col -> "Alto verso $col" },
    faceThumbCenterless = { step -> "F$step" },
    wrongFaceWarning = { det, exp -> "Centro $det rilevato — faccia errata? ($exp)" },
    settingTheme = "Aspetto",
    themeLight = "Chiaro",
    themeDark = "Scuro",
    settingLanguage = "Lingua",
    settingDefaultCube = "Cubo iniziale",
    settingSound = "Suoni",
    settingSoundSubOn = "Tocca per configurare",
    settingSoundSubOff = "Tutto muto",
    subTurnSound = "Clic di rotazione",
    subManualCapSound = "Suono scatto manuale",
    subAutoCapSound = "Suono scatto auto",
    settingHaptic = "Vibrazione",
    settingHapticSubOn = "Tocca per configurare",
    settingHapticSubOff = "Disattivata",
    subUiHaptic = "Pulsanti e passi",
    subManualCapHaptic = "Vibrazione manuale",
    subAutoCapHaptic = "Vibrazione auto",
    aboutTagline = "Risolutore 3D leggero, offline e senza pubblicità per 12 rompicapi.",
    aboutBullets = "• 12 rompicapi: cubi 2×2–7×7, Pyraminx, Skewb, Megaminx, Square-1, Mirror Cube e Mastermorphix\n• Scansione CIELAB offline + auto-cattura (2×2–7×7, Pyraminx, Skewb, Megaminx) e inserimento 3D interattivo per le varianti di forma\n• Guida 3D fluida OpenGL ES 2.0 con velocità/pausa tra i passi, salto fasi e frecce strati interni/multipli\n• Libreria pattern, timer WCA e tutorial Base/Avanzati per tutti i 12 rompicapi",
    colorNames = mapOf(
        CubeColor.U to "B", CubeColor.R to "R", CubeColor.F to "V",
        CubeColor.D to "G", CubeColor.L to "A", CubeColor.B to "Bl"
    ),
    faceLabels = mapOf(
        CubeFace.U to "Alto", CubeFace.R to "Destra", CubeFace.F to "Fronte",
        CubeFace.D to "Basso", CubeFace.L to "Sinistra", CubeFace.B to "Retro"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "Centri",
        StageKind.EDGES to "Spigoli",
        StageKind.REDUCED to "Risolvi 3×3",
        StageKind.REDUCED_PARITY to "Parità"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "Bianco verso la camera · Blu in alto",
        CubeFace.R to "Ruota a sinistra 90°: Rosso · Blu in alto",
        CubeFace.F to "Ruota in orizzontale: Verde · Bianco in alto",
        CubeFace.D to "Ruota a sinistra 90°: Giallo · Blu in alto",
        CubeFace.L to "Ruota a sinistra 90°: Arancione · Blu in alto",
        CubeFace.B to "Blu verso la camera · Bianco in alto"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "Tieni una faccia qualsiasi come Faccia 1",
        CubeFace.R to "Tieni fermo l'alto, ruota a sinistra 90°",
        CubeFace.B to "Tieni fermo l'alto, ruota a sinistra 90° al retro",
        CubeFace.L to "Tieni fermo l'alto, ruota a sinistra 90° a sinistra",
        CubeFace.U to "Torna a Faccia 1, inclina giù 90° verso l'alto",
        CubeFace.D to "Inclina su 180° dall'alto al basso"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "Tieni questo lato in alto",
        CubeFace.R to "Mantieni l'alto di riferimento",
        CubeFace.B to "Mantieni l'alto di riferimento",
        CubeFace.L to "Mantieni l'alto di riferimento",
        CubeFace.U to "Alto verso il retro iniziale",
        CubeFace.D to "Alto verso Faccia 1 iniziale"
    ),
    layerNames = mapOf(
        MoveLayer.OUTER to "",
        MoveLayer.WIDE to "Doppio",
        MoveLayer.INNER to "Interno",
        MoveLayer.WIDE_3 to "Triplo",
        MoveLayer.INNER_3 to "3° int."
    ),
    moveActionCw = "90° orario",
    moveActionCcw = "90° antior.",
    moveAction180 = "180°",
    msgScrambled = { n -> "Mescolato in $n mosse. Tocca Risolvi." },
    msgSolved = { n, ms -> "Trovate $n mosse in ${ms}ms" },
    msgAlreadySolved = "Il cubo è già risolto",
    msgUnfilledEdit = { n -> "Mancano $n caselle da colorare." },
    msgScanDoneClean = "6 facce scansionate. Verifica e risolvi.",
    msgScanDoneLowConf = { n -> "Scansione completata. Controlla $n caselle ambra." },
    solverErrors = mapOf(
        1 to "Conteggio colori errato o centri duplicati.",
        2 to "Combinazione spigoli errata. Controlla gli spigoli.",
        3 to "Spigolo capovolto rilevato (non risolvibile).",
        4 to "Combinazione angoli errata. Controlla gli angoli.",
        5 to "Angolo ruotato rilevato (non risolvibile).",
        6 to "Errore di parità. Controlla colori simili (Rosso/Arancione, Bianco/Giallo).",
        7 to "Nessuna soluzione trovata entro il limite mosse.",
        8 to "Tempo scaduto. Riprova.",
        -1 to "Stato del cubo non valido. Verifica i colori."
    )
)

private val AR_STRINGS = EN_STRINGS.copy(
    language = AppLanguage.AR,
    skewbShort = "سكيوب",
    skewbOption = "سكيوب (Skewb)",
    megaminxShort = "ميجامينكس",
    megaminxOption = "ميجامينكس (Megaminx)",
    megaminxCw = "72° مع العقارب",
    megaminxCcw = "72° عكس العقارب",
    square1Short = "SQ-1",
    square1Option = "سكوير-1 (SQ-1)",
    square1SliceDesc = "قطع وقلب 180°",
    mirrorShort = "مرآة",
    mirrorOption = "مكعب المرآة",
    mastermorphixShort = "مورفيكس",
    mastermorphixOption = "ماستر مورفيكس",
    pyraminxShort = "الهرمي",
    pyraminxOption = "الهرمي (Pyraminx)",
    pyraminxTipLabel = "رأس",
    pyraminxCw = "120° مع العقارب",
    pyraminxCcw = "120° عكس العقارب",
    pyraminxColorNames = mapOf(
        PyraminxColor.GREEN to "أخضر",
        PyraminxColor.RED to "أحمر",
        PyraminxColor.BLUE to "أزرق",
        PyraminxColor.YELLOW to "أصفر"
    ),
    pyraminxFaceLabels = mapOf(
        PyraminxFace.F to "الأمامي",
        PyraminxFace.R to "الأيمن",
        PyraminxFace.L to "الأيسر",
        PyraminxFace.D to "السفلي"
    ),
    pyraminxAxisNames = mapOf(
        PyraminxAxis.U to "الأعلى",
        PyraminxAxis.L to "الأيسر",
        PyraminxAxis.R to "الأيمن",
        PyraminxAxis.B to "الخلفي"
    ),
    pyraminxCurrentScan = { face, done -> "الوجه: $face · $done/4" },
    pyraminxCaptureFace = { face -> "التقاط $face" },
    followSystem = "النظام",
    rememberLast = "آخر استخدام",
    done = "تم",
    close = "إغلاق",
    back = "رجوع",
    reset = "إعادة ضبط",
    clearAll = "مسح الكل",
    replay = "إعادة",
    menu = "القائمة",
    settings = "الإعدادات",
    about = "حول",
    exitPrompt = "اضغط رجوع مجددًا للخروج",
    size2Option = "2×2 بوكيت",
    size3Option = "3×3 قياسي",
    size4Option = "4×4 ريفنج",
    size5Option = "5×5 بروفيسور",
    scramble = "خلط",
    resetSolved = "إعادة تعيين",
    recenter = "توسيط",
    handTwist = "لفّ يدوي",
    dragHint = "اسحب للتدوير · انقر مرتين للتوسيط",
    solveNow = "حل المكعب",
    cameraScan = "مسح بالكاميرا",
    manualInput = "إدخال يدوي",
    stepProgress = { cur, total -> "الخطوة $cur / $total" },
    rescan = "إعادة المسح",
    editColors = "تعديل",
    solvedDone = "تم حل المكعب!",
    prevStep = "السابق",
    nextStep = "التالي",
    play = "تشغيل",
    pause = "إيقاف",
    editTitleManual = "الإدخال اليدوي للألوان",
    editTitleVerify = "مراجعة المسح",
    eraserLabel = "مسح",
    emptyCount = { "فارغ $it" },
    rescanShort = "مسح",
    scanShort = "مسح",
    verifyAndSolve = "تحقق وحل",
    torch = "الفلاش",
    scanPermTitle = "يلزم إذن الكاميرا",
    scanPermBody = "يتم المسح بالكامل دون اتصال على الجهاز.\nيمكنك أيضًا استخدام الإدخال اليدوي.",
    grantCamera = "منح الإذن",
    switchToManual = "استخدام الإدخال اليدوي",
    autoCapture = "التقاط تلقائي",
    autoCapturing = "جاري المسح",
    currentScan3x3 = { face, col, done -> "الوجه: $face ($col) · $done/6" },
    currentScanCenterless = { step, done -> "الوجه $step/6 · $done/6" },
    captureFace3x3 = { face, col -> "التقاط $face ($col)" },
    captureFaceCenterless = { step -> "التقاط الوجه $step" },
    topTowardColor = { col -> "الأعلى نحو $col" },
    faceThumbCenterless = { step -> "و$step" },
    wrongFaceWarning = { det, exp -> "يبدو المركز $det — هل الوجه خاطئ؟ (المتوقع $exp)" },
    settingTheme = "المظهر",
    themeLight = "فاتح",
    themeDark = "داكن",
    settingLanguage = "اللغة",
    settingDefaultCube = "مكعب البدء",
    settingSound = "الأصوات",
    settingSoundSubOn = "انقر للتخصيص",
    settingSoundSubOff = "مكتوم",
    subTurnSound = "صوت تدوير المكعب",
    subManualCapSound = "صوت الالتقاط اليدوي",
    subAutoCapSound = "صوت نجاح التلقائي",
    settingHaptic = "الاهتزاز",
    settingHapticSubOn = "انقر للتخصيص",
    settingHapticSubOff = "متوقف",
    subUiHaptic = "الأزرار والخطوات",
    subManualCapHaptic = "اهتزاز اليدوي",
    subAutoCapHaptic = "اهتزاز نجاح التلقائي",
    aboutTagline = "حلال ألغاز ثلاثي الأبعاد خفيف، بلا إعلانات ودون اتصال لـ 12 نوعًا.",
    aboutBullets = "• 12 لغزًا: مكعبات 2×2–7×7 والهرمي وسكيوب وميجامينكس وSQ-1 ومكعب المرآة وماستر مورفيكس\n• مسح كاميرا CIELAB دون اتصال + التقاط تلقائي (2×2–7×7 والهرمي وسكيوب وميجامينكس) وإدخال 3D تفاعلي للألغاز المتغيرة الشكل\n• إرشاد ثلاثي الأبعاد سلس بـ OpenGL ES 2.0 مع ضبط السرعة والفاصل الزمني وقفز المراحل وأسهم الطبقات الداخلية\n• مكتبة أنماط ومؤقت WCA ودروس مبتدئ/متقدم للـ 12 لغزًا",
    colorNames = mapOf(
        CubeColor.U to "أبيض", CubeColor.R to "أحمر", CubeColor.F to "أخضر",
        CubeColor.D to "أصفر", CubeColor.L to "برتقالي", CubeColor.B to "أزرق"
    ),
    faceLabels = mapOf(
        CubeFace.U to "العلوي", CubeFace.R to "الأيمن", CubeFace.F to "الأمامي",
        CubeFace.D to "السفلي", CubeFace.L to "الأيسر", CubeFace.B to "الخلفي"
    ),
    stageTitles = mapOf(
        StageKind.CENTERS to "المراكز",
        StageKind.EDGES to "الحواف",
        StageKind.REDUCED to "حل 3×3",
        StageKind.REDUCED_PARITY to "التكافؤ"
    ),
    scanHints3x3 = mapOf(
        CubeFace.U to "الأبيض أمام الكاميرا · الأزرق للأعلى",
        CubeFace.R to "أدر لليسار 90°: الأحمر · الأزرق للأعلى",
        CubeFace.F to "أدر أفقيًا للمقابل: الأخضر · الأبيض للأعلى",
        CubeFace.D to "أدر لليسار 90°: الأصفر · الأزرق للأعلى",
        CubeFace.L to "أدر لليسار 90°: البرتقالي · الأزرق للأعلى",
        CubeFace.B to "الأزرق أمام الكاميرا · الأبيض للأعلى"
    ),
    scanHintsCenterless = mapOf(
        CubeFace.F to "وجّه أي وجه نحو الكاميرا كوجه أول",
        CubeFace.R to "حافظ على الأعلى وأدر لليسار 90°",
        CubeFace.B to "حافظ على الأعلى وأدر لليسار 90° للخلف",
        CubeFace.L to "حافظ على الأعلى وأدر لليسار 90° لليسار",
        CubeFace.U to "ارجع للوجه 1 وأمل للأسفل 90° للأعلى",
        CubeFace.D to "أمل للأعلى 180° من الأعلى للأسفل"
    ),
    topBadgesCenterless = mapOf(
        CubeFace.F to "حافظ على هذا الطرف للأعلى",
        CubeFace.R to "حافظ على الأعلى المرجعي",
        CubeFace.B to "حافظ على الأعلى المرجعي",
        CubeFace.L to "حافظ على الأعلى المرجعي",
        CubeFace.U to "الأعلى نحو الوجه الخلفي الأصلي",
        CubeFace.D to "الأعلى نحو الوجه 1 الأصلي"
    ),
    layerNames = mapOf(
        MoveLayer.OUTER to "",
        MoveLayer.WIDE to "طبقتان",
        MoveLayer.INNER to "داخلي",
        MoveLayer.WIDE_3 to "3 طبقات",
        MoveLayer.INNER_3 to "ثالث داخلي"
    ),
    moveActionCw = "90° مع العقارب",
    moveActionCcw = "90° عكس العقارب",
    moveAction180 = "180°",
    moveInstructionFormatter = { layer, face, act ->
        if (layer.isEmpty()) "$face $act" else "$face ($layer) $act"
    },
    msgScrambled = { n -> "تم الخلط بـ $n حركة. اضغط حل المكعب." },
    msgSolved = { n, ms -> "تم إيجاد حل من $n حركة خلال ${ms}ms" },
    msgAlreadySolved = "المكعب محلول بالفعل",
    msgUnfilledEdit = { n -> "تبقى $n خانات فارغة. أكملها أولًا." },
    msgScanDoneClean = "اكتمل مسح 6 أوجه. راجع ثم اضغط تحقق وحل.",
    msgScanDoneLowConf = { n -> "اكتمل المسح. تحقق من $n خانات محددة بالأصفر." },
    solverErrors = mapOf(
        1 to "عدد الألوان غير صحيح أو توجد مراكز مكررة.",
        2 to "ترتيب الحواف غير صحيح. راجع ألوان الحواف.",
        3 to "تم اكتشاف حافة مقلوبة (لا يمكن حله فعليًا).",
        4 to "ترتيب الزوايا غير صحيح. راجع ألوان الزوايا.",
        5 to "تم اكتشاف زاوية ملتوية (لا يمكن حله فعليًا).",
        6 to "خطأ تكافؤ. تحقق من الألوان المتشابهة (أحمر/برتقالي، أبيض/أصفر).",
        7 to "لم يُعثر على حل ضمن الحد الأقصى للحركات.",
        8 to "انتهت مهلة الحل. حاول مرة أخرى.",
        -1 to "حالة المكعب غير صالحة. يرجى التحقق من الألوان."
    )
)

fun stringsFor(language: AppLanguage): AppStrings = when (language.resolve()) {
    AppLanguage.ZH_CN -> ZH_CN_STRINGS
    AppLanguage.ZH_TW -> ZH_TW_STRINGS
    AppLanguage.EN -> EN_STRINGS
    AppLanguage.JA -> JA_STRINGS
    AppLanguage.KO -> KO_STRINGS
    AppLanguage.ES -> ES_STRINGS
    AppLanguage.FR -> FR_STRINGS
    AppLanguage.DE -> DE_STRINGS
    AppLanguage.IT -> IT_STRINGS
    AppLanguage.AR -> AR_STRINGS
    AppLanguage.SYSTEM -> EN_STRINGS
}

val LocalAppStrings = staticCompositionLocalOf { ZH_CN_STRINGS }
