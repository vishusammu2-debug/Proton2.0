package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.domain.model.OhlcvCandle
import com.example.domain.model.TechnicalAnalysisSummary
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.tooling.preview.Preview
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.ProtonTheme
import com.example.ui.theme.TerminalGreen
import kotlin.math.max

@Composable
fun CandlestickAndOverlayChart(
    candles: List<OhlcvCandle>,
    indicators: TechnicalAnalysisSummary,
    showCandlesticks: Boolean,
    modifier: Modifier = Modifier
) {
    val visibleCandles = remember(candles) { candles.takeLast(45) }
    val visibleSma20 = remember(indicators, visibleCandles.size) { indicators.sma20Series.takeLast(visibleCandles.size) }
    val visibleEma9 = remember(indicators, visibleCandles.size) { indicators.ema9Series.takeLast(visibleCandles.size) }
    val closePath = remember { Path() }
    val smaPath = remember { Path() }
    val emaPath = remember { Path() }

    if (visibleCandles.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No OHLCV candle bars available for chart preview.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
    ) {
        val minPrice = visibleCandles.minOf { it.low }
        val maxPrice = visibleCandles.maxOf { it.high }
        val range = max(0.01, maxPrice - minPrice)

        val chartHeight = size.height * 0.76f
        val volumeTop = size.height * 0.80f
        val volumeHeight = size.height * 0.18f
        val stepX = size.width / visibleCandles.size.coerceAtLeast(1)
        val candleWidth = (stepX * 0.58f).coerceAtLeast(3f)
        val maxVol = visibleCandles.maxOf { it.volume }.coerceAtLeast(1L).toFloat()

        // Horizontal grid lines
        for (g in 0..3) {
            val gy = (chartHeight / 3f) * g
            drawLine(
                color = Color(0xFF1D3557).copy(alpha = 0.45f),
                start = Offset(0f, gy),
                end = Offset(size.width, gy),
                strokeWidth = 1.dp.toPx()
            )
        }

        fun yForPrice(p: Double): Float {
            return (chartHeight - ((p - minPrice) / range) * chartHeight).toFloat()
        }

        if (showCandlesticks) {
            visibleCandles.forEachIndexed { idx, c ->
                val cx = idx * stepX + stepX / 2f
                val isBullish = c.close >= c.open
                val color = if (isBullish) TerminalGreen else AlertCrimson
                val highY = yForPrice(c.high)
                val lowY = yForPrice(c.low)
                val openY = yForPrice(c.open)
                val closeY = yForPrice(c.close)
                val bodyTop = minOf(openY, closeY)
                val bodyBottom = maxOf(openY, closeY).coerceAtLeast(bodyTop + 2f)

                drawLine(color = color, start = Offset(cx, highY), end = Offset(cx, lowY), strokeWidth = 1.4.dp.toPx())
                drawRect(
                    color = color,
                    topLeft = Offset(cx - candleWidth / 2f, bodyTop),
                    size = Size(candleWidth, bodyBottom - bodyTop)
                )

                val vRatio = c.volume.toFloat() / maxVol
                val vBarH = vRatio * volumeHeight
                drawRect(
                    color = color.copy(alpha = 0.45f),
                    topLeft = Offset(cx - candleWidth / 2f, volumeTop + (volumeHeight - vBarH)),
                    size = Size(candleWidth, vBarH)
                )
            }
        } else {
            closePath.reset()
            visibleCandles.forEachIndexed { idx, c ->
                val cx = idx * stepX + stepX / 2f
                val cy = yForPrice(c.close)
                if (idx == 0) closePath.moveTo(cx, cy) else closePath.lineTo(cx, cy)
            }
            drawPath(closePath, color = ElectricCyan, style = Stroke(width = 2.2.dp.toPx()))
        }

        drawSeriesOverlay(smaPath, visibleSma20, stepX, ::yForPrice, ElectricBlue)
        drawSeriesOverlay(emaPath, visibleEma9, stepX, ::yForPrice, NeonViolet)
    }
}

private fun DrawScope.drawSeriesOverlay(
    path: Path,
    series: List<Double?>,
    stepX: Float,
    yForPrice: (Double) -> Float,
    color: Color
) {
    path.reset()
    var started = false
    series.forEachIndexed { idx, value ->
        if (value != null) {
            val x = idx * stepX + stepX / 2f
            val y = yForPrice(value)
            if (!started) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
        }
    }
    if (started) {
        drawPath(path = path, color = color, style = Stroke(width = 1.6.dp.toPx()))
    }
}

@Composable
fun RsiSubChart(
    rsiSeries: List<Double?>,
    modifier: Modifier = Modifier
) {
    val visible = remember(rsiSeries) { rsiSeries.takeLast(45) }
    val rsiPath = remember { Path() }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
    ) {
        val y70 = size.height * (1f - 70f / 100f)
        val y30 = size.height * (1f - 30f / 100f)
        drawLine(AlertCrimson.copy(alpha = 0.5f), Offset(0f, y70), Offset(size.width, y70), 1.dp.toPx())
        drawLine(TerminalGreen.copy(alpha = 0.5f), Offset(0f, y30), Offset(size.width, y30), 1.dp.toPx())

        if (visible.isEmpty()) return@Canvas
        val stepX = size.width / visible.size.coerceAtLeast(1)
        rsiPath.reset()
        var started = false
        visible.forEachIndexed { idx, rsi ->
            if (rsi != null) {
                val x = idx * stepX + stepX / 2f
                val y = (size.height * (1.0 - (rsi.coerceIn(0.0, 100.0) / 100.0))).toFloat()
                if (!started) {
                    rsiPath.moveTo(x, y)
                    started = true
                } else {
                    rsiPath.lineTo(x, y)
                }
            }
        }
        if (started) {
            drawPath(path = rsiPath, color = CautionAmber, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF101827, widthDp = 360)
@Composable
private fun TradingChartsPreview() {
    val sampleCandles = remember {
        (0 until 24).map { idx ->
            val base = 24100.0 + idx * 14.0 + if (idx % 3 == 0) -25.0 else 18.0
            OhlcvCandle(
                timestampSec = 1_700_000_000L + idx * 86_400L,
                open = base - 12.0,
                high = base + 34.0,
                low = base - 28.0,
                close = base + if (idx % 4 == 0) -10.0 else 16.0,
                volume = 120_000L + idx * 4_500L
            )
        }
    }
    val sma = remember(sampleCandles) { sampleCandles.map { it.close - 18.0 } }
    val ema = remember(sampleCandles) { sampleCandles.map { it.close - 6.0 } }
    val rsi = remember(sampleCandles) { sampleCandles.indices.map { 42.0 + (it % 7) * 4.5 } }

    ProtonTheme(darkTheme = true) {
        Column(modifier = Modifier.padding(12.dp)) {
            CandlestickAndOverlayChart(
                candles = sampleCandles,
                indicators = TechnicalAnalysisSummary(
                    sma20Series = sma,
                    ema9Series = ema,
                    rsiSeries = rsi
                ),
                showCandlesticks = true
            )
            RsiSubChart(rsiSeries = rsi)
        }
    }
}
