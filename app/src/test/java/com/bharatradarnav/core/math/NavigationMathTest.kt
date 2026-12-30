package com.bharatradarnav.core.math

import com.bharatradarnav.core.model.Coordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationMathTest {
    @Test
    fun distanceBetweenJaipurAndDelhiIsApproximatelyExpected() {
        val jaipur = Coordinate(26.9124, 75.7873)
        val delhi = Coordinate(28.6139, 77.2090)
        val distance = NavigationMath.distanceMeters(jaipur, delhi)
        assertTrue("Distance should be between 220 and 240 km", distance in 220_000.0..240_000.0)
    }

    @Test
    fun pointOnPolylineHasNearZeroDistance() {
        val line = listOf(Coordinate(26.0, 75.0), Coordinate(26.0, 75.01))
        val distance = NavigationMath.distanceToPolyline(Coordinate(26.0, 75.005), line)
        assertTrue(distance < 1.0)
    }

    @Test
    fun remainingDistanceProjectsOntoSegmentInsteadOfNearestVertex() {
        val start = Coordinate(26.0, 75.0)
        val middle = Coordinate(26.0, 75.01)
        val end = Coordinate(26.0, 75.02)
        val line = listOf(start, middle, end)
        val point = Coordinate(26.0, 75.005)
        val remaining = NavigationMath.remainingDistanceMeters(point, line)
        val expected = NavigationMath.distanceMeters(point, middle) + NavigationMath.distanceMeters(middle, end)
        assertEquals(expected, remaining, 1.0)
    }

    @Test
    fun remainingDistanceIsZeroAtTheLastCoordinate() {
        val line = listOf(Coordinate(26.0, 75.0), Coordinate(26.0, 75.01), Coordinate(26.0, 75.02))
        assertEquals(0.0, NavigationMath.remainingDistanceMeters(line.last(), line), 0.1)
    }
}
