package com.bharatradarnav.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import com.bharatradarnav.core.model.LocationFix
import com.bharatradarnav.core.model.NearbyPoi
import com.bharatradarnav.core.model.MapTheme
import com.bharatradarnav.core.model.RadarPoint
import com.bharatradarnav.core.model.RoutePlan
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.iconRotate
import org.maplibre.android.style.layers.PropertyFactory.iconRotationAlignment
import org.maplibre.android.style.layers.PropertyFactory.iconSize
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

@Composable
fun MapLibreMapView(
    location: LocationFix?,
    route: RoutePlan?,
    radarPoints: List<RadarPoint>,
    nearbyPois: List<NearbyPoi>,
    mapTheme: MapTheme,
    followLocation: Boolean,
    modifier: Modifier = Modifier,
    onMapLongPress: (com.bharatradarnav.core.model.Coordinate) -> Unit
) {
    val context = LocalContext.current
    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context)
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var activeStyle by remember { mutableStateOf<Style?>(null) }

    DisposableEffect(mapView, lifecycle) {
        var destroyed = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> {
                    mapView.onDestroy()
                    destroyed = true
                }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (!destroyed) {
                runCatching {
                    mapView.onPause()
                    mapView.onStop()
                    mapView.onDestroy()
                }
            }
        }
    }

    AndroidView(
        factory = { _ ->
            mapView.onCreate(null)
            mapView.getMapAsync { readyMap ->
                map = readyMap
                readyMap.uiSettings.isCompassEnabled = true
                readyMap.uiSettings.isLogoEnabled = true
                readyMap.uiSettings.isAttributionEnabled = true
                readyMap.addOnMapLongClickListener { point ->
                    onMapLongPress(com.bharatradarnav.core.model.Coordinate(point.latitude, point.longitude))
                    true
                }
                readyMap.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(22.0, 78.0))
                    .zoom(4.5)
                    .build()
            }
            mapView
        },
        modifier = modifier.fillMaxSize()
    )

    LaunchedEffect(map, mapTheme) {
        val readyMap = map ?: return@LaunchedEffect
        val builder = when (mapTheme) {
            MapTheme.DAY -> Style.Builder().fromUri("https://tiles.openfreemap.org/styles/liberty")
            MapTheme.NIGHT -> Style.Builder().fromUri("https://tiles.openfreemap.org/styles/dark")
            MapTheme.TERRAIN -> Style.Builder().fromJson(TERRAIN_STYLE_JSON)
        }
        readyMap.setStyle(builder) { style ->
            activeStyle = style
            ensureSourcesAndLayers(style)
        }
    }

    LaunchedEffect(activeStyle, route) {
        val style = activeStyle ?: return@LaunchedEffect
        val readyMap = map ?: return@LaunchedEffect
        val coordinates = route?.coordinates.orEmpty()
        val points = coordinates.map { Point.fromLngLat(it.longitude, it.latitude) }
        val source = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE_ID)
        if (source != null) {
            val features = if (points.size >= 2) {
                arrayOf(Feature.fromGeometry(LineString.fromLngLats(points)))
            } else {
                emptyArray()
            }
            source.setGeoJson(FeatureCollection.fromFeatures(features))
        }
        if (coordinates.size >= 2) {
            runCatching {
                val bounds = LatLngBounds.Builder().apply {
                    coordinates.forEach { include(LatLng(it.latitude, it.longitude)) }
                }.build()
                readyMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 72), 650)
            }
        }
    }

    LaunchedEffect(map, route) {
        val readyMap = map ?: return@LaunchedEffect
        val coordinates = route?.coordinates.orEmpty()
        if (coordinates.size >= 2) {
            runCatching {
                val bounds = LatLngBounds.Builder().apply {
                    coordinates.forEach { include(LatLng(it.latitude, it.longitude)) }
                }.build()
                readyMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 72), 700)
            }
        }
    }

    LaunchedEffect(activeStyle, location) {
        val style = activeStyle ?: return@LaunchedEffect
        val point = location?.coordinate?.let { Point.fromLngLat(it.longitude, it.latitude) }
        style.getSourceAs<GeoJsonSource>(USER_SOURCE_ID)?.setGeoJson(
            FeatureCollection.fromFeatures(point?.let { arrayOf(Feature.fromGeometry(it)) } ?: emptyArray())
        )
        location?.let { fix ->
            style.getLayerAs<SymbolLayer>(USER_ARROW_LAYER_ID)?.setProperties(
                iconRotate(fix.bearingDegrees.toFloat())
            )
        }
    }

    LaunchedEffect(activeStyle, radarPoints) {
        val style = activeStyle ?: return@LaunchedEffect
        val features = radarPoints.map {
            Feature.fromGeometry(Point.fromLngLat(it.coordinate.longitude, it.coordinate.latitude)).apply {
                addStringProperty("label", it.label)
                addStringProperty("kind", it.kind.name)
            }
        }
        style.getSourceAs<GeoJsonSource>(RADAR_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    LaunchedEffect(activeStyle, nearbyPois) {
        val style = activeStyle ?: return@LaunchedEffect
        val features = nearbyPois.map {
            Feature.fromGeometry(Point.fromLngLat(it.coordinate.longitude, it.coordinate.latitude)).apply {
                addStringProperty("label", it.name)
            }
        }
        style.getSourceAs<GeoJsonSource>(POI_SOURCE_ID)?.setGeoJson(FeatureCollection.fromFeatures(features.toTypedArray()))
    }

    LaunchedEffect(map, location, followLocation) {
        val readyMap = map ?: return@LaunchedEffect
        val fix = location ?: return@LaunchedEffect
        if (followLocation) {
            val camera = CameraPosition.Builder()
                .target(LatLng(fix.coordinate.latitude, fix.coordinate.longitude))
                .zoom(16.0)
                .tilt(0.0)
                .bearing(fix.bearingDegrees)
                .build()
            readyMap.animateCamera(CameraUpdateFactory.newCameraPosition(camera), 650)
        }
    }
}

private fun ensureSourcesAndLayers(style: Style) {
    if (style.getSource(ROUTE_SOURCE_ID) == null) style.addSource(GeoJsonSource(ROUTE_SOURCE_ID))
    if (style.getSource(USER_SOURCE_ID) == null) style.addSource(GeoJsonSource(USER_SOURCE_ID))
    if (style.getSource(RADAR_SOURCE_ID) == null) style.addSource(GeoJsonSource(RADAR_SOURCE_ID))
    if (style.getSource(POI_SOURCE_ID) == null) style.addSource(GeoJsonSource(POI_SOURCE_ID))

    if (style.getLayer(ROUTE_LAYER_ID) == null) {
        style.addLayer(
            LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID).withProperties(
                lineColor("#155EEF"),
                lineWidth(6f),
                lineJoin("round")
            )
        )
    }
    if (style.getLayer(RADAR_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(RADAR_LAYER_ID, RADAR_SOURCE_ID).withProperties(
                circleRadius(7f),
                circleColor("#E04435"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(2f)
            )
        )
    }
    if (style.getLayer(POI_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(POI_LAYER_ID, POI_SOURCE_ID).withProperties(
                circleRadius(5f),
                circleColor("#078B65"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(1.5f)
            )
        )
    }

    if (style.getLayer(USER_LAYER_ID) == null) {
        style.addLayer(
            CircleLayer(USER_LAYER_ID, USER_SOURCE_ID).withProperties(
                circleRadius(8f),
                circleColor("#155EEF"),
                circleStrokeColor("#FFFFFF"),
                circleStrokeWidth(3f)
            )
        )
    }
    if (style.getLayer(USER_ARROW_LAYER_ID) == null) {
        runCatching { style.addImage(USER_ARROW_IMAGE_ID, createUserArrowBitmap()) }
        style.addLayer(
            SymbolLayer(USER_ARROW_LAYER_ID, USER_SOURCE_ID).withProperties(
                iconImage(USER_ARROW_IMAGE_ID),
                iconSize(0.72f),
                iconAllowOverlap(true),
                iconIgnorePlacement(true),
                iconRotationAlignment("map"),
                iconRotate(0f)
            )
        )
    }
}

private fun createUserArrowBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val path = Path().apply {
        moveTo(36f, 4f)
        lineTo(59f, 62f)
        lineTo(36f, 48f)
        lineTo(13f, 62f)
        close()
    }
    val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeJoin = Paint.Join.ROUND
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(21, 94, 239)
        style = Paint.Style.FILL
    }
    canvas.drawPath(path, outline)
    canvas.drawPath(path, fill)
    return bitmap
}

private const val ROUTE_SOURCE_ID = "bharat-route-source"
private const val USER_SOURCE_ID = "bharat-user-source"
private const val RADAR_SOURCE_ID = "bharat-radar-source"
private const val POI_SOURCE_ID = "bharat-poi-source"
private const val ROUTE_LAYER_ID = "bharat-route-layer"
private const val USER_LAYER_ID = "bharat-user-layer"
private const val USER_ARROW_LAYER_ID = "bharat-user-arrow-layer"
private const val USER_ARROW_IMAGE_ID = "bharat-user-arrow-image"
private const val RADAR_LAYER_ID = "bharat-radar-layer"
private const val POI_LAYER_ID = "bharat-poi-layer"

private val TERRAIN_STYLE_JSON = """
{
  "version": 8,
  "name": "Bharat Terrain",
  "sources": {
    "terrain": {
      "type": "raster",
      "tiles": ["https://tile.opentopomap.org/{z}/{x}/{y}.png"],
      "tileSize": 256,
      "attribution": "Map data: © OpenStreetMap contributors, SRTM | Tiles: © OpenTopoMap"
    }
  },
  "layers": [
    { "id": "terrain-raster", "type": "raster", "source": "terrain", "minzoom": 0, "maxzoom": 17 }
  ]
}
""".trimIndent()
