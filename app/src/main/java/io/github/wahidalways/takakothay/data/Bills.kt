package io.github.wahidalways.takakothay.data

import androidx.room.withTransaction
import io.github.wahidalways.takakothay.core.Bill
import io.github.wahidalways.takakothay.core.BillAnswer
import io.github.wahidalways.takakothay.core.BillStatus
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.Paying
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.matched
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first

/** Your bills with what's answered, without the ones in Recently deleted. */
fun AppDb.bills(): Flow<List<Bill>> = combine(dao().bills(), dao().billPayments()) { bills, payments ->
    val by = payments.groupBy { it.billId }
    bills.filter { it.deletedAt == null }.map { b ->
        Bill(
            b.id, b.name, Money(b.amountMinor, b.currency), b.isAbout, LocalDate.parse(b.firstDueOn), b.everyMonths, b.total, b.paidBefore, b.receiverId,
            by[b.id].orEmpty().associate { LocalDate.parse(it.dueOn) to BillAnswer(it.status, Money(it.amountMinor, b.currency), it.entryId) },
            b.saving, b.categoryId, b.remind, b.kindId,
        )
    }
}

/** This line as something that can pay a bill, or null. shortcut: taka only, until other currencies come with their rates (R63, M3). */
fun EntryLine.paying(): Paying? =
    if (direction != Direction.OUT || hiddenAt != null || paired || currency != Money.BDT || !hasCategory(countAs, type)) null
    else Paying(id, receiverId, who.orEmpty(), Instant.ofEpochMilli(occurredAt).dhakaDate(), amountMinor, type)

/** Marks the bills your payments have paid (R33). The whole list each time, as [joinMoves] does, so one added late finds its payment too. */
suspend fun AppDb.payBills(now: Long = System.currentTimeMillis()) = withTransaction {
    val bills = bills().first().ifEmpty { return@withTransaction }
    val lines = dao().entryLines().first()
    bills.matched(lines.mapNotNull { it.paying() }).forEach { (due, p) ->
        if (due.bill.saving || due.bill.kindId != null) lines.first { it.id == p.id }.let { sortInto(it, due.bill) }
        dao().saveBillPayment(BillPaymentRow(due.bill.id, due.on.toString(), BillStatus.PAID, p.id, p.minor, now))
        if (due.bill.receiverId == null && p.receiverId != null) dao().bill(due.bill.id)?.let { dao().saveBill(it.copy(receiverId = p.receiverId)) }
    }
}

/** What pays a deposit is saved, and rent is rent, unless you put it somewhere else. Whether it changed anything. */
private suspend fun AppDb.sortInto(line: EntryLine, bill: Bill): Boolean = (line.categoryId == null).also { if (it) dao().setCategory(line.id, if (bill.saving) dao().builtInCategory("saved") else bill.kindId, oneOff = false) }

/** What [answerBill] changed, as it was, for [unanswerBill]. */
data class BillBefore(val bill: BillRow, val dueOn: String, val payment: BillPaymentRow?, val cash: Long?, val sorted: Long? = null)

/**
 * What you say about one due date (R33, R34): paid, by [entry] if it's one the app has or with [cash] by one this adds,
 * skipped, or not paid after all. The bill remembers who [entry] went to, so the next payment to them pays it by itself.
 */
suspend fun AppDb.answerBill(bill: Bill, on: LocalDate, status: BillStatus, entry: EntryLine? = null, cash: Boolean = false, now: Long = System.currentTimeMillis()): BillBefore? = withTransaction {
    val dao = dao()
    val row = dao.bill(bill.id) ?: return@withTransaction null
    val was = dao.billPayment(bill.id, on.toString())
    val spent = if (cash) addCash(MadeEntry(CountAs.SPENT, bill.amount.minor, bill.name, bill.kindId?.takeIf { !bill.saving } ?: bill.categoryId?.takeIf { it != Bill.POCKET && !bill.saving } ?: dao.builtInCategory(if (bill.saving) "saved" else "bills"), null, now), now) else null
    // One that isn't paid after all keeps its entry, so that doesn't pay another by itself
    val its = entry?.id ?: spent ?: was?.entryId?.takeIf { status == BillStatus.OPEN }
    dao.saveBillPayment(BillPaymentRow(bill.id, on.toString(), status, its, entry?.amountMinor ?: bill.amount.minor, now))
    if (entry?.receiverId != null) dao.saveBill(row.copy(receiverId = entry.receiverId))
    BillBefore(row, on.toString(), was, spent, entry?.takeIf { (bill.saving || bill.kindId != null) && sortInto(it, bill) }?.id)
}

suspend fun AppDb.unanswerBill(before: BillBefore) = withTransaction {
    before.cash?.let { setDeleted(it, System.currentTimeMillis()) }
    before.sorted?.let { dao().setCategory(it, null, oneOff = false) }
    if (before.payment == null) dao().removeBillPayment(before.bill.id, before.dueOn) else dao().saveBillPayment(before.payment)
    dao().bill(before.bill.id)?.let { dao().saveBill(it.copy(receiverId = before.bill.receiverId)) }
}
