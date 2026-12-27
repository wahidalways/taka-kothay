package io.github.wahidalways.takakothay.ui

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.Months
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AccountRow
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.maybeSalary
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** What accounts, categories and entries are called, in the app's language. Plain calls, so search can use them too. */
class EntryTexts(
    private val res: Resources, private val lang: Lang,
    private val accounts: List<AccountRow>, private val senders: Map<String, Sender>, private val categories: List<CategoryRow>,
    private val way: MonthWay = MonthWay.CALENDAR,
    /** The accounts that are hidden now. */
    private val away: Set<Long> = emptySet(),
    /** You type it all, so a spend may be from any of your money, not only cash. */
    private val own: Boolean = false,
) {
    val accountAway: String get() = res.getString(R.string.account_away)

    private val accountById = accounts.associateBy { it.id }
    // A deleted one shows as Other until it's restored (R13)
    private val categoryById = categories.firstOrNull { it.builtInKey == "other" }.let { other -> categories.associate { it.id to if (it.deletedAt != null && other != null) other else it } }

    /** bKash, bKash (2) for a second SIM, or Dutch-Bangla Bank ••3752. */
    fun account(id: Long): String = if (away(id)) accountAway else accountById[id]?.let { it.name.ifEmpty { base(it) } + (if (it.name.isEmpty()) sim(it) else "") + tail(it) }.orEmpty()

    /** The same for a list's small line: an account number only when the bank has more than one account. */
    fun accountShort(id: Long): String {
        if (away(id)) return accountAway
        val a = accountById[id] ?: return ""
        if (a.name.isNotEmpty()) return a.name
        return base(a) + sim(a) + if (accounts.count { it.senderId == a.senderId } > 1) tail(a) else ""
    }

    fun away(account: Long): Boolean = account in away

    /** Whether either side of [e] is hidden, so it says no amount and no account. */
    fun away(e: EntryLine): Boolean = away(e.accountId) || e.otherAccountId?.let(::away) == true

    /** What hides [e]'s amount. */
    fun secret(e: EntryLine): Secret? = if (away(e)) Secret.ACCOUNT else Secret.SALARY.takeIf { e.maybeSalary }
    fun secret(e: EntryRow): Secret? = if (away(e.accountId)) Secret.ACCOUNT else Secret.SALARY.takeIf { e.maybeSalary }

    /** Whether [e]'s amount is hidden now, so nothing may tell it, a search for it either. */
    fun hides(e: EntryLine, secrets: Set<Secret>): Boolean = secret(e).let { it == Secret.ACCOUNT || secrets.hide(it) }

    /** Whether an SMS from it can be a hidden account's. */
    fun awaySender(senderId: String): Boolean = accounts.any { it.senderId == senderId && away(it.id) }

    fun sender(senderId: String): String = senders[senderId]?.name(lang) ?: senderId

    private fun base(a: AccountRow) = if (a.kind == "cash") res.getString(R.string.cash) else sender(a.senderId)
    private fun tail(a: AccountRow) = if (a.numberTail.isEmpty()) "" else " " + tail(a.numberTail)
    /** ••3752 */
    fun tail(digits: String): String = "••" + if (lang == Lang.BN) digits.toBanglaDigits() else digits
    private fun sim(a: AccountRow): String {
        val sims = accounts.filter { it.senderId == a.senderId && it.subId.isNotEmpty() }
        return if (sims.size > 1 && a in sims) " (${(sims.sortedBy { it.id }.indexOf(a) + 1L).lakh(lang)})" else ""
    }

    fun category(id: Long): String = categoryById[id]?.let(::category).orEmpty()
    fun category(row: CategoryRow): String = row.name.ifEmpty { STARTER[row.builtInKey]?.let(res::getString).orEmpty() }

    /** Its chart colour by name (`Colours.categories`). */
    fun colour(id: Long): String? = categoryById[id]?.colour

    fun title(e: EntryLine): String = when {
        e.otherType == EntryKind.ADD_MONEY -> res.getString(R.string.add_money_from, accountShort(e.accountId))
        e.paired -> res.getString(R.string.transfer)
        // Paid for someone else: where it went, as before. Who owes it is on its page
        else -> e.shop?.takeIf { e.type in BOUGHT || e.fromTheirs } ?: e.who?.takeIf { byWho(e) } ?: kind(e)
    }

    /** One in Recently deleted, which is in no list: what you typed, or what it was. */
    fun title(e: EntryRow): String = e.name.ifEmpty { res.getString(kind(e.type)) }

    /** Whether [e] goes by who it was with. The others go by what happened, whoever the agent or the machine was. */
    fun byWho(e: EntryLine) = !e.paired && e.type !in NAMED_BY_KIND

    /** What you said money to or from a person was. */
    fun answer(e: EntryLine): String = res.getString(
        if (e.backMinor != null) R.string.investment_return else when (e.countAs) {
            CountAs.SPENT -> if (e.refund) R.string.refund else if (e.saved) R.string.cat_saved else R.string.spending
            CountAs.IN -> R.string.came_in
            CountAs.TRANSFER -> R.string.transfer
            CountAs.NONE -> R.string.not_counted
            CountAs.LOAN -> loanText(e)
        },
    )

    /** "Sat 12 Dec, bKash", "by hand" for cash, and first the shop when you paid there for someone, or split it. */
    fun where(m: LoanMove, today: LocalDate): String = listOfNotNull(
        if (m.note != null) m.line?.takeIf { it.direction == Direction.OUT }?.let(::title) else m.line?.shop?.takeIf { m.line.type in BOUGHT || m.line.fromTheirs }, day(m.day, today), from(m),
    ).joinToString(", ")

    private fun from(m: LoanMove): String? = m.line?.let { if (accountById[it.accountId]?.kind == "cash") res.getString(R.string.by_hand) else accountShort(it.accountId) }

    /** [where] without its day: "bKash, Demo Super Shop". */
    fun how(m: LoanMove): String? = listOfNotNull(from(m), (if (m.note != null) m.line?.let(::title) else m.line?.shop?.takeIf { m.line.type in BOUGHT })).joinToString(", ").ifEmpty { null }

    /** What happened. Money a wallet moves isn't a bank transfer. */
    private fun kind(e: EntryLine): String = res.getString(
        when {
            e.type == EntryKind.TRANSFER && accountById[e.accountId]?.kind == "bank" -> R.string.kind_transfer
            own && e.type == EntryKind.CASH_SPEND -> R.string.spending
            own && e.type == EntryKind.CASH_GOT -> R.string.got
            else -> kind(e.type)
        },
    )

    /** The same as a sentence, for the slip. */
    private fun happened(e: EntryLine): String = when (e.type) {
        EntryKind.PAYMENT, EntryKind.CARD_PURCHASE -> res.getString(R.string.you_paid)
        EntryKind.BILL_PAY -> res.getString(R.string.you_paid_bill)
        EntryKind.SEND_MONEY, EntryKind.TRANSFER -> res.getString(if (e.direction == Direction.OUT) R.string.you_sent else R.string.you_received)
        EntryKind.RECEIVED -> res.getString(R.string.you_received)
        else -> kind(e)
    }

    /** "3 entries are now Food" */
    fun tagged(n: Int, category: Long): String = res.getQuantityString(R.plurals.now_in, n, n.toLong().lakh(lang), category(category))

    /** "1:30 pm, bKash", with the day in front when [today] is given, and the fee. The category follows as its own part. */
    fun detail(e: EntryLine, today: LocalDate? = null): String {
        val time = Instant.ofEpochMilli(e.occurredAt).dhakaTime().text(lang)
        return listOfNotNull(
            if (today == null) time else if (e.day == today) res.getString(R.string.today_at, time) else at(e.occurredAt, today),
            accounts(e),
            e.feeMinor.takeIf { it > 0 }?.let { res.getString(R.string.fee, Money(it, e.currency).text(lang)) },
            res.getString(R.string.own_money).takeIf { e.paired },
            e.salaryMonth?.let { if (way == MonthWay.CALENDAR) res.getString(R.string.salary) else res.getString(R.string.salary_for, month(it, today ?: e.day)) },
            res.getString(R.string.from_count).takeIf { e.type.fromCount },
            if (e.waits) res.getString(R.string.not_sorted) else res.getString(R.string.not_tagged).takeIf { hasCategory(e.countAs, e.type) && e.categoryId == null },
        ).joinToString(", ").of(e)
    }

    /** The list's small line: the account, and only what the row's picture and amount don't say. */
    fun brief(e: EntryLine): String = listOfNotNull(
        res.getString(loanText(e)).takeIf { e.countAs == CountAs.LOAN },
        accounts(e),
        e.feeMinor.takeIf { it > 0 }?.let { res.getString(R.string.fee, Money(it, e.currency).text(lang)) },
        e.salaryMonth?.let { if (way == MonthWay.CALENDAR) res.getString(R.string.salary) else res.getString(R.string.salary_for, month(it, e.day)) },
        res.getString(R.string.from_count).takeIf { e.type.fromCount },
    ).joinToString(", ").of(e)

    /** Without the fee while [e] is hidden. */
    private fun String.of(e: EntryLine) = if (away(e)) withoutMoney() else this

    /** bKash, or DBBL to bKash when the money stayed with you. */
    private fun accounts(e: EntryLine): String {
        if (e.fromSaved) return res.getString(R.string.from_savings)
        val own = accountShort(e.accountId)
        val other = e.otherAccountId?.let { if (accountById[it]?.kind == "cash") res.getString(R.string.cash_wallet) else accountShort(it) } ?: return own
        return if (e.direction == Direction.OUT) res.getString(R.string.account_to, own, other) else res.getString(R.string.account_to, other, own)
    }

    /**
     * What [e]'s slip says (R20). [sides] is its entry, or both of a pair, whose fees are already added up in [e]. What
     * else its SMS gave, like the balance, is in the SMS itself, behind the page's menu. [split] is what the others owe
     * while you're still choosing it, and [theirs] when that part is out of money they gave you (R77).
     */
    fun slip(e: EntryLine, sides: List<EntryRow>, today: LocalDate, split: Long = e.splitMinor, theirs: Boolean = false): SlipText {
        val spent = e.countAs == CountAs.SPENT
        fun money(minor: Long, currency: String = e.currency) = Money(minor, currency).exact(lang).of(e)
        val happened = if (e.paired) title(e) else happened(e)
        // The name you'd see in the list, when there is one
        val who = title(e).takeIf { byWho(e) && it != kind(e) }
        return SlipText(
            what = happened.takeIf { who != null },
            title = who ?: happened,
            money = Money(e.amountMinor, e.currency),
            plus = e.countAs == CountAs.IN || e.refund,
            note = if (spent || e.feeMinor == 0L || e.hiddenAt != null) null else res.getString(R.string.fee_counts, money(e.feeMinor)),
            at = at(e.occurredAt, today),
            rows = buildList {
                if (split > 0) {
                    add(res.getString(R.string.your_share) to money(e.amountMinor - split))
                    add(res.getString(if (e.direction == Direction.IN) R.string.others_money else if (theirs) R.string.from_others else R.string.comes_back) to money(split))
                }
                if (e.backMinor != null && e.backMinor in 1 until e.amountMinor) {
                    add(res.getString(R.string.profit) to money(e.earnedMinor))
                    add(res.getString(R.string.own_back) to money(e.backMinor))
                }
                if (e.paidMinor != null && e.paidCurrency != null) add(res.getString(R.string.abroad_paid) to money(e.paidMinor, e.paidCurrency))
                if (e.feeMinor > 0) add(res.getString(R.string.fee_label) to money(e.feeMinor))
                add(res.getString(R.string.account) to accounts(e))
                // The title already names everyone else
                if (e.type in NAMED_BY_KIND && !e.paired && e.receiverKey != null) add(res.getString(if (e.direction == Direction.OUT) R.string.name_out else R.string.name_in) to e.who.orEmpty())
                if (e.type.fromCount) add(res.getString(R.string.added) to res.getString(R.string.from_count))
                else if (sides.any { it.source == "hand" }) add(res.getString(R.string.added) to res.getString(if (sides.any { it.smsId != null }) R.string.added_from_sms else R.string.added_by_you))
                if (e.note.isNotEmpty()) add(res.getString(R.string.note) to e.note)
            },
            secret = secret(e),
            number = e.receiverKey?.takeIf { who != null && it != who && PHONE_NUMBER.containsMatchIn(it) },
        )
    }

    /** Sun 20 Dec, 1:30 pm, with the year once it's another one. */
    fun at(millis: Long, today: LocalDate = Instant.now().dhakaDate()): String =
        Instant.ofEpochMilli(millis).let { it.dhakaDate().shortText(lang) + year(it.dhakaDate().year, today) + ", " + it.dhakaTime().text(lang) }

    /** Wed 25 Nov, with the year once it's another one. */
    fun day(on: LocalDate, today: LocalDate = Instant.now().dhakaDate()): String = on.shortText(lang) + year(on.year, today)

    /** December, or December 2025 once it's another year. */
    fun month(m: YearMonth, today: LocalDate): String = m.month.text(lang, long = true) + year(m.year, today)

    /** 1 – 31 Dec, 25 Nov – 23 Dec, or From 24 Dec while the next payday hasn't come. With the year once it's another one. */
    fun cycle(m: YearMonth, months: Months, today: LocalDate): String {
        val (start, end) = months.start(m) to (months.end(m) ?: return res.getString(R.string.from_day, months.start(m).dayMonth(lang)) + year(months.start(m).year, today))
        val same = YearMonth.from(start) == YearMonth.from(end)
        return res.getString(R.string.date_range, if (same) start.dayOfMonth.toLong().lakh(lang) else start.dayMonth(lang), end.dayMonth(lang)) + year(end.year, today)
    }

    private fun year(year: Int, today: LocalDate) = if (year == today.year) "" else " " + year.toString().let { if (lang == Lang.BN) it.toBanglaDigits() else it }

    internal companion object {
        private val NAMED_BY_KIND = setOf(
            EntryKind.CASH_OUT, EntryKind.ATM_WITHDRAWAL, EntryKind.CASH_IN, EntryKind.ADD_MONEY, EntryKind.CARD_BILL_PAYMENT,
            EntryKind.CASH_NOT_ITEMISED, EntryKind.CASH_FROM_ELSEWHERE,
        )
        val STARTER = mapOf(
            "food" to R.string.cat_food, "groceries" to R.string.cat_groceries, "transport" to R.string.cat_transport, "bills" to R.string.cat_bills,
            "recharge" to R.string.cat_recharge, "shopping" to R.string.cat_shopping, "health" to R.string.cat_health, "education" to R.string.cat_education,
            "family" to R.string.cat_family, "fees" to R.string.cat_fees, "other" to R.string.cat_other, "saved" to R.string.cat_saved,
            "snacks" to R.string.cat_snacks, "fuel" to R.string.cat_fuel, "rent" to R.string.cat_rent, "house" to R.string.cat_house, "help" to R.string.cat_help, "clothes" to R.string.cat_clothes, "care" to R.string.cat_care, "sports" to R.string.cat_sports, "gadgets" to R.string.cat_gadgets, "subscriptions" to R.string.cat_subscriptions, "fun" to R.string.cat_fun, "trips" to R.string.cat_trips, "children" to R.string.cat_children, "gifts" to R.string.cat_gifts, "giving" to R.string.cat_giving,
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
fun rememberTexts(accounts: List<AccountRow>, senders: Map<String, Sender>, categories: List<CategoryRow> = emptyList(), way: MonthWay = MonthWay.CALENDAR, own: Boolean = false): EntryTexts {
    val res = LocalResources.current
    val lang = lang
    val away = LocalAway.current.ids
    return remember(res, lang, accounts, senders, categories, way, away, own) { EntryTexts(res, lang, accounts, senders, categories, way, away, own) }
}

@Composable
fun rememberTexts(data: EntriesData, senders: Map<String, Sender>): EntryTexts = rememberTexts(data.accounts, senders, data.categories, data.months.way, data.own)

/** What a shop or a company got. Money to a person asks what it was by itself. */
internal val BOUGHT = setOf(EntryKind.PAYMENT, EntryKind.BILL_PAY, EntryKind.MOBILE_RECHARGE, EntryKind.CARD_PURCHASE)

/** You said it's something else, so it's in no total. A count's "Cash from elsewhere" says so itself. */
internal fun uncounted(e: EntryLine) = e.countAs == CountAs.NONE && !e.type.fromCount

/** What a loan's money was. With no loan it was paid back for one you never wrote down. */
@StringRes
internal fun loanText(e: EntryLine): Int {
    val given = e.direction == e.loanSide?.given
    return if (e.loanSide == LoanSide.HELD) (if (given) R.string.others_money else R.string.from_others) else if (given && e.type in BOUGHT) R.string.for_someone
    else if (e.direction == Direction.OUT) (if (given) R.string.you_lent else R.string.you_repaid) else if (given) R.string.you_borrowed else R.string.they_repaid
}

/** You sent it out of what someone gave you for it (R77): it goes by who got it, not by whose it was. */
private val EntryLine.fromTheirs: Boolean get() = loanSide == LoanSide.HELD && direction == Direction.OUT

/** "Rafi's" or "রাফির": Bangla's ending goes by the name's last letter. */
internal fun whose(name: String, lang: Lang): String = if (lang == Lang.EN) "$name's" else name + when (name.last()) {
    in 'ক'..'হ', 'ৎ', '\u09DC', '\u09DD', '\u09DF', '\u09BC' -> "ের"
    in 'া'..'ৌ', 'অ', 'আ' -> "র"
    in 'ই'..'ঔ' -> "য়ের"
    else -> "-এর"
}

/** Whose money you hold: one person's by name, or other people's. */
@Composable
internal fun whose(debts: List<Debt>): String = debts.singleOrNull().let { d -> if (debts.size > 1) stringResource(R.string.of_others) else d?.who?.let { whose(it, lang) } ?: stringResource(R.string.of_someone) }
