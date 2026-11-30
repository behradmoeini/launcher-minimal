package app.olauncher.helper

import java.util.Calendar

/** Solar Hijri (Jalali) date, converted with the 33-year arithmetic rule (exact for 1300–1500). */
object PersianDate {
    private val months = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )
    private val weekdays = arrayOf("یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه", "شنبه")
    private val monthsLatin = arrayOf(
        "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
        "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
    )
    private val weekdaysLatin = arrayOf("Yekshanbe", "Doshanbe", "Seshanbe", "Chaharshanbe", "Panjshanbe", "Jome", "Shanbe")

    // Unicode "first strong isolate" ... "pop directional isolate": a right-to-left run inside a
    // left-to-right line (or the reverse) keeps its own order and never swaps places with the
    // text around it, whatever the language of the phone.
    private const val FSI = '\u2068'
    private const val PDI = '\u2069'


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

    /**
     * "شنبه ۸ آذر" in Persian script, or "Shanbe 8 Azar" in English letters with Western digits.
     * Wrapped in a directional isolate, so it can sit beside text of either direction.
     */
    fun format(cal: Calendar = Calendar.getInstance(), withWeekday: Boolean = true, latin: Boolean = false): String {
        val d = fromGregorian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        val weekday = cal.get(Calendar.DAY_OF_WEEK) - 1
        val text = if (latin) {
            val body = "${d.day} ${monthsLatin[d.month - 1]}"
            if (withWeekday) "${weekdaysLatin[weekday]} $body" else body
        } else {
            val body = "${toPersianDigits(d.day.toString())} ${months[d.month - 1]}"
            if (withWeekday) "${weekdays[weekday]} $body" else body
        }
        return "$FSI$text$PDI"
    }
}
