package io.github.wahidalways.takakothay.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.updates.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// About and the pages behind it (design/mockups/settings-light-note).

private const val MAKER = "wahidalways"
private const val MINE = "https://github.com/$MAKER"
private const val GITHUB = "$MINE/taka-kothay"
internal const val NEW_BANK = "$GITHUB/issues/new?template=new-bank-sample.yml"

/** The app, its version, who made it with their other apps, and help: all on about one screen (design/mockups/about-note, owner 26 Dec). */
@Composable
internal fun AboutPage(store: Settings, updates: Updates, scope: CoroutineScope, nav: Nav) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val now = updates.now.collectAsState().value
    val ready = updates.ready(store.newest.collectAsState(null).value)
    val asked = store.updatesAsked.collectAsState(true).value
    fun open(page: SettingsPage): () -> Unit = { nav.open(SettingsPlace(page)) }
    Page(stringResource(R.string.about), nav) {
        part("name") { AppNote() }
        rows("version", listOf(
            {
                if (ready != null) Line(stringResource(R.string.version_ready, ready), icon = R.drawable.ic_went_up) {
                    // Your browser downloads it, and Android asks before it goes on the phone
                    MainButton(stringResource(R.string.update)) { context.browse("$GITHUB/releases/latest") }
                } else Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    val known = asked && now != Updates.Now.FAILED && now != Updates.Now.LOOKING
                    Line(
                        if (known) stringResource(R.string.version_newest, version()) else stringResource(if (now == Updates.Now.LOOKING) R.string.looking else if (now == Updates.Now.FAILED) R.string.not_checked else R.string.not_yet_checked),
                        icon = if (now == Updates.Now.FAILED || !asked) R.drawable.ic_info else R.drawable.ic_check, tint = if (now == Updates.Now.FAILED) colours.short else colours.accText,
                    ) { if (now != Updates.Now.LOOKING) QuietButton(stringResource(R.string.check)) { scope.launch { updates.look() } } }
                }
            },
            { Line(stringResource(R.string.whats_new), onTap = open(SettingsPage.WHATS_NEW), icon = R.drawable.ic_message) },
        ))
        part("maker") { Maker() }
        card("help", rows = listOf(
            { Line(stringResource(R.string.your_privacy), onTap = open(SettingsPage.PRIVACY), icon = R.drawable.ic_lock) },
            { Line(stringResource(R.string.help_add), onTap = { asking = "$GITHUB/issues/new/choose" }, icon = R.drawable.ic_shop) },
        ))
        item("small") {
            FlowRow(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                QuietButton(stringResource(R.string.source_code)) { asking = GITHUB }
                QuietButton(stringResource(R.string.libraries), onClick = open(SettingsPage.LIBRARIES))
            }
        }
    }
    asking?.let { GitHubDialog(if (it == GITHUB) R.string.source_code else R.string.help_add, it, R.string.source_detail.takeIf { _ -> it == GITHUB }) { asking = null } }
}

/** The app's sign, name and motto on a note, and [end] beside them. */
@Composable
private fun AppNote(end: String? = null) = NoteCard {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Taka(Modifier.height(50.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.name_shown), color = Band.ink, style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.motto), color = Band.coin, fontWeight = FontWeight.Medium)
            if (end != null) Text(end, Modifier.padding(top = 4.dp), Band.ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Who made the app, where to find them, and their other apps. */
@Composable
private fun Maker() = Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp), Arrangement.spacedBy(16.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
            Text(stringResource(R.string.made_by), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
            Text(MAKER, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
        }
        Profile(R.drawable.ic_x, "X", "https://x.com/mrbrainaxes")
        Profile(R.drawable.ic_github, "GitHub", MINE)
    }
    val apps: List<@Composable (Modifier) -> Unit> = listOf(
        { m ->
            OtherApp("Muse Audio", R.string.muse_does, "com.muse.offlineplayer", "$MINE/Muse/releases/latest", OtherApps.muse, m) {
                // Its player, cut off at the corner as if it went on
                Image(painterResource(R.drawable.muse_player), null, Modifier.align(Alignment.BottomEnd).offset(14.dp, 22.dp).size(92.dp))
            }
        },
        { m ->
            OtherApp("Shono", R.string.shono_does, "com.wahidalways.budpilot", "$MINE/Shono/releases/latest", OtherApps.shono, m) {
                Image(painterResource(R.drawable.shono_buds), null, Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 16.dp).size(58.dp, 50.dp))
            }
        },
    )
    if (largeText) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { apps.forEach { it(Modifier.fillMaxWidth()) } }
    else Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) { apps.forEach { it(Modifier.weight(1f).fillMaxHeight().heightIn(min = 158.dp)) } }
}

/** One of the maker's pages, opened in your browser. */
@Composable
private fun Profile(@DrawableRes icon: Int, name: String, page: String) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    Box(Modifier.size(48.dp).clip(shape).border(1.dp, colours.rule2, shape).clickable(role = Role.Button) { context.browse(page) }, Alignment.Center) {
        Glyph(icon, "$MAKER, $name", Modifier.size(20.dp), colours.ink)
    }
}

/** One of my other apps. Get opens its download page in your browser: this app never downloads one (owner, 25 Dec). */
@Composable
private fun OtherApp(name: String, @StringRes does: Int, id: String, page: String, back: Color, modifier: Modifier, picture: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    // Looked for again on coming back, as it may be here by then
    var seen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { seen++; onPauseOrDispose {} }
    val start = remember(seen) { context.packageManager.getLaunchIntentForPackage(id) }
    val go = { if (start != null) context.startActivity(start) else context.browse(page) }
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(back).border(1.dp, colours.rule, RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = go)) {
        if (!largeText) picture()
        Column((if (largeText) Modifier else Modifier.fillMaxHeight()).padding(12.dp), if (largeText) Arrangement.spacedBy(12.dp) else Arrangement.SpaceBetween) {
            Column {
                Text(name, color = OtherApps.ink, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(does), color = OtherApps.ink, style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                stringResource(if (start != null) R.string.open_it else R.string.get_app), Modifier.background(OtherApps.ink, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp),
                OtherApps.muse, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Only what's really in it. Older versions come under these once there are some. */
@Composable
internal fun WhatsNewPage(nav: Nav) = Page(stringResource(R.string.whats_new), nav) {
    fun rows(vararg lines: Pair<Int, Int>): List<@Composable () -> Unit> = lines.map { (icon, text) -> { Line(stringResource(text), icon = icon) } }
    part("name") { AppNote(stringResource(R.string.version, version())) }
    card("new", R.string.new_things, rows = rows(
        R.drawable.ic_entries to R.string.new_report, R.drawable.ic_plan to R.string.new_plan, R.drawable.ic_share to R.string.new_receipt,
        R.drawable.ic_trash to R.string.new_recover, R.drawable.ic_went_down to R.string.new_updates,
        R.drawable.ic_wallet to R.string.new_banks, R.drawable.ic_shop to R.string.new_shops,
        R.drawable.ic_sun to R.string.new_black, R.drawable.ic_hide to R.string.new_hide, R.drawable.ic_mark to R.string.new_icon,
    ))
    card("better", R.string.better_things, rows = rows(R.drawable.ic_settings to R.string.better_settings, R.drawable.ic_tag to R.string.better_categories, R.drawable.ic_sun to R.string.better_colours))
}

/** What the app keeps to itself, and the only times it goes online (Q1). */
@Composable
internal fun PrivacyPage(store: Settings, scope: CoroutineScope, nav: Nav) {
    val looks = store.lookForUpdates.collectAsState(null).value
    Page(stringResource(R.string.your_privacy), nav) {
        part("promise") { Text(stringResource(R.string.promise), Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall) }
        rows("never", listOf(R.string.no_account, R.string.no_ads, R.string.no_sending, R.string.not_part).map { { Line(stringResource(it), icon = R.drawable.ic_check) } })
        card("online", R.string.goes_online, note = R.string.goes_online_note, rows = listOfNotNull(
            { Line(stringResource(R.string.online_rates), icon = R.drawable.ic_cash) },
            if (looks == null) null else ({
                SwitchRow(stringResource(R.string.look_for_updates), null, looks, icon = R.drawable.ic_went_down, info = stringResource(R.string.look_for_updates_note)) { scope.launch { store.setLookForUpdates(it) } }
            }),
        ))
    }
}

/** The app doesn't open pages itself; your browser does. A phone with none stays where it is. */
internal fun Context.browse(address: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
    } catch (_: ActivityNotFoundException) {
    }
}

/** Your browser opens it, once you say so (Q1). The address shows, for a phone with no browser. */
@Composable
internal fun GitHubDialog(@StringRes title: Int, address: String, @StringRes about: Int? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val lines = listOfNotNull(about?.let { stringResource(it) + "\n" }, stringResource(R.string.opens_github), address.removePrefix("https://").substringBefore('?'))
    Question(stringResource(title), onClose, lines.joinToString("\n"), R.string.open_it, R.string.cancel) {
        onClose()
        context.browse(address)
    }
}

internal enum class Licence(val title: String, @param:RawRes val text: Int) {
    APACHE("Apache License 2.0", R.raw.licence_apache), MIT("MIT License", R.raw.licence_mit), OFL("SIL Open Font License 1.1", R.raw.licence_ofl), BSD("BSD 3-Clause License", R.raw.licence_bsd)
}

/** What's inside the app (07 section 11), by licence. */
private val LIBRARIES = listOf(
    "Kotlin, kotlinx" to Licence.APACHE, "Jetpack Compose, AndroidX" to Licence.APACHE, "Okio, Guava, JSpecify" to Licence.APACHE,
    "ktoml" to Licence.MIT, "Anek Latin, Anek Bangla" to Licence.OFL, "name-suggestion-index" to Licence.BSD,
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
        itemsIndexed(parts) { _, part -> Text(part, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium) }
    }
}
