package io.github.wahidalways.takakothay.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    @Test fun `a later version is newer, by number and not by letter`() {
        assertTrue("1.10".isNewerThan("1.9"))
        assertTrue("1.0.1".isNewerThan("1.0"))
        assertTrue("1.0".isNewerThan("0.0.1-debug"))
        assertFalse("1.0".isNewerThan("1.0.0"))
        assertFalse("0.9.9".isNewerThan("1.0"))
    }

    @Test fun `only a version is taken from a release`() {
        assertEquals("1.2.3", versionIn("v1.2.3"))
        assertEquals("1.2", versionIn("1.2"))
        for (odd in listOf("", "latest", "v1", "1.2-beta", "1.2 https://example.com", "99999.1")) assertNull(odd, versionIn(odd))
    }
}
