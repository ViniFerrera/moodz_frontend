package com.moodz.ui.activity

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.moodz.R
import com.moodz.domain.models.ExerciseSessionResponse

class ExerciseAdapter(private val items: List<ExerciseSessionResponse>) :
    RecyclerView.Adapter<ExerciseAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvType: TextView = view.findViewById(R.id.tvExerciseType)
        val tvDuration: TextView = view.findViewById(R.id.tvExerciseDuration)
        val tvCalories: TextView = view.findViewById(R.id.tvExerciseCalories)
        val tvHr: TextView = view.findViewById(R.id.tvExerciseHr)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_exercise, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvType.text = item.type?.replaceFirstChar { it.uppercase() } ?: "Treino"
        holder.tvDuration.text = item.duration_minutes?.let { "${it}min" } ?: "--"
        holder.tvCalories.text = item.calories?.let { "%.0f kcal".format(it) } ?: "--"
        holder.tvHr.text = item.avg_heart_rate?.let { "$it bpm" } ?: "--"
    }

    override fun getItemCount() = items.size
}
