package com.norsumi.app.ui.cleanup

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import coil3.compose.AsyncImage
import com.norsumi.app.capture.MediaRow
import com.norsumi.app.cleanup.CleanupCard
import com.norsumi.app.ui.components.relativeTime
import com.norsumi.app.ui.theme.Motion
import com.norsumi.app.ui.theme.NorsumiTheme
import com.norsumi.app.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.abs

/** A card already decided, still flying off screen. The deck underneath is live meanwhile. */
private class Flight(val card: CleanupCard, val keep: Boolean, val from: Offset)

/** Lets the buttons below throw the top card and bring it back, exactly like a swipe. */
@Stable
class SwipeDeckState {
    internal val flights = mutableStateListOf<Any>()

    /** Card brought back by undo and the side it left from (+1 kept, -1 deleted). */
    internal var returning by mutableStateOf<Pair<String, Int>?>(null)

    fun throwCard(card: CleanupCard, keep: Boolean) = fly(card, keep, Offset.Zero)

    fun bringBack(card: CleanupCard, wasKept: Boolean) {
        flights.removeAll { (it as Flight).card.key == card.key }
        returning = card.key to if (wasKept) 1 else -1
    }

    internal fun fly(card: CleanupCard, keep: Boolean, from: Offset) {
        returning = null
        flights += Flight(card, keep, from)
    }
}

/**
 * Tinder-style stack: right keeps, left deletes. The decision lands the moment the card is let go,
 * so the next one can be swiped while the last still flies away.
 */
@Composable
fun SwipeDeck(
    deck: List<CleanupCard>,
    state: SwipeDeckState,
    uriOf: (MediaRow) -> Uri,
    onDecide: (CleanupCard, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val area = this
        val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
        // Bottom to top, so later children draw above.
        deck.take(3).reversed().forEach { card ->
            key(card.key) {
                val depth = deck.indexOfFirst { it.key == card.key }
                val scale by animateFloatAsState(1f - depth * 0.05f, tween(Motion.Medium, easing = Motion.Easing), label = "scale")
                val drop by animateFloatAsState(depth * 14f, tween(Motion.Medium, easing = Motion.Easing), label = "drop")
                val returnedFrom = state.returning?.takeIf { it.first == card.key }?.second
                DraggableCard(
                    enabled = depth == 0,
                    widthPx = widthPx,
                    enterFrom = returnedFrom,
                    onSwiped = { keep, from -> state.fly(card, keep, from); onDecide(card, keep) },
                    modifier = Modifier.graphicsLayer {
                        // Shrinks towards the bottom edge, so the cards behind peek out below.
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        scaleX = scale
                        scaleY = scale
                        translationY = drop.dp.toPx()
                    },
                ) { offsetX -> FramedShot(card, uriOf, area.maxWidth, area.maxHeight) { offsetX() / (widthPx * THRESHOLD) } }
            }
        }
        state.flights.forEach { flight ->
            flight as Flight
            key("flight", flight.card.key) {
                val offset = remember { Animatable(flight.from, Offset.VectorConverter) }
                LaunchedEffect(Unit) {
                    val side = if (flight.keep) 1 else -1
                    offset.animateTo(Offset(side * widthPx * 1.5f, flight.from.y * 1.6f), tween(FLIGHT_MS))
                    state.flights.remove(flight)
                }
                Box(Modifier.thrown(widthPx) { offset.value }) {
                    FramedShot(flight.card, uriOf, area.maxWidth, area.maxHeight) { if (flight.keep) 1f else -1f }
                }
            }
        }
    }
}

@Composable
private fun DraggableCard(
    enabled: Boolean,
    widthPx: Float,
    enterFrom: Int?,
    onSwiped: (Boolean, Offset) -> Unit,
    modifier: Modifier,
    content: @Composable (offsetX: () -> Float) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val swiped by rememberUpdatedState(onSwiped)
    val offset = remember { Animatable(Offset(enterFrom?.let { it * widthPx * 1.5f } ?: 0f, 0f), Offset.VectorConverter) }
    val settle = remember { spring<Offset>(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow) }
    LaunchedEffect(Unit) { if (enterFrom != null) offset.animateTo(Offset.Zero, tween(FLIGHT_MS, easing = Motion.Easing)) }
    Box(
        modifier
            .thrown(widthPx) { offset.value }
            .then(
                if (!enabled) Modifier else Modifier
                    .systemGestureExclusion()
                    .pointerInput(widthPx) {
                        val tracker = VelocityTracker()
                        var drag = Offset.Zero
                        var armed = false
                        detectDragGestures(
                            onDragStart = {
                                tracker.resetTracking()
                                drag = offset.value
                                armed = false
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                tracker.addPointerInputChange(change)
                                drag += amount
                                val past = abs(drag.x) > widthPx * THRESHOLD
                                if (past && !armed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                armed = past
                                scope.launch { offset.snapTo(drag) }
                            },
                            onDragEnd = {
                                val vx = tracker.calculateVelocity().x
                                // A flick counts only in the direction the card already moved.
                                val flick = abs(vx) > FLICK_DP_PER_S.dp.toPx() && vx * drag.x > 0 && abs(drag.x) > widthPx * 0.05f
                                val pulledBack = vx * drag.x < 0 && abs(vx) > FLICK_DP_PER_S.dp.toPx()
                                if (flick || (abs(drag.x) > widthPx * THRESHOLD && !pulledBack)) {
                                    swiped(drag.x > 0, drag)
                                } else {
                                    scope.launch { offset.animateTo(Offset.Zero, settle) }
                                }
                            },
                            onDragCancel = { scope.launch { offset.animateTo(Offset.Zero, settle) } },
                        )
                    },
            ),
    ) { content { offset.value.x } }
}

/** Follows the finger and tilts with the horizontal distance. */
private fun Modifier.thrown(widthPx: Float, offset: () -> Offset) = graphicsLayer {
    val o = offset()
    translationX = o.x
    translationY = o.y
    rotationZ = (o.x / widthPx * 14f).coerceIn(-22f, 22f)
}

/** The screenshot in a picture frame that hugs its shape. [lean] runs from -1 (delete) to 1 (keep). */
@Composable
private fun FramedShot(card: CleanupCard, uriOf: (MediaRow) -> Uri, maxWidth: Dp, maxHeight: Dp, lean: () -> Float) {
    val colors = NorsumiTheme.colors
    val shape = RoundedCornerShape(28.dp)
    // Frame (10 + 10) and caption around the image; room for the cards peeking out below.
    val imageHeight = min(maxHeight - CAPTION - 20.dp - 72.dp, (maxWidth - 56.dp) / card.aspectRatio)
    val imageWidth = imageHeight * card.aspectRatio
    Column(
        Modifier
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = 0.3f), spotColor = Color.Black.copy(alpha = 0.3f))
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.border, shape)
            .padding(10.dp)
            .width(imageWidth),
    ) {
        Box(
            Modifier
                .size(imageWidth, imageHeight)
                .clip(RoundedCornerShape(18.dp))
                .background(parseHexColor(card.item?.image?.dominantColor)),
        ) {
            AsyncImage(
                model = card.device?.let(uriOf) ?: card.item?.image?.url,
                contentDescription = card.item?.title?.ifEmpty { null } ?: "Screenshot",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.matchParentSize(),
            )
            Stamp("KEEP", colors.success, -14f, Modifier.align(Alignment.TopStart)) { lean() }
            Stamp("DELETE", colors.destructive, 14f, Modifier.align(Alignment.TopEnd)) { -lean() }
        }
        Column(Modifier.fillMaxWidth().height(CAPTION).padding(horizontal = 6.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    card.item?.title?.ifEmpty { null } ?: "Screenshot",
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (card.item?.favorite == true) Icon(Icons.Filled.Favorite, "Favorite", Modifier.size(14.dp), tint = Color(0xFFFF6B8A))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    relativeTime(Instant.ofEpochMilli(card.capturedAtMillis).toString()),
                    style = MaterialTheme.typography.labelSmall, color = colors.muted, maxLines = 1, modifier = Modifier.weight(1f),
                )
                if (card.device != null) PlaceIcon(Icons.Outlined.Smartphone, "On this phone")
                if (card.item != null) PlaceIcon(Icons.Outlined.CloudDone, "In your library")
            }
        }
    }
}

@Composable
private fun PlaceIcon(icon: ImageVector, label: String) =
    Icon(icon, label, Modifier.size(15.dp), tint = NorsumiTheme.colors.muted)

@Composable
private fun Stamp(text: String, color: Color, tilt: Float, modifier: Modifier, strength: () -> Float) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White,
        modifier = modifier
            .padding(18.dp)
            .graphicsLayer { alpha = strength().coerceIn(0f, 1f); rotationZ = tilt }
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

private val CAPTION = 56.dp
private const val THRESHOLD = 0.28f
private const val FLICK_DP_PER_S = 600
private const val FLIGHT_MS = 280
