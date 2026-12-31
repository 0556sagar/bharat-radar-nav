package com.bharatradarnav.data.repository

import com.bharatradarnav.core.math.NavigationMath
import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.NavigationStep
import com.bharatradarnav.core.model.PlaceResult
import com.bharatradarnav.core.model.RoutePlan
import com.bharatradarnav.data.remote.NominatimApi
import com.bharatradarnav.data.remote.OsrmApi
import com.bharatradarnav.data.remote.PhotonApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

interface NavigationRepository {
    suspend fun searchPlaces(query: String, near: Coordinate? = null): List<PlaceResult>
    suspend fun route(origin: Coordinate, destination: Coordinate): RoutePlan
    suspend fun routeAlternatives(origin: Coordinate, destination: Coordinate): List<RoutePlan>
    suspend fun roadName(coordinate: Coordinate): String
}

class DefaultNavigationRepository(
    private val osrm: OsrmApi,
    private val photon: PhotonApi,
    private val nominatim: NominatimApi
) : NavigationRepository {
    override suspend fun searchPlaces(query: String, near: Coordinate?): List<PlaceResult> = withContext(Dispatchers.IO) {
        if (query.trim().length < 3) return@withContext emptyList()
        val searchCenter = near?.takeIf(Coordinate::isValid) ?: Coordinate(22.9734, 78.6569)
        photon.search(
            query = query.trim(),
            latitude = searchCenter.latitude,
            longitude = searchCenter.longitude,
            limit = 30
        ).features.mapNotNull { feature ->
            val coordinates = feature.geometry?.coordinates ?: return@mapNotNull null
            if (coordinates.size < 2) return@mapNotNull null
            val properties = feature.properties
            val title = properties?.name?.takeIf(String::isNotBlank)
                ?: properties?.street?.takeIf(String::isNotBlank)
                ?: properties?.city?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            val subtitle = listOfNotNull(
                properties?.district, properties?.city, properties?.state, properties?.country
            ).distinct().filter { it != title }.joinToString(", ")
            val coordinate = Coordinate(coordinates[1], coordinates[0])
            PlaceResult(
                title = title,
                subtitle = subtitle,
                coordinate = coordinate,
                distanceMeters = near?.let { NavigationMath.distanceMeters(it, coordinate) } ?: Double.POSITIVE_INFINITY
            )
        }.distinctBy {
            // Photon can return the same POI through multiple OSM object types.
            // Round coordinates to roughly 10 m while preserving same-name places in different areas.
            "${it.title.lowercase(Locale.ROOT)}:${(it.coordinate.latitude * 10000).toInt()}:${(it.coordinate.longitude * 10000).toInt()}"
        }
            .sortedWith(
                compareBy<PlaceResult> { it.distanceMeters }
                    .thenBy { it.title.lowercase(Locale.ROOT) }
            )
            .take(12)
    }

    override suspend fun route(origin: Coordinate, destination: Coordinate): RoutePlan =
        routeAlternatives(origin, destination).first()

    override suspend fun routeAlternatives(origin: Coordinate, destination: Coordinate): List<RoutePlan> = withContext(Dispatchers.IO) {
        require(origin.isValid() && destination.isValid()) { "Invalid route coordinates" }
        val path = "${origin.longitude},${origin.latitude};${destination.longitude},${destination.latitude}"
        val response = osrm.route(path, alternatives = true)
        require(response.code == "Ok" && response.routes.isNotEmpty()) { "No driving route was returned" }
        val alternatives = response.routes
            .filter { it.distance > 0.0 && it.duration > 0.0 && it.geometry?.coordinates.orEmpty().size >= 2 }
            .sortedBy { it.duration }
            .take(3)
            .mapNotNull { result ->
                val points = result.geometry?.coordinates.orEmpty().mapNotNull { pair ->
                    if (pair.size >= 2) Coordinate(pair[1], pair[0]) else null
                }
                if (points.size < 2) return@mapNotNull null
                val steps = result.legs.flatMap { it.steps }.mapNotNull stepLoop@{ step ->
                    val location = step.maneuver?.location ?: return@stepLoop null
                    if (location.size < 2) return@stepLoop null
                    val name = step.name.trim()
                    val instruction = buildInstruction(
                        step.maneuver.type,
                        step.maneuver.modifier,
                        step.maneuver.exit,
                        name
                    )
                    NavigationStep(
                        instruction = instruction,
                        distanceMeters = step.distance,
                        durationSeconds = step.duration,
                        coordinate = Coordinate(location[1], location[0]),
                        roadName = name
                    )
                }
                RoutePlan(points, result.distance, result.duration, steps)
            }
        require(alternatives.isNotEmpty()) { "The routing service returned no usable route geometry" }
        alternatives
    }

    override suspend fun roadName(coordinate: Coordinate): String = withContext(Dispatchers.IO) {
        val response = nominatim.reverse(latitude = coordinate.latitude, longitude = coordinate.longitude)
        val address = response.address
        val road = address?.road?.takeIf(String::isNotBlank)
        val locality = listOfNotNull(
            address?.village,
            address?.town,
            address?.city,
            address?.suburb,
            address?.county
        ).firstOrNull(String::isNotBlank)
        listOfNotNull(road, locality).distinct().joinToString(", ").ifBlank {
            response.displayName?.split(",")?.take(2)?.map(String::trim)?.filter(String::isNotBlank)
                ?.joinToString(", ").orEmpty()
        }
    }

    private fun buildInstruction(type: String, modifier: String, exit: Int?, road: String): String {
        val normalizedType = type.lowercase(Locale.ROOT)
        val direction = when (normalizedType) {
            "roundabout", "rotary", "roundabout turn" ->
                "enter the roundabout${exit?.let { " and take exit $it" }.orEmpty()}"
            "on ramp" -> "take the highway ramp"
            "off ramp" -> "take the highway exit"
            "merge" -> "merge"
            else -> when (modifier.lowercase(Locale.ROOT)) {
                "left" -> "turn left"
                "right" -> "turn right"
                "slight left" -> "bear left"
                "slight right" -> "bear right"
                "sharp left" -> "take a sharp left"
                "sharp right" -> "take a sharp right"
                "straight" -> "continue straight"
                "uturn" -> "make a U-turn"
                else -> when (normalizedType) {
                    "depart" -> "start driving"
                    "arrive" -> "you have arrived"
                    "fork" -> "take the $modifier fork"
                    "end of road" -> "at the end of the road, turn $modifier"
                    else -> "continue"
                }
            }
        }
        val roadText = road.takeIf(String::isNotBlank)?.let { " onto $it" }.orEmpty()
        return (direction + roadText).replaceFirstChar { it.uppercase() }
    }
}
