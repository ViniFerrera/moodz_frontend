package com.moodz.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*

/**
 * Gerencia o Health Connect (Google) — lê dados de saúde que o Samsung Health
 * sincroniza automaticamente, sem exigir registro no Samsung Developer Portal.
 */
class HealthConnectManager private constructor(private val appContext: Context) {

    enum class Availability { INSTALLED, UPDATE_REQUIRED, NOT_SUPPORTED }

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(BodyFatRecord::class),
    )

    fun availability(): Availability = when (HealthConnectClient.getSdkStatus(appContext)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.INSTALLED
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.UPDATE_REQUIRED
        else -> Availability.NOT_SUPPORTED
    }

    fun client(): HealthConnectClient = HealthConnectClient.getOrCreate(appContext)

    suspend fun hasAllPermissions(): Boolean {
        if (availability() != Availability.INSTALLED) return false
        val granted = client().permissionController.getGrantedPermissions()
        return granted.containsAll(permissions)
    }

    companion object {
        // Package do app Health Connect na Play Store (Android < 14)
        const val HEALTH_CONNECT_PACKAGE = "com.google.android.apps.healthdata"

        @Volatile
        private var instance: HealthConnectManager? = null

        fun getInstance(context: Context): HealthConnectManager {
            return instance ?: synchronized(this) {
                instance ?: HealthConnectManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
