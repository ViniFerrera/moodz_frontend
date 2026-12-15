package com.moodz.ui.activity

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.moodz.data.api.RetrofitClient
import com.moodz.data.local.TokenManager
import com.moodz.databinding.FragmentActivityBinding
import kotlinx.coroutines.launch

class ActivityFragment : Fragment() {

    private var _binding: FragmentActivityBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentActivityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupChart()
        setupRecyclerView()
        loadData()
    }

    private fun setupChart() {
        binding.chartSteps.apply {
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

    private fun setupRecyclerView() {
        binding.rvExercises.apply {
            layoutManager = LinearLayoutManager(requireContext())
            addItemDecoration(DividerItemDecoration(requireContext(), DividerItemDecoration.VERTICAL))
        }
    }

    private fun loadData() {
        val token = TokenManager(requireContext()).getToken() ?: return
        lifecycleScope.launch {
            try {
                val weekly = RetrofitClient.create(token).getSummaryWeekly()
                val avgs = weekly.averages

                binding.tvAvgSteps.text = avgs.avg_steps?.let { "%,.0f".format(it) } ?: "--"
                binding.tvAvgCalories.text = avgs.avg_calories_burned?.let { "%.0f kcal".format(it) } ?: "--"
                binding.tvAvgDistance.text = avgs.avg_distance_meters?.let { "%.1f km".format(it / 1000) } ?: "--"
                binding.tvExerciseSessions.text = "${avgs.total_exercise_sessions ?: 0} treinos"

                val entries = weekly.daily_steps.mapIndexed { i, d ->
                    BarEntry(i.toFloat(), d.steps.toFloat())
                }
                val labels = weekly.daily_steps.map { it.date.takeLast(5) }

                if (entries.isNotEmpty()) {
                    val dataSet = BarDataSet(entries, "Passos").apply {
                        color = Color.parseColor("#00A86B")
                        valueTextColor = Color.TRANSPARENT
                    }
                    binding.chartSteps.data = BarData(dataSet)
                    binding.chartSteps.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
                    binding.chartSteps.invalidate()
                }
            } catch (_: Exception) {}

            try {
                val exercises = RetrofitClient.create(token).getRecentExercises(10)
                binding.rvExercises.adapter = ExerciseAdapter(exercises)
                binding.tvExercisesHeader.visibility =
                    if (exercises.isEmpty()) View.GONE else View.VISIBLE
            } catch (_: Exception) {}
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
