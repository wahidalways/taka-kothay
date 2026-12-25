package io.github.wahidalways.takakothay.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.wahidalways.takakothay.R

/** The icons to choose from (R76). Each is an activity-alias in the manifest, and the phone itself remembers which is on. */
internal enum class AppIcon(alias: String, @StringRes val title: Int, @ColorRes val back: Int, @DrawableRes val sign: Int = R.drawable.ic_launcher_foreground) {
    GREEN("Green", R.string.green, R.color.ic_launcher_background),
    BLUE("Blue", R.string.blue, R.color.ic_launcher_background_blue),
    PURPLE("Purple", R.string.purple, R.color.ic_launcher_background_purple),
    PINK("Pink", R.string.pink, R.color.ic_launcher_background_pink, R.drawable.ic_launcher_foreground_warm),
    BROWN("Brown", R.string.brown, R.color.ic_launcher_background_brown, R.drawable.ic_launcher_foreground_warm),
    BLACK("Black", R.string.accent_black, R.color.ic_launcher_background_black),
    WHITE("White", R.string.white, R.color.ic_launcher_background_white, R.drawable.ic_launcher_foreground_white),
    GOLD("Gold", R.string.gold, R.color.ic_launcher_background_gold, R.drawable.ic_launcher_foreground_gold);

    // The test copy's id ends in .debug, but its classes don't
    private val component = "io.github.wahidalways.takakothay.icon.$alias"

    private fun turn(context: Context, state: Int) =
        context.packageManager.setComponentEnabledSetting(ComponentName(context, component), state, PackageManager.DONT_KILL_APP)

    companion object {
        fun of(context: Context): AppIcon =
            entries.firstOrNull { context.packageManager.getComponentEnabledSetting(ComponentName(context, it.component)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED } ?: GREEN

        /** The new one on before the others go off, so the app is never without an icon. */
        fun choose(context: Context, icon: AppIcon) {
            icon.turn(context, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            entries.forEach { if (it != icon) it.turn(context, PackageManager.COMPONENT_ENABLED_STATE_DISABLED) }
        }
    }
}

/** The app's icon, picked from all of them. Android closes an app when the icon it was opened from goes off, so it asks first and closes by itself. */
@Composable
internal fun AppIcons() = Column(Modifier.padding(bottom = 12.dp)) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val chosen = remember { AppIcon.of(context) }
    var ask by rememberSaveable { mutableStateOf<AppIcon?>(null) }
    Head(stringResource(R.string.app_icon), after = stringResource(chosen.title))
    Column(Modifier.padding(horizontal = 24.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
        AppIcon.entries.chunked(4).forEach { four ->
            Row(Modifier.fillMaxWidth()) {
                four.forEach { icon ->
                    val name = stringResource(icon.title)
                    Box(Modifier.weight(1f), Alignment.Center) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).selectable(icon == chosen, role = Role.RadioButton) { if (icon != chosen) ask = icon }
                                .border(2.dp, if (icon == chosen) colours.accText else Color.Transparent, CircleShape).semantics { contentDescription = name },
                            Alignment.Center,
                        ) {
                            Box(Modifier.size(52.dp).clip(CircleShape).background(colorResource(icon.back)).border(1.dp, colours.rule, CircleShape), Alignment.Center) {
                                // A phone shows the middle 72 of the icon's 108
                                Image(painterResource(icon.sign), null, Modifier.requiredSize(78.dp))
                            }
                        }
                    }
                }
            }
        }
    }
    ask?.let { icon ->
        Question(stringResource(R.string.icon_ask, stringResource(icon.title)), { ask = null }, stringResource(R.string.icon_ask_body), R.string.change, R.string.cancel) {
            AppIcon.choose(context, icon)
            activity?.finishAndRemoveTask()
        }
    }
}
