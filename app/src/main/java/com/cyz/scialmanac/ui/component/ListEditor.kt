package com.cyz.scialmanac.ui.component

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.key
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.cyz.scialmanac.data.Meme
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.glass.GlassDialog
import com.cyz.scialmanac.ui.util.LocalPageBackdrop
import kotlin.math.roundToInt

/**
 * 通用纵向拖动排序容器：长按每行右侧的拖动柄进入拖动模式，
 * 上下拖动实时预览新顺序，松手后通过 [onReorder] 一次性提交。
 * 用长按触发是为了和列表上下滚动手势错开，不会互相抢事件。
 */
@Composable
fun ReorderableColumn(
    items: List<String>,
    onReorder: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    rowHeight: Dp = 52.dp,
    onDraggingChange: (Boolean) -> Unit = {},
    locked: Set<String> = emptySet(),
    row: @Composable (item: String, isDragging: Boolean, dragHandle: Modifier) -> Unit,
) {
    val rowPx = with(LocalDensity.current) { rowHeight.roundToPx().toFloat() }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val last = items.indexOfFirst { it in locked }.let { if (it < 0) items.lastIndex else it - 1 }
    var origin by remember { mutableIntStateOf(-1) }
    var target by remember { mutableIntStateOf(-1) }
    var settling by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    val latestItems by androidx.compose.runtime.rememberUpdatedState(items)
    val currentReorder by androidx.compose.runtime.rememberUpdatedState(onReorder)
    val currentDragging by androidx.compose.runtime.rememberUpdatedState(onDraggingChange)
    DisposableEffect(Unit) {
        onDispose { if (origin >= 0) currentDragging(false) }
    }

    fun release(cancel: Boolean) {
        if (origin < 0 || settling) return
        val from = origin
        if (cancel) target = from
        val to = target
        settling = true
        scope.launch {
            try {
                // Start at the last pointer position, without snapping to an old animation value.
                animate(offset, (to - from) * rowPx, animationSpec = spring(
                    dampingRatio = 1f, stiffness = 650f,
                )) { value, _ -> offset = value }
                if (from != to && items == latestItems) {
                    val reordered = items.toMutableList()
                    reordered.add(to, reordered.removeAt(from))
                    currentReorder(reordered)
                }
            } finally {
                origin = -1
                target = -1
                offset = 0f
                settling = false
                currentDragging(false)
            }
        }
    }

    Column(modifier = modifier) {
        items.forEachIndexed { index, item ->
            key(item) {
                val lifted = index == origin
                val slot = when {
                    origin < 0 -> index
                    lifted -> target
                    index > origin && index <= target -> index - 1
                    index < origin && index >= target -> index + 1
                    else -> index
                }
                // Absolute positions survive the final list mutation without a second animation.
                val position = animateFloatAsState(slot * rowPx,
                    spring(dampingRatio = 0.92f, stiffness = 560f), label = "rowPosition")
                val lift = animateFloatAsState(if (lifted && !settling) 1f else 0f,
                    spring(dampingRatio = 1f, stiffness = 550f), label = "rowLift")
                Box(Modifier.fillMaxWidth().height(rowHeight).zIndex(if (lifted) 1f else 0f)
                    .graphicsLayer {
                        translationY = if (lifted) offset else position.value - index * rowPx
                        scaleX = 1f - 0.035f * lift.value
                        scaleY = 1f - 0.035f * lift.value
                        shadowElevation = 9.dp.toPx() * lift.value
                        shape = RoundedCornerShape(14.dp * lift.value)
                        clip = lift.value > 0f
                    }) {
                    val handle = Modifier.align(Alignment.CenterEnd).pointerInput(items, rowPx, last) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                if (origin == -1 && index <= last) {
                                    origin = index
                                    target = index
                                    offset = 0f
                                    currentDragging(true)
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                }
                            },
                            onDragCancel = { if (origin == index) release(true) },
                            onDragEnd = { if (origin == index) release(false) },
                        ) { change, delta ->
                            if (origin == index && !settling) {
                                change.consume()
                                offset = (offset + delta.y).coerceIn(-index * rowPx, (last - index) * rowPx)
                                val next = (index + offset / rowPx).roundToInt().coerceIn(0, last)
                                if (next != target) {
                                    target = next
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            }
                        }
                    }
                    row(item, lifted, handle)
                }
            }
        }
    }
}

/** 三横线拖动柄。 */
@Composable
fun DragHandle(tint: androidx.compose.ui.graphics.Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .width(18.dp)
                    .height(2.dp)
                    .background(tint, CircleShape),
            )
        }
    }
}


/**
 * 字符串列表编辑器：拖动排序 + 删除 + 底部添加按钮。
 * [undeletable] 中的条目不显示删除按钮，且排序时会被固定在列表末尾。
 */
@Composable
fun StringListEditor(
    items: List<String>,
    onItemsChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    onDraggingChange: (Boolean) -> Unit = {},
    undeletable: Set<String> = emptySet(),
    addTitle: String = "添加选项",
    addHint: String = "内容",
    defaults: List<String>? = null,
) {
    var showAdd by remember { mutableStateOf(false) }
    val addState = rememberTextFieldState("")

    fun commitOrder(reordered: List<String>) {
        val locked = reordered.filter { it in undeletable }
        val rest = reordered.filter { it !in undeletable }
        onItemsChange(rest + locked)
    }

    Column(modifier = modifier) {
        Card(modifier = Modifier.fillMaxWidth()) {
            ReorderableColumn(
                items = items,
                onReorder = ::commitOrder,
                locked = undeletable,
                onDraggingChange = onDraggingChange,
            ) { item, isDragging, handle ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isDragging) MiuixTheme.colorScheme.surfaceVariant
                            else MiuixTheme.colorScheme.surfaceContainer
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = com.cyz.scialmanac.rememberReading(item),
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (item !in undeletable) {
                        Icon(
                            imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                            contentDescription = "删除",
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier
                                .size(24.dp)
                                .padding(3.dp)
                                .clickable {
                                    val list = items.toMutableList()
                                    val at = list.indexOf(item)
                                    if (at >= 0) {
                                        list.removeAt(at)
                                        onItemsChange(list)
                                    }
                                },
                        )
                        Spacer(Modifier.width(10.dp))
                }
                if (item !in undeletable) Box(
                        modifier = handle
                            .height(44.dp)
                            .width(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        DragHandle(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (defaults != null) {
            PairedButtons(
                left = "添加", right = "恢复默认", highlightRight = false,
                onLeft = { showAdd = true },
                onRight = { onItemsChange(defaults) },
            )
        } else {
            TextButton(text = "添加", onClick = { showAdd = true },
                colors = ButtonDefaults.textButtonColorsPrimary(), modifier = Modifier.fillMaxWidth())
        }
    }

    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = addTitle,
        show = showAdd,
        onDismissRequest = {
            addState.edit { replace(0, length, "") }
            showAdd = false
        },
    ) {
        Column {
            GlassTextField(
                state = addState,
                modifier = Modifier.fillMaxWidth(),
                label = addHint,
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                text = "添加",
                onClick = {
                    val text = addState.text.toString().trim()
                    if (text.isNotEmpty() && text !in items) onItemsChange(items + text)
                    addState.edit { replace(0, length, "") }
                    showAdd = false
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = addState.text.isNotBlank() && addState.text.toString().trim() !in items,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}


/**
 * 热梗库编辑器：每条热梗一行（梗 + 用法/由来副标题），支持拖动排序、删除、添加。
 * [onMemesChange] 在拖动松手、增删时触发。
 */
@Composable
fun MemeListEditor(
    memes: List<Meme>,
    onMemesChange: (List<Meme>) -> Unit,
    modifier: Modifier = Modifier,
    onDraggingChange: (Boolean) -> Unit = {},
    defaults: List<Meme>? = null,
) {
    var showAdd by remember { mutableStateOf(false) }
    val textState = rememberTextFieldState("")
    val usageState = rememberTextFieldState("")

    Column(modifier = modifier) {
        Card(modifier = Modifier.fillMaxWidth()) {
            ReorderableColumn(
                items = memes.map { it.text },
                onReorder = { orderedTexts ->
                    val byText = memes.associateBy { it.text }
                    onMemesChange(orderedTexts.mapNotNull { byText[it] })
                },
                rowHeight = 60.dp,
                onDraggingChange = onDraggingChange,
            ) { text, isDragging, handle ->
                val meme = memes.firstOrNull { it.text == text }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            if (isDragging) MiuixTheme.colorScheme.surfaceVariant
                            else MiuixTheme.colorScheme.surfaceContainer
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = com.cyz.scialmanac.rememberReading(text),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!meme?.usage.isNullOrBlank()) {
                            Text(
                                text = com.cyz.scialmanac.rememberReading(meme.usage),
                                fontSize = 11.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = MiuixIcons.Symbol.Delete.toImageVector(),
                        contentDescription = "删除",
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier
                            .size(24.dp)
                            .padding(3.dp)
                            .clickable { onMemesChange(memes.filterNot { it.text == text }) },
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        modifier = handle
                            .height(44.dp)
                            .width(44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        DragHandle(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f))
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (defaults != null) {
            PairedButtons(
                left = "添加", right = "恢复默认", highlightRight = false,
                onLeft = { showAdd = true },
                onRight = { onMemesChange(defaults) },
            )
        } else {
            TextButton(text = "添加", onClick = { showAdd = true },
                colors = ButtonDefaults.textButtonColorsPrimary(), modifier = Modifier.fillMaxWidth())
        }
    }

    GlassDialog(
        backdrop = LocalPageBackdrop.current,
        title = "添加热梗",
        show = showAdd,
        onDismissRequest = {
            textState.edit { replace(0, length, "") }
            usageState.edit { replace(0, length, "") }
            showAdd = false
        },
    ) {
        Column {
            GlassTextField(
                state = textState,
                modifier = Modifier.fillMaxWidth(),
                label = "热梗",
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(10.dp))
            GlassTextField(
                state = usageState,
                modifier = Modifier.fillMaxWidth(),
                label = "用法或由来（可选）",
                lineLimits = TextFieldLineLimits.SingleLine,
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                text = "添加",
                onClick = {
                    val text = textState.text.toString().trim()
                    if (text.isNotEmpty() && memes.none { it.text == text }) {
                        onMemesChange(memes + Meme(text, usageState.text.toString().trim()))
                    }
                    textState.edit { replace(0, length, "") }
                    usageState.edit { replace(0, length, "") }
                    showAdd = false
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = textState.text.isNotBlank() && memes.none { it.text == textState.text.toString().trim() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
