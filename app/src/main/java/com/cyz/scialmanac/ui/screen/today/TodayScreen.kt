package com.cyz.scialmanac.ui.screen.today

import com.cyz.scialmanac.ui.component.PairedButtons
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyz.scialmanac.ai.FortuneEngine
import com.cyz.scialmanac.data.FortuneEntity
import com.cyz.scialmanac.model.LuckLevel
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.util.rememberBlurBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import com.cyz.scialmanac.ui.util.LocalPageBackdrop

private val json = Json { ignoreUnknownKeys = true }

private fun decodeList(raw: String): List<String> =
    try {
        json.decodeFromString<List<String>>(raw)
    } catch (_: Exception) {
        emptyList()
    }

@Composable
fun TodayScreen(
    appState: AppState, bottomInnerPadding: Dp, active: Boolean, onConfigureAi: () -> Unit,
) {
    val date = appState.today.toString()
    var onboarding by remember(appState.importVersion) { mutableStateOf(!appState.settings.profileSeen) }
    val profile = rememberTextFieldState()
    fun finish() {
        appState.settings.profileSeen = true
        onboarding = false
    }
    if (onboarding) {
        GlassDialog(show = true, backdrop = LocalPageBackdrop.current, title = "你的研究方向", onDismissRequest = { finish() }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassTextField(state = profile, label = "研究方向与常用操作", modifier = Modifier.fillMaxWidth())
                PairedButtons(
                    left = "跳过", right = "保存",
                    onLeft = { finish() },
                    onRight = {
                        appState.profileKeywords = profile.text.toString().split("、", ",", "，", "\n")
                            .map { it.trim() }.filter { it.isNotEmpty() }
                        appState.syncToRepo()
                        finish()
                    },
                    rightEnabled = profile.text.isNotBlank(),
                )
            }
        }
    } else {
        androidx.compose.runtime.key(date, appState.importVersion) { TodayPage(appState, bottomInnerPadding, date, active, onConfigureAi) }
    }
}

@Composable
private fun TodayPage(
    appState: AppState, bottomInnerPadding: Dp, date: String,
    active: Boolean, onConfigureAi: () -> Unit,
) {
    val context = LocalContext.current
    val engine = remember { FortuneEngine(context, appState.settings) }
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberBlurBackdrop(appState.enableBlur)

    var fortune by remember { mutableStateOf<FortuneEntity?>(null) }
    var reading by remember { mutableStateOf(true) }
    var generating by remember { mutableStateOf(false) }
    var task by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var resultKey by remember { mutableIntStateOf(0) }

    var showAskDialog by remember { mutableStateOf(false) }
    var resumeQuestion by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active && resumeQuestion) {
            showAskDialog = true
            resumeQuestion = false
        }
    }
    var showRegenConfirm by remember { mutableStateOf(false) }

    fun generate(retry: Boolean, reference: FortuneEntity? = null) {
        if (generating) return
        generating = true
        task = scope.launch {
            try {
                fortune = if (reference != null) engine.regenerateToday(reference)
                    else engine.generateToday(date, retry)
                resultKey++
                appState.fortuneVersion++
            } catch (e: kotlinx.coroutines.CancellationException) {
                resultKey = 0
                throw e
            } catch (e: Exception) {
                if (fortune == null) {
                    fortune = engine.save(FortuneEngine.localFallback(date))
                    appState.fortuneVersion++
                }
                resultKey = 0
                appState.errorMessage = e.message ?: "推算失败"
            } finally {
                generating = false
            }
        }
    }

    LaunchedEffect(date) {
        fortune = try {
            engine.fortuneFor(date)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            reading = false
            appState.errorMessage = "今日黄历读取失败，请重试"
            return@LaunchedEffect
        }
        reading = false
        if (fortune == null) generate(false)
        else com.cyz.scialmanac.FortuneWidget.refresh(context, fortune)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // The top inset scrolls with the content. Even a short reading can pass under the glass.
        val viewportHeight = (maxHeight - bottomInnerPadding).coerceAtLeast(0.dp)
        Scaffold(
            topBar = {
                GlassTopAppBar(
                    backdrop = backdrop,
                    progressiveBlur = true,
                    expandable = false,
                    isContentScrolled = listState.canScrollBackward,
                    title = "今日黄历",
                    actions = { fortune?.let { com.cyz.scialmanac.DailyShareButton(it) } },
                    scrollBehavior = scrollBehavior
                )
            },
            popupHost = { },
            contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Horizontal)
        ) { innerPadding ->
            val primary = MiuixTheme.colorScheme.primary
            val accent = fortune?.let { LuckLevel.from(it.luckLevel).color } ?: primary
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (backdrop != null) Modifier.layerBackdrop(backdrop)
                        .navigationBackdrop(bottomInnerPadding, primary, accent) else Modifier)
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 16.dp),
                // Inset the end of the list, not the viewport sampled by the floating bar.
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding(),
                    bottom = bottomInnerPadding + innerPadding.calculateBottomPadding(),
                ),
                overscrollEffect = null,
            ) {
                item {
                    Column(
                        modifier = Modifier
                            .heightIn(min = if (fortune != null && backdrop != null) viewportHeight else 0.dp)
                            .padding(top = 8.dp, bottom = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val (dateText, weekText) = engine.todayDisplay()
                        FortuneCard(
                            fortune = fortune,
                            dateText = dateText,
                            weekText = weekText,
                            reading = reading,
                            hasAi = appState.hasAi,
                            generating = generating,
                            resultKey = resultKey,
                            onRegenerate = {
                                val current = fortune
                                when {
                                    generating -> task?.cancel()
                                    current == null -> generate(true)
                                    !appState.hasAi -> onConfigureAi()
                                    FortuneEngine.isOffline(current) -> generate(true)
                                    else -> showRegenConfirm = true
                                }
                            },
                        )
                        AskEntryCard(onOpen = { showAskDialog = true })
                        fortune?.let { com.cyz.scialmanac.DailyExtras(it, appState) }
                    }
                }
            }
        }

        AskDialog(
            visible = showAskDialog,
            engine = engine,
            appState = appState,
            onClose = { showAskDialog = false },
        onConfigureAi = {
            showAskDialog = false
            resumeQuestion = true
            onConfigureAi()
        },
        )

        GlassDialog(
            backdrop = LocalPageBackdrop.current,
            title = "再算一卦？",
            show = showRegenConfirm,
            onDismissRequest = { showRegenConfirm = false },
            onDismissFinished = { showRegenConfirm = false },
        ) {
            Column {
                Text(
                    text = when (appState.settings.attempts(date)) {
                        0 -> "天机尚可再问。"
                        1 -> "你似乎对今天的安排颇有意见。"
                        else -> "要不这黄历你来写？"
                    },
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
                Spacer(Modifier.height(12.dp))
                PairedButtons(
                    left = "取消", right = "再算一签",
                    onLeft = { showRegenConfirm = false },
                    onRight = {
                        showRegenConfirm = false
                        fortune?.let { generate(true, it) }
                    },
                )
            }
        }
    }
}

// On short days there is only a plain surface under the navigation glass.
// Give the bar a subtle, theme-aware backdrop without putting controls underneath it.
private fun Modifier.navigationBackdrop(height: Dp, primary: Color, accent: Color) = drawWithCache {
    val y = size.height - height.toPx() * .58f
    val radius = minOf(size.width * .34f, 110.dp.toPx())
    val left = Offset(size.width * .26f, y)
    val right = Offset(size.width * .75f, y)
    val cool = Brush.radialGradient(listOf(primary.copy(alpha = .14f), Color.Transparent), left, radius)
    val warm = Brush.radialGradient(listOf(accent.copy(alpha = .12f), Color.Transparent), right, radius)
    onDrawBehind {
        drawCircle(cool, radius, left)
        drawCircle(warm, radius, right)
    }
}

/** Keep the orbit phase in the draw pass so the card doesn't recompose every frame. */
@Composable
private fun ThinkingBlock(compact: Boolean = false) {
    val primary = MiuixTheme.colorScheme.primary
    val orbit = rememberInfiniteTransition(label = "orbit")
    val phase = orbit.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing)),
        label = "electronPosition",
    )
    Canvas(Modifier.fillMaxWidth().height(if (compact) 52.dp else 144.dp).semantics {
        contentDescription = "正在推算"
        progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
    }) {
        val angle = phase.value
        val radius = size.height * 0.40f
        val pulse = (1f + sin(angle * 2)) / 2f
        val glow = radius * (1.1f + pulse * 0.25f)
        drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = 0.17f), Color.Transparent),
            center, glow), glow)
        val minor = radius * 0.37f
        val line = Stroke(if (compact) 1.dp.toPx() else 1.5.dp.toPx())
        repeat(3) { index ->
            rotate(index * 60f + 8f * sin(angle)) {
                drawOval(primary.copy(alpha = 0.28f), center - Offset(radius, minor),
                    Size(radius * 2f, minor * 2f), style = line)
                val t = angle + index * 2f
                drawCircle(primary, radius * 0.088f, center + Offset(radius * cos(t), minor * sin(t)))
            }
        }
        drawCircle(primary, radius * (0.105f + pulse * 0.04f))
    }
}

@Composable
private fun TypewriterText(
    text: String,
    animKey: Any,
    color: Color,
    immediate: Boolean = false,
    reserveHeight: Boolean = false,
) {
    val formatted = com.cyz.scialmanac.rememberReading(text)
    var shown by remember(animKey) { mutableIntStateOf(if (immediate) formatted.length else 0) }
    LaunchedEffect(animKey, text, immediate) {
        if (immediate) shown = formatted.length
        while (shown < formatted.length) {
            val next = (shown + 1 + (formatted.length - shown) / 20).coerceAtMost(formatted.length)
            shown = if (formatted[next - 1].isHighSurrogate() && next < formatted.length) next + 1 else next
            delay(22)
        }
    }
    Box {
        if (reserveHeight && shown < formatted.length) {
            Text(
                text = formatted,
                fontSize = 15.sp,
                lineHeight = 24.sp,
                color = Color.Transparent,
                modifier = Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics { },
            )
        }
        Text(
            text = formatted.subSequence(0, shown.coerceAtMost(formatted.length)),
            fontSize = 15.sp,
            lineHeight = 24.sp,
            color = color,
        )
    }
}

@Composable
private fun HomeSkeleton(cancel: (() -> Unit)?) {
    val pulse = rememberInfiniteTransition(label = "home").animateFloat(
        initialValue = .055f, targetValue = .115f,
        animationSpec = infiniteRepeatable(tween(860), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "pulse",
    )
    val ink = MiuixTheme.colorScheme.onSurface
    @Composable fun bar(fraction: Float, height: Int) {
        Canvas(Modifier.fillMaxWidth(fraction).height(height.dp)) {
            drawRoundRect(ink.copy(alpha = pulse.value), cornerRadius = androidx.compose.ui.geometry.CornerRadius(10.dp.toPx()))
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = "正在加载今日黄历"
                    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
                }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    bar(.56f, 16)
                    bar(.36f, 38)
                }
                if (cancel != null) TextButton(text = "取消", onClick = cancel)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(2) {
                    Column(Modifier.weight(1f).background(ink.copy(alpha = .032f),
                        androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        bar(.2f, 20)
                        bar(.92f, 14)
                        bar(.74f, 14)
                        bar(.86f, 14)
                    }
                }
            }
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            bar(.3f, 20)
            bar(1f, 15)
            bar(.94f, 15)
            bar(.62f, 15)
        }
    }
}

@Composable
private fun FortuneCard(
    fortune: FortuneEntity?,
    dateText: String,
    weekText: String,
    reading: Boolean,
    hasAi: Boolean,
    generating: Boolean,
    resultKey: Int,
    onRegenerate: () -> Unit,
) {
    if (fortune == null && (reading || generating)) {
        HomeSkeleton(if (generating) onRegenerate else null)
        return
    }
    val level = LuckLevel.from(fortune?.luckLevel)
    // 颜色只按等级取标准色，不用 AI 返回的主题色，保证同一天同一级别人人一致
    val tint = androidx.compose.animation.animateColorAsState(if (fortune == null) MiuixTheme.colorScheme.primary else level.color, label = "fortuneTint")
    val themeColor = tint.value
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().animateContentSize(tween(240)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dateText + "  " + weekText, fontSize = 14.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    if (fortune != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(level.label, fontSize = 38.sp, fontWeight = FontWeight.Bold, color = themeColor)
                    }
                }
                    TextButton(
                        text = when {
                            generating -> "取消"
                            fortune == null -> "今日算卦"
                        !hasAi -> "配置 AI"
                            FortuneEngine.isOffline(fortune) -> "重试 AI"
                            else -> "重新算卦"
                        },
                        onClick = onRegenerate,
                    )
                }
            if (fortune == null) return@Column
            Spacer(Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                YiJiColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = "宜",
                    items = decodeList(fortune.yi),
                    tint = Color(0xFF10B981),
                )
                Spacer(Modifier.width(10.dp))
                YiJiColumn(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    title = "忌",
                    items = decodeList(fortune.ji),
                    tint = Color(0xFFEF4444),
                )
            }
        }
    }
    if (fortune != null) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("今日解读", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (generating) {
                    ThinkingBlock(compact = true)
                } else {
                    TypewriterText(
                        text = fortune.aiComment,
                        animKey = fortune.date + "#" + resultKey,
                        color = MiuixTheme.colorScheme.onSurface,
                        immediate = resultKey == 0,
                        reserveHeight = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun YiJiColumn(
    modifier: Modifier,
    title: String,
    items: List<String>,
    tint: Color,
) {
    Column(modifier = modifier.background(tint.copy(alpha = 0.08f),
        RoundedCornerShape(16.dp)).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(tint, androidx.compose.foundation.shape.CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint)
        }
        Spacer(Modifier.height(6.dp))
        if (items.isEmpty()) {
            Text("—", fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        } else {
            for (item in items.take(3)) {
                Text(
                    text = remember(item, title) { com.cyz.scialmanac.operation(item, title) },
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** 问卦入口卡片。 */
@Composable
private fun AskEntryCard(onOpen: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(title = "今日科研问卦", onClick = onOpen)
    }
}

@Composable
private fun AskDialog(
    visible: Boolean,
    engine: FortuneEngine,
    appState: AppState,
    onClose: () -> Unit,
    onConfigureAi: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // 快捷选项来自设置页「问卦快捷选项」，可在设置里增删和拖动排序
    val repo = appState.settings
    val day = appState.today.toString()
    val profile = repo.askScope()
    val quickActions = repo.askOptions
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    var history by remember(profile) { mutableStateOf(emptyList<String>()) }
    val questionState = rememberTextFieldState("")
    var asking by remember { mutableStateOf(false) }
    var answer by remember(profile) { mutableStateOf("") }
    var answerKey by remember { mutableIntStateOf(0) }
    var fromCache by remember { mutableStateOf(false) }
    var answeredQuestion by remember { mutableStateOf("") }

    LaunchedEffect(visible, profile, asking) {
        if (visible && !asking) {
            history = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repo.cachedQuestions(day, profile)
            }
        }
    }

    var askTask by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun ask() {
        val q = questionState.text.toString().trim()
        if (q.isEmpty() || asking) return
        askTask = scope.launch {
            answeredQuestion = q
            asking = true
            answerKey++
            answer = ""
            fromCache = false
            try {
                val (text, cached) = engine.askFortune(q) { partial ->
                    // Only animate complete lines while Markdown delimiters may still be in flight.
                    answer = partial.substringBeforeLast('\n', "")
                }
                answer = text
                fromCache = cached
            } catch (e: Exception) {
                answer = ""
                if (e is kotlinx.coroutines.CancellationException) throw e
                appState.errorMessage = "问卦失败：" + (e.message ?: "未知错误")
            } finally {
                asking = false
            }
        }
    }

    fun choose(question: String) {
        val pick = pickQuestion(question, day, profile, repo::getAskAnswer)
        questionState.edit {
            replace(0, length, pick.question)
            selection = androidx.compose.ui.text.TextRange(length)
        }
        answer = pick.answer.orEmpty()
        answeredQuestion = if (pick.answer != null) pick.question else ""
        fromCache = pick.answer != null
        answerKey++
        focus.clearFocus()
    }

    GlassDialog(
        show = visible,
        backdrop = LocalPageBackdrop.current,
        title = "今日科研问卦",
        onDismissRequest = { if (!asking) onClose() },
    ) {
        val scroll = rememberScrollState()
        LaunchedEffect(answerKey) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxWidth().verticalScroll(scroll)) {
            if (!asking && (quickActions.isNotEmpty() || history.isNotEmpty())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val shortcut = Modifier.weight(1f).clip(RoundedCornerShape(16.dp))
                    val margin = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                    if (quickActions.isNotEmpty()) {
                        GlassDropdownPreference(
                            title = "常见操作", backdrop = LocalPageBackdrop.current,
                            items = quickActions, selectedIndex = quickActions.indexOf(questionState.text.toString()),
                            showValue = false, modifier = shortcut, insideMargin = margin,
                            onSelectedIndexChange = { choose(quickActions[it]) },
                        )
                    }
                    if (history.isNotEmpty()) {
                        GlassDropdownPreference(
                            title = "今日问答", backdrop = LocalPageBackdrop.current,
                            items = history, selectedIndex = history.indexOf(questionState.text.toString()),
                            showValue = false, modifier = shortcut, insideMargin = margin,
                            onSelectedIndexChange = { choose(history[it]) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            GlassTextField(
                state = questionState,
                modifier = Modifier.fillMaxWidth(),
                label = "实验操作",
                lineLimits = TextFieldLineLimits.SingleLine,
                enabled = !asking,
            )
            Spacer(Modifier.height(12.dp))
            if (asking) {
                TextButton(text = "取消", onClick = { askTask?.cancel() }, modifier = Modifier.fillMaxWidth())
            } else {
                PairedButtons(
                    left = "取消", right = if (appState.hasAi) "问卦" else "配置 AI",
                    onLeft = onClose,
                    onRight = {
                        focus.clearFocus()
                        if (appState.hasAi) ask() else onConfigureAi()
                    },
                    rightEnabled = !appState.hasAi || questionState.text.isNotBlank(),
                )
            }
            Column(Modifier.fillMaxWidth().animateContentSize(tween(200))) {
                if (asking && answer.isBlank()) {
                    ThinkingBlock(compact = true)
                } else if (answer.isNotBlank() && questionState.text.toString().trim() == answeredQuestion) {
                    Spacer(Modifier.height(16.dp))
                    TypewriterText(
                        text = answer,
                        animKey = answerKey,
                        color = MiuixTheme.colorScheme.onSurface,
                        immediate = fromCache,
                    )
                }
            }
        }
    }
}
