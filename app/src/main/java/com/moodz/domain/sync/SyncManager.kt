package com.moodz.domain.sync

import android.content.Context
import android.util.Log
import com.moodz.data.api.RetrofitClient
import com.moodz.data.health.HealthConnectManager
import com.moodz.data.health.HealthConnectReader
import com.moodz.data.local.TokenManager
import com.moodz.domain.models.SyncResponse
import java.text.SimpleDateFormat
import java.util.*

sealed class SyncResult {
    data class Success(val response: SyncResponse) : SyncResult()
    data class Error(val message: String) : SyncResult()
    object NotAuthorized : SyncResult()
    object HealthConnectUnavailable : SyncResult()
    object PermissionsNotGranted : SyncResult()
}

class SyncManager(private val context: Context) {

    private val tokenManager = TokenManager(context)
    private val healthManager = HealthConnectManager.getInstance(context)
    private val prefs = context.getSharedPreferences("moodz_sync", Context.MODE_PRIVATE)

    suspend fun sync(): SyncResult {
        val token = tokenManager.getToken() ?: return SyncResult.NotAuthorized

        if (healthManager.availability() != HealthConnectManager.Availability.INSTALLED) {
            return SyncResult.HealthConnectUnavailable
        }

        if (!healthManager.hasAllPermissions()) return SyncResult.PermissionsNotGranted

        return try {
            val lastSyncMs = prefs.getLong(KEY_LAST_SYNC, System.currentTimeMillis() - THIRTY_DAYS_MS)
            val reader = HealthConnectReader(healthManager.client())
            val payload = reader.readAll(sinceMs = lastSyncMs)

            val response = RetrofitClient.create(token).sync(payload)
            prefs.edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()

            Log.d(TAG, "Sync concluído: ${response.synced}")
            SyncResult.Success(response)
        } catch (e: Exception) {
            Log.e(TAG, "Erro no sync: ${e.message}")
            SyncResult.Error(e.message ?: "Erro desconhecido")
        }
    }

    fun getLastSyncFormatted(): String {
        val ms = prefs.getLong(KEY_LAST_SYNC, 0L)
        if (ms == 0L) return "Nunca sincronizado"
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(ms))
    }

    companion object {
        private const val TAG = "SyncManager"
        private const val KEY_LAST_SYNC = "last_sync_ms"
        private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000
    }
}
