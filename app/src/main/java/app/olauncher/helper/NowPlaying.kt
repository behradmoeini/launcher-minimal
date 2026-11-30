package app.olauncher.helper

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import app.olauncher.listener.MediaListener

/**
 * Follows the media session that is playing (or was last paused) and reports one line for the
 * home screen, e.g. "♪ Song — Artist". Taps play or pause it.
 */
class NowPlaying(private val context: Context, private val onLine: (String?) -> Unit) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MediaListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null

    companion object {
        /**
         * The listener exists only for this widget. With the widget off it is disabled, so the
         * system stops keeping it bound in the background.
         */
        fun setListenerEnabled(context: Context, on: Boolean) {
            val pm = context.packageManager
            val component = ComponentName(context, MediaListener::class.java)
            val state = if (on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            if (pm.getComponentEnabledSetting(component) != state)
                pm.setComponentEnabledSetting(component, state, android.content.pm.PackageManager.DONT_KILL_APP)
        }

        fun hasAccess(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return enabled.contains(ComponentName(context, MediaListener::class.java).flattenToString())
        }
    }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onSessionDestroyed() = pick()
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { pick() }

    fun start() {
        if (!hasAccess(context)) return onLine(null)
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, listener, main)
        } catch (e: SecurityException) {
            return onLine(null)
        }
        pick()
    }

    fun stop() {
        try { manager.removeOnActiveSessionsChangedListener(sessionsChanged) } catch (_: Exception) {}
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun pick() {
        val sessions = try { manager.getActiveSessions(listener) } catch (e: SecurityException) { emptyList() }
        val next = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            next?.registerCallback(callback, main)
        }
        publish()
    }

    private fun publish() {
        val c = controller
        val meta = c?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim()
        if (c == null || title.isNullOrEmpty()) return onLine(null)
        val artist = (meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.trim()
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        val mark = if (playing) "♪" else "❚❚"
        onLine(if (artist.isNullOrEmpty()) "$mark $title" else "$mark $title — $artist")
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun openPlayer() {
        val c = controller ?: return
        try {
            c.sessionActivity?.send() ?: context.packageManager.getLaunchIntentForPackage(c.packageName)
                ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)?.let { context.startActivity(it) }
        } catch (_: Exception) {}
    }
}
