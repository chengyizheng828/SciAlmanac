package com.cyz.scialmanac

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import java.time.Duration
import java.time.ZonedDateTime

internal class MorningCard(brief: DailyBrief) {
    private fun clean(text: String) = text.lineSequence().map { it.trim() }
        .filter { it.isNotEmpty() }.joinToString(" ").ifBlank { "—" }

    private fun compact(text: String, limit: Int): String {
        if (text.codePointCount(0, text.length) <= limit) return text
        return text.substring(0, text.offsetByCodePoints(0, limit - 1)) + "…"
    }

    private val good = clean(brief.good)
    private val bad = clean(brief.bad)
    private val verdict = clean(brief.title)
    val chip = compact(verdict, 4)
    val title = "今日运势 · " + compact(verdict, 10)
    val collapsed = "宜 " + compact(good.substringBefore(" · "), 7) +
        "　忌 " + compact(bad.substringBefore(" · "), 7)
    val expanded = "宜　" + compact(good, 36) + "\n忌　" + compact(bad, 36)
}

internal fun morningExpiry(start: ZonedDateTime, live: Boolean): ZonedDateTime {
    val midnight = start.toLocalDate().plusDays(1).atStartOfDay(start.zone)
    return if (live) minOf(start.plusMinutes(30), midnight) else midnight
}

internal fun morningLiveAllowed(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < 36) return false
    val manager = context.getSystemService(NotificationManager::class.java)
    val importance = manager.getNotificationChannel(MorningReminder.CHANNEL)?.importance
        ?: NotificationManager.IMPORTANCE_DEFAULT
    return manager.areNotificationsEnabled() && importance > NotificationManager.IMPORTANCE_MIN &&
        manager.canPostPromotedNotifications()
}

internal fun morningNotification(
    context: Context, brief: DailyBrief, start: ZonedDateTime, now: ZonedDateTime, live: Boolean,
): Notification {
    val card = MorningCard(brief)
    val open = Intent(context, MainActivity::class.java).setAction("com.cyz.scialmanac.OPEN_TODAY")
        .putExtra("morning", true)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    val expiry = morningExpiry(start, live)
    val builder = Notification.Builder(context, MorningReminder.CHANNEL)
        .setSmallIcon(R.drawable.ic_progress)
        .setContentTitle(card.title)
        .setContentText(card.collapsed)
        .setStyle(Notification.BigTextStyle().bigText(card.expanded))
        .setContentIntent(PendingIntent.getActivity(context, MorningReminder.ID, open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        .setCategory(Notification.CATEGORY_REMINDER)
        .setWhen(start.toInstant().toEpochMilli())
        .setOnlyAlertOnce(true).setAutoCancel(true)
        .setTimeoutAfter(Duration.between(now, expiry).toMillis().coerceAtLeast(1))
    if (live && Build.VERSION.SDK_INT >= 36) {
        val finish = Intent(context, MorningReminder::class.java).setAction(MorningReminder.FINISH)
        val action = PendingIntent.getBroadcast(context, MorningReminder.ID, finish, PendingIntent.FLAG_IMMUTABLE)
        builder.setOngoing(true).setShortCriticalText(card.chip)
            .addExtras(Bundle().apply { putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING, true) })
            .addAction(Notification.Action.Builder(null, "完成", action).build())
    }
    return builder.build()
}
