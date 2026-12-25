package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import io.github.wahidalways.takakothay.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomePlace : NavKey
@Serializable data object EntriesPlace : NavKey
@Serializable data object PlanPlace : NavKey
@Serializable data object PeoplePlace : NavKey

private enum class Tab(val place: NavKey, @param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    HOME(HomePlace, R.string.tab_home, R.drawable.ic_home),
    ENTRIES(EntriesPlace, R.string.tab_entries, R.drawable.ic_entries),
    PLAN(PlanPlace, R.string.tab_plan, R.drawable.ic_plan),
    PEOPLE(PeoplePlace, R.string.tab_people, R.drawable.ic_people),
}

internal fun fade() = ContentTransform(fadeIn(tween(200)), fadeOut(tween(200)))

/**
 * What a page can ask of the frame: open another page, go back, leave because what it showed is [gone], go to the tab's
 * first page, show [entries] on their tab, [cover] the tabs with its own bar, or do something [undoable]: what to say once it's done, doing it, and undoing it, or null when there's nothing to undo.
 * [bar] is how high the Undo bar stands, 0 without one.
 */
class Nav(
    val open: (NavKey) -> Unit, val back: () -> Unit, val gone: (NavKey) -> Unit, val top: () -> Unit, val entries: (EntriesView) -> Unit,
    val cover: (Boolean) -> Unit, val bar: () -> Int,
    val undoable: (done: String, act: suspend () -> Unit, back: (suspend () -> Unit)?) -> Unit,
)

/** The one Undo bar. The app keeps it, so it stays when you go to another page or turn the phone. */
class UndoBar(private val scope: CoroutineScope) {
    val host = SnackbarHostState()

    /** One after the other: the bar never says it's done before it is, and Undo never runs before what it undoes. */
    fun run(done: String, undo: String, act: suspend () -> Unit, back: (suspend () -> Unit)?) {
        scope.launch(Dispatchers.Main) {
            act()
            host.currentSnackbarData?.dismiss()
            if (host.showSnackbar(done, undo.takeIf { back != null }, duration = if (back == null) SnackbarDuration.Short else SnackbarDuration.Long) == SnackbarResult.ActionPerformed) back?.invoke()
        }
    }
}

/** A page is in a tab's stack at most once, so an entry, its See all and the same entry again can't pile up. */
internal fun MutableList<NavKey>.open(p: NavKey) {
    if (last() == p) return
    removeAll { it == p || p is SearchPlace && it is SearchPlace && it.query == p.query }
    add(p)
}

/** Takes [p] out wherever it is. A second call does nothing, where going back twice would take the page under it too. */
internal fun MutableList<NavKey>.gone(p: NavKey) { removeAll { it == p } }

internal fun MutableList<NavKey>.toTop() { while (size > 1) removeAt(lastIndex) }

/** No taps while this fades in or out. */
fun Modifier.settled(fading: AnimatedVisibilityScope): Modifier =
    settled(fading) { fading.transition.run { currentState != EnterExitState.Visible || targetState != EnterExitState.Visible } }

/** No taps while [moving]: a double tap's second tap would land on what just appeared, or go back twice. */
fun Modifier.settled(key: Any, moving: () -> Boolean): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (moving()) event.changes.forEach { it.consume() }
        }
    }
}

/** True for a moment after [what] changes, as when a window opens or closes: a double tap's second tap would land on what's there now. */
@Composable
internal fun justChanged(what: Any?): State<Boolean> = produceState(true, what) { value = true; delay(300); value = false }

private val Settled = NavEntryDecorator<NavKey> { page -> Box(Modifier.settled(LocalNavAnimatedContentScope.current)) { page.Content() } }

/** The app frame: 4 tabs, each with its own stack, and Settings behind the gear on top (07 section 5). Back from a tab goes Home. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Frame(
    undo: UndoBar, home: @Composable (Nav) -> Unit, category: @Composable (CategoryPlace, Nav) -> Unit, went: @Composable (WentPlace, Nav) -> Unit, entries: @Composable (EntriesView, (EntriesView) -> Unit, Nav) -> Unit,
    entry: @Composable (EntryPlace, Nav) -> Unit, search: @Composable (SearchPlace, Nav) -> Unit,
    hidden: @Composable (HiddenPlace, Nav) -> Unit, make: @Composable (MakePlace, Nav) -> Unit, count: @Composable (Nav) -> Unit, money: @Composable (Nav) -> Unit, plan: @Composable (Nav) -> Unit, split: @Composable (Nav) -> Unit, bill: @Composable (BillPlace, Nav) -> Unit, billForm: @Composable (BillFormPlace, Nav) -> Unit, daily: @Composable (DailyPlace, Nav) -> Unit, daysOff: @Composable (Nav) -> Unit, people: @Composable (Nav) -> Unit, settings: @Composable (SettingsPlace, Nav) -> Unit,
    /** A page a notification asked for, once. */
    asked: NavKey? = null, onAsked: () -> Unit = {},
    /** The tabs where something waits for you: a dot, instead of a card on Home (owner, 25 Dec). */
    waiting: Set<NavKey> = emptySet(),
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val stacks = Tab.entries.associateWith { rememberNavBackStack(it.place) }
    val stack = stacks.getValue(tab)
    val back = { if (stack.size > 1) stack.removeAt(stack.lastIndex) else tab = Tab.HOME }

    // Kept here, so Home can open the tab on a part of it
    var view by rememberSaveable { mutableStateOf(EntriesView()) }
    val showEntries = { v: EntriesView ->
        view = v
        stacks.getValue(Tab.ENTRIES).toTop()
        // Asked from Settings, or that tab would open on Settings next time
        stack.removeAll { it is SettingsPlace }
        tab = Tab.ENTRIES
    }
    var covered by remember { mutableStateOf(false) }
    var barHeight by remember { mutableIntStateOf(0) }
    val undoText = stringResource(R.string.undo)
    val nav = Nav({ stack.open(it) }, { back() }, { stack.gone(it) }, { stack.toTop() }, showEntries, { covered = it }, { barHeight }) { done, act, undone -> undo.run(done, undoText, act, undone) }

    LaunchedEffect(asked) { if (asked != null) { stack.open(asked); onAsked() } }

    val places = entryProvider<NavKey> {
        entry<HomePlace> { home(nav) }
        entry<CategoryPlace> { category(it, nav) }
        entry<WentPlace> { went(it, nav) }
        entry<EntriesPlace> { entries(view, { view = it }, nav) }
        entry<EntryPlace> { entry(it, nav) }
        entry<SearchPlace> { search(it, nav) }
        entry<HiddenPlace> { hidden(it, nav) }
        entry<MakePlace> { make(it, nav) }
        entry<CountPlace> { count(nav) }
        entry<MoneyPlace> { money(nav) }
        entry<PlanPlace> { plan(nav) }
        entry<SplitPlace> { split(nav) }
        entry<BillPlace> { bill(it, nav) }
        entry<BillFormPlace> { billForm(it, nav) }
        entry<DailyPlace> { daily(it, nav) }
        entry<DaysOffPlace> { daysOff(nav) }
        entry<PeoplePlace> { people(nav) }
        entry<SettingsPlace> { settings(it, nav) }
    }
    val shown = stacks.mapValues { (_, s) -> rememberDecoratedNavEntries(s, listOf(rememberSaveableStateHolderNavEntryDecorator(), Settled), places) }

    // While typing, the keyboard sits where the tabs are
    val tabs = (stack.size == 1 || stack.last() is SearchPlace) && !covered && !WindowInsets.isImeVisible
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            NavDisplay(
                entries = (if (tab == Tab.HOME) emptyList() else shown.getValue(Tab.HOME)) + shown.getValue(tab),
                transitionSpec = { fade() }, popTransitionSpec = { fade() }, predictivePopTransitionSpec = { fade() },
                onBack = { back() },
            )
            // Without the tabs it stands as high, clear of a selection's bar and of a form's Save
            val lift = if (tabs) Modifier else Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(bottom = 64.dp)
            SnackbarHost(undo.host, Modifier.align(Alignment.BottomCenter).then(lift).onSizeChanged { barHeight = it.height }) {
                Snackbar(it, shape = RoundedCornerShape(8.dp), containerColor = colours.inv, contentColor = colours.onInv, actionColor = colours.accInv)
            }
        }
        // The tab you're on goes back to its first page
        if (tabs) TabBar(tab, waiting) { if (it == tab) stack.toTop() else tab = it }
    }
}

@Composable
fun SettingsButton(nav: Nav, tint: Color = colours.ink2) = IconButton({ nav.open(SettingsPlace()) }) { Glyph(R.drawable.ic_settings, stringResource(R.string.settings), Modifier.size(20.dp), tint) }

/** `.tabs` */
@Composable
private fun TabBar(chosen: Tab, waiting: Set<NavKey>, onChoose: (Tab) -> Unit) = Column(Modifier.background(colours.nav).windowInsetsPadding(WindowInsets.navigationBars)) {
    HorizontalDivider(color = colours.rule)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        Tab.entries.forEach { t ->
            val on = t == chosen
            val waits = if (t.place in waiting) stringResource(R.string.needs_look) else null
            // A tap shows round the icon, not on the whole square
            val taps = remember { MutableInteractionSource() }
            Column(
                Modifier.weight(1f).selectable(on, taps, null, role = Role.Tab) { onChoose(t) }.semantics { if (waits != null) contentDescription = waits }.heightIn(min = 68.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.clip(CircleShape).indication(taps, LocalIndication.current).padding(horizontal = 18.dp, vertical = 4.dp)) {
                    Glyph(t.icon, null, Modifier.size(24.dp), if (on) colours.accText else colours.ink3)
                    if (waits != null) Box(Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp).size(8.dp).background(colours.short, CircleShape))
                }
                Text(
                    stringResource(t.title), style = MaterialTheme.typography.bodySmall, maxLines = 1,
                    autoSize = TextAutoSize.StepBased(8.sp, 13.sp), // a quarter of the width is little at the largest font (Q8)
                    color = if (on) colours.accText else colours.ink2, fontWeight = if (on) FontWeight.Medium else null,
                )
            }
        }
    }
}
