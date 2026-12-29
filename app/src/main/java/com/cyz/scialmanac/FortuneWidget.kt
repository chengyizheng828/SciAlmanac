package com.cyz.scialmanac

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.util.SizeF
import com.cyz.scialmanac.data.DatabaseHolder
import com.cyz.scialmanac.data.FortuneEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate

internal fun operationLine(raw: String, prefix: String): String =
    runCatching { Json.decodeFromString<List<String>>(raw) }.getOrNull().orEmpty()
        .map { operation(it, prefix) }
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .ifBlank { "—" }

internal fun widgetText(text: String): String {
    if (text.length <= 10) return text
    val separator = " · "
    // Find the most balanced break without rebuilding both halves for each candidate.
    var best = -1
    var width = Int.MAX_VALUE
    var offset = text.indexOf(separator)
    while (offset >= 0) {
        val candidate = maxOf(offset, text.length - offset - separator.length)
        if (candidate < width) {
            width = candidate
            best = offset
        }
        offset = text.indexOf(separator, offset + separator.length)
    }
    if (best < 0) return text
    return text.replaceRange(best, best + separator.length, "\n")
}

internal fun glassAlpha(transparency: Int) = ((100 - transparency.coerceIn(0, 100)) * 255 + 50) / 100

internal data class WidgetContent(
    val day: LocalDate, val brief: DailyBrief, val mood: WidgetMood, val transparency: Int,
)

class FortuneWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val day = LocalDate.now()
                val fortune = DatabaseHolder.get(context).fortuneDao().get(day.toString())
                render(context, manager, ids, day, fortune)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal fun requestUpdate(context: Context) {
            val provider = ComponentName(context, FortuneWidget::class.java)
            val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(provider)
            if (ids.isNotEmpty()) {
                context.sendBroadcast(Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setComponent(provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
            }
        }

        fun refresh(context: Context, fortune: FortuneEntity?) {
            val day = LocalDate.now()
            if (fortune != null && fortune.date != day.toString()) return
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, FortuneWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, day, fortune)
        }

        private fun render(
            context: Context,
            manager: AppWidgetManager,
            ids: IntArray,
            day: LocalDate,
            fortune: FortuneEntity?,
        ) {
            val launch = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setAction("com.cyz.scialmanac.OPEN_TODAY")
            val open = PendingIntent.getActivity(context, 1, launch, PendingIntent.FLAG_IMMUTABLE)
            manager.updateAppWidget(ids, responsive(context, day, fortune, open))
        }

        internal fun responsive(
            context: Context, day: LocalDate, fortune: FortuneEntity?, open: PendingIntent? = null,
        ): RemoteViews {
            val content = content(context, day, fortune)
            return RemoteViews(WidgetFormat.entries.associate { format ->
                val view = card(context, content, format)
                if (open != null) view.setOnClickPendingIntent(R.id.root, open)
                SizeF(format.width.toFloat(), format.height.toFloat()) to view
            })
        }

        internal fun content(context: Context, day: LocalDate, fortune: FortuneEntity?): WidgetContent {
            val current = fortune?.takeIf { it.date == day.toString() }
            val settings = com.cyz.scialmanac.data.SettingsRepository(context)
            val brief = dailyBrief(day, current, settings)
            return WidgetContent(day, brief, widgetMood(day, brief, current?.aiComment), settings.widgetTransparency)
        }

        internal fun card(context: Context, content: WidgetContent, format: WidgetFormat): RemoteViews {
            val (day, brief, mood) = content
            val view = RemoteViews(context.packageName, format.layout)
            view.setInt(R.id.widget_glass, "setImageAlpha", glassAlpha(content.transparency))
            val date = day.monthValue.toString() + "/" + day.dayOfMonth
            val weekday = "周" + "一二三四五六日"[day.dayOfWeek.value - 1]
            val title = when (brief.title) {
                "诸事不宜" -> "大凶"
                else -> brief.title
            }
            view.setTextViewText(R.id.luck, title)
            view.setContentDescription(R.id.root, "$date $weekday，$title，宜 " + brief.good + "，忌 " + brief.bad)
            if (format == WidgetFormat.BADGE) return view
            val expression = mood.forFormat(format)
            val heading = when (format) {
                WidgetFormat.TILE, WidgetFormat.TALL, WidgetFormat.LARGE, WidgetFormat.COLUMN, WidgetFormat.STACK -> "$date  $weekday"
                WidgetFormat.POSTER -> day.year.toString() + "/$date  $weekday"
                WidgetFormat.WIDE, WidgetFormat.BROAD -> day.monthValue.toString() + "月" + day.dayOfMonth + "日"
                WidgetFormat.MEDIUM, WidgetFormat.RIBBON, WidgetFormat.PILLAR -> date
                WidgetFormat.COMPACT -> if (expression == "👉👈" || expression == "🌚🌝") expression else "$expression $date"
                else -> "$expression  $date"
            }
            view.setTextViewText(R.id.date, heading)
            when (format) {
                WidgetFormat.PILLAR -> view.setTextViewText(R.id.weekday, "$expression $weekday")
                WidgetFormat.STACK, WidgetFormat.COLUMN, WidgetFormat.TILE, WidgetFormat.TALL, WidgetFormat.LARGE, WidgetFormat.POSTER,
                WidgetFormat.MEDIUM, WidgetFormat.WIDE, WidgetFormat.BROAD, WidgetFormat.RIBBON ->
                    view.setTextViewText(R.id.mood, expression)
                else -> Unit
            }
            val good = format.operation(brief.good)
            if (good.isNotEmpty()) {
                view.setTextViewText(R.id.good, good)
                view.setTextViewText(R.id.bad, format.operation(brief.bad))
            }
            return view
        }
    }
}
