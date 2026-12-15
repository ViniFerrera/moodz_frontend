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
        val syncManager = SyncManager(applicationContext)

        return when (val result = syncManager.sync()) {
            is SyncResult.Success -> {
                Log.d(TAG, "Sync automático concluído: ${result.response.synced}")
                Result.success()
            }
            is SyncResult.NotAuthorized -> {
                Log.w(TAG, "Usuário não autenticado, pulando sync")
                Result.failure()
            }
            is SyncResult.SamsungHealthUnavailable -> {
                Log.w(TAG, "Samsung Health SDK não disponível")
                Result.failure()
            }
            is SyncResult.SamsungHealthNotConnected -> {
                Log.w(TAG, "Samsung Health não conectado, tentando novamente em breve")
                Result.retry()
            }
            is SyncResult.Error -> {
                Log.e(TAG, "Erro no sync: ${result.message}")
                Result.retry()
            }
        }
    }

    companion object {
        const val WORK_NAME = "moodz_daily_sync"
        private const val TAG = "DailySyncWorker"
    }
}
