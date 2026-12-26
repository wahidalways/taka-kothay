package io.github.wahidalways.takakothay.ui

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Settings
import java.time.Instant
import java.time.YearMonth

// What's in this version (design/mockups/whats-new-note-2, owner 26 Dec): one big thing, a few with a small picture, and the
// rest in a list. Everything with a picture opens right here. Every amount is a made-up sample, never yours.

/** When this version came out. It changes with versionName, and so does what the page shows. */
private val CAME = YearMonth.of(2026, 12)

/** [banks] is how many the app reads. Older versions come under these once there are some. */
@Composable
internal fun WhatsNewPage(data: EntriesData, texts: EntryTexts, banks: Int, db: AppDb, store: Settings, nav: Nav, onLimit: SaveLimit, onReports: () -> Unit) {
    val today = Instant.now().dhakaDate()
    val reports = store.reports.collectAsState(null).value ?: return
    var affording by rememberSaveable { mutableStateOf(false) }
    // On payday, or with nothing to go by, there's no answer yet
    val answer = remember(data, today) { data.monthAnswer(today) }?.takeIf { it.days > 0 }
    val affordGuard = affordGuard(remember(data, today) { data.monthMoney(data.months.of(today), today) }.tellsIncome(data.plan))
    val form = guard(Secret.ALL)
    val limit = newLimit(data, texts, db, today, nav, onLimit)
    val context = LocalContext.current
    val launcher = remember(context) { context.getSystemService(AppWidgetManager::class.java)?.takeIf { it.isRequestPinAppWidgetSupported } }

    Page(stringResource(R.string.whats_new), nav) {
        part("version") {
            FlowRow(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.version, version()), Modifier.semantics { heading() }, fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)
                Text(CAME.month.text(lang, long = true) + " " + year(CAME.year), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item("afford") { AffordCard(if (answer == null) null else ({ affordGuard { affording = true } })) }
        item("goal") { Feature(R.string.new_goal_way, R.string.new_goal_small, { form { nav.open(GoalFormPlace()) } }) { GoalRing() } }
        item("limit") { Feature(R.string.limits, R.string.new_limit_small, limit) { LimitBar() } }
        item("widget") {
            Feature(R.string.new_widget, R.string.new_widget_small, launcher?.let { { it.requestPinAppWidget(ComponentName(context, Widget::class.java), null, null) } }) { SmallNote() }
        }
        // Kept out of sight, they aren't told about here either (R72)
        if (!reports.away) item("reports") { Feature(R.string.reports, R.string.new_reports_small, onReports) { Bars() } }
        part("small") {
            Head(stringResource(R.string.new_small))
            listOf(
                R.drawable.ic_bank to stringResource(R.string.new_banks, banks.toLong().lakh(lang)), R.drawable.ic_shop to stringResource(R.string.new_shops),
                R.drawable.ic_camera to stringResource(R.string.new_photo), R.drawable.ic_hide to stringResource(R.string.new_hide), R.drawable.ic_sun to stringResource(R.string.new_colours),
            ).forEach { (icon, text) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 24.dp, vertical = 4.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
                    Text(text)
                }
            }
        }
    }
    if (affording && answer != null) Affording(data, answer, today, nav) { affording = false }
}

/** The big one: a price, what the app says to it, and [onTry] to ask it yourself. */
@Composable
private fun AffordCard(onTry: (() -> Unit)?) {
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp).fillMaxWidth().clip(shape).background(Band.back).waves().border(1.dp, Band.ink.copy(alpha = 0.12f), shape).padding(20.dp)) {
        Picture(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 20.dp)) {
            Column(Modifier.width(232.dp), Arrangement.spacedBy(20.dp)) {
                Row(Modifier.rotate(-3f).background(Band.ink.copy(alpha = 0.14f), RoundedCornerShape(14.dp)).padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(Band.ink, RoundedCornerShape(11.dp)), Alignment.Center) { Glyph(R.drawable.ic_shoe, null, Modifier.size(26.dp), Band.back) }
                    Column {
                        Text(stringResource(R.string.new_shoes), color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
                        Text(Money(2_500_00).text(lang), color = Band.ink, style = Reading.copy(fontSize = 22.sp, lineHeight = 24.sp))
                    }
                }
                Row(
                    Modifier.align(Alignment.End).rotate(2f).shadow(8.dp, RoundedCornerShape(14.dp)).background(Band.ink).padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp).background(Band.coin, CircleShape), Alignment.Center) { Glyph(R.drawable.ic_check, null, Modifier.size(18.dp), Band.back) }
                    Column {
                        Text(stringResource(R.string.afford_yes), color = Band.back, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.new_shoes_after, Money(210_00).text(lang)), color = Band.back.copy(alpha = 0.8f), fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
        }
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Arrangement.spacedBy(12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(stringResource(R.string.afford), color = Band.ink, fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(R.string.new_afford_small), color = Band.ink2, style = MaterialTheme.typography.bodyMedium)
            }
            if (onTry != null) Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Band.ink).clickable(role = Role.Button, onClick = onTry).heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) {
                Text(stringResource(R.string.new_try), color = Band.back, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** One thing the app does, with a small picture of it. [onTap] opens it, where the phone can. */
@Composable
private fun Feature(@StringRes name: Int, @StringRes small: Int, onTap: (() -> Unit)?, picture: @Composable () -> Unit) = Row(
    Modifier.padding(horizontal = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).then(if (onTap == null) Modifier.semantics(mergeDescendants = true) {} else Modifier.clickable(role = Role.Button, onClick = onTap))
        .padding(horizontal = 8.dp, vertical = 7.dp),
    Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
) {
    Box(Modifier.size(72.dp).background(colours.accText.copy(alpha = 0.11f), RoundedCornerShape(18.dp)), Alignment.Center) { Picture { picture() } }
    Column(Modifier.weight(1f)) {
        Text(stringResource(name), fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
        Text(stringResource(small), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
    }
    if (onTap != null) Glyph(R.drawable.ic_right, null, Modifier.padding(end = 4.dp).size(16.dp), colours.ink3)
}

/** Only drawn: TalkBack skips it, and large text leaves its words as they are, since the ones beside it say it. */
@Composable
internal fun Picture(modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier.clearAndSetSemantics {}) {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) { content() }
}

@Composable
private fun GoalRing() = Box(Modifier.size(46.dp), Alignment.Center) {
    val colour = colours.accText
    Canvas(Modifier.size(41.dp)) {
        val line = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(colour.copy(alpha = 0.2f), style = line)
        drawArc(colour, -90f, 216f, false, style = line)
    }
    Text(60L.lakh(lang) + "%", fontSize = 13.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun LimitBar() = Column(Modifier.width(44.dp), Arrangement.spacedBy(7.dp)) {
    Glyph(R.drawable.ic_cat_food, null, Modifier.size(22.dp), colours.accText)
    Box(Modifier.fillMaxWidth().height(9.dp).background(colours.accText.copy(alpha = 0.2f), CircleShape)) { Spacer(Modifier.fillMaxWidth(0.8f).height(9.dp).background(colours.second, CircleShape)) }
}

/** The widget, as small as a stamp. */
@Composable
private fun SmallNote() = Box(Modifier.size(52.dp, 40.dp).clip(RoundedCornerShape(9.dp)).background(Band.back).waves().border(1.dp, Band.ink.copy(alpha = 0.2f), RoundedCornerShape(9.dp)).padding(5.dp)) {
    Text(6_300L.lakh(lang), color = Band.ink, style = Reading.copy(fontSize = 14.sp, lineHeight = 15.sp))
    Box(Modifier.align(Alignment.BottomEnd).size(15.dp).background(Band.ink, RoundedCornerShape(5.dp)), Alignment.Center) { Glyph(R.drawable.ic_plus, null, Modifier.size(11.dp), Band.back) }
}

@Composable
private fun Bars() = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
    listOf(16, 28, 20, 38).forEachIndexed { i, high -> Spacer(Modifier.size(8.dp, high.dp).background(if (i == 3) colours.second else colours.accText, RoundedCornerShape(3.dp))) }
}
