package io.github.wahidalways.takakothay.ui

import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.data.Theme

/** 09-settings: Language, first and named in both languages, and Theme. The other rows come in M1.13. */
@Composable
fun SettingsScreen(theme: Theme, onTheme: (Theme) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 12.dp)) {
        Panel(padding = PaddingValues()) {
            Row(
                Modifier.fillMaxWidth().clickable { choosing = true }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.language))
                    Text(stringResource(R.string.language_other), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(if (lang == Lang.BN) R.string.language_bangla else R.string.language_english), color = colours.ink2, style = MaterialTheme.typography.bodyMedium)
                Glyph(R.drawable.ic_right, null, Modifier.size(16.dp), colours.ink3)
            }
        }
        Text(stringResource(R.string.this_phone), Modifier.padding(start = 4.dp, top = 28.dp, bottom = 8.dp).semantics { heading() }, colours.ink3, style = MaterialTheme.typography.labelMedium)
        Panel(padding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            // The switch drops under its name when the words or the font are too big for one line (Q8)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.theme), Modifier.padding(end = 12.dp))
                Segments(
                    listOf(
                        Theme.LIGHT to stringResource(R.string.theme_light),
                        Theme.DARK to stringResource(R.string.theme_dark),
                        Theme.SYSTEM to stringResource(if (Build.VERSION.SDK_INT >= 29) R.string.theme_system else R.string.theme_battery),
                    ),
                    theme, onChoose = onTheme,
                )
            }
        }
    }
    if (choosing) LanguageSheet { choosing = false }
}

/** Flow H6: Bangla, English or the phone's language, each named in itself. The open screen redraws at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguageSheet(onClose: () -> Unit) = ModalBottomSheet(onClose) {
    val chosen = remember { AppCompatDelegate.getApplicationLocales().get(0)?.language }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp).selectableGroup()) {
        Text(stringResource(R.string.language), Modifier.padding(bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        listOf("bn" to R.string.language_bangla, "en" to R.string.language_english, null to R.string.language_phone).forEach { (code, name) ->
            Row(
                Modifier.fillMaxWidth().selectable(code == chosen, role = Role.RadioButton) {
                    onClose()
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(code.orEmpty()))
                }.heightIn(min = 48.dp).padding(vertical = 8.dp),
                Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
            ) {
                RadioButton(code == chosen, null, colors = RadioButtonDefaults.colors(selectedColor = colours.accText, unselectedColor = colours.ink3))
                Column {
                    Text(stringResource(name))
                    if (code == null) Text(stringResource(R.string.language_phone_detail), color = colours.ink3, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
