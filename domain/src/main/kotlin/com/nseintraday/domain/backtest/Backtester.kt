package com.nseintraday.domain.backtest

import com.nseintraday.domain.filter.UniverseFilterEngine
import com.nseintraday.domain.model.*
import com.nseintraday.domain.strategy.Orb15Strategy
import com.nseintraday.domain.strategy.StrategyContext
import com.nseintraday.domain.strategy.VwapPullbackStrategy
import com.nseintraday.domain.util.MarketTime
import com.nseintraday.domain.util.wilsonInterval
import kotlin.math.abs

data class BacktestTrade(
    val strategyId: StrategyId,
    val symbol: String,
    val direction: SignalDirection,
    val entry: Double,
    val stop: Double,
    val target1: Double,
    val exitPrice: Double,
    val outcomeR: Double,
    val isWin: Boolean,
    val sessionDate: String,
    val regime: MarketRegime,
    val vixBucket: VixBucket
)

data class WalkForwardResult(
    val strategyId: StrategyId,
    val oosTrades: List<BacktestTrade>,
    val metrics: BacktestMetrics,
    val optimalParams: Map<String, Double>
)

class Backtester(private val config: StrategyConfig) {

    private val orb = Orb15Strategy()
    private val vwap = VwapPullbackStrategy()
    private val filter = UniverseFilterEngine(config)

    fun replaySession(
        strategyId: StrategyId,
        symbol: String,
        bars: List<OhlcvBar>,
        niftyBars: List<OhlcvBar>,
        vix: Double,
        niftyChangePct: Double
    ): List<BacktestTrade> {
        val regime = filter.computeRegime(
            com.nseintraday.domain.filter.MarketRegimeInput(niftyBars, niftyChangePct, vix)
        )
        val bucket = filter.vixBucket(vix)
        val stockChange = if (bars.isNotEmpty() && bars.first().open > 0) {
            (bars.last().close - bars.first().open) / bars.first().open * 100
        } else 0.0
        val rs = filter.relativeStrength(stockChange, niftyChangePct)

        val ctx = StrategyContext(symbol, bars, regime, bucket, rs, 0, config)
        val signals = when (strategyId) {
            StrategyId.ORB_15 -> orb.evaluate(ctx)
            StrategyId.VWAP_PULLBACK -> vwap.evaluate(ctx)
        }
        return signals.mapNotNull { sig -> simulateTrade(sig, bars) }
    }

    private fun simulateTrade(signal: TradingSignal, bars: List<OhlcvBar>): BacktestTrade? {
        val entryIdx = bars.indexOfFirst { it.timestampEpochMs >= signal.signalTimeEpochMs }
        if (entryIdx < 0 || entryIdx >= bars.lastIndex) return null
        val entryBar = bars[entryIdx + 1]
        var entry = entryBar.open
        val slip = config.costs.slippagePctPerSide / 100
        entry *= if (signal.direction == SignalDirection.LONG) 1 + slip else 1 - slip

        var stop = signal.stopLoss
        var exitPrice = entry
        var outcome = 0.0
        var win = false

        for (i in entryIdx + 1 until bars.size) {
            val bar = bars[i]
            val barMin = MarketTime.sessionMinutes(bar.timestampEpochMs)
            if (barMin >= 15 * 60 + 10) {
                exitPrice = bar.close
                val pnl = if (signal.direction == SignalDirection.LONG) exitPrice - entry else entry - exitPrice
                win = pnl >= 0.25 * signal.risk
                outcome = pnl / signal.risk
                break
            }
            if (signal.direction == SignalDirection.LONG) {
                if (bar.low <= stop) {
                    exitPrice = stop
                    outcome = -1.0
                    win = false
                    break
                }
                if (bar.high >= signal.target1) {
                    exitPrice = signal.target1
                    outcome = (signal.target1 - entry) / signal.risk
                    win = true
                    stop = entry
                    if (bar.high >= signal.target2) {
                        exitPrice = signal.target2
                        outcome = (signal.target2 - entry) / signal.risk
                    }
                    break
                }
            } else {
                if (bar.high >= stop) {
                    exitPrice = stop
                    outcome = -1.0
                    win = false
                    break
                }
                if (bar.low <= signal.target1) {
                    exitPrice = signal.target1
                    outcome = (entry - signal.target1) / signal.risk
                    win = true
                    break
                }
            }
        }

        val sessionDate = MarketTime.toIst(signal.signalTimeEpochMs).toLocalDate().toString()
        return BacktestTrade(
            strategyId = signal.strategyId,
            symbol = signal.symbol,
            direction = signal.direction,
            entry = entry,
            stop = signal.stopLoss,
            target1 = signal.target1,
            exitPrice = exitPrice,
            outcomeR = outcome,
            isWin = win,
            sessionDate = sessionDate,
            regime = signal.regime,
            vixBucket = signal.vixBucket
        )
    }

    fun computeMetrics(strategyId: StrategyId, trades: List<BacktestTrade>): BacktestMetrics {
        if (trades.isEmpty()) {
            return BacktestMetrics(strategyId, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0.0, 0.0)
        }
        val wins = trades.count { it.isWin }
        val accuracy = wins.toDouble() / trades.size
        val grossProfit = trades.filter { it.outcomeR > 0 }.sumOf { it.outcomeR }
        val grossLoss = abs(trades.filter { it.outcomeR < 0 }.sumOf { it.outcomeR })
        val pf = if (grossLoss > 0) grossProfit / grossLoss else grossProfit
        val avgR = trades.map { it.outcomeR }.average()
        val (ciLow, ciHigh) = wilsonInterval(wins, trades.size)
        var maxDd = 0.0
        var peak = 0.0
        var equity = 0.0
        trades.forEach {
            equity += it.outcomeR
            peak = maxOf(peak, equity)
            maxDd = maxOf(maxDd, peak - equity)
        }
        return BacktestMetrics(
            strategyId = strategyId,
            accuracy = accuracy,
            profitFactor = pf,
            expectancyR = avgR,
            averageR = avgR,
            maxDrawdownR = maxDd,
            avgTradesPerDay = trades.size.toDouble() / trades.map { it.sessionDate }.distinct().size.coerceAtLeast(1),
            avgHoldingMinutes = 60.0,
            longestLosingStreak = longestLosingStreak(trades),
            sampleSize = trades.size,
            wilsonCiLow = ciLow,
            wilsonCiHigh = ciHigh
        )
    }

    fun walkForward(
        strategyId: StrategyId,
        sessions: List<Pair<String, Map<String, List<OhlcvBar>>>>,
        niftyBySession: Map<String, List<OhlcvBar>>,
        vixBySession: Map<String, Double>
    ): WalkForwardResult {
        val oosTrades = mutableListOf<BacktestTrade>()
        val windowSize = 40
        val step = 20
        var i = windowSize
        while (i + step <= sessions.size) {
            val oosSlice = sessions.subList(i, i + step)
            oosSlice.forEach { (date, symbolBars) ->
                val niftyBars = niftyBySession[date] ?: emptyList()
                val vix = vixBySession[date] ?: 15.0
                symbolBars.forEach { (symbol, bars) ->
                    oosTrades.addAll(replaySession(strategyId, symbol, bars, niftyBars, vix, 0.0))
                }
            }
            i += step
        }
        val metrics = computeMetrics(strategyId, oosTrades)
        return WalkForwardResult(strategyId, oosTrades, metrics, emptyMap())
    }

    fun gateState(strategyId: StrategyId, trades: List<BacktestTrade>): StrategyGateState {
        val recent = trades.takeLast(config.gate.rollingSessions * 5)
        val metrics = computeMetrics(strategyId, recent)
        val enabled = metrics.accuracy >= config.gate.minOosAccuracy &&
            metrics.profitFactor >= config.gate.minProfitFactor
        return StrategyGateState(
            strategyId = strategyId,
            enabled = enabled,
            oosAccuracy = metrics.accuracy,
            sampleSize = metrics.sampleSize,
            wilsonCiLow = metrics.wilsonCiLow,
            wilsonCiHigh = metrics.wilsonCiHigh,
            profitFactor = metrics.profitFactor,
            liveAccuracy = null,
            liveSampleSize = 0,
            showLiveWarning = false
        )
    }

    private fun longestLosingStreak(trades: List<BacktestTrade>): Int {
        var max = 0
        var current = 0
        trades.forEach {
            if (!it.isWin) { current++; max = maxOf(max, current) } else current = 0
        }
        return max
    }
}
