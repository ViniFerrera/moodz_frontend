package com.moodz.data.samsung

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import com.samsung.android.sdk.health.data.HealthDataService
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.permission.AccessType
import com.samsung.android.sdk.health.data.permission.Permission
import com.samsung.android.sdk.health.data.request.DataTypes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class SamsungHealthManager private constructor(private val appContext: Context) {

    enum class ConnectionState { READY, PERMISSIONS_NEEDED, UNAVAILABLE }

    private val _connectionState = MutableStateFlow(ConnectionState.PERMISSIONS_NEEDED)
    val connectionState: StateFlow<ConnectionState> = _connectionState

    var lastError: String? = null
        private set

    private val _store: HealthDataStore? by lazy {
        try {
            HealthDataService.getStore(appContext)
        } catch (e: Exception) {
            lastError = e.javaClass.simpleName + ": " + e.message
            Log.e(TAG, "getStore falhou: $lastError")
            _connectionState.value = ConnectionState.UNAVAILABLE
            null
        }
    }

    val isAvailable: Boolean get() = _connectionState.value != ConnectionState.UNAVAILABLE

    fun getStore(): HealthDataStore? = _store

    /** Verifica se o Samsung Health app está instalado no dispositivo */
    fun isSamsungHealthInstalled(): Boolean {
        return try {
            appContext.packageManager.getPackageInfo("com.sec.android.app.shealth", 0)
            true
        } catch (_: Exception) { false }
    }

    /** Abre o Samsung Health app para o usuário instalar/atualizar se necessário */
    fun openSamsungHealth(activity: Activity) {
        try {
            val intent = appContext.packageManager
                .getLaunchIntentForPackage("com.sec.android.app.shealth")
                ?: Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            activity.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Não foi possível abrir Samsung Health: ${e.message}")
        }
    }

    suspend fun checkPermissions(): Boolean {
        val s = _store ?: return false
        return try {
            val needed = requiredPermissions()
            val granted = s.getGrantedPermissions(needed)
            val hasAll = granted.containsAll(needed)
            _connectionState.value = if (hasAll) ConnectionState.READY else ConnectionState.PERMISSIONS_NEEDED
            hasAll
        } catch (e: Exception) {
            lastError = e.javaClass.simpleName + ": " + e.message
            Log.w(TAG, "checkPermissions falhou: $lastError")
            false
        }
    }

    suspend fun requestPermissions(activity: Activity): Boolean {
        val s = _store ?: run {
            lastError = "HealthDataStore não inicializado"
            return false
        }
        return try {
            val needed = requiredPermissions()
            Log.d(TAG, "Solicitando ${needed.size} permissões...")
            val granted = s.requestPermissions(needed, activity)
            Log.d(TAG, "Permissões concedidas: ${granted.size}/${needed.size}")
            val hasAll = granted.containsAll(needed)
            _connectionState.value = if (hasAll) ConnectionState.READY else ConnectionState.PERMISSIONS_NEEDED
            if (!hasAll) lastError = "Concedidas ${granted.size} de ${needed.size} permissões"
            hasAll
        } catch (e: Exception) {
            lastError = e.javaClass.simpleName + ": " + e.message
            Log.e(TAG, "requestPermissions falhou: $lastError")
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
