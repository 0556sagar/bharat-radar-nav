package com.bharatradarnav.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "road_reports")
data class RoadReportEntity(
    @PrimaryKey val id: String,
    val type: String,
    val latitude: Double,
    val longitude: Double,
    val createdAt: Long,
    val confirmations: Int = 0,
    val active: Boolean = true
)

@Dao
interface RoadReportDao {
    @Query("SELECT * FROM road_reports WHERE active = 1 ORDER BY createdAt DESC")
    fun observeActive(): Flow<List<RoadReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: RoadReportEntity)

    @Query("UPDATE road_reports SET confirmations = confirmations + 1 WHERE id = :id AND active = 1")
    suspend fun confirm(id: String)

    @Query("UPDATE road_reports SET active = 0 WHERE id = :id")
    suspend fun clear(id: String)

    @Query("DELETE FROM road_reports WHERE createdAt < :cutoff")
    suspend fun deleteExpired(cutoff: Long)
}

@Database(entities = [RoadReportEntity::class], version = 1, exportSchema = true)
abstract class ReportsDatabase : RoomDatabase() {
    abstract fun roadReportDao(): RoadReportDao
}
