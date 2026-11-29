package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.WatchlistEntity
import com.example.data.market.MarketRepository
import com.example.domain.model.PaperOrder
import com.example.domain.model.PaperPosition
import com.example.ui.MarketUiState
import com.example.ui.components.CandlestickAndOverlayChart
import com.example.ui.components.DigitsInputTransformation
import com.example.ui.components.ProtonOutlinedTextField
import com.example.ui.components.RsiSubChart
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CyberBorder
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.LocalProtonMonoTypography
import com.example.ui.theme.LocalProtonNumericTypography
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.TerminalGreen
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TradingScreen(
    marketState: MarketUiState,
    selectedSymbol: String,
    watchlist: List<WatchlistEntity>,
    paperCash: Double,
    paperPositions: List<PaperPosition>,
    paperOrders: List<PaperOrder>,
    tradeFeedback: String?,
    onEnsureLoaded: () -> Unit,
    onSearchSymbol: (String) -> Unit,
    onAddWatchlist: (String, String, String) -> Unit,
    onPlacePaperOrder: (String, Int) -> Unit,
    onResetPaper: () -> Unit,
    onSaveEduNote: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) {
        onEnsureLoaded()
    }

    val searchState = rememberTextFieldState()
    val searchKeyboardOpts = remember {
        KeyboardOptions(
            capitalization = KeyboardCapitalization.Characters,
            imeAction = ImeAction.Search
        )
    }
    var showCandlesticks by remember { mutableStateOf(true) }
    val qtyState = rememberTextFieldState("1")
    var activeSubTab by remember { mutableStateOf(0) } // 0: Charts & Indicators, 1: Paper Trade, 2: Edu Guide

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(14.dp)
    ) {
        Text("NSE / BSE Trading Education", style = MaterialTheme.typography.headlineMedium, color = ElectricCyan)
        Spacer(Modifier.height(6.dp))

        // Mandatory Safety Disclaimer
        Surface(
            color = CautionAmber.copy(alpha = 0.12f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Educational only • Paper trading uses virtual INR. Delayed public data; no guaranteed accuracy or profit. Not personalized investment advice.",
                style = MaterialTheme.typography.labelSmall,
                color = CautionAmber,
                modifier = Modifier.padding(10.dp)
            )
        }

        Spacer(Modifier.height(10.dp))

        // Stock Search Bar (NSE .NS / BSE .BO)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProtonOutlinedTextField(
                state = searchState,
                placeholder = { Text("Search e.g. TCS.NS, INFY.BO, ^NSEI") },
                keyboardOptions = searchKeyboardOpts,
                onKeyboardAction = {
                    val query = searchState.text.toString()
                    if (query.isNotBlank()) onSearchSymbol(query)
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("stock_search_input")
            )
            Button(
                onClick = {
                    val query = searchState.text.toString()
                    if (query.isNotBlank()) onSearchSymbol(query)
                },
                modifier = Modifier
                    .height(50.dp)
                    .testTag("stock_search_button")
            ) {
                Icon(Icons.Default.Search, contentDescription = "Search Stock")
            }
        }

        Spacer(Modifier.height(8.dp))

        // Quick Market Overview & Watchlist Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val quickSymbols by remember(watchlist, searchState) {
                derivedStateOf {
                    val base = if (watchlist.isNotEmpty()) {
                        watchlist.map { it.symbol to it.exchange }
                    } else {
                        MarketRepository.defaultIndianSymbols.map { it.first to it.third }
                    }
                    val q = searchState.text.toString().trim()
                    if (q.isEmpty()) base
                    else {
                        val filtered = base.filter { it.first.contains(q, ignoreCase = true) }
                        filtered.ifEmpty { base }
                    }
                }
            }
            quickSymbols.forEach { (sym, exch) ->
                FilterChip(
                    selected = sym == selectedSymbol,
                    onClick = { onSearchSymbol(sym) },
                    label = { Text("$sym ($exch)", style = LocalProtonMonoTypography.current.technicalSmall) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Sub-tab selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Charts & TA", "Paper Trade", "Edu Glossary").forEachIndexed { idx, title ->
                FilterChip(
                    selected = activeSubTab == idx,
                    onClick = { activeSubTab = idx },
                    label = { Text(title, style = MaterialTheme.typography.labelMedium) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (activeSubTab) {
            0 -> ChartsAndIndicatorsTab(
                marketState = marketState,
                selectedSymbol = selectedSymbol,
                showCandlesticks = showCandlesticks,
                onToggleChartStyle = { showCandlesticks = !showCandlesticks },
                onRetry = { onSearchSymbol(selectedSymbol) },
                onAddWatchlist = onAddWatchlist,
                onSaveEduNote = onSaveEduNote
            )
            1 -> PaperTradingTab(
                marketState = marketState,
                paperCash = paperCash,
                positions = paperPositions,
                orders = paperOrders,
                qtyState = qtyState,
                feedback = tradeFeedback,
                onBuy = { onPlacePaperOrder("BUY", qtyState.text.toString().toIntOrNull() ?: 0) },
                onSell = { onPlacePaperOrder("SELL", qtyState.text.toString().toIntOrNull() ?: 0) },
                onReset = onResetPaper
            )
            2 -> EducationalGlossaryTab(onSaveEduNote = onSaveEduNote)
        }
    }
}

@Composable
private fun ChartsAndIndicatorsTab(
    marketState: MarketUiState,
    selectedSymbol: String,
    showCandlesticks: Boolean,
    onToggleChartStyle: () -> Unit,
    onRetry: () -> Unit,
    onAddWatchlist: (String, String, String) -> Unit,
    onSaveEduNote: (String, String, String) -> Unit
) {
    when (marketState) {
        is MarketUiState.Idle -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Ready to fetch delayed NSE/BSE quote for $selectedSymbol", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Load Quote")
                    }
                }
            }
        }
        is MarketUiState.Loading -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = ElectricCyan)
                    Spacer(Modifier.height(10.dp))
                    Text("Fetching $selectedSymbol from Yahoo Finance...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        is MarketUiState.Error -> {
            Card(
                colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.12f)),
                border = BorderStroke(1.dp, AlertCrimson),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Market Data Unavailable", style = MaterialTheme.typography.titleMedium, color = AlertCrimson)
                    Spacer(Modifier.height(4.dp))
                    Text(marketState.message, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Retry Live Fetch")
                    }
                }
            }
        }
        is MarketUiState.Loaded -> {
            val q = marketState.quote
            val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }
            val positive = q.changePercent >= 0.0

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${q.companyName} (${q.symbol})", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${q.exchange} • ${q.providerName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricBlue
                            )
                            Text(
                                "${q.delayNote} • Updated ${dateFmt.format(Date(q.lastUpdatedEpochMs))}",
                                style = LocalProtonNumericTypography.current.dateTime,
                                color = CautionAmber
                            )
                        }
                        IconButton(onClick = onRetry) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Quote", tint = ElectricCyan)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    val numeric = LocalProtonNumericTypography.current
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "₹${"%.2f".format(q.price)}",
                            style = numeric.displayAmount,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${if (positive) "+" else ""}${"%.2f".format(q.changePercent)}%",
                            style = numeric.financialAmount,
                            color = if (positive) TerminalGreen else AlertCrimson
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onToggleChartStyle) {
                            Text(if (showCandlesticks) "Switch to Line" else "Switch to Candles")
                        }
                        AssistChip(
                            onClick = { onAddWatchlist(q.symbol, q.companyName, q.exchange) },
                            label = { Text("Watchlist +") }
                        )
                        IconButton(
                            onClick = {
                                onSaveEduNote(
                                    "${q.symbol} TA Snapshot",
                                    "Price ₹${"%.2f".format(q.price)}, RSI(14)=${q.indicators.rsi14?.let { "%.1f".format(it) } ?: "N/A"}, Support=${q.indicators.support1?.let { "%.2f".format(it) } ?: "N/A"}, Resistance=${q.indicators.resistance1?.let { "%.2f".format(it) } ?: "N/A"}. Educational snapshot only.",
                                    "TRADING"
                                )
                            }
                        ) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Offline Note", tint = ElectricCyan)
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    CandlestickAndOverlayChart(
                        candles = q.candles,
                        indicators = q.indicators,
                        showCandlesticks = showCandlesticks
                    )
                    Text(
                        "Legend: Cyan/Green/Red = Price & Vol • Blue = SMA-20 • Violet = EMA-9",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    Text("RSI (14) Sub-Chart (70 Overbought / 30 Oversold)", style = MaterialTheme.typography.labelSmall, color = CautionAmber)
                    RsiSubChart(rsiSeries = q.indicators.rsiSeries)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quantitative Technical Indicator Grid
            val ind = q.indicators
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Technical Indicators (OHLCV)", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                    Spacer(Modifier.height(8.dp))
                    IndicatorRow("RSI (14)", ind.rsi14?.let { "%.2f".format(it) } ?: "Insufficient candles")
                    IndicatorRow("MACD (12,26,9)", ind.macdLine?.let { "%.2f (Sig: ${"%.2f".format(ind.macdSignal ?: 0.0)})" } ?: "N/A")
                    IndicatorRow("EMA (9 / 21)", "${ind.ema9?.let { "%.2f".format(it) } ?: "N/A"} / ${ind.ema21?.let { "%.2f".format(it) } ?: "N/A"}")
                    IndicatorRow("SMA (20 / 50)", "${ind.sma20?.let { "%.2f".format(it) } ?: "N/A"} / ${ind.sma50?.let { "%.2f".format(it) } ?: "N/A"}")
                    IndicatorRow("ATR (14) Volatility", ind.atr14?.let { "₹${"%.2f".format(it)}" } ?: "N/A")
                    IndicatorRow("Volume vs 20D Avg", "${ind.latestVolume ?: 0} / ${ind.avgVolume20?.toLong() ?: 0}")
                    IndicatorRow("Pivot S1 / R1", "S1 ₹${ind.support1?.let { "%.2f".format(it) } ?: "N/A"} • R1 ₹${ind.resistance1?.let { "%.2f".format(it) } ?: "N/A"}")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Uncertainty Notice: Technical indicators reflect past price behavior only and cannot predict future market returns.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun IndicatorRow(name: String, value: String) {
    val mono = LocalProtonMonoTypography.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = mono.technicalId, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun PaperTradingTab(
    marketState: MarketUiState,
    paperCash: Double,
    positions: List<PaperPosition>,
    orders: List<PaperOrder>,
    qtyState: TextFieldState,
    feedback: String?,
    onBuy: () -> Unit,
    onSell: () -> Unit,
    onReset: () -> Unit
) {
    val activeQuote = (marketState as? MarketUiState.Loaded)?.quote
    val qtyDigitsFilter = remember { DigitsInputTransformation(maxLength = 6) }
    val numeric = LocalProtonNumericTypography.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CyberBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("Virtual Paper Trading", style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
                    Text("Virtual Cash: ₹${"%.2f".format(paperCash)}", style = numeric.financialAmount, color = TerminalGreen)
                }
                OutlinedButton(onClick = onReset) { Text("Reset ₹1L", style = MaterialTheme.typography.labelLarge) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (activeQuote != null) {
                    "Selected: ${activeQuote.symbol} @ ₹${"%.2f".format(activeQuote.price)}"
                } else {
                    "Load a live/delayed quote above before executing virtual paper orders."
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProtonOutlinedTextField(
                    state = qtyState,
                    inputTransformation = qtyDigitsFilter,
                    label = { Text("Qty") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    modifier = Modifier
                        .width(100.dp)
                        .testTag("paper_qty_input")
                )
                Button(
                    onClick = onBuy,
                    enabled = activeQuote != null,
                    colors = ButtonDefaults.buttonColors(containerColor = TerminalGreen, contentColor = VoidObsidian),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Virtual Buy", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = onSell,
                    enabled = activeQuote != null,
                    colors = ButtonDefaults.buttonColors(containerColor = AlertCrimson, contentColor = VoidObsidian),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Virtual Sell", style = MaterialTheme.typography.labelLarge)
                }
            }
            if (feedback != null) {
                Spacer(Modifier.height(6.dp))
                Text(feedback, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, CyberBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("Virtual Holdings (${positions.size})", style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
            if (positions.isEmpty()) {
                Text("No open paper positions yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                positions.forEach { pos ->
                    IndicatorRow("${pos.symbol} (${pos.quantity} sh)", "Avg ₹${"%.2f".format(pos.avgBuyPrice)}")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Recent Paper Orders (${orders.size})", style = MaterialTheme.typography.titleSmall, color = NeonViolet)
            orders.take(5).forEach { ord ->
                IndicatorRow("${ord.side} ${ord.quantity} ${ord.symbol}", "₹${"%.2f".format(ord.executionPrice)}")
            }
        }
    }
}

@Composable
private fun EducationalGlossaryTab(
    onSaveEduNote: (String, String, String) -> Unit
) {
    val lessons = listOf(
        "RSI (Relative Strength Index)" to "Momentum oscillator (0–100). Readings above 70 often indicate overbought conditions; below 30 often indicate oversold conditions. Always combine with trend context.",
        "MACD (12, 26, 9)" to "Measures the difference between 12-period and 26-period EMAs alongside a 9-period signal line. Crossovers highlight momentum shifts, though false signals happen in sideways markets.",
        "SMA vs EMA" to "SMA weights all candles equally; EMA gives higher weight to recent candles so it reacts faster to price changes.",
        "Support & Resistance" to "Support is a historical demand zone where declines paused; Resistance is a supply zone where rallies stalled. Neither guarantees a bounce.",
        "ATR Volatility & Volume" to "ATR measures average true trading range (volatility). High volume during breakouts confirms broader participation."
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lessons.forEach { (title, body) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, CyberBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, style = MaterialTheme.typography.titleMedium, color = ElectricCyan)
                        IconButton(onClick = { onSaveEduNote(title, body, "TRADING") }) {
                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Save Offline", tint = ElectricBlue)
                        }
                    }
                    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
