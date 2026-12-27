package dev.kityr.homeostasis.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import dev.kityr.homeostasis.ui.theme.DetailStyle
import dev.kityr.homeostasis.ui.theme.HomeostasisColors
import dev.kityr.homeostasis.ui.theme.HomeostasisDimens
import dev.kityr.homeostasis.ui.theme.LabelStyle
import dev.kityr.homeostasis.ui.theme.WordmarkStyle

enum class AppTab(val label: String) {
    HOME("home"),
    HISTORY("history"),
    STATS("stats"),
    SETTINGS("settings"),
}

@Composable
fun HomeostasisApp() {
    var tab by remember { mutableStateOf(AppTab.HOME) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HomeostasisColors.background)
            .statusBarsPadding()
            .imePadding(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            TabPlaceholder(tab)
        }
        BottomNav(tab, onSelect = { tab = it })
    }
}

@Composable
private fun TabPlaceholder(tab: AppTab) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = HomeostasisDimens.pagePad,
                vertical = HomeostasisDimens.topPad,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(modifier = Modifier.widthIn(max = HomeostasisDimens.maxContentWidth)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("HOMEOSTASIS", style = WordmarkStyle, color = HomeostasisColors.bright)
                Text("--:--", style = DetailStyle, color = HomeostasisColors.muted)
            }
            Spacer(Modifier.height(HomeostasisDimens.gap))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
                    .background(HomeostasisColors.surface)
                    .padding(HomeostasisDimens.cardPad)
                    .testTag("screen-${tab.label}"),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(HomeostasisDimens.cardGap)) {
                    Text(tab.label.uppercase(), style = LabelStyle, color = HomeostasisColors.muted)
                    Text(
                        "Compose scaffold ready",
                        style = DetailStyle,
                        color = HomeostasisColors.text,
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNav(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HomeostasisColors.surface)
            .border(HomeostasisDimens.borderWidth, HomeostasisColors.border)
            .navigationBarsPadding()
            .height(HomeostasisDimens.navHeight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTab.entries.forEach { tab ->
            val isSelected = tab == selected
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                    ) { onSelect(tab) }
                    .testTag("nav-${tab.label}"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = tab.label,
                    style = if (isSelected) LabelStyle else DetailStyle,
                    color = if (isSelected) HomeostasisColors.bright else HomeostasisColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
