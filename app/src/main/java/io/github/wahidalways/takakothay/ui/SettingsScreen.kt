package io.github.wahidalways.takakothay.ui

import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dayMonth
import io.github.wahidalways.takakothay.core.EVENING
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Backups
import io.github.wahidalways.takakothay.data.MoneyDao
import io.github.wahidalways.takakothay.data.Nightly
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.data.Theme
import io.github.wahidalways.takakothay.reading.Alerts
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.updates.Updates
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

// design/mockups/settings-light-note. Later steps add the rows for what they bring: Main currency (M3), Export (M4). SettingsPages.kt and AboutPages.kt have the pages.

enum class SettingsPage { MAIN, ACCOUNTS, ACCOUNT, GAPS, MONTH, BANKS, CATEGORIES, DELETED, BACKUP, LOCK, PIN, REPORTS, LOOK, SMS, IGNORED, IGNORED_GROUP, HOW, JOB, ABOUT, WHATS_NEW, PRIVACY, LIBRARIES, LICENCE }

/** Settings, or one of its pages. [arg] says which account, group of SMS, job or licence. */
@Serializable
data class SettingsPlace(val page: SettingsPage = SettingsPage.MAIN, val arg: String = "") : NavKey

@Composable
fun SettingsScreen(
    data: EntriesData, place: SettingsPlace, senders: Map<String, Sender>, db: AppDb, store: Settings, backups: Backups, nightly: Nightly, updates: Updates, alerts: Alerts, scope: CoroutineScope,
    hasSms: Boolean, onAskSms: () -> Unit, onAppInfo: () -> Unit, nav: Nav, onLimit: SaveLimit, onReports: () -> Unit, onOpen: () -> Unit, onTime: (LocalTime) -> Unit, onBank: (String, Boolean) -> Unit,
) {
    val texts = rememberTexts(data, senders)
    when (place.page) {
        SettingsPage.MAIN -> MainPage(data, texts, db, store, updates, hasSms, onAskSms, nav)
        SettingsPage.ACCOUNTS -> AccountsPage(data, texts, senders, db, store, nav)
        SettingsPage.ACCOUNT -> AccountPage(data, place.arg.toLong(), texts, db, scope, nav)
        SettingsPage.GAPS -> GapsPage(data, place.arg.toLong(), texts, db, nav)
        SettingsPage.MONTH -> MonthPage(data, texts, nav, { minor, day -> scope.launch { store.setSaidPay(minor, day) } }) { scope.launch { store.setMonthWay(it) } }
        SettingsPage.BANKS -> BanksPage(senders, store.banksOff.collectAsState(null).value, nav, onBank)
        SettingsPage.CATEGORIES -> CategoriesPage(data, texts, db, scope, nav)
        SettingsPage.DELETED -> DeletedPage(data, texts, db, nav)
        SettingsPage.BACKUP -> BackupPage(data, backups, nightly, store, texts, scope, nav)
        SettingsPage.LOCK -> LockPage(data, texts, store, scope, nav)
        SettingsPage.PIN -> PinPage(store, onOpen, nav)
        SettingsPage.REPORTS -> ReportsPage(store, scope, nav, onReports)
        SettingsPage.LOOK -> LookPage(store, scope, nav)
        SettingsPage.SMS -> SmsPage(texts, db, store, alerts, hasSms, onAskSms, onAppInfo, nav, onTime)
        SettingsPage.IGNORED -> IgnoredPage(db, nav)
        SettingsPage.IGNORED_GROUP -> IgnoredGroupPage(IgnoredKind.valueOf(place.arg), texts, db, scope, nav)
        SettingsPage.HOW -> HowPage(hasSms, nav)
        SettingsPage.JOB -> JobPage(Job.valueOf(place.arg), data, texts, db, scope, nav)
        SettingsPage.ABOUT -> AboutPage(store, updates, scope, nav)
        SettingsPage.WHATS_NEW -> WhatsNewPage(data, texts, db, store, nav, onLimit, onReports)
        SettingsPage.PRIVACY -> PrivacyPage(store, scope, nav)
        SettingsPage.LIBRARIES -> LibrariesPage(nav)
        SettingsPage.LICENCE -> LicencePage(Licence.valueOf(place.arg), nav)
    }
}

/** How SMS reach the app (risk 3): at once, only when it's opened, or not at all. */
private enum class Reads(@param:StringRes val title: Int) { OK(R.string.reads_ok), LATE(R.string.reads_late), OFF(R.string.reads_off) }

private const val WEEK = 7 * 24 * 60 * 60_000L

private fun reads(hasSms: Boolean, cameLate: Long) = if (!hasSms) Reads.OFF else if (cameLate > System.currentTimeMillis() - WEEK) Reads.LATE else Reads.OK

/** All of it on one screen: the most used first, and on top only what needs you (owner, 25 Dec). */
@Composable
private fun MainPage(data: EntriesData, texts: EntryTexts, db: AppDb, store: Settings, updates: Updates, hasSms: Boolean, onAskSms: () -> Unit, nav: Nav) {
    var language by rememberSaveable { mutableStateOf(false) }
    val deleted = db.deleted(data, texts)?.size
    val accent = store.accent.collectAsState(null).value
    val theme = store.theme.collectAsState(null).value
    val prove = LocalProve.current
    val hiding = LocalSecrets.current.isNotEmpty()
    val last = store.lastBackup.collectAsState(null).value
    val locks = store.lock.collectAsState(null).value
    val reads = reads(hasSms, store.cameLate.collectAsState(null).value ?: return)
    // Then SMS being off is what you chose
    val own = store.ownWay.collectAsState(null).value ?: return
    val ready = updates.ready(store.newest.collectAsState(null).value)
    val version = version()
    fun open(page: SettingsPage): () -> Unit = { nav.open(SettingsPlace(page)) }
    val openLock = { prove(open(SettingsPage.LOCK)) }

    // What needs you comes first, so the list waits for it, or it would open scrolled past it
    if (last == null || locks == null) return Page(stringResource(R.string.settings), nav) {}
    Page(stringResource(R.string.settings), nav) {
        card("needs", R.string.needs_you, rows = listOfNotNull(
            if (reads == Reads.OFF && !own) ({ Line(stringResource(R.string.reads_allow), onTap = onAskSms, icon = R.drawable.ic_message, tint = colours.short) }) else null,
            if (reads == Reads.LATE) ({ Line(stringResource(R.string.background_late), onTap = open(SettingsPage.SMS), icon = R.drawable.ic_message, tint = colours.short) }) else null,
            if (hiding && locks.pin == null) ({ Line(stringResource(R.string.needs_pin), onTap = openLock, icon = R.drawable.ic_lock, tint = colours.short) }) else null,
            if (last == 0L) ({ Line(stringResource(R.string.backup_never), onTap = open(SettingsPage.BACKUP), icon = R.drawable.ic_folder, tint = colours.short) }) else null,
        ))
        card("money", R.string.money, rows = listOf(
            { Line(stringResource(R.string.accounts), onTap = open(SettingsPage.ACCOUNTS), icon = R.drawable.ic_wallet) { Count(data.accounts.count { it.isOwn }) } },
            { Line(stringResource(R.string.your_month), onTap = open(SettingsPage.MONTH), icon = R.drawable.ic_plan) },
            { Line(stringResource(R.string.categories_shops), onTap = open(SettingsPage.CATEGORIES), icon = R.drawable.ic_tag) },
            { Line(stringResource(R.string.recently_deleted), onTap = open(SettingsPage.DELETED), icon = R.drawable.ic_trash) { Count(deleted) } },
        ))
        card("safety", R.string.safety, rows = listOf(
            { Line(stringResource(R.string.lock), onTap = openLock, icon = R.drawable.ic_lock) { Value(stringResource(if (locks.pin == null) R.string.off else R.string.pin_on)) } },
            { Line(stringResource(R.string.backup), onTap = open(SettingsPage.BACKUP), icon = R.drawable.ic_folder) { Value(backedUp(last, texts)) } },
        ))
        card("app", R.string.the_app, rows = listOf(
            { Line(stringResource(R.string.theme), onTap = open(SettingsPage.LOOK), icon = R.drawable.ic_sun) { if (accent != null && theme != null) Value(stringResource(accent.short()) + ", " + stringResource(theme.short())) } },
            // In both languages, so someone in the wrong one still finds it
            { Line(stringResource(R.string.language) + ", " + stringResource(R.string.language_other), onTap = { language = true }, icon = R.drawable.ic_language) { Value(stringResource(if (lang == Lang.BN) R.string.language_bangla else R.string.language_english)) } },
            { Line(stringResource(R.string.sms_and_notices), onTap = open(SettingsPage.SMS), icon = R.drawable.ic_message) { Value(stringResource(reads.title)) } },
            { Line(stringResource(R.string.how), onTap = open(SettingsPage.HOW), icon = R.drawable.ic_book) },
            { Line(stringResource(R.string.about), onTap = open(SettingsPage.ABOUT), icon = R.drawable.ic_info) { Value(if (ready != null) stringResource(R.string.is_ready, ready) else version) } },
        ))
    }
    if (language) LanguageSheet { language = false }
}

/** "Today", "Yesterday" or its date. */
@Composable
private fun backedUp(at: Long, texts: EntryTexts): String {
    val (day, today) = Instant.ofEpochMilli(at).dhakaDate() to Instant.now().dhakaDate()
    return if (at == 0L) stringResource(R.string.never) else if (day == today) stringResource(R.string.today) else if (day == today.minusDays(1)) stringResource(R.string.yesterday) else texts.day(day, today)
}

@StringRes
private fun Accent.short(): Int = when (this) {
    Accent.GREEN -> R.string.green
    Accent.BLUE -> R.string.blue
    Accent.PURPLE -> R.string.purple
    Accent.PINK -> R.string.pink
    Accent.BROWN -> R.string.brown
    Accent.BLACK -> R.string.accent_black
}

@StringRes
private fun Theme.short(): Int = when (this) {
    Theme.SYSTEM -> if (Build.VERSION.SDK_INT >= 29) R.string.theme_system else R.string.theme_battery
    Theme.LIGHT -> R.string.theme_light
    Theme.DARK -> R.string.theme_dark
}

@Composable
internal fun version(): String = LocalContext.current.let { remember { it.packageManager.getPackageInfo(it.packageName, 0).versionName.orEmpty() } }.digits()

/** A version's or a year's digits, as the app's language writes them. */
@Composable
internal fun String.digits(): String = if (lang == Lang.BN) toBanglaDigits() else this

// ---------- Look ----------

/** Your colour on a note first, so you see what you choose. */
@Composable
private fun LookPage(store: Settings, scope: CoroutineScope, nav: Nav) {
    val theme = store.theme.collectAsState(null).value
    val accent = store.accent.collectAsState(null).value
    val black = store.pureBlack.collectAsState(null).value ?: return
    val full = store.fullScreen.collectAsState(null).value ?: return
    Page(stringResource(R.string.theme), nav) {
        item("note") {
            NoteCard {
                Text(stringResource(R.string.pocket_left), color = Band.ink)
                // Only a sample, so it shows while your own money is hidden
                MoneyFigure(Money(630_000), Modifier.padding(top = 4.dp), colour = Band.ink, unit = Band.ink2, size = 48.sp, typed = true)
            }
        }
        item("colour") { Notes(accent) { scope.launch { store.setAccent(it) } } }
        item("icon") { AppIcons() }
        part("theme") {
            Head(stringResource(R.string.light_or_dark))
            Box(Modifier.padding(horizontal = 24.dp)) {
                Segments(
                    // System first, as it's right for most (owner, 25 Dec)
                    listOf(Theme.SYSTEM, Theme.LIGHT, Theme.DARK).map { it to stringResource(it.short()) },
                    theme, full = true, solid = true,
                ) { scope.launch { if (it != null) store.setTheme(it) } }
            }
            Spacer(Modifier.height(8.dp))
        }
        rows("more", listOf(
            { SwitchRow(stringResource(R.string.pure_black), stringResource(R.string.pure_black_small), black) { scope.launch { store.setPureBlack(it) } } },
            { SwitchRow(stringResource(R.string.whole_screen), stringResource(R.string.whole_screen_small), full) { scope.launch { store.setFullScreen(it) } } },
        ))
    }
}

/** A small note in your colour, with something on it. */
@Composable
internal fun NoteCard(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Band.back).waves()) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp), content = content)
    SmallPrint()
}

/** The app's colour, picked from small notes. */
@Composable
private fun Notes(chosen: Accent?, onChoose: (Accent) -> Unit) = Column(Modifier.padding(bottom = 12.dp)) {
    val names = mapOf(
        Accent.GREEN to R.string.accent_green, Accent.BLUE to R.string.accent_blue, Accent.PURPLE to R.string.accent_purple,
        Accent.PINK to R.string.accent_pink, Accent.BROWN to R.string.accent_brown, Accent.BLACK to R.string.accent_black,
    )
    Head(stringResource(R.string.accent), after = chosen?.let { stringResource(names.getValue(it)) })
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        names.forEach { (accent, name) ->
            val label = stringResource(name)
            val taps = remember { MutableInteractionSource() }
            Box(Modifier.weight(1f).selectable(accent == chosen, taps, null, role = Role.RadioButton) { onChoose(accent) }.heightIn(min = 52.dp).semantics { contentDescription = label }, Alignment.Center) {
                val shape = RoundedCornerShape(6.dp)
                Box(Modifier.fillMaxWidth().height(34.dp).clip(shape).background(accent.note()).waves().border(1.dp, colours.rule2, shape).indication(taps, LocalIndication.current), Alignment.Center) {
                    if (accent == chosen) Glyph(R.drawable.ic_check, null, Modifier.size(20.dp), Band.ink)
                }
            }
        }
    }
}

// ---------- Language ----------

/** Flow H6: Bangla, English or the phone's language, each named in itself. The open screen redraws at once. */
@Composable
private fun LanguageSheet(onClose: () -> Unit) = ChoiceSheet(
    stringResource(R.string.language),
    listOf(null to stringResource(R.string.theme_system), "bn" to stringResource(R.string.language_bangla), "en" to stringResource(R.string.language_english)),
    remember { AppCompatDelegate.getApplicationLocales().get(0)?.language }, onClose,
) { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(it.orEmpty())) }

/** One of a few, picked at once. */
@Composable
internal fun <T> ChoiceSheet(title: String, options: List<Pair<T, String>>, chosen: T, onClose: () -> Unit, onPick: (T) -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(title, Modifier.padding(bottom = 8.dp))
    Column(Modifier.selectableGroup()) {
        options.forEachIndexed { i, (value, name) ->
            if (i > 0) HorizontalDivider(color = colours.rule)
            Choice(name, null, value == chosen) { answer { onClose(); if (value != chosen) onPick(value) } }
        }
    }
}

/** One of a few, as a row with a ring. */
@Composable
internal fun Choice(text: String, small: String?, on: Boolean, side: Dp = 0.dp, onTap: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(on, role = Role.RadioButton, onClick = onTap).heightIn(min = 52.dp).padding(horizontal = side, vertical = 8.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(text)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------- SMS and notifications ----------

/** Whether SMS are read, which ones were left out, and what the app may tell you about (R46). */
@Composable
private fun SmsPage(texts: EntryTexts, db: AppDb, store: Settings, alerts: Alerts, hasSms: Boolean, onAskSms: () -> Unit, onAppInfo: () -> Unit, nav: Nav, onTime: (LocalTime) -> Unit) {
    var background by rememberSaveable { mutableStateOf(false) }
    val cameLate = store.cameLate.collectAsState(0).value
    val reads = reads(hasSms, cameLate)
    val own = store.ownWay.collectAsState(false).value
    val newest = db.read { newestSms() }
    val ignored = db.ignored()?.size
    val reports = store.reports.collectAsState(null).value
    val evening = store.evening.collectAsState(false).value
    val eveningAt = store.eveningAt.collectAsState(EVENING).value
    var timing by rememberSaveable { mutableStateOf(false) }
    val weekly = store.weekly.collectAsState(false).value
    val scope = rememberCoroutineScope()
    val prove = LocalProve.current
    val context = LocalContext.current
    // Asked again on coming back from Android's own page
    var seen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { seen++; onPauseOrDispose {} }
    val on = remember(seen) { Alerts.Kind.entries.filter(alerts::isOn) }
    Page(stringResource(R.string.sms_and_notices), nav) {
        card("reading", R.string.reading_sms, rows = listOf(
            {
                val good = reads == Reads.OK
                Line(
                    stringResource(when (reads) { Reads.OK -> reads.title; Reads.LATE -> R.string.background_late; Reads.OFF -> if (own) R.string.start_one_sms else R.string.reads_allow }), onTap = { if (hasSms) background = true else onAskSms() },
                    icon = if (good) R.drawable.ic_check else R.drawable.ic_message, tint = if (good || own) colours.accText else colours.short,
                ) {
                    if (good && newest != null) {
                        val at = Instant.ofEpochMilli(newest.sentAt)
                        Value((if (at.dhakaDate() == Instant.now().dhakaDate()) at.dhakaTime().text(lang) else at.dhakaDate().dayMonth(lang)) + ", " + texts.sender(newest.senderId))
                    }
                }
            },
            { Line(stringResource(R.string.ignored_sms), onTap = { nav.open(SettingsPlace(SettingsPage.IGNORED)) }, icon = R.drawable.ic_hide) { Count(ignored) } },
        ))
        card("tell", R.string.tell_when, R.string.tell_when_note, rows = Alerts.Kind.entries.map<_, @Composable () -> Unit> { kind ->
            if (kind == Alerts.Kind.EVENING) ({
                // This and the week's have a switch of their own, as whoever sets the app up never asked for them
                SwitchRow(stringResource(kind.title), stringResource(R.string.tell_evening_small, eveningAt.text(lang)), evening && kind in on) { scope.launch { store.setEvening(it) }; if (it && kind !in on) alerts.openSwitch(context, kind) }
            }) else if (kind == Alerts.Kind.WEEK) ({
                // A report too, so it's quiet while those are out of sight
                val away = reports?.away == true
                SwitchRow(stringResource(kind.title), stringResource(if (away) R.string.reports_tell_away else R.string.tell_week_small), weekly && !away && kind in on) {
                    if (away) prove { nav.open(SettingsPlace(SettingsPage.REPORTS)) } else { scope.launch { store.setWeekly(it) }; if (it && kind !in on) alerts.openSwitch(context, kind) }
                }
            }) else ({
                // Reports have a switch of their own too, with who may see them
                val quiet = kind == Alerts.Kind.REPORT && reports != null && (!reports.tell || reports.away)
                Line(stringResource(kind.title), onTap = { if (quiet) prove { nav.open(SettingsPlace(SettingsPage.REPORTS)) } else alerts.openSwitch(context, kind) }) {
                    Value(stringResource(if (kind in on && !quiet) R.string.on else R.string.off))
                }
            })
        } + { Line(stringResource(R.string.evening_time), stringResource(R.string.evening_time_small), onTap = { timing = true }) { Value(eveningAt.text(lang)) } })
    }
    if (timing) TimeSheet(eveningAt, { timing = false }) { timing = false; onTime(it) }
    if (background) BackgroundSheet(cameLate.takeIf { reads == Reads.LATE }, onAppInfo) { background = false }
}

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

// ---------- What every page is made of ----------

/** What a page shows from the database, null until it's read. */
@Composable
internal fun <T> AppDb.read(query: MoneyDao.() -> Flow<T>): T? = remember(this) { dao().query() }.collectAsState(null).value

/** A page's list, which knows whether a part came before, for the line between two. */
internal class Parts(list: LazyListScope) : LazyListScope by list { var started = false }

/** A page with a note's narrow top. [bar] takes the place of its bar while you select, [after] ends it, and [foot] stays under the list. */
@Composable
internal fun Page(title: String, nav: Nav, after: @Composable () -> Unit = {}, bar: (@Composable () -> Unit)? = null, foot: (@Composable () -> Unit)? = null, content: Parts.() -> Unit) = Column(Modifier.fillMaxSize().background(colours.nav).imePadding()) {
    if (bar == null) NoteBar(title, null, nav, false, {}, after) else bar()
    SmallPrint()
    val under = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = if (foot == null) under + 32.dp else 16.dp)) { Parts(this).content() }
    if (foot != null) {
        HorizontalDivider(color = colours.rule)
        Box(Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp)) { foot() }
    }
}

/** A part of the page starts with [content], and a line over it unless it's the first. */
internal fun Parts.part(key: String, content: @Composable () -> Unit) {
    val line = started
    started = true
    item(key) {
        Column {
            if (line) {
                Spacer(Modifier.height(8.dp))
                Gap()
            }
            content()
        }
    }
}

/** A heading, its rows, and what [info] tells behind an "i". [note] is for what must be seen. Each row is its own list item, so a long card stays quick. */
internal fun Parts.card(key: String, @StringRes title: Int? = null, @StringRes info: Int? = null, @StringRes note: Int? = null, rows: List<@Composable () -> Unit>) {
    if (rows.isEmpty()) return
    part(key) { if (title == null) Spacer(Modifier.height(8.dp)) else Head(stringResource(title), info?.let { stringResource(it) }) }
    rows(key, rows)
    if (note != null) item("$key note") { PageNote(note) }
}

internal fun Parts.rows(key: String, rows: List<@Composable () -> Unit>) = itemsIndexed(rows, key = { i, _ -> "$key $i" }) { i, row ->
    Column {
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
        Box(Modifier.padding(horizontal = 8.dp).clip(RoundedCornerShape(12.dp))) { row() }
    }
}

/** What a part of a page is. [info] is behind its "i". */
@Composable
internal fun Head(text: String, info: String? = null, after: String? = null) = FlowRow(
    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 6.dp).heightIn(min = 40.dp), Arrangement.SpaceBetween, Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically,
) {
    WithInfo(text, info, Modifier.semantics { heading() }, LocalTextStyle.current.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium))
    if (after != null) Text(after, color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
}

/** [text] with an "i" after it that says more, so the page stays easy to scan (owner, 25 Dec). */
@Composable
internal fun WithInfo(text: String, info: String?, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) =
    if (info == null) Text(text, modifier, style = style)
    else Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, modifier.weight(1f, fill = false), style = style)
        Info(info)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Info(text: String) {
    val state = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    TooltipBox(TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below), {
        PlainTooltip(shape = RoundedCornerShape(12.dp), maxWidth = 300.dp, containerColor = colours.inv, contentColor = colours.onInv) {
            Text(text, Modifier.padding(horizontal = 8.dp, vertical = 8.dp), colours.onInv, style = MaterialTheme.typography.bodyMedium)
        }
    }, state) {
        // Drawn small, but 48 to tap: the row around it is that high (Q8)
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { scope.launch { if (state.isVisible) state.dismiss() else state.show() } }, Alignment.Center) {
            Glyph(R.drawable.ic_info, stringResource(R.string.more_about_this), Modifier.size(18.dp), colours.ink3)
        }
    }
}

/** A few words that belong to a card or a sheet. */
@Composable
internal fun Note(@StringRes text: Int, modifier: Modifier = Modifier, colour: Color = colours.ink3) =
    Text(stringResource(text), modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp), colour, style = MaterialTheme.typography.bodyMedium)

/** [Note], where the page's own words start. */
@Composable
internal fun PageNote(@StringRes text: Int, colour: Color = colours.ink3) = Note(text, Modifier.padding(horizontal = 20.dp), colour)

/** `.sr`: a row that opens something with [onTap], and what it is now at its [end], which large text puts under it (Q8). */
@Composable
internal fun Line(
    title: String, small: String? = null, dot: Color? = null, onTap: (() -> Unit)? = null, @DrawableRes icon: Int? = null, tint: Color = colours.accText, info: String? = null, end: @Composable () -> Unit = {},
) = Row(
    Modifier.fillMaxWidth().then(if (onTap == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(role = Role.Button, onClick = onTap))
        .heightIn(min = if (small == null) 48.dp else 56.dp).padding(horizontal = 16.dp, vertical = if (info == null) 8.dp else 4.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    val large = largeText
    if (icon != null) Glyph(icon, null, Modifier.padding(end = 6.dp).size(22.dp), tint)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (dot != null) Dot(dot)
            WithInfo(title, info)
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
