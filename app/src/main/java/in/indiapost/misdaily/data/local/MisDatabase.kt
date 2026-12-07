package `in`.indiapost.misdaily.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "mis_report_snapshots")
data class MisReportSnapshotEntity(
    @PrimaryKey val cacheKey: String, // reportId|circle|region|mode
    val reportId: String,
    val reportTitle: String,
    val circle: String,
    val region: String,
    val mode: String,
    val dataUpdatedUpto: String,
    val reportHeader: String,
    val payloadJson: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "portal_snapshots")
data class PortalSnapshotEntity(
    @PrimaryKey val portalKey: String, // TD_INCENTIVE | PLI_RPLI | GITHUB_FEED
    val payloadJson: String,
    val summaryText: String,
    val updatedAtEpochMs: Long
)

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampEpochMs: Long,
    val triggerType: String, // DAILY_AUTO | MANUAL | WEBVIEW_EXTRACT
    val sourceName: String,
    val success: Boolean,
    val recordsCount: Int,
    val message: String
)

@Dao
interface MisDao {
    @Query("SELECT * FROM mis_report_snapshots ORDER BY updatedAtEpochMs DESC")
    fun observeAllMisReports(): Flow<List<MisReportSnapshotEntity>>

    @Query("SELECT * FROM mis_report_snapshots WHERE reportId = :reportId ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeReport(reportId: String): Flow<MisReportSnapshotEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMisReport(entity: MisReportSnapshotEntity)

    @Query("SELECT * FROM portal_snapshots WHERE portalKey = :portalKey LIMIT 1")
    fun observePortalSnapshot(portalKey: String): Flow<PortalSnapshotEntity?>

    @Query("SELECT * FROM portal_snapshots")
    fun observeAllPortalSnapshots(): Flow<List<PortalSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPortalSnapshot(entity: PortalSnapshotEntity)

    @Query("SELECT * FROM sync_logs ORDER BY timestampEpochMs DESC LIMIT 50")
    fun observeRecentSyncLogs(): Flow<List<SyncLogEntity>>

    @Insert
    suspend fun insertSyncLog(log: SyncLogEntity)
}

@Database(
    entities = [
        MisReportSnapshotEntity::class,
        PortalSnapshotEntity::class,
        SyncLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun misDao(): MisDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "indiapost_mis_daily.db"
                ).build().also { INSTANCE = it }
            }
    }
}
