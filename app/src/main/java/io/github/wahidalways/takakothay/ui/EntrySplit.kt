package io.github.wahidalways.takakothay.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.evenShare
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.core.toAsciiDigits
import io.github.wahidalways.takakothay.core.toBanglaDigits
import io.github.wahidalways.takakothay.data.AppDb

/** Someone's part of a payment you split (R73). [who] is empty when you didn't say. */
data class Share(val who: String?, val minor: Long)

/** Whole taka you typed, in either digits, and 0 for anything else. */
internal fun typedTaka(text: String): Long = text.toAsciiDigits().substringBefore('.').filter { it.isDigit() }.take(8).toLongOrNull()?.times(100) ?: 0

/** What each of [on] owes of [total]: the same for everyone, or what was [typed] for them. Someone with nothing typed owes nothing. */
internal fun shares(total: Long, on: List<String>, typed: Map<String, String>?): List<Share> = on.map { key ->
    Share(key.takeIf { !it.startsWith(NAMELESS) }, if (typed == null) evenShare(total, on.size) else typedTaka(typed[key].orEmpty()))
}.filter { it.minor > 0 }

// A name never has a new line in it, so these can't be one
private const val NAMELESS = "\n"

/**
 * "Who was there?" (R73, design/mockups/entry-note): the people you know, each on or off, the same for everyone unless
 * you type your own. A name is never needed. [onChange] tells the slip while you choose.
 */
@Composable
internal fun SplitForm(total: Long, was: List<Share>, known: List<String>, db: AppDb, onChange: (Long) -> Unit, onSave: (List<Share>) -> Unit) {
    val digits = lang
    var on by rememberSaveable { mutableStateOf(was.mapIndexed { i, s -> s.who ?: "$NAMELESS$i" }) }
    // Also who you added here, and who was in it before
    var listed by rememberSaveable { mutableStateOf((on + known).distinct().take(maxOf(on.size, 4))) }
    var own by rememberSaveable { mutableStateOf(was.isNotEmpty() && was.any { it.minor != evenShare(total, was.size) }) }
    var typed by rememberSaveable { mutableStateOf(was.mapIndexed { i, s -> (s.who ?: "$NAMELESS$i") to (s.minor / 100).toString().let { if (digits == Lang.BN) it.toBanglaDigits() else it } }.toMap()) }
    var menu by rememberSaveable { mutableStateOf(false) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }
    fun add(key: String) {
        if (key !in listed) listed = listed + key
        if (key !in on) on = on + key
    }

    fun taka(minor: Long) = (minor / 100).toString().let { if (digits == Lang.BN) it.toBanglaDigits() else it }
    val shares = shares(total, on, typed.takeIf { own })
    val theirs = shares.sumOf { it.minor }
    val over = theirs - total
    LaunchedEffect(theirs, over) { onChange(if (over > 0) 0 else theirs) }

    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(stringResource(R.string.split_who), Modifier.weight(1f).semantics { heading() }, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
        Box {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.DropdownList) { menu = true }.heightIn(min = 48.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                Text(stringResource(if (own) R.string.split_own else R.string.split_even), color = colours.accText, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Glyph(R.drawable.ic_down, null, Modifier.size(18.dp), colours.accText)
            }
            DropdownMenu(menu, { menu = false }, containerColor = colours.top, shape = RoundedCornerShape(12.dp)) {
                listOf(false to R.string.split_even, true to R.string.split_own).forEach { (value, text) ->
                    DropdownMenuItem({ Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) }, {
                        menu = false
                        // Your own amounts start from the even ones
                        if (value && !own) typed = on.associateWith { taka(evenShare(total, on.size)) }
                        own = value
                    })
                }
            }
        }
    }
    listed.forEachIndexed { i, key ->
        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colours.rule)
        val name = key.takeIf { !it.startsWith(NAMELESS) } ?: stringResource(R.string.no_name)
        val there = key in on
        Friend(name, there, { on = if (it) on + key else on - key }) {
            if (there && own) Well(Modifier.widthIn(max = 104.dp)) {
                Typing(typed[key].orEmpty(), stringResource(R.string.split_amount), { typed = typed + (key to it) }, digits = true)
            } else if (there) MoneyText(Money(evenShare(total, on.size)), exact = total < 100_00, style = MaterialTheme.typography.labelLarge)
        }
    }
    FlowRow(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp)) {
        Add(R.string.new_name) { naming = true }
        Add(R.string.no_name) { add(NAMELESS + (listed.size + 100)) }
    }
    // Someone who's on with no amount would be left out without a word
    val blank = own && on.any { typedTaka(typed[it].orEmpty()) == 0L }
    if (over > 0 || blank) Text(
        if (over > 0) stringResource(R.string.split_over, Money(over).text(lang)) else stringResource(R.string.split_blank), Modifier.padding(horizontal = 24.dp, vertical = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, colours.short,
    )
    // With nobody on, Save takes a split off, and there's nothing to save when there was none
    if (over <= 0 && !blank && (shares.isNotEmpty() || was.isNotEmpty())) MainButton(
        stringResource(if (shares.isEmpty()) R.string.split_off else R.string.split_save), Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
    ) {
        if (!saved) {
            saved = true
            onSave(shares)
        }
    }
    if (naming) WhoSheet(db, "", onClose = { naming = false }) { naming = false; add(it) }
}

/** One person: their first letter, name, and [end], with a switch. The whole row is the switch. */
@Composable
private fun Friend(name: String, on: Boolean, onChange: (Boolean) -> Unit, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 60.dp).padding(horizontal = 24.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    if (!largeText) Box(Modifier.size(36.dp).border(1.dp, colours.rule2, RoundedCornerShape(8.dp)), Alignment.Center) { Text(name.take(1), fontWeight = FontWeight.Medium) }
    if (largeText) Column(Modifier.weight(1f)) { Text(name); end() } else {
        Text(name, Modifier.weight(1f))
        end()
    }
    OnOff(on)
}

@Composable
private fun Add(text: Int, onTap: () -> Unit) = Row(
    Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onTap).heightIn(min = 48.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
) {
    Glyph(R.drawable.ic_plus, null, Modifier.size(18.dp), colours.accText)
    Text(stringResource(text), color = colours.accText, fontWeight = FontWeight.Medium)
}
