package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.model.UserRole
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

data class PendingRegistrationData(
    val active: Boolean = false,
    val role: UserRole = UserRole.CUSTOMER,
    val fullName: String = "",
    val phone: String = "",
    val city: String = "",
    val address: String = ""
)

object SignInRolePreferences {
    private const val PREFS_NAME = "wifast_auth_prefs"
    private const val KEY_PREFERRED_ROLE = "preferred_sign_in_role"
    private const val KEY_NEEDS_ROLE_PICK = "needs_post_sign_in_role_pick"
    private const val KEY_REG_ACTIVE = "pending_reg_active"
    private const val KEY_REG_ROLE = "pending_reg_role"
    private const val KEY_REG_NAME = "pending_reg_name"
    private const val KEY_REG_PHONE = "pending_reg_phone"
    private const val KEY_REG_CITY = "pending_reg_city"
    private const val KEY_REG_ADDRESS = "pending_reg_address"

    @Volatile
    private var lastSelectedRole: UserRole = UserRole.CUSTOMER

    @Volatile
    private var inMemoryNeedsRolePick: Boolean = false

    @Volatile
    private var inMemoryPendingReg: PendingRegistrationData = PendingRegistrationData()

    fun setPreferredRole(context: Context, role: UserRole) {
        val safeRole = when (role) {
            UserRole.TECHNICIAN -> UserRole.TECHNICIAN
            UserRole.ADMIN -> UserRole.ADMIN
            UserRole.MANAGER -> UserRole.MANAGER
            UserRole.CO_ADMIN -> UserRole.CO_ADMIN
            else -> UserRole.CUSTOMER
        }
        lastSelectedRole = safeRole
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_PREFERRED_ROLE, safeRole.name)
                .apply()
        }
    }

    fun getPreferredRole(context: Context): UserRole {
        val saved = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_PREFERRED_ROLE, null)
        }.getOrNull()
        return if (saved != null) UserRole.fromRaw(saved) else lastSelectedRole
    }

    fun setNeedsPostSignInRolePick(context: Context, needsPick: Boolean) {
        inMemoryNeedsRolePick = needsPick
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_NEEDS_ROLE_PICK, needsPick)
                .apply()
        }
    }

    fun needsPostSignInRolePick(context: Context): Boolean {
        val saved = runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_NEEDS_ROLE_PICK, inMemoryNeedsRolePick)
        }.getOrDefault(inMemoryNeedsRolePick)
        return saved || inMemoryNeedsRolePick
    }

    fun setPendingRegistration(
        context: Context,
        role: UserRole,
        fullName: String,
        phone: String,
        city: String,
        address: String
    ) {
        val safeRole = when (role) {
            UserRole.TECHNICIAN -> UserRole.TECHNICIAN
            UserRole.MANAGER -> UserRole.MANAGER
            else -> UserRole.CUSTOMER
        }
        inMemoryPendingReg = PendingRegistrationData(
            active = true,
            role = safeRole,
            fullName = fullName.trim(),
            phone = phone.trim(),
            city = city.trim(),
            address = address.trim()
        )
        setPreferredRole(context, safeRole)
        setNeedsPostSignInRolePick(context, false)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_REG_ACTIVE, true)
                .putString(KEY_REG_ROLE, safeRole.name)
                .putString(KEY_REG_NAME, fullName.trim())
                .putString(KEY_REG_PHONE, phone.trim())
                .putString(KEY_REG_CITY, city.trim())
                .putString(KEY_REG_ADDRESS, address.trim())
                .apply()
        }
    }

    fun getPendingRegistration(context: Context): PendingRegistrationData {
        if (inMemoryPendingReg.active) return inMemoryPendingReg
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_REG_ACTIVE, false)) {
                PendingRegistrationData()
            } else {
                PendingRegistrationData(
                    active = true,
                    role = UserRole.fromRaw(prefs.getString(KEY_REG_ROLE, UserRole.CUSTOMER.name)),
                    fullName = prefs.getString(KEY_REG_NAME, "") ?: "",
                    phone = prefs.getString(KEY_REG_PHONE, "") ?: "",
                    city = prefs.getString(KEY_REG_CITY, "") ?: "",
                    address = prefs.getString(KEY_REG_ADDRESS, "") ?: ""
                )
            }
        }.getOrDefault(PendingRegistrationData())
    }

    fun clearPendingRegistration(context: Context) {
        inMemoryPendingReg = PendingRegistrationData()
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_REG_ACTIVE)
                .remove(KEY_REG_ROLE)
                .remove(KEY_REG_NAME)
                .remove(KEY_REG_PHONE)
                .remove(KEY_REG_CITY)
                .remove(KEY_REG_ADDRESS)
                .apply()
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val target = context.findActivity() ?: context
            val cred = credentialManager.getCredential(target, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val activity = context.findActivity()
                ?: throw IllegalStateException("Unable to locate Activity context for Google Sign-In. Please try again.")
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(formatAuthErrorWithNextStep(e))
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

@Composable
fun GoogleSignInButton(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Sign in with Google",
    icon: ImageVector = Icons.Filled.VerifiedUser,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    tagName: String = "google_sign_in_button",
    enabled: Boolean = true,
    onBeforeLaunch: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }

    Button(
        onClick = {
            onBeforeLaunch()
            isLoading = true
            onGoogleSignInClicked(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {
                    isLoading = false
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    isLoading = false
                    onAuthError(msg)
                },
                scope = scope,
                onAuthCancelled = { isLoading = false }
            )
        },
        enabled = enabled && !isLoading,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag(tagName),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = contentColor,
                strokeWidth = 2.dp
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

fun normalizePhoneToE164(raw: String): String {
    val trimmed = raw.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
    return when {
        trimmed.startsWith("+") -> trimmed
        trimmed.startsWith("09") && trimmed.length == 11 -> "+63${trimmed.substring(1)}"
        trimmed.startsWith("639") && trimmed.length == 12 -> "+$trimmed"
        trimmed.startsWith("9") && trimmed.length == 10 -> "+63$trimmed"
        else -> trimmed
    }
}

fun formatAuthErrorWithNextStep(error: Throwable?): String {
    val raw = error?.localizedMessage.orEmpty()
    return when {
        raw.contains("network", ignoreCase = true) ->
            "Sign-in failed due to a network issue. Next step: Check your internet connection and tap Sign in with Google again."
        raw.contains("NoCredentialException", ignoreCase = true) ||
            raw.contains("No credentials available", ignoreCase = true) ->
            "No Google account is active on this device yet. Next step: Add a Google account in Android Settings > Accounts, then retry Sign in with Google."
        raw.contains("17006") || raw.contains("operation is not allowed", ignoreCase = true) ->
            "This sign-in method is disabled on the backend. Next step: Use Sign in with Google to access your customer, technician, or manager account."
        raw.isNotBlank() ->
            "Sign-in failed ($raw). Next step: Retry Sign in with Google or restart the app if Google Play Services was updating."
        else ->
            "Sign-in failed. Next step: Check your device Google account and network connection, then tap Sign in with Google."
    }
}



