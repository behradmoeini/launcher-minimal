package app.olauncher.helper

import java.util.Calendar

/** Solar Hijri (Jalali) date, converted with the 33-year arithmetic rule (exact for 1300–1500). */
object PersianDate {
    private val months = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )
    private val weekdays = arrayOf("یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه")

    data class Date(val year: Int, val month: Int, val day: Int)

    fun fromGregorian(gy: Int, gm: Int, gd: Int): Date {
        val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + 365 * gy + (gy2 + 3) / 4 - (gy2 + 99) / 100 + (gy2 + 399) / 400 + gd + gDaysInMonth[gm - 1]
        var jy = -1595 + 33 * (days / 12053)
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm = if (days < 186) 1 + days / 31 else 7 + (days - 186) / 30
        val jd = 1 + if (days < 186) days % 31 else (days - 186) % 30
        return Date(jy, jm, jd)
    }

    fun today(cal: Calendar = Calendar.getInstance()): Date =
        fromGregorian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    fun toPersianDigits(s: String): String = buildString {
        for (c in s) append(if (c in '0'..'9') ('۰' + (c - '0')) else c)
    }

    /** e.g. "شنبه ۸ آذر" */
    fun format(cal: Calendar = Calendar.getInstance(), withWeekday: Boolean = true): String {
        val d = today(cal)
        val day = toPersianDigits(d.day.toString())
        val text = "$day ${months[d.month - 1]}"
        return if (withWeekday) "${weekdays[cal.get(Calendar.DAY_OF_WEEK) - 1]} $text" else text
    }
}
