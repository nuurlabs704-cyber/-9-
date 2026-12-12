package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.FocusTapPoint
import com.example.model.GridMode
import com.example.model.RingLightMode
import com.example.model.TelemetryData
import com.example.ui.theme.AmberPro
import com.example.ui.theme.LevelGreen
import com.example.ui.theme.MonoTelemetryStyle
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalRed
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SelfieRingLightOverlay(
    mode: RingLightMode,
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible && mode != RingLightMode.OFF,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        val ringColor = if (mode == RingLightMode.WARM) Color(0xFFFFDFB5) else Color(0xFFF6FAFF)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(
                    width = 24.dp,
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ringColor.copy(alpha = 0.0f),
                            ringColor.copy(alpha = 0.85f)
                        )
                    ),
                    shape = RoundedCornerShape(24.dp)
                )
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            ringColor.copy(alpha = 0.30f),
                            Color.Transparent,
                            Color.Transparent,
                            ringColor.copy(alpha = 0.28f)
                        )
                    )
                )
        )
    }
}

@Composable
fun ViewfinderGridOverlay(
    gridMode: GridMode,
    modifier: Modifier = Modifier
) {
    if (gridMode == GridMode.OFF) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineColor = Color.White.copy(alpha = 0.34f)
        val stroke = 1.dp.toPx()

        when (gridMode) {
            GridMode.RULE_OF_THIRDS -> {
                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                drawLine(lineColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), stroke)
                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                drawLine(lineColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), stroke)
            }
            GridMode.SQUARE -> {
                val side = minOf(w, h)
                val left = (w - side) / 2f
                val top = (h - side) / 2f
                drawRect(
                    color = AmberPro.copy(alpha = 0.65f),
                    topLeft = Offset(left, top),
                    size = Size(side, side),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
            GridMode.CROSSHAIR -> {
                val cx = w / 2f
                val cy = h / 2f
                val arm = 20.dp.toPx()
                drawLine(OpticalCyan.copy(alpha = 0.7f), Offset(cx - arm, cy), Offset(cx + arm, cy), 1.5.dp.toPx())
                drawLine(OpticalCyan.copy(alpha = 0.7f), Offset(cx, cy - arm), Offset(cx, cy + arm), 1.5.dp.toPx())
                drawCircle(OpticalCyan.copy(alpha = 0.45f), radius = 10.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            }
            GridMode.OFF -> Unit
        }
    }
}

@Composable
fun ZebraOverexposureOverlay(
    enabled: Boolean,
    zebraZones: List<Boolean>,
    modifier: Modifier = Modifier
) {
    if (!enabled || zebraZones.none { it }) return
    Canvas(modifier = modifier.fillMaxSize()) {
        val cellW = size.width / 8f
        val cellH = size.height / 8f
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
        for (row in 0 until 8) {
            for (col in 0 until 8) {
                val idx = row * 8 + col
                if (idx < zebraZones.size && zebraZones[idx]) {
                    val left = col * cellW
                    val top = row * cellH
                    drawRect(
                        color = SignalRed.copy(alpha = 0.16f),
                        topLeft = Offset(left, top),
                        size = Size(cellW, cellH)
                    )
                    drawLine(
                        color = SignalRed.copy(alpha = 0.75f),
                        start = Offset(left, top + cellH),
                        end = Offset(left + cellW, top),
                        strokeWidth = 2.dp.toPx(),
                        pathEffect = dash
                    )
                }
            }
        }
    }
}

@Composable
fun SpiritLevelOverlay(
    enabled: Boolean,
    rollDegrees: Float,
    isLevel: Boolean,
    modifier: Modifier = Modifier
) {
    if (!enabled) return
    val color = if (isLevel) LevelGreen else Color.White.copy(alpha = 0.72f)
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(140.dp, 32.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(color.copy(alpha = 0.35f), Offset(cx - 50.dp.toPx(), cy), Offset(cx - 30.dp.toPx(), cy), 1.5.dp.toPx())
            drawLine(color.copy(alpha = 0.35f), Offset(cx + 30.dp.toPx(), cy), Offset(cx + 50.dp.toPx(), cy), 1.5.dp.toPx())
            rotate(degrees = rollDegrees.coerceIn(-45f, 45f), pivot = Offset(cx, cy)) {
                drawLine(color, Offset(cx - 26.dp.toPx(), cy), Offset(cx - 7.dp.toPx(), cy), 2.dp.toPx())
                drawLine(color, Offset(cx + 7.dp.toPx(), cy), Offset(cx + 26.dp.toPx(), cy), 2.dp.toPx())
                drawCircle(color, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
            }
        }
        Text(
            text = if (isLevel) "0.0°" else String.format(Locale.US, "%+.1f°", rollDegrees),
            style = MonoTelemetryStyle.copy(fontSize = 10.sp),
            color = color,
            modifier = Modifier.offset(y = 18.dp)
        )
    }
}

@Composable
fun FocusReticleOverlay(
    focusPoint: FocusTapPoint?,
    modifier: Modifier = Modifier
) {
    if (focusPoint == null) return
    val density = LocalDensity.current
    val reticleSizePx = with(density) { 82.dp.toPx() }
    val bracketColor = AmberPro

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (focusPoint.x - reticleSizePx / 2f).roundToInt(),
                        (focusPoint.y - reticleSizePx / 2f).roundToInt()
                    )
                }
                .size(82.dp)
        ) {
            val w = size.width
            val h = size.height
            val arm = 16.dp.toPx()
            val sw = 2.dp.toPx()

            // Top-left bracket
            drawLine(bracketColor, Offset(0f, 0f), Offset(arm, 0f), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(0f, 0f), Offset(0f, arm), sw, StrokeCap.Round)
            // Top-right bracket
            drawLine(bracketColor, Offset(w - arm, 0f), Offset(w, 0f), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w, 0f), Offset(w, arm), sw, StrokeCap.Round)
            // Bottom-left bracket
            drawLine(bracketColor, Offset(0f, h), Offset(arm, h), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(0f, h - arm), Offset(0f, h), sw, StrokeCap.Round)
            // Bottom-right bracket
            drawLine(bracketColor, Offset(w - arm, h), Offset(w, h), sw, StrokeCap.Round)
            drawLine(bracketColor, Offset(w, h - arm), Offset(w, h), sw, StrokeCap.Round)

            // Center dot
            drawCircle(bracketColor, radius = 3.5.dp.toPx(), center = Offset(w / 2f, h / 2f))
        }
    }
}

@Composable
fun LiveHistogramHud(
    telemetry: TelemetryData,
    isoLabel: String,
    shutterLabel: String,
    zebraEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianGlass)
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(114.dp)
                .height(34.dp)
        ) {
            val bins = telemetry.histogramBins
            if (bins.isNotEmpty()) {
                val stepX = size.width / (bins.size - 1).coerceAtLeast(1)
                val fillPath = Path().apply {
                    moveTo(0f, size.height)
                    bins.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - (value.coerceIn(0.05f, 1f) * size.height)
                        lineTo(x, y)
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(AmberPro.copy(alpha = 0.85f), AmberPro.copy(alpha = 0.25f))
                    )
                )

                val strokePath = Path().apply {
                    bins.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - (value.coerceIn(0.05f, 1f) * size.height)
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = strokePath,
                    color = AmberPro,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
        Row(
            modifier = Modifier.width(114.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ISO $isoLabel  $shutterLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = Color.White.copy(alpha = 0.88f)
            )
            Text(
                text = if (zebraEnabled && telemetry.overexposedPercent > 1.5f) {
                    "CLIP"
                } else {
                    "F1.8"
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = if (zebraEnabled && telemetry.overexposedPercent > 1.5f) SignalRed else Color.White.copy(alpha = 0.88f)
            )
        }
    }
}
