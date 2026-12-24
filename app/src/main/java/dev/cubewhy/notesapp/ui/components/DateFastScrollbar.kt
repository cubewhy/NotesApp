package dev.cubewhy.notesapp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

interface FastScrollAdapter {
    val totalItems: Int
    val isScrollInProgress: Boolean
    val canScroll: Boolean
    val scrollFraction: Float
    suspend fun scrollToFraction(fraction: Float)
    fun labelAtFraction(fraction: Float): String?
}

@Composable
fun rememberListFastScrollAdapter(
    listState: LazyListState,
    labelForIndex: (Int) -> String?
): FastScrollAdapter {
    val latestLabelForIndex by rememberUpdatedState(labelForIndex)
    return remember(listState) {
        object : FastScrollAdapter {
            override val totalItems: Int
                get() = listState.layoutInfo.totalItemsCount

            override val isScrollInProgress: Boolean
                get() = listState.isScrollInProgress

            override val canScroll: Boolean
                get() = listState.canScrollForward || listState.canScrollBackward

            override val scrollFraction: Float
                get() {
                    if (!listState.canScrollBackward) return 0f
                    if (!listState.canScrollForward) return 1f
                    val info = listState.layoutInfo
                    val total = info.totalItemsCount
                    val visibleItems = info.visibleItemsInfo
                    if (total <= 0 || visibleItems.isEmpty()) return 0f

                    val spacing = info.mainAxisItemSpacing
                    val first = visibleItems.first()
                    val last = visibleItems.last()
                    val firstExtent = (first.size + spacing).coerceAtLeast(1)
                    val lastExtent = (last.size + spacing).coerceAtLeast(1)

                    val firstFraction = ((info.viewportStartOffset - first.offset).toFloat() / firstExtent)
                        .coerceIn(0f, 1f)
                    val lastFraction = ((info.viewportEndOffset - last.offset).toFloat() / lastExtent)
                        .coerceIn(0f, 1f)

                    val before = first.index.toFloat() + firstFraction
                    val after = (total.toFloat() - (last.index.toFloat() + lastFraction)).coerceAtLeast(0f)
                    val denom = before + after
                    if (denom <= 0.0001f) return 0f
                    return (before / denom).coerceIn(0f, 1f)
                }

            override suspend fun scrollToFraction(fraction: Float) {
                val total = listState.layoutInfo.totalItemsCount
                if (total <= 0) return
                val clamped = fraction.coerceIn(0f, 1f)
                if (clamped >= 0.995f) {
                    listState.scrollToItem(total - 1, Int.MAX_VALUE / 2)
                } else {
                    val targetIndex = (clamped * (total - 1)).roundToInt()
                    listState.scrollToItem(targetIndex)
                }
            }

            override fun labelAtFraction(fraction: Float): String? {
                val total = listState.layoutInfo.totalItemsCount
                if (total <= 0) return null
                val index = (fraction.coerceIn(0f, 1f) * (total - 1)).roundToInt()
                return latestLabelForIndex(index)
            }
        }
    }
}

@Composable
fun rememberGridFastScrollAdapter(
    gridState: LazyStaggeredGridState,
    labelForIndex: (Int) -> String?
): FastScrollAdapter {
    val latestLabelForIndex by rememberUpdatedState(labelForIndex)
    return remember(gridState) {
        object : FastScrollAdapter {
            override val totalItems: Int
                get() = gridState.layoutInfo.totalItemsCount

            override val isScrollInProgress: Boolean
                get() = gridState.isScrollInProgress

            override val canScroll: Boolean
                get() = gridState.canScrollForward || gridState.canScrollBackward

            override val scrollFraction: Float
                get() {
                    if (!gridState.canScrollBackward) return 0f
                    if (!gridState.canScrollForward) return 1f
                    val info = gridState.layoutInfo
                    val total = info.totalItemsCount
                    val visibleItems = info.visibleItemsInfo
                    if (total <= 0 || visibleItems.isEmpty()) return 0f

                    val spacing = info.mainAxisItemSpacing
                    val first = visibleItems.minByOrNull { it.index } ?: return 0f
                    val last = visibleItems.maxByOrNull { it.index } ?: return 0f
                    val firstExtent = (first.size.height + spacing).coerceAtLeast(1)
                    val lastExtent = (last.size.height + spacing).coerceAtLeast(1)

                    val firstFraction = ((info.viewportStartOffset - first.offset.y).toFloat() / firstExtent)
                        .coerceIn(0f, 1f)
                    val lastFraction = ((info.viewportEndOffset - last.offset.y).toFloat() / lastExtent)
                        .coerceIn(0f, 1f)

                    val before = first.index.toFloat() + firstFraction
                    val after = (total.toFloat() - (last.index.toFloat() + lastFraction)).coerceAtLeast(0f)
                    val denom = before + after
                    if (denom <= 0.0001f) return 0f
                    return (before / denom).coerceIn(0f, 1f)
                }

            override suspend fun scrollToFraction(fraction: Float) {
                val total = gridState.layoutInfo.totalItemsCount
                if (total <= 0) return
                val clamped = fraction.coerceIn(0f, 1f)
                if (clamped >= 0.995f) {
                    gridState.scrollToItem(total - 1, Int.MAX_VALUE / 2)
                } else {
                    val targetIndex = (clamped * (total - 1)).roundToInt()
                    gridState.scrollToItem(targetIndex)
                }
            }

            override fun labelAtFraction(fraction: Float): String? {
                val total = gridState.layoutInfo.totalItemsCount
                if (total <= 0) return null
                val index = (fraction.coerceIn(0f, 1f) * (total - 1)).roundToInt()
                return latestLabelForIndex(index)
            }
        }
    }
}

@Composable
fun DateFastScrollbar(
    adapter: FastScrollAdapter,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val latestAdapter by rememberUpdatedState(adapter)

    var isPressedOrDragging by remember { mutableStateOf(false) }
    var isEnlarged by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }
    var displayedLabel by remember { mutableStateOf("") }

    val listFraction by remember(adapter) { derivedStateOf { adapter.scrollFraction } }
    val activeFraction = if (isPressedOrDragging) dragFraction else listFraction
    val showHandle by remember(adapter) { derivedStateOf { adapter.canScroll } }

    LaunchedEffect(adapter.isScrollInProgress, isPressedOrDragging, showHandle) {
        if (!showHandle) {
            visible = false
            return@LaunchedEffect
        }
        if (adapter.isScrollInProgress || isPressedOrDragging) {
            visible = true
        } else if (visible) {
            delay(1400L)
            visible = false
        }
    }

    val handleAlpha by animateFloatAsState(
        targetValue = if (visible && showHandle) 1f else 0f,
        animationSpec = tween(durationMillis = if (visible) 140 else 280),
        label = "scrollbarAlpha"
    )
    val handleWidth by animateDpAsState(
        targetValue = when {
            isEnlarged -> 14.dp
            isPressedOrDragging -> 10.dp
            else -> 6.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
        label = "scrollbarWidth"
    )
    val handleHeight by animateDpAsState(
        targetValue = when {
            isEnlarged -> 64.dp
            isPressedOrDragging -> 56.dp
            else -> 44.dp
        },
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f),
        label = "scrollbarHeight"
    )

    if (!showHandle && !isPressedOrDragging) return

    // Outer container fills width so the date pill left of the thumb is never clipped,
    // while only the narrow 36.dp strip on the right intercepts pointer events.
    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        val trackHeightPx = with(density) { maxHeight.toPx() }
        val handleHeightPx = with(density) { handleHeight.toPx() }
        val travelPx = (trackHeightPx - handleHeightPx).coerceAtLeast(1f)
        val thumbOffsetY = (activeFraction * travelPx).roundToInt()

        val liveLabel = if (isPressedOrDragging) {
            latestAdapter.labelAtFraction(activeFraction)
        } else {
            null
        }
        if (!liveLabel.isNullOrBlank()) {
            displayedLabel = liveLabel
        }

        // Right-edge touch strip: holding enlarges the handle, vertical drag scrubs by date.
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(36.dp)
                .align(Alignment.CenterEnd)
                .pointerInput(trackHeightPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val initialFraction = ((down.position.y - handleHeightPx / 2f) / travelPx)
                            .coerceIn(0f, 1f)
                        val isNearThumb = kotlin.math.abs(initialFraction - latestAdapter.scrollFraction) < 0.14f

                        var dragging = false
                        var scrollJob: Job? = null
                        val longPressJob = scope.launch {
                            delay(viewConfiguration.longPressTimeoutMillis)
                            if (!dragging) {
                                dragging = true
                                isPressedOrDragging = true
                                isEnlarged = true
                                dragFraction = initialFraction
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                scrollJob?.cancel()
                                scrollJob = scope.launch { latestAdapter.scrollToFraction(dragFraction) }
                            }
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val moveDistance = (change.position - down.position).getDistance()
                                if (!dragging && isNearThumb && moveDistance > viewConfiguration.touchSlop * 0.6f) {
                                    longPressJob.cancel()
                                    dragging = true
                                    isPressedOrDragging = true
                                    isEnlarged = true
                                    dragFraction = ((change.position.y - handleHeightPx / 2f) / travelPx)
                                        .coerceIn(0f, 1f)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scrollJob?.cancel()
                                    scrollJob = scope.launch { latestAdapter.scrollToFraction(dragFraction) }
                                }
                                if (dragging) {
                                    change.consume()
                                    val nextFraction = ((change.position.y - handleHeightPx / 2f) / travelPx)
                                        .coerceIn(0f, 1f)
                                    if (nextFraction != dragFraction) {
                                        dragFraction = nextFraction
                                        scrollJob?.cancel()
                                        scrollJob = scope.launch { latestAdapter.scrollToFraction(nextFraction) }
                                    }
                                }
                            }
                        } finally {
                            longPressJob.cancel()
                            scrollJob?.cancel()
                            isPressedOrDragging = false
                            isEnlarged = false
                        }
                    }
                }
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset { IntOffset(x = 0, y = thumbOffsetY) }
                .padding(end = 4.dp)
                .alpha(handleAlpha)
        ) {
            AnimatedVisibility(
                visible = isPressedOrDragging && displayedLabel.isNotBlank(),
                enter = fadeIn(tween(110)),
                exit = fadeOut(tween(160))
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.inverseSurface,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    Text(
                        text = displayedLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(width = handleWidth, height = handleHeight)
                    .background(
                        color = if (isPressedOrDragging) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                        shape = CircleShape
                    )
            )
        }
    }
}
