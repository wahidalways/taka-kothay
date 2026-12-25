package io.github.wahidalways.takakothay.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.data.Settings
import io.github.wahidalways.takakothay.updates.Updates
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

// About and the pages behind it (design/mockups/settings-light-note).

private const val MINE = "https://github.com/wahidalways"
private const val GITHUB = "$MINE/taka-kothay"
internal const val NEW_BANK = "$GITHUB/issues/new?template=new-bank-sample.yml"

@Composable
internal fun AboutPage(store: Settings, updates: Updates, scope: CoroutineScope, nav: Nav) {
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val now = updates.now.collectAsState().value
    val ready = updates.ready(store.newest.collectAsState(null).value)
    val asked = store.updatesAsked.collectAsState(true).value
    val looks = store.lookForUpdates.collectAsState(null).value
    fun open(page: SettingsPage): () -> Unit = { nav.open(SettingsPlace(page)) }
    Page(stringResource(R.string.about), nav) {
        part("name") { AppNote() }
        rows("version", listOfNotNull(
            {
                if (ready != null) Line(stringResource(R.string.version_ready, ready), icon = R.drawable.ic_went_up) {
                    // Your browser downloads it, and Android asks before it goes on the phone
                    MainButton(stringResource(R.string.update)) { context.browse("$GITHUB/releases/latest") }
                } else Box(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Line(
                        stringResource(if (now == Updates.Now.LOOKING) R.string.looking else if (now == Updates.Now.FAILED) R.string.not_checked else if (asked) R.string.newest_version else R.string.not_yet_checked),
                        icon = if (now == Updates.Now.FAILED || !asked) R.drawable.ic_info else R.drawable.ic_check, tint = if (now == Updates.Now.FAILED) colours.short else colours.accText,
                    ) { if (now != Updates.Now.LOOKING) QuietButton(stringResource(R.string.check)) { scope.launch { updates.look() } } }
                }
            },
            { Line(stringResource(R.string.whats_new), onTap = open(SettingsPage.WHATS_NEW), icon = R.drawable.ic_message) },
            if (looks == null) null else ({
                SwitchRow(stringResource(R.string.look_for_updates), null, looks, icon = R.drawable.ic_went_down, info = stringResource(R.string.look_for_updates_note)) { scope.launch { store.setLookForUpdates(it) } }
            }),
        ))
        part("apps") {
            Head(stringResource(R.string.more_apps))
            Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(10.dp)) {
                OtherApp("Muse Audio", R.string.muse_does, "com.muse.offlineplayer", "$MINE/Muse/releases/latest", OtherApps.muse) {
                    // Its player, cut off at the foot as if it went on
                    Image(painterResource(R.drawable.muse_player), null, Modifier.align(Alignment.BottomEnd).offset(y = 14.dp).size(112.dp))
                }
                OtherApp("Shono", R.string.shono_does, "com.wahidalways.budpilot", "$MINE/Shono/releases/latest", OtherApps.shono) {
                    Image(painterResource(R.drawable.shono_buds), null, Modifier.align(Alignment.CenterEnd).padding(end = 24.dp).size(76.dp, 66.dp))
                }
            }
        }
        card("help", R.string.help_more, rows = listOf(
            { Line(stringResource(R.string.your_privacy), onTap = open(SettingsPage.PRIVACY), icon = R.drawable.ic_lock) },
            { Line(stringResource(R.string.help_add), onTap = { asking = "$GITHUB/issues/new/choose" }, icon = R.drawable.ic_shop) },
            { Line(stringResource(R.string.source_code), onTap = { asking = GITHUB }, icon = R.drawable.ic_share) },
            { Line(stringResource(R.string.libraries), onTap = open(SettingsPage.LIBRARIES), icon = R.drawable.ic_entries) },
        ))
    }
    asking?.let { GitHubDialog(if (it == GITHUB) R.string.source_code else R.string.help_add, it, R.string.source_detail.takeIf { _ -> it == GITHUB }) { asking = null } }
}

/** The app's name on a note, with its version. */
@Composable
private fun AppNote() {
    val version = version()
    val said = stringResource(R.string.version, version)
    NoteCard {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.name_shown), color = Band.ink, style = MaterialTheme.typography.headlineLarge)
                if (lang != Lang.BN) Text(stringResource(R.string.name_means), color = Band.ink2)
                Text(stringResource(R.string.motto), color = Band.coin, fontWeight = FontWeight.Medium)
            }
            Text(said, color = Band.ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** One of my other apps. Get opens its download page in your browser: this app never downloads one (owner, 25 Dec). */
@Composable
private fun OtherApp(name: String, @StringRes does: Int, id: String, page: String, back: Color, picture: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    // Looked for again on coming back, as it may be here by then
    var seen by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { seen++; onPauseOrDispose {} }
    val start = remember(seen) { context.packageManager.getLaunchIntentForPackage(id) }
    val go = { if (start != null) context.startActivity(start) else context.browse(page) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(back).border(1.dp, colours.rule, RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = go)) {
        if (!largeText) picture()
        Column(Modifier.fillMaxWidth(if (largeText) 1f else 0.62f).heightIn(min = 108.dp).padding(16.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
            Text(name, color = OtherApps.ink, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(stringResource(does), color = OtherApps.ink, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(if (start != null) R.string.open_it else R.string.get_app), Modifier.padding(top = 8.dp).background(OtherApps.ink, CircleShape).padding(horizontal = 18.dp, vertical = 6.dp),
                OtherApps.muse, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
            )
        }
    }
}

/** Only what's really in it. Older versions come under these once there are some. */
@Composable
internal fun WhatsNewPage(nav: Nav) = Page(stringResource(R.string.whats_new), nav) {
    fun rows(vararg lines: Pair<Int, Int>): List<@Composable () -> Unit> = lines.map { (icon, text) -> { Line(stringResource(text), icon = icon) } }
    part("name") { AppNote() }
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
internal fun PrivacyPage(nav: Nav) = Page(stringResource(R.string.your_privacy), nav) {
    part("promise") { Text(stringResource(R.string.promise), Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall) }
    rows("never", listOf(R.string.no_account, R.string.no_ads, R.string.no_sending, R.string.not_part).map { { Line(stringResource(it), icon = R.drawable.ic_check) } })
    card("online", R.string.goes_online, note = R.string.goes_online_note, rows = listOf(
        { Line(stringResource(R.string.online_rates), icon = R.drawable.ic_cash) },
        { Line(stringResource(R.string.online_updates), icon = R.drawable.ic_went_down) },
    ))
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
