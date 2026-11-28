package io.github.wxapp66.wxmap.metartaf

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/**
 * Runs a cases file produced for the TypeScript reference implementation through the Kotlin port
 * and writes the results (same format as the reference) for external comparison.
 *
 * Enabled only when METARTAF_CASES and METARTAF_OUT environment variables are set.
 */
class ReferenceComparisonTest {
    @Test
    fun runCases() {
        val casesPath = System.getenv("METARTAF_CASES")
        val outPath = System.getenv("METARTAF_OUT")
        assumeTrue(casesPath != null && outPath != null)
        val cases = JSONArray(File(casesPath!!).readText())
        val out = JSONArray()
        for (i in 0 until cases.length()) out.put(CaseRunner.run(cases.getJSONObject(i)))
        File(outPath!!).writeText(out.toString())
    }
}

/** Executes one case object ({op, input, issued?, locale?}) and returns {result} or {error}. */
object CaseRunner {
    fun run(c: JSONObject): JSONObject = try {
        JSONObject().put("result", JsonOut.toJson(execute(c)))
    } catch (e: Exception) {
        JSONObject().put("error", e.javaClass.simpleName)
    }

    private fun execute(c: JSONObject): Any? {
        val input = c.getString("input")
        val issued = c.optString("issued", "").takeIf { it.isNotEmpty() }?.let { Instant.parse(it) }
        val locale = when (c.optString("locale", "en")) {
            "de" -> Locales.de
            "fr" -> Locales.fr
            else -> Locales.en
        }
        return when (val op = c.getString("op")) {
            "metar" -> parseMetar(input, issued, locale)
            "taf" -> parseTaf(input, issued, locale)
            "remark" -> RemarkParser(locale).parse(input)
            "weather" -> MetarParser(locale).parseWeatherCondition(input)
            "forecast" -> {
                val f = parseTafAsForecast(input, issued!!, locale)
                val composites = ArrayList<Any>()
                var t = f.start
                while (t < f.end) {
                    composites += try {
                        getCompositeForecastForDate(t, f)
                    } catch (e: ParseError) {
                        mapOf("error" to e.javaClass.simpleName)
                    }
                    t = t.plusSeconds(3 * 3600)
                }
                JSONObject().put("forecast", JsonOut.toJson(f)).put("composites", JSONArray(composites.map {
                    if (it is Map<*, *>) JSONObject(it) else JsonOut.toJson(it)
                }))
            }
            else -> throw IllegalArgumentException("bad op $op")
        }
    }
}
