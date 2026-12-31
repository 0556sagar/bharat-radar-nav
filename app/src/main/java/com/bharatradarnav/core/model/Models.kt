package com.bharatradarnav.core.model

import kotlin.math.roundToInt

data class Coordinate(val latitude: Double, val longitude: Double) {
    fun isValid(): Boolean = latitude in -90.0..90.0 && longitude in -180.0..180.0
}

data class LocationFix(
    val coordinate: Coordinate,
    val speedKmh: Double,
    val bearingDegrees: Double,
    val accuracyMeters: Float,
    val recordedAt: Long
)

data class NavigationStep(
    val instruction: String,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val coordinate: Coordinate,
    val roadName: String
)

data class RoutePlan(
    val coordinates: List<Coordinate>,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val steps: List<NavigationStep>
)

data class PlaceResult(
    val title: String,
    val subtitle: String,
    val coordinate: Coordinate,
    val distanceMeters: Double = Double.POSITIVE_INFINITY
) {
    val displayName: String get() = listOf(title, subtitle).filter { it.isNotBlank() }.joinToString(", ")
}

enum class RadarKind { SPEED_CAMERA, RED_LIGHT_CAMERA, POLICE_STATION, TRAFFIC_SIGNAL, SPEED_LIMIT, SPEED_BUMP, POTHOLE, ROADWORK, RAILWAY_CROSSING, ROAD_CLOSED }

data class RadarPoint(
    val id: String,
    val coordinate: Coordinate,
    val kind: RadarKind,
    val label: String,
    val speedLimitKmh: Int? = null
)

enum class ReportType(val title: String, val icon: String, val alertable: Boolean) {
    POLICE_CHECK("Police checking / Nakabandi", "🚓", true),
    SPEED_CAMERA("Speed camera / Interceptor", "📸", true),
    RED_LIGHT_CAMERA("Red-light camera", "🚦", true),
    ROADBLOCK("Roadblock", "🚧", true),
    ACCIDENT("Accident / Heavy traffic", "🚨", true),
    POTHOLE("Pothole", "🕳️", false),
    SPEED_BREAKER("Speed breaker", "〰️", false),
    TRAFFIC_JAM("Traffic jam", "🚗", true),
    ROAD_CLOSED("Road closed", "⛔", true),
    OBJECT_ON_ROAD("Object on road", "⚠️", true),
    BAD_WEATHER("Bad weather", "🌧️", true),
    SHARP_TURN("Sharp turn", "↪️", false),
    ANIMAL_ON_ROAD("Animal on road", "🐄", true)
}

data class RoadReport(
    val id: String,
    val type: ReportType,
    val coordinate: Coordinate,
    val createdAt: Long,
    val confirmations: Int,
    val active: Boolean
)

enum class PoiCategory(val title: String, val icon: String, val overpassFilter: String) {
    FUEL("Petrol", "⛽", "node[\"amenity\"=\"fuel\"]"),
    FOOD("Food / Dhaba", "🍽️", "node[\"amenity\"~\"restaurant|fast_food|cafe\"]"),
    HOSPITAL("Hospital", "🏥", "node[\"amenity\"=\"hospital\"]"),
    TOLL("Toll", "🛣️", "node[\"barrier\"=\"toll_booth\"]"),
    ATM("ATM", "🏧", "node[\"amenity\"=\"atm\"]"),
    EV_CHARGING("EV charging", "⚡", "node[\"amenity\"=\"charging_station\"]"),
    PARKING("Parking", "🅿️", "node[\"amenity\"=\"parking\"]")
}

enum class MapTheme(val label: String) { DAY("Day"), NIGHT("Night"), TERRAIN("Terrain") }

data class NearbyPoi(val id: String, val name: String, val category: PoiCategory, val coordinate: Coordinate, val distanceMeters: Double)

data class NavigationAlert(
    val id: String,
    val message: String,
    val distanceMeters: Double,
    val isReport: Boolean,
    val reportId: String? = null,
    val coordinate: Coordinate? = null
) {
    val roundedDistance: Int get() = (distanceMeters / 10.0).roundToInt() * 10
}
