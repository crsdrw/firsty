package uk.co.cdrew.firsty.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.co.cdrew.firsty.core.engine.Deadline
import uk.co.cdrew.firsty.core.engine.MonotonicClock
import uk.co.cdrew.firsty.core.engine.Player
import uk.co.cdrew.firsty.core.engine.RoundState
import uk.co.cdrew.firsty.core.engine.Touch
import uk.co.cdrew.firsty.core.engine.WinnerPicker

class FirstyInputTest {
    @Test
    fun translatesDownAndMovementByIdRatherThanListPosition() {
        val fixture = InputFixture()
        val down = fixture.change(42, previousPressed = false, position = Offset(12f, 34f))
        fixture.send(down)
        assertTrue(down.isConsumed)
        val waiting = fixture.session.state as RoundState.Waiting
        assertEquals(listOf(Player(Touch(42, 12f, 34f), 0)), waiting.players)
        assertEquals(null, waiting.deadline)
        fixture.send(
            fixture.change(3, previousPressed = false),
            fixture.change(42, position = Offset(56f, 78f)),
        )
        val joined = fixture.session.state as RoundState.Waiting
        assertEquals(
            listOf(Player(Touch(42, 56f, 78f), 0), Player(Touch(3, 0f, 0f), 1)),
            joined.players,
        )
        assertEquals(fixture.now + 3_000, requireNotNull(joined.deadline).atMillis)
        fixture.send(fixture.change(42, position = Offset(90f, 100f)), fixture.change(3))
        assertEquals(
            joined.copy(
                players = listOf(Player(Touch(42, 90f, 100f), 0), Player(Touch(3, 0f, 0f), 1))
            ),
            fixture.session.state,
        )
    }

    @Test
    fun ordinaryUpStartsResultTimerButCancelClearsItImmediately() {
        val fixture = InputFixture()
        fixture.startAndSelect()
        fixture.now += 1_000
        fixture.send(fixture.change(42, pressed = false, position = Offset(56f, 78f)))
        val selected = fixture.session.state as RoundState.Selected
        assertEquals(Touch(42, 56f, 78f), selected.touch)
        assertEquals(fixture.now + 3_000, requireNotNull(selected.deadline).atMillis)
        fixture.node.onCancelPointerInput()
        fixture.session.onDeadline(requireNotNull(selected.deadline))
        assertEquals(RoundState.Idle, fixture.session.state)
    }

    @Test
    fun selectedCircleFollowsWinnerAndFreezesAtReleasePosition() {
        val fixture = InputFixture()
        fixture.startAndSelect()
        fixture.send(
            fixture.change(3, previousPressed = false, position = Offset(1f, 2f)),
            fixture.change(42, position = Offset(12f, 34f)),
        )
        assertEquals(RoundState.Selected(Touch(42, 12f, 34f), 0), fixture.session.state)
        fixture.send(
            fixture.change(3, position = Offset(3f, 4f)),
            fixture.change(42, pressed = false, position = Offset(56f, 78f)),
        )
        val released = fixture.session.state as RoundState.Selected
        assertEquals(Touch(42, 56f, 78f), released.touch)
        fixture.send(fixture.change(3, position = Offset(90f, 100f)))
        assertEquals(released, fixture.session.state)
    }

    @Test
    fun cancellationAndDetachmentDoNotBehaveLikeLiftingWinner() {
        val fixture = InputFixture()
        fixture.startAndSelect()
        fixture.node.onCancelPointerInput()
        assertEquals(RoundState.Idle, fixture.session.state)
        fixture.startAndSelect()
        fixture.node.onDetach()
        assertEquals(RoundState.Idle, fixture.session.state)
    }

    @Test
    fun consumedInputCancelsAndDoesNotAdoptAnAlreadyHeldFinger() {
        val fixture = InputFixture()
        fixture.send(
            fixture.change(42, previousPressed = false),
            fixture.change(99, previousPressed = false),
        )
        val pending = requireNotNull(fixture.session.state.deadline)
        val consumed = fixture.change(42)
        consumed.consume()
        fixture.send(consumed)
        fixture.now = pending.atMillis
        fixture.session.onDeadline(pending)
        fixture.send(fixture.change(42))
        assertEquals(RoundState.Idle, fixture.session.state)
    }

    @Test
    fun tracksTenContactsAndRetainsNonFirstWinnersColorAndFinalReleasePosition() {
        val fixture = InputFixture(winnerIndex = 9)
        fixture.send(*(1L..10L).map { fixture.change(it, previousPressed = false) }.toTypedArray())
        val waiting = fixture.session.state as RoundState.Waiting
        assertEquals(10, waiting.players.size)
        assertEquals((0..9).toList(), waiting.players.map { it.colorIndex })
        val pending = requireNotNull(waiting.deadline)
        fixture.now = pending.atMillis
        fixture.session.onDeadline(pending)
        fixture.send(
            fixture.change(10, pressed = false, position = Offset(56f, 78f)),
            *(1L..9L).map { fixture.change(it) }.toTypedArray(),
        )
        val selected = fixture.session.state as RoundState.Selected
        assertEquals(Touch(10, 56f, 78f), selected.touch)
        assertEquals(9, selected.colorIndex)
        assertEquals(fixture.now + 3_000, requireNotNull(selected.deadline).atMillis)
    }

    @Test
    fun paletteProvidesTenDistinctOpaqueColors() {
        assertEquals(10, PlayerColors.size)
        assertEquals(10, PlayerColors.toSet().size)
        assertTrue(PlayerColors.all { it.alpha == 1f })
    }

    @Test
    fun handlesEventOnlyOnMainPass() {
        val fixture = InputFixture()
        val change = fixture.change(42, previousPressed = false)
        val event = PointerEvent(listOf(change))
        fixture.node.onPointerEvent(event, PointerEventPass.Initial, IntSize(100, 200))
        assertEquals(RoundState.Idle, fixture.session.state)
        fixture.node.onPointerEvent(event, PointerEventPass.Main, IntSize(100, 200))
        val waiting = fixture.session.state
        fixture.node.onPointerEvent(event, PointerEventPass.Final, IntSize(100, 200))
        assertEquals(waiting, fixture.session.state)
    }
}

private class InputFixture(winnerIndex: Int = 0) {
    var now = 10_000L
    val session = FirstySession(MonotonicClock { now }, WinnerPicker { winnerIndex })
    val node = FirstyInputNode(session)

    fun change(
        id: Long,
        pressed: Boolean = true,
        previousPressed: Boolean = true,
        position: Offset = Offset.Zero,
    ): PointerInputChange =
        PointerInputChange(
            id = PointerId(id),
            uptimeMillis = now,
            position = position,
            pressed = pressed,
            previousUptimeMillis = now,
            previousPosition = position,
            previousPressed = previousPressed,
            isInitiallyConsumed = false,
        )

    fun send(vararg changes: PointerInputChange) {
        node.onPointerEvent(
            PointerEvent(changes.toList()),
            PointerEventPass.Main,
            IntSize(100, 200),
        )
    }

    fun startAndSelect(): Deadline {
        send(change(42, previousPressed = false), change(99, previousPressed = false))
        val pending = requireNotNull(session.state.deadline)
        now = pending.atMillis
        session.onDeadline(pending)
        return pending
    }
}
