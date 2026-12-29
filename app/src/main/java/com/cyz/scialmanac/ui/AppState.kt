package com.cyz.scialmanac.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cyz.scialmanac.data.SettingsRepository

/** In-memory mirror of [SettingsRepository] so Compose recomposes on changes. */
class AppState(context: Context) {
    val settings = SettingsRepository.get(context)
    var today by mutableStateOf(java.time.LocalDate.now())

    var apiBaseUrl by mutableStateOf(settings.apiBaseUrl)
    var apiKey by mutableStateOf(settings.apiKey)
    val hasAi get() = apiKey.isNotBlank() && apiBaseUrl.isNotBlank()
    var model by mutableStateOf(settings.model)
    var profileKeywords by mutableStateOf(settings.profileKeywords)
    var enableBlur by mutableStateOf(settings.enableBlur)

    /** 每次重新算卦后自增，让日历等页面自动刷新运势数据。 */
    var importVersion by mutableIntStateOf(0)
    var fortuneVersion by mutableIntStateOf(0)

    /** 全局错误弹窗内容（AI 接口报错等），非空时 MainScreen 弹窗提示。 */
    var errorMessage by mutableStateOf<String?>(null)

    fun reloadSettings() {
        apiBaseUrl = settings.apiBaseUrl
        apiKey = settings.apiKey
        model = settings.model
        profileKeywords = settings.profileKeywords
        enableBlur = settings.enableBlur
    }

    fun syncToRepo() {
        settings.apiBaseUrl = apiBaseUrl
        settings.apiKey = apiKey
        settings.model = model
        settings.profileKeywords = profileKeywords
        settings.enableBlur = enableBlur
    }
}
