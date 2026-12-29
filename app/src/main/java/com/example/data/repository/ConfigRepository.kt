package com.example.data.repository

import android.content.Context
import com.example.core.AppConfig
import com.example.data.model.AppLanguage
import com.example.data.model.CardDensity
import com.example.data.model.PairCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class ConfigRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(loadFromPrefs())
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    fun update(transform: (AppConfig) -> AppConfig) {
        val next = transform(_config.value)
        _config.value = next
        saveToPrefs(next)
    }

    private fun loadFromPrefs(): AppConfig {
        val raw = prefs.getString(KEY_CONFIG_JSON, null) ?: return AppConfig()
        return try {
            val obj = JSONObject(raw)
            val enabledArr = obj.optJSONArray("enabledPairs")
            val enabled = if (enabledArr != null && enabledArr.length() > 0) {
                List(enabledArr.length()) { enabledArr.optString(it) }.filter { it.isNotBlank() }
            } else {
                PairCatalog.DEFAULT_FOREX.map { it.code }
            }
            val dismissedArr = obj.optJSONArray("dismissedPlanIds")
            val dismissed = if (dismissedArr != null) {
                (0 until dismissedArr.length()).mapNotNull { dismissedArr.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
            } else {
                emptySet()
            }
            val spreadsObj = obj.optJSONObject("assumedSpreads")
            val spreads = PairCatalog.ALL.associate { pair ->
                val v = spreadsObj?.optDouble(pair.code, pair.defaultSpreadPrice) ?: pair.defaultSpreadPrice
                pair.code to if (v.isFinite() && v >= 0.0) v else pair.defaultSpreadPrice
            }
            AppConfig(
                language = obj.optString("language", AppLanguage.AR.code),
                density = obj.optString("density", CardDensity.COMFORTABLE.id),
                enabledPairs = enabled,
                enableCryptoViaBinance = obj.optBoolean("enableCryptoViaBinance", true),
                autoRefreshEnabled = obj.optBoolean("autoRefreshEnabled", true),
                ultraStrictFilter = obj.optBoolean("ultraStrictFilter", false),
                dismissedPlanIds = dismissed,
                githubRepo = obj.optString("githubRepo", "ajaybyzaher11-cloud/Money"),
                githubToken = obj.optString("githubToken", ""),
                accountBalance = obj.optDouble("accountBalance", 1000.0).coerceAtLeast(1.0),
                riskPercent = obj.optDouble("riskPercent", 1.0).coerceIn(0.1, 20.0),
                dailyLossLimitPercent = obj.optDouble("dailyLossLimitPercent", 3.0).coerceIn(0.5, 50.0),
                fixedTimePayoutPercent = obj.optDouble("fixedTimePayoutPercent", 85.0).coerceIn(50.0, 100.0),
                assumedSpreads = spreads
            )
        } catch (_: Exception) {
            AppConfig()
        }
    }

    private fun saveToPrefs(cfg: AppConfig) {
        val obj = JSONObject().apply {
            put("language", cfg.language)
            put("density", cfg.density)
            put("enabledPairs", JSONArray(cfg.enabledPairs))
            put("enableCryptoViaBinance", cfg.enableCryptoViaBinance)
            put("autoRefreshEnabled", cfg.autoRefreshEnabled)
            put("ultraStrictFilter", cfg.ultraStrictFilter)
            put("dismissedPlanIds", JSONArray(cfg.dismissedPlanIds.toList().takeLast(200)))
            put("githubRepo", cfg.githubRepo)
            put("githubToken", cfg.githubToken)
            put("accountBalance", cfg.accountBalance)
            put("riskPercent", cfg.riskPercent)
            put("dailyLossLimitPercent", cfg.dailyLossLimitPercent)
            put("fixedTimePayoutPercent", cfg.fixedTimePayoutPercent)
            put("assumedSpreads", JSONObject(cfg.assumedSpreads))
        }
        prefs.edit().putString(KEY_CONFIG_JSON, obj.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "money_config_prefs"
        private const val KEY_CONFIG_JSON = "config_json_v1"
    }
}
