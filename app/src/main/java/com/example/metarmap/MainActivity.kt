package com.example.metarmap

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.Menu
import android.view.WindowInsets
import android.view.MenuItem
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toolbar
import android.widget.ScrollView
import android.widget.TextView
import org.osmdroid.config.Configuration
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.events.DelayedMapListener
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private lateinit var map: MapView
    private lateinit var status: TextView
    private lateinit var overlay: StationOverlay
    private lateinit var stations: List<Station>

    // Only touched on the main thread.
    private val metars = HashMap<String, Metar>()
    private val tafs = HashMap<String, String>()
    private val fetched = HashSet<String>()
    private val inFlight = HashSet<String>()

    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().apply {
            userAgentValue = "MetarMapAndroid/1.0"
            osmdroidBasePath = File(filesDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid-tiles")
        }

        stations = Station.loadFromAssets(this)

        map = MapView(this).apply {
            setTileSource(UsgsTopoTileSource())
            setMultiTouchControls(true) // pinch to zoom, drag to pan
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isTilesScaledToDpi = true
            minZoomLevel = 3.0
            maxZoomLevel = 16.0
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(4.0)
            controller.setCenter(GeoPoint(39.5, -98.35))
        }
        overlay = StationOverlay(stations, { metars[it] }, resources.displayMetrics.density, ::showStation)
        map.overlays.add(overlay)
        map.overlays.add(CopyrightOverlay(this))

        val pad = (8 * resources.displayMetrics.density).toInt()
        status = TextView(this).apply {
            setBackgroundColor(Color.argb(200, 255, 255, 255))
            setTextColor(Color.rgb(30, 30, 30))
            textSize = 12f
            setPadding(pad, pad / 2, pad, pad / 2)
        }
        val toolbar = Toolbar(this).apply {
            setBackgroundColor(Color.rgb(31, 58, 95))
            setTitleTextColor(Color.WHITE)
        }
        val mapFrame = FrameLayout(this).apply {
            addView(map, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(status, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.TOP or Gravity.START))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(31, 58, 95))
            addView(toolbar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(mapFrame, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        }
        // Android 15+ draws edge-to-edge: keep the toolbar and map clear of the system bars.
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        setActionBar(toolbar)

        map.addOnFirstLayoutListener { _, _, _, _, _ ->
            // Fit the lower 48 states on first launch.
            map.zoomToBoundingBox(BoundingBox(49.5, -66.5, 24.3, -125.0), false, 0)
            map.post { refresh() }
        }

        // After the user stops panning/zooming, load any newly revealed stations that have no data yet.
        map.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?) = loadNewlyVisible()
            override fun onZoom(event: ZoomEvent?) = loadNewlyVisible()
        }, 1000))
    }

    override fun onResume() { super.onResume(); map.onResume() }
    override fun onPause() { map.onPause(); super.onPause() }
    override fun onDestroy() { io.shutdownNow(); map.onDetach(); super.onDestroy() }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_refresh) { refresh(); return true }
        return super.onOptionsItemSelected(item)
    }

    /** Requests METAR (and TAF where available) for every station currently shown on screen. */
    private fun refresh() {
        val visible = overlay.visibleStations(map)
        if (visible.isEmpty()) { status.text = "No stations in view"; return }
        status.text = "Updating ${visible.size} stations…"
        fetch(visible) { m, t ->
            status.text = "${visible.size} stations · ${m} METARs · ${t} TAFs · updated ${utcNow()}"
        }
    }

    private fun loadNewlyVisible(): Boolean {
        val missing = overlay.visibleStations(map).filter { it.icao !in fetched && it.icao !in inFlight }
        if (missing.isNotEmpty()) {
            status.text = "Loading ${missing.size} more stations…"
            fetch(missing) { m, _ -> status.text = "Loaded ${m} more METARs · ${utcNow()}" }
        }
        return true
    }

    private fun fetch(list: List<Station>, onDone: (metarCount: Int, tafCount: Int) -> Unit) {
        val metarIds = list.map { it.icao }
        val tafIds = list.filter { it.hasTaf }.map { it.icao }
        inFlight.addAll(metarIds)
        io.execute {
            try {
                val m = AviationWeather.fetchMetars(metarIds)
                val t = if (tafIds.isEmpty()) emptyMap() else AviationWeather.fetchTafs(tafIds)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    inFlight.removeAll(metarIds.toSet())
                    metarIds.forEach { metars.remove(it); tafs.remove(it) }
                    metars.putAll(m); tafs.putAll(t); fetched.addAll(metarIds)
                    map.invalidate()
                    onDone(m.size, t.size)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    inFlight.removeAll(metarIds.toSet())
                    if (!isDestroyed) status.text = "Update failed: ${e.message ?: e.javaClass.simpleName}"
                }
            }
        }
    }

    private fun showStation(s: Station) {
        if (s.icao in fetched) { showDialog(s); return }
        status.text = "Loading ${s.icao}…"
        fetch(listOf(s)) { _, _ -> status.text = "Loaded ${s.icao} at ${utcNow()}"; showDialog(s) }
    }

    private fun showDialog(s: Station) {
        val metar = metars[s.icao]
        val taf = tafs[s.icao]
        val text = buildString {
            append("FAA ID: ${s.faa}   ICAO: ${s.icao}\n")
            if (s.cityName.isNotEmpty()) {
                append("Nearest city: ${s.cityName} (pop. ${"%,d".format(s.cityPopulation)})\n")
            }
            append("\nMETAR")
            if (metar?.flightCategory != null) append(" — ${metar.flightCategory}")
            append('\n')
            if (metar == null) append("No current METAR available.\n")
            else {
                append(metar.raw).append('\n')
                if (metar.obsTimeEpoch > 0) {
                    val ageMin = (System.currentTimeMillis() / 1000 - metar.obsTimeEpoch) / 60
                    append("(observed ${ageMin} min ago)\n")
                }
            }
            append("\nTAF\n")
            when {
                !s.hasTaf -> append("No TAF is issued for this station.")
                taf.isNullOrEmpty() -> append("No current TAF available.")
                else -> append(formatTaf(taf))
            }
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val body = TextView(this).apply {
            this.text = text
            typeface = Typeface.MONOSPACE
            textSize = 13f
            setTextIsSelectable(true)
            setPadding(pad, pad / 2, pad, 0)
        }
        AlertDialog.Builder(this)
            .setTitle("${s.icao} · ${s.name}${if (s.state.isNotEmpty()) ", ${s.state}" else ""}")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    /** Put each change group (FM, TEMPO, BECMG, PROBxx) on its own line. */
    private fun formatTaf(raw: String) =
        raw.trim().replace(Regex("(?<!PROB\\d\\d) +(?=FM\\d{6}|TEMPO|BECMG|PROB\\d\\d)"), "\n  ")

    private fun utcNow(): String =
        SimpleDateFormat("HH:mm'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())
}
