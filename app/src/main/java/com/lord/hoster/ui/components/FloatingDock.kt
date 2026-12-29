package com.lord.hoster.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lord.hoster.ui.theme.Obsidian
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Floating purple-glass dock. A finger can tap a destination or slide across the dock:
 * the highlight follows the finger and navigation happens as it crosses each slot.
 */
@Composable
fun FloatingDock(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val count = labels.size

    var widthPx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val highlightX = remember { Animatable(0f) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    fun slotWidth(): Float = if (widthPx > 0f) widthPx / count else 0f
    fun centerOf(index: Int): Float = slotWidth() * (index + 0.5f)
    fun indexAt(x: Float): Int {
        val slot = slotWidth()
        if (slot <= 0f) return 0
        return (x / slot).toInt().coerceIn(0, count - 1)
    }
    fun followX(x: Float): Float {
        val half = slotWidth() / 2f
        return if (widthPx > 0f) x.coerceIn(half, widthPx - half) else x
    }

    // Animate to the selected slot when selection changes from elsewhere (screen change, first layout).
    LaunchedEffect(selected, widthPx) {
        if (widthPx > 0f && !dragging) {
            highlightX.animateTo(centerOf(selected), spring(stiffness = Spring.StiffnessMediumLow))
        }
    }

    Box(
        modifier
            .widthIn(max = 360.dp)
            .fillMaxWidth(0.9f)
            .height(60.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .glass(radius = 30.dp, strong = true)
            .pointerInput(count) {
                // awaitEachGesture is a restricted-suspension scope: only AwaitPointerEventScope
                // suspend functions may be called directly inside it. Animatable's snapTo and
                // animateTo are regular suspend functions, so they run in a child coroutine
                // launched on the composition scope. CoroutineStart.UNDISPATCHED starts each
                // child immediately, in order, so the highlight stays locked to the finger.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    dragging = true
                    var index = indexAt(down.position.x)
                    val startX = followX(down.position.x)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) { highlightX.snapTo(startX) }
                    if (index != currentSelected) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnSelect(index)
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val x = followX(change.position.x)
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { highlightX.snapTo(x) }
                        val now = indexAt(change.position.x)
                        if (now != index) {
                            index = now
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelect(now)
                        }
                        change.consume()
                        if (!change.pressed) break
                    }
                    dragging = false
                    val target = centerOf(index)
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        highlightX.animateTo(target, spring(stiffness = Spring.StiffnessMedium))
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Sliding purple highlight. graphicsLayer translates it in the draw phase
        // (replaces Modifier.offset, whose lambda overload import was unresolved).
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(1f / count)
                .graphicsLayer { translationX = highlightX.value - slotWidth() / 2f }
                .padding(vertical = 7.dp, horizontal = 5.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.verticalGradient(listOf(Color(0x66A855F7), Color(0x337C3AED))))
                .border(
                    1.dp,
                    Brush.linearGradient(listOf(Color(0x99FFFFFF), Color(0x22A855F7))),
                    RoundedCornerShape(24.dp),
                )
        )

        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val slot = slotWidth()
                val proximity = if (slot > 0f) {
                    (1f - abs(highlightX.value - centerOf(i)) / slot).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    Text(
                        text = label,
                        color = lerp(Obsidian.TextMuted, Color.White, proximity),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
