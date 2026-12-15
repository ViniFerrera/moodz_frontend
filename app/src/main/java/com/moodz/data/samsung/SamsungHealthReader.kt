package com.moodz.data.samsung

import android.util.Log
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.helper.aggregate
import com.samsung.android.sdk.health.data.helper.read
import com.samsung.android.sdk.health.data.request.*
import com.moodz.domain.models.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SamsungHealthReader(private val store: HealthDataStore) {

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val isoFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    private val zone = ZoneId.systemDefault()

    suspend fun readAll(sinceMs: Long): SyncRequest {
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(sinceMs), zone)
        val end = LocalDateTime.now(zone)

        return SyncRequest(
            last_sync = isoFormat.format(start),
            activity = readActivity(start, end),
            exercise_sessions = readExercises(start, end),
            sleep = readSleep(start, end),
            health_metrics = readHealthMetrics(start, end),
            body_composition = readBodyComposition(start, end)
        )
    }

    private suspend fun readActivity(start: LocalDateTime, end: LocalDateTime): List<ActivityItem> {
        val filter = LocalTimeFilter.of(start, end)
        val group = LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1)

        val stepsMap = mutableMapOf<String, Long>()
        val caloriesMap = mutableMapOf<String, Float>()
        val distanceMap = mutableMapOf<String, Float>()
        val activeTimeMap = mutableMapOf<String, Long>()

        safeRead("passos") {
            store.aggregate(DataTypes.STEPS.TOTAL) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    stepsMap[dateFormat.format(d.startLocalDateTime)] = (d.value as? Long) ?: 0L
                }
        }

        safeRead("calorias") {
            store.aggregate(DataTypes.ACTIVITY_SUMMARY.TOTAL_CALORIES_BURNED) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    caloriesMap[dateFormat.format(d.startLocalDateTime)] = (d.value as? Float) ?: 0f
                }
        }

        safeRead("distância") {
            store.aggregate(DataTypes.ACTIVITY_SUMMARY.TOTAL_DISTANCE) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    distanceMap[dateFormat.format(d.startLocalDateTime)] = (d.value as? Float) ?: 0f
                }
        }

        safeRead("tempo ativo") {
            store.aggregate(DataTypes.ACTIVITY_SUMMARY.TOTAL_ACTIVE_TIME) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    (d.value as? Duration)?.let {
                        activeTimeMap[dateFormat.format(d.startLocalDateTime)] = it.toMinutes()
                    }
                }
        }

        val dates = (stepsMap.keys + caloriesMap.keys + distanceMap.keys).distinct()
        return dates.map { date ->
            ActivityItem(
                date = date,
                steps = stepsMap[date]?.toInt(),
                calories_burned = caloriesMap[date]?.toDouble(),
                distance_meters = distanceMap[date]?.toDouble(),
                active_time_minutes = activeTimeMap[date]?.toInt()
            )
        }
    }

    private suspend fun readExercises(start: LocalDateTime, end: LocalDateTime): List<ExerciseItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeReadList("exercícios") {
            store.read(DataTypes.EXERCISE) { setLocalTimeFilter(filter) }
                .dataList.flatMap { point ->
                    (point.getValue(DataTypes.EXERCISE.SESSIONS) ?: emptyList()).map { session ->
                        ExerciseItem(
                            started_at = session.startTime?.toLocalIso(),
                            ended_at = session.endTime?.toLocalIso(),
                            type = mapExerciseType(session.exerciseType),
                            duration_minutes = session.duration?.toMinutes()?.toInt(),
                            calories = session.calories.toDouble().takeIf { it > 0 },
                            avg_heart_rate = session.meanHeartRate?.toInt(),
                            max_heart_rate = session.maxHeartRate?.toInt()
                        )
                    }
                }
        }
    }

    private suspend fun readSleep(start: LocalDateTime, end: LocalDateTime): List<SleepItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeReadList("sono") {
            store.read(DataTypes.SLEEP) { setLocalTimeFilter(filter) }
                .dataList.mapNotNull { point ->
                    val sessions = point.getValue(DataTypes.SLEEP.SESSIONS) ?: return@mapNotNull null
                    val score = point.getValue(DataTypes.SLEEP.SLEEP_SCORE)
                    val session = sessions.firstOrNull() ?: return@mapNotNull null

                    fun stageMinutes(type: DataType.SleepType.StageType) =
                        (session.stages ?: emptyList())
                            .filter { it.stage == type }
                            .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()

                    SleepItem(
                        date = dateFormat.format(LocalDateTime.ofInstant(session.startTime, zone)),
                        total_minutes = session.duration?.toMinutes()?.toInt(),
                        deep_minutes = stageMinutes(DataType.SleepType.StageType.DEEP).takeIf { it > 0 },
                        rem_minutes = stageMinutes(DataType.SleepType.StageType.REM).takeIf { it > 0 },
                        light_minutes = stageMinutes(DataType.SleepType.StageType.LIGHT).takeIf { it > 0 },
                        awake_minutes = stageMinutes(DataType.SleepType.StageType.AWAKE).takeIf { it > 0 },
                        sleep_score = score
                    )
                }
        }
    }

    private suspend fun readHealthMetrics(start: LocalDateTime, end: LocalDateTime): List<HealthMetricItem> {
        val filter = LocalTimeFilter.of(start, end)
        val items = mutableListOf<HealthMetricItem>()

        safeRead("frequência cardíaca") {
            store.read(DataTypes.HEART_RATE) { setLocalTimeFilter(filter) }
                .dataList.forEach { point ->
                    items.add(HealthMetricItem(
                        measured_at = point.startTime.toLocalIso(),
                        heart_rate = point.getValue(DataTypes.HEART_RATE.HEART_RATE)?.toInt(),
                        spo2 = null, stress_level = null,
                        systolic_bp = null, diastolic_bp = null
                    ))
                }
        }

        safeRead("SpO2") {
            store.read(DataTypes.BLOOD_OXYGEN) { setLocalTimeFilter(filter) }
                .dataList.forEach { point ->
                    items.add(HealthMetricItem(
                        measured_at = point.startTime.toLocalIso(),
                        heart_rate = null,
                        spo2 = point.getValue(DataTypes.BLOOD_OXYGEN.OXYGEN_SATURATION)?.toDouble(),
                        stress_level = null,
                        systolic_bp = null, diastolic_bp = null
                    ))
                }
        }

        return items
    }

    private suspend fun readBodyComposition(start: LocalDateTime, end: LocalDateTime): List<BodyCompositionItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeReadList("composição corporal") {
            store.read(DataTypes.BODY_COMPOSITION) { setLocalTimeFilter(filter) }
                .dataList.map { point ->
                    BodyCompositionItem(
                        measured_at = point.startTime.toLocalIso(),
                        weight_kg = point.getValue(DataTypes.BODY_COMPOSITION.WEIGHT)?.toDouble(),
                        bmi = point.getValue(DataTypes.BODY_COMPOSITION.BODY_MASS_INDEX)?.toDouble(),
                        body_fat_pct = point.getValue(DataTypes.BODY_COMPOSITION.BODY_FAT)?.toDouble(),
                        muscle_mass_kg = point.getValue(DataTypes.BODY_COMPOSITION.SKELETAL_MUSCLE_MASS)?.toDouble()
                    )
                }
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun Instant.toLocalIso() = isoFormat.format(LocalDateTime.ofInstant(this, zone))

    private fun mapExerciseType(type: DataType.ExerciseType.PredefinedExerciseType?): String = when (type) {
        DataType.ExerciseType.PredefinedExerciseType.WALKING -> "caminhada"
        DataType.ExerciseType.PredefinedExerciseType.RUNNING,
        DataType.ExerciseType.PredefinedExerciseType.TRACK_RUNNING -> "corrida"
        DataType.ExerciseType.PredefinedExerciseType.BIKING,
        DataType.ExerciseType.PredefinedExerciseType.MOUNTAIN_BIKING -> "ciclismo"
        DataType.ExerciseType.PredefinedExerciseType.POOL_SWIMMING -> "natação"
        DataType.ExerciseType.PredefinedExerciseType.YOGA -> "yoga"
        DataType.ExerciseType.PredefinedExerciseType.PILATES -> "pilates"
        DataType.ExerciseType.PredefinedExerciseType.HIKING -> "trilha"
        DataType.ExerciseType.PredefinedExerciseType.STAIR_CLIMBING -> "escada"
        else -> type?.name?.lowercase()?.replace('_', ' ') ?: "outro"
    }

    private suspend fun safeRead(label: String, block: suspend () -> Unit) {
        try { block() } catch (e: Exception) { Log.w(TAG, "Erro lendo $label: ${e.message}") }
    }

    private suspend fun <T> safeReadList(label: String, block: suspend () -> List<T>): List<T> {
        return try { block() } catch (e: Exception) {
            Log.w(TAG, "Erro lendo $label: ${e.message}")
            emptyList()
        }
    }

    companion object {
        private const val TAG = "SamsungHealthReader"
    }
}
