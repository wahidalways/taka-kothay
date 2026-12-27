package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Entry
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MOVE_WITHIN
import io.github.wahidalways.takakothay.core.PAIR_WITHIN
import io.github.wahidalways.takakothay.core.Pay
import io.github.wahidalways.takakothay.core.Shops
import io.github.wahidalways.takakothay.core.again
import io.github.wahidalways.takakothay.core.ReceiverRule
import io.github.wahidalways.takakothay.core.balance
import io.github.wahidalways.takakothay.core.cashBalance
import io.github.wahidalways.takakothay.core.cashCount
import io.github.wahidalways.takakothay.core.categoryFor
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.earlierToTag
import io.github.wahidalways.takakothay.core.gaps
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.join
import io.github.wahidalways.takakothay.core.joinMoves
import io.github.wahidalways.takakothay.core.like
import io.github.wahidalways.takakothay.core.next
import io.github.wahidalways.takakothay.core.ownMatches
import io.github.wahidalways.takakothay.core.ownTransfer
import io.github.wahidalways.takakothay.core.LoanPart
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.owed
import io.github.wahidalways.takakothay.core.paidTo
import io.github.wahidalways.takakothay.core.pairOwnTransfers
import io.github.wahidalways.takakothay.core.possibleMoves
import io.github.wahidalways.takakothay.core.sum
import io.github.wahidalways.takakothay.sms.Reading
import io.github.wahidalways.takakothay.sms.RuleFile
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.SmsReader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.Instant
import kotlin.math.abs

/** One SMS as the phone gives it: the sender, the text, when it was sent and received, and the SIM. */
data class Sms(val from: String, val body: String, val sentAt: Long, val receivedAt: Long = sentAt, val subId: Int? = null)

/** What the Make an entry form and the add sheet give. [countAs] is spent, in or transfer; [accountId] empty keeps the entry's own, or makes the sender's first account. */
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
    /** The banks and wallets you turned off, whose SMS aren't read or kept. */
    private val off: suspend () -> Set<String> = { emptySet() },
) {
    private val reader = SmsReader(files.values.toList(), flags)
    private val senderIds = files.entries.mapNotNull { (file, rules) -> rules.sender?.let { it to file.removeSuffix(".toml") } }.toMap()
    private val byAddress = senderIds.entries.flatMap { (sender, id) -> sender.addresses.map { it.lowercase() to id } }.toMap()
    private val dao = db.dao()

    /** Writes one SMS; [onFake] gets the brand a fake pretends to be, after the SMS is saved (R59). */
    suspend fun write(sms: Sms, onFake: ((Sender, Sms) -> Unit)? = null): Written = writeAll(listOf(sms), onFake).single().also { if (it == Written.ENTRY) { db.joinMoves(); db.findSalaries(); db.payBills() } }

    /**
     * Writes [batch] in one transaction, as the import does a few hundred at a time (07 section 4). Ignored and fake
     * SMS that arrived before [keepIgnoredFrom] aren't kept at all (08 `sms_message`).
     */
    suspend fun writeAll(batch: List<Sms>, onFake: ((Sender, Sms) -> Unit)? = null, keepIgnoredFrom: Long = 0): List<Written> {
        val off = off()
        val done = db.withTransaction { batch.map { if (byAddress[it.from.trim().lowercase()] in off) Written.NOT_MONEY to null else one(it, keepIgnoredFrom) } }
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
        val type = EntryKind.valueOf(r.type.name).paidTo(r.fields["who"])
        val direction = Direction.valueOf(r.direction.name)
        val amount = r.amount.minor
        val fee = r.money("fee")?.minor
        val balance = r.money("balance")?.minor
        val before = balance?.let { it + (fee ?: 0) + if (direction == Direction.OUT) amount else -amount }
        val card = if (account == null) r.fields["card"]?.let { cardOf(senderId, it, sms.sentAt, before) } else null
        val numbered = dao.bankAccounts(senderId)
        // A bank's bill SMS names no account. With one numbered account of that bank, it's that one
        val its = card?.accountId ?: if (account == null && type == EntryKind.BILL_PAY) numbered.singleOrNull() else null
        // An SMS that names an account number is a bank's, one that doesn't is a wallet's
        val kind = if (account == null) "wallet" else "bank"
        val tail = account?.filter(Char::isDigit)?.takeLast(4).orEmpty()
        val same = dao.accountsLike(senderId, kind, tail)
        val known = same.firstOrNull { it.subId == sms.subId?.toString().orEmpty() }
            ?: same.firstOrNull { it.subId.isEmpty() || sms.subId == null }
        // A card's or a bill's SMS came before the bank's first one with a number: it's that account
        val first = if (account != null && numbered.isEmpty()) dao.accountsLike(senderId, "wallet", "").singleOrNull() else null
        if (first != null) dao.updateAccount(first.copy(kind = kind, numberTail = tail))
        val accountId = its ?: known?.id ?: first?.id ?: dao.insertAccount(
            // A brand already split by SIM (below) gets one more account for one more SIM
            AccountRow(kind = kind, senderId = senderId, numberTail = tail, subId = if (same.isEmpty()) "" else sms.subId.toString(), currency = r.sender.currency),
        )
        val trxId = r.fields["trxid"]

        // R11 (08 "No duplicates"): the same ID, or with no ID the same kind and amount within 10 minutes unless the
        // balances differ. One made by hand has only a rough kind.
        val duplicate = if (trxId != null) dao.entryByTrx(accountId, trxId, direction) != null
        else dao.smsEntriesNear(accountId, direction, amount, sms.sentAt - DUPLICATE_WITHIN, sms.sentAt + DUPLICATE_WITHIN)
            .any { (it.source == "hand" || it.type == type || it.type == EntryKind.BILL_PAY && it.balanceAfterMinor == balance) && (it.balanceAfterMinor == null || balance == null || it.balanceAfterMinor == balance) } ||
            // Its debit again, read a second time once the ignored copy is gone: the bill took its balance, and its charge as a fee
            balance != null && type == EntryKind.TRANSFER && direction == Direction.OUT && dao.spentNear(senderId, EntryKind.BILL_PAY, sms.sentAt - BILL_WITHIN, sms.sentAt + BILL_WITHIN)
                .any { it.accountId == accountId && it.balanceAfterMinor == balance && it.amountMinor + (it.feeMinor ?: 0) == amount }
        if (duplicate) return Written.DUPLICATE.also { save(sms, fingerprint, senderId, "ignored", DUPLICATE) }

        val receiverId = r.fields["who"]?.let { receiver(it) }
        val who = receiverId?.let { dao.receiver(it) }
        val rule = receiverId?.let { dao.liveRule(it) }?.let { ReceiverRule(it.receiverId, it.categoryId, it.deletedAt?.let(Instant::ofEpochMilli)) }
        val wallet = cashWallet(type, accountId, sms.sentAt)
        val own = who?.own == true && type in WITH_PEOPLE
        val row = EntryRow(
            accountId = accountId, counterAccountId = wallet, direction = direction, type = type,
            amountMinor = amount, currency = r.sender.currency, feeMinor = fee, balanceAfterMinor = balance,
            occurredAt = sms.sentAt, receiverId = receiverId, countAs = if (own) CountAs.TRANSFER else type.defaultCountAs(),
            // With a loan open between you, the next money may be it coming back, so the app asks instead
            categoryId = listOfNotNull(rule).categoryFor(receiverId).takeIf { !own && hasCategory(type.defaultCountAs(), type) && (type != EntryKind.SEND_MONEY && type != EntryKind.TRANSFER || listOf(LoanSide.BORROWED, LoanSide.HELD).all { dao.openLoan(who, it) == null }) },
            known = type == EntryKind.RECEIVED && who?.income == true && dao.openLoan(who, LoanSide.LENT) == null,
            trxId = trxId, name = r.fields["what"].orEmpty(), source = "sms", cardId = card?.id,
        )
        if (oneBill(senderId, row, named = account != null) { save(sms, fingerprint, senderId, it, if (it == "entry") "" else DUPLICATE) }) return Written.DUPLICATE
        val id = dao.insertEntry(row.copy(smsId = save(sms, fingerprint, senderId, "entry")))
        if (its == null && card == null && tail.isEmpty() && sms.subId != null) splitBySim(accountId)
        dao.pair(id, sms.sentAt)
        // Read after a count that already had its cash
        if (wallet != null) dao.entry(id)?.let { dao.fitCount(it) }
        return Written.ENTRY
    }

    /**
     * The card an SMS names, and its account (R25): the one whose balance this SMS goes on from, which was [before]. When
     * the balances don't tell, where it was, or the bank's only account, or with more than one an account of its own
     * until you say.
     */
    private suspend fun cardOf(senderId: String, number: String, at: Long, before: Long?): CardRow {
        val tail = number.filter(Char::isDigit).takeLast(4)
        val old = dao.cardLike(senderId, tail)
        if (old?.settled == true) return old
        val numbered = dao.bankAccounts(senderId)
        val its = numbered.filter { before != null && dao.latestEntries(it, at).map { e -> e.toCore() }.balance()?.now?.minor == before }.singleOrNull()
        if (old != null) {
            if (its != null) db.setCard(old.id, its)
            return dao.card(old.id) ?: old
        }
        val to = its ?: if (numbered.isEmpty()) dao.walletOf(senderId) else numbered.singleOrNull() ?: dao.cardAccount(senderId, tail)
        val new = CardRow(senderId = senderId, tail = tail, accountId = to, settled = its != null)
        return new.copy(id = dao.insertCard(new))
    }

    /**
     * A bill paid in a bank's app sends two SMS: the debit with the account and balance, and the bill with the biller
     * (08 "No duplicates"). They become one entry, the bill's, whichever came first; what the debit took on top is the
     * charge (R17). True when [new] was the other half of one already here.
     */
    private suspend fun oneBill(senderId: String, new: EntryRow, named: Boolean, save: suspend (status: String) -> Long): Boolean {
        val isBill = new.type == EntryKind.BILL_PAY && !named
        if (!isBill && !(new.type == EntryKind.TRANSFER && new.direction == Direction.OUT && named)) return false
        val old = dao.spentNear(senderId, if (isBill) EntryKind.TRANSFER else EntryKind.BILL_PAY, new.occurredAt - BILL_WITHIN, new.occurredAt + BILL_WITHIN)
            // A debit says the balance after it and a bill doesn't, so a bill that has one already found its debit
            .filter { (it.balanceAfterMinor != null) == isBill && it.pairEntryId == null }
            .filter { (if (isBill) it.amountMinor - new.amountMinor else new.amountMinor - it.amountMinor) in 0..BILL_CHARGE }
            .minWithOrNull(compareBy({ abs(it.amountMinor - new.amountMinor) }, { abs(it.occurredAt - new.occurredAt) })) ?: return false
        val (bill, debit) = if (isBill) new to old else old to new
        if (isBill) old.smsId?.let { dao.moveSms(it, "ignored", DUPLICATE, now()) }
        val smsId = save(if (isBill) "entry" else "ignored")
        dao.updateEntries(
            listOf(
                bill.copy(
                    id = old.id, accountId = debit.accountId, balanceAfterMinor = debit.balanceAfterMinor, smsId = if (isBill) smsId else old.smsId,
                    feeMinor = (debit.amountMinor - bill.amountMinor).takeIf { it > 0 } ?: bill.feeMinor,
                    // What you did with it between the two
                    categoryId = old.categoryId ?: bill.categoryId, hiddenAt = old.hiddenAt,
                ),
            ),
        )
        // The bill came before the bank's first SMS with a number
        if (old.accountId != debit.accountId) dao.deleteUnusedAccount(old.accountId)
        return true
    }

    /**
     * "Make an entry" from an Unread SMS (R9, flow F1). The entry keeps the SMS, so it can be hidden but never deleted
     * (08). False when the SMS isn't waiting any more, such as after a second tap on Save.
     */
    suspend fun make(smsId: Long, made: MadeEntry): Boolean = db.withTransaction {
        val sms = dao.sms(smsId)?.takeIf { it.status == "unread" } ?: return@withTransaction false
        val accountId = made.accountId ?: dao.walletOf(sms.senderId)
        val row = EntryRow(accountId = accountId, direction = Direction.OUT, type = EntryKind.PAYMENT, amountMinor = 0, currency = Money.BDT, occurredAt = 0, smsId = smsId, source = "hand").with(made, cash = false)
        val id = dao.insertEntry(row)
        dao.moveSms(smsId, "entry", "", now())
        dao.fitCount(row)
        dao.pair(id, made.occurredAt)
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

        /** DBBL's two SMS for one bill come a second apart, and its charge was Tk 50 on Tk 8,950 (my call: room for a slow one). */
        private const val BILL_WITHIN = 2 * 60_000L
        private const val BILL_CHARGE = 100_00L
    }
}

fun EntryRow.toCore(): Entry = Entry(
    id = id, accountId = accountId, direction = direction, kind = type, amount = Money(paidMinor ?: amountMinor, paidCurrency ?: currency),
    occurredAt = Instant.ofEpochMilli(occurredAt), countAs = countAs, counterAccountId = counterAccountId,
    fee = feeMinor?.let { Money(it, paidCurrency ?: currency) }, receiverId = receiverId, categoryId = categoryId, categoryOneOff = categoryOneOff,
    fromSms = smsId != null, pairEntryId = pairEntryId, hiddenAt = hiddenAt?.let(Instant::ofEpochMilli), deletedAt = deletedAt?.let(Instant::ofEpochMilli),
    balanceAfter = balanceAfterMinor?.let { Money(it, paidCurrency ?: currency) }, apart = apart, known = known,
)

/** This row with what joining and taking apart change. */
private fun EntryRow.joinedAs(e: Entry) = copy(countAs = e.countAs, pairEntryId = e.pairEntryId, apart = e.apart)

/**
 * Joins the moves between your own banks that have only one match (R24). The whole list each time, so the ones from
 * before this rule, or from a batch read later, join too.
 */
suspend fun AppDb.joinMoves() = withTransaction {
    val rows = dao().movable()
    val joined = joinMoves(rows.map { it.toCore() }, dao().ownAccountIds().toSet(), dao().cashWalletId() ?: -1, dao().numbers().toSet(), dao().ownReceivers().toSet()).associateBy { it.id }
    dao().updateEntries(rows.mapNotNull { row -> joined[row.id]?.let(row::joinedAs) })
}

/** The answer to "Was this your own money?" (R24): it came [from] that debit, or with none it's someone else's. */
suspend fun AppDb.answerMove(into: Long, from: Long?) = withTransaction {
    val e = dao().entry(into)?.takeIf { it.pairEntryId == null } ?: return@withTransaction
    // It may have found its other half while the question was open
    val out = from?.let { dao().entry(it)?.takeIf { o -> o.pairEntryId == null } ?: return@withTransaction }
    dao().updateEntries(if (out == null) listOf(e.copy(apart = true)) else listOf(out, e).zip(join(out.toCore(), e.toCore())) { row, j -> row.joinedAs(j) })
}

/** Undo for [answerMove]: the question is back. */
suspend fun AppDb.unanswerMove(into: Long) = withTransaction {
    val e = dao().entry(into) ?: return@withTransaction
    dao().updateEntries(listOfNotNull(e, e.pairEntryId?.let { dao().entry(it) }).map { it.copy(countAs = it.type.defaultCountAs(), pairEntryId = null, apart = false) })
}

private suspend fun MoneyDao.near(at: Long) = entriesBetween(at - PAIR_WITHIN.toMillis(), at + PAIR_WITHIN.toMillis())

/** Pairs the new or changed entry [id] with the other side of an own transfer near it (R24). Earlier writes already paired the rest. */
private suspend fun MoneyDao.pair(id: Long, at: Long) {
    val rows = near(at)
    val paired = pairOwnTransfers(rows.map { it.toCore() }, ownAccountIds().toSet(), cashWalletId() ?: -1, setOf(id))
    updateEntries(rows.zip(paired).filter { (row, e) -> row.pairEntryId != e.pairEntryId }.map { (row, e) -> row.copy(countAs = e.countAs, pairEntryId = e.pairEntryId) })
}

/**
 * The account of a sender that had none yet. shortcut: always a wallet; a bank's first readable SMS then adds its
 * numbered account. An SMS read while the form was open may have made it already.
 */
private suspend fun MoneyDao.walletOf(senderId: String): Long =
    accountsLike(senderId, "wallet", "").firstOrNull()?.id ?: insertAccount(AccountRow(kind = "wallet", senderId = senderId, currency = Money.BDT))

/** A card that stands on its own: a credit card, or one whose account isn't known yet. */
private suspend fun MoneyDao.cardAccount(senderId: String, tail: String, isOwn: Boolean = true): Long =
    accountsLike(senderId, "card", tail).firstOrNull()?.id ?: insertAccount(AccountRow(kind = "card", senderId = senderId, numberTail = tail, currency = Money.BDT, isOwn = isOwn))

/** This entry as the form says. Type and direction stay unless the kind changed, and what came in still came in as a transfer. */
private fun EntryRow.with(made: MadeEntry, cash: Boolean): EntryRow {
    val same = made.countAs == countAs || made.countAs == CountAs.TRANSFER && direction == Direction.IN
    return copy(
        accountId = made.accountId ?: accountId,
        direction = if (same) direction else if (made.countAs == CountAs.IN) Direction.IN else Direction.OUT,
        type = when {
            same -> type
            made.countAs == CountAs.IN -> if (cash) EntryKind.CASH_GOT else EntryKind.RECEIVED
            made.countAs == CountAs.TRANSFER -> EntryKind.TRANSFER
            else -> if (cash) EntryKind.CASH_SPEND else EntryKind.PAYMENT
        },
        countAs = made.countAs, amountMinor = made.amountMinor, occurredAt = made.occurredAt, name = made.name.trim(),
        // Kept while it isn't spending, as marking a transfer does
        categoryId = if (made.countAs == CountAs.SPENT) made.categoryId else categoryId,
        fromSaved = fromSaved && made.countAs == CountAs.SPENT,
    )
}

/**
 * Edit (R20): what you typed in an entry you added or made from an SMS. No rule changes, as neither has a receiver.
 * A new amount or time can find its other half, a new name can't, so a pair you took apart stays apart.
 */
suspend fun AppDb.edit(id: Long, made: MadeEntry) = refit(setOf(id)) {
    val dao = dao()
    val before = dao.entry(id)?.takeIf { it.source == "hand" && it.deletedAt == null && it.hiddenAt == null } ?: return@refit
    // An SMS read while the form was open made it half of a pair, and halves must stay equal
    if (before.pairEntryId != null) setTransfer(id, false)
    val old = dao.entry(id) ?: return@refit
    // Only an SMS's form can say "its sender's"; cash you added stays in your wallet
    val account = made.accountId ?: old.smsId?.let { dao.sms(it) }?.let { dao.walletOf(it.senderId) }
    val new = old.with(made.copy(accountId = account), cash = old.accountId == dao.cashWalletId() && old.smsId == null)
    dao.updateEntries(listOf(new))
    if (new.copy(name = before.name, categoryId = before.categoryId) != before) dao.pair(id, new.occurredAt)
}

/**
 * "Between my own accounts", on or off (R24, flow E2): see [ownTransfer]. Saying what it already is changes nothing.
 * Only countAs and the link change, so off and on again gives the same rows back.
 */
suspend fun AppDb.setTransfer(id: Long, on: Boolean) = refit(setOf(id)) {
    val dao = dao()
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && (it.countAs == CountAs.TRANSFER) != on } ?: return@refit
    val others = if (on) dao.entriesBetween(e.occurredAt - MOVE_WITHIN.toMillis(), e.occurredAt + MOVE_WITHIN.toMillis()) else listOfNotNull(e.pairEntryId?.let { dao.entry(it) })
    val changed = ownTransfer(e.toCore(), on, others.map { it.toCore() }, dao.ownAccountIds().toSet(), dao.cashWalletId() ?: -1).associateBy { it.id }
    dao.updateEntries((others + e).distinctBy { it.id }.mapNotNull { row -> changed[row.id]?.let(row::joinedAs) })
}

/** What can be the other side of [id] when you mark it as your own (R24): see [io.github.wahidalways.takakothay.core.ownMatches]. */
suspend fun AppDb.ownMatches(id: Long): List<EntryRow> = withTransaction {
    val dao = dao()
    val e = dao.entry(id) ?: return@withTransaction emptyList()
    val near = dao.entriesBetween(e.occurredAt - MOVE_WITHIN.toMillis(), e.occurredAt + MOVE_WITHIN.toMillis()).associateBy { it.id }
    ownMatches(e.toCore(), near.values.map { it.toCore() }, dao.ownAccountIds().toSet(), dao.cashWalletId() ?: -1).map { near.getValue(it.id) }
}

/** Marks [id] as your own money, joined with [other], or alone. Returns what changed as it was, for [unjoin]. */
suspend fun AppDb.joinOwn(id: Long, other: Long?): List<EntryRow> = refit(setOf(id)) {
    val dao = dao()
    // An SMS may have joined either one while you were choosing
    val rows = listOfNotNull(id, other).map { dao.entry(it)?.takeIf { e -> e.pairEntryId == null } ?: return@refit emptyList() }
    val joined = if (other == null) rows.map { it.copy(countAs = CountAs.TRANSFER, apart = false) } else {
        val (out, into) = rows.sortedByDescending { it.direction }.map { it.toCore() }
        val both = join(out, into).associateBy { it.id }
        rows.map { it.joinedAs(both.getValue(it.id)) }
    }
    dao.updateEntries(joined)
    rows
}

/** Undo for [joinOwn]: only what it changed goes back. */
suspend fun AppDb.unjoin(before: List<EntryRow>) = refit(before.map { it.id }.toSet()) {
    val dao = dao()
    dao.updateEntries(before.mapNotNull { was -> dao.entry(was.id)?.joinedAs(was.toCore()) })
}

/** What a buy in another currency took in taka (R63), or with [minor] empty that nobody said. What was really paid stays with it. */
suspend fun AppDb.setTaka(id: Long, minor: Long?) = withTransaction {
    val e = dao().entry(id) ?: return@withTransaction
    val (paid, currency) = (e.paidMinor ?: e.amountMinor) to (e.paidCurrency ?: e.currency)
    if (currency != Money.BDT) dao().updateEntries(listOf(if (minor == null) e.copy(amountMinor = paid, currency = currency, paidMinor = null, paidCurrency = null) else e.copy(amountMinor = minor, currency = Money.BDT, paidMinor = paid, paidCurrency = currency)))
}

/** Hides entries (R20), or shows them again with [at] empty. */
suspend fun AppDb.setHidden(ids: Set<Long>, at: Long?) = refit(ids) { dao().setHidden(ids, at) }

/** Moves an entry you added to Recently deleted (R66), or back with [at] empty. */
/** Cash you wrote down that an SMS told too: [written] goes to Recently deleted, and what you said it was for goes to [told]. */
suspend fun AppDb.sameSpend(written: EntryLine, told: EntryLine): Boolean = withTransaction {
    if (told.categoryId == null) written.categoryId?.let { categorise(setOf(told.id), it) }
    // Its photo is of the same spend
    dao().entry(written.id)?.photoFile?.takeIf { it.isNotEmpty() && dao().entry(told.id)?.photoFile == "" }?.let { dao().setPhoto(told.id, it) }
    setDeleted(written.id, System.currentTimeMillis())
    dao().movePayment(written.id, told.id) > 0
}

/** Undo for [sameSpend], with whether a bill had [moved]. */
suspend fun AppDb.twoSpends(written: EntryLine, told: EntryLine, moved: Boolean = false) = withTransaction {
    setDeleted(written.id, null)
    if (moved) dao().movePayment(told.id, written.id)
    dao().entry(written.id)?.photoFile?.takeIf { it.isNotEmpty() && dao().entry(told.id)?.photoFile == it }?.let { dao().setPhoto(told.id, "") }
    if (told.categoryId == null && written.categoryId != null && dao().entry(told.id)?.categoryId == written.categoryId) dao().setCategory(told.id, null, false)
}

suspend fun AppDb.setDeleted(id: Long, at: Long?): Int = refit(setOf(id)) { dao().setDeleted(id, at) }

/**
 * Tag once (R14): the receiver's rule now gives [categoryId], made, changed or brought back from Recently deleted.
 * With [alsoEarlier], its earlier entries move too, except one-offs (R15).
 */
suspend fun AppDb.tag(receiverId: Long, categoryId: Long, alsoEarlier: Boolean = false) = withTransaction {
    val dao = dao()
    dao.upsertRule((dao.rule(receiverId) ?: ReceiverRuleRow(receiverId = receiverId, categoryId = categoryId)).copy(categoryId = categoryId, deletedAt = null))
    if (alsoEarlier) dao.updateEntries(earlierToTag(receiverId, categoryId).map { it.copy(categoryId = categoryId) })
}

/** Money to a shop, as opposed to a person or your own account. */
private val TO_SHOPS = setOf(EntryKind.PAYMENT, EntryKind.CARD_PURCHASE, EntryKind.BILL_PAY, EntryKind.MOBILE_RECHARGE)

/**
 * Tags the shops the app knows (R14), as if you had picked the category once: they get a rule you can change or delete,
 * and what had no category gets one. Nothing you've tagged changes.
 */
suspend fun AppDb.knowShops() = withTransaction {
    val new = dao().newShops(TO_SHOPS).ifEmpty { return@withTransaction }
    val starters = dao().startersOn().associate { it.builtInKey to it.id }
    for (shop in new) {
        val categoryId = Shops.bundled.categoryOf(shop.name)?.let { starters[it] } ?: continue
        val untagged = earlierToTag(shop.id, categoryId).filter { it.categoryId == null }
        tag(shop.id, categoryId)
        dao().updateEntries(untagged.map { it.copy(categoryId = categoryId) })
    }
}

/** The entries "Also tag the N earlier ones?" would change (R14), on your own accounts. */
suspend fun AppDb.earlierToTag(receiverId: Long, categoryId: Long): List<EntryRow> {
    val own = dao().ownAccountIds().toSet()
    val rows = dao().entriesOf(receiverId).filter { it.accountId in own }
    val ids = rows.map { it.toCore() }.earlierToTag(receiverId, categoryId).map { it.id }.toSet()
    return rows.filter { it.id in ids }
}

/**
 * A category picked on one entry's page. The first one for a receiver makes its rule (R14); one that differs from the
 * rule is a one-off (R15), unless it's for [every] payment, which changes the rule and the earlier ones too.
 */
suspend fun AppDb.pick(id: Long, categoryId: Long, every: Boolean = false) = withTransaction {
    val dao = dao()
    // It may have paired with a new SMS while the question was open
    val was = dao.entry(id)?.takeIf { it.deletedAt == null } ?: return@withTransaction
    // Spending after all, not a loan
    val e = if (was.countAs == CountAs.LOAN && was.direction == Direction.OUT) was.copy(countAs = CountAs.SPENT, loanId = null, paysFor = null).also { dao.updateEntries(listOf(it)) } else was
    if (!hasCategory(e.countAs, e.type)) return@withTransaction
    val rule = e.receiverId?.let { dao.liveRule(it) }
    val oneOff = rule != null && rule.categoryId != categoryId && !every
    if (e.receiverId != null && !oneOff) tag(e.receiverId, categoryId, alsoEarlier = every)
    dao.setCategory(id, categoryId, oneOff)
}

/**
 * One category for several entries at once: only for them, so no rule changes and nothing is asked (R15). Returns the
 * ones that changed as they were, for [uncategorise].
 */
suspend fun AppDb.categorise(ids: Set<Long>, categoryId: Long): List<EntryRow> = withTransaction {
    val dao = dao()
    dao.entriesWith(ids).filter { hasCategory(it.countAs, it.type) }.onEach { e ->
        val follows = e.receiverId == null || dao.liveRule(e.receiverId)?.categoryId == categoryId
        dao.setCategory(e.id, categoryId, !follows)
    }
}

/** Undo for [categorise] with [categoryId]. Only the category goes back, and not where you've picked another one since. */
suspend fun AppDb.uncategorise(before: List<EntryRow>, categoryId: Long) = withTransaction {
    before.forEach { if (dao().entry(it.id)?.categoryId == categoryId) dao().setCategory(it.id, it.categoryId, it.categoryOneOff) }
}

/** Names a number (R16), "01711… → Ammu"; its entries then show the name. Returns the person. */
suspend fun AppDb.nameNumber(receiverId: Long, name: String): Long = withTransaction {
    val dao = dao()
    val receiver = dao.receiver(receiverId) ?: error("no receiver $receiverId")
    receiver.personId?.also { dao.renamePerson(it, name) }
        ?: dao.insertPerson(PersonRow(name = name)).also { dao.updateReceiver(receiver.copy(personId = it)) }
}

/** Every part of a loan, the oldest first. */
private suspend fun MoneyDao.partsOf(loan: Long): List<LoanPart> =
    (loanEntries(loan).map { it.occurredAt to LoanPart(it.id, it.direction, it.amountMinor, it.paysFor) } + notesOf(loan).map { it.occurredAt to LoanPart(it.key, it.direction, it.amountMinor, it.paysFor) }).sortedBy { it.first }.map { it.second }

/** What's still owed on a loan. */
private suspend fun MoneyDao.left(loan: Long, side: LoanSide): Long = partsOf(loan).let { parts -> if (side == LoanSide.HELD) side.owed(parts.map { it.way to it.minor }) else side.sum(parts).owed }

/** The loan between you and [who] with money still owed, on that [side]. */
private suspend fun MoneyDao.openLoan(who: ReceiverRow?, side: LoanSide): Long? {
    suspend fun with(side: LoanSide, open: (Long) -> Boolean) = who?.let { listOfNotNull(it.personId?.let { p -> loanId(p, side) }) + namelessLoans(it.id, side) }?.firstOrNull { open(left(it, side)) }
    // Sent more for them than they gave, they owe you as if you lent it (R77)
    return with(side) { it > 0 } ?: if (side == LoanSide.LENT) with(LoanSide.HELD) { it < 0 } else null
}

/** You've named them before, however you write it, or they're new. */
private suspend fun MoneyDao.personNamed(name: String): Long = people().firstOrNull { it.name.equals(name, ignoreCase = true) }?.id ?: insertPerson(PersonRow(name = name))

private suspend fun MoneyDao.loanWith(personId: Long, side: LoanSide): Long = loanId(personId, side) ?: insertLoan(LoanRow(personId = personId, side = side))

/** What an answer to "What was this?" changed, as it was, for [putBack]. [shares] are what was theirs of money that came in (R77). */
data class Answered(val rows: List<EntryRow>, val receiver: ReceiverRow? = null, val shares: List<LoanNoteRow> = emptyList())

/** A new answer is about all of the money that came, so what was someone else's of it goes (R77). */
private suspend fun MoneyDao.unshare(e: EntryRow): List<LoanNoteRow> = if (e.direction == Direction.IN) sharesOf(e.id).also { removeShares(e.id) } else emptyList()

/**
 * "I lent it", "They paid me back" and their opposites (R37), saved with one tap: with [person], a name you gave, or
 * else with whoever its number belongs to. Given with neither, it's a loan with no name yet; paid back with nothing
 * owed there, it's for a loan you never wrote down. A number with no name yet gets [person]'s. [on] is the loan itself,
 * when you say which, and [paysFor] the money of it that's back.
 */
suspend fun AppDb.setLoan(id: Long, side: LoanSide, person: String? = null, on: Long? = null, paysFor: Long? = null): Answered = withTransaction {
    val dao = dao()
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null } ?: return@withTransaction Answered(emptyList())
    val receiver = e.receiverId?.let { dao.receiver(it) }
    val named = person?.let { dao.personNamed(it) }
    if (named != null && receiver != null && receiver.kind == "number" && receiver.personId == null) dao.updateReceiver(receiver.copy(personId = named))
    val loan = when {
        on != null -> on
        named != null -> dao.loanWith(named, side)
        e.direction != side.given -> dao.openLoan(receiver, side)
        else -> receiver?.personId?.let { dao.loanWith(it, side) } ?: dao.insertLoan(LoanRow(side = side))
    }
    dao.updateEntries(listOf(e.copy(countAs = CountAs.LOAN, loanId = loan, paysFor = paysFor, backMinor = null)))
    Answered(listOf(e), receiver, dao.unshare(e))
}

/** What [takeRest] changed, as it was. */
class Taken(val loan: Long, val before: Answered, val notes: List<LoanNoteRow>)

/**
 * What's left of someone's money is yours after all (R77): what they gave too much of is earned, and what you sent too
 * much of is spent, in [categoryId]. It's taken off the newest money first, and the rest of that stays theirs. Null with nothing left.
 */
suspend fun AppDb.takeRest(loan: Long, categoryId: Long? = null): Taken? = withTransaction {
    val dao = dao()
    if (dao.loan(loan)?.side != LoanSide.HELD) return@withTransaction null
    val left = dao.left(loan, LoanSide.HELD).takeIf { it != 0L } ?: return@withTransaction null
    val way = if (left > 0) Direction.IN else Direction.OUT
    val notes = dao.notesOf(loan)
    var rest = abs(left)
    val rows = dao.loanEntries(loan).filter { it.direction == way }.asReversed().mapNotNull { e ->
        val mine = minOf(rest, e.amountMinor).takeIf { it > 0 } ?: return@mapNotNull null
        rest -= mine
        dao.updateEntries(listOf(if (way == Direction.IN) e.copy(countAs = CountAs.IN, loanId = null, paysFor = null, known = true, backMinor = null) else e.copy(countAs = CountAs.SPENT, loanId = null, categoryId = categoryId, categoryOneOff = true)))
        if (mine < e.amountMinor) dao.insertLoanNote(LoanNoteRow(loanId = loan, direction = way, amountMinor = e.amountMinor - mine, occurredAt = e.occurredAt, entryId = e.id))
        e
    }
    // Some of it was taken before, or it went round your accounts
    notes.filter { it.direction == way }.sortedByDescending { it.occurredAt }.forEach { n ->
        val mine = minOf(rest, n.amountMinor).takeIf { it > 0 } ?: return@forEach
        rest -= mine
        dao.removeLoanNote(n.id)
        if (mine < n.amountMinor) dao.insertLoanNote(n.copy(amountMinor = n.amountMinor - mine))
    }
    Taken(loan, Answered(rows), notes)
}

/** Undo for [takeRest]. */
suspend fun AppDb.giveRestBack(t: Taken) = withTransaction {
    dao().notesOf(t.loan).forEach { dao().removeLoanNote(it.id) }
    putBack(t.before)
    t.notes.forEach { dao().insertLoanNote(it) }
}

/** Which loan the money that's back is for, or none you wrote down. */
suspend fun AppDb.setPaidBack(id: Long, loan: Long?) = withTransaction {
    dao().entry(id)?.takeIf { it.countAs == CountAs.LOAN && it.deletedAt == null }?.let { dao().updateEntries(listOf(it.copy(loanId = loan, paysFor = null))) } ?: Unit
}

/**
 * Says whose loan it is. One with no name goes whole into what that person owes already, if anything, and so do the
 * numbers it went to that have no name yet. Returns the loan it's in now.
 */
suspend fun AppDb.nameLoan(id: Long, name: String): Long = withTransaction {
    val dao = dao()
    val loan = dao.loan(id)?.takeIf { it.personId == null } ?: return@withTransaction id
    val person = dao.personNamed(name)
    dao.loanEntries(id).filter { it.direction == loan.side.given }.mapNotNull { it.receiverId }.distinct().mapNotNull { dao.receiver(it) }
        .filter { it.kind == "number" && it.personId == null }.forEach { dao.updateReceiver(it.copy(personId = person)) }
    val there = dao.loanId(person, loan.side)
    if (there == null) dao.setLoanPerson(id, person) else {
        dao.moveLoanEntries(id, there)
        dao.moveLoanNotes(id, there)
        dao.removeLoan(id)
    }
    there ?: id
}

/**
 * Splits a payment (R73): each of [shares] is what someone owes you of it, by name or with none, and only the rest is
 * your spending. None takes the split off. Returns the shares there were, for [putSharesBack].
 */
suspend fun AppDb.split(id: Long, shares: List<Pair<String?, Long>>): List<LoanNoteRow> = withTransaction {
    val dao = dao()
    val before = dao.sharesOf(id)
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && it.countAs == CountAs.SPENT && it.direction == Direction.OUT } ?: return@withTransaction before
    require(shares.all { it.second > 0 } && shares.sumOf { it.second } <= e.amountMinor) { "more than was paid" }
    // Someone with no name may have paid some back already, so they stay who they were
    val loans = before.mapNotNull { dao.loan(it.loanId) }
    val nameless = loans.filter { it.personId == null }.map { it.id }.toMutableList()
    dao.removeShares(id)
    shares.forEach { (who, minor) ->
        // Paid with what they gave you for it, it stays off that (R77)
        val loan = who?.let { dao.personNamed(it) }?.let { p -> loans.firstOrNull { it.personId == p }?.id ?: dao.loanWith(p, LoanSide.LENT) } ?: nameless.removeFirstOrNull() ?: dao.insertLoan(LoanRow(side = LoanSide.LENT))
        dao.insertLoanNote(LoanNoteRow(loanId = loan, direction = Direction.OUT, amountMinor = minor, occurredAt = e.occurredAt, entryId = id))
    }
    before
}

/** Undo for [split]. */
suspend fun AppDb.putSharesBack(id: Long, before: List<LoanNoteRow>) = withTransaction {
    dao().removeShares(id)
    before.forEach { dao().insertLoanNote(it) }
}

/** "Settled": all that's owed is back, wherever it went. Returns its note, for Undo and [noteToCash], or null with nothing owed. */
suspend fun AppDb.settleLoan(id: Long, now: Long): LoanNoteRow? = withTransaction {
    val side = dao().loan(id)?.side ?: return@withTransaction null
    val left = dao().left(id, side).takeIf { it != 0L } ?: return@withTransaction null
    val note = LoanNoteRow(loanId = id, direction = if (left > 0) side.back else side.given, amountMinor = abs(left), occurredAt = now)
    note.copy(id = dao().insertLoanNote(note))
}

/** "This one is settled": what each of the [parts] of a loan still waits for is back. Returns its notes, as [settleLoan] does. */
suspend fun AppDb.settleParts(id: Long, parts: Set<Long>, now: Long): List<LoanNoteRow> = withTransaction {
    val side = dao().loan(id)?.side ?: return@withTransaction emptyList()
    side.sum(dao().partsOf(id)).rests.filter { (key, left) -> key in parts && left > 0 }.map { (key, left) ->
        LoanNoteRow(loanId = id, direction = side.back, amountMinor = left, occurredAt = now, paysFor = key).let { it.copy(id = dao().insertLoanNote(it)) }
    }
}

/** It was cash after all: the wallet gets it, or paid it, in place of [note]. Returns its entry. */
suspend fun AppDb.noteToCash(note: LoanNoteRow, now: Long): Long = withTransaction {
    dao().removeLoanNote(note.id)
    addCash(MadeEntry(if (note.direction == Direction.OUT) CountAs.SPENT else CountAs.IN, note.amountMinor, "", null, null, note.occurredAt), now, loan = note.loanId, paysFor = note.paysFor)
}

/**
 * A loan or a part of one that you type (R37), on [loan], or else a new one on that [side], with [person] or no name.
 * [made] says the amount, the day and which way it went. With [cash] it's in the wallet too, and gives its entry, else 0; [onYou] as in [addCash], and [paysFor] as in [setLoan].
 */
suspend fun AppDb.addToLoan(loan: Long?, side: LoanSide, person: String?, made: MadeEntry, now: Long, cash: Boolean, onYou: Long? = null, paysFor: Long? = null): Long = withTransaction {
    val dao = dao()
    val on = loan ?: person?.let { dao.loanWith(dao.personNamed(it), side) } ?: dao.insertLoan(LoanRow(side = side))
    if (cash) addCash(made, now, onYou, on, paysFor = paysFor) else {
        dao.insertLoanNote(LoanNoteRow(loanId = on, direction = if (made.countAs == CountAs.IN) Direction.IN else Direction.OUT, amountMinor = made.amountMinor, occurredAt = made.occurredAt, paysFor = paysFor))
        0
    }
}

/** "Income": it counts, with everything else from there that was waiting, and the next one counts by itself. */
suspend fun AppDb.setIncome(id: Long): Answered = withTransaction {
    val dao = dao()
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null && it.direction == Direction.IN } ?: return@withTransaction Answered(emptyList())
    val receiver = e.receiverId?.let { dao.receiver(it) }
    val rows = listOf(e) + receiver?.let { r -> dao.entriesOf(r.id).filter { it.id != id && it.direction == Direction.IN && it.toCore().waits } }.orEmpty()
    dao.updateEntries(rows.map { it.copy(countAs = CountAs.IN, loanId = null, paysFor = null, known = true, backMinor = null) })
    if (receiver != null) dao.updateReceiver(receiver.copy(income = true, own = receiver.own?.let { false }))
    Answered(rows, receiver, dao.unshare(e))
}

/** Kinds that can go to, or come from, an account of your own at someone's number. */
internal val WITH_PEOPLE = setOf(EntryKind.SEND_MONEY, EntryKind.TRANSFER, EntryKind.RECEIVED)

/** "Is this always your own account?" (R24): then what still waited from there moves out of every total with it, and the next ones do by themselves. */
suspend fun AppDb.setAlwaysOwn(receiverId: Long, always: Boolean): Answered = withTransaction {
    val dao = dao()
    val receiver = dao.receiver(receiverId) ?: return@withTransaction Answered(emptyList())
    val rows = if (always) dao.entriesOf(receiverId).filter { it.type in WITH_PEOPLE && it.pairEntryId == null && it.toCore().waits } else emptyList()
    dao.updateEntries(rows.map { it.copy(countAs = CountAs.TRANSFER, apart = false) })
    dao.updateReceiver(receiver.copy(own = always, income = receiver.income && !always))
    Answered(rows, receiver)
}

/** Paid for something of someone else's, or a loan, that's your own spending after all. */
suspend fun AppDb.notLoan(id: Long): Answered = withTransaction {
    val e = dao().entry(id)?.takeIf { it.countAs == CountAs.LOAN } ?: return@withTransaction Answered(emptyList())
    dao().updateEntries(listOf(e.copy(countAs = e.type.defaultCountAs(), loanId = null, paysFor = null)))
    Answered(listOf(e))
}

/** "A refund" (R68): it comes off Spent, in the [categoryId] of what it was for. */
suspend fun AppDb.setRefund(id: Long, categoryId: Long?): Answered = withTransaction {
    val e = dao().entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null && it.direction == Direction.IN } ?: return@withTransaction Answered(emptyList())
    dao().updateEntries(listOf(e.copy(countAs = CountAs.SPENT, loanId = null, paysFor = null, known = true, isSalary = false, categoryId = categoryId, categoryOneOff = true)))
    Answered(listOf(e), shares = dao().unshare(e))
}

/**
 * "An investment return" (R68): [own] of it was yours before, and the rest is profit, which is earned. The next one may be
 * the other kind, so it's asked about each time, also when money from there was income until now (owner, 27 Dec).
 */
suspend fun AppDb.setReturn(id: Long, own: Long): Answered = withTransaction {
    val dao = dao()
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null && it.direction == Direction.IN && own in 0..it.amountMinor } ?: return@withTransaction Answered(emptyList())
    val receiver = e.receiverId?.let { dao.receiver(it) }
    dao.updateEntries(listOf(e.copy(countAs = if (own == e.amountMinor) CountAs.NONE else CountAs.IN, loanId = null, paysFor = null, known = true, isSalary = false, salaryFor = "", backMinor = own)))
    if (receiver?.income == true) dao.updateReceiver(receiver.copy(income = false))
    Answered(listOf(e), receiver, dao.unshare(e))
}

/** "Something else": in no total, and nothing is remembered. */
suspend fun AppDb.setUncounted(id: Long): Answered = withTransaction {
    val e = dao().entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null } ?: return@withTransaction Answered(emptyList())
    dao().updateEntries(listOf(e.copy(countAs = CountAs.NONE, loanId = null, paysFor = null, backMinor = null)))
    Answered(listOf(e), shares = dao().unshare(e))
}

private suspend fun AppDb.pays(rows: List<EntryRow>): List<Pay> {
    val say = dao().smsSayingSalary().toSet()
    return rows.map { Pay(it.id, it.accountId, it.receiverId?.toString(), Instant.ofEpochMilli(it.occurredAt).dhakaDate(), it.amountMinor, it.smsId in say) }
}

/** "This is my salary" (R26): it counts as came in, and so do the ones before and after it that look the same, unless you said one isn't. */
suspend fun AppDb.setSalary(id: Long): Answered = withTransaction {
    val dao = dao()
    val e = dao.entry(id)?.takeIf { it.deletedAt == null && it.pairEntryId == null && it.direction == Direction.IN } ?: return@withTransaction Answered(emptyList())
    val rows = (dao.cameIn().filter { it.id != id } + e).associateBy { it.id }
    val pays = pays(rows.values.toList())
    val like = pays.like(pays.first { it.id == id }).map { rows.getValue(it.id) }.filter { it.id == id || !it.isSalary && it.salaryFor == null }
    dao.updateEntries(like.map { it.copy(countAs = CountAs.IN, loanId = null, paysFor = null, known = true, isSalary = true, salaryFor = it.salaryFor?.ifEmpty { null }, backMinor = null) })
    Answered(like, shares = dao.unshare(e))
}

/** Yes to "Is this your salary?", for exactly the ones it showed. */
suspend fun AppDb.setSalaries(ids: Set<Long>) = withTransaction {
    dao().updateEntries(dao().entriesWith(ids).filter { it.deletedAt == null && it.pairEntryId == null }.map { it.copy(countAs = CountAs.IN, known = true, isSalary = true, backMinor = null) })
}

/** It isn't a salary, so the app doesn't mark it by itself again. It's still income. */
suspend fun AppDb.notSalary(id: Long): Answered = withTransaction {
    val e = dao().entry(id) ?: return@withTransaction Answered(emptyList())
    dao().updateEntries(listOf(e.copy(isSalary = false, salaryFor = "")))
    Answered(listOf(e))
}

/** Marks the salaries that came since the last one you have, so the question is only asked once (R26). */
suspend fun AppDb.findSalaries() = withTransaction {
    val rows = dao().cameIn().associateBy { it.id }
    val last = rows.values.filter { it.isSalary }.groupBy { it.accountId }.mapValues { (_, on) -> on.last().id }
    if (last.isEmpty()) return@withTransaction
    val pays = pays(rows.values.toList())
    val found = last.values.flatMap { id ->
        pays.dropWhile { it.id != id }.fold(emptyList<Pay>()) { got, p ->
            val at = got.lastOrNull() ?: return@fold listOf(p)
            if ((p.accountId == at.accountId && p.says && !at.again(p) || at.next(p)) && rows.getValue(p.id).salaryFor == null) got + p else got
        }.drop(1)
    }
    dao().updateEntries(found.map { rows.getValue(it.id).copy(isSalary = true, known = true) })
}

/** Undo for an answer. A name you gave a number goes too; the person stays for next time. */
suspend fun AppDb.putBack(before: Answered) = withTransaction {
    val dao = dao()
    dao.updateEntries(before.rows.mapNotNull { was -> dao.entry(was.id)?.copy(countAs = was.countAs, loanId = was.loanId, known = was.known, isSalary = was.isSalary, salaryFor = was.salaryFor, categoryId = was.categoryId, categoryOneOff = was.categoryOneOff, paysFor = was.paysFor) })
    before.shares.forEach { dao.insertLoanNote(it) }
    before.receiver?.let { was -> dao.receiver(was.id)?.let { dao.updateReceiver(it.copy(personId = was.personId, income = was.income, own = was.own)) } }
}

/** Every account but the Cash wallet, the busiest first, with its balance. */
suspend fun AppDb.accountLines(): List<AccountLine> = withTransaction {
    val entries = dao().entriesBetween(Long.MIN_VALUE, Long.MAX_VALUE).groupBy { it.accountId }
    dao().accounts().first().filter { it.kind != "cash" }.map { a ->
        val its = entries[a.id].orEmpty()
        AccountLine(a, its.count { it.smsId != null }, its.map { it.toCore() }.balance())
    }.sortedByDescending { it.sms }
}

/**
 * Setup's "Which of these are yours?" (R24, flow A1 step 5): [ids] are yours, every other account stays out of the
 * totals. A pair with an account that isn't yours comes apart, since that money did leave or reach you, and its cash
 * outs leave your Cash wallet.
 */
suspend fun AppDb.setOwn(ids: Set<Long>) = withTransaction {
    val dao = dao()
    val rows = dao.entriesBetween(Long.MIN_VALUE, Long.MAX_VALUE)
    val cash = rows.filter { it.counterAccountId != null }
    val before = dao.ownAccountIds().toSet()
    cash.forEach { dao.fitCount(it, -1) }
    dao.setOwnAccounts(ids)
    cash.forEach { dao.fitCount(it) }
    val own = dao.ownAccountIds().toSet()
    val added = own - before
    val account = rows.associate { it.id to it.accountId }
    val apart = rows.map { e ->
        if (e.pairEntryId == null || (e.accountId in own && account[e.pairEntryId].let { it in own && it != e.accountId })) e
        else e.copy(pairEntryId = null, countAs = e.type.defaultCountAs())
    }
    // Only what this changed can pair, so a pair taken apart by hand stays apart
    val changed = rows.zip(apart).filter { (row, e) -> e != row || row.accountId in added }.map { it.first.id }.toSet()
    val paired = pairOwnTransfers(apart.map { it.toCore() }, own, dao.cashWalletId() ?: -1, changed)
    val after = apart.zip(paired) { row, e -> row.copy(countAs = e.countAs, pairEntryId = e.pairEntryId) }
    dao.updateEntries(after.filterIndexed { i, e -> e != rows[i] })
    joinMoves()
}

/**
 * Which account a card pays from (R25), or with [accountId] empty that it's a credit card, on its own. Its entries go
 * with it.
 */
suspend fun AppDb.setCard(id: Long, accountId: Long?) = withTransaction {
    val dao = dao()
    val card = dao.card(id) ?: return@withTransaction
    val to = accountId ?: dao.cardAccount(card.senderId, card.tail, isOwn = dao.account(card.accountId)?.isOwn ?: true)
    dao.updateCard(card.copy(accountId = to, settled = true))
    if (to == card.accountId) return@withTransaction
    refit(dao.entriesOfCard(id).toSet()) { dao.moveCard(id, to) }
    if (dao.account(card.accountId)?.kind != "bank") dao.deleteUnusedAccount(card.accountId)
    // Pairs that are now inside one account, or with one that isn't yours, come apart
    setOwn(dao.ownAccountIds().toSet())
}

/** The cards, and where the balances don't follow (R60). An SMS that's still to come may explain a gap, so one waits a day (my call). */
fun AppDb.checks(now: () -> Long = System::currentTimeMillis): Flow<Checks> = combine(dao().cards(), dao().accounts(), dao().balanceEntries(), dao().untoldSms()) { cards, accounts, rows, untold ->
    val sender = accounts.associate { it.id to it.senderId }
    val left = rows.filter { it.amountCheck == "confirmed" }.map { it.id }.toSet()
    val by = rows.groupBy({ it.accountId }) { it.toCore() }
    val gaps = by.values.flatMap { it.gaps() }.filter { gap ->
        val between = gap.from.toEpochMilli()..gap.to.toEpochMilli()
        gap.entryId !in left && now() - between.last >= GAP_WAITS && untold.none { it.senderId == sender[gap.accountId] && it.sentAt in between }
    }
    // Every one, however old: until it's answered, that cycle's Spent and In may both be too high
    val moves = possibleMoves(rows.map { it.toCore() }, accounts.filter { it.isOwn }.map { it.id }.toSet(), -1, dao().ownReceivers().toSet())
    Checks(cards, gaps.sortedByDescending { it.to }, dao().cashStartedAt() ?: Long.MAX_VALUE, moves.sortedByDescending { it.into.occurredAt }, by.mapNotNull { (id, its) -> its.balance()?.let { id to it } }.toMap(), cashHeld().minor, dao().cashCounts().firstOrNull()?.countedAt ?: 0, dao().cashCounts().firstOrNull().undone().coerceAtLeast(0))
}

private const val GAP_WAITS = 24 * 60 * 60_000L

/** "Add what it was": an entry you add for a gap (R60), inside it. Deleting it opens the gap again. */
suspend fun AppDb.fillGap(gap: Gap, made: MadeEntry) = withTransaction {
    val dao = dao()
    val out = gap.moved.minor < 0
    val at = made.occurredAt.coerceAtLeast(gap.from.toEpochMilli() + 1).coerceAtMost(gap.to.toEpochMilli())
    val row = EntryRow(
        accountId = gap.accountId, direction = if (out) Direction.OUT else Direction.IN, type = if (out) EntryKind.PAYMENT else EntryKind.RECEIVED,
        amountMinor = 0, currency = gap.moved.currency, occurredAt = 0, source = "hand",
    ).with(made.copy(occurredAt = at, accountId = null), cash = false)
    dao.pair(dao.insertEntry(row), at)
}

/** The Cash wallet (R22), started at [at] with nothing in it if it isn't yet: six months of cash outs were spent before. */
suspend fun AppDb.startCashWallet(at: Long): Long = withTransaction {
    val dao = dao()
    dao.cashAccount().also { if (dao.cashStartedAt() == null) dao.saveCashCount(CashCountRow(countedAt = at, countedMinor = 0, expectedMinor = 0, currency = Money.BDT)) }
}

/**
 * Your SMS tell from now on what you typed yourself since [since] (owner, 26 Dec). What they say of the days you typed is hidden, or
 * each spend would count twice, and the wallet starts over: it held your bank's money too, which its own SMS tell now.
 */
suspend fun AppDb.takeOverFromTyping(since: Long, now: Long) = withTransaction {
    dao().hideTyped(since, now)
    dao().hideTypedIn(since, now)
    dao().forgetCounts()
}

/** Where cash entries go. It holds nothing, and says nothing, until it's started. */
private suspend fun MoneyDao.cashAccount(): Long = cashWalletId() ?: insertAccount(AccountRow(kind = "cash", senderId = "", currency = Money.BDT))

/**
 * + Cash (R23), saved at [now]. [onYou] is what's on you after paying, when it was more than the wallet had (flow B3):
 * a count at the same moment, in one transaction, so there's never a spend without its count. [loan] is the
 * one it's part of, with [paysFor] as in [setLoan], and [fromSaved] that what you put by paid it, not your wallet. Returns its entry.
 */
suspend fun AppDb.addCash(made: MadeEntry, now: Long, onYou: Long? = null, loan: Long? = null, fromSaved: Boolean = false, paysFor: Long? = null): Long = withTransaction {
    val dao = dao()
    val row = EntryRow(accountId = dao.cashAccount(), direction = Direction.OUT, type = EntryKind.CASH_SPEND, amountMinor = 0, currency = Money.BDT, occurredAt = 0, source = "hand", fromSaved = fromSaved).with(made, cash = true)
    val id = dao.insertEntry(row)
    dao.fitCount(row)
    if (onYou != null) countCash(onYou, now)
    if (loan != null) dao.entry(id)?.let { dao.updateEntries(listOf(it.copy(countAs = CountAs.LOAN, loanId = loan, paysFor = paysFor))) }
    id
}

/**
 * What the Cash wallet holds (R22), and when it was last counted. It hasn't [started] until you count, or say in setup that nothing's on you: without that, what you write would only take it below zero (owner, 26 Dec).
 * [unwritten] is what that count found gone with nothing written about it.
 */
data class CashHeld(val minor: Long, val countedAt: Long, val unwritten: Long = 0, val started: Boolean = true)

/** Cash dated before the wallet started was gone before anyone counted, so it's read from the start on. */
suspend fun AppDb.cashHeld(): CashHeld = withTransaction {
    val dao = dao()
    val started = dao.cashStartedAt() ?: return@withTransaction CashHeld(0, 0, started = false)
    val last = dao.cashCounts().first()
    CashHeld(dao.cashIn(dao.entriesBetween(started, Long.MAX_VALUE)), last.countedAt, last.undone().coerceAtLeast(0))
}

/** What [rows] put into the Cash wallet, less what they took: cash out of an account that isn't yours isn't on you. */
private suspend fun MoneyDao.cashIn(rows: List<EntryRow>): Long {
    val own = ownAccountIds().toSet()
    return cashBalance(rows.filter { it.accountId in own && !it.fromSaved }.map { it.toCore() }, cashWalletId() ?: return 0).minor
}

/** What a count made now goes by: the count [before] it, what should be on you, and the count it corrects, if any. */
data class ToCount(val before: CashCountRow?, val expectedMinor: Long, val corrects: CashCountRow?)

/** A second count this soon corrects the first: 76 typed for 760 would otherwise stay in Spent for good (my call). */
private const val CORRECTS_WITHIN = 10 * 60_000L

suspend fun AppDb.toCount(at: Long): ToCount = withTransaction {
    val counts = dao().cashCounts()
    // Never the wallet's start, which nobody counted
    val last = counts.firstOrNull()?.takeIf { counts.size > 1 && at - it.countedAt < CORRECTS_WITHIN }
    ToCount(if (last == null) counts.firstOrNull() else counts[1], cashHeld().minor + last.undone(), last)
}

/** What the wallet gets back without this count's entry. */
private fun CashCountRow?.undone(): Long = if (this == null) 0 else expectedMinor - countedMinor

/**
 * "Cash on you now", in setup and later (R22): the wallet becomes [countedMinor], with one entry for the difference. [corrects] is the
 * count it replaces. [given] is what of the difference went to which category: that's written down just before the count.
 */
suspend fun AppDb.countCash(countedMinor: Long, at: Long, corrects: Long? = null, given: Map<Long, Long> = emptyMap()) = withTransaction {
    val dao = dao()
    startCashWallet(at)
    given.forEach { (category, minor) -> addCash(MadeEntry(CountAs.SPENT, minor, "", category, null, at - 1), at - 1) }
    val old = dao.cashCounts().firstOrNull { it.id == corrects }
    dao.saveWithDifference(
        CashCountRow(id = old?.id ?: 0, countedAt = at, countedMinor = countedMinor, expectedMinor = cashHeld().minor + old.undone(), currency = Money.BDT, entryId = old?.entryId),
    )
}

/** Every [change] to entries that can move cash goes through here: out of the count it was in, and into the one it's in now. */
private suspend fun <T> AppDb.refit(ids: Set<Long>, change: suspend () -> T): T = withTransaction {
    val dao = dao()
    dao.entriesWith(ids).forEach { dao.fitCount(it, -1) }
    change().also { dao.entriesWith(ids).forEach { dao.fitCount(it) } }
}

/**
 * Cash dated at or before a count was already in what you counted, so [e] goes into that count's difference, or out of it
 * with [sign] -1, and the wallet stays. Otherwise a forgotten Tk 60 counts as spent twice: itself, and in "Cash, not itemised".
 */
private suspend fun MoneyDao.fitCount(e: EntryRow, sign: Int = 1) {
    // Not the difference itself, nor cash that was gone before the wallet started
    if (e.source == "count" || e.occurredAt < (cashStartedAt() ?: return)) return
    val moved = cashIn(listOf(e))
    if (moved == 0L) return
    val count = cashCounts().dropLast(1).filter { it.countedAt >= e.occurredAt }.minByOrNull { it.countedAt } ?: return
    saveWithDifference(count.copy(expectedMinor = count.expectedMinor + sign * moved))
}

/** Saves [count] with its one entry for the difference. shortcut: made afresh under the same id, so carry its note over once it can have one (M3). */
private suspend fun MoneyDao.saveWithDifference(count: CashCountRow) {
    val wallet = cashWalletId() ?: return
    count.entryId?.let { deleteCountEntry(it) }
    val entryId = cashCount(Money(count.countedMinor), Money(count.expectedMinor))?.let { (kind, amount) ->
        val direction = if (kind == EntryKind.CASH_NOT_ITEMISED) Direction.OUT else Direction.IN
        insertEntry(EntryRow(id = count.entryId ?: 0, accountId = wallet, direction = direction, type = kind, amountMinor = amount.minor, currency = amount.currency, occurredAt = count.countedAt, source = "count"))
    }
    saveCashCount(count.copy(entryId = entryId))
}
