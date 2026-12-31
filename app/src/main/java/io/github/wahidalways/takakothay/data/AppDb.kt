package io.github.wahidalways.takakothay.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Ignore
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.AutoMigrationSpec
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.wahidalways.takakothay.core.Balance
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Move
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.waits
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** One more for each change to a table, with its migration (08). */
internal const val VERSION = 22

@Database(
    entities = [
        AccountRow::class, SmsRow::class, EntryRow::class, ReceiverRow::class, ReceiverRuleRow::class,
        CategoryRow::class, CycleRow::class, CashCountRow::class, PersonRow::class, CardRow::class, LoanRow::class, LoanNoteRow::class,
        BillRow::class, BillPaymentRow::class, DailyCostRow::class, DailyPartRow::class, DailyDayRow::class, DayOffRow::class, HolidayChoiceRow::class, GoalRow::class, GoalPutRow::class, GoalMonthRow::class, EventRow::class, EntryEventRow::class,
    ],
    version = VERSION,
    autoMigrations = [AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4), AutoMigration(4, 5), AutoMigration(5, 6), AutoMigration(6, 7, AppDb.AddSaved::class), AutoMigration(7, 8), AutoMigration(8, 9), AutoMigration(9, 10), AutoMigration(10, 11), AutoMigration(11, 12), AutoMigration(12, 13), AutoMigration(13, 14, AppDb.SentIsNotIncome::class), AutoMigration(14, 15, AppDb.MoreCategories::class), AutoMigration(15, 16), AutoMigration(16, 17), AutoMigration(17, 18, AppDb.AddMoneyIsYours::class), AutoMigration(18, 19), AutoMigration(19, 20), AutoMigration(20, 21), AutoMigration(21, 22, AppDb.Meals::class)],
    // category.offAt; card and entry.cardId; entry.apart; loan, entry.known and receiver.income; entry.salaryFor; account.forSpending and the category Saved or invested; bill and bill_payment; bill.saving; the daily costs; loan.personId can be empty and loan_note; loan_note.entryId; bill.remind; receiver.own; entry.fromSaved, bill.kindId, daily_part, daily_cost_day.more and the closer categories; category.limitMinor, goal and goal_put; goal.fromMonth and goal_month; goal.ownMinor; event_tag and entry_tag; entry.paysFor, loan_note.paysFor, daily_cost.place and daily_part.sometimes
)
@TypeConverters(Words::class)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): MoneyDao

    companion object {
        /**
         * The app's database; [name] null gives one in memory, for tests. Never the destructive fallback (08, Q6).
         * An upgrade runs here, after a copy; if it fails, this throws and both the database and the copy stay.
         */
        fun open(context: Context, name: String? = "taka-kothay.db"): AppDb {
            if (name == null) return Room.inMemoryDatabaseBuilder(context, AppDb::class.java).addCallback(Starter).build()
            val file = context.getDatabasePath(name)
            copyBeforeUpgrade(file, VERSION)
            val db = Room.databaseBuilder(context, AppDb::class.java, name).addCallback(Starter).build()
            try {
                db.openHelper.writableDatabase
            } catch (e: Exception) {
                db.close()
                throw e
            }
            upgradeCopy(file).deleteRecursively()
            return db
        }
    }

    /** A phone from before version 7 gets the category too. */
    class AddSaved : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = addStarter(db, "saved")
    }

    /** Calling someone's money income once marked what you'd sent them too. That goes back to waiting for your answer. */
    class SentIsNotIncome : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL("UPDATE entry SET countAs = 'spent', known = 0 WHERE direction = 'out' AND countAs = 'in'")
    }

    /** The closer categories, but none you had made yourself. */
    class MoreCategories : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = addLater(db, Category.LATER)
    }

    class Meals : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = addLater(db, Category.MEALS)
    }

    /** Money a card or bank put into your own wallet was once spending, when the wallet's own SMS didn't come (R24). What you sorted yourself stays. */
    class AddMoneyIsYours : AutoMigrationSpec {
        override fun onPostMigrate(db: SupportSQLiteDatabase) = db.execSQL(
            "UPDATE entry SET type = 'add_money', countAs = 'transfer' WHERE direction = 'out' AND countAs = 'spent' AND pairEntryId IS NULL AND categoryId IS NULL AND known = 0 AND apart = 0 AND source = 'sms' AND " +
                "(type IN ('card_purchase', 'payment') AND receiverId IN (SELECT id FROM receiver WHERE `key` LIKE '%add%money%') OR type = 'transfer' AND smsId IN (SELECT id FROM sms_message WHERE body LIKE '%debited (Add Money)%'))",
        )
    }

    /** R13's starter categories, made with the database. Colours by name; the ones without their own take Other's grey (08). */
    private object Starter : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) = Category.STARTER.forEach { addStarter(db, it) }
    }
}

private val OWN_COLOUR = setOf("food", "groceries", "transport", "bills", "shopping", "family", "other")

private fun addStarter(db: SupportSQLiteDatabase, key: String) =
    db.execSQL("INSERT INTO category (builtInKey, name, colour) VALUES (?, '', ?)", arrayOf(key, if (key in OWN_COLOUR) key else "other"))

private fun addLater(db: SupportSQLiteDatabase, later: Map<String, List<String>>) {
    // Keyboards type a Bangla letter with a dot in two ways
    fun plain(name: String) = Normalizer.normalize(name.trim().lowercase(), Normalizer.Form.NFC)
    val yours = db.query("SELECT name FROM category WHERE deletedAt IS NULL").use { all -> buildSet { while (all.moveToNext()) add(plain(all.getString(0))) } }
    later.forEach { (key, names) -> if (names.none { plain(it) in yours }) addStarter(db, key) }
}

data class SmsCount(val senderId: String, val status: String, val n: Int)

/** One entry with what its page shows (R20): the SMS it came from, who it went to, and that receiver's rule (R14). */
data class EntryParts(
    @Embedded val entry: EntryRow,
    @Relation(parentColumn = "smsId", entityColumn = "id") val sms: SmsRow?,
    @Relation(parentColumn = "receiverId", entityColumn = "id") val receiver: ReceiverRow?,
    @Relation(parentColumn = "receiverId", entityColumn = "receiverId") val rule: ReceiverRuleRow?,
)

/** What [MoneyDao.entryLines] leaves out of one side of an entry. [shownId] is the row the list has for it: a pair's debit. */
data class EntryDetail(val shownId: Long, val accountId: Long, val trxId: String?, val balanceAfterMinor: Long?, val senderId: String?, val body: String?, val sentAt: Long?)

/** One row of the Entries list. A pair (R24) is one row, its debit, with what arrived, both fees and what went missing on the way as one, and the account the money reached. */
data class EntryLine(
    val id: Long,
    val direction: Direction,
    val type: EntryKind,
    val countAs: CountAs,
    val amountMinor: Long,
    val currency: String,
    val feeMinor: Long,
    val occurredAt: Long,
    val accountId: Long,
    /** The Cash wallet of a cash out, or a pair's other account. Empty once the entry no longer counts as a transfer. */
    val otherAccountId: Long?,
    /** What a pair's other side is. */
    val otherType: EntryKind?,
    val who: String?,
    /** What the receiver is filed under: a number's 11 digits, or the shop's name in capitals. */
    val receiverKey: String?,
    /** Empty unless it counts as spent; the entry itself remembers it, for when a transfer is spending after all. */
    val categoryId: Long?,
    val note: String,
    val hiddenAt: Long?,
    /** You called it income. */
    val known: Boolean = false,
    /** The loan it's part of while it counts as one (R37). [who] is then its person. Paid back with none, it's for a loan you never wrote down. */
    val loanId: Long? = null,
    val loanSide: LoanSide? = null,
    val isSalary: Boolean = false,
    val salaryFor: String? = null,
    /** Its SMS calls it a salary. */
    val saysSalary: Boolean = false,
    /** Put into savings, a DPS or an investment, so not Spent. */
    val saved: Boolean = false,
    val receiverId: Long? = null,
    /** What the entry itself names while it's part of a loan: the shop, when you paid there for someone else. */
    val shop: String? = null,
    /** What the others owe you of it, when you split it (R73). Of money that came in, what was never yours (R77). */
    val splitMinor: Long = 0,
    /** Paid out of what you put by. */
    val fromSaved: Boolean = false,
    /** What was really paid, in its own currency, once you said the taka (R63). */
    val paidMinor: Long? = null,
    val paidCurrency: String? = null,
    /** Its receipt photo's file (R41), so an open entry sees one come and go. */
    val photoFile: String = "",
    /** The events it's in (R55), as "3,8". */
    val events: String? = null,
    /** Which money of its loan it's back for ([EntryRow.paysFor]). */
    val paysFor: Long? = null,
    /** Your own money in an investment return ([EntryRow.backMinor]). */
    val backMinor: Long? = null,
) {
    val eventIds: Set<Long> get() = events?.split(',')?.map(String::toLong)?.toSet().orEmpty()

    /** Kept, as every sum asks each entry for it. */
    @Ignore val day: LocalDate = Instant.ofEpochMilli(occurredAt).dhakaDate()

    val paired: Boolean get() = otherType != null

    /** Not sorted yet, so in no total: see `:core`'s [io.github.wahidalways.takakothay.core.waits]. */
    val waits: Boolean get() = waits(type, countAs, if (direction == Direction.OUT) categoryId != null else known)

    /** Money back for something you bought: Spent's own way round (R68). */
    val refund: Boolean get() = countAs == CountAs.SPENT && direction == Direction.IN

    /** What it adds to Spent once it counts there: only your own share of one you split. */
    val spentMinor: Long get() = if (refund) -amountMinor else amountMinor - splitMinor

    /** What it adds to Earned once it counts there: what was yours before isn't earned again. */
    val earnedMinor: Long get() = amountMinor - splitMinor - (backMinor ?: 0)

    /** Your salary, or money that came and you haven't said what it is: with your salary hidden, its amount is too (R42). */
    val maybeSalary: Boolean get() = isSalary || direction == Direction.IN && waits
}

/** [EntryLine.maybeSalary], for an entry on its own. */
val EntryRow.maybeSalary: Boolean get() = isSalary || direction == Direction.IN && waits(type, countAs, known)

/** A loan with its person's name, once it has one. */
data class LoanLine(val id: Long, val side: LoanSide, val who: String?)

/** An account with what setup's accounts step and Settings show: how many SMS made entries, and its balance. */
data class AccountLine(val account: AccountRow, val sms: Int, val balance: Balance?)

/** A receiver with a rule or a name, as Settings lists it (R14, R16). [categoryId] is empty without a rule, and [deletedAt] is the rule's. */
data class RuleLine(val receiverId: Long, val key: String, val who: String, val named: Boolean, val categoryId: Long?, val deletedAt: Long?, val entries: Int)

/**
 * What the cards and balances ask (R25, R60): every card, the gaps nobody settled yet, and when setup ended. Gaps from
 * before that wait on their account's page, as months of them at once would bury what's new (my call).
 */
data class Checks(
    val cards: List<CardRow>, val gaps: List<Gap>, val startedAt: Long, val moves: List<Move> = emptyList(),
    /** What each of your banks and wallets holds, as far as its SMS say, and your cash (R29). */
    val balances: Map<Long, Balance> = emptyMap(), val cashMinor: Long = 0,
    /** When you last counted your cash (R22). */
    val countedAt: Long = 0,
    /** What that count found gone with nothing written about it. */
    val unwrittenMinor: Long = 0,
) {
    val newGaps: List<Gap> get() = gaps.filter { it.to.toEpochMilli() >= startedAt }
}

data class ByHand(val id: Long, val occurredAt: Long, val amountMinor: Long)

/** When a SIM's first and last SMS for an account were sent. */
data class SimSpan(val subId: Int, val first: Long, val last: Long)

@Dao
interface MoneyDao {
    @Query("SELECT id FROM sms_message WHERE fingerprint = :fingerprint")
    suspend fun smsId(fingerprint: String): Long?

    @Insert
    suspend fun insertSms(row: SmsRow): Long

    /** The entries only you know of, to tell which a backup hasn't got. */
    @Query("SELECT id, occurredAt, amountMinor FROM entry WHERE source = 'hand' AND smsId IS NULL AND deletedAt IS NULL")
    suspend fun byHand(): List<ByHand>

    @Query("SELECT COUNT(*) FROM sms_message")
    suspend fun smsCount(): Int

    /** What SMS told that isn't counted: after setup's own reading, that's the days you had typed yourself. */
    @Query("SELECT COUNT(*) FROM entry WHERE source = 'sms' AND hiddenAt IS NOT NULL AND deletedAt IS NULL")
    suspend fun hiddenFromSms(): Int

    /** The Unread and Ignored lists, and the fakes (R8, R9, R59). */
    @Query("SELECT * FROM sms_message WHERE status = :status ORDER BY statusAt")
    suspend fun smsWith(status: String): List<SmsRow>

    /** Money SMS per sender, for "Found 532 money SMS" (flow A1 step 4): entries and Unread ones. */
    @Query("SELECT senderId, status, COUNT(*) AS n FROM sms_message WHERE status IN ('entry', 'unread') GROUP BY senderId, status")
    suspend fun moneySmsCounts(): List<SmsCount>

    /** When each money SMS was sent, for the bars a month. */
    @Query("SELECT sentAt FROM sms_message WHERE status IN ('entry', 'unread')")
    suspend fun moneySmsTimes(): List<Long>

    /** The newest money SMS, so Settings can say when it last read one. */
    @Query("SELECT * FROM sms_message WHERE status IN ('entry', 'unread') ORDER BY sentAt DESC LIMIT 1")
    fun newestSms(): Flow<SmsRow?>

    /**
     * The Entries list: your own accounts, newest first, hidden ones included for their own list.
     * A deleted category's entries keep it, and show and count as Other until it's restored (R13).
     * shortcut: reads every cycle at once, fine for a few thousand entries; page it if a phone with many years gets slow.
     */
    @Query(
        """SELECT e.id, e.direction, e.type, e.countAs, COALESCE(o.amountMinor, e.amountMinor) AS amountMinor, e.currency,
           CASE WHEN e.paidMinor IS NULL THEN COALESCE(e.feeMinor, 0) ELSE 0 END + COALESCE(o.feeMinor, 0) + e.amountMinor - COALESCE(o.amountMinor, e.amountMinor) AS feeMinor,
           e.occurredAt, e.accountId, CASE WHEN e.countAs = 'transfer' THEN COALESCE(e.counterAccountId, o.accountId) END AS otherAccountId, o.type AS otherType,
           COALESCE(lp.name, p.name, NULLIF(e.name, ''), NULLIF(r.name, ''), r.`key`) AS who, r.`key` AS receiverKey,
           CASE WHEN e.countAs = 'spent' THEN CASE WHEN c.deletedAt IS NULL THEN e.categoryId ELSE (SELECT id FROM category WHERE builtInKey = 'other') END END AS categoryId, e.note, e.hiddenAt,
           e.known, l.id AS loanId, l.side AS loanSide, e.isSalary AND e.countAs = 'in' AS isSalary, e.salaryFor,
           e.direction = 'in' AND COALESCE(s.body LIKE '%salary%' OR s.body LIKE '%বেতন%', 0) AS saysSalary,
           e.countAs = 'spent' AND COALESCE(c.builtInKey = 'saved', 0) AS saved, e.receiverId,
           CASE WHEN l.id IS NOT NULL THEN COALESCE(p.name, NULLIF(e.name, ''), NULLIF(r.name, ''), r.`key`) END AS shop,
           CASE WHEN e.countAs IN ('spent', 'in') THEN (SELECT COALESCE(SUM(n.amountMinor), 0) FROM loan_note n WHERE n.entryId = e.id) ELSE 0 END AS splitMinor, e.fromSaved, e.paidMinor, e.paidCurrency, e.photoFile,
           (SELECT GROUP_CONCAT(t.tagId) FROM entry_tag t WHERE t.entryId = e.id) AS events, e.paysFor, CASE WHEN e.countAs IN ('in', 'none') THEN e.backMinor END AS backMinor
           FROM entry e JOIN account a ON a.id = e.accountId LEFT JOIN entry o ON o.id = e.pairEntryId LEFT JOIN category c ON c.id = e.categoryId
           LEFT JOIN receiver r ON r.id = e.receiverId LEFT JOIN person p ON p.id = r.personId
           LEFT JOIN loan l ON l.id = e.loanId AND e.countAs = 'loan' LEFT JOIN person lp ON lp.id = l.personId
           LEFT JOIN sms_message s ON s.id = e.smsId
           WHERE a.isOwn = 1 AND e.deletedAt IS NULL AND NOT (e.pairEntryId IS NOT NULL AND e.direction = 'in')
           ORDER BY e.occurredAt DESC, e.id DESC""",
    )
    fun entryLines(): Flow<List<EntryLine>>

    /** The rest of every entry that counts. An ignored or fake SMS has none, so its text can't be in here. */
    @Query(
        """SELECT CASE WHEN e.pairEntryId IS NOT NULL AND e.direction = 'in' THEN e.pairEntryId ELSE e.id END AS shownId, e.accountId, e.trxId, e.balanceAfterMinor, s.senderId, s.body, s.sentAt
           FROM entry e LEFT JOIN sms_message s ON s.id = e.smsId AND s.status = 'entry' WHERE e.deletedAt IS NULL AND e.hiddenAt IS NULL ORDER BY e.occurredAt, e.id""",
    )
    suspend fun entryDetails(): List<EntryDetail>

    /** An entry with its SMS, and the other side when it's a pair. Empty once it's deleted. */
    @Transaction
    @Query("SELECT * FROM entry WHERE (id = :id OR pairEntryId = :id) AND deletedAt IS NULL ORDER BY occurredAt, id")
    suspend fun entryParts(id: Long): List<EntryParts>

    @Query("SELECT * FROM entry WHERE id IN (:ids)")
    suspend fun entriesWith(ids: Set<Long>): List<EntryRow>

    @Query("UPDATE entry SET categoryId = :categoryId, categoryOneOff = :oneOff WHERE id = :id")
    suspend fun setCategory(id: Long, categoryId: Long?, oneOff: Boolean)

    /** For [AppDb.setDeleted], which fits the cash counts. One from an SMS or a cash count stays (R20, 08). */
    @Query("UPDATE entry SET deletedAt = :at WHERE id = :id AND smsId IS NULL AND source != 'count'")
    suspend fun setDeleted(id: Long, at: Long?): Int

    /** The entries in Recently deleted (R66). Only ones you added are ever there, so none has an SMS or a receiver. */
    @Query("SELECT * FROM entry WHERE deletedAt IS NOT NULL")
    fun deletedEntries(): Flow<List<EntryRow>>

    /** For good. Its cash left the counts when it was deleted. */
    @Query("DELETE FROM entry WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun removeEntry(id: Long)

    /**
     * For [AppDb.setHidden], which fits the cash counts. A pair is one row in the list, so both sides go together.
     * A count's entry can't be hidden: the wallet would no longer hold what you counted (08).
     */
    @Query("UPDATE entry SET hiddenAt = :at WHERE (id IN (:ids) OR pairEntryId IN (:ids)) AND (source != 'count' OR :at IS NULL)")
    suspend fun setHidden(ids: Set<Long>, at: Long?)

    /** The SMS that need a look (R9), newest first. */
    @Query("SELECT * FROM sms_message WHERE status = 'unread' ORDER BY sentAt DESC, id DESC")
    fun unreadSms(): Flow<List<SmsRow>>

    /** What Settings › Ignored SMS lists (R8), and the fakes (R59), newest first. */
    @Query("SELECT * FROM sms_message WHERE status IN ('ignored', 'fake') AND statusAt >= :from ORDER BY sentAt DESC, id DESC")
    fun ignoredSms(from: Long): Flow<List<SmsRow>>

    @Query("SELECT * FROM sms_message WHERE id = :id")
    suspend fun sms(id: Long): SmsRow?

    /** Moves an SMS between Unread, Ignored and the read ones (08 "Moving between lists"). */
    @Query("UPDATE sms_message SET status = :status, reason = :reason, statusAt = :at WHERE id = :id")
    suspend fun moveSms(id: Long, status: String, reason: String, at: Long)

    @Query("SELECT * FROM account ORDER BY id")
    fun accounts(): Flow<List<AccountRow>>

    @Query("SELECT * FROM category ORDER BY id")
    fun categories(): Flow<List<CategoryRow>>

    @Query("SELECT * FROM account WHERE id = :id")
    suspend fun account(id: Long): AccountRow?

    @Insert
    suspend fun insertAccount(row: AccountRow): Long

    @Query("SELECT * FROM account WHERE senderId = :senderId AND kind = :kind AND numberTail = :numberTail ORDER BY id")
    suspend fun accountsLike(senderId: String, kind: String, numberTail: String): List<AccountRow>

    @Query("SELECT id FROM account WHERE senderId = :senderId AND kind = 'bank'")
    suspend fun bankAccounts(senderId: String): List<Long>

    @Query("DELETE FROM account WHERE id = :id AND NOT EXISTS (SELECT 1 FROM entry WHERE accountId = :id) AND NOT EXISTS (SELECT 1 FROM card WHERE accountId = :id)")
    suspend fun deleteUnusedAccount(id: Long)

    @Update
    suspend fun updateAccount(row: AccountRow)

    @Query("SELECT s.subId AS subId, MIN(s.sentAt) AS `first`, MAX(s.sentAt) AS `last` FROM entry e JOIN sms_message s ON s.id = e.smsId WHERE e.accountId = :accountId AND s.subId IS NOT NULL GROUP BY s.subId ORDER BY `first`")
    suspend fun simSpans(accountId: Long): List<SimSpan>

    @Query("UPDATE entry SET accountId = :to WHERE accountId = :from AND smsId IN (SELECT id FROM sms_message WHERE subId = :subId)")
    suspend fun moveSim(from: Long, to: Long, subId: Int)

    @Query("SELECT * FROM card ORDER BY id")
    fun cards(): Flow<List<CardRow>>

    @Query("SELECT * FROM card WHERE id = :id")
    suspend fun card(id: Long): CardRow?

    @Query("SELECT * FROM card WHERE senderId = :senderId AND tail = :tail")
    suspend fun cardLike(senderId: String, tail: String): CardRow?

    @Insert
    suspend fun insertCard(row: CardRow): Long

    @Update
    suspend fun updateCard(row: CardRow)

    @Query("SELECT id FROM entry WHERE cardId = :cardId")
    suspend fun entriesOfCard(cardId: Long): List<Long>

    /** For [AppDb.setCard]. One that's already on that account stays where it is. */
    @Query("UPDATE OR IGNORE entry SET accountId = :to WHERE cardId = :cardId")
    suspend fun moveCard(cardId: Long, to: Long)

    /** Enough of an account's latest entries up to [to] to know its balance then. */
    @Query("SELECT * FROM entry WHERE accountId = :accountId AND occurredAt <= :to ORDER BY occurredAt DESC, id DESC LIMIT 50")
    suspend fun latestEntries(accountId: Long, to: Long): List<EntryRow>

    /** What the balance check goes through: your own banks and wallets. A credit card's figure is what you can still spend, not money (my call). */
    @Query("SELECT e.* FROM entry e JOIN account a ON a.id = e.accountId WHERE a.isOwn = 1 AND a.kind IN ('wallet', 'bank') AND e.deletedAt IS NULL")
    fun balanceEntries(): Flow<List<EntryRow>>

    /** SMS about money whose amount nobody told the app: waiting under Needs a look, or dismissed there. */
    @Query("SELECT * FROM sms_message WHERE status = 'unread' OR reason = 'dismissed'")
    fun untoldSms(): Flow<List<SmsRow>>

    @Query("UPDATE entry SET amountCheck = :check WHERE id = :id")
    suspend fun setAmountCheck(id: Long, check: String)

    @Query("UPDATE account SET isOwn = (id IN (:ids)) WHERE kind != 'cash'")
    suspend fun setOwnAccounts(ids: Set<Long>)

    @Query("SELECT id FROM account WHERE isOwn = 1")
    suspend fun ownAccountIds(): List<Long>

    @Query("SELECT id FROM account WHERE kind = 'cash'")
    suspend fun cashWalletId(): Long?

    /** When the Cash wallet started: older cash outs were spent before anyone counted. */
    @Query("SELECT MIN(countedAt) FROM cash_count")
    suspend fun cashStartedAt(): Long?

    /** A new count, or the one with its id changed. */
    @Upsert
    suspend fun saveCashCount(row: CashCountRow)

    /** Newest first; the last one is the wallet's start. */
    @Query("SELECT * FROM cash_count ORDER BY id DESC")
    suspend fun cashCounts(): List<CashCountRow>

    /** Only for a count's difference, which is worked out afresh. Everything else is hidden or goes to Recently deleted. */
    @Query("DELETE FROM entry WHERE id = :id AND source = 'count'")
    suspend fun deleteCountEntry(id: Long)

    /** The Cash wallet as if nobody ever counted: what it held is told another way from now on. */
    @Query("DELETE FROM cash_count")
    suspend fun forgetCounts()

    /** What SMS say was spent on days you typed yourself: it's hidden, or it would count twice. A day with nothing typed, or only what a daily cost added, keeps its own. A day is Dhaka's, 6 hours on. */
    @Query(
        """UPDATE entry SET hiddenAt = :at WHERE source = 'sms' AND countAs = 'spent' AND direction = 'out' AND pairEntryId IS NULL AND hiddenAt IS NULL AND occurredAt BETWEEN :from AND :at
           AND (occurredAt + 21600000) / 86400000 IN (SELECT (h.occurredAt + 21600000) / 86400000 FROM entry h WHERE h.source = 'hand' AND h.countAs = 'spent' AND h.deletedAt IS NULL
           AND NOT EXISTS (SELECT 1 FROM daily_cost_day d WHERE d.entryId = h.id OR ',' || d.more || ',' LIKE '%,' || h.id || ',%'))""",
    )
    suspend fun hideTyped(from: Long, at: Long): Int

    /** The same for what came in, where you typed as much within a day of it. */
    @Query(
        """UPDATE entry SET hiddenAt = :at WHERE source = 'sms' AND countAs = 'in' AND pairEntryId IS NULL AND hiddenAt IS NULL AND occurredAt BETWEEN :from AND :at
           AND EXISTS (SELECT 1 FROM entry h WHERE h.source = 'hand' AND h.countAs = 'in' AND h.deletedAt IS NULL AND h.amountMinor = entry.amountMinor AND ABS(h.occurredAt - entry.occurredAt) < 129600000)""",
    )
    suspend fun hideTypedIn(from: Long, at: Long): Int

    @Query("SELECT id FROM entry WHERE accountId = :accountId AND trxId = :trxId AND direction = :direction")
    suspend fun entryByTrx(accountId: Long, trxId: String, direction: Direction): Long?

    @Query("SELECT * FROM entry WHERE accountId = :accountId AND direction = :direction AND amountMinor = :amountMinor AND smsId IS NOT NULL AND occurredAt BETWEEN :from AND :to")
    suspend fun smsEntriesNear(accountId: Long, direction: Direction, amountMinor: Long, from: Long, to: Long): List<EntryRow>

    /** What a sender's SMS said was spent as [type] around a time. */
    @Query("SELECT entry.* FROM entry JOIN account ON account.id = entry.accountId WHERE account.senderId = :senderId AND source = 'sms' AND type = :type AND direction = 'out' AND countAs = 'spent' AND deletedAt IS NULL AND occurredAt BETWEEN :from AND :to")
    suspend fun spentNear(senderId: String, type: EntryKind, from: Long, to: Long): List<EntryRow>

    @Query("SELECT * FROM entry WHERE occurredAt BETWEEN :from AND :to")
    suspend fun entriesBetween(from: Long, to: Long): List<EntryRow>

    /** What a move between your own accounts can be made of (R24): the few that [possibleMoves] looks at. */
    @Query("SELECT * FROM entry WHERE pairEntryId IS NULL AND deletedAt IS NULL AND hiddenAt IS NULL AND apart = 0 AND (type = 'received' AND countAs = 'in' OR type IN ('transfer', 'send_money') AND countAs = 'spent' OR type IN ('received', 'transfer', 'send_money') AND countAs = 'transfer' AND receiverId IN (SELECT id FROM receiver WHERE own = 1))")
    suspend fun movable(): List<EntryRow>

    /** What came in, which a salary can be one of (R26). */
    @Query("SELECT * FROM entry WHERE type IN ('received', 'cash_got') AND countAs = 'in' AND pairEntryId IS NULL AND deletedAt IS NULL AND hiddenAt IS NULL ORDER BY occurredAt, id")
    suspend fun cameIn(): List<EntryRow>

    @Query("SELECT id FROM sms_message WHERE body LIKE '%salary%' OR body LIKE '%বেতন%'")
    suspend fun smsSayingSalary(): List<Long>

    @Query("UPDATE account SET noSalaryQuestion = 1 WHERE id = :id")
    suspend fun noSalaryQuestion(id: Long)

    @Query("UPDATE entry SET salaryFor = :month WHERE id = :id")
    suspend fun setSalaryFor(id: Long, month: String)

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

    @Query("SELECT id FROM receiver WHERE kind = 'number'")
    suspend fun numbers(): List<Long>

    /** The ones you said are always your own account (R24). */
    @Query("SELECT id FROM receiver WHERE own = 1")
    suspend fun ownReceivers(): List<Long>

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

    /** The rule that tags new entries: not one in Recently deleted, nor one whose category is turned off. */
    @Query("SELECT u.* FROM receiver_rule u JOIN category c ON c.id = u.categoryId WHERE u.receiverId = :receiverId AND u.deletedAt IS NULL AND c.offAt IS NULL")
    suspend fun liveRule(receiverId: Long): ReceiverRuleRow?

    @Upsert
    suspend fun upsertRule(row: ReceiverRuleRow)

    /** The most used first. A rule in Recently deleted is here too, with its [RuleLine.deletedAt]. */
    @Query(
        """SELECT r.id AS receiverId, r.`key` AS `key`, COALESCE(p.name, NULLIF(r.name, ''), r.`key`) AS who, p.id IS NOT NULL AS named, u.categoryId, u.deletedAt,
           (SELECT COUNT(*) FROM entry e JOIN account a ON a.id = e.accountId WHERE e.receiverId = r.id AND a.isOwn = 1 AND e.deletedAt IS NULL) AS entries
           FROM receiver r LEFT JOIN receiver_rule u ON u.receiverId = r.id LEFT JOIN person p ON p.id = r.personId
           WHERE u.id IS NOT NULL OR p.id IS NOT NULL ORDER BY entries DESC, who""",
    )
    fun rules(): Flow<List<RuleLine>>

    /** To Recently deleted, or back with [at] empty. New entries from this receiver arrive untagged until then (08). */
    @Query("UPDATE receiver_rule SET deletedAt = :at WHERE receiverId = :receiverId")
    suspend fun setRuleDeleted(receiverId: Long, at: Long?)

    @Query("DELETE FROM receiver_rule WHERE receiverId = :receiverId AND deletedAt IS NOT NULL")
    suspend fun removeRule(receiverId: Long)

    @Insert
    suspend fun insertCategory(row: CategoryRow): Long

    @Query("UPDATE category SET name = :name WHERE id = :id")
    suspend fun renameCategory(id: Long, name: String)

    /** To Recently deleted, or back with [at] empty: its entries and rules keep it, so there's nothing else to undo (08). Only one you added. */
    @Query("UPDATE category SET deletedAt = :at WHERE id = :id AND builtInKey IS NULL")
    suspend fun setCategoryDeleted(id: Long, at: Long?)

    /** Turned off, or on again with [at] empty: only one that came with the app, and never Fees or Other (R13). */
    @Query("UPDATE category SET offAt = :at WHERE id = :id AND builtInKey NOT IN ('fees', 'other')")
    suspend fun setCategoryOff(id: Long, at: Long?)

    @Query("UPDATE entry SET categoryId = :to WHERE categoryId = :from")
    suspend fun moveEntries(from: Long, to: Long)

    @Query("UPDATE receiver_rule SET categoryId = :to WHERE categoryId = :from")
    suspend fun moveRules(from: Long, to: Long)

    @Query("UPDATE daily_cost SET categoryId = :to WHERE categoryId = :from")
    suspend fun moveDailyCosts(from: Long, to: Long)

    @Query("UPDATE daily_part SET categoryId = :to WHERE categoryId = :from")
    suspend fun moveDailyParts(from: Long, to: Long)

    @Query("UPDATE bill SET kindId = NULL WHERE kindId = :id")
    suspend fun noBillKind(id: Long)

    @Query("SELECT * FROM daily_part ORDER BY id")
    fun dailyParts(): Flow<List<DailyPartRow>>

    @Insert
    suspend fun insertDailyParts(rows: List<DailyPartRow>)

    @Query("DELETE FROM daily_part WHERE costId = :costId")
    suspend fun removeDailyParts(costId: Long)

    /** Where it stands, or for a new one the end. */
    @Query("SELECT COALESCE((SELECT place FROM daily_cost WHERE id = :id), (SELECT MAX(place) + 1 FROM daily_cost), 0)")
    suspend fun placeOfDaily(id: Long): Int

    /** With its [parts], in place of the ones it had. */
    @Transaction
    suspend fun saveDailyCost(row: DailyCostRow, parts: List<DailyPartRow>) {
        val id = saveDailyCost(row.copy(place = placeOfDaily(row.id))).takeIf { it > 0 } ?: row.id
        removeDailyParts(id)
        insertDailyParts(parts.map { it.copy(id = 0, costId = id) })
    }

    @Query("SELECT * FROM daily_cost WHERE stoppedAt IS NULL ORDER BY place, id")
    fun dailyCosts(): Flow<List<DailyCostRow>>

    @Upsert
    suspend fun saveDailyCost(row: DailyCostRow): Long

    @Query("UPDATE daily_cost SET place = :place WHERE id = :id")
    suspend fun setDailyPlace(id: Long, place: Int)

    @Transaction
    suspend fun orderDailyCosts(ids: List<Long>) = ids.forEachIndexed { i, id -> setDailyPlace(id, i) }

    @Query("UPDATE daily_cost SET stoppedAt = :at WHERE id = :id")
    suspend fun stopDailyCost(id: Long, at: Long?)

    @Query("SELECT * FROM daily_cost_day")
    fun dailyDays(): Flow<List<DailyDayRow>>

    @Query("SELECT * FROM daily_cost_day WHERE costId = :costId AND day = :day")
    suspend fun dailyDay(costId: Long, day: String): DailyDayRow?

    @Upsert
    suspend fun saveDailyDay(row: DailyDayRow)

    @Query("DELETE FROM daily_cost_day WHERE costId = :costId AND day = :day")
    suspend fun removeDailyDay(costId: Long, day: String)

    @Query("SELECT * FROM day_off ORDER BY fromOn")
    fun daysOff(): Flow<List<DayOffRow>>

    @Upsert
    suspend fun saveDayOff(row: DayOffRow)

    @Query("DELETE FROM day_off WHERE id = :id")
    suspend fun removeDayOff(id: Long)

    @Query("SELECT * FROM holiday_choice")
    fun holidayChoices(): Flow<List<HolidayChoiceRow>>

    @Upsert
    suspend fun saveHolidayChoice(row: HolidayChoiceRow)

    /** Each night's part of Recently deleted (R66): what was deleted [before] a time. */
    @Query("DELETE FROM entry WHERE deletedAt < :before")
    suspend fun removeEntriesDeleted(before: Long)

    @Query("DELETE FROM receiver_rule WHERE deletedAt < :before")
    suspend fun removeRulesDeleted(before: Long)

    @Query("SELECT id FROM category WHERE deletedAt < :before")
    suspend fun categoriesDeleted(before: Long): List<Long>

    @Query("DELETE FROM sms_message WHERE status IN ('ignored', 'fake') AND reason != 'dismissed' AND statusAt < :before")
    suspend fun removeSms(before: Long)

    /** Its fingerprint stays, or reading its bank's 6 months again would ask about it again; its day still explains a balance gap (R60). */
    @Query("UPDATE sms_message SET body = '' WHERE status = 'ignored' AND reason = 'dismissed' AND statusAt < :before")
    suspend fun clearDismissed(before: Long)

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun deleteCategory(id: Long)

    /** For good: its entries and rules move to Other (08). */
    @Transaction
    suspend fun removeCategory(id: Long) {
        val other = checkNotNull(builtInCategory("other"))
        moveEntries(id, other)
        moveRules(id, other)
        moveDailyCosts(id, other)
        moveDailyParts(id, other)
        noBillKind(id)
        deleteCategory(id)
    }

    @Query("SELECT id FROM category WHERE builtInKey = :key")
    suspend fun builtInCategory(key: String): Long?

    /** Shops you've paid that have no rule yet, not even one in Recently deleted, with something untagged. */
    @Query(
        """SELECT * FROM receiver WHERE kind = 'shop' AND personId IS NULL AND own IS NOT 1 AND id NOT IN (SELECT receiverId FROM receiver_rule)
           AND id IN (SELECT receiverId FROM entry WHERE categoryId IS NULL AND deletedAt IS NULL AND type IN (:paid))""",
    )
    suspend fun newShops(paid: Set<EntryKind>): List<ReceiverRow>

    /** The starter categories you haven't turned off. */
    @Query("SELECT * FROM category WHERE builtInKey IS NOT NULL AND offAt IS NULL")
    suspend fun startersOn(): List<CategoryRow>

    /** A limit for a month, or none with [minor] empty (R35). */
    @Query("UPDATE category SET limitMinor = :minor, limitTells = :tells WHERE id = :id")
    suspend fun setLimit(id: Long, minor: Long?, tells: Boolean)

    @Query("SELECT * FROM goal ORDER BY id")
    fun goals(): Flow<List<GoalRow>>

    /** Newest first. One of an entry goes with that entry: its amount, its time, and whether it still counts as saved. */
    @Query(
        """SELECT p.id, p.goalId, COALESCE(e.amountMinor, p.amountMinor) AS amountMinor, COALESCE(e.occurredAt, p.at) AS at, p.entryId, p.month FROM goal_put p LEFT JOIN entry e ON e.id = p.entryId
           WHERE p.entryId IS NULL OR (e.countAs = 'spent' AND e.direction = 'out' AND e.hiddenAt IS NULL AND e.deletedAt IS NULL) ORDER BY 4 DESC, p.id DESC""",
    )
    fun goalPuts(): Flow<List<GoalPutRow>>

    @Upsert
    suspend fun saveGoal(row: GoalRow): Long

    /** With what of your savings goes in at once, or 0. */
    @Transaction
    suspend fun addGoal(row: GoalRow, begin: Long, at: Long): Long {
        val id = saveGoal(row).takeIf { it > 0 } ?: row.id
        if (begin > 0) insertPut(GoalPutRow(goalId = id, amountMinor = begin, at = at))
        return id
    }

    @Insert
    suspend fun insertPut(row: GoalPutRow): Long

    @Insert
    suspend fun insertPuts(rows: List<GoalPutRow>)

    @Query("DELETE FROM goal_put WHERE id = :id")
    suspend fun removePut(id: Long)

    @Query("SELECT * FROM goal_put WHERE goalId = :goalId")
    suspend fun putsOf(goalId: Long): List<GoalPutRow>

    @Query("DELETE FROM goal WHERE id = :id")
    suspend fun removeGoalRow(id: Long)

    @Query("DELETE FROM goal_put WHERE goalId = :goalId")
    suspend fun removePuts(goalId: Long)

    @Query("SELECT * FROM goal_month")
    fun goalMonths(): Flow<List<GoalMonthRow>>

    @Query("SELECT * FROM goal_month WHERE goalId = :goalId")
    suspend fun monthsOf(goalId: Long): List<GoalMonthRow>

    @Upsert
    suspend fun saveGoalMonths(rows: List<GoalMonthRow>)

    @Query("DELETE FROM goal_month WHERE goalId = :goalId AND month = :month")
    suspend fun removeGoalMonth(goalId: Long, month: String)

    @Query("DELETE FROM goal_month WHERE goalId = :goalId")
    suspend fun removeGoalMonths(goalId: Long)

    @Query("UPDATE entry SET fromSaved = :on WHERE id = :id")
    suspend fun setFromSaved(id: Long, on: Boolean)

    /** Gives what puts it back, for Undo. The money itself stays in your savings. */
    @Transaction
    suspend fun removeGoal(row: GoalRow): GoalGone = GoalGone(row, putsOf(row.id), monthsOf(row.id)).also { removePuts(row.id); removeGoalMonths(row.id); removeGoalRow(row.id) }

    @Transaction
    suspend fun bringBack(gone: GoalGone) {
        saveGoal(gone.row)
        insertPuts(gone.puts)
        saveGoalMonths(gone.months)
    }

    /** For [cleanUp]: the puts of entries that are gone for good. */
    @Query("DELETE FROM goal_put WHERE entryId IS NOT NULL AND entryId NOT IN (SELECT id FROM entry)")
    suspend fun removePutsLeft()

    @Query("SELECT * FROM event_tag ORDER BY id")
    fun events(): Flow<List<EventRow>>

    @Insert
    suspend fun insertEvent(row: EventRow): Long

    @Query("UPDATE event_tag SET name = :name WHERE id = :id")
    suspend fun renameEvent(id: Long, name: String)

    @Query("DELETE FROM event_tag WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT entryId FROM entry_tag WHERE tagId = :event")
    suspend fun entriesInEvent(event: Long): List<Long>

    @Upsert
    suspend fun saveEntryEvents(rows: List<EntryEventRow>)

    suspend fun putInEvent(entries: Set<Long>, event: Long) = saveEntryEvents(entries.map { EntryEventRow(it, event) })

    @Query("DELETE FROM entry_tag WHERE tagId = :event AND entryId IN (:entries)")
    suspend fun takeOutOfEvent(entries: Set<Long>, event: Long)

    @Query("DELETE FROM entry_tag WHERE tagId = :event")
    suspend fun takeOutAll(event: Long)

    /** For [cleanUp]: the events of entries that are gone for good. */
    @Query("DELETE FROM entry_tag WHERE entryId NOT IN (SELECT id FROM entry)")
    suspend fun removeEventsLeft()

    @Query("UPDATE entry SET photoFile = :name WHERE id = :id")
    suspend fun setPhoto(id: Long, name: String)

    /** Of Recently deleted's too, as those can come back. */
    @Query("SELECT DISTINCT photoFile FROM entry WHERE photoFile != ''")
    suspend fun photos(): List<String>

    @Query("SELECT * FROM bill ORDER BY id")
    fun bills(): Flow<List<BillRow>>

    @Query("SELECT * FROM bill WHERE id = :id")
    suspend fun bill(id: Long): BillRow?

    /** Without the ones whose entry is hidden or deleted: that due date is still to pay (R20, R66). The amount is what the entry says now. */
    @Query(
        """SELECT p.billId, p.dueOn, p.status, p.entryId, COALESCE(e.amountMinor, p.amountMinor) AS amountMinor, p.answeredAt
           FROM bill_payment p LEFT JOIN entry e ON e.id = p.entryId
           WHERE p.entryId IS NULL OR p.status = 'open' OR (e.id IS NOT NULL AND e.hiddenAt IS NULL AND e.deletedAt IS NULL)""",
    )
    fun billPayments(): Flow<List<BillPaymentRow>>

    @Upsert
    suspend fun saveBill(row: BillRow): Long

    @Query("UPDATE bill SET categoryId = :part WHERE id = :id")
    suspend fun setBillPart(id: Long, part: Long)

    @Query("UPDATE bill SET remind = :on WHERE id = :id")
    suspend fun setBillRemind(id: Long, on: Boolean)

    @Upsert
    suspend fun saveBillPayment(row: BillPaymentRow)

    @Query("SELECT * FROM bill_payment WHERE billId = :billId AND dueOn = :dueOn")
    suspend fun billPayment(billId: Long, dueOn: String): BillPaymentRow?

    /** The bill one entry paid is paid by another. */
    @Query("UPDATE bill_payment SET entryId = :to WHERE entryId = :from")
    suspend fun movePayment(from: Long, to: Long): Int

    @Query("DELETE FROM bill_payment WHERE billId = :billId AND dueOn = :dueOn")
    suspend fun removeBillPayment(billId: Long, dueOn: String)

    @Query("UPDATE bill SET deletedAt = :at WHERE id = :id")
    suspend fun setBillDeleted(id: Long, at: Long?)

    /** For good. Its payments stay as entries. */
    @Query("DELETE FROM bill WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun removeBill(id: Long)

    @Query("DELETE FROM bill WHERE deletedAt < :before")
    suspend fun removeBillsDeleted(before: Long)

    @Query("DELETE FROM bill_payment WHERE billId NOT IN (SELECT id FROM bill)")
    suspend fun removeBillPaymentsLeft()

    /** Not a bill (flow D1): its receiver isn't suggested again, or is once more. */
    @Query("UPDATE receiver SET noBillSuggestion = :no WHERE id = :receiverId")
    suspend fun setNoBill(receiverId: Long, no: Boolean)

    @Query("SELECT id FROM receiver WHERE noBillSuggestion = 1")
    fun noBills(): Flow<List<Long>>

    @Query("SELECT * FROM person ORDER BY name")
    suspend fun people(): List<PersonRow>

    @Query("SELECT id FROM loan WHERE personId = :personId AND side = :side")
    suspend fun loanId(personId: Long, side: LoanSide): Long?

    @Query("SELECT l.id, l.side, p.name AS who FROM loan l LEFT JOIN person p ON p.id = l.personId")
    fun loans(): Flow<List<LoanLine>>

    @Query("SELECT * FROM loan WHERE id = :id")
    suspend fun loan(id: Long): LoanRow?

    /** The loans with no name that money to or from this receiver is part of. */
    @Query("SELECT DISTINCT l.id FROM loan l JOIN entry e ON e.loanId = l.id WHERE l.side = :side AND l.personId IS NULL AND e.receiverId = :receiverId AND e.countAs = 'loan' AND e.deletedAt IS NULL ORDER BY l.id")
    suspend fun namelessLoans(receiverId: Long, side: LoanSide): List<Long>

    @Insert
    suspend fun insertLoan(row: LoanRow): Long

    @Query("UPDATE loan SET personId = :personId WHERE id = :id")
    suspend fun setLoanPerson(id: Long, personId: Long)

    @Query("UPDATE entry SET loanId = :to WHERE loanId = :from")
    suspend fun moveLoanEntries(from: Long, to: Long)

    @Query("UPDATE loan_note SET loanId = :to WHERE loanId = :from")
    suspend fun moveLoanNotes(from: Long, to: Long)

    @Query("DELETE FROM loan WHERE id = :id")
    suspend fun removeLoan(id: Long)

    @Query("SELECT * FROM loan_note n WHERE (entryId IS NULL OR EXISTS (SELECT 1 FROM entry e WHERE e.id = n.entryId AND e.countAs IN ('spent', 'in') AND e.hiddenAt IS NULL AND e.deletedAt IS NULL))")
    fun loanNotes(): Flow<List<LoanNoteRow>>

    @Query("SELECT * FROM loan_note n WHERE loanId = :loanId AND (entryId IS NULL OR EXISTS (SELECT 1 FROM entry e WHERE e.id = n.entryId AND e.countAs IN ('spent', 'in') AND e.hiddenAt IS NULL AND e.deletedAt IS NULL))")
    suspend fun notesOf(loanId: Long): List<LoanNoteRow>

    @Insert
    suspend fun insertLoanNote(row: LoanNoteRow): Long

    @Query("SELECT * FROM loan_note WHERE entryId = :entryId ORDER BY id")
    suspend fun sharesOf(entryId: Long): List<LoanNoteRow>

    @Query("DELETE FROM loan_note WHERE entryId = :entryId")
    suspend fun removeShares(entryId: Long)

    /** For [cleanUp]: the shares of payments that are gone for good. */
    @Query("DELETE FROM loan_note WHERE entryId IS NOT NULL AND entryId NOT IN (SELECT id FROM entry)")
    suspend fun removeSharesLeft()

    @Query("UPDATE entry SET paysFor = :key WHERE id = :id")
    suspend fun setPaysFor(id: Long, key: Long?)

    @Query("UPDATE entry SET note = :note WHERE id = :id")
    suspend fun setNote(id: Long, note: String)

    @Query("DELETE FROM loan_note WHERE id = :id")
    suspend fun removeLoanNote(id: Long)

    @Query("SELECT * FROM entry WHERE loanId = :loanId AND countAs = 'loan' AND hiddenAt IS NULL AND deletedAt IS NULL ORDER BY occurredAt, id")
    suspend fun loanEntries(loanId: Long): List<EntryRow>

    @Insert
    suspend fun insertPerson(row: PersonRow): Long

    @Query("UPDATE person SET name = :name WHERE id = :id")
    suspend fun renamePerson(id: Long, name: String)
}
