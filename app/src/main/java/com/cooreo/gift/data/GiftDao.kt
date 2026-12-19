package com.cooreo.gift.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface GiftDao {
    @Query("SELECT * FROM periods ORDER BY startDate ASC")
    fun observePeriods(): Flow<List<PeriodEntity>>

    @Query("SELECT * FROM periods ORDER BY startDate ASC")
    suspend fun getPeriods(): List<PeriodEntity>

    @Upsert
    suspend fun upsertPeriod(period: PeriodEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPeriodIfMissing(period: PeriodEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPeriodsIfMissing(periods: List<PeriodEntity>): List<Long>

    @Upsert
    suspend fun upsertPeriods(periods: List<PeriodEntity>)

    @Query("DELETE FROM periods WHERE id = :id")
    suspend fun deletePeriod(id: Long)

    @Query("DELETE FROM periods WHERE startDate = :date")
    suspend fun deletePeriodStarting(date: String)

    @Query("SELECT * FROM day_logs ORDER BY date ASC")
    fun observeLogs(): Flow<List<DayLogEntity>>

    @Query("SELECT * FROM day_logs ORDER BY date ASC")
    suspend fun getLogs(): List<DayLogEntity>

    @Query("SELECT * FROM day_logs WHERE date = :date LIMIT 1")
    suspend fun getLog(date: String): DayLogEntity?

    @Query("DELETE FROM day_logs WHERE date = :date")
    suspend fun deleteLog(date: String)

    @Upsert
    suspend fun upsertLog(log: DayLogEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLogIfMissing(log: DayLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLogsIfMissing(logs: List<DayLogEntity>): List<Long>

    @Upsert
    suspend fun upsertLogs(logs: List<DayLogEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCustomSymptom(symptom: CustomSymptomEntity): Long

    @Query("SELECT * FROM custom_symptoms ORDER BY label COLLATE NOCASE ASC")
    fun observeCustomSymptoms(): Flow<List<CustomSymptomEntity>>

    @Query("SELECT * FROM custom_symptoms ORDER BY label COLLATE NOCASE ASC")
    suspend fun getCustomSymptoms(): List<CustomSymptomEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportRecord(record: ImportRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRawImports(records: List<RawImportEntity>)

    @Query("SELECT * FROM import_records ORDER BY importedAt DESC")
    suspend fun getImportRecords(): List<ImportRecordEntity>

    @Query("SELECT * FROM raw_import ORDER BY id ASC")
    suspend fun getRawImports(): List<RawImportEntity>

    @Query("DELETE FROM periods")
    suspend fun clearPeriods()

    @Query("DELETE FROM day_logs")
    suspend fun clearLogs()

    @Query("DELETE FROM custom_symptoms")
    suspend fun clearCustomSymptoms()

    @Query("DELETE FROM import_records")
    suspend fun clearImportRecords()

    @Query("DELETE FROM raw_import")
    suspend fun clearRawImports()
}
