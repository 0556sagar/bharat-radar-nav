package com.bharatradarnav.feature.navigation

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bharatradarnav.app.AppContainer
import com.bharatradarnav.core.location.LocationBus
import com.bharatradarnav.core.math.NavigationMath
import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.LocationFix
import com.bharatradarnav.core.model.MapTheme
import com.bharatradarnav.core.model.NavigationAlert
import com.bharatradarnav.core.model.NavigationStep
import com.bharatradarnav.core.model.NearbyPoi
import com.bharatradarnav.core.model.PoiCategory
import com.bharatradarnav.core.model.PlaceResult
import com.bharatradarnav.core.model.RadarKind
import com.bharatradarnav.core.model.RadarPoint
import com.bharatradarnav.core.model.ReportType
import com.bharatradarnav.core.model.RoadReport
import com.bharatradarnav.core.model.RoutePlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

data class NavigationUiState(
    val location: LocationFix? = null,
    val isTracking: Boolean = false,
    val isNavigationActive: Boolean = false,
    val route: RoutePlan? = null,
    val routeOptions: List<RoutePlan> = emptyList(),
    val origin: PlaceResult? = null,
    val originQuery: String = "",
    val originSuggestions: List<PlaceResult> = emptyList(),
    val isSearchingOrigin: Boolean = false,
    val routeOriginCoordinate: Coordinate? = null,
    val destination: PlaceResult? = null,
    val searchQuery: String = "",
    val suggestions: List<PlaceResult> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val isRouting: Boolean = false,
    val errorMessage: String? = null,
    val currentRoad: String = "Finding current road…",
    val speedLimitKmh: Int? = null,
    val mapTheme: MapTheme = MapTheme.DAY,
    val followLocation: Boolean = true,
    val radarPoints: List<RadarPoint> = emptyList(),
    val reports: List<RoadReport> = emptyList(),
    val nearbyPois: List<NearbyPoi> = emptyList(),
    val selectedPoiCategory: PoiCategory? = null,
    val remainingDistanceMeters: Double = 0.0,
    val remainingSeconds: Double = 0.0,
    val nextStep: NavigationStep? = null,
    val nextStepDistanceMeters: Double = 0.0,
    val voiceMessage: String? = null,
    val voiceEventToken: Long = 0L,
    val activeAlert: NavigationAlert? = null
)

private data class AlertCandidate(
    val id: String,
    val distanceMeters: Double,
    val label: String,
    val coordinate: Coordinate,
    val reportId: String? = null
)

class NavigationViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val mutableState = MutableStateFlow(NavigationUiState())
    val uiState: StateFlow<NavigationUiState> = mutableState.asStateFlow()

    private var searchJob: Job? = null
    private var originSearchJob: Job? = null
    private var roadLookupJob: Job? = null
    private var speedLookupJob: Job? = null
    private var routeJob: Job? = null
    private var radarJob: Job? = null
    private var poiJob: Job? = null
    private var lastRoadLookupAt = 0L
    private var lastSpeedLookupAt = 0L
    private var lastOffRouteRecalculationAt = 0L
    private var nextStepIndex = 0
    private var lastAnnouncedStepIndex = -1
    private var lastAnnouncedThreshold = Int.MAX_VALUE
    private val dismissedAlerts = mutableMapOf<String, Long>()
    private var lastAlertId: String? = null
    private var lastAlertThreshold = Int.MAX_VALUE

    init {
        viewModelScope.launch {
            LocationBus.location.collectLatest { fix ->
                if (fix != null) {
                    onLocationUpdated(fix)
                } else {
                    mutableState.value = mutableState.value.copy(
                        location = null,
                        speedLimitKmh = null,
                        activeAlert = null
                    )
                }
            }
        }
        viewModelScope.launch {
            LocationBus.isTracking.collectLatest { tracking ->
                mutableState.value = mutableState.value.copy(isTracking = tracking)
            }
        }
        viewModelScope.launch {
            container.reportsRepository.observeActive().collectLatest { reports ->
                mutableState.value = mutableState.value.copy(reports = reports)
                updateProximityAlert(mutableState.value.location)
            }
        }
        viewModelScope.launch {
            container.recentSearchStore.recentSearches.collectLatest { searches ->
                mutableState.value = mutableState.value.copy(recentSearches = searches)
            }
        }
    }

    fun onOriginQueryChanged(query: String) {
        mutableState.value = mutableState.value.copy(
            originQuery = query,
            origin = null,
            originSuggestions = if (query.length < 3) emptyList() else mutableState.value.originSuggestions,
            route = null,
            routeOptions = emptyList(),
            routeOriginCoordinate = null,
            isRouting = false,
            errorMessage = null
        )
        originSearchJob?.cancel()
        if (query.trim().length < 3) {
            mutableState.value = mutableState.value.copy(isSearchingOrigin = false)
            return
        }
        originSearchJob = viewModelScope.launch {
            delay(450L)
            mutableState.value = mutableState.value.copy(isSearchingOrigin = true)
            runCatching {
                container.navigationRepository.searchPlaces(
                    query,
                    mutableState.value.location?.coordinate
                )
            }.onSuccess { results ->
                mutableState.value = mutableState.value.copy(
                    originSuggestions = results,
                    isSearchingOrigin = false,
                    errorMessage = if (results.isEmpty()) "No matching start locations found" else null
                )
            }.onFailure { error ->
                mutableState.value = mutableState.value.copy(
                    originSuggestions = emptyList(),
                    isSearchingOrigin = false,
                    errorMessage = friendlyError(error)
                )
            }
        }
    }

    fun chooseOrigin(place: PlaceResult) {
        originSearchJob?.cancel()
        val state = mutableState.value
        mutableState.value = state.copy(
            origin = place,
            originQuery = place.displayName,
            originSuggestions = emptyList(),
            isSearchingOrigin = false,
            route = null,
            routeOptions = emptyList(),
            errorMessage = null
        )
        if (state.destination != null) calculateRoute(place.coordinate, state.destination)
    }

    fun chooseManualOrigin(coordinate: Coordinate) {
        if (!coordinate.isValid()) {
            mutableState.value = mutableState.value.copy(errorMessage = "Invalid start coordinates.")
            return
        }
        chooseOrigin(
            PlaceResult(
                title = "Pinned start",
                subtitle = "%.6f, %.6f".format(Locale.US, coordinate.latitude, coordinate.longitude),
                coordinate = coordinate
            )
        )
    }

    fun chooseManualDestination(coordinate: Coordinate) {
        if (!coordinate.isValid()) {
            mutableState.value = mutableState.value.copy(errorMessage = "Invalid destination coordinates.")
            return
        }
        chooseDestination(
            PlaceResult(
                title = "Pinned destination",
                subtitle = "%.6f, %.6f".format(Locale.US, coordinate.latitude, coordinate.longitude),
                coordinate = coordinate
            )
        )
    }

    fun useMyLocationAsOrigin() {
        originSearchJob?.cancel()
        val state = mutableState.value
        mutableState.value = state.copy(
            origin = null,
            originQuery = "",
            originSuggestions = emptyList(),
            isSearchingOrigin = false,
            route = null,
            routeOptions = emptyList(),
            routeOriginCoordinate = null,
            errorMessage = null
        )
        val destination = state.destination
        if (destination != null) {
            val fix = state.location
            if (fix == null) {
                mutableState.value = mutableState.value.copy(
                    errorMessage = "Waiting for GPS. Allow location access to use My location as the start."
                )
            } else {
                calculateRoute(fix.coordinate, destination)
            }
        }
    }

    fun swapLocations() {
        val state = mutableState.value
        val oldDestination = state.destination ?: return
        val oldOrigin = state.origin ?: state.location?.let { fix ->
            PlaceResult("My location", state.currentRoad, fix.coordinate)
        } ?: return
        val newOrigin = oldDestination
        val newDestination = oldOrigin
        mutableState.value = state.copy(
            origin = newOrigin,
            originQuery = newOrigin.displayName,
            originSuggestions = emptyList(),
            destination = newDestination,
            searchQuery = newDestination.displayName,
            suggestions = emptyList(),
            route = null,
            routeOptions = emptyList(),
            routeOriginCoordinate = null,
            errorMessage = null
        )
        calculateRoute(newOrigin.coordinate, newDestination)
    }

    fun onSearchQueryChanged(query: String) {
        val current = mutableState.value
        val keepsSelectedDestination = current.destination?.displayName == query
        mutableState.value = current.copy(
            searchQuery = query,
            destination = current.destination.takeIf { keepsSelectedDestination },
            route = current.route.takeIf { keepsSelectedDestination },
            routeOptions = if (keepsSelectedDestination) current.routeOptions else emptyList(),
            routeOriginCoordinate = if (keepsSelectedDestination) current.routeOriginCoordinate else null,
            isRouting = if (keepsSelectedDestination) current.isRouting else false,
            errorMessage = null,
            suggestions = if (query.length < 3) emptyList() else current.suggestions
        )
        searchJob?.cancel()
        if (query.trim().length < 3) {
            mutableState.value = mutableState.value.copy(isSearching = false)
            return
        }
        searchJob = viewModelScope.launch {
            delay(450L)
            mutableState.value = mutableState.value.copy(isSearching = true)
            runCatching {
                container.navigationRepository.searchPlaces(
                    query,
                    mutableState.value.origin?.coordinate ?: mutableState.value.location?.coordinate
                )
            }
                .onSuccess { results ->
                    mutableState.value = mutableState.value.copy(
                        suggestions = results,
                        isSearching = false,
                        errorMessage = if (results.isEmpty()) "No matching places found" else null
                    )
                }
                .onFailure { error ->
                    mutableState.value = mutableState.value.copy(
                        suggestions = emptyList(),
                        isSearching = false,
                        errorMessage = friendlyError(error)
                    )
                }
        }
    }

    fun useRecentSearch(value: String) = onSearchQueryChanged(value)

    fun chooseDestination(place: PlaceResult) {
        searchJob?.cancel()
        val state = mutableState.value
        mutableState.value = state.copy(
            searchQuery = place.displayName,
            suggestions = emptyList(),
            destination = place,
            isSearching = false,
            errorMessage = null
        )
        viewModelScope.launch { container.recentSearchStore.record(place.displayName) }
        val origin = state.origin?.coordinate ?: state.location?.coordinate
        if (origin == null) {
            mutableState.value = mutableState.value.copy(
                errorMessage = "Waiting for GPS fix. Choose a start location or allow location access."
            )
            return
        }
        calculateRoute(origin, place)
    }

    fun calculateRoute(origin: Coordinate, destination: PlaceResult) {
        routeJob?.cancel()
        routeJob = viewModelScope.launch {
            mutableState.value = mutableState.value.copy(
                isRouting = true,
                routeOriginCoordinate = origin,
                radarPoints = emptyList(),
                activeAlert = null,
                errorMessage = null
            )
            runCatching { container.navigationRepository.routeAlternatives(origin, destination.coordinate) }
                .onSuccess { routes ->
                    val route = routes.firstOrNull() ?: throw IllegalStateException("No usable route was returned")
                    nextStepIndex = 0
                    lastAnnouncedStepIndex = -1
                    lastAnnouncedThreshold = Int.MAX_VALUE
                    mutableState.value = mutableState.value.copy(
                        route = route,
                        routeOptions = routes,
                        followLocation = !mutableState.value.isNavigationActive,
                        isRouting = false,
                        remainingDistanceMeters = route.distanceMeters,
                        remainingSeconds = route.durationSeconds,
                        nextStep = route.steps.firstOrNull(),
                        nextStepDistanceMeters = route.steps.firstOrNull()?.let { NavigationMath.distanceMeters(origin, it.coordinate) } ?: 0.0,
                        activeAlert = null
                    )
                    loadRadar(route.coordinates)
                }
                .onFailure { error ->
                    mutableState.value = mutableState.value.copy(
                        isRouting = false,
                        errorMessage = "Could not calculate a driving route: ${friendlyError(error)}"
                    )
                }
        }
    }

    fun selectRoute(index: Int) {
        val state = mutableState.value
        val selected = state.routeOptions.getOrNull(index) ?: return
        nextStepIndex = 0
        lastAnnouncedStepIndex = -1
        lastAnnouncedThreshold = Int.MAX_VALUE
        mutableState.value = state.copy(
            route = selected,
            remainingDistanceMeters = selected.distanceMeters,
            remainingSeconds = selected.durationSeconds,
            nextStep = selected.steps.firstOrNull(),
            nextStepDistanceMeters = selected.steps.firstOrNull()?.let {
                (state.routeOriginCoordinate ?: state.location?.coordinate)?.let { start ->
                    NavigationMath.distanceMeters(start, it.coordinate)
                }
            } ?: 0.0,
            activeAlert = null,
            followLocation = !state.isNavigationActive
        )
        loadRadar(selected.coordinates)
    }

    private fun loadRadar(route: List<Coordinate>) {
        radarJob?.cancel()
        radarJob = viewModelScope.launch {
            runCatching { container.overpassRepository.radarAlongRoute(route) }
                .onSuccess { points ->
                    mutableState.value = mutableState.value.copy(radarPoints = points)
                    updateProximityAlert(mutableState.value.location)
                }
                .onFailure {
                    mutableState.value = mutableState.value.copy(
                        errorMessage = "Route loaded. Camera data is temporarily unavailable."
                    )
                }
        }
    }

    private fun onLocationUpdated(fix: LocationFix) {
        val old = mutableState.value
        val route = old.route
        val remaining = route?.let { NavigationMath.remainingDistanceMeters(fix.coordinate, it.coordinates) } ?: 0.0
        val remainingSeconds = if (route != null && route.distanceMeters > 0.0) {
            route.durationSeconds * (remaining / route.distanceMeters).coerceIn(0.0, 1.0)
        } else 0.0
        mutableState.value = old.copy(
            location = fix,
            remainingDistanceMeters = remaining,
            remainingSeconds = remainingSeconds
        )
        if (route != null && old.isNavigationActive) updateNextTurn(fix, route.steps)
        updateProximityAlert(fix)

        if (route == null && old.destination != null && !old.isRouting && old.originQuery.isBlank()) {
            calculateRoute(old.origin?.coordinate ?: fix.coordinate, old.destination)
        }

        val now = System.currentTimeMillis()
        if (now - lastRoadLookupAt >= 20_000L) {
            lastRoadLookupAt = now
            roadLookupJob?.cancel()
            roadLookupJob = viewModelScope.launch {
                runCatching { container.navigationRepository.roadName(fix.coordinate) }
                    .onSuccess { name ->
                        if (name.isNotBlank()) mutableState.value = mutableState.value.copy(currentRoad = name)
                    }
            }
        }
        if (now - lastSpeedLookupAt >= 45_000L) {
            lastSpeedLookupAt = now
            speedLookupJob?.cancel()
            speedLookupJob = viewModelScope.launch {
                runCatching { container.overpassRepository.speedLimitNear(fix.coordinate) }
                    .onSuccess { limit ->
                        // Ignore stale responses if the user has moved substantially since the lookup began.
                        val latest = mutableState.value.location?.coordinate
                        if (latest != null && NavigationMath.distanceMeters(fix.coordinate, latest) < 500.0) {
                            mutableState.value = mutableState.value.copy(speedLimitKmh = limit)
                        }
                    }
            }
        }
        if (route != null && old.destination != null && old.isNavigationActive && now - lastOffRouteRecalculationAt > 15_000L) {
            val offRouteDistance = NavigationMath.distanceToPolyline(fix.coordinate, route.coordinates)
            if (offRouteDistance > 65.0) {
                lastOffRouteRecalculationAt = now
                // Once guidance is active, rerouting always starts from the live GPS fix.
                calculateRoute(fix.coordinate, old.destination)
            }
        }
    }

    private fun updateNextTurn(fix: LocationFix, steps: List<NavigationStep>) {
        if (steps.isEmpty()) return
        while (nextStepIndex < steps.size &&
            NavigationMath.distanceMeters(fix.coordinate, steps[nextStepIndex].coordinate) < 25.0) {
            nextStepIndex++
            lastAnnouncedStepIndex = -1
            lastAnnouncedThreshold = Int.MAX_VALUE
        }
        val step = steps.getOrNull(nextStepIndex) ?: run {
            mutableState.value = mutableState.value.copy(nextStep = null, nextStepDistanceMeters = 0.0)
            return
        }
        val distance = NavigationMath.distanceMeters(fix.coordinate, step.coordinate)
        val rounded = (distance / 10.0).roundToInt() * 10
        val threshold = when {
            distance <= 45.0 -> 40
            distance <= 160.0 -> 150
            distance <= 520.0 -> 500
            else -> Int.MAX_VALUE
        }
        if (threshold != Int.MAX_VALUE &&
            (nextStepIndex != lastAnnouncedStepIndex || threshold < lastAnnouncedThreshold)) {
            val phrase = when (threshold) {
                500 -> "In about 500 meters, ${step.instruction}"
                150 -> "In 150 meters, ${step.instruction}"
                else -> step.instruction
            }
            val state = mutableState.value
            mutableState.value = state.copy(voiceMessage = phrase, voiceEventToken = state.voiceEventToken + 1)
            lastAnnouncedStepIndex = nextStepIndex
            lastAnnouncedThreshold = threshold
        }
        mutableState.value = mutableState.value.copy(
            nextStep = step,
            nextStepDistanceMeters = distance
        )
    }

    private fun updateProximityAlert(fix: LocationFix?) {
        if (fix == null) return
        val state = mutableState.value
        if (fix.accuracyMeters.isFinite() && fix.accuracyMeters > 80f) return
        fun isAhead(point: Coordinate): Boolean {
            if (fix.speedKmh < 8.0) return true
            val lat1 = Math.toRadians(fix.coordinate.latitude)
            val lat2 = Math.toRadians(point.latitude)
            val dLon = Math.toRadians(point.longitude - fix.coordinate.longitude)
            val y = kotlin.math.sin(dLon) * kotlin.math.cos(lat2)
            val x = kotlin.math.cos(lat1) * kotlin.math.sin(lat2) -
                kotlin.math.sin(lat1) * kotlin.math.cos(lat2) * kotlin.math.cos(dLon)
            val bearingToPoint = (Math.toDegrees(kotlin.math.atan2(y, x)) + 360.0) % 360.0
            val difference = kotlin.math.abs(((bearingToPoint - fix.bearingDegrees + 540.0) % 360.0) - 180.0)
            val routeCorridorOk = state.route?.let { activeRoute ->
                NavigationMath.distanceToPolyline(point, activeRoute.coordinates) <= 120.0
            } ?: true
            return difference <= 105.0 && routeCorridorOk
        }
        val candidates = buildList {
            state.radarPoints.filter {
                it.kind in setOf(
                    RadarKind.SPEED_CAMERA, RadarKind.RED_LIGHT_CAMERA,
                    RadarKind.SPEED_BUMP, RadarKind.POTHOLE, RadarKind.ROADWORK,
                    RadarKind.RAILWAY_CROSSING, RadarKind.ROAD_CLOSED
                )
            }.forEach { point ->
                    val distance = NavigationMath.distanceMeters(fix.coordinate, point.coordinate)
                    if (distance <= 500.0 && isAhead(point.coordinate)) {
                        add(AlertCandidate(point.id, distance, point.label, point.coordinate))
                    }
                }
            state.reports.filter { it.active && it.type.alertable }.forEach { report ->
                val distance = NavigationMath.distanceMeters(fix.coordinate, report.coordinate)
                if (distance <= 500.0 && isAhead(report.coordinate)) {
                    add(AlertCandidate(report.id, distance, report.type.title, report.coordinate, report.id))
                }
            }
        }
        val now = System.currentTimeMillis()
        val nearest = candidates
            .filter { (dismissedAlerts[it.id] ?: 0L) <= now }
            .sortedBy { it.distanceMeters }
            .distinctBy { "${(it.coordinate.latitude * 5000).toInt()}:${(it.coordinate.longitude * 5000).toInt()}" }
            .firstOrNull()
        if (nearest == null) {
            mutableState.value = state.copy(activeAlert = null)
            lastAlertId = null
            lastAlertThreshold = Int.MAX_VALUE
            return
        }
        val id = nearest.id
        val distance = nearest.distanceMeters
        val label = nearest.label
        val report = nearest.reportId?.let { reportId -> state.reports.firstOrNull { it.id == reportId } }
        val message = when {
            label.contains("police", ignoreCase = true) -> "Warning! Police checking ahead in ${distance.roundToInt()} meters"
            label.contains("speed camera", ignoreCase = true) -> "Warning! Speed camera ahead in ${distance.roundToInt()} meters"
            label.contains("red-light", ignoreCase = true) -> "Warning! Red-light camera ahead in ${distance.roundToInt()} meters"
            label.contains("breaker", ignoreCase = true) -> "Caution! Speed breaker ahead in ${distance.roundToInt()} meters"
            label.contains("pothole", ignoreCase = true) -> "Caution! Pothole reported ahead in ${distance.roundToInt()} meters"
            label.contains("roadwork", ignoreCase = true) -> "Caution! Roadwork ahead in ${distance.roundToInt()} meters"
            label.contains("railway", ignoreCase = true) -> "Caution! Railway crossing ahead in ${distance.roundToInt()} meters"
            label.contains("closure", ignoreCase = true) -> "Caution! Road closure reported ahead in ${distance.roundToInt()} meters"
            else -> "Warning! Road alert ahead in ${distance.roundToInt()} meters"
        }
        mutableState.value = state.copy(
            activeAlert = NavigationAlert(
                id = id,
                message = message,
                distanceMeters = distance,
                isReport = report != null,
                reportId = report?.id,
                coordinate = nearest.coordinate
            )
        )
        val threshold = when {
            distance <= 50.0 -> 50
            distance <= 200.0 -> 200
            else -> 500
        }
        if (lastAlertId != id || threshold < lastAlertThreshold) {
            val speech = when {
                label.contains("police", ignoreCase = true) -> "Warning! Police checking ahead in $threshold meters"
                label.contains("speed camera", ignoreCase = true) -> "Warning! Speed camera ahead in $threshold meters"
                label.contains("red-light", ignoreCase = true) -> "Warning! Red-light camera ahead in $threshold meters"
                label.contains("breaker", ignoreCase = true) -> "Caution! Speed breaker ahead in $threshold meters"
                label.contains("pothole", ignoreCase = true) -> "Caution! Pothole reported ahead in $threshold meters"
                label.contains("roadwork", ignoreCase = true) -> "Caution! Roadwork ahead in $threshold meters"
                label.contains("railway", ignoreCase = true) -> "Caution! Railway crossing ahead in $threshold meters"
                label.contains("closure", ignoreCase = true) -> "Caution! Road closure reported ahead in $threshold meters"
                else -> "Warning! Road alert ahead in $threshold meters"
            }
            val fresh = mutableState.value
            mutableState.value = fresh.copy(voiceMessage = speech, voiceEventToken = fresh.voiceEventToken + 1)
            lastAlertId = id
            lastAlertThreshold = threshold
        }
    }

    fun acknowledgeAlert(stillThere: Boolean) {
        val alert = mutableState.value.activeAlert ?: return
        viewModelScope.launch {
            val dismissedUntil = System.currentTimeMillis() + if (stillThere) 120_000L else 30 * 60_000L
            if (alert.reportId != null) {
                if (stillThere) container.reportsRepository.stillThere(alert.reportId)
                else container.reportsRepository.cleared(alert.reportId)
            } else if (stillThere) {
                val type = when {
                    alert.message.contains("police", ignoreCase = true) -> ReportType.POLICE_CHECK
                    alert.message.contains("red-light", ignoreCase = true) -> ReportType.RED_LIGHT_CAMERA
                    else -> ReportType.SPEED_CAMERA
                }
                val confirmed = alert.coordinate?.let { container.reportsRepository.create(type, it) }
                confirmed?.let { dismissedAlerts[it.id] = dismissedUntil }
            }
            dismissedAlerts[alert.id] = dismissedUntil
            mutableState.value = mutableState.value.copy(activeAlert = null)
            lastAlertId = null
            lastAlertThreshold = Int.MAX_VALUE
        }
    }

    fun createReport(type: ReportType) {
        val coordinate = mutableState.value.location?.coordinate ?: run {
            mutableState.value = mutableState.value.copy(errorMessage = "GPS location is not ready. Report was not saved.")
            return
        }
        viewModelScope.launch {
            runCatching { container.reportsRepository.create(type, coordinate) }
                .onSuccess {
                    mutableState.value = mutableState.value.copy(errorMessage = "${type.title} reported on this device")
                    updateProximityAlert(mutableState.value.location)
                }
                .onFailure { mutableState.value = mutableState.value.copy(errorMessage = "Could not save report") }
        }
    }

    fun loadNearby(category: PoiCategory) {
        val coordinate = mutableState.value.location?.coordinate ?: return
        poiJob?.cancel()
        mutableState.value = mutableState.value.copy(selectedPoiCategory = category, nearbyPois = emptyList())
        poiJob = viewModelScope.launch {
            runCatching { container.overpassRepository.nearbyPois(coordinate, category) }
                .onSuccess { pois -> mutableState.value = mutableState.value.copy(nearbyPois = pois) }
                .onFailure { mutableState.value = mutableState.value.copy(errorMessage = "Nearby places are temporarily unavailable") }
        }
    }

    fun startNavigation() {
        val state = mutableState.value
        val route = state.route
        if (route == null) {
            mutableState.value = state.copy(errorMessage = "Select a destination and wait for the route first.")
            return
        }
        val selectedOrigin = state.origin
        val currentFix = state.location
        if (selectedOrigin != null && currentFix == null) {
            mutableState.value = state.copy(
                errorMessage = "Waiting for a GPS fix. Navigation can start when your current location is available."
            )
            return
        }
        if (selectedOrigin != null && currentFix != null &&
            NavigationMath.distanceMeters(currentFix.coordinate, selectedOrigin.coordinate) > 500.0
        ) {
            mutableState.value = state.copy(
                errorMessage = "Your selected start is over 500 m from your GPS location. Choose My location to start turn-by-turn navigation."
            )
            return
        }
        nextStepIndex = 0
        lastAnnouncedStepIndex = -1
        lastAnnouncedThreshold = Int.MAX_VALUE
        mutableState.value = state.copy(
            isNavigationActive = true,
            followLocation = true,
            errorMessage = null,
            nextStep = route.steps.firstOrNull()
        )
        state.location?.let { updateNextTurn(it, route.steps) }
    }

    fun stopNavigation() {
        mutableState.value = mutableState.value.copy(
            isNavigationActive = false,
            nextStep = null,
            nextStepDistanceMeters = 0.0,
            activeAlert = null,
            voiceMessage = null
        )
        lastAlertId = null
        lastAlertThreshold = Int.MAX_VALUE
    }

    fun changeTheme(theme: MapTheme) {
        mutableState.value = mutableState.value.copy(mapTheme = theme)
    }

    fun toggleFollowLocation() {
        mutableState.value = mutableState.value.copy(followLocation = !mutableState.value.followLocation)
    }

    fun clearError() {
        mutableState.value = mutableState.value.copy(errorMessage = null)
    }

    private fun friendlyError(error: Throwable): String = when (error) {
        is java.io.IOException -> "Network unavailable. Check your connection and try again."
        else -> error.message?.takeIf(String::isNotBlank) ?: "Something went wrong. Please try again."
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(NavigationViewModel::class.java)) {
                return NavigationViewModel(application, container) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
