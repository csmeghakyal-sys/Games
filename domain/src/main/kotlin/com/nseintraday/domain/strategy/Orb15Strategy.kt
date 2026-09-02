package com.nseintraday.domain.strategy

import com.nseintraday.domain.indicator.Indicators
import com.nseintraday.domain.model.*
import com.nseintraday.domain.util.MarketTime
import java.util.UUID
import kotlin.math.abs
import kotlin.math.min

data class StrategyContext(
    val symbol: String,
    val bars: List<OhlcvBar>,
    val regime: MarketRegime,
    val vixBucket: VixBucket,
    val relativeStrength: Double,
    val existingSignalsToday: Int,
    val config: StrategyConfig
)

class Orb15Strategy {

    fun evaluate(ctx: StrategyContext): List<TradingSignal> {
        val bars = ctx.bars.filter {
            MarketTime.sessionMinutes(it.timestampEpochMs) >= 9 * 60 + 15
        }
        if (bars.size < 5) return emptyList()
        if (ctx.existingSignalsToday > 0) return emptyList()

        val cfg = ctx.config.strategyA
        val orBars = bars.take(3)
        val orHigh = orBars.maxOf { it.high }
        val orLow = orBars.minOf { it.low }
        val dayOpen = bars.first().open
        val orHeight = orHigh - orLow
        if (dayOpen <= 0) return emptyList()
        val orWidthPct = orHeight / dayOpen * 100
        if (orWidthPct < cfg.orWidthMinPct || orWidthPct > cfg.orWidthMaxPct) return emptyList()

        val closes = bars.map { it.close }
        val vwap = Indicators.sessionVwap(bars)
        val rsi = Indicators.rsiWilder(closes, 14)
        val atr = Indicators.atrWilder(bars, 14)
        val volAvg = Indicators.rollingVolumeAverage(bars, 20)

        val signals = mutableListOf<TradingSignal>()
        for (i in 3 until bars.size) {
            val bar = bars[i]
            val barMin = MarketTime.sessionMinutes(bar.timestampEpochMs)
            if (barMin < 9 * 60 + 35 || barMin > 11 * 60 + 30) continue

            val v = vwap[i] ?: continue
            val vPrev = vwap.getOrNull(i - 3) ?: continue
            val r = rsi[i] ?: continue
            val a = atr[i] ?: continue
            val volA = volAvg[i] ?: bars.take(i).map { it.volume.toDouble() }.average()
            val volOk = bar.volume >= cfg.volumeMultiple * volA

            // Long
            if (bar.close > orHigh && bar.close > v && v > vPrev && volOk &&
                r in cfg.rsiLongMin..cfg.rsiLongMax &&
                ctx.relativeStrength >= 0.3
            ) {
                val entry = bar.close
                val orStop = orLow
                val atrStop = entry - 1.2 * a
                val stop = maxOf(orStop, atrStop).let { if (entry - it > 1.2 * a) atrStop else it }
                val risk = entry - stop
                if (risk <= 0) continue
                val t1 = entry + cfg.targetMultiple * risk
                val t2 = entry + 1.6 * risk
                val checks = buildChecks("LONG", bar, orHigh, orLow, v, r, volOk, ctx)
                signals.add(buildSignal(ctx, SignalDirection.LONG, entry, stop, t1, t2, bar, checks))
                break
            }

            // Short
            if (bar.close < orLow && bar.close < v && v < vPrev && volOk &&
                r in cfg.rsiShortMin..cfg.rsiShortMax &&
                ctx.relativeStrength <= -0.3
            ) {
                val entry = bar.close
                val orStop = orHigh
                val atrStop = entry + 1.2 * a
                val stop = min(orStop, atrStop).let { if (it - entry > 1.2 * a) atrStop else it }
                val risk = stop - entry
                if (risk <= 0) continue
                val t1 = entry - cfg.targetMultiple * risk
                val t2 = entry - 1.6 * risk
                val checks = buildChecks("SHORT", bar, orHigh, orLow, v, r, volOk, ctx)
                signals.add(buildSignal(ctx, SignalDirection.SHORT, entry, stop, t1, t2, bar, checks))
                break
            }
        }
        return signals
    }

    private fun buildChecks(
        side: String, bar: OhlcvBar, orHigh: Double, orLow: Double,
        vwap: Double, rsi: Double, volOk: Boolean, ctx: StrategyContext
    ): List<RuleCheck> = listOf(
        RuleCheck("OR breakout", true, if (side == "LONG") "close > OR high $orHigh" else "close < OR low $orLow"),
        RuleCheck("VWAP", true, "close vs VWAP $vwap"),
        RuleCheck("RSI", true, "RSI=$rsi"),
        RuleCheck("Volume", volOk, "1.5x avg"),
        RuleCheck("RS", ctx.relativeStrength >= 0.3 || ctx.relativeStrength <= -0.3, "RS=${ctx.relativeStrength}%"),
        RuleCheck("Regime", true, ctx.regime.name)
    )

    private fun buildSignal(
        ctx: StrategyContext, dir: SignalDirection, entry: Double, stop: Double,
        t1: Double, t2: Double, bar: OhlcvBar, checks: List<RuleCheck>
    ): TradingSignal {
        val risk = abs(entry - stop)
        val reward = abs(t1 - entry)
        return TradingSignal(
            id = UUID.randomUUID().toString(),
            strategyId = StrategyId.ORB_15,
            symbol = ctx.symbol,
            direction = dir,
            entry = entry,
            stopLoss = stop,
            target1 = t1,
            target2 = t2,
            riskPct = risk / entry * 100,
            rewardToRisk = if (risk > 0) reward / risk else 0.0,
            confidenceScore = (ctx.relativeStrength.absoluteValue * 100).toInt().coerceIn(0, 100),
            signalTimeEpochMs = bar.timestampEpochMs,
            status = SignalStatus.ACTIVE,
            regime = ctx.regime,
            vixBucket = ctx.vixBucket,
            ruleChecks = checks
        )
    }
}

private val Double.absoluteValue: Double get() = abs(this)
