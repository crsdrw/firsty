package uk.co.cdrew.firsty.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FirstyScreenGeometryTest {
    @Test
    fun centeredTouchUsesHalfDiagonal() {
        assertEquals(5f, farthestCornerDistance(3f, 4f, 6f, 8f), 1e-4f)
    }

    @Test
    fun cornerTouchUsesFullDiagonal() {
        assertEquals(10f, farthestCornerDistance(0f, 0f, 6f, 8f), 1e-4f)
        assertEquals(10f, farthestCornerDistance(6f, 8f, 6f, 8f), 1e-4f)
    }

    @Test
    fun asymmetricTouchPicksFarthestCorner() {
        // Horizontal farthest distance is 8 (10 - 2); vertical is 6 (6 - 0).
        assertEquals(10f, farthestCornerDistance(2f, 6f, 10f, 8f), 1e-4f)
    }

    @Test
    fun outsideTouchMeasuresToFarthestCorner() {
        // From (-2, 11) to (6, 0): dx = 8, dy = 11.
        assertEquals(kotlin.math.hypot(8f, 11f), farthestCornerDistance(-2f, 11f, 6f, 8f), 1e-4f)
    }

    @Test
    fun zeroSizedViewportReturnsZero() {
        assertEquals(0f, farthestCornerDistance(0f, 0f, 0f, 0f), 1e-4f)
    }
}
