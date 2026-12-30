package com.bharatradarnav.core.math

import com.bharatradarnav.core.model.Coordinate
import kotlin.math.*

object NavigationMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    fun distanceMeters(a: Coordinate, b: Coordinate): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).pow(2) + cos(lat1) * cos(lat2) * sin(dLon / 2).pow(2)
        return 2.0 * EARTH_RADIUS_METERS * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    fun distanceToPolyline(point: Coordinate, line: List<Coordinate>): Double {
        if (line.isEmpty()) return Double.POSITIVE_INFINITY
        if (line.size == 1) return distanceMeters(point, line.first())
        return line.zipWithNext().minOf { (a, b) -> pointToSegmentMeters(point, a, b) }
    }

    private fun pointToSegmentMeters(p: Coordinate, a: Coordinate, b: Coordinate): Double {
        val meanLat = Math.toRadians((a.latitude + b.latitude + p.latitude) / 3.0)
        val scaleX = cos(meanLat) * 111_320.0
        val scaleY = 110_540.0
        val ax = a.longitude * scaleX
        val ay = a.latitude * scaleY
        val bx = b.longitude * scaleX
        val by = b.latitude * scaleY
        val px = p.longitude * scaleX
        val py = p.latitude * scaleY
        val dx = bx - ax
        val dy = by - ay
        val denominator = dx * dx + dy * dy
        if (denominator == 0.0) return distanceMeters(p, a)
        val t = (((px - ax) * dx + (py - ay) * dy) / denominator).coerceIn(0.0, 1.0)
        val nearest = Coordinate((ay + t * dy) / scaleY, (ax + t * dx) / scaleX)
        return distanceMeters(p, nearest)
    }

    fun remainingDistanceMeters(point: Coordinate, line: List<Coordinate>): Double {
        if (line.isEmpty()) return 0.0
        if (line.size == 1) return distanceMeters(point, line.first())

        var bestDistance = Double.POSITIVE_INFINITY
        var bestSegmentIndex = 0
        var bestProjection = line.first()

        line.zipWithNext().forEachIndexed { index, (start, end) ->
            val projection = projectOntoSegment(point, start, end)
            val distance = distanceMeters(point, projection)
            if (distance < bestDistance) {
                bestDistance = distance
                bestSegmentIndex = index
                bestProjection = projection
            }
        }

        var remaining = bestDistance + distanceMeters(bestProjection, line[bestSegmentIndex + 1])
        for (index in bestSegmentIndex + 1 until line.lastIndex) {
            remaining += distanceMeters(line[index], line[index + 1])
        }
        return remaining
    }

    private fun projectOntoSegment(p: Coordinate, a: Coordinate, b: Coordinate): Coordinate {
        val meanLat = Math.toRadians((a.latitude + b.latitude + p.latitude) / 3.0)
        val scaleX = cos(meanLat) * 111_320.0
        val scaleY = 110_540.0
        val ax = a.longitude * scaleX
        val ay = a.latitude * scaleY
        val bx = b.longitude * scaleX
        val by = b.latitude * scaleY
        val px = p.longitude * scaleX
        val py = p.latitude * scaleY
        val dx = bx - ax
        val dy = by - ay
        val denominator = dx * dx + dy * dy
        if (denominator == 0.0) return a
        val fraction = (((px - ax) * dx + (py - ay) * dy) / denominator).coerceIn(0.0, 1.0)
        return Coordinate(
            latitude = (ay + fraction * dy) / scaleY,
            longitude = (ax + fraction * dx) / scaleX
        )
    }
}
