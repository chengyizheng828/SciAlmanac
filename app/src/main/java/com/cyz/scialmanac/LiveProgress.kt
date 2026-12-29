package com.cyz.scialmanac

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.withTimeoutOrNull

object LiveProgress {
    internal const val CHANNEL = "ai_progress"

    fun supported(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return Build.VERSION.SDK_INT >= 36 && manager.areNotificationsEnabled() &&
            manager.canPostPromotedNotifications() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    suspend fun <T : Any> run(
        context: Context, enabled: Boolean, title: String, seconds: Int,
        block: suspend (onFirstToken: () -> Unit) -> T,
    ): T {
        val manager = context.getSystemService(NotificationManager::class.java)
        val notify = enabled && manager.areNotificationsEnabled()
        val id = android.view.View.generateViewId()
        val guard = Any()
        var closed = false
        var started = false
        fun post(stage: String) {
            if (!notify) return
            runCatching {
                val intent = Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
                manager.createNotificationChannel(NotificationChannel(CHANNEL, "推算进度", NotificationManager.IMPORTANCE_LOW))
                val note = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_progress)
                    .setContentTitle(title).setContentText(stage).setContentIntent(open)
                    .setProgress(0, 0, true).setOngoing(true).setOnlyAlertOnce(true)
                    .setCategory(Notification.CATEGORY_PROGRESS)
                    .setTimeoutAfter(seconds * 1000L + 5000)
                if (Build.VERSION.SDK_INT >= 36 && supported(context)) {
                    note.setShortCriticalText(stage)
                    note.addExtras(android.os.Bundle().apply {
                        putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true)
                    })
                }
                manager.notify(id, note.build())
            }
        }
        try {
            post("连接中")
            return withTimeoutOrNull(seconds * 1000L) {
                block {
                    synchronized(guard) {
                        if (!closed && !started) {
                            started = true
                            post("生成中")
                        }
                    }
                }
            } ?: error("AI 请求超时，请重试")
        } finally {
            synchronized(guard) {
                closed = true
                if (notify) runCatching { manager.cancel(id) }
            }
        }
    }
}
