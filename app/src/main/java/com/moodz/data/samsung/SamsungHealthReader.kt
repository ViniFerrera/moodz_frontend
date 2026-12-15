package com.moodz.data.samsung

import android.util.Log
import com.samsung.android.sdk.health.data.HealthDataStore
import com.samsung.android.sdk.health.data.data.AggregateOperation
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

    // ── Atividade via agregação diária ────────────────────────────────────────
    // AggregatedData tem métodos internos no Kotlin metadata — acesso via reflexão

    private suspend fun readActivity(start: LocalDateTime, end: LocalDateTime): List<ActivityItem> {
        val filter = LocalTimeFilter.of(start, end)
        val group = LocalTimeGroup.of(LocalTimeGroupUnit.DAILY, 1)

        val stepsMap = mutableMapOf<String, Long>()
        val caloriesMap = mutableMapOf<String, Float>()
        val distanceMap = mutableMapOf<String, Float>()
        val activeTimeMap = mutableMapOf<String, Long>()

        safeAgg("passos") {
            val op: AggregateOperation<Long, AggregateRequest.LocalTimeBuilder<Long>> =
                DataType.StepsType.TOTAL
            store.aggregate(op) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    val t = d.reflectInstant("getStartTime") ?: return@forEach
                    val v = d.reflectValue<Long>("getValue") ?: return@forEach
                    stepsMap[dateFormat.format(LocalDateTime.ofInstant(t, zone))] = v
                }
        }

        safeAgg("calorias") {
            val op: AggregateOperation<Float, AggregateRequest.LocalTimeBuilder<Float>> =
                DataType.ActivitySummaryType.TOTAL_CALORIES_BURNED
            store.aggregate(op) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    val t = d.reflectInstant("getStartTime") ?: return@forEach
                    val v = d.reflectValue<Float>("getValue") ?: return@forEach
                    caloriesMap[dateFormat.format(LocalDateTime.ofInstant(t, zone))] = v
                }
        }

        safeAgg("distância") {
            val op: AggregateOperation<Float, AggregateRequest.LocalTimeBuilder<Float>> =
                DataType.ActivitySummaryType.TOTAL_DISTANCE
            store.aggregate(op) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    val t = d.reflectInstant("getStartTime") ?: return@forEach
                    val v = d.reflectValue<Float>("getValue") ?: return@forEach
                    distanceMap[dateFormat.format(LocalDateTime.ofInstant(t, zone))] = v
                }
        }

        safeAgg("tempo ativo") {
            val op: AggregateOperation<Duration, AggregateRequest.LocalTimeBuilder<Duration>> =
                DataType.ActivitySummaryType.TOTAL_ACTIVE_TIME
            store.aggregate(op) { setLocalTimeFilterWithGroup(filter, group) }
                .dataList.forEach { d ->
                    val t = d.reflectInstant("getStartTime") ?: return@forEach
                    val v = d.reflectValue<Duration>("getValue") ?: return@forEach
                    activeTimeMap[dateFormat.format(LocalDateTime.ofInstant(t, zone))] = v.toMinutes()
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

    // ── Exercícios ────────────────────────────────────────────────────────────

    private suspend fun readExercises(start: LocalDateTime, end: LocalDateTime): List<ExerciseItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeRead("exercícios") {
            store.read(DataTypes.EXERCISE) { setLocalTimeFilter(filter) }
                .dataList.flatMap { point ->
                    @Suppress("UNCHECKED_CAST")
                    val sessions = point.getValue(DataType.ExerciseType.SESSIONS)
                        as? List<com.samsung.android.sdk.health.data.data.entries.ExerciseSession>
                        ?: emptyList()
                    sessions.map { s ->
                        ExerciseItem(
                            started_at = s.startTime?.toIso(),
                            ended_at = s.endTime?.toIso(),
                            type = mapExerciseType(s.exerciseType),
                            duration_minutes = s.duration?.toMinutes()?.toInt(),
                            calories = s.calories.toDouble().takeIf { it > 0.0 },
                            avg_heart_rate = s.meanHeartRate?.toInt(),
                            max_heart_rate = s.maxHeartRate?.toInt()
                        )
                    }
                }
        }
    }

    // ── Sono ─────────────────────────────────────────────────────────────────

    private suspend fun readSleep(start: LocalDateTime, end: LocalDateTime): List<SleepItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeRead("sono") {
            store.read(DataTypes.SLEEP) { setLocalTimeFilter(filter) }
                .dataList.mapNotNull { point ->
                    @Suppress("UNCHECKED_CAST")
                    val sessions = point.getValue(DataType.SleepType.SESSIONS)
                        as? List<com.samsung.android.sdk.health.data.data.entries.SleepSession>
                        ?: return@mapNotNull null
                    val score = point.getValue(DataType.SleepType.SLEEP_SCORE) as? Int
                    val session = sessions.firstOrNull() ?: return@mapNotNull null

                    fun stageMin(type: DataType.SleepType.StageType): Int =
                        (session.stages ?: emptyList())
                            .filter { it.stage == type }
                            .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()

                    SleepItem(
                        date = session.startTime?.let {
                            dateFormat.format(LocalDateTime.ofInstant(it, zone))
                        } ?: return@mapNotNull null,
                        total_minutes = session.duration?.toMinutes()?.toInt(),
                        deep_minutes = stageMin(DataType.SleepType.StageType.DEEP).takeIf { it > 0 },
                        rem_minutes = stageMin(DataType.SleepType.StageType.REM).takeIf { it > 0 },
                        light_minutes = stageMin(DataType.SleepType.StageType.LIGHT).takeIf { it > 0 },
                        awake_minutes = stageMin(DataType.SleepType.StageType.AWAKE).takeIf { it > 0 },
                        sleep_score = score
                    )
                }
        }
    }

    // ── Métricas de saúde ─────────────────────────────────────────────────────

    private suspend fun readHealthMetrics(start: LocalDateTime, end: LocalDateTime): List<HealthMetricItem> {
        val filter = LocalTimeFilter.of(start, end)
        val items = mutableListOf<HealthMetricItem>()

        safeAgg("FC") {
            store.read(DataTypes.HEART_RATE) { setLocalTimeFilter(filter) }
                .dataList.forEach { point ->
                    val t = point.reflectInstant("getStartTime") ?: return@forEach
                    @Suppress("UNCHECKED_CAST")
                    val hr = point.getValue(DataType.HeartRateType.HEART_RATE) as? Float
                    items.add(HealthMetricItem(
                        measured_at = isoFormat.format(LocalDateTime.ofInstant(t, zone)),
                        heart_rate = hr?.toInt(), spo2 = null,
                        stress_level = null, systolic_bp = null, diastolic_bp = null
                    ))
                }
        }

        safeAgg("SpO2") {
            store.read(DataTypes.BLOOD_OXYGEN) { setLocalTimeFilter(filter) }
                .dataList.forEach { point ->
                    val t = point.reflectInstant("getStartTime") ?: return@forEach
                    @Suppress("UNCHECKED_CAST")
                    val spo2 = point.getValue(DataType.BloodOxygenType.OXYGEN_SATURATION) as? Float
                    items.add(HealthMetricItem(
                        measured_at = isoFormat.format(LocalDateTime.ofInstant(t, zone)),
                        heart_rate = null, spo2 = spo2?.toDouble(),
                        stress_level = null, systolic_bp = null, diastolic_bp = null
                    ))
                }
        }

        return items
    }

    // ── Composição corporal ───────────────────────────────────────────────────

    private suspend fun readBodyComposition(start: LocalDateTime, end: LocalDateTime): List<BodyCompositionItem> {
        val filter = LocalTimeFilter.of(start, end)
        return safeRead("composição") {
            store.read(DataTypes.BODY_COMPOSITION) { setLocalTimeFilter(filter) }
                .dataList.map { point ->
                    val t = point.reflectInstant("getStartTime")
                    @Suppress("UNCHECKED_CAST")
                    BodyCompositionItem(
                        measured_at = t?.let { isoFormat.format(LocalDateTime.ofInstant(it, zone)) }
                            ?: isoFormat.format(LocalDateTime.now(zone)),
                        weight_kg = (point.getValue(DataType.BodyCompositionType.WEIGHT) as? Float)?.toDouble(),
                        bmi = (point.getValue(DataType.BodyCompositionType.BODY_MASS_INDEX) as? Float)?.toDouble(),
                        body_fat_pct = (point.getValue(DataType.BodyCompositionType.BODY_FAT) as? Float)?.toDouble(),
                        muscle_mass_kg = (point.getValue(DataType.BodyCompositionType.SKELETAL_MUSCLE_MASS) as? Float)?.toDouble()
                    )
                }
        }
    }

    // ── Utilitários ───────────────────────────────────────────────────────────

    private fun Instant.toIso() = isoFormat.format(LocalDateTime.ofInstant(this, zone))

    private fun Any.reflectInstant(method: String): Instant? = try {
        javaClass.getMethod(method).invoke(this) as? Instant
    } catch (_: Exception) { null }

    @Suppress("UNCHECKED_CAST")
    private fun <T> Any.reflectValue(method: String): T? = try {
        javaClass.getMethod(method).invoke(this) as? T
    } catch (_: Exception) { null }

    private fun mapExerciseType(type: DataType.ExerciseType.PredefinedExerciseType?): String =
        when (type) {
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

    private suspend fun safeAgg(label: String, block: suspend () -> Unit) {
        try { block() } catch (e: Exception) { Log.w(TAG, "Erro $label: ${e.message}") }
    }

    private suspend fun <T> safeRead(label: String, block: suspend () -> List<T>): List<T> =
        try { block() } catch (e: Exception) { Log.w(TAG, "Erro $label: ${e.message}"); emptyList() }

    companion object {
        private const val TAG = "SamsungHealthReader"
    }
}
