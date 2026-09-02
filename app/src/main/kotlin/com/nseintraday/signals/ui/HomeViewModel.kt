package com.nseintraday.signals.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nseintraday.data.local.AppDatabase
import com.nseintraday.data.network.MarketDataRepository
import com.nseintraday.domain.model.StrategyConfig
import com.nseintraday.signals.scanner.MarketScanner
import com.nseintraday.signals.scanner.ScanCache
import com.nseintraday.signals.scanner.ScanResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val scanResult: ScanResult = ScanCache.empty(),
    val isLoading: Boolean = false,
    val disclaimerAccepted: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val scanner: MarketScanner,
    private val marketData: MarketDataRepository,
    private val db: AppDatabase,
    private val config: StrategyConfig
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            ScanCache.result.collect { cached ->
                if (cached != null) {
                    _uiState.update { it.copy(scanResult = cached, isLoading = false) }
                }
            }
        }
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            try {
                val result = scanner.scan()
                ScanCache.update(result)
                _uiState.update { it.copy(scanResult = result, isLoading = false) }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun acceptDisclaimer() {
        _uiState.update { it.copy(disclaimerAccepted = true) }
    }

    val strategyConfig: StrategyConfig get() = config
}
