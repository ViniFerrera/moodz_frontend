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
import com.moodz.data.health.HealthConnectManager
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
        val healthManager = HealthConnectManager.getInstance(requireContext())

        binding.tvLastSync.text = "Último sync: ${syncManager.getLastSyncFormatted()}"

        val status = when (healthManager.availability()) {
            HealthConnectManager.Availability.INSTALLED -> "Health Connect: pronto"
            HealthConnectManager.Availability.UPDATE_REQUIRED -> "Health Connect: instalação necessária"
            HealthConnectManager.Availability.NOT_SUPPORTED -> "Health Connect: não disponível"
        }
        binding.tvSamsungStatus.text = status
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
                is SyncResult.HealthConnectUnavailable -> "Instale o Health Connect (aba Perfil)"
                is SyncResult.PermissionsNotGranted -> "Conceda permissão ao Health Connect (aba Perfil)"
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
        val steps = summary.steps ?: 0
        binding.tvSteps.text = summary.steps?.let { "%,d".format(it) } ?: "--"
        binding.ringSteps.setProgress(steps / 10000f)

        binding.tvDistance.text = summary.distance_meters
            ?.let { "%.1f km percorridos".format(it / 1000) } ?: "-- km percorridos"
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
