package io.github.wahidalways.takakothay.sync

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import java.security.MessageDigest

/** What was last sent of one record: a hash (SHA-256, in hex), never the record itself. */
@Entity(tableName = "sync_sent", primaryKeys = ["kind", "id"])
data class SentRow(val kind: String, val id: String, val hash: String)

/** What the browser hasn't got yet: records that are [new] or differ, and those that are [gone]. */
data class Changes(val new: List<Record>, val gone: List<SentRow>) {
    val none: Boolean get() = new.isEmpty() && gone.isEmpty()
}

@Dao
interface SentDao {
    @Query("SELECT * FROM sync_sent")
    suspend fun all(): List<SentRow>

    @Upsert
    suspend fun put(rows: List<SentRow>)

    @Delete
    suspend fun drop(rows: List<SentRow>)

    @Transaction
    suspend fun sent(new: List<SentRow>, gone: List<SentRow>) {
        put(new)
        drop(gone)
    }
}

/** What was sent, in a file of its own, so it's never in a backup and a restore needs no special care (13 section 5). */
@Database(entities = [SentRow::class], version = 1)
abstract class SyncDb : RoomDatabase() {
    protected abstract fun dao(): SentDao

    /** [all] is every record there is now. */
    suspend fun changes(all: List<Record>): Changes {
        val sent = dao().all().associateBy { it.kind to it.id }
        return Changes(all.filter { sent[it.kind to it.id]?.hash != it.hash() }, (sent - all.map { it.kind to it.id }.toSet()).values.toList())
    }

    /** Only once these are really sent. */
    suspend fun sent(changes: Changes) = dao().sent(changes.new.map { SentRow(it.kind, it.id, it.hash()) }, changes.gone)

    companion object {
        /** [name] null gives one in memory, for tests. */
        fun open(context: Context, name: String? = "sync.db"): SyncDb =
            (if (name == null) Room.inMemoryDatabaseBuilder(context, SyncDb::class.java) else Room.databaseBuilder(context, SyncDb::class.java, name)).build()
    }
}

private fun Record.hash() = MessageDigest.getInstance("SHA-256").digest(json.toByteArray()).joinToString("") { "%02x".format(it) }
