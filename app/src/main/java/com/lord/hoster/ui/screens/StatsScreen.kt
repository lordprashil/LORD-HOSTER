package com.lord.hoster.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lord.hoster.data.HosterStore
import com.lord.hoster.stats.SystemStats
import com.lord.hoster.stats.rememberSystemStats
import com.lord.hoster.ui.components.GlassCard
import com.lord.hoster.ui.components.InfoRow
import com.lord.hoster.ui.components.UsageBar
import com.lord.hoster.ui.theme.Obsidian
import com.lord.hoster.util.formatBytes
import java.util.Locale

@Composable
fun StatsScreen(store: HosterStore, landscape: Boolean, modifier: Modifier = Modifier) {
    val stats by rememberSystemStats(store.refreshSeconds * 1000L)
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            "Refreshes every ${store.refreshSeconds} s",
            color = Obsidian.TextMuted,
            fontSize = 12.sp,
        )
        StatsCards(stats, split = landscape)
        Spacer(Modifier.height(96.dp))
    }
}

/** CPU, GPU, RAM and storage cards. Split into two columns in landscape. */
@Composable
fun StatsCards(stats: SystemStats?, split: Boolean) {
    if (split) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CpuCard(stats)
                GpuCard(stats)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RamCard(stats)
                StorageCard(stats)
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CpuCard(stats)
            GpuCard(stats)
            RamCard(stats)
            StorageCard(stats)
        }
    }
}

private fun percentText(value: Float): String = String.format(Locale.US, "%.1f%%", value)

@Composable
private fun CpuCard(stats: SystemStats?) {
    GlassCard(title = "CPU") {
        val usage = stats?.usage
        val info = stats?.cpu
        val systemPercent = usage?.systemPercent

        Text("SYSTEM-WIDE", color = Obsidian.TextMuted, fontSize = 11.sp, letterSpacing = 1.sp)
        val systemText = when {
            usage == null -> "—"
            !usage.systemAvailable -> "N/A"
            systemPercent == null -> "Measuring…"
            else -> percentText(systemPercent)
        }
        Text(systemText, color = Obsidian.TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        // The bar appears only for a real measurement. It is never drawn for N/A or while measuring.
        if (usage != null && usage.systemAvailable && systemPercent != null) {
            UsageBar(systemPercent / 100f)
        }

        val appPercent = usage?.appPercent
        val appText = when {
            usage == null -> "—"
            appPercent == null -> "Measuring…"
            else -> percentText(appPercent)
        }
        InfoRow("HOSTER CPU (app share)", appText)

        if (usage != null && !usage.systemAvailable) {
            Text(
                "System-wide CPU load is not readable on this device. Only HOSTER's own share is shown.",
                color = Obsidian.TextMuted,
                fontSize = 12.sp,
            )
        }

        InfoRow("Logical cores", info?.logicalCores?.toString() ?: "—")
        InfoRow("Processor", info?.processor ?: if (stats == null) "—" else "Not reported by Android")
        InfoRow("Hardware", info?.hardware ?: if (stats == null) "—" else "Not reported")
        info?.socModel?.let { InfoRow("SoC (Android)", it) }
        InfoRow("Architecture", info?.architecture ?: if (stats == null) "—" else "Unknown")
    }
}

@Composable
private fun GpuCard(stats: SystemStats?) {
    GlassCard(title = "GPU") {
        val gpu = stats?.gpu
        val renderer = gpu?.renderer
        Text(
            text = when {
                stats == null -> "—"
                renderer != null -> renderer
                else -> "Unavailable"
            },
            color = Obsidian.TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
        )
        InfoRow("Vendor", gpu?.vendor ?: if (stats == null) "—" else "Not reported")
        InfoRow("Graphics API", gpu?.api ?: if (stats == null) "—" else "Not available")
        InfoRow("Driver version", gpu?.glVersion ?: if (stats == null) "—" else "Not reported")
        InfoRow("Utilization", "N/A")
        Text(
            "N/A — GPU utilization unavailable on this device. Android provides no public GPU-load API, so HOSTER does not estimate it.",
            color = Obsidian.TextMuted,
            fontSize = 12.sp,
        )
        gpu?.failure?.let {
            Text(it, color = Obsidian.TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun RamCard(stats: SystemStats?) {
    GlassCard(title = "RAM") {
        val fraction = stats?.let { if (it.ramTotal > 0) it.ramUsed.toFloat() / it.ramTotal else null }
        Text(
            fraction?.let { String.format(Locale.US, "%.0f%%", it * 100f) } ?: "—",
            color = Obsidian.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        UsageBar(fraction)
        InfoRow("Total", stats?.let { formatBytes(it.ramTotal) } ?: "—")
        InfoRow("Used", stats?.let { formatBytes(it.ramUsed) } ?: "—")
        InfoRow("Available", stats?.let { formatBytes(it.ramAvailable) } ?: "—")
    }
}

@Composable
private fun StorageCard(stats: SystemStats?) {
    GlassCard(title = "Storage") {
        val fraction = stats?.let { if (it.storageTotal > 0) it.storageUsed.toFloat() / it.storageTotal else null }
        Text(
            fraction?.let { String.format(Locale.US, "%.0f%%", it * 100f) } ?: "—",
            color = Obsidian.TextPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        UsageBar(fraction)
        InfoRow("Total", stats?.let { formatBytes(it.storageTotal) } ?: "—")
        InfoRow("Used", stats?.let { formatBytes(it.storageUsed) } ?: "—")
        InfoRow("Available", stats?.let { formatBytes(it.storageAvailable) } ?: "—")
    }
}
