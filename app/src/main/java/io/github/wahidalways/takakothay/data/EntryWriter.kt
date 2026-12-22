package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Entry
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.PAIR_WITHIN
import io.github.wahidalways.takakothay.core.ReceiverRule
import io.github.wahidalways.takakothay.core.cashBalance
import io.github.wahidalways.takakothay.core.cashCount
import io.github.wahidalways.takakothay.core.categoryFor
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.core.earlierToTag
import io.github.wahidalways.takakothay.core.pairOwnTransfers
import io.github.wahidalways.takakothay.sms.Reading
import io.github.wahidalways.takakothay.sms.RuleFile
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.SmsReader
import java.time.Instant

/** One SMS as the phone gives it: the sender, the text, when it was sent and received, and the SIM. */
data class Sms(val from: String, val body: String, val sentAt: Long, val receivedAt: Long = sentAt, val subId: Int? = null)

/** What the Make an entry form gives. [countAs] is spent, in or transfer; [accountId] empty makes the sender's first account. */
data class MadeEntry(val countAs: CountAs, val amountMinor: Long, val name: String, val categoryId: Long?, val accountId: Long?, val occurredAt: Long)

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
        // their own kind when M2's balances need it.
        val kind = if (account == null) "wallet" else "bank"
        val tail = account?.filter(Char::isDigit)?.takeLast(4).orEmpty()
        val same = dao.accountsLike(senderId, kind, tail)
        val known = same.firstOrNull { it.subId == sms.subId?.toString().orEmpty() }
            ?: same.firstOrNull { it.subId.isEmpty() || sms.subId == null }
        val accountId = known?.id ?: dao.insertAccount(
            // A brand already split by SIM (below) gets one more account for one more SIM
            AccountRow(kind = kind, senderId = senderId, numberTail = tail, subId = if (same.isEmpty()) "" else sms.subId.toString(), currency = r.sender.currency),
        )
        val direction = Direction.valueOf(r.direction.name)
        val amount = r.amount.minor
        val balance = r.money("balance")?.minor
        val trxId = r.fields["trxid"]

        // R11 (08 "No duplicates"): the same ID, or with no ID the same amount within 10 minutes unless the balances differ
        val duplicate = if (trxId != null) dao.entryByTrx(accountId, trxId, direction) != null
        else dao.smsEntriesNear(accountId, direction, amount, sms.sentAt - DUPLICATE_WITHIN, sms.sentAt + DUPLICATE_WITHIN)
            .any { it.balanceAfterMinor == null || balance == null || it.balanceAfterMinor == balance }
        if (duplicate) return Written.DUPLICATE.also { save(sms, fingerprint, senderId, "ignored", DUPLICATE) }

        val type = EntryKind.valueOf(r.type.name)
        val receiverId = r.fields["who"]?.let { receiver(it) }
        val rule = receiverId?.let { dao.rule(it) }?.let { ReceiverRule(it.receiverId, it.categoryId, it.deletedAt?.let(Instant::ofEpochMilli)) }
        dao.insertEntry(
            EntryRow(
                accountId = accountId, counterAccountId = cashWallet(type, accountId, sms.sentAt), direction = direction, type = type,
                amountMinor = amount, currency = r.sender.currency, feeMinor = r.money("fee")?.minor, balanceAfterMinor = balance,
                occurredAt = sms.sentAt, receiverId = receiverId, categoryId = listOfNotNull(rule).categoryFor(receiverId),
                trxId = trxId, smsId = save(sms, fingerprint, senderId, "entry"), source = "sms",
            ),
        )
        if (tail.isEmpty() && sms.subId != null) splitBySim(accountId)
        pairNear(sms.sentAt)
        return Written.ENTRY
    }

    /**
     * "Make an entry" from an Unread SMS (R9, flow F1). The entry keeps the SMS, so it can be hidden but never deleted
     * (08). False when the SMS isn't waiting any more, such as after a second tap on Save.
     */
    suspend fun make(smsId: Long, made: MadeEntry): Boolean = db.withTransaction {
        val sms = dao.sms(smsId)?.takeIf { it.status == "unread" } ?: return@withTransaction false
        // shortcut: a sender with no account yet gets a wallet; a bank's first readable SMS then adds its numbered account
        val accountId = made.accountId ?: dao.insertAccount(AccountRow(kind = "wallet", senderId = sms.senderId, currency = Money.BDT))
        dao.insertEntry(
            EntryRow(
                accountId = accountId, direction = if (made.countAs == CountAs.IN) Direction.IN else Direction.OUT,
                type = when (made.countAs) { CountAs.IN -> EntryKind.RECEIVED; CountAs.TRANSFER -> EntryKind.TRANSFER; else -> EntryKind.PAYMENT },
                countAs = made.countAs, amountMinor = made.amountMinor, currency = Money.BDT, occurredAt = made.occurredAt, name = made.name.trim(),
                categoryId = made.categoryId.takeIf { made.countAs == CountAs.SPENT }, smsId = smsId, source = "hand",
            ),
        )
        dao.moveSms(smsId, "entry", "", now())
        pairNear(made.occurredAt)
        true
    }

    /** Cash you take out goes into the Cash wallet and cash in comes out of it (R22), once the wallet has started. */
    private suspend fun cashWallet(type: EntryKind, accountId: Long, at: Long): Long? {
        if (type != EntryKind.CASH_OUT && type != EntryKind.ATM_WITHDRAWAL && type != EntryKind.CASH_IN) return null
        val started = dao.cashStartedAt() ?: return null
        return if (at >= started && accountId in dao.ownAccountIds()) dao.cashWalletId() else null
    }

    /**
     * Two SIMs with the same wallet brand become two accounts (07 decision 2). The SIMs' SMS must overlap in time: a
     * replaced SIM gets a new number from Android too, but its SMS only start after the old one's end. An account
     * number is the same account on any SIM, so only wallets split.
     */
    private suspend fun splitBySim(accountId: Long) {
        val account = dao.account(accountId) ?: return
        if (account.subId.isNotEmpty()) return
        val sims = dao.simSpans(accountId)
        if (sims.zipWithNext().none { (a, b) -> b.first < a.last }) return
        dao.updateAccount(account.copy(subId = sims.first().subId.toString()))
        sims.drop(1).forEach { dao.moveSim(accountId, dao.insertAccount(account.copy(id = 0, subId = it.subId.toString())), it.subId) }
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
        const val DISMISSED = "dismissed"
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

/**
 * Setup's "Which of these are yours?" (R24, flow A1 step 5): [ids] are yours, every other account stays out of the
 * totals. A pair with an account that isn't yours comes apart, since that money did leave or reach you.
 */
suspend fun AppDb.setOwn(ids: Set<Long>) = withTransaction {
    val dao = dao()
    dao.setOwnAccounts(ids)
    val own = dao.ownAccountIds().toSet()
    val rows = dao.entriesBetween(Long.MIN_VALUE, Long.MAX_VALUE)
    val account = rows.associate { it.id to it.accountId }
    val apart = rows.map { e ->
        if (e.pairEntryId == null || (e.accountId in own && account[e.pairEntryId] in own)) e
        else e.copy(pairEntryId = null, countAs = e.type.defaultCountAs())
    }
    val paired = pairOwnTransfers(apart.map { it.toCore() }, own, dao.cashWalletId() ?: -1)
    val after = apart.zip(paired) { row, e -> row.copy(countAs = e.countAs, pairEntryId = e.pairEntryId) }
    dao.updateEntries(after.filterIndexed { i, e -> e != rows[i] })
}

/** The Cash wallet (R22), made at [at] with nothing in it if there's none yet: six months of cash outs were spent before. */
suspend fun AppDb.startCashWallet(at: Long): Long = withTransaction {
    val dao = dao()
    dao.cashWalletId() ?: dao.insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))
        .also { dao.insertCashCount(CashCountRow(countedAt = at, countedMinor = 0, expectedMinor = 0, currency = Money.BDT)) }
}

/** "Cash on you now", in setup and later (R22): the wallet becomes [countedMinor], with one entry for the difference. */
suspend fun AppDb.countCash(countedMinor: Long, at: Long) = withTransaction {
    val dao = dao()
    val wallet = startCashWallet(at)
    val counted = Money(countedMinor)
    val expected = cashBalance(dao.entriesBetween(Long.MIN_VALUE, Long.MAX_VALUE).map { it.toCore() }, wallet)
    val entryId = cashCount(counted, expected)?.let { (kind, amount) ->
        val direction = if (kind == EntryKind.CASH_NOT_ITEMISED) Direction.OUT else Direction.IN
        dao.insertEntry(EntryRow(accountId = wallet, direction = direction, type = kind, amountMinor = amount.minor, currency = amount.currency, occurredAt = at, source = "count"))
    }
    dao.insertCashCount(CashCountRow(countedAt = at, countedMinor = countedMinor, expectedMinor = expected.minor, currency = Money.BDT, entryId = entryId))
}
