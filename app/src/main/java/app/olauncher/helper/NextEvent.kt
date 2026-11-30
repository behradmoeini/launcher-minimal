package app.olauncher.helper

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.text.format.DateFormat
import java.util.Calendar
import java.util.Date

/** The next calendar event within a day, as one short line ("14:00  Standup"), or null. */
object NextEvent {
    fun hasPermission(context: Context) =
        context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private var cached: String? = null
    private var cachedAt = 0L

    /** Cached for two minutes: returning to the home screen often should not query each time. */
    @Synchronized
    fun line(context: Context): String? {
        if (!hasPermission(context)) return null
        val nowMs = System.currentTimeMillis()
        if (nowMs - cachedAt < 2 * 60 * 1000L) return cached
        return query(context).also { cached = it; cachedAt = nowMs }
    }

    fun invalidate() { cachedAt = 0L }

    private fun query(context: Context): String? {
        val now = System.currentTimeMillis()
        val end = now + 24 * 60 * 60 * 1000L
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, now - 12 * 60 * 60 * 1000L)
            ContentUris.appendId(it, end)
        }.build()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
        )
        return try {
            context.contentResolver.query(
                uri, projection,
                "${CalendarContract.Instances.VISIBLE} = 1",
                null, "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { c ->
                val today = Calendar.getInstance()
                while (c.moveToNext()) {
                    val title = c.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val begin = c.getLong(1)
                    val finish = c.getLong(2)
                    val allDay = c.getInt(3) == 1
                    if (allDay) {
                        // All-day instances are stored in UTC midnight; show only today's
                        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = begin }
                        if (utc.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) &&
                            utc.get(Calendar.YEAR) == today.get(Calendar.YEAR)) return@use title
                        continue
                    }
                    if (finish < now) continue
                    if (begin > end) break
                    val time = DateFormat.getTimeFormat(context).format(Date(begin))
                    val cal = Calendar.getInstance().apply { timeInMillis = begin }
                    val prefix = if (cal.get(Calendar.DAY_OF_YEAR) != today.get(Calendar.DAY_OF_YEAR)) "› " else ""
                    return@use if (begin <= now) "● $title" else "$prefix$time  $title"
                }
                null
            }
        } catch (e: Exception) {
            null
        }
    }
}
