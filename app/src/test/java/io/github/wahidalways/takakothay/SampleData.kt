package io.github.wahidalways.takakothay

import android.content.Context
import android.content.res.Configuration
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.ui.exact
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashCountRow
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.Sheet
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.ownSettings
import io.github.wahidalways.takakothay.data.startCashWallet
import io.github.wahidalways.takakothay.sms.SmsReader
import io.github.wahidalways.takakothay.sync.ExcelChoice
import io.github.wahidalways.takakothay.sync.Record
import io.github.wahidalways.takakothay.sync.records
import io.github.wahidalways.takakothay.sync.workbook
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.Shown
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.flow.first
import org.robolectric.RuntimeEnvironment

/** The day the sample is looked at. */
val SAMPLE_DAY: LocalDate = LocalDate.of(2026, 12, 20)

private val SENDERS by lazy { SmsReader.bundled().entries.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") to it } }.toMap() }

fun words(language: String): Context = RuntimeEnvironment.getApplication().let { app -> app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }) }

/** Two made-up months, small enough to add up by hand (docs/15): Tk 12,522 spent and Tk 45,678 earned in December, Tk 90,787 held. */
class Sample {
    val db = AppDb.open(RuntimeEnvironment.getApplication(), name = null)
    val settings = ownSettings()
    var bkash = 0L
    var dbbl = 0L
    var nagad = 0L
    var cash = 0L
    private var nextSms = 0

    fun at(day: String, hour: Int = 13) = LocalDate.parse(day).atTime(hour, 30).atZone(DHAKA).toInstant().toEpochMilli()

    suspend fun category(key: String) = db.dao().categories().first().first { it.builtInKey == key }.id

    suspend fun account(sender: String, kind: String, tail: String = "") = db.dao().insertAccount(AccountRow(kind = kind, senderId = sender, numberTail = tail, currency = Money.BDT))

    suspend fun sms(sender: String, body: String, at: Long, status: String = "entry") =
        db.dao().insertSms(SmsRow(fingerprint = "sample ${++nextSms}", sender = sender, senderId = if (status == "fake") "" else sender, sentAt = at, receivedAt = at, body = body, status = status, statusAt = at, readByVersion = "1"))

    /** An entry told by an SMS that has its balance and TrxID. */
    suspend fun told(account: Long, sender: String, day: String, taka: Long, who: String, type: EntryKind = EntryKind.PAYMENT, category: String? = null, balance: Long? = null, make: (EntryRow) -> EntryRow = { it }): Long {
        val out = type != EntryKind.RECEIVED
        val row = make(EntryRow(
            accountId = account, direction = if (out) Direction.OUT else Direction.IN, type = type, countAs = type.defaultCountAs(), amountMinor = taka * 100, currency = Money.BDT,
            occurredAt = at(day), name = who, categoryId = category?.let { category(it) }, balanceAfterMinor = balance, trxId = "TRX${100 + nextSms}", source = "sms",
        ))
        fun money(minor: Long) = Money(minor).exact(Lang.EN)
        val body = "${if (out) "Paid" else "Received"} ${money(row.amountMinor)} ${if (out) "to" else "from"} $who. Fee ${money(row.feeMinor ?: 0)}." + (balance?.let { " Balance ${money(it)}." } ?: "") + " TrxID ${row.trxId}"
        return db.dao().insertEntry(row.copy(smsId = sms(sender, body, row.occurredAt)))
    }

    suspend fun fill(): Sample {
        settings.setMonthWay(MonthWay.CALENDAR)
        settings.setMonthPlan(MonthPlan(save = false, 15_000_00), YearMonth.of(2026, 12))
        settings.setShownAnyway()
        cash = db.startCashWallet(at("2026-11-01"))
        bkash = account("bkash", "wallet")
        dbbl = account("dutch-bangla-bank", "bank", "1234")
        nagad = account("nagad", "wallet")
        val pay = { e: EntryRow -> e.copy(isSalary = true, known = true) }
        told(dbbl, "dutch-bangla-bank", "2026-11-01", 44_321, "Demo Ltd", EntryKind.RECEIVED, balance = 50_524_35, make = pay)
        told(dbbl, "dutch-bangla-bank", "2026-11-05", 3_000, "Shwapno", category = "groceries", balance = 47_524_35)
        told(dbbl, "dutch-bangla-bank", "2026-12-01", 45_678, "Demo Ltd", EntryKind.RECEIVED, balance = 93_202_35, make = pay)
        told(dbbl, "dutch-bangla-bank", "2026-12-03", 2_350, "Shwapno", category = "groceries", balance = 90_852_35)
        told(dbbl, "dutch-bangla-bank", "2026-12-10", 5_000, "Demo DPS", EntryKind.TRANSFER, "saved", 85_852_35) { it.copy(known = true) }
        told(dbbl, "dutch-bangla-bank", "2026-12-12", 1_400, "Shwapno", category = "groceries", balance = 84_452_35)
        told(bkash, "bkash", "2026-12-02", 6_000, "Ammu", EntryKind.SEND_MONEY, "family", 5_483_55) { it.copy(known = true) }
        told(bkash, "bkash", "2026-12-05", 850, "KFC", category = "food", balance = 4_633_55)
        told(bkash, "bkash", "2026-12-08", 1_050, "Link3", EntryKind.BILL_PAY, "bills", 3_583_55)
        told(bkash, "bkash", "2026-12-09", 650, "KFC", category = "food", balance = 2_933_55)
        told(bkash, "bkash", "2026-12-15", 2_345, "01700000000", EntryKind.RECEIVED, balance = 5_278_55)
        told(bkash, "bkash", "2026-12-18", 2_000, "Demo Agent", EntryKind.CASH_OUT, balance = 3_241_55) { it.copy(feeMinor = 37_00, counterAccountId = cash) }
        told(nagad, "nagad", "2026-12-11", 125, "Demo Tea", category = "food", balance = 1_153_10)
        db.dao().insertEntry(EntryRow(accountId = cash, direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 60_00, currency = Money.BDT, occurredAt = at("2026-12-19"), name = "Rickshaw", categoryId = category("transport"), source = "hand"))
        db.dao().saveCashCount(CashCountRow(countedAt = at("2026-12-20", 9), countedMinor = 1_940_00, expectedMinor = 1_940_00, currency = Money.BDT))
        // None of these may ever leave the phone
        told(nagad, "nagad", "2026-12-10", 0, "Demo Secret") { it.copy(amountMinor = 777_77, hiddenAt = 1) }
        db.dao().insertEntry(EntryRow(accountId = cash, direction = Direction.OUT, type = EntryKind.CASH_SPEND, countAs = CountAs.SPENT, amountMinor = 888_88, currency = Money.BDT, occurredAt = at("2026-12-13"), name = "Demo Gone", source = "hand", deletedAt = 1))
        sms("bkash", "Your verification code is 424242", at("2026-12-14"), "ignored")
        sms("bkash", "You have received Tk 999.99. Balance Tk 999.99", at("2026-12-14"), "fake")
        return this
    }

    suspend fun data(): EntriesData = reading(db, settings).first()

    suspend fun records(shown: Shown = Shown(), language: String = "en", today: LocalDate = SAMPLE_DAY): List<Record> =
        data().records(db.dao().entryDetails(), SENDERS, words(language), shown, settings.accent.first(), today)

    suspend fun workbook(choice: ExcelChoice, language: String = "en", away: Set<Long> = emptySet()): List<Sheet> =
        data().workbook(choice, db.dao().entryDetails(), SENDERS, words(language), away, SAMPLE_DAY)

    fun close() = db.close()
}
