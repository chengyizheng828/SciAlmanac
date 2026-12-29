package com.cyz.scialmanac

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.cyz.scialmanac.ui.AppState
import com.cyz.scialmanac.ui.component.bottombar.BottomBar
import com.cyz.scialmanac.ui.screen.calendar.CalendarScreen
import com.cyz.scialmanac.ui.screen.diary.DiaryScreen
import com.cyz.scialmanac.ui.screen.settings.SettingsScreen
import com.cyz.scialmanac.ui.screen.today.TodayScreen
import com.cyz.scialmanac.ui.theme.SciAlmanacTheme
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.glass.GlassDialog
import com.cyz.scialmanac.ui.util.LocalPageBackdrop

class MainActivity : ComponentActivity() {
    private var widgetOpen by androidx.compose.runtime.mutableIntStateOf(0)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("morning", false)) MorningReminder.dismiss(this)
        if (intent.action == "com.cyz.scialmanac.OPEN_TODAY") widgetOpen++
    }


    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setOnExitAnimationListener { screen ->
            screen.iconView.animate().scaleX(.9f).scaleY(.9f).setDuration(190L).start()
            screen.view.animate().alpha(0f).setDuration(190L).withEndAction { screen.remove() }.start()
        }
        if (savedInstanceState == null && intent.getBooleanExtra("morning", false)) MorningReminder.dismiss(this)
        MorningReminder.ensureScheduled(this)

        setContent {
            val darkTheme = isSystemInDarkTheme()
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { darkTheme },
                    navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { darkTheme },
                )
                window.isNavigationBarContrastEnforced = false
                onDispose { }
            }

            SciAlmanacTheme(darkTheme = darkTheme) {
                val appState = remember { AppState(this@MainActivity) }
                MainScreen(appState, widgetOpen)
            }
        }
    }
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun MainScreen(appState: AppState, widgetOpen: Int = 0) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Recheck when returning from the background and listen only while the UI is visible.
    androidx.lifecycle.compose.LifecycleStartEffect(appState) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
                appState.today = java.time.LocalDate.now()
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        context.registerReceiver(receiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED)
        appState.today = java.time.LocalDate.now()
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    LaunchedEffect(widgetOpen) {
        if (widgetOpen > 0) pagerState.scrollToPage(0)
    }
    var configuringAi by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState.settledPage) {
        if (pagerState.settledPage != 3) configuringAi = false
    }
    val selectedPage = pagerState.targetPage

    val enableBlur = appState.enableBlur
    val surfaceColor = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop(backgroundColor = surfaceColor)

    val bottomBar = @Composable {
        Box(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(listOf(surfaceColor.copy(alpha = 0f), surfaceColor.copy(alpha = 0.86f)))
            )
        ) {
            BottomBar(
                backdrop = backdrop,
                selectedPage = selectedPage,
                onSelected = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                floatingBlur = enableBlur,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    CompositionLocalProvider(LocalPageBackdrop provides backdrop.takeIf { enableBlur }) {
        Scaffold(bottomBar = bottomBar) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (enableBlur) Modifier.layerBackdrop(backdrop)
                            else Modifier
                        ),
                    beyondViewportPageCount = 3,
                    overscrollEffect = null,
                ) { page ->
                    when (page) {
                        0 -> TodayScreen(appState, innerPadding.calculateBottomPadding(),
                            active = pagerState.settledPage == 0,
                            onConfigureAi = {
                                configuringAi = true
                                scope.launch { pagerState.animateScrollToPage(3) }
                            })
                        1 -> CalendarScreen(appState, innerPadding.calculateBottomPadding())
                        2 -> DiaryScreen(appState, innerPadding.calculateBottomPadding(), active = pagerState.currentPage == 2)
                        3 -> SettingsScreen(appState, innerPadding.calculateBottomPadding(),
                            active = pagerState.currentPage == 3, configuringAi = configuringAi,
                            onReturnToday = { scope.launch { pagerState.animateScrollToPage(0) } })
                    }
                }
            }
        }

        // 全局错误弹窗：AI 接口报错等，居中提示 + 我知道了
        // 常驻挂载并用 show 控制，退出动画才能完整播放
        val errorMsg = appState.errorMessage
        var lastError by remember { mutableStateOf<String?>(null) }
        LaunchedEffect(errorMsg) { if (errorMsg != null) lastError = errorMsg }
        GlassDialog(
            backdrop = LocalPageBackdrop.current,
            title = "接口错误",
            show = errorMsg != null,
            onDismissRequest = { appState.errorMessage = null },
            onDismissFinished = { appState.errorMessage = null },
        ) {
            Column {
                Text(text = lastError ?: "", fontSize = 14.sp, lineHeight = 20.sp)
                Spacer(Modifier.height(12.dp))
                TextButton(
                    text = "我知道了",
                    onClick = { appState.errorMessage = null },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
