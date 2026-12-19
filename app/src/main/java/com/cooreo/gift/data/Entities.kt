package com.cooreo.gift.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "periods",
    indices = [Index(value = ["startDate"], unique = true)],
)
data class PeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startDate: String,
    val endDate: String? = null,
    val source: String = "manual",
    val importedAt: Long? = null,
)

@Entity(tableName = "day_logs")
data class DayLogEntity(
    @PrimaryKey val date: String,
    val flow: String? = null,
    val symptoms: String = "",
    val moods: String = "",
    val energy: Int? = null,
    val discharge: String? = null,
    val sex: Boolean = false,
    val protection: String? = null,
    val ovulationTest: String? = null,
    val bbt: Double? = null,
    val weight: Double? = null,
    val medication: String? = null,
    val water: Int? = null,
    val sleep: Double? = null,
    val note: String? = null,
)

@Entity(tableName = "custom_symptoms", indices = [Index(value = ["label"], unique = true)])
data class CustomSymptomEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "import_records", indices = [Index(value = ["contentHash"], unique = true)])
data class ImportRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceName: String,
    val importedAt: Long,
    val contentHash: String,
    val periodsCount: Int,
    val logsCount: Int,
)

@Entity(
    tableName = "raw_import",
    indices = [Index(value = ["contentHash", "entryName", "recordIndex"], unique = true)],
)
data class RawImportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val contentHash: String,
    val entryName: String,
    val recordIndex: Int,
    val fields: String,
    val payload: String,
)
