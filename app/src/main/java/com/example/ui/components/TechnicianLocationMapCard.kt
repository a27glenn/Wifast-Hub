package com.example.ui.components

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.TechnicianProfile
import com.example.ui.theme.JetBrainsMono
import com.example.util.CurrencyFormatter
import com.example.util.LocationHelper
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private val GrabGreen = Color(0xFF10B981)
private val GrabGreenDark = Color(0xFF047857)
private val GrabRouteTeal = Color(0xFF38BDF8)
private val GrabMapSurface = Color(0xFF0F172A)
private val GrabBlockFill = Color(0xFF1E293B)
private val GrabParkFill = Color(0xFF133A2E)
private val GrabWaterFill = Color(0xFF16324A)
private val GrabRoadCasing = Color(0xFF334155)
private val GrabRoadCenter = Color(0xFF475569)
private val GrabCustomerPinRed = Color(0xFFF43F5E)

@Composable
fun TechnicianLocationMapCard(
    technicianName: String,
    technician: TechnicianProfile?,
    customerLat: Double? = null,
    customerLng: Double? = null,
    customerAreaLabel: String = "",
    isAssignedTechnician: Boolean = false,
    isBusy: Boolean = false,
    onUpdateTechnicianLocation: ((Double, Double, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var zoomLevel by remember { mutableFloatStateOf(1.4f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var isLocating by remember { mutableStateOf(false) }
    var locationMessage by remember { mutableStateOf<String?>(null) }
    var showHubPresets by remember { mutableStateOf(false) }

    val techLat = technician?.latitude
    val techLng = technician?.longitude
    val hasTechPin = techLat != null && techLng != null
    val hasCustomerPin = customerLat != null && customerLng != null

    val distanceKm = remember(techLat, techLng, customerLat, customerLng) {
        if (techLat != null && techLng != null && customerLat != null && customerLng != null) {
            LocationHelper.calculateDistanceKm(customerLat, customerLng, techLat, techLng)
        } else {
            null
        }
    }

    val fetchAndPublishGps: () -> Unit = {
        scope.launch {
            isLocating = true
            locationMessage = null
            LocationHelper.fetchCurrentLocation(context)
                .onSuccess { coords ->
                    val label = technician?.serviceArea?.ifBlank { "Live GPS Pin" } ?: "Live GPS Pin"
                    onUpdateTechnicianLocation?.invoke(coords.latitude, coords.longitude, label)
                    panOffset = Offset.Zero
                    locationMessage = "Updated GPS: ${LocationHelper.formatCoordinateSummary(coords.latitude, coords.longitude)}"
                }
                .onFailure { err ->
                    locationMessage = err.localizedMessage ?: "Unable to obtain GPS fix."
                    showHubPresets = true
                }
            isLocating = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchAndPublishGps()
        } else {
            locationMessage = "Location permission denied. You can choose a city service hub below."
            showHubPresets = true
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "grab_map_pulse")
    val pulseRadius by infiniteTransition.animateFloat(
        initialValue = 16f,
        targetValue = 38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )
    val dashPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -36f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "route_dash_phase"
    )

    val displayArea = technician?.locationLabel?.ifBlank { technician.serviceArea }
        ?: technician?.serviceArea?.ifBlank { customerAreaLabel }
        ?: customerAreaLabel

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("technician_location_map_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            // Grab-style interactive daylight map viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            panOffset = Offset(
                                x = (panOffset.x + dragAmount.x).coerceIn(-160f, 160f),
                                y = (panOffset.y + dragAmount.y).coerceIn(-110f, 110f)
                            )
                        }
                    }
                    .testTag("technician_map_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(color = GrabMapSurface)

                    val gridShiftX = panOffset.x * 0.45f
                    val gridShiftY = panOffset.y * 0.45f
                    val blockStep = (54.dp.toPx() * (zoomLevel / 1.4f)).coerceIn(32f, 120f)

                    // Urban city blocks (white cards on light slate map)
                    var bx = (gridShiftX % blockStep) - blockStep
                    var colIdx = 0
                    while (bx < size.width + blockStep) {
                        var by = (gridShiftY % blockStep) - blockStep
                        var rowIdx = 0
                        while (by < size.height + blockStep) {
                            val isPark = ((colIdx + rowIdx) % 7 == 2)
                            drawRoundRect(
                                color = if (isPark) GrabParkFill else GrabBlockFill,
                                topLeft = Offset(bx + 6f, by + 6f),
                                size = Size((blockStep - 12f).coerceAtLeast(10f), (blockStep - 12f).coerceAtLeast(10f)),
                                cornerRadius = CornerRadius(6f, 6f)
                            )
                            by += blockStep
                            rowIdx++
                        }
                        bx += blockStep
                        colIdx++
                    }

                    // Waterway / bay ribbon
                    val riverPath = Path().apply {
                        moveTo(-20f, size.height * 0.18f + gridShiftY * 0.3f)
                        quadraticTo(
                            size.width * 0.45f + gridShiftX * 0.3f,
                            size.height * 0.04f + gridShiftY * 0.3f,
                            size.width + 20f,
                            size.height * 0.32f + gridShiftY * 0.3f
                        )
                    }
                    drawPath(
                        path = riverPath,
                        color = GrabWaterFill,
                        style = Stroke(width = 20f, cap = StrokeCap.Round)
                    )

                    // Major arterial avenues (dual-layer casing + road centerlines)
                    val artery1Start = Offset(0f, size.height * 0.80f + gridShiftY * 0.6f)
                    val artery1End = Offset(size.width, size.height * 0.24f + gridShiftY * 0.6f)
                    drawLine(
                        color = GrabRoadCasing,
                        start = artery1Start,
                        end = artery1End,
                        strokeWidth = 14f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = GrabRoadCenter,
                        start = artery1Start,
                        end = artery1End,
                        strokeWidth = 8f,
                        cap = StrokeCap.Round
                    )

                    val artery2Start = Offset(size.width * 0.20f + gridShiftX * 0.6f, 0f)
                    val artery2End = Offset(size.width * 0.82f + gridShiftX * 0.6f, size.height)
                    drawLine(
                        color = GrabRoadCasing,
                        start = artery2Start,
                        end = artery2End,
                        strokeWidth = 12f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = GrabRoadCenter,
                        start = artery2Start,
                        end = artery2End,
                        strokeWidth = 6.5f,
                        cap = StrokeCap.Round
                    )

                    val center = Offset(size.width * 0.5f + panOffset.x, size.height * 0.54f + panOffset.y)
                    val techOffset: Offset
                    val custOffset: Offset?

                    if (techLat != null && techLng != null && customerLat != null && customerLng != null) {
                        val midLat = (techLat + customerLat) / 2.0
                        val midLng = (techLng + customerLng) / 2.0
                        val spanLat = abs(techLat - customerLat).coerceAtLeast(0.01)
                        val spanLng = abs(techLng - customerLng).coerceAtLeast(0.01)
                        val span = maxOf(spanLat, spanLng) * 2.35 / zoomLevel.toDouble()
                        val scaleX = (size.width * 0.34f) / span.toFloat()
                        val scaleY = (size.height * 0.30f) / span.toFloat()

                        techOffset = Offset(
                            x = (center.x + ((techLng - midLng) * scaleX).toFloat()).coerceIn(28f, size.width - 28f),
                            y = (center.y - ((techLat - midLat) * scaleY).toFloat()).coerceIn(58f, size.height - 28f)
                        )
                        custOffset = Offset(
                            x = (center.x + ((customerLng - midLng) * scaleX).toFloat()).coerceIn(28f, size.width - 28f),
                            y = (center.y - ((customerLat - midLat) * scaleY).toFloat()).coerceIn(58f, size.height - 28f)
                        )
                    } else if (hasTechPin) {
                        techOffset = Offset(center.x.coerceIn(28f, size.width - 28f), center.y.coerceIn(58f, size.height - 28f))
                        custOffset = null
                    } else if (hasCustomerPin) {
                        techOffset = Offset((size.width * 0.68f + panOffset.x).coerceIn(28f, size.width - 28f), (size.height * 0.44f + panOffset.y).coerceIn(58f, size.height - 28f))
                        custOffset = Offset((size.width * 0.32f + panOffset.x).coerceIn(28f, size.width - 28f), (size.height * 0.68f + panOffset.y).coerceIn(58f, size.height - 28f))
                    } else {
                        techOffset = Offset(center.x.coerceIn(28f, size.width - 28f), center.y.coerceIn(58f, size.height - 28f))
                        custOffset = null
                    }

                    // Grab-style curved Bézier route between customer & technician
                    if (custOffset != null) {
                        val controlPoint = Offset(
                            x = (custOffset.x + techOffset.x) / 2f,
                            y = minOf(custOffset.y, techOffset.y) - 34f
                        )
                        val routePath = Path().apply {
                            moveTo(techOffset.x, techOffset.y)
                            quadraticTo(controlPoint.x, controlPoint.y, custOffset.x, custOffset.y)
                        }
                        // Dark border casing + Grab green route + animated pulse flow
                        drawPath(
                            path = routePath,
                            color = GrabGreenDark.copy(alpha = 0.25f),
                            style = Stroke(width = 10f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = routePath,
                            color = GrabGreen,
                            style = Stroke(width = 6f, cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = routePath,
                            color = GrabRouteTeal,
                            style = Stroke(
                                width = 3.5f,
                                cap = StrokeCap.Round,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), dashPhase)
                            )
                        )

                        // Customer Service Site Pin (Red destination halo)
                        drawCircle(color = GrabCustomerPinRed.copy(alpha = 0.18f), radius = 22f, center = custOffset)
                        drawCircle(color = Color.White, radius = 12f, center = custOffset)
                        drawCircle(color = GrabCustomerPinRed, radius = 8f, center = custOffset)
                    }

                    // Animated Pulsing Grab Driver / Technician Marker
                    drawCircle(
                        color = GrabGreen.copy(alpha = if (hasTechPin) 0.26f else 0.15f),
                        radius = pulseRadius * (zoomLevel / 1.4f).coerceIn(0.85f, 1.35f),
                        center = techOffset
                    )
                    drawCircle(color = Color.White, radius = 16f, center = techOffset)
                    drawCircle(color = GrabGreen, radius = 12f, center = techOffset)
                    // Directional chevron inside marker
                    val chevron = Path().apply {
                        moveTo(techOffset.x, techOffset.y - 6f)
                        lineTo(techOffset.x + 5f, techOffset.y + 4f)
                        lineTo(techOffset.x, techOffset.y + 1.5f)
                        lineTo(techOffset.x - 5f, techOffset.y + 4f)
                        close()
                    }
                    drawPath(path = chevron, color = Color.White)
                }

                // Top floating ETA & coordinate banner
                Surface(
                    color = Color(0xFF0B1324).copy(alpha = 0.92f),
                    shadowElevation = 6.dp,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("grab_eta_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (hasTechPin) GrabGreen else Color(0xFFF59E0B))
                            )
                            Column {
                                Text(
                                    text = if (distanceKm != null) {
                                        val etaMins = LocationHelper.estimateTravelMinutes(distanceKm)
                                        String.format(Locale.US, "Arriving in ~%d min • %.1f km • ETA live", etaMins, distanceKm)
                                    } else if (hasTechPin) {
                                        "Live Technician GPS Active"
                                    } else if (hasCustomerPin) {
                                        "Job Order Pin: ${customerAreaLabel.ifBlank { "Customer Site" }}"
                                    } else {
                                        "Service Hub: ${displayArea.ifBlank { "Metro Manila" }}"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFF8FAFC),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (techLat != null && techLng != null) {
                                        LocationHelper.formatCoordinateSummary(techLat, techLng)
                                    } else if (customerLat != null && customerLng != null) {
                                        LocationHelper.formatCoordinateSummary(customerLat, customerLng)
                                    } else {
                                        "Coverage: ${technician?.serviceArea?.ifBlank { customerAreaLabel } ?: customerAreaLabel}"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = Color(0xFFCBD5E1),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Surface(
                            color = if (hasTechPin) GrabGreen.copy(alpha = 0.14f) else if (hasCustomerPin) GrabCustomerPinRed.copy(alpha = 0.14f) else GrabGreen.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (hasTechPin) "LIVE" else if (hasCustomerPin) "JOB PIN" else "AREA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (hasTechPin) GrabGreenDark else if (hasCustomerPin) GrabCustomerPinRed else GrabGreenDark,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Map legend pill (bottom-start)
                Surface(
                    color = Color.White.copy(alpha = 0.92f),
                    shadowElevation = 2.dp,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(GrabGreen))
                        Text("Tech", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F172A))
                        if (hasCustomerPin) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(GrabCustomerPinRed))
                            Text("Site", style = MaterialTheme.typography.labelSmall, color = Color(0xFF0F172A))
                        }
                    }
                }

                // Recenter + Zoom controls (bottom-end)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            panOffset = Offset.Zero
                            zoomLevel = 1.4f
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("recenter_map_button")
                    ) {
                        Icon(Icons.Filled.MyLocation, contentDescription = "Recenter map", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = { zoomLevel = (zoomLevel - 0.4f).coerceAtLeast(1.0f) },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("map_zoom_out_button")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Zoom out map", modifier = Modifier.size(18.dp))
                    }
                    FilledTonalIconButton(
                        onClick = { zoomLevel = (zoomLevel + 0.4f).coerceAtMost(3.4f) },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("map_zoom_in_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Zoom in map", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Bottom Grab-style Technician & Action Panel
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        ProfileAvatar(
                            displayName = technicianName.ifBlank { "Assigned Technician" },
                            photoBase64 = technician?.photoBase64.orEmpty(),
                            size = 44.dp,
                            modifier = Modifier.testTag("tech_map_avatar")
                        )
                        Column {
                            Text(
                                text = technicianName.ifBlank { "Assigned Technician" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(displayArea.ifBlank { "Service Area" })
                                    if (technician?.locationUpdatedAt != null) {
                                        append(" • Updated ")
                                        append(CurrencyFormatter.formatDate(technician.locationUpdatedAt))
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (distanceKm != null) {
                        val etaMins = LocationHelper.estimateTravelMinutes(distanceKm)
                        GenericStatusBadge(
                            label = String.format(Locale.US, "%.1f km • ~%d min", distanceKm, etaMins),
                            tone = BadgeTone.SUCCESS
                        )
                    } else if (hasTechPin) {
                        GenericStatusBadge(label = "Live Pin", tone = BadgeTone.SUCCESS)
                    } else {
                        GenericStatusBadge(label = "Area Coverage", tone = BadgeTone.WARNING)
                    }
                }

                if (techLat != null && techLng != null) {
                    Surface(
                        onClick = {
                            val opened = LocationHelper.openInExternalMaps(
                                context,
                                techLat,
                                techLng,
                                "$technicianName (${displayArea.ifBlank { "WiFast Tech" }})"
                            )
                            if (!opened) {
                                locationMessage = "No Maps application found on this device."
                            }
                        },
                        color = GrabGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("tech_pin_coordinates_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TwoWheeler,
                                contentDescription = "Technician GPS coordinates",
                                tint = GrabGreenDark,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Tech GPS: ${LocationHelper.formatCoordinateSummary(techLat, techLng)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Google Maps",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GrabGreenDark
                            )
                        }
                    }
                }

                if (customerLat != null && customerLng != null) {
                    val openJobPinAction = {
                        val opened = LocationHelper.openInExternalMaps(
                            context,
                            customerLat,
                            customerLng,
                            "Job Order: ${customerAreaLabel.ifBlank { "Customer Site" }}"
                        )
                        if (!opened) {
                            locationMessage = "No Maps application found on this device."
                        }
                    }
                    Surface(
                        onClick = openJobPinAction,
                        color = GrabCustomerPinRed.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("job_order_pin_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PinDrop,
                                contentDescription = "Job order pin location",
                                tint = GrabCustomerPinRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Job Order Pin • ${customerAreaLabel.ifBlank { "Customer Site" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = LocationHelper.formatCoordinateSummary(customerLat, customerLng),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("job_pin_coordinates_text")
                                )
                            }
                            TextButton(
                                onClick = openJobPinAction,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("open_job_pin_maps_button")
                            ) {
                                Text("Open Maps")
                            }
                        }
                    }
                }

                if (locationMessage != null) {
                    Text(
                        text = locationMessage ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val mapLat = customerLat ?: techLat ?: 14.5995
                val mapLng = customerLng ?: techLng ?: 120.9842
                val mapLabel = if (hasCustomerPin) {
                    "Job Order Pin (${customerAreaLabel.ifBlank { "Customer Site" }})"
                } else if (hasTechPin) {
                    "$technicianName (${displayArea.ifBlank { "WiFast Tech" }})"
                } else {
                    displayArea.ifBlank { "Metro Manila, Philippines" }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val opened = LocationHelper.openInExternalMaps(context, mapLat, mapLng, mapLabel)
                            if (!opened) {
                                locationMessage = "No Maps application found on this device."
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_external_maps_button")
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (hasCustomerPin) "Open Job Pin" else "Open in Google Maps")
                    }

                    if (isAssignedTechnician && onUpdateTechnicianLocation != null) {
                        Button(
                            onClick = {
                                if (LocationHelper.hasLocationPermission(context)) {
                                    fetchAndPublishGps()
                                } else {
                                    permissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            enabled = !isBusy && !isLocating,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = GrabGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("share_tech_location_button")
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Filled.ShareLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share Live GPS")
                            }
                        }
                    }
                }

                if (isAssignedTechnician && onUpdateTechnicianLocation != null) {
                    TextButton(
                        onClick = { showHubPresets = !showHubPresets },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(if (showHubPresets) "Hide Service Hub Pins" else "Or Pin Nearest PH City Hub")
                    }
                    if (showHubPresets) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LocationHelper.PH_CITY_PRESETS.forEach { preset ->
                                SuggestionChip(
                                    onClick = {
                                        onUpdateTechnicianLocation(preset.latitude, preset.longitude, preset.label)
                                        showHubPresets = false
                                        panOffset = Offset.Zero
                                        locationMessage = "Pinned location to ${preset.label}"
                                    },
                                    label = { Text(preset.label) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
