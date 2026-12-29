package com.cyz.scialmanac

import java.time.LocalDate

// Minimum usable dimensions in dp, independent of launcher grid and cell padding.
internal enum class WidgetFormat(val width: Int, val height: Int, val layout: Int) {
    BADGE(32, 32, R.layout.widget_badge),
    COMPACT(48, 42, R.layout.widget_compact),
    PILLAR(40, 108, R.layout.widget_pillar),
    RIBBON(42, 188, R.layout.widget_column),
    SQUARE(98, 108, R.layout.widget_square),
    COLUMN(98, 192, R.layout.widget_column),
    STACK(98, 267, R.layout.widget_column),
    STRIP(174, 38, R.layout.widget_strip),
    PANORAMA(248, 38, R.layout.widget_strip),
    MEDIUM(176, 108, R.layout.widget),
    WIDE(244, 108, R.layout.widget),
    BROAD(314, 108, R.layout.widget),
    TILE(176, 192, R.layout.widget_tile),
    TALL(176, 270, R.layout.widget_tile),
    LARGE(244, 192, R.layout.widget_large),
    POSTER(244, 270, R.layout.widget_large);

    fun operation(line: String): String = when (this) {
        RIBBON -> line.substringBefore(" · ").let { first ->
            if (first.length in 4..6 && first.all { it in '一'..'鿿' })
                first.chunked(if (first.length == 4) 2 else 3).joinToString("\n")
            else first
        }
        SQUARE, STRIP -> line.substringBefore(" · ")
        COLUMN, TILE, MEDIUM, WIDE -> line.split(" · ").take(2).joinToString("\n")
        PANORAMA -> line.split(" · ").take(2).joinToString(" · ")
        STACK, TALL, LARGE, POSTER -> line.split(" · ").take(3).joinToString("\n")
        BROAD -> widgetText(line)
        else -> ""
    }
}

// Preserve multi-code-point faces and kaomoji as a unit. Narrow cards use their short form.
internal data class WidgetMood(val icon: String, val caption: String = icon) {
    fun forFormat(format: WidgetFormat): String = when (format) {
        WidgetFormat.COLUMN, WidgetFormat.STACK, WidgetFormat.TILE, WidgetFormat.TALL, WidgetFormat.LARGE, WidgetFormat.POSTER -> caption
        WidgetFormat.WIDE, WidgetFormat.BROAD -> when {
            caption == "给👴🏻整笑了" -> caption
            caption.codePointCount(0, caption.length) <= 5 -> caption
            else -> icon
        }
        else -> icon
    }
}

private val wins = listOf(
    WidgetMood("🌝", "ᥬ🌝᭄"), WidgetMood("🤙", "🤙🤙🤙"), WidgetMood("👐", "👐格局打开"),
    WidgetMood("👏", "👏👏👏优秀"), WidgetMood("👌", "👌👌👌"), WidgetMood("🌝"),
    WidgetMood("✊", "✊格局正好"), WidgetMood("🤤", "嘿嘿🤤🤤🤤"), WidgetMood("✌", "✌︎㋡"),
)
private val steady = listOf(
    WidgetMood("🤗"), WidgetMood("🥺"), WidgetMood("👀"),
    WidgetMood("🌚", "ᥬ🌚᭄"), WidgetMood("👉👈"), WidgetMood("👀", "(≖֊≖)"),
    WidgetMood("🤗", "☚⍢⃝☚"), WidgetMood("🌚🌝"),
    WidgetMood("💨", "关你💨事"), WidgetMood("🤡"),
    WidgetMood("👋", "👋👋👋"), WidgetMood("👴🏻", "给👴🏻整笑了"), WidgetMood("🥴"),
)
private val setbacks = listOf(
    WidgetMood("🥵"), WidgetMood("🥶"), WidgetMood("💩"), WidgetMood("🤢"), WidgetMood("😰"),
    WidgetMood("😅", "😅😅😅"), WidgetMood("🖖", "🖖格局裂开"), WidgetMood("🙈", "🙈🙈🙈"),
    WidgetMood("😰", "ಥ﹏ಥ"), WidgetMood("🥺", "૮₍ ˊᯅˋ₎ა"), WidgetMood("🍋", "我🍋了"),
    WidgetMood("🐷", "你是🐷吗"), WidgetMood("💩", "吃💩"), WidgetMood("💢", "💢💢💢"),
    WidgetMood("🙉", "🙉🙉🙉"), WidgetMood("👌", "👌格局小了"), WidgetMood("💩", "烦💩了"),
)
private val research = listOf(
    WidgetMood("🤓"), WidgetMood("🤓", "`⎚⩊⎚´ ﾉｼﾞ"), WidgetMood("👀", "Ϟ(๑⚈ ․̫ ⚈๑)⋆"),
)
// 🌿 means an exasperated outburst here, never a calm or nature-themed fallback.
private val outburst = WidgetMood("🌿")
private val captions = (wins + steady + setbacks + research + outburst)
    .sortedByDescending { it.caption.length }
private val faces = listOf("👉👈", "👴🏻", "🐷", "💨", "🤓", "🌚", "🌝", "🤙", "🤤", "😅", "🤗", "🥺", "🥴", "🤡", "🥵",
    "🥶", "💩", "🤢", "👀", "😰", "👌", "✊", "👐", "🖖", "👏", "🍋", "🙉", "👋", "🙈",
    "💢", "🫠", "😭", "🥲", "😎", "🤔", "😵‍💫")

// Prefer the first expression in reading order, matching a whole phrase before its emoji.
private val expressions = (captions + faces.map { WidgetMood(it) })
    .associateBy { it.caption }
private val expressionPattern = Regex(expressions.keys.sortedByDescending { it.length }
    .joinToString("|") { Regex.escape(it) })
private val outburstPattern = Regex("艹[！!]|当场崩溃|快崩溃了|心态炸了|心态爆炸")
private val calmingPrefix = Regex("(别|不要|不用|避免|以免|防止|没有|不会|不至于|差点|差点儿|并未|没)(再|让|自己|真的|直接|就|你|我|他|她|大家|就要|要)*$")

internal fun widgetMood(day: LocalDate, brief: DailyBrief, comment: String?): WidgetMood {
    if (!comment.isNullOrBlank()) {
        expressionPattern.find(comment)?.let { return expressions.getValue(it.value) }
        if (outburstPattern.findAll(comment).any { hit ->
                val before = comment.substring((hit.range.first - 12).coerceAtLeast(0), hit.range.first)
                !calmingPrefix.containsMatchIn(before.trimEnd())
            }) return outburst
    }
    val options = when {
        brief.title.endsWith("凶") || brief.title == "诸事不宜" -> setbacks
        listOf("文献", "数据", "分析", "读书", "论文").any { it in brief.good } -> research
        brief.title.endsWith("吉") -> wins
        else -> steady
    }
    return options[Math.floorMod(day.toEpochDay(), options.size.toLong()).toInt()]
}

// Example launcher cells for the in-app preview. Home screens supply their own dimensions.
internal data class WidgetSample(val columns: Int, val rows: Int) {
    val width = columns * 70 - 10
    val height = rows * 74 - 8
    val label = "$columns × $rows"
    // Match AppWidgetHostView: nearest fitting RemoteViews by squared distance.
    val format = WidgetFormat.entries.filter { it.width <= width && it.height <= height }
        .minBy { (width - it.width) * (width - it.width) + (height - it.height) * (height - it.height) }

    companion object {
        val sizes = (1..5).flatMap { row -> (1..5).map { WidgetSample(it, row) } }
    }
}
