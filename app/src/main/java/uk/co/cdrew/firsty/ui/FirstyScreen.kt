package uk.co.cdrew.firsty.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.delay
import uk.co.cdrew.firsty.R
import uk.co.cdrew.firsty.core.engine.RoundState

private const val IDLE_ARGB = 0xFF10141E
private val IdleColor = Color(IDLE_ARGB)
private const val ROYAL_BLUE_ARGB = 0xFF4169E1
private const val CORAL_ARGB = 0xFFFF7043
private const val GREEN_ARGB = 0xFF66BB6A
private const val AMBER_ARGB = 0xFFFFCA28
private const val PURPLE_ARGB = 0xFFAB47BC
private const val CYAN_ARGB = 0xFF26C6DA
private const val PINK_ARGB = 0xFFEC407A
private const val LIME_ARGB = 0xFF9E9D24
private const val TAUPE_ARGB = 0xFFBCAAA4
private const val SILVER_ARGB = 0xFFEEEEEE

// Fixed, contrasting palette; the pure engine owns only the stable slot indices.
internal val PlayerColors =
    listOf(
        Color(ROYAL_BLUE_ARGB),
        Color(CORAL_ARGB),
        Color(GREEN_ARGB),
        Color(AMBER_ARGB),
        Color(PURPLE_ARGB),
        Color(CYAN_ARGB),
        Color(PINK_ARGB),
        Color(LIME_ARGB),
        Color(TAUPE_ARGB),
        Color(SILVER_ARGB),
    )
private val RingRadius = 48.dp
private val RingStrokeWidth = 6.dp
private const val SELECTED_EDGE_DARKEN_FACTOR = 0.6f
private const val MAX_HOLE_STOP = 0.99f

private val SelectedEdgeColors =
    PlayerColors.map { lerp(it, IdleColor, SELECTED_EDGE_DARKEN_FACTOR) }

internal fun farthestCornerDistance(
    centerX: Float,
    centerY: Float,
    width: Float,
    height: Float,
): Float {
    val dx = maxOf(abs(centerX), abs(width - centerX))
    val dy = maxOf(abs(centerY), abs(height - centerY))
    return hypot(dx, dy)
}

private fun DrawScope.drawRoundState(state: RoundState) {
    if (state is RoundState.Selected) {
        val center = Offset(state.touch.x, state.touch.y)
        val holeRadius = RingRadius.toPx() - RingStrokeWidth.toPx() / 2
        val gradientRadius =
            farthestCornerDistance(center.x, center.y, size.width, size.height).coerceAtLeast(1f)
        val holeStop = (holeRadius / gradientRadius).coerceIn(0f, MAX_HOLE_STOP)
        drawRect(
            brush =
                Brush.radialGradient(
                    holeStop to PlayerColors[state.colorIndex],
                    1f to SelectedEdgeColors[state.colorIndex],
                    center = center,
                    radius = gradientRadius,
                )
        )
        drawCircle(color = IdleColor, radius = holeRadius, center = center)
    } else {
        drawRect(IdleColor)
        if (state is RoundState.Waiting) {
            for (player in state.players) {
                drawCircle(
                    color = PlayerColors[player.colorIndex],
                    radius = RingRadius.toPx(),
                    center = Offset(player.touch.x, player.touch.y),
                    style = Stroke(width = RingStrokeWidth.toPx()),
                )
            }
        }
    }
}

@Composable
internal fun FirstyScreen(session: FirstySession, modifier: Modifier = Modifier) {
    // Pointer movement only invalidates drawing, not composition or the timer effect.
    val deadline by remember(session) { derivedStateOf { session.state.deadline } }
    val descriptionResource by
        remember(session) {
            derivedStateOf {
                when (session.state) {
                    RoundState.Idle -> R.string.round_idle
                    is RoundState.Waiting ->
                        if (session.state.deadline == null) R.string.round_need_players
                        else R.string.round_waiting
                    is RoundState.Selected -> R.string.round_selected
                }
            }
        }
    val description = stringResource(descriptionResource)
    val instructions = stringResource(R.string.touch_instructions)

    LaunchedEffect(session, deadline) {
        val pending = deadline ?: return@LaunchedEffect
        // Recheck against the same monotonic clock if a scheduler wakes early.
        do {
            delay(session.remainingMillis(pending))
        } while (session.remainingMillis(pending) > 0)
        session.onDeadline(pending)
    }

    Layout(
        content = {},
        modifier =
            modifier
                .firstyInput(session)
                .semantics {
                    contentDescription = instructions
                    stateDescription = description
                }
                .drawBehind { drawRoundState(session.state) },
    ) { _, constraints ->
        layout(constraints.maxWidth, constraints.maxHeight) {}
    }
}
