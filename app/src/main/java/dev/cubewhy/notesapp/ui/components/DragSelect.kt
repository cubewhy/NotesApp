package dev.cubewhy.notesapp.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

interface DragSelectContainer {
    val viewportHeightPx: Int
    fun itemKeyAt(position: Offset): String?
    fun visibleSelectableKeys(): List<String>
    suspend fun scrollBy(deltaPx: Float): Float
}

@Composable
fun rememberListDragSelectContainer(
    listState: LazyListState,
    isSelectableKey: (Any) -> Boolean = { it is String && !it.startsWith("header_") }
): DragSelectContainer = remember(listState, isSelectableKey) {
    object : DragSelectContainer {
        override val viewportHeightPx: Int
            get() = listState.layoutInfo.viewportSize.height

        override fun itemKeyAt(position: Offset): String? {
            val startOffset = listState.layoutInfo.viewportStartOffset
            val y = position.y + startOffset
            return listState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                isSelectableKey(info.key) &&
                    y >= info.offset &&
                    y <= info.offset + info.size
            }?.key as? String
        }

        override fun visibleSelectableKeys(): List<String> =
            listState.layoutInfo.visibleItemsInfo
                .filter { isSelectableKey(it.key) }
                .mapNotNull { it.key as? String }

        override suspend fun scrollBy(deltaPx: Float): Float = listState.scrollBy(deltaPx)
    }
}

@Composable
fun rememberGridDragSelectContainer(
    gridState: LazyStaggeredGridState,
    isSelectableKey: (Any) -> Boolean = { it is String && !it.startsWith("header_") }
): DragSelectContainer = remember(gridState, isSelectableKey) {
    object : DragSelectContainer {
        override val viewportHeightPx: Int
            get() = gridState.layoutInfo.viewportSize.height

        override fun itemKeyAt(position: Offset): String? {
            val startOffset = gridState.layoutInfo.viewportStartOffset
            val x = position.x
            val y = position.y + startOffset
            return gridState.layoutInfo.visibleItemsInfo.firstOrNull { info ->
                isSelectableKey(info.key) &&
                    x >= info.offset.x &&
                    x <= info.offset.x + info.size.width &&
                    y >= info.offset.y &&
                    y <= info.offset.y + info.size.height
            }?.key as? String
        }

        override fun visibleSelectableKeys(): List<String> =
            gridState.layoutInfo.visibleItemsInfo
                .filter { isSelectableKey(it.key) }
                .mapNotNull { it.key as? String }

        override suspend fun scrollBy(deltaPx: Float): Float = gridState.scrollBy(deltaPx)
    }
}

/**
 * Long-presses an item to start range drag selection and updates the selection between the anchor
 * item and the current pointer item. Dragging back toward the anchor reverts previously touched
 * items back to their pre-gesture state. Supports edge auto-scrolling.
 */
@Composable
fun Modifier.dragSelect(
    container: DragSelectContainer,
    orderedKeys: List<String>,
    selectedIds: Set<String>,
    enabled: Boolean = true,
    rangeSelect: Boolean = true,
    onSelectionChange: (Set<String>) -> Unit
): Modifier {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val autoScrollZonePx = with(density) { 56.dp.toPx() }
    val autoScrollSpeedPx = with(density) { 14.dp.toPx() }

    val latestOrderedKeys by rememberUpdatedState(orderedKeys)
    val latestSelected by rememberUpdatedState(selectedIds)
    val latestOnChange by rememberUpdatedState(onSelectionChange)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestRangeSelect by rememberUpdatedState(rangeSelect)

    return this.pointerInput(container) {
        awaitEachGesture {
            if (!latestEnabled) return@awaitEachGesture
            val down = awaitFirstDown(requireUnconsumed = false)
            val startKey = container.itemKeyAt(down.position) ?: return@awaitEachGesture

            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

            var movedBeyondSlop = false
            var longPressed = false
            var currentPos = down.position

            val longPressResult = withTimeoutOrNull(longPressTimeoutMs) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Main)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!change.pressed) return@withTimeoutOrNull false
                    currentPos = change.position
                    val distance = (currentPos - down.position).getDistance()
                    if (distance > touchSlop) {
                        movedBeyondSlop = true
                        return@withTimeoutOrNull false
                    }
                }
                @Suppress("UNREACHABLE_CODE")
                false
            }

            if (longPressResult == null && !movedBeyondSlop) {
                longPressed = true
            }
            if (!longPressed) return@awaitEachGesture

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)

            val baseSelection = latestSelected
            val selectingMode = startKey !in baseSelection
            val keysSnapshot = latestOrderedKeys
            val anchorIndex = keysSnapshot.indexOf(startKey)
            var lastAppliedRange: IntRange? = null
            var lastHitKey: String? = null
            var hasDraggedOut = false
            val touchedKeys = ArrayList<String>()

            fun emitRangeSelection(hitKey: String, triggerTick: Boolean) {
                if (hitKey == lastHitKey) return
                lastHitKey = hitKey
                if (hitKey != startKey) {
                    hasDraggedOut = true
                }

                val nextSelection = if (latestRangeSelect && anchorIndex >= 0) {
                    val hitIndex = keysSnapshot.indexOf(hitKey)
                    if (hitIndex < 0) return
                    val range = if (anchorIndex <= hitIndex) anchorIndex..hitIndex else hitIndex..anchorIndex
                    if (range == lastAppliedRange) return
                    lastAppliedRange = range

                    baseSelection.toMutableSet().apply {
                        for (i in range) {
                            val key = keysSnapshot[i]
                            if (selectingMode) add(key) else remove(key)
                        }
                    }
                } else {
                    val existingIndex = touchedKeys.indexOf(hitKey)
                    if (existingIndex >= 0) {
                        touchedKeys.subList(existingIndex + 1, touchedKeys.size).clear()
                    } else {
                        touchedKeys.add(hitKey)
                    }
                    baseSelection.toMutableSet().apply {
                        for (key in touchedKeys) {
                            if (selectingMode) add(key) else remove(key)
                        }
                    }
                }

                if (triggerTick) {
                    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
                    } else {
                        HapticFeedbackConstants.CLOCK_TICK
                    }
                    view.performHapticFeedback(constant)
                }
                latestOnChange(nextSelection)
            }

            emitRangeSelection(startKey, triggerTick = false)
            var autoScrollJob: Job? = null

            fun updateAutoScroll(pointerY: Float) {
                val height = container.viewportHeightPx.toFloat()
                val speed = when {
                    pointerY < autoScrollZonePx -> {
                        val factor = ((autoScrollZonePx - pointerY) / autoScrollZonePx).coerceIn(0.2f, 1.5f)
                        -autoScrollSpeedPx * factor
                    }
                    pointerY > height - autoScrollZonePx -> {
                        val factor = ((pointerY - (height - autoScrollZonePx)) / autoScrollZonePx).coerceIn(0.2f, 1.5f)
                        autoScrollSpeedPx * factor
                    }
                    else -> 0f
                }

                if (speed == 0f) {
                    autoScrollJob?.cancel()
                    autoScrollJob = null
                    return
                }

                if (autoScrollJob?.isActive != true) {
                    autoScrollJob = scope.launch {
                        while (isActive) {
                            val currentHeight = container.viewportHeightPx.toFloat()
                            val delta = when {
                                currentPos.y < autoScrollZonePx -> {
                                    val factor = ((autoScrollZonePx - currentPos.y) / autoScrollZonePx).coerceIn(0.2f, 1.5f)
                                    -autoScrollSpeedPx * factor
                                }
                                currentPos.y > currentHeight - autoScrollZonePx -> {
                                    val factor = ((currentPos.y - (currentHeight - autoScrollZonePx)) / autoScrollZonePx).coerceIn(0.2f, 1.5f)
                                    autoScrollSpeedPx * factor
                                }
                                else -> 0f
                            }
                            if (delta == 0f) break
                            val consumed = container.scrollBy(delta)
                            if (consumed != 0f) {
                                container.itemKeyAt(currentPos)?.let { hit ->
                                    emitRangeSelection(hit, triggerTick = true)
                                }
                            }
                            delay(16L)
                        }
                    }
                }
            }

            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change: PointerInputChange = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    currentPos = change.position
                    container.itemKeyAt(currentPos)?.let { hit ->
                        emitRangeSelection(hit, triggerTick = true)
                    }
                    updateAutoScroll(currentPos.y)
                }
            } finally {
                autoScrollJob?.cancel()
                if (hasDraggedOut && lastHitKey == startKey && selectingMode) {
                    latestOnChange(baseSelection)
                }
            }
        }
    }
}
