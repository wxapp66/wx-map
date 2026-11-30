package io.github.wxapp66.wxmap

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Typeface
import android.view.MotionEvent
import org.osmdroid.util.TileSystem
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Overlay
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Draws station dots coloured by flight category and handles taps.
 *
 * Declutter: stations are pre-sorted by priority. For each zoom level we walk that list and keep
 * a station only if no already-kept station lies within [minSpacingPx] on screen, so zooming out
 * leaves only the stations near the largest cities.
 */
class StationOverlay(
    private val stations: List<Station>,
    private val metarLookup: (String) -> Metar?,
    private val density: Float,
    private val onStationTapped: (Station) -> Unit,
) : Overlay() {

    private val minSpacingPx = 34f * density
    private val radius = 6.5f * density
    private val tapRadius = 24f * density

    private var declutterZoomKey = Int.MIN_VALUE
    private var decluttered: List<Station> = emptyList()

    // Screen positions of what was drawn last frame, for hit-testing.
    private val drawn = ArrayList<Station>()
    private var drawnXY = FloatArray(0)
    private val pt = Point()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; color = Color.WHITE
    }
    private val tafRingWidth = 2.5f * density
    private val plainRingWidth = 1.2f * density
    // Station ID labels: stations that issue a TAF get a larger, bold-italic label.
    private val boldItalic = Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)
    private fun labelPaints(sizeSp: Float, typeface: Typeface) = Pair(
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizeSp * density; this.typeface = typeface
            style = Paint.Style.STROKE; strokeWidth = 3f * density; color = Color.WHITE
        },
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sizeSp * density; this.typeface = typeface; color = Color.rgb(30, 30, 30)
        },
    )
    private val plainLabel = labelPaints(13f, Typeface.DEFAULT_BOLD)
    private val tafLabel = labelPaints(15f, boldItalic)

    /** Stations that survive declutter at this zoom (whole map, not just the viewport). */
    private fun declutteredFor(zoom: Double): List<Station> {
        val key = (zoom * 10).roundToInt()
        if (key == declutterZoomKey) return decluttered
        val worldPx = TileSystem.MapSize(key / 10.0)
        val cell = minSpacingPx.toDouble()
        val min2 = cell * cell
        val kept = ArrayList<Station>()
        val keptX = ArrayList<Double>()
        val keptY = ArrayList<Double>()
        val grid = HashMap<Long, MutableList<Int>>()
        for (s in stations) {
            val x = s.mercX * worldPx
            val y = s.mercY * worldPx
            val cx = floor(x / cell).toLong()
            val cy = floor(y / cell).toLong()
            var clear = true
            search@ for (dx in -1L..1L) for (dy in -1L..1L) {
                val bucket = grid[cellKey(cx + dx, cy + dy)] ?: continue
                for (j in bucket) {
                    val ex = keptX[j] - x
                    val ey = keptY[j] - y
                    if (ex * ex + ey * ey < min2) { clear = false; break@search }
                }
            }
            if (clear) {
                grid.getOrPut(cellKey(cx, cy)) { ArrayList(2) }.add(kept.size)
                kept += s; keptX += x; keptY += y
            }
        }
        declutterZoomKey = key
        decluttered = kept
        return kept
    }

    private fun cellKey(x: Long, y: Long) = (x shl 32) xor (y and 0xffffffffL)

    /** Stations currently displayed inside the map viewport. */
    fun visibleStations(map: MapView): List<Station> {
        val box = map.boundingBox
        return declutteredFor(map.zoomLevelDouble).filter { box.contains(it.geo) }
    }

    override fun draw(canvas: Canvas, map: MapView, shadow: Boolean) {
        if (shadow) return
        val list = declutteredFor(map.zoomLevelDouble)
        val proj = map.projection
        val w = map.width; val h = map.height
        val margin = (radius * 2).toInt()
        val showLabels = map.zoomLevelDouble >= 6.0
        if (drawnXY.size < list.size * 2) drawnXY = FloatArray(list.size * 2)
        drawn.clear()
        for (s in list) {
            proj.toPixels(s.geo, pt)
            if (pt.x < -margin || pt.y < -margin || pt.x > w + margin || pt.y > h + margin) continue
            val x = pt.x.toFloat(); val y = pt.y.toFloat()
            val metar = metarLookup(s.icao)
            // No report (yet): white dot with a gray outline. Report without a flight
            // category (no visibility or sky condition reported): gray dot.
            fill.color = if (metar == null) NO_REPORT_FILL else categoryColor(metar.flightCategory)
            canvas.drawCircle(x, y, radius, fill)
            ring.color = if (metar == null) NO_REPORT_RING else Color.WHITE
            ring.strokeWidth = if (s.hasTaf) tafRingWidth else plainRingWidth
            canvas.drawCircle(x, y, radius, ring)
            if (showLabels) {
                val (halo, text) = if (s.hasTaf) tafLabel else plainLabel
                val tx = x + radius + 3f; val ty = y + text.textSize / 3f
                canvas.drawText(s.faa, tx, ty, halo)
                canvas.drawText(s.faa, tx, ty, text)
            }
            drawnXY[drawn.size * 2] = x; drawnXY[drawn.size * 2 + 1] = y
            drawn += s
        }
    }

    override fun onSingleTapConfirmed(e: MotionEvent, map: MapView): Boolean {
        var best = -1
        var bestD = tapRadius * tapRadius
        for (i in drawn.indices) {
            val dx = drawnXY[i * 2] - e.x; val dy = drawnXY[i * 2 + 1] - e.y
            val d = dx * dx + dy * dy
            if (d <= bestD) { bestD = d; best = i }
        }
        if (best < 0) return false
        onStationTapped(drawn[best])
        return true
    }

    companion object {
        val NO_REPORT_FILL = Color.WHITE
        val NO_REPORT_RING = Color.rgb(110, 110, 110)

        fun categoryColor(cat: String?): Int = when (cat) {
            "VFR" -> Color.rgb(67, 160, 71)
            // Standard aviationweather.gov scheme: VFR green, MVFR blue, IFR red, LIFR magenta
            "MVFR" -> Color.rgb(30, 136, 229) // blue
            "IFR" -> Color.rgb(229, 57, 53)
            "LIFR" -> Color.rgb(216, 27, 196) // magenta
            else -> Color.rgb(120, 120, 120) // report without a flight category
        }
    }
}
