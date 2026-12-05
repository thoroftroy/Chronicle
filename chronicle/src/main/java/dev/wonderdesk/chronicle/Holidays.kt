package dev.wonderdesk.chronicle

import android.content.Context
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** Public holidays and well-known days, worked out on the phone (no account or internet needed). Shown as read-only all-day entries. */
object Holidays {
    val COUNTRIES = listOf("US" to "United States", "CA" to "Canada", "GB" to "United Kingdom")
    const val COLOR = 0xFF2E9E44.toInt()

    /** The chosen country, or "" for none. Defaults to the phone's country when it is one we know. */
    fun country(c: Context): String {
        val p = c.getSharedPreferences("chronicle", Context.MODE_PRIVATE)
        if (p.contains("holidays")) return p.getString("holidays", "") ?: ""
        val here = java.util.Locale.getDefault().country
        return if (COUNTRIES.any { it.first == here }) here else ""
    }
    fun setCountry(c: Context, code: String) = c.getSharedPreferences("chronicle", Context.MODE_PRIVATE).edit().putString("holidays", code).apply()

    /** Western (Gregorian) Easter Sunday: the anonymous Gregorian algorithm. */
    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(y, month, day)
    }

    private fun nth(y: Int, month: Int, dow: DayOfWeek, n: Int) = LocalDate.of(y, month, 1).with(TemporalAdjusters.dayOfWeekInMonth(n, dow))
    private fun last(y: Int, month: Int, dow: DayOfWeek) = LocalDate.of(y, month, 1).with(TemporalAdjusters.lastInMonth(dow))

    fun forYear(country: String, y: Int): List<Pair<LocalDate, String>> {
        val e = easter(y)
        val mon = DayOfWeek.MONDAY; val sun = DayOfWeek.SUNDAY
        return when (country) {
            "US" -> listOf(
                LocalDate.of(y, 1, 1) to "New Year's Day", nth(y, 1, mon, 3) to "Martin Luther King Jr. Day", LocalDate.of(y, 2, 14) to "Valentine's Day",
                nth(y, 2, mon, 3) to "Presidents' Day", LocalDate.of(y, 3, 17) to "St. Patrick's Day", e to "Easter", nth(y, 5, sun, 2) to "Mother's Day",
                last(y, 5, mon) to "Memorial Day", nth(y, 6, sun, 3) to "Father's Day", LocalDate.of(y, 6, 19) to "Juneteenth", LocalDate.of(y, 7, 4) to "Independence Day",
                nth(y, 9, mon, 1) to "Labor Day", nth(y, 10, mon, 2) to "Columbus Day", LocalDate.of(y, 10, 31) to "Halloween", LocalDate.of(y, 11, 11) to "Veterans Day",
                nth(y, 11, DayOfWeek.THURSDAY, 4) to "Thanksgiving", LocalDate.of(y, 12, 24) to "Christmas Eve", LocalDate.of(y, 12, 25) to "Christmas Day",
                LocalDate.of(y, 12, 31) to "New Year's Eve")
            "CA" -> listOf(
                LocalDate.of(y, 1, 1) to "New Year's Day", LocalDate.of(y, 2, 14) to "Valentine's Day", nth(y, 2, mon, 3) to "Family Day", e.minusDays(2) to "Good Friday",
                e to "Easter", e.plusDays(1) to "Easter Monday", nth(y, 5, sun, 2) to "Mother's Day",
                LocalDate.of(y, 5, 24).with(TemporalAdjusters.previousOrSame(mon)) to "Victoria Day", nth(y, 6, sun, 3) to "Father's Day", LocalDate.of(y, 7, 1) to "Canada Day",
                nth(y, 8, mon, 1) to "Civic Holiday", nth(y, 9, mon, 1) to "Labour Day", LocalDate.of(y, 9, 30) to "National Day for Truth and Reconciliation",
                nth(y, 10, mon, 2) to "Thanksgiving", LocalDate.of(y, 10, 31) to "Halloween", LocalDate.of(y, 11, 11) to "Remembrance Day",
                LocalDate.of(y, 12, 25) to "Christmas Day", LocalDate.of(y, 12, 26) to "Boxing Day", LocalDate.of(y, 12, 31) to "New Year's Eve")
            "GB" -> listOf(
                LocalDate.of(y, 1, 1) to "New Year's Day", LocalDate.of(y, 2, 14) to "Valentine's Day", e.minusDays(21) to "Mother's Day", e.minusDays(2) to "Good Friday",
                e to "Easter Sunday", e.plusDays(1) to "Easter Monday", nth(y, 5, mon, 1) to "Early May bank holiday", last(y, 5, mon) to "Spring bank holiday",
                nth(y, 6, sun, 3) to "Father's Day", last(y, 8, mon) to "Summer bank holiday", LocalDate.of(y, 10, 31) to "Halloween", LocalDate.of(y, 11, 5) to "Bonfire Night",
                nth(y, 11, sun, 2) to "Remembrance Sunday", LocalDate.of(y, 12, 25) to "Christmas Day", LocalDate.of(y, 12, 26) to "Boxing Day", LocalDate.of(y, 12, 31) to "New Year's Eve")
            else -> emptyList()
        }
    }

    /** Holidays between two times, as all-day entries (negative ids, so they are never opened for editing). */
    fun between(country: String, from: Long, to: Long, query: String? = null): List<Occurrence> {
        if (country.isEmpty() || to <= from) return emptyList()
        val first = java.time.Instant.ofEpochMilli(from).atZone(ZoneOffset.UTC).toLocalDate()
        val lastDay = java.time.Instant.ofEpochMilli(to - 1).atZone(ZoneOffset.UTC).toLocalDate()
        return (first.year..lastDay.year).flatMap { forYear(country, it) }
            .filter { (d, name) -> !d.isBefore(first) && !d.isAfter(lastDay) && (query.isNullOrBlank() || name.contains(query, ignoreCase = true)) }
            .map { (d, name) ->
                val start = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                Occurrence(-(d.toEpochDay() * 100 + (name.hashCode() and 63)) - 1, name, start, start + 86_400_000L, true, COLOR, "", -2L, false)
            }
    }
}
