package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.AppConfig
import com.example.core.AppContainer
import com.example.core.TimeUtils
import com.example.core.UpdateCheckResult
import com.example.core.UpdateInfo
import com.example.data.model.AppLanguage
import com.example.data.model.Candle
import com.example.data.model.CardDensity
import com.example.data.model.Direction
import com.example.data.model.FixedExpiry
import com.example.data.model.FixedTimeBacktestStats
import com.example.data.model.FixedTimeSignal
import com.example.data.model.ForexBacktestStats
import com.example.data.model.IndicatorSnapshot
import com.example.data.model.JournalEntry
import com.example.data.model.JournalResult
import com.example.data.model.PairCatalog
import com.example.data.model.PlanStatus
import com.example.data.model.PlanType
import com.example.data.model.ProviderHealth
import com.example.data.model.Timeframe
import com.example.data.model.TradeMode
import com.example.data.model.TradePlan
import com.example.data.model.TrendBias
import com.example.domain.AnalysisEngine
import com.example.domain.Indicators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab(val route: String) {
    CHART("chart"),
    SNIPER("sniper"),
    JOURNAL("journal"),
    TOOLS("tools")
}

data class JournalSummaryStats(
    val totalClosed: Int = 0,
    val wins: Int = 0,
    val losses: Int = 0,
    val breakEven: Int = 0,
    val winRatePct: Double = 0.0,
    val avgR: Double = 0.0,
    val expectancyR: Double = 0.0,
    val todayPnlAmount: Double = 0.0,
    val fixedClosed: Int = 0,
    val fixedWins: Int = 0,
    val fixedWinRatePct: Double = 0.0,
    val equityCurveR: List<Double> = emptyList()
)

data class LiveTrackRecordStats(
    val closedCount: Int = 0,
    val winCount: Int = 0,
    val stoppedCount: Int = 0,
    val winRatePct: Double = 0.0
)

data class MoneyUiState(
    val activeTab: AppTab = AppTab.CHART,
    val selectedPairCode: String = "EURUSD",
    val selectedPlanType: PlanType = PlanType.SCALP,
    val selectedChartTf: Timeframe = Timeframe.M15,
    val isRefreshing: Boolean = false,
    val isRunningBacktest: Boolean = false,
    val isOffline: Boolean = false,
    val hasProviderErrors: Boolean = false,
    val cairoNowSec: Long = TimeUtils.nowUtcSec(),
    val lastSyncedUtcSec: Long = 0L,
    val prefillStopDistanceForCalc: Double? = null,
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgress: Int = 0,
    val updateInfo: UpdateInfo? = null,
    val updateError: String? = null,
    val isLiveAutoSyncActive: Boolean = false,
    val lastLiveTickUtcSec: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class MoneyViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val configRepo = container.configRepository
    private val marketRepo = container.marketRepository
    private val journalRepo = container.journalRepository

    val config: StateFlow<AppConfig> = configRepo.config

    private val _uiState = MutableStateFlow(MoneyUiState())
    val uiState: StateFlow<MoneyUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>()
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val plans: StateFlow<List<TradePlan>> = marketRepo.plans
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fixedSignals: StateFlow<List<FixedTimeSignal>> = marketRepo.fixedSignals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val healthList: StateFlow<List<ProviderHealth>> = marketRepo.health
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val journalEntries: StateFlow<List<JournalEntry>> = journalRepo.entries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backtestData: StateFlow<Pair<Map<String, ForexBacktestStats>, Map<String, FixedTimeBacktestStats>>> =
        marketRepo.observeBacktestCache()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap<String, ForexBacktestStats>() to emptyMap())

    val chartCandles: StateFlow<List<Candle>> = _uiState
        .map { it.selectedPairCode to it.selectedChartTf }
        .flatMapLatest { (pair, tf) -> marketRepo.observeCandles(pair, tf) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val chartSnapshot: StateFlow<IndicatorSnapshot?> = chartCandles
        .map { if (it.size >= 20) Indicators.snapshot(it) else null }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val higherTfTrendForChart: StateFlow<TrendBias> = _uiState
        .map { it.selectedPairCode to it.selectedPlanType.higherTf }
        .flatMapLatest { (pair, htf) -> marketRepo.observeCandles(pair, htf) }
        .map { candles ->
            val lastTime = candles.lastOrNull()?.timeUtcSec ?: TimeUtils.nowUtcSec()
            AnalysisEngine.computeHigherTfTrend(candles, lastTime)
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TrendBias.NEUTRAL)

    val journalStats: StateFlow<JournalSummaryStats> = journalEntries
        .map { entries -> computeJournalStats(entries) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), JournalSummaryStats())

    val liveTrackRecord: StateFlow<LiveTrackRecordStats> = plans
        .map { all ->
            val closed = all.filter {
                it.status == PlanStatus.TP1_HIT ||
                    it.status == PlanStatus.TP2_HIT ||
                    it.status == PlanStatus.STOPPED
            }
            val wins = closed.count { it.status == PlanStatus.TP1_HIT || it.status == PlanStatus.TP2_HIT }
            val stops = closed.count { it.status == PlanStatus.STOPPED }
            val wr = if (closed.isNotEmpty()) wins.toDouble() / closed.size * 100.0 else 0.0
            LiveTrackRecordStats(closed.size, wins, stops, wr)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LiveTrackRecordStats())

    // Decorate plans with honest Not-Validated flags derived from real BacktestEngine output
    val plansWithValidation: StateFlow<List<TradePlan>> = combine(plans, backtestData) { list, (fxMap, _) ->
        val invalidModes = fxMap.filter { it.value.isNotValidated }.keys
        list.map { p -> p.copy(isNotValidated = p.planType.id in invalidModes) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fixedSignalsWithValidation: StateFlow<List<FixedTimeSignal>> =
        combine(fixedSignals, backtestData) { list, (_, ftMap) ->
            val invalid = ftMap.filter { it.value.isNotValidated }.keys
            list.map { s -> s.copy(isNotValidated = s.expiry.id in invalid) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val tradeQueue: StateFlow<List<TradePlan>> = combine(plansWithValidation, config) { list, cfg ->
        val latestPerPairType = list
            .groupBy { it.pairCode to it.planType }
            .values
            .mapNotNull { group -> group.maxByOrNull { it.candleTimeUtcSec } }

        latestPerPairType
            .filter { p ->
                val isFinished = p.status == PlanStatus.TP1_HIT ||
                    p.status == PlanStatus.TP2_HIT ||
                    p.status == PlanStatus.STOPPED ||
                    p.status == PlanStatus.EXPIRED
                p.tier != com.example.data.model.SetupTier.NO_SETUP &&
                    !isFinished &&
                    p.id !in cfg.dismissedPlanIds &&
                    (!cfg.ultraStrictFilter || AnalysisEngine.passesUltraStrictFilter(p))
            }
            .sortedWith(
                compareBy<TradePlan> { it.isNotValidated }
                    .thenBy { if (it.tier == com.example.data.model.SetupTier.SETUP) 0 else 1 }
                    .thenByDescending { it.score }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fixedTimeQueue: StateFlow<List<FixedTimeSignal>> = combine(fixedSignalsWithValidation, config, _uiState) { list, cfg, state ->
        list
            .filter { s ->
                s.id !in cfg.dismissedPlanIds && s.validUntilUtcSec > state.cairoNowSec
            }
            .sortedWith(
                compareBy<FixedTimeSignal> { it.isNotValidated }
                    .thenByDescending { it.score }
            )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            marketRepo.lastSuccessfulSync.collect { ts ->
                if (ts != null && ts > 0L) {
                    _uiState.value = _uiState.value.copy(lastSyncedUtcSec = ts)
                }
            }
        }
        // Keep Cairo clock ticking cleanly every 20 seconds
        viewModelScope.launch {
            while (true) {
                _uiState.value = _uiState.value.copy(cairoNowSec = TimeUtils.nowUtcSec())
                delay(20_000L)
            }
        }
        // Continuous automatic live chart refresh while online and enabled
        viewModelScope.launch {
            delay(2_500L)
            while (true) {
                val cfg = config.value
                val state = _uiState.value
                val pair = PairCatalog.byCode(state.selectedPairCode)
                val tf = state.selectedChartTf
                val cadenceMs = if (tf == Timeframe.S1 && pair.isCrypto) 3_000L else 5_000L
                val canAutoSync = cfg.autoRefreshEnabled && container.isOnline() &&
                    !(tf.cryptoOnly && !pair.isCrypto)
                if (canAutoSync) {
                    try {
                        val nowSec = TimeUtils.nowUtcSec()
                        val ok = marketRepo.syncSinglePairTimeframe(pair, tf, cfg.expiryCandlesN)
                        _uiState.value = _uiState.value.copy(
                            isLiveAutoSyncActive = ok,
                            isOffline = false,
                            cairoNowSec = nowSec,
                            lastLiveTickUtcSec = if (ok) nowSec else _uiState.value.lastLiveTickUtcSec
                        )
                    } catch (_: Exception) {
                        _uiState.value = _uiState.value.copy(isLiveAutoSyncActive = false)
                    }
                } else {
                    _uiState.value = _uiState.value.copy(isLiveAutoSyncActive = false)
                }
                delay(cadenceMs)
            }
        }
        // Automatic initial fetch of live keyless market data
        refreshAll()
        // Quietly check for a newer GitHub Release so the header Update badge lights up automatically
        viewModelScope.launch {
            delay(3_000L)
            val cfg = config.value
            if (container.isOnline() && cfg.githubRepo.isNotBlank()) {
                when (val res = container.appUpdater.checkForUpdate(
                    repo = cfg.githubRepo,
                    token = cfg.githubToken,
                    isArabic = cfg.getLanguageEnum() == AppLanguage.AR
                )) {
                    is UpdateCheckResult.Success -> {
                        if (res.info.isUpdateAvailable) {
                            _uiState.value = _uiState.value.copy(updateInfo = res.info)
                        }
                    }
                    is UpdateCheckResult.Error -> Unit
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.value = _uiState.value.copy(activeTab = tab)
    }

    fun selectPair(pairCode: String) {
        val pair = PairCatalog.byCode(pairCode)
        val currentTf = _uiState.value.selectedChartTf
        val safeTf = if (currentTf.cryptoOnly && !pair.isCrypto) Timeframe.M1 else currentTf
        _uiState.value = _uiState.value.copy(
            selectedPairCode = pairCode,
            selectedChartTf = safeTf
        )
        fetchActiveChartNow(pair, safeTf)
    }

    fun selectPlanType(type: PlanType) {
        _uiState.value = _uiState.value.copy(
            selectedPlanType = type,
            selectedChartTf = type.tradeTf
        )
    }

    fun selectChartTimeframe(tf: Timeframe) {
        val pair = PairCatalog.byCode(_uiState.value.selectedPairCode)
        val safeTf = if (tf.cryptoOnly && !pair.isCrypto) Timeframe.M1 else tf
        _uiState.value = _uiState.value.copy(selectedChartTf = safeTf)
        fetchActiveChartNow(pair, safeTf)
    }

    private fun fetchActiveChartNow(pair: com.example.data.model.MarketPair, tf: Timeframe) {
        viewModelScope.launch {
            if (!container.isOnline()) return@launch
            try {
                val ok = marketRepo.syncSinglePairTimeframe(pair, tf)
                if (ok) {
                    _uiState.value = _uiState.value.copy(
                        isLiveAutoSyncActive = config.value.autoRefreshEnabled,
                        cairoNowSec = TimeUtils.nowUtcSec()
                    )
                }
            } catch (_: Exception) {
                // Keep cached chart data safely
            }
        }
    }

    fun openPlanOnChart(plan: TradePlan) {
        val stopDist = kotlin.math.abs(plan.entry - plan.stop)
        _uiState.value = _uiState.value.copy(
            activeTab = AppTab.CHART,
            selectedPairCode = plan.pairCode,
            selectedPlanType = plan.planType,
            selectedChartTf = plan.timeframe,
            prefillStopDistanceForCalc = stopDist
        )
    }

    fun toggleLanguage() {
        configRepo.update { cfg ->
            val next = if (cfg.getLanguageEnum() == AppLanguage.AR) AppLanguage.EN.code else AppLanguage.AR.code
            cfg.copy(language = next)
        }
    }

    fun updateConfig(transform: (AppConfig) -> AppConfig) {
        configRepo.update(transform)
    }

    fun setDensity(density: CardDensity) {
        configRepo.update { it.copy(density = density.id) }
    }

    fun togglePairEnabled(pairCode: String) {
        configRepo.update { cfg ->
            val current = cfg.enabledPairs.toMutableList()
            if (pairCode in current) {
                if (current.size > 1) current.remove(pairCode)
            } else {
                current.add(pairCode)
            }
            val safeSelected = if (_uiState.value.selectedPairCode in current) {
                _uiState.value.selectedPairCode
            } else {
                current.firstOrNull() ?: "EURUSD"
            }
            _uiState.value = _uiState.value.copy(selectedPairCode = safeSelected)
            cfg.copy(enabledPairs = current)
        }
    }

    fun toggleCrypto(enabled: Boolean) {
        configRepo.update { cfg ->
            val nextPairs = cfg.enabledPairs.toMutableList()
            if (enabled) {
                PairCatalog.OPTIONAL_CRYPTO.forEach { if (it.code !in nextPairs) nextPairs.add(it.code) }
            }
            cfg.copy(enableCryptoViaBinance = enabled, enabledPairs = nextPairs)
        }
        if (enabled) refreshAll()
    }

    fun toggleAutoRefresh(enabled: Boolean) {
        configRepo.update { it.copy(autoRefreshEnabled = enabled) }
        if (!enabled) {
            _uiState.value = _uiState.value.copy(isLiveAutoSyncActive = false)
        }
    }

    fun toggleUltraStrict(enabled: Boolean) {
        configRepo.update { it.copy(ultraStrictFilter = enabled) }
    }

    fun enableAllPairs() {
        configRepo.update { cfg ->
            cfg.copy(
                enableCryptoViaBinance = true,
                enabledPairs = PairCatalog.ALL.map { it.code }
            )
        }
        refreshAll()
    }

    fun markQueueTradeTaken(plan: TradePlan, message: String) {
        logTradeFromForexPlan(plan, message)
        configRepo.update { cfg ->
            cfg.copy(dismissedPlanIds = cfg.dismissedPlanIds + plan.id)
        }
    }

    fun markFixedQueueTaken(signal: FixedTimeSignal, message: String) {
        logTradeFromFixedSignal(signal, message)
        configRepo.update { cfg ->
            cfg.copy(dismissedPlanIds = cfg.dismissedPlanIds + signal.id)
        }
    }

    fun skipQueueTrade(planId: String) {
        configRepo.update { cfg ->
            cfg.copy(dismissedPlanIds = cfg.dismissedPlanIds + planId)
        }
    }

    fun resetDismissedQueue() {
        configRepo.update { cfg ->
            cfg.copy(dismissedPlanIds = emptySet())
        }
    }

    fun checkForAppUpdate(
        noUpdateMsg: String,
        errorPrefix: String
    ) {
        if (_uiState.value.isCheckingUpdate) return
        val cfg = config.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCheckingUpdate = true, updateError = null)
            when (val res = container.appUpdater.checkForUpdate(
                repo = cfg.githubRepo,
                token = cfg.githubToken,
                isArabic = cfg.getLanguageEnum() == AppLanguage.AR
            )) {
                is UpdateCheckResult.Success -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        updateInfo = res.info,
                        updateError = null
                    )
                    if (!res.info.isUpdateAvailable) {
                        _snackbarEvents.emit(noUpdateMsg)
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.value = _uiState.value.copy(
                        isCheckingUpdate = false,
                        updateInfo = null,
                        updateError = "$errorPrefix: ${res.message}"
                    )
                }
            }
        }
    }

    fun downloadAndInstallUpdate(failedMsg: String) {
        val info = _uiState.value.updateInfo ?: return
        val url = info.downloadUrl
        if (url.isNullOrBlank()) {
            openReleasePage()
            return
        }
        if (_uiState.value.isDownloadingUpdate) return
        val cfg = config.value
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isDownloadingUpdate = true,
                downloadProgress = 0,
                updateError = null
            )
            val result = container.appUpdater.downloadAndInstallApk(
                downloadUrl = url,
                token = cfg.githubToken,
                onProgress = { pct ->
                    _uiState.value = _uiState.value.copy(downloadProgress = pct)
                }
            )
            result.onSuccess {
                _uiState.value = _uiState.value.copy(isDownloadingUpdate = false, downloadProgress = 100)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isDownloadingUpdate = false,
                    updateError = "$failedMsg: ${err.message ?: ""}"
                )
            }
        }
    }

    fun openReleasePage() {
        val cfg = config.value
        val fallback = "https://github.com/${cfg.githubRepo.trim().trim('/')}/releases"
        val url = _uiState.value.updateInfo?.releasePageUrl ?: fallback
        runCatching { container.appUpdater.openUrlInBrowser(url) }
    }

    fun refreshAll() {
        if (_uiState.value.isRefreshing) return
        viewModelScope.launch {
            val online = container.isOnline()
            _uiState.value = _uiState.value.copy(isRefreshing = true, isOffline = !online)
            try {
                val outcome = marketRepo.syncAll(config.value, online)
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    isOffline = outcome.isOffline,
                    hasProviderErrors = !outcome.isOffline && outcome.failedCount > 0 && outcome.succeededCount == 0,
                    cairoNowSec = TimeUtils.nowUtcSec()
                )
            } catch (_: Exception) {
                _uiState.value = _uiState.value.copy(
                    isRefreshing = false,
                    hasProviderErrors = true,
                    cairoNowSec = TimeUtils.nowUtcSec()
                )
            }
        }
    }

    fun runBacktestNow() {
        if (_uiState.value.isRunningBacktest) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRunningBacktest = true)
            try {
                marketRepo.runAndPersistBacktest(config.value)
            } catch (_: Exception) {
                // Keep previous cached stats cleanly on failure
            } finally {
                _uiState.value = _uiState.value.copy(isRunningBacktest = false)
            }
        }
    }

    fun logTradeFromForexPlan(plan: TradePlan, message: String) {
        val cfg = config.value
        val riskAmt = cfg.accountBalance * (cfg.riskPercent / 100.0)
        viewModelScope.launch {
            journalRepo.addEntry(
                JournalEntry(
                    planId = plan.id,
                    pairCode = plan.pairCode,
                    mode = TradeMode.FOREX,
                    planTypeOrExpiry = plan.planType.id,
                    direction = plan.direction,
                    entryPrice = plan.entry,
                    stopPrice = plan.stop,
                    targetPrice = plan.target1,
                    riskAmount = riskAmt,
                    result = JournalResult.PENDING,
                    rResult = null,
                    payoutPct = null,
                    pnlAmount = 0.0,
                    openedAtUtcSec = TimeUtils.nowUtcSec(),
                    closedAtUtcSec = null,
                    note = ""
                )
            )
            _uiState.value = _uiState.value.copy(
                prefillStopDistanceForCalc = kotlin.math.abs(plan.entry - plan.stop)
            )
            _snackbarEvents.emit(message)
        }
    }

    fun logTradeFromFixedSignal(signal: FixedTimeSignal, message: String) {
        val cfg = config.value
        val riskAmt = cfg.accountBalance * (cfg.riskPercent / 100.0)
        viewModelScope.launch {
            journalRepo.addEntry(
                JournalEntry(
                    planId = signal.id,
                    pairCode = signal.pairCode,
                    mode = TradeMode.FIXED_TIME,
                    planTypeOrExpiry = signal.expiry.id,
                    direction = signal.direction,
                    entryPrice = signal.entryRefPrice,
                    stopPrice = null,
                    targetPrice = null,
                    riskAmount = riskAmt,
                    result = JournalResult.PENDING,
                    rResult = null,
                    payoutPct = cfg.fixedTimePayoutPercent,
                    pnlAmount = 0.0,
                    openedAtUtcSec = TimeUtils.nowUtcSec(),
                    closedAtUtcSec = null,
                    note = ""
                )
            )
            _snackbarEvents.emit(message)
        }
    }

    fun addManualJournalEntry(
        pairCode: String,
        mode: TradeMode,
        planTypeOrExpiry: String,
        direction: Direction,
        entryPrice: Double,
        stopPrice: Double?,
        targetPrice: Double?,
        riskAmount: Double,
        note: String
    ) {
        val cfg = config.value
        viewModelScope.launch {
            journalRepo.addEntry(
                JournalEntry(
                    planId = null,
                    pairCode = pairCode,
                    mode = mode,
                    planTypeOrExpiry = planTypeOrExpiry,
                    direction = direction,
                    entryPrice = entryPrice,
                    stopPrice = stopPrice,
                    targetPrice = targetPrice,
                    riskAmount = riskAmount,
                    result = JournalResult.PENDING,
                    rResult = null,
                    payoutPct = if (mode == TradeMode.FIXED_TIME) cfg.fixedTimePayoutPercent else null,
                    pnlAmount = 0.0,
                    openedAtUtcSec = TimeUtils.nowUtcSec(),
                    closedAtUtcSec = null,
                    note = note
                )
            )
        }
    }

    fun setJournalResult(
        entry: JournalEntry,
        result: JournalResult,
        actualEntry: Double = entry.entryPrice,
        note: String = entry.note
    ) {
        viewModelScope.launch {
            journalRepo.updateResult(
                entry = entry,
                newResult = result,
                actualEntryPrice = actualEntry,
                note = note,
                payoutPct = entry.payoutPct ?: config.value.fixedTimePayoutPercent
            )
        }
    }

    fun deleteJournalEntry(id: Long) {
        viewModelScope.launch { journalRepo.deleteEntry(id) }
    }

    suspend fun exportJournalJson(): String = journalRepo.exportToJson()

    suspend fun importJournalJson(raw: String): Result<Int> = runCatching {
        journalRepo.importFromJson(raw)
    }

    fun showToast(msg: String) {
        viewModelScope.launch { _snackbarEvents.emit(msg) }
    }

    private fun computeJournalStats(entries: List<JournalEntry>): JournalSummaryStats {
        val closed = entries.filter { it.result != JournalResult.PENDING }.sortedBy { it.closedAtUtcSec ?: it.openedAtUtcSec }
        val todayStart = TimeUtils.startOfTodayCairoUtcSec()
        val todayPnl = closed
            .filter { (it.closedAtUtcSec ?: it.openedAtUtcSec) >= todayStart }
            .sumOf { it.pnlAmount }

        val wins = closed.count { it.result == JournalResult.WIN }
        val losses = closed.count { it.result == JournalResult.LOSS }
        val be = closed.count { it.result == JournalResult.BREAK_EVEN }
        val wr = if (closed.isNotEmpty()) wins.toDouble() / closed.size * 100.0 else 0.0
        val rValues = closed.mapNotNull { it.rResult }
        val avgR = if (rValues.isNotEmpty()) rValues.average() else 0.0

        val curve = mutableListOf<Double>()
        var acc = 0.0
        if (rValues.isNotEmpty()) curve.add(0.0)
        for (r in rValues) {
            acc += r
            curve.add(acc)
        }

        val fixedClosed = closed.filter { it.mode == TradeMode.FIXED_TIME }
        val fixedWins = fixedClosed.count { it.result == JournalResult.WIN }
        val fixedWr = if (fixedClosed.isNotEmpty()) fixedWins.toDouble() / fixedClosed.size * 100.0 else 0.0

        return JournalSummaryStats(
            totalClosed = closed.size,
            wins = wins,
            losses = losses,
            breakEven = be,
            winRatePct = wr,
            avgR = avgR,
            expectancyR = avgR,
            todayPnlAmount = todayPnl,
            fixedClosed = fixedClosed.size,
            fixedWins = fixedWins,
            fixedWinRatePct = fixedWr,
            equityCurveR = curve
        )
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MoneyViewModel(container) as T
        }
    }
}
