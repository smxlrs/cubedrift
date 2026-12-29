package com.kubodrift.app

import com.kubodrift.app.cube.CubeColor
import com.kubodrift.app.cube.CubeFace
import com.kubodrift.app.cube.CubeState
import com.kubodrift.app.scanner.ColorClassifier
import com.kubodrift.app.scanner.LabColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ColorClassifierTest {

    @Test
    fun rgbToLabSanityChecks() {
        val white = LabColor.fromRgb(255, 255, 255)
        val black = LabColor.fromRgb(0, 0, 0)
        val red = LabColor.fromRgb(235, 50, 50)
        val green = LabColor.fromRgb(30, 190, 80)

        assertTrue("White L should be ~100, got ${white.l}", white.l > 99.0)
        assertTrue("White chroma should be near 0, got ${white.chroma}", white.chroma < 1.0)
        assertTrue("Black L should be ~0, got ${black.l}", black.l < 1.0)
        assertTrue("Red a should be strongly positive, got ${red.a}", red.a > 50.0)
        assertTrue("Green a should be strongly negative, got ${green.a}", green.a < -50.0)
    }

    @Test
    fun centerCalibratedClassifierHandlesLightingShifts() {
        val random = Random(123)
        val (truthState, _) = CubeState.randomScramble(20, random)

        // Neutral, warm indoor tungsten, cool fluorescent shifts
        val lightingShifts = listOf(
            Triple(0.0, 0.0, 0.0),
            Triple(-8.0, 9.0, 14.0),
            Triple(-6.0, -7.0, -13.0)
        )

        for ((dl, da, db) in lightingShifts) {
            val scanned = CubeFace.entries.associateWith { face ->
                (0 until 9).map { local ->
                    val ref = truthState.get(face.offset + local).referenceLab
                    val noiseL = (random.nextDouble() - 0.5) * 4.0
                    val noiseA = (random.nextDouble() - 0.5) * 4.0
                    val noiseB = (random.nextDouble() - 0.5) * 4.0
                    LabColor(ref.l + dl + noiseL, ref.a + da + noiseA, ref.b + db + noiseB)
                }
            }

            val result = ColorClassifier.classifyAllSixFaces(scanned)
            assertEquals(
                "Expected 100% classification accuracy under shift ($dl,$da,$db)",
                truthState,
                result.cubeState
            )
            // Verify every color has exactly 9 stickers
            val counts = result.cubeState.colorCounts()
            for (c in CubeColor.entries) {
                assertEquals(9, counts[c])
            }
        }
    }

    @Test
    fun colorClassifierHandles2x2And4x4UnderLightingShifts() {
        val lightingShifts = listOf(
            Triple(0.0, 0.0, 0.0),
            Triple(-8.0, 9.0, 14.0),
            Triple(-6.0, -7.0, -13.0)
        )
        for (size in listOf(2, 4)) {
            val random = Random(1000 + size)
            val (truthState, _) = CubeState.randomScramble(length = if (size == 2) 14 else 30, random = random, size = size)
            val faceCells = size * size

            for ((dl, da, db) in lightingShifts) {
                val scanned = CubeFace.entries.associateWith { face ->
                    val off = face.offset(size)
                    (0 until faceCells).map { local ->
                        val ref = truthState.get(off + local).referenceLab
                        val noiseL = (random.nextDouble() - 0.5) * 4.0
                        val noiseA = (random.nextDouble() - 0.5) * 4.0
                        val noiseB = (random.nextDouble() - 0.5) * 4.0
                        LabColor(ref.l + dl + noiseL, ref.a + da + noiseA, ref.b + db + noiseB)
                    }
                }

                val result = ColorClassifier.classifyAllSixFaces(scanned, size = size)
                assertEquals(
                    "Expected 100% accuracy for ${size}x${size} under shift ($dl,$da,$db)",
                    truthState,
                    result.cubeState
                )
                val counts = result.cubeState.colorCounts()
                for (c in CubeColor.entries) {
                    assertEquals(faceCells, counts[c])
                }
            }
        }
    }
}
