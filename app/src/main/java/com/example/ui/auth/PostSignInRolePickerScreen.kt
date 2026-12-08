package com.example.ui.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SupervisedUserCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ManagerRecord
import com.example.model.ManagerStatus
import com.example.model.PartnerCollector
import com.example.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.ContactPhonePickerButton
import com.example.ui.components.GenericStatusBadge
import com.example.util.HeaderLanguageSwitcher
import com.example.util.LanguagePreferences
import com.example.util.LocalAppLanguage
import com.example.util.LocalAppStrings

@Composable
fun PostSignInRolePickerScreen(
    userName: String,
    userEmail: String,
    isPrimaryAdmin: Boolean,
    isCoAdmin: Boolean,
    isAdmin: Boolean,
    isManager: Boolean,
    isBusy: Boolean,
    errorMessage: String?,
    onSelectRole: (UserRole) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    isPartnerManager: Boolean = false,
    myManagerRecord: ManagerRecord? = null,
    onApplyManager: (displayName: String, phone: String, notes: String) -> Unit = { _, _, _ -> },
    isPartnerCollector: Boolean = false,
    myCollectorRecord: PartnerCollector? = null,
    onSelectCollectorWorkspace: () -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    isPopup: Boolean = false
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    var showApplyManagerForm by remember { mutableStateOf(false) }
    var applyName by remember(userName) { mutableStateOf(userName) }
    var applyPhone by remember(myManagerRecord) { mutableStateOf(myManagerRecord?.phone ?: "") }
    var applyNotes by remember(myManagerRecord) { mutableStateOf(myManagerRecord?.notes ?: "") }
    val mgrStatus = myManagerRecord?.status

    val containerModifier = if (isPopup) {
        modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .padding(16.dp)
    } else {
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    }

    val scrollColumnModifier = if (isPopup) {
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    } else {
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp)
    }

    Surface(
        modifier = containerModifier,
        shape = if (isPopup) RoundedCornerShape(24.dp) else RoundedCornerShape(0.dp),
        color = if (isPopup) MaterialTheme.colorScheme.surface else Color.Transparent,
        tonalElevation = if (isPopup) 8.dp else 0.dp,
        shadowElevation = if (isPopup) 16.dp else 0.dp
    ) {
        Column(
            modifier = scrollColumnModifier,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeaderLanguageSwitcher(
                        currentLanguage = appLanguage,
                        onSelectLanguage = { LanguagePreferences.setLanguage(context, it) }
                    )
                    if (onDismiss != null) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("post_signin_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Workspace Selector"
                            )
                        }
                    }
                }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = CardDefaults.outlinedCardBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(52.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_wifast_foreground),
                                    contentDescription = "WiFast Repair Hub Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Welcome, ${userName.ifBlank { "WiFast User" }}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                if (userEmail.isNotBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        when {
                            isPrimaryAdmin -> GenericStatusBadge(
                                label = "Primary Admin Recognized (a27glenn@gmail.com)",
                                tone = BadgeTone.SUCCESS
                            )
                            isCoAdmin -> GenericStatusBadge(
                                label = "Authorized Co-Admin",
                                tone = BadgeTone.SUCCESS
                            )
                            isPartnerManager -> GenericStatusBadge(
                                label = "Authorized PisoWiFi Partner Manager",
                                tone = BadgeTone.INFO
                            )
                            isPartnerCollector -> GenericStatusBadge(
                                label = "Authorized PisoWiFi Collector Staff (Slot ${myCollectorRecord?.slotNumber ?: 1})",
                                tone = BadgeTone.INFO
                            )
                            myCollectorRecord?.isPending == true -> GenericStatusBadge(
                                label = "Partner Collector Hire Pending Admin Approval",
                                tone = BadgeTone.WARNING
                            )
                            isManager -> GenericStatusBadge(
                                label = "Authorized Operations Manager",
                                tone = BadgeTone.INFO
                            )
                            mgrStatus == ManagerStatus.PENDING.name -> GenericStatusBadge(
                                label = "Manager Application Pending Approval",
                                tone = BadgeTone.WARNING
                            )
                        }
                        Text(
                            text = strings.selectWorkspacePrompt,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("post_signin_error_banner")
                    ) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                RoleSelectionCard(
                    title = strings.customerRole,
                    subtitle = "Submit repair requests, explore verified technicians & product shop, approve quotes & pay.",
                    icon = Icons.Filled.Person,
                    accentColor = MaterialTheme.colorScheme.primary,
                    badge = "Customers",
                    badgeTone = BadgeTone.INFO,
                    enabled = !isBusy,
                    tagName = "post_signin_role_customer",
                    onClick = { onSelectRole(UserRole.CUSTOMER) }
                )

                RoleSelectionCard(
                    title = strings.technicianRole,
                    subtitle = "Apply or log in as a technician, toggle Active/Offline status, view job pins, quote & complete repairs.",
                    icon = Icons.Filled.Engineering,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    badge = "Apply / Sign In",
                    badgeTone = BadgeTone.SUCCESS,
                    enabled = !isBusy,
                    tagName = "post_signin_role_technician",
                    onClick = { onSelectRole(UserRole.TECHNICIAN) }
                )

                val managerBadgeText = when {
                    isPartnerManager -> "Partner Manager"
                    isManager || isAdmin -> "Active Manager"
                    mgrStatus == ManagerStatus.PENDING.name -> "Pending Approval"
                    mgrStatus == ManagerStatus.SUSPENDED.name -> "Suspended"
                    else -> "Apply / Sign In"
                }
                val managerBadgeTone = when {
                    isPartnerManager || isManager || isAdmin -> BadgeTone.SUCCESS
                    mgrStatus == ManagerStatus.PENDING.name -> BadgeTone.WARNING
                    mgrStatus == ManagerStatus.SUSPENDED.name -> BadgeTone.DANGER
                    else -> BadgeTone.INFO
                }

                RoleSelectionCard(
                    title = if (isPartnerManager) strings.partnerManagerRole else strings.managerRole,
                    subtitle = when {
                        isPartnerManager -> "Open PisoWiFi Partner Manager workspace: manage PisoWiFi Business Partners, sales logs, liability alerts & payouts."
                        isManager || isAdmin -> "Open Operations Manager workspace: review & assign job orders, approve technician claims, manage departments & marketplace."
                        else -> "First-time sign in? Tap here to apply as an Operations Manager with your contact number."
                    },
                    icon = Icons.Filled.SupervisedUserCircle,
                    accentColor = MaterialTheme.colorScheme.primary,
                    badge = managerBadgeText,
                    badgeTone = managerBadgeTone,
                    enabled = !isBusy,
                    tagName = "post_signin_role_manager",
                    onClick = {
                        if (isPartnerManager || isManager || isAdmin) {
                            onSelectRole(UserRole.MANAGER)
                        } else {
                            showApplyManagerForm = !showApplyManagerForm
                        }
                    }
                )

                AnimatedVisibility(visible = showApplyManagerForm && !isPartnerManager && !isManager && !isAdmin) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = CardDefaults.outlinedCardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("apply_manager_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (mgrStatus == ManagerStatus.PENDING.name) {
                                    "Manager Application Pending Review"
                                } else {
                                    "Apply as Operations Manager"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (mgrStatus == ManagerStatus.PENDING.name) {
                                    "Your Manager request ($userEmail) has been sent to the WiFast Administrator. You can continue as Customer while waiting."
                                } else {
                                    "Provide your contact number and department/branch details. Admin will review and activate your Manager account."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = applyName,
                                onValueChange = { applyName = it },
                                label = { Text("Full Name *") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_manager_name_input")
                            )
                            OutlinedTextField(
                                value = applyPhone,
                                onValueChange = { applyPhone = it },
                                label = { Text("Contact Number *") },
                                placeholder = { Text("0917 123 4567") },
                                trailingIcon = {
                                    ContactPhonePickerButton(
                                        onPhonePicked = { applyPhone = it },
                                        testTag = "apply_manager_pick_contact_button"
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_manager_phone_input")
                            )
                            OutlinedTextField(
                                value = applyNotes,
                                onValueChange = { applyNotes = it },
                                label = { Text("Branch / Department Preference") },
                                placeholder = { Text("e.g., Cebu Operations / Field Dispatch") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("apply_manager_notes_input")
                            )
                            Button(
                                onClick = {
                                    onApplyManager(applyName, applyPhone, applyNotes)
                                },
                                enabled = !isBusy && applyName.trim().length >= 2 && applyPhone.trim().length >= 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("submit_manager_application_button")
                            ) {
                                Text(
                                    if (mgrStatus == ManagerStatus.PENDING.name) {
                                        "Update Pending Application"
                                    } else {
                                        "Submit Manager Application"
                                    }
                                )
                            }
                        }
                    }
                }

                if (isPartnerCollector || isAdmin) {
                    RoleSelectionCard(
                        title = strings.collectorRole,
                        subtitle = "Collect PisoWiFi coins on scheduled dates and report Gross Sales, Bills & Customer Share to your Partner Manager.",
                        icon = Icons.Filled.Groups,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        badge = if (isPartnerCollector) "Collector Slot ${myCollectorRecord?.slotNumber ?: 1}" else "Admin Preview",
                        badgeTone = BadgeTone.INFO,
                        enabled = !isBusy,
                        tagName = "post_signin_role_collector",
                        onClick = onSelectCollectorWorkspace
                    )
                }

                val adminBadgeText = when {
                    isPrimaryAdmin -> "Primary Admin"
                    isCoAdmin -> "Co-Admin"
                    isAdmin -> "Admin"
                    isPartnerManager -> "Partner Manager"
                    isManager -> "Manager"
                    else -> "Authorized Staff Only"
                }
                val adminBadgeTone = if (isAdmin || isManager || isPartnerManager) BadgeTone.SUCCESS else BadgeTone.WARNING

                RoleSelectionCard(
                    title = strings.adminRole,
                    subtitle = "For Primary Admin (a27glenn@gmail.com), Co-Admins, and Managers to manage users, departments, technicians, payouts & operations.",
                    icon = Icons.Filled.AdminPanelSettings,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    badge = adminBadgeText,
                    badgeTone = adminBadgeTone,
                    enabled = !isBusy,
                    tagName = "post_signin_role_admin",
                    onClick = { onSelectRole(UserRole.ADMIN) }
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("post_signin_sign_out_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.useDifferentGoogle)
                }

                Text(
                    text = "Protected by WiFast Role-Based Security.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun RoleSelectionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    badge: String,
    badgeTone: BadgeTone,
    enabled: Boolean,
    tagName: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = "$title role option",
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    GenericStatusBadge(label = badge, tone = badgeTone)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
