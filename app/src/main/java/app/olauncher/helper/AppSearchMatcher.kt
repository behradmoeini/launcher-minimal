package app.olauncher.helper

import java.text.Normalizer

private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
private val separatorsRegex = Regex("[-_+,.`'\\s\\p{Z}\\u200c]")

// Standard Persian keyboard (ISIRI 9147) against the QWERTY keys under the same fingers: typing
// with the wrong layout still finds the app, in both directions ("تثمثلقشئ" finds Telegram,
// "jgdvhl" finds an app named "تلگرام").
private const val QWERTY = "qwertyuiop[]asdfghjkl;'zxcvbnm,"
private const val PERSIAN = "ضصثقفغعهخحجچشسیبلاتنمکگظطزرذدپو"
private val faToEn: Map<Char, Char> = PERSIAN.zip(QWERTY).toMap() + mapOf('ئ' to 'm', 'ي' to 'd', 'ك' to ';')
private val enToFa: Map<Char, Char> = QWERTY.zip(PERSIAN).toMap()

private fun String.swapLayout(): String? {
    var changed = false
    val out = buildString {
        for (c in this@swapLayout) {
            val m = faToEn[c] ?: enToFa[c.lowercaseChar()]
            if (m != null) changed = true
            append(m ?: c)
        }
    }
    return if (changed) out else null
}

private fun CharSequence.normalizeForSearch(): String =
    Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(diacriticsRegex, "")
        .replace(separatorsRegex, "")
        .replace('ي', 'ی').replace('ك', 'ک')
        .lowercase()

private fun words(label: String): List<String> =
    Normalizer.normalize(label, Normalizer.Form.NFD).replace(diacriticsRegex, "").lowercase()
        .split(Regex("[\\s\\p{Z}\\-_.]+")).filter { it.isNotEmpty() }

/** Damerau-free edit distance, stopping early once it passes [max]. */
private fun withinEdits(a: String, b: String, max: Int): Boolean {
    if (kotlin.math.abs(a.length - b.length) > max) return false
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        var rowMin = cur[0]
        for (j in 1..b.length) {
            cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            rowMin = minOf(rowMin, cur[j])
        }
        if (rowMin > max) return false
        prev = cur
    }
    return prev[b.length] <= max
}

/**
 * How well [appLabel] answers [query]: 0 is no match, higher is better.
 * 100 label starts with the query, 80 a word starts with it, 60 contains it, 50 initials
 * ("gm" → Google Maps), 30 one typo ("tlegram"), 20 typed in the other keyboard layout.
 */
fun appLabelScore(appLabel: String, query: CharSequence): Int {
    val q = query.normalizeForSearch()
    if (q.isEmpty()) return 0
    val score = directScore(appLabel, q)
    if (score > 0) return score
    val swapped = query.toString().swapLayout()?.normalizeForSearch()
    if (!swapped.isNullOrEmpty() && directScore(appLabel, swapped) >= 50) return 20
    return 0
}

private fun directScore(appLabel: String, q: String): Int {
    val label = appLabel.normalizeForSearch()
    if (label.startsWith(q)) return 100
    val w = words(appLabel)
    if (w.any { it.normalizeForSearch().startsWith(q) }) return 80
    if (label.contains(q)) return 60
    if (q.length >= 2 && w.size >= 2 && w.joinToString("") { it.take(1) }.startsWith(q)) return 50
    if (q.length >= 4) {
        val max = if (q.length >= 7) 2 else 1
        if (w.any { withinEdits(q, it.normalizeForSearch().take(q.length + 1), max) || withinEdits(q, it.normalizeForSearch(), max) }) return 30
    }
    return 0
}

/** Kept for callers that only need yes or no. */
fun appLabelMatches(appLabel: String, query: CharSequence): Boolean =
    query.isBlank() || appLabelScore(appLabel, query) > 0
