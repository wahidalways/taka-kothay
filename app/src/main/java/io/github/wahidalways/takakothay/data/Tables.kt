package io.github.wahidalways.takakothay.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.defaultCountAs

// The M1 tables of docs/08-data-model.md, column for column. Moments are epoch milliseconds (…At), days are text (…On),
// money is whole poisha (…Minor) with its currency, kinds are words. Links are plain ids, not database foreign keys:
// a transfer's two entries point at each other, and soft deletes never remove the row they point at (my call).

@Entity(tableName = "account", indices = [Index(value = ["senderId", "kind", "numberTail", "subId"], unique = true)])
data class AccountRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** wallet, bank, card or cash */
    val kind: String,
    /** The rule file's name without .toml; empty for the Cash wallet. */
    val senderId: String,
    val numberTail: String = "",
    val subId: String = "",
    val name: String = "",
    val currency: String,
    val isOwn: Boolean = true,
    val latestBalanceMinor: Long? = null,
    val latestBalanceAt: Long? = null,
    val noSalaryQuestion: Boolean = false,
    /** Not used since the answer goes by what you earn (R29); kept, as an old backup has it. */
    @ColumnInfo(defaultValue = "1") val forSpending: Boolean = true,
)

/** A card whose SMS name the card and not the account (R25). Its entries are on [accountId], with this row as their `cardId`. */
@Entity(tableName = "card", indices = [Index(value = ["senderId", "tail"], unique = true), Index("accountId")])
data class CardRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val senderId: String,
    /** The last four digits, as `account.numberTail` has them. */
    val tail: String,
    /** The bank account it pays from, or its own account of kind card. */
    val accountId: Long,
    /** The balances or you said so. Until then it's a guess, and once the bank has two accounts the app asks. */
    val settled: Boolean = false,
)

@Entity(tableName = "sms_message", indices = [Index(value = ["fingerprint"], unique = true), Index(value = ["status", "statusAt"])])
data class SmsRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fingerprint: String,
    val sender: String,
    /** Empty for a fake. */
    val senderId: String,
    val sentAt: Long,
    val receivedAt: Long,
    /** Android's subscription number for the SIM; empty when the phone doesn't say. */
    val subId: Int? = null,
    val body: String,
    /** entry, unread, ignored or fake */
    val status: String,
    val reason: String = "",
    val statusAt: Long,
    val readByVersion: String,
)

@Entity(
    tableName = "entry",
    indices = [
        Index("occurredAt"), Index(value = ["accountId", "occurredAt"]),
        Index(value = ["accountId", "trxId", "direction"], unique = true), Index(value = ["smsId"], unique = true),
        Index(value = ["receiverId", "occurredAt"]), Index(value = ["categoryId", "occurredAt"]),
        Index("loanId"), Index("counterAccountId"), Index("pairEntryId"), Index("deletedAt"), Index("cardId"),
    ],
)
data class EntryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val counterAccountId: Long? = null,
    val direction: Direction,
    val type: EntryKind,
    val countAs: CountAs = type.defaultCountAs(),
    val amountMinor: Long,
    val currency: String,
    val paidMinor: Long? = null,
    val paidCurrency: String? = null,
    val rate: String? = null,
    val rateOn: String? = null,
    val rateSource: String? = null,
    val feeMinor: Long? = null,
    val balanceAfterMinor: Long? = null,
    val occurredAt: Long,
    val receiverId: Long? = null,
    val name: String = "",
    val categoryId: Long? = null,
    val categoryOneOff: Boolean = false,
    val note: String = "",
    val photoFile: String = "",
    val trxId: String? = null,
    val smsId: Long? = null,
    /** sms, hand, quick add, daily cost or count */
    val source: String,
    val isSalary: Boolean = false,
    /** The month you said this salary is for, "2026-12"; empty when you said it's no salary, so the app doesn't mark it again. */
    val salaryFor: String? = null,
    /** confirmed when you left the balance gap before it as it is (R60); gaps themselves are worked out, not stored */
    val amountCheck: String = "",
    val pairEntryId: Long? = null,
    val loanId: Long? = null,
    val noRepaymentQuestion: Boolean = false,
    val hiddenAt: Long? = null,
    val deletedAt: Long? = null,
    /** The card its SMS named. */
    val cardId: Long? = null,
    /** You said it isn't between your own accounts, so it isn't joined or asked about again (R24). */
    @ColumnInfo(defaultValue = "0") val apart: Boolean = false,
    /** You called what came in income, so it counts and isn't asked about. */
    @ColumnInfo(defaultValue = "0") val known: Boolean = false,
    /** Paid out of what you put by, so it's in no month's plan and never was in what you have to spend. */
    @ColumnInfo(defaultValue = "0") val fromSaved: Boolean = false,
    /** Which money of its loan this is back for: that entry's id, or below 0 a [LoanNoteRow]'s. 0 is that you said it's for none of them, and empty is not said, so the oldest first. */
    val paysFor: Long? = null,
    /** An investment return: how much of it was your own money coming back, and the rest is profit. Empty for all other money. */
    val backMinor: Long? = null,
)

@Entity(tableName = "receiver", indices = [Index(value = ["key"], unique = true), Index("personId")])
data class ReceiverRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** shop or number */
    val kind: String,
    val key: String,
    val name: String = "",
    val personId: Long? = null,
    val noBillSuggestion: Boolean = false,
    /** Money from here is income, so the next one counts by itself. */
    @ColumnInfo(defaultValue = "0") val income: Boolean = false,
    /** Your own account: always, or only that once. Empty until you're asked. */
    val own: Boolean? = null,
)

@Entity(tableName = "receiver_rule", indices = [Index(value = ["receiverId"], unique = true)])
data class ReceiverRuleRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val receiverId: Long,
    val categoryId: Long,
    val deletedAt: Long? = null,
)

@Entity(tableName = "category")
data class CategoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val builtInKey: String? = null,
    val name: String = "",
    /** A chart colour by name, so light and dark each use their own shade. */
    val colour: String,
    val deletedAt: Long? = null,
    /** When you turned off one that came with the app: not offered any more, and its rules wait. Its entries keep it (R13). */
    val offAt: Long? = null,
    /** The most you want to spend on it in a month (R35), empty without one. It only watches: nothing is taken off for it. */
    val limitMinor: Long? = null,
    /** Whether 80% and 100% of it are told. */
    @ColumnInfo(defaultValue = "1") val limitTells: Boolean = true,
)

/** Something you save for (R36). What's in it is its [GoalPutRow]s: a part of what you've put by, never money of its own. */
@Entity(tableName = "goal")
data class GoalRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetMinor: Long,
    /** 2027-06, the last month to save in */
    val byMonth: String,
    val createdAt: Long,
    /** The first month to save in. Empty is at once. */
    val fromMonth: String? = null,
    /** A part of the month's savings, and asked about each month. Otherwise you put money in by hand only. */
    @ColumnInfo(defaultValue = "1") val inPlan: Boolean = true,
    /** What a month took when you last settled on it, to say when it's more. 0 is not known. */
    @ColumnInfo(defaultValue = "0") val eachMinor: Long = 0,
    /** What you said you'd keep a month, instead of equal shares. 0 is not said. */
    @ColumnInfo(defaultValue = "0") val ownMinor: Long = 0,
)

/** Savings given to a goal, or taken back below 0. With [entryId] it's as much as that entry, and only while it counts. */
@Entity(tableName = "goal_put", indices = [Index("goalId"), Index("entryId")])
data class GoalPutRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val goalId: Long, val amountMinor: Long, val at: Long, val entryId: Long? = null, /** The month it's kept for. Empty is money from before, or an entry's, which has its own day. */ val month: String? = null)

/** What you said about a goal in one month: its [way], and an amount of its own for that month only. */
@Entity(tableName = "goal_month", primaryKeys = ["goalId", "month"])
data class GoalMonthRow(
    val goalId: Long,
    val month: String,
    val way: String,
    val amountMinor: Long? = null,
    /** What of it you moved to your own spending instead. */
    @ColumnInfo(defaultValue = "0") val freedMinor: Long = 0,
) {
    companion object {
        const val KEEP = "keep"
        /** Held, and asked about again at the month's end. */
        const val UNSURE = "unsure"
        const val SKIP = "skip"
        /** Answered: whatever is in by now is all for this month. */
        const val DONE = "done"
    }
}

/** Something several entries were for, whatever their category: a trip, Eid or a wedding (R55). */
@Entity(tableName = "event_tag", indices = [Index(value = ["name"], unique = true)])
data class EventRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

/** One entry in one event. */
@Entity(tableName = "entry_tag", primaryKeys = ["entryId", "tagId"], indices = [Index("tagId")])
data class EntryEventRow(val entryId: Long, val tagId: Long)

/** A goal you took away, with all that was in it. */
data class GoalGone(val row: GoalRow, val puts: List<GoalPutRow>, val months: List<GoalMonthRow>)

@Entity(tableName = "cycle", indices = [Index(value = ["startOn"], unique = true)])
data class CycleRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startOn: String,
    val endOn: String? = null,
    /** salary, hand or calendar */
    val startedBy: String,
)

@Entity(tableName = "cash_count")
data class CashCountRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val countedAt: Long,
    val countedMinor: Long,
    val expectedMinor: Long,
    val currency: String,
    val entryId: Long? = null,
)

@Entity(tableName = "person")
data class PersonRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val isFamily: Boolean = false,
)

/**
 * Money lent or borrowed (R37): one running loan each way for a person, or one of its own while it has no name. Its money
 * is the entries with its id, and its [LoanNoteRow]s. Due dates come with M3.
 */
@Entity(tableName = "loan", indices = [Index("personId")])
data class LoanRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Empty until you say who: a name is never asked for first (owner, 25 Dec). */
    val personId: Long? = null,
    val side: LoanSide,
)

/** Money of a loan that's in no account here: "Settled", or a part that went round your accounts and the Cash wallet. */
@Entity(tableName = "loan_note", indices = [Index("loanId"), Index("entryId")])
data class LoanNoteRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val loanId: Long,
    val direction: Direction,
    val amountMinor: Long,
    val occurredAt: Long,
    /** The payment this is someone's share of (R73), or the money that came with some of theirs in it (R77). It's owed only while that still counts as spent, or as earned. */
    val entryId: Long? = null,
    /** As an entry's `paysFor`. */
    val paysFor: Long? = null,
) {
    /** What `paysFor` calls it. */
    val key: Long get() = entryId ?: -id
}

/** A bill, or one that ends after [total] payments: an installment or a DPS (R31, R52). */
@Entity(tableName = "bill", indices = [Index("receiverId")])
data class BillRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountMinor: Long,
    val currency: String = Money.BDT,
    /** Its amount changes each time, as electricity does. */
    val isAbout: Boolean = false,
    /** The first due date it goes by; the others follow every [everyMonths]. */
    val firstDueOn: String,
    val everyMonths: Int = 1,
    val total: Int? = null,
    /** How many were paid before it was added. */
    val paidBefore: Int = 0,
    /** Who it's paid to, once known: the payments to them pay it (R33). */
    val receiverId: Long? = null,
    val deletedAt: Long? = null,
    /** A DPS or another deposit, so it counts as saved and not as spent. */
    @ColumnInfo(defaultValue = "0") val saving: Boolean = false,
    /** The part of the plan it comes out of, 0 for your own spending, or empty until you say (R31). */
    val categoryId: Long? = null,
    /** Whether a reminder comes before it's due (R34). */
    @ColumnInfo(defaultValue = "1") val remind: Boolean = true,
    /** What its payments are for, like rent, or empty for Bills. */
    val kindId: Long? = null,
)

/** The answer for one due date. With none it's still to pay. */
@Entity(tableName = "bill_payment", primaryKeys = ["billId", "dueOn"], indices = [Index("entryId")])
data class BillPaymentRow(
    val billId: Long,
    val dueOn: String,
    val status: BillStatus,
    /** Empty when you said it's paid and the app has no entry for it. */
    val entryId: Long? = null,
    val amountMinor: Long,
    val answeredAt: Long,
)

/** Cash that goes out the same way on set days (R64). Stopped, it stays for its days. */
@Entity(tableName = "daily_cost")
data class DailyCostRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountMinor: Long,
    val currency: String = Money.BDT,
    val categoryId: Long? = null,
    /** SUNDAY,MONDAY */
    val weekdays: String,
    /** Asked each day, or added by itself */
    val asks: Boolean = false,
    val startsOn: String,
    val stoppedAt: Long? = null,
    /** Where it stands in the list, once you put them in order. */
    @ColumnInfo(defaultValue = "0") val place: Int = 0,
)

/** One thing of a day that takes several. A cost without any is its own amount. */
@Entity(tableName = "daily_part", indices = [Index("costId")])
data class DailyPartRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val costId: Long, val name: String, val amountMinor: Long, val categoryId: Long? = null, /** Not on each of its days, so the question can be answered without it. */ @ColumnInfo(defaultValue = "0") val sometimes: Boolean = false)

/** A day that's answered: added as [entryId], or with none not that day. Of a day in parts the other entries are in [more], "12,13". */
@Entity(tableName = "daily_cost_day", primaryKeys = ["costId", "day"])
data class DailyDayRow(val costId: Long, val day: String, val entryId: Long? = null, @ColumnInfo(defaultValue = "") val more: String = "") {
    val entries: List<Long> get() = listOfNotNull(entryId) + more.split(',').mapNotNull(String::toLongOrNull)
}

/** Your own days off, one or a range, for every daily cost. */
@Entity(tableName = "day_off")
data class DayOffRow(@PrimaryKey(autoGenerate = true) val id: Long = 0, val fromOn: String, val toOn: String)

/** A government holiday you ticked or unticked; the list itself is in the app. */
@Entity(tableName = "holiday_choice")
data class HolidayChoiceRow(@PrimaryKey val holidayKey: String, val counted: Boolean)

/** Kinds are stored as lowercase words (08), never as enum positions. */
class Words {
    @TypeConverter fun fromDirection(d: Direction): String = d.name.lowercase()
    @TypeConverter fun toDirection(s: String): Direction = Direction.valueOf(s.uppercase())
    @TypeConverter fun fromKind(k: EntryKind): String = k.word
    @TypeConverter fun toKind(s: String): EntryKind = EntryKind.of(s)
    @TypeConverter fun fromSide(s: LoanSide): String = s.name.lowercase()
    @TypeConverter fun toSide(s: String): LoanSide = LoanSide.valueOf(s.uppercase())
    @TypeConverter fun fromBill(s: BillStatus): String = s.name.lowercase()
    @TypeConverter fun toBill(s: String): BillStatus = BillStatus.valueOf(s.uppercase())
    @TypeConverter fun fromCountAs(c: CountAs): String = c.name.lowercase()
    @TypeConverter fun toCountAs(s: String): CountAs = CountAs.valueOf(s.uppercase())
}
