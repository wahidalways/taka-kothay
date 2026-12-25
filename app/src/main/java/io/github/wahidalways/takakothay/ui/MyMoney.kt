package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavKey
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.LoanSide
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.sms.Sender
import java.time.Instant
import kotlinx.serialization.Serializable

/** What you have, which Home leaves out: that's not what a month can spend (owner, 23 Dec). */
@Serializable
data object MoneyPlace : NavKey

/** Every account's balance and what each month left. */
@Composable
fun MyMoneyScreen(data: EntriesData, senders: Map<String, Sender>, nav: Nav, onHide: (Boolean) -> Unit) {
    val texts = rememberTexts(data, senders)
    val today = Instant.now().dhakaDate()
    val held = data.held()
    val cash = data.checks.cashMinor.coerceAtLeast(0)
    val now = data.months.of(today)
    val owed = remember(data.lines) { data.lines.owed() }
    val months = remember(data, today) {
        data.lines.filter { it.hiddenAt == null }.map { data.months.of(it) }.filter { it <= now }.distinct().sortedDescending().take(12).map { it to data.monthMoney(it, today) }
    }
    val secrets = LocalSecrets.current
    val away = Secret.BALANCE in secrets || LocalUnwarned.current
    AccountsAway { show ->
        // One tap shows every month
        val veil = veil(Secret.SALARY)
        Page(stringResource(R.string.my_money), nav) {
            item("total") {
                Panel(Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.in_all), color = colours.ink3, style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MoneyFigure(Money(held.sumOf { it.balance?.now?.minor ?: 0 } + cash), Modifier.weight(1f).padding(top = 8.dp), size = 40.sp, exact = false, secret = Secret.BALANCE)
                        // The switch in Settings (R65). With everything hidden, Home's eye is the one that shows it
                        if (Secret.ALL !in secrets) Eye(away, R.string.hide_balances, R.string.show_balances, colours.ink2, nav, onHide)
                    }
                }
            }
            if (show != null) card("away", rows = listOf { AllAccounts(show) })
            else card("accounts", R.string.accounts, rows = held.map { h -> @Composable {
                val small = if (h.balance == null) stringResource(R.string.no_balance_yet) else h.stale(today)?.let { days(R.plurals.days_old, it) }
                Line(texts.account(h.account.id), small, onTap = { nav.open(SettingsPlace(SettingsPage.ACCOUNT, h.account.id.toString())) }) { h.balance?.let { MoneyText(it.now, secret = Secret.BALANCE) } }
            } } + listOfNotNull(if (data.accounts.any { it.kind == "cash" }) ({ Line(stringResource(R.string.cash_wallet), onTap = { nav.open(CountPlace) }) { MoneyText(Money(cash), secret = Secret.BALANCE) } }) else null))
            // Out of what's left to spend, so it has to be seen here (R38)
            if (owed.isNotEmpty()) card("owed", R.string.loans, rows = owed.map { o -> {
                Line(o.who, stringResource(if (o.side == LoanSide.LENT) R.string.owed_to_you else R.string.you_owe), onTap = { nav.open(SearchPlace(o.who, System.nanoTime())) }) { MoneyText(o.money) }
            } })
            if (show == null) card("months", R.string.left_each_month, R.string.left_each_month_note, months.map { (month, m) -> {
                // Only what came: a salary still expected isn't left over yet
                val name = texts.month(month, today).let { if (month == now) stringResource(R.string.so_far, it) else it }
                Line(name, stringResource(R.string.earned_spent, veil.of(Money(m.earned).text(lang)), Money(m.spent).text(lang))) {
                    val left = veil.of(Money(m.left - m.expected).text(lang))
                    Text(left, veil.over(left), maxLines = 1)
                }
            } })
        }
    }
}

/** In place of every account while they're hidden: no bank, number or amount. */
@Composable
internal fun AllAccounts(onShow: () -> Unit) = Line(stringResource(R.string.all_accounts), stringResource(R.string.hidden_tap), onTap = onShow)
