package com.moodz.workers

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.moodz.domain.sync.SyncManager
import com.moodz.domain.sync.SyncResult

class DailySyncWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Log.d(TAG, "DailySyncWorker iniciado")
        return when (val result = SyncManager(applicationContext).sync()) {
            is SyncResult.Success -> {
                Log.d(TAG, "Sync automático: ${result.response.synced}")
                Result.success()
            }
            is SyncResult.NotAuthorized -> {
                Log.w(TAG, "Usuário não autenticado")
                Result.failure()
            }
            is SyncResult.HealthConnectUnavailable -> {
                Log.w(TAG, "Health Connect não disponível")
                Result.failure()
            }
            is SyncResult.PermissionsNotGranted -> {
                Log.w(TAG, "Permissões Health Connect não concedidas")
                Result.failure()
            }
            is SyncResult.Error -> {
                Log.e(TAG, "Erro: ${result.message}")
                Result.retry()
            }
        }
    }

    companion object {
        const val WORK_NAME = "moodz_daily_sync"
        private const val TAG = "DailySyncWorker"
    }
}
