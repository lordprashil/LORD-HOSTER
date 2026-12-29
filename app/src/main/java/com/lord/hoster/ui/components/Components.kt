package com.lord.hoster.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lord.hoster.ui.theme.Obsidian

/** Translucent purple glass with a fine reflective border. */
fun Modifier.glass(radius: Dp = 22.dp, strong: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    val fill = if (strong) {
        listOf(Color(0x40A855F7), Color(0x1A7C3AED))
    } else {
        listOf(Color(0x24A855F7), Color(0x0F7C3AED))
    }
    return this
        .clip(shape)
        .background(Brush.verticalGradient(fill))
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Color(0x66FFFFFF), Color(0x14A855F7), Color(0x59C4A5FF))
            ),
            shape = shape,
        )
}

/** Near-black base with a soft violet ambient glow. */
fun Modifier.obsidianBackground(): Modifier = this
    .background(Obsidian.Background)
    .drawBehind {
        drawRect(
            Brush.radialGradient(
                colors = listOf(Color(0x337C3AED), Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.02f),
                radius = size.maxDimension * 0.75f,
            )
        )
    }

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = Obsidian.PrimaryLight,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.5.sp,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth().glass().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (title != null) SectionTitle(title)
        content()
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
) {
    val shape = RoundedCornerShape(14.dp)
    val surface = if (primary) {
        Modifier.background(Brush.horizontalGradient(listOf(Obsidian.Violet, Obsidian.Primary)), shape)
    } else {
        Modifier.glass(14.dp)
    }
    Box(
        modifier = modifier
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .then(surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            maxLines = 1,
        )
    }
}

@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Obsidian.TextMuted, fontSize = 13.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = Obsidian.TextPrimary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

@Composable
fun UsageBar(fraction: Float?) {
    val animated by animateFloatAsState(
        targetValue = (fraction ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(600),
        label = "usage",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(Color(0x1FFFFFFF))
    ) {
        Box(
            Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .background(Brush.horizontalGradient(listOf(Obsidian.Violet, Obsidian.Primary)))
        )
    }
}

/** Top-left branding: HOSTER, with LORD in white and PRASHIL in purple. Used only here. */
@Composable
fun HosterHeader(modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = "HOSTER",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append("LORD") }
                withStyle(SpanStyle(color = Obsidian.Primary, fontWeight = FontWeight.Bold)) { append("PRASHIL") }
            },
            fontSize = 12.sp,
            letterSpacing = 2.sp,
        )
    }
}

/** Subtle footer: "-LORD P". Drawn as an overlay above the dock, so it never affects screen layouts. */
@Composable
fun LordFooter(modifier: Modifier = Modifier) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = Obsidian.TextMuted)) { append("-") }
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Bold)) { append("LORD") }
            withStyle(SpanStyle(color = Obsidian.Primary, fontWeight = FontWeight.Bold)) { append(" P") }
        },
        fontSize = 11.sp,
        letterSpacing = 1.5.sp,
        modifier = modifier,
    )
}
