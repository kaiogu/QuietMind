package app.stillbell.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow

/** One finished sit. The local day is fixed when it is recorded, so travelling never rewrites a streak. */
@Entity(tableName = "sit")
data class Sit(
    @PrimaryKey val id: String,
    val startEpochMs: Long,
    val zoneOffsetSeconds: Int,
    /** The local calendar day the sit began on, as an epoch day. */
    val epochDay: Long,
    val satMs: Long,
    val plannedMs: Long,
    val inHealthConnect: Boolean = false,
) {
    val day: LocalDate get() = LocalDate.ofEpochDay(epochDay)
    val start: Instant get() = Instant.ofEpochMilli(startEpochMs)
    val end: Instant get() = start.plusMillis(satMs)
    val offset: ZoneOffset get() = ZoneOffset.ofTotalSeconds(zoneOffsetSeconds)
}

@Dao
interface SitDao {
    @Query("SELECT * FROM sit ORDER BY startEpochMs DESC")
    fun all(): Flow<List<Sit>>

    @Query("SELECT * FROM sit WHERE inHealthConnect = 0 ORDER BY startEpochMs")
    suspend fun notInHealthConnect(): List<Sit>

    @Upsert
    suspend fun upsert(sit: Sit)

    @Query("UPDATE sit SET inHealthConnect = :value WHERE id IN (:ids)")
    suspend fun markInHealthConnect(ids: List<String>, value: Boolean)

    @Query("DELETE FROM sit WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [Sit::class], version = 1)
abstract class SitDatabase : RoomDatabase() {
    abstract fun sits(): SitDao
}
