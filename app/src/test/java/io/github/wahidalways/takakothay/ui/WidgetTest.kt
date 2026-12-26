package io.github.wahidalways.takakothay.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.util.SizeF
import android.widget.FrameLayout
import android.widget.RemoteViews
import io.github.wahidalways.takakothay.R
import io.github.wahidalways.takakothay.core.DHAKA
import io.github.wahidalways.takakothay.core.Direction
import io.github.wahidalways.takakothay.core.EntryKind
import io.github.wahidalways.takakothay.core.Money
import io.github.wahidalways.takakothay.core.MonthPlan
import io.github.wahidalways.takakothay.core.MonthWay
import io.github.wahidalways.takakothay.core.defaultCountAs
import io.github.wahidalways.takakothay.data.Accent
import io.github.wahidalways.takakothay.data.CategoryRow
import io.github.wahidalways.takakothay.data.Checks
import io.github.wahidalways.takakothay.data.EntryLine
import io.github.wahidalways.takakothay.data.Secret
import java.io.File
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
class WidgetTest {
    private val today = LocalDate.of(2026, 12, 26)
    private var next = 0L

    private fun words(language: String): Context = RuntimeEnvironment.getApplication().let { app -> app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)); densityDpi = 480 }) }

    private fun spent(on: Int, taka: Long, kind: EntryKind = EntryKind.PAYMENT) = EntryLine(
        ++next, if (kind == EntryKind.RECEIVED) Direction.IN else Direction.OUT, kind, kind.defaultCountAs(), taka * 100, Money.BDT, 0,
        today.withDayOfMonth(on).atTime(13, 30).atZone(DHAKA).toInstant().toEpochMilli(), 1, null, null, "Shop", "SHOP", 1, "", null,
    )

    private fun data(plan: Long?, vararg on: EntryLine) = EntriesData(
        on.sortedByDescending { it.occurredAt }, emptyList(), listOf("food", "family", "fees", "other", "saved").mapIndexed { i, key -> CategoryRow(i + 1L, key, colour = "other") }, emptyList(), Checks(emptyList(), emptyList(), 0), MonthWay.CALENDAR, plan = plan?.let { MonthPlan(false, it * 100) },
    )

    @Test fun `it says what Home says`() {
        val said = data(15_000, spent(3, 4_560), spent(26, 125)).widgetSays(words("en"), today, emptySet())
        assertEquals("Left to spend, Tk 10,315, Tk 1,719 a day, 6 more days", said.spoken)
        assertEquals("6 more days", said.days)
        assertEquals(4_685 / 15_000f, said.used!!, 0.001f)
        assertEquals(26 / 31f, said.gone!!, 0.001f)
        assertFalse(said.short)
    }

    @Test fun `a tight month and one over the plan are told apart`() {
        val tight = data(15_000, spent(1, 6_000), spent(9, 6_000), spent(25, 2_500)).widgetSays(words("en"), today, emptySet())
        assertEquals("Left to spend, Tk 500, May run short by month end, 6 more days", tight.spoken)
        assertTrue(tight.short)
        assertEquals("Over your plan, Tk 1,000, May run short by month end, 6 more days", data(5_000, spent(3, 6_000)).widgetSays(words("en"), today, emptySet()).spoken)
    }

    @Test fun `without a plan it says what you spent`() {
        val said = data(null, spent(3, 4_560), spent(26, 125)).widgetSays(words("bn"), today, emptySet())
        assertEquals("এ মাসে খরচ, ৳৪,৬৮৫, আজ ৳১২৫, ৩১ দিনের ২৬ দিন গেছে", said.spoken)
        assertNull(said.used)
    }

    /** Anyone can see a home screen, so neither the band nor the amber may tell what the dots hide (R42, R70). */
    @Test fun `hidden money leaves no trace`() {
        for (plan in listOf(15_000L, 5_000, null)) {
            val said = data(plan, spent(3, 6_000)).widgetSays(words("en"), today, setOf(Secret.ALL))
            assertEquals("Tk ••••", said.figure)
            assertEquals("Tap to open", said.foot)
            assertNull(said.used)
            assertNull(said.gone)
            assertFalse(said.short)
        }
        assertEquals("Left to spend", data(5_000, spent(3, 6_000)).widgetSays(words("en"), today, setOf(Secret.ALL)).label)
    }

    /** 20,000 came in and 5,000 is put by: what's left, with what you spent, would add up to the income. */
    @Test fun `a hidden salary isn't told by what's left`() {
        val saving = data(null, spent(1, 20_000, EntryKind.RECEIVED).copy(categoryId = null, isSalary = true, known = true), spent(3, 1_000)).copy(plan = MonthPlan(true, 5_000_00))
        assertEquals("Left to spend", saving.widgetSays(words("en"), today, emptySet()).label)
        assertEquals("Spent this month, Tk 1,000", saving.widgetSays(words("en"), today, setOf(Secret.SALARY)).spoken.substringBefore(", Today"))
    }

    /** Every size a launcher may give, down to one cell high, with the words in both languages. The pictures are for the eye: build/widget. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun `it draws in every size`() {
        val to = File("build/widget").apply { mkdirs() }
        for (language in listOf("en", "bn")) {
            val words = words(language)
            val states = mapOf(
                "plan" to data(15_000, spent(3, 4_560), spent(26, 125)).widgetSays(words, today, emptySet()),
                "short" to data(15_000, spent(1, 6_000), spent(9, 6_000), spent(25, 2_500)).widgetSays(words, today, emptySet()),
                "over" to data(5_000, spent(3, 1_36_000)).widgetSays(words, today, emptySet()),
                "none" to data(null, spent(3, 4_560), spent(26, 125)).widgetSays(words, today, emptySet()),
                "dots" to data(15_000, spent(3, 4_560)).widgetSays(words, today, setOf(Secret.ALL)),
                "begin" to WidgetSays("Taka Kothay", null, words.getString(R.string.widget_begin)),
            )
            for ((state, says) in states) for ((name, size) in SIZES) for (dark in listOf(false, true)) {
                val picture = drawWidget(words, says, paletteOf(Accent.GREEN, dark), size)
                assertEquals((size.width * 3).toInt() to (size.height * 3).toInt(), picture.width to picture.height)
                assertEquals("its corner is cut", 0, picture.getPixel(0, 0) ushr 24)
                assertEquals("and the rest is whole", 255, picture.getPixel(picture.width / 2, picture.height / 2) ushr 24)
                File(to, "$language-$state-$name${if (dark) "-dark" else ""}.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    /** A launcher shows only the views Android lets into a widget, and "Can't load widget" for any other. */
    @Test fun `the layouts load on a home screen`() {
        for (layout in listOf(R.layout.widget_strip, R.layout.widget_corner)) {
            val app = RuntimeEnvironment.getApplication()
            assertNotNull(RemoteViews(app.packageName, layout).apply(app, FrameLayout(app)).findViewById(R.id.write))
        }
    }

    private companion object {
        val SIZES = mapOf("phone" to SizeF(385f, 200f), "wide" to SizeF(371f, 176f), "low" to SizeF(371f, 110f), "narrow" to SizeF(260f, 160f), "small" to SizeF(177f, 172f), "tiny" to SizeF(130f, 110f))
    }
}
