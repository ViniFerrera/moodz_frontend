package com.moodz.data.health

import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.*
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.moodz.domain.models.*
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HealthConnectReader(private val client: HealthConnectClient) {

    private val dateFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val isoFormat = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    private val zone = ZoneId.systemDefault()

    suspend fun readAll(sinceMs: Long): SyncRequest {
        val start = Instant.ofEpochMilli(sinceMs)
        val end = Instant.now()
        val range = TimeRangeFilter.between(start, end)

        return SyncRequest(
            last_sync = isoFormat.format(LocalDateTime.ofInstant(start, zone)),
            activity = readActivity(range),
            exercise_sessions = readExercises(range),
            sleep = readSleep(range),
            health_metrics = readHealthMetrics(range),
            body_composition = readBodyComposition(range)
        )
    }

    // ── Atividade: passos, distância, calorias agrupados por dia ──────────────

    private suspend fun readActivity(range: TimeRangeFilter): List<ActivityItem> {
        val stepsMap = mutableMapOf<String, Long>()
        val distanceMap = mutableMapOf<String, Double>()
        val caloriesMap = mutableMapOf<String, Double>()

        readSafe("passos") {
            client.readRecords(ReadRecordsRequest(StepsRecord::class, range)).records.forEach { r ->
                val d = dateFormat.format(LocalDateTime.ofInstant(r.startTime, zone))
                stepsMap[d] = (stepsMap[d] ?: 0L) + r.count
            }
        }

        readSafe("distância") {
            client.readRecords(ReadRecordsRequest(DistanceRecord::class, range)).records.forEach { r ->
                val d = dateFormat.format(LocalDateTime.ofInstant(r.startTime, zone))
                distanceMap[d] = (distanceMap[d] ?: 0.0) + r.distance.inMeters
            }
        }

        readSafe("calorias") {
            client.readRecords(ReadRecordsRequest(TotalCaloriesBurnedRecord::class, range)).records.forEach { r ->
                val d = dateFormat.format(LocalDateTime.ofInstant(r.startTime, zone))
                caloriesMap[d] = (caloriesMap[d] ?: 0.0) + r.energy.inKilocalories
            }
        }

        val dates = (stepsMap.keys + distanceMap.keys + caloriesMap.keys).distinct()
        return dates.map { date ->
            ActivityItem(
                date = date,
                steps = stepsMap[date]?.toInt(),
                calories_burned = caloriesMap[date],
                distance_meters = distanceMap[date],
                active_time_minutes = null
            )
        }
    }

    // ── Exercícios ────────────────────────────────────────────────────────────

    private suspend fun readExercises(range: TimeRangeFilter): List<ExerciseItem> {
        return readSafeList("exercícios") {
            client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, range)).records.map { r ->
                ExerciseItem(
                    started_at = isoFormat.format(LocalDateTime.ofInstant(r.startTime, zone)),
                    ended_at = isoFormat.format(LocalDateTime.ofInstant(r.endTime, zone)),
                    type = mapExerciseType(r.exerciseType),
                    duration_minutes = Duration.between(r.startTime, r.endTime).toMinutes().toInt(),
                    calories = null,
                    avg_heart_rate = null,
                    max_heart_rate = null
                )
            }
        }
    }

    // ── Sono com fases ────────────────────────────────────────────────────────

    private suspend fun readSleep(range: TimeRangeFilter): List<SleepItem> {
        return readSafeList("sono") {
            client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.map { r ->
                fun stageMin(type: Int): Int =
                    r.stages.filter { it.stage == type }
                        .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()

                SleepItem(
                    date = dateFormat.format(LocalDateTime.ofInstant(r.startTime, zone)),
                    total_minutes = Duration.between(r.startTime, r.endTime).toMinutes().toInt(),
                    deep_minutes = stageMin(SleepSessionRecord.STAGE_TYPE_DEEP).takeIf { it > 0 },
                    rem_minutes = stageMin(SleepSessionRecord.STAGE_TYPE_REM).takeIf { it > 0 },
                    light_minutes = stageMin(SleepSessionRecord.STAGE_TYPE_LIGHT).takeIf { it > 0 },
                    awake_minutes = stageMin(SleepSessionRecord.STAGE_TYPE_AWAKE).takeIf { it > 0 },
                    sleep_score = null
                )
            }
        }
    }

    // ── Métricas de saúde: FC e SpO2 ──────────────────────────────────────────

    private suspend fun readHealthMetrics(range: TimeRangeFilter): List<HealthMetricItem> {
        val items = mutableListOf<HealthMetricItem>()

        readSafe("FC") {
            // Downsample: 1 leitura a cada 15 min para não enviar milhares de pontos
            val seenBuckets = mutableSetOf<Long>()
            val bucketMs = 15 * 60 * 1000L
            client.readRecords(ReadRecordsRequest(HeartRateRecord::class, range)).records.forEach { r ->
                r.samples.forEach { s ->
                    val bucket = s.time.toEpochMilli() / bucketMs
                    if (seenBuckets.add(bucket)) {
                        items.add(HealthMetricItem(
                            measured_at = isoFormat.format(LocalDateTime.ofInstant(s.time, zone)),
                            heart_rate = s.beatsPerMinute.toInt(),
                            spo2 = null, stress_level = null,
                            systolic_bp = null, diastolic_bp = null
                        ))
                    }
                }
            }
        }

        readSafe("SpO2") {
            client.readRecords(ReadRecordsRequest(OxygenSaturationRecord::class, range)).records.forEach { r ->
                items.add(HealthMetricItem(
                    measured_at = isoFormat.format(LocalDateTime.ofInstant(r.time, zone)),
                    heart_rate = null,
                    spo2 = r.percentage.value,
                    stress_level = null,
                    systolic_bp = null, diastolic_bp = null
                ))
            }
        }

        return items
    }

    // ── Composição corporal: peso e % gordura ─────────────────────────────────

    private suspend fun readBodyComposition(range: TimeRangeFilter): List<BodyCompositionItem> {
        val weightByTime = mutableMapOf<String, BodyCompositionItem>()

        readSafe("peso") {
            client.readRecords(ReadRecordsRequest(WeightRecord::class, range)).records.forEach { r ->
                val ts = isoFormat.format(LocalDateTime.ofInstant(r.time, zone))
                weightByTime[ts] = BodyCompositionItem(
                    measured_at = ts,
                    weight_kg = r.weight.inKilograms,
                    bmi = null, body_fat_pct = null, muscle_mass_kg = null
                )
            }
        }

        readSafe("gordura corporal") {
            client.readRecords(ReadRecordsRequest(BodyFatRecord::class, range)).records.forEach { r ->
                val ts = isoFormat.format(LocalDateTime.ofInstant(r.time, zone))
                val existing = weightByTime[ts]
                weightByTime[ts] = (existing ?: BodyCompositionItem(
                    measured_at = ts, weight_kg = null, bmi = null,
                    body_fat_pct = null, muscle_mass_kg = null
                )).copy(body_fat_pct = r.percentage.value)
            }
        }

        return weightByTime.values.toList()
    }

    // ── Utilitários ───────────────────────────────────────────────────────────

    private fun mapExerciseType(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "caminhada"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING,
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "corrida"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING,
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "ciclismo"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL,
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "natação"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "pilates"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "trilha"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "musculação"
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING,
        ExerciseSessionRecord.EXERCISE_TYPE_STAIR_CLIMBING_MACHINE -> "escada"
        else -> "outro"
    }

    private suspend fun readSafe(label: String, block: suspend () -> Unit) {
        try { block() } catch (e: Exception) { Log.w(TAG, "Erro $label: ${e.message}") }
    }

    private suspend fun <T> readSafeList(label: String, block: suspend () -> List<T>): List<T> =
        try { block() } catch (e: Exception) { Log.w(TAG, "Erro $label: ${e.message}"); emptyList() }

    companion object {
        private const val TAG = "HealthConnectReader"
    }
}
