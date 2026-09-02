package com.nseintraday.data.local

import androidx.room.*
import com.nseintraday.domain.model.SignalDirection
import com.nseintraday.domain.model.SignalStatus
import com.nseintraday.domain.model.StrategyId

@Entity(tableName = "bars", primaryKeys = ["symbol", "timestampEpochMs"])
data class BarEntity(
    val symbol: String,
    val timestampEpochMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

@Entity(tableName = "signals")
data class SignalEntity(
    @PrimaryKey val id: String,
    val strategyId: String,
    val symbol: String,
    val direction: String,
    val entry: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val riskPct: Double,
    val rewardToRisk: Double,
    val confidenceScore: Int,
    val signalTimeEpochMs: Long,
    val status: String,
    val regime: String,
    val vixBucket: String,
    val ruleChecksJson: String,
    val livePnlR: Double?,
    val livePnlPct: Double?,
    val gateEnabled: Boolean
)

@Entity(tableName = "backtest_results")
data class BacktestResultEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val strategyId: String,
    val accuracy: Double,
    val profitFactor: Double,
    val sampleSize: Int,
    val wilsonCiLow: Double,
    val wilsonCiHigh: Double,
    val computedAtEpochMs: Long
)

@Entity(tableName = "endpoint_health")
data class EndpointHealthEntity(
    @PrimaryKey val endpoint: String,
    val lastSuccessEpochMs: Long?,
    val lastError: String?,
    val lagSeconds: Long,
    val status: String
)

@Dao
interface BarDao {
    @Query("SELECT * FROM bars WHERE symbol = :symbol AND timestampEpochMs >= :from ORDER BY timestampEpochMs")
    suspend fun getBars(symbol: String, from: Long): List<BarEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(bars: List<BarEntity>)
}

@Dao
interface SignalDao {
    @Query("SELECT * FROM signals ORDER BY signalTimeEpochMs DESC LIMIT :limit")
    suspend fun recent(limit: Int = 100): List<SignalEntity>

    @Query("SELECT * FROM signals WHERE strategyId = :strategyId AND date(signalTimeEpochMs/1000, 'unixepoch') = date('now')")
    suspend fun todayByStrategy(strategyId: String): List<SignalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signal: SignalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(signals: List<SignalEntity>)
}

@Dao
interface BacktestDao {
    @Query("SELECT * FROM backtest_results WHERE strategyId = :strategyId ORDER BY computedAtEpochMs DESC LIMIT 1")
    suspend fun latest(strategyId: String): BacktestResultEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(result: BacktestResultEntity)
}

@Dao
interface EndpointHealthDao {
    @Query("SELECT * FROM endpoint_health")
    suspend fun all(): List<EndpointHealthEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EndpointHealthEntity)
}

@Database(
    entities = [BarEntity::class, SignalEntity::class, BacktestResultEntity::class, EndpointHealthEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun barDao(): BarDao
    abstract fun signalDao(): SignalDao
    abstract fun backtestDao(): BacktestDao
    abstract fun endpointHealthDao(): EndpointHealthDao
}
