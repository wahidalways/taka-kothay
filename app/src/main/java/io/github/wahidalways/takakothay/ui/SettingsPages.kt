package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Category
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.RecentlyDeleted
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.data.AccountLine
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CashHeld
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.KEEP_IGNORED
import io.github.wahidalways.takakothay.data.RuleLine
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.SmsRow
import io.github.wahidalways.takakothay.data.accountLines
import io.github.wahidalways.takakothay.data.cashHeld
import io.github.wahidalways.takakothay.data.earlierToTag
import io.github.wahidalways.takakothay.data.maybeSalary
import io.github.wahidalways.takakothay.data.setDeleted
import io.github.wahidalways.takakothay.data.setOwn
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// The pages behind Settings' rows (design/mockups/settings-light-note), in the order they're listed there. AboutPages.kt has the last ones.

// ---------- Accounts ----------

/** The mobile wallets among the senders it reads. The kind doesn't say: a bank whose SMS has no account number is a wallet too. */
private val MOBILE = setOf("bkash", "nagad", "rocket", "upay")

@Composable
internal fun AccountsPage(data: EntriesData, texts: EntryTexts, senders: Map<String, Sender>, db: AppDb, store: Settings, nav: Nav) {
    val title = stringResource(R.string.accounts)
    var asking by rememberSaveable { mutableStateOf(false) }
    val off = store.banksOff.collectAsState(null).value
    val (lines, cash) = produceState<Pair<List<AccountLine>, CashHeld>?>(null, data) { value = db.accountLines() to db.cashHeld() }.value ?: return Page(title, nav) {}
    val away = LocalAway.current
    val hidden = lines.count { it.account.id in away.all }
    val (own, others) = lines.filter { it.account.id !in away.ids }.partition { it.account.isOwn }
    fun row(line: AccountLine): @Composable () -> Unit = {
        Line(
            texts.account(line.account.id), onTap = { nav.open(SettingsPlace(SettingsPage.ACCOUNT, line.account.id.toString())) },
            icon = if (line.account.senderId in MOBILE) R.drawable.ic_phone else R.drawable.ic_wallet,
        ) { if (line.account.isOwn) line.balance?.let { MoneyText(it.now, secret = Secret.BALANCE) } }
    }
    AccountsAway { show ->
        Page(title, nav) {
            if (show != null) card("away", rows = listOf { AllAccounts(show) }) else {
                card("own", R.string.accounts_yours, R.string.accounts_yours_note, rows = own.map(::row) + {
                    Line(stringResource(if (data.own) R.string.own_count_title else R.string.cash_wallet), if (cash.minor < 0) stringResource(R.string.cash_count_now) else null, onTap = { nav.open(CountPlace) }, icon = R.drawable.ic_cash) { if (cash.started) MoneyText(Money(cash.minor.coerceAtLeast(0)), secret = Secret.BALANCE) else Value(stringResource(R.string.cash_uncounted)) }
                })
                card("others", R.string.accounts_others, R.string.accounts_none, rows = others.map(::row))
                if (hidden > 0) card("hidden", rows = listOf { AwayLine(hidden) })
            }
            card("banks", R.string.banks_head, rows = listOf(
                { Line(stringResource(R.string.banks_reads), onTap = { nav.open(SettingsPlace(SettingsPage.BANKS)) }, icon = R.drawable.ic_shop) { if (off != null) Value(stringResource(R.string.n_on, senders.keys.count { it !in off }.toLong().lakh(lang))) } },
                { Line(stringResource(R.string.bank_add), onTap = { asking = true }, icon = R.drawable.ic_plus) },
            ))
        }
    }
    if (asking) GitHubDialog(R.string.bank_add, NEW_BANK, R.string.bank_missing_detail) { asking = false }
}

/** The accounts you hide, as one row of a list. */
@Composable
private fun AwayLine(n: Int) = awayRow(n).let { (name, act) -> Line(name, onTap = act, icon = R.drawable.ic_hide) }

@Composable
internal fun AccountPage(data: EntriesData, id: Long, texts: EntryTexts, db: AppDb, store: Settings, scope: CoroutineScope, nav: Nav) {
    val title = texts.account(id)
    val away = LocalAway.current
    // Back in the app, it's hidden again
    if (id in away.ids) return Page(title, nav) { card("hidden", rows = listOf { AwayLine(1) }) }
    val line = produceState<AccountLine?>(null, data) { value = db.accountLines().firstOrNull { it.account.id == id } }.value ?: return Page(title, nav) {}
    var asking by rememberSaveable { mutableStateOf<Long?>(null) }
    val cards = data.checks.cards.filter { it.accountId == id }
    val gaps = data.checks.gaps.filter { it.accountId == id }
    val gone = stringResource(R.string.account_hidden_done)
    Page(title, nav) {
        val balance = line.balance
        if (balance != null) part("balance") {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
                Text(stringResource(R.string.balance), color = colours.ink2)
                MoneyFigure(balance.now, Modifier.padding(top = 8.dp, bottom = 4.dp), size = 40.sp, secret = Secret.BALANCE)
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
            {
                SwitchRow(stringResource(R.string.yours), null, own, icon = R.drawable.ic_wallet, info = stringResource(R.string.yours_detail)) { on ->
                    scope.launch { db.setOwn(db.dao().ownAccountIds().toSet().let { if (on) it + id else it - id }) }
                }
            },
            {
                SwitchRow(stringResource(R.string.hide_account), null, id in away.all, icon = R.drawable.ic_hide, info = stringResource(R.string.hide_account_detail)) { on ->
                    if (!on) scope.launch { store.hideAccount(id, false) } else {
                        nav.undoable(gone, { store.hideAccount(id, true) }) { store.hideAccount(id, false) }
                        away.show(false)
                        nav.back()
                    }
                }
            },
            // Entries leaves out the ones that aren't yours
            if (own) ({ Line(stringResource(R.string.its_entries), onTap = { nav.entries(EntriesView(filter = Filter(accounts = setOf(id)))) }, icon = R.drawable.ic_entries) { Count(line.sms) } }) else null,
            if (gaps.isEmpty()) null else ({
                val (left, came) = gaps.map { it.moved.minor }.partition { it < 0 }
                val sums = listOfNotNull(R.string.gaps_left.takeIf { left.isNotEmpty() }?.let { stringResource(it, Money(-left.sum()).text(lang)) }, R.string.gaps_came.takeIf { came.isNotEmpty() }?.let { stringResource(it, Money(came.sum()).text(lang)) })
                Line(stringResource(R.string.gaps), sums.joinToString(", ").let { if (LocalSecrets.current.hide(Secret.BALANCE)) it.withoutMoney() else it }, onTap = { nav.open(SettingsPlace(SettingsPage.GAPS, id.toString())) }, icon = R.drawable.ic_search) { Count(gaps.size) }
            }),
        ))
        card("cards", R.string.cards, R.string.cards_note, rows = cards.map { c -> { Line(texts.tail(c.tail), onTap = { asking = c.id }, icon = R.drawable.ic_cash) } })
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
        item("search") { SearchLine(query, R.string.banks_search) { query = it } }
        // They came with the app, so they're turned off, not deleted (R13's rule for categories too)
        card("now", R.string.banks_now, R.string.banks_off_note, rows = reads.filter { it.second.matches(query) }.map { (id, b) ->
            { SwitchRow(b.name(lang), if (senders.getValue(id).trial) stringResource(R.string.bank_trial) else b.note(lang), id !in off) { onBank(id, it) } }
        })
        if (query.isBlank()) part("others") { Head(stringResource(R.string.banks_not_yet)); PageNote(R.string.banks_note) }
        BANKS.forEach { (kind, banks) -> card("kind $kind", kind, rows = banks.filter { it.en !in names && it.matches(query) }.map { b -> { Line(b.name(lang), b.note(lang)) } }) }
        card("missing", rows = listOf { Line(stringResource(R.string.bank_missing), onTap = { asking = true }, icon = R.drawable.ic_plus) })
    }
    if (asking) GitHubDialog(R.string.bank_add, NEW_BANK, R.string.bank_missing_detail) { asking = false }
}

/** What you search a list by, as its first row. [info] is about the list. */
@Composable
private fun SearchLine(query: String, @StringRes hint: Int, @StringRes info: Int? = null, onChange: (String) -> Unit) = Well(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
    Glyph(R.drawable.ic_search, null, Modifier.size(20.dp), colours.ink3)
    Typing(query, stringResource(hint), onChange, search = true)
    if (info != null) Info(stringResource(info))
}

// ---------- Categories (R13) ----------

/** Categories, and which shop or person goes in which, as two sides of one page (owner, 25 Dec). */
@Composable
internal fun CategoriesPage(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    var shops by rememberSaveable { mutableStateOf(false) }
    val kept = rememberSaveableStateHolder()
    val sides = @Composable {
        Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
            Segments(listOf(false to stringResource(R.string.categories), true to stringResource(R.string.shops_people)), shops, full = true, solid = true) { shops = it }
        }
    }
    kept.SaveableStateProvider(shops) { if (shops) Shops(data, texts, db, scope, nav, sides) else Categories(data, texts, db, scope, nav, sides) }
}

@Composable
private fun Categories(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav, sides: @Composable () -> Unit) {
    // The one whose sheet is open, or 0 for a new one
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    Page(stringResource(R.string.categories_shops), nav, foot = { MainButton(stringResource(R.string.add_category), Modifier.fillMaxWidth()) { editing = 0 } }) {
        // A built-in one is found by its English name too, whichever language you type
        val found = { c: CategoryRow -> listOf(texts.category(c), c.builtInKey.orEmpty()).any { it.contains(query.trim(), ignoreCase = true) } }
        val (on, off) = data.offered.filter(found) to data.categories.filter { it.deletedAt == null && it.offAt != null && found(it) }
        fun rows(list: List<CategoryRow>): List<@Composable () -> Unit> = list.map { c ->
            { Line(texts.category(c), onTap = if (c.builtInKey == "other") null else ({ editing = c.id }), icon = iconOf(c.builtInKey)) }
        }
        part("sides", sides)
        item("search") { SearchLine(query, R.string.search) { query = it } }
        if (on.isEmpty() && off.isEmpty()) item("none") { PageNote(R.string.found_nothing) }
        rows("categories", rows(on))
        card("off", R.string.turned_off, rows = rows(off))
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
private fun Shops(data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav, sides: @Composable () -> Unit) {
    val title = stringResource(R.string.categories_shops)
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    // The category just picked for it, while it asks about the earlier ones
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    val rules = db.read { rules() }?.filter { it.listed } ?: return Page(title, nav) { part("sides", sides) }
    // Not while its category is turned off: then it asks each time, until that's on again
    val off = data.categories.filter { it.offAt != null }.map { it.id }
    fun category(r: RuleLine) = r.categoryId?.takeIf { r.deletedAt == null && it !in off }
    Page(title, nav) {
        part("sides", sides)
        if (rules.isEmpty()) item("none") { PageNote(R.string.rules_none) } else {
            item("search") { SearchLine(query, R.string.search, R.string.rules_note) { query = it } }
            val found = rules.filter { r -> listOf(r.who, r.key, category(r)?.let(texts::category).orEmpty()).any { it.contains(query.trim(), ignoreCase = true) } }
            if (found.isEmpty()) item("nothing") { PageNote(R.string.found_nothing) }
            rows("rules", found.map { r ->
                {
                    val at = category(r)
                    // A named number says which one it is
                    Line(r.who, r.key.takeIf { r.named }, onTap = { open = r.receiverId; chosen = null }, icon = iconOf(data.categories.firstOrNull { it.id == at }?.builtInKey)) {
                        Value(if (at == null) stringResource(R.string.asks_each_time) else texts.category(at))
                    }
                }
            })
        }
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

/** One thing in Recently deleted. [after] is what Recover does, when that isn't plain, and [again] undoes it, with its days as they were. */
internal class Deleted(
    val key: String, @param:DrawableRes val icon: Int, val title: String, val at: Long, val after: String? = null, val amount: Money? = null, val plus: Boolean = false, val secret: Secret? = null,
    val restore: suspend () -> Unit, val again: suspend () -> Unit, val remove: suspend () -> Unit,
) {
    /** Past its day until the midnight job takes it (M1.15). */
    fun left(today: LocalDate): Long = RecentlyDeleted.daysLeft(Instant.ofEpochMilli(at), today).coerceAtLeast(0)
}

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
        fun icon(category: Long?) = data.categories.firstOrNull { it.id == category }?.let { iconOf(it.builtInKey) }
        val ofEntries = entries.map { e ->
            Deleted(
                "entry ${e.id}", icon(e.categoryId) ?: if (e.direction == Direction.IN) R.drawable.ic_in else R.drawable.ic_out, texts.title(e), e.deletedAt ?: 0, null, Money(e.amountMinor, e.currency), e.countAs == CountAs.IN,
                texts.secret(e), { db.setDeleted(e.id, null) }, { db.setDeleted(e.id, e.deletedAt) }, { dao.removeEntry(e.id) },
            )
        }
        val ofCategories = data.categories.filter { it.deletedAt != null }.map { c ->
            Deleted(
                "category ${c.id}", R.drawable.ic_tag, res.getString(R.string.deleted_category, texts.category(c)), c.deletedAt ?: 0, res.getString(R.string.restore_category),
                restore = { dao.setCategoryDeleted(c.id, null) }, again = { dao.setCategoryDeleted(c.id, c.deletedAt) }, remove = { dao.removeCategory(c.id) },
            )
        }
        val ofRules = rules.filter { it.deletedAt != null }.map { r ->
            Deleted(
                "rule ${r.receiverId}", icon(r.categoryId) ?: R.drawable.ic_tag, res.getString(R.string.deleted_rule, r.who), r.deletedAt ?: 0, res.getString(R.string.restore_rule, r.categoryId?.let(texts::category).orEmpty()),
                restore = { dao.setRuleDeleted(r.receiverId, null) }, again = { dao.setRuleDeleted(r.receiverId, r.deletedAt) }, remove = { dao.removeRule(r.receiverId) },
            )
        }
        val ofBills = bills.filter { it.deletedAt != null }.map { b ->
            Deleted(
                "bill ${b.id}", R.drawable.ic_cat_bills, res.getString(R.string.deleted_bill, b.name), b.deletedAt ?: 0, res.getString(R.string.restore_bill), Money(b.amountMinor, b.currency),
                restore = { dao.setBillDeleted(b.id, null) }, again = { dao.setBillDeleted(b.id, b.deletedAt) }, remove = { dao.removeBill(b.id) },
            )
        }
        (ofEntries + ofCategories + ofRules + ofBills).sortedByDescending { it.at }
    }
}

/** So few days that it's in red, on top. */
private const val SOON = 7L

/** What's gone soonest on top. Recover or delete one, some or all of them, as in a phone's gallery (owner, 25 Dec). */
@Composable
internal fun DeletedPage(data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) {
    val title = stringResource(R.string.recently_deleted)
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Null while nothing is being selected
    var picked by rememberSaveable { mutableStateOf<Set<String>?>(null) }
    // What "Delete for good?" is about
    var sure by rememberSaveable { mutableStateOf<Set<String>?>(null) }
    val today = Instant.now().dhakaDate()
    val all = db.deleted(data, texts)?.sortedBy { it.at } ?: return Page(title, nav) {}
    val ticked = picked?.let { p -> all.filter { it.key in p } }
    // Recovered or gone, there may be nothing left to select
    LaunchedEffect(all.isEmpty()) { if (all.isEmpty()) picked = null }
    BackHandler(picked != null) { picked = null }

    val (gone, back) = stringResource(R.string.deleted_good) to pluralStringResource(R.plurals.recovered, (ticked ?: all).size, (ticked ?: all).size.toLong().lakh(lang))
    val one = pluralStringResource(R.plurals.recovered, 1, 1L.lakh(lang))
    fun recover(what: List<Deleted>, done: String) = nav.undoable(done, { what.forEach { it.restore() } }) { what.forEach { it.again() } }
    if (all.isEmpty()) return Page(title, nav) { item("none") { NothingDeleted() } }
    Page(
        title, nav, after = { NoteLink(stringResource(R.string.select_entry)) { picked = emptySet() } },
        bar = if (ticked == null) null else ({
            NoteRow({}) {
                IconButton({ picked = null }) { Glyph(R.drawable.ic_close, stringResource(R.string.select_stop), Modifier.size(24.dp), Band.ink) }
                Text(stringResource(R.string.n_selected, ticked.size.toLong().lakh(lang)), Modifier.weight(1f).semantics { heading(); liveRegion = LiveRegionMode.Polite }, Band.ink, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                NoteLink(stringResource(R.string.select_all)) { picked = if (ticked.size == all.size) emptySet() else all.map { it.key }.toSet() }
            }
        }),
        foot = if (ticked?.isEmpty() == true) null else ({
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DangerButton(stringResource(if (ticked == null) R.string.delete_all else R.string.delete), Modifier.weight(1f)) { sure = (ticked ?: all).map { it.key }.toSet() }
                MainButton(stringResource(if (ticked == null) R.string.recover_all else R.string.recover), Modifier.weight(1f)) { recover(ticked ?: all, back); picked = null }
            }
        }),
    ) {
        if (ticked == null) part("kept") {
            Row(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp)) {
                Glyph(R.drawable.ic_plan, null, Modifier.size(22.dp), colours.accText)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.kept_60), fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.kept_60_small), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        val (soon, later) = all.partition { it.left(today) <= SOON }
        fun rows(list: List<Deleted>): List<@Composable () -> Unit> = list.map { d ->
            { DeletedRow(d, today, ticked?.contains(d), onHold = { picked = picked.orEmpty() + d.key }) { picked?.let { p -> picked = if (d.key in p) p - d.key else p + d.key } ?: run { open = d.key } } }
        }
        card("soon", R.string.going_soon, rows = rows(soon))
        card("later", if (soon.isEmpty()) R.string.deleted_things else R.string.later_on, rows = rows(later))
    }

    all.firstOrNull { it.key == open }?.let { d ->
        Sheet({ open = null }) { answer ->
            val left = d.left(today)
            SheetTitle(d.title)
            if (d.amount != null) VeilText(d.secret, Modifier.padding(top = 4.dp), colours.ink2) { it.of((if (d.plus) "+" else "") + d.amount.exact(lang)) }
            Text(stringResource(R.string.deleted_on, Instant.ofEpochMilli(d.at).dhakaDate().dayMonth(lang)), Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (left == 0L) stringResource(R.string.gone_tonight) else pluralStringResource(R.plurals.gone_on, left.toInt(), RecentlyDeleted.removeOn(Instant.ofEpochMilli(d.at)).dayMonth(lang), left.lakh(lang)),
                color = if (left <= SOON) colours.danger else colours.ink2, style = MaterialTheme.typography.bodyMedium,
            )
            if (d.after != null) Text(d.after, Modifier.padding(top = 8.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
                DangerButton(stringResource(R.string.delete_now), Modifier.weight(1f)) { answer { open = null; sure = setOf(d.key) } }
                MainButton(stringResource(R.string.recover), Modifier.weight(1f)) { answer { open = null; recover(listOf(d), one) } }
            }
        }
    }
    sure?.let { keys ->
        val what = all.filter { it.key in keys }
        if (what.isEmpty()) return@let
        Sheet({ sure = null }) { answer ->
            SheetTitle(pluralStringResource(R.plurals.delete_n_ask, what.size, what.size.toLong().lakh(lang)))
            Text(stringResource(R.string.delete_good_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
                SecondButton(stringResource(R.string.cancel), Modifier.weight(1f)) { answer { sure = null } }
                DangerButton(stringResource(R.string.delete), Modifier.weight(1f), solid = true) { answer { sure = null; picked = null; nav.undoable(gone, { what.forEach { it.remove() } }, null) } }
            }
        }
    }
}

/** What it was, and how many days it has left. [ticked] is null while nothing is being selected. */
@Composable
private fun DeletedRow(d: Deleted, today: LocalDate, ticked: Boolean?, onHold: () -> Unit, onTap: () -> Unit) {
    val left = d.left(today)
    val large = largeText
    val days = @Composable {
        Text(
            if (left == 0L) stringResource(R.string.last_day) else pluralStringResource(R.plurals.days_left, left.toInt(), left.lakh(lang)),
            color = if (left <= SOON) colours.danger else colours.ink2, fontWeight = if (left <= SOON) FontWeight.Medium else null, style = MaterialTheme.typography.bodyMedium,
        )
    }
    Row(
        Modifier.fillMaxWidth().then(if (ticked != null) Modifier.toggleable(ticked, role = Role.Checkbox) { onTap() } else Modifier.combinedClickable(onLongClickLabel = stringResource(R.string.select_entry), onLongClick = onHold, onClick = onTap))
            .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        if (ticked == null) Glyph(d.icon, null, Modifier.size(22.dp), colours.accText)
        else Checkbox(ticked, null, Modifier.size(22.dp), colors = CheckboxDefaults.colors(checkedColor = colours.acc, uncheckedColor = colours.ink3, checkmarkColor = colours.onAcc))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(d.title)
            // Its sheet shows a hidden one: a tap here opens that
            if (d.amount != null) Text((if (d.plus) "+" else "").plus(d.amount.text(lang)).let { if (LocalSecrets.current.hide(d.secret)) it.dotted() else it }, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
            if (large) days()
        }
        if (!large) days()
    }
}

@Composable
private fun NothingDeleted() = Column(Modifier.fillMaxWidth().padding(start = 40.dp, end = 40.dp, top = 120.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    Glyph(R.drawable.ic_trash, null, Modifier.padding(bottom = 8.dp).size(40.dp), colours.accText)
    Text(stringResource(R.string.nothing_here), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.deleted_none), color = colours.ink2, textAlign = TextAlign.Center)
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
        if (kinds.isEmpty()) item("none") { PageNote(R.string.ignored_none) }
        else card("kinds", R.string.last_30_days, R.string.ignored_help, rows = IgnoredKind.entries.filter { it in kinds }.map { k ->
            { Line(stringResource(k.title), onTap = { nav.open(SettingsPlace(SettingsPage.IGNORED_GROUP, k.name)) }) { Count(kinds[k]) } }
        })
    }
}

@Composable
internal fun IgnoredGroupPage(kind: IgnoredKind, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) {
    val title = stringResource(kind.title)
    val all = db.ignored()?.filter { IgnoredKind.of(it) == kind } ?: return Page(title, nav) {}
    Page(title, nav) {
        part("title") { Head(stringResource(R.string.last_30_days), if (kind == IgnoredKind.CODE) stringResource(R.string.ignored_codes_note) else null) }
        itemsIndexed(all, key = { _, sms -> sms.id }) { _, sms ->
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 20.dp)) {
                if (kind == IgnoredKind.FAKE) SmsBubble(sms.sender, texts.at(sms.sentAt), sms.body) else SmsBubble(sms, texts)
                // To Needs a look, where Make an entry takes over. A fake is nobody's money
                if (kind != IgnoredKind.FAKE) SecondButton(stringResource(R.string.money_sms), Modifier.padding(top = 12.dp)) {
                    scope.launch { db.dao().moveSms(sms.id, "unread", "", System.currentTimeMillis()) }
                    nav.open(LookPlace(Look.Sms.key(sms.id), Instant.ofEpochMilli(sms.sentAt).dhakaDate().toString()))
                }
            }
        }
    }
}
