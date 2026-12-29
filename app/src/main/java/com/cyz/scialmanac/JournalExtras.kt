package com.cyz.scialmanac

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.cyz.scialmanac.data.*
import com.cyz.scialmanac.model.LuckLevel
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.util.LocalPageBackdrop
import kotlinx.coroutines.*
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.TextStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

private suspend fun share(context: Context, render: () -> Bitmap) {
    try {
        val uri = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "cards").apply { mkdirs() }
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - 86400000 }
                ?.forEach { it.delete() }
            val file = File.createTempFile("almanac", ".png", dir)
            val image = render()
            try {
                file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            } finally {
                image.recycle()
            }
            FileProvider.getUriForFile(context, context.packageName + ".shares", file)
        }
        val intent = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "分享图片"))
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Toast.makeText(context, "图片分享失败", Toast.LENGTH_SHORT).show()
    }
}

private fun luckyDetails(date: String): String {
    val random = Random(date.hashCode())
    val item = listOf("蓝色记号笔", "新笔记本", "干净的样品瓶", "白色标签纸", "黑色签字笔", "方格纸").random(random)
    val color = listOf("硅胶白", "海盐蓝", "薄荷绿", "琥珀橙", "丁香紫").random(random)
    val ally = listOf("隔壁组的师姐", "仪器管理员", "刚开完组会的同门", "认真记笔记的自己").random(random)
    val rival = listOf("未命名文件", "没墨的记号笔", "过期的预约", "忘存的表格").random(random)
    return "幸运物  $item  ·  $color  ·  ${random.nextInt(1, 100)}\n贵人  $ally\n克星  $rival"
}

@Composable
internal fun DailyShareButton(f: FortuneEntity) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    GlassIconButton(
        onClick = { scope.launch { share(context) { dailyShareCard(f, luckyDetails(f.date)) } } },
    ) {
        Icon(MiuixIcons.Symbol.Share.toImageVector(), contentDescription = "分享今日黄历")
    }
    Spacer(Modifier.width(6.dp))
}

@Composable
fun DailyExtras(f: FortuneEntity, app: AppState) {
    val lucky = remember(f.date) { luckyDetails(f.date) }
    var rating by remember(f.date, app.importVersion) { mutableIntStateOf(app.settings.rating(f.date)) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp)) {
            lucky.lines().forEach { field ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(field.substringBefore("  "), modifier = Modifier.width(76.dp), fontSize = 16.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text(field.substringAfter("  "), fontSize = 17.sp, lineHeight = 24.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("实验还愿", fontSize = 14.sp, modifier = Modifier.weight(1.5f))
                listOf("很准", "还行", "不准").forEachIndexed { i, label ->
                    TextButton(
                        text = label, modifier = Modifier.weight(1f),
                        minWidth = 0.dp, minHeight = 30.dp,
                        insideMargin = PaddingValues(horizontal = 2.dp, vertical = 3.dp),
                        textStyle = TextStyle(fontSize = 13.sp),
                        colors = if (rating == i) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                        onClick = {
                            rating = if (rating == i) -1 else i
                            app.settings.rate(f.date, rating)
                            app.fortuneVersion++
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun Review(app: AppState, year: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var month by remember(year, app.today.monthValue) { mutableIntStateOf(if (year == app.today.year) app.today.monthValue else 1) }
    var annual by remember { mutableStateOf(false) }
    var fortunes by remember(year) { mutableStateOf(emptyMap<String, FortuneEntity>()) }
    var diaries by remember(year) { mutableStateOf(emptyList<DiaryEntity>()) }
    LaunchedEffect(open, year, app.fortuneVersion) {
        if (!open) return@LaunchedEffect
        val db = DatabaseHolder.get(context)
        val start = LocalDate.of(year, 1, 1).toString()
        val end = LocalDate.of(year, 12, 31).toString()
        fortunes = db.fortuneDao().getBetween(start, end).associateBy { it.date }
        diaries = db.diaryDao().getBetween(start, end)
    }
    TextButton(text = "回顾", onClick = { open = true })
    val prefix = if (annual) year.toString() else YearMonth.of(year, month).toString()
    val heading = if (annual) "${year} 年科研年报" else "${year} 年 ${month} 月科研月报"
    val report = remember(prefix, fortunes, diaries, app.fortuneVersion) {
        val days = fortunes.keys.filter { it.startsWith(prefix) }
        val entries = diaries.filter { it.date.startsWith(prefix) }
        val tags = entries.groupingBy { it.tag }.eachCount().entries.sortedByDescending { it.value }
        val votes = days.map { app.settings.rating(it) }.filter { it in 0..2 }
        ReviewStats(days.size, entries.size, votes.size,
            if (votes.isEmpty()) null else votes.count { it < 2 } * 100 / votes.size,
            tags.take(4).map { it.key to it.value })
    }
    GlassDialog(show = open, onDismissRequest = { open = false }, title = heading, backdrop = LocalPageBackdrop.current) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(text = "上月", enabled = !annual && month > 1, onClick = { month-- }, modifier = Modifier.weight(1f))
                TextButton(text = if (annual) "月报" else "年报", onClick = { annual = !annual }, modifier = Modifier.weight(1f))
                TextButton(text = "下月", enabled = !annual && month < 12, onClick = { month++ }, modifier = Modifier.weight(1f))
            }
            Text(report.summary(), lineHeight = 24.sp)
            if (annual) {
                Text("年度运势  ·  每行一个月", fontSize = 13.sp)
                val empty = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                for (m in 1..12) {
                    val ym = YearMonth.of(year, m)
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (day in 1..31) {
                            val color = if (day > ym.lengthOfMonth()) Color.Transparent else {
                                fortunes[ym.atDay(day).toString()]?.let { LuckLevel.from(it.luckLevel).color } ?: empty
                            }
                            Box(Modifier.weight(1f).height(8.dp).background(color))
                        }
                    }
                }
                Text("绿吉  ·  橙平  ·  红凶  ·  灰色无记录", fontSize = 12.sp)
            }
            TextButton(text = "分享图片", modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val snapshot = fortunes
                    val period = if (annual) null else month
                    scope.launch { share(context) { reviewShareCard(year, period, report, snapshot) } }
                },
            )
        }
    }
}
