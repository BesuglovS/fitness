package ru.besuglovs.fitness.data

import org.json.JSONArray
import org.json.JSONObject

internal fun encodeStringMap(map: Map<Long, String>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k.toString(), v) }
    return obj
}

internal fun decodeStringMap(obj: JSONObject?): Map<Long, String> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<Long, String>()
    for (key in obj.keys()) {
        out[key.toLong()] = obj.optString(key, "")
    }
    return out
}

internal fun encodeDoubleMap(map: Map<Long, Double>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k.toString(), v) }
    return obj
}

internal fun decodeDoubleMap(obj: JSONObject?): Map<Long, Double> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<Long, Double>()
    for (key in obj.keys()) {
        out[key.toLong()] = obj.optDouble(key, 0.0)
    }
    return out
}

internal fun encodeIntListMap(map: Map<Long, List<Int>>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) ->
        val arr = JSONArray()
        v.forEach { arr.put(it) }
        obj.put(k.toString(), arr)
    }
    return obj
}

internal fun decodeIntListMap(obj: JSONObject?): Map<Long, MutableList<Int>> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<Long, MutableList<Int>>()
    for (key in obj.keys()) {
        val arr = obj.optJSONArray(key) ?: continue
        out[key.toLong()] = mutableListOf<Int>().apply {
            for (i in 0 until arr.length()) add(arr.getInt(i))
        }
    }
    return out
}

internal fun encodeIntMap(map: Map<Long, Int>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) -> obj.put(k.toString(), v) }
    return obj
}

internal fun decodeIntMap(obj: JSONObject?): Map<Long, Int> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<Long, Int>()
    for (key in obj.keys()) {
        out[key.toLong()] = obj.optInt(key, 0)
    }
    return out
}

internal fun decodeLongArray(arr: JSONArray?): List<Long> {
    if (arr == null) return emptyList()
    return (0 until arr.length()).map { arr.getLong(it) }
}

internal fun encodeLongListMap(map: Map<Long, List<Long>>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) ->
        val arr = JSONArray()
        v.forEach { arr.put(it) }
        obj.put(k.toString(), arr)
    }
    return obj
}

internal fun decodeLongListMap(obj: JSONObject?): Map<Long, MutableList<Long>> {
    if (obj == null) return emptyMap()
    val out = mutableMapOf<Long, MutableList<Long>>()
    for (key in obj.keys()) {
        val arr = obj.optJSONArray(key) ?: continue
        out[key.toLong()] = mutableListOf<Long>().apply {
            for (i in 0 until arr.length()) add(arr.getLong(i))
        }
    }
    return out
}

private const val GUIDED_MODE = "guided"

internal fun encodeGuidedSession(state: GuidedSessionState): String {
    val root = JSONObject()
    root.put("mode", GUIDED_MODE)
    root.put("planName", state.planName)
    root.put("restLimitSeconds", state.restLimitSeconds)
    root.put("exerciseIndex", state.exerciseIndex)
    root.put("setIndex", state.setIndex)
    root.put("stepIndex", state.stepIndex)
    root.put("phase", state.phase)
    root.put("workElapsed", state.workElapsed)
    root.put("restElapsed", state.restElapsed)
    root.put("weightText", state.weightText)
    root.put("repsText", state.repsText)
    root.put("workStartedAt", state.workStartedAt)

    val exercises = JSONArray()
    state.exercises.forEach { ex ->
        val setsArray = JSONArray()
        ex.plannedSets.forEach { set ->
            setsArray.put(
                JSONObject()
                    .put("weightKg", set.weightKg)
                    .put("reps", set.reps)
            )
        }
        exercises.put(
            JSONObject()
                .put("exerciseId", ex.exerciseId)
                .put("name", ex.name)
                .put("muscleGroup", ex.muscleGroup)
                .put("sets", ex.sets)
                .put("reps", ex.reps)
                .put("weightKg", ex.weightKg)
                .put("groupIndex", ex.groupIndex)
                .put("setPlans", setsArray)
        )
    }
    root.put("exercises", exercises)

    val completed = JSONArray()
    state.completed.forEach { s ->
        completed.put(
            JSONObject()
                .put("exerciseId", s.exerciseId)
                .put("setNumber", s.setNumber)
                .put("weightKg", s.weightKg)
                .put("reps", s.reps)
                .put("durationSeconds", s.durationSeconds)
                .apply { s.restSeconds?.let { put("restSeconds", it) } }
                .apply { s.doneAt?.let { put("doneAt", it) } }
                .apply { s.startTime?.let { put("startTime", it) } }
                .apply { s.avgHeartRate?.let { put("avgHeartRate", it) } }
                .apply { s.maxHeartRate?.let { put("maxHeartRate", it) } }
        )
    }
    root.put("completed", completed)
    return root.toString()
}

internal fun decodeGuidedSession(json: String?): GuidedSessionState? {
    if (json.isNullOrBlank()) return null
    val root = try {
        JSONObject(json)
    } catch (_: Exception) {
        return null
    }
    if (root.optString("mode") != GUIDED_MODE) return null

    val exercisesJson = root.optJSONArray("exercises") ?: return null
    if (exercisesJson.length() == 0) return null
    val exercises = (0 until exercisesJson.length()).map { i ->
        val o = exercisesJson.getJSONObject(i)
        val setPlans = mutableListOf<GuidedSetPlan>()
        o.optJSONArray("setPlans")?.let { arr ->
            for (j in 0 until arr.length()) {
                val s = arr.optJSONObject(j) ?: continue
                setPlans.add(
                    GuidedSetPlan(
                        weightKg = s.optDouble("weightKg", 0.0),
                        reps = s.optInt("reps", 10).coerceAtLeast(1)
                    )
                )
            }
        }
        GuidedPlanExercise(
            exerciseId = o.getLong("exerciseId"),
            name = o.optString("name", "Упражнение"),
            muscleGroup = o.optString("muscleGroup", ""),
            sets = o.optInt("sets", 1).coerceAtLeast(1),
            reps = o.optInt("reps", 10).coerceAtLeast(1),
            weightKg = o.optDouble("weightKg", 0.0),
            groupIndex = o.optInt("groupIndex", 0),
            setPlans = setPlans
        )
    }

    val completed = mutableListOf<GuidedRecordedSet>()
    root.optJSONArray("completed")?.let { arr ->
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            completed.add(
                GuidedRecordedSet(
                    exerciseId = o.getLong("exerciseId"),
                    setNumber = o.optInt("setNumber", 1),
                    weightKg = o.optDouble("weightKg", 0.0),
                    reps = o.optInt("reps", 0),
                    durationSeconds = o.optInt("durationSeconds", 0),
                    restSeconds = if (o.has("restSeconds")) o.getInt("restSeconds") else null,
                    doneAt = if (o.has("doneAt")) o.getLong("doneAt") else null,
                    startTime = if (o.has("startTime")) o.getLong("startTime") else null,
                    avgHeartRate = if (o.has("avgHeartRate")) o.getInt("avgHeartRate") else null,
                    maxHeartRate = if (o.has("maxHeartRate")) o.getInt("maxHeartRate") else null
                )
            )
        }
    }

    return GuidedSessionState(
        planName = root.optString("planName", "Тренировка по плану"),
        restLimitSeconds = root.optInt("restLimitSeconds", 90),
        exercises = exercises,
        exerciseIndex = root.optInt("exerciseIndex", 0).coerceIn(0, exercises.lastIndex),
        setIndex = root.optInt("setIndex", 0).coerceAtLeast(0),
        phase = root.optString("phase", "READY"),
        workElapsed = root.optLong("workElapsed", 0L),
        restElapsed = root.optLong("restElapsed", 0L),
        weightText = root.optString("weightText", ""),
        repsText = root.optString("repsText", ""),
        workStartedAt = root.optLong("workStartedAt", 0L),
        completed = completed,
        stepIndex = root.optInt("stepIndex", -1)
    )
}