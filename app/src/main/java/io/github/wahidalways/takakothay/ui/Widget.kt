package io.github.wahidalways.takakothay.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.wahidalways.takakothay.MainActivity
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.container
import io.github.wahidalways.takakothay.core.Lang
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.dhakaDate
import io.github.wahidalways.takakothay.core.lakh
import io.github.wahidalways.takakothay.core.text
import io.github.wahidalways.takakothay.data.Secret
import io.github.wahidalways.takakothay.data.Theme
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The home screen's widget (R44, design/mockups/widget-note): what Home says, never the total or your salary. It's one
// picture, drawn with the app's own font and note, because a widget can't have either itself.

open class Widget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = draw(context)

    private fun draw(context: Context) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.redrawWidgets()
            } finally {
                pending?.finish()
            }
        }
    }
}

/** The same one, listed on its own at half the width. */
class SmallWidget : Widget()

/** Two at once could end with the older figures on top. */
private val drawing = Mutex()

/** Draws every widget again, if there is one. A failure leaves the last picture, and the next entry draws it again. */
suspend fun Context.redrawWidgets() = drawing.withLock {
    val manager = getSystemService(AppWidgetManager::class.java) ?: return@withLock
    val ids = listOf(Widget::class.java, SmallWidget::class.java).flatMap { manager.getAppWidgetIds(ComponentName(this, it)).toList() }
    if (ids.isEmpty()) return@withLock
    try {
        val c = container
        val words = ContextCompat.getContextForLanguage(this)
        val says = if (c.settings.setupDone()) c.entriesNow().widgetSays(words, Instant.now().dhakaDate(), c.settings.hides.first()) else WidgetSays(words.getString(R.string.app_name), null, words.getString(R.string.widget_begin))
        val accent = c.settings.accent.first()
        val theme = c.settings.theme.first()
        val night = when {
            theme != Theme.SYSTEM -> theme == Theme.DARK
            Build.VERSION.SDK_INT >= 29 -> resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            else -> getSystemService(PowerManager::class.java).isPowerSaveMode
        }
        for (id in ids) manager.updateAppWidget(id, manager.getAppWidgetOptions(id).views(this) { size, scale ->
            fun picture(dark: Boolean) = drawWidget(words, says, paletteOf(accent, dark), size, scale)
            val views = RemoteViews(packageName, if (size.width >= WIDE) R.layout.widget_wide else R.layout.widget_small)
            // The launcher swaps the two by itself. shortcut: Android 10 and 11 keep the old one until the next redraw, when anyone minds
            if (theme == Theme.SYSTEM && Build.VERSION.SDK_INT >= 31) views.setIcon(R.id.card, "setImageIcon", Icon.createWithBitmap(picture(false)), Icon.createWithBitmap(picture(true)))
            else views.setImageViewBitmap(R.id.card, picture(night))
            views.setContentDescription(R.id.card, says.spoken)
            views.setContentDescription(R.id.write, words.getString(R.string.quick_add))
            views.setOnClickPendingIntent(R.id.card, opening(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)))
            views.setOnClickPendingIntent(R.id.write, opening(Intent(this, QuickAdd::class.java)))
            views
        })
    } catch (e: Exception) {
        Log.w("TakaKothay", "widget: ${e.javaClass.name}")
    }
}

internal fun Context.opening(what: Intent): PendingIntent = PendingIntent.getActivity(this, 2, what.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

/** One drawing for each size the launcher may show: Android 12 says them all, older ones only the smallest and biggest. */
private fun Bundle.views(context: Context, draw: (SizeF, Float) -> RemoteViews): RemoteViews {
    val screen = context.resources.displayMetrics
    // Android refuses a widget whose pictures add up to more than one and a half screens
    fun scale(sizes: List<SizeF>) = sqrt(screen.widthPixels * screen.heightPixels / 2 / sizes.sumOf { (it.width * it.height * screen.density * screen.density).toDouble() }).toFloat().coerceAtMost(1f)
    @Suppress("DEPRECATION") val sizes = if (Build.VERSION.SDK_INT >= 31) getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)?.filter { it.width > 0 && it.height > 0 }?.distinct()?.take(16) else null
    if (Build.VERSION.SDK_INT >= 31 && !sizes.isNullOrEmpty()) return RemoteViews(sizes.associateWith { draw(it, scale(sizes)) })
    fun size(wide: String, high: String) = SizeF(getInt(wide).takeIf { it > 0 }?.toFloat() ?: 320f, getInt(high).takeIf { it > 0 }?.toFloat() ?: 160f)
    val up = size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    val across = size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    return scale(listOf(up, across)).let { RemoteViews(draw(across, it), draw(up, it)) }
}

/** From this wide on it has the band, and a button with its word. */
private const val WIDE = 250

/** The widget's words: a [figure] under its [label], or none before setup, and under that what [foot] and [end] say, or only [days] on a small one. The band is [used] full, with the month [gone] so far marked on it. */
internal data class WidgetSays(val label: String, val figure: String?, val foot: String, val end: String = "", val days: String = "", val used: Float? = null, val gone: Float? = null, val short: Boolean = false) {
    val spoken: String get() = listOf(label, figure.orEmpty(), foot, end).filter { it.isNotEmpty() }.joinToString(", ")
}

/** As Home's top has it: your own spending still left, or what you spent when there's no plan, or when it would tell a hidden salary (R42). */
internal fun EntriesData.widgetSays(words: Context, today: LocalDate, hides: Set<Secret>): WidgetSays {
    val res = words.resources
    val lang = if (res.configuration.locales[0].language == "bn") Lang.BN else Lang.EN
    val hidden = Secret.ALL in hides
    fun money(minor: Long) = Money(minor).text(lang).let { if (hidden) it.dotted() else it }
    fun days(text: Int, n: Long) = res.getQuantityString(text, n.toInt(), n.lakh(lang))
    val month = months.of(today)
    val money = monthMoney(month, today)
    val a = if (plan == null || Secret.SALARY in hides && money.tellsIncome(plan)) null else monthAnswer(today)
    if (a == null) {
        val start = months.start(month)
        val day = (ChronoUnit.DAYS.between(start, today) + 1).lakh(lang)
        val spent = lines.filter { it.hiddenAt == null && it.day == today }.totals(month, months, categories.toCore()).spent.minor
        return WidgetSays(
            res.getString(R.string.spent_this_month), money(money.spent), if (hidden) res.getString(R.string.widget_open) else res.getString(R.string.today_at, money(spent)),
            months.end(month)?.let { res.getString(R.string.day_of, day, (ChronoUnit.DAYS.between(start, it) + 1).lakh(lang)) } ?: res.getString(R.string.day_n, day), res.getString(R.string.day_n, day),
        )
    }
    val pocket = money.toUse(plan) - parts(month, today).sumOf { it.planned }
    val over = a.free.minor < 0
    val short = !hidden && (over || a.days > 0 && a.shortOn != null)
    val start = began(month)
    val band = !hidden && pocket > 0
    return WidgetSays(
        res.getString(if (over && !hidden) R.string.widget_over else R.string.pocket_left), money(abs(a.free.minor)),
        when {
            hidden -> res.getString(R.string.widget_open)
            a.late -> res.getString(R.string.widget_late)
            a.days == 0L -> res.getString(R.string.payday_today)
            short -> res.getString(R.string.widget_short)
            else -> res.getString(R.string.widget_a_day, money(a.perDay.minor))
        },
        if (a.days == 0L) "" else days(R.plurals.widget_more, a.days), if (a.days == 0L) "" else days(R.plurals.daily_days, a.days),
        if (band) (pocket - a.free.minor).toFloat() / pocket else null,
        if (band && a.days > 0) (ChronoUnit.DAYS.between(start, today) + 1f) / ChronoUnit.DAYS.between(start, a.until) else null, short,
    )
}

/** The whole card as a picture. [size] is in dp, and [scale] makes it coarser when all the sizes together would be too much. */
internal fun drawWidget(words: Context, says: WidgetSays, colours: Colours, size: SizeF, scale: Float = 1f): Bitmap {
    // Its room doesn't grow with your text, so past this the words would only shrink again
    val density = Density(words.resources.displayMetrics.density * scale, words.resources.configuration.fontScale.coerceAtMost(1.3f))
    val picture = Bitmap.createBitmap((size.width * density.density).toInt().coerceAtLeast(1), (size.height * density.density).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val measurer = TextMeasurer(createFontFamilyResolver(words), LocaleList(words.resources.configuration.locales[0].toLanguageTag()), density, LayoutDirection.Ltr)
    val corner = if (Build.VERSION.SDK_INT >= 31) words.resources.getDimension(android.R.dimen.system_app_widget_background_radius) * scale else 22 * density.density
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture.asImageBitmap()), Size(picture.width.toFloat(), picture.height.toFloat())) {
        drawRect(colours.band)
        drawWaves(wavePath(this.size))
        if (size.width >= WIDE) wide(says, colours, measurer, words) else small(says, colours, measurer)
        val print = 10.dp.toPx()
        inset(0f, this.size.height - print, 0f, 0f) { drawPrint(measurer.measure(words.getString(R.string.name_bangla), smallPrint(), softWrap = false), colours.band) }
        // Cut last, so its edge is smooth
        drawPath(Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, this@draw.size))
            addRoundRect(RoundRect(Rect(Offset.Zero, this@draw.size), CornerRadius(corner)))
        }, Color.Black, blendMode = BlendMode.Clear)
    }
    return picture
}

private fun DrawScope.wide(says: WidgetSays, colours: Colours, measurer: TextMeasurer, words: Context) {
    val side = 20.dp.toPx()
    val room = size.height - 10.dp.toPx()
    val write = measurer.fit(words.getString(R.string.add_it), Type.labelLarge.copy(color = colours.band), 90.dp.toPx())
    val button = Size(write.size.width + 58.dp.toPx(), 48.dp.toPx())
    val left = size.width - 2 * side - button.width - 12.dp.toPx()
    val label = measurer.fit(says.label, Type.bodyLarge.copy(color = if (says.short && says.used == null) Band.short else Band.ink2), left)
    // Lower than two rows of a common launcher, it's a smaller figure
    val figure = says.figure?.let { Figure(it, if (room < 116.dp.toPx()) 34f else 50f, left, measurer) }
    val foot = Type.bodyLarge.copy(fontSize = 15.sp, color = Band.ink2)
    val end = measurer.fit(says.end, foot, (size.width - 2 * side) * 0.58f)
    val begin = measurer.fit(says.foot, if (says.short) foot.copy(color = Band.short) else foot, size.width - 2 * side - end.size.width - 12.dp.toPx())
    val top = label.size.height + (figure?.high ?: 0f)
    val under = begin.size.height + 6.dp.toPx()
    val band = 26.dp.toPx()
    val used = says.used.takeIf { top + under + band + 12.dp.toPx() <= room }
    var y = ((room - top - under - if (used != null) band else 0f) / 2).coerceAtLeast(4.dp.toPx())
    button(Offset(size.width - side - button.width, y + (top - button.height) / 2), button, write, colours)
    drawText(label, topLeft = Offset(side, y))
    figure?.draw(this, Offset(side, y + label.size.height))
    y += top
    if (used != null) {
        inset(side, y + 10.dp.toPx(), side, size.height - y - band) { drawWeave(weavePath(size), used, if (says.short) Band.short else Band.ink, 0f, says.gone, Band.coin, 5.dp) }
        y += band
    }
    y += 6.dp.toPx()
    drawText(begin, topLeft = Offset(side, y))
    drawText(end, topLeft = Offset(size.width - side - end.size.width, y))
}

private fun DrawScope.small(says: WidgetSays, colours: Colours, measurer: TextMeasurer) {
    val side = 18.dp.toPx()
    val room = size.height - 10.dp.toPx()
    val left = size.width - 2 * side
    val button = Size(46.dp.toPx(), 46.dp.toPx())
    val label = measurer.fit(says.label, Type.bodyLarge.copy(fontSize = 15.sp, color = Band.ink2), left)
    val figure = says.figure?.let { Figure(it, 40f, left, measurer) }
    val days = measurer.fit(if (figure == null) says.foot else says.days, Type.bodyLarge.copy(fontSize = 15.sp, color = if (says.short) Band.short else Band.ink2), left - button.width - 8.dp.toPx(), if (figure == null) 2 else 1)
    val high = (figure?.high ?: 0f) + button.height + 8.dp.toPx()
    // The figure matters more than its name
    val named = high + label.size.height + 12.dp.toPx() <= room
    var y = ((room - high - if (named) label.size.height else 0) / 2).coerceAtLeast(2.dp.toPx())
    if (named || figure == null) drawText(label, topLeft = Offset(side, y))
    if (named) y += label.size.height
    figure?.draw(this, Offset(side, y))
    val at = Offset(size.width - side - button.width, room - button.height - 8.dp.toPx())
    button(at, button, null, colours)
    drawText(days, topLeft = Offset(side, at.y + (button.height - days.size.height) / 2))
}

/** The button, a plus and [text] on it, white by night too: on a home screen it has to be found. The taps land on the empty view over it (res/layout/widget_wide). */
private fun DrawScope.button(at: Offset, size: Size, text: TextLayoutResult?, colours: Colours) {
    drawRoundRect(Band.ink, at, size, CornerRadius(15.dp.toPx()))
    val arm = 7.dp.toPx()
    val x = at.x + if (text == null) size.width / 2 else 16.dp.toPx() + arm
    val y = at.y + size.height / 2
    drawLine(colours.band, Offset(x - arm, y), Offset(x + arm, y), 2.dp.toPx(), StrokeCap.Round)
    drawLine(colours.band, Offset(x, y - arm), Offset(x, y + arm), 2.dp.toPx(), StrokeCap.Round)
    if (text != null) drawText(text, topLeft = Offset(x + arm + 10.dp.toPx(), y - text.size.height / 2f))
}

/** An amount as [MoneyFigure] has it: its sign small, on one line with the digits. */
private class Figure(text: String, size: Float, wide: Float, measurer: TextMeasurer) {
    private val at = text.indexOfFirst { it.isDigit() || it == '•' }
    private val unit = measurer.measure(text.take(at).trim(), Type.headlineSmall.copy(fontWeight = FontWeight.Normal, color = Band.ink2, lineHeightStyle = Tight), maxLines = 1)
    private val gap = unit.size.width * 0.35f
    // The reading's own font draws the dots at the top of the line
    private val digits = measurer.fit(text.drop(at), (if ('•' in text) Type.headlineSmall.copy(fontSize = (size * 0.7f).sp) else Reading.copy(fontSize = size.sp)).copy(lineHeight = size.sp, lineHeightStyle = Tight, color = Band.ink), wide - unit.size.width - gap, least = 0.4f) // an amount is never cut
    val high = digits.size.height.toFloat()

    fun draw(on: DrawScope, to: Offset) = with(on) {
        drawText(unit, topLeft = Offset(to.x, to.y + digits.firstBaseline - unit.firstBaseline))
        drawText(digits, topLeft = Offset(to.x + unit.size.width + gap, to.y))
    }
}

/** One line, smaller until it fits, or cut short at the [least] part of its size. */
private fun TextMeasurer.fit(text: String, style: TextStyle, wide: Float, lines: Int = 1, least: Float = 0.66f): TextLayoutResult {
    val room = Constraints(maxWidth = wide.toInt().coerceAtLeast(1))
    for (part in generateSequence(1f) { it - 0.07f }.takeWhile { it > least }) measure(text, style.copy(fontSize = style.fontSize * part), maxLines = lines, softWrap = lines > 1, constraints = room).let { if (!it.hasVisualOverflow) return it }
    return measure(text, style.copy(fontSize = style.fontSize * least), TextOverflow.Ellipsis, maxLines = lines, softWrap = lines > 1, constraints = room)
}
