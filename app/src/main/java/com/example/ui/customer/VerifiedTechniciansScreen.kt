package com.example.ui.customer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.*
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GenericStatusBadge
import com.example.ui.components.ProfileAvatar
import com.example.ui.components.SubmitReviewDialog
import com.example.ui.components.TechnicianLocationMapCard
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.WiFastAmber
import com.example.ui.theme.WiFastEmerald
import com.example.util.CurrencyFormatter
import com.example.util.LocationHelper
import java.util.Locale

private val DIRECTORY_SPECIALTY_FILTERS = listOf(
    "All",
    "New Installation",
    "Pisowifi Repair",
    "Tubig Machine Repair",
    "Cellphone Repair",
    "Aircon Repair",
    "Electronics Repair",
    "Computer Repair",
    "Other"
)

@Composable
fun VerifiedTechniciansScreen(
    technicians: List<TechnicianProfile>,
    selectedTech: TechnicianProfile?,
    selectedTechReviews: List<Review>,
    onSelectTech: (TechnicianProfile?) -> Unit,
    onBookWithSpecialty: (String) -> Unit,
    modifier: Modifier = Modifier,
    categories: List<RepairCategoryItem> = RepairCategories.DEFAULT_ITEMS,
    ratableJobs: List<RepairJob> = emptyList(),
    onRateTechnician: ((RepairJob, Int, String) -> Unit)? = null
) {
    val activeCategoryNames = remember(categories) {
        categories.filter { it.active }.map { it.name }.ifEmpty { RepairCategories.ALL }
    }
    if (selectedTech != null) {
        VerifiedTechnicianDetailView(
            verifiedProfile = selectedTech.toVerifiedProfile(selectedTechReviews),
            onBack = { onSelectTech(null) },
            onBookRepair = {
                val category = selectedTech.specialties.firstOrNull() ?: activeCategoryNames.first()
                onBookWithSpecialty(category)
            },
            ratableJobs = ratableJobs,
            onRateTechnician = onRateTechnician,
            modifier = modifier
        )
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var activeSpecialty by remember { mutableStateOf("All") }

    val specialtyFilters = remember(activeCategoryNames) {
        val extras = activeCategoryNames.filter { catName ->
            DIRECTORY_SPECIALTY_FILTERS.none { existing ->
                !existing.equals("All", ignoreCase = true) &&
                    existing.equals(catName, ignoreCase = true)
            }
        }
        DIRECTORY_SPECIALTY_FILTERS + extras
    }

    val verifiedOnly = remember(technicians) {
        technicians.filter { it.isVerified }
            .sortedWith(compareByDescending<TechnicianProfile> { it.ratingAvg }.thenByDescending { it.completedJobsCount })
    }

    val filteredTechnicians = remember(verifiedOnly, searchQuery, activeSpecialty) {
        verifiedOnly.filter { tech ->
            val matchesFilter = tech.matchesSpecialtyFilter(activeSpecialty)
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                tech.displayName.lowercase().contains(q) ||
                tech.serviceArea.lowercase().contains(q) ||
                tech.bio.lowercase().contains(q) ||
                tech.specialties.any { it.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("verified_tech_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.VerifiedUser,
                        contentDescription = null,
                        tint = WiFastEmerald,
                        modifier = Modifier.size(34.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Verified WiFast Technicians",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${verifiedOnly.size} admin-verified specialists for PisoWiFi, networking, computers & more.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by name, city, PisoWiFi, networking, computers...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tech_directory_search")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                specialtyFilters.forEach { specialty ->
                    FilterChip(
                        selected = activeSpecialty == specialty,
                        onClick = { activeSpecialty = specialty },
                        label = { Text(specialty) },
                        modifier = Modifier.testTag("specialty_filter_$specialty")
                    )
                }
            }
        }

        if (filteredTechnicians.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No verified technicians match \"$activeSpecialty\"",
                    subtitle = if (verifiedOnly.isEmpty()) {
                        "Verified technicians appear here once administrators approve their ID and specialties."
                    } else {
                        "Try clearing your search or selecting 'All' specialties."
                    },
                    actionLabel = if (activeSpecialty != "All" || searchQuery.isNotBlank()) "Show All" else null,
                    onAction = if (activeSpecialty != "All" || searchQuery.isNotBlank()) {
                        {
                            activeSpecialty = "All"
                            searchQuery = ""
                        }
                    } else null
                )
            }
        } else {
            items(filteredTechnicians, key = { it.techId.ifBlank { it.id } }) { tech ->
                VerifiedTechnicianCard(
                    verifiedProfile = tech.toVerifiedProfile(),
                    onClick = { onSelectTech(tech) }
                )
            }
        }
    }
}

@Composable
private fun VerifiedTechnicianCard(
    verifiedProfile: VerifiedTechnicianProfile,
    onClick: () -> Unit
) {
    val tech = verifiedProfile.profile
    val initials = remember(tech.displayName) {
        tech.displayName.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "WF" }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("verified_tech_card_${tech.techId}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProfileAvatar(
                    displayName = tech.displayName,
                    photoBase64 = tech.photoBase64,
                    size = 48.dp,
                    modifier = Modifier.testTag("verified_tech_avatar_${tech.techId}")
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tech.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = Icons.Filled.Verified,
                            contentDescription = "Verified technician",
                            tint = WiFastEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = tech.serviceArea.ifBlank { "Metro Manila" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GenericStatusBadge(
                            label = if (tech.isOnline) "Active" else "Offline",
                            tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING,
                            modifier = Modifier.testTag("verified_tech_status_${tech.techId}")
                        )
                        if (tech.phone.isNotBlank()) {
                            Text(
                                text = tech.phone,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Rating summary pill
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Rating",
                            tint = WiFastAmber,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (tech.ratingCount > 0L) {
                                String.format(Locale.US, "%.1f (%d)", tech.ratingAvg, tech.ratingCount)
                            } else {
                                "New"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMono),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (tech.bio.isNotBlank()) {
                Text(
                    text = tech.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Specialties chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tech.specialties.forEach { specialty ->
                    GenericStatusBadge(
                        label = specialty,
                        tone = BadgeTone.INFO
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${tech.completedJobsCount} completed jobs" +
                        if (verifiedProfile.location != null) " • Live GPS pin" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "View Profile →",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun VerifiedTechnicianDetailView(
    verifiedProfile: VerifiedTechnicianProfile,
    onBack: () -> Unit,
    onBookRepair: () -> Unit,
    ratableJobs: List<RepairJob> = emptyList(),
    onRateTechnician: ((RepairJob, Int, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val tech = verifiedProfile.profile
    val reviews = verifiedProfile.reviews
    var showRateDialog by remember { mutableStateOf(false) }
    val targetRatableJob = ratableJobs.firstOrNull()

    if (showRateDialog && targetRatableJob != null && onRateTechnician != null) {
        SubmitReviewDialog(
            technicianName = tech.displayName,
            onDismiss = { showRateDialog = false },
            onSubmit = { rating, comment ->
                onRateTechnician(targetRatableJob, rating, comment)
                showRateDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("verified_tech_detail_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("tech_profile_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to verified technicians"
                    )
                }
                Text(
                    text = "Technician Profile",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ProfileAvatar(
                            displayName = tech.displayName,
                            photoBase64 = tech.photoBase64,
                            size = 60.dp,
                            modifier = Modifier.testTag("tech_detail_avatar")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = tech.displayName,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    imageVector = Icons.Filled.Verified,
                                    contentDescription = "Admin verified technician",
                                    tint = WiFastEmerald
                                )
                            }
                            Text(
                                text = "Service Area: ${tech.serviceArea}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            GenericStatusBadge(label = "Verified", tone = BadgeTone.SUCCESS)
                            GenericStatusBadge(
                                label = if (tech.isOnline) "Active (Online)" else "Offline",
                                tone = if (tech.isOnline) BadgeTone.SUCCESS else BadgeTone.WARNING
                            )
                        }
                    }

                    if (tech.phone.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Contact Number", style = MaterialTheme.typography.labelSmall)
                                    Text(
                                        text = tech.phone,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.testTag("tech_detail_phone_text")
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilledTonalIconButton(
                                        onClick = { LocationHelper.dialPhoneNumber(context, tech.phone) },
                                        modifier = Modifier.size(48.dp).testTag("tech_detail_call_button")
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = "Call technician", tint = WiFastEmerald)
                                    }
                                    FilledTonalIconButton(
                                        onClick = { LocationHelper.sendSmsToNumber(context, tech.phone, "Hi ${tech.displayName}, ") },
                                        modifier = Modifier.size(48.dp).testTag("tech_detail_sms_button")
                                    ) {
                                        Icon(Icons.Filled.Sms, contentDescription = "Text technician", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("User Rating", style = MaterialTheme.typography.labelSmall)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Star, contentDescription = null, tint = WiFastAmber, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (tech.ratingCount > 0L) {
                                            String.format(Locale.US, "%.1f ★ (%d)", tech.ratingAvg, tech.ratingCount)
                                        } else {
                                            "No ratings yet"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Jobs Completed", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    text = "${tech.completedJobsCount}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (tech.bio.isNotBlank()) {
                        Text(
                            text = tech.bio,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    Text("Specialties", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tech.specialties.forEach { spec ->
                            GenericStatusBadge(label = spec, tone = BadgeTone.INFO)
                        }
                    }

                    Button(
                        onClick = onBookRepair,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("book_with_tech_button")
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Book Repair Service")
                    }
                    if (targetRatableJob != null && onRateTechnician != null) {
                        FilledTonalButton(
                            onClick = { showRateDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("tech_profile_rate_button")
                        ) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = WiFastAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rate Tech")
                        }
                    }
                }
            }
        }

        item {
            TechnicianLocationMapCard(
                technicianName = tech.displayName,
                technician = tech,
                customerAreaLabel = tech.serviceArea,
                isAssignedTechnician = false
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = CardDefaults.outlinedCardBorder()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Customer Ratings & Reviews (${reviews.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (reviews.isNotEmpty()) {
                        (5 downTo 1).forEach { stars ->
                            val count = reviews.count { it.rating.toInt() == stars }
                            val ratio = count.toFloat() / reviews.size.toFloat()
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${stars}★",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    modifier = Modifier.width(24.dp)
                                )
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    modifier = Modifier.width(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (reviews.isEmpty()) {
            item {
                Text(
                    text = "No written customer reviews yet for ${tech.displayName}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(reviews, key = { it.id.ifBlank { it.jobId } }) { review ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${"★".repeat(review.rating.toInt().coerceIn(1, 5))} (${review.rating}/5)",
                                style = MaterialTheme.typography.labelLarge,
                                color = WiFastAmber,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = review.jobCode,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (review.comment.isNotBlank()) {
                            Text(text = review.comment, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            text = "By ${review.customerName} • ${CurrencyFormatter.formatShortDate(review.createdAt)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
