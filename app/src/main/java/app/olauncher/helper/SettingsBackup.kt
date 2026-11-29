package app.olauncher.helper

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/** All launcher settings as one JSON file, and back. Update state is never included. */
object SettingsBackup {
    private val FILES = listOf("app.olauncher", "olauncher_plus", "olauncher_plus_groups", "olauncher_plus_counts")

    fun write(context: Context, uri: Uri) {
        val root = JSONObject().put("format", "olauncher-plus-settings").put("version", 1)
        val files = JSONObject()
        for (name in FILES) {
            val obj = JSONObject()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                val entry = when (v) {
                    is Boolean -> JSONObject().put("t", "b").put("v", v)
                    is Int -> JSONObject().put("t", "i").put("v", v)
                    is Long -> JSONObject().put("t", "l").put("v", v)
                    is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                    is String -> JSONObject().put("t", "s").put("v", v)
                    is Set<*> -> JSONObject().put("t", "ss").put("v", JSONArray(v.map { it.toString() }))
                    else -> null
                }
                if (entry != null) obj.put(k, entry)
            }
            files.put(name, obj)
        }
        root.put("files", files)
        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
    }

    /** Replaces the settings with the file's. Throws when the file is not a backup of this app. */
    fun read(context: Context, uri: Uri) {
        val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        val root = JSONObject(text)
        require(root.optString("format") == "olauncher-plus-settings") { "Not an Olauncher+ backup" }
        val files = root.getJSONObject("files")
        for (name in FILES) {
            val obj = files.optJSONObject(name) ?: continue
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for (k in obj.keys()) {
                val e = obj.getJSONObject(k)
                when (e.getString("t")) {
                    "b" -> editor.putBoolean(k, e.getBoolean("v"))
                    "i" -> editor.putInt(k, e.getInt("v"))
                    "l" -> editor.putLong(k, e.getLong("v"))
                    "f" -> editor.putFloat(k, e.getDouble("v").toFloat())
                    "s" -> editor.putString(k, e.getString("v"))
                    "ss" -> editor.putStringSet(k, e.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                }
            }
            editor.commit()
        }
    }
}
