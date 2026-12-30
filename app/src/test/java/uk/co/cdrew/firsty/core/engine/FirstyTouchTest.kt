package uk.co.cdrew.firsty.core.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FirstyTouchTest {
    @Test
    fun startsIdleAndOneFreshDownWaitsIndefinitelyWithoutRandomness() {
        val fixture = EngineFixture()
        fixture.pointers(Touch(42, 10f, 20f))
        assertEquals(RoundState.Idle, fixture.engine.state)
        fixture.pointers(Touch(42, 10f, 20f), down = setOf(42))
        fixture.now += 60_000
        fixture.pointers(Touch(42, 30f, 40f))
        assertEquals(listOf(Player(Touch(42, 30f, 40f), 0)), fixture.waiting.players)
        assertNull(fixture.engine.state.deadline)
        assertEquals(emptyList<Int>(), fixture.randomBounds)
        fixture.pointers()
        assertEquals(RoundState.Idle, fixture.engine.state)
    }

    @Test
    fun secondPlayerStartsCountdownAndMovementPreservesIdsColorsAndDeadline() {
        val fixture = EngineFixture()
        fixture.pointers(Touch(42, 1f, 2f), down = setOf(42))
        fixture.now += 2_000
        fixture.pointers(Touch(3, 3f, 4f), Touch(42, 5f, 6f), down = setOf(3))
        val pending = fixture.deadline
        assertEquals(fixture.now + 3_000, pending.atMillis)
        fixture.pointers(Touch(42, 7f, 8f), Touch(3, 9f, 10f))
        assertEquals(
            listOf(Player(Touch(42, 7f, 8f), 0), Player(Touch(3, 9f, 10f), 1)),
            fixture.waiting.players,
        )
        assertEquals(pending, fixture.deadline)
    }

    @Test
    fun everyCandidateCanWinForEverySupportedCountWithExactlyOneRandomDraw() {
        for (count in 2..10) {
            val touches = (0 until count).map { Touch(it * 7L + 3, it.toFloat(), 0f) }
            for (winner in 0 until count) {
                val fixture = EngineFixture()
                fixture.winnerIndex = winner
                fixture.pointers(
                    *touches.reversed().toTypedArray(),
                    down = touches.map { it.id }.toSet(),
                )
                assertEquals(touches, fixture.waiting.players.map { it.touch })
                assertEquals(
                    (0 until count).toList(),
                    fixture.waiting.players.map { it.colorIndex },
                )
                val pending = fixture.deadline
                fixture.select()
                assertEquals(RoundState.Selected(touches[winner], winner), fixture.engine.state)
                fixture.engine.onDeadline(pending)
                assertEquals(listOf(count), fixture.randomBounds)
            }
        }
    }

    @Test
    fun joinsLeavesAndReplacementRestartEvenWhenCountOrTimestampIsUnchanged() {
        val fixture = EngineFixture()
        fixture.start()
        val original = fixture.deadline
        fixture.now += 500
        fixture.pointers(Touch(99, 0f, 0f), Touch(17, 0f, 0f), Touch(42, 0f, 0f), down = setOf(42))
        val joined = fixture.deadline
        assertEquals(fixture.now + 3_000, joined.atMillis)
        fixture.pointers(Touch(99, 0f, 0f), Touch(42, 0f, 0f))
        val left = fixture.deadline
        assertEquals(joined.atMillis, left.atMillis)
        fixture.pointers(Touch(99, 0f, 0f), Touch(3, 0f, 0f), down = setOf(3))
        val replaced = fixture.deadline
        assertEquals(listOf(1, 0), fixture.waiting.players.map { it.colorIndex })
        fixture.now = replaced.atMillis
        for (stale in listOf(original, joined, left)) fixture.engine.onDeadline(stale)
        assertEquals(replaced, fixture.deadline)
        fixture.engine.onDeadline(replaced)
        assertEquals(99L, fixture.selected.touch.id)
        assertEquals(1, fixture.selected.colorIndex)
    }

    @Test
    fun fallingBelowMinimumClearsCountdownAndReentryRequiresFullHold() {
        val fixture = EngineFixture()
        fixture.start()
        val pending = fixture.deadline
        fixture.now = pending.atMillis - 1
        fixture.pointers(Touch(99, 0f, 0f))
        assertNull(fixture.engine.state.deadline)
        fixture.now += 1
        fixture.engine.onDeadline(pending)
        assertEquals(emptyList<Int>(), fixture.randomBounds)
        fixture.pointers(Touch(99, 0f, 0f), Touch(17, 1f, 2f), down = setOf(17))
        assertEquals(fixture.now + 3_000, fixture.deadline.atMillis)
        assertEquals(listOf(1, 0), fixture.waiting.players.map { it.colorIndex })
    }

    @Test
    fun excessContactsAreIgnoredUntilFreshDownEvenWhenSlotBecomesFree() {
        val fixture = EngineFixture()
        val touches = (1L..12L).map { Touch(it, 0f, 0f) }
        fixture.pointers(*touches.toTypedArray(), down = touches.map { it.id }.toSet())
        assertEquals((1L..10L).toList(), fixture.waiting.players.map { it.touch.id })
        val pending = fixture.deadline
        fixture.pointers(*touches.reversed().toTypedArray())
        assertEquals(pending, fixture.deadline)
        fixture.pointers(*touches.drop(1).toTypedArray())
        assertEquals((2L..10L).toList(), fixture.waiting.players.map { it.touch.id })
        val afterLeave = fixture.deadline
        fixture.pointers(*touches.drop(1).reversed().toTypedArray())
        assertEquals(afterLeave, fixture.deadline)
        fixture.pointers(*touches.filter { it.id != 1L && it.id != 11L }.toTypedArray())
        fixture.pointers(*touches.drop(1).toTypedArray(), down = setOf(11))
        assertEquals((2L..11L).toList(), fixture.waiting.players.map { it.touch.id })
        assertEquals(0, fixture.waiting.players.last().colorIndex)
        assertEquals(10, fixture.waiting.players.map { it.colorIndex }.toSet().size)
    }

    @Test
    fun firstMiddleAndLastRemovalPreserveSurvivorColorsAcrossSnapshotPermutations() {
        val touches = listOf(Touch(3, 1f, 2f), Touch(17, 3f, 4f), Touch(42, 5f, 6f))
        for (removed in touches.indices) {
            for (reverse in listOf(false, true)) {
                val fixture = EngineFixture()
                val input = if (reverse) touches.reversed() else touches
                fixture.pointers(*input.toTypedArray(), down = touches.map { it.id }.toSet())
                val previous = fixture.waiting.players
                fixture.pointers(*input.filter { it.id != touches[removed].id }.toTypedArray())
                assertEquals(
                    previous.filterIndexed { index, _ -> index != removed },
                    fixture.waiting.players,
                )
            }
        }
    }

    @Test
    fun pointerIdsCanBeReusedWithoutRevivingOldCountdown() {
        val fixture = EngineFixture()
        fixture.start(3)
        val first = fixture.deadline
        fixture.pointers()
        fixture.start(3)
        val next = fixture.deadline
        fixture.now = first.atMillis
        fixture.engine.onDeadline(first)
        assertEquals(next, fixture.deadline)
        fixture.engine.onDeadline(next)
        assertEquals(RoundState.Selected(Touch(3, 100f, 200f), 0), fixture.engine.state)
    }
}
