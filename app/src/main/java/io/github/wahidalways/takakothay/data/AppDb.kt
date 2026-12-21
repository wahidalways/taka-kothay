package io.github.wahidalways.takakothay.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.Direction

@Database(
    entities = [
        AccountRow::class, SmsRow::class, EntryRow::class, ReceiverRow::class, ReceiverRuleRow::class,
        CategoryRow::class, CycleRow::class, CashCountRow::class, PersonRow::class,
    ],
    version = 1,
)
@TypeConverters(Words::class)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        /** The app's database; [name] null gives one in memory, for tests. Never the destructive fallback (08, Q6). */
        fun open(context: Context, name: String? = "taka-kothay.db"): AppDb =
            (if (name == null) Room.inMemoryDatabaseBuilder(context, AppDb::class.java) else Room.databaseBuilder(context, AppDb::class.java, name))
                .addCallback(Starter)
                .build()
    }

    /** R13's starter categories, made with the database. Colours by name; the ones without their own take Other's grey (08). */
    private object Starter : Callback() {
        private val OWN_COLOUR = setOf("food", "groceries", "transport", "bills", "shopping", "family", "other")

        override fun onCreate(db: SupportSQLiteDatabase) {
            Category.STARTER.forEach { key ->
                db.execSQL("INSERT INTO category (builtInKey, name, colour) VALUES (?, '', ?)", arrayOf(key, if (key in OWN_COLOUR) key else "other"))
            }
        }
    }
}

@Dao
interface MoneyDao {
    @Query("SELECT id FROM sms_message WHERE fingerprint = :fingerprint")
    suspend fun smsId(fingerprint: String): Long?

    @Insert
    suspend fun insertSms(row: SmsRow): Long

    @Query("SELECT COUNT(*) FROM sms_message")
    suspend fun smsCount(): Int

    /** The Unread and Ignored lists, and the fakes (R8, R9, R59). */
    @Query("SELECT * FROM sms_message WHERE status = :status ORDER BY statusAt")
    suspend fun smsWith(status: String): List<SmsRow>

    @Query("SELECT id FROM account WHERE senderId = :senderId AND kind = :kind AND numberTail = :numberTail AND subId = :subId")
    suspend fun accountId(senderId: String, kind: String, numberTail: String, subId: String): Long?

    @Insert
    suspend fun insertAccount(row: AccountRow): Long

    @Query("SELECT id FROM account WHERE isOwn = 1")
    suspend fun ownAccountIds(): List<Long>

    @Query("SELECT id FROM account WHERE kind = 'cash'")
    suspend fun cashWalletId(): Long?

    @Query("SELECT id FROM entry WHERE accountId = :accountId AND trxId = :trxId AND direction = :direction")
    suspend fun entryByTrx(accountId: Long, trxId: String, direction: Direction): Long?

    @Query("SELECT * FROM entry WHERE accountId = :accountId AND direction = :direction AND amountMinor = :amountMinor AND smsId IS NOT NULL AND occurredAt BETWEEN :from AND :to")
    suspend fun smsEntriesNear(accountId: Long, direction: Direction, amountMinor: Long, from: Long, to: Long): List<EntryRow>

    @Query("SELECT * FROM entry WHERE occurredAt BETWEEN :from AND :to")
    suspend fun entriesBetween(from: Long, to: Long): List<EntryRow>

    @Query("SELECT * FROM entry WHERE receiverId = :receiverId")
    suspend fun entriesOf(receiverId: Long): List<EntryRow>

    @Query("SELECT * FROM entry WHERE id = :id")
    suspend fun entry(id: Long): EntryRow?

    @Query("SELECT COUNT(*) FROM entry")
    suspend fun entryCount(): Int

    @Insert
    suspend fun insertEntry(row: EntryRow): Long

    @Update
    suspend fun updateEntries(rows: List<EntryRow>)

    @Query("SELECT id FROM receiver WHERE `key` = :key")
    suspend fun receiverId(key: String): Long?

    @Query("SELECT * FROM receiver WHERE id = :id")
    suspend fun receiver(id: Long): ReceiverRow?

    @Insert
    suspend fun insertReceiver(row: ReceiverRow): Long

    @Update
    suspend fun updateReceiver(row: ReceiverRow)

    /** How a receiver shows: its person's name (R16), else the shop's name, else its key. */
    @Query("SELECT COALESCE(p.name, NULLIF(r.name, ''), r.`key`) FROM receiver r LEFT JOIN person p ON p.id = r.personId WHERE r.id = :id")
    suspend fun receiverLabel(id: Long): String?

    @Query("SELECT * FROM receiver_rule WHERE receiverId = :receiverId")
    suspend fun rule(receiverId: Long): ReceiverRuleRow?

    @Upsert
    suspend fun upsertRule(row: ReceiverRuleRow)

    @Query("SELECT id FROM category WHERE builtInKey = :key")
    suspend fun builtInCategory(key: String): Long?

    @Insert
    suspend fun insertPerson(row: PersonRow): Long

    @Query("UPDATE person SET name = :name WHERE id = :id")
    suspend fun renamePerson(id: Long, name: String)
}
