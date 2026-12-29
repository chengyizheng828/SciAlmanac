package com.cyz.scialmanac.data

import kotlinx.serialization.Serializable
import java.time.LocalDate

@Serializable
data class ApiProfile(val url: String, val key: String, val model: String)

@Serializable
data class BackupSettings(
    val profiles: List<ApiProfile>,
    val activeSlot: Int,
    val persona: String,
    val timeout: Int,
    val profileKeywords: List<String>,
    val profileSeen: Boolean,
    val askOptions: List<String>,
    val diaryTags: List<String>,
    val yiJiPool: List<String>,
    val memes: List<Meme>,
    val enableBlur: Boolean,
    val widgetTransparency: Int,
    val morningEnabled: Boolean,
    val morningMinute: Int,
    val showProgress: Boolean,
    val answers: Map<String, String>,
    val attempts: Map<String, Int>,
) {
    internal fun validate() {
        require(profiles.size == 3 && activeSlot in 0..2 && timeout in 1..3600) { "AI 配置无效" }
        require(widgetTransparency in 0..100 && morningMinute in 0..1439) { "外观或通知配置无效" }
        require(diaryTags.lastOrNull() == "其他" && diaryTags.distinct().size == diaryTags.size) { "日记标签无效" }
        fun dateValid(date: String) = runCatching { LocalDate.parse(date) }.isSuccess
        require(attempts.all { (date, n) -> dateValid(date) && n >= 0 && n < Int.MAX_VALUE }) { "重算记录无效" }
        require(answers.keys.all {
            val parts = it.split('|', limit = 4)
            parts.size == 4 && dateValid(parts[0]) && parts[1].toIntOrNull() in 0..2 && parts[3].isNotBlank()
        }) { "问卦记录无效" }
    }
}
