package io.github.wxapp66.wxmap.metartaf

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * Regression test against results recorded from the original TypeScript library (v9.1.3):
 * real METARs/TAFs, plus every string literal from the TypeScript test suite, run through
 * parseMetar / parseTaf / parseTafAsForecast / RemarkParser / parseWeatherCondition.
 *
 * Regenerate with tools/metartaf (see README there).
 */
class ReferenceFixtureTest {

    /**
     * Inputs where the Kotlin port intentionally differs: TypeScript produces NaN numbers for these
     * garbage "TAFs"; the port throws InvalidWeatherStatementError instead.
     */
    private val knownDifferences = setOf("1 1/2SM", "VIS 1/2V2")

    @Test
    fun matchesTypeScriptReference() {
        val stream = javaClass.getResourceAsStream("/metartaf/reference.json.gz")!!
        val fixture = JSONArray(GZIPInputStream(stream).bufferedReader().readText())
        val failures = ArrayList<String>()
        var compared = 0
        for (i in 0 until fixture.length()) {
            val entry = fixture.getJSONObject(i)
            val case = entry.getJSONObject("case")
            if (case.getString("input") in knownDifferences && case.getString("op") in setOf("taf", "forecast")) continue
            compared++
            val diff = JsonDiff.diff(entry.getJSONObject("expected"), CaseRunner.run(case), "")
            if (diff != null) failures += "${case.getString("op")} \"${case.getString("input").take(100)}\": $diff"
        }
        assertTrue(
            "${failures.size}/$compared cases differ from TypeScript:\n" + failures.take(20).joinToString("\n"),
            failures.isEmpty(),
        )
    }
}

/** Structural JSON comparison treating null/false/missing alike and numbers by value. */
object JsonDiff {
    private fun present(v: Any?) = v != null && v != JSONObject.NULL && v != false

    fun diff(a: Any?, b: Any?, path: String): String? {
        if (a is JSONObject && b is JSONObject) {
            val keys = (a.keys().asSequence() + b.keys().asSequence()).distinct().filter { present(a.opt(it)) || present(b.opt(it)) }.sorted()
            for (k in keys) {
                val x = a.opt(k); val y = b.opt(k)
                if (!present(x)) return "$path.$k missing in expected"
                if (!present(y)) return "$path.$k missing in actual (expected $x)"
                diff(x, y, "$path.$k")?.let { return it }
            }
            return null
        }
        if (a is JSONArray && b is JSONArray) {
            if (a.length() != b.length()) return "$path: ${a.length()} vs ${b.length()} items"
            for (i in 0 until a.length()) diff(a.get(i), b.get(i), "$path[$i]")?.let { return it }
            return null
        }
        if (a is Number && b is Number) {
            return if (Math.abs(a.toDouble() - b.toDouble()) < 1e-9) null else "$path: $a vs $b"
        }
        return if (a == b) null else "$path: $a vs $b"
    }
}
