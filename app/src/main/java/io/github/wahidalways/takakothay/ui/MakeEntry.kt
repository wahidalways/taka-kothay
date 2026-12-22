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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import io.github.wahidalways.takakothay.data.MadeEntry
import io.github.wahidalways.takakothay.sms.Sender
import io.github.wahidalways.takakothay.sms.SmsReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.Serializable

/** "Make an entry" for one Unread SMS (flow F1). */
@Serializable
data class MakePlace(val smsId: Long) : NavKey

/** A form filled with what the SMS gave: its amount, account and date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MakeEntryScreen(data: EntriesData, smsId: Long, senders: Map<String, Sender>, onBack: () -> Unit, onSave: (MadeEntry) -> Unit) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(R.string.make_entry), onBack)
    val sms = data.unread.firstOrNull { it.id == smsId } ?: return@Column // saved, or read by now
    val texts = rememberTexts(data.accounts, senders, data.categories)
    val today = Instant.now().dhakaDate()
    val sent = Instant.ofEpochMilli(sms.sentAt)
    val theirs = data.accounts.filter { it.senderId == sms.senderId }

    var counts by rememberSaveable { mutableStateOf(CountAs.SPENT) }
    var minor by rememberSaveable { mutableStateOf(SmsReader.firstAmount(sms.body)?.minor ?: 0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<Long?>(null) }
    // The account the SMS names, or its SIM's, or the sender's only one; NEW makes the sender's first
    var account by rememberSaveable {
        mutableStateOf(
            if (theirs.isEmpty()) NEW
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
        Panel {
            Text(stringResource(R.string.from_sms), Modifier.padding(bottom = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
            SmsBubble(texts.sender(sms.senderId), texts.at(sms.sentAt), sms.body)
        }
        Panel {
            Segments(listOf(CountAs.SPENT to stringResource(R.string.spent), CountAs.IN to stringResource(R.string.came_in), CountAs.TRANSFER to stringResource(R.string.transfer)), counts, full = true) { counts = it }
            Field(R.string.amount) {
                Well(Modifier.clickable(role = Role.Button) { pad = true }) {
                    Text(stringResource(R.string.cash_unit), color = colours.ink3)
                    Text(amountText(minor), style = Reading, fontSize = 22.sp, lineHeight = 28.sp, color = if (minor == 0L) colours.ink3 else colours.ink)
                }
            }
            Field(R.string.name) { Well { Typing(name, stringResource(if (counts == CountAs.IN) R.string.name_in else R.string.name_out), { name = it }) } }
            if (counts == CountAs.SPENT) Field(R.string.category) {
                Choice(category?.let(texts::category), R.string.pick_category, data.categories.filter { it.deletedAt == null }.map { it.id to texts.category(it) }) { category = it }
            }
            Field(R.string.account) {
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
                val at = if (day == sent.dhakaDate()) sent else day.atTime(sent.dhakaTime()).atZone(DHAKA).toInstant()
                onSave(MadeEntry(counts, minor, name, category, to.takeIf { it != NEW }, at.toEpochMilli()))
            }
        }
    }

    if (pad) ModalBottomSheet({ pad = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = colours.top, scrimColor = colours.scrim) {
        // The first key replaces the SMS's amount; after that they add up as on a calculator
        var typed by rememberSaveable { mutableStateOf<String?>(null) }
        fun type(text: String) {
            typed = text
            minor = (text.toLongOrNull() ?: 0) * 100
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(stringResource(R.string.cash_unit), color = colours.ink3, fontSize = 20.sp)
                Text(amountText(minor), Modifier.weight(1f), style = Reading, maxLines = 1)
                QuietButton(stringResource(R.string.done)) { pad = false }
            }
            NumberPad({ if (typed.orEmpty().length + it.length <= 8) type((typed.orEmpty() + it).trimStart('0')) }, { type((typed ?: (minor / 100).toString()).dropLast(1)) })
        }
    }
    if (dates) {
        val state = rememberDatePickerState(day.utc(), selectableDates = UpToToday(today))
        DatePickerDialog(
            onDismissRequest = { dates = false },
            confirmButton = { QuietButton(stringResource(R.string.done)) { dates = false; state.selectedDateMillis?.let { day = it.utcDate() } } },
            dismissButton = { QuietButton(stringResource(R.string.cancel)) { dates = false } },
        ) { DatePicker(state, Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) }
    }
}

private const val NEW = -1L

/** 2,000 or 1,234.50, without the currency. */
@Composable
private fun amountText(minor: Long): String = Money(minor).text(lang, exact = minor % 100 != 0L).removePrefix("Tk ").removePrefix("৳")

/** `.fld` */
@Composable
internal fun Field(@StringRes label: Int, content: @Composable () -> Unit) = Column(Modifier.padding(top = 16.dp), Arrangement.spacedBy(6.dp)) {
    Text(stringResource(label), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
    content()
}

/** `.well.sel`: one of a few, from a menu. */
@Composable
private fun <T> Choice(shown: String?, @StringRes hint: Int, options: List<Pair<T, String>>, onChoose: (T) -> Unit) {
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
internal class UpToToday(private val today: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = !utcTimeMillis.utcDate().isAfter(today)
    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}
