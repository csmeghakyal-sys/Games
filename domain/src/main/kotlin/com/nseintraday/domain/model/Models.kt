package com.nseintraday.domain.model

import kotlinx.serialization.Serializable

data class OhlcvBar(
    val symbol: String,
    val timestampEpochMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

enum class MarketRegime { BULLISH, BEARISH, NEUTRAL }

enum class VixBucket { LOW, NORMAL, HIGH }

enum class SignalDirection { LONG, SHORT }

enum class SignalStatus {
    WAITING, ACTIVE, TARGET1_HIT, TARGET2_HIT, STOPPED, TIME_EXIT, MISSED, CLOSED
}

enum class StrategyId(val displayName: String) {
    ORB_15("A · ORB-15"),
    VWAP_PULLBACK("B · VWAP Pullback")
}

@Serializable
data class StrategyConfig(
    val version: Int = 1,
    val strategyA: StrategyAConfig = StrategyAConfig(),
    val strategyB: StrategyBConfig = StrategyBConfig(),
    val universe: UniverseConfig = UniverseConfig(),
    val costs: CostConfig = CostConfig(),
    val gate: GateConfig = GateConfig()
)

@Serializable
data class StrategyAConfig(
    val orWindowMinutes: Int = 15,
    val volumeMultiple: Double = 1.5,
    val targetMultiple: Double = 0.8,
    val orWidthMinPct: Double = 0.3,
    val orWidthMaxPct: Double = 1.5,
    val maxChaseOrHeightFraction: Double = 0.35,
    val rsiLongMin: Double = 55.0,
    val rsiLongMax: Double = 80.0,
    val rsiShortMin: Double = 20.0,
    val rsiShortMax: Double = 45.0
)

@Serializable
data class StrategyBConfig(
    val vwapProximityPct: Double = 0.15,
    val rsiFloor: Double = 40.0,
    val targetMultiple: Double = 1.0,
    val consecutiveBarsAboveVwap: Int = 6,
    val maxChasePct: Double = 0.15,
    val minRoomR: Double = 0.6
)

@Serializable
data class UniverseConfig(
    val index: String = "NIFTY 200",
    val maxSignalsPerStrategy: Int = 5,
    val minPrice: Double = 100.0,
    val maxPrice: Double = 20000.0
)

@Serializable
data class CostConfig(
    val slippagePctPerSide: Double = 0.05,
    val roundTripCostPct: Double = 0.10,
    val brokeragePerOrder: Double = 20.0
)

@Serializable
data class GateConfig(
    val minOosAccuracy: Double = 0.75,
    val minProfitFactor: Double = 1.2,
    val liveWarningAccuracy: Double = 0.65,
    val rollingSessions: Int = 60
)

data class RuleCheck(val name: String, val passed: Boolean, val detail: String)

data class TradingSignal(
    val id: String,
    val strategyId: StrategyId,
    val symbol: String,
    val direction: SignalDirection,
    val entry: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val riskPct: Double,
    val rewardToRisk: Double,
    val confidenceScore: Int,
    val signalTimeEpochMs: Long,
    val status: SignalStatus,
    val regime: MarketRegime,
    val vixBucket: VixBucket,
    val ruleChecks: List<RuleCheck> = emptyList(),
    val livePnlR: Double? = null,
    val livePnlPct: Double? = null,
    val gateEnabled: Boolean = true
) {
    val risk: Double get() = kotlin.math.abs(entry - stopLoss)
}

data class MarketSnapshot(
    val niftyLtp: Double,
    val niftyChangePct: Double,
    val regime: MarketRegime,
    val vix: Double,
    val vixBucket: VixBucket,
    val marketStatus: String,
    val dataSource: String,
    val dataLagSeconds: Long,
    val isDelayed: Boolean,
    val lastScanEpochMs: Long?
)

data class StrategyGateState(
    val strategyId: StrategyId,
    val enabled: Boolean,
    val oosAccuracy: Double,
    val sampleSize: Int,
    val wilsonCiLow: Double,
    val wilsonCiHigh: Double,
    val profitFactor: Double,
    val liveAccuracy: Double?,
    val liveSampleSize: Int,
    val showLiveWarning: Boolean
)

data class BacktestMetrics(
    val strategyId: StrategyId,
    val accuracy: Double,
    val profitFactor: Double,
    val expectancyR: Double,
    val averageR: Double,
    val maxDrawdownR: Double,
    val avgTradesPerDay: Double,
    val avgHoldingMinutes: Double,
    val longestLosingStreak: Int,
    val sampleSize: Int,
    val wilsonCiLow: Double,
    val wilsonCiHigh: Double
)

data class SymbolQuote(
    val symbol: String,
    val ltp: Double,
    val open: Double,
    val high: Double,
    val low: Double,
    val prevClose: Double,
    val changePct: Double,
    val volume: Long,
    val timestampEpochMs: Long,
    val priceBand: String = "No Band",
    val isFoEligible: Boolean = true,
    val deliveryPct: Double? = null
)

data class FilteredSymbol(
    val symbol: String,
    val quote: SymbolQuote,
    val relativeStrength: Double,
    val atrPct: Double,
    val avgVolume20: Double,
    val avgTurnover20: Double,
    val passesGapFilter: Boolean
)
