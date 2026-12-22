package io.github.wahidalways.takakothay.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** What accounts, categories and entries are called, in the app's language. Plain calls, so search can use them too. */
class EntryTexts(
    private val res: Resources, private val lang: Lang,
    private val accounts: List<AccountRow>, private val senders: Map<String, Sender>, private val categories: List<CategoryRow>,
) {
    private val accountById = accounts.associateBy { it.id }
    private val categoryById = categories.associateBy { it.id }

    /** bKash, bKash (2) for a second SIM, or Dutch-Bangla Bank ••3752. */
    fun account(id: Long): String = accountById[id]?.let { it.name.ifEmpty { base(it) } + (if (it.name.isEmpty()) sim(it) else "") + tail(it) }.orEmpty()

    /** The same for a list's small line: an account number only when the bank has more than one account. */
    fun accountShort(id: Long): String {
        val a = accountById[id] ?: return ""
        if (a.name.isNotEmpty()) return a.name
        return base(a) + sim(a) + if (accounts.count { it.senderId == a.senderId } > 1) tail(a) else ""
    }

    fun sender(senderId: String): String = senders[senderId]?.name(lang) ?: senderId

    private fun base(a: AccountRow) = if (a.kind == "cash") res.getString(R.string.cash) else sender(a.senderId)
    private fun tail(a: AccountRow) = if (a.numberTail.isEmpty()) "" else " ••" + a.numberTail.let { if (lang == Lang.BN) it.toBanglaDigits() else it }
    private fun sim(a: AccountRow): String {
        val sims = accounts.filter { it.senderId == a.senderId && it.subId.isNotEmpty() }
        return if (sims.size > 1 && a in sims) " (${(sims.sortedBy { it.id }.indexOf(a) + 1L).lakh(lang)})" else ""
    }

    fun category(id: Long): String = categoryById[id]?.let(::category).orEmpty()
    fun category(row: CategoryRow): String = row.name.ifEmpty { STARTER[row.builtInKey]?.let(res::getString).orEmpty() }

    /** Its chart colour by name (`Colours.categories`). */
    fun colour(id: Long): String? = categoryById[id]?.colour

    fun title(e: EntryLine): String = when {
        e.paired -> res.getString(R.string.add_money_from, accountShort(e.accountId))
        e.type in NAMED_BY_KIND -> res.getString(kind(e.type))
        else -> e.who ?: res.getString(kind(e.type))
    }

    /** "1:30 pm, bKash", with the day in front when [today] is given, and the fee. The category follows as its own part. */
    fun detail(e: EntryLine, today: LocalDate? = null): String {
        val time = Instant.ofEpochMilli(e.occurredAt).dhakaTime().text(lang)
        val at = if (today == null) time else if (e.day == today) res.getString(R.string.today_at, time) else "${e.day.shortText(lang)}, $time"
        val other = e.otherAccountId?.let { if (accountById[it]?.kind == "cash") res.getString(R.string.cash_wallet) else accountShort(it) }
        val own = accountShort(e.accountId)
        return listOfNotNull(
            at,
            if (other == null) own else if (e.direction == Direction.OUT) res.getString(R.string.account_to, own, other) else res.getString(R.string.account_to, other, own),
            e.feeMinor.takeIf { it > 0 }?.let { res.getString(R.string.fee, Money(it, e.currency).text(lang)) },
            res.getString(R.string.own_money).takeIf { e.paired },
            res.getString(R.string.from_count).takeIf { e.type == EntryKind.CASH_NOT_ITEMISED || e.type == EntryKind.CASH_FROM_ELSEWHERE },
            res.getString(R.string.not_tagged).takeIf { e.countAs == CountAs.SPENT && e.categoryId == null && e.type != EntryKind.CASH_NOT_ITEMISED },
        ).joinToString(", ")
    }

    /** December, or December 2025 once it's another year. */
    fun month(m: YearMonth, today: LocalDate): String =
        m.month.text(lang, long = true) + if (m.year == today.year) "" else " " + m.year.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }

    private companion object {
        /** These say what happened, not who the agent or machine was. */
        val NAMED_BY_KIND = setOf(
            EntryKind.CASH_OUT, EntryKind.ATM_WITHDRAWAL, EntryKind.CASH_IN, EntryKind.ADD_MONEY, EntryKind.CARD_BILL_PAYMENT,
            EntryKind.CASH_NOT_ITEMISED, EntryKind.CASH_FROM_ELSEWHERE,
        )
        val STARTER = mapOf(
            "food" to R.string.cat_food, "groceries" to R.string.cat_groceries, "transport" to R.string.cat_transport, "bills" to R.string.cat_bills,
            "recharge" to R.string.cat_recharge, "shopping" to R.string.cat_shopping, "health" to R.string.cat_health, "education" to R.string.cat_education,
            "family" to R.string.cat_family, "fees" to R.string.cat_fees, "other" to R.string.cat_other,
        )

        @StringRes
        fun kind(k: EntryKind): Int = when (k) {
            EntryKind.PAYMENT -> R.string.kind_payment
            EntryKind.SEND_MONEY -> R.string.kind_send_money
            EntryKind.CASH_OUT -> R.string.kind_cash_out
            EntryKind.CASH_IN -> R.string.kind_cash_in
            EntryKind.RECEIVED -> R.string.kind_received
            EntryKind.BILL_PAY -> R.string.kind_bill_pay
            EntryKind.MOBILE_RECHARGE -> R.string.cat_recharge
            EntryKind.CARD_PURCHASE -> R.string.kind_card_purchase
            EntryKind.CARD_BILL_PAYMENT -> R.string.kind_card_bill
            EntryKind.ATM_WITHDRAWAL -> R.string.kind_atm
            EntryKind.ADD_MONEY -> R.string.kind_add_money
            EntryKind.TRANSFER -> R.string.transfer
            EntryKind.CASH_SPEND -> R.string.kind_cash_spend
            EntryKind.CASH_GOT -> R.string.kind_cash_got
            EntryKind.CASH_NOT_ITEMISED -> R.string.cash_not_itemised
            EntryKind.CASH_FROM_ELSEWHERE -> R.string.cash_elsewhere
        }
    }
}

@Composable
fun rememberTexts(accounts: List<AccountRow>, senders: Map<String, Sender>, categories: List<CategoryRow> = emptyList()): EntryTexts {
    val res = LocalResources.current
    val lang = lang
    return remember(res, lang, accounts, senders, categories) { EntryTexts(res, lang, accounts, senders, categories) }
}
