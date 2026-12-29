package com.kubodrift.app.cube

import androidx.compose.ui.graphics.Color
import com.kubodrift.app.scanner.LabColor

/**
 * Standard 3x3x3 Rubik's cube colors mapped to Kociemba face letters (URFDLB).
 * Standard Western color scheme:
 * U = White, R = Red, F = Green, D = Yellow, L = Orange, B = Blue.
 */
enum class CubeColor(
    val faceChar: Char,
    val displayName: String,
    val composeColor: Color,
    val glRgb: FloatArray,
    val referenceLab: LabColor,
    val useDarkContent: Boolean
) {
    U(
        faceChar = 'U',
        displayName = "白",
        composeColor = Color(0xFFF5F7FA),
        glRgb = floatArrayOf(0.95f, 0.96f, 0.98f),
        referenceLab = LabColor(94.0, 0.0, 0.0),
        useDarkContent = true
    ),
    R(
        faceChar = 'R',
        displayName = "红",
        composeColor = Color(0xFFEF4444),
        glRgb = floatArrayOf(0.91f, 0.21f, 0.23f),
        referenceLab = LabColor(51.0, 62.0, 38.0),
        useDarkContent = false
    ),
    F(
        faceChar = 'F',
        displayName = "绿",
        composeColor = Color(0xFF22C55E),
        glRgb = floatArrayOf(0.12f, 0.72f, 0.35f),
        referenceLab = LabColor(62.0, -56.0, 36.0),
        useDarkContent = true
    ),
    D(
        faceChar = 'D',
        displayName = "黄",
        composeColor = Color(0xFFFACC15),
        glRgb = floatArrayOf(0.97f, 0.80f, 0.10f),
        referenceLab = LabColor(86.0, -2.0, 80.0),
        useDarkContent = true
    ),
    L(
        faceChar = 'L',
        displayName = "橙",
        composeColor = Color(0xFFF97316),
        glRgb = floatArrayOf(0.97f, 0.43f, 0.08f),
        referenceLab = LabColor(65.0, 44.0, 64.0),
        useDarkContent = true
    ),
    B(
        faceChar = 'B',
        displayName = "蓝",
        composeColor = Color(0xFF3B82F6),
        glRgb = floatArrayOf(0.16f, 0.46f, 0.94f),
        referenceLab = LabColor(48.0, 14.0, -64.0),
        useDarkContent = false
    );

    companion object {
        fun fromFaceChar(c: Char): CubeColor = when (c) {
            'U' -> U
            'R' -> R
            'F' -> F
            'D' -> D
            'L' -> L
            'B' -> B
            else -> throw IllegalArgumentException("Unknown face char: $c")
        }
    }
}
