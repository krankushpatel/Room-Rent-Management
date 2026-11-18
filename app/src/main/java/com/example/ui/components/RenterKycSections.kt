package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.RenterEntity
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentDueRed
import com.example.ui.theme.RentPaidGreen
import com.example.util.FileCompressionUtils
import com.example.util.KycRoommateEntry
import com.example.util.RenterKycUtils

@Composable
fun RenterAvatarView(
    photoUrl: String?,
    size: Dp = 48.dp,
    emojiFontSize: TextUnit = 24.sp,
    borderColor: Color = AccentBlue,
    borderWidth: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val isRealImage = RenterKycUtils.isImageUriOrDataUrl(photoUrl)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(if (isRealImage) Color.Transparent else Color(0xFFDBEAFE))
            .border(borderWidth, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (isRealImage && !photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "Profile Photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(text = getAvatarEmoji(photoUrl), fontSize = emojiFontSize)
        }
    }
}

@Composable
fun ReadOnlyTenancySummaryCard(
    renter: RenterEntity,
    ownerName: String,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isHindi) "कमरा व किराया विवरण" else "Room & Rent Details",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AccentBlue.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = if (isHindi) "मालिक द्वारा प्रबंधित" else "Read-Only",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TenancyInfoChip(
                    label = if (isHindi) "कमरा" else "Room",
                    value = renter.roomNumber.ifBlank { "-" },
                    modifier = Modifier.weight(1f)
                )
                TenancyInfoChip(
                    label = if (isHindi) "मासिक किराया" else "Monthly Rent",
                    value = "₹${"%.0f".format(renter.monthlyRent)}",
                    modifier = Modifier.weight(1f)
                )
                TenancyInfoChip(
                    label = if (isHindi) "सुरक्षा जमा" else "Security",
                    value = "₹${"%.0f".format(renter.totalSecurityAgreed)}",
                    modifier = Modifier.weight(1f)
                )
            }

            if (ownerName.isNotBlank() || renter.moveInDate.isNotBlank() || renter.securityPaid > 0) {
                Text(
                    text = buildString {
                        if (ownerName.isNotBlank()) {
                            append(if (isHindi) "मालिक: $ownerName" else "Owner: $ownerName")
                        }
                        if (renter.securityPaid > 0) {
                            if (isNotEmpty()) append(" • ")
                            append(if (isHindi) "जमा: ₹${"%.0f".format(renter.securityPaid)}" else "Paid: ₹${"%.0f".format(renter.securityPaid)}")
                        }
                        if (renter.moveInDate.isNotBlank()) {
                            if (isNotEmpty()) append(" • ")
                            append(if (isHindi) "प्रवेश: ${renter.moveInDate}" else "Move-in: ${renter.moveInDate}")
                        }
                    },
                    fontSize = 11.5.sp,
                    color = colors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TenancyInfoChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = colors.background,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(text = label, fontSize = 10.5.sp, color = colors.textMuted, maxLines = 1)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun AadhaarUploadSlotCard(
    title: String,
    subtitle: String,
    uriString: String?,
    isHindi: Boolean,
    uploadTestTag: String,
    onPickDocumentOrGallery: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPreviewClick: () -> Unit,
    onRemoveClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val hasDoc = !uriString.isNullOrBlank()
    val isPdf = hasDoc && FileCompressionUtils.isPdf(context, uriString)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.background,
        border = BorderStroke(1.dp, if (hasDoc) RentPaidGreen.copy(alpha = 0.55f) else colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        if (hasDoc) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Uploaded",
                                tint = RentPaidGreen,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(text = subtitle, fontSize = 11.sp, color = colors.textMuted)
                }

                if (hasDoc) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isPdf) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFFEF2F2),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onPreviewClick)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = "View PDF",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "PDF",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF991B1B)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                    .clickable(onClick = onPreviewClick)
                            ) {
                                AsyncImage(
                                    model = uriString,
                                    contentDescription = title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            }
                        }

                        IconButton(
                            onClick = onRemoveClick,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove",
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCaptureCamera,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "कैमरा" else "Camera",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onPickDocumentOrGallery,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag(uploadTestTag),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hasDoc) {
                            if (isHindi) "फाइल बदलें" else "Change JPG/PDF"
                        } else {
                            if (isHindi) "JPG या PDF चुनें" else "Upload JPG/PDF"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun KycAddressFieldsCard(
    villageStreet: String,
    onVillageChange: (String) -> Unit,
    postOffice: String,
    onPostOfficeChange: (String) -> Unit,
    policeStation: String,
    onPoliceStationChange: (String) -> Unit,
    district: String,
    onDistrictChange: (String) -> Unit,
    stateName: String,
    onStateChange: (String) -> Unit,
    pincode: String,
    onPincodeChange: (String) -> Unit,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                Text(
                    text = if (isHindi) "स्थायी पता (Permanent Address)" else "Permanent Address",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            OutlinedTextField(
                value = villageStreet,
                onValueChange = onVillageChange,
                label = { Text(if (isHindi) "गाँव / गली / मोहल्ला *" else "Village / Street / Area *") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("renter_kyc_village_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = postOffice,
                    onValueChange = onPostOfficeChange,
                    label = { Text(if (isHindi) "पोस्ट ऑफिस (PO)" else "Post Office") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("renter_kyc_po_input")
                )
                OutlinedTextField(
                    value = policeStation,
                    onValueChange = onPoliceStationChange,
                    label = { Text(if (isHindi) "थाना (PS)" else "Police Station") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("renter_kyc_ps_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = district,
                    onValueChange = onDistrictChange,
                    label = { Text(if (isHindi) "जिला *" else "District *") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("renter_kyc_district_input")
                )
                OutlinedTextField(
                    value = stateName,
                    onValueChange = onStateChange,
                    label = { Text(if (isHindi) "राज्य" else "State") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("renter_kyc_state_input")
                )
            }

            OutlinedTextField(
                value = pincode,
                onValueChange = { onPincodeChange(it.filter { ch -> ch.isDigit() }.take(6)) },
                label = { Text(if (isHindi) "पिन कोड (6 अंक) *" else "6-Digit Pincode *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("renter_kyc_pincode_input")
            )
        }
    }
}

@Composable
fun KycOccupancySection(
    tenantCategory: String,
    onCategoryChange: (String) -> Unit,
    totalFamilyMembers: String,
    onFamilyMembersChange: (String) -> Unit,
    roommates: MutableList<KycRoommateEntry>,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Groups, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                Text(
                    text = if (isHindi) "निवास श्रेणी (Family / Bachelor)" else "Stay Category & Co-Residents",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                listOf("Family" to (if (isHindi) "परिवार (Family)" else "Family"),
                    "Bachelor" to (if (isHindi) "बैचलर (Bachelor)" else "Bachelor")
                ).forEach { (key, label) ->
                    val selected = tenantCategory.equals(key, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) AccentBlue else colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onCategoryChange(key) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onCategoryChange(key) },
                                colors = RadioButtonDefaults.colors(selectedColor = AccentBlue)
                            )
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) AccentBlue else colors.textPrimary
                            )
                        }
                    }
                }
            }

            if (tenantCategory.equals("Family", ignoreCase = true)) {
                OutlinedTextField(
                    value = totalFamilyMembers,
                    onValueChange = { onFamilyMembersChange(it.filter { c -> c.isDigit() }.take(2)) },
                    label = { Text(if (isHindi) "कुल परिवार के सदस्य" else "Total Family Members") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("renter_kyc_family_count_input")
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    roommates.forEachIndexed { index, rm ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.background,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "रूममेट ${index + 1}" else "Roommate ${index + 1}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentBlue
                                    )
                                    if (roommates.size > 1) {
                                        TextButton(
                                            onClick = { roommates.removeAt(index) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text(
                                                text = if (isHindi) "हटाएं" else "Remove",
                                                color = RentDueRed,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = rm.name,
                                    onValueChange = { roommates[index] = rm.copy(name = it) },
                                    label = { Text(if (isHindi) "रूममेट का नाम" else "Roommate Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = rm.aadharNumber,
                                    onValueChange = {
                                        roommates[index] = rm.copy(aadharNumber = it.filter { c -> c.isDigit() }.take(12))
                                    },
                                    label = { Text(if (isHindi) "12-अंकीय आधार नंबर" else "12-Digit Aadhaar Number") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { roommates.add(KycRoommateEntry()) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "और रूममेट जोड़ें" else "Add Another Roommate", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
