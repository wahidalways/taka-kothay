package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Entry
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.PAIR_WITHIN
import io.github.wahidalways.takakothay.core.ReceiverRule
import io.github.wahidalways.takakothay.core.categoryFor
import io.github.wahidalways.takakothay.core.earlierToTag
import io.github.wahidalways.takakothay.core.pairOwnTransfers
import io.github.wahidalways.takakothay.sms.Reading
import io.github.wahidalways.takakothay.sms.RuleFile
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.SmsReader
import java.time.Instant

/** One SMS as the phone gives it: the sender, the text, when it was sent and received, and the SIM. */
data class Sms(val from: String, val body: String, val sentAt: Long, val receivedAt: Long = sentAt, val subId: Int? = null)

/** What writing an SMS did. */
enum class Written { SEEN_BEFORE, NOT_MONEY, FAKE, IGNORED, UNREAD, DUPLICATE, ENTRY }

/**
 * The entry writer's M1 parts (07 section 4): each SMS is read once by its fingerprint, a transaction is never logged
 * twice (R11), own transfers pair (R24), and receiver rules tag new entries (R14). Everything for one SMS is one
 * database transaction. [flags] are the regex flags for [SmsReader]: none on the phone.
 */
class EntryWriter(
    private val db: AppDb,
    private val version: String,
    files: Map<String, RuleFile> = SmsReader.bundled(),
    flags: Int = 0,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val reader = SmsReader(files.values.toList(), flags)
    private val senderIds = files.entries.mapNotNull { (file, rules) -> rules.sender?.let { it to file.removeSuffix(".toml") } }.toMap()
    private val dao = db.dao()

    /** Writes one SMS; [onFake] gets the brand a fake pretends to be, after the SMS is saved (R59). */
    suspend fun write(sms: Sms, onFake: ((Sender, Sms) -> Unit)? = null): Written = writeAll(listOf(sms), onFake).single()

    /**
     * Writes [batch] in one transaction, as the import does a few hundred at a time (07 section 4). Ignored and fake
     * SMS that arrived before [keepIgnoredFrom] aren't kept at all (08 `sms_message`).
     */
    suspend fun writeAll(batch: List<Sms>, onFake: ((Sender, Sms) -> Unit)? = null, keepIgnoredFrom: Long = 0): List<Written> {
        val done = db.withTransaction { batch.map { one(it, keepIgnoredFrom) } }
        if (onFake != null) done.forEachIndexed { i, (_, brand) -> brand?.let { onFake(it, batch[i]) } }
        return done.map { it.first }
    }

    private suspend fun one(sms: Sms, keepIgnoredFrom: Long): Pair<Written, Sender?> {
        val fingerprint = SmsReader.fingerprint(sms.from, sms.sentAt, sms.body)
        if (dao.smsId(fingerprint) != null) return Written.SEEN_BEFORE to null
        val keep = sms.receivedAt >= keepIgnoredFrom
        return when (val r = reader.read(sms.from, sms.body)) {
            Reading.NotMoney -> Written.NOT_MONEY to null // personal SMS are never stored (08)
            is Reading.Fake -> (Written.FAKE to r.brand).also { if (keep) save(sms, fingerprint, "", "fake") }
            is Reading.Unread -> (Written.UNREAD to null).also { save(sms, fingerprint, senderIds.getValue(r.sender), "unread") }
            is Reading.Ignored -> (Written.IGNORED to null).also { if (keep) save(sms, fingerprint, senderIds.getValue(r.sender), "ignored", r.why) }
            is Reading.Entry -> entry(sms, fingerprint, r) to null
        }
    }

    private suspend fun entry(sms: Sms, fingerprint: String, r: Reading.Entry): Written {
        val senderId = senderIds.getValue(r.sender)
        val account = r.fields["account"]
        // shortcut: an SMS that names an account number is a bank's, one that doesn't is a wallet's; cards (R25) get
        // their own kind when M2's balances need it. The SIM split (08 `account.subId`) comes with the accounts step, M1.8.
        val kind = if (account == null) "wallet" else "bank"
        val tail = account?.filter(Char::isDigit)?.takeLast(4).orEmpty()
        val accountId = dao.accountId(senderId, kind, tail, "")
            ?: dao.insertAccount(AccountRow(kind = kind, senderId = senderId, numberTail = tail, currency = r.sender.currency))
        val direction = Direction.valueOf(r.direction.name)
        val amount = r.amount.minor
        val balance = r.money("balance")?.minor
        val trxId = r.fields["trxid"]

        // R11 (08 "No duplicates"): the same ID, or with no ID the same amount within 10 minutes unless the balances differ
        val duplicate = if (trxId != null) dao.entryByTrx(accountId, trxId, direction) != null
        else dao.smsEntriesNear(accountId, direction, amount, sms.sentAt - DUPLICATE_WITHIN, sms.sentAt + DUPLICATE_WITHIN)
            .any { it.balanceAfterMinor == null || balance == null || it.balanceAfterMinor == balance }
        if (duplicate) return Written.DUPLICATE.also { save(sms, fingerprint, senderId, "ignored", DUPLICATE) }

        val receiverId = r.fields["who"]?.let { receiver(it) }
        val rule = receiverId?.let { dao.rule(it) }?.let { ReceiverRule(it.receiverId, it.categoryId, it.deletedAt?.let(Instant::ofEpochMilli)) }
        dao.insertEntry(
            EntryRow(
                accountId = accountId, direction = direction, type = EntryKind.valueOf(r.type.name),
                amountMinor = amount, currency = r.sender.currency, feeMinor = r.money("fee")?.minor, balanceAfterMinor = balance,
                occurredAt = sms.sentAt, receiverId = receiverId, categoryId = listOfNotNull(rule).categoryFor(receiverId),
                trxId = trxId, smsId = save(sms, fingerprint, senderId, "entry"), source = "sms",
            ),
        )
        pairNear(sms.sentAt)
        return Written.ENTRY
    }

    /** Pairs own transfers around a new entry (R24). Earlier writes already paired everything else. */
    private suspend fun pairNear(at: Long) {
        val within = PAIR_WITHIN.toMillis()
        val rows = dao.entriesBetween(at - within, at + within)
        val paired = pairOwnTransfers(rows.map { it.toCore() }, dao.ownAccountIds().toSet(), dao.cashWalletId() ?: -1)
        dao.updateEntries(rows.zip(paired).filter { (row, e) -> row.pairEntryId != e.pairEntryId }.map { (row, e) -> row.copy(countAs = e.countAs, pairEntryId = e.pairEntryId) })
    }

    private suspend fun receiver(who: String): Long {
        val key = SmsReader.receiverKey(who)
        return dao.receiverId(key) ?: dao.insertReceiver(ReceiverRow(kind = if (SmsReader.isNumber(key)) "number" else "shop", key = key, name = who.trim()))
    }

    private suspend fun save(sms: Sms, fingerprint: String, senderId: String, status: String, reason: String = ""): Long =
        dao.insertSms(
            SmsRow(
                fingerprint = fingerprint, sender = sms.from.trim(), senderId = senderId, sentAt = sms.sentAt,
                receivedAt = sms.receivedAt, subId = sms.subId, status = status, reason = reason, statusAt = now(), readByVersion = version,
                // A one-time code is blacked out before it's stored (07 section 7); the rest of the text stays as sent
                body = if (reason == CODE) sms.body.replace(CODE_DIGITS, "••••") else sms.body,
            ),
        )

    companion object {
        const val DUPLICATE = "duplicate"
        private const val CODE = "code"
        private val CODE_DIGITS = Regex("[0-9০-৯]{4,}")

        /** R11 names the time but no window (08, my call). */
        private const val DUPLICATE_WITHIN = 10 * 60_000L
    }
}

fun EntryRow.toCore(): Entry = Entry(
    id = id, accountId = accountId, direction = direction, kind = type, amount = Money(amountMinor, currency),
    occurredAt = Instant.ofEpochMilli(occurredAt), countAs = countAs, counterAccountId = counterAccountId,
    fee = feeMinor?.let { Money(it, currency) }, receiverId = receiverId, categoryId = categoryId, categoryOneOff = categoryOneOff,
    fromSms = smsId != null, pairEntryId = pairEntryId, hiddenAt = hiddenAt?.let(Instant::ofEpochMilli), deletedAt = deletedAt?.let(Instant::ofEpochMilli),
)

/**
 * Tag once (R14): the receiver's rule now gives [categoryId], made, changed or brought back from Recently deleted.
 * With [alsoEarlier], its earlier entries move too, except one-offs (R15).
 */
suspend fun AppDb.tag(receiverId: Long, categoryId: Long, alsoEarlier: Boolean = false) = withTransaction {
    val dao = dao()
    dao.upsertRule((dao.rule(receiverId) ?: ReceiverRuleRow(receiverId = receiverId, categoryId = categoryId)).copy(categoryId = categoryId, deletedAt = null))
    if (alsoEarlier) dao.updateEntries(earlierToTag(receiverId, categoryId).map { it.copy(categoryId = categoryId) })
}

/** The entries "Also tag the N earlier ones?" would change (R14). */
suspend fun AppDb.earlierToTag(receiverId: Long, categoryId: Long): List<EntryRow> {
    val rows = dao().entriesOf(receiverId)
    val ids = rows.map { it.toCore() }.earlierToTag(receiverId, categoryId).map { it.id }.toSet()
    return rows.filter { it.id in ids }
}

/** Names a number (R16), "01711… → Ammu"; its entries then show the name. Returns the person. */
suspend fun AppDb.nameNumber(receiverId: Long, name: String): Long = withTransaction {
    val dao = dao()
    val receiver = dao.receiver(receiverId) ?: error("no receiver $receiverId")
    receiver.personId?.also { dao.renamePerson(it, name) }
        ?: dao.insertPerson(PersonRow(name = name)).also { dao.updateReceiver(receiver.copy(personId = it)) }
}
