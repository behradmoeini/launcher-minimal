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

        const val OFF = 0
        const val TOP = 1
        const val BOTTOM = 2

        const val W_EVENT = "event"
        const val W_MUSIC = "music"
        const val W_VERSE = "verse"
        const val W_NOTE = "note"
        const val W_PROGRESS = "progress"
        const val W_NOWRUZ = "nowruz"
        const val W_GROUPS = "groups"
        val ALL_WIDGETS = listOf(W_EVENT, W_MUSIC, W_VERSE, W_NOTE, W_PROGRESS, W_NOWRUZ, W_GROUPS)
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
    // Home widgets: each one is off, under the clock (top) or under the apps (bottom), in an
    // order the user sets. The old on/off switches read and write the placement.
    fun placement(id: String): Int = prefs.getInt("w_place_$id", defaultPlacement(id))
    fun setPlacement(id: String, place: Int) = prefs.edit { putInt("w_place_$id", place) }
    private fun defaultPlacement(id: String) = when (id) {
        W_EVENT -> if (prefs.getBoolean("next_event", false)) TOP else OFF
        W_MUSIC -> if (prefs.getBoolean("now_playing", false)) TOP else OFF
        W_VERSE -> if (prefs.getBoolean("verse_home", false)) TOP else OFF
        W_GROUPS -> if (prefs.getBoolean("groups_home", true)) BOTTOM else OFF
        else -> OFF
    }

    var widgetOrder: List<String>
        get() {
            val saved = prefs.getString("w_order", null)?.split(',')?.filter { it in ALL_WIDGETS }.orEmpty()
            return saved + ALL_WIDGETS.filter { it !in saved }
        }
        set(v) = prefs.edit { putString("w_order", v.joinToString(",")) }

    fun moveWidgetUp(id: String) {
        val list = widgetOrder.toMutableList()
        val i = list.indexOf(id)
        if (i > 0) { list.removeAt(i); list.add(i - 1, id); widgetOrder = list }
    }

    var showNextEvent: Boolean
        get() = placement(W_EVENT) != OFF
        set(v) = setPlacement(W_EVENT, if (v) TOP else OFF)
    var showNowPlaying: Boolean
        get() = placement(W_MUSIC) != OFF
        set(v) = setPlacement(W_MUSIC, if (v) TOP else OFF)
    var showVerse: Boolean
        get() = placement(W_VERSE) != OFF
        set(v) = setPlacement(W_VERSE, if (v) TOP else OFF)
    var showGroupsOnHome: Boolean
        get() = placement(W_GROUPS) != OFF
        set(v) = setPlacement(W_GROUPS, if (v) BOTTOM else OFF)

    /** Couplet font: 0 Vazirmatn, 1 IranNastaliq, 2 the system font. */
    var verseFont: Int
        get() = prefs.getInt("verse_font", 0)
        set(v) = prefs.edit { putInt("verse_font", v) }
    var verseOnLockScreen: Boolean
        get() = prefs.getBoolean("verse_lock", false)
        set(v) = prefs.edit { putBoolean("verse_lock", v) }
    var verseNotifiedDay: String
        get() = prefs.getString("verse_day", "").orEmpty()
        set(v) = prefs.edit { putString("verse_day", v) }
    var note: String
        get() = prefs.getString("note", "").orEmpty()
        set(v) = prefs.edit { putString("note", v.trim()) }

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
