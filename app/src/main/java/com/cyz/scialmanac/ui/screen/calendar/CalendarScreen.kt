package com.cyz.scialmanac.ui.screen.calendar

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import top.yukonga.miuix.kmp.icon.symbol.Date
import top.yukonga.miuix.kmp.icon.symbol.ArrowDown
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyz.scialmanac.ai.FortuneEngine
import com.cyz.scialmanac.data.DiaryEntity
import com.cyz.scialmanac.data.FortuneEntity
import com.cyz.scialmanac.model.LuckLevel
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.util.rememberBlurBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.glass.GlassDialog
import com.cyz.scialmanac.ui.util.LocalPageBackdrop

private val json = Json { ignoreUnknownKeys = true }

private fun decodeList(raw: String): List<String> =
    try { json.decodeFromString<List<String>>(raw) } catch (_: Exception) { emptyList() }

@Composable
fun CalendarScreen(appState: AppState, bottomInnerPadding: Dp) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val engine = remember { FortuneEngine(context, appState.settings) }
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberBlurBackdrop(appState.enableBlur)

    val listState = rememberLazyListState()

    var fortunes by remember { mutableStateOf<Map<String, FortuneEntity>>(emptyMap()) }
    var diariesByDate by remember { mutableStateOf<Map<String, List<DiaryEntity>>>(emptyMap()) }
    var selectedDate by remember { mutableStateOf<String?>(null) }

    val todayDate = appState.today.toString()
    val currentYear = appState.today.year
    val currentMonth = appState.today.monthValue - 1
    var selectedYear by remember(currentYear) { mutableIntStateOf(currentYear) }


    // 今年定位到当月；切到其他年份回到一月；「回到今年」悬浮钮同样定位到当月
    LaunchedEffect(selectedYear, currentMonth) {
        if (selectedYear == currentYear) listState.scrollToItem(currentMonth + 1) else listState.scrollToItem(0)
    }

    // Include adjacent-month cells in the first and last rows of the year.
    LaunchedEffect(selectedYear, appState.fortuneVersion) {
        val year = java.time.Year.of(selectedYear)
        val start = year.atDay(1).minusDays(6).toString()
        val end = if (selectedYear == 9999) "9999-12-31" else year.atMonth(12).atEndOfMonth().plusDays(6).toString()
        val (byDay, notes) = withContext(Dispatchers.IO) {
            engine.fortunesInRange(start, end).associateBy { it.date } to
                engine.diariesInRange(start, end).groupBy { it.date }
        }
        fortunes = byDay
        diariesByDate = notes
    }

    Scaffold(
        topBar = {
            GlassTopAppBar(
                backdrop = backdrop,
                progressiveBlur = true,
                expandable = false,
                isContentScrolled = listState.canScrollBackward,
                title = "运势日历",
                scrollBehavior = scrollBehavior,
                actions = {
                    com.cyz.scialmanac.Review(appState, selectedYear)
                    YearDropdown(
                        selected = selectedYear,
                        onSelect = { selectedYear = it },
                    )
                    Spacer(Modifier.width(6.dp))
                },
            )
        },
        floatingActionButton = {
            if (selectedYear != currentYear) {
                GlassFloatingActionButton(
                    backdrop = backdrop,
                    onClick = { selectedYear = currentYear },
                    modifier = Modifier.padding(bottom = bottomInnerPadding),
                ) {
                    Icon(MiuixIcons.Symbol.Date.toImageVector(), contentDescription = "回到今年")
                }
            }
        },
        popupHost = { },
        contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal)
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .scrollEndHaptic()
                .overScrollVertical()
                .padding(horizontal = 16.dp),
            // Let month cards scroll behind the glass instead of clipping at the bar's lower edge.
            contentPadding = innerPadding,
            overscrollEffect = null,
        ) {
            item { Spacer(Modifier.height(12.dp)) }
            items((0..11).toList(), key = { it }) { month ->
                MonthCard(
                    year = selectedYear,
                    month = month,
                    isCurrentMonth = selectedYear == currentYear && month == currentMonth,
                    fortunes = fortunes,
                    diariesByDate = diariesByDate,
                    todayDate = todayDate,
                    onDayClick = { date -> selectedDate = date },
                )
                Spacer(Modifier.height(12.dp))
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        LegendRow()
                    }
                }
                Spacer(Modifier.height(bottomInnerPadding))
            }
        }
    }

    // 常驻挂载 + show 控制，退出动画播完期间用 shownDetailDate 保持标题稳定
    val sel = selectedDate
    var shownDetailDate by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(sel) { if (sel != null) shownDetailDate = sel }
    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = (sel ?: shownDetailDate).orEmpty(),
        show = sel != null,
        onDismissRequest = { selectedDate = null },
        onDismissFinished = { selectedDate = null },
    ) {
        val detailDate = sel ?: shownDetailDate
        val selectedFortune = fortunes[detailDate]
        val selectedDiaries = diariesByDate[detailDate].orEmpty()
        Column(Modifier.verticalScroll(rememberScrollState())) {
                val f = selectedFortune
                if (f == null) {
                    Text("这一天还没有运势记录。", fontSize = 13.sp)
                } else {
                    val level = LuckLevel.from(f.luckLevel)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(level.color, CircleShape))
                        Spacer(Modifier.padding(4.dp))
                        Text(level.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = level.color)
                    }
                    Spacer(Modifier.height(8.dp))
                val yi = decodeList(f.yi).map { com.cyz.scialmanac.operation(it, "宜") }
                val ji = decodeList(f.ji).map { com.cyz.scialmanac.operation(it, "忌") }
                if (yi.isNotEmpty()) Text("宜    " + yi.joinToString("、"), fontSize = 15.sp, lineHeight = 24.sp)
                if (ji.isNotEmpty()) Text("忌    " + ji.joinToString("、"), fontSize = 15.sp, lineHeight = 24.sp)
                    if (f.aiComment.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                    com.cyz.scialmanac.ReadingText(f.aiComment)
                    }
                }
                if (selectedDiaries.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("当日挫折日记", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    for (d in selectedDiaries) {
                    Text(d.tag, color = MiuixTheme.colorScheme.primary, fontSize = 13.sp)
                    com.cyz.scialmanac.ReadingText(d.content)
                    Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
}

@Composable
private fun MonthCard(
    year: Int,
    month: Int,
    isCurrentMonth: Boolean,
    fortunes: Map<String, FortuneEntity>,
    diariesByDate: Map<String, List<DiaryEntity>>,
    todayDate: String,
    onDayClick: (String) -> Unit,
) {

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            val prefix = "%04d-%02d-".format(java.util.Locale.ROOT, year, month + 1)
            val count = remember(prefix, fortunes) { fortunes.keys.count { it.startsWith(prefix) } }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((month + 1).toString() + " 月", fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    color = if (isCurrentMonth) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                if (count > 0) Text("已记录 $count 天", fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            Spacer(Modifier.height(14.dp))
            MonthGrid(
                year = year,
                month = month,
                fortunes = fortunes,
                diariesByDate = diariesByDate,
                todayDate = todayDate,
                onDayClick = onDayClick,
            )
        }
    }
}

/** 顶栏年份下拉框：点击后弹出年份列表，可上下滚动（以当前选中年为起点），选中即切换。 */
@Composable
private fun YearDropdown(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = selected.toString() + "年",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = MiuixIcons.Symbol.ArrowDown.toImageVector(),
                contentDescription = "选择年份",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(18.dp),
            )
        }
        GlassDialog(
            title = "选择年份",
            show = open,
            onDismissRequest = { open = false },
            backdrop = LocalPageBackdrop.current,
        ) {
            val first = (selected - 3).coerceIn(0, 9994)
            val years = rememberLazyListState(initialFirstVisibleItemIndex = first)
            LaunchedEffect(open) { if (open) years.scrollToItem(first) }
            LazyColumn(state = years, modifier = Modifier.heightIn(max = 272.dp)) {
                items(count = 9999) { index ->
                    val year = index + 1
                    val choose = {
                        open = false
                        if (year != selected) onSelect(year)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = choose).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(text = year.toString() + "年", modifier = Modifier.weight(1f))
                        top.yukonga.miuix.kmp.basic.RadioButton(selected = year == selected, onClick = choose)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendRow() {
    val items = LuckLevel.entries
    Column {
        for (row in items.chunked(4)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                for (lv in row) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(lv.color, CircleShape))
                        Spacer(Modifier.padding(2.dp))
                        Text(lv.label, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
                if (row.size == 3) Text("• 日记", modifier = Modifier.weight(1f), fontSize = 12.sp, color = MiuixTheme.colorScheme.primary)
            }
        }
    }
}

private data class DayCell(
    val date: String,
    val dayOfMonth: Int,
    val inMonth: Boolean,
)

@Composable
private fun MonthGrid(
    year: Int,
    month: Int,
    fortunes: Map<String, FortuneEntity>,
    diariesByDate: Map<String, List<DiaryEntity>>,
    todayDate: String,
    onDayClick: (String) -> Unit,
) {
    val cells = remember(year, month) {
        val first = java.time.LocalDate.of(year, month + 1, 1)
        val leading = first.dayOfWeek.value % 7
        val start = first.minusDays(leading.toLong())
        val weeks = (leading + first.lengthOfMonth() + 6) / 7
        List(weeks * 7) { index ->
            val day = start.plusDays(index.toLong())
            DayCell(day.toString(), day.dayOfMonth, day.monthValue == first.monthValue)
        }
    }

    val weekHeader = listOf("日", "一", "二", "三", "四", "五", "六")
    Row(modifier = Modifier.fillMaxWidth()) {
        weekHeader.forEach { w ->
            Text(
                text = w,
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            )
        }
    }

    cells.chunked(7).forEach { week ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            for (cell in week) {
                DayCellView(
                    modifier = Modifier.weight(1f),
                    cell = cell,
                    level = fortunes[cell.date]?.let { LuckLevel.from(it.luckLevel) },
                    hasDiary = diariesByDate.containsKey(cell.date),
                    isToday = cell.date == todayDate,
                    onClick = { onDayClick(cell.date) },
                )
            }
        }
    }
}

/** 等宽、44dp 高的日格：轻量实现，滚动时新进入的月份才能快速组合。
 * 圆点表示当日运势色，右上角小点为日记角标。 */
@Composable
private fun DayCellView(
    modifier: Modifier,
    cell: DayCell,
    level: LuckLevel?,
    hasDiary: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(44.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        if (isToday) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f), CircleShape),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = cell.dayOfMonth.toString(),
                fontSize = 15.sp,
                color = when {
                    !cell.inMonth -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.4f)
                    isToday -> MiuixTheme.colorScheme.primary
                    else -> MiuixTheme.colorScheme.onSurface
                },
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            )
            Spacer(Modifier.height(3.dp))
            Box(Modifier.size(5.dp).background(level?.color ?: androidx.compose.ui.graphics.Color.Transparent, CircleShape))
        }
        if (hasDiary) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(5.dp).background(MiuixTheme.colorScheme.primary, CircleShape))
            }
        }
    }
}

