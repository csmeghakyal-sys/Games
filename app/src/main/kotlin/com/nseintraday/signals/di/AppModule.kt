package com.nseintraday.signals.di

import android.content.Context
import androidx.room.Room
import com.nseintraday.data.local.AppDatabase
import com.nseintraday.data.network.*
import com.nseintraday.domain.model.StrategyConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides @Singleton
    fun provideJson(): Json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Provides @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun provideNseSession(client: OkHttpClient): NseSession = NseSession(client)

    @Provides @Singleton
    fun provideNseAdapter(session: NseSession, json: Json): NseIndiaAdapter = NseIndiaAdapter(session, json)

    @Provides @Singleton
    fun provideYahooAdapter(client: OkHttpClient, json: Json): YahooFinanceAdapter = YahooFinanceAdapter(client, json)

    @Provides @Singleton
    fun provideGoogleAdapter(client: OkHttpClient): GoogleFinanceAdapter = GoogleFinanceAdapter(client)

    @Provides @Singleton
    fun provideMarketDataRepo(
        nse: NseIndiaAdapter,
        yahoo: YahooFinanceAdapter,
        google: GoogleFinanceAdapter
    ): MarketDataRepository = MarketDataRepository(nse, yahoo, google)

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): AppDatabase =
        Room.databaseBuilder(ctx, AppDatabase::class.java, "nse_signals.db")
            .fallbackToDestructiveMigration()
            .build()

    @Provides @Singleton
    fun provideStrategyConfig(@ApplicationContext ctx: Context, json: Json): StrategyConfig {
        val text = ctx.assets.open("strategy_config.json").bufferedReader().use { it.readText() }
        return json.decodeFromString(text)
    }
}
