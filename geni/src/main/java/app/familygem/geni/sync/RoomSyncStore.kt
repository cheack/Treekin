package app.familygem.geni.sync

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "tree", primaryKeys = ["treeId"])
data class GeniTreeEntity(val treeId: Int, val rootGeniId: String, val prefetchDepth: Int, @ColumnInfo(defaultValue = "''") val ownerGeniId: String)

@Entity(tableName = "link", primaryKeys = ["treeId", "geniId"])
data class GeniLinkEntity(
    val treeId: Int,
    val geniId: String,
    val gedcomId: String,
    val fullyLoaded: Boolean,
    val geniUpdatedAt: String?,
    val snapshot: String?,
    val loadedAtMillis: Long,
    val verifiedHash: Int?,
    @ColumnInfo(defaultValue = "0") val orphaned: Boolean,
    val addIdentity: String?
)

/** Upload job; anchors and params are JSON. */
@Entity(tableName = "job", indices = [Index(value = ["treeId", "key"], unique = true)])
data class UploadJobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val treeId: Int,
    val key: String,
    val kind: String,
    val geniId: String?,
    val personGedcomId: String?,
    val familyGedcomId: String?,
    val anchors: String,
    val params: String,
    val label: String,
    val localHash: Int,
    val state: String,
    val error: String?,
    val version: Int,
    val confirmedByProfileId: String?,
    @ColumnInfo(defaultValue = "0") val paramsFormat: Int
)

/** An email typed for a new relative in the form, sent once with the add that creates the profile; never part of the tree. */
@Entity(tableName = "new_email", primaryKeys = ["treeId", "gedcomId"])
data class NewEmailEntity(val treeId: Int, val gedcomId: String, val email: String)

@Entity(tableName = "photo_link", primaryKeys = ["treeId", "geniProfileId", "geniPhotoId"])
data class PhotoLinkEntity(
    val treeId: Int,
    val geniProfileId: String,
    val geniPhotoId: String,
    val gedcomMediaId: String?,
    val isMain: Boolean,
    val marker: String?,
    val fileName: String?,
    val state: String
)

/** A profile whose person the user removed from this device, or deleted on Geni: loads of relatives never bring it back. */
@Entity(tableName = "dropped_profile", primaryKeys = ["treeId", "geniId"])
data class DroppedProfileEntity(val treeId: Int, val geniId: String, val why: String)

/** A photo, document or video whose deletion Geni confirmed: an older Geni response must not bring it back. */
@Entity(tableName = "deleted_media", primaryKeys = ["treeId", "geniId"])
data class DeletedMediaEntity(val treeId: Int, val geniId: String)

@Entity(tableName = "feed_event", primaryKeys = ["treeId", "kind", "geniId"])
data class FeedRecordEntity(val treeId: Int, val kind: String, val geniId: String, val gedcomId: String?, val name: String?, val atMillis: Long)

/** Geni's `updated_at` of a linked profile, in seconds. */
data class GeniUpdateRow(val gedcomId: String, val seconds: Long)

@Dao
interface SyncDao {
    @Query("SELECT * FROM tree WHERE treeId = :treeId")
    suspend fun tree(treeId: Int): GeniTreeEntity?

    @Upsert
    suspend fun saveTree(tree: GeniTreeEntity)

    @Query("UPDATE tree SET rootGeniId = :newRoot WHERE treeId = :treeId AND rootGeniId = :oldRoot")
    suspend fun updateRoot(treeId: Int, oldRoot: String, newRoot: String): Int

    @Query("SELECT * FROM tree")
    suspend fun trees(): List<GeniTreeEntity>

    @Query("SELECT * FROM link WHERE treeId = :treeId AND geniId = :geniId")
    suspend fun link(treeId: Int, geniId: String): GeniLinkEntity?

    @Query("SELECT * FROM link WHERE treeId = :treeId")
    suspend fun links(treeId: Int): List<GeniLinkEntity>

    @Query("SELECT * FROM link WHERE treeId = :treeId AND geniId LIKE 'union-%'")
    suspend fun unionLinks(treeId: Int): List<GeniLinkEntity>

    @Upsert
    suspend fun saveLinks(links: List<GeniLinkEntity>)

    @Query("DELETE FROM link WHERE treeId = :treeId")
    suspend fun deleteLinks(treeId: Int)

    @Query("DELETE FROM tree WHERE treeId = :treeId")
    suspend fun deleteTreeRow(treeId: Int)

    @Query("UPDATE link SET verifiedHash = :hash WHERE treeId = :treeId AND geniId = :geniId AND gedcomId = :gedcomId AND snapshot IS :snapshot")
    suspend fun setVerifiedHash(treeId: Int, geniId: String, gedcomId: String, snapshot: String?, hash: Int): Int

    @Query("UPDATE link SET snapshot = :snapshot, geniUpdatedAt = :geniUpdatedAt, verifiedHash = NULL WHERE treeId = :treeId AND geniId = :geniId AND snapshot IS :expected")
    suspend fun updateSnapshot(treeId: Int, geniId: String, expected: String?, snapshot: String, geniUpdatedAt: String?): Int

    @Query("UPDATE link SET orphaned = :orphaned WHERE treeId = :treeId AND geniId = :geniId")
    suspend fun setOrphaned(treeId: Int, geniId: String, orphaned: Boolean)

    @Query("DELETE FROM link WHERE treeId = :treeId AND geniId = :geniId")
    suspend fun deleteLink(treeId: Int, geniId: String)

    @Query("SELECT * FROM link WHERE treeId = :treeId AND gedcomId = :gedcomId LIMIT 1")
    suspend fun linkByGedcomId(treeId: Int, gedcomId: String): GeniLinkEntity?

    @Query("SELECT * FROM job WHERE treeId = :treeId ORDER BY id")
    suspend fun jobs(treeId: Int): List<UploadJobEntity>

    @Query("SELECT * FROM job ORDER BY id")
    suspend fun allJobs(): List<UploadJobEntity>

    @Query("SELECT * FROM job ORDER BY id")
    fun observeJobs(): Flow<List<UploadJobEntity>>

    @Upsert
    suspend fun saveJob(job: UploadJobEntity): Long

    @Query("DELETE FROM job WHERE id = :id")
    suspend fun deleteJob(id: Long)

    @Query("DELETE FROM job WHERE id = :id AND version = :version")
    suspend fun deleteJobIfVersion(id: Long, version: Int): Int

    @Query("DELETE FROM job WHERE treeId = :treeId")
    suspend fun deleteJobs(treeId: Int)

    @Query("SELECT * FROM photo_link WHERE treeId = :treeId")
    suspend fun photoLinks(treeId: Int): List<PhotoLinkEntity>

    @Query("SELECT * FROM photo_link WHERE treeId = :treeId AND geniProfileId = :geniProfileId")
    suspend fun photoLinks(treeId: Int, geniProfileId: String): List<PhotoLinkEntity>

    @Upsert
    suspend fun savePhotoLink(link: PhotoLinkEntity)

    @Query("DELETE FROM photo_link WHERE treeId = :treeId AND geniProfileId = :geniProfileId AND geniPhotoId = :geniPhotoId")
    suspend fun deletePhotoLink(treeId: Int, geniProfileId: String, geniPhotoId: String)

    @Query("DELETE FROM photo_link WHERE treeId = :treeId")
    suspend fun deletePhotoLinks(treeId: Int)

    @Upsert
    suspend fun saveFeedRecords(records: List<FeedRecordEntity>)

    @Query("DELETE FROM feed_event WHERE atMillis < :sinceMillis")
    suspend fun pruneFeedRecords(sinceMillis: Long)

    @Query("SELECT * FROM feed_event WHERE treeId = :treeId AND atMillis >= :sinceMillis")
    suspend fun feedRecords(treeId: Int, sinceMillis: Long): List<FeedRecordEntity>

    @Query("DELETE FROM feed_event WHERE treeId = :treeId")
    suspend fun deleteFeedRecords(treeId: Int)

    @Query("SELECT * FROM new_email WHERE treeId = :treeId")
    suspend fun newEmails(treeId: Int): List<NewEmailEntity>

    @Upsert
    suspend fun saveNewEmail(entity: NewEmailEntity)

    @Query("DELETE FROM new_email WHERE treeId = :treeId AND gedcomId = :gedcomId")
    suspend fun deleteNewEmail(treeId: Int, gedcomId: String)

    @Query("DELETE FROM new_email WHERE treeId = :treeId")
    suspend fun deleteNewEmails(treeId: Int)

    @Upsert
    suspend fun saveDroppedProfile(entity: DroppedProfileEntity)

    @Query("SELECT * FROM dropped_profile WHERE treeId = :treeId")
    suspend fun droppedProfiles(treeId: Int): List<DroppedProfileEntity>

    @Query("SELECT gedcomId, CAST(geniUpdatedAt AS INTEGER) AS seconds FROM link WHERE treeId = :treeId AND geniId LIKE 'profile-%' AND orphaned = 0 " +
            "AND geniUpdatedAt IS NOT NULL AND CAST(geniUpdatedAt AS INTEGER) >= :sinceSeconds")
    suspend fun updatedOnGeni(treeId: Int, sinceSeconds: Long): List<GeniUpdateRow>

    @Upsert
    suspend fun saveDeletedMedia(entity: DeletedMediaEntity)

    @Query("SELECT geniId FROM deleted_media WHERE treeId = :treeId")
    suspend fun deletedMedia(treeId: Int): List<String>

    @Query("DELETE FROM deleted_media WHERE treeId = :treeId")
    suspend fun forgetDeletedMedia(treeId: Int)

    @Query("DELETE FROM dropped_profile WHERE treeId = :treeId")
    suspend fun deleteDroppedProfiles(treeId: Int)
}

@Database(entities = [GeniTreeEntity::class, GeniLinkEntity::class, UploadJobEntity::class, PhotoLinkEntity::class, FeedRecordEntity::class, NewEmailEntity::class, DroppedProfileEntity::class, DeletedMediaEntity::class], version = 12, exportSchema = false)
abstract class SyncDatabase : RoomDatabase() {
    abstract fun dao(): SyncDao

    companion object {
        /** Version 2: upload jobs and the verified hash of links. Existing links keep their snapshots. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `link` ADD COLUMN `verifiedHash` INTEGER")
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `job` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `treeId` INTEGER NOT NULL, " +
                            "`key` TEXT NOT NULL, `kind` TEXT NOT NULL, `geniId` TEXT, `personGedcomId` TEXT, `familyGedcomId` TEXT, " +
                            "`anchors` TEXT NOT NULL, `params` TEXT NOT NULL, `label` TEXT NOT NULL, `localHash` INTEGER NOT NULL, " +
                            "`state` TEXT NOT NULL, `error` TEXT, `version` INTEGER NOT NULL)"
                )
                connection.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_job_treeId_key` ON `job` (`treeId`, `key`)")
            }
        }

        /** Version 3: links of records deleted locally are marked, so a reused GEDCOM ID is not taken for them. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `link` ADD COLUMN `orphaned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Version 4: links between Geni photos and GEDCOM media records. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_link` (`treeId` INTEGER NOT NULL, `geniProfileId` TEXT NOT NULL, " +
                            "`geniPhotoId` TEXT NOT NULL, `gedcomMediaId` TEXT, `isMain` INTEGER NOT NULL, `marker` TEXT, " +
                            "`fileName` TEXT, `state` TEXT NOT NULL, PRIMARY KEY(`treeId`, `geniProfileId`, `geniPhotoId`))"
                )
            }
        }

        /** Version 5: the Geni account that confirmed a delete job; jobs from before stay null and need a new confirmation. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `job` ADD COLUMN `confirmedByProfileId` TEXT")
            }
        }

        /** Version 6: the Geni account that owns a tree; trees from before are owned by their root's account. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `tree` ADD COLUMN `ownerGeniId` TEXT NOT NULL DEFAULT ''")
                connection.execSQL("UPDATE `tree` SET `ownerGeniId` = `rootGeniId`")
            }
        }

        /** Version 7: events of the Home feed that the tree cannot tell (profiles created on Geni, people who left the tree). */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `feed_event` (`treeId` INTEGER NOT NULL, `kind` TEXT NOT NULL, `geniId` TEXT NOT NULL, " +
                            "`gedcomId` TEXT, `name` TEXT, `atMillis` INTEGER NOT NULL, PRIMARY KEY(`treeId`, `kind`, `geniId`))"
                )
            }
        }

        /** Version 8: how an upload job's params were made; jobs queued before places were structured are format 0. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `job` ADD COLUMN `paramsFormat` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Version 9: the email typed for a new relative waits here until the add that creates the profile is sent. */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `new_email` (`treeId` INTEGER NOT NULL, `gedcomId` TEXT NOT NULL, `email` TEXT NOT NULL, " +
                            "PRIMARY KEY(`treeId`, `gedcomId`))"
                )
            }
        }

        /** Version 10: identifies the original local person for relative adds. Old links retain their previous matching rules. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE `link` ADD COLUMN `addIdentity` TEXT")
            }
        }

        /** Version 11: profiles removed from the device or deleted on Geni, which loads of relatives skip. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `dropped_profile` (`treeId` INTEGER NOT NULL, `geniId` TEXT NOT NULL, `why` TEXT NOT NULL, " +
                            "PRIMARY KEY(`treeId`, `geniId`))"
                )
            }
        }

        /** Version 12: photos, documents and videos deleted on Geni. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    "CREATE TABLE IF NOT EXISTS `deleted_media` (`treeId` INTEGER NOT NULL, `geniId` TEXT NOT NULL, PRIMARY KEY(`treeId`, `geniId`))"
                )
            }
        }

        /** Every migration, in order: the app and the tests open the database with this same list. */
        val MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
    }
}

/** Sync store in the Room database geni_sync.db. */
class RoomSyncStore(private val dao: SyncDao) : SyncStore {

    constructor(context: Context) : this(
        Room.databaseBuilder(context.applicationContext, SyncDatabase::class.java, "geni_sync.db")
            .addMigrations(*SyncDatabase.MIGRATIONS).build().dao()
    )

    override suspend fun tree(treeId: Int) = dao.tree(treeId)?.let { GeniTreeInfo(it.treeId, it.rootGeniId, it.prefetchDepth, it.ownerGeniId) }

    override suspend fun saveTree(info: GeniTreeInfo) = dao.saveTree(GeniTreeEntity(info.treeId, info.rootGeniId, info.prefetchDepth, info.ownerGeniId))
    override suspend fun updateRoot(treeId: Int, oldRoot: String, newRoot: String) = dao.updateRoot(treeId, oldRoot, newRoot) > 0

    override suspend fun trees() = dao.trees().map { GeniTreeInfo(it.treeId, it.rootGeniId, it.prefetchDepth, it.ownerGeniId) }

    override suspend fun link(treeId: Int, geniId: String) = dao.link(treeId, geniId)?.toLink()

    override suspend fun links(treeId: Int) = dao.links(treeId).map { it.toLink() }

    override suspend fun unionLinks(treeId: Int) = dao.unionLinks(treeId).map { it.toLink() }

    override suspend fun saveLinks(links: List<GeniLink>) = dao.saveLinks(links.map {
        GeniLinkEntity(it.treeId, it.geniId, it.gedcomId, it.fullyLoaded, it.geniUpdatedAt, it.snapshot, it.loadedAtMillis, it.verifiedHash, it.orphaned, it.addIdentity)
    })

    override suspend fun linkByGedcomId(treeId: Int, gedcomId: String) = dao.linkByGedcomId(treeId, gedcomId)?.toLink()

    override suspend fun deleteLink(treeId: Int, geniId: String) = dao.deleteLink(treeId, geniId)

    override suspend fun setVerifiedHash(treeId: Int, geniId: String, gedcomId: String, snapshot: String?, hash: Int) =
        dao.setVerifiedHash(treeId, geniId, gedcomId, snapshot, hash) > 0

    override suspend fun updateSnapshot(treeId: Int, geniId: String, expected: String?, snapshot: String, geniUpdatedAt: String?) =
        dao.updateSnapshot(treeId, geniId, expected, snapshot, geniUpdatedAt) > 0

    override suspend fun setOrphaned(treeId: Int, geniId: String, orphaned: Boolean) = dao.setOrphaned(treeId, geniId, orphaned)

    override suspend fun photoLinks(treeId: Int) = dao.photoLinks(treeId).map { it.toPhotoLink() }

    override suspend fun photoLinks(treeId: Int, geniProfileId: String) = dao.photoLinks(treeId, geniProfileId).map { it.toPhotoLink() }

    override suspend fun savePhotoLink(link: PhotoLink) = dao.savePhotoLink(
        PhotoLinkEntity(link.treeId, link.geniProfileId, link.geniPhotoId, link.gedcomMediaId, link.isMain, link.marker, link.fileName, link.state.name)
    )

    override suspend fun deletePhotoLink(treeId: Int, geniProfileId: String, geniPhotoId: String) =
        dao.deletePhotoLink(treeId, geniProfileId, geniPhotoId)

    override suspend fun saveFeedRecords(records: List<FeedRecord>, keepSinceMillis: Long) {
        dao.saveFeedRecords(records.map { FeedRecordEntity(it.treeId, it.kind.name, it.geniId, it.gedcomId, it.name, it.atMillis) })
        dao.pruneFeedRecords(keepSinceMillis)
    }

    override suspend fun feedRecords(treeId: Int, sinceMillis: Long) = dao.feedRecords(treeId, sinceMillis).mapNotNull { row ->
        // A kind written by a newer build is skipped, not a crash
        FeedRecordKind.entries.firstOrNull { it.name == row.kind }?.let { FeedRecord(row.treeId, it, row.geniId, row.gedcomId, row.name, row.atMillis) }
    }

    override suspend fun newEmails(treeId: Int) = dao.newEmails(treeId).associate { it.gedcomId to it.email }

    override suspend fun saveNewEmail(treeId: Int, gedcomId: String, email: String?) {
        if (email.isNullOrBlank()) dao.deleteNewEmail(treeId, gedcomId) else dao.saveNewEmail(NewEmailEntity(treeId, gedcomId, email))
    }

    override suspend fun dropProfile(treeId: Int, geniId: String, why: FeedRecordKind) = dao.saveDroppedProfile(DroppedProfileEntity(treeId, geniId, why.name))

    override suspend fun droppedProfiles(treeId: Int) = dao.droppedProfiles(treeId).associate { row ->
        row.geniId to (FeedRecordKind.entries.firstOrNull { it.name == row.why } ?: FeedRecordKind.REMOVED_FROM_DEVICE)
    }

    override suspend fun updatedOnGeni(treeId: Int, sinceMillis: Long) =
        dao.updatedOnGeni(treeId, sinceMillis / 1000).associate { it.gedcomId to it.seconds * 1000 }

    override suspend fun saveDeletedMedia(treeId: Int, geniId: String) = dao.saveDeletedMedia(DeletedMediaEntity(treeId, geniId))

    override suspend fun deletedMedia(treeId: Int) = dao.deletedMedia(treeId).toSet()

    override suspend fun deleteTree(treeId: Int) {
        dao.forgetDeletedMedia(treeId)
        dao.deleteDroppedProfiles(treeId)
        dao.deleteNewEmails(treeId)
        dao.deleteFeedRecords(treeId)
        dao.deletePhotoLinks(treeId)
        dao.deleteJobs(treeId)
        dao.deleteLinks(treeId)
        dao.deleteTreeRow(treeId)
    }

    override suspend fun jobs(treeId: Int) = dao.jobs(treeId).map { it.toJob() }

    override suspend fun allJobs() = dao.allJobs().map { it.toJob() }

    override fun observeJobs(): Flow<List<UploadJob>> = dao.observeJobs().map { list -> list.map { it.toJob() } }

    override suspend fun saveJob(job: UploadJob): Long {
        val rowId = dao.saveJob(job.toEntity())
        if (job.id != 0L) return job.id // Upsert returns -1 when it updates
        // A new job whose key is taken: the upsert fell back to updating ID 0 and stored nothing
        check(rowId > 0) { "Job ${job.key} of tree ${job.treeId} already exists" }
        return rowId
    }

    override suspend fun deleteJob(id: Long) = dao.deleteJob(id)

    override suspend fun deleteJobIfVersion(id: Long, version: Int) = dao.deleteJobIfVersion(id, version) > 0

    private fun PhotoLinkEntity.toPhotoLink() =
        PhotoLink(treeId, geniProfileId, geniPhotoId, gedcomMediaId, isMain, marker, fileName, PhotoState.valueOf(state))

    private fun GeniLinkEntity.toLink() = GeniLink(treeId, geniId, gedcomId, fullyLoaded, geniUpdatedAt, snapshot, loadedAtMillis, verifiedHash, orphaned, addIdentity)

    private val gson = Gson()
    private val anchorsType = object : TypeToken<List<String>>() {}.type
    private val paramsType = object : TypeToken<List<List<String>>>() {}.type

    private fun UploadJob.toEntity() = UploadJobEntity(
        id, treeId, key, kind.name, geniId, personGedcomId, familyGedcomId,
        gson.toJson(anchors), gson.toJson(params.map { listOf(it.first, it.second) }),
        label, localHash, state.name, error, version, confirmedByProfileId, paramsFormat
    )

    private fun UploadJobEntity.toJob() = UploadJob(
        id, treeId, key, JobKind.valueOf(kind), geniId, personGedcomId, familyGedcomId,
        gson.fromJson<List<String>>(anchors, anchorsType),
        gson.fromJson<List<List<String>>>(params, paramsType).map { it[0] to it[1] },
        label, localHash, JobState.valueOf(state), error, version, confirmedByProfileId, paramsFormat
    )
}
