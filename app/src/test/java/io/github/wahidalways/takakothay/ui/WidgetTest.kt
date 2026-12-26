package io.github.wahidalways.takakothay.ui

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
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
import org.robolectric.annotation.Config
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
    @Test @Config(qualifiers = "xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE) fun `it draws in every size`() {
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
                val (told, real) = size
                val card = words.widgetViews(words, says, listOf(paletteOf(Accent.GREEN, dark)), told).apply(words, FrameLayout(words))
                val wide = (real.width * 3).toInt()
                val high = (real.height * 3).toInt()
                card.measure(View.MeasureSpec.makeMeasureSpec(wide, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(high, View.MeasureSpec.EXACTLY))
                card.layout(0, 0, wide, high)
                for (id in listOf(R.id.says, R.id.write)) card.findViewById<ImageView>(id).let { v ->
                    val m = FloatArray(9).also(v.imageMatrix::getValues)
                    assertEquals("the words never stretch", m[Matrix.MSCALE_X], m[Matrix.MSCALE_Y], 0.001f)
                    assertTrue("nor shrink much: $state $name ${m[0]}", name == "onerow" || m[0] > 0.85f)
                }
                val picture = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
                card.draw(Canvas(picture))
                assertEquals("it covers the whole card", 255, picture.getPixel(wide / 2, high / 2) ushr 24)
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
/** What the launcher says, and what it gives. The first two are a OnePlus: it counts the name under the widget in. */
        val SIZES = mapOf(
            "phone" to (SizeF(320f, 223f) to SizeF(328f, 170f)), "phonesmall" to (SizeF(118f, 223f) to SizeF(127f, 170f)),
            "wide" to same(371f, 176f), "low" to same(371f, 110f), "narrow" to same(260f, 160f), "small" to same(177f, 172f), "tiny" to same(130f, 110f), "onerow" to (SizeF(320f, 110f) to SizeF(328f, 70f)), "tall" to same(330f, 310f),
        )
        private fun same(wide: Float, high: Float) = SizeF(wide, high).let { it to it }
    }
}
