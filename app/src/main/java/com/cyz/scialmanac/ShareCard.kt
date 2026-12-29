package com.cyz.scialmanac

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import com.cyz.scialmanac.data.FortuneEntity
import com.cyz.scialmanac.model.LuckLevel
import java.time.LocalDate
import java.time.YearMonth

internal data class ReviewStats(
    val days: Int, val entries: Int, val votes: Int, val percent: Int?,
    val tags: List<Pair<String, Int>>,
) {
    fun summary() = buildString {
        append("推算 $days 天  ·  日记 $entries 条  ·  还愿 $votes 次")
        percent?.let { append("\n自评命中率 $it%（很准或还行）") }
        if (tags.isNotEmpty()) append("\n科研关键词   " + tags.first().first.take(28))
        for ((tag, count) in tags) append("\n" + tag.take(28) + "    $count 次   " + count * 100 / entries + "%")
    }
}

private val ink = 0xff172945.toInt()
private val muted = 0xff536b89.toInt()
private val blue = 0xff285bda.toInt()
private fun pen(size: Int, tone: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    color = tone
    textSize = size.toFloat()
    isFakeBoldText = bold
}

private fun paragraph(text: String, width: Int, size: Int, lines: Int) =
    StaticLayout.Builder.obtain(text, 0, text.length, pen(size, ink), width)
        .setIncludePad(false).setLineSpacing(12f, 1f)
        .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()

private class Paper(height: Int, date: String, title: String) {
    val image = Bitmap.createBitmap(1080, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(image)

    fun panel(x: Int, y: Int, w: Int, h: Int, tone: Int = Color.WHITE, radius: Float = 36f) {
        canvas.drawRoundRect(x.toFloat(), y.toFloat(), (x+w).toFloat(), (y+h).toFloat(),
            radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tone })
    }

    fun label(value: String, x: Int, baseline: Int, size: Int, color: Int = ink, bold: Boolean = false, width: Int = 900) {
        val paint = pen(size, color, bold)
        canvas.drawText(TextUtils.ellipsize(value, paint, width.toFloat(), TextUtils.TruncateAt.END).toString(),
            x.toFloat(), baseline.toFloat(), paint)
    }

    fun draw(layout: StaticLayout, x: Int, y: Int) {
        canvas.save()
        canvas.translate(x.toFloat(), y.toFloat())
        layout.draw(canvas)
        canvas.restore()
    }

    init {
        canvas.drawColor(0xffedf2fc.toInt())
        val hero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(50f, 50f, 1000f, 350f, 0xff183da5.toInt(), 0xff387ef6.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(44f, 44f, 1036f, 370f, 46f, 46f, hero)
        val orbit = pen(1, 0x65ffffff).apply { style = Paint.Style.STROKE; strokeWidth = 3f }
        canvas.save()
        repeat(3) {
            canvas.drawOval(680f, 151f, 964f, 263f, orbit)
            canvas.rotate(60f, 822f, 207f)
        }
        canvas.restore()
        canvas.drawCircle(822f, 207f, 19f, pen(1, 0xff9ef6e6.toInt()))
        canvas.drawCircle(964f, 207f, 9f, pen(1, Color.WHITE))
        label(date, 100, 126, 35, Color.WHITE)
        label(title, 96, 277, if (title.length > 3) 94 else 114, Color.WHITE, true, 560)
        label("科研黄历", 60, height - 50, 34, blue, true)
        label("S C I   A L M A N A C", 765, height - 50, 25, muted)
    }
}

internal fun dailyShareCard(f: FortuneEntity, lucky: String): Bitmap {
    val date = LocalDate.parse(f.date)
    val brief = DailyBrief(f.luckLevel, operationLine(f.yi, "宜"), operationLine(f.ji, "忌"))
    val mood = widgetMood(date, brief, f.aiComment).caption
    val columns = listOf(brief.good, brief.bad).map { paragraph(it.replace(" · ", "\n"), 402, 38, 6) }
    val h = 138 + columns.maxOf { it.height }
    val text = reading(f.aiComment).text.trim().removePrefix(mood).trim()
    val body = text.takeIf { it.isNotEmpty() }?.let { paragraph(it, 896, 38, 10) }
    val top = 418 + h
    val details = top + 128 + (body?.height ?: 0)
    val weekday = "一二三四五六日"[date.dayOfWeek.value - 1]
    return with(Paper(details + 358, f.date.replace("-", " . ") + "    周" + weekday, brief.title)) {
        columns.forEachIndexed { i, layout ->
            val x = 44 + i * 508
            panel(x, 394, 484, h)
            val color = if (i == 0) 0xff087d62.toInt() else 0xffc74450.toInt()
            panel(x + 44, 430, 10, 46, color, 5f)
            label(if (i == 0) "宜" else "忌", x + 76, 472, 46, color, true)
            draw(layout, x + 44, 506)
        }
        panel(44, top, 992, details + 242 - top)
        label("今日解读", 92, top + 76, 40, blue, true)
        label(mood, 302, top + 76, 36, ink, width = 680)
        body?.let { draw(it, 92, top + 106) }
        panel(92, details + 6, 896, 2, 0xffe3ebf7.toInt())
        lucky.lines().take(3).forEachIndexed { i, line ->
            label(line.substringBefore("  "), 92, details + 70 + i * 62, 33, muted)
            label(line.substringAfter("  "), 248, details + 70 + i * 62, 35, width = 740)
        }
        image
    }
}

internal fun reviewShareCard(year: Int, month: Int?, stats: ReviewStats, fortunes: Map<String, FortuneEntity>): Bitmap {
    val title = if (month == null) "科研年报" else "科研月报"
    val date = if (month == null) "$year 年" else "$year 年  $month 月"
    val bottom = 634 + (if (month == null) 550 else 0) +
        (if (stats.tags.isEmpty()) 0 else 150 + stats.tags.size * 94)
    return with(Paper(bottom + 92, date, title)) {
        panel(44, 394, 992, 216)
        listOf(stats.days to "推算天数", stats.entries to "日记条数", stats.votes to "还愿次数")
            .forEachIndexed { i, (value, name) ->
                label(value.toString(), 104 + i * 322, 502, 72, blue, true, 268)
                label(name, 104 + i * 322, 563, 32, muted)
            }
        stats.percent?.let { label("自评命中率  $it%", 102, 332, 30, Color.WHITE) }
        var y = 634
        if (month == null) {
            panel(44, y, 992, 526)
            label("年度运势", 92, y + 74, 40, blue, true)
            label("绿吉  ·  橙平  ·  红凶  ·  灰色无记录", 512, y + 74, 28, muted)
            for (m in 1..12) {
                val ym = YearMonth.of(year, m)
                val row = y + 110 + (m - 1) * 32
                label(m.toString(), 92, row + 21, 24, muted)
                for (d in 1..ym.lengthOfMonth()) {
                    val f = fortunes[ym.atDay(d).toString()]
                    val tone = f?.let { LuckLevel.from(it.luckLevel).color.toArgb() } ?: 0xffe5ecf7.toInt()
                    panel(148 + (d - 1) * 27, row, 22, 22, tone, 5f)
                }
            }
            y += 550
        }
        if (stats.tags.isNotEmpty()) {
            panel(44, y, 992, bottom - y - 24)
            label("科研关键词", 92, y + 74, 40, blue, true)
            stats.tags.forEachIndexed { i, (name, count) ->
                val row = y + 144 + i * 94
                label(name, 92, row, 34, width = 636)
                label("$count 次  ·  " + count * 100 / stats.entries + "%", 754, row, 30, muted, width = 240)
                panel(92, row + 20, 896, 12, 0xffe5ecf7.toInt())
                panel(92, row + 20, maxOf(12, 896 * count / stats.entries), 12, blue)
            }
        }
        image
    }
}
