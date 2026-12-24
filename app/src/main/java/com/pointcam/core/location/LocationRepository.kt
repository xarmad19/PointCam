package com.pointcam.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.pointcam.core.permissions.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.roundToInt

enum class GpsFixState {
    NO_PERMISSION,
    ACQUIRING,
    LOCKED,
    UNAVAILABLE
}

data class ResolvedAddress(
    val area: String? = null,
    val locality: String? = null,
    val city: String? = null,
    val district: String? = null,
    val province: String? = null,
    val country: String? = null,
    val fullAddress: String? = null
)

data class LocationSnapshot(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val altitudeMeters: Double? = null,
    val speedMs: Float? = null,
    val bearingDeg: Float? = null,
    val timestampMillis: Long? = null,
    val provider: String? = null,
    val fixState: GpsFixState = GpsFixState.ACQUIRING,
    val isApproximateOnly: Boolean = false,
    val address: ResolvedAddress = ResolvedAddress()
) {
    val hasCoordinates: Boolean get() = latitude != null && longitude != null
}

class LocationRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(context) }
    private val locationManager by lazy { context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }
    private val addressCache = ConcurrentHashMap<String, ResolvedAddress>()

    private val _locationState = MutableStateFlow(LocationSnapshot())
    val locationState: StateFlow<LocationSnapshot> = _locationState.asStateFlow()

    private var activeCallback: LocationCallback? = null
    private var activeLegacyListener: LocationListener? = null
    private var isTracking = false

    fun refreshPermissionState() {
        val perms = PermissionHelper.checkPermissions(context)
        if (!perms.hasAnyLocation) {
            _locationState.value = _locationState.value.copy(fixState = GpsFixState.NO_PERMISSION)
        }
    }

    @SuppressLint("MissingPermission")
    fun startTracking(intervalMs: Long = 3000L) {
        val perms = PermissionHelper.checkPermissions(context)
        if (!perms.hasAnyLocation) {
            _locationState.value = _locationState.value.copy(fixState = GpsFixState.NO_PERMISSION)
            return
        }
        if (isTracking) return
        isTracking = true
        _locationState.value = _locationState.value.copy(
            fixState = if (_locationState.value.hasCoordinates) GpsFixState.LOCKED else GpsFixState.ACQUIRING,
            isApproximateOnly = perms.isApproximateOnly
        )

        if (isPlayServicesAvailable()) {
            val priority = if (perms.hasFineLocation) {
                Priority.PRIORITY_HIGH_ACCURACY
            } else {
                Priority.PRIORITY_BALANCED_POWER_ACCURACY
            }
            val request = LocationRequest.Builder(priority, intervalMs)
                .setMinUpdateIntervalMillis(1500L)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    val loc = result.lastLocation ?: return
                    updateFromAndroidLocation(loc, perms.isApproximateOnly, false)
                }
            }
            activeCallback = callback
            runCatching {
                fusedClient.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null) {
                        updateFromAndroidLocation(loc, perms.isApproximateOnly, false)
                    }
                }
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            }.onFailure {
                startLegacyTracking(intervalMs, perms.isApproximateOnly)
            }
        } else {
            startLegacyTracking(intervalMs, perms.isApproximateOnly)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLegacyTracking(intervalMs: Long, isApproximateOnly: Boolean) {
        val mgr = locationManager ?: return
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                updateFromAndroidLocation(location, isApproximateOnly, false)
            }
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }
        activeLegacyListener = listener
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            runCatching {
                if (mgr.isProviderEnabled(provider)) {
                    mgr.getLastKnownLocation(provider)?.let { last ->
                        updateFromAndroidLocation(last, isApproximateOnly, false)
                    }
                    mgr.requestLocationUpdates(provider, intervalMs, 1f, listener, Looper.getMainLooper())
                }
            }
        }
    }

    fun stopTracking() {
        isTracking = false
        activeCallback?.let { cb ->
            runCatching { fusedClient.removeLocationUpdates(cb) }
        }
        activeCallback = null
        activeLegacyListener?.let { listener ->
            runCatching { locationManager?.removeUpdates(listener) }
        }
        activeLegacyListener = null
    }

    fun applyManualLocation(lat: Double, lon: Double, cityLabel: String?) {
        val trimmed = cityLabel?.trim()?.takeIf { it.isNotEmpty() }
        _locationState.value = LocationSnapshot(
            latitude = lat,
            longitude = lon,
            accuracyMeters = 1.0f,
            timestampMillis = System.currentTimeMillis(),
            provider = "manual",
            fixState = GpsFixState.LOCKED,
            isApproximateOnly = false,
            address = ResolvedAddress(city = trimmed, fullAddress = trimmed)
        )
    }

    @SuppressLint("MissingPermission")
    suspend fun getBestLocationForCapture(timeoutMs: Long = 1500L): LocationSnapshot {
        val perms = PermissionHelper.checkPermissions(context)
        if (!perms.hasAnyLocation) {
            return _locationState.value.copy(fixState = GpsFixState.NO_PERMISSION)
        }
        val current = _locationState.value
        val isRecent = current.timestampMillis != null &&
            (System.currentTimeMillis() - current.timestampMillis) < 10_000L
        if (current.hasCoordinates && isRecent && current.address.city != null) {
            return current
        }

        if (isPlayServicesAvailable()) {
            val freshLoc = withTimeoutOrNull(timeoutMs) {
                runCatching {
                    val priority = if (perms.hasFineLocation) {
                        Priority.PRIORITY_HIGH_ACCURACY
                    } else {
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY
                    }
                    fusedClient.getCurrentLocation(priority, null).await()
                }.getOrNull()
            }
            if (freshLoc != null) {
                val resolved = reverseGeocode(freshLoc.latitude, freshLoc.longitude) ?: current.address
                val updated = LocationSnapshot(
                    latitude = freshLoc.latitude,
                    longitude = freshLoc.longitude,
                    accuracyMeters = if (freshLoc.hasAccuracy()) freshLoc.accuracy else null,
                    altitudeMeters = if (freshLoc.hasAltitude()) freshLoc.altitude else null,
                    speedMs = if (freshLoc.hasSpeed()) freshLoc.speed else null,
                    bearingDeg = if (freshLoc.hasBearing()) freshLoc.bearing else null,
                    timestampMillis = freshLoc.time,
                    provider = freshLoc.provider,
                    fixState = GpsFixState.LOCKED,
                    isApproximateOnly = perms.isApproximateOnly,
                    address = resolved
                )
                _locationState.value = updated
                return updated
            }
        }
        return _locationState.value
    }

    private fun updateFromAndroidLocation(loc: Location, isApproximateOnly: Boolean, forceStaleCheck: Boolean) {
        val currentAddr = _locationState.value.address
        val snapshot = LocationSnapshot(
            latitude = loc.latitude,
            longitude = loc.longitude,
            accuracyMeters = if (loc.hasAccuracy()) loc.accuracy else null,
            altitudeMeters = if (loc.hasAltitude()) loc.altitude else null,
            speedMs = if (loc.hasSpeed()) loc.speed else null,
            bearingDeg = if (loc.hasBearing()) loc.bearing else null,
            timestampMillis = loc.time,
            provider = loc.provider,
            fixState = GpsFixState.LOCKED,
            isApproximateOnly = isApproximateOnly,
            address = currentAddr
        )
        _locationState.value = snapshot
        scope.launch {
            val resolved = reverseGeocode(loc.latitude, loc.longitude)
            if (resolved != null) {
                _locationState.value = _locationState.value.copy(address = resolved)
            }
        }
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): ResolvedAddress? = withContext(Dispatchers.IO) {
        val key = cacheKey(lat, lon)
        addressCache[key]?.let { return@withContext it }
        if (!Geocoder.isPresent()) return@withContext null

        val geocoder = Geocoder(context, Locale.getDefault())
        val addr: Address? = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1) { list ->
                        if (cont.isActive) cont.resume(list.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
            }
        } catch (_: Exception) {
            null
        }

        addr?.let { a ->
            val resolved = ResolvedAddress(
                area = a.subThoroughfare ?: a.thoroughfare,
                locality = a.subLocality ?: a.thoroughfare,
                city = a.locality ?: a.subAdminArea,
                district = a.subAdminArea,
                province = a.adminArea,
                country = a.countryName,
                fullAddress = (0..a.maxAddressLineIndex).mapNotNull { idx -> a.getAddressLine(idx) }
                    .joinToString(", ")
                    .takeIf { it.isNotBlank() }
            )
            addressCache[key] = resolved
            resolved
        }
    }

    private fun cacheKey(lat: Double, lon: Double): String {
        return "${(lat * 1000.0).roundToInt()},${(lon * 1000.0).roundToInt()}"
    }

    private fun isPlayServicesAvailable(): Boolean {
        return try {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        } catch (_: Exception) {
            false
        }
    }
}
