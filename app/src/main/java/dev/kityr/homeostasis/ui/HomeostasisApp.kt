package dev.kityr.homeostasis.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.kityr.homeostasis.domain.format.EM_DASH
import dev.kityr.homeostasis.ui.components.FastMeter
import dev.kityr.homeostasis.ui.components.PathChart
import dev.kityr.homeostasis.ui.components.SegmentedMeter
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.ui.components.TuiCard
import dev.kityr.homeostasis.ui.components.rememberTuiPress
import dev.kityr.homeostasis.ui.components.tuiPressable
import dev.kityr.homeostasis.ui.screens.HistoryScreen
import dev.kityr.homeostasis.ui.screens.OnboardingScreen
import dev.kityr.homeostasis.ui.screens.SettingsScreen
import dev.kityr.homeostasis.ui.screens.StatsScreen
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.ScreenKind
import dev.kityr.homeostasis.ui.state.SettingsPage
import dev.kityr.homeostasis.ui.state.UiState
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.ButtonStyle
import dev.kityr.homeostasis.ui.theme.ClockStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.FastBigStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.LabelStyle
import dev.kityr.homeostasis.ui.theme.MetricBigStyle
import dev.kityr.homeostasis.ui.theme.WordmarkStyle
import java.util.Locale

@Composable
fun HomeostasisApp(mainState: MainState) {
    val state by mainState.state.collectAsStateWithLifecycle()
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) mainState.tick()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(
        enabled = state.datePicker != null || state.sheet != null ||
            state.screen != ScreenKind.DASHBOARD,
    ) {
        when {
            state.datePicker != null -> mainState.datePickerCancel()
            state.sheet != null -> mainState.closeSheet()
            state.screen == ScreenKind.ONBOARDING -> mainState.onboardingSecondary()
            state.screen == ScreenKind.SETTINGS &&
                state.settingsPage != SettingsPage.INDEX -> mainState.settingsBack()
            else -> mainState.openScreen(ScreenKind.DASHBOARD)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HomeostasisColors.background)
            .imePadding()
            .testTag("app-root"),
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.screen) {
                    ScreenKind.DASHBOARD -> DashboardScreen(state, mainState)
                    ScreenKind.HISTORY -> HistoryScreen(state, mainState)
                    ScreenKind.STATS -> StatsScreen(state)
                    ScreenKind.SETTINGS -> SettingsScreen(state, mainState)
                    ScreenKind.ONBOARDING -> OnboardingScreen(state, mainState)
                }
            }
            if (state.sheet == null && state.datePicker == null && !imeVisible &&
                state.screen != ScreenKind.ONBOARDING
            ) {
                BottomNav(state.screen, onSelect = mainState::openScreen)
            }
        }
        SheetOverlay(
            state.sheet,
            imeVisible,
            mainState,
            state.aiBusy,
            state.settings.features.calories,
        )
        DatePickerOverlay(state.datePicker, mainState)
    }
}

@Composable
private fun DashboardScreen(state: UiState, mainState: MainState) {
    val fastView = state.fastView
    val calories = state.caloriesView
    val weight = state.weightView
    val features = state.settings.features
    val scroll = rememberScrollState()
    val hasChart = weight?.chart?.band?.isNotEmpty() == true ||
        weight?.chart?.trend?.isNotEmpty() == true
    val reveal by animateFloatAsState(
        targetValue = if (hasChart) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "chartReveal",
    )
    val showFasting = features.fasting && fastView != null
    val showCalories = features.calories && calories != null
    val showWeight = features.weighing && weight != null


    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(
                    start = HomeostasisDimens.pagePad,
                    end = HomeostasisDimens.pagePad,
                    top = HomeostasisDimens.topPad,
                    bottom = HomeostasisDimens.bottomPad,
                ),
            verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("homeostasis", style = WordmarkStyle, color = HomeostasisColors.bright)
                Text(state.clock, style = ClockStyle, color = HomeostasisColors.muted)
            }

            if (features.fasting) fastView?.let { view ->
                TuiCard(label = "FASTING", trailing = view.trailing) {
                    Text(view.elapsed, style = FastBigStyle, color = HomeostasisColors.bright)
                    FastMeter(
                        progress = view.progress.toFloat(),
                        modifier = Modifier.testTag("fast-meter"),
                    )
                    Text(view.status, style = BodyStyle, color = HomeostasisColors.text)
                    Text(view.window, style = DetailStyle, color = HomeostasisColors.muted)
                }
            }

            if (features.calories) calories?.let { view ->
                TuiCard(label = "CALORIES", trailing = view.trailing) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            view.todayIntake,
                            style = MetricBigStyle,
                            color = HomeostasisColors.bright,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "/ ${view.todayBudget} kcal today",
                            style = DetailStyle,
                            color = HomeostasisColors.muted,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    SegmentedMeter(progress = view.todayProgress.toFloat())
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("weekly tracker", style = DetailStyle, color = HomeostasisColors.muted)
                        Text(view.weekBalance, style = BodyStyle, color = HomeostasisColors.text)
                    }
                    SegmentedMeter(progress = view.weekProgress.toFloat())
                    Text(view.weekDetail, style = DetailStyle, color = HomeostasisColors.muted)
                    TuiButton(
                        label = "+ log meal",
                        primary = true,
                        onClick = mainState::openLogMeal,
                        testTag = "log-meal",
                    )
                }
            }

            if (features.weighing) weight?.let { view ->
                TuiCard(label = "WEIGHT", trailing = view.trailing) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                view.current,
                                style = MetricBigStyle,
                                color = HomeostasisColors.bright,
                            )
                            if (view.current != EM_DASH) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    view.trailing.lowercase(Locale.ROOT),
                                    style = DetailStyle,
                                    color = HomeostasisColors.muted,
                                    modifier = Modifier.padding(bottom = 4.dp),
                                )
                            }
                        }
                        Text(
                            view.goal,
                            style = BodyStyle,
                            color = HomeostasisColors.text,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    PathChart(
                        trend = view.chart.trend,
                        band = view.chart.band,
                        goal = view.chart.goal,
                        reveal = reveal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(5f)
                            .testTag("weight-chart"),
                    )
                    Text(view.detail, style = DetailStyle, color = HomeostasisColors.muted)
                    TuiButton(
                        label = "+ log weigh-in",
                        primary = false,
                        onClick = mainState::openLogWeighIn,
                        testTag = "log-weigh-in",
                    )
                }
            }

            if (!showFasting && !showCalories && !showWeight) {
                Text(
                    "no features enabled",
                    style = BodyStyle,
                    color = HomeostasisColors.muted,
                    modifier = Modifier.testTag("dashboard-empty"),
                )
            }
        }
    }
}

@Composable
private fun BottomNav(selected: ScreenKind, onSelect: (ScreenKind) -> Unit) {
    val tabs = listOf(
        ScreenKind.DASHBOARD to "home",
        ScreenKind.HISTORY to "history",
        ScreenKind.STATS to "stats",
        ScreenKind.SETTINGS to "settings",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomeostasisColors.surface)
            .drawBehind {
                drawLine(
                    color = HomeostasisColors.border,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = HomeostasisDimens.borderWidth.toPx(),
                )
            }
            .navigationBarsPadding()
            .height(HomeostasisDimens.navHeight),
    ) {
        tabs.forEachIndexed { index, (screen, label) ->
            BottomNavItem(
                active = screen == selected,
                label = label,
                index = index,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(screen) },
            )
        }
    }
}

@Composable
private fun BottomNavItem(
    active: Boolean,
    label: String,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val press = rememberTuiPress()
    val normalBackground = if (active) HomeostasisColors.bright else Color.Transparent
    val normalForeground = if (active) HomeostasisColors.background else HomeostasisColors.text
    val background = if (press.pressed) normalForeground else normalBackground
    val foreground = if (press.pressed) normalBackground else normalForeground
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(background)
            .drawBehind {
                if (index > 0) {
                    drawLine(
                        color = if (active) HomeostasisColors.bright
                        else HomeostasisColors.border,
                        start = Offset(0f, 0f),
                        end = Offset(0f, size.height),
                        strokeWidth = HomeostasisDimens.borderWidth.toPx(),
                    )
                }
                if (active) {
                    drawLine(
                        color = if (press.pressed) HomeostasisColors.bright
                        else HomeostasisColors.background,
                        start = Offset(8.dp.toPx(), 4.dp.toPx()),
                        end = Offset(size.width - 8.dp.toPx(), 4.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                    )
                }
            }
            .tuiPressable(press, role = null, onClick = onClick)
            .testTag("nav-$label"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = if (active) ButtonStyle else DetailStyle,
            color = foreground,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
