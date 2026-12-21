package com.liteform.app.engine.image

import android.graphics.Bitmap
import kotlin.math.roundToInt

enum class ResizeMode(val label: String) {
    NONE("Keep"),
    EXACT_PX("Pixels"),
    PERCENT("Percent"),
    FIT_BOX("Fit box")
}

data class ResizeSpec(
    val mode: ResizeMode = ResizeMode.NONE,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val keepAspectRatio: Boolean = true,
    val percent: Int = 50
)

class ImageResizer {

    /**
     * Pure dimension calculation so resize logic is directly unit-testable on the JVM.
     */
    fun calculateTargetSize(
        sourceWidth: Int,
        sourceHeight: Int,
        spec: ResizeSpec
    ): Pair<Int, Int> {
        if (sourceWidth <= 0 || sourceHeight <= 0) return 1 to 1

        return when (spec.mode) {
            ResizeMode.NONE -> sourceWidth to sourceHeight

            ResizeMode.PERCENT -> {
                val p = spec.percent.coerceIn(5, 200) / 100.0
                val w = (sourceWidth * p).roundToInt().coerceAtLeast(1)
                val h = (sourceHeight * p).roundToInt().coerceAtLeast(1)
                w to h
            }

            ResizeMode.FIT_BOX -> {
                val maxW = spec.widthPx?.takeIf { it > 0 } ?: sourceWidth
                val maxH = spec.heightPx?.takeIf { it > 0 } ?: sourceHeight
                if (sourceWidth <= maxW && sourceHeight <= maxH) {
                    sourceWidth to sourceHeight
                } else {
                    val scale = minOf(maxW.toDouble() / sourceWidth, maxH.toDouble() / sourceHeight, 1.0)
                    val w = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
                    val h = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
                    w to h
                }
            }

            ResizeMode.EXACT_PX -> {
                val reqW = spec.widthPx?.takeIf { it > 0 }
                val reqH = spec.heightPx?.takeIf { it > 0 }
                when {
                    reqW == null && reqH == null -> sourceWidth to sourceHeight
                    spec.keepAspectRatio && reqW != null && reqH != null -> {
                        val scale = minOf(reqW.toDouble() / sourceWidth, reqH.toDouble() / sourceHeight)
                        val w = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
                        val h = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
                        w to h
                    }
                    reqW != null && reqH == null -> {
                        val scale = reqW.toDouble() / sourceWidth
                        val h = (sourceHeight * scale).roundToInt().coerceAtLeast(1)
                        reqW to h
                    }
                    reqW == null && reqH != null -> {
                        val scale = reqH.toDouble() / sourceHeight
                        val w = (sourceWidth * scale).roundToInt().coerceAtLeast(1)
                        w to reqH
                    }
                    else -> reqW!! to reqH!!
                }
            }
        }
    }

    fun resize(bitmap: Bitmap, spec: ResizeSpec): Bitmap {
        val (targetW, targetH) = calculateTargetSize(bitmap.width, bitmap.height, spec)
        if (targetW == bitmap.width && targetH == bitmap.height) {
            return bitmap
        }
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
