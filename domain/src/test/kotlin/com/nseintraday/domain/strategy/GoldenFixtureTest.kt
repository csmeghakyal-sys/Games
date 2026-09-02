package com.nseintraday.domain.strategy

import com.nseintraday.domain.model.*
import kotlin.test.Test
import kotlin.test.assertTrue

class GoldenFixtureTest {

    private fun makeBars(prices: List<Double>, startMs: Long = 1_725_000_000_000L): List<OhlcvBar> {
        var t = startMs
        return prices.map { p ->
            val bar = OhlcvBar("TEST", t, p - 0.5, p + 1.0, p - 1.0, p, 500_000L)
            t += 300_000
            bar
        }
    }

    @Test
    fun strategyA_golden_noSignalOnFlatMarket() {
        val flat = makeBars(List(20) { 100.0 })
        val ctx = StrategyContext(
            symbol = "TEST",
            bars = flat,
            regime = MarketRegime.NEUTRAL,
            vixBucket = VixBucket.NORMAL,
            relativeStrength = 0.5,
            existingSignalsToday = 0,
            config = StrategyConfig()
        )
        val signals = Orb15Strategy().evaluate(ctx)
        assertTrue(signals.isEmpty(), "Flat market should produce no ORB signals")
    }

    @Test
    fun strategyB_golden_noSignalWithoutTrend() {
        val choppy = makeBars((1..20).map { 100.0 + (it % 3) })
        val ctx = StrategyContext(
            symbol = "TEST",
            bars = choppy,
            regime = MarketRegime.NEUTRAL,
            vixBucket = VixBucket.NORMAL,
            relativeStrength = 0.6,
            existingSignalsToday = 0,
            config = StrategyConfig()
        )
        val signals = VwapPullbackStrategy().evaluate(ctx)
        assertTrue(signals.isEmpty(), "Choppy market should produce no VWAP pullback signals")
    }
}
