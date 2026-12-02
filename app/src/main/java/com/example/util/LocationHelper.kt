package com.example.util

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class DeviceCoordinates(
    val latitude: Double,
    val longitude: Double
)

data class CityHubPreset(
    val label: String,
    val latitude: Double,
    val longitude: Double
)

data class ResolvedPinAddress(
    val cityArea: String,
    val fullAddress: String
)

object LocationHelper {

    val PH_CITY_PRESETS = listOf(
        CityHubPreset("Quezon City Hub", 14.6760, 121.0437),
        CityHubPreset("Manila Central", 14.5995, 120.9842),
        CityHubPreset("Makati CBD", 14.5547, 121.0244),
        CityHubPreset("Pasig / Ortigas", 14.5764, 121.0851),
        CityHubPreset("Cebu City", 10.3157, 123.8854),
        CityHubPreset("Davao City", 7.1907, 125.4553)
    )

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun parseCoordinate(raw: String): Double? {
        val cleaned = raw.trim()
            .replace(',', '.')
            .replace("°", "")
            .replace("N", "", ignoreCase = true)
            .replace("E", "", ignoreCase = true)
            .trim()
        return cleaned.toDoubleOrNull()
    }

    @Suppress("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): Result<DeviceCoordinates> {
        if (!hasLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission is required to read GPS coordinates."))
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        val timedResult = withTimeoutOrNull(8000L) {
            suspendCancellableCoroutine { cont ->
                val cts = CancellationTokenSource()
                cont.invokeOnCancellation { cts.cancel() }
                try {
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                        .addOnSuccessListener { location ->
                            if (!cont.isActive) return@addOnSuccessListener
                            if (location != null) {
                                cont.resume(Result.success(DeviceCoordinates(location.latitude, location.longitude)))
                            } else {
                                client.lastLocation
                                    .addOnSuccessListener { last ->
                                        if (!cont.isActive) return@addOnSuccessListener
                                        if (last != null) {
                                            cont.resume(Result.success(DeviceCoordinates(last.latitude, last.longitude)))
                                        } else {
                                            cont.resume(Result.failure(IllegalStateException("GPS location unavailable right now. Select a nearby city hub or enter coordinates.")))
                                        }
                                    }
                                    .addOnFailureListener { err ->
                                        if (cont.isActive) cont.resume(Result.failure(err))
                                    }
                            }
                        }
                        .addOnFailureListener { _ ->
                            client.lastLocation
                                .addOnSuccessListener { last ->
                                    if (!cont.isActive) return@addOnSuccessListener
                                    if (last != null) {
                                        cont.resume(Result.success(DeviceCoordinates(last.latitude, last.longitude)))
                                    } else {
                                        cont.resume(Result.failure(IllegalStateException("GPS location unavailable right now. Select a nearby city hub or enter coordinates.")))
                                    }
                                }
                                .addOnFailureListener { lastErr ->
                                    if (cont.isActive) cont.resume(Result.failure(lastErr))
                                }
                        }
                } catch (sec: SecurityException) {
                    if (cont.isActive) cont.resume(Result.failure(sec))
                }
            }
        }
        return timedResult ?: Result.failure(
            IllegalStateException("GPS fix timed out. Try a nearby City Hub chip or enter your area manually.")
        )
    }

    @Suppress("DEPRECATION")
    suspend fun reverseGeocodeCityAndAddress(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ResolvedPinAddress = withContext(Dispatchers.IO) {
        val nearestHub = PH_CITY_PRESETS.minByOrNull {
            calculateDistanceKm(latitude, longitude, it.latitude, it.longitude)
        }
        val fallbackCity = nearestHub?.label?.replace(" Hub", "")?.replace(" Central", "") ?: "Pinned GPS Area"
        val fallbackAddr = "GPS Pin (${String.format(Locale.US, "%.4f, %.4f", latitude, longitude)})"
        if (!Geocoder.isPresent()) {
            return@withContext ResolvedPinAddress(fallbackCity, fallbackAddr)
        }
        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(2500L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { list ->
                            if (cont.isActive) cont.resume(list)
                        }
                    }
                }.orEmpty()
            } else {
                geocoder.getFromLocation(latitude, longitude, 1).orEmpty()
            }
            val first = addresses.firstOrNull()
            if (first != null) {
                val city = listOfNotNull(
                    first.locality,
                    first.subAdminArea,
                    first.adminArea
                ).firstOrNull { it.isNotBlank() } ?: fallbackCity
                val line = first.getAddressLine(0)?.takeIf { it.isNotBlank() } ?: fallbackAddr
                ResolvedPinAddress(cityArea = city.take(70), fullAddress = line.take(220))
            } else {
                ResolvedPinAddress(fallbackCity, fallbackAddr)
            }
        } catch (_: Exception) {
            ResolvedPinAddress(fallbackCity, fallbackAddr)
        }
    }

    /**
     * Pure-JVM Haversine distance calculation in kilometers.
     */
    fun calculateDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return earthRadiusKm * c
    }

    fun estimateTravelMinutes(distanceKm: Double): Int {
        return (distanceKm * 3.5).roundToInt().coerceAtLeast(5)
    }

    fun formatCoordinateSummary(latitude: Double, longitude: Double): String {
        return String.format(Locale.US, "%.4f° N, %.4f° E", latitude, longitude)
    }

    fun formatBookingDateUtc(utcMidnightMillis: Long): String {
        val sdf = SimpleDateFormat("EEE, MMM dd, yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(utcMidnightMillis))
    }

    fun openInExternalMaps(
        context: Context,
        latitude: Double,
        longitude: Double,
        label: String
    ): Boolean {
        val encodedLabel = Uri.encode(label.ifBlank { "WiFast Technician" })
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
            try {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, webUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun dialPhoneNumber(
        context: Context,
        phoneNumber: String
    ): Boolean {
        val sanitized = phoneNumber.trim().replace(Regex("[^+0-9*#]"), "")
        if (sanitized.isBlank()) return false
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$sanitized")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendSmsToNumber(
        context: Context,
        phoneNumber: String,
        prefilledMessage: String = ""
    ): Boolean {
        val sanitized = phoneNumber.trim().replace(Regex("[^+0-9*#]"), "")
        if (sanitized.isBlank()) return false
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$sanitized")).apply {
            if (prefilledMessage.isNotBlank()) {
                putExtra("sms_body", prefilledMessage)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openFacebookMessenger(
        context: Context,
        pageUrl: String
    ): Boolean {
        val target = pageUrl.trim().ifBlank { "https://www.facebook.com/WiFastRepairHub" }
        val normalized = if (target.startsWith("http://", ignoreCase = true) ||
            target.startsWith("https://", ignoreCase = true) ||
            target.startsWith("fb-messenger://", ignoreCase = true) ||
            target.startsWith("fb://", ignoreCase = true)
        ) {
            target
        } else {
            "https://www.facebook.com/$target"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun resolvePickedContactPhone(context: Context, contactUri: Uri): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return try {
            val resolver = context.contentResolver
            var contactId: String? = null
            resolver.query(
                contactUri,
                arrayOf(ContactsContract.Contacts._ID),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                    if (idx >= 0) contactId = cursor.getString(idx)
                }
            }
            val id = contactId ?: return null
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                arrayOf(id),
                null
            )?.use { phoneCursor ->
                if (phoneCursor.moveToFirst()) {
                    val numIdx = phoneCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    if (numIdx >= 0) phoneCursor.getString(numIdx)?.trim() else null
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }
}
