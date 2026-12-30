package uk.co.cdrew.firsty.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import uk.co.cdrew.firsty.core.engine.PointerSnapshot
import uk.co.cdrew.firsty.core.engine.Touch

internal fun Modifier.firstyInput(session: FirstySession): Modifier =
    then(FirstyInputElement(session))

private data class FirstyInputElement(val session: FirstySession) :
    ModifierNodeElement<FirstyInputNode>() {
    override fun create(): FirstyInputNode = FirstyInputNode(session)

    override fun update(node: FirstyInputNode) {
        if (node.session !== session) node.session.cancel()
        node.session = session
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "firstyInput"
    }
}

/** The node API exposes cancellation explicitly, separately from ordinary finger-up events. */
internal class FirstyInputNode(var session: FirstySession) :
    Modifier.Node(), PointerInputModifierNode {
    override fun onPointerEvent(
        pointerEvent: PointerEvent,
        pass: PointerEventPass,
        bounds: IntSize,
    ) {
        if (pass != PointerEventPass.Main) return
        if (pointerEvent.changes.any { it.isConsumed }) {
            session.cancel()
            return
        }
        val touches =
            pointerEvent.changes
                .filter { it.pressed }
                .map { Touch(it.id.value, it.position.x, it.position.y) }
        val newlyDown =
            pointerEvent.changes
                .filter { it.pressed && !it.previousPressed }
                .mapTo(mutableSetOf()) { it.id.value }
        val released =
            pointerEvent.changes
                .filter { !it.pressed && it.previousPressed }
                .map { Touch(it.id.value, it.position.x, it.position.y) }
        session.onPointers(PointerSnapshot(touches, newlyDown, released))
        pointerEvent.changes.forEach { it.consume() }
    }

    override fun onCancelPointerInput() {
        session.cancel()
    }

    override fun onDetach() {
        session.cancel()
    }
}
