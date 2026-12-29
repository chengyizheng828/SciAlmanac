package com.cyz.scialmanac

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import top.yukonga.miuix.kmp.basic.TextButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import org.commonmark.ext.gfm.strikethrough.Strikethrough
import org.commonmark.ext.gfm.strikethrough.StrikethroughExtension
import org.commonmark.ext.gfm.tables.TableBody
import org.commonmark.ext.gfm.tables.TableCell
import org.commonmark.ext.gfm.tables.TableRow
import org.commonmark.ext.gfm.tables.TablesExtension
import org.commonmark.node.*
import org.commonmark.parser.Parser
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val parser = Parser.builder().extensions(
    listOf(StrikethroughExtension.create(), TablesExtension.create())
).build()

// CommonMark treats punctuation before a closing delimiter next to a Han character
// as an opening delimiter. Recover these pairs only in unformatted text nodes.
private val adjacentBold = Regex("""\*\*([^*\n]+?)\*\*""")

// Never fetch remote resources or execute HTML when displaying AI output.
internal fun reading(source: String, accent: Color = Color.Unspecified): AnnotatedString = buildAnnotatedString {
    val code = SpanStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp)
    fun render(node: Node, depth: Int) {
        if (depth > 96) return
        val style = when (node) {
            is StrongEmphasis -> SpanStyle(fontWeight = FontWeight.Bold)
            is Heading -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = if (node.level <= 2) 19.sp else 17.sp)
            is Emphasis -> SpanStyle(fontStyle = FontStyle.Italic)
            is Strikethrough -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            is Link -> SpanStyle(color = accent, textDecoration = TextDecoration.Underline)
            is Code, is FencedCodeBlock, is IndentedCodeBlock -> code
            is BlockQuote -> SpanStyle(color = accent)
            is TableCell -> if (node.isHeader) SpanStyle(fontWeight = FontWeight.Bold) else null
            else -> null
        }
        if (style != null) pushStyle(style)
        when (node) {
            is Text -> {
                val value = node.literal
                var cursor = 0
                for (match in adjacentBold.findAll(value)) {
                    append(value.substring(cursor, match.range.first))
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    append(match.groupValues[1])
                    pop()
                    cursor = match.range.last + 1
                }
                append(value.substring(cursor))
            }
            is TableCell -> if (node.firstChild == null) append("—")
            is Code -> append(node.literal)
            is HardLineBreak, is SoftLineBreak -> append("\n")
            is FencedCodeBlock -> append(node.literal.trimEnd())
            is IndentedCodeBlock -> append(node.literal.trimEnd())
            is BlockQuote -> append("▎ ")
            is ThematicBreak -> append("────")
            is HtmlInline -> if (node.literal.startsWith("<br", true)) append("\n")
        }
        var child = node.firstChild
        var ordinal = (node as? OrderedList)?.markerStartNumber ?: 1
        while (child != null) {
            if (child.previous != null) {
                when {
                    child is TableCell -> append("   ·   ")
                    // GFM rows and sections are CustomNodes, so Block spacing skips them.
                    child is TableBody || child is TableRow -> append("\n")
                    child is Block && node is Document -> append("\n\n")
                    child is Block -> append("\n")
                }
            }
            if (child is ListItem) append(if (node is OrderedList) (ordinal++).toString() + ".  " else "•  ")
            render(child, depth + 1)
            child = child.next
        }
        if (style != null) pop()
    }
    render(parser.parse(source), 0)
}

internal fun operation(raw: String, prefix: String) =
    reading(raw).text.trim().removePrefix("•").trim().removePrefix(prefix).trimStart(' ', '：', ':', '　')

@Composable
internal fun rememberReading(source: String): AnnotatedString {
    val accent = MiuixTheme.colorScheme.primary
    return remember(source, accent) { reading(source, accent) }
}

@Composable
internal fun ReadingText(source: String, terms: List<String> = emptyList()) {
    val rich = rememberReading(source)
    val highlight = MiuixTheme.colorScheme.primary.copy(alpha = 0.20f)
    val preview = remember(rich, terms) { searchPreview(rich, terms) }
    var expanded by remember(source, terms) { mutableStateOf(false) }
    val visible = if (expanded) rich else preview
    val marked = remember(visible, terms, highlight) {
        if (terms.isEmpty()) rich else buildAnnotatedString {
            append(visible)
            val style = SpanStyle(background = highlight, fontWeight = FontWeight.SemiBold)
            for (term in terms.filter { it.isNotEmpty() }) {
                var start = visible.text.indexOf(term, ignoreCase = true)
                while (start >= 0) {
                    addStyle(style, start, start + term.length)
                    start = visible.text.indexOf(term, start + term.length, ignoreCase = true)
                }
            }
        }
    }
    MiuixText(marked, fontSize = 15.sp, lineHeight = 24.sp)
    if (preview !== rich) {
        TextButton(text = if (expanded) "收起" else "展开全文", onClick = { expanded = !expanded })
    }
}

internal fun searchPreview(rich: AnnotatedString, terms: List<String>): AnnotatedString {
    if (terms.isEmpty() || rich.length <= 160) return rich
    val text = rich.text
    val (hit, length) = terms.asSequence().filter { it.isNotBlank() }
        .map { text.indexOf(it, ignoreCase = true) to it.length }
        .filter { it.first >= 0 }
        .minWithOrNull(compareBy<Pair<Int, Int>> { it.first }.thenByDescending { it.second })
        ?: return rich
    val size = (length + 80).coerceAtLeast(120).coerceAtMost(text.length)
    var start = (hit - 40).coerceIn(0, text.length - size)
    var end = start + size
    if (start > 0 && text[start].isLowSurrogate()) start--
    if (end < text.length && text[end].isLowSurrogate()) end++
    if (start == 0 && end == text.length) return rich
    return buildAnnotatedString {
        if (start > 0) append("…")
        append(rich.subSequence(start, end))
        if (end < text.length) append("…")
    }
}
