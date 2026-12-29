package com.kubodrift.app.scanner

import android.graphics.ImageFormat
import androidx.camera.core.ImageProxy

/**
 * Samples 9 facelet LAB colors directly from a CameraX YUV_420_888 ImageProxy
 * without allocating a full-frame Bitmap.
 *
 * Maps a centered square region in the portrait PreviewView (rendered with FILL_CENTER)
 * back to raw sensor coordinates taking rotationDegrees into account.
 */
object YuvGridSampler {

    fun sampleFace(
        image: ImageProxy,
        viewWidth: Float,
        viewHeight: Float,
        boxSizeFractionOfMinDim: Float = 0.68f,
        boxCenterYFraction: Float = 0.48f,
        gridSize: Int = 3
    ): List<LabColor>? {
        if (image.format != ImageFormat.YUV_420_888 || viewWidth <= 0f || viewHeight <= 0f || gridSize !in 2..7) {
            return null
        }

        val imgW = image.width.toFloat()
        val imgH = image.height.toFloat()
        val rotation = image.imageInfo.rotationDegrees

        val uprightW = if (rotation == 90 || rotation == 270) imgH else imgW
        val uprightH = if (rotation == 90 || rotation == 270) imgW else imgH

        // FILL_CENTER scale from upright image to PreviewView
        val scale = maxOf(viewWidth / uprightW, viewHeight / uprightH)
        val scaledW = uprightW * scale
        val scaledH = uprightH * scale
        val cropOffsetX = (scaledW - viewWidth) * 0.5f
        val cropOffsetY = (scaledH - viewHeight) * 0.5f

        val boxSize = minOf(viewWidth, viewHeight) * boxSizeFractionOfMinDim
        val boxLeft = (viewWidth - boxSize) * 0.5f
        val boxTop = viewHeight * boxCenterYFraction - boxSize * 0.5f
        val cellSize = boxSize / gridSize.toFloat()

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]

        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride

        val rawW = image.width
        val rawH = image.height
        val results = ArrayList<LabColor>(gridSize * gridSize)
        val samples = ArrayList<LabColor>(25)

        for (row in 0 until gridSize) {
            for (col in 0 until gridSize) {
                samples.clear()
                val cellCenterX = boxLeft + (col + 0.5f) * cellSize
                val cellCenterY = boxTop + (row + 0.5f) * cellSize
                // Inner 36% patch per cell avoids black plastic borders
                val patchHalf = cellSize * 0.18f

                for (sy in -2..2) {
                    for (sx in -2..2) {
                        val vx = cellCenterX + (sx / 2f) * patchHalf
                        val vy = cellCenterY + (sy / 2f) * patchHalf

                        val ux = (vx + cropOffsetX) / scale
                        val uy = (vy + cropOffsetY) / scale

                        // Upright coordinates -> raw sensor coordinates
                        val (rxF, ryF) = when (rotation) {
                            90 -> uy to (rawH - 1f - ux)
                            180 -> (rawW - 1f - ux) to (rawH - 1f - uy)
                            270 -> (rawW - 1f - uy) to ux
                            else -> ux to uy
                        }

                        val rx = rxF.toInt().coerceIn(0, rawW - 1)
                        val ry = ryF.toInt().coerceIn(0, rawH - 1)
                        val uvx = rx / 2
                        val uvy = ry / 2

                        val yIdx = ry * yRowStride + rx * yPixelStride
                        val uIdx = uvy * uRowStride + uvx * uPixelStride
                        val vIdx = uvy * vRowStride + uvx * vPixelStride

                        if (yIdx in 0 until yBuffer.limit() &&
                            uIdx in 0 until uBuffer.limit() &&
                            vIdx in 0 until vBuffer.limit()
                        ) {
                            val yVal = yBuffer.get(yIdx).toInt() and 0xFF
                            val uVal = uBuffer.get(uIdx).toInt() and 0xFF
                            val vVal = vBuffer.get(vIdx).toInt() and 0xFF
                            samples.add(LabColor.fromYuv(yVal, uVal, vVal))
                        }
                    }
                }
                results.add(LabColor.median(samples))
            }
        }
        return results
    }

    /**
     * Samples 9 triangular sticker centroids from a centered equilateral triangle viewfinder
     * for Pyraminx scanning (order: 0=top tip, 1..3=row 1, 4..8=row 2).
     */
    fun samplePyraminxFace(
        image: ImageProxy,
        viewWidth: Float,
        viewHeight: Float,
        triSizeFractionOfMinDim: Float = 0.72f,
        triCenterYFraction: Float = 0.48f
    ): List<LabColor>? {
        if (image.format != ImageFormat.YUV_420_888 || viewWidth <= 0f || viewHeight <= 0f) {
            return null
        }

        val imgW = image.width.toFloat()
        val imgH = image.height.toFloat()
        val rotation = image.imageInfo.rotationDegrees

        val uprightW = if (rotation == 90 || rotation == 270) imgH else imgW
        val uprightH = if (rotation == 90 || rotation == 270) imgW else imgH

        val scale = maxOf(viewWidth / uprightW, viewHeight / uprightH)
        val scaledW = uprightW * scale
        val scaledH = uprightH * scale
        val cropOffsetX = (scaledW - viewWidth) * 0.5f
        val cropOffsetY = (scaledH - viewHeight) * 0.5f

        val side = minOf(viewWidth, viewHeight) * triSizeFractionOfMinDim
        val height = side * 0.8660254f
        val cx = viewWidth * 0.5f
        val topY = viewHeight * triCenterYFraction - height * 0.52f
        val ax = cx; val ay = topY
        val bx = cx - side * 0.5f; val by = topY + height
        val rx = cx + side * 0.5f; val ry = topY + height

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer

        val rawW = image.width
        val rawH = image.height
        val patchHalf = side * 0.042f
        val results = ArrayList<LabColor>(9)
        val samples = ArrayList<LabColor>(25)

        for ((wa, wb, wc) in PYRAMINX_BARY_CENTERS) {
            samples.clear()
            val centerX = ax * wa + bx * wb + rx * wc
            val centerY = ay * wa + by * wb + ry * wc
            for (sy in -2..2) {
                for (sx in -2..2) {
                    val vx = centerX + (sx / 2f) * patchHalf
                    val vy = centerY + (sy / 2f) * patchHalf
                    val ux = (vx + cropOffsetX) / scale
                    val uy = (vy + cropOffsetY) / scale

                    val (rawXF, rawYF) = when (rotation) {
                        90 -> uy to (rawH - 1f - ux)
                        180 -> (rawW - 1f - ux) to (rawH - 1f - uy)
                        270 -> (rawW - 1f - uy) to ux
                        else -> ux to uy
                    }
                    val pRx = rawXF.toInt().coerceIn(0, rawW - 1)
                    val pRy = rawYF.toInt().coerceIn(0, rawH - 1)
                    val uvx = pRx / 2
                    val uvy = pRy / 2

                    val yIdx = pRy * yPlane.rowStride + pRx * yPlane.pixelStride
                    val uIdx = uvy * uPlane.rowStride + uvx * uPlane.pixelStride
                    val vIdx = uvy * vPlane.rowStride + uvx * vPlane.pixelStride
                    if (yIdx in 0 until yBuffer.limit() &&
                        uIdx in 0 until uBuffer.limit() &&
                        vIdx in 0 until vBuffer.limit()
                    ) {
                        samples.add(
                            LabColor.fromYuv(
                                yBuffer.get(yIdx).toInt() and 0xFF,
                                uBuffer.get(uIdx).toInt() and 0xFF,
                                vBuffer.get(vIdx).toInt() and 0xFF
                            )
                        )
                    }
                }
            }
            results.add(LabColor.median(samples))
        }
        return results
    }

    val PYRAMINX_BARY_CENTERS: List<Triple<Float, Float, Float>> = listOf(
        Triple(7f / 9f, 1f / 9f, 1f / 9f),
        Triple(4f / 9f, 4f / 9f, 1f / 9f),
        Triple(5f / 9f, 2f / 9f, 2f / 9f),
        Triple(4f / 9f, 1f / 9f, 4f / 9f),
        Triple(1f / 9f, 7f / 9f, 1f / 9f),
        Triple(2f / 9f, 5f / 9f, 2f / 9f),
        Triple(1f / 9f, 4f / 9f, 4f / 9f),
        Triple(2f / 9f, 2f / 9f, 5f / 9f),
        Triple(1f / 9f, 1f / 9f, 7f / 9f)
    )

    val SKEWB_SAMPLE_POINTS: List<Pair<Float, Float>> = listOf(
        0.50f to 0.50f, // center diamond
        0.16f to 0.16f, // TL corner triangle
        0.84f to 0.16f, // TR corner triangle
        0.16f to 0.84f, // BL corner triangle
        0.84f to 0.84f  // BR corner triangle
    )

    /** Samples the 5 Skewb stickers (center diamond + 4 corner triangles) inside the square viewfinder. */
    fun sampleSkewbFace(
        image: ImageProxy,
        viewWidth: Float,
        viewHeight: Float,
        boxSizeFractionOfMinDim: Float = 0.68f,
        boxCenterYFraction: Float = 0.48f
    ): List<LabColor>? {
        if (image.format != ImageFormat.YUV_420_888 || viewWidth <= 0f || viewHeight <= 0f) {
            return null
        }
        val imgW = image.width.toFloat()
        val imgH = image.height.toFloat()
        val rotation = image.imageInfo.rotationDegrees
        val uprightW = if (rotation == 90 || rotation == 270) imgH else imgW
        val uprightH = if (rotation == 90 || rotation == 270) imgW else imgH

        val scale = maxOf(viewWidth / uprightW, viewHeight / uprightH)
        val scaledW = uprightW * scale
        val scaledH = uprightH * scale
        val cropOffsetX = (scaledW - viewWidth) * 0.5f
        val cropOffsetY = (scaledH - viewHeight) * 0.5f

        val boxSize = minOf(viewWidth, viewHeight) * boxSizeFractionOfMinDim
        val boxLeft = (viewWidth - boxSize) * 0.5f
        val boxTop = viewHeight * boxCenterYFraction - boxSize * 0.5f
        val patchHalf = boxSize * 0.055f

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val rawW = image.width
        val rawH = image.height

        val results = ArrayList<LabColor>(5)
        val samples = ArrayList<LabColor>(25)
        for ((fx, fy) in SKEWB_SAMPLE_POINTS) {
            samples.clear()
            val cx = boxLeft + fx * boxSize
            val cy = boxTop + fy * boxSize
            for (sy in -2..2) {
                for (sx in -2..2) {
                    val vx = cx + (sx / 2f) * patchHalf
                    val vy = cy + (sy / 2f) * patchHalf
                    val ux = (vx + cropOffsetX) / scale
                    val uy = (vy + cropOffsetY) / scale
                    val (rawXF, rawYF) = when (rotation) {
                        90 -> uy to (rawH - 1f - ux)
                        180 -> (rawW - 1f - ux) to (rawH - 1f - uy)
                        270 -> (rawW - 1f - uy) to ux
                        else -> ux to uy
                    }
                    val pRx = rawXF.toInt().coerceIn(0, rawW - 1)
                    val pRy = rawYF.toInt().coerceIn(0, rawH - 1)
                    val uvx = pRx / 2
                    val uvy = pRy / 2
                    val yIdx = pRy * yPlane.rowStride + pRx * yPlane.pixelStride
                    val uIdx = uvy * uPlane.rowStride + uvx * uPlane.pixelStride
                    val vIdx = uvy * vPlane.rowStride + uvx * vPlane.pixelStride
                    if (yIdx in 0 until yBuffer.limit() &&
                        uIdx in 0 until uBuffer.limit() &&
                        vIdx in 0 until vBuffer.limit()
                    ) {
                        samples.add(
                            LabColor.fromYuv(
                                yBuffer.get(yIdx).toInt() and 0xFF,
                                uBuffer.get(uIdx).toInt() and 0xFF,
                                vBuffer.get(vIdx).toInt() and 0xFF
                            )
                        )
                    }
                }
            }
            results.add(LabColor.median(samples))
        }
        return results
    }

    /**
     * Samples 11 facelet LAB colors from a centered pentagon viewfinder for Megaminx scanning:
     * 0 = center, 1,3,5,7,9 = corner stickers (0.72 * v_k), 2,4,6,8,10 = edge stickers (0.72 * mid(v_k, v_{k+1})).
     * [pentagonVerticesNorm] must be in normalized face (u, v) coordinates (+u right, +v up), CW from 12 o'clock.
     */
    fun sampleMegaminxFace(
        image: ImageProxy,
        viewWidth: Float,
        viewHeight: Float,
        pentagonVerticesNorm: List<Pair<Float, Float>>,
        radiusFractionOfMinDim: Float = 0.36f,
        centerYFraction: Float = 0.48f
    ): List<LabColor>? {
        if (image.format != ImageFormat.YUV_420_888 || viewWidth <= 0f || viewHeight <= 0f || pentagonVerticesNorm.size != 5) {
            return null
        }
        val imgW = image.width.toFloat()
        val imgH = image.height.toFloat()
        val rotation = image.imageInfo.rotationDegrees
        val uprightW = if (rotation == 90 || rotation == 270) imgH else imgW
        val uprightH = if (rotation == 90 || rotation == 270) imgW else imgH

        val scale = maxOf(viewWidth / uprightW, viewHeight / uprightH)
        val scaledW = uprightW * scale
        val scaledH = uprightH * scale
        val cropOffsetX = (scaledW - viewWidth) * 0.5f
        val cropOffsetY = (scaledH - viewHeight) * 0.5f

        val maxR = pentagonVerticesNorm.maxOf { (u, v) -> kotlin.math.hypot(u, v) }.coerceAtLeast(1e-4f)
        val pentRadiusPx = minOf(viewWidth, viewHeight) * radiusFractionOfMinDim
        val unitScale = pentRadiusPx / maxR
        val centerX = viewWidth * 0.5f
        val centerY = viewHeight * centerYFraction
        val patchHalf = pentRadiusPx * 0.055f

        val pts = ArrayList<Pair<Float, Float>>(11)
        pts.add(0f to 0f)
        for (k in 0 until 5) {
            val a = pentagonVerticesNorm[k]
            val b = pentagonVerticesNorm[(k + 1) % 5]
            pts.add((a.first * 0.72f) to (a.second * 0.72f))
            pts.add(((a.first + b.first) * 0.36f) to ((a.second + b.second) * 0.36f))
        }

        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val rawW = image.width
        val rawH = image.height

        val results = ArrayList<LabColor>(11)
        val samples = ArrayList<LabColor>(25)
        for ((pu, pv) in pts) {
            samples.clear()
            val cx = centerX + pu * unitScale
            val cy = centerY - pv * unitScale
            for (sy in -2..2) {
                for (sx in -2..2) {
                    val vx = cx + (sx / 2f) * patchHalf
                    val vy = cy + (sy / 2f) * patchHalf
                    val ux = (vx + cropOffsetX) / scale
                    val uy = (vy + cropOffsetY) / scale
                    val (rawXF, rawYF) = when (rotation) {
                        90 -> uy to (rawH - 1f - ux)
                        180 -> (rawW - 1f - ux) to (rawH - 1f - uy)
                        270 -> (rawW - 1f - uy) to ux
                        else -> ux to uy
                    }
                    val pRx = rawXF.toInt().coerceIn(0, rawW - 1)
                    val pRy = rawYF.toInt().coerceIn(0, rawH - 1)
                    val uvx = pRx / 2
                    val uvy = pRy / 2
                    val yIdx = pRy * yPlane.rowStride + pRx * yPlane.pixelStride
                    val uIdx = uvy * uPlane.rowStride + uvx * uPlane.pixelStride
                    val vIdx = uvy * vPlane.rowStride + uvx * vPlane.pixelStride
                    if (yIdx in 0 until yBuffer.limit() &&
                        uIdx in 0 until uBuffer.limit() &&
                        vIdx in 0 until vBuffer.limit()
                    ) {
                        samples.add(
                            LabColor.fromYuv(
                                yBuffer.get(yIdx).toInt() and 0xFF,
                                uBuffer.get(uIdx).toInt() and 0xFF,
                                vBuffer.get(vIdx).toInt() and 0xFF
                            )
                        )
                    }
                }
            }
            results.add(LabColor.median(samples))
        }
        return results
    }
}
