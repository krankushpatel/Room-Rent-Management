package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PropertyLocationData
import com.example.ui.theme.AppTheme
import com.example.util.LocationCaptureResult
import com.example.util.PropertyLocationUtils
import com.example.util.ReverseGeocodeResult
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PropertyLocationDialog(
    currentLocation: PropertyLocationData,
    ownerName: String,
    selectedLanguage: String,
    vacantRoomsCount: Int = 0,
    onDismiss: () -> Unit,
    onSaveLocation: (PropertyLocationData) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var latitude by remember(currentLocation) { mutableStateOf(currentLocation.latitude) }
    var longitude by remember(currentLocation) { mutableStateOf(currentLocation.longitude) }
    var geohash by remember(currentLocation) { mutableStateOf(currentLocation.geohash) }
    var accuracyMeters by remember(currentLocation) { mutableStateOf(currentLocation.accuracyMeters) }
    var addressLine by remember(currentLocation) { mutableStateOf(currentLocation.addressLine) }
    var landmark by remember(currentLocation) { mutableStateOf(currentLocation.landmark) }
    var city by remember(currentLocation) { mutableStateOf(currentLocation.city) }
    var pincode by remember(currentLocation) { mutableStateOf(currentLocation.pincode) }
    var propertyTitle by remember(currentLocation) { mutableStateOf(currentLocation.propertyTitle) }
    var contactPhone by remember(currentLocation) { mutableStateOf(currentLocation.contactPhone) }
    var isPubliclyListed by remember(currentLocation) { mutableStateOf(currentLocation.isPubliclyListed) }
    var allowPublicContact by remember(currentLocation) { mutableStateOf(currentLocation.allowPublicContact) }

    var isCapturingGps by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }
    var showGpsSettingsAction by remember { mutableStateOf(false) }
    var showPermissionSettingsAction by remember { mutableStateOf(false) }
    var lastReverseGeocoded by remember { mutableStateOf<ReverseGeocodeResult?>(null) }

    val hasValidCoords = PropertyLocationUtils.isValidCoordinates(latitude, longitude)
    val hasAnyLocationEntered = hasValidCoords || addressLine.isNotBlank() || city.isNotBlank() || pincode.isNotBlank()

    fun performLiveLocationCapture() {
        if (isCapturingGps) return
        scope.launch {
            isCapturingGps = true
            statusError = null
            showGpsSettingsAction = false
            showPermissionSettingsAction = false
            try {
                when (val result = PropertyLocationUtils.captureCurrentPropertyLocation(context, isHindi)) {
                    is LocationCaptureResult.Success -> {
                        latitude = result.latitude
                        longitude = result.longitude
                        geohash = result.geohash
                        accuracyMeters = result.accuracyMeters
                        lastReverseGeocoded = result.suggestedAddress

                        // Auto-fill blank address fields from reverse geocoding without overwriting custom text
                        if (addressLine.isBlank() && result.suggestedAddress.addressLine.isNotBlank()) {
                            addressLine = result.suggestedAddress.addressLine
                        }
                        if (city.isBlank() && result.suggestedAddress.city.isNotBlank()) {
                            city = result.suggestedAddress.city
                        }
                        if (pincode.isBlank() && result.suggestedAddress.pincode.isNotBlank()) {
                            pincode = result.suggestedAddress.pincode
                        }

                        Toast.makeText(
                            context,
                            if (isHindi) "लाइव GPS लोकेशन कैप्चर हो गई!" else "Live GPS location captured!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    LocationCaptureResult.PermissionRequired -> {
                        showPermissionSettingsAction = true
                        statusError = if (isHindi) {
                            "लाइव लोकेशन कैप्चर करने के लिए लोकेशन अनुमति (Location Permission) आवश्यक है।"
                        } else {
                            "Location permission is required to capture your property's live GPS coordinates."
                        }
                    }
                    LocationCaptureResult.GpsDisabled -> {
                        showGpsSettingsAction = true
                        statusError = if (isHindi) {
                            "आपके फ़ोन का GPS / Location बंद है। कृपया Location चालू करें और फिर कोशिश करें।"
                        } else {
                            "Phone GPS / Location is turned off. Please enable Location and try again."
                        }
                    }
                    is LocationCaptureResult.Error -> {
                        statusError = result.message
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
            performLiveLocationCapture()
        } else {
            showPermissionSettingsAction = true
            statusError = if (isHindi) {
                "लोकेशन अनुमति अस्वीकृत है। आप नीचे मैन्युअल पता सेव कर सकते हैं या सेटिंग्स से अनुमति दें।"
            } else {
                "Location permission denied. You can still save your address manually below or enable permission in Settings."
            }
        }
    }

    fun requestOrCaptureLocation() {
        if (PropertyLocationUtils.hasLocationPermission(context)) {
            performLiveLocationCapture()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AdaptiveContentContainer(
            maxWidth = 640.dp,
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
                    .testTag("property_location_dialog")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header
                    Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        AppSheetHeader(
                            title = if (isHindi) "प्रॉपर्टी लोकेशन व पता" else "Property Location & Address",
                            subtitle = if (isHindi) "घर का सटीक GPS पिन व पता सेव करें" else "Save exact GPS pin & house address",
                            icon = Icons.Default.LocationOn,
                            iconTint = colors.brandPrimary,
                            onClose = onDismiss,
                            closeTestTag = "close_property_location_dialog_btn"
                        )
                    }
                    HorizontalDivider(color = colors.borderLight)

                    // Scrollable Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Helpful Tip Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.advancePurpleBg.copy(alpha = if (colors.isDark) 0.5f else 0.75f),
                            border = BorderStroke(1.dp, colors.advancePurpleBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = null,
                                    tint = colors.accentBlue,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(18.dp)
                                )
                                Text(
                                    text = if (isHindi) {
                                        "सटीक लोकेशन (Lat/Lng) के लिए अपने घर / बिल्डिंग पर खड़े होकर 'लाइव लोकेशन कैप्चर करें' दबाएं। भविष्य में नए किरायेदार आपके नज़दीकी खाली कमरे आसानी से ढूंढ सकेंगे।"
                                    } else {
                                        "Stand at your property/house before tapping 'Capture Live Location' for the most accurate GPS pin. This prepares your property for future nearby room discovery."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textPrimary,
                                    lineHeight = 18.sp
                                )
                            }
                        }

                        // Section 1: Live GPS Coordinates Card
                        AppSectionCard(
                            containerColor = colors.surfaceCard,
                            borderColor = if (hasValidCoords) colors.rentPaidBorder else colors.borderLight,
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GpsFixed,
                                        contentDescription = null,
                                        tint = if (hasValidCoords) colors.brandPrimary else colors.accentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "1. लाइव GPS लोकेशन" else "1. Live GPS Coordinates",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                AppStatusPill(
                                    text = if (hasValidCoords) {
                                        if (isHindi) "GPS सेव है" else "GPS Ready"
                                    } else {
                                        if (isHindi) "सेट नहीं" else "Not Set"
                                    },
                                    backgroundColor = if (hasValidCoords) colors.rentPaidBg else colors.powerAmberBg,
                                    textColor = if (hasValidCoords) colors.rentPaidText else colors.powerAmberText,
                                    borderColor = if (hasValidCoords) colors.rentPaidBorder else colors.powerAmberBorder
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Primary Live Capture Button
                            Button(
                                onClick = { requestOrCaptureLocation() },
                                enabled = !isCapturingGps,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.brandPrimary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("capture_live_location_btn")
                            ) {
                                if (isCapturingGps) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (isHindi) "लाइव GPS लोकेशन प्राप्त हो रही है..." else "Capturing Live GPS...",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.MyLocation,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (hasValidCoords) {
                                            if (isHindi) "लाइव लोकेशन अपडेट करें (Recapture GPS)" else "Update Live GPS Location"
                                        } else {
                                            if (isHindi) "लाइव लोकेशन कैप्चर करें (Use Current GPS)" else "Capture Live GPS Location"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Inline Status Error + Recovery Action (GPS Settings / App Permission Settings)
                            if (!statusError.isNullOrBlank()) {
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
                                                text = statusError!!,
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
                                                    text = if (isHindi) "फ़ोन Location सेटिंग्स खोलें" else "Open Phone Location Settings",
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
                                                    text = if (isHindi) "ऐप अनुमति सेटिंग्स खोलें" else "Open App Permission Settings",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Captured Coordinates Readout + Verify on Google Maps
                            if (hasValidCoords) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.surfaceVariant,
                                    border = BorderStroke(1.dp, colors.borderLight),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isHindi) "अक्षांश (Latitude)" else "Latitude",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                                Text(
                                                    text = String.format(Locale.US, "%.6f", latitude),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.testTag("property_latitude_value")
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isHindi) "देशांतर (Longitude)" else "Longitude",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                                Text(
                                                    text = String.format(Locale.US, "%.6f", longitude),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary,
                                                    modifier = Modifier.testTag("property_longitude_value")
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val accText = accuracyMeters?.let { acc ->
                                                if (isHindi) "सटीकता: ±${acc.toInt()} मीटर" else "Accuracy: ±${acc.toInt()}m"
                                            } ?: if (isHindi) "सटीक GPS पिन" else "GPS Pin Ready"
                                            Text(
                                                text = accText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = colors.rentPaidText,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (geohash.isNotBlank()) {
                                                Text(
                                                    text = "Geo: $geohash",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    val previewLoc = PropertyLocationData(
                                                        latitude = latitude,
                                                        longitude = longitude,
                                                        geohash = geohash
                                                    )
                                                    val label = ownerName.ifBlank { "My Property" }
                                                    val opened = PropertyLocationUtils.openLocationInMaps(context, previewLoc, label)
                                                    if (!opened) {
                                                        Toast.makeText(
                                                            context,
                                                            if (isHindi) "मैप ऐप उपलब्ध नहीं है" else "No maps app available",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.6f)),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("verify_location_on_map_btn")
                                            ) {
                                                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(17.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (isHindi) "Google Maps पर जांचें" else "Verify on Google Maps",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    latitude = null
                                                    longitude = null
                                                    geohash = ""
                                                    accuracyMeters = null
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, colors.border),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                                                contentPadding = PaddingValues(horizontal = 12.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("clear_gps_location_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteOutline,
                                                    contentDescription = if (isHindi) "GPS हटाएं" else "Clear GPS",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Property Address Card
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = null,
                                        tint = colors.accentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "2. घर / बिल्डिंग का पता (Address)" else "2. Property Address",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                val geoSuggestion = lastReverseGeocoded
                                if (geoSuggestion != null && geoSuggestion.addressLine.isNotBlank() &&
                                    geoSuggestion.addressLine != addressLine
                                ) {
                                    TextButton(
                                        onClick = {
                                            addressLine = geoSuggestion.addressLine
                                            if (geoSuggestion.city.isNotBlank()) city = geoSuggestion.city
                                            if (geoSuggestion.pincode.isNotBlank()) pincode = geoSuggestion.pincode
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "GPS से भरें" else "Fill from GPS",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.accentBlue
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = addressLine,
                                onValueChange = { addressLine = it.take(300) },
                                label = {
                                    Text(if (isHindi) "मकान नंबर, गली, मोहल्ला / क्षेत्र" else "House No., Street, Area / Colony")
                                },
                                placeholder = {
                                    Text(
                                        if (isHindi) "जैसे: मकान नं. 42, शास्त्री नगर, मेन रोड"
                                        else "e.g. House No. 42, Shastri Nagar, Main Road",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Place, contentDescription = null, tint = colors.accentBlue)
                                },
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("property_address_input")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = landmark,
                                onValueChange = { landmark = it.take(150) },
                                label = {
                                    Text(if (isHindi) "पास का लैंडमार्क (वैकल्पिक)" else "Nearby Landmark (Optional)")
                                },
                                placeholder = {
                                    Text(
                                        if (isHindi) "जैसे: SBI बैंक / हनुमान मंदिर के पास"
                                        else "e.g. Near City Hospital / Metro Gate 2",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.PinDrop, contentDescription = null, tint = colors.brandPrimary)
                                },
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("property_landmark_input")
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = city,
                                    onValueChange = { city = it.take(100) },
                                    label = { Text(if (isHindi) "शहर (City)" else "City") },
                                    placeholder = { Text(if (isHindi) "जैसे: पटना" else "e.g. Patna") },
                                    leadingIcon = {
                                        Icon(Icons.Default.LocationCity, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(18.dp))
                                    },
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .testTag("property_city_input")
                                )

                                OutlinedTextField(
                                    value = pincode,
                                    onValueChange = { raw -> pincode = raw.filter { it.isDigit() }.take(6) },
                                    label = { Text(if (isHindi) "पिनकोड" else "Pincode") },
                                    placeholder = { Text("800001") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(0.95f)
                                        .testTag("property_pincode_input")
                                )
                            }

                            if (currentLocation.updatedAt > 0L) {
                                Spacer(modifier = Modifier.height(10.dp))
                                val updatedLabel = remember(currentLocation.updatedAt) {
                                    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(currentLocation.updatedAt))
                                }
                                Text(
                                    text = if (isHindi) "अंतिम अपडेट: $updatedLabel" else "Last updated: $updatedLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                            }
                        }

                        // Section 3: Public Vacant Room Listing (Phase 2 Nearby Discovery)
                        AppSectionCard(
                            containerColor = colors.surfaceCard,
                            borderColor = if (isPubliclyListed && hasAnyLocationEntered) {
                                if (vacantRoomsCount > 0) colors.rentPaidBorder else colors.powerAmberBorder
                            } else {
                                colors.borderLight
                            },
                            contentPadding = PaddingValues(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Public,
                                        contentDescription = null,
                                        tint = if (isPubliclyListed && hasAnyLocationEntered) colors.brandPrimary else colors.accentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "3. खाली कमरे पब्लिक दिखाएं" else "3. Nearby Renter Discovery",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                val badgeText = when {
                                    isPubliclyListed && hasAnyLocationEntered && vacantRoomsCount > 0 ->
                                        if (isHindi) "लाइव • $vacantRoomsCount खाली" else "Live • $vacantRoomsCount Vacant"
                                    isPubliclyListed && hasAnyLocationEntered ->
                                        if (isHindi) "सभी कमरे भरे" else "Paused • Full"
                                    else ->
                                        if (isHindi) "प्राइवेट" else "Private"
                                }
                                AppStatusPill(
                                    text = badgeText,
                                    backgroundColor = when {
                                        isPubliclyListed && hasAnyLocationEntered && vacantRoomsCount > 0 -> colors.rentPaidBg
                                        isPubliclyListed && hasAnyLocationEntered -> colors.powerAmberBg
                                        else -> colors.surfaceVariant
                                    },
                                    textColor = when {
                                        isPubliclyListed && hasAnyLocationEntered && vacantRoomsCount > 0 -> colors.rentPaidText
                                        isPubliclyListed && hasAnyLocationEntered -> colors.powerAmberText
                                        else -> colors.textMuted
                                    },
                                    borderColor = when {
                                        isPubliclyListed && hasAnyLocationEntered && vacantRoomsCount > 0 -> colors.rentPaidBorder
                                        isPubliclyListed && hasAnyLocationEntered -> colors.powerAmberBorder
                                        else -> colors.borderLight
                                    }
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "आस-पास के किरायेदारों को खाली कमरे दिखाएं"
                                        else "Show my vacant rooms to nearby renters",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isHindi) {
                                            "जब कमरे खाली होंगे तभी दिखेंगे। सभी कमरे भरने पर अपने-आप छिप जाएगा।"
                                        } else {
                                            "Only appears while rooms are empty. Auto-hides whenever all rooms are occupied."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                }
                                Switch(
                                    checked = isPubliclyListed,
                                    onCheckedChange = { checked ->
                                        if (checked && !hasAnyLocationEntered) {
                                            statusError = if (isHindi) {
                                                "पब्लिक लिस्टिंग चालू करने के लिए पहले GPS लोकेशन कैप्चर करें या पता दर्ज करें।"
                                            } else {
                                                "Capture GPS location or enter your property address before enabling public listing."
                                            }
                                        } else {
                                            statusError = null
                                            isPubliclyListed = checked
                                        }
                                    },
                                    modifier = Modifier.testTag("toggle_public_vacant_listing_switch")
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = propertyTitle,
                                onValueChange = { propertyTitle = it.take(120) },
                                label = {
                                    Text(if (isHindi) "घर / बिल्डिंग का नाम (वैकल्पिक)" else "House / Building Name (Optional)")
                                },
                                placeholder = {
                                    Text(
                                        if (isHindi) "जैसे: शांति निवास / पटेल अपार्टमेंट"
                                        else "e.g. Shanti Niwas / Green View Residency",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Apartment, contentDescription = null, tint = colors.accentBlue)
                                },
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("property_title_input")
                            )

                            if (isPubliclyListed) {
                                Spacer(modifier = Modifier.height(10.dp))

                                OutlinedTextField(
                                    value = contactPhone,
                                    onValueChange = { raw -> contactPhone = raw.filter { it.isDigit() || it == '+' }.take(15) },
                                    label = {
                                        Text(if (isHindi) "संपर्क मोबाइल नंबर (Call / WhatsApp)" else "Contact Phone (Call / WhatsApp)")
                                    },
                                    placeholder = { Text("9876543210") },
                                    leadingIcon = {
                                        Icon(Icons.Default.Phone, contentDescription = null, tint = colors.brandPrimary)
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("property_contact_phone_input")
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 10.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "कॉल व व्हाट्सएप बटन दिखाएं" else "Allow Call & WhatsApp inquiry",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isHindi) "किरायेदार आने से पहले संपर्क कर सकेंगे"
                                            else "Renters can call or message before visiting",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                    Switch(
                                        checked = allowPublicContact,
                                        onCheckedChange = { allowPublicContact = it },
                                        modifier = Modifier.testTag("toggle_allow_public_contact_switch")
                                    )
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.rentPaidBg.copy(alpha = if (colors.isDark) 0.35f else 0.7f),
                                    border = BorderStroke(1.dp, colors.rentPaidBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = null,
                                            tint = colors.rentPaidText,
                                            modifier = Modifier
                                                .padding(top = 1.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = if (isHindi) {
                                                "प्राइवेसी सुरक्षित: केवल घर का नाम, पता, GPS और खाली कमरों का किराया दिखेगा। आपका 8-अंकीय कोड, किरायेदार और बिल 100% प्राइवेट रहेंगे।"
                                            } else {
                                                "Privacy protected: Only house name, address, GPS & vacant room rent are shared. Your 8-digit code, tenants, and bills stay 100% private."
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.rentPaidText,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.borderLight)

                    // Footer Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = if (isHindi) "रद्द करें" else "Cancel",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Button(
                            onClick = {
                                val trimmedAddr = addressLine.trim()
                                val trimmedLandmark = landmark.trim()
                                val trimmedCity = city.trim()
                                val trimmedPin = pincode.filter { it.isDigit() }.take(6)
                                val trimmedTitle = propertyTitle.trim()
                                val trimmedPhone = contactPhone.filter { it.isDigit() || it == '+' }.take(15)

                                if (!hasValidCoords && trimmedAddr.isBlank() && trimmedCity.isBlank()) {
                                    statusError = if (isHindi) {
                                        "कृपया पहले लाइव GPS कैप्चर करें या घर का पता दर्ज करें।"
                                    } else {
                                        "Please capture Live GPS location or enter your property address first."
                                    }
                                    return@Button
                                }
                                if (trimmedPin.isNotBlank() && trimmedPin.length != 6) {
                                    statusError = if (isHindi) {
                                        "पिनकोड 6 अंकों का होना चाहिए।"
                                    } else {
                                        "Pincode must be 6 digits."
                                    }
                                    return@Button
                                }

                                val dataToSave = PropertyLocationData(
                                    latitude = if (hasValidCoords) latitude else null,
                                    longitude = if (hasValidCoords) longitude else null,
                                    geohash = if (hasValidCoords) {
                                        geohash.ifBlank {
                                            PropertyLocationUtils.encodeGeohash(latitude!!, longitude!!)
                                        }
                                    } else "",
                                    accuracyMeters = if (hasValidCoords) accuracyMeters else null,
                                    addressLine = trimmedAddr,
                                    landmark = trimmedLandmark,
                                    city = trimmedCity,
                                    pincode = trimmedPin,
                                    updatedAt = System.currentTimeMillis(),
                                    propertyTitle = trimmedTitle,
                                    contactPhone = trimmedPhone,
                                    isPubliclyListed = isPubliclyListed,
                                    allowPublicContact = allowPublicContact
                                )
                                onSaveLocation(dataToSave)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brandPrimary,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("save_property_location_btn")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "लोकेशन सेव करें" else "Save Location",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
