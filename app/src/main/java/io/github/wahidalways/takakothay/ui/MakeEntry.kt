package io.github.wahidalways.takakothay.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.CountAs
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.dhakaTime
import io.github.wahidalways.takakothay.core.shortText
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.EntryParts
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.SmsReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs
import kotlinx.serialization.Serializable

/** "Make an entry" for one Unread SMS (flow F1), "Add what it was" for the [gap] before an entry (R60), or with [entryId] Edit on what either made. */
@Serializable
data class MakePlace(val smsId: Long? = null, val entryId: Long? = null, val gap: Long? = null) : NavKey

/** A form filled with what the SMS or the gap gave: its amount, account and date. For Edit, with what the entry says. */
@Composable
fun MakeEntryScreen(data: EntriesData, place: MakePlace, senders: Map<String, Sender>, db: AppDb, onBack: () -> Unit, onSave: (MadeEntry) -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(if (place.entryId != null) R.string.edit else if (place.gap != null) R.string.gap_add else R.string.make_entry), onBack)
    val parts = if (place.entryId == null) null
    else produceState<EntryParts?>(null, place) { value = db.dao().entryParts(place.entryId).firstOrNull { it.entry.id == place.entryId } }.value ?: return@Column
    val was = parts?.entry
    val sms = parts?.sms ?: data.unread.firstOrNull { it.id == place.smsId }
    val gap = data.checks.gaps.firstOrNull { it.entryId == place.gap }
    if (was == null && sms == null && gap == null) return@Column // saved, or read by now
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    // A gap's closes just before the SMS that shows it
    val sent = (was?.occurredAt ?: sms?.sentAt)?.let(Instant::ofEpochMilli) ?: gap?.to?.minusMillis(1) ?: return@Column
    val theirs = data.accounts.filter { it.senderId == sms?.senderId }
    val cameIn = gap != null && gap.moved.minor > 0

    var counts by rememberSaveable { mutableStateOf(was?.countAs ?: if (cameIn) CountAs.IN else CountAs.SPENT) }
    var minor by rememberSaveable { mutableStateOf(was?.amountMinor ?: gap?.moved?.minor?.let(::abs) ?: sms?.let { SmsReader.firstAmount(it.body)?.minor } ?: 0L) }
    var name by rememberSaveable { mutableStateOf(was?.name.orEmpty()) }
    var category by rememberSaveable { mutableStateOf(was?.categoryId) }
    // The account the SMS names, or its SIM's, or the sender's only one; NEW makes the sender's first
    var account by rememberSaveable {
        mutableStateOf(
            was?.accountId ?: gap?.accountId ?: if (sms == null || theirs.isEmpty()) NEW
            else theirs.filter { it.isOwn }.let { own ->
                own.firstOrNull { it.numberTail.isNotEmpty() && it.numberTail in sms.body } ?: own.firstOrNull { it.subId.isNotEmpty() && it.subId == sms.subId?.toString() } ?: own.singleOrNull()
            }?.id,
        )
    }
    var day by rememberSaveable { mutableStateOf(sent.dhakaDate()) }
    var pad by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    var missing by rememberSaveable { mutableStateOf<Int?>(null) }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        if (gap != null) Panel {
            Text(gapTitle(gap, texts), fontWeight = FontWeight.Medium)
            Text(gapWhen(gap, texts), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
        if (sms != null) Panel {
            Text(stringResource(R.string.from_sms), Modifier.padding(bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
            SmsBubble(texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body)
        }
        Panel {
            // Which way a gap's money went is known
            val kinds = listOf(CountAs.SPENT to stringResource(R.string.spent), CountAs.IN to stringResource(R.string.money_in), CountAs.TRANSFER to stringResource(R.string.transfer))
            Segments(kinds.filter { gap == null || it.first != if (cameIn) CountAs.SPENT else CountAs.IN }, counts, full = true) { counts = it }
            Field(R.string.amount) { AmountWell(minor.takeIf { it > 0 }, Modifier.clickable(role = Role.Button) { pad = true }) }
            Field(R.string.name) { Well { Typing(name, stringResource(if (counts == CountAs.IN) R.string.name_in else R.string.name_out), { name = it }) } }
            if (counts == CountAs.SPENT) Field(R.string.category) {
                Choice(category?.let(texts::category), R.string.pick_category, data.offered.map { it.id to texts.category(it) }) { category = it }
            }
            // One you added for a gap stays on the account the gap is in
            if (sms != null) Field(R.string.account) {
                val own = data.accounts.filter { it.isOwn }.map { it.id to texts.account(it.id) }
                val options = if (theirs.isEmpty()) listOf(NEW to texts.sender(sms.senderId)) + own else own
                Choice(options.firstOrNull { it.first == account }?.second, R.string.pick_account, options) { account = it }
            }
            Field(R.string.date) {
                Well(Modifier.clickable(role = Role.Button) { dates = true }) {
                    Text(day.shortText(lang), Modifier.weight(1f))
                    Glyph(R.drawable.ic_plan, null, Modifier.size(20.dp), colours.ink3)
                }
            }
        }
    }
    Column(Modifier.navigationBarsPadding().imePadding().padding(12.dp), Arrangement.spacedBy(8.dp)) {
        missing?.let { Text(stringResource(it), Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium) }
        MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) {
            val to = account
            missing = if (minor == 0L) R.string.amount_missing else if (to == null) R.string.account_missing else null
            if (minor > 0 && to != null) {
                // The SMS's own time; on another day, the same time of that day
                onSave(MadeEntry(counts, minor, name, category, to.takeIf { it != NEW }, sent.on(day).toEpochMilli()))
            }
        }
    }

    if (pad) PadSheet(minor, { minor = it ?: 0L }) { pad = false }
    if (dates) DayDialog(day, gap?.to?.dhakaDate() ?: today, { dates = false }, from = gap?.from?.dhakaDate()) { day = it }
}

private const val NEW = -1L

/** An amount in a well, grey while nothing's typed. */
@Composable
internal fun AmountWell(minor: Long?, modifier: Modifier = Modifier) = Well(modifier) {
    Text(stringResource(R.string.cash_unit), color = colours.ink3)
    Text(amountText(minor ?: 0L), style = Reading, fontSize = 22.sp, lineHeight = 28.sp, color = if (minor == null) colours.ink3 else colours.ink)
}

/** The app's pad for one amount. The first key replaces what was there; deleted to nothing gives null, and Done takes the 0 it then shows. */
@Composable
internal fun PadSheet(minor: Long?, onType: (Long?) -> Unit, onDone: (Long) -> Unit = {}, onClose: () -> Unit) {
    var first by rememberSaveable { mutableStateOf(true) }
    Sheet(onClose, foot = {
        NumberPad({ onType(typeOn(minor ?: 0L, it, first)); first = false }, { onType(typeOn(minor ?: 0L, null).takeIf { it > 0 }); first = false })
    }) { answer ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Text(stringResource(R.string.cash_unit), color = colours.ink3, fontSize = 20.sp)
            Text(amountText(minor ?: 0L), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = Reading, maxLines = 1)
            QuietButton(stringResource(R.string.done)) { onType(minor ?: 0L); answer { onClose(); onDone(minor ?: 0L) } }
        }
    }
}

/** This time of day on [day]; on its own day, this very moment. Never later than now. shortcut: no time picker, add one if someone misses it. */
internal fun Instant.on(day: LocalDate): Instant = if (day == dhakaDate()) this else minOf(day.atTime(dhakaTime()).atZone(DHAKA).toInstant(), Instant.now())

/** A day up to [today], or the last one that can be, and not before [from]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DayDialog(day: LocalDate, today: LocalDate, onClose: () -> Unit, from: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(day.utc(), selectableDates = UpToToday(today, from))
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = { QuietButton(stringResource(R.string.done)) { onClose(); state.selectedDateMillis?.let { onPick(it.utcDate()) } } },
        dismissButton = { QuietButton(stringResource(R.string.cancel), onClick = onClose) },
    ) { DatePicker(state, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) }
}

/** 2,000 or 1,234.50, without the currency. */
@Composable
internal fun amountText(minor: Long): String = Money(minor).text(lang, exact = minor % 100 != 0L).removePrefix("Tk ").removePrefix("৳")

/** `.fld` */
@Composable
internal fun Field(@StringRes label: Int, content: @Composable () -> Unit) = Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(6.dp)) {
    Text(stringResource(label), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
    content()
}

/** `.well.sel`: one of a few, from a menu. */
@Composable
internal fun <T> Choice(shown: String?, @StringRes hint: Int, options: List<Pair<T, String>>, onChoose: (T) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box {
        Well(Modifier.clickable(role = Role.DropdownList) { open = true }) {
            Text(shown ?: stringResource(hint), Modifier.weight(1f), if (shown == null) colours.ink3 else colours.ink)
            Glyph(R.drawable.ic_down, null, Modifier.size(20.dp), colours.ink3)
        }
        DropdownMenu(open, { open = false }, containerColor = colours.top, shape = RoundedCornerShape(12.dp)) {
            options.forEach { (value, text) -> DropdownMenuItem({ Text(text, style = MaterialTheme.typography.bodyLarge) }, { open = false; onChoose(value) }) }
        }
    }
}

// The date picker speaks in UTC midnights
internal fun LocalDate.utc(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
internal fun Long.utcDate(): LocalDate = Instant.ofEpochMilli(this).atOffset(ZoneOffset.UTC).toLocalDate()

/** Money moved today or before. */
@OptIn(ExperimentalMaterial3Api::class)
internal class UpToToday(private val today: LocalDate, private val from: LocalDate? = null) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis.utcDate().let { !it.isAfter(today) && (from == null || !it.isBefore(from)) }
    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}
