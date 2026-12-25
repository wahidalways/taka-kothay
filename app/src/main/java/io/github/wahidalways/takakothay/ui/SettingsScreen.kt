package io.github.wahidalways.takakothay.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.MoneyDao
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.Theme
import io.github.wahidalways.takakothay.sms.Sender
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// design/mockups/09-settings. Later steps add the rows for what they bring: Payday and Main currency (M2, M3), Export (M4). SettingsPages.kt has the pages.

enum class SettingsPage { MAIN, ACCOUNTS, ACCOUNT, GAPS, MONTH, BANKS, CATEGORIES, RULES, DELETED, BACKUP, LOCK, PIN, REPORTS, IGNORED, IGNORED_GROUP, ABOUT, LIBRARIES, LICENCE }

/** Settings, or one of its pages. [arg] says which account, group of SMS or licence. */
@Serializable
data class SettingsPlace(val page: SettingsPage = SettingsPage.MAIN, val arg: String = "") : NavKey

@Composable
fun SettingsScreen(
    data: EntriesData, place: SettingsPlace, senders: Map<String, Sender>, db: AppDb, store: Settings, backups: Backups, nightly: Nightly, scope: CoroutineScope,
    hasSms: Boolean, onAskSms: () -> Unit, onAppInfo: () -> Unit, onNotifications: () -> Unit, nav: Nav, onReports: () -> Unit, onOpen: () -> Unit, onBank: (String, Boolean) -> Unit,
) {
    val texts = rememberTexts(data, senders)
    when (place.page) {
        SettingsPage.MAIN -> MainPage(data, texts, db, store, scope, hasSms, onAskSms, onAppInfo, onNotifications, nav)
        SettingsPage.ACCOUNTS -> AccountsPage(data, texts, db, nav)
        SettingsPage.ACCOUNT -> AccountPage(data, place.arg.toLong(), texts, db, scope, nav)
        SettingsPage.GAPS -> GapsPage(data, place.arg.toLong(), texts, db, nav)
        SettingsPage.MONTH -> MonthPage(data, texts, nav) { scope.launch { store.setMonthWay(it) } }
        SettingsPage.BANKS -> BanksPage(senders, store.banksOff.collectAsState(null).value, nav, onBank)
        SettingsPage.CATEGORIES -> CategoriesPage(data, texts, db, scope, nav)
        SettingsPage.RULES -> RulesPage(data, texts, db, scope, nav)
        SettingsPage.DELETED -> DeletedPage(data, texts, db, nav)
        SettingsPage.BACKUP -> BackupPage(backups, nightly, store, texts, scope, nav)
        SettingsPage.LOCK -> LockPage(store, scope, nav)
        SettingsPage.PIN -> PinPage(store, onOpen, nav)
        SettingsPage.REPORTS -> ReportsPage(store, scope, nav, onReports)
        SettingsPage.IGNORED -> IgnoredPage(db, nav)
        SettingsPage.IGNORED_GROUP -> IgnoredGroupPage(IgnoredKind.valueOf(place.arg), texts, db, scope, nav)
        SettingsPage.ABOUT -> AboutPage(nav)
        SettingsPage.LIBRARIES -> LibrariesPage(nav)
        SettingsPage.LICENCE -> LicencePage(Licence.valueOf(place.arg), nav)
    }
}

/** How SMS reach the app (risk 3): at once, only when it's opened, or not at all. */
private enum class Reads(@param:StringRes val small: Int, @param:StringRes val pill: Int?) {
    OK(R.string.background_ok, R.string.ok), LATE(R.string.background_late, R.string.late), OFF(R.string.background_off, null)
}

private const val WEEK = 7 * 24 * 60 * 60_000L

@Composable
private fun MainPage(
    data: EntriesData, texts: EntryTexts, db: AppDb, store: Settings, scope: CoroutineScope, hasSms: Boolean, onAskSms: () -> Unit, onAppInfo: () -> Unit, onNotifications: () -> Unit, nav: Nav,
) {
    var language by rememberSaveable { mutableStateOf(false) }
    var background by rememberSaveable { mutableStateOf(false) }
    var balancesToo by rememberSaveable { mutableStateOf(false) }
    val rules = db.read { rules() }?.count { it.listed }
    val deleted = db.deleted(data, texts)?.size
    val ignored = db.ignored()?.size
    val theme = store.theme.collectAsState(null).value
    val accent = store.accent.collectAsState(null).value
    val secrets = LocalSecrets.current
    val prove = LocalProve.current
    val reveal = LocalReveal.current
    // Anyone may hide a figure; showing it again takes you
    fun hide(secret: Secret, on: Boolean) = { scope.launch { store.setHides(secret, on) }; Unit }.let { if (on) it() else reveal(it) }
    val last = store.lastBackup.collectAsState(null).value
    val locks = store.lock.collectAsState(null).value
    val cameLate = store.cameLate.collectAsState(0).value
    val reads = if (!hasSms) Reads.OFF else if (cameLate > System.currentTimeMillis() - WEEK) Reads.LATE else Reads.OK
    val version = version()
    fun open(page: SettingsPage): () -> Unit = { nav.open(SettingsPlace(page)) }

    val offer = pinOffer(nav)
    // A balance before payday and after it tells the salary
    if (balancesToo) Question(stringResource(R.string.balances_too), { balancesToo = false; offer() }, stringResource(R.string.balances_too_body), R.string.hide_too, R.string.not_now) {
        balancesToo = false
        hide(Secret.BALANCE, true)
        offer()
    }
    Page(stringResource(R.string.settings), nav) {
        // First, and in both languages, so someone in the wrong one still finds it
        card("language", rows = listOf {
            Line(stringResource(R.string.language), stringResource(R.string.language_other), onTap = { language = true }) {
                Value(stringResource(if (lang == Lang.BN) R.string.language_bangla else R.string.language_english))
            }
        })
        card("money", R.string.money, rows = listOf(
            {
                val n = data.accounts.count { it.isOwn && it.kind != "cash" }
                Line(stringResource(R.string.accounts), pluralStringResource(R.plurals.accounts_and_cash, n, n.toLong().lakh(lang)), onTap = open(SettingsPage.ACCOUNTS))
            },
            { Line(stringResource(R.string.your_month), stringResource(data.way.title()), onTap = open(SettingsPage.MONTH)) },
            { Line(stringResource(R.string.categories), onTap = open(SettingsPage.CATEGORIES)) { Count(data.offered.size) } },
            { Line(stringResource(R.string.rules), stringResource(R.string.rules_detail), onTap = open(SettingsPage.RULES)) { Count(rules) } },
        ))
        card("safety", R.string.safety, R.string.hide_needs_pin.takeIf { secrets.isNotEmpty() && locks != null && locks.pin == null }, rows = listOf(
            { Line(stringResource(R.string.lock), stringResource(R.string.lock_detail), onTap = { prove(open(SettingsPage.LOCK)) }) { locks?.let { Value(stringResource(if (it.pin == null) R.string.off else R.string.on)) } } },
            { SwitchRow(stringResource(R.string.hide_salary), stringResource(R.string.hide_salary_detail), Secret.SALARY in secrets) { on -> hide(Secret.SALARY, on); if (on) { if (secrets.hide(Secret.BALANCE)) offer() else balancesToo = true } } },
            { SwitchRow(stringResource(R.string.hide_balances), stringResource(R.string.hide_balances_detail), Secret.BALANCE in secrets) { on -> hide(Secret.BALANCE, on); if (on) offer() } },
            { Line(stringResource(R.string.reports), stringResource(R.string.reports_who), onTap = { prove(open(SettingsPage.REPORTS)) }) },
            { Line(stringResource(R.string.backup), if (last == null) null else if (last == 0L) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, texts.at(last)), onTap = open(SettingsPage.BACKUP)) },
            { Line(stringResource(R.string.recently_deleted), onTap = open(SettingsPage.DELETED)) { Count(deleted) } },
        ))
        card("phone", R.string.this_phone, rows = listOf(
            {
                Line(stringResource(R.string.background), stringResource(reads.small), onTap = { if (hasSms) background = true else onAskSms() }) {
                    reads.pill?.let { Pill(stringResource(it), good = reads == Reads.OK) }
                }
            },
            { Line(stringResource(R.string.notifications), stringResource(R.string.notifications_detail), onTap = onNotifications) },
            {
                // The switch drops under its name when the words or the font are too big for one line (Q8)
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.theme), Modifier.padding(end = 12.dp))
                    Segments(
                        listOf(
                            // First, as it's right for most (owner, 25 Dec)
                            Theme.SYSTEM to stringResource(if (Build.VERSION.SDK_INT >= 29) R.string.theme_system else R.string.theme_battery),
                            Theme.LIGHT to stringResource(R.string.theme_light),
                            Theme.DARK to stringResource(R.string.theme_dark),
                        ),
                        theme,
                    ) { scope.launch { if (it != null) store.setTheme(it) } }
                }
            },
            { Notes(accent) { scope.launch { store.setAccent(it) } } },
            { Line(stringResource(R.string.ignored_sms), stringResource(R.string.ignored_detail), onTap = open(SettingsPage.IGNORED)) { Count(ignored) } },
        ))
        card("about", rows = listOf { Line(stringResource(R.string.about), stringResource(R.string.about_detail, version), onTap = open(SettingsPage.ABOUT)) })
        item("promise") { Promise(R.string.promise, R.string.promise_body) }
    }
    if (language) LanguageSheet { language = false }
    if (background) BackgroundSheet(cameLate.takeIf { reads == Reads.LATE }, onAppInfo) { background = false }
}

/** The app's colour, picked from small notes. */
@Composable
private fun Notes(chosen: Accent?, onChoose: (Accent) -> Unit) = Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
    val names = mapOf(
        Accent.GREEN to R.string.accent_green, Accent.BLUE to R.string.accent_blue, Accent.PURPLE to R.string.accent_purple,
        Accent.PINK to R.string.accent_pink, Accent.BROWN to R.string.accent_brown, Accent.BLACK to R.string.accent_black,
    )
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(stringResource(R.string.accent), Modifier.padding(end = 12.dp))
        if (chosen != null) Text(stringResource(names.getValue(chosen)), color = colours.ink2)
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        names.forEach { (accent, name) ->
            val label = stringResource(name)
            Box(Modifier.weight(1f).selectable(accent == chosen, role = Role.RadioButton) { onChoose(accent) }.heightIn(min = 52.dp).semantics { contentDescription = label }, Alignment.Center) {
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.fillMaxWidth().height(34.dp).clip(shape).background(accent.note()).waves().border(1.dp, colours.rule2, shape), Alignment.Center) {
                    if (accent == chosen) Glyph(R.drawable.ic_check, null, Modifier.size(20.dp), Band.ink)
                }
            }
        }
    }
}

@Composable
internal fun version(): String = LocalContext.current.let { remember { it.packageManager.getPackageInfo(it.packageName, 0).versionName.orEmpty() } }

/** Whether SMS arrive with the app closed, and what to switch on when the phone stops it (risk 3). [late] is one that didn't. */
@Composable
private fun BackgroundSheet(late: Long?, onAppInfo: () -> Unit, onClose: () -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.background))
    listOf(
        if (late == null) stringResource(R.string.background_allowed) else stringResource(R.string.background_missed, shortDay(late)),
        stringResource(R.string.background_idle),
        // One company's phones, with the same words on their pages
        stringResource(if (Build.MANUFACTURER.lowercase() in setOf("oneplus", "oppo", "realme")) R.string.background_oneplus else R.string.background_any),
    ).forEach { Text(it, Modifier.padding(top = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium) }
    FlowRow(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(8.dp, Alignment.End)) {
        QuietButton(stringResource(R.string.open_app_info)) { answer { onClose(); onAppInfo() } }
        QuietButton(stringResource(R.string.ok)) { answer(onClose) }
    }
}

/** Flow H6: Bangla, English or the phone's language, each named in itself. The open screen redraws at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(onClose: () -> Unit) = ModalBottomSheet(onClose) {
    val chosen = remember { AppCompatDelegate.getApplicationLocales().get(0)?.language }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).selectableGroup()) {
        SheetTitle(stringResource(R.string.language), Modifier.padding(bottom = 8.dp))
        listOf(null to R.string.language_phone, "bn" to R.string.language_bangla, "en" to R.string.language_english).forEach { (code, name) ->
            Row(
                Modifier.fillMaxWidth().selectable(code == chosen, role = Role.RadioButton) {
                    onClose()
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code.orEmpty()))
                }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                RadioButton(code == chosen, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
                Column {
                    Text(stringResource(name))
                    if (code == null) Text(stringResource(R.string.language_phone_detail), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

// ---------- What every page is made of ----------

/** What a page shows from the database, null until it's read. */
@Composable
internal fun <T> AppDb.read(query: MoneyDao.() -> Flow<T>): T? = remember(this) { dao().query() }.collectAsState(null).value

@Composable
internal fun Page(title: String, nav: Nav, content: LazyListScope.() -> Unit) = Column(Modifier.fillMaxSize().imePadding()) {
    TopBar(title, nav.back)
    val bar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bar + 32.dp), content = content)
}

/** `.subh`, its `.card.lc` and the `.note` under it. Each row is its own list item, so a long card stays quick. */
internal fun LazyListScope.card(key: String, @StringRes title: Int? = null, @StringRes note: Int? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    item(key) { Label(title) }
    itemsIndexed(rows, key = { i, _ -> "$key $i" }) { i, row -> CardRow(i == 0, i == rows.lastIndex, row) }
    if (note != null) item("$key note") { Note(note) }
}

/** Without [title], the room between two cards. */
@Composable
internal fun Label(@StringRes title: Int?) {
    if (title == null) Text("", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    else Text(stringResource(title), Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp).semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)
}

@Composable
internal fun Note(@StringRes text: Int, modifier: Modifier = Modifier) =
    Text(stringResource(text), modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)

/** `.sr`: a row that opens something with [onTap], and what it is now at its [end], which large text puts under it (Q8). */
@Composable
internal fun Line(title: String, small: String? = null, dot: Color? = null, onTap: (() -> Unit)? = null, end: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().then(if (onTap == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(role = Role.Button, onClick = onTap))
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val large = largeText
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) Dot(dot)
            Text(title)
        }
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        if (large) end()
    }
    if (!large) end()
    if (onTap != null) Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
}

/** What stands beside a row's words goes under them (Q8). */
internal val largeText: Boolean @Composable get() = LocalDensity.current.fontScale > 1.4f

@Composable
internal fun Value(text: String, dot: Color? = null) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (dot != null) Dot(dot)
    Text(text, color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
}

/** How many there are, once it's known. */
@Composable
internal fun Count(n: Int?) { if (n != null) Value(n.toLong().lakh(lang)) }

/** `.pill`, green while all is well. */
@Composable
private fun Pill(text: String, good: Boolean) = Row(
    Modifier.background(if (good) colours.accCtr else colours.raised, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
) {
    val tint = if (good) colours.onAccCtr else colours.ink
    if (good) Glyph(R.drawable.ic_check, null, Modifier.size(14.dp), tint)
    Text(text, color = tint, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
}

/** `.promise` */
@Composable
internal fun Promise(@StringRes title: Int, @StringRes body: Int) = Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 28.dp), Arrangement.spacedBy(4.dp)) {
    Text(stringResource(title), Modifier.semantics { heading() }, fontWeight = FontWeight.Medium)
    Text(stringResource(body), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
}
