// Kotlin port of metar-taf-parser (https://github.com/aeharding/metar-taf-parser, MIT License,
// Copyright (c) Alexander Harding). Ported from v9.1.3, src/model/enum.ts.
package io.github.wxapp66.wxmap.metartaf

/** Enums that mirror TypeScript string enums carry the TS value in [code]. */
interface CodedEnum {
    val code: String
}

internal inline fun <reified T> enumOf(code: String?): T where T : Enum<T>, T : CodedEnum =
    enumValues<T>().firstOrNull { it.code == code }
        ?: throw CommandExecutionError("$code not found in ${enumValues<T>().joinToString(",") { it.code }}")

internal inline fun <reified T> enumOrNull(code: String?): T? where T : Enum<T>, T : CodedEnum =
    enumValues<T>().firstOrNull { it.code == code }

enum class MetarType(override val code: String) : CodedEnum { METAR("METAR"), SPECI("SPECI") }

enum class CloudQuantity(override val code: String) : CodedEnum {
    /** Sky clear */ SKC("SKC"),
    FEW("FEW"),
    BKN("BKN"),
    SCT("SCT"),
    OVC("OVC"),
    /** No significant cloud */ NSC("NSC"),
}

enum class CloudType(override val code: String) : CodedEnum {
    /** Cumulonimbus */ CB("CB"),
    /** Towering cumulus */ TCU("TCU"),
    CI("CI"), CC("CC"), CS("CS"), AC("AC"), ST("ST"), CU("CU"), AS("AS"), NS("NS"), SC("SC"),
}

/** Moderate has no qualifier. */
enum class Intensity(override val code: String) : CodedEnum {
    LIGHT("-"),
    /** Heavy or well-developed */ HEAVY("+"),
    IN_VICINITY("VC"),
}

enum class Descriptive(override val code: String) : CodedEnum {
    SHOWERS("SH"), SHALLOW("MI"), PATCHES("BC"), PARTIAL("PR"),
    DRIFTING("DR"), THUNDERSTORM("TS"), BLOWING("BL"), FREEZING("FZ"),
}

enum class Phenomenon(override val code: String) : CodedEnum {
    RAIN("RA"), DRIZZLE("DZ"), SNOW("SN"), SNOW_GRAINS("SG"), ICE_PELLETS("PL"),
    ICE_CRYSTALS("IC"), HAIL("GR"), SMALL_HAIL("GS"), UNKNOW_PRECIPITATION("UP"), FOG("FG"),
    VOLCANIC_ASH("VA"), MIST("BR"), HAZE("HZ"), WIDESPREAD_DUST("DU"), SMOKE("FU"), SAND("SA"),
    SPRAY("PY"), SQUALL("SQ"), SAND_WHIRLS("PO"), THUNDERSTORM("TS"), DUSTSTORM("DS"),
    SANDSTORM("SS"), FUNNEL_CLOUD("FC"), NO_SIGNIFICANT_WEATHER("NSW"),
}

enum class TimeIndicator(override val code: String) : CodedEnum { AT("AT"), FM("FM"), TL("TL") }

/** TAF/METAR change groups. See the TS source for detailed descriptions of each. */
enum class WeatherChangeType(override val code: String) : CodedEnum {
    /** FROM group, e.g. `FM1600`: rapid change to a new set of prevailing conditions. */
    FM("FM"),
    /** BECOMING group, e.g. `BECMG 2224`: gradual change over the period. */
    BECMG("BECMG"),
    /** TEMPORARY group, e.g. `TEMPO 1316`: fluctuations lasting < 1 hour at a time. */
    TEMPO("TEMPO"),
    /** INTERMITTENT, like TEMPO but for periods up to 30 minutes. */
    INTER("INTER"),
    /** Probability group, e.g. `PROB40 0006`. */
    PROB("PROB"),
}

enum class Direction(override val code: String) : CodedEnum {
    E("E"), ENE("ENE"), ESE("ESE"), N("N"), NE("NE"), NNE("NNE"), NNW("NNW"), NW("NW"),
    S("S"), SE("SE"), SSE("SSE"), SSW("SSW"), SW("SW"), W("W"), WNW("WNW"), WSW("WSW"),
}

enum class DistanceUnit(override val code: String) : CodedEnum { Meters("m"), StatuteMiles("SM") }

enum class SpeedUnit(override val code: String) : CodedEnum {
    Knot("KT"), MetersPerSecond("MPS"), KilometersPerHour("KM/H"),
}

/** `P6SM` = greater than 6 SM, `M1/4SM` = less than 1/4 SM. */
enum class ValueIndicator(override val code: String) : CodedEnum { GreaterThan("P"), LessThan("M") }

enum class RunwayInfoTrend(override val code: String) : CodedEnum {
    Uprising("U"), Decreasing("D"), NoSignificantChange("N"),
}

enum class RunwayInfoUnit(override val code: String) : CodedEnum { Feet("FT"), Meters("m") }

enum class IcingIntensity(override val code: String) : CodedEnum {
    None("0"), Light("1"), LightRimeIcingCloud("2"), LightClearIcingPrecipitation("3"),
    ModerateMixedIcing("4"), ModerateRimeIcingCloud("5"), ModerateClearIcingPrecipitation("6"),
    SevereMixedIcing("7"), SevereRimeIcingCloud("8"), SevereClearIcingPrecipitation("9"),
}

enum class TurbulenceIntensity(override val code: String) : CodedEnum {
    None("0"), Light("1"), ModerateClearAirOccasional("2"), ModerateClearAirFrequent("3"),
    ModerateCloudOccasional("4"), ModerateCloudFrequent("5"), SevereClearAirOccasional("6"),
    SevereClearAirFrequent("7"), SevereCloudOccasional("8"), SevereCloudFrequent("9"), Extreme("X"),
}

enum class DepositType(override val code: String) : CodedEnum {
    NotReported("/"), ClearDry("0"), Damp("1"), WetWaterPatches("2"), RimeFrostCovered("3"),
    DrySnow("4"), WetSnow("5"), Slush("6"), Ice("7"), CompactedSnow("8"), FrozenRidges("9"),
}

enum class DepositCoverage(override val code: String) : CodedEnum {
    None("0"), NotReported("/"), Less10("1"), From11To25("2"), From26To50("5"), From51To100("9"),
}

enum class AltimeterUnit(override val code: String) : CodedEnum {
    /** Inches of mercury, e.g. A2994 = 29.94 */ InHg("inHg"),
    /** Hectopascals / millibars, e.g. Q1018 */ HPa("hPa"),
}
