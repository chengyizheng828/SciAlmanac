package com.cyz.scialmanac.ui.component.bottombar

import androidx.compose.foundation.layout.padding
import androidx.annotation.StringRes
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.Date
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cyz.scialmanac.R
import androidx.compose.foundation.layout.widthIn
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.blur.Backdrop

enum class BottomBarDestination(
    @get:StringRes val label: Int,
    val icon: ImageVector,
) {
    Today(R.string.nav_today, MiuixIcons.Symbol.Ai.toImageVector()),
    Calendar(R.string.nav_calendar, MiuixIcons.Symbol.Date.toImageVector()),
    Diary(R.string.nav_diary, MiuixIcons.Symbol.Book.toImageVector()),
    Settings(R.string.nav_settings, MiuixIcons.Symbol.AppSettings.toImageVector())
}

@Composable
fun BottomBar(
    backdrop: Backdrop,
    selectedPage: Int,
    onSelected: (Int) -> Unit,
    floatingBlur: Boolean,
    modifier: Modifier = Modifier,
) {
    val items = BottomBarDestination.entries.map { destination ->
        GlassNavigationItem(
            label = stringResource(destination.label),
            icon = destination.icon,
        )
    }
    GlassNavigationBar(
        items = items,
        selectedIndex = selectedPage,
        onSelect = onSelected,
        backdrop = backdrop.takeIf { floatingBlur },
        modifier = modifier.padding(horizontal = 24.dp).widthIn(max = 400.dp),
    )
}
