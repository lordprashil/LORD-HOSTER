package com.lord.hoster.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lord.hoster.data.FolderState
import com.lord.hoster.data.HosterStore
import com.lord.hoster.server.ServerStatus
import com.lord.hoster.service.HostService
import com.lord.hoster.stats.rememberSystemStats
import com.lord.hoster.ui.components.GlassButton
import com.lord.hoster.ui.components.GlassCard
import com.lord.hoster.ui.components.InfoRow
import com.lord.hoster.ui.theme.Obsidian
import com.lord.hoster.util.copyToClipboard
import com.lord.hoster.util.lanAddress
import com.lord.hoster.util.openInBrowser

/**
 * HOME is server control only.
 * Portrait: one column with the server controls.
 * Landscape: server controls on the left (25% of width), system statistics on the right (75%).
 * Full statistics live on the STATS destination.
 */
@Composable
fun HomeScreen(store: HosterStore, landscape: Boolean, modifier: Modifier = Modifier) {
    if (landscape) {
        HomeLandscape(store, modifier)
    } else {
        HomePortrait(store, modifier)
    }
}

@Composable
private fun HomePortrait(store: HosterStore, modifier: Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ServerControls(store)
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun HomeLandscape(store: HosterStore, modifier: Modifier) {
    val stats by rememberSystemStats(store.refreshSeconds * 1000L)
    Row(modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(end = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ServerControls(store)
            Spacer(Modifier.height(96.dp))
        }
        Column(
            Modifier
                .weight(3f)
                .verticalScroll(rememberScrollState())
                .padding(start = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatsCards(stats, split = true)
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
private fun ServerControls(store: HosterStore) {
    val context = LocalContext.current
    val status by store.status.collectAsStateWithLifecycle()
    val running = status is ServerStatus.Running
    val folderState = store.folderState
    val folderReady = folderState == FolderState.READY
    val localUrl = "http://localhost:${store.port}/"
    val lanUrl = remember(running, store.port) { lanAddress()?.let { "http://$it:${store.port}/" } }
    val notificationsOn = remember(status) {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    GlassCard(title = "Server") {
        val (statusText, statusColor) = when (val s = status) {
            is ServerStatus.Running -> "Running on port ${s.port}" to Obsidian.Success
            is ServerStatus.Failed -> s.message to Obsidian.Danger
            ServerStatus.Stopped -> "Stopped" to Obsidian.TextMuted
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(statusColor, CircleShape))
            Spacer(Modifier.size(8.dp))
            Text(statusText, color = statusColor, fontSize = 14.sp)
        }

        InfoRow("Folder", store.folderName.ifBlank { "Not selected" })
        when (folderState) {
            FolderState.NONE -> Text(
                "Select a website folder in FILES before starting the server.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
            FolderState.LOST -> Text(
                "HOSTER can no longer read this folder. It may have been moved, deleted, or its access revoked. Choose it again in FILES.",
                color = Obsidian.Danger,
                fontSize = 12.sp,
            )
            FolderState.READY -> Unit
        }

        InfoRow("Port", store.port.toString())
        InfoRow("Localhost", localUrl)
        if (running && lanUrl != null) {
            InfoRow("Network", lanUrl)
        }
        if (!notificationsOn) {
            Text(
                "Notifications are off for HOSTER. The server can still run, but Android is more likely to stop it in the background.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                text = "START SERVER",
                onClick = { HostService.start(context, store.port) },
                enabled = !running && folderReady,
                primary = true,
                modifier = Modifier.weight(1f),
            )
            GlassButton(
                text = "STOP SERVER",
                onClick = { HostService.stop(context) },
                enabled = running,
                modifier = Modifier.weight(1f),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(
                text = "COPY ADDRESS",
                onClick = { copyToClipboard(context, "HOSTER address", localUrl) },
                modifier = Modifier.weight(1f),
            )
            GlassButton(
                text = "OPEN IN BROWSER",
                onClick = { openInBrowser(context, localUrl) },
                enabled = running,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
