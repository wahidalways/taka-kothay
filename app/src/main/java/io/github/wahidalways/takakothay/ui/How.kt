package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.Secret
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

// How do I...? (design/mockups/tutorial-how-note, owner 26 Dec): one job a page, played on a small screen, its steps under it.
// The screens are drawn from the app's own words, icons and colours, so a new name or language shows here too. Every amount is made up.

/** [sms] is a job only for someone whose SMS the app reads. */
internal enum class Job(@param:StringRes val title: Int, @param:DrawableRes val icon: Int, val sms: Boolean = false) {
    CASH(R.string.how_cash, R.drawable.ic_plus),
    SENT(R.string.how_sent, R.drawable.ic_out, sms = true),
    LEND(R.string.how_lend, R.drawable.ic_people),
    THEIRS(R.string.how_theirs, R.drawable.ic_wallet, sms = true),
    PLAN(R.string.how_plan, R.drawable.ic_plan),
    GOAL(R.string.how_goal, R.drawable.ic_save),
    HIDE(R.string.how_hide, R.drawable.ic_hide),
    BACKUP(R.string.how_backup, R.drawable.ic_folder),
}

@Composable
internal fun HowPage(hasSms: Boolean, nav: Nav) = Page(stringResource(R.string.how), nav) {
    card("jobs", rows = Job.entries.filter { hasSms || !it.sms }.map { j -> { Line(stringResource(j.title), onTap = { nav.open(SettingsPlace(SettingsPage.JOB, j.name)) }, icon = j.icon) } })
    card("home", rows = listOf { Line(stringResource(R.string.how_home), onTap = nav.tour::start, icon = R.drawable.ic_home) })
}

private class Act(val text: String, val screen: @Composable ColumnScope.() -> Unit)

@Composable
internal fun JobPage(job: Job, data: EntriesData, texts: EntryTexts, db: AppDb, scope: CoroutineScope, nav: Nav) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    val acts = acts(job, planned = data.plan != null)
    var at by rememberSaveable { mutableIntStateOf(0) }
    // It plays by itself until you pick a step
    var still by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(at, still) { if (!still) { delay(2_600); at = (at + 1) % acts.size } }
    var adding by rememberSaveable { mutableStateOf(false) }
    val salary = guard(Secret.SALARY)
    val all = guard(Secret.ALL)

    Box(Modifier.weight(1f)) {
        NotePage(stringResource(job.title), null, nav, {}, top = {
            Picture(Modifier.align(Alignment.CenterHorizontally).padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 28.dp)) {
                val shape = RoundedCornerShape(16.dp)
                Box(Modifier.size(300.dp, 248.dp).shadow(10.dp, shape).background(colours.nav, shape).border(1.dp, Band.ink.copy(alpha = 0.12f), shape).clip(shape)) {
                    Crossfade(at, animationSpec = tween(220)) { Column(Modifier.fillMaxSize(), content = acts[it].screen) }
                }
            }
        }) {
            item("steps") {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp)) {
                    acts.forEachIndexed { i, act ->
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(i == at) { at = i; still = true }.heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(30.dp).then(if (i == at) Modifier.background(colours.acc, CircleShape) else Modifier.border(1.5.dp, colours.rule2, CircleShape)), Alignment.Center) {
                                if (i < at) Glyph(R.drawable.ic_check, null, Modifier.size(15.dp), colours.accText)
                                else Text((i + 1L).lakh(lang), color = if (i == at) colours.onAcc else colours.ink2, fontSize = with(LocalDensity.current) { 15.dp.toSp() }, lineHeight = with(LocalDensity.current) { 18.dp.toSp() })
                            }
                            Text(act.text, Modifier.weight(1f), if (i == at) colours.ink else colours.ink2, fontWeight = if (i == at) FontWeight.Medium else null)
                        }
                    }
                }
            }
        }
    }
    MainButton(stringResource(R.string.how_try), Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
        when (job) {
            Job.CASH -> adding = true
            Job.SENT, Job.THEIRS -> nav.open(LookPlace())
            Job.LEND -> nav.open(PeoplePlace)
            Job.PLAN -> salary { nav.open(SplitPlace()) }
            Job.GOAL -> all { nav.open(GoalFormPlace()) }
            Job.HIDE -> nav.open(SettingsPlace(SettingsPage.ACCOUNTS))
            Job.BACKUP -> nav.open(SettingsPlace(SettingsPage.BACKUP))
        }
    }
    if (adding) CashSheet(data, texts, db, scope, onCount = { nav.open(CountPlace) }, nav = nav) { adding = false }
}

@Composable
private fun press(@StringRes name: Int) = stringResource(R.string.how_press, stringResource(name))

@Composable
private fun within(@StringRes page: Int, @StringRes name: Int) = stringResource(R.string.how_in, stringResource(page), stringResource(name))

/** The steps of [job], each with the page it happens on. A plan you have is changed, not made. */
@Composable
private fun acts(job: Job, planned: Boolean): List<Act> {
    val food = stringResource(R.string.cat_food)
    val travel = stringResource(R.string.cat_transport)
    val name = stringResource(R.string.how_name)
    return when (job) {
        Job.CASH -> listOf(
            Act(press(R.string.add_it)) {
                Title(R.string.latest)
                Thing(R.drawable.ic_cat_food, food, 320)
                Floating(R.string.add_it)
                Tabs(0, push = false)
            },
            Act(stringResource(R.string.how_cash_2)) {
                Sum(60)
                Tiles(R.drawable.ic_cat_transport to R.string.cat_transport, R.drawable.ic_cat_food to R.string.cat_food, R.drawable.ic_cat_groceries to R.string.cat_groceries, R.drawable.ic_bag to R.string.cat_shopping, tapped = 0)
            },
            Act(press(R.string.save_short)) {
                Sum(60)
                Thing(R.drawable.ic_cat_transport, travel)
                Foot(R.string.save_short)
            },
        )
        Job.SENT -> listOf(
            Act(press(R.string.tab_entries)) {
                Title(R.string.latest)
                Thing(R.drawable.ic_cat_food, food, 320)
                Thing(R.drawable.ic_out, name, 3_000)
                Tabs(0, tapped = 1)
            },
            Act(press(R.string.needs_look)) {
                Thing(R.drawable.ic_inbox, stringResource(R.string.needs_look), tapped = true)
                Thing(R.drawable.ic_out, name, 3_000)
                Tabs(1)
            },
            Act(stringResource(R.string.how_sent_3)) {
                Title(R.string.why_sent)
                Tiles(R.drawable.ic_people to R.string.i_lent, R.drawable.ic_home to R.string.cat_family, R.drawable.ic_bag to R.string.spending, R.drawable.ic_wallet to R.string.to_own, tapped = 1)
            },
        )
        Job.LEND -> listOf(
            Act(within(R.string.tab_people, R.string.loan_add)) {
                Title(R.string.owed_to_you)
                Floating(R.string.loan_add)
                Tabs(3, push = false)
            },
            Act(stringResource(R.string.how_lend_2)) {
                Sum(500)
                Title(R.string.lent_who)
                Typed(name, tapped = true)
            },
            Act(stringResource(R.string.how_lend_3, stringResource(R.string.settle))) {
                Title(R.string.owed_to_you)
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), fontSize = 15.sp)
                    Text(Money(500_00).text(lang), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.settle), Modifier.tapped().border(1.dp, colours.rule2, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 6.dp), colours.accText, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Tabs(3)
            },
        )
        Job.THEIRS -> listOf(
            Act(stringResource(R.string.how_theirs_1, stringResource(R.string.others_money))) {
                Title(R.string.why_got)
                Tiles(R.drawable.ic_in to R.string.income, R.drawable.ic_bag to R.string.my_salary, R.drawable.ic_check to R.string.they_repaid_me, R.drawable.ic_people to R.string.others_money, tapped = 3)
            },
            Act(stringResource(R.string.how_theirs_2)) {
                Title(R.string.their_money)
                Typed(name, tapped = true)
                Foot(R.string.save, tapped = false)
            },
            Act(stringResource(R.string.how_theirs_3, stringResource(R.string.from_theirs, stringResource(R.string.of_someone)))) {
                Title(R.string.why_sent)
                val theirs = stringResource(R.string.from_theirs, stringResource(R.string.of_someone))
                Thing(R.drawable.ic_people, theirs, tapped = true)
                Thing(R.drawable.ic_people, stringResource(R.string.i_lent))
                Thing(R.drawable.ic_home, stringResource(R.string.cat_family))
            },
        )
        Job.PLAN -> (if (planned) R.string.change else R.string.plan_make).let { go -> listOf(
            Act(within(R.string.tab_plan, go)) {
                Title(R.string.plan_where)
                Thing(R.drawable.ic_plan, stringResource(go), tapped = true)
                Tabs(2)
            },
            Act(stringResource(R.string.how_plan_2)) {
                Title(R.string.plan_share)
                Thing(R.drawable.ic_save, stringResource(R.string.savings), 3_000)
                Thing(R.drawable.ic_home, stringResource(R.string.cat_family), 5_000, tapped = true)
                Thing(R.drawable.ic_wallet, stringResource(R.string.pocket), 8_000)
            },
            Act(press(R.string.use_plan)) {
                Title(R.string.plan_share)
                Thing(R.drawable.ic_wallet, stringResource(R.string.pocket), 8_000)
                Foot(R.string.use_plan)
            },
        ) }
        Job.GOAL -> listOf(
            Act(within(R.string.tab_plan, R.string.goal_add)) {
                Title(R.string.goals)
                Thing(R.drawable.ic_plus, stringResource(R.string.goal_add), tapped = true)
                Tabs(2)
            },
            Act(stringResource(R.string.how_goal_2)) {
                Title(R.string.goal_what)
                Typed(stringResource(R.string.goal_what_hint), tapped = true)
                Title(R.string.goal_much)
                Typed(Money(20_000_00).text(lang))
            },
            Act(press(R.string.save)) {
                Title(R.string.goal_new)
                Thing(R.drawable.ic_phone, stringResource(R.string.goal_what_hint), 20_000)
                Foot(R.string.save)
            },
        )
        Job.HIDE -> listOf(
            Act(within(R.string.settings, R.string.accounts)) {
                Title(R.string.settings)
                Thing(R.drawable.ic_wallet, stringResource(R.string.accounts), tapped = true)
                Thing(R.drawable.ic_plan, stringResource(R.string.your_month))
                Thing(R.drawable.ic_tag, stringResource(R.string.categories_shops))
            },
            Act(stringResource(R.string.how_hide_2)) {
                Title(R.string.accounts_yours)
                Thing(R.drawable.ic_phone, stringResource(R.string.how_wallet), 1_200)
                Thing(R.drawable.ic_bank, stringResource(R.string.how_bank), 8_500, tapped = true)
            },
            Act(stringResource(R.string.how_hide_3, stringResource(R.string.hide_account))) {
                Title(R.string.how_bank)
                Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    Glyph(R.drawable.ic_hide, null, Modifier.size(20.dp), colours.accText)
                    Text(stringResource(R.string.hide_account), Modifier.weight(1f), fontSize = 15.sp)
                    Box(Modifier.tapped().size(44.dp, 26.dp).background(colours.acc, CircleShape).padding(4.dp), Alignment.CenterEnd) { Spacer(Modifier.size(18.dp).background(colours.onAcc, CircleShape)) }
                }
            },
        )
        Job.BACKUP -> listOf(
            Act(within(R.string.settings, R.string.backup)) {
                Title(R.string.safety)
                Thing(R.drawable.ic_lock, stringResource(R.string.lock))
                Thing(R.drawable.ic_folder, stringResource(R.string.backup), tapped = true)
            },
            Act(press(R.string.backup_now)) {
                Title(R.string.backup)
                Spacer(Modifier.height(12.dp))
                Wide(R.string.backup_now, true)
            },
            Act(stringResource(R.string.how_backup_3)) {
                Title(R.string.how_backup_where)
                Thing(R.drawable.ic_folder, "Drive", tapped = true)
                Thing(R.drawable.ic_folder, "Downloads")
            },
        )
    }
}

// ---------- The small screen's parts ----------

/** Where a finger would be: at the lower corner, so the words can still be read. */
@Composable
private fun Modifier.tapped(on: Boolean = true, middle: Boolean = false): Modifier {
    if (!on) return this
    val beat by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse))
    return drawWithContent {
        drawContent()
        val round = (13 + 4 * beat).dp.toPx()
        val finger = when {
            middle -> center
            size.width < 40.dp.toPx() -> center + Offset(4.dp.toPx(), 0f)
            else -> Offset(size.width - 12.dp.toPx(), size.height)
        }
        drawCircle(Band.coin.copy(alpha = 0.25f), round, finger)
        drawCircle(Band.coin, round, finger, style = Stroke(2.5.dp.toPx()))
    }
}

@Composable
private fun Title(@StringRes text: Int) = Text(stringResource(text), Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 6.dp), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1)

@Composable
private fun Thing(@DrawableRes icon: Int, text: String, taka: Int? = null, tapped: Boolean = false) = Column {
    Row(Modifier.fillMaxWidth().height(46.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Glyph(icon, null, Modifier.size(20.dp), colours.accText)
        Text(text, Modifier.weight(1f), fontSize = 15.sp, lineHeight = 20.sp, maxLines = 1)
        if (taka != null) Text(Money(taka * 100L).text(lang), fontSize = 15.sp, fontWeight = FontWeight.Medium)
        Glyph(R.drawable.ic_right, null, Modifier.tapped(tapped).size(14.dp), colours.ink3)
    }
    HorizontalDivider(Modifier.padding(horizontal = 18.dp), color = colours.rule)
}

/** A sheet's top with an amount on it. */
@Composable
private fun Sum(taka: Int) = Box(Modifier.fillMaxWidth().background(Band.back).waves().padding(horizontal = 18.dp, vertical = 10.dp)) {
    Text(Money(taka * 100L).text(lang), color = Band.ink, style = Reading.copy(fontSize = 30.sp, lineHeight = 38.sp))
}

@Composable
private fun Tiles(vararg of: Pair<Int, Int>, tapped: Int) = Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
    of.toList().chunked(2).forEachIndexed { r, row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEachIndexed { i, (icon, name) ->
                Column(
                    Modifier.weight(1f).tapped(r * 2 + i == tapped).height(70.dp).border(1.dp, colours.rule2, RoundedCornerShape(11.dp)).padding(horizontal = 6.dp),
                    Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Glyph(icon, null, Modifier.size(20.dp), colours.accText)
                    Text(stringResource(name), fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun Typed(text: String, tapped: Boolean = false) = Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().tapped(tapped).height(44.dp).background(colours.raised, RoundedCornerShape(11.dp)).border(1.dp, colours.ink3, RoundedCornerShape(11.dp)).padding(horizontal = 12.dp), Alignment.CenterStart) {
    Text(text, fontSize = 15.sp, maxLines = 1)
}

@Composable
private fun Wide(@StringRes text: Int, tapped: Boolean) = Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().tapped(tapped).height(44.dp).background(colours.acc, RoundedCornerShape(11.dp)), Alignment.Center) {
    Text(stringResource(text), color = colours.onAcc, fontSize = 15.sp, fontWeight = FontWeight.Medium)
}

/** The button a page ends with. */
@Composable
private fun ColumnScope.Foot(@StringRes text: Int, tapped: Boolean = true) {
    Spacer(Modifier.weight(1f))
    Wide(text, tapped)
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.Floating(@StringRes text: Int) {
    Spacer(Modifier.weight(1f))
    Row(Modifier.align(Alignment.End).padding(end = 14.dp, bottom = 12.dp).tapped().background(colours.acc, RoundedCornerShape(13.dp)).padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Glyph(R.drawable.ic_plus, null, Modifier.size(16.dp), colours.onAcc)
        Text(stringResource(text), color = colours.onAcc, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    }
}

/** The app's tabs at the foot, with [on] open and the dot on Entries. [Floating] over them pushes them down already. */
@Composable
private fun ColumnScope.Tabs(on: Int, tapped: Int = -1, push: Boolean = true) {
    if (push) Spacer(Modifier.weight(1f))
    HorizontalDivider(color = colours.rule)
    Row(Modifier.fillMaxWidth()) {
        listOf(R.drawable.ic_home to R.string.tab_home, R.drawable.ic_entries to R.string.tab_entries, R.drawable.ic_plan to R.string.tab_plan, R.drawable.ic_people to R.string.tab_people).forEachIndexed { i, (icon, name) ->
            Column(Modifier.weight(1f).tapped(i == tapped, middle = true).height(54.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Box {
                    Glyph(icon, null, Modifier.size(20.dp), if (i == on) colours.accText else colours.ink3)
                    if (i == 1) Spacer(Modifier.align(Alignment.TopEnd).offset(4.dp, (-1).dp).size(6.dp).background(colours.short, CircleShape))
                }
                Text(stringResource(name), color = if (i == on) colours.accText else colours.ink2, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
            }
        }
    }
}
