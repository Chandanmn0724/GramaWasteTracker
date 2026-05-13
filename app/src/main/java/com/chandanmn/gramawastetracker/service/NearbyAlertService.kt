package com.chandanmn.gramawastetracker.service

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import com.chandanmn.gramawastetracker.data.FirebaseRepository
import com.chandanmn.gramawastetracker.data.TractorLocation
import com.chandanmn.gramawastetracker.notifications.NotificationHelper
import com.chandanmn.gramawastetracker.util.distanceMeters
import com.chandanmn.gramawastetracker.util.etaMinutes
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.firebase.database.ValueEventListener

class NearbyAlertService : Service() {
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private val repository = FirebaseRepository()
    private var locationCallback: LocationCallback? = null
    private var tractorListener: ValueEventListener? = null
    private var residentLocation: LatLng? = null
    private var tractorLocation: TractorLocation? = null
    private var lastAlertAt = 0L

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(
            NotificationHelper.NEARBY_SERVICE_ID,
            NotificationHelper.foregroundNotification(
                context = this,
                channelId = NotificationHelper.NEARBY_CHANNEL_ID,
                title = "Nearby alerts enabled",
                message = "Watching live tractor distance to your location."
            )
        )
        observeTractor()
        
        // If a home is saved, use it as the default location immediately
        residentLocation = getSavedHome()
        
        // Still start location updates in case the user is out and wants alerts based on their live position
        startResidentLocationUpdates()
        return START_STICKY
    }

    override fun onDestroy() {
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        tractorListener?.let { repository.removeTractorListener(it) }
        locationCallback = null
        tractorListener = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun observeTractor() {
        if (tractorListener != null) return
        tractorListener = repository.observeTractor(
            onUpdate = {
                tractorLocation = it
                maybeSendNearbyAlert()
            },
            onError = {}
        )
    }

    private fun startResidentLocationUpdates() {
        val fineGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            return
        }

        val request = LocationRequest.Builder(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            15000L
        ).setMinUpdateIntervalMillis(10000L)
            .setMinUpdateDistanceMeters(30f)
            .build()

        val newCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                // If the user hasn't set a home, or wants live updates, we update residentLocation
                // Note: We prefer the saved Home location if it exists, but live GPS is a good fallback
                val location = result.lastLocation ?: return
                if (getSavedHome() == null) {
                    residentLocation = LatLng(location.latitude, location.longitude)
                }
                maybeSendNearbyAlert()
            }
        }
        locationCallback = newCallback
        fusedLocationClient.requestLocationUpdates(
            request,
            newCallback,
            Looper.getMainLooper()
        )
    }

    private fun maybeSendNearbyAlert() {
        val tractor = tractorLocation ?: return
        if (tractor.latitude == 0.0 && tractor.longitude == 0.0) return
        
        // Preference: 1. Saved Home, 2. Live GPS
        val targetLocation = getSavedHome() ?: residentLocation ?: return
        
        val tractorLatLng = LatLng(tractor.latitude, tractor.longitude)
        val distance = distanceMeters(targetLocation, tractorLatLng) ?: return
        val eta = etaMinutes(distance, tractor.speedKmph) ?: return
        val now = System.currentTimeMillis()

        // Alert if tractor is within 600m or 5 minutes away, and we haven't alerted in the last 15 mins
        if ((distance <= 600f || eta <= 5) && now - lastAlertAt > 15 * 60 * 1000L) {
            lastAlertAt = now
            NotificationHelper.showNotification(
                context = this,
                channelId = NotificationHelper.NEARBY_CHANNEL_ID,
                notificationId = 2601,
                title = "Kachara Gaadi is nearby",
                message = "The tractor will reach your area in about $eta minutes. Keep dry and wet waste ready."
            )
        }
    }

    private fun getSavedHome(): LatLng? {
        val prefs = getSharedPreferences("grama_prefs", Context.MODE_PRIVATE)
        val lat = prefs.getFloat("home_lat", 0f)
        val lng = prefs.getFloat("home_lng", 0f)
        if (lat == 0f || lng == 0f) return null
        return LatLng(lat.toDouble(), lng.toDouble())
    }
}
