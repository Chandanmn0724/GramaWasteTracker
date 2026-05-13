package com.chandanmn.gramawastetracker.util

import android.location.Location
import com.google.android.gms.maps.model.LatLng
import kotlin.math.roundToInt

fun distanceMeters(from: LatLng?, to: LatLng?): Float? {
    if (from == null || to == null) return null
    val result = FloatArray(1)
    Location.distanceBetween(from.latitude, from.longitude, to.latitude, to.longitude, result)
    return result.first()
}

fun etaMinutes(distanceMeters: Float?, speedKmph: Double): Int? {
    if (distanceMeters == null) return null
    val safeSpeed = speedKmph.takeIf { it > 1.0 } ?: 8.0
    val hours = (distanceMeters / 1000.0) / safeSpeed
    return (hours * 60.0).roundToInt().coerceAtLeast(1)
}

fun formatDistance(distanceMeters: Float?): String {
    return when {
        distanceMeters == null -> "Waiting for GPS"
        distanceMeters < 1000f -> "${distanceMeters.roundToInt()} m"
        else -> String.format("%.1f km", distanceMeters / 1000f)
    }
}

