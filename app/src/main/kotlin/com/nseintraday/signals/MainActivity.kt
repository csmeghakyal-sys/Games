package com.nseintraday.signals

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.nseintraday.domain.model.TradingSignal
import com.nseintraday.signals.ui.*
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    NseIntradayNavHost()
                }
            }
        }
    }
}

@Composable
fun NseIntradayNavHost() {
    val navController = rememberNavController()
    val viewModel: HomeViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()
    var selectedSignal by remember { mutableStateOf<TradingSignal?>(null) }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                uiState = uiState,
                onRefresh = { viewModel.refresh() },
                onAcceptDisclaimer = { viewModel.acceptDisclaimer() },
                onSignalClick = { signal ->
                    selectedSignal = signal
                    navController.navigate("detail")
                },
                onNavigateSettings = { navController.navigate("settings") },
                onNavigateBacktest = { navController.navigate("backtest") },
                onNavigateDisclaimer = { navController.navigate("disclaimer") },
                onNavigateDataHealth = { navController.navigate("health") }
            )
        }
        composable("detail") {
            selectedSignal?.let { signal ->
                SignalDetailScreen(signal = signal, onBack = { navController.popBackStack() })
            }
        }
        composable("settings") {
            SettingsScreen(config = viewModel.strategyConfig, onBack = { navController.popBackStack() })
        }
        composable("backtest") {
            BacktestReportScreen(onBack = { navController.popBackStack() })
        }
        composable("disclaimer") {
            DisclaimerScreen(onBack = { navController.popBackStack() })
        }
        composable("health") {
            DataHealthScreen(
                health = uiState.scanResult.endpointHealth,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
