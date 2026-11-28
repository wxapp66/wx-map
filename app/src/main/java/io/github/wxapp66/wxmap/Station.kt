package io.github.wxapp66.wxmap

import android.content.Context
import org.json.JSONArray
import org.osmdroid.util.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

/** One METAR reporting station, as listed in assets/stations.json (see tools/build_stations.py). */
class Station(
    val icao: String,
    val faa: String,
    val name: String,
    val state: String,
    val lat: Double,
    val lon: Double,
    val hasTaf: Boolean,
    val cityPopulation: Int,
    val cityName: String,
    /** Declutter priority: higher numbers stay visible when zoomed out. */
    val priority: Long,
) {
    val geo = GeoPoint(lat, lon)

    /** Web-Mercator position normalised to 0..1, used for zoom-dependent declutter. */
    val mercX: Double = (lon + 180.0) / 360.0
    val mercY: Double = run {
        val r = Math.toRadians(lat)
        (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0
    }

    companion object {
        /** Loads stations, already sorted by priority (descending). */
        fun loadFromAssets(context: Context): List<Station> {
            val text = context.assets.open("stations.json").bufferedReader().use { it.readText() }
            val rows = JSONArray(text)
            return List(rows.length()) { i ->
                val r = rows.getJSONArray(i)
                Station(
                    icao = r.getString(0),
                    faa = r.getString(1),
                    name = r.getString(2),
                    state = r.getString(3),
                    lat = r.getDouble(4),
                    lon = r.getDouble(5),
                    hasTaf = r.getInt(6) == 1,
                    cityPopulation = r.getInt(7),
                    cityName = r.getString(8),
                    priority = r.getLong(9),
                )
            }
        }
    }
}
