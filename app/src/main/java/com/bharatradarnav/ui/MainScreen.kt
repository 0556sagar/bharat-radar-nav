package com.bharatradarnav.ui

import android.Manifest
import android.content.pm.PackageManager
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.MapTheme
import com.bharatradarnav.core.model.PoiCategory
import com.bharatradarnav.core.model.ReportType
import com.bharatradarnav.core.model.RadarKind
import com.bharatradarnav.core.model.RadarPoint
import com.bharatradarnav.core.tts.NavigationSpeaker
import com.bharatradarnav.feature.navigation.NavigationUiState
import com.bharatradarnav.feature.navigation.NavigationViewModel
import com.bharatradarnav.service.LocationNavigationService
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: NavigationViewModel) {
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val speaker = remember { NavigationSpeaker(context) }
    DisposableEffect(speaker) {
        onDispose { speaker.close() }
    }
    var showReportDialog by remember { mutableStateOf(false) }
    var showCoordinateDialog by remember { mutableStateOf(false) }
    var coordinateText by remember { mutableStateOf("") }
    var coordinateTarget by remember { mutableStateOf(MapPickTarget.DESTINATION) }
    var mapPickTarget by remember { mutableStateOf<MapPickTarget?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showRadarLayer by remember { mutableStateOf(true) }
    var showReportsLayer by remember { mutableStateOf(true) }
    var showPoiLayer by remember { mutableStateOf(true) }
    var hindiVoice by remember {
        mutableStateOf(context.getSharedPreferences("bharat-nav-settings", 0).getBoolean("voice_hindi", false))
    }
    var vibrationAlertsEnabled by remember {
        mutableStateOf(context.getSharedPreferences("bharat-nav-settings", 0).getBoolean("vibration_alerts_enabled", true))
    }
    var voiceGuidanceEnabled by remember {
        mutableStateOf(context.getSharedPreferences("bharat-nav-settings", 0).getBoolean("voice_guidance_enabled", true))
    }
    var fuelMileage by remember {
        mutableStateOf(context.getSharedPreferences("bharat-nav-settings", 0).getFloat("fuel_mileage", 15f).toString())
    }
    var fuelPrice by remember {
        mutableStateOf(context.getSharedPreferences("bharat-nav-settings", 0).getFloat("fuel_price", 105f).toString())
    }
    var startNavigationAfterPermission by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val locationGranted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (locationGranted) {
            LocationNavigationService.start(context)
            if (startNavigationAfterPermission && ui.route != null) viewModel.startNavigation()
        }
        startNavigationAfterPermission = false
    }

    LaunchedEffect(voiceGuidanceEnabled) {
        speaker.setEnabled(voiceGuidanceEnabled)
    }
    LaunchedEffect(hindiVoice) {
        speaker.setLanguage(if (hindiVoice) "hi" else "en")
    }

    LaunchedEffect(ui.voiceEventToken) {
        ui.voiceMessage?.let { message ->
            if (ui.activeAlert != null) {
                speaker.warningBeep()
                if (vibrationAlertsEnabled) {
                    val vibrator = context.getSystemService(android.os.Vibrator::class.java)
                    vibrator?.vibrate(android.os.VibrationEffect.createOneShot(220L, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
                }
            }
            speaker.speak(message)
        }
    }
    val isOverSpeed = ui.speedLimitKmh?.let { (ui.location?.speedKmh ?: 0.0) > it + 5.0 } == true
    var wasOverSpeed by remember { mutableStateOf(false) }
    LaunchedEffect(isOverSpeed) {
        if (isOverSpeed && !wasOverSpeed) speaker.warningBeep()
        wasOverSpeed = isOverSpeed
    }

    Scaffold(contentWindowInsets = WindowInsets.navigationBars) { padding ->
        Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
            MapLibreMapView(
                location = ui.location,
                route = ui.route,
                nearbyPois = if (showPoiLayer) ui.nearbyPois else emptyList(),
                radarPoints = (if (showRadarLayer) ui.radarPoints else emptyList()) + (if (showReportsLayer) ui.reports.filter { it.active }.map { report ->
                    RadarPoint(
                        id = "local-${report.id}",
                        coordinate = report.coordinate,
                        kind = when (report.type) {
                            ReportType.SPEED_CAMERA -> RadarKind.SPEED_CAMERA
                            ReportType.RED_LIGHT_CAMERA -> RadarKind.RED_LIGHT_CAMERA
                            else -> RadarKind.POLICE_STATION
                        },
                        label = report.type.title
                    )
                } else emptyList()),
                mapTheme = ui.mapTheme,
                followLocation = ui.followLocation,
                modifier = Modifier.fillMaxSize(),
                onMapLongPress = { coordinate ->
                    val target = mapPickTarget
                    if (target == null) {
                        Toast.makeText(context, "Choose Pick start or Pick destination first", Toast.LENGTH_SHORT).show()
                    } else {
                        if (target == MapPickTarget.ORIGIN) viewModel.chooseManualOrigin(coordinate)
                        else viewModel.chooseManualDestination(coordinate)
                        mapPickTarget = null
                        Toast.makeText(context, "${if (target == MapPickTarget.ORIGIN) "Start" else "Destination"} pin selected", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RoutePlannerPanel(
                    ui = ui,
                    onOriginQuery = viewModel::onOriginQueryChanged,
                    onOriginSelect = viewModel::chooseOrigin,
                    onUseMyLocation = {
                        viewModel.useMyLocationAsOrigin()
                        if (ui.location == null) {
                            val required = buildList {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            val missing = required.filter {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }
                            if (missing.isEmpty()) LocationNavigationService.start(context)
                            else permissionLauncher.launch(missing.toTypedArray())
                        }
                    },
                    onDestinationQuery = viewModel::onSearchQueryChanged,
                    onDestinationSelect = { place ->
                        viewModel.chooseDestination(place)
                        if (ui.origin == null && ui.location == null) {
                            val required = buildList {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            val missing = required.filter {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }
                            if (missing.isEmpty()) LocationNavigationService.start(context)
                            else permissionLauncher.launch(missing.toTypedArray())
                        }
                    },
                    onRecent = viewModel::useRecentSearch,
                    onClearDestination = { viewModel.onSearchQueryChanged("") },
                    onSwap = viewModel::swapLocations
                )

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = { mapPickTarget = MapPickTarget.ORIGIN },
                        label = { Text(if (mapPickTarget == MapPickTarget.ORIGIN) "Long-press map: start" else "Pick start on map") }
                    )
                    AssistChip(
                        onClick = { mapPickTarget = MapPickTarget.DESTINATION },
                        label = { Text(if (mapPickTarget == MapPickTarget.DESTINATION) "Long-press map: destination" else "Pick destination on map") }
                    )
                    AssistChip(
                        onClick = { showCoordinateDialog = true },
                        label = { Text("Enter coordinates") }
                    )
                }

                if (ui.routeOptions.size > 1) {
                    RouteOptionsPanel(
                        routes = ui.routeOptions,
                        selectedIndex = ui.routeOptions.indexOf(ui.route).coerceAtLeast(0),
                        onSelect = viewModel::selectRoute
                    )
                }

                ui.nextStep?.let { step ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF123B75)),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(directionSymbol(step.instruction), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("In ${formatDistance(ui.nextStepDistanceMeters)}", color = Color(0xFFBBD2FF), fontSize = 12.sp)
                                Text(step.instruction, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2)
                                Text(step.roadName.ifBlank { "Next maneuver" }, color = Color(0xFFDCE7FF), fontSize = 12.sp)
                            }
                            Text("${(ui.nextStepDistanceMeters / 10).roundToInt() * 10} m", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                ui.activeAlert?.let { alert ->
                    WarningPanel(
                        message = alert.message,
                        distance = alert.roundedDistance,
                        onStillThere = { viewModel.acknowledgeAlert(true) },
                        onCleared = { viewModel.acknowledgeAlert(false) }
                    )
                }

                ui.errorMessage?.let { message ->
                    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(12.dp)) {
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(message, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer, fontSize = 12.sp)
                            IconButton(onClick = viewModel::clearError) { Icon(Icons.Default.Close, contentDescription = "Dismiss") }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(onClick = { showRadarLayer = !showRadarLayer }, label = { Text(if (showRadarLayer) "📷 Cameras ON" else "📷 Cameras OFF") })
                    AssistChip(onClick = { showReportsLayer = !showReportsLayer }, label = { Text(if (showReportsLayer) "⚠ Reports ON" else "⚠ Reports OFF") })
                    AssistChip(onClick = { showPoiLayer = !showPoiLayer }, label = { Text(if (showPoiLayer) "📍 Places ON" else "📍 Places OFF") })
                }
                PoiChipRow(onSelect = viewModel::loadNearby, selected = ui.selectedPoiCategory)
                ui.nearbyPois.takeIf { showPoiLayer && it.isNotEmpty() }?.let { pois ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))) {
                        Column(Modifier.padding(10.dp)) {
                            Text("Nearby ${ui.selectedPoiCategory?.title ?: "places"}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pois.take(8).forEach { poi ->
                                    AssistChip(
                                        onClick = { },
                                        label = { Text("${poi.name.take(22)} · ${formatDistance(poi.distanceMeters)}") }
                                    )
                                }
                            }
                        }
                    }
                }
                DashboardPanel(
                    ui = ui,
                    onTheme = { showSettings = true },
                    onLocate = viewModel::toggleFollowLocation,
                    onReport = { showReportDialog = true },
                    voiceEnabled = voiceGuidanceEnabled,
                    onVoiceToggle = {
                        voiceGuidanceEnabled = !voiceGuidanceEnabled
                        context.getSharedPreferences("bharat-nav-settings", 0).edit()
                            .putBoolean("voice_guidance_enabled", voiceGuidanceEnabled).apply()
                    },
                    onNavigationToggle = {
                        if (ui.isNavigationActive) {
                            viewModel.stopNavigation()
                        } else {
                            val required = buildList {
                                add(Manifest.permission.ACCESS_FINE_LOCATION)
                                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            val missing = required.filter {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }
                            if (missing.isEmpty()) {
                                if (!ui.isTracking) LocationNavigationService.start(context)
                                viewModel.startNavigation()
                            } else {
                                startNavigationAfterPermission = true
                                permissionLauncher.launch(missing.toTypedArray())
                            }
                        }
                    },
                    onShareLocation = {
                        val fix = ui.location
                        if (fix == null) Toast.makeText(context, "GPS location is not ready", Toast.LENGTH_SHORT).show()
                        else {
                            val link = "https://maps.google.com/?q=${fix.coordinate.latitude},${fix.coordinate.longitude}"
                            val share = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, "My current location: $link") }
                            context.startActivity(Intent.createChooser(share, "Share current location"))
                        }
                    },
                    onCopyCoordinates = {
                        val fix = ui.location
                        if (fix == null) Toast.makeText(context, "GPS location is not ready", Toast.LENGTH_SHORT).show()
                        else {
                            val coordinates = "${fix.coordinate.latitude}, ${fix.coordinate.longitude}"
                            (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("GPS coordinates", coordinates))
                            Toast.makeText(context, "Coordinates copied", Toast.LENGTH_SHORT).show()
                        }
                    },
                    fuelEstimate = ui.route?.let { route ->
                        val mileage = fuelMileage.toFloatOrNull()?.takeIf { it > 0f } ?: 15f
                        val price = fuelPrice.toFloatOrNull()?.takeIf { it > 0f } ?: 105f
                        "₹${((route.distanceMeters / 1000.0) / mileage * price).roundToInt()} · ${mileage.toInt()} km/L"
                    },
                    onShareRoute = {
                        val destination = ui.destination
                        val route = ui.route
                        if (destination == null || route == null) {
                            Toast.makeText(context, "Calculate a route first", Toast.LENGTH_SHORT).show()
                        } else {
                            val link = "https://www.google.com/maps/dir/?api=1&destination=${destination.coordinate.latitude},${destination.coordinate.longitude}&travelmode=driving"
                            val message = "Route to ${destination.displayName}\nDistance: ${formatDistance(route.distanceMeters)}\nEstimated time: ${(route.durationSeconds / 60.0).roundToInt()} min\nOpen route: $link"
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, message)
                            }, "Share route"))
                        }
                    },
                    onStartTracking = {
                        val permissions = buildList {
                            add(Manifest.permission.ACCESS_FINE_LOCATION)
                            add(Manifest.permission.ACCESS_COARSE_LOCATION)
                            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        val missing = permissions.filter {
                            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                        }
                        if (ui.isTracking) {
                            LocationNavigationService.stop(context)
                        } else if (missing.isEmpty()) {
                            LocationNavigationService.start(context)
                        } else {
                            permissionLauncher.launch(missing.toTypedArray())
                        }
                    }
                )
            }
        }
    }

    if (showCoordinateDialog) {
        AlertDialog(
            onDismissRequest = { showCoordinateDialog = false },
            title = { Text("Set location by coordinates") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Enter latitude and longitude separated by a comma. Example: 26.9124, 75.7873", fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { coordinateTarget = MapPickTarget.ORIGIN }, label = { Text(if (coordinateTarget == MapPickTarget.ORIGIN) "✓ Start" else "Start") })
                        AssistChip(onClick = { coordinateTarget = MapPickTarget.DESTINATION }, label = { Text(if (coordinateTarget == MapPickTarget.DESTINATION) "✓ Destination" else "Destination") })
                    }
                    OutlinedTextField(
                        value = coordinateText,
                        onValueChange = { coordinateText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Latitude, longitude") },
                        placeholder = { Text("26.9124, 75.7873") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val parts = coordinateText.split(",", ";").map(String::trim)
                    val latitude = parts.getOrNull(0)?.toDoubleOrNull()
                    val longitude = parts.getOrNull(1)?.toDoubleOrNull()
                    val point = if (latitude != null && longitude != null) Coordinate(latitude, longitude) else null
                    if (point == null || !point.isValid()) {
                        Toast.makeText(context, "Enter valid coordinates (latitude -90..90, longitude -180..180)", Toast.LENGTH_LONG).show()
                    } else {
                        if (coordinateTarget == MapPickTarget.ORIGIN) viewModel.chooseManualOrigin(point)
                        else viewModel.chooseManualDestination(point)
                        showCoordinateDialog = false
                        coordinateText = ""
                    }
                }) { Text("Set location") }
            },
            dismissButton = { TextButton(onClick = { showCoordinateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report road event") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your report is saved locally on this phone. Do not use the app while driving.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ReportType.entries.forEach { type ->
                        OutlinedButton(
                            onClick = {
                                viewModel.createReport(type)
                                showReportDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${type.icon}  ${type.title}", modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showReportDialog = false }) { Text("Close") } }
        )
    }

    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Map & voice settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Map style", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MapTheme.entries.forEach { theme ->
                            AssistChip(onClick = { viewModel.changeTheme(theme) }, label = { Text(theme.label) })
                        }
                    }
                    Text("Voice language", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = {
                            hindiVoice = false
                            context.getSharedPreferences("bharat-nav-settings", 0).edit().putBoolean("voice_hindi", false).apply()
                        }, label = { Text("English (India)") })
                        AssistChip(onClick = {
                            hindiVoice = true
                            context.getSharedPreferences("bharat-nav-settings", 0).edit().putBoolean("voice_hindi", true).apply()
                        }, label = { Text("हिन्दी") })
                    }
                    Text("Trip fuel estimate", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = fuelMileage,
                        onValueChange = {
                            fuelMileage = it.filter { ch -> ch.isDigit() || ch == '.' }.take(5)
                            context.getSharedPreferences("bharat-nav-settings", 0).edit()
                                .putFloat("fuel_mileage", fuelMileage.toFloatOrNull() ?: 15f).apply()
                        },
                        label = { Text("Vehicle mileage (km/L)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    OutlinedTextField(
                        value = fuelPrice,
                        onValueChange = {
                            fuelPrice = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
                            context.getSharedPreferences("bharat-nav-settings", 0).edit()
                                .putFloat("fuel_price", fuelPrice.toFloatOrNull() ?: 105f).apply()
                        },
                        label = { Text("Fuel price (₹/L)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Text("Fuel cost is an estimate based on your inputs, not live pump pricing.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AssistChip(
                        onClick = {
                            vibrationAlertsEnabled = !vibrationAlertsEnabled
                            context.getSharedPreferences("bharat-nav-settings", 0).edit()
                                .putBoolean("vibration_alerts_enabled", vibrationAlertsEnabled).apply()
                        },
                        label = { Text(if (vibrationAlertsEnabled) "Vibration alerts: ON" else "Vibration alerts: OFF") }
                    )
                    Text("Offline voice availability depends on language data installed on Android.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun RouteOptionsPanel(
    routes: List<com.bharatradarnav.core.model.RoutePlan>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
        )
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text("CHOOSE YOUR ROUTE", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                routes.forEachIndexed { index, route ->
                    AssistChip(
                        onClick = { onSelect(index) },
                        label = {
                            Column {
                                Text(
                                    if (index == selectedIndex) "✓ Route ${index + 1}" else "Route ${index + 1}",
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${formatDistance(route.distanceMeters)} · ${durationLabel(route.durationSeconds)}",
                                    fontSize = 10.sp
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun durationLabel(seconds: Double): String {
    val minutes = (seconds / 60.0).roundToInt().coerceAtLeast(1)
    val hours = minutes / 60
    val remainder = minutes % 60
    return if (hours > 0) "${hours}h ${remainder}m" else "${minutes} min"
}

@Composable
private fun RoutePlannerPanel(
    ui: NavigationUiState,
    onOriginQuery: (String) -> Unit,
    onOriginSelect: (com.bharatradarnav.core.model.PlaceResult) -> Unit,
    onUseMyLocation: () -> Unit,
    onDestinationQuery: (String) -> Unit,
    onDestinationSelect: (com.bharatradarnav.core.model.PlaceResult) -> Unit,
    onRecent: (String) -> Unit,
    onClearDestination: () -> Unit,
    onSwap: () -> Unit
) {
    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
        )
    ) {
        Column(
            Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("PLAN YOUR ROUTE", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary, letterSpacing = 1.sp)
                TextButton(
                    onClick = onSwap,
                    enabled = ui.destination != null && (ui.origin != null || ui.location != null)
                ) {
                    Text("⇅  Swap")
                }
            }

            OutlinedTextField(
                value = ui.originQuery,
                onValueChange = onOriginQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("From") },
                placeholder = { Text("My location") },
                leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = "Start location") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ui.isSearchingOrigin) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        IconButton(onClick = onUseMyLocation) {
                            Icon(Icons.Default.GpsFixed, contentDescription = "Use my location")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { })
            )
            if (ui.origin == null && ui.originQuery.isBlank()) {
                Text(
                    "Using current GPS location",
                    modifier = Modifier.padding(start = 12.dp),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                AssistChip(
                    onClick = onUseMyLocation,
                    label = { Text("Use my location") },
                    leadingIcon = { Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            PlaceSuggestionList(
                title = "START LOCATIONS",
                places = ui.originSuggestions,
                currentLocation = ui.location?.coordinate,
                onSelect = onOriginSelect
            )

            OutlinedTextField(
                value = ui.searchQuery,
                onValueChange = onDestinationQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("To") },
                placeholder = { Text("Search destination, address or place") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Destination") },
                trailingIcon = {
                    if (ui.searchQuery.isNotEmpty()) {
                        IconButton(onClick = onClearDestination) {
                            Icon(Icons.Default.Close, contentDescription = "Clear destination")
                        }
                    } else if (ui.isSearching) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { })
            )
            PlaceSuggestionList(
                title = if (ui.origin != null || ui.location != null) "DESTINATIONS · NEAREST FIRST" else "DESTINATION RESULTS",
                places = ui.suggestions,
                currentLocation = ui.origin?.coordinate ?: ui.location?.coordinate,
                onSelect = onDestinationSelect
            )
            if (ui.searchQuery.isBlank() && ui.suggestions.isEmpty() && ui.recentSearches.isNotEmpty()) {
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ui.recentSearches.take(4).forEach { recent ->
                        AssistChip(onClick = { onRecent(recent) }, label = { Text(recent, maxLines = 1) })
                    }
                }
            }
            Text(
                "Search any city, area, address, landmark or road",
                modifier = Modifier.padding(start = 4.dp),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlaceSuggestionList(
    title: String,
    places: List<com.bharatradarnav.core.model.PlaceResult>,
    currentLocation: com.bharatradarnav.core.model.Coordinate?,
    onSelect: (com.bharatradarnav.core.model.PlaceResult) -> Unit
) {
    if (places.isEmpty()) return
    Column {
        Text(
            title,
            modifier = Modifier.padding(start = 8.dp, top = 3.dp, bottom = 2.dp),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Column(
            Modifier.height(minOf(190.dp, (places.size * 58).dp)).verticalScroll(rememberScrollState())
        ) {
            places.forEach { place ->
                Column(
                    Modifier.fillMaxWidth().clickable { onSelect(place) }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                ) {
                    Text(place.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    val distance = currentLocation?.let {
                        com.bharatradarnav.core.math.NavigationMath.distanceMeters(it, place.coordinate)
                    }?.let(::formatDistance)
                    Text(
                        listOfNotNull(place.subtitle.takeIf(String::isNotBlank), distance)
                            .joinToString(" · ").ifBlank { "Location details unavailable" },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun WarningPanel(message: String, distance: Int, onStillThere: () -> Unit, onCleared: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "radar-warning")
    val alpha by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "warning-pulse"
    )
    Card(
        modifier = Modifier.fillMaxWidth().alpha(alpha),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF9D251D)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("⚠  RADAR ALERT", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
            Text(message, color = Color.White, fontWeight = FontWeight.Bold)
            Text("${distance} m away", color = Color(0xFFFFE0C2), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onStillThere, modifier = Modifier.weight(1f)) { Text("Still There 👍") }
                OutlinedButton(onClick = onCleared, modifier = Modifier.weight(1f)) { Text("Cleared ❌", color = Color.White) }
            }
        }
    }
}

@Composable
private fun PoiChipRow(onSelect: (PoiCategory) -> Unit, selected: PoiCategory?) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PoiCategory.entries.forEach { category ->
            AssistChip(
                onClick = { onSelect(category) },
                label = { Text("${if (selected == category) "✓ " else ""}${category.icon} ${category.title}") },
                leadingIcon = null
            )
        }
    }
}

@Composable
private fun DashboardPanel(
    ui: NavigationUiState,
    onTheme: () -> Unit,
    onLocate: () -> Unit,
    onReport: () -> Unit,
    voiceEnabled: Boolean,
    onVoiceToggle: () -> Unit,
    onNavigationToggle: () -> Unit,
    onShareLocation: () -> Unit,
    onCopyCoordinates: () -> Unit,
    fuelEstimate: String?,
    onShareRoute: () -> Unit,
    onStartTracking: () -> Unit
) {
    val overSpeed = ui.speedLimitKmh?.let { (ui.location?.speedKmh ?: 0.0) > it + 5 } == true
    val background = if (overSpeed) Color(0xFF9D251D) else MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
    Card(colors = CardDefaults.cardColors(containerColor = background), shape = RoundedCornerShape(24.dp), elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${ui.currentRoad}", color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 13.sp)
                    Text(
                        if (ui.location == null) "GPS waiting" else "GPS ±${ui.location.accuracyMeters.takeIf { it.isFinite() && it < 100_000f }?.roundToInt()?.toString() ?: "—"} m · ${cardinalDirection(ui.location.bearingDegrees)}",
                        color = if (overSpeed) Color(0xFFFFE0C2) else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
                IconButton(onClick = onLocate) { Icon(Icons.Default.MyLocation, contentDescription = "Follow GPS", tint = if (overSpeed) Color.White else MaterialTheme.colorScheme.primary) }
                IconButton(onClick = onTheme) { Icon(Icons.Default.Tune, contentDescription = "Map settings", tint = if (overSpeed) Color.White else MaterialTheme.colorScheme.primary) }
                IconButton(onClick = onReport) { Icon(Icons.Default.Add, contentDescription = "Report road event", tint = if (overSpeed) Color.White else MaterialTheme.colorScheme.primary) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text("CURRENT SPEED", color = if (overSpeed) Color(0xFFFFE0C2) else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${(ui.location?.speedKmh ?: 0.0).roundToInt()}", color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurface, fontSize = 39.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
                        Text(" km/h", modifier = Modifier.padding(bottom = 5.dp), color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("REMAINING", color = if (overSpeed) Color(0xFFFFE0C2) else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(if (ui.route == null) "—" else formatDistance(ui.remainingDistanceMeters), color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(if (ui.route == null) "ETA —" else "ETA ${etaText(ui.remainingSeconds)}", color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShareLocation, modifier = Modifier.weight(1f)) { Text("Share location", fontSize = 10.sp) }
                OutlinedButton(onClick = onCopyCoordinates, modifier = Modifier.weight(1f)) { Text("Copy coordinates", fontSize = 10.sp) }
            }
            if (ui.route != null) {
                OutlinedButton(onClick = onShareRoute, modifier = Modifier.fillMaxWidth()) {
                    Text("Share route & ETA", fontSize = 11.sp)
                }
            }
            fuelEstimate?.let {
                Text("ESTIMATED FUEL COST  $it", color = if (overSpeed) Color(0xFFFFE0C2) else MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                when {
                    ui.isRouting -> "Calculating route…"
                    ui.route != null -> "Route ready · ${(100.0 * (1.0 - ui.remainingDistanceMeters / ui.route.distanceMeters.coerceAtLeast(1.0))).toInt().coerceIn(0, 100)}% complete · ${ui.radarPoints.size} radar points"
                    else -> "Live GPS and speed monitor"
                },
                color = if (overSpeed) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onVoiceToggle, modifier = Modifier.weight(1f)) {
                    Text(if (voiceEnabled) "Voice guidance: ON" else "Voice guidance: OFF", fontSize = 11.sp)
                }
                Button(onClick = onStartTracking, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.GpsFixed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (ui.isTracking) "Stop GPS" else "Start GPS")
                }
            }
            if (ui.route != null || ui.isRouting) {
                Button(
                    onClick = onNavigationToggle,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !ui.isRouting
                ) {
                    Text(
                        when {
                            ui.isRouting -> "Preparing route…"
                            ui.isNavigationActive -> "Stop Navigation"
                            else -> "Start Navigation"
                        }
                    )
                }
            }
        }
    }
}

private fun cardinalDirection(bearing: Double): String {
    val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    return directions[((bearing + 22.5) / 45.0).toInt().mod(8)]
}

private fun formatDistance(meters: Double): String = if (meters < 1000) "${meters.roundToInt()} m" else String.format(Locale.getDefault(), "%.1f km", meters / 1000.0)

private fun etaText(seconds: Double): String {
    val time = LocalTime.now().plusSeconds(seconds.toLong().coerceAtLeast(0L))
    return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
}

private fun directionSymbol(instruction: String): String = when {
    instruction.contains("left", true) -> "↰"
    instruction.contains("right", true) -> "↱"
    instruction.contains("U-turn", true) -> "↶"
    instruction.contains("roundabout", true) -> "⟳"
    else -> "⬆"
}

private enum class MapPickTarget { ORIGIN, DESTINATION }
