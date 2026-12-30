package uk.co.cdrew.firsty.core.engine

/** Milliseconds from an injected monotonic clock, never wall-clock time. */
fun interface MonotonicClock {
    fun nowMillis(): Long
}

data class Touch(val id: Long, val x: Float, val y: Float)

/** Active contacts, fresh downs, and final positions of contacts released in this event. */
data class PointerSnapshot(
    val touches: List<Touch>,
    val newlyDown: Set<Long>,
    val released: List<Touch> = emptyList(),
)

/** Identity prevents a callback from a previous round affecting a newer one. */
data class Deadline(val generation: Long, val atMillis: Long)

/** A palette slot, not an Android/Compose colour. Stable for this contact's participation. */
data class Player(val touch: Touch, val colorIndex: Int)

/** Returns a uniformly chosen index in [0, playerCount); injected for deterministic tests. */
fun interface WinnerPicker {
    fun nextIndex(playerCount: Int): Int
}

sealed interface RoundState {
    val deadline: Deadline?

    data object Idle : RoundState {
        override val deadline: Deadline? = null
    }

    /** One player waits indefinitely; two or more start a fresh countdown on membership changes. */
    data class Waiting(val players: List<Player>, override val deadline: Deadline? = null) :
        RoundState

    /** Keeps the winner's last position and colour. Reset starts only after the winner lifts. */
    data class Selected(
        val touch: Touch,
        val colorIndex: Int,
        override val deadline: Deadline? = null,
    ) : RoundState
}

/** Single-threaded round transitions. No Android, Compose, or scheduling. */
class FirstyEngine(private val clock: MonotonicClock, private val winnerPicker: WinnerPicker) {
    var state: RoundState = RoundState.Idle
        private set

    private var generation = 0L

    fun onPointers(snapshot: PointerSnapshot) {
        val now = clock.nowMillis()
        // A lift exactly at the selection deadline completes the required uninterrupted hold.
        advance(now)
        state =
            when (val current = state) {
                RoundState.Idle -> updateWaiting(emptyList(), null, snapshot, now)
                is RoundState.Waiting ->
                    updateWaiting(current.players, current.deadline, snapshot, now)
                is RoundState.Selected -> updateSelected(current, snapshot, now)
            }
    }

    fun onDeadline(expected: Deadline) {
        if (state.deadline == expected) advance(clock.nowMillis())
    }

    fun cancel() {
        // Do not advance time here: cancellation never selects a winner, even at the deadline.
        state = RoundState.Idle
    }

    private fun updateWaiting(
        previous: List<Player>,
        pending: Deadline?,
        snapshot: PointerSnapshot,
        now: Long,
    ): RoundState {
        val active = snapshot.touches.associateBy { it.id }
        val players =
            previous
                .mapNotNull { player -> active[player.touch.id]?.let { player.copy(touch = it) } }
                .toMutableList()
        // Stable ID order breaks ties for simultaneous arrivals, independently of pointer indices.
        val arrivals =
            snapshot.touches
                .distinctBy { it.id }
                .filter { touch ->
                    touch.id in snapshot.newlyDown && players.none { it.touch.id == touch.id }
                }
                .sortedBy { it.id }
        for (touch in arrivals) {
            if (players.size == MAX_PLAYERS) break
            val colorIndex =
                (0 until MAX_PLAYERS).first { slot -> players.none { it.colorIndex == slot } }
            players.add(Player(touch, colorIndex))
        }
        if (players.isEmpty()) return RoundState.Idle
        val changed = previous.map { it.touch.id } != players.map { it.touch.id }
        val nextDeadline =
            when {
                players.size < MIN_PLAYERS -> null
                changed -> deadline(now)
                else -> pending
            }
        return RoundState.Waiting(players.toList(), nextDeadline)
    }

    private fun updateSelected(
        current: RoundState.Selected,
        snapshot: PointerSnapshot,
        now: Long,
    ): RoundState.Selected {
        if (current.deadline != null) return current
        val touch = snapshot.touches.firstOrNull { it.id == current.touch.id }
        return if (touch != null) {
            current.copy(touch = touch)
        } else {
            current.copy(
                touch =
                    snapshot.released.firstOrNull { it.id == current.touch.id } ?: current.touch,
                deadline = deadline(now),
            )
        }
    }

    private fun advance(now: Long) {
        val current = state
        val pending = current.deadline ?: return
        if (now < pending.atMillis) return
        state =
            when (current) {
                is RoundState.Waiting -> {
                    val winner = current.players[winnerPicker.nextIndex(current.players.size)]
                    RoundState.Selected(winner.touch, winner.colorIndex)
                }
                is RoundState.Selected -> RoundState.Idle
                RoundState.Idle -> current
            }
    }

    private fun deadline(now: Long): Deadline = Deadline(++generation, now + HOLD_MILLIS)

    private companion object {
        const val HOLD_MILLIS = 3_000L
        const val MIN_PLAYERS = 2
        const val MAX_PLAYERS = 10
    }
}
