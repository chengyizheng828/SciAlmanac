package com.cyz.scialmanac.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** 网络热梗：text 为梗本身，usage 为用法/由来（可空）。 */
@Serializable
data class Meme(val text: String, val usage: String = "")

class SettingsRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("scialmanac_settings", Context.MODE_PRIVATE)

    // Unpublished notes stay separate from saved entries, exports and AI context.
    fun readDraft(entry: DiaryEntity?): Pair<String, String>? {
        val key = draftKey(entry)
        val body = prefs.getString("draft_body$key", null) ?: return null
        return body to prefs.getString("draft_tag$key", "").orEmpty()
    }

    fun writeDraft(entry: DiaryEntity?, value: Pair<String, String>?) {
        val key = draftKey(entry)
        prefs.edit().putString("draft_body$key", value?.first)
            .putString("draft_tag$key", value?.second).apply()
    }

    var morningEnabled: Boolean
        get() = prefs.getBoolean("morning_enabled", false)
        set(value) = prefs.edit().putBoolean("morning_enabled", value).apply()

    var morningMinute: Int
        get() = prefs.getInt("morning_minute", 8 * 60).coerceIn(0, 1439)
        set(value) = prefs.edit().putInt("morning_minute", value.coerceIn(0, 1439)).apply()

    var lastMorningDate: String
        get() = prefs.getString("morning_sent", "").orEmpty()
        set(value) = prefs.edit().putString("morning_sent", value).apply()

    var showProgress: Boolean
        get() = prefs.getBoolean("progress", false)
        set(value) = prefs.edit().putBoolean("progress", value).apply()

    var timeout: Int
        get() = prefs.getInt("timeout", 60)
        set(value) = prefs.edit().putInt("timeout", value).apply()

    var persona: String
        get() = prefs.getString("persona", null) ?: "毒舌师兄"
        set(value) = prefs.edit().putString("persona", value).apply()

    var profileSeen: Boolean
        get() = prefs.contains(KEY_KEYWORDS) || prefs.getBoolean("profile_seen", false)
        set(value) = prefs.edit().putBoolean("profile_seen", value).apply()

    fun rating(date: String) = prefs.getInt("rating:$date", -1)
    fun rate(date: String, value: Int) = prefs.edit().putInt("rating:$date", value).apply()
    internal fun snapshot(): Pair<BackupSettings, Map<String, Int>> {
        val entries = prefs.all
        fun counters(prefix: String) = entries.entries.mapNotNull { (key, value) ->
            if (key.startsWith(prefix) && value is Int) key.removePrefix(prefix) to value else null
        }.toMap()
        val profiles = (0..2).map { index ->
            // The active slot's saved copy is stale until the next switch.
            if (index == slot) ApiProfile(apiBaseUrl, apiKey, model)
            else ApiProfile(
                entries["url:$index"] as? String ?: "https://api.openai.com/v1",
                entries["key:$index"] as? String ?: "",
                entries["model:$index"] as? String ?: "gpt-4o-mini",
            )
        }
        val answers = entries.entries.mapNotNull { (key, value) ->
            if (key.startsWith(KEY_ASK_PREFIX) && value is String) key.removePrefix(KEY_ASK_PREFIX) to value else null
        }.toMap()
        return BackupSettings(
            profiles, slot, persona, timeout, profileKeywords, profileSeen, askOptions, diaryTags, yiJiPool,
            memes, enableBlur, widgetTransparency, morningEnabled, morningMinute, showProgress,
            answers, counters("again:"),
        ) to counters("rating:").filterValues { it in 0..2 }
    }

    internal fun restore(config: BackupSettings?, ratings: Map<String, Int>) {
        val editor = prefs.edit()
        ratings.forEach { (date, value) -> editor.putInt("rating:$date", value) }
        if (config != null) with(config) {
            val current = profiles[activeSlot]
            profiles.forEachIndexed { index, api ->
                editor.putString("url:$index", api.url).putString("key:$index", api.key)
                    .putString("model:$index", api.model)
            }
            editor.putInt("api_slot", activeSlot)
                .putString(KEY_API_BASE, current.url).putString(KEY_API_KEY, current.key).putString(KEY_MODEL, current.model)
                .putString("persona", persona).putInt("timeout", timeout)
                .putBoolean("profile_seen", profileSeen)
                .putString(KEY_KEYWORDS, profileKeywords.joinToString("、").takeIf { profileSeen || it.isNotEmpty() })
                .putString(KEY_ASK_OPTIONS, writeStringList(askOptions))
                .putString(KEY_DIARY_TAGS, writeStringList(diaryTags))
                .putString(KEY_YIJI_POOL, writeStringList(yiJiPool))
                .putString(KEY_MEMES, writeMemes(memes))
                .putBoolean(KEY_BLUR, enableBlur).putInt(KEY_WIDGET_TRANSPARENCY, widgetTransparency)
                .putBoolean("morning_enabled", morningEnabled).putInt("morning_minute", morningMinute)
                .putBoolean("progress", showProgress)
            answers.forEach { (key, value) -> editor.putString(KEY_ASK_PREFIX + key, value) }
            attempts.forEach { (date, count) -> editor.putInt("again:$date", maxOf(count, this@SettingsRepository.attempts(date))) }
        }
        check(editor.commit()) { "设置保存失败，请检查存储空间" }
    }

    fun attempts(date: String) = prefs.getInt("again:$date", 0)
    fun countAttempt(date: String) = prefs.edit().putInt("again:$date", attempts(date) + 1).apply()

    val slot get() = prefs.getInt("api_slot", 0)

    fun switchSlot(index: Int) {
        require(index in 0..2)
        if (slot == index) return
        prefs.edit()
            .putString("url:$slot", apiBaseUrl)
            .putString("key:$slot", apiKey)
            .putString("model:$slot", model)
            .putString(KEY_API_BASE, prefs.getString("url:$index", "https://api.openai.com/v1"))
            .putString(KEY_API_KEY, prefs.getString("key:$index", ""))
            .putString(KEY_MODEL, prefs.getString("model:$index", "gpt-4o-mini"))
            .putInt("api_slot", index).apply()
    }

    var apiBaseUrl: String
        get() = prefs.getString(KEY_API_BASE, "https://api.openai.com/v1") ?: "https://api.openai.com/v1"
        set(value) = prefs.edit().putString(KEY_API_BASE, value.trim().trimEnd('/')).apply()

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var model: String
        get() = prefs.getString(KEY_MODEL, "gpt-4o-mini") ?: "gpt-4o-mini"
        set(value) = prefs.edit().putString(KEY_MODEL, value.trim()).apply()

    var profileKeywords: List<String>
        get() = (prefs.getString(KEY_KEYWORDS, null) ?: DEFAULT_KEYWORDS)
            .split("、", ",", "，", ";", "；")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        set(value) = prefs.edit().putString(KEY_KEYWORDS, value.joinToString("、")).apply()

    var widgetTransparency: Int
        get() = prefs.getInt(KEY_WIDGET_TRANSPARENCY, 20).coerceIn(0, 100)
        set(value) = prefs.edit().putInt(KEY_WIDGET_TRANSPARENCY, value.coerceIn(0, 100)).apply()

    var enableBlur: Boolean
        get() = prefs.getBoolean(KEY_BLUR, true)
        set(value) = prefs.edit().putBoolean(KEY_BLUR, value).apply()

    /** 问卦结果缓存：同一问题当天不重复问 AI。 */
    fun askScope() = "$slot|$persona|"

    fun cachedQuestions(date: String, scope: String): List<String> {
        val prefix = KEY_ASK_PREFIX + date + "|" + scope
        return prefs.all.keys.asSequence()
            .filter { it.startsWith(prefix) }
            .map { it.removePrefix(prefix) }
            .filter { it.isNotBlank() }
            .sorted()
            .toList()
    }

    fun getAskAnswer(date: String, question: String): String? =
        prefs.getString(KEY_ASK_PREFIX + date + "|" + question, null)

    fun putAskAnswer(date: String, question: String, answer: String) {
        prefs.edit().putString(KEY_ASK_PREFIX + date + "|" + question, answer).apply()
    }

    /** 问卦快捷选项（首页问卦下拉里出现的常见操作）。 */
    var askOptions: List<String>
        get() = parseStringList(prefs.getString(KEY_ASK_OPTIONS, null)) ?: DEFAULT_ASK_OPTIONS.toList()
        set(value) = prefs.edit()
            .putString(KEY_ASK_OPTIONS, writeStringList(value.map { it.trim() }.filter { it.isNotEmpty() }))
            .apply()

    /** 日记标签（编辑器的下拉列表）。"其他"固定保留在末尾，不允许删除。 */
    var diaryTags: List<String>
        get() = parseStringList(prefs.getString(KEY_DIARY_TAGS, null)) ?: DIARY_TAGS.toList()
        set(value) {
            val cleaned = value.map { it.trim() }.filter { it.isNotEmpty() && it != "其他" }.distinct()
            prefs.edit().putString(KEY_DIARY_TAGS, writeStringList(cleaned + "其他")).apply()
        }

    /** 宜忌候选库：用户自定义的具体操作名（不带宜/忌前缀）。AI 生成每日宜忌时从中挑选、按值星决定宜忌；空库则自行生成。 */
    var yiJiPool: List<String>
        get() = parseStringList(prefs.getString(KEY_YIJI_POOL, null)) ?: emptyList()
        set(value) = prefs.edit()
            .putString(
                KEY_YIJI_POOL,
                writeStringList(
                    value.map { it.trim() }
                        // 用户习惯性写了「宜/忌」前缀就顺手剥掉，库里只存纯操作名
                        .map { it.removePrefix("宜").removePrefix("忌").trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                ),
            )
            .apply()

    /** 用户自定义热梗库，注入 AI 提示词让批注更有人味。 */
    var memes: List<Meme>
        get() = prefs.getString(KEY_MEMES, null)?.let { raw ->
            runCatching { json.decodeFromString<List<Meme>>(raw) }.getOrNull()
        } ?: DEFAULT_MEMES.toList()
        set(value) = prefs.edit()
            .putString(
                KEY_MEMES,
                writeMemes(
                    value.filter { it.text.isNotBlank() }
                        .map { Meme(it.text.trim(), it.usage.trim()) }
                ),
            )
            .apply()

    private fun parseStringList(raw: String?): List<String>? =
        raw?.let {
            runCatching {
                json.parseToJsonElement(it).jsonArray.map { e -> e.jsonPrimitive.content }
            }.getOrNull()
        }

    private fun writeStringList(items: List<String>): String =
        JsonArray(items.map { JsonPrimitive(it) }).toString()

    /** 热梗写入用：Meme 列表序列化为 [{text,usage},…] 的 JSON 数组。 */
    private fun writeMemes(items: List<Meme>): String = json.encodeToString(items)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private const val KEY_API_BASE = "api_base_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_MODEL = "model"
        private const val KEY_KEYWORDS = "profile_keywords"
        private const val KEY_WIDGET_TRANSPARENCY = "widget_transparency"
        private const val KEY_BLUR = "enable_blur"
        private const val KEY_ASK_PREFIX = "ask_cache_v2|"
        private const val KEY_ASK_OPTIONS = "ask_options"
        private const val KEY_DIARY_TAGS = "diary_tags"
        private const val KEY_YIJI_POOL = "yiji_pool"
        private const val KEY_MEMES = "memes"

        const val DEFAULT_KEYWORDS = ""

        val DIARY_TAGS = listOf("样品制备", "实验操作", "仪器故障", "数据分析", "论文写作", "心态爆炸", "其他")

        val DEFAULT_ASK_OPTIONS = listOf("准备新样品", "预约仪器测试", "重复上次实验", "写文章/处理数据")

        val DEFAULT_MEMES = listOf(
            Meme("包的", "表示十拿九稳、稳了"),
            Meme("红温", "实验崩盘、心态爆炸的状态"),
            Meme("听劝", "劝人三思而后行的预警"),
            Meme("浇给", "形容收尾动作，如封装、收尾实验"),
        )

        @Volatile
        private var instance: SettingsRepository? = null

        fun get(context: Context): SettingsRepository =
            instance ?: synchronized(this) {
                instance ?: SettingsRepository(context.applicationContext).also { instance = it }
            }
    }
}

// Keep legacy keys for new entries. A stale edit must never replace a newer revision.
internal fun draftKey(entry: DiaryEntity?) =
    if (entry == null) "" else ":${entry.id}:${entry.createdAt}:${entry.updatedAt}"

internal fun draftValue(entry: DiaryEntity?, body: String, tag: String): Pair<String, String>? =
    when {
        entry == null && body.isBlank() -> null
        entry != null && entry.content == body && entry.tag == tag -> null
        else -> body to tag
    }

// Tag-only edits must preserve imported Markdown indentation and trailing line breaks.
internal fun diarySaveValue(entry: DiaryEntity?, body: String, tag: String): Pair<String, String>? {
    val content = if (entry?.content == body) body else body.trim()
    if (content.isBlank()) return null
    return draftValue(entry, content, tag)
}
