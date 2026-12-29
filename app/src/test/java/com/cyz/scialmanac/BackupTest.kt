package com.cyz.scialmanac

import com.cyz.scialmanac.data.*
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val day = "2026-12-27"
    private val settings = BackupSettings(
        profiles = (0..2).map { ApiProfile("https://example.org/$it", "test-secret-$it", "model-$it") },
        activeSlot = 2, persona = "温柔师姐", timeout = 90, profileKeywords = listOf("合成", "材料"),
        profileSeen = true, askOptions = listOf("核对编号", "复核"), diaryTags = listOf("实验", "其他"),
        yiJiPool = listOf("登记样品"), memes = listOf(Meme("🌿", "情绪崩溃")),
        enableBlur = false, widgetTransparency = 73, morningEnabled = true, morningMinute = 432,
        showProgress = true, answers = mapOf("$day|2|温柔师姐|实验|复核" to "先登记"),
        attempts = mapOf(day to 3),
    )
    private val data = BackupData(version = 3, ratings = mapOf(day to 1), settings = settings)
    private val password = "模拟备份密码1234".toCharArray()

    private fun export(snapshot: BackupData) = ByteArrayOutputStream().also {
        BackupManager.writeSnapshot(snapshot, it, password)
    }.toByteArray()

    @Test fun encryptedConfigOnlyRestoresAllSettings() {
        val file = export(data)
        assertFalse(file.decodeToString().contains("test-secret-2"))
        assertFalse(file.contentEquals(export(data)))
        assertEquals(data, BackupManager.read(file.inputStream(), password))
        val preview = BackupManager.previewCounts(data, emptySet(), emptyList())
        assertTrue(preview.hasChanges)
        assertTrue("问卦 1 条" in preview.summary())
        assertFalse(preview.summary().contains("test-secret"))
    }

    @Test fun fullBackupIncludesRecordsAndRejectsIncorrectPasswordAndChanges() {
        val full = data.copy(
            diaries = listOf(DiaryEntity(1, day, "复测", "实验")),
            fortunes = listOf(FortuneEntity(day, "中吉", "", "[]", "[]", "先核对")),
        )
        val file = export(full)
        assertEquals(full, BackupManager.read(file.inputStream(), password))
        assertThrows(PasswordRequired::class.java) { BackupManager.read(file.inputStream()) }
        assertThrows(IllegalStateException::class.java) {
            BackupManager.read(file.inputStream(), "wrong-password".toCharArray())
        }
        file[file.lastIndex] = (file.last().toInt() xor 1).toByte()
        assertThrows(IllegalStateException::class.java) { BackupManager.read(file.inputStream(), password) }
    }

    @Test fun plaintextSettingsAndInvalidProfilesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            BackupManager.writeSnapshot(data, ByteArrayOutputStream())
        }
        assertThrows(IllegalArgumentException::class.java) { settings.copy(activeSlot = 3).validate() }
        assertThrows(IllegalArgumentException::class.java) { settings.copy(widgetTransparency = -1).validate() }
        assertThrows(IllegalArgumentException::class.java) { settings.copy(answers = mapOf("bad" to "x")).validate() }
        val legacy = kotlinx.serialization.json.Json.encodeToString(BackupData.serializer(), data.copy(version = 2))
        assertThrows(IllegalArgumentException::class.java) { BackupManager.read(legacy.byteInputStream()) }
    }
}
