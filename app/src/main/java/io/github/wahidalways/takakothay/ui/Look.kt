package io.github.wahidalways.takakothay.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.data.Theme

/** The phone tokens of design/mockups/instrument.css, by the same names. A chart's own colours join with the chart. */
@Immutable
data class Colours(
    val page: Color, val card: Color, val raised: Color, val top: Color, val nav: Color,
    /** An entry's receipt slip. */
    val paper: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val rule: Color, val rule2: Color,
    val acc: Color, val onAcc: Color, val accText: Color, val accCtr: Color, val onAccCtr: Color,
    val scrim: Color,
    val axis: Color, val barHi: Color,
    /** Accounts are grey steps, because colour means category. */
    val accounts: List<Color>,
    /** The bar that offers Undo. */
    val inv: Color, val onInv: Color, val accInv: Color,
    /** By `category.colour`. */
    val categories: Map<String, Color>,
) {
    fun category(colour: String?): Color = categories[colour] ?: categories.getValue("other")
}

private fun categories(food: Long, groceries: Long, family: Long, bills: Long, transport: Long, shopping: Long, other: Long) =
    mapOf("food" to food, "groceries" to groceries, "family" to family, "bills" to bills, "transport" to transport, "shopping" to shopping, "other" to other)
        .mapValues { Color(it.value) }

private val Light = Colours(
    page = Color(0xFFEEF1EF), card = Color.White, raised = Color(0xFFF2F4F3), top = Color.White, nav = Color.White, paper = Color.White,
    ink = Color(0xFF1D1E1E), ink2 = Color(0xFF4E504F), ink3 = Color(0xFF6A6C6B), rule = Color(0x141D1E1E), rule2 = Color(0x291D1E1E),
    acc = Color(0xFF28694E), onAcc = Color.White, accText = Color(0xFF205D44), accCtr = Color(0xFFCBE8D9), onAccCtr = Color(0xFF184A36),
    scrim = Color(0x52000000),
    axis = Color(0xFFC6C8C7), barHi = Color(0xFF414342), accounts = listOf(Color(0xFF313332), Color(0xFF626463), Color(0xFF979998), Color(0xFFCCCECD)),
    inv = Color(0xFF2C2E2D), onInv = Color(0xFFF0F2F1), accInv = Color(0xFF91C9AE),
    categories = categories(0xFF4F7CC4, 0xFFE07B39, 0xFF2A9D8F, 0xFFD6A12A, 0xFFB85C8A, 0xFF6F8F3A, 0xFFB4B4BA),
)

private val Dark = Colours(
    page = Color(0xFF131413), card = Color(0xFF1D1E1E), raised = Color(0xFF282928), top = Color(0xFF303231), nav = Color(0xFF181A19), paper = Color(0xFF2A2C2B),
    ink = Color(0xFFE8EAE9), ink2 = Color(0xFFB9BBBA), ink3 = Color(0xFF9A9C9B), rule = Color(0x14E8EAE9), rule2 = Color(0x29E8EAE9),
    acc = Color(0xFF3F795F), onAcc = Color.White, accText = Color(0xFF91C9AE), accCtr = Color(0xFF254134), onAccCtr = Color(0xFFBBE2CE),
    scrim = Color(0x99000000),
    axis = Color(0xFF414342), barHi = Color(0xFFCFD1D0), accounts = listOf(Color(0xFFDCDFDD), Color(0xFFA3A5A4), Color(0xFF707271), Color(0xFF464847)),
    inv = Color(0xFFE8EAE9), onInv = Color(0xFF1D1E1E), accInv = Color(0xFF205D44),
    categories = categories(0xFF6B93D6, 0xFFD07A3C, 0xFF3BB0A1, 0xFFBF9630, 0xFFC86F9F, 0xFF8AA955, 0xFF5C5C64),
)

/** The band is the same graphite in both themes. */
object Band {
    val back = Color(0xFF1F2120)
    val ink = Color(0xFFF0F2F1)
    val ink2 = Color(0xFFAFB2B0)
    val acc = Color(0xFF66A185)
    val short = Color(0xFFE9BE7C) // amber: a tight month isn't an error
}

private val LocalColours = staticCompositionLocalOf { Light }

val colours: Colours @Composable @ReadOnlyComposable get() = LocalColours.current

/** The app's language on this screen (R47): Bangla, or English for every other. */
val lang: Lang @Composable @ReadOnlyComposable get() = if (LocalConfiguration.current.locales[0].language == "bn") Lang.BN else Lang.EN

private val Anek = FontFamily(Font(R.font.anek_regular), Font(R.font.anek_medium, FontWeight.Medium))

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    // tnum: every digit is the same width, so amounts line up
    TextStyle(fontFamily = Anek, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, fontFeatureSettings = "tnum")

/** A line as high as it asks for: the font keeps up to twice that free for Bangla's vowel signs. */
val Tight = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both, LineHeightStyle.Mode.Tight)

/** `.rd`: big readings in the narrow width of the same family. */
val Reading = TextStyle(fontFamily = FontFamily(Font(R.font.anek_narrow, FontWeight.Medium)), fontWeight = FontWeight.Medium, fontSize = 40.sp, lineHeight = 48.sp, fontFeatureSettings = "tnum")

private val Type = Typography(
    displaySmall = style(48, 64, FontWeight.Medium),
    headlineLarge = style(28, 36, FontWeight.Medium),
    headlineSmall = style(22, 28, FontWeight.Medium),
    titleLarge = style(20, 28, FontWeight.Medium),
    bodyLarge = style(15, 20),
    bodyMedium = style(14, 20),
    bodySmall = style(12, 16),
    labelLarge = style(15, 20, FontWeight.Medium),
    labelMedium = style(13, 16),
)

@Composable
fun isDark(theme: Theme): Boolean = when (theme) {
    Theme.LIGHT -> false
    Theme.DARK -> true
    Theme.SYSTEM -> if (Build.VERSION.SDK_INT >= 29) isSystemInDarkTheme() else batterySaver()
}

/** Android 8 and 9 have no dark mode of their own, so the third choice follows Battery saver (Q11). */
@Composable
private fun batterySaver(): Boolean {
    val context = LocalContext.current
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var on by remember { mutableStateOf(power.isPowerSaveMode) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { on = power.isPowerSaveMode }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        on = power.isPowerSaveMode
        onDispose { context.unregisterReceiver(receiver) }
    }
    return on
}

@Composable
fun Look(dark: Boolean, content: @Composable () -> Unit) {
    val c = if (dark) Dark else Light
    // Material's own parts (buttons, the sheet, radios) read the same colours
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        background = c.page, onBackground = c.ink, surface = c.page, onSurface = c.ink, onSurfaceVariant = c.ink2,
        surfaceContainerLow = c.top, surfaceContainerHigh = c.top, primary = c.acc, onPrimary = c.onAcc, secondaryContainer = c.raised,
        outline = c.ink3, outlineVariant = c.rule2, scrim = c.scrim,
    )
    CompositionLocalProvider(LocalColours provides c) { MaterialTheme(scheme, typography = Type, content = content) }
}
