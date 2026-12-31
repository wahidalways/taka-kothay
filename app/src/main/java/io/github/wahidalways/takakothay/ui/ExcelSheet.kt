package io.github.wahidalways.takakothay.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.writeXlsx
import io.github.wahidalways.takakothay.sync.ExcelChoice
import io.github.wahidalways.takakothay.sync.excelName
import io.github.wahidalways.takakothay.sync.workbook
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Call what it gives to choose what goes into an Excel file (R49). Then Android asks where it goes. */
@Composable
internal fun excelSaver(data: EntriesData, texts: EntryTexts, scope: CoroutineScope, nav: Nav): () -> Unit {
    val today = Instant.now().dhakaDate()
    val secrets = LocalSecrets.current
    val hidden = secrets.hide(Secret.BALANCE) || LocalUnwarned.current
    val reveal = LocalReveal.current
    val context = LocalContext.current
    val (saved, failed) = stringResource(R.string.excel_saved) to stringResource(R.string.excel_failed)
    var open by rememberSaveable { mutableStateOf(false) }
    // Kept while the save picker is open: Android may end the app behind it
    var choice by rememberSaveable { mutableStateOf<ExcelChoice?>(null) }
    var saving by remember { mutableStateOf(false) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { to ->
        val chosen = choice
        if (to != null && chosen != null) {
            saving = true
            scope.launch {
                val done = context.writeWhole(to) { out -> writeXlsx(context.container.workbook(chosen, context, today), out) }
                saving = false
                nav.undoable(if (done) saved else failed, {}, null)
            }
        }
    }
    val chosen = choice
    if (open && chosen != null) ExcelSheet(data, chosen, texts, today, { choice = it }, { open = false }) {
        // What's hidden in the app and goes into the file takes you, as showing it does
        val shows = Secret.ALL in secrets || Secret.SALARY in secrets && !chosen.salary || hidden && !chosen.balances
        if (shows) reveal { save.launch(excelName(chosen, today)) } else save.launch(excelName(chosen, today))
    }
    return {
        if (!saving) {
            // Each file starts from the app's own settings. The eye alone doesn't count: a file with no amount is no use
            choice = ExcelChoice(month = data.months.of(today), salary = Secret.SALARY in secrets, balances = Secret.BALANCE in secrets || hidden && Secret.ALL !in secrets)
            open = true
        }
    }
}

@Composable
private fun ExcelSheet(data: EntriesData, choice: ExcelChoice, texts: EntryTexts, today: LocalDate, onChange: (ExcelChoice) -> Unit, onClose: () -> Unit, onSave: () -> Unit) = Sheet(onClose) { answer ->
    var months by rememberSaveable { mutableStateOf(false) }
    var dates by rememberSaveable { mutableStateOf(false) }
    // The month's chip keeps the one you chose while another way is picked
    var month by rememberSaveable { mutableStateOf(choice.month ?: data.months.of(today)) }
    fun pick(m: YearMonth) { month = m; onChange(choice.copy(month = m, from = null, to = null)) }
    SheetTitle(stringResource(R.string.excel_title))
    Text(stringResource(R.string.excel_days), Modifier.padding(top = 8.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip(texts.month(month, today), choice.month != null, R.drawable.ic_down) { if (choice.month == null) pick(month) else months = true }
        Chip(choice.from?.let { stringResource(R.string.date_range, texts.day(it, today), texts.day(choice.to ?: today, today)) } ?: stringResource(R.string.pick_dates), choice.from != null) { dates = true }
        Chip(stringResource(R.string.excel_all), choice.month == null && choice.from == null) { onChange(choice.copy(month = null, from = null, to = null)) }
    }
    Text(stringResource(R.string.excel_with), Modifier.padding(top = 12.dp), colours.ink3, style = MaterialTheme.typography.labelMedium)
    SwitchRow(stringResource(R.string.excel_salary), null, !choice.salary, 0.dp) { onChange(choice.copy(salary = !it)) }
    SwitchRow(stringResource(R.string.excel_balances), null, !choice.balances, 0.dp) { onChange(choice.copy(balances = !it)) }
    SwitchRow(stringResource(R.string.excel_sms), null, choice.sms, 0.dp) { onChange(choice.copy(sms = it)) }
    SwitchRow(stringResource(R.string.excel_numbers), null, choice.numbers, 0.dp) { onChange(choice.copy(numbers = it)) }
    SwitchRow(stringResource(R.string.excel_trx), null, choice.trxIds, 0.dp) { onChange(choice.copy(trxIds = it)) }
    Text(stringResource(R.string.excel_open), Modifier.padding(top = 12.dp, bottom = 16.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    MainButton(stringResource(R.string.save), Modifier.fillMaxWidth()) { answer { onClose(); onSave() } }
    if (months) CyclesSheet(data, month, texts, today, { months = false }, ::pick)
    if (dates) DatesDialog(choice.from, choice.to, today, { dates = false }) { from, to -> onChange(choice.copy(month = null, from = from, to = to)) }
}
