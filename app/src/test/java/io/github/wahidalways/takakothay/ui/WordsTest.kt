package io.github.wahidalways.takakothay.ui

import android.content.res.Configuration
import io.github.wahidalways.takakothay.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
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
}
