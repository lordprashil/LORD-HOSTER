package com.lord.hoster.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lord.hoster.data.FolderState
import com.lord.hoster.data.HosterStore
import com.lord.hoster.server.ServerStatus
import com.lord.hoster.service.HostService
import com.lord.hoster.ui.components.GlassButton
import com.lord.hoster.ui.components.glass
import com.lord.hoster.ui.theme.Obsidian
import com.lord.hoster.util.formatBytes
import com.lord.hoster.util.openInBrowser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Entry(val name: String, val isDir: Boolean, val size: Long)

private data class Listing(val found: Boolean, val items: List<Entry>)

@Composable
fun FilesScreen(store: HosterStore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status by store.status.collectAsStateWithLifecycle()
    val rootDoc = remember(store.rootUri) {
        store.rootUri?.let { DocumentFile.fromTreeUri(context, it) }
    }

    var pathText by rememberSaveable { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var notice by remember { mutableStateOf<String?>(null) }
    val segments = pathText.split('/').filter { it.isNotEmpty() }

    val listing by produceState<Listing?>(initialValue = null, rootDoc, pathText, refreshTick) {
        value = withContext(Dispatchers.IO) { listFolder(rootDoc, segments) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // The running server serves the old root, so stop it rather than serve the wrong folder.
            if (status is ServerStatus.Running) {
                HostService.stop(context)
                notice = "Folder changed, so the server was stopped. Start it again from HOME."
            } else {
                notice = null
            }
            store.selectFolder(uri)
            pathText = ""
        }
    }

    Column(modifier.fillMaxSize()) {
        if (store.folderState != FolderState.READY) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .glass()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (store.folderState == FolderState.NONE) {
                        "Choose the folder that contains your website. HOSTER reads it in place and never copies it."
                    } else {
                        "HOSTER can no longer read this folder. It may have been moved, deleted, or its access revoked. Choose it again to continue."
                    },
                    color = Obsidian.TextMuted,
                    fontSize = 13.sp,
                )
                GlassButton(
                    text = "CHOOSE FOLDER",
                    onClick = { picker.launch(null) },
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            Row(
                Modifier
                    .fillMaxWidth()
                    .glass()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "WEBSITE FOLDER",
                        color = Obsidian.PrimaryLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.5.sp,
                    )
                    Text(
                        store.folderName.ifBlank { "Selected folder" },
                        color = Obsidian.TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                GlassButton(text = "CHANGE", onClick = { picker.launch(null) })
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassButton(
                    text = "UP",
                    enabled = segments.isNotEmpty(),
                    onClick = { pathText = segments.dropLast(1).joinToString("/") },
                )
                Text(
                    text = "/" + segments.joinToString("/"),
                    color = Obsidian.TextMuted,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                GlassButton(text = "REFRESH", onClick = { refreshTick++ })
            }

            notice?.let {
                Text(
                    it,
                    color = Obsidian.PrimaryLight,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            val current = listing
            when {
                current == null -> Text("Loading…", color = Obsidian.TextMuted, modifier = Modifier.padding(top = 16.dp))
                !current.found -> Text(
                    "This folder no longer exists. Use UP to go back.",
                    color = Obsidian.TextMuted,
                    modifier = Modifier.padding(top = 16.dp),
                )
                current.items.isEmpty() -> Text(
                    "This folder is empty.",
                    color = Obsidian.TextMuted,
                    modifier = Modifier.padding(top = 16.dp),
                )
                else -> LazyColumn(
                    modifier = Modifier.weight(1f).padding(top = 10.dp),
                    contentPadding = PaddingValues(bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(current.items, key = { it.name }) { entry ->
                        EntryRow(entry) {
                            if (entry.isDir) {
                                notice = null
                                pathText = (segments + entry.name).joinToString("/")
                            } else if (badgeFor(entry.name, false) == "HTML") {
                                val port = (status as? ServerStatus.Running)?.port
                                if (port == null) {
                                    notice = "The server is stopped. Start it in HOME, then tap this page again."
                                } else {
                                    notice = null
                                    val path = (segments + entry.name).joinToString("/") { Uri.encode(it) }
                                    openInBrowser(context, "http://localhost:$port/$path")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, onClick: () -> Unit) {
    val badge = badgeFor(entry.name, entry.isDir)
    Row(
        Modifier
            .fillMaxWidth()
            .glass(16.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(52.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeColor(badge).copy(alpha = 0.18f))
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                badge,
                color = badgeColor(badge),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.name,
                color = Obsidian.TextPrimary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (entry.isDir) "Folder" else formatBytes(entry.size),
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
        }
    }
}

private fun badgeFor(name: String, isDir: Boolean): String {
    if (isDir) return "DIR"
    return when (name.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "HTML"
        "css" -> "CSS"
        "js", "mjs" -> "JS"
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif" -> "IMG"
        "woff", "woff2", "ttf", "otf" -> "FONT"
        "json" -> "JSON"
        else -> "FILE"
    }
}

private fun badgeColor(badge: String): Color = when (badge) {
    "HTML" -> Obsidian.Primary
    "CSS" -> Obsidian.PrimaryLight
    "JS" -> Obsidian.Warning
    "IMG" -> Obsidian.Success
    "DIR" -> Obsidian.Violet
    else -> Obsidian.TextMuted
}

private fun listFolder(root: DocumentFile?, segments: List<String>): Listing {
    var node: DocumentFile = root ?: return Listing(found = false, items = emptyList())
    for (segment in segments) {
        node = node.findFile(segment)?.takeIf { it.isDirectory } ?: return Listing(false, emptyList())
    }
    val items = try {
        node.listFiles()
            .filter { (it.name ?: "").isNotEmpty() && !(it.name ?: "").startsWith(".") }
            .map { Entry(it.name ?: "unnamed", it.isDirectory, it.length()) }
            .sortedWith(compareBy<Entry>({ !it.isDir }, { it.name.lowercase() }))
    } catch (_: SecurityException) {
        emptyList()
    }
    return Listing(found = true, items = items)
}
