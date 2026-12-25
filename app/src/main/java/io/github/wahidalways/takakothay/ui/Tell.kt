package io.github.wahidalways.takakothay.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R

/** What the app would tell you, before Android's own popup asks (owner, 26 Dec). Closing it is Not now. When you type everything yourself, [own], it can remind you in the evening too. */
@Composable
internal fun TellSheet(own: Boolean, onAnswer: (on: Boolean, evening: Boolean) -> Unit) {
    var evening by rememberSaveable { mutableStateOf(false) }
    Sheet({ onAnswer(false, false) }) { answer ->
        Text(stringResource(R.string.tell_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.tell_body), Modifier.padding(top = 4.dp, bottom = 8.dp), colours.ink2)
        TellRow(R.drawable.ic_plan, stringResource(R.string.tell_bill))
        HorizontalDivider(color = colours.rule)
        TellRow(R.drawable.ic_went_up, stringResource(R.string.tell_over))
        HorizontalDivider(color = colours.rule)
        if (own) SwitchRow(stringResource(R.string.tell_evening), stringResource(R.string.tell_evening_small), evening, side = 0.dp, icon = R.drawable.ic_bell) { evening = it }
        else TellRow(R.drawable.ic_entries, stringResource(R.string.tell_report))
        Column(Modifier.padding(top = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(4.dp)) {
            MainButton(stringResource(R.string.tell_on), Modifier.fillMaxWidth()) { answer { onAnswer(true, evening) } }
            QuietButton(stringResource(R.string.not_now), Modifier.fillMaxWidth()) { answer { onAnswer(false, false) } }
        }
    }
}

@Composable
private fun TellRow(@DrawableRes icon: Int, text: String) = Row(Modifier.heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    Glyph(icon, null, Modifier.size(22.dp), colours.accText)
    Text(text)
}
