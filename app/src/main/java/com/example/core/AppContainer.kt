package com.example.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.local.MoneyDatabase
import com.example.data.remote.BinanceAdapter
import com.example.data.remote.StooqCsvAdapter
import com.example.data.remote.YahooFinanceAdapter
import com.example.data.repository.ConfigRepository
import com.example.data.repository.JournalRepository
import com.example.data.repository.MarketRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer private constructor(private val context: Context) {
    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    val database: MoneyDatabase by lazy { MoneyDatabase.getInstance(context) }

    val configRepository: ConfigRepository by lazy { ConfigRepository(context) }

    val journalRepository: JournalRepository by lazy { JournalRepository(database.moneyDao()) }

    val appUpdater: AppUpdater by lazy { AppUpdater(context, okHttpClient) }

    val marketRepository: MarketRepository by lazy {
        MarketRepository(
            dao = database.moneyDao(),
            adapters = listOf(
                YahooFinanceAdapter(okHttpClient),
                StooqCsvAdapter(okHttpClient),
                BinanceAdapter(okHttpClient)
            )
        )
    }

    fun isOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: AppContainer(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
