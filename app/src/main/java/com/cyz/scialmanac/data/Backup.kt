package com.cyz.scialmanac.data

import android.content.Context
import kotlinx.serialization.Serializable
import androidx.room.withTransaction
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import kotlinx.serialization.json.Json

@Serializable
data class BackupData(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val fortunes: List<FortuneEntity> = emptyList(),
    val ratings: Map<String, Int> = emptyMap(),
    val diaries: List<DiaryEntity> = emptyList(),
    val settings: BackupSettings? = null,
)

internal data class ImportPreview(
    val newDays: Int,
    val replacedDays: Int,
    val newNotes: Int,
    val skippedNotes: Int,
    val configuration: String? = null,
) {
    val hasChanges get() = newDays > 0 || replacedDays > 0 || newNotes > 0 || configuration != null

    fun summary() = buildList {
        configuration?.let { add(it) }
        if (newDays + replacedDays > 0) add("运势  新增 $newDays 天，替换 $replacedDays 天")
        if (newNotes + skippedNotes > 0) add("日记  新增 $newNotes 篇，跳过 $skippedNotes 篇")
    }.joinToString("\n")
}

@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
object BackupManager {
    // Leave ample room for SQLite AUTOINCREMENT even after importing external IDs.
    private const val MAX_IMPORTED_ID = Long.MAX_VALUE / 2
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun export(context: Context, output: java.io.OutputStream, password: CharArray): BackupCounts {
        val db = DatabaseHolder.get(context)
        val settings = SettingsRepository.get(context)
        val data = db.withTransaction {
            val fortunes = db.fortuneDao().latest(Int.MAX_VALUE)
            val (config, ratings) = settings.snapshot()
            BackupData(
                version = 3, settings = config, ratings = ratings,
                fortunes = fortunes,
                diaries = db.diaryDao().latest(Int.MAX_VALUE),
            )
        }
        return writeSnapshot(data, output, password)
    }

    internal fun writeSnapshot(data: BackupData, output: java.io.OutputStream, password: CharArray? = null): BackupCounts {
        val counts = BackupCounts(data.fortunes.size, data.diaries.size)
        if (data.settings != null) {
            require(data.version == 3 && password != null && password.size >= 8) { "请设置至少 8 位的备份密码" }
            data.settings.validate()
            val bytes = java.io.ByteArrayOutputStream()
            json.encodeToStream(data, bytes)
            BackupCipher.write(bytes.toByteArray(), password, output)
            return counts
        }
        require(!counts.isEmpty) { "没有可导出的记录" }
        json.encodeToStream(data, output)
        return counts
    }

    fun read(input: java.io.InputStream, password: CharArray? = null): BackupData {
        val stream = input.buffered()
        val encrypted = BackupCipher.matches(stream)
        val payload = if (encrypted) BackupCipher.read(stream, password ?: throw PasswordRequired()) else null
        val data = try {
            json.decodeFromStream<BackupData>(payload?.inputStream() ?: stream)
        } catch (_: kotlinx.serialization.SerializationException) {
            error("无法识别备份文件")
        } finally {
            payload?.fill(0)
        }
        fun valid(date: String) = runCatching { java.time.LocalDate.parse(date) }.isSuccess
        if (encrypted) {
            require(data.version == 3 && data.settings != null) { "不支持此备份版本" }
            data.settings.validate()
            require(data.ratings.all { valid(it.key) && it.value in 0..2 }) { "还愿记录无效" }
        } else {
            require(data.version in 1..2 && data.settings == null) { "不支持此备份版本" }
            require(data.fortunes.isNotEmpty() || data.diaries.isNotEmpty()) { "备份中没有记录" }
        }
        require(data.fortunes.all { valid(it.date) } && data.diaries.all { valid(it.date) }) { "记录日期无效" }
        return data
    }

    internal suspend fun preview(context: Context, data: BackupData): ImportPreview {
        val db = DatabaseHolder.get(context)
        return db.withTransaction {
            val days = if (data.fortunes.isEmpty()) emptySet() else db.fortuneDao().dates().toHashSet()
            val notes = if (data.diaries.isEmpty()) emptyList() else db.diaryDao().latest(Int.MAX_VALUE)
            previewCounts(data, days, notes)
        }
    }

    internal fun previewCounts(
        data: BackupData, existingDays: Set<String>, existingNotes: List<DiaryEntity>,
    ): ImportPreview {
        val days = data.fortunes.mapTo(HashSet()) { it.date }
        val replacements = days.count { it in existingDays }
        val (fixed, reassign) = planNotes(existingNotes, data.diaries)
        val added = fixed.size + reassign.size
        val config = data.settings?.let {
            "将替换本机的 3 组 AI 配置及密钥、科研画像、自定义词条、外观、小组件和通知设置。\n" +
                "合并问卦 " + it.answers.size + " 条、还愿 " + data.ratings.size + " 天、重算 " + it.attempts.size + " 天"
        }
        return ImportPreview(days.size - replacements, replacements, added, data.diaries.size - added, config)
    }

    internal fun importResult(days: Int, added: Int, total: Int): String = buildList {
        if (days > 0) add("已导入运势 $days 天")
        if (added > 0) add("新增日记 $added 篇")
        if (total > added) add("跳过重复日记 " + (total - added) + " 篇")
    }.joinToString("，")

    suspend fun merge(context: Context, data: BackupData): Pair<Int, Int> {
        val db = DatabaseHolder.get(context)
        val count = db.withTransaction {
            db.fortuneDao().restoreBatch(data.fortunes)
            if (data.diaries.isEmpty()) return@withTransaction 0
            val dao = db.diaryDao()
            val (fixed, reassign) = planNotes(dao.latest(Int.MAX_VALUE), data.diaries)
            dao.restoreBatch(fixed)
            dao.restoreBatch(reassign)
            fixed.size + reassign.size
        }
        val settings = SettingsRepository.get(context)
        val days = data.fortunes.mapTo(HashSet()) { it.date }
        val ratings = if (data.settings != null) data.ratings
            else data.ratings.filter { it.key in days && it.value in 0..2 }
        settings.restore(data.settings, ratings)
        if (data.settings != null) {
            com.cyz.scialmanac.MorningReminder.schedule(context)
            com.cyz.scialmanac.FortuneWidget.requestUpdate(context)
        }
        restoredToday(data, java.time.LocalDate.now())?.let {
            com.cyz.scialmanac.publishToday(context, it)
        }
        return days.size to count
    }

    // Room REPLACE keeps the last row when a backup contains multiple entries for a day.
    internal fun restoredToday(data: BackupData, today: java.time.LocalDate): FortuneEntity? {
        val date = today.toString()
        return data.fortunes.lastOrNull { it.date == date }
    }

    internal fun planNotes(
        existing: List<DiaryEntity>, incoming: List<DiaryEntity>,
    ): Pair<List<DiaryEntity>, List<DiaryEntity>> {
        // IDs are local to a database. Reserve free IDs before assigning new ones to conflicts.
        val ids = existing.mapTo(HashSet()) { it.id }
        // Drop duplicate rows within the file, then match exact IDs first.
        // Each remaining local row can account for just one renumbered copy.
        val pending = incoming.toMutableSet()
        val remaining = HashMap<DiaryEntity, Int>()
        for (local in existing) {
            if (pending.remove(local)) continue
            val snapshot = local.copy(id = 0)
            remaining[snapshot] = (remaining[snapshot] ?: 0) + 1
        }
        val fixed = ArrayList<DiaryEntity>()
        val reassign = ArrayList<DiaryEntity>()
        for (note in pending.sortedBy { it.id }) {
            val snapshot = note.copy(id = 0)
            val copies = remaining[snapshot] ?: 0
            if (copies > 0) {
                remaining[snapshot] = copies - 1
                continue
            }
            if (note.id in 1L..MAX_IMPORTED_ID && ids.add(note.id)) fixed.add(note) else reassign.add(snapshot)
        }
        return fixed to reassign
    }
}
