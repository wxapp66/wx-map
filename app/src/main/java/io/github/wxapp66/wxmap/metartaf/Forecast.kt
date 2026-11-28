// Port of metar-taf-parser src/dates/*.ts and src/forecast/forecast.ts (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

import java.time.Instant

// ---- Date hydration -----------------------------------------------------------------------------

internal fun hydrateMetarDates(metar: Metar, date: Instant): Metar = metar.apply {
    issued = determineReportDate(date, day, hour, minute ?: 0)
}

private fun hydrateRemarkDates(remarks: List<Remark>, date: Instant) {
    for (r in remarks) if (r is NextForecastByRemark) r.date = determineReportDate(date, r.day, r.hour, r.minute)
}

internal fun hydrateTafDates(taf: Taf, date: Instant): Taf = taf.apply {
    val issued = determineReportDate(date, day, hour, minute ?: 0)
    this.issued = issued
    validity.start = determineReportDate(issued, validity.startDay, validity.startHour)
    validity.end = determineReportDate(issued, validity.endDay, validity.endHour)
    minTemperature?.let { it.date = determineReportDate(issued, it.day, it.hour) }
    maxTemperature?.let { it.date = determineReportDate(issued, it.day, it.hour) }
    for (trend in trends) {
        hydrateRemarkDates(trend.remarks, issued)
        val v = trend.validity
        if (trend.type == WeatherChangeType.FM) {
            v.start = determineReportDate(issued, v.startDay, v.startHour, v.startMinutes ?: 0)
        } else {
            v.start = determineReportDate(issued, v.startDay, v.startHour)
            v.end = determineReportDate(issued, v.endDay, v.endHour)
        }
    }
    hydrateRemarkDates(remarks, issued)
}

// ---- Forecast abstraction -----------------------------------------------------------------------

/**
 * One period of a TAF with explicit [start]/[end]. The initial conditions (first line of the TAF)
 * have a null [type]. BECMG periods also have [by]: when the transition is expected to finish.
 * BECMG periods are hydrated with conditions carried over from the previous period.
 */
class Forecast(
    var type: WeatherChangeType?,
    var raw: String,
    var start: Instant,
    var end: Instant,
) : AbstractWeatherContainer(), TafGroups {
    var by: Instant? = null
    var probability: Int? = null
    override var turbulence: MutableList<Turbulence>? = null
    override var icing: MutableList<Icing>? = null

    internal fun copyConditionsFrom(c: AbstractWeatherContainer) {
        wind = c.wind; visibility = c.visibility; verticalVisibility = c.verticalVisibility
        windShear = c.windShear; cavok = c.cavok; remark = c.remark; remarks = c.remarks
        clouds = c.clouds; weatherConditions = c.weatherConditions
        amendment = c.amendment; auto = c.auto; canceled = c.canceled; corrected = c.corrected; nil = c.nil
    }
}

/** A TAF as a list of [Forecast] periods. */
class ForecastContainer(
    val station: String,
    val issued: Instant,
    val start: Instant,
    val end: Instant,
    val message: String,
    val forecast: List<Forecast>,
) {
    var day: Int? = null
    var hour: Int? = null
    var minute: Int? = null
    var amendment = false
    var auto = false
    var canceled = false
    var corrected = false
    var nil = false
    var maxTemperature: Temperature? = null
    var minTemperature: Temperature? = null
    var turbulence: MutableList<Turbulence>? = null
    var icing: MutableList<Icing>? = null
}

/** Prevailing conditions (initial, FM or BECMG) plus any TEMPO/INTER/PROB periods in effect. */
class CompositeForecast(val prevailing: Forecast, val supplemental: List<Forecast>)

internal fun getForecastFromTaf(taf: Taf): ForecastContainer {
    val issued = taf.issued ?: throw UnexpectedParseError("TAF must be dated")
    val reportEnd = taf.validity.end!!
    val container = ForecastContainer(
        station = taf.station,
        issued = issued,
        start = determineReportDate(issued, taf.validity.startDay, taf.validity.startHour),
        end = determineReportDate(issued, taf.validity.endDay, taf.validity.endHour),
        message = taf.message,
        forecast = hydrateEndDates(taf, reportEnd),
    )
    container.day = taf.day; container.hour = taf.hour; container.minute = taf.minute
    container.amendment = taf.amendment; container.auto = taf.auto; container.canceled = taf.canceled
    container.corrected = taf.corrected; container.nil = taf.nil
    container.maxTemperature = taf.maxTemperature; container.minTemperature = taf.minTemperature
    container.turbulence = taf.turbulence; container.icing = taf.icing
    return container
}

/** FM, BECMG and the initial conditions last until the next such period. */
private fun hasImplicitEnd(type: WeatherChangeType?) =
    type == WeatherChangeType.FM || type == WeatherChangeType.BECMG || type == null

/** A TAF trend, or the TAF's initial conditions treated like a FM (type null). */
private class Period(val container: AbstractWeatherContainer, val type: WeatherChangeType?, val raw: String,
                     val start: Instant, val end: Instant?, val probability: Int?,
                     val turbulence: MutableList<Turbulence>?, val icing: MutableList<Icing>?)

private fun hydrateEndDates(taf: Taf, reportEnd: Instant): List<Forecast> {
    val periods = ArrayList<Period>()
    // The initial conditions: flags of the TAF itself are not part of the forecast period
    val initial = object : AbstractWeatherContainer() {}.also {
        it.wind = taf.wind; it.visibility = taf.visibility; it.verticalVisibility = taf.verticalVisibility
        it.windShear = taf.windShear; it.cavok = taf.cavok; it.remark = taf.remark; it.remarks = taf.remarks
        it.clouds = taf.clouds; it.weatherConditions = taf.weatherConditions
    }
    periods += Period(initial, null, taf.initialRaw, taf.validity.start!!, null, null, taf.turbulence, taf.icing)
    for (t in taf.trends) {
        periods += Period(t, t.type, t.raw, t.validity.start!!, t.validity.end, t.probability, t.turbulence, t.icing)
    }

    fun findNext(index: Int): Period? = (index until periods.size).firstOrNull { hasImplicitEnd(periods[it].type) }?.let { periods[it] }

    fun toForecast(p: Period, end: Instant) = Forecast(p.type, p.raw, p.start, end).apply {
        copyConditionsFrom(p.container)
        probability = p.probability; turbulence = p.turbulence; icing = p.icing
    }

    val forecasts = ArrayList<Forecast>()
    var previous: Forecast? = null
    for (i in periods.indices) {
        val p = periods[i]
        if (!hasImplicitEnd(p.type)) {
            // TEMPO / INTER / PROB always have an explicit end
            forecasts += toForecast(p, p.end!!)
            continue
        }
        val next = findNext(i + 1)
        val forecast = toForecast(p, next?.start ?: reportEnd)
        if (p.type == WeatherChangeType.BECMG) forecast.by = p.end
        hydrateWithPreviousContextIfNeeded(forecast, previous)
        forecasts += forecast
        previous = forecast
    }
    return forecasts
}

/** BECMG periods inherit the conditions they do not change from the previous period. */
private fun hydrateWithPreviousContextIfNeeded(forecast: Forecast, context: Forecast?) {
    if (forecast.type != WeatherChangeType.BECMG || context == null) return
    // Remarks are not carried over. Vertical visibility is not carried over if clouds exist.
    val keepVerticalVisibility = forecast.clouds.isEmpty()
    // CAVOK does not propagate if anything other than wind changes
    val keepCavok = !(forecast.clouds.isNotEmpty() || (forecast.verticalVisibility ?: 0) != 0 ||
        forecast.weatherConditions.isNotEmpty() || forecast.visibility != null)

    if (forecast.wind == null) forecast.wind = context.wind
    if (forecast.visibility == null) forecast.visibility = context.visibility
    if (forecast.verticalVisibility == null && keepVerticalVisibility) forecast.verticalVisibility = context.verticalVisibility
    if (forecast.windShear == null) forecast.windShear = context.windShear
    if (!forecast.cavok && keepCavok) forecast.cavok = context.cavok
    if (forecast.probability == null) forecast.probability = context.probability
    if (forecast.turbulence == null) forecast.turbulence = context.turbulence
    if (forecast.icing == null) forecast.icing = context.icing
    if (!forecast.amendment) forecast.amendment = context.amendment
    if (!forecast.auto) forecast.auto = context.auto
    if (!forecast.canceled) forecast.canceled = context.canceled
    if (!forecast.corrected) forecast.corrected = context.corrected
    if (!forecast.nil) forecast.nil = context.nil
    if (forecast.clouds.isEmpty()) forecast.clouds = context.clouds
    if (forecast.weatherConditions.isEmpty()) forecast.weatherConditions = context.weatherConditions
}

/**
 * All conditions relevant at [date]: the prevailing period plus supplemental TEMPO/INTER/PROB
 * periods in effect. Experimental in the TypeScript library.
 *
 * @throws TimestampOutOfBoundsError if [date] is outside the TAF validity
 */
fun getCompositeForecastForDate(date: Instant, container: ForecastContainer): CompositeForecast {
    if (date < container.start || date >= container.end) {
        throw TimestampOutOfBoundsError("Provided timestamp is outside the report validity period")
    }
    var prevailing: Forecast? = null
    val supplemental = ArrayList<Forecast>()
    for (f in container.forecast) {
        if (hasImplicitEnd(f.type) && f.start <= date) prevailing = f
        if (!hasImplicitEnd(f.type) && f.end > date && f.start <= date) supplemental += f
    }
    return CompositeForecast(prevailing ?: throw UnexpectedParseError("Unable to find trend for date"), supplemental)
}
