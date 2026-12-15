package com.moodz.ui.health

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.moodz.data.api.RetrofitClient
import com.moodz.data.local.TokenManager
import com.moodz.databinding.FragmentHealthBinding
import kotlinx.coroutines.launch

class HealthFragment : Fragment() {

    private var _binding: FragmentHealthBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHealthBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupChart()
        loadHealthData()
    }

    private fun setupChart() {
        binding.chartHeartRate.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.setDrawGridLines(false)
            axisLeft.setDrawGridLines(false)
            axisRight.isEnabled = false
            setNoDataText("Sem dados ainda — sincronize para ver")
            setNoDataTextColor(Color.parseColor("#6B766F"))
            animateX(600)
        }
    }

    private fun loadHealthData() {
        val token = TokenManager(requireContext()).getToken() ?: return
        lifecycleScope.launch {
            try {
                val today = RetrofitClient.create(token).getSummaryToday()
                val trends = RetrofitClient.create(token).getTrends()
                val hrHistory = RetrofitClient.create(token).getHistory("heart_rate")

                binding.tvHeartRate.text = today.last_heart_rate?.let { "$it bpm" } ?: "-- bpm"
                binding.tvSpo2.text = today.last_spo2?.let { "%.1f%%".format(it) } ?: "--%"
                binding.tvStress.text = today.last_stress?.let { "$it" } ?: "--"
                binding.tvWeight.text = today.last_weight_kg?.let { "%.1f kg".format(it) } ?: "-- kg"
                trends.weight?.let {
                    binding.tvWeightTrend.text = it.direction
                }

                val entries = hrHistory.points.mapIndexed { i, p ->
                    Entry(i.toFloat(), p.value?.toFloat() ?: 0f)
                }
                val labels = hrHistory.points.map { it.timestamp.take(10).takeLast(5) }

                if (entries.isNotEmpty()) {
                    val dataSet = LineDataSet(entries, "FC").apply {
                        color = Color.parseColor("#FF5A7A")
                        setCircleColor(Color.parseColor("#FF5A7A"))
                        circleRadius = 3f
                        lineWidth = 2f
                        valueTextColor = Color.TRANSPARENT
                        mode = LineDataSet.Mode.CUBIC_BEZIER
                    }
                    binding.chartHeartRate.data = LineData(dataSet)
                    binding.chartHeartRate.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                    binding.chartHeartRate.invalidate()
                }
            } catch (_: Exception) {}
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
