# Grama Waste Tracker - Project Details

## Problem Statement

Waste collection in villages is irregular. Residents do not know when the Kachara Gaadi will arrive, which causes garbage to pile up on streets.

## Solution

Grama Waste Tracker is a smart waste collection Android app. It uses Google Maps and Firebase to track the collection tractor in real time, notify residents when the vehicle is nearby, allow blackspot reporting with photo and GPS, and give Panchayat staff a live admin map.

## Implemented Modules

### Resident Live Map

The resident screen uses Google Maps. It reads `tractor/live` from Firebase Realtime Database and displays the Kachara Gaadi marker. The resident can also refresh their GPS location.

### Driver Live Tracking

The driver screen starts a foreground location service. This service reads the tractor phone GPS and updates Firebase every few seconds. This is the real-time coordinate source.

### Nearby Arrival Alert

The resident can enable nearby alerts. A foreground service keeps checking resident GPS against the live tractor GPS from Firebase. If the tractor is within about 600 meters or around 5 minutes away, the app sends a notification.

### Blackspot Report

Residents can submit:

- Name
- Location description
- GPS coordinates
- Waste type
- Severity
- Notes
- Photo

The report is saved in Firebase Realtime Database. The photo is uploaded to Firebase Storage.

### Panchayat Admin Map

The admin screen reads reports from Firebase and displays them as Google Maps pins. Panchayat staff can mark a report as Assigned or Resolved.

### Waste Guide

The app includes a waste segregation guide for wet waste, dry waste and reject waste. UI text can be toggled between English and Kannada.

## Technical Stack

- Kotlin
- Jetpack Compose
- Material 3
- Google Maps Compose
- Google Play Services Location
- Firebase Realtime Database
- Firebase Storage
- Firebase Cloud Messaging
- Android Foreground Services
- Android Notifications

## Success Criteria Mapping

- Tractor icon moves on a real Google Map: implemented
- Tractor coordinates sync in real time using Firebase: implemented
- Nearby arrival notification: implemented
- Blackspot report with photo and GPS: implemented
- Admin map pins for reports: implemented
- Waste guide: implemented
- Kannada UI support: implemented

## Viva Explanation

This project improves village hygiene by making waste collection predictable. The driver phone publishes live tractor GPS to Firebase. Residents see the tractor on Google Maps and receive a nearby alert before arrival. If garbage is not cleared, residents can report the blackspot with a photo and GPS. Panchayat staff see all reports as pins and update their status.

