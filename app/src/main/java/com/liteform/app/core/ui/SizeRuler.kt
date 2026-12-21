package com.liteform.app.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liteform.app.appHighlighterColor
import com.liteform.app.appHighlighterInkColor
import com.liteform.app.appSurface2Color
import com.liteform.app.appText3Color
import com.liteform.app.isDarkTheme
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Signature component: horizontal size scale with a yellow highlighter band showing the
 * allowed KB range and an optional animated dark marker pill for the actual output size.
 */
@Composable
fun SizeRuler(
    minKb: Int,
    maxKb: Int,
    modifier: Modifier = Modifier,
    actualKb: Double? = null
) {
    val safeMin = minKb.coerceAtLeast(0)
    val safeMax = maxKb.coerceAtLeast(max(safeMin + 1, 1))
    val peak = max(safeMax, actualKb?.roundToInt() ?: 0)
    val scaleMax = remember(peak) {
        when {
            peak <= 200 -> 200
            peak <= 500 -> 500
            peak <= 1000 -> 1000
            else -> ((peak / 500) + 1) * 500
        }
    }

    val targetStartFrac = (safeMin.toFloat() / scaleMax.toFloat()).coerceIn(0f, 1f)
    val targetWidthFrac = ((safeMax - safeMin).toFloat() / scaleMax.toFloat()).coerceIn(0.03f, 1f - targetStartFrac)

    val startFrac by animateFloatAsState(
        targetValue = targetStartFrac,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "rulerStart"
    )
    val widthFrac by animateFloatAsState(
        targetValue = targetWidthFrac,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "rulerWidth"
    )

    var markerTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(actualKb, scaleMax) {
        markerTarget = if (actualKb != null) {
            (actualKb.toFloat() / scaleMax.toFloat()).coerceIn(0.03f, 0.96f)
        } else {
            0f
        }
    }
    val markerFrac by animateFloatAsState(
        targetValue = markerTarget,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "rulerMarker"
    )

    val trackColor = appSurface2Color()
    val bandColor = appHighlighterColor()
    val bandInk = appHighlighterInkColor()
    val tickColor = if (isDarkTheme()) Color.White.copy(alpha = 0.22f) else Color(0xFF0F1722).copy(alpha = 0.24f)
    val markerBg = MaterialTheme.colorScheme.onBackground
    val markerFg = MaterialTheme.colorScheme.background
    val axisColor = appText3Color()

    val bandLabel = if (safeMin > 0) "$safeMin to $safeMax" else "Up to $safeMax"
    val showBandLabel = widthFrac >= 0.14f

    Column(modifier = modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (actualKb != null) 66.dp else 36.dp)
        ) {
            val totalWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val trackTopDp = if (actualKb != null) 34.dp else 10.dp

            // Track + highlighter band + tick marks
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(18.dp)
                    .align(Alignment.TopStart)
                    .offset(y = trackTopDp)
            ) {
                val radius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                drawRoundRect(
                    color = trackColor,
                    size = size,
                    cornerRadius = radius
                )

                val bandLeft = size.width * startFrac
                val bandWidth = (size.width * widthFrac).coerceAtLeast(8.dp.toPx())
                drawRoundRect(
                    color = bandColor,
                    topLeft = Offset(bandLeft, 0f),
                    size = Size(bandWidth, size.height),
                    cornerRadius = radius
                )

                // 10% subtle tick marks across the scale
                for (i in 1..9) {
                    val x = size.width * (i / 10f)
                    drawLine(
                        color = tickColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            // Label inside the yellow highlighter band when wide enough
            if (showBandLabel) {
                val labOffsetPx = (totalWidthPx * startFrac).roundToInt() +
                    with(LocalDensity.current) { 6.dp.roundToPx() }
                Text(
                    text = bandLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = bandInk,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(labOffsetPx, 0) }
                        .padding(top = trackTopDp + 1.dp)
                )
            }

            // Animated dark marker pill + needle for actual result
            if (actualKb != null) {
                val pillText = if (actualKb < 100.0 && actualKb % 1.0 != 0.0) {
                    String.format(java.util.Locale.US, "%.1f KB", actualKb)
                } else {
                    "${actualKb.roundToInt()} KB"
                }
                val markerCenterPx = totalWidthPx * markerFrac
                val clampedCenterPx = markerCenterPx.coerceIn(
                    with(LocalDensity.current) { 30.dp.toPx() },
                    (totalWidthPx - with(LocalDensity.current) { 30.dp.toPx() }).coerceAtLeast(0f)
                )
                val pillHalfPx = with(LocalDensity.current) { 30.dp.roundToPx() }

                Box(
                    modifier = Modifier
                        .offset { IntOffset((clampedCenterPx - pillHalfPx).roundToInt(), 0) }
                        .width(60.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(markerBg)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = pillText,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = markerFg,
                                maxLines = 1
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(markerBg)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Axis ticks: 0, 20%, 40%, 60%, 80%, 100%
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (i in 0..5) {
                val value = (scaleMax * i) / 5
                val text = if (i == 5) "$value KB" else "$value"
                Text(
                    text = text,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = axisColor
                )
            }
        }
    }
}
