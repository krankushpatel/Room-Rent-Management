package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PublicPropertyListing
import com.example.data.model.VacantRoomPreview
import com.example.ui.components.AdaptiveContentContainer
import com.example.ui.components.AppSectionCard
import com.example.ui.components.AppSheetHeader
import com.example.ui.components.AppStatusPill
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.AppTheme
import com.example.util.LocationCaptureResult
import com.example.util.PropertyLocationUtils
import kotlinx.coroutines.launch
import java.util.Locale

private enum class NearbySortOption {
    NEAREST,
    LOWEST_RENT,
    MOST_ROOMS
}

@Composable
fun NearbyRoomsScreen(
    properties: List<PublicPropertyListing>,
    isLoading: Boolean,
    errorMessage: String?,
    hasSearched: Boolean,
    isGuest: Boolean,
    isLinkedActive: Boolean,
    selectedLanguage: String,
    onSearch: (userLat: Double?, userLng: Double?, radiusKm: Double, queryText: String) -> Unit,
    onBack: () -> Unit,
    onGoToCodeConnect: (() -> Unit)? = null
) {
    BackHandler { onBack() }

    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    var searchQuery by remember { mutableStateOf("") }
    var userLat by remember { mutableStateOf<Double?>(null) }
    var userLng by remember { mutableStateOf<Double?>(null) }
    var detectedCityLabel by remember { mutableStateOf("") }
    var selectedRadiusKm by remember { mutableDoubleStateOf(10.0) } // 0.0 = All distances
    var sortOption by remember { mutableStateOf(NearbySortOption.NEAREST) }
    var isCapturingGps by remember { mutableStateOf(false) }
    var gpsStatusError by remember { mutableStateOf<String?>(null) }
    var showGpsSettingsAction by remember { mutableStateOf(false) }
    var showPermissionSettingsAction by remember { mutableStateOf(false) }
    var selectedProperty by remember { mutableStateOf<PublicPropertyListing?>(null) }

    val hasGpsLock = PropertyLocationUtils.isValidCoordinates(userLat, userLng)

    // Initial load: fetch available listings right away for signed-in renters
    LaunchedEffect(isGuest) {
        if (!isGuest && !hasSearched) {
            onSearch(null, null, 0.0, "")
        }
    }

    fun executeSearch(
        lat: Double? = userLat,
        lng: Double? = userLng,
        radius: Double = selectedRadiusKm,
        query: String = searchQuery
    ) {
        keyboardController?.hide()
        onSearch(lat, lng, radius, query.trim())
    }

    fun captureLiveLocationAndSearch() {
        if (isCapturingGps) return
        scope.launch {
            isCapturingGps = true
            gpsStatusError = null
            showGpsSettingsAction = false
            showPermissionSettingsAction = false
            try {
                when (val result = PropertyLocationUtils.captureCurrentPropertyLocation(context, isHindi)) {
                    is LocationCaptureResult.Success -> {
                        userLat = result.latitude
                        userLng = result.longitude
                        detectedCityLabel = result.suggestedAddress.city.ifBlank {
                            result.suggestedAddress.pincode
                        }
                        searchQuery = ""
                        if (selectedRadiusKm <= 0.0) selectedRadiusKm = 10.0
                        sortOption = NearbySortOption.NEAREST
                        executeSearch(
                            lat = result.latitude,
                            lng = result.longitude,
                            radius = selectedRadiusKm,
                            query = ""
                        )
                    }
                    LocationCaptureResult.PermissionRequired -> {
                        showPermissionSettingsAction = true
                        gpsStatusError = if (isHindi) {
                            "आस-पास के कमरे खोजने के लिए लोकेशन अनुमति (Location Permission) दें या ऊपर शहर/पिनकोड से खोजें।"
                        } else {
                            "Allow Location permission to find rooms near you, or search by City / Pincode above."
                        }
                    }
                    LocationCaptureResult.GpsDisabled -> {
                        showGpsSettingsAction = true
                        gpsStatusError = if (isHindi) {
                            "फ़ोन का GPS / Location बंद है। इसे चालू करें या शहर/पिनकोड डालकर खोजें।"
                        } else {
                            "Phone GPS is turned off. Enable Location or search by City / Pincode."
                        }
                    }
                    is LocationCaptureResult.Error -> {
                        gpsStatusError = result.message
                    }
                }
            } finally {
                isCapturingGps = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
            (grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        if (granted) {
            showPermissionSettingsAction = false
            captureLiveLocationAndSearch()
        } else {
            showPermissionSettingsAction = true
            gpsStatusError = if (isHindi) {
                "लोकेशन अनुमति अस्वीकृत है। आप शहर या पिनकोड टाइप करके भी खाली कमरे खोज सकते हैं।"
            } else {
                "Location permission denied. You can still search vacant rooms by entering a City or Pincode."
            }
        }
    }

    fun requestGpsSearch() {
        if (PropertyLocationUtils.hasLocationPermission(context)) {
            captureLiveLocationAndSearch()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val sortedProperties = remember(properties, sortOption) {
        when (sortOption) {
            NearbySortOption.NEAREST -> properties.sortedWith(
                compareBy<PublicPropertyListing>({ it.distanceKm ?: Double.MAX_VALUE }, { -it.updatedAt })
            )
            NearbySortOption.LOWEST_RENT -> properties.sortedWith(
                compareBy<PublicPropertyListing>(
                    { if (it.minRent > 0.0) it.minRent else Double.MAX_VALUE },
                    { it.distanceKm ?: Double.MAX_VALUE }
                )
            )
            NearbySortOption.MOST_ROOMS -> properties.sortedWith(
                compareByDescending<PublicPropertyListing> { it.vacantRoomsCount }
                    .thenBy { it.distanceKm ?: Double.MAX_VALUE }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("nearby_rooms_screen")
    ) {
        // Top Header Bar
        Surface(
            color = colors.surfaceCard,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nearby_rooms_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isHindi) "वापस जाएं" else "Go back",
                            tint = colors.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "आस-पास खाली कमरे खोजें" else "Find Nearby Vacant Rooms",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hasGpsLock) {
                                val place = detectedCityLabel.ifBlank { if (isHindi) "आपकी लाइव लोकेशन" else "Your live GPS" }
                                if (selectedRadiusKm > 0.0) {
                                    if (isHindi) "$place • ${selectedRadiusKm.toInt()} किमी के अंदर"
                                    else "$place • Within ${selectedRadiusKm.toInt()} km"
                                } else {
                                    if (isHindi) "$place • सभी उपलब्ध कमरे" else "$place • All available rooms"
                                }
                            } else {
                                if (isHindi) "लाइव GPS या शहर / पिनकोड से खोजें" else "Search by live GPS, city, area, or pincode"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { executeSearch() },
                        enabled = !isLoading && !isGuest,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("nearby_rooms_refresh_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = if (isHindi) "रिफ्रेश करें" else "Refresh",
                            tint = colors.accentBlue
                        )
                    }
                }
                HorizontalDivider(color = colors.borderLight)
            }
        }

        if (isGuest) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                AdaptiveContentContainer(maxWidth = 600.dp) {
                    AppSectionCard(
                        containerColor = colors.surfaceCard,
                        borderColor = colors.border
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Explore,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(42.dp)
                            )
                            Text(
                                text = if (isHindi) "Google साइन-इन आवश्यक है" else "Google Sign-In Required",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) {
                                    "आस-पास के खाली कमरों की लाइव लिस्ट देखने के लिए अपने Google अकाउंट से लॉगिन करें।"
                                } else {
                                    "Please sign in with your Google account to browse nearby vacant room listings."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            return
        }

        AdaptiveContentContainer(
            maxWidth = 760.dp,
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Search & GPS Controls Card
                item(key = "search_controls") {
                    AppSectionCard(
                        containerColor = colors.surfaceCard,
                        borderColor = colors.borderLight,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(80) },
                            placeholder = {
                                Text(
                                    text = if (isHindi) "शहर, इलाका या 6-अंकीय पिनकोड (जैसे: Patna / 800001)"
                                    else "City, area, landmark, or 6-digit pincode",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, tint = colors.accentBlue)
                            },
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(
                                        onClick = {
                                            searchQuery = ""
                                            executeSearch(query = "")
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = if (isHindi) "साफ़ करें" else "Clear",
                                            tint = colors.textMuted
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = { executeSearch() }
                            ),
                            colors = appThemeOutlinedTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("nearby_search_input")
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { requestGpsSearch() },
                                enabled = !isCapturingGps && !isLoading,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.brandPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .heightIn(min = 48.dp)
                                    .testTag("nearby_use_gps_btn")
                            ) {
                                if (isCapturingGps) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (isHindi) "GPS खोज रहे..." else "Locating...",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                } else {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isHindi) "मेरे पास (Live GPS)" else "Near Me (GPS)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { executeSearch() },
                                enabled = !isLoading,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.65f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(0.95f)
                                    .heightIn(min = 48.dp)
                                    .testTag("nearby_search_submit_btn")
                            ) {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (searchQuery.isBlank()) {
                                        if (isHindi) "सभी देखें" else "Show All"
                                    } else {
                                        if (isHindi) "खोजें" else "Search"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        // GPS Permission / Service Recovery Banner
                        if (!gpsStatusError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.rentDueBg,
                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = colors.rentDueText,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = gpsStatusError!!,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.rentDueText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (showGpsSettingsAction) {
                                        OutlinedButton(
                                            onClick = {
                                                try {
                                                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                                } catch (_: Exception) {}
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "Location सेटिंग्स खोलें" else "Open Location Settings",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else if (showPermissionSettingsAction) {
                                        OutlinedButton(
                                            onClick = {
                                                try {
                                                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                    context.startActivity(intent)
                                                } catch (_: Exception) {}
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "ऐप अनुमति सेटिंग्स खोलें" else "Open App Settings",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Radius Filter Row (when GPS is active)
                        if (hasGpsLock && searchQuery.isBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GpsFixed,
                                    contentDescription = null,
                                    tint = colors.brandPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                val radiusOptions = listOf(2.0, 5.0, 10.0, 25.0, 0.0)
                                radiusOptions.forEach { radius ->
                                    val isSelected = selectedRadiusKm == radius
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedRadiusKm = radius
                                            executeSearch(radius = radius)
                                        },
                                        label = {
                                            Text(
                                                text = if (radius <= 0.0) {
                                                    if (isHindi) "सभी दूरी" else "Any Distance"
                                                } else {
                                                    if (isHindi) "${radius.toInt()} किमी" else "${radius.toInt()} km"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        },
                                        modifier = Modifier.testTag("radius_chip_${radius.toInt()}")
                                    )
                                }
                            }
                        }

                        // Sort Chips Row
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "क्रम:" else "Sort:",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                            val sortItems = listOf(
                                NearbySortOption.NEAREST to (if (isHindi) "सबसे पास" else "Nearest"),
                                NearbySortOption.LOWEST_RENT to (if (isHindi) "कम किराया" else "Lowest Rent"),
                                NearbySortOption.MOST_ROOMS to (if (isHindi) "ज़्यादा कमरे" else "Most Vacant")
                            )
                            sortItems.forEach { (option, label) ->
                                FilterChip(
                                    selected = sortOption == option,
                                    onClick = { sortOption = option },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Cloud Query Error Banner
                if (!errorMessage.isNullOrBlank()) {
                    item(key = "query_error") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.rentDueBg,
                            border = BorderStroke(1.dp, colors.rentDueBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = colors.rentDueText)
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.rentDueText,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Loading Indicator
                if (isLoading) {
                    item(key = "loading_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = colors.brandPrimary)
                                Text(
                                    text = if (isHindi) "आस-पास के खाली कमरे खोजे जा रहे हैं..." else "Searching vacant rooms nearby...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                } else if (sortedProperties.isEmpty()) {
                    // Empty State Card
                    item(key = "empty_state") {
                        AppSectionCard(
                            containerColor = colors.surfaceCard,
                            borderColor = colors.borderLight,
                            contentPadding = PaddingValues(20.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentBlue.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = colors.accentBlue,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "कोई खाली कमरा नहीं मिला" else "No Vacant Rooms Found Here",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = if (hasGpsLock && selectedRadiusKm > 0.0 && searchQuery.isBlank()) {
                                        if (isHindi) {
                                            "${selectedRadiusKm.toInt()} किमी के अंदर कोई पब्लिक खाली कमरा नहीं मिला। दायरा बढ़ाएं या सभी उपलब्ध प्रॉपर्टी देखें।"
                                        } else {
                                            "No publicly listed vacant rooms within ${selectedRadiusKm.toInt()} km. Try expanding the radius or viewing all available listings."
                                        }
                                    } else {
                                        if (isHindi) {
                                            "इस शहर/पिनकोड में अभी कोई पब्लिक खाली कमरा लिस्टेड नहीं है। किसी अन्य शहर से खोजें या सभी उपलब्ध प्रॉपर्टी देखें।"
                                        } else {
                                            "No public vacant rooms match this search yet. Try another city/pincode or view all available listings."
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 19.sp
                                )

                                OutlinedButton(
                                    onClick = {
                                        searchQuery = ""
                                        selectedRadiusKm = 0.0
                                        executeSearch(radius = 0.0, query = "")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("nearby_show_all_fallback_btn")
                                ) {
                                    Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isHindi) "सभी उपलब्ध खाली कमरे देखें" else "Browse All Available Rooms",
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Results Summary Count
                    item(key = "results_header") {
                        val totalVacant = sortedProperties.sumOf { it.vacantRoomsCount }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) {
                                    "${sortedProperties.size} प्रॉपर्टी मिलीं • कुल $totalVacant खाली कमरे"
                                } else {
                                    "${sortedProperties.size} Properties Found • $totalVacant Vacant Rooms"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary
                            )
                            Text(
                                text = if (isHindi) "विवरण के लिए टैप करें" else "Tap for rooms",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accentBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Property Listing Cards
                    items(sortedProperties, key = { it.ownerUid }) { listing ->
                        NearbyPropertyCard(
                            listing = listing,
                            isHindi = isHindi,
                            onClick = { selectedProperty = listing },
                            onNavigate = {
                                val opened = PropertyLocationUtils.openDirectionsInMaps(
                                    context = context,
                                    latitude = listing.latitude,
                                    longitude = listing.longitude,
                                    fallbackAddress = listing.fullFormattedAddress,
                                    label = listing.displayTitle
                                )
                                if (!opened) {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "Google Maps उपलब्ध नहीं है" else "Maps app not available",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onCall = {
                                val opened = PropertyLocationUtils.openPhoneDialer(context, listing.contactPhone)
                                if (!opened) {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "कॉल ऐप उपलब्ध नहीं है" else "Dialer not available",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onWhatsApp = {
                                val opened = PropertyLocationUtils.openWhatsAppRoomInquiry(
                                    context = context,
                                    phone = listing.contactPhone,
                                    propertyTitle = listing.displayTitle,
                                    city = listing.city,
                                    isHindi = isHindi
                                )
                                if (!opened) {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "व्हाट्सएप उपलब्ध नहीं है" else "WhatsApp not available",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Property Detail Dialog (Full Room Breakdown + Directions + Contact)
    selectedProperty?.let { property ->
        NearbyPropertyDetailDialog(
            listing = property,
            isHindi = isHindi,
            showConnectCodeCta = !isLinkedActive && onGoToCodeConnect != null,
            onDismiss = { selectedProperty = null },
            onNavigate = {
                val opened = PropertyLocationUtils.openDirectionsInMaps(
                    context = context,
                    latitude = property.latitude,
                    longitude = property.longitude,
                    fallbackAddress = property.fullFormattedAddress,
                    label = property.displayTitle
                )
                if (!opened) {
                    Toast.makeText(
                        context,
                        if (isHindi) "Google Maps उपलब्ध नहीं है" else "Maps app not available",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onCall = {
                PropertyLocationUtils.openPhoneDialer(context, property.contactPhone)
            },
            onWhatsApp = {
                PropertyLocationUtils.openWhatsAppRoomInquiry(
                    context = context,
                    phone = property.contactPhone,
                    propertyTitle = property.displayTitle,
                    city = property.city,
                    isHindi = isHindi
                )
            },
            onGoToCodeConnect = {
                selectedProperty = null
                onGoToCodeConnect?.invoke()
            }
        )
    }
}

@Composable
private fun NearbyPropertyCard(
    listing: PublicPropertyListing,
    isHindi: Boolean,
    onClick: () -> Unit,
    onNavigate: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit
) {
    val colors = AppTheme.colors
    val distanceLabel = if (isHindi) listing.formattedDistanceHindi() else listing.formattedDistance

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.borderLight),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("nearby_property_card_${listing.ownerUid}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Title Row + Vacant Rooms Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.brandPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Apartment,
                            contentDescription = null,
                            tint = colors.brandPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = listing.displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (listing.ownerName.isNotBlank() &&
                            !listing.ownerName.equals(listing.displayTitle, ignoreCase = true)
                        ) {
                            Text(
                                text = if (isHindi) "मालिक: ${listing.ownerName}" else "Owner: ${listing.ownerName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                AppStatusPill(
                    text = if (isHindi) {
                        "${listing.vacantRoomsCount} खाली"
                    } else {
                        "${listing.vacantRoomsCount} Vacant"
                    },
                    backgroundColor = colors.rentPaidBg,
                    textColor = colors.rentPaidText,
                    borderColor = colors.rentPaidBorder
                )
            }

            // Distance + Area / Landmark Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Place,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(16.dp)
                )
                val areaText = buildString {
                    if (!distanceLabel.isNullOrBlank()) {
                        append(distanceLabel)
                        if (listing.shortAreaLabel.isNotBlank()) append(" • ")
                    }
                    append(
                        listing.shortAreaLabel.ifBlank {
                            if (isHindi) "GPS लोकेशन उपलब्ध" else "GPS location available"
                        }
                    )
                }
                Text(
                    text = areaText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Rent & Electricity Summary Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, colors.borderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isHindi) "मासिक किराया" else "Monthly Rent",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = listing.formattedRentRange,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }
                    if (listing.electricityUnitRate > 0.0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = null,
                                tint = colors.powerAmberText,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "₹${String.format(Locale.ENGLISH, "%.0f", listing.electricityUnitRate)}/unit",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.powerAmberText
                            )
                        }
                    }
                }
            }

            // Quick Actions: Directions + Call + WhatsApp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onNavigate,
                    enabled = listing.hasCoordinates || listing.fullFormattedAddress.isNotBlank(),
                    shape = RoundedCornerShape(11.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandPrimary,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("nearby_directions_btn_${listing.ownerUid}")
                ) {
                    Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "रास्ता देखें" else "Directions",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                if (listing.hasPublicPhone) {
                    OutlinedButton(
                        onClick = onCall,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.6f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 48.dp)
                            .testTag("nearby_call_btn_${listing.ownerUid}")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHindi) "कॉल" else "Call",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = onWhatsApp,
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, colors.rentPaidBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentPaidText),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("nearby_whatsapp_btn_${listing.ownerUid}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Chat,
                            contentDescription = if (isHindi) "व्हाट्सएप" else "WhatsApp",
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyPropertyDetailDialog(
    listing: PublicPropertyListing,
    isHindi: Boolean,
    showConnectCodeCta: Boolean,
    onDismiss: () -> Unit,
    onNavigate: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onGoToCodeConnect: () -> Unit
) {
    val colors = AppTheme.colors
    val vacantRooms = remember(listing.vacantRoomsSummary) { listing.parsedVacantRooms() }
    val distanceLabel = if (isHindi) listing.formattedDistanceHindi() else listing.formattedDistance

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AdaptiveContentContainer(
            maxWidth = 620.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 20.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.border),
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 760.dp)
                    .testTag("nearby_property_detail_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        AppSheetHeader(
                            title = listing.displayTitle,
                            subtitle = buildString {
                                if (listing.ownerName.isNotBlank()) {
                                    append(if (isHindi) "मालिक: ${listing.ownerName}" else "Owner: ${listing.ownerName}")
                                }
                                if (!distanceLabel.isNullOrBlank()) {
                                    if (isNotEmpty()) append(" • ")
                                    append(distanceLabel)
                                }
                            }.ifBlank { if (isHindi) "उपलब्ध कमरे" else "Available Vacant Rooms" },
                            icon = Icons.Default.Apartment,
                            iconTint = colors.brandPrimary,
                            onClose = onDismiss,
                            closeTestTag = "close_nearby_detail_dialog_btn"
                        )
                    }
                    HorizontalDivider(color = colors.borderLight)

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Address & GPS Summary Card
                        AppSectionCard(
                            containerColor = colors.surfaceCard,
                            borderColor = colors.borderLight,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) "घर का पता व लोकेशन" else "Property Address & Location",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                AppStatusPill(
                                    text = if (isHindi) "${listing.vacantRoomsCount} खाली कमरे" else "${listing.vacantRoomsCount} Vacant",
                                    backgroundColor = colors.rentPaidBg,
                                    textColor = colors.rentPaidText,
                                    borderColor = colors.rentPaidBorder
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = listing.fullFormattedAddress.ifBlank {
                                    if (isHindi) "सटीक GPS पिन सेव है — नीचे Google Maps से रास्ता देखें"
                                    else "Exact GPS pin saved — tap Navigate below for turn-by-turn directions"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textPrimary,
                                lineHeight = 20.sp
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Button(
                                onClick = onNavigate,
                                enabled = listing.hasCoordinates || listing.fullFormattedAddress.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.brandPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("detail_navigate_maps_btn")
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(19.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isHindi) "Google Maps से घर तक रास्ता देखें" else "Navigate in Google Maps",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (listing.hasPublicPhone) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onCall,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.65f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isHindi) "मालिक को कॉल" else "Call Owner",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = onWhatsApp,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.rentPaidBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentPaidText),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "WhatsApp",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Available Vacant Rooms List
                        AppSectionCard(
                            containerColor = colors.surfaceCard,
                            borderColor = colors.borderLight,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isHindi) "उपलब्ध खाली कमरे (${listing.vacantRoomsCount})" else "Available Vacant Rooms (${listing.vacantRoomsCount})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (vacantRooms.isEmpty()) {
                                Text(
                                    text = if (isHindi) {
                                        "किराया: ${listing.formattedRentRange}"
                                    } else {
                                        "Rent range: ${listing.formattedRentRange}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    vacantRooms.forEach { room ->
                                        VacantRoomPreviewRow(room = room, isHindi = isHindi)
                                    }
                                }
                            }
                        }

                        // Next Step Guidance (Zero-Leak Security Flow)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.advancePurpleBg.copy(alpha = if (colors.isDark) 0.45f else 0.75f),
                            border = BorderStroke(1.dp, colors.advancePurpleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = null,
                                        tint = colors.accentBlue,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(17.dp)
                                    )
                                    Text(
                                        text = if (isHindi) {
                                            "कमरा देखने के बाद जब आप रूम फाइनल कर लें, तो मकान मालिक से उनका 8-अंकीय प्रॉपर्टी कोड लें और ऐप में जुड़ जाएं।"
                                        } else {
                                            "After visiting and finalizing your room, ask the owner for their 8-digit Property Code to link your room and manage bills here."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textPrimary,
                                        lineHeight = 18.sp
                                    )
                                }

                                if (showConnectCodeCta) {
                                    OutlinedButton(
                                        onClick = onGoToCodeConnect,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.accentBlue),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isHindi) "कोड मिल गया? अभी जुड़ें" else "Got the Owner Code? Connect Now",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VacantRoomPreviewRow(
    room: VacantRoomPreview,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.borderLight),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isHindi) "कमरा ${room.roomNumber}" else "Room ${room.roomNumber}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                val metaParts = buildList {
                    if (room.floor.isNotBlank()) add(room.floor)
                    if (room.waterBill > 0.0) {
                        add(if (isHindi) "पानी ₹${room.waterBill.toInt()}" else "Water ₹${room.waterBill.toInt()}")
                    }
                    if (room.electricityUnitRate > 0.0) {
                        add("⚡ ₹${String.format(Locale.ENGLISH, "%.0f", room.electricityUnitRate)}/unit")
                    }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (room.monthlyRent > 0.0) {
                        "₹${"%,.0f".format(Locale.ENGLISH, room.monthlyRent)}"
                    } else {
                        if (isHindi) "पूछें" else "Ask"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.rentPaidText
                )
                Text(
                    text = if (isHindi) "/ माह" else "/ month",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}
