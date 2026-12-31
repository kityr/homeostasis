package dev.kityr.homeostasis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.kityr.homeostasis.ui.components.TuiButton
import dev.kityr.homeostasis.ui.components.TuiChip
import dev.kityr.homeostasis.ui.state.HISTORY_MAX_VISIBLE
import dev.kityr.homeostasis.ui.state.HistoryTab
import dev.kityr.homeostasis.domain.history.HistoryItem
import dev.kityr.homeostasis.ui.state.UiState
import dev.kityr.homeostasis.ui.state.MainState
import dev.kityr.homeostasis.ui.state.enabledHistoryTabs
import dev.kityr.homeostasis.ui.state.historyHasMore
import dev.kityr.homeostasis.ui.state.historyVisible
import dev.kityr.homeostasis.ui.theme.BodyStyle
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.WordmarkStyle

@Composable
fun HistoryScreen(state: UiState, mainState: MainState) {
    val scroll = rememberScrollState()
    val features = state.settings.features
    val tabs = enabledHistoryTabs(features)
    val activeTab = if (state.historyTab in tabs) state.historyTab else tabs.firstOrNull()
    val visible = activeTab?.let {
        historyVisible(state.history, it, state.historyDay)
    } ?: emptyList()
    val hasMore = activeTab?.let {
        historyHasMore(state.history, it, state.historyDay)
    } == true
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("screen-history"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = HomeostasisDimens.maxContentWidth)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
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
                Text("history", style = WordmarkStyle, color = HomeostasisColors.bright)

                if (tabs.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
                    ) {
                        if (features.calories) {
                            TuiButton(
                                label = "+ meal",
                                primary = false,
                                onClick = mainState::openAddMeal,
                                modifier = Modifier.weight(1f),
                                testTag = "history-add-meal",
                            )
                        }
                        if (features.weighing) {
                            TuiButton(
                                label = "+ weigh-in",
                                primary = false,
                                onClick = mainState::openAddWeight,
                                modifier = Modifier.weight(1f),
                                testTag = "history-add-weight",
                            )
                        }
                        if (features.fasting) {
                            TuiButton(
                                label = "+ add fast",
                                primary = false,
                                onClick = mainState::openAddFast,
                                modifier = Modifier.weight(1f),
                                testTag = "history-add-fast",
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tabs.forEach { tab ->
                            val selected = tab == activeTab
                            TuiChip(
                                label = historyTabLabel(tab),
                                selected = selected,
                                onClick = { mainState.setHistoryTab(tab) },
                                modifier = Modifier.weight(1f),
                                testTag = "history-tab-${historyTabLabel(tab)}",
                            )
                        }
                    }
                }

                if (tabs.isEmpty()) {
                    Text(
                        "no features enabled",
                        style = BodyStyle,
                        color = HomeostasisColors.muted,
                        modifier = Modifier.testTag("history-empty"),
                    )
                } else if (visible.isEmpty()) {
                    Text(
                        if (state.historyDay != null) "no entries on this day" else "no entries yet",
                        style = BodyStyle,
                        color = HomeostasisColors.muted,
                        modifier = Modifier.testTag("history-empty"),
                    )
                } else {
                    visible.forEachIndexed { index, item ->
                        HistoryRow(item, index, mainState)
                    }
                }

                if (hasMore) {
                    Text(
                        "showing latest $HISTORY_MAX_VISIBLE entries",
                        style = DetailStyle,
                        color = HomeostasisColors.muted,
                        modifier = Modifier.testTag("history-more"),
                    )
                }
            }
            if (tabs.isNotEmpty()) {
                HistoryDayBar(state, mainState)
            }
        }
    }
}

@Composable
private fun HistoryDayBar(state: UiState, mainState: MainState) {
    val dayLabel = state.historyDay?.format() ?: "all days"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomeostasisColors.background)
            .drawBehind {
                drawLine(
                    color = HomeostasisColors.border,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = HomeostasisDimens.borderWidth.toPx(),
                )
            }
            .padding(
                start = HomeostasisDimens.pagePad,
                end = HomeostasisDimens.pagePad,
                top = 10.dp,
                bottom = 10.dp,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(HomeostasisDimens.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TuiButton(
                label = "<",
                primary = false,
                onClick = { mainState.historyStepDay(-1) },
                modifier = Modifier.weight(1f),
                testTag = "history-day-prev",
            )
            TuiButton(
                label = dayLabel,
                primary = false,
                onClick = mainState::openHistoryDatePicker,
                modifier = Modifier.weight(2f),
                testTag = "history-day-center",
            )
            TuiButton(
                label = ">",
                primary = false,
                onClick = { mainState.historyStepDay(1) },
                modifier = Modifier.weight(1f),
                testTag = "history-day-next",
            )
        }
    }
}

private fun historyTabLabel(tab: HistoryTab): String = when (tab) {
    HistoryTab.MEALS -> "meals"
    HistoryTab.WEIGHTS -> "weights"
    HistoryTab.FASTS -> "fasts"
}

@Composable
private fun HistoryRow(
    item: HistoryItem,
    index: Int,
    mainState: MainState,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomeostasisColors.surface)
            .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
            .padding(12.dp)
            .testTag("history-item-$index"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(item.whenText, style = DetailStyle, color = HomeostasisColors.muted)
        Text(item.summary, style = BodyStyle, color = HomeostasisColors.text)
        if (item.recordId > 0) {
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TuiButton(
                    label = "edit",
                    primary = false,
                    onClick = { mainState.editHistoryItem(item) },
                    modifier = Modifier.weight(1f),
                    testTag = "history-edit-$index",
                )
                TuiButton(
                    label = "delete",
                    primary = false,
                    onClick = { mainState.deleteHistoryItem(item) },
                    modifier = Modifier.weight(1f),
                    testTag = "history-delete-$index",
                )
            }
        }
    }
}
