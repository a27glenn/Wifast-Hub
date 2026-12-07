package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.*
import com.example.ui.theme.*
import com.example.util.CurrencyFormatter
import com.example.util.ImageAttachmentUtils
import com.example.util.LocationHelper
import com.example.util.WorkflowFaqItem

@Composable
fun JobStatusBadge(statusRaw: String, modifier: Modifier = Modifier) {
    val status = JobStatus.fromRaw(statusRaw)
    val (bg, fg) = when (status) {
        JobStatus.PENDING, JobStatus.OPEN -> WiFastSkyContainer to WiFastNavy
        JobStatus.ACCEPTED, JobStatus.INSPECTION -> WiFastBlueLight to WiFastBlueDark
        JobStatus.QUOTATION_SUBMITTED, JobStatus.AWAITING_APPROVAL, JobStatus.AWAITING_PARTS ->
            WiFastAmberContainer to Color(0xFF92400E)
        JobStatus.APPROVED, JobStatus.IN_PROGRESS -> WiFastBlue to Color.White
        JobStatus.COMPLETED, JobStatus.CUSTOMER_CONFIRMED, JobStatus.CLOSED ->
            WiFastEmeraldContainer to Color(0xFF065F46)
        JobStatus.CANCELLED, JobStatus.DISPUTED ->
            WiFastRoseContainer to Color(0xFF991B1B)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GenericStatusBadge(label: String, tone: BadgeTone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        BadgeTone.INFO -> WiFastBlueLight to WiFastBlueDark
        BadgeTone.SUCCESS -> WiFastEmeraldContainer to Color(0xFF065F46)
        BadgeTone.WARNING -> WiFastAmberContainer to Color(0xFF92400E)
        BadgeTone.DANGER -> WiFastRoseContainer to Color(0xFF991B1B)
    }
    Surface(color = bg, shape = RoundedCornerShape(50), modifier = modifier) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

enum class BadgeTone { INFO, SUCCESS, WARNING, DANGER }

@Composable
fun RepairStageBadgePipeline(
    job: RepairJob,
    modifier: Modifier = Modifier
) {
    val stage = remember(job.status, job.fieldTrackingStatus) {
        RepairProgressStage.resolve(job)
    }
    val (pillBg, pillBorder, pillFg) = when (stage) {
        RepairProgressStage.PENDING -> Triple(WiFastAmberContainer, WiFastAmber.copy(alpha = 0.55f), Color(0xFF92400E))
        RepairProgressStage.ONGOING -> Triple(WiFastBlueLight, WiFastBlue.copy(alpha = 0.55f), WiFastBlueDark)
        RepairProgressStage.COMPLETED -> Triple(WiFastEmeraldContainer, WiFastEmerald.copy(alpha = 0.6f), Color(0xFF065F46))
        RepairProgressStage.DISPUTED, RepairProgressStage.CANCELLED -> Triple(WiFastRoseContainer, WiFastRose.copy(alpha = 0.55f), Color(0xFF991B1B))
    }

    val pipelineSteps = remember {
        listOf(
            RepairProgressStage.PENDING to "Pending",
            RepairProgressStage.ONGOING to "Ongoing",
            RepairProgressStage.COMPLETED to "Completed"
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("repair_stage_badge_system_${job.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = pillBg,
                border = BorderStroke(1.dp, pillBorder),
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("repair_stage_pill_${job.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(pillFg)
                    )
                    Text(
                        text = stage.label,
                        color = pillFg,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = JobStatus.fromRaw(job.status).label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (stage != RepairProgressStage.CANCELLED) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                pipelineSteps.forEach { (stepStage, stepLabel) ->
                    val isCurrent = stage == stepStage
                    val isDone = stage.stepIndex > stepStage.stepIndex
                    val (stepBg, stepBorder, stepFg) = when {
                        isCurrent -> Triple(pillBg, pillBorder, pillFg)
                        isDone -> Triple(WiFastEmeraldContainer.copy(alpha = 0.7f), WiFastEmerald.copy(alpha = 0.4f), Color(0xFF065F46))
                        else -> Triple(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(
                        color = stepBg,
                        border = BorderStroke(1.dp, stepBorder),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = if (isDone) "✓ $stepLabel" else stepLabel,
                            color = stepFg,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatMetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMono),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ProfileAvatar(
    displayName: String,
    photoBase64: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(photoBase64) { ImageAttachmentUtils.decodeBase64ToBitmap(photoBase64) }
    val initials = remember(displayName) {
        displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
            .ifBlank { "W" }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "$displayName profile photo",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CircleShape)
        )
    } else {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = modifier.size(size)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = initials,
                    style = if (size >= 52.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun RepairJobCard(
    job: RepairJob,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("job_card_${job.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = job.jobCode,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                    color = MaterialTheme.colorScheme.primary
                )
                JobStatusBadge(statusRaw = job.status)
            }
            RepairStageBadgePipeline(job = job)
            Text(
                text = "${job.category} • ${job.deviceModel}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = job.problemDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = job.cityArea,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (job.quotedTotalCentavos > 0L) {
                    Text(
                        text = CurrencyFormatter.formatCentavos(job.quotedTotalCentavos),
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMono),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            val scheduleStatus = JobScheduleStatus.fromRaw(job.scheduleStatus)
            val trackingStatus = FieldTrackingStatus.fromRaw(job.fieldTrackingStatus)
            val hasJobPin = job.customerLatitude != null && job.customerLongitude != null
            if (
                scheduleStatus != JobScheduleStatus.ON_SCHEDULE ||
                job.rescheduledByCustomer ||
                hasJobPin ||
                trackingStatus != FieldTrackingStatus.NONE
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (trackingStatus != FieldTrackingStatus.NONE) {
                        GenericStatusBadge(
                            label = trackingStatus.label,
                            tone = if (trackingStatus == FieldTrackingStatus.ARRIVED) BadgeTone.SUCCESS else BadgeTone.INFO,
                            modifier = Modifier.testTag("job_card_tracking_badge_${job.id}")
                        )
                    }
                    if (scheduleStatus != JobScheduleStatus.ON_SCHEDULE || job.rescheduledByCustomer) {
                        GenericStatusBadge(
                            label = if (job.rescheduledByCustomer && scheduleStatus == JobScheduleStatus.RESCHEDULED) {
                                "Rescheduled (Customer)"
                            } else if (scheduleStatus == JobScheduleStatus.ON_SCHEDULE) {
                                "Rescheduled (Customer)"
                            } else {
                                scheduleStatus.label
                            },
                            tone = if (scheduleStatus == JobScheduleStatus.DELAYED) BadgeTone.WARNING else BadgeTone.INFO,
                            modifier = Modifier.testTag("job_card_schedule_badge_${job.id}")
                        )
                    }
                    if (hasJobPin) {
                        GenericStatusBadge(
                            label = "Site Pin",
                            tone = BadgeTone.SUCCESS,
                            modifier = Modifier.testTag("job_card_pin_badge_${job.id}")
                        )
                    }
                }
            }
            if (trackingStatus != FieldTrackingStatus.NONE && job.fieldTrackingNote.isNotBlank()) {
                Text(
                    text = "Dispatch Update (${trackingStatus.label}): ${job.fieldTrackingNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("job_card_tracking_note_${job.id}")
                )
            }
            val pinLat = job.customerLatitude
            val pinLng = job.customerLongitude
            if (pinLat != null && pinLng != null) {
                Surface(
                    onClick = {
                        LocationHelper.openInExternalMaps(
                            context,
                            pinLat,
                            pinLng,
                            "${job.jobCode} • ${job.cityArea}"
                        )
                    },
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("job_card_longlat_link_${job.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Map,
                            contentDescription = "Open job coordinates in Google Maps",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Lat/Lng: ${LocationHelper.formatCoordinateSummary(pinLat, pinLng)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Open Maps",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (job.scheduleRemarks.isNotBlank()) {
                Text(
                    text = "Remarks: ${job.scheduleRemarks}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("job_card_remarks_${job.id}")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (job.technicianName.isNotBlank()) "Tech: ${job.technicianName}" else "Awaiting technician",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = CurrencyFormatter.formatShortDate(job.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (trailingAction != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                trailingAction()
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_jobs),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(140.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Button(onClick = onAction) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun Base64ImagePreview(
    base64Data: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    val bitmap = remember(base64Data) { ImageAttachmentUtils.decodeBase64ToBitmap(base64Data) }
    if (bitmap != null) {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Image,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun ErrorRetryCard(message: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Error",
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
fun SubmitReviewDialog(
    technicianName: String,
    onDismiss: () -> Unit,
    onSubmit: (Int, String) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("rate_tech_dialog"),
        title = { Text("Rate $technicianName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Tap stars to rate repair quality and communication.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { rating = star },
                            modifier = Modifier.testTag("rate_star_$star")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "$star stars",
                                tint = if (star <= rating) WiFastAmber else MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    label = { Text("Written Review") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_comment_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("submit_review_button")
            ) {
                Text("Submit Review")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun NotificationBeepSettingsSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    presetRaw: String,
    onPresetSelect: (NotificationBeepPreset) -> Unit,
    freqInput: String,
    onFreqChange: (String) -> Unit,
    durationInput: String,
    onDurationChange: (String) -> Unit,
    repeatInput: String,
    onRepeatChange: (String) -> Unit,
    volumeInput: String,
    onVolumeChange: (String) -> Unit,
    onTestBeep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activePreset = NotificationBeepPreset.fromRaw(presetRaw)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("notification_beep_settings_section")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Real-Time Notification Beep Sound",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Configure alert tone & volume for live jobs, deliveries & status pushes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.testTag("beep_enabled_switch")
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NotificationBeepPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = { onPresetSelect(preset) },
                        label = { Text(preset.label) },
                        modifier = Modifier.testTag("beep_preset_${preset.name}")
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = freqInput,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 4) onFreqChange(raw) },
                    label = { Text("Freq (Hz 220-2400)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("beep_freq_input")
                )
                OutlinedTextField(
                    value = durationInput,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 4) onDurationChange(raw) },
                    label = { Text("Duration (ms 80-1500)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("beep_duration_input")
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = repeatInput,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 1) onRepeatChange(raw) },
                    label = { Text("Repeat (1-5)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("beep_repeat_input")
                )
                OutlinedTextField(
                    value = volumeInput,
                    onValueChange = { raw -> if (raw.all { it.isDigit() } && raw.length <= 3) onVolumeChange(raw) },
                    label = { Text("Volume % (10-100)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("beep_volume_input")
                )
            }
            OutlinedButton(
                onClick = onTestBeep,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("test_beep_sound_button")
            ) {
                Icon(Icons.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Test Beep Sound")
            }
        }
    }
}

@Composable
fun TechnicianRewardsCard(
    tech: TechnicianProfile,
    modifier: Modifier = Modifier
) {
    val tier = tech.rewardTier.ifBlank { TechnicianRewardHelper.tierForPoints(tech.rewardPoints) }
    val nextMilestone = when {
        tech.rewardPoints < 100L -> 100L
        tech.rewardPoints < 250L -> 250L
        tech.rewardPoints < 500L -> 500L
        else -> 500L
    }
    val progress = if (tech.rewardPoints >= 500L) 1f else (tech.rewardPoints.toFloat() / nextMilestone.toFloat()).coerceIn(0f, 1f)
    val tierTone = when (tier.uppercase()) {
        "PLATINUM", "GOLD" -> BadgeTone.SUCCESS
        "SILVER" -> BadgeTone.INFO
        else -> BadgeTone.WARNING
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("tech_rewards_card_${tech.techId}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        imageVector = Icons.Filled.EmojiEvents,
                        contentDescription = "Performance rewards",
                        tint = WiFastAmber
                    )
                    Column {
                        Text(
                            text = "Performance Rewards",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${tech.rewardPoints} pts • ${tech.completedJobsCount} accomplishments",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                GenericStatusBadge(label = "$tier Tier", tone = tierTone)
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
            )
            Text(
                text = if (tech.rewardPoints >= 500L) {
                    "Maximum Platinum status achieved! (+50 pts/repair, +30 pts/delivery, +25 pts/5★ review)"
                } else {
                    "${nextMilestone - tech.rewardPoints} pts to next tier • +50 pts/repair, +30 pts/delivery"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (tech.rewardBadges.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    tech.rewardBadges.forEach { badge ->
                        GenericStatusBadge(
                            label = TechnicianRewardHelper.badgeLabel(badge),
                            tone = BadgeTone.INFO
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpandableWorkflowFaqCard(
    title: String,
    items: List<WorkflowFaqItem>,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "workflow_faq"
) {
    if (items.isEmpty()) return
    var expandedId by remember { mutableStateOf<String?>(items.first().id) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HelpOutline,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap any step-by-step question below to expand guidance.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items.forEach { faq ->
                val isExpanded = expandedId == faq.id
                Surface(
                    color = if (isExpanded) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandedId = if (isExpanded) null else faq.id }
                        .testTag("${testTagPrefix}_item_${faq.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = faq.question,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse FAQ" else "Expand FAQ",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        AnimatedVisibility(visible = isExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                GenericStatusBadge(label = faq.categoryTag, tone = BadgeTone.INFO)
                                Text(
                                    text = faq.answer,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}



