package app.olauncher.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.util.Calendar

/**
 * Settings and per-app state of the features this fork adds. Kept apart from [Prefs] so the
 * upstream file stays easy to merge, and so launch counts (written on every launch) never touch
 * the main preferences file.
 */
class Extras(context: Context) {
    companion object {
        const val FILE = "olauncher_plus"
        private const val COUNTS_FILE = "olauncher_plus_counts"
        private const val GROUPS_FILE = "olauncher_plus_groups"

        const val PERSIAN_OFF = 0
        const val PERSIAN_BESIDE = 1
        const val PERSIAN_ONLY = 2

        const val FONT_DEFAULT = 0
        const val FONT_SERIF = 1
        const val FONT_MONO = 2

        const val FOCUS_GROUP = "focus"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    private val counts: SharedPreferences = context.getSharedPreferences(COUNTS_FILE, Context.MODE_PRIVATE)
    private val groups: SharedPreferences = context.getSharedPreferences(GROUPS_FILE, Context.MODE_PRIVATE)

    // Home screen lines
    var persianDate: Int
        get() = prefs.getInt("persian_date", PERSIAN_OFF)
        set(v) = prefs.edit { putInt("persian_date", v) }
    /** Persian date in English letters ("8 Azar") instead of Persian script. */
    var persianLatin: Boolean
        get() = prefs.getBoolean("persian_latin", false)
        set(v) = prefs.edit { putBoolean("persian_latin", v) }
    var showNextEvent: Boolean
        get() = prefs.getBoolean("next_event", false)
        set(v) = prefs.edit { putBoolean("next_event", v) }
    var showNowPlaying: Boolean
        get() = prefs.getBoolean("now_playing", false)
        set(v) = prefs.edit { putBoolean("now_playing", v) }
    var showVerse: Boolean
        get() = prefs.getBoolean("verse_home", false)
        set(v) = prefs.edit { putBoolean("verse_home", v) }
    var verseOnLockScreen: Boolean
        get() = prefs.getBoolean("verse_lock", false)
        set(v) = prefs.edit { putBoolean("verse_lock", v) }
    var verseNotifiedDay: String
        get() = prefs.getString("verse_day", "").orEmpty()
        set(v) = prefs.edit { putString("verse_day", v) }
    var showGroupsOnHome: Boolean
        get() = prefs.getBoolean("groups_home", true)
        set(v) = prefs.edit { putBoolean("groups_home", v) }

    // Look
    /** Text opacity on the home screen, in percent. */
    var textOpacity: Int
        get() = prefs.getInt("text_opacity", 100)
        set(v) = prefs.edit { putInt("text_opacity", v) }
    /** Black over the wallpaper on the home screen, in percent (0 = off). */
    var wallpaperDim: Int
        get() = prefs.getInt("wallpaper_dim", 0)
        set(v) = prefs.edit { putInt("wallpaper_dim", v) }
    var font: Int
        get() = prefs.getInt("font", FONT_DEFAULT)
        set(v) = prefs.edit { putInt("font", v) }

    // Search
    var sortByUsage: Boolean
        get() = prefs.getBoolean("sort_usage", true)
        set(v) = prefs.edit { putBoolean("sort_usage", v) }

    /** Open the app by itself when a search leaves exactly one. Upstream's default was on. */
    var autoOpenSingle: Boolean
        get() = prefs.getBoolean("auto_open_single", false)
        set(v) = prefs.edit { putBoolean("auto_open_single", v) }

    // Mindful pause
    var mindfulApps: Set<String>
        get() = prefs.getStringSet("mindful_apps", emptySet()).orEmpty().toSet()
        set(v) = prefs.edit { putStringSet("mindful_apps", v) }
    var mindfulSeconds: Int
        get() = prefs.getInt("mindful_seconds", 5)
        set(v) = prefs.edit { putInt("mindful_seconds", v) }

    fun isMindful(pkg: String) = pkg in mindfulApps
    fun toggleMindful(pkg: String): Boolean {
        val now = mindfulApps.toMutableSet()
        val on = if (pkg in now) { now.remove(pkg); false } else { now.add(pkg); true }
        mindfulApps = now
        return on
    }

    // Focus mode: during [focusStart, focusEnd) only the "focus" group is listed
    var focusEnabled: Boolean
        get() = prefs.getBoolean("focus_on", false)
        set(v) = prefs.edit { putBoolean("focus_on", v) }
    var focusStart: Int
        get() = prefs.getInt("focus_start", 9)
        set(v) = prefs.edit { putInt("focus_start", v) }
    var focusEnd: Int
        get() = prefs.getInt("focus_end", 17)
        set(v) = prefs.edit { putInt("focus_end", v) }

    fun isFocusTime(now: Calendar = Calendar.getInstance()): Boolean {
        if (!focusEnabled) return false
        val h = now.get(Calendar.HOUR_OF_DAY)
        val s = focusStart
        val e = focusEnd
        return if (s == e) true else if (s < e) h in s until e else h >= s || h < e
    }

    // Launch counts, for ranking search results
    fun launchCount(pkg: String): Int = counts.getInt(pkg, 0)
    fun countLaunch(pkg: String) {
        // Older launches matter less: every 50 launches everything is halved
        val total = counts.getInt("#total", 0) + 1
        counts.edit {
            putInt(pkg, counts.getInt(pkg, 0) + 1)
            if (total >= 50) {
                counts.all.forEach { (k, v) -> if (k != "#total" && v is Int) putInt(k, v / 2) }
                putInt("#total", 0)
            } else putInt("#total", total)
        }
    }

    // Groups: one group name per app ("package|user")
    fun groupOf(key: String): String? = groups.getString(key, null)
    fun setGroup(key: String, group: String?) = groups.edit {
        if (group.isNullOrBlank()) remove(key) else putString(key, group.trim().lowercase())
    }
    fun allGroups(): List<String> =
        groups.all.values.filterIsInstance<String>().distinct().sorted()
    fun hasGroup(group: String): Boolean = groups.all.values.any { it == group }
}
