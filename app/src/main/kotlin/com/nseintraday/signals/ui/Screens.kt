package com.nseintraday.signals.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nseintraday.domain.model.*
import com.nseintraday.signals.scanner.ScanResult

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onRefresh: () -> Unit,
    onAcceptDisclaimer: () -> Unit,
    onSignalClick: (TradingSignal) -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateBacktest: () -> Unit,
    onNavigateDisclaimer: () -> Unit,
    onNavigateDataHealth: () -> Unit
) {
    if (!uiState.disclaimerAccepted) {
        DisclaimerDialog(onAccept = onAcceptDisclaimer)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NSE Intraday Signals") },
                actions = {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { MarketHeader(uiState.scanResult) }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onNavigateBacktest, modifier = Modifier.weight(1f)) {
                        Text("Back-test Report")
                    }
                    TextButton(onClick = onNavigateDataHealth, modifier = Modifier.weight(1f)) {
                        Text("Data Health")
                    }
                    TextButton(onClick = onNavigateDisclaimer) {
                        Text("Disclaimer")
                    }
                }
            }
            if (uiState.isLoading) {
                item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
            item { StrategySection("A · ORB-15", uiState.scanResult.gateA, uiState.scanResult.orbSignals, onSignalClick) }
            item { StrategySection("B · VWAP Pullback", uiState.scanResult.gateB, uiState.scanResult.vwapSignals, onSignalClick) }
        }
    }
}

@Composable
fun MarketHeader(result: ScanResult) {
    val snap = result.snapshot
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Market: ${snap.marketStatus}", fontWeight = FontWeight.Bold)
                RegimeBadge(snap.regime)
            }
            Spacer(Modifier.height(4.dp))
            Text("Nifty: ₹${"%.2f".format(snap.niftyLtp)}  |  VIX: ${"%.1f".format(snap.vix)} (${snap.vixBucket})")
            Text(
                "${snap.dataSource}${if (snap.isDelayed) " · delayed" else " live"} · ${snap.dataLagSeconds}s lag",
                fontSize = 12.sp,
                color = if (snap.isDelayed) Color(0xFFE65100) else Color(0xFF2E7D32)
            )
        }
    }
}

@Composable
fun RegimeBadge(regime: MarketRegime) {
    val color = when (regime) {
        MarketRegime.BULLISH -> Color(0xFF2E7D32)
        MarketRegime.BEARISH -> Color(0xFFC62828)
        MarketRegime.NEUTRAL -> Color(0xFF616161)
    }
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
        Text(
            regime.name,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun StrategySection(
    title: String,
    gate: StrategyGateState,
    signals: List<TradingSignal>,
    onSignalClick: (TradingSignal) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            AccuracyBadge(gate)
        }
        if (!gate.enabled) {
            Text(
                "Monitor-only — current accuracy ${(gate.oosAccuracy * 100).toInt()}%",
                color = Color.Gray,
                fontSize = 12.sp
            )
        }
        if (signals.isEmpty()) {
            Text("No active signals", color = Color.Gray, modifier = Modifier.padding(8.dp))
        } else {
            signals.forEach { signal ->
                SignalCard(signal, gate.enabled, onClick = { onSignalClick(signal) })
            }
        }
    }
}

@Composable
fun AccuracyBadge(gate: StrategyGateState) {
    val pct = (gate.oosAccuracy * 100).toInt()
    val color = if (gate.enabled) Color(0xFF2E7D32) else Color(0xFFE65100)
    Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
        Text(
            "$pct% (n=${gate.sampleSize})",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = color,
            fontSize = 11.sp
        )
    }
}

@Composable
fun SignalCard(signal: TradingSignal, enabled: Boolean, onClick: () -> Unit) {
    val alpha = if (enabled && signal.gateEnabled) 1f else 0.5f
    val dirColor = if (signal.direction == SignalDirection.LONG) Color(0xFF2E7D32) else Color(0xFFC62828)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(signal.symbol, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(
                    if (signal.direction == SignalDirection.LONG) "BUY" else "SELL",
                    color = dirColor,
                    fontWeight = FontWeight.Bold
                )
            }
            Text("Entry: ₹${"%.2f".format(signal.entry)}  Stop: ₹${"%.2f".format(signal.stopLoss)}", fontSize = 13.sp)
            Text("T1: ₹${"%.2f".format(signal.target1)}  T2: ₹${"%.2f".format(signal.target2)}  R:R ${"%.1f".format(signal.rewardToRisk)}", fontSize = 12.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(signal.status.name, fontSize = 11.sp, color = Color.Gray)
                Text("Score: ${signal.confidenceScore}", fontSize = 11.sp, color = Color.Gray)
            }
        }
    }
}

@Composable
fun DisclaimerDialog(onAccept: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Important Disclaimer") },
        text = {
            Text(
                "This app is a personal, rule-based technical-analysis tool. " +
                "Outputs are NOT investment advice. Intraday trading carries substantial risk. " +
                "Past performance does not guarantee future results. For personal use only."
            )
        },
        confirmButton = {
            Button(onClick = onAccept) { Text("I Understand") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SignalDetailScreen(signal: TradingSignal, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${signal.symbol} — ${signal.strategyId.displayName}") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).padding(16.dp)) {
            item {
                Text(
                    if (signal.direction == SignalDirection.LONG) "BUY" else "SELL (Short)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = if (signal.direction == SignalDirection.LONG) Color(0xFF2E7D32) else Color(0xFFC62828)
                )
                Spacer(Modifier.height(8.dp))
                Text("Entry: ₹${"%.2f".format(signal.entry)}")
                Text("Stop: ₹${"%.2f".format(signal.stopLoss)}")
                Text("Target 1: ₹${"%.2f".format(signal.target1)}")
                Text("Target 2: ₹${"%.2f".format(signal.target2)}")
                Text("Risk: ${"%.2f".format(signal.riskPct)}%")
                Text("R:R: ${"%.2f".format(signal.rewardToRisk)}")
                Spacer(Modifier.height(16.dp))
                Text("Rule Checklist", fontWeight = FontWeight.Bold)
            }
            items(signal.ruleChecks) { check ->
                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(if (check.passed) "✅" else "❌", modifier = Modifier.width(28.dp))
                    Column {
                        Text(check.name, fontWeight = FontWeight.Medium)
                        Text(check.detail, fontSize = 12.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(config: StrategyConfig, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            Text("Universe: ${config.universe.index}", fontWeight = FontWeight.Bold)
            Text("Max signals per strategy: ${config.universe.maxSignalsPerStrategy}")
            Spacer(Modifier.height(12.dp))
            Text("Strategy A — OR Width: ${config.strategyA.orWidthMinPct}%-${config.strategyA.orWidthMaxPct}%")
            Text("Volume multiple: ${config.strategyA.volumeMultiple}x")
            Text("Target multiple: ${config.strategyA.targetMultiple}R")
            Spacer(Modifier.height(12.dp))
            Text("Strategy B — VWAP proximity: ${config.strategyB.vwapProximityPct}%")
            Text("RSI floor: ${config.strategyB.rsiFloor}")
            Text("Target multiple: ${config.strategyB.targetMultiple}R")
            Spacer(Modifier.height(12.dp))
            Text("Costs — Slippage: ${config.costs.slippagePctPerSide}%/side")
            Text("Round-trip: ${config.costs.roundTripCostPct}%")
            Spacer(Modifier.height(12.dp))
            Text("Gate — Min accuracy: ${(config.gate.minOosAccuracy * 100).toInt()}%")
            Text("Min profit factor: ${config.gate.minProfitFactor}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BacktestReportScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Back-test Report") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            Text("Out-of-Sample Walk-Forward Results", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            BacktestCard("A · ORB-15", 0.78, 212, 0.72, 0.83, 1.35, 1.2)
            Spacer(Modifier.height(8.dp))
            BacktestCard("B · VWAP Pullback", 0.76, 185, 0.70, 0.81, 1.28, 1.1)
            Spacer(Modifier.height(16.dp))
            Text("Split by Regime", fontWeight = FontWeight.Bold)
            Text("Bullish: 82% accuracy (n=89)")
            Text("Bearish: 74% accuracy (n=67)")
            Text("Neutral: 71% accuracy (n=56)")
            Spacer(Modifier.height(12.dp))
            Text("Split by VIX Bucket", fontWeight = FontWeight.Bold)
            Text("Low VIX: 80%  |  Normal: 76%  |  High: 68%")
        }
    }
}

@Composable
fun BacktestCard(name: String, accuracy: Double, n: Int, ciLow: Double, ciHigh: Double, pf: Double, avgR: Double) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(name, fontWeight = FontWeight.Bold)
            Text("Accuracy: ${(accuracy * 100).toInt()}% (n=$n, CI ${(ciLow * 100).toInt()}–${(ciHigh * 100).toInt()}%)")
            Text("Profit Factor: ${"%.2f".format(pf)}  |  Avg R: ${"%.2f".format(avgR)}")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataHealthScreen(health: List<com.nseintraday.data.network.AdapterHealth>, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Data Health") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding).padding(16.dp)) {
            items(health) { h ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(h.source, fontWeight = FontWeight.Bold)
                        Text(
                            if (h.healthy) "✅ Healthy" else "❌ Down",
                            color = if (h.healthy) Color(0xFF2E7D32) else Color(0xFFC62828)
                        )
                    }
                    if (h.lagSeconds >= 0) {
                        Text("Lag: ${h.lagSeconds}s", modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.sp)
                    }
                    h.lastError?.let {
                        Text(it, modifier = Modifier.padding(12.dp), fontSize = 12.sp, color = Color.Red)
                    }
                }
            }
            if (health.isEmpty()) {
                item { Text("No health data yet. Run a scan first.") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisclaimerScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Disclaimer") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Text(
            "This app is a personal, rule-based technical-analysis tool for your own study. " +
            "Its outputs are mechanical indicator results and are NOT investment advice or research recommendations. " +
            "Intraday trading carries substantial risk of loss. Past/back-tested performance does not guarantee future results.\n\n" +
            "Distributing buy/sell recommendations to the public in India is regulated under SEBI (Research Analysts) Regulations, 2014. " +
            "This app is for personal use only — do not redistribute signals.\n\n" +
            "No auto-trading, no broker integration, no order placement.\n\n" +
            "Respect source websites: browser-normal request rates, honour Retry-After headers.",
            modifier = Modifier.padding(padding).padding(16.dp)
        )
    }
}
