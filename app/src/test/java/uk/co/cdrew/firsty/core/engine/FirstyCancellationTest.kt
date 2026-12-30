package uk.co.cdrew.firsty.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FirstyCancellationTest {
    @Test
    fun cancellingIdleRepeatedlyIsSafe() {
        val fixture = EngineFixture()
        repeat(3) { fixture.engine.cancel() }
        assertEquals(RoundState.Idle, fixture.engine.state)
    }

    @Test
    fun cancellationWhileBelowMinimumClearsPlayersAndDoesNotAdoptHeldContacts() {
        val fixture = EngineFixture()
        fixture.pointers(Touch(42, 1f, 2f), down = setOf(42))
        fixture.engine.cancel()
        fixture.now += 60_000
        fixture.pointers(Touch(42, 3f, 4f))
        assertEquals(RoundState.Idle, fixture.engine.state)
        assertEquals(emptyList<Int>(), fixture.randomBounds)
    }

    @Test
    fun cancellationBeforeAtAndAfterSelectionBoundaryNeverSelects() {
        for (offset in listOf(-1L, 0L, 1L)) {
            val fixture = EngineFixture()
            fixture.start()
            val pending = fixture.deadline
            fixture.now = pending.atMillis + offset
            fixture.engine.cancel()
            fixture.engine.cancel()
            fixture.now += 10_000
            fixture.engine.onDeadline(pending)
            assertEquals(RoundState.Idle, fixture.engine.state)
            assertEquals(emptyList<Int>(), fixture.randomBounds)
        }
    }

    @Test
    fun cancellationClearsHeldResultImmediately() {
        val fixture = EngineFixture()
        fixture.start()
        val pending = fixture.deadline
        fixture.select()
        fixture.engine.cancel()
        fixture.engine.onDeadline(pending)
        assertEquals(RoundState.Idle, fixture.engine.state)
    }

    @Test
    fun cancellationBeforeAtAndAfterResultBoundaryCannotResurrectResult() {
        for (offset in listOf(-1L, 0L, 1L)) {
            val fixture = EngineFixture()
            fixture.start()
            fixture.select()
            fixture.pointers()
            val pending = fixture.deadline
            fixture.now = pending.atMillis + offset
            fixture.engine.cancel()
            fixture.engine.onDeadline(pending)
            assertEquals(RoundState.Idle, fixture.engine.state)
        }
    }

    @Test
    fun freshRoundRejectsCancelledCallbackEvenWithSameIdAndDeadlineTime() {
        val fixture = EngineFixture()
        fixture.start()
        val previous = fixture.deadline
        fixture.engine.cancel()
        fixture.pointers(Touch(17, 0f, 0f))
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.start()
        val next = fixture.deadline
        assertEquals(previous.atMillis, next.atMillis)
        assertNotEquals(previous, next)
        fixture.now = previous.atMillis
        fixture.engine.onDeadline(previous)
        assertEquals(next, fixture.deadline)
        fixture.engine.onDeadline(next)
        assertEquals(RoundState.Selected(Touch(17, 100f, 200f), 0), fixture.engine.state)
        assertEquals(listOf(2), fixture.randomBounds)
    }
}
