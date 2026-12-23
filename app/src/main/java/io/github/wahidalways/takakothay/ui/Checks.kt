package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Gap
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.data.AppDb
import io.github.wahidalways.takakothay.data.CardRow
import io.github.wahidalways.takakothay.data.setCard
import kotlin.math.abs

// What the balances and cards ask (R25, R60), under Needs a look and on an account's page.

/** One question in a card: what it is, why, and its answers. */
@Composable
private fun Ask(title: String, body: String, answers: @Composable () -> Unit) = Panel {
    Text(title, Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    Text(body, Modifier.padding(top = 4.dp), colours.ink2, style = MaterialTheme.typography.bodyMedium)
    FlowRow(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(4.dp)) { answers() }
}

/** "Tk 1,520 left bKash with no SMS" */
@Composable
internal fun gapTitle(gap: Gap, texts: EntryTexts): String =
    stringResource(if (gap.moved.minor < 0) R.string.gap_left else R.string.gap_came, Money(abs(gap.moved.minor), gap.moved.currency).exact(lang), texts.account(gap.accountId))

@Composable
internal fun gapWhen(gap: Gap, texts: EntryTexts): String = stringResource(R.string.gap_when, texts.at(gap.from.toEpochMilli()), texts.at(gap.to.toEpochMilli()))

@Composable
internal fun GapPanel(gap: Gap, texts: EntryTexts, db: AppDb, nav: Nav) = Ask(gapTitle(gap, texts), gapWhen(gap, texts)) {
    val left = stringResource(R.string.gap_kept)
    TonalButton(stringResource(R.string.gap_add)) { nav.open(MakePlace(gap = gap.entryId)) }
    SecondButton(stringResource(R.string.gap_leave)) { nav.undoable(left, { db.dao().setAmountCheck(gap.entryId, "confirmed") }) { db.dao().setAmountCheck(gap.entryId, "") } }
}

/** "Which account is card ••1234 for?" No undo: the account's page changes it any time. */
@Composable
internal fun CardPanel(card: CardRow, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav) =
    Ask(stringResource(R.string.card_which, texts.tail(card.tail)), stringResource(R.string.card_which_body, texts.sender(card.senderId))) { CardAnswers(card, data, texts, db, nav) }

/** The bank's accounts, and a credit card on its own. The one it's on is filled in once that's settled. */
@Composable
internal fun CardAnswers(card: CardRow, data: EntriesData, texts: EntryTexts, db: AppDb, nav: Nav, onDone: () -> Unit = {}) {
    val done = stringResource(R.string.card_done)
    val now = data.accounts.firstOrNull { it.id == card.accountId && card.settled }
    @Composable
    fun answer(text: String, chosen: Boolean, accountId: Long?) {
        val pick = { nav.undoable(done, { db.setCard(card.id, accountId) }, null); onDone() }
        if (chosen) TonalButton(text, onClick = pick) else SecondButton(text, onClick = pick)
    }
    data.accounts.filter { it.senderId == card.senderId && it.kind != "card" }.forEach { answer(texts.account(it.id), it == now, it.id) }
    answer(stringResource(R.string.card_credit), now?.kind == "card", null)
}

/** Every gap of one account, from the account's page: the ones from before setup are only here. */
@Composable
internal fun GapsPage(data: EntriesData, id: Long, texts: EntryTexts, db: AppDb, nav: Nav) = Page(stringResource(R.string.gaps), nav) {
    val gaps = data.checks.gaps.filter { it.accountId == id }
    item("note") { Note(if (gaps.isEmpty()) R.string.gaps_none else R.string.gaps_note, Modifier.padding(bottom = 12.dp)) }
    items(gaps, key = { it.entryId }) { Box(Modifier.padding(bottom = 12.dp)) { GapPanel(it, texts, db, nav) } }
}
