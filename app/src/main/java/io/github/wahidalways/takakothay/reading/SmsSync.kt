package io.github.wahidalways.takakothay.reading

import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.KEEP_IGNORED
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.data.Written
import io.github.wahidalways.takakothay.data.findSalaries
import io.github.wahidalways.takakothay.data.joinMoves
import io.github.wahidalways.takakothay.data.knowShops
import io.github.wahidalways.takakothay.data.payBills
import io.github.wahidalways.takakothay.data.takeOverFromTyping
import io.github.wahidalways.takakothay.sms.RuleFile
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The first import (R2), the catch-up on each open (R4) and a new sender's 6 months (R6), one at a time. */
class SmsSync(
    private val inbox: Inbox,
    private val db: AppDb,
    private val writer: EntryWriter,
    private val settings: Settings,
    files: Map<String, RuleFile>,
) {
    /** The import's progress: SMS read so far, and what they gave (flow A1 step 4). */
    data class Import(val done: Int = 0, val total: Int = 0, val found: Found? = null, val finished: Boolean = false, val failed: Boolean = false)

    /** Money SMS by sender, the busiest first, and by month over the 6 months, so 7 calendar months. */
    data class Found(val bySender: List<Pair<Sender, Int>>, val byMonth: List<Pair<YearMonth, Int>>, val unread: Int, val from: LocalDate, val typed: Int = 0) {
        val money: Int get() = bySender.sumOf { it.second }
    }

    private val _import = MutableStateFlow(Import())
    val import: StateFlow<Import> = _import

    private val senders = files.entries.mapNotNull { (file, rules) -> rules.sender?.let { file.removeSuffix(".toml") to it } }.toMap()
    private val lock = Mutex()

    /** The last 6 months, oldest first, a few hundred per transaction; no notifications for old SMS (07 section 4). */
    suspend fun firstImport() = lock.withLock {
        if (settings.firstImportDone()) return@withLock
        _import.value = Import()
        try {
            readSixMonths()
        } catch (e: Exception) {
            _import.update { it.copy(failed = true) } // batches already saved stay; Try again reads past them
            throw e
        }
    }

    private suspend fun readSixMonths() {
        val now = System.currentTimeMillis()
        val all = inbox.since(sixMonthsBefore(now))
        _import.value = Import(0, all.size)
        all.chunked(BATCH).forEach { batch ->
            writer.writeAll(batch, keepIgnoredFrom = now - KEEP_IGNORED)
            val found = found()
            _import.update { it.copy(done = it.done + batch.size, found = found) }
        }
        takeOver(now)
        db.joinMoves()
        db.findSalaries()
        db.payBills()
        db.knowShops()
        settings.firstImportDone(position(all, now) ?: now, senders.keys)
        _import.update { it.copy(finished = true) }
    }

    /** The end of typing it all yourself, once your SMS are read. */
    private suspend fun takeOver(now: Long) = settings.ownSince()?.let {
        db.takeOverFromTyping(it, now)
        settings.tookOver()
    }

    /** Each open: a new sender's last 6 months, then the inbox from a day before the position. A late fake still warns. */
    suspend fun catchUp(onFake: (Sender, Sms) -> Unit) = lock.withLock {
        if (!settings.firstImportDone()) return@withLock
        val now = System.currentTimeMillis()
        val new = senders.keys - settings.sendersRead()
        if (new.isNotEmpty()) {
            val addresses = new.flatMap { senders.getValue(it).addresses }.map { it.lowercase() }.toSet()
            inbox.since(sixMonthsBefore(now)).filter { it.from.trim().lowercase() in addresses }
                .chunked(BATCH).forEach { writer.writeAll(it, keepIgnoredFrom = now - KEEP_IGNORED) }
            settings.sendersRead(new)
        }
        val sms = inbox.since(settings.smsCaughtUpTo() - DAY)
        // Money SMS that weren't here yet: the phone kept the app from hearing them (07 section 4). One from this very minute may still be on its way
        val late = sms.chunked(BATCH).flatMap { it.zip(writer.writeAll(it, onFake)) }
            .filter { (it, done) -> (done == Written.ENTRY || done == Written.UNREAD) && it.receivedAt < now - MINUTE }.maxOfOrNull { it.first.receivedAt }
        if (late != null) settings.cameLate(late)
        takeOver(now)
        db.joinMoves()
        db.findSalaries()
        db.payBills()
        db.knowShops()
        // Only catch-up moves the position, and only after its batches are saved (07 section 4)
        position(sms, now)?.let { settings.caughtUpTo(it) }
    }

    /** Never past [now]: an SMS dated ahead (a wrong clock) would hide everything that arrives before that date. */
    private fun position(sms: List<Sms>, now: Long): Long? = sms.maxOfOrNull { it.receivedAt }?.coerceAtMost(now)

    /** What the database holds, so it's right after a restart too. */
    suspend fun found(): Found {
        val counts = db.dao().moneySmsCounts()
        val bySender = counts.groupBy { it.senderId }.mapNotNull { (id, rows) -> senders[id]?.let { it to rows.sumOf { r -> r.n } } }.sortedByDescending { it.second }
        val from = Instant.ofEpochMilli(sixMonthsBefore(System.currentTimeMillis())).dhakaDate()
        val months = db.dao().moneySmsTimes().groupingBy { YearMonth.from(Instant.ofEpochMilli(it).dhakaDate()) }.eachCount()
        return Found(bySender, (0L..6L).map { YearMonth.from(from).plusMonths(it) }.map { it to (months[it] ?: 0) }, counts.filter { it.status == "unread" }.sumOf { it.n }, from, db.dao().hiddenFromSms())
    }

    private companion object {
        const val BATCH = 200
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * 60 * 1000L

        fun sixMonthsBefore(now: Long): Long = Instant.ofEpochMilli(now).atZone(DHAKA).minusMonths(6).toInstant().toEpochMilli()
    }
}
