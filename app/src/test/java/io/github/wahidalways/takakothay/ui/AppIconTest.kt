package io.github.wahidalways.takakothay.ui

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AppIconTest {
    private val context = RuntimeEnvironment.getApplication()

    private fun onHome() = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName), 0).map { it.activityInfo.name.substringAfterLast('.') }

    @Test
    fun `whichever you choose, the app has just that one icon`() {
        assertEquals(AppIcon.GREEN, AppIcon.of(context))
        assertEquals(listOf("Green"), onHome())
        (AppIcon.entries + AppIcon.GREEN).forEach {
            AppIcon.choose(context, it)
            assertEquals(it, AppIcon.of(context))
            assertEquals(listOf(it.name.lowercase().replaceFirstChar(Char::uppercase)), onHome())
        }
    }
}
