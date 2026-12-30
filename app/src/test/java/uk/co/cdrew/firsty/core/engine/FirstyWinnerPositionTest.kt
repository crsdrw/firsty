package uk.co.cdrew.firsty.core.engine

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstyWinnerPositionTest {
    @Test
    fun selectionRetainsPositionAndFollowsOnlyWinningId() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.pointers(Touch(17, 10f, 20f), Touch(99, 0f, 0f))
        fixture.select()
        assertEquals(RoundState.Selected(Touch(17, 10f, 20f), 0), fixture.engine.state)
        fixture.pointers(Touch(42, 1f, 2f), Touch(17, 30f, 40f), down = setOf(42))
        assertEquals(RoundState.Selected(Touch(17, 30f, 40f), 0), fixture.engine.state)
        fixture.pointers(Touch(17, 50f, 60f), released = listOf(Touch(42, 3f, 4f)))
        assertEquals(RoundState.Selected(Touch(17, 50f, 60f), 0), fixture.engine.state)
    }

    @Test
    fun finalReleasePositionRemainsFrozenUntilReset() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        val finalPosition = Touch(17, 30f, 40f)
        fixture.pointers(Touch(42, 1f, 2f), down = setOf(42), released = listOf(finalPosition))
        val selected = fixture.selected
        assertEquals(finalPosition, selected.touch)
        val reset = fixture.deadline
        fixture.now += 1_000
        fixture.pointers(Touch(42, 3f, 4f), Touch(17, 90f, 100f), down = setOf(17))
        assertEquals(selected, fixture.engine.state)
        fixture.now = reset.atMillis - 1
        fixture.engine.onDeadline(reset)
        assertEquals(selected, fixture.engine.state)
        fixture.now++
        fixture.engine.onDeadline(reset)
        assertEquals(RoundState.Idle, fixture.engine.state)
    }

    @Test
    fun missingReleasePositionKeepsLastKnownWinnerPositionNotAnotherFinger() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        fixture.pointers(Touch(17, 30f, 40f))
        fixture.pointers(Touch(42, 1f, 2f), released = listOf(Touch(3, 90f, 100f)))
        assertEquals(Touch(17, 30f, 40f), fixture.selected.touch)
        assertEquals(fixture.now + 3_000, fixture.deadline.atMillis)
    }

    @Test
    fun liftAtSelectionBoundaryUsesFinalReleasePosition() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.now = fixture.deadline.atMillis
        fixture.pointers(released = listOf(Touch(17, 30f, 40f)))
        assertEquals(Touch(17, 30f, 40f), fixture.selected.touch)
        assertEquals(fixture.now + 3_000, fixture.deadline.atMillis)
    }

    @Test
    fun cancellationDiscardsPositionAndFreshRoundUsesNewPosition() {
        val fixture = EngineFixture()
        fixture.start()
        fixture.select()
        fixture.pointers(Touch(17, 30f, 40f))
        fixture.engine.cancel()
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.pointers(Touch(17, 90f, 100f), Touch(99, 0f, 0f), down = setOf(17, 99))
        fixture.select()
        assertEquals(RoundState.Selected(Touch(17, 90f, 100f), 0), fixture.engine.state)
    }
}
