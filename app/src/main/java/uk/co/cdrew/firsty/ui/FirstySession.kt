package uk.co.cdrew.firsty.ui

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random
import uk.co.cdrew.firsty.core.engine.Deadline
import uk.co.cdrew.firsty.core.engine.FirstyEngine
import uk.co.cdrew.firsty.core.engine.MonotonicClock
import uk.co.cdrew.firsty.core.engine.PointerSnapshot
import uk.co.cdrew.firsty.core.engine.WinnerPicker

/** Main-thread bridge between the pure engine and Compose observation. */
internal class FirstySession(
    private val clock: MonotonicClock = MonotonicClock(SystemClock::uptimeMillis),
    winnerPicker: WinnerPicker = WinnerPicker { Random.nextInt(it) },
) {
    private val engine = FirstyEngine(clock, winnerPicker)

    var state by mutableStateOf(engine.state)
        private set

    fun onPointers(snapshot: PointerSnapshot) {
        engine.onPointers(snapshot)
        state = engine.state
    }

    fun onDeadline(deadline: Deadline) {
        engine.onDeadline(deadline)
        state = engine.state
    }

    fun remainingMillis(deadline: Deadline): Long =
        (deadline.atMillis - clock.nowMillis()).coerceAtLeast(0)

    fun cancel() {
        engine.cancel()
        state = engine.state
    }
}
