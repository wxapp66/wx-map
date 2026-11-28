// Port of metar-taf-parser src/parser/parser.ts (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

private fun isStation(stationString: String): Boolean = stationString.length == 4

private class DeliveryTime(val day: Int, val hour: Int, val minute: Int)

/** Parses the delivery time (ddhhmmZ); null if not numeric. */
private fun parseDeliveryTime(timeString: String): DeliveryTime? {
    val day = jsNumber(timeString.jsSlice(0, 2))
    val hour = jsNumber(timeString.jsSlice(2, 4))
    val minute = jsNumber(timeString.jsSlice(4, 6))
    if (day.isNaN() || hour.isNaN() || minute.isNaN()) return null
    return DeliveryTime(day.toInt(), hour.toInt(), minute.toInt())
}

private val FLAG_TOKENS = setOf("AMD", "AUTO", "CNL", "COR", "NIL")

private fun findFlags(flag: String?): Flags? {
    if (flag == null || flag !in FLAG_TOKENS) return null
    return Flags().apply {
        when (flag) {
            "AMD" -> amendment = true
            "AUTO" -> auto = true
            "CNL" -> canceled = true
            "COR" -> corrected = true
            "NIL" -> nil = true
        }
    }
}

private fun parseFlags(container: AbstractWeatherContainer, flag: String): Boolean {
    val flags = findFlags(flag) ?: return false
    container.applyFlags(flags)
    return true
}

/** Parses the remark tokens following RMK at [index] into [container]. */
private fun parseRemark(container: AbstractWeatherContainer, line: List<String>, index: Int, locale: Locale) {
    val remarks = RemarkParser(locale).parse(line.drop(index + 1).joinToString(" "))
    container.remarks = remarks
    container.remark = remarks.joinToString(" ") { if (it.description.truthy()) it.description!! else it.raw }
}

/** Parses a TAF max/min temperature group such as `TX25/2818Z` or `TNM02/2906Z`. */
fun parseTemperature(input: String): Temperature {
    val parts = pySplit(input, "/")
    val temperature = convertTemperature(parts[0].jsSlice(2))
    if (temperature.isNaN() || temperature.isInfinite()) throw NumberFormatException("Bad temperature: $input")
    val time = parts.req(1)
    return Temperature(temperature.toInt(), jsInt(time.jsSlice(0, 2)), jsInt(time.jsSlice(2, 4)))
}

/** Parses a validity such as `2818/2924`. */
fun parseValidity(input: String): Validity {
    val parts = pySplit(input, "/")
    val end = parts.req(1)
    return Validity(
        jsInt(parts[0].jsSlice(0, 2)), jsInt(parts[0].jsSlice(2)), jsInt(end.jsSlice(0, 2)), jsInt(end.jsSlice(2)),
    )
}

/** Parses the validity of a FROM trend, e.g. `FM281800`. */
private fun parseFromValidity(input: String) = TafTrendValidity(
    startDay = jsInt(input.jsSlice(2, 4)),
    startHour = jsInt(input.jsSlice(4, 6)),
    startMinutes = jsInt(input.jsSlice(6, 8)),
)

/** Base parser shared by METAR and TAF parsing. */
abstract class AbstractParser(protected val locale: Locale) {
    protected val FM = "FM"
    protected val TEMPO = "TEMPO"
    protected val INTER = "INTER"
    protected val BECMG = "BECMG"
    protected val RMK = "RMK"

    private companion object {
        val TOKENIZE_REGEX = Regex("$JS_WS((?=\\d/\\dSM)(?<!$JS_WS(P|M)?\\d$JS_WS)|(?!\\d/\\dSM))|=")
        val INTENSITY_REGEX = Regex("^(-|\\+|VC)")
        const val CAVOK = "CAVOK"
        val commonSupplier = CommonCommandSupplier()
        val phenomenonRegexes = Phenomenon.entries.associateWith { Regex("^/?${it.code}") }
    }

    /** Parses a weather condition token such as `-SHRA`; null if it is not one. */
    fun parseWeatherCondition(token: String): WeatherCondition? {
        var input = token
        var intensity: Intensity? = null
        INTENSITY_REGEX.find(input)?.value?.takeIf { it.isNotEmpty() }?.let { match ->
            intensity = enumOf<Intensity>(match)
            input = input.substring(match.length)
        }

        var descriptive: Descriptive? = null
        for (d in Descriptive.entries) {
            if (input.startsWith(d.code)) {
                descriptive = d
                input = input.substring(d.code.length)
                break
            }
        }

        val condition = WeatherCondition(intensity, descriptive)
        val phenomenons = Phenomenon.entries
        var i = 0
        while (i < phenomenons.size) {
            val p = phenomenons[i]
            // Thunderstorm as descriptive should not be added as a phenomenon
            if (descriptive?.code == p.code) { i++; continue }
            // Phenomenons can be separated with a slash
            val match = phenomenonRegexes.getValue(p).find(input)?.value
            if (!match.isNullOrEmpty()) {
                condition.phenomenons.add(p)
                input = input.substring(match.length)
                i = 0 // restart the search for an additional phenomenon
                continue
            }
            i++
        }

        // If anything is left unparsed, it's not a valid weather condition
        if (input.replace("/", "").isNotEmpty()) return null
        return condition
    }

    /** Splits a report into tokens (keeps e.g. `1 1/2SM` together). */
    fun tokenize(input: String): List<String> = input.split(TOKENIZE_REGEX).filter { it.isNotEmpty() }

    /** Parsing common to METARs, TAFs and trends. Returns true if the token was understood. */
    fun generalParse(container: AbstractWeatherContainer, input: String): Boolean {
        if (input == CAVOK) {
            container.cavok = true
            container.visibility = Visibility(ValueIndicator.GreaterThan, 9999.0, DistanceUnit.Meters)
            return true
        }

        val condition = parseWeatherCondition(input)
        if (condition != null && condition.isValid()) {
            container.weatherConditions.add(condition)
            return true
        }

        val command = commonSupplier.get(input) ?: return false
        return try {
            command.execute(container, input)
        } catch (e: CommandExecutionError) {
            false
        }
    }
}

class MetarParser(locale: Locale) : AbstractParser(locale) {
    private val AT = "AT"
    private val TL = "TL"
    private val commandSupplier = MetarCommandSupplier()

    /** Parses a METAR trend starting at [index]; returns the index of the last token consumed. */
    private fun parseTrend(index: Int, trend: MetarTrend, parts: List<String>): Int {
        var i = index + 1
        while (i < parts.size && parts[i] != TEMPO && parts[i] != INTER && parts[i] != BECMG && parts[i] != RMK) {
            val p = parts[i]
            if (p.startsWith(FM) || p.startsWith(TL) || p.startsWith(AT)) {
                trend.times.add(
                    MetarTrendTime(enumOf(p.jsSlice(0, 2)), jsInt(p.jsSlice(2, 4)), jsInt(p.jsSlice(4, 6))),
                )
            } else {
                generalParse(trend, p)
            }
            i++
        }
        return i - 1
    }

    fun parse(input: String): Metar {
        val tokens = tokenize(input)
        var index = 0

        val type = enumOrNull<MetarType>(tokens.getOrNull(index))
        if (type != null) index++

        // Only parse flag if it precedes the station identifier
        var flags: Flags? = null
        if (isStation(tokens.req(index + 1))) {
            flags = findFlags(tokens[index])
            if (flags != null) index++
        }

        val metar = Metar()
        metar.type = type
        metar.station = tokens.req(index)
        parseDeliveryTime(tokens.req(index + 1))?.let { metar.day = it.day; metar.hour = it.hour; metar.minute = it.minute }
        flags?.let { metar.applyFlags(it) }
        metar.message = input

        index += 2
        while (index < tokens.size) {
            val token = tokens[index]
            if (!generalParse(metar, token) && !parseFlags(metar, token)) {
                if (token == "NOSIG") {
                    metar.nosig = true
                } else if (token == TEMPO || token == INTER || token == BECMG) {
                    val startIndex = index
                    val trend = MetarTrend(enumOf(token))
                    index = parseTrend(index, trend, tokens)
                    trend.raw = tokens.subList(startIndex, index + 1).joinToString(" ")
                    metar.trends.add(trend)
                } else if (token == RMK) {
                    parseRemark(metar, tokens, index, locale)
                    break
                } else {
                    commandSupplier.get(token)?.execute(metar, token)
                }
            }
            index++
        }
        return metar
    }
}

class TafParser(locale: Locale) : AbstractParser(locale) {
    private val TAF = "TAF"
    private val PROB = "PROB"
    private val TX = "TX"
    private val TN = "TN"
    private val commandSupplier = TafCommandSupplier()
    private val validityPattern = Regex("^\\d{4}/\\d{4}\\z")
    private val partialPattern = Regex("^PART (\\d) OF (\\d) ")

    /** TAFs beginning `PART x OF y` (NOAA cycle files) are incomplete and not supported. */
    private fun throwIfPartial(input: String) {
        val m = partialPattern.find(input) ?: return
        throw PartialWeatherStatementError(m.value.trim(), jsInt(m.g(1)!!), jsInt(m.g(2)!!))
    }

    /** TAF messages can be formatted poorly; attempt to handle those situations gracefully. */
    private fun parseMessageStart(input: List<String>): Pair<Int, Flags> {
        var index = 0
        if (input.getOrNull(index) == TAF) index += 1
        if (input.getOrNull(index + 1) == TAF) index += 2
        val flags1 = findFlags(input.getOrNull(index))
        if (flags1 != null) index += 1
        if (input.getOrNull(index) == TAF) index += 1
        val flags2 = findFlags(input.getOrNull(index))
        if (flags2 != null) index += 1
        return index to Flags().merge(flags1).merge(flags2)
    }

    fun parse(input: String): Taf {
        throwIfPartial(input)
        val lines = extractLinesTokens(input)
        val first = lines[0]

        var (index, flags) = parseMessageStart(first)
        val station = first.getOrNull(index)
        index += 1
        val time = parseDeliveryTime(first.req(index))
        if (time != null) index += 1
        val validity = parseValidity(first.req(index))

        val taf = Taf()
        taf.station = station ?: throw IllegalStateException("No station")
        taf.applyFlags(flags)
        time?.let { taf.day = it.day; taf.hour = it.hour; taf.minute = it.minute }
        taf.validity = validity
        taf.message = input
        taf.initialRaw = first.joinToString(" ")

        for (i in index + 1 until first.size) {
            val token = first[i]
            val tafCommand = commandSupplier.get(token)
            if (token == RMK) {
                parseRemark(taf, first, i, locale)
                break
            } else if (tafCommand != null) {
                tafCommand.execute(taf, token)
            } else {
                generalParse(taf, token)
                parseFlags(taf, token)
            }
        }

        // EU countries have min/max in the first line, US military bases in the last line
        val minMaxLines = mutableListOf(first.drop(index + 1))
        if (lines.size > 1) minMaxLines.add(lines.last())
        parseMaxMinTemperatures(taf, minMaxLines)

        for (i in 1 until lines.size) parseLine(taf, lines[i])
        return taf
    }

    private fun parseMaxMinTemperatures(taf: Taf, lines: List<List<String>>) {
        for (line in lines) {
            for (token in line) {
                if (token == RMK) break
                else if (token.startsWith(TX)) taf.maxTemperature = parseTemperature(token)
                else if (token.startsWith(TN)) taf.minTemperature = parseTemperature(token)
            }
        }
    }

    /** Splits the message into lines (one per change group), each tokenized. */
    fun extractLinesTokens(tafCode: String): List<List<String>> {
        val singleLine = tafCode.replace("\n", " ")
        val cleanLine = singleLine.replace(Regex("$JS_WS{2,}"), " ")
        val lines = cleanLine
            .replace(Regex("$JS_WS(?=PROB\\d{2}$JS_WS(?=TEMPO|INTER)|TEMPO|INTER|BECMG|FM(?![A-Z]{2}$JS_WS)|PROB)"), "\n")
            .split("\n")
            .toMutableList()

        // Join a lone "PROBxx" line with a following TEMPO/INTER line
        val probOnly = Regex("^PROB\\d{2}\\z")
        val tempoOrInter = Regex("^TEMPO|INTER")
        var i = 0
        while (i < lines.size) {
            val next = lines.getOrNull(i + 1) ?: "undefined"
            if (probOnly.containsMatchIn(lines[i]) && tempoOrInter.containsMatchIn(next)) {
                val joined = "${lines[i]} $next"
                lines.removeAt(i)
                if (i < lines.size) lines.removeAt(i)
                lines.add(i, joined)
            }
            i++
        }
        return lines.map { tokenize(it) }
    }

    /** Parses one change-group line and appends the trend to [taf]. */
    private fun parseLine(taf: Taf, lineTokens: List<String>) {
        var index = 1
        val head = lineTokens.req(0)
        val raw = lineTokens.joinToString(" ")
        val trend: TafTrend

        if (head.startsWith(FM)) {
            trend = TafTrend(WeatherChangeType.FM, parseFromValidity(head), raw)
        } else if (head.startsWith(PROB)) {
            val validity = findLineValidity(index, lineTokens) ?: return
            val second = lineTokens.getOrNull(1)
            if (lineTokens.size > 1 && (second == TEMPO || second == INTER)) {
                trend = TafTrend(enumOf(second), validity, raw)
                index = 2
            } else {
                trend = TafTrend(WeatherChangeType.PROB, validity, raw)
            }
            trend.probability = jsInt(head.jsSlice(4))
        } else {
            val validity = findLineValidity(index, lineTokens) ?: return
            trend = TafTrend(enumOf(head), validity, raw)
        }

        parseTrend(index, lineTokens, trend)
        taf.trends.add(trend)
    }

    /** Finds the (last) non-FM validity in a line. */
    private fun findLineValidity(index: Int, line: List<String>): TafTrendValidity? {
        var validity: TafTrendValidity? = null
        for (i in index until line.size) {
            if (validityPattern.containsMatchIn(line[i])) {
                val v = parseValidity(line[i])
                validity = TafTrendValidity(v.startDay, v.startHour, null, v.endDay, v.endHour)
            }
        }
        return validity
    }

    private fun parseTrend(index: Int, line: List<String>, trend: TafTrend) {
        for (i in index until line.size) {
            val token = line[i]
            val tafCommand = commandSupplier.get(token)
            if (token == RMK) {
                parseRemark(trend, line, i, locale)
                break
            } else if (validityPattern.containsMatchIn(token)) {
                continue // already parsed
            } else if (tafCommand != null) {
                tafCommand.execute(trend, token)
            } else {
                generalParse(trend, token)
            }
        }
    }
}

class RemarkParser(locale: Locale) {
    private val supplier = RemarkCommandSupplier(locale)

    fun parse(code: String): MutableList<Remark> {
        var rmkStr = code
        val remarks = mutableListOf<Remark>()
        while (rmkStr.isNotEmpty()) {
            rmkStr = try {
                supplier.get(rmkStr).execute(rmkStr, remarks)
            } catch (e: CommandExecutionError) {
                supplier.defaultCommand.execute(rmkStr, remarks)
            }
        }
        return remarks
    }
}
