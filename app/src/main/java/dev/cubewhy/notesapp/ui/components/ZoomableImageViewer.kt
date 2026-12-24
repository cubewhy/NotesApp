package dev.cubewhy.notesapp.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import dev.cubewhy.notesapp.R
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
fun ZoomableImageViewer(
    file: File,
    contentDescription: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var imageAspectRatio by remember { mutableStateOf(1f) }
    var loadError by remember { mutableStateOf(false) }

    val scale = remember { Animatable(1f) }
    val offset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val dismissOffsetY = remember { Animatable(0f) }

    val minScale = 1f
    val maxScale = 5f

    fun maxPanFor(targetScale: Float): Offset {
        if (containerSize.width <= 0 || containerSize.height <= 0 || targetScale <= 1f) {
            return Offset.Zero
        }
        val cw = containerSize.width.toFloat()
        val ch = containerSize.height.toFloat()
        val containerAspect = cw / ch
        val fittedW = if (imageAspectRatio > containerAspect) cw else ch * imageAspectRatio
        val fittedH = if (imageAspectRatio > containerAspect) cw / imageAspectRatio else ch
        val maxX = ((fittedW * targetScale - cw) / 2f).coerceAtLeast(0f)
        val maxY = ((fittedH * targetScale - ch) / 2f).coerceAtLeast(0f)
        return Offset(maxX, maxY)
    }

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
        val bounds = maxPanFor(targetScale)
        return Offset(
            x = raw.x.coerceIn(-bounds.x, bounds.x),
            y = raw.y.coerceIn(-bounds.y, bounds.y)
        )
    }

    val backdropAlpha = (1f - (abs(dismissOffsetY.value) / (containerSize.height.coerceAtLeast(1) * 0.45f)))
        .coerceIn(0f, 1f)

    BackHandler(onBack = onDismiss)

    val imageRequest = remember(file) {
        ImageRequest.Builder(context)
            .data(file)
            // Preserve crisp high-res detail while staying safely within GPU texture limits.
            .size(MAX_TEXTURE_DIMENSION, MAX_TEXTURE_DIMENSION)
            .precision(Precision.INEXACT)
            .crossfade(true)
            .build()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.96f * backdropAlpha))
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tapPos ->
                        scope.launch {
                            dismissOffsetY.snapTo(0f)
                            if (scale.value > 1.05f) {
                                launch { scale.animateTo(1f, spring(stiffness = 380f)) }
                                launch { offset.animateTo(Offset.Zero, spring(stiffness = 380f)) }
                            } else {
                                val targetScale = 2.5f
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val rawOffset = (center - tapPos) * (targetScale - 1f)
                                val targetOffset = clampOffset(rawOffset, targetScale)
                                launch { scale.animateTo(targetScale, spring(stiffness = 380f)) }
                                launch { offset.animateTo(targetOffset, spring(stiffness = 380f)) }
                            }
                        }
                    }
                )
            }
            .pointerInput(containerSize, imageAspectRatio) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    var dismissMode = false
                    var gestureZoomed = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val pointerCount = pressed.size

                        pressed.firstOrNull()?.let { primary ->
                            velocityTracker.addPosition(primary.uptimeMillis, primary.position)
                        }

                        if (pointerCount > 1 || zoomChange != 1f) {
                            gestureZoomed = true
                            dismissMode = false
                            val currentScale = scale.value
                            val nextScale = (currentScale * zoomChange).coerceIn(minScale, maxScale)
                            val appliedZoom = nextScale / currentScale
                            val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                            val shifted = (offset.value - (centroid - center)) * appliedZoom +
                                (centroid - center) + panChange
                            val clamped = clampOffset(shifted, nextScale)
                            scope.launch {
                                dismissOffsetY.snapTo(0f)
                                scale.snapTo(nextScale)
                                offset.snapTo(clamped)
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!gestureZoomed && scale.value > 1.02f) {
                            dismissMode = false
                            val clamped = clampOffset(offset.value + panChange, scale.value)
                            scope.launch { offset.snapTo(clamped) }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (!gestureZoomed) {
                            if (dismissMode || abs(panChange.y) > abs(panChange.x) * 0.9f) {
                                dismissMode = true
                                scope.launch { dismissOffsetY.snapTo(dismissOffsetY.value + panChange.y) }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    }

                    val velocity = velocityTracker.calculateVelocity()
                    if (dismissMode && scale.value <= 1.02f) {
                        val threshold = containerSize.height * 0.16f
                        val shouldDismiss = abs(dismissOffsetY.value) > threshold || abs(velocity.y) > 1600f
                        scope.launch {
                            if (shouldDismiss) {
                                val targetY = if (dismissOffsetY.value >= 0f) {
                                    containerSize.height.toFloat()
                                } else {
                                    -containerSize.height.toFloat()
                                }
                                dismissOffsetY.animateTo(targetY, tween(180))
                                onDismiss()
                            } else {
                                dismissOffsetY.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 420f))
                            }
                        }
                    } else if (!gestureZoomed && scale.value > 1.02f) {
                        val bounds = maxPanFor(scale.value)
                        scope.launch {
                            offset.updateBounds(
                                lowerBound = Offset(-bounds.x, -bounds.y),
                                upperBound = Offset(bounds.x, bounds.y)
                            )
                            offset.animateDecay(
                                initialVelocity = Offset(velocity.x, velocity.y),
                                animationSpec = exponentialDecay(frictionMultiplier = 1.6f)
                            )
                            offset.updateBounds(null, null)
                        }
                    }
                }
            }
    ) {
        if (loadError) {
            Text(
                text = stringResource(R.string.image_viewer_load_error),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    val drawable = state.result.drawable
                    if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                        imageAspectRatio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
                    }
                },
                onError = { loadError = true },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        translationX = offset.value.x
                        translationY = offset.value.y + dismissOffsetY.value
                    }
            )
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.45f * backdropAlpha),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp)
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.image_viewer_close),
                    tint = Color.White.copy(alpha = backdropAlpha)
                )
            }
        }
    }
}

private const val MAX_TEXTURE_DIMENSION = 4096
