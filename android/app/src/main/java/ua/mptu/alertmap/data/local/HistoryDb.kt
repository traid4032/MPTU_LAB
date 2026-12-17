package ua.mptu.alertmap.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import ua.mptu.alertmap.domain.model.HistoryRecord
import ua.mptu.alertmap.domain.model.RiskLevel
import ua.mptu.alertmap.domain.repository.HistoryRepository
import java.time.Instant

@Entity(tableName = "risk_history")
data class RiskRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val regionId: String,
    val regionName: String,
    val inputSummary: String,
    val level: String,
    val score: Double?,
    val recommendation: String,
    val factorsSummary: String,
    val modelVersion: String,
    val status: String,
)

@Dao
interface RiskRecordDao {
    @Query("SELECT * FROM risk_history ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<RiskRecordEntity>>

    @Query("SELECT * FROM risk_history WHERE id = :id")
    suspend fun get(id: Long): RiskRecordEntity?

    @Insert
    suspend fun insert(entity: RiskRecordEntity): Long

    @Query("DELETE FROM risk_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM risk_history")
    suspend fun clear()
}

@Database(entities = [RiskRecordEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun riskRecordDao(): RiskRecordDao
}

class RoomHistoryRepository(private val dao: RiskRecordDao) : HistoryRepository {
    override fun observeAll(): Flow<List<HistoryRecord>> = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override suspend fun get(id: Long): HistoryRecord? = dao.get(id)?.toDomain()
    override suspend fun add(record: HistoryRecord): Long = dao.insert(record.toEntity())
    override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun clear() = dao.clear()
}

private fun RiskRecordEntity.toDomain() = HistoryRecord(
    id = id,
    createdAt = Instant.ofEpochMilli(createdAt),
    regionId = regionId,
    regionName = regionName,
    inputSummary = inputSummary,
    level = runCatching { RiskLevel.valueOf(level) }.getOrDefault(RiskLevel.UNKNOWN),
    score = score,
    recommendation = recommendation,
    factorsSummary = factorsSummary,
    modelVersion = modelVersion,
    status = status,
)

private fun HistoryRecord.toEntity() = RiskRecordEntity(
    id = id,
    createdAt = createdAt.toEpochMilli(),
    regionId = regionId,
    regionName = regionName,
    inputSummary = inputSummary,
    level = level.name,
    score = score,
    recommendation = recommendation,
    factorsSummary = factorsSummary,
    modelVersion = modelVersion,
    status = status,
)
