package com.cyz.scialmanac

import com.cyz.scialmanac.data.BackupData
import com.cyz.scialmanac.data.FortuneEntity
import com.cyz.scialmanac.data.BackupManager
import com.cyz.scialmanac.data.DiaryEntity
import com.cyz.scialmanac.data.draftKey
import com.cyz.scialmanac.data.diarySaveValue
import com.cyz.scialmanac.data.draftValue
import org.junit.Assert.*
import org.junit.Test
import com.cyz.scialmanac.ui.screen.today.pickQuestion
import com.cyz.scialmanac.ui.screen.settings.ModelListLoader
import kotlinx.coroutines.yield
import com.cyz.scialmanac.ui.screen.diary.DiarySearch
import com.cyz.scialmanac.ui.screen.diary.DiaryIndex
import com.cyz.scialmanac.ui.component.fitsButtonPair
import java.time.ZonedDateTime

class RegressionTest {
    private val note = DiaryEntity(1, "2026-12-27", "original", "test", 100, 101)

    @Test fun mergeKeepsLocalIdsAndAllocatesCollisionsLast() {
        val incoming = listOf(note.copy(content = "different"), note.copy(id = 2, content = "another"))
        val (fixed, reassign) = BackupManager.planNotes(listOf(note), incoming)
        assertEquals(listOf(incoming.last()), fixed)
        assertEquals(listOf(incoming.first().copy(id = 0)), reassign)
        val merged = listOf(note, fixed.single(), reassign.single().copy(id = 3))
        val repeated = BackupManager.planNotes(merged, incoming)
        assertTrue(repeated.first.isEmpty() && repeated.second.isEmpty())
    }

    @Test fun distinctNotesWithEqualTextSurvive() {
        val later = note.copy(id = 2, createdAt = 200, updatedAt = 201)
        val (fixed, reassign) = BackupManager.planNotes(listOf(note), listOf(later, later))
        assertEquals(listOf(later), fixed)
        assertTrue(reassign.isEmpty())
    }

    @Test fun acceptsLegacyBackupAndRejectsInvalidDatesAndFutureVersions() {
        val legacy = """{"version":1,"diaries":[{"id":1,"content":"original","date":"2026-12-27","tag":"test","createdAt":100,"updatedAt":101}]}"""
        assertEquals(note, BackupManager.read(legacy.byteInputStream()).diaries.single())
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.read(legacy.replace("12-27", "02-30").byteInputStream())
        }
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.read(legacy.replace("version\":1", "version\":99").byteInputStream())
        }
    }

    @Test fun alreadySentTodayDoesNotFireAgainAfterTimeEdit() {
        val now = ZonedDateTime.parse("2026-12-31T08:01+08:00[Asia/Shanghai]")
        assertEquals("2027-01-01T09:00", MorningReminder.nextTime(now, 540, "2026-12-31").toLocalDateTime().toString())
        assertEquals("2026-12-31T09:00", MorningReminder.nextTime(now, 540, "").toLocalDateTime().toString())
    }

    @Test fun springGapAndRepeatedHourDoNotDoubleFire() {
        val spring = ZonedDateTime.parse("2026-03-08T01:59-05:00[America/New_York]")
        val autumn = ZonedDateTime.parse("2026-11-01T01:31-04:00[America/New_York]")
        assertEquals("2026-03-08T03:30", MorningReminder.nextTime(spring, 150, "").toLocalDateTime().toString())
        assertEquals("2026-11-02T01:30", MorningReminder.nextTime(autumn, 90, "").toLocalDateTime().toString())
    }

    @Test fun chineseMarkdownAndOperationPrefixes() {
        val text = reading("**适合。**今天可以")
        assertEquals("适合。今天可以", text.text)
        assertTrue(text.spanStyles.any { it.start == 0 && it.end == 3 })
        assertEquals("核对编号", operation("**宜：核对编号**", "宜"))
    }

    @Test fun markdownTableSeparatesHeadersRowsAndFollowingText() {
        val text = reading("""
            | 样品 | 波长 |
            | --- | --- |
            | A | **450 nm** |
            | B | 510 nm |

            复核数据。
        """.trimIndent())
        assertEquals("样品   ·   波长\nA   ·   450 nm\nB   ·   510 nm\n\n复核数据。", text.text)
        val bold = text.spanStyles.filter { it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold }
            .map { text.text.substring(it.start, it.end) }
        assertEquals(listOf("样品", "波长", "450 nm"), bold)
    }

    @Test fun markdownTableKeepsMissingMeasurementsInTheirColumns() {
        val text = reading("|样品|温度|时间|\n|---|---|---|\n|A||5 min|\n|B|25 °C|")
        assertEquals("样品   ·   温度   ·   时间\nA   ·   —   ·   5 min\nB   ·   25 °C   ·   —", text.text)
    }

    @Test fun draftsAreScopedToOneRevisionAndDoNotReplaceNewNotes() {
        assertEquals("", draftKey(null))
        assertNotEquals(draftKey(null), draftKey(note))
        assertNotEquals(draftKey(note), draftKey(note.copy(id = 2)))
        assertNotEquals(draftKey(note), draftKey(note.copy(updatedAt = 102)))
        assertNotEquals(draftKey(note), draftKey(note.copy(createdAt = 90)))
    }

    @Test fun restoringOriginalRemovesDraftButTagOnlyEditsSurvive() {
        assertNull(draftValue(note, note.content, note.tag))
        assertEquals(note.content to "new", draftValue(note, note.content, "new"))
        assertEquals("" to note.tag, draftValue(note, "", note.tag))
        assertNull(draftValue(null, "  ", note.tag))
    }

    @Test fun diarySearchAcceptsUnpaddedDatesWithoutMatchingYearDigits() {
        val march = note.copy(date = "2026-03-07")
        listOf("3/7", "3月7日", "2026年3月7日", "2026/3/7", "2026-03-07", "2026年3月", "2026-3").forEach {
            assertTrue(it, DiarySearch(it).matches(march))
        }
        assertFalse(DiarySearch("6/3").matches(march))
        assertFalse(DiarySearch("2025/3/7").matches(march))
        assertFalse(DiarySearch("3/7").matches(march.copy(date = "2026-03-17")))
    }

    @Test fun diarySearchKeepsLiteralTextAndCombinesDateTagAndContent() {
        val query = DiarySearch("12月27日　TEST original")
        assertTrue(query.matches(note))
        assertFalse(query.matches(note.copy(tag = "other")))
        assertFalse(query.matches(note.copy(content = "other")))
        assertTrue(DiarySearch("3/7").matches(note.copy(content = "3/7")))
        assertTrue(DiarySearch("  ").matches(note))
    }

    @Test fun searchPreviewShowsFirstVisibleMatchAndKeepsMarkdown() {
        val rich = reading("前".repeat(300) + " **OLED** " + "后".repeat(300) + "溶剂")
        val preview = searchPreview(rich, listOf("溶剂", "oled"))
        assertTrue(preview.text.startsWith("…") && preview.text.endsWith("…"))
        assertTrue(preview.text.contains("OLED"))
        assertTrue(preview.spanStyles.any { preview.text.substring(it.start, it.end) == "OLED" })
        assertSame(rich, searchPreview(rich, listOf("3月7日")))
        assertSame(rich, searchPreview(rich, emptyList()))
    }

    @Test fun searchPreviewKeepsEmojiAtBothEdgesAndLongKeywords() {
        val emoji = "\uD83D\uDD2C"
        val rich = reading("a".repeat(20) + emoji + "b".repeat(39) + "目标" + "c".repeat(77) + emoji + "d".repeat(60))
        val preview = searchPreview(rich, listOf("目标"))
        assertTrue(preview.text.startsWith("…" + emoji))
        assertTrue(preview.text.endsWith(emoji + "…"))
        val term = "测".repeat(170)
        assertTrue(searchPreview(reading("前".repeat(300) + term), listOf(term)).text.endsWith(term))
    }

    @Test fun legacyDiaryWithoutTimestampsIsStableAcrossImports() {
        val raw = """{"version":1,"diaries":[{"id":1,"content":"old","date":"2025-01-01","tag":"a"}]}"""
        fun read(json: String) = BackupManager.read(json.byteInputStream()).diaries.single()
        val original = read(raw)
        assertEquals(0L, original.createdAt)
        assertEquals(0L, original.updatedAt)
        val repeated = BackupManager.planNotes(listOf(original.copy(id = 9)), listOf(read(raw)))
        assertTrue(repeated.first.isEmpty() && repeated.second.isEmpty())
        val partial = read(raw.replace("\"id\":1", "\"id\":1,\"createdAt\":123"))
        assertEquals(123L, partial.updatedAt)
    }

    @Test fun importPreviewCountsUniqueDaysAndUsesMergeRulesForCollisions() {
        val today = FortuneEntity(note.date, "吉", "蓝", "[]", "[]", "")
        val other = note.copy(content = "other")
        val data = BackupData(
            fortunes = listOf(today, today, today.copy(date = "2026-12-26")),
            diaries = listOf(note.copy(id = 10), other, other),
        )
        val counts = BackupManager.previewCounts(data, setOf(note.date), listOf(note))
        assertEquals(1, counts.newDays)
        assertTrue(counts.hasChanges)
        assertEquals(1, counts.replacedDays)
        assertEquals(1, counts.newNotes)
        assertEquals(2, counts.skippedNotes)
    }

    @Test fun diaryOnlyPreviewOmitsUnrelatedFortunes() {
        val data = BackupData(diaries = listOf(note))
        val counts = BackupManager.previewCounts(data, emptySet(), listOf(note))
        assertFalse(counts.hasChanges)
        assertEquals("日记  新增 0 篇，跳过 1 篇", counts.summary())
    }

    @Test fun extremeBackupIdsAreReassignedWithoutLosingNotes() {
        val incoming = listOf(
            note.copy(id = Long.MAX_VALUE),
            note.copy(id = Long.MAX_VALUE - 1, content = "other"),
            note.copy(id = 42, content = "normal"),
        )
        val (fixed, auto) = BackupManager.planNotes(emptyList(), incoming)
        assertEquals(listOf(incoming.last()), fixed)
        assertEquals(listOf("other", "original"), auto.map { it.content })
        assertTrue(auto.all { it.id == 0L })
        val merged = fixed + auto.mapIndexed { i, item -> item.copy(id = 43L + i) }
        val repeated = BackupManager.planNotes(merged, incoming)
        assertTrue(repeated.first.isEmpty() && repeated.second.isEmpty())
    }

    @Test fun exportedCountsMatchTheReadableSnapshotAndEmptyExportsAreRejected() {
        val out = java.io.ByteArrayOutputStream()
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.writeSnapshot(BackupData(), out)
        }
        assertEquals(0, out.size())
        val data = BackupData(
            fortunes = listOf(FortuneEntity(note.date, "吉", "蓝", "[]", "[]", "测试")),
            ratings = mapOf(note.date to 2),
            diaries = listOf(note, note.copy(id = 2, content = "另一篇")),
        )
        val counts = BackupManager.writeSnapshot(data, out)
        assertEquals("运势 1 天 · 日记 2 篇", counts.summary())
        assertEquals(data, BackupManager.read(out.toByteArray().inputStream()))
    }

    @Test fun importFeedbackOmitsEmptyCategoriesAndRetainsReplacementOnlyImports() {
        assertEquals("新增日记 2 篇，跳过重复日记 1 篇", BackupManager.importResult(0, 2, 3))
        assertEquals("已导入运势 1 天", BackupManager.importResult(1, 0, 0))
        val day = FortuneEntity(note.date, "吉", "蓝", "[]", "[]", "")
        val data = BackupData(fortunes = listOf(day))
        assertTrue(BackupManager.previewCounts(data, setOf(note.date), emptyList()).hasChanges)
    }

    @Test fun legacyTwinsSurviveButDuplicateRowsAndReimportsAreSkipped() {
        val row = """{"id":1,"date":"2026-01-01","content":"复测","tag":"记录"}"""
        val twin = row.replace("1,", "2,")
        val data = BackupManager.read("""{"version":1,"diaries":[$row,$twin,$row]}""".byteInputStream())
        val counts = BackupManager.previewCounts(data, emptySet(), emptyList())
        assertEquals(2, counts.newNotes)
        assertEquals(1, counts.skippedNotes)
        val (fixed, auto) = BackupManager.planNotes(listOf(note), data.diaries)
        assertEquals(listOf(2L), fixed.map { it.id })
        assertEquals(1, auto.size)
        val merged = listOf(note, fixed.single(), auto.single().copy(id = 3))
        assertFalse(BackupManager.previewCounts(data, emptySet(), merged).hasChanges)
    }

    @Test fun partialRestoreUsesMatchingIdsBeforeComparingContent() {
        val twin = note.copy(id = 2)
        val (fixed, auto) = BackupManager.planNotes(listOf(twin), listOf(note, twin, twin))
        assertEquals(listOf(note), fixed)
        assertTrue(auto.isEmpty())
    }

    @Test fun groupedSearchKeepsMonthAndEntryOrderWithTagAndKeywordFilters() = kotlinx.coroutines.runBlocking {
        val older = note.copy(id = 2, date = "2025-12-27")
        val sameMonth = note.copy(id = 3, date = "2026-12-01")
        val entries = listOf(note, sameMonth, note.copy(tag = "other"), older)
        val groups = DiarySearch("original").grouped(entries, "test")
        assertEquals(listOf("2026-12", "2025-12"), groups.keys.toList())
        assertEquals(listOf(note, sameMonth), groups["2026-12"])
        assertEquals(listOf(older), groups["2025-12"])
        assertEquals(entries, DiarySearch("").grouped(entries, null).values.flatten())
    }

    @Test fun supersededSearchStopsScanningBeforeTheEnd() = kotlinx.coroutines.runBlocking {
        val job = kotlinx.coroutines.Job()
        var reads = 0
        val entries = object : AbstractList<DiaryEntity>() {
            override val size = 20000
            override fun get(index: Int): DiaryEntity {
                if (++reads == 40) job.cancel()
                return note
            }
        }
        try {
            kotlinx.coroutines.withContext(job) { DiarySearch("missing").grouped(entries, null) }
            fail("Expected cancellation")
        } catch (_: kotlinx.coroutines.CancellationException) {
            assertTrue(reads in 40..72)
        }
    }

    @Test fun clearingSearchReusesOriginalMonthsAndKeepsTagOrder() = kotlinx.coroutines.runBlocking {
        val older = note.copy(id = 2, date = "2026-01-22", tag = "second")
        val entries = listOf(note, older, older.copy(id = 3))
        val index = DiaryIndex.build(entries)
        assertEquals(listOf("全部标签", "test", "second"), index.tags)
        assertEquals(listOf(note), index.results(DiarySearch(""), "test").values.flatten())
        assertTrue(index.results(DiarySearch("missing"), null).isEmpty())
        assertSame(index.months, index.results(DiarySearch("  "), null))
        assertEquals(entries, index.months.values.flatten())
        val changed = DiaryIndex.build(listOf(older))
        assertEquals(listOf("全部标签", "second"), changed.tags)
        assertEquals(listOf(older), changed.months.values.flatten())
    }

    @Test fun searchTitleCountsAcrossMonthsOnlyForCompletedFilters() = kotlinx.coroutines.runBlocking {
        val entries = listOf(note, note.copy(id = 2, date = "2025-01-01"), note.copy(id = 3, tag = "other"))
        val index = DiaryIndex.build(entries)
        val query = DiarySearch("original")
        val blank = DiarySearch("")
        assertEquals("搜索日记 · 3 篇", query.title(null, index.results(query, null)))
        assertEquals("搜索日记 · 2 篇", blank.title("test", index.results(blank, "test")))
        assertEquals("搜索日记", blank.title(null, index.months))
        assertEquals("搜索日记", query.title(null, null))
        assertEquals("搜索日记", query.title(null, emptyMap()))
    }

    @Test fun unchangedNotesDoNotCreateNewBackupRevisions() {
        assertNull(diarySaveValue(note, note.content, note.tag))
        assertNull(diarySaveValue(note, "  original  ", note.tag))
        assertNull(diarySaveValue(note, "   ", "different"))
        assertEquals("new" to "tag", diarySaveValue(null, "  new  ", "tag"))
    }

    @Test fun tagOnlySavePreservesMarkdownWhitespace() {
        val imported = note.copy(content = "    code  \n")
        assertEquals(imported.content to "changed", diarySaveValue(imported, imported.content, "changed"))
        assertNull(diarySaveValue(imported, imported.content, imported.tag))
    }

    @Test fun customTagNamedAllRemainsSelectableAndClearsAfterRemoval() = kotlinx.coroutines.runBlocking {
        val names = listOf("全部标签", "不筛选", "全部标签（不限）", "全部标签（不限）·")
        val records = names.mapIndexed { i, name -> note.copy(id = i.toLong() + 1, tag = name) }
        val index = DiaryIndex.build(records)
        assertEquals(names, index.tags.drop(1))
        assertEquals(names.size + 1, index.tags.distinct().size)
        assertEquals("全部标签", index.validTag("全部标签"))
        assertEquals(listOf(records.first()), index.results(DiarySearch(""), "全部标签").values.flatten())
        val remaining = DiaryIndex.build(records.drop(1))
        assertNull(remaining.validTag("全部标签"))
        assertNull(remaining.validTag(null))
    }

    @Test fun morningDeliveryRechecksSettingsAfterLoading() {
        val now = ZonedDateTime.parse("2026-12-27T08:05+08:00[Asia/Shanghai]")
        val date = now.toLocalDate()
        assertTrue(MorningReminder.shouldDeliver(now, date, 480, true, 480, ""))
        assertFalse(MorningReminder.shouldDeliver(now, date, 480, true, 540, ""))
        assertFalse(MorningReminder.shouldDeliver(now, date, 480, false, 480, ""))
        assertFalse(MorningReminder.shouldDeliver(now, date, 480, true, 480, date.toString()))
        assertFalse(MorningReminder.shouldDeliver(now.plusDays(1), date, 480, true, 480, ""))
        assertFalse(MorningReminder.shouldDeliver(now.minusMinutes(6), date, 480, true, 480, ""))
    }

    @Test fun morningDeliveryUsesTheSameSpringGapAsTheAlarm() {
        val midnight = ZonedDateTime.parse("2026-03-08T00:00-05:00[America/New_York]")
        val due = MorningReminder.nextTime(midnight, 150, "")
        assertFalse(MorningReminder.shouldDeliver(due.minusMinutes(1), due.toLocalDate(), 150, true, 150, ""))
        assertTrue(MorningReminder.shouldDeliver(due, due.toLocalDate(), 150, true, 150, ""))
    }

    @Test fun dailyOperationsSkipEmptyItemsAndStripOnlyTheRequestedPrefix() {
        val raw = """["", " **宜：核对编号** ", "宜：", "记录结果", "   "]"""
        assertEquals("核对编号 · 记录结果", operationLine(raw, "宜"))
        assertEquals("留空", operationLine("""["忌：留空"]""", "忌"))
        assertEquals("—", operationLine("[]", "宜"))
        assertEquals("—", operationLine("bad json", "忌"))
    }

    @Test fun widgetBreaksOnlyBetweenOperationsAndBalancesLines() {
        assertEquals("核对 · 整理", widgetText("核对 · 整理"))
        assertEquals("核对 · 整理\n记录 · 复测", widgetText("核对 · 整理 · 记录 · 复测"))
        val long = "没有分隔符时保留完整的长条目"
        assertEquals(long, widgetText(long))
        assertEquals(long + "\n检查 · 整理", widgetText(long + " · 检查 · 整理"))
    }

    @Test fun morningCardBalancesBothSidesAndKeepsTwoRows() {
        val card = MorningCard(DailyBrief("大吉", "核对编号 · 记录结果", "混用标签 · 跳过复核"))
        assertEquals("大吉", card.chip)
        assertEquals("宜 核对编号　忌 混用标签", card.collapsed)
        assertEquals("宜　核对编号 · 记录结果\n忌　混用标签 · 跳过复核", card.expanded)
        val long = MorningCard(DailyBrief("🔬".repeat(10), "长".repeat(100) + "\n另一行", "  "))
        assertEquals("🔬🔬🔬…", long.chip)
        assertEquals(2, long.expanded.lines().size)
        assertTrue(long.collapsed.endsWith("忌 —"))
    }

    @Test fun liveMorningExpiresWithoutExtendingPastMidnight() {
        val start = ZonedDateTime.parse("2026-12-27T08:00+08:00[Asia/Shanghai]")
        val midnight = start.toLocalDate().plusDays(1).atStartOfDay(start.zone)
        assertEquals(start.plusMinutes(30), morningExpiry(start, true))
        assertEquals(midnight, morningExpiry(start, false))
        assertEquals(midnight, morningExpiry(midnight.minusMinutes(5), true))
    }

    @Test fun compactButtonsRespectWidthAndLargerFonts() {
        assertTrue(fitsButtonPair(248f, 64f, 12f))
        assertTrue(fitsButtonPair(248f, 56f, 12f))
        assertFalse(fitsButtonPair(248f, 112f, 12f))
        assertFalse(fitsButtonPair(180f, 64f, 12f))
    }

    @Test fun oldModelResultCannotReplaceNewProvider() = kotlinx.coroutines.runBlocking {
        val loader = ModelListLoader(this)
        lateinit var old: kotlin.coroutines.Continuation<List<String>>
        loader.refresh { kotlin.coroutines.suspendCoroutine { old = it } }
        yield()
        loader.refresh { listOf("new") }
        yield()
        old.resumeWith(Result.success(listOf("old")))
        yield()
        assertEquals(listOf("new"), loader.items)
        assertNull(loader.error)
        assertFalse(loader.loading)
    }

    @Test fun staleModelFailureCannotStopRetryAndClosingCancelsLoad() = kotlinx.coroutines.runBlocking {
        val loader = ModelListLoader(this)
        lateinit var old: kotlin.coroutines.Continuation<List<String>>
        loader.refresh { kotlin.coroutines.suspendCoroutine { old = it } }
        yield()
        var cancelled = false
        loader.refresh {
            try { kotlinx.coroutines.awaitCancellation() } finally { cancelled = true }
        }
        yield()
        old.resumeWith(Result.failure(java.io.IOException("old error")))
        yield()
        assertTrue(loader.loading)
        assertNull(loader.error)
        loader.cancel()
        yield()
        assertTrue(cancelled)
        assertFalse(loader.loading)
        assertNull(loader.error)
    }

    @Test fun quickPickReusesOnlyTodaysAnswerForTheActiveProfile() {
        val cache = mapOf(("2026-12-27" to "0|导师|复测") to "**先检查**")
        fun pick(day: String, profile: String) =
            pickQuestion(" 复测 ", day, profile) { date, key -> cache[date to key] }
        val hit = pick("2026-12-27", "0|导师|")
        assertEquals("复测", hit.question)
        assertEquals("**先检查**", hit.answer)
        assertNull(pick("2026-12-28", "0|导师|").answer)
        assertNull(pick("2026-12-27", "1|导师|").answer)
        assertNull(pick("2026-12-27", "0|师姐|").answer)
    }

    @Test fun quickPickEmptyAndUnansweredQuestionsHaveNoAnswer() {
        val blank = pickQuestion("  ", "today", "scope") { _, _ -> error("Unexpected lookup") }
        assertNull(blank.answer)
        val next = pickQuestion("新问题", "today", "scope") { _, _ -> "  " }
        assertEquals("新问题", next.question)
        assertNull(next.answer)
    }

    @Test fun widgetMoodFollowsTheReadingAndUsesLocalFallback() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val brief = DailyBrief("小吉", "复核数据", "熬夜")
        assertTrue(widgetMood(day, brief, null).icon in listOf("🤓", "👀"))
        assertEquals("🫠", widgetMood(day, brief, "先歇会儿 🫠").icon)
        val bad = brief.copy(title = "大凶")
        assertTrue(widgetMood(day, bad, null).caption.isNotBlank())
        assertEquals(widgetMood(day, bad, null), widgetMood(day, bad, "普通解读"))
    }

    @Test fun compactWidgetsKeepWholeItemsAndTallWidgetsSeparateThem() {
        val line = "记录结果 · 核对编号 · 整理样品"
        assertEquals("记录结果", WidgetFormat.STRIP.operation(line))
        assertEquals("记录\n结果", WidgetFormat.RIBBON.operation(line))
        assertEquals("记录结果", WidgetFormat.SQUARE.operation(line))
        assertEquals("", WidgetFormat.BADGE.operation(line))
        assertEquals("记录结果\n核对编号", WidgetFormat.COLUMN.operation(line))
        assertEquals("记录结果\n核对编号\n整理样品", WidgetFormat.STACK.operation(line))
        assertEquals(WidgetFormat.entries.size, WidgetFormat.entries.distinctBy { it.width to it.height }.size)
    }

    @Test fun widgetPrefersWholeKnownCaptionsWithoutLeakingCommentText() {
        val brief = DailyBrief("平", "整理", "覆盖")
        val day = java.time.LocalDate.parse("2026-12-27")
        val mood = widgetMood(day, brief, "私人内容，👐格局打开")
        assertEquals(WidgetMood("👐", "👐格局打开"), mood)
        assertEquals("🖖格局裂开", widgetMood(day, brief, "🖖格局裂开").caption)
        assertEquals("ᥬ🌚᭄", widgetMood(day, brief, "ᥬ🌚᭄").caption)
        assertEquals(widgetMood(day, brief, null), widgetMood(day, brief, "私人内容"))
    }

    @Test fun oneMoodAdaptsWithoutChangingTheJoke() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val brief = DailyBrief("平", "整理", "覆盖")
        for ((caption, icon) in listOf("关你💨事" to "💨", "你是🐷吗" to "🐷", "给👴🏻整笑了" to "👴🏻",
            "👐格局打开" to "👐", "吃💩" to "💩", "我🍋了" to "🍋", "🖖格局裂开" to "🖖")) {
            val mood = widgetMood(day, brief, caption)
            assertEquals(caption, mood.forFormat(WidgetFormat.COLUMN))
            assertEquals(icon, mood.forFormat(WidgetFormat.COMPACT))
            assertTrue(mood.forFormat(WidgetFormat.WIDE).contains(icon))
        }
    }

    @Test fun everySuppliedExpressionIsMatchedAsOneUnit() {
        val expressions = """
            🌚🌝
            🌝
            🤙🤙🤙
            👉👈
            嘿嘿🤤🤤🤤
            😅😅😅
            🤗
            🥺
            🥴
            🤡
            🥵
            🥶
            💩
            🤢
            👀
            😰
            🌿
            ᥬ🌚᭄
            ᥬ🌝᭄
            烦💩了
            👌格局小了
            ✊格局正好
            👐格局打开
            🖖格局裂开
            👏👏👏优秀
            关你💨事
            给👴🏻整笑了
            我🍋了
            你是🐷吗
            吃💩
            🙉🙉🙉
            👋👋👋
            👌👌👌
            🙈🙈🙈
            💢💢💢
            ✌︎㋡
            ☚⍢⃝☚
            (≖֊≖)
            ಥ﹏ಥ
            Ϟ(๑⚈ ․̫ ⚈๑)⋆
            ૮₍ ˊᯅˋ₎ა
            `⎚⩊⎚´ ﾉｼﾞ
        """.trimIndent().lines()
        val brief = DailyBrief("平", "整理", "覆盖")
        val day = java.time.LocalDate.parse("2026-12-27")
        assertEquals(42, expressions.distinct().size)
        for (phrase in expressions) {
            val mood = widgetMood(day, brief, "测试 $phrase 。")
            assertEquals(phrase, mood.forFormat(WidgetFormat.COLUMN))
            assertEquals(phrase, mood.forFormat(WidgetFormat.LARGE))
        }
        for (phrase in listOf("👌格局小了", "✊格局正好", "👐格局打开", "🖖格局裂开")) {
            val mood = widgetMood(day, brief, phrase)
            assertEquals(phrase, mood.forFormat(WidgetFormat.WIDE))
            assertEquals(phrase.dropLast(4), mood.forFormat(WidgetFormat.COMPACT))
        }
    }

    @Test fun grassMeansAnOutburstAndIsNeverRandomlyAssigned() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val brief = DailyBrief("平", "整理", "覆盖")
        for (line in listOf("艹！又重跑", "艹!", "我快崩溃了", "心态炸了", "🌿")) {
            assertEquals("🌿", widgetMood(day, brief, line).icon)
        }
        for (level in listOf("平", "大吉", "小凶", "大凶")) {
            repeat(60) {
                assertNotEquals("🌿", widgetMood(day.plusDays(it.toLong()), brief.copy(title = level), null).icon)
            }
        }
    }

    @Test fun widgetPreviewSamplesFitTheirLayouts() {
        val samples = WidgetSample.sizes
        assertTrue(WidgetFormat.entries.size <= 16)
        assertEquals((1..5).flatMap { r -> (1..5).map { c -> c to r } }, samples.map { it.columns to it.rows })
        val expected = listOf(
            "COMPACT COMPACT STRIP PANORAMA PANORAMA",
            "PILLAR SQUARE MEDIUM WIDE BROAD",
            "RIBBON COLUMN TILE LARGE LARGE",
            "RIBBON STACK TALL POSTER POSTER",
            "RIBBON STACK TALL POSTER POSTER",
        )
        assertEquals(expected, samples.chunked(5).map { row -> row.joinToString(" ") { it.format.name } })
        assertEquals(25, samples.map { it.label }.distinct().size)
        assertTrue(samples.any { it.format == WidgetFormat.LARGE })
        assertTrue(samples.all { it.width >= it.format.width && it.height >= it.format.height })
        assertTrue(samples.any { it.columns == 4 && it.rows == 2 })
    }

    @Test fun calmingAdviceIsNotAnOutburst() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val brief = DailyBrief("平", "整理", "覆盖")
        for (line in listOf("别让自己心态爆炸", "不会当场崩溃", "避免心态爆炸", "差点就心态炸了")) {
            assertNotEquals("🌿", widgetMood(day, brief, line).icon)
        }
        assertEquals("🌿", widgetMood(day, brief, "别心态爆炸。但我真的快崩溃了").icon)
    }

    @Test fun widgetReadsExpressionsInOrderWithoutSplittingThem() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val brief = DailyBrief("平", "整理", "覆盖")
        assertEquals("🌚🌝", widgetMood(day, brief, "🌚🌝，然后才是👏👏👏优秀").caption)
        assertEquals("烦💩了", widgetMood(day, brief, "烦💩了，🖖格局裂开").caption)
        assertEquals("关你💨事", widgetMood(day, brief, "关你💨事     给👴🏻整笑了").caption)
    }

    @Test fun backupPublishesOnlyTheFinalRestoredFortuneForToday() {
        val day = java.time.LocalDate.parse("2026-12-27")
        val old = FortuneEntity(day.toString(), "平", "蓝", "[]", "[]", "旧")
        val last = old.copy(aiComment = "新")
        val yesterday = old.copy(date = day.minusDays(1).toString())
        val backup = BackupData(fortunes = listOf(old, last, yesterday))
        assertEquals(last, BackupManager.restoredToday(backup, day))
        assertNull(BackupManager.restoredToday(backup, day.plusDays(1)))
        assertNull(BackupManager.restoredToday(BackupData(diaries = listOf(note)), day))
    }

    @Test fun reviewSummaryHandlesEmptyAndRankedReports() {
        assertEquals("推算 0 天  ·  日记 0 条  ·  还愿 0 次",
            ReviewStats(0, 0, 0, null, emptyList()).summary())
        val summary = ReviewStats(10, 3, 2, 50, listOf("组会" to 2, "文献" to 1)).summary()
        assertTrue("自评命中率 50%" in summary)
        assertTrue("科研关键词   组会" in summary)
        assertTrue("2 次   66%" in summary)
    }

    @Test fun widgetGlassAlphaIsBoundedAndInverted() {
        assertEquals(255, glassAlpha(-1))
        assertEquals(255, glassAlpha(0))
        assertEquals(204, glassAlpha(20))
        assertEquals(128, glassAlpha(50))
        assertEquals(0, glassAlpha(100))
        assertEquals(0, glassAlpha(101))
    }
}
