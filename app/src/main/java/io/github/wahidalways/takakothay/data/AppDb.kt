package io.github.wahidalways.takakothay.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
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
import io.github.wahidalways.takakothay.core.EntryKind
import kotlinx.coroutines.flow.Flow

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

data class SmsCount(val senderId: String, val status: String, val n: Int)

data class EntryLine(
    val id: Long,
    val direction: Direction,
    val type: EntryKind,
    val amountMinor: Long,
    val currency: String,
    val occurredAt: Long,
    val senderId: String,
    val who: String?,
)

/** An account with what setup's accounts step shows: how many SMS made entries, and the newest balance one gave. */
data class AccountLine(@Embedded val account: AccountRow, val sms: Int, val balanceMinor: Long?, val balanceAt: Long?)

/** When a SIM's first and last SMS for an account were sent. */
data class SimSpan(val subId: Int, val first: Long, val last: Long)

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

    /** Money SMS per sender, for "Found 532 money SMS" (flow A1 step 4): entries and Unread ones. */
    @Query("SELECT senderId, status, COUNT(*) AS n FROM sms_message WHERE status IN ('entry', 'unread') GROUP BY senderId, status")
    suspend fun moneySmsCounts(): List<SmsCount>

    /** When each money SMS was sent, for the bars a month. */
    @Query("SELECT sentAt FROM sms_message WHERE status IN ('entry', 'unread')")
    suspend fun moneySmsTimes(): List<Long>

    /** The plain list (M1.6, until the Entries tab): newest first, hidden and deleted ones out, a pair shown once as its debit (R24). */
    @Query(
        """SELECT e.id, e.direction, e.type, e.amountMinor, e.currency, e.occurredAt, a.senderId,
           COALESCE(p.name, NULLIF(r.name, ''), r.`key`) AS who
           FROM entry e JOIN account a ON a.id = e.accountId
           LEFT JOIN receiver r ON r.id = e.receiverId LEFT JOIN person p ON p.id = r.personId
           WHERE e.hiddenAt IS NULL AND e.deletedAt IS NULL AND NOT (e.pairEntryId IS NOT NULL AND e.direction = 'in')
           ORDER BY e.occurredAt DESC""",
    )
    fun entryLines(): Flow<List<EntryLine>>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun account(id: Long): AccountRow?

    @Insert
    suspend fun insertAccount(row: AccountRow): Long

    @Query("SELECT * FROM account WHERE senderId = :senderId AND kind = :kind AND numberTail = :numberTail ORDER BY id")
    suspend fun accountsLike(senderId: String, kind: String, numberTail: String): List<AccountRow>

    @Update
    suspend fun updateAccount(row: AccountRow)

    @Query("SELECT s.subId AS subId, MIN(s.sentAt) AS `first`, MAX(s.sentAt) AS `last` FROM entry e JOIN sms_message s ON s.id = e.smsId WHERE e.accountId = :accountId AND s.subId IS NOT NULL GROUP BY s.subId ORDER BY `first`")
    suspend fun simSpans(accountId: Long): List<SimSpan>

    @Query("UPDATE entry SET accountId = :to WHERE accountId = :from AND smsId IN (SELECT id FROM sms_message WHERE subId = :subId)")
    suspend fun moveSim(from: Long, to: Long, subId: Int)

    /** Setup's "Which of these are yours?", the busiest first. The balance is the newest entry's until M2.1 keeps it (R12). */
    @Query(
        """SELECT a.*, (SELECT COUNT(*) FROM entry e WHERE e.accountId = a.id AND e.smsId IS NOT NULL) AS sms, b.balanceAfterMinor AS balanceMinor, b.occurredAt AS balanceAt
           FROM account a LEFT JOIN entry b ON b.id =
             (SELECT id FROM entry WHERE accountId = a.id AND balanceAfterMinor IS NOT NULL ORDER BY occurredAt DESC, id DESC LIMIT 1)
           WHERE a.kind != 'cash' ORDER BY sms DESC, a.id""",
    )
    suspend fun accountLines(): List<AccountLine>

    @Query("UPDATE account SET isOwn = (id IN (:ids)) WHERE kind != 'cash'")
    suspend fun setOwnAccounts(ids: Set<Long>)

    @Query("SELECT id FROM account WHERE isOwn = 1")
    suspend fun ownAccountIds(): List<Long>

    @Query("SELECT id FROM account WHERE kind = 'cash'")
    suspend fun cashWalletId(): Long?

    /** When the Cash wallet started: older cash outs were spent before anyone counted. */
    @Query("SELECT MIN(countedAt) FROM cash_count")
    suspend fun cashStartedAt(): Long?

    @Insert
    suspend fun insertCashCount(row: CashCountRow): Long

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
