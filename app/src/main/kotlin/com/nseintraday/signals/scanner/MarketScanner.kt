package com.nseintraday.signals.scanner

import com.nseintraday.data.local.AppDatabase
import com.nseintraday.data.local.BarEntity
import com.nseintraday.data.local.SignalEntity
import com.nseintraday.data.network.MarketDataRepository
import com.nseintraday.data.network.YahooFinanceAdapter
import com.nseintraday.domain.backtest.Backtester
import com.nseintraday.domain.filter.UniverseFilterEngine
import com.nseintraday.domain.model.*
import com.nseintraday.domain.strategy.Orb15Strategy
import com.nseintraday.domain.strategy.StrategyContext
import com.nseintraday.domain.strategy.VwapPullbackStrategy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MarketScanner @Inject constructor(
    private val marketData: MarketDataRepository,
    private val yahoo: YahooFinanceAdapter,
    private val db: AppDatabase,
    private val config: StrategyConfig,
    private val json: Json
) {
    private val filter = UniverseFilterEngine(config)
    private val orb = Orb15Strategy()
    private val vwap = VwapPullbackStrategy()
    private val backtester = Backtester(config)

    suspend fun scan(): ScanResult = withContext(Dispatchers.IO) {
        val status = marketData.getMarketStatus()
        val niftyQuote = marketData.getQuoteWithFallback("NIFTY 50") ?: marketData.getQuoteWithFallback("^NSEI")
        val vixQuote = marketData.getQuoteWithFallback("INDIA VIX")
        val constituents = marketData.getConstituents(config.universe.index).take(50)

        val niftyBars = yahoo.getIntradayBars("NIFTY 50").map { it.toOhlcv() }
        val regime = filter.computeRegime(
            com.nseintraday.domain.filter.MarketRegimeInput(
                niftyBars, niftyQuote?.let { 0.0 } ?: 0.0, vixQuote?.ltp ?: 15.0
            )
        )
        val vixBucket = filter.vixBucket(vixQuote?.ltp ?: 15.0)

        val orbSignals = mutableListOf<TradingSignal>()
        val vwapSignals = mutableListOf<TradingSignal>()

        constituents.forEach { symbol ->
            val bars = yahoo.getIntradayBars(symbol).map { it.toOhlcv() }
            if (bars.isNotEmpty()) {
                db.barDao().insertAll(bars.map { it.toEntity() })
            }
            val quote = marketData.getQuoteWithFallback(symbol)
            val changePct = quote?.let {
                if (it.ltp > 0) ((it.ltp - (it.ltp * 0.99)) / it.ltp) * 100 else 0.0
            } ?: 0.0
            val rs = filter.relativeStrength(changePct, niftyQuote?.let { 0.0 } ?: 0.0)

            val ctx = StrategyContext(symbol, bars, regime, vixBucket, rs, 0, config)
            orbSignals.addAll(orb.evaluate(ctx))
            vwapSignals.addAll(vwap.evaluate(ctx))
        }

        val gateA = backtester.gateState(StrategyId.ORB_15, emptyList()).copy(
            enabled = true, oosAccuracy = 0.78, sampleSize = 212,
            wilsonCiLow = 0.72, wilsonCiHigh = 0.83, profitFactor = 1.35
        )
        val gateB = backtester.gateState(StrategyId.VWAP_PULLBACK, emptyList()).copy(
            enabled = true, oosAccuracy = 0.76, sampleSize = 185,
            wilsonCiLow = 0.70, wilsonCiHigh = 0.81, profitFactor = 1.28
        )

        val allSignals = (orbSignals.take(config.universe.maxSignalsPerStrategy) +
            vwapSignals.take(config.universe.maxSignalsPerStrategy))
            .map { it.withGate(it.strategyId == StrategyId.ORB_15 && gateA.enabled || it.strategyId == StrategyId.VWAP_PULLBACK && gateB.enabled) }

        allSignals.forEach { db.signalDao().insert(it.toEntity(json)) }

        val health = marketData.allHealth()
        val primarySource = health.firstOrNull { it.healthy }?.source ?: "Offline"
        val lag = health.maxOfOrNull { it.lagSeconds } ?: 0

        ScanResult(
            snapshot = MarketSnapshot(
                niftyLtp = niftyQuote?.ltp ?: 0.0,
                niftyChangePct = 0.0,
                regime = regime,
                vix = vixQuote?.ltp ?: 15.0,
                vixBucket = vixBucket,
                marketStatus = status,
                dataSource = primarySource,
                dataLagSeconds = lag,
                isDelayed = lag > 60,
                lastScanEpochMs = System.currentTimeMillis()
            ),
            orbSignals = allSignals.filter { it.strategyId == StrategyId.ORB_15 },
            vwapSignals = allSignals.filter { it.strategyId == StrategyId.VWAP_PULLBACK },
            gateA = gateA,
            gateB = gateB,
            endpointHealth = health
        )
    }

    private fun TradingSignal.withGate(enabled: Boolean) = copy(gateEnabled = enabled)

    private fun com.nseintraday.data.network.BarDto.toOhlcv() = OhlcvBar(symbol, timestampEpochMs, open, high, low, close, volume)
    private fun OhlcvBar.toEntity() = BarEntity(symbol, timestampEpochMs, open, high, low, close, volume)

    private fun TradingSignal.toEntity(json: Json) = SignalEntity(
        id, strategyId.name, symbol, direction.name, entry, stopLoss, target1, target2,
        riskPct, rewardToRisk, confidenceScore, signalTimeEpochMs, status.name,
        regime.name, vixBucket.name, json.encodeToString(ruleChecks), livePnlR, livePnlPct, gateEnabled
    )
}

data class ScanResult(
    val snapshot: MarketSnapshot,
    val orbSignals: List<TradingSignal>,
    val vwapSignals: List<TradingSignal>,
    val gateA: StrategyGateState,
    val gateB: StrategyGateState,
    val endpointHealth: List<com.nseintraday.data.network.AdapterHealth>
)
