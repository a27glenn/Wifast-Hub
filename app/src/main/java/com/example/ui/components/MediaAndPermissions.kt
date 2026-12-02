package com.example.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.util.LocationHelper
import java.io.File

object PermissionPreferences {
    private const val PREFS_NAME = "wifast_permission_prefs"
    private const val KEY_ONBOARDING_SHOWN = "onboarding_prompt_shown_v2"

    fun shouldShowOnboarding(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ONBOARDING_SHOWN, false)) return false
        return !hasAllRecommendedPermissions(context)
    }

    fun markOnboardingShown(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ONBOARDING_SHOWN, true)
            .apply()
    }

    fun requiredOnboardingPermissions(): List<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        add(Manifest.permission.CAMERA)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    fun hasContactsPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun hasNotificationPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    fun hasAllRecommendedPermissions(context: Context): Boolean =
        LocationHelper.hasLocationPermission(context) &&
            hasCameraPermission(context) &&
            hasContactsPermission(context) &&
            hasNotificationPermission(context)
}

fun createTempCameraPhotoUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
        val file = File(dir, "wifast_cam_${System.currentTimeMillis()}.jpg")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

/**
 * Reusable photo picker supporting both Take Photo (Camera) and Choose from Gallery (Photo Picker).
 */
@Composable
fun PhotoSourcePickerButton(
    label: String,
    onImageSelected: (Uri) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = true,
    testTag: String = "photo_source_button"
) {
    val context = LocalContext.current
    var showSourceDialog by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImageSelected(uri)
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        pendingCameraUri = null
        if (success && captured != null) {
            onImageSelected(captured)
        }
    }

    val launchCamera: () -> Unit = {
        val uri = createTempCameraPhotoUri(context)
        if (uri != null) {
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Unable to open camera file storage.", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCamera()
        } else {
            Toast.makeText(context, "Camera permission is needed to capture photos.", Toast.LENGTH_SHORT).show()
        }
    }

    if (outlined) {
        OutlinedButton(
            onClick = { showSourceDialog = true },
            enabled = enabled,
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Icon(Icons.Filled.AddAPhoto, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    } else {
        FilledTonalButton(
            onClick = { showSourceDialog = true },
            enabled = enabled,
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        ) {
            Icon(Icons.Filled.AddAPhoto, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }

    if (showSourceDialog) {
        AlertDialog(
            onDismissRequest = { showSourceDialog = false },
            icon = { Icon(Icons.Filled.AddAPhoto, contentDescription = null) },
            title = { Text("Upload Photo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose how you want to attach your photo:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            showSourceDialog = false
                            if (PermissionPreferences.hasCameraPermission(context)) {
                                launchCamera()
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("${testTag}_camera")
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Take Photo (Camera)")
                    }
                    OutlinedButton(
                        onClick = {
                            showSourceDialog = false
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("${testTag}_gallery")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Choose from Gallery")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSourceDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

/**
 * Compact button next to phone inputs that picks a phone number from Contacts using READ_CONTACTS.
 */
@Composable
fun ContactPhonePickerButton(
    onPhonePicked: (String) -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "pick_contact_phone_button"
) {
    val context = LocalContext.current
    val contactLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val resolved = LocationHelper.resolvePickedContactPhone(context, uri)
            if (!resolved.isNullOrBlank()) {
                onPhonePicked(resolved)
            } else {
                Toast.makeText(context, "No phone number found on selected contact.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactLauncher.launch(null)
        } else {
            Toast.makeText(context, "Contacts permission is needed to pick a phone number.", Toast.LENGTH_SHORT).show()
        }
    }

    IconButton(
        onClick = {
            if (PermissionPreferences.hasContactsPermission(context)) {
                contactLauncher.launch(null)
            } else {
                permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Icon(
            imageVector = Icons.Filled.Contacts,
            contentDescription = "Pick phone number from contacts",
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * Friendly onboarding dialog prompting users to grant Location, Camera, Contacts, and Notification permissions.
 */
@Composable
fun PermissionsOnboardingDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var locationOk by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var cameraOk by remember { mutableStateOf(PermissionPreferences.hasCameraPermission(context)) }
    var contactsOk by remember { mutableStateOf(PermissionPreferences.hasContactsPermission(context)) }
    var notificationsOk by remember { mutableStateOf(PermissionPreferences.hasNotificationPermission(context)) }

    val multiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        locationOk = LocationHelper.hasLocationPermission(context)
        cameraOk = PermissionPreferences.hasCameraPermission(context)
        contactsOk = PermissionPreferences.hasContactsPermission(context)
        notificationsOk = PermissionPreferences.hasNotificationPermission(context)
        PermissionPreferences.markOnboardingShown(context)
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = {
            PermissionPreferences.markOnboardingShown(context)
            onDismiss()
        },
        icon = {
            Icon(
                imageVector = Icons.Filled.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Allow App Permissions",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "For the smoothest WiFast Repair Hub experience, please allow these permissions:",
                    style = MaterialTheme.typography.bodyMedium
                )
                PermissionInfoRow(
                    icon = Icons.Filled.LocationOn,
                    title = "Location (GPS)",
                    detail = "Pin repair site coordinates & match nearby technicians.",
                    granted = locationOk
                )
                PermissionInfoRow(
                    icon = Icons.Filled.CameraAlt,
                    title = "Camera",
                    detail = "Take photos of defective equipment, IDs, & receipts.",
                    granted = cameraOk
                )
                PermissionInfoRow(
                    icon = Icons.Filled.Contacts,
                    title = "Contacts",
                    detail = "Quickly fill mobile numbers from your contact list.",
                    granted = contactsOk
                )
                PermissionInfoRow(
                    icon = Icons.Filled.NotificationsActive,
                    title = "Notifications",
                    detail = "Receive job order updates and manager approvals.",
                    granted = notificationsOk
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val needed = PermissionPreferences.requiredOnboardingPermissions().toTypedArray()
                    multiLauncher.launch(needed)
                },
                modifier = Modifier.testTag("allow_permissions_onboarding_button")
            ) {
                Text("Allow Needed Permissions")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    PermissionPreferences.markOnboardingShown(context)
                    onDismiss()
                },
                modifier = Modifier.testTag("skip_permissions_onboarding_button")
            ) {
                Text("Later")
            }
        }
    )
}

@Composable
private fun PermissionInfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    granted: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else icon,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (granted) "$title (Allowed)" else title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
