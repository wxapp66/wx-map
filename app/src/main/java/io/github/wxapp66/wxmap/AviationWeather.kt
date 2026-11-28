package io.github.wxapp66.wxmap

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class Metar(val icao: String, val raw: String, val flightCategory: String?, val obsTimeEpoch: Long)

/** Minimal client for the aviationweather.gov Data API (https://aviationweather.gov/data/api/). */
object AviationWeather {
    const val DEFAULT_BASE_URL = "https://aviationweather.gov/api/data"

    /** Base URL; "/metar" and "/taf" are appended. User-editable from the menu. */
    @Volatile var baseUrl = DEFAULT_BASE_URL
    private const val CHUNK = 100 // ids per request, keeps URLs short

    /** Blocking; call off the main thread. */
    fun fetchMetars(ids: Collection<String>): Map<String, Metar> {
        val out = HashMap<String, Metar>()
        for (chunk in ids.chunked(CHUNK)) {
            val arr = getJson("$baseUrl/metar?format=json&ids=${chunk.joinToString(",")}")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.optString("icaoId")
                val m = Metar(id, o.optString("rawOb"), o.optString("fltCat").ifEmpty { null }, o.optLong("obsTime"))
                // keep the newest report if the API returns more than one
                if ((out[id]?.obsTimeEpoch ?: 0) <= m.obsTimeEpoch) out[id] = m
            }
        }
        return out
    }

    /**
     * Blocking; returns raw TAF text by station id. Uses format=raw, which the server answers about
     * ten times faster than JSON (the JSON includes a decoded copy of every forecast period).
     */
    fun fetchTafs(ids: Collection<String>): Map<String, String> {
        val out = HashMap<String, String>()
        for (chunk in ids.chunked(CHUNK)) {
            val body = get("$baseUrl/taf?format=raw&ids=${chunk.joinToString(",")}", "text/plain")
            // Each report starts with a line beginning "TAF"; continuation lines are indented.
            val reports = ArrayList<StringBuilder>()
            for (line in body.lineSequence()) {
                val t = line.trim()
                if (t.isEmpty()) continue
                if (t.startsWith("TAF")) reports += StringBuilder(t)
                else reports.lastOrNull()?.append(' ')?.append(t)
            }
            for (r in reports) {
                val text = r.toString().replace(Regex("\\s+"), " ").trim()
                val id = text.split(' ').drop(1).firstOrNull { it !in TAF_MODIFIERS } ?: continue
                out.putIfAbsent(id, text)
            }
        }
        return out
    }

    private val TAF_MODIFIERS = setOf("AMD", "COR", "RTD")

    private fun getJson(url: String): JSONArray {
        val body = get(url, "application/json")
        return if (body.isBlank()) JSONArray() else JSONArray(body)
    }

    private fun get(url: String, accept: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", "MetarMap-Android/1.0")
            conn.setRequestProperty("Accept", accept)
            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_OK -> {}
                HttpURLConnection.HTTP_NO_CONTENT -> return ""
                else -> throw java.io.IOException("HTTP $code from ${conn.url.host}")
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
