package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money

/**
 * The People tab (design/mockups/08-people): who owes you and who you owe (R37). A tap finds all of theirs. M3 brings a
 * person's own page, due dates, Settled and family.
 */
@Composable
fun PeopleScreen(data: EntriesData, nav: Nav) = Column(Modifier.fillMaxSize()) {
    TopBar(stringResource(R.string.tab_people)) { SettingsButton(nav) }
    val owed = remember(data.lines) { data.lines.owed() }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 32.dp), Arrangement.spacedBy(12.dp)) {
        if (owed.isEmpty()) Panel {
            Text(stringResource(R.string.people_none), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.people_none_body), Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
        }
        listOf(LoanSide.LENT to R.string.owed_to_you, LoanSide.BORROWED to R.string.you_owe).forEach { (side, title) ->
            val on = owed.filter { it.side == side }
            if (on.isNotEmpty()) GroupCard(padding = PaddingValues(vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.labelLarge)
                    MoneyText(Money(on.sumOf { it.money.minor }), style = MaterialTheme.typography.labelLarge)
                }
                on.forEach { o ->
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = colours.rule)
                    Line(o.who, onTap = { nav.open(SearchPlace(o.who, System.nanoTime())) }) { MoneyText(o.money, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}
