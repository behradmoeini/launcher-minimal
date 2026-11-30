package app.olauncher.helper

import java.util.Calendar

/** Small text widgets computed when the home screen appears; nothing here runs on a timer. */
object HomeWidgets {
    /** Percent of the day and of the year gone, e.g. (63, 91). */
    fun progress(now: Calendar = Calendar.getInstance()): Pair<Int, Int> {
        val minutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        val day = minutes * 100 / (24 * 60)
        val daysInYear = now.getActualMaximum(Calendar.DAY_OF_YEAR)
        val year = (now.get(Calendar.DAY_OF_YEAR) - 1) * 100 / daysInYear
        return day to year
    }

    /** Ten-cell bar for a percentage: "▰▰▰▰▰▰▱▱▱▱". */
    fun bar(percent: Int): String {
        val filled = (percent.coerceIn(0, 100) + 5) / 10
        return "▰".repeat(filled) + "▱".repeat(10 - filled)
    }

    /** Days until the next 1 Farvardin (Nowruz); 0 on Nowruz itself. */
    fun daysToNowruz(now: Calendar = Calendar.getInstance()): Int {
        val c = now.clone() as Calendar
        for (i in 0..366) {
            val d = PersianDate.fromGregorian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
            if (d.month == 1 && d.day == 1) return i
            c.add(Calendar.DAY_OF_YEAR, 1)
        }
        return -1
    }
}
