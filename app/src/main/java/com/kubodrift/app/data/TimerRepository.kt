package com.kubodrift.app.data

import android.content.Context
import com.kubodrift.app.cube.PuzzleType
import com.kubodrift.app.square1.Square1State
import java.util.Locale
import kotlin.random.Random

enum class TimerPenalty(val code: Int) {
    NONE(0),
    PLUS_TWO(1),
    DNF(2);

    companion object {
        fun fromCode(code: Int): TimerPenalty = entries.firstOrNull { it.code == code } ?: NONE
    }
}

data class SolveRecord(
    val id: Long,
    val puzzleType: PuzzleType,
    val timeMs: Long,
    val penalty: TimerPenalty = TimerPenalty.NONE,
    val scramble: String,
    val timestampMs: Long
) {
    fun effectiveTimeMs(): Long? = when (penalty) {
        TimerPenalty.NONE -> timeMs
        TimerPenalty.PLUS_TWO -> timeMs + 2000L
        TimerPenalty.DNF -> null
    }
}

data class TimerStats(
    val count: Int,
    val bestMs: Long?,
    val ao5Ms: Long?,
    val ao5IsDnf: Boolean,
    val ao12Ms: Long?,
    val ao12IsDnf: Boolean,
    val meanMs: Long?
)

object TimerStatsCalculator {
    /** Computes WCA statistics from records ordered newest-first. */
    fun compute(records: List<SolveRecord>): TimerStats {
        val validAll = records.mapNotNull { it.effectiveTimeMs() }
        val best = validAll.minOrNull()
        val mean = if (validAll.isNotEmpty()) validAll.sum() / validAll.size else null
        val (ao5, ao5Dnf) = if (records.size >= 5) wcaAverage(records.subList(0, 5)) else (null to false)
        val (ao12, ao12Dnf) = if (records.size >= 12) wcaAverage(records.subList(0, 12)) else (null to false)
        return TimerStats(
            count = records.size,
            bestMs = best,
            ao5Ms = ao5,
            ao5IsDnf = ao5Dnf,
            ao12Ms = ao12,
            ao12IsDnf = ao12Dnf,
            meanMs = mean
        )
    }

    private fun wcaAverage(window: List<SolveRecord>): Pair<Long?, Boolean> {
        val n = window.size
        if (n < 3) return null to false
        var dnfCount = 0
        val validTimes = ArrayList<Long>(n)
        for (rec in window) {
            val eff = rec.effectiveTimeMs()
            if (eff == null) dnfCount++ else validTimes.add(eff)
        }
        if (dnfCount >= 2) return null to true
        validTimes.sort()
        val trimmed = if (dnfCount == 1) {
            // Drop single best (index 0); the 1 DNF acts as the dropped worst
            validTimes.subList(1, validTimes.size)
        } else {
            // Drop best (index 0) and worst (last index)
            validTimes.subList(1, validTimes.size - 1)
        }
        val avg = trimmed.sum() / trimmed.size
        return avg to false
    }

    fun formatTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        return if (safe < 60_000L) {
            String.format(Locale.US, "%.2f", safe / 1000.0)
        } else {
            val mins = safe / 60_000L
            val remSec = (safe % 60_000L) / 1000.0
            String.format(Locale.US, "%d:%05.2f", mins, remSec)
        }
    }
}

object WcaScrambleGenerator {
    private val MODS_3 = arrayOf("", "'", "2")
    private val MODS_2 = arrayOf("", "'")

    fun generate(puzzleType: PuzzleType, random: Random = Random.Default): String = when (puzzleType) {
        PuzzleType.CUBE_2 -> generateFaces(
            faces = arrayOf("U", "R", "F"),
            length = 9,
            checkOppositeAxis = false,
            random = random
        )
        PuzzleType.CUBE_3 -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B"),
            length = 20,
            checkOppositeAxis = true,
            random = random
        )
        PuzzleType.CUBE_4 -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B", "Uw", "Rw", "Fw"),
            length = 40,
            checkOppositeAxis = true,
            random = random
        )
        PuzzleType.CUBE_5 -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B", "Uw", "Dw", "Rw", "Lw", "Fw", "Bw"),
            length = 60,
            checkOppositeAxis = true,
            random = random
        )
        PuzzleType.CUBE_6 -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B", "Uw", "Dw", "Rw", "Lw", "Fw", "Bw", "3Uw", "3Rw", "3Fw"),
            length = 80,
            checkOppositeAxis = true,
            random = random
        )
        PuzzleType.CUBE_7 -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B", "Uw", "Dw", "Rw", "Lw", "Fw", "Bw", "3Uw", "3Dw", "3Rw", "3Lw", "3Fw", "3Bw"),
            length = 100,
            checkOppositeAxis = true,
            random = random
        )
        PuzzleType.PYRAMINX -> generatePyraminx(random)
        PuzzleType.SKEWB -> generateSkewb(random)
        PuzzleType.MEGAMINX -> generateMegaminx(random)
        PuzzleType.SQUARE_1 -> generateSquare1(random)
        PuzzleType.MIRROR_CUBE, PuzzleType.MASTERMORPHIX -> generateFaces(
            faces = arrayOf("U", "D", "R", "L", "F", "B"),
            length = 20,
            checkOppositeAxis = true,
            random = random
        )
    }

    private fun axisOf(face: String): Int = when (face.firstOrNull { it.isLetter() } ?: 'F') {
        'U', 'D' -> 0
        'R', 'L' -> 1
        else -> 2
    }

    private fun generateFaces(
        faces: Array<String>,
        length: Int,
        checkOppositeAxis: Boolean,
        random: Random
    ): String {
        val out = ArrayList<String>(length)
        var prevFace = ""
        var prevPrevFace = ""
        repeat(length) {
            var candidate: String
            while (true) {
                candidate = faces[random.nextInt(faces.size)]
                if (candidate == prevFace) continue
                if (checkOppositeAxis &&
                    prevPrevFace.isNotEmpty() &&
                    axisOf(candidate) == axisOf(prevFace) &&
                    candidate == prevPrevFace
                ) {
                    continue
                }
                break
            }
            val mod = MODS_3[random.nextInt(MODS_3.size)]
            out.add("$candidate$mod")
            prevPrevFace = prevFace
            prevFace = candidate
        }
        return out.joinToString(" ")
    }

    private fun generatePyraminx(random: Random): String {
        val axes = arrayOf("U", "L", "R", "B")
        val tips = arrayOf("u", "l", "r", "b")
        val bodyLen = 8 + random.nextInt(3)
        val out = ArrayList<String>(bodyLen + 4)
        var prev = -1
        repeat(bodyLen) {
            var idx: Int
            do {
                idx = random.nextInt(axes.size)
            } while (idx == prev)
            prev = idx
            out.add("${axes[idx]}${MODS_2[random.nextInt(MODS_2.size)]}")
        }
        for (tip in tips) {
            if (random.nextBoolean()) {
                out.add("$tip${MODS_2[random.nextInt(MODS_2.size)]}")
            }
        }
        return out.joinToString(" ")
    }

    private fun generateSkewb(random: Random): String {
        val axes = arrayOf("U", "L", "R", "B")
        val len = 9 + random.nextInt(3)
        val out = ArrayList<String>(len)
        var prev = -1
        repeat(len) {
            var idx: Int
            do {
                idx = random.nextInt(axes.size)
            } while (idx == prev)
            prev = idx
            out.add("${axes[idx]}${MODS_2[random.nextInt(MODS_2.size)]}")
        }
        return out.joinToString(" ")
    }

    /** Official WCA Pochmann Megaminx scramble: 7 lines x (5x R/D pair + U/U') = 77 tokens. */
    private fun generateMegaminx(random: Random): String {
        val lines = ArrayList<String>(7)
        repeat(7) {
            val tokens = ArrayList<String>(11)
            repeat(5) {
                tokens.add(if (random.nextBoolean()) "R++" else "R--")
                tokens.add(if (random.nextBoolean()) "D++" else "D--")
            }
            tokens.add(if (random.nextBoolean()) "U" else "U'")
            lines.add(tokens.joinToString(" "))
        }
        return lines.joinToString("\n")
    }

    /** Official legal WCA Square-1 scramble derived from valid sliceable (u, d) / moves. */
    private fun generateSquare1(random: Random): String {
        val (_, moves) = Square1State.randomScramble(slices = 13, random = random)
        return moves.joinToString(" ") { it.notation }
    }
}

class TimerRepository(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadRecords(puzzleType: PuzzleType): List<SolveRecord> {
        val raw = prefs.getString(keyFor(puzzleType), null).orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line -> decodeRecord(puzzleType, line) }
            .toList()
    }

    fun addRecord(record: SolveRecord): List<SolveRecord> {
        val updated = (listOf(record) + loadRecords(record.puzzleType)).take(MAX_RECORDS_PER_PUZZLE)
        saveRecords(record.puzzleType, updated)
        return updated
    }

    fun updatePenalty(puzzleType: PuzzleType, recordId: Long, penalty: TimerPenalty): List<SolveRecord> {
        val updated = loadRecords(puzzleType).map {
            if (it.id == recordId) it.copy(penalty = penalty) else it
        }
        saveRecords(puzzleType, updated)
        return updated
    }

    fun deleteRecord(puzzleType: PuzzleType, recordId: Long): List<SolveRecord> {
        val updated = loadRecords(puzzleType).filterNot { it.id == recordId }
        saveRecords(puzzleType, updated)
        return updated
    }

    fun clearRecords(puzzleType: PuzzleType) {
        prefs.edit().remove(keyFor(puzzleType)).apply()
    }

    private fun saveRecords(puzzleType: PuzzleType, records: List<SolveRecord>) {
        val encoded = records.joinToString("\n") { rec ->
            val safeScramble = rec.scramble.replace("|", " ").replace("\n", " ").trim()
            "${rec.id}|${rec.timeMs}|${rec.penalty.code}|${rec.timestampMs}|$safeScramble"
        }
        prefs.edit().putString(keyFor(puzzleType), encoded).apply()
    }

    private fun decodeRecord(puzzleType: PuzzleType, line: String): SolveRecord? {
        val parts = line.split('|', limit = 5)
        if (parts.size < 5) return null
        val id = parts[0].toLongOrNull() ?: return null
        val timeMs = parts[1].toLongOrNull() ?: return null
        val penalty = TimerPenalty.fromCode(parts[2].toIntOrNull() ?: 0)
        val ts = parts[3].toLongOrNull() ?: 0L
        return SolveRecord(
            id = id,
            puzzleType = puzzleType,
            timeMs = timeMs,
            penalty = penalty,
            scramble = parts[4],
            timestampMs = ts
        )
    }

    private fun keyFor(puzzleType: PuzzleType): String = "records_p_${puzzleType.id}"

    companion object {
        private const val PREFS_NAME = "kubodrift_timer"
        private const val MAX_RECORDS_PER_PUZZLE = 100
    }
}
