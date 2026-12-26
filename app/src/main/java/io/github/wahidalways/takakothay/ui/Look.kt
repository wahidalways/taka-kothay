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
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.Theme

/** Every colour in the app, from design/mockups/home-note-colours (owner, 25 Dec): [paletteOf] makes them from the note you choose. A screen never writes a colour of its own (LookTest): it takes one from here, so all of them match in light and dark. */
@Immutable
data class Colours(
    val page: Color, val card: Color, val raised: Color, val top: Color, val nav: Color,
    /** An entry's receipt slip, and the shade at its foot. */
    val paper: Color, val paperFoot: Color,
    val ink: Color, val ink2: Color, val ink3: Color, val rule: Color, val rule2: Color,
    val acc: Color, val onAcc: Color, val accText: Color, val accCtr: Color, val onAccCtr: Color,
    val scrim: Color,
    /** Home's top and the first page: the note's colour, darker at night. */
    val band: Color,
    /** What can be tapped on [band], and its lines. */
    val bandBright: Color, val bandLine: Color,
    /** A button on [band]. */
    val bandCtr: Color, val onBandCtr: Color,
    /** More than came in, in words: amber, as it isn't an error. */
    val short: Color,
    /** Deleting for good, and what is nearly gone. */
    val danger: Color, val onDanger: Color,
    val axis: Color, val barHi: Color,
    /** The three biggest on Home's bar: the note's own, its pair, and a pale one of its own. */
    val first: Color, val second: Color, val third: Color,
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

/** A note's colours: its [top] and [accent] by day, both at night, and the [pair] that goes with them, by day and at night (owner, 25 Dec). */
private class Note(top: Long, accent: Long, topDark: Long, accentDark: Long, pair: Long, pairDark: Long) {
    val top = Color(top)
    val accent = Color(accent)
    val topDark = Color(topDark)
    val accentDark = Color(accentDark)
    val pair = Color(pair)
    val pairDark = Color(pairDark)
}

private val notes = mapOf(
    Accent.GREEN to Note(0xFF17403A, 0xFF17594D, 0xFF12302B, 0xFF83CDB8, 0xFFD08A2E, 0xFFD99A45),
    Accent.BLUE to Note(0xFF1B3D62, 0xFF1F5288, 0xFF152C46, 0xFF93BFEC, 0xFFDB7B5C, 0xFFE08F74),
    Accent.PURPLE to Note(0xFF46304F, 0xFF6A4678, 0xFF33243A, 0xFFCBAAD9, 0xFF93A04A, 0xFFA9B663),
    Accent.PINK to Note(0xFF7D2F49, 0xFF97395A, 0xFF55222F, 0xFFEFA3B8, 0xFF3E8E8A, 0xFF5AA9A4),
    Accent.BROWN to Note(0xFF5E3425, 0xFF874A33, 0xFF40261C, 0xFFE2AB92, 0xFF4C86A8, 0xFF6BA3C4),
    Accent.BLACK to Note(0xFF24282B, 0xFF33393D, 0xFF1D2022, 0xFFC3CBD0, 0xFFB08D3E, 0xFFC7A457),
)

/** What its note looks like in the list you choose from. */
fun Accent.note(): Color = notes.getValue(this).top

/** [part] of the way from this to [other], as CSS's color-mix does it: Compose's lerp goes another way. */
private fun Color.mix(other: Color, part: Float) = Color(red + (other.red - red) * part, green + (other.green - green) * part, blue + (other.blue - blue) * part)

/** [black] is for dark only. */
internal fun paletteOf(accent: Accent, dark: Boolean, black: Boolean = false): Colours = notes.getValue(accent).let { if (!dark) light(it) else if (black) black(it) else dark(it) }

private fun light(note: Note) = Colours(
    page = Color(0xFFEEF1EF), card = Color.White, raised = Color(0xFFF1F4F2), top = Color.White, nav = Color.White, paper = Color(0xFFFFFEFA), paperFoot = Color(0xFFF5F3EB),
    ink = Color(0xFF18211E), ink2 = Color(0xFF4A5652), ink3 = Color(0xFF5C6864), rule = Color(0x20244A3C), rule2 = Color(0x3D244A3C),
    acc = note.accent, onAcc = Color.White, accText = note.accent, accCtr = Color.White.mix(note.accent, 0.18f), onAccCtr = note.top,
    scrim = Color(0x52000000), band = note.top, bandBright = note.accentDark.mix(Color.White, 0.15f), bandLine = NightInk.mix(note.accentDark, 0.8f), bandCtr = Band.ink, onBandCtr = note.top, short = Color(0xFF8A5A00),
    danger = Color(0xFFD32F2F), onDanger = Color.White,
    axis = Color(0xFFC5CDCA), barHi = Color(0xFF3C4744), first = note.accent, second = note.pair, third = Color(0xFFCDD5D2).mix(note.accent, 0.45f), accounts = listOf(Color(0xFF2C3532), Color(0xFF5C6864), Color(0xFF929D99), Color(0xFFC8D0CD)),
    inv = Color(0xFF18211E), onInv = Band.ink, accInv = note.accentDark,
    categories = categories(0xFF4F7CC4, 0xFFE07B39, 0xFF2A9D8F, 0xFFD6A12A, 0xFFB85C8A, 0xFF6F8F3A, 0xFFB4B4BA),
)

private fun dark(note: Note) = Colours(
    page = Color(0xFF101513), card = Color(0xFF18201D), raised = Color(0xFF2B3632), top = Color(0xFF222B28), nav = Color(0xFF101513), paper = Color(0xFF222B28), paperFoot = Color(0xFF1D2522),
    ink = Color(0xFFE9EFEC), ink2 = Color(0xFFB4BFBB), ink3 = Color(0xFF94A19C), rule = Color(0x16E9EFEC), rule2 = Color(0x2CE9EFEC),
    acc = note.accentDark, onAcc = note.topDark, accText = note.accentDark, accCtr = note.topDark.mix(note.accentDark, 0.22f), onAccCtr = Band.ink,
    scrim = Color(0x99000000), band = note.topDark, bandBright = note.accentDark, bandLine = NightInk.mix(note.accentDark, 0.8f), bandCtr = note.topDark.mix(note.accentDark, 0.22f), onBandCtr = Band.ink, short = Color(0xFFE9BE7C),
    danger = Color(0xFFF2B8B5), onDanger = Color(0xFF601410),
    axis = Color(0xFF3C4744), barHi = Color(0xFFCDD5D2), first = NightInk.mix(note.accentDark, 0.72f), second = note.pairDark, third = Color(0xFF3C4744).mix(note.accentDark, 0.35f), accounts = listOf(Color(0xFFDCE3E0), Color(0xFFA0ABA7), Color(0xFF6B7672), Color(0xFF434D4A)),
    inv = Color(0xFFE9EFEC), onInv = Color(0xFF18211E), accInv = note.accent,
    categories = categories(0xFF6B93D6, 0xFFD07A3C, 0xFF3BB0A1, 0xFFBF9630, 0xFFC86F9F, 0xFF8AA955, 0xFF5C5C64),
)

/** Pure black (Q11). Its lines and boxes are brighter than dark's, or the parts of a page would run together (owner, 25 Dec). */
private fun black(note: Note) = dark(note).copy(
    page = Color.Black, nav = Color.Black, card = Color(0xFF1A221F), top = Color(0xFF1C2421), raised = Color(0xFF2B3632), rule = Color(0x3DE9EFEC), rule2 = Color(0x5CE9EFEC),
)

private val NightInk = Color(0xFF111111)

/** What stands on the band is the same in both themes. */
object Band {
    val back: Color @Composable @ReadOnlyComposable get() = colours.band
    val ink = Color(0xFFF1F7F4)
    val ink2 = Color(0xD9F1F7F4) // let through, so it suits every note's colour
    val acc: Color @Composable @ReadOnlyComposable get() = colours.bandLine
    /** What fills or can be tapped, brighter than [acc]. */
    val bright: Color @Composable @ReadOnlyComposable get() = colours.bandBright
    val short = Color(0xFFE9BE7C) // amber: a tight month isn't an error
    val coin = Color(0xFFE3A04A) // the app icon's
}

/** The other apps' own colours, on their banners in About. */
object OtherApps {
    val muse = Color(0xFF161814)
    val shono = Color(0xFF2A5FD0)
    val ink = Color.White
}

/** The note you chose, for a receipt that is always drawn by day. */
internal val LocalAccent = staticCompositionLocalOf { Accent.GREEN }

private val LocalColours = staticCompositionLocalOf { paletteOf(Accent.GREEN, false) }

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

internal val Type = Typography(
    displaySmall = style(48, 64, FontWeight.Medium),
    headlineLarge = style(28, 36, FontWeight.Medium),
    headlineSmall = style(22, 28, FontWeight.Medium),
    titleLarge = style(20, 28, FontWeight.Medium),
    bodyLarge = style(16, 22),
    bodyMedium = style(14, 20),
    bodySmall = style(12, 16),
    labelLarge = style(16, 22, FontWeight.Medium),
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
fun Look(dark: Boolean, accent: Accent = Accent.GREEN, black: Boolean = false, content: @Composable () -> Unit) {
    val c = remember(dark, accent, black) { paletteOf(accent, dark, black) }
    // Material's own parts (buttons, the sheet, radios) read the same colours
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        background = c.page, onBackground = c.ink, surface = c.page, onSurface = c.ink, onSurfaceVariant = c.ink2,
        surfaceContainerLow = c.top, surfaceContainerHigh = c.top, primary = c.acc, onPrimary = c.onAcc, secondaryContainer = c.raised, onSecondaryContainer = c.ink,
        outline = c.ink3, outlineVariant = c.rule2, scrim = c.scrim,
    )
    CompositionLocalProvider(LocalColours provides c, LocalAccent provides accent) { MaterialTheme(scheme, typography = Type, content = content) }
}
