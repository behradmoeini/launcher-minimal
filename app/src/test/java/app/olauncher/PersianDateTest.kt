package app.olauncher

import app.olauncher.helper.PersianDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PersianDateTest {
    @Test
    fun knownDates() {
        assertEquals(PersianDate.Date(1403, 1, 1), PersianDate.fromGregorian(2024, 3, 20))
        assertEquals(PersianDate.Date(1404, 1, 1), PersianDate.fromGregorian(2025, 3, 21))
        assertEquals(PersianDate.Date(1405, 9, 8), PersianDate.fromGregorian(2026, 11, 29))
        assertEquals(PersianDate.Date(1399, 12, 30), PersianDate.fromGregorian(2021, 3, 20))
        assertEquals(PersianDate.Date(1357, 11, 22), PersianDate.fromGregorian(1979, 2, 11))
    }

    @Test
    fun digits() = assertEquals("۱۴۰۵", PersianDate.toPersianDigits("1405"))
}
