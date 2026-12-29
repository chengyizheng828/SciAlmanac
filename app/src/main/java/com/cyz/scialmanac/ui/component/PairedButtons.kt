package com.cyz.scialmanac.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton

internal fun fitsButtonPair(width: Float, widestLabel: Float, horizontalPadding: Float): Boolean =
    width >= 10f + 2 * (widestLabel + 2 * horizontalPadding + 1f)

@Composable
internal fun PairedButtons(
    left: String,
    right: String,
    onLeft: () -> Unit,
    onRight: () -> Unit,
    leftEnabled: Boolean = true,
    rightEnabled: Boolean = true,
    highlightRight: Boolean = true,
    destructiveLeft: Boolean = false,
    compact: Boolean = false,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val style = TextStyle(fontSize = if (compact) 14.sp else 16.sp)
        val side = if (compact) 5.dp else 12.dp
        val padding = PaddingValues(horizontal = side, vertical = 8.dp)
        val measurer = rememberTextMeasurer()
        val widest = maxOf(measurer.measure(left, style).size.width, measurer.measure(right, style).size.width)
        val fits = fitsButtonPair(maxWidth.value, with(LocalDensity.current) { widest.toDp().value }, side.value)
        val first: @Composable (Modifier) -> Unit = { modifier ->
            TextButton(
                text = left, onClick = onLeft, enabled = leftEnabled, modifier = modifier,
                minWidth = 0.dp, minHeight = 48.dp, insideMargin = padding, textStyle = style,
                colors = if (destructiveLeft) ButtonDefaults.textButtonColors(
                    textColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.error,
                ) else ButtonDefaults.textButtonColors(),
            )
        }
        val second: @Composable (Modifier) -> Unit = { modifier ->
            TextButton(
                text = right, onClick = onRight, enabled = rightEnabled, modifier = modifier,
                minWidth = 0.dp, minHeight = 48.dp, insideMargin = padding, textStyle = style,
                colors = if (highlightRight) ButtonDefaults.textButtonColorsPrimary()
                    else ButtonDefaults.textButtonColors(),
            )
        }
        if (fits) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                first(Modifier.weight(1f))
                second(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        }
    }
}
