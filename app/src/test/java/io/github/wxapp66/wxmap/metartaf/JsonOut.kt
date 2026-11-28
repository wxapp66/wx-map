package io.github.wxapp66.wxmap.metartaf

import org.json.JSONArray
import org.json.JSONObject
import java.lang.reflect.Modifier
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Serializes parser results the way JSON.stringify serializes the TypeScript objects, so the two
 * implementations can be compared: null and false properties are omitted, enums use their TS
 * values, dates use ISO-8601 with milliseconds.
 */
object JsonOut {
    private val iso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

    fun toJson(value: Any?): Any? = when (value) {
        null -> JSONObject.NULL
        is JSONObject, is JSONArray -> value
        is String -> value
        is Boolean -> value
        is Int, is Long -> value
        is Double -> if (value.isNaN() || value.isInfinite()) JSONObject.NULL else if (value == 0.0) 0 else value
        is CodedEnum -> value.code
        is Enum<*> -> value.name
        is Instant -> iso.format(value)
        is List<*> -> JSONArray().apply { value.forEach { put(toJson(it)) } }
        else -> objectToJson(value)
    }

    private fun objectToJson(value: Any): JSONObject {
        val obj = JSONObject()
        var c: Class<*>? = value.javaClass
        while (c != null && c != Any::class.java) {
            for (f in c.declaredFields) {
                if (Modifier.isStatic(f.modifiers) || f.isSynthetic || f.name.contains('$')) continue
                f.isAccessible = true
                val v = f.get(value) ?: continue
                if (v == false) continue
                if (!obj.has(f.name)) obj.put(f.name, toJson(v))
            }
            c = c.superclass
        }
        return obj
    }
}
