package app.olauncher

import app.olauncher.helper.Verses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class VersesTest {
    @Test
    fun everyVerseComesRound() {
        val cal = Calendar.getInstance().apply { set(2026, 0, 1) }
        val seen = (0 until Verses.all.size).map {
            Verses.ofDay(cal).also { cal.add(Calendar.DAY_OF_YEAR, 1) }
        }.toSet()
        assertEquals(Verses.all.size, seen.size)
    }

    @Test
    fun sameDaySameVerse() {
        val a = Calendar.getInstance().apply { set(2026, 10, 30, 0, 5) }
        val b = Calendar.getInstance().apply { set(2026, 10, 30, 23, 55) }
        assertEquals(Verses.ofDay(a), Verses.ofDay(b))
    }

    @Test
    fun wellFormed() = Verses.all.forEach {
        assertTrue(it.first.isNotBlank() && it.second.isNotBlank() && it.poet.isNotBlank())
        assertTrue("half-lines are not repeated", it.first != it.second)
    }
}
