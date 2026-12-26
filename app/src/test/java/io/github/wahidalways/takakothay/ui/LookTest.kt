package io.github.wahidalways.takakothay.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.wahidalways.takakothay.data.Accent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LookTest {
    /** One palette for every screen, so a new one can't drift from the rest. */
    @Test fun `only Look has colours of its own`() {
        val own = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Look.kt" && "Color(0x" in it.readText() }.map { it.name }.toList()
        assertEquals(emptyList<String>(), own)
    }

    /** Q8: 4.5 to 1 for words, on everything they stand on. */
    @Test fun `words can be read in light and dark`() {
        for (c in Accent.entries.flatMap { listOf(paletteOf(it, false), paletteOf(it, true), paletteOf(it, true, black = true)) }) {
            for (ink in listOf(c.ink, c.ink2, c.ink3, c.accText)) for (back in listOf(c.page, c.card, c.raised, c.top, c.nav, c.paper, c.paperFoot)) readable(ink, back)
            for ((ink, back) in listOf(c.onAcc to c.acc, c.onAccCtr to c.accCtr, c.onInv to c.inv, c.accInv to c.inv, c.short to c.card, c.onBandCtr to c.bandCtr, c.danger to c.nav, c.danger to c.top, c.onDanger to c.danger, OtherApps.ink to OtherApps.muse, OtherApps.ink to OtherApps.shono)) readable(ink, back)
            for (ink in listOf(Band.ink, Band.ink2.compositeOver(c.band), c.bandBright, Band.short)) readable(ink, c.band)
        }
    }

    /** In dark a field's box had the sheet's own colour, so nobody could see where to tap (owner, 25 Dec). */
    @Test fun `a box on a sheet can be seen`() {
        for (accent in Accent.entries) for (c in listOf(paletteOf(accent, false), paletteOf(accent, true), paletteOf(accent, true, black = true))) assertNotEquals("$accent", c.top, c.raised)
    }

    /** 3 to 1 for a chart's parts and the categories' dots, on the pages and cards they stand on (owner, 26 Dec). */
    @Test fun `a chart's parts can be seen`() {
        for (c in Accent.entries.flatMap { listOf(paletteOf(it, false), paletteOf(it, true), paletteOf(it, true, black = true)) })
            for (part in listOf(c.first, c.second, c.third, c.rest) + c.categories.values) for (back in listOf(c.nav, c.card)) readable(part, back, 3f)
    }

    private fun readable(ink: Color, back: Color, least: Float = 4.5f) {
        val (a, b) = listOf(ink.luminance(), back.luminance()).sortedDescending()
        assertTrue("$ink on $back", (a + 0.05f) / (b + 0.05f) >= least)
    }
}
