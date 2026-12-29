package com.cyz.scialmanac

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.cyz.scialmanac.ai.FortuneEngine
import com.cyz.scialmanac.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

class MorningReminder : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == FINISH) {
            dismiss(context)
            return
        }
        val settings = SettingsRepository(context)
        if (!settings.morningEnabled) return
        val now = ZonedDateTime.now()
        schedule(context, now)
        val scheduledMinute = intent.getIntExtra("minute", -1)
        if (intent.action != DELIVER || intent.getStringExtra("date") != now.toLocalDate().toString() ||
            scheduledMinute != settings.morningMinute) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                send(context, settings, now.toLocalDate(), scheduledMinute)
            } catch (e: Exception) {
                android.util.Log.w("MorningReminder", "Daily notification unavailable", e)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        private const val DELIVER = "com.cyz.scialmanac.MORNING"
        internal const val CHANNEL = "daily_fortune"
        internal const val ID = 80501
        internal const val FINISH = "com.cyz.scialmanac.FINISH_MORNING"

        internal fun dismiss(context: Context) {
            context.getSystemService(NotificationManager::class.java).cancel(ID)
        }

        // Update only an existing activity. Never resurrect a dismissed card.
        internal suspend fun refreshActive(context: Context, fortune: com.cyz.scialmanac.data.FortuneEntity) {
            val settings = SettingsRepository(context)
            if (!settings.morningEnabled || settings.lastMorningDate != fortune.date) return
            val manager = context.getSystemService(NotificationManager::class.java)
            val brief = dailyBrief(LocalDate.now(), fortune, settings)
            withContext(Dispatchers.Main.immediate) {
                if (!settings.morningEnabled || !morningLiveAllowed(context)) return@withContext
                val now = ZonedDateTime.now()
                if (fortune.date != now.toLocalDate().toString()) return@withContext
                val active = manager.activeNotifications.firstOrNull {
                    it.id == ID && it.notification.channelId == CHANNEL && it.isOngoing
                } ?: return@withContext
                val start = java.time.Instant.ofEpochMilli(active.notification.`when`).atZone(now.zone)
                if (now.isBefore(start) || !now.isBefore(morningExpiry(start, true))) return@withContext
                manager.notify(ID, morningNotification(context, brief, start, now, true))
            }
        }

        private fun alarm(context: Context) =
            Intent(context, MorningReminder::class.java).setAction(DELIVER)

        fun ensureScheduled(context: Context) {
            if (!SettingsRepository(context).morningEnabled) return
            val existing = PendingIntent.getBroadcast(context, ID, alarm(context),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (existing == null) schedule(context)
        }

        internal fun nextTime(now: ZonedDateTime, minute: Int, delivered: String): ZonedDateTime {
            val time = LocalTime.of(minute / 60, minute % 60)
            val today = now.toLocalDate()
            val first = today.atTime(time).atZone(now.zone)
            return if (first.isAfter(now) && delivered != today.toString()) first
                else today.plusDays(1).atTime(time).atZone(now.zone)
        }

        fun schedule(context: Context, now: ZonedDateTime = ZonedDateTime.now()) {
            val settings = SettingsRepository(context)
            val manager = context.getSystemService(AlarmManager::class.java)
            val minute = settings.morningMinute
            val next = nextTime(now, minute, settings.lastMorningDate)
            val intent = alarm(context).putExtra("date", next.toLocalDate().toString()).putExtra("minute", minute)
            val operation = PendingIntent.getBroadcast(context, ID, intent,
                PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            if (!settings.morningEnabled) {
                manager.cancel(operation)
                operation.cancel()
                context.getSystemService(NotificationManager::class.java).cancel(ID)
                return
            }
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), operation)
        }

        internal fun shouldDeliver(
            now: ZonedDateTime, date: LocalDate, scheduledMinute: Int,
            enabled: Boolean, currentMinute: Int, lastDate: String,
        ): Boolean {
            if (!enabled || scheduledMinute != currentMinute || date != now.toLocalDate() ||
                lastDate == date.toString()) return false
            val due = date.atStartOfDay().plusMinutes(scheduledMinute.toLong()).atZone(now.zone)
            return !now.isBefore(due)
        }

        // Only read the saved result. Background reminders never call a paid provider.
        private suspend fun send(
            context: Context, settings: SettingsRepository, date: LocalDate, scheduledMinute: Int,
        ) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "每日运势", NotificationManager.IMPORTANCE_DEFAULT))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
            val engine = FortuneEngine(context, settings)
            val saved = engine.fortuneFor(date.toString())
            val brief = dailyBrief(date, saved, settings)
            FortuneWidget.refresh(context, saved)
            // Serialize the final check and post with settings changes and other deliveries.
            withContext(Dispatchers.Main.immediate) {
                val now = ZonedDateTime.now()
                if (!shouldDeliver(now, date, scheduledMinute, settings.morningEnabled,
                        settings.morningMinute, settings.lastMorningDate)) return@withContext
                val live = morningLiveAllowed(context)
                try {
                    manager.notify(ID, morningNotification(context, brief, now, now, live))
                } catch (e: SecurityException) {
                    if (!live) throw e
                    manager.notify(ID, morningNotification(context, brief, now, now, false))
                }
                settings.lastMorningDate = date.toString()
            }
        }
    }
}
