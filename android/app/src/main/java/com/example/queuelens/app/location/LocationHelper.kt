package com.example.queuelens.app.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class LocationCoordinates(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float = 0f
)

class LocationHelper(private val context: Context) {

    private val fusedLocationClient =
        LocationServices.getFusedLocationProviderClient(context.applicationContext)

    fun hasLocationPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        return fineGranted || coarseGranted
    }

    fun isLocationEnabled(): Boolean {
        val locationManager =
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    ///Lấy tọa độ GPS hiện tại (ưu tiên độ chính xác cao, tự động fallback sang lastLocation nếu đang test trong nhà và tín hiệu vệ tinh chậm).
    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): Result<LocationCoordinates> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("Ứng dụng chưa được cấp quyền truy cập vị trí (GPS)"))
        }

        if (!isLocationEnabled()) {
            return Result.failure(IllegalStateException("Vui lòng bật dịch vụ Vị trí (GPS) trên điện thoại"))
        }

        val freshLocation = fetchFreshLocation()
        if (freshLocation != null) {
            return Result.success(
                LocationCoordinates(
                    latitude = freshLocation.latitude,
                    longitude = freshLocation.longitude,
                    accuracyMeters = freshLocation.accuracy
                )
            )
        }

        val cachedLocation = fetchLastKnownLocation()
        if (cachedLocation != null) {
            return Result.success(
                LocationCoordinates(
                    latitude = cachedLocation.latitude,
                    longitude = cachedLocation.longitude,
                    accuracyMeters = cachedLocation.accuracy
                )
            )
        }

        return Result.failure(
            Exception("Không thể lấy tọa độ GPS. Hãy di chuyển ra nơi thoáng hoặc mở Google Maps để định vị lại")
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchFreshLocation(): Location? =
        suspendCancellableCoroutine { continuation ->
            val cancellationTokenSource = CancellationTokenSource()

            continuation.invokeOnCancellation {
                cancellationTokenSource.cancel()
            }

            fusedLocationClient.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellationTokenSource.token
            ).addOnSuccessListener { location ->
                if (continuation.isActive) {
                    continuation.resume(location)
                }
            }.addOnFailureListener {
                if (continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }

    @SuppressLint("MissingPermission")
    private suspend fun fetchLastKnownLocation(): Location? =
        suspendCancellableCoroutine { continuation ->
            fusedLocationClient.lastLocation
                .addOnSuccessListener { location ->
                    if (continuation.isActive) {
                        continuation.resume(location)
                    }
                }
                .addOnFailureListener {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
        }
}