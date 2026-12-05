package dev.wonderdesk.chronicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class HolidaysTest {
    private fun day(country: String, y: Int, name: String) = Holidays.forYear(country, y).first { it.second == name }.first

    @Test fun easter_dates() {
        assertEquals(LocalDate.of(2024, 3, 31), Holidays.easter(2024))
        assertEquals(LocalDate.of(2025, 4, 20), Holidays.easter(2025))
        assertEquals(LocalDate.of(2026, 4, 5), Holidays.easter(2026))
        assertEquals(LocalDate.of(2038, 4, 25), Holidays.easter(2038))
    }

    @Test fun floating_holidays_2026() {
        assertEquals(LocalDate.of(2026, 11, 26), day("US", 2026, "Thanksgiving"))
        assertEquals(LocalDate.of(2026, 5, 25), day("US", 2026, "Memorial Day"))
        assertEquals(LocalDate.of(2026, 1, 19), day("US", 2026, "Martin Luther King Jr. Day"))
        assertEquals(LocalDate.of(2026, 5, 18), day("CA", 2026, "Victoria Day"))
        assertEquals(LocalDate.of(2026, 10, 12), day("CA", 2026, "Thanksgiving"))
        assertEquals(LocalDate.of(2026, 3, 15), day("GB", 2026, "Mother's Day"))
        assertEquals(LocalDate.of(2026, 8, 31), day("GB", 2026, "Summer bank holiday"))
    }

    @Test fun between_spans_years_filters_and_gives_unique_negative_ids() {
        val from = LocalDate.of(2026, 12, 20).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val to = LocalDate.of(2027, 1, 2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val list = Holidays.between("US", from, to)
        assertEquals(listOf("Christmas Eve", "Christmas Day", "New Year's Eve", "New Year's Day"), list.map { it.title })
        assertTrue(list.all { it.eventId < 0 && it.allDay })
        assertEquals(list.size, list.map { it.eventId }.toSet().size)
        assertEquals(listOf("Christmas Day"), Holidays.between("US", from, to, "day").filter { it.title.startsWith("Christmas") }.map { it.title })
        assertTrue(Holidays.between("", from, to).isEmpty())
    }
}
