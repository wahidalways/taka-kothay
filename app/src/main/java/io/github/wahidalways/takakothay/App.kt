package io.github.wahidalways.takakothay

import android.app.Application
import android.content.Context
import android.util.Log
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Daily
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.Lock
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.bills
import io.github.wahidalways.takakothay.data.checks
import io.github.wahidalways.takakothay.data.daily
import io.github.wahidalways.takakothay.reading.Alerts
import io.github.wahidalways.takakothay.reading.Inbox
import io.github.wahidalways.takakothay.reading.SmsSync
import io.github.wahidalways.takakothay.sms.SmsReader
import io.github.wahidalways.takakothay.ui.EntriesData
import io.github.wahidalways.takakothay.ui.Tour
import io.github.wahidalways.takakothay.ui.UndoBar
import io.github.wahidalways.takakothay.ui.debts
import io.github.wahidalways.takakothay.ui.freed
import io.github.wahidalways.takakothay.ui.goals
import io.github.wahidalways.takakothay.ui.months
import io.github.wahidalways.takakothay.ui.Shown
import io.github.wahidalways.takakothay.ui.saving
import io.github.wahidalways.takakothay.ui.shownOf
import io.github.wahidalways.takakothay.updates.Updates
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

class App : Application() {
    val container by lazy { AppContainer(this) }
}

val Context.container: AppContainer get() = (applicationContext as App).container

/** The one hand-written container (07 decision "Wiring"): built on first use, so app start-up does no heavy work. */
class AppContainer(context: Context) {
    /** Work that must outlive a screen, like the import while the phone rotates. A failed catch-up runs again on the next open. */
    val scope = CoroutineScope(
        // Only the error's kind is logged: its message could quote an SMS
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, e -> Log.w("TakaKothay", "stopped: ${e.javaClass.name}") },
    )
    // Read beside the database, not before it: that's a third of the wait for Home
    private val reads = scope.async { SmsReader.bundled() }
    val files by lazy { runBlocking { reads.await() } }
    /** The senders by their rule file's name, as `account.senderId` keeps it. */
    val senders by lazy { files.entries.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") to it } }.toMap() }
    val settings = Settings(context)

    // A restored backup first: nothing has the database open yet
    val db = runBlocking { Backups.takeRestored(context, settings) }.let { AppDb.open(context) }
    val backups = Backups(context, db, settings)
    val nightly = Nightly(context, settings, backups)

    /** What Home and Entries show. Kept for a moment without a screen, so turning the phone doesn't read it all again. */
    private val reading = reading(db, settings)
    val entries = reading.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    /** The same read afresh, for work with no screen: [entries] keeps what the last screen saw. */
    suspend fun entriesNow(): EntriesData = reading.first()

    /** What may be shown to anyone who hasn't proved it's you, like whoever opens the browser. */
    val shown: Flow<Shown> = combine(settings.hides, settings.gone, settings.hiddenAccounts, settings.lock, settings.shownAnyway) { hides, gone, away, lock, anyway -> shownOf(hides, gone, away, lock.pin == null && !anyway) }
        .combine(settings.reports) { shown, reports -> shown.copy(reports = !reports.away) }

    private val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    val updates = Updates(settings, version)
    val writer by lazy { EntryWriter(db, version, files, off = { settings.banksOff.first() }) }
    val sync by lazy { SmsSync(Inbox(context.contentResolver), db, writer, settings, files) }
    val alerts by lazy { Alerts(context) }
    val undo = UndoBar(scope)
    val tour = Tour()
    val lock = Lock()
}

/** What Home and Entries show, from [db] and [settings]. */
internal fun reading(db: AppDb, settings: Settings): Flow<EntriesData> = db.dao().let { combine(it.entryLines(), it.accounts(), it.categories(), it.unreadSms(), db.checks()) { lines, accounts, categories, unread, checks -> { way: MonthWay, bills: List<Bill>, no: Triple<List<Long>, Daily, Set<String>>, plan: MonthPlan? -> EntriesData(lines.saving(categories), accounts, categories, unread, checks, way, bills, no.first.toSet(), way.months(lines).let { m -> plan?.on(m.of(LocalDate.now(DHAKA)), m) }, no.second, no.third, said = plan) } } }
    .let { combine(it, settings.ownWay, settings.savedMoney, settings.saidPay) { data, own, saved, pay -> { way: MonthWay, bills: List<Bill>, no: Triple<List<Long>, Daily, Set<String>>, plan: MonthPlan? -> data(way, bills, no, plan).copy(own = own, savedMoney = saved, saidPay = pay.takeIf { own }) } } }
    .let { combine(it, settings.monthWay, db.bills(), combine(db.dao().noBills(), combine(db.daily(), settings.eveningAt) { daily, at -> daily.copy(at = at) }, settings.noted, ::Triple), settings.monthPlan) { data, way, bills, no, plan -> data(way, bills, no, plan) } }
    .let { combine(it, db.dao().loans(), db.dao().loanNotes(), settings.plans, combine(db.dao().goals(), db.dao().goalPuts(), db.dao().goalMonths(), ::goals)) { data, loans, notes, plans, goals -> data.copy(debts = debts(loans, data.lines, notes), plans = plans, goals = goals).freed(LocalDate.now(DHAKA)) } }
    .let { combine(it, db.dao().events()) { data, events -> data.copy(events = events) } }
