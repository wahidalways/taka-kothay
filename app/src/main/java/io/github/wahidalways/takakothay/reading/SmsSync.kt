package io.github.wahidalways.takakothay.reading

import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryWriter
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.Sms
import io.github.wahidalways.takakothay.data.Written
import io.github.wahidalways.takakothay.sms.RuleFile
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/** The first import (R2), the catch-up on each open (R4) and a new sender's 6 months (R6), one at a time. */
class SmsSync(
    private val inbox: Inbox,
    private val db: AppDb,
    private val writer: EntryWriter,
    private val settings: Settings,
    files: Map<String, RuleFile>,
) {
    /** The import's progress for the Reading screen, then what it found (flow A1 step 4). */
    data class Import(val done: Int = 0, val total: Int = 0, val money: Int = 0, val found: Found? = null, val failed: Boolean = false)

    data class Found(val money: Int, val bySender: List<Pair<Sender, Int>>, val unread: Int)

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
            val written = writer.writeAll(batch, keepIgnoredFrom = now - KEEP_IGNORED)
            _import.update { it.copy(done = it.done + batch.size, money = it.money + written.count { w -> w == Written.ENTRY || w == Written.UNREAD }) }
        }
        settings.firstImportDone(position(all, now) ?: now, senders.keys)
        _import.update { it.copy(found = found()) }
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
        sms.chunked(BATCH).forEach { writer.writeAll(it, onFake) }
        // Only catch-up moves the position, and only after its batches are saved (07 section 4)
        position(sms, now)?.let { settings.caughtUpTo(it) }
    }

    /** Never past [now]: an SMS dated ahead (a wrong clock) would hide everything that arrives before that date. */
    private fun position(sms: List<Sms>, now: Long): Long? = sms.maxOfOrNull { it.receivedAt }?.coerceAtMost(now)

    private suspend fun found(): Found {
        val counts = db.dao().moneySmsCounts()
        val bySender = counts.groupBy { it.senderId }.mapNotNull { (id, rows) -> senders[id]?.let { it to rows.sumOf { r -> r.n } } }.sortedByDescending { it.second }
        return Found(bySender.sumOf { it.second }, bySender, counts.filter { it.status == "unread" }.sumOf { it.n })
    }

    private companion object {
        const val BATCH = 200
        const val DAY = 24 * 60 * 60 * 1000L

        /** 08: SMS that would be Ignored and are older than 30 days aren't kept by an import. */
        const val KEEP_IGNORED = 30 * DAY

        fun sixMonthsBefore(now: Long): Long = Instant.ofEpochMilli(now).atZone(DHAKA).minusMonths(6).toInstant().toEpochMilli()
    }
}
