package com.nseintraday.domain.indicator

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class IndicatorsTest {

    private fun barsFromCloses(closes: List<Double>) = closes.mapIndexed { i, c ->
        com.nseintraday.domain.model.OhlcvBar("TEST", i * 300_000L, c, c + 0.5, c - 0.5, c, 1000L)
    }

    @Test
    fun sma_computesCorrectly() {
        val values = listOf(1.0, 2.0, 3.0, 4.0, 5.0)
        val result = Indicators.sma(values, 3)
        assertEquals(null, result[0])
        assertEquals(null, result[1])
        assertEquals(2.0, result[2]!!, 1e-6)
        assertEquals(3.0, result[3]!!, 1e-6)
        assertEquals(4.0, result[4]!!, 1e-6)
    }

    @Test
    fun ema_seedAndSmooth() {
        val values = (1..20).map { it.toDouble() }
        val result = Indicators.ema(values, 5)
        assertNotNull(result[4])
        assertNotNull(result[19])
        assertEquals(true, result[19]!! > result[4]!!)
    }

    @Test
    fun rsi_wilder_reference() {
        val closes = listOf(
            44.34, 44.09, 43.61, 44.33, 44.83, 45.10, 45.42, 45.84,
            46.08, 45.89, 46.03, 45.61, 46.28, 46.28, 46.00, 46.03,
            46.41, 46.22, 45.64, 46.21
        )
        val rsi = Indicators.rsiWilder(closes, 14)
        val last = rsi[19]
        assertNotNull(last)
        assertEquals(63.45, last, 1.0)
    }

    @Test
    fun atr_wilder_positive() {
        val bars = barsFromCloses((1..20).map { 100.0 + it })
        val atr = Indicators.atrWilder(bars, 14)
        assertNotNull(atr[19])
        assertEquals(true, atr[19]!! > 0)
    }

    @Test
    fun bollinger_bands() {
        val closes = (1..25).map { it.toDouble() }
        val (mid, upper, lower) = Indicators.bollingerBands(closes, 20, 2.0)
        assertNotNull(mid[24])
        assertNotNull(upper[24])
        assertNotNull(lower[24])
        assertEquals(true, upper[24]!! > mid[24]!!)
        assertEquals(true, lower[24]!! < mid[24]!!)
    }

    @Test
    fun sessionVwap_accumulates() {
        val bars = listOf(
            com.nseintraday.domain.model.OhlcvBar("T", 1_000L, 100.0, 102.0, 98.0, 101.0, 1000),
            com.nseintraday.domain.model.OhlcvBar("T", 2_000L, 101.0, 103.0, 100.0, 102.0, 2000)
        )
        val vwap = Indicators.sessionVwap(bars)
        assertNotNull(vwap[0])
        assertNotNull(vwap[1])
        assertEquals(true, vwap[1]!! > vwap[0]!!)
    }
}
