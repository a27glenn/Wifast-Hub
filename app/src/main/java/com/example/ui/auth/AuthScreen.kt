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
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SupervisedUserCircle
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.example.auth.GoogleSignInButton
import com.example.auth.SignInRolePreferences
import com.example.model.UserRole
import com.example.ui.components.ContactPhonePickerButton
import com.example.util.HeaderLanguageSwitcher
import com.example.util.LanguagePreferences
import com.example.util.LocalAppLanguage
import com.example.util.LocalAppStrings

@Composable
fun AuthScreen(
    onAuthSuccess: (UserRole) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val appLanguage = LocalAppLanguage.current
    val strings = LocalAppStrings.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showRegisterForm by remember { mutableStateOf(false) }

    var registerRole by remember { mutableStateOf(UserRole.CUSTOMER) }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }

    val canSubmitRegistration = fullName.trim().length >= 2 &&
        phone.trim().length >= 5 &&
        city.trim().length >= 2

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surface
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    HeaderLanguageSwitcher(
                        currentLanguage = appLanguage,
                        onSelectLanguage = { LanguagePreferences.setLanguage(context, it) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_hero_repair_hub),
                        contentDescription = "WiFast Repair Hub technician repairing PisoWiFi and router equipment",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = strings.appTitle,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.authTagline,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = CardDefaults.outlinedCardBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        AuthFeatureRow(
                            icon = Icons.Filled.Build,
                            title = "PisoWiFi, Networking & Tech Repairs",
                            subtitle = "Request repairs across specialized technical categories in the Philippines."
                        )
                        AuthFeatureRow(
                            icon = Icons.Filled.Security,
                            title = "Admin-Verified Technicians & Transparent Quotes",
                            subtitle = "Review itemized labor, parts, and travel quotations before work begins."
                        )
                        AuthFeatureRow(
                            icon = Icons.Filled.Speed,
                            title = "Live Tracking, FAQ & Invoice Verification",
                            subtitle = "Track repairs on the map, browse self-service FAQs, and verify GCash/Cash invoices."
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (errorMessage != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("auth_error_banner")
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                GoogleSignInButton(
                    label = strings.signInWithGoogle,
                    icon = Icons.Filled.VerifiedUser,
                    tagName = "google_sign_in_button",
                    onBeforeLaunch = {
                        errorMessage = null
                        SignInRolePreferences.clearPendingRegistration(context)
                        SignInRolePreferences.setNeedsPostSignInRolePick(context, true)
                    },
                    onAuthSuccess = {
                        errorMessage = null
                        onAuthSuccess(SignInRolePreferences.getPreferredRole(context))
                    },
                    onAuthError = { msg ->
                        errorMessage = msg
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showRegisterForm = !showRegisterForm },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("register_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (showRegisterForm) strings.hideCreateUserForm else strings.createUserRegister,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                AnimatedVisibility(visible = showRegisterForm) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                            .testTag("register_form_card"),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        ),
                        border = CardDefaults.outlinedCardBorder()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Create New Account",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Choose Customer, Apply as Technician, or Apply as Manager, then link your Google account.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = registerRole == UserRole.CUSTOMER,
                                    onClick = { registerRole = UserRole.CUSTOMER },
                                    label = { Text("Customer") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("register_role_customer")
                                )
                                FilterChip(
                                    selected = registerRole == UserRole.TECHNICIAN,
                                    onClick = { registerRole = UserRole.TECHNICIAN },
                                    label = { Text("Technician") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Filled.Engineering,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("register_role_technician")
                                )
                            }
                            FilterChip(
                                selected = registerRole == UserRole.MANAGER,
                                onClick = { registerRole = UserRole.MANAGER },
                                label = { Text("Apply as Operations Manager") },
                                leadingIcon = {
                                    Icon(
                                        Icons.Filled.SupervisedUserCircle,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_role_manager")
                            )

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name *") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_name_input")
                            )
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("Phone Number *") },
                                placeholder = { Text("0917 123 4567") },
                                trailingIcon = {
                                    ContactPhonePickerButton(
                                        onPhonePicked = { picked -> phone = picked },
                                        testTag = "register_pick_contact_button"
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_phone_input")
                            )
                            OutlinedTextField(
                                value = city,
                                onValueChange = { city = it },
                                label = { Text("City / Service Area *") },
                                placeholder = { Text("e.g., Quezon City") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_city_input")
                            )
                            OutlinedTextField(
                                value = address,
                                onValueChange = { address = it },
                                label = { Text("Address / Department Notes (Optional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("register_address_input")
                            )

                            if (!canSubmitRegistration) {
                                Text(
                                    text = "Enter your full name, phone number, and city to enable Google registration.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            GoogleSignInButton(
                                label = when (registerRole) {
                                    UserRole.TECHNICIAN -> "Create Technician with Google"
                                    UserRole.MANAGER -> "Apply as Manager with Google"
                                    else -> "Create Customer with Google"
                                },
                                icon = Icons.Filled.PersonAdd,
                                tagName = "register_google_submit_button",
                                enabled = canSubmitRegistration,
                                onBeforeLaunch = {
                                    errorMessage = null
                                    SignInRolePreferences.setPendingRegistration(
                                        context = context,
                                        role = registerRole,
                                        fullName = fullName,
                                        phone = phone,
                                        city = city,
                                        address = address
                                    )
                                },
                                onAuthSuccess = {
                                    errorMessage = null
                                    onAuthSuccess(registerRole)
                                },
                                onAuthError = { msg ->
                                    errorMessage = msg
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Sign in with Google to choose Customer, Technician, or Admin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun AuthFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
