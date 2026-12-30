package com.bharatradarnav.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bharatradarnav.R
import com.bharatradarnav.app.MainActivity
import com.bharatradarnav.core.location.LocationBus
import com.bharatradarnav.core.model.Coordinate
import com.bharatradarnav.core.model.LocationFix

class LocationNavigationService : Service() {
    private lateinit var locationManager: LocationManager
    private var listening = false

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            LocationBus.publish(
                LocationFix(
                    coordinate = Coordinate(location.latitude, location.longitude),
                    speedKmh = if (location.hasSpeed()) (location.speed * 3.6).coerceAtLeast(0.0) else 0.0,
                    bearingDegrees = if (location.hasBearing()) location.bearing.toDouble() else 0.0,
                    accuracyMeters = if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
                    recordedAt = location.time
                )
            )
        }

        @Deprecated("Deprecated by the platform")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!hasLocationPermission()) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification())
        startTracking()
        return START_STICKY
    }

    private fun startTracking() {
        if (listening || !hasLocationPermission()) return
        val providers = locationManager.getProviders(true)
        val hasFinePermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val provider = when {
            hasFinePermission && providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
        } ?: run {
            LocationBus.setTracking(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        try {
            locationManager.getLastKnownLocation(provider)?.let(listener::onLocationChanged)
            locationManager.requestLocationUpdates(
                provider,
                1000L,
                2f,
                listener,
                Looper.getMainLooper()
            )
            listening = true
            LocationBus.setTracking(true)
        } catch (_: SecurityException) {
            LocationBus.setTracking(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        } catch (_: IllegalArgumentException) {
            LocationBus.setTracking(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopTracking() {
        if (listening) {
            runCatching { locationManager.removeUpdates(listener) }
            listening = false
        }
        LocationBus.clear()
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_navigation),
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Keeps GPS navigation active while the app is minimized" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_navigation_active))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "bharat_navigation"
        private const val NOTIFICATION_ID = 4101
        const val ACTION_STOP = "com.bharatradarnav.action.STOP_NAVIGATION"

        fun start(context: Context) {
            val intent = Intent(context, LocationNavigationService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LocationNavigationService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
