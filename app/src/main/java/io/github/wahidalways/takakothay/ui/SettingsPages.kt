package io.github.wahidalways.takakothay.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.RecentlyDeleted
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.data.AccountLine
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.KEEP_IGNORED
import io.github.wahidalways.takakothay.data.RuleLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.maybeSalary
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.accountLines
import io.github.wahidalways.takakothay.data.cashHeld
import io.github.wahidalways.takakothay.data.earlierToTag
import io.github.wahidalways.takakothay.data.setDeleted
import io.github.wahidalways.takakothay.data.setOwn
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant

// The pages behind Settings' rows (design/mockups/09-settings), in the order they're listed there.

// ---------- Accounts ----------

@Composable
internal fun AccountsPage(data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) {
    val title = stringResource(R.string.accounts)
    val (lines, cash) = produceState<Pair<List<AccountLine>, CashHeld>?>(null, data) { value = db.accountLines() to db.cashHeld() }.value ?: return Page(title, nav) {}
    val (own, others) = lines.partition { it.account.isOwn }
    fun row(line: AccountLine): @Composable () -> Unit = {
        Line(texts.account(line.account.id), stringResource(R.string.account_sms, line.sms.toLong().lakh(lang)), onTap = { nav.open(SettingsPlace(SettingsPage.ACCOUNT, line.account.id.toString())) }) {
            line.balance?.let { Amount(it.now, shortDay(it.at.toEpochMilli()), secret = Secret.BALANCE) }
        }
    }
    AccountsAway { show ->
        Page(title, nav) {
            if (show != null) card("away", rows = listOf { AllAccounts(show) }) else {
                card("own", R.string.accounts_yours, rows = own.map(::row) + {
                    Line(stringResource(R.string.cash_wallet), stringResource(R.string.cash_wallet_detail), onTap = { nav.open(CountPlace) }) {
                        Amount(Money(cash.minor), stringResource(R.string.counted, shortDay(cash.countedAt)), secret = Secret.BALANCE)
                    }
                })
                if (others.isEmpty()) card("others", R.string.accounts_others, rows = listOf { Quiet(R.string.accounts_none) })
                else card("others", R.string.accounts_others, rows = others.map(::row))
            }
            card("banks", rows = listOf { BanksLine(nav) })
        }
    }
}

/** What an account or an entry is worth, over what that goes by. */
@Composable
private fun Amount(money: Money, small: String, plus: Boolean = false, secret: Secret? = null) = Column(horizontalAlignment = if (largeText) Alignment.Start else Alignment.End) {
    MoneyText(money, plus = plus, color = if (plus) colours.accText else colours.ink, style = MaterialTheme.typography.labelLarge, secret = secret)
    Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
}

/** `.empty`, in a card. */
@Composable
private fun Quiet(@StringRes text: Int) = Text(stringResource(text), Modifier.padding(horizontal = 16.dp, vertical = 12.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun BanksLine(nav: Nav) = Line(stringResource(R.string.banks), stringResource(R.string.banks_detail), onTap = { nav.open(SettingsPlace(SettingsPage.BANKS)) })

@Composable
internal fun AccountPage(data: EntriesData, id: Long, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val title = texts.account(id)
    val line = produceState<AccountLine?>(null, data) { value = db.accountLines().firstOrNull { it.account.id == id } }.value ?: return Page(title, nav) {}
    var asking by rememberSaveable { mutableStateOf<Long?>(null) }
    val cards = data.checks.cards.filter { it.accountId == id }
    val gaps = data.checks.gaps.filter { it.accountId == id }
    Page(title, nav) {
        val balance = line.balance
        if (balance != null) item("balance") {
            Panel(Modifier.padding(top = 4.dp)) {
                Text(stringResource(R.string.balance), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
                MoneyFigure(balance.now, Modifier.padding(top = 8.dp, bottom = 4.dp), size = 32.sp, secret = Secret.BALANCE)
                val day = shortDay(balance.saidAt.toEpochMilli())
                VeilText(Secret.BALANCE.takeIf { balance.at != balance.saidAt }, color = colours.ink2, style = MaterialTheme.typography.bodyMedium) { when {
                    // The SMS since then gave no balance
                    balance.at != balance.saidAt -> stringResource(R.string.balance_since, it.of(balance.said.exact(lang)), day)
                    balance.saidAt.dhakaDate() == Instant.now().dhakaDate() -> stringResource(R.string.balance_today)
                    else -> stringResource(R.string.balance_from, day)
                } }
            }
        }
        val own = line.account.isOwn
        card("account", rows = listOfNotNull(
            { SwitchRow(stringResource(R.string.yours), stringResource(R.string.yours_detail), own) { on -> scope.launch { db.setOwn(db.dao().ownAccountIds().toSet().let { if (on) it + id else it - id }) } } },
            // Entries leaves out the ones that aren't yours
            if (own) ({ Line(stringResource(R.string.its_entries), stringResource(R.string.account_sms, line.sms.toLong().lakh(lang)), onTap = { nav.entries(EntriesView(filter = Filter(accounts = setOf(id)))) }) }) else null,
            if (gaps.isEmpty()) null else ({
                val (left, came) = gaps.map { it.moved.minor }.partition { it < 0 }
                val sums = listOfNotNull(R.string.gaps_left.takeIf { left.isNotEmpty() }?.let { stringResource(it, Money(-left.sum()).text(lang)) }, R.string.gaps_came.takeIf { came.isNotEmpty() }?.let { stringResource(it, Money(came.sum()).text(lang)) })
                Line(stringResource(R.string.gaps), sums.joinToString(", ").let { if (LocalSecrets.current.hide(Secret.BALANCE)) it.withoutMoney() else it }, onTap = { nav.open(SettingsPlace(SettingsPage.GAPS, id.toString())) }) { Count(gaps.size) }
            }),
        ))
        card("cards", R.string.cards, R.string.cards_note, cards.map { c -> { Line(texts.tail(c.tail), onTap = { asking = c.id }) } })
    }
    cards.firstOrNull { it.id == asking }?.let { c ->
        Sheet({ asking = null }) { answer ->
            SheetTitle(stringResource(R.string.card_which, texts.tail(c.tail)), Modifier.padding(bottom = 16.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { CardAnswers(c, data, texts, db, nav) { answer { asking = null } } }
        }
    }
}

// ---------- Banks and wallets ----------

@Composable
internal fun BanksPage(senders: Map<String, Sender>, off: Set<String>?, nav: Nav, onBank: (String, Boolean) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var asking by rememberSaveable { mutableStateOf(false) }
    val reads = remember(senders) { senders.map { (id, s) -> id to READ_NOTES[s.name].let { Bank(s.name, s.nameBn, it?.noteEn.orEmpty(), it?.noteBn.orEmpty()) } }.sortedBy { it.second.en.lowercase() } }
    val names = reads.map { it.second.en }.toSet()
    fun Bank.name(lang: Lang) = if (lang == Lang.BN) bn else en
    fun Bank.note(lang: Lang) = (if (lang == Lang.BN) noteBn else noteEn).ifEmpty { null }
    val title = stringResource(R.string.banks)
    if (off == null) return Page(title, nav) {}
    Page(title, nav) {
        item("search") { SearchWell(query, R.string.banks_search) { query = it } }
        // They came with the app, so they're turned off, not deleted (R13's rule for categories too)
        card("now", R.string.banks_now, R.string.banks_off_note, reads.filter { it.second.matches(query) }.map { (id, b) ->
            { SwitchRow(b.name(lang), b.note(lang), id !in off) { onBank(id, it) } }
        })
        if (query.isBlank()) item("others") { Note(R.string.banks_note) }
        BANKS.forEach { (kind, banks) -> card("kind $kind", kind, rows = banks.filter { it.en !in names && it.matches(query) }.map { b -> { Line(b.name(lang), b.note(lang)) } }) }
        card("missing", rows = listOf { Line(stringResource(R.string.bank_missing), stringResource(R.string.bank_missing_detail), onTap = { asking = true }) })
    }
    if (asking) GitHubDialog(R.string.bank_missing, NEW_BANK) { asking = false }
}

@Composable
private fun SearchWell(query: String, @StringRes hint: Int, onChange: (String) -> Unit) = Well(Modifier.padding(top = 4.dp), colours.top) {
    Glyph(R.drawable.ic_search, null, Modifier.size(20.dp), colours.ink3)
    Typing(query, stringResource(hint), onChange, search = true)
}

// ---------- Categories (R13) ----------

@Composable
internal fun CategoriesPage(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    // The one whose sheet is open, or 0 for a new one
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    Page(stringResource(R.string.categories), nav) {
        fun rows(list: List<CategoryRow>): List<@Composable () -> Unit> = list.map { c ->
            { Line(texts.category(c), dot = colours.category(c.colour), onTap = if (c.builtInKey == "other") null else ({ editing = c.id })) }
        }
        card("categories", rows = rows(data.offered))
        card("off", R.string.turned_off, rows = rows(data.categories.filter { it.deletedAt == null && it.offAt != null }))
        item("note") { Note(R.string.categories_note) }
        item("add") { SecondButton(stringResource(R.string.add_category), Modifier.fillMaxWidth().padding(top = 20.dp)) { editing = 0 } }
    }
    val row = data.categories.firstOrNull { it.id == editing }
    if (editing == 0L) Sheet({ editing = null }) { answer ->
        SheetTitle(stringResource(R.string.new_category))
        NameForm("", { data.taken(it, texts) }) { name -> answer { editing = null; scope.launch { db.dao().insertCategory(CategoryRow(name = name, colour = "other")) } } }
    } else if (row != null) Sheet({ editing = null }) { answer ->
        val name = texts.category(row)
        SheetTitle(name)
        // Saved as it was, a starter category keeps following the app's language
        NameForm(name, { data.taken(it, texts, row.id) }, typing = false) { typed -> answer { editing = null; if (typed != name) scope.launch { db.dao().renameCategory(row.id, typed) } } }
        val deleted = stringResource(R.string.deleted)
        val kind = Category(row.id, row.builtInKey)
        if (kind.canTurnOff) Column(Modifier.padding(top = 16.dp).clip(RoundedCornerShape(12.dp)).background(colours.raised)) {
            SwitchRow(stringResource(R.string.category_on), stringResource(R.string.category_on_detail), row.offAt == null) { on ->
                scope.launch { db.dao().setCategoryOff(row.id, if (on) null else System.currentTimeMillis()) }
            }
        }
        if (row.builtInKey == "fees") Note(R.string.fees_stay)
        if (kind.canDelete) {
            QuietButton(stringResource(R.string.delete), Modifier.fillMaxWidth().padding(top = 8.dp)) {
                answer {
                    editing = null
                    nav.undoable(deleted, { db.dao().setCategoryDeleted(row.id, System.currentTimeMillis()) }) { db.dao().setCategoryDeleted(row.id, null) }
                }
            }
            Text(stringResource(R.string.category_delete), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---------- Receivers and rules (R14, R16) ----------

/** On the page: with a rule, or a name and none, which asks each time. */
internal val RuleLine.listed get() = named || deletedAt == null

@Composable
internal fun RulesPage(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val title = stringResource(R.string.rules)
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    // The category just picked for it, while it asks about the earlier ones
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    val rules = db.read { rules() }?.filter { it.listed } ?: return Page(title, nav) {}
    // Not while its category is turned off: then it asks each time, until that's on again
    val off = data.categories.filter { it.offAt != null }.map { it.id }
    fun category(r: RuleLine) = r.categoryId?.takeIf { r.deletedAt == null && it !in off }
    Page(title, nav) {
        if (rules.isEmpty()) card("none", rows = listOf { Quiet(R.string.rules_none) }) else {
            item("search") { SearchWell(query, R.string.search) { query = it } }
            val found = rules.filter { r -> listOf(r.who, r.key, category(r)?.let(texts::category).orEmpty()).any { it.contains(query.trim(), ignoreCase = true) } }
            card("rules", R.string.most_used, R.string.rules_note, found.map { r ->
                {
                    val at = category(r)
                    // A named number says which one it is
                    Line(r.who, listOfNotNull(r.key.takeIf { r.named }, entries(r.entries)).joinToString(", "), onTap = { open = r.receiverId; chosen = null }) {
                        if (at == null) Value(stringResource(R.string.asks_each_time)) else Value(texts.category(at), colours.category(texts.colour(at)))
                    }
                }
            })
        }
        card("banks", rows = listOf { BanksLine(nav) })
    }
    val r = rules.firstOrNull { it.receiverId == open } ?: return
    val picked = chosen
    if (picked == null) {
        val now = category(r)
        val deleted = stringResource(R.string.deleted)
        CategorySheet(
            data, texts, db, now, onClose = { open = null }, title = r.who, small = entries(r.entries),
            onDelete = if (r.categoryId == null || r.deletedAt != null) null else ({
                open = null
                nav.undoable(deleted, { db.dao().setRuleDeleted(r.receiverId, System.currentTimeMillis()) }) { db.dao().setRuleDeleted(r.receiverId, null) }
            }),
        ) { category ->
            if (category == now) open = null else {
                chosen = category
                scope.launch { db.tag(r.receiverId, category) }
            }
        }
    } else {
        val others = produceState<Int?>(null, r.receiverId, picked) { value = db.earlierToTag(r.receiverId, picked).size }.value
        if (others == 0) LaunchedEffect(Unit) { open = null }
        else if (others != null) Question(pluralStringResource(R.plurals.tag_earlier, others, others.toLong().lakh(lang), r.who), onNo = { open = null }) {
            open = null
            scope.launch { db.tag(r.receiverId, picked, alsoEarlier = true) }
        }
    }
}

// ---------- Recently deleted (R66) ----------

/** One thing in Recently deleted. [after] is what Restore does. */
internal class Deleted(
    val key: String, val title: String, val at: Long, val after: String, val amount: Money? = null, val plus: Boolean = false, val account: String = "", val secret: Secret? = null,
    val restore: suspend () -> Unit, val remove: suspend () -> Unit,
)

/** The newest deletion first; null until it's read. */
@Composable
internal fun AppDb.deleted(data: EntriesData, texts: EntryTexts): List<Deleted>? {
    val res = LocalResources.current
    val entries = read { deletedEntries() } ?: return null
    val rules = read { rules() } ?: return null
    val bills = read { bills() } ?: return null
    val db = this
    return remember(entries, rules, bills, data.categories, texts) {
        val dao = db.dao()
        val ofEntries = entries.map { e ->
            val spent = e.countAs == CountAs.SPENT
            Deleted(
                "entry ${e.id}", texts.title(e), e.deletedAt ?: 0, res.getString(R.string.restore_entry), Money(if (spent) -e.amountMinor else e.amountMinor, e.currency), e.countAs == CountAs.IN,
                texts.accountShort(e.accountId), Secret.SALARY.takeIf { e.maybeSalary }, { db.setDeleted(e.id, null) }, { dao.removeEntry(e.id) },
            )
        }
        val ofCategories = data.categories.filter { it.deletedAt != null }.map { c ->
            Deleted("category ${c.id}", res.getString(R.string.deleted_category, texts.category(c)), c.deletedAt ?: 0, res.getString(R.string.restore_category), restore = { dao.setCategoryDeleted(c.id, null) }, remove = { dao.removeCategory(c.id) })
        }
        val ofRules = rules.filter { it.deletedAt != null }.map { r ->
            val after = res.getString(R.string.restore_rule, r.categoryId?.let(texts::category).orEmpty())
            Deleted("rule ${r.receiverId}", res.getString(R.string.deleted_rule, r.who), r.deletedAt ?: 0, after, restore = { dao.setRuleDeleted(r.receiverId, null) }, remove = { dao.removeRule(r.receiverId) })
        }
        val ofBills = bills.filter { it.deletedAt != null }.map { b ->
            Deleted("bill ${b.id}", res.getString(R.string.deleted_bill, b.name), b.deletedAt ?: 0, res.getString(R.string.restore_bill), restore = { dao.setBillDeleted(b.id, null) }, remove = { dao.removeBill(b.id) })
        }
        (ofEntries + ofCategories + ofRules + ofBills).sortedByDescending { it.at }
    }
}

@Composable
internal fun DeletedPage(data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) {
    val title = stringResource(R.string.recently_deleted)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var sure by rememberSaveable { mutableStateOf(false) }
    val all = db.deleted(data, texts) ?: return Page(title, nav) {}
    Page(title, nav) {
        if (all.isEmpty()) card("none", rows = listOf { Quiet(R.string.deleted_none) }) else {
            item("help") { Note(R.string.deleted_help, Modifier.padding(bottom = 4.dp)) }
            card("deleted", rows = all.map { d ->
                { Line(d.title, deletedWhen(d), onTap = { open = d.key; sure = false }) { if (d.amount != null) Amount(d.amount, d.account, d.plus, d.secret) } }
            })
        }
    }
    val d = all.firstOrNull { it.key == open } ?: return
    if (sure) {
        val gone = stringResource(R.string.deleted_good)
        Question(stringResource(R.string.delete_good_ask), onNo = { open = null }, stringResource(R.string.delete_good_body), R.string.delete_good, R.string.cancel) {
            open = null
            nav.undoable(gone, d.remove, null)
        }
    } else Sheet({ if (!sure) open = null }) { answer ->
        val restored = stringResource(R.string.restored)
        SheetTitle(d.title)
        if (d.amount != null) VeilText(d.secret, Modifier.padding(top = 8.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { it.of((if (d.plus) "+" else "") + d.amount.exact(lang)) + ", " + d.account }
        Text(deletedWhen(d), Modifier.padding(top = if (d.amount == null) 8.dp else 0.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        Text(d.after, Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        MainButton(stringResource(R.string.restore), Modifier.fillMaxWidth().padding(top = 20.dp)) { answer { open = null; nav.undoable(restored, d.restore, null) } }
        QuietButton(stringResource(R.string.delete_now), Modifier.fillMaxWidth().padding(top = 4.dp)) { answer { sure = true } }
    }
}

/** "Deleted Thu 10 Dec, 50 days left" */
@Composable
private fun deletedWhen(d: Deleted): String {
    val at = Instant.ofEpochMilli(d.at)
    // Past its day until the midnight job takes it (M1.15)
    val left = RecentlyDeleted.daysLeft(at, Instant.now().dhakaDate()).coerceAtLeast(0)
    return pluralStringResource(R.plurals.deleted_when, left.toInt(), at.dhakaDate().shortText(lang), left.lakh(lang))
}

// ---------- Ignored SMS (R8, flow F3) ----------

/** Why an SMS made no entry, from `sms_message.reason`. The rule files' other reasons are all notices. */
internal enum class IgnoredKind(@param:StringRes val title: Int, private vararg val reasons: String) {
    CODE(R.string.ignored_code, "code"), OFFER(R.string.ignored_offer, "offer"), BALANCE(R.string.ignored_balance, "balance"),
    UNDONE(R.string.ignored_undone, "reserved", "released", "reversal", "pending"), NOTICE(R.string.ignored_notice),
    DISMISSED(R.string.ignored_dismissed, "dismissed"), DUPLICATE(R.string.ignored_duplicate, "duplicate"), FAKE(R.string.ignored_fake);

    companion object {
        fun of(sms: SmsRow): IgnoredKind = if (sms.status == "fake") FAKE else entries.firstOrNull { sms.reason in it.reasons } ?: NOTICE
    }
}

/** The last 30 days', as they're kept (08). */
@Composable
internal fun AppDb.ignored(): List<SmsRow>? {
    val from = remember { System.currentTimeMillis() - KEEP_IGNORED }
    return read { ignoredSms(from) }
}

@Composable
internal fun IgnoredPage(db: AppDb, nav: Nav) {
    val title = stringResource(R.string.ignored_sms)
    val kinds = db.ignored()?.groupingBy(IgnoredKind::of)?.eachCount() ?: return Page(title, nav) {}
    Page(title, nav) {
        item("help") { Note(R.string.ignored_help) }
        if (kinds.isEmpty()) card("none", rows = listOf { Quiet(R.string.ignored_none) })
        else card("kinds", R.string.last_30_days, R.string.ignored_codes_note.takeIf { IgnoredKind.CODE in kinds }, IgnoredKind.entries.filter { it in kinds }.map { k ->
            { Line(stringResource(k.title), onTap = { nav.open(SettingsPlace(SettingsPage.IGNORED_GROUP, k.name)) }) { Count(kinds[k]) } }
        })
    }
}

@Composable
internal fun IgnoredGroupPage(kind: IgnoredKind, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val title = stringResource(kind.title)
    val all = db.ignored()?.filter { IgnoredKind.of(it) == kind } ?: return Page(title, nav) {}
    Page(title, nav) {
        item("title") { Label(R.string.last_30_days) }
        itemsIndexed(all, key = { _, sms -> sms.id }) { _, sms ->
            Panel(Modifier.padding(bottom = 12.dp)) {
                SmsBubble(if (kind == IgnoredKind.FAKE) sms.sender else texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body)
                // To Needs a look, where Make an entry takes over. A fake is nobody's money
                if (kind != IgnoredKind.FAKE) SecondButton(stringResource(R.string.money_sms), Modifier.padding(top = 12.dp)) {
                    scope.launch { db.dao().moveSms(sms.id, "unread", "", System.currentTimeMillis()) }
                    nav.open(LookPlace(Look.Sms.key(sms.id)))
                }
            }
        }
    }
}

// ---------- About ----------

private const val GITHUB = "https://github.com/wahidalways/taka-kothay"
private const val NEW_BANK = "$GITHUB/issues/new?template=new-bank-sample.yml"

@Composable
internal fun AboutPage(nav: Nav) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val version = version()
    Page("", nav) {
        item("name") {
            Column(Modifier.padding(horizontal = 4.dp).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
                if (lang != Lang.BN) Text(stringResource(R.string.name_bangla), color = colours.ink2, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.version, version), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
            }
        }
        card("about", rows = listOf(
            { Line(stringResource(R.string.source_code), stringResource(R.string.source_detail), onTap = { asking = GITHUB }) },
            { Line(stringResource(R.string.help_add), stringResource(R.string.opens_github), onTap = { asking = "$GITHUB/issues/new/choose" }) },
            { Line(stringResource(R.string.libraries), onTap = { nav.open(SettingsPlace(SettingsPage.LIBRARIES)) }) },
        ))
        item("not") { Promise(R.string.does_not, R.string.does_not_body) }
        item("connected") { Note(R.string.not_connected) }
    }
    asking?.let { GitHubDialog(if (it == GITHUB) R.string.source_code else R.string.help_add, it) { asking = null } }
}

/** The app itself never goes online for this; your browser does, once you say so (Q1). The address shows, for a phone with no browser. */
@Composable
private fun GitHubDialog(@StringRes title: Int, address: String, onClose: () -> Unit) {
    val context = LocalContext.current
    Question(stringResource(title), onClose, stringResource(R.string.opens_github) + "\n" + address.removePrefix("https://").substringBefore('?'), R.string.open_it, R.string.cancel) {
        onClose()
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        } catch (_: ActivityNotFoundException) {
        }
    }
}

internal enum class Licence(val title: String, @param:RawRes val text: Int) {
    APACHE("Apache License 2.0", R.raw.licence_apache), MIT("MIT License", R.raw.licence_mit), OFL("SIL Open Font License 1.1", R.raw.licence_ofl)
}

/** What's inside the app (07 section 11), by licence. */
private val LIBRARIES = listOf(
    "Kotlin, kotlinx" to Licence.APACHE, "Jetpack Compose, AndroidX" to Licence.APACHE, "Okio, Guava, JSpecify" to Licence.APACHE,
    "ktoml" to Licence.MIT, "Anek Latin, Anek Bangla" to Licence.OFL,
)

@Composable
internal fun LibrariesPage(nav: Nav) = Page(stringResource(R.string.libraries), nav) {
    card("libraries", note = R.string.libraries_note, rows = LIBRARIES.map { (name, licence) ->
        { Line(name, licence.title, onTap = { nav.open(SettingsPlace(SettingsPage.LICENCE, licence.name)) }) }
    })
}

@Composable
internal fun LicencePage(licence: Licence, nav: Nav) {
    val res = LocalResources.current
    // Its lines are cut for a wide page, so each part becomes one that fits this one
    val parts = remember(licence) { res.openRawResource(licence.text).bufferedReader().readText().split(Regex("\n\\s*\n")).map { it.trim().replace(Regex("\\s*\n\\s*"), " ") } }
    Page(licence.title, nav) {
        itemsIndexed(parts) { _, part -> Text(part, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium) }
    }
}
