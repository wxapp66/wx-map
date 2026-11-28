package io.github.wxapp66.wxmap.metartaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Readable examples of the public API. */
class MetarTafParserTest {

    @Test
    fun parsesMetar() {
        val m = parseMetar(
            "METAR KDEN 271653Z 28013G20KT 10SM FEW090 SCT140 BKN220 16/M03 A3004 RMK AO2 SLP135 T01561033",
        )
        assertEquals(MetarType.METAR, m.type)
        assertEquals("KDEN", m.station)
        assertEquals(27, m.day); assertEquals(16, m.hour); assertEquals(53, m.minute)
        assertEquals(280, m.wind!!.degrees); assertEquals("W", m.wind!!.direction)
        assertEquals(13, m.wind!!.speed); assertEquals(20, m.wind!!.gust)
        assertEquals(10.0, m.visibility!!.value, 0.0)
        assertEquals(DistanceUnit.StatuteMiles, m.visibility!!.unit)
        assertEquals(listOf(CloudQuantity.FEW, CloudQuantity.SCT, CloudQuantity.BKN), m.clouds.map { it.quantity })
        assertEquals(22000, m.clouds[2].height)
        assertEquals(16, m.temperature); assertEquals(-3, m.dewPoint)
        assertEquals(30.04, m.altimeter!!.value, 1e-9)
        val slp = m.remarks.filterIsInstance<SeaLevelPressureRemark>().single()
        assertEquals(1013.5, slp.pressure, 1e-9)
        val t = m.remarks.filterIsInstance<HourlyTemperatureDewPointRemark>().single()
        assertEquals(15.6, t.temperature, 1e-9); assertEquals(-3.3, t.dewPoint!!, 1e-9)
    }

    @Test
    fun parsesWeatherConditions() {
        val m = parseMetar("KSEA 271700Z 12006KT 1 1/2SM -SHRA BR OVC014 09/07 A3019")
        assertEquals(1.5, m.visibility!!.value, 0.0)
        val w = m.weatherConditions
        assertEquals(Intensity.LIGHT, w[0].intensity)
        assertEquals(Descriptive.SHOWERS, w[0].descriptive)
        assertEquals(listOf(Phenomenon.RAIN), w[0].phenomenons)
        assertEquals(listOf(Phenomenon.MIST), w[1].phenomenons)
    }

    @Test
    fun parsesTafWithDates() {
        val taf = parseTaf(
            "TAF KEWR 281737Z 2818/2924 26016G25KT P6SM BKN035 FM290000 25011G19KT P6SM SKC " +
                "TEMPO 2900/2904 BKN030",
            issued = Instant.parse("2026-11-28T17:37:00Z"),
        )
        assertEquals("KEWR", taf.station)
        assertEquals(Instant.parse("2026-11-28T18:00:00Z"), taf.validity.start)
        assertEquals(Instant.parse("2026-11-30T00:00:00Z"), taf.validity.end)
        assertEquals(listOf(WeatherChangeType.FM, WeatherChangeType.TEMPO), taf.trends.map { it.type })
        assertEquals(Instant.parse("2026-11-29T00:00:00Z"), taf.trends[0].validity.start)
        assertEquals(Instant.parse("2026-11-29T04:00:00Z"), taf.trends[1].validity.end)
    }

    @Test
    fun forecastAbstraction() {
        val f = parseTafAsForecast(
            "TAF SBBR 221500Z 2218/2318 15008KT 9999 FEW045 BECMG 2308/2310 09002KT",
            issued = Instant.parse("2022-03-22T15:00:00Z"),
        )
        assertEquals(2, f.forecast.size)
        val initial = f.forecast[0]
        assertNull(initial.type)
        val becmg = f.forecast[1]
        assertEquals(WeatherChangeType.BECMG, becmg.type)
        assertEquals(Instant.parse("2022-03-23T10:00:00Z"), becmg.by)
        // BECMG inherits visibility and clouds from the previous period, with new wind
        assertEquals(9999.0, becmg.visibility!!.value, 0.0)
        assertEquals(CloudQuantity.FEW, becmg.clouds.single().quantity)
        assertEquals(2, becmg.wind!!.speed)

        val composite = getCompositeForecastForDate(Instant.parse("2022-03-23T12:00:00Z"), f)
        assertEquals(becmg, composite.prevailing)
        assertTrue(composite.supplemental.isEmpty())
    }

    @Test(expected = InvalidWeatherStatementError::class)
    fun rejectsGarbage() {
        parseTaf("not a taf")
    }
}
