package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.navigation3.scene.Scene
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

/** Marks a tab's first page. */
private val FIRST = mapOf<String, Any>("first" to true)

/** The first page of the tab this is in. */
private fun Scene<NavKey>.tab() = (previousEntries + entries).lastOrNull { "first" in it.metadata }?.contentKey

private typealias Going = AnimatedContentTransitionScope<Scene<NavKey>>

// Only the page on top moves, over one that stays as it is: half the drawing of two that fade, and nothing shines through.
// Quick at first and slow at the end, so it's there almost at once. A tab only fades: it's beside, not further in.
private fun Going.further() = ContentTransform(
    if (initialState.tab() == targetState.tab()) slideInHorizontally(tween(240, easing = LinearOutSlowInEasing)) { it / 10 } + fadeIn(tween(160, easing = LinearOutSlowInEasing)) else fadeIn(tween(200, easing = LinearOutSlowInEasing)),
    ExitTransition.KeepUntilTransitionsFinished,
)

private fun Going.backAgain() = ContentTransform(
    EnterTransition.None,
    if (initialState.tab() == targetState.tab()) slideOutHorizontally(tween(200, easing = FastOutLinearInEasing)) { it / 10 } + fadeOut(tween(200)) else fadeOut(tween(200, easing = LinearOutSlowInEasing)),
)

/**
 * What a page can ask of the frame: open another page, go back, leave because what it showed is [gone], go to the tab's
 * first page, show [entries] on their tab, [cover] the tabs with its own bar, or do something [undoable]: what to say once it's done, doing it, and undoing it, or null when there's nothing to undo.
 * [bar] is how high the Undo bar stands, 0 without one. [feet] is how high what's pinned under a page is, see [foot].
 */
class Nav(
    val open: (NavKey) -> Unit, val back: () -> Unit, val gone: (NavKey) -> Unit, val top: () -> Unit, val entries: (EntriesView) -> Unit,
    val cover: (Boolean) -> Unit, val bar: () -> Int, val feet: MutableMap<Any, Int>, val tour: Tour,
    val undoable: (done: String, act: suspend () -> Unit, back: (suspend () -> Unit)?) -> Unit,
    /** [undoable], with something else to do about it beside Undo. */
    val undoableOr: (done: String, also: Pair<String, suspend () -> Unit>, act: suspend () -> Unit, back: suspend () -> Unit) -> Unit,
)

/** What's pinned under a page. The Undo bar stands over it, so it never moves (owner, 26 Dec). */
@Composable
internal fun Modifier.foot(nav: Nav): Modifier {
    val me = remember { Any() }
    DisposableEffect(me) { onDispose { nav.feet.remove(me) } }
    return onSizeChanged { nav.feet[me] = it.height }
}

/** The one Undo bar. The app keeps it, so it stays when you go to another page or turn the phone. */
class UndoBar(private val scope: CoroutineScope) {
    val host = SnackbarHostState()

    /** One after the other: the bar never says it's done before it is, and Undo never runs before what it undoes. */
    fun run(done: String, undo: String, act: suspend () -> Unit, also: Pair<String, suspend () -> Unit>? = null, back: (suspend () -> Unit)?) {
        scope.launch(Dispatchers.Main) {
            act()
            host.currentSnackbarData?.dismiss()
            if (also != null) {
                var chose = false
                val result = host.showSnackbar(TwoWays(done, undo, also.first) { chose = true })
                if (result == SnackbarResult.ActionPerformed) back?.invoke() else if (chose) also.second()
            } else if (host.showSnackbar(done, undo.takeIf { back != null }, duration = if (back == null) SnackbarDuration.Short else SnackbarDuration.Long) == SnackbarResult.ActionPerformed) back?.invoke()
        }
    }
}

/** The Undo bar with one more thing to do on it. */
private class TwoWays(override val message: String, override val actionLabel: String, val also: String, val onAlso: () -> Unit) : SnackbarVisuals {
    override val duration = SnackbarDuration.Long
    override val withDismissAction = false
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

private val Settled = NavEntryDecorator<NavKey> { page ->
    val fading = LocalNavAnimatedContentScope.current
    val paper = colours.page
    // Its own paper only while it moves: a still page has the app's behind it
    Box(Modifier.settled(fading).drawBehind { if (fading.transition.isRunning) drawRect(paper) }) { page.Content() }
}

/** The app frame: 4 tabs, each with its own stack, and Settings behind the gear on top (07 section 5). Back from a tab goes Home. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Frame(
    undo: UndoBar, tour: Tour, home: @Composable (Nav) -> Unit, category: @Composable (CategoryPlace, Nav) -> Unit, went: @Composable (WentPlace, Nav) -> Unit, entries: @Composable (EntriesView, (EntriesView) -> Unit, Nav) -> Unit,
    entry: @Composable (EntryPlace, Nav) -> Unit, look: @Composable (LookPlace, Nav) -> Unit, looks: @Composable (LooksPlace, Nav) -> Unit, search: @Composable (SearchPlace, Nav) -> Unit,
    hidden: @Composable (HiddenPlace, Nav) -> Unit, make: @Composable (MakePlace, Nav) -> Unit, count: @Composable (Nav) -> Unit, money: @Composable (Nav) -> Unit, report: @Composable (Private, Nav) -> Unit, plan: @Composable (Nav) -> Unit, split: @Composable (SplitPlace, Nav) -> Unit, bill: @Composable (BillPlace, Nav) -> Unit, billForm: @Composable (BillFormPlace, Nav) -> Unit, daily: @Composable (DailyPlace, Nav) -> Unit, daysOff: @Composable (Nav) -> Unit, asks: @Composable (Nav) -> Unit, people: @Composable (Nav) -> Unit, loan: @Composable (LoanPlace, Nav) -> Unit, goal: @Composable (GoalPlace, Nav) -> Unit, goalForm: @Composable (GoalFormPlace, Nav) -> Unit, photo: @Composable (PhotoPlace, Nav) -> Unit, event: @Composable (EventPlace, Nav) -> Unit, receiver: @Composable (ReceiverPlace, Nav) -> Unit, settings: @Composable (SettingsPlace, Nav) -> Unit,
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
    // How far the bar stands above the bottom of a page without the tabs
    var rise by remember { mutableIntStateOf(0) }
    val feet = remember { mutableStateMapOf<Any, Int>() }
    val undoText = stringResource(R.string.undo)
    // The Plan and People are tabs of their own, wherever they're asked for
    val show = { p: NavKey ->
        val to = Tab.entries.firstOrNull { it.place == p && (it == Tab.PLAN || it == Tab.PEOPLE) }
        if (to != null) {
            stacks.getValue(to).toTop()
            stack.removeAll { it is SettingsPlace }
            tab = to
        } else stack.open(p)
    }
    LaunchedEffect(tour.on) { if (tour.on) { stacks.getValue(Tab.HOME).toTop(); stack.removeAll { it is SettingsPlace }; tab = Tab.HOME } }
    val nav = Nav(show, { back() }, { stack.gone(it) }, { stack.toTop() }, showEntries, { covered = it }, { if (barHeight == 0) 0 else barHeight + rise }, feet, tour, { done, act, undone -> undo.run(done, undoText, act, back = undone) }) { done, also, act, undone -> undo.run(done, undoText, act, also, undone) }

    LaunchedEffect(asked) { if (asked != null) { show(asked); onAsked() } }

    val places = entryProvider<NavKey> {
        entry<HomePlace>(metadata = FIRST) { home(nav) }
        entry<CategoryPlace> { category(it, nav) }
        entry<WentPlace> { went(it, nav) }
        entry<EntriesPlace>(metadata = FIRST) { entries(view, { view = it }, nav) }
        entry<EntryPlace> { entry(it, nav) }
        entry<LookPlace> { look(it, nav) }
        entry<LooksPlace> { looks(it, nav) }
        entry<SearchPlace> { search(it, nav) }
        entry<HiddenPlace> { hidden(it, nav) }
        entry<MakePlace> { make(it, nav) }
        entry<CountPlace> { count(nav) }
        entry<MoneyPlace> { money(nav) }
        entry<ReportsPlace> { report(it, nav) }
        entry<ReportPlace> { report(it, nav) }
        entry<YearPlace> { report(it, nav) }
        entry<NextPlanPlace> { report(it, nav) }
        entry<WeekPlace> { report(it, nav) }
        entry<PlanPlace>(metadata = FIRST) { plan(nav) }
        entry<SplitPlace> { split(it, nav) }
        entry<BillPlace> { bill(it, nav) }
        entry<BillFormPlace> { billForm(it, nav) }
        entry<DailyPlace> { daily(it, nav) }
        entry<DaysOffPlace> { daysOff(nav) }
        entry<AskPlace> { asks(nav) }
        entry<GoalPlace> { goal(it, nav) }
        entry<GoalFormPlace> { goalForm(it, nav) }
        entry<PhotoPlace> { photo(it, nav) }
        entry<EventPlace> { event(it, nav) }
        entry<ReceiverPlace> { receiver(it, nav) }
        entry<PeoplePlace>(metadata = FIRST) { people(nav) }
        entry<LoanPlace> { loan(it, nav) }
        entry<SettingsPlace> { settings(it, nav) }
    }
    val shown = stacks.mapValues { (_, s) -> rememberDecoratedNavEntries(s, listOf(rememberSaveableStateHolderNavEntryDecorator(), Settled), places) }

    // While typing, the keyboard sits where the tabs are
    val tabs = (stack.size == 1 || stack.last() is SearchPlace) && !covered && !WindowInsets.isImeVisible
    val high = with(LocalDensity.current) { 64.dp.roundToPx() }
    // Two pages can be up while one turns into the other
    val foot = if (tabs || WindowInsets.isImeVisible) 0 else feet.values.maxOrNull() ?: 0
    SideEffect { rise = if (tabs || foot > 0) 0 else high }
    // Under the tour's cover a screen reader finds only the tour
    Column(Modifier.fillMaxSize().then(if (tour.on) Modifier.clearAndSetSemantics {} else Modifier)) {
        Box(Modifier.weight(1f)) {
            NavDisplay(
                entries = (if (tab == Tab.HOME) emptyList() else shown.getValue(Tab.HOME)) + shown.getValue(tab),
                transitionSpec = { further() }, popTransitionSpec = { backAgain() }, predictivePopTransitionSpec = { backAgain() },
                onBack = { back() },
            )
            // Without the tabs it stands as high, clear of a selection's bar and of a form's Save
            val lift = if (tabs) Modifier else if (foot > 0) Modifier.padding(bottom = with(LocalDensity.current) { foot.toDp() }) else Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(bottom = 64.dp)
            SnackbarHost(undo.host, Modifier.align(Alignment.BottomCenter).then(lift).onSizeChanged { barHeight = it.height }) {
                val two = it.visuals as? TwoWays
                if (two == null) Snackbar(it, shape = RoundedCornerShape(8.dp), containerColor = colours.inv, contentColor = colours.onInv, actionColor = colours.accInv)
                else Snackbar(Modifier.padding(12.dp), shape = RoundedCornerShape(8.dp), containerColor = colours.inv, contentColor = colours.onInv, actionOnNewLine = true, action = {
                    FlowRow(horizontalArrangement = Arrangement.End) {
                        TextButton({ two.onAlso(); it.dismiss() }) { Text(two.also, color = colours.accInv) }
                        TextButton(it::performAction) { Text(two.actionLabel, color = colours.accInv) }
                    }
                }) { Text(two.message) }
            }
        }
        // The tab you're on goes back to its first page
        if (tabs) TabBar(tab, waiting, tour) { if (it == tab) stack.toTop() else tab = it }
    }
}

@Composable
fun SettingsButton(nav: Nav, tint: Color = colours.ink2) = IconButton({ nav.open(SettingsPlace()) }) { Glyph(R.drawable.ic_settings, stringResource(R.string.settings), Modifier.size(20.dp), tint) }

/** `.tabs` */
@Composable
private fun TabBar(chosen: Tab, waiting: Set<NavKey>, tour: Tour, onChoose: (Tab) -> Unit) = Column(Modifier.background(colours.nav).windowInsetsPadding(WindowInsets.navigationBars)) {
    HorizontalDivider(color = colours.rule)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        Tab.entries.forEach { t ->
            val on = t == chosen
            val waits = if (t.place in waiting) stringResource(R.string.needs_look) else null
            // No shade under a tap: the colour and the bolder name say it (owner, 26 Dec)
            Column(
                Modifier.weight(1f).then(if (t == Tab.ENTRIES) Modifier.spot(tour, Spot.DOT) else Modifier).selectable(on, null, null, role = Role.Tab) { onChoose(t) }.semantics { if (waits != null) contentDescription = waits }.heightIn(min = 68.dp).padding(horizontal = 4.dp, vertical = 6.dp),
                Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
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
