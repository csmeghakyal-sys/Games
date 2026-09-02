package com.nseintraday.domain.filter

import com.nseintraday.domain.model.FilteredSymbol
import com.nseintraday.domain.model.MarketRegime
import com.nseintraday.domain.model.OhlcvBar
import com.nseintraday.domain.model.StrategyConfig
import com.nseintraday.domain.model.SymbolQuote
import com.nseintraday.domain.model.VixBucket
import com.nseintraday.domain.indicator.Indicators
import com.nseintraday.domain.util.MarketTime
import kotlin.math.abs

data class MarketRegimeInput(
    val niftyBars: List<OhlcvBar>,
    val niftyChangePct: Double,
    val vix: Double
)

data class ExclusionLists(
    val foBan: Set<String> = emptySet(),
    val asm: Set<String> = emptySet(),
    val gsm: Set<String> = emptySet(),
    val corporateActionToday: Set<String> = emptySet(),
    val resultsToday: Set<String> = emptySet()
)

class UniverseFilterEngine(private val config: StrategyConfig) {

    fun computeRegime(input: MarketRegimeInput): MarketRegime {
        val bars = input.niftyBars
        if (bars.isEmpty()) return MarketRegime.NEUTRAL
        val closes = bars.map { it.close }
        val vwap = Indicators.sessionVwap(bars)
        val (_, stUp) = Indicators.supertrend(bars, 10, 3.0)
        val lastIdx = bars.lastIndex
        val lastClose = closes[lastIdx]
        val lastVwap = vwap[lastIdx] ?: return MarketRegime.NEUTRAL
        val stBull = stUp[lastIdx] == true
        val orBars = bars.filter {
            val m = MarketTime.sessionMinutes(it.timestampEpochMs)
            m in (9 * 60 + 15)..(9 * 60 + 30)
        }
        val orMid = if (orBars.isNotEmpty()) {
            (orBars.maxOf { it.high } + orBars.minOf { it.low }) / 2
        } else lastClose

        val bullish = lastClose > lastVwap && stBull && lastClose >= orMid
        val bearish = lastClose < lastVwap && stUp[lastIdx] == false && lastClose <= orMid
        return when {
            bullish -> MarketRegime.BULLISH
            bearish -> MarketRegime.BEARISH
            else -> MarketRegime.NEUTRAL
        }
    }

    fun vixBucket(vix: Double): VixBucket = when {
        vix < 13 -> VixBucket.LOW
        vix <= 20 -> VixBucket.NORMAL
        else -> VixBucket.HIGH
    }

    fun passesDailyFilters(
        symbol: String,
        quote: SymbolQuote,
        dailyBars: List<OhlcvBar>,
        exclusions: ExclusionLists
    ): Boolean {
        val cfg = config.universe
        if (quote.prevClose < cfg.minPrice || quote.prevClose > cfg.maxPrice) return false
        if (symbol in exclusions.foBan || symbol in exclusions.asm || symbol in exclusions.gsm) return false
        if (symbol in exclusions.corporateActionToday || symbol in exclusions.resultsToday) return false
        if (quote.priceBand != "No Band") return false
        if (!quote.isFoEligible) return false
        if (dailyBars.size < 20) return false

        val avgVol = dailyBars.takeLast(20).map { it.volume.toDouble() }.average()
        val avgTurnover = dailyBars.takeLast(20).map { it.close * it.volume }.average()
        if (avgVol < 500_000 || avgTurnover < 750_000_000) return false

        val atr = Indicators.atrWilder(dailyBars, 14).lastOrNull() ?: return false
        val atrPct = atr / quote.prevClose * 100
        if (atrPct < 1.2 || atrPct > 5.0) return false

        val prev = dailyBars.lastOrNull() ?: return false
        val prevRange = prev.high - prev.low
        if (prevRange > 3 * atr) return false

        return true
    }

    fun relativeStrength(stockChangePct: Double, niftyChangePct: Double): Double =
        stockChangePct - niftyChangePct

    fun passesGapFilter(quote: SymbolQuote): Boolean {
        if (quote.prevClose <= 0) return false
        val gapPct = abs(quote.open - quote.prevClose) / quote.prevClose * 100
        return gapPct <= 3.0
    }

    fun buildFilteredSymbol(
        quote: SymbolQuote,
        dailyBars: List<OhlcvBar>,
        niftyChangePct: Double
    ): FilteredSymbol {
        val atr = Indicators.atrWilder(dailyBars, 14).lastOrNull() ?: 0.0
        return FilteredSymbol(
            symbol = quote.symbol,
            quote = quote,
            relativeStrength = relativeStrength(quote.changePct, niftyChangePct),
            atrPct = if (quote.prevClose > 0) atr / quote.prevClose * 100 else 0.0,
            avgVolume20 = dailyBars.takeLast(20).map { it.volume.toDouble() }.average(),
            avgTurnover20 = dailyBars.takeLast(20).map { it.close * it.volume }.average(),
            passesGapFilter = passesGapFilter(quote)
        )
    }

    fun allowsDirection(regime: MarketRegime, direction: com.nseintraday.domain.model.SignalDirection, rs: Double): Boolean {
        return when (regime) {
            MarketRegime.BULLISH -> direction == com.nseintraday.domain.model.SignalDirection.LONG
            MarketRegime.BEARISH -> direction == com.nseintraday.domain.model.SignalDirection.SHORT
            MarketRegime.NEUTRAL -> when (direction) {
                com.nseintraday.domain.model.SignalDirection.LONG -> rs >= 0.3
                com.nseintraday.domain.model.SignalDirection.SHORT -> rs <= -0.3
            }
        }
    }
}
