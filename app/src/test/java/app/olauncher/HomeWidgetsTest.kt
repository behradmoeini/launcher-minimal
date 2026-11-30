package app.olauncher

import app.olauncher.helper.HomeWidgets
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class HomeWidgetsTest {
    private fun cal(y: Int, m: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { set(y, m - 1, d, h, 0) }

    @Test fun nowruzCountdown() {
        assertEquals(0, HomeWidgets.daysToNowruz(cal(2026, 3, 21)))   // 1 Farvardin 1405
        assertEquals(1, HomeWidgets.daysToNowruz(cal(2026, 3, 20)))
        assertEquals(111, HomeWidgets.daysToNowruz(cal(2026, 11, 30))) // to 21 Mar 2027
    }

    @Test fun progress() {
        assertEquals(50, HomeWidgets.progress(cal(2026, 6, 1, 12)).first)
        assertEquals(0, HomeWidgets.progress(cal(2026, 1, 1, 0)).second)
    }

    @Test fun bar() = assertEquals("▰▰▰▰▰▰▱▱▱▱", HomeWidgets.bar(63))
}
