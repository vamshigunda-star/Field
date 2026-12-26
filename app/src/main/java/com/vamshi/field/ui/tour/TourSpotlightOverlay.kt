package com.vamshi.field.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.vamshi.field.ui.components.FieldTextButton
import com.vamshi.field.ui.testing.CaptureMethodCopy
import com.vamshi.field.ui.theme.primaryText
import com.vamshi.field.ui.report.components.ZoneChip
import com.vamshi.field.ui.theme.FieldMotion
import com.vamshi.field.ui.theme.SportOrange
import kotlin.math.roundToInt

private val HolePadding = 8.dp
private val HoleCorner = 18.dp
private val CardMargin = 16.dp
private val CardGap = 12.dp
private val CardMaxWidth = 360.dp
private const val SCRIM_ALPHA = 0.68f
private const val SCRIM_ALPHA_NO_TARGET = 0.5f

/**
 * Draws the tour over the whole app: a dimmed scrim with a rounded cut-out around the current
 * step's control, and the tour card beside it.
 *
 * Placed after the Scaffold in [com.vamshi.field.ui.navigation.AdaptiveNavigationWrapper], so it
 * covers the bottom bar and the navigation rail as well as the screen.
 *
 * Touch: the cut-out is drawn on a Canvas that takes no input. Input is blocked by transparent
 * boxes around it — four of them on a tap-the-control step, leaving the control itself
 * uncovered so the coach's tap (with its ripple and TalkBack action) reaches the real button;
 * one covering everything on a read-only step, so nothing behind can be changed or deleted.
 */
@Composable
fun TourSpotlightOverlay(controller: TourController, modifier: Modifier = Modifier) {
    val spec = controller.currentSpec ?: return
    // A dialog the coach has to use (the score keypad) is its own window above this one.
    if (controller.isSuspended) return

    // Re-registered on every step, so it is always the newest Back callback and wins over the
    // screen underneath (the testing grid's leave dialog, the roster's detail pane).
    key(spec.step) {
        BackHandler { controller.onSystemBack() }
    }

    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val holePaddingPx = with(density) { HolePadding.toPx() }
    // Target bounds are in root coordinates; shift them into the overlay's own space.
    val hole: Rect? = controller.currentTargetBounds()
        ?.translate(-origin)
        ?.inflate(holePaddingPx)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
    ) {
        val containerSize = IntSize(constraints.maxWidth, constraints.maxHeight)

        SpotlightScrim(hole = hole, hasTarget = spec.targetId != null)

        val passThrough = hole != null && (spec.advanceMode != TourAdvanceMode.NEXT_BUTTON || spec.interactive)
        if (passThrough && hole != null) {
            val w = containerSize.width.toFloat()
            val h = containerSize.height.toFloat()
            InputBlocker(Rect(0f, 0f, w, hole.top))
            InputBlocker(Rect(0f, hole.bottom, w, h))
            InputBlocker(Rect(0f, hole.top, hole.left, hole.bottom))
            InputBlocker(Rect(hole.right, hole.top, w, hole.bottom))
        } else {
            InputBlocker(Rect(0f, 0f, containerSize.width.toFloat(), containerSize.height.toFloat()))
        }

        var cardSize by remember { mutableStateOf(IntSize.Zero) }
        val safeTop = WindowInsets.safeDrawing.getTop(density)
        val safeBottom = WindowInsets.safeDrawing.getBottom(density)
        val target = placeTourCard(
            container = containerSize,
            card = cardSize,
            hole = hole,
            marginPx = with(density) { CardMargin.roundToPx() },
            gapPx = with(density) { CardGap.roundToPx() },
            safeTop = safeTop,
            safeBottom = safeBottom,
        )
        val measured = cardSize != IntSize.Zero
        val offset by animateIntOffsetAsState(target, FieldMotion.defaultSpatial(), label = "tourCardOffset")
        TourCard(
            spec = spec,
            targetVisible = hole != null,
            nextEnabled = controller.isNextEnabled,
            selectedTestCount = controller.selectedTestCount,
            onNext = controller::next,
            onBack = controller::back,
            onSkip = controller::skip,
            modifier = Modifier
                .offset { if (measured) offset else target }
                .widthIn(max = CardMaxWidth)
                .width(with(density) { (containerSize.width - 2 * CardMargin.roundToPx()).coerceAtLeast(0).toDp() })
                .onSizeChanged { cardSize = it }
                .alpha(if (measured) 1f else 0f)
        )
    }
}

/** The dimmed layer and its cut-out. Purely visual: it takes no input. */
@Composable
private fun SpotlightScrim(hole: Rect?, hasTarget: Boolean) {
    val density = LocalDensity.current
    val animatedHole = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    var showHole by remember { mutableStateOf(false) }
    LaunchedEffect(hole) {
        if (hole == null) {
            showHole = false
        } else if (!showHole || animatedHole.value == Rect.Zero) {
            // Appearing (first frame, or after a route change): jump there, don't fly in from (0, 0).
            animatedHole.snapTo(hole)
            showHole = true
        } else {
            animatedHole.animateTo(hole, FieldMotion.defaultSpatial())
        }
    }
    val holeAlpha by animateFloatAsState(
        targetValue = if (showHole) 1f else 0f,
        animationSpec = FieldMotion.defaultEffects(),
        label = "tourHoleAlpha",
    )
    val scrimAlpha = if (hasTarget) SCRIM_ALPHA else SCRIM_ALPHA_NO_TARGET
    val ring = SportOrange
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .clearAndSetSemantics { }
    ) {
        drawRect(Color.Black.copy(alpha = scrimAlpha))
        if (holeAlpha > 0f) {
            val r = animatedHole.value
            val corner = CornerRadius(with(density) { HoleCorner.toPx() })
            drawRoundRect(
                color = Color.Black.copy(alpha = holeAlpha),
                topLeft = r.topLeft,
                size = r.size,
                cornerRadius = corner,
                blendMode = BlendMode.Clear,
            )
            drawRoundRect(
                color = ring.copy(alpha = holeAlpha),
                topLeft = r.topLeft,
                size = r.size,
                cornerRadius = corner,
                style = Stroke(width = with(density) { 3.dp.toPx() }),
            )
        }
    }
}

/** A transparent box that swallows every touch inside [rect] (in overlay pixels). */
@Composable
private fun InputBlocker(rect: Rect) {
    if (rect.width <= 0f || rect.height <= 0f) return
    val density = LocalDensity.current
    Box(
        modifier = Modifier
            .offset { IntOffset(rect.left.roundToInt(), rect.top.roundToInt()) }
            .size(with(density) { rect.width.toDp() }, with(density) { rect.height.toDp() })
            .clearAndSetSemantics { }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
    )
}

@Composable
private fun TourCard(
    spec: TourStepSpec,
    targetVisible: Boolean,
    nextEnabled: Boolean,
    selectedTestCount: Int,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stepLabel = "${spec.index} of ${spec.totalSteps}"
    Surface(
        modifier = modifier.semantics { paneTitle = "App tour, step $stepLabel" },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 2.dp,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Text(
                        text = stepLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .semantics { contentDescription = "Step $stepLabel" },
                    )
                }
                Spacer(Modifier.weight(1f))
                if (spec.step != TourStep.DONE) {
                    FieldTextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Skip tour")
                    }
                } else {
                    // Keeps the row height so the card doesn't shrink on the last step.
                    Spacer(Modifier.heightIn(min = 48.dp))
                }
            }

            // Announced as one unit when the step changes.
            Column(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            ) {
                if (spec.step.chapter != TourChapter.NONE) {
                    Text(
                        text = spec.step.chapter.label.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primaryText,
                    )
                    Spacer(Modifier.size(2.dp))
                }
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.size(6.dp))
                Text(
                    text = spec.body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (spec.showZoneLegend) {
                Spacer(Modifier.size(12.dp))
                FlowRow(
                    modifier = Modifier.padding(end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tourZoneLegend().forEach { entry -> ZoneChip(entry.zone, label = entry.label) }
                }
            }

            if (spec.showCaptureLegend) {
                Spacer(Modifier.size(10.dp))
                CaptureLegend(modifier = Modifier.padding(end = 12.dp))
            }

            if (spec.gateHint != null && !nextEnabled) {
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "${spec.gateHint} · $selectedTestCount selected",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = SportOrange,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }

            Spacer(Modifier.size(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spec.index > 1 && spec.canGoBack) {
                    FieldTextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Back")
                    }
                }
                Spacer(Modifier.weight(1f))
                val showHint = when (spec.advanceMode) {
                    TourAdvanceMode.TAP_TARGET -> targetVisible
                    // Never Next here: only the real control does the job (creating the event,
                    // saving the score) the following steps rely on.
                    TourAdvanceMode.TAP_THROUGH -> true
                    TourAdvanceMode.NEXT_BUTTON -> false
                }
                if (showHint) {
                    TapHint(spec.tapHint ?: "Tap the highlighted control")
                } else {
                    // A tap step whose control isn't on screen gets Next too, so it can't stall.
                    Button(onClick = onNext, enabled = nextEnabled, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(spec.primaryActionLabel)
                    }
                }
            }
        }
    }
}

/** The three ways to capture a timed score, as the long-press dialog offers them. */
@Composable
private fun CaptureLegend(modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CaptureMethodCopy.entries.forEach { method ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Icon(method.icon, contentDescription = null, modifier = Modifier.padding(6.dp).size(18.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        method.title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        method.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TapHint(text: String) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.TouchApp,
            contentDescription = null,
            tint = SportOrange,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Where the tour card goes, in overlay pixels: centred with no target; beside a target on the
 * left edge (the navigation rail); else below it, else above it, else to its right or left, else
 * pinned to the bottom. Always clamped inside the safe area with [marginPx] to spare.
 */
internal fun placeTourCard(
    container: IntSize,
    card: IntSize,
    hole: Rect?,
    marginPx: Int,
    gapPx: Int,
    safeTop: Int,
    safeBottom: Int,
): IntOffset {
    val minY = safeTop + marginPx
    val maxY = (container.height - safeBottom - marginPx - card.height).coerceAtLeast(minY)
    val minX = marginPx
    val maxX = (container.width - marginPx - card.width).coerceAtLeast(minX)

    if (hole == null) {
        return IntOffset(
            ((container.width - card.width) / 2).coerceIn(minX, maxX),
            ((container.height - card.height) / 2).coerceIn(minY, maxY),
        )
    }

    val besideRoom = container.width - hole.right - gapPx - marginPx
    if (hole.right < container.width * 0.25f && besideRoom >= card.width) {
        val y = (hole.center.y - card.height / 2f).roundToInt().coerceIn(minY, maxY)
        return IntOffset((hole.right + gapPx).roundToInt(), y)
    }

    val x = (hole.center.x - card.width / 2f).roundToInt().coerceIn(minX, maxX)
    val below = (hole.bottom + gapPx).roundToInt()
    val above = (hole.top - gapPx - card.height).roundToInt()
    if (below + card.height <= container.height - safeBottom - marginPx) return IntOffset(x, below)
    if (above >= minY) return IntOffset(x, above)

    // Tall targets (a list pane in landscape, the radar card): use free space beside them.
    val besideY = (hole.center.y - card.height / 2f).roundToInt().coerceIn(minY, maxY)
    if (besideRoom >= card.width) return IntOffset((hole.right + gapPx).roundToInt(), besideY)
    if (hole.left - gapPx - marginPx >= card.width) {
        return IntOffset((hole.left - gapPx - card.width).roundToInt(), besideY)
    }

    // Nowhere free: pin to the bottom. Targets show their heading at the top, so covering the
    // bottom hides the least.
    return IntOffset(x, maxY)
}
