package com.cyz.scialmanac.ui.screen.settings

import com.cyz.scialmanac.ui.component.PairedButtons
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Slider
import com.cyz.scialmanac.glassAlpha
import kotlin.math.roundToInt
import com.cyz.scialmanac.MorningReminder
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.cyz.scialmanac.data.PasswordRequired
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.scale
import com.cyz.scialmanac.WidgetSample
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyz.scialmanac.BuildConfig
import com.cyz.scialmanac.R
import com.cyz.scialmanac.ai.AiClient
import com.cyz.scialmanac.data.BackupManager
import com.cyz.scialmanac.data.Meme
import com.cyz.scialmanac.data.SettingsRepository
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.component.MemeListEditor
import com.cyz.scialmanac.ui.component.StringListEditor
import com.cyz.scialmanac.ui.util.rememberBlurBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.RadioButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.glass.GlassDialog
import com.cyz.scialmanac.ui.util.LocalPageBackdrop
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface SettingsDialog {
    data object ApiBase : SettingsDialog
    data object ApiKey : SettingsDialog
    data object Model : SettingsDialog
    data object Keywords : SettingsDialog
}

/** 设置页二级菜单。 */
private enum class SubPage(val title: String) {
    Root("设置"),
    Ai("AI 接口"),
    AskOptions("问卦快捷选项"),
    Memes("热梗库"),
    DiaryTags("日记标签"),
    YiJiPool("宜忌候选库"),
    Appearance("外观与通知"),
    Data("本地数据"),
    About("关于"),
}

@Composable
fun SettingsScreen(
    appState: AppState, bottomInnerPadding: Dp, active: Boolean,
    configuringAi: Boolean, onReturnToday: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backdrop = rememberBlurBackdrop(appState.enableBlur)

    var page by remember { mutableStateOf(SubPage.Root) }
    val scrollBehavior = MiuixScrollBehavior()
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    // 每次打开对话框自增，用来重置输入框状态，同时保证退出动画期间内容不闪
    var dialogSession by remember { mutableIntStateOf(0) }
    LaunchedEffect(dialog) { if (dialog != null) dialogSession++ }
    var testResult by remember(appState.apiBaseUrl, appState.apiKey, appState.model) { mutableStateOf<String?>(null) }
    var testing by remember(appState.apiBaseUrl, appState.apiKey, appState.model) { mutableStateOf(false) }
    var pendingBackup by remember { mutableStateOf<com.cyz.scialmanac.data.BackupData?>(null) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupResult by remember { mutableStateOf<String?>(null) }

    var askOptions by remember(appState.importVersion) { mutableStateOf(appState.settings.askOptions) }
    var diaryTags by remember(appState.importVersion) { mutableStateOf(appState.settings.diaryTags) }
    var memes by remember(appState.importVersion) { mutableStateOf(appState.settings.memes) }
    var yiJiPool by remember(appState.importVersion) { mutableStateOf(appState.settings.yiJiPool) }

    // 列表编辑器拖动排序期间禁用外层列表滚动，避免手势冲突
    var listDragging by remember { mutableStateOf(false) }

    val models = remember(scope) { ModelListLoader(scope) }
    fun refreshModels() = models.refresh { AiClient(appState.settings).listModels() }
    fun closeModels() {
        models.cancel()
        if (dialog == SettingsDialog.Model) dialog = null
    }

    var exportPrompt by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf<CharArray?>(null) }
    var unlockUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var unlockError by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val password = exportPassword
        exportPassword = null
        if (uri == null) {
            password?.fill('\u0000')
            return@rememberLauncherForActivityResult
        }
        if (password == null) {
            backupResult = "导出已中断，请重新设置备份密码"
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                backupBusy = true
                val exported = withContext(Dispatchers.IO) {
                    val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("无法写入文件")
                    output.buffered().use { BackupManager.export(context, it, password) }
                }
                backupResult = "已加密导出全部配置和历史 · " + exported.summary()
            } catch (e: Exception) {
                backupResult = "导出失败：" + e.message
            } finally {
                password.fill('\u0000')
                backupBusy = false
            }
        }
    }

    var preview by remember { mutableStateOf("") }
    fun readBackup(uri: android.net.Uri, password: CharArray? = null) {
        scope.launch {
            backupBusy = true
            try {
                val (data, counts) = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri) ?: error("无法读取文件")
                    val backup = input.buffered().use { BackupManager.read(it, password) }
                    backup to BackupManager.preview(context, backup)
                }
                unlockUri = null
                if (counts.hasChanges) {
                    preview = counts.summary()
                    pendingBackup = data
                } else {
                    backupResult = "日记均已存在，无需导入"
                }
            } catch (_: PasswordRequired) {
                unlockError = null
                unlockUri = uri
            } catch (e: Exception) {
                if (password != null) unlockError = e.message ?: "无法解密文件"
                else backupResult = "读取失败：" + e.message
            } finally {
                password?.fill('\u0000')
                backupBusy = false
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) readBackup(uri)
    }
    if (exportPrompt || unlockUri != null) {
        BackupPasswordDialog(exportPrompt, backupBusy, unlockError, onCancel = {
            exportPrompt = false
            unlockUri = null
            unlockError = null
        }) { password ->
            if (exportPrompt) {
                exportPrompt = false
                exportPassword = password
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(Date())
                exportLauncher.launch("scialmanac-" + stamp + ".scibak")
            } else {
                unlockUri?.let { readBackup(it, password) }
            }
        }
    }

    GlassDialog(show = pendingBackup != null, title = "预计导入结果", backdrop = LocalPageBackdrop.current,
        onDismissRequest = { pendingBackup = null }) {
        Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)) {
            Text(preview, modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()), lineHeight = 24.sp)

            Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                TextButton(text = "取消", modifier = Modifier.weight(1f), onClick = { pendingBackup = null })
                TextButton(text = "导入", colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f), onClick = {
                        val data = pendingBackup ?: return@TextButton
                        pendingBackup = null
                        backupBusy = true
                        scope.launch {
                            try {
                                val (f, d) = withContext(Dispatchers.IO) { BackupManager.merge(context, data) }
                                if (data.settings != null) {
                                    closeModels()
                                    appState.reloadSettings()
                                }
                                appState.importVersion++
                                appState.fortuneVersion++
                                backupResult = listOfNotNull(
                                    "已恢复配置和问卦历史".takeIf { data.settings != null },
                                    BackupManager.importResult(f, d, data.diaries.size).takeIf { it.isNotBlank() },
                                ).joinToString("，")
                            } catch (e: Exception) {
                                backupResult = "导入失败：" + e.message
                            } finally {
                                backupBusy = false
                            }
                        }
                    })
            }
        }
    }

    val shownPage = if (configuringAi) SubPage.Ai else page
    fun goBack() {
        if (configuringAi) onReturnToday() else page = SubPage.Root
    }
    BackHandler(enabled = active && shownPage != SubPage.Root) { goBack() }

    val pages = updateTransition(shownPage, label = "settingsNavigation")
    Scaffold(
        topBar = {
            pages.AnimatedContent(transitionSpec = { pageMotion() }) { header ->
                GlassTopAppBar(
                    backdrop = backdrop,
                    progressiveBlur = true,
                    title = header.title,
                    expandable = false,
                    scrollBehavior = scrollBehavior,
                    navigationIcon = {
                        if (header != SubPage.Root) {
                            GlassIconButton(onClick = { goBack() }) {
                                Icon(MiuixIcons.Symbol.ChevronBackward.toImageVector(), contentDescription = "返回")
                            }
                        }
                    },
                )
            }
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal)
    ) { innerPadding ->
        val rootList = rememberLazyListState()
        pages.AnimatedContent(
            modifier = Modifier.fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier),
            transitionSpec = { pageMotion() },
        ) { p ->
            val state = if (p == SubPage.Root) rootList else rememberLazyListState()
            SettingsList(innerPadding, state, scrollBehavior, scrollEnabled = !listDragging) {
                when (p) {
                    SubPage.Root -> rootItems(
                        appState, askOptions, diaryTags, memes, yiJiPool, bottomInnerPadding,
                        onNavigate = { page = it },
                        onEditProfile = { dialog = SettingsDialog.Keywords },
                    )
                    SubPage.Ai -> aiItems(
                        appState, testResult, testing,
                        onTest = {
                            scope.launch {
                                testing = true
                                testResult = try {
                                    AiClient(appState.settings).testConnection()
                                } catch (e: Exception) {
                                    "连接失败：" + e.message
                                }
                                testing = false
                            }
                        },
                        onEditBase = { dialog = SettingsDialog.ApiBase },
                        onEditKey = { dialog = SettingsDialog.ApiKey },
                        onEditModel = {
                            dialog = SettingsDialog.Model
                            refreshModels()
                        },
                        bottomInnerPadding,
                    )
                    SubPage.AskOptions -> askOptionsItems(
                        askOptions,
                        onChange = {
                            askOptions = it
                            appState.settings.askOptions = it
                        },
                        onDraggingChange = { listDragging = it },
                        bottomInnerPadding,
                    )
                    SubPage.Memes -> memesItems(
                        memes,
                        onChange = {
                            memes = it
                            appState.settings.memes = it
                        },
                        onDraggingChange = { listDragging = it },
                        bottomInnerPadding,
                    )
                    SubPage.YiJiPool -> yiJiPoolItems(
                        yiJiPool,
                        onChange = {
                            yiJiPool = it
                            appState.settings.yiJiPool = it
                        },
                        onDraggingChange = { listDragging = it },
                        bottomInnerPadding,
                    )
                    SubPage.DiaryTags -> diaryTagsItems(
                        diaryTags,
                        onChange = {
                            // 「其他」永远沉底，与仓库写入逻辑保持一致
                            val reordered = it.filter { t -> t != "其他" } + "其他"
                            diaryTags = reordered
                            appState.settings.diaryTags = reordered
                        },
                        onDraggingChange = { listDragging = it },
                        bottomInnerPadding,
                    )
                    SubPage.Appearance -> appearanceItems(appState, bottomInnerPadding)
                    SubPage.Data -> dataItems(
                        if (backupBusy) "处理中…" else backupResult,
                        backupBusy,
                        onExport = { unlockError = null; exportPrompt = true },
                        onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        bottomInnerPadding,
                    )
                    SubPage.About -> aboutItems(bottomInnerPadding)
                }
            }
        }
    }

    // 四个对话框常驻挂载、用 show 控制：进入/退出动画由 Miuix 内部处理
    val d = dialog
    TextEditDialog(
        title = "接口地址",
        initial = appState.apiBaseUrl,
        label = "API Base URL",
        show = d == SettingsDialog.ApiBase,
        session = dialogSession,
        onDismiss = { dialog = null },
        onSave = { appState.apiBaseUrl = it; appState.syncToRepo(); dialog = null },
    )
    TextEditDialog(
        title = "API Key",
        initial = appState.apiKey,
        label = "sk-…",
        show = d == SettingsDialog.ApiKey,
        session = dialogSession,
        onDismiss = { dialog = null },
        onSave = { appState.apiKey = it; appState.syncToRepo(); dialog = null },
    )
    ModelPickerDialog(
        current = appState.model,
        loading = models.loading,
        error = models.error,
        models = models.items,
        show = d == SettingsDialog.Model,
        session = dialogSession,
        onRefresh = { refreshModels() },
        onDismiss = { closeModels() },
        onSave = { appState.model = it; appState.syncToRepo(); closeModels() },
    )
    TextEditDialog(
        title = "研究方向",
        initial = appState.profileKeywords.joinToString("、"),
        label = "研究方向与常用操作",
        multiLine = true,
        show = d == SettingsDialog.Keywords,
        session = dialogSession,
        onDismiss = { dialog = null },
        onSave = {
            appState.profileKeywords = it.split("、", ",", "，", ";", "；", "\n")
                .map { s -> s.trim() }.filter { s -> s.isNotEmpty() }
            appState.syncToRepo()
            dialog = null
        },
    )
}

private fun androidx.compose.animation.AnimatedContentTransitionScope<SubPage>.pageMotion(): androidx.compose.animation.ContentTransform {
    val direction = if (targetState == SubPage.Root) -1 else 1
    val motion = tween<androidx.compose.ui.unit.IntOffset>(280)
    return slideInHorizontally(motion) { direction * it } togetherWith
        slideOutHorizontally(motion) { -direction * it }
}

/** 各子页共用的列表骨架。 */
@Composable
private fun SettingsList(
    innerPadding: PaddingValues,
    state: androidx.compose.foundation.lazy.LazyListState,
    scrollBehavior: ScrollBehavior,
    scrollEnabled: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .scrollEndHaptic()
            .overScrollVertical()
            .padding(horizontal = 16.dp),
        contentPadding = innerPadding,
        overscrollEffect = null,
        userScrollEnabled = scrollEnabled,
    ) {
        content()
    }
}

/** 列表底部留白：让内容能滚过悬浮底栏。 */
private fun LazyListScope.bottomSpacer(bottomInnerPadding: Dp) {
    item { Spacer(Modifier.height(bottomInnerPadding)) }
}


private fun LazyListScope.rootItems(
    appState: AppState,
    askOptions: List<String>,
    diaryTags: List<String>,
    memes: List<Meme>,
    yiJiPool: List<String>,
    bottomInnerPadding: Dp,
    onNavigate: (SubPage) -> Unit,
    onEditProfile: () -> Unit,
) {
    item {
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth()) {
            ArrowPreference(title = "AI 接口", endActions = { PreferenceValue(appState.model) },
                onClick = { onNavigate(SubPage.Ai) })
            ArrowPreference(title = "科研画像", onClick = onEditProfile,
                endActions = { PreferenceValue(appState.profileKeywords.joinToString("、").ifBlank { "未设置" }) })
        }
    }
    item {
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth()) {
            ArrowPreference(title = "问卦快捷选项", endActions = { PreferenceValue("${askOptions.size} 个选项") }, onClick = { onNavigate(SubPage.AskOptions) })
            ArrowPreference(title = "宜忌候选库", endActions = { PreferenceValue(if (yiJiPool.isEmpty()) "自动生成" else "${yiJiPool.size} 条") }, onClick = { onNavigate(SubPage.YiJiPool) })
            ArrowPreference(title = "热梗库", endActions = { PreferenceValue("${memes.size} 条") }, onClick = { onNavigate(SubPage.Memes) })
            ArrowPreference(title = "日记标签", endActions = { PreferenceValue("${diaryTags.size} 个标签") }, onClick = { onNavigate(SubPage.DiaryTags) })
        }
    }
    item {
        Spacer(Modifier.height(8.dp))
        Card(Modifier.fillMaxWidth()) {
            ArrowPreference(title = "外观与通知", onClick = { onNavigate(SubPage.Appearance) })
            ArrowPreference(title = "本地数据", endActions = { PreferenceValue("备份与恢复") }, onClick = { onNavigate(SubPage.Data) })
            ArrowPreference(title = "关于", endActions = { PreferenceValue("v" + BuildConfig.VERSION_NAME) }, onClick = { onNavigate(SubPage.About) })
        }
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.aiItems(
    appState: AppState,
    testResult: String?,
    testing: Boolean,
    onTest: () -> Unit,
    onEditBase: () -> Unit,
    onEditKey: () -> Unit,
    onEditModel: () -> Unit,
    bottomInnerPadding: Dp,
) {
    item {
        Spacer(Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            AiOptions(appState)
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            ArrowPreference(title = "接口地址", endActions = { PreferenceValue(appState.apiBaseUrl.removePrefix("https://")) }, onClick = onEditBase)
            ArrowPreference(
                title = "API Key",
                endActions = { PreferenceValue(if (appState.apiKey.isBlank()) "未配置" else "已配置") },
                onClick = onEditKey,
            )
            ArrowPreference(title = "模型名称", endActions = { PreferenceValue(appState.model) }, onClick = onEditModel)
            ArrowPreference(
                title = "测试连接",
                summary = testResult,
                holdDownState = testing,
                onClick = onTest,
            )
        }
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.askOptionsItems(
    askOptions: List<String>,
    onChange: (List<String>) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    bottomInnerPadding: Dp,
) {
    item { Spacer(Modifier.height(12.dp)) }
    item {
        StringListEditor(
            items = askOptions,
            onItemsChange = onChange,
            onDraggingChange = onDraggingChange,
            addTitle = "添加问卦选项",
            addHint = "实验操作",
            defaults = SettingsRepository.DEFAULT_ASK_OPTIONS,
        )
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.memesItems(
    memes: List<Meme>,
    onChange: (List<Meme>) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    bottomInnerPadding: Dp,
) {
    item { Spacer(Modifier.height(12.dp)) }
    item {
        MemeListEditor(
            memes = memes,
            onMemesChange = onChange,
            onDraggingChange = onDraggingChange,
            defaults = SettingsRepository.DEFAULT_MEMES,
        )
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.diaryTagsItems(
    diaryTags: List<String>,
    onChange: (List<String>) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    bottomInnerPadding: Dp,
) {
    item { Spacer(Modifier.height(12.dp)) }
    item {
        StringListEditor(
            items = diaryTags,
            onItemsChange = onChange,
            onDraggingChange = onDraggingChange,
            undeletable = setOf("其他"),
            addTitle = "添加标签",
            addHint = "标签名称",
            defaults = SettingsRepository.DIARY_TAGS,
        )
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.yiJiPoolItems(
    yiJiPool: List<String>,
    onChange: (List<String>) -> Unit,
    onDraggingChange: (Boolean) -> Unit,
    bottomInnerPadding: Dp,
) {
    item { Spacer(Modifier.height(12.dp)) }
    item {
        StringListEditor(
            items = yiJiPool,
            onItemsChange = onChange,
            onDraggingChange = onDraggingChange,
            addTitle = "添加候选条目",
            addHint = "候选操作",
            defaults = emptyList(),
        )
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.appearanceItems(
    appState: AppState,
    bottomInnerPadding: Dp,
) {
    item {
        Spacer(Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            SwitchPreference(
                title = "背景模糊",
                checked = appState.enableBlur,
                onCheckedChange = { appState.enableBlur = it; appState.syncToRepo() },
            )
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            WidgetPreference(appState)
        }
        Spacer(Modifier.height(10.dp))
        Card(Modifier.fillMaxWidth()) {
            MorningOptions(appState)
            ProgressSwitch(appState)
            NotificationAccess()
        }
    }
    bottomSpacer(bottomInnerPadding)
}

@Composable
private fun BackupPasswordDialog(
    exporting: Boolean, busy: Boolean, error: String?,
    onCancel: () -> Unit, onSubmit: (CharArray) -> Unit,
) {
    // Keep credentials out of saved instance state.
    val first = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    val matches = first.text.toString() == repeat.text.toString()
    val ready = first.text.isNotBlank() && (!exporting || (first.text.length >= 8 && matches))
    GlassDialog(show = true, title = if (exporting) "设置备份密码" else "解锁备份",
        backdrop = LocalPageBackdrop.current, onDismissRequest = { if (!busy) onCancel() }) {
        Column(Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            if (exporting) Text("包含三组 AI 密钥、小组件、通知、自定义词条和历史记录。密码至少 8 位，遗忘后无法恢复。",
                fontSize = 14.sp, lineHeight = 21.sp)
            @Composable fun passwordField(state: TextFieldState, label: String) {
                GlassTextField(state = state, label = label, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    outputTransformation = { for (i in 0 until length) replace(i, i + 1, "•") })
            }
            passwordField(first, "备份密码")
            if (exporting) passwordField(repeat, "确认密码")
            if (exporting && repeat.text.isNotEmpty() && !matches) Text("两次密码不一致", fontSize = 13.sp)
            if (!busy && error != null) Text(error, fontSize = 13.sp)
            PairedButtons(left = "取消", right = if (busy) "解锁中…" else if (exporting) "选择位置" else "解锁",
                leftEnabled = !busy, rightEnabled = ready && !busy,
                onLeft = onCancel, onRight = { onSubmit(first.text.toString().toCharArray()) })
        }
    }
}

private fun LazyListScope.dataItems(
    backupResult: String?,
    busy: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    bottomInnerPadding: Dp,
) {
    item {
        Spacer(Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            val context = androidx.compose.ui.platform.LocalContext.current
            val counts by remember(context) {
                com.cyz.scialmanac.data.DatabaseHolder.get(context).fortuneDao().observeBackupCounts()
            }.collectAsState(initial = null)
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    text = when (counts?.isEmpty) {
                        null -> "正在统计…"
                        true -> "可单独备份配置和问卦历史"
                        false -> counts?.summary().orEmpty()
                    },
                    fontSize = 15.sp, fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(12.dp))
                PairedButtons(
                    left = "导入备份", right = "加密备份",
                    leftEnabled = !busy, rightEnabled = !busy,
                    onLeft = onImport, onRight = onExport, highlightRight = false,
                )
            }
        }
    }
    if (backupResult != null) {
        item {
            Text(
                text = backupResult,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            )
        }
    }
    bottomSpacer(bottomInnerPadding)
}

private fun LazyListScope.aboutItems(bottomInnerPadding: Dp) {
    item { AboutCard() }
    item { Spacer(Modifier.height(bottomInnerPadding)) }
}

/** KSU 同款关于卡片：居中图标、版本号、底部作者署名。 */
@Composable
private fun AboutCard() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_icon),
            contentDescription = null,
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(18.dp)),
        )
        Spacer(Modifier.height(12.dp))
        Text("科研黄历 Sci-Almanac", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            text = "v" + BuildConfig.VERSION_NAME,
            fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "给实验员的每日运势黄历。玄学仅供参考，实验安全请遵 SOP。",
            fontSize = 12.sp,
            lineHeight = 17.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "@给我程碗饭 2026",
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
        )
    }
}

/** 展示网关模型列表供选择；拉取失败时可手动输入。 */
@Composable
private fun ModelPickerDialog(
    current: String,
    loading: Boolean,
    error: String?,
    models: List<String>?,
    show: Boolean,
    session: Int,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var selected by remember(session) { mutableStateOf(current) }
    var manualMode by remember(session) { mutableStateOf(false) }
    val manualState = remember(session) { TextFieldState(current) }

    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = "模型名称",
        show = show,
        onDismissRequest = onDismiss,
    ) {
        Column {
            if (!manualMode) when {
                loading -> {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "正在拉取模型列表…",
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                error != null -> {
                    Text(
                        text = "获取失败：" + error,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        fontSize = 13.sp,
                        color = Color(0xFFEF4444),
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        text = "重试",
                        onClick = onRefresh,
                        colors = ButtonDefaults.textButtonColors(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(4.dp))
                }
                else -> {
                    val list = models.orEmpty()
                    if (list.isEmpty()) {
                        Text(
                            text = "接口没有返回可用模型",
                            fontSize = 13.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Spacer(Modifier.height(8.dp))
                    } else {
                        val display = if (list.contains(current)) list else listOf(current) + list
                        LazyColumn(modifier = Modifier.heightIn(max = 244.dp)) {
                            items(display) { id ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 46.dp)
                                        .clickable { selected = id },
                                ) {
                                    RadioButton(
                                        selected = selected == id,
                                        onClick = { selected = id },
                                    )
                                    Spacer(Modifier.padding(4.dp))
                                    Text(
                                        text = id,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }

            if (manualMode) {
                GlassTextField(
                    state = manualState,
                    modifier = Modifier.fillMaxWidth(),
                    label = "手动输入模型名称",
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                Spacer(Modifier.height(8.dp))
            }

            val candidate = if (manualMode) manualState.text.toString().trim() else selected
            PairedButtons(
                left = if (manualMode) "模型列表" else "手动输入",
                right = "确定",
                onLeft = { manualMode = !manualMode },
                onRight = { onSave(candidate) },
                rightEnabled = candidate.isNotBlank(),
            )
        }
    }
}

@Composable
private fun TextEditDialog(
    title: String,
    initial: String,
    label: String,
    multiLine: Boolean = false,
    show: Boolean,
    session: Int,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val state = remember(session) { TextFieldState(initial) }
    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = title,
        show = show,
        onDismissRequest = onDismiss,
        onDismissFinished = onDismiss,
    ) {
        Column {
            GlassTextField(
                state = state,
                modifier = Modifier.fillMaxWidth(),
                label = label,
                lineLimits = if (multiLine) {
                    TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 5)
                } else {
                    TextFieldLineLimits.SingleLine
                },
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                text = "保存",
                onClick = { onSave(state.text.toString()) },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AiOptions(app: AppState) {
    var slot by remember { mutableIntStateOf(app.settings.slot) }
    var persona by remember { mutableStateOf(app.settings.persona) }
    var timeout by remember { mutableIntStateOf(app.settings.timeout) }
    val roles = listOf("毒舌师兄", "温柔师姐", "玄学大师", "冷酷导师")
    val times = listOf(30, 60, 90, 120)
    GlassDropdownPreference(
        backdrop = LocalPageBackdrop.current, title = "接口配置",
        items = listOf("配置一", "配置二", "配置三"), selectedIndex = slot,
        onSelectedIndexChange = {
            app.settings.switchSlot(it)
            slot = it
            app.apiBaseUrl = app.settings.apiBaseUrl
            app.apiKey = app.settings.apiKey
            app.model = app.settings.model
        },
    )
    GlassDropdownPreference(
        backdrop = LocalPageBackdrop.current, title = "解读风格",
        items = roles, selectedIndex = roles.indexOf(persona).coerceAtLeast(0),
        onSelectedIndexChange = {
            persona = roles[it]
            app.settings.persona = persona
        },
    )
    GlassDropdownPreference(
        backdrop = LocalPageBackdrop.current, title = "请求超时",
        items = times.map { "$it 秒" }, selectedIndex = times.indexOf(timeout).coerceAtLeast(0),
        onSelectedIndexChange = {
            timeout = times[it]
            app.settings.timeout = timeout
        },
    )
}

@Composable
private fun ProgressSwitch(app: AppState) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(app.settings.showProgress) }
    var promoted by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(enabled) {
        promoted = enabled && com.cyz.scialmanac.LiveProgress.supported(context)
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        enabled = it
        app.settings.showProgress = it
        if (!it) app.errorMessage = "未获得通知权限"
    }
    SwitchPreference(
        title = "推算进度",
        checked = enabled,
        summary = if (!enabled) null else if (promoted) "允许实时更新" else "普通进度通知",
        onCheckedChange = {
            if (it) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else {
                enabled = false
                app.settings.showProgress = false
            }
        },
    )
}

@Composable
private fun WidgetPreference(app: AppState) {
    val context = LocalContext.current
    val day = app.today
    var transparency by remember(app.settings) { mutableIntStateOf(app.settings.widgetTransparency) }
    val sizes = WidgetSample.sizes
    var selected by androidx.compose.runtime.saveable.rememberSaveable {
        mutableIntStateOf(sizes.indexOfFirst { it.columns == 4 && it.rows == 2 })
    }
    val sample = sizes[selected]
    val content by androidx.compose.runtime.produceState<com.cyz.scialmanac.WidgetContent?>(
        null, day, app.fortuneVersion, app.hasAi,
    ) {
        value = withContext(Dispatchers.IO) {
            val fortune = com.cyz.scialmanac.data.DatabaseHolder.get(context).fortuneDao().get(day.toString())
            com.cyz.scialmanac.FortuneWidget.content(context, day, fortune)
        }
    }
    val preview = remember(day, content, sample) {
        content?.takeIf { it.day == day }?.let {
            com.cyz.scialmanac.FortuneWidget.card(context, it, sample.format)
        }
    }
    GlassDropdownPreference(
        title = "小组件预览", backdrop = LocalPageBackdrop.current,
        items = remember { sizes.map { it.label } }, selectedIndex = selected,
        onSelectedIndexChange = { selected = it },
    )
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("背景透明度", modifier = Modifier.weight(1f), fontSize = 15.sp)
            Text("$transparency%", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 14.sp)
        }
        Slider(
            value = transparency.toFloat(), valueRange = 0f..100f,
            onValueChange = { transparency = it.roundToInt() },
            onValueChangeFinished = {
                if (app.settings.widgetTransparency != transparency) {
                    app.settings.widgetTransparency = transparency
                    com.cyz.scialmanac.FortuneWidget.requestUpdate(context)
                }
            },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp)
        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
            androidx.compose.ui.graphics.Color(0xff85a6d8), androidx.compose.ui.graphics.Color(0xffb6aedb),
            androidx.compose.ui.graphics.Color(0xff80bcb9),
        )), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(12.dp),
        contentAlignment = Alignment.Center) {
        val scale = minOf(1f, maxWidth.value / sample.width, 260f / sample.height)
        // Lay out at the sample's true dp size before uniformly shrinking the preview.
        androidx.compose.runtime.key(preview) {
            androidx.compose.ui.viewinterop.AndroidView(
                modifier = Modifier.size(sample.width.dp * scale, sample.height.dp * scale)
                    .requiredSize(sample.width.dp, sample.height.dp).scale(scale),
                update = { frame ->
                    frame.findViewById<android.widget.ImageView>(com.cyz.scialmanac.R.id.widget_glass)
                        ?.imageAlpha = glassAlpha(transparency)
                },
                factory = { parent ->
                    android.widget.FrameLayout(parent).also { frame ->
                        if (preview != null) frame.addView(preview.apply(parent, frame))
                    }
                },
            )
        }
    }
    val manager = android.appwidget.AppWidgetManager.getInstance(context)
    val xiaomi = android.os.Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")
    if (xiaomi || !manager.isRequestPinAppWidgetSupported) {
        Text("桌面 → Android 小组件 → 科研黄历",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    } else {
        ArrowPreference(title = "添加桌面小组件", onClick = {
            val component = android.content.ComponentName(context, com.cyz.scialmanac.FortuneWidget::class.java)
            val requested = runCatching { manager.requestPinAppWidget(component, null, null) }
            if (!requested.getOrDefault(false)) {
                android.widget.Toast.makeText(context, "请从桌面小组件列表添加", android.widget.Toast.LENGTH_SHORT).show()
            }
        })
    }
}

@Composable
private fun PreferenceValue(value: String) {
    Text(text = value, fontSize = 14.sp, color = MiuixTheme.colorScheme.onSurfaceVariantActions,
        modifier = Modifier.widthIn(max = 142.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun MorningOptions(app: AppState) {
    val context = LocalContext.current
    val repo = app.settings
    var enabled by remember { mutableStateOf(repo.morningEnabled) }
    var minute by remember { mutableIntStateOf(repo.morningMinute) }
    var editing by remember { mutableStateOf(false) }
    var hourPart by remember { mutableIntStateOf(8) }
    var minutePart by remember { mutableIntStateOf(0) }
    fun setEnabled(value: Boolean) {
        enabled = value
        repo.morningEnabled = value
        MorningReminder.schedule(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        setEnabled(it)
        if (!it) app.errorMessage = "未获得通知权限"
    }
    var liveAllowed by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleResumeEffect(enabled) {
        liveAllowed = enabled && com.cyz.scialmanac.morningLiveAllowed(context)
        onPauseOrDispose { }
    }
    SwitchPreference(
        title = "每日运势",
        summary = if (!enabled) null else if (liveAllowed) "实时活动 · 30 分钟" else "普通通知",
        checked = enabled,
        onCheckedChange = {
            if (it) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else setEnabled(false)
        },
    )
    if (enabled) {
        ArrowPreference(title = "推送时间",
            endActions = { PreferenceValue(java.time.LocalTime.of(minute / 60, minute % 60).toString()) },
            onClick = {
                hourPart = minute / 60
                minutePart = minute % 60
                editing = true
            },
        )
    }
    GlassDialog(show = editing, title = "推送时间", backdrop = LocalPageBackdrop.current,
        onDismissRequest = { editing = false }) {
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                NumberPicker(value = hourPart, onValueChange = { hourPart = it }, range = 0..23,
                    modifier = Modifier.weight(1f), wrapAround = true, label = { it.toString().padStart(2, '0') })
                Text(":", fontSize = 20.sp)
                NumberPicker(value = minutePart, onValueChange = { minutePart = it }, range = 0..59,
                    modifier = Modifier.weight(1f), wrapAround = true, label = { it.toString().padStart(2, '0') })
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                TextButton(text = "取消", onClick = { editing = false }, modifier = Modifier.weight(1f))
                TextButton(text = "确定", colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f), onClick = {
                        minute = hourPart * 60 + minutePart
                        repo.morningMinute = minute
                        MorningReminder.schedule(context)
                        editing = false
                    })
            }
        }
    }
}

@Composable
private fun NotificationAccess() {
    val context = LocalContext.current
    val manager = context.getSystemService(android.app.NotificationManager::class.java)
    var appBlocked by remember { mutableStateOf(false) }
    var blocked by remember { mutableStateOf(emptyList<android.app.NotificationChannel>()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        appBlocked = !manager.areNotificationsEnabled()
        blocked = listOf(MorningReminder.CHANNEL, com.cyz.scialmanac.LiveProgress.CHANNEL)
            .mapNotNull { manager.getNotificationChannel(it) }
            .filter { it.importance == android.app.NotificationManager.IMPORTANCE_NONE }
        onPauseOrDispose { }
    }
    fun openSettings(id: String?) {
        val action = if (id == null) android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS
            else android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
        val intent = android.content.Intent(action)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        if (id != null) intent.putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, id)
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null)))
        }
    }
    if (appBlocked) {
        ArrowPreference(title = "系统通知已关闭", onClick = { openSettings(null) })
    } else {
        blocked.forEach { channel ->
            ArrowPreference(title = "系统已关闭「" + channel.name + "」", onClick = { openSettings(channel.id) })
        }
    }
}
