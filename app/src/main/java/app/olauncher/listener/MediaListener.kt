package app.olauncher.listener

import android.service.notification.NotificationListenerService

/**
 * Exists only so Android lets the launcher see which app is playing media
 * (MediaSessionManager.getActiveSessions needs an enabled notification listener).
 * It reads no notifications.
 */
class MediaListener : NotificationListenerService()
