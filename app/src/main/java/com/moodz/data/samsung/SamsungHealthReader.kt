package com.moodz.data.samsung

import android.util.Log
import com.moodz.domain.models.*
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lê dados do Samsung Health via SDK.
 * Requer que o SamsungHealthManager esteja conectado.
 */
class SamsungHealthReader(private val store: Any) {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault())

    suspend fun readAll(sinceMs: Long): SyncRequest {
        val endMs = System.currentTimeMillis()
        return SyncRequest(
            last_sync = isoFormat.format(Date(sinceMs)),
            activity = readActivity(sinceMs, endMs),
            exercise_sessions = readExercises(sinceMs, endMs),
            sleep = readSleep(sinceMs, endMs),
            health_metrics = readHealthMetrics(sinceMs, endMs),
            body_composition = readBodyComposition(sinceMs, endMs)
        )
    }

    private suspend fun readActivity(startMs: Long, endMs: Long): List<ActivityItem> =
        readHealthData(
            dataType = "com.samsung.shealth.step_daily_trend",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            ActivityItem(
                date = dateFormat.format(Date(getLongField(data, "start_time"))),
                steps = getIntField(data, "count"),
                calories_burned = getFloatField(data, "calorie")?.toDouble(),
                distance_meters = getFloatField(data, "distance")?.toDouble(),
                active_time_minutes = getLongField(data, "active_time")?.let { (it / 60000).toInt() }
            )
        }

    private suspend fun readExercises(startMs: Long, endMs: Long): List<ExerciseItem> =
        readHealthData(
            dataType = "com.samsung.shealth.exercise",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val start = getLongField(data, "start_time")
            val end = getLongField(data, "end_time")
            val durationMs = if (start != null && end != null) end - start else null
            ExerciseItem(
                started_at = start?.let { isoFormat.format(Date(it)) },
                ended_at = end?.let { isoFormat.format(Date(it)) },
                type = mapExerciseType(getIntField(data, "exercise_type") ?: 0),
                duration_minutes = durationMs?.let { (it / 60000).toInt() },
                calories = getFloatField(data, "calorie")?.toDouble(),
                avg_heart_rate = getIntField(data, "mean_heart_rate"),
                max_heart_rate = getIntField(data, "max_heart_rate")
            )
        }

    private suspend fun readSleep(startMs: Long, endMs: Long): List<SleepItem> =
        readHealthData(
            dataType = "com.samsung.shealth.sleep",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val start = getLongField(data, "start_time") ?: return@readHealthData null
            val end = getLongField(data, "end_time") ?: return@readHealthData null
            val totalMs = end - start
            SleepItem(
                date = dateFormat.format(Date(start)),
                total_minutes = (totalMs / 60000).toInt(),
                deep_minutes = getIntField(data, "deep_sleep_duration"),
                rem_minutes = getIntField(data, "rem_sleep_duration"),
                light_minutes = getIntField(data, "light_sleep_duration"),
                awake_minutes = getIntField(data, "awake_duration"),
                sleep_score = getIntField(data, "sleep_score")
            )
        }

    private suspend fun readHealthMetrics(startMs: Long, endMs: Long): List<HealthMetricItem> {
        val heartRates = readHealthData(
            dataType = "com.samsung.shealth.heart_rate",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val t = getLongField(data, "start_time") ?: return@readHealthData null
            HealthMetricItem(
                measured_at = isoFormat.format(Date(t)),
                heart_rate = getIntField(data, "heart_rate"),
                spo2 = null,
                stress_level = null,
                systolic_bp = null,
                diastolic_bp = null
            )
        }

        val spo2List = readHealthData(
            dataType = "com.samsung.shealth.oxygen_saturation",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val t = getLongField(data, "start_time") ?: return@readHealthData null
            HealthMetricItem(
                measured_at = isoFormat.format(Date(t)),
                heart_rate = null,
                spo2 = getFloatField(data, "spo2")?.toDouble(),
                stress_level = null,
                systolic_bp = null,
                diastolic_bp = null
            )
        }

        val stressList = readHealthData(
            dataType = "com.samsung.shealth.stress",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val t = getLongField(data, "start_time") ?: return@readHealthData null
            HealthMetricItem(
                measured_at = isoFormat.format(Date(t)),
                heart_rate = null,
                spo2 = null,
                stress_level = getIntField(data, "score"),
                systolic_bp = null,
                diastolic_bp = null
            )
        }

        return heartRates + spo2List + stressList
    }

    private suspend fun readBodyComposition(startMs: Long, endMs: Long): List<BodyCompositionItem> =
        readHealthData(
            dataType = "com.samsung.shealth.weight",
            startField = "start_time",
            endField = "end_time",
            startMs = startMs,
            endMs = endMs
        ) { data ->
            val t = getLongField(data, "start_time") ?: return@readHealthData null
            BodyCompositionItem(
                measured_at = isoFormat.format(Date(t)),
                weight_kg = getFloatField(data, "weight")?.toDouble(),
                bmi = getFloatField(data, "bmi")?.toDouble(),
                body_fat_pct = getFloatField(data, "body_fat")?.toDouble(),
                muscle_mass_kg = getFloatField(data, "skeletal_muscle_mass")?.toDouble()
            )
        }

    // ── Utilitários de reflexão ────────────────────────────────────────────────

    private suspend fun <T> readHealthData(
        dataType: String,
        startField: String,
        endField: String,
        startMs: Long,
        endMs: Long,
        transform: (Any) -> T?
    ): List<T> = suspendCancellableCoroutine { cont ->
        try {
            val resolverClass = Class.forName("com.samsung.android.sdk.healthdata.HealthDataResolver")
            val requestBuilderClass = Class.forName("com.samsung.android.sdk.healthdata.HealthDataResolver\$ReadRequest\$Builder")

            val builder = requestBuilderClass.getDeclaredConstructor().newInstance()
            requestBuilderClass.getMethod("setDataType", String::class.java).invoke(builder, dataType)
            requestBuilderClass.getMethod(
                "setLocalTimeRange", String::class.java, String::class.java, Long::class.java, Long::class.java
            ).invoke(builder, startField, endField, startMs, endMs)

            val request = requestBuilderClass.getMethod("build").invoke(builder)
            val resolver = resolverClass.getConstructor(
                Class.forName("com.samsung.android.sdk.healthdata.HealthDataStore"),
                Class.forName("android.os.Handler").also { /* nullable */ }::class.java
            ).newInstance(store, null)

            val resultListenerClass = Class.forName("com.samsung.android.sdk.healthdata.HealthResultHolder\$ResultListener")

            val listenerProxy = java.lang.reflect.Proxy.newProxyInstance(
                resultListenerClass.classLoader,
                arrayOf(resultListenerClass)
            ) { _, _, args ->
                val result = args?.get(0) ?: return@newProxyInstance null
                try {
                    val items = mutableListOf<T>()
                    val iteratorMethod = result.javaClass.getMethod("iterator")
                    val iter = iteratorMethod.invoke(result) as Iterator<*>
                    while (iter.hasNext()) {
                        val row = iter.next() ?: continue
                        transform(row)?.let { items.add(it) }
                    }
                    result.javaClass.getMethod("close").invoke(result)
                    if (cont.isActive) cont.resume(items)
                } catch (e: Exception) {
                    Log.e(TAG, "Erro ao processar dados $dataType: ${e.message}")
                    if (cont.isActive) cont.resume(emptyList())
                }
                null
            }

            val readResult = resolverClass.getMethod("read", request.javaClass).invoke(resolver, request)
            readResult.javaClass.getMethod("setResultListener", resultListenerClass)
                .invoke(readResult, listenerProxy)

        } catch (e: ClassNotFoundException) {
            if (cont.isActive) cont.resume(emptyList())
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao ler $dataType: ${e.message}")
            if (cont.isActive) cont.resume(emptyList())
        }
    }

    private fun getLongField(data: Any, field: String): Long? = try {
        data.javaClass.getMethod("getLong", String::class.java).invoke(data, field) as? Long
    } catch (_: Exception) { null }

    private fun getIntField(data: Any, field: String): Int? = try {
        data.javaClass.getMethod("getInt", String::class.java).invoke(data, field) as? Int
    } catch (_: Exception) { null }

    private fun getFloatField(data: Any, field: String): Float? = try {
        data.javaClass.getMethod("getFloat", String::class.java).invoke(data, field) as? Float
    } catch (_: Exception) { null }

    private fun mapExerciseType(type: Int): String = when (type) {
        1001 -> "caminhada"
        1002 -> "corrida"
        1003 -> "ciclismo"
        10007 -> "natação"
        10003 -> "musculação"
        11007 -> "yoga"
        11019 -> "pilates"
        else -> "outro"
    }

    companion object {
        private const val TAG = "SamsungHealthReader"
    }
}
