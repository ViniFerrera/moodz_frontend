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
import com.moodz.databinding.FragmentHomeBinding
import com.moodz.domain.models.TodaySummary
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadTodaySummary()
        binding.btnSync.setOnClickListener {
            Snackbar.make(binding.root, "Samsung Health em breve (Fase 3)", Snackbar.LENGTH_SHORT).show()
        }
    }

    private fun loadTodaySummary() {
        val token = TokenManager(requireContext()).getToken() ?: return
        lifecycleScope.launch {
            try {
                val summary = RetrofitClient.create(token).getSummaryToday()
                updateUI(summary)
            } catch (e: Exception) {
                Snackbar.make(binding.root, "Erro ao carregar dados", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun updateUI(summary: TodaySummary) {
        binding.tvSteps.text = summary.steps?.toString() ?: "--"
        binding.tvCalories.text = summary.calories_burned?.let { "%.0f kcal".format(it) } ?: "-- kcal"
        binding.tvSleep.text = summary.sleep_total_minutes?.let { "${it / 60}h ${it % 60}m" } ?: "--"
        binding.tvHeartRate.text = summary.last_heart_rate?.let { "$it bpm" } ?: "-- bpm"
        binding.tvWeight.text = summary.last_weight_kg?.let { "%.1f kg".format(it) } ?: "-- kg"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
