package com.cyz.scialmanac

import com.cyz.scialmanac.ai.Almanac
import com.cyz.scialmanac.ai.FortuneEngine
import com.cyz.scialmanac.data.FortuneEntity
import com.cyz.scialmanac.data.SettingsRepository
import java.time.LocalDate

internal data class DailyBrief(val title: String, val good: String, val bad: String)

// The widget and the notification share the same local preview until AI has produced a reading.
internal fun dailyBrief(date: LocalDate, saved: FortuneEntity?, settings: SettingsRepository): DailyBrief {
    val fortune = saved ?: if (settings.apiKey.isBlank()) FortuneEngine.localFallback(date.toString()) else null
    if (fortune != null) return DailyBrief(fortune.luckLevel, operationLine(fortune.yi, "宜"), operationLine(fortune.ji, "忌"))
    val star = Almanac.zhiXing(date)
    val (good, bad) = when (star) {
        "建" -> "建立实验台账" to "省略对照"
        "除" -> "清理旧样品" to "混用标签"
        "满" -> "汇总数据" to "塞满日程"
        "平" -> "核对基线" to "随意改参数"
        "定" -> "敲定方案" to "反复换题"
        "执" -> "复现实验" to "凭印象记录"
        "破" -> "排查异常" to "删除原始数据"
        "危" -> "检查设备" to "忽略报警"
        "成" -> "整理成果" to "漏标单位"
        "收" -> "归档样品" to "用临时文件名"
        "开" -> "研读新文献" to "一次改动多个变量"
        else -> "备份数据" to "拖延记录"
    }
    return DailyBrief(star + "日", good, bad)
}

// Both regular saves and backup restores publish only after the database write commits.
internal suspend fun publishToday(context: android.content.Context, fortune: FortuneEntity) {
    if (fortune.date != LocalDate.now().toString()) return
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            FortuneWidget.refresh(context, fortune)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("FortuneWidget", "Could not refresh widget", e)
        }
        try {
            MorningReminder.refreshActive(context, fortune)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("MorningReminder", "Could not refresh notification", e)
        }
    }
}
