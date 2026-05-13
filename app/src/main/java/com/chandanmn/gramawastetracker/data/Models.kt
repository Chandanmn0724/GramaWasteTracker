package com.chandanmn.gramawastetracker.data

data class TractorLocation(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val speedKmph: Double = 0.0,
    val updatedAt: Long = 0L,
    val driverName: String = "Kachara Gaadi",
    val status: String = "Collecting"
)

data class WasteReport(
    val id: String = "",
    val residentName: String = "",
    val locationText: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val category: String = "Blackspot",
    val severity: Int = 3,
    val note: String = "",
    val photoUrl: String = "",
    val status: String = "Pending",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class UiMessage(
    val text: String,
    val isError: Boolean = false
)

