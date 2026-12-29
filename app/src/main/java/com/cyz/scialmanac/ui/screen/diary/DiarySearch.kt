package com.cyz.scialmanac.ui.screen.diary

import com.cyz.scialmanac.data.DiaryEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private val separators = Regex("""[\s\p{Zs}]+""")
private val calendarDate = Regex("""(?:(\d{4})[-/年])?(\d{1,2})[-/月](\d{1,2})日?""")
private val calendarMonth = Regex("""(\d{4})[-/年](\d{1,2})月?""")

// Normalize only the date lookup. Keep the literal text for content and highlighting.
private fun dateFragment(term: String): String {
    calendarDate.matchEntire(term)?.let {
        val (year, month, day) = it.destructured
        // The leading hyphen anchors a yearless query to the month boundary.
        return year + "-" + month.padStart(2, '0') + "-" + day.padStart(2, '0')
    }
    calendarMonth.matchEntire(term)?.let {
        val (year, month) = it.destructured
        return year + "-" + month.padStart(2, '0')
    }
    return term.replace('/', '-')
}

internal class DiarySearch(query: String) {
    val terms = query.split(separators).filter { it.isNotBlank() }.distinct()
    private val fragments = terms.associateWith(::dateFragment)

    fun title(tag: String?, groups: Map<String, List<DiaryEntity>>?): String {
        if (groups.isNullOrEmpty() || (terms.isEmpty() && tag == null)) return "搜索日记"
        return "搜索日记 · " + groups.values.sumOf { it.size } + " 篇"
    }

    fun matches(entry: DiaryEntity) = fragments.all { (term, date) ->
        entry.content.contains(term, ignoreCase = true) ||
            entry.tag.contains(term, ignoreCase = true) || entry.date.contains(date)
    }

    suspend fun grouped(entries: List<DiaryEntity>, tag: String?): Map<String, List<DiaryEntity>> {
        val context = currentCoroutineContext()
        val groups = linkedMapOf<String, MutableList<DiaryEntity>>()
        for ((index, entry) in entries.withIndex()) {
            // A newer keystroke cancels this CPU-bound scan without waiting for the full list.
            if (index % 32 == 0) context.ensureActive()
            if (tag != null && entry.tag != tag) continue
            if (terms.isNotEmpty() && !matches(entry)) continue
            groups.getOrPut(entry.date.take(7)) { mutableListOf() }.add(entry)
        }
        return groups
    }
}

// Built once per Room emission, never once per keystroke.
internal class DiaryIndex private constructor(
    val entries: List<DiaryEntity>,
    val tags: List<String>,
    val months: Map<String, List<DiaryEntity>>,
) {
    companion object {
        suspend fun build(entries: List<DiaryEntity>): DiaryIndex {
            val months = DiarySearch("").grouped(entries, null)
            val tags = entries.mapTo(linkedSetOf()) { it.tag }
            // The first dropdown row clears the filter. Never shadow a real tag.
            val clearLabel = when {
                "全部标签" !in tags -> "全部标签"
                "不筛选" !in tags -> "不筛选"
                else -> generateSequence("全部标签（不限）") { "$it·" }.first { it !in tags }
            }
            return DiaryIndex(entries, listOf(clearLabel) + tags, months)
        }
    }

    fun validTag(tag: String?): String? = tag?.takeIf { tags.indexOf(it) > 0 }

    fun unfiltered(lookup: DiarySearch, tag: String?) = lookup.terms.isEmpty() && tag == null

    suspend fun results(lookup: DiarySearch, tag: String?) =
        if (unfiltered(lookup, tag)) months else lookup.grouped(entries, tag)
}
