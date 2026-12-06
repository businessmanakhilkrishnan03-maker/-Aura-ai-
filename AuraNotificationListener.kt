package com.aura.assistant

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Only active if the user enables "Notification access" for AURA in system settings.
 * Captured notifications stay in memory (max 30) and are only handed to the AI after
 * the user confirms the read_notifications action.
 */
class AuraNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        synchronized(buffer) {
            buffer.addFirst("${sbn.packageName}: $title — $text")
            while (buffer.size > 30) buffer.removeLast()
        }
    }

    override fun onListenerDisconnected() {
        clear()
    }

    companion object {
        private val buffer = ArrayDeque<String>()

        fun snapshot(): String = synchronized(buffer) { buffer.joinToString("\n") }
        fun clear() = synchronized(buffer) { buffer.clear() }
    }
}
