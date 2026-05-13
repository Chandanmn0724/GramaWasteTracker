package com.chandanmn.gramawastetracker.service

import android.Manifest
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.chandanmn.gramawastetracker.data.FirebaseRepository
import com.chandanmn.gramawastetracker.data.TractorLocation
import com.chandanmn.gramawastetracker.notifications.NotificationHelper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

class DriverTrackingService : Service() {
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val repository = FirebaseRepository()
    private var callback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Handle stop action from notification
        if (intent?.action == NotificationHelper.ACTION_STOP_DRIVER_SERVICE) {
            stopSelf()
            return START_NOT_STICKY
        }

        startForeground(
            NotificationHelper.DRIVER_SERVICE_ID,
            NotificationHelper.foregroundNotification(
                context = this,
                channelId = NotificationHelper.DRIVER_CHANNEL_ID,
                title = "Driver live tracking is on",
                message = "Your tractor GPS is syncing with Firebase in real time.",
                isDriver = true
            )
        )
        startLocationUpdates()
        return START_STICKY
    }

    override fun onDestroy() {
        callback?.let { fusedLocationClient.removeLocationUpdates(it) }
        callback = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startLocationUpdates() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            stopSelf()
            return
        }

        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            5000L
        ).setMinUpdateIntervalMillis(2500L)
            .setMinUpdateDistanceMeters(8f)
            .build()

        val newCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val location = result.lastLocation ?: return
                repository.publishTractorLocation(
                    TractorLocation(
                        latitude = location.latitude,
                        longitude = location.longitude,
                        speedKmph = (location.speed * 3.6).coerceAtLeast(6.0),
                        updatedAt = System.currentTimeMillis(),
                        driverName = "Kachara Gaadi",
                        status = "Collecting"
                    )
                ) { _, _ -> }
            }
        }
        callback = newCallback
        fusedLocationClient.requestLocationUpdates(
            request,
            newCallback,
            Looper.getMainLooper()
        )
    }
}
