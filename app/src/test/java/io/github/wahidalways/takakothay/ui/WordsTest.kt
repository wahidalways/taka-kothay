package io.github.wahidalways.takakothay.ui

import android.content.res.Configuration
import android.graphics.Paint
import io.github.wahidalways.takakothay.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class WordsTest {
    /** Compose has its own "selected", with a British and an Indian one, and those win over our English, which names no country. */
    @Test fun `no word of ours goes by a library's name`() {
        val app = RuntimeEnvironment.getApplication()
        // Nobody translates to Esperanto, so that one shows our own
        val (ours, shown) = listOf(Locale.forLanguageTag("eo"), Locale.UK).map { l -> app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(l) }).resources }
        val ids = R.string::class.java.fields.associate { it.name to it.getInt(null) }
        assertEquals(ids.mapValues { ours.getString(it.value) }, ids.mapValues { shown.getString(it.value) })
    }

    /** One line in English is one line in Bangla too, on a narrow phone and a common one (owner, 26 Dec). A page shouldn't change shape with the language. */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun `a line fits both languages or neither`() {
        val app = RuntimeEnvironment.getApplication()
        val paint = Paint().apply { typeface = app.resources.getFont(R.font.anek_regular); textSize = 16f }
        val (english, bangla) = listOf(Locale.UK, Locale.forLanguageTag("bn")).map { l -> app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(l) }).resources }
        fun wide(text: String, bn: Boolean) = paint.measureText(text.replace("%1\$s", if (bn) "৳৪,২০০" else "Tk 4,200").replace(Regex("%[2-9]\\\$s"), if (bn) "২৬ ডিসে" else "26 Dec"))
        val words = R.string::class.java.fields.filter { it.name !in APART }.map { it.name to it.getInt(null) }.filter { (_, id) -> english.getResourceEntryName(id) in OURS }
            .map { (name, id) -> Triple(name, english.getString(id), bangla.getString(id)) } +
            R.plurals::class.java.fields.map { it.getInt(null) }.filter { english.getResourceEntryName(it) in OURS }.map { Triple(english.getResourceEntryName(it), english.getQuantityString(it, 2), bangla.getQuantityString(it, 2)) }
        // The real font, not a stand-in that counts letters
        assertTrue(wide("iiiiiiiiii", false) < wide("mmmmmmmmmm", false) / 2)
        val uneven = words.mapNotNull { (name, en, bn) ->
            val both = listOf(wide(en, false), wide(bn, true))
            "$name $both".takeIf { SIZES.any { room -> both.any { it <= room } && both.any { it > room } } }
        }
        assertTrue(uneven.joinToString("\n"), uneven.isEmpty())
    }

    private companion object {
        /** The room beside 24 dp margins on a phone 360 dp wide, and on one of 423. */
        val SIZES = listOf(312, 375)

        /** Its four parts are never as long as the samples. */
        val APART = setOf("report_day_sums")

        /** Compose brings words of its own. */
        val OURS = Regex("name=\"(\\w+)\"").findAll(File("src/main/res/values/strings.xml").readText()).map { it.groupValues[1] }.toSet()
    }
}
