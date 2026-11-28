// Port of metar-taf-parser src/helpers/*.ts and src/commons/converter.ts (MIT, Alexander Harding),
// plus helpers that reproduce JavaScript semantics (Number(), String.slice, number formatting).
package io.github.wxapp66.wxmap.metartaf

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

// ---- JavaScript semantics -------------------------------------------------------------------

/** Characters matched by JavaScript's `\s`. */
internal const val JS_WS = "[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF]"

private val JS_DECIMAL = Regex("^[+-]?(?:Infinity|(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][+-]?\\d+)?)$")
private val JS_RADIX = Regex("^0([xXoObB])([0-9a-fA-F]+)$")
private val JS_TRIM = Regex("^$JS_WS+|$JS_WS+$")

/** JavaScript `Number(s)` / unary `+s`: "" → 0, non-numeric → NaN. */
internal fun jsNumber(s: String): Double {
    val t = s.replace(JS_TRIM, "")
    if (t.isEmpty()) return 0.0
    JS_RADIX.find(t)?.let { m ->
        val radix = when (m.groupValues[1].lowercase()) { "x" -> 16; "o" -> 8; else -> 2 }
        return m.groupValues[2].toBigIntegerOrNull(radix)?.toDouble() ?: Double.NaN
    }
    if (!JS_DECIMAL.matches(t)) return Double.NaN
    return when (t.trimStart('+', '-')) {
        "Infinity" -> if (t.startsWith("-")) Double.NEGATIVE_INFINITY else Double.POSITIVE_INFINITY
        else -> t.toDouble()
    }
}

/**
 * `+s` where the TypeScript model expects an integer. Where TypeScript would silently produce
 * NaN this throws, so the parse fails with [InvalidWeatherStatementError] instead.
 */
internal fun jsInt(s: String): Int {
    val d = jsNumber(s)
    if (d.isNaN() || d.isInfinite()) throw NumberFormatException("Not a number: \"$s\"")
    return d.toInt()
}

/** Like [jsInt] but returns null instead of throwing (for properties that are optional anyway). */
internal fun jsIntOrNull(s: String): Int? = jsNumber(s).takeUnless { it.isNaN() || it.isInfinite() }?.toInt()

/** JavaScript `String.prototype.slice`. */
internal fun String.jsSlice(start: Int, end: Int = length): String {
    fun clamp(i: Int) = if (i < 0) maxOf(length + i, 0) else minOf(i, length)
    val s = clamp(start); val e = clamp(end)
    return if (s >= e) "" else substring(s, e)
}

/** JavaScript `String(number)` for the values this parser produces. */
internal fun jsNumberToString(n: Number): String = when (n) {
    is Int, is Long -> n.toString()
    else -> {
        val d = n.toDouble()
        when {
            d.isNaN() -> "NaN"
            d.isInfinite() -> if (d > 0) "Infinity" else "-Infinity"
            d == 0.0 -> "0"
            else -> BigDecimal(d.toString()).stripTrailingZeros().toPlainString()
        }
    }
}

/** JavaScript `Number.prototype.toFixed(1)`. */
internal fun Double.toFixed1(): String =
    BigDecimal(this).setScale(1, RoundingMode.HALF_UP).toPlainString().let { if (it == "-0.0") "0.0" else it }

/** `regex.match(input)` group, null when the group did not participate (JS `undefined`). */
internal fun MatchResult.g(i: Int): String? = groups[i]?.value

/** JS truthiness of an optional string: null or "" are falsy. */
internal fun String?.truthy(): Boolean = !this.isNullOrEmpty()

/** Element access that fails the parse like a JavaScript TypeError on `undefined` would. */
internal fun <T> List<T>.req(i: Int): T =
    getOrNull(i) ?: throw IllegalStateException("Unexpected end of input (token $i)")

// ---- helpers.ts --------------------------------------------------------------------------------

/** Split behaving similar to Python's implementation. */
internal fun pySplit(string: String, separator: String, n: Int? = null): List<String> {
    var split = string.split(separator)
    if (separator == " ") split = split.filter { it.isNotEmpty() }
    if (n == null || split.size <= n) return split
    return split.subList(0, n) + split.subList(n, split.size).joinToString(separator)
}

// ---- converter.ts ------------------------------------------------------------------------------

private val CARDINALS = listOf(
    "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE", "S", "SSW", "SW", "WSW", "W", "WNW", "NW", "NNW",
)

fun degreesToCardinal(input: String): String {
    val degrees = jsNumber(input)
    if (degrees.isNaN()) return "VRB"
    val ix = Math.floor((degrees + 11.25) / 22.5).toInt()
    return CARDINALS[((ix % 16) + 16) % 16]
}

fun convertVisibility(input: String): Visibility =
    Visibility(if (input == "9999") ValueIndicator.GreaterThan else null, jsNumber(input), DistanceUnit.Meters)

/** @param input May start with P or M, and must end with SM */
fun convertNauticalMilesVisibility(input: String): Visibility {
    var indicator: ValueIndicator? = null
    var index = 0
    if (input.startsWith("P")) { indicator = ValueIndicator.GreaterThan; index = 1 }
    else if (input.startsWith("M")) { indicator = ValueIndicator.LessThan; index = 1 }
    return Visibility(indicator, convertFractionalAmount(input.jsSlice(index, -2)), DistanceUnit.StatuteMiles)
}

/** Converts fractional and/or whole amounts, e.g. "1/3", "1 1/3" and "1". */
fun convertFractionalAmount(input: String): Double {
    val parts = input.split(" ")
    val whole = parts[0]
    val fraction = parts.getOrNull(1)
    if (fraction.isNullOrEmpty()) return parseFraction(whole)
    return jsNumber(whole) + parseFraction(fraction)
}

private fun parseFraction(input: String): Double {
    val parts = input.split("/")
    val top = parts[0]
    val bottom = parts.getOrNull(1)
    if (bottom.isNullOrEmpty()) return jsNumber(top)
    val q = (jsNumber(top) / jsNumber(bottom)) * 100
    if (q.isNaN() || q.isInfinite()) return q / 100 // JS Math.round passes these through
    return Math.round(q).toDouble() / 100
}

fun convertTemperature(input: String): Double {
    if (input.startsWith("M")) return -jsNumber(pySplit(input, "M").req(1))
    return jsNumber(input)
}

fun convertTemperatureRemarks(sign: String, temperature: String): Double {
    val temp = jsNumber(temperature) / 10
    return if (sign == "0") temp else -temp
}

fun convertPrecipitationAmount(amount: String): Double = jsNumber(amount) / 100

// ---- date.ts -----------------------------------------------------------------------------------

/**
 * Resolves a day-of-month/hour/minute from a report into a full timestamp, choosing the month
 * (previous, same or next relative to [date]) that puts the result closest to [date].
 *
 * @param date Ideally the date the report was issued; any date within ~14 days works.
 */
fun determineReportDate(date: Instant, day: Int?, hour: Int?, minute: Int = 0): Instant {
    if (day == null || hour == null) return date
    val utc = date.atOffset(ZoneOffset.UTC)
    val month = YearMonth.from(utc)
    return listOf(-1L, 0L, 1L)
        .map { offset ->
            // Same overflow behaviour as JS Date.setUTCDate/setUTCHours/setUTCMinutes.
            month.plusMonths(offset).atDay(1).atStartOfDay()
                .plusDays(day - 1L).plusHours(hour.toLong()).plusMinutes(minute.toLong())
                .plusSeconds(utc.second.toLong()).plusNanos(utc.nano.toLong())
                .toInstant(ZoneOffset.UTC)
        }
        .sortedBy { Math.abs(it.toEpochMilli() - date.toEpochMilli()) }
        .first()
}
