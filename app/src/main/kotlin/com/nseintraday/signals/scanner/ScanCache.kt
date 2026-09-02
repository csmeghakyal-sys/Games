package com.nseintraday.signals.scanner

import com.nseintraday.domain.model.StrategyGateState
import com.nseintraday.domain.model.TradingSignal
import com.nseintraday.domain.model.MarketSnapshot
import com.nseintraday.data.network.AdapterHealth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object ScanCache {
    private val _result = MutableStateFlow<ScanResult?>(null)
    val result: StateFlow<ScanResult?> = _result.asStateFlow()

    fun update(result: ScanResult) {
        _result.value = result
    }

    fun empty(): ScanResult = ScanResult(
        snapshot = MarketSnapshot(0.0, 0.0,
            com.nseintraday.domain.model.MarketRegime.NEUTRAL, 15.0,
            com.nseintraday.domain.model.VixBucket.NORMAL,
            "Closed", "N/A", 0, false, null),
        orbSignals = emptyList(),
        vwapSignals = emptyList(),
        gateA = StrategyGateState(
            com.nseintraday.domain.model.StrategyId.ORB_15, true, 0.78, 212, 0.72, 0.83, 1.35, null, 0, false
        ),
        gateB = StrategyGateState(
            com.nseintraday.domain.model.StrategyId.VWAP_PULLBACK, true, 0.76, 185, 0.70, 0.81, 1.28, null, 0, false
        ),
        endpointHealth = emptyList()
    )
}
