package io.github.wahidalways.takakothay.reading

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class MorningTest {
    @Test
    fun `9 in the morning, once a day, at once when it was missed`() {
        fun next(now: String, ran: String?) = nextMorning(Instant.parse(now), ran?.let(LocalDate::parse)).toString()
        assertEquals("2026-12-23T03:00:00Z", next("2026-12-23T01:00:00Z", "2026-12-22"))
        assertEquals("2026-12-24T03:00:00Z", next("2026-12-23T03:01:00Z", "2026-12-23"))
        assertEquals("past, so Android calls at once", "2026-12-23T03:00:00Z", next("2026-12-23T09:00:00Z", "2026-12-20"))
        assertEquals("already the 24th in Dhaka", "2026-12-24T03:00:00Z", next("2026-12-23T19:00:00Z", "2026-12-23"))
    }
}
