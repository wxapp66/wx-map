// Port of metar-taf-parser src/model/model.ts (MIT, Alexander Harding).
//
// Properties that are `undefined` in the TypeScript model are `null` here; optional `true` flags
// (cavok, nosig, amendment, ...) are Booleans that default to false. The "Dated" TypeScript types
// are folded into these classes: their date properties are null unless an issue date is supplied.
package io.github.wxapp66.wxmap.metartaf

import java.time.Instant

class Wind(
    var speed: Int,
    /** Cardinal direction, or "VRB" */
    var direction: String,
    /** Null if the direction is variable */
    var degrees: Int?,
    var gust: Int?,
    var unit: SpeedUnit,
) {
    var minVariation: Int? = null
    var maxVariation: Int? = null
}

class WindShear(
    var speed: Int,
    var direction: String,
    var degrees: Int?,
    var gust: Int?,
    var unit: SpeedUnit,
    /** Feet */
    var height: Int,
)

/** Visibility. [min] is never used in North American reports. */
class Visibility(
    var indicator: ValueIndicator?,
    var value: Double,
    var unit: DistanceUnit,
) {
    /** No Directional Visibility */
    var ndv: Boolean = false
    var min: MinVisibility? = null
}

/** Minimum visibility, always in meters. */
class MinVisibility(var value: Int, var direction: String)

class WeatherCondition(
    var intensity: Intensity?,
    var descriptive: Descriptive?,
    val phenomenons: MutableList<Phenomenon> = mutableListOf(),
) {
    fun isValid(): Boolean =
        phenomenons.isNotEmpty() ||
            descriptive == Descriptive.THUNDERSTORM ||
            (intensity == Intensity.IN_VICINITY && descriptive == Descriptive.SHOWERS)
}

class Altimeter(var value: Double, var unit: AltimeterUnit)

/** TAF max/min temperature (TX/TN groups). [date] is set when an issue date is supplied. */
class Temperature(var temperature: Int, var day: Int, var hour: Int) {
    var date: Instant? = null
}

sealed class RunwayInfo {
    abstract var name: String
}

class RunwayInfoRange(
    override var name: String,
    var minRange: Int,
    var maxRange: Int?,
    /** Only used in North American runway ranges (feet) */
    var indicator: ValueIndicator?,
    /** Only used in ICAO runway ranges (meters) */
    var trend: RunwayInfoTrend?,
    var unit: RunwayInfoUnit,
) : RunwayInfo()

class RunwayInfoDeposit(
    override var name: String,
    var depositType: DepositType?,
    var coverage: DepositCoverage?,
    /** Depth of deposit code, e.g. "00".."90" mm, "92".."98", "99", "//" */
    var thickness: String?,
    /** Friction coefficient / braking action code, e.g. "28", "91".."95", "99", "//" */
    var brakingCapacity: String?,
) : RunwayInfo()

class Cloud(
    /** Feet above ground; null when not reported (or reported as 000) */
    var height: Int?,
    var quantity: CloudQuantity,
    var type: CloudType?,
    /** Very uncommon, e.g. "FEW025TCU/CB" */
    var secondaryType: CloudType?,
)

/** TAF icing group. Top of icing = baseHeight + depth (feet). */
class Icing(var intensity: IcingIntensity, var baseHeight: Int, var depth: Int)

/** TAF turbulence group. Top = baseHeight + depth (feet). */
class Turbulence(var intensity: TurbulenceIntensity, var baseHeight: Int, var depth: Int)

/** Fields shared by METARs, TAFs, trends and forecasts. */
abstract class AbstractWeatherContainer {
    var wind: Wind? = null
    var visibility: Visibility? = null
    /** Feet */
    var verticalVisibility: Int? = null
    var windShear: WindShear? = null
    var cavok: Boolean = false
    /** Human-readable remarks joined into one string */
    var remark: String? = null
    var remarks: MutableList<Remark> = mutableListOf()
    var clouds: MutableList<Cloud> = mutableListOf()
    var weatherConditions: MutableList<WeatherCondition> = mutableListOf()

    // Flags
    /** Amended TAF */
    var amendment: Boolean = false
    /** Automated report */
    var auto: Boolean = false
    /** Canceled TAF */
    var canceled: Boolean = false
    /** Corrected METAR/TAF */
    var corrected: Boolean = false
    /** No data */
    var nil: Boolean = false

    internal fun applyFlags(flags: Flags) {
        if (flags.amendment) amendment = true
        if (flags.auto) auto = true
        if (flags.canceled) canceled = true
        if (flags.corrected) corrected = true
        if (flags.nil) nil = true
    }
}

internal class Flags {
    var amendment = false
    var auto = false
    var canceled = false
    var corrected = false
    var nil = false
    fun merge(other: Flags?): Flags = also {
        if (other == null) return@also
        amendment = amendment || other.amendment; auto = auto || other.auto
        canceled = canceled || other.canceled; corrected = corrected || other.corrected
        nil = nil || other.nil
    }
}

interface TafGroups {
    var turbulence: MutableList<Turbulence>?
    var icing: MutableList<Icing>?
}

abstract class AbstractWeatherCode : AbstractWeatherContainer() {
    var day: Int? = null
    var hour: Int? = null
    var minute: Int? = null
    var message: String = ""
    var station: String = ""
    /** Set when an issue date was supplied to the parser */
    var issued: Instant? = null
}

class Metar : AbstractWeatherCode() {
    var type: MetarType? = null
    var temperature: Int? = null
    var dewPoint: Int? = null
    var altimeter: Altimeter? = null
    var nosig: Boolean = false
    val runwaysInfo: MutableList<RunwayInfo> = mutableListOf()
    /** Not used in North America */
    val trends: MutableList<MetarTrend> = mutableListOf()
}

class Taf : AbstractWeatherCode(), TafGroups {
    lateinit var validity: Validity
    var maxTemperature: Temperature? = null
    var minTemperature: Temperature? = null
    val trends: MutableList<TafTrend> = mutableListOf()
    /** Just the first part of the TAF message without trends (FM, BECMG, etc) */
    var initialRaw: String = ""
    override var turbulence: MutableList<Turbulence>? = null
    override var icing: MutableList<Icing>? = null
}

/** TAF validity period. [start]/[end] are set when an issue date is supplied. */
class Validity(var startDay: Int, var startHour: Int, var endDay: Int, var endHour: Int) {
    var start: Instant? = null
    var end: Instant? = null
}

abstract class AbstractTrend(var type: WeatherChangeType, var raw: String) : AbstractWeatherContainer()

class MetarTrendTime(var type: TimeIndicator, var hour: Int, var minute: Int)

class MetarTrend(type: WeatherChangeType) : AbstractTrend(type, "") {
    val times: MutableList<MetarTrendTime> = mutableListOf()
}

/**
 * A TAF change group. FM trends have [TafTrendValidity.startMinutes] and no end; all other types
 * (PROB, TEMPO, BECMG, INTER) have endDay/endHour.
 */
class TafTrend(type: WeatherChangeType, var validity: TafTrendValidity, raw: String) :
    AbstractTrend(type, raw), TafGroups {
    /** Not on FM trends. If absent, probability is > 40% */
    var probability: Int? = null
    override var turbulence: MutableList<Turbulence>? = null
    override var icing: MutableList<Icing>? = null
}

class TafTrendValidity(
    var startDay: Int,
    var startHour: Int,
    var startMinutes: Int? = null,
    var endDay: Int? = null,
    var endHour: Int? = null,
) {
    var start: Instant? = null
    var end: Instant? = null
}
