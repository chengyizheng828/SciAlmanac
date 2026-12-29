package com.cyz.scialmanac.ui.screen.diary

import com.cyz.scialmanac.ui.component.PairedButtons
import androidx.compose.foundation.layout.size
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.glass.GlassIconButton
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import com.cyz.scialmanac.data.draftValue
import com.cyz.scialmanac.data.diarySaveValue
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import top.yukonga.miuix.kmp.basic.SnackbarResult
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyz.scialmanac.data.DatabaseHolder
import com.cyz.scialmanac.data.DiaryEntity
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.util.rememberBlurBackdrop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.preference.WindowSpinnerPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.glass.GlassDialog
import com.cyz.scialmanac.ui.util.LocalPageBackdrop

@Composable
fun DiaryScreen(appState: AppState, bottomInnerPadding: Dp, active: Boolean = true) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(appState.enableBlur)

    val dao = remember(context) { DatabaseHolder.get(context).diaryDao() }
    val index by remember(dao) {
        dao.observeAll().map { DiaryIndex.build(it) }.flowOn(kotlinx.coroutines.Dispatchers.Default)
    }.collectAsStateWithLifecycle(initialValue = null)
    val diaries = index?.entries.orEmpty()
    val snackbar = remember { SnackbarHostState() }
    var editing by remember { mutableStateOf<DiaryEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var menuEntry by remember { mutableStateOf<DiaryEntity?>(null) }
    // 每次打开编辑器自增，重置输入内容与标签选择
    var editorSession by remember { mutableIntStateOf(0) }
    var saving by remember { mutableStateOf(false) }
    fun openEditor(entry: DiaryEntity? = null) {
        if (saving) return
        editing = entry
        editorSession++
        showEditor = true
    }

    val search = androidx.compose.foundation.text.input.rememberTextFieldState()
    var tag by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var searching by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var focusOnOpen by remember { mutableStateOf(false) }
    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    val normalList = rememberLazyListState()
    val resultList = rememberLazyListState()
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun closeSearch() {
        focus.clearFocus()
        searching = false
        search.edit { replace(0, length, "") }
        tag = null
    }
    androidx.activity.compose.BackHandler(active && searching) { closeSearch() }
    LaunchedEffect(active) { if (!active && searching) closeSearch() }
    LaunchedEffect(searching, tag, search.text.toString()) {
        if (searching) resultList.scrollToItem(0)
    }
    val tags = index?.tags.orEmpty()
    val query = if (searching) search.text.toString().trim() else ""
    val lookup = remember(query) { DiarySearch(query) }
    val terms = lookup.terms
    val source = index
    val filter = tag
    val groups = when {
        source == null -> null
        source.unfiltered(lookup, filter) -> source.months
        // Restarting a producer alone retains its last value until the next result.
        else -> androidx.compose.runtime.key(source, terms, filter) {
            androidx.compose.runtime.produceState<Map<String, List<DiaryEntity>>?>(null) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    source.results(lookup, filter)
                }
            }.value
        }
    }
    LaunchedEffect(tags) {
        if (source != null) tag = source.validTag(tag)
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = backdrop,
                progressiveBlur = true,
                expandable = false,
                title = if (searching) lookup.title(filter, groups) else "挫折日记",
                navigationIcon = {
                    GlassIconButton(onClick = {
                        if (searching) closeSearch() else {
                            focusOnOpen = true
                            searching = true
                        }
                    }) {
                        if (searching) Icon(MiuixIcons.Symbol.ChevronBackward.toImageVector(), "返回")
                        else Icon(MiuixIcons.Symbol.Search.toImageVector(), "搜索日记")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (!searching) GlassFloatingActionButton(
                backdrop = backdrop,
                onClick = {
                    openEditor()
                },
                modifier = Modifier.padding(bottom = bottomInnerPadding),
            ) {
                Icon(MiuixIcons.Symbol.Add.toImageVector(), contentDescription = "记一笔")
            }
        },
        snackbarHost = {
            SnackbarHost(snackbar, Modifier.padding(bottom = if (searching) bottomInnerPadding else 0.dp))
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal)
    ) { innerPadding ->
        LazyColumn(
            state = if (searching) resultList else normalList,
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .scrollEndHaptic()
                .overScrollVertical()
                .padding(horizontal = 16.dp),
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            if (searching) item(key = "search") {
                LaunchedEffect(Unit) {
                    if (focusOnOpen) {
                        searchFocus.requestFocus()
                        focusOnOpen = false
                    }
                }
                Spacer(Modifier.height(12.dp))
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        GlassTextField(state = search, label = "内容、日期或标签", modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                            lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine)
                        if (tags.size > 1) {
                            top.yukonga.miuix.kmp.glass.GlassDropdownPreference(
                                title = "标签", backdrop = backdrop, items = tags,
                                selectedIndex = tags.indexOf(tag).coerceAtLeast(0),
                                onSelectedIndexChange = { tag = if (it == 0) null else tags[it] },
                            )
                        }
                    }
                }
            }
            if (groups != null && groups.isEmpty()) {
                item {
                    Spacer(Modifier.height(36.dp))
                    Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(MiuixIcons.Symbol.Book.toImageVector(), contentDescription = null,
                            modifier = Modifier.size(48.dp), tint = MiuixTheme.colorScheme.primary)
                        Spacer(Modifier.height(16.dp))
                                Text(
                                    if (diaries.isEmpty()) "暂无日记" else "无匹配记录",
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                        if (searching && (query.isNotEmpty() || tag != null)) {
                        Spacer(Modifier.height(12.dp))
                        TextButton(text = "清除筛选", onClick = {
                            search.edit { replace(0, length, "") }
                            tag = null
                        })
                    }
                    if (!searching && diaries.isEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            TextButton(text = "写第一篇日记", onClick = { openEditor() })
                        }
                    }
                }
            }
            groups.orEmpty().forEach { (month, entries) ->
                item(key = month) {
                    top.yukonga.miuix.kmp.basic.SmallTitle(
                        text = month.replace("-", " 年 ") + " 月  ·  " + entries.size + " 篇")
                }
                items(entries, key = { it.id }) { entry ->
                    DiaryCard(
                        entry = entry,
                    terms = terms,
                        onLongPress = { menuEntry = entry },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            item {
                Spacer(
                    Modifier.height(
                        bottomInnerPadding + 72.dp
                    )
                )
            }
        }
    }

    // 常驻挂载 + show 控制；退出动画期间用 shownMenu 保持内容稳定
    val menu = menuEntry
    var lastMenu by remember { mutableStateOf<DiaryEntity?>(null) }
    LaunchedEffect(menu) { if (menu != null) lastMenu = menu }
    val shownMenu = menu ?: lastMenu
    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = shownMenu?.tag.orEmpty(),
        show = menu != null,
        onDismissRequest = { menuEntry = null },
        onDismissFinished = { menuEntry = null },
    ) {
        Column {
            val m = shownMenu
            if (m != null) {
                Text(
                    text = com.cyz.scialmanac.rememberReading(m.content),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 3,
                )
                Spacer(Modifier.height(12.dp))
                PairedButtons(
                    left = "删除", right = "编辑",
                    destructiveLeft = true,
                    onLeft = {
                        menuEntry = null
                        focus.clearFocus()
                        scope.launch {
                            if (dao.delete(m.id) == 0) return@launch
                            val deletedDraft = appState.settings.readDraft(m)
                            appState.settings.writeDraft(m, null)
                            appState.fortuneVersion++
                            val result = snackbar.showSnackbar(
                                message = "已删除日记",
                                actionLabel = "撤销",
                                duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                if (dao.restoreIfAbsent(m) != -1L) {
                                    appState.settings.writeDraft(m, deletedDraft)
                                    appState.fortuneVersion++
                                } else {
                                    snackbar.showSnackbar("记录已存在，未覆盖")
                                }
                            }
                        }
                    },
                    onRight = {
                        openEditor(m)
                        menuEntry = null
                    },
                )
            }
        }
    }

    DiaryEditorDialog(
        show = showEditor,
        session = editorSession,
        initial = editing,
        tags = appState.settings.diaryTags,
        repo = appState.settings,
        saving = saving,
        onDismiss = { if (!saving) showEditor = false },
        onSave = { content, tag ->
            if (!saving) {
                saving = true
                val existing = editing
                scope.launch {
                    try {
                        val now = System.currentTimeMillis()
                        val entry = existing?.copy(content = content, tag = tag, updatedAt = now)
                            ?: DiaryEntity(date = java.time.LocalDate.now().toString(), content = content,
                                tag = tag, createdAt = now, updatedAt = now)
                        dao.upsert(entry)
                        appState.settings.writeDraft(existing, null)
                        showEditor = false
                        appState.fortuneVersion++
                    } catch (error: android.database.sqlite.SQLiteException) {
                        appState.errorMessage = "日记未保存，请检查存储空间后重试"
                    } finally {
                        saving = false
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DiaryCard(
    entry: DiaryEntity,
    terms: List<String>,
    onLongPress: () -> Unit,
) {
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 52.dp.toPx() }
    var swipe by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val currentMenu by androidx.compose.runtime.rememberUpdatedState(onLongPress)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .pointerInput(entry.id, threshold) {
                    detectHorizontalDragGestures(
                        onDragStart = { swipe = 0f },
                        onDragCancel = { swipe = 0f },
                        onDragEnd = {
                            if (swipe <= -threshold) currentMenu()
                            swipe = 0f
                        },
                        onHorizontalDrag = { change, delta ->
                            swipe = (swipe + delta).coerceIn(-threshold * 1.5f, 0f)
                            if (swipe < 0f) change.consume()
                        },
                    )
                }
                .graphicsLayer { translationX = swipe }
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onLongPress,
                    onLongClick = onLongPress,
                )
                .fillMaxWidth().padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.tag,
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.primary,
                )
                Text(
                    text = entry.date.takeLast(5).replace("-", " / "),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.height(8.dp))
            com.cyz.scialmanac.ReadingText(entry.content, terms)
        }
    }
}

@Composable
private fun DiaryEditorDialog(
    show: Boolean,
    session: Int,
    initial: DiaryEntity?,
    tags: List<String>,
    repo: com.cyz.scialmanac.data.SettingsRepository,
    saving: Boolean,
    onDismiss: () -> Unit,
    onSave: (content: String, tag: String) -> Unit,
) {
    var draft by remember(session) { mutableStateOf(repo.readDraft(initial)) }
    val body = draft?.first ?: initial?.content.orEmpty()
    val contentState = remember(session) { TextFieldState(body, androidx.compose.ui.text.TextRange(body.length)) }
    val selected = draft?.second ?: initial?.tag
    val otherIndex = tags.indexOf("其他")
    var tagIndex by remember(session) {
        mutableIntStateOf(if (selected == null) 0 else tags.indexOf(selected).takeIf { it >= 0 }
            ?: otherIndex.coerceAtLeast(0))
    }
    val customTagState = remember(session) { TextFieldState(selected?.takeUnless { it in tags }.orEmpty()) }
    fun selectedTag(): String = if (otherIndex >= 0 && tagIndex == otherIndex)
        customTagState.text.toString().trim().ifBlank { "其他" }
    else tags.getOrNull(tagIndex) ?: "其他"

    fun saveValue() = diarySaveValue(initial, contentState.text.toString(), selectedTag())
    val canSave by remember(session, tags) {
        androidx.compose.runtime.derivedStateOf { saveValue() != null }
    }

    fun keepDraft() {
        if (!show || saving) return
        val value = contentState.text.toString()
        repo.writeDraft(initial, draftValue(initial, value, selectedTag()))
    }
    if (show && !saving) {
        LaunchedEffect(session) {
            androidx.compose.runtime.snapshotFlow { contentState.text.toString() to selectedTag() }
                .collectLatest {
                    kotlinx.coroutines.delay(350)
                    keepDraft()
                }
        }
        androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) { keepDraft() }
    }

    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = when {
            initial != null && draft != null -> "继续编辑日记"
            initial != null -> "编辑日记"
            draft != null -> "继续写日记"
            else -> "写日记"
        },
        show = show,
        onDismissRequest = { keepDraft(); onDismiss() },
    ) {
        Column {
            GlassTextField(
                state = contentState,
                modifier = Modifier.fillMaxWidth(),
                label = "实验记录",
                enabled = !saving,
                lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
            )
            Spacer(Modifier.height(12.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                WindowSpinnerPreference(
                    title = "标签",
                    items = tags.map { DropdownItem(text = it) },
                    selectedIndex = tagIndex,
                    onSelectedIndexChange = { tagIndex = it },
                )
            }
            if (otherIndex >= 0 && tagIndex == otherIndex) {
                Spacer(Modifier.height(10.dp))
                GlassTextField(
                    state = customTagState,
                    modifier = Modifier.fillMaxWidth(),
                    label = "自定义标签",
                    lineLimits = androidx.compose.foundation.text.input.TextFieldLineLimits.SingleLine,
                )
            }
            Spacer(Modifier.height(12.dp))
            val save: () -> Unit = { saveValue()?.let { (body, tag) -> onSave(body, tag) } }
            if (initial != null && draft != null) {
                PairedButtons(
                    left = "恢复原文", right = "保存",
                    leftEnabled = !saving, rightEnabled = !saving && canSave,
                    onLeft = {
                        contentState.edit { replace(0, length, initial.content) }
                        val index = tags.indexOf(initial.tag)
                        tagIndex = if (index >= 0) index else otherIndex.coerceAtLeast(0)
                        customTagState.edit { replace(0, length, if (index < 0) initial.tag else "") }
                        repo.writeDraft(initial, null)
                        draft = null
                    },
                    onRight = save,
                )
            } else {
                TextButton(
                    text = "保存", onClick = save,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !saving && canSave,
                )
            }
        }
    }
}
