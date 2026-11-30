package io.github.wxapp66.wxmap

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.Menu
import android.view.WindowInsets
import android.view.MenuItem
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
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
    private val metarFetchedAt = HashMap<String, Long>() // when we last downloaded, ms
    private val tafFetchedAt = HashMap<String, Long>()
    private val metarInFlight = HashSet<String>()
    private val tafInFlight = HashSet<String>()

    /** Station tapped while its data was still downloading; its popup opens once that finishes. */
    private var pendingPopup: Station? = null

    // While the app is open, check every minute for on-screen reports that have gone stale.
    private val handler = Handler(Looper.getMainLooper())
    private val staleCheck = object : Runnable {
        override fun run() {
            loadVisible()
            handler.postDelayed(this, 60_000)
        }
    }

    // Separate queues so a slow TAF download never delays METARs (which colour the dots).
    private val metarIo = Executors.newSingleThreadExecutor()
    private val tafIo = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Configuration.getInstance().apply {
            userAgentValue = "MetarMapAndroid/1.0"
            osmdroidBasePath = File(filesDir, "osmdroid")
            osmdroidTileCache = File(cacheDir, "osmdroid-tiles")
        }

        AviationWeather.baseUrl = prefs().getString(PREF_BASE_URL, null) ?: AviationWeather.DEFAULT_BASE_URL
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom,
                )
            }
            insets
        }
        setContentView(root)
        setActionBar(toolbar)
        toolbar.overflowIcon?.setTint(Color.WHITE)

        // Users must accept the aviation disclaimer once (again whenever its version changes).
        if (prefs().getInt(PREF_DISCLAIMER_ACCEPTED, 0) < DISCLAIMER_VERSION) showDisclaimer(firstRun = true)

        map.addOnFirstLayoutListener { _, _, _, _, _ ->
            // Fit the lower 48 states on first launch.
            map.zoomToBoundingBox(BoundingBox(49.5, -66.5, 24.3, -125.0), false, 0)
            map.post { loadVisible() }
        }

        // After the user stops panning/zooming, load stations that are new on screen or stale.
        map.addMapListener(DelayedMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?) = loadVisible().let { true }
            override fun onZoom(event: ZoomEvent?) = loadVisible().let { true }
        }, 1000))
    }

    override fun onResume() { super.onResume(); map.onResume(); handler.post(staleCheck) }
    override fun onPause() { handler.removeCallbacks(staleCheck); map.onPause(); super.onPause() }
    override fun onDestroy() { metarIo.shutdownNow(); tafIo.shutdownNow(); map.onDetach(); super.onDestroy() }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_data_url) { editDataUrl(); return true }
        if (item.itemId == R.id.action_licenses) { showLicenses(); return true }
        if (item.itemId == R.id.action_about) { showAbout(); return true }
        if (item.itemId == R.id.action_disclaimer) { showDisclaimer(firstRun = false); return true }
        return super.onOptionsItemSelected(item)
    }

    /** About screen: version, author, live statistics, data sources and the GitHub link. */
    private fun showAbout() {
        val version = runCatching {
            val info = packageManager.getPackageInfo(packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
                else @Suppress("DEPRECATION") info.versionCode.toLong()
            "${info.versionName} (build $code)"
        }.getOrDefault("?")
        val visible = overlay.visibleStations(map)
        val tafStations = stations.count { it.hasTaf }
        val states = stations.map { it.state }.filter { it.isNotEmpty() }.toSet().size
        val categories = metars.values.groupingBy { it.flightCategory ?: "unknown" }.eachCount()
        fun n(x: Int) = "%,d".format(Locale.US, x)

        val sb = SpannableStringBuilder()
        fun heading(t: String) {
            if (sb.isNotEmpty()) sb.append("\n\n")
            val start = sb.length
            sb.append(t)
            sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append('\n')
        }
        fun dot(color: Int, label: String, symbol: String = "●") {
            val start = sb.length
            sb.append(symbol)
            sb.setSpan(ForegroundColorSpan(color), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(" ").append(label).append("   ")
        }

        sb.append("Version $version\n")
        sb.append("Live aviation weather for every US METAR reporting station on a pan-and-zoom map.\n")
        val warnStart = sb.length
        sb.append("Not for flight planning. Not an official preflight briefing (see Disclaimer).")
        sb.setSpan(StyleSpan(Typeface.BOLD), warnStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

        heading("Stations")
        sb.append("${n(stations.size)} METAR stations in $states states and territories, ")
        sb.append("${n(tafStations)} of which issue TAF forecasts. ")
        sb.append("When zoomed out, stations near the largest cities are shown first.\n")
        sb.append("On screen now: ${n(visible.size)} stations. Loaded this session: ")
        sb.append("${n(metars.size)} METARs, ${n(tafs.size)} TAFs.")
        if (categories.isNotEmpty()) {
            sb.append("\nConditions: " + listOf("VFR", "MVFR", "IFR", "LIFR")
                .filter { it in categories }.joinToString(", ") { "${n(categories.getValue(it))} $it" })
        }

        heading("Map colors")
        dot(StationOverlay.categoryColor("VFR"), "VFR")
        dot(StationOverlay.categoryColor("MVFR"), "MVFR")
        dot(StationOverlay.categoryColor("IFR"), "IFR")
        dot(StationOverlay.categoryColor("LIFR"), "LIFR")
        sb.append("\n")
        dot(StationOverlay.categoryColor(null), "unknown")
        dot(StationOverlay.NO_REPORT_RING, "no current report", symbol = "○")
        sb.append("\nGray: the report has no visibility or sky condition (usually a sensor outage). ")
        sb.append("A thick ring marks stations that issue TAFs.")

        heading("Data")
        sb.append("Weather: ${AviationWeather.baseUrl}\n")
        sb.append("METARs refresh after 15 minutes, TAFs after 3 hours.\n")
        sb.append("Decoding: Kotlin port of metar-taf-parser, checked against the original on 24,433 reports.\n")
        sb.append("Map: USGS The National Map · City populations: GeoNames")

        heading("Contact")
        sb.append("Questions, bug reports and suggestions: wxapp66@gmail.com\n")
        sb.append("Privacy policy: https://github.com/wxapp66/wx-map/blob/master/PRIVACY.md")

        heading("Source code")
        sb.append("https://github.com/wxapp66/wx-map")

        heading("Credits")
        sb.append("Developed by Howard G Page with the assistance of Claude, an AI model by Anthropic.")

        heading("License")
        sb.append("Copyright © 2026 Howard G Page.\nReleased under the MIT License.")

        val pad = (20 * resources.displayMetrics.density).toInt()
        val body = TextView(this).apply {
            text = sb
            textSize = 14f
            setLineSpacing(0f, 1.1f)
            setTextIsSelectable(true)
            android.text.util.Linkify.addLinks(
                this, android.text.util.Linkify.WEB_URLS or android.text.util.Linkify.EMAIL_ADDRESSES,
            )
            setPadding(pad, pad / 2, pad, 0)
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.app_name))
            .setIcon(R.mipmap.ic_launcher)
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.licenses_short) { _, _ -> showLicenses() }
            .setNegativeButton(R.string.disclaimer) { _, _ -> showDisclaimer(firstRun = false) }
            .show()
    }

    /** Shows assets/licenses.txt: the MIT license of metar-taf-parser and other attributions. */
    /**
     * Shows the aviation disclaimer (assets/disclaimer.txt). On first run it must be accepted;
     * declining closes the app.
     */
    private fun showDisclaimer(firstRun: Boolean) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val raw = assets.open("disclaimer.txt").bufferedReader().use { it.readText() }
        val text = SpannableStringBuilder()
        raw.split("\n\n").forEachIndexed { i, para ->
            if (i > 0) text.append("\n\n")
            val headingEnd = para.indexOf('\n').let { if (it < 0) para.length else it }
            val start = text.length
            text.append(para)
            // Bold the title and each section heading ("A. Informational Use Only; ...")
            text.setSpan(StyleSpan(Typeface.BOLD), start, start + headingEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val body = TextView(this).apply {
            this.text = text
            textSize = 13f
            setLineSpacing(0f, 1.1f)
            setTextIsSelectable(true)
            android.text.util.Linkify.addLinks(this, android.text.util.Linkify.WEB_URLS)
            setPadding(pad, pad / 2, pad, 0)
        }
        val builder = AlertDialog.Builder(this)
            .setTitle(R.string.disclaimer)
            .setView(ScrollView(this).apply { addView(body) })
        if (firstRun) {
            builder.setCancelable(false)
                .setPositiveButton(R.string.disclaimer_accept) { _, _ ->
                    prefs().edit().putInt(PREF_DISCLAIMER_ACCEPTED, DISCLAIMER_VERSION).apply()
                }
                .setNegativeButton(R.string.disclaimer_decline) { _, _ -> finish() }
        } else {
            builder.setPositiveButton(android.R.string.ok, null)
        }
        builder.show()
    }

    private fun showLicenses() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val body = TextView(this).apply {
            text = assets.open("licenses.txt").bufferedReader().use { it.readText() }
            textSize = 13f
            setTextIsSelectable(true)
            android.text.util.Linkify.addLinks(this, android.text.util.Linkify.WEB_URLS)
            setPadding(pad, pad / 2, pad, 0)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.licenses)
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun prefs() = getSharedPreferences("settings", MODE_PRIVATE)

    /** Lets the user view/change the base URL used for METAR and TAF requests. */
    private fun editDataUrl() {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val input = EditText(this).apply {
            setText(AviationWeather.baseUrl)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setSelection(text.length)
        }
        val container = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle("Weather data URL")
            .setMessage("METAR and TAF requests go to <URL>/metar and <URL>/taf.")
            .setView(container)
            .setPositiveButton("Save") { _, _ -> setDataUrl(input.text.toString()) }
            .setNeutralButton("Default") { _, _ -> setDataUrl(AviationWeather.DEFAULT_BASE_URL) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun setDataUrl(raw: String) {
        val url = raw.trim().trimEnd('/')
        // Android blocks plain http:// traffic for apps targeting API 28+, so only https works.
        if (!url.startsWith("https://")) {
            Toast.makeText(this, "URL must start with https://", Toast.LENGTH_LONG).show()
            return
        }
        if (url == AviationWeather.baseUrl) return
        AviationWeather.baseUrl = url
        prefs().edit().putString(PREF_BASE_URL, url).apply()
        // Reload everything on screen from the new source.
        metars.clear(); tafs.clear(); metarFetchedAt.clear(); tafFetchedAt.clear()
        map.invalidate()
        loadVisible()
    }

    private fun metarStale(s: Station, now: Long) =
        s.icao !in metarInFlight && now - (metarFetchedAt[s.icao] ?: 0L) > METAR_MAX_AGE_MS

    private fun tafStale(s: Station, now: Long) =
        s.hasTaf && s.icao !in tafInFlight && now - (tafFetchedAt[s.icao] ?: 0L) > TAF_MAX_AGE_MS

    /**
     * Requests METARs not downloaded in the last 15 minutes and TAFs not downloaded in the last
     * 3 hours, for the stations shown on screen. Stations never loaded count as stale.
     */
    private fun loadVisible() {
        if (map.width == 0) return // not laid out yet
        val now = System.currentTimeMillis()
        val visible = overlay.visibleStations(map)

        val metarIds = visible.filter { metarStale(it, now) }.map { it.icao }
        val tafIds = visible.filter { tafStale(it, now) }.map { it.icao }
        if (metarIds.isEmpty() && tafIds.isEmpty()) return
        status.text = "Updating ${metarIds.size} METARs, ${tafIds.size} TAFs…"
        fetch(metarIds, tafIds) { ok, m, t ->
            if (ok) status.text = "Updated ${m} METARs · ${t} TAFs · ${utcNow()}"
        }
    }

    /**
     * Downloads METARs and TAFs in parallel. [onDone] runs on the main thread once both finish;
     * ok is false if either failed (whatever did arrive is still kept).
     */
    private fun fetch(
        metarIds: List<String>,
        tafIds: List<String>,
        onDone: (ok: Boolean, metarCount: Int, tafCount: Int) -> Unit,
    ) {
        metarInFlight.addAll(metarIds); tafInFlight.addAll(tafIds)
        var pending = 2
        var failed: Exception? = null
        var metarCount = 0
        var tafCount = 0
        fun partDone() {
            if (--pending > 0) return
            failed?.let { status.text = "Update failed: ${it.message ?: it.javaClass.simpleName}" }
            onDone(failed == null, metarCount, tafCount)
        }
        fun <T> download(
            ids: List<String>, inFlight: MutableSet<String>, executor: java.util.concurrent.Executor,
            request: (List<String>) -> Map<String, T>, store: (Map<String, T>, Long) -> Unit,
        ) {
            if (ids.isEmpty()) { partDone(); return }
            executor.execute {
                val result = runCatching { request(ids) }
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    inFlight.removeAll(ids.toSet())
                    result.onSuccess { store(it, System.currentTimeMillis()); map.invalidate() }
                        .onFailure { failed = it as? Exception ?: Exception(it) }
                    partDone()
                    showPendingPopupIfReady()
                }
            }
        }
        // An empty answer to a non-empty request is treated as a failed download: existing data is
        // kept and, since nothing is marked as fetched, it is retried on the next check (1 minute).
        download(metarIds, metarInFlight, metarIo, AviationWeather::fetchMetars) { m, now ->
            if (m.isNotEmpty()) {
                metarIds.forEach { metars.remove(it); metarFetchedAt[it] = now }
                metars.putAll(m); metarCount = m.size
            }
        }
        download(tafIds, tafInFlight, tafIo, AviationWeather::fetchTafs) { t, now ->
            if (t.isNotEmpty()) {
                tafIds.forEach { tafs.remove(it); tafFetchedAt[it] = now }
                tafs.putAll(t); tafCount = t.size
            }
        }
    }

    private fun showPendingPopupIfReady() {
        val s = pendingPopup ?: return
        if (s.icao in metarInFlight || s.icao in tafInFlight) return
        pendingPopup = null
        showDialog(s)
    }

    private fun showStation(s: Station) {
        if (s.icao in metarInFlight || s.icao in tafInFlight) {
            // Already downloading (e.g. the initial load): open the popup when it arrives.
            status.text = "Loading ${s.icao}…"
            pendingPopup = s
            return
        }
        val now = System.currentTimeMillis()
        val metarIds = if (metarStale(s, now)) listOf(s.icao) else emptyList()
        val tafIds = if (tafStale(s, now)) listOf(s.icao) else emptyList()
        if (metarIds.isEmpty() && tafIds.isEmpty()) { showDialog(s); return }
        status.text = "Loading ${s.icao}…"
        fetch(metarIds, tafIds) { ok, _, _ ->
            if (ok) status.text = "Loaded ${s.icao} at ${utcNow()}"
            showDialog(s) // on failure, show whatever we already have
        }
    }

    private fun showDialog(s: Station) {
        val metar = metars[s.icao]
        val taf = tafs[s.icao]
        val hasTaf = !taf.isNullOrBlank()
        val decodedMetar = metar?.let { WeatherDecoder.decodeMetar(it.raw, it.flightCategory, it.obsTimeEpoch) }
        val decodedTaf = if (hasTaf) {
            WeatherDecoder.decodeTaf(taf!!, use24Hour = android.text.format.DateFormat.is24HourFormat(this))
        } else null

        // Order: decoded METAR, decoded TAF, raw METAR, raw TAF. A missing TAF is simply left out.
        val sections = ArrayList<CharSequence>()
        if (metar == null) sections += "No current METAR available."
        decodedMetar?.let { sections += decodedText(it) }
        decodedTaf?.let { sections += decodedText(it) }
        if (metar != null) {
            val cat = metar.flightCategory?.let { " ($it)" } ?: ""
            sections += rawText(metar.raw + cat)
        }
        if (hasTaf) sections += rawText(formatTaf(taf!!))

        val text = SpannableStringBuilder()
        sections.forEachIndexed { i, section ->
            if (i > 0) text.append("\n\n")
            text.append(section)
        }
        val pad = (20 * resources.displayMetrics.density).toInt()
        val body = TextView(this).apply {
            this.text = text
            textSize = 14f
            setLineSpacing(0f, 1.1f)
            setTextIsSelectable(true)
            setPadding(pad, pad / 2, pad, 0)
        }
        AlertDialog.Builder(this)
            .setTitle("${s.icao} · ${s.name}${if (s.state.isNotEmpty()) ", ${s.state}" else ""}")
            .setView(ScrollView(this).apply { addView(body) })
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    /** Decoded lines as "Label: text", label in bold, one per line. */
    private fun decodedText(lines: List<DecodedLine>): CharSequence {
        val sb = SpannableStringBuilder()
        lines.forEachIndexed { i, line ->
            if (i > 0) sb.append('\n')
            if (line.label != null) {
                val start = sb.length
                sb.append(line.label).append(": ")
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            sb.append(line.text)
        }
        return sb
    }

    /** Raw report text: monospace, slightly smaller and dimmer than the decoded text. */
    private fun rawText(raw: String): CharSequence = SpannableStringBuilder(raw).apply {
        setSpan(TypefaceSpan("monospace"), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(RelativeSizeSpan(0.9f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(Color.rgb(90, 90, 90)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    /** Put each change group (FM, TEMPO, BECMG, PROBxx) on its own line. */
    private fun formatTaf(raw: String) =
        raw.trim().replace(Regex("(?<!PROB\\d\\d) +(?=FM\\d{6}|TEMPO|BECMG|PROB\\d\\d)"), "\n  ")

    private fun utcNow(): String =
        SimpleDateFormat("HH:mm'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date())

    companion object {
        private const val PREF_BASE_URL = "base_url"
        private const val PREF_DISCLAIMER_ACCEPTED = "disclaimer_accepted_version"
        /** Increase when the disclaimer text changes so users accept it again. */
        private const val DISCLAIMER_VERSION = 1
        private const val METAR_MAX_AGE_MS = 15 * 60 * 1000L
        private const val TAF_MAX_AGE_MS = 3 * 60 * 60 * 1000L
    }
}
