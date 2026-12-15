package com.moodz.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import com.moodz.data.api.RetrofitClient
import com.moodz.data.local.TokenManager
import com.moodz.data.samsung.SamsungHealthManager
import com.moodz.databinding.FragmentHomeBinding
import com.moodz.domain.models.TodaySummary
import com.moodz.domain.sync.SyncManager
import com.moodz.domain.sync.SyncResult
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        updateSyncStatus()
        loadTodaySummary()

        binding.btnSync.setOnClickListener { triggerManualSync() }
    }

    override fun onResume() {
        super.onResume()
        updateSyncStatus()
    }

    private fun updateSyncStatus() {
        val syncManager = SyncManager(requireContext())
        val healthManager = SamsungHealthManager.getInstance(requireContext())

        binding.tvLastSync.text = "Último sync: ${syncManager.getLastSyncFormatted()}"

        val samsungStatus = when (healthManager.connectionState.value) {
            SamsungHealthManager.ConnectionState.READY -> "Samsung Health: conectado"
            SamsungHealthManager.ConnectionState.PERMISSIONS_NEEDED -> "Samsung Health: permissão necessária"
            SamsungHealthManager.ConnectionState.UNAVAILABLE -> "Samsung Health: não disponível"
        }
        binding.tvSamsungStatus.text = samsungStatus
    }

    private fun triggerManualSync() {
        binding.btnSync.isEnabled = false
        binding.syncProgress.visibility = View.VISIBLE

        lifecycleScope.launch {
            val result = SyncManager(requireContext()).sync()
            binding.btnSync.isEnabled = true
            binding.syncProgress.visibility = View.GONE

            val message = when (result) {
                is SyncResult.Success -> {
                    updateSyncStatus()
                    loadTodaySummary()
                    "Sincronizado com sucesso!"
                }
                is SyncResult.NotAuthorized -> "Faça login novamente"
                is SyncResult.SamsungHealthUnavailable -> "Samsung Health não disponível neste dispositivo"
                is SyncResult.PermissionsNotGranted -> "Conceda permissão ao Samsung Health (aba Perfil)"
                is SyncResult.Error -> "Erro: ${result.message}"
            }
            Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun loadTodaySummary() {
        val token = TokenManager(requireContext()).getToken() ?: return
        lifecycleScope.launch {
            try {
                val summary = RetrofitClient.create(token).getSummaryToday()
                updateUI(summary)
            } catch (_: Exception) {}
        }
    }

    private fun updateUI(summary: TodaySummary) {
        binding.tvSteps.text = summary.steps?.let { "%,d".format(it) } ?: "--"
        binding.tvCalories.text = summary.calories_burned?.let { "%.0f kcal".format(it) } ?: "-- kcal"
        binding.tvSleep.text = summary.sleep_total_minutes?.let {
            "${it / 60}h ${it % 60}m"
        } ?: "--"
        binding.tvHeartRate.text = summary.last_heart_rate?.let { "$it bpm" } ?: "-- bpm"
        binding.tvWeight.text = summary.last_weight_kg?.let { "%.1f kg".format(it) } ?: "-- kg"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
