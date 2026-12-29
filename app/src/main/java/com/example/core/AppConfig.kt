package com.example.core

import com.example.data.model.AppLanguage
import com.example.data.model.CardDensity
import com.example.data.model.PairCatalog

/**
 * Single centralized configuration model (mirrors config.json from requirements).
 */
data class AppConfig(
    val language: String = AppLanguage.AR.code,
    val density: String = CardDensity.COMFORTABLE.id,
    val enabledPairs: List<String> = PairCatalog.DEFAULT_FOREX.map { it.code },
    val enableCryptoViaBinance: Boolean = true,
    val autoRefreshEnabled: Boolean = true,
    val ultraStrictFilter: Boolean = false,
    val dismissedPlanIds: Set<String> = emptySet(),
    val githubRepo: String = "ajaybyzaher11-cloud/Money",
    val githubToken: String = "",
    val accountBalance: Double = 1000.0,
    val riskPercent: Double = 1.0,
    val dailyLossLimitPercent: Double = 3.0,
    val fixedTimePayoutPercent: Double = 85.0,
    val weightTrend: Int = 30,
    val weightMomentum: Int = 20,
    val weightStructure: Int = 25,
    val weightStrength: Int = 15,
    val weightSession: Int = 10,
    val setupThreshold: Int = 70,
    val watchThreshold: Int = 55,
    val fixedTimeScoreThreshold: Int = 75,
    val fixedTimeMinAdx: Double = 22.0,
    val expiryCandlesN: Int = 8,
    val assumedSpreads: Map<String, Double> = PairCatalog.ALL.associate { it.code to it.defaultSpreadPrice }
) {
    fun getLanguageEnum(): AppLanguage =
        if (language == AppLanguage.EN.code) AppLanguage.EN else AppLanguage.AR

    fun getDensityEnum(): CardDensity =
        if (density == CardDensity.COMPACT.id) CardDensity.COMPACT else CardDensity.COMFORTABLE

    fun spreadFor(pairCode: String): Double =
        assumedSpreads[pairCode] ?: PairCatalog.byCode(pairCode).defaultSpreadPrice

    fun activePairs() = PairCatalog.ALL.filter { pair ->
        pair.code in enabledPairs && (!pair.isCrypto || enableCryptoViaBinance)
    }

    fun breakEvenWinRatePct(): Double {
        val payoutDecimal = (fixedTimePayoutPercent / 100.0).coerceAtLeast(0.01)
        return (1.0 / (1.0 + payoutDecimal)) * 100.0
    }
}
