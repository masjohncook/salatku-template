/**
 * @author      masjohncook
 * @version     1.0.0
 * @copyright   (C) Copyright 2026
 * @license     None
 * @maintainer  masjohncook
 * @status      Development
 */
package com.example.shalatku.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale

// Seam for testability: ShalatkuViewModel depends on this interface, not the concrete
// Play-Services-backed class, so unit tests can substitute a plain in-memory fake.
/**
 * Abstraction over "get the device's last known location" so callers don't
 * depend on a concrete Play Services implementation.
 */
interface LocationSource {
    /**
     * Returns the device's last known location, if available.
     *
     * @return a (latitude, longitude) pair, or null if unavailable/denied.
     */
    suspend fun getLastLocation(): Pair<Double, Double>?

    /**
     * Reverse-geocodes [lat] and [lon] into a human-readable city/region name
     * (e.g. "Yogyakarta, Indonesia"). Returns a fallback string on failure.
     */
    suspend fun getLocationName(lat: Double, lon: Double): String
}

// Device location for the real prayer schedule / Qibla direction. Requires
// ACCESS_COARSE_LOCATION to already be granted by the caller before use.
/**
 * Play-Services-backed [LocationSource] used to power the real prayer
 * schedule and Qibla direction features.
 *
 * @param context application/activity context used to obtain the fused
 * location provider client.
 */
class LocationProvider(private val context: Context) : LocationSource {

    @SuppressLint("MissingPermission")
    /**
     * Requests a fresh fix from the fused location provider using
     * [FusedLocationProviderClient.getCurrentLocation] (GPS-priority, with a
     * bounded wait), rather than the cached `lastLocation` value, so a newly-set
     * mock location (emulator) or a device that has moved is picked up quickly
     * instead of returning a stale fix. Falls back to the cached `lastLocation`
     * if the fresh request times out (e.g. no GPS/network fix available yet).
     * Caller must already hold ACCESS_COARSE_LOCATION.
     *
     * @return a (latitude, longitude) pair, or null on failure/no fix.
     */
    override suspend fun getLastLocation(): Pair<Double, Double>? {
        val fresh = getFreshLocation()
        if (fresh != null) return fresh
        return getCachedLocation()
    }

    /** Actively requests a new GPS-priority fix, bounded to [FRESH_FIX_TIMEOUT_MS]. */
    private suspend fun getFreshLocation(): Pair<Double, Double>? = suspendCancellableCoroutine { cont ->
        try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cancellationSource = CancellationTokenSource()
            cont.invokeOnCancellation { cancellationSource.cancel() }
            val request = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                .setDurationMillis(FRESH_FIX_TIMEOUT_MS)
                .build()
            client.getCurrentLocation(request, cancellationSource.token)
                .addOnSuccessListener { loc ->
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(loc?.let { it.latitude to it.longitude }))
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resumeWith(Result.success(null))
                }
        } catch (e: SecurityException) {
            if (cont.isActive) cont.resumeWith(Result.success(null))
        }
    }

    /** Falls back to whatever fix the fused provider already has cached. */
    private suspend fun getCachedLocation(): Pair<Double, Double>? = suspendCancellableCoroutine { cont ->
        try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.lastLocation
                .addOnSuccessListener { loc ->
                    if (cont.isActive) {
                        cont.resumeWith(Result.success(loc?.let { it.latitude to it.longitude }))
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resumeWith(Result.success(null))
                }
        } catch (e: SecurityException) {
            if (cont.isActive) cont.resumeWith(Result.success(null))
        }
    }

    /**
     * Reverse-geocodes [lat] and [lon] using Android's built-in [Geocoder].
     * Runs off the main thread. Falls back to a formatted lat/lon string if the
     * geocoder returns no matches or network lookups fail.
     */
    override suspend fun getLocationName(lat: Double, lon: Double): String = withContext(Dispatchers.IO) {
        runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            val addr = addresses?.firstOrNull()
            if (addr != null) {
                val city = addr.locality ?: addr.subAdminArea ?: addr.adminArea
                val country = addr.countryName
                listOfNotNull(city, country).joinToString(", ")
            } else {
                String.format(Locale.US, "%.3f, %.3f", lat, lon)
            }
        }.getOrDefault(String.format(Locale.US, "%.3f, %.3f", lat, lon))
    }

    companion object {
        // Fallback used when location permission isn't granted or the fetch fails:
        // Yogyakarta, so the schedule/Qibla features still work out of the box.
        val FALLBACK_LOCATION = -7.7956 to 110.3695

        // Bounds how long we wait for a fresh GPS fix before falling back to the
        // provider's cached location, so the UI never hangs indefinitely.
        private const val FRESH_FIX_TIMEOUT_MS = 8_000L
    }
}
