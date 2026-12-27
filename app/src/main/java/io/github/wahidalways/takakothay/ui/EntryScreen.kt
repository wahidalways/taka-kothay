package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.fromCount
import io.github.wahidalways.takakothay.core.hasCategory
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.salaryMonth
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Answered
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.EntryParts
import io.github.wahidalways.takakothay.data.EntryRow
import io.github.wahidalways.takakothay.data.LoanNoteRow
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.data.PersonRow
import io.github.wahidalways.takakothay.data.Photos
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.WITH_PEOPLE
import io.github.wahidalways.takakothay.data.addCash
import io.github.wahidalways.takakothay.data.earlierToTag
import io.github.wahidalways.takakothay.data.joinOwn
import io.github.wahidalways.takakothay.data.maybeSalary
import io.github.wahidalways.takakothay.data.nameLoan
import io.github.wahidalways.takakothay.data.nameNumber
import io.github.wahidalways.takakothay.data.notLoan
import io.github.wahidalways.takakothay.data.notSalary
import io.github.wahidalways.takakothay.data.ownMatches
import io.github.wahidalways.takakothay.data.pick
import io.github.wahidalways.takakothay.data.putBack
import io.github.wahidalways.takakothay.data.putSharesBack
import io.github.wahidalways.takakothay.data.setAlwaysOwn
import io.github.wahidalways.takakothay.data.setDeleted
import io.github.wahidalways.takakothay.data.setHidden
import io.github.wahidalways.takakothay.data.setIncome
import io.github.wahidalways.takakothay.data.setLoan
import io.github.wahidalways.takakothay.data.setPaidBack
import io.github.wahidalways.takakothay.data.setRefund
import io.github.wahidalways.takakothay.data.setReturn
import io.github.wahidalways.takakothay.data.setSalary
import io.github.wahidalways.takakothay.data.setTransfer
import io.github.wahidalways.takakothay.data.setUncounted
import io.github.wahidalways.takakothay.data.split
import io.github.wahidalways.takakothay.data.tag
import io.github.wahidalways.takakothay.data.unjoin
import io.github.wahidalways.takakothay.sms.Sender
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** One entry's page (R20). */
@Serializable
data class EntryPlace(val id: Long) : NavKey

private enum class Ask { CATEGORY, WHICH, EARLIER, NAME, EDIT, OWN, ALWAYS, WHO, REFUND, SALARY, RETURN, PROFIT, AGAIN, NOTE, SHARE, DELETE, TAKA, PHOTO, EVENT, WHOM }

/** The ones that ask what the money was: closed when it turns out to be something else. */
private val ABOUT = setOf(Ask.CATEGORY, Ask.WHICH, Ask.EARLIER)

/** The entry's page as one of the things to look at (design/mockups/receipt-note-6): only its question, [moves] at its foot, and [onDone] once it's answered or gone. */
class EntryStep(val moves: Moves, val onDone: () -> Unit)

/**
 * design/mockups/entry-note (owner, 25 Dec): the slip on the note's green, up to two things to do and for whom it was
 * under it, and the rest in the menu. Its SMS is behind a button at the top, and its note, event (R55) and photo (R41)
 * are at the foot, both always in the same place (owner, 26 Dec).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntryScreen(data: EntriesData, place: EntryPlace, senders: Map<String, Sender>, db: AppDb, scope: CoroutineScope, nav: Nav, step: EntryStep? = null) = Column(Modifier.fillMaxSize().background(colours.nav)) {
    val name = if (step == null) "" else stringResource(R.string.needs_look)
    val scroll = rememberScrollState()
    // Read together, or joining a pair would show its other half until the list catches up. With when cash was last counted
    val (sides, lines, counted) = produceState<Triple<List<EntryParts>, List<EntryLine>, Long>?>(null, place, data) {
        value = Triple(db.dao().entryParts(place.id), data.lines, db.dao().cashCounts().firstOrNull()?.countedAt ?: 0)
    }.value ?: return@Column NoteBar(name, null, nav, false, {}) {}
    // Deleted here, or gone for good since
    LaunchedEffect(sides.isEmpty()) { if (sides.isEmpty()) { if (step == null) nav.gone(place) else step.onDone() } }
    // The list's own line, so both say the same. A pair's is its debit, whichever side was opened
    val e = lines.firstOrNull { l -> sides.any { it.entry.id == l.id } } ?: return@Column NoteBar(name, null, nav, false, {}) {}
    val main = sides.first { it.entry.id == e.id }
    val receiver = main.receiver
    val rule = main.rule?.takeIf { it.deletedAt == null }
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val page = rememberCoroutineScope()

    val spent = hasCategory(e.countAs, e.type)
    val shown = e.hiddenAt == null
    // Changed to something else, a hidden salary would show its amount
    val guard = guard(Secret.SALARY.takeIf { e.maybeSalary })
    val edit = guard(texts.secret(e) ?: Secret.ALL)
    val away = texts.away(e)
    // What shows its amount on the way
    val seeing = guard(Secret.ACCOUNT.takeIf { away })
    var ask by rememberSaveable { mutableStateOf<Ask?>(null) }
    var chosen by rememberSaveable { mutableStateOf(0L) }
    // The plan's part you're typing cash for
    var giving by rememberSaveable { mutableStateOf<Long?>(null) }
    val inCash = data.accounts.any { it.id == e.accountId && it.kind == "cash" }
    // Money sent, or that came in, which only you know the reason of. Asked until answered, and again when you change it
    val personal = shown && !e.paired && e.countAs != CountAs.TRANSFER && e.type in PERSONAL
    var again by rememberSaveable { mutableStateOf(false) }
    val asking = personal && (e.waits || again)
    // While a question is open, a new SMS can make this half of a pair
    LaunchedEffect(spent, personal) { if (!spent && !personal && ask in ABOUT) ask = null }
    // Answered, and with it what the answer still asked
    if (step != null) LaunchedEffect(asking, ask) { if (!asking && ask == null) step.onDone() }
    val owed = data.owed
    val closing by justChanged(ask)
    fun pick(category: Long) {
        ask = null
        again = false
        if (category == e.categoryId) return
        chosen = category
        if (rule != null && rule.categoryId != category) ask = Ask.WHICH else {
            scope.launch { db.pick(e.id, category) }
            // Also when the rule says so already but this one was untagged: No to the earlier ones once isn't No for good
            if (receiver != null && (rule == null || e.categoryId == null)) ask = Ask.EARLIER
        }
    }

    val loanSaved = stringResource(R.string.loan_saved)
    val incomeSaved = receiver?.let { stringResource(R.string.income_saved, e.who.orEmpty()) } ?: stringResource(R.string.income_saved_one)
    val heldSaved = stringResource(R.string.held_saved)
    val uncounted = stringResource(R.string.uncounted_saved)
    val mineAgain = stringResource(R.string.for_someone_off)
    val refundSaved = stringResource(R.string.refund_saved)
    val returnSaved = stringResource(R.string.return_saved)
    val salarySaved = stringResource(R.string.salary_saved)
    val salaryOff = stringResource(R.string.salary_off)
    fun answer(done: String, save: suspend () -> Answered) {
        again = false
        var before = Answered(emptyList())
        nav.undoable(done, { before = save() }) { db.putBack(before) }
    }
    fun returned(own: Long) { ask = null; answer(returnSaved) { db.setReturn(e.id, own) } }
    fun salary(sure: Boolean = false) { if (!sure && data.salaryAgain(e)) ask = Ask.AGAIN else { ask = null; answer(salarySaved) { db.setSalary(e.id) } } }
    // Saved at once: who it was can be said after, or never (owner, 25 Dec)
    fun loan(side: LoanSide) = answer(loanSaved) { db.setLoan(e.id, side) }
    // Someone gave it to you to send on (R77). Whose it is shows when you send it, so that's asked at once, and may stay open
    fun theirs() {
        answer(heldSaved) { db.setLoan(e.id, LoanSide.HELD) }
        if (receiver?.personId == null) ask = Ask.WHO
    }
    fun from(d: Debt) = answer(heldSaved) { db.setLoan(e.id, d.kept, on = d.id) }
    val debt = data.debts.firstOrNull { it.id == e.loanId }
    fun name(who: String) {
        ask = null
        if (debt != null && who != debt.who) scope.launch { if (debt.who == null) db.nameLoan(debt.id, who) else db.setLoan(e.id, debt.kept, who) }
    }

    val canRemember = receiver != null && main.entry.type in WITH_PEOPLE && PHONE_NUMBER.containsMatchIn(receiver.key)
    // Joined with its other half, the page shows that one's receiver
    var asked by rememberSaveable { mutableStateOf(0L) }
    val ownSaved = stringResource(R.string.own_saved)
    val ownOff = stringResource(R.string.own_off_done)
    fun always(id: Long, on: Boolean) {
        var before = Answered(emptyList())
        nav.undoable(if (on) ownSaved else ownOff, { before = db.setAlwaysOwn(id, on) }) { db.putBack(before) }
    }
    val alone = stringResource(R.string.move_done)
    val joined = stringResource(R.string.own_joined)
    fun join(other: EntryRow?) {
        again = false
        var before = emptyList<EntryRow>()
        // Asked once: what you say is remembered for that number
        if (receiver != null && receiver.own == null && canRemember) { asked = receiver.id; ask = Ask.ALWAYS }
        nav.undoable(other?.let { joined.format(texts.account(it.accountId), texts.at(it.occurredAt, today)) } ?: alone, { before = db.joinOwn(e.id, other?.id) }) { db.unjoin(before) }
    }
    // One that fits joins at once, and anything less sure is yours to pick
    fun own() {
        page.launch {
            val matches = db.ownMatches(e.id)
            val same = matches.filter { it.amountMinor == e.amountMinor }
            if (matches.isEmpty() || same.size == 1) join(same.singleOrNull()) else ask = Ask.OWN
        }
    }

    val splitOn = e.splitMinor > 0
    val canSplit = shown && spent && !e.waits && !e.paired && !e.saved && e.direction == Direction.OUT && e.currency == Money.BDT && e.amountMinor >= 200
    var splitting by rememberSaveable { mutableStateOf(false) }
    // What the others owe while you're choosing, before it's saved
    var theirs by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(canSplit) { if (!canSplit) splitting = false }
    val was = produceState<List<Share>?>(null, e.id, data) {
        val who = db.dao().loans().first().associate { it.id to it.who }
        value = db.dao().sharesOf(e.id).map { Share(who[it.loanId], it.amountMinor) }
    }.value
    // That part was out of what they gave you, so it isn't coming back
    val sharedTheirs = splitOn && data.debts.any { d -> d.held && d.moves.any { it.note?.entryId == e.id } }
    val known = produceState<List<String>?>(null) {
        // Who owes you now is most likely who you eat out with
        value = (data.debts.sortedByDescending { it.moves.first().at }.mapNotNull { it.who } + db.dao().people().map { it.name }).distinct()
    }.value
    val splitSaved = stringResource(R.string.split_saved)
    val splitGone = stringResource(R.string.split_gone)
    fun split(shares: List<Share>) {
        splitting = false
        var before = emptyList<LoanNoteRow>()
        nav.undoable(if (shares.isEmpty()) splitGone else splitSaved, { before = db.split(e.id, shares.map { it.who to it.minor }) }) { db.putSharesBack(e.id, before) }
    }

    val number = receiver != null && texts.byWho(e) && PHONE_NUMBER.containsMatchIn(receiver.key)
    val sms = sides.mapNotNull { it.sms }
    val theirLoan = e.countAs == CountAs.LOAN
    val between = e.countAs == CountAs.TRANSFER
    // Money you lent or borrowed says so in a row of its own, with "I got it back" under it (owner, 26 Dec)
    val owing = debt?.takeIf { shown && !asking && theirLoan && !it.held && e.direction == it.side.given && step == null }
    var repaying by rememberSaveable { mutableStateOf(false) }
    val salaryFor = e.salaryMonth
    val hidden = stringResource(R.string.hidden_done)
    val context = LocalContext.current
    val photo = produceState<File?>(null, main.entry.photoFile) { value = withContext(Dispatchers.IO) { Photos(context.filesDir).file(main.entry.photoFile) } }.value
    val addPhoto = photoAdder(db, main.entry.id, photo != null, nav)
    fun extra(which: Ask) = if (which != Ask.PHOTO || photo == null) ask = which else seeing { nav.open(PhotoPlace(main.entry.id)) }
    val more = if (!shown) emptyList() else buildList<Triple<Int, Int, () -> Unit>> {
        // A pair comes apart first, or its two sides would differ. So does a split, as its shares are of this amount
        if (main.entry.source == "hand" && !e.paired && !theirLoan && !e.refund && !uncounted(e) && !splitOn && e.backMinor == null) add(R.drawable.ic_edit, R.string.edit_entry) {
            val smsId = main.entry.smsId
            edit { if (smsId == null && inCash) ask = Ask.EDIT else nav.open(MakePlace(smsId, e.id)) }
        }
        if (e.paidMinor != null && !splitOn && e.backMinor == null) add(R.drawable.ic_edit, R.string.abroad_change) { guard { ask = Ask.TAKA } }
        // Naming the loan names its number too
        if (number && (asking || debt == null || debt.who != null)) add(R.drawable.ic_tag, R.string.name_number) { ask = Ask.NAME }
        if (owing?.who != null) add(R.drawable.ic_people, R.string.loan_whose_change) { ask = Ask.WHO }
        if (!asking && personal && spent && !splitOn) add(R.drawable.ic_bag, R.string.what_was_this) { guard { again = true } }
        if (!asking && personal && e.countAs == CountAs.IN && !splitOn) if (e.isSalary) add(R.drawable.ic_in, R.string.not_salary) { guard { answer(salaryOff) { db.notSalary(e.id) } } } else add(R.drawable.ic_in, R.string.is_salary) { salary() }
        if (!asking && personal && salaryFor != null && data.way != MonthWay.CALENDAR) add(R.drawable.ic_plan, R.string.counts_for) { ask = Ask.SALARY }
        if (!asking && !personal && !theirLoan && canSwitch(e) && !splitOn) if (between) add(R.drawable.ic_wallet, R.string.not_between_own) { scope.launch { db.setTransfer(e.id, false) } } else add(R.drawable.ic_wallet, R.string.between_own) { own() }
        if (between && canRemember) add(R.drawable.ic_check, if (receiver.own == true) R.string.own_off else R.string.own_on) { always(receiver.id, receiver.own != true) }
        if (!e.type.fromCount) if (sms.isNotEmpty()) add(R.drawable.ic_hide, R.string.hide_entry) {
            splitting = false
            nav.undoable(hidden, { db.setHidden(setOf(e.id), System.currentTimeMillis()) }) { db.setHidden(setOf(e.id), null) }
            page.launch { scroll.animateScrollTo(0) } // where Show again now is
        } else add(R.drawable.ic_delete, R.string.delete) { ask = Ask.DELETE }
    }.let { all -> if (step == null) all else all.filter { it.second in LOOKING }.sortedBy { LOOKING.indexOf(it.second) } }

    var bar by remember { mutableIntStateOf(0) }
    // What the SMS says opens over the receipt from the same button before and after you answer, and nothing under it moves (design/mockups/look-why-note; owner, 26 Dec)
    val peeks = sms.isNotEmpty()
    var peek by rememberSaveable { mutableStateOf(false) }
    if (!peeks) peek = false
    BackHandler(peek) { peek = false }
    NoteBar(name, null, nav, false, { bar = it }) {
        if (peeks) IconButton({ if (peek) peek = false else seeing { peek = true } }, Modifier.clip(CircleShape).then(if (peek) Modifier.background(Band.ink.copy(alpha = .16f)) else Modifier)) {
            Glyph(R.drawable.ic_message, stringResource(if (peek) R.string.sms_less else R.string.sms_more), Modifier.size(24.dp), Band.ink)
        }
        IconButton({ ask = Ask.SHARE }) { Glyph(R.drawable.ic_share, stringResource(R.string.share), Modifier.size(24.dp), Band.ink) }
        More(more)
    }
    if (step != null) NoteTop(bar) { Spacer(Modifier.height(4.dp)) }
    if (peek) SmsOver(if (more.isEmpty()) 84.dp else 132.dp) { sms.forEach { SmsBubble(it, texts, away, Money(e.amountMinor, e.currency).takeIf { e.maybeSalary }, bare = true) } }
    Column(Modifier.weight(1f).then(if (step == null) Modifier else Modifier.swipes(step.moves)).settled(Unit) { closing }.verticalScroll(scroll).imePadding().padding(bottom = 16.dp + with(LocalDensity.current) { nav.bar().toDp() })) {
        Box(Modifier.padding(bottom = 16.dp)) {
            // The green ends behind the slip, so the paper stands half on it
            if (step == null) Spacer(Modifier.matchParentSize().padding(bottom = 84.dp).background(Band.back).waves(bar))
            val owedNow = if (splitting) theirs else e.splitMinor
            Box(Modifier.padding(horizontal = 12.dp).padding(top = if (step == null) 4.dp else 20.dp).then(if (peek) Modifier.clickable(remember { MutableInteractionSource() }, null) { peek = false } else Modifier)) {
                Slip(remember(e, sides, texts, today, owedNow, sharedTheirs) { texts.slip(e, sides.map { it.entry }, today, owedNow, sharedTheirs) }, faded = !shown)
            }
        }
        if (!shown) Box(Modifier.padding(horizontal = 20.dp)) { HiddenBanner { scope.launch { db.setHidden(setOf(e.id), null) } } }

        val tiles = listOfNotNull(
            if (!shown || asking || owing != null) null
            else if (spent) Do(data.categories.firstOrNull { it.id == e.categoryId }?.let { iconOf(it.builtInKey) } ?: R.drawable.ic_tag, e.categoryId?.let(texts::category) ?: stringResource(R.string.category_add)) { if (splitting) splitting = false; ask = Ask.CATEGORY }
            else if (personal) Do(if (e.direction == Direction.OUT) R.drawable.ic_out else R.drawable.ic_in, if (e.isSalary) stringResource(R.string.salary) else texts.answer(e)) { guard { again = true } }
            else null,
            if (canSplit && !asking) Do(R.drawable.ic_people, stringResource(if (splitOn) R.string.split_done else R.string.split_it), on = splitting) { seeing { splitting = !splitting; theirs = e.splitMinor } } else null,
        )
        // What's under your finger changes with an answer, so it takes no taps until it stands still
        AnimatedContent(asking, transitionSpec = { fade() }) { question ->
            Column(Modifier.settled(this)) {
                if (question) {
                    fun owes(side: LoanSide) = owed.firstOrNull { it.side == side && it.who != null && it.who == e.who }
                    val held = data.theirs.sortedByDescending { it.moves.first().at }.map { d ->
                        Reply(R.drawable.ic_people, stringResource(R.string.from_theirs, whose(listOf(d))), stringResource(R.string.held_left, d.money.text(lang))) { from(d) }
                    }
                    WhatWasThis(if (e.direction == Direction.OUT) listOfNotNull(
                        // First when they're someone you owe: it's most likely that
                        owes(LoanSide.BORROWED)?.let { Reply(R.drawable.ic_check, stringResource(R.string.i_repaid), stringResource(R.string.you_owe_them, it.who.orEmpty(), it.money.text(lang))) { loan(LoanSide.BORROWED) } },
                    ) + held.take(2) + listOfNotNull(
                        Reply(R.drawable.ic_people, stringResource(R.string.i_lent), stringResource(R.string.i_lent_small)) { loan(LoanSide.LENT) },
                        data.offered.firstOrNull { it.builtInKey == "family" }?.let { Reply(R.drawable.ic_home, stringResource(R.string.cat_family), stringResource(R.string.family_small)) { pick(it.id) } },
                        Reply(R.drawable.ic_bag, stringResource(R.string.spending), stringResource(R.string.pick_category)) { ask = Ask.CATEGORY },
                        Reply(R.drawable.ic_wallet, stringResource(R.string.to_own), stringResource(R.string.to_own_small)) { own() }.takeIf { canSwitch(e) },
                        data.offered.firstOrNull { it.builtInKey == "saved" }?.let { Reply(R.drawable.ic_plan, stringResource(R.string.cat_saved), stringResource(R.string.saved_small)) { pick(it.id) } },
                        Reply(R.drawable.ic_check, stringResource(R.string.i_repaid), stringResource(R.string.i_repaid_small)) { loan(LoanSide.BORROWED) }.takeIf { owes(LoanSide.BORROWED) == null },
                    ) + held.drop(2) else listOfNotNull(
                        owes(LoanSide.LENT)?.let { Reply(R.drawable.ic_check, stringResource(R.string.they_repaid_me), stringResource(R.string.they_owe_you, it.who.orEmpty(), it.money.text(lang))) { guard { loan(LoanSide.LENT) } } },
                        Reply(R.drawable.ic_in, stringResource(R.string.income), stringResource(if (receiver == null) R.string.income_small_one else R.string.income_small)) { guard { answer(incomeSaved) { db.setIncome(e.id) } } },
                        Reply(R.drawable.ic_bag, stringResource(R.string.my_salary), stringResource(R.string.my_salary_small)) { salary() },
                        Reply(R.drawable.ic_check, stringResource(R.string.they_repaid_me), stringResource(R.string.they_repaid_small)) { guard { loan(LoanSide.LENT) } }.takeIf { owes(LoanSide.LENT) == null },
                        Reply(R.drawable.ic_plan, stringResource(R.string.investment_return), stringResource(R.string.return_small)) { guard { ask = Ask.RETURN } },
                        Reply(R.drawable.ic_people, stringResource(R.string.others_money), stringResource(R.string.others_money_small)) { guard { theirs() } },
                        Reply(R.drawable.ic_wallet, stringResource(R.string.from_own), stringResource(R.string.from_own_small)) { guard { own() } }.takeIf { canSwitch(e) },
                        Reply(R.drawable.ic_back, stringResource(R.string.refund), stringResource(R.string.refund_small)) { guard { ask = Ask.REFUND } },
                        Reply(R.drawable.ic_people, stringResource(R.string.i_borrowed), stringResource(R.string.i_borrowed_small)) { guard { loan(LoanSide.BORROWED) } },
                        Reply(R.drawable.ic_tag, stringResource(R.string.something_else), stringResource(R.string.something_else_small)) { guard { answer(uncounted) { db.setUncounted(e.id) } } },
                    ), if (e.direction == Direction.IN) R.string.why_got else if (e.type == EntryKind.CASH_SPEND) R.string.what_was_this else R.string.why_sent)
                } else if (step == null) Tiles(tiles)
            }
        }
        if (owing != null) OwingRow(owing, e, onChange = { if (e.type in BOUGHT) ask = Ask.WHOM else guard { again = true } }) { seeing { repaying = true } }
        // Money you sent says it with its answer above
        else if (step == null && shown && !splitting && !asking && !e.paired && !splitOn && e.direction == Direction.OUT && (spent && !e.saved || theirLoan && e.type in BOUGHT)) Box(Modifier.padding(top = 8.dp)) {
            DetailRow(R.drawable.ic_people, stringResource(R.string.whom), first = true, small = { DetailSmall(if (theirLoan) debt?.who ?: stringResource(R.string.for_someone) else stringResource(R.string.whom_me)) }) { ask = Ask.WHOM }
        }

        if (step != null) {} // answered, and on to the next one
        else if (splitting && !away && was != null && known != null) SplitForm(e.amountMinor, was, known, db, { theirs = it }, ::split)
        else if (shown && !asking && theirLoan) Column(Modifier.padding(horizontal = 8.dp)) {
            if (debt != null && e.direction == debt.kept.given) { if (owing?.who == null) LoanWho(db, debt, ::name) { ask = Ask.WHO } }
            else if (debt?.held == true) LoanWhich((data.theirs + debt).distinctBy { it.id }, e.loanId, texts, today, theirs = true) { d -> data.debts.firstOrNull { it.id == d }?.let(::from) }
            else LoanWhich(owed.filter { it.kept.back == e.direction && !it.held } + listOfNotNull(debt?.takeIf { !it.open }), e.loanId, texts, today) { scope.launch { db.setPaidBack(e.id, it) } }
        }
        else if (shown && !asking && spent && !e.saved && e.who != null && e.currency == Money.BDT && texts.byWho(e)) Visits(e, lines, data, texts, today, nav)
        if (shown && spent && e.currency != Money.BDT && e.direction == Direction.OUT) Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.abroad_note, e.currency), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
            TakaButton(e, db, nav)
        }
        remember(data, e, today) { data.givenFrom(e, today) }?.let { cash ->
            val given = stringResource(R.string.given_saved)
            FromCash(cash, data, texts, nav, onOther = { giving = it }) { (category, minor) ->
                var id = 0L
                val now = System.currentTimeMillis()
                nav.undoable(given, { id = db.addCash(MadeEntry(CountAs.SPENT, minor, "", category, null, cash.at ?: now), now) }) { db.setDeleted(id, System.currentTimeMillis()) }
            }
        }
        if (e.type.fromCount && shown) Column(Modifier.padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
            SecondButton(stringResource(R.string.count_title), Modifier.fillMaxWidth()) { nav.open(CountPlace) }
            Text(stringResource(R.string.count_why), Modifier.fillMaxWidth(), colours.ink3, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        }
    }

    // Always at the foot, whatever is over it, so you find them without looking (owner, 26 Dec). The keyboard and the Undo bar go over the page, never move it
    Column(Modifier.foot(nav)) {
        if (shown) Extras(e.note, data.eventsOf(e), photo, addPhoto.saving, away, e.type.fromCount) { extra(it) }
        if (step != null) MoveBar(step.moves) else Spacer(Modifier.navigationBarsPadding().height(4.dp))
    }

    if (repaying && owing != null) LoanSheet(data, texts, db, scope, nav, owing, more = false, from = e.id) { repaying = false }
    giving?.let { CashSheet(data, texts, db, scope, category = it) { giving = null } }
    when (ask) {
        Ask.TAKA -> TakaPad(e, db, nav) { ask = null }
        Ask.CATEGORY -> CategorySheet(data, texts, db, e.categoryId, onClose = { if (ask == Ask.CATEGORY) ask = null }, onPick = ::pick)
        Ask.WHICH, Ask.EARLIER -> if (receiver != null) {
            val others = produceState<Int?>(null, receiver.id, chosen) { value = db.earlierToTag(receiver.id, chosen).count { it.id != e.id } }.value
            val who = e.who.orEmpty()
            if (ask == Ask.WHICH) WhichDialog(
                stringResource(R.string.change_to, texts.category(chosen)),
                one = stringResource(R.string.just_this) to stringResource(R.string.rest_stay, who, rule?.let { texts.category(it.categoryId) }.orEmpty()),
                every = stringResource(R.string.every_one, who) to
                    if ((others ?: 0) == 0) stringResource(R.string.from_now_on) else pluralStringResource(R.plurals.from_now_and, others ?: 0, (others ?: 0).toLong().lakh(lang)),
                onClose = { ask = null },
            ) { every ->
                ask = null
                scope.launch { db.pick(e.id, chosen, every) }
            } else if (others == 0) LaunchedEffect(Unit) { ask = null }
            else if (others != null) Question(pluralStringResource(R.plurals.tag_earlier, others, others.toLong().lakh(lang), who), onNo = { ask = null }) {
                ask = null
                scope.launch { db.tag(receiver.id, chosen, alsoEarlier = true) }
            }
        }
        Ask.NAME -> if (receiver != null) NameSheet(receiver.name.ifEmpty { receiver.key }, if (receiver.personId == null) "" else e.who.orEmpty(), onClose = { ask = null }) { name ->
            ask = null
            scope.launch { db.nameNumber(receiver.id, name) }
        }
        Ask.WHO -> WhoSheet(db, if (e.type in BOUGHT) "" else receiver?.takeIf { it.kind != "number" }?.name ?: main.entry.name, if (debt?.held == true) R.string.their_money else R.string.loan_who, if (debt?.held == true) R.string.their_money_small else null, onClose = { if (ask == Ask.WHO) ask = null }, ::name)
        Ask.REFUND -> RefundSheet(e, remember(lines, e) { lines.boughtFor(e) }, data, texts, today, onClose = { if (ask == Ask.REFUND) ask = null }) { ask = null; answer(refundSaved) { db.setRefund(e.id, it) } }
        Ask.RETURN -> Sheet({ if (ask == Ask.RETURN) ask = null }) { close ->
            SheetTitle(stringResource(R.string.profit_ask), Modifier.padding(bottom = 8.dp))
            Rows(listOf(
                { Line(stringResource(R.string.profit_all), stringResource(R.string.profit_all_small), onTap = { close { returned(0) } }) },
                { Line(stringResource(R.string.profit_none), stringResource(R.string.profit_none_small), onTap = { close { returned(e.amountMinor) } }) },
                { Line(stringResource(R.string.profit_some), stringResource(R.string.profit_some_small), onTap = { close { ask = Ask.PROFIT } }) },
            ))
        }
        Ask.PROFIT -> AmountSheet(
            stringResource(R.string.investment_return), R.string.profit_ask, 0, { if (ask == Ask.PROFIT) ask = null },
            wrong = { if (it > e.amountMinor) stringResource(R.string.profit_over) else null }, onSave = { returned(e.amountMinor - it) },
        ) {}
        Ask.SALARY -> Sheet({ if (ask == Ask.SALARY) ask = null }) { close ->
            SheetTitle(stringResource(R.string.salary_which))
            Column(Modifier.selectableGroup()) {
                YearMonth.from(e.day).let { listOf(it, it.plusMonths(1)) }.forEach { m ->
                    Answer(texts.month(m, today), stringResource(if (m == salaryMonth(e.day)) R.string.salary_by_day else R.string.salary_by_you), m == e.salaryMonth) {
                        close { ask = null; scope.launch { db.dao().setSalaryFor(e.id, m.toString()) } }
                    }
                }
            }
        }
        Ask.AGAIN -> Question(stringResource(R.string.salary_again), { ask = null }, stringResource(R.string.salary_again_body), R.string.salary_both, R.string.cancel) { salary(sure = true) }
        Ask.EDIT -> CashSheet(data, texts, db, scope, main.entry) { ask = null }
        Ask.OWN -> produceState<List<EntryRow>?>(null, e.id) { value = db.ownMatches(e.id) }.value?.let { matches ->
            OwnSheet(e, matches, texts, today, onClose = { if (ask == Ask.OWN) ask = null }) { ask = null; join(it) }
        }
        Ask.PHOTO -> PhotoSheet(addPhoto) { ask = null }
        Ask.NOTE -> Sheet({ if (ask == Ask.NOTE) ask = null }) { close ->
            var typed by rememberSaveable { mutableStateOf(e.note) }
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            SheetTitle(stringResource(R.string.note), Modifier.padding(bottom = 12.dp))
            Well { Typing(typed, stringResource(R.string.note_hint), { typed = it.take(200) }, Modifier.focusRequester(focus), lines = 5) }
            // Emptied, it goes
            MainButton(stringResource(R.string.save), Modifier.fillMaxWidth().padding(top = 20.dp)) { close { ask = null; scope.launch { db.dao().setNote(e.id, typed.trim()) } } }
        }
        Ask.EVENT -> EventSheet(data, listOf(e), db, scope, onOpen = { nav.open(EventPlace(it)) }) { ask = null }
        Ask.WHOM -> Sheet({ if (ask == Ask.WHOM) ask = null }) { close ->
            SheetTitle(stringResource(R.string.whom))
            Column(Modifier.selectableGroup()) {
                Answer(stringResource(R.string.whom_me), stringResource(R.string.whom_me_small), !theirLoan) { close { ask = null; if (theirLoan) answer(mineAgain) { db.notLoan(e.id) } } }
                Answer(stringResource(R.string.for_someone), stringResource(R.string.whom_other_small), theirLoan && debt?.held != true) { close { ask = null; if (!theirLoan || debt?.held == true) loan(LoanSide.LENT) } }
                // Paid with what someone gave you for it (R77)
                (data.theirs + listOfNotNull(debt?.takeIf { it.held })).distinctBy { it.id }.forEach { d ->
                    Answer(stringResource(R.string.from_theirs, whose(listOf(d))), if (d.side == LoanSide.HELD) stringResource(R.string.held_left, d.money.text(lang)) else stringResource(R.string.owed_to_you), d.id == e.loanId) { close { ask = null; if (d.id != e.loanId) from(d) } }
                }
            }
        }
        Ask.ALWAYS -> Question(
            stringResource(R.string.own_ask), { ask = null; scope.launch { db.setAlwaysOwn(asked, false) } }, stringResource(R.string.own_ask_body), R.string.own_always, R.string.own_once,
            onClose = { ask = null }, // not answered, so it's asked again next time
        ) { ask = null; always(asked, true) }
        Ask.SHARE -> {
            val slip = remember(e, sides, texts, today) { texts.slip(e, sides.map { it.entry }, today) }
            val trx = sides.firstNotNullOfOrNull { it.entry.trxId }
            val id = stringResource(R.string.trx_id)
            ShareSheet(
                if (trx == null) slip else slip.copy(rows = slip.rows + (id to trx)), "TakaKothay-${e.day}-${e.id}", nav,
                if (sms.isEmpty() || away) null else ({ sms.forEach { SmsPaper(texts.sender(it.senderId), it.body, Money(e.amountMinor, e.currency).takeIf { e.maybeSalary }) } }), photo.takeIf { !away && Secret.ALL !in LocalSecrets.current },
            ) { ask = null }
        }
        Ask.DELETE -> {
            val deleted = stringResource(R.string.deleted)
            val veil = veil(texts.secret(e))
            Question(
                stringResource(R.string.delete_ask), { ask = null },
                // Dated at or before a count, it was in what you counted
                if (!inCash) stringResource(R.string.delete_gap)
                else if (e.occurredAt <= counted) stringResource(R.string.delete_same)
                else stringResource(if (e.countAs == CountAs.IN) R.string.delete_out else R.string.delete_back, veil.of(Money(e.amountMinor, e.currency).exact(lang))),
                R.string.delete, R.string.cancel,
            ) { ask = null; nav.undoable(deleted, { db.setDeleted(e.id, System.currentTimeMillis()) }) { db.setDeleted(e.id, null) } }
        }
        null -> {}
    }
}

/** On cash you took out (design/mockups/cash-out-note): what of it went to the plan's parts, and one tap for what's still kept. Nothing needs an answer. */
@Composable
private fun FromCash(cash: CashGiven, data: EntriesData, texts: EntryTexts, nav: Nav, onOther: (Long) -> Unit, onGive: (Pair<Long, Long>) -> Unit) {
    if (cash.given.isEmpty() && cash.offers.isEmpty()) return
    fun icon(category: Long?) = iconOf(data.categories.firstOrNull { it.id == category }?.builtInKey)
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (cash.offers.isEmpty()) R.string.given_from else R.string.given_ask), Modifier.padding(horizontal = 4.dp).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        cash.offers.forEach { o ->
            GiveRow(icon(o.first), texts.category(o.first), stringResource(R.string.kept_plain)) { MainButton(stringResource(R.string.i_gave, Money(o.second).text(lang))) { onGive(o) } }
        }
        cash.offers.firstOrNull()?.let { QuietButton(stringResource(R.string.gave_other)) { onOther(it.first) } }
        cash.given.take(5).forEach { g ->
            GiveRow(icon(g.categoryId), texts.category(g.categoryId ?: 0), texts.day(g.day), Modifier.clickable(role = Role.Button) { nav.open(EntryPlace(g.id)) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    MoneyText(Money(g.amountMinor), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
                    Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
                }
            }
        }
        if (cash.given.isEmpty()) Text(stringResource(R.string.given_help), Modifier.padding(horizontal = 4.dp), colours.ink3, style = MaterialTheme.typography.bodyMedium)
    }
}

/** One part with its answer beside it, or under it in large text. */
@Composable
private fun GiveRow(@DrawableRes icon: Int, name: String, small: String, tap: Modifier = Modifier, end: @Composable () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(shape).then(tap).border(1.dp, colours.rule2, shape).heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Glyph(icon, null, Modifier.size(24.dp), colours.accText)
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Medium)
                Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
            }
            if (!largeText) end()
        }
        if (largeText) end()
    }
}

/** The menu: what's asked for less often, so the page stays calm. */
@Composable
internal fun More(options: List<Triple<Int, Int, () -> Unit>>) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (options.isNotEmpty()) Box {
        IconButton({ open = true }) { Glyph(R.drawable.ic_more, stringResource(R.string.more_to_do), Modifier.size(24.dp), Band.ink) }
        DropdownMenu(open, { open = false }, containerColor = colours.top, shape = RoundedCornerShape(12.dp)) {
            options.forEach { (icon, text, act) -> DropdownMenuItem({ Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }, { open = false; act() }, Modifier.heightIn(min = 48.dp), { Glyph(icon, null, Modifier.size(20.dp), colours.accText) }) }
        }
    }
}

/** Adds an option with its picture. */
private fun MutableList<Triple<Int, Int, () -> Unit>>.add(@DrawableRes icon: Int, @StringRes text: Int, act: () -> Unit) = add(Triple(icon, text, act))

/** The menu while looking through what waits, in this order: the question itself is on the page. */
private val LOOKING = listOf(R.string.name_number, R.string.hide_entry)

private class Do(@param:DrawableRes val icon: Int, val text: String, val on: Boolean = false, val act: () -> Unit)

/** Up to two things to do with it, side by side, and under each other in large text. */
@Composable
private fun Tiles(tiles: List<Do>) {
    val large = largeText
    if (large) Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) { tiles.forEach { DoTile(it, true, Modifier.fillMaxWidth()) } }
    else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp)) { tiles.forEach { DoTile(it, tiles.size == 1, Modifier.weight(1f).fillMaxHeight()) } }
}

@Composable
private fun DoTile(d: Do, flat: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    val box = modifier.clip(shape).then(if (d.on) Modifier.background(colours.acc) else Modifier.border(1.dp, colours.rule2, shape)).clickable(role = Role.Button, onClick = d.act)
    val ink = if (d.on) colours.onAcc else colours.ink
    val icon = @Composable { Glyph(d.icon, null, Modifier.size(22.dp), if (d.on) colours.onAcc else colours.accText) }
    // After a sheet closes this is what changed, so TalkBack says it
    val said = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    if (flat) Row(box.heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { icon(); Text(d.text, said, ink, fontWeight = FontWeight.Medium) }
    else Column(box.heightIn(min = 72.dp).padding(horizontal = 6.dp, vertical = 10.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        icon()
        Text(d.text, said, ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** "I lent it", with what they owe you in all, and the way to say it's back. */
@Composable
private fun OwingRow(d: Debt, e: EntryLine, onChange: () -> Unit, onBack: () -> Unit) = Column(Modifier.padding(top = 4.dp)) {
    val lent = d.side == LoanSide.LENT
    val who = d.who?.let { whose(it, lang) }
    val left = (d.rests[e.id] ?: 0) > 0
    DetailRow(R.drawable.ic_people, stringResource(if (lent) R.string.i_lent else R.string.i_borrowed), first = true, small = {
        DetailSmall(if (!left) stringResource(R.string.settled) else if (who == null) stringResource(if (lent) R.string.owed_to_you else R.string.you_owe) else stringResource(if (lent) R.string.owes_you_sum else R.string.you_owe_sum, if (lang == Lang.EN) d.who else who, d.money.text(lang)))
    }, end = { Text(stringResource(R.string.change), color = colours.accText, fontWeight = FontWeight.Medium) }, onTap = onChange)
    if (left) Act(if (lent) R.drawable.ic_in else R.drawable.ic_out, if (who == null) stringResource(if (lent) R.string.got_some else R.string.paid_some) else stringResource(if (lent) R.string.got_theirs else R.string.paid_theirs, who), false, Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), onBack)
}

/** What went to the same one that month: how often, how much, how big a part of its category, and the last two. By name, as the line says: someone's two numbers add up. */
@Composable
private fun Visits(e: EntryLine, lines: List<EntryLine>, data: EntriesData, texts: EntryTexts, today: LocalDate, nav: Nav) {
    val month = data.months.of(e.day)
    val spent = remember(lines, e) { lines.filter { it.hiddenAt == null && it.countAs == CountAs.SPENT && !it.waits && !it.saved && it.currency == Money.BDT && data.months.of(it.day) == month } }
    val all = spent.filter { it.who == e.who }
    val who = e.who.orEmpty()
    Row(
        Modifier.padding(top = 16.dp).fillMaxWidth().clickable(role = Role.Button) { nav.open(SearchPlace(who, System.nanoTime())) }.heightIn(min = 48.dp).padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Text(
            if (month == data.months.of(today)) stringResource(R.string.who_this_cycle, who) else stringResource(R.string.who_in_month, who, texts.month(month, today)),
            Modifier.weight(1f).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.see_all), color = colours.accText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.accText)
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Text(pluralStringResource(R.plurals.times, all.count { !it.refund }, all.count { !it.refund }.toLong().lakh(lang)), Modifier.weight(1f))
            MoneyText(Money(all.sumOf { it.spentMinor }), style = MaterialTheme.typography.labelLarge, secret = Secret.ACCOUNT.takeIf { all.any(texts::away) })
        }
        val part = e.categoryId?.let { c -> spent.filter { it.categoryId == c }.let { its -> its.filter { it.who == e.who }.sumOf { it.spentMinor }.toFloat() / its.sumOf { it.spentMinor }.coerceAtLeast(1) } }?.coerceIn(0f, 1f) ?: 0f
        if (part > 0) {
            Box(Modifier.fillMaxWidth().height(8.dp).background(colours.axis)) { Box(Modifier.fillMaxWidth(part).height(8.dp).background(colours.first).engraved()) }
            // Under a half percent it would say 0
            Text(stringResource(R.string.part_of, texts.category(e.categoryId ?: 0), (part * 100).roundToLong().coerceAtLeast(1).lakh(lang)), color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
        }
    }
    all.filter { it.id != e.id }.take(2).forEachIndexed { i, v ->
        PlainRow(texts.day(v.day, today), texts.accountShort(v.accountId), v.spentMinor, i == 0, texts.secret(v), lead = { Glyph(if (v.refund) R.drawable.ic_in else R.drawable.ic_out, null, Modifier.padding(end = 14.dp).size(20.dp), colours.accText) }) { nav.open(EntryPlace(v.id)) }
    }
}

/** What only you know the reason of: an SMS, or cash you gave or got. */
private val PERSONAL = setOf(EntryKind.SEND_MONEY, EntryKind.TRANSFER, EntryKind.RECEIVED, EntryKind.ADD_MONEY, EntryKind.CASH_IN, EntryKind.CASH_SPEND, EntryKind.CASH_GOT)

/** Whose loan it is (R37): someone you've named before, or a new name. */
@Composable
internal fun WhoSheet(db: AppDb, name: String, @StringRes title: Int = R.string.loan_who, @StringRes small: Int? = null, onClose: () -> Unit, onPick: (String) -> Unit) = Sheet(onClose) { answer ->
    val people = produceState<List<PersonRow>?>(null) { value = db.dao().people() }.value ?: return@Sheet
    SheetTitle(stringResource(title))
    if (small != null) Text(stringResource(small), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    if (people.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        people.forEach { p -> Chip(p.name, false) { answer { onPick(p.name) } } }
    }
    NameForm(name, typing = people.isEmpty()) { typed -> answer { onPick(typed) } }
}

/** "Which one is it?" (R24, flow E2): what can be the other side of your own transfer, or none of them. */
@Composable
private fun OwnSheet(e: EntryLine, matches: List<EntryRow>, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (EntryRow?) -> Unit) = Sheet(onClose) { answer ->
    val out = e.direction == Direction.OUT
    SheetTitle(stringResource(if (out) R.string.own_where else R.string.own_from))
    Text(stringResource(R.string.own_which_body), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    Rows(matches.map<EntryRow, @Composable () -> Unit> { m ->
        {
            val charge = abs(e.amountMinor - m.amountMinor)
            val at = texts.at(m.occurredAt, today)
            Line(
                texts.account(m.accountId), if (charge == 0L) at else stringResource(R.string.own_charge, at, Money(charge, m.currency).exact(lang)).let { if (texts.away(e) || texts.away(m.accountId)) it.withoutMoney() else it },
                onTap = { answer { onPick(m) } },
            ) { MoneyText(Money(m.amountMinor, m.currency), exact = m.amountMinor % 100 != 0L, secret = texts.secret(m)) }
        }
    })
    QuietButton(stringResource(R.string.own_none), Modifier.fillMaxWidth().padding(top = 8.dp)) { answer { onPick(null) } }
}

/** "What was it for?" (R68): what you bought that the money can be back for, or only which category. */
@Composable
private fun RefundSheet(e: EntryLine, bought: List<EntryLine>, data: EntriesData, texts: EntryTexts, today: LocalDate, onClose: () -> Unit, onPick: (Long?) -> Unit) = Sheet(onClose) { answer ->
    SheetTitle(stringResource(R.string.refund_for))
    VeilText(texts.secret(e), Modifier.padding(top = 4.dp, bottom = 12.dp), colours.ink2, MaterialTheme.typography.bodyMedium) { stringResource(R.string.refund_body, it.of(Money(e.amountMinor, e.currency).text(lang))) }
    if (bought.isNotEmpty()) Rows(bought.map<EntryLine, @Composable () -> Unit> { b ->
        { Line(texts.title(b), listOfNotNull(b.categoryId?.let(texts::category), texts.day(b.day, today)).joinToString(", "), onTap = { answer { onPick(b.categoryId) } }) { MoneyText(Money(b.amountMinor, b.currency), secret = texts.secret(b)) } }
    })
    Text(stringResource(if (bought.isEmpty()) R.string.pick_category else R.string.refund_other), Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() }, fontWeight = FontWeight.Medium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { data.byUse().filter { it.builtInKey != "saved" }.forEach { c -> Chip(texts.category(c), false) { answer { onPick(c.id) } } } }
}

/** A phone or account number, which a name reads better than. A shop or the bank's own words have one already. */
internal val PHONE_NUMBER = Regex("""^01\d{9}$|A/C.*\d{3,}""")

/** Whether the page asks "Between my own accounts" (R24). Cash you take out already goes to your own wallet, and what you add or count is in it. */
private fun canSwitch(e: EntryLine) = e.hiddenAt == null && !e.type.fromCount &&
    e.type !in setOf(EntryKind.CASH_OUT, EntryKind.ATM_WITHDRAWAL, EntryKind.CASH_SPEND, EntryKind.CASH_GOT)

/** `.banner` */
@Composable
private fun HiddenBanner(onShow: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colours.raised).heightIn(min = 64.dp).padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_hide, null, Modifier.size(20.dp))
    FlowRow(Modifier.weight(1f), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.padding(end = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(stringResource(R.string.hidden), fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.entry_hidden), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
        }
        Button(onShow, Modifier.heightIn(min = 32.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
            Text(stringResource(R.string.show_again), style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** `.card.list` in a `.group`: rows with a line between them. */
@Composable
internal fun Rows(rows: List<@Composable () -> Unit>) = GroupCard(padding = PaddingValues(vertical = 4.dp)) {
    rows.forEachIndexed { i, row ->
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
        row()
    }
}

/** The whole row is the switch. */
@Composable
internal fun SwitchRow(text: String, small: String?, on: Boolean, side: Dp = 16.dp, @DrawableRes icon: Int? = null, info: String? = null, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().let { val tap = Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange); if (side < 8.dp) it.rowTap(tap) else it.then(tap) }.heightIn(min = 56.dp).padding(horizontal = side, vertical = 8.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    if (icon != null) Glyph(icon, null, Modifier.padding(end = 2.dp).size(22.dp), colours.accText)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        WithInfo(text, info)
        if (small != null) Text(small, color = colours.ink3, style = MaterialTheme.typography.bodySmall)
    }
    OnOff(on)
}

/** The switch itself, only drawn: its row is what you tap. */
@Composable
internal fun OnOff(on: Boolean) = Switch(
    on, null,
    colors = SwitchDefaults.colors(
        checkedThumbColor = colours.onAcc, checkedTrackColor = colours.acc,
        uncheckedThumbColor = colours.ink3, uncheckedTrackColor = colours.raised, uncheckedBorderColor = colours.ink3,
    ),
)

private class Reply(@param:DrawableRes val icon: Int, val text: String, val small: String, val act: () -> Unit)

/** Money to or from someone is in no total until you say what it was (08). The four likeliest, and the rest behind More. */
@Composable
private fun WhatWasThis(replies: List<Reply>, @StringRes title: Int) = Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    var all by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(title), Modifier.semantics { heading() }, textAlign = TextAlign.Center, fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Medium)
    Spacer(Modifier.height(16.dp))
    val shape = RoundedCornerShape(12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val across = if (largeText) 1 else 2
        (if (all) replies else replies.take(4)).chunked(across).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                row.forEach { r ->
                    Column(Modifier.weight(1f).fillMaxHeight().clip(shape).border(1.dp, colours.rule2, shape).clickable(role = Role.Button, onClick = r.act).heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 10.dp), Arrangement.spacedBy(2.dp, Alignment.CenterVertically)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(r.icon, null, Modifier.size(20.dp), colours.accText)
                            Text(r.text, fontWeight = FontWeight.Medium)
                        }
                        Text(r.small, color = colours.ink3, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (row.size < across) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (!all && replies.size > 4) QuietButton(stringResource(R.string.show_more), Modifier.padding(top = 8.dp)) { all = true }
}

/** A note, an event and a photo, side by side: a tick and one line say what's in each, and the photo shows itself. It's as high empty as full, so nothing moves (design/mockups/note-photo-row, owner 26 Dec). */
@Composable
private fun Extras(note: String, events: String?, photo: File?, saving: Boolean, away: Boolean, noteOnly: Boolean, onTap: (Ask) -> Unit) {
    val icon = @Composable { id: Int -> Glyph(id, null, Modifier.size(22.dp), colours.accText) }
    Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colours.raised), verticalAlignment = Alignment.CenterVertically) {
        val cell = Modifier.weight(1f)
        Extra(stringResource(R.string.note), note.ifEmpty { null }, cell, { icon(R.drawable.ic_edit) }) { onTap(Ask.NOTE) }
        if (noteOnly) return@Row
        VerticalDivider(Modifier.height(40.dp), color = colours.rule2)
        Extra(stringResource(R.string.event), events, cell, { icon(R.drawable.ic_tag) }) { onTap(Ask.EVENT) }
        VerticalDivider(Modifier.height(40.dp), color = colours.rule2)
        Extra(stringResource(if (saving) R.string.photo_saving else R.string.photo_short), if (photo == null || saving) null else stringResource(R.string.photo_one), cell, {
            if (saving) CircularProgressIndicator(Modifier.size(22.dp), colours.accText, 2.dp, colours.rule2)
            else if (photo != null) PhotoSmall(photo, away, Modifier.size(26.dp, 30.dp).border(1.dp, colours.rule2, RoundedCornerShape(4.dp)))
            else icon(R.drawable.ic_camera)
        }) { if (!saving) onTap(Ask.PHOTO) }
    }
}

/** One of [Extras]: its [name], or once it has one, its [value] and a tick. */
@Composable
private fun Extra(name: String, value: String?, modifier: Modifier, icon: @Composable () -> Unit, onTap: () -> Unit) = Column(
    modifier.clickable(role = Role.Button, onClick = onTap).padding(8.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
) {
    Box(Modifier.size(32.dp, 30.dp), Alignment.Center) {
        icon()
        if (value != null) Box(Modifier.align(Alignment.TopEnd).offset(6.dp, (-3).dp).size(17.dp).background(colours.raised, CircleShape).padding(1.5.dp).background(colours.acc, CircleShape), Alignment.Center) {
            Glyph(R.drawable.ic_check, null, Modifier.size(11.dp), colours.onAcc)
        }
    }
    Text(
        value ?: name, Modifier.semantics { liveRegion = LiveRegionMode.Polite; if (value != null) contentDescription = "$name, $value" },
        fontSize = 15.sp, lineHeight = 20.sp, fontWeight = if (value == null) null else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** The SMS over the receipt, pointing at its button, whose middle is [end] from the right. It takes no room of its own, so nothing moves. Not a window: the PIN has to stand over it. */
@Composable
private fun SmsOver(end: Dp, content: @Composable ColumnScope.() -> Unit) = Box(Modifier.zIndex(1f).layout { m, room -> m.measure(room.copy(minHeight = 0)).let { p -> layout(p.width, 0) { p.place(0, 0) } } }) {
    val shape = remember(end) { Pointed(end - 20.dp) }
    Column(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().shadow(12.dp, shape).background(colours.top, shape).border(1.dp, colours.rule2, shape).padding(top = 10.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(vertical = 6.dp, horizontal = 4.dp),
        content = content,
    )
}

/** A round box with a small point on its top, or [under] it, [end] from its right. */
internal class Pointed(private val end: Dp, private val under: Boolean = false) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) = with(density) {
        val (high, x) = 10.dp.toPx() to size.width - end.toPx()
        val box = Path().apply { addRoundRect(RoundRect(0f, if (under) 0f else high, size.width, size.height - if (under) high else 0f, CornerRadius(12.dp.toPx()))) }
        val (base, tip) = if (under) size.height - high - 1 to size.height else high + 1 to 0f
        val point = Path().apply { moveTo(x - high, base); lineTo(x, tip); lineTo(x + high, base); close() }
        Outline.Generic(Path.combine(PathOperation.Union, box, point))
    }
}

/** The categories you can pick, the ones you use most first. */
internal fun EntriesData.byUse() = lines.groupingBy { it.categoryId }.eachCount().let { used -> offered.sortedByDescending { used[it.id] ?: 0 } }
