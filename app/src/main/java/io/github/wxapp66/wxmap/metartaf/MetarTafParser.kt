// Port of metar-taf-parser src/index.ts (MIT, Alexander Harding).
//
// Kotlin port of https://github.com/aeharding/metar-taf-parser v9.1.3.
//
// Usage:
//   val metar = parseMetar("METAR KDEN 281653Z 28013G20KT 10SM FEW090 16/M03 A3004 RMK AO2")
//   val taf = parseTaf(rawTaf, issued = Instant.now())
//   val forecast = parseTafAsForecast(rawTaf, issued = Instant.now())
//
// Every function throws a ParseError subclass (usually InvalidWeatherStatementError) on bad input.
@file:JvmName("MetarTafParser")

package io.github.wxapp66.wxmap.metartaf

import java.time.Instant

/**
 * Parses a METAR or SPECI. If the text starts with `METAR`/`SPECI` that is set as [Metar.type].
 *
 * @param issued optional date near the report time, used to compute [Metar.issued]
 */
@JvmOverloads
fun parseMetar(rawMetar: String, issued: Instant? = null, locale: Locale = Locales.en): Metar =
    parse(issued) { MetarParser(locale).parse(rawMetar).let { m -> issued?.let { hydrateMetarDates(m, it) } ?: m } }

/**
 * Parses a TAF. Initial conditions are on the returned [Taf]; change groups are in [Taf.trends].
 *
 * @param issued optional date near the issue time; when given, validity start/end dates are set
 */
@JvmOverloads
fun parseTaf(rawTaf: String, issued: Instant? = null, locale: Locale = Locales.en): Taf =
    parse(issued) { TafParser(locale).parse(rawTaf).let { t -> issued?.let { hydrateTafDates(t, it) } ?: t } }

/**
 * Parses a TAF into consecutive [Forecast] periods with start/end dates: easier to display or to
 * query by time (see [getCompositeForecastForDate]).
 */
@JvmOverloads
fun parseTafAsForecast(rawTaf: String, issued: Instant, locale: Locale = Locales.en): ForecastContainer =
    getForecastFromTaf(parseTaf(rawTaf, issued, locale))

private inline fun <T> parse(@Suppress("UNUSED_PARAMETER") issued: Instant?, block: () -> T): T =
    try {
        block()
    } catch (e: ParseError) {
        throw e
    } catch (e: Exception) {
        throw InvalidWeatherStatementError(e)
    }
