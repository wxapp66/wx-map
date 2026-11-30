package io.github.wxapp66.wxmap

import io.github.wxapp66.wxmap.metartaf.AbstractWeatherContainer
import io.github.wxapp66.wxmap.metartaf.AltimeterUnit
import io.github.wxapp66.wxmap.metartaf.Cloud
import io.github.wxapp66.wxmap.metartaf.CloudQuantity
import io.github.wxapp66.wxmap.metartaf.Descriptive
import io.github.wxapp66.wxmap.metartaf.DistanceUnit
import io.github.wxapp66.wxmap.metartaf.Forecast
import io.github.wxapp66.wxmap.metartaf.Intensity
import io.github.wxapp66.wxmap.metartaf.Locales
import io.github.wxapp66.wxmap.metartaf.Metar
import io.github.wxapp66.wxmap.metartaf.SpeedUnit
import io.github.wxapp66.wxmap.metartaf.ValueIndicator
import io.github.wxapp66.wxmap.metartaf.Visibility
import io.github.wxapp66.wxmap.metartaf.WeatherChangeType
import io.github.wxapp66.wxmap.metartaf.WeatherCondition
import io.github.wxapp66.wxmap.metartaf.Wind
import io.github.wxapp66.wxmap.metartaf.WindShear
import io.github.wxapp66.wxmap.metartaf.parseMetar
import io.github.wxapp66.wxmap.metartaf.parseTafAsForecast
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** A decoded line: an optional bold [label] followed by [text]. */
class DecodedLine(val label: String?, val text: String)

/** Turns raw METAR/TAF text into short plain-English lines for the station popup. */
object WeatherDecoder {

    private val en = Locales.en

    /** Decoded METAR lines, or null if the report can't be parsed. */
    fun decodeMetar(raw: String, flightCategory: String?, obsTimeEpoch: Long, now: Instant = Instant.now()): List<DecodedLine>? {
        val m = runCatching { parseMetar(raw, now) }.getOrNull() ?: return null
        val lines = ArrayList<DecodedLine>()

        val observed = if (obsTimeEpoch > 0) Instant.ofEpochSecond(obsTimeEpoch) else m.issued
        if (observed != null) {
            val ageMin = (now.epochSecond - observed.epochSecond) / 60
            val cat = flightCategory?.let { " · $it" } ?: ""
            lines += DecodedLine("Observed", "${time(observed, withDay = true)} ($ageMin min ago)$cat")
        }
        if (m.auto) lines += DecodedLine(null, "Automated observation")
        if (flightCategory == null) {
            val missing = listOfNotNull(
                "visibility".takeIf { m.visibility == null && !m.cavok },
                "sky condition".takeIf { m.clouds.isEmpty() && m.verticalVisibility == null && !m.cavok },
            )
            val why = if (missing.isEmpty()) "" else " (no ${missing.joinToString(" or ")} reported)"
            lines += DecodedLine("Flight category", "unknown$why")
        }

        m.wind?.let { lines += DecodedLine("Wind", wind(it)) }
        visibilityText(m)?.let { lines += DecodedLine("Visibility", it) }
        if (m.weatherConditions.isNotEmpty()) {
            lines += DecodedLine("Weather", m.weatherConditions.joinToString(", ") { weather(it) })
        }
        skyText(m)?.let { lines += DecodedLine("Sky", it) }
        if (m.temperature != null) {
            val dew = m.dewPoint?.let { ", dew point ${celsius(it)}" } ?: ""
            lines += DecodedLine("Temperature", celsius(m.temperature!!) + dew)
        }
        m.altimeter?.let {
            lines += DecodedLine(
                "Altimeter",
                if (it.unit == AltimeterUnit.InHg) "%.2f inHg".format(Locale.US, it.value) else "${it.value.roundToInt()} hPa",
            )
        }
        m.windShear?.let { lines += DecodedLine("Wind shear", windShear(it)) }
        val remarks = m.remarks.mapNotNull { r -> r.description?.takeIf { it.isNotBlank() } }
        if (remarks.isNotEmpty()) lines += DecodedLine("Remarks", remarks.joinToString("; ") { it.trim().trimEnd('.') })
        return lines
    }

    /**
     * Decoded TAF: one line per forecast period, or null if the report can't be parsed.
     * Times are shown in [zone] (the device's time zone by default), in 12- or 24-hour format.
     */
    fun decodeTaf(
        raw: String,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        use24Hour: Boolean = false,
    ): List<DecodedLine>? {
        val f = runCatching { parseTafAsForecast(raw, now) }.getOrNull() ?: return null
        val clock = LocalClock(zone, use24Hour)
        val lines = ArrayList<DecodedLine>()
        val amended = if (f.amendment) " (amended)" else ""
        lines += DecodedLine(
            "Forecast",
            "issued ${clock.time(f.issued, withDay = true)}$amended, " +
                "valid ${clock.range(f.start, f.end)} (${clock.zoneName(f.start)})",
        )
        for (p in f.forecast) {
            val conditions = conditions(p).ifEmpty { "no change" }
            lines += DecodedLine(periodLabel(p, clock), conditions)
        }
        return lines
    }

    // ---- Periods -------------------------------------------------------------------------------

    private fun periodLabel(p: Forecast, clock: LocalClock): String {
        val prob = p.probability?.let { "$it% chance " } ?: ""
        return when (p.type) {
            null, WeatherChangeType.FM -> clock.range(p.start, p.end)
            WeatherChangeType.BECMG -> "Becoming ${clock.range(p.start, p.by ?: p.end)}"
            WeatherChangeType.TEMPO -> "${prob}Temporarily ${clock.range(p.start, p.end)}".replaceFirstChar { it.uppercase() }
            WeatherChangeType.INTER -> "${prob}Intermittently ${clock.range(p.start, p.end)}".replaceFirstChar { it.uppercase() }
            WeatherChangeType.PROB -> "$prob${clock.range(p.start, p.end)}".replaceFirstChar { it.uppercase() }
        }
    }

    private fun conditions(c: AbstractWeatherContainer): String {
        val parts = ArrayList<String>()
        c.wind?.let { parts += "wind ${wind(it)}" }
        visibilityText(c)?.let { parts += "visibility $it" }
        c.weatherConditions.forEach { parts += weather(it) }
        skyText(c)?.let { parts += it }
        c.windShear?.let { parts += "wind shear ${windShear(it)}" }
        return parts.joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    // ---- Elements ------------------------------------------------------------------------------

    private fun wind(w: Wind): String {
        val unit = unit(w.unit)
        if (w.speed == 0 && (w.degrees ?: 0) == 0) return "calm"
        val dir = w.degrees?.let { "%03d°".format(it) } ?: "variable"
        val gust = w.gust?.let { ", gusting $it $unit" } ?: ""
        val varying = if (w.minVariation != null && w.maxVariation != null) {
            " (varying %03d°–%03d°)".format(w.minVariation, w.maxVariation)
        } else ""
        return "$dir at ${w.speed} $unit$gust$varying"
    }

    private fun windShear(ws: WindShear): String {
        val dir = ws.degrees?.let { "%03d°".format(it) } ?: "variable"
        return "at ${feet(ws.height)}: $dir at ${ws.speed} ${unit(ws.unit)}"
    }

    private fun unit(u: SpeedUnit) = when (u) {
        SpeedUnit.Knot -> "kt"
        SpeedUnit.MetersPerSecond -> "m/s"
        SpeedUnit.KilometersPerHour -> "km/h"
    }

    private fun visibilityText(c: AbstractWeatherContainer): String? {
        if (c.cavok) return "10 km or more, no significant cloud or weather (CAVOK)"
        return c.visibility?.let { visibility(it) }
    }

    private fun visibility(v: Visibility): String {
        val prefix = when (v.indicator) {
            ValueIndicator.GreaterThan -> "more than "
            ValueIndicator.LessThan -> "less than "
            null -> ""
        }
        return if (v.unit == DistanceUnit.StatuteMiles) {
            val n = fraction(v.value)
            "$prefix$n ${if (v.value > 1) "miles" else "mile"}"
        } else if (v.value >= 9999) {
            "10 km or more"
        } else if (v.value >= 5000) {
            "$prefix${"%.0f".format(Locale.US, v.value / 1000)} km"
        } else {
            "$prefix${"%,d".format(Locale.US, v.value.roundToInt())} m"
        }
    }

    /** 1.5 → "1 1/2"; the parser rounds fractions to 2 decimals. */
    private fun fraction(value: Double): String {
        val whole = floor(value).toInt()
        val rest = value - whole
        if (rest < 0.005) return whole.toString()
        val f = (1..15).flatMap { n -> listOf(2, 4, 8, 16).filter { n < it }.map { d -> n to d } }
            .firstOrNull { (n, d) -> abs(n.toDouble() / d - rest) < 0.006 }
            ?.let { (n, d) -> "$n/$d" } ?: return "%.2f".format(Locale.US, value)
        return if (whole == 0) f else "$whole $f"
    }

    private fun weather(w: WeatherCondition): String {
        val phen = w.phenomenons.map { en["Phenomenon.${it.code}"] ?: it.code }
        var text = when (w.descriptive) {
            Descriptive.SHOWERS -> if (phen.isEmpty()) "showers" else "${phen.joinToString(" and ")} showers"
            Descriptive.THUNDERSTORM -> if (phen.isEmpty()) "thunderstorm" else "thunderstorm with ${phen.joinToString(" and ")}"
            Descriptive.PATCHES -> "patches of ${phen.joinToString(" and ")}"
            null -> phen.joinToString(" and ")
            else -> "${en["Descriptive.${w.descriptive!!.code}"] ?: ""} ${phen.joinToString(" and ")}".trim()
        }
        text = when (w.intensity) {
            Intensity.LIGHT -> "light $text"
            Intensity.HEAVY -> "heavy $text"
            Intensity.IN_VICINITY -> "$text in the vicinity"
            null -> text
        }
        return text
    }

    private fun skyText(c: AbstractWeatherContainer): String? {
        c.verticalVisibility?.let { return "obscured, vertical visibility ${feet(it)}" }
        if (c.clouds.isEmpty()) return null
        val ceiling = c.clouds.firstOrNull { (it.quantity == CloudQuantity.BKN || it.quantity == CloudQuantity.OVC) && it.height != null }
        return c.clouds.joinToString(", ") { cloud(it, it === ceiling) }
    }

    private fun cloud(cl: Cloud, isCeiling: Boolean): String {
        val quantity = when (cl.quantity) {
            CloudQuantity.SKC -> return "clear"
            CloudQuantity.NSC -> return "no significant cloud"
            CloudQuantity.FEW -> "few"
            CloudQuantity.SCT -> "scattered"
            CloudQuantity.BKN -> "broken"
            CloudQuantity.OVC -> "overcast"
        }
        val height = cl.height?.let { " at ${feet(it)}" } ?: ""
        val type = cl.type?.let { " ${(en["CloudType.${it.code}"] ?: it.code).lowercase()}" } ?: ""
        val ceiling = if (isCeiling) " (ceiling)" else ""
        return "$quantity$type$height$ceiling"
    }

    private fun feet(ft: Int) = "%,d ft".format(Locale.US, ft)

    private fun celsius(c: Int) = "$c°C (${(c * 9.0 / 5 + 32).roundToInt()}°F)"

    // ---- Times (UTC, for the METAR) ---------------------------------------------------------------------------

    private val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.US).withZone(ZoneOffset.UTC)

    private fun hhmm(t: Instant): String {
        val z = t.atOffset(ZoneOffset.UTC)
        return if (z.minute == 0) "%02dZ".format(z.hour) else "%02d%02dZ".format(z.hour, z.minute)
    }

    private fun time(t: Instant, withDay: Boolean) = if (withDay) "${dayFmt.format(t)} ${hhmm(t)}" else hhmm(t)

    // ---- Times (local) -------------------------------------------------------------------------

    /** Formats times in a local [zone]: "Sat 1 PM–4 PM", "Sat 11:30 PM–Sun 2 AM" or "Sat 13:00–16:00". */
    class LocalClock(private val zone: ZoneId, private val use24Hour: Boolean) {
        private val day = DateTimeFormatter.ofPattern("EEE", Locale.US).withZone(zone)
        private val zoneFmt = DateTimeFormatter.ofPattern("zzz", Locale.US).withZone(zone)

        private fun clock(t: Instant): String {
            val z = t.atZone(zone)
            if (use24Hour) return "%02d:%02d".format(Locale.US, z.hour, z.minute)
            val h = if (z.hour % 12 == 0) 12 else z.hour % 12
            val ampm = if (z.hour < 12) "AM" else "PM"
            return if (z.minute == 0) "$h $ampm" else "$h:%02d $ampm".format(Locale.US, z.minute)
        }

        fun time(t: Instant, withDay: Boolean) = if (withDay) "${day.format(t)} ${clock(t)}" else clock(t)

        /** Day shown on the end time only when it differs from the start day. */
        fun range(start: Instant, end: Instant): String {
            val sameDay = start.atZone(zone).toLocalDate() == end.atZone(zone).toLocalDate()
            return "${time(start, true)}–${time(end, !sameDay)}"
        }

        /** Short zone name at [t], e.g. "PST" or "PDT". */
        fun zoneName(t: Instant): String = zoneFmt.format(t)
    }
}
