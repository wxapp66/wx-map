// Port of metar-taf-parser src/command/remark.ts and src/command/remark/*.ts
// (MIT, Alexander Harding).
package io.github.wxapp66.wxmap.metartaf

import java.time.Instant

enum class RemarkType {
    // Unknown, processed with default command
    Unknown,

    // Processed with default command
    AO1, AO2, PRESFR, PRESRR, TORNADO, FUNNELCLOUD, WATERSPOUT, VIRGA,

    // Regular commands
    WindPeak, WindShiftFropa, WindShift, TowerVisibility, SurfaceVisibility, PrevailingVisibility,
    SecondLocationVisibility, SectorVisibility, TornadicActivityBegEnd, TornadicActivityBeg,
    TornadicActivityEnd, PrecipitationBeg, PrecipitationBegEnd, PrecipitationEnd,
    ThunderStormLocationMoving, ThunderStormLocation, SmallHailSize, HailSize, SnowPellets,
    VirgaDirection, CeilingHeight, Obscuration, VariableSkyHeight, VariableSky, CeilingSecondLocation,
    SeaLevelPressure, SnowIncrease, HourlyMaximumMinimumTemperature, HourlyMaximumTemperature,
    HourlyMinimumTemperature, HourlyPrecipitationAmount, HourlyTemperatureDewPoint, HourlyPressure,
    IceAccretion, PrecipitationAmount36Hour, PrecipitationAmount24Hour, SnowDepth, SunshineDuration,
    WaterEquivalentSnow,

    // Canada
    NextForecastBy,
}

/** A parsed remark. [description] is human readable (null if not translatable). */
sealed class Remark(val type: RemarkType, val description: String?, raw: String) {
    var raw: String = raw
        internal set
}

/** Unrecognised remark text (consecutive unknown tokens are merged). */
class UnknownRemark(raw: String) : Remark(RemarkType.Unknown, null, raw)

/** Simple keyword remarks: AO1, AO2, PRESFR, PRESRR, TORNADO, FUNNELCLOUD, WATERSPOUT, VIRGA. */
class DefaultRemark(type: RemarkType, description: String?, raw: String) : Remark(type, description, raw)

class CeilingHeightRemark(description: String?, raw: String, val min: Int, val max: Int) :
    Remark(RemarkType.CeilingHeight, description, raw)

class CeilingSecondLocationRemark(description: String?, raw: String, val height: Int, val location: String) :
    Remark(RemarkType.CeilingSecondLocation, description, raw)

class HailSizeRemark(description: String?, raw: String, val size: Double) :
    Remark(RemarkType.HailSize, description, raw)

class HourlyMaximumMinimumTemperatureRemark(description: String?, raw: String, val max: Double, val min: Double) :
    Remark(RemarkType.HourlyMaximumMinimumTemperature, description, raw)

class HourlyMaximumTemperatureRemark(description: String?, raw: String, val max: Double) :
    Remark(RemarkType.HourlyMaximumTemperature, description, raw)

class HourlyMinimumTemperatureRemark(description: String?, raw: String, val min: Double) :
    Remark(RemarkType.HourlyMinimumTemperature, description, raw)

/** [amount] in inches */
class HourlyPrecipitationAmountRemark(description: String?, raw: String, val amount: Double) :
    Remark(RemarkType.HourlyPrecipitationAmount, description, raw)

/** [code] is the WMO pressure tendency code 0-8; [pressureChange] in hPa */
class HourlyPressureRemark(description: String?, raw: String, val code: Int, val pressureChange: Double) :
    Remark(RemarkType.HourlyPressure, description, raw)

class HourlyTemperatureDewPointRemark(description: String?, raw: String, val temperature: Double, val dewPoint: Double?) :
    Remark(RemarkType.HourlyTemperatureDewPoint, description, raw)

class IceAccretionRemark(description: String?, raw: String, val amount: Double, val periodInHours: Int) :
    Remark(RemarkType.IceAccretion, description, raw)

class ObscurationRemark(
    description: String?, raw: String,
    val quantity: CloudQuantity, val height: Int, val phenomenon: Phenomenon,
) : Remark(RemarkType.Obscuration, description, raw)

class PrecipitationAmount24HourRemark(description: String?, raw: String, val amount: Double) :
    Remark(RemarkType.PrecipitationAmount24Hour, description, raw)

class PrecipitationAmount36HourRemark(description: String?, raw: String, val periodInHours: Int, val amount: Double) :
    Remark(RemarkType.PrecipitationAmount36Hour, description, raw)

class PrecipitationBegEndRemark(
    description: String?, raw: String,
    val descriptive: Descriptive?, val phenomenon: Phenomenon,
    val startHour: Int?, val startMin: Int, val endHour: Int?, val endMin: Int,
) : Remark(RemarkType.PrecipitationBegEnd, description, raw)

class PrecipitationBegRemark(
    description: String?, raw: String,
    val descriptive: Descriptive?, val phenomenon: Phenomenon, val startHour: Int?, val startMin: Int,
) : Remark(RemarkType.PrecipitationBeg, description, raw)

class PrecipitationEndRemark(
    description: String?, raw: String,
    val descriptive: Descriptive?, val phenomenon: Phenomenon, val endHour: Int?, val endMin: Int,
) : Remark(RemarkType.PrecipitationEnd, description, raw)

class PrevailingVisibilityRemark(description: String?, raw: String, val minVisibility: Double, val maxVisibility: Double) :
    Remark(RemarkType.PrevailingVisibility, description, raw)

class SeaLevelPressureRemark(description: String?, raw: String, val pressure: Double) :
    Remark(RemarkType.SeaLevelPressure, description, raw)

class SecondLocationVisibilityRemark(description: String?, raw: String, val distance: Double, val location: String) :
    Remark(RemarkType.SecondLocationVisibility, description, raw)

class SectorVisibilityRemark(description: String?, raw: String, val direction: Direction, val distance: Double) :
    Remark(RemarkType.SectorVisibility, description, raw)

class SmallHailSizeRemark(description: String?, raw: String, val size: Double) :
    Remark(RemarkType.SmallHailSize, description, raw)

class SnowDepthRemark(description: String?, raw: String, val depth: Int) :
    Remark(RemarkType.SnowDepth, description, raw)

class SnowIncreaseRemark(description: String?, raw: String, val inchesLastHour: Int, val totalDepth: Int) :
    Remark(RemarkType.SnowIncrease, description, raw)

/** [amount] is "LGT", "MOD" or "HVY" */
class SnowPelletsRemark(description: String?, raw: String, val amount: String) :
    Remark(RemarkType.SnowPellets, description, raw)

class SunshineDurationRemark(description: String?, raw: String, val duration: Int) :
    Remark(RemarkType.SunshineDuration, description, raw)

class SurfaceVisibilityRemark(description: String?, raw: String, val distance: Double) :
    Remark(RemarkType.SurfaceVisibility, description, raw)

class ThunderStormLocationRemark(description: String?, raw: String, val location: Direction) :
    Remark(RemarkType.ThunderStormLocation, description, raw)

class ThunderStormLocationMovingRemark(description: String?, raw: String, val location: Direction, val moving: Direction) :
    Remark(RemarkType.ThunderStormLocationMoving, description, raw)

/** [tornadicType] is "TORNADO", "FUNNEL CLOUD" or "WATERSPOUT" */
class TornadicActivityBegEndRemark(
    description: String?, raw: String, val tornadicType: String,
    val startHour: Int?, val startMinute: Int, val endHour: Int?, val endMinute: Int,
    val distance: Int?, val direction: Direction,
) : Remark(RemarkType.TornadicActivityBegEnd, description, raw)

class TornadicActivityBegRemark(
    description: String?, raw: String, val tornadicType: String,
    val startHour: Int?, val startMinute: Int, val distance: Int?, val direction: Direction,
) : Remark(RemarkType.TornadicActivityBeg, description, raw)

class TornadicActivityEndRemark(
    description: String?, raw: String, val tornadicType: String,
    val endHour: Int?, val endMinute: Int, val distance: Int?, val direction: Direction,
) : Remark(RemarkType.TornadicActivityEnd, description, raw)

class TowerVisibilityRemark(description: String?, raw: String, val distance: Double) :
    Remark(RemarkType.TowerVisibility, description, raw)

class VariableSkyRemark(description: String?, raw: String, val cloudQuantityRange: List<CloudQuantity>) :
    Remark(RemarkType.VariableSky, description, raw)

class VariableSkyHeightRemark(description: String?, raw: String, val height: Int, val cloudQuantityRange: List<CloudQuantity>) :
    Remark(RemarkType.VariableSkyHeight, description, raw)

class VirgaDirectionRemark(description: String?, raw: String, val direction: Direction) :
    Remark(RemarkType.VirgaDirection, description, raw)

class WaterEquivalentSnowRemark(description: String?, raw: String, val amount: Double) :
    Remark(RemarkType.WaterEquivalentSnow, description, raw)

class WindPeakRemark(
    description: String?, raw: String, val speed: Int, val degrees: Int, val startHour: Int?, val startMinute: Int,
) : Remark(RemarkType.WindPeak, description, raw)

class WindShiftRemark(description: String?, raw: String, val startHour: Int?, val startMinute: Int) :
    Remark(RemarkType.WindShift, description, raw)

class WindShiftFropaRemark(description: String?, raw: String, val startHour: Int?, val startMinute: Int) :
    Remark(RemarkType.WindShiftFropa, description, raw)

/** Canadian "NXT FCST BY". [date] is set on dated TAFs. */
class NextForecastByRemark(description: String?, raw: String, val day: Int, val hour: Int, val minute: Int) :
    Remark(RemarkType.NextForecastBy, description, raw) {
    var date: Instant? = null
}

// ---- Commands ------------------------------------------------------------------------------------

internal abstract class RemarkCommand(protected val locale: Locale) {
    abstract fun canParse(code: String): Boolean
    /** Consumes the start of [code], appends to [remarks], returns the remaining code. */
    abstract fun execute(code: String, remarks: MutableList<Remark>): String

    protected fun t(path: String) = tr(path, locale)
}

/** Remark command driven by a single regex anchored at the start of the remaining text. */
internal abstract class RegexRemarkCommand(locale: Locale, pattern: String) : RemarkCommand(locale) {
    private val regex = Regex(pattern)
    override fun canParse(code: String) = regex.containsMatchIn(code)
    override fun execute(code: String, remarks: MutableList<Remark>): String {
        val m = regex.find(code) ?: throw UnexpectedParseError("Match not found")
        remarks.add(build(m))
        return regex.replaceFirst(code, "").trim()
    }
    abstract fun build(m: MatchResult): Remark
}

internal class DefaultCommand(locale: Locale) : RemarkCommand(locale) {
    override fun canParse(code: String) = true
    override fun execute(code: String, remarks: MutableList<Remark>): String {
        val split = pySplit(code, " ", 1)
        val token = split.getOrNull(0) ?: "undefined"
        val type = RemarkType.entries.firstOrNull { it.name == token }
        if (type != null) {
            remarks.add(DefaultRemark(type, t("Remark.$token"), token))
        } else {
            val last = remarks.lastOrNull()
            if (last?.type == RemarkType.Unknown) last.raw = "${last.raw} $token"
            else remarks.add(UnknownRemark(token))
        }
        return if (split.size <= 1) "" else split[1]
    }
}

private fun optInt(s: String?): Int? = if (s.truthy()) jsInt(s!!) else null

internal class CeilingHeightCommand(l: Locale) : RegexRemarkCommand(l, "^CIG (\\d{3})V(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val min = jsInt(m.g(1)!!) * 100
        val max = jsInt(m.g(2)!!) * 100
        return CeilingHeightRemark(format(t("Remark.Ceiling.Height"), min, max), m.value, min, max)
    }
}

internal class CeilingSecondLocationCommand(l: Locale) : RegexRemarkCommand(l, "^CIG (\\d{3}) (\\w+)\\b") {
    override fun build(m: MatchResult): Remark {
        val height = jsInt(m.g(1)!!) * 100
        val location = m.g(2)!!
        return CeilingSecondLocationRemark(
            format(t("Remark.Ceiling.Second.Location"), height, location), m.value, height, location,
        )
    }
}

internal class HailSizeCommand(l: Locale) : RegexRemarkCommand(l, "^GR ((\\d/\\d)|((\\d) ?(\\d/\\d)?))") {
    override fun build(m: MatchResult) =
        HailSizeRemark(format(t("Remark.Hail.0"), m.g(1)), m.value, convertFractionalAmount(m.g(1)!!))
}

internal class HourlyMaximumMinimumTemperatureCommand(l: Locale) :
    RegexRemarkCommand(l, "^4([01])(\\d{3})([01])(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val max = convertTemperatureRemarks(m.g(1)!!, m.g(2)!!)
        val min = convertTemperatureRemarks(m.g(3)!!, m.g(4)!!)
        return HourlyMaximumMinimumTemperatureRemark(
            format(t("Remark.Hourly.Maximum.Minimum.Temperature"), max.toFixed1(), min.toFixed1()),
            m.value, max, min,
        )
    }
}

internal class HourlyMaximumTemperatureCommand(l: Locale) : RegexRemarkCommand(l, "^1([01])(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val max = convertTemperatureRemarks(m.g(1)!!, m.g(2)!!)
        return HourlyMaximumTemperatureRemark(format(t("Remark.Hourly.Maximum.Temperature"), max.toFixed1()), m.value, max)
    }
}

internal class HourlyMinimumTemperatureCommand(l: Locale) : RegexRemarkCommand(l, "^2([01])(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val min = convertTemperatureRemarks(m.g(1)!!, m.g(2)!!)
        return HourlyMinimumTemperatureRemark(format(t("Remark.Hourly.Minimum.Temperature"), min.toFixed1()), m.value, min)
    }
}

internal class HourlyPrecipitationAmountCommand(l: Locale) : RegexRemarkCommand(l, "^P(\\d{4})\\b") {
    override fun build(m: MatchResult): Remark {
        val amount = jsInt(m.g(1)!!)
        return HourlyPrecipitationAmountRemark(
            format(t("Remark.Precipitation.Amount.Hourly"), amount), m.value, amount / 100.0,
        )
    }
}

internal class HourlyPressureCommand(l: Locale) : RegexRemarkCommand(l, "^5(\\d)(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val code = jsInt(m.g(1)!!)
        val change = jsNumber(m.g(2)!!) / 10
        val part1 = t("Remark.Barometer.$code")
        val part2 = format(t("Remark.Pressure.Tendency"), change)
        val description = if (part1 != null && part2 != null) "$part1 $part2" else null
        return HourlyPressureRemark(description, m.value, code, change)
    }
}

internal class HourlyTemperatureDewPointCommand(l: Locale) : RegexRemarkCommand(l, "^T([01])(\\d{3})(([01])(\\d{3}))?") {
    override fun build(m: MatchResult): Remark {
        val temperature = convertTemperatureRemarks(m.g(1)!!, m.g(2)!!)
        if (!m.g(3).truthy()) {
            return HourlyTemperatureDewPointRemark(
                format(t("Remark.Hourly.Temperature.0"), temperature.toFixed1()), m.value, temperature, null,
            )
        }
        val dewPoint = convertTemperatureRemarks(m.g(4)!!, m.g(5)!!)
        return HourlyTemperatureDewPointRemark(
            format(t("Remark.Hourly.Temperature.Dew.Point"), temperature.toFixed1(), dewPoint.toFixed1()),
            m.value, temperature, dewPoint,
        )
    }
}

internal class IceAccretionCommand(l: Locale) : RegexRemarkCommand(l, "^l(\\d)(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val hundredths = jsInt(m.g(2)!!)
        val period = jsInt(m.g(1)!!)
        return IceAccretionRemark(
            format(t("Remark.Ice.Accretion.Amount"), hundredths, period), m.value, hundredths / 100.0, period,
        )
    }
}

internal class ObscurationCommand(l: Locale) : RegexRemarkCommand(l, "^([A-Z]{2}) ([A-Z]{3})(\\d{3})") {
    override fun build(m: MatchResult): Remark {
        val quantity = enumOf<CloudQuantity>(m.g(2))
        val height = 100 * jsInt(m.g(3)!!)
        val phenomenon = enumOf<Phenomenon>(m.g(1))
        val description = format(
            t("Remark.Obscuration"), t("CloudQuantity.${quantity.code}"), height, t("Phenomenon.${phenomenon.code}"),
        )
        return ObscurationRemark(description, m.value, quantity, height, phenomenon)
    }
}

internal class PrecipitationAmount24HourCommand(l: Locale) : RegexRemarkCommand(l, "^7(\\d{4})\\b") {
    override fun build(m: MatchResult): Remark {
        val amount = convertPrecipitationAmount(m.g(1)!!)
        return PrecipitationAmount24HourRemark(format(t("Remark.Precipitation.Amount.24"), amount), m.value, amount)
    }
}

internal class PrecipitationAmount36HourCommand(l: Locale) : RegexRemarkCommand(l, "^([36])(\\d{4})\\b") {
    override fun build(m: MatchResult): Remark {
        val period = jsInt(m.g(1)!!)
        val amount = convertPrecipitationAmount(m.g(2)!!)
        return PrecipitationAmount36HourRemark(
            format(t("Remark.Precipitation.Amount.3.6"), period, amount), m.value, period, amount,
        )
    }
}

internal class PrecipitationBegEndCommand(l: Locale) :
    RegexRemarkCommand(l, "^(([A-Z]{2})?([A-Z]{2})B(\\d{2})?(\\d{2})E(\\d{2})?(\\d{2}))") {
    override fun build(m: MatchResult): Remark {
        val descriptive = if (m.g(2).truthy()) enumOf<Descriptive>(m.g(2)) else null
        val phenomenon = enumOf<Phenomenon>(m.g(3))
        val description = format(
            t("Remark.Precipitation.Beg.End"),
            if (descriptive != null) t("Descriptive.${descriptive.code}") else "",
            t("Phenomenon.${phenomenon.code}"),
            m.g(4) ?: "", m.g(5), m.g(6) ?: "", m.g(7),
        )
        return PrecipitationBegEndRemark(
            description, m.value, descriptive, phenomenon,
            optInt(m.g(4)), jsInt(m.g(5)!!), optInt(m.g(6)), jsInt(m.g(7)!!),
        )
    }
}

internal class PrecipitationBegCommand(l: Locale) : RegexRemarkCommand(l, "^(([A-Z]{2})?([A-Z]{2})B(\\d{2})?(\\d{2}))") {
    override fun build(m: MatchResult): Remark {
        val descriptive = if (m.g(2).truthy()) enumOf<Descriptive>(m.g(2)) else null
        val phenomenon = enumOf<Phenomenon>(m.g(3))
        val description = format(
            t("Remark.Precipitation.Beg.0"),
            if (descriptive != null) t("Descriptive.${descriptive.code}") else "",
            t("Phenomenon.${phenomenon.code}"),
            m.g(4) ?: "", m.g(5),
        )?.trim()
        return PrecipitationBegRemark(description, m.value, descriptive, phenomenon, optInt(m.g(4)), jsInt(m.g(5)!!))
    }
}

internal class PrecipitationEndCommand(l: Locale) : RegexRemarkCommand(l, "^(([A-Z]{2})?([A-Z]{2})E(\\d{2})?(\\d{2}))") {
    override fun build(m: MatchResult): Remark {
        val descriptive = if (m.g(2).truthy()) enumOf<Descriptive>(m.g(2)) else null
        val phenomenon = enumOf<Phenomenon>(m.g(3))
        val description = format(
            t("Remark.Precipitation.End"),
            if (descriptive != null) t("Descriptive.${descriptive.code}") else "",
            t("Phenomenon.${phenomenon.code}"),
            m.g(4) ?: "", m.g(5),
        )?.trim()
        return PrecipitationEndRemark(description, m.value, descriptive, phenomenon, optInt(m.g(4)), jsInt(m.g(5)!!))
    }
}

private const val DIST = "((\\d)*( )?(\\d?/?\\d))"

internal class PrevailingVisibilityCommand(l: Locale) : RegexRemarkCommand(l, "^VIS ${DIST}V$DIST") {
    override fun build(m: MatchResult): Remark {
        val min = m.g(1)!!
        val max = m.g(5)!!
        return PrevailingVisibilityRemark(
            format(t("Remark.Variable.Prevailing.Visibility"), min, max), m.value,
            convertFractionalAmount(min), convertFractionalAmount(max),
        )
    }
}

internal class SeaLevelPressureCommand(l: Locale) : RegexRemarkCommand(l, "^SLP(\\d{2})(\\d)") {
    override fun build(m: MatchResult): Remark {
        val pressure = (if (m.g(1)!!.startsWith("9")) "9" else "10") + m.g(1) + "." + m.g(2)
        return SeaLevelPressureRemark(format(t("Remark.Sea.Level.Pressure"), pressure), m.value, jsNumber(pressure))
    }
}

internal class SecondLocationVisibilityCommand(l: Locale) : RegexRemarkCommand(l, "^VIS $DIST (\\w+)") {
    override fun build(m: MatchResult): Remark {
        val distance = m.g(1)!!
        val location = m.g(5)!!
        return SecondLocationVisibilityRemark(
            format(t("Remark.Second.Location.Visibility"), distance, location), m.value,
            convertFractionalAmount(distance), location,
        )
    }
}

internal class SectorVisibilityCommand(l: Locale) : RegexRemarkCommand(l, "^VIS ([A-Z]{1,2}) $DIST") {
    override fun build(m: MatchResult): Remark {
        val direction = enumOf<Direction>(m.g(1))
        return SectorVisibilityRemark(
            format(t("Remark.Sector.Visibility"), t("Converter.${direction.code}"), m.g(2)), m.value,
            direction, convertFractionalAmount(m.g(2)!!),
        )
    }
}

internal class SmallHailSizeCommand(l: Locale) : RegexRemarkCommand(l, "^GR LESS THAN ((\\d )?(\\d/\\d)?)") {
    override fun build(m: MatchResult) =
        SmallHailSizeRemark(format(t("Remark.Hail.LesserThan"), m.g(1)), m.value, convertFractionalAmount(m.g(1)!!))
}

internal class SnowDepthCommand(l: Locale) : RegexRemarkCommand(l, "^4/(\\d{3})") {
    override fun build(m: MatchResult): Remark {
        val depth = jsInt(m.g(1)!!)
        return SnowDepthRemark(format(t("Remark.Snow.Depth"), depth), m.value, depth)
    }
}

internal class SnowIncreaseCommand(l: Locale) : RegexRemarkCommand(l, "^SNINCR (\\d+)/(\\d+)") {
    override fun build(m: MatchResult): Remark {
        val lastHour = jsInt(m.g(1)!!)
        val total = jsInt(m.g(2)!!)
        return SnowIncreaseRemark(format(t("Remark.Snow.Increasing.Rapidly"), lastHour, total), m.value, lastHour, total)
    }
}

internal class SnowPelletsCommand(l: Locale) : RegexRemarkCommand(l, "^GS (LGT|MOD|HVY)") {
    override fun build(m: MatchResult) =
        SnowPelletsRemark(format(t("Remark.Snow.Pellets"), t("Remark.${m.g(1)}")), m.value, m.g(1)!!)
}

internal class SunshineDurationCommand(l: Locale) : RegexRemarkCommand(l, "^98(\\d{3})") {
    override fun build(m: MatchResult): Remark {
        val duration = jsInt(m.g(1)!!)
        return SunshineDurationRemark(format(t("Remark.Sunshine.Duration"), duration), m.value, duration)
    }
}

internal class SurfaceVisibilityCommand(l: Locale) : RegexRemarkCommand(l, "^SFC VIS $DIST") {
    override fun build(m: MatchResult) = SurfaceVisibilityRemark(
        format(t("Remark.Surface.Visibility"), m.g(1)), m.value, convertFractionalAmount(m.g(1)!!),
    )
}

internal class ThunderStormLocationCommand(l: Locale) : RegexRemarkCommand(l, "^TS ([A-Z]{2})") {
    override fun build(m: MatchResult): Remark {
        val location = enumOf<Direction>(m.g(1))
        return ThunderStormLocationRemark(
            format(t("Remark.Thunderstorm.Location.0"), t("Converter.${location.code}")), m.value, location,
        )
    }
}

internal class ThunderStormLocationMovingCommand(l: Locale) : RegexRemarkCommand(l, "^TS ([A-Z]{2}) MOV ([A-Z]{2})") {
    override fun build(m: MatchResult): Remark {
        val location = enumOf<Direction>(m.g(1))
        val moving = enumOf<Direction>(m.g(2))
        return ThunderStormLocationMovingRemark(
            format(t("Remark.Thunderstorm.Location.Moving"), t("Converter.${location.code}"), t("Converter.${moving.code}")),
            m.value, location, moving,
        )
    }
}

private const val TORNADIC = "^(TORNADO|FUNNEL CLOUD|WATERSPOUT) "
private const val TORNADIC_LOC = "( (\\d+)? ([A-Z]{1,2})?)?"

internal class TornadicActivityBegEndCommand(l: Locale) :
    RegexRemarkCommand(l, "${TORNADIC}(B(\\d{2})?(\\d{2}))(E(\\d{2})?(\\d{2}))$TORNADIC_LOC") {
    override fun build(m: MatchResult): Remark {
        val direction = enumOf<Direction>(m.g(10))
        val description = format(
            t("Remark.Tornadic.Activity.BegEnd"), t("Remark.${m.g(1)!!.replaceFirst(" ", "")}"),
            m.g(3) ?: "", m.g(4), m.g(6) ?: "", m.g(7), m.g(9), t("Converter.${direction.code}"),
        )
        return TornadicActivityBegEndRemark(
            description, m.value, m.g(1)!!, optInt(m.g(3)), jsInt(m.g(4)!!), optInt(m.g(6)), jsInt(m.g(7)!!),
            m.g(9)?.let { jsInt(it) }, direction,
        )
    }
}

internal class TornadicActivityBegCommand(l: Locale) :
    RegexRemarkCommand(l, "${TORNADIC}(B(\\d{2})?(\\d{2}))$TORNADIC_LOC") {
    override fun build(m: MatchResult): Remark {
        val direction = enumOf<Direction>(m.g(7))
        val description = format(
            t("Remark.Tornadic.Activity.Beginning"), t("Remark.${m.g(1)!!.replaceFirst(" ", "")}"),
            m.g(3) ?: "", m.g(4), m.g(6), t("Converter.${direction.code}"),
        )
        return TornadicActivityBegRemark(
            description, m.value, m.g(1)!!, optInt(m.g(3)), jsInt(m.g(4)!!), m.g(6)?.let { jsInt(it) }, direction,
        )
    }
}

internal class TornadicActivityEndCommand(l: Locale) :
    RegexRemarkCommand(l, "${TORNADIC}(E(\\d{2})?(\\d{2}))$TORNADIC_LOC") {
    override fun build(m: MatchResult): Remark {
        val direction = enumOf<Direction>(m.g(7))
        val description = format(
            t("Remark.Tornadic.Activity.Ending"), t("Remark.${m.g(1)!!.replaceFirst(" ", "")}"),
            m.g(3) ?: "", m.g(4), m.g(6), t("Converter.${direction.code}"),
        )
        return TornadicActivityEndRemark(
            description, m.value, m.g(1)!!, optInt(m.g(3)), jsInt(m.g(4)!!), m.g(6)?.let { jsInt(it) }, direction,
        )
    }
}

internal class TowerVisibilityCommand(l: Locale) : RegexRemarkCommand(l, "^TWR VIS $DIST") {
    override fun build(m: MatchResult) = TowerVisibilityRemark(
        format(t("Remark.Tower.Visibility"), m.g(1)), m.value, convertFractionalAmount(m.g(1)!!),
    )
}

internal class VariableSkyCommand(l: Locale) : RegexRemarkCommand(l, "^([A-Z]{3}) V ([A-Z]{3})") {
    override fun build(m: MatchResult): Remark {
        val first = enumOf<CloudQuantity>(m.g(1))
        val second = enumOf<CloudQuantity>(m.g(2))
        return VariableSkyRemark(
            format(t("Remark.Variable.Sky.Condition.0"), t("CloudQuantity.${first.code}"), t("CloudQuantity.${second.code}")),
            m.value, listOf(first, second),
        )
    }
}

internal class VariableSkyHeightCommand(l: Locale) : RegexRemarkCommand(l, "^([A-Z]{3})(\\d{3}) V ([A-Z]{3})") {
    override fun build(m: MatchResult): Remark {
        val first = enumOf<CloudQuantity>(m.g(1))
        val second = enumOf<CloudQuantity>(m.g(3))
        val height = 100 * jsInt(m.g(2)!!)
        return VariableSkyHeightRemark(
            format(
                t("Remark.Variable.Sky.Condition.Height"), height,
                t("CloudQuantity.${first.code}"), t("CloudQuantity.${second.code}"),
            ),
            m.value, height, listOf(first, second),
        )
    }
}

internal class VirgaDirectionCommand(l: Locale) : RegexRemarkCommand(l, "^VIRGA ([A-Z]{2})") {
    override fun build(m: MatchResult): Remark {
        val direction = enumOf<Direction>(m.g(1))
        return VirgaDirectionRemark(format(t("Remark.Virga.Direction"), t("Converter.${direction.code}")), m.value, direction)
    }
}

internal class WaterEquivalentSnowCommand(l: Locale) : RegexRemarkCommand(l, "^933(\\d{3})\\b") {
    override fun build(m: MatchResult): Remark {
        val amount = jsNumber(m.g(1)!!) / 10
        return WaterEquivalentSnowRemark(format(t("Remark.Water.Equivalent.Snow.Ground"), amount), m.value, amount)
    }
}

internal class WindPeakCommand(l: Locale) : RegexRemarkCommand(l, "^PK WND (\\d{3})(\\d{2,3})/(\\d{2})?(\\d{2})") {
    override fun build(m: MatchResult): Remark {
        val degrees = jsInt(m.g(1)!!)
        val speed = jsInt(m.g(2)!!)
        return WindPeakRemark(
            format(t("Remark.PeakWind"), degrees, speed, m.g(3) ?: "", m.g(4)), m.value,
            speed, degrees, optInt(m.g(3)), jsInt(m.g(4)!!),
        )
    }
}

internal class WindShiftCommand(l: Locale) : RegexRemarkCommand(l, "^WSHFT (\\d{2})?(\\d{2})") {
    override fun build(m: MatchResult) = WindShiftRemark(
        format(t("Remark.WindShift.0"), m.g(1) ?: "", m.g(2)), m.value, optInt(m.g(1)), jsInt(m.g(2)!!),
    )
}

internal class WindShiftFropaCommand(l: Locale) : RegexRemarkCommand(l, "^WSHFT (\\d{2})?(\\d{2}) FROPA") {
    override fun build(m: MatchResult) = WindShiftFropaRemark(
        format(t("Remark.WindShift.FROPA"), m.g(1) ?: "", m.g(2)), m.value, optInt(m.g(1)), jsInt(m.g(2)!!),
    )
}

internal class NextForecastByCommand(l: Locale) : RegexRemarkCommand(l, "^NXT FCST BY (\\d{2})(\\d{2})(\\d{2})Z") {
    override fun build(m: MatchResult): Remark {
        val day = jsInt(m.g(1)!!)
        return NextForecastByRemark(
            format(t("Remark.Next.Forecast.By"), day, m.g(2), m.g(3)), m.value, day, jsInt(m.g(2)!!), jsInt(m.g(3)!!),
        )
    }
}

internal class RemarkCommandSupplier(locale: Locale) {
    val defaultCommand = DefaultCommand(locale)
    private val commands: List<RemarkCommand> = listOf(
        WindPeakCommand(locale), WindShiftFropaCommand(locale), WindShiftCommand(locale),
        TowerVisibilityCommand(locale), SurfaceVisibilityCommand(locale), PrevailingVisibilityCommand(locale),
        SecondLocationVisibilityCommand(locale), SectorVisibilityCommand(locale),
        TornadicActivityBegEndCommand(locale), TornadicActivityBegCommand(locale), TornadicActivityEndCommand(locale),
        PrecipitationBegEndCommand(locale), PrecipitationBegCommand(locale), PrecipitationEndCommand(locale),
        ThunderStormLocationMovingCommand(locale), ThunderStormLocationCommand(locale), SmallHailSizeCommand(locale),
        HailSizeCommand(locale), SnowPelletsCommand(locale), VirgaDirectionCommand(locale),
        CeilingHeightCommand(locale), ObscurationCommand(locale), VariableSkyHeightCommand(locale),
        VariableSkyCommand(locale), CeilingSecondLocationCommand(locale), SeaLevelPressureCommand(locale),
        SnowIncreaseCommand(locale), HourlyMaximumMinimumTemperatureCommand(locale),
        HourlyMaximumTemperatureCommand(locale), HourlyMinimumTemperatureCommand(locale),
        HourlyPrecipitationAmountCommand(locale), HourlyTemperatureDewPointCommand(locale),
        HourlyPressureCommand(locale), IceAccretionCommand(locale), PrecipitationAmount36HourCommand(locale),
        PrecipitationAmount24HourCommand(locale), SnowDepthCommand(locale), SunshineDurationCommand(locale),
        WaterEquivalentSnowCommand(locale), NextForecastByCommand(locale),
    )
    fun get(code: String): RemarkCommand = commands.firstOrNull { it.canParse(code) } ?: defaultCommand
}
