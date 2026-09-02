package com.nseintraday.domain.indicator

import com.nseintraday.domain.model.OhlcvBar
import com.nseintraday.domain.util.MarketTime
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object Indicators {

    fun sma(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.isEmpty()) return List(values.size) { null }
        return values.mapIndexed { i, _ ->
            if (i < period - 1) null
            else values.subList(i - period + 1, i + 1).average()
        }
    }

    fun ema(values: List<Double>, period: Int): List<Double?> {
        if (period <= 0 || values.isEmpty()) return List(values.size) { null }
        val result = MutableList<Double?>(values.size) { null }
        if (values.size < period) return result
        var emaVal = values.subList(0, period).average()
        result[period - 1] = emaVal
        val k = 2.0 / (period + 1)
        for (i in period until values.size) {
            emaVal = (values[i] - emaVal) * k + emaVal
            result[i] = emaVal
        }
        return result
    }

    fun sessionVwap(bars: List<OhlcvBar>): List<Double?> {
        if (bars.isEmpty()) return emptyList()
        var cumTpVol = 0.0
        var cumVol = 0.0
        var currentAnchor = MarketTime.sessionAnchorMs(bars.first().timestampEpochMs)
        return bars.map { bar ->
            val anchor = MarketTime.sessionAnchorMs(bar.timestampEpochMs)
            if (anchor != currentAnchor) {
                cumTpVol = 0.0
                cumVol = 0.0
                currentAnchor = anchor
            }
            val tp = (bar.high + bar.low + bar.close) / 3.0
            cumTpVol += tp * bar.volume
            cumVol += bar.volume
            if (cumVol == 0.0) null else cumTpVol / cumVol
        }
    }

    fun atrWilder(bars: List<OhlcvBar>, period: Int = 14): List<Double?> {
        if (bars.size < 2) return List(bars.size) { null }
        val trs = bars.mapIndexed { i, bar ->
            if (i == 0) bar.high - bar.low
            else max(bar.high - bar.low, max(abs(bar.high - bars[i - 1].close), abs(bar.low - bars[i - 1].close)))
        }
        val result = MutableList<Double?>(bars.size) { null }
        if (bars.size < period) return result
        var atr = trs.subList(0, period).average()
        result[period - 1] = atr
        for (i in period until bars.size) {
            atr = (atr * (period - 1) + trs[i]) / period
            result[i] = atr
        }
        return result
    }

    fun rsiWilder(closes: List<Double>, period: Int = 14): List<Double?> {
        if (closes.size <= period) return List(closes.size) { null }
        val result = MutableList<Double?>(closes.size) { null }
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val change = closes[i] - closes[i - 1]
            if (change >= 0) avgGain += change else avgLoss -= change
        }
        avgGain /= period
        avgLoss /= period
        result[period] = if (avgLoss == 0.0) 100.0 else 100 - 100 / (1 + avgGain / avgLoss)
        for (i in period + 1 until closes.size) {
            val change = closes[i] - closes[i - 1]
            val gain = if (change > 0) change else 0.0
            val loss = if (change < 0) -change else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            result[i] = if (avgLoss == 0.0) 100.0 else 100 - 100 / (1 + avgGain / avgLoss)
        }
        return result
    }

    fun bollingerBands(closes: List<Double>, period: Int = 20, stdDev: Double = 2.0): Triple<List<Double?>, List<Double?>, List<Double?>> {
        val mid = sma(closes, period)
        val upper = MutableList<Double?>(closes.size) { null }
        val lower = MutableList<Double?>(closes.size) { null }
        for (i in closes.indices) {
            val m = mid[i] ?: continue
            if (i < period - 1) continue
            val slice = closes.subList(i - period + 1, i + 1)
            val variance = slice.map { (it - m) * (it - m) }.average()
            val sd = sqrt(variance)
            upper[i] = m + stdDev * sd
            lower[i] = m - stdDev * sd
        }
        return Triple(mid, upper, lower)
    }

    fun supertrend(bars: List<OhlcvBar>, period: Int = 10, multiplier: Double = 3.0): Pair<List<Double?>, List<Boolean?>> {
        val atr = atrWilder(bars, period)
        val st = MutableList<Double?>(bars.size) { null }
        val up = MutableList<Boolean?>(bars.size) { null }
        var prevUpper = 0.0
        var prevLower = 0.0
        var prevSt = 0.0
        var isUp = true
        for (i in bars.indices) {
            val a = atr[i] ?: continue
            val hl2 = (bars[i].high + bars[i].low) / 2
            var upper = hl2 + multiplier * a
            var lower = hl2 - multiplier * a
            if (i > 0 && lower < prevLower) lower = prevLower
            if (i > 0 && upper > prevUpper) upper = prevUpper
            if (i == 0 || bars[i].close > prevSt) {
                prevSt = lower
                isUp = true
            } else if (bars[i].close < prevSt) {
                prevSt = upper
                isUp = false
            }
            st[i] = prevSt
            up[i] = isUp
            prevUpper = upper
            prevLower = lower
        }
        return st to up
    }

    fun adx(bars: List<OhlcvBar>, period: Int = 14): List<Double?> {
        if (bars.size < period + 1) return List(bars.size) { null }
        val plusDm = mutableListOf(0.0)
        val minusDm = mutableListOf(0.0)
        val tr = mutableListOf(bars[0].high - bars[0].low)
        for (i in 1 until bars.size) {
            val upMove = bars[i].high - bars[i - 1].high
            val downMove = bars[i - 1].low - bars[i].low
            plusDm.add(if (upMove > downMove && upMove > 0) upMove else 0.0)
            minusDm.add(if (downMove > upMove && downMove > 0) downMove else 0.0)
            tr.add(max(bars[i].high - bars[i].low, max(abs(bars[i].high - bars[i - 1].close), abs(bars[i].low - bars[i - 1].close))))
        }
        fun wilderSmooth(values: List<Double>): List<Double> {
            val out = mutableListOf<Double>()
            var sum = values.take(period).sum()
            out.add(sum)
            for (i in period until values.size) {
                sum = sum - sum / period + values[i]
                out.add(sum)
            }
            return out
        }
        val trSm = wilderSmooth(tr)
        val plusSm = wilderSmooth(plusDm)
        val minusSm = wilderSmooth(minusDm)
        val result = MutableList<Double?>(bars.size) { null }
        for (i in period until bars.size) {
            val idx = i - period + 1
            if (idx >= trSm.size) break
            val plusDi = 100 * plusSm[idx] / trSm[idx]
            val minusDi = 100 * minusSm[idx] / trSm[idx]
            val dx = if (plusDi + minusDi == 0.0) 0.0 else 100 * abs(plusDi - minusDi) / (plusDi + minusDi)
            result[i] = dx
        }
        return result
    }

    fun openingRange(bars: List<OhlcvBar>, barCount: Int = 3): Pair<Double?, Double?> {
        if (bars.size < barCount) return null to null
        val slice = bars.take(barCount)
        return slice.maxOf { it.high } to slice.minOf { it.low }
    }

    fun rollingVolumeAverage(bars: List<OhlcvBar>, period: Int = 20): List<Double?> {
        val vols = bars.map { it.volume.toDouble() }
        return sma(vols, period)
    }
}
