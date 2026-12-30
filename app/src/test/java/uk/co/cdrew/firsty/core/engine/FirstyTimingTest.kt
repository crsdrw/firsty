package uk.co.cdrew.firsty.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirstyTimingTest {
    @Test
    fun selectsAtExactlyThreeSecondsButNeverBefore() {
        for (offset in listOf(-1L, 0L, 1L)) {
            val fixture = EngineFixture()
            fixture.start()
            val deadline = fixture.deadline
            fixture.now = deadline.atMillis + offset
            fixture.engine.onDeadline(deadline)
            if (offset < 0) {
                assertEquals(deadline, fixture.deadline)
            } else {
                assertEquals(RoundState.Selected(Touch(17, 100f, 200f), 0), fixture.engine.state)
            }
        }
    }

    @Test
    fun earlyCallbackCanBeRetriedAndDuplicateCallbackDoesNothing() {
        val fixture = EngineFixture()
        fixture.start()
        val deadline = fixture.deadline
        fixture.engine.onDeadline(deadline)
        assertEquals(deadline, fixture.deadline)
        fixture.select()
        fixture.engine.onDeadline(deadline)
        assertEquals(RoundState.Selected(Touch(17, 100f, 200f), 0), fixture.engine.state)
        assertEquals(listOf(2), fixture.randomBounds)
    }

    @Test
    fun liftAtOrAfterSelectionBoundarySelectsEvenIfCallbackWasDelayed() {
        for (offset in listOf(0L, 1L, 500L)) {
            val fixture = EngineFixture()
            fixture.start()
            fixture.now = fixture.deadline.atMillis + offset
            fixture.pointers()
            assertEquals(Touch(17, 100f, 200f), fixture.selected.touch)
            assertEquals(fixture.now + 3_000, fixture.deadline.atMillis)
        }
    }

    @Test
    fun arrivalAtSelectionBoundaryDoesNotJoinTheCompletedRound() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.now = fixture.deadline.atMillis
        fixture.pointers(
            Touch(3, 0f, 0f),
            Touch(17, 100f, 200f),
            Touch(99, 0f, 0f),
            down = setOf(3),
        )
        assertEquals(RoundState.Selected(Touch(17, 100f, 200f), 0), fixture.engine.state)
        assertEquals(listOf(2), fixture.randomBounds)
    }

    @Test
    fun resultRemainsIndefinitelyWhileWinnerIsHeld() {
        val fixture = EngineFixture()
        fixture.start()
        val selection = fixture.deadline
        fixture.select()
        fixture.now += 60_000
        fixture.pointers(Touch(17, 300f, 400f))
        fixture.engine.onDeadline(selection)
        assertEquals(RoundState.Selected(Touch(17, 300f, 400f), 0), fixture.engine.state)
        assertNull(fixture.engine.state.deadline)
    }

    @Test
    fun resultResetsExactlyThreeSecondsAfterLifting() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        fixture.now += 2_000
        fixture.pointers()
        val reset = fixture.deadline
        fixture.now = reset.atMillis - 1
        fixture.engine.onDeadline(reset)
        assertEquals(RoundState.Selected(Touch(17, 100f, 200f), 0, reset), fixture.engine.state)
        fixture.now++
        fixture.engine.onDeadline(reset)
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.engine.onDeadline(reset)
        assertEquals(RoundState.Idle, fixture.engine.state)
    }

    @Test
    fun resultIgnoresOtherFingersAndReentryWithoutExtendingTimer() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        fixture.pointers(Touch(17, 0f, 0f), Touch(42, 0f, 0f), down = setOf(42))
        assertEquals(RoundState.Selected(Touch(17, 0f, 0f), 0), fixture.engine.state)
        fixture.pointers(Touch(42, 0f, 0f))
        val reset = fixture.deadline
        fixture.now += 1_000
        fixture.pointers(Touch(42, 0f, 0f), Touch(17, 1f, 1f), down = setOf(17))
        assertEquals(RoundState.Selected(Touch(17, 0f, 0f), 0, reset), fixture.engine.state)
        fixture.now = reset.atMillis
        fixture.engine.onDeadline(reset)
        fixture.pointers(Touch(42, 2f, 3f), Touch(17, 1f, 1f))
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.pointers(Touch(42, 2f, 3f))
        fixture.pointers(Touch(42, 2f, 3f), Touch(17, 1f, 1f), down = setOf(17))
        assertEquals(17L, fixture.waiting.players.single().touch.id)
    }

    @Test
    fun expiredResultAlsoResetsWhenNextPointerEventArrivesBeforeCallback() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        fixture.pointers()
        val reset = fixture.deadline
        fixture.now = reset.atMillis
        fixture.pointers(Touch(42, 1f, 2f))
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.pointers(Touch(42, 1f, 2f), Touch(3, 3f, 4f), down = setOf(3))
        val next = fixture.engine.state
        fixture.engine.onDeadline(reset)
        assertEquals(next, fixture.engine.state)
        assertNull(next.deadline)
    }
}
