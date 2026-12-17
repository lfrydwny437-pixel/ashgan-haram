package ir.ashganharam.app.mesh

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

/** Durable store-and-forward queue. Survives process death; expired rows are pruned. */
@Entity(tableName = "mesh_messages")
data class MeshMessageEntity(
    @PrimaryKey val messageId: String,
    val kind: String,              // chat | sos | sos-cancel
    val senderKeyId: String,
    val senderLabel: String,
    val body: String,
    val lat: Double?,
    val lon: Double?,
    val landmark: String?,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val maxHops: Int,
    val hopCount: Int,             // hops travelled before it reached this device (0 = sent by a direct neighbour)
    val envelopeJson: String,      // exact envelope as received (or as created when mine)
    val isMine: Boolean,
    val receivedAtMs: Long,
    val handedToPeers: Int,        // completed Nearby transfers from this device to neighbours
)

/** Message IDs already seen, kept beyond message expiry/eviction to stop loops and replays. */
@Entity(tableName = "mesh_seen")
data class SeenIdEntity(@PrimaryKey val messageId: String, val seenAtMs: Long)

@Dao
interface MeshDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(e: MeshMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSeen(s: SeenIdEntity): Long

    @Query("SELECT COUNT(*) FROM mesh_seen WHERE messageId = :id")
    suspend fun seenCount(id: String): Int

    @Query("SELECT * FROM mesh_messages WHERE kind = 'chat' ORDER BY createdAtMs ASC")
    fun chat(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind IN ('sos','sos-cancel') ORDER BY createdAtMs DESC")
    fun sos(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE expiresAtMs > :now ORDER BY createdAtMs DESC LIMIT 200")
    suspend fun forwardable(now: Long): List<MeshMessageEntity>

    @Query("UPDATE mesh_messages SET handedToPeers = handedToPeers + 1 WHERE messageId = :id")
    suspend fun incHanded(id: String)

    @Query("DELETE FROM mesh_messages WHERE expiresAtMs < :now")
    suspend fun pruneExpired(now: Long)

    @Query("DELETE FROM mesh_seen WHERE seenAtMs < :before")
    suspend fun pruneSeen(before: Long)

    @Query("SELECT COUNT(*) FROM mesh_messages WHERE isMine = 0")
    suspend fun foreignCount(): Int

    @Query("DELETE FROM mesh_messages WHERE messageId IN (SELECT messageId FROM mesh_messages WHERE isMine = 0 ORDER BY receivedAtMs ASC LIMIT :n)")
    suspend fun evictOldestForeign(n: Int)
}

@Database(entities = [MeshMessageEntity::class, SeenIdEntity::class], version = 1, exportSchema = false)
abstract class MeshDatabase : RoomDatabase() {
    abstract fun dao(): MeshDao

    companion object {
        fun create(context: Context): MeshDatabase =
            Room.databaseBuilder(context.applicationContext, MeshDatabase::class.java, "mesh.db").build()
    }
}
