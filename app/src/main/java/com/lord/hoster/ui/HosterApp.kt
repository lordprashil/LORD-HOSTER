package com.lord.hoster.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lord.hoster.data.HosterStore
import com.lord.hoster.ui.components.FloatingDock
import com.lord.hoster.ui.components.HosterHeader
import com.lord.hoster.ui.components.LordFooter
import com.lord.hoster.ui.components.obsidianBackground
import com.lord.hoster.ui.screens.FilesScreen
import com.lord.hoster.ui.screens.HomeScreen
import com.lord.hoster.ui.screens.SettingsScreen
import com.lord.hoster.ui.screens.StatsScreen

enum class Destination(val label: String) {
    HOME("HOME"),
    FILES("FILES"),
    STATS("STATS"),
    SETTINGS("SETTINGS"),
}

@Composable
fun HosterApp(store: HosterStore) {
    var selected by rememberSaveable { mutableStateOf(0) }

    BoxWithConstraints(Modifier.fillMaxSize().obsidianBackground()) {
        val landscape = maxWidth > maxHeight

        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 16.dp),
        ) {
            HosterHeader(Modifier.padding(top = 6.dp, bottom = 10.dp))

            AnimatedContent(
                targetState = selected,
                modifier = Modifier.fillMaxWidth().weight(1f),
                transitionSpec = {
                    (fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 10 })
                        .togetherWith(fadeOut(tween(160)))
                },
                label = "destination",
            ) { index ->
                when (Destination.entries[index]) {
                    Destination.HOME -> HomeScreen(store, landscape = landscape, modifier = Modifier.fillMaxSize())
                    Destination.FILES -> FilesScreen(store, modifier = Modifier.fillMaxSize())
                    Destination.STATS -> StatsScreen(store, landscape = landscape, modifier = Modifier.fillMaxSize())
                    Destination.SETTINGS -> SettingsScreen(store, modifier = Modifier.fillMaxSize())
                }
            }
        }

        FloatingDock(
            labels = Destination.entries.map { it.label },
            selected = selected,
            onSelect = { selected = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        )

        // Footer sits just above the dock (dock top is about 72dp above the navigation bar).
        // It is an overlay, so screen layouts are unchanged. Screens already reserve 96dp at the bottom.
        LordFooter(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 76.dp),
        )
    }
}
