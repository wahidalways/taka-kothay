package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.wahidalways.takakothay.R
import kotlinx.serialization.Serializable

@Serializable data object HomePlace : NavKey
@Serializable data object EntriesPlace : NavKey
@Serializable data object PlanPlace : NavKey
@Serializable data object PeoplePlace : NavKey
@Serializable data object SettingsPlace : NavKey

private enum class Tab(val place: NavKey, @param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    HOME(HomePlace, R.string.tab_home, R.drawable.ic_home),
    ENTRIES(EntriesPlace, R.string.tab_entries, R.drawable.ic_entries),
    PLAN(PlanPlace, R.string.tab_plan, R.drawable.ic_plan),
    PEOPLE(PeoplePlace, R.string.tab_people, R.drawable.ic_people),
}

private fun fade() = ContentTransform(fadeIn(tween(200)), fadeOut(tween(200)))

/** What a tab's screen can ask of the frame: open a page over the tabs, go back, open Settings, or cover the tabs with its own bar. */
class Nav(val open: (NavKey) -> Unit, val back: () -> Unit, val settings: () -> Unit, val cover: (Boolean) -> Unit)

/** The app frame: 4 tabs, each with its own stack, and Settings behind the gear on top (07 section 5). Back from a tab goes Home. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Frame(
    home: @Composable () -> Unit, entries: @Composable (Nav) -> Unit, hidden: @Composable (HiddenPlace, Nav) -> Unit, make: @Composable (MakePlace, Nav) -> Unit,
    settings: @Composable () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val stacks = Tab.entries.associateWith { rememberNavBackStack(it.place) }
    val stack = stacks.getValue(tab)
    val back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else tab = Tab.HOME }

    var covered by remember { mutableStateOf(false) }
    // A second quick tap on the same row or button opens nothing twice
    val nav = Nav({ if (stack.last() != it) stack.add(it) }, { back() }, { if (stack.last() != SettingsPlace) stack.add(SettingsPlace) }, { covered = it })

    @Composable
    fun page(tab: Tab, content: @Composable () -> Unit) = Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(tab.title)) {
            IconButton(nav.settings) { Glyph(R.drawable.ic_settings, stringResource(R.string.settings), Modifier.size(20.dp)) }
        }
        content()
    }
    val places = entryProvider<NavKey> {
        entry<HomePlace> { page(Tab.HOME, home) }
        entry<EntriesPlace> { entries(nav) }
        entry<HiddenPlace> { hidden(it, nav) }
        entry<MakePlace> { make(it, nav) }
        entry<PlanPlace> { page(Tab.PLAN) { Later() } }
        entry<PeoplePlace> { page(Tab.PEOPLE) { Later() } }
        entry<SettingsPlace> {
            Column(Modifier.fillMaxSize()) {
                TopBar(stringResource(R.string.settings), onBack = { back() })
                settings()
            }
        }
    }
    val shown = stacks.mapValues { (_, s) -> rememberDecoratedNavEntries(s, listOf(rememberSaveableStateHolderNavEntryDecorator()), places) }

    Column(Modifier.fillMaxSize()) {
        NavDisplay(
            entries = (if (tab == Tab.HOME) emptyList() else shown.getValue(Tab.HOME)) + shown.getValue(tab),
            modifier = Modifier.weight(1f),
            transitionSpec = { fade() }, popTransitionSpec = { fade() }, predictivePopTransitionSpec = { fade() },
            onBack = { back() },
        )
        // While typing, the keyboard sits where the tabs are
        if (stack.size == 1 && !covered && !WindowInsets.isImeVisible) TabBar(tab) { tab = it }
    }
}

/** `.tabs` */
@Composable
private fun TabBar(chosen: Tab, onChoose: (Tab) -> Unit) = Column(Modifier.background(colours.nav).windowInsetsPadding(WindowInsets.navigationBars)) {
    HorizontalDivider(color = colours.rule)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        Tab.entries.forEach { t ->
            val on = t == chosen
            Column(
                Modifier.weight(1f).selectable(on, role = Role.Tab) { onChoose(t) }.heightIn(min = 64.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp, 28.dp).background(if (on) colours.accCtr else colours.nav, RoundedCornerShape(14.dp)), Alignment.Center) {
                    Glyph(t.icon, null, Modifier.size(20.dp), if (on) colours.onAccCtr else colours.ink2)
                }
                Text(
                    stringResource(t.title), style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    autoSize = TextAutoSize.StepBased(8.sp, 12.sp), // a quarter of the width is little at the largest font (Q8)
                    color = if (on) colours.ink else colours.ink2, fontWeight = if (on) FontWeight.Medium else null,
                )
            }
        }
    }
}
