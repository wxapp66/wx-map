package com.example.metarmap

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

class Metar(val icao: String, val raw: String, val flightCategory: String?, val obsTimeEpoch: Long)

/** Minimal client for the aviationweather.gov Data API (https://aviationweather.gov/data/api/). */
object AviationWeather {
    private const val BASE = "https://aviationweather.gov/api/data"
    private const val CHUNK = 100 // ids per request, keeps URLs short

    /** Blocking; call off the main thread. */
    fun fetchMetars(ids: Collection<String>): Map<String, Metar> {
        val out = HashMap<String, Metar>()
        for (chunk in ids.chunked(CHUNK)) {
            val arr = getJson("$BASE/metar?format=json&ids=${chunk.joinToString(",")}")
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

    /** Blocking; returns raw TAF text by station id. */
    fun fetchTafs(ids: Collection<String>): Map<String, String> {
        val out = HashMap<String, String>()
        for (chunk in ids.chunked(CHUNK)) {
            val arr = getJson("$BASE/taf?format=json&ids=${chunk.joinToString(",")}")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.putIfAbsent(o.optString("icaoId"), o.optString("rawTAF"))
            }
        }
        return out
    }

    private fun getJson(url: String): JSONArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", "MetarMap-Android/1.0")
            conn.setRequestProperty("Accept", "application/json")
            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_OK -> {}
                HttpURLConnection.HTTP_NO_CONTENT -> return JSONArray()
                else -> throw java.io.IOException("HTTP $code from aviationweather.gov")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return if (body.isBlank()) JSONArray() else JSONArray(body)
        } finally {
            conn.disconnect()
        }
    }
}
