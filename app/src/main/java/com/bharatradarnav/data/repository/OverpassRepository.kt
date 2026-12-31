package com.bharatradarnav.data.repository

import com.google.gson.JsonObject
import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.NearbyPoi
import com.bharatradarnav.core.model.PoiCategory
import com.bharatradarnav.core.model.RadarKind
import com.bharatradarnav.core.model.RadarPoint
import com.bharatradarnav.core.math.NavigationMath
import com.bharatradarnav.data.remote.OverpassApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

class OverpassRepository(private val apis: List<OverpassApi>) {
    private suspend fun queryWithFallback(query: String): JsonObject {
        var lastError: Throwable? = null
        for (api in apis) {
            try {
                return api.query(query)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("No Overpass data endpoint is configured")
    }
    suspend fun radarAlongRoute(route: List<Coordinate>): List<RadarPoint> = withContext(Dispatchers.IO) {
        if (route.isEmpty()) return@withContext emptyList()
        val sampled = sample(route, 90)
        val aroundPath = sampled.joinToString(",") { "${it.latitude},${it.longitude}" }
        val query = """
            [out:json][timeout:25];
            (
              nwr["highway"="speed_camera"](around:140,$aroundPath);
              nwr["enforcement"="maxspeed"](around:140,$aroundPath);
              nwr["enforcement"="traffic_signals"](around:140,$aroundPath);
              nwr["highway"="traffic_signals"](around:140,$aroundPath);
              nwr["highway"="red_light_camera"](around:140,$aroundPath);
              nwr["traffic_calming"~"bump|hump|table"](around:140,$aroundPath);
              nwr["hazard"="pothole"](around:140,$aroundPath);
              nwr["highway"="construction"](around:140,$aroundPath);
              nwr["railway"="level_crossing"](around:140,$aroundPath);
              nwr["barrier"="road_block"](around:140,$aroundPath);
            );
            out center tags;
        """.trimIndent()
        parseRadar(queryWithFallback(query)).distinctBy {
            // Collapse node/way/relation duplicates at the same physical location.
            "${it.kind}:${(it.coordinate.latitude * 10000).toInt()}:${(it.coordinate.longitude * 10000).toInt()}"
        }
    }

    suspend fun nearbyPois(origin: Coordinate, category: PoiCategory, radiusMeters: Int = 3000): List<NearbyPoi> = withContext(Dispatchers.IO) {
        val filter = when (category) {
            PoiCategory.FUEL -> "nwr[\"amenity\"=\"fuel\"]"
            PoiCategory.FOOD -> "nwr[\"amenity\"~\"restaurant|fast_food|cafe\"]"
            PoiCategory.HOSPITAL -> "nwr[\"amenity\"~\"hospital|clinic\"]"
            PoiCategory.TOLL -> "nwr[\"barrier\"=\"toll_booth\"]"
            PoiCategory.ATM -> "nwr[\"amenity\"=\"atm\"]"
            PoiCategory.EV_CHARGING -> "nwr[\"amenity\"=\"charging_station\"]"
            PoiCategory.PARKING -> "nwr[\"amenity\"=\"parking\"]"
        }
        val query = """[out:json][timeout:20];($filter(around:$radiusMeters,${origin.latitude},${origin.longitude}););out center tags;"""
        parseElements(queryWithFallback(query)).mapNotNull { element ->
            val point = elementCoordinate(element) ?: return@mapNotNull null
            val tags = element.getAsJsonObject("tags")
            val name = tags?.get("name")?.asString?.takeIf(String::isNotBlank) ?: category.title
            NearbyPoi(
                id = element.get("id")?.asString ?: "${point.latitude}:${point.longitude}",
                name = name,
                category = category,
                coordinate = point,
                distanceMeters = NavigationMath.distanceMeters(origin, point)
            )
        }.sortedBy { it.distanceMeters }.take(40)
    }

    suspend fun speedLimitNear(origin: Coordinate): Int? = withContext(Dispatchers.IO) {
        val query = """[out:json][timeout:12];way[\"maxspeed\"](around:250,${origin.latitude},${origin.longitude});out center tags;"""
        parseElements(queryWithFallback(query)).mapNotNull { element ->
            val tags = element.getAsJsonObject("tags") ?: return@mapNotNull null
            val maxspeed = tags.get("maxspeed")?.asString ?: return@mapNotNull null
            val point = elementCoordinate(element) ?: return@mapNotNull null
            val number = Regex("\\d+").find(maxspeed)?.value?.toIntOrNull() ?: return@mapNotNull null
            val kmh = if (maxspeed.contains("mph", ignoreCase = true)) (number * 1.60934).toInt() else number
            Triple(point, kmh, NavigationMath.distanceMeters(origin, point))
        }.minByOrNull { it.third }?.second
    }

    private fun parseRadar(json: JsonObject): List<RadarPoint> = parseElements(json).mapNotNull { element ->
        val point = elementCoordinate(element) ?: return@mapNotNull null
        val tags = element.getAsJsonObject("tags") ?: return@mapNotNull null
        val highway = tags.stringTag("highway")
        val enforcement = tags.stringTag("enforcement")
        val kind = when {
            highway == "speed_camera" || enforcement == "maxspeed" -> RadarKind.SPEED_CAMERA
            highway == "red_light_camera" -> RadarKind.RED_LIGHT_CAMERA
            highway == "traffic_signals" || enforcement == "traffic_signals" -> RadarKind.TRAFFIC_SIGNAL
            tags.stringTag("traffic_calming") in setOf("bump", "hump", "table") -> RadarKind.SPEED_BUMP
            tags.stringTag("hazard") == "pothole" -> RadarKind.POTHOLE
            highway == "construction" -> RadarKind.ROADWORK
            tags.stringTag("railway") == "level_crossing" -> RadarKind.RAILWAY_CROSSING
            tags.stringTag("barrier") == "road_block" -> RadarKind.ROAD_CLOSED
            else -> return@mapNotNull null
        }
        RadarPoint(
            id = element.get("id")?.asString ?: "${point.latitude}:${point.longitude}",
            coordinate = point,
            kind = kind,
            label = when (kind) {
                RadarKind.SPEED_CAMERA -> "Speed camera"
                RadarKind.RED_LIGHT_CAMERA -> "Red-light camera"
                RadarKind.TRAFFIC_SIGNAL -> "Traffic signal"
                RadarKind.SPEED_BUMP -> "Speed breaker"
                RadarKind.POTHOLE -> "Pothole"
                RadarKind.ROADWORK -> "Roadwork"
                RadarKind.RAILWAY_CROSSING -> "Railway crossing"
                RadarKind.ROAD_CLOSED -> "Road closure"
                else -> "Road alert"
            }
        )
    }

    private fun parseElements(json: JsonObject) = json.getAsJsonArray("elements")?.mapNotNull { it.asJsonObject } ?: emptyList()

    private fun elementCoordinate(element: JsonObject): Coordinate? {
        val center = element.getAsJsonObject("center")
        val lat = element.get("lat")?.takeIf { it.isJsonPrimitive }?.asDouble ?: center?.get("lat")?.asDouble
        val lon = element.get("lon")?.takeIf { it.isJsonPrimitive }?.asDouble ?: center?.get("lon")?.asDouble
        if (lat == null || lon == null) return null
        val point = Coordinate(lat, lon)
        return point.takeIf(Coordinate::isValid)
    }

    private fun sample(points: List<Coordinate>, maxCount: Int): List<Coordinate> {
        if (points.size <= maxCount) return points
        val step = (points.size - 1).toDouble() / (maxCount - 1).toDouble()
        return (0 until maxCount).map { points[(it * step).toInt()] }
    }

    private fun JsonObject.stringTag(key: String): String? = get(key)?.takeIf { it.isJsonPrimitive }?.asString
}
