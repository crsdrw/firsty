package uk.co.cdrew.firsty.core.engine

internal class EngineFixture {
    var now = 10_000L
    var winnerIndex = 0
    val randomBounds = mutableListOf<Int>()
    val engine =
        FirstyEngine(
            MonotonicClock { now },
            WinnerPicker { count ->
                randomBounds.add(count)
                winnerIndex
            },
        )

    val waiting: RoundState.Waiting
        get() = engine.state as RoundState.Waiting

    val selected: RoundState.Selected
        get() = engine.state as RoundState.Selected

    val deadline: Deadline
        get() = requireNotNull(engine.state.deadline)

    fun pointers(
        vararg touches: Touch,
        down: Set<Long> = emptySet(),
        released: List<Touch> = emptyList(),
    ) {
        engine.onPointers(PointerSnapshot(touches.toList(), down, released))
    }

    fun start(id: Long = 17L) {
        pointers(Touch(id, 100f, 200f), Touch(99, 0f, 0f), down = setOf(id, 99))
    }

    fun select() {
        val pending = deadline
        now = pending.atMillis
        engine.onDeadline(pending)
    }
}
