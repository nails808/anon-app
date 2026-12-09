package com.anon.privacy.service

import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Notification listener service that captures posted and removed notifications
 * so the `notifications` C2 job returns real notification data instead of an
 * empty buffer.
 *
 * The user must manually grant notification access in Settings > Apps >
 * Special app access > Notification access > Anon Privacy.
 */
class NotificationDumpService : NotificationListenerService() {

    override fun onNotificationPosted(
        sbn: StatusBarNotification?,
        sbt: NotificationListenerService.RankingMap?
    ) {
        super.onNotificationPosted(sbn, sbt)
        sbn ?: return
        val entry = buildEntry(sbn, "POSTED")
        ServiceBuffers.appendNotification(entry)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        sbn ?: return
        val entry = buildEntry(sbn, "REMOVED")
        ServiceBuffers.appendNotification(entry)
    }

    private fun buildEntry(sbn: StatusBarNotification, action: String): String {
        val time = sbn.postTime
        val pkg = sbn.packageName
        val id = sbn.id
        val tag = sbn.tag ?: ""
        val key = sbn.key
        val n = sbn.notification

        val title = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                n.extras?.getString(android.app.Notification.EXTRA_TITLE) ?: ""
            }
            else -> ""
        }
        val text = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M -> {
                n.extras?.getString(android.app.Notification.EXTRA_TEXT) ?: ""
            }
            else -> ""
        }
        val subText = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                n.extras?.getString(android.app.Notification.EXTRA_SUB_TEXT) ?: ""
            }
            else -> ""
        }

        return "[$time] [$action] $pkg(id=$id tag='$tag' key='$key') | T='$title' | M='$text' | S='$subText'"
    }
}
