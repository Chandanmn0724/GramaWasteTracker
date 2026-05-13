@file:OptIn(ExperimentalMaterial3Api::class)

package com.chandanmn.gramawastetracker

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Assignment
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.chandanmn.gramawastetracker.data.*
import com.chandanmn.gramawastetracker.notifications.NotificationHelper
import com.chandanmn.gramawastetracker.service.DriverTrackingService
import com.chandanmn.gramawastetracker.service.NearbyAlertService
import com.chandanmn.gramawastetracker.ui.theme.GramaWasteTrackerTheme
import com.chandanmn.gramawastetracker.util.*
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.MapsInitializer
import com.google.android.gms.maps.model.*
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.maps.android.compose.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.createChannels(this)
        
        try {
            MapsInitializer.initialize(applicationContext, MapsInitializer.Renderer.LATEST) { }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        setContent {
            GramaWasteTrackerApp()
        }
    }
}

private enum class AppScreen {
    Map, Report, MyReports, Guide, Admin, Driver
}

private fun AppScreen.icon(): ImageVector = when (this) {
    AppScreen.Map -> Icons.Default.Map
    AppScreen.Report -> Icons.Default.AddAPhoto
    AppScreen.MyReports -> Icons.AutoMirrored.Filled.Assignment
    AppScreen.Guide -> Icons.AutoMirrored.Filled.MenuBook
    AppScreen.Admin -> Icons.Default.Dashboard
    AppScreen.Driver -> Icons.Default.LocalShipping
}

private fun AppScreen.label(language: AppLanguage): String = when (this) {
    AppScreen.Map -> language.text("Map", "ನಕ್ಷೆ")
    AppScreen.Report -> language.text("Report", "ವರದಿ")
    AppScreen.MyReports -> language.text("My Reports", "ನನ್ನ ವರದಿಗಳು")
    AppScreen.Guide -> language.text("Guide", "ಮಾರ್ಗದರ್ಶಿ")
    AppScreen.Admin -> language.text("Admin", "ನಿರ್ವಹಣೆ")
    AppScreen.Driver -> language.text("Driver", "ಚಾಲಕ")
}

private enum class AppLanguage {
    English, Kannada
}

private fun AppLanguage.text(en: String, kn: String): String {
    return if (this == AppLanguage.Kannada) kn else en
}

val EcoGreen = Color(0xFF0E7C66)
val SoftLeaf = Color(0xFFF1F8F6)
val AlertGold = Color(0xFFFFA500)
val SkyDeep = Color(0xFF2D9CDB)
val AppGradient = Brush.verticalGradient(listOf(EcoGreen, Color(0xFF0A6352)))

@Composable
private fun GramaWasteTrackerApp() {
    val context = LocalContext.current
    val repository = remember { FirebaseRepository() }
    var screen by remember { mutableStateOf(AppScreen.Map) }
    var language by remember { mutableStateOf(AppLanguage.English) }
    var hasLocationPermission by remember { mutableStateOf(context.hasLocationPermission()) }
    var userLocation by remember { mutableStateOf<LatLng?>(null) }
    var tractorLocation by remember { mutableStateOf<TractorLocation?>(null) }
    var reports by remember { mutableStateOf<List<WasteReport>>(emptyList()) }
    var message by remember { mutableStateOf<UiMessage?>(null) }
    var homeLatLng by remember { mutableStateOf(context.getSavedHome()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasLocationPermission = context.hasLocationPermission()
        if (hasLocationPermission) {
            context.loadCurrentLocation { userLocation = it }
        }
    }

    LaunchedEffect(Unit) {
        repository.registerFcmToken()
        val permissions = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (permissions.isNotEmpty()) {
            permissionLauncher.launch(permissions.toTypedArray())
        } else {
            context.loadCurrentLocation { userLocation = it }
        }
    }

    DisposableEffect(repository) {
        val tractorListener = repository.observeTractor(
            onUpdate = { tractorLocation = it },
            onError = { message = UiMessage(it, isError = true) }
        )
        val reportListener = repository.observeReports(
            onUpdate = { reports = it },
            onError = { message = UiMessage(it, isError = true) }
        )
        onDispose {
            repository.removeTractorListener(tractorListener)
            repository.removeReportsListener(reportListener)
        }
    }

    GramaWasteTrackerTheme {
        Scaffold(
            topBar = {
                AppHeader(
                    language = language,
                    onLanguageClick = {
                        language = if (language == AppLanguage.English) AppLanguage.Kannada else AppLanguage.English
                    }
                )
            },
            bottomBar = {
                BottomNavigationBar(
                    selectedScreen = screen,
                    language = language,
                    onScreenClick = { screen = it }
                )
            },
            containerColor = SoftLeaf
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (screen) {
                    AppScreen.Map -> ResidentMapScreen(
                        language = language,
                        tractor = tractorLocation,
                        userLocation = userLocation,
                        homeLocation = homeLatLng,
                        hasLocationPermission = hasLocationPermission,
                        onRefreshGps = { context.loadCurrentLocation { userLocation = it } },
                        onEnableAlerts = {
                            if (hasLocationPermission) {
                                context.startForegroundServiceCompat(NearbyAlertService::class.java)
                                message = UiMessage(language.text("Arrival alerts tracking...", "ಆಗಮನದ ಎಚ್ಚರಿಕೆಗಳನ್ನು ಟ್ರ್ಯಾಕ್ ಮಾಡಲಾಗುತ್ತಿದೆ..."))
                            } else {
                                permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                            }
                        },
                        onSetHome = { latLng ->
                            context.saveHome(latLng)
                            homeLatLng = latLng
                            message = UiMessage(language.text("Home marked! alerts set.", "ಮನೆಯನ್ನು ಗುರುತಿಸಲಾಗಿದೆ!"))
                        }
                    )
                    AppScreen.Report -> ReportScreen(
                        language = language,
                        repository = repository,
                        userLocation = userLocation,
                        onRefreshGps = { context.loadCurrentLocation { userLocation = it } },
                        onMessage = { message = it }
                    )
                    AppScreen.MyReports -> MyReportsScreen(language = language, reports = reports)
                    AppScreen.Guide -> WasteGuideScreen(language = language)
                    AppScreen.Admin -> AdminScreen(language = language, repository = repository, reports = reports, onMessage = { message = it })
                    AppScreen.Driver -> DriverScreen(hasLocationPermission = hasLocationPermission, reports = reports, onRequestPermission = { permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) })
                }

                message?.let {
                    StatusMessage(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
                        message = it,
                        onDismiss = { message = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun AppHeader(language: AppLanguage, onLanguageClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EcoGreen,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .background(AppGradient)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.15f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Recycling, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Grama Waste Tracker", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, letterSpacing = (-0.5).sp)
                Text(text = language.text("Live Village Collection", "ಲೈವ್ ಗ್ರಾಮ ಸಂಗ್ರಹಣೆ"), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
            Button(
                onClick = onLanguageClick,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(6.dp))
                Text(language.text("ಕನ್ನಡ", "EN"), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BottomNavigationBar(selectedScreen: AppScreen, language: AppLanguage, onScreenClick: (AppScreen) -> Unit) {
    NavigationBar(
        containerColor = Color.White,
        tonalElevation = 0.dp,
        modifier = Modifier.shadow(16.dp)
    ) {
        AppScreen.entries.forEach { screen ->
            NavigationBarItem(
                selected = selectedScreen == screen,
                onClick = { onScreenClick(screen) },
                icon = { Icon(screen.icon(), contentDescription = null, modifier = Modifier.size(24.dp)) },
                label = { Text(screen.label(language), fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = EcoGreen,
                    unselectedIconColor = Color.Gray,
                    indicatorColor = Color(0xFFE8F5E9)
                )
            )
        }
    }
}

@Composable
private fun ResidentMapScreen(
    language: AppLanguage,
    tractor: TractorLocation?,
    userLocation: LatLng?,
    homeLocation: LatLng?,
    hasLocationPermission: Boolean,
    onRefreshGps: () -> Unit,
    onEnableAlerts: () -> Unit,
    onSetHome: (LatLng) -> Unit
) {
    val context = LocalContext.current
    val tractorLatLng = tractor?.validLatLng()
    val targetForDistance = homeLocation ?: userLocation
    val distance = distanceMeters(targetForDistance, tractorLatLng)
    val eta = etaMinutes(distance, tractor?.speedKmph ?: 8.0)

    Box(modifier = Modifier.fillMaxSize()) {
        LiveGoogleMap(
            language = language,
            tractorLatLng = tractorLatLng,
            userLocation = userLocation,
            homeLocation = homeLocation,
            reports = emptyList(),
            hasLocationPermission = hasLocationPermission,
            showReportMarkers = false,
            onMapLongClick = onSetHome,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(16.dp)
                .fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.95f),
                shadowElevation = 10.dp,
                modifier = Modifier.border(1.dp, Color.White, RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(if(tractorLatLng != null) Color.Green else Color.Red))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (tractorLatLng == null) language.text("Searching...", "ಹುಡುಕಲಾಗುತ್ತಿದೆ...") else language.text("Live Tracking", "ಲೈವ್ ಟ್ರ್ಯಾಕಿಂಗ್"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Text(tractor?.updatedAt?.timeAgo() ?: "", fontSize = 11.sp, color = Color.Gray)
                    }
                    
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(label = language.text("Distance", "ದೂರ"), value = formatDistance(distance), color = EcoGreen, modifier = Modifier.weight(1f))
                        StatTile(label = language.text("Arrival", "ಆಗಮನ"), value = eta?.let { "$it min" } ?: "--", color = SkyDeep, modifier = Modifier.weight(1f))
                        StatTile(label = language.text("Speed", "ವೇಗ"), value = "${(tractor?.speedKmph ?: 0.0).roundToInt()} km/h", color = AlertGold, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp, start = 16.dp, end = 16.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onEnableAlerts,
                modifier = Modifier.weight(1.5f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EcoGreen),
                elevation = ButtonDefaults.buttonElevation(8.dp)
            ) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(language.text("Enable Alert", "ಎಚ್ಚರಿಕೆ"), fontWeight = FontWeight.Bold)
            }
            
            IconButton(
                onClick = onRefreshGps,
                modifier = Modifier.size(54.dp).background(Color.White, RoundedCornerShape(16.dp)).shadow(4.dp, RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = EcoGreen)
            }

            IconButton(
                onClick = {
                    val shareIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "Waste collection vehicle is near! Track it live on Grama Waste app.")
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share"))
                },
                modifier = Modifier.size(54.dp).background(Color.White, RoundedCornerShape(16.dp)).shadow(4.dp, RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, tint = EcoGreen)
            }
        }
    }
}

@SuppressLint("MissingPermission")
@Composable
private fun LiveGoogleMap(
    language: AppLanguage,
    tractorLatLng: LatLng?,
    userLocation: LatLng?,
    homeLocation: LatLng?,
    reports: List<WasteReport>,
    hasLocationPermission: Boolean,
    showReportMarkers: Boolean,
    modifier: Modifier = Modifier,
    onMapLongClick: (LatLng) -> Unit = {}
) {
    val context = LocalContext.current
    var tractorIcon by remember { mutableStateOf<BitmapDescriptor?>(null) }
    
    LaunchedEffect(Unit) {
        tractorIcon = try { bitmapDescriptorFromVector(context, R.drawable.ic_tractor) } catch (_: Exception) { null }
    }

    val defaultPos = homeLocation ?: userLocation ?: tractorLatLng ?: LatLng(12.9716, 77.5946)
    val cameraPositionState = rememberCameraPositionState { position = CameraPosition.fromLatLngZoom(defaultPos, 15f) }

    val latAnim = remember { Animatable(tractorLatLng?.latitude?.toFloat() ?: defaultPos.latitude.toFloat()) }
    val lngAnim = remember { Animatable(tractorLatLng?.longitude?.toFloat() ?: defaultPos.longitude.toFloat()) }

    LaunchedEffect(tractorLatLng) {
        tractorLatLng?.let {
            latAnim.animateTo(it.latitude.toFloat(), tween(1500, easing = LinearEasing))
            lngAnim.animateTo(it.longitude.toFloat(), tween(1500, easing = LinearEasing))
        }
    }

    val animatedTractorPos = LatLng(latAnim.value.toDouble(), lngAnim.value.toDouble())

    LaunchedEffect(tractorLatLng, homeLocation) {
        val target = homeLocation ?: tractorLatLng ?: userLocation
        if (target != null) { cameraPositionState.animate(CameraUpdateFactory.newLatLngZoom(target, 15f)) }
    }

    GoogleMap(
        modifier = modifier,
        cameraPositionState = cameraPositionState,
        properties = MapProperties(isMyLocationEnabled = hasLocationPermission, mapStyleOptions = MapStyleOptions(mapStyleJson)),
        onMapLongClick = onMapLongClick,
        uiSettings = MapUiSettings(myLocationButtonEnabled = true, zoomControlsEnabled = false, mapToolbarEnabled = false)
    ) {
        if (tractorLatLng != null) {
            Marker(state = rememberUpdatedMarkerState(position = animatedTractorPos), title = language.text("Collection Vehicle", "ಕಚರಾ ಗಾಡಿ"), icon = tractorIcon)
        }
        homeLocation?.let {
            Marker(state = rememberUpdatedMarkerState(position = it), title = language.text("Home", "ಮನೆ"), icon = BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE))
        }
        if (showReportMarkers) {
            reports.forEach { report ->
                Marker(state = rememberUpdatedMarkerState(position = LatLng(report.latitude, report.longitude)), title = report.category, snippet = "Severity: ${report.severity}/5")
            }
        }
    }
}

@Composable
private fun ReportScreen(language: AppLanguage, repository: FirebaseRepository, userLocation: LatLng?, onRefreshGps: () -> Unit, onMessage: (UiMessage) -> Unit) {
    val context = LocalContext.current
    var residentName by remember { mutableStateOf("") }
    var locationText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        if (!data.isNullOrEmpty()) note = if (note.isBlank()) data[0] else "$note ${data[0]}"
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photoUri = it }

    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Text(text = language.text("New Report", "ಹೊಸ ವರದಿ"), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = EcoGreen)
            Text(text = language.text("Submit details for Panchayat action.", "ಪಂಚಾಯತ್ ಕ್ರಮಕ್ಕಾಗಿ ವಿವರಗಳನ್ನು ಸಲ್ಲಿಸಿ."), fontSize = 13.sp, color = Color.Gray)
        }
        
        item {
            SectionCard {
                OutlinedTextField(
                    value = residentName, onValueChange = { residentName = it }, 
                    label = { Text(language.text("Your Name", "ನಿಮ್ಮ ಹೆಸರು")) }, 
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null, tint = EcoGreen) }
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = locationText, onValueChange = { locationText = it }, 
                    label = { Text(language.text("Area Description", "ಸ್ಥಳ")) }, 
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null, tint = EcoGreen) }
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onRefreshGps,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SoftLeaf, contentColor = EcoGreen)
                ) {
                    Icon(Icons.Filled.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (userLocation == null) language.text("Capture GPS", "GPS ಸೆರೆಹಿಡಿಯಿರಿ") else language.text("GPS Captured ✅", "GPS ಪಡೆಯಲಾಗಿದೆ ✅"), fontWeight = FontWeight.Bold)
                }
            }
        }
        
        item {
            SectionCard {
                OutlinedTextField(
                    value = note, onValueChange = { note = it }, 
                    label = { Text(language.text("Details (Speak or type)", "ಟಿಪ್ಪಣಿ")) }, 
                    modifier = Modifier.fillMaxWidth(), minLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    trailingIcon = {
                        IconButton(onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == AppLanguage.Kannada) "kn-IN" else "en-US")
                            }
                            try { voiceLauncher.launch(intent) } catch (_: Exception) {}
                        }) { Icon(Icons.Filled.Mic, contentDescription = null, tint = EcoGreen) }
                    }
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { photoPicker.launch("image/*") }, 
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.LightGray.copy(alpha = 0.2f), contentColor = Color.DarkGray)
                    ) {
                        Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (photoUri == null) "Photo" else "OK")
                    }
                    Button(
                        enabled = !isSubmitting,
                        onClick = {
                            if (userLocation == null) { onMessage(UiMessage(language.text("Capture GPS first", "ಮೊದಲು GPS ಪಡೆಯಿರಿ"), true)); return@Button }
                            isSubmitting = true
                            val report = WasteReport(residentName = residentName, locationText = locationText, latitude = userLocation.latitude, longitude = userLocation.longitude, category = "Blackspot", severity = 3, note = note)
                            repository.submitReport(context, report, photoUri) { success, res -> isSubmitting = false; onMessage(UiMessage(res, !success)); if (success) { residentName = ""; locationText = ""; note = ""; photoUri = null } }
                        },
                        modifier = Modifier.weight(1.5f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EcoGreen)
                    ) {
                        Text(if (isSubmitting) "..." else language.text("Submit Report", "ವರದಿ ಸಲ್ಲಿಸಿ"), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MyReportsScreen(language: AppLanguage, reports: List<WasteReport>) {
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(text = language.text("Track Your Reports", "ನಿಮ್ಮ ವರದಿಗಳ ಜಾಡು"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = EcoGreen) }
        if (reports.isEmpty()) {
            item { Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { Text(language.text("No reports yet.", "ಇನ್ನೂ ವರದಿಗಳಿಲ್ಲ."), color = Color.Gray) } }
        }
        items(reports) { report ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(modifier = Modifier.size(44.dp), shape = CircleShape, color = if (report.status == "Resolved") Color(0xFFE8F5E9) else Color(0xFFFFF3E0)) {
                        Icon(if (report.status == "Resolved") Icons.Filled.CheckCircle else Icons.Filled.Pending, contentDescription = null, tint = if (report.status == "Resolved") Color.Green else AlertGold, modifier = Modifier.padding(10.dp))
                    }
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(report.locationText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("${report.category} • ${report.status}", fontSize = 12.sp, color = Color.Gray)
                    }
                    Text(report.createdAt.timeAgo(), fontSize = 10.sp, color = Color.LightGray)
                }
            }
        }
    }
}

@Composable
private fun WasteGuideScreen(language: AppLanguage) {
    val items = listOf(
        Triple(language.text("Wet Waste", "ಒದ್ದೆ ಕಸ"), Icons.Filled.Restaurant, Color(0xFF4CAF50)),
        Triple(language.text("Dry Waste", "ಒಣ ಕಸ"), Icons.Filled.Inventory, Color(0xFF2196F3)),
        Triple(language.text("Dangerous", "ಅಪಾಯಕಾರಿ"), Icons.Filled.Warning, Color(0xFFF44336))
    )
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text(text = language.text("Segregation Guide", "ವಿಂಗಡಣೆ ಮಾರ್ಗದರ್ಶಿ"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = EcoGreen) }
        items(items) { item ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(54.dp).background(item.third.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(item.second, contentDescription = null, tint = item.third, modifier = Modifier.size(30.dp))
                    }
                    Spacer(modifier = Modifier.width(20.dp))
                    Column {
                        Text(item.first, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                        Text(language.text("Click to see details", "ವಿವರಗಳಿಗಾಗಿ ಕ್ಲಿಕ್ ಮಾಡಿ"), fontSize = 12.sp, color = Color.Gray)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminScreen(language: AppLanguage, repository: FirebaseRepository, reports: List<WasteReport>, onMessage: (UiMessage) -> Unit) {
    val context = LocalContext.current
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text(text = "Panchayat Dashboard", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = EcoGreen) }
        item { 
            Surface(modifier = Modifier.fillMaxWidth().height(250.dp), shape = RoundedCornerShape(20.dp), shadowElevation = 4.dp) {
                LiveGoogleMap(language = language, tractorLatLng = null, userLocation = null, homeLocation = null, reports = reports, hasLocationPermission = false, showReportMarkers = true, modifier = Modifier.fillMaxSize())
            }
        }
        items(reports) { report ->
            SectionCard {
                Row {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(report.locationText, fontWeight = FontWeight.Bold)
                        Text(report.note, fontSize = 12.sp, color = Color.Gray, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(color = SoftLeaf, shape = RoundedCornerShape(8.dp)) {
                        Text(report.status, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EcoGreen)
                    }
                }
                Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { repository.updateReportStatus(report.id, "Resolved") { s, r -> onMessage(UiMessage(r, !s)) } }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = EcoGreen)) { Text("Resolve") }
                    OutlinedButton(onClick = {
                        val gmmIntentUri = "google.navigation:q=${report.latitude},${report.longitude}".toUri()
                        context.startActivity(Intent(Intent.ACTION_VIEW, gmmIntentUri).setPackage("com.google.android.apps.maps"))
                        repository.updateReportStatus(report.id, "Assigned") { _, _ -> }
                    }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, EcoGreen)) { Text("Navigate", color = EcoGreen) }
                }
            }
        }
    }
}

@Composable
private fun DriverScreen(hasLocationPermission: Boolean, reports: List<WasteReport>, onRequestPermission: () -> Unit) {
    val context = LocalContext.current
    val assigned = reports.filter { it.status == "Assigned" }
    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            SectionCard {
                Text(text = "Driver Control", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = EcoGreen)
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { if (hasLocationPermission) context.startForegroundServiceCompat(DriverTrackingService::class.java) else onRequestPermission() }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = EcoGreen)) { Text("Start Live GPS") }
                    OutlinedButton(onClick = { context.stopService(Intent(context, DriverTrackingService::class.java)) }, modifier = Modifier.weight(0.8f), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, EcoGreen)) { Text("Stop", color = EcoGreen) }
                }
            }
        }
        item { Text("Tasks to Collect", fontWeight = FontWeight.Bold, color = Color.Gray) }
        items(assigned) { task ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.locationText, fontWeight = FontWeight.Bold)
                        Text(task.category, fontSize = 12.sp, color = Color.Gray)
                    }
                    IconButton(onClick = { 
                        val uri = "google.navigation:q=${task.latitude},${task.longitude}".toUri()
                        context.startActivity(Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps"))
                    }) { Icon(Icons.Filled.Directions, contentDescription = null, tint = EcoGreen) }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier, 
        shape = RoundedCornerShape(16.dp), 
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.15f))
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            Text(label, color = color.copy(alpha = 0.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusMessage(modifier: Modifier = Modifier, message: UiMessage, onDismiss: () -> Unit) {
    Surface(
        modifier = modifier, 
        shape = RoundedCornerShape(16.dp), 
        color = if (message.isError) Color(0xFFFFEBEE) else Color(0xFFE8F5E9), 
        shadowElevation = 6.dp
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (message.isError) Icons.Filled.Error else Icons.Filled.CheckCircle, contentDescription = null, tint = if (message.isError) Color.Red else EcoGreen)
            Spacer(modifier = Modifier.width(12.dp))
            Text(text = message.text, modifier = Modifier.weight(1f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            TextButton(onClick = onDismiss) { Text("OK", fontWeight = FontWeight.Bold, color = EcoGreen) }
        }
    }
}

private fun TractorLocation.validLatLng(): LatLng? = if (latitude != 0.0) LatLng(latitude, longitude) else null
private fun Context.hasLocationPermission(): Boolean = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

@SuppressLint("MissingPermission")
private fun Context.loadCurrentLocation(onLocation: (LatLng) -> Unit) {
    if (!hasLocationPermission()) return
    val client = LocationServices.getFusedLocationProviderClient(this)
    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token).addOnSuccessListener { if (it != null) onLocation(LatLng(it.latitude, it.longitude)) }
}

private fun Context.startForegroundServiceCompat(serviceClass: Class<*>) {
    val intent = Intent(this, serviceClass)
    ContextCompat.startForegroundService(this, intent)
}

private fun Context.saveHome(latLng: LatLng) { 
    getSharedPreferences("grama_prefs", Context.MODE_PRIVATE).edit {
        putFloat("h_lat", latLng.latitude.toFloat())
        putFloat("h_lng", latLng.longitude.toFloat())
    }
}

private fun Context.getSavedHome(): LatLng? {
    val prefs = getSharedPreferences("grama_prefs", Context.MODE_PRIVATE)
    val lat = prefs.getFloat("h_lat", 0f)
    if (lat == 0f) return null
    return LatLng(lat.toDouble(), prefs.getFloat("h_lng", 0f).toDouble())
}

private fun Long.timeAgo(): String {
    val mins = (System.currentTimeMillis() - this) / 60000L
    return if (mins < 1) "Just now" else if (mins < 60) "$mins m ago" else SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(this))
}

private fun bitmapDescriptorFromVector(context: Context, vectorResId: Int): BitmapDescriptor? {
    val drawable = ContextCompat.getDrawable(context, vectorResId) ?: return null
    drawable.setBounds(0, 0, drawable.intrinsicWidth, drawable.intrinsicHeight)
    val bitmap = createBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight, Bitmap.Config.ARGB_8888)
    drawable.draw(Canvas(bitmap))
    return BitmapDescriptorFactory.fromBitmap(bitmap)
}

val mapStyleJson = """
[
  { "featureType": "poi", "stylers": [ { "visibility": "off" } ] },
  { "featureType": "transit", "stylers": [ { "visibility": "off" } ] }
]
""".trimIndent()
