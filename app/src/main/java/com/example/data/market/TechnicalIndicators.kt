package com.example.data.market

import com.example.domain.model.OhlcvCandle
import com.example.domain.model.TechnicalAnalysisSummary
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure Kotlin quantitative technical analysis calculator for educational market analysis.
 * Computes SMA, EMA, RSI-14, MACD (12, 26, 9), ATR-14 Volatility, Volume average, and Pivot S/R.
 */
object TechnicalIndicators {

    fun analyze(candles: List<OhlcvCandle>): TechnicalAnalysisSummary {
        if (candles.isEmpty()) {
            return TechnicalAnalysisSummary(
                rsi14 = null, macdLine = null, macdSignal = null, macdHistogram = null,
                ema9 = null, ema21 = null, sma20 = null, sma50 = null,
                atr14 = null, avgVolume20 = null, latestVolume = null,
                support1 = null, resistance1 = null, pivot = null
            )
        }

        val closes = candles.map { it.close }
        val sma20Series = computeSmaSeries(closes, 20)
        val sma50Series = computeSmaSeries(closes, 50)
        val ema9Series = computeEmaSeries(closes, 9)
        val ema12Series = computeEmaSeries(closes, 12)
        val ema21Series = computeEmaSeries(closes, 21)
        val ema26Series = computeEmaSeries(closes, 26)
        val rsiSeries = computeRsiSeries(closes, 14)

        val macdLineSeries = closes.indices.map { i ->
            val e12 = ema12Series[i]
            val e26 = ema26Series[i]
            if (e12 != null && e26 != null) e12 - e26 else null
        }
        val validMacd = macdLineSeries.filterNotNull()
        val macdSignalList = if (validMacd.size >= 9) computeEmaSeries(validMacd, 9) else emptyList()
        val macdLine = macdLineSeries.lastOrNull()
        val macdSignal = macdSignalList.lastOrNull()
        val macdHist = if (macdLine != null && macdSignal != null) macdLine - macdSignal else null

        val atr14 = computeAtr14(candles)
        val recentVolumes = candles.takeLast(20).map { it.volume.toDouble() }
        val avgVol20 = if (recentVolumes.isNotEmpty()) recentVolumes.average() else null
        val latestVol = candles.lastOrNull()?.volume

        val prev = candles.last()
        val pivot = (prev.high + prev.low + prev.close) / 3.0
        val support1 = 2.0 * pivot - prev.high
        val resistance1 = 2.0 * pivot - prev.low

        return TechnicalAnalysisSummary(
            rsi14 = rsiSeries.lastOrNull(),
            macdLine = macdLine,
            macdSignal = macdSignal,
            macdHistogram = macdHist,
            ema9 = ema9Series.lastOrNull(),
            ema21 = ema21Series.lastOrNull(),
            sma20 = sma20Series.lastOrNull(),
            sma50 = sma50Series.lastOrNull(),
            atr14 = atr14,
            avgVolume20 = avgVol20,
            latestVolume = latestVol,
            support1 = support1,
            resistance1 = resistance1,
            pivot = pivot,
            rsiSeries = rsiSeries,
            sma20Series = sma20Series,
            ema9Series = ema9Series
        )
    }

    fun computeSmaSeries(values: List<Double>, period: Int): List<Double?> {
        return values.indices.map { i ->
            if (i + 1 < period) null
            else values.subList(i + 1 - period, i + 1).average()
        }
    }

    fun computeEmaSeries(values: List<Double>, period: Int): List<Double?> {
        if (values.size < period) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        val k = 2.0 / (period + 1)
        var ema = values.subList(0, period).average()
        result[period - 1] = ema
        for (i in period until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
            result[i] = ema
        }
        return result
    }

    fun computeRsiSeries(closes: List<Double>, period: Int = 14): List<Double?> {
        if (closes.size <= period) return List(closes.size) { null }
        val result = MutableList<Double?>(closes.size) { null }

        var gainSum = 0.0
        var lossSum = 0.0
        for (i in 1..period) {
            val diff = closes[i] - closes[i - 1]
            if (diff >= 0) gainSum += diff else lossSum += abs(diff)
        }
        var avgGain = gainSum / period
        var avgLoss = lossSum / period
        result[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))

        for (i in (period + 1) until closes.size) {
            val diff = closes[i] - closes[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) abs(diff) else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return result
    }

    fun computeAtr14(candles: List<OhlcvCandle>): Double? {
        if (candles.size < 15) return null
        val trs = (1 until candles.size).map { i ->
            val cur = candles[i]
            val prevClose = candles[i - 1].close
            max(
                cur.high - cur.low,
                max(abs(cur.high - prevClose), abs(cur.low - prevClose))
            )
        }
        return trs.takeLast(14).average()
    }
}
