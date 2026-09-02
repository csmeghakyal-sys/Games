package com.nseintraday.domain.strategy

import com.nseintraday.domain.indicator.Indicators
import com.nseintraday.domain.model.*
import com.nseintraday.domain.util.MarketTime
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

class VwapPullbackStrategy {

    fun evaluate(ctx: StrategyContext): List<TradingSignal> {
        val bars = ctx.bars.filter {
            MarketTime.sessionMinutes(it.timestampEpochMs) >= 9 * 60 + 15
        }
        if (bars.size < 15) return emptyList()
        if (ctx.existingSignalsToday >= 2) return emptyList()

        val cfg = ctx.config.strategyB
        val closes = bars.map { it.close }
        val vwap = Indicators.sessionVwap(bars)
        val ema20 = Indicators.ema(closes, 20)
        val ema50 = Indicators.ema(closes, 50)
        val (_, stUp) = Indicators.supertrend(bars, 10, 3.0)
        val rsi = Indicators.rsiWilder(closes, 14)
        val atr = Indicators.atrWilder(bars, 14)

        val sessionHighAfter945 = bars.filter {
            MarketTime.sessionMinutes(it.timestampEpochMs) >= 9 * 60 + 45
        }.maxOfOrNull { it.high } ?: return emptyList()

        for (i in cfg.consecutiveBarsAboveVwap + 2 until bars.size) {
            val bar = bars[i]
            val barMin = MarketTime.sessionMinutes(bar.timestampEpochMs)
            if (barMin < 9 * 60 + 45 || barMin > 14 * 60 + 30) continue

            val v = vwap[i] ?: continue
            val e20 = ema20[i] ?: continue
            val e50 = ema50[i] ?: continue
            val r = rsi[i] ?: continue
            val a = atr[i] ?: continue
            val bullish = stUp[i] == true

            // Long setup
            if (bullish && e20 > e50 && ctx.relativeStrength >= 0.5 &&
                ctx.regime != MarketRegime.BEARISH && bar.high >= sessionHighAfter945
            ) {
                val consecAbove = (i - cfg.consecutiveBarsAboveVwap until i).all { idx ->
                    (vwap[idx] ?: 0.0).let { bars[idx].close > it }
                }
                if (!consecAbove) continue

                val pullback = detectPullback(bars, vwap, ema20, i, cfg.vwapProximityPct, long = true)
                if (pullback == null) continue

                val prevBar = bars[i - 1]
                if (bar.close > prevBar.high && bar.close > v && r in cfg.rsiFloor..55.0) {
                    val entry = bar.close
                    val swingStop = pullback.minLow * (1 - 0.001)
                    val atrStop = entry - 1.0 * a
                    val stop = maxOf(swingStop, atrStop).let { if (entry - it > a) atrStop else it }
                    val risk = entry - stop
                    if (risk <= 0) continue
                    val impulseHigh = pullback.impulseHigh
                    val t1 = min(impulseHigh, entry + cfg.targetMultiple * risk)
                    if ((t1 - entry) / risk < cfg.minRoomR) continue
                    val t2 = entry + 2 * risk
                    return listOf(buildSignal(ctx, SignalDirection.LONG, entry, stop, t1, t2, bar, pullback.checks))
                }
            }

            // Short mirror
            if (stUp[i] == false && e20 < e50 && ctx.relativeStrength <= -0.5 &&
                ctx.regime != MarketRegime.BULLISH
            ) {
                val sessionLow = bars.filter {
                    MarketTime.sessionMinutes(it.timestampEpochMs) >= 9 * 60 + 45
                }.minOfOrNull { it.low } ?: continue
                if (bar.low > sessionLow) continue

                val pullback = detectPullback(bars, vwap, ema20, i, cfg.vwapProximityPct, long = false)
                if (pullback == null) continue
                val prevBar = bars[i - 1]
                if (bar.close < prevBar.low && bar.close < v && r in 45.0..60.0) {
                    val entry = bar.close
                    val swingStop = pullback.maxHigh * (1 + 0.001)
                    val atrStop = entry + 1.0 * a
                    val stop = min(swingStop, atrStop).let { if (it - entry > a) atrStop else it }
                    val risk = stop - entry
                    if (risk <= 0) continue
                    val t1 = maxOf(pullback.impulseLow, entry - cfg.targetMultiple * risk)
                    if ((entry - t1) / risk < cfg.minRoomR) continue
                    return listOf(buildSignal(ctx, SignalDirection.SHORT, entry, stop, t1, entry - 2 * risk, bar, pullback.checks))
                }
            }
        }
        return emptyList()
    }

    private data class PullbackResult(
        val minLow: Double, val maxHigh: Double,
        val impulseHigh: Double, val impulseLow: Double,
        val checks: List<RuleCheck>
    )

    private fun detectPullback(
        bars: List<OhlcvBar>, vwap: List<Double?>, ema20: List<Double?>,
        endIdx: Int, proximityPct: Double, long: Boolean
    ): PullbackResult? {
        for (len in 2..6) {
            val start = endIdx - len
            if (start < 1) continue
            val pbBars = bars.subList(start, endIdx)
            if (long) {
                var lowerHighs = true
                for (j in 1 until pbBars.size) {
                    if (pbBars[j].high >= pbBars[j - 1].high) lowerHighs = false
                }
                if (!lowerHighs) continue
                val nearLevel = pbBars.minOf { b ->
                    val idx = bars.indexOf(b)
                    val v = vwap[idx] ?: b.close
                    val e = ema20[idx] ?: b.close
                    val target = if (abs(b.low - v) < abs(b.low - e)) v else e
                    abs(b.low - target) / target * 100
                }
                if (nearLevel > proximityPct) continue
                if (pbBars.any { b ->
                    val idx = bars.indexOf(b)
                    val v = vwap.getOrNull(idx) ?: return@any false
                    b.close < v
                }) continue
                val impulseStart = maxOf(0, start - 5)
                val impulseVol = bars.subList(impulseStart, start).map { it.volume.toDouble() }.average()
                val pbVol = pbBars.map { it.volume.toDouble() }.average()
                if (pbVol >= impulseVol) continue
                return PullbackResult(
                    minLow = pbBars.minOf { it.low },
                    maxHigh = pbBars.maxOf { it.high },
                    impulseHigh = bars.subList(0, start).maxOf { it.high },
                    impulseLow = pbBars.minOf { it.low },
                    checks = listOf(RuleCheck("Pullback", true, "$len bars to VWAP"))
                )
            }
        }
        return null
    }

    private fun buildSignal(
        ctx: StrategyContext, dir: SignalDirection, entry: Double, stop: Double,
        t1: Double, t2: Double, bar: OhlcvBar, checks: List<RuleCheck>
    ): TradingSignal {
        val risk = abs(entry - stop)
        return TradingSignal(
            id = UUID.randomUUID().toString(),
            strategyId = StrategyId.VWAP_PULLBACK,
            symbol = ctx.symbol,
            direction = dir,
            entry = entry,
            stopLoss = stop,
            target1 = t1,
            target2 = t2,
            riskPct = risk / entry * 100,
            rewardToRisk = abs(t1 - entry) / risk,
            confidenceScore = (abs(ctx.relativeStrength) * 80).toInt().coerceIn(0, 100),
            signalTimeEpochMs = bar.timestampEpochMs,
            status = SignalStatus.ACTIVE,
            regime = ctx.regime,
            vixBucket = ctx.vixBucket,
            ruleChecks = checks
        )
    }
}
