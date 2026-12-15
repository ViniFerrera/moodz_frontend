package com.moodz.domain.models

data class TodaySummary(
    val date: String,
    val steps: Int?,
    val calories_burned: Double?,
    val distance_meters: Double?,
    val active_time_minutes: Int?,
    val last_heart_rate: Int?,
    val last_spo2: Double?,
    val last_stress: Int?,
    val sleep_total_minutes: Int?,
    val sleep_score: Int?,
    val last_weight_kg: Double?
)

data class WeeklyAverages(
    val avg_steps: Double?,
    val avg_calories_burned: Double?,
    val avg_distance_meters: Double?,
    val avg_sleep_minutes: Double?,
    val avg_sleep_score: Double?,
    val avg_heart_rate: Double?,
    val total_exercise_sessions: Int?,
    val total_exercise_minutes: Int?
)

data class DailySteps(val date: String, val steps: Int)
data class DailySleep(val date: String, val total_minutes: Int)

data class WeeklySummary(
    val period_days: Int,
    val averages: WeeklyAverages,
    val daily_steps: List<DailySteps>,
    val daily_sleep: List<DailySleep>
)

data class WeightTrend(
    val direction: String,
    val change_kg: Double?,
    val latest_weight_kg: Double?
)

data class TrendsResponse(
    val weight: WeightTrend?,
    val sleep_avg_last_7: Double?,
    val sleep_avg_prev_7: Double?,
    val sleep_trend: String?,
    val steps_avg_last_7: Double?,
    val steps_avg_prev_7: Double?,
    val steps_trend: String?
)

data class HistoryPoint(val timestamp: String, val value: Double?)
data class HistoryResponse(val metric: String, val points: List<HistoryPoint>)

// Sync models (usado na Fase 3 — Samsung Health)
data class ActivityItem(
    val date: String,
    val steps: Int?,
    val calories_burned: Double?,
    val distance_meters: Double?,
    val active_time_minutes: Int?
)

data class ExerciseItem(
    val started_at: String?,
    val ended_at: String?,
    val type: String?,
    val duration_minutes: Int?,
    val calories: Double?,
    val avg_heart_rate: Int?,
    val max_heart_rate: Int?
)

data class SleepItem(
    val date: String,
    val total_minutes: Int?,
    val deep_minutes: Int?,
    val rem_minutes: Int?,
    val light_minutes: Int?,
    val awake_minutes: Int?,
    val sleep_score: Int?
)

data class HealthMetricItem(
    val measured_at: String,
    val heart_rate: Int?,
    val spo2: Double?,
    val stress_level: Int?,
    val systolic_bp: Int?,
    val diastolic_bp: Int?
)

data class BodyCompositionItem(
    val measured_at: String,
    val weight_kg: Double?,
    val bmi: Double?,
    val body_fat_pct: Double?,
    val muscle_mass_kg: Double?
)

data class SyncRequest(
    val last_sync: String?,
    val activity: List<ActivityItem> = emptyList(),
    val exercise_sessions: List<ExerciseItem> = emptyList(),
    val sleep: List<SleepItem> = emptyList(),
    val health_metrics: List<HealthMetricItem> = emptyList(),
    val body_composition: List<BodyCompositionItem> = emptyList()
)

data class SyncResponse(val synced: Map<String, Int>, val message: String)

data class ExerciseSessionResponse(
    val id: Int,
    val started_at: String?,
    val ended_at: String?,
    val type: String?,
    val duration_minutes: Int?,
    val calories: Double?,
    val avg_heart_rate: Int?,
    val max_heart_rate: Int?
)
