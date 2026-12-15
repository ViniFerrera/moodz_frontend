package com.moodz.data.samsung

import android.app.Activity
import android.content.Context
import android.util.Log
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataTypes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SamsungHealthManager private constructor(context: Context) {

    enum class ConnectionState { READY, PERMISSIONS_NEEDED, UNAVAILABLE }

    private val _connectionState = MutableStateFlow(ConnectionState.PERMISSIONS_NEEDED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    private val _store: HealthDataStore? by lazy {
        try {
            HealthDataService.getStore(context.applicationContext)
        } catch (e: Exception) {
            Log.e(TAG, "Samsung Health indisponível: ${e.message}")
            _connectionState.value = ConnectionState.UNAVAILABLE
            null
        }
    }

    val isAvailable: Boolean get() = _connectionState.value != ConnectionState.UNAVAILABLE

    fun getStore(): HealthDataStore? = _store

    suspend fun checkPermissions(): Boolean {
        val s = _store ?: return false
        return try {
            val needed = requiredPermissions()
            val granted = s.getGrantedPermissions(needed)
            val hasAll = granted.containsAll(needed)
            _connectionState.value = if (hasAll) ConnectionState.READY else ConnectionState.PERMISSIONS_NEEDED
            hasAll
        } catch (e: Exception) {
            Log.w(TAG, "Erro ao verificar permissões: ${e.message}")
            false
        }
    }

    suspend fun requestPermissions(activity: Activity): Boolean {
        val s = _store ?: return false
        return try {
            val needed = requiredPermissions()
            val granted = s.requestPermissions(needed, activity)
            val hasAll = granted.containsAll(needed)
            _connectionState.value = if (hasAll) ConnectionState.READY else ConnectionState.PERMISSIONS_NEEDED
            hasAll
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao solicitar permissões: ${e.message}")
            false
        }
    }

    private fun requiredPermissions(): Set<Permission> = setOf(
        Permission.of(DataTypes.EXERCISE, AccessType.READ),
        Permission.of(DataTypes.HEART_RATE, AccessType.READ),
        Permission.of(DataTypes.SLEEP, AccessType.READ),
        Permission.of(DataTypes.BLOOD_OXYGEN, AccessType.READ),
        Permission.of(DataTypes.BODY_COMPOSITION, AccessType.READ),
        Permission.of(DataTypes.STEPS, AccessType.READ),
        Permission.of(DataTypes.ACTIVITY_SUMMARY, AccessType.READ),
    )

    companion object {
        private const val TAG = "SamsungHealthManager"

        @Volatile
        private var instance: SamsungHealthManager? = null

        fun getInstance(context: Context): SamsungHealthManager {
            return instance ?: synchronized(this) {
                instance ?: SamsungHealthManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
