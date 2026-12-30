package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.HistoryEdu
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.AppContainer
import com.example.core.stringsFor
import com.example.data.model.AppLanguage
import com.example.ui.AppTab
import com.example.ui.MoneyViewModel
import com.example.ui.components.TopTerminalBar
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.JournalStatsScreen
import com.example.ui.screens.SniperScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.MoneyTheme
import com.example.ui.theme.TerminalAccentGold
import com.example.ui.theme.TerminalBg
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalSurface
import com.example.ui.theme.TerminalTextMuted
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = AppContainer.getInstance(applicationContext)
        setContent {
            val viewModel: MoneyViewModel = viewModel(factory = MoneyViewModel.Factory(container))
            MoneyAppRoot(viewModel = viewModel)
        }
    }
}

@Composable
private fun MoneyAppRoot(viewModel: MoneyViewModel) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val candles by viewModel.chartCandles.collectAsStateWithLifecycle()
    val snapshot by viewModel.chartSnapshot.collectAsStateWithLifecycle()
    val higherTfTrend by viewModel.higherTfTrendForChart.collectAsStateWithLifecycle()
    val plans by viewModel.plansWithValidation.collectAsStateWithLifecycle()
    val tradeQueue by viewModel.tradeQueue.collectAsStateWithLifecycle()
    val fixedSignals by viewModel.fixedSignalsWithValidation.collectAsStateWithLifecycle()
    val fixedTimeQueue by viewModel.fixedTimeQueue.collectAsStateWithLifecycle()
    val healthList by viewModel.healthList.collectAsStateWithLifecycle()
    val journalEntries by viewModel.journalEntries.collectAsStateWithLifecycle()
    val journalStats by viewModel.journalStats.collectAsStateWithLifecycle()
    val liveTrack by viewModel.liveTrackRecord.collectAsStateWithLifecycle()
    val backtestData by viewModel.backtestData.collectAsStateWithLifecycle()

    val language = config.getLanguageEnum()
    val isArabic = language == AppLanguage.AR
    val strings = remember(language) { stringsFor(language) }
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Zero-permission SAF JSON Export
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportJournalJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    viewModel.showToast(strings.exportSuccess)
                }
            }
        }
    }

    // Zero-permission SAF JSON Import
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val raw = runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }.getOrNull()
                if (raw.isNullOrBlank()) {
                    viewModel.showToast(strings.importFailed)
                } else {
                    viewModel.importJournalJson(raw)
                        .onSuccess { count -> viewModel.showToast(strings.importSuccess(count)) }
                        .onFailure { viewModel.showToast(strings.importFailed) }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Handle back button to return to primary Chart tab from secondary tabs
    BackHandler(enabled = uiState.activeTab != AppTab.CHART) {
        viewModel.selectTab(AppTab.CHART)
    }

    MoneyTheme(isArabic = isArabic) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TerminalBg),
                containerColor = TerminalBg,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                topBar = {
                    TopTerminalBar(
                        strings = strings,
                        cairoNowSec = uiState.cairoNowSec,
                        isRefreshing = uiState.isRefreshing,
                        isLiveAutoSync = config.autoRefreshEnabled && uiState.isLiveAutoSyncActive,
                        hasUpdateAvailable = uiState.updateInfo?.isUpdateAvailable == true,
                        onUpdateClick = { viewModel.selectTab(AppTab.TOOLS) },
                        onToggleLanguage = viewModel::toggleLanguage,
                        onRefresh = viewModel::refreshAll,
                        modifier = Modifier.statusBarsPadding()
                    )
                },
                bottomBar = {
                    Column(modifier = Modifier.background(TerminalSurface)) {
                        HorizontalDivider(color = TerminalBorder, thickness = 1.dp)
                        NavigationBar(
                            containerColor = TerminalSurface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            val items = listOf(
                                Triple(AppTab.CHART, strings.tabChart, Icons.Filled.CandlestickChart to Icons.Outlined.CandlestickChart),
                                Triple(AppTab.SNIPER, strings.tabSniper, Icons.Filled.Radar to Icons.Outlined.Radar),
                                Triple(AppTab.JOURNAL, strings.tabJournal, Icons.Filled.HistoryEdu to Icons.Outlined.HistoryEdu),
                                Triple(AppTab.TOOLS, strings.tabTools, Icons.Filled.Build to Icons.Outlined.Build)
                            )
                            items.forEach { (tab, label, icons) ->
                                val selected = uiState.activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) icons.first else icons.second,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = TerminalAccentGold,
                                        selectedTextColor = TerminalAccentGold,
                                        unselectedIconColor = TerminalTextMuted,
                                        unselectedTextColor = TerminalTextMuted,
                                        indicatorColor = GoldContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Crossfade(
                    targetState = uiState.activeTab,
                    animationSpec = tween(durationMillis = 180),
                    label = "screenTransition",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) { tab ->
                    when (tab) {
                        AppTab.CHART -> ChartScreen(
                            uiState = uiState,
                            config = config,
                            strings = strings,
                            candles = candles,
                            snapshot = snapshot,
                            higherTfTrend = higherTfTrend,
                            plans = plans,
                            healthList = healthList,
                            onSelectPair = viewModel::selectPair,
                            onSelectPlanType = viewModel::selectPlanType,
                            onSelectChartTf = viewModel::selectChartTimeframe,
                            onLogPlan = { plan -> viewModel.logTradeFromForexPlan(plan, strings.loggedFromPlan) },
                            onRetry = viewModel::refreshAll,
                            nextQueuedPlan = tradeQueue.firstOrNull(),
                            queueRemainingCount = tradeQueue.size,
                            onOpenQueue = { viewModel.selectTab(AppTab.SNIPER) }
                        )

                        AppTab.SNIPER -> SniperScreen(
                            uiState = uiState,
                            config = config,
                            strings = strings,
                            plans = plans,
                            tradeQueue = tradeQueue,
                            fixedSignals = fixedSignals,
                            fixedTimeQueue = fixedTimeQueue,
                            onOpenPlan = viewModel::openPlanOnChart,
                            onMarkQueueTaken = { plan -> viewModel.markQueueTradeTaken(plan, strings.loggedFromPlan) },
                            onMarkFixedQueueTaken = { sig -> viewModel.markFixedQueueTaken(sig, strings.loggedFromPlan) },
                            onSkipQueueTrade = viewModel::skipQueueTrade,
                            onResetQueue = viewModel::resetDismissedQueue,
                            onToggleUltraStrict = viewModel::toggleUltraStrict,
                            onLogFixedSignal = { signal -> viewModel.logTradeFromFixedSignal(signal, strings.loggedFromPlan) },
                            onRetry = viewModel::refreshAll
                        )

                        AppTab.JOURNAL -> JournalStatsScreen(
                            uiState = uiState,
                            config = config,
                            strings = strings,
                            entries = journalEntries,
                            journalStats = journalStats,
                            liveTrack = liveTrack,
                            forexBacktestMap = backtestData.first,
                            fixedBacktestMap = backtestData.second,
                            onAddManualTrade = viewModel::addManualJournalEntry,
                            onSetResult = { entry, res -> viewModel.setJournalResult(entry, res) },
                            onDeleteEntry = viewModel::deleteJournalEntry,
                            onRunBacktest = viewModel::runBacktestNow,
                            onExportJson = { exportLauncher.launch("money_journal_backup.json") },
                            onImportJson = { importLauncher.launch(arrayOf("application/json", "text/*")) }
                        )

                        AppTab.TOOLS -> ToolsScreen(
                            uiState = uiState,
                            config = config,
                            strings = strings,
                            journalStats = journalStats,
                            healthList = healthList,
                            onUpdateConfig = viewModel::updateConfig,
                            onToggleLanguage = viewModel::toggleLanguage,
                            onSetDensity = viewModel::setDensity,
                            onTogglePair = viewModel::togglePairEnabled,
                            onToggleCrypto = viewModel::toggleCrypto,
                            onToggleAutoRefresh = viewModel::toggleAutoRefresh,
                            onToggleUltraStrict = viewModel::toggleUltraStrict,
                            onEnableAllPairs = viewModel::enableAllPairs,
                            onCheckUpdate = {
                                viewModel.checkForAppUpdate(
                                    noUpdateMsg = if (isArabic) "أنت تستخدم أحدث إصدار حالياً" else "You are on the latest version",
                                    errorPrefix = if (isArabic) "تعذر التحقق من التحديثات" else "Update check failed"
                                )
                            },
                            onDownloadInstall = {
                                viewModel.downloadAndInstallUpdate(
                                    failedMsg = if (isArabic) "تعذر تحميل التحديث" else "Update download failed"
                                )
                            },
                            onOpenReleasePage = viewModel::openReleasePage
                        )
                    }
                }
            }
        }
    }
}
