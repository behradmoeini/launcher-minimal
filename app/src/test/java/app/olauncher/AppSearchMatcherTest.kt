package app.olauncher

import app.olauncher.helper.appLabelScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchMatcherTest {
    @Test fun prefixBeatsContains() =
        assertTrue(appLabelScore("Telegram", "tel") > appLabelScore("Hotel finder", "tel"))

    @Test fun wordPrefix() = assertEquals(80, appLabelScore("Google Maps", "map"))
    @Test fun initials() = assertEquals(50, appLabelScore("Google Maps", "gm"))
    @Test fun oneTypo() = assertTrue(appLabelScore("Telegram", "tlegram") > 0)
    @Test fun noFalseTypoOnShort() = assertEquals(0, appLabelScore("Maps", "mxp"))
    @Test fun diacritics() = assertTrue(appLabelScore("Café", "cafe") > 0)
    @Test fun wrongLayoutPersianForLatin() = assertTrue(appLabelScore("Telegram", "فثمثلقشئ") > 0)
    @Test fun wrongLayoutLatinForPersian() = assertTrue(appLabelScore("تلگرام", "jg'vhl") > 0)
    @Test fun persianDirect() = assertEquals(100, appLabelScore("تلگرام", "تلگ"))
    @Test fun unrelated() = assertEquals(0, appLabelScore("Calculator", "zzz"))
}
