package com.kubodrift.app.scanner

import kotlin.math.cbrt
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Perceptually uniform CIELAB color representation (D65 illuminant).
 * Lightweight pure-Kotlin implementation replacing OpenCV.
 */
data class LabColor(
    val l: Double,
    val a: Double,
    val b: Double
) {
    /** Euclidean perceptual distance (CIE76 Delta-E). */
    fun deltaE(other: LabColor): Double {
        val dl = l - other.l
        val da = a - other.a
        val db = b - other.b
        return sqrt(dl * dl + da * da + db * db)
    }

    /** Slightly chroma-weighted distance that separates warm red/orange/yellow cleanly. */
    fun weightedDistance(other: LabColor): Double {
        val dl = (l - other.l) * 0.72
        val da = (a - other.a) * 1.15
        val db = (b - other.b) * 1.15
        return sqrt(dl * dl + da * da + db * db)
    }

    val chroma: Double get() = hypot(a, b)

    companion object {
        private const val XN = 0.95047
        private const val YN = 1.00000
        private const val ZN = 1.08883

        fun fromRgb(r: Int, g: Int, b: Int): LabColor {
            val sr = linearize(r.coerceIn(0, 255) / 255.0)
            val sg = linearize(g.coerceIn(0, 255) / 255.0)
            val sb = linearize(b.coerceIn(0, 255) / 255.0)

            // sRGB -> XYZ (D65)
            val x = (0.4124564 * sr + 0.3575761 * sg + 0.1804375 * sb) / XN
            val y = (0.2126729 * sr + 0.7151522 * sg + 0.0721750 * sb) / YN
            val z = (0.0193339 * sr + 0.1191920 * sg + 0.9503041 * sb) / ZN

            val fx = f(x)
            val fy = f(y)
            val fz = f(z)

            return LabColor(
                l = 116.0 * fy - 16.0,
                a = 500.0 * (fx - fy),
                b = 200.0 * (fy - fz)
            )
        }

        fun fromYuv(yVal: Int, uVal: Int, vVal: Int): LabColor {
            val y = yVal.coerceIn(0, 255).toDouble()
            val u = uVal.coerceIn(0, 255).toDouble() - 128.0
            val v = vVal.coerceIn(0, 255).toDouble() - 128.0

            val r = (y + 1.402 * v).toInt().coerceIn(0, 255)
            val g = (y - 0.344136 * u - 0.714136 * v).toInt().coerceIn(0, 255)
            val b = (y + 1.772 * u).toInt().coerceIn(0, 255)
            return fromRgb(r, g, b)
        }

        fun median(samples: List<LabColor>): LabColor {
            if (samples.isEmpty()) return LabColor(50.0, 0.0, 0.0)
            // Sort by lightness first to drop top/bottom 20% (glare & dark bezel rejection)
            val byL = samples.sortedBy { it.l }
            val trim = (byL.size * 0.2).toInt()
            val core = if (byL.size - 2 * trim >= 3) {
                byL.subList(trim, byL.size - trim)
            } else {
                byL
            }
            val ls = core.map { it.l }.sorted()
            val asList = core.map { it.a }.sorted()
            val bs = core.map { it.b }.sorted()
            val mid = core.size / 2
            return LabColor(ls[mid], asList[mid], bs[mid])
        }

        private fun linearize(c: Double): Double =
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

        private fun f(t: Double): Double =
            if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116.0
    }
}
