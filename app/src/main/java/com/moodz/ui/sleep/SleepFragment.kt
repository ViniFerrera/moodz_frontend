package com.moodz.ui.sleep

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.moodz.data.api.RetrofitClient
import com.moodz.data.local.TokenManager
import com.moodz.databinding.FragmentSleepBinding
import kotlinx.coroutines.launch

class SleepFragment : Fragment() {

    private var _binding: FragmentSleepBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSleepBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupChart()
        loadSleepData()
    }

    private fun setupChart() {
        binding.chartSleep.apply {
            description.isEnabled = false
            legend.isEnabled = false
            setDrawGridBackground(false)
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            xAxis.setDrawGridLines(false)
            axisLeft.setDrawGridLines(false)
            axisRight.isEnabled = false
            setNoDataText("Sem dados ainda — sincronize para ver")
            setNoDataTextColor(Color.parseColor("#6B766F"))
            animateY(600)
        }
    }

    private fun loadSleepData() {
        val token = TokenManager(requireContext()).getToken() ?: return
        lifecycleScope.launch {
            try {
                val weekly = RetrofitClient.create(token).getSummaryWeekly()
                val trends = RetrofitClient.create(token).getTrends()

                val avgSleepH = weekly.averages.avg_sleep_minutes?.let { it / 60 } ?: 0.0
                binding.tvAvgSleep.text = "%.1fh".format(avgSleepH)
                binding.tvAvgScore.text = weekly.averages.avg_sleep_score?.let { "%.0f".format(it) } ?: "--"
                binding.tvSleepTrend.text = trends.sleep_trend ?: "--"

                val entries = weekly.daily_sleep.mapIndexed { i, d ->
                    BarEntry(i.toFloat(), d.total_minutes / 60f)
                }
                val labels = weekly.daily_sleep.map { it.date.takeLast(5) }

                if (entries.isNotEmpty()) {
                    val dataSet = BarDataSet(entries, "Horas").apply {
                        color = Color.parseColor("#6C7BF0")
                        valueTextColor = Color.TRANSPARENT
                    }
                    binding.chartSleep.data = BarData(dataSet)
                    binding.chartSleep.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                    binding.chartSleep.invalidate()
                }
            } catch (_: Exception) {}
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
