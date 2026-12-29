package com.lord.hoster.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lord.hoster.BuildConfig
import com.lord.hoster.data.HosterPrefs
import com.lord.hoster.data.HosterStore
import com.lord.hoster.ui.components.GlassButton
import com.lord.hoster.ui.components.GlassCard
import com.lord.hoster.ui.components.InfoRow
import com.lord.hoster.ui.theme.Obsidian

@Composable
fun SettingsScreen(store: HosterStore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var portText by rememberSaveable { mutableStateOf(store.port.toString()) }
    var portError by remember { mutableStateOf<String?>(null) }
    var portApplied by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassCard(title = "Server settings") {
            OutlinedTextField(
                value = portText,
                onValueChange = {
                    portText = it.filter { c -> c.isDigit() }.take(5)
                    portError = null
                    portApplied = false
                },
                label = { Text("Port (${HosterPrefs.MIN_PORT}–${HosterPrefs.MAX_PORT})") },
                singleLine = true,
                isError = portError != null,
                supportingText = {
                    val message = portError ?: if (portApplied) "Saved. Applies the next time the server starts." else null
                    if (message != null) Text(message, fontSize = 12.sp)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Obsidian.Primary,
                    unfocusedBorderColor = Color(0x33A855F7),
                    cursorColor = Obsidian.Primary,
                    focusedLabelColor = Obsidian.PrimaryLight,
                    unfocusedLabelColor = Obsidian.TextMuted,
                    focusedTextColor = Obsidian.TextPrimary,
                    unfocusedTextColor = Obsidian.TextPrimary,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            GlassButton(
                text = "APPLY PORT",
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val value = portText.toIntOrNull()
                    if (value != null && store.setPort(value)) {
                        portError = null
                        portApplied = true
                    } else {
                        portError = "Use a number from ${HosterPrefs.MIN_PORT} to ${HosterPrefs.MAX_PORT}."
                        portApplied = false
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Stop server when app is closed", color = Obsidian.TextPrimary, fontSize = 14.sp)
                    Text(
                        "Off keeps hosting in the background after you leave HOSTER.",
                        color = Obsidian.TextMuted,
                        fontSize = 12.sp,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = store.stopWhenAppClosed,
                    onCheckedChange = { store.setStopWhenAppClosed(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Obsidian.Violet,
                        uncheckedThumbColor = Obsidian.TextMuted,
                        uncheckedTrackColor = Color(0x33FFFFFF),
                    ),
                )
            }
        }

        GlassCard(title = "Appearance") {
            InfoRow("Theme", "Obsidian")
            InfoRow("Accent", "Purple")
            InfoRow("Surfaces", "Liquid Glass")
            Text(
                "This build ships with the Obsidian theme only.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
        }

        GlassCard(title = "Monitoring") {
            Text("Statistics refresh interval", color = Obsidian.TextPrimary, fontSize = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2, 5, 10).forEach { seconds ->
                    GlassButton(
                        text = "${seconds}s",
                        primary = store.refreshSeconds == seconds,
                        onClick = { store.setRefreshSeconds(seconds) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        GlassCard(title = "Help") {
            HelpBlock(
                "Select a folder",
                "Open FILES and tap CHOOSE FOLDER. Pick the folder that holds index.html and your assets. HOSTER reads it in place.",
            )
            HelpBlock(
                "Start the server",
                "Go to HOME and tap START SERVER. A notification stays visible while hosting is active.",
            )
            HelpBlock(
                "Open hosted websites",
                "With the server running, tap any .html file in FILES, or use OPEN IN BROWSER. Pages load from http://localhost:${store.port}/.",
            )
            HelpBlock(
                "Access from another device",
                "Connect the other device to the same Wi-Fi network. Open the Network address shown on HOME, using http:// and the port number. Allow HOSTER through any firewall the tablet uses.",
            )
            HelpBlock(
                "Troubleshooting",
                "If the port is busy, choose another one above. If pages show 503 or the folder warning appears, choose the folder again in FILES. If a page does not load, confirm the server is running and the URL includes the file path. On some tablets, battery optimization can still stop background apps: set HOSTER to Unrestricted or Not optimized in Android Settings > Apps.",
            )
        }

        GlassCard(title = "About") {
            InfoRow("App", "HOSTER")
            InfoRow("Version", BuildConfig.VERSION_NAME)
            Text(
                "A local static website host for Android. It serves a folder you choose over HTTP on your own network, with no uploads and no accounts.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
            Text(
                "Built on AndroidX and Jetpack Compose, which are released under the Apache License 2.0.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun HelpBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = Obsidian.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(body, color = Obsidian.TextMuted, fontSize = 13.sp)
    }
}
