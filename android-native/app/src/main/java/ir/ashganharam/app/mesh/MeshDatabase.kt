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
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Durable store-and-forward queue. Survives process death; expired rows are pruned.
 * kind: chat | sos | sos-claim | sos-release | sos-found | sos-cancel | mawkib | caravan-msg | caravan-join | caravan-key | caravan-remove | media-chunk | dm-msg | dm-key | lostfound
 */
@Entity(tableName = "mesh_messages")
data class MeshMessageEntity(
    @PrimaryKey val messageId: String,
    val kind: String,
    val senderKeyId: String,
    val senderLabel: String,        // short fingerprint label ("زائر 1A2B") — always shown next to self-declared names
    val senderName: String,         // self-declared display name ("" when none)
    val senderAvatar: String?,      // small base64 WebP thumbnail, self-declared
    val body: String,               // readable text (chat/SOS note, or decrypted caravan text); "" for ciphertext we cannot read
    val lat: Double?,
    val lon: Double?,
    val landmark: String?,
    val refId: String?,             // sosId for sos-*, mawkib id, caravan group id
    val extra: String?,             // small JSON with kind-specific fields
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val maxHops: Int,
    val hopCount: Int,              // hops travelled before it reached this device (0 = from a direct neighbour)
    val envelopeJson: String,       // exact envelope as received (or as created when mine)
    val isMine: Boolean,
    val receivedAtMs: Long,
    val handedToPeers: Int,         // completed Nearby transfers from this device to neighbours
)

/** Message IDs already seen, kept beyond message expiry/eviction to stop loops and replays. */
@Entity(tableName = "mesh_seen")
data class SeenIdEntity(@PrimaryKey val messageId: String, val seenAtMs: Long)

/** A mawkib registered by its owner (mine) or received over the mesh (cached, unverified). */
@Entity(tableName = "mawkibs")
data class MawkibEntity(
    @PrimaryKey val id: String,
    val ownerKeyId: String,
    val ownerName: String,
    val name: String,
    val services: String,           // comma-separated service ids
    val capacity: Int?,
    val hours: String,
    val contact: String,
    val photoB64: String?,          // small shared photo (WebP, base64)
    val lat: Double,
    val lon: Double,
    val updatedAtMs: Long,
    val deleted: Boolean,
    val isMine: Boolean,
    val lastSeenMs: Long,
    val lastAnnouncedMs: Long,
)

/** A caravan (group). Keys and the join code are sealed with an Android Keystore key (LocalVault). */
@Entity(tableName = "caravans")
data class CaravanEntity(
    @PrimaryKey val groupId: String,
    val name: String,
    val photoB64: String?,
    val isLeader: Boolean,
    val leaderKeyId: String,
    val epoch: Int,
    val keysSealed: String,         // vault-sealed JSON {"epoch": "base64 key"}; "" while pending
    val joinCodeSealed: String?,    // leader only
    val codeTag: String,
    val membersJson: String,        // [{"k": signKeyId, "n": name, "x": x25519 pub b64, "r": removed}]
    val status: String,             // pending | active | removed
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/** A signed public report (fake/spam/offensive…) about a mawkib, sender, SOS or message, collected from the mesh. */
@Entity(tableName = "reports")
data class ReportEntity(
    @PrimaryKey val messageId: String,
    val reporterKey: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val atMs: Long,
)

/** Row of a GROUP BY kind count. */
data class KindCount(val kind: String, val n: Int)

@Dao
interface MeshDao {
    // ---- v1.6 mesh engine (no schema change)
    @Query("SELECT messageId FROM mesh_seen WHERE seenAtMs > :since ORDER BY seenAtMs DESC LIMIT :limit")
    suspend fun recentSeen(since: Long, limit: Int): List<String>

    @Query("SELECT messageId FROM mesh_messages WHERE expiresAtMs > :now AND maxHops > 0 ORDER BY createdAtMs DESC LIMIT 2000")
    suspend fun liveIds(now: Long): List<String>

    @Query("SELECT kind, COUNT(*) AS n FROM mesh_messages WHERE isMine = 0 GROUP BY kind")
    suspend fun foreignCountsByKind(): List<KindCount>

    @Query("DELETE FROM mesh_messages WHERE messageId IN (SELECT messageId FROM mesh_messages WHERE isMine = 0 AND kind IN (:kinds) ORDER BY receivedAtMs ASC LIMIT :n)")
    suspend fun evictOldestForeignIn(kinds: List<String>, n: Int)

    @Query("SELECT * FROM mesh_messages WHERE messageId = :id")
    suspend fun byId(id: String): MeshMessageEntity?

    @Query("DELETE FROM mesh_messages WHERE messageId = :id AND isMine = 0")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM mesh_messages WHERE kind = :kind AND expiresAtMs > :now ORDER BY createdAtMs DESC")
    fun byKind(kind: String, now: Long): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind = :kind AND expiresAtMs > :now ORDER BY createdAtMs DESC")
    suspend fun byKindNow(kind: String, now: Long): List<MeshMessageEntity>

    @Query("SELECT COUNT(*) FROM mesh_messages WHERE expiresAtMs > :now")
    suspend fun liveCount(now: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReport(r: ReportEntity): Long

    @Query("SELECT * FROM reports")
    fun reports(): Flow<List<ReportEntity>>

    @Query("SELECT * FROM reports")
    suspend fun reportsNow(): List<ReportEntity>

    @Query("DELETE FROM reports WHERE atMs < :before")
    suspend fun pruneReports(before: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(e: MeshMessageEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markSeen(s: SeenIdEntity): Long

    @Query("SELECT COUNT(*) FROM mesh_seen WHERE messageId = :id")
    suspend fun seenCount(id: String): Int

    @Query("SELECT * FROM mesh_messages WHERE kind = 'chat' ORDER BY createdAtMs ASC")
    fun chat(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind LIKE 'sos%' ORDER BY createdAtMs ASC")
    fun sos(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind LIKE 'sos%'")
    suspend fun sosNow(): List<MeshMessageEntity>

    @Query("SELECT * FROM mesh_messages WHERE kind = 'caravan-msg' AND refId = :gid ORDER BY createdAtMs ASC")
    fun caravanRows(gid: String): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind = 'caravan-msg' AND refId = :gid")
    suspend fun caravanRowsNow(gid: String): List<MeshMessageEntity>

    @Query("SELECT * FROM mesh_messages WHERE kind = 'caravan-msg' AND extra LIKE '%\"lat\"%'")
    suspend fun caravanLocationRowsNow(): List<MeshMessageEntity>

    @Query("SELECT * FROM mesh_messages WHERE kind = :kind AND refId = :ref ORDER BY createdAtMs DESC LIMIT 1")
    suspend fun latest(kind: String, ref: String): MeshMessageEntity?

    @Query("UPDATE mesh_messages SET body = :body, senderName = :name, senderAvatar = :avatar, extra = :extra WHERE messageId = :id")
    suspend fun setDecrypted(id: String, body: String, name: String, avatar: String?, extra: String)

    /** Text first (SOS first of all), media chunks after, so photos never delay an SOS or a message. */
    @Query("SELECT * FROM mesh_messages WHERE expiresAtMs > :now ORDER BY (kind LIKE 'sos%') DESC, (kind = 'media-chunk') ASC, createdAtMs DESC LIMIT 500")
    suspend fun forwardable(now: Long): List<MeshMessageEntity>

    @Query("UPDATE mesh_messages SET handedToPeers = handedToPeers + 1 WHERE messageId = :id")
    suspend fun incHanded(id: String)

    @Query("DELETE FROM mesh_messages WHERE expiresAtMs < :now")
    suspend fun pruneExpired(now: Long)

    @Query("DELETE FROM mesh_seen WHERE seenAtMs < :before")
    suspend fun pruneSeen(before: Long)

    @Query("SELECT COUNT(*) FROM mesh_messages WHERE isMine = 0 AND kind = :kind")
    suspend fun foreignCountOf(kind: String): Int

    @Query("DELETE FROM mesh_messages WHERE messageId IN (SELECT messageId FROM mesh_messages WHERE isMine = 0 AND kind = :kind ORDER BY receivedAtMs ASC LIMIT :n)")
    suspend fun evictOldestForeignOf(kind: String, n: Int)

    /** Delivery of my own media: the least-handed chunk (0 = some chunk has not left this phone yet). */
    @Query("SELECT MIN(handedToPeers) FROM mesh_messages WHERE kind = 'media-chunk' AND refId = :mediaId AND isMine = 1")
    fun minHandedOf(mediaId: String): Flow<Int?>

    @Query("SELECT COUNT(*) FROM mesh_messages WHERE isMine = 0")
    suspend fun foreignCount(): Int

    @Query("DELETE FROM mesh_messages WHERE messageId IN (SELECT messageId FROM mesh_messages WHERE isMine = 0 AND kind NOT LIKE 'sos%' ORDER BY receivedAtMs ASC LIMIT :n)")
    suspend fun evictOldestForeign(n: Int)

    // ---- private 1:1 messages (refId = the other person's signing key; "relay" = carried for others, not shown)
    @Query("SELECT * FROM mesh_messages WHERE kind = 'dm-msg' AND refId IS NOT NULL AND refId != 'relay' ORDER BY createdAtMs ASC")
    fun dmAll(): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind = 'dm-msg' AND refId = :peer ORDER BY createdAtMs ASC")
    fun dmRows(peer: String): Flow<List<MeshMessageEntity>>

    @Query("SELECT * FROM mesh_messages WHERE kind = 'dm-msg' AND refId = :peer")
    suspend fun dmRowsNow(peer: String): List<MeshMessageEntity>

    // ---- lost & found posts (every received version; the board keeps the newest per post id)
    @Query("SELECT * FROM mesh_messages WHERE kind = 'lostfound' ORDER BY createdAtMs DESC")
    fun lostFound(): Flow<List<MeshMessageEntity>>

    // ---- mawkibs
    @Query("SELECT * FROM mawkibs WHERE deleted = 0 ORDER BY isMine DESC, updatedAtMs DESC")
    fun mawkibs(): Flow<List<MawkibEntity>>

    @Query("SELECT * FROM mawkibs WHERE id = :id")
    suspend fun mawkib(id: String): MawkibEntity?

    @Query("SELECT * FROM mawkibs WHERE isMine = 1")
    suspend fun myMawkibs(): List<MawkibEntity>

    @Upsert
    suspend fun upsertMawkib(m: MawkibEntity)

    @Query("UPDATE mawkibs SET lastSeenMs = :t WHERE id = :id")
    suspend fun touchMawkib(id: String, t: Long)

    @Query("DELETE FROM mawkibs WHERE isMine = 0 AND lastSeenMs < :before")
    suspend fun pruneMawkibs(before: Long)

    // ---- caravans
    @Query("SELECT * FROM caravans ORDER BY updatedAtMs DESC")
    fun caravans(): Flow<List<CaravanEntity>>

    @Query("SELECT * FROM caravans")
    suspend fun caravansNow(): List<CaravanEntity>

    @Query("SELECT * FROM caravans WHERE groupId = :gid")
    suspend fun caravan(gid: String): CaravanEntity?

    @Upsert
    suspend fun upsertCaravan(c: CaravanEntity)

    @Query("DELETE FROM caravans WHERE groupId = :gid")
    suspend fun deleteCaravan(gid: String)
}

@Database(entities = [MeshMessageEntity::class, SeenIdEntity::class, MawkibEntity::class, CaravanEntity::class, ReportEntity::class], version = 3, exportSchema = false)
abstract class MeshDatabase : RoomDatabase() {
    abstract fun dao(): MeshDao

    companion object {
        /**
         * v1 → v2 changes the message table. v1 only held short-lived public chat/SOS rows (≤ 6 h TTL),
         * so the old queue is dropped instead of migrated.
         */
        /** v2 → v3 only ADDS the reports table: caravans (and their sealed keys), mawkibs and queued messages are kept. */
        val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL(CREATE_REPORTS_SQL)
            }
        }
        const val CREATE_REPORTS_SQL = "CREATE TABLE IF NOT EXISTS `reports` (`messageId` TEXT NOT NULL, `reporterKey` TEXT NOT NULL, " +
            "`targetType` TEXT NOT NULL, `targetId` TEXT NOT NULL, `reason` TEXT NOT NULL, `atMs` INTEGER NOT NULL, PRIMARY KEY(`messageId`))"

        fun create(context: Context): MeshDatabase =
            Room.databaseBuilder(context.applicationContext, MeshDatabase::class.java, "mesh.db")
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigrationFrom(true, 1)
                .build()
    }
}
